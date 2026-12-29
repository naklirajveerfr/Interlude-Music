package com.metrolist.music.utils

import android.content.Context
import android.net.ConnectivityManager
import androidx.core.net.toUri
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.Thumbnail
import com.metrolist.innertube.models.Thumbnails
import com.metrolist.innertube.models.response.PlayerResponse
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality as InnerTubeXAudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.PoTokenResult
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.TokenProviderCapabilities
import com.metrolist.innertubex.extraction.YtConfigParser
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.extraction.generateClientPlaybackNonce
import com.metrolist.innertubex.extraction.strategy.PoTokenProviderKind
import com.metrolist.music.constants.AudioQuality
import com.metrolist.music.utils.potoken.PoTokenGenerator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import timber.log.Timber
import java.io.IOException
import kotlin.time.Clock

/** The sole stream extraction entry point for the Android app. */
object InnerTubeXPlayer {
    private const val TAG = "InnerTubeXPlayer"
    private const val STREAM_CLIENT_FAILURE_TTL_MS = 5 * 60 * 1000L
    private const val DEFAULT_STREAM_TTL_SECONDS = 5 * 60
    private const val INNERTUBEX_ATTEMPTS = 2
    private const val INNERTUBEX_TIMEOUT_MS = 6_000L
    private const val NEWPIPE_TIMEOUT_MS = 12_000L
    private const val HEAD_START_MS = 1_500L
    private const val SLOW_LIMIT = 3
    private const val PREFER_NEWPIPE_MS = 5 * 60 * 1000L

    @Volatile
    private var slowInnerTubeCount = 0

    @Volatile
    private var preferNewPipeUntilMs = 0L
    private val raceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @Volatile
    private var applicationContext: Context? = null

    @Volatile
    private var currentBundle: ExtractionBundle? = null

    private val bundleMutex = Mutex()
    private val streamClientFailures = java.util.concurrent.ConcurrentHashMap<String, FailedStreamClients>()
    private val coroutineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    @Synchronized
    fun initialize(context: Context) {
        if (applicationContext == null) applicationContext = context.applicationContext
    }

    suspend fun prewarm() = bundle().extractor.prewarm()

    suspend fun playerResponseForPlayback(
        videoId: String,
        playlistId: String? = null,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
        contentHints: ContentHints = ContentHints(),
        allowBoundedRange: Boolean = true,
    ): Result<PlaybackData> =
        try {
            val hints =
                contentHints.copy(
                    isUploaded =
                        contentHints.isUploaded == true ||
                            playlistId == "MLPT" ||
                            playlistId?.contains("MLPT") == true,
                ).withStreamCapabilities(
                    allowHls = false,
                    allowSabr = false,
                    allowBoundedRange = allowBoundedRange,
                )
            val excludedClients = failedStreamClients(videoId)
            Result.success(resolveWorkingStream(videoId, hints, excludedClients, audioQuality, connectivityManager))
        } catch (error: CancellationException) {
            throw error
        } catch (error: StreamResolveException) {
            val cause = error.cause
            Result.failure(
                if (error.reason == StreamResolveException.Reason.NETWORK && cause != null) {
                    cause
                } else {
                    error
                },
            )
        } catch (error: Exception) {
            Result.failure(error)
        }

    /**
     * Races InnerTubeX against NewPipe and returns the first stream whose URL the server accepts.
     * InnerTubeX starts first unless it has been slow lately. The other one starts after a short head start.
     * A client with a refused URL is remembered, so it is skipped next time too.
     */
    private suspend fun resolveWorkingStream(
        videoId: String,
        hints: ContentHints,
        excludedClients: Set<String>,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
    ): PlaybackData {
        var excluded = excludedClients
        var failure: Exception? = null
        var timedOut = false
        var innerTubeStarted = false
        var innerTubeDone = false

        suspend fun innerTube(clients: Set<String>): PlaybackData {
            val stream =
                withTimeoutOrNull(INNERTUBEX_TIMEOUT_MS) {
                    bundle().extractor.extract(
                        videoId = videoId,
                        hints = hints,
                        excludedClients = clients,
                        audioQuality = audioQuality.toInnerTubeX(connectivityManager),
                        clientPlaybackNonce = generateClientPlaybackNonce(),
                    )
                }
            if (stream == null) {
                timedOut = true
                recordSlowInnerTube()
                error("InnerTubeX timed out")
            }
            check(stream.sabrBootstrap == null) { "SABR is not supported by this playback engine" }
            return stream.toPlaybackData()
        }

        suspend fun tryInnerTube(): PlaybackData? {
            innerTubeStarted = true
            repeat(INNERTUBEX_ATTEMPTS) {
                // A lookup that hung once would most likely hang again.
                if (timedOut) return@repeat
                try {
                    val data = innerTube(excluded)
                    if (checkUrl(data.streamUrl, data.streamHeaders).accepted) {
                        slowInnerTubeCount = 0
                        innerTubeDone = true
                        return data
                    }
                    PlaybackDebugLog.add("URL refused: $videoId | client=${data.streamClient}")
                    markStreamClientFailed(videoId, data.streamClient)
                    excluded = excluded + data.streamClient
                } catch (error: CancellationException) {
                    throw error
                } catch (error: StreamResolveException) {
                    // Without a connection the other extractor cannot work either.
                    if (error.reason == StreamResolveException.Reason.NETWORK) throw error
                    failure = error
                    PlaybackDebugLog.add("InnerTubeX failed: $videoId | ${error.message ?: "unknown"}")
                } catch (error: Exception) {
                    failure = error
                    PlaybackDebugLog.add("InnerTubeX failed: $videoId | ${error.message ?: "unknown"}")
                }
            }
            innerTubeDone = true
            return null
        }

        suspend fun tryNewPipe(): PlaybackData? =
            try {
                PlaybackDebugLog.add("Trying NewPipe: $videoId")
                newPipe(videoId, audioQuality, connectivityManager)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                PlaybackDebugLog.add("NewPipe failed: $videoId | ${error.javaClass.simpleName}")
                Timber.tag(TAG).w(error, "NewPipe extraction failed for $videoId")
                null
            }

        val winner =
            when {
                // Uploaded songs are private to the account, which NewPipe is not signed in to.
                hints.isUploaded == true -> tryInnerTube()
                System.currentTimeMillis() < preferNewPipeUntilMs -> race({ tryNewPipe() }, { tryInnerTube() })
                else -> race({ tryInnerTube() }, { tryNewPipe() })
            }
        if (winner != null) {
            // InnerTubeX was still working when NewPipe won, so count it as slow.
            if (winner.streamClient == NewPipeFallback.CLIENT_NAME && innerTubeStarted && !innerTubeDone) {
                recordSlowInnerTube()
            }
            return winner
        }

        // Every option was excluded or failed, so allow them all again for one last try.
        if (excluded.isNotEmpty() && !timedOut) {
            streamClientFailures.remove(videoId)
            return innerTube(emptySet())
        }
        throw failure ?: IllegalStateException("No working stream found for this track")
    }

    /**
     * Starts [first], adds [second] if there is no stream after the head start, and returns the first
     * stream either one finds. The loser is cancelled without being waited for, because a blocking
     * network call can take seconds to stop.
     */
    private suspend fun race(
        first: suspend () -> PlaybackData?,
        second: suspend () -> PlaybackData?,
    ): PlaybackData? {
        val running = mutableListOf(raceScope.async { first() })
        try {
            withTimeoutOrNull(HEAD_START_MS) { running.first().await() }?.let { return it }
            running += raceScope.async { second() }
            val pending = running.toMutableList()
            while (pending.isNotEmpty()) {
                val (finished, data) =
                    select<Pair<Deferred<PlaybackData?>, PlaybackData?>> {
                        pending.forEach { job -> job.onAwait { job to it } }
                    }
                if (data != null) return data
                pending.remove(finished)
            }
            return null
        } finally {
            running.forEach { it.cancel() }
        }
    }

    private fun recordSlowInnerTube() {
        slowInnerTubeCount++
        if (slowInnerTubeCount >= SLOW_LIMIT) {
            slowInnerTubeCount = 0
            preferNewPipeUntilMs = System.currentTimeMillis() + PREFER_NEWPIPE_MS
            PlaybackDebugLog.add("InnerTubeX keeps being slow, trying NewPipe first for 5 minutes")
        }
    }

    private suspend fun newPipe(
        videoId: String,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
    ): PlaybackData? {
        val result =
            withTimeoutOrNull(NEWPIPE_TIMEOUT_MS) {
                NewPipeFallback.extract(videoId, audioQuality, connectivityManager.isActiveNetworkMetered)
            } ?: return null
        val stream = result.stream
        val url = stream.content
        val check = checkUrl(url, result.headers)
        if (!check.accepted) {
            markStreamClientFailed(videoId, NewPipeFallback.CLIENT_NAME)
            return null
        }
        PlaybackDebugLog.add("Using NewPipe: $videoId")
        val item = stream.itagItem
        val bitrate = stream.averageBitrate.coerceAtLeast(0) * 1000
        val expire = url.toUri().getQueryParameter("expire")?.toLongOrNull()
        return PlaybackData(
            audioConfig = null,
            videoDetails = null,
            playbackTracking = null,
            format =
                PlayerResponse.StreamingData.Format(
                    itag = stream.itag,
                    url = url,
                    mimeType = "${stream.format?.mimeType.orEmpty()}; codecs=\"${stream.codec.orEmpty()}\"",
                    bitrate = bitrate,
                    width = null,
                    height = null,
                    contentLength = item?.contentLength?.takeIf { it > 0 } ?: check.contentLength,
                    quality = "",
                    fps = null,
                    qualityLabel = null,
                    averageBitrate = bitrate,
                    audioQuality = null,
                    approxDurationMs = null,
                    audioSampleRate = item?.sampleRate?.takeIf { it > 0 },
                    audioChannels = null,
                    loudnessDb = null,
                    lastModified = null,
                    signatureCipher = null,
                    cipher = null,
                    audioTrack = null,
                ),
            streamUrl = url,
            streamExpiresInSeconds =
                expire
                    ?.let { (it - System.currentTimeMillis() / 1000L).toInt() }
                    ?.coerceAtLeast(1)
                    ?: DEFAULT_STREAM_TTL_SECONDS,
            streamClient = NewPipeFallback.CLIENT_NAME,
            streamHeaders = result.headers,
            requireBoundedRange = false,
            rangeChunkSizeBytes = 0L,
            useRangeChunks = false,
        )
    }

    private data class UrlCheck(
        val accepted: Boolean,
        val contentLength: Long? = null,
    )

    /** Asks for the first two bytes. Only a 4xx answer counts as refused. */
    private suspend fun checkUrl(
        url: String,
        headers: Map<String, String>,
    ): UrlCheck =
        withContext(Dispatchers.IO) {
            try {
                val request =
                    Request
                        .Builder()
                        .url(url)
                        .apply { headers.forEach { (name, value) -> header(name, value) } }
                        .header("Range", "bytes=0-1")
                        .build()
                NewPipeFallback.httpClient().newCall(request).execute().use { response ->
                    UrlCheck(
                        accepted = response.code !in 400..499,
                        contentLength = response.header("Content-Range")?.substringAfter('/')?.toLongOrNull(),
                    )
                }
            } catch (error: IOException) {
                // A network problem says nothing about the URL, so leave it to the player.
                UrlCheck(accepted = true)
            }
        }

    internal fun markStreamClientFailed(
        videoId: String,
        clientName: String,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        streamClientFailures.compute(videoId) { _, failures ->
            FailedStreamClients(failures?.clientNames.orEmpty() + clientName, nowMs)
        }
    }

    fun clearStreamClientFailures() {
        streamClientFailures.clear()
    }

    suspend fun refreshAfterStreamRejection(): Boolean = bundle().cipherService.refreshAfterStreamRejection()

    internal fun failedStreamClients(
        videoId: String,
        nowMs: Long = System.currentTimeMillis(),
    ): Set<String> {
        val failures = streamClientFailures[videoId] ?: return emptySet()
        if ((nowMs - failures.failedAtMs) !in 0 until STREAM_CLIENT_FAILURE_TTL_MS) {
            streamClientFailures.remove(videoId, failures)
            return emptySet()
        }
        return failures.clientNames
    }

    private suspend fun bundle(): ExtractionBundle {
        val transport = YouTube.extractionTransport()
        currentBundle?.takeIf { it.transportGeneration == transport.generation }?.let { return it }
        return bundleMutex.withLock {
            val latestTransport = YouTube.extractionTransport()
            currentBundle?.takeIf { it.transportGeneration == latestTransport.generation }?.let { return@withLock it }
            try {
                currentBundle?.cipherService?.dispose()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                logger.log(
                    com.metrolist.innertubex.InnerTubeLogEvent(
                        level = InnerTubeLogLevel.WARN,
                        tag = TAG,
                        message = "old cipher disposal failed",
                        details = mapOf("exceptionType" to (error::class.simpleName ?: "unknown")),
                    ),
                )
            }

            val remoteStore = RemotePlayerConfigStore(latestTransport.httpClient, configRepository, logger)
            val cipherService = YouTubeCipherService(latestTransport.httpClient, remoteStore, logger)
            val extractor =
                InnerTubeExtractor(
                    configParser =
                        YtConfigParserImpl(
                            latestTransport.httpClient,
                            latestTransport.innerTube,
                            remoteStore,
                            logger,
                        ).withEmbeddedConfigFallback(),
                    cipherService = cipherService,
                    innerTube = latestTransport.innerTube,
                    tokenProvider = tokenProvider,
                    logger = logger,
                )
            ExtractionBundle(latestTransport.generation, cipherService, extractor).also { currentBundle = it }
        }
    }

    private val configRepository: PlayerConfigRepository by lazy {
        AndroidPlayerConfigRepository(requireNotNull(applicationContext) { "InnerTubeXPlayer is not initialized" })
    }

    private var _poTokenGenerator: PoTokenGenerator? = null
    private val poTokenGenerator: PoTokenGenerator
        get() = _poTokenGenerator ?: run {
            val gen = PoTokenGenerator(requireNotNull(applicationContext) { "InnerTubeXPlayer is not initialized" })
            _poTokenGenerator = gen
            gen
        }

    /** Forces the next PoToken request to create a fresh WebView generator. Call this when stream fetch fails due to rate limiting. */
    fun refreshPoToken() {
        coroutineScope.launch {
            _poTokenGenerator?.close()
            _poTokenGenerator = null
        }
        Timber.tag(TAG).d("PoToken generator refresh scheduled")
    }

    private val tokenProvider =
        object : TokenProvider {
            override val capabilities =
                TokenProviderCapabilities(
                    providers = setOf(PoTokenProviderKind.WEB_BOTGUARD),
                    usesWebView = true,
                )

            override suspend fun getPoToken(
                videoId: String,
                visitorData: String,
                cookie: String?,
            ): PoTokenResult? =
                poTokenGenerator.getWebClientPoToken(videoId, visitorData)?.let { token ->
                    PoTokenResult(
                        playerRequestToken = token.playerRequestPoToken,
                        streamingDataToken = token.streamingDataPoToken,
                        visitorData = visitorData,
                    )
                }

            override suspend fun close() {
                poTokenGenerator.close()
            }
        }

    private val logger =
        InnerTubeLogger { event ->
            val details = event.details.entries.joinToString(prefix = " [", postfix = "]") { "${it.key}=${it.value}" }
            val message = event.message + details.takeUnless { event.details.isEmpty() }.orEmpty()
            when (event.level) {
                InnerTubeLogLevel.DEBUG -> Timber.tag(event.tag).d(message)
                InnerTubeLogLevel.INFO -> Timber.tag(event.tag).i(message)
                InnerTubeLogLevel.WARN -> Timber.tag(event.tag).w(message)
                InnerTubeLogLevel.ERROR -> Timber.tag(event.tag).e(message)
            }
        }

    class PlaybackData(
        val audioConfig: PlayerResponse.PlayerConfig.AudioConfig?,
        val videoDetails: PlayerResponse.VideoDetails?,
        val playbackTracking: PlayerResponse.PlaybackTracking?,
        val format: PlayerResponse.StreamingData.Format,
        val streamUrl: String,
        val streamExpiresInSeconds: Int,
        val streamClient: String,
        val streamHeaders: Map<String, String>,
        val requireBoundedRange: Boolean,
        val rangeChunkSizeBytes: Long,
        val useRangeChunks: Boolean,
    )

    private data class ExtractionBundle(
        val transportGeneration: Long,
        val cipherService: YouTubeCipherService,
        val extractor: InnerTubeExtractor,
    )

    private data class FailedStreamClients(
        val clientNames: Set<String>,
        val failedAtMs: Long,
    )

    private class AndroidPlayerConfigRepository(context: Context) : PlayerConfigRepository {
        private val preferences = context.getSharedPreferences("innertubex_player_config", Context.MODE_PRIVATE)

        override val enabled: Boolean = true
        override val sourceUrl: String = PLAYER_CONFIG_URL
        override val defaultSourceUrl: String = PLAYER_CONFIG_URL
        override var cachedJson: String
            get() = preferences.getString("json", "").orEmpty()
            set(value) = preferences.edit().putString("json", value).apply()
        override var cachedAtMs: Long
            get() = preferences.getLong("cached_at_ms", 0L)
            set(value) = preferences.edit().putLong("cached_at_ms", value).apply()
        override var cachedSourceUrl: String
            get() = preferences.getString("source_url", "").orEmpty()
            set(value) = preferences.edit().putString("source_url", value).apply()
        override var cachedEtag: String
            get() = preferences.getString("etag", "").orEmpty()
            set(value) = preferences.edit().putString("etag", value).apply()

        private companion object {
            const val PLAYER_CONFIG_URL =
                "https://raw.githubusercontent.com/ZemerTeam/zemer-cipher/master/library/src/main/assets/player_configs.json"
        }
    }

    internal fun YtConfigParser.withEmbeddedConfigFallback(): YtConfigParser =
        object : YtConfigParser by this {
            override suspend fun fetchConfig(
                videoId: String,
                useLoginCookies: Boolean,
            ) =
                try {
                    this@withEmbeddedConfigFallback.fetchConfig(videoId, useLoginCookies)
                } catch (_: IllegalStateException) {
                    this@withEmbeddedConfigFallback.fetchEmbeddedConfig(videoId, useLoginCookies = false)
                }
        }

    private fun AudioQuality.toInnerTubeX(connectivityManager: ConnectivityManager): InnerTubeXAudioQuality =
        when (this) {
            AudioQuality.HIGH -> InnerTubeXAudioQuality.HIGH
            AudioQuality.LOW -> InnerTubeXAudioQuality.LOW
            // AUTO prefers the best WebM/Opus stream; MP4 picks the best AAC stream
            AudioQuality.OPUS -> InnerTubeXAudioQuality.AUTO
            AudioQuality.AAC -> InnerTubeXAudioQuality.MP4
            AudioQuality.AUTO ->
                if (connectivityManager.isActiveNetworkMetered) {
                    InnerTubeXAudioQuality.LOW
                } else {
                    InnerTubeXAudioQuality.AUTO
                }
        }

    private fun ExtractedStream.toPlaybackData(): PlaybackData {
        val metadata = mediaMetadata
        val tracking = playbackTracking
        val fullMimeType =
            if (codecs.isNullOrBlank()) {
                mimeType.orEmpty()
            } else {
                "${mimeType.orEmpty()}; codecs=\"$codecs\""
            }
        return PlaybackData(
            audioConfig =
                if (loudnessDb != null || perceptualLoudnessDb != null) {
                    PlayerResponse.PlayerConfig.AudioConfig(loudnessDb, perceptualLoudnessDb)
                } else {
                    null
                },
            videoDetails =
                metadata?.let {
                    PlayerResponse.VideoDetails(
                        videoId = videoId,
                        title = it.title,
                        author = it.author,
                        channelId = it.channelId.orEmpty(),
                        lengthSeconds = it.durationSeconds?.toString().orEmpty(),
                        musicVideoType = it.musicVideoType,
                        viewCount = it.viewCount,
                        thumbnail =
                            Thumbnails(
                                it.thumbnails.map { thumbnail ->
                                    Thumbnail(thumbnail.url, thumbnail.width, thumbnail.height)
                                },
                            ),
                    )
                },
            playbackTracking =
                tracking?.let {
                    PlayerResponse.PlaybackTracking(
                        videostatsPlaybackUrl =
                            it.playbackUrl?.let(PlayerResponse.PlaybackTracking::VideostatsPlaybackUrl),
                        videostatsWatchtimeUrl =
                            it.watchtimeUrl?.let(PlayerResponse.PlaybackTracking::VideostatsWatchtimeUrl),
                        atrUrl = null,
                    )
                },
            format =
                PlayerResponse.StreamingData.Format(
                    itag = itag,
                    url = audioUrl,
                    mimeType = fullMimeType,
                    bitrate = bitrate ?: 0,
                    width = null,
                    height = null,
                    contentLength = contentLengthBytes,
                    quality = "",
                    fps = null,
                    qualityLabel = null,
                    averageBitrate = bitrate,
                    audioQuality = null,
                    approxDurationMs = metadata?.durationSeconds?.times(1000)?.toString(),
                    audioSampleRate = sampleRate,
                    audioChannels = null,
                    loudnessDb = loudnessDb,
                    lastModified = null,
                    signatureCipher = null,
                    cipher = null,
                    audioTrack = null,
                ),
            streamUrl = audioUrl,
            streamExpiresInSeconds =
                expiresAt
                    ?.let { ((it.toEpochMilliseconds() - Clock.System.now().toEpochMilliseconds()) / 1000L).toInt() }
                    ?.coerceAtLeast(1)
                    ?: DEFAULT_STREAM_TTL_SECONDS,
            streamClient = clientName,
            streamHeaders = headers,
            requireBoundedRange = this.requireBoundedRange,
            rangeChunkSizeBytes = this.rangeChunkSizeBytes,
            useRangeChunks = this.useRangeChunks,
        )
    }
}

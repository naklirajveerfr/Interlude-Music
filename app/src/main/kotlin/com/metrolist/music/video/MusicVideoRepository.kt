@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.metrolist.music.video

import android.content.Context
import android.net.ConnectivityManager
import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.music.constants.AudioQuality
import com.metrolist.music.models.MediaMetadata
import com.metrolist.music.utils.InnerTubeXPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.io.File
import java.io.IOException

sealed interface MusicVideoState {
    data object Searching : MusicVideoState

    /** [segments] maps song time to video time; empty when the song is the video's own audio. */
    data class Ready(val videoId: String, val segments: List<VideoSegment>) : MusicVideoState

    /** There is no video to try for this song. */
    data object Unavailable : MusicVideoState

    /** Videos were found, but none of them plays this recording. */
    data object NoMatch : MusicVideoState

    /** Something went wrong (usually the network), so it is worth asking again. */
    data object Failed : MusicVideoState
}

/** Finds the music video for a song, lines it up by audio, and resolves its stream. Call from the main thread. */
object MusicVideoRepository {
    private const val TAG = "MusicVideo"
    private const val MAX_CANDIDATES = 3
    private const val MAX_SONG_SEC = 15 * 60
    private const val MAX_AUDIO_BYTES = 40L * 1024 * 1024
    private const val PRIVATE_TRACK = "MUSIC_VIDEO_TYPE_PRIVATELY_OWNED_TRACK"
    private const val ART_TRACK = "MUSIC_VIDEO_TYPE_ATV"
    private const val MAX_CLIENTS = 3
    private const val SEARCH_TIMEOUT_MS = 150_000L
    private const val STREAM_TIMEOUT_MS = 45_000L
    private const val REUSE_STREAM_MS = 10 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableStates = MutableStateFlow<Map<String, MusicVideoState>>(emptyMap())
    val states = mutableStates.asStateFlow()

    private val streams = java.util.concurrent.ConcurrentHashMap<String, VideoStream>()
    private val streamLocks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()

    // Audio streams that matching has just downloaded from, with the time they did.
    private val heard = java.util.concurrent.ConcurrentHashMap<String, Pair<InnerTubeXPlayer.PlaybackData, Long>>()
    private var job: Job? = null
    private var searchingId: String? = null

    fun request(context: Context, song: MediaMetadata) {
        val known = mutableStates.value[song.id]
        if (known != null && known != MusicVideoState.Failed) return

        // Only the song on screen matters, so an unfinished search for an earlier one is dropped.
        job?.cancel()
        searchingId?.let { old -> mutableStates.update { if (it[old] == MusicVideoState.Searching) it - old else it } }

        val immediate =
            when {
                song.isEpisode || song.musicVideoType == PRIVATE_TRACK -> MusicVideoState.Unavailable
                song.isVideoSong -> MusicVideoState.Ready(song.id, emptyList())
                else -> load(context, song.id)
            }
        if (immediate != null) {
            publish(song.id, immediate)
            return
        }

        val appContext = context.applicationContext
        searchingId = song.id
        publish(song.id, MusicVideoState.Searching)
        job =
            scope.launch {
                val result =
                    try {
                        // A search that never ends would leave "Finding video" on screen for good.
                        withTimeoutOrNull(SEARCH_TIMEOUT_MS) { find(appContext, song) }
                            ?: MusicVideoState.Failed.also { Timber.tag(TAG).w("search timed out for ${song.id}") }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag(TAG).w(e, "search failed for ${song.id}")
                        MusicVideoState.Failed
                    }
                ensureActive()
                if (result is MusicVideoState.Ready) save(appContext, song.id, result)
                publish(song.id, result)
            }
    }

    /** Drops a match whose video can no longer be played. */
    fun reportBroken(context: Context, songId: String, videoId: String) {
        streams.remove(videoId)
        // Offline, the saved match is probably still good.
        if (connectivity(context).activeNetwork != null) preferences(context).edit().remove(songId).apply()
        publish(songId, MusicVideoState.Failed)
    }

    suspend fun videoStream(context: Context, videoId: String): VideoStream? =
        streamLocks.getOrPut(videoId) { Mutex() }.withLock { resolveVideoStream(context, videoId) }

    private suspend fun resolveVideoStream(context: Context, videoId: String): VideoStream? =
        withContext(Dispatchers.IO) {
            streams[videoId]?.takeIf { it.expiresAtMillis > System.currentTimeMillis() + 60_000 }?.let { return@withContext it }
            val maxHeight = if (connectivity(context).isActiveNetworkMetered) 480 else 720
            Timber.tag(TAG).d("$videoId: getting the video stream")
            try {
                withTimeoutOrNull(STREAM_TIMEOUT_MS) {
                    withWorkingClient(context, videoId, ContentHints(wantVideo = true, maxVideoHeight = maxHeight)) { data ->
                        val url = checkNotNull(data.videoUrl) { "no video in the response" }
                        val stream =
                            VideoStream(
                                url = url,
                                headers = data.streamHeaders,
                                chunkSize = chunkSizeFor(data, data.videoContentLength),
                                contentLength = data.videoContentLength,
                                expiresAtMillis = System.currentTimeMillis() + data.streamExpiresInSeconds * 1000L,
                            )
                        // YouTube can hand out addresses that it then refuses, so try one byte first.
                        probe(stream)
                        Timber.tag(TAG).d("$videoId: video stream ready (${data.streamClient}, ${data.videoContentLength} bytes)")
                        stream
                    }
                }.also { if (it == null) Timber.tag(TAG).w("$videoId: video stream timed out") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "$videoId: no video stream")
                null
            }?.also { streams[videoId] = it }
        }

    /** The video's audio, for playing it in place of the song's. */
    suspend fun audioStream(context: Context, videoId: String, quality: AudioQuality): InnerTubeXPlayer.PlaybackData? =
        withContext(Dispatchers.IO) {
            // Resolving takes seconds, so a stream that just worked is used again if it is the quality wanted.
            val bestWanted =
                quality == AudioQuality.OPUS || quality == AudioQuality.HIGH ||
                    (quality == AudioQuality.AUTO && !connectivity(context).isActiveNetworkMetered)
            heard.remove(videoId)?.let { (data, at) ->
                if (bestWanted && System.currentTimeMillis() - at < REUSE_STREAM_MS) return@withContext data
            }
            try {
                withTimeoutOrNull(STREAM_TIMEOUT_MS) {
                    withWorkingClient(context, videoId, ContentHints(), quality) { data ->
                        probe(audioOf(data))
                        data
                    }
                }.also { if (it == null) Timber.tag(TAG).w("$videoId: audio stream timed out") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "$videoId: no audio stream")
                null
            }
        }

    /** Runs [use] on a resolved stream. If the server refuses it, the same is tried through another YouTube client. */
    private suspend fun <T> withWorkingClient(
        context: Context,
        videoId: String,
        hints: ContentHints,
        quality: AudioQuality = AudioQuality.OPUS,
        use: suspend (InnerTubeXPlayer.PlaybackData) -> T,
    ): T {
        var attempt = 1
        while (true) {
            val data = playbackData(context, videoId, hints, quality).getOrThrow()
            try {
                return use(data)
            } catch (e: IOException) {
                Timber.tag(TAG).w("$videoId: ${data.streamClient} stream failed (${e.message})")
                if (attempt++ >= MAX_CLIENTS) throw e
                InnerTubeXPlayer.markStreamClientFailed(videoId, data.streamClient)
            }
        }
    }

    private fun probe(stream: VideoStream) {
        val source = videoStreamDataSourceFactory(stream).createDataSource()
        try {
            source.open(DataSpec.Builder().setUri(stream.url).setLength(1).build())
        } finally {
            source.close()
        }
    }

    private suspend fun find(context: Context, song: MediaMetadata): MusicVideoState {
        Timber.tag(TAG).d("looking for a video for ${song.id}: ${song.title}")
        val hints = ContentHints(isExplicit = song.explicit)
        val original = playbackData(context, song.id, hints).getOrThrow()
        // The queue does not always know the type; the player response does.
        val type = original.videoDetails?.musicVideoType
        if (type == PRIVATE_TRACK) return MusicVideoState.Unavailable
        if (type != null && type != ART_TRACK) return MusicVideoState.Ready(song.id, emptyList())

        val duration = song.duration.takeIf { it > 0 } ?: original.videoDetails?.lengthSeconds?.toIntOrNull() ?: 0
        if (duration > MAX_SONG_SEC) return MusicVideoState.Unavailable

        val artists = song.artists.map { it.name }
        val query = "${song.title} ${artists.firstOrNull().orEmpty()}".trim()
        var results = search(query, song.id)
        var ranked = VideoCandidates.rank(song.title, artists, duration, results)
        if (ranked.size < MAX_CANDIDATES) {
            results = (results + search("$query official video", song.id)).distinctBy { it.id }
            ranked = VideoCandidates.rank(song.title, artists, duration, results)
        }
        val candidates = ranked.take(MAX_CANDIDATES)
        Timber.tag(TAG).d("${results.size} results, trying ${candidates.map { "${it.id} ${it.title}" }}")
        if (candidates.isEmpty()) {
            results.forEach { Timber.tag(TAG).d("skipped ${it.id} ${it.title} (${it.durationSec}s, song ${duration}s)") }
            return MusicVideoState.Unavailable
        }

        return compare(context, song.id, hints, candidates)
    }

    /** Checks the candidates by ear, doing as much as possible side by side because decoding takes a while. */
    private suspend fun compare(
        context: Context,
        songId: String,
        songHints: ContentHints,
        candidates: List<VideoCandidate>,
    ): MusicVideoState =
        coroutineScope {
            val songPrint = async { fingerprint(context, songId, songHints) }
            // The first candidate is usually right, so its picture is fetched ahead of the verdict.
            // It runs outside this scope so that the answer does not wait for it.
            val firstStream = scope.launch { videoStream(context, candidates.first().id) }
            var error: Exception? = null
            for (candidate in candidates) {
                ensureActive()
                try {
                    val videoPrint = fingerprint(context, candidate.id, ContentHints())
                    val original = songPrint.await()
                    val task = currentCoroutineContext().job
                    val started = System.currentTimeMillis()
                    val match =
                        AudioAligner.align(
                            original,
                            videoPrint,
                            onCoverage = { Timber.tag(TAG).d("${candidate.id}: ${(it * 100).toInt()}% of the song matched") },
                        ) { task.ensureActive() }
                    Timber.tag(TAG).d("$songId vs ${candidate.id} in ${System.currentTimeMillis() - started} ms: $match")
                    if (match != null) {
                        if (candidate != candidates.first()) firstStream.cancel()
                        songPrint.cancel()
                        return@coroutineScope MusicVideoState.Ready(candidate.id, match.segments)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Timber.tag(TAG).w("could not check ${candidate.id}: $e")
                    error = e
                }
            }
            firstStream.cancel()
            songPrint.cancel()
            // A candidate that could not be checked might still be the right one.
            if (error != null) MusicVideoState.Failed else MusicVideoState.NoMatch
        }

    private suspend fun search(query: String, songId: String): List<VideoCandidate> =
        YouTube
            .search(query, YouTube.SearchFilter.FILTER_VIDEO)
            .getOrThrow()
            .items
            .filterIsInstance<SongItem>()
            .filter { it.id != songId }
            .map { item ->
                VideoCandidate(
                    id = item.id,
                    title = item.title,
                    artists = item.artists.map { it.name },
                    durationSec = item.duration,
                    isOfficial = item.musicVideoType == "MUSIC_VIDEO_TYPE_OMV",
                )
            }

    private suspend fun playbackData(
        context: Context,
        videoId: String,
        hints: ContentHints,
        quality: AudioQuality = AudioQuality.OPUS,
    ) =
        InnerTubeXPlayer.playerResponseForPlayback(
            videoId,
            audioQuality = quality,
            connectivityManager = connectivity(context),
            contentHints = hints,
        )

    private suspend fun fingerprint(context: Context, videoId: String, hints: ContentHints): Fingerprint {
        val directory = File(context.cacheDir, "musicvideo").apply { mkdirs() }
        val file = File.createTempFile("audio", ".tmp", directory)
        try {
            var started = System.currentTimeMillis()
            Timber.tag(TAG).d("$videoId: downloading audio")
            withWorkingClient(context, videoId, hints) {
                download(it, file)
                heard[videoId] = it to System.currentTimeMillis()
            }
            Timber.tag(TAG).d("$videoId: ${file.length() / 1024} KB in ${System.currentTimeMillis() - started} ms, decoding")
            started = System.currentTimeMillis()
            val builder = FingerprintBuilder()
            val task = currentCoroutineContext().job
            decodeForMatching(file.absolutePath, checkCancelled = { task.ensureActive() }, sink = builder::push)
            val print = builder.build()
            Timber.tag(TAG).d("$videoId: decoded ${print.frames / 20} s in ${System.currentTimeMillis() - started} ms")
            check(print.frames > 0) { "no audio decoded for $videoId" }
            return print
        } finally {
            file.delete()
        }
    }

    private suspend fun download(data: InnerTubeXPlayer.PlaybackData, out: File) {
        val stream = audioOf(data)
        val source = videoStreamDataSourceFactory(stream).createDataSource()
        try {
            source.open(DataSpec.Builder().setUri(stream.url).build())
            out.outputStream().use { sink ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = source.read(buffer, 0, buffer.size)
                    if (read == C.RESULT_END_OF_INPUT) break
                    sink.write(buffer, 0, read)
                    total += read
                    check(total <= MAX_AUDIO_BYTES) { "audio too large to compare" }
                }
            }
        } finally {
            source.close()
        }
    }

    private fun audioOf(data: InnerTubeXPlayer.PlaybackData) =
        VideoStream(
            url = data.streamUrl,
            headers = data.streamHeaders,
            chunkSize = chunkSizeFor(data, data.format.contentLength),
            contentLength = data.format.contentLength,
            expiresAtMillis = 0L,
        )

    private fun publish(songId: String, state: MusicVideoState) = mutableStates.update { it + (songId to state) }

    private fun connectivity(context: Context) = requireNotNull(context.getSystemService(ConnectivityManager::class.java))

    private fun preferences(context: Context) = context.getSharedPreferences("music_videos", Context.MODE_PRIVATE)

    // Stored as "videoId|songStart:offset,songStart:offset".
    private fun save(context: Context, songId: String, match: MusicVideoState.Ready) {
        val segments = match.segments.joinToString(",") { "${it.songStartMs}:${it.offsetMs}" }
        preferences(context).edit().putString(songId, "${match.videoId}|$segments").apply()
    }

    private fun load(context: Context, songId: String): MusicVideoState.Ready? {
        val saved = preferences(context).getString(songId, null) ?: return null
        return runCatching {
            val videoId = saved.substringBefore('|')
            val segments =
                saved
                    .substringAfter('|')
                    .split(',')
                    .filter { it.isNotEmpty() }
                    .map { VideoSegment(it.substringBefore(':').toLong(), it.substringAfter(':').toLong()) }
            MusicVideoState.Ready(videoId, segments)
        }.getOrNull()
    }
}

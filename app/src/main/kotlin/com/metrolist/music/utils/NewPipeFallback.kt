package com.metrolist.music.utils

import com.metrolist.innertube.YouTube
import com.metrolist.music.constants.AudioQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.util.concurrent.TimeUnit

/** Second stream extractor, used only when InnerTubeX cannot give a working stream. */
internal object NewPipeFallback {
    const val CLIENT_NAME = "NEWPIPE"
    private const val WEB_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

    data class Result(
        val stream: AudioStream,
        val headers: Map<String, String>,
    )

    /** An HTTP client that follows the app's proxy settings. */
    fun httpClient(): OkHttpClient =
        OkHttpClient
            .Builder()
            .callTimeout(10, TimeUnit.SECONDS)
            .proxy(YouTube.proxy)
            .proxyAuthenticator { _, response ->
                YouTube.proxyAuth?.let { auth ->
                    response.request
                        .newBuilder()
                        .header("Proxy-Authorization", auth)
                        .build()
                } ?: response.request
            }.build()

    private val downloader =
        object : Downloader() {
            override fun execute(request: Request): Response {
                val method = request.httpMethod()
                val body = request.dataToSend()?.toRequestBody() ?: if (method == "POST") ByteArray(0).toRequestBody() else null
                val builder =
                    okhttp3.Request
                        .Builder()
                        .url(request.url())
                        .method(method, body)
                        .header("User-Agent", WEB_USER_AGENT)
                request.headers().forEach { (name, values) ->
                    builder.removeHeader(name)
                    values.forEach { builder.addHeader(name, it) }
                }
                return httpClient().newCall(builder.build()).execute().use { response ->
                    Response(
                        response.code,
                        response.message,
                        response.headers.toMultimap(),
                        response.body?.string(),
                        response.request.url.toString(),
                    )
                }
            }
        }

    private val init by lazy { NewPipe.init(downloader) }

    suspend fun extract(
        videoId: String,
        quality: AudioQuality,
        metered: Boolean,
    ): Result? =
        runInterruptible(Dispatchers.IO) {
            init
            val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
            val playable =
                info.audioStreams.filter {
                    it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
                }
            // Avoid dubbed tracks when the original one is marked.
            val original =
                playable
                    .filter { it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL }
                    .ifEmpty { playable }
            val wantedMime =
                when (quality) {
                    AudioQuality.AAC -> "audio/mp4"
                    AudioQuality.OPUS -> "audio/webm"
                    else -> null
                }
            val candidates = original.filter { it.format?.mimeType == wantedMime }.ifEmpty { original }
            val low = quality == AudioQuality.LOW || (quality == AudioQuality.AUTO && metered)
            val stream =
                if (low) {
                    candidates.minByOrNull { it.averageBitrate }
                } else {
                    candidates.maxByOrNull { it.averageBitrate }
                } ?: return@runInterruptible null

            val url = stream.content
            val userAgent =
                if (YoutubeParsingHelper.isVisionOsStreamingUrl(url)) {
                    YoutubeParsingHelper.getVisionOsUserAgent(null)
                } else {
                    WEB_USER_AGENT
                }
            Result(stream, mapOf("User-Agent" to userAgent))
        }
}

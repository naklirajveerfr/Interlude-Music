@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.metrolist.music.video

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.metrolist.innertube.YouTube
import com.metrolist.music.utils.InnerTubeXPlayer
import okhttp3.OkHttpClient

private const val DEFAULT_CHUNK_BYTES = 1024 * 1024L

/** Small range requests are used whenever possible: YouTube slows down or refuses open-ended ones. */
fun chunkSizeFor(data: InnerTubeXPlayer.PlaybackData, contentLength: Long?): Long =
    when {
        (data.requireBoundedRange || data.useRangeChunks) && data.rangeChunkSizeBytes > 0L -> data.rangeChunkSizeBytes
        contentLength != null -> DEFAULT_CHUNK_BYTES
        else -> 0L
    }

/** A resolved YouTube stream. [chunkSize] is above zero when it is to be read in requests of that size. */
data class VideoStream(
    val url: String,
    val headers: Map<String, String>,
    val chunkSize: Long,
    val contentLength: Long?,
    val expiresAtMillis: Long,
)

fun videoStreamDataSourceFactory(stream: VideoStream): DataSource.Factory {
    val client =
        OkHttpClient
            .Builder()
            .proxy(YouTube.proxy)
            .proxyAuthenticator { _, response ->
                YouTube.proxyAuth?.let { auth ->
                    response.request.newBuilder().header("Proxy-Authorization", auth).build()
                } ?: response.request
            }.build()
    val upstream = OkHttpDataSource.Factory(client)
    return DataSource.Factory { ChunkedStreamDataSource(upstream.createDataSource(), stream) }
}

/** Reads one stream as a series of bounded range requests, so the caller sees a single continuous source. */
private class ChunkedStreamDataSource(
    private val upstream: DataSource,
    private val stream: VideoStream,
) : DataSource {
    private var spec: DataSpec? = null
    private var position = 0L
    private var end: Long? = null
    private var chunkRemaining = 0L
    private var open = false

    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        val resolved = dataSpec.withRequestHeaders(dataSpec.httpRequestHeaders + stream.headers)
        spec = resolved
        position = resolved.position
        end = if (resolved.length != C.LENGTH_UNSET.toLong()) resolved.position + resolved.length else stream.contentLength
        if (stream.chunkSize <= 0L) {
            open = true
            return upstream.open(resolved)
        }
        if (end != resolved.position) openChunk()
        return end?.let { it - resolved.position } ?: C.LENGTH_UNSET.toLong()
    }

    private fun openChunk() {
        val base = checkNotNull(spec)
        val length = end?.let { minOf(stream.chunkSize, it - position) } ?: stream.chunkSize
        chunkRemaining = length
        open = true
        upstream.open(base.buildUpon().setPosition(position).setLength(length).build())
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (stream.chunkSize <= 0L) return upstream.read(buffer, offset, length)
        if (length == 0) return 0
        while (true) {
            val limit = end
            if (limit != null && position >= limit) return C.RESULT_END_OF_INPUT
            val read = upstream.read(buffer, offset, length)
            if (read != C.RESULT_END_OF_INPUT) {
                position += read
                chunkRemaining -= read
                return read
            }
            // With an unknown total length, a chunk that comes back short is the last one.
            if (limit == null && chunkRemaining > 0L) return C.RESULT_END_OF_INPUT
            if (limit != null && chunkRemaining >= stream.chunkSize) return C.RESULT_END_OF_INPUT
            closeUpstream()
            openChunk()
        }
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        spec = null
        closeUpstream()
    }

    private fun closeUpstream() {
        if (!open) return
        open = false
        upstream.close()
    }
}

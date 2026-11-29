package com.metrolist.music.video

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import java.nio.ByteOrder

private const val PCM_FLOAT = 4
private const val STALL_MS = 10_000L

/**
 * Decodes a file's audio to mono for fingerprinting, as fast as the codec allows: its input queue is kept
 * full, so it never sits idle waiting for the next packet. Matching only listens below 6 kHz, so rates of
 * 32 kHz and up are halved to save work.
 */
fun decodeForMatching(
    path: String,
    checkCancelled: () -> Unit,
    sink: (samples: FloatArray, count: Int, sampleRate: Int) -> Unit,
) {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
        extractor.setDataSource(path)
        val track =
            (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("no audio track")
        val format = extractor.getTrackFormat(track)
        extractor.selectTrack(track)
        val decoder = MediaCodec.createDecoderByType(checkNotNull(format.getString(MediaFormat.KEY_MIME)))
        codec = decoder
        decoder.configure(format, null, null, 0)
        decoder.start()

        val info = MediaCodec.BufferInfo()
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var floatPcm = false
        var shorts = ShortArray(16_384)
        var floats = FloatArray(16_384)
        var mono = FloatArray(16_384)
        var held = 0f
        var heldCount = 0
        var inputDone = false
        var outputDone = false
        var lastProgress = SystemClock.elapsedRealtime()

        while (!outputDone) {
            checkCancelled()
            while (!inputDone) {
                val index = decoder.dequeueInputBuffer(0)
                if (index < 0) break
                val size = extractor.readSampleData(checkNotNull(decoder.getInputBuffer(index)), 0)
                if (size < 0) {
                    decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputDone = true
                } else {
                    decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                    extractor.advance()
                }
            }

            var index = decoder.dequeueOutputBuffer(info, 5_000)
            while (index != MediaCodec.INFO_TRY_AGAIN_LATER && !outputDone) {
                lastProgress = SystemClock.elapsedRealtime()
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val output = decoder.outputFormat
                    rate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    floatPcm = output.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        output.getInteger(MediaFormat.KEY_PCM_ENCODING) == PCM_FLOAT
                } else if (index >= 0) {
                    if (info.size > 0) {
                        val bytes = checkNotNull(decoder.getOutputBuffer(index))
                        bytes.position(info.offset)
                        bytes.limit(info.offset + info.size)
                        bytes.order(ByteOrder.nativeOrder())
                        // Copying a whole buffer at once is far quicker than reading it sample by sample.
                        val values: Int
                        if (floatPcm) {
                            val view = bytes.asFloatBuffer()
                            values = view.remaining()
                            if (values > floats.size) floats = FloatArray(values)
                            view.get(floats, 0, values)
                        } else {
                            val view = bytes.asShortBuffer()
                            values = view.remaining()
                            if (values > shorts.size) shorts = ShortArray(values)
                            view.get(shorts, 0, values)
                        }
                        val frames = values / channels
                        val factor = if (rate >= 32_000) 2 else 1
                        if (frames > mono.size) mono = FloatArray(frames)
                        val scale = if (floatPcm) 1f / (channels * factor) else 1f / (32768f * channels * factor)
                        var count = 0
                        var at = 0
                        for (frame in 0 until frames) {
                            for (channel in 0 until channels) {
                                held += if (floatPcm) floats[at] else shorts[at].toFloat()
                                at++
                            }
                            if (++heldCount >= factor) {
                                mono[count++] = held * scale
                                held = 0f
                                heldCount = 0
                            }
                        }
                        if (count > 0) sink(mono, count, rate / factor)
                    }
                    decoder.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                }
                if (!outputDone) index = decoder.dequeueOutputBuffer(info, 0)
            }
            check(SystemClock.elapsedRealtime() - lastProgress < STALL_MS) { "audio decoder stalled" }
        }
    } finally {
        runCatching { codec?.stop() }
        codec?.release()
        extractor.release()
    }
}

package com.metrolist.music.video

import com.metrolist.music.automix.Fft
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

private const val FRAME_SEC = 0.05
private const val BANDS = 24

/** From [songStartMs] of the song onwards, the video shows that moment at song position + [offsetMs]. */
data class VideoSegment(val songStartMs: Long, val offsetMs: Long)

/** An empty segment list means the video's timeline is the song's own. */
fun videoPositionMs(segments: List<VideoSegment>, songMs: Long): Long {
    val segment = segments.lastOrNull { it.songStartMs <= songMs } ?: segments.firstOrNull()
    return songMs + (segment?.offsetMs ?: 0L)
}

/** The reverse of [videoPositionMs]. While the video shows something the song lacks, the song waits. */
fun songPositionMs(segments: List<VideoSegment>, videoMs: Long): Long {
    if (segments.isEmpty()) return videoMs
    var index = segments.indexOfLast { it.songStartMs + it.offsetMs <= videoMs }
    if (index < 0) index = 0
    val position = videoMs - segments[index].offsetMs
    val next = segments.getOrNull(index + 1)
    return (if (next != null) minOf(position, next.songStartMs) else position).coerceAtLeast(0L)
}

data class Alignment(val segments: List<VideoSegment>, val coverage: Float)

/** [data] holds [frames] unit-length vectors of band energies, one every 50 ms. Silent frames are all zero. */
class Fingerprint(val data: FloatArray, val frames: Int)

/** Turns mono PCM, pushed in order, into a [Fingerprint]. Independent of the sample rate. */
class FingerprintBuilder {
    private var rate = 0
    private var size = 0
    private lateinit var fft: Fft
    private lateinit var window: FloatArray
    private lateinit var buffer: FloatArray
    private lateinit var re: FloatArray
    private lateinit var im: FloatArray
    private lateinit var bandEdges: IntArray
    private var filled = 0
    private var bufferStart = 0L
    private var frames = 0
    private var features = FloatArray(BANDS * 1024)
    private val loud = ArrayList<Float>()

    private fun setUp(sampleRate: Int) {
        rate = sampleRate
        size = if (sampleRate >= 32_000) 4096 else 2048
        fft = Fft(size)
        window = FloatArray(size) { (0.5 - 0.5 * cos(2.0 * PI * it / (size - 1))).toFloat() }
        buffer = FloatArray(size)
        re = FloatArray(size)
        im = FloatArray(size)
        bandEdges = IntArray(BANDS + 1) {
            val hz = 100.0 * (6000.0 / 100.0).pow(it.toDouble() / BANDS)
            (hz * size / sampleRate).roundToInt().coerceIn(1, size / 2 - 1)
        }
    }

    // Computed from the frame number so rounding never accumulates at rates like 22050 Hz.
    private fun frameStart(frame: Int): Long = (frame * FRAME_SEC * rate).roundToLong()

    fun push(mono: FloatArray, count: Int, sampleRate: Int) {
        if (rate == 0) setUp(sampleRate)
        var taken = 0
        while (taken < count) {
            val step = minOf(size - filled, count - taken)
            System.arraycopy(mono, taken, buffer, filled, step)
            filled += step
            taken += step
            if (filled == size) {
                addFrame()
                val hop = (frameStart(frames) - bufferStart).toInt()
                System.arraycopy(buffer, hop, buffer, 0, size - hop)
                filled = size - hop
                bufferStart += hop
            }
        }
    }

    private fun addFrame() {
        var energy = 0.0
        for (i in 0 until size) {
            energy += (buffer[i] * buffer[i]).toDouble()
            re[i] = buffer[i] * window[i]
            im[i] = 0f
        }
        fft.transform(re, im)
        if ((frames + 1) * BANDS > features.size) features = features.copyOf(features.size * 2)
        for (band in 0 until BANDS) {
            val from = bandEdges[band]
            val to = maxOf(bandEdges[band + 1], from + 1)
            var power = 0f
            for (k in from until to) power += re[k] * re[k] + im[k] * im[k]
            features[frames * BANDS + band] = ln(1e-4f + power / (to - from))
        }
        loud.add(sqrt(energy / size).toFloat())
        frames++
    }

    fun build(): Fingerprint {
        val data = features.copyOf(frames * BANDS)
        if (frames == 0) return Fingerprint(data, 0)
        val typical = loud.sorted()[frames / 2]
        val audible = BooleanArray(frames) { loud[it] > 0.05f * typical && loud[it] > 1e-4f }
        // Remove each band's usual level, otherwise any two songs look alike because bass is always strongest.
        val mean = FloatArray(BANDS)
        var count = 0
        for (f in 0 until frames) {
            if (!audible[f]) continue
            count++
            for (b in 0 until BANDS) mean[b] += data[f * BANDS + b]
        }
        if (count > 0) for (b in 0 until BANDS) mean[b] /= count.toFloat()
        for (f in 0 until frames) {
            val at = f * BANDS
            var frameMean = 0f
            for (b in 0 until BANDS) {
                data[at + b] -= mean[b]
                frameMean += data[at + b]
            }
            frameMean /= BANDS
            var norm = 0f
            for (b in 0 until BANDS) {
                data[at + b] -= frameMean
                norm += data[at + b] * data[at + b]
            }
            val scale = if (audible[f] && norm > 1e-6f) 1f / sqrt(norm) else 0f
            for (b in 0 until BANDS) data[at + b] *= scale
        }
        return Fingerprint(data, frames)
    }
}

/**
 * Finds where each part of the song is heard in the video's audio. The song is cut into overlapping
 * windows, each window is slid along the whole video, and the cheapest path through the best positions
 * is kept, so intros and mid-video breaks show up as changes of offset.
 */
object AudioAligner {
    private const val WINDOW = 200 // 10 s
    private const val STEP = 100
    private const val CANDIDATES = 6
    private const val COARSE = 4 // frames averaged together for the first, rough pass
    private const val ROUGH_CANDIDATES = 12
    private const val PEAK_SPACING = 20
    private const val MIN_CANDIDATE = 0.35f
    private const val MIN_MATCH = 0.5f
    private const val MIN_COVERAGE = 0.5f
    private const val JUMP_PENALTY = 0.25f
    private const val SAME_LAG = 3

    private class Peak(val lag: Int, val score: Float)

    private class Window(val start: Int, val peaks: List<Peak>)

    private class Run(val lags: MutableList<Int>, val firstStart: Int, var lastStart: Int) {
        val lag: Int get() = lags.sorted()[lags.size / 2]
    }

    /** Returns null when the two are not the same recording for most of the song. */
    fun align(
        song: Fingerprint,
        video: Fingerprint,
        onCoverage: (Float) -> Unit = {},
        checkCancelled: () -> Unit = {},
    ): Alignment? {
        val length = minOf(WINDOW, song.frames, video.frames)
        if (length < WINDOW / 4) return null

        val roughSong = coarsen(song)
        val roughVideo = coarsen(video)
        var usable = 0
        val windows = ArrayList<Window>()
        var start = 0
        while (start + length <= song.frames) {
            checkCancelled()
            if (audibleShare(song, start, length) >= 0.5f) {
                usable++
                val peaks = findPeaks(song, video, roughSong, roughVideo, start, length)
                if (peaks.isNotEmpty()) windows.add(Window(start, peaks))
            }
            start += STEP
        }
        if (usable == 0 || windows.isEmpty()) return null

        val path = bestPath(windows)
        val matched = path.indices.filter { path[it].score >= MIN_MATCH }
        val coverage = matched.size.toFloat() / usable
        onCoverage(coverage)
        if (coverage < MIN_COVERAGE) return null

        val runs = ArrayList<Run>()
        for (i in matched) {
            val lag = path[i].lag
            val current = runs.lastOrNull()
            if (current != null && abs(current.lag - lag) <= SAME_LAG) {
                current.lags.add(lag)
                current.lastStart = windows[i].start
            } else {
                runs.add(Run(mutableListOf(lag), windows[i].start, windows[i].start))
            }
        }
        // A single window on its own offset is more likely a repeated chorus than a real cut.
        val solid = runs.filter { it.lags.size >= 2 }.ifEmpty { runs }
        val merged = ArrayList<Run>()
        for (run in solid) {
            val previous = merged.lastOrNull()
            if (previous != null && abs(previous.lag - run.lag) <= SAME_LAG) {
                previous.lags.addAll(run.lags)
                previous.lastStart = run.lastStart
            } else {
                merged.add(run)
            }
        }

        val segments = ArrayList<VideoSegment>()
        merged.forEachIndexed { index, run ->
            val from =
                if (index == 0) {
                    0
                } else {
                    val previous = merged[index - 1]
                    boundary(song, video, previous.lag, run.lag, previous.lastStart, run.firstStart + length)
                }
            segments.add(VideoSegment(frameMs(from), frameMs(run.lag)))
        }
        return Alignment(segments, coverage)
    }

    private fun frameMs(frame: Int): Long = (frame * FRAME_SEC * 1000).roundToLong()

    private fun audibleShare(print: Fingerprint, start: Int, length: Int): Float {
        var audible = 0
        for (f in start until start + length) {
            for (b in 0 until BANDS) {
                if (print.data[f * BANDS + b] != 0f) {
                    audible++
                    break
                }
            }
        }
        return audible.toFloat() / length
    }

    private fun similarity(song: Fingerprint, video: Fingerprint, songFrame: Int, videoFrame: Int): Float {
        if (videoFrame < 0 || videoFrame >= video.frames) return 0f
        var sum = 0f
        val a = songFrame * BANDS
        val b = videoFrame * BANDS
        for (i in 0 until BANDS) sum += song.data[a + i] * video.data[b + i]
        return sum
    }

    private fun coarsen(print: Fingerprint): Fingerprint {
        val frames = print.frames / COARSE
        val data = FloatArray(frames * BANDS)
        for (f in 0 until frames) {
            val at = f * BANDS
            for (step in 0 until COARSE) {
                for (b in 0 until BANDS) data[at + b] += print.data[(f * COARSE + step) * BANDS + b]
            }
            var norm = 0f
            for (b in 0 until BANDS) norm += data[at + b] * data[at + b]
            if (norm > 1e-6f) {
                val scale = 1f / sqrt(norm)
                for (b in 0 until BANDS) data[at + b] *= scale
            }
        }
        return Fingerprint(data, frames)
    }

    private fun windowScore(song: Fingerprint, video: Fingerprint, start: Int, position: Int, length: Int): Float {
        val a = song.data
        val b = video.data
        val from = start * BANDS
        val to = position * BANDS
        var sum = 0f
        for (i in 0 until length * BANDS) sum += a[from + i] * b[to + i]
        return sum / length
    }

    private fun strongest(scores: FloatArray, count: Int, spacing: Int, minimum: Float): List<Int> {
        val picked = ArrayList<Int>(count)
        while (picked.size < count) {
            var best = -1
            var bestScore = minimum
            for (i in scores.indices) {
                if (scores[i] > bestScore) {
                    best = i
                    bestScore = scores[i]
                }
            }
            if (best < 0) break
            picked.add(best)
            for (i in maxOf(0, best - spacing)..minOf(scores.size - 1, best + spacing)) scores[i] = -Float.MAX_VALUE
        }
        return picked
    }

    // A rough pass over averaged frames picks the promising places, and only those are scored in full.
    // Comparing every position in full is far too slow on a phone.
    private fun findPeaks(
        song: Fingerprint,
        video: Fingerprint,
        roughSong: Fingerprint,
        roughVideo: Fingerprint,
        start: Int,
        length: Int,
    ): List<Peak> {
        val positions = video.frames - length + 1
        val roughLength = length / COARSE
        val roughStart = start / COARSE
        val rough = FloatArray(roughVideo.frames - roughLength + 1) { windowScore(roughSong, roughVideo, roughStart, it, roughLength) }
        val scores = FloatArray(positions) { -Float.MAX_VALUE }
        for (place in strongest(rough, ROUGH_CANDIDATES, PEAK_SPACING / COARSE, -Float.MAX_VALUE)) {
            val centre = place * COARSE
            for (position in maxOf(0, centre - COARSE)..minOf(positions - 1, centre + COARSE)) {
                scores[position] = windowScore(song, video, start, position, length)
            }
        }
        val exact = scores.copyOf()
        return strongest(scores, CANDIDATES, PEAK_SPACING, MIN_CANDIDATE).map { Peak(it - start, exact[it]) }
    }

    // Viterbi: highest total similarity, paying a penalty every time the offset changes.
    private fun bestPath(windows: List<Window>): List<Peak> {
        val back = Array(windows.size) { IntArray(windows[it].peaks.size) }
        var totals = FloatArray(windows[0].peaks.size) { windows[0].peaks[it].score }
        for (w in 1 until windows.size) {
            val previous = windows[w - 1].peaks
            val peaks = windows[w].peaks
            val next = FloatArray(peaks.size)
            for (j in peaks.indices) {
                var best = -Float.MAX_VALUE
                for (i in previous.indices) {
                    val penalty = if (abs(previous[i].lag - peaks[j].lag) <= SAME_LAG) 0f else JUMP_PENALTY
                    if (totals[i] - penalty > best) {
                        best = totals[i] - penalty
                        back[w][j] = i
                    }
                }
                next[j] = best + peaks[j].score
            }
            totals = next
        }
        var choice = totals.indices.maxByOrNull { totals[it] } ?: 0
        val path = ArrayList<Peak>(windows.size)
        for (w in windows.indices.reversed()) {
            path.add(windows[w].peaks[choice])
            choice = back[w][choice]
        }
        path.reverse()
        return path
    }

    // The song frame at which switching from one offset to the next explains the audio best.
    private fun boundary(song: Fingerprint, video: Fingerprint, before: Int, after: Int, from: Int, to: Int): Int {
        val end = minOf(to, song.frames)
        var gain = 0f
        var bestGain = 0f
        var best = from
        for (f in from until end) {
            gain += similarity(song, video, f, f + before) - similarity(song, video, f, f + after)
            if (gain > bestGain) {
                bestGain = gain
                best = f + 1
            }
        }
        return best
    }
}

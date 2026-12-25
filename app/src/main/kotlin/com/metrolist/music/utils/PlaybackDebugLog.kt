/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.utils

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import java.util.concurrent.ArrayBlockingQueue

/** A single playback debug log entry. */
data class PlaybackDebugEntry(
    val time: Long = System.currentTimeMillis(),
    val message: String,
)

/**
 * Holds recent playback debug log entries.
 * MusicService writes here; the Compose overlay reads from here.
 */
object PlaybackDebugLog {
    private val entries = ArrayBlockingQueue<PlaybackDebugEntry>(200)

    /** Adds a new log entry. Keeps only the most recent 200. */
    fun add(message: String) {
        entries.offer(PlaybackDebugEntry(message = message))
    }

    /** Returns the current entries, newest first. */
    fun snapshot(): List<PlaybackDebugEntry> = entries.toList().reversed()

    fun clear() {
        entries.clear()
    }
}

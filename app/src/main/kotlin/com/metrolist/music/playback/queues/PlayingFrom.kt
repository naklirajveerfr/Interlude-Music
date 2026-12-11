/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.queues

object PlayingFrom {
    const val RADIO = "radio"

    /** An album whose id is not known up front, the playing song's album is used. */
    const val CURRENT_ALBUM = "album"

    /** The screen to open for [source], or null when the queue itself should be shown. */
    fun route(
        source: String?,
        queueTitle: String?,
        albumTitle: String?,
        albumId: String?,
    ): String? {
        val album = albumId?.let { "album/$it" }
        return when (source) {
            RADIO -> null
            CURRENT_ALBUM -> album
            null -> album.takeIf { queueTitle == null || queueTitle == albumTitle }
            else -> source
        }
    }
}

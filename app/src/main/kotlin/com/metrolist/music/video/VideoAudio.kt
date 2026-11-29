package com.metrolist.music.video

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import java.util.concurrent.ConcurrentHashMap

/**
 * A queue item can play its music video's audio instead of its own. It stays the same song (same media id,
 * title and lyrics); only its cache key changes, which is what the player loads audio by.
 */
object VideoAudio {
    private const val PREFIX = "mv:"

    private val segments = ConcurrentHashMap<String, List<VideoSegment>>()
    private val failed = ConcurrentHashMap.newKeySet<String>()

    fun key(videoId: String): String = PREFIX + videoId

    fun videoIdFromKey(key: String): String? = if (key.startsWith(PREFIX)) key.removePrefix(PREFIX) else null

    fun remember(songId: String, timeline: List<VideoSegment>) {
        segments[songId] = timeline
    }

    fun timeline(songId: String): List<VideoSegment> = segments[songId].orEmpty()

    /** A song whose video audio would not play is left on its own audio until "Video" is selected again. */
    fun markFailed(songId: String) {
        failed.add(songId)
    }

    fun hasFailed(songId: String): Boolean = songId in failed

    fun forgetFailure(songId: String) {
        failed.remove(songId)
    }
}

/** The video whose audio this item plays, or null when it plays the song's own. */
val MediaItem.videoAudioId: String?
    get() = localConfiguration?.customCacheKey?.let(VideoAudio::videoIdFromKey)

/**
 * Where the song is, given a time on the player's timeline. The two differ only while video audio plays,
 * and anything timed to the song, such as lyrics, has to use this.
 */
fun Player.songPosition(timelineMs: Long = currentPosition): Long {
    val item = currentMediaItem
    if (item?.videoAudioId == null) return timelineMs
    return songPositionMs(VideoAudio.timeline(item.mediaId), timelineMs)
}

/** The reverse of [songPosition]: where to seek to reach [songMs] of the song. */
fun Player.timelinePosition(songMs: Long): Long {
    val item = currentMediaItem
    if (item?.videoAudioId == null) return songMs
    return videoPositionMs(VideoAudio.timeline(item.mediaId), songMs).coerceAtLeast(0L)
}

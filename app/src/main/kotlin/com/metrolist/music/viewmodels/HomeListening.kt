/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.viewmodels

import com.metrolist.music.db.MusicDatabase
import com.metrolist.music.db.entities.Artist
import com.metrolist.music.db.entities.Song
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalDateTime

enum class DayPart {
    MORNING,
    AFTERNOON,
    EVENING,
    LATE_NIGHT,
    ;

    companion object {
        fun of(hour: Int) =
            when (hour) {
                in 5..11 -> MORNING
                in 12..16 -> AFTERNOON
                in 17..21 -> EVENING
                else -> LATE_NIGHT
            }
    }
}

/** Listening over the last 7 days. */
data class WeekStats(
    val minutes: Long,
    val topSong: Song?,
    val topArtist: Artist?,
    /** Listening time for each of the 7 days, oldest first and today last. */
    val dailyMillis: List<Long>,
)

internal suspend fun loadWeekStats(database: MusicDatabase): WeekStats? {
    val firstDay = LocalDate.now().minusDays(6)
    val from = firstDay.atStartOfDay()
    val events = database.eventsSince(from)
    val minutes = events.sumOf { it.playTime } / 60_000
    if (minutes < 1) return null
    val topSongId =
        events.groupBy { it.songId }
            .maxByOrNull { (_, plays) -> plays.sumOf { it.playTime } }
            ?.key
    val byDay = events.groupBy { it.timestamp.toLocalDate() }
    val dailyMillis = List(7) { day -> byDay[firstDay.plusDays(day.toLong())].orEmpty().sumOf { it.playTime } }
    return WeekStats(
        minutes = minutes,
        topSong = topSongId?.let { database.song(it).first() },
        topArtist = database.mostPlayedArtists(from, limit = 1).first().firstOrNull(),
        dailyMillis = dailyMillis,
    )
}

/** Songs most played at this time of day over the last 90 days, most played first. */
internal suspend fun loadTimeOfDaySongs(
    database: MusicDatabase,
    part: DayPart,
): List<Song> =
    database.eventsSince(LocalDateTime.now().minusDays(90))
        .filter { DayPart.of(it.timestamp.hour) == part }
        .groupBy { it.songId }
        .entries
        .sortedByDescending { (_, plays) -> plays.sumOf { it.playTime } }
        .take(40)
        .mapNotNull { database.song(it.key).first() }

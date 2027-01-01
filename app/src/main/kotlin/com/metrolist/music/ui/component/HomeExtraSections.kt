/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.metrolist.innertube.models.SongItem
import com.metrolist.music.R
import com.metrolist.music.db.entities.Song
import com.metrolist.music.ui.utils.resize
import com.metrolist.music.viewmodels.WeekStats
import java.util.Locale
import java.time.format.TextStyle
import java.time.LocalDate
import com.metrolist.music.viewmodels.DayPart
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FollowedSongCards(
    songs: List<SongItem>,
    onClick: (SongItem) -> Unit,
    onLongClick: (SongItem) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(songs, key = { "home_followed_${it.id}" }) { song ->
            Column(
                modifier =
                    Modifier
                        .width(140.dp)
                        .combinedClickable(onClick = { onClick(song) }, onLongClick = { onLongClick(song) }),
            ) {
                AsyncImage(
                    model = song.thumbnail.resize(544, 544),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(14.dp)),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artists.joinToString { it.name },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun WeekStatsCard(
    stats: WeekStats,
    onClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(stringResource(R.string.your_week), style = MaterialTheme.typography.labelLarge)
            Text(
                text = stats.minutes.toString(),
                fontSize = 88.sp,
                lineHeight = 92.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-3).sp,
                maxLines = 1,
            )
            Text(stringResource(R.string.week_minutes_label), style = MaterialTheme.typography.titleMedium)
            WeekBars(stats.dailyMillis)
            stats.topSong?.let { WeekRow(stringResource(R.string.week_top_song), it.song.title, it.thumbnailUrl) }
            stats.topArtist?.let { WeekRow(stringResource(R.string.week_top_artist), it.artist.name, it.artist.thumbnailUrl) }
        }
    }
}

@Composable
private fun WeekBars(dailyMillis: List<Long>) {
    val max = dailyMillis.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val today = LocalDate.now()
    val color = MaterialTheme.colorScheme.onSecondaryContainer
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
    ) {
        dailyMillis.forEachIndexed { index, millis ->
            val isToday = index == dailyMillis.lastIndex
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Box(contentAlignment = Alignment.BottomCenter, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            // A sliver stays visible for days with no listening
                            .height((64f * millis / max).coerceAtLeast(4f).dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(color.copy(alpha = if (isToday) 1f else 0.4f)),
                    )
                }
                Text(
                    text =
                        today
                            .minusDays((dailyMillis.lastIndex - index).toLong())
                            .dayOfWeek
                            .getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun WeekRow(
    label: String,
    value: String,
    imageUrl: String?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(top = 12.dp),
    ) {
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)),
        )
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(value, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TimeOfDayCard(
    title: String,
    dayPart: DayPart,
    songs: List<Song>,
    activeId: String?,
    onPlayAll: () -> Unit,
    onClick: (Song) -> Unit,
    onLongClick: (Song) -> Unit,
) {
    // Fixed dark-enough colours so the white text reads in both light and dark themes
    val (top, bottom) =
        when (dayPart) {
            DayPart.MORNING -> Color(0xFFC75B12) to Color(0xFF7A3208)
            DayPart.AFTERNOON -> Color(0xFFC4503E) to Color(0xFF6E2418)
            DayPart.EVENING -> Color(0xFF6B3FA0) to Color(0xFF33195A)
            DayPart.LATE_NIGHT -> Color(0xFF16336E) to Color(0xFF070F2B)
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.verticalGradient(listOf(top, bottom))),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.weight(1f))
            IconButton(onClick = onPlayAll) {
                Icon(painterResource(R.drawable.ic_widget_play), contentDescription = null, tint = Color.White)
            }
        }
        songs.forEach { song ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .combinedClickable(onClick = { onClick(song) }, onLongClick = { onLongClick(song) })
                        .padding(horizontal = 20.dp, vertical = 6.dp),
            ) {
                AsyncImage(
                    model = song.thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = song.song.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        fontWeight = if (song.id == activeId) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.artists.joinToString { it.name },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

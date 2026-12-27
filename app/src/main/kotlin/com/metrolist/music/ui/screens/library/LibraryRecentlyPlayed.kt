/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.metrolist.music.LocalDatabase
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.db.entities.Song
import com.metrolist.music.extensions.toMediaItem
import com.metrolist.music.models.toMediaMetadata
import com.metrolist.music.playback.LocalAwareDataSource
import com.metrolist.music.playback.queues.ListQueue
import com.metrolist.music.playback.queues.YouTubeQueue
import com.metrolist.music.ui.component.NavigationTitle

@Composable
fun LibraryRecentlyPlayed(modifier: Modifier = Modifier) {
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val songs by remember { database.recentlyPlayedSongs() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val rowState = rememberLazyListState()

    LaunchedEffect(songs.firstOrNull()?.id) {
        if (songs.isNotEmpty()) rowState.animateScrollToItem(0)
    }

    if (songs.isEmpty()) return

    Column(modifier.padding(bottom = 12.dp)) {
        NavigationTitle(title = stringResource(R.string.recently_played))
        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(songs, key = { it.id }) { song ->
                RecentSongCard(
                    song = song,
                    onClick = {
                        when {
                            song.id == playerConnection.mediaMetadata.value?.id -> playerConnection.togglePlayPause()
                            // Files on the device have no YouTube radio to continue with.
                            LocalAwareDataSource.isLocal(song.id) ->
                                playerConnection.playQueue(ListQueue(title = song.title, items = listOf(song.toMediaItem())))
                            else -> playerConnection.playQueue(YouTubeQueue.radio(song.toMediaMetadata()))
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun RecentSongCard(
    song: Song,
    onClick: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .width(96.dp)
                .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = song.song.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(16.dp)),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = song.song.title,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = song.orderedArtists.joinToString { it.name },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

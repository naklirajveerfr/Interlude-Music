package com.metrolist.music.ui.screens.search

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.metrolist.innertube.models.AlbumItem
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.WatchEndpoint
import com.metrolist.music.LocalNavController
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.models.toMediaMetadata
import com.metrolist.music.playback.queues.YouTubeQueue
import com.metrolist.music.ui.component.IconButton
import com.metrolist.music.ui.component.LocalMenuState
import com.metrolist.music.ui.component.NavigationTitle
import com.metrolist.music.ui.component.YouTubeListItem
import com.metrolist.music.ui.icons.painterResource
import com.metrolist.music.ui.menu.YouTubeSongMenu
import com.metrolist.music.viewmodels.ChartsViewModel
import com.metrolist.music.viewmodels.NewReleaseViewModel
import com.valentinilk.shimmer.shimmer

private val CoverSize = 136.dp
private const val ChartSongCount = 5

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchDiscover(
    newReleaseViewModel: NewReleaseViewModel = hiltViewModel(),
    chartsViewModel: ChartsViewModel = hiltViewModel(),
) {
    val navController = LocalNavController.current
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsStateWithLifecycle()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()

    val albums by newReleaseViewModel.newReleaseAlbums.collectAsStateWithLifecycle()
    val albumsLoaded by newReleaseViewModel.loadFinished.collectAsStateWithLifecycle()
    val chartsPage by chartsViewModel.chartsPage.collectAsStateWithLifecycle()
    val chartsError by chartsViewModel.error.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (chartsPage == null) chartsViewModel.loadCharts()
    }

    // Prefer a song chart, fall back to the music video chart
    val songs =
        chartsPage
            ?.sections
            ?.sortedBy { it.title == "Top music videos" }
            ?.firstNotNullOfOrNull { section ->
                section.items.filterIsInstance<SongItem>().ifEmpty { null }
            }?.distinctBy { it.id }
            ?.take(ChartSongCount)
            .orEmpty()

    Column(Modifier.fillMaxWidth()) {
        if (!albumsLoaded || albums.isNotEmpty()) {
            NavigationTitle(
                title = stringResource(R.string.new_release_albums),
                onClick = { navController.navigate("new_release") },
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (albums.isEmpty()) {
                    items(3) {
                        Placeholder(Modifier.size(CoverSize))
                    }
                } else {
                    items(albums.distinctBy { it.id }, key = { it.id }) { album ->
                        AlbumCover(album) { navController.navigate("album/${album.id}") }
                    }
                }
            }
        }

        val chartsLoading = chartsPage == null && chartsError == null
        if (chartsLoading || songs.isNotEmpty()) {
            NavigationTitle(
                title = stringResource(R.string.charts),
                onClick = { navController.navigate("charts_screen") },
            )
            if (chartsLoading) {
                repeat(ChartSongCount) {
                    Placeholder(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .height(52.dp),
                    )
                }
            }
            songs.forEachIndexed { index, song ->
                val showMenu = {
                    menuState.show {
                        YouTubeSongMenu(song = song, onDismiss = menuState::dismiss)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    if (song.id == mediaMetadata?.id) {
                                        playerConnection.togglePlayPause()
                                    } else {
                                        playerConnection.playQueue(
                                            YouTubeQueue(
                                                endpoint = WatchEndpoint(videoId = song.id),
                                                preloadItem = song.toMediaMetadata(),
                                            ),
                                        )
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showMenu()
                                },
                            ),
                ) {
                    Text(
                        text = "${index + 1}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 16.dp).width(20.dp),
                    )
                    YouTubeListItem(
                        item = song,
                        isActive = song.id == mediaMetadata?.id,
                        isPlaying = isPlaying,
                        isSwipeable = false,
                        trailingContent = {
                            IconButton(onClick = showMenu) {
                                Icon(painterResource(R.drawable.more_vert), contentDescription = null)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumCover(
    album: AlbumItem,
    onClick: () -> Unit,
) {
    Column(Modifier.width(CoverSize).clickable(onClick = onClick)) {
        AsyncImage(
            model = album.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .size(CoverSize)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
        )
        Text(
            text = album.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = album.artists.orEmpty().joinToString { it.name },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Placeholder(modifier: Modifier) {
    Box(
        modifier
            .shimmer()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
    )
}

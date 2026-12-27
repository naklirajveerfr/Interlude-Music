/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.metrolist.music.LocalNavController
import com.metrolist.music.LocalPlayerAwareWindowInsets
import com.metrolist.music.R
import com.metrolist.music.constants.AlbumViewTypeKey
import com.metrolist.music.constants.ChipSortTypeKey
import com.metrolist.music.constants.LibraryFilter
import com.metrolist.music.constants.LibraryViewType
import com.metrolist.music.constants.PlaylistViewTypeKey
import com.metrolist.music.ui.icons.painterResource
import com.metrolist.music.utils.rememberEnumPreference
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen() {
    val navController = LocalNavController.current
    var filterType by rememberEnumPreference(ChipSortTypeKey, LibraryFilter.LIBRARY)
    var libraryViewType by rememberEnumPreference(AlbumViewTypeKey, LibraryViewType.GRID)
    var playlistViewType by rememberEnumPreference(PlaylistViewTypeKey, LibraryViewType.GRID)

    // In the order of the pills, which is also the swipe order.
    val categories =
        listOf(
            LibraryFilter.LIBRARY to stringResource(R.string.filter_library),
            LibraryFilter.PLAYLISTS to stringResource(R.string.filter_playlists),
            LibraryFilter.SONGS to stringResource(R.string.filter_songs),
            LibraryFilter.ALBUMS to stringResource(R.string.filter_albums),
            LibraryFilter.ARTISTS to stringResource(R.string.filter_artists),
            LibraryFilter.PODCASTS to stringResource(R.string.filter_podcasts),
        )
    val pagerState =
        rememberPagerState(
            initialPage = categories.indexOfFirst { it.first == filterType }.coerceAtLeast(0),
        ) { categories.size }
    val pillsState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showLibrary: () -> Unit = { scope.launch { pagerState.animateScrollToPage(0) } }

    LaunchedEffect(pagerState.settledPage) {
        filterType = categories[pagerState.settledPage].first
    }
    // Keep the selected pill on screen, with the one before it peeking in.
    LaunchedEffect(pagerState.targetPage) {
        pillsState.animateScrollToItem((pagerState.targetPage - 1).coerceAtLeast(0))
    }

    val insets = LocalPlayerAwareWindowInsets.current

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(top = insets.asPaddingValues().calculateTopPadding()),
    ) {
        LazyRow(
            state = pillsState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            itemsIndexed(categories, key = { _, category -> category.first.name }) { index, category ->
                FilterChip(
                    // The icon sits inside the label: the chip's own icon slot leaves a fixed, wider gap.
                    label = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 2.dp),
                        ) {
                            Icon(
                                painter =
                                    painterResource(
                                        when (category.first) {
                                            LibraryFilter.LIBRARY -> R.drawable.library_music
                                            LibraryFilter.PLAYLISTS -> R.drawable.queue_music
                                            LibraryFilter.SONGS -> R.drawable.music_note
                                            LibraryFilter.ALBUMS -> R.drawable.album
                                            LibraryFilter.ARTISTS -> R.drawable.artist
                                            LibraryFilter.PODCASTS -> R.drawable.mic
                                        },
                                    ),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = category.second,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    },
                    selected = pagerState.targetPage == index,
                    onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                    colors =
                        FilterChipDefaults.filterChipColors(
                            containerColor =
                                MaterialTheme.colorScheme.primary
                                    .copy(alpha = 0.12f)
                                    .compositeOver(MaterialTheme.colorScheme.surfaceContainer),
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    shape = CircleShape,
                    border = null,
                    modifier = Modifier.height(36.dp),
                )
            }
        }

        // The pages start below the pills, so they must not leave room for the top bar again.
        CompositionLocalProvider(
            LocalPlayerAwareWindowInsets provides insets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        ) {
            HorizontalPager(
                state = pagerState,
                key = { categories[it].first.name },
                modifier = Modifier.weight(1f),
            ) { page ->
                when (categories[page].first) {
                    LibraryFilter.LIBRARY -> LibraryMixScreen(
                        navController = navController,
                        filterContent = {},
                        viewType = libraryViewType,
                        onViewTypeChange = { libraryViewType = it },
                    )
                    LibraryFilter.PLAYLISTS -> LibraryPlaylistsScreen(
                        navController = navController,
                        filterContent = {},
                        viewType = playlistViewType,
                        onViewTypeChange = { playlistViewType = it },
                    )
                    LibraryFilter.SONGS -> LibrarySongsScreen(navController, showLibrary)
                    LibraryFilter.ALBUMS -> LibraryAlbumsScreen(navController, showLibrary)
                    LibraryFilter.ARTISTS -> LibraryArtistsScreen(navController, showLibrary)
                    LibraryFilter.PODCASTS -> LibraryPodcastsScreen(navController, showLibrary)
                }
            }
        }
    }
}

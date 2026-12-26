/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.metrolist.music.R
import com.metrolist.music.constants.AppBarHeight
import com.metrolist.music.ui.icons.painterResource
import com.metrolist.music.ui.utils.fadingEdge

/**
 * Playlist page header styled like the artist page: full-width artwork that fades into the page,
 * a large name on top of it, then Play on the left and More + Shuffle on the right.
 *
 * @param artwork fills the artwork area
 * @param artworkOverlay drawn above the artwork without fading (e.g. an edit button)
 * @param details extra information shown under the buttons
 * @param artworkHeight portrait height of the artwork; square when null
 * @param fadeHeight how far up from its bottom edge the artwork fades into the page
 */
@Composable
fun PlaylistHeroHeader(
    name: String,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    artworkOverlay: @Composable BoxScope.() -> Unit = {},
    artworkHeight: Dp? = null,
    fadeHeight: Dp = 200.dp,
    details: @Composable ColumnScope.() -> Unit = {},
    artwork: @Composable BoxScope.() -> Unit,
) {
    val windowSize = LocalWindowInfo.current.containerDpSize
    val isLandscape = windowSize.width > windowSize.height
    val topInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding() + AppBarHeight

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                // Pull the header up so the artwork sits behind the status and app bars.
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val inset = topInset.roundToPx()
                    layout(placeable.width, (placeable.height - inset).coerceAtLeast(0)) {
                        placeable.place(0, -inset)
                    }
                }.padding(bottom = 16.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(
                        when {
                            isLandscape -> Modifier.height(280.dp)
                            artworkHeight != null -> Modifier.height(artworkHeight)
                            else -> Modifier.aspectRatio(1f)
                        },
                    ),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .fadingEdge(bottom = fadeHeight),
                content = artwork,
            )
            artworkOverlay()
            Text(
                text = name,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 16.dp, end = 72.dp, bottom = 4.dp),
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 12.dp),
        ) {
            OutlinedButton(
                onClick = onPlay,
                shape = CircleShape,
                modifier = Modifier.height(40.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.play),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(text = stringResource(R.string.play), fontSize = 14.sp)
            }

            Spacer(Modifier.weight(1f))

            OutlinedButton(
                onClick = onMore,
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.more_vert),
                    contentDescription = "More options",
                    modifier = Modifier.size(20.dp),
                )
            }

            androidx.compose.material3.IconButton(
                onClick = onShuffle,
                modifier =
                    Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
            ) {
                Icon(
                    painter = painterResource(R.drawable.shuffle),
                    contentDescription = stringResource(R.string.shuffle),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 16.dp),
            content = details,
        )
    }
}

/** Top bar colours for pages with a [PlaylistHeroHeader]: clear while the artwork is showing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun heroTopBarColors(transparent: Boolean): TopAppBarColors =
    if (transparent) {
        TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
    } else {
        TopAppBarDefaults.topAppBarColors()
    }

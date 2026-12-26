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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.music.R
import com.metrolist.music.constants.AppBarHeight
import com.metrolist.music.ui.icons.painterResource
import com.metrolist.music.ui.utils.fadingEdge

/**
 * Playlist page header: a small square cover with the name and details beside it, then Shuffle and
 * More on the left and a round Play button on the right. The cover is repeated, blurred and dimmed,
 * behind the whole header.
 *
 * @param artwork fills the cover and the backdrop
 * @param artworkOverlay drawn above the cover (e.g. an edit button)
 * @param details extra information shown under the name, beside the cover
 * @param description longer content shown full width under the buttons
 */
@Composable
fun PlaylistHeroHeader(
    name: String,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    coverSize: Dp = 136.dp,
    artworkOverlay: @Composable BoxScope.() -> Unit = {},
    description: @Composable ColumnScope.() -> Unit = {},
    details: @Composable ColumnScope.() -> Unit = {},
    artwork: @Composable BoxScope.() -> Unit,
) {
    val topInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding() + AppBarHeight

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                // Pull the header up so the backdrop sits behind the status and app bars.
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val inset = topInset.roundToPx()
                    layout(placeable.width, (placeable.height - inset).coerceAtLeast(0)) {
                        placeable.place(0, -inset)
                    }
                },
    ) {
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .alpha(0.45f)
                    .fadingEdge(bottom = 160.dp)
                    .blur(10.dp),
            content = artwork,
        )

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = topInset + 32.dp, bottom = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(modifier = Modifier.size(coverSize)) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp)),
                        content = artwork,
                    )
                    artworkOverlay()
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    details()
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
            ) {
                IconButton(onClick = onShuffle) {
                    Icon(
                        painter = painterResource(R.drawable.shuffle),
                        contentDescription = stringResource(R.string.shuffle),
                        modifier = Modifier.size(24.dp),
                    )
                }

                IconButton(onClick = onMore) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = "More options",
                        modifier = Modifier.size(24.dp),
                    )
                }

                Spacer(Modifier.weight(1f))

                IconButton(
                    onClick = onPlay,
                    modifier =
                        Modifier
                            .size(46.dp)
                            .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f), CircleShape),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.play_filled),
                        contentDescription = stringResource(R.string.play),
                        tint = MaterialTheme.colorScheme.background,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
                content = description,
            )
        }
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

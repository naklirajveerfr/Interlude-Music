/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.metrolist.music.db.entities.Artist
import com.metrolist.music.db.entities.LocalItem
import com.metrolist.music.ui.component.sampleCoverEdgeColors
import com.metrolist.music.ui.utils.resize

/** Two-column grid of small cover and name tiles. Artists get a round cover. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeRecentGrid(
    items: List<LocalItem>,
    onClick: (LocalItem) -> Unit,
    onLongClick: (LocalItem) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        items.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { item ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .combinedClickable(
                                    onClick = { onClick(item) },
                                    onLongClick = { onLongClick(item) },
                                ),
                    ) {
                        AsyncImage(
                            model = item.thumbnailUrl?.resize(200, 200),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier =
                                if (item is Artist) {
                                    Modifier.padding(4.dp).size(36.dp).clip(CircleShape)
                                } else {
                                    Modifier.size(44.dp)
                                },
                        )
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

/** A mix on a card tinted with its cover's colour. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HomeMixCard(
    title: String,
    thumbnail: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    val coverColor by produceState<Color?>(null, thumbnail) {
        val colors = thumbnail?.resize(200, 200)?.let { sampleCoverEdgeColors(context, it) }
        value =
            colors?.takeIf { it.isNotEmpty() }?.let { list ->
                Color(
                    red = list.map { it.red }.average().toFloat(),
                    green = list.map { it.green }.average().toFloat(),
                    blue = list.map { it.blue }.average().toFloat(),
                )
            }
    }
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    // Mixed with the surface so text stays readable in light and dark themes
    val background = remember(coverColor, base) { coverColor?.copy(alpha = 0.35f)?.compositeOver(base) ?: base }

    Column(
        modifier =
            Modifier
                .width(164.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(background)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(10.dp),
    ) {
        AsyncImage(
            model = thumbnail?.resize(544, 544),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

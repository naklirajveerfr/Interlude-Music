/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.player

import androidx.annotation.StringRes
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.metrolist.music.R
import com.metrolist.music.playback.queues.PlayingFrom

@StringRes
fun playingFromLabel(source: String?): Int =
    when {
        source == PlayingFrom.RADIO -> R.string.playing_from_radio
        source == null -> R.string.playing_from
        source == PlayingFrom.CURRENT_ALBUM || source.startsWith("album/") -> R.string.playing_from_album
        source.startsWith("artist/") -> R.string.playing_from_artist
        else -> R.string.playing_from_playlist
    }

/** "Playing from …" over the name of what is playing, tapping it opens that. */
@Composable
fun PlayingFromHeader(
    @StringRes label: Int,
    name: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(stringResource(label), color = color.copy(alpha = 0.8f), fontSize = 11.sp, maxLines = 1)
        Text(
            name,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 1,
            modifier = Modifier.basicMarquee(),
        )
    }
}

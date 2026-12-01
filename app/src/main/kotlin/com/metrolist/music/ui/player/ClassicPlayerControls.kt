/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import com.metrolist.music.R
import com.metrolist.music.constants.PlayerButtonShape
import com.metrolist.music.constants.PlayerHorizontalPadding
import com.metrolist.music.models.MediaMetadata
import com.metrolist.music.ui.icons.painterResource
import com.metrolist.music.utils.makeTimeString

/** Controls of the Classic player style, shown below the artwork. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ClassicPlayerControls(
    mediaMetadata: MediaMetadata,
    position: Long,
    duration: Long,
    playIcon: Int,
    isFavorite: Boolean,
    shuffleOn: Boolean,
    repeatMode: Int,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    controlsEnabled: Boolean,
    showLyrics: Boolean,
    isFullScreen: Boolean,
    buttonShape: PlayerButtonShape,
    textColor: Color,
    playButtonColor: Color,
    playIconColor: Color,
    sideButtonColor: Color,
    sideIconColor: Color,
    onTitleClick: () -> Unit,
    onTitleLongClick: () -> Unit,
    onArtistClick: (String) -> Unit,
    onShare: () -> Unit,
    onFavorite: () -> Unit,
    onFullScreen: () -> Unit,
    onLyricsMenu: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    seekBar: @Composable () -> Unit,
    playModifier: Modifier = Modifier,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = PlayerHorizontalPadding, end = PlayerHorizontalPadding - 8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = mediaMetadata.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .basicMarquee(iterations = 1, initialDelayMillis = 3000, velocity = 30.dp)
                        .combinedClickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = onTitleClick,
                            onLongClick = onTitleLongClick,
                        ),
                )
                val artists = buildAnnotatedString {
                    mediaMetadata.artists.forEachIndexed { index, artist ->
                        val id = artist.id
                        if (id.isNullOrBlank()) {
                            append(artist.name)
                        } else {
                            withLink(LinkAnnotation.Clickable(id) { onArtistClick(id) }) { append(artist.name) }
                        }
                        if (index != mediaMetadata.artists.lastIndex) append(", ")
                    }
                }
                Text(
                    text = artists,
                    style = MaterialTheme.typography.titleMedium,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.basicMarquee(iterations = 1, initialDelayMillis = 3000, velocity = 30.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            // While lyrics are showing, share and like become full screen and the lyrics menu.
            Crossfade(targetState = showLyrics, animationSpec = tween(150), label = "classicTitleActions") { lyricsOn ->
                Row {
                    ClassicButton(
                        icon = if (lyricsOn) {
                            if (isFullScreen) R.drawable.fullscreen_exit else R.drawable.fullscreen
                        } else {
                            R.drawable.share
                        },
                        tint = textColor.copy(alpha = 0.8f),
                        onClick = if (lyricsOn) onFullScreen else onShare,
                    )
                    ClassicButton(
                        icon = when {
                            lyricsOn -> R.drawable.more_horiz
                            isFavorite -> R.drawable.favorite
                            else -> R.drawable.favorite_border
                        },
                        tint = textColor.copy(alpha = 0.8f),
                        onClick = if (lyricsOn) onLyricsMenu else onFavorite,
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        seekBar()
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(horizontal = PlayerHorizontalPadding + 4.dp),
        ) {
            Text(makeTimeString(position), style = MaterialTheme.typography.labelMedium, color = textColor)
            Text(
                if (duration != C.TIME_UNSET) makeTimeString(duration) else "",
                style = MaterialTheme.typography.labelMedium,
                color = textColor,
            )
        }

        AnimatedVisibility(
            visible = !isFullScreen,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PlayerHorizontalPadding - 8.dp)
                    .padding(top = 20.dp),
            ) {
                ClassicButton(
                    icon = R.drawable.shuffle,
                    tint = textColor,
                    onClick = onShuffle,
                    enabled = controlsEnabled,
                    modifier = Modifier.alpha(if (shuffleOn) 1f else 0.4f),
                )

                val bare = buttonShape == PlayerButtonShape.APPLE
                val pill = buttonShape == PlayerButtonShape.PILL
                val sideShape = if (pill) CircleShape else RoundedCornerShape(20.dp)
                val sideContainer = if (bare) Color.Transparent else sideButtonColor
                val sideContent = if (bare) textColor else sideIconColor

                ClassicTransportButton(
                    icon = R.drawable.nm_skip_previous,
                    container = sideContainer,
                    content = sideContent,
                    shape = sideShape,
                    width = if (pill) 60.dp else 64.dp,
                    height = 64.dp,
                    iconSize = if (bare) 44.dp else 34.dp,
                    enabled = canSkipPrevious && controlsEnabled,
                    onClick = onPrevious,
                )
                ClassicTransportButton(
                    icon = playIcon,
                    container = if (bare) Color.Transparent else playButtonColor,
                    content = if (bare) textColor else playIconColor,
                    shape = CircleShape,
                    width = if (pill) 108.dp else 84.dp,
                    height = if (pill) 72.dp else 84.dp,
                    iconSize = if (bare) 60.dp else 44.dp,
                    onClick = onPlayPause,
                    modifier = playModifier,
                )
                ClassicTransportButton(
                    icon = R.drawable.nm_skip_next,
                    container = sideContainer,
                    content = sideContent,
                    shape = sideShape,
                    width = if (pill) 60.dp else 64.dp,
                    height = 64.dp,
                    iconSize = if (bare) 44.dp else 34.dp,
                    enabled = canSkipNext && controlsEnabled,
                    onClick = onNext,
                    modifier = Modifier.smoothSkipOnHold(),
                )

                ClassicButton(
                    icon = if (repeatMode == Player.REPEAT_MODE_ONE) R.drawable.repeat_one else R.drawable.repeat,
                    tint = textColor,
                    onClick = onRepeat,
                    enabled = controlsEnabled,
                    modifier = Modifier.alpha(if (repeatMode == Player.REPEAT_MODE_OFF) 0.4f else 1f),
                )
            }
        }
    }
}

@Composable
private fun ClassicButton(
    icon: Int,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun ClassicTransportButton(
    icon: Int,
    container: Color,
    content: Color,
    shape: Shape,
    width: Dp,
    height: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width, height)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(container)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = content, modifier = Modifier.size(iconSize))
    }
}

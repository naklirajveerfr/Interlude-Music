/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import com.metrolist.music.R
import com.metrolist.music.constants.CropAlbumArtKey
import com.metrolist.music.constants.HidePlayerThumbnailKey
import com.metrolist.music.constants.IconRoundednessKey
import com.metrolist.music.constants.PlayerButtonShape
import com.metrolist.music.models.MediaMetadata
import com.metrolist.music.utils.makeTimeString
import com.metrolist.music.utils.rememberPreference
import kotlin.math.PI
import kotlin.math.cos

// Every number in this file is a pixel position or size on a 1080 x 2400 reference design.
private const val DESIGN_WIDTH = 1080f
private const val DESIGN_HEIGHT = 2400f

// The small cover beside the title while lyrics are open, and how far it pushes the title along.
private const val SMALL_COVER = 147f
private const val SMALL_COVER_SHIFT = SMALL_COVER + 32f
private const val LYRICS_TRANSITION_MS = 300
private const val ARTIST_TAG = "artist"

/**
 * The Minimal player style. The Modern button shape and the wavy slider style are its own designs, the other
 * choices of those two settings swap in their own look.
 *
 * @param artwork draws the cover carousel, given its side padding and corner radius.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MinimalPlayerContent(
    mediaMetadata: MediaMetadata,
    playingFrom: String?,
    position: Long,
    duration: Long,
    isPlaying: Boolean,
    playIcon: Int,
    isFavorite: Boolean,
    shuffleOn: Boolean,
    repeatMode: Int,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    controlsEnabled: Boolean,
    showLyrics: Boolean,
    isFullScreen: Boolean,
    sleepTimerText: String?,
    textColor: Color,
    onTitleClick: () -> Unit,
    onTitleLongClick: () -> Unit,
    onArtistClick: (String) -> Unit,
    onShare: () -> Unit,
    onFavorite: () -> Unit,
    onFullScreen: () -> Unit,
    onLyricsMenu: () -> Unit,
    onSeekChange: (Long) -> Unit,
    onSeekFinished: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onQueue: () -> Unit,
    onSleepTimer: () -> Unit,
    onLyrics: () -> Unit,
    onMore: () -> Unit,
    artwork: @Composable (modifier: Modifier, sidePadding: Dp, cornerRadius: Dp) -> Unit,
    lyrics: @Composable () -> Unit,
    queueProgress: () -> Float,
    modifier: Modifier = Modifier,
    playModifier: Modifier = Modifier,
    buttonShape: PlayerButtonShape = PlayerButtonShape.MODERN,
    playColor: Color = textColor,
    playIconColor: Color = Color.Black,
    sideColor: Color = textColor.copy(alpha = 0.1f),
    sideIconColor: Color = textColor,
    appleColor: Color = textColor,
    seekBar: (@Composable () -> Unit)? = null,
    onPlayingFromClick: () -> Unit = {},
) {
    val iconRoundness by rememberPreference(IconRoundednessKey, defaultValue = 8f)
    val hideThumbnail by rememberPreference(HidePlayerThumbnailKey, false)
    val cropAlbumArt by rememberPreference(CropAlbumArtKey, false)
    // 0 with the cover showing, 1 with lyrics open.
    val lyricsAmount = animateFloatAsState(if (showLyrics) 1f else 0f, tween(LYRICS_TRANSITION_MS), label = "minimalLyrics")
    val titleIsNarrow by remember(showLyrics) { derivedStateOf { showLyrics || lyricsAmount.value > 0f } }
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Full screen lyrics push the title and seek bar down into the space the buttons leave.
    val drop by animateFloatAsState(if (isFullScreen) 380f else 0f, tween(300), label = "minimalDrop")

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .graphicsLayer { alpha = (1f - queueProgress() * 2f).coerceIn(0f, 1f) },
    ) {
        // A gesture bar fits inside the design's bottom margin; a taller button bar takes height away.
        val usableHeight = maxHeight - (navigationBar - 24.dp).coerceAtLeast(0.dp)
        val unit = minOf(maxWidth / DESIGN_WIDTH, usableHeight / DESIGN_HEIGHT)
        val row = usableHeight / DESIGN_HEIGHT

        Box(Modifier.width(unit * DESIGN_WIDTH).fillMaxHeight().align(Alignment.TopCenter)) {
            // Rows spread with the screen height, while sizes follow the unit so nothing is stretched.
            fun place(x: Float, y: Float, width: Float, height: Float, offsetY: Float = 0f) =
                Modifier
                    .offset(x = unit * (x - width / 2), y = row * y + unit * (offsetY - height / 2))
                    .size(unit * width, unit * height)

            val fadeInSpec = tween<Float>(LYRICS_TRANSITION_MS)

            AnimatedVisibility(visible = !showLyrics, enter = fadeIn(fadeInSpec), exit = fadeOut(fadeInSpec)) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        place(540f, 138f, 900f, 60f).clickable(
                            interactionSource = null,
                            indication = null,
                            enabled = !playingFrom.isNullOrBlank(),
                            onClick = onPlayingFromClick,
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        MinimalText(stringResource(R.string.now_playing), 40f, unit, textColor)
                    }
                    if (!playingFrom.isNullOrBlank()) {
                        Box(
                            place(540f, 138f, 900f, 60f, offsetY = 57f)
                                .clickable(interactionSource = null, indication = null, onClick = onPlayingFromClick),
                            contentAlignment = Alignment.Center,
                        ) {
                            MinimalText(playingFrom, 40f, unit, textColor.copy(alpha = 0.8f), Modifier.basicMarquee())
                        }
                    }
                    artwork(place(540f, 923f, DESIGN_WIDTH, 920f), unit * 80f, unit * (iconRoundness * 3.5f))
                }
            }

            // Lyrics take over everything above the title, including the header's space.
            AnimatedVisibility(visible = showLyrics, enter = fadeIn(fadeInSpec), exit = fadeOut(fadeInSpec)) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(row * (1540f + drop))
                        .padding(top = statusBar),
                ) {
                    lyrics()
                }
            }

            val infoY = 1618f + drop
            AnimatedVisibility(
                visible = showLyrics,
                enter = fadeIn(fadeInSpec),
                exit = fadeOut(fadeInSpec),
                modifier = place(80f + SMALL_COVER / 2, infoY, SMALL_COVER, SMALL_COVER, offsetY = 32f),
            ) {
                MinimalSmallCover(
                    artworkUrl = mediaMetadata.thumbnailUrl,
                    hidden = hideThumbnail,
                    crop = cropAlbumArt,
                    tint = textColor,
                    shape = RoundedCornerShape(unit * (iconRoundness * 2.625f)),
                )
            }

            // The title and artists slide aside to make room for the small cover.
            val textWidth = if (titleIsNarrow) 720f - SMALL_COVER_SHIFT else 720f
            val slide = Modifier.graphicsLayer { translationX = (unit * SMALL_COVER_SHIFT).toPx() * lyricsAmount.value }
            Box(
                place(80f + textWidth / 2, infoY, textWidth, 70f).then(slide),
                contentAlignment = Alignment.CenterStart,
            ) {
                MinimalText(
                    mediaMetadata.title,
                    53.5f,
                    unit,
                    textColor,
                    Modifier
                        .basicMarquee(iterations = 1, initialDelayMillis = 3000, velocity = 30.dp)
                        .combinedClickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = onTitleClick,
                            onLongClick = onTitleLongClick,
                        ),
                    FontWeight.SemiBold,
                )
            }
            // Tagged text instead of links, which would be coloured and underlined.
            val artists = buildAnnotatedString {
                mediaMetadata.artists.forEachIndexed { index, artist ->
                    pushStringAnnotation(tag = ARTIST_TAG, annotation = artist.id.orEmpty())
                    append(artist.name)
                    pop()
                    if (index != mediaMetadata.artists.lastIndex) append(", ")
                }
            }
            var artistLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
            val currentArtists by rememberUpdatedState(artists)
            val currentOnArtistClick by rememberUpdatedState(onArtistClick)
            Box(
                place(80f + textWidth / 2, infoY, textWidth, 56f, offsetY = 71f).then(slide),
                contentAlignment = Alignment.CenterStart,
            ) {
                MinimalText(
                    artists,
                    40f,
                    unit,
                    textColor,
                    Modifier
                        .basicMarquee(iterations = 1, initialDelayMillis = 3000, velocity = 30.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { tap ->
                                val offset = artistLayout?.getOffsetForPosition(tap) ?: return@detectTapGestures
                                currentArtists
                                    .getStringAnnotations(ARTIST_TAG, offset, offset)
                                    .firstOrNull()
                                    ?.item
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let(currentOnArtistClick)
                            }
                        },
                    onTextLayout = { artistLayout = it },
                )
            }

            // While lyrics are showing, share and like become full screen and the lyrics menu.
            val actionTint = textColor.copy(alpha = 0.75f)
            MinimalButton(place(853.5f, infoY, 100f, 100f, offsetY = 32f), if (showLyrics) onFullScreen else onShare) {
                Crossfade(showLyrics, Modifier.fillMaxSize(), tween(LYRICS_TRANSITION_MS), label = "minimalShare") { lyricsOn ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (lyricsOn) {
                            MinimalIcon(if (isFullScreen) R.drawable.fullscreen_exit else R.drawable.fullscreen, 56f, 56f, unit, actionTint)
                        } else {
                            MinimalIcon(R.drawable.minimal_share, 43f, 40f, unit, actionTint, R.string.share)
                        }
                    }
                }
            }
            MinimalButton(place(956.5f, infoY, 100f, 100f, offsetY = 32f), if (showLyrics) onLyricsMenu else onFavorite) {
                Crossfade(showLyrics, Modifier.fillMaxSize(), tween(LYRICS_TRANSITION_MS), label = "minimalLike") { lyricsOn ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        when {
                            lyricsOn -> MinimalIcon(R.drawable.more_horiz, 56f, 56f, unit, actionTint)
                            isFavorite -> MinimalIcon(R.drawable.minimal_favorite, 41f, 38f, unit, actionTint)
                            else -> MinimalIcon(R.drawable.minimal_favorite_border, 41f, 38f, unit, actionTint)
                        }
                    }
                }
            }

            if (seekBar == null) {
                MinimalSeekBar(
                    position = position,
                    duration = duration,
                    isPlaying = isPlaying,
                    enabled = controlsEnabled,
                    color = textColor,
                    unit = unit,
                    onSeekChange = onSeekChange,
                    onSeekFinished = onSeekFinished,
                    modifier = place(543.5f, 1801f + drop, 879f, 100f),
                )
            } else {
                Box(place(543.5f, 1801f + drop, 879f, 140f), contentAlignment = Alignment.Center) {
                    seekBar()
                }
            }
            Box(place(191f, 1889f + drop, 200f, 44f), contentAlignment = Alignment.CenterStart) {
                MinimalText(makeTimeString(position), 29f, unit, textColor)
            }
            Box(place(889f, 1889f + drop, 200f, 44f), contentAlignment = Alignment.CenterEnd) {
                MinimalText(if (duration != C.TIME_UNSET) makeTimeString(duration) else "", 29f, unit, textColor)
            }

            if (!isFullScreen) {
                MinimalButton(place(178.5f, 2023f, 110f, 110f), onShuffle, enabled = controlsEnabled) {
                    MinimalIcon(R.drawable.minimal_shuffle, 37f, 37f, unit, textColor.copy(alpha = if (shuffleOn) 1f else 0.45f), R.string.shuffle)
                }
                if (buttonShape == PlayerButtonShape.MODERN) {
                    MinimalButton(
                        place(340.5f, 2023f, 129f, 129f).alpha(if (canSkipPrevious && controlsEnabled) 1f else 0.4f),
                        onPrevious,
                        enabled = canSkipPrevious && controlsEnabled,
                        shape = RoundedCornerShape(unit * 36f),
                        color = textColor.copy(alpha = 0.1f),
                    ) {
                        MinimalIcon(R.drawable.minimal_rewind, 49f, 28f, unit, textColor.copy(alpha = 0.93f))
                    }
                    MinimalButton(
                        place(540f, 2023f, 173f, 173f).then(playModifier),
                        onPlayPause,
                        color = textColor,
                    ) {
                        val iconColor = if (textColor.luminance() > 0.5f) Color.Black else Color.White
                        when (playIcon) {
                            R.drawable.minimal_pause -> MinimalIcon(playIcon, 43f, 48f, unit, iconColor, R.string.pause)
                            // A triangle centred by its bounds looks left of centre, so it sits a little to the right.
                            R.drawable.minimal_play ->
                                MinimalIcon(playIcon, 40f, 48f, unit, iconColor, R.string.play, Modifier.offset(x = unit * 4f))
                            else -> MinimalIcon(playIcon, 64f, 64f, unit, iconColor)
                        }
                    }
                    MinimalButton(
                        place(739.5f, 2023f, 129f, 129f)
                            .alpha(if (canSkipNext && controlsEnabled) 1f else 0.4f)
                            .smoothSkipOnHold(),
                        onNext,
                        enabled = canSkipNext && controlsEnabled,
                        shape = RoundedCornerShape(unit * 36f),
                        color = textColor.copy(alpha = 0.1f),
                    ) {
                        MinimalIcon(R.drawable.minimal_forward, 49f, 28f, unit, textColor.copy(alpha = 0.93f))
                    }
                } else {
                    val pill = buttonShape == PlayerButtonShape.PILL
                    val round = buttonShape == PlayerButtonShape.ROUND
                    val filled = pill || round
                    val sideTint = if (filled) sideIconColor else appleColor
                    val playTint = if (filled) playIconColor else appleColor
                    val sideBackground = if (filled) sideColor else Color.Transparent
                    MinimalButton(
                        place(331f, 2023f, 124f, if (round) 124f else 140f).alpha(if (canSkipPrevious && controlsEnabled) 1f else 0.4f),
                        onPrevious,
                        enabled = canSkipPrevious && controlsEnabled,
                        shape = CircleShape,
                        color = sideBackground,
                    ) {
                        val size = if (filled) 70f else 120f
                        MinimalIcon(if (filled) R.drawable.skip_previous else R.drawable.nm_skip_previous, size, size, unit, sideTint)
                    }
                    MinimalButton(
                        place(540f, 2023f, if (pill) 262f else 173f, if (pill) 140f else 173f).then(playModifier),
                        onPlayPause,
                        color = if (filled) playColor else Color.Transparent,
                    ) {
                        val isPause = playIcon == R.drawable.minimal_pause
                        val icon =
                            when (playIcon) {
                                R.drawable.minimal_pause -> if (filled) R.drawable.pause else R.drawable.nm_pause
                                R.drawable.minimal_play -> if (filled) R.drawable.play else R.drawable.nm_play_arrow
                                else -> playIcon
                            }
                        val description =
                            when (playIcon) {
                                R.drawable.minimal_pause -> R.string.pause
                                R.drawable.minimal_play -> R.string.play
                                else -> null
                            }
                        if (pill) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MinimalIcon(icon, 64f, 64f, unit, playTint)
                                if (description != null) {
                                    MinimalText(
                                        stringResource(if (isPause) R.string.pause else R.string.play),
                                        38f,
                                        unit,
                                        playTint,
                                        Modifier.padding(start = unit * 8f),
                                    )
                                }
                            }
                        } else {
                            val size = if (round) 84f else 168f
                            MinimalIcon(icon, size, size, unit, playTint, description)
                        }
                    }
                    MinimalButton(
                        place(749f, 2023f, 124f, if (round) 124f else 140f)
                            .alpha(if (canSkipNext && controlsEnabled) 1f else 0.4f)
                            .smoothSkipOnHold(),
                        onNext,
                        enabled = canSkipNext && controlsEnabled,
                        shape = CircleShape,
                        color = sideBackground,
                    ) {
                        val size = if (filled) 70f else 120f
                        MinimalIcon(if (filled) R.drawable.skip_next else R.drawable.nm_skip_next, size, size, unit, sideTint)
                    }
                }
                MinimalButton(place(903f, 2023f, 110f, 110f), onRepeat, enabled = controlsEnabled) {
                    MinimalIcon(
                        if (repeatMode == Player.REPEAT_MODE_ONE) R.drawable.minimal_repeat_one else R.drawable.minimal_repeat,
                        40f,
                        44f,
                        unit,
                        textColor.copy(alpha = if (repeatMode == Player.REPEAT_MODE_OFF) 0.45f else 1f),
                    )
                }

                val barTint = textColor.copy(alpha = 0.75f)
                MinimalButton(place(277.5f, 2252f, 275f, 96f), onQueue, shape = CircleShape) {
                    MinimalIcon(R.drawable.minimal_queue, 38f, 28f, unit, barTint, modifier = Modifier.align(Alignment.CenterStart).offset(x = unit * 22f))
                    MinimalText(
                        stringResource(R.string.queue),
                        31f,
                        unit,
                        barTint,
                        Modifier.align(Alignment.CenterStart).padding(start = unit * 80f),
                    )
                }
                MinimalButton(place(465f, 2252f, 100f, 96f), onSleepTimer, enabled = controlsEnabled, shape = CircleShape) {
                    if (sleepTimerText != null) {
                        MinimalText(sleepTimerText, 29f, unit, textColor)
                    } else {
                        MinimalIcon(R.drawable.minimal_sleep, 34f, 34f, unit, barTint, R.string.sleep_timer)
                    }
                }
                val lyricsTint = if (showLyrics) textColor else barTint
                MinimalButton(place(725f, 2252f, 250f, 96f), onLyrics, shape = CircleShape) {
                    MinimalIcon(R.drawable.minimal_lyrics, 37f, 35f, unit, lyricsTint, modifier = Modifier.align(Alignment.CenterStart).offset(x = unit * 21f))
                    MinimalText(
                        stringResource(R.string.lyrics),
                        31f,
                        unit,
                        lyricsTint,
                        Modifier.align(Alignment.CenterStart).padding(start = unit * 79f),
                    )
                }
                MinimalButton(place(906.5f, 2252f, 96f, 96f), onMore, shape = CircleShape) {
                    MinimalIcon(R.drawable.minimal_more, 8f, 29f, unit, barTint)
                }
            }
        }
    }
}

@Composable
private fun MinimalText(
    text: String,
    size: Float,
    unit: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Medium,
) {
    MinimalText(AnnotatedString(text), size, unit, color, modifier, weight)
}

/** Text sized in design pixels, so it keeps its proportion to the rest of the layout. */
@Composable
private fun MinimalText(
    text: AnnotatedString,
    size: Float,
    unit: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Medium,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val density = LocalDensity.current
    Text(
        text = text,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Start,
        style = MaterialTheme.typography.bodyLarge.copy(
            fontSize = with(density) { (unit * size).toSp() },
            lineHeight = with(density) { (unit * size * 1.25f).toSp() },
            letterSpacing = 0.sp,
            fontWeight = weight,
        ),
        modifier = modifier,
        onTextLayout = onTextLayout,
    )
}

@Composable
private fun MinimalSmallCover(
    artworkUrl: String?,
    hidden: Boolean,
    crop: Boolean,
    tint: Color,
    shape: Shape,
) {
    val modifier = Modifier.fillMaxSize().clip(shape)
    if (hidden) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.small_icon),
                contentDescription = null,
                tint = tint.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxSize(0.57f),
            )
        }
    } else {
        AsyncImage(
            model = artworkUrl,
            contentDescription = null,
            contentScale = if (crop) ContentScale.Crop else ContentScale.Fit,
            modifier = modifier,
        )
    }
}

@Composable
private fun MinimalIcon(
    icon: Int,
    width: Float,
    height: Float,
    unit: Dp,
    tint: Color,
    description: Int? = null,
    modifier: Modifier = Modifier,
) {
    // The platform painter on purpose: these icons are part of the design and are never swapped out.
    Icon(
        painter = painterResource(icon),
        contentDescription = description?.let { stringResource(it) },
        tint = tint,
        modifier = modifier.size(unit * width, unit * height),
    )
}

@Composable
private fun MinimalButton(
    modifier: Modifier,
    onClick: () -> Unit,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    color: Color = Color.Transparent,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .background(color)
            .clickable(enabled = enabled, onClick = onClick),
        content = content,
    )
}

/** A thick rounded bar whose played part is a wave that moves while the song plays. */
@Composable
private fun MinimalSeekBar(
    position: Long,
    duration: Long,
    isPlaying: Boolean,
    enabled: Boolean,
    color: Color,
    unit: Dp,
    onSeekChange: (Long) -> Unit,
    onSeekFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentDuration by rememberUpdatedState(duration)
    val currentOnChange by rememberUpdatedState(onSeekChange)
    val currentOnFinished by rememberUpdatedState(onSeekFinished)
    val waveHeight by animateFloatAsState(if (isPlaying) 1f else 0f, tween(300), label = "minimalWaveHeight")
    // Only read while drawing, so a moving wave does not recompose anything.
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (true) {
            withFrameMillis { now ->
                phase.floatValue = (phase.floatValue + (now - last) / 1500f) % 1f
                last = now
            }
        }
    }
    val strokeWidth = with(LocalDensity.current) { (unit * 15.6f).toPx() }

    val gestures =
        if (!enabled) {
            Modifier
        } else {
            fun positionAt(x: Float, width: Int): Long? {
                val total = currentDuration.takeIf { it > 0 } ?: return null
                val fraction = ((x - strokeWidth / 2) / (width - strokeWidth)).coerceIn(0f, 1f)
                return (total * fraction.toDouble()).toLong()
            }
            Modifier
                .pointerInput(strokeWidth) {
                    detectTapGestures { offset ->
                        positionAt(offset.x, size.width)?.let {
                            currentOnChange(it)
                            currentOnFinished()
                        }
                    }
                }.pointerInput(strokeWidth) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> positionAt(offset.x, size.width)?.let(currentOnChange) },
                        onDragEnd = { currentOnFinished() },
                        onDragCancel = { currentOnFinished() },
                    ) { change, _ ->
                        change.consume()
                        positionAt(change.position.x, size.width)?.let(currentOnChange)
                    }
                }
        }

    Canvas(modifier.then(gestures)) {
        val start = strokeWidth / 2
        val end = size.width - strokeWidth / 2
        val centerY = size.height / 2
        val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
        val played = start + (end - start) * fraction
        val amplitude = (unit * 4.5f).toPx() * waveHeight
        val wavelength = (unit * 90f).toPx()
        val firstCrest = (unit * 63f).toPx()

        fun waveY(x: Float) =
            centerY - amplitude * cos(2 * PI.toFloat() * ((x - firstCrest) / wavelength - phase.floatValue))

        drawLine(
            color = color.copy(alpha = 0.25f),
            start = Offset(played, centerY),
            end = Offset(end, centerY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round,
        )
        val wave = Path().apply {
            moveTo(start, waveY(start))
            var x = start + 2f
            while (x < played) {
                lineTo(x, waveY(x))
                x += 2f
            }
            lineTo(played, waveY(played))
        }
        drawPath(wave, color, style = Stroke(strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

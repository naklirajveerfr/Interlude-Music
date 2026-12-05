/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.metrolist.music.R

class ModernExtraButtons(
    val shuffleOn: Boolean,
    val repeatMode: Int,
    val tint: Color,
    val onShuffle: () -> Unit,
    val onRepeat: () -> Unit,
)

/**
 * The "Modern" player button shape: a large round play button between two soft square skip buttons.
 *
 * @param playIcon the icon to show in the middle. Play and pause are swapped for the Modern versions.
 */
@Composable
fun ModernTransportButtons(
    playIcon: Int,
    playColor: Color,
    playIconColor: Color,
    sideColor: Color,
    sideIconColor: Color,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    previousEnabled: Boolean = true,
    nextEnabled: Boolean = true,
    playModifier: Modifier = Modifier,
    nextModifier: Modifier = Modifier,
    // Shuffle and repeat sit at the two ends when this is given.
    extras: ModernExtraButtons? = null,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // The width the buttons need at full size. Narrower spaces scale everything down together.
        val needed = if (extras == null) 240.dp else 280.dp
        val density = LocalDensity.current
        val scale = (maxWidth / needed).coerceAtMost(1f)
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement =
                    if (extras == null) Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally) else Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (extras != null) {
                    ModernButton(40.dp, CircleShape, Color.Transparent, true, extras.onShuffle) {
                        ModernIcon(R.drawable.minimal_shuffle, 20.dp, 20.dp, extras.tint.copy(alpha = if (extras.shuffleOn) 1f else 0.45f))
                    }
                }
                ModernButton(60.dp, RoundedCornerShape(17.dp), sideColor, previousEnabled, onPrevious) {
                    ModernIcon(R.drawable.minimal_rewind, 23.dp, 13.dp, sideIconColor)
                }
                ModernButton(80.dp, CircleShape, playColor, true, onPlayPause, playModifier) {
                    when (playIcon) {
                        R.drawable.pause, R.drawable.nm_pause, R.drawable.minimal_pause ->
                            ModernIcon(R.drawable.minimal_pause, 20.dp, 22.dp, playIconColor)
                        R.drawable.play, R.drawable.nm_play_arrow, R.drawable.minimal_play ->
                            ModernIcon(R.drawable.minimal_play, 19.dp, 22.dp, playIconColor, Modifier.offset(x = 2.dp))
                        else -> ModernIcon(playIcon, 30.dp, 30.dp, playIconColor)
                    }
                }
                ModernButton(60.dp, RoundedCornerShape(17.dp), sideColor, nextEnabled, onNext, nextModifier) {
                    ModernIcon(R.drawable.minimal_forward, 23.dp, 13.dp, sideIconColor)
                }
                if (extras != null) {
                    ModernButton(40.dp, CircleShape, Color.Transparent, true, extras.onRepeat) {
                        ModernIcon(
                            if (extras.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.minimal_repeat_one else R.drawable.minimal_repeat,
                            20.dp,
                            22.dp,
                            extras.tint.copy(alpha = if (extras.repeatMode == Player.REPEAT_MODE_OFF) 0.45f else 1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModernButton(
    size: Dp,
    shape: Shape,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(size)
                .alpha(if (enabled) 1f else 0.4f)
                .clip(shape)
                .background(color)
                .clickable(enabled = enabled, onClick = onClick),
    ) {
        content()
    }
}

@Composable
private fun ModernIcon(
    icon: Int,
    width: Dp,
    height: Dp,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    // The platform painter on purpose: these icons are part of the design and are never swapped out.
    Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = modifier.size(width, height))
}

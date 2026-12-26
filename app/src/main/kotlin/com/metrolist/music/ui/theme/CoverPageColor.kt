/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.theme

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MIN_DARKEN = 0.45f
private const val EXTRA_DARKEN = 0.4f

/**
 * A page background taken from the cover's palette: the colour covering the most area, pulled toward
 * black. Lighter colours are darkened more, so white text stays readable. Black until the cover loads.
 */
@Composable
fun rememberCoverPageColor(url: String?): Color {
    val context = LocalContext.current
    val dominant by produceState<Color?>(null, url) {
        value = url?.let { dominantCoverColor(context, it) }
    }
    val target =
        dominant?.let { lerp(it, Color.Black, MIN_DARKEN + EXTRA_DARKEN * it.luminance()) } ?: Color.Black
    val color by animateColorAsState(target, tween(400), label = "coverPageColor")
    return color
}

private suspend fun dominantCoverColor(
    context: Context,
    url: String,
): Color? =
    withContext(Dispatchers.IO) {
        val request = ImageRequest.Builder(context).data(url).size(128, 128).allowHardware(false).build()
        val bitmap =
            runCatching { context.imageLoader.execute(request) }.getOrNull()?.image?.toBitmap()
                ?: return@withContext null
        Palette.from(bitmap).maximumColorCount(16).generate().dominantSwatch?.let { Color(it.rgb) }
    }

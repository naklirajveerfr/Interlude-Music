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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.materialkolor.hct.Hct
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PAGE_MAX_CHROMA = 24.0
private const val PAGE_TONE = 6.0
private val PageFallback = Color(0xFF0E0E0E)

/**
 * A page background taken from the cover's average colour. The hue is kept, and the tone is made
 * almost black, leaving a slight tint of the cover. Falls back to a near-black until the cover loads.
 */
@Composable
fun rememberCoverPageColor(url: String?): Color {
    val context = LocalContext.current
    val average by produceState<Color?>(null, url) {
        value = url?.let { averageCoverColor(context, it) }
    }
    val target =
        average?.let {
            val hct = Hct.fromInt(it.toArgb())
            Color(
                Hct.from(
                    hct.hue,
                    hct.chroma.coerceAtMost(PAGE_MAX_CHROMA),
                    PAGE_TONE,
                ).toInt(),
            )
        } ?: PageFallback
    val color by animateColorAsState(target, tween(400), label = "coverPageColor")
    return color
}

private suspend fun averageCoverColor(
    context: Context,
    url: String,
): Color? =
    withContext(Dispatchers.IO) {
        val request = ImageRequest.Builder(context).data(url).size(64, 64).allowHardware(false).build()
        val bitmap =
            runCatching { context.imageLoader.execute(request) }.getOrNull()?.image?.toBitmap()
                ?: return@withContext null
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        var r = 0L
        var g = 0L
        var b = 0L
        for (p in pixels) {
            r += (p shr 16) and 0xFF
            g += (p shr 8) and 0xFF
            b += p and 0xFF
        }
        val n = pixels.size
        Color((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    }

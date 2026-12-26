package com.metrolist.music.ui.player

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.metrolist.music.constants.AmbientLightBreathingKey
import com.metrolist.music.constants.AmbientLightBrightnessKey
import com.metrolist.music.constants.AmbientLightSaturationKey
import com.metrolist.music.constants.AmbientLightSizeKey
import com.metrolist.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val AMBIENT_SIZE_DEFAULT = 0.7f
const val AMBIENT_BRIGHTNESS_DEFAULT = 0.6f
const val AMBIENT_SATURATION_DEFAULT = 1.3f

/** Where each light sits on the cover, as fractions of its width and height: the corners and edge middles. */
private val LightPoints =
    listOf(
        Offset(0f, 0f), Offset(0.5f, 0f), Offset(1f, 0f),
        Offset(0f, 0.5f), Offset(1f, 0.5f),
        Offset(0f, 1f), Offset(0.5f, 1f), Offset(1f, 1f),
    )

/** The cover currently on screen, reported by the cover itself. */
internal class CoverAnchor {
    var cover by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())

    /** 1 while the cover rests in place, falling to 0 as it is swiped away. */
    var presence by mutableStateOf<(() -> Float)?>(null)
}

internal val LocalCoverAnchor = staticCompositionLocalOf<CoverAnchor?> { null }

/** Marks this as the cover the ambient light shines from. */
@Composable
internal fun Modifier.ambientLightCover(isCurrent: Boolean): Modifier {
    val anchor = LocalCoverAnchor.current ?: return this
    if (!isCurrent) return this
    val own = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(anchor) {
        onDispose { if (anchor.cover === own[0]) anchor.cover = null }
    }
    return onGloballyPositioned {
        own[0] = it
        anchor.cover = it
    }
}

/** One song's light, with its own fade. */
private class SongLight {
    var colors by mutableStateOf<List<Color>?>(null)
    val alpha = Animatable(0f)

    /** How much of it the swipe left visible when it was last drawn. */
    var presence = 1f
}

/**
 * Soft light in the artwork's own colours, spilling out from behind the cover. It fades out with a
 * cover that is swiped away, and fades in once the next song's cover is in place.
 */
@Composable
internal fun AmbientCoverLight(
    songId: String?,
    artworkUrl: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val anchor = LocalCoverAnchor.current
    val (reach) = rememberPreference(AmbientLightSizeKey, defaultValue = AMBIENT_SIZE_DEFAULT)
    val (brightness) = rememberPreference(AmbientLightBrightnessKey, defaultValue = AMBIENT_BRIGHTNESS_DEFAULT)
    val (saturation) = rememberPreference(AmbientLightSaturationKey, defaultValue = AMBIENT_SATURATION_DEFAULT)
    val (breathing) = rememberPreference(AmbientLightBreathingKey, defaultValue = false)

    // Keyed by song rather than artwork, so songs from one album still fade.
    val current = remember(songId) { SongLight() }
    var previous by remember { mutableStateOf<SongLight?>(null) }
    val last = remember { arrayOfNulls<SongLight>(1) }

    LaunchedEffect(current) {
        val old = last[0]
        last[0] = current
        if (old != null) {
            // Already dark after a swipe; after a button skip this fades the old light away.
            old.alpha.snapTo(old.alpha.value * old.presence)
            previous = old
            old.alpha.animateTo(0f, tween(350))
        }
    }
    LaunchedEffect(current, artworkUrl) {
        val sampled = artworkUrl?.let { sampleCoverColors(context, it) } ?: return@LaunchedEffect
        current.colors = sampled
        current.alpha.animateTo(1f, tween(700))
    }

    // Fades the light out when the cover leaves the screen, for example when lyrics open.
    val visible by animateFloatAsState(if (anchor?.cover != null) 1f else 0f, tween(400), label = "ambientVisible")
    val pulse: State<Float>? =
        if (breathing) {
            rememberInfiniteTransition(label = "ambientBreathing").animateFloat(
                initialValue = 0.85f,
                targetValue = 1.15f,
                animationSpec =
                    infiniteRepeatable(tween(3000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "ambientPulse",
            )
        } else {
            null
        }

    var host by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
    // Kept so the light has somewhere to fade out from.
    val lastBounds = remember { arrayOfNulls<Rect>(1) }

    Canvas(modifier.onGloballyPositioned { host = it }) {
        val from = host
        val cover = anchor?.cover
        if (from != null && from.isAttached && cover != null && cover.isAttached) {
            lastBounds[0] = from.localBoundingBoxOf(cover, clipBounds = false)
        }
        val bounds = lastBounds[0] ?: return@Canvas
        val radius = bounds.width * reach * (pulse?.value ?: 1f)
        if (radius <= 0f) return@Canvas

        fun drawLight(
            colors: List<Color>?,
            strength: Float,
        ) {
            if (colors == null || strength <= 0f) return
            LightPoints.forEachIndexed { i, point ->
                val center = Offset(bounds.left + bounds.width * point.x, bounds.top + bounds.height * point.y)
                val color = colors[i].saturate(saturation)
                val alpha = (color.alpha * brightness * visible * strength).coerceIn(0f, 1f)
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            0f to color.copy(alpha = alpha),
                            0.45f to color.copy(alpha = alpha * 0.45f),
                            1f to color.copy(alpha = 0f),
                            center = center,
                            radius = radius,
                        ),
                    radius = radius,
                    center = center,
                    blendMode = BlendMode.Screen,
                )
            }
        }

        val presence = anchor?.presence?.invoke() ?: 1f
        current.presence = presence
        // Until the effect above has run, the outgoing light is still the last one, so there is no blank frame.
        val pending = last[0]?.takeIf { it !== current }
        if (pending != null) {
            drawLight(pending.colors, pending.alpha.value * pending.presence)
        } else {
            previous?.takeIf { it !== current }?.let { drawLight(it.colors, it.alpha.value) }
        }
        drawLight(current.colors, current.alpha.value * presence)
    }
}

private fun Color.saturate(amount: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV((red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt(), hsv)
    hsv[1] = (hsv[1] * amount).coerceIn(0f, 1f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** Average colour of the artwork around each of [LightPoints], read from a 3 by 3 grid. */
private suspend fun sampleCoverColors(
    context: Context,
    url: String,
): List<Color>? =
    withContext(Dispatchers.IO) {
        val request = ImageRequest.Builder(context).data(url).size(64, 64).allowHardware(false).build()
        val bitmap: Bitmap =
            runCatching { context.imageLoader.execute(request) }.getOrNull()?.image?.toBitmap()
                ?: return@withContext null

        LightPoints.map { point ->
            val cellW = (bitmap.width / 3).coerceAtLeast(1)
            val cellH = (bitmap.height / 3).coerceAtLeast(1)
            val left = (point.x * 2).toInt() * cellW
            val top = (point.y * 2).toInt() * cellH
            var r = 0
            var g = 0
            var b = 0
            var count = 0
            for (x in left until (left + cellW).coerceAtMost(bitmap.width)) {
                for (y in top until (top + cellH).coerceAtMost(bitmap.height)) {
                    val pixel = bitmap.getPixel(x, y)
                    r += android.graphics.Color.red(pixel)
                    g += android.graphics.Color.green(pixel)
                    b += android.graphics.Color.blue(pixel)
                    count++
                }
            }
            if (count == 0) Color.Black else Color(r / count, g / count, b / count)
        }
    }

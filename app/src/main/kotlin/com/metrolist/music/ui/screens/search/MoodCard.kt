package com.metrolist.music.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.metrolist.innertube.pages.MoodAndGenres
import com.metrolist.music.viewmodels.coverKey
import com.valentinilk.shimmer.shimmer
import kotlin.random.Random

val MoodCardHeight = 68.dp

// How much colour to take out of YouTube's mood colours: 0 = none, 1 = fully grey
private const val DESATURATION = 0.45f

private enum class CardSize(
    val height: Dp,
    val step: Dp,
) {
    SMALL(68.dp, 4.dp),
    MEDIUM(148.dp, 9.dp),
    LARGE(222.dp, 12.dp),
}

private val sizePattern =
    listOf(
        CardSize.MEDIUM,
        CardSize.LARGE,
        CardSize.LARGE,
        CardSize.SMALL,
        CardSize.SMALL,
        CardSize.MEDIUM,
        CardSize.MEDIUM,
        CardSize.LARGE,
        CardSize.LARGE,
        CardSize.SMALL,
        CardSize.SMALL,
    )

private val cornerPattern =
    listOf(
        RoundedCornerShape(20.dp),
        RoundedCornerShape(20.dp, 20.dp, 44.dp, 20.dp),
        RoundedCornerShape(20.dp, 20.dp, 20.dp, 44.dp),
        RoundedCornerShape(20.dp, 32.dp, 20.dp, 40.dp),
        RoundedCornerShape(40.dp, 20.dp, 32.dp, 20.dp),
    )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val artPolygons
    get() =
        listOf(
            MaterialShapes.Oval,
            MaterialShapes.Square,
            MaterialShapes.Slanted,
            MaterialShapes.Arch,
            MaterialShapes.Diamond,
            MaterialShapes.ClamShell,
            MaterialShapes.Pentagon,
            MaterialShapes.Gem,
            MaterialShapes.Sunny,
            MaterialShapes.VerySunny,
            MaterialShapes.Cookie4Sided,
            MaterialShapes.Cookie6Sided,
            MaterialShapes.Cookie7Sided,
            MaterialShapes.Cookie9Sided,
            MaterialShapes.Cookie12Sided,
            MaterialShapes.Ghostish,
            MaterialShapes.Clover4Leaf,
            MaterialShapes.Clover8Leaf,
            MaterialShapes.SoftBurst,
            MaterialShapes.Flower,
            MaterialShapes.Puffy,
            MaterialShapes.PuffyDiamond,
            MaterialShapes.Heart,
        )

// Staggered columns: each card goes into whichever column is currently shortest.
@Composable
fun MoodGrid(
    moods: List<MoodAndGenres.Item>,
    covers: Map<String, String>,
    columnCount: Int,
    onVisible: (MoodAndGenres.Item) -> Unit,
    onClick: (MoodAndGenres.Item) -> Unit,
) {
    // New shapes on every visit, but they stay put while scrolling
    val shapeSeed = rememberSaveable { Random.nextInt() }
    val columns =
        remember(moods, columnCount) {
            val result = List(columnCount) { mutableListOf<Int>() }
            val heights = FloatArray(columnCount)
            moods.indices.forEach { index ->
                val shortest = heights.indices.minBy { heights[it] }
                result[shortest].add(index)
                heights[shortest] += sizePattern[index % sizePattern.size].height.value + 8f
            }
            result
        }

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        columns.forEach { indices ->
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                indices.forEach { index ->
                    val mood = moods[index]
                    LaunchedEffect(mood.coverKey) { onVisible(mood) }
                    MoodCard(
                        index = index,
                        shapeSeed = shapeSeed,
                        title = mood.title,
                        coverUrl = covers[mood.coverKey],
                        color = Color(mood.stripeColor.toInt()),
                        onClick = { onClick(mood) },
                    )
                }
            }
        }
    }
}

// coverUrl: null while loading, empty when there is no artwork.
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MoodCard(
    index: Int,
    shapeSeed: Int,
    title: String,
    coverUrl: String?,
    color: Color,
    onClick: () -> Unit,
) {
    val size = sizePattern[index % sizePattern.size]
    val cardShape = cornerPattern[index % cornerPattern.size]
    val artShape = artPolygons[Random(shapeSeed + title.hashCode()).nextInt(artPolygons.size)].toShape()

    val opaque = color.copy(alpha = 1f)
    val grey = (0.299f * opaque.red + 0.587f * opaque.green + 0.114f * opaque.blue).let { Color(it, it, it) }
    val muted = lerp(opaque, grey, DESATURATION)

    Box(
        Modifier
            .fillMaxWidth()
            .height(size.height)
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .border(1.5.dp, muted, cardShape)
            .clickable(onClick = onClick),
    ) {
        val small = size == CardSize.SMALL
        CoverStack(
            coverUrl = coverUrl,
            color = muted,
            shape = artShape,
            step = size.step,
            modifier =
                if (small) {
                    Modifier.align(Alignment.CenterEnd).padding(end = 2.dp).size(64.dp)
                } else {
                    Modifier.fillMaxSize().padding(start = 4.dp, top = 46.dp, end = 2.dp, bottom = 4.dp)
                },
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .align(if (small) Alignment.CenterStart else Alignment.TopStart)
                    .padding(start = 14.dp, top = if (small) 0.dp else 16.dp, end = if (small) 66.dp else 14.dp),
        )
    }
}

// The cover in an expressive shape, with three solid copies fanned out behind it
@Composable
private fun CoverStack(
    coverUrl: String?,
    color: Color,
    shape: androidx.compose.ui.graphics.Shape,
    step: Dp,
    modifier: Modifier = Modifier,
) {
    var imageLoaded by remember(coverUrl) { mutableStateOf(false) }
    val outline = Color.White.copy(alpha = 0.55f)
    // Paint the artwork in shades of the card's colour
    val tint =
        remember(color) {
            ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        0.299f * color.red, 0.587f * color.red, 0.114f * color.red, 0f, 0f,
                        0.299f * color.green, 0.587f * color.green, 0.114f * color.green, 0f, 0f,
                        0.299f * color.blue, 0.587f * color.blue, 0.114f * color.blue, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }

    Box(modifier.padding(start = step * 3, bottom = step * 3)) {
        for (layer in 3 downTo 1) {
            Box(
                Modifier
                    .fillMaxSize()
                    .offset(x = -step * layer, y = step * layer)
                    .clip(shape)
                    .background(color)
                    .border(1.dp, outline, shape),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .clip(shape)
                .background(lerp(color, Color.Black, 0.6f))
                .border(1.dp, outline, shape),
        ) {
            if (!imageLoaded && coverUrl != "") {
                Box(Modifier.fillMaxSize().shimmer().background(Color.White.copy(alpha = 0.15f)))
            }
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = tint,
                onSuccess = { imageLoaded = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

// Shown until the list of moods arrives
@Composable
fun MoodCardPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(MoodCardHeight)
            .shimmer()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
    )
}

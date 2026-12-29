package com.metrolist.music.ui.screens.search

import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import kotlin.math.hypot
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.border
import com.metrolist.music.ui.icons.painterResource
import com.metrolist.music.R
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

val MoodCardHeight = 68.dp

// How much colour to take out of YouTube's mood colours: 0 = none, 1 = fully grey
private const val DESATURATION = 0.45f

private enum class CardSize(
    val height: Dp,
) {
    SMALL(68.dp),
    MEDIUM(148.dp),
    LARGE(222.dp),
}

private val cardShape = RoundedCornerShape(18.dp)
private val coverShape = RoundedCornerShape(13.dp)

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

// Staggered columns: each card goes into whichever column is currently shortest.
@Composable
fun MoodGrid(
    moods: List<MoodAndGenres.Item>,
    covers: Map<String, String>,
    columnCount: Int,
    onVisible: (MoodAndGenres.Item) -> Unit,
    onClick: (MoodAndGenres.Item) -> Unit,
) {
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
                        size = sizePattern[index % sizePattern.size],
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
@Composable
private fun MoodCard(
    size: CardSize,
    title: String,
    coverUrl: String?,
    color: Color,
    onClick: () -> Unit,
) {
    val opaque = color.copy(alpha = 1f)
    val grey = (0.299f * opaque.red + 0.587f * opaque.green + 0.114f * opaque.blue).let { Color(it, it, it) }
    val muted = lerp(opaque, grey, DESATURATION)

    Box(
        Modifier
            .fillMaxWidth()
            .height(size.height)
            .clip(cardShape)
            .border(1.5.dp, muted, cardShape)
            .clickable(onClick = onClick)
            // Gap between the outline and the cover
            .padding(4.dp),
    ) {
        Cover(
            coverUrl = coverUrl,
            color = muted,
            modifier = Modifier.fillMaxSize(),
        )
        Text(
            text = title,
            // A soft shadow keeps the title readable on bright covers
            style =
                MaterialTheme.typography.titleSmall.copy(
                    shadow = Shadow(color = Color.Black.copy(alpha = 0.9f), offset = Offset(0f, 2f), blurRadius = 8f),
                ),
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun Cover(
    coverUrl: String?,
    color: Color,
    modifier: Modifier = Modifier,
) {
    var imageLoaded by remember(coverUrl) { mutableStateOf(false) }
    Box(
        modifier
            .clip(coverShape)
            .background(lerp(color, Color.Black, 0.25f))
            // Vignette: darkens towards the edges and corners
            .drawWithCache {
                val vignette =
                    Brush.radialGradient(
                        0.45f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.6f),
                        center = size.center,
                        radius = (hypot(size.width, size.height) / 2).coerceAtLeast(1f),
                    )
                onDrawWithContent {
                    drawContent()
                    drawRect(vignette)
                }
            },
    ) {
        // Placeholder: a music note, shimmering while the cover loads and still if there is none
        if (!imageLoaded) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(if (coverUrl != "") Modifier.shimmer() else Modifier)
                        .background(Color.White.copy(alpha = 0.12f)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.music_note),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier.fillMaxSize(0.5f),
                )
            }
        }
        AsyncImage(
            model = coverUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onSuccess = { imageLoaded = true },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

// Shown until the list of moods arrives
@Composable
fun MoodCardPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(MoodCardHeight)
            .shimmer()
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
    )
}

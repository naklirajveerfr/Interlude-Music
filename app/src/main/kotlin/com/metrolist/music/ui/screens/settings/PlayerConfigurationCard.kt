package com.metrolist.music.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.constants.PlayerBackgroundStyle
import com.metrolist.music.constants.PlayerStyle
import com.metrolist.music.ui.icons.painterResource

// Same height as the account card on the main settings page.
private val CardHeight = 172.dp
private val PreviewWidth = 96.dp
private val PreviewHeight = 176.dp

// Decode sizes for the preview, kept tiny so the settings page stays smooth.
private const val COVER_PX = 128
private const val BLUR_PX = 16

/** The big entry to Player Configuration, with a tilted miniature of the current player. */
@Composable
fun PlayerConfigurationCard(
    style: PlayerStyle,
    background: PlayerBackgroundStyle,
    onClick: () -> Unit,
) {
    val metadata = LocalPlayerConnection.current?.mediaMetadata?.collectAsStateWithLifecycle()
    val coverUrl = metadata?.value?.thumbnailUrl
    val shape = RoundedCornerShape(32.dp)
    val accent = MaterialTheme.colorScheme.primary

    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(CardHeight)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                // A soft accent glow behind the preview.
                .background(Brush.radialGradient(listOf(accent.copy(alpha = 0.28f), Color.Transparent)))
                .border(1.dp, accent.copy(alpha = 0.45f), shape)
                .clickable(onClick = onClick),
    ) {
        MiniPlayerScreen(
            style = style,
            background = background,
            coverUrl = coverUrl,
            modifier =
                Modifier
                    .offset(x = 22.dp, y = 24.dp)
                    .graphicsLayer { rotationZ = -10f },
        )

        Column(
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 140.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(R.string.player_configuration),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Text(
                text = stringResource(R.string.player_configuration_card_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MiniPlayerScreen(
    style: PlayerStyle,
    background: PlayerBackgroundStyle,
    coverUrl: String?,
    modifier: Modifier = Modifier,
) {
    val fullBleed = style == PlayerStyle.FULLART || style == PlayerStyle.SPOTIFY
    val themed = !fullBleed && background == PlayerBackgroundStyle.DEFAULT
    val ink = if (themed) MaterialTheme.colorScheme.onSurface else Color.White
    val base = if (themed) MaterialTheme.colorScheme.surfaceContainerLowest else Color.Black
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier =
            modifier
                .size(PreviewWidth, PreviewHeight)
                .shadow(12.dp, shape)
                .clip(shape)
                .background(base)
                .border(1.5.dp, Color.White.copy(alpha = 0.25f), shape),
    ) {
        if (fullBleed) {
            Cover(coverUrl, COVER_PX, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 0.75f to Color.Black)))
        } else {
            when (background) {
                PlayerBackgroundStyle.BLUR -> {
                    // A tiny image stretched up looks blurred and costs far less than a real blur.
                    if (coverUrl != null) Cover(coverUrl, BLUR_PX, Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                }
                PlayerBackgroundStyle.GRADIENT ->
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.7f), Color.Black))))
                PlayerBackgroundStyle.AMBIENT ->
                    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(accent.copy(alpha = 0.75f), Color.Transparent))))
                PlayerBackgroundStyle.DEFAULT, PlayerBackgroundStyle.NONE -> Unit
            }
            val coverSize = if (style == PlayerStyle.MINIMAL) 66.dp else 76.dp
            Cover(
                coverUrl,
                COVER_PX,
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp)
                    .size(coverSize)
                    .clip(RoundedCornerShape(8.dp)),
            )
        }

        Bar(x = 10.dp, y = 106.dp, width = 52.dp, height = 6.dp, color = ink.copy(alpha = 0.85f))
        Bar(x = 10.dp, y = 116.dp, width = 32.dp, height = 4.dp, color = ink.copy(alpha = 0.45f))
        Bar(x = 10.dp, y = 129.dp, width = 76.dp, height = 3.dp, color = ink.copy(alpha = 0.25f))
        Bar(x = 10.dp, y = 129.dp, width = 30.dp, height = 3.dp, color = ink.copy(alpha = 0.85f))

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .offset(y = 140.dp)
                    .height(18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(7.dp).background(ink.copy(alpha = 0.5f), CircleShape))
            Box(
                Modifier.size(if (style == PlayerStyle.MINIMAL) 26.dp else 18.dp, 18.dp).background(ink, CircleShape),
            )
            Box(Modifier.size(7.dp).background(ink.copy(alpha = 0.5f), CircleShape))
        }
    }
}

@Composable
private fun Cover(
    url: String?,
    pixels: Int,
    modifier: Modifier = Modifier,
) {
    if (url == null) {
        Box(modifier.background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.music_note),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(28.dp),
            )
        }
        return
    }
    val context = LocalContext.current
    val request =
        remember(url, pixels) {
            ImageRequest
                .Builder(context)
                .data(url)
                .size(pixels, pixels)
                .build()
        }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

@Composable
private fun BoxScope.Bar(
    x: Dp,
    y: Dp,
    width: Dp,
    height: Dp,
    color: Color,
) {
    Box(
        Modifier
            .align(Alignment.TopStart)
            .offset(x, y)
            .size(width, height)
            .background(color, CircleShape),
    )
}

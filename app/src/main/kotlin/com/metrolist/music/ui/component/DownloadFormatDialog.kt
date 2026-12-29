/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.metrolist.music.R
import com.metrolist.music.constants.AudioQuality
import com.metrolist.music.playback.DownloadUtil
import com.metrolist.music.ui.theme.LocalFrostedUi
import com.metrolist.music.ui.theme.glass
import kotlinx.coroutines.launch

// A small panel that grows out of the spot where Download was tapped.
@Composable
fun DownloadFormatDialog(downloadUtil: DownloadUtil) {
    val pending by downloadUtil.pendingDownloads.collectAsStateWithLifecycle()
    if (pending.isEmpty()) return

    val tap = remember { LastTouch.position }
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var windowOrigin by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(Unit) {
        progress.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 600f))
    }

    // Shrink back into the tap point before acting.
    fun close(action: () -> Unit) {
        scope.launch {
            progress.animateTo(0f, tween(120))
            action()
        }
    }

    Dialog(
        onDismissRequest = { close(downloadUtil::cancelDownloads) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.setDimAmount(0f)
            window?.setWindowAnimations(0)
        }

        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { windowOrigin = it.positionOnScreen() }
                .pointerInput(Unit) { detectTapGestures { close(downloadUtil::cancelDownloads) } },
        ) {
            val shape = RoundedCornerShape(20.dp)
            Surface(
                shape = shape,
                color = if (LocalFrostedUi.current) Color.Transparent else AlertDialogDefaults.containerColor,
                shadowElevation = if (LocalFrostedUi.current) 0.dp else 8.dp,
                modifier =
                    Modifier
                        .layout { measurable, constraints ->
                            val panel = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                val origin = windowOrigin ?: return@layout
                                val margin = 12.dp.roundToPx()
                                // Centre of the screen if the tap position isn't known.
                                val point =
                                    if (tap == Offset.Unspecified) {
                                        Offset(constraints.maxWidth / 2f, constraints.maxHeight / 2f)
                                    } else {
                                        tap - origin
                                    }
                                val maxX = (constraints.maxWidth - panel.width - margin).coerceAtLeast(margin)
                                val maxY = (constraints.maxHeight - panel.height - margin * 4).coerceAtLeast(margin)
                                val x = (point.x.toInt() - panel.width / 2).coerceIn(margin, maxX)
                                // Below the tap when there is room, otherwise above it.
                                val below = point.y.toInt() + margin
                                val y =
                                    (if (below <= maxY) below else point.y.toInt() - panel.height - margin)
                                        .coerceIn(margin, maxY)
                                panel.placeWithLayer(x, y) {
                                    transformOrigin =
                                        TransformOrigin(
                                            ((point.x - x) / panel.width).coerceIn(0f, 1f),
                                            ((point.y - y) / panel.height).coerceIn(0f, 1f),
                                        )
                                    val scale = 0.3f + 0.7f * progress.value
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = progress.value.coerceIn(0f, 1f)
                                }
                            }
                        }.width(200.dp)
                        .glass(shape, tintAlpha = 0.55f)
                        // Taps on the panel itself must not close it.
                        .pointerInput(Unit) { detectTapGestures {} },
            ) {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Text(
                        text = stringResource(R.string.download_format_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                    listOf(
                        AudioQuality.OPUS to R.string.audio_quality_opus,
                        AudioQuality.AAC to R.string.audio_quality_aac,
                    ).forEach { (format, label) ->
                        Text(
                            text = stringResource(label),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { close { downloadUtil.confirmDownloads(format) } }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

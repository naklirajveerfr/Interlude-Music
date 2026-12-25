/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.metrolist.music.constants.ShowPlaybackDebugLogsKey
import com.metrolist.music.utils.PlaybackDebugEntry
import com.metrolist.music.utils.PlaybackDebugLog
import com.metrolist.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.Locale
import java.text.SimpleDateFormat

/** Max number of log lines to show in the overlay. */
private val MAX_LINES = 15

@Composable
fun PlaybackDebugOverlay(
    modifier: Modifier = Modifier,
) {
    val showDebugLogs = rememberPreference(
        key = ShowPlaybackDebugLogsKey,
        defaultValue = false,
    )

    if (!showDebugLogs.value) return

    val entries = remember { mutableStateOf<List<PlaybackDebugEntry>>(PlaybackDebugLog.snapshot()) }

    // Poll for new log entries so the overlay updates in real time
    LaunchedEffect(Unit) {
        while (true) {
            withContext(Dispatchers.Default) {
                delay(500)
            }
            val newSnapshot = PlaybackDebugLog.snapshot()
            if (newSnapshot != entries.value) {
                entries.value = newSnapshot
            }
        }
    }

    val dateFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    Column(
        modifier = modifier
            .pointerInput(Unit) { }
            .widthIn(max = 400.dp)
            .background(
                color = Color(0xAA1A1A1A),
                shape = RoundedCornerShape(8.dp),
            )
            .border(
                width = 1.dp,
                color = Color(0xFF4A4A4A),
                shape = RoundedCornerShape(8.dp),
            )
            .padding(12.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = "Playback Debug Log",
            style = MaterialTheme.typography.labelLarge,
            color = Color(0xFF00E676),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        entries.value.takeLast(MAX_LINES).reversed().forEach { entry: PlaybackDebugEntry ->
            val time = dateFormat.format(Date(entry.time))
            Text(
                text = "[$time] ${entry.message}",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                modifier = Modifier.padding(vertical = 1.dp),
            )
        }
    }
}

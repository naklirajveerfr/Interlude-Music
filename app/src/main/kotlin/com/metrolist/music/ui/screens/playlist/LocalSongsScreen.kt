/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.playlist

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.metrolist.music.LocalPlayerAwareWindowInsets
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.extensions.toMediaItem
import com.metrolist.music.models.MediaMetadata
import com.metrolist.music.playback.queues.ListQueue
import com.metrolist.music.ui.component.GlassTopAppBar
import com.metrolist.music.ui.component.MediaMetadataListItem
import com.metrolist.music.ui.icons.painterResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val audioPermission =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

private fun loadLocalSongs(context: Context): List<MediaMetadata> {
    val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
    val albumArt = Uri.parse("content://media/external/audio/albumart")
    val columns =
        arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
        )
    val songs = mutableListOf<MediaMetadata>()
    context.contentResolver
        .query(
            collection,
            columns,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val artist = cursor.getString(2)?.takeIf { it != MediaStore.UNKNOWN_STRING }
                songs +=
                    MediaMetadata(
                        id = ContentUris.withAppendedId(collection, cursor.getLong(0)).toString(),
                        title = cursor.getString(1).orEmpty(),
                        artists = listOfNotNull(artist?.let { MediaMetadata.Artist(id = null, name = it) }),
                        duration = (cursor.getLong(3) / 1000).toInt(),
                        thumbnailUrl = ContentUris.withAppendedId(albumArt, cursor.getLong(4)).toString(),
                    )
            }
        }
    return songs
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalSongsScreen(navController: NavController) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsStateWithLifecycle()
    val current by playerConnection.mediaMetadata.collectAsStateWithLifecycle()

    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    // null while loading
    var songs by remember { mutableStateOf<List<MediaMetadata>?>(null) }

    LaunchedEffect(granted) {
        if (granted) {
            songs = withContext(Dispatchers.IO) { runCatching { loadLocalSongs(context) }.getOrDefault(emptyList()) }
        } else {
            launcher.launch(audioPermission)
        }
    }

    val title = stringResource(R.string.library_local)

    fun play(
        list: List<MediaMetadata>,
        index: Int,
    ) = playerConnection.playQueue(ListQueue(title = title, items = list.map { it.toMediaItem() }, startIndex = index))

    Column(Modifier.fillMaxSize()) {
        GlassTopAppBar(
            title = { Text(title) },
            navigationIcon = {
                IconButton(onClick = { navController.navigateUp() }) {
                    Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                }
            },
            actions = {
                val list = songs.orEmpty()
                if (list.isNotEmpty()) {
                    IconButton(onClick = { play(list, 0) }) {
                        Icon(painterResource(R.drawable.play), contentDescription = stringResource(R.string.play))
                    }
                    IconButton(onClick = { play(list.shuffled(), 0) }) {
                        Icon(painterResource(R.drawable.shuffle), contentDescription = stringResource(R.string.shuffle))
                    }
                }
            },
        )

        val list = songs
        when {
            !granted || list?.isEmpty() == true -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                ) {
                    Text(
                        text = stringResource(if (granted) R.string.local_songs_empty else R.string.local_songs_permission),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                    )
                    if (!granted) {
                        Button(onClick = { launcher.launch(audioPermission) }) {
                            Text(stringResource(R.string.local_songs_allow))
                        }
                    }
                }
            }

            list != null -> {
                val bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding()
                LazyColumn(contentPadding = PaddingValues(bottom = bottom)) {
                    items(list, key = { it.id }) { song ->
                        MediaMetadataListItem(
                            mediaMetadata = song,
                            isActive = song.id == current?.id,
                            isPlaying = isPlaying,
                            modifier =
                                Modifier.clickable {
                                    if (song.id == current?.id) {
                                        playerConnection.togglePlayPause()
                                    } else {
                                        play(list, list.indexOf(song))
                                    }
                                },
                        )
                    }
                }
            }
        }
    }
}

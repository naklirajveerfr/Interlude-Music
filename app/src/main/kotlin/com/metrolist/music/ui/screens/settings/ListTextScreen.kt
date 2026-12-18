package com.metrolist.music.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.metrolist.music.LocalDatabase
import com.metrolist.music.LocalPlayerAwareWindowInsets
import com.metrolist.music.R
import com.metrolist.music.constants.ListThumbnailSize
import com.metrolist.music.constants.ListTitleWeightKey
import com.metrolist.music.constants.ThumbnailCornerRadius
import com.metrolist.music.ui.component.GlassTopAppBar
import com.metrolist.music.ui.component.ListItem
import com.metrolist.music.ui.component.SongListItem
import com.metrolist.music.ui.icons.painterResource
import com.metrolist.music.ui.theme.ListTitleWeight
import com.metrolist.music.ui.theme.LocalListTitleWeight
import com.metrolist.music.utils.rememberEnumPreference

// Shown only when there are no songs on the device yet.
private val PlaceholderSongs =
    listOf(
        "Supreme" to "Shubh",
        "On The Radar Freestyle" to "Drake and Central Cee",
        "No Pole" to "Don Toliver",
        "Sprinter" to "Santan Dave and Central Cee",
    )

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ListTextScreen(navController: NavController) {
    val (weight, onWeightChange) = rememberEnumPreference(ListTitleWeightKey, ListTitleWeight.SEMI_BOLD)

    val database = LocalDatabase.current
    val previewSongs by remember(database) { database.mostListenedSongsWithCover(4) }
        .collectAsStateWithLifecycle(initialValue = null)
    // The tapped row gets the playing highlight, so the ambient light can be seen with each cover.
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                ).verticalScroll(rememberScrollState())
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            CompositionLocalProvider(LocalListTitleWeight provides weight) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    val songs = previewSongs
                    if (songs?.isEmpty() == true) {
                        PlaceholderSongs.forEachIndexed { index, (title, artist) ->
                            ListItem(
                                modifier = Modifier.clickable { selectedIndex = index },
                                title = title,
                                subtitle = artist,
                                isActive = index == selectedIndex,
                                thumbnailContent = {
                                    Box(
                                        modifier =
                                            Modifier
                                                .size(ListThumbnailSize)
                                                .clip(RoundedCornerShape(ThumbnailCornerRadius))
                                                .background(MaterialTheme.colorScheme.secondaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.music_note),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                    }
                                },
                            )
                        }
                    } else {
                        songs?.forEachIndexed { index, song ->
                            SongListItem(
                                song = song,
                                modifier = Modifier.fillMaxWidth().clickable { selectedIndex = index },
                                isActive = index == selectedIndex,
                                isPlaying = index == selectedIndex,
                                isSwipeable = false,
                                showDownloadIcon = false,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.text_weight),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ListTitleWeight.entries.forEach { option ->
                        FilterChip(
                            selected = option == weight,
                            onClick = { onWeightChange(option) },
                            label = {
                                Text(
                                    text =
                                        stringResource(
                                            when (option) {
                                                ListTitleWeight.SLIM -> R.string.weight_slim
                                                ListTitleWeight.NORMAL -> R.string.weight_normal
                                                ListTitleWeight.SEMI_BOLD -> R.string.weight_semi_bold
                                                ListTitleWeight.BOLD -> R.string.weight_bold
                                                ListTitleWeight.EXTRA_BOLD -> R.string.weight_extra_bold
                                            },
                                        ),
                                    fontWeight = option.fontWeight,
                                )
                            },
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    GlassTopAppBar(
        title = { Text(stringResource(R.string.list_text_style)) },
        navigationIcon = {
            IconButton(onClick = { navController.navigateUp() }) {
                Icon(
                    painter = painterResource(R.drawable.arrow_back),
                    contentDescription = stringResource(R.string.cd_back),
                )
            }
        },
    )
}

/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import com.metrolist.music.ui.theme.GlassBorderColor
import com.metrolist.music.ui.theme.LocalFrostedUi
import androidx.compose.foundation.layout.asPaddingValues
import com.metrolist.music.ui.component.GlassTopAppBar
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.metrolist.music.ui.icons.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.navigation.NavController
import com.metrolist.music.BuildConfig
import com.metrolist.music.LocalPlayerAwareWindowInsets
import com.metrolist.music.R
import com.metrolist.music.ui.component.IconButton
import com.metrolist.music.ui.component.Material3SettingsGroup
import com.metrolist.music.ui.component.Material3SettingsItem
import com.metrolist.music.ui.component.ReleaseNotesCard
import com.metrolist.music.ui.utils.backToMain
import com.metrolist.music.utils.UpdateInstaller
import com.metrolist.music.utils.Updater
import androidx.compose.runtime.remember

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    latestVersionName: String,
) {
    val context = LocalContext.current
    val isAndroid12OrLater = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val hasAndroidAuto = remember {
        try {
            context.packageManager.getPackageInfo(
                "com.google.android.projection.gearhead", 0
            )
            true
        } catch (e: Exception) {
            false
        }
    }

    var query by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    BackHandler(enabled = query.isNotEmpty()) { query = "" }

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(
            Modifier.windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Top
                )
            )
        )

        // Account card — tapping the card body opens the account page
        AccountCard(
            navController = navController,
            onClick = { navController.navigate("settings/account") },
        )

        Spacer(modifier = Modifier.height(24.dp))

        TextField(
            value = query,
            onValueChange = { query = it },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (LocalFrostedUi.current) {
                            Modifier.border(0.75.dp, GlassBorderColor, CircleShape)
                        } else {
                            Modifier
                        },
                    ),
            placeholder = { Text("Search settings") },
            leadingIcon = { Icon(painterResource(R.drawable.search), contentDescription = null) },
            trailingIcon =
                if (query.isNotEmpty()) {
                    {
                        androidx.compose.material3.IconButton(onClick = { query = "" }) {
                            Icon(painterResource(R.drawable.close), contentDescription = "Clear search")
                        }
                    }
                } else {
                    null
                },
            singleLine = true,
            shape = CircleShape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            colors =
                TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
        )

        if (query.isNotBlank()) {
            val entries =
                settingsSearchEntries +
                    (if (hasAndroidAuto) androidAutoSearchEntries else emptyList()) +
                    (if (BuildConfig.UPDATER_AVAILABLE) updaterSearchEntries else emptyList())
            val words = query.trim().split(Regex("\\s+"))
            val results =
                entries.filter { entry ->
                    val text = context.getString(entry.title) + " " + context.getString(entry.page)
                    words.all { text.contains(it, ignoreCase = true) }
                }

            Spacer(modifier = Modifier.height(16.dp))

            if (results.isEmpty()) {
                Text(
                    text = "No settings found",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            } else {
                Material3SettingsGroup(
                    items =
                        results.map { entry ->
                            Material3SettingsItem(
                                icon = painterResource(entry.icon),
                                title = { Text(stringResource(entry.title)) },
                                description = { Text(stringResource(entry.page)) },
                                onClick = {
                                    focusManager.clearFocus()
                                    navController.navigate(entry.route)
                                },
                            )
                        },
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        } else {
            Spacer(modifier = Modifier.height(16.dp))

            // User Interface Section
            Material3SettingsGroup(
                title = stringResource(R.string.settings_section_ui),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.palette),
                        title = { Text(stringResource(R.string.appearance)) },
                        onClick = { navController.navigate("settings/appearance") }
                    )
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Player & Content Section (moved up and combined with content)
            Material3SettingsGroup(
                title = stringResource(R.string.settings_section_player_content),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.play),
                        title = { Text(stringResource(R.string.player_and_audio)) },
                        onClick = { navController.navigate("settings/player") }
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.language),
                        title = { Text(stringResource(R.string.content)) },
                        onClick = { navController.navigate("settings/content") }
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.translate),
                        title = { Text(stringResource(R.string.ai_lyrics_translation)) },
                        onClick = { navController.navigate("settings/ai") }
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.notification),
                        title = { Text(stringResource(R.string.notifications)) },
                        onClick = { navController.navigate("settings/notifications") }
                    )
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Android Auto Section — only shown if Android Auto is installed
            if (hasAndroidAuto) {
                Material3SettingsGroup(
                    title = "Android Auto",
                    items = listOf(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.ic_android_auto),
                            title = { Text(stringResource(R.string.android_auto)) },
                            onClick = { navController.navigate("settings/android_auto") }
                        )
                    )
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        
            // Privacy & Security Section
            Material3SettingsGroup(
                title = stringResource(R.string.settings_section_privacy),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.security),
                        title = { Text(stringResource(R.string.privacy)) },
                        onClick = { navController.navigate("settings/privacy") }
                    )
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Storage & Data Section
            Material3SettingsGroup(
                title = stringResource(R.string.settings_section_storage),
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.storage),
                        title = { Text(stringResource(R.string.storage)) },
                        onClick = { navController.navigate("settings/storage") }
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.restore),
                        title = { Text(stringResource(R.string.backup_restore)) },
                        onClick = { navController.navigate("settings/backup_restore") }
                    )
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            // System & About Section
            Material3SettingsGroup(
                title = stringResource(R.string.settings_section_system),
                items = buildList {
                    if (isAndroid12OrLater) {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.link),
                                title = { Text(stringResource(R.string.default_links)) },
                                onClick = {
                                    try {
                                        val intent = Intent(
                                            Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
                                            "package:${context.packageName}".toUri()
                                        )
                                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        when (e) {
                                            is ActivityNotFoundException -> {
                                                Toast.makeText(
                                                    context,
                                                    R.string.open_app_settings_error,
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }

                                            is SecurityException -> {
                                                Toast.makeText(
                                                    context,
                                                    R.string.open_app_settings_error,
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }

                                            else -> {
                                                Toast.makeText(
                                                    context,
                                                    R.string.open_app_settings_error,
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    }
                                }
                            )
                        )
                    }
                    if (BuildConfig.UPDATER_AVAILABLE) {
                        add(
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.update),
                                title = { Text(stringResource(R.string.updater)) },
                                onClick = { navController.navigate("settings/updater") }
                            )
                        )
                    }
                    val showChangelog = com.metrolist.music.LocalChangelogState.current
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.newspaper),
                            title = { Text(stringResource(R.string.changelog)) },
                            onClick = { showChangelog.value = true }
                        )
                    )
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.favorite),
                            title = { Text(stringResource(R.string.support)) },
                            onClick = { navController.navigate("settings/support") }
                        )
                    )
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.info),
                            title = { Text(stringResource(R.string.about)) },
                            onClick = { navController.navigate("settings/about") }
                        )
                    )
                    if (BuildConfig.UPDATER_AVAILABLE && latestVersionName != BuildConfig.BASE_VERSION_NAME) {
                        val releaseInfo = Updater.getCachedLatestRelease()
                        val downloadUrl = releaseInfo?.let { Updater.getDownloadUrlForCurrentVariant(it) }

                        if (downloadUrl != null) {
                            add(
                                Material3SettingsItem(
                                    icon = painterResource(R.drawable.update),
                                    title = { 
                                        Text(
                                            text = stringResource(R.string.new_version_available),
                                        )
                                    },
                                    description = {
                                        Text(
                                            text = latestVersionName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    },
                                    showBadge = true,
                                    onClick = { UpdateInstaller.install(context, releaseInfo) }
                                )
                            )
                        }
                    }
                }
            )
        if (BuildConfig.UPDATER_AVAILABLE && latestVersionName != BuildConfig.BASE_VERSION_NAME) {
                Spacer(modifier = Modifier.height(16.dp))
                ReleaseNotesCard()
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    GlassTopAppBar(
        title = { Text(stringResource(R.string.settings)) },
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null
                )
            }
        }
    )
}

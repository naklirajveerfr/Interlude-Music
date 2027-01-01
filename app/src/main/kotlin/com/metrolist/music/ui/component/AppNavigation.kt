/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.component

import com.metrolist.music.ui.theme.fadingGlass
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import com.metrolist.music.ui.theme.LocalFrostedUi
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import com.metrolist.music.ui.theme.glass
import com.metrolist.music.ui.theme.GlassBorderColor
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import com.metrolist.music.ui.icons.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.metrolist.music.ui.screens.Screens
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private const val PillSlideNanos = 350_000_000L
private const val PillMaxStepNanos = 32_000_000L

@Stable
private fun isRouteSelected(currentRoute: String?, screenRoute: String, navigationItems: List<Screens>): Boolean {
    if (currentRoute == null) return false
    if (currentRoute == screenRoute) return true
    if (navigationItems.any { it.route == screenRoute } &&
        currentRoute.startsWith("$screenRoute/")) return true

    // Fix: match the route template, not the resolved route
    if (screenRoute == "search_input" &&
        (currentRoute.startsWith("search/") || currentRoute == "search/{query}")) return true

    return false
}

@Composable
fun AppNavigationRail(
    navigationItems: List<Screens>,
    currentRoute: String?,
    onItemClick: (Screens, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    pureBlack: Boolean = false,
    onSearchLongClick: (() -> Unit)? = null,
    onHomeLongHold: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val viewConfiguration = LocalViewConfiguration.current

    val frosted = LocalFrostedUi.current
    // The rail sits inside the haze source, so it uses a translucent fill instead of a blur.
    NavigationRail(
        modifier = if (frosted) modifier.border(0.75.dp, GlassBorderColor) else modifier,
        containerColor =
            if (frosted) {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
            } else if (pureBlack) {
                Color.Black
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
    ) {
        Spacer(modifier = Modifier.weight(1f))

        navigationItems.forEach { screen ->
            val isSelected = remember(currentRoute, screen.route) {
                isRouteSelected(currentRoute, screen.route, navigationItems)
            }
            val currentIsSelected by rememberUpdatedState(isSelected)
            val iconRes = remember(isSelected, screen) {
                if (isSelected) screen.iconIdActive else screen.iconIdInactive
            }

            val isSearchItem = screen == Screens.Search && onSearchLongClick != null
            val isHomeHoldItem = screen == Screens.Home && onHomeLongHold != null
            val interactionSource = remember { MutableInteractionSource() }

            // Long press detection using InteractionSource
            if (isSearchItem || isHomeHoldItem) {
                LaunchedEffect(interactionSource) {
                    var isLongClick = false
                    interactionSource.interactions.collectLatest { interaction ->
                        when (interaction) {
                            is PressInteraction.Press -> {
                                isLongClick = false
                                delay(if (isHomeHoldItem) 15_000L else viewConfiguration.longPressTimeoutMillis)
                                isLongClick = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (isHomeHoldItem) onHomeLongHold.invoke() else onSearchLongClick?.invoke()
                            }
                            is PressInteraction.Release -> {
                                if (!isLongClick) {
                                    onItemClick(screen, currentIsSelected)
                                }
                            }
                            is PressInteraction.Cancel -> {
                                isLongClick = false
                            }
                        }
                    }
                }
            }

            NavigationRailItem(
                selected = isSelected,
                onClick = {
                    if (!isSearchItem && !isHomeHoldItem) {
                        onItemClick(screen, currentIsSelected)
                    }
                    // Long presses are handled via InteractionSource
                },
                interactionSource = interactionSource,
                icon = {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = stringResource(screen.titleId)
                    )
                }
            )
        }

        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
fun AppNavigationBar(
    navigationItems: List<Screens>,
    currentRoute: String?,
    onItemClick: (Screens, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    pureBlack: Boolean = false,
    oldStyle: Boolean = false,
    slimNav: Boolean = false,
    onSearchLongClick: (() -> Unit)? = null,
    onHomeLongHold: (() -> Unit)? = null,
) {
    val contentColor = if (pureBlack) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    val haptics = LocalHapticFeedback.current
    val viewConfiguration = LocalViewConfiguration.current

    val selectedColor = if (pureBlack) Color.White else MaterialTheme.colorScheme.onSurface
    val unselectedColor = contentColor.copy(alpha = if (pureBlack) 0.6f else 1f)

    val barContent: @Composable RowScope.() -> Unit = {
        navigationItems.forEach { screen ->
            val isSelected = remember(currentRoute, screen.route) {
                isRouteSelected(currentRoute, screen.route, navigationItems)
            }
            val currentIsSelected by rememberUpdatedState(isSelected)
            val iconRes = remember(isSelected, screen) {
                if (isSelected) screen.iconIdActive else screen.iconIdInactive
            }

            val isSearchItem = screen == Screens.Search && onSearchLongClick != null
            val isHomeHoldItem = screen == Screens.Home && onHomeLongHold != null
            val interactionSource = remember { MutableInteractionSource() }

            // Long press detection using InteractionSource
            if (isSearchItem || isHomeHoldItem) {
                LaunchedEffect(interactionSource) {
                    var isLongClick = false
                    interactionSource.interactions.collectLatest { interaction ->
                        when (interaction) {
                            is PressInteraction.Press -> {
                                isLongClick = false
                                delay(if (isHomeHoldItem) 15_000L else viewConfiguration.longPressTimeoutMillis)
                                isLongClick = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (isHomeHoldItem) onHomeLongHold.invoke() else onSearchLongClick?.invoke()
                            }
                            is PressInteraction.Release -> {
                                if (!isLongClick) {
                                    onItemClick(screen, currentIsSelected)
                                }
                            }
                            is PressInteraction.Cancel -> {
                                isLongClick = false
                            }
                        }
                    }
                }
            }

            NavigationBarItem(
                selected = isSelected,
                onClick = {
                    if (!isSearchItem && !isHomeHoldItem) {
                        onItemClick(screen, currentIsSelected)
                    }
                    // Long presses are handled via InteractionSource
                },
                interactionSource = interactionSource,
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = Color.Transparent,
                    selectedIconColor = selectedColor,
                    selectedTextColor = selectedColor,
                    unselectedIconColor = unselectedColor,
                    unselectedTextColor = unselectedColor,
                ),
                icon = {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = stringResource(screen.titleId)
                    )
                },
                label = if (oldStyle && !slimNav) {
                    {
                        androidx.compose.material3.Text(
                            text = stringResource(screen.titleId),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                } else null
            )
        }
    }

    if (oldStyle) {
        OldNavigationBar(modifier, pureBlack, contentColor, barContent)
        return
    }

    // A rounded bar that floats above the bottom edge. The modifier also covers the space below it.
    val shape = CircleShape
    val selectedIndex = navigationItems.indexOfFirst { isRouteSelected(currentRoute, it.route, navigationItems) }
    // The highlight behind the selected icon slides from tab to tab.
    var pillPosition by remember { mutableFloatStateOf(selectedIndex.coerceAtLeast(0).toFloat()) }
    var pillPlaced by remember { mutableStateOf(false) }
    LaunchedEffect(selectedIndex) {
        if (selectedIndex < 0) return@LaunchedEffect
        val from = pillPosition
        val to = selectedIndex.toFloat()
        // The first tab shown gets the pill without a slide.
        if (!pillPlaced) {
            pillPlaced = true
            pillPosition = to
            return@LaunchedEffect
        }
        // Opening a page can stall a frame for a long time. Each frame moves the pill by
        // at most PillMaxStepNanos, so a stall delays the slide instead of skipping it.
        var played = 0L
        var last = withFrameNanos { it }
        while (played < PillSlideNanos) {
            val now = withFrameNanos { it }
            played += (now - last).coerceAtMost(PillMaxStepNanos)
            last = now
            val fraction = (played.toFloat() / PillSlideNanos).coerceAtMost(1f)
            pillPosition = from + (to - from) * FastOutSlowInEasing.transform(fraction)
        }
    }
    val pillColor = selectedColor.copy(alpha = 0.14f)

    Box(modifier = modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier
                // Just wide enough for the icons.
                .widthIn(max = (72 * navigationItems.size).dp)
                .fillMaxWidth()
                .height(com.metrolist.music.constants.FloatingNavBarHeight)
                // Same frosted glass and edge as the mini player.
                .glass(shape, tintAlpha = 0.3f, bordered = false, chrome = true, force = true)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), shape),
        ) {
            NavigationBar(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp)
                        .drawBehind {
                            if (selectedIndex < 0) return@drawBehind
                            // NavigationBar puts 8dp between its equally wide items.
                            val spacing = 8.dp.toPx()
                            val count = navigationItems.size
                            val itemWidth = (size.width - spacing * (count - 1)) / count
                            val fromStart = pillPosition * (itemWidth + spacing) + itemWidth / 2
                            val center = if (layoutDirection == LayoutDirection.Rtl) size.width - fromStart else fromStart
                            val pill = Size(minOf(56.dp.toPx(), itemWidth), 40.dp.toPx())
                            drawRoundRect(
                                color = pillColor,
                                topLeft = Offset(center - pill.width / 2, (size.height - pill.height) / 2),
                                size = pill,
                                cornerRadius = CornerRadius(pill.height / 2),
                            )
                        },
                containerColor = Color.Transparent,
                contentColor = contentColor,
                windowInsets = WindowInsets(0, 0, 0, 0),
                content = barContent,
            )
        }
    }
}

// The full-width bar, fading into the page above it.
@Composable
private fun OldNavigationBar(
    modifier: Modifier,
    pureBlack: Boolean,
    contentColor: Color,
    barContent: @Composable RowScope.() -> Unit,
) {
    if (LocalFrostedUi.current) {
        Box(modifier = modifier) {
            Box(Modifier.matchParentSize().fadingGlass(fadeTowardsBottom = false, tintAlpha = 0.55f))
            NavigationBar(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                contentColor = contentColor,
                content = barContent,
            )
        }
    } else {
        val containerColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer
        val fadeHeight = 28.dp
        NavigationBar(
            modifier =
                modifier.drawBehind {
                    // Fade drawn above the bar: transparent at the top, the bar color at the bar's top edge
                    val fade = fadeHeight.toPx()
                    drawRect(
                        brush =
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                colors = listOf(Color.Transparent, containerColor),
                                startY = -fade,
                                endY = 0f,
                            ),
                        topLeft = Offset(0f, -fade),
                        size = Size(size.width, fade),
                    )
                },
            containerColor = containerColor,
            contentColor = contentColor,
            content = barContent,
        )
    }
}

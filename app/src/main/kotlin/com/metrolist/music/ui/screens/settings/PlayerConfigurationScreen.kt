package com.metrolist.music.ui.screens.settings

import com.metrolist.music.ui.player.AMBIENT_SATURATION_DEFAULT
import com.metrolist.music.ui.player.AMBIENT_BRIGHTNESS_DEFAULT
import com.metrolist.music.ui.player.AMBIENT_SIZE_DEFAULT
import com.metrolist.music.constants.AmbientLightBreathingKey
import com.metrolist.music.constants.AmbientLightSaturationKey
import com.metrolist.music.constants.AmbientLightBrightnessKey
import com.metrolist.music.constants.AmbientLightSizeKey
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.constants.CropAlbumArtKey
import com.metrolist.music.constants.DarkModeKey
import com.metrolist.music.constants.HidePlayerThumbnailKey
import com.metrolist.music.constants.PlayerBackgroundStyle
import com.metrolist.music.constants.PlayerBackgroundStyleKey
import com.metrolist.music.constants.PlayerBlurLevelKey
import com.metrolist.music.constants.PlayerBlurOpacityKey
import com.metrolist.music.constants.PlayerButtonShape
import com.metrolist.music.constants.PlayerButtonShapeKey
import com.metrolist.music.constants.PlayerButtonsStyle
import com.metrolist.music.constants.PlayerButtonsStyleKey
import com.metrolist.music.constants.PlayerStyle
import com.metrolist.music.constants.PlayerStyleKey
import com.metrolist.music.constants.PureBlackKey
import com.metrolist.music.constants.SliderStyle
import com.metrolist.music.constants.SliderStyleKey
import com.metrolist.music.constants.SquigglySliderKey
import com.metrolist.music.constants.SwipeSensitivityKey
import com.metrolist.music.constants.SwipeThumbnailKey
import com.metrolist.music.ui.component.BottomSheetState
import com.metrolist.music.ui.component.PlayerSliderTrack
import com.metrolist.music.ui.component.SquigglySlider
import com.metrolist.music.ui.component.WavySlider
import com.metrolist.music.ui.icons.painterResource
import com.metrolist.music.ui.player.BottomSheetPlayer
import com.metrolist.music.ui.theme.PlayerSliderColors
import com.metrolist.music.utils.rememberEnumPreference
import com.metrolist.music.utils.rememberPreference
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

const val PlayerConfigurationRoute = "settings/appearance/player_config"

private val BarHeight = 84.dp
private val PanelCorner = 32.dp
private val FrameCorner = 36.dp

// Opens with a little overshoot so the container settles, closes without bouncing.
private val OpenSpring = spring<Float>(dampingRatio = 0.86f, stiffness = 380f)
private val CloseSpring = spring<Float>(dampingRatio = 1f, stiffness = 450f)

private enum class ConfigTab(
    val label: Int,
    val title: Int,
    val icon: Int,
) {
    PLAYER(R.string.player_config_tab_player, R.string.player_config_title_player, R.drawable.smartphone),
    BUTTONS(R.string.player_config_tab_buttons, R.string.player_config_title_buttons, R.drawable.skip_next),
    SLIDER(R.string.player_config_tab_slider, R.string.player_config_title_slider, R.drawable.sliders),
    BACKGROUND(R.string.player_config_tab_background, R.string.player_config_title_background, R.drawable.gradient),
    OTHER(R.string.player_config_tab_other, R.string.player_config_title_other, R.drawable.tune),
}

private enum class SliderChoice { DEFAULT, WAVY, SQUIGGLY, SLIM }

/** What the selected player style supports. Anything it doesn't is shown greyed out. */
private data class PlayerSupport(
    val buttons: Boolean,
    val slider: Boolean,
    val background: Boolean,
    val cropArt: Boolean,
)

private fun PlayerStyle.support(): PlayerSupport =
    when (this) {
        PlayerStyle.DEFAULT, PlayerStyle.MINIMAL -> PlayerSupport(buttons = true, slider = true, background = true, cropArt = true)
        // Full art always paints the blurred artwork itself and never crops it.
        PlayerStyle.FULLART -> PlayerSupport(buttons = true, slider = true, background = false, cropArt = false)
        PlayerStyle.SPOTIFY -> PlayerSupport(buttons = false, slider = false, background = false, cropArt = false)
    }

private fun ConfigTab.isAvailable(support: PlayerSupport): Boolean =
    when (this) {
        ConfigTab.BUTTONS -> support.buttons
        ConfigTab.SLIDER -> support.slider
        ConfigTab.BACKGROUND -> support.background
        else -> true
    }

private fun PlayerStyle.labelRes(): Int =
    when (this) {
        PlayerStyle.DEFAULT -> R.string.onboarding_player_style_default
        PlayerStyle.FULLART -> R.string.onboarding_player_style_fullart
        PlayerStyle.SPOTIFY -> R.string.onboarding_player_style_immersive
        PlayerStyle.MINIMAL -> R.string.onboarding_player_style_minimal
    }

@Composable
fun PlayerConfigurationScreen(navController: NavController) {
    val (playerStyle, onPlayerStyleChange) = rememberEnumPreference(PlayerStyleKey, PlayerStyle.DEFAULT)
    val (buttonsStyle, onButtonsStyleChange) = rememberEnumPreference(PlayerButtonsStyleKey, PlayerButtonsStyle.DEFAULT)
    val (buttonShape, onButtonShapeChange) = rememberEnumPreference(PlayerButtonShapeKey, PlayerButtonShape.ROUND)
    val (sliderStyle, onSliderStyleChange) = rememberEnumPreference(SliderStyleKey, SliderStyle.DEFAULT)
    val (squigglySlider, onSquigglySliderChange) = rememberPreference(SquigglySliderKey, defaultValue = false)
    val (background, onBackgroundChange) = rememberEnumPreference(PlayerBackgroundStyleKey, PlayerBackgroundStyle.DEFAULT)
    val (blurLevel, onBlurLevelChange) = rememberPreference(PlayerBlurLevelKey, defaultValue = 40f)
    val (blurOpacity, onBlurOpacityChange) = rememberPreference(PlayerBlurOpacityKey, defaultValue = 1f)
    val (hideThumbnail, onHideThumbnailChange) = rememberPreference(HidePlayerThumbnailKey, defaultValue = false)
    val (cropAlbumArt, onCropAlbumArtChange) = rememberPreference(CropAlbumArtKey, defaultValue = false)
    val (swipeThumbnail, onSwipeThumbnailChange) = rememberPreference(SwipeThumbnailKey, defaultValue = true)
    val (swipeSensitivity, onSwipeSensitivityChange) = rememberPreference(SwipeSensitivityKey, defaultValue = 0.73f)

    val support = playerStyle.support()
    val styleName = stringResource(playerStyle.labelRes())

    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf<ConfigTab?>(null) }
    // 0 is the bar of buttons alone, 1 is the container fully open on a settings page.
    var openAmount by remember { mutableFloatStateOf(0f) }
    val animation = remember { arrayOfNulls<Job>(1) }
    // 0 is the container in place, 1 is slid off the bottom of the screen.
    var hidden by remember { mutableFloatStateOf(0f) }
    val hideAnimation = remember { arrayOfNulls<Job>(1) }

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        val density = LocalDensity.current
        val panelHeight = (maxHeight * 0.44f).coerceIn(320.dp, 460.dp)
        val rangePx = with(density) { (panelHeight - BarHeight).toPx() }

        fun animateTo(target: Float, velocity: Float = 0f) {
            animation[0]?.cancel()
            animation[0] =
                scope.launch {
                    animate(openAmount, target, velocity, if (target > 0f) OpenSpring else CloseSpring) { value, _ ->
                        openAmount = value
                    }
                    // Once the bar is all that's left the settings page can go.
                    if (target == 0f) tab = null
                }
        }

        // velocityY is in px/s, positive while the finger moves down.
        fun settle(velocityY: Float) {
            val closing = velocityY > 900f || (velocityY > -900f && openAmount < 0.6f)
            animateTo(if (closing) 0f else 1f, -velocityY / rangePx)
        }

        BackHandler(enabled = tab != null) { animateTo(0f) }

        val navBottomPx = WindowInsets.navigationBars.getBottom(density)
        // Far enough to clear the bar, its margin and the navigation bar.
        val hideDistancePx = with(density) { (BarHeight + 12.dp).toPx() } + navBottomPx

        fun animateHidden(target: Float, velocity: Float = 0f) {
            hideAnimation[0]?.cancel()
            hideAnimation[0] =
                scope.launch {
                    animate(hidden, target, velocity, CloseSpring) { value, _ -> hidden = value }
                }
        }
        val hideDragState =
            rememberDraggableState { delta ->
                hideAnimation[0]?.cancel()
                hidden = (hidden + delta / hideDistancePx).coerceIn(0f, 1f)
            }
        val settleHidden: (Float) -> Unit = { velocityY ->
            val hide = velocityY > 800f || (velocityY > -800f && hidden > 0.4f)
            animateHidden(if (hide) 1f else 0f, velocityY / hideDistancePx)
        }
        val zoneActive by remember { derivedStateOf { hidden > 0.05f } }

        val dragState =
            rememberDraggableState { delta ->
                animation[0]?.cancel()
                openAmount = (openAmount - delta / rangePx).coerceIn(0f, 1f)
            }

        val nestedScroll =
            remember(rangePx) {
                object : NestedScrollConnection {
                    // Scrolling up while the container is part way down lifts it back before the list moves.
                    override fun onPreScroll(
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (available.y < 0f && openAmount > 0f && openAmount < 1f) {
                            animation[0]?.cancel()
                            val next = (openAmount - available.y / rangePx).coerceAtMost(1f)
                            val used = (openAmount - next) * rangePx
                            openAmount = next
                            return Offset(0f, used)
                        }
                        return Offset.Zero
                    }

                    // The list is at its top and the finger keeps moving down, so the container follows it.
                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (available.y > 0f && source == NestedScrollSource.UserInput) {
                            animation[0]?.cancel()
                            val next = (openAmount - available.y / rangePx).coerceAtLeast(0f)
                            val used = (openAmount - next) * rangePx
                            openAmount = next
                            return Offset(0f, used)
                        }
                        return Offset.Zero
                    }

                    override suspend fun onPreFling(available: Velocity): Velocity {
                        if (openAmount > 0f && openAmount < 1f) {
                            settle(available.y)
                            return available
                        }
                        return Velocity.Zero
                    }
                }
            }

        // The frame is recorded into this layer, and the panel draws a blurred copy of it behind itself.
        // No Haze nodes are involved, so the player's own blur effects can't clash with it.
        val backdrop = rememberGraphicsLayer()
        var frameOrigin by remember { mutableStateOf(Offset.Zero) }

        PlayerFrame(
            navController = navController,
            backdrop = backdrop,
            modifier =
                Modifier
                    .fillMaxSize()
                    // Plain padding, so the insets are not consumed: the player inside needs them as usual.
                    .padding(WindowInsets.statusBars.asPaddingValues())
                    .padding(WindowInsets.navigationBars.asPaddingValues())
                    // Floats clear of the top and bottom edges, a little smaller than full width.
                    .padding(top = 24.dp, start = 34.dp, end = 34.dp, bottom = 18.dp),
            onFramePositioned = { frameOrigin = it },
        )

        ConfigPanel(
            backdrop = backdrop,
            frameOrigin = { frameOrigin },
            tab = tab,
            openAmount = { openAmount },
            panelHeight = panelHeight,
            support = support,
            onTabClick = {
                tab = it
                animateTo(1f)
            },
            dragState = dragState,
            onDragStopped = { settle(it) },
            nestedScroll = nestedScroll,
            hideDragState = hideDragState,
            onHideDragStopped = settleHidden,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { translationY = hidden * hideDistancePx }
                    .navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        ) { shown ->
            when (shown) {
                ConfigTab.PLAYER ->
                    PlayerStyleTab(
                        current = playerStyle,
                        onSelect = onPlayerStyleChange,
                    )

                ConfigTab.BUTTONS ->
                    ButtonsTab(
                        enabled = support.buttons,
                        styleName = styleName,
                        colors = buttonsStyle,
                        onColorsChange = onButtonsStyleChange,
                        shape = buttonShape,
                        onShapeChange = onButtonShapeChange,
                    )

                ConfigTab.SLIDER ->
                    SliderTab(
                        enabled = support.slider,
                        styleName = styleName,
                        selected =
                            when (sliderStyle) {
                                SliderStyle.DEFAULT -> SliderChoice.DEFAULT
                                SliderStyle.WAVY -> if (squigglySlider) SliderChoice.SQUIGGLY else SliderChoice.WAVY
                                SliderStyle.SLIM -> SliderChoice.SLIM
                            },
                        onSelect = { choice ->
                            onSliderStyleChange(
                                when (choice) {
                                    SliderChoice.DEFAULT -> SliderStyle.DEFAULT
                                    SliderChoice.WAVY, SliderChoice.SQUIGGLY -> SliderStyle.WAVY
                                    SliderChoice.SLIM -> SliderStyle.SLIM
                                },
                            )
                            onSquigglySliderChange(choice == SliderChoice.SQUIGGLY)
                        },
                    )

                ConfigTab.BACKGROUND ->
                    BackgroundTab(
                        enabled = support.background,
                        styleName = styleName,
                        background = background,
                        onBackgroundChange = onBackgroundChange,
                        blurLevel = blurLevel,
                        onBlurLevelChange = onBlurLevelChange,
                        blurOpacity = blurOpacity,
                        onBlurOpacityChange = onBlurOpacityChange,
                    )

                ConfigTab.OTHER ->
                    OtherTab(
                        cropEnabled = support.cropArt,
                        styleName = styleName,
                        hideThumbnail = hideThumbnail,
                        onHideThumbnailChange = onHideThumbnailChange,
                        cropAlbumArt = cropAlbumArt,
                        onCropAlbumArtChange = onCropAlbumArtChange,
                        swipeThumbnail = swipeThumbnail,
                        onSwipeThumbnailChange = onSwipeThumbnailChange,
                        swipeSensitivity = swipeSensitivity,
                        onSwipeSensitivityChange = onSwipeSensitivityChange,
                    )
            }
        }

        // With the container slid away, a swipe up from the bottom edge (or a tap on the handle) brings it back.
        if (zoneActive) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(with(density) { navBottomPx.toDp() } + 56.dp)
                        .draggable(
                            state = hideDragState,
                            orientation = Orientation.Vertical,
                            onDragStopped = { velocity -> settleHidden(velocity) },
                        ).clickable(
                            interactionSource = null,
                            indication = null,
                        ) { animateHidden(0f) },
            ) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = with(density) { navBottomPx.toDp() } + 8.dp)
                        .width(44.dp)
                        .height(4.dp)
                        .graphicsLayer { alpha = hidden }
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)),
                )
            }
        }
    }
}

/**
 * The live preview: the real player, expanded, in a rounded frame shaped like the screen. The player is
 * laid out at full screen size and then scaled down, so it looks exactly like the real one, only smaller.
 * It follows every player setting, and a shield on top swallows touches so it only ever shows.
 */
@Composable
private fun PlayerFrame(
    navController: NavController,
    backdrop: GraphicsLayer,
    onFramePositioned: (Offset) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current
    val readyState = playerConnection?.service?.isPlayerReady?.collectAsStateWithLifecycle()
    val metadataState = playerConnection?.mediaMetadata?.collectAsStateWithLifecycle()
    val hasSong = readyState?.value == true && metadataState?.value != null

    val darkMode by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.ON)
    val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = true)
    val useDarkTheme = if (darkMode == DarkMode.AUTO) isSystemInDarkTheme() else darkMode == DarkMode.ON

    val screen = LocalWindowInfo.current.containerSize
    val screenHeight = with(LocalDensity.current) { screen.height.toDp() }
    val shape = RoundedCornerShape(FrameCorner)
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .aspectRatio(screen.width.toFloat() / screen.height.coerceAtLeast(1))
                .onGloballyPositioned { onFramePositioned(it.positionInRoot()) }
                .clip(shape)
                .background(Color.Black)
                .drawWithContent {
                    backdrop.record { this@drawWithContent.drawContent() }
                    drawLayer(backdrop)
                }.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), shape),
        ) {
            if (hasSong) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(Constraints.fixed(screen.width, screen.height))
                            val scale = constraints.maxWidth / screen.width.coerceAtLeast(1).toFloat()
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.placeWithLayer(0, 0) {
                                    scaleX = scale
                                    scaleY = scale
                                    transformOrigin = TransformOrigin(0f, 0f)
                                }
                            }
                        },
                ) {
                    BottomSheetPlayer(
                        state = rememberExpandedSheetState(screenHeight),
                        navController = navController,
                        pureBlack = pureBlackEnabled && useDarkTheme,
                        isPreview = true,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.music_note),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.player_config_preview_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    },
            )
        }
    }
}

/** A player sheet that starts fully expanded, so the preview needs no slide in and cannot be dragged. */
@Composable
private fun rememberExpandedSheetState(expandedBound: Dp): BottomSheetState {
    val scope = rememberCoroutineScope()
    return remember(expandedBound) {
        val animatable = Animatable(expandedBound, Dp.VectorConverter)
        animatable.updateBounds(0.dp, expandedBound)
        BottomSheetState(
            draggableState = DraggableState { },
            coroutineScope = scope,
            animatable = animatable,
            onAnchorChanged = { },
            collapsedBound = 0.dp,
        )
    }
}

@Composable
private fun ConfigPanel(
    backdrop: GraphicsLayer,
    frameOrigin: () -> Offset,
    tab: ConfigTab?,
    openAmount: () -> Float,
    panelHeight: Dp,
    support: PlayerSupport,
    onTabClick: (ConfigTab) -> Unit,
    dragState: DraggableState,
    onDragStopped: (Float) -> Unit,
    nestedScroll: NestedScrollConnection,
    hideDragState: DraggableState,
    onHideDragStopped: (Float) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(ConfigTab) -> Unit,
) {
    val glassTint = MaterialTheme.colorScheme.surfaceContainerHigh
    val density = LocalDensity.current
    val barHeightPx = with(density) { BarHeight.roundToPx() }
    val panelHeightPx = with(density) { panelHeight.roundToPx() }
    val shape = RoundedCornerShape(PanelCorner)
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val blurPx = with(density) { 22.dp.toPx() }
    val blurLayer = rememberGraphicsLayer()
    var panelOrigin by remember { mutableStateOf(Offset.Zero) }

    // The buttons are only composed (and tappable) while they are still mostly visible.
    val barVisible by remember { derivedStateOf { openAmount() < 0.5f } }
    val contentVisible by remember(tab) { derivedStateOf { tab != null && openAmount() > 0.02f } }

    Box(
        modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                // Read here, so the slide only re-runs layout and never recomposes.
                val amount = openAmount().coerceIn(0f, 1.05f)
                val height = (barHeightPx + (panelHeightPx - barHeightPx) * amount).roundToInt()
                val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }.onGloballyPositioned { panelOrigin = it.positionInRoot() }
            .clip(shape)
            // Frosted glass: a blurred copy of the preview behind a translucent tint. Below Android 12
            // there is no render-effect blur, so it falls back to a denser tint.
            .drawBehind {
                if (canBlur && size.width > 0f && size.height > 0f) {
                    val offset = frameOrigin() - panelOrigin
                    blurLayer.renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
                    blurLayer.record(size = IntSize(size.width.toInt(), size.height.toInt())) {
                        translate(offset.x, offset.y) { drawLayer(backdrop) }
                    }
                    drawLayer(blurLayer)
                }
            }.background(glassTint.copy(alpha = if (canBlur) 0.6f else 0.85f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), shape),
    ) {
        if (barVisible) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(BarHeight)
                        // Swiping down on the closed bar slides the whole container away.
                        .draggable(
                            state = hideDragState,
                            orientation = Orientation.Vertical,
                            enabled = tab == null,
                            onDragStopped = { velocity -> onHideDragStopped(velocity) },
                        ).padding(horizontal = 8.dp)
                        .graphicsLayer {
                            val amount = openAmount().coerceIn(0f, 1f)
                            alpha = 1f - (amount / 0.45f).coerceAtMost(1f)
                            translationY = -amount * 36.dp.toPx()
                        },
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConfigTab.entries.forEach { item ->
                    TabButton(
                        tab = item,
                        dimmed = !item.isAvailable(support),
                        onClick = { onTabClick(item) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        val shown = tab
        if (contentVisible && shown != null) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        // Laid out at full size from the first frame so the settings never reflow while sliding.
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, panelHeightPx))
                            layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
                        }.graphicsLayer {
                            val visible = ((openAmount() - 0.35f) / 0.65f).coerceIn(0f, 1f)
                            alpha = visible
                            translationY = (1f - visible) * 28.dp.toPx()
                        },
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .draggable(
                            state = dragState,
                            orientation = Orientation.Vertical,
                            onDragStopped = { velocity -> onDragStopped(velocity) },
                        ),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .width(36.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
                        )
                    }
                    Text(
                        text = stringResource(shown.title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                    )
                }
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .nestedScroll(nestedScroll)
                            .verticalScroll(rememberScrollState())
                            .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    content(shown)
                }
            }
        }
    }
}

@Composable
private fun TabButton(
    tab: ConfigTab,
    dimmed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .alpha(if (dimmed) 0.38f else 1f)
                .clip(RoundedCornerShape(20.dp))
                .clickable(role = Role.Tab, onClick = onClick)
                .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(width = 56.dp, height = 32.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(tab.icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = stringResource(tab.label),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// region Tabs

@Composable
private fun PlayerStyleTab(
    current: PlayerStyle,
    onSelect: (PlayerStyle) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PlayerStyle.entries.forEach { style ->
            val selected = style == current
            val borderColor by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                label = "styleBorder",
            )
            val shape = RoundedCornerShape(18.dp)
            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(shape)
                        .border(if (selected) 2.dp else 1.dp, borderColor, shape)
                        .clickable(role = Role.RadioButton) { onSelect(style) }
                        .padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StyleSketch(style, Modifier.fillMaxWidth().aspectRatio(0.58f))
                Text(
                    text = stringResource(style.labelRes()),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A tiny wireframe of each player layout, drawn in theme colours. */
@Composable
private fun StyleSketch(
    style: PlayerStyle,
    modifier: Modifier = Modifier,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val art = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
    val base = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier.clip(RoundedCornerShape(12.dp)).background(base)) {
        val w = size.width
        val h = size.height
        val strong = ink.copy(alpha = 0.6f)
        val faint = ink.copy(alpha = 0.22f)

        fun pill(x: Float, y: Float, width: Float, height: Float, color: Color) =
            drawRoundRect(color, Offset(x, y), Size(width, height), CornerRadius(height / 2f, height / 2f))

        fun controls(y: Float) {
            drawCircle(faint, w * 0.07f, Offset(w * 0.2f, y))
            drawCircle(faint, w * 0.07f, Offset(w * 0.36f, y))
            drawCircle(strong, w * 0.1f, Offset(w * 0.54f, y))
            drawCircle(faint, w * 0.07f, Offset(w * 0.72f, y))
            drawCircle(faint, w * 0.07f, Offset(w * 0.88f, y))
        }

        fun seek(y: Float, progress: Float) {
            pill(w * 0.1f, y, w * 0.8f, h * 0.014f, faint)
            pill(w * 0.1f, y, w * 0.8f * progress, h * 0.014f, strong)
        }
        when (style) {
            PlayerStyle.DEFAULT -> {
                drawRoundRect(art, Offset(w * 0.1f, h * 0.1f), Size(w * 0.8f, w * 0.8f), CornerRadius(w * 0.08f))
                pill(w * 0.1f, h * 0.6f, w * 0.5f, h * 0.03f, strong)
                pill(w * 0.1f, h * 0.65f, w * 0.3f, h * 0.02f, faint)
                seek(h * 0.75f, 0.35f)
                controls(h * 0.87f)
            }

            PlayerStyle.FULLART -> {
                drawRect(art)
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, base), startY = h * 0.35f, endY = h * 0.8f))
                pill(w * 0.1f, h * 0.6f, w * 0.5f, h * 0.03f, strong)
                pill(w * 0.1f, h * 0.65f, w * 0.3f, h * 0.02f, faint)
                seek(h * 0.75f, 0.35f)
                controls(h * 0.87f)
            }

            PlayerStyle.SPOTIFY -> {
                drawRect(art)
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, base), startY = h * 0.3f, endY = h * 0.75f))
                pill(w * 0.1f, h * 0.5f, w * 0.7f, h * 0.035f, strong)
                pill(w * 0.1f, h * 0.575f, w * 0.45f, h * 0.035f, faint)
                pill(w * 0.1f, h * 0.67f, w * 0.4f, h * 0.025f, strong)
                seek(h * 0.77f, 0.5f)
                controls(h * 0.88f)
            }

            PlayerStyle.MINIMAL -> {
                drawRoundRect(art, Offset(w * 0.14f, h * 0.12f), Size(w * 0.72f, w * 0.72f), CornerRadius(w * 0.05f))
                pill(w * 0.14f, h * 0.58f, w * 0.45f, h * 0.03f, strong)
                pill(w * 0.14f, h * 0.63f, w * 0.28f, h * 0.02f, faint)
                seek(h * 0.74f, 0.4f)
                drawRoundRect(faint, Offset(w * 0.12f, h * 0.83f), Size(w * 0.22f, h * 0.07f), CornerRadius(w * 0.04f))
                drawRoundRect(strong, Offset(w * 0.39f, h * 0.83f), Size(w * 0.22f, h * 0.07f), CornerRadius(w * 0.04f))
                drawRoundRect(faint, Offset(w * 0.66f, h * 0.83f), Size(w * 0.22f, h * 0.07f), CornerRadius(w * 0.04f))
            }
        }
    }
}

@Composable
private fun ButtonsTab(
    enabled: Boolean,
    styleName: String,
    colors: PlayerButtonsStyle,
    onColorsChange: (PlayerButtonsStyle) -> Unit,
    shape: PlayerButtonShape,
    onShapeChange: (PlayerButtonShape) -> Unit,
) {
    UnavailableNote(available = enabled, styleName = styleName)
    SectionLabel(stringResource(R.string.player_buttons_style))
    ChoiceRow(
        items =
            listOf(
                PlayerButtonsStyle.DEFAULT to stringResource(R.string.default_style),
                PlayerButtonsStyle.PRIMARY to stringResource(R.string.primary_color_style),
                PlayerButtonsStyle.TERTIARY to stringResource(R.string.tertiary_color_style),
            ),
        selected = colors,
        enabled = enabled,
        onSelect = onColorsChange,
    )
    SectionLabel(stringResource(R.string.player_config_button_shape))
    ChoiceRow(
        items =
            listOf(
                PlayerButtonShape.ROUND to stringResource(R.string.onboarding_shape_round),
                PlayerButtonShape.PILL to stringResource(R.string.onboarding_shape_pill),
                PlayerButtonShape.APPLE to stringResource(R.string.onboarding_shape_soft),
                PlayerButtonShape.MODERN to stringResource(R.string.onboarding_shape_modern),
            ),
        selected = shape,
        enabled = enabled,
        onSelect = onShapeChange,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SliderTab(
    enabled: Boolean,
    styleName: String,
    selected: SliderChoice,
    onSelect: (SliderChoice) -> Unit,
) {
    val sliderColors =
        PlayerSliderColors.getSliderColors(
            MaterialTheme.colorScheme.primary,
            PlayerBackgroundStyle.DEFAULT,
            isSystemInDarkTheme(),
        )
    UnavailableNote(available = enabled, styleName = styleName)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SliderOptionCard(
            label = stringResource(R.string.default_),
            selected = selected == SliderChoice.DEFAULT,
            enabled = enabled,
            onClick = { onSelect(SliderChoice.DEFAULT) },
            modifier = Modifier.weight(1f),
        ) {
            Slider(
                value = 0.35f,
                valueRange = 0f..1f,
                onValueChange = { /* preview only */ },
                colors = sliderColors,
                enabled = false,
                modifier = Modifier.weight(1f),
            )
        }
        SliderOptionCard(
            label = stringResource(R.string.wavy),
            selected = selected == SliderChoice.WAVY,
            enabled = enabled,
            onClick = { onSelect(SliderChoice.WAVY) },
            modifier = Modifier.weight(1f),
        ) {
            WavySlider(
                value = 0.5f,
                valueRange = 0f..1f,
                onValueChange = { /* preview only */ },
                colors = sliderColors,
                modifier = Modifier.weight(1f),
                isPlaying = true,
                enabled = false,
            )
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SliderOptionCard(
            label = stringResource(R.string.slim),
            selected = selected == SliderChoice.SLIM,
            enabled = enabled,
            onClick = { onSelect(SliderChoice.SLIM) },
            modifier = Modifier.weight(1f),
        ) {
            val sliderState = remember { SliderState(value = 0.65f) }
            Slider(
                state = sliderState,
                thumb = { Spacer(modifier = Modifier.size(0.dp)) },
                track = { state -> PlayerSliderTrack(sliderState = state, colors = sliderColors) },
                colors = sliderColors,
                enabled = false,
                modifier = Modifier.weight(1f),
            )
        }
        SliderOptionCard(
            label = stringResource(R.string.squiggly),
            selected = selected == SliderChoice.SQUIGGLY,
            enabled = enabled,
            onClick = { onSelect(SliderChoice.SQUIGGLY) },
            modifier = Modifier.weight(1f),
        ) {
            SquigglySlider(
                value = 0.5f,
                valueRange = 0f..1f,
                onValueChange = { /* preview only */ },
                modifier = Modifier.weight(1f),
                enabled = false,
                colors = sliderColors,
                isPlaying = true,
            )
        }
    }
}

@Composable
private fun SliderOptionCard(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable ColumnScope.() -> Unit,
) {
    val borderColor by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        label = "sliderBorder",
    )
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier =
            modifier
                .alpha(if (enabled) 1f else 0.38f)
                .aspectRatio(1.7f)
                .clip(shape)
                .border(if (selected) 2.dp else 1.dp, borderColor, shape)
                .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
                .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        preview()
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BackgroundTab(
    enabled: Boolean,
    styleName: String,
    background: PlayerBackgroundStyle,
    onBackgroundChange: (PlayerBackgroundStyle) -> Unit,
    blurLevel: Float,
    onBlurLevelChange: (Float) -> Unit,
    blurOpacity: Float,
    onBlurOpacityChange: (Float) -> Unit,
) {
    UnavailableNote(available = enabled, styleName = styleName)
    ChoiceRow(
        items =
            PlayerBackgroundStyle.entries
                .filter { it != PlayerBackgroundStyle.BLUR || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S }
                .map {
                    it to
                        when (it) {
                            PlayerBackgroundStyle.DEFAULT -> stringResource(R.string.player_background_blurred)
                            PlayerBackgroundStyle.GRADIENT -> stringResource(R.string.gradient)
                            PlayerBackgroundStyle.BLUR -> stringResource(R.string.player_background_blur)
                            PlayerBackgroundStyle.NONE -> stringResource(R.string.player_background_none)
                            PlayerBackgroundStyle.AMBIENT -> stringResource(R.string.player_background_ambient)
                        }
                },
        selected = background,
        enabled = enabled,
        onSelect = onBackgroundChange,
    )
    AnimatedVisibility(visible = background == PlayerBackgroundStyle.BLUR) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LivePrefSlider(
                label = stringResource(R.string.player_config_blur_level),
                valueText = { "${it.roundToInt()} dp" },
                value = blurLevel,
                valueRange = 0f..150f,
                enabled = enabled,
                onValueChange = onBlurLevelChange,
            )
            LivePrefSlider(
                label = stringResource(R.string.player_config_blur_opacity),
                valueText = { "${(it * 100).roundToInt()}%" },
                value = blurOpacity,
                valueRange = 0.1f..1f,
                enabled = enabled,
                onValueChange = onBlurOpacityChange,
            )
        }
    }
    AnimatedVisibility(visible = background == PlayerBackgroundStyle.AMBIENT) {
        AmbientLightOptions(enabled)
    }
}

@Composable
private fun AmbientLightOptions(enabled: Boolean) {
    val (size, onSizeChange) = rememberPreference(AmbientLightSizeKey, defaultValue = AMBIENT_SIZE_DEFAULT)
    val (brightness, onBrightnessChange) =
        rememberPreference(AmbientLightBrightnessKey, defaultValue = AMBIENT_BRIGHTNESS_DEFAULT)
    val (saturation, onSaturationChange) =
        rememberPreference(AmbientLightSaturationKey, defaultValue = AMBIENT_SATURATION_DEFAULT)
    val (breathing, onBreathingChange) = rememberPreference(AmbientLightBreathingKey, defaultValue = false)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        LivePrefSlider(
            label = stringResource(R.string.ambient_light_size),
            valueText = { "${(it * 100).roundToInt()}%" },
            value = size,
            valueRange = 0.2f..1.5f,
            enabled = enabled,
            onValueChange = onSizeChange,
        )
        LivePrefSlider(
            label = stringResource(R.string.ambient_light_brightness),
            valueText = { "${(it * 100).roundToInt()}%" },
            value = brightness,
            valueRange = 0.1f..1f,
            enabled = enabled,
            onValueChange = onBrightnessChange,
        )
        LivePrefSlider(
            label = stringResource(R.string.ambient_light_saturation),
            valueText = { "${(it * 100).roundToInt()}%" },
            value = saturation,
            valueRange = 0f..2f,
            enabled = enabled,
            onValueChange = onSaturationChange,
        )
        SwitchRow(
            title = stringResource(R.string.ambient_light_breathing),
            description = null,
            checked = breathing,
            enabled = enabled,
            onCheckedChange = onBreathingChange,
        )
    }
}

@Composable
private fun OtherTab(
    cropEnabled: Boolean,
    styleName: String,
    hideThumbnail: Boolean,
    onHideThumbnailChange: (Boolean) -> Unit,
    cropAlbumArt: Boolean,
    onCropAlbumArtChange: (Boolean) -> Unit,
    swipeThumbnail: Boolean,
    onSwipeThumbnailChange: (Boolean) -> Unit,
    swipeSensitivity: Float,
    onSwipeSensitivityChange: (Float) -> Unit,
) {
    UnavailableNote(available = cropEnabled, styleName = styleName)
    SwitchRow(
        title = stringResource(R.string.hide_player_thumbnail),
        description = stringResource(R.string.hide_player_thumbnail_desc),
        checked = hideThumbnail,
        onCheckedChange = onHideThumbnailChange,
    )
    SwitchRow(
        title = stringResource(R.string.crop_album_art),
        description = stringResource(R.string.crop_album_art_desc),
        checked = cropAlbumArt,
        enabled = cropEnabled,
        onCheckedChange = onCropAlbumArtChange,
    )
    SwitchRow(
        title = stringResource(R.string.enable_swipe_thumbnail),
        description = null,
        checked = swipeThumbnail,
        onCheckedChange = onSwipeThumbnailChange,
    )
    AnimatedVisibility(visible = swipeThumbnail) {
        LivePrefSlider(
            label = stringResource(R.string.swipe_sensitivity),
            valueText = { stringResource(R.string.sensitivity_percentage, (it * 100).roundToInt()) },
            value = swipeSensitivity,
            valueRange = 0f..1f,
            enabled = true,
            onValueChange = onSwipeSensitivityChange,
        )
    }
}

// endregion

// region Pieces

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Explains why the controls below are greyed out. */
@Composable
private fun UnavailableNote(
    available: Boolean,
    styleName: String,
) {
    AnimatedVisibility(visible = !available) {
        Text(
            text = stringResource(R.string.player_config_unavailable, styleName),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun <T> ChoiceRow(
    items: List<Pair<T, String>>,
    selected: T,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (value, label) ->
            val isSelected = value == selected
            val container by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                label = "choiceContainer",
            )
            val content by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                label = "choiceContent",
            )
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .alpha(if (enabled) 1f else 0.38f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(container)
                        .clickable(enabled = enabled, role = Role.RadioButton) { onSelect(value) }
                        .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = content,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    description: String?,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.38f)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/**
 * A slider that writes its setting while it is dragged (a few times a second at most),
 * so the preview above follows the thumb.
 */
@OptIn(FlowPreview::class)
@Composable
private fun LivePrefSlider(
    label: String,
    valueText: @Composable (Float) -> String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
) {
    var local by remember { mutableFloatStateOf(value) }
    var dragging by remember { mutableStateOf(false) }
    val storedValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)

    LaunchedEffect(value) { if (!dragging) local = value }
    LaunchedEffect(Unit) {
        snapshotFlow { local }
            .drop(1)
            .debounce(60)
            .collect { if (it != storedValue) latestOnValueChange(it) }
    }

    Column(Modifier.alpha(if (enabled) 1f else 0.38f)) {
        Row(Modifier.fillMaxWidth()) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                text = valueText(local),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = local,
            onValueChange = {
                dragging = true
                local = it
            },
            onValueChangeFinished = {
                dragging = false
                latestOnValueChange(local)
            },
            valueRange = valueRange,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// endregion

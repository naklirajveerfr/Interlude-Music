@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.metrolist.music.ui.player

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.TextureView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.metrolist.music.LocalListenTogetherManager
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.constants.MusicVideoModeKey
import com.metrolist.music.listentogether.RoomRole
import com.metrolist.music.utils.rememberPreference
import com.metrolist.music.video.MusicVideoRepository
import com.metrolist.music.video.MusicVideoState
import com.metrolist.music.video.VideoAudio
import com.metrolist.music.video.VideoStream
import com.metrolist.music.video.ambientColors
import com.metrolist.music.video.videoAudioId
import com.metrolist.music.video.videoPositionMs
import com.metrolist.music.video.videoStreamDataSourceFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import timber.log.Timber
import kotlin.math.abs

private const val SYNC_INTERVAL_MS = 250L
private const val SEEK_COOLDOWN_MS = 1_500L
private const val SEEK_LEAD_MS = 500L
private const val MAX_SEEK_LEAD_MS = 8_000L
private const val AUDIO_SWITCH_ATTEMPTS = 10
private const val AUDIO_SWITCH_RETRY_MS = 2_000L
private const val MAX_TOP_VIDEO_HEIGHT = 0.45f
private const val AMBIENT_STRENGTH = 0.3f
private const val AMBIENT_COLUMNS = 3
private const val AMBIENT_SAMPLE_WIDTH = 12
private const val AMBIENT_SAMPLE_HEIGHT = 8
private const val AMBIENT_INTERVAL_MS = 400L
private const val AMBIENT_FADE_MS = 800

/**
 * What moves on top of the artwork: the music video when "Video" is selected and one was found,
 * otherwise the animated canvas. A loading indicator covers the wait for the video.
 *
 * With [videoTop] set, the video is raised to halfway between the middle and that far below the status bar,
 * and lit around its edges by its own colours. [onVideoShowing] says whether the video is the thing on screen.
 */
@Composable
fun PlayerMotionOverlay(
    title: String,
    artist: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    crop: Boolean = false,
    allowSpotify: Boolean = false,
    videoBackdrop: Color = Color.Black,
    videoTop: Dp? = null,
    onVideoShowing: (Boolean) -> Unit = {},
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    val videoMode by rememberPreference(MusicVideoModeKey, false)
    val song by playerConnection.mediaMetadata.collectAsState()
    val states by MusicVideoRepository.states.collectAsState()

    LaunchedEffect(videoMode, song?.id) {
        val current = song
        if (videoMode && current != null) MusicVideoRepository.request(context, current)
    }

    val songId = song?.id
    val state = if (videoMode) states[songId] else null
    val match = state as? MusicVideoState.Ready
    // The video that has got as far as drawing a picture.
    var loadedVideo by remember { mutableStateOf<String?>(null) }
    if (songId != null && match != null) {
        key(songId, match.videoId) {
            MusicVideo(songId, match, videoBackdrop, modifier, videoTop, onVideoShowing) { loaded ->
                if (loaded) {
                    loadedVideo = match.videoId
                } else if (loadedVideo == match.videoId) {
                    loadedVideo = null
                }
            }
        }
    } else {
        CanvasArtworkOverlay(title, artist, isPlaying, modifier, crop, allowSpotify)
    }
    VideoLoading(
        visible = state == MusicVideoState.Searching || (match != null && loadedVideo != match.videoId),
        top = videoTop,
        modifier = modifier,
    )
}

/** The loading indicator the lyrics use, centred on the place the video will appear. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun VideoLoading(visible: Boolean, top: Dp?, modifier: Modifier = Modifier) {
    // Starting hidden makes it fade in even when it is already due on the first frame.
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = visible
    Box(modifier, contentAlignment = videoAlignment(top)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f), contentAlignment = Alignment.Center) {
            AnimatedVisibility(visibleState = visibility, enter = fadeIn(), exit = fadeOut()) {
                ContainedLoadingIndicator()
            }
        }
    }
}

/** Where the video goes: the middle, or with [top] set, halfway from the middle up to [top] below the status bar. */
@Composable
private fun videoAlignment(top: Dp?): Alignment {
    if (top == null) return Alignment.Center
    val density = LocalDensity.current
    val highest = WindowInsets.statusBars.getTop(density) + with(density) { top.roundToPx() }
    return Alignment { size, space, _ ->
        val middle = (space.height - size.height) / 2
        IntOffset((space.width - size.width) / 2, ((middle + highest) / 2).coerceAtLeast(highest))
    }
}

/**
 * While "Video" is selected, finds the video of each song as it comes up and plays that video's audio;
 * puts the song's own audio back when "Song" is selected. Belongs where it stays composed with the player.
 */
@Composable
fun MusicVideoAudioEffect() {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    val videoMode by rememberPreference(MusicVideoModeKey, false)
    val song by playerConnection.mediaMetadata.collectAsState()
    val states by MusicVideoRepository.states.collectAsState()
    // In a Listen Together room everyone has to share one timeline.
    val roomFlow = LocalListenTogetherManager.current?.role
    val room = roomFlow?.collectAsState(initial = RoomRole.NONE)?.value ?: RoomRole.NONE

    LaunchedEffect(videoMode, song?.id) {
        val current = song
        if (videoMode && current != null) MusicVideoRepository.request(context, current)
    }

    val songId = song?.id
    val match = states[songId] as? MusicVideoState.Ready
    LaunchedEffect(videoMode, songId, match, room) {
        if (songId == null) return@LaunchedEffect
        val wanted =
            if (videoMode && room == RoomRole.NONE) {
                // Nothing to change until a video is known; a song that is a video already has its audio.
                val found = match ?: return@LaunchedEffect
                if (found.videoId == songId || VideoAudio.hasFailed(songId)) return@LaunchedEffect
                found.videoId
            } else {
                null
            }
        repeat(AUDIO_SWITCH_ATTEMPTS) {
            if (playerConnection.service.setMusicVideoAudio(songId, wanted, match?.segments.orEmpty())) {
                return@LaunchedEffect
            }
            delay(AUDIO_SWITCH_RETRY_MS)
        }
    }
}

/**
 * The muted video, kept in step with the audio that is playing. Invisible (so the artwork shows)
 * until the first frame is ready and wherever the video has no picture for the current moment.
 */
@Composable
private fun MusicVideo(
    songId: String,
    match: MusicVideoState.Ready,
    backdrop: Color,
    modifier: Modifier,
    top: Dp?,
    onShowing: (Boolean) -> Unit,
    onLoaded: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val lifecycleOwner = LocalLifecycleOwner.current
    val castingFlow = remember { playerConnection.service.castConnectionHandler?.isCasting ?: MutableStateFlow(false) }
    val casting by castingFlow.collectAsState()

    val stream by produceState<VideoStream?>(initialValue = null, match.videoId) {
        value = MusicVideoRepository.videoStream(context, match.videoId)
        if (value == null) MusicVideoRepository.reportBroken(context, songId, match.videoId)
    }
    val resolved = stream ?: return

    var firstFrameRendered by remember(resolved.url) { mutableStateOf(false) }
    var inRange by remember(resolved.url) { mutableStateOf(false) }
    var aspect by remember(resolved.url) { mutableFloatStateOf(16f / 9f) }
    val textureView = remember(resolved.url) { TextureView(context) }
    val videoPlayer = remember(resolved.url) {
        ExoPlayer
            .Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(videoStreamDataSourceFactory(resolved)))
            .build()
            .apply {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                volume = 0f
                setMediaItem(MediaItem.fromUri(resolved.url))
                prepare()
            }
    }

    DisposableEffect(videoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                Timber.tag("MusicVideo").d("${match.videoId}: first frame shown")
                firstFrameRendered = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Timber.tag("MusicVideo").w(error, "Video playback failed")
                MusicVideoRepository.reportBroken(context, songId, match.videoId)
            }
        }
        videoPlayer.addListener(listener)
        onDispose {
            videoPlayer.removeListener(listener)
            videoPlayer.release()
        }
    }

    LaunchedEffect(videoPlayer, match, lifecycleOwner) {
        var lastSeek = 0L
        var lead = SEEK_LEAD_MS
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                while (true) {
                    val audio = playerConnection.player
                    // With the video's own audio playing, the two already share a timeline.
                    val target =
                        if (audio.currentMediaItem?.videoAudioId == match.videoId) {
                            audio.currentPosition
                        } else {
                            videoPositionMs(match.segments, audio.currentPosition)
                        }
                    val length = videoPlayer.duration
                    inRange = audio.currentMediaItem?.mediaId == songId &&
                        target >= 0L && (length == C.TIME_UNSET || target < length)
                    val playing = inRange && audio.isPlaying
                    var hold = false
                    if (inRange) {
                        val drift = target - videoPlayer.currentPosition
                        val now = SystemClock.elapsedRealtime()
                        // A video that is a little ahead just waits for the song, which never stutters.
                        hold = playing && drift < -300L
                        val settled = lastSeek == 0L ||
                            (videoPlayer.playbackState != Player.STATE_BUFFERING && now - lastSeek > SEEK_COOLDOWN_MS)
                        val tooFar = if (playing) drift > 700L || drift < -MAX_SEEK_LEAD_MS - 1_000L else abs(drift) > 120L
                        if (tooFar && settled) {
                            // Still behind right after a seek means loading takes longer than the head start
                            // given, so give more next time instead of seeking again and again.
                            if (playing && drift > 0L && now - lastSeek < 15_000L) {
                                lead = (lead + drift).coerceAtMost(MAX_SEEK_LEAD_MS)
                            }
                            videoPlayer.seekTo(target + if (playing) lead else 0L)
                            lastSeek = now
                        }
                        // Small differences are closed by nudging the speed.
                        val correction = if (playing && abs(drift) in 60L..700L) (drift / 2000f).coerceIn(-0.1f, 0.1f) else 0f
                        val speed = audio.playbackParameters.speed * (1f + correction)
                        if (abs(videoPlayer.playbackParameters.speed - speed) > 0.005f) videoPlayer.setPlaybackSpeed(speed)
                    }
                    videoPlayer.playWhenReady = playing && !hold
                    delay(SYNC_INTERVAL_MS)
                }
            } finally {
                videoPlayer.playWhenReady = false
            }
        }
    }

    val showing = firstFrameRendered && inRange && !casting
    val report by rememberUpdatedState(onShowing)
    val reportLoaded by rememberUpdatedState(onLoaded)
    LaunchedEffect(showing) { report(showing) }
    LaunchedEffect(firstFrameRendered) { reportLoaded(firstFrameRendered) }
    DisposableEffect(Unit) {
        onDispose {
            report(false)
            reportLoaded(false)
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (showing) 1f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "musicVideoAlpha",
    )

    Box(modifier.alpha(alpha).background(backdrop), contentAlignment = videoAlignment(top)) {
        val placement =
            if (top == null) {
                Modifier
            } else {
                // A tall video is kept clear of the controls underneath.
                val maxHeight = (LocalConfiguration.current.screenHeightDp * MAX_TOP_VIDEO_HEIGHT).dp
                Modifier.heightIn(max = maxHeight)
            }
        Box(placement.aspectRatio(aspect)) {
            if (top != null) AmbientGlow(textureView, showing, Modifier.matchParentSize())
            key(textureView) {
                AndroidView(
                    factory = { textureView },
                    update = { videoPlayer.setVideoTextureView(it) },
                    onRelease = { videoPlayer.clearVideoTextureView(it) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** Soft light spilling above and below the video, in the colours it is showing. */
@Composable
private fun AmbientGlow(video: TextureView, active: Boolean, modifier: Modifier = Modifier) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var sampled by remember(video) { mutableStateOf(List(AMBIENT_COLUMNS * 2) { Color.Black }) }

    LaunchedEffect(video, active, lifecycleOwner) {
        if (!active) return@LaunchedEffect
        // A tiny copy of the frame is enough for colours and cheap to take.
        val frame = Bitmap.createBitmap(AMBIENT_SAMPLE_WIDTH, AMBIENT_SAMPLE_HEIGHT, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(AMBIENT_SAMPLE_WIDTH * AMBIENT_SAMPLE_HEIGHT)
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                if (video.isAvailable) {
                    video.getBitmap(frame)
                    frame.getPixels(pixels, 0, AMBIENT_SAMPLE_WIDTH, 0, 0, AMBIENT_SAMPLE_WIDTH, AMBIENT_SAMPLE_HEIGHT)
                    sampled =
                        ambientColors(pixels, AMBIENT_SAMPLE_WIDTH, AMBIENT_SAMPLE_HEIGHT, AMBIENT_COLUMNS)
                            .map { Color(it) }
                }
                delay(AMBIENT_INTERVAL_MS)
            }
        }
    }

    // Easing from one sample to the next keeps cuts in the video from flashing.
    val colors = sampled.map { animateColorAsState(it, tween(AMBIENT_FADE_MS), label = "ambient") }
    Box(
        modifier.drawBehind {
            val radius = size.width * 0.55f
            colors.forEachIndexed { index, color ->
                val center =
                    Offset(
                        x = size.width * (index % AMBIENT_COLUMNS + 0.5f) / AMBIENT_COLUMNS,
                        y = if (index < AMBIENT_COLUMNS) 0f else size.height,
                    )
                val light = color.value
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            0f to light.copy(alpha = AMBIENT_STRENGTH),
                            0.5f to light.copy(alpha = AMBIENT_STRENGTH * 0.4f),
                            1f to light.copy(alpha = 0f),
                            center = center,
                            radius = radius,
                        ),
                    radius = radius,
                    center = center,
                )
            }
        },
    )
}

/** The "Song / Video" switch shown in the player, with a short note while there is no video to show. */
@Composable
fun SongVideoToggle(modifier: Modifier = Modifier, noteAbove: Boolean = false) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    var videoMode by rememberPreference(MusicVideoModeKey, false)
    val song by playerConnection.mediaMetadata.collectAsState()
    val states by MusicVideoRepository.states.collectAsState()
    val current = song ?: return
    if (current.isEpisode) return

    val note = if (!videoMode) {
        null
    } else {
        when (states[current.id]) {
            MusicVideoState.Searching -> R.string.music_video_searching
            MusicVideoState.Unavailable -> R.string.music_video_unavailable
            MusicVideoState.NoMatch -> R.string.music_video_no_match
            MusicVideoState.Failed -> R.string.music_video_failed
            else -> null
        }
    }
    // The text is remembered so that it is still there while the note fades out.
    val shown = remember { object { var text = R.string.music_video_searching } }
    if (note != null) shown.text = note
    // Starting hidden makes the note fade in even when it is already due on the first frame.
    val noteVisibility = remember { MutableTransitionState(false) }
    noteVisibility.targetState = note != null

    val noteContent: @Composable () -> Unit = {
        AnimatedVisibility(
            visibleState = noteVisibility,
            enter = fadeIn(tween(durationMillis = 500)),
            exit = fadeOut(tween(durationMillis = 300)),
        ) {
            Text(
                stringResource(shown.text),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (noteAbove) noteContent()
        Row(
            Modifier
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(3.dp)
                .selectableGroup(),
        ) {
            ToggleOption(stringResource(R.string.music_video_song), selected = !videoMode) { videoMode = false }
            ToggleOption(stringResource(R.string.music_video_video), selected = videoMode) {
                videoMode = true
                VideoAudio.forgetFailure(current.id)
                // Tapping again retries after a failure; otherwise this does nothing new.
                MusicVideoRepository.request(context, current)
            }
        }
        if (!noteAbove) noteContent()
    }
}

@Composable
private fun ToggleOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Color.Black else Color.White,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Color.White else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

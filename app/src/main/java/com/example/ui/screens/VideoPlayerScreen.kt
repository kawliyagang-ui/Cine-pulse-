package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import com.example.data.repository.UserDataRepository
import com.example.ui.util.findActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    request: PlaybackRequest,
    proxyBaseUrl: String,
    userDataRepository: UserDataRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()

    var currentSourceIndex by remember { mutableIntStateOf(request.initialSourceIndex.coerceIn(0, (request.sources.size - 1).coerceAtLeast(0))) }
    var selectedSubtitleIndex by remember { mutableIntStateOf(if (request.subtitles.isNotEmpty()) 0 else -1) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isFullscreen by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var currentPositionMs by remember { mutableLongStateOf(request.resumePositionMs) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isSeeking by remember { mutableStateOf(false) }
    var seekDraftMs by remember { mutableLongStateOf(0L) }

    var showSpeedDialog by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volumeFraction by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume)
    }
    var brightnessFraction by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it in 0f..1f } ?: 0.65f
        )
    }

    val trackSelector = remember { DefaultTrackSelector(context) }
    val exoPlayer = remember {
        val httpFactory = DefaultHttpDataSource.Factory().apply {
            setDefaultRequestProperties(mapOf("X-Scarlet-Client" to "scarlet-android-main"))
            setAllowCrossProtocolRedirects(true)
        }
        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
            .apply {
                playWhenReady = true
            }
    }

    // Apply subtitle selection parameters
    LaunchedEffect(selectedSubtitleIndex) {
        val builder = trackSelector.buildUponParameters()
        if (selectedSubtitleIndex < 0) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            request.subtitles.getOrNull(selectedSubtitleIndex)?.let { sub ->
                builder.setPreferredTextLanguage(sub.language)
            }
        }
        trackSelector.setParameters(builder.build())
    }

    // Load MediaItem when source changes
    LaunchedEffect(currentSourceIndex) {
        val source = request.sources.getOrNull(currentSourceIndex)
        if (source == null || source.streamUrl.isBlank()) {
            isBuffering = false
            playerError = "No valid streaming source URL available."
            return@LaunchedEffect
        }
        val resumeFrom = if (exoPlayer.currentPosition > 0L) exoPlayer.currentPosition else request.resumePositionMs
        playerError = null
        isBuffering = true

        try {
            val subtitleConfigs = request.subtitles.mapNotNull { sub ->
                val url = sub.url.trim()
                if (url.isBlank()) null
                else MediaItem.SubtitleConfiguration.Builder(Uri.parse(url))
                    .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                    .setLanguage(sub.language)
                    .setLabel(sub.label)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
            }

            val mediaItem = MediaItem.Builder()
                .setUri(source.streamUrl.trim())
                .setSubtitleConfigurations(subtitleConfigs)
                .build()

            exoPlayer.setMediaItem(mediaItem)
            exoPlayer.prepare()
            if (resumeFrom > 0L) {
                exoPlayer.seekTo(resumeFrom)
            }
            exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
        } catch (e: Exception) {
            isBuffering = false
            playerError = e.localizedMessage ?: "Unable to prepare media playback."
        }
    }

    // Player listener
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (exoPlayer.duration > 0L) {
                    durationMs = exoPlayer.duration
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                playerError = error.localizedMessage ?: "Playback failed for this source."
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            val finalPos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val finalDur = exoPlayer.duration.coerceAtLeast(0L)
            scope.launch {
                userDataRepository.savePlaybackProgress(
                    mediaId = request.mediaId,
                    title = request.title,
                    mediaType = request.mediaType,
                    posterUrl = request.posterUrl,
                    backdropUrl = request.backdropUrl,
                    positionMs = finalPos,
                    durationMs = finalDur,
                    seasonNumber = request.seasonNumber,
                    episodeNumber = request.episodeNumber,
                    episodeTitle = request.episodeTitle,
                    streamPath = request.sources.getOrNull(currentSourceIndex)?.id
                )
            }
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Progress polling & periodic local resume checkpoint every 15s
    LaunchedEffect(exoPlayer) {
        var tick = 0
        while (true) {
            if (!isSeeking) {
                currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
            }
            tick++
            if (tick % 30 == 0 && currentPositionMs > 3000L) {
                userDataRepository.savePlaybackProgress(
                    mediaId = request.mediaId,
                    title = request.title,
                    mediaType = request.mediaType,
                    posterUrl = request.posterUrl,
                    backdropUrl = request.backdropUrl,
                    positionMs = currentPositionMs,
                    durationMs = durationMs,
                    seasonNumber = request.seasonNumber,
                    episodeNumber = request.episodeNumber,
                    episodeTitle = request.episodeTitle,
                    streamPath = request.sources.getOrNull(currentSourceIndex)?.id
                )
            }
            delay(500L)
        }
    }

    // Auto-hide controls after 4 seconds while playing
    LaunchedEffect(controlsVisible, isPlaying) {
        if (controlsVisible && isPlaying) {
            delay(4000L)
            controlsVisible = false
        }
    }

    // Fullscreen & Landscape orientation handler
    fun applyFullscreenOrientation(enableFullscreen: Boolean, targetActivity: Activity?) {
        targetActivity ?: return
        val controller = WindowCompat.getInsetsController(targetActivity.window, targetActivity.window.decorView)
        if (enableFullscreen) {
            targetActivity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            targetActivity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(isFullscreen) {
        applyFullscreenOrientation(isFullscreen, activity)
    }

    DisposableEffect(Unit) {
        onDispose {
            applyFullscreenOrientation(false, activity)
        }
    }

    BackHandler {
        if (isFullscreen) {
            isFullscreen = false
        } else {
            applyFullscreenOrientation(false, activity)
            onBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = exoPlayer
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { it.player = exoPlayer },
            modifier = Modifier.fillMaxSize()
        )

        // Left & Right vertical gesture zones (Brightness on left, Volume on right) + tap to toggle controls
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { controlsVisible = !controlsVisible }
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { _, dragAmount ->
                            val delta = -dragAmount / 450f
                            val updated = (brightnessFraction + delta).coerceIn(0.05f, 1.0f)
                            brightnessFraction = updated
                            activity?.window?.let { win ->
                                val lp = win.attributes
                                lp.screenBrightness = updated
                                win.attributes = lp
                            }
                        }
                    }
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        detectVerticalDragGestures { _, dragAmount ->
                            val delta = -dragAmount / 450f
                            val updated = (volumeFraction + delta).coerceIn(0f, 1f)
                            volumeFraction = updated
                            runCatching {
                                audioManager.setStreamVolume(
                                    AudioManager.STREAM_MUSIC,
                                    (updated * maxVolume).toInt(),
                                    0
                                )
                            }
                        }
                    }
            )
        }

        if (isBuffering) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.primary
            )
        }

        if (!playerError.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xCC140D11),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = playerError!!,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (request.sources.size > 1) {
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(onClick = { showQualityDialog = true }) {
                            Text("Switch Streaming Source", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        // YouTube-style Controls Overlay
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x73000000))
                    .safeDrawingPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (isFullscreen) isFullscreen = false else onBack()
                        },
                        modifier = Modifier.testTag("player_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = request.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (request.seasonNumber != null && request.episodeNumber != null) {
                            Text(
                                text = "S${request.seasonNumber} · E${request.episodeNumber} ${request.episodeTitle.orEmpty()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Subtitles, Speed, Quality buttons
                    IconButton(
                        onClick = { showSubtitleDialog = true },
                        modifier = Modifier.testTag("player_subtitles_button")
                    ) {
                        Icon(
                            Icons.Rounded.ClosedCaption,
                            contentDescription = "Subtitles",
                            tint = if (selectedSubtitleIndex >= 0) MaterialTheme.colorScheme.primary else Color.White
                        )
                    }
                    IconButton(
                        onClick = { showSpeedDialog = true },
                        modifier = Modifier.testTag("player_speed_button")
                    ) {
                        Icon(
                            Icons.Rounded.Speed,
                            contentDescription = "Playback speed",
                            tint = Color.White
                        )
                    }
                    if (request.sources.isNotEmpty()) {
                        IconButton(
                            onClick = { showQualityDialog = true },
                            modifier = Modifier.testTag("player_quality_button")
                        ) {
                            Icon(
                                Icons.Rounded.HighQuality,
                                contentDescription = "Quality",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Side Brightness & Volume Sliders
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(120.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.BrightnessHigh, contentDescription = "Brightness", tint = Color.White, modifier = Modifier.size(18.dp))
                    Slider(
                        value = brightnessFraction,
                        onValueChange = { v ->
                            brightnessFraction = v
                            activity?.window?.let { win ->
                                val lp = win.attributes
                                lp.screenBrightness = v
                                win.attributes = lp
                            }
                        },
                        valueRange = 0.05f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(120.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Volume", tint = Color.White, modifier = Modifier.size(18.dp))
                    Slider(
                        value = volumeFraction,
                        onValueChange = { v ->
                            volumeFraction = v
                            runCatching {
                                audioManager.setStreamVolume(
                                    AudioManager.STREAM_MUSIC,
                                    (v * maxVolume).toInt(),
                                    0
                                )
                            }
                        },
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }

                // Center Play/Pause & Skip 10s
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                        },
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
                        modifier = Modifier
                            .size(64.dp)
                            .clickable {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            }
                            .testTag("player_play_pause_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            val target = exoPlayer.currentPosition + 10_000L
                            exoPlayer.seekTo(if (durationMs > 0L) target.coerceAtMost(durationMs) else target)
                        },
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                // Bottom Seekbar + Time + Fullscreen Toggle
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    val activePos = if (isSeeking) seekDraftMs else currentPositionMs
                    val maxDur = durationMs.coerceAtLeast(1L)
                    Slider(
                        value = activePos.coerceIn(0L, maxDur).toFloat(),
                        onValueChange = {
                            isSeeking = true
                            seekDraftMs = it.toLong()
                        },
                        onValueChangeFinished = {
                            exoPlayer.seekTo(seekDraftMs)
                            isSeeking = false
                        },
                        valueRange = 0f..maxDur.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("player_seek_bar")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatMillis(activePos)} / ${formatMillis(durationMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${playbackSpeed}x",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.padding(end = 6.dp)
                            )
                            IconButton(
                                onClick = { isFullscreen = !isFullscreen },
                                modifier = Modifier.testTag("player_fullscreen_button")
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                    contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSpeedDialog) {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("Playback Speed") },
            text = {
                Column {
                    speeds.forEach { spd ->
                        TextButton(
                            onClick = {
                                playbackSpeed = spd
                                exoPlayer.playbackParameters = PlaybackParameters(spd)
                                showSpeedDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${spd}x" + if (spd == playbackSpeed) " (Active)" else "",
                                fontWeight = if (spd == playbackSpeed) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) { Text("Close") }
            }
        )
    }

    if (showQualityDialog) {
        AlertDialog(
            onDismissRequest = { showQualityDialog = false },
            title = { Text("Select Quality / Source") },
            text = {
                Column {
                    request.sources.forEachIndexed { idx, src ->
                        TextButton(
                            onClick = {
                                currentSourceIndex = idx
                                showQualityDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${src.label} · ${src.quality}" + if (idx == currentSourceIndex) " (Active)" else "",
                                fontWeight = if (idx == currentSourceIndex) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQualityDialog = false }) { Text("Close") }
            }
        )
    }

    if (showSubtitleDialog) {
        AlertDialog(
            onDismissRequest = { showSubtitleDialog = false },
            title = { Text("Subtitles") },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            selectedSubtitleIndex = -1
                            showSubtitleDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Off" + if (selectedSubtitleIndex == -1) " (Active)" else "",
                            fontWeight = if (selectedSubtitleIndex == -1) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                    request.subtitles.forEachIndexed { idx, sub ->
                        TextButton(
                            onClick = {
                                selectedSubtitleIndex = idx
                                showSubtitleDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = sub.label + if (idx == selectedSubtitleIndex) " (Active)" else "",
                                fontWeight = if (idx == selectedSubtitleIndex) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSubtitleDialog = false }) { Text("Close") }
            }
        )
    }
}

private fun formatMillis(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

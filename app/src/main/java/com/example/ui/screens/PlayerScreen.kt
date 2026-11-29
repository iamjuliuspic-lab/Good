package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.player.EqualizerUiState
import com.example.player.PictureInPictureHelper
import com.example.security.AppSettingsState
import com.example.security.AspectRatioMode
import com.example.security.VoiceOverProvider
import com.example.ui.EmbeddedTrackOption
import com.example.ui.PlayerUiState
import com.example.ui.components.EqualizerBottomSheet
import com.example.ui.components.OnlineTranslationConsentDialog
import com.example.ui.components.VideoListRowCard
import com.example.ui.components.VoiceOverTranslationSheet
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.LocalFirstPlayColors
import com.example.ui.theme.PureWhite
import com.example.ui.theme.TheaterBlack
import com.example.ui.theme.TheaterGlassHud
import com.example.ui.theme.TheaterPillFrost
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

@kotlin.OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)
@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    player: Player?,
    uiState: PlayerUiState,
    settings: AppSettingsState,
    eqState: EqualizerUiState,
    isInPictureInPicture: Boolean,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onJumpToQueueIndex: (Int) -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
    onSetSpeed: (Float) -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleKidsLock: () -> Unit,
    onToggleAbLoop: () -> Unit,
    onPickSubtitleFile: () -> Unit,
    onAdjustSubtitleOffset: (Long) -> Unit,
    onResetSubtitleOffset: () -> Unit,
    onSetSubtitleFontSize: (Int) -> Unit,
    onSetSubtitleColor: (Long) -> Unit,
    onSetSubtitleBgOpacity: (Int) -> Unit,
    onSetSubtitleBottomOffsetDp: (Int) -> Unit,
    onToggleBackgroundAudio: (Boolean) -> Unit,
    onSelectEmbeddedTrack: (EmbeddedTrackOption) -> Unit,
    onToggleEqualizer: (Boolean) -> Unit,
    onSelectEqPreset: (Int) -> Unit,
    onSetEqBand: (Int, Int) -> Unit,
    onToggleVoiceOver: (Boolean) -> Unit,
    onSelectVoiceOverLanguage: (String) -> Unit,
    onSelectVoiceOverProvider: (VoiceOverProvider) -> Unit,
    onSelectVoiceOverVoice: (String) -> Unit,
    onSetVoiceOverOrigVol: (Int) -> Unit,
    onSetVoiceOverTransVol: (Int) -> Unit,
    onSetVoiceOverRate: (Float) -> Unit,
    onTestVoiceOver: () -> Unit,
    onConfirmOnlineTranslation: () -> Unit,
    onDismissOnlineTranslation: () -> Unit,
    onEnterFloatingOverlay: () -> Unit = {}
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val configuration = LocalConfiguration.current
    val isLandscapeNow = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val density = LocalDensity.current
    val extColors = LocalFirstPlayColors.current

    var controlsVisible by remember { mutableStateOf(true) }
    var showTracksSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showVoiceOverSheet by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(true) }
    var isAutoRotateEnabled by remember { mutableStateOf(false) }
    var hudInteractionTick by remember { mutableIntStateOf(0) }

    // Pinch-to-zoom & pan state
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize(1, 1)) }

    // Gesture feedback HUD
    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var scrubPreviewMs by remember { mutableStateOf<Long?>(null) }
    var isSpeedBoostActive by remember { mutableStateOf(false) }
    var speedBeforeBoost by remember { mutableFloatStateOf(1.0f) }

    LaunchedEffect(
        controlsVisible,
        uiState.isPlaying,
        showTracksSheet,
        showEqualizerSheet,
        showVoiceOverSheet,
        uiState.isKidsLocked,
        hudInteractionTick
    ) {
        if (controlsVisible && uiState.isPlaying && !showTracksSheet && !showEqualizerSheet &&
            !showVoiceOverSheet && !uiState.isKidsLocked
        ) {
            delay(3000L)
            controlsVisible = false
        }
    }

    LaunchedEffect(uiState.isPlaying, uiState.videoWidth, uiState.videoHeight) {
        activity?.let {
            PictureInPictureHelper.updatePipParams(
                activity = it,
                videoWidth = uiState.videoWidth,
                videoHeight = uiState.videoHeight,
                isPlaying = uiState.isPlaying,
                autoEnter = false
            )
        }
    }

    DisposableEffect(isFullscreen, controlsVisible, isInPictureInPicture) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if ((isFullscreen && !controlsVisible) || isInPictureInPicture) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { }
    }

    val restoreSystemBarsNow: () -> Unit = {
        activity?.window?.let { window ->
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            restoreSystemBarsNow()
        }
    }

    DisposableEffect(uiState.isPlaying) {
        val window = activity?.window
        if (uiState.isPlaying) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    BackHandler {
        when {
            uiState.isKidsLocked -> { /* Locked */ }
            else -> {
                restoreSystemBarsNow()
                onBack()
            }
        }
    }

    val brightnessFmt = stringResource(R.string.player_brightness)
    val volumeFmt = stringResource(R.string.player_volume)
    val zoomFmt = stringResource(R.string.player_zoom_label)
    val labelLandscape = stringResource(R.string.player_orientation_landscape)
    val labelPortrait = stringResource(R.string.player_orientation_portrait)
    val labelAutoRotateOn = stringResource(R.string.player_rotate_auto_on)
    val labelAutoRotateOff = stringResource(R.string.player_rotate_auto_off)

    val handleRotateTap: () -> Unit = {
        isAutoRotateEnabled = false
        if (isLandscapeNow) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            gestureHudLabel = labelPortrait
        } else {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            gestureHudLabel = labelLandscape
        }
        hudInteractionTick++
    }

    val handleRotateLongPress: () -> Unit = {
        val nextAuto = !isAutoRotateEnabled
        isAutoRotateEnabled = nextAuto
        if (nextAuto) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            gestureHudLabel = labelAutoRotateOn
        } else {
            activity?.requestedOrientation = if (isLandscapeNow) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            gestureHudLabel = labelAutoRotateOff
        }
        hudInteractionTick++
    }

    val handleFloatingOverlayAction: () -> Unit = {
        hudInteractionTick++
        restoreSystemBarsNow()
        onEnterFloatingOverlay()
    }

    val handleSystemPipLongPress: () -> Unit = {
        hudInteractionTick++
        val enteredPip = activity?.let {
            PictureInPictureHelper.enterPip(
                activity = it,
                videoWidth = uiState.videoWidth,
                videoHeight = uiState.videoHeight,
                isPlaying = uiState.isPlaying
            )
        } == true
        if (!enteredPip) {
            onEnterFloatingOverlay()
        }
    }

    val videoViewportModifier = if (isFullscreen || isInPictureInPicture) {
        Modifier.fillMaxSize()
    } else {
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .aspectRatio(16f / 9f)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isFullscreen || isInPictureInPicture) TheaterBlack else MaterialTheme.colorScheme.background)
    ) {
        Box(
            modifier = videoViewportModifier
                .background(TheaterBlack)
                .onSizeChanged { containerSize = it }
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        isClickable = false
                        isFocusable = false
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { playerView ->
                    playerView.player = player
                    playerView.keepScreenOn = uiState.isPlaying
                    playerView.resizeMode = when (uiState.aspectRatioMode) {
                        AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        AspectRatioMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                        AspectRatioMode.CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        AspectRatioMode.ORIGINAL -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = zoomScale,
                        scaleY = zoomScale,
                        translationX = panOffset.x,
                        translationY = panOffset.y
                    )
            )

            // Gesture Overlay (tap, double-tap seek, 2x long-press, drag volume/brightness/scrub, pinch zoom)
            if (!uiState.isKidsLocked && !isInPictureInPicture) {
                val latestPosMs by rememberUpdatedState(uiState.currentPositionMs)
                val latestDurationMs by rememberUpdatedState(uiState.durationMs)
                val latestPlaybackSpeed by rememberUpdatedState(uiState.playbackSpeed)
                val latestOnSeekBy by rememberUpdatedState(onSeekBy)
                val latestOnSeekTo by rememberUpdatedState(onSeekTo)
                val latestOnTogglePlayPause by rememberUpdatedState(onTogglePlayPause)
                val latestOnSetSpeed by rememberUpdatedState(onSetSpeed)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { controlsVisible = !controlsVisible },
                                onDoubleTap = { tapOffset ->
                                    val width = containerSize.width.toFloat().coerceAtLeast(1f)
                                    when {
                                        tapOffset.x < width * 0.35f -> {
                                            latestOnSeekBy(-10_000L)
                                            gestureHudLabel = "-10s"
                                        }
                                        tapOffset.x > width * 0.65f -> {
                                            latestOnSeekBy(10_000L)
                                            gestureHudLabel = "+10s"
                                        }
                                        else -> latestOnTogglePlayPause()
                                    }
                                },
                                onLongPress = {
                                    speedBeforeBoost = latestPlaybackSpeed
                                    isSpeedBoostActive = true
                                    latestOnSetSpeed(2.0f)
                                    gestureHudLabel = "2.0x >>"
                                },
                                onPress = {
                                    tryAwaitRelease()
                                    if (isSpeedBoostActive) {
                                        isSpeedBoostActive = false
                                        latestOnSetSpeed(speedBeforeBoost)
                                        gestureHudLabel = null
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var dragMode = 0
                                var accumDx = 0f
                                var accumDy = 0f
                                val startPos = latestPosMs
                                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                val startVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
                                val startBright = activity?.window?.attributes?.screenBrightness
                                    ?.takeIf { it >= 0f } ?: 0.5f

                                do {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }

                                    if (pressedCount >= 2) {
                                        dragMode = 4
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        val nextScale = (zoomScale * zoomChange).coerceIn(1f, 3f)
                                        zoomScale = nextScale
                                        panOffset = if (nextScale > 1.02f) panOffset + panChange else Offset.Zero
                                        gestureHudLabel = String.format(zoomFmt, nextScale)
                                        event.changes.forEach { it.consume() }
                                    } else if (pressedCount == 1 && dragMode != 4) {
                                        val change = event.changes.first()
                                        val dx = change.position.x - change.previousPosition.x
                                        val dy = change.position.y - change.previousPosition.y
                                        accumDx += dx
                                        accumDy += dy

                                        if (dragMode == 0 && (abs(accumDx) > 22f || abs(accumDy) > 22f)) {
                                            dragMode = if (abs(accumDx) > abs(accumDy)) {
                                                1
                                            } else if (change.position.x < containerSize.width / 2f) {
                                                2
                                            } else {
                                                3
                                            }
                                        }

                                        when (dragMode) {
                                            1 -> {
                                                val width = containerSize.width.toFloat().coerceAtLeast(1f)
                                                val deltaMs = ((accumDx / width) * 90_000f).toLong()
                                                val dur = latestDurationMs.coerceAtLeast(0L)
                                                val target = if (dur > 0L) (startPos + deltaMs).coerceIn(0L, dur)
                                                else (startPos + deltaMs).coerceAtLeast(0L)
                                                scrubPreviewMs = target
                                                val sign = if (deltaMs >= 0) "+" else "-"
                                                gestureHudLabel = "${formatDurationMs(target)} ($sign${abs(deltaMs) / 1000}s)"
                                                change.consume()
                                            }
                                            2 -> {
                                                val height = containerSize.height.toFloat().coerceAtLeast(1f)
                                                val nextBright = (startBright - (accumDy / height)).coerceIn(0.05f, 1f)
                                                activity?.window?.let { win ->
                                                    val lp = win.attributes
                                                    lp.screenBrightness = nextBright
                                                    win.attributes = lp
                                                }
                                                gestureHudLabel = String.format(brightnessFmt, (nextBright * 100).toInt())
                                                change.consume()
                                            }
                                            3 -> {
                                                val height = containerSize.height.toFloat().coerceAtLeast(1f)
                                                val nextVol = (startVol - (accumDy / height) * maxVol)
                                                    .coerceIn(0f, maxVol.toFloat())
                                                audioManager.setStreamVolume(
                                                    AudioManager.STREAM_MUSIC,
                                                    nextVol.toInt(),
                                                    0
                                                )
                                                val pct = if (maxVol > 0) ((nextVol / maxVol) * 100).toInt() else 0
                                                gestureHudLabel = String.format(volumeFmt, pct)
                                                change.consume()
                                            }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })

                                scrubPreviewMs?.let { target ->
                                    latestOnSeekTo(target)
                                    scrubPreviewMs = null
                                }
                            }
                        }
                )
            }

            LaunchedEffect(gestureHudLabel, isSpeedBoostActive) {
                if (gestureHudLabel != null && !isSpeedBoostActive) {
                    delay(1100L)
                    gestureHudLabel = null
                }
            }

            // Draggable Subtitle Overlay (supports vertical drag to reposition)
            val subText = uiState.activeTranslatedSubtitleText ?: uiState.activeSubtitleText
            if (!subText.isNullOrBlank() && !isInPictureInPicture) {
                val baseBottomDp = if (controlsVisible) (if (isFullscreen) 130 else 86) else 20
                val totalBottomDp = (baseBottomDp + settings.subtitleBottomOffsetDp).coerceIn(12, 320)

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 20.dp, end = 20.dp, bottom = totalBottomDp.dp)
                        .pointerInput(settings.subtitleBottomOffsetDp) {
                            detectVerticalDragGestures { _, dragAmount ->
                                val deltaDp = with(density) { (-dragAmount).toDp().value.roundToInt() }
                                onSetSubtitleBottomOffsetDp(settings.subtitleBottomOffsetDp + deltaDp)
                            }
                        }
                ) {
                    val bgAlpha = (settings.subtitleBgOpacityPercent / 100f).coerceIn(0f, 0.9f)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = bgAlpha)
                    ) {
                        Text(
                            text = subText,
                            color = Color(settings.subtitleColorHex.toInt()),
                            fontSize = settings.subtitleFontSizeSp.sp,
                            lineHeight = (settings.subtitleFontSizeSp + 6).sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Center Gesture HUD Pill
            androidx.compose.animation.AnimatedVisibility(
                visible = gestureHudLabel != null && !isInPictureInPicture,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = TheaterGlassHud,
                    border = BorderStroke(
                        1.dp,
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.08f))
                        )
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val label = gestureHudLabel.orEmpty()
                        val icon = when {
                            label.contains("Volume", ignoreCase = true) -> Icons.AutoMirrored.Filled.VolumeUp
                            label.contains("Brightness", ignoreCase = true) -> Icons.Filled.Brightness6
                            label.contains("2.0x") -> Icons.Filled.FastForward
                            else -> null
                        }
                        if (icon != null) {
                            Icon(icon, contentDescription = null, tint = extColors.accentPrimary)
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium,
                            color = PureWhite
                        )
                    }
                }
            }

            // Kids Lock Overlay
            if (uiState.isKidsLocked && !isInPictureInPicture) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) { detectTapGestures { } }
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(16.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = TheaterGlassHud,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .clip(RoundedCornerShape(20.dp))
                            .combinedClickable(onClick = { }, onLongClick = onToggleKidsLock)
                            .testTag("kids_unlock_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = stringResource(R.string.player_lock_screen),
                                tint = extColors.accentPrimary
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.player_locked_badge),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PureWhite
                                )
                                Text(
                                    text = stringResource(R.string.player_unlock_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PureWhite.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }
                }
            }

            // Immersive HUD Overlay
            androidx.compose.animation.AnimatedVisibility(
                visible = controlsVisible && !uiState.isKidsLocked && !isInPictureInPicture,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                val hudModifier = if (isFullscreen) {
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                } else {
                    Modifier.fillMaxSize()
                }
                Box(modifier = hudModifier) {
                    val hudBorderBrush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.06f))
                    )
                    // Top Control Bar (Frosted Obsidian Glass)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(TheaterGlassHud)
                            .border(1.dp, hudBorderBrush, RoundedCornerShape(18.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("player_back_button")) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = PureWhite
                            )
                        }
                        Text(
                            text = uiState.currentVideo?.title ?: stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleSmall,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { showVoiceOverSheet = true },
                            modifier = Modifier.testTag("player_voice_over_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RecordVoiceOver,
                                contentDescription = stringResource(R.string.voice_over_title),
                                tint = if (settings.voiceOverEnabled) extColors.accentPrimary else PureWhite
                            )
                        }
                        IconButton(
                            onClick = { showEqualizerSheet = true },
                            modifier = Modifier.testTag("player_eq_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = stringResource(R.string.player_equalizer_title),
                                tint = if (eqState.enabled) extColors.accentPrimary else PureWhite
                            )
                        }
                        IconButton(
                            onClick = { onToggleBackgroundAudio(!settings.backgroundAudioEnabled) }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Headphones,
                                contentDescription = stringResource(R.string.player_background_audio),
                                tint = if (settings.backgroundAudioEnabled) extColors.accentPrimary else PureWhite.copy(alpha = 0.6f)
                            )
                        }
                        IconButton(onClick = { showTracksSheet = true }, modifier = Modifier.testTag("player_tracks_button")) {
                            Icon(
                                imageVector = Icons.Filled.Subtitles,
                                contentDescription = stringResource(R.string.player_tracks_title),
                                tint = if (uiState.subtitleCues.isNotEmpty() || uiState.embeddedSubtitleTracks.isNotEmpty()) {
                                    extColors.accentPrimary
                                } else PureWhite
                            )
                        }
                    }

                    // Bottom Control Panel (Frosted Obsidian Glass Dock)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(TheaterGlassHud)
                            .border(1.dp, hudBorderBrush, RoundedCornerShape(22.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        val duration = uiState.durationMs.coerceAtLeast(1L)
                        val sliderPosition = (scrubPreviewMs ?: uiState.currentPositionMs).toFloat()
                            .coerceIn(0f, duration.toFloat())

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = formatDurationMs(scrubPreviewMs ?: uiState.currentPositionMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = PureWhite
                            )
                            Slider(
                                value = sliderPosition,
                                onValueChange = { scrubPreviewMs = it.toLong() },
                                onValueChangeFinished = {
                                    scrubPreviewMs?.let { onSeekTo(it) }
                                    scrubPreviewMs = null
                                },
                                valueRange = 0f..duration.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = extColors.accentPrimary,
                                    activeTrackColor = extColors.accentPrimary,
                                    inactiveTrackColor = PureWhite.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 6.dp)
                            )
                            Text(
                                text = formatDurationMs(uiState.durationMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = PureWhite
                            )
                        }

                        // Transport + Left (Lock/Screen Mode) + Right (Fit + Rotate + Floating Overlay)
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val isWideControls = maxWidth >= 460.dp
                            val aspectLabel = when (uiState.aspectRatioMode) {
                                AspectRatioMode.FIT -> stringResource(R.string.player_aspect_fit)
                                AspectRatioMode.FILL -> stringResource(R.string.player_aspect_fill)
                                AspectRatioMode.CROP -> stringResource(R.string.player_aspect_crop)
                                AspectRatioMode.ORIGINAL -> stringResource(R.string.player_aspect_original)
                            }

                            @Composable
                            fun RightUtilityCluster() {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = TheaterPillFrost,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                hudInteractionTick++
                                                onCycleAspectRatio()
                                            }
                                            .testTag("player_aspect_button")
                                    ) {
                                        Text(
                                            text = aspectLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PureWhite,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isAutoRotateEnabled) extColors.accentPrimary else TheaterPillFrost,
                                        border = if (isAutoRotateEnabled) {
                                            BorderStroke(1.dp, Color.White.copy(alpha = 0.5f))
                                        } else null,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .combinedClickable(
                                                role = Role.Button,
                                                onClick = handleRotateTap,
                                                onLongClick = handleRotateLongPress
                                            )
                                            .testTag("player_rotate_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.ScreenRotation,
                                                contentDescription = stringResource(R.string.player_rotate),
                                                tint = PureWhite,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = TheaterPillFrost,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .combinedClickable(
                                                role = Role.Button,
                                                onClick = handleFloatingOverlayAction,
                                                onLongClick = handleSystemPipLongPress
                                            )
                                            .testTag("player_pip_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.PictureInPictureAlt,
                                                contentDescription = stringResource(R.string.player_floating_overlay),
                                                tint = PureWhite,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    // Bottom-Left: Lock + Compact/Fullscreen Toggle
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = onToggleKidsLock,
                                            modifier = Modifier.size(40.dp).testTag("player_kids_lock_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.LockOpen,
                                                contentDescription = stringResource(R.string.player_lock_screen),
                                                tint = PureWhite,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val nextFull = !isFullscreen
                                                isFullscreen = nextFull
                                                isAutoRotateEnabled = false
                                                activity?.requestedOrientation = if (nextFull) {
                                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                                } else {
                                                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                                }
                                                hudInteractionTick++
                                            },
                                            modifier = Modifier.size(40.dp).testTag("player_fullscreen_toggle")
                                        ) {
                                            Icon(
                                                imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                                                contentDescription = stringResource(R.string.player_fullscreen_toggle),
                                                tint = PureWhite,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }

                                    // Center Transport: Prev, -10s, Play/Pause, +10s, Next
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        IconButton(onClick = onPrevious, modifier = Modifier.size(38.dp)) {
                                            Icon(
                                                imageVector = Icons.Filled.SkipPrevious,
                                                contentDescription = stringResource(R.string.player_prev),
                                                tint = PureWhite
                                            )
                                        }
                                        IconButton(onClick = { onSeekBy(-10_000L) }, modifier = Modifier.size(38.dp)) {
                                            Icon(
                                                imageVector = Icons.Filled.Replay10,
                                                contentDescription = "-10s",
                                                tint = PureWhite
                                            )
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = extColors.accentPrimary,
                                            border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.45f)),
                                            shadowElevation = 6.dp,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(extColors.accentPrimary, extColors.accentDark)
                                                    )
                                                )
                                                .clickable(onClick = onTogglePlayPause)
                                                .testTag("player_play_pause_button")
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = if (uiState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                    contentDescription = stringResource(if (uiState.isPlaying) R.string.action_pause else R.string.action_play),
                                                    tint = PureWhite,
                                                    modifier = Modifier.size(28.dp)
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onSeekBy(10_000L) }, modifier = Modifier.size(38.dp)) {
                                            Icon(
                                                imageVector = Icons.Filled.Forward10,
                                                contentDescription = "+10s",
                                                tint = PureWhite
                                            )
                                        }
                                        IconButton(onClick = onNext, modifier = Modifier.size(38.dp)) {
                                            Icon(
                                                imageVector = Icons.Filled.SkipNext,
                                                contentDescription = stringResource(R.string.player_next),
                                                tint = PureWhite
                                            )
                                        }
                                    }

                                    // Bottom-Right in Landscape/Wide: Fit + Rotate + Floating Overlay/PiP
                                    if (isWideControls) {
                                        RightUtilityCluster()
                                    } else {
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                }

                                if (isFullscreen) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        HudPillButton(
                                            icon = Icons.Filled.Speed,
                                            label = stringResource(R.string.player_speed_label, uiState.playbackSpeed.toString()),
                                            onClick = {
                                                hudInteractionTick++
                                                onCycleSpeed()
                                            }
                                        )
                                        val abLabel = when {
                                            uiState.loopStartMs == null -> stringResource(R.string.player_ab_set_a)
                                            uiState.loopEndMs == null -> stringResource(R.string.player_ab_set_b)
                                            else -> stringResource(R.string.player_ab_clear)
                                        }
                                        HudPillButton(
                                            icon = Icons.Filled.Repeat,
                                            label = abLabel,
                                            active = uiState.loopStartMs != null,
                                            onClick = {
                                                hudInteractionTick++
                                                onToggleAbLoop()
                                            }
                                        )
                                        if (!isWideControls) {
                                            RightUtilityCluster()
                                        }
                                    }
                                } else if (!isWideControls) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        RightUtilityCluster()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Compact Portrait Details & Up Next Queue (YouTube-style compact mode)
        if (!isFullscreen && !isInPictureInPicture) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        text = uiState.currentVideo?.title ?: stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = settings.voiceOverEnabled,
                            onClick = { showVoiceOverSheet = true },
                            leadingIcon = { Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(stringResource(R.string.voice_over_title)) }
                        )
                        FilterChip(
                            selected = eqState.enabled,
                            onClick = { showEqualizerSheet = true },
                            leadingIcon = { Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(stringResource(R.string.player_equalizer_title)) }
                        )
                        FilterChip(
                            selected = false,
                            onClick = onCycleSpeed,
                            leadingIcon = { Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("${uiState.playbackSpeed}x") }
                        )
                        FilterChip(
                            selected = uiState.loopStartMs != null,
                            onClick = onToggleAbLoop,
                            leadingIcon = { Icon(Icons.Filled.Repeat, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(stringResource(R.string.player_ab_clear)) }
                        )
                    }
                }

                if (uiState.queue.size > 1) {
                    item {
                        Text(
                            text = stringResource(R.string.player_up_next),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    itemsIndexed(uiState.queue, key = { idx, v -> "${v.id}_$idx" }) { idx, item ->
                        VideoListRowCard(
                            video = item,
                            onPlay = { onJumpToQueueIndex(idx) },
                            onToggleFavorite = { },
                            onAddToPlaylist = { }
                        )
                    }
                }
            }
        }
    }

    if (showTracksSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTracksSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.player_tracks_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = onPickSubtitleFile,
                    colors = ButtonDefaults.buttonColors(containerColor = extColors.accentPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Subtitles, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.player_load_subtitle))
                }
                Text(
                    text = uiState.subtitleLabel ?: stringResource(R.string.player_subtitle_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.player_subtitle_offset, uiState.subtitleOffsetMs.toInt()),
                    style = MaterialTheme.typography.titleSmall
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = { onAdjustSubtitleOffset(-500L) }) { Text("-0.5s") }
                    OutlinedButton(onClick = { onAdjustSubtitleOffset(-100L) }) { Text("-0.1s") }
                    OutlinedButton(onClick = onResetSubtitleOffset) { Text("0s") }
                    OutlinedButton(onClick = { onAdjustSubtitleOffset(100L) }) { Text("+0.1s") }
                    OutlinedButton(onClick = { onAdjustSubtitleOffset(500L) }) { Text("+0.5s") }
                }

                Text(
                    text = stringResource(R.string.player_subtitle_size, settings.subtitleFontSizeSp),
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.subtitleFontSizeSp.toFloat(),
                    onValueChange = { onSetSubtitleFontSize(it.toInt()) },
                    valueRange = 14f..34f,
                    colors = SliderDefaults.colors(
                        thumbColor = extColors.accentPrimary,
                        activeTrackColor = extColors.accentPrimary
                    )
                )

                Text(
                    text = stringResource(R.string.player_subtitle_bg, settings.subtitleBgOpacityPercent),
                    style = MaterialTheme.typography.titleSmall
                )
                Slider(
                    value = settings.subtitleBgOpacityPercent.toFloat(),
                    onValueChange = { onSetSubtitleBgOpacity(it.toInt()) },
                    valueRange = 0f..90f,
                    colors = SliderDefaults.colors(
                        thumbColor = extColors.accentPrimary,
                        activeTrackColor = extColors.accentPrimary
                    )
                )

                Text(
                    text = stringResource(R.string.player_subtitle_color),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(0xFFFFFFFFL, 0xFFFFEB3BL, 0xFFA5D6A7L, 0xFF80DEEAL).forEach { hex ->
                        val selected = settings.subtitleColorHex == hex
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(hex.toInt()))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) extColors.accentPrimary else Color.Gray,
                                    shape = CircleShape
                                )
                                .clickable { onSetSubtitleColor(hex) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Text(text = stringResource(R.string.player_embedded_audio), style = MaterialTheme.typography.titleSmall)
                if (uiState.embeddedAudioTracks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.player_no_embedded_tracks),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        uiState.embeddedAudioTracks.forEach { track ->
                            FilterChip(
                                selected = track.isSelected,
                                onClick = { onSelectEmbeddedTrack(track) },
                                label = { Text(track.label) }
                            )
                        }
                    }
                }

                Text(text = stringResource(R.string.player_embedded_subtitles), style = MaterialTheme.typography.titleSmall)
                if (uiState.embeddedSubtitleTracks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.player_no_embedded_tracks),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        uiState.embeddedSubtitleTracks.forEach { track ->
                            FilterChip(
                                selected = track.isSelected,
                                onClick = { onSelectEmbeddedTrack(track) },
                                label = { Text(track.label) }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (showEqualizerSheet) {
        EqualizerBottomSheet(
            eqState = eqState,
            onToggleEnabled = onToggleEqualizer,
            onSelectPreset = onSelectEqPreset,
            onSetBandLevel = onSetEqBand,
            onDismiss = { showEqualizerSheet = false }
        )
    }

    if (showVoiceOverSheet) {
        VoiceOverTranslationSheet(
            settings = settings,
            availableVoices = uiState.availableTtsVoices,
            onToggleVoiceOver = onToggleVoiceOver,
            onSelectLanguage = onSelectVoiceOverLanguage,
            onSelectProvider = onSelectVoiceOverProvider,
            onSelectVoice = onSelectVoiceOverVoice,
            onSetOriginalVolumePct = onSetVoiceOverOrigVol,
            onSetTranslationVolumePct = onSetVoiceOverTransVol,
            onSetSpeechRate = onSetVoiceOverRate,
            onTestVoice = onTestVoiceOver,
            onDismiss = { showVoiceOverSheet = false }
        )
    }

    if (uiState.showOnlineTranslationConsentDialog) {
        OnlineTranslationConsentDialog(
            onConfirm = onConfirmOnlineTranslation,
            onDismiss = onDismissOnlineTranslation
        )
    }
}

@Composable
private fun HudPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val extColors = LocalFirstPlayColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active) extColors.accentPrimary else TheaterPillFrost,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = PureWhite,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = PureWhite
            )
        }
    }
}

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
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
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
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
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
import com.example.data.VideoEntity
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
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private val MxPillBg = Color(0x73000000)
private val MxPillBorder = Color(0x2EFFFFFF)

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
    onEnterFloatingOverlay: () -> Unit = {},
    onToggleFavoriteItem: (Long) -> Unit = {},
    onRequestAddToPlaylist: (VideoEntity) -> Unit = {}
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
    var quickToolsExpanded by remember { mutableStateOf(true) }
    var showTracksSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showVoiceOverSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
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
        showQueueSheet,
        uiState.isKidsLocked,
        scrubPreviewMs,
        hudInteractionTick
    ) {
        if (controlsVisible && uiState.isPlaying && !showTracksSheet && !showEqualizerSheet &&
            !showVoiceOverSheet && !showQueueSheet && !uiState.isKidsLocked && scrubPreviewMs == null
        ) {
            delay(3400L)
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

    DisposableEffect(controlsVisible, isInPictureInPicture) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (!controlsVisible || isInPictureInPicture) {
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

    // Unified Rotate + Landscape/Portrait Fullscreen Screen Toggle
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

    Box(
        modifier = Modifier
            .fillMaxSize()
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

        // Full-Screen Touch & Gesture Surface (always active underneath HUD when unlocked)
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
                    .testTag("player_gesture_surface")
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                controlsVisible = !controlsVisible
                                if (controlsVisible) hudInteractionTick++
                            },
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
            val baseBottomDp = when {
                !controlsVisible -> 22
                isLandscapeNow -> 112
                else -> 144
            }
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

        // Center Gesture Feedback Pill
        AnimatedVisibility(
            visible = gestureHudLabel != null && !isInPictureInPicture,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(150)),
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

        // MX Player-Style Clean Edge-to-Edge Gradient HUD Overlay
        AnimatedVisibility(
            visible = controlsVisible && !uiState.isKidsLocked && !isInPictureInPicture,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top Gradient Scrim + Header Bar + Quick Circular Pills
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.74f),
                                    Color.Black.copy(alpha = 0.36f),
                                    Color.Transparent
                                )
                            )
                        )
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    // Top Row: Back + Video Title + Clean Utility Icons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                restoreSystemBarsNow()
                                onBack()
                            },
                            modifier = Modifier.testTag("player_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = PureWhite
                            )
                        }
                        Text(
                            text = uiState.currentVideo?.title ?: stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                hudInteractionTick++
                                showTracksSheet = true
                            },
                            modifier = Modifier.testTag("player_tracks_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Subtitles,
                                contentDescription = stringResource(R.string.player_tracks_title),
                                tint = if (uiState.subtitleCues.isNotEmpty() || uiState.embeddedSubtitleTracks.isNotEmpty()) {
                                    extColors.accentPrimary
                                } else PureWhite
                            )
                        }
                        IconButton(
                            onClick = {
                                hudInteractionTick++
                                showEqualizerSheet = true
                            },
                            modifier = Modifier.testTag("player_eq_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = stringResource(R.string.player_equalizer_title),
                                tint = if (eqState.enabled) extColors.accentPrimary else PureWhite
                            )
                        }
                        IconButton(
                            onClick = {
                                hudInteractionTick++
                                showVoiceOverSheet = true
                            },
                            modifier = Modifier.testTag("player_voice_over_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RecordVoiceOver,
                                contentDescription = stringResource(R.string.voice_over_title),
                                tint = if (settings.voiceOverEnabled) extColors.accentPrimary else PureWhite
                            )
                        }
                        if (uiState.queue.size > 1) {
                            IconButton(
                                onClick = {
                                    hudInteractionTick++
                                    showQueueSheet = true
                                },
                                modifier = Modifier.testTag("player_queue_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                                    contentDescription = stringResource(R.string.player_queue_button),
                                    tint = PureWhite
                                )
                            }
                        }
                    }

                    // Secondary Quick Circular Tool Strip (MX Player signature mini-pills)
                    Row(
                        modifier = Modifier
                            .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 10.dp)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AnimatedVisibility(visible = quickToolsExpanded) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Speed Pill (e.g. 1x, 1.5x)
                                val speedDisplay = if (uiState.playbackSpeed % 1f == 0f) {
                                    "${uiState.playbackSpeed.toInt()}x"
                                } else {
                                    "${uiState.playbackSpeed}x"
                                }
                                MxQuickTextCircle(
                                    label = speedDisplay,
                                    active = uiState.playbackSpeed != 1.0f,
                                    accentColor = extColors.accentPrimary,
                                    onClick = {
                                        hudInteractionTick++
                                        onCycleSpeed()
                                    },
                                    modifier = Modifier.testTag("player_speed_button")
                                )

                                // Background Audio Toggle
                                MxQuickIconCircle(
                                    icon = Icons.Filled.Headphones,
                                    contentDescription = stringResource(R.string.player_background_audio),
                                    active = settings.backgroundAudioEnabled,
                                    accentColor = extColors.accentPrimary,
                                    onClick = {
                                        hudInteractionTick++
                                        onToggleBackgroundAudio(!settings.backgroundAudioEnabled)
                                    },
                                    modifier = Modifier.testTag("player_bg_audio_button")
                                )

                                // A-B Loop Toggle
                                val abShortLabel = when {
                                    uiState.loopStartMs == null -> null
                                    uiState.loopEndMs == null -> "A"
                                    else -> "A-B"
                                }
                                MxQuickAbCircle(
                                    badge = abShortLabel,
                                    active = uiState.loopStartMs != null,
                                    accentColor = extColors.accentPrimary,
                                    contentDescription = stringResource(R.string.player_ab_clear),
                                    onClick = {
                                        hudInteractionTick++
                                        onToggleAbLoop()
                                    },
                                    modifier = Modifier.testTag("player_ab_loop_button")
                                )

                                // Reset Pinch-Zoom pill (only shown when zoomed in)
                                if (zoomScale > 1.05f) {
                                    MxQuickTextCircle(
                                        label = "1x",
                                        active = true,
                                        accentColor = extColors.accentPrimary,
                                        onClick = {
                                            hudInteractionTick++
                                            zoomScale = 1f
                                            panOffset = Offset.Zero
                                        },
                                        modifier = Modifier.testTag("player_zoom_reset_button")
                                    )
                                }
                            }
                        }

                        // Collapse / Expand Quick Strip Toggle
                        MxQuickIconCircle(
                            icon = if (quickToolsExpanded) {
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft
                            } else {
                                Icons.AutoMirrored.Filled.KeyboardArrowRight
                            },
                            contentDescription = stringResource(R.string.player_toggle_quick_tools),
                            active = false,
                            accentColor = extColors.accentPrimary,
                            onClick = {
                                hudInteractionTick++
                                quickToolsExpanded = !quickToolsExpanded
                            },
                            modifier = Modifier.testTag("player_quick_tools_toggle")
                        )
                    }
                }

                // Bottom Gradient Scrim + Slim Seekbar + Clean Control Row
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.44f),
                                    Color.Black.copy(alpha = 0.82f)
                                )
                            )
                        )
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                        )
                        .padding(start = 14.dp, end = 14.dp, top = 22.dp, bottom = 10.dp)
                ) {
                    val duration = uiState.durationMs.coerceAtLeast(1L)
                    val displayPosMs = scrubPreviewMs ?: uiState.currentPositionMs

                    // Slim Timestamps Row right above the thin timeline
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatDurationMs(displayPosMs),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PureWhite
                        )
                        Text(
                            text = formatDurationMs(uiState.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite.copy(alpha = 0.82f)
                        )
                    }

                    // Slim MX-style Seekbar
                    SlimVideoSeekBar(
                        positionMs = displayPosMs,
                        durationMs = duration,
                        loopStartMs = uiState.loopStartMs,
                        loopEndMs = uiState.loopEndMs,
                        accentColor = extColors.accentPrimary,
                        onInteraction = { hudInteractionTick++ },
                        onScrubChange = { scrubPreviewMs = it },
                        onScrubFinish = { target ->
                            onSeekTo(target)
                            scrubPreviewMs = null
                            hudInteractionTick++
                        },
                        modifier = Modifier.testTag("player_seek_bar")
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val isWideControls = maxWidth >= 460.dp
                        val aspectLabel = when (uiState.aspectRatioMode) {
                            AspectRatioMode.FIT -> stringResource(R.string.player_aspect_fit)
                            AspectRatioMode.FILL -> stringResource(R.string.player_aspect_fill)
                            AspectRatioMode.CROP -> stringResource(R.string.player_aspect_crop)
                            AspectRatioMode.ORIGINAL -> stringResource(R.string.player_aspect_original)
                        }

                        @Composable
                        fun LockControlButton() {
                            IconButton(
                                onClick = {
                                    hudInteractionTick++
                                    onToggleKidsLock()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("player_kids_lock_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LockOpen,
                                    contentDescription = stringResource(R.string.player_lock_screen),
                                    tint = PureWhite,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        @Composable
                        fun TransportCluster() {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        hudInteractionTick++
                                        onPrevious()
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_prev_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipPrevious,
                                        contentDescription = stringResource(R.string.player_prev),
                                        tint = PureWhite,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        hudInteractionTick++
                                        onSeekBy(-10_000L)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_replay10_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Replay10,
                                        contentDescription = "-10s",
                                        tint = PureWhite,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            hudInteractionTick++
                                            onTogglePlayPause()
                                        }
                                        .testTag("player_play_pause_button")
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.34f)),
                                        modifier = Modifier.size(44.dp)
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
                                }
                                IconButton(
                                    onClick = {
                                        hudInteractionTick++
                                        onSeekBy(10_000L)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_forward10_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Forward10,
                                        contentDescription = "+10s",
                                        tint = PureWhite,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        hudInteractionTick++
                                        onNext()
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_next_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SkipNext,
                                        contentDescription = stringResource(R.string.player_next),
                                        tint = PureWhite,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                        }

                        @Composable
                        fun RightUtilityCluster() {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MxPillBg,
                                    border = BorderStroke(0.8.dp, MxPillBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            hudInteractionTick++
                                            onCycleAspectRatio()
                                        }
                                        .testTag("player_aspect_button")
                                ) {
                                    Text(
                                        text = aspectLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = PureWhite,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                                    )
                                }

                                // Unified Rotate + Horizontal/Portrait Fullscreen Toggle
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .combinedClickable(
                                            role = Role.Button,
                                            onClick = handleRotateTap,
                                            onLongClick = handleRotateLongPress
                                        )
                                        .testTag("player_rotate_button")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(if (isAutoRotateEnabled) extColors.accentPrimary.copy(alpha = 0.85f) else Color.Transparent)
                                            .then(
                                                if (isAutoRotateEnabled) {
                                                    Modifier.border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                                                } else Modifier
                                            )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ScreenRotation,
                                            contentDescription = stringResource(R.string.player_rotate),
                                            tint = PureWhite,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }

                                // Floating Overlay / System PiP (Long-press)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .combinedClickable(
                                            role = Role.Button,
                                            onClick = handleFloatingOverlayAction,
                                            onLongClick = handleSystemPipLongPress
                                        )
                                        .testTag("player_pip_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PictureInPictureAlt,
                                        contentDescription = stringResource(R.string.player_floating_overlay),
                                        tint = PureWhite,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }

                        if (isWideControls) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                LockControlButton()
                                TransportCluster()
                                RightUtilityCluster()
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TransportCluster()
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    LockControlButton()
                                    RightUtilityCluster()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQueueSheet && uiState.queue.size > 1) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.player_up_next),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(uiState.queue, key = { idx, v -> "${v.id}_$idx" }) { idx, item ->
                        VideoListRowCard(
                            video = item,
                            onPlay = {
                                showQueueSheet = false
                                onJumpToQueueIndex(idx)
                            },
                            onToggleFavorite = { onToggleFavoriteItem(item.id) },
                            onAddToPlaylist = { onRequestAddToPlaylist(item) }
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
private fun SlimVideoSeekBar(
    positionMs: Long,
    durationMs: Long,
    loopStartMs: Long?,
    loopEndMs: Long?,
    accentColor: Color,
    onInteraction: () -> Unit,
    onScrubChange: (Long) -> Unit,
    onScrubFinish: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val latestDuration by rememberUpdatedState(safeDuration)
    val latestOnInteraction by rememberUpdatedState(onInteraction)
    val latestOnScrubChange by rememberUpdatedState(onScrubChange)
    val latestOnScrubFinish by rememberUpdatedState(onScrubFinish)

    val actualFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val shownFraction = if (isDragging) dragFraction else actualFraction

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = shownFraction,
                    range = 0f..1f
                )
            }
            .pointerInput(safeDuration) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    isDragging = true
                    latestOnInteraction()
                    dragFraction = (down.position.x / w).coerceIn(0f, 1f)
                    latestOnScrubChange((dragFraction * latestDuration).toLong())
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) break
                        dragFraction = (change.position.x / w).coerceIn(0f, 1f)
                        latestOnScrubChange((dragFraction * latestDuration).toLong())
                        change.consume()
                    }

                    val targetMs = (dragFraction * latestDuration).toLong()
                    isDragging = false
                    latestOnScrubFinish(targetMs)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val trackHeightPx = if (isDragging) 4.dp.toPx() else 2.6.dp.toPx()
            val trackTop = (size.height - trackHeightPx) / 2f
            val centerY = size.height / 2f
            val thumbX = (shownFraction * size.width).coerceIn(0f, size.width)
            val corner = CornerRadius(trackHeightPx / 2f, trackHeightPx / 2f)

            drawRoundRect(
                color = Color.White.copy(alpha = 0.28f),
                topLeft = Offset(0f, trackTop),
                size = Size(size.width, trackHeightPx),
                cornerRadius = corner
            )

            if (thumbX > 0f) {
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(0f, trackTop),
                    size = Size(thumbX, trackHeightPx),
                    cornerRadius = corner
                )
            }

            if (loopStartMs != null) {
                val startX = ((loopStartMs.toFloat() / safeDuration) * size.width).coerceIn(0f, size.width)
                drawCircle(
                    color = Color.White,
                    radius = 3.dp.toPx(),
                    center = Offset(startX, centerY)
                )
            }
            if (loopEndMs != null) {
                val endX = ((loopEndMs.toFloat() / safeDuration) * size.width).coerceIn(0f, size.width)
                drawCircle(
                    color = Color.White,
                    radius = 3.dp.toPx(),
                    center = Offset(endX, centerY)
                )
            }

            if (isDragging) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.28f),
                    radius = 10.dp.toPx(),
                    center = Offset(thumbX, centerY)
                )
            }
            drawCircle(
                color = accentColor,
                radius = if (isDragging) 6.5.dp.toPx() else 5.dp.toPx(),
                center = Offset(thumbX, centerY)
            )
            drawCircle(
                color = PureWhite,
                radius = if (isDragging) 2.5.dp.toPx() else 2.dp.toPx(),
                center = Offset(thumbX, centerY)
            )
        }
    }
}

@Composable
private fun MxQuickIconCircle(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = if (active) accentColor.copy(alpha = 0.88f) else MxPillBg,
        border = BorderStroke(0.8.dp, if (active) Color.White.copy(alpha = 0.55f) else MxPillBorder),
        modifier = modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = PureWhite,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun MxQuickTextCircle(
    label: String,
    active: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = if (active) accentColor.copy(alpha = 0.88f) else MxPillBg,
        border = BorderStroke(0.8.dp, if (active) Color.White.copy(alpha = 0.55f) else MxPillBorder),
        modifier = modifier
            .height(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = PureWhite
            )
        }
    }
}

@Composable
private fun MxQuickAbCircle(
    badge: String?,
    active: Boolean,
    accentColor: Color,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = if (active) accentColor.copy(alpha = 0.88f) else MxPillBg,
        border = BorderStroke(0.8.dp, if (active) Color.White.copy(alpha = 0.55f) else MxPillBorder),
        modifier = modifier
            .height(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = if (badge != null) 10.dp else 8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Repeat,
                contentDescription = contentDescription,
                tint = PureWhite,
                modifier = Modifier.size(16.dp)
            )
            if (badge != null) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = PureWhite
                )
            }
        }
    }
}

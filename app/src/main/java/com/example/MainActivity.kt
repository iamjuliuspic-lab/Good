package com.example

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlin.math.roundToInt
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.MediaDestination
import com.example.data.MediaStoreScanner
import com.example.data.VideoEntity
import com.example.downloader.MediaDownloadManager
import com.example.player.PictureInPictureHelper
import com.example.security.SecureFileShareHelper
import com.example.security.UriSecurityValidator
import com.example.ui.MainViewModel
import com.example.ui.PlayerViewModel
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.ThemePickerSheet
import com.example.ui.screens.AudioPlayerScreen
import com.example.ui.screens.DownloaderScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MediaBrowserScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShareScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.FirstPlayExtendedColors
import com.example.ui.theme.FirstPlayTheme
import com.example.ui.theme.LocalFirstPlayColors
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable sealed interface AppRoute

@Serializable data object VideoRoute : AppRoute
@Serializable data object AudioRoute : AppRoute
@Serializable data object DownloadRoute : AppRoute
@Serializable data object ShareRoute : AppRoute
@Serializable data object LibraryRoute : AppRoute
@Serializable data object SettingsRoute : AppRoute
@Serializable data object PlayerRoute : AppRoute
@Serializable data object AudioPlayerRoute : AppRoute

class MainActivity : AppCompatActivity() {

    private val mainViewModel: MainViewModel by viewModels { MainViewModel.Factory }
    private val playerViewModel: PlayerViewModel by viewModels { PlayerViewModel.Factory }

    private var isInPipState by mutableStateOf(false)
    private var isOnVideoPlayerScreen by mutableStateOf(false)

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != PictureInPictureHelper.ACTION_PIP_CONTROL) return
            when (intent.getIntExtra(PictureInPictureHelper.EXTRA_CONTROL_TYPE, 0)) {
                PictureInPictureHelper.CONTROL_PREV -> playerViewModel.playPrevious()
                PictureInPictureHelper.CONTROL_PLAY_PAUSE -> playerViewModel.togglePlayPause()
                PictureInPictureHelper.CONTROL_NEXT -> playerViewModel.playNext()
            }
        }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val filter = IntentFilter(PictureInPictureHelper.ACTION_PIP_CONTROL)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(pipReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(pipReceiver, filter)
        }

        handleIncomingIntent(intent)

        setContent {
            val settings by mainViewModel.settings.collectAsStateWithLifecycle()

            LaunchedEffect(settings.isDarkMode, isOnVideoPlayerScreen) {
                val darkIcons = !settings.isDarkMode && !isOnVideoPlayerScreen
                val barStyle = if (darkIcons) {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                } else {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                }
                val navStyle = if (settings.isDarkMode || isOnVideoPlayerScreen) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = navStyle
                )
            }

            LaunchedEffect(settings.screenCaptureProtectionEnabled) {
                if (settings.screenCaptureProtectionEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            val windowSizeClass = calculateWindowSizeClass(this)
            val useRail = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact

            FirstPlayTheme(
                themeColorKey = settings.themeColorKey,
                darkTheme = settings.isDarkMode
            ) {
                FirstPlayRoot(
                    mainViewModel = mainViewModel,
                    playerViewModel = playerViewModel,
                    useNavigationRail = useRail,
                    isInPictureInPicture = isInPipState,
                    onVideoPlayerRouteActiveChanged = { active -> isOnVideoPlayerScreen = active }
                )
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipReceiver) }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val textCandidates = UriSecurityValidator.extractSharedTextCandidatesFromIntent(intent)
        val sharedUrl = textCandidates.firstNotNullOfOrNull { MediaDownloadManager.extractFirstPublicUrl(it) }
        if (sharedUrl != null) {
            mainViewModel.queueSharedDownloadUrl(sharedUrl)
            return
        }
        val safeUris = UriSecurityValidator.extractSharedMediaUrisFromIntent(this, intent)
        if (safeUris.isNotEmpty()) {
            mainViewModel.queueExternalMediaUris(safeUris)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isOnVideoPlayerScreen && playerViewModel.uiState.value.isPlaying) {
            val state = playerViewModel.uiState.value
            PictureInPictureHelper.enterPip(
                activity = this,
                videoWidth = state.videoWidth,
                videoHeight = state.videoHeight,
                isPlaying = state.isPlaying
            )
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipState = isInPictureInPictureMode
    }

    override fun onStop() {
        super.onStop()
        if (!isInPipState && isOnVideoPlayerScreen) {
            playerViewModel.handleStopIfBackgroundAudioDisabled()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FirstPlayRoot(
    mainViewModel: MainViewModel,
    playerViewModel: PlayerViewModel,
    useNavigationRail: Boolean,
    isInPictureInPicture: Boolean,
    onVideoPlayerRouteActiveChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val extColors = LocalFirstPlayColors.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    var showSplash by rememberSaveable { mutableStateOf(!isRobolectric) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showInAppFloatingOverlay by rememberSaveable { mutableStateOf(false) }

    val settings by mainViewModel.settings.collectAsStateWithLifecycle()
    val securityPosture by mainViewModel.securityPosture.collectAsStateWithLifecycle()
    val bannerDismissed by mainViewModel.securityBannerDismissed.collectAsStateWithLifecycle()
    val allVideos by mainViewModel.allVideos.collectAsStateWithLifecycle()
    val allAudioTracks by mainViewModel.allAudioTracks.collectAsStateWithLifecycle()
    val continueWatching by mainViewModel.continueWatching.collectAsStateWithLifecycle()
    val videoFolders by mainViewModel.videoFolders.collectAsStateWithLifecycle()
    val audioFolders by mainViewModel.audioFolders.collectAsStateWithLifecycle()
    val folderVideos by mainViewModel.folderVideos.collectAsStateWithLifecycle()
    val folderAudios by mainViewModel.folderAudios.collectAsStateWithLifecycle()
    val selectedVideoFolderUri by mainViewModel.selectedVideoFolderUri.collectAsStateWithLifecycle()
    val selectedAudioFolderUri by mainViewModel.selectedAudioFolderUri.collectAsStateWithLifecycle()
    val searchQuery by mainViewModel.searchQuery.collectAsStateWithLifecycle()
    val videoSearchResults by mainViewModel.videoSearchResults.collectAsStateWithLifecycle()
    val audioSearchResults by mainViewModel.audioSearchResults.collectAsStateWithLifecycle()
    val isScanning by mainViewModel.isScanning.collectAsStateWithLifecycle()
    val favorites by mainViewModel.favorites.collectAsStateWithLifecycle()
    val playlists by mainViewModel.playlists.collectAsStateWithLifecycle()
    val history by mainViewModel.history.collectAsStateWithLifecycle()
    val lastPlayedMedia by mainViewModel.lastPlayedMedia.collectAsStateWithLifecycle()

    val downloadTasks by mainViewModel.downloadTasks.collectAsStateWithLifecycle()
    val isInspectingLink by mainViewModel.isInspectingLink.collectAsStateWithLifecycle()
    val inspectionResult by mainViewModel.inspectionResult.collectAsStateWithLifecycle()
    val linkInspectError by mainViewModel.linkInspectError.collectAsStateWithLifecycle()
    val autoFilledDownloadUrl by mainViewModel.autoFilledDownloadUrl.collectAsStateWithLifecycle()
    val pendingSharedDownloadUrl by mainViewModel.pendingSharedDownloadUrl.collectAsStateWithLifecycle()
    val pendingExternalMediaUris by mainViewModel.pendingExternalMediaUris.collectAsStateWithLifecycle()
    val shareState by mainViewModel.shareState.collectAsStateWithLifecycle()

    val playerUiState by playerViewModel.uiState.collectAsStateWithLifecycle()
    val playerInstance by playerViewModel.playerInstance.collectAsStateWithLifecycle()
    val equalizerState by playerViewModel.equalizerState.collectAsStateWithLifecycle()
    val pendingIntentSender by mainViewModel.pendingIntentSender.collectAsStateWithLifecycle()
    val uiScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedMediaIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pendingCopyMoveTarget by remember { mutableStateOf<Pair<Set<Long>, Boolean>?>(null) }

    var hasVideoPermission by remember {
        mutableStateOf(MediaStoreScanner.hasVideoPermission(context))
    }
    var hasAudioPermission by remember {
        mutableStateOf(MediaStoreScanner.hasAudioPermission(context))
    }
    var permissionPromptAttempted by rememberSaveable { mutableStateOf(false) }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasVideoPermission = MediaStoreScanner.hasVideoPermission(context)
        hasAudioPermission = MediaStoreScanner.hasAudioPermission(context)
        if (hasVideoPermission || hasAudioPermission) {
            mainViewModel.scanDeviceMedia()
        }
    }

    val intentSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        mainViewModel.onMediaConfirmationResult(result.resultCode == Activity.RESULT_OK) {
            selectedMediaIds = emptySet()
        }
    }

    LaunchedEffect(pendingIntentSender) {
        val sender = pendingIntentSender?.first ?: return@LaunchedEffect
        runCatching {
            intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }.onFailure {
            mainViewModel.onMediaConfirmationResult(false)
        }
    }

    // Automatically request permission or scan device media once splash finishes
    LaunchedEffect(showSplash) {
        if (!showSplash) {
            hasVideoPermission = MediaStoreScanner.hasVideoPermission(context)
            hasAudioPermission = MediaStoreScanner.hasAudioPermission(context)
            if (hasVideoPermission || hasAudioPermission) {
                mainViewModel.scanDeviceMedia()
            } else if (!permissionPromptAttempted && !isRobolectric) {
                permissionPromptAttempted = true
                mediaPermissionLauncher.launch(MediaStoreScanner.requiredMediaPermissions())
            }
        }
    }

    // Rescan device media whenever user returns to the app (e.g., after downloading elsewhere)
    DisposableEffect(lifecycleOwner, showSplash) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !showSplash) {
                hasVideoPermission = MediaStoreScanner.hasVideoPermission(context)
                hasAudioPermission = MediaStoreScanner.hasAudioPermission(context)
                if (hasVideoPermission || hasAudioPermission) {
                    mainViewModel.scanDeviceMedia()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Real-time MediaStore ContentObserver to immediately pick up new downloads
    DisposableEffect(showSplash, hasVideoPermission, hasAudioPermission) {
        if (showSplash || isRobolectric || (!hasVideoPermission && !hasAudioPermission)) {
            onDispose { }
        } else {
            val handler = Handler(Looper.getMainLooper())
            val mediaObserver = object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) {
                    mainViewModel.scheduleDeviceRescan()
                }
            }
            val resolver = context.contentResolver
            if (hasVideoPermission) {
                runCatching {
                    resolver.registerContentObserver(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        true,
                        mediaObserver
                    )
                }
            }
            if (hasAudioPermission) {
                runCatching {
                    resolver.registerContentObserver(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        true,
                        mediaObserver
                    )
                }
            }
            onDispose {
                runCatching { resolver.unregisterContentObserver(mediaObserver) }
            }
        }
    }

    val onVideoPlayerRoute = backStackEntry?.destination?.hasRoute<PlayerRoute>() == true
    val onAudioPlayerRoute = backStackEntry?.destination?.hasRoute<AudioPlayerRoute>() == true
    val onVideoTab = backStackEntry?.destination?.hasRoute<VideoRoute>() == true
    val onAudioTab = backStackEntry?.destination?.hasRoute<AudioRoute>() == true
    val onDownloadTab = backStackEntry?.destination?.hasRoute<DownloadRoute>() == true
    val onMainTabRoute = onVideoTab || onAudioTab || onDownloadTab

    LaunchedEffect(onVideoTab, onAudioTab) {
        selectedMediaIds = emptySet()
    }

    LaunchedEffect(onVideoPlayerRoute) {
        onVideoPlayerRouteActiveChanged(onVideoPlayerRoute)
        if (onVideoPlayerRoute) {
            showInAppFloatingOverlay = false
        }
    }

    LaunchedEffect(Unit) {
        mainViewModel.uiMessages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    @Suppress("DEPRECATION")
    val rootClipboard = LocalClipboardManager.current
    val rootWindowInfo = LocalWindowInfo.current
    LaunchedEffect(rootWindowInfo.isWindowFocused, showSplash, onMainTabRoute) {
        if (!showSplash && !isRobolectric && rootWindowInfo.isWindowFocused && onMainTabRoute) {
            kotlinx.coroutines.delay(140L)
            val clipText = runCatching { rootClipboard.getText()?.text.orEmpty() }.getOrDefault("")
            val extractedUrl = MediaDownloadManager.extractFirstPublicUrl(clipText)
            val autoUrl = extractedUrl?.takeIf {
                onDownloadTab || MediaDownloadManager.isAutoClipboardMediaUrl(it)
            }
            if (autoUrl != null &&
                inspectionResult == null &&
                !isInspectingLink &&
                mainViewModel.claimAutoClipboardUrl(autoUrl)
            ) {
                if (!onDownloadTab) {
                    navController.navigate(DownloadRoute) {
                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
                mainViewModel.inspectDownloadLink(autoUrl)
            }
        }
    }

    LaunchedEffect(pendingSharedDownloadUrl, pendingExternalMediaUris) {
        if (pendingSharedDownloadUrl != null || pendingExternalMediaUris.isNotEmpty()) {
            showSplash = false
        }
    }

    if (showSplash) {
        SplashScreen(onFinished = { showSplash = false })
        return
    }

    var itemPendingPlaylist by remember { mutableStateOf<VideoEntity?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val pickFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            mainViewModel.importVideos(uris) { firstItem ->
                playerViewModel.startPlayback(listOf(firstItem), 0)
                if (firstItem.isAudio) {
                    navController.navigate(AudioPlayerRoute)
                } else {
                    navController.navigate(PlayerRoute)
                }
            }
        }
    }

    val pickFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        mainViewModel.importFolder(treeUri)
    }

    val pickSubtitleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { subUri ->
        if (subUri != null) {
            playerViewModel.loadExternalSubtitle(subUri)
        }
    }

    val addFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            mainViewModel.addMediaFilesToLibrary(uris)
        }
    }

    val copyMoveFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val pending = pendingCopyMoveTarget
        pendingCopyMoveTarget = null
        if (treeUri != null && pending != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val displayName = DocumentFile.fromTreeUri(context, treeUri)?.name ?: "Folder"
            mainViewModel.copyOrMoveSelectedMedia(
                ids = pending.first,
                destination = MediaDestination.SafTree(displayName, treeUri),
                isMove = pending.second
            ) {
                selectedMediaIds = emptySet()
            }
        }
    }

    val launchVideoPicker: () -> Unit = {
        pickFilesLauncher.launch(
            arrayOf("video/*", "video/mp4", "video/x-matroska", "video/webm", "video/avi")
        )
    }

    val launchAudioPicker: () -> Unit = {
        pickFilesLauncher.launch(
            arrayOf("audio/*", "audio/mpeg", "audio/mp4", "audio/flac", "audio/ogg")
        )
    }

    val launchAddMediaToLibrary: () -> Unit = {
        addFilesLauncher.launch(
            arrayOf("video/*", "audio/*", "application/ogg")
        )
    }

    val startPlaybackQueue: (List<VideoEntity>, Int) -> Unit = { queue, index ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && settings.backgroundAudioEnabled) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        showInAppFloatingOverlay = false
        val target = queue.getOrNull(index)
        playerViewModel.startPlayback(queue, index)
        if (target?.isAudio == true) {
            navController.navigate(AudioPlayerRoute)
        } else {
            navController.navigate(PlayerRoute)
        }
    }

    LaunchedEffect(showSplash, pendingSharedDownloadUrl) {
        if (!showSplash && pendingSharedDownloadUrl != null) {
            val sharedUrl = mainViewModel.consumePendingSharedDownloadUrl() ?: return@LaunchedEffect
            if (onVideoPlayerRoute || onAudioPlayerRoute) {
                navController.popBackStack()
            }
            navController.navigate(DownloadRoute) {
                popUpTo(VideoRoute) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
            mainViewModel.inspectDownloadLink(sharedUrl)
        }
    }

    LaunchedEffect(showSplash, pendingExternalMediaUris) {
        if (!showSplash && pendingExternalMediaUris.isNotEmpty()) {
            val uris = mainViewModel.consumePendingExternalMediaUris()
            if (uris.isNotEmpty()) {
                mainViewModel.importMediaQueue(uris) { queue ->
                    if (queue.isNotEmpty()) {
                        startPlaybackQueue(queue, 0)
                    }
                }
            }
        }
    }

    val isSensitiveRestricted = securityPosture.areSensitiveFeaturesRestricted(settings)

    // 3 Bottom Tabs: Video, Audio, Download
    val mainTabs = listOf(
        Triple(VideoRoute, R.string.tab_video, Pair(Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary)),
        Triple(AudioRoute, R.string.tab_audio, Pair(Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic)),
        Triple(DownloadRoute, R.string.tab_download, Pair(Icons.Filled.Download, Icons.Outlined.Download))
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                    .padding(
                        bottom = if (onMainTabRoute && !useNavigationRail) 88.dp else 0.dp
                    )
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (onMainTabRoute && useNavigationRail) {
                Surface(
                    color = extColors.headerContainer,
                    border = BorderStroke(1.dp, extColors.borderSubtle),
                    modifier = Modifier.width(84.dp)
                ) {
                    NavigationRail(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        header = {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = extColors.cardSurface,
                                border = BorderStroke(
                                    1.2.dp,
                                    Brush.linearGradient(
                                        listOf(extColors.accentPrimary.copy(alpha = 0.65f), extColors.accentSecondary.copy(alpha = 0.45f))
                                    )
                                ),
                                modifier = Modifier
                                    .padding(top = 12.dp, bottom = 14.dp)
                                    .size(42.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_icon_fg),
                                    contentDescription = stringResource(R.string.app_name),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    ) {
                        mainTabs.forEach { (route, labelRes, icons) ->
                            val selected = backStackEntry?.destination?.hasRoute(route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(route) {
                                        popUpTo(VideoRoute) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = stringResource(labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(labelRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = extColors.accentPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = extColors.accentPrimary.copy(alpha = 0.14f)
                                ),
                                modifier = Modifier.testTag("nav_${labelRes}")
                            )
                        }
                    }
                }
            }

            var rootContainerSize by remember { mutableStateOf(IntSize.Zero) }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .onSizeChanged { rootContainerSize = it }
            ) {

            NavHost(
                navController = navController,
                startDestination = VideoRoute,
                modifier = Modifier.fillMaxSize()
            ) {
                composable<VideoRoute> {
                    MediaBrowserScreen(
                        isAudioTab = false,
                        allMediaItems = allVideos,
                        continueWatching = continueWatching,
                        folders = videoFolders,
                        folderMediaItems = folderVideos,
                        selectedFolderUri = selectedVideoFolderUri,
                        searchQuery = searchQuery,
                        searchResults = videoSearchResults,
                        hasMediaPermission = hasVideoPermission,
                        isScanning = isScanning,
                        settings = settings,
                        securityPosture = securityPosture,
                        securityBannerDismissed = bannerDismissed,
                        onSearchQueryChange = mainViewModel::setSearchQuery,
                        onSelectFolder = mainViewModel::selectVideoFolder,
                        onToggleShowFolders = mainViewModel::updateShowFoldersView,
                        onToggleGridLayout = mainViewModel::updateGridLayout,
                        onChangeSort = mainViewModel::updateSorting,
                        onRequestMediaPermission = {
                            mediaPermissionLauncher.launch(MediaStoreScanner.requiredMediaPermissions())
                        },
                        onRescanMedia = mainViewModel::scanDeviceMedia,
                        onPickFiles = launchVideoPicker,
                        onAddFolder = { pickFolderLauncher.launch(null) },
                        onPlayQueue = startPlaybackQueue,
                        onToggleFavorite = mainViewModel::toggleFavorite,
                        onRequestAddToPlaylist = { itemPendingPlaylist = it },
                        onOpenThemes = { showThemeSheet = true },
                        onOpenLibrary = { navController.navigate(LibraryRoute) },
                        onOpenShare = { navController.navigate(ShareRoute) },
                        onOpenSettings = { navController.navigate(SettingsRoute) },
                        onDismissSecurityBanner = mainViewModel::dismissSecurityBanner,
                        selectedIds = selectedMediaIds,
                        onSelectionChange = { selectedMediaIds = it },
                        standardDestinations = mainViewModel.standardDestinations(isAudioTab = false),
                        onDeleteSelected = { ids, mode ->
                            mainViewModel.deleteSelectedMedia(ids, mode) { selectedMediaIds = emptySet() }
                        },
                        onRenameSelected = { id, newName ->
                            mainViewModel.renameMediaItem(id, newName) { selectedMediaIds = emptySet() }
                        },
                        onCopyOrMoveSelected = { ids, dest, isMove ->
                            mainViewModel.copyOrMoveSelectedMedia(ids, dest, isMove) {
                                selectedMediaIds = emptySet()
                            }
                        },
                        onPickCustomCopyMoveFolder = { ids, isMove ->
                            pendingCopyMoveTarget = ids to isMove
                            copyMoveFolderLauncher.launch(null)
                        },
                        onAddFilesToLibrary = launchAddMediaToLibrary,
                        onShareToWifi = { items ->
                            selectedMediaIds = emptySet()
                            mainViewModel.queueShareFilesFromMedia(items)
                            navController.navigate(ShareRoute)
                        },
                        onShareToOtherApps = { items ->
                            val uris = items.mapNotNull { runCatching { Uri.parse(it.uriString) }.getOrNull() }
                            val intent = SecureFileShareHelper.buildSafeMediaShareIntent(context, uris)
                            if (intent == null) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.share_empty_selection_error),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                selectedMediaIds = emptySet()
                                context.startActivity(
                                    Intent.createChooser(intent, context.getString(R.string.action_share))
                                )
                            }
                        }
                    )
                }

                composable<AudioRoute> {
                    MediaBrowserScreen(
                        isAudioTab = true,
                        allMediaItems = allAudioTracks,
                        continueWatching = emptyList(),
                        folders = audioFolders,
                        folderMediaItems = folderAudios,
                        selectedFolderUri = selectedAudioFolderUri,
                        searchQuery = searchQuery,
                        searchResults = audioSearchResults,
                        hasMediaPermission = hasAudioPermission,
                        isScanning = isScanning,
                        settings = settings,
                        securityPosture = securityPosture,
                        securityBannerDismissed = bannerDismissed,
                        onSearchQueryChange = mainViewModel::setSearchQuery,
                        onSelectFolder = mainViewModel::selectAudioFolder,
                        onToggleShowFolders = mainViewModel::updateShowFoldersView,
                        onToggleGridLayout = mainViewModel::updateGridLayout,
                        onChangeSort = mainViewModel::updateSorting,
                        onRequestMediaPermission = {
                            mediaPermissionLauncher.launch(MediaStoreScanner.requiredMediaPermissions())
                        },
                        onRescanMedia = mainViewModel::scanDeviceMedia,
                        onPickFiles = launchAudioPicker,
                        onAddFolder = { pickFolderLauncher.launch(null) },
                        onPlayQueue = startPlaybackQueue,
                        onToggleFavorite = mainViewModel::toggleFavorite,
                        onRequestAddToPlaylist = { itemPendingPlaylist = it },
                        onOpenThemes = { showThemeSheet = true },
                        onOpenLibrary = { navController.navigate(LibraryRoute) },
                        onOpenShare = { navController.navigate(ShareRoute) },
                        onOpenSettings = { navController.navigate(SettingsRoute) },
                        onDismissSecurityBanner = mainViewModel::dismissSecurityBanner,
                        selectedIds = selectedMediaIds,
                        onSelectionChange = { selectedMediaIds = it },
                        standardDestinations = mainViewModel.standardDestinations(isAudioTab = true),
                        onDeleteSelected = { ids, mode ->
                            mainViewModel.deleteSelectedMedia(ids, mode) { selectedMediaIds = emptySet() }
                        },
                        onRenameSelected = { id, newName ->
                            mainViewModel.renameMediaItem(id, newName) { selectedMediaIds = emptySet() }
                        },
                        onCopyOrMoveSelected = { ids, dest, isMove ->
                            mainViewModel.copyOrMoveSelectedMedia(ids, dest, isMove) {
                                selectedMediaIds = emptySet()
                            }
                        },
                        onPickCustomCopyMoveFolder = { ids, isMove ->
                            pendingCopyMoveTarget = ids to isMove
                            copyMoveFolderLauncher.launch(null)
                        },
                        onAddFilesToLibrary = launchAddMediaToLibrary,
                        onShareToWifi = { items ->
                            selectedMediaIds = emptySet()
                            mainViewModel.queueShareFilesFromMedia(items)
                            navController.navigate(ShareRoute)
                        },
                        onShareToOtherApps = { items ->
                            val uris = items.mapNotNull { runCatching { Uri.parse(it.uriString) }.getOrNull() }
                            val intent = SecureFileShareHelper.buildSafeMediaShareIntent(context, uris)
                            if (intent == null) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.share_empty_selection_error),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                selectedMediaIds = emptySet()
                                context.startActivity(
                                    Intent.createChooser(intent, context.getString(R.string.action_share))
                                )
                            }
                        }
                    )
                }

                composable<DownloadRoute> {
                    DownloaderScreen(
                        downloads = downloadTasks,
                        isInspecting = isInspectingLink,
                        inspectionResult = inspectionResult,
                        inspectError = linkInspectError,
                        autoFilledUrl = autoFilledDownloadUrl,
                        onInspectLink = mainViewModel::inspectDownloadLink,
                        onDismissInspection = mainViewModel::dismissInspectionSheet,
                        onStartDownload = mainViewModel::startMediaDownload,
                        onCancelDownload = mainViewModel::cancelDownload,
                        onRetryDownload = mainViewModel::retryDownload,
                        onRemoveDownload = mainViewModel::removeDownload,
                        onPlayDownloaded = { uriString ->
                            mainViewModel.openDownloadedMedia(uriString) { item ->
                                startPlaybackQueue(listOf(item), 0)
                            }
                        },
                        onResolveDetectedStreams = mainViewModel::resolveDetectedWebStreams,
                        onClearInspectError = mainViewModel::clearLinkInspectError,
                        onShareDownloaded = { task ->
                            val uri = task.savedUriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
                            val intent = uri?.let { SecureFileShareHelper.buildSafeMediaShareIntent(context, listOf(it)) }
                            if (intent == null) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.share_empty_selection_error),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                context.startActivity(
                                    Intent.createChooser(intent, context.getString(R.string.action_share))
                                )
                            }
                        }
                    )
                }

                composable<ShareRoute> {
                    ShareScreen(
                        shareState = shareState,
                        allVideos = allVideos,
                        allAudios = allAudioTracks,
                        onBack = { navController.popBackStack() },
                        onAddFiles = mainViewModel::addShareFiles,
                        onRemoveFile = mainViewModel::removeShareFile,
                        onClearFiles = mainViewModel::clearShareFiles,
                        onSelectHostIp = mainViewModel::selectShareHostIp,
                        onStartHosting = mainViewModel::startShareHosting,
                        onStartWebReceivePortal = mainViewModel::startWebReceivePortal,
                        onStopHosting = mainViewModel::stopShareHosting,
                        onStartDiscovery = mainViewModel::startPeerDiscovery,
                        onRefreshDiscovery = mainViewModel::refreshPeerDiscovery,
                        onStopDiscovery = mainViewModel::stopPeerDiscovery,
                        onCancelTransfer = mainViewModel::cancelShareTransfer,
                        onReceiveQrPayload = mainViewModel::receiveFromQr,
                        onReceiveManualPeer = mainViewModel::receiveFromManualPeer,
                        onPlayMediaUri = { uriString ->
                            mainViewModel.openDownloadedMedia(uriString) { item ->
                                startPlaybackQueue(listOf(item), 0)
                            }
                        },
                        onRemoveReceivedFile = mainViewModel::removeReceivedShareFile,
                        onClearReceivedFiles = mainViewModel::clearReceivedShareFiles
                    )
                }

                composable<LibraryRoute> {
                    LibraryScreen(
                        favorites = favorites,
                        playlists = playlists,
                        history = history,
                        isSensitiveRestricted = isSensitiveRestricted,
                        onBack = { navController.popBackStack() },
                        onPlayQueue = startPlaybackQueue,
                        onToggleFavorite = mainViewModel::toggleFavorite,
                        onRequestAddToPlaylist = { itemPendingPlaylist = it },
                        onCreatePlaylist = mainViewModel::createPlaylist,
                        onDeletePlaylist = mainViewModel::deletePlaylist,
                        onRemoveFromPlaylist = mainViewModel::removeVideoFromPlaylist,
                        onSharePlaylist = { playlistWithVideos ->
                            if (isSensitiveRestricted) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.security_restricted_toast),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                val shareIntent = SecureFileShareHelper.sharePlaylistSummary(
                                    context = context,
                                    playlistName = playlistWithVideos.playlist.name,
                                    videoTitles = playlistWithVideos.videos.map { it.title }
                                )
                                context.startActivity(
                                    Intent.createChooser(
                                        shareIntent,
                                        context.getString(R.string.action_share_playlist)
                                    )
                                )
                            }
                        },
                        onClearHistory = mainViewModel::clearHistory
                    )
                }

                composable<SettingsRoute> {
                    SettingsScreen(
                        settings = settings,
                        securityPosture = securityPosture,
                        isSensitiveRestricted = isSensitiveRestricted,
                        onBack = { navController.popBackStack() },
                        onOpenThemes = { showThemeSheet = true },
                        onToggleDarkMode = mainViewModel::updateDarkMode,
                        onSelectLanguage = mainViewModel::updateLanguage,
                        onSaveProfileId = mainViewModel::updateLocalProfileId,
                        onSelectDefaultSpeed = mainViewModel::updateDefaultSpeed,
                        onSelectDefaultAspect = mainViewModel::updateDefaultAspectRatio,
                        onToggleBackgroundAudio = mainViewModel::updateBackgroundAudio,
                        onToggleAutoPlayNext = mainViewModel::updateAutoPlayNext,
                        onToggleFlagSecure = mainViewModel::updateFlagSecure,
                        onToggleRootRestrict = mainViewModel::updateRootRestrict,
                        onToggleStrictEnvLock = mainViewModel::updateStrictEnvironmentLock
                    )
                }

                composable<PlayerRoute> {
                    val speeds = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
                    PlayerScreen(
                        player = playerInstance,
                        uiState = playerUiState,
                        settings = settings,
                        eqState = equalizerState,
                        isInPictureInPicture = isInPictureInPicture,
                        onBack = {
                            playerViewModel.handleStopIfBackgroundAudioDisabled()
                            navController.popBackStack()
                        },
                        onTogglePlayPause = playerViewModel::togglePlayPause,
                        onPrevious = playerViewModel::playPrevious,
                        onNext = playerViewModel::playNext,
                        onJumpToQueueIndex = playerViewModel::jumpToQueueIndex,
                        onSeekTo = playerViewModel::seekTo,
                        onSeekBy = playerViewModel::seekBy,
                        onCycleSpeed = {
                            val idx = speeds.indexOfFirst { it == playerUiState.playbackSpeed }
                            val next = speeds[(idx + 1) % speeds.size]
                            playerViewModel.setPlaybackSpeed(next)
                        },
                        onSetSpeed = playerViewModel::setPlaybackSpeed,
                        onCycleAspectRatio = playerViewModel::cycleAspectRatio,
                        onToggleKidsLock = playerViewModel::toggleKidsLock,
                        onToggleAbLoop = playerViewModel::toggleAbLoopStep,
                        onPickSubtitleFile = {
                            pickSubtitleLauncher.launch(
                                arrayOf("application/x-subrip", "text/vtt", "text/plain", "*/*")
                            )
                        },
                        onAdjustSubtitleOffset = playerViewModel::adjustSubtitleOffset,
                        onResetSubtitleOffset = playerViewModel::resetSubtitleOffset,
                        onSetSubtitleFontSize = playerViewModel::setSubtitleFontSize,
                        onSetSubtitleColor = playerViewModel::setSubtitleColor,
                        onSetSubtitleBgOpacity = playerViewModel::setSubtitleBgOpacity,
                        onSetSubtitleBottomOffsetDp = playerViewModel::setSubtitleBottomOffsetDp,
                        onToggleBackgroundAudio = playerViewModel::toggleBackgroundAudio,
                        onSelectEmbeddedTrack = playerViewModel::selectEmbeddedTrack,
                        onToggleEqualizer = playerViewModel::setEqualizerEnabled,
                        onSelectEqPreset = playerViewModel::selectEqualizerPreset,
                        onSetEqBand = playerViewModel::setEqualizerBandLevel,
                        onToggleVoiceOver = playerViewModel::setVoiceOverEnabled,
                        onSelectVoiceOverLanguage = playerViewModel::setVoiceOverLanguage,
                        onSelectVoiceOverProvider = playerViewModel::setVoiceOverProvider,
                        onSelectVoiceOverVoice = playerViewModel::setVoiceOverVoiceName,
                        onSetVoiceOverOrigVol = playerViewModel::setVoiceOverOriginalVolumePct,
                        onSetVoiceOverTransVol = playerViewModel::setVoiceOverTranslationVolumePct,
                        onSetVoiceOverRate = playerViewModel::setVoiceOverSpeechRate,
                        onTestVoiceOver = playerViewModel::testVoiceOverSample,
                        onConfirmOnlineTranslation = playerViewModel::confirmOnlineTranslationConsent,
                        onDismissOnlineTranslation = playerViewModel::dismissOnlineTranslationConsent,
                        onEnterFloatingOverlay = {
                            showInAppFloatingOverlay = true
                            navController.popBackStack()
                        },
                        onToggleFavoriteItem = { id ->
                            mainViewModel.toggleFavorite(id)
                            playerViewModel.refreshVideoMetadata(id)
                        },
                        onRequestAddToPlaylist = { itemPendingPlaylist = it }
                    )
                }

                composable<AudioPlayerRoute> {
                    val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                    AudioPlayerScreen(
                        uiState = playerUiState,
                        settings = settings,
                        eqState = equalizerState,
                        onBack = { navController.popBackStack() },
                        onTogglePlayPause = playerViewModel::togglePlayPause,
                        onPrevious = playerViewModel::playPrevious,
                        onNext = playerViewModel::playNext,
                        onSeekTo = playerViewModel::seekTo,
                        onToggleShuffle = playerViewModel::toggleShuffle,
                        onCycleRepeat = playerViewModel::cycleRepeatMode,
                        onCycleSpeed = {
                            val idx = speeds.indexOfFirst { it == playerUiState.playbackSpeed }
                            val next = speeds[(idx + 1) % speeds.size]
                            playerViewModel.setPlaybackSpeed(next)
                        },
                        onToggleAbLoop = playerViewModel::toggleAbLoopStep,
                        onToggleFavorite = playerViewModel::toggleFavoriteCurrent,
                        onRequestAddToPlaylist = { itemPendingPlaylist = it },
                        onSaveLyrics = playerViewModel::saveLyricsForCurrent,
                        onJumpToQueueIndex = playerViewModel::jumpToQueueIndex,
                        onToggleEqualizer = playerViewModel::setEqualizerEnabled,
                        onSelectEqPreset = playerViewModel::selectEqualizerPreset,
                        onSetEqBand = playerViewModel::setEqualizerBandLevel,
                        onShareCurrent = { track ->
                            val uri = runCatching { Uri.parse(track.uriString) }.getOrNull()
                            val intent = uri?.let { SecureFileShareHelper.buildSafeMediaShareIntent(context, listOf(it)) }
                            if (intent == null) {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.share_empty_selection_error),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                context.startActivity(
                                    Intent.createChooser(intent, context.getString(R.string.action_share))
                                )
                            }
                        }
                    )
                }
            }

            // MX Player-style Circular Floating Resume Button with FirstPlay Logo (Video & Audio Tabs)
            if ((onVideoTab || onAudioTab) && selectedMediaIds.isEmpty()) {
                Surface(
                    shape = CircleShape,
                    color = extColors.cardSurface,
                    shadowElevation = if (extColors.isDark) 0.dp else 14.dp,
                    border = BorderStroke(
                        1.8.dp,
                        Brush.linearGradient(
                            listOf(extColors.accentPrimary, extColors.accentSecondary)
                        )
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                        .padding(
                            end = 18.dp,
                            bottom = if (useNavigationRail) 20.dp else 94.dp
                        )
                        .size(58.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) {
                            val target = lastPlayedMedia
                                ?: if (onAudioTab) allAudioTracks.firstOrNull() ?: allVideos.firstOrNull()
                                else allVideos.firstOrNull() ?: allAudioTracks.firstOrNull()
                            if (target != null) {
                                startPlaybackQueue(listOf(target), 0)
                            } else {
                                uiScope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.no_media_to_resume))
                                }
                            }
                        }
                        .testTag("mx_resume_fab")
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_icon_fg),
                        contentDescription = stringResource(R.string.resume_last_played_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }
            }

            // iOS-Style Frosted Translucent Floating Bottom Navigation Bar
            if (onMainTabRoute && !useNavigationRail && selectedMediaIds.isEmpty()) {
                FrostedGlassBottomBar(
                    tabs = mainTabs,
                    isRouteSelected = { route ->
                        backStackEntry?.destination?.hasRoute(route::class) == true
                    },
                    onSelectRoute = { route ->
                        navController.navigate(route) {
                            popUpTo(VideoRoute) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    extColors = extColors,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                )
            }

            // Draggable In-App Floating Video Overlay Window (stays inside FirstPlay across tabs & folders)
            val activeOverlayPlayer = playerInstance
            if (showInAppFloatingOverlay && !onVideoPlayerRoute && !onAudioPlayerRoute && !isInPictureInPicture && activeOverlayPlayer != null) {
                FloatingOverlayVideoWindow(
                    player = activeOverlayPlayer,
                    isPlaying = playerUiState.isPlaying,
                    extColors = extColors,
                    parentSize = rootContainerSize,
                    bottomAnchorDp = if (useNavigationRail) 20f else 96f,
                    onTogglePlayPause = playerViewModel::togglePlayPause,
                    onExpand = {
                        showInAppFloatingOverlay = false
                        navController.navigate(PlayerRoute) {
                            launchSingleTop = true
                        }
                    },
                    onClose = {
                        showInAppFloatingOverlay = false
                        playerViewModel.handleStopIfBackgroundAudioDisabled()
                    },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
                        .padding(start = 16.dp, bottom = if (useNavigationRail) 20.dp else 96.dp)
                )
            }
            }
        }
    }

    if (showThemeSheet) {
        ThemePickerSheet(
            currentColorKey = settings.themeColorKey,
            isDarkMode = settings.isDarkMode,
            onSelectColorKey = mainViewModel::updateThemeColorKey,
            onToggleDarkMode = mainViewModel::updateDarkMode,
            onDismiss = { showThemeSheet = false }
        )
    }

    itemPendingPlaylist?.let { video ->
        AddToPlaylistDialog(
            playlists = playlists,
            onSelectPlaylist = { playlistId ->
                mainViewModel.addVideoToPlaylist(playlistId, video.id)
            },
            onCreateAndAdd = { newPlaylistName ->
                mainViewModel.createPlaylistAndAddVideo(newPlaylistName, video.id)
            },
            onDismiss = { itemPendingPlaylist = null }
        )
    }
}

@Composable
private fun FrostedGlassBottomBar(
    tabs: List<Triple<AppRoute, Int, Pair<ImageVector, ImageVector>>>,
    isRouteSelected: (AppRoute) -> Boolean,
    onSelectRoute: (AppRoute) -> Unit,
    extColors: FirstPlayExtendedColors,
    modifier: Modifier = Modifier
) {
    val specularBrush = Brush.verticalGradient(
        colors = listOf(
            extColors.glassSurface.copy(alpha = if (extColors.isDark) 0.92f else 0.96f),
            extColors.glassSurface.copy(alpha = if (extColors.isDark) 0.80f else 0.86f)
        )
    )
    val glassBorderBrush = Brush.linearGradient(
        colors = listOf(
            extColors.glassBorderTop.copy(alpha = if (extColors.isDark) 0.36f else 1f),
            extColors.accentPrimary.copy(alpha = 0.25f),
            extColors.accentSecondary.copy(alpha = 0.25f)
        )
    )
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = extColors.glassSurface,
        shadowElevation = if (extColors.isDark) 0.dp else 16.dp,
        border = BorderStroke(1.2.dp, glassBorderBrush),
        modifier = modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .background(specularBrush)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { (route, labelRes, icons) ->
                val selected = isRouteSelected(route)
                val pillModifier = if (selected) {
                    Modifier.background(
                        Brush.horizontalGradient(
                            listOf(extColors.accentPrimary, extColors.accentSecondary)
                        )
                    )
                } else {
                    Modifier
                }
                val contentTint = if (selected) {
                    androidx.compose.ui.graphics.Color.White
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .then(pillModifier)
                        .clickable(role = Role.Tab) { onSelectRoute(route) }
                        .padding(vertical = 7.dp, horizontal = 8.dp)
                        .testTag("nav_${labelRes}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (selected) icons.first else icons.second,
                        contentDescription = stringResource(labelRes),
                        tint = contentTint,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = contentTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingOverlayVideoWindow(
    player: Player,
    isPlaying: Boolean,
    extColors: FirstPlayExtendedColors,
    parentSize: IntSize,
    bottomAnchorDp: Float,
    onTogglePlayPause: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var overlaySize by remember { mutableStateOf(IntSize.Zero) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val edgeMarginPx = with(density) { 16.dp.toPx() }
    val bottomAnchorPx = with(density) { bottomAnchorDp.dp.toPx() }
    val minX = -edgeMarginPx * 0.5f
    val maxX = if (parentSize.width > overlaySize.width && overlaySize.width > 0) {
        (parentSize.width - overlaySize.width - edgeMarginPx * 1.5f).coerceAtLeast(0f)
    } else 400f
    val minY = if (parentSize.height > overlaySize.height && overlaySize.height > 0) {
        -(parentSize.height - overlaySize.height - bottomAnchorPx - edgeMarginPx).coerceAtLeast(0f)
    } else -600f
    val maxY = (bottomAnchorPx - edgeMarginPx).coerceAtLeast(0f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.Black,
        shadowElevation = 14.dp,
        border = BorderStroke(1.5.dp, extColors.accentPrimary),
        modifier = modifier
            .offset {
                IntOffset(
                    offsetX.coerceIn(minX, maxX).roundToInt(),
                    offsetY.coerceIn(minY, maxY).roundToInt()
                )
            }
            .width(204.dp)
            .aspectRatio(16f / 9f)
            .onSizeChanged { overlaySize = it }
            .pointerInput(minX, maxX, minY, maxY) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    offsetX = (offsetX + dragAmount.x).coerceIn(minX, maxX)
                    offsetY = (offsetY + dragAmount.y).coerceIn(minY, maxY)
                }
            }
            .testTag("floating_overlay_player")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        isClickable = false
                        isFocusable = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    }
                },
                update = { pv -> pv.player = player },
                modifier = Modifier.fillMaxSize()
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.62f)),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onTogglePlayPause) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(if (isPlaying) R.string.action_pause else R.string.action_play),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onExpand) {
                    Icon(
                        imageVector = Icons.Filled.OpenInFull,
                        contentDescription = stringResource(R.string.player_expand_overlay),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.player_close_overlay),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

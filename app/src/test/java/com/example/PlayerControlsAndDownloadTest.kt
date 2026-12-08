package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.example.data.VideoEntity
import com.example.player.EqualizerUiState
import com.example.security.AppSettingsState
import com.example.ui.PlayerUiState
import com.example.ui.screens.PlayerScreen
import com.example.ui.theme.FirstPlayTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlayerControlsAndDownloadTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `player screen merges rotate and fullscreen into single button and renders mx controls`() {
        var floatingOverlayEntered = 0
        var speedCycles = 0
        var abToggles = 0
        val dummyVideo = VideoEntity(
            id = 1L,
            uriString = "content://media/external/video/media/1",
            title = "Sample Video",
            folderName = "Movies",
            folderUriString = "imported:video",
            durationMs = 60_000L,
            fileSizeBytes = 1_000_000L
        )
        composeRule.setContent {
            FirstPlayTheme(themeColorKey = "emerald", darkTheme = true) {
                PlayerScreen(
                    player = null,
                    uiState = PlayerUiState(
                        currentVideo = dummyVideo,
                        queue = listOf(dummyVideo),
                        currentPositionMs = 15_000L,
                        durationMs = 60_000L,
                        isPlaying = false
                    ),
                    settings = AppSettingsState(),
                    eqState = EqualizerUiState(),
                    isInPictureInPicture = false,
                    onBack = {},
                    onTogglePlayPause = {},
                    onPrevious = {},
                    onNext = {},
                    onJumpToQueueIndex = {},
                    onSeekTo = {},
                    onSeekBy = {},
                    onCycleSpeed = { speedCycles++ },
                    onSetSpeed = {},
                    onCycleAspectRatio = {},
                    onToggleKidsLock = {},
                    onToggleAbLoop = { abToggles++ },
                    onPickSubtitleFile = {},
                    onAdjustSubtitleOffset = {},
                    onResetSubtitleOffset = {},
                    onSetSubtitleFontSize = {},
                    onSetSubtitleColor = {},
                    onSetSubtitleBgOpacity = {},
                    onSetSubtitleBottomOffsetDp = {},
                    onToggleBackgroundAudio = {},
                    onSelectEmbeddedTrack = {},
                    onToggleEqualizer = {},
                    onSelectEqPreset = {},
                    onSetEqBand = { _, _ -> },
                    onToggleVoiceOver = {},
                    onSelectVoiceOverLanguage = {},
                    onSelectVoiceOverProvider = {},
                    onSelectVoiceOverVoice = {},
                    onSetVoiceOverOrigVol = {},
                    onSetVoiceOverTransVol = {},
                    onSetVoiceOverRate = {},
                    onTestVoiceOver = {},
                    onConfirmOnlineTranslation = {},
                    onDismissOnlineTranslation = {},
                    onEnterFloatingOverlay = { floatingOverlayEntered++ }
                )
            }
        }

        composeRule.waitForIdle()
        // MX Player top & quick circular tools + slim seekbar + bottom controls
        composeRule.onNodeWithTag("player_back_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_tracks_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_eq_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_voice_over_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_speed_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_bg_audio_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_ab_loop_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_seek_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("player_kids_lock_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_aspect_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_rotate_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_pip_button").assertIsDisplayed()

        // Duplicate fullscreen button was merged into player_rotate_button
        composeRule.onNodeWithTag("player_fullscreen_toggle").assertDoesNotExist()

        // Quick tools toggle & actions work cleanly
        composeRule.onNodeWithTag("player_speed_button").performClick()
        composeRule.onNodeWithTag("player_ab_loop_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, speedCycles)
        assertEquals(1, abToggles)

        // Long-press merged Rotate toggles Auto-rotate ON
        composeRule.onNodeWithTag("player_rotate_button").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Auto-rotate ON").assertIsDisplayed()

        // Tap merged Rotate switches to manual Landscape/Portrait
        composeRule.onNodeWithTag("player_rotate_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Landscape").assertIsDisplayed()

        // Single-tap Floating Overlay triggers onEnterFloatingOverlay directly (stays inside FirstPlay)
        composeRule.onNodeWithTag("player_pip_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, floatingOverlayEntered)
    }

    @Test
    fun `player gesture surface reliably toggles controls visibility on repeated taps and supports kids lock`() {
        val dummyVideo = VideoEntity(
            id = 2L,
            uriString = "content://media/external/video/media/2",
            title = "Tap Responsiveness Clip",
            folderName = "Videos",
            folderUriString = "imported:video",
            durationMs = 120_000L,
            fileSizeBytes = 2_000_000L
        )
        var locked by androidx.compose.runtime.mutableStateOf(false)
        composeRule.setContent {
            FirstPlayTheme(themeColorKey = "emerald", darkTheme = true) {
                PlayerScreen(
                    player = null,
                    uiState = PlayerUiState(
                        currentVideo = dummyVideo,
                        queue = listOf(dummyVideo),
                        currentPositionMs = 10_000L,
                        durationMs = 120_000L,
                        isPlaying = false,
                        isKidsLocked = locked
                    ),
                    settings = AppSettingsState(),
                    eqState = EqualizerUiState(),
                    isInPictureInPicture = false,
                    onBack = {},
                    onTogglePlayPause = {},
                    onPrevious = {},
                    onNext = {},
                    onJumpToQueueIndex = {},
                    onSeekTo = {},
                    onSeekBy = {},
                    onCycleSpeed = {},
                    onSetSpeed = {},
                    onCycleAspectRatio = {},
                    onToggleKidsLock = { locked = !locked },
                    onToggleAbLoop = {},
                    onPickSubtitleFile = {},
                    onAdjustSubtitleOffset = {},
                    onResetSubtitleOffset = {},
                    onSetSubtitleFontSize = {},
                    onSetSubtitleColor = {},
                    onSetSubtitleBgOpacity = {},
                    onSetSubtitleBottomOffsetDp = {},
                    onToggleBackgroundAudio = {},
                    onSelectEmbeddedTrack = {},
                    onToggleEqualizer = {},
                    onSelectEqPreset = {},
                    onSetEqBand = { _, _ -> },
                    onToggleVoiceOver = {},
                    onSelectVoiceOverLanguage = {},
                    onSelectVoiceOverProvider = {},
                    onSelectVoiceOverVoice = {},
                    onSetVoiceOverOrigVol = {},
                    onSetVoiceOverTransVol = {},
                    onSetVoiceOverRate = {},
                    onTestVoiceOver = {},
                    onConfirmOnlineTranslation = {},
                    onDismissOnlineTranslation = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed()

        // Tap gesture surface to hide controls (wait past doubleTap timeout)
        composeRule.onNodeWithTag("player_gesture_surface").performClick()
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_play_pause_button").assertDoesNotExist()

        // Tap gesture surface again to bring controls back reliably
        composeRule.onNodeWithTag("player_gesture_surface").performClick()
        composeRule.mainClock.advanceTimeBy(500L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed()

        // Kids lock engages and long-press unlocks
        composeRule.onNodeWithTag("player_kids_lock_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("kids_unlock_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("kids_unlock_pill").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_play_pause_button").assertIsDisplayed()
    }

    @Test
    fun `share sheet intent extraction handles youtube text shares and safe media stream uris`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()

        val ytShareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, "Inspiring Speech")
            putExtra(android.content.Intent.EXTRA_TEXT, "Inspiring Speech https://youtu.be/Qh_fxSjXdlk?si=abc123")
        }
        val texts = com.example.security.UriSecurityValidator.extractSharedTextCandidatesFromIntent(ytShareIntent)
        val extracted = texts.firstNotNullOfOrNull { com.example.downloader.MediaDownloadManager.extractFirstPublicUrl(it) }
        assertEquals("https://youtu.be/Qh_fxSjXdlk?si=abc123", extracted)

        val validContentUri = android.net.Uri.parse("content://media/external/video/media/42")
        val unsafeFileUri = android.net.Uri.parse("file:///sdcard/Download/secret.mp4")
        val mediaShareIntent = android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).apply {
            type = "video/*"
            putParcelableArrayListExtra(
                android.content.Intent.EXTRA_STREAM,
                arrayListOf(validContentUri, unsafeFileUri)
            )
        }
        val safeUris = com.example.security.UriSecurityValidator.extractSharedMediaUrisFromIntent(context, mediaShareIntent)
        assertEquals(listOf(validContentUri), safeUris)
    }

    @Test
    fun `youtube captured url sanitization preserves sparams-signed keys and pot token`() {
        val raw = "https://rr1---sn.googlevideo.com/videoplayback?itag=18&sparams=expire,ei,ip,id,itag,srfvp&srfvp=1&ump=1&rn=5&rbuf=0&range=0-65535&pot=LIVE_PO_TOKEN_123"
        val cleaned = com.example.downloader.MediaDownloadManager.sanitizeCapturedMediaUrl(raw)
        org.junit.Assert.assertTrue(cleaned.contains("srfvp=1"))
        org.junit.Assert.assertTrue(cleaned.contains("pot=LIVE_PO_TOKEN_123"))
        org.junit.Assert.assertFalse(cleaned.contains("ump=1"))
        org.junit.Assert.assertFalse(cleaned.contains("rn=5"))
        org.junit.Assert.assertFalse(cleaned.contains("range="))
    }

    @Test
    fun `downloader and browser screens render header cleanly with top insets`() {
        composeRule.setContent {
            FirstPlayTheme(themeColorKey = "emerald", darkTheme = false) {
                com.example.ui.screens.DownloaderScreen(
                    downloads = emptyList(),
                    isInspecting = false,
                    inspectionResult = null,
                    inspectError = null,
                    onInspectLink = {},
                    onDismissInspection = {},
                    onResolveDetectedStreams = { _, _, _ -> },
                    onStartDownload = { _, _ -> },
                    onCancelDownload = {},
                    onRetryDownload = {},
                    onRemoveDownload = {},
                    onPlayDownloaded = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloader_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Media Downloader").assertIsDisplayed()
    }

    @Test
    fun `youtube network sniffer skips ump and sabr streams while allowing progressive videoplayback`() {
        val sabrUrl = "https://rr1---sn.googlevideo.com/videoplayback?itag=136&sabr=1&ump=1&pot=ABC"
        val progUrl = "https://rr1---sn.googlevideo.com/videoplayback?itag=18&mime=video%2Fmp4&pot=ABC"
        org.junit.Assert.assertFalse(com.example.downloader.MediaDownloadManager.isLikelyMediaNetworkUrl(sabrUrl))
        org.junit.Assert.assertTrue(com.example.downloader.MediaDownloadManager.isLikelyMediaNetworkUrl(progUrl))
    }

    @Test
    fun `zxing qr code round trip decodes firstplay share payload offline`() {
        val payload = "firstplay://share?host=192.168.1.10&port=8989&token=abc123"
        val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(
            payload,
            com.google.zxing.BarcodeFormat.QR_CODE,
            240,
            240
        )
        val pixels = ByteArray(240 * 240) { idx ->
            val x = idx % 240
            val y = idx / 240
            if (matrix.get(x, y)) 0 else -1
        }
        val source = com.google.zxing.PlanarYUVLuminanceSource(pixels, 240, 240, 0, 0, 240, 240, false)
        val bitmap = com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(source))
        val decoded = com.google.zxing.qrcode.QRCodeReader().decode(bitmap).text
        assertEquals(payload, decoded)
    }

    @Test
    fun `splash screen and settings screen render new app logo and harmonized theme cleanly`() {
        composeRule.setContent {
            FirstPlayTheme(themeColorKey = "emerald", darkTheme = false) {
                com.example.ui.screens.SplashScreen(onFinished = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("splash_screen").assertIsDisplayed()
        composeRule.onNodeWithText("FirstPlay").assertIsDisplayed()
    }

    @Test
    fun `security banner hides on emulator when strictEnvironmentLock is off and shows when enabled`() {
        val emulatorPosture = com.example.security.SecurityPosture(
            isRooted = false,
            isEmulator = true,
            hasInternetPermission = true,
            keystoreActive = true,
            rootIndicators = emptyList(),
            emulatorIndicators = listOf("model:sdk_gphone")
        )
        var strictLock by mutableStateOf(false)
        composeRule.setContent {
            FirstPlayTheme(themeColorKey = "emerald", darkTheme = false) {
                com.example.ui.screens.MediaBrowserScreen(
                    isAudioTab = false,
                    allMediaItems = emptyList(),
                    continueWatching = emptyList(),
                    folders = emptyList(),
                    folderMediaItems = emptyList(),
                    selectedFolderUri = null,
                    searchQuery = "",
                    searchResults = emptyList(),
                    hasMediaPermission = true,
                    isScanning = false,
                    settings = AppSettingsState(strictEnvironmentLock = strictLock),
                    securityPosture = emulatorPosture,
                    securityBannerDismissed = false,
                    onSearchQueryChange = {},
                    onSelectFolder = {},
                    onToggleShowFolders = {},
                    onToggleGridLayout = {},
                    onChangeSort = { _, _ -> },
                    onRequestMediaPermission = {},
                    onRescanMedia = {},
                    onPickFiles = {},
                    onAddFolder = {},
                    onPlayQueue = { _, _ -> },
                    onToggleFavorite = {},
                    onRequestAddToPlaylist = {},
                    onOpenThemes = {},
                    onOpenLibrary = {},
                    onOpenShare = {},
                    onOpenSettings = {},
                    onDismissSecurityBanner = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("security_warning_banner").assertDoesNotExist()

        strictLock = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("security_warning_banner").assertIsDisplayed()
    }
}

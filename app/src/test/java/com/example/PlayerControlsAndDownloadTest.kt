package com.example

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
    fun `player screen shows rotate and floating overlay controls next to aspect button with tap and long press`() {
        var floatingOverlayEntered = 0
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
                    onCycleSpeed = {},
                    onSetSpeed = {},
                    onCycleAspectRatio = {},
                    onToggleKidsLock = {},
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
                    onDismissOnlineTranslation = {},
                    onEnterFloatingOverlay = { floatingOverlayEntered++ }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_aspect_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_rotate_button").assertIsDisplayed()
        composeRule.onNodeWithTag("player_pip_button").assertIsDisplayed()

        // Long-press Rotate toggles Auto-rotate ON
        composeRule.onNodeWithTag("player_rotate_button").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Auto-rotate ON").assertIsDisplayed()

        // Tap Rotate switches to manual Landscape/Portrait
        composeRule.onNodeWithTag("player_rotate_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Landscape").assertIsDisplayed()

        // Single-tap Floating Overlay triggers onEnterFloatingOverlay directly (stays inside FirstPlay)
        composeRule.onNodeWithTag("player_pip_button").performClick()
        composeRule.waitForIdle()
        assertEquals(1, floatingOverlayEntered)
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
}

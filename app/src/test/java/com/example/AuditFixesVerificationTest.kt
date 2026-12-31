package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.data.VideoEntity
import com.example.downloader.DownloadItemStatus
import com.example.downloader.DownloadTaskItem
import com.example.security.AppSettingsState
import com.example.security.SecureFileShareHelper
import com.example.security.SecurityPosture
import com.example.sharing.NearbyShareEngine
import com.example.ui.screens.DownloaderScreen
import com.example.ui.screens.MediaBrowserScreen
import com.example.ui.theme.FirstPlayTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditFixesVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun resetFileProviderCache() {
        runCatching {
            val cacheField = FileProvider::class.java.getDeclaredField("sCache")
            cacheField.isAccessible = true
            (cacheField.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    @Test
    fun `safe media share intent converts internal filesDir file and rejects unsafe uri`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertNull(
            SecureFileShareHelper.buildSafeMediaShareIntent(
                context,
                listOf(Uri.parse("file:///etc/passwd"))
            )
        )

        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val tempVideo = File(exportsDir, "audit_share_test.mp4").apply { writeText("video-bytes") }
        try {
            val intent = SecureFileShareHelper.buildSafeMediaShareIntent(
                context,
                listOf(Uri.fromFile(tempVideo))
            )
            assertNotNull(intent)
            assertEquals(Intent.ACTION_SEND, intent!!.action)
            @Suppress("DEPRECATION")
            val sharedUri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            assertNotNull(sharedUri)
            assertEquals("content", sharedUri!!.scheme)
        } finally {
            tempVideo.delete()
        }
    }

    @Test
    fun `nearby share engine persists received files, removes single item, and clears history`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val f1 = File(exportDir, "persisted_a.txt").apply { writeText("alpha") }
        val f2 = File(exportDir, "persisted_b.txt").apply { writeText("beta") }
        val u1 = SecureFileShareHelper.getFileProviderUri(context, f1)
        val u2 = SecureFileShareHelper.getFileProviderUri(context, f2)

        val sender = NearbyShareEngine(context)
        val receiver = NearbyShareEngine(context)
        var reloaded: NearbyShareEngine? = null
        try {
            receiver.clearReceivedFiles()
            sender.addFilesFromUris(listOf(u1, u2))
            for (i in 0 until 40) {
                if (sender.state.value.selectedFiles.size == 2) break
                delay(50L)
            }
            sender.startHosting(
                allowEmptySelection = false,
                preferredPort = 0,
                fixedPin = "246810",
                hostIpOverride = "127.0.0.1"
            )
            for (i in 0 until 40) {
                if (sender.state.value.isHosting && sender.state.value.hostPort > 0) break
                delay(50L)
            }
            val port = sender.state.value.hostPort
            assertTrue("Expected bound port > 0", port > 0)

            receiver.connectAndReceiveFromQrPayload("http://127.0.0.1:$port/?pin=246810") {}
            for (i in 0 until 80) {
                if (!receiver.state.value.isTransferring && receiver.state.value.receivedFiles.size == 2) break
                delay(50L)
            }
            assertEquals(2, receiver.state.value.receivedFiles.size)

            // Recreate engine instance and confirm received files persist from disk
            delay(150L)
            reloaded = NearbyShareEngine(context)
            for (i in 0 until 40) {
                if (reloaded.state.value.receivedFiles.size == 2) break
                delay(50L)
            }
            assertEquals(2, reloaded.state.value.receivedFiles.size)

            val firstUri = reloaded.state.value.receivedFiles.first().uriString
            reloaded.removeReceivedFile(firstUri)
            assertEquals(1, reloaded.state.value.receivedFiles.size)
            delay(150L)

            val reloadedAfterRemove = NearbyShareEngine(context)
            try {
                for (i in 0 until 40) {
                    if (reloadedAfterRemove.state.value.receivedFiles.size == 1) break
                    delay(50L)
                }
                assertEquals(1, reloadedAfterRemove.state.value.receivedFiles.size)
                reloadedAfterRemove.clearReceivedFiles()
                assertTrue(reloadedAfterRemove.state.value.receivedFiles.isEmpty())
                delay(150L)
            } finally {
                reloadedAfterRemove.release()
            }

            val reloadedAfterClear = NearbyShareEngine(context)
            try {
                delay(150L)
                assertTrue(reloadedAfterClear.state.value.receivedFiles.isEmpty())
            } finally {
                reloadedAfterClear.release()
            }
        } finally {
            reloaded?.release()
            receiver.release()
            sender.release()
            f1.delete()
            f2.delete()
        }
    }

    @Test
    fun `media browser selection dock share button opens dialog and triggers both share targets`() {
        val sample = VideoEntity(
            id = 42L,
            title = "Holiday Clip.mp4",
            uriString = "content://media/external/video/media/42",
            folderUriString = "content://folder/1",
            folderName = "Camera",
            durationMs = 15_000L,
            fileSizeBytes = 2_048_000L,
            mimeType = "video/mp4",
            mediaType = VideoEntity.MEDIA_TYPE_VIDEO
        )
        var otherAppsShared: List<VideoEntity> = emptyList()
        var wifiShared: List<VideoEntity> = emptyList()

        composeRule.setContent {
            FirstPlayTheme(themeColorKey = "emerald", darkTheme = false) {
                MediaBrowserScreen(
                    isAudioTab = false,
                    allMediaItems = listOf(sample),
                    continueWatching = emptyList(),
                    folders = emptyList(),
                    folderMediaItems = emptyList(),
                    selectedFolderUri = null,
                    searchQuery = "",
                    searchResults = emptyList(),
                    hasMediaPermission = true,
                    isScanning = false,
                    settings = AppSettingsState(),
                    securityPosture = SecurityPosture(
                        isRooted = false,
                        isEmulator = false,
                        hasInternetPermission = true,
                        keystoreActive = true,
                        rootIndicators = emptyList(),
                        emulatorIndicators = emptyList()
                    ),
                    securityBannerDismissed = true,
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
                    onDismissSecurityBanner = {},
                    selectedIds = setOf(42L),
                    onShareToOtherApps = { otherAppsShared = it },
                    onShareToWifi = { wifiShared = it }
                )
            }
        }

        composeRule.onNodeWithTag("selection_action_share").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("share_choice_other_apps_btn").assertIsDisplayed().performClick()
        assertEquals(listOf(42L), otherAppsShared.map { it.id })

        composeRule.onNodeWithTag("selection_action_share").performClick()
        composeRule.onNodeWithTag("share_choice_wifi_qr_btn").assertIsDisplayed().performClick()
        assertEquals(listOf(42L), wifiShared.map { it.id })
    }

    @Test
    fun `downloader screen dismisses inspect error and triggers share on completed item`() {
        val completed = DownloadTaskItem(
            id = "dl_1",
            title = "Nature 1080p",
            sourceUrl = "https://example.com/watch",
            streamUrl = "https://example.com/video.mp4",
            qualityBadge = "1080p MP4",
            mimeType = "video/mp4",
            isAudio = false,
            status = DownloadItemStatus.COMPLETED,
            downloadedBytes = 10_000_000L,
            totalBytes = 10_000_000L,
            savedUriString = "content://media/external/video/media/99"
        )
        var errorDismissed = false
        var sharedTaskId: String? = null

        composeRule.setContent {
            FirstPlayTheme(themeColorKey = "emerald", darkTheme = false) {
                DownloaderScreen(
                    downloads = listOf(completed),
                    isInspecting = false,
                    inspectionResult = null,
                    inspectError = "Link expired",
                    onInspectLink = {},
                    onDismissInspection = {},
                    onResolveDetectedStreams = { _, _, _ -> },
                    onStartDownload = { _, _ -> },
                    onCancelDownload = {},
                    onRetryDownload = {},
                    onRemoveDownload = {},
                    onPlayDownloaded = {},
                    onClearInspectError = { errorDismissed = true },
                    onShareDownloaded = { sharedTaskId = it.id }
                )
            }
        }

        composeRule.onNodeWithTag("downloader_list")
            .performScrollToNode(hasTestTag("download_dismiss_error_button"))
        composeRule.onNodeWithTag("download_dismiss_error_button").assertIsDisplayed().performClick()
        assertTrue(errorDismissed)

        composeRule.onNodeWithTag("downloader_list")
            .performScrollToNode(hasTestTag("download_share_button"))
        composeRule.onNodeWithTag("download_share_button").assertIsDisplayed().performClick()
        assertEquals("dl_1", sharedTaskId)
    }
}

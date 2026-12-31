package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.content.FileProvider
import androidx.test.core.app.ApplicationProvider
import com.example.security.SecureFileShareHelper
import com.example.sharing.DiscoveredPeer
import com.example.sharing.LocalHttpSocketClient
import com.example.sharing.NearbyShareEngine
import com.example.sharing.ShareNetworkUtils
import com.example.sharing.ShareSessionState
import com.example.ui.screens.ShareScreen
import com.example.ui.theme.FirstPlayTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FastFileSharingTest {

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
    fun `share network utils validates local lan hotspot hosts and blocks public hosts`() {
        assertTrue(ShareNetworkUtils.isAllowedLocalPeerHost("192.168.1.69"))
        assertTrue(ShareNetworkUtils.isAllowedLocalPeerHost("192.168.43.1"))
        assertTrue(ShareNetworkUtils.isAllowedLocalPeerHost("10.0.2.15"))
        assertTrue(ShareNetworkUtils.isAllowedLocalPeerHost("172.16.0.4"))
        assertTrue(ShareNetworkUtils.isAllowedLocalPeerHost("169.254.12.34"))
        assertTrue(ShareNetworkUtils.isAllowedLocalPeerHost("127.0.0.1"))
        assertTrue(ShareNetworkUtils.isAllowedLocalPeerHost("[fe80::1a2b%wlan0]"))

        assertFalse(ShareNetworkUtils.isAllowedLocalPeerHost("8.8.8.8"))
        assertFalse(ShareNetworkUtils.isAllowedLocalPeerHost("1.1.1.1"))
        assertFalse(ShareNetworkUtils.isAllowedLocalPeerHost("example.com"))
        assertFalse(ShareNetworkUtils.isAllowedLocalPeerHost(""))
    }

    @Test
    fun `qr share target parser handles http url, firstplay custom scheme, and json payloads`() {
        val httpTarget = ShareNetworkUtils.parseShareTarget("http://192.168.1.69:41371/?pin=847291")
        assertNotNull(httpTarget)
        assertEquals("192.168.1.69", httpTarget!!.host)
        assertEquals(41371, httpTarget.port)
        assertEquals("847291", httpTarget.pin)

        val customTarget = ShareNetworkUtils.parseShareTarget("firstplay://share?host=192.168.43.1&port=9090&token=112233&name=Poco")
        assertNotNull(customTarget)
        assertEquals("192.168.43.1", customTarget!!.host)
        assertEquals(9090, customTarget.port)
        assertEquals("112233", customTarget.pin)
        assertEquals("Poco", customTarget.deviceName)

        val jsonTarget = ShareNetworkUtils.parseShareTarget("""{"ip":"10.1.2.3","port":45000,"pin":"998877"}""")
        assertNotNull(jsonTarget)
        assertEquals("10.1.2.3", jsonTarget!!.host)
        assertEquals(45000, jsonTarget.port)
        assertEquals("998877", jsonTarget.pin)

        assertNull(ShareNetworkUtils.parseShareTarget("https://evil.example.com:443/?pin=123456"))
    }

    @Test
    fun `end to end loopback transfer streams binary files without cleartext error, checks pin, supports web portal and upload`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val payloadA = ByteArray(180 * 1024) { idx -> ((idx * 31 + 7) and 0xFF).toByte() }
        val payloadB = "FirstPlay-APK-or-Doc-Payload-12345".toByteArray(Charsets.UTF_8)

        val fileA = File(exportDir, "sample_clip.mp4").apply { writeBytes(payloadA) }
        val fileB = File(exportDir, "notes.pdf").apply { writeBytes(payloadB) }
        val uriA = SecureFileShareHelper.getFileProviderUri(context, fileA)
        val uriB = SecureFileShareHelper.getFileProviderUri(context, fileB)

        val sender = NearbyShareEngine(context)
        val receiver = NearbyShareEngine(context)
        try {
            sender.addFilesFromUris(listOf(uriA, uriB))
            // Wait for coroutine metadata resolution
            var readySelected = false
            for (i in 0 until 40) {
                if (sender.state.value.selectedFiles.size == 2) {
                    readySelected = true
                    break
                }
                delay(50L)
            }
            assertTrue("Sender files should be indexed", readySelected)

            sender.startHosting(
                allowEmptySelection = false,
                preferredPort = 0,
                fixedPin = "654321",
                hostIpOverride = "127.0.0.1"
            )
            var hostingStarted = false
            for (i in 0 until 40) {
                if (sender.state.value.isHosting && sender.state.value.hostPort > 0) {
                    hostingStarted = true
                    break
                }
                delay(50L)
            }
            assertTrue("Sender server should bind and host on 127.0.0.1", hostingStarted)
            val port = sender.state.value.hostPort

            // 1. Verify wrong PIN returns 403 via raw Socket client
            val (badCode, _) = LocalHttpSocketClient.getText("127.0.0.1", port, "/manifest?pin=000000")
            assertEquals(403, badCode)

            // 2. Verify Web Portal HTML PIN gate vs authorized portal HTML
            val (gateCode, gateHtml) = LocalHttpSocketClient.getText("127.0.0.1", port, "/")
            assertEquals(200, gateCode)
            assertTrue(gateHtml.contains("FirstPlay Wi-Fi Share"))
            assertTrue(gateHtml.contains("name=\"pin\""))

            val (portalCode, portalHtml) = LocalHttpSocketClient.getText("127.0.0.1", port, "/?pin=654321")
            assertEquals(200, portalCode)
            assertTrue(portalHtml.contains("sample_clip.mp4"))
            assertTrue(portalHtml.contains("notes.pdf"))

            // 3. Receive via QR payload end-to-end into receiver engine (proves zero Cleartext exception + byte accuracy)
            val receivedMedia = mutableListOf<Uri>()
            receiver.connectAndReceiveFromQrPayload("http://127.0.0.1:$port/?pin=654321") { uris ->
                receivedMedia += uris
            }
            var transferFinished = false
            for (i in 0 until 80) {
                val st = receiver.state.value
                if (!st.isTransferring && st.receivedFiles.size == 2) {
                    transferFinished = true
                    break
                }
                delay(50L)
            }
            assertTrue(
                "Receiver should finish receiving both files (err=${receiver.state.value.receiveError})",
                transferFinished
            )
            assertNull(receiver.state.value.receiveError)

            val recvMap = receiver.state.value.receivedFiles.associateBy { it.name }
            val gotA = context.contentResolver.openInputStream(Uri.parse(recvMap.getValue("sample_clip.mp4").uriString))!!.use { it.readBytes() }
            val gotB = context.contentResolver.openInputStream(Uri.parse(recvMap.getValue("notes.pdf").uriString))!!.use { it.readBytes() }
            assertArrayEquals(payloadA, gotA)
            assertArrayEquals(payloadB, gotB)

            // 4. Verify multipart browser upload POST /upload works end-to-end
            val uploadBoundary = "----FirstPlayTestBoundary987"
            val uploadedBytes = ByteArray(95 * 1024) { idx -> ((idx + 13) and 0xFF).toByte() }
            val bodyOut = ByteArrayOutputStream().apply {
                write("--$uploadBoundary\r\n".toByteArray())
                write("Content-Disposition: form-data; name=\"files\"; filename=\"from_pc.bin\"\r\n".toByteArray())
                write("Content-Type: application/octet-stream\r\n\r\n".toByteArray())
                write(uploadedBytes)
                write("\r\n--$uploadBoundary--\r\n".toByteArray())
            }.toByteArray()

            Socket().use { s ->
                s.connect(InetSocketAddress("127.0.0.1", port), 4000)
                s.soTimeout = 5000
                val out = s.getOutputStream()
                val reqHead = "POST /upload?pin=654321 HTTP/1.1\r\n" +
                    "Host: 127.0.0.1:$port\r\n" +
                    "Content-Type: multipart/form-data; boundary=$uploadBoundary\r\n" +
                    "Content-Length: ${bodyOut.size}\r\n" +
                    "Connection: close\r\n\r\n"
                out.write(reqHead.toByteArray(Charsets.US_ASCII))
                out.write(bodyOut)
                out.flush()
                val resp = s.getInputStream().bufferedReader().readText()
                assertTrue("Expected 200 upload response, got: $resp", resp.contains("200 OK"))
                assertTrue(resp.contains("Uploaded 1 file"))
            }

            val senderReceived = sender.state.value.receivedFiles.firstOrNull { it.name == "from_pc.bin" }
            assertNotNull("Sender portal should save multipart browser upload", senderReceived)
            val savedUpload = context.contentResolver.openInputStream(Uri.parse(senderReceived!!.uriString))!!.use { it.readBytes() }
            assertArrayEquals(uploadedBytes, savedUpload)
        } finally {
            sender.release()
            receiver.release()
            fileA.delete()
            fileB.delete()
        }
    }

    @Test
    fun `share screen isolates send and receive errors across tabs and shows speed and refresh controls`() {
        composeRule.setContent {
            FirstPlayTheme(themeColorKey = "emerald", darkTheme = false) {
                ShareScreen(
                    shareState = ShareSessionState(
                        isDiscovering = true,
                        discoveredPeers = listOf(
                            DiscoveredPeer("FirstPlay-M2101K6P", "192.168.1.69", 41371, fileCount = 2)
                        ),
                        isTransferring = true,
                        transferStatusText = "Receiving (1/2) Movie.mp4…",
                        transferProgress = 0.5f,
                        transferSpeedBytesPerSec = 24_000_000L,
                        transferredBytes = 50_000_000L,
                        totalBytes = 100_000_000L,
                        sendError = "Send-tab only warning",
                        receiveError = "Receive-tab only error"
                    ),
                    allVideos = emptyList(),
                    allAudios = emptyList(),
                    onBack = {},
                    onAddFiles = {},
                    onRemoveFile = {},
                    onClearFiles = {},
                    onSelectHostIp = {},
                    onStartHosting = {},
                    onStartWebReceivePortal = {},
                    onStopHosting = {},
                    onStartDiscovery = {},
                    onRefreshDiscovery = {},
                    onStopDiscovery = {},
                    onCancelTransfer = {},
                    onReceiveQrPayload = {},
                    onReceiveManualPeer = { _, _, _ -> },
                    onPlayMediaUri = {}
                )
            }
        }

        composeRule.waitForIdle()
        // On Send tab, ONLY sendError shows; receiveError does NOT bleed here
        composeRule.onNodeWithTag("share_send_error").assertIsDisplayed()
        composeRule.onNodeWithTag("share_receive_error").assertDoesNotExist()

        // Switch to Receive tab
        composeRule.onNodeWithTag("share_tab_receive").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("share_receive_list")
            .performScrollToNode(hasTestTag("share_receive_error"))
        composeRule.onNodeWithTag("share_receive_error").assertIsDisplayed()
        composeRule.onNodeWithTag("share_send_error").assertDoesNotExist()
        composeRule.onNodeWithTag("share_receive_list")
            .performScrollToNode(hasTestTag("share_cancel_transfer_btn"))
        composeRule.onNodeWithTag("share_cancel_transfer_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("share_receive_list")
            .performScrollToNode(hasTestTag("share_refresh_discovery_btn"))
        composeRule.onNodeWithTag("share_refresh_discovery_btn").assertIsDisplayed()
        composeRule.onNodeWithText("FirstPlay-M2101K6P").assertIsDisplayed()
    }
}

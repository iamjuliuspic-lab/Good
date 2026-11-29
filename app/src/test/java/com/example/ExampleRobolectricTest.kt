package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.downloader.MediaDownloadManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name matches FirstPlay`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("FirstPlay", appName)
    }

    @Test
    fun `main activity launches with 3 frosted tabs mx resume fab downloader share and settings`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithText("FirstPlay").assertIsDisplayed()

        // Verify 3 bottom navigation tabs (Video, Audio, Download) + MX-style resume FAB + top bar actions
        composeRule.onNodeWithTag("nav_${R.string.tab_video}").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_${R.string.tab_audio}").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_${R.string.tab_download}").assertIsDisplayed()
        composeRule.onNodeWithTag("mx_resume_fab").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_folders_view").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_grid_layout").assertIsDisplayed()
        composeRule.onNodeWithTag("sort_menu_button").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_search_button").assertIsDisplayed()
        composeRule.onNodeWithTag("top_more_menu_button").assertIsDisplayed()

        // Switch to Audio tab (resume FAB visible), then Download tab (DownloaderScreen visible)
        composeRule.onNodeWithTag("nav_${R.string.tab_audio}").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mx_resume_fab").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_${R.string.tab_download}").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("downloader_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("download_url_input").assertIsDisplayed()
        composeRule.onNodeWithTag("download_fetch_button").assertIsDisplayed()

        // Return to Video tab
        composeRule.onNodeWithTag("nav_${R.string.tab_video}").performClick()
        composeRule.waitForIdle()

        // Open 3-dot menu -> verify Add File & Select items, then navigate to File Sharing screen
        composeRule.onNodeWithTag("top_more_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_item_add_file").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_item_select_items").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_item_share").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("share_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("share_tab_send").assertIsDisplayed()
        composeRule.onNodeWithTag("share_tab_receive").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("share_scan_qr_button").assertIsDisplayed()
        composeRule.onNodeWithTag("share_back_button").performClick()
        composeRule.waitForIdle()

        // Open 3-dot menu -> Themes & Dark Mode sheet
        composeRule.onNodeWithTag("top_more_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_item_themes").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_dark_mode_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_swatch_royal").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Close sheet via close button
        composeRule.onNodeWithTag("theme_sheet_close").performClick()
        composeRule.waitForIdle()

        // Open 3-dot menu -> Library Vault
        composeRule.onNodeWithTag("top_more_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_item_library").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("library_tab_0").assertIsDisplayed()
        composeRule.onNodeWithTag("library_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_playlist_button").assertIsDisplayed()
        composeRule.onNodeWithTag("library_back_button").performClick()
        composeRule.waitForIdle()

        // Open 3-dot menu -> Settings and verify Language Switcher + Local Profile ID
        composeRule.onNodeWithTag("top_more_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_item_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_dark_mode_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("lang_en"))
        composeRule.onNodeWithTag("lang_en").assertIsDisplayed()
        composeRule.onNodeWithTag("lang_bn").assertIsDisplayed()
        composeRule.onNodeWithTag("lang_ar").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("profile_save_button"))
        composeRule.onNodeWithTag("profile_id_input").performScrollTo().performTextInput("VaultUser01")
        composeRule.onNodeWithTag("profile_save_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_back_button").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `downloader extracts share urls detects dailymotion manifests and sanitizes googlevideo query params`() {
        val sharedText = "Watch this great video https://youtu.be/Qh_fxSjXdlk?si=test123 now!"
        val extracted = MediaDownloadManager.extractFirstPublicUrl(sharedText)
        assertEquals("https://youtu.be/Qh_fxSjXdlk?si=test123", extracted)
        assertTrue(MediaDownloadManager.isAutoClipboardMediaUrl(extracted!!))
        assertTrue(MediaDownloadManager.isAutoClipboardMediaUrl("https://www.dailymotion.com/video/x9abcd1"))
        assertFalse(MediaDownloadManager.isAutoClipboardMediaUrl("https://example.com/about-us"))

        assertTrue(
            MediaDownloadManager.isLikelyMediaNetworkUrl(
                "https://www.dailymotion.com/cdn/manifest/video/x9abcd1?sec=abc123"
            )
        )
        assertTrue(
            MediaDownloadManager.isLikelyMediaNetworkUrl(
                "https://vod3.cf.dmcdn.net/sec2(xyz)/video/720.mp4"
            )
        )

        val cleaned = MediaDownloadManager.sanitizeCapturedMediaUrl(
            "https://rr1---sn-4g5ednsd.googlevideo.com/videoplayback?itag=22&range=0-2047&ump=1&srfvp=1&alr=yes&expire=1999999999"
        )
        assertFalse(cleaned.contains("range="))
        assertFalse(cleaned.contains("ump="))
        assertFalse(cleaned.contains("srfvp="))
        assertFalse(cleaned.contains("alr="))
        assertTrue(cleaned.contains("itag=22"))
    }
}


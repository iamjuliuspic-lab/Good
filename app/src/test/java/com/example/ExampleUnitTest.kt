package com.example

import com.example.data.VideoEntity
import com.example.player.SubtitleParser
import com.example.security.MediaSortField
import com.example.security.UriSecurityValidator
import com.example.ui.MediaSorter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `subtitle parser parses srt and vtt cues with timing offset`() {
        val srt = listOf(
            "1",
            "00:00:01,000 --> 00:00:03,500",
            "<i>Hello</i> FirstPlay!",
            "",
            "2",
            "00:00:05.000 --> 00:00:07.000",
            "Offline & Private"
        )
        val cues = SubtitleParser.parseLines(srt)
        assertEquals(2, cues.size)
        assertEquals("Hello FirstPlay!", cues[0].text)
        assertEquals("Hello FirstPlay!", SubtitleParser.findActiveCue(cues, positionMs = 2000L, offsetMs = 0L))
        assertNull(SubtitleParser.findActiveCue(cues, positionMs = 2000L, offsetMs = 1500L))
        assertEquals("Hello FirstPlay!", SubtitleParser.findActiveCue(cues, positionMs = 2800L, offsetMs = 1500L))
    }

    @Test
    fun `display name sanitizer strips traversal and slashes`() {
        assertEquals("_etc_passwd", UriSecurityValidator.sanitizeDisplayName("../etc/passwd"))
        assertEquals("Local Media", UriSecurityValidator.sanitizeDisplayName("  ..  "))
        assertEquals("vacation_clip.mp4", UriSecurityValidator.sanitizeDisplayName("vacation_clip.mp4"))
    }

    @Test
    fun `media sorter sorts by name date size and duration accurately`() {
        val itemA = VideoEntity(
            id = 1L,
            uriString = "content://media/external/video/1",
            title = "Beta Clip",
            folderName = "Movies",
            durationMs = 90_000L,
            fileSizeBytes = 500L,
            addedAtMs = 2000L
        )
        val itemB = VideoEntity(
            id = 2L,
            uriString = "content://media/external/video/2",
            title = "alpha Clip",
            folderName = "Movies",
            durationMs = 30_000L,
            fileSizeBytes = 1500L,
            addedAtMs = 1000L
        )
        val itemC = VideoEntity(
            id = 3L,
            uriString = "content://media/external/video/3",
            title = "Gamma Clip",
            folderName = "Movies",
            durationMs = 60_000L,
            fileSizeBytes = 900L,
            addedAtMs = 3000L
        )
        val items = listOf(itemA, itemB, itemC)

        assertEquals(
            listOf("alpha Clip", "Beta Clip", "Gamma Clip"),
            MediaSorter.sort(items, MediaSortField.NAME, ascending = true).map { it.title }
        )
        assertEquals(
            listOf("Gamma Clip", "Beta Clip", "alpha Clip"),
            MediaSorter.sort(items, MediaSortField.NAME, ascending = false).map { it.title }
        )
        assertEquals(
            listOf("alpha Clip", "Gamma Clip", "Beta Clip"),
            MediaSorter.sort(items, MediaSortField.SIZE, ascending = false).map { it.title }
        )
        assertEquals(
            listOf("Beta Clip", "Gamma Clip", "alpha Clip"),
            MediaSorter.sort(items, MediaSortField.DURATION, ascending = false).map { it.title }
        )
        assertEquals(
            listOf("Gamma Clip", "Beta Clip", "alpha Clip"),
            MediaSorter.sort(items, MediaSortField.DATE, ascending = false).map { it.title }
        )
    }
}


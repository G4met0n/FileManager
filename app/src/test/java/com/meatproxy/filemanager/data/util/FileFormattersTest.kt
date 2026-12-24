package com.meatproxy.filemanager.data.util

import com.meatproxy.filemanager.data.model.DocFilter
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.model.SortBy
import com.meatproxy.filemanager.data.model.SortOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class FileFormattersTest {

    private val zone = ZoneOffset.UTC
    private val nowMs = ZonedDateTime.of(2026, 12, 23, 19, 53, 0, 0, zone).toInstant().toEpochMilli()

    private fun sampleItem(
        name: String,
        size: Long = 1024L,
        daysAgo: Long = 0L,
        source: String = "Downloads"
    ): FileItem {
        val ext = name.substringAfterLast('.', "").lowercase()
        return FileItem(
            path = "/storage/emulated/0/$source/$name",
            name = name,
            sizeBytes = size,
            lastModifiedMs = nowMs - daysAgo * 24L * 60L * 60L * 1000L,
            isDirectory = false,
            mimeType = "application/octet-stream",
            extension = ext,
            sourceName = source
        )
    }

    @Test
    fun formatFileSize_matchesSpecExamples() {
        assertEquals("0 B", FileFormatters.formatFileSize(0))
        assertEquals("512 B", FileFormatters.formatFileSize(512))
        assertEquals("157.61 KB", FileFormatters.formatFileSize((157.61 * 1024).toLong()))
        assertEquals("24.26 MB", FileFormatters.formatFileSize((24.26 * 1024 * 1024).toLong()))
        assertEquals("3.1 GB", FileFormatters.formatFileSize((3.1 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun formatRelativeDateGroup_handlesTodayYesterdayAndDaysAgo() {
        assertEquals("Today", FileFormatters.formatRelativeDateGroup(nowMs, nowMs, zone))
        assertEquals("Yesterday", FileFormatters.formatRelativeDateGroup(nowMs - 86_400_000L, nowMs, zone))
        assertEquals("2 days ago", FileFormatters.formatRelativeDateGroup(nowMs - 2 * 86_400_000L, nowMs, zone))
        assertEquals("Dec 11", FileFormatters.formatRelativeDateGroup(nowMs - 12 * 86_400_000L, nowMs, zone))
    }

    @Test
    fun formatDuration_formatsMinutesAndHours() {
        assertEquals("1:39", FileFormatters.formatDuration(99_000L))
        assertEquals("0:12", FileFormatters.formatDuration(12_000L))
        assertEquals("1:02:05", FileFormatters.formatDuration((3600 + 120 + 5) * 1000L))
    }

    @Test
    fun middleEllipsize_preservesExtension() {
        val longName = "IMG_20261223_171327_very_long_filename (1).jpg"
        val result = FileFormatters.middleEllipsize(longName, maxChars = 22)
        assertTrue(result.contains("…"))
        assertTrue(result.endsWith(".jpg"))
        assertTrue(result.length <= 22)
    }

    @Test
    fun docFilter_matchesExpectedExtensions() {
        val pdf = sampleItem("Egypt_2_prezentace_FINAL.pdf")
        val docx = sampleItem("notes.docx")
        val txt = sampleItem("readme.txt")
        assertTrue(FileFormatters.matchesDocFilter(pdf, DocFilter.ALL))
        assertTrue(FileFormatters.matchesDocFilter(pdf, DocFilter.PDF))
        assertFalse(FileFormatters.matchesDocFilter(pdf, DocFilter.DOC))
        assertTrue(FileFormatters.matchesDocFilter(docx, DocFilter.DOC))
        assertTrue(FileFormatters.matchesDocFilter(txt, DocFilter.OTHER))
    }

    @Test
    fun groupAndSort_groupsBySizeAndTypeCorrectly() {
        val items = listOf(
            sampleItem("big.apk", size = 150L * 1024 * 1024),
            sampleItem("mid.apk", size = 25L * 1024 * 1024),
            sampleItem("doc.pdf", size = 500L * 1024)
        )
        val bySize = FileFormatters.groupAndSort(items, SortBy.SIZE, SortOrder.REVERSE, nowMs, zone)
        assertEquals(listOf("100 MB - 1 GB", "10 MB - 100 MB", "100 KB - 1 MB"), bySize.map { it.title })

        val byType = FileFormatters.groupAndSort(items, SortBy.TYPE, SortOrder.FORWARD, nowMs, zone)
        assertEquals(listOf("apk", "pdf"), byType.map { it.title })
        assertEquals(2, byType.first().totalCount)
    }

    @Test
    fun daysLeftInTrash_countsDownFrom30() {
        assertEquals(30, FileFormatters.daysLeftInTrash(nowMs, nowMs))
        assertEquals(20, FileFormatters.daysLeftInTrash(nowMs - 10L * 86_400_000L, nowMs))
        assertEquals(0, FileFormatters.daysLeftInTrash(nowMs - 35L * 86_400_000L, nowMs))
    }
}

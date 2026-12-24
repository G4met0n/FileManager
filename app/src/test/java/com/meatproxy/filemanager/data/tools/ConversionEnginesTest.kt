package com.meatproxy.filemanager.data.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class ConversionEnginesTest {

    @Test
    fun computeTargetVideoBitrate_scalesWithDurationAndClamps() {
        // 10 MB over 60 seconds -> ~1.12 Mbps video after overhead & 128 kbps audio
        val bitrate = ConversionMath.computeTargetVideoBitrate(
            durationMs = 60_000L,
            targetBytes = 10L * 1024 * 1024
        )
        assertTrue("Expected ~1.1 Mbps, got $bitrate", bitrate in 950_000..1_300_000)
        assertEquals(720, ConversionMath.recommendedHeightForBitrate(bitrate))

        // Tiny target clamps cleanly to 250 kbps floor
        val floorBitrate = ConversionMath.computeTargetVideoBitrate(
            durationMs = 600_000L,
            targetBytes = 500_000L
        )
        assertEquals(250_000, floorBitrate)
        assertEquals(480, ConversionMath.recommendedHeightForBitrate(floorBitrate))
    }

    @Test
    fun ooxmlCodec_writesAndReadsDocxRoundTripWithXmlEscaping() {
        val tempDir = createTempDirectory("docx_test").toFile()
        try {
            val docx = File(tempDir, "sample.docx")
            val input = listOf(
                "Quarterly Report <2026> & Notes",
                "Line with \"quotes\" and 'apostrophes'",
                "Final paragraph."
            )
            OoxmlCodec.writeDocxFromParagraphs(input, docx)
            assertTrue(docx.exists() && docx.length() > 0)

            val extracted = OoxmlCodec.extractDocxParagraphs(docx)
            assertEquals(input, extracted)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun uniqueOutputFile_avoidsOverwritingExisting() {
        val tempDir = createTempDirectory("unique_test").toFile()
        try {
            val first = ConversionMath.uniqueOutputFile(tempDir, "photo.heic", "_converted", "jpg")
            assertEquals("photo_converted.jpg", first.name)
            first.writeText("x")

            val second = ConversionMath.uniqueOutputFile(tempDir, "photo.heic", "_converted", "jpg")
            assertEquals("photo_converted_1.jpg", second.name)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}

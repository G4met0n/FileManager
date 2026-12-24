package com.meatproxy.filemanager.data.tools

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class Milestone4EnginesTest {

    @Test
    fun computeAllHashes_matchesStandardVectorsAndVerify() = runTest {
        val dir = createTempDirectory("hash_test").toFile()
        try {
            val f = File(dir, "hello.txt").apply { writeText("hello") }
            val hashes = HashAndHeaderEngine.computeAllHashes(f).getOrThrow()

            assertEquals("5d41402abc4b2a76b9719d911017c592", hashes.md5)
            assertEquals("aaf4c61ddcc5e8a2dabede0f3b482cd9aea9434d", hashes.sha1)
            assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", hashes.sha256)

            assertEquals("SHA-256", HashAndHeaderEngine.matchHash(hashes, hashes.sha256.uppercase()))
            assertEquals("MD5", HashAndHeaderEngine.matchHash(hashes, " ${hashes.md5} "))
            assertNull(HashAndHeaderEngine.matchHash(hashes, "deadbeef"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun inspectHeader_detectsPngAndFlagsExtensionMismatch() {
        val dir = createTempDirectory("hdr_test").toFile()
        try {
            val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13)
            val realPng = File(dir, "image.png").apply { writeBytes(pngBytes) }
            val disguisedJpg = File(dir, "fake.jpg").apply { writeBytes(pngBytes) }

            val okInfo = HashAndHeaderEngine.inspectHeader(realPng)
            assertEquals("PNG Image", okInfo.detectedFormat)
            assertFalse(okInfo.extensionMismatch)

            val mismatchInfo = HashAndHeaderEngine.inspectHeader(disguisedJpg)
            assertEquals("PNG Image", mismatchInfo.detectedFormat)
            assertTrue(mismatchInfo.extensionMismatch)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun metadataEngine_roundTripsMp3Id3v2AndFlacVorbisTags() = runTest {
        val dir = createTempDirectory("meta_test").toFile()
        try {
            // MP3 ID3v2.3 + embedded album art round-trip
            val mp3 = File(dir, "track.mp3").apply { writeBytes(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00)) }
            val fakeCover = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)
            val mp3Tags = AudioTagData(
                title = "Midnight Drive",
                artist = "Synthwave Artist",
                album = "Neon Nights",
                year = "2026",
                track = "3",
                albumArtBytes = fakeCover
            )
            assertTrue(MetadataEngine.writeAudioTags(mp3, mp3Tags).isSuccess)
            val readMp3 = MetadataEngine.readAudioTags(mp3)
            assertEquals("Midnight Drive", readMp3.title)
            assertEquals("Synthwave Artist", readMp3.artist)
            assertEquals("Neon Nights", readMp3.album)
            assertEquals("2026", readMp3.year)
            assertEquals("3", readMp3.track)
            assertArrayEquals(fakeCover, readMp3.albumArtBytes)

            // FLAC Vorbis comment round-trip (minimal valid STREAMINFO block + audio tail)
            val flacHeader = "fLaC".toByteArray(Charsets.US_ASCII) +
                byteArrayOf(0x80.toByte(), 0, 0, 4, 1, 2, 3, 4, 0xFF.toByte(), 0xF8.toByte())
            val flac = File(dir, "lossless.flac").apply { writeBytes(flacHeader) }
            val flacTags = AudioTagData(
                title = "Crystal Clear",
                artist = "HiFi Band",
                album = "Studio Master",
                year = "2026",
                track = "1"
            )
            assertTrue(MetadataEngine.writeAudioTags(flac, flacTags).isSuccess)
            val readFlac = MetadataEngine.readAudioTags(flac)
            assertEquals("Crystal Clear", readFlac.title)
            assertEquals("HiFi Band", readFlac.artist)
            assertEquals("Studio Master", readFlac.album)
            assertEquals("2026", readFlac.year)
            assertEquals("1", readFlac.track)
        } finally {
            dir.deleteRecursively()
        }
    }
}

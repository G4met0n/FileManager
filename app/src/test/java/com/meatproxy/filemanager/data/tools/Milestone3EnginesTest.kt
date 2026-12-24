package com.meatproxy.filemanager.data.tools

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.io.path.createTempDirectory

class Milestone3EnginesTest {

    @Test
    fun batchRename_regexSequenceDateAndCollisionDetection() = runTest {
        val dir = createTempDirectory("batch_ren").toFile()
        try {
            val f1 = File(dir, "IMG_001.jpg").apply { writeText("a") }
            val f2 = File(dir, "IMG_002.jpg").apply { writeText("b") }
            val fixedTs = ZonedDateTime.of(2026, 12, 23, 14, 5, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()

            val rules = BatchRenameRules(
                findText = "IMG_(\\d+)",
                replaceText = "Photo_$1",
                useRegex = true,
                prefix = "{YYYY}{MM}{DD}_",
                addSequence = true,
                sequenceStart = 1,
                sequencePadding = 2
            )
            val previews = BatchRenameEngine.buildPreview(
                files = listOf(f1, f2),
                rules = rules,
                timestampProvider = { fixedTs },
                zoneId = ZoneOffset.UTC
            )
            assertEquals("20261223_Photo_001_01.jpg", previews[0].newName)
            assertEquals("20261223_Photo_002_02.jpg", previews[1].newName)
            assertFalse(previews.any { it.hasConflict })

            val renamed = BatchRenameEngine.execute(previews)
            assertEquals(2, renamed)
            assertTrue(File(dir, "20261223_Photo_001_01.jpg").exists())
            assertTrue(File(dir, "20261223_Photo_002_02.jpg").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun duplicateFinder_detectsExactHashDuplicates() = runTest {
        val dir = createTempDirectory("dup_test").toFile()
        try {
            val payload = "A".repeat(4096)
            File(dir, "one.txt").writeText(payload)
            File(dir, "copy.txt").writeText(payload)
            File(dir, "unique.txt").writeText("B".repeat(4096))

            val groups = DuplicateFinderEngine.findDuplicates(dir, DuplicateMatchMode.EXACT_HASH, minSizeBytes = 100L)
            assertEquals(1, groups.size)
            assertEquals(2, groups.first().entries.size)
            assertEquals(4096L, groups.first().reclaimableBytes)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun archiveEngine_roundTripsPasswordZip7zAndTarGz() = runTest {
        val dir = createTempDirectory("arch_test").toFile()
        try {
            val src = File(dir, "hello.txt").apply { writeText("Hello Milestone 3 Archives!") }

            // 1. AES-256 password-protected ZIP
            val zipRes = ArchiveEngine.createArchive(
                sources = listOf(src),
                outputDir = dir,
                archiveBaseName = "secret",
                format = ArchiveCreateFormat.ZIP,
                password = "mySecretPassword"
            )
            assertTrue(zipRes.isSuccess)
            val zipFile = zipRes.getOrThrow()
            assertTrue(ArchiveEngine.isEncryptedZip(zipFile))

            val zipOut = File(dir, "out_zip")
            val zipExt = ArchiveEngine.extractArchive(zipFile, zipOut, password = "mySecretPassword")
            assertTrue(zipExt.isSuccess)
            assertEquals("Hello Milestone 3 Archives!", File(zipOut, "hello.txt").readText())

            // 2. 7Z
            val sevenZFile = ArchiveEngine.createArchive(
                sources = listOf(src),
                outputDir = dir,
                archiveBaseName = "pack7z",
                format = ArchiveCreateFormat.SEVEN_Z
            ).getOrThrow()
            val sevenZOut = File(dir, "out_7z")
            assertTrue(ArchiveEngine.extractArchive(sevenZFile, sevenZOut).isSuccess)
            assertEquals("Hello Milestone 3 Archives!", File(sevenZOut, "hello.txt").readText())

            // 3. TAR.GZ
            val tarGzFile = ArchiveEngine.createArchive(
                sources = listOf(src),
                outputDir = dir,
                archiveBaseName = "packtar",
                format = ArchiveCreateFormat.TAR_GZ
            ).getOrThrow()
            val tarOut = File(dir, "out_tar")
            assertTrue(ArchiveEngine.extractArchive(tarGzFile, tarOut).isSuccess)
            assertEquals("Hello Milestone 3 Archives!", File(tarOut, "hello.txt").readText())
        } finally {
            dir.deleteRecursively()
        }
    }
}

package com.meatproxy.filemanager

import com.meatproxy.filemanager.data.github.GitHubRepository
import com.meatproxy.filemanager.data.mounts.LocalMountProvider
import com.meatproxy.filemanager.data.mounts.MountType
import com.meatproxy.filemanager.data.mounts.SavedMountConfig
import com.meatproxy.filemanager.data.tools.DiffCompareMode
import com.meatproxy.filemanager.data.tools.DiffStatus
import com.meatproxy.filemanager.data.tools.FolderSyncEngine
import com.meatproxy.filemanager.data.tools.SyncAction
import com.meatproxy.filemanager.data.tools.SyncMode
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class Milestone6EnginesTest {

    @Test
    fun savedMountConfig_formatsSubtitleAndNormalizesPaths() {
        val cfg = SavedMountConfig(
            id = "nas-1",
            type = MountType.SMB,
            displayName = "Home NAS",
            host = "192.168.1.50",
            port = 445,
            username = "admin",
            shareName = "Media",
            basePath = "/Photos"
        )
        assertEquals("smb://192.168.1.50/Media", cfg.subtitle())
        assertEquals("/a/b/c", SavedMountConfig.normalizeRemotePath("\\a//b\\c"))
        assertEquals("/root/sub", SavedMountConfig.joinRemotePath("/root/", "/sub"))
    }

    @Test
    fun gitHubRepository_parsesUrlsAndOwnerRepoRefs() {
        assertEquals("octocat" to "Hello-World", GitHubRepository.parseRepoRef("octocat/Hello-World"))
        assertEquals("octocat" to "Hello-World", GitHubRepository.parseRepoRef("https://github.com/octocat/Hello-World.git"))
        assertEquals("octocat" to "Hello-World", GitHubRepository.parseRepoRef("github.com/octocat/Hello-World/"))
        assertNull(GitHubRepository.parseRepoRef("invalid-single-word"))
    }

    @Test
    fun folderSyncEngine_diffsAndExecutesUpdateAndMirrorSafely() = runTest {
        val tempRoot = Files.createTempDirectory("fm_sync_test").toFile()
        try {
            val leftDir = File(tempRoot, "left").apply { mkdirs() }
            val rightDir = File(tempRoot, "right").apply { mkdirs() }
            val stageDir = File(tempRoot, "stage").apply { mkdirs() }

            val now = System.currentTimeMillis()
            // 1. Identical file
            val lSame = File(leftDir, "same.txt").apply { writeText("hello"); setLastModified(now - 10_000) }
            File(rightDir, "same.txt").apply { writeText("hello"); setLastModified(lSame.lastModified()) }
            // 2. Only in Left (nested)
            File(leftDir, "sub/only_left.txt").apply { parentFile?.mkdirs(); writeText("new file") }
            // 3. Only in Right
            File(rightDir, "only_right.txt").apply { writeText("extra") }
            // 4. Newer on Left
            File(leftDir, "updated.txt").apply { writeText("version 2"); setLastModified(now) }
            File(rightDir, "updated.txt").apply { writeText("version 1"); setLastModified(now - 60_000) }

            val leftProvider = LocalMountProvider(SavedMountConfig("l", MountType.LOCAL, "Left", basePath = leftDir.absolutePath))
            val rightProvider = LocalMountProvider(SavedMountConfig("r", MountType.LOCAL, "Right", basePath = rightDir.absolutePath))

            // Compute diff in UPDATE mode (non-destructive)
            val diff = FolderSyncEngine.computeDiff(
                leftProvider = leftProvider,
                leftRootPath = leftDir.absolutePath,
                rightProvider = rightProvider,
                rightRootPath = rightDir.absolutePath,
                mode = SyncMode.UPDATE_L_TO_R,
                compareMode = DiffCompareMode.STRICT_HASH,
                allowMirrorDeletes = false
            )

            val byPath = diff.associateBy { it.relativePath }
            assertEquals(DiffStatus.IDENTICAL, byPath["same.txt"]?.status)
            assertEquals(SyncAction.SKIP, byPath["same.txt"]?.action)

            assertEquals(DiffStatus.ONLY_LEFT, byPath["sub/only_left.txt"]?.status)
            assertEquals(SyncAction.COPY_L_TO_R, byPath["sub/only_left.txt"]?.action)

            assertEquals(DiffStatus.ONLY_RIGHT, byPath["only_right.txt"]?.status)
            assertEquals(SyncAction.SKIP, byPath["only_right.txt"]?.action)

            assertEquals(DiffStatus.NEWER_LEFT, byPath["updated.txt"]?.status)
            assertEquals(SyncAction.COPY_L_TO_R, byPath["updated.txt"]?.action)

            // Execute UPDATE sync
            val exec = FolderSyncEngine.executeSync(
                items = diff,
                leftProvider = leftProvider,
                leftRootPath = leftDir.absolutePath,
                rightProvider = rightProvider,
                rightRootPath = rightDir.absolutePath,
                tempDir = stageDir
            )
            assertEquals(2, exec.copiedCount)
            assertEquals(0, exec.deletedCount)
            assertEquals(0, exec.failedCount)
            assertTrue(File(rightDir, "sub/only_left.txt").exists())
            assertEquals("version 2", File(rightDir, "updated.txt").readText())
            assertTrue(File(rightDir, "only_right.txt").exists()) // Non-destructive!

            // Now test MIRROR with allowMirrorDeletes = true
            val mirrorDiff = FolderSyncEngine.computeDiff(
                leftProvider = leftProvider,
                leftRootPath = leftDir.absolutePath,
                rightProvider = rightProvider,
                rightRootPath = rightDir.absolutePath,
                mode = SyncMode.MIRROR_L_TO_R,
                compareMode = DiffCompareMode.FAST_METADATA,
                allowMirrorDeletes = true
            )
            val mirrorExec = FolderSyncEngine.executeSync(
                items = mirrorDiff,
                leftProvider = leftProvider,
                leftRootPath = leftDir.absolutePath,
                rightProvider = rightProvider,
                rightRootPath = rightDir.absolutePath,
                tempDir = stageDir
            )
            assertEquals(1, mirrorExec.deletedCount)
            assertFalse(File(rightDir, "only_right.txt").exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}

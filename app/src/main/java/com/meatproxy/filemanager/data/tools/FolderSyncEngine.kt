package com.meatproxy.filemanager.data.tools

import androidx.compose.runtime.Immutable
import com.meatproxy.filemanager.data.mounts.MountEntry
import com.meatproxy.filemanager.data.mounts.MountProvider
import com.meatproxy.filemanager.data.mounts.MountType
import com.meatproxy.filemanager.data.mounts.SavedMountConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

enum class SyncMode(val label: String) {
    UPDATE_L_TO_R("Update →"),
    MIRROR_L_TO_R("Mirror ⇒"),
    TWO_WAY("Two-Way ⇄")
}

enum class DiffCompareMode(val label: String) {
    FAST_METADATA("Fast (Size + Date)"),
    STRICT_HASH("Strict (SHA-256)")
}

enum class DiffStatus {
    ONLY_LEFT,
    ONLY_RIGHT,
    NEWER_LEFT,
    NEWER_RIGHT,
    CONFLICT,
    IDENTICAL
}

enum class SyncAction(val shortLabel: String) {
    COPY_L_TO_R("Copy →"),
    COPY_R_TO_L("Copy ←"),
    DELETE_RIGHT("Delete R"),
    SKIP("Skip")
}

@Immutable
data class SyncDiffItem(
    val relativePath: String,
    val leftEntry: MountEntry?,
    val rightEntry: MountEntry?,
    val status: DiffStatus,
    val action: SyncAction
)

data class SyncExecutionResult(
    val copiedCount: Int,
    val deletedCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val bytesTransferred: Long,
    val errors: List<String>
)

object FolderSyncEngine {

    private const val TIMESTAMP_TOLERANCE_MS = 2_000L

    fun defaultActionFor(
        status: DiffStatus,
        mode: SyncMode,
        allowMirrorDeletes: Boolean
    ): SyncAction = when (status) {
        DiffStatus.IDENTICAL -> SyncAction.SKIP
        DiffStatus.ONLY_LEFT -> SyncAction.COPY_L_TO_R
        DiffStatus.ONLY_RIGHT -> when (mode) {
            SyncMode.UPDATE_L_TO_R -> SyncAction.SKIP
            SyncMode.MIRROR_L_TO_R -> if (allowMirrorDeletes) SyncAction.DELETE_RIGHT else SyncAction.SKIP
            SyncMode.TWO_WAY -> SyncAction.COPY_R_TO_L
        }
        DiffStatus.NEWER_LEFT -> SyncAction.COPY_L_TO_R
        DiffStatus.NEWER_RIGHT -> when (mode) {
            SyncMode.UPDATE_L_TO_R -> SyncAction.SKIP
            SyncMode.MIRROR_L_TO_R -> SyncAction.COPY_L_TO_R
            SyncMode.TWO_WAY -> SyncAction.COPY_R_TO_L
        }
        DiffStatus.CONFLICT -> SyncAction.SKIP // Always require explicit user resolution
    }

    suspend fun computeDiff(
        leftProvider: MountProvider,
        leftRootPath: String,
        rightProvider: MountProvider,
        rightRootPath: String,
        mode: SyncMode,
        compareMode: DiffCompareMode,
        allowMirrorDeletes: Boolean,
        onProgress: (Int, String) -> Unit = { _, _ -> }
    ): List<SyncDiffItem> = withContext(Dispatchers.IO) {
        val leftMap = LinkedHashMap<String, MountEntry>()
        val rightMap = LinkedHashMap<String, MountEntry>()

        var scanned = 0
        indexTree(leftProvider, leftRootPath, "", leftMap) { path ->
            scanned++
            onProgress(scanned, "Left: $path")
        }
        indexTree(rightProvider, rightRootPath, "", rightMap) { path ->
            scanned++
            onProgress(scanned, "Right: $path")
        }

        val allRelPaths = (leftMap.keys + rightMap.keys).sorted()
        val bothLocal = leftProvider.config.type == MountType.LOCAL &&
            rightProvider.config.type == MountType.LOCAL

        val results = ArrayList<SyncDiffItem>(allRelPaths.size)
        for (rel in allRelPaths) {
            coroutineContext.ensureActive()
            val left = leftMap[rel]
            val right = rightMap[rel]
            val status = classify(left, right, compareMode, bothLocal)
            val action = defaultActionFor(status, mode, allowMirrorDeletes)
            results += SyncDiffItem(
                relativePath = rel,
                leftEntry = left,
                rightEntry = right,
                status = status,
                action = action
            )
        }
        results
    }

    private suspend fun indexTree(
        provider: MountProvider,
        currentPath: String,
        relPrefix: String,
        out: MutableMap<String, MountEntry>,
        onVisit: (String) -> Unit
    ) {
        coroutineContext.ensureActive()
        val entries = provider.list(currentPath).getOrElse { return }
        for (entry in entries) {
            coroutineContext.ensureActive()
            val rel = if (relPrefix.isEmpty()) entry.name else "$relPrefix/${entry.name}"
            if (entry.isDirectory) {
                indexTree(provider, entry.path, rel, out, onVisit)
            } else {
                out[rel] = entry
                onVisit(rel)
            }
        }
    }

    private fun classify(
        left: MountEntry?,
        right: MountEntry?,
        compareMode: DiffCompareMode,
        bothLocal: Boolean
    ): DiffStatus {
        if (left != null && right == null) return DiffStatus.ONLY_LEFT
        if (left == null && right != null) return DiffStatus.ONLY_RIGHT
        if (left == null || right == null) return DiffStatus.IDENTICAL

        val timeDiff = left.lastModifiedMs - right.lastModifiedMs
        val sameTime = abs(timeDiff) <= TIMESTAMP_TOLERANCE_MS
        val sameSize = left.sizeBytes == right.sizeBytes

        if (compareMode == DiffCompareMode.STRICT_HASH && bothLocal && sameSize) {
            val h1 = sha256(File(left.path))
            val h2 = sha256(File(right.path))
            if (h1 != null && h1 == h2) return DiffStatus.IDENTICAL
            return when {
                timeDiff > TIMESTAMP_TOLERANCE_MS -> DiffStatus.NEWER_LEFT
                timeDiff < -TIMESTAMP_TOLERANCE_MS -> DiffStatus.NEWER_RIGHT
                else -> DiffStatus.CONFLICT
            }
        }

        if (sameSize && sameTime) return DiffStatus.IDENTICAL
        if (sameSize && (left.lastModifiedMs == 0L || right.lastModifiedMs == 0L)) {
            return DiffStatus.IDENTICAL
        }
        return when {
            timeDiff > TIMESTAMP_TOLERANCE_MS -> DiffStatus.NEWER_LEFT
            timeDiff < -TIMESTAMP_TOLERANCE_MS -> DiffStatus.NEWER_RIGHT
            else -> DiffStatus.CONFLICT
        }
    }

    suspend fun executeSync(
        items: List<SyncDiffItem>,
        leftProvider: MountProvider,
        leftRootPath: String,
        rightProvider: MountProvider,
        rightRootPath: String,
        tempDir: File,
        onProgress: (Int, Int, String) -> Unit = { _, _, _ -> }
    ): SyncExecutionResult = withContext(Dispatchers.IO) {
        val actionable = items.filter { it.action != SyncAction.SKIP }
        var copied = 0
        var deleted = 0
        var failed = 0
        var bytes = 0L
        val errors = mutableListOf<String>()
        tempDir.mkdirs()

        actionable.forEachIndexed { idx, item ->
            coroutineContext.ensureActive()
            onProgress(idx + 1, actionable.size, item.relativePath)
            val res = runCatching {
                when (item.action) {
                    SyncAction.COPY_L_TO_R -> {
                        val src = item.leftEntry ?: return@runCatching
                        transferEntry(
                            srcProvider = leftProvider,
                            srcEntry = src,
                            dstProvider = rightProvider,
                            dstRootPath = rightRootPath,
                            relativePath = item.relativePath,
                            tempDir = tempDir
                        )
                        copied++
                        bytes += src.sizeBytes
                    }
                    SyncAction.COPY_R_TO_L -> {
                        val src = item.rightEntry ?: return@runCatching
                        transferEntry(
                            srcProvider = rightProvider,
                            srcEntry = src,
                            dstProvider = leftProvider,
                            dstRootPath = leftRootPath,
                            relativePath = item.relativePath,
                            tempDir = tempDir
                        )
                        copied++
                        bytes += src.sizeBytes
                    }
                    SyncAction.DELETE_RIGHT -> {
                        val target = item.rightEntry ?: return@runCatching
                        rightProvider.delete(target).getOrThrow()
                        deleted++
                    }
                    SyncAction.SKIP -> Unit
                }
            }
            res.onFailure { err ->
                failed++
                errors += "${item.relativePath}: ${err.message ?: "Transfer failed"}"
            }
        }

        SyncExecutionResult(
            copiedCount = copied,
            deletedCount = deleted,
            skippedCount = items.size - actionable.size,
            failedCount = failed,
            bytesTransferred = bytes,
            errors = errors
        )
    }

    private suspend fun transferEntry(
        srcProvider: MountProvider,
        srcEntry: MountEntry,
        dstProvider: MountProvider,
        dstRootPath: String,
        relativePath: String,
        tempDir: File
    ) {
        val subDirs = relativePath.substringBeforeLast('/', "")
        val fileName = relativePath.substringAfterLast('/')
        val targetDir = if (dstProvider.config.type == MountType.LOCAL) {
            val f = if (subDirs.isEmpty()) File(dstRootPath) else File(dstRootPath, subDirs)
            f.mkdirs()
            f.absolutePath
        } else {
            ensureRemoteDirs(dstProvider, dstRootPath, subDirs)
        }

        if (srcProvider.config.type == MountType.LOCAL) {
            dstProvider.uploadFrom(File(srcEntry.path), targetDir, fileName).getOrThrow()
        } else if (dstProvider.config.type == MountType.LOCAL) {
            srcProvider.downloadTo(srcEntry, File(targetDir, fileName)).getOrThrow()
        } else {
            // Remote -> Remote staged through app cache
            val stage = File(tempDir, "stage_${System.nanoTime()}_$fileName")
            try {
                srcProvider.downloadTo(srcEntry, stage).getOrThrow()
                dstProvider.uploadFrom(stage, targetDir, fileName).getOrThrow()
            } finally {
                stage.delete()
            }
        }
    }

    private suspend fun ensureRemoteDirs(
        provider: MountProvider,
        rootPath: String,
        subDirs: String
    ): String {
        var cur = SavedMountConfig.normalizeRemotePath(rootPath)
        if (subDirs.isBlank()) return cur
        for (part in subDirs.split('/').filter { it.isNotBlank() }) {
            provider.createFolder(cur, part) // Ignore error if folder already exists
            cur = SavedMountConfig.joinRemotePath(cur, part)
        }
        return cur
    }

    private fun sha256(file: File): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { ins ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val r = ins.read(buf)
                if (r <= 0) break
                md.update(buf, 0, r)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()
}

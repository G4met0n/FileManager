package com.meatproxy.filemanager.data.tools

import android.os.StatFs
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.coroutineContext

@Immutable
data class DiskNode(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
    val fileCount: Int,
    val children: List<DiskNode> = emptyList()
)

@Immutable
data class DiskSummary(
    val root: DiskNode,
    val totalStorageBytes: Long,
    val usedStorageBytes: Long,
    val freeStorageBytes: Long
)

object DiskUsageAnalyzer {

    suspend fun analyze(
        rootDir: File,
        onScannedFiles: (Int) -> Unit = {}
    ): DiskSummary = withContext(Dispatchers.IO) {
        var scannedCount = 0
        suspend fun scanDir(dir: File, depth: Int): DiskNode {
            coroutineContext.ensureActive()
            val rawChildren = dir.listFiles() ?: emptyArray()
            val childNodes = ArrayList<DiskNode>(rawChildren.size)
            var totalSize = 0L
            var totalFiles = 0

            for (child in rawChildren) {
                if (child.isDirectory) {
                    if (depth < 5) {
                        val sub = scanDir(child, depth + 1)
                        totalSize += sub.sizeBytes
                        totalFiles += sub.fileCount
                        if (sub.sizeBytes > 0L) {
                            childNodes.add(sub)
                        }
                    } else {
                        val (sz, cnt) = fastSizeSum(child)
                        totalSize += sz
                        totalFiles += cnt
                        if (sz > 0L) {
                            childNodes.add(
                                DiskNode(
                                    name = child.name,
                                    path = child.absolutePath,
                                    sizeBytes = sz,
                                    isDirectory = true,
                                    fileCount = cnt
                                )
                            )
                        }
                    }
                } else {
                    val sz = child.length()
                    totalSize += sz
                    totalFiles += 1
                    scannedCount += 1
                    if (scannedCount % 250 == 0) {
                        onScannedFiles(scannedCount)
                    }
                    if (sz > 0L) {
                        childNodes.add(
                            DiskNode(
                                name = child.name,
                                path = child.absolutePath,
                                sizeBytes = sz,
                                isDirectory = false,
                                fileCount = 1
                            )
                        )
                    }
                }
            }

            childNodes.sortByDescending { it.sizeBytes }
            return DiskNode(
                name = if (depth == 0) "Internal storage" else dir.name,
                path = dir.absolutePath,
                sizeBytes = totalSize,
                isDirectory = true,
                fileCount = totalFiles,
                children = childNodes
            )
        }

        val rootNode = scanDir(rootDir, 0)
        onScannedFiles(scannedCount)

        val (totalBytes, freeBytes) = runCatching {
            val stat = StatFs(rootDir.absolutePath)
            stat.totalBytes to stat.availableBytes
        }.getOrDefault(rootNode.sizeBytes to 0L)

        DiskSummary(
            root = rootNode,
            totalStorageBytes = totalBytes,
            usedStorageBytes = (totalBytes - freeBytes).coerceAtLeast(0L),
            freeStorageBytes = freeBytes
        )
    }

    private fun fastSizeSum(dir: File): Pair<Long, Int> {
        var bytes = 0L
        var count = 0
        val stack = ArrayDeque<File>()
        stack.add(dir)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            val files = current.listFiles() ?: continue
            for (f in files) {
                if (f.isDirectory) stack.add(f)
                else {
                    bytes += f.length()
                    count++
                }
            }
        }
        return bytes to count
    }
}

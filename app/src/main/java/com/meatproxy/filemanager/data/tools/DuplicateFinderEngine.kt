package com.meatproxy.filemanager.data.tools

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.coroutineContext

enum class DuplicateMatchMode(val label: String) {
    EXACT_HASH("Exact content (SHA-256)"),
    SAME_NAME("Same filename")
}

@Immutable
data class DuplicateEntry(
    val path: String,
    val name: String,
    val parentFolder: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

@Immutable
data class DuplicateGroup(
    val id: String,
    val title: String,
    val sizeBytes: Long,
    val entries: List<DuplicateEntry>
) {
    val reclaimableBytes: Long
        get() = if (entries.size > 1) sizeBytes * (entries.size - 1) else 0L
}

object DuplicateFinderEngine {

    /**
     * 3-stage exact duplicate pipeline:
     * 1. Group by exact byte size (eliminates ~95% of unique files immediately)
     * 2. Partial 64 KB head + tail SHA-256 on same-size candidates
     * 3. Full streaming SHA-256 only on partial-hash collisions
     */
    suspend fun findDuplicates(
        rootDir: File,
        mode: DuplicateMatchMode = DuplicateMatchMode.EXACT_HASH,
        minSizeBytes: Long = 1024L,
        onStatus: (String) -> Unit = {}
    ): List<DuplicateGroup> = withContext(Dispatchers.IO) {
        onStatus("Scanning files…")
        val allFiles = collectFiles(rootDir, minSizeBytes)
        if (allFiles.isEmpty()) return@withContext emptyList()

        if (mode == DuplicateMatchMode.SAME_NAME) {
            onStatus("Grouping by filename…")
            return@withContext allFiles
                .groupBy { it.name.lowercase(Locale.US) }
                .values
                .filter { it.size > 1 }
                .map { group ->
                    val sorted = group.sortedByDescending { it.lastModified() }
                    DuplicateGroup(
                        id = "name_${sorted.first().name.lowercase(Locale.US)}",
                        title = sorted.first().name,
                        sizeBytes = sorted.first().length(),
                        entries = sorted.map { toEntry(it) }
                    )
                }
                .sortedByDescending { it.reclaimableBytes }
        }

        // Stage 1: Exact byte size
        val sizeBuckets = allFiles.groupBy { it.length() }.values.filter { it.size > 1 }
        if (sizeBuckets.isEmpty()) return@withContext emptyList()

        // Stage 2: Partial 64 KB head + tail hash
        onStatus("Comparing ${sizeBuckets.sumOf { it.size }} candidates…")
        val partialBuckets = mutableListOf<List<File>>()
        for (bucket in sizeBuckets) {
            coroutineContext.ensureActive()
            val byPartial = bucket.groupBy { runCatching { partialSha256(it) }.getOrNull() }
            for ((hash, list) in byPartial) {
                if (hash != null && list.size > 1) {
                    partialBuckets.add(list)
                }
            }
        }
        if (partialBuckets.isEmpty()) return@withContext emptyList()

        // Stage 3: Full SHA-256 verification
        onStatus("Verifying exact hashes…")
        val exactGroups = mutableListOf<DuplicateGroup>()
        for (bucket in partialBuckets) {
            coroutineContext.ensureActive()
            val byFull = bucket.groupBy { runCatching { fullSha256(it) }.getOrNull() }
            for ((hash, list) in byFull) {
                if (hash != null && list.size > 1) {
                    val sorted = list.sortedByDescending { it.lastModified() }
                    val rep = sorted.first()
                    exactGroups.add(
                        DuplicateGroup(
                            id = hash,
                            title = rep.name,
                            sizeBytes = rep.length(),
                            entries = sorted.map { toEntry(it) }
                        )
                    )
                }
            }
        }
        exactGroups.sortedByDescending { it.reclaimableBytes }
    }

    private suspend fun collectFiles(rootDir: File, minSizeBytes: Long): List<File> {
        val result = ArrayList<File>(512)
        val stack = ArrayDeque<File>()
        stack.add(rootDir)
        while (stack.isNotEmpty()) {
            coroutineContext.ensureActive()
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (child.name.startsWith(".")) continue
                if (child.isDirectory) {
                    if (child.name != "Android") stack.add(child)
                } else if (child.length() >= minSizeBytes) {
                    result.add(child)
                }
            }
        }
        return result
    }

    private fun toEntry(file: File): DuplicateEntry = DuplicateEntry(
        path = file.absolutePath,
        name = file.name,
        parentFolder = file.parentFile?.name ?: "Internal storage",
        sizeBytes = file.length(),
        lastModifiedMs = file.lastModified()
    )

    private fun partialSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val len = file.length()
        val chunk = 64 * 1024
        val buf = ByteArray(chunk)
        RandomAccessFile(file, "r").use { raf ->
            val headRead = raf.read(buf, 0, minOf(chunk.toLong(), len).toInt())
            if (headRead > 0) digest.update(buf, 0, headRead)
            if (len > chunk) {
                raf.seek((len - chunk).coerceAtLeast(0L))
                val tailRead = raf.read(buf)
                if (tailRead > 0) digest.update(buf, 0, tailRead)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun fullSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

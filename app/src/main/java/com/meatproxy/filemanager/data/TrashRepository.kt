package com.meatproxy.filemanager.data

import android.content.Context
import android.webkit.MimeTypeMap
import com.meatproxy.filemanager.data.model.DeletedItem
import com.meatproxy.filemanager.data.util.FileFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

/**
 * Local offline recycle bin supporting 30-day retention, restore, permanent delete, and empty-all.
 */
class TrashRepository(private val context: Context) {

    private val trashDir: File
        get() = File(context.filesDir, "recently_deleted").apply {
            if (!exists()) mkdirs()
        }

    private val indexFile: File
        get() = File(trashDir, "trash_index.json")

    suspend fun loadDeletedItems(): List<DeletedItem> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val entries = readIndex()
        val valid = mutableListOf<DeletedItem>()
        var dirty = false

        for (entry in entries) {
            val file = File(entry.trashPath)
            val daysLeft = FileFormatters.daysLeftInTrash(entry.deletedAtMs, now)
            if (!file.exists() || daysLeft <= 0) {
                if (file.exists()) file.deleteRecursively()
                dirty = true
            } else {
                valid.add(entry.copy(daysLeft = daysLeft))
            }
        }
        if (dirty) {
            writeIndex(valid)
        }
        valid.sortedByDescending { it.deletedAtMs }
    }

    suspend fun moveToTrash(source: File): Boolean = withContext(Dispatchers.IO) {
        if (!source.exists()) return@withContext false
        val id = UUID.randomUUID().toString()
        val ext = source.extension.lowercase(Locale.US)
        val destFile = File(trashDir, if (ext.isNotEmpty()) "$id.$ext" else id)
        val size = computeSize(source)
        val moved = moveFileOrDirectory(source, destFile)
        if (!moved) return@withContext false

        val mime = if (source.isDirectory) {
            "inode/directory"
        } else {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }

        val item = DeletedItem(
            id = id,
            originalPath = source.absolutePath,
            trashPath = destFile.absolutePath,
            name = source.name,
            sizeBytes = size,
            deletedAtMs = System.currentTimeMillis(),
            isDirectory = destFile.isDirectory,
            mimeType = mime,
            extension = ext,
            daysLeft = 30
        )

        val list = readIndex().toMutableList()
        list.add(item)
        writeIndex(list)
        true
    }

    suspend fun restore(item: DeletedItem): Boolean = withContext(Dispatchers.IO) {
        val trashFile = File(item.trashPath)
        if (!trashFile.exists()) {
            removeFromIndex(item.id)
            return@withContext false
        }
        var target = File(item.originalPath)
        target.parentFile?.mkdirs()
        if (target.exists()) {
            target = uniqueFile(target.parentFile!!, target.name)
        }
        val restored = moveFileOrDirectory(trashFile, target)
        if (restored) {
            removeFromIndex(item.id)
        }
        restored
    }

    suspend fun deletePermanently(item: DeletedItem): Boolean = withContext(Dispatchers.IO) {
        val trashFile = File(item.trashPath)
        if (trashFile.exists()) {
            trashFile.deleteRecursively()
        }
        removeFromIndex(item.id)
        true
    }

    suspend fun emptyTrash() = withContext(Dispatchers.IO) {
        trashDir.listFiles()?.forEach { file ->
            if (file.name != indexFile.name) {
                file.deleteRecursively()
            }
        }
        writeIndex(emptyList())
    }

    private fun removeFromIndex(id: String) {
        val remaining = readIndex().filterNot { it.id == id }
        writeIndex(remaining)
    }

    private fun readIndex(): List<DeletedItem> {
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(indexFile.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val deletedAt = obj.getLong("deletedAtMs")
                    add(
                        DeletedItem(
                            id = obj.getString("id"),
                            originalPath = obj.getString("originalPath"),
                            trashPath = obj.getString("trashPath"),
                            name = obj.getString("name"),
                            sizeBytes = obj.getLong("sizeBytes"),
                            deletedAtMs = deletedAt,
                            isDirectory = obj.optBoolean("isDirectory", false),
                            mimeType = obj.optString("mimeType", "application/octet-stream"),
                            extension = obj.optString("extension", ""),
                            daysLeft = FileFormatters.daysLeftInTrash(deletedAt)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeIndex(items: List<DeletedItem>) {
        val array = JSONArray()
        for (item in items) {
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("originalPath", item.originalPath)
                    put("trashPath", item.trashPath)
                    put("name", item.name)
                    put("sizeBytes", item.sizeBytes)
                    put("deletedAtMs", item.deletedAtMs)
                    put("isDirectory", item.isDirectory)
                    put("mimeType", item.mimeType)
                    put("extension", item.extension)
                }
            )
        }
        indexFile.writeText(array.toString())
    }

    private fun computeSize(file: File): Long {
        if (!file.exists()) return 0L
        if (!file.isDirectory) return file.length()
        return file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun moveFileOrDirectory(src: File, dst: File): Boolean {
        if (src.renameTo(dst)) return true
        return runCatching {
            if (src.isDirectory) {
                src.copyRecursively(dst, overwrite = true)
            } else {
                src.copyTo(dst, overwrite = true)
            }
            src.deleteRecursively()
        }.getOrDefault(false)
    }

    private fun uniqueFile(parent: File, name: String): File {
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var counter = 1
        while (true) {
            val candidate = File(parent, "$base ($counter)$ext")
            if (!candidate.exists()) return candidate
            counter++
        }
    }
}

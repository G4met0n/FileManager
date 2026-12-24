package com.meatproxy.filemanager.data.mounts

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

class LocalMountProvider(override val config: SavedMountConfig) : MountProvider {

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        val dir = File(config.basePath)
        if (dir.exists() && dir.isDirectory) Result.success("Connected to ${dir.name}")
        else Result.failure(IllegalStateException("Folder not found: ${config.basePath}"))
    }

    override suspend fun list(path: String): Result<List<MountEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(path.ifBlank { config.basePath })
            val children = dir.listFiles() ?: emptyArray()
            children.map { f ->
                MountEntry(
                    id = f.absolutePath,
                    path = f.absolutePath,
                    name = f.name,
                    isDirectory = f.isDirectory,
                    sizeBytes = if (f.isDirectory) 0L else f.length(),
                    lastModifiedMs = f.lastModified()
                )
            }.sortedWith(
                compareByDescending<MountEntry> { it.isDirectory }
                    .thenBy { it.name.lowercase(Locale.US) }
            )
        }
    }

    override suspend fun downloadTo(
        entry: MountEntry,
        destFile: File,
        onProgress: (Long, Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(entry.path)
            destFile.parentFile?.mkdirs()
            val total = src.length()
            var copied = 0L
            FileInputStream(src).use { input ->
                FileOutputStream(destFile).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        copied += read
                        onProgress(copied, total)
                    }
                }
            }
            destFile.setLastModified(src.lastModified())
            destFile
        }
    }

    override suspend fun uploadFrom(
        localFile: File,
        targetDirPath: String,
        fileName: String,
        onProgress: (Long, Long) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val dest = File(targetDirPath, fileName)
            dest.parentFile?.mkdirs()
            val total = localFile.length()
            var copied = 0L
            FileInputStream(localFile).use { input ->
                FileOutputStream(dest).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        copied += read
                        onProgress(copied, total)
                    }
                }
            }
            dest.setLastModified(localFile.lastModified())
            Unit
        }
    }

    override suspend fun createFolder(parentPath: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(parentPath, name.trim())
            if (!f.exists() && !f.mkdirs()) throw IllegalStateException("Could not create folder $name")
            Unit
        }
    }

    override suspend fun rename(entry: MountEntry, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(entry.path)
            val dst = File(src.parentFile, newName.trim())
            if (!src.renameTo(dst)) throw IllegalStateException("Could not rename ${entry.name}")
            Unit
        }
    }

    override suspend fun delete(entry: MountEntry): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val f = File(entry.path)
            if (!f.deleteRecursively()) throw IllegalStateException("Could not delete ${entry.name}")
            Unit
        }
    }
}

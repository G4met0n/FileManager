package com.meatproxy.filemanager.data.mounts

import com.meatproxy.filemanager.data.drive.DriveFileItem
import com.meatproxy.filemanager.data.drive.GoogleDriveRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant

/**
 * Adapts [GoogleDriveRepository] into [MountProvider] so Google Drive works seamlessly
 * inside FolderSyncEngine alongside Local, SMB/NAS, SFTP, FTP, and OneDrive mounts.
 */
class GoogleDriveMountProvider(override val config: SavedMountConfig) : MountProvider {

    private fun token(): String = GoogleDriveRepository.getCachedToken(config.accountEmail)
        ?: throw IllegalStateException("Open Google Drive (${config.accountEmail}) once to refresh session")

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val about = GoogleDriveRepository.fetchAccountAbout(token())
                ?: throw IllegalStateException("Google Drive session expired")
            "Connected to ${about.email}"
        }
    }

    override suspend fun list(path: String): Result<List<MountEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val folderId = path.trim('/').ifBlank { "root" }
            val items = GoogleDriveRepository.listFolder(token(), folderId).getOrThrow()
            items.map { d ->
                val modMs = runCatching { Instant.parse(d.modifiedTime).toEpochMilli() }.getOrDefault(0L)
                MountEntry(
                    id = d.id,
                    path = d.id,
                    name = d.name,
                    isDirectory = d.isFolder,
                    sizeBytes = d.sizeBytes,
                    lastModifiedMs = modMs,
                    mimeType = d.mimeType
                )
            }
        }
    }

    override suspend fun downloadTo(
        entry: MountEntry,
        destFile: File,
        onProgress: (Long, Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val driveItem = DriveFileItem(
                id = entry.id,
                name = entry.name,
                mimeType = entry.mimeType,
                isFolder = entry.isDirectory,
                sizeBytes = entry.sizeBytes,
                modifiedTime = ""
            )
            val ok = GoogleDriveRepository.downloadFile(token(), driveItem, destFile)
            if (!ok) throw IllegalStateException("Download failed for ${entry.name}")
            onProgress(destFile.length(), destFile.length())
            destFile
        }
    }

    override suspend fun uploadFrom(
        localFile: File,
        targetDirPath: String,
        fileName: String,
        onProgress: (Long, Long) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        Result.failure(UnsupportedOperationException("Use GoogleDriveBrowserScreen for multipart uploads"))
    }

    override suspend fun createFolder(parentPath: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val parentId = parentPath.trim('/').ifBlank { "root" }
            val ok = GoogleDriveRepository.createFolder(token(), parentId, name)
            if (!ok) throw IllegalStateException("Create folder failed")
            Unit
        }
    }

    override suspend fun rename(entry: MountEntry, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ok = GoogleDriveRepository.renameFile(token(), entry.id, newName)
            if (!ok) throw IllegalStateException("Rename failed")
            Unit
        }
    }

    override suspend fun delete(entry: MountEntry): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val ok = GoogleDriveRepository.trashFile(token(), entry.id)
            if (!ok) throw IllegalStateException("Trash failed")
            Unit
        }
    }
}

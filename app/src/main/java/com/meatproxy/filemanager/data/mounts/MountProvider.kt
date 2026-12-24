package com.meatproxy.filemanager.data.mounts

import android.content.Context
import java.io.File

/**
 * Unified virtual filesystem contract implemented by Local, FTP/FTPS, SFTP, SMB/NAS,
 * OneDrive, and Google Drive so every mount works identically in the browser and Folder Sync Engine.
 */
interface MountProvider {
    val config: SavedMountConfig

    suspend fun testConnection(): Result<String>
    suspend fun list(path: String): Result<List<MountEntry>>
    suspend fun downloadTo(
        entry: MountEntry,
        destFile: File,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<File>

    suspend fun uploadFrom(
        localFile: File,
        targetDirPath: String,
        fileName: String = localFile.name,
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<Unit>

    suspend fun createFolder(parentPath: String, name: String): Result<Unit>
    suspend fun rename(entry: MountEntry, newName: String): Result<Unit>
    suspend fun delete(entry: MountEntry): Result<Unit>
}

object MountProviderFactory {
    fun create(context: Context, config: SavedMountConfig): MountProvider = when (config.type) {
        MountType.LOCAL -> LocalMountProvider(config)
        MountType.FTP, MountType.FTPS -> FtpMountProvider(context.applicationContext, config)
        MountType.SFTP -> SftpMountProvider(context.applicationContext, config)
        MountType.SMB -> SmbMountProvider(context.applicationContext, config)
        MountType.ONEDRIVE -> OneDriveMountProvider(context.applicationContext, config)
        MountType.GOOGLE_DRIVE -> GoogleDriveMountProvider(config)
    }
}

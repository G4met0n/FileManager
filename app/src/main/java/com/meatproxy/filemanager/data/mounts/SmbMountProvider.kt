package com.meatproxy.filemanager.data.mounts

import android.content.Context
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.EnumSet
import java.util.Locale
import java.util.concurrent.TimeUnit

class SmbMountProvider(
    private val context: Context,
    override val config: SavedMountConfig
) : MountProvider {

    private fun toSmbRelativePath(path: String): String {
        return path.replace('/', '\\').trim('\\')
    }

    private fun <T> withShare(block: (DiskShare) -> T): T {
        val smbConfig = SmbConfig.builder()
            .withTimeout(15, TimeUnit.SECONDS)
            .withSoTimeout(20, TimeUnit.SECONDS)
            .build()
        val client = SMBClient(smbConfig)
        try {
            val port = config.port.takeIf { it > 0 } ?: 445
            val connection = client.connect(config.host, port)
            try {
                val password = MountCredentialStore.getSecret(context, config.passwordSecretKey())
                val auth = if (config.username.isBlank()) {
                    AuthenticationContext.guest()
                } else {
                    AuthenticationContext(
                        config.username,
                        password.toCharArray(),
                        config.domain.ifBlank { null }
                    )
                }
                val session = connection.authenticate(auth)
                val shareName = config.shareName.trim().trimStart('/', '\\')
                if (shareName.isBlank()) {
                    throw IllegalStateException("SMB share name is required (e.g. Media, Public, Homes)")
                }
                val share = session.connectShare(shareName) as? DiskShare
                    ?: throw IllegalStateException("Share '$shareName' is not a disk share")
                share.use { diskShare ->
                    return block(diskShare)
                }
            } finally {
                runCatching { connection.close() }
            }
        } finally {
            runCatching { client.close() }
        }
    }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            withShare { share ->
                val count = share.list("").size
                "Connected to //${config.host}/${config.shareName} ($count items)"
            }
        }
    }

    override suspend fun list(path: String): Result<List<MountEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val norm = SavedMountConfig.normalizeRemotePath(path)
            val smbRel = toSmbRelativePath(norm)
            withShare { share ->
                share.list(smbRel)
                    .filter { it.fileName != "." && it.fileName != ".." }
                    .map { info ->
                        val isDir = (info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L
                        val entryPath = SavedMountConfig.joinRemotePath(norm, info.fileName)
                        MountEntry(
                            id = entryPath,
                            path = entryPath,
                            name = info.fileName,
                            isDirectory = isDir,
                            sizeBytes = if (isDir) 0L else info.endOfFile.coerceAtLeast(0L),
                            lastModifiedMs = info.lastWriteTime?.toEpochMillis() ?: 0L
                        )
                    }
                    .sortedWith(
                        compareByDescending<MountEntry> { it.isDirectory }
                            .thenBy { it.name.lowercase(Locale.US) }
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
            destFile.parentFile?.mkdirs()
            val smbPath = toSmbRelativePath(entry.path)
            withShare { share ->
                share.openFile(
                    smbPath,
                    EnumSet.of(AccessMask.GENERIC_READ),
                    null,
                    SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OPEN,
                    null
                ).use { remoteFile ->
                    var copied = 0L
                    remoteFile.inputStream.use { ins ->
                        FileOutputStream(destFile).use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val r = ins.read(buf)
                                if (r <= 0) break
                                out.write(buf, 0, r)
                                copied += r
                                onProgress(copied, entry.sizeBytes)
                            }
                        }
                    }
                }
            }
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
            val remotePath = SavedMountConfig.joinRemotePath(targetDirPath, fileName)
            val smbPath = toSmbRelativePath(remotePath)
            val total = localFile.length()
            withShare { share ->
                share.openFile(
                    smbPath,
                    EnumSet.of(AccessMask.GENERIC_WRITE),
                    EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
                    SMB2ShareAccess.ALL,
                    SMB2CreateDisposition.FILE_OVERWRITE_IF,
                    null
                ).use { remoteFile ->
                    var copied = 0L
                    FileInputStream(localFile).use { ins ->
                        remoteFile.outputStream.use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val r = ins.read(buf)
                                if (r <= 0) break
                                out.write(buf, 0, r)
                                copied += r
                                onProgress(copied, total)
                            }
                        }
                    }
                }
            }
            Unit
        }
    }

    override suspend fun createFolder(parentPath: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val target = toSmbRelativePath(SavedMountConfig.joinRemotePath(parentPath, name.trim()))
            withShare { share -> share.mkdir(target) }
            Unit
        }
    }

    override suspend fun rename(entry: MountEntry, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val parent = entry.path.substringBeforeLast('/', "/")
            val src = toSmbRelativePath(entry.path)
            val dst = toSmbRelativePath(SavedMountConfig.joinRemotePath(parent, newName.trim()))
            withShare { share ->
                val handle = if (entry.isDirectory) {
                    share.openDirectory(
                        src,
                        EnumSet.of(AccessMask.DELETE, AccessMask.GENERIC_WRITE),
                        null,
                        SMB2ShareAccess.ALL,
                        SMB2CreateDisposition.FILE_OPEN,
                        null
                    )
                } else {
                    share.openFile(
                        src,
                        EnumSet.of(AccessMask.DELETE, AccessMask.GENERIC_WRITE),
                        null,
                        SMB2ShareAccess.ALL,
                        SMB2CreateDisposition.FILE_OPEN,
                        null
                    )
                }
                handle.use { it.rename(dst, true) }
            }
            Unit
        }
    }

    override suspend fun delete(entry: MountEntry): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val smbPath = toSmbRelativePath(entry.path)
            withShare { share ->
                if (entry.isDirectory) share.rmdir(smbPath, true)
                else share.rm(smbPath)
            }
            Unit
        }
    }
}

package com.meatproxy.filemanager.data.mounts

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import org.apache.commons.net.ftp.FTPSClient
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

class FtpMountProvider(
    private val context: Context,
    override val config: SavedMountConfig
) : MountProvider {

    private fun <T> withClient(block: (FTPClient) -> T): T {
        val client: FTPClient = if (config.type == MountType.FTPS) {
            FTPSClient("TLS", config.useImplicitTls)
        } else {
            FTPClient()
        }
        client.controlEncoding = "UTF-8"
        client.connectTimeout = 12_000
        client.defaultTimeout = 15_000
        try {
            client.connect(config.host, config.port.takeIf { it > 0 } ?: 21)
            if (!FTPReply.isPositiveCompletion(client.replyCode)) {
                throw IllegalStateException("FTP server refused connection (${client.replyString?.trim()})")
            }
            val user = config.username.ifBlank { "anonymous" }
            val pwd = MountCredentialStore.getSecret(context, config.passwordSecretKey())
                .ifEmpty { if (user == "anonymous") "anonymous@" else "" }
            if (!client.login(user, pwd)) {
                throw IllegalStateException("FTP login failed (${client.replyString?.trim()})")
            }
            if (client is FTPSClient) {
                runCatching {
                    client.execPBSZ(0)
                    client.execPROT("P")
                }
            }
            client.setFileType(FTP.BINARY_FILE_TYPE)
            if (config.usePassive) {
                client.enterLocalPassiveMode()
            } else {
                client.enterLocalActiveMode()
            }
            return block(client)
        } finally {
            runCatching {
                if (client.isConnected) {
                    client.logout()
                    client.disconnect()
                }
            }
        }
    }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            withClient { client ->
                val pwd = client.printWorkingDirectory() ?: "/"
                "Connected to ${config.host} ($pwd)"
            }
        }
    }

    override suspend fun list(path: String): Result<List<MountEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val norm = SavedMountConfig.normalizeRemotePath(path)
            withClient { client ->
                val files = client.listFiles(norm) ?: emptyArray()
                files.filter { it.name != "." && it.name != ".." }.map { f ->
                    val entryPath = SavedMountConfig.joinRemotePath(norm, f.name)
                    MountEntry(
                        id = entryPath,
                        path = entryPath,
                        name = f.name,
                        isDirectory = f.isDirectory,
                        sizeBytes = if (f.isDirectory) 0L else f.size.coerceAtLeast(0L),
                        lastModifiedMs = f.timestamp?.timeInMillis ?: 0L
                    )
                }.sortedWith(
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
            withClient { client ->
                val input = client.retrieveFileStream(entry.path)
                    ?: throw IllegalStateException("Could not open remote file (${client.replyString?.trim()})")
                var copied = 0L
                input.use { ins ->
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
                if (!client.completePendingCommand()) {
                    throw IllegalStateException("FTP transfer incomplete")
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
            val total = localFile.length()
            withClient { client ->
                val out = client.storeFileStream(remotePath)
                    ?: throw IllegalStateException("Could not upload (${client.replyString?.trim()})")
                var copied = 0L
                FileInputStream(localFile).use { ins ->
                    out.use { os ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val r = ins.read(buf)
                            if (r <= 0) break
                            os.write(buf, 0, r)
                            copied += r
                            onProgress(copied, total)
                        }
                    }
                }
                if (!client.completePendingCommand()) {
                    throw IllegalStateException("FTP upload incomplete")
                }
            }
            Unit
        }
    }

    override suspend fun createFolder(parentPath: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val target = SavedMountConfig.joinRemotePath(parentPath, name.trim())
            withClient { client ->
                if (!client.makeDirectory(target)) {
                    throw IllegalStateException("Failed to create folder (${client.replyString?.trim()})")
                }
            }
            Unit
        }
    }

    override suspend fun rename(entry: MountEntry, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val parent = entry.path.substringBeforeLast('/', "/")
            val dst = SavedMountConfig.joinRemotePath(parent, newName.trim())
            withClient { client ->
                if (!client.rename(entry.path, dst)) {
                    throw IllegalStateException("Rename failed (${client.replyString?.trim()})")
                }
            }
            Unit
        }
    }

    override suspend fun delete(entry: MountEntry): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            withClient { client ->
                val ok = if (entry.isDirectory) deleteDirRecursive(client, entry.path)
                else client.deleteFile(entry.path)
                if (!ok) throw IllegalStateException("Delete failed (${client.replyString?.trim()})")
            }
            Unit
        }
    }

    private fun deleteDirRecursive(client: FTPClient, dirPath: String): Boolean {
        val children = client.listFiles(dirPath) ?: emptyArray()
        for (child in children) {
            if (child.name == "." || child.name == "..") continue
            val childPath = SavedMountConfig.joinRemotePath(dirPath, child.name)
            if (child.isDirectory) deleteDirRecursive(client, childPath)
            else client.deleteFile(childPath)
        }
        return client.removeDirectory(dirPath)
    }
}

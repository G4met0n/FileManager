package com.meatproxy.filemanager.data.mounts

import android.content.Context
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpProgressMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.Properties

class SftpMountProvider(
    private val context: Context,
    override val config: SavedMountConfig
) : MountProvider {

    private fun <T> withSftp(block: (ChannelSftp) -> T): T {
        val jsch = JSch()
        val password = MountCredentialStore.getSecret(context, config.passwordSecretKey())
        if (config.useKeyAuth) {
            val privKey = MountCredentialStore.getSecret(context, config.sshKeySecretKey())
            if (privKey.isNotBlank()) {
                val passphrase = password.takeIf { it.isNotEmpty() }?.toByteArray(Charsets.UTF_8)
                jsch.addIdentity(
                    "mount_${config.id}",
                    privKey.toByteArray(Charsets.UTF_8),
                    null,
                    passphrase
                )
            }
        }
        val session: Session = jsch.getSession(
            config.username.ifBlank { "root" },
            config.host,
            config.port.takeIf { it > 0 } ?: 22
        )
        if (!config.useKeyAuth && password.isNotEmpty()) {
            session.setPassword(password)
        }
        val props = Properties().apply {
            put("StrictHostKeyChecking", "no")
        }
        session.setConfig(props)
        session.connect(12_000)

        val channel = session.openChannel("sftp") as ChannelSftp
        try {
            channel.connect(12_000)
            return block(channel)
        } finally {
            runCatching { if (channel.isConnected) channel.disconnect() }
            runCatching { if (session.isConnected) session.disconnect() }
        }
    }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            withSftp { sftp ->
                val pwd = sftp.pwd() ?: "/"
                "Connected to ${config.host} ($pwd)"
            }
        }
    }

    override suspend fun list(path: String): Result<List<MountEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val norm = SavedMountConfig.normalizeRemotePath(path)
            withSftp { sftp ->
                @Suppress("UNCHECKED_CAST")
                val entries = sftp.ls(norm) as? java.util.Vector<ChannelSftp.LsEntry>
                    ?: java.util.Vector()
                entries
                    .filter { it.filename != "." && it.filename != ".." }
                    .map { e ->
                        val fullPath = SavedMountConfig.joinRemotePath(norm, e.filename)
                        val attrs = e.attrs
                        MountEntry(
                            id = fullPath,
                            path = fullPath,
                            name = e.filename,
                            isDirectory = attrs?.isDir == true,
                            sizeBytes = if (attrs?.isDir == true) 0L else (attrs?.size ?: 0L),
                            lastModifiedMs = (attrs?.mTime?.toLong() ?: 0L) * 1000L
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
            withSftp { sftp ->
                var transferred = 0L
                val monitor = object : SftpProgressMonitor {
                    override fun init(op: Int, src: String?, dest: String?, max: Long) {
                        onProgress(0L, max.takeIf { it > 0 } ?: entry.sizeBytes)
                    }
                    override fun count(count: Long): Boolean {
                        transferred += count
                        onProgress(transferred, entry.sizeBytes)
                        return true
                    }
                    override fun end() {}
                }
                FileOutputStream(destFile).use { out ->
                    sftp.get(entry.path, out, monitor)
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
            withSftp { sftp ->
                var transferred = 0L
                val monitor = object : SftpProgressMonitor {
                    override fun init(op: Int, src: String?, dest: String?, max: Long) {
                        onProgress(0L, total)
                    }
                    override fun count(count: Long): Boolean {
                        transferred += count
                        onProgress(transferred, total)
                        return true
                    }
                    override fun end() {}
                }
                FileInputStream(localFile).use { ins ->
                    sftp.put(ins, remotePath, monitor, ChannelSftp.OVERWRITE)
                }
            }
            Unit
        }
    }

    override suspend fun createFolder(parentPath: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val target = SavedMountConfig.joinRemotePath(parentPath, name.trim())
            withSftp { sftp -> sftp.mkdir(target) }
            Unit
        }
    }

    override suspend fun rename(entry: MountEntry, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val parent = entry.path.substringBeforeLast('/', "/")
            val dst = SavedMountConfig.joinRemotePath(parent, newName.trim())
            withSftp { sftp -> sftp.rename(entry.path, dst) }
            Unit
        }
    }

    override suspend fun delete(entry: MountEntry): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            withSftp { sftp ->
                if (entry.isDirectory) deleteRecursive(sftp, entry.path)
                else sftp.rm(entry.path)
            }
            Unit
        }
    }

    private fun deleteRecursive(sftp: ChannelSftp, dirPath: String) {
        @Suppress("UNCHECKED_CAST")
        val entries = sftp.ls(dirPath) as? java.util.Vector<ChannelSftp.LsEntry> ?: return
        for (e in entries) {
            if (e.filename == "." || e.filename == "..") continue
            val child = SavedMountConfig.joinRemotePath(dirPath, e.filename)
            if (e.attrs?.isDir == true) deleteRecursive(sftp, child)
            else sftp.rm(child)
        }
        sftp.rmdir(dirPath)
    }
}

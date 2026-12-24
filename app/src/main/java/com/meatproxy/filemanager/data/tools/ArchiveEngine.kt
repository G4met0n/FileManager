package com.meatproxy.filemanager.data.tools

import com.github.junrar.Junrar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionLevel
import net.lingala.zip4j.model.enums.EncryptionMethod
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

enum class ArchiveCreateFormat(val label: String, val extension: String) {
    ZIP("ZIP", "zip"),
    SEVEN_Z("7Z", "7z"),
    TAR_GZ("TAR.GZ", "tar.gz")
}

object ArchiveEngine {

    private val extractableExtensions = setOf("zip", "7z", "rar", "tar", "gz", "tgz", "bz2", "xz")

    fun isSupportedArchive(fileName: String): Boolean {
        val lower = fileName.lowercase(Locale.US)
        if (lower.endsWith(".tar.gz") || lower.endsWith(".tar.bz2") || lower.endsWith(".tar.xz")) return true
        return lower.substringAfterLast('.', "") in extractableExtensions
    }

    fun isEncryptedZip(file: File): Boolean {
        if (!file.name.lowercase(Locale.US).endsWith(".zip")) return false
        return runCatching { ZipFile(file).isEncrypted }.getOrDefault(false)
    }

    /**
     * Creates a .zip (with optional AES-256 password and optional split volume size),
     * .7z, or .tar.gz archive from one or more source files/directories.
     */
    suspend fun createArchive(
        sources: List<File>,
        outputDir: File,
        archiveBaseName: String,
        format: ArchiveCreateFormat,
        password: String? = null,
        splitSizeBytes: Long? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanBase = archiveBaseName.trim().ifEmpty { "archive" }
                .removeSuffix(".${format.extension}")
            val outFile = uniqueArchiveFile(outputDir, cleanBase, format.extension)
            onProgress(0.1f)

            when (format) {
                ArchiveCreateFormat.ZIP -> createZipArchive(sources, outFile, password, splitSizeBytes, onProgress)
                ArchiveCreateFormat.SEVEN_Z -> createSevenZArchive(sources, outFile, onProgress)
                ArchiveCreateFormat.TAR_GZ -> createTarGzArchive(sources, outFile, onProgress)
            }
            onProgress(1f)
            outFile
        }
    }

    private fun createZipArchive(
        sources: List<File>,
        outFile: File,
        password: String?,
        splitSizeBytes: Long?,
        onProgress: (Float) -> Unit
    ) {
        val hasPassword = !password.isNullOrEmpty()
        val zipFile = if (hasPassword) ZipFile(outFile, password!!.toCharArray()) else ZipFile(outFile)
        val params = ZipParameters().apply {
            compressionLevel = CompressionLevel.NORMAL
            if (hasPassword) {
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
            }
        }

        // Zip4j minimum split size is 65536 bytes
        val validSplit = splitSizeBytes?.takeIf { it >= 65_536L }
        if (validSplit != null) {
            val allFiles = mutableListOf<File>()
            for (src in sources) {
                if (src.isDirectory) {
                    src.walkTopDown().filter { it.isFile }.forEach { allFiles.add(it) }
                } else if (src.isFile) {
                    allFiles.add(src)
                }
            }
            zipFile.createSplitZipFile(allFiles, params, true, validSplit)
            onProgress(0.95f)
        } else {
            sources.forEachIndexed { idx, src ->
                if (src.isDirectory) {
                    zipFile.addFolder(src, params)
                } else if (src.isFile) {
                    zipFile.addFile(src, params)
                }
                onProgress(0.15f + 0.8f * ((idx + 1).toFloat() / sources.size.coerceAtLeast(1)))
            }
        }
    }

    private fun createSevenZArchive(
        sources: List<File>,
        outFile: File,
        onProgress: (Float) -> Unit
    ) {
        val entries = collectRelativeEntries(sources)
        SevenZOutputFile(outFile).use { sevenZ ->
            val buf = ByteArray(64 * 1024)
            entries.forEachIndexed { idx, (file, relPath) ->
                val entry: SevenZArchiveEntry = sevenZ.createArchiveEntry(file, relPath)
                sevenZ.putArchiveEntry(entry)
                if (file.isFile) {
                    FileInputStream(file).use { fis ->
                        while (true) {
                            val r = fis.read(buf)
                            if (r <= 0) break
                            sevenZ.write(buf, 0, r)
                        }
                    }
                }
                sevenZ.closeArchiveEntry()
                onProgress(0.15f + 0.8f * ((idx + 1).toFloat() / entries.size.coerceAtLeast(1)))
            }
            sevenZ.finish()
        }
    }

    private fun createTarGzArchive(
        sources: List<File>,
        outFile: File,
        onProgress: (Float) -> Unit
    ) {
        val entries = collectRelativeEntries(sources)
        FileOutputStream(outFile).use { fos ->
            BufferedOutputStream(fos).use { bos ->
                GzipCompressorOutputStream(bos).use { gzos ->
                    TarArchiveOutputStream(gzos).use { tar ->
                        tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                        tar.setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
                        val buf = ByteArray(64 * 1024)
                        entries.forEachIndexed { idx, (file, relPath) ->
                            val entry = TarArchiveEntry(file, relPath)
                            tar.putArchiveEntry(entry)
                            if (file.isFile) {
                                FileInputStream(file).use { fis ->
                                    while (true) {
                                        val r = fis.read(buf)
                                        if (r <= 0) break
                                        tar.write(buf, 0, r)
                                    }
                                }
                            }
                            tar.closeArchiveEntry()
                            onProgress(0.15f + 0.8f * ((idx + 1).toFloat() / entries.size.coerceAtLeast(1)))
                        }
                        tar.finish()
                    }
                }
            }
        }
    }

    /**
     * Natively extracts .zip (including password-protected), .7z, .tar, .tar.gz/.tgz,
     * .tar.bz2, .tar.xz, and .rar archives with zip-slip protection.
     */
    suspend fun extractArchive(
        archiveFile: File,
        destDir: File,
        password: String? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!destDir.exists()) destDir.mkdirs()
            val lower = archiveFile.name.lowercase(Locale.US)
            onProgress(0.1f)

            when {
                lower.endsWith(".zip") -> {
                    val zip = if (!password.isNullOrEmpty()) {
                        ZipFile(archiveFile, password.toCharArray())
                    } else {
                        ZipFile(archiveFile)
                    }
                    zip.extractAll(destDir.absolutePath)
                }
                lower.endsWith(".7z") -> extractSevenZ(archiveFile, destDir, onProgress)
                lower.endsWith(".rar") -> Junrar.extract(archiveFile, destDir)
                lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> extractTar(archiveFile, destDir, "gz")
                lower.endsWith(".tar.bz2") -> extractTar(archiveFile, destDir, "bz2")
                lower.endsWith(".tar.xz") -> extractTar(archiveFile, destDir, "xz")
                lower.endsWith(".tar") -> extractTar(archiveFile, destDir, "none")
                lower.endsWith(".gz") -> {
                    val target = safeResolve(destDir, archiveFile.name.removeSuffix(".gz"))
                    GzipCompressorInputStream(BufferedInputStream(FileInputStream(archiveFile))).use { gis ->
                        FileOutputStream(target).use { fos -> gis.copyTo(fos) }
                    }
                }
                else -> throw IllegalArgumentException("Unsupported archive format: ${archiveFile.name}")
            }
            onProgress(1f)
            destDir
        }
    }

    private fun extractSevenZ(archiveFile: File, destDir: File, onProgress: (Float) -> Unit) {
        SevenZFile.Builder().setFile(archiveFile).get().use { sevenZ ->
            val buf = ByteArray(64 * 1024)
            var count = 0
            while (true) {
                val entry = sevenZ.nextEntry ?: break
                val out = safeResolve(destDir, entry.name)
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { fos ->
                        while (true) {
                            val r = sevenZ.read(buf)
                            if (r <= 0) break
                            fos.write(buf, 0, r)
                        }
                    }
                }
                count++
                if (count % 5 == 0) onProgress((0.2f + (count * 0.02f)).coerceAtMost(0.9f))
            }
        }
    }

    private fun extractTar(archiveFile: File, destDir: File, compression: String) {
        FileInputStream(archiveFile).use { fis ->
            val bis = BufferedInputStream(fis)
            val decompressed = when (compression) {
                "gz" -> GzipCompressorInputStream(bis)
                "bz2" -> BZip2CompressorInputStream(bis)
                "xz" -> XZCompressorInputStream(bis)
                else -> bis
            }
            TarArchiveInputStream(decompressed).use { tar ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val entry = tar.nextEntry ?: break
                    val out = safeResolve(destDir, entry.name)
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { fos ->
                            while (true) {
                                val r = tar.read(buf)
                                if (r <= 0) break
                                fos.write(buf, 0, r)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun safeResolve(destDir: File, entryName: String): File {
        val canonicalDest = destDir.canonicalPath
        val resolved = File(destDir, entryName)
        val canonicalOut = resolved.canonicalPath
        if (!canonicalOut.startsWith(canonicalDest + File.separator) && canonicalOut != canonicalDest) {
            throw SecurityException("Blocked unsafe archive path: $entryName")
        }
        return resolved
    }

    private fun collectRelativeEntries(sources: List<File>): List<Pair<File, String>> {
        val result = mutableListOf<Pair<File, String>>()
        for (src in sources) {
            if (src.isDirectory) {
                val baseParent = src.parentFile?.absolutePath ?: ""
                src.walkTopDown().forEach { child ->
                    if (child.isFile) {
                        val rel = child.absolutePath.removePrefix(baseParent).trimStart(File.separatorChar)
                        result.add(child to rel)
                    }
                }
            } else if (src.isFile) {
                result.add(src to src.name)
            }
        }
        return result
    }

    private fun uniqueArchiveFile(dir: File, base: String, ext: String): File {
        var candidate = File(dir, "$base.$ext")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$counter.$ext")
            counter++
        }
        return candidate
    }
}

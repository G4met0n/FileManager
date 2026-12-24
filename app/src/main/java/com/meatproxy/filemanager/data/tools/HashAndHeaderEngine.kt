package com.meatproxy.filemanager.data.tools

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.coroutineContext

@Immutable
data class FileHashes(
    val md5: String,
    val sha1: String,
    val sha256: String,
    val sha512: String
)

@Immutable
data class FileHeaderInfo(
    val hexPreview: String,
    val asciiPreview: String,
    val detectedFormat: String,
    val expectedExtensions: Set<String>,
    val extensionMismatch: Boolean
)

object HashAndHeaderEngine {

    /**
     * Computes MD5, SHA-1, SHA-256, and SHA-512 in a single streaming 64 KB pass.
     */
    suspend fun computeAllHashes(
        file: File,
        onProgress: (Float) -> Unit = {}
    ): Result<FileHashes> = withContext(Dispatchers.IO) {
        runCatching {
            val md5 = MessageDigest.getInstance("MD5")
            val sha1 = MessageDigest.getInstance("SHA-1")
            val sha256 = MessageDigest.getInstance("SHA-256")
            val sha512 = MessageDigest.getInstance("SHA-512")

            val total = file.length().coerceAtLeast(1L)
            var processed = 0L
            val buf = ByteArray(64 * 1024)

            FileInputStream(file).use { fis ->
                while (true) {
                    coroutineContext.ensureActive()
                    val read = fis.read(buf)
                    if (read <= 0) break
                    md5.update(buf, 0, read)
                    sha1.update(buf, 0, read)
                    sha256.update(buf, 0, read)
                    sha512.update(buf, 0, read)
                    processed += read
                    onProgress((processed.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                }
            }
            onProgress(1f)
            FileHashes(
                md5 = md5.digest().toHex(),
                sha1 = sha1.digest().toHex(),
                sha256 = sha256.digest().toHex(),
                sha512 = sha512.digest().toHex()
            )
        }
    }

    /**
     * Compares a user-pasted checksum against all computed hashes (case-insensitive, ignores spaces).
     * Returns the matched algorithm name (e.g. "SHA-256") or null if no match.
     */
    fun matchHash(hashes: FileHashes, pastedHash: String): String? {
        val clean = pastedHash.trim().replace(" ", "").lowercase(Locale.US)
        if (clean.isEmpty()) return null
        return when (clean) {
            hashes.md5 -> "MD5"
            hashes.sha1 -> "SHA-1"
            hashes.sha256 -> "SHA-256"
            hashes.sha512 -> "SHA-512"
            else -> null
        }
    }

    /**
     * Reads the first 32 bytes to inspect magic numbers and flag extension spoofing/mismatches.
     */
    fun inspectHeader(file: File): FileHeaderInfo {
        val bytes = ByteArray(32)
        val count = runCatching {
            FileInputStream(file).use { it.read(bytes) }.coerceAtLeast(0)
        }.getOrDefault(0)
        val slice = bytes.copyOf(count)

        val hex = slice.joinToString(" ") { "%02X".format(it) }
        val ascii = slice.map { b ->
            val v = b.toInt() and 0xFF
            if (v in 32..126) v.toChar() else '.'
        }.joinToString("")

        val (format, exts) = identifySignature(slice)
        val actualExt = file.extension.lowercase(Locale.US)
        val mismatch = exts.isNotEmpty() && actualExt.isNotEmpty() && actualExt !in exts

        return FileHeaderInfo(
            hexPreview = hex,
            asciiPreview = ascii,
            detectedFormat = format,
            expectedExtensions = exts,
            extensionMismatch = mismatch
        )
    }

    private fun identifySignature(b: ByteArray): Pair<String, Set<String>> {
        fun startsWith(vararg sig: Int): Boolean {
            if (b.size < sig.size) return false
            for (i in sig.indices) {
                if ((b[i].toInt() and 0xFF) != sig[i]) return false
            }
            return true
        }

        return when {
            startsWith(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> "PNG Image" to setOf("png")
            startsWith(0xFF, 0xD8, 0xFF) -> "JPEG Image" to setOf("jpg", "jpeg", "jfif")
            startsWith(0x47, 0x49, 0x46, 0x38) -> "GIF Image" to setOf("gif")
            startsWith(0x52, 0x49, 0x46, 0x46) && b.size >= 12 &&
                String(b, 8, 4, Charsets.US_ASCII) == "WEBP" -> "WebP Image" to setOf("webp")
            startsWith(0x52, 0x49, 0x46, 0x46) && b.size >= 12 &&
                String(b, 8, 4, Charsets.US_ASCII) == "WAVE" -> "WAV Audio" to setOf("wav")
            startsWith(0x25, 0x50, 0x44, 0x46, 0x2D) -> "PDF Document" to setOf("pdf")
            startsWith(0x50, 0x4B, 0x03, 0x04) -> "ZIP / APK / OOXML Archive" to setOf(
                "zip", "apk", "apkm", "xapk", "apks", "docx", "xlsx", "pptx", "jar", "epub", "odt", "ods"
            )
            startsWith(0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C) -> "7-Zip Archive" to setOf("7z")
            startsWith(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07) -> "RAR Archive" to setOf("rar")
            startsWith(0x1F, 0x8B) -> "GZIP Compressed" to setOf("gz", "tgz")
            startsWith(0xFD, 0x37, 0x7A, 0x58, 0x5A, 0x00) -> "XZ Compressed" to setOf("xz")
            startsWith(0x42, 0x5A, 0x68) -> "BZip2 Compressed" to setOf("bz2")
            startsWith(0x7F, 0x45, 0x4C, 0x46) -> "ELF Binary" to setOf("so", "elf", "bin", "")
            startsWith(0x64, 0x65, 0x78, 0x0A) -> "Android DEX Bytecode" to setOf("dex")
            startsWith(0x53, 0x51, 0x4C, 0x69, 0x74, 0x65) -> "SQLite 3 Database" to setOf("db", "sqlite", "sqlite3")
            startsWith(0x66, 0x4C, 0x61, 0x43) -> "FLAC Audio" to setOf("flac")
            startsWith(0x49, 0x44, 0x33) -> "MP3 Audio (ID3v2)" to setOf("mp3")
            startsWith(0xFF, 0xFB) || startsWith(0xFF, 0xF3) || startsWith(0xFF, 0xF2) -> "MP3 Audio" to setOf("mp3")
            startsWith(0x4F, 0x67, 0x67, 0x53) -> "OGG / Opus Audio" to setOf("ogg", "opus", "oga")
            startsWith(0x1A, 0x45, 0xDF, 0xA3) -> "Matroska / WebM Video" to setOf("mkv", "webm", "mka")
            b.size >= 12 && String(b, 4, 4, Charsets.US_ASCII) == "ftyp" -> {
                val brand = String(b, 8, 4, Charsets.US_ASCII)
                if (brand in setOf("heic", "heix", "mif1", "msf1", "avif")) {
                    "HEIF / HEIC Image ($brand)" to setOf("heic", "heif", "avif")
                } else {
                    "MP4 / MOV Media ($brand)" to setOf("mp4", "m4a", "m4v", "mov", "3gp")
                }
            }
            b.isNotEmpty() && b.all { ch ->
                val v = ch.toInt() and 0xFF
                v == 9 || v == 10 || v == 13 || v in 32..126 || v >= 0xC2
            } -> "Plain Text / Source Code" to emptySet()
            else -> "Unknown / Binary" to emptySet()
        }
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
}

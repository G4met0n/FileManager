package com.meatproxy.filemanager.data.tools

import androidx.compose.runtime.Immutable
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Immutable
data class PhotoExifData(
    val dateTimeOriginal: String,
    val cameraMakeModel: String,
    val dimensions: String,
    val hasGps: Boolean
)

@Immutable
data class AudioTagData(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val year: String = "",
    val track: String = "",
    val albumArtBytes: ByteArray? = null
)

object MetadataEngine {

    private val exifDateFormat = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)

    fun isEditablePhoto(file: File): Boolean {
        return file.extension.lowercase(Locale.US) in setOf("jpg", "jpeg", "webp", "png", "dng")
    }

    fun isEditableAudio(file: File): Boolean {
        return file.extension.lowercase(Locale.US) in setOf("mp3", "flac")
    }

    // ---- Photo EXIF ----

    suspend fun readPhotoExif(file: File): PhotoExifData = withContext(Dispatchers.IO) {
        runCatching {
            val exif = ExifInterface(file.absolutePath)
            val dt = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                ?: exifDateFormat.format(Date(file.lastModified()))
            val make = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty().trim()
            val model = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty().trim()
            val camera = listOf(make, model).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "Unknown" }
            val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
            val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
            val dims = if (w > 0 && h > 0) "${w} × ${h}" else "Unknown"
            val hasGps = exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE) != null ||
                exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE) != null
            PhotoExifData(dt, camera, dims, hasGps)
        }.getOrElse {
            PhotoExifData(
                dateTimeOriginal = exifDateFormat.format(Date(file.lastModified())),
                cameraMakeModel = "Unknown",
                dimensions = "Unknown",
                hasGps = false
            )
        }
    }

    suspend fun updatePhotoTimestamp(file: File, newExifDateTime: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = exifDateFormat.parse(newExifDateTime.trim())
                ?: throw IllegalArgumentException("Use format yyyy:MM:dd HH:mm:ss")
            val exif = ExifInterface(file.absolutePath)
            val formatted = exifDateFormat.format(parsed)
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, formatted)
            exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, formatted)
            exif.setAttribute(ExifInterface.TAG_DATETIME, formatted)
            exif.saveAttributes()
            file.setLastModified(parsed.time)
            Unit
        }
    }

    suspend fun stripPhotoExifAndGps(file: File): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val exif = ExifInterface(file.absolutePath)
            val tagsToClear = listOf(
                ExifInterface.TAG_GPS_LATITUDE,
                ExifInterface.TAG_GPS_LATITUDE_REF,
                ExifInterface.TAG_GPS_LONGITUDE,
                ExifInterface.TAG_GPS_LONGITUDE_REF,
                ExifInterface.TAG_GPS_ALTITUDE,
                ExifInterface.TAG_GPS_ALTITUDE_REF,
                ExifInterface.TAG_GPS_TIMESTAMP,
                ExifInterface.TAG_GPS_DATESTAMP,
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_SOFTWARE,
                ExifInterface.TAG_ARTIST,
                ExifInterface.TAG_COPYRIGHT,
                ExifInterface.TAG_USER_COMMENT
            )
            tagsToClear.forEach { exif.setAttribute(it, null) }
            exif.saveAttributes()
        }
    }

    // ---- Pure-Kotlin MP3 (ID3v2.3) & FLAC (Vorbis Comment) Tag Engine ----

    suspend fun readAudioTags(file: File): AudioTagData = withContext(Dispatchers.IO) {
        when (file.extension.lowercase(Locale.US)) {
            "mp3" -> readMp3Id3v2(file)
            "flac" -> readFlacVorbis(file)
            else -> AudioTagData()
        }
    }

    suspend fun writeAudioTags(file: File, tags: AudioTagData): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            when (file.extension.lowercase(Locale.US)) {
                "mp3" -> writeMp3Id3v2(file, tags)
                "flac" -> writeFlacVorbis(file, tags)
                else -> throw IllegalArgumentException("Unsupported audio format")
            }
        }
    }

    private fun readMp3Id3v2(file: File): AudioTagData {
        var title = ""
        var artist = ""
        var album = ""
        var year = ""
        var track = ""
        var art: ByteArray? = null

        runCatching {
            RandomAccessFile(file, "r").use { raf ->
                if (raf.length() < 10) return@use
                val header = ByteArray(10)
                raf.readFully(header)
                if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
                    return@use
                }
                val majorVersion = header[3].toInt() and 0xFF
                val tagSize = decodeSyncsafe(header, 6)
                val body = ByteArray(minOf(tagSize.toLong(), raf.length() - 10).toInt())
                raf.readFully(body)

                var pos = 0
                while (pos + 10 <= body.size) {
                    val frameId = String(body, pos, 4, Charsets.US_ASCII)
                    if (frameId[0] == '\u0000') break
                    val frameSize = if (majorVersion >= 4) {
                        decodeSyncsafe(body, pos + 4)
                    } else {
                        decodeBigEndianInt(body, pos + 4)
                    }
                    pos += 10
                    if (frameSize <= 0 || pos + frameSize > body.size) break
                    val frameBytes = body.copyOfRange(pos, pos + frameSize)
                    pos += frameSize

                    when (frameId) {
                        "TIT2" -> title = decodeId3Text(frameBytes)
                        "TPE1" -> artist = decodeId3Text(frameBytes)
                        "TALB" -> album = decodeId3Text(frameBytes)
                        "TYER", "TDRC" -> if (year.isEmpty()) year = decodeId3Text(frameBytes)
                        "TRCK" -> track = decodeId3Text(frameBytes)
                        "APIC" -> art = extractApicImage(frameBytes)
                    }
                }
            }
        }
        return AudioTagData(title, artist, album, year, track, art)
    }

    private fun writeMp3Id3v2(file: File, tags: AudioTagData) {
        // Determine audio payload offset after any existing ID3v2 header
        var audioStart = 0L
        RandomAccessFile(file, "r").use { raf ->
            if (raf.length() >= 10) {
                val h = ByteArray(10)
                raf.readFully(h)
                if (h[0] == 'I'.code.toByte() && h[1] == 'D'.code.toByte() && h[2] == '3'.code.toByte()) {
                    audioStart = 10L + decodeSyncsafe(h, 6).toLong()
                }
            }
        }

        val framesBaos = ByteArrayOutputStream()
        fun addTextFrame(id: String, value: String) {
            if (value.isBlank()) return
            val utf8 = value.toByteArray(Charsets.UTF_8)
            val payload = ByteArray(1 + utf8.size)
            payload[0] = 3 // UTF-8 encoding
            System.arraycopy(utf8, 0, payload, 1, utf8.size)
            framesBaos.write(id.toByteArray(Charsets.US_ASCII))
            framesBaos.write(encodeBigEndianInt(payload.size))
            framesBaos.write(byteArrayOf(0, 0))
            framesBaos.write(payload)
        }

        addTextFrame("TIT2", tags.title)
        addTextFrame("TPE1", tags.artist)
        addTextFrame("TALB", tags.album)
        addTextFrame("TYER", tags.year)
        addTextFrame("TRCK", tags.track)

        tags.albumArtBytes?.let { artBytes ->
            if (artBytes.isNotEmpty()) {
                val mime = if (artBytes.size >= 4 && artBytes[0] == 0x89.toByte() && artBytes[1] == 0x50.toByte()) {
                    "image/png"
                } else {
                    "image/jpeg"
                }
                val apic = ByteArrayOutputStream()
                apic.write(0) // ISO-8859-1
                apic.write(mime.toByteArray(Charsets.US_ASCII))
                apic.write(0) // null terminator
                apic.write(3) // front cover
                apic.write(0) // empty description null terminator
                apic.write(artBytes)
                val payload = apic.toByteArray()
                framesBaos.write("APIC".toByteArray(Charsets.US_ASCII))
                framesBaos.write(encodeBigEndianInt(payload.size))
                framesBaos.write(byteArrayOf(0, 0))
                framesBaos.write(payload)
            }
        }

        val frameBytes = framesBaos.toByteArray()
        val header = ByteArray(10)
        header[0] = 'I'.code.toByte()
        header[1] = 'D'.code.toByte()
        header[2] = '3'.code.toByte()
        header[3] = 3 // ID3v2.3
        header[4] = 0
        header[5] = 0
        val syncSize = encodeSyncsafe(frameBytes.size)
        System.arraycopy(syncSize, 0, header, 6, 4)

        val tempFile = File(file.parentFile, ".tmp_${System.nanoTime()}_${file.name}")
        FileOutputStream(tempFile).use { fos ->
            fos.write(header)
            fos.write(frameBytes)
            RandomAccessFile(file, "r").use { raf ->
                if (audioStart < raf.length()) {
                    raf.seek(audioStart)
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = raf.read(buf)
                        if (r <= 0) break
                        fos.write(buf, 0, r)
                    }
                }
            }
        }
        if (!tempFile.renameTo(file)) {
            tempFile.copyTo(file, overwrite = true)
            tempFile.delete()
        }
    }

    private fun readFlacVorbis(file: File): AudioTagData {
        var title = ""
        var artist = ""
        var album = ""
        var year = ""
        var track = ""
        runCatching {
            RandomAccessFile(file, "r").use { raf ->
                if (raf.length() < 8) return@use
                val magic = ByteArray(4)
                raf.readFully(magic)
                if (String(magic, Charsets.US_ASCII) != "fLaC") return@use

                var isLast = false
                while (!isLast && raf.filePointer + 4 <= raf.length()) {
                    val b0 = raf.read()
                    isLast = (b0 and 0x80) != 0
                    val blockType = b0 and 0x7F
                    val length = ((raf.read() and 0xFF) shl 16) or ((raf.read() and 0xFF) shl 8) or (raf.read() and 0xFF)
                    if (blockType == 4) { // VORBIS_COMMENT
                        val data = ByteArray(length)
                        raf.readFully(data)
                        val map = parseVorbisComment(data)
                        title = map["TITLE"].orEmpty()
                        artist = map["ARTIST"].orEmpty()
                        album = map["ALBUM"].orEmpty()
                        year = map["DATE"].orEmpty()
                        track = map["TRACKNUMBER"].orEmpty()
                        break
                    } else {
                        raf.seek(raf.filePointer + length)
                    }
                }
            }
        }
        return AudioTagData(title, artist, album, year, track)
    }

    private fun writeFlacVorbis(file: File, tags: AudioTagData) {
        val raw = file.readBytes()
        if (raw.size < 8 || String(raw, 0, 4, Charsets.US_ASCII) != "fLaC") {
            throw IllegalArgumentException("Invalid FLAC file")
        }
        val blocks = mutableListOf<Pair<Int, ByteArray>>()
        var pos = 4
        var isLast = false
        while (!isLast && pos + 4 <= raw.size) {
            val b0 = raw[pos].toInt() and 0xFF
            isLast = (b0 and 0x80) != 0
            val blockType = b0 and 0x7F
            val len = ((raw[pos + 1].toInt() and 0xFF) shl 16) or
                ((raw[pos + 2].toInt() and 0xFF) shl 8) or
                (raw[pos + 3].toInt() and 0xFF)
            pos += 4
            if (pos + len > raw.size) break
            if (blockType != 4) {
                blocks.add(blockType to raw.copyOfRange(pos, pos + len))
            }
            pos += len
        }
        val audioFramesOffset = pos
        val vorbisPayload = buildVorbisComment(tags)
        blocks.add(4 to vorbisPayload)

        val tempFile = File(file.parentFile, ".tmp_${System.nanoTime()}_${file.name}")
        FileOutputStream(tempFile).use { fos ->
            fos.write("fLaC".toByteArray(Charsets.US_ASCII))
            blocks.forEachIndexed { idx, (type, payload) ->
                val lastFlag = if (idx == blocks.lastIndex) 0x80 else 0
                fos.write(lastFlag or (type and 0x7F))
                fos.write((payload.size shr 16) and 0xFF)
                fos.write((payload.size shr 8) and 0xFF)
                fos.write(payload.size and 0xFF)
                fos.write(payload)
            }
            if (audioFramesOffset < raw.size) {
                fos.write(raw, audioFramesOffset, raw.size - audioFramesOffset)
            }
        }
        if (!tempFile.renameTo(file)) {
            tempFile.copyTo(file, overwrite = true)
            tempFile.delete()
        }
    }

    private fun parseVorbisComment(data: ByteArray): Map<String, String> {
        val result = mutableMapOf<String, String>()
        if (data.size < 8) return result
        var pos = 0
        val vendorLen = decodeLittleEndianInt(data, pos); pos += 4 + vendorLen
        if (pos + 4 > data.size) return result
        val count = decodeLittleEndianInt(data, pos); pos += 4
        for (i in 0 until count) {
            if (pos + 4 > data.size) break
            val len = decodeLittleEndianInt(data, pos); pos += 4
            if (pos + len > data.size) break
            val entry = String(data, pos, len, Charsets.UTF_8); pos += len
            val eq = entry.indexOf('=')
            if (eq > 0) {
                result[entry.substring(0, eq).uppercase(Locale.US)] = entry.substring(eq + 1)
            }
        }
        return result
    }

    private fun buildVorbisComment(tags: AudioTagData): ByteArray {
        val baos = ByteArrayOutputStream()
        val vendor = "FileManager".toByteArray(Charsets.UTF_8)
        baos.write(encodeLittleEndianInt(vendor.size))
        baos.write(vendor)

        val entries = buildList {
            if (tags.title.isNotBlank()) add("TITLE=${tags.title}")
            if (tags.artist.isNotBlank()) add("ARTIST=${tags.artist}")
            if (tags.album.isNotBlank()) add("ALBUM=${tags.album}")
            if (tags.year.isNotBlank()) add("DATE=${tags.year}")
            if (tags.track.isNotBlank()) add("TRACKNUMBER=${tags.track}")
        }
        baos.write(encodeLittleEndianInt(entries.size))
        for (e in entries) {
            val bytes = e.toByteArray(Charsets.UTF_8)
            baos.write(encodeLittleEndianInt(bytes.size))
            baos.write(bytes)
        }
        return baos.toByteArray()
    }

    private fun decodeId3Text(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val enc = bytes[0].toInt() and 0xFF
        val content = bytes.copyOfRange(1, bytes.size)
        val raw = when (enc) {
            0 -> String(content, Charsets.ISO_8859_1)
            1 -> String(content, Charsets.UTF_16)
            2 -> String(content, Charsets.UTF_16BE)
            else -> String(content, Charsets.UTF_8)
        }
        return raw.trimEnd('\u0000').trim()
    }

    private fun extractApicImage(bytes: ByteArray): ByteArray? {
        if (bytes.size < 6) return null
        var i = 1
        while (i < bytes.size && bytes[i] != 0.toByte()) i++ // skip MIME
        i += 2 // skip null + picture type
        if (i >= bytes.size) return null
        while (i < bytes.size && bytes[i] != 0.toByte()) i++ // skip description
        i += 1
        if (i >= bytes.size) return null
        return bytes.copyOfRange(i, bytes.size)
    }

    private fun decodeSyncsafe(b: ByteArray, offset: Int): Int =
        ((b[offset].toInt() and 0x7F) shl 21) or
            ((b[offset + 1].toInt() and 0x7F) shl 14) or
            ((b[offset + 2].toInt() and 0x7F) shl 7) or
            (b[offset + 3].toInt() and 0x7F)

    private fun encodeSyncsafe(v: Int): ByteArray = byteArrayOf(
        ((v shr 21) and 0x7F).toByte(),
        ((v shr 14) and 0x7F).toByte(),
        ((v shr 7) and 0x7F).toByte(),
        (v and 0x7F).toByte()
    )

    private fun decodeBigEndianInt(b: ByteArray, offset: Int): Int =
        ((b[offset].toInt() and 0xFF) shl 24) or
            ((b[offset + 1].toInt() and 0xFF) shl 16) or
            ((b[offset + 2].toInt() and 0xFF) shl 8) or
            (b[offset + 3].toInt() and 0xFF)

    private fun encodeBigEndianInt(v: Int): ByteArray = byteArrayOf(
        ((v shr 24) and 0xFF).toByte(),
        ((v shr 16) and 0xFF).toByte(),
        ((v shr 8) and 0xFF).toByte(),
        (v and 0xFF).toByte()
    )

    private fun decodeLittleEndianInt(b: ByteArray, offset: Int): Int =
        (b[offset].toInt() and 0xFF) or
            ((b[offset + 1].toInt() and 0xFF) shl 8) or
            ((b[offset + 2].toInt() and 0xFF) shl 16) or
            ((b[offset + 3].toInt() and 0xFF) shl 24)

    private fun encodeLittleEndianInt(v: Int): ByteArray = byteArrayOf(
        (v and 0xFF).toByte(),
        ((v shr 8) and 0xFF).toByte(),
        ((v shr 16) and 0xFF).toByte(),
        ((v shr 24) and 0xFF).toByte()
    )
}

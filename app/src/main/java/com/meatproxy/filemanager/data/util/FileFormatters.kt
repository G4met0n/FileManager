package com.meatproxy.filemanager.data.util

import com.meatproxy.filemanager.data.model.ArchiveFilter
import com.meatproxy.filemanager.data.model.DocFilter
import com.meatproxy.filemanager.data.model.FileGroup
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.model.MusicFilter
import com.meatproxy.filemanager.data.model.SortBy
import com.meatproxy.filemanager.data.model.SortOrder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

object FileFormatters {

    private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val shortDateFormatter = DateTimeFormatter.ofPattern("MM/dd", Locale.US)
    private val fullDateFormatter = DateTimeFormatter.ofPattern("MM/dd/yyyy", Locale.US)
    private val monthDayFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val monthDayYearFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> formatTrimmed(bytes / gb) + " GB"
            bytes >= mb -> formatTrimmed(bytes / mb) + " MB"
            bytes >= kb -> formatTrimmed(bytes / kb) + " KB"
            else -> "$bytes B"
        }
    }

    private fun formatTrimmed(value: Double): String {
        val formatted = String.format(Locale.US, "%.2f", value)
        return formatted.trimEnd('0').trimEnd('.')
    }

    fun formatRelativeDateGroup(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val itemDate = Instant.ofEpochMilli(timestampMs).atZone(zoneId).toLocalDate()
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val daysBetween = ChronoUnit.DAYS.between(itemDate, today)
        return when {
            daysBetween <= 0L -> "Today"
            daysBetween == 1L -> "Yesterday"
            daysBetween in 2L..6L -> "$daysBetween days ago"
            itemDate.year == today.year -> itemDate.format(monthDayFormatter)
            else -> itemDate.format(monthDayYearFormatter)
        }
    }

    fun formatItemTimeOrDate(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val zoned = Instant.ofEpochMilli(timestampMs).atZone(zoneId)
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        return if (zoned.toLocalDate() == today) {
            zoned.format(timeFormatter)
        } else {
            zoned.format(shortDateFormatter)
        }
    }

    fun formatFolderDate(
        timestampMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val zoned = Instant.ofEpochMilli(timestampMs).atZone(zoneId)
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        return if (zoned.toLocalDate() == today) {
            zoned.format(timeFormatter)
        } else {
            zoned.format(fullDateFormatter)
        }
    }

    fun formatTimeOnly(
        timestampMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        return Instant.ofEpochMilli(timestampMs).atZone(zoneId).format(timeFormatter)
    }

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "0:00"
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatItemCount(count: Int): String {
        return if (count == 1) "1 item" else "$count items"
    }

    fun middleEllipsize(text: String, maxChars: Int = 24): String {
        if (text.length <= maxChars || maxChars < 6) return text
        val dotIndex = text.lastIndexOf('.')
        val extPart = if (dotIndex > 0 && text.length - dotIndex <= 6) {
            text.substring(dotIndex)
        } else {
            ""
        }
        val tailLen = (extPart.length + 4).coerceAtMost(maxChars / 2)
        val headLen = (maxChars - tailLen - 1).coerceAtLeast(3)
        return text.take(headLen) + "…" + text.takeLast(tailLen)
    }

    fun matchesDocFilter(item: FileItem, filter: DocFilter): Boolean {
        val ext = item.extension.lowercase(Locale.US)
        return when (filter) {
            DocFilter.ALL -> true
            DocFilter.DOC -> ext in setOf("doc", "docx", "rtf", "odt")
            DocFilter.XLS -> ext in setOf("xls", "xlsx", "csv", "ods")
            DocFilter.PDF -> ext == "pdf"
            DocFilter.PPT -> ext in setOf("ppt", "pptx", "odp")
            DocFilter.OTHER -> ext !in setOf("doc", "docx", "rtf", "odt", "xls", "xlsx", "csv", "ods", "pdf", "ppt", "pptx", "odp")
        }
    }

    fun matchesMusicFilter(item: FileItem, filter: MusicFilter): Boolean {
        val ext = item.extension.lowercase(Locale.US)
        return when (filter) {
            MusicFilter.ALL -> true
            MusicFilter.MP3 -> ext == "mp3"
            MusicFilter.OPUS -> ext == "opus"
            MusicFilter.WAV -> ext == "wav"
            MusicFilter.FLAC -> ext == "flac"
            MusicFilter.OTHER -> ext !in setOf("mp3", "opus", "wav", "flac")
        }
    }

    fun matchesArchiveFilter(item: FileItem, filter: ArchiveFilter): Boolean {
        val ext = item.extension.lowercase(Locale.US)
        return when (filter) {
            ArchiveFilter.ALL -> true
            ArchiveFilter.ZIP -> ext == "zip"
            ArchiveFilter.RAR -> ext == "rar"
            ArchiveFilter.SEVEN_Z -> ext == "7z"
            ArchiveFilter.TAR -> ext in setOf("tar", "gz", "tgz", "bz2", "xz")
            ArchiveFilter.OTHER -> ext !in setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz")
        }
    }

    fun groupByDate(
        items: List<FileItem>,
        reverse: Boolean = true,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<FileGroup> {
        if (items.isEmpty()) return emptyList()
        val sorted = if (reverse) {
            items.sortedByDescending { it.lastModifiedMs }
        } else {
            items.sortedBy { it.lastModifiedMs }
        }
        val grouped = LinkedHashMap<LocalDate, MutableList<FileItem>>()
        for (item in sorted) {
            val date = Instant.ofEpochMilli(item.lastModifiedMs).atZone(zoneId).toLocalDate()
            grouped.getOrPut(date) { mutableListOf() }.add(item)
        }
        return grouped.map { (date, list) ->
            val label = formatRelativeDateGroup(list.first().lastModifiedMs, nowMs, zoneId)
            FileGroup(
                id = "date_$date",
                title = label,
                totalCount = list.size,
                items = list
            )
        }
    }

    fun groupByFileSource(
        items: List<FileItem>,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<FileGroup> {
        if (items.isEmpty()) return emptyList()
        val sorted = items.sortedByDescending { it.lastModifiedMs }
        val grouped = LinkedHashMap<String, MutableList<FileItem>>()
        for (item in sorted) {
            grouped.getOrPut(item.sourceName) { mutableListOf() }.add(item)
        }
        return grouped.map { (source, list) ->
            val latestDate = formatRelativeDateGroup(list.first().lastModifiedMs, nowMs, zoneId)
            val parentPath = list.firstOrNull()?.path?.substringBeforeLast('/', "")
            FileGroup(
                id = "source_$source",
                title = source,
                subtitle = latestDate,
                totalCount = list.size,
                items = list,
                sourcePath = parentPath
            )
        }
    }

    fun groupAndSort(
        items: List<FileItem>,
        sortBy: SortBy,
        sortOrder: SortOrder,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<FileGroup> {
        if (items.isEmpty()) return emptyList()
        val isReverse = sortOrder == SortOrder.REVERSE
        return when (sortBy) {
            SortBy.TIME_MODIFIED -> groupByDate(items, reverse = isReverse, nowMs = nowMs, zoneId = zoneId)
            SortBy.NAME -> {
                val sorted = if (isReverse) {
                    items.sortedWith(compareByDescending<FileItem> { it.name.lowercase(Locale.US) })
                } else {
                    items.sortedWith(compareBy<FileItem> { it.name.lowercase(Locale.US) })
                }
                val grouped = LinkedHashMap<String, MutableList<FileItem>>()
                for (item in sorted) {
                    val firstChar = item.name.firstOrNull()?.let { ch ->
                        if (ch.isLetter()) ch.toString() else "#"
                    } ?: "#"
                    grouped.getOrPut(firstChar) { mutableListOf() }.add(item)
                }
                grouped.map { (letter, list) ->
                    FileGroup(
                        id = "name_$letter",
                        title = letter,
                        totalCount = list.size,
                        items = list
                    )
                }
            }
            SortBy.SIZE -> {
                val sorted = if (isReverse) {
                    items.sortedByDescending { it.sizeBytes }
                } else {
                    items.sortedBy { it.sizeBytes }
                }
                val grouped = LinkedHashMap<String, MutableList<FileItem>>()
                for (item in sorted) {
                    val bucket = sizeBucketLabel(item.sizeBytes)
                    grouped.getOrPut(bucket) { mutableListOf() }.add(item)
                }
                grouped.map { (bucket, list) ->
                    FileGroup(
                        id = "size_$bucket",
                        title = bucket,
                        totalCount = list.size,
                        items = list
                    )
                }
            }
            SortBy.TYPE -> {
                val sorted = if (isReverse) {
                    items.sortedWith(
                        compareByDescending<FileItem> { it.extension.ifEmpty { "other" } }
                            .thenByDescending { it.lastModifiedMs }
                    )
                } else {
                    items.sortedWith(
                        compareBy<FileItem> { it.extension.ifEmpty { "other" } }
                            .thenBy { it.name.lowercase(Locale.US) }
                    )
                }
                val grouped = LinkedHashMap<String, MutableList<FileItem>>()
                for (item in sorted) {
                    val ext = item.extension.ifEmpty { "other" }
                    grouped.getOrPut(ext) { mutableListOf() }.add(item)
                }
                grouped.map { (ext, list) ->
                    FileGroup(
                        id = "type_$ext",
                        title = ext,
                        totalCount = list.size,
                        items = list
                    )
                }
            }
        }
    }

    fun sizeBucketLabel(bytes: Long): String {
        val kb = 1024L
        val mb = kb * 1024L
        val gb = mb * 1024L
        return when {
            bytes >= gb -> "> 1 GB"
            bytes >= 100 * mb -> "100 MB - 1 GB"
            bytes >= 10 * mb -> "10 MB - 100 MB"
            bytes >= mb -> "1 MB - 10 MB"
            bytes >= 100 * kb -> "100 KB - 1 MB"
            else -> "< 100 KB"
        }
    }

    fun daysLeftInTrash(deletedAtMs: Long, nowMs: Long = System.currentTimeMillis()): Int {
        val elapsedDays = abs(nowMs - deletedAtMs) / (24L * 60L * 60L * 1000L)
        return (30 - elapsedDays.toInt()).coerceIn(0, 30)
    }
}

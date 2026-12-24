package com.meatproxy.filemanager.data.tools

import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class RenameCaseMode(val label: String) {
    UNCHANGED("Unchanged"),
    LOWERCASE("lowercase"),
    UPPERCASE("UPPERCASE"),
    TITLE_CASE("Title Case")
}

data class BatchRenameRules(
    val findText: String = "",
    val replaceText: String = "",
    val useRegex: Boolean = false,
    val prefix: String = "",
    val suffix: String = "",
    val addSequence: Boolean = false,
    val sequenceStart: Int = 1,
    val sequencePadding: Int = 3,
    val sequenceStep: Int = 1,
    val caseMode: RenameCaseMode = RenameCaseMode.UNCHANGED
)

data class RenamePreviewItem(
    val sourceFile: File,
    val originalName: String,
    val newName: String,
    val hasConflict: Boolean = false,
    val error: String? = null
)

object BatchRenameEngine {

    private val exifFormats = listOf("yyyy:MM:dd HH:mm:ss", "yyyy-MM-dd HH:mm:ss")

    /**
     * Computes live before -> after previews for all files, supporting:
     * - Plain or Regex Find & Replace (with $1 capture groups)
     * - Date tokens in prefix/suffix/replace: {YYYY}, {MM}, {DD}, {HH}, {mm}
     * - Sequential numbering with configurable start, zero-padding, and step
     * - Case transformation & collision detection
     */
    fun buildPreview(
        files: List<File>,
        rules: BatchRenameRules,
        timestampProvider: (File) -> Long = { it.lastModified() },
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<RenamePreviewItem> {
        val compiledRegex = if (rules.useRegex && rules.findText.isNotEmpty()) {
            runCatching { Regex(rules.findText) }.getOrNull()
        } else null
        val regexError = if (rules.useRegex && rules.findText.isNotEmpty() && compiledRegex == null) {
            "Invalid regex"
        } else null

        val rawPreviews = files.mapIndexed { idx, file ->
            val orig = file.name
            val dotIdx = if (!file.isDirectory) orig.lastIndexOf('.') else -1
            val baseOrig = if (dotIdx > 0) orig.substring(0, dotIdx) else orig
            val ext = if (dotIdx > 0) orig.substring(dotIdx) else ""

            val ts = timestampProvider(file)
            val zoned = Instant.ofEpochMilli(ts).atZone(zoneId)
            fun expandTokens(s: String): String {
                if (!s.contains('{')) return s
                return s
                    .replace("{YYYY}", zoned.format(DateTimeFormatter.ofPattern("yyyy", Locale.US)))
                    .replace("{MM}", zoned.format(DateTimeFormatter.ofPattern("MM", Locale.US)))
                    .replace("{DD}", zoned.format(DateTimeFormatter.ofPattern("dd", Locale.US)))
                    .replace("{HH}", zoned.format(DateTimeFormatter.ofPattern("HH", Locale.US)))
                    .replace("{mm}", zoned.format(DateTimeFormatter.ofPattern("mm", Locale.US)))
            }

            var base = baseOrig
            if (rules.findText.isNotEmpty()) {
                val expandedReplace = expandTokens(rules.replaceText)
                base = if (rules.useRegex) {
                    if (compiledRegex != null) {
                        runCatching { compiledRegex.replace(base, expandedReplace) }.getOrDefault(base)
                    } else base
                } else {
                    base.replace(rules.findText, expandedReplace)
                }
            }

            val seqPart = if (rules.addSequence) {
                val num = rules.sequenceStart + idx * rules.sequenceStep.coerceAtLeast(1)
                val pad = rules.sequencePadding.coerceIn(1, 6)
                "_" + num.toString().padStart(pad, '0')
            } else ""

            base = expandTokens(rules.prefix) + base + expandTokens(rules.suffix) + seqPart

            base = when (rules.caseMode) {
                RenameCaseMode.UNCHANGED -> base
                RenameCaseMode.LOWERCASE -> base.lowercase(Locale.US)
                RenameCaseMode.UPPERCASE -> base.uppercase(Locale.US)
                RenameCaseMode.TITLE_CASE -> base.split(" ", "_", "-").joinToString(" ") { word ->
                    word.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
                }
            }

            val candidate = (base.trim().ifEmpty { baseOrig }) + ext
            RenamePreviewItem(
                sourceFile = file,
                originalName = orig,
                newName = candidate,
                error = regexError
            )
        }

        // Detect duplicate target paths in the same parent folder
        val targetPathCounts = rawPreviews.groupingBy {
            File(it.sourceFile.parentFile, it.newName).absolutePath.lowercase(Locale.US)
        }.eachCount()

        val sourceSet = files.map { it.absolutePath.lowercase(Locale.US) }.toSet()

        return rawPreviews.map { item ->
            val targetFile = File(item.sourceFile.parentFile, item.newName)
            val targetKey = targetFile.absolutePath.lowercase(Locale.US)
            val duplicateInBatch = (targetPathCounts[targetKey] ?: 0) > 1
            val existsOutsideBatch = targetFile.exists() && targetKey !in sourceSet
            val invalidChars = item.newName.contains('/') || item.newName.contains('\\')
            item.copy(
                hasConflict = duplicateInBatch || existsOutsideBatch || invalidChars,
                error = item.error ?: when {
                    invalidChars -> "Invalid characters"
                    duplicateInBatch -> "Duplicate name in batch"
                    existsOutsideBatch -> "Already exists"
                    else -> null
                }
            )
        }
    }

    fun readBestTimestamp(file: File): Long {
        val ext = file.extension.lowercase(Locale.US)
        if (ext in setOf("jpg", "jpeg", "webp", "png", "heic", "dng")) {
            runCatching {
                val exif = ExifInterface(file.absolutePath)
                val raw = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                if (!raw.isNullOrBlank()) {
                    for (fmt in exifFormats) {
                        val parsed = runCatching { SimpleDateFormat(fmt, Locale.US).parse(raw)?.time }.getOrNull()
                        if (parsed != null) return parsed
                    }
                }
            }
        }
        return file.lastModified()
    }

    /**
     * Applies non-conflicting renames using a 2-phase temp rename to safely handle swaps.
     */
    suspend fun execute(previews: List<RenamePreviewItem>): Int = withContext(Dispatchers.IO) {
        val actionable = previews.filter { !it.hasConflict && it.error == null && it.originalName != it.newName }
        if (actionable.isEmpty()) return@withContext 0

        val tempMoves = mutableListOf<Pair<File, File>>()
        for ((index, item) in actionable.withIndex()) {
            val parent = item.sourceFile.parentFile ?: continue
            val tempFile = File(parent, ".fm_ren_${System.nanoTime()}_$index")
            if (item.sourceFile.renameTo(tempFile)) {
                tempMoves.add(tempFile to File(parent, item.newName))
            }
        }

        var renamed = 0
        for ((tempFile, finalTarget) in tempMoves) {
            if (tempFile.renameTo(finalTarget)) {
                renamed++
            }
        }
        renamed
    }
}

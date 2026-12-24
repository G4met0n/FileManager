package com.meatproxy.filemanager.data.tools

import android.content.Context
import androidx.compose.runtime.Immutable
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.util.Locale

@Immutable
data class ContentSearchMatch(
    val id: String,
    val filePath: String,
    val fileName: String,
    val parentFolder: String,
    val lineNumber: Int,
    val snippet: String,
    val matchedText: String,
    val isPdf: Boolean = false
)

object ContentSearchEngine {

    val TEXT_CODE_EXTENSIONS = setOf(
        "txt", "md", "markdown", "log", "csv", "tsv",
        "kt", "kts", "java", "py", "js", "jsx", "ts", "tsx",
        "json", "xml", "html", "htm", "css", "scss",
        "sql", "yaml", "yml", "toml", "ini", "cfg", "conf", "properties",
        "sh", "bash", "zsh", "c", "h", "cpp", "hpp", "rs", "go", "rb", "php", "gradle"
    )

    @Volatile
    private var pdfBoxReady = false

    fun isSearchableTextFile(file: File): Boolean {
        val ext = file.extension.lowercase(Locale.US)
        return ext in TEXT_CODE_EXTENSIONS
    }

    /**
     * Streams content matches (plain text or regex) across plain text, source code, and PDF files
     * without waiting for OS indexing.
     */
    fun searchContents(
        context: Context?,
        rootDir: File,
        query: String,
        useRegex: Boolean,
        includePdfs: Boolean = true,
        maxResults: Int = 150
    ): Flow<ContentSearchMatch> = flow {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@flow

        val regex: Regex? = if (useRegex) {
            Regex(trimmed, RegexOption.IGNORE_CASE)
        } else null
        val lowerQuery = trimmed.lowercase(Locale.US)

        if (includePdfs && context != null && !pdfBoxReady) {
            runCatching {
                PDFBoxResourceLoader.init(context.applicationContext)
                pdfBoxReady = true
            }
        }

        val stack = ArrayDeque<File>()
        stack.add(rootDir)
        var emitted = 0

        while (stack.isNotEmpty() && emitted < maxResults) {
            currentCoroutineContext().ensureActive()
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (emitted >= maxResults) break
                if (child.name.startsWith(".")) continue
                if (child.isDirectory) {
                    if (child.name != "Android") stack.add(child)
                    continue
                }
                val ext = child.extension.lowercase(Locale.US)
                if (ext in TEXT_CODE_EXTENSIONS && child.length() in 1L..(8L * 1024 * 1024)) {
                    val matches = searchTextFile(child, lowerQuery, regex, maxPerFile = 3)
                    for (m in matches) {
                        if (emitted >= maxResults) break
                        emit(m)
                        emitted++
                    }
                } else if (includePdfs && ext == "pdf" && child.length() in 1L..(15L * 1024 * 1024)) {
                    val match = searchPdfFile(child, lowerQuery, regex)
                    if (match != null) {
                        emit(match)
                        emitted++
                    }
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    fun searchTextFile(
        file: File,
        lowerQuery: String,
        regex: Regex?,
        maxPerFile: Int = 5
    ): List<ContentSearchMatch> {
        val results = mutableListOf<ContentSearchMatch>()
        runCatching {
            BufferedReader(InputStreamReader(FileInputStream(file), Charsets.UTF_8), 16 * 1024).use { reader ->
                var lineNum = 0
                while (results.size < maxPerFile) {
                    val line = reader.readLine() ?: break
                    lineNum++
                    val hit = findMatchInLine(line, lowerQuery, regex)
                    if (hit != null) {
                        val (matchedText, startIdx) = hit
                        val snippet = buildSnippet(line, startIdx, matchedText.length)
                        results.add(
                            ContentSearchMatch(
                                id = "${file.absolutePath}:$lineNum",
                                filePath = file.absolutePath,
                                fileName = file.name,
                                parentFolder = file.parentFile?.name ?: "Internal storage",
                                lineNumber = lineNum,
                                snippet = snippet,
                                matchedText = matchedText,
                                isPdf = false
                            )
                        )
                    }
                }
            }
        }
        return results
    }

    private fun searchPdfFile(file: File, lowerQuery: String, regex: Regex?): ContentSearchMatch? {
        return runCatching {
            PDDocument.load(file).use { doc ->
                val text = PDFTextStripper().getText(doc) ?: return@use null
                val lines = text.lineSequence()
                var idx = 0
                for (line in lines) {
                    idx++
                    val hit = findMatchInLine(line, lowerQuery, regex)
                    if (hit != null) {
                        val (matchedText, startIdx) = hit
                        return@use ContentSearchMatch(
                            id = "${file.absolutePath}:pdf:$idx",
                            filePath = file.absolutePath,
                            fileName = file.name,
                            parentFolder = file.parentFile?.name ?: "Internal storage",
                            lineNumber = idx,
                            snippet = buildSnippet(line, startIdx, matchedText.length),
                            matchedText = matchedText,
                            isPdf = true
                        )
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun findMatchInLine(line: String, lowerQuery: String, regex: Regex?): Pair<String, Int>? {
        return if (regex != null) {
            val found = regex.find(line) ?: return null
            found.value to found.range.first
        } else {
            val idx = line.lowercase(Locale.US).indexOf(lowerQuery)
            if (idx >= 0) line.substring(idx, (idx + lowerQuery.length).coerceAtMost(line.length)) to idx
            else null
        }
    }

    private fun buildSnippet(line: String, matchStart: Int, matchLen: Int): String {
        val trimmed = line.trim()
        if (trimmed.length <= 120) return trimmed
        val start = (matchStart - 35).coerceAtLeast(0)
        val end = (matchStart + matchLen + 65).coerceAtMost(line.length)
        val prefix = if (start > 0) "…" else ""
        val suffix = if (end < line.length) "…" else ""
        return prefix + line.substring(start, end).trim() + suffix
    }
}

/**
 * Constant-memory RandomAccessFile paged hex row reader (16 bytes per row).
 * Opens multi-GB files instantaneously without loading them into RAM.
 */
object HexReader {
    const val BYTES_PER_ROW = 16

    fun totalRows(fileSizeBytes: Long): Long {
        if (fileSizeBytes <= 0L) return 0L
        return (fileSizeBytes + BYTES_PER_ROW - 1L) / BYTES_PER_ROW
    }

    fun readRow(file: File, rowIndex: Long): HexRowData {
        val offset = rowIndex * BYTES_PER_ROW
        val buf = ByteArray(BYTES_PER_ROW)
        val count = runCatching {
            RandomAccessFile(file, "r").use { raf ->
                if (offset >= raf.length()) 0
                else {
                    raf.seek(offset)
                    raf.read(buf).coerceAtLeast(0)
                }
            }
        }.getOrDefault(0)

        val hexSb = StringBuilder(BYTES_PER_ROW * 3)
        val asciiSb = StringBuilder(BYTES_PER_ROW)
        for (i in 0 until BYTES_PER_ROW) {
            if (i == 8) hexSb.append(' ')
            if (i < count) {
                val v = buf[i].toInt() and 0xFF
                hexSb.append(String.format(Locale.US, "%02X ", v))
                asciiSb.append(if (v in 32..126) v.toChar() else '.')
            } else {
                hexSb.append("   ")
                asciiSb.append(' ')
            }
        }
        return HexRowData(
            offsetHex = String.format(Locale.US, "%08X", offset),
            hexBytes = hexSb.toString().trimEnd(),
            ascii = asciiSb.toString()
        )
    }
}

@Immutable
data class HexRowData(
    val offsetHex: String,
    val hexBytes: String,
    val ascii: String
)

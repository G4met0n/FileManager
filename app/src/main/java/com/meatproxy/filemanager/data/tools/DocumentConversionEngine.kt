package com.meatproxy.filemanager.data.tools

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.MediaScannerConnection
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToInt

enum class PdfCompressionPreset(val label: String, val scale: Float, val jpegQuality: Int, val targetMb: Float? = null) {
    EMAIL_5MB("Email (< 5 MB)", 1.15f, 62, 4.8f),
    MESSAGING_10MB("Messaging (< 10 MB)", 1.35f, 72, 9.6f),
    BALANCED("Balanced", 1.25f, 68, null),
    MAXIMUM("Maximum", 0.9f, 45, null)
}

/**
 * Pure JVM/Kotlin OOXML helper functions (easily unit-testable without Android runtime).
 */
object OoxmlCodec {

    fun extractDocxParagraphs(docxFile: File): List<String> {
        val paragraphs = mutableListOf<String>()
        ZipFile(docxFile).use { zip ->
            val entry = zip.getEntry("word/document.xml") ?: return emptyList()
            zip.getInputStream(entry).use { stream ->
                val doc = DocumentBuilderFactory.newInstance().apply {
                    isNamespaceAware = true
                }.newDocumentBuilder().parse(stream)
                val pNodes = doc.getElementsByTagNameNS("*", "p")
                for (i in 0 until pNodes.length) {
                    val pNode = pNodes.item(i)
                    val sb = StringBuilder()
                    collectTextNodes(pNode, sb)
                    val line = sb.toString().trim()
                    if (line.isNotEmpty()) {
                        paragraphs.add(line)
                    }
                }
            }
        }
        return paragraphs
    }

    private fun collectTextNodes(node: org.w3c.dom.Node, sb: StringBuilder) {
        if (node.localName == "t" || node.nodeName.endsWith(":t") || node.nodeName == "t") {
            sb.append(node.textContent ?: "")
            return
        }
        if (node.localName == "tab") {
            sb.append("    ")
            return
        }
        val children = node.childNodes
        for (i in 0 until children.length) {
            collectTextNodes(children.item(i), sb)
        }
    }

    fun extractXlsxRows(xlsxFile: File): List<String> {
        val rows = mutableListOf<String>()
        ZipFile(xlsxFile).use { zip ->
            val sharedStrings = mutableListOf<String>()
            zip.getEntry("xl/sharedStrings.xml")?.let { ssEntry ->
                zip.getInputStream(ssEntry).use { stream ->
                    val doc = DocumentBuilderFactory.newInstance().apply {
                        isNamespaceAware = true
                    }.newDocumentBuilder().parse(stream)
                    val siNodes = doc.getElementsByTagNameNS("*", "si")
                    for (i in 0 until siNodes.length) {
                        val sb = StringBuilder()
                        collectTextNodes(siNodes.item(i), sb)
                        sharedStrings.add(sb.toString())
                    }
                }
            }

            val sheetEntry = zip.getEntry("xl/worksheets/sheet1.xml") ?: return emptyList()
            zip.getInputStream(sheetEntry).use { stream ->
                val doc = DocumentBuilderFactory.newInstance().apply {
                    isNamespaceAware = true
                }.newDocumentBuilder().parse(stream)
                val rowNodes = doc.getElementsByTagNameNS("*", "row")
                for (r in 0 until rowNodes.length) {
                    val rowElem = rowNodes.item(r) as? org.w3c.dom.Element ?: continue
                    val cells = rowElem.getElementsByTagNameNS("*", "c")
                    val values = mutableListOf<String>()
                    for (c in 0 until cells.length) {
                        val cell = cells.item(c) as? org.w3c.dom.Element ?: continue
                        val type = cell.getAttribute("t")
                        val vNodes = cell.getElementsByTagNameNS("*", "v")
                        val raw = if (vNodes.length > 0) vNodes.item(0).textContent ?: "" else ""
                        val value = if (type == "s") {
                            raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                        } else raw
                        values.add(value)
                    }
                    if (values.any { it.isNotBlank() }) {
                        rows.add(values.joinToString("  |  "))
                    }
                }
            }
        }
        return rows
    }

    /**
     * Writes a valid OOXML .docx archive from a list of text paragraphs.
     */
    fun writeDocxFromParagraphs(paragraphs: List<String>, outFile: File) {
        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""

        val relsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val bodyXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")
            for (para in paragraphs) {
                append("<w:p><w:r><w:t xml:space=\"preserve\">")
                append(escapeXml(para))
                append("</w:t></w:r></w:p>")
            }
            append("</w:body></w:document>")
        }

        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            zos.putNextEntry(ZipEntry("[Content_Types].xml"))
            zos.write(contentTypesXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("_rels/.rels"))
            zos.write(relsXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(bodyXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
    }

    private fun escapeXml(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\t') append(ch)
            }
        }
    }
}

class DocumentConversionEngine(private val context: Context) {

    @Volatile
    private var pdfBoxInitialized = false

    private fun ensurePdfBoxInit() {
        if (!pdfBoxInitialized) {
            PDFBoxResourceLoader.init(context.applicationContext)
            pdfBoxInitialized = true
        }
    }

    /**
     * Smart PDF compression using PdfRenderer -> adaptive JPEG streams embedded in PDFBox PDDocument.
     * Supports presets (Email < 5 MB, Messaging < 10 MB, Balanced, Maximum) or a custom target byte size.
     */
    suspend fun compressPdf(
        source: File,
        preset: PdfCompressionPreset,
        customTargetBytes: Long? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        runCatching {
            ensurePdfBoxInit()
            val pfd = ParcelFileDescriptor.open(source, ParcelFileDescriptor.MODE_READ_ONLY)
            val parent = source.parentFile ?: context.filesDir
            val outFile = ConversionMath.uniqueOutputFile(parent, source.name, "_compressed", "pdf")

            val effectiveTargetBytes = customTargetBytes
                ?: preset.targetMb?.let { (it * 1024 * 1024).toLong() }

            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val pageCount = renderer.pageCount.coerceAtLeast(1)
                    val perPageBudgetBytes = effectiveTargetBytes?.let { (it * 0.90 / pageCount).toLong().coerceAtLeast(18_000L) }

                    PDDocument().use { outDoc ->
                        for (i in 0 until pageCount) {
                            renderer.openPage(i).use { page ->
                                val scale = when {
                                    perPageBudgetBytes != null && perPageBudgetBytes < 50_000L -> 0.85f
                                    perPageBudgetBytes != null && perPageBudgetBytes < 120_000L -> 1.05f
                                    else -> preset.scale
                                }
                                val bmpW = (page.width * scale).roundToInt().coerceIn(300, 2200)
                                val bmpH = (page.height * scale).roundToInt().coerceIn(300, 3000)

                                val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.RGB_565)
                                val canvas = Canvas(bitmap)
                                canvas.drawColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                val jpegBytes = encodePageJpeg(
                                    bitmap = bitmap,
                                    defaultQuality = preset.jpegQuality,
                                    budgetBytes = perPageBudgetBytes
                                )
                                bitmap.recycle()

                                val pdPage = PDPage(PDRectangle(page.width.toFloat(), page.height.toFloat()))
                                outDoc.addPage(pdPage)
                                val pdImage = JPEGFactory.createFromByteArray(outDoc, jpegBytes)
                                PDPageContentStream(outDoc, pdPage).use { cs ->
                                    cs.drawImage(pdImage, 0f, 0f, page.width.toFloat(), page.height.toFloat())
                                }
                            }
                            onProgress(((i + 1).toFloat() / pageCount.toFloat()) * 0.92f)
                        }
                        outDoc.save(outFile)
                    }
                }
            }

            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), null, null)
            onProgress(1f)
            ConversionResult(
                outputFile = outFile,
                originalBytes = source.length(),
                outputBytes = outFile.length()
            )
        }
    }

    private fun encodePageJpeg(bitmap: Bitmap, defaultQuality: Int, budgetBytes: Long?): ByteArray {
        if (budgetBytes == null) {
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, defaultQuality.coerceIn(20, 95), baos)
            return baos.toByteArray()
        }
        var low = 20
        var high = 85
        var best: ByteArray? = null
        while (low <= high) {
            val mid = (low + high) / 2
            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, mid, baos)
            val data = baos.toByteArray()
            if (data.size <= budgetBytes) {
                best = data
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return best ?: ByteArrayOutputStream().also {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 20, it)
        }.toByteArray()
    }

    /**
     * Converts .docx, .xlsx, .txt, .md, or .csv directly to a paginated A4 PDF offline.
     */
    suspend fun convertDocumentToPdf(
        source: File,
        onProgress: (Float) -> Unit = {}
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(0.15f)
            val ext = source.extension.lowercase(Locale.US)
            val lines: List<String> = when (ext) {
                "docx" -> OoxmlCodec.extractDocxParagraphs(source)
                "xlsx" -> OoxmlCodec.extractXlsxRows(source)
                else -> source.readLines(Charsets.UTF_8)
            }
            val contentText = if (lines.isEmpty()) "(Empty document)" else lines.joinToString("\n\n")
            onProgress(0.4f)

            val pageWidth = 595 // A4 points
            val pageHeight = 842
            val margin = 44
            val usableWidth = pageWidth - margin * 2
            val usableHeight = pageHeight - margin * 2

            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 11.5f
                typeface = if (ext == "csv" || ext == "xlsx") Typeface.MONOSPACE else Typeface.SANS_SERIF
            }
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.GRAY
                textSize = 9f
            }

            val fullLayout = StaticLayout.Builder
                .obtain(contentText, 0, contentText.length, textPaint, usableWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(3f, 1.15f)
                .build()

            val pdfDoc = PdfDocument()
            val totalLines = fullLayout.lineCount
            var currentLine = 0
            var pageNum = 1

            while (currentLine < totalLines) {
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                val page = pdfDoc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                val pageTopY = fullLayout.getLineTop(currentLine)
                var lastLine = currentLine
                while (lastLine < totalLines &&
                    fullLayout.getLineBottom(lastLine) - pageTopY <= usableHeight
                ) {
                    lastLine++
                }
                if (lastLine == currentLine) lastLine++

                val startChar = fullLayout.getLineStart(currentLine)
                val endChar = fullLayout.getLineEnd(lastLine - 1)
                val pageText = contentText.substring(startChar, endChar)

                val pageLayout = StaticLayout.Builder
                    .obtain(pageText, 0, pageText.length, textPaint, usableWidth)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(3f, 1.15f)
                    .build()

                canvas.save()
                canvas.translate(margin.toFloat(), margin.toFloat())
                pageLayout.draw(canvas)
                canvas.restore()

                canvas.drawText("${source.name}  •  Page $pageNum", margin.toFloat(), (pageHeight - 18).toFloat(), headerPaint)
                pdfDoc.finishPage(page)

                currentLine = lastLine
                pageNum++
                onProgress(0.4f + 0.5f * (currentLine.toFloat() / totalLines.coerceAtLeast(1)))
            }

            val parent = source.parentFile ?: context.filesDir
            val outFile = ConversionMath.uniqueOutputFile(parent, source.name, "", "pdf")
            FileOutputStream(outFile).use { pdfDoc.writeTo(it) }
            pdfDoc.close()

            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), null, null)
            onProgress(1f)
            ConversionResult(
                outputFile = outFile,
                originalBytes = source.length(),
                outputBytes = outFile.length()
            )
        }
    }

    /**
     * Converts a PDF into an editable .docx or .txt file offline using PDFBox text extraction.
     */
    suspend fun convertPdfToEditable(
        source: File,
        toDocx: Boolean,
        onProgress: (Float) -> Unit = {}
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        runCatching {
            ensurePdfBoxInit()
            onProgress(0.2f)
            val extractedText = PDDocument.load(source).use { doc ->
                val stripper = PDFTextStripper()
                stripper.getText(doc) ?: ""
            }
            onProgress(0.7f)

            val parent = source.parentFile ?: context.filesDir
            val ext = if (toDocx) "docx" else "txt"
            val outFile = ConversionMath.uniqueOutputFile(parent, source.name, "_editable", ext)

            if (toDocx) {
                val paragraphs = extractedText
                    .replace("\r\n", "\n")
                    .split("\n")
                    .map { it.trimEnd() }
                OoxmlCodec.writeDocxFromParagraphs(paragraphs, outFile)
            } else {
                outFile.writeText(extractedText, Charsets.UTF_8)
            }

            MediaScannerConnection.scanFile(context, arrayOf(outFile.absolutePath), null, null)
            onProgress(1f)
            ConversionResult(
                outputFile = outFile,
                originalBytes = source.length(),
                outputBytes = outFile.length()
            )
        }
    }
}

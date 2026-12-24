package com.meatproxy.filemanager.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.tools.ConversionResult
import com.meatproxy.filemanager.data.tools.DocumentConversionEngine
import com.meatproxy.filemanager.data.tools.ImageTargetFormat
import com.meatproxy.filemanager.data.tools.MediaConversionEngine
import com.meatproxy.filemanager.data.tools.PdfCompressionPreset
import com.meatproxy.filemanager.data.tools.VideoCompressionPreset
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.theme.FmColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private enum class ConvertibleKind {
    IMAGE,
    VIDEO,
    PDF,
    OFFICE_OR_TEXT,
    UNSUPPORTED
}

private fun classifyConvertible(item: FileItem): ConvertibleKind {
    val ext = item.extension.lowercase(Locale.US)
    return when {
        item.isDirectory -> ConvertibleKind.UNSUPPORTED
        ext in setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "bmp", "gif") -> ConvertibleKind.IMAGE
        ext in setOf("mp4", "mkv", "mov", "webm", "3gp", "m4v", "avi") -> ConvertibleKind.VIDEO
        ext == "pdf" -> ConvertibleKind.PDF
        ext in setOf("docx", "xlsx", "txt", "md", "csv") -> ConvertibleKind.OFFICE_OR_TEXT
        else -> ConvertibleKind.UNSUPPORTED
    }
}

fun FileItem.supportsConvertOrCompress(): Boolean = classifyConvertible(this) != ConvertibleKind.UNSUPPORTED

/**
 * Clean HyperOS Power Tools sheet triggered from the selection bar ("Tools").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PowerToolsBottomSheet(
    items: List<FileItem>,
    onDismiss: () -> Unit,
    onOpenConvertCompress: (FileItem) -> Unit,
    onOpenBatchRename: () -> Unit,
    onOpenCreateArchive: () -> Unit,
    onOpenExtractArchive: (FileItem) -> Unit,
    onOpenHashMetadata: (FileItem) -> Unit,
    onOpenCodeHex: (FileItem) -> Unit,
    onOpenDetails: (FileItem) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val single = items.singleOrNull()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FmColors.DialogSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column {
                Text(
                    text = single?.name ?: "${items.size} items selected",
                    color = FmColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val totalSz = items.sumOf { it.sizeBytes }
                Text(
                    text = FileFormatters.formatFileSize(totalSz),
                    color = FmColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.height(4.dp))

            if (single != null && single.supportsConvertOrCompress()) {
                ToolSheetRow(
                    icon = Icons.Outlined.AutoFixHigh,
                    title = "Convert & Compress",
                    subtitle = when (classifyConvertible(single)) {
                        ConvertibleKind.IMAGE -> "Convert JPG / PNG / WebP or compress to target size"
                        ConvertibleKind.VIDEO -> "Convert to MP4 or compress by resolution / target MB"
                        ConvertibleKind.PDF -> "Shrink PDF to target size or export to DOCX / TXT"
                        ConvertibleKind.OFFICE_OR_TEXT -> "Export document directly to PDF"
                        ConvertibleKind.UNSUPPORTED -> ""
                    },
                    onClick = {
                        onDismiss()
                        onOpenConvertCompress(single)
                    }
                )
            }

            if (single != null && !single.isDirectory && com.meatproxy.filemanager.data.tools.ArchiveEngine.isSupportedArchive(single.name)) {
                ToolSheetRow(
                    icon = Icons.Outlined.Unarchive,
                    title = "Extract archive",
                    subtitle = "Natively extract ZIP, 7Z, TAR.GZ, TAR.XZ, or RAR",
                    onClick = {
                        onDismiss()
                        onOpenExtractArchive(single)
                    }
                )
            }

            ToolSheetRow(
                icon = Icons.Outlined.FolderZip,
                title = "Compress to archive",
                subtitle = "Create ZIP (AES-256 / split), 7Z, or TAR.GZ",
                onClick = {
                    onDismiss()
                    onOpenCreateArchive()
                }
            )

            if (items.size >= 2) {
                ToolSheetRow(
                    icon = Icons.Outlined.DriveFileRenameOutline,
                    title = "Batch rename",
                    subtitle = "Regex find/replace, EXIF dates, sequential numbering",
                    onClick = {
                        onDismiss()
                        onOpenBatchRename()
                    }
                )
            }

            if (single != null && !single.isDirectory) {
                ToolSheetRow(
                    icon = Icons.Outlined.VerifiedUser,
                    title = "Hash & Metadata",
                    subtitle = "SHA-256 / MD5 verify, magic bytes, EXIF & ID3/FLAC editor",
                    onClick = {
                        onDismiss()
                        onOpenHashMetadata(single)
                    }
                )
                ToolSheetRow(
                    icon = Icons.Outlined.Code,
                    title = "Code / Hex viewer",
                    subtitle = "Syntax-highlighted text preview & constant-memory hex dump",
                    onClick = {
                        onDismiss()
                        onOpenCodeHex(single)
                    }
                )
            }

            if (single != null) {
                ToolSheetRow(
                    icon = Icons.Outlined.Info,
                    title = "File details",
                    subtitle = "Inspect path, size, modified date, and MIME type",
                    onClick = {
                        onDismiss()
                        onOpenDetails(single)
                    }
                )
            }
        }
    }
}

@Composable
private fun ToolSheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(FmColors.SearchFieldBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = FmColors.AccentBlue,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = FmColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = FmColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 2
            )
        }
    }
}

private enum class PdfAction(val label: String) {
    COMPRESS("Compress PDF"),
    TO_DOCX("Export to DOCX"),
    TO_TXT("Export to TXT")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConvertCompressSheet(
    item: FileItem,
    onDismiss: () -> Unit,
    onCompleted: (File) -> Unit,
    onOpenOutputFile: (File) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mediaEngine = remember(context) { MediaConversionEngine(context.applicationContext) }
    val docEngine = remember(context) { DocumentConversionEngine(context.applicationContext) }
    val kind = remember(item.path) { classifyConvertible(item) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Image options
    var imageFormat by remember {
        mutableStateOf(
            when (item.extension.lowercase(Locale.US)) {
                "webp" -> ImageTargetFormat.PNG
                "heic", "heif" -> ImageTargetFormat.JPG
                "png" -> ImageTargetFormat.JPG
                else -> ImageTargetFormat.WEBP
            }
        )
    }
    var useCustomSize by remember { mutableStateOf(false) }
    var imageQuality by remember { mutableFloatStateOf(85f) }
    var imageMaxDimIdx by remember { mutableIntStateOf(0) } // 0=Orig, 1=1920, 2=1280, 3=800
    var customSizeText by remember { mutableStateOf(if (kind == ConvertibleKind.IMAGE) "500" else "5") }
    var customSizeInKb by remember { mutableStateOf(kind == ConvertibleKind.IMAGE) }

    // Video options
    var videoPreset by remember { mutableStateOf(VideoCompressionPreset.BALANCED_720P) }

    // PDF options
    var pdfAction by remember { mutableStateOf(PdfAction.COMPRESS) }
    var pdfPreset by remember { mutableStateOf(PdfCompressionPreset.EMAIL_5MB) }

    // Execution state
    var isRunning by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf<ConversionResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    fun parseTargetBytes(): Long? {
        val value = customSizeText.trim().replace(',', '.').toDoubleOrNull() ?: return null
        if (value <= 0.0) return null
        val mult = if (customSizeInKb) 1024.0 else 1024.0 * 1024.0
        return (value * mult).toLong()
    }

    ModalBottomSheet(
        onDismissRequest = {
            activeJob?.cancel()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = FmColors.DialogSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 26.dp)
        ) {
            Text(
                text = "Convert & Compress",
                color = FmColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${item.name}  •  ${item.formattedSize.ifEmpty { FileFormatters.formatFileSize(item.sizeBytes) }}",
                color = FmColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(18.dp))

            AnimatedContent(
                targetState = Triple(isRunning, result, errorMessage),
                label = "convert_state"
            ) { (running, doneResult, err) ->
                when {
                    doneResult != null -> {
                        val savedPct = if (doneResult.originalBytes > 0L) {
                            (((doneResult.originalBytes - doneResult.outputBytes).toDouble() / doneResult.originalBytes) * 100.0).roundToInt()
                        } else 0
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(FmColors.SearchFieldBg)
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = "Done",
                                    tint = FmColors.ApkGreen,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = doneResult.outputFile.name,
                                        color = FmColors.TextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    val sizeLine = "${FileFormatters.formatFileSize(doneResult.originalBytes)} → ${FileFormatters.formatFileSize(doneResult.outputBytes)}"
                                    Text(
                                        text = if (savedPct > 0) "$sizeLine  (-$savedPct%)" else sizeLine,
                                        color = if (savedPct > 0) FmColors.ApkGreen else FmColors.TextSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(18.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SheetPillButton(
                                    label = "Open",
                                    primary = false,
                                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                                    onClick = {
                                        onDismiss()
                                        onOpenOutputFile(doneResult.outputFile)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                SheetPillButton(
                                    label = "Done",
                                    primary = true,
                                    onClick = onDismiss,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    running -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Processing… ${(progress * 100).roundToInt()}%",
                                color = FmColors.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            LinearProgressIndicator(
                                progress = { progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = FmColors.AccentBlue,
                                trackColor = FmColors.SearchFieldBg
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            SheetPillButton(
                                label = "Cancel",
                                primary = false,
                                onClick = {
                                    activeJob?.cancel()
                                    isRunning = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    else -> {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (err != null) {
                                Text(
                                    text = err,
                                    color = FmColors.DangerRed,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(bottom = 12.dp)
                                )
                            }

                            when (kind) {
                                ConvertibleKind.IMAGE -> {
                                    SectionCaption("Target format")
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ImageTargetFormat.entries.forEach { fmt ->
                                            ChoicePill(
                                                label = fmt.label,
                                                selected = imageFormat == fmt,
                                                onClick = { imageFormat = fmt }
                                            )
                                        }
                                    }

                                    if (imageFormat != ImageTargetFormat.PNG) {
                                        Spacer(modifier = Modifier.height(14.dp))
                                        ModeToggleRow(
                                            useCustomSize = useCustomSize,
                                            onSelectMode = { useCustomSize = it }
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        if (useCustomSize) {
                                            CustomSizeInput(
                                                value = customSizeText,
                                                onValueChange = { customSizeText = it },
                                                isKb = customSizeInKb,
                                                onToggleUnit = { customSizeInKb = it }
                                            )
                                        } else {
                                            Text(
                                                text = "Quality: ${imageQuality.roundToInt()}%",
                                                color = FmColors.TextPrimary,
                                                fontSize = 14.sp
                                            )
                                            Slider(
                                                value = imageQuality,
                                                onValueChange = { imageQuality = it },
                                                valueRange = 50f..100f,
                                                colors = SliderDefaults.colors(
                                                    thumbColor = FmColors.AccentBlue,
                                                    activeTrackColor = FmColors.AccentBlue
                                                )
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    SectionCaption("Max resolution")
                                    val dimLabels = listOf("Original", "1920px", "1280px", "800px")
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        dimLabels.forEachIndexed { idx, lbl ->
                                            ChoicePill(
                                                label = lbl,
                                                selected = imageMaxDimIdx == idx,
                                                onClick = { imageMaxDimIdx = idx }
                                            )
                                        }
                                    }
                                }

                                ConvertibleKind.VIDEO -> {
                                    SectionCaption("Output format: MP4 (H.264 / AAC)")
                                    ModeToggleRow(
                                        useCustomSize = useCustomSize,
                                        onSelectMode = {
                                            useCustomSize = it
                                            if (it) customSizeInKb = false
                                        }
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    if (useCustomSize) {
                                        CustomSizeInput(
                                            value = customSizeText,
                                            onValueChange = { customSizeText = it },
                                            isKb = false,
                                            allowKbToggle = false,
                                            onToggleUnit = {}
                                        )
                                    } else {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            VideoCompressionPreset.entries.forEach { preset ->
                                                ChoicePill(
                                                    label = preset.label,
                                                    selected = videoPreset == preset,
                                                    onClick = { videoPreset = preset }
                                                )
                                            }
                                        }
                                    }
                                }

                                ConvertibleKind.PDF -> {
                                    SectionCaption("Action")
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        PdfAction.entries.forEach { act ->
                                            ChoicePill(
                                                label = act.label,
                                                selected = pdfAction == act,
                                                onClick = { pdfAction = act }
                                            )
                                        }
                                    }
                                    if (pdfAction == PdfAction.COMPRESS) {
                                        Spacer(modifier = Modifier.height(14.dp))
                                        ModeToggleRow(
                                            useCustomSize = useCustomSize,
                                            onSelectMode = {
                                                useCustomSize = it
                                                if (it) customSizeInKb = false
                                            }
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        if (useCustomSize) {
                                            CustomSizeInput(
                                                value = customSizeText,
                                                onValueChange = { customSizeText = it },
                                                isKb = false,
                                                allowKbToggle = false,
                                                onToggleUnit = {}
                                            )
                                        } else {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                PdfCompressionPreset.entries.forEach { preset ->
                                                    ChoicePill(
                                                        label = preset.label,
                                                        selected = pdfPreset == preset,
                                                        onClick = { pdfPreset = preset }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                ConvertibleKind.OFFICE_OR_TEXT -> {
                                    Text(
                                        text = "Export ${item.extension.uppercase(Locale.US)} directly to a paginated A4 PDF offline.",
                                        color = FmColors.TextSecondary,
                                        fontSize = 14.sp
                                    )
                                }

                                ConvertibleKind.UNSUPPORTED -> {
                                    Text(
                                        text = "Conversion is not available for this file type.",
                                        color = FmColors.TextSecondary,
                                        fontSize = 14.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(22.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SheetPillButton(
                                    label = "Cancel",
                                    primary = false,
                                    onClick = onDismiss,
                                    modifier = Modifier.weight(1f)
                                )
                                SheetPillButton(
                                    label = "Start",
                                    primary = true,
                                    enabled = kind != ConvertibleKind.UNSUPPORTED,
                                    onClick = {
                                        errorMessage = null
                                        progress = 0f
                                        isRunning = true
                                        activeJob = scope.launch {
                                            val sourceFile = File(item.path)
                                            val maxDim = listOf(null, 1920, 1280, 800)[imageMaxDimIdx]
                                            val targetBytes = if (useCustomSize) parseTargetBytes() else null

                                            val outcome: Result<ConversionResult> = when (kind) {
                                                ConvertibleKind.IMAGE -> mediaEngine.convertImage(
                                                    source = sourceFile,
                                                    targetFormat = imageFormat,
                                                    quality = imageQuality.roundToInt(),
                                                    maxDimensionPx = maxDim,
                                                    targetBytes = targetBytes,
                                                    onProgress = { progress = it }
                                                )
                                                ConvertibleKind.VIDEO -> mediaEngine.convertOrCompressVideo(
                                                    source = sourceFile,
                                                    preset = videoPreset,
                                                    customTargetBytes = targetBytes,
                                                    onProgress = { progress = it }
                                                )
                                                ConvertibleKind.PDF -> when (pdfAction) {
                                                    PdfAction.COMPRESS -> docEngine.compressPdf(
                                                        source = sourceFile,
                                                        preset = pdfPreset,
                                                        customTargetBytes = targetBytes,
                                                        onProgress = { progress = it }
                                                    )
                                                    PdfAction.TO_DOCX -> docEngine.convertPdfToEditable(
                                                        source = sourceFile,
                                                        toDocx = true,
                                                        onProgress = { progress = it }
                                                    )
                                                    PdfAction.TO_TXT -> docEngine.convertPdfToEditable(
                                                        source = sourceFile,
                                                        toDocx = false,
                                                        onProgress = { progress = it }
                                                    )
                                                }
                                                ConvertibleKind.OFFICE_OR_TEXT -> docEngine.convertDocumentToPdf(
                                                    source = sourceFile,
                                                    onProgress = { progress = it }
                                                )
                                                ConvertibleKind.UNSUPPORTED -> Result.failure(IllegalStateException("Unsupported"))
                                            }

                                            isRunning = false
                                            outcome.onSuccess { res ->
                                                result = res
                                                onCompleted(res.outputFile)
                                            }.onFailure { err ->
                                                errorMessage = err.message ?: "Conversion failed"
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCaption(text: String) {
    Text(
        text = text,
        color = FmColors.TextSectionHeader,
        fontSize = 13.sp,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

@Composable
private fun ChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) FmColors.AccentBlue else FmColors.SearchFieldBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else FmColors.TextPrimary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
        )
    }
}

@Composable
private fun ModeToggleRow(
    useCustomSize: Boolean,
    onSelectMode: (Boolean) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChoicePill(label = "Preset", selected = !useCustomSize, onClick = { onSelectMode(false) })
        ChoicePill(label = "Custom size", selected = useCustomSize, onClick = { onSelectMode(true) })
    }
}

@Composable
private fun CustomSizeInput(
    value: String,
    onValueChange: (String) -> Unit,
    isKb: Boolean,
    allowKbToggle: Boolean = true,
    onToggleUnit: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(46.dp)
                .clip(RoundedCornerShape(23.dp))
                .background(FmColors.SearchFieldBg)
                .border(1.5.dp, FmColors.AccentBlue, RoundedCornerShape(23.dp))
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = value,
                onValueChange = { if (it.length <= 8) onValueChange(it) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = TextStyle(color = FmColors.TextPrimary, fontSize = 15.sp),
                cursorBrush = SolidColor(FmColors.AccentBlue),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (allowKbToggle) {
            ChoicePill(label = "KB", selected = isKb, onClick = { onToggleUnit(true) })
            ChoicePill(label = "MB", selected = !isKb, onClick = { onToggleUnit(false) })
        } else {
            Text(
                text = "MB",
                color = FmColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
    }
}

@Composable
private fun SheetPillButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    Row(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(if (primary) FmColors.AccentBlueButton else FmColors.DialogCancelBg)
            .clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (primary) Color.White else FmColors.TextPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = if (primary) Color.White else FmColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

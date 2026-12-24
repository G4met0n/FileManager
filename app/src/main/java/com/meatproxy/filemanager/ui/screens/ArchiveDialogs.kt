package com.meatproxy.filemanager.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.tools.ArchiveCreateFormat
import com.meatproxy.filemanager.data.tools.ArchiveEngine
import com.meatproxy.filemanager.ui.theme.FmColors
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateArchiveSheet(
    sources: List<File>,
    outputDir: File,
    onDismiss: () -> Unit,
    onCreated: (File) -> Unit
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var archiveName by remember(sources) {
        mutableStateOf(
            if (sources.size == 1) sources.first().name.substringBeforeLast('.')
            else "Archive_${sources.size}_items"
        )
    }
    var format by remember { mutableStateOf(ArchiveCreateFormat.ZIP) }
    var password by remember { mutableStateOf("") }
    var splitIdx by remember { mutableIntStateOf(0) } // 0=None, 1=10MB, 2=50MB, 3=100MB, 4=Custom
    var customSplitMb by remember { mutableStateOf("25") }
    var isRunning by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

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
                .padding(horizontal = 22.dp)
                .padding(bottom = 26.dp)
        ) {
            Text(
                text = "Create archive (${sources.size} item${if (sources.size == 1) "" else "s"})",
                color = FmColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (errorMsg != null) {
                Text(errorMsg!!, color = FmColors.DangerRed, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (isRunning) {
                Text("Compressing… ${(progress * 100).toInt()}%", color = FmColors.TextPrimary, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = FmColors.AccentBlue,
                    trackColor = FmColors.SearchFieldBg
                )
            } else {
                ArchiveInputBox(
                    value = archiveName,
                    placeholder = "Archive name",
                    onValueChange = { archiveName = it }
                )

                Spacer(modifier = Modifier.height(14.dp))
                Text("Format", color = FmColors.TextSectionHeader, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ArchiveCreateFormat.entries.forEach { fmt ->
                        val selected = fmt == format
                        Box(
                            modifier = Modifier
                                .height(36.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (selected) FmColors.AccentBlue else FmColors.SearchFieldBg)
                                .clickable { format = fmt }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = fmt.label,
                                color = if (selected) Color.White else FmColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                            )
                        }
                    }
                }

                if (format == ArchiveCreateFormat.ZIP) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("AES-256 Password (optional)", color = FmColors.TextSectionHeader, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    ArchiveInputBox(
                        value = password,
                        placeholder = "Leave empty for no password",
                        isPassword = true,
                        onValueChange = { password = it }
                    )

                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Split into parts", color = FmColors.TextSectionHeader, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    val splitLabels = listOf("None", "10 MB", "50 MB", "100 MB", "Custom")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        splitLabels.forEachIndexed { idx, lbl ->
                            val selected = splitIdx == idx
                            Box(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(17.dp))
                                    .background(if (selected) FmColors.AccentBlue else FmColors.SearchFieldBg)
                                    .clickable { splitIdx = idx }
                                    .padding(horizontal = 13.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lbl, color = if (selected) Color.White else FmColors.TextPrimary, fontSize = 13.sp)
                            }
                        }
                    }
                    if (splitIdx == 4) {
                        Spacer(modifier = Modifier.height(8.dp))
                        ArchiveInputBox(
                            value = customSplitMb,
                            placeholder = "Part size in MB",
                            isNumeric = true,
                            onValueChange = { customSplitMb = it }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(23.dp))
                            .background(FmColors.DialogCancelBg)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Cancel", color = FmColors.TextPrimary, fontSize = 15.sp)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(23.dp))
                            .background(FmColors.AccentBlueButton)
                            .clickable(enabled = archiveName.isNotBlank()) {
                                errorMsg = null
                                isRunning = true
                                progress = 0f
                                val splitBytes: Long? = when (splitIdx) {
                                    1 -> 10L * 1024 * 1024
                                    2 -> 50L * 1024 * 1024
                                    3 -> 100L * 1024 * 1024
                                    4 -> customSplitMb.toDoubleOrNull()?.let { (it * 1024 * 1024).toLong() }
                                    else -> null
                                }
                                scope.launch {
                                    val res = ArchiveEngine.createArchive(
                                        sources = sources,
                                        outputDir = outputDir,
                                        archiveBaseName = archiveName,
                                        format = format,
                                        password = password.ifBlank { null },
                                        splitSizeBytes = if (format == ArchiveCreateFormat.ZIP) splitBytes else null,
                                        onProgress = { progress = it }
                                    )
                                    isRunning = false
                                    res.onSuccess { onCreated(it) }
                                        .onFailure { errorMsg = it.message ?: "Compression failed" }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Create", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtractArchiveSheet(
    archiveFile: File,
    onDismiss: () -> Unit,
    onExtracted: (File) -> Unit
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val needsPassword = remember(archiveFile) { ArchiveEngine.isEncryptedZip(archiveFile) }
    val defaultFolderName = remember(archiveFile) {
        archiveFile.name
            .removeSuffix(".tar.gz")
            .removeSuffix(".tar.bz2")
            .removeSuffix(".tar.xz")
            .substringBeforeLast('.')
            .ifBlank { "Extracted" }
    }

    var folderName by remember(defaultFolderName) { mutableStateOf(defaultFolderName) }
    var password by remember { mutableStateOf("") }
    var isRunning by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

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
                .padding(horizontal = 22.dp)
                .padding(bottom = 26.dp)
        ) {
            Text(
                text = "Extract ${archiveFile.name}",
                color = FmColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (errorMsg != null) {
                Text(errorMsg!!, color = FmColors.DangerRed, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (isRunning) {
                Text("Extracting… ${(progress * 100).toInt()}%", color = FmColors.TextPrimary, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = FmColors.AccentBlue,
                    trackColor = FmColors.SearchFieldBg
                )
            } else {
                Text("Extract to folder", color = FmColors.TextSectionHeader, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(6.dp))
                ArchiveInputBox(
                    value = folderName,
                    placeholder = "Destination folder",
                    onValueChange = { folderName = it }
                )

                if (needsPassword) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Archive password", color = FmColors.TextSectionHeader, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    ArchiveInputBox(
                        value = password,
                        placeholder = "Enter password",
                        isPassword = true,
                        onValueChange = { password = it }
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(23.dp))
                            .background(FmColors.DialogCancelBg)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Cancel", color = FmColors.TextPrimary, fontSize = 15.sp)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(23.dp))
                            .background(FmColors.AccentBlueButton)
                            .clickable(enabled = folderName.isNotBlank()) {
                                errorMsg = null
                                isRunning = true
                                progress = 0f
                                val dest = File(archiveFile.parentFile ?: File("/storage/emulated/0"), folderName.trim())
                                scope.launch {
                                    val res = ArchiveEngine.extractArchive(
                                        archiveFile = archiveFile,
                                        destDir = dest,
                                        password = password.ifBlank { null },
                                        onProgress = { progress = it }
                                    )
                                    isRunning = false
                                    res.onSuccess { onExtracted(it) }
                                        .onFailure { errorMsg = it.message ?: "Extraction failed" }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Extract", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchiveInputBox(
    value: String,
    placeholder: String,
    isPassword: Boolean = false,
    isNumeric: Boolean = false,
    onValueChange: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(FmColors.SearchFieldBg)
            .border(1.5.dp, FmColors.Divider, RoundedCornerShape(23.dp))
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = FmColors.TextSecondary, fontSize = 14.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            visualTransformation = if (isPassword) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
            keyboardOptions = if (isNumeric) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
            textStyle = TextStyle(color = FmColors.TextPrimary, fontSize = 15.sp),
            cursorBrush = SolidColor(FmColors.AccentBlue),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

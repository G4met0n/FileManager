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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.tools.BatchRenameEngine
import com.meatproxy.filemanager.data.tools.BatchRenameRules
import com.meatproxy.filemanager.data.tools.RenameCaseMode
import com.meatproxy.filemanager.ui.components.HyperOsSwitch
import com.meatproxy.filemanager.ui.theme.FmColors
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BatchRenameSheet(
    files: List<File>,
    onDismiss: () -> Unit,
    onRenamed: (Int) -> Unit
) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var rules by remember { mutableStateOf(BatchRenameRules()) }
    var isApplying by remember { mutableStateOf(false) }

    val timestamps = remember(files) {
        files.associateWith { BatchRenameEngine.readBestTimestamp(it) }
    }

    val previews = remember(files, rules) {
        BatchRenameEngine.buildPreview(
            files = files,
            rules = rules,
            timestampProvider = { timestamps[it] ?: it.lastModified() }
        )
    }

    val hasConflicts = previews.any { it.hasConflict || it.error != null }
    val changedCount = previews.count { it.originalName != it.newName && !it.hasConflict && it.error == null }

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Batch rename (${files.size} files)",
                color = FmColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CompactInputField(
                    value = rules.findText,
                    placeholder = "Find",
                    onValueChange = { rules = rules.copy(findText = it) },
                    modifier = Modifier.weight(1f)
                )
                CompactInputField(
                    value = rules.replaceText,
                    placeholder = "Replace",
                    onValueChange = { rules = rules.copy(replaceText = it) },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Use Regex (.*)", color = FmColors.TextPrimary, fontSize = 14.sp)
                HyperOsSwitch(
                    checked = rules.useRegex,
                    onCheckedChange = { rules = rules.copy(useRegex = it) }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CompactInputField(
                    value = rules.prefix,
                    placeholder = "Prefix (e.g. {YYYY}-)",
                    onValueChange = { rules = rules.copy(prefix = it) },
                    modifier = Modifier.weight(1f)
                )
                CompactInputField(
                    value = rules.suffix,
                    placeholder = "Suffix",
                    onValueChange = { rules = rules.copy(suffix = it) },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("{YYYY}", "{MM}", "{DD}", "{HH}", "{mm}").forEach { token ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(FmColors.SearchFieldBg)
                            .clickable { rules = rules.copy(prefix = rules.prefix + token) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(token, color = FmColors.AccentBlue, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Sequential numbering (_001)", color = FmColors.TextPrimary, fontSize = 14.sp)
                HyperOsSwitch(
                    checked = rules.addSequence,
                    onCheckedChange = { rules = rules.copy(addSequence = it) }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RenameCaseMode.entries.forEach { mode ->
                    val selected = rules.caseMode == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) FmColors.AccentBlue else FmColors.SearchFieldBg)
                            .clickable { rules = rules.copy(caseMode = mode) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selected) Color.White else FmColors.TextPrimary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Live preview ($changedCount changed)",
                color = FmColors.TextSectionHeader,
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 170.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(FmColors.SearchFieldBg)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(previews.take(40), key = { it.sourceFile.absolutePath }) { item ->
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = item.originalName,
                            color = FmColors.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "→ ${item.newName}" + (item.error?.let { "  ($it)" } ?: ""),
                            color = if (item.hasConflict || item.error != null) FmColors.DangerRed else FmColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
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
                        .background(
                            if (!isApplying && !hasConflicts && changedCount > 0) FmColors.AccentBlueButton
                            else FmColors.DialogCancelBg
                        )
                        .clickable(enabled = !isApplying && !hasConflicts && changedCount > 0) {
                            isApplying = true
                            scope.launch {
                                val count = BatchRenameEngine.execute(previews)
                                isApplying = false
                                onRenamed(count)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isApplying) "Renaming…" else "Apply",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactInputField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(21.dp))
            .background(FmColors.SearchFieldBg)
            .border(1.dp, FmColors.Divider, RoundedCornerShape(21.dp))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = FmColors.TextSecondary, fontSize = 13.sp, maxLines = 1)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = FmColors.TextPrimary, fontSize = 14.sp),
            cursorBrush = SolidColor(FmColors.AccentBlue),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

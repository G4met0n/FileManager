package com.meatproxy.filemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.tools.ContentSearchEngine
import com.meatproxy.filemanager.data.tools.HashAndHeaderEngine
import com.meatproxy.filemanager.data.tools.HexReader
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.components.JustASecLoadingState
import com.meatproxy.filemanager.ui.components.TextInputModalDialog
import com.meatproxy.filemanager.ui.components.ToolbarCircleButton
import com.meatproxy.filemanager.ui.theme.FmColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.util.Locale

private const val MAX_PREVIEW_LINES = 5000

@Composable
fun CodeHexViewerScreen(
    filePath: String,
    initialLine: Int = 0,
    onBack: () -> Unit
) {
    val file = remember(filePath) { File(filePath) }
    val scope = rememberCoroutineScope()
    val headerInfo = remember(filePath) { HashAndHeaderEngine.inspectHeader(file) }
    val likelyText = remember(filePath, headerInfo) {
        ContentSearchEngine.isSearchableTextFile(file) || headerInfo.detectedFormat.startsWith("Plain Text")
    }

    var selectedTab by remember(filePath) { mutableIntStateOf(if (likelyText || initialLine > 0) 0 else 1) } // 0 = Code/Text, 1 = Hex
    var wordWrap by remember { mutableStateOf(true) }
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    var truncated by remember { mutableStateOf(false) }
    var isLoadingLines by remember { mutableStateOf(true) }
    var showJumpDialog by remember { mutableStateOf(false) }

    val codeListState = rememberLazyListState()
    val hexListState = rememberLazyListState()
    val isDark = FmColors.isDark

    val totalHexRows = remember(filePath) {
        HexReader.totalRows(file.length()).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    LaunchedEffect(filePath) {
        isLoadingLines = true
        val (loaded, wasTruncated) = withContext(Dispatchers.IO) {
            val out = ArrayList<String>(256)
            var trunc = false
            runCatching {
                BufferedReader(InputStreamReader(FileInputStream(file), Charsets.UTF_8), 16 * 1024).use { reader ->
                    while (out.size < MAX_PREVIEW_LINES) {
                        val line = reader.readLine() ?: break
                        out.add(line)
                    }
                    if (reader.readLine() != null) trunc = true
                }
            }
            out to trunc
        }
        lines = loaded
        truncated = wasTruncated
        isLoadingLines = false
        if (initialLine > 1 && initialLine <= loaded.size) {
            codeListState.scrollToItem((initialLine - 3).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.Background)
            .navigationBarsPadding()
    ) {
        HyperOsTopBar(
            title = file.name,
            subtitle = "${FileFormatters.formatFileSize(file.length())} • ${headerInfo.detectedFormat}",
            collapseFraction = { 1f },
            showBack = true,
            onBack = onBack,
            actions = { bgAlpha ->
                if (selectedTab == 0) {
                    ToolbarCircleButton(
                        icon = Icons.AutoMirrored.Rounded.WrapText,
                        contentDescription = "Toggle word wrap",
                        bgAlpha = bgAlpha,
                        onClick = { wordWrap = !wordWrap }
                    )
                } else {
                    ToolbarCircleButton(
                        icon = Icons.Outlined.Tag,
                        contentDescription = "Jump to hex offset",
                        bgAlpha = bgAlpha,
                        onClick = { showJumpDialog = true }
                    )
                }
            }
        )

        // Code / Hex segmented switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(FmColors.SurfaceCard)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Code / Text", "Hex dump").forEachIndexed { idx, label ->
                val selected = selectedTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) FmColors.AccentBlue else Color.Transparent)
                        .clickable { selectedTab = idx },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color.White else FmColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        if (selectedTab == 0) {
            if (isLoadingLines) {
                JustASecLoadingState()
            } else {
                val ext = remember(filePath) { file.extension.lowercase(Locale.US) }
                val horizScroll = rememberScrollState()
                LazyColumn(
                    state = codeListState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (!wordWrap) Modifier.horizontalScroll(horizScroll) else Modifier)
                ) {
                    itemsIndexed(lines, key = { idx, _ -> idx }) { idx, rawLine ->
                        val lineNum = idx + 1
                        val isHighlighted = initialLine > 0 && lineNum == initialLine
                        val styled = remember(rawLine, ext, isDark) {
                            highlightSyntax(rawLine, ext, isDark)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (isHighlighted) FmColors.AmberBreadcrumbBg else Color.Transparent)
                                .padding(vertical = 1.5.dp, horizontal = 4.dp)
                        ) {
                            Text(
                                text = lineNum.toString().padStart(4, ' '),
                                color = FmColors.TextSecondary.copy(alpha = 0.7f),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                modifier = Modifier.width(38.dp)
                            )
                            Text(
                                text = styled,
                                color = FmColors.TextPrimary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                softWrap = wordWrap
                            )
                        }
                    }
                    if (truncated) {
                        item(key = "trunc_footer") {
                            Text(
                                text = "Preview capped at $MAX_PREVIEW_LINES lines. Switch to Hex dump for full random-access inspection.",
                                color = FmColors.TextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            }
        } else {
            // Constant-memory paged Hex Viewer
            LazyColumn(
                state = hexListState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(count = totalHexRows, key = { it }) { rowIdx ->
                    val row = remember(filePath, rowIdx) { HexReader.readRow(file, rowIdx.toLong()) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = row.offsetHex,
                            color = FmColors.AccentBlue,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = row.hexBytes,
                            color = FmColors.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = row.ascii,
                            color = FmColors.TextSectionHeader,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }
        }
    }

    if (showJumpDialog) {
        TextInputModalDialog(
            title = "Jump to hex offset (e.g. 1A0)",
            initialText = "0",
            confirmLabel = "Go",
            onDismiss = { showJumpDialog = false },
            onConfirm = { input ->
                showJumpDialog = false
                val clean = input.trim().removePrefix("0x").removePrefix("0X")
                val offset = clean.toLongOrNull(16) ?: 0L
                val row = (offset / HexReader.BYTES_PER_ROW).toInt().coerceIn(0, (totalHexRows - 1).coerceAtLeast(0))
                scope.launch { hexListState.scrollToItem(row) }
            }
        )
    }
}

private val codeKeywords = setOf(
    "fun", "val", "var", "class", "object", "interface", "return", "if", "else", "when", "for", "while",
    "import", "package", "private", "public", "internal", "override", "suspend", "data", "enum", "sealed",
    "def", "from", "async", "await", "function", "const", "let", "export", "true", "false", "null",
    "SELECT", "FROM", "WHERE", "INSERT", "UPDATE", "DELETE", "CREATE", "TABLE", "AND", "OR"
)

private val stringRegex = Regex("\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*'")
private val numberRegex = Regex("\\b\\d+(\\.\\d+)?\\b")
private val wordRegex = Regex("\\b[A-Za-z_][A-Za-z0-9_]*\\b")
private val xmlTagRegex = Regex("</?[A-Za-z0-9_:-]+|/?>")

private fun highlightSyntax(line: String, ext: String, isDark: Boolean): AnnotatedString {
    val keywordColor = if (isDark) Color(0xFF7AA8FF) else Color(0xFF1A56DB)
    val stringColor = if (isDark) Color(0xFF6BD97B) else Color(0xFF15803D)
    val commentColor = if (isDark) Color(0xFF7D8590) else Color(0xFF6B7280)
    val numberColor = if (isDark) Color(0xFFFFB84D) else Color(0xFFB45309)
    val tagColor = if (isDark) Color(0xFFFF7B72) else Color(0xFFDC2626)

    return buildAnnotatedString {
        append(line)
        val trimmed = line.trimStart()
        if (trimmed.startsWith("//") || trimmed.startsWith("#") || trimmed.startsWith("--") || trimmed.startsWith("/*")) {
            addStyle(SpanStyle(color = commentColor), 0, line.length)
            return@buildAnnotatedString
        }

        if (ext in setOf("xml", "html", "htm")) {
            xmlTagRegex.findAll(line).forEach { m ->
                addStyle(SpanStyle(color = tagColor, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
            }
        } else {
            wordRegex.findAll(line).forEach { m ->
                if (m.value in codeKeywords) {
                    addStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
                }
            }
        }

        numberRegex.findAll(line).forEach { m ->
            addStyle(SpanStyle(color = numberColor), m.range.first, m.range.last + 1)
        }

        stringRegex.findAll(line).forEach { m ->
            addStyle(SpanStyle(color = stringColor), m.range.first, m.range.last + 1)
        }
    }
}

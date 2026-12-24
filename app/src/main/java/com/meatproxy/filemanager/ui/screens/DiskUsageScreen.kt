package com.meatproxy.filemanager.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.tools.DiskNode
import com.meatproxy.filemanager.data.tools.DiskSummary
import com.meatproxy.filemanager.data.tools.DiskUsageAnalyzer
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.components.EmptyFolderState
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.components.JustASecLoadingState
import com.meatproxy.filemanager.ui.components.ToolbarCircleButton
import com.meatproxy.filemanager.ui.theme.FmColors
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min

private enum class DiskChartMode(val label: String) {
    TREEMAP("Treemap"),
    SUNBURST("Sunburst")
}

private val ChartPalette = listOf(
    Color(0xFF3580FC),
    Color(0xFF7B6CF6),
    Color(0xFFF2B705),
    Color(0xFF1BCD39),
    Color(0xFFFF5E54),
    Color(0xFF2CC5D2),
    Color(0xFFFF9F0A),
    Color(0xFFBF5AF2)
)

@Composable
fun DiskUsageScreen(
    rootPath: String,
    onOpenFolderInBrowser: (String) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var summary by remember { mutableStateOf<DiskSummary?>(null) }
    var isScanning by remember { mutableStateOf(true) }
    var scannedCount by remember { mutableIntStateOf(0) }
    var chartMode by remember { mutableStateOf(DiskChartMode.TREEMAP) }
    val nodeStack = remember { mutableStateListOf<DiskNode>() }

    fun runScan() {
        scope.launch {
            isScanning = true
            scannedCount = 0
            val result = DiskUsageAnalyzer.analyze(File(rootPath)) { count ->
                scannedCount = count
            }
            summary = result
            nodeStack.clear()
            nodeStack.add(result.root)
            isScanning = false
        }
    }

    LaunchedEffect(rootPath) { runScan() }

    BackHandler {
        if (nodeStack.size > 1) {
            nodeStack.removeAt(nodeStack.lastIndex)
        } else {
            onBack()
        }
    }

    val currentNode = nodeStack.lastOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.Background)
            .navigationBarsPadding()
    ) {
        HyperOsTopBar(
            title = currentNode?.name ?: "Storage analyzer",
            subtitle = currentNode?.let { FileFormatters.formatFileSize(it.sizeBytes) },
            collapseFraction = { 1f },
            showBack = true,
            onBack = {
                if (nodeStack.size > 1) nodeStack.removeAt(nodeStack.lastIndex) else onBack()
            },
            actions = { bgAlpha ->
                if (currentNode != null && currentNode.isDirectory) {
                    ToolbarCircleButton(
                        icon = Icons.Outlined.FolderOpen,
                        contentDescription = "Open in My phone",
                        bgAlpha = bgAlpha,
                        onClick = { onOpenFolderInBrowser(currentNode.path) }
                    )
                }
                ToolbarCircleButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = "Rescan",
                    bgAlpha = bgAlpha,
                    onClick = { if (!isScanning) runScan() }
                )
            }
        )

        if (isScanning && currentNode == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    JustASecLoadingState(modifier = Modifier.height(140.dp))
                    if (scannedCount > 0) {
                        Text(
                            text = "Scanned $scannedCount files…",
                            color = FmColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        } else if (currentNode == null || currentNode.children.isEmpty()) {
            EmptyFolderState(message = "Empty")
        } else {
            val topChildren = remember(currentNode) { currentNode.children.take(12) }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Storage summary bar
                summary?.let { s ->
                    item(key = "storage_bar") {
                        val ratio = if (s.totalStorageBytes > 0L) {
                            (s.usedStorageBytes.toFloat() / s.totalStorageBytes.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(FmColors.SurfaceCard)
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${FileFormatters.formatFileSize(s.usedStorageBytes)} used",
                                    color = FmColors.TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "${FileFormatters.formatFileSize(s.freeStorageBytes)} free",
                                    color = FmColors.TextSecondary,
                                    fontSize = 13.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = FmColors.AccentBlue,
                                trackColor = FmColors.SearchFieldBg
                            )
                        }
                    }
                }

                // Treemap / Sunburst toggle + interactive chart card
                item(key = "chart_card") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(FmColors.SurfaceCard)
                            .padding(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(FmColors.SearchFieldBg)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DiskChartMode.entries.forEach { mode ->
                                val selected = mode == chartMode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(if (selected) FmColors.AccentBlue else Color.Transparent)
                                        .clickable { chartMode = mode },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = mode.label,
                                        color = if (selected) Color.White else FmColors.TextSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (chartMode == DiskChartMode.TREEMAP) {
                            InteractiveTreemapChart(
                                nodes = topChildren,
                                onNodeTap = { node ->
                                    if (node.isDirectory && node.children.isNotEmpty()) {
                                        nodeStack.add(node)
                                    }
                                }
                            )
                        } else {
                            InteractiveSunburstChart(
                                nodes = topChildren,
                                centerLabel = FileFormatters.formatFileSize(currentNode.sizeBytes),
                                onNodeTap = { node ->
                                    if (node.isDirectory && node.children.isNotEmpty()) {
                                        nodeStack.add(node)
                                    }
                                }
                            )
                        }
                    }
                }

                // Folder & File breakdown rows
                itemsIndexed(currentNode.children.take(50), key = { _, n -> n.path }) { idx, node ->
                    val pct = if (currentNode.sizeBytes > 0L) {
                        (node.sizeBytes.toFloat() / currentNode.sizeBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val color = ChartPalette[idx % ChartPalette.size]

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(FmColors.SurfaceCard)
                            .clickable(enabled = node.isDirectory) {
                                if (node.children.isNotEmpty()) nodeStack.add(node)
                                else onOpenFolderInBrowser(node.path)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = node.name,
                                color = FmColors.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = color,
                                trackColor = FmColors.SearchFieldBg
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "${FileFormatters.formatFileSize(node.sizeBytes)}  •  ${(pct * 100).toInt()}%  •  ${FileFormatters.formatItemCount(node.fileCount)}",
                                color = FmColors.TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        if (node.isDirectory) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = FmColors.TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class TreemapTile(val node: DiskNode, val rect: Rect, val color: Color)

@Composable
private fun InteractiveTreemapChart(
    nodes: List<DiskNode>,
    onNodeTap: (DiskNode) -> Unit
) {
    var computedTiles by remember(nodes) { mutableStateOf<List<TreemapTile>>(emptyList()) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(14.dp))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(nodes, computedTiles) {
                    detectTapGestures { offset ->
                        computedTiles.firstOrNull { it.rect.contains(offset) }?.let { onNodeTap(it.node) }
                    }
                }
        ) {
            val total = nodes.sumOf { it.sizeBytes }.coerceAtLeast(1L)
            val tiles = mutableListOf<TreemapTile>()
            var remaining = Rect(0f, 0f, size.width, size.height)
            var remainingBytes = total

            nodes.forEachIndexed { idx, node ->
                if (remaining.width < 4f || remaining.height < 4f) return@forEachIndexed
                val fraction = (node.sizeBytes.toFloat() / remainingBytes.coerceAtLeast(1L)).coerceIn(0.02f, 1f)
                val rect = if (remaining.width >= remaining.height) {
                    val w = remaining.width * fraction
                    val r = Rect(remaining.left, remaining.top, remaining.left + w, remaining.bottom)
                    remaining = Rect(remaining.left + w, remaining.top, remaining.right, remaining.bottom)
                    r
                } else {
                    val h = remaining.height * fraction
                    val r = Rect(remaining.left, remaining.top, remaining.right, remaining.top + h)
                    remaining = Rect(remaining.left, remaining.top + h, remaining.right, remaining.bottom)
                    r
                }
                remainingBytes = (remainingBytes - node.sizeBytes).coerceAtLeast(1L)
                val color = ChartPalette[idx % ChartPalette.size]
                tiles.add(TreemapTile(node, rect, color))

                val inset = 3f
                if (rect.width > inset * 2 && rect.height > inset * 2) {
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(rect.left + inset, rect.top + inset),
                        size = Size(rect.width - inset * 2, rect.height - inset * 2),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                }
            }
            computedTiles = tiles
        }
    }
}

@Composable
private fun InteractiveSunburstChart(
    nodes: List<DiskNode>,
    centerLabel: String,
    onNodeTap: (DiskNode) -> Unit
) {
    val total = remember(nodes) { nodes.sumOf { it.sizeBytes }.coerceAtLeast(1L) }
    val sweeps = remember(nodes, total) {
        var angle = -90f
        nodes.mapIndexed { idx, node ->
            val sweep = ((node.sizeBytes.toFloat() / total) * 360f).coerceAtLeast(4f)
            val start = angle
            angle += sweep
            Triple(node, start to sweep, ChartPalette[idx % ChartPalette.size])
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(210.dp)
                .pointerInput(sweeps) {
                    detectTapGestures { offset ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dist = hypot(offset.x - cx, offset.y - cy)
                        if (dist > size.width * 0.22f) {
                            var deg = Math.toDegrees(atan2((offset.y - cy).toDouble(), (offset.x - cx).toDouble())).toFloat()
                            if (deg < -90f) deg += 360f
                            sweeps.firstOrNull { (_, range, _) ->
                                deg >= range.first && deg <= range.first + range.second
                            }?.let { (node, _, _) -> onNodeTap(node) }
                        }
                    }
                }
        ) {
            val strokeWidth = min(size.width, size.height) * 0.22f
            val pad = strokeWidth / 2f + 6f
            val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
            sweeps.forEach { (_, range, color) ->
                drawArc(
                    color = color,
                    startAngle = range.first,
                    sweepAngle = (range.second - 2f).coerceAtLeast(1f),
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                color = FmColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Tap slice to zoom",
                color = FmColors.TextSecondary,
                fontSize = 11.sp
            )
        }
    }
}

package com.meatproxy.filemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.tools.DuplicateFinderEngine
import com.meatproxy.filemanager.data.tools.DuplicateGroup
import com.meatproxy.filemanager.data.tools.DuplicateMatchMode
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.components.ConfirmActionDialog
import com.meatproxy.filemanager.ui.components.EmptyFolderState
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.components.JustASecLoadingState
import com.meatproxy.filemanager.ui.components.SelectionCheckBadge
import com.meatproxy.filemanager.ui.components.ToolbarCircleButton
import com.meatproxy.filemanager.ui.theme.FmColors
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun DuplicateFinderScreen(
    rootPath: String,
    onDeletePathsToTrash: (List<String>, onDone: () -> Unit) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(DuplicateMatchMode.EXACT_HASH) }
    var groups by remember { mutableStateOf<List<DuplicateGroup>>(emptyList()) }
    var isScanning by remember { mutableStateOf(true) }
    var statusText by remember { mutableStateOf("Scanning files…") }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showConfirmDelete by remember { mutableStateOf(false) }

    fun runScan(targetMode: DuplicateMatchMode) {
        scope.launch {
            isScanning = true
            selectedPaths = emptySet()
            groups = DuplicateFinderEngine.findDuplicates(
                rootDir = File(rootPath),
                mode = targetMode,
                onStatus = { statusText = it }
            )
            isScanning = false
        }
    }

    LaunchedEffect(rootPath, mode) { runScan(mode) }

    val totalReclaimable = remember(groups) { groups.sumOf { it.reclaimableBytes } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.Background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            HyperOsTopBar(
                title = "Duplicate finder",
                subtitle = if (!isScanning && groups.isNotEmpty()) "${FileFormatters.formatFileSize(totalReclaimable)} reclaimable" else null,
                collapseFraction = { 1f },
                showBack = true,
                onBack = onBack,
                actions = { bgAlpha ->
                    ToolbarCircleButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Rescan",
                        bgAlpha = bgAlpha,
                        onClick = { if (!isScanning) runScan(mode) }
                    )
                }
            )

            // Mode toggle row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DuplicateMatchMode.entries.forEach { m ->
                    val selected = m == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(19.dp))
                            .background(if (selected) FmColors.AccentBlue else FmColors.SurfaceCard)
                            .clickable { if (!isScanning) mode = m },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = m.label,
                            color = if (selected) Color.White else FmColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (isScanning) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        JustASecLoadingState(modifier = Modifier.height(140.dp))
                        Text(text = statusText, color = FmColors.TextSecondary, fontSize = 13.sp)
                    }
                }
            } else if (groups.isEmpty()) {
                EmptyFolderState(message = "No duplicates found")
            } else {
                // Smart selection helpers
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(FmColors.SurfaceCard)
                            .clickable {
                                // Keep newest (index 0), select older copies
                                selectedPaths = groups.flatMap { it.entries.drop(1) }.map { it.path }.toSet()
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("Smart select (keep newest)", color = FmColors.AccentBlue, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    if (selectedPaths.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(FmColors.SurfaceCard)
                                .clickable { selectedPaths = emptySet() }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text("Clear", color = FmColors.TextSecondary, fontSize = 13.sp)
                        }
                    }
                }

                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 18.dp,
                        end = 18.dp,
                        top = 6.dp,
                        bottom = if (selectedPaths.isNotEmpty()) 110.dp else 32.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(groups, key = { it.id }) { group ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(FmColors.SurfaceCard)
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = group.title,
                                    color = FmColors.TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${group.entries.size} copies • ${FileFormatters.formatFileSize(group.sizeBytes)}",
                                    color = FmColors.TextSectionHeader,
                                    fontSize = 12.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            group.entries.forEach { entry ->
                                val selected = entry.path in selectedPaths
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedPaths = if (selected) selectedPaths - entry.path else selectedPaths + entry.path
                                        }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.parentFolder,
                                            color = FmColors.TextPrimary,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${FileFormatters.formatFolderDate(entry.lastModifiedMs)} • ${entry.path}",
                                            color = FmColors.TextSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    SelectionCheckBadge(selected = selected)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedPaths.isNotEmpty()) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                color = FmColors.SelectionBarBg,
                shadowElevation = 12.dp
            ) {
                Row(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(FmColors.DangerRed)
                            .clickable { showConfirmDelete = true },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Outlined.Delete, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Move ${selectedPaths.size} duplicate(s) to Trash",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }

    if (showConfirmDelete) {
        ConfirmActionDialog(
            title = "Move duplicates to Trash?",
            message = "${selectedPaths.size} selected duplicate file(s) will be moved to Recently deleted items.",
            confirmLabel = "Delete",
            destructive = true,
            onDismiss = { showConfirmDelete = false },
            onConfirm = {
                showConfirmDelete = false
                val targets = selectedPaths.toList()
                onDeletePathsToTrash(targets) {
                    runScan(mode)
                }
            }
        )
    }
}

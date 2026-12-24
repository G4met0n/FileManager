package com.meatproxy.filemanager.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.model.DeletedItem
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.components.ConfirmActionDialog
import com.meatproxy.filemanager.ui.components.EmptyFolderState
import com.meatproxy.filemanager.ui.components.FileThumbnailOrIcon
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.components.JustASecLoadingState
import com.meatproxy.filemanager.ui.components.SelectionCheckBadge
import com.meatproxy.filemanager.ui.components.ToolbarCircleButton
import com.meatproxy.filemanager.ui.theme.FmColors

/**
 * Recently deleted items screen (§8):
 * - Centered title "Recently deleted items" + centered gray total size subtitle
 * - Top-right trash-can icon to empty all
 * - Flat list: 50dp thumbnail, 2-line middle-ellipsized name, "HH:MM | size", right "30 days"
 * - Long-press selection mode with bottom Restore / Delete bar
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecentlyDeletedScreen(
    items: List<DeletedItem>,
    isLoading: Boolean,
    onRestore: (Set<String>) -> Unit,
    onDeletePermanently: (Set<String>) -> Unit,
    onEmptyAll: () -> Unit,
    onBack: () -> Unit
) {
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showEmptyConfirm by remember { mutableStateOf(false) }
    var showDeleteSelectedConfirm by remember { mutableStateOf(false) }

    val totalBytes = remember(items) { items.sumOf { it.sizeBytes } }
    val subtitle = remember(totalBytes) { FileFormatters.formatFileSize(totalBytes) }
    val isSelectionMode = selectedIds.isNotEmpty()

    com.meatproxy.filemanager.ui.motion.InteractiveBackContainer(
        enabled = !isSelectionMode,
        onBack = onBack
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.Background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            HyperOsTopBar(
                title = "Recently deleted items",
                subtitle = subtitle,
                collapseFraction = { 1f },
                showBack = true,
                onBack = {
                    if (isSelectionMode) selectedIds = emptySet()
                    else onBack()
                },
                actions = { bgAlpha ->
                    if (items.isNotEmpty()) {
                        ToolbarCircleButton(
                            icon = Icons.Outlined.Delete,
                            contentDescription = "Empty trash",
                            bgAlpha = bgAlpha,
                            onClick = { showEmptyConfirm = true }
                        )
                    }
                }
            )

            when {
                isLoading -> JustASecLoadingState()
                items.isEmpty() -> EmptyFolderState(message = "Empty")
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 6.dp, bottom = if (isSelectionMode) 110.dp else 32.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(items, key = { it.id }) { deleted ->
                            val previewFile = remember(deleted) {
                                FileItem(
                                    path = deleted.trashPath,
                                    name = deleted.name,
                                    sizeBytes = deleted.sizeBytes,
                                    lastModifiedMs = deleted.deletedAtMs,
                                    isDirectory = deleted.isDirectory,
                                    mimeType = deleted.mimeType,
                                    extension = deleted.extension,
                                    sourceName = "Trash"
                                )
                            }
                            val selected = deleted.id in selectedIds
                            val daysLabel = if (deleted.daysLeft == 1) "1 day" else "${deleted.daysLeft} days"
                            val meta = "${FileFormatters.formatTimeOnly(deleted.deletedAtMs)} | ${FileFormatters.formatFileSize(deleted.sizeBytes)}"

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = {
                                            selectedIds = if (deleted.id in selectedIds) {
                                                selectedIds - deleted.id
                                            } else {
                                                selectedIds + deleted.id
                                            }
                                        },
                                        onLongClick = {
                                            selectedIds = selectedIds + deleted.id
                                        }
                                    )
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FileThumbnailOrIcon(
                                    item = previewFile,
                                    size = 50.dp,
                                    cornerRadius = 6.dp
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = FileFormatters.middleEllipsize(deleted.name, maxChars = 40),
                                        color = FmColors.TextPrimary,
                                        fontSize = 16.sp,
                                        lineHeight = 20.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = meta,
                                        color = FmColors.TextSecondary,
                                        fontSize = 13.sp,
                                        maxLines = 1
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                if (isSelectionMode) {
                                    SelectionCheckBadge(selected = selected)
                                } else {
                                    Text(
                                        text = daysLabel,
                                        color = FmColors.TextSecondary,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Restore / Delete action bar when items selected (§8)
        if (isSelectionMode) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                color = FmColors.SelectionBarBg,
                shadowElevation = 12.dp
            ) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedIds.size} selected",
                            color = FmColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear selection",
                            tint = FmColors.TextSecondary,
                            modifier = Modifier
                                .size(22.dp)
                                .clickable { selectedIds = emptySet() }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(23.dp))
                                .background(FmColors.AccentBlueButton)
                                .clickable {
                                    val ids = selectedIds
                                    selectedIds = emptySet()
                                    onRestore(ids)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Outlined.Restore, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restore", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(23.dp))
                                .background(FmColors.DangerRed)
                                .clickable { showDeleteSelectedConfirm = true },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Delete", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
    }

    if (showEmptyConfirm) {
        ConfirmActionDialog(
            title = "Empty recently deleted?",
            message = "All ${items.size} item(s) will be permanently deleted and cannot be recovered.",
            confirmLabel = "Delete all",
            destructive = true,
            onDismiss = { showEmptyConfirm = false },
            onConfirm = {
                showEmptyConfirm = false
                selectedIds = emptySet()
                onEmptyAll()
            }
        )
    }

    if (showDeleteSelectedConfirm) {
        ConfirmActionDialog(
            title = "Delete permanently?",
            message = "${selectedIds.size} selected item(s) will be permanently removed.",
            confirmLabel = "Delete",
            destructive = true,
            onDismiss = { showDeleteSelectedConfirm = false },
            onConfirm = {
                showDeleteSelectedConfirm = false
                val ids = selectedIds
                selectedIds = emptySet()
                onDeletePermanently(ids)
            }
        )
    }
}

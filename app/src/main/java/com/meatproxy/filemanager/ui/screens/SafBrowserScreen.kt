package com.meatproxy.filemanager.ui.screens

import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.SafDocumentItem
import com.meatproxy.filemanager.data.SafRepository
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.components.ActivePopup
import com.meatproxy.filemanager.ui.components.AnimatedPopupOverlay
import com.meatproxy.filemanager.ui.components.ConfirmActionDialog
import com.meatproxy.filemanager.ui.components.EmptyFolderState
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.components.JustASecLoadingState
import com.meatproxy.filemanager.ui.components.LargePageTitle
import com.meatproxy.filemanager.ui.components.LazyFastScroller
import com.meatproxy.filemanager.ui.components.PopupActionRow
import com.meatproxy.filemanager.ui.components.TextInputModalDialog
import com.meatproxy.filemanager.ui.components.ToolbarCircleButton
import com.meatproxy.filemanager.ui.theme.FmColors
import kotlinx.coroutines.launch
import java.io.File

private data class SafBreadcrumb(
    val documentId: String,
    val label: String
)

/**
 * Native HyperOS-styled browser for connected SAF document trees (Termux, SmartIDE, Nextcloud, etc.).
 */
@Composable
fun SafBrowserScreen(
    treeUriString: String,
    rootTitle: String,
    onDisconnectTree: (String) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val treeUri = remember(treeUriString) { Uri.parse(treeUriString) }
    val rootDocId = remember(treeUri) {
        runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrDefault("")
    }

    val stack = remember(treeUriString) {
        mutableStateListOf(SafBreadcrumb(rootDocId, rootTitle))
    }
    var items by remember { mutableStateOf<List<SafDocumentItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var refreshTick by remember { mutableStateOf(0) }
    var activePopup by remember { mutableStateOf(ActivePopup.NONE) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<SafDocumentItem?>(null) }

    val currentCrumb = stack.lastOrNull() ?: SafBreadcrumb(rootDocId, rootTitle)

    LaunchedEffect(treeUriString, currentCrumb.documentId, refreshTick) {
        if (currentCrumb.documentId.isNotBlank()) {
            isLoading = true
            items = SafRepository.listChildren(context, treeUri, currentCrumb.documentId)
            isLoading = false
        } else {
            isLoading = false
        }
    }

    BackHandler(enabled = activePopup != ActivePopup.NONE || stack.size > 1) {
        when {
            activePopup != ActivePopup.NONE -> activePopup = ActivePopup.NONE
            stack.size > 1 -> stack.removeAt(stack.lastIndex)
        }
    }

    val collapseFractionProvider: () -> Float = {
        if (listState.firstVisibleItemIndex > 0) 1f
        else (listState.firstVisibleItemScrollOffset / 120f).coerceIn(0f, 1f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.Background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            HyperOsTopBar(
                title = currentCrumb.label,
                collapseFraction = collapseFractionProvider,
                showBack = true,
                onBack = {
                    if (stack.size > 1) stack.removeAt(stack.lastIndex) else onBack()
                },
                actions = { bgAlpha ->
                    ToolbarCircleButton(
                        icon = Icons.Outlined.CreateNewFolder,
                        contentDescription = "New folder",
                        bgAlpha = bgAlpha,
                        onClick = { showNewFolderDialog = true }
                    )
                    ToolbarCircleButton(
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                        bgAlpha = bgAlpha,
                        onClick = {
                            activePopup = if (activePopup == ActivePopup.KEBAB) ActivePopup.NONE else ActivePopup.KEBAB
                        }
                    )
                }
            )

            if (isLoading && items.isEmpty()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    LargePageTitle(title = currentCrumb.label)
                    JustASecLoadingState()
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 84.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(key = "title") {
                        LargePageTitle(
                            title = currentCrumb.label,
                            collapseFraction = collapseFractionProvider
                        )
                    }

                    if (stack.size > 1) {
                        item(key = "breadcrumbs") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                itemsIndexed(stack) { idx, crumb ->
                                    val isLast = idx == stack.lastIndex
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (isLast) FmColors.AmberBreadcrumbBg else FmColors.SurfaceCard)
                                                .clickable {
                                                    while (stack.size > idx + 1) {
                                                        stack.removeAt(stack.lastIndex)
                                                    }
                                                }
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                text = crumb.label,
                                                color = if (isLast) FmColors.AmberBreadcrumbText else FmColors.TextSecondary,
                                                fontSize = 13.sp,
                                                fontWeight = if (isLast) FontWeight.Medium else FontWeight.Normal
                                            )
                                        }
                                        if (!isLast) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = FmColors.TextSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (items.isEmpty()) {
                        item(key = "empty") {
                            Box(
                                modifier = Modifier
                                    .fillParentMaxHeight(0.6f)
                                    .fillMaxWidth()
                            ) {
                                EmptyFolderState(message = "Empty")
                            }
                        }
                    } else {
                        items(items = items, key = { it.documentId }) { item ->
                            SafDocumentRow(
                                item = item,
                                onClick = {
                                    if (item.isDirectory) {
                                        stack.add(SafBreadcrumb(item.documentId, item.name))
                                    } else {
                                        val ok = SafRepository.openDocument(
                                            context,
                                            Uri.parse(item.uri),
                                            item.mimeType
                                        )
                                        if (!ok) onNotify("No app found to open ${item.name}")
                                    }
                                },
                                onCopyToDownloads = {
                                    scope.launch {
                                        val downloadsDir = Environment.getExternalStoragePublicDirectory(
                                            Environment.DIRECTORY_DOWNLOADS
                                        ) ?: File(Environment.getExternalStorageDirectory(), "Download")
                                        val saved = SafRepository.copyDocumentToLocal(
                                            context = context,
                                            docUri = Uri.parse(item.uri),
                                            displayName = item.name,
                                            destDir = downloadsDir
                                        )
                                        if (saved != null) {
                                            onNotify("Saved to Downloads/${saved.name}")
                                        } else {
                                            onNotify("Could not copy ${item.name}")
                                        }
                                    }
                                },
                                onShare = {
                                    SafRepository.shareDocument(context, Uri.parse(item.uri), item.mimeType)
                                },
                                onDelete = { deleteTarget = item }
                            )
                        }
                    }
                }
            }
        }

        LazyFastScroller(
            listState = listState,
            sectionLabelForIndex = { idx ->
                val itemIdx = (idx - 1).coerceIn(0, (items.size - 1).coerceAtLeast(0))
                items.getOrNull(itemIdx)?.name?.firstOrNull()?.uppercaseChar()?.toString()
            }
        )

        AnimatedPopupOverlay(
            activePopup = activePopup,
            onDismiss = { activePopup = ActivePopup.NONE },
            kebabContent = {
                PopupActionRow(
                    text = "Refresh",
                    onClick = {
                        activePopup = ActivePopup.NONE
                        refreshTick++
                    }
                )
                PopupActionRow(
                    text = "Disconnect folder",
                    onClick = {
                        activePopup = ActivePopup.NONE
                        onDisconnectTree(treeUriString)
                        onBack()
                    }
                )
            }
        )
    }

    if (showNewFolderDialog) {
        TextInputModalDialog(
            title = "New folder",
            initialText = "",
            confirmLabel = "Create",
            onDismiss = { showNewFolderDialog = false },
            onConfirm = { name ->
                showNewFolderDialog = false
                if (name.isNotBlank()) {
                    scope.launch {
                        val ok = SafRepository.createFolder(context, treeUri, currentCrumb.documentId, name)
                        if (ok) {
                            refreshTick++
                            onNotify("Created $name")
                        } else {
                            onNotify("Could not create folder here")
                        }
                    }
                }
            }
        )
    }

    deleteTarget?.let { target ->
        ConfirmActionDialog(
            title = "Delete ${target.name}?",
            message = "This will permanently delete the item from $rootTitle.",
            confirmLabel = "Delete",
            destructive = true,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                scope.launch {
                    val ok = SafRepository.deleteDocument(context, Uri.parse(target.uri))
                    if (ok) {
                        refreshTick++
                        onNotify("Deleted ${target.name}")
                    } else {
                        onNotify("Could not delete ${target.name}")
                    }
                }
            }
        )
    }
}

@Composable
private fun SafDocumentRow(
    item: SafDocumentItem,
    onClick: () -> Unit,
    onCopyToDownloads: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val icon = when {
        item.isDirectory -> Icons.Filled.Folder
        item.mimeType.startsWith("image/") -> Icons.Filled.Image
        item.mimeType.startsWith("video/") -> Icons.Filled.Videocam
        item.mimeType.startsWith("audio/") -> Icons.Filled.MusicNote
        else -> Icons.Filled.Description
    }
    val tint = when {
        item.isDirectory -> FmColors.FolderYellow
        item.mimeType.startsWith("image/") -> FmColors.CategoryImages
        item.mimeType.startsWith("video/") -> FmColors.CategoryVideos
        item.mimeType.startsWith("audio/") -> FmColors.CategoryMusic
        else -> FmColors.AccentBlue
    }
    val meta = buildString {
        if (item.lastModifiedMs > 0L) {
            append(FileFormatters.formatFolderDate(item.lastModifiedMs))
        }
        if (!item.isDirectory && item.sizeBytes > 0L) {
            if (isNotEmpty()) append(" | ")
            append(FileFormatters.formatFileSize(item.sizeBytes))
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (item.isDirectory) FmColors.Background else FmColors.SurfaceCard),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(if (item.isDirectory) 36.dp else 24.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                color = FmColors.TextPrimary,
                fontSize = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (meta.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = meta,
                    color = FmColors.TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1
                )
            }
        }
        if (item.isDirectory) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = FmColors.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        } else {
            IconButton(onClick = onCopyToDownloads, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Download,
                    contentDescription = "Save to Downloads",
                    tint = FmColors.TextSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(onClick = onShare, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Outlined.IosShare,
                    contentDescription = "Share",
                    tint = FmColors.TextSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Delete",
                    tint = FmColors.TextSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

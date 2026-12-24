package com.meatproxy.filemanager.ui.screens

import android.content.Intent
import android.os.Environment
import android.webkit.MimeTypeMap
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
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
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
import androidx.core.content.FileProvider
import com.meatproxy.filemanager.data.shizuku.ShizukuFileEntry
import com.meatproxy.filemanager.data.shizuku.ShizukuManager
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

private data class ShizukuCrumb(val path: String, val label: String)

/**
 * Native HyperOS browser backed by Shizuku UserService for /Android/data, /Android/obb,
 * and (on rooted Shizuku) /data/data/<package> such as Termux.
 */
@Composable
fun ShizukuBrowserScreen(
    rootPath: String,
    rootTitle: String,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val stack = remember(rootPath) {
        mutableStateListOf(ShizukuCrumb(rootPath, rootTitle))
    }
    var entries by remember { mutableStateOf<List<ShizukuFileEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var refreshTick by remember { mutableStateOf(0) }
    var activePopup by remember { mutableStateOf(ActivePopup.NONE) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ShizukuFileEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<ShizukuFileEntry?>(null) }

    val current = stack.lastOrNull() ?: ShizukuCrumb(rootPath, rootTitle)

    LaunchedEffect(current.path, refreshTick) {
        isLoading = true
        entries = ShizukuManager.listDirectory(current.path)
        isLoading = false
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
                title = current.label,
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

            if (isLoading && entries.isEmpty()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    LargePageTitle(title = current.label)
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
                            title = current.label,
                            collapseFraction = collapseFractionProvider
                        )
                    }

                    item(key = "path_sub") {
                        Text(
                            text = current.path,
                            color = FmColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp)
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
                                                    while (stack.size > idx + 1) stack.removeAt(stack.lastIndex)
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

                    if (entries.isEmpty()) {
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
                        items(items = entries, key = { it.path }) { entry ->
                            ShizukuFileRow(
                                entry = entry,
                                onClick = {
                                    if (entry.isDirectory) {
                                        stack.add(ShizukuCrumb(entry.path, entry.name))
                                    } else {
                                        scope.launch {
                                            val cacheFile = File(File(context.cacheDir, "shizuku_open"), entry.name)
                                            val ok = ShizukuManager.copyFileToLocal(entry.path, cacheFile)
                                            if (ok) {
                                                val uri = FileProvider.getUriForFile(
                                                    context,
                                                    "${context.packageName}.fileprovider",
                                                    cacheFile
                                                )
                                                val ext = cacheFile.extension.lowercase()
                                                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
                                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(uri, mime)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                runCatching { context.startActivity(intent) }
                                                    .onFailure { onNotify("No app found to open ${entry.name}") }
                                            } else {
                                                onNotify("Could not read ${entry.name}")
                                            }
                                        }
                                    }
                                },
                                onCopyToDownloads = {
                                    scope.launch {
                                        val dlDir = Environment.getExternalStoragePublicDirectory(
                                            Environment.DIRECTORY_DOWNLOADS
                                        ) ?: File(Environment.getExternalStorageDirectory(), "Download")
                                        val outFile = File(dlDir, entry.name)
                                        val ok = ShizukuManager.copyFileToLocal(entry.path, outFile)
                                        onNotify(if (ok) "Saved to Downloads/${outFile.name}" else "Copy failed")
                                    }
                                },
                                onRename = { renameTarget = entry },
                                onDelete = { deleteTarget = entry }
                            )
                        }
                    }
                }
            }
        }

        LazyFastScroller(
            listState = listState,
            sectionLabelForIndex = { idx ->
                val itemIdx = (idx - 2).coerceIn(0, (entries.size - 1).coerceAtLeast(0))
                entries.getOrNull(itemIdx)?.name?.firstOrNull()?.uppercaseChar()?.toString()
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
                        val targetPath = "${current.path.trimEnd('/')}/${name.trim()}"
                        val ok = ShizukuManager.createDirectory(targetPath)
                        if (ok) {
                            refreshTick++
                            onNotify("Created $name")
                        } else {
                            onNotify("Could not create folder")
                        }
                    }
                }
            }
        )
    }

    renameTarget?.let { target ->
        TextInputModalDialog(
            title = "Rename",
            initialText = target.name,
            confirmLabel = "OK",
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                renameTarget = null
                if (newName.isNotBlank() && newName != target.name) {
                    scope.launch {
                        val parent = File(target.path).parent ?: current.path
                        val dst = "${parent.trimEnd('/')}/${newName.trim()}"
                        val ok = ShizukuManager.renamePath(target.path, dst)
                        if (ok) {
                            refreshTick++
                            onNotify("Renamed to $newName")
                        } else {
                            onNotify("Rename failed")
                        }
                    }
                }
            }
        )
    }

    deleteTarget?.let { target ->
        ConfirmActionDialog(
            title = "Delete ${target.name}?",
            message = "This will permanently delete ${target.name} via Shizuku.",
            confirmLabel = "Delete",
            destructive = true,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                scope.launch {
                    val ok = ShizukuManager.deletePath(target.path)
                    if (ok) {
                        refreshTick++
                        onNotify("Deleted ${target.name}")
                    } else {
                        onNotify("Delete failed")
                    }
                }
            }
        )
    }
}

@Composable
private fun ShizukuFileRow(
    entry: ShizukuFileEntry,
    onClick: () -> Unit,
    onCopyToDownloads: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val meta = if (entry.isDirectory) {
        "${FileFormatters.formatFolderDate(entry.lastModifiedMs)} | ${FileFormatters.formatItemCount(entry.childCount)}"
    } else {
        "${FileFormatters.formatFolderDate(entry.lastModifiedMs)} | ${FileFormatters.formatFileSize(entry.sizeBytes)}"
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
                .background(if (entry.isDirectory) FmColors.Background else FmColors.SurfaceCard),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                contentDescription = null,
                tint = if (entry.isDirectory) FmColors.FolderYellow else FmColors.AccentBlue,
                modifier = Modifier.size(if (entry.isDirectory) 36.dp else 24.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                color = FmColors.TextPrimary,
                fontSize = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = meta,
                color = FmColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
        if (entry.isDirectory) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = FmColors.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        } else {
            IconButton(onClick = onCopyToDownloads, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Download, contentDescription = "Save to Downloads", tint = FmColors.TextSecondary, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onRename, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Edit, contentDescription = "Rename", tint = FmColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = FmColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

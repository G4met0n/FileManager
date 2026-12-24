package com.meatproxy.filemanager.ui.screens

import android.content.Intent
import android.os.Environment
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.meatproxy.filemanager.data.mounts.MountEntry
import com.meatproxy.filemanager.data.mounts.MountProviderFactory
import com.meatproxy.filemanager.data.mounts.SavedMountConfig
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private data class MountCrumb(val path: String, val label: String)

/**
 * Unified HyperOS-styled browser for any mounted server or cloud (SMB/NAS, SFTP, FTP/FTPS, OneDrive).
 */
@Composable
fun UnifiedMountBrowserScreen(
    config: SavedMountConfig,
    onSyncFolder: (SavedMountConfig, String) -> Unit,
    onDeleteMount: (SavedMountConfig) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val provider = remember(config.id) { MountProviderFactory.create(context, config) }

    val rootPath = SavedMountConfig.normalizeRemotePath(config.basePath)
    val stack = remember(config.id) {
        mutableStateListOf(MountCrumb(rootPath, config.displayName))
    }
    var entries by remember { mutableStateOf<List<MountEntry>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var transferLabel by remember { mutableStateOf<String?>(null) }
    var transferProgress by remember { mutableFloatStateOf(0f) }
    var refreshTick by remember { mutableStateOf(0) }
    var activePopup by remember { mutableStateOf(ActivePopup.NONE) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showInAppPicker by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<MountEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<MountEntry?>(null) }

    val current = stack.lastOrNull() ?: MountCrumb(rootPath, config.displayName)

    LaunchedEffect(config.id, current.path, refreshTick) {
        isLoading = true
        errorMessage = null
        val res = provider.list(current.path)
        res.fold(
            onSuccess = {
                entries = it
                isLoading = false
            },
            onFailure = {
                errorMessage = it.message ?: "Connection failed"
                isLoading = false
            }
        )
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
                        icon = Icons.Outlined.CloudUpload,
                        contentDescription = "Upload",
                        bgAlpha = bgAlpha,
                        onClick = { showInAppPicker = true }
                    )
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

            transferLabel?.let { label ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                ) {
                    Text(label, color = FmColors.TextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { transferProgress },
                        modifier = Modifier.fillMaxWidth(),
                        color = FmColors.AccentBlue
                    )
                }
            }

            if (isLoading && entries.isEmpty()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    LargePageTitle(title = current.label)
                    JustASecLoadingState()
                }
            } else if (errorMessage != null) {
                Column(modifier = Modifier.fillMaxSize()) {
                    LargePageTitle(title = current.label)
                    EmptyFolderState(message = errorMessage ?: "Connection failed")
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
                    item(key = "sub") {
                        Text(
                            text = "${config.type.label} · ${config.subtitle()}",
                            color = FmColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp)
                        )
                    }

                    if (stack.size > 1) {
                        item(key = "crumbs") {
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
                            MountEntryRow(
                                entry = entry,
                                onClick = {
                                    if (entry.isDirectory) {
                                        stack.add(MountCrumb(entry.path, entry.name))
                                    } else {
                                        scope.launch {
                                            transferLabel = "Opening ${entry.name}…"
                                            transferProgress = 0f
                                            val cacheFile = File(File(context.cacheDir, "mount_preview"), entry.name)
                                            val res = provider.downloadTo(entry, cacheFile) { done, total ->
                                                transferProgress = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
                                            }
                                            transferLabel = null
                                            res.fold(
                                                onSuccess = { file ->
                                                    val uri = FileProvider.getUriForFile(
                                                        context,
                                                        "${context.packageName}.fileprovider",
                                                        file
                                                    )
                                                    val ext = file.extension.lowercase()
                                                    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
                                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                                        setDataAndType(uri, mime)
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    runCatching { context.startActivity(intent) }
                                                        .onFailure { onNotify("No app found to open ${entry.name}") }
                                                },
                                                onFailure = { onNotify("Download failed: ${it.message}") }
                                            )
                                        }
                                    }
                                },
                                onDownload = {
                                    scope.launch {
                                        val dlDir = Environment.getExternalStoragePublicDirectory(
                                            Environment.DIRECTORY_DOWNLOADS
                                        ) ?: File(Environment.getExternalStorageDirectory(), "Download")
                                        val outFile = File(dlDir, entry.name)
                                        transferLabel = "Downloading ${entry.name}…"
                                        transferProgress = 0f
                                        val res = provider.downloadTo(entry, outFile) { done, total ->
                                            transferProgress = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
                                        }
                                        transferLabel = null
                                        res.fold(
                                            onSuccess = { onNotify("Saved to Downloads/${it.name}") },
                                            onFailure = { onNotify("Download failed: ${it.message}") }
                                        )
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
                    text = "Compare & sync folder",
                    onClick = {
                        activePopup = ActivePopup.NONE
                        onSyncFolder(config, current.path)
                    }
                )
                PopupActionRow(
                    text = "Refresh",
                    onClick = {
                        activePopup = ActivePopup.NONE
                        refreshTick++
                    }
                )
                PopupActionRow(
                    text = "Remove mount",
                    onClick = {
                        activePopup = ActivePopup.NONE
                        onDeleteMount(config)
                        onBack()
                    }
                )
            }
        )
    }

    if (showNewFolderDialog) {
        TextInputModalDialog(
            title = "New remote folder",
            initialText = "",
            confirmLabel = "Create",
            onDismiss = { showNewFolderDialog = false },
            onConfirm = { name ->
                showNewFolderDialog = false
                if (name.isNotBlank()) {
                    scope.launch {
                        provider.createFolder(current.path, name).fold(
                            onSuccess = {
                                refreshTick++
                                onNotify("Created $name")
                            },
                            onFailure = { onNotify("Create folder failed: ${it.message}") }
                        )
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
                        provider.rename(target, newName).fold(
                            onSuccess = {
                                refreshTick++
                                onNotify("Renamed to $newName")
                            },
                            onFailure = { onNotify("Rename failed: ${it.message}") }
                        )
                    }
                }
            }
        )
    }

    deleteTarget?.let { target ->
        ConfirmActionDialog(
            title = "Delete ${target.name}?",
            message = "This will permanently delete \"${target.name}\" on ${config.displayName}.",
            confirmLabel = "Delete",
            destructive = true,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                scope.launch {
                    provider.delete(target).fold(
                        onSuccess = {
                            refreshTick++
                            onNotify("Deleted ${target.name}")
                        },
                        onFailure = { onNotify("Delete failed: ${it.message}") }
                    )
                }
            }
        )
    }

    if (showInAppPicker) {
        com.meatproxy.filemanager.ui.components.InAppFilePickerSheet(
            title = "Select files to upload",
            allowMultiple = true,
            allowFolders = false,
            confirmLabel = "Upload",
            onDismiss = { showInAppPicker = false },
            onConfirm = { picked ->
                showInAppPicker = false
                val files = picked.filter { it.isFile }
                if (files.isNotEmpty()) {
                    scope.launch {
                        var okCount = 0
                        for (file in files) {
                            transferLabel = "Uploading ${file.name}…"
                            transferProgress = 0f
                            val res = provider.uploadFrom(file, current.path, file.name) { done, total ->
                                transferProgress = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
                            }
                            if (res.isSuccess) okCount++
                        }
                        transferLabel = null
                        refreshTick++
                        onNotify("Uploaded $okCount/${files.size} file(s)")
                    }
                }
            }
        )
    }
}

@Composable
private fun MountEntryRow(
    entry: MountEntry,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val meta = buildString {
        if (entry.lastModifiedMs > 0L) append(FileFormatters.formatFolderDate(entry.lastModifiedMs))
        if (!entry.isDirectory && entry.sizeBytes > 0L) {
            if (isNotEmpty()) append(" | ")
            append(FileFormatters.formatFileSize(entry.sizeBytes))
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
            if (meta.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(meta, color = FmColors.TextSecondary, fontSize = 12.sp, maxLines = 1)
            }
        }
        if (!entry.isDirectory) {
            IconButton(onClick = onDownload, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Download, contentDescription = "Download", tint = FmColors.TextSecondary, modifier = Modifier.size(19.dp))
            }
        }
        IconButton(onClick = onRename, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Outlined.Edit, contentDescription = "Rename", tint = FmColors.TextSecondary, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = FmColors.TextSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

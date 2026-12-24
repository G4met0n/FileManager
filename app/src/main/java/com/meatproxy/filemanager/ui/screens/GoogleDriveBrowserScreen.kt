package com.meatproxy.filemanager.ui.screens

import android.app.Activity
import android.content.Intent
import android.os.Environment
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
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
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.CloudUpload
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
import com.google.android.gms.auth.api.identity.Identity
import com.meatproxy.filemanager.data.drive.DriveFileItem
import com.meatproxy.filemanager.data.drive.GoogleDriveRepository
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

private data class DriveBreadcrumb(val id: String, val label: String)

@Composable
fun GoogleDriveBrowserScreen(
    accountEmail: String,
    onDisconnectAccount: (String) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val stack = remember(accountEmail) {
        mutableStateListOf(DriveBreadcrumb("root", "My Drive"))
    }
    var accessToken by remember(accountEmail) {
        mutableStateOf(GoogleDriveRepository.getCachedToken(accountEmail))
    }
    var items by remember { mutableStateOf<List<DriveFileItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableStateOf(0) }
    var activePopup by remember { mutableStateOf(ActivePopup.NONE) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showInAppPicker by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<DriveFileItem?>(null) }
    var deleteTarget by remember { mutableStateOf<DriveFileItem?>(null) }

    val currentCrumb = stack.lastOrNull() ?: DriveBreadcrumb("root", "My Drive")

    LaunchedEffect(accountEmail, currentCrumb.id, refreshTick) {
        isLoading = true
        errorMessage = null
        val tokenRes = com.meatproxy.filemanager.data.drive.GoogleDriveAuthManager
            .getValidAccessToken(context, accountEmail)
        val activeToken = tokenRes.getOrElse { err ->
            errorMessage = err.message ?: "Session expired — reconnect Google Drive in Settings"
            isLoading = false
            return@LaunchedEffect
        }
        accessToken = activeToken

        val res = GoogleDriveRepository.listFolder(activeToken, currentCrumb.id)
        if (res.isSuccess) {
            items = res.getOrDefault(emptyList())
            isLoading = false
        } else if (res.exceptionOrNull()?.message == "UNAUTHORIZED") {
            GoogleDriveRepository.removeAccountToken(accountEmail)
            accessToken = null
            refreshTick++
        } else {
            errorMessage = res.exceptionOrNull()?.message ?: "Failed to load Drive folder"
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
                        icon = Icons.Outlined.CloudUpload,
                        contentDescription = "Upload file",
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

            if (isLoading && items.isEmpty()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    LargePageTitle(title = currentCrumb.label)
                    JustASecLoadingState()
                }
            } else if (errorMessage != null) {
                Column(modifier = Modifier.fillMaxSize()) {
                    LargePageTitle(title = currentCrumb.label)
                    EmptyFolderState(message = errorMessage ?: "Error")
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

                    item(key = "account_subtitle") {
                        Text(
                            text = accountEmail,
                            color = FmColors.TextSecondary,
                            fontSize = 13.sp,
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
                        items(items = items, key = { it.id }) { item ->
                            DriveFileRow(
                                item = item,
                                onClick = {
                                    if (item.isFolder) {
                                        stack.add(DriveBreadcrumb(item.id, item.name))
                                    } else {
                                        val token = accessToken ?: return@DriveFileRow
                                        scope.launch {
                                            onNotify("Downloading ${item.name}…")
                                            val cacheFile = File(File(context.cacheDir, "drive_preview"), item.name)
                                            val ok = GoogleDriveRepository.downloadFile(token, item, cacheFile)
                                            if (ok) {
                                                val uri = FileProvider.getUriForFile(
                                                    context,
                                                    "${context.packageName}.fileprovider",
                                                    cacheFile
                                                )
                                                val openMime = if (item.mimeType.startsWith("application/vnd.google-apps.")) {
                                                    "application/pdf"
                                                } else item.mimeType
                                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(uri, openMime)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                runCatching { context.startActivity(intent) }
                                                    .onFailure { onNotify("No app found to open ${item.name}") }
                                            } else {
                                                onNotify("Could not download ${item.name}")
                                            }
                                        }
                                    }
                                },
                                onDownload = {
                                    val token = accessToken ?: return@DriveFileRow
                                    scope.launch {
                                        val dlDir = Environment.getExternalStoragePublicDirectory(
                                            Environment.DIRECTORY_DOWNLOADS
                                        ) ?: File(Environment.getExternalStorageDirectory(), "Download")
                                        val outFile = File(dlDir, item.name)
                                        onNotify("Downloading ${item.name}…")
                                        val ok = GoogleDriveRepository.downloadFile(token, item, outFile)
                                        onNotify(if (ok) "Saved to Downloads/${outFile.name}" else "Download failed")
                                    }
                                },
                                onRename = { renameTarget = item },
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
                val itemIdx = (idx - 2).coerceIn(0, (items.size - 1).coerceAtLeast(0))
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
                    text = "Disconnect account",
                    onClick = {
                        activePopup = ActivePopup.NONE
                        onDisconnectAccount(accountEmail)
                        onBack()
                    }
                )
            }
        )
    }

    if (showNewFolderDialog) {
        TextInputModalDialog(
            title = "New Drive folder",
            initialText = "",
            confirmLabel = "Create",
            onDismiss = { showNewFolderDialog = false },
            onConfirm = { name ->
                showNewFolderDialog = false
                val token = accessToken ?: return@TextInputModalDialog
                if (name.isNotBlank()) {
                    scope.launch {
                        val ok = GoogleDriveRepository.createFolder(token, currentCrumb.id, name)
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
                val token = accessToken ?: return@TextInputModalDialog
                if (newName.isNotBlank() && newName != target.name) {
                    scope.launch {
                        val ok = GoogleDriveRepository.renameFile(token, target.id, newName)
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
            title = "Move to Drive Trash?",
            message = "\"${target.name}\" will be moved to your Google Drive Trash.",
            confirmLabel = "Move to Trash",
            destructive = true,
            onDismiss = { deleteTarget = null },
            onConfirm = {
                deleteTarget = null
                val token = accessToken ?: return@ConfirmActionDialog
                scope.launch {
                    val ok = GoogleDriveRepository.trashFile(token, target.id)
                    if (ok) {
                        refreshTick++
                        onNotify("Moved to Drive Trash")
                    } else {
                        onNotify("Could not delete item")
                    }
                }
            }
        )
    }

    if (showInAppPicker) {
        com.meatproxy.filemanager.ui.components.InAppFilePickerSheet(
            title = "Select files to upload to Drive",
            allowMultiple = true,
            allowFolders = false,
            confirmLabel = "Upload",
            onDismiss = { showInAppPicker = false },
            onConfirm = { picked ->
                showInAppPicker = false
                val token = accessToken ?: return@InAppFilePickerSheet
                val files = picked.filter { it.isFile }
                if (files.isNotEmpty()) {
                    scope.launch {
                        var okCount = 0
                        for (file in files) {
                            onNotify("Uploading ${file.name}…")
                            val uri = android.net.Uri.fromFile(file)
                            val ext = file.extension.lowercase()
                            val mime = android.webkit.MimeTypeMap.getSingleton()
                                .getMimeTypeFromExtension(ext) ?: "application/octet-stream"
                            if (GoogleDriveRepository.uploadLocalUri(context, token, currentCrumb.id, uri, file.name, mime)) {
                                okCount++
                            }
                        }
                        refreshTick++
                        onNotify("Uploaded $okCount/${files.size} file(s) to Drive")
                    }
                }
            }
        )
    }
}

@Composable
private fun DriveFileRow(
    item: DriveFileItem,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    val icon = when {
        item.isFolder -> Icons.Filled.Folder
        item.mimeType.startsWith("image/") -> Icons.Filled.Image
        item.mimeType.startsWith("video/") -> Icons.Filled.Videocam
        item.mimeType.startsWith("audio/") -> Icons.Filled.MusicNote
        else -> Icons.Filled.Description
    }
    val tint = when {
        item.isFolder -> FmColors.FolderYellow
        item.mimeType.startsWith("image/") -> FmColors.CategoryImages
        item.mimeType.startsWith("video/") -> FmColors.CategoryVideos
        item.mimeType.startsWith("audio/") -> FmColors.CategoryMusic
        else -> FmColors.AccentBlue
    }
    val meta = buildString {
        if (item.modifiedTime.length >= 10) append(item.modifiedTime.substring(0, 10))
        if (!item.isFolder && item.sizeBytes > 0L) {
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
                .background(if (item.isFolder) FmColors.Background else FmColors.SurfaceCard),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(if (item.isFolder) 36.dp else 24.dp)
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
        if (item.isFolder) {
            IconButton(onClick = onRename, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Edit, contentDescription = "Rename", tint = FmColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Delete, contentDescription = "Trash", tint = FmColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
        } else {
            IconButton(onClick = onDownload, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Download, contentDescription = "Download", tint = FmColors.TextSecondary, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onRename, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Edit, contentDescription = "Rename", tint = FmColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Delete, contentDescription = "Trash", tint = FmColors.TextSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

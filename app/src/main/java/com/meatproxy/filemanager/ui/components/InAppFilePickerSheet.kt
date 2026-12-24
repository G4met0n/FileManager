package com.meatproxy.filemanager.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.FileManagerApp
import com.meatproxy.filemanager.data.model.DisplaySettings
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.theme.FmColors
import java.io.File
import java.util.Locale

/**
 * Native HyperOS in-app file & folder picker used for uploading files/folders to
 * GitHub, Mounted Servers (SMB/SFTP/FTP/OneDrive), and Google Drive without ever
 * dropping out to Android's system document picker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InAppFilePickerSheet(
    title: String = "Select files to upload",
    allowMultiple: Boolean = true,
    allowFolders: Boolean = true,
    confirmLabel: String = "Upload",
    onDismiss: () -> Unit,
    onConfirm: (List<File>) -> Unit
) {
    val context = LocalContext.current
    val repo = remember(context) { (context.applicationContext as FileManagerApp).storageRepository }
    val rootDir = remember(repo) { repo.rootStorageDir }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var currentDir by remember { mutableStateOf(rootDir) }
    var items by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }

    val quickChips = remember(rootDir) {
        listOf(
            "My phone" to rootDir,
            "Downloads" to File(rootDir, "Download"),
            "Documents" to File(rootDir, "Documents"),
            "Pictures" to File(rootDir, "Pictures"),
            "DCIM" to File(rootDir, "DCIM")
        ).filter { it.second.exists() && it.second.isDirectory }
    }

    LaunchedEffect(currentDir) {
        val raw = repo.loadDirectory(currentDir, DisplaySettings())
        items = raw.sortedWith(
            compareByDescending<FileItem> { it.isDirectory }
                .thenBy { it.name.lowercase(Locale.US) }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FmColors.DialogSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .navigationBarsPadding()
        ) {
            // Header with Up button & title
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentDir.absolutePath != rootDir.absolutePath) {
                    IconButton(onClick = {
                        currentDir.parentFile?.let { parent ->
                            if (parent.absolutePath.startsWith(rootDir.absolutePath)) {
                                currentDir = parent
                            }
                        }
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Up",
                            tint = FmColors.TextPrimary
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = FmColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentDir.absolutePath.removePrefix(rootDir.absolutePath).ifBlank { "/My phone" },
                        color = FmColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Quick-jump folder chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(quickChips) { (label, dir) ->
                    val active = currentDir.absolutePath == dir.absolutePath
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) FmColors.AccentBlue else FmColors.SurfaceCard)
                            .clickable { currentDir = dir }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color.White else FmColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // File list
            if (items.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    EmptyFolderState(message = "Empty folder")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(items = items, key = { it.path }) { item ->
                        val isSelected = item.path in selectedPaths
                        val selectable = !item.isDirectory || allowFolders
                        val meta = if (item.isDirectory) {
                            FileFormatters.formatItemCount(item.childCount)
                        } else {
                            FileFormatters.formatFileSize(item.sizeBytes)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (item.isDirectory) {
                                        currentDir = File(item.path)
                                    } else {
                                        selectedPaths = if (allowMultiple) {
                                            if (isSelected) selectedPaths - item.path else selectedPaths + item.path
                                        } else {
                                            if (isSelected) emptySet() else setOf(item.path)
                                        }
                                    }
                                }
                                .padding(horizontal = 18.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FileThumbnailOrIcon(item = item, size = 40.dp, cornerRadius = 8.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    color = FmColors.TextPrimary,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = meta,
                                    color = FmColors.TextSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                            if (selectable) {
                                Box(
                                    modifier = Modifier
                                        .clickable {
                                            selectedPaths = if (allowMultiple) {
                                                if (isSelected) selectedPaths - item.path else selectedPaths + item.path
                                            } else {
                                                if (isSelected) emptySet() else setOf(item.path)
                                            }
                                        }
                                        .padding(6.dp)
                                ) {
                                    SelectionCheckBadge(selected = isSelected)
                                }
                            } else {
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

            // Sticky bottom action bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(FmColors.SurfaceCard)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (selectedPaths.isEmpty()) "Tap files or check folders" else "${selectedPaths.size} item(s) selected",
                    color = FmColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Button(
                    enabled = selectedPaths.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = FmColors.AccentBlueButton),
                    onClick = {
                        val files = selectedPaths.map { File(it) }.filter { it.exists() }
                        onConfirm(files)
                    }
                ) {
                    Text(confirmLabel, color = Color.White)
                }
            }
        }
    }
}

/**
 * Expands a list of picked local files/folders into Pair(relativePath, File) entries
 * so uploading a folder to GitHub preserves its nested directory structure cleanly.
 */
fun expandPickedFilesWithRelativePaths(picked: List<File>): List<Pair<String, File>> {
    val out = mutableListOf<Pair<String, File>>()
    fun walk(file: File, prefix: String) {
        if (file.isDirectory) {
            val nextPrefix = if (prefix.isEmpty()) file.name else "$prefix/${file.name}"
            file.listFiles()?.forEach { child -> walk(child, nextPrefix) }
        } else if (file.isFile) {
            val rel = if (prefix.isEmpty()) file.name else "$prefix/${file.name}"
            out += rel to file
        }
    }
    picked.forEach { walk(it, "") }
    return out
}

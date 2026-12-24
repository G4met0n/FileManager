package com.meatproxy.filemanager.ui.screens

import android.os.Environment
import android.provider.OpenableColumns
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
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.github.GitHubContentItem
import com.meatproxy.filemanager.data.github.GitHubRepository
import com.meatproxy.filemanager.data.tools.ArchiveEngine
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.components.EmptyFolderState
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.components.JustASecLoadingState
import com.meatproxy.filemanager.ui.components.LargePageTitle
import com.meatproxy.filemanager.ui.components.ToolbarCircleButton
import com.meatproxy.filemanager.ui.theme.FmColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private data class RepoCrumb(val path: String, val label: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GitHubRepoBrowserScreen(
    owner: String,
    repo: String,
    defaultBranch: String,
    onOpenCodeViewer: (String) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val token = remember { GitHubRepository.getToken(context) }

    var currentBranch by remember(defaultBranch) { mutableStateOf(defaultBranch.ifBlank { "main" }) }
    var branches by remember { mutableStateOf<List<String>>(listOf(defaultBranch.ifBlank { "main" })) }
    val stack = remember(owner, repo) { mutableStateListOf(RepoCrumb("", repo)) }

    var contents by remember { mutableStateOf<List<GitHubContentItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableStateOf(0) }

    var showBranchSheet by remember { mutableStateOf(false) }
    var showDownloadZipSheet by remember { mutableStateOf(false) }
    var showInAppPicker by remember { mutableStateOf(false) }
    var stagedUploadFiles by remember { mutableStateOf<List<Pair<String, File>>>(emptyList()) }

    val current = stack.lastOrNull() ?: RepoCrumb("", repo)

    LaunchedEffect(owner, repo) {
        GitHubRepository.listBranches(owner, repo, token).onSuccess { list ->
            if (list.isNotEmpty()) branches = list
        }
    }

    LaunchedEffect(owner, repo, currentBranch, current.path, refreshTick) {
        isLoading = true
        errorMessage = null
        GitHubRepository.listContents(owner, repo, current.path, currentBranch, token).fold(
            onSuccess = {
                contents = it
                isLoading = false
            },
            onFailure = {
                errorMessage = it.message ?: "Could not load repository contents"
                isLoading = false
            }
        )
    }

    BackHandler {
        if (stack.size > 1) stack.removeAt(stack.lastIndex) else onBack()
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
                        icon = Icons.Outlined.FolderZip,
                        contentDescription = "Download repository ZIP",
                        bgAlpha = bgAlpha,
                        onClick = { showDownloadZipSheet = true }
                    )
                    if (token.isNotBlank()) {
                        ToolbarCircleButton(
                            icon = Icons.Outlined.CloudUpload,
                            contentDescription = "Upload & commit files",
                            bgAlpha = bgAlpha,
                            onClick = { showInAppPicker = true }
                        )
                    }
                }
            )

            statusBanner?.let { msg ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                ) {
                    Text(msg, color = FmColors.TextSecondary, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = FmColors.AccentBlue)
                }
            }

            if (isLoading && contents.isEmpty()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    LargePageTitle(title = current.label)
                    JustASecLoadingState()
                }
            } else if (errorMessage != null) {
                Column(modifier = Modifier.fillMaxSize()) {
                    LargePageTitle(title = current.label)
                    EmptyFolderState(message = errorMessage ?: "Error")
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 84.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(key = "title") {
                        LargePageTitle(title = current.label, collapseFraction = collapseFractionProvider)
                    }

                    // Owner/repo + Branch switcher pill
                    item(key = "branch_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "$owner/$repo",
                                color = FmColors.TextSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(FmColors.SurfaceCard)
                                    .clickable { showBranchSheet = true }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(currentBranch, color = FmColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = FmColors.TextPrimary, modifier = Modifier.size(16.dp))
                            }
                        }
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
                                                fontSize = 13.sp
                                            )
                                        }
                                        if (!isLast) {
                                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = FmColors.TextSecondary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (contents.isEmpty()) {
                        item(key = "empty") { EmptyFolderState(message = "Empty directory") }
                    } else {
                        items(items = contents, key = { it.path }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (item.isDirectory) {
                                            stack.add(RepoCrumb(item.path, item.name))
                                        } else if (item.downloadUrl != null) {
                                            scope.launch {
                                                statusBanner = "Loading ${item.name}…"
                                                val cacheFile = File(File(context.cacheDir, "gh_preview"), item.name)
                                                GitHubRepository.downloadFile(item.downloadUrl, cacheFile, token).fold(
                                                    onSuccess = { file ->
                                                        statusBanner = null
                                                        onOpenCodeViewer(file.absolutePath)
                                                    },
                                                    onFailure = {
                                                        statusBanner = null
                                                        onNotify("Could not open ${item.name}")
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    .padding(horizontal = 20.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (item.isDirectory) FmColors.Background else FmColors.SurfaceCard),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (item.isDirectory) Icons.Filled.Folder else Icons.Filled.Description,
                                        contentDescription = null,
                                        tint = if (item.isDirectory) FmColors.FolderYellow else FmColors.AccentBlue,
                                        modifier = Modifier.size(if (item.isDirectory) 34.dp else 22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.name, color = FmColors.TextPrimary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (!item.isDirectory && item.sizeBytes > 0L) {
                                        Text(FileFormatters.formatFileSize(item.sizeBytes), color = FmColors.TextSecondary, fontSize = 12.sp)
                                    }
                                }
                                if (item.isDirectory) {
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = FmColors.TextSecondary, modifier = Modifier.size(20.dp))
                                } else if (item.downloadUrl != null) {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                val dlDir = Environment.getExternalStoragePublicDirectory(
                                                    Environment.DIRECTORY_DOWNLOADS
                                                ) ?: File(Environment.getExternalStorageDirectory(), "Download")
                                                val outFile = File(dlDir, item.name)
                                                statusBanner = "Downloading ${item.name}…"
                                                GitHubRepository.downloadFile(item.downloadUrl, outFile, token).fold(
                                                    onSuccess = {
                                                        statusBanner = null
                                                        onNotify("Saved to Downloads/${it.name}")
                                                    },
                                                    onFailure = {
                                                        statusBanner = null
                                                        onNotify("Download failed")
                                                    }
                                                )
                                            }
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(Icons.Outlined.Download, contentDescription = "Download", tint = FmColors.TextSecondary, modifier = Modifier.size(19.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Branch switcher sheet
    if (showBranchSheet) {
        ModalBottomSheet(onDismissRequest = { showBranchSheet = false }, containerColor = FmColors.DialogSurface) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Switch branch", color = FmColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                branches.forEach { b ->
                    val selected = b == currentBranch
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) FmColors.AccentBlue else FmColors.SurfaceCard)
                            .clickable {
                                currentBranch = b
                                stack.clear()
                                stack.add(RepoCrumb("", repo))
                                showBranchSheet = false
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text(b, color = if (selected) Color.White else FmColors.TextPrimary, fontSize = 15.sp)
                    }
                }
            }
        }
    }

    // Download full repo ZIP (+ optional auto-extract)
    if (showDownloadZipSheet) {
        var autoExtract by remember { mutableStateOf(true) }
        ModalBottomSheet(onDismissRequest = { showDownloadZipSheet = false }, containerColor = FmColors.DialogSurface) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Download $repo ($currentBranch)", color = FmColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = autoExtract, onCheckedChange = { autoExtract = it })
                    Text("Automatically extract ZIP into Downloads/$repo", color = FmColors.TextPrimary, fontSize = 14.sp)
                }
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = FmColors.AccentBlueButton),
                    onClick = {
                        showDownloadZipSheet = false
                        scope.launch {
                            val dlDir = Environment.getExternalStoragePublicDirectory(
                                Environment.DIRECTORY_DOWNLOADS
                            ) ?: File(Environment.getExternalStorageDirectory(), "Download")
                            val zipFile = File(dlDir, "${repo}_${currentBranch}.zip")
                            statusBanner = "Downloading $repo ($currentBranch)…"
                            GitHubRepository.downloadRepoZip(owner, repo, currentBranch, zipFile, token).fold(
                                onSuccess = { downloadedZip ->
                                    if (autoExtract) {
                                        statusBanner = "Extracting ${downloadedZip.name}…"
                                        val extractDir = File(dlDir, repo)
                                        ArchiveEngine.extractArchive(downloadedZip, extractDir, null)
                                        statusBanner = null
                                        onNotify("Extracted to Downloads/$repo/")
                                    } else {
                                        statusBanner = null
                                        onNotify("Saved Downloads/${downloadedZip.name}")
                                    }
                                },
                                onFailure = {
                                    statusBanner = null
                                    onNotify("Download failed: ${it.message}")
                                }
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Download Now", color = Color.White)
                }
            }
        }
    }

    // Atomic multi-file commit sheet
    if (stagedUploadFiles.isNotEmpty()) {
        var commitMsg by remember { mutableStateOf("Upload ${stagedUploadFiles.size} file(s) from File Manager") }
        var newBranch by remember { mutableStateOf("") }
        var pushing by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { if (!pushing) stagedUploadFiles = emptyList() },
            containerColor = FmColors.DialogSurface
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Commit ${stagedUploadFiles.size} file(s) to $repo",
                    color = FmColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Target: /$currentBranch/${current.path.trim('/')}",
                    color = FmColors.TextSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = commitMsg,
                    onValueChange = { commitMsg = it },
                    label = { Text("Commit message") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newBranch,
                    onValueChange = { newBranch = it },
                    label = { Text("Create new branch (optional, blank = $currentBranch)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = commitMsg.isNotBlank() && !pushing,
                    colors = ButtonDefaults.buttonColors(containerColor = FmColors.AccentBlueButton),
                    onClick = {
                        pushing = true
                        val snapshot = stagedUploadFiles
                        scope.launch {
                            GitHubRepository.commitFilesAtomically(
                                owner = owner,
                                repo = repo,
                                baseBranch = currentBranch,
                                repoSubDir = current.path,
                                files = snapshot,
                                commitMessage = commitMsg,
                                newBranchName = newBranch.trim().takeIf { it.isNotBlank() },
                                token = token,
                                onProgress = { statusBanner = it }
                            ).fold(
                                onSuccess = { pushedBranch ->
                                    pushing = false
                                    statusBanner = null
                                    stagedUploadFiles = emptyList()
                                    currentBranch = pushedBranch
                                    refreshTick++
                                    onNotify("Committed ${snapshot.size} file(s) to $pushedBranch")
                                },
                                onFailure = { err ->
                                    pushing = false
                                    statusBanner = null
                                    onNotify("Commit failed: ${err.message}")
                                }
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (pushing) "Committing…" else "Commit & Push", color = Color.White)
                }
            }
        }
    }

    if (showInAppPicker) {
        com.meatproxy.filemanager.ui.components.InAppFilePickerSheet(
            title = "Select files or folders to commit",
            allowMultiple = true,
            allowFolders = true,
            confirmLabel = "Stage for Commit",
            onDismiss = { showInAppPicker = false },
            onConfirm = { picked ->
                showInAppPicker = false
                val expanded = com.meatproxy.filemanager.ui.components.expandPickedFilesWithRelativePaths(picked)
                if (expanded.isEmpty()) {
                    onNotify("No files found in selection")
                } else {
                    stagedUploadFiles = expanded
                }
            }
        )
    }
}

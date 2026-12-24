package com.meatproxy.filemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.meatproxy.filemanager.data.mounts.MountProviderFactory
import com.meatproxy.filemanager.data.mounts.MountType
import com.meatproxy.filemanager.data.mounts.SavedMountConfig
import com.meatproxy.filemanager.data.tools.DiffCompareMode
import com.meatproxy.filemanager.data.tools.DiffStatus
import com.meatproxy.filemanager.data.tools.FolderSyncEngine
import com.meatproxy.filemanager.data.tools.SyncAction
import com.meatproxy.filemanager.data.tools.SyncDiffItem
import com.meatproxy.filemanager.data.tools.SyncMode
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.components.ConfirmActionDialog
import com.meatproxy.filemanager.ui.components.EmptyFolderState
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.components.LargePageTitle
import com.meatproxy.filemanager.ui.theme.FmColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

private enum class DiffFilterTab(val label: String) {
    CHANGES("Changes"),
    MISSING("Missing"),
    OUTDATED("Outdated"),
    CONFLICTS("Conflicts"),
    IDENTICAL("Identical")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderSyncScreen(
    rootStoragePath: String,
    initialLeftPath: String?,
    savedMounts: List<SavedMountConfig>,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val defaultLeft = remember(initialLeftPath, rootStoragePath) {
        val p = initialLeftPath?.takeIf { it.isNotBlank() } ?: "$rootStoragePath/Download"
        SavedMountConfig(
            id = "local_left",
            type = MountType.LOCAL,
            displayName = File(p).name.ifBlank { "Local" },
            basePath = p
        )
    }
    val defaultRight = remember(rootStoragePath, savedMounts) {
        savedMounts.firstOrNull() ?: SavedMountConfig(
            id = "local_right",
            type = MountType.LOCAL,
            displayName = "Documents",
            basePath = "$rootStoragePath/Documents"
        )
    }

    var leftConfig by remember { mutableStateOf(defaultLeft) }
    var rightConfig by remember { mutableStateOf(defaultRight) }
    var syncMode by remember { mutableStateOf(SyncMode.UPDATE_L_TO_R) }
    var compareMode by remember { mutableStateOf(DiffCompareMode.FAST_METADATA) }
    var allowMirrorDeletes by remember { mutableStateOf(false) }

    var diffItems by remember { mutableStateOf<List<SyncDiffItem>>(emptyList()) }
    var activeFilter by remember { mutableStateOf(DiffFilterTab.CHANGES) }
    var isScanning by remember { mutableStateOf(false) }
    var scanStatus by remember { mutableStateOf("") }
    var isSyncing by remember { mutableStateOf(false) }
    var syncProgress by remember { mutableStateOf(0f) }
    var syncStatusText by remember { mutableStateOf("") }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    var pickingSide by remember { mutableStateOf<String?>(null) } // "LEFT" or "RIGHT"
    var showConfirmSyncDialog by remember { mutableStateOf(false) }

    fun reapplyModeDefaults(newMode: SyncMode, deletesAllowed: Boolean) {
        diffItems = diffItems.map { item ->
            item.copy(action = FolderSyncEngine.defaultActionFor(item.status, newMode, deletesAllowed))
        }
    }

    fun runCompare() {
        activeJob?.cancel()
        isScanning = true
        scanStatus = "Scanning folders…"
        activeJob = scope.launch {
            val leftProvider = MountProviderFactory.create(context, leftConfig)
            val rightProvider = MountProviderFactory.create(context, rightConfig)
            val result = FolderSyncEngine.computeDiff(
                leftProvider = leftProvider,
                leftRootPath = leftConfig.basePath,
                rightProvider = rightProvider,
                rightRootPath = rightConfig.basePath,
                mode = syncMode,
                compareMode = compareMode,
                allowMirrorDeletes = allowMirrorDeletes,
                onProgress = { count, label ->
                    scanStatus = "Scanned $count files · $label"
                }
            )
            diffItems = result
            isScanning = false
            val changes = result.count { it.status != DiffStatus.IDENTICAL }
            onNotify("Found $changes difference(s) across ${result.size} files")
        }
    }

    fun runSyncExecution() {
        activeJob?.cancel()
        isSyncing = true
        syncProgress = 0f
        activeJob = scope.launch {
            val leftProvider = MountProviderFactory.create(context, leftConfig)
            val rightProvider = MountProviderFactory.create(context, rightConfig)
            val res = FolderSyncEngine.executeSync(
                items = diffItems,
                leftProvider = leftProvider,
                leftRootPath = leftConfig.basePath,
                rightProvider = rightProvider,
                rightRootPath = rightConfig.basePath,
                tempDir = File(context.cacheDir, "sync_stage"),
                onProgress = { idx, total, name ->
                    syncProgress = if (total > 0) idx.toFloat() / total else 1f
                    syncStatusText = "($idx/$total) $name"
                }
            )
            isSyncing = false
            onNotify(
                "Synced: ${res.copiedCount} copied, ${res.deletedCount} deleted" +
                    if (res.failedCount > 0) ", ${res.failedCount} failed" else ""
            )
            runCompare()
        }
    }

    val filteredItems = remember(diffItems, activeFilter) {
        when (activeFilter) {
            DiffFilterTab.CHANGES -> diffItems.filter { it.status != DiffStatus.IDENTICAL }
            DiffFilterTab.MISSING -> diffItems.filter { it.status == DiffStatus.ONLY_LEFT || it.status == DiffStatus.ONLY_RIGHT }
            DiffFilterTab.OUTDATED -> diffItems.filter { it.status == DiffStatus.NEWER_LEFT || it.status == DiffStatus.NEWER_RIGHT }
            DiffFilterTab.CONFLICTS -> diffItems.filter { it.status == DiffStatus.CONFLICT }
            DiffFilterTab.IDENTICAL -> diffItems.filter { it.status == DiffStatus.IDENTICAL }
        }
    }

    val actionableItems = remember(diffItems) { diffItems.filter { it.action != SyncAction.SKIP } }
    val deleteCount = remember(actionableItems) { actionableItems.count { it.action == SyncAction.DELETE_RIGHT } }
    val copyBytes = remember(actionableItems) {
        actionableItems.sumOf {
            when (it.action) {
                SyncAction.COPY_L_TO_R -> it.leftEntry?.sizeBytes ?: 0L
                SyncAction.COPY_R_TO_L -> it.rightEntry?.sizeBytes ?: 0L
                else -> 0L
            }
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
                title = "Folder sync & diff",
                collapseFraction = collapseFractionProvider,
                showBack = true,
                onBack = onBack
            )

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 110.dp),
                modifier = Modifier.weight(1f)
            ) {
                item(key = "title") {
                    LargePageTitle(title = "Folder sync & diff", collapseFraction = collapseFractionProvider)
                }

                // Side-by-side endpoint cards
                item(key = "endpoints") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EndpointCard(
                            sideLabel = "LEFT",
                            config = leftConfig,
                            onClick = { pickingSide = "LEFT" },
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                val tmp = leftConfig
                                leftConfig = rightConfig
                                rightConfig = tmp
                                diffItems = emptyList()
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(FmColors.SurfaceCard)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SwapHoriz,
                                contentDescription = "Swap folders",
                                tint = FmColors.TextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        EndpointCard(
                            sideLabel = "RIGHT",
                            config = rightConfig,
                            onClick = { pickingSide = "RIGHT" },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Sync mode & Compare mode chips
                item(key = "controls") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SyncMode.entries.forEach { m ->
                                val selected = syncMode == m
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) FmColors.AccentBlue else FmColors.SurfaceCard)
                                        .clickable {
                                            syncMode = m
                                            reapplyModeDefaults(m, allowMirrorDeletes)
                                        }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = m.label,
                                        color = if (selected) Color.White else FmColors.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DiffCompareMode.entries.forEach { cm ->
                                    val selected = compareMode == cm
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) FmColors.AmberBreadcrumbBg else FmColors.SurfaceCard)
                                            .clickable { compareMode = cm }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = cm.label,
                                            color = if (selected) FmColors.AmberBreadcrumbText else FmColors.TextSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                            Button(
                                enabled = !isScanning && !isSyncing,
                                onClick = { runCompare() },
                                colors = ButtonDefaults.buttonColors(containerColor = FmColors.AccentBlueButton),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("Compare", color = Color.White, fontSize = 13.sp)
                            }
                        }

                        if (syncMode == SyncMode.MIRROR_L_TO_R) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(FmColors.SurfaceCard)
                                    .clickable {
                                        allowMirrorDeletes = !allowMirrorDeletes
                                        reapplyModeDefaults(syncMode, allowMirrorDeletes)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Checkbox(
                                    checked = allowMirrorDeletes,
                                    onCheckedChange = {
                                        allowMirrorDeletes = it
                                        reapplyModeDefaults(syncMode, it)
                                    }
                                )
                                Text(
                                    text = "Delete extra files on Right (Mirror)",
                                    color = if (allowMirrorDeletes) FmColors.DangerRed else FmColors.TextSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                if (isScanning) {
                    item(key = "scanning") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(scanStatus, color = FmColors.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                } else if (diffItems.isNotEmpty()) {
                    item(key = "filters") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(DiffFilterTab.entries) { tab ->
                                val count = when (tab) {
                                    DiffFilterTab.CHANGES -> diffItems.count { it.status != DiffStatus.IDENTICAL }
                                    DiffFilterTab.MISSING -> diffItems.count { it.status == DiffStatus.ONLY_LEFT || it.status == DiffStatus.ONLY_RIGHT }
                                    DiffFilterTab.OUTDATED -> diffItems.count { it.status == DiffStatus.NEWER_LEFT || it.status == DiffStatus.NEWER_RIGHT }
                                    DiffFilterTab.CONFLICTS -> diffItems.count { it.status == DiffStatus.CONFLICT }
                                    DiffFilterTab.IDENTICAL -> diffItems.count { it.status == DiffStatus.IDENTICAL }
                                }
                                val selected = activeFilter == tab
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) FmColors.AccentBlue else FmColors.SurfaceCard)
                                        .clickable { activeFilter = tab }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "${tab.label} ($count)",
                                        color = if (selected) Color.White else FmColors.TextPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    if (filteredItems.isEmpty()) {
                        item(key = "no_matches") {
                            EmptyFolderState(message = "No items in this category")
                        }
                    } else {
                        items(items = filteredItems, key = { it.relativePath }) { item ->
                            DiffComparisonRow(
                                item = item,
                                onCycleAction = {
                                    val next = when (item.action) {
                                        SyncAction.COPY_L_TO_R -> if (item.rightEntry != null) SyncAction.COPY_R_TO_L else SyncAction.SKIP
                                        SyncAction.COPY_R_TO_L -> if (item.rightEntry != null && item.leftEntry == null) SyncAction.DELETE_RIGHT else SyncAction.SKIP
                                        SyncAction.DELETE_RIGHT -> SyncAction.SKIP
                                        SyncAction.SKIP -> when {
                                            item.leftEntry != null -> SyncAction.COPY_L_TO_R
                                            item.rightEntry != null -> SyncAction.COPY_R_TO_L
                                            else -> SyncAction.SKIP
                                        }
                                    }
                                    diffItems = diffItems.map {
                                        if (it.relativePath == item.relativePath) it.copy(action = next) else it
                                    }
                                }
                            )
                        }
                    }
                } else {
                    item(key = "idle_hint") {
                        EmptyFolderState(message = "Pick Left & Right folders, then tap Compare")
                    }
                }
            }

            // Sticky bottom dry-run / progress bar
            if (isSyncing) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FmColors.BottomNavBg)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(syncStatusText, color = FmColors.TextPrimary, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { activeJob?.cancel(); isSyncing = false }) {
                            Text("Cancel", fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { syncProgress }, modifier = Modifier.fillMaxWidth(), color = FmColors.AccentBlue)
                }
            } else if (actionableItems.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FmColors.BottomNavBg)
                        .border(0.5.dp, FmColors.BottomNavBorder)
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${actionableItems.size} file(s) · ${FileFormatters.formatFileSize(copyBytes)}",
                            color = FmColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (deleteCount > 0) "$deleteCount deletion(s) on Right" else "Non-destructive sync",
                            color = if (deleteCount > 0) FmColors.DangerRed else FmColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Button(
                        onClick = {
                            if (deleteCount > 0) showConfirmSyncDialog = true
                            else runSyncExecution()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = FmColors.AccentBlueButton)
                    ) {
                        Icon(Icons.Outlined.Sync, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sync Now", color = Color.White)
                    }
                }
            }
        }
    }

    // Folder / Mount endpoint picker sheet
    pickingSide?.let { side ->
        ModalBottomSheet(
            onDismissRequest = { pickingSide = null },
            containerColor = FmColors.DialogSurface
        ) {
            val commonLocalDirs = remember(rootStoragePath) {
                listOf("Download", "Documents", "DCIM", "Pictures", "Music", "Movies")
                    .map { File(rootStoragePath, it) }
                    .filter { it.exists() && it.isDirectory }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Select $side folder",
                    color = FmColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text("Local folders", color = FmColors.TextSectionHeader, fontSize = 12.sp)
                commonLocalDirs.forEach { dir ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(FmColors.SurfaceCard)
                            .clickable {
                                val cfg = SavedMountConfig(
                                    id = "local_${dir.name}",
                                    type = MountType.LOCAL,
                                    displayName = dir.name,
                                    basePath = dir.absolutePath
                                )
                                if (side == "LEFT") leftConfig = cfg else rightConfig = cfg
                                diffItems = emptyList()
                                pickingSide = null
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Folder, contentDescription = null, tint = FmColors.FolderYellow, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(dir.name, color = FmColors.TextPrimary, fontSize = 15.sp)
                    }
                }
                if (savedMounts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Mounted servers & clouds", color = FmColors.TextSectionHeader, fontSize = 12.sp)
                    savedMounts.forEach { mount ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(FmColors.SurfaceCard)
                                .clickable {
                                    if (side == "LEFT") leftConfig = mount else rightConfig = mount
                                    diffItems = emptyList()
                                    pickingSide = null
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Sync, contentDescription = null, tint = FmColors.AccentBlue, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(mount.displayName, color = FmColors.TextPrimary, fontSize = 15.sp)
                                Text(mount.subtitle(), color = FmColors.TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirmSyncDialog) {
        ConfirmActionDialog(
            title = "Confirm Mirror Sync",
            message = "This will copy/update ${actionableItems.size - deleteCount} file(s) and permanently DELETE $deleteCount extra file(s) on ${rightConfig.displayName}.",
            confirmLabel = "Sync & Delete",
            destructive = true,
            onDismiss = { showConfirmSyncDialog = false },
            onConfirm = {
                showConfirmSyncDialog = false
                runSyncExecution()
            }
        )
    }
}

@Composable
private fun EndpointCard(
    sideLabel: String,
    config: SavedMountConfig,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(FmColors.SurfaceCard)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Text(sideLabel, color = FmColors.TextSectionHeader, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = config.displayName,
            color = FmColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = config.type.label,
            color = FmColors.TextSecondary,
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun DiffComparisonRow(
    item: SyncDiffItem,
    onCycleAction: () -> Unit
) {
    val badgeColor = when (item.status) {
        DiffStatus.ONLY_LEFT -> Color(0xFF34C759)
        DiffStatus.ONLY_RIGHT -> Color(0xFFAF52DE)
        DiffStatus.NEWER_LEFT -> FmColors.AccentBlue
        DiffStatus.NEWER_RIGHT -> Color(0xFFAF52DE)
        DiffStatus.CONFLICT -> FmColors.DangerRed
        DiffStatus.IDENTICAL -> FmColors.TextSecondary
    }
    val statusText = when (item.status) {
        DiffStatus.ONLY_LEFT -> "Only Left"
        DiffStatus.ONLY_RIGHT -> "Only Right"
        DiffStatus.NEWER_LEFT -> "Newer Left"
        DiffStatus.NEWER_RIGHT -> "Newer Right"
        DiffStatus.CONFLICT -> "Conflict"
        DiffStatus.IDENTICAL -> "Identical"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(FmColors.SurfaceCard)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.relativePath,
                color = FmColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = statusText,
                    color = badgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                val leftSize = item.leftEntry?.let { FileFormatters.formatFileSize(it.sizeBytes) } ?: "—"
                val rightSize = item.rightEntry?.let { FileFormatters.formatFileSize(it.sizeBytes) } ?: "—"
                Text(
                    text = "L: $leftSize  |  R: $rightSize",
                    color = FmColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        val actionBg = when (item.action) {
            SyncAction.COPY_L_TO_R -> FmColors.AccentBlue
            SyncAction.COPY_R_TO_L -> Color(0xFFAF52DE)
            SyncAction.DELETE_RIGHT -> FmColors.DangerRed
            SyncAction.SKIP -> FmColors.DialogCancelBg
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(actionBg)
                .clickable(onClick = onCycleAction)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = item.action.shortLabel,
                color = if (item.action == SyncAction.SKIP) FmColors.TextPrimary else Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

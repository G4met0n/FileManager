package com.meatproxy.filemanager.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.model.ClipboardAction
import com.meatproxy.filemanager.data.model.ClipboardState
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.model.SortBy
import com.meatproxy.filemanager.data.model.SortConfig
import com.meatproxy.filemanager.data.model.SortOrder
import com.meatproxy.filemanager.data.model.ViewMode
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.components.ActivePopup
import com.meatproxy.filemanager.ui.components.AnimatedPopupOverlay
import com.meatproxy.filemanager.ui.components.CategorySortContent
import com.meatproxy.filemanager.ui.components.EmptyFolderState
import com.meatproxy.filemanager.ui.components.FileListItem
import com.meatproxy.filemanager.ui.components.FmCardContainer
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.components.JustASecLoadingState
import com.meatproxy.filemanager.ui.components.LargePageTitle
import com.meatproxy.filemanager.ui.components.LazyFastScroller
import com.meatproxy.filemanager.ui.components.OverflowKebabContent
import com.meatproxy.filemanager.ui.components.TextInputModalDialog
import com.meatproxy.filemanager.ui.components.ToolbarCircleButton
import com.meatproxy.filemanager.ui.components.dragSelectContainer
import com.meatproxy.filemanager.ui.components.dragSelectItem
import com.meatproxy.filemanager.ui.components.rememberDragSelectState
import com.meatproxy.filemanager.ui.motion.FmMotion
import com.meatproxy.filemanager.ui.motion.InteractiveBackContainer
import com.meatproxy.filemanager.ui.motion.SharedTransitionKeys
import com.meatproxy.filemanager.ui.motion.fmSharedElement
import com.meatproxy.filemanager.ui.motion.rememberScrollCollapseFraction
import com.meatproxy.filemanager.ui.theme.FmColors
import java.io.File
import java.util.Locale

@Composable
fun MyPhoneScreen(
    rootPath: String,
    currentPath: String,
    items: List<FileItem>,
    isLoading: Boolean,
    sortConfig: SortConfig,
    selectedPaths: Set<String>,
    clipboard: ClipboardState?,
    onSelectSortBy: (SortBy) -> Unit,
    onSelectSortOrder: (SortOrder) -> Unit,
    onNavigateToFolder: (String) -> Unit,
    onNavigateUp: () -> Boolean,
    onOpenFile: (FileItem) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectPaths: (Collection<String>) -> Unit,
    onReplaceSelection: (Set<String>) -> Unit,
    onClearSelection: () -> Unit,
    onCreateFolder: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onCancelClipboard: () -> Unit,
    onExit: () -> Unit,
    onOpenRecentlyDeleted: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val listState = rememberLazyListState()
    val dragSelectState = rememberDragSelectState()
    var activePopup by remember { mutableStateOf(ActivePopup.NONE) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }

    val reducedMotion = FmMotion.isReducedMotion
    val collapseFractionProvider = rememberScrollCollapseFraction(listState)

    val sortedItems = remember(items, sortConfig.sortBy, sortConfig.sortOrder) {
        val dirs = items.filter { it.isDirectory }
        val files = items.filter { !it.isDirectory }
        val comparator: Comparator<FileItem> = when (sortConfig.sortBy) {
            SortBy.NAME -> compareBy { it.name.lowercase(Locale.US) }
            SortBy.SIZE -> compareBy { it.sizeBytes }
            SortBy.TIME_MODIFIED -> compareBy { it.lastModifiedMs }
            SortBy.TYPE -> compareBy<FileItem> { it.extension }.thenBy { it.name.lowercase(Locale.US) }
        }
        val effective = if (sortConfig.sortOrder == SortOrder.REVERSE) comparator.reversed() else comparator
        dirs.sortedWith(effective) + files.sortedWith(effective)
    }

    val breadcrumbs = remember(rootPath, currentPath) {
        buildBreadcrumbs(rootPath, currentPath)
    }

    val isSelectionMode = selectedPaths.isNotEmpty()
    val allVisiblePaths = remember(sortedItems) { sortedItems.map { it.path } }
    val allSelected = allVisiblePaths.isNotEmpty() && allVisiblePaths.all { it in selectedPaths }
    val selectionTitle = if (selectedPaths.size == 1) "1 item selected" else "${selectedPaths.size} items selected"
    val isAtRoot = currentPath == rootPath

    BackHandler(enabled = activePopup != ActivePopup.NONE || !isAtRoot) {
        if (activePopup != ActivePopup.NONE) {
            activePopup = ActivePopup.NONE
        } else if (!onNavigateUp()) {
            onExit()
        }
    }

    InteractiveBackContainer(
        enabled = isAtRoot && !isSelectionMode && activePopup == ActivePopup.NONE,
        onBack = onExit
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(FmColors.Background)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (isSelectionMode) {
                    com.meatproxy.filemanager.ui.components.HyperOsSelectionTopBar(
                        selectedCount = selectedPaths.size,
                        allSelected = allSelected,
                        collapseFraction = collapseFractionProvider,
                        onClearSelection = onClearSelection,
                        onToggleSelectAll = {
                            if (allSelected) onClearSelection() else onSelectPaths(allVisiblePaths)
                        }
                    )
                } else {
                    HyperOsTopBar(
                        title = "My phone",
                        collapseFraction = collapseFractionProvider,
                        alignCollapsedLeft = true,
                        showBack = true,
                        onBack = {
                            if (!onNavigateUp()) onExit()
                        },
                        actions = { bgAlpha ->
                            ToolbarCircleButton(
                                icon = Icons.Outlined.CreateNewFolder,
                                contentDescription = "Create folder",
                                bgAlpha = bgAlpha,
                                onClick = {
                                    activePopup = ActivePopup.NONE
                                    showCreateFolderDialog = true
                                }
                            )
                            ToolbarCircleButton(
                                icon = Icons.Rounded.Tune,
                                contentDescription = "Sort",
                                bgAlpha = bgAlpha,
                                onClick = {
                                    activePopup = if (activePopup == ActivePopup.VIEW_SORT) ActivePopup.NONE else ActivePopup.VIEW_SORT
                                }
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
                }

                if (clipboard != null) {
                    FmCardContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                        cornerRadius = 16.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val label = if (clipboard.action == ClipboardAction.COPY) "Copy" else "Move"
                            Text(
                                text = "$label ${clipboard.paths.size} item(s) here",
                                color = FmColors.TextPrimary,
                                fontSize = 14.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(FmColors.DialogCancelBg)
                                        .clickable(onClick = onCancelClipboard)
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Cancel", color = FmColors.TextPrimary, fontSize = 13.sp)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(FmColors.AccentBlueButton)
                                        .clickable(onClick = onPasteClipboard)
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Paste", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }

                if (isLoading && items.isEmpty()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LargePageTitle(
                            title = "My phone",
                            modifier = Modifier.fmSharedElement(SharedTransitionKeys.browseCollection("MY_PHONE"))
                        )
                        BreadcrumbBar(breadcrumbs = breadcrumbs, onNavigate = onNavigateToFolder)
                        JustASecLoadingState()
                    }
                } else {
                    AnimatedContent(
                        targetState = currentPath,
                        transitionSpec = {
                            val goingDeeper = targetState.length >= initialState.length
                            if (reducedMotion) {
                                fadeIn(FmMotion.fadeSpec(90, true)) togetherWith fadeOut(FmMotion.fadeSpec(90, true))
                            } else if (goingDeeper) {
                                (slideInHorizontally(
                                    initialOffsetX = { (it * 0.28f).toInt() },
                                    animationSpec = FmMotion.Springs.ScreenPushOffset
                                ) + fadeIn(FmMotion.fadeSpec(150, false))) togetherWith (slideOutHorizontally(
                                    targetOffsetX = { -(it * 0.14f).toInt() },
                                    animationSpec = FmMotion.Springs.ScreenPushOffset
                                ) + scaleOut(
                                    targetScale = 0.97f,
                                    animationSpec = FmMotion.Springs.ScreenPush
                                ) + fadeOut(FmMotion.fadeSpec(130, false)))
                            } else {
                                (slideInHorizontally(
                                    initialOffsetX = { -(it * 0.20f).toInt() },
                                    animationSpec = FmMotion.Springs.ScreenPushOffset
                                ) + scaleIn(
                                    initialScale = 0.97f,
                                    animationSpec = FmMotion.Springs.ScreenPush
                                ) + fadeIn(FmMotion.fadeSpec(150, false))) togetherWith (slideOutHorizontally(
                                    targetOffsetX = { (it * 0.28f).toInt() },
                                    animationSpec = FmMotion.Springs.ScreenPushOffset
                                ) + fadeOut(FmMotion.fadeSpec(130, false)))
                            }
                        },
                        label = "folder_drill_transition"
                    ) { _ ->
                        val placementSpec = FmMotion.offsetSpec(FmMotion.Springs.ListReorderOffset, reducedMotion)
                        val itemFadeSpec = FmMotion.fadeSpec(150, reducedMotion)

                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(bottom = 116.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .dragSelectContainer(
                                    state = dragSelectState,
                                    listState = listState,
                                    orderedPaths = allVisiblePaths,
                                    selectedPaths = selectedPaths,
                                    onReplaceSelection = onReplaceSelection
                                )
                        ) {
                            item(key = "large_title", contentType = "title") {
                                LargePageTitle(
                                    title = if (isSelectionMode) selectionTitle else "My phone",
                                    collapseFraction = collapseFractionProvider,
                                    modifier = if (!isSelectionMode) Modifier.fmSharedElement(SharedTransitionKeys.browseCollection("MY_PHONE")) else Modifier
                                )
                            }
                            item(key = "breadcrumbs", contentType = "breadcrumbs") {
                                BreadcrumbBar(breadcrumbs = breadcrumbs, onNavigate = onNavigateToFolder)
                            }

                            if (sortedItems.isEmpty()) {
                                item(key = "empty", contentType = "empty") {
                                    Box(
                                        modifier = Modifier
                                            .fillParentMaxHeight(0.65f)
                                            .fillMaxWidth()
                                    ) {
                                        EmptyFolderState(message = "Empty")
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    items = sortedItems,
                                    key = { _, it -> it.path },
                                    contentType = { _, it -> if (it.isDirectory) "dir" else "file" }
                                ) { _, item ->
                                    val sizeStr = item.formattedSize.ifEmpty { FileFormatters.formatFileSize(item.sizeBytes) }
                                    val meta = if (item.isDirectory) {
                                        "${FileFormatters.formatFolderDate(item.lastModifiedMs)} | ${FileFormatters.formatItemCount(item.childCount)}"
                                    } else {
                                        "${FileFormatters.formatFolderDate(item.lastModifiedMs)} | $sizeStr"
                                    }
                                    FileListItem(
                                        item = item,
                                        metaText = meta,
                                        isSelectionMode = isSelectionMode,
                                        isSelected = item.path in selectedPaths,
                                        onClick = {
                                            if (isSelectionMode) {
                                                onToggleSelect(item.path)
                                            } else if (item.isDirectory) {
                                                onNavigateToFolder(item.path)
                                            } else {
                                                onOpenFile(item)
                                            }
                                        },
                                        onLongClick = {},
                                        trailing = if (item.isDirectory) {
                                            {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                    contentDescription = null,
                                                    tint = FmColors.TextSecondary,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        } else null,
                                        modifier = Modifier
                                            .animateItem(
                                                fadeInSpec = itemFadeSpec,
                                                placementSpec = placementSpec,
                                                fadeOutSpec = itemFadeSpec
                                            )
                                            .dragSelectItem(dragSelectState, item.path)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            LazyFastScroller(
                listState = listState,
                sectionLabelForIndex = { idx ->
                    val itemIdx = (idx - 2).coerceIn(0, (sortedItems.size - 1).coerceAtLeast(0))
                    sortedItems.getOrNull(itemIdx)?.name?.firstOrNull()?.uppercaseChar()?.toString()
                }
            )

            AnimatedPopupOverlay(
                activePopup = activePopup,
                onDismiss = { activePopup = ActivePopup.NONE },
                viewSortWidth = 204.dp,
                viewSortContent = {
                    CategorySortContent(
                        config = sortConfig.copy(viewMode = ViewMode.LIST),
                        showViewMode = false,
                        onSelectViewMode = {},
                        onSelectSortBy = onSelectSortBy,
                        onSelectSortOrder = onSelectSortOrder,
                        onDismiss = { activePopup = ActivePopup.NONE }
                    )
                },
                kebabContent = {
                    OverflowKebabContent(
                        onRecentlyDeletedClick = onOpenRecentlyDeleted,
                        onSettingsClick = onOpenSettings,
                        onDismiss = { activePopup = ActivePopup.NONE }
                    )
                }
            )
        }
    }

    if (showCreateFolderDialog) {
        TextInputModalDialog(
            title = "Create folder",
            initialText = "New folder",
            confirmLabel = "OK",
            onDismiss = { showCreateFolderDialog = false },
            onConfirm = { name ->
                showCreateFolderDialog = false
                onCreateFolder(name)
            }
        )
    }
}

private data class BreadcrumbSegment(val label: String, val path: String)

private fun buildBreadcrumbs(rootPath: String, currentPath: String): List<BreadcrumbSegment> {
    val list = mutableListOf(BreadcrumbSegment("Internal storage", rootPath))
    val relative = currentPath.removePrefix(rootPath).trimStart(File.separatorChar)
    if (relative.isNotEmpty()) {
        var acc = rootPath
        for (part in relative.split(File.separatorChar)) {
            if (part.isBlank()) continue
            acc = "$acc${File.separator}$part"
            list.add(BreadcrumbSegment(part, acc))
        }
    }
    return list
}

@Composable
private fun BreadcrumbBar(
    breadcrumbs: List<BreadcrumbSegment>,
    onNavigate: (String) -> Unit
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(breadcrumbs.size) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        breadcrumbs.forEachIndexed { index, segment ->
            val isLast = index == breadcrumbs.lastIndex
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(if (isLast) FmColors.AmberBreadcrumbBg else FmColors.SurfaceCard)
                    .clickable(enabled = !isLast) { onNavigate(segment.path) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = segment.label,
                    color = if (isLast) FmColors.AmberBreadcrumbText else FmColors.TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = if (isLast) FontWeight.Medium else FontWeight.Normal
                )
            }
            if (!isLast || breadcrumbs.size == 1) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = FmColors.TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
        }
    }
}

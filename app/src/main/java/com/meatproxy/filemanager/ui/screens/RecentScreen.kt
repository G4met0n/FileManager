package com.meatproxy.filemanager.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.model.FileGroup
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.model.RecentGroupBy
import com.meatproxy.filemanager.data.model.ViewMode
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.components.ActivePopup
import com.meatproxy.filemanager.ui.components.AnimatedPopupOverlay
import com.meatproxy.filemanager.ui.components.DragSelectState
import com.meatproxy.filemanager.ui.components.EmptyFolderState
import com.meatproxy.filemanager.ui.components.FileGridItem
import com.meatproxy.filemanager.ui.components.FileListItem
import com.meatproxy.filemanager.ui.components.GroupHeaderRow
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.components.JustASecLoadingState
import com.meatproxy.filemanager.ui.components.LargePageTitle
import com.meatproxy.filemanager.ui.components.LazyFastScroller
import com.meatproxy.filemanager.ui.components.OverflowKebabContent
import com.meatproxy.filemanager.ui.components.RecentViewSortContent
import com.meatproxy.filemanager.ui.components.StoragePermissionBanner
import com.meatproxy.filemanager.ui.components.ToolbarCircleButton
import com.meatproxy.filemanager.ui.components.dragSelectContainer
import com.meatproxy.filemanager.ui.components.dragSelectItem
import com.meatproxy.filemanager.ui.motion.FmMotion
import com.meatproxy.filemanager.ui.motion.rememberScrollCollapseFraction
import com.meatproxy.filemanager.ui.motion.rememberStaggeredRevealState
import com.meatproxy.filemanager.ui.motion.staggeredReveal
import com.meatproxy.filemanager.ui.theme.FmColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentScreen(
    groups: List<FileGroup>,
    viewMode: ViewMode,
    groupBy: RecentGroupBy,
    isLoading: Boolean,
    isRefreshing: Boolean,
    hasPermission: Boolean,
    selectedPaths: Set<String>,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onSelectViewMode: (ViewMode) -> Unit,
    onSelectGroupBy: (RecentGroupBy) -> Unit,
    onOpenFile: (FileItem) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectPaths: (Collection<String>) -> Unit,
    onDeselectPaths: (Collection<String>) -> Unit,
    onReplaceSelection: (Set<String>) -> Unit,
    onClearSelection: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenRecentlyDeleted: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val listState = rememberLazyListState()
    val pullState = rememberPullToRefreshState()
    val dragSelectState = com.meatproxy.filemanager.ui.components.rememberDragSelectState()
    var activePopup by remember { mutableStateOf(ActivePopup.NONE) }
    val collapsedGroups = remember { mutableStateMapOf<String, Boolean>() }

    val reducedMotion = FmMotion.isReducedMotion
    val collapseFractionProvider = rememberScrollCollapseFraction(listState)
    val revealState = rememberStaggeredRevealState(
        listState = listState,
        datasetKey = Pair(viewMode, groupBy)
    )

    val isSelectionMode = selectedPaths.isNotEmpty()
    val isSourceMode = groupBy == RecentGroupBy.FILE_SOURCE
    val allVisiblePaths = remember(groups, isSelectionMode) {
        if (isSelectionMode) groups.flatMap { g -> g.items.map { it.path } } else emptyList()
    }
    val allSelected = isSelectionMode && allVisiblePaths.isNotEmpty() && allVisiblePaths.all { it in selectedPaths }
    val selectionTitle = if (selectedPaths.size == 1) "1 item selected" else "${selectedPaths.size} items selected"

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
                    title = "Recent",
                    collapseFraction = collapseFractionProvider,
                    actions = { bgAlpha ->
                        ToolbarCircleButton(
                            icon = Icons.Rounded.Tune,
                            contentDescription = "View and sort",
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

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = onRefresh,
                state = pullState,
                modifier = Modifier.fillMaxSize()
            ) {
                if (isLoading && groups.isEmpty()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LargePageTitle(title = "Recent")
                        JustASecLoadingState()
                    }
                } else {
                    AnimatedContent(
                        targetState = viewMode,
                        transitionSpec = {
                            if (reducedMotion) {
                                fadeIn(FmMotion.fadeSpec(90, true)) togetherWith fadeOut(FmMotion.fadeSpec(90, true))
                            } else {
                                (fadeIn(FmMotion.fadeSpec(170, false)) + scaleIn(
                                    initialScale = 0.96f,
                                    animationSpec = FmMotion.Springs.ContainerMorph
                                )) togetherWith (fadeOut(FmMotion.fadeSpec(130, false)) + scaleOut(
                                    targetScale = 0.97f,
                                    animationSpec = FmMotion.Springs.SnappyControl
                                ))
                            }
                        },
                        label = "recent_view_mode"
                    ) { activeViewMode ->
                        val placementSpec = FmMotion.offsetSpec(FmMotion.Springs.ListReorderOffset, reducedMotion)
                        val itemFadeSpec = FmMotion.fadeSpec(160, reducedMotion)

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
                                    onReplaceSelection = onReplaceSelection,
                                    orderedPathsProvider = { groups.flatMap { g -> g.items.map { it.path } } }
                                )
                        ) {
                            item(key = "large_title", contentType = "title") {
                                LargePageTitle(
                                    title = if (isSelectionMode) selectionTitle else "Recent",
                                    collapseFraction = collapseFractionProvider
                                )
                            }

                            if (!hasPermission) {
                                item(key = "perm_banner", contentType = "banner") {
                                    StoragePermissionBanner(onGrantClick = onRequestPermission)
                                }
                            }

                            if (pullState.distanceFraction > 0.2f && !isRefreshing) {
                                item(key = "pull_hint", contentType = "hint") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (pullState.distanceFraction >= 1f) "Release to refresh" else "Pull to refresh",
                                            color = FmColors.TextSecondary,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }

                            if (groups.isEmpty()) {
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
                                var revealSlotCounter = 0
                                groups.forEachIndexed { groupIndex, group ->
                                    val isExpanded = isSourceMode || collapsedGroups[group.id] != true
                                    val isAllGroupSelected = isSelectionMode &&
                                        group.items.isNotEmpty() &&
                                        group.items.all { it.path in selectedPaths }

                                    item(key = "hdr_${group.id}", contentType = "header") {
                                        GroupHeaderRow(
                                            title = group.title,
                                            subtitle = group.subtitle,
                                            itemCount = group.totalCount,
                                            isSourceMode = isSourceMode,
                                            isExpanded = isExpanded,
                                            showTopDivider = groupIndex > 0,
                                            isSelectionMode = isSelectionMode,
                                            isAllGroupSelected = isAllGroupSelected,
                                            onToggleGroupSelectAll = {
                                                val groupPaths = group.items.map { it.path }
                                                if (isAllGroupSelected) onDeselectPaths(groupPaths)
                                                else onSelectPaths(groupPaths)
                                            },
                                            onClick = {
                                                if (isSourceMode && !group.sourcePath.isNullOrBlank()) {
                                                    onOpenFolder(group.sourcePath)
                                                } else {
                                                    collapsedGroups[group.id] = isExpanded
                                                }
                                            },
                                            modifier = Modifier.animateItem(
                                                fadeInSpec = itemFadeSpec,
                                                placementSpec = placementSpec,
                                                fadeOutSpec = itemFadeSpec
                                            )
                                        )
                                    }

                                    if (isExpanded) {
                                        if (activeViewMode == ViewMode.GRID) {
                                            val chunked = group.items.chunked(4)
                                            val baseSlot = revealSlotCounter
                                            revealSlotCounter += chunked.size
                                            itemsIndexed(
                                                items = chunked,
                                                key = { _, row -> "grid_${group.id}_${row.first().path}" },
                                                contentType = { _, _ -> "grid_row" }
                                            ) { rowIdx, rowItems ->
                                                FourColumnGridRow(
                                                    rowItems = rowItems,
                                                    useTimeAndSizeMeta = isSourceMode,
                                                    isSelectionMode = isSelectionMode,
                                                    selectedPaths = selectedPaths,
                                                    onItemClick = { item ->
                                                        if (isSelectionMode) onToggleSelect(item.path)
                                                        else onOpenFile(item)
                                                    },
                                                    onItemLongClick = {},
                                                    dragSelectState = dragSelectState,
                                                    modifier = Modifier
                                                        .animateItem(
                                                            fadeInSpec = itemFadeSpec,
                                                            placementSpec = placementSpec,
                                                            fadeOutSpec = itemFadeSpec
                                                        )
                                                        .staggeredReveal(baseSlot + rowIdx, revealState)
                                                )
                                            }
                                        } else {
                                            val baseSlot = revealSlotCounter
                                            revealSlotCounter += group.items.size
                                            itemsIndexed(
                                                items = group.items,
                                                key = { _, item -> "list_${group.id}_${item.path}" },
                                                contentType = { _, _ -> "list_row" }
                                            ) { rowIdx, item ->
                                                val sizeStr = item.formattedSize.ifEmpty { FileFormatters.formatFileSize(item.sizeBytes) }
                                                val meta = if (isSourceMode) {
                                                    "${FileFormatters.formatItemTimeOrDate(item.lastModifiedMs)} | $sizeStr"
                                                } else {
                                                    "$sizeStr | ${item.sourceName}"
                                                }
                                                FileListItem(
                                                    item = item,
                                                    metaText = meta,
                                                    isSelectionMode = isSelectionMode,
                                                    isSelected = item.path in selectedPaths,
                                                    onClick = {
                                                        if (isSelectionMode) onToggleSelect(item.path)
                                                        else onOpenFile(item)
                                                    },
                                                    onLongClick = {},
                                                    modifier = Modifier
                                                        .animateItem(
                                                            fadeInSpec = itemFadeSpec,
                                                            placementSpec = placementSpec,
                                                            fadeOutSpec = itemFadeSpec
                                                        )
                                                        .staggeredReveal(baseSlot + rowIdx, revealState)
                                                        .dragSelectItem(dragSelectState, item.path)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        LazyFastScroller(
            listState = listState,
            sectionLabelForIndex = { idx ->
                var cursor = 1 + (if (!hasPermission) 1 else 0)
                var found: String? = groups.firstOrNull()?.title
                for (g in groups) {
                    val isExp = isSourceMode || collapsedGroups[g.id] != true
                    val rows = if (!isExp) 0 else if (viewMode == ViewMode.GRID) (g.items.size + 3) / 4 else g.items.size
                    val end = cursor + 1 + rows
                    if (idx < end) {
                        found = g.title
                        break
                    }
                    cursor = end
                }
                found
            }
        )

        AnimatedPopupOverlay(
            activePopup = activePopup,
            onDismiss = { activePopup = ActivePopup.NONE },
            viewSortWidth = 196.dp,
            viewSortContent = {
                RecentViewSortContent(
                    viewMode = viewMode,
                    groupBy = groupBy,
                    onSelectViewMode = onSelectViewMode,
                    onSelectGroupBy = onSelectGroupBy,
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

/**
 * Single lazy 4-column row used across Recent, Categories, Downloads, Favorites, and Sources.
 */
@Composable
fun FourColumnGridRow(
    rowItems: List<FileItem>,
    useTimeAndSizeMeta: Boolean,
    isSelectionMode: Boolean,
    selectedPaths: Set<String>,
    onItemClick: (FileItem) -> Unit,
    onItemLongClick: (FileItem) -> Unit,
    dragSelectState: DragSelectState? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        rowItems.forEach { item ->
            val sizeStr = item.formattedSize.ifEmpty { FileFormatters.formatFileSize(item.sizeBytes) }
            val (m1, m2) = if (useTimeAndSizeMeta) {
                FileFormatters.formatItemTimeOrDate(item.lastModifiedMs) to sizeStr
            } else {
                sizeStr to item.sourceName
            }
            FileGridItem(
                item = item,
                metaLine1 = m1,
                metaLine2 = m2,
                isSelectionMode = isSelectionMode,
                isSelected = item.path in selectedPaths,
                onClick = { onItemClick(item) },
                onLongClick = { onItemLongClick(item) },
                modifier = Modifier
                    .weight(1f)
                    .dragSelectItem(dragSelectState, item.path)
            )
        }
        repeat(4 - rowItems.size) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

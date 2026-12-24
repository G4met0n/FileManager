package com.meatproxy.filemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.components.ActivePopup
import com.meatproxy.filemanager.ui.components.AnimatedPopupOverlay
import com.meatproxy.filemanager.ui.components.EmptyFolderState
import com.meatproxy.filemanager.ui.components.GroupHeaderRow
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.components.JustASecLoadingState
import com.meatproxy.filemanager.ui.components.LazyFastScroller
import com.meatproxy.filemanager.ui.components.OverflowKebabContent
import com.meatproxy.filemanager.ui.components.ToolbarCircleButton
import com.meatproxy.filemanager.ui.components.dragSelectContainer
import com.meatproxy.filemanager.ui.components.rememberDragSelectState
import com.meatproxy.filemanager.ui.theme.FmColors

@Composable
fun SourceScreen(
    sourceTitle: String,
    files: List<FileItem>,
    isLoading: Boolean,
    selectedPaths: Set<String>,
    onOpenFile: (FileItem) -> Unit,
    onToggleSelect: (String) -> Unit,
    onSelectPaths: (Collection<String>) -> Unit,
    onDeselectPaths: (Collection<String>) -> Unit,
    onReplaceSelection: (Set<String>) -> Unit,
    onClearSelection: () -> Unit,
    onBack: () -> Unit,
    onOpenRecentlyDeleted: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val listState = rememberLazyListState()
    val dragSelectState = rememberDragSelectState()
    var activePopup by remember { mutableStateOf(ActivePopup.NONE) }
    val collapsedGroups = remember { mutableStateMapOf<String, Boolean>() }
    val groups = remember(files) { FileFormatters.groupByDate(files, reverse = true) }
    val isSelectionMode = selectedPaths.isNotEmpty()
    val allVisiblePaths = remember(groups) { groups.flatMap { g -> g.items.map { it.path } } }
    val allSelected = allVisiblePaths.isNotEmpty() && allVisiblePaths.all { it in selectedPaths }

    val reducedMotion = com.meatproxy.filemanager.ui.motion.FmMotion.isReducedMotion
    val placementSpec = com.meatproxy.filemanager.ui.motion.FmMotion.offsetSpec(
        com.meatproxy.filemanager.ui.motion.FmMotion.Springs.ListReorderOffset,
        reducedMotion
    )
    val itemFadeSpec = com.meatproxy.filemanager.ui.motion.FmMotion.fadeSpec(160, reducedMotion)

    com.meatproxy.filemanager.ui.motion.InteractiveBackContainer(
        enabled = !isSelectionMode && activePopup == ActivePopup.NONE,
        onBack = onBack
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
                    collapseFraction = { 1f },
                    onClearSelection = onClearSelection,
                    onToggleSelectAll = {
                        if (allSelected) onClearSelection() else onSelectPaths(allVisiblePaths)
                    }
                )
            } else {
                HyperOsTopBar(
                    title = sourceTitle,
                    collapseFraction = { 1f },
                    showBack = true,
                    onBack = onBack,
                    actions = { bgAlpha ->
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

            when {
                isLoading && files.isEmpty() -> JustASecLoadingState()
                groups.isEmpty() -> EmptyFolderState(message = "Empty")
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(top = 4.dp, bottom = 116.dp),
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
                        groups.forEachIndexed { groupIndex, group ->
                            val isExpanded = collapsedGroups[group.id] != true
                            val groupPaths = group.items.map { it.path }
                            val isAllGroupSelected = groupPaths.isNotEmpty() && groupPaths.all { it in selectedPaths }
                            item(key = "hdr_${group.id}", contentType = "header") {
                                GroupHeaderRow(
                                    title = group.title,
                                    itemCount = group.totalCount,
                                    isExpanded = isExpanded,
                                    showTopDivider = groupIndex > 0,
                                    isSelectionMode = isSelectionMode,
                                    isAllGroupSelected = isAllGroupSelected,
                                    onToggleGroupSelectAll = {
                                        if (isAllGroupSelected) onDeselectPaths(groupPaths)
                                        else onSelectPaths(groupPaths)
                                    },
                                    onClick = { collapsedGroups[group.id] = isExpanded },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = itemFadeSpec,
                                        placementSpec = placementSpec,
                                        fadeOutSpec = itemFadeSpec
                                    )
                                )
                            }
                            if (isExpanded) {
                                val chunked = group.items.chunked(4)
                                items(
                                    items = chunked,
                                    key = { row -> "src_${group.id}_${row.first().path}" },
                                    contentType = { "grid_row" }
                                ) { rowItems ->
                                    FourColumnGridRow(
                                        rowItems = rowItems,
                                        useTimeAndSizeMeta = false,
                                        isSelectionMode = isSelectionMode,
                                        selectedPaths = selectedPaths,
                                        onItemClick = { item ->
                                            if (isSelectionMode) onToggleSelect(item.path)
                                            else onOpenFile(item)
                                        },
                                        onItemLongClick = {},
                                        dragSelectState = dragSelectState,
                                        modifier = Modifier.animateItem(
                                            fadeInSpec = itemFadeSpec,
                                            placementSpec = placementSpec,
                                            fadeOutSpec = itemFadeSpec
                                        )
                                    )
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
                var cursor = 0
                var found: String? = groups.firstOrNull()?.title
                for (g in groups) {
                    val isExp = collapsedGroups[g.id] != true
                    val rows = if (!isExp) 0 else (g.items.size + 3) / 4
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
}

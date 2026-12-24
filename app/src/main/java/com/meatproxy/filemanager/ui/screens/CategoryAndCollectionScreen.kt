package com.meatproxy.filemanager.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import com.meatproxy.filemanager.data.model.ArchiveFilter
import com.meatproxy.filemanager.data.model.DocFilter
import com.meatproxy.filemanager.data.model.FileCategory
import com.meatproxy.filemanager.data.model.FileGroup
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.model.MusicFilter
import com.meatproxy.filemanager.data.model.SortBy
import com.meatproxy.filemanager.data.model.SortConfig
import com.meatproxy.filemanager.data.model.SortOrder
import com.meatproxy.filemanager.data.model.ViewMode
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.components.ActivePopup
import com.meatproxy.filemanager.ui.components.AnimatedPopupOverlay
import com.meatproxy.filemanager.ui.components.CategorySortContent
import com.meatproxy.filemanager.ui.components.DragSelectState
import com.meatproxy.filemanager.ui.components.EmptyFolderState
import com.meatproxy.filemanager.ui.components.FileListItem
import com.meatproxy.filemanager.ui.components.GroupHeaderRow
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.components.JustASecLoadingState
import com.meatproxy.filemanager.ui.components.LargePageTitle
import com.meatproxy.filemanager.ui.components.LazyFastScroller
import com.meatproxy.filemanager.ui.components.MediaSquareTile
import com.meatproxy.filemanager.ui.components.OverflowKebabContent
import com.meatproxy.filemanager.ui.components.ToolbarCircleButton
import com.meatproxy.filemanager.ui.components.dragSelectContainer
import com.meatproxy.filemanager.ui.components.dragSelectItem
import com.meatproxy.filemanager.ui.components.rememberDragSelectState
import com.meatproxy.filemanager.ui.motion.FmMotion
import com.meatproxy.filemanager.ui.motion.InteractiveBackContainer
import com.meatproxy.filemanager.ui.motion.SharedTransitionKeys
import com.meatproxy.filemanager.ui.motion.fmSharedElement
import com.meatproxy.filemanager.ui.motion.rememberScrollCollapseFraction
import com.meatproxy.filemanager.ui.motion.rememberStaggeredRevealState
import com.meatproxy.filemanager.ui.motion.staggeredReveal
import com.meatproxy.filemanager.ui.theme.FmColors

enum class CollectionMode {
    DOCS,
    IMAGES,
    VIDEOS,
    MUSIC,
    ARCHIVES,
    APKS,
    DOWNLOADS,
    FAVORITES
}

fun FileCategory.toCollectionMode(): CollectionMode = when (this) {
    FileCategory.DOCS -> CollectionMode.DOCS
    FileCategory.IMAGES -> CollectionMode.IMAGES
    FileCategory.VIDEOS -> CollectionMode.VIDEOS
    FileCategory.MUSIC -> CollectionMode.MUSIC
    FileCategory.ARCHIVES -> CollectionMode.ARCHIVES
    FileCategory.APKS -> CollectionMode.APKS
}

@Composable
fun CategoryAndCollectionScreen(
    mode: CollectionMode,
    files: List<FileItem>,
    isLoading: Boolean,
    sortConfig: SortConfig,
    docFilter: DocFilter,
    musicFilter: MusicFilter,
    archiveFilter: ArchiveFilter,
    selectedPaths: Set<String>,
    onSelectDocFilter: (DocFilter) -> Unit,
    onSelectMusicFilter: (MusicFilter) -> Unit,
    onSelectArchiveFilter: (ArchiveFilter) -> Unit,
    onSelectViewMode: (ViewMode) -> Unit,
    onSelectSortBy: (SortBy) -> Unit,
    onSelectSortOrder: (SortOrder) -> Unit,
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
    val title = when (mode) {
        CollectionMode.DOCS -> "Docs"
        CollectionMode.IMAGES -> "Images"
        CollectionMode.VIDEOS -> "Videos"
        CollectionMode.MUSIC -> "Music"
        CollectionMode.ARCHIVES -> "Archives"
        CollectionMode.APKS -> "APKs"
        CollectionMode.DOWNLOADS -> "Downloads"
        CollectionMode.FAVORITES -> "Favorites"
    }

    val sharedTitleKey = when (mode) {
        CollectionMode.DOWNLOADS -> SharedTransitionKeys.browseCollection("DOWNLOADS")
        CollectionMode.FAVORITES -> SharedTransitionKeys.browseCollection("FAVORITES")
        else -> SharedTransitionKeys.browseCategory(mode.name)
    }

    val filteredFiles = remember(files, mode, docFilter, musicFilter, archiveFilter) {
        when (mode) {
            CollectionMode.DOCS -> files.filter { FileFormatters.matchesDocFilter(it, docFilter) }
            CollectionMode.MUSIC -> files.filter { FileFormatters.matchesMusicFilter(it, musicFilter) }
            CollectionMode.ARCHIVES -> files.filter { FileFormatters.matchesArchiveFilter(it, archiveFilter) }
            else -> files
        }
    }

    val groups: List<FileGroup> = remember(filteredFiles, sortConfig.sortBy, sortConfig.sortOrder) {
        FileFormatters.groupAndSort(
            items = filteredFiles,
            sortBy = sortConfig.sortBy,
            sortOrder = sortConfig.sortOrder
        )
    }

    val listState = rememberLazyListState()
    val dragSelectState = rememberDragSelectState()
    var activePopup by remember { mutableStateOf(ActivePopup.NONE) }
    val collapsedGroups = remember { mutableStateMapOf<String, Boolean>() }

    val reducedMotion = FmMotion.isReducedMotion
    val collapseFractionProvider = rememberScrollCollapseFraction(listState)
    val revealState = rememberStaggeredRevealState(
        listState = listState,
        datasetKey = Triple(mode, sortConfig.viewMode, sortConfig.sortBy)
    )

    val isSelectionMode = selectedPaths.isNotEmpty()
    val allVisiblePaths = remember(groups) { groups.flatMap { g -> g.items.map { it.path } } }
    val allSelected = allVisiblePaths.isNotEmpty() && allVisiblePaths.all { it in selectedPaths }
    val selectionTitle = if (selectedPaths.size == 1) "1 item selected" else "${selectedPaths.size} items selected"
    val isPureMediaGrid = (mode == CollectionMode.IMAGES || mode == CollectionMode.VIDEOS) &&
        sortConfig.viewMode == ViewMode.GRID

    InteractiveBackContainer(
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
                        collapseFraction = collapseFractionProvider,
                        onClearSelection = onClearSelection,
                        onToggleSelectAll = {
                            if (allSelected) onClearSelection() else onSelectPaths(allVisiblePaths)
                        }
                    )
                } else {
                    HyperOsTopBar(
                        title = title,
                        collapseFraction = collapseFractionProvider,
                        showBack = true,
                        onBack = onBack,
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

                if (isLoading && files.isEmpty()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        LargePageTitle(
                            title = title,
                            modifier = Modifier.fmSharedElement(sharedTitleKey)
                        )
                        JustASecLoadingState()
                    }
                } else {
                    AnimatedContent(
                        targetState = sortConfig.viewMode,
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
                        label = "category_view_mode"
                    ) { activeViewMode ->
                        val activePureMediaGrid = (mode == CollectionMode.IMAGES || mode == CollectionMode.VIDEOS) &&
                            activeViewMode == ViewMode.GRID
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
                                    onReplaceSelection = onReplaceSelection
                                )
                        ) {
                            item(key = "large_title", contentType = "title") {
                                LargePageTitle(
                                    title = if (isSelectionMode) selectionTitle else title,
                                    collapseFraction = collapseFractionProvider,
                                    modifier = if (!isSelectionMode) Modifier.fmSharedElement(sharedTitleKey) else Modifier
                                )
                            }

                            when (mode) {
                                CollectionMode.DOCS -> {
                                    item(key = "doc_chips", contentType = "chips") {
                                        FilterChipRow(
                                            labels = DocFilter.entries.map { it.label },
                                            selectedIndex = DocFilter.entries.indexOf(docFilter),
                                            onSelect = { onSelectDocFilter(DocFilter.entries[it]) }
                                        )
                                    }
                                }
                                CollectionMode.MUSIC -> {
                                    item(key = "music_chips", contentType = "chips") {
                                        FilterChipRow(
                                            labels = MusicFilter.entries.map { it.label },
                                            selectedIndex = MusicFilter.entries.indexOf(musicFilter),
                                            onSelect = { onSelectMusicFilter(MusicFilter.entries[it]) }
                                        )
                                    }
                                }
                                CollectionMode.ARCHIVES -> {
                                    item(key = "archive_chips", contentType = "chips") {
                                        FilterChipRow(
                                            labels = ArchiveFilter.entries.map { it.label },
                                            selectedIndex = ArchiveFilter.entries.indexOf(archiveFilter),
                                            onSelect = { onSelectArchiveFilter(ArchiveFilter.entries[it]) }
                                        )
                                    }
                                }
                                else -> Unit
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
                                        when {
                                            activePureMediaGrid -> {
                                                val chunked = group.items.chunked(4)
                                                val baseSlot = revealSlotCounter
                                                revealSlotCounter += chunked.size
                                                itemsIndexed(
                                                    items = chunked,
                                                    key = { _, row -> "media_${group.id}_${row.first().path}" },
                                                    contentType = { _, _ -> "media_row" }
                                                ) { rowIdx, rowItems ->
                                                    PureMediaFourColumnRow(
                                                        rowItems = rowItems,
                                                        showDuration = mode == CollectionMode.VIDEOS,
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
                                            }
                                            activeViewMode == ViewMode.GRID -> {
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
                                                        useTimeAndSizeMeta = true,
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
                                            }
                                            else -> {
                                                val baseSlot = revealSlotCounter
                                                revealSlotCounter += group.items.size
                                                itemsIndexed(
                                                    items = group.items,
                                                    key = { _, item -> "list_${group.id}_${item.path}" },
                                                    contentType = { _, _ -> "list_row" }
                                                ) { rowIdx, item ->
                                                    val sizeStr = item.formattedSize.ifEmpty { FileFormatters.formatFileSize(item.sizeBytes) }
                                                    val meta = "${FileFormatters.formatItemTimeOrDate(item.lastModifiedMs)} | $sizeStr"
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
                    val hasChips = mode in setOf(CollectionMode.DOCS, CollectionMode.MUSIC, CollectionMode.ARCHIVES)
                    var cursor = 1 + (if (hasChips) 1 else 0)
                    var found: String? = groups.firstOrNull()?.title
                    for (g in groups) {
                        val isExp = collapsedGroups[g.id] != true
                        val rows = if (!isExp) 0 else if (isPureMediaGrid || sortConfig.viewMode == ViewMode.GRID) (g.items.size + 3) / 4 else g.items.size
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
                viewSortWidth = 204.dp,
                viewSortContent = {
                    CategorySortContent(
                        config = sortConfig,
                        onSelectViewMode = onSelectViewMode,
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
}

@Composable
private fun FilterChipRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (selected) FmColors.AmberActive else FmColors.UnselectedChipBg)
                    .clickable { onSelect(index) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (selected) Color.White else FmColors.TextUnselectedChip,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun PureMediaFourColumnRow(
    rowItems: List<FileItem>,
    showDuration: Boolean,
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
            .padding(horizontal = 16.dp, vertical = 1.5.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        rowItems.forEach { item ->
            MediaSquareTile(
                item = item,
                showDuration = showDuration,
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

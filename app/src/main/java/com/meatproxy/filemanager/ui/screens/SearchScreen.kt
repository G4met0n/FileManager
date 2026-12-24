package com.meatproxy.filemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.model.FileCategory
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.model.SourceFolder
import com.meatproxy.filemanager.data.tools.ContentSearchMatch
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.components.EmptyFolderState
import com.meatproxy.filemanager.ui.components.FileListItem
import com.meatproxy.filemanager.ui.components.FmGlassSurface
import com.meatproxy.filemanager.ui.components.JustASecLoadingState
import com.meatproxy.filemanager.ui.motion.InteractiveBackContainer
import com.meatproxy.filemanager.ui.motion.SharedTransitionKeys
import com.meatproxy.filemanager.ui.motion.fmSharedBounds
import com.meatproxy.filemanager.ui.theme.FmColors
import com.meatproxy.filemanager.ui.theme.GlassRole

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    query: String,
    selectedCategory: FileCategory?,
    selectedSource: SourceFolder?,
    foldersOnly: Boolean,
    insideFiles: Boolean,
    useRegex: Boolean,
    regexError: String?,
    sources: List<SourceFolder>,
    results: List<FileItem>,
    contentResults: List<ContentSearchMatch>,
    isSearching: Boolean,
    selectedPaths: Set<String>,
    onQueryChange: (String) -> Unit,
    onToggleInsideFiles: (Boolean) -> Unit,
    onToggleRegex: (Boolean) -> Unit,
    onSelectCategory: (FileCategory?) -> Unit,
    onSelectFoldersOnly: () -> Unit,
    onSelectSource: (SourceFolder?) -> Unit,
    onClearFilter: () -> Unit,
    onOpenFile: (FileItem) -> Unit,
    onOpenContentMatch: (ContentSearchMatch) -> Unit,
    onToggleSelect: (String) -> Unit,
    onBack: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    val hasActiveFilter = !insideFiles && (selectedCategory != null || selectedSource != null || foldersOnly)
    val isShowingResults = query.isNotBlank() || hasActiveFilter
    val isSelectionMode = selectedPaths.isNotEmpty()

    InteractiveBackContainer(
        onBack = {
            keyboard?.hide()
            onBack()
        }
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top search bar row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FmGlassSurface(
                shape = CircleShape,
                role = GlassRole.FLOATING_CHROME,
                containerColorOverride = FmColors.ToolbarButtonBg,
                shadowElevation = 0.dp,
                modifier = Modifier.size(42.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable {
                            keyboard?.hide()
                            onBack()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = FmColors.TextPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            FmGlassSurface(
                shape = RoundedCornerShape(22.dp),
                role = GlassRole.FLOATING_CHROME,
                containerColorOverride = FmColors.SearchFieldBg,
                shadowElevation = 0.dp,
                reactiveSheen = true,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .fmSharedBounds(SharedTransitionKeys.SEARCH_CONTAINER)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = FmColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = if (insideFiles) "Search inside text, code & PDFs" else "Search files",
                                color = FmColors.TextSecondary,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = FmColors.TextPrimary,
                                fontSize = 16.sp
                            ),
                            cursorBrush = SolidColor(FmColors.AccentBlue),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = FmColors.TextSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { onQueryChange("") }
                        )
                    }
                }
            }
        }

        // Mode toggles: Filename | Inside files | Regex (.*)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SearchModeTogglePill(
                label = "Filename",
                selected = !insideFiles,
                onClick = { onToggleInsideFiles(false) }
            )
            SearchModeTogglePill(
                label = "Inside files",
                selected = insideFiles,
                onClick = { onToggleInsideFiles(true) }
            )
            Spacer(modifier = Modifier.weight(1f))
            SearchModeTogglePill(
                label = "Regex .*",
                selected = useRegex,
                onClick = { onToggleRegex(!useRegex) }
            )
        }

        if (regexError != null) {
            Text(
                text = regexError,
                color = FmColors.DangerRed,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp)
            )
        }

        if (hasActiveFilter) {
            val activeLabel = when {
                selectedCategory != null -> selectedCategory.title
                selectedSource != null -> selectedSource.displayName
                foldersOnly -> "Folders"
                else -> ""
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(FmColors.AmberBreadcrumbBg)
                        .clickable(onClick = onClearFilter)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = activeLabel, color = FmColors.AmberBreadcrumbText, fontSize = 13.sp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear filter",
                        tint = FmColors.AmberBreadcrumbText,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        if (!isShowingResults) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Text(
                        text = "Search by category",
                        color = FmColors.TextSectionHeader,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(bottom = 14.dp)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FileCategory.entries.forEach { category ->
                            SearchPillChip(
                                label = category.title,
                                onClick = {
                                    keyboard?.hide()
                                    onToggleInsideFiles(false)
                                    onSelectCategory(category)
                                }
                            )
                        }
                        SearchPillChip(
                            label = "Folders",
                            onClick = {
                                keyboard?.hide()
                                onToggleInsideFiles(false)
                                onSelectFoldersOnly()
                            }
                        )
                    }
                }

                if (sources.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(28.dp))
                        Text(
                            text = "Apps & folders",
                            color = FmColors.TextSectionHeader,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(bottom = 14.dp)
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            sources.forEach { source ->
                                SearchPillChip(
                                    label = source.displayName,
                                    onClick = {
                                        keyboard?.hide()
                                        onToggleInsideFiles(false)
                                        onSelectSource(source)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        } else if (insideFiles) {
            when {
                isSearching && contentResults.isEmpty() -> JustASecLoadingState()
                contentResults.isEmpty() -> EmptyFolderState(message = "No content matches found")
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(contentResults, key = { it.id }) { match ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(FmColors.SurfaceCard)
                                    .clickable {
                                        keyboard?.hide()
                                        onOpenContentMatch(match)
                                    }
                                    .padding(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = match.fileName,
                                        color = FmColors.TextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(FmColors.AmberBreadcrumbBg)
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Text(
                                            text = if (match.isPdf) "PDF" else "Line ${match.lineNumber}",
                                            color = FmColors.AmberBreadcrumbText,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = match.snippet,
                                    color = FmColors.TextSecondary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        } else {
            when {
                isSearching -> JustASecLoadingState()
                results.isEmpty() -> EmptyFolderState(message = "No matching files")
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 84.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(results, key = { it.path }) { item ->
                            val sizeStr = item.formattedSize.ifEmpty { FileFormatters.formatFileSize(item.sizeBytes) }
                            val meta = if (item.isDirectory) {
                                "${FileFormatters.formatFolderDate(item.lastModifiedMs)} | ${FileFormatters.formatItemCount(item.childCount)}"
                            } else {
                                "${FileFormatters.formatItemTimeOrDate(item.lastModifiedMs)} | $sizeStr | ${item.sourceName}"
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
                                onLongClick = { onToggleSelect(item.path) }
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun SearchModeTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) FmColors.AccentBlue else FmColors.SurfaceCard)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else FmColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
        )
    }
}

@Composable
private fun SearchPillChip(
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(19.dp))
            .background(FmColors.SurfaceCard)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = FmColors.TextPrimary,
            fontSize = 14.sp
        )
    }
}

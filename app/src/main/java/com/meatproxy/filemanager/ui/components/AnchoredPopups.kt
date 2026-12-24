package com.meatproxy.filemanager.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.model.RecentGroupBy
import com.meatproxy.filemanager.data.model.SortBy
import com.meatproxy.filemanager.data.model.SortConfig
import com.meatproxy.filemanager.data.model.SortOrder
import com.meatproxy.filemanager.data.model.ViewMode
import com.meatproxy.filemanager.ui.theme.FmColors

enum class ActivePopup {
    NONE,
    VIEW_SORT,
    KEBAB
}

/**
 * In-window animated popup host supporting smooth 60fps enter, exit, and simultaneous
 * popup-to-popup cross-animations (e.g. Sliders <-> Kebab in one tap) (§3.4, §3.5, §9.4–9.6).
 */
@Composable
fun AnimatedPopupOverlay(
    activePopup: ActivePopup,
    onDismiss: () -> Unit,
    viewSortWidth: Dp = 204.dp,
    kebabWidth: Dp = 224.dp,
    viewSortContent: (@Composable ColumnScope.() -> Unit)? = null,
    kebabContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    BackHandler(enabled = activePopup != ActivePopup.NONE) {
        onDismiss()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Click-outside dismiss scrim positioned below the 56dp toolbar so tapping
        // the other toolbar icon switches popups directly with a cross-animation.
        if (activePopup != ActivePopup.NONE) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = 56.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        // View / Sort popup anchored under Sliders icon (end = 56dp)
        if (viewSortContent != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 54.dp, end = 56.dp)
            ) {
                AnimatedPopupSurface(
                    visible = activePopup == ActivePopup.VIEW_SORT,
                    width = viewSortWidth,
                    content = viewSortContent
                )
            }
        }

        // Kebab popup anchored under Kebab icon (end = 14dp)
        if (kebabContent != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 54.dp, end = 14.dp)
            ) {
                AnimatedPopupSurface(
                    visible = activePopup == ActivePopup.KEBAB,
                    width = kebabWidth,
                    content = kebabContent
                )
            }
        }
    }
}

@Composable
private fun AnimatedPopupSurface(
    visible: Boolean,
    width: Dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = FmColors.isDark
    val shape = RoundedCornerShape(22.dp)
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(
            initialScale = 0.65f,
            transformOrigin = TransformOrigin(1f, 0f),
            animationSpec = spring(
                dampingRatio = 0.82f,
                stiffness = Spring.StiffnessMedium
            )
        ) + fadeIn(tween(180, easing = FastOutSlowInEasing)),
        exit = scaleOut(
            targetScale = 0.65f,
            transformOrigin = TransformOrigin(1f, 0f),
            animationSpec = tween(150, easing = FastOutSlowInEasing)
        ) + fadeOut(tween(140))
    ) {
        Surface(
            modifier = Modifier
                .width(width)
                .border(1.dp, FmColors.BottomNavBorder, shape),
            shape = shape,
            color = FmColors.PopupSurface,
            shadowElevation = if (isDark) 4.dp else 10.dp
        ) {
            Column(
                modifier = Modifier.padding(vertical = 8.dp),
                content = content
            )
        }
    }
}

@Composable
fun PopupRadioRow(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = text,
            color = if (selected) FmColors.AccentBlue else FmColors.TextPrimary,
            fontSize = 16.sp
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = FmColors.AccentBlue,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun PopupActionRow(
    text: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            color = FmColors.TextPrimary,
            fontSize = 16.sp
        )
    }
}

@Composable
fun PopupGroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
        thickness = 0.5.dp,
        color = FmColors.PopupDivider
    )
}

@Composable
fun ColumnScope.RecentViewSortContent(
    viewMode: ViewMode,
    groupBy: RecentGroupBy,
    onSelectViewMode: (ViewMode) -> Unit,
    onSelectGroupBy: (RecentGroupBy) -> Unit,
    onDismiss: () -> Unit
) {
    PopupRadioRow(
        text = "Grid",
        selected = viewMode == ViewMode.GRID,
        onClick = {
            onSelectViewMode(ViewMode.GRID)
            onDismiss()
        }
    )
    PopupRadioRow(
        text = "List",
        selected = viewMode == ViewMode.LIST,
        onClick = {
            onSelectViewMode(ViewMode.LIST)
            onDismiss()
        }
    )
    PopupGroupDivider()
    PopupRadioRow(
        text = "Date",
        selected = groupBy == RecentGroupBy.DATE,
        onClick = {
            onSelectGroupBy(RecentGroupBy.DATE)
            onDismiss()
        }
    )
    PopupRadioRow(
        text = "File source",
        selected = groupBy == RecentGroupBy.FILE_SOURCE,
        onClick = {
            onSelectGroupBy(RecentGroupBy.FILE_SOURCE)
            onDismiss()
        }
    )
}

@Composable
fun ColumnScope.CategorySortContent(
    config: SortConfig,
    showViewMode: Boolean = true,
    onSelectViewMode: (ViewMode) -> Unit,
    onSelectSortBy: (SortBy) -> Unit,
    onSelectSortOrder: (SortOrder) -> Unit,
    onDismiss: () -> Unit
) {
    if (showViewMode) {
        PopupRadioRow(
            text = "Grid",
            selected = config.viewMode == ViewMode.GRID,
            onClick = {
                onSelectViewMode(ViewMode.GRID)
                onDismiss()
            }
        )
        PopupRadioRow(
            text = "List",
            selected = config.viewMode == ViewMode.LIST,
            onClick = {
                onSelectViewMode(ViewMode.LIST)
                onDismiss()
            }
        )
        PopupGroupDivider()
    }
    SortBy.entries.forEach { sortBy ->
        PopupRadioRow(
            text = sortBy.label,
            selected = config.sortBy == sortBy,
            onClick = {
                onSelectSortBy(sortBy)
                onDismiss()
            }
        )
    }
    PopupGroupDivider()
    SortOrder.entries.forEach { order ->
        PopupRadioRow(
            text = order.label,
            selected = config.sortOrder == order,
            onClick = {
                onSelectSortOrder(order)
                onDismiss()
            }
        )
    }
}

/**
 * Stripped overflow (kebab) menu per §0 and §3.5:
 * ONLY "Recently deleted items" and "Settings".
 */
@Composable
fun ColumnScope.OverflowKebabContent(
    onRecentlyDeletedClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onDismiss: () -> Unit
) {
    PopupActionRow(
        text = "Recently deleted items",
        onClick = {
            onDismiss()
            onRecentlyDeletedClick()
        }
    )
    PopupActionRow(
        text = "Settings",
        onClick = {
            onDismiss()
            onSettingsClick()
        }
    )
}

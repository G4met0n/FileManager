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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Pending
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.tools.ArchiveEngine
import com.meatproxy.filemanager.ui.screens.supportsConvertOrCompress
import com.meatproxy.filemanager.ui.theme.FmColors

/**
 * HyperOS selection top bar matching the official screenshot:
 * Top-left "✕" close button, top-right Checklist (Select all), and collapsing
 * "1 item selected" / "N items selected" title.
 */
@Composable
fun HyperOsSelectionTopBar(
    selectedCount: Int,
    allSelected: Boolean,
    collapseFraction: () -> Float = { 0f },
    onClearSelection: () -> Unit,
    onToggleSelectAll: () -> Unit
) {
    val title = if (selectedCount == 1) "1 item selected" else "$selectedCount items selected"
    val buttonBg = FmColors.ToolbarButtonBg

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        FmColors.Background,
                        FmColors.Background.copy(alpha = 0.96f),
                        FmColors.Background.copy(alpha = 0.85f)
                    )
                )
            )
            .statusBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 14.dp)
        ) {
            // Top-left ✕ button
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(40.dp)
                    .clip(CircleShape)
                    .drawBehind {
                        val a = collapseFraction().coerceIn(0f, 1f)
                        if (a > 0.01f) drawCircle(color = buttonBg.copy(alpha = a))
                    }
                    .clickable(onClick = onClearSelection),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Exit selection",
                    tint = FmColors.TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Collapsed centered title
            Text(
                text = title,
                color = FmColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        val p = collapseFraction().coerceIn(0f, 1f)
                        alpha = p
                        translationY = (1f - p) * 10f
                    }
            )

            // Top-right Select-All Checklist button
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(40.dp)
                    .clip(CircleShape)
                    .drawBehind {
                        val a = collapseFraction().coerceIn(0f, 1f)
                        if (a > 0.01f) drawCircle(color = buttonBg.copy(alpha = a))
                    }
                    .clickable(onClick = onToggleSelectAll),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Checklist,
                    contentDescription = if (allSelected) "Deselect all" else "Select all",
                    tint = if (allSelected) FmColors.AccentBlue else FmColors.TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

/**
 * Floating HyperOS selection pill (Copy · Move · Delete · More) + animated anchored "More" popup card
 * directly above the More button, matching the official HyperOS File Manager screenshot 1:1
 * while exposing all offline power-user features.
 */
@Composable
fun FloatingSelectionOverlay(
    visible: Boolean,
    selectedItems: List<FileItem>,
    allFavorites: Boolean,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onCopyToClipboard: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRename: () -> Unit,
    onBatchRename: () -> Unit,
    onConvertCompress: (FileItem) -> Unit,
    onExtractArchive: (FileItem) -> Unit,
    onCreateArchive: () -> Unit,
    onHashMetadata: (FileItem) -> Unit,
    onCodeHexViewer: (FileItem) -> Unit,
    onCompareSyncFolder: (FileItem) -> Unit = {},
    onDetails: (FileItem) -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showMorePopup by remember(visible, selectedItems.size) { mutableStateOf(false) }

    BackHandler(enabled = visible) {
        if (showMorePopup) {
            showMorePopup = false
        } else {
            onClearSelection()
        }
    }

    val single = selectedItems.singleOrNull()
    val bgColor = FmColors.Background
    val isDark = FmColors.isDark
    val morePopupShape = RoundedCornerShape(26.dp)

    Box(modifier = modifier.fillMaxSize()) {
        // Click-outside dismiss layer when More popup is open
        if (visible && showMorePopup) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { showMorePopup = false }
                    )
            )
        }

        // Animated "More" popup card anchored right above the More button (translucent like main bar)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 18.dp, bottom = 90.dp)
        ) {
            AnimatedVisibility(
                visible = visible && showMorePopup,
                enter = scaleIn(
                    initialScale = 0.65f,
                    transformOrigin = TransformOrigin(0.85f, 1f),
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMedium
                    )
                ) + fadeIn(tween(180, easing = FastOutSlowInEasing)),
                exit = scaleOut(
                    targetScale = 0.65f,
                    transformOrigin = TransformOrigin(0.85f, 1f),
                    animationSpec = tween(150, easing = FastOutSlowInEasing)
                ) + fadeOut(tween(140))
            ) {
                Surface(
                    modifier = Modifier
                        .width(236.dp)
                        .border(1.dp, FmColors.BottomNavBorder, morePopupShape),
                    shape = morePopupShape,
                    color = FmColors.PopupSurface,
                    shadowElevation = if (isDark) 4.dp else 10.dp
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 8.dp)
                    ) {
                        MorePopupRow(
                            text = if (allFavorites) "Remove from favorites" else "Add to favorites",
                            onClick = {
                                showMorePopup = false
                                onToggleFavorite()
                            }
                        )

                        MorePopupRow(
                            text = "Copy",
                            onClick = {
                                showMorePopup = false
                                onCopy()
                            }
                        )

                        MorePopupRow(
                            text = "Copy to clipboard",
                            onClick = {
                                showMorePopup = false
                                onCopyToClipboard()
                            }
                        )

                        if (single != null) {
                            MorePopupRow(
                                text = "Rename",
                                onClick = {
                                    showMorePopup = false
                                    onRename()
                                }
                            )
                        } else if (selectedItems.size >= 2) {
                            MorePopupRow(
                                text = "Batch rename",
                                onClick = {
                                    showMorePopup = false
                                    onBatchRename()
                                }
                            )
                        }

                        if (single != null && single.supportsConvertOrCompress()) {
                            MorePopupRow(
                                text = "Convert & Compress",
                                onClick = {
                                    showMorePopup = false
                                    onConvertCompress(single)
                                }
                            )
                        }

                        if (single != null && !single.isDirectory && ArchiveEngine.isSupportedArchive(single.name)) {
                            MorePopupRow(
                                text = "Extract archive",
                                onClick = {
                                    showMorePopup = false
                                    onExtractArchive(single)
                                }
                            )
                        }

                        MorePopupRow(
                            text = "Compress to archive",
                            onClick = {
                                showMorePopup = false
                                onCreateArchive()
                            }
                        )

                        if (single != null && !single.isDirectory) {
                            MorePopupRow(
                                text = "Hash & Metadata",
                                onClick = {
                                    showMorePopup = false
                                    onHashMetadata(single)
                                }
                            )
                            MorePopupRow(
                                text = "Code / Hex viewer",
                                onClick = {
                                    showMorePopup = false
                                    onCodeHexViewer(single)
                                }
                            )
                        }

                        if (single != null && single.isDirectory) {
                            MorePopupRow(
                                text = "Compare & sync folder",
                                onClick = {
                                    showMorePopup = false
                                    onCompareSyncFolder(single)
                                }
                            )
                        }

                        if (single != null) {
                            MorePopupRow(
                                text = "Details",
                                onClick = {
                                    showMorePopup = false
                                    onDetails(single)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Floating bottom selection pill over gradient scrim (Move · Delete · More)
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
            exit = fadeOut(tween(150)) + slideOutVertically { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                bgColor.copy(alpha = 0.78f),
                                bgColor.copy(alpha = 0.96f)
                            )
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(top = 18.dp, bottom = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = FmColors.BottomNavBg,
                    shadowElevation = if (isDark) 4.dp else 10.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(62.dp)
                            .clip(RoundedCornerShape(32.dp))
                            .border(1.dp, FmColors.BottomNavBorder, RoundedCornerShape(32.dp))
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FloatingSelectionPillItem(
                            icon = Icons.Outlined.IosShare,
                            label = "Share",
                            highlighted = false,
                            onClick = {
                                showMorePopup = false
                                onShare()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FloatingSelectionPillItem(
                            icon = Icons.AutoMirrored.Outlined.DriveFileMove,
                            label = "Move",
                            highlighted = false,
                            onClick = {
                                showMorePopup = false
                                onMove()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FloatingSelectionPillItem(
                            icon = Icons.Outlined.Delete,
                            label = "Delete",
                            highlighted = false,
                            onClick = {
                                showMorePopup = false
                                onDelete()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FloatingSelectionPillItem(
                            icon = Icons.Outlined.Pending,
                            label = "More",
                            highlighted = showMorePopup,
                            onClick = { showMorePopup = !showMorePopup },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingSelectionPillItem(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(27.dp))
            .background(if (highlighted) FmColors.BottomNavSelected else Color.Transparent)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = FmColors.TextPrimary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = FmColors.TextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun MorePopupRow(
    text: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .padding(horizontal = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            color = FmColors.TextPrimary,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

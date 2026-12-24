package com.meatproxy.filemanager.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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
import androidx.compose.ui.geometry.Offset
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
import com.meatproxy.filemanager.ui.motion.FmMotion
import com.meatproxy.filemanager.ui.screens.supportsConvertOrCompress
import com.meatproxy.filemanager.ui.theme.FmColors
import com.meatproxy.filemanager.ui.theme.FmMaterial
import com.meatproxy.filemanager.ui.theme.GlassRole
import com.meatproxy.filemanager.ui.theme.LocalHazeState
import com.meatproxy.filemanager.ui.theme.VisualStyle
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/**
 * HyperOS selection top bar with scroll-linked glass backdrop and zero-recomposition transforms.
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
    val material = FmMaterial.current
    val hazeState = LocalHazeState.current
    val bgColor = FmColors.Background
    val isGlass = material.effectiveStyle != VisualStyle.STANDARD
    val topBarTint = material.topBarContainerColor
    val bottomEdgeColor = material.borderBottomEdge
    val shouldBlur = material.blurEnabledFor(GlassRole.TOP_BAR) &&
        hazeState != null &&
        topBarTint != Color.Unspecified
    val resolvedTopBarTint = if (!shouldBlur && isGlass && topBarTint != Color.Unspecified) {
        topBarTint.copy(alpha = topBarTint.alpha.coerceAtLeast(0.88f))
    } else {
        topBarTint
    }

    val hazeStyle = remember(shouldBlur, resolvedTopBarTint, material.blurRadius, material.noiseFactor) {
        if (!shouldBlur) null
        else HazeStyle(
            backgroundColor = resolvedTopBarTint,
            tint = HazeTint(color = resolvedTopBarTint),
            blurRadius = material.blurRadius,
            noiseFactor = material.noiseFactor
        )
    }

    val chromeAlphaProvider: () -> Float = remember(collapseFraction) {
        { FmMotion.smoothstep(0.20f, 0.92f, collapseFraction()) }
    }

    Box(modifier = Modifier.fillMaxWidth()) {
        if (isGlass) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = chromeAlphaProvider() }
                    .let { m ->
                        if (hazeState != null && hazeStyle != null) {
                            m.hazeChild(state = hazeState, style = hazeStyle)
                        } else {
                            m.background(resolvedTopBarTint)
                        }
                    }
                    .drawBehind {
                        drawLine(
                            color = bottomEdgeColor,
                            start = Offset(0f, size.height),
                            end = Offset(size.width, size.height),
                            strokeWidth = 0.75.dp.toPx()
                        )
                    }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .let { m ->
                    if (!isGlass) {
                        m.background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    bgColor,
                                    bgColor.copy(alpha = 0.96f),
                                    bgColor.copy(alpha = 0.85f)
                                )
                            )
                        )
                    } else {
                        m
                    }
                }
                .statusBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 14.dp)
            ) {
                ToolbarCircleButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Exit selection",
                    bgAlpha = chromeAlphaProvider,
                    onClick = onClearSelection,
                    iconSizeDp = 24,
                    modifier = Modifier.align(Alignment.CenterStart)
                )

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
                            val p = chromeAlphaProvider()
                            alpha = p
                            translationY = (1f - p) * 10f
                        }
                )

                val buttonBg = if (isGlass) material.chromeContainerColor else FmColors.ToolbarButtonBg
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(40.dp)
                        .clip(CircleShape)
                        .drawBehind {
                            val a = chromeAlphaProvider()
                            if (a > 0.01f) drawCircle(color = buttonBg.copy(alpha = buttonBg.alpha * a))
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
}

/**
 * Floating HyperOS selection pill (Share · Move · Delete · More) + spring-animated glass "More" popup.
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
    val reducedMotion = FmMotion.isReducedMotion
    val isGlass = FmMaterial.current.effectiveStyle != VisualStyle.STANDARD
    val morePopupShape = RoundedCornerShape(26.dp)

    Box(modifier = modifier.fillMaxSize()) {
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

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 18.dp, bottom = 90.dp)
        ) {
            AnimatedVisibility(
                visible = visible && showMorePopup,
                enter = scaleIn(
                    initialScale = if (reducedMotion) 0.98f else 0.68f,
                    transformOrigin = TransformOrigin(0.85f, 1f),
                    animationSpec = FmMotion.floatSpec(FmMotion.Springs.ModalSheet, reducedMotion)
                ) + fadeIn(FmMotion.fadeSpec(160, reducedMotion)),
                exit = scaleOut(
                    targetScale = if (reducedMotion) 0.98f else 0.72f,
                    transformOrigin = TransformOrigin(0.85f, 1f),
                    animationSpec = FmMotion.floatSpec(FmMotion.Springs.SnappyControl, reducedMotion)
                ) + fadeOut(FmMotion.fadeSpec(130, reducedMotion))
            ) {
                FmGlassSurface(
                    shape = morePopupShape,
                    role = GlassRole.POPUP_AND_DIALOG,
                    reactiveSheen = true,
                    modifier = Modifier.width(236.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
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

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(FmMotion.fadeSpec(160, reducedMotion)) + slideInVertically(
                animationSpec = FmMotion.offsetSpec(FmMotion.Springs.ScreenPushOffset, reducedMotion),
                initialOffsetY = { it / 2 }
            ),
            exit = fadeOut(FmMotion.fadeSpec(130, reducedMotion)) + slideOutVertically(
                animationSpec = FmMotion.offsetSpec(FmMotion.Springs.ScreenPushOffset, reducedMotion),
                targetOffsetY = { it / 2 }
            ),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = if (isGlass) {
                                listOf(
                                    Color.Transparent,
                                    bgColor.copy(alpha = 0.25f),
                                    bgColor.copy(alpha = 0.55f)
                                )
                            } else {
                                listOf(
                                    Color.Transparent,
                                    bgColor.copy(alpha = 0.78f),
                                    bgColor.copy(alpha = 0.96f)
                                )
                            }
                        )
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(top = 18.dp, bottom = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                FmGlassSurface(
                    shape = RoundedCornerShape(32.dp),
                    role = GlassRole.FLOATING_CHROME,
                    reactiveSheen = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(62.dp)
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

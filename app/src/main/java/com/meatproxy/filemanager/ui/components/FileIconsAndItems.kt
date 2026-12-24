package com.meatproxy.filemanager.ui.components

import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.theme.FmColors
import java.io.File
import java.util.Locale

@Composable
fun GroupHeaderRow(
    title: String,
    itemCount: Int,
    subtitle: String? = null,
    isSourceMode: Boolean = false,
    isExpanded: Boolean = true,
    showTopDivider: Boolean = false,
    isSelectionMode: Boolean = false,
    isAllGroupSelected: Boolean = false,
    onToggleGroupSelectAll: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (showTopDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                thickness = 0.75.dp,
                color = FmColors.Divider
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (isSelectionMode && onToggleGroupSelectAll != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = FmColors.TextSectionHeader,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "  |  ${FileFormatters.formatItemCount(itemCount)}",
                        color = FmColors.TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(FmColors.SurfaceCard)
                        .clickable(onClick = onToggleGroupSelectAll)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isAllGroupSelected) "Deselect" else "Select all",
                        color = FmColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else if (isSourceMode) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = FmColors.TextSectionHeader,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = "  |  $subtitle",
                            color = FmColors.TextSecondary,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = FileFormatters.formatItemCount(itemCount),
                        color = FmColors.TextSecondary,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Open source",
                        tint = FmColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            } else {
                val reducedMotion = com.meatproxy.filemanager.ui.motion.FmMotion.isReducedMotion
                val rotation by animateFloatAsState(
                    targetValue = if (isExpanded) 0f else 180f,
                    animationSpec = com.meatproxy.filemanager.ui.motion.FmMotion.floatSpec(
                        com.meatproxy.filemanager.ui.motion.FmMotion.Springs.SnappyControl,
                        reducedMotion
                    ),
                    label = "chevron_rotate"
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = FmColors.TextSectionHeader,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "  |  ${FileFormatters.formatItemCount(itemCount)}",
                        color = FmColors.TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                    tint = FmColors.TextSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = rotation }
                )
            }
        }
    }
}

@Composable
private fun rememberThumbnailRequest(item: FileItem): ImageRequest {
    val context = LocalContext.current
    return remember(item.path, item.lastModifiedMs, item.contentUri) {
        val data: Any = item.contentUri?.let { Uri.parse(it) } ?: File(item.path)
        val cacheKey = "${item.path}_${item.lastModifiedMs}"
        ImageRequest.Builder(context)
            .data(data)
            .size(192, 192)
            .precision(Precision.INEXACT)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .allowRgb565(true)
            .crossfade(150)
            .build()
    }
}

@Composable
fun FileThumbnailOrIcon(
    item: FileItem,
    size: Dp = 54.dp,
    cornerRadius: Dp = 8.dp,
    showVideoPlayBadge: Boolean = true,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        when {
            item.isDirectory -> {
                Icon(
                    imageVector = Icons.Filled.Folder,
                    contentDescription = "Folder",
                    tint = FmColors.FolderYellow,
                    modifier = Modifier.size(size * 0.92f)
                )
            }
            item.isImage || item.isVideo -> {
                val request = rememberThumbnailRequest(item)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(FmColors.PlaceholderBg)
                ) {
                    AsyncImage(
                        model = request,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (item.isVideo && showVideoPlayBadge) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(4.dp)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Video",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
            item.isPdf -> {
                FileBadgeTile(
                    bgColor = FmColors.PdfRed,
                    label = "PDF",
                    size = size,
                    cornerRadius = cornerRadius
                )
            }
            item.isApk -> {
                if (item.isInstallableApk) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(FmColors.ApkGreen),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Android,
                            contentDescription = "APK",
                            tint = Color.White,
                            modifier = Modifier.size(size * 0.56f)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF3A3A3E)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = "APK package",
                            tint = Color(0xFFB5B5BC),
                            modifier = Modifier.size(size * 0.52f)
                        )
                    }
                }
            }
            item.isAudio -> {
                FileBadgeTile(
                    bgColor = FmColors.CategoryMusic,
                    label = item.extension.uppercase(Locale.US).take(4).ifEmpty { "AUD" },
                    size = size,
                    cornerRadius = cornerRadius
                )
            }
            item.isArchive -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(FmColors.CategoryArchives),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderZip,
                        contentDescription = "Archive",
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.54f)
                    )
                }
            }
            item.isDoc -> {
                val bg = when (item.extension) {
                    "doc", "docx", "rtf", "odt" -> Color(0xFF2B6EF3)
                    "xls", "xlsx", "csv", "ods" -> Color(0xFF1E9E5A)
                    "ppt", "pptx", "odp" -> Color(0xFFE86A2C)
                    else -> FmColors.CategoryDocs
                }
                FileBadgeTile(
                    bgColor = bg,
                    label = item.extension.uppercase(Locale.US).take(4).ifEmpty { "DOC" },
                    size = size,
                    cornerRadius = cornerRadius
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF3D4552)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "?",
                        color = Color(0xFFD0D8E4),
                        fontSize = (size.value * 0.42f).sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun FileBadgeTile(
    bgColor: Color,
    label: String,
    size: Dp,
    cornerRadius: Dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = if (label.length >= 4) 11.sp else 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileGridItem(
    item: FileItem,
    metaLine1: String,
    metaLine2: String,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val displayName = item.gridDisplayName.ifEmpty { FileFormatters.middleEllipsize(item.name, maxChars = 22) }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            FileThumbnailOrIcon(item = item, size = 54.dp, cornerRadius = 8.dp)
            if (isSelectionMode) {
                SelectionCheckBadge(
                    selected = isSelected,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 3.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = displayName,
            color = FmColors.TextPrimary,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = metaLine1,
            color = FmColors.TextSecondary,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (metaLine2.isNotEmpty()) {
            Text(
                text = metaLine2,
                color = FmColors.TextSecondary,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileListItem(
    item: FileItem,
    metaText: String,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val displayName = item.listDisplayName.ifEmpty { FileFormatters.middleEllipsize(item.name, maxChars = 48) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FileThumbnailOrIcon(item = item, size = 46.dp, cornerRadius = 8.dp)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName,
                color = FmColors.TextPrimary,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = metaText,
                color = FmColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isSelectionMode) {
            Spacer(modifier = Modifier.width(10.dp))
            SelectionCheckBadge(selected = isSelected)
        } else if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaSquareTile(
    item: FileItem,
    showDuration: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val request = rememberThumbnailRequest(item)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(4.dp))
            .background(FmColors.PlaceholderBg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        AsyncImage(
            model = request,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (showDuration) {
            val durText = item.formattedDuration.ifEmpty { FileFormatters.formatDuration(item.durationMs) }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Video",
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = durText,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        if (isSelectionMode) {
            SelectionCheckBadge(
                selected = isSelected,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
            )
        }
    }
}

@Composable
fun SelectionCheckBadge(
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val reducedMotion = com.meatproxy.filemanager.ui.motion.FmMotion.isReducedMotion
    val badgeScale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.92f,
        animationSpec = com.meatproxy.filemanager.ui.motion.FmMotion.floatSpec(
            com.meatproxy.filemanager.ui.motion.FmMotion.Springs.SnappyControl,
            reducedMotion
        ),
        label = "check_badge_scale"
    )
    Box(
        modifier = modifier
            .size(22.dp)
            .graphicsLayer {
                scaleX = badgeScale
                scaleY = badgeScale
            }
            .clip(CircleShape)
            .background(if (selected) FmColors.AccentBlue else Color.Black.copy(alpha = 0.45f))
            .border(
                width = 1.5.dp,
                color = if (selected) FmColors.AccentBlue else Color.White.copy(alpha = 0.8f),
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

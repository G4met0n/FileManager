package com.meatproxy.filemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.DonutLarge
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.model.FileCategory
import com.meatproxy.filemanager.data.model.SourceFolder
import com.meatproxy.filemanager.data.model.SourceKind
import com.meatproxy.filemanager.ui.components.ActivePopup
import com.meatproxy.filemanager.ui.components.AnimatedPopupOverlay
import com.meatproxy.filemanager.ui.components.FmCardContainer
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.components.LargePageTitle
import com.meatproxy.filemanager.ui.components.OverflowKebabContent
import com.meatproxy.filemanager.ui.components.ToolbarCircleButton
import com.meatproxy.filemanager.ui.components.pressScale
import com.meatproxy.filemanager.ui.motion.SharedTransitionKeys
import com.meatproxy.filemanager.ui.motion.fmSharedElement
import com.meatproxy.filemanager.ui.motion.rememberScrollCollapseFraction
import com.meatproxy.filemanager.ui.theme.FmColors
import com.meatproxy.filemanager.ui.theme.FmMaterial
import com.meatproxy.filemanager.ui.theme.VisualStyle

@Composable
fun BrowseScreen(
    sources: List<SourceFolder>,
    externalSources: List<com.meatproxy.filemanager.data.ExternalSourceItem>,
    googleDriveAccounts: List<com.meatproxy.filemanager.data.drive.GoogleDriveAccount>,
    savedMounts: List<com.meatproxy.filemanager.data.mounts.SavedMountConfig>,
    shizukuStatus: com.meatproxy.filemanager.data.shizuku.ShizukuStatus,
    shizukuUid: Int,
    shizukuAppDirs: List<com.meatproxy.filemanager.data.shizuku.ShizukuAppDir>,
    onOpenCategory: (FileCategory) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenMyPhone: () -> Unit,
    onOpenDiskUsage: () -> Unit,
    onOpenDuplicateFinder: () -> Unit,
    onOpenFolderSync: () -> Unit,
    onOpenSource: (SourceFolder) -> Unit,
    onOpenExternalSource: (com.meatproxy.filemanager.data.ExternalSourceItem) -> Unit,
    onAddExternalFolder: () -> Unit,
    onOpenGoogleDriveAccount: (com.meatproxy.filemanager.data.drive.GoogleDriveAccount) -> Unit,
    onAddGoogleDriveAccount: () -> Unit,
    onOpenMount: (com.meatproxy.filemanager.data.mounts.SavedMountConfig) -> Unit,
    onAddMount: () -> Unit,
    onOpenGitHub: () -> Unit,
    onRequestShizuku: () -> Unit,
    onOpenShizukuDir: (com.meatproxy.filemanager.data.shizuku.ShizukuAppDir) -> Unit,
    onOpenRecentlyDeleted: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val listState = rememberLazyListState()
    var activePopup by remember { mutableStateOf(ActivePopup.NONE) }
    val collapseFractionProvider = rememberScrollCollapseFraction(listState)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.Background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            HyperOsTopBar(
                title = "Browse",
                collapseFraction = collapseFractionProvider,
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

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(bottom = 116.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "title") {
                    LargePageTitle(title = "Browse", collapseFraction = collapseFractionProvider)
                }

                item(key = "categories") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CategoryTile(
                                title = "Docs",
                                sharedKey = SharedTransitionKeys.browseCategory(FileCategory.DOCS.name),
                                icon = Icons.Filled.Description,
                                tileColor = FmColors.CategoryDocs,
                                onClick = { onOpenCategory(FileCategory.DOCS) },
                                modifier = Modifier.weight(1f)
                            )
                            CategoryTile(
                                title = "Images",
                                sharedKey = SharedTransitionKeys.browseCategory(FileCategory.IMAGES.name),
                                icon = Icons.Filled.Image,
                                tileColor = FmColors.CategoryImages,
                                onClick = { onOpenCategory(FileCategory.IMAGES) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CategoryTile(
                                title = "Videos",
                                sharedKey = SharedTransitionKeys.browseCategory(FileCategory.VIDEOS.name),
                                icon = Icons.Filled.Videocam,
                                tileColor = FmColors.CategoryVideos,
                                onClick = { onOpenCategory(FileCategory.VIDEOS) },
                                modifier = Modifier.weight(1f)
                            )
                            CategoryTile(
                                title = "Music",
                                sharedKey = SharedTransitionKeys.browseCategory(FileCategory.MUSIC.name),
                                icon = Icons.Filled.MusicNote,
                                tileColor = FmColors.CategoryMusic,
                                onClick = { onOpenCategory(FileCategory.MUSIC) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CategoryTile(
                                title = "Archives",
                                sharedKey = SharedTransitionKeys.browseCategory(FileCategory.ARCHIVES.name),
                                icon = Icons.Filled.FolderZip,
                                tileColor = FmColors.CategoryArchives,
                                onClick = { onOpenCategory(FileCategory.ARCHIVES) },
                                modifier = Modifier.weight(1f)
                            )
                            CategoryTile(
                                title = "APKs",
                                sharedKey = SharedTransitionKeys.browseCategory(FileCategory.APKS.name),
                                icon = Icons.Filled.Android,
                                tileColor = FmColors.CategoryApks,
                                onClick = { onOpenCategory(FileCategory.APKS) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(14.dp)) }

                item(key = "group_a") {
                    FmCardContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        cornerRadius = 18.dp
                    ) {
                        BrowseSimpleRow(
                            icon = Icons.Outlined.Download,
                            title = "Downloads",
                            sharedKey = SharedTransitionKeys.browseCollection("DOWNLOADS"),
                            onClick = onOpenDownloads
                        )
                        BrowseSimpleRow(
                            icon = Icons.Outlined.FavoriteBorder,
                            title = "Favorites",
                            sharedKey = SharedTransitionKeys.browseCollection("FAVORITES"),
                            onClick = onOpenFavorites
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(12.dp)) }

                item(key = "group_b") {
                    FmCardContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        cornerRadius = 18.dp
                    ) {
                        BrowseSimpleRow(
                            icon = Icons.Outlined.Smartphone,
                            title = "My phone",
                            sharedKey = SharedTransitionKeys.browseCollection("MY_PHONE"),
                            onClick = onOpenMyPhone
                        )
                    }
                }

                // Tools card: Visual Disk Usage & Duplicate Finder
                item(key = "tools_header") {
                    Text(
                        text = "Tools",
                        color = FmColors.TextSectionHeader,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .padding(horizontal = 24.dp)
                            .padding(top = 20.dp, bottom = 10.dp)
                    )
                }

                item(key = "tools_card") {
                    FmCardContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        cornerRadius = 18.dp
                    ) {
                        BrowseSimpleRow(
                            icon = Icons.Outlined.DonutLarge,
                            title = "Storage analyzer",
                            onClick = onOpenDiskUsage
                        )
                        BrowseSimpleRow(
                            icon = Icons.Outlined.FileCopy,
                            title = "Duplicate finder",
                            onClick = onOpenDuplicateFinder
                        )
                        BrowseSimpleRow(
                            icon = Icons.Outlined.SwapHoriz,
                            title = "Folder sync & diff",
                            onClick = onOpenFolderSync
                        )
                    }
                }

                item(key = "sources_header") {
                    Text(
                        text = "Sources",
                        color = FmColors.TextSectionHeader,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .padding(horizontal = 24.dp)
                            .padding(top = 22.dp, bottom = 10.dp)
                    )
                }

                if (sources.isNotEmpty()) {
                    item(key = "sources_card") {
                        FmCardContainer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            cornerRadius = 18.dp
                        ) {
                            sources.forEach { source ->
                                SourceRow(
                                    source = source,
                                    onClick = { onOpenSource(source) }
                                )
                            }
                        }
                    }
                }

                item(key = "external_sources_spacer") { Spacer(modifier = Modifier.height(12.dp)) }

                // GitHub (always accessible for public & private repos)
                item(key = "github_source_card") {
                    FmCardContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp),
                        cornerRadius = 18.dp
                    ) {
                        ShizukuStatusRow(
                            title = "GitHub",
                            subtitle = "Browse, download & commit public or private repos",
                            onClick = onOpenGitHub
                        )
                    }
                }

                // Connected Cloud & Servers (collapsible; hidden completely if nothing is mounted)
                val totalCloudMounts = googleDriveAccounts.size + savedMounts.size
                if (totalCloudMounts > 0) {
                    item(key = "cloud_mounts_spacer") { Spacer(modifier = Modifier.height(12.dp)) }

                    item(key = "cloud_mounts_card") {
                        var mountsExpanded by remember { mutableStateOf(true) }
                        FmCardContainer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            cornerRadius = 18.dp
                        ) {
                            CollapsibleSourceHeaderRow(
                                title = "Cloud & Servers",
                                subtitle = "$totalCloudMounts connected",
                                expanded = mountsExpanded,
                                onToggle = { mountsExpanded = !mountsExpanded }
                            )
                            androidx.compose.animation.AnimatedVisibility(visible = mountsExpanded) {
                                Column {
                                    googleDriveAccounts.forEach { account ->
                                        CloudDriveAccountRow(
                                            account = account,
                                            onClick = { onOpenGoogleDriveAccount(account) }
                                        )
                                    }
                                    savedMounts.forEach { mount ->
                                        SavedMountRow(
                                            config = mount,
                                            onClick = { onOpenMount(mount) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Connected SAF App Folders (e.g. SmartIDE, Termux — hidden completely if none connected)
                val connectedSafFolders = externalSources.filter { !it.isGoogleDrive && it.connectedTreeUri != null }
                if (connectedSafFolders.isNotEmpty()) {
                    item(key = "saf_sources_spacer") { Spacer(modifier = Modifier.height(12.dp)) }

                    item(key = "external_sources_card") {
                        FmCardContainer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            cornerRadius = 18.dp
                        ) {
                            connectedSafFolders.forEach { ext ->
                                ExternalSourceRow(
                                    item = ext,
                                    onClick = { onOpenExternalSource(ext) }
                                )
                            }
                        }
                    }
                }

                // Shizuku at the absolute bottom: ONLY shown when Shizuku is running & connected,
                // collapsed by default into a single clean "Shizuku" row!
                if (shizukuStatus == com.meatproxy.filemanager.data.shizuku.ShizukuStatus.CONNECTED &&
                    shizukuAppDirs.isNotEmpty()
                ) {
                    item(key = "shizuku_sources_spacer") { Spacer(modifier = Modifier.height(12.dp)) }

                    item(key = "shizuku_sources_card") {
                        var shizukuExpanded by remember { mutableStateOf(false) }
                        val modeLabel = if (shizukuUid == 0) "Root" else "Shell"
                        FmCardContainer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            cornerRadius = 18.dp
                        ) {
                            CollapsibleSourceHeaderRow(
                                title = "Shizuku",
                                subtitle = "$modeLabel · ${shizukuAppDirs.size} folders",
                                expanded = shizukuExpanded,
                                onToggle = { shizukuExpanded = !shizukuExpanded }
                            )
                            androidx.compose.animation.AnimatedVisibility(visible = shizukuExpanded) {
                                Column {
                                    shizukuAppDirs.forEach { dir ->
                                        ShizukuAppDirRow(
                                            dir = dir,
                                            onClick = { onOpenShizukuDir(dir) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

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

@Composable
private fun CategoryTile(
    title: String,
    sharedKey: String,
    icon: ImageVector,
    tileColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val material = FmMaterial.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .pressScale(interactionSource, pressedScale = 0.96f)
            .height(60.dp)
            .clip(shape)
            .background(material.cardContainerColor)
            .let { m ->
                if (material.effectiveStyle != VisualStyle.STANDARD) {
                    m.border(
                        width = 0.75.dp,
                        brush = Brush.verticalGradient(listOf(material.cardBorderTop, material.cardBorderBottom)),
                        shape = shape
                    )
                } else m
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tileColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            color = FmColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fmSharedElement(sharedKey)
        )
    }
}

@Composable
private fun BrowseSimpleRow(
    icon: ImageVector,
    title: String,
    sharedKey: String? = null,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f)
            .height(58.dp)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = FmColors.TextPrimary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            color = FmColors.TextPrimary,
            fontSize = 16.sp,
            modifier = Modifier
                .weight(1f)
                .let { if (sharedKey != null) it.fmSharedElement(sharedKey) else it },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = FmColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SourceRow(
    source: SourceFolder,
    onClick: () -> Unit
) {
    val (tileBg, icon) = when (source.kind) {
        SourceKind.CAMERA -> FmColors.SourceCamera to Icons.Outlined.CameraAlt
        SourceKind.SCREENSHOTS -> FmColors.SourceScreenshots to Icons.Outlined.CenterFocusWeak
        SourceKind.RECORDER -> FmColors.SourceRecorder to Icons.Outlined.GraphicEq
        SourceKind.INSTAGRAM -> FmColors.SourceInstagram to Icons.Outlined.PhotoCamera
        SourceKind.TRANSFERS -> FmColors.SourceGeneric to Icons.Outlined.SwapHoriz
        SourceKind.GENERIC -> FmColors.SourceGeneric to Icons.Outlined.Folder
    }
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f)
            .height(58.dp)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tileBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = source.displayName,
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = source.displayName,
            color = FmColors.TextPrimary,
            fontSize = 16.sp,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = FmColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ExternalSourceRow(
    item: com.meatproxy.filemanager.data.ExternalSourceItem,
    onClick: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val appIconBitmap = remember(item.packageName) {
        if (item.packageName.isBlank()) null
        else runCatching {
            val drawable = context.packageManager.getApplicationIcon(item.packageName)
            val width = drawable.intrinsicWidth.coerceIn(48, 128)
            val height = drawable.intrinsicHeight.coerceIn(48, 128)
            val bmp = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bmp.asImageBitmap()
        }.getOrNull()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (appIconBitmap != null) {
            androidx.compose.foundation.Image(
                bitmap = appIconBitmap,
                contentDescription = item.displayName,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(FmColors.SourceGeneric),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = item.displayName,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.displayName,
                color = FmColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    color = FmColors.TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = FmColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun CloudDriveAccountRow(
    account: com.meatproxy.filemanager.data.drive.GoogleDriveAccount,
    onClick: () -> Unit
) {
    CloudDriveActionRow(
        title = "Drive",
        subtitle = account.quotaSubtitle,
        onClick = onClick
    )
}

@Composable
private fun CloudDriveActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val driveIcon = remember {
        runCatching {
            val drawable = context.packageManager.getApplicationIcon("com.google.android.apps.docs")
            val bmp = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bmp.asImageBitmap()
        }.getOrNull()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (driveIcon != null) {
            androidx.compose.foundation.Image(
                bitmap = driveIcon,
                contentDescription = title,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(FmColors.AccentBlue),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = title,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = FmColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Text(
                text = subtitle,
                color = FmColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = FmColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ShizukuStatusRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(FmColors.CategoryArchives),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Android,
                contentDescription = title,
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = FmColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Text(
                text = subtitle,
                color = FmColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = FmColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ShizukuAppDirRow(
    dir: com.meatproxy.filemanager.data.shizuku.ShizukuAppDir,
    onClick: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val appIconBitmap = remember(dir.packageName) {
        if (dir.packageName.isBlank()) null
        else runCatching {
            val drawable = context.packageManager.getApplicationIcon(dir.packageName)
            val width = drawable.intrinsicWidth.coerceIn(48, 128)
            val height = drawable.intrinsicHeight.coerceIn(48, 128)
            val bmp = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bmp.asImageBitmap()
        }.getOrNull()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (appIconBitmap != null) {
            androidx.compose.foundation.Image(
                bitmap = appIconBitmap,
                contentDescription = dir.title,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(FmColors.CategoryArchives),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Android,
                    contentDescription = dir.title,
                    tint = Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = dir.title,
                color = FmColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = dir.subtitle,
                color = FmColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = FmColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun SavedMountRow(
    config: com.meatproxy.filemanager.data.mounts.SavedMountConfig,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(FmColors.AccentBlue),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = config.type.name.take(3),
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = config.displayName,
                color = FmColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = config.subtitle(),
                color = FmColors.TextSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = FmColors.TextSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun CollapsibleSourceHeaderRow(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clickable(onClick = onToggle)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = FmColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Text(
                text = subtitle,
                color = FmColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
        Icon(
            imageVector = if (expanded) {
                androidx.compose.material.icons.Icons.Rounded.KeyboardArrowDown
            } else {
                Icons.AutoMirrored.Rounded.KeyboardArrowRight
            },
            contentDescription = if (expanded) "Collapse" else "Expand",
            tint = FmColors.TextSecondary,
            modifier = Modifier.size(22.dp)
        )
    }
}

package com.meatproxy.filemanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.data.model.DisplaySettings
import com.meatproxy.filemanager.data.shizuku.ShizukuStatus
import com.meatproxy.filemanager.ui.components.FmCardContainer
import com.meatproxy.filemanager.ui.components.HyperOsSwitch
import com.meatproxy.filemanager.ui.components.HyperOsTopBar
import com.meatproxy.filemanager.ui.components.LargePageTitle
import com.meatproxy.filemanager.ui.motion.rememberScrollCollapseFraction
import com.meatproxy.filemanager.ui.theme.FmColors
import com.meatproxy.filemanager.ui.theme.FmMaterial
import com.meatproxy.filemanager.ui.theme.LocalFmCapabilities
import com.meatproxy.filemanager.ui.theme.ThemeMode
import com.meatproxy.filemanager.ui.theme.VisualStyle

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    visualStyle: VisualStyle,
    performanceMode: Boolean,
    settings: DisplaySettings,
    connectedMountsCount: Int,
    shizukuStatus: ShizukuStatus,
    shizukuUid: Int,
    onThemeModeChange: (ThemeMode) -> Unit,
    onVisualStyleChange: (VisualStyle) -> Unit,
    onPerformanceModeChange: (Boolean) -> Unit,
    onHideSystemAndAppFilesChange: (Boolean) -> Unit,
    onHideAlbumsAndScreenshotsChange: (Boolean) -> Unit,
    onShowHiddenFilesChange: (Boolean) -> Unit,
    onAddMount: () -> Unit,
    onAddAppFolder: () -> Unit,
    onRequestShizuku: () -> Unit,
    onBack: () -> Unit
) {
    val scrollState = rememberScrollState()
    val collapseFractionProvider = rememberScrollCollapseFraction(scrollState)
    val capabilities = LocalFmCapabilities.current
    val material = FmMaterial.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FmColors.Background)
            .navigationBarsPadding()
    ) {
        HyperOsTopBar(
            title = "Settings",
            collapseFraction = collapseFractionProvider,
            showBack = true,
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(bottom = 32.dp)
        ) {
            LargePageTitle(title = "Settings", collapseFraction = collapseFractionProvider)

            SettingsSectionLabel("Appearance")

            FmCardContainer(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                cornerRadius = 22.dp
            ) {
                ThemeMode.entries.forEach { mode ->
                    val selected = mode == themeMode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .clickable { onThemeModeChange(mode) }
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selected) FmColors.AccentBlue else FmColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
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
            }

            Spacer(modifier = Modifier.height(18.dp))

            SettingsSectionLabel("Visual style & glass effect")

            FmCardContainer(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .graphicsLayer { alpha = if (performanceMode) 0.55f else 1f },
                cornerRadius = 22.dp
            ) {
                VisualStyle.entries.forEach { style ->
                    val selected = style == visualStyle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !performanceMode) { onVisualStyleChange(style) }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp)
                        ) {
                            Text(
                                text = style.label,
                                color = if (selected && !performanceMode) FmColors.AccentBlue else FmColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = style.description,
                                color = FmColors.TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = if (performanceMode) FmColors.TextSecondary else FmColors.AccentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            val styleHint = when {
                performanceMode -> "Glass effects and spring motion are turned off while Performance mode is active."
                material.isBlurFallbackActive && capabilities.isPowerSaveMode ->
                    "Battery Saver is active — glass surfaces are using high-contrast translucent fallback."
                material.isBlurFallbackActive ->
                    "This device uses high-contrast translucent glass fallback for smooth performance."
                else -> null
            }
            if (styleHint != null) {
                Text(
                    text = styleHint,
                    color = FmColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            SettingsSectionLabel("Motion & performance")

            FmCardContainer(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                cornerRadius = 22.dp
            ) {
                SettingsSwitchRowWithSubtitle(
                    title = "Performance mode",
                    subtitle = "Disables glass blur, shaders, and spring animations for lower-end devices and battery life",
                    checked = performanceMode,
                    onCheckedChange = onPerformanceModeChange
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            SettingsSectionLabel("Displayed items")

            FmCardContainer(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                cornerRadius = 22.dp
            ) {
                SettingsSwitchRow(
                    title = "Hide system and app files",
                    checked = settings.hideSystemAndAppFiles,
                    onCheckedChange = onHideSystemAndAppFilesChange
                )
                SettingsSwitchRow(
                    title = "Hide albums and screenshots",
                    checked = settings.hideAlbumsAndScreenshots,
                    onCheckedChange = onHideAlbumsAndScreenshotsChange
                )
                SettingsSwitchRow(
                    title = "Show hidden files",
                    checked = settings.showHiddenFiles,
                    onCheckedChange = onShowHiddenFilesChange
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            SettingsSectionLabel("Connections & storage")

            FmCardContainer(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                cornerRadius = 22.dp
            ) {
                SettingsActionRow(
                    title = "Mount server or cloud",
                    subtitle = if (connectedMountsCount > 0) {
                        "$connectedMountsCount connected · SMB / NAS, SFTP, FTP, OneDrive, Drive"
                    } else {
                        "SMB / NAS, SFTP, FTP, FTPS, OneDrive, Google Drive"
                    },
                    onClick = onAddMount
                )
                SettingsActionRow(
                    title = "Add app folder (SAF)",
                    subtitle = "Connect Termux, SmartIDE, or other app folders",
                    onClick = onAddAppFolder
                )
                val shizukuSub = when (shizukuStatus) {
                    ShizukuStatus.CONNECTED -> {
                        val mode = if (shizukuUid == 0) "Root" else "Shell"
                        "Connected ($mode) · Shown collapsed at bottom of Browse"
                    }
                    ShizukuStatus.NEEDS_PERMISSION -> "Tap to grant Shizuku permission"
                    ShizukuStatus.CONNECTING -> "Connecting…"
                    ShizukuStatus.NOT_RUNNING -> "Not running · Start Shizuku app then tap to retry"
                }
                SettingsActionRow(
                    title = "Shizuku",
                    subtitle = shizukuSub,
                    onClick = onRequestShizuku
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        color = FmColors.TextSectionHeader,
        fontSize = 14.sp,
        modifier = Modifier
            .padding(horizontal = 24.dp)
            .padding(top = 6.dp, bottom = 12.dp)
    )
}

@Composable
private fun SettingsActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = FmColors.TextPrimary,
                fontSize = 16.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = FmColors.TextSecondary,
                fontSize = 13.sp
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
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            color = FmColors.TextPrimary,
            fontSize = 16.sp,
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp)
        )
        HyperOsSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun SettingsSwitchRowWithSubtitle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp)
        ) {
            Text(
                text = title,
                color = FmColors.TextPrimary,
                fontSize = 16.sp
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                color = FmColors.TextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        HyperOsSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

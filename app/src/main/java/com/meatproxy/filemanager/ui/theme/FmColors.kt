package com.meatproxy.filemanager.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class ThemeMode(val label: String) {
    SYSTEM("Follow system"),
    LIGHT("Light"),
    DARK("Dark")
}

@Immutable
data class FmColorPalette(
    val isDark: Boolean,
    val background: Color,
    val surfaceCard: Color,
    val surfaceCardPressed: Color,
    val searchFieldBg: Color,
    val toolbarButtonBg: Color,
    val bottomNavBg: Color,
    val bottomNavBorder: Color,
    val bottomNavSelected: Color,
    val bottomNavHighlight: Color,
    val popupSurface: Color,
    val popupRowPressed: Color,
    val dialogSurface: Color,
    val dialogCancelBg: Color,
    val placeholderBg: Color,
    val divider: Color,
    val popupDivider: Color,
    val unselectedChipBg: Color,
    val selectionBarBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textSectionHeader: Color,
    val textUnselectedChip: Color,
    val accentBlue: Color,
    val accentBlueButton: Color,
    val switchTrackOn: Color,
    val switchTrackOff: Color,
    val amberActive: Color,
    val amberBreadcrumbBg: Color,
    val amberBreadcrumbText: Color,
    val folderYellow: Color,
    val folderYellowDark: Color,
    val pdfRed: Color,
    val apkGreen: Color,
    val categoryDocs: Color,
    val categoryImages: Color,
    val categoryVideos: Color,
    val categoryMusic: Color,
    val categoryArchives: Color,
    val categoryApks: Color,
    val sourceCamera: Color,
    val sourceScreenshots: Color,
    val sourceRecorder: Color,
    val sourceInstagram: Color,
    val sourceGeneric: Color,
    val fastScrollerBg: Color,
    val fastScrollerIcon: Color,
    val dangerRed: Color
)

/**
 * Pure-black AMOLED HyperOS dark palette (FILE_MANAGER_UI_SPEC.md §1.2).
 */
val DarkFmPalette = FmColorPalette(
    isDark = true,
    background = Color(0xFF000000),
    surfaceCard = Color(0xFF242424),
    surfaceCardPressed = Color(0xFF303030),
    searchFieldBg = Color(0xFF1F1F1F),
    toolbarButtonBg = Color(0xFF161616),
    bottomNavBg = Color(0xE61C1C1C),
    bottomNavBorder = Color(0x1FFFFFFF),
    bottomNavSelected = Color(0xFF323232),
    bottomNavHighlight = Color(0x22FFFFFF),
    popupSurface = Color(0xE6222222),
    popupRowPressed = Color(0xFF383838),
    dialogSurface = Color(0xFF2A2A2A),
    dialogCancelBg = Color(0xFF3A3A3A),
    placeholderBg = Color(0xFF1E1E1E),
    divider = Color(0xFF1F1F1F),
    popupDivider = Color(0xFF3A3A3A),
    unselectedChipBg = Color(0xFF1C1C1C),
    selectionBarBg = Color(0xF51A1A1A),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF8E8E93),
    textSectionHeader = Color(0xFF919EB3),
    textUnselectedChip = Color(0xFF9A9A9F),
    accentBlue = Color(0xFF3580FC),
    accentBlueButton = Color(0xFF2F7BF5),
    switchTrackOn = Color(0xFF2F6BF0),
    switchTrackOff = Color(0xFF3C3C3C),
    amberActive = Color(0xFFF2B705),
    amberBreadcrumbBg = Color(0xFF3D3000),
    amberBreadcrumbText = Color(0xFFF2B705),
    folderYellow = Color(0xFFFFC62E),
    folderYellowDark = Color(0xFFE5AA17),
    pdfRed = Color(0xFFFA372D),
    apkGreen = Color(0xFF1BCD39),
    categoryDocs = Color(0xFFF2B705),
    categoryImages = Color(0xFF7B6CF6),
    categoryVideos = Color(0xFF6C6CF5),
    categoryMusic = Color(0xFFFF3B30),
    categoryArchives = Color(0xFF3580FC),
    categoryApks = Color(0xFF1BCD39),
    sourceCamera = Color(0xFF3A3A3C),
    sourceScreenshots = Color(0xFF7B6CF6),
    sourceRecorder = Color(0xFF2C2C2E),
    sourceInstagram = Color(0xFF3A3A3C),
    sourceGeneric = Color(0xFF343438),
    fastScrollerBg = Color(0xEE2C2C2E),
    fastScrollerIcon = Color(0xFFFFFFFF),
    dangerRed = Color(0xFFFF453A)
)

/**
 * HyperOS Light Theme palette sampled from Google Drive "Light theme" screenshot.
 */
val LightFmPalette = FmColorPalette(
    isDark = false,
    background = Color(0xFFF5F5F7),
    surfaceCard = Color(0xFFFFFFFF),
    surfaceCardPressed = Color(0xFFF0F0F5),
    searchFieldBg = Color(0xFFEBEBF0),
    toolbarButtonBg = Color(0xFFFFFFFF),
    bottomNavBg = Color(0xF2FFFFFF),
    bottomNavBorder = Color(0x14000000),
    bottomNavSelected = Color(0xFFE6E6EA),
    bottomNavHighlight = Color(0x66FFFFFF),
    popupSurface = Color(0xF0FFFFFF),
    popupRowPressed = Color(0xFFF2F2F7),
    dialogSurface = Color(0xFFFFFFFF),
    dialogCancelBg = Color(0xFFEBEBF0),
    placeholderBg = Color(0xFFE5E5EA),
    divider = Color(0xFFE5E5EA),
    popupDivider = Color(0xFFE8E8ED),
    unselectedChipBg = Color(0xFFEBEBF0),
    selectionBarBg = Color(0xFAFFFFFF),
    textPrimary = Color(0xFF111111),
    textSecondary = Color(0xFF8A8E96),
    textSectionHeader = Color(0xFF6E7785),
    textUnselectedChip = Color(0xFF636366),
    accentBlue = Color(0xFF3580FC),
    accentBlueButton = Color(0xFF2F7BF5),
    switchTrackOn = Color(0xFF2F6BF0),
    switchTrackOff = Color(0xFFD1D1D6),
    amberActive = Color(0xFFF2B705),
    amberBreadcrumbBg = Color(0xFFFFF3CC),
    amberBreadcrumbText = Color(0xFFC98A00),
    folderYellow = Color(0xFFFFC62E),
    folderYellowDark = Color(0xFFE5AA17),
    pdfRed = Color(0xFFFA372D),
    apkGreen = Color(0xFF1BCD39),
    categoryDocs = Color(0xFFF2B705),
    categoryImages = Color(0xFF7B6CF6),
    categoryVideos = Color(0xFF6C6CF5),
    categoryMusic = Color(0xFFFF3B30),
    categoryArchives = Color(0xFF3580FC),
    categoryApks = Color(0xFF1BCD39),
    sourceCamera = Color(0xFF8E95A1),
    sourceScreenshots = Color(0xFF7B6CF6),
    sourceRecorder = Color(0xFF1C1C1E),
    sourceInstagram = Color(0xFF6E6E73),
    sourceGeneric = Color(0xFF8E95A1),
    fastScrollerBg = Color(0xF5FFFFFF),
    fastScrollerIcon = Color(0xFF111111),
    dangerRed = Color(0xFFFF3B30)
)

val LocalFmColors = staticCompositionLocalOf { DarkFmPalette }

/**
 * Dynamic theme-aware accessor so all composables automatically adapt between Dark and Light themes.
 */
object FmColors {
    val isDark: Boolean @Composable @ReadOnlyComposable get() = LocalFmColors.current.isDark
    val Background: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.background
    val SurfaceCard: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.surfaceCard
    val SurfaceCardPressed: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.surfaceCardPressed
    val SearchFieldBg: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.searchFieldBg
    val ToolbarButtonBg: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.toolbarButtonBg
    val BottomNavBg: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.bottomNavBg
    val BottomNavBorder: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.bottomNavBorder
    val BottomNavSelected: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.bottomNavSelected
    val BottomNavHighlight: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.bottomNavHighlight
    val PopupSurface: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.popupSurface
    val PopupRowPressed: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.popupRowPressed
    val DialogSurface: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.dialogSurface
    val DialogCancelBg: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.dialogCancelBg
    val PlaceholderBg: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.placeholderBg
    val Divider: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.divider
    val PopupDivider: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.popupDivider
    val UnselectedChipBg: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.unselectedChipBg
    val SelectionBarBg: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.selectionBarBg

    val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.textPrimary
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.textSecondary
    val TextSectionHeader: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.textSectionHeader
    val TextUnselectedChip: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.textUnselectedChip

    val AccentBlue: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.accentBlue
    val AccentBlueButton: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.accentBlueButton
    val SwitchTrackOn: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.switchTrackOn
    val SwitchTrackOff: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.switchTrackOff

    val AmberActive: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.amberActive
    val AmberBreadcrumbBg: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.amberBreadcrumbBg
    val AmberBreadcrumbText: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.amberBreadcrumbText
    val FolderYellow: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.folderYellow
    val FolderYellowDark: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.folderYellowDark
    val PdfRed: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.pdfRed
    val ApkGreen: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.apkGreen

    val CategoryDocs: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.categoryDocs
    val CategoryImages: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.categoryImages
    val CategoryVideos: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.categoryVideos
    val CategoryMusic: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.categoryMusic
    val CategoryArchives: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.categoryArchives
    val CategoryApks: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.categoryApks

    val SourceCamera: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.sourceCamera
    val SourceScreenshots: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.sourceScreenshots
    val SourceRecorder: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.sourceRecorder
    val SourceInstagram: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.sourceInstagram
    val SourceGeneric: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.sourceGeneric

    val FastScrollerBg: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.fastScrollerBg
    val FastScrollerIcon: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.fastScrollerIcon
    val DangerRed: Color @Composable @ReadOnlyComposable get() = LocalFmColors.current.dangerRed
}

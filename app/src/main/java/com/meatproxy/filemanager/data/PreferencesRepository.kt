package com.meatproxy.filemanager.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.meatproxy.filemanager.data.model.DisplaySettings
import com.meatproxy.filemanager.data.model.RecentGroupBy
import com.meatproxy.filemanager.data.model.SortBy
import com.meatproxy.filemanager.data.model.SortConfig
import com.meatproxy.filemanager.data.model.SortOrder
import com.meatproxy.filemanager.data.model.ViewMode
import com.meatproxy.filemanager.ui.theme.ThemeMode
import com.meatproxy.filemanager.ui.theme.VisualStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.fileManagerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "file_manager_prefs"
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val VISUAL_STYLE = stringPreferencesKey("visual_style")
        val PERFORMANCE_MODE = booleanPreferencesKey("performance_mode")
        val HIDE_SYSTEM_AND_APP = booleanPreferencesKey("hide_system_and_app_files")
        val HIDE_ALBUMS_AND_SCREENSHOTS = booleanPreferencesKey("hide_albums_and_screenshots")
        val SHOW_HIDDEN_FILES = booleanPreferencesKey("show_hidden_files")

        val RECENT_VIEW_MODE = stringPreferencesKey("recent_view_mode")
        val RECENT_GROUP_BY = stringPreferencesKey("recent_group_by")

        val CATEGORY_VIEW_MODE = stringPreferencesKey("category_view_mode")
        val CATEGORY_SORT_BY = stringPreferencesKey("category_sort_by")
        val CATEGORY_SORT_ORDER = stringPreferencesKey("category_sort_order")

        val FAVORITE_PATHS = stringSetPreferencesKey("favorite_paths")
        val SAVED_SAF_TREES = stringSetPreferencesKey("saved_saf_trees")
        val SAVED_DRIVE_ACCOUNTS = stringSetPreferencesKey("saved_drive_accounts")
        val SAVED_MOUNTS = stringSetPreferencesKey("saved_mounts")
    }

    val themeMode: Flow<ThemeMode> = context.fileManagerDataStore.data.map { prefs ->
        prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM
    }

    val visualStyle: Flow<VisualStyle> = context.fileManagerDataStore.data.map { prefs ->
        prefs[Keys.VISUAL_STYLE]?.let { runCatching { VisualStyle.valueOf(it) }.getOrNull() }
            ?: VisualStyle.STANDARD
    }

    val performanceMode: Flow<Boolean> = context.fileManagerDataStore.data.map { prefs ->
        prefs[Keys.PERFORMANCE_MODE] ?: false
    }

    val displaySettings: Flow<DisplaySettings> = context.fileManagerDataStore.data.map { prefs ->
        DisplaySettings(
            hideSystemAndAppFiles = prefs[Keys.HIDE_SYSTEM_AND_APP] ?: false,
            hideAlbumsAndScreenshots = prefs[Keys.HIDE_ALBUMS_AND_SCREENSHOTS] ?: false,
            showHiddenFiles = prefs[Keys.SHOW_HIDDEN_FILES] ?: false
        )
    }

    val recentViewMode: Flow<ViewMode> = context.fileManagerDataStore.data.map { prefs ->
        prefs[Keys.RECENT_VIEW_MODE]?.let { runCatching { ViewMode.valueOf(it) }.getOrNull() }
            ?: ViewMode.GRID
    }

    val recentGroupBy: Flow<RecentGroupBy> = context.fileManagerDataStore.data.map { prefs ->
        prefs[Keys.RECENT_GROUP_BY]?.let { runCatching { RecentGroupBy.valueOf(it) }.getOrNull() }
            ?: RecentGroupBy.DATE
    }

    val sortConfig: Flow<SortConfig> = context.fileManagerDataStore.data.map { prefs ->
        SortConfig(
            viewMode = prefs[Keys.CATEGORY_VIEW_MODE]?.let { runCatching { ViewMode.valueOf(it) }.getOrNull() }
                ?: ViewMode.GRID,
            sortBy = prefs[Keys.CATEGORY_SORT_BY]?.let { runCatching { SortBy.valueOf(it) }.getOrNull() }
                ?: SortBy.TIME_MODIFIED,
            sortOrder = prefs[Keys.CATEGORY_SORT_ORDER]?.let { runCatching { SortOrder.valueOf(it) }.getOrNull() }
                ?: SortOrder.REVERSE
        )
    }

    val favoritePaths: Flow<Set<String>> = context.fileManagerDataStore.data.map { prefs ->
        prefs[Keys.FAVORITE_PATHS] ?: emptySet()
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.fileManagerDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setVisualStyle(style: VisualStyle) {
        context.fileManagerDataStore.edit { it[Keys.VISUAL_STYLE] = style.name }
    }

    suspend fun setPerformanceMode(enabled: Boolean) {
        context.fileManagerDataStore.edit { it[Keys.PERFORMANCE_MODE] = enabled }
    }

    suspend fun setHideSystemAndAppFiles(enabled: Boolean) {
        context.fileManagerDataStore.edit { it[Keys.HIDE_SYSTEM_AND_APP] = enabled }
    }

    suspend fun setHideAlbumsAndScreenshots(enabled: Boolean) {
        context.fileManagerDataStore.edit { it[Keys.HIDE_ALBUMS_AND_SCREENSHOTS] = enabled }
    }

    suspend fun setShowHiddenFiles(enabled: Boolean) {
        context.fileManagerDataStore.edit { it[Keys.SHOW_HIDDEN_FILES] = enabled }
    }

    suspend fun setRecentViewMode(mode: ViewMode) {
        context.fileManagerDataStore.edit { it[Keys.RECENT_VIEW_MODE] = mode.name }
    }

    suspend fun setRecentGroupBy(groupBy: RecentGroupBy) {
        context.fileManagerDataStore.edit { it[Keys.RECENT_GROUP_BY] = groupBy.name }
    }

    suspend fun setCategoryViewMode(mode: ViewMode) {
        context.fileManagerDataStore.edit { it[Keys.CATEGORY_VIEW_MODE] = mode.name }
    }

    suspend fun setCategorySortBy(sortBy: SortBy) {
        context.fileManagerDataStore.edit { it[Keys.CATEGORY_SORT_BY] = sortBy.name }
    }

    suspend fun setCategorySortOrder(order: SortOrder) {
        context.fileManagerDataStore.edit { it[Keys.CATEGORY_SORT_ORDER] = order.name }
    }

    suspend fun toggleFavorite(path: String) {
        context.fileManagerDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_PATHS]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(path)) {
                current.remove(path)
            }
            prefs[Keys.FAVORITE_PATHS] = current
        }
    }

    suspend fun addFavorites(paths: Collection<String>) {
        context.fileManagerDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_PATHS]?.toMutableSet() ?: mutableSetOf()
            current.addAll(paths)
            prefs[Keys.FAVORITE_PATHS] = current
        }
    }

    suspend fun removeFavorites(paths: Collection<String>) {
        context.fileManagerDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_PATHS]?.toMutableSet() ?: mutableSetOf()
            current.removeAll(paths.toSet())
            prefs[Keys.FAVORITE_PATHS] = current
        }
    }

    val savedSafTrees: Flow<Set<String>> = context.fileManagerDataStore.data.map { prefs ->
        prefs[Keys.SAVED_SAF_TREES] ?: emptySet()
    }

    suspend fun addSavedSafTree(entry: String) {
        val targetUri = entry.substringBefore("|")
        context.fileManagerDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_SAF_TREES]?.toMutableSet() ?: mutableSetOf()
            current.removeAll { it.substringBefore("|") == targetUri }
            current.add(entry)
            prefs[Keys.SAVED_SAF_TREES] = current
        }
    }

    suspend fun removeSavedSafTree(treeUri: String) {
        context.fileManagerDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_SAF_TREES]?.toMutableSet() ?: mutableSetOf()
            current.removeAll { it.substringBefore("|") == treeUri }
            prefs[Keys.SAVED_SAF_TREES] = current
        }
    }

    val savedDriveAccounts: Flow<Set<String>> = context.fileManagerDataStore.data.map { prefs ->
        prefs[Keys.SAVED_DRIVE_ACCOUNTS] ?: emptySet()
    }

    suspend fun addSavedDriveAccount(entry: String) {
        val email = entry.substringBefore("|").lowercase()
        context.fileManagerDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_DRIVE_ACCOUNTS]?.toMutableSet() ?: mutableSetOf()
            current.removeAll { it.substringBefore("|").lowercase() == email }
            current.add(entry)
            prefs[Keys.SAVED_DRIVE_ACCOUNTS] = current
        }
    }

    suspend fun removeSavedDriveAccount(email: String) {
        val target = email.lowercase()
        context.fileManagerDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_DRIVE_ACCOUNTS]?.toMutableSet() ?: mutableSetOf()
            current.removeAll { it.substringBefore("|").lowercase() == target }
            prefs[Keys.SAVED_DRIVE_ACCOUNTS] = current
        }
    }

    val savedMountsJson: Flow<Set<String>> = context.fileManagerDataStore.data.map { prefs ->
        prefs[Keys.SAVED_MOUNTS] ?: emptySet()
    }

    suspend fun saveMountJson(id: String, json: String) {
        context.fileManagerDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_MOUNTS]?.toMutableSet() ?: mutableSetOf()
            current.removeAll { it.contains("\"id\":\"$id\"") }
            current.add(json)
            prefs[Keys.SAVED_MOUNTS] = current
        }
    }

    suspend fun removeMountById(id: String) {
        context.fileManagerDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_MOUNTS]?.toMutableSet() ?: mutableSetOf()
            current.removeAll { it.contains("\"id\":\"$id\"") }
            prefs[Keys.SAVED_MOUNTS] = current
        }
    }
}

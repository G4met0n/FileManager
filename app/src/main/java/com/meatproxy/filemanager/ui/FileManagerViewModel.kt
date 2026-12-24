package com.meatproxy.filemanager.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.meatproxy.filemanager.FileManagerApp
import com.meatproxy.filemanager.data.model.ArchiveFilter
import com.meatproxy.filemanager.data.model.ClipboardAction
import com.meatproxy.filemanager.data.model.ClipboardState
import com.meatproxy.filemanager.data.model.DeletedItem
import com.meatproxy.filemanager.data.model.DisplaySettings
import com.meatproxy.filemanager.data.model.DocFilter
import com.meatproxy.filemanager.data.model.FileCategory
import com.meatproxy.filemanager.data.model.FileGroup
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.model.MusicFilter
import com.meatproxy.filemanager.data.model.RecentGroupBy
import com.meatproxy.filemanager.data.model.SortBy
import com.meatproxy.filemanager.data.model.SortConfig
import com.meatproxy.filemanager.data.model.SortOrder
import com.meatproxy.filemanager.data.model.SourceFolder
import com.meatproxy.filemanager.data.model.ViewMode
import com.meatproxy.filemanager.data.util.FileFormatters
import com.meatproxy.filemanager.ui.theme.ThemeMode
import com.meatproxy.filemanager.ui.theme.VisualStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class FileManagerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as FileManagerApp
    private val storage = app.storageRepository
    private val prefs = app.preferencesRepository
    private val trash = app.trashRepository

    val rootStoragePath: String get() = storage.rootStorageDir.absolutePath

    private val _hasPermission = MutableStateFlow(storage.hasAnyMediaPermission())
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    val themeMode: StateFlow<ThemeMode> = prefs.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    val visualStyle: StateFlow<VisualStyle> = prefs.visualStyle
        .stateIn(viewModelScope, SharingStarted.Eagerly, VisualStyle.STANDARD)

    val performanceMode: StateFlow<Boolean> = prefs.performanceMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val displaySettings: StateFlow<DisplaySettings> = prefs.displaySettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, DisplaySettings())

    val recentViewMode: StateFlow<ViewMode> = prefs.recentViewMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ViewMode.GRID)

    val recentGroupBy: StateFlow<RecentGroupBy> = prefs.recentGroupBy
        .stateIn(viewModelScope, SharingStarted.Eagerly, RecentGroupBy.DATE)

    val sortConfig: StateFlow<SortConfig> = prefs.sortConfig
        .stateIn(viewModelScope, SharingStarted.Eagerly, SortConfig())

    val favoritePaths: StateFlow<Set<String>> = prefs.favoritePaths
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    // In-memory Stale-While-Revalidate (SWR) caches for 0ms repeat navigation
    private val categoryCache = ConcurrentHashMap<FileCategory, List<FileItem>>()
    private var downloadsCache: List<FileItem>? = null
    private val sourceCache = ConcurrentHashMap<String, List<FileItem>>()
    private val folderCache = ConcurrentHashMap<String, List<FileItem>>()
    private var lastRecentSyncMs: Long = 0L

    // Recent state
    private val _recentFiles = MutableStateFlow<List<FileItem>>(emptyList())
    private val _isRecentLoading = MutableStateFlow(true)
    val isRecentLoading: StateFlow<Boolean> = _isRecentLoading.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    val recentGroups: StateFlow<List<FileGroup>> = combine(
        _recentFiles,
        recentGroupBy
    ) { files, groupBy ->
        when (groupBy) {
            RecentGroupBy.DATE -> FileFormatters.groupByDate(files, reverse = true)
            RecentGroupBy.FILE_SOURCE -> FileFormatters.groupByFileSource(files)
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Sources (local media + external DocumentsProviders / SAF trees)
    private val _sources = MutableStateFlow<List<SourceFolder>>(emptyList())
    val sources: StateFlow<List<SourceFolder>> = _sources.asStateFlow()

    private val _externalSources = MutableStateFlow<List<com.meatproxy.filemanager.data.ExternalSourceItem>>(emptyList())
    val externalSources: StateFlow<List<com.meatproxy.filemanager.data.ExternalSourceItem>> = _externalSources.asStateFlow()

    val savedSafTrees: StateFlow<Set<String>> = prefs.savedSafTrees
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val shizukuStatus = com.meatproxy.filemanager.data.shizuku.ShizukuManager.status
    val shizukuUid = com.meatproxy.filemanager.data.shizuku.ShizukuManager.uid
    val shizukuAppDirs = com.meatproxy.filemanager.data.shizuku.ShizukuManager.appDirs

    private val _googleDriveAccounts = MutableStateFlow<List<com.meatproxy.filemanager.data.drive.GoogleDriveAccount>>(emptyList())
    val googleDriveAccounts: StateFlow<List<com.meatproxy.filemanager.data.drive.GoogleDriveAccount>> = _googleDriveAccounts.asStateFlow()

    private val _savedMounts = MutableStateFlow<List<com.meatproxy.filemanager.data.mounts.SavedMountConfig>>(emptyList())
    val savedMounts: StateFlow<List<com.meatproxy.filemanager.data.mounts.SavedMountConfig>> = _savedMounts.asStateFlow()

    // Active Category / Downloads / Favorites / Source detail state
    private val _categoryFiles = MutableStateFlow<List<FileItem>>(emptyList())
    val categoryFiles: StateFlow<List<FileItem>> = _categoryFiles.asStateFlow()
    private val _isCategoryLoading = MutableStateFlow(false)
    val isCategoryLoading: StateFlow<Boolean> = _isCategoryLoading.asStateFlow()

    private val _docFilter = MutableStateFlow(DocFilter.ALL)
    val docFilter: StateFlow<DocFilter> = _docFilter.asStateFlow()

    private val _musicFilter = MutableStateFlow(MusicFilter.ALL)
    val musicFilter: StateFlow<MusicFilter> = _musicFilter.asStateFlow()

    private val _archiveFilter = MutableStateFlow(ArchiveFilter.ALL)
    val archiveFilter: StateFlow<ArchiveFilter> = _archiveFilter.asStateFlow()

    // Folder browser ("My phone")
    private val _currentFolderPath = MutableStateFlow(storage.rootStorageDir.absolutePath)
    val currentFolderPath: StateFlow<String> = _currentFolderPath.asStateFlow()

    private val _folderItems = MutableStateFlow<List<FileItem>>(emptyList())
    val folderItems: StateFlow<List<FileItem>> = _folderItems.asStateFlow()

    private val _isFolderLoading = MutableStateFlow(false)
    val isFolderLoading: StateFlow<Boolean> = _isFolderLoading.asStateFlow()

    // Search
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchCategory = MutableStateFlow<FileCategory?>(null)
    val searchCategory: StateFlow<FileCategory?> = _searchCategory.asStateFlow()

    private val _searchSource = MutableStateFlow<SourceFolder?>(null)
    val searchSource: StateFlow<SourceFolder?> = _searchSource.asStateFlow()

    private val _searchFoldersOnly = MutableStateFlow(false)
    val searchFoldersOnly: StateFlow<Boolean> = _searchFoldersOnly.asStateFlow()

    private val _searchResults = MutableStateFlow<List<FileItem>>(emptyList())
    val searchResults: StateFlow<List<FileItem>> = _searchResults.asStateFlow()

    private val _searchInsideFiles = MutableStateFlow(false)
    val searchInsideFiles: StateFlow<Boolean> = _searchInsideFiles.asStateFlow()

    private val _searchUseRegex = MutableStateFlow(false)
    val searchUseRegex: StateFlow<Boolean> = _searchUseRegex.asStateFlow()

    private val _contentSearchResults = MutableStateFlow<List<com.meatproxy.filemanager.data.tools.ContentSearchMatch>>(emptyList())
    val contentSearchResults: StateFlow<List<com.meatproxy.filemanager.data.tools.ContentSearchMatch>> = _contentSearchResults.asStateFlow()

    private val _searchRegexError = MutableStateFlow<String?>(null)
    val searchRegexError: StateFlow<String?> = _searchRegexError.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private var searchJob: Job? = null
    private var categoryJob: Job? = null
    private var folderJob: Job? = null

    // Recently deleted
    private val _deletedItems = MutableStateFlow<List<DeletedItem>>(emptyList())
    val deletedItems: StateFlow<List<DeletedItem>> = _deletedItems.asStateFlow()

    private val _isTrashLoading = MutableStateFlow(false)
    val isTrashLoading: StateFlow<Boolean> = _isTrashLoading.asStateFlow()

    // Multi-selection & clipboard
    private val _selectedPaths = MutableStateFlow<Set<String>>(emptySet())
    val selectedPaths: StateFlow<Set<String>> = _selectedPaths.asStateFlow()

    private val _clipboard = MutableStateFlow<ClipboardState?>(null)
    val clipboard: StateFlow<ClipboardState?> = _clipboard.asStateFlow()

    // Snackbar messages
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    init {
        viewModelScope.launch {
            displaySettings.collect { settings ->
                invalidateCaches()
                loadRecentInternal(settings, showSpinner = _recentFiles.value.isEmpty())
                _sources.value = storage.discoverSources(settings)
                if (_folderItems.value.isNotEmpty()) {
                    loadDirectoryInternal(File(_currentFolderPath.value), settings, showSpinner = false)
                }
            }
        }
        viewModelScope.launch {
            loadTrash()
        }
        com.meatproxy.filemanager.data.shizuku.ShizukuManager.init(app)
        viewModelScope.launch {
            savedSafTrees.collect { saved ->
                _externalSources.value = com.meatproxy.filemanager.data.SafRepository.discoverExternalSources(app, saved)
            }
        }
        viewModelScope.launch {
            prefs.savedDriveAccounts.collect { saved ->
                _googleDriveAccounts.value = com.meatproxy.filemanager.data.drive.GoogleDriveRepository.parseSavedAccounts(saved)
            }
        }
        viewModelScope.launch {
            prefs.savedMountsJson.collect { rawSet ->
                _savedMounts.value = rawSet.mapNotNull {
                    com.meatproxy.filemanager.data.mounts.SavedMountConfig.fromJson(it)
                }.sortedBy { it.displayName.lowercase() }
            }
        }
    }

    fun saveMount(config: com.meatproxy.filemanager.data.mounts.SavedMountConfig) {
        viewModelScope.launch {
            prefs.saveMountJson(config.id, config.toJson())
            _messages.tryEmit("Mounted ${config.displayName}")
        }
    }

    fun removeMount(config: com.meatproxy.filemanager.data.mounts.SavedMountConfig) {
        com.meatproxy.filemanager.data.mounts.MountCredentialStore.removeSecret(app, config.passwordSecretKey())
        com.meatproxy.filemanager.data.mounts.MountCredentialStore.removeSecret(app, config.sshKeySecretKey())
        com.meatproxy.filemanager.data.mounts.MountCredentialStore.removeSecret(app, config.oauthTokenSecretKey())
        viewModelScope.launch {
            prefs.removeMountById(config.id)
            _messages.tryEmit("Removed ${config.displayName}")
        }
    }

    fun requestShizukuPermission() {
        val ok = com.meatproxy.filemanager.data.shizuku.ShizukuManager.requestPermission()
        if (!ok) {
            _messages.tryEmit("Shizuku is not running. Start Shizuku app first, then tap again.")
        }
    }

    fun handleGoogleDriveRedirect(uri: android.net.Uri, onConnected: (String) -> Unit = {}) {
        viewModelScope.launch {
            _messages.tryEmit("Completing Google Drive sign-in…")
            com.meatproxy.filemanager.data.drive.GoogleDriveAuthManager
                .handleRedirectUri(app, uri)
                .fold(
                    onSuccess = { account ->
                        prefs.addSavedDriveAccount(
                            com.meatproxy.filemanager.data.drive.GoogleDriveRepository.encodeAccountEntry(account)
                        )
                        _messages.tryEmit("Connected Drive (${account.email})")
                        onConnected(account.email)
                    },
                    onFailure = { err ->
                        _messages.tryEmit(err.message ?: "Google Drive sign-in failed")
                    }
                )
        }
    }

    fun disconnectGoogleDrive(email: String) {
        com.meatproxy.filemanager.data.drive.GoogleDriveAuthManager.clearAccountCredentials(app, email)
        viewModelScope.launch {
            prefs.removeSavedDriveAccount(email)
            _messages.tryEmit("Disconnected Drive ($email)")
        }
    }

    fun refreshExternalSources() {
        _externalSources.value = com.meatproxy.filemanager.data.SafRepository.discoverExternalSources(
            app,
            savedSafTrees.value
        )
    }

    fun onSafTreeConnected(treeUri: android.net.Uri, fallbackLabel: String? = null, packageName: String = "") {
        runCatching {
            val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            app.contentResolver.takePersistableUriPermission(treeUri, flags)
        }.onFailure {
            runCatching {
                app.contentResolver.takePersistableUriPermission(
                    treeUri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        val title = fallbackLabel?.takeIf { it.isNotBlank() }
            ?: com.meatproxy.filemanager.data.SafRepository.extractReadableTreeName(treeUri)
        val entry = com.meatproxy.filemanager.data.SafRepository.encodeSavedTreeEntry(treeUri, title, packageName)
        viewModelScope.launch {
            prefs.addSavedSafTree(entry)
            _messages.tryEmit("Connected $title")
        }
    }

    fun disconnectSafTree(treeUriString: String) {
        runCatching {
            val uri = android.net.Uri.parse(treeUriString)
            app.contentResolver.releasePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        viewModelScope.launch {
            prefs.removeSavedSafTree(treeUriString)
            _messages.tryEmit("Folder disconnected")
        }
    }

    private fun invalidateCaches() {
        categoryCache.clear()
        downloadsCache = null
        sourceCache.clear()
        folderCache.clear()
    }

    /**
     * Called on Activity onResume(): never wipes visible UI or flashes loading spinner
     * unless permission state just changed or data has never loaded.
     */
    fun onAppResumed() {
        val hadPerm = _hasPermission.value
        val nowPerm = storage.hasAnyMediaPermission()
        _hasPermission.value = nowPerm
        refreshExternalSources()
        com.meatproxy.filemanager.data.shizuku.ShizukuManager.refreshStatus()

        val stale = System.currentTimeMillis() - lastRecentSyncMs > 5_000L
        if (nowPerm != hadPerm || _recentFiles.value.isEmpty() || stale) {
            viewModelScope.launch {
                val settings = displaySettings.value
                loadRecentInternal(settings, showSpinner = _recentFiles.value.isEmpty())
                _sources.value = storage.discoverSources(settings)
            }
        }
    }

    fun pullRefreshRecent() {
        viewModelScope.launch {
            _isRefreshing.value = true
            invalidateCaches()
            loadRecentInternal(displaySettings.value, showSpinner = false)
            delay(200)
            _isRefreshing.value = false
        }
    }

    private suspend fun loadRecentInternal(settings: DisplaySettings, showSpinner: Boolean) {
        if (showSpinner) _isRecentLoading.value = true
        _recentFiles.value = storage.loadRecentFiles(settings)
        lastRecentSyncMs = System.currentTimeMillis()
        _isRecentLoading.value = false
    }

    fun loadCategory(category: FileCategory) {
        _docFilter.value = DocFilter.ALL
        _musicFilter.value = MusicFilter.ALL
        _archiveFilter.value = ArchiveFilter.ALL
        clearSelection()
        categoryJob?.cancel()

        val cached = categoryCache[category]
        if (cached != null) {
            _categoryFiles.value = cached
            _isCategoryLoading.value = false
        } else {
            _categoryFiles.value = emptyList()
            _isCategoryLoading.value = true
        }

        categoryJob = viewModelScope.launch {
            val fresh = storage.loadCategoryFiles(category, displaySettings.value)
            categoryCache[category] = fresh
            _categoryFiles.value = fresh
            _isCategoryLoading.value = false
        }
    }

    fun loadDownloads() {
        clearSelection()
        categoryJob?.cancel()

        val cached = downloadsCache
        if (cached != null) {
            _categoryFiles.value = cached
            _isCategoryLoading.value = false
        } else {
            _categoryFiles.value = emptyList()
            _isCategoryLoading.value = true
        }

        categoryJob = viewModelScope.launch {
            val fresh = storage.loadDownloads(displaySettings.value)
            downloadsCache = fresh
            _categoryFiles.value = fresh
            _isCategoryLoading.value = false
        }
    }

    fun loadFavorites() {
        clearSelection()
        categoryJob?.cancel()
        categoryJob = viewModelScope.launch {
            _isCategoryLoading.value = _categoryFiles.value.isEmpty()
            _categoryFiles.value = storage.loadFavorites(favoritePaths.value, displaySettings.value)
            _isCategoryLoading.value = false
        }
    }

    fun loadSource(sourceId: String) {
        clearSelection()
        categoryJob?.cancel()

        val cached = sourceCache[sourceId]
        if (cached != null) {
            _categoryFiles.value = cached
            _isCategoryLoading.value = false
        } else {
            _categoryFiles.value = emptyList()
            _isCategoryLoading.value = true
        }

        categoryJob = viewModelScope.launch {
            val source = _sources.value.find { it.id == sourceId }
                ?: storage.discoverSources(displaySettings.value).find { it.id == sourceId }
            val fresh = if (source != null) {
                storage.loadSourceFiles(source, displaySettings.value)
            } else {
                emptyList()
            }
            sourceCache[sourceId] = fresh
            _categoryFiles.value = fresh
            _isCategoryLoading.value = false
        }
    }

    fun loadFolder(path: String) {
        clearSelection()
        _currentFolderPath.value = path
        folderJob?.cancel()

        val cached = folderCache[path]
        if (cached != null) {
            _folderItems.value = cached
            _isFolderLoading.value = false
        } else {
            _isFolderLoading.value = true
        }

        folderJob = viewModelScope.launch {
            loadDirectoryInternal(File(path), displaySettings.value, showSpinner = cached == null)
        }
    }

    private suspend fun loadDirectoryInternal(
        dir: File,
        settings: DisplaySettings,
        showSpinner: Boolean
    ) {
        if (showSpinner) _isFolderLoading.value = true
        val fresh = storage.loadDirectory(dir, settings)
        folderCache[dir.absolutePath] = fresh
        _folderItems.value = fresh
        _isFolderLoading.value = false
    }

    fun navigateUpFolder(): Boolean {
        val current = File(_currentFolderPath.value)
        val root = storage.rootStorageDir
        if (current.absolutePath == root.absolutePath) return false
        val parent = current.parentFile ?: return false
        if (!parent.absolutePath.startsWith(root.absolutePath)) return false
        loadFolder(parent.absolutePath)
        return true
    }

    fun createFolder(name: String, onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val result = storage.createFolder(File(_currentFolderPath.value), name)
            result.onSuccess {
                loadDirectoryInternal(File(_currentFolderPath.value), displaySettings.value, showSpinner = false)
                _messages.tryEmit("Folder created")
                onComplete(true)
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Failed to create folder")
                onComplete(false)
            }
        }
    }

    // View & Sort setters
    fun setRecentViewMode(mode: ViewMode) = viewModelScope.launch { prefs.setRecentViewMode(mode) }
    fun setRecentGroupBy(groupBy: RecentGroupBy) = viewModelScope.launch { prefs.setRecentGroupBy(groupBy) }
    fun setCategoryViewMode(mode: ViewMode) = viewModelScope.launch { prefs.setCategoryViewMode(mode) }
    fun setCategorySortBy(sortBy: SortBy) = viewModelScope.launch { prefs.setCategorySortBy(sortBy) }
    fun setCategorySortOrder(order: SortOrder) = viewModelScope.launch { prefs.setCategorySortOrder(order) }

    fun setDocFilter(filter: DocFilter) { _docFilter.value = filter }
    fun setMusicFilter(filter: MusicFilter) { _musicFilter.value = filter }
    fun setArchiveFilter(filter: ArchiveFilter) { _archiveFilter.value = filter }

    // Settings setters
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch {
        prefs.setThemeMode(mode)
    }

    fun setVisualStyle(style: VisualStyle) = viewModelScope.launch {
        prefs.setVisualStyle(style)
    }

    fun setPerformanceMode(enabled: Boolean) = viewModelScope.launch {
        prefs.setPerformanceMode(enabled)
    }

    fun setHideSystemAndAppFiles(enabled: Boolean) = viewModelScope.launch {
        prefs.setHideSystemAndAppFiles(enabled)
    }

    fun setHideAlbumsAndScreenshots(enabled: Boolean) = viewModelScope.launch {
        prefs.setHideAlbumsAndScreenshots(enabled)
    }

    fun setShowHiddenFiles(enabled: Boolean) = viewModelScope.launch {
        prefs.setShowHiddenFiles(enabled)
    }

    // Search
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
        triggerSearch()
    }

    fun selectSearchCategory(category: FileCategory?) {
        _searchCategory.value = category
        _searchSource.value = null
        _searchFoldersOnly.value = false
        triggerSearch()
    }

    fun selectSearchFoldersOnly() {
        _searchCategory.value = null
        _searchSource.value = null
        _searchFoldersOnly.value = true
        triggerSearch()
    }

    fun selectSearchSource(source: SourceFolder?) {
        _searchSource.value = source
        _searchCategory.value = null
        _searchFoldersOnly.value = false
        triggerSearch()
    }

    fun setSearchInsideFiles(enabled: Boolean) {
        _searchInsideFiles.value = enabled
        triggerSearch()
    }

    fun setSearchUseRegex(enabled: Boolean) {
        _searchUseRegex.value = enabled
        triggerSearch()
    }

    fun clearSearch() {
        searchJob?.cancel()
        _searchQuery.value = ""
        _searchCategory.value = null
        _searchSource.value = null
        _searchFoldersOnly.value = false
        _searchResults.value = emptyList()
        _contentSearchResults.value = emptyList()
        _searchRegexError.value = null
        _isSearching.value = false
    }

    private fun triggerSearch() {
        searchJob?.cancel()
        _searchRegexError.value = null
        val q = _searchQuery.value.trim()
        val inside = _searchInsideFiles.value
        val useRegex = _searchUseRegex.value

        if (inside) {
            _searchResults.value = emptyList()
            _contentSearchResults.value = emptyList()
            if (q.isEmpty()) {
                _isSearching.value = false
                return
            }
            if (useRegex && runCatching { Regex(q) }.isFailure) {
                _searchRegexError.value = "Invalid regex pattern"
                _isSearching.value = false
                return
            }
            searchJob = viewModelScope.launch {
                _isSearching.value = true
                delay(180)
                val acc = mutableListOf<com.meatproxy.filemanager.data.tools.ContentSearchMatch>()
                com.meatproxy.filemanager.data.tools.ContentSearchEngine.searchContents(
                    context = app,
                    rootDir = storage.rootStorageDir,
                    query = q,
                    useRegex = useRegex
                ).collect { match ->
                    acc.add(match)
                    _contentSearchResults.value = acc.toList()
                }
                _isSearching.value = false
            }
            return
        }

        _contentSearchResults.value = emptyList()
        val hasCriteria = q.isNotEmpty() ||
            _searchCategory.value != null ||
            _searchSource.value != null ||
            _searchFoldersOnly.value
        if (!hasCriteria) {
            _searchResults.value = emptyList()
            _isSearching.value = false
            return
        }

        val compiledRegex = if (useRegex && q.isNotEmpty()) {
            runCatching { Regex(q, RegexOption.IGNORE_CASE) }.getOrNull() ?: run {
                _searchRegexError.value = "Invalid regex pattern"
                _searchResults.value = emptyList()
                _isSearching.value = false
                return
            }
        } else null

        searchJob = viewModelScope.launch {
            _isSearching.value = true
            delay(120)
            val raw = storage.searchFiles(
                query = if (useRegex) "" else q,
                categoryFilter = _searchCategory.value,
                sourceFilter = _searchSource.value,
                foldersOnly = _searchFoldersOnly.value,
                settings = displaySettings.value
            )
            _searchResults.value = if (compiledRegex != null) {
                raw.filter { compiledRegex.containsMatchIn(it.name) }
            } else raw
            _isSearching.value = false
        }
    }

    // File open & operations
    fun openFile(item: FileItem) {
        if (item.isDirectory) {
            loadFolder(item.path)
            return
        }
        val opened = storage.openFile(File(item.path))
        if (!opened) {
            _messages.tryEmit("No app found to open ${item.name}")
        }
    }

    // Selection mode
    fun toggleSelection(path: String) {
        val current = _selectedPaths.value.toMutableSet()
        if (!current.add(path)) {
            current.remove(path)
        }
        _selectedPaths.value = current
    }

    fun selectPaths(paths: Collection<String>) {
        _selectedPaths.value = _selectedPaths.value + paths
    }

    fun deselectPaths(paths: Collection<String>) {
        _selectedPaths.value = _selectedPaths.value - paths.toSet()
    }

    fun replaceSelection(paths: Set<String>) {
        _selectedPaths.value = paths
    }

    fun clearSelection() {
        _selectedPaths.value = emptySet()
    }

    fun copySelectedToClipboard() {
        val selected = _selectedPaths.value.toList()
        if (selected.isEmpty()) return
        val cm = app.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
        if (cm == null) {
            _messages.tryEmit("Clipboard unavailable")
            return
        }
        val files = selected.map { File(it) }.filter { it.exists() }
        if (files.isEmpty()) return

        val regularFiles = files.filter { !it.isDirectory }
        val result = runCatching {
            if (regularFiles.isNotEmpty()) {
                val authority = "${app.packageName}.fileprovider"
                val firstUri = androidx.core.content.FileProvider.getUriForFile(app, authority, regularFiles.first())
                val clip = android.content.ClipData.newUri(
                    app.contentResolver,
                    regularFiles.first().name,
                    firstUri
                )
                for (i in 1 until regularFiles.size) {
                    val uri = androidx.core.content.FileProvider.getUriForFile(app, authority, regularFiles[i])
                    clip.addItem(android.content.ClipData.Item(uri))
                }
                cm.setPrimaryClip(clip)
            } else {
                val text = files.joinToString("\n") { it.absolutePath }
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Copied paths", text))
            }
        }
        if (result.isSuccess) {
            val count = if (regularFiles.isNotEmpty()) regularFiles.size else files.size
            val label = if (count == 1) "1 item" else "$count items"
            _messages.tryEmit("Copied $label to clipboard")
            clearSelection()
        } else {
            _messages.tryEmit("Could not copy to clipboard")
        }
    }

    fun shareSelectedFiles() {
        val selected = _selectedPaths.value.toList()
        if (selected.isEmpty()) return
        val regularFiles = selected.map { File(it) }.filter { it.exists() && !it.isDirectory }
        if (regularFiles.isEmpty()) {
            _messages.tryEmit("Folders can't be shared directly — compress to an archive first")
            return
        }
        val authority = "${app.packageName}.fileprovider"
        val result = runCatching {
            val uris = ArrayList<android.net.Uri>(regularFiles.size)
            for (file in regularFiles) {
                uris.add(androidx.core.content.FileProvider.getUriForFile(app, authority, file))
            }
            val mimeType = if (regularFiles.size == 1) {
                val ext = regularFiles.first().extension.lowercase()
                android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
            } else {
                "*/*"
            }
            val shareIntent = if (uris.size == 1) {
                android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(android.content.Intent.EXTRA_STREAM, uris.first())
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            } else {
                android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).apply {
                    type = mimeType
                    putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, uris)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            val chooser = android.content.Intent.createChooser(shareIntent, "Share").apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(chooser)
        }
        if (result.isSuccess) {
            clearSelection()
        } else {
            _messages.tryEmit("Could not share selected file(s)")
        }
    }

    fun toggleSelectedFavorites() {
        val selected = _selectedPaths.value.toList()
        if (selected.isEmpty()) return
        viewModelScope.launch {
            val currentFavs = favoritePaths.value
            val allFav = selected.all { it in currentFavs }
            if (allFav) {
                prefs.removeFavorites(selected)
                _messages.tryEmit("Removed from Favorites")
            } else {
                prefs.addFavorites(selected)
                _messages.tryEmit("Added to Favorites")
            }
            clearSelection()
        }
    }

    fun deleteSelectedToTrash(onReload: () -> Unit = {}) {
        val selected = _selectedPaths.value.toList()
        if (selected.isEmpty()) return
        viewModelScope.launch {
            var moved = 0
            for (path in selected) {
                if (trash.moveToTrash(File(path))) {
                    moved++
                }
            }
            prefs.removeFavorites(selected)
            invalidateCaches()
            clearSelection()
            loadRecentInternal(displaySettings.value, showSpinner = false)
            loadDirectoryInternal(File(_currentFolderPath.value), displaySettings.value, showSpinner = false)
            loadTrash()
            onReload()
            _messages.tryEmit(if (moved == 1) "Moved 1 item to Recently deleted" else "Moved $moved items to Recently deleted")
        }
    }

    fun renameSelected(newName: String, onReload: () -> Unit = {}) {
        val path = _selectedPaths.value.firstOrNull() ?: return
        viewModelScope.launch {
            val result = storage.renameFile(File(path), newName)
            result.onSuccess {
                invalidateCaches()
                clearSelection()
                loadRecentInternal(displaySettings.value, showSpinner = false)
                loadDirectoryInternal(File(_currentFolderPath.value), displaySettings.value, showSpinner = false)
                onReload()
                _messages.tryEmit("Renamed")
            }.onFailure { err ->
                _messages.tryEmit(err.message ?: "Rename failed")
            }
        }
    }

    fun startClipboard(action: ClipboardAction) {
        val paths = _selectedPaths.value.toList()
        if (paths.isEmpty()) return
        _clipboard.value = ClipboardState(paths = paths, action = action)
        clearSelection()
        _messages.tryEmit(
            if (action == ClipboardAction.COPY) "Navigate to a folder and tap Paste to copy"
            else "Navigate to a folder and tap Paste to move"
        )
    }

    fun pasteClipboardHere() {
        val clip = _clipboard.value ?: return
        val targetDir = File(_currentFolderPath.value)
        viewModelScope.launch {
            val count = when (clip.action) {
                ClipboardAction.COPY -> storage.copyFiles(clip.paths, targetDir)
                ClipboardAction.MOVE -> storage.moveFiles(clip.paths, targetDir)
            }
            _clipboard.value = null
            invalidateCaches()
            loadDirectoryInternal(targetDir, displaySettings.value, showSpinner = false)
            loadRecentInternal(displaySettings.value, showSpinner = false)
            val verb = if (clip.action == ClipboardAction.COPY) "Copied" else "Moved"
            _messages.tryEmit("$verb $count item(s)")
        }
    }

    fun cancelClipboard() {
        _clipboard.value = null
    }

    // Trash operations
    fun loadTrash() {
        viewModelScope.launch {
            _isTrashLoading.value = _deletedItems.value.isEmpty()
            _deletedItems.value = trash.loadDeletedItems()
            _isTrashLoading.value = false
        }
    }

    fun restoreDeletedItems(ids: Set<String>) {
        viewModelScope.launch {
            val targets = _deletedItems.value.filter { it.id in ids }
            var count = 0
            for (item in targets) {
                if (trash.restore(item)) count++
            }
            invalidateCaches()
            loadTrash()
            loadRecentInternal(displaySettings.value, showSpinner = false)
            _messages.tryEmit("Restored $count item(s)")
        }
    }

    fun permanentlyDeleteItems(ids: Set<String>) {
        viewModelScope.launch {
            val targets = _deletedItems.value.filter { it.id in ids }
            for (item in targets) {
                trash.deletePermanently(item)
            }
            loadTrash()
            _messages.tryEmit("Deleted permanently")
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            trash.emptyTrash()
            loadTrash()
            _messages.tryEmit("Recently deleted items emptied")
        }
    }

    fun deletePathsToTrash(paths: List<String>, onDone: () -> Unit = {}) {
        if (paths.isEmpty()) return
        viewModelScope.launch {
            var moved = 0
            for (path in paths) {
                if (trash.moveToTrash(File(path))) moved++
            }
            prefs.removeFavorites(paths)
            invalidateCaches()
            loadRecentInternal(displaySettings.value, showSpinner = false)
            loadTrash()
            _messages.tryEmit("Moved $moved item(s) to Recently deleted")
            onDone()
        }
    }

    fun notifyMessage(message: String) {
        _messages.tryEmit(message)
    }

    fun refreshAfterFileMutation() {
        viewModelScope.launch {
            invalidateCaches()
            loadRecentInternal(displaySettings.value, showSpinner = false)
            loadDirectoryInternal(File(_currentFolderPath.value), displaySettings.value, showSpinner = false)
        }
    }
}

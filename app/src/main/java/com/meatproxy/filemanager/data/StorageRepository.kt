package com.meatproxy.filemanager.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.meatproxy.filemanager.data.model.DisplaySettings
import com.meatproxy.filemanager.data.model.FileCategory
import com.meatproxy.filemanager.data.model.FileItem
import com.meatproxy.filemanager.data.model.SourceFolder
import com.meatproxy.filemanager.data.model.SourceKind
import com.meatproxy.filemanager.data.util.FileFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * High-performance offline storage repository:
 * - Uses direct MediaStore SQL queries (< 30 ms) without per-row File.exists() FUSE syscalls.
 * - Eliminates synchronous PackageManager.getPackageArchiveInfo() APK parsing from scan loops.
 * - Pre-computes formattedSize, middle-ellipsized names, and duration strings on Dispatchers.IO.
 */
class StorageRepository(private val context: Context) {

    val rootStorageDir: File
        get() = Environment.getExternalStorageDirectory()

    val downloadsDir: File
        get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    private val rootPathPrefix: String by lazy { rootStorageDir.absolutePath }

    fun hasFullStoragePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasAnyMediaPermission(): Boolean {
        if (hasFullStoragePermission()) return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }

    suspend fun loadRecentFiles(settings: DisplaySettings, limit: Int = 240): List<FileItem> =
        withContext(Dispatchers.IO) {
            val byPath = LinkedHashMap<String, FileItem>(limit * 2)

            // Single fast MediaStore SQLite query (zero per-row FUSE syscalls)
            queryMediaStoreFiles(
                selection = baseMediaStoreSelection(),
                selectionArgs = null,
                limit = limit * 2
            ).forEach { item ->
                byPath[item.path] = item
            }

            // Lightweight single-level check of Downloads & Documents for non-indexed files (e.g. .apkm/.sql)
            if (hasFullStoragePermission()) {
                val quickDirs = listOf(downloadsDir, File(rootStorageDir, "Documents"))
                for (dir in quickDirs) {
                    val files = dir.listFiles() ?: continue
                    for (file in files) {
                        if (file.isFile && !byPath.containsKey(file.absolutePath)) {
                            byPath[file.absolutePath] = toFileItem(file)
                        }
                    }
                }
            }

            byPath.values
                .filter { passesSettings(it, settings) }
                .sortedByDescending { it.lastModifiedMs }
                .take(limit)
        }

    suspend fun loadCategoryFiles(
        category: FileCategory,
        settings: DisplaySettings
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val raw: List<FileItem> = when (category) {
            FileCategory.IMAGES -> queryMediaStoreImages()
            FileCategory.VIDEOS -> queryMediaStoreVideos()
            FileCategory.MUSIC -> queryMediaStoreAudio()
            FileCategory.DOCS -> queryMediaStoreByExtensions(FileItem.DOC_EXTENSIONS)
            FileCategory.ARCHIVES -> queryMediaStoreByExtensions(FileItem.ARCHIVE_EXTENSIONS)
            FileCategory.APKS -> queryMediaStoreByExtensions(FileItem.APK_EXTENSIONS)
        }

        // For APKs / Archives / Docs, also include any unindexed files directly in Downloads (fast 1-level list)
        val merged = if (category in setOf(FileCategory.DOCS, FileCategory.ARCHIVES, FileCategory.APKS) && hasFullStoragePermission()) {
            val map = LinkedHashMap<String, FileItem>(raw.size + 32)
            raw.forEach { map[it.path] = it }
            downloadsDir.listFiles()?.forEach { file ->
                if (file.isFile && !map.containsKey(file.absolutePath)) {
                    val item = toFileItem(file)
                    if (matchesCategory(item, category)) {
                        map[item.path] = item
                    }
                }
            }
            map.values.toList()
        } else {
            raw
        }

        merged
            .filter { passesSettings(it, settings) }
            .sortedByDescending { it.lastModifiedMs }
    }

    suspend fun loadDownloads(settings: DisplaySettings): List<FileItem> =
        withContext(Dispatchers.IO) {
            val dir = downloadsDir
            val files = dir.listFiles()
            if (files != null && files.isNotEmpty()) {
                return@withContext files.asSequence()
                    .filter { it.isFile }
                    .map { toFileItem(it, sourceOverride = "Downloads") }
                    .filter { passesSettings(it, settings) }
                    .sortedByDescending { it.lastModifiedMs }
                    .toList()
            }
            // Fallback to MediaStore when scoped storage restricts direct listing
            queryMediaStoreFiles(
                selection = "${baseMediaStoreSelection()} AND ${MediaStore.Files.FileColumns.DATA} LIKE ?",
                selectionArgs = arrayOf("%/Download/%"),
                limit = 500
            ).filter { passesSettings(it, settings) }
        }

    suspend fun loadDirectory(
        directory: File,
        settings: DisplaySettings
    ): List<FileItem> = withContext(Dispatchers.IO) {
        if (!directory.exists() || !directory.isDirectory) return@withContext emptyList()
        val children = directory.listFiles() ?: return@withContext emptyList()
        children.asSequence()
            .map { toFileItem(it) }
            .filter { passesSettings(it, settings, ignoreAlbumFilter = true) }
            .sortedWith(
                compareByDescending<FileItem> { it.isDirectory }
                    .thenBy { it.name.lowercase(Locale.US) }
            )
            .toList()
    }

    suspend fun loadFavorites(
        favoritePaths: Set<String>,
        settings: DisplaySettings
    ): List<FileItem> = withContext(Dispatchers.IO) {
        favoritePaths.mapNotNull { path ->
            val file = File(path)
            if (file.exists()) toFileItem(file) else null
        }.filter { passesSettings(it, settings, ignoreAlbumFilter = true) }
            .sortedByDescending { it.lastModifiedMs }
    }

    suspend fun discoverSources(settings: DisplaySettings): List<SourceFolder> =
        withContext(Dispatchers.IO) {
            val root = rootStorageDir
            val candidates = listOf(
                SourceFolder(
                    id = "camera",
                    displayName = "Camera",
                    paths = listOf(File(root, "DCIM/Camera").absolutePath),
                    kind = SourceKind.CAMERA
                ),
                SourceFolder(
                    id = "screenshots",
                    displayName = "Screenshots & screen recordings",
                    paths = listOf(
                        File(root, "DCIM/Screenshots").absolutePath,
                        File(root, "Pictures/Screenshots").absolutePath,
                        File(root, "DCIM/ScreenRecorder").absolutePath,
                        File(root, "Movies/Screenrecords").absolutePath
                    ),
                    kind = SourceKind.SCREENSHOTS
                ),
                SourceFolder(
                    id = "recorder",
                    displayName = "Recorder",
                    paths = listOf(
                        File(root, "Recordings").absolutePath,
                        File(root, "MIUI/sound_recorder").absolutePath,
                        File(root, "Sounds").absolutePath
                    ),
                    kind = SourceKind.RECORDER
                ),
                SourceFolder(
                    id = "instagram",
                    displayName = "Instagram",
                    paths = listOf(
                        File(root, "Pictures/Instagram").absolutePath,
                        File(root, "Movies/Instagram").absolutePath
                    ),
                    kind = SourceKind.INSTAGRAM
                ),
                SourceFolder(
                    id = "transfers",
                    displayName = "Transfers",
                    paths = listOf(
                        File(root, "Download/QuickShare").absolutePath,
                        File(root, "Download/NearbyShare").absolutePath,
                        File(root, "Bluetooth").absolutePath
                    ),
                    kind = SourceKind.TRANSFERS
                )
            )

            val discovered = mutableListOf<SourceFolder>()
            for (candidate in candidates) {
                if (settings.hideAlbumsAndScreenshots && candidate.kind == SourceKind.SCREENSHOTS) {
                    continue
                }
                val isCoreSource = candidate.kind in setOf(
                    SourceKind.CAMERA,
                    SourceKind.SCREENSHOTS,
                    SourceKind.RECORDER,
                    SourceKind.INSTAGRAM
                )
                val hasEntries = if (isCoreSource) {
                    true
                } else {
                    candidate.paths.any { path ->
                        val dir = File(path)
                        dir.isDirectory && (dir.list()?.isNotEmpty() == true)
                    }
                }
                if (hasEntries) {
                    discovered.add(candidate)
                }
            }
            discovered
        }

    suspend fun loadSourceFiles(
        source: SourceFolder,
        settings: DisplaySettings
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val likePatterns = when (source.kind) {
            SourceKind.CAMERA -> listOf("%/DCIM/Camera/%")
            SourceKind.SCREENSHOTS -> listOf("%/Screenshots/%", "%/ScreenRecorder/%", "%/Screenrecords/%")
            SourceKind.RECORDER -> listOf("%/Recordings/%", "%/sound_recorder/%", "%/Sounds/%")
            SourceKind.INSTAGRAM -> listOf("%/Instagram/%")
            SourceKind.TRANSFERS -> listOf("%/QuickShare/%", "%/NearbyShare/%", "%/Bluetooth/%")
            SourceKind.GENERIC -> source.paths.map { "$it/%" }
        }
        val whereClause = likePatterns.joinToString(" OR ") { "${MediaStore.Files.FileColumns.DATA} LIKE ?" }
        val mediaItems = queryMediaStoreFiles(
            selection = "${baseMediaStoreSelection()} AND ($whereClause)",
            selectionArgs = likePatterns.toTypedArray(),
            limit = 600
        ).map { it.copy(sourceName = source.displayName) }

        if (mediaItems.isNotEmpty()) {
            return@withContext mediaItems
                .filter { passesSettings(it, settings, ignoreAlbumFilter = true) }
                .sortedByDescending { it.lastModifiedMs }
        }

        // Fallback to direct 1-level folder listing if MediaStore hasn't indexed them
        val results = LinkedHashMap<String, FileItem>()
        for (dirPath in source.paths) {
            val dir = File(dirPath)
            dir.listFiles()?.forEach { file ->
                if (file.isFile) {
                    results[file.absolutePath] = toFileItem(file, sourceOverride = source.displayName)
                }
            }
        }
        results.values
            .filter { passesSettings(it, settings, ignoreAlbumFilter = true) }
            .sortedByDescending { it.lastModifiedMs }
    }

    suspend fun searchFiles(
        query: String,
        categoryFilter: FileCategory?,
        sourceFilter: SourceFolder?,
        foldersOnly: Boolean,
        settings: DisplaySettings
    ): List<FileItem> = withContext(Dispatchers.IO) {
        val trimmed = query.trim().lowercase(Locale.US)
        if (trimmed.isEmpty() && categoryFilter == null && sourceFilter == null && !foldersOnly) {
            return@withContext emptyList()
        }

        if (foldersOnly) {
            return@withContext searchFoldersFast(trimmed, settings)
        }

        val candidates: List<FileItem> = when {
            sourceFilter != null -> loadSourceFiles(sourceFilter, settings)
            categoryFilter != null -> loadCategoryFiles(categoryFilter, settings)
            else -> {
                queryMediaStoreFiles(
                    selection = "${baseMediaStoreSelection()} AND ${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?",
                    selectionArgs = arrayOf("%$trimmed%"),
                    limit = 200
                )
            }
        }

        candidates.asSequence()
            .filter { item ->
                val passesQuery = trimmed.isEmpty() || item.name.lowercase(Locale.US).contains(trimmed)
                passesQuery && passesSettings(item, settings, ignoreAlbumFilter = sourceFilter != null)
            }
            .sortedWith(
                compareByDescending<FileItem> { it.isDirectory }
                    .thenByDescending { it.lastModifiedMs }
            )
            .take(200)
            .toList()
    }

    private fun searchFoldersFast(trimmedQuery: String, settings: DisplaySettings): List<FileItem> {
        val root = rootStorageDir
        if (!root.exists() || !root.isDirectory) return emptyList()
        val found = mutableListOf<FileItem>()
        val queue = ArrayDeque<Pair<File, Int>>()
        queue.add(root to 0)
        var scanned = 0
        while (queue.isNotEmpty() && scanned < 600 && found.size < 150) {
            val (dir, depth) = queue.removeFirst()
            val children = dir.listFiles() ?: continue
            for (child in children) {
                if (!child.isDirectory) continue
                scanned++
                if (!settings.showHiddenFiles && child.name.startsWith(".")) continue
                if (settings.hideSystemAndAppFiles && isSystemOrAppPath(child.absolutePath)) continue
                if (trimmedQuery.isEmpty() || child.name.lowercase(Locale.US).contains(trimmedQuery)) {
                    found.add(toFileItem(child))
                }
                if (depth < 2 && child.name != "Android") {
                    queue.add(child to depth + 1)
                }
            }
        }
        return found.sortedBy { it.name.lowercase(Locale.US) }
    }

    suspend fun createFolder(parentDir: File, folderName: String): Result<File> =
        withContext(Dispatchers.IO) {
            val clean = folderName.trim()
            if (clean.isEmpty() || clean.contains('/') || clean.contains('\\')) {
                return@withContext Result.failure(IllegalArgumentException("Invalid folder name"))
            }
            val target = File(parentDir, clean)
            if (target.exists()) {
                return@withContext Result.failure(IllegalStateException("Folder already exists"))
            }
            if (target.mkdirs()) {
                Result.success(target)
            } else {
                Result.failure(IllegalStateException("Could not create folder"))
            }
        }

    suspend fun renameFile(file: File, newName: String): Result<File> =
        withContext(Dispatchers.IO) {
            val clean = newName.trim()
            if (clean.isEmpty() || clean.contains('/') || clean.contains('\\')) {
                return@withContext Result.failure(IllegalArgumentException("Invalid name"))
            }
            val target = File(file.parentFile ?: return@withContext Result.failure(IllegalStateException("No parent")), clean)
            if (target.exists()) {
                return@withContext Result.failure(IllegalStateException("A file with that name already exists"))
            }
            if (file.renameTo(target)) {
                Result.success(target)
            } else {
                Result.failure(IllegalStateException("Rename failed"))
            }
        }

    suspend fun copyFiles(paths: List<String>, targetDir: File): Int = withContext(Dispatchers.IO) {
        var count = 0
        for (path in paths) {
            val src = File(path)
            if (!src.exists()) continue
            val dest = uniqueTarget(targetDir, src.name)
            val ok = runCatching {
                if (src.isDirectory) {
                    src.copyRecursively(dest, overwrite = false)
                } else {
                    src.copyTo(dest, overwrite = false)
                    true
                }
            }.getOrDefault(false)
            if (ok) count++
        }
        count
    }

    suspend fun moveFiles(paths: List<String>, targetDir: File): Int = withContext(Dispatchers.IO) {
        var count = 0
        for (path in paths) {
            val src = File(path)
            if (!src.exists()) continue
            val dest = uniqueTarget(targetDir, src.name)
            val ok = if (src.renameTo(dest)) {
                true
            } else {
                runCatching {
                    if (src.isDirectory) {
                        src.copyRecursively(dest, overwrite = false)
                    } else {
                        src.copyTo(dest, overwrite = false)
                    }
                    src.deleteRecursively()
                }.getOrDefault(false)
            }
            if (ok) count++
        }
        count
    }

    fun openFile(file: File): Boolean {
        if (!file.exists() || file.isDirectory) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val ext = file.extension.lowercase(Locale.US)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun baseMediaStoreSelection(): String {
        val base = "${MediaStore.Files.FileColumns.SIZE} > 0 AND ${MediaStore.Files.FileColumns.DATA} IS NOT NULL"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            "$base AND ${MediaStore.MediaColumns.IS_TRASHED} = 0 AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        } else {
            base
        }
    }

    private fun queryMediaStoreFiles(
        selection: String?,
        selectionArgs: Array<String>?,
        limit: Int
    ): List<FileItem> {
        val uri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Video.VideoColumns.DURATION
        )
        return queryCursor(
            uri = uri,
            baseContentUri = uri,
            projection = projection,
            selection = selection,
            selectionArgs = selectionArgs,
            sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC",
            limit = limit
        )
    }

    private fun queryMediaStoreByExtensions(extensions: Set<String>): List<FileItem> {
        val clauses = extensions.joinToString(" OR ") { "${MediaStore.Files.FileColumns.DATA} LIKE ?" }
        val args = extensions.map { "%.$it" }.toTypedArray()
        return queryMediaStoreFiles(
            selection = "${baseMediaStoreSelection()} AND ($clauses)",
            selectionArgs = args,
            limit = 800
        )
    }

    private fun queryMediaStoreImages(): List<FileItem> {
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.MIME_TYPE
        )
        return queryCursor(
            uri = uri,
            baseContentUri = uri,
            projection = projection,
            selection = baseMediaStoreSelection(),
            selectionArgs = null,
            sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC",
            limit = 1200
        )
    }

    private fun queryMediaStoreVideos(): List<FileItem> {
        val uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DURATION
        )
        return queryCursor(
            uri = uri,
            baseContentUri = uri,
            projection = projection,
            selection = baseMediaStoreSelection(),
            selectionArgs = null,
            sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC",
            limit = 800
        )
    }

    private fun queryMediaStoreAudio(): List<FileItem> {
        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DURATION
        )
        return queryCursor(
            uri = uri,
            baseContentUri = uri,
            projection = projection,
            selection = baseMediaStoreSelection(),
            selectionArgs = null,
            sortOrder = "${MediaStore.Audio.Media.DATE_MODIFIED} DESC",
            limit = 800
        )
    }

    private fun queryCursor(
        uri: Uri,
        baseContentUri: Uri,
        projection: Array<String>,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String,
        limit: Int
    ): List<FileItem> {
        val items = ArrayList<FileItem>(minOf(limit, 256))
        runCatching {
            context.contentResolver.query(uri, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val dataIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val modIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val mimeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val durIdx = cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)

                while (cursor.moveToNext() && items.size < limit) {
                    val path = if (dataIdx >= 0) cursor.getString(dataIdx) else null
                    if (path.isNullOrBlank()) continue

                    val name = (if (nameIdx >= 0) cursor.getString(nameIdx) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: path.substringAfterLast('/')
                    if (name.isBlank()) continue

                    val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                    if (size <= 0L) continue

                    val modSecs = if (modIdx >= 0) cursor.getLong(modIdx) else 0L
                    val modMs = if (modSecs > 0L) modSecs * 1000L else System.currentTimeMillis()
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                    val mime = (if (mimeIdx >= 0) cursor.getString(mimeIdx) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                        ?: "application/octet-stream"
                    val duration = if (durIdx >= 0) cursor.getLong(durIdx) else 0L

                    val rowId = if (idIdx >= 0) cursor.getLong(idIdx) else -1L
                    val itemUri = if (rowId >= 0L) {
                        val mediaBase = when {
                            mime.startsWith("image/") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                            mime.startsWith("video/") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            else -> baseContentUri
                        }
                        ContentUris.withAppendedId(mediaBase, rowId).toString()
                    } else null

                    items.add(
                        FileItem(
                            path = path,
                            name = name,
                            sizeBytes = size,
                            lastModifiedMs = modMs,
                            isDirectory = false,
                            mimeType = mime,
                            extension = ext,
                            sourceName = resolveSourceNameFromPath(path),
                            durationMs = duration,
                            isInstallableApk = ext == "apk",
                            isHidden = isHiddenPathString(name, path),
                            isSystemOrAppFile = isSystemOrAppPath(path),
                            isAlbumOrScreenshot = isAlbumOrScreenshotPath(path),
                            contentUri = itemUri,
                            formattedSize = FileFormatters.formatFileSize(size),
                            gridDisplayName = FileFormatters.middleEllipsize(name, maxChars = 22),
                            listDisplayName = FileFormatters.middleEllipsize(name, maxChars = 48),
                            formattedDuration = if (duration > 0L) FileFormatters.formatDuration(duration) else "0:00"
                        )
                    )
                }
            }
        }
        return items
    }

    fun toFileItem(file: File, sourceOverride: String? = null): FileItem {
        val isDir = file.isDirectory
        val name = file.name
        val path = file.absolutePath
        val ext = if (isDir) "" else name.substringAfterLast('.', "").lowercase(Locale.US)
        val mime = if (isDir) {
            "inode/directory"
        } else {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
        // Lightweight dir.list() returns String[] without allocating File objects
        val childCount = if (isDir) {
            file.list()?.count { !it.startsWith(".") } ?: 0
        } else 0
        val size = if (isDir) 0L else file.length()

        return FileItem(
            path = path,
            name = name,
            sizeBytes = size,
            lastModifiedMs = file.lastModified(),
            isDirectory = isDir,
            mimeType = mime,
            extension = ext,
            sourceName = sourceOverride ?: resolveSourceNameFromPath(path),
            childCount = childCount,
            isInstallableApk = !isDir && ext == "apk",
            isHidden = isHiddenPathString(name, path),
            isSystemOrAppFile = isSystemOrAppPath(path),
            isAlbumOrScreenshot = isAlbumOrScreenshotPath(path),
            formattedSize = if (isDir) "" else FileFormatters.formatFileSize(size),
            gridDisplayName = FileFormatters.middleEllipsize(name, maxChars = 22),
            listDisplayName = FileFormatters.middleEllipsize(name, maxChars = 48),
            formattedDuration = "0:00"
        )
    }

    private fun resolveSourceNameFromPath(path: String): String {
        val parentPath = path.substringBeforeLast('/', "")
        val rel = parentPath.removePrefix(rootPathPrefix).trimStart('/')
        if (rel.isEmpty()) return "Internal storage"
        val lower = rel.lowercase(Locale.US)
        return when {
            lower == "download" || lower.startsWith("download/") -> "Downloads"
            lower == "dcim/camera" -> "Camera"
            lower.contains("screenshot") || lower.contains("screenrecord") -> "Screenshots"
            lower.contains("instagram") -> "Instagram"
            lower.contains("recording") || lower.contains("sound_recorder") -> "Recorder"
            lower.contains("quickshare") || lower.contains("bluetooth") -> "Transfers"
            else -> parentPath.substringAfterLast('/')
        }
    }

    private fun matchesCategory(item: FileItem, category: FileCategory): Boolean {
        return when (category) {
            FileCategory.DOCS -> item.isDoc
            FileCategory.IMAGES -> item.isImage
            FileCategory.VIDEOS -> item.isVideo
            FileCategory.MUSIC -> item.isAudio
            FileCategory.ARCHIVES -> item.isArchive
            FileCategory.APKS -> item.isApk
        }
    }

    private fun passesSettings(
        item: FileItem,
        settings: DisplaySettings,
        ignoreAlbumFilter: Boolean = false
    ): Boolean {
        if (!settings.showHiddenFiles && item.isHidden) return false
        if (settings.hideSystemAndAppFiles && item.isSystemOrAppFile) return false
        if (!ignoreAlbumFilter && settings.hideAlbumsAndScreenshots && item.isAlbumOrScreenshot) return false
        return true
    }

    private fun isHiddenPathString(name: String, path: String): Boolean {
        return name.startsWith(".") || path.contains("/.")
    }

    private fun isSystemOrAppPath(path: String): Boolean {
        val lower = path.lowercase(Locale.US)
        return "/android/data/" in lower ||
            "/android/obb/" in lower ||
            "/android/media/" in lower ||
            lower.endsWith("/android") ||
            "/miui/" in lower ||
            "/.thumbnails/" in lower
    }

    private fun isAlbumOrScreenshotPath(path: String): Boolean {
        val lower = path.lowercase(Locale.US)
        return "/screenshots/" in lower ||
            "/screenrecorder/" in lower ||
            "/dcim/camera/" in lower ||
            "/pictures/" in lower
    }

    private fun uniqueTarget(parent: File, name: String): File {
        var candidate = File(parent, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(parent, "$base ($counter)$ext")
            counter++
        }
        return candidate
    }
}

package com.meatproxy.filemanager.data.model

import androidx.compose.runtime.Immutable

enum class FileCategory(val title: String) {
    DOCS("Docs"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    MUSIC("Music"),
    ARCHIVES("Archives"),
    APKS("APKs")
}

enum class DocFilter(val label: String) {
    ALL("All"),
    DOC("DOC"),
    XLS("XLS"),
    PDF("PDF"),
    PPT("PPT"),
    OTHER("Other")
}

enum class MusicFilter(val label: String) {
    ALL("All"),
    MP3("MP3"),
    OPUS("OPUS"),
    WAV("WAV"),
    FLAC("FLAC"),
    OTHER("Other")
}

enum class ArchiveFilter(val label: String) {
    ALL("All"),
    ZIP("ZIP"),
    RAR("RAR"),
    SEVEN_Z("7Z"),
    TAR("TAR"),
    OTHER("Other")
}

enum class ViewMode {
    GRID,
    LIST
}

enum class RecentGroupBy {
    DATE,
    FILE_SOURCE
}

enum class SortBy(val label: String) {
    NAME("Name"),
    SIZE("Size"),
    TIME_MODIFIED("Time modified"),
    TYPE("Type")
}

enum class SortOrder(val label: String) {
    FORWARD("Forward"),
    REVERSE("Reverse")
}

@Immutable
data class SortConfig(
    val viewMode: ViewMode = ViewMode.GRID,
    val sortBy: SortBy = SortBy.TIME_MODIFIED,
    val sortOrder: SortOrder = SortOrder.REVERSE
)

@Immutable
data class DisplaySettings(
    val hideSystemAndAppFiles: Boolean = false,
    val hideAlbumsAndScreenshots: Boolean = false,
    val showHiddenFiles: Boolean = false
)

enum class SourceKind {
    CAMERA,
    SCREENSHOTS,
    RECORDER,
    INSTAGRAM,
    TRANSFERS,
    GENERIC
}

@Immutable
data class SourceFolder(
    val id: String,
    val displayName: String,
    val paths: List<String>,
    val kind: SourceKind
)

@Immutable
data class FileItem(
    val path: String,
    val name: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val isDirectory: Boolean,
    val mimeType: String,
    val extension: String,
    val sourceName: String,
    val childCount: Int = 0,
    val durationMs: Long = 0L,
    val isInstallableApk: Boolean = false,
    val isHidden: Boolean = false,
    val isSystemOrAppFile: Boolean = false,
    val isAlbumOrScreenshot: Boolean = false,
    val contentUri: String? = null,
    val formattedSize: String = "",
    val gridDisplayName: String = "",
    val listDisplayName: String = "",
    val formattedDuration: String = ""
) {
    val isImage: Boolean
        get() = !isDirectory && (mimeType.startsWith("image/") || extension in IMAGE_EXTENSIONS)

    val isVideo: Boolean
        get() = !isDirectory && (mimeType.startsWith("video/") || extension in VIDEO_EXTENSIONS)

    val isAudio: Boolean
        get() = !isDirectory && (mimeType.startsWith("audio/") || extension in AUDIO_EXTENSIONS)

    val isPdf: Boolean
        get() = !isDirectory && extension == "pdf"

    val isApk: Boolean
        get() = !isDirectory && extension in APK_EXTENSIONS

    val isArchive: Boolean
        get() = !isDirectory && extension in ARCHIVE_EXTENSIONS

    val isDoc: Boolean
        get() = !isDirectory && extension in DOC_EXTENSIONS

    companion object {
        val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "dng", "raw", "avif")
        val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v", "ts", "flv")
        val AUDIO_EXTENSIONS = setOf("mp3", "opus", "wav", "flac", "aac", "m4a", "ogg", "wma", "amr")
        val DOC_EXTENSIONS = setOf(
            "pdf", "doc", "docx", "rtf", "odt", "txt", "md",
            "xls", "xlsx", "csv", "ods",
            "ppt", "pptx", "odp", "epub"
        )
        val ARCHIVE_EXTENSIONS = setOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "iso")
        val APK_EXTENSIONS = setOf("apk", "apkm", "xapk", "apks")
    }
}

@Immutable
data class FileGroup(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val totalCount: Int,
    val items: List<FileItem>,
    val sourcePath: String? = null
)

@Immutable
data class DeletedItem(
    val id: String,
    val originalPath: String,
    val trashPath: String,
    val name: String,
    val sizeBytes: Long,
    val deletedAtMs: Long,
    val isDirectory: Boolean,
    val mimeType: String,
    val extension: String,
    val daysLeft: Int
)

enum class ClipboardAction {
    COPY,
    MOVE
}

@Immutable
data class ClipboardState(
    val paths: List<String>,
    val action: ClipboardAction
)

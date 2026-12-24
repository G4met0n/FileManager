package com.meatproxy.filemanager.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

@Immutable
data class ExternalSourceItem(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val packageName: String,
    val authority: String,
    val connectedTreeUri: String? = null,
    val isGoogleDrive: Boolean = false
)

@Immutable
data class SafDocumentItem(
    val documentId: String,
    val uri: String,
    val name: String,
    val mimeType: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

object SafRepository {

    private val EXCLUDED_AUTHORITIES = setOf(
        "com.android.externalstorage.documents",
        "com.android.providers.downloads.documents",
        "com.android.providers.media.documents",
        "com.android.shell.documents",
        "com.android.mtp.documents",
        "com.android.documentsui.archives"
    )

    /**
     * Discovers installed third-party DocumentsProvider apps (Google Drive, Termux, SmartIDE,
     * Nextcloud, Dropbox, etc.) and merges them with any SAF folder trees the user has already
     * granted persistent access to.
     */
    fun discoverExternalSources(
        context: Context,
        savedTreeEntries: Set<String>
    ): List<ExternalSourceItem> {
        val pm = context.packageManager
        val intent = Intent(DocumentsContract.PROVIDER_INTERFACE)
        val providers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentContentProviders(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentContentProviders(intent, 0)
        }

        // Verify persisted SAF tree permissions still held by the OS
        val activePersistedUris = context.contentResolver.persistedUriPermissions
            .filter { it.isReadPermission }
            .map { it.uri.toString() }
            .toSet()

        // Parse saved entries formatted as "uri|title|authority|packageName"
        data class SavedTree(
            val uri: String,
            val title: String,
            val authority: String,
            val packageName: String
        )

        val connectedTrees = mutableListOf<SavedTree>()
        val seenUris = mutableSetOf<String>()
        for (entry in savedTreeEntries) {
            val parts = entry.split("|")
            if (parts.isNotEmpty()) {
                val uriStr = parts[0]
                if (uriStr in activePersistedUris && seenUris.add(uriStr)) {
                    val parsed = Uri.parse(uriStr)
                    val auth = parts.getOrNull(2).orEmpty().ifBlank { parsed.authority.orEmpty() }
                    val pkg = parts.getOrNull(3).orEmpty()
                    val title = parts.getOrNull(1).orEmpty().ifBlank {
                        extractReadableTreeName(parsed)
                    }
                    connectedTrees += SavedTree(uriStr, title, auth, pkg)
                }
            }
        }
        // Also include any persisted tree URI not yet in savedTreeEntries
        for (uriStr in activePersistedUris) {
            if (seenUris.add(uriStr)) {
                val parsed = Uri.parse(uriStr)
                val auth = parsed.authority.orEmpty()
                connectedTrees += SavedTree(
                    uri = uriStr,
                    title = extractReadableTreeName(parsed),
                    authority = auth,
                    packageName = ""
                )
            }
        }

        val results = mutableListOf<ExternalSourceItem>()
        val connectedAuthorities = connectedTrees.map { it.authority }.toSet()

        // 1. Add all connected SAF trees first (instant in-app browsing, e.g. Termux, SmartIDE)
        val providerByAuthority = providers
            .mapNotNull { ri -> ri.providerInfo?.let { it.authority to ri } }
            .toMap()

        for (tree in connectedTrees) {
            val ri = providerByAuthority[tree.authority]
            val pkg = tree.packageName.ifBlank { ri?.providerInfo?.packageName.orEmpty() }
            val appLabel = ri?.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() }
            val displayName = appLabel ?: tree.title
            val subtitle = if (appLabel != null && !appLabel.equals(tree.title, ignoreCase = true)) {
                tree.title
            } else {
                "Connected folder"
            }
            results += ExternalSourceItem(
                id = tree.uri,
                displayName = displayName,
                subtitle = subtitle,
                packageName = pkg,
                authority = tree.authority,
                connectedTreeUri = tree.uri,
                isGoogleDrive = tree.authority.contains("google.android.apps.docs", ignoreCase = true)
            )
        }

        // 2. Add discovered installed DocumentsProviders (Google Drive, Termux, SmartIDE, etc.)
        val seenAuthorities = mutableSetOf<String>()
        for (ri in providers) {
            val info = ri.providerInfo ?: continue
            val authority = info.authority ?: continue
            if (authority in EXCLUDED_AUTHORITIES) continue
            if (!seenAuthorities.add(authority)) continue
            if (authority in connectedAuthorities) continue

            val isDrive = authority.contains("google.android.apps.docs", ignoreCase = true)
            val label = ri.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() }
                ?: runCatching {
                    val appInfo = pm.getApplicationInfo(info.packageName, 0)
                    pm.getApplicationLabel(appInfo).toString()
                }.getOrDefault(authority)

            val subtitle = if (isDrive) {
                "Open files from Google Drive"
            } else {
                "Tap to connect folder"
            }

            results += ExternalSourceItem(
                id = "provider:$authority",
                displayName = label,
                subtitle = subtitle,
                packageName = info.packageName,
                authority = authority,
                connectedTreeUri = null,
                isGoogleDrive = isDrive
            )
        }

        return results.sortedWith(
            compareByDescending<ExternalSourceItem> { it.isGoogleDrive }
                .thenByDescending { it.connectedTreeUri != null }
                .thenBy { it.displayName.lowercase(Locale.US) }
        )
    }

    fun buildInitialUriHint(authority: String): Uri? {
        if (authority.isBlank()) return null
        return runCatching {
            DocumentsContract.buildRootsUri(authority)
        }.getOrNull()
    }

    fun extractReadableTreeName(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return treeUri.authority ?: "Folder"
        val afterColon = docId.substringAfter(':', docId)
        val trimmed = afterColon.trimEnd('/')
        val segment = trimmed.substringAfterLast('/', trimmed)
        return when {
            segment.isBlank() || segment == "primary" -> treeUri.authority ?: "Folder"
            segment == "home" && treeUri.authority?.contains("termux") == true -> "Termux home"
            else -> segment
        }
    }

    fun encodeSavedTreeEntry(uri: Uri, title: String, packageName: String): String {
        val safeTitle = title.replace("|", " ")
        val auth = uri.authority.orEmpty()
        return "${uri}|$safeTitle|$auth|$packageName"
    }

    suspend fun listChildren(
        context: Context,
        treeUri: Uri,
        parentDocumentId: String
    ): List<SafDocumentItem> = withContext(Dispatchers.IO) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocumentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        val items = mutableListOf<SafDocumentItem>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val docId = if (idCol >= 0) cursor.getString(idCol) ?: continue else continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: docId else docId
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "application/octet-stream" else "application/octet-stream"
                    val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                    val modified = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else 0L
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    items += SafDocumentItem(
                        documentId = docId,
                        uri = docUri.toString(),
                        name = name,
                        mimeType = mime,
                        isDirectory = isDir,
                        sizeBytes = size,
                        lastModifiedMs = modified
                    )
                }
            }
        }
        items.sortedWith(
            compareByDescending<SafDocumentItem> { it.isDirectory }
                .thenBy { it.name.lowercase(Locale.US) }
        )
    }

    fun openDocument(context: Context, docUri: Uri, mimeType: String?): Boolean {
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: context.contentResolver.getType(docUri)
            ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(docUri, resolvedMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun shareDocument(context: Context, docUri: Uri, mimeType: String?): Boolean {
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() }
            ?: context.contentResolver.getType(docUri)
            ?: "*/*"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = resolvedMime
            putExtra(Intent.EXTRA_STREAM, docUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    suspend fun createFolder(
        context: Context,
        treeUri: Uri,
        parentDocumentId: String,
        folderName: String
    ): Boolean = withContext(Dispatchers.IO) {
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocumentId)
        runCatching {
            DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                DocumentsContract.Document.MIME_TYPE_DIR,
                folderName.trim()
            ) != null
        }.getOrDefault(false)
    }

    suspend fun deleteDocument(context: Context, docUri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            DocumentsContract.deleteDocument(context.contentResolver, docUri)
        }.getOrDefault(false)
    }

    suspend fun copyDocumentToLocal(
        context: Context,
        docUri: Uri,
        displayName: String,
        destDir: File
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            if (!destDir.exists()) destDir.mkdirs()
            val safeName = displayName.ifBlank { "copied_file" }.replace("/", "_")
            var outFile = File(destDir, safeName)
            var counter = 1
            val base = outFile.nameWithoutExtension
            val ext = outFile.extension
            while (outFile.exists()) {
                val candidate = if (ext.isNotEmpty()) "$base ($counter).$ext" else "$base ($counter)"
                outFile = File(destDir, candidate)
                counter++
            }
            context.contentResolver.openInputStream(docUri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: return@runCatching null
            outFile
        }.getOrNull()
    }
}

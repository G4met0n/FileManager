package com.meatproxy.filemanager.data.drive

import android.accounts.Account
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.meatproxy.filemanager.data.util.FileFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Immutable
data class GoogleDriveAccount(
    val email: String,
    val displayName: String,
    val quotaSubtitle: String
)

@Immutable
data class DriveFileItem(
    val id: String,
    val name: String,
    val mimeType: String,
    val isFolder: Boolean,
    val sizeBytes: Long,
    val modifiedTime: String
)

/**
 * Lightweight, public-publishable Google Drive REST API v3 client using official
 * Google Play Services AuthorizationClient (no client_secret embedded in APK).
 */
object GoogleDriveRepository {

    const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive"
    const val FOLDER_MIME = "application/vnd.google-apps.folder"

    // In-memory access tokens keyed by account email
    private val accessTokens = ConcurrentHashMap<String, String>()

    fun putAccessToken(email: String, token: String) {
        accessTokens[email.lowercase()] = token
    }

    fun getCachedToken(email: String): String? = accessTokens[email.lowercase()]

    fun removeAccountToken(email: String) {
        accessTokens.remove(email.lowercase())
    }

    /**
     * Returns the SHA-1 fingerprint (AA:BB:CC:...) of this APK's active signing certificate
     * so developers/users can register an Android OAuth Client in Google Cloud Console.
     */
    fun getSigningSha1(context: Context): String = runCatching {
        val pm = context.packageManager
        val sigBytes = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(
                context.packageName,
                android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
            )
            info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(
                context.packageName,
                android.content.pm.PackageManager.GET_SIGNATURES
            )
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        } ?: return@runCatching "Unavailable"
        val digest = java.security.MessageDigest.getInstance("SHA-1").digest(sigBytes)
        digest.joinToString(":") { "%02X".format(it) }
    }.getOrDefault("Unavailable")

    fun encodeAccountEntry(account: GoogleDriveAccount): String {
        val safeName = account.displayName.replace("|", " ")
        val safeQuota = account.quotaSubtitle.replace("|", " ")
        return "${account.email}|$safeName|$safeQuota"
    }

    fun parseSavedAccounts(entries: Set<String>): List<GoogleDriveAccount> {
        return entries.mapNotNull { raw ->
            val parts = raw.split("|")
            val email = parts.getOrNull(0)?.trim().orEmpty()
            if (email.isBlank()) null
            else GoogleDriveAccount(
                email = email,
                displayName = parts.getOrNull(1).orEmpty().ifBlank { "Drive" },
                quotaSubtitle = parts.getOrNull(2).orEmpty().ifBlank { email }
            )
        }.sortedBy { it.email.lowercase() }
    }

    /**
     * Requests Google Drive OAuth authorization via Play Services Identity AuthorizationClient.
     * If [accountEmail] is provided, refreshes silently for that specific account if already granted.
     */
    suspend fun requestAuthorization(
        context: Context,
        accountEmail: String? = null
    ): AuthorizationResult = suspendCancellableCoroutine { cont ->
        val builder = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_SCOPE)))
        if (!accountEmail.isNullOrBlank()) {
            builder.setAccount(Account(accountEmail, "com.google"))
        }
        Identity.getAuthorizationClient(context)
            .authorize(builder.build())
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            .addOnFailureListener { err ->
                if (cont.isActive) cont.resumeWithException(err)
            }
    }

    suspend fun fetchAccountAbout(accessToken: String): GoogleDriveAccount? = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("https://www.googleapis.com/drive/v3/about?fields=user(emailAddress,displayName),storageQuota(limit,usage)")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return@runCatching null
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val json = JSONObject(body)
            val user = json.optJSONObject("user")
            val email = user?.optString("emailAddress").orEmpty()
            val displayName = user?.optString("displayName").orEmpty().ifBlank { "Drive" }
            val quota = json.optJSONObject("storageQuota")
            val limit = quota?.optString("limit")?.toLongOrNull() ?: 0L
            val usage = quota?.optString("usage")?.toLongOrNull() ?: 0L
            val freeText = if (limit > 0L) {
                val free = (limit - usage).coerceAtLeast(0L)
                "$email · ${FileFormatters.formatFileSize(free)} free"
            } else {
                email
            }
            if (email.isBlank()) null
            else GoogleDriveAccount(
                email = email,
                displayName = displayName,
                quotaSubtitle = freeText
            )
        }.getOrNull()
    }

    suspend fun listFolder(
        accessToken: String,
        folderId: String = "root"
    ): Result<List<DriveFileItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val query = "'$folderId' in parents and trashed = false"
            val encodedQ = URLEncoder.encode(query, "UTF-8")
            val encodedFields = URLEncoder.encode("files(id,name,mimeType,size,modifiedTime)", "UTF-8")
            val encodedOrder = URLEncoder.encode("folder,name", "UTF-8")
            val url = URL(
                "https://www.googleapis.com/drive/v3/files?q=$encodedQ&fields=$encodedFields&orderBy=$encodedOrder&pageSize=100"
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            val code = conn.responseCode
            if (code == 401) {
                conn.disconnect()
                throw IllegalStateException("UNAUTHORIZED")
            }
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                throw IllegalStateException("Drive API error ($code): $err")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val arr = JSONObject(body).optJSONArray("files")
            val items = mutableListOf<DriveFileItem>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val mime = obj.optString("mimeType", "application/octet-stream")
                    items += DriveFileItem(
                        id = obj.optString("id"),
                        name = obj.optString("name", "Untitled"),
                        mimeType = mime,
                        isFolder = mime == FOLDER_MIME,
                        sizeBytes = obj.optString("size", "0").toLongOrNull() ?: 0L,
                        modifiedTime = obj.optString("modifiedTime", "")
                    )
                }
            }
            items
        }
    }

    suspend fun downloadFile(
        accessToken: String,
        item: DriveFileItem,
        destFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            destFile.parentFile?.mkdirs()
            val url = if (item.mimeType.startsWith("application/vnd.google-apps.")) {
                val exportMime = when (item.mimeType) {
                    "application/vnd.google-apps.document" -> "application/pdf"
                    "application/vnd.google-apps.spreadsheet" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    "application/vnd.google-apps.presentation" -> "application/pdf"
                    else -> "application/pdf"
                }
                URL("https://www.googleapis.com/drive/v3/files/${item.id}/export?mimeType=${URLEncoder.encode(exportMime, "UTF-8")}")
            } else {
                URL("https://www.googleapis.com/drive/v3/files/${item.id}?alt=media")
            }
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Authorization", "Bearer $accessToken")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return@runCatching false
            }
            conn.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            }
            conn.disconnect()
            true
        }.getOrDefault(false)
    }

    suspend fun createFolder(
        accessToken: String,
        parentId: String,
        name: String
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("https://www.googleapis.com/drive/v3/files")
            val payload = JSONObject().apply {
                put("name", name.trim())
                put("mimeType", FOLDER_MIME)
                put("parents", org.json.JSONArray().put(parentId))
            }.toString()
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
            val ok = conn.responseCode in 200..299
            conn.disconnect()
            ok
        }.getOrDefault(false)
    }

    suspend fun renameFile(
        accessToken: String,
        fileId: String,
        newName: String
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("https://www.googleapis.com/drive/v3/files/$fileId")
            val payload = JSONObject().put("name", newName.trim()).toString()
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "PATCH"
                doOutput = true
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
            val ok = conn.responseCode in 200..299
            conn.disconnect()
            ok
        }.getOrDefault(false)
    }

    suspend fun trashFile(
        accessToken: String,
        fileId: String
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("https://www.googleapis.com/drive/v3/files/$fileId")
            val payload = JSONObject().put("trashed", true).toString()
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "PATCH"
                doOutput = true
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
            val ok = conn.responseCode in 200..299
            conn.disconnect()
            ok
        }.getOrDefault(false)
    }

    suspend fun uploadLocalUri(
        context: Context,
        accessToken: String,
        parentId: String,
        localUri: Uri,
        fileName: String,
        mimeType: String
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val boundary = "----FileManagerDriveBoundary${System.currentTimeMillis()}"
            val url = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
            val metadata = JSONObject().apply {
                put("name", fileName)
                put("parents", org.json.JSONArray().put(parentId))
            }.toString()

            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            }

            conn.outputStream.use { out ->
                val header = buildString {
                    append("--$boundary\r\n")
                    append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
                    append(metadata)
                    append("\r\n--$boundary\r\n")
                    append("Content-Type: $mimeType\r\n\r\n")
                }
                out.write(header.toByteArray(Charsets.UTF_8))
                context.contentResolver.openInputStream(localUri)?.use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
                out.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
            }
            val ok = conn.responseCode in 200..299
            conn.disconnect()
            ok
        }.getOrDefault(false)
    }
}

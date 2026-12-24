package com.meatproxy.filemanager.data.mounts

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.util.Locale

/**
 * Lightweight Microsoft Graph REST v1.0 provider for OneDrive (Personal & Work/School).
 * Uses bearer access tokens stored encrypted in [MountCredentialStore] (no bloated SDK).
 */
class OneDriveMountProvider(
    private val context: Context,
    override val config: SavedMountConfig
) : MountProvider {

    private fun token(): String = MountCredentialStore.getSecret(context, config.oauthTokenSecretKey())

    private fun encodePathForGraph(path: String): String {
        val clean = SavedMountConfig.normalizeRemotePath(path).trim('/')
        return clean.split("/")
            .filter { it.isNotBlank() }
            .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
    }

    override suspend fun testConnection(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val t = token()
            if (t.isBlank()) throw IllegalStateException("OneDrive access token missing — sign in first")
            val url = URL("https://graph.microsoft.com/v1.0/me/drive")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bearer $t")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                throw IllegalStateException("OneDrive auth failed ($code)")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val owner = JSONObject(body).optJSONObject("owner")?.optJSONObject("user")?.optString("displayName").orEmpty()
            "Connected to OneDrive${if (owner.isNotBlank()) " ($owner)" else ""}"
        }
    }

    override suspend fun list(path: String): Result<List<MountEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val t = token()
            if (t.isBlank()) throw IllegalStateException("OneDrive token missing")
            val norm = SavedMountConfig.normalizeRemotePath(path)
            val encoded = encodePathForGraph(norm)
            val endpoint = if (encoded.isEmpty()) {
                "https://graph.microsoft.com/v1.0/me/drive/root/children?\$top=200"
            } else {
                "https://graph.microsoft.com/v1.0/me/drive/root:/$encoded:/children?\$top=200"
            }
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bearer $t")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                throw IllegalStateException("OneDrive list failed ($code)")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val arr = JSONObject(body).optJSONArray("value")
            val items = mutableListOf<MountEntry>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val name = o.optString("name", "Untitled")
                    val isDir = o.has("folder")
                    val modStr = o.optString("lastModifiedDateTime", "")
                    val modMs = runCatching { Instant.parse(modStr).toEpochMilli() }.getOrDefault(0L)
                    val mime = o.optJSONObject("file")?.optString("mimeType").orEmpty()
                        .ifBlank { "application/octet-stream" }
                    items += MountEntry(
                        id = o.optString("id"),
                        path = SavedMountConfig.joinRemotePath(norm, name),
                        name = name,
                        isDirectory = isDir,
                        sizeBytes = if (isDir) 0L else o.optLong("size", 0L),
                        lastModifiedMs = modMs,
                        mimeType = mime
                    )
                }
            }
            items.sortedWith(
                compareByDescending<MountEntry> { it.isDirectory }
                    .thenBy { it.name.lowercase(Locale.US) }
            )
        }
    }

    override suspend fun downloadTo(
        entry: MountEntry,
        destFile: File,
        onProgress: (Long, Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val t = token()
            destFile.parentFile?.mkdirs()
            val url = URL("https://graph.microsoft.com/v1.0/me/drive/items/${entry.id}/content")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("Authorization", "Bearer $t")
            }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                throw IllegalStateException("OneDrive download failed (${conn.responseCode})")
            }
            var copied = 0L
            conn.inputStream.use { ins ->
                FileOutputStream(destFile).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = ins.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                        copied += r
                        onProgress(copied, entry.sizeBytes)
                    }
                }
            }
            conn.disconnect()
            destFile
        }
    }

    override suspend fun uploadFrom(
        localFile: File,
        targetDirPath: String,
        fileName: String,
        onProgress: (Long, Long) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val t = token()
            val remotePath = encodePathForGraph(SavedMountConfig.joinRemotePath(targetDirPath, fileName))
            val url = URL("https://graph.microsoft.com/v1.0/me/drive/root:/$remotePath:/content")
            val total = localFile.length()
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "PUT"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("Authorization", "Bearer $t")
                setRequestProperty("Content-Type", "application/octet-stream")
                setFixedLengthStreamingMode(total)
            }
            var copied = 0L
            FileInputStream(localFile).use { ins ->
                conn.outputStream.use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val r = ins.read(buf)
                        if (r <= 0) break
                        out.write(buf, 0, r)
                        copied += r
                        onProgress(copied, total)
                    }
                }
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code !in 200..299) throw IllegalStateException("OneDrive upload failed ($code)")
            Unit
        }
    }

    override suspend fun createFolder(parentPath: String, name: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val t = token()
            val encoded = encodePathForGraph(parentPath)
            val endpoint = if (encoded.isEmpty()) {
                "https://graph.microsoft.com/v1.0/me/drive/root/children"
            } else {
                "https://graph.microsoft.com/v1.0/me/drive/root:/$encoded:/children"
            }
            val payload = JSONObject().apply {
                put("name", name.trim())
                put("folder", JSONObject())
                put("@microsoft.graph.conflictBehavior", "rename")
            }.toString()
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $t")
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
            val code = conn.responseCode
            conn.disconnect()
            if (code !in 200..299) throw IllegalStateException("Create folder failed ($code)")
            Unit
        }
    }

    override suspend fun rename(entry: MountEntry, newName: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val t = token()
            val url = URL("https://graph.microsoft.com/v1.0/me/drive/items/${entry.id}")
            val payload = JSONObject().put("name", newName.trim()).toString()
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "PATCH"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $t")
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
            val code = conn.responseCode
            conn.disconnect()
            if (code !in 200..299) throw IllegalStateException("Rename failed ($code)")
            Unit
        }
    }

    override suspend fun delete(entry: MountEntry): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val t = token()
            val url = URL("https://graph.microsoft.com/v1.0/me/drive/items/${entry.id}")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                setRequestProperty("Authorization", "Bearer $t")
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code !in 200..299) throw IllegalStateException("Delete failed ($code)")
            Unit
        }
    }
}

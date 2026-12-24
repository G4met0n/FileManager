package com.meatproxy.filemanager.data.github

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.Immutable
import com.meatproxy.filemanager.data.mounts.MountCredentialStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

@Immutable
data class GitHubUser(
    val login: String,
    val name: String,
    val publicRepos: Int
)

@Immutable
data class GitHubRepo(
    val id: Long,
    val owner: String,
    val name: String,
    val fullName: String,
    val description: String,
    val isPrivate: Boolean,
    val defaultBranch: String,
    val language: String,
    val stars: Int,
    val updatedAt: String
)

@Immutable
data class GitHubContentItem(
    val name: String,
    val path: String,
    val sha: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val downloadUrl: String?
)

/**
 * Pure-Kotlin GitHub REST API v3 & Git Data API client.
 * - Public repositories work with zero authentication.
 * - User's own / private repositories use an encrypted token stored in [MountCredentialStore].
 * - Multi-file uploads use the Git Data API (blobs -> tree -> commit -> ref) for atomic commits.
 */
object GitHubRepository {

    private const val TOKEN_KEY = "github_access_token"
    private const val API_BASE = "https://api.github.com"

    fun saveToken(context: Context, token: String) {
        MountCredentialStore.putSecret(context, TOKEN_KEY, token.trim())
    }

    fun getToken(context: Context): String {
        return MountCredentialStore.getSecret(context, TOKEN_KEY)
    }

    fun clearToken(context: Context) {
        MountCredentialStore.removeSecret(context, TOKEN_KEY)
    }

    /**
     * Parses "owner/repo" or "https://github.com/owner/repo(.git)" into Pair(owner, repo).
     */
    fun parseRepoRef(input: String): Pair<String, String>? {
        val trimmed = input.trim().removeSuffix("/")
        if (trimmed.isBlank()) return null
        val cleaned = trimmed
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix(".git")
        val parts = cleaned.split("/").filter { it.isNotBlank() }
        if (parts.size < 2) return null
        return parts[0] to parts[1]
    }

    private fun openApi(endpoint: String, method: String, token: String): HttpURLConnection {
        val url = URL(if (endpoint.startsWith("http")) endpoint else "$API_BASE$endpoint")
        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "FileManager-Android")
            if (token.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer $token")
            }
            if (method == "POST" || method == "PUT" || method == "PATCH") {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
        }
    }

    private fun readResponseOrThrow(conn: HttpURLConnection): String {
        val code = conn.responseCode
        if (code in 200..299) {
            return conn.inputStream.bufferedReader().use { it.readText() }
        }
        val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        val msg = runCatching { JSONObject(err).optString("message") }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: "GitHub API error ($code)"
        throw IllegalStateException(msg)
    }

    suspend fun fetchCurrentUser(token: String): Result<GitHubUser> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = openApi("/user", "GET", token)
            try {
                val json = JSONObject(readResponseOrThrow(conn))
                GitHubUser(
                    login = json.getString("login"),
                    name = json.optString("name", "").ifBlank { json.getString("login") },
                    publicRepos = json.optInt("public_repos", 0)
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun listMyRepos(token: String): Result<List<GitHubRepo>> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = openApi("/user/repos?sort=updated&per_page=100&affiliation=owner,collaborator", "GET", token)
            try {
                parseRepoArray(JSONArray(readResponseOrThrow(conn)))
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun searchPublicRepos(query: String, token: String = ""): Result<List<GitHubRepo>> = withContext(Dispatchers.IO) {
        runCatching {
            val q = URLEncoder.encode(query.trim(), "UTF-8")
            val conn = openApi("/search/repositories?q=$q&sort=stars&per_page=30", "GET", token)
            try {
                val items = JSONObject(readResponseOrThrow(conn)).optJSONArray("items") ?: JSONArray()
                parseRepoArray(items)
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun getRepo(owner: String, repo: String, token: String = ""): Result<GitHubRepo> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = openApi("/repos/$owner/$repo", "GET", token)
            try {
                parseRepoObj(JSONObject(readResponseOrThrow(conn)))
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun createRepository(
        token: String,
        name: String,
        description: String,
        isPrivate: Boolean
    ): Result<GitHubRepo> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject().apply {
                put("name", name.trim())
                put("description", description.trim())
                put("private", isPrivate)
                put("auto_init", true)
            }.toString()
            val conn = openApi("/user/repos", "POST", token)
            try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
                parseRepoObj(JSONObject(readResponseOrThrow(conn)))
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun listBranches(owner: String, repo: String, token: String = ""): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = openApi("/repos/$owner/$repo/branches?per_page=50", "GET", token)
            try {
                val arr = JSONArray(readResponseOrThrow(conn))
                (0 until arr.length()).map { arr.getJSONObject(it).getString("name") }
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun listContents(
        owner: String,
        repo: String,
        path: String,
        branch: String,
        token: String = ""
    ): Result<List<GitHubContentItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanPath = path.trim('/')
            val encodedPath = cleanPath.split("/")
                .filter { it.isNotBlank() }
                .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            val refParam = URLEncoder.encode(branch, "UTF-8")
            val endpoint = if (encodedPath.isEmpty()) {
                "/repos/$owner/$repo/contents?ref=$refParam"
            } else {
                "/repos/$owner/$repo/contents/$encodedPath?ref=$refParam"
            }
            val conn = openApi(endpoint, "GET", token)
            try {
                val body = readResponseOrThrow(conn).trim()
                val arr = if (body.startsWith("[")) JSONArray(body) else JSONArray().put(JSONObject(body))
                val out = mutableListOf<GitHubContentItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val type = o.optString("type", "file")
                    out += GitHubContentItem(
                        name = o.optString("name"),
                        path = o.optString("path"),
                        sha = o.optString("sha"),
                        isDirectory = type == "dir",
                        sizeBytes = o.optLong("size", 0L),
                        downloadUrl = o.optString("download_url", "").takeIf { it.isNotBlank() && it != "null" }
                    )
                }
                out.sortedWith(
                    compareByDescending<GitHubContentItem> { it.isDirectory }
                        .thenBy { it.name.lowercase(Locale.US) }
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadFile(
        downloadUrl: String,
        destFile: File,
        token: String = "",
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            destFile.parentFile?.mkdirs()
            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "FileManager-Android")
                if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
            }
            try {
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException("Download failed (${conn.responseCode})")
                }
                val total = conn.contentLengthLong
                var copied = 0L
                conn.inputStream.use { ins ->
                    FileOutputStream(destFile).use { out ->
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
                destFile
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadRepoZip(
        owner: String,
        repo: String,
        branch: String,
        destZip: File,
        token: String = "",
        onProgress: (Long, Long) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        val ref = URLEncoder.encode(branch, "UTF-8")
        downloadFile(
            downloadUrl = "$API_BASE/repos/$owner/$repo/zipball/$ref",
            destFile = destZip,
            token = token,
            onProgress = onProgress
        )
    }

    /**
     * Commits one or more local files into [owner]/[repo] in a SINGLE atomic Git commit
     * via the GitHub Git Data API (blobs -> tree -> commit -> ref).
     */
    suspend fun commitFilesAtomically(
        owner: String,
        repo: String,
        baseBranch: String,
        repoSubDir: String,
        files: List<Pair<String, File>>, // Pair(relativePath, localFile)
        commitMessage: String,
        newBranchName: String? = null,
        token: String,
        onProgress: (String) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (token.isBlank()) throw IllegalStateException("Sign in to GitHub to upload files")
            if (files.isEmpty()) throw IllegalStateException("No files selected to upload")

            // 1. Get latest commit SHA on baseBranch
            onProgress("Reading branch $baseBranch…")
            val refConn = openApi("/repos/$owner/$repo/git/ref/heads/${URLEncoder.encode(baseBranch, "UTF-8")}", "GET", token)
            val baseCommitSha = try {
                JSONObject(readResponseOrThrow(refConn)).getJSONObject("object").getString("sha")
            } finally {
                refConn.disconnect()
            }

            // 2. Get base tree SHA
            val commitConn = openApi("/repos/$owner/$repo/git/commits/$baseCommitSha", "GET", token)
            val baseTreeSha = try {
                JSONObject(readResponseOrThrow(commitConn)).getJSONObject("tree").getString("sha")
            } finally {
                commitConn.disconnect()
            }

            // 3. Create a blob for each file
            val treeEntries = JSONArray()
            val cleanBaseDir = repoSubDir.trim('/')
            files.forEachIndexed { idx, (relName, file) ->
                onProgress("Uploading (${idx + 1}/${files.size}): $relName")
                val bytes = file.readBytes()
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val blobPayload = JSONObject().apply {
                    put("content", b64)
                    put("encoding", "base64")
                }.toString()
                val blobConn = openApi("/repos/$owner/$repo/git/blobs", "POST", token)
                val blobSha = try {
                    OutputStreamWriter(blobConn.outputStream, Charsets.UTF_8).use { it.write(blobPayload) }
                    JSONObject(readResponseOrThrow(blobConn)).getString("sha")
                } finally {
                    blobConn.disconnect()
                }
                val fullRepoPath = if (cleanBaseDir.isEmpty()) relName.trimStart('/')
                else "$cleanBaseDir/${relName.trimStart('/')}"
                treeEntries.put(
                    JSONObject().apply {
                        put("path", fullRepoPath)
                        put("mode", "100644")
                        put("type", "blob")
                        put("sha", blobSha)
                    }
                )
            }

            // 4. Create new tree
            onProgress("Creating commit tree…")
            val treePayload = JSONObject().apply {
                put("base_tree", baseTreeSha)
                put("tree", treeEntries)
            }.toString()
            val treeConn = openApi("/repos/$owner/$repo/git/trees", "POST", token)
            val newTreeSha = try {
                OutputStreamWriter(treeConn.outputStream, Charsets.UTF_8).use { it.write(treePayload) }
                JSONObject(readResponseOrThrow(treeConn)).getString("sha")
            } finally {
                treeConn.disconnect()
            }

            // 5. Create new commit
            onProgress("Creating commit…")
            val newCommitPayload = JSONObject().apply {
                put("message", commitMessage.ifBlank { "Upload files from File Manager" })
                put("tree", newTreeSha)
                put("parents", JSONArray().put(baseCommitSha))
            }.toString()
            val newCommitConn = openApi("/repos/$owner/$repo/git/commits", "POST", token)
            val newCommitSha = try {
                OutputStreamWriter(newCommitConn.outputStream, Charsets.UTF_8).use { it.write(newCommitPayload) }
                JSONObject(readResponseOrThrow(newCommitConn)).getString("sha")
            } finally {
                newCommitConn.disconnect()
            }

            // 6. Update baseBranch ref OR create new branch ref
            val targetBranch = newBranchName?.trim()?.takeIf { it.isNotBlank() }
            if (targetBranch != null && targetBranch != baseBranch) {
                onProgress("Creating branch $targetBranch…")
                val createRefPayload = JSONObject().apply {
                    put("ref", "refs/heads/$targetBranch")
                    put("sha", newCommitSha)
                }.toString()
                val createRefConn = openApi("/repos/$owner/$repo/git/refs", "POST", token)
                try {
                    OutputStreamWriter(createRefConn.outputStream, Charsets.UTF_8).use { it.write(createRefPayload) }
                    readResponseOrThrow(createRefConn)
                } finally {
                    createRefConn.disconnect()
                }
                targetBranch
            } else {
                onProgress("Updating $baseBranch…")
                val updateRefPayload = JSONObject().apply {
                    put("sha", newCommitSha)
                    put("force", false)
                }.toString()
                val updateRefConn = openApi(
                    "/repos/$owner/$repo/git/refs/heads/${URLEncoder.encode(baseBranch, "UTF-8")}",
                    "PATCH",
                    token
                )
                try {
                    OutputStreamWriter(updateRefConn.outputStream, Charsets.UTF_8).use { it.write(updateRefPayload) }
                    readResponseOrThrow(updateRefConn)
                } finally {
                    updateRefConn.disconnect()
                }
                baseBranch
            }
        }
    }

    private fun parseRepoArray(arr: JSONArray): List<GitHubRepo> {
        return (0 until arr.length()).map { parseRepoObj(arr.getJSONObject(it)) }
    }

    private fun parseRepoObj(o: JSONObject): GitHubRepo {
        val ownerObj = o.optJSONObject("owner")
        val ownerLogin = ownerObj?.optString("login").orEmpty()
        val name = o.optString("name")
        return GitHubRepo(
            id = o.optLong("id", 0L),
            owner = ownerLogin,
            name = name,
            fullName = o.optString("full_name", "$ownerLogin/$name"),
            description = o.optString("description", "").takeIf { it != "null" }.orEmpty(),
            isPrivate = o.optBoolean("private", false),
            defaultBranch = o.optString("default_branch", "main").ifBlank { "main" },
            language = o.optString("language", "").takeIf { it != "null" }.orEmpty(),
            stars = o.optInt("stargazers_count", 0),
            updatedAt = o.optString("updated_at", "").take(10)
        )
    }
}

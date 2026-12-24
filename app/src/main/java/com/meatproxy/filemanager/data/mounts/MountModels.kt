package com.meatproxy.filemanager.data.mounts

import androidx.compose.runtime.Immutable
import org.json.JSONObject
import java.util.UUID

enum class MountType(val label: String, val defaultPort: Int) {
    LOCAL("Local storage", 0),
    SMB("SMB / NAS", 445),
    SFTP("SFTP (SSH)", 22),
    FTP("FTP", 21),
    FTPS("FTPS (TLS)", 21),
    ONEDRIVE("OneDrive", 443),
    GOOGLE_DRIVE("Google Drive", 443)
}

@Immutable
data class SavedMountConfig(
    val id: String = UUID.randomUUID().toString(),
    val type: MountType,
    val displayName: String,
    val host: String = "",
    val port: Int = type.defaultPort,
    val username: String = "",
    val domain: String = "",
    val shareName: String = "",
    val basePath: String = "/",
    val usePassive: Boolean = true,
    val useImplicitTls: Boolean = false,
    val useKeyAuth: Boolean = false,
    val accountEmail: String = ""
) {
    fun subtitle(): String = when (type) {
        MountType.LOCAL -> basePath
        MountType.SMB -> "smb://$host/${shareName.trimStart('/')}"
        MountType.SFTP -> "sftp://${if (username.isNotBlank()) "$username@" else ""}$host:$port"
        MountType.FTP -> "ftp://$host:$port"
        MountType.FTPS -> "ftps://$host:$port"
        MountType.ONEDRIVE -> accountEmail.ifBlank { "Microsoft OneDrive" }
        MountType.GOOGLE_DRIVE -> accountEmail.ifBlank { "Google Drive" }
    }

    fun passwordSecretKey(): String = "mount_pwd_$id"
    fun sshKeySecretKey(): String = "mount_sshkey_$id"
    fun oauthTokenSecretKey(): String = "mount_oauth_$id"

    fun toJson(): String = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("displayName", displayName)
        put("host", host)
        put("port", port)
        put("username", username)
        put("domain", domain)
        put("shareName", shareName)
        put("basePath", basePath)
        put("usePassive", usePassive)
        put("useImplicitTls", useImplicitTls)
        put("useKeyAuth", useKeyAuth)
        put("accountEmail", accountEmail)
    }.toString()

    companion object {
        fun fromJson(raw: String): SavedMountConfig? = runCatching {
            val o = JSONObject(raw)
            val type = MountType.valueOf(o.getString("type"))
            SavedMountConfig(
                id = o.getString("id"),
                type = type,
                displayName = o.optString("displayName", type.label),
                host = o.optString("host", ""),
                port = o.optInt("port", type.defaultPort),
                username = o.optString("username", ""),
                domain = o.optString("domain", ""),
                shareName = o.optString("shareName", ""),
                basePath = o.optString("basePath", "/"),
                usePassive = o.optBoolean("usePassive", true),
                useImplicitTls = o.optBoolean("useImplicitTls", false),
                useKeyAuth = o.optBoolean("useKeyAuth", false),
                accountEmail = o.optString("accountEmail", "")
            )
        }.getOrNull()

        fun normalizeRemotePath(path: String): String {
            val cleaned = path.replace('\\', '/').replace(Regex("/+"), "/")
            return if (cleaned.isBlank()) "/" else if (cleaned.startsWith("/")) cleaned else "/$cleaned"
        }

        fun joinRemotePath(parent: String, child: String): String {
            val p = normalizeRemotePath(parent).trimEnd('/')
            val c = child.trimStart('/')
            return if (p.isEmpty()) "/$c" else "$p/$c"
        }
    }
}

@Immutable
data class MountEntry(
    val id: String,
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val mimeType: String = "application/octet-stream"
)

@Immutable
data class DiscoveredLanHost(
    val name: String,
    val host: String,
    val port: Int,
    val suggestedType: MountType
)

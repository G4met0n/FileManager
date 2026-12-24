package com.meatproxy.filemanager.data.drive

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import com.meatproxy.filemanager.data.mounts.MountCredentialStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

data class ParsedOAuthRedirect(
    val code: String?,
    val state: String?,
    val error: String?
)

/**
 * Pure-Kotlin OAuth 2.0 PKCE (RFC 7636) manager for Google Drive API v3.
 * - Zero client_secret embedded in the APK (100% public-publishable).
 * - Uses Chrome Custom Tabs + deep-link redirect (com.meatproxy.filemanager:/oauth2redirect).
 * - Encrypts refresh tokens in Android Keystore (AES-256-GCM) via [MountCredentialStore].
 * - Automatically refreshes expired 1-hour access tokens in the background.
 */
object GoogleDriveAuthManager {

    const val REDIRECT_URI = "com.meatproxy.filemanager:/oauth2redirect"
    private const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
    private const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
    private const val PREFS_NAME = "fm_drive_pkce_state"
    private const val KEY_CLIENT_ID = "google_drive_client_id"
    private const val KEY_PENDING_VERIFIER = "pending_code_verifier"
    private const val KEY_PENDING_STATE = "pending_oauth_state"
    private const val KEY_PENDING_CLIENT_ID = "pending_client_id"

    private data class CachedToken(val accessToken: String, val expiresAtMs: Long)
    private val tokenCache = ConcurrentHashMap<String, CachedToken>()

    fun saveClientId(context: Context, clientId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CLIENT_ID, clientId.trim())
            .apply()
    }

    fun getSavedClientId(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_CLIENT_ID, "")
            ?.trim()
            .orEmpty()
    }

    private fun refreshTokenKey(email: String) = "drive_refresh_${email.lowercase()}"
    private fun clientIdKeyForAccount(email: String) = "drive_cid_${email.lowercase()}"

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return base64UrlNoPad(bytes)
    }

    fun computeCodeChallengeS256(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(verifier.toByteArray(Charsets.US_ASCII))
        return base64UrlNoPad(digest)
    }

    fun buildAuthUrl(clientId: String, codeChallenge: String, state: String): String {
        fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
        return buildString {
            append(AUTH_ENDPOINT)
            append("?client_id=").append(enc(clientId.trim()))
            append("&redirect_uri=").append(enc(REDIRECT_URI))
            append("&response_type=code")
            append("&scope=").append(enc(GoogleDriveRepository.DRIVE_SCOPE))
            append("&code_challenge=").append(enc(codeChallenge))
            append("&code_challenge_method=S256")
            append("&access_type=offline")
            append("&prompt=").append(enc("select_account consent"))
            append("&state=").append(enc(state))
        }
    }

    fun parseRedirectQuery(rawQuery: String?): ParsedOAuthRedirect {
        if (rawQuery.isNullOrBlank()) return ParsedOAuthRedirect(null, null, null)
        val params = LinkedHashMap<String, String>()
        for (pair in rawQuery.split("&")) {
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = java.net.URLDecoder.decode(pair.substring(0, eq), "UTF-8")
                val v = java.net.URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                params[k] = v
            }
        }
        return ParsedOAuthRedirect(
            code = params["code"],
            state = params["state"],
            error = params["error"]
        )
    }

    /**
     * Launches Google's OAuth 2.0 PKCE consent flow in a Chrome Custom Tab.
     */
    fun startSignIn(context: Context, clientId: String): Boolean {
        val cleanId = clientId.trim()
        if (cleanId.isBlank()) return false
        saveClientId(context, cleanId)

        val verifier = generateCodeVerifier()
        val challenge = computeCodeChallengeS256(verifier)
        val state = generateCodeVerifier().take(20)

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PENDING_VERIFIER, verifier)
            .putString(KEY_PENDING_STATE, state)
            .putString(KEY_PENDING_CLIENT_ID, cleanId)
            .apply()

        val authUrl = buildAuthUrl(cleanId, challenge, state)
        return runCatching {
            val customTabs = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabs.launchUrl(context, Uri.parse(authUrl))
            true
        }.getOrDefault(false)
    }

    fun isOAuthRedirectUri(uri: Uri?): Boolean {
        return uri != null &&
            uri.scheme == "com.meatproxy.filemanager" &&
            uri.path == "/oauth2redirect"
    }

    /**
     * Handles the deep-link callback from Chrome Custom Tabs, exchanges the auth code
     * using PKCE code_verifier, fetches account info, and saves the encrypted refresh token.
     */
    suspend fun handleRedirectUri(
        context: Context,
        uri: Uri
    ): Result<GoogleDriveAccount> = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = parseRedirectQuery(uri.encodedQuery)
            if (!parsed.error.isNullOrBlank()) {
                throw IllegalStateException("Google sign-in declined: ${parsed.error}")
            }
            val code = parsed.code?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("No authorization code returned by Google")

            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val expectedState = prefs.getString(KEY_PENDING_STATE, null)
            val verifier = prefs.getString(KEY_PENDING_VERIFIER, null)
                ?: throw IllegalStateException("PKCE session expired — please try again")
            val clientId = prefs.getString(KEY_PENDING_CLIENT_ID, null)
                ?.takeIf { it.isNotBlank() }
                ?: getSavedClientId(context)

            if (!expectedState.isNullOrBlank() && parsed.state != expectedState) {
                throw IllegalStateException("OAuth state mismatch — please try again")
            }

            // Clear pending PKCE state
            prefs.edit()
                .remove(KEY_PENDING_VERIFIER)
                .remove(KEY_PENDING_STATE)
                .remove(KEY_PENDING_CLIENT_ID)
                .apply()

            // Exchange authorization code for access_token + refresh_token
            fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
            val formBody = buildString {
                append("grant_type=authorization_code")
                append("&client_id=").append(enc(clientId))
                append("&code=").append(enc(code))
                append("&code_verifier=").append(enc(verifier))
                append("&redirect_uri=").append(enc(REDIRECT_URI))
            }

            val conn = (URL(TOKEN_ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            }
            val tokenJson = try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(formBody) }
                val codeHttp = conn.responseCode
                val body = if (codeHttp in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    throw IllegalStateException("Token exchange failed ($codeHttp): $err")
                }
                JSONObject(body)
            } finally {
                conn.disconnect()
            }

            val accessToken = tokenJson.optString("access_token")
                .takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Google returned no access token")
            val refreshToken = tokenJson.optString("refresh_token")
            val expiresInSec = tokenJson.optLong("expires_in", 3600L)

            val account = GoogleDriveRepository.fetchAccountAbout(accessToken)
                ?: throw IllegalStateException("Could not fetch Google Drive profile — check Drive API is enabled")

            val key = account.email.lowercase()
            tokenCache[key] = CachedToken(
                accessToken = accessToken,
                expiresAtMs = System.currentTimeMillis() + (expiresInSec - 60L).coerceAtLeast(60L) * 1000L
            )
            GoogleDriveRepository.putAccessToken(account.email, accessToken)

            if (refreshToken.isNotBlank()) {
                MountCredentialStore.putSecret(context, refreshTokenKey(account.email), refreshToken)
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(clientIdKeyForAccount(account.email), clientId)
                .apply()

            account
        }
    }

    /**
     * Returns a valid access token for [email], silently refreshing via the encrypted
     * refresh token whenever the 1-hour access token has expired.
     */
    suspend fun getValidAccessToken(context: Context, email: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val key = email.lowercase()
            val cached = tokenCache[key]
            if (cached != null && System.currentTimeMillis() < cached.expiresAtMs) {
                return@runCatching cached.accessToken
            }

            val refreshToken = MountCredentialStore.getSecret(context, refreshTokenKey(email))
            if (refreshToken.isBlank()) {
                throw IllegalStateException("Session expired — please reconnect Google Drive in Settings")
            }
            val clientId = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(clientIdKeyForAccount(email), null)
                ?.takeIf { it.isNotBlank() }
                ?: getSavedClientId(context)
            if (clientId.isBlank()) {
                throw IllegalStateException("Missing OAuth Client ID — please reconnect Google Drive")
            }

            fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
            val formBody = buildString {
                append("grant_type=refresh_token")
                append("&client_id=").append(enc(clientId))
                append("&refresh_token=").append(enc(refreshToken))
            }
            val conn = (URL(TOKEN_ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            }
            val tokenJson = try {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(formBody) }
                val codeHttp = conn.responseCode
                val body = if (codeHttp in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    throw IllegalStateException("Refresh failed ($codeHttp): $err")
                }
                JSONObject(body)
            } finally {
                conn.disconnect()
            }

            val freshToken = tokenJson.optString("access_token")
                .takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("No access token in refresh response")
            val expiresInSec = tokenJson.optLong("expires_in", 3600L)

            tokenCache[key] = CachedToken(
                accessToken = freshToken,
                expiresAtMs = System.currentTimeMillis() + (expiresInSec - 60L).coerceAtLeast(60L) * 1000L
            )
            GoogleDriveRepository.putAccessToken(email, freshToken)
            freshToken
        }
    }

    fun clearAccountCredentials(context: Context, email: String) {
        tokenCache.remove(email.lowercase())
        GoogleDriveRepository.removeAccountToken(email)
        MountCredentialStore.removeSecret(context, refreshTokenKey(email))
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(clientIdKeyForAccount(email))
            .apply()
    }

    private fun base64UrlNoPad(bytes: ByteArray): String {
        // Use pure JVM java.util.Base64 so it works in both Android API 26+ AND JVM unit tests!
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}

package com.pixivradar.app.pixiv

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Base64
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class PixivAuthManager(private val context: Context) {

    companion object {
        const val CLIENT_ID = "MOBrBDS8blbauoSck0ZfDbtuzpyT"
        const val CLIENT_SECRET = "lsACyCD94FhDUtGTXi3QzcFE2uU1hqtDaKeqrdwj"
        const val HASH_SECRET = "28c1fdd170a5204386cb1313c7077b34f83e4aaf4aa829ce78c231e05b0bae2c"
        const val LOGIN_URL = "https://app-api.pixiv.net/web/v1/login"
        const val REDIRECT_URI = "https://app-api.pixiv.net/web/v1/users/auth/pixiv/callback"
        const val TOKEN_URL = "https://oauth.secure.pixiv.net/auth/token"
        const val USER_AGENT = "PixivAndroidApp/5.0.234 (Android 11; Pixel 5)"
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val refreshMutex = Mutex()

    private val prefs: SharedPreferences by lazy { createEncryptedPrefsSafe() }
    private val _session = MutableStateFlow(loadSession())
    val session: StateFlow<PixivAuthSession?> = _session.asStateFlow()

    private fun createEncryptedPrefsSafe(): SharedPreferences {
        return runCatching {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "pixiv_radar_auth",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrElse {
            runCatching { context.deleteSharedPreferences("pixiv_radar_auth") }
            runCatching {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    context,
                    "pixiv_radar_auth",
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }.getOrElse {
                context.getSharedPreferences("pixiv_radar_auth_fallback", Context.MODE_PRIVATE)
            }
        }
    }

    fun beginPkceLoginUrl(): Uri {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val verifier = Base64.encodeToString(
            bytes,
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(
            digest,
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP
        )
        prefs.edit().putString("pkce_verifier", verifier).apply()
        return Uri.parse(LOGIN_URL).buildUpon()
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("client", "pixiv-android")
            .build()
    }

    suspend fun exchangeAuthorizationCode(code: String, client: OkHttpClient): Result<PixivAuthSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                val verifier = prefs.getString("pkce_verifier", null)
                    ?: error("PKCE verifier 缺失，请重新发起登录")
                val body = FormBody.Builder()
                    .add("client_id", CLIENT_ID)
                    .add("client_secret", CLIENT_SECRET)
                    .add("code", code.trim())
                    .add("code_verifier", verifier)
                    .add("grant_type", "authorization_code")
                    .add("include_policy", "true")
                    .add("redirect_uri", REDIRECT_URI)
                    .build()
                val newSession = executeTokenRequest(body, client)
                saveSession(newSession)
                newSession
            }
        }

    suspend fun refreshAccessToken(
        refreshTokenOverride: String? = null,
        client: OkHttpClient
    ): Result<PixivAuthSession> = refreshMutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val current = _session.value
                if (refreshTokenOverride == null && current != null && !current.isExpired()) {
                    return@runCatching current
                }
                val tokenToUse = refreshTokenOverride?.trim()?.takeIf { it.isNotBlank() }
                    ?: current?.refreshToken?.takeIf { it.isNotBlank() }
                    ?: error("未登录，缺少 Refresh Token")
                val body = FormBody.Builder()
                    .add("client_id", CLIENT_ID)
                    .add("client_secret", CLIENT_SECRET)
                    .add("grant_type", "refresh_token")
                    .add("include_policy", "true")
                    .add("refresh_token", tokenToUse)
                    .build()
                val newSession = executeTokenRequest(body, client)
                saveSession(newSession)
                newSession
            }
        }
    }

    private fun executeTokenRequest(body: FormBody, client: OkHttpClient): PixivAuthSession {
        val (clientTime, clientHash) = buildClientAuthHeaders()
        val request = Request.Builder()
            .url(TOKEN_URL)
            .header("User-Agent", USER_AGENT)
            .header("X-Client-Time", clientTime)
            .header("X-Client-Hash", clientHash)
            .post(body)
            .build()
        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                error("Pixiv OAuth HTTP ${resp.code}: ${raw.take(200)}")
            }
            val parsed = json.decodeFromString(OAuthTokenResponse.serializer(), raw)
            if (parsed.accessToken.isBlank()) {
                error("OAuth 响应缺少 access_token")
            }
            val user = parsed.user
            val existing = _session.value
            return PixivAuthSession(
                accessToken = parsed.accessToken,
                refreshToken = parsed.refreshToken.ifBlank { existing?.refreshToken.orEmpty() },
                expiresAtMs = System.currentTimeMillis() + parsed.expiresIn * 1000L,
                userId = user?.id?.toLongOrNull() ?: existing?.userId ?: 0L,
                userName = user?.name?.ifBlank { existing?.userName.orEmpty() } ?: existing?.userName.orEmpty(),
                userAccount = user?.account?.ifBlank { existing?.userAccount.orEmpty() } ?: existing?.userAccount.orEmpty(),
                avatarUrl = user?.profileImageUrls?.best?.ifBlank { existing?.avatarUrl.orEmpty() } ?: existing?.avatarUrl.orEmpty()
            )
        }
    }

    fun buildClientAuthHeaders(): Pair<String, String> {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZZZZZ", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Tokyo")
        }
        val clientTime = sdf.format(Date())
        val md5Bytes = MessageDigest.getInstance("MD5")
            .digest((clientTime + HASH_SECRET).toByteArray(Charsets.UTF_8))
        val clientHash = md5Bytes.joinToString("") { "%02x".format(it) }
        return clientTime to clientHash
    }

    fun logout() {
        prefs.edit().remove("session_json").remove("pkce_verifier").apply()
        _session.value = null
    }

    private fun saveSession(session: PixivAuthSession) {
        prefs.edit().putString("session_json", json.encodeToString(session)).apply()
        _session.value = session
    }

    private fun loadSession(): PixivAuthSession? {
        val raw = prefs.getString("session_json", null) ?: return null
        return runCatching { json.decodeFromString(PixivAuthSession.serializer(), raw) }.getOrNull()
    }
}

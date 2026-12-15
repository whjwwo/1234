package com.pixivradar.app.pixiv

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import coil.ImageLoader
import coil.memory.MemoryCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class PixivApiClient(
    private val context: Context,
    private val authManager: PixivAuthManager
) {
    data class ProxySettings(
        val host: String = "",
        val port: Int = 7890,
        val isSocks5: Boolean = false
    ) {
        val isEnabled: Boolean get() = host.isNotBlank() && port in 1..65535
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val proxyPrefs: SharedPreferences by lazy {
        context.getSharedPreferences("pixiv_radar_proxy", Context.MODE_PRIVATE)
    }

    @Volatile
    private var proxyConfig: ProxySettings = loadSavedProxy()

    @Volatile
    private var httpClient: OkHttpClient = buildOkHttp(proxyConfig)

    private fun loadSavedProxy(): ProxySettings {
        return ProxySettings(
            host = proxyPrefs.getString("host", "").orEmpty().trim(),
            port = proxyPrefs.getInt("port", 7890),
            isSocks5 = proxyPrefs.getBoolean("is_socks5", false)
        )
    }

    fun getSavedProxy(): ProxySettings = proxyConfig

    private fun buildOkHttp(proxy: ProxySettings): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 12
        }
        val builder = OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(16, 2, TimeUnit.MINUTES))
            .connectTimeout(18, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
        if (proxy.isEnabled) {
            val type = if (proxy.isSocks5) Proxy.Type.SOCKS else Proxy.Type.HTTP
            builder.proxy(Proxy(type, InetSocketAddress(proxy.host, proxy.port)))
        }
        return builder.build()
    }

    fun updateProxy(host: String, port: Int?, isSocks5: Boolean = false) {
        val cleanHost = host.trim()
        val cleanPort = port ?: 7890
        proxyPrefs.edit()
            .putString("host", cleanHost)
            .putInt("port", cleanPort)
            .putBoolean("is_socks5", isSocks5)
            .apply()
        val updated = ProxySettings(cleanHost, cleanPort, isSocks5)
        proxyConfig = updated
        httpClient = buildOkHttp(updated)
    }

    fun rawClient(): OkHttpClient = httpClient

    fun buildPixivImageLoader(): ImageLoader {
        val imgClient = httpClient.newBuilder()
            .addInterceptor { chain ->
                val req = chain.request()
                val host = req.url.host.lowercase()
                val newReq = if (host.contains("pximg.net") || host.contains("pixiv.net")) {
                    req.newBuilder()
                        .header("Referer", "https://app-api.pixiv.net/")
                        .header("User-Agent", PixivAuthManager.USER_AGENT)
                        .build()
                } else {
                    req.newBuilder()
                        .header("User-Agent", "PixivRadar/2.0.0 (Android)")
                        .build()
                }
                chain.proceed(newReq)
            }
            .build()
        return ImageLoader.Builder(context)
            .okHttpClient(imgClient)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.25)
                    .build()
            }
            .crossfade(true)
            .build()
    }

    private suspend fun ensureValidToken(): String {
        val current = authManager.session.value ?: error("请先登录 Pixiv 账号")
        if (!current.isExpired()) return current.accessToken
        val refreshed = authManager.refreshAccessToken(null, httpClient).getOrThrow()
        return refreshed.accessToken
    }

    private suspend fun executeApi(url: String, postBody: FormBody? = null): String =
        withContext(Dispatchers.IO) {
            suspend fun perform(token: String): Pair<Int, String> {
                val (clientTime, clientHash) = authManager.buildClientAuthHeaders()
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("User-Agent", PixivAuthManager.USER_AGENT)
                    .header("App-OS", "android")
                    .header("App-OS-Version", "11")
                    .header("App-Version", "5.0.234")
                    .header("Accept-Language", "zh-cn")
                    .header("X-Client-Time", clientTime)
                    .header("X-Client-Hash", clientHash)
                    .header("Authorization", "Bearer $token")
                if (postBody != null) reqBuilder.post(postBody) else reqBuilder.get()
                return httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    resp.code to resp.body?.string().orEmpty()
                }
            }

            var token = ensureValidToken()
            var (code, body) = perform(token)
            if (code == 400 || code == 401) {
                val refreshed = authManager.refreshAccessToken(null, httpClient)
                if (refreshed.isSuccess) {
                    token = refreshed.getOrThrow().accessToken
                    val retry = perform(token)
                    code = retry.first
                    body = retry.second
                }
            }
            if (code !in 200..299) {
                error("Pixiv API HTTP $code: ${body.take(180)}")
            }
            body
        }

    suspend fun getUserFollowing(
        userId: Long,
        restrict: String = "public",
        nextUrl: String? = null
    ): PixivUserPreviewsResponse {
        val url = nextUrl ?: "https://app-api.pixiv.net/v1/user/following?user_id=$userId&restrict=$restrict&filter=for_android"
        return json.decodeFromString(PixivUserPreviewsResponse.serializer(), executeApi(url))
    }

    suspend fun getRelatedUsers(
        seedUserId: Long,
        nextUrl: String? = null
    ): PixivUserPreviewsResponse {
        val url = nextUrl ?: "https://app-api.pixiv.net/v1/user/related?seed_user_id=$seedUserId&filter=for_android"
        return json.decodeFromString(PixivUserPreviewsResponse.serializer(), executeApi(url))
    }

    suspend fun getRelatedIllusts(
        illustId: Long,
        nextUrl: String? = null
    ): PixivIllustsResponse {
        val url = nextUrl ?: "https://app-api.pixiv.net/v2/illust/related?illust_id=$illustId&filter=for_android"
        return json.decodeFromString(PixivIllustsResponse.serializer(), executeApi(url))
    }

    suspend fun getRecommendedIllusts(nextUrl: String? = null): PixivIllustsResponse {
        val url = nextUrl ?: "https://app-api.pixiv.net/v1/illust/recommended?include_ranking_illusts=false&filter=for_android"
        return json.decodeFromString(PixivIllustsResponse.serializer(), executeApi(url))
    }

    suspend fun getUserBookmarks(
        userId: Long,
        restrict: String = "public",
        nextUrl: String? = null
    ): PixivIllustsResponse {
        val url = nextUrl ?: "https://app-api.pixiv.net/v1/user/bookmarks/illust?user_id=$userId&restrict=$restrict&filter=for_android"
        return json.decodeFromString(PixivIllustsResponse.serializer(), executeApi(url))
    }

    suspend fun getFollowIllusts(
        restrict: String = "all",
        nextUrl: String? = null
    ): PixivIllustsResponse {
        val url = nextUrl ?: "https://app-api.pixiv.net/v2/illust/follow?restrict=$restrict"
        return json.decodeFromString(PixivIllustsResponse.serializer(), executeApi(url))
    }

    suspend fun getUserDetail(userId: Long): PixivUserDetailResponse {
        val url = "https://app-api.pixiv.net/v1/user/detail?user_id=$userId&filter=for_android"
        return json.decodeFromString(PixivUserDetailResponse.serializer(), executeApi(url))
    }

    suspend fun getUserIllusts(userId: Long, nextUrl: String? = null): PixivIllustsResponse {
        val url = nextUrl ?: "https://app-api.pixiv.net/v1/user/illusts?user_id=$userId&type=illust&filter=for_android"
        return json.decodeFromString(PixivIllustsResponse.serializer(), executeApi(url))
    }

    suspend fun searchIllusts(
        word: String,
        sort: String = "date_desc",
        nextUrl: String? = null
    ): PixivIllustsResponse {
        val encoded = URLEncoder.encode(word.trim(), "UTF-8")
        val url = nextUrl
            ?: "https://app-api.pixiv.net/v1/search/illust?word=$encoded&search_target=partial_match_for_tags&sort=$sort&filter=for_android"
        return json.decodeFromString(PixivIllustsResponse.serializer(), executeApi(url))
    }

    suspend fun searchUsers(word: String, nextUrl: String? = null): PixivUserPreviewsResponse {
        val encoded = URLEncoder.encode(word.trim(), "UTF-8")
        val url = nextUrl ?: "https://app-api.pixiv.net/v1/search/user?word=$encoded&filter=for_android"
        return json.decodeFromString(PixivUserPreviewsResponse.serializer(), executeApi(url))
    }

    suspend fun getRankingIllusts(mode: String = "day", nextUrl: String? = null): PixivIllustsResponse {
        val url = nextUrl ?: "https://app-api.pixiv.net/v1/illust/ranking?mode=$mode&filter=for_android"
        return json.decodeFromString(PixivIllustsResponse.serializer(), executeApi(url))
    }


    suspend fun getIllustComments(illustId: Long, nextUrl: String? = null): PixivCommentsResponse {
        val url = nextUrl ?: "https://app-api.pixiv.net/v3/illust/comments?illust_id=$illustId"
        return json.decodeFromString(PixivCommentsResponse.serializer(), executeApi(url))
    }

    suspend fun postIllustComment(illustId: Long, comment: String): PixivComment? {
        val body = FormBody.Builder()
            .add("illust_id", illustId.toString())
            .add("comment", comment.trim())
            .build()
        val raw = executeApi("https://app-api.pixiv.net/v1/illust/comment/add", body)
        return runCatching {
            json.decodeFromString(PixivCommentAddResponse.serializer(), raw).comment
        }.getOrNull()
    }

    suspend fun followUser(userId: Long, restrict: String = "public") {
        val body = FormBody.Builder()
            .add("user_id", userId.toString())
            .add("restrict", restrict)
            .build()
        executeApi("https://app-api.pixiv.net/v1/user/follow/add", body)
    }

    suspend fun unfollowUser(userId: Long) {
        val body = FormBody.Builder()
            .add("user_id", userId.toString())
            .build()
        executeApi("https://app-api.pixiv.net/v1/user/follow/delete", body)
    }

    suspend fun bookmarkIllust(illustId: Long, restrict: String = "public") {
        val body = FormBody.Builder()
            .add("illust_id", illustId.toString())
            .add("restrict", restrict)
            .build()
        executeApi("https://app-api.pixiv.net/v2/illust/bookmark/add", body)
    }

    suspend fun unbookmarkIllust(illustId: Long) {
        val body = FormBody.Builder()
            .add("illust_id", illustId.toString())
            .build()
        executeApi("https://app-api.pixiv.net/v1/illust/bookmark/delete", body)
    }

    suspend fun testConnection(): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val start = System.currentTimeMillis()
            val req = Request.Builder()
                .url("https://app-api.pixiv.net/")
                .header("User-Agent", PixivAuthManager.USER_AGENT)
                .head()
                .build()
            httpClient.newCall(req).execute().use { /* any response proves connectivity */ }
            System.currentTimeMillis() - start
        }
    }

    suspend fun downloadOriginalToGallery(originalUrl: String, fileName: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url(originalUrl)
                    .header("Referer", "https://app-api.pixiv.net/")
                    .header("User-Agent", PixivAuthManager.USER_AGENT)
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("下载失败 HTTP ${resp.code}")
                    val bytes = resp.body?.bytes() ?: error("空响应体")
                    val ext = originalUrl.substringAfterLast('.', "jpg").substringBefore('?').lowercase()
                    val mime = when (ext) {
                        "png" -> "image/png"
                        "webp" -> "image/webp"
                        else -> "image/jpeg"
                    }
                    val safeName = if (fileName.endsWith(".$ext")) fileName else "$fileName.$ext"
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
                            put(MediaStore.Images.Media.MIME_TYPE, mime)
                            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PixivRadar")
                        }
                        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                            ?: error("无法写入相册")
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                            ?: error("无法打开输出流")
                        "Pictures/PixivRadar/$safeName"
                    } else {
                        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "PixivRadar")
                        dir.mkdirs()
                        val file = File(dir, safeName)
                        FileOutputStream(file).use { it.write(bytes) }
                        file.absolutePath
                    }
                }
            }
        }
}

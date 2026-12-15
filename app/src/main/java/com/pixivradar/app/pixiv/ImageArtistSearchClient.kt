package com.pixivradar.app.pixiv

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

@Serializable
data class DanbooruIqdbItemDto(
    val score: Double = 0.0,
    val post: DanbooruPostDto? = null
)

data class KaloscopeArtistHit(
    val artistTag: String,
    val probability: Double
)

data class KaloscopeEngineResult(
    val hits: List<KaloscopeArtistHit> = emptyList(),
    val elapsedMs: Long = 0L,
    val modelUsed: String = "",
    val runtimeMeta: String = "",
    val error: String? = null
)

data class IqdbMatchedPost(
    val postId: Long,
    val similarityPercent: Int,
    val artistTags: List<String>,
    val previewUrl: String,
    val largeUrl: String,
    val pixivId: Long? = null,
    val favCount: Int = 0
)

data class IqdbEngineResult(
    val posts: List<IqdbMatchedPost> = emptyList(),
    val elapsedMs: Long = 0L,
    val usedOfficialApi: Boolean = false,
    val error: String? = null
)

data class SauceOriginHit(
    val engine: String, // "SauceNAO" or "ASCII2D"
    val similarityPercent: Int,
    val title: String = "",
    val thumbnailUrl: String = "",
    val pixivIllustId: Long? = null,
    val pixivUserId: Long? = null,
    val pixivUserName: String = "",
    val danbooruPostId: Long? = null,
    val resolvedDanbooruTag: String? = null,
    val sourceUrl: String = ""
)

data class ThirdEngineResult(
    val engineName: String,
    val hits: List<SauceOriginHit> = emptyList(),
    val elapsedMs: Long = 0L,
    val skipped: Boolean = false,
    val error: String? = null
)

data class ImageArtistMatch(
    val artistTag: String,
    val kaloscopeProbability: Double? = null,
    val iqdbSimilarityPercent: Int? = null,
    val sauceSimilarityPercent: Int? = null,
    val hitEngineCount: Int = 1,
    val matchSource: String,
    val card: DiscoveredArtistCard
) {
    val isDualHit: Boolean get() = hitEngineCount >= 2
}

data class DualEngineImageSearchResult(
    val kaloscope: KaloscopeEngineResult,
    val iqdb: IqdbEngineResult,
    val saucenao: ThirdEngineResult,
    val ascii2d: ThirdEngineResult,
    val matches: List<ImageArtistMatch>,
    val totalElapsedMs: Long
)

data class ImageSearchEngineConfig(
    val kaloscopeBaseUrl: String = ImageArtistSearchClient.DEFAULT_KALOSCOPE_URL,
    val kaloscopeModel: String = ImageArtistSearchClient.DEFAULT_KALOSCOPE_MODEL,
    val danbooruLogin: String = "",
    val danbooruApiKey: String = "",
    val saucenaoApiKey: String = "",
    val enableSaucenao: Boolean = true,
    val enableAscii2d: Boolean = false
) {
    val hasDanbooruAuth: Boolean get() = danbooruLogin.isNotBlank() && danbooruApiKey.isNotBlank()
}

class ImageArtistSearchClient(
    context: Context,
    private val apiClient: PixivApiClient,
    private val danbooruClient: DanbooruClient
) {
    companion object {
        const val DEFAULT_KALOSCOPE_URL = "https://draconicdragon-kaloscope-artist-style-classifier.hf.space"
        const val DEFAULT_KALOSCOPE_MODEL = "Kaloscope v3.0 Preview"

        val SUPPORTED_MODELS = listOf(
            "Kaloscope v3.0 Preview",
            "Kaloscope v2.0 ONNX",
            "Kaloscope v1.1 ONNX"
        )

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val JPEG_MEDIA_TYPE = "image/jpeg".toMediaType()
        private val IQDB_POST_REGEX = Regex(
            """danbooru\.donmai\.us/posts/(\d+).*?(\d{1,3})%\s*similarity""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val IQDB_ALT_REGEX = Regex(
            """(\d{1,3})%\s*similarity.*?danbooru\.donmai\.us/posts/(\d+)""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val PIXIV_USER_REGEX = Regex("""pixiv\.net/(?:en/)?users/(\d+)""")
        private val PIXIV_ARTWORK_REGEX = Regex("""pixiv\.net/(?:en/)?artworks/(\d+)""")
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val prefs: SharedPreferences =
        context.getSharedPreferences("pixiv_radar_image_search", Context.MODE_PRIVATE)

    fun getConfig(): ImageSearchEngineConfig {
        return ImageSearchEngineConfig(
            kaloscopeBaseUrl = prefs.getString("kaloscope_url", DEFAULT_KALOSCOPE_URL)
                ?.trim()?.trimEnd('/')?.ifBlank { DEFAULT_KALOSCOPE_URL } ?: DEFAULT_KALOSCOPE_URL,
            kaloscopeModel = prefs.getString("kaloscope_model", DEFAULT_KALOSCOPE_MODEL)
                ?.trim()?.ifBlank { DEFAULT_KALOSCOPE_MODEL } ?: DEFAULT_KALOSCOPE_MODEL,
            danbooruLogin = prefs.getString("danbooru_login", "").orEmpty().trim(),
            danbooruApiKey = prefs.getString("danbooru_api_key", "").orEmpty().trim(),
            saucenaoApiKey = prefs.getString("saucenao_api_key", "").orEmpty().trim(),
            enableSaucenao = prefs.getBoolean("enable_saucenao", true),
            enableAscii2d = prefs.getBoolean("enable_ascii2d", false)
        )
    }

    fun saveConfig(
        kaloscopeBaseUrl: String,
        kaloscopeModel: String? = null,
        danbooruLogin: String,
        danbooruApiKey: String,
        saucenaoApiKey: String = getConfig().saucenaoApiKey,
        enableSaucenao: Boolean = getConfig().enableSaucenao,
        enableAscii2d: Boolean = getConfig().enableAscii2d
    ) {
        val cleanUrl = kaloscopeBaseUrl.trim().trimEnd('/').ifBlank { DEFAULT_KALOSCOPE_URL }
        prefs.edit().apply {
            putString("kaloscope_url", cleanUrl)
            if (!kaloscopeModel.isNullOrBlank()) {
                putString("kaloscope_model", kaloscopeModel.trim())
            }
            putString("danbooru_login", danbooruLogin.trim())
            putString("danbooru_api_key", danbooruApiKey.trim())
            putString("saucenao_api_key", saucenaoApiKey.trim())
            putBoolean("enable_saucenao", enableSaucenao)
            putBoolean("enable_ascii2d", enableAscii2d)
        }.apply()
    }

    fun saveSelectedModel(model: String) {
        if (model.isNotBlank()) {
            prefs.edit().putString("kaloscope_model", model.trim()).apply()
        }
    }

    fun setThirdEngineToggles(enableSaucenao: Boolean, enableAscii2d: Boolean) {
        prefs.edit()
            .putBoolean("enable_saucenao", enableSaucenao)
            .putBoolean("enable_ascii2d", enableAscii2d)
            .apply()
    }

    suspend fun testKaloscopeConnection(): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = getConfig().kaloscopeBaseUrl
            val start = System.currentTimeMillis()
            val req = Request.Builder()
                .url("$baseUrl/gradio_api/info")
                .header("User-Agent", "PixivRadar/3.3.0 (Android)")
                .get()
                .build()
            apiClient.rawClient().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                if (!body.contains("/predict")) error("未检测到 Gradio /predict 接口")
            }
            System.currentTimeMillis() - start
        }
    }

    suspend fun fetchImageBytesFromUrl(url: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = url.trim()
            if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
                error("请输入有效的 http/https 图片链接")
            }
            val reqBuilder = Request.Builder()
                .url(clean)
                .get()
            val lower = clean.lowercase(Locale.ROOT)
            if (lower.contains("pximg.net") || lower.contains("pixiv.net")) {
                reqBuilder
                    .header("Referer", "https://app-api.pixiv.net/")
                    .header("User-Agent", PixivAuthManager.USER_AGENT)
            } else {
                reqBuilder.header("User-Agent", "PixivRadar/3.3.0 (Android)")
            }
            apiClient.rawClient().newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) error("图片下载失败 (HTTP ${resp.code})")
                val bytes = resp.body?.bytes() ?: error("图片内容为空")
                if (bytes.isEmpty()) error("图片内容为空")
                bytes
            }
        }
    }

    fun prepareUploadJpeg(rawBytes: ByteArray): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val origW = bounds.outWidth
        val origH = bounds.outHeight
        if (origW <= 0 || origH <= 0) return rawBytes

        val maxSide = 768
        var sampleSize = 1
        while ((origW / sampleSize) > maxSide * 2 || (origH / sampleSize) > maxSide * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return rawBytes
        return try {
            val scale = minOf(1f, maxSide.toFloat() / maxOf(decoded.width, decoded.height).toFloat())
            val finalBmp = if (scale < 0.99f) {
                val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            } else {
                decoded
            }
            val out = ByteArrayOutputStream()
            finalBmp.compress(Bitmap.CompressFormat.JPEG, 88, out)
            if (finalBmp !== decoded) finalBmp.recycle()
            out.toByteArray()
        } finally {
            decoded.recycle()
        }
    }

    suspend fun searchSimilarArtists(
        rawImageBytes: ByteArray,
        modelName: String? = null,
        topK: Int = 12,
        enableSaucenaoOverride: Boolean? = null,
        enableAscii2dOverride: Boolean? = null,
        onKaloscopeDone: ((KaloscopeEngineResult) -> Unit)? = null,
        onIqdbDone: ((IqdbEngineResult) -> Unit)? = null,
        onSauceNaoDone: ((ThirdEngineResult) -> Unit)? = null,
        onAscii2dDone: ((ThirdEngineResult) -> Unit)? = null
    ): DualEngineImageSearchResult = withContext(Dispatchers.IO) {
        val startAll = System.currentTimeMillis()
        val config = getConfig()
        val chosenModel = modelName?.takeIf { it.isNotBlank() } ?: config.kaloscopeModel
        val useSauce = enableSaucenaoOverride ?: config.enableSaucenao
        val useAscii = enableAscii2dOverride ?: config.enableAscii2d
        val uploadBytes = prepareUploadJpeg(rawImageBytes)

        val (kaloscopeRes, iqdbRes, sauceRes, asciiRes) = coroutineScope {
            val kDef = async {
                analyzeWithKaloscope(
                    jpegBytes = uploadBytes,
                    baseUrl = config.kaloscopeBaseUrl,
                    modelName = chosenModel,
                    topK = topK.coerceIn(3, 25)
                ).also { onKaloscopeDone?.invoke(it) }
            }
            val iDef = async {
                analyzeWithDanbooruIqdb(
                    jpegBytes = uploadBytes,
                    config = config
                ).also { onIqdbDone?.invoke(it) }
            }
            val sDef = async {
                if (!useSauce) {
                    ThirdEngineResult("SauceNAO", skipped = true).also { onSauceNaoDone?.invoke(it) }
                } else {
                    analyzeWithSauceNao(uploadBytes, config.saucenaoApiKey).also { onSauceNaoDone?.invoke(it) }
                }
            }
            val aDef = async {
                if (!useAscii) {
                    ThirdEngineResult("ASCII2D", skipped = true).also { onAscii2dDone?.invoke(it) }
                } else {
                    analyzeWithAscii2d(uploadBytes).also { onAscii2dDone?.invoke(it) }
                }
            }
            Quad(kDef.await(), iDef.await(), sDef.await(), aDef.await())
        }

        // Merge artist tags from all 4 engines
        val kaloscopeMap = linkedMapOf<String, Double>()
        for (hit in kaloscopeRes.hits) {
            val clean = hit.artistTag.trim().lowercase(Locale.ROOT).replace(' ', '_')
            if (clean.length >= 2 && !clean.startsWith("banned_artist")) {
                kaloscopeMap.putIfAbsent(clean, hit.probability)
            }
        }

        val iqdbArtistMap = linkedMapOf<String, Int>()
        for (post in iqdbRes.posts) {
            for (tag in post.artistTags) {
                val clean = tag.trim().lowercase(Locale.ROOT).replace(' ', '_')
                if (clean.length >= 2 && !clean.startsWith("banned_artist")) {
                    val existing = iqdbArtistMap[clean] ?: 0
                    if (post.similarityPercent > existing) iqdbArtistMap[clean] = post.similarityPercent
                }
            }
        }

        val sauceArtistMap = linkedMapOf<String, Int>()
        for (hit in (sauceRes.hits + asciiRes.hits)) {
            val tag = hit.resolvedDanbooruTag?.trim()?.lowercase(Locale.ROOT)?.replace(' ', '_')
            if (!tag.isNullOrBlank() && tag.length >= 2 && !tag.startsWith("banned_artist")) {
                val existing = sauceArtistMap[tag] ?: 0
                if (hit.similarityPercent > existing) sauceArtistMap[tag] = hit.similarityPercent
            }
        }

        data class MergedCandidate(
            val tag: String,
            val kaloscopeProb: Double?,
            val iqdbSim: Int?,
            val sauceSim: Int?,
            val hitCount: Int,
            val sortScore: Double
        )

        val allTags = (sauceArtistMap.keys + iqdbArtistMap.keys + kaloscopeMap.keys).distinct()
        val candidates = allTags.map { tag ->
            val kProb = kaloscopeMap[tag]
            val iSim = iqdbArtistMap[tag]
            val sSim = sauceArtistMap[tag]
            val hitCount = listOfNotNull(kProb, iSim, sSim).size
            val multiBoost = if (hitCount >= 2) hitCount * 1.8 else 0.0
            val score = multiBoost +
                (sSim?.let { it / 100.0 * 1.1 } ?: 0.0) +
                (iSim?.let { it / 100.0 } ?: 0.0) +
                (kProb ?: 0.0) * 1.5
            MergedCandidate(tag, kProb, iSim, sSim, hitCount, score)
        }.sortedByDescending { it.sortScore }
            .take(topK.coerceIn(5, 20))

        val enriched = coroutineScope {
            candidates.map { cand ->
                async {
                    val sourceLabel = when {
                        cand.hitCount >= 2 -> "${cand.hitCount}引擎命中"
                        cand.sauceSim != null -> "SauceNAO/ASCII2D"
                        cand.iqdbSim != null -> "IQDB 原图"
                        else -> "Kaloscope 画风"
                    }
                    val pctText = cand.kaloscopeProb?.let {
                        String.format(Locale.US, "%.1f%%", it * 100.0)
                    }
                    val reason = buildString {
                        append(sourceLabel)
                        if (pctText != null) append(" · 画风 $pctText")
                        if (cand.iqdbSim != null) append(" · IQDB ${cand.iqdbSim}%")
                        if (cand.sauceSim != null) append(" · 原图 ${cand.sauceSim}%")
                    }
                    val bestPct = maxOf(
                        ((cand.kaloscopeProb ?: 0.0) * 100.0).toInt(),
                        cand.iqdbSim ?: 0,
                        cand.sauceSim ?: 0
                    ).coerceIn(1, 99)

                    val card = danbooruClient.buildArtistCardFromTag(
                        artistTag = cand.tag,
                        customReason = reason,
                        matchPercent = bestPct
                    ) ?: return@async null

                    ImageArtistMatch(
                        artistTag = cand.tag,
                        kaloscopeProbability = cand.kaloscopeProb,
                        iqdbSimilarityPercent = cand.iqdbSim,
                        sauceSimilarityPercent = cand.sauceSim,
                        hitEngineCount = cand.hitCount,
                        matchSource = sourceLabel,
                        card = card
                    )
                }
            }.awaitAll().filterNotNull()
        }

        DualEngineImageSearchResult(
            kaloscope = kaloscopeRes,
            iqdb = iqdbRes,
            saucenao = sauceRes,
            ascii2d = asciiRes,
            matches = enriched,
            totalElapsedMs = System.currentTimeMillis() - startAll
        )
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    private suspend fun analyzeWithSauceNao(
        jpegBytes: ByteArray,
        apiKey: String
    ): ThirdEngineResult {
        val start = System.currentTimeMillis()
        return runCatching {
            val client = apiClient.rawClient().newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()
            val urlBuilder = StringBuilder("https://saucenao.com/search.php?output_type=2&numres=6")
            if (apiKey.isNotBlank()) {
                urlBuilder.append("&api_key=").append(URLEncoder.encode(apiKey, "UTF-8"))
            }
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", "query.jpg", jpegBytes.toRequestBody(JPEG_MEDIA_TYPE))
                .build()
            val req = Request.Builder()
                .url(urlBuilder.toString())
                .header("User-Agent", "PixivRadar/3.3.0 (Android)")
                .post(body)
                .build()

            val respBody = client.newCall(req).execute().use { resp ->
                if (resp.code == 429) error("SauceNAO 频率受限（填免费 API Key 可提额）")
                if (!resp.isSuccessful) error("SauceNAO HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }

            val root = json.parseToJsonElement(respBody).jsonObject
            val results = root["results"] as? JsonArray ?: return@runCatching ThirdEngineResult(
                engineName = "SauceNAO",
                elapsedMs = System.currentTimeMillis() - start
            )

            val rawHits = results.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val header = obj["header"] as? JsonObject ?: return@mapNotNull null
                val data = obj["data"] as? JsonObject ?: return@mapNotNull null
                val sim = header["similarity"]?.jsonPrimitive?.content?.toDoubleOrNull() ?: 0.0
                if (sim < 58.0) return@mapNotNull null

                val thumb = header["thumbnail"]?.jsonPrimitive?.content.orEmpty()
                val title = data["title"]?.jsonPrimitive?.content.orEmpty()
                val pixivId = data["pixiv_id"]?.jsonPrimitive?.longOrNull
                val memberId = data["member_id"]?.jsonPrimitive?.longOrNull
                val memberName = data["member_name"]?.jsonPrimitive?.content.orEmpty()
                val danbooruId = data["danbooru_id"]?.jsonPrimitive?.longOrNull
                val extUrl = (data["ext_urls"] as? JsonArray)?.firstOrNull()?.jsonPrimitive?.content.orEmpty()

                SauceOriginHit(
                    engine = "SauceNAO",
                    similarityPercent = sim.toInt().coerceIn(0, 100),
                    title = title,
                    thumbnailUrl = thumb,
                    pixivIllustId = pixivId,
                    pixivUserId = memberId,
                    pixivUserName = memberName,
                    danbooruPostId = danbooruId,
                    sourceUrl = extUrl
                )
            }.take(4)

            val enriched = coroutineScope {
                rawHits.map { hit ->
                    async {
                        val tag = when {
                            hit.pixivUserId != null ->
                                danbooruClient.quickCheckNaiAvailability(hit.pixivUserId)?.tagName
                            hit.danbooruPostId != null ->
                                danbooruClient.fetchPostById(hit.danbooruPostId)
                                    ?.tagStringArtist?.split(' ')
                                    ?.firstOrNull { it.isNotBlank() && !it.startsWith("banned_artist") }
                            else -> null
                        }
                        hit.copy(resolvedDanbooruTag = tag)
                    }
                }.awaitAll()
            }

            ThirdEngineResult(
                engineName = "SauceNAO",
                hits = enriched,
                elapsedMs = System.currentTimeMillis() - start
            )
        }.getOrElse { e ->
            ThirdEngineResult(
                engineName = "SauceNAO",
                elapsedMs = System.currentTimeMillis() - start,
                error = e.message ?: "SauceNAO 请求失败"
            )
        }
    }

    private suspend fun analyzeWithAscii2d(jpegBytes: ByteArray): ThirdEngineResult {
        val start = System.currentTimeMillis()
        return runCatching {
            val client = apiClient.rawClient().newBuilder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", "query.jpg", jpegBytes.toRequestBody(JPEG_MEDIA_TYPE))
                .build()
            val req = Request.Builder()
                .url("https://ascii2d.net/search/file")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                .post(body)
                .build()

            val html = client.newCall(req).execute().use { resp ->
                if (resp.code == 403) error("ASCII2D 触发 Cloudflare 验证")
                if (!resp.isSuccessful) error("ASCII2D HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }

            val userIds = PIXIV_USER_REGEX.findAll(html)
                .mapNotNull { it.groupValues[1].toLongOrNull() }
                .distinct()
                .take(4)
                .toList()
            val artworkIds = PIXIV_ARTWORK_REGEX.findAll(html)
                .mapNotNull { it.groupValues[1].toLongOrNull() }
                .distinct()
                .take(4)
                .toList()

            val hits = coroutineScope {
                userIds.mapIndexed { idx, uid ->
                    async {
                        val tag = danbooruClient.quickCheckNaiAvailability(uid)?.tagName
                        SauceOriginHit(
                            engine = "ASCII2D",
                            similarityPercent = (88 - idx * 6).coerceAtLeast(65),
                            title = "Pixiv 画师 #$uid",
                            pixivIllustId = artworkIds.getOrNull(idx),
                            pixivUserId = uid,
                            pixivUserName = tag ?: "UID $uid",
                            resolvedDanbooruTag = tag,
                            sourceUrl = "https://www.pixiv.net/users/$uid"
                        )
                    }
                }.awaitAll()
            }

            ThirdEngineResult(
                engineName = "ASCII2D",
                hits = hits,
                elapsedMs = System.currentTimeMillis() - start
            )
        }.getOrElse { e ->
            ThirdEngineResult(
                engineName = "ASCII2D",
                elapsedMs = System.currentTimeMillis() - start,
                error = e.message ?: "ASCII2D 请求失败"
            )
        }
    }

    private fun analyzeWithKaloscope(
        jpegBytes: ByteArray,
        baseUrl: String,
        modelName: String,
        topK: Int
    ): KaloscopeEngineResult {
        val start = System.currentTimeMillis()
        return runCatching {
            val client = apiClient.rawClient().newBuilder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .readTimeout(50, TimeUnit.SECONDS)
                .build()

            val uploadBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "files",
                    "query.jpg",
                    jpegBytes.toRequestBody(JPEG_MEDIA_TYPE)
                )
                .build()
            val uploadReq = Request.Builder()
                .url("$baseUrl/gradio_api/upload")
                .header("User-Agent", "PixivRadar/3.3.0 (Android)")
                .post(uploadBody)
                .build()

            val uploadedPath = client.newCall(uploadReq).execute().use { resp ->
                if (!resp.isSuccessful) error("上传失败 (HTTP ${resp.code})")
                val body = resp.body?.string().orEmpty()
                val arr = json.parseToJsonElement(body).jsonArray
                arr.firstOrNull()?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                    ?: error("上传返回路径为空")
            }

            val predictPayload = buildJsonObject {
                put("data", buildJsonArray {
                    add(buildJsonObject {
                        put("path", uploadedPath)
                        put("meta", buildJsonObject {
                            put("_type", "gradio.FileData")
                        })
                    })
                    add(JsonPrimitive(modelName))
                    add(JsonPrimitive(topK))
                    add(JsonPrimitive(0.0))
                })
            }.toString()

            val callReq = Request.Builder()
                .url("$baseUrl/gradio_api/call/predict")
                .header("User-Agent", "PixivRadar/3.3.0 (Android)")
                .post(predictPayload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            val eventId = client.newCall(callReq).execute().use { resp ->
                if (!resp.isSuccessful) error("提交推理失败 (HTTP ${resp.code})")
                val body = resp.body?.string().orEmpty()
                json.parseToJsonElement(body).jsonObject["event_id"]?.jsonPrimitive?.content
                    ?.takeIf { it.isNotBlank() } ?: error("未返回 event_id")
            }

            val sseReq = Request.Builder()
                .url("$baseUrl/gradio_api/call/predict/$eventId")
                .header("User-Agent", "PixivRadar/3.3.0 (Android)")
                .header("Accept", "text/event-stream")
                .get()
                .build()

            var completeDataJson: String? = null
            var sseError: String? = null

            client.newCall(sseReq).execute().use { resp ->
                if (!resp.isSuccessful) error("获取推理结果失败 (HTTP ${resp.code})")
                val reader = resp.body?.charStream()?.buffered() ?: error("SSE 响应为空")
                var currentEvent = ""
                reader.useLines { lines ->
                    for (line in lines) {
                        val trimmed = line.trim()
                        if (trimmed.startsWith("event:")) {
                            currentEvent = trimmed.removePrefix("event:").trim()
                        } else if (trimmed.startsWith("data:")) {
                            val payload = trimmed.removePrefix("data:").trim()
                            if (currentEvent == "complete") {
                                completeDataJson = payload
                                break
                            } else if (currentEvent == "error") {
                                sseError = payload.ifBlank { "远端 Space 推理出错" }
                                break
                            }
                        }
                    }
                }
            }

            if (sseError != null) error(sseError!!)
            val dataStr = completeDataJson ?: error("推理超时或未返回结果")
            val dataArr = json.parseToJsonElement(dataStr).jsonArray

            val hits = parseKaloscopeOutput(dataArr)
            val meta = dataArr.getOrNull(3)?.jsonPrimitive?.content.orEmpty()
            KaloscopeEngineResult(
                hits = hits,
                elapsedMs = System.currentTimeMillis() - start,
                modelUsed = modelName,
                runtimeMeta = meta,
                error = if (hits.isEmpty()) "未解析到画师匹配结果" else null
            )
        }.getOrElse { e ->
            KaloscopeEngineResult(
                hits = emptyList(),
                elapsedMs = System.currentTimeMillis() - start,
                modelUsed = modelName,
                error = e.message ?: "Kaloscope 请求失败"
            )
        }
    }

    private fun parseKaloscopeOutput(dataArr: JsonArray): List<KaloscopeArtistHit> {
        val result = mutableListOf<KaloscopeArtistHit>()
        val jsonMapStr = dataArr.getOrNull(2)?.let { elem ->
            if (elem is JsonPrimitive) elem.content else null
        }
        if (!jsonMapStr.isNullOrBlank()) {
            runCatching {
                val obj = json.parseToJsonElement(jsonMapStr).jsonObject
                for ((artist, probElem) in obj) {
                    val prob = probElem.jsonPrimitive.doubleOrNull ?: continue
                    val clean = artist.trim()
                    if (clean.isNotBlank()) {
                        result.add(KaloscopeArtistHit(clean, prob))
                    }
                }
            }
        }
        if (result.isNotEmpty()) return result.sortedByDescending { it.probability }

        val dfObj = dataArr.getOrNull(1) as? JsonObject
        val rows = dfObj?.get("data") as? JsonArray
        if (rows != null) {
            val mdLinkRegex = Regex("""\[([^\]]+)]""")
            for (rowElem in rows) {
                val row = rowElem as? JsonArray ?: continue
                val rawArtist = row.getOrNull(1)?.jsonPrimitive?.content.orEmpty()
                val tag = mdLinkRegex.find(rawArtist)?.groupValues?.getOrNull(1) ?: rawArtist
                val scoreStr = row.lastOrNull()?.jsonPrimitive?.content.orEmpty().replace("%", "").trim()
                val prob = (scoreStr.toDoubleOrNull() ?: 0.0) / 100.0
                if (tag.isNotBlank()) result.add(KaloscopeArtistHit(tag.trim(), prob))
            }
        }
        if (result.isNotEmpty()) return result.sortedByDescending { it.probability }

        val rawCsv = dataArr.getOrNull(0)?.jsonPrimitive?.content.orEmpty()
        rawCsv.split(',').map { it.trim() }.filter { it.isNotBlank() }.forEachIndexed { idx, tag ->
            result.add(KaloscopeArtistHit(tag, (0.5 / (idx + 1)).coerceAtLeast(0.01)))
        }
        return result
    }

    private suspend fun analyzeWithDanbooruIqdb(
        jpegBytes: ByteArray,
        config: ImageSearchEngineConfig
    ): IqdbEngineResult {
        val start = System.currentTimeMillis()
        if (config.hasDanbooruAuth) {
            val official = queryDanbooruOfficialIqdb(jpegBytes, config.danbooruLogin, config.danbooruApiKey)
            if (official.isSuccess) {
                return IqdbEngineResult(
                    posts = official.getOrDefault(emptyList()),
                    elapsedMs = System.currentTimeMillis() - start,
                    usedOfficialApi = true
                )
            }
        }
        return runCatching {
            val matchedPairs = queryPublicDanbooruIqdb(jpegBytes)
            val posts = coroutineScope {
                matchedPairs.take(5).map { (postId, sim) ->
                    async {
                        val dto = danbooruClient.fetchPostById(postId) ?: return@async null
                        val artists = dto.tagStringArtist
                            .split(' ')
                            .map { it.trim() }
                            .filter { it.isNotBlank() && !it.startsWith("banned_artist") }
                        IqdbMatchedPost(
                            postId = dto.id,
                            similarityPercent = sim,
                            artistTags = artists,
                            previewUrl = dto.previewFileUrl ?: dto.largeFileUrl.orEmpty(),
                            largeUrl = dto.largeFileUrl ?: dto.fileUrl ?: dto.previewFileUrl.orEmpty(),
                            pixivId = dto.pixivId,
                            favCount = dto.favCount
                        )
                    }
                }.awaitAll().filterNotNull()
            }
            IqdbEngineResult(
                posts = posts,
                elapsedMs = System.currentTimeMillis() - start,
                usedOfficialApi = false
            )
        }.getOrElse { e ->
            IqdbEngineResult(
                posts = emptyList(),
                elapsedMs = System.currentTimeMillis() - start,
                usedOfficialApi = false,
                error = e.message ?: "IQDB 反查失败"
            )
        }
    }

    private fun queryDanbooruOfficialIqdb(
        jpegBytes: ByteArray,
        login: String,
        apiKey: String
    ): Result<List<IqdbMatchedPost>> = runCatching {
        val client = apiClient.rawClient().newBuilder()
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "query.jpg", jpegBytes.toRequestBody(JPEG_MEDIA_TYPE))
            .build()
        val req = Request.Builder()
            .url("https://danbooru.donmai.us/iqdb_queries.json")
            .header("User-Agent", "PixivRadar/3.3.0 (Android)")
            .header("Authorization", Credentials.basic(login, apiKey))
            .post(body)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Danbooru IQDB HTTP ${resp.code}")
            val str = resp.body?.string().orEmpty()
            val items = json.decodeFromString(ListSerializer(DanbooruIqdbItemDto.serializer()), str)
            items.mapNotNull { item ->
                val post = item.post ?: return@mapNotNull null
                val sim = item.score.toInt().coerceIn(0, 100)
                if (sim < 55) return@mapNotNull null
                val artists = post.tagStringArtist
                    .split(' ')
                    .map { it.trim() }
                    .filter { it.isNotBlank() && !it.startsWith("banned_artist") }
                IqdbMatchedPost(
                    postId = post.id,
                    similarityPercent = sim,
                    artistTags = artists,
                    previewUrl = post.previewFileUrl ?: post.largeFileUrl.orEmpty(),
                    largeUrl = post.largeFileUrl ?: post.fileUrl ?: post.previewFileUrl.orEmpty(),
                    pixivId = post.pixivId,
                    favCount = post.favCount
                )
            }
        }
    }

    private fun queryPublicDanbooruIqdb(jpegBytes: ByteArray): List<Pair<Long, Int>> {
        val client = apiClient.rawClient().newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "query.jpg", jpegBytes.toRequestBody(JPEG_MEDIA_TYPE))
            .build()
        val req = Request.Builder()
            .url("https://danbooru.iqdb.org/")
            .header("User-Agent", "PixivRadar/3.3.0 (Android)")
            .post(body)
            .build()
        val html = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("公共 IQDB HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }
        val hits = linkedMapOf<Long, Int>()
        for (m in IQDB_POST_REGEX.findAll(html)) {
            val postId = m.groupValues[1].toLongOrNull() ?: continue
            val sim = m.groupValues[2].toIntOrNull() ?: continue
            if (sim >= 60) {
                val prev = hits[postId] ?: 0
                if (sim > prev) hits[postId] = sim
            }
        }
        if (hits.isEmpty()) {
            for (m in IQDB_ALT_REGEX.findAll(html)) {
                val sim = m.groupValues[1].toIntOrNull() ?: continue
                val postId = m.groupValues[2].toLongOrNull() ?: continue
                if (sim >= 60) {
                    val prev = hits[postId] ?: 0
                    if (sim > prev) hits[postId] = sim
                }
            }
        }
        return hits.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }
}

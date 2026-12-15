package com.pixivradar.app.pixiv

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLEncoder

class GelbooruClient(
    private val context: Context,
    private val apiClient: PixivApiClient
) {
    companion object {
        private val KANA_DIGRAPHS = mapOf(
            "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo",
            "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho",
            "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho",
            "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo",
            "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo",
            "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo",
            "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo",
            "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
            "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo",
            "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo",
            "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo",
            "ふぁ" to "fa", "ふぃ" to "fi", "ふぇ" to "fe", "ふぉ" to "fo"
        )
        private val KANA_SINGLE = mapOf(
            'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
            'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
            'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
            'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
            'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
            'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
            'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
            'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
            'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
            'わ' to "wa", 'を' to "wo", 'ん' to "n",
            'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
            'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
            'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
            'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
            'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po"
        )
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val prefs: SharedPreferences by lazy {
        context.getSharedPreferences("gelbooru_creds", Context.MODE_PRIVATE)
    }

    fun getUserId(): String = prefs.getString("user_id", "").orEmpty().trim()
    fun getApiKey(): String = prefs.getString("api_key", "").orEmpty().trim()
    fun hasCredentials(): Boolean = getUserId().isNotBlank() && getApiKey().isNotBlank()

    fun saveCredentials(userId: String, apiKey: String) {
        prefs.edit()
            .putString("user_id", userId.trim())
            .putString("api_key", apiKey.trim())
            .apply()
    }

    private fun authSuffix(): String {
        if (!hasCredentials()) return ""
        return "&api_key=${URLEncoder.encode(getApiKey(), "UTF-8")}&user_id=${URLEncoder.encode(getUserId(), "UTF-8")}"
    }

    suspend fun testConnection(): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val start = System.currentTimeMillis()
            val url = "https://gelbooru.com/index.php?page=dapi&s=tag&q=index&json=1&limit=1${authSuffix()}"
            val body = httpGet(url) ?: error("Gelbooru 连接失败")
            if (body.contains("Missing authentication", ignoreCase = true)) {
                error("Gelbooru 需要配置 User ID 与 API Key")
            }
            System.currentTimeMillis() - start
        }
    }

    suspend fun lookupArtistHit(
        userName: String,
        account: String,
        twitterAccount: String,
        sampleIllustIds: List<Long>
    ): Pair<BooruArtistHit?, Boolean> = withContext(Dispatchers.IO) {
        if (!hasCredentials()) return@withContext (null to false)
        for (pid in sampleIllustIds.take(2)) {
            val hit = lookupBySourcePid(pid)
            if (hit != null) return@withContext (hit to true)
        }
        val candidates = buildNameCandidates(userName, account, twitterAccount)
        for ((cand, method) in candidates) {
            val hit = lookupArtistTagByCandidate(cand, method)
            if (hit != null) return@withContext (hit to true)
        }
        null to true
    }

    suspend fun fetchArtistSamplePosts(artistTag: String, limit: Int = 6): List<DanbooruPostDto> =
        withContext(Dispatchers.IO) {
            if (!hasCredentials() || artistTag.isBlank()) return@withContext emptyList()
            val clean = artistTag.trim().lowercase().replace(' ', '_')
            val url = "https://gelbooru.com/index.php?page=dapi&s=post&q=index&json=1&limit=$limit&tags=${URLEncoder.encode(clean, "UTF-8")}${authSuffix()}"
            val body = httpGet(url) ?: return@withContext emptyList()
            val posts = extractArray(body, "post") ?: return@withContext emptyList()
            posts.mapNotNull { el ->
                val obj = el.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content?.toLongOrNull() ?: return@mapNotNull null
                val preview = obj["preview_url"]?.jsonPrimitive?.content
                val sample = obj["sample_url"]?.jsonPrimitive?.content
                val fileUrl = obj["file_url"]?.jsonPrimitive?.content
                if (preview.isNullOrBlank() && sample.isNullOrBlank() && fileUrl.isNullOrBlank()) {
                    return@mapNotNull null
                }
                val tags = obj["tags"]?.jsonPrimitive?.content.orEmpty()
                val score = obj["score"]?.jsonPrimitive?.intOrNull ?: 0
                DanbooruPostDto(
                    id = id,
                    previewFileUrl = preview ?: sample ?: fileUrl,
                    largeFileUrl = sample ?: fileUrl ?: preview,
                    fileUrl = fileUrl ?: sample ?: preview,
                    tagStringArtist = clean,
                    tagStringGeneral = tags,
                    score = score,
                    favCount = score
                )
            }
        }

    suspend fun lookupExactTag(tagName: String, method: String = "精确标签"): BooruArtistHit? =
        withContext(Dispatchers.IO) {
            if (!hasCredentials() || tagName.isBlank()) return@withContext null
            lookupArtistTagByCandidate(tagName, method)
        }

    private fun lookupBySourcePid(pid: Long): BooruArtistHit? {
        val url = "https://gelbooru.com/index.php?page=dapi&s=post&q=index&json=1&limit=1&tags=source:*$pid*${authSuffix()}"
        val body = httpGet(url) ?: return null
        val posts = extractArray(body, "post") ?: return null
        val first = posts.firstOrNull()?.jsonObject ?: return null
        val tagsStr = first["tags"]?.jsonPrimitive?.content.orEmpty()
        for (tag in tagsStr.split(' ').filter { it.isNotBlank() }.take(30)) {
            val hit = lookupArtistTagByCandidate(tag, "PID反查")
            if (hit != null) return hit
        }
        return null
    }

    private fun lookupArtistTagByCandidate(candidate: String, method: String): BooruArtistHit? {
        val clean = candidate.trim().lowercase().replace(' ', '_')
        if (clean.length < 2) return null
        val url = "https://gelbooru.com/index.php?page=dapi&s=tag&q=index&json=1&name=${URLEncoder.encode(clean, "UTF-8")}${authSuffix()}"
        val body = httpGet(url) ?: return null
        val arr = extractArray(body, "tag") ?: return null
        val tagObj = arr.firstOrNull()?.jsonObject ?: return null
        val type = tagObj["type"]?.jsonPrimitive?.intOrNull ?: -1
        val count = tagObj["count"]?.jsonPrimitive?.intOrNull ?: 0
        val name = tagObj["name"]?.jsonPrimitive?.content.orEmpty()
        return if (type == 1 && name.isNotBlank()) {
            BooruArtistHit(BooruSource.GELBOORU, name, count, method)
        } else null
    }

    private fun httpGet(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "PixivRadar/2.0.0 (Android)")
            .get()
            .build()
        return runCatching {
            apiClient.rawClient().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) null else resp.body?.string()
            }
        }.getOrNull()
    }

    private fun extractArray(body: String, wrapperKey: String): JsonArray? {
        return runCatching {
            val el = json.parseToJsonElement(body)
            when (el) {
                is JsonArray -> el
                is JsonObject -> el[wrapperKey]?.jsonArray
                else -> null
            }
        }.getOrNull()
    }

    internal fun buildNameCandidates(
        userName: String,
        account: String,
        twitterAccount: String
    ): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        fun addCand(raw: String, method: String) {
            val cleaned = raw.trim().lowercase().replace(Regex("[^a-z0-9_\\-()]"), "_")
                .replace(Regex("_+"), "_").trim('_')
            if (cleaned.length >= 2 && list.none { it.first == cleaned }) {
                list.add(cleaned to method)
            }
        }
        if (twitterAccount.isNotBlank()) addCand(twitterAccount, "Twitter")
        if (account.isNotBlank() && !account.startsWith("user_")) addCand(account, "Pixiv账号")
        if (userName.isNotBlank()) {
            addCand(userName, "画师名")
            val romaji = kanaToRomaji(userName)
            if (romaji != userName.lowercase()) addCand(romaji, "假名罗马音")
        }
        return list.take(5)
    }

    private fun kanaToRomaji(input: String): String {
        val hira = buildString {
            for (ch in input) {
                if (ch in '\u30A1'..'\u30F6') append((ch.code - 0x60).toChar()) else append(ch)
            }
        }
        val sb = StringBuilder()
        var i = 0
        while (i < hira.length) {
            if (i + 1 < hira.length) {
                val two = hira.substring(i, i + 2)
                val mapped = KANA_DIGRAPHS[two]
                if (mapped != null) {
                    sb.append(mapped)
                    i += 2
                    continue
                }
            }
            val ch = hira[i]
            val single = KANA_SINGLE[ch]
            if (single != null) sb.append(single) else sb.append(ch)
            i++
        }
        return sb.toString()
    }
}

package com.pixivradar.app.pixiv

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ln
import kotlin.random.Random

class DanbooruClient(
    private val apiClient: PixivApiClient,
    private val gelbooruClient: GelbooruClient
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<Long, DanbooruArtistInfo>()
    private val reverseRateLimit = Semaphore(4)

    companion object {
        private val IMPURE_TAGS = setOf(
            "comic", "4koma", "monochrome", "greyscale", "sketch", "lineart", "manga", "silent_comic"
        )

        /**
         * NovelAI V4/V4.5 empirical sweet-spot curve:
         * Artists with 80..450 Danbooru posts exhibit the strongest & cleanest style retention;
         * very low (<30) under-fit, while multi-thousand-post artists often dilute across eras.
         */
        fun computeNaiSweetSpotScore(postCount: Int?): Double {
            if (postCount == null || postCount <= 0) return 1.0
            return when {
                postCount < 20 -> 0.45
                postCount < 80 -> 0.70 + (postCount - 20) / 60.0 * 0.30
                postCount <= 450 -> 1.08 + (1.0 - abs(postCount - 220) / 230.0) * 0.12
                postCount <= 1500 -> 1.05 - (postCount - 450) / 1050.0 * 0.20
                else -> (0.85 - ln((postCount / 1500.0).coerceAtLeast(1.0)) * 0.10).coerceAtLeast(0.62)
            }
        }
    }

    fun clearCache() {
        cache.clear()
    }

    suspend fun lookupArtist(
        pixivUid: Long,
        userName: String = "",
        account: String = "",
        twitterAccount: String = "",
        sampleIllustIds: List<Long> = emptyList()
    ): DanbooruArtistInfo = withContext(Dispatchers.IO) {
        cache[pixivUid]?.let { return@withContext it }

        val result = coroutineScope {
            val danDef = async { queryDanbooruByPixivUid(pixivUid) }
            val gelDef = async {
                gelbooruClient.lookupArtistHit(userName, account, twitterAccount, sampleIllustIds)
            }
            val danRes = danDef.await()
            val (gelHit, _) = gelDef.await()
            val hits = mutableListOf<BooruArtistHit>()
            val danHit = danRes.getOrNull()
            if (danHit != null) hits.add(danHit)
            if (gelHit != null) hits.add(gelHit)
            else if (danHit != null && gelbooruClient.hasCredentials()) {
                gelbooruClient.lookupExactTag(danHit.tagName, "同Tag校验")?.let { hits.add(it) }
            }
            val err = if (hits.isEmpty()) danRes.exceptionOrNull()?.message else null
            DanbooruArtistInfo(pixivUid = pixivUid, hits = hits, error = err)
        }
        cache[pixivUid] = result
        result
    }

    /**
     * Lightweight concurrent check used on Radar cards to show NAI availability badge.
     */
    suspend fun quickCheckNaiAvailability(
        pixivUid: Long,
        userName: String = "",
        account: String = "",
        sampleIllustIds: List<Long> = emptyList()
    ): BooruArtistHit? =
        withContext(Dispatchers.IO) {
            cache[pixivUid]?.bestHit?.let { return@withContext it }
            var hit = reverseRateLimit.withPermit {
                queryDanbooruByPixivUid(pixivUid).getOrNull()
            }
            if (hit == null && gelbooruClient.hasCredentials() &&
                (userName.isNotBlank() || account.isNotBlank() || sampleIllustIds.isNotEmpty())
            ) {
                val (gelHit, _) = reverseRateLimit.withPermit {
                    gelbooruClient.lookupArtistHit(userName, account, "", sampleIllustIds)
                }
                hit = gelHit
            }
            if (hit != null) {
                cache[pixivUid] = DanbooruArtistInfo(pixivUid = pixivUid, hits = listOf(hit))
            }
            hit
        }

    /**
     * v3.0 Danbooru /related_tag.json co-occurrence expansion:
     * Given a KEEP artist tag, retrieves co-occurring artist tags weighted by cosine similarity.
     */
    suspend fun fetchRelatedArtistTags(
        seedArtistTag: String,
        limit: Int = 25
    ): List<Pair<String, Double>> = withContext(Dispatchers.IO) {
        val clean = seedArtistTag.trim().lowercase(Locale.ROOT).replace(' ', '_')
        if (clean.isBlank()) return@withContext emptyList()
        val url = "https://danbooru.donmai.us/related_tag.json?query=${URLEncoder.encode(clean, "UTF-8")}" +
            "&category=Artist&limit=$limit"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "PixivRadar/3.0.0 (Android)")
            .get()
            .build()
        runCatching {
            apiClient.rawClient().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string().orEmpty()
                val parsed = json.decodeFromString(DanbooruRelatedTagResponse.serializer(), body)
                parsed.relatedTags
                    .filter { it.tag.category == 1 && it.tag.name.isNotBlank() && it.tag.name != clean }
                    .map { it.tag.name to it.cosineSimilarity }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * v3.0 Booru-First Reverse Discovery for NovelAI users:
     * - When user has KEEP artists in StylePool and no manual styleTag override, blends
     *   60% Danbooru /related_tag.json co-occurrence expansion + 40% sweet-spot random exploration.
     * - Evaluates style purity (penalizing monochrome/comic/sketch-heavy portfolios).
     */
    suspend fun discoverArtistsReverse(
        postRange: DanbooruPostRange,
        styleTag: String,
        excludedNormalizedTags: Set<String>,
        seedNaiTags: List<String> = emptyList(),
        limit: Int = 18
    ): List<DiscoveredArtistCard> = withContext(Dispatchers.IO) {
        val rng = Random(System.currentTimeMillis())
        // Map of artistTag -> Pair(postCount, coOccurrenceSeedTagOrNull)
        val candidateTags = linkedMapOf<String, Pair<Int, String?>>()
        val cleanStyle = styleTag.trim().lowercase(Locale.ROOT).replace(' ', '_')

        if (cleanStyle.isNotBlank()) {
            val encoded = URLEncoder.encode("$cleanStyle order:random", "UTF-8")
            val postsUrl = "https://danbooru.donmai.us/posts.json?tags=$encoded&limit=80"
            val posts = fetchPosts(postsUrl)
            val artistNames = posts
                .flatMap { it.tagStringArtist.split(' ') }
                .map { it.trim().lowercase(Locale.ROOT) }
                .filter { it.length >= 2 && it !in excludedNormalizedTags && !it.startsWith("banned_artist") }
                .distinct()
                .shuffled(rng)
                .take(40)

            coroutineScope {
                artistNames.map { tag ->
                    async {
                        reverseRateLimit.withPermit {
                            val count = queryDanbooruTagCount(tag)
                            if (count in postRange.minPosts..postRange.maxPosts) tag to count else null
                        }
                    }
                }.awaitAll().filterNotNull().forEach { (t, c) -> candidateTags[t] = c to null }
            }
        } else {
            // 1. 60% Co-occurrence expansion from StylePool KEEP seeds
            val coTarget = if (seedNaiTags.isNotEmpty()) (limit * 0.6).toInt().coerceAtLeast(4) else 0
            if (coTarget > 0) {
                val chosenSeeds = seedNaiTags.distinct().shuffled(rng).take(3)
                val relatedPairs = coroutineScope {
                    chosenSeeds.map { seedTag ->
                        async {
                            reverseRateLimit.withPermit {
                                seedTag to fetchRelatedArtistTags(seedTag, 20)
                            }
                        }
                    }.awaitAll()
                }
                val expandedNames = mutableListOf<Pair<String, String>>()
                for ((seedTag, rels) in relatedPairs) {
                    for ((relTag, _) in rels) {
                        val norm = NaiTagNormalizer.normalize(relTag)
                        if (norm.length >= 2 && norm !in excludedNormalizedTags && !relTag.startsWith("banned_artist")) {
                            expandedNames.add(relTag to seedTag)
                        }
                    }
                }
                coroutineScope {
                    expandedNames.distinctBy { it.first }.shuffled(rng).take(coTarget * 2).map { (tag, seedTag) ->
                        async {
                            reverseRateLimit.withPermit {
                                val count = queryDanbooruTagCount(tag)
                                if (count in postRange.minPosts..postRange.maxPosts) Triple(tag, count, seedTag) else null
                            }
                        }
                    }.awaitAll().filterNotNull().forEach { (t, c, seed) ->
                        candidateTags[t] = c to seed
                    }
                }
            }

            // 2. Fill remaining slots (at least 40%) via random category=1 sweet-spot exploration
            val maxPage = when (postRange) {
                DanbooruPostRange.SWEET_SPOT -> 120
                DanbooruPostRange.MID_TIER -> 45
                DanbooruPostRange.VETERAN -> 18
                DanbooruPostRange.ALL_NAI -> 160
            }
            val pagesToTry = (1..3).map { rng.nextInt(1, maxPage + 1) }.distinct()
            val countFilter = if (postRange.maxPosts >= 200_000) {
                "${postRange.minPosts}.."
            } else {
                "${postRange.minPosts}..${postRange.maxPosts}"
            }
            for (page in pagesToTry) {
                val url = "https://danbooru.donmai.us/tags.json?search[category]=1" +
                    "&search[post_count]=$countFilter&search[order]=count&limit=60&page=$page"
                val tags = fetchTags(url).shuffled(rng)
                for (t in tags) {
                    val norm = NaiTagNormalizer.normalize(t.name)
                    if (norm.length >= 2 && norm !in excludedNormalizedTags && t.postCount >= postRange.minPosts) {
                        candidateTags.putIfAbsent(t.name, t.postCount to null)
                    }
                    if (candidateTags.size >= limit * 2) break
                }
                if (candidateTags.size >= limit * 2) break
            }
        }

        val picked = candidateTags.entries.toList().shuffled(rng).take(limit)
        coroutineScope {
            picked.map { (artistTag, meta) ->
                val (postCount, coSeed) = meta
                async {
                    reverseRateLimit.withPermit {
                        buildReverseCard(artistTag, postCount, cleanStyle, coSeed)
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    private fun computePurityScore(posts: List<DanbooruPostDto>): Float {
        if (posts.isEmpty()) return 1.0f
        var impureCount = 0
        for (p in posts) {
            val tokens = p.tagStringGeneral.split(' ')
            if (tokens.any { it.lowercase(Locale.ROOT) in IMPURE_TAGS }) {
                impureCount++
            }
        }
        val impureRatio = impureCount.toFloat() / posts.size.toFloat()
        return (1.0f - impureRatio * 0.50f).coerceIn(0.45f, 1.0f)
    }

    /**
     * v3.3 Character-Bleed / Style-Drift Detector:
     * Analyzes Danbooru `tag_string_character` distribution across an artist's posts.
     * Returns Triple(dominantCharacterOrNull, dominantRatio 0..1, normalizedShannonEntropy 0..1).
     */
    private fun computeCharacterPollution(posts: List<DanbooruPostDto>): Triple<String?, Float, Float> {
        if (posts.size < 3) return Triple(null, 0f, 1f)
        val counts = hashMapOf<String, Int>()
        var totalMentions = 0
        for (p in posts) {
            val chars = p.tagStringCharacter
                .split(' ')
                .map { it.trim().lowercase(Locale.ROOT) }
                .filter { it.length >= 2 }
                .distinct()
            for (c in chars) {
                counts[c] = (counts[c] ?: 0) + 1
                totalMentions++
            }
        }
        if (counts.isEmpty()) return Triple(null, 0f, 1f)
        val topEntry = counts.maxByOrNull { it.value } ?: return Triple(null, 0f, 1f)
        val ratio = (topEntry.value.toFloat() / posts.size.toFloat()).coerceIn(0f, 1f)
        // Normalized Shannon entropy across character distribution
        val entropy = if (counts.size <= 1 || totalMentions <= 0) {
            0f
        } else {
            var h = 0.0
            for (cnt in counts.values) {
                val p = cnt.toDouble() / totalMentions.toDouble()
                if (p > 0.0) h -= p * ln(p)
            }
            (h / ln(counts.size.toDouble())).toFloat().coerceIn(0f, 1f)
        }
        return Triple(topEntry.key, ratio, entropy)
    }

    private fun buildReverseCard(
        artistTag: String,
        postCount: Int,
        styleTag: String,
        coOccurrenceSeed: String?
    ): DiscoveredArtistCard? {
        val query = if (styleTag.isNotBlank()) "$artistTag $styleTag order:score" else "$artistTag order:score"
        val url = "https://danbooru.donmai.us/posts.json?tags=${URLEncoder.encode(query, "UTF-8")}&limit=14"
        val posts = fetchPosts(url).filter {
            !it.previewFileUrl.isNullOrBlank() || !it.largeFileUrl.isNullOrBlank()
        }
        if (posts.isEmpty()) return null

        val purity = computePurityScore(posts)
        val (domChar, domRatio, charEntropy) = computeCharacterPollution(posts)
        val syntheticUid = 9_000_000_000L + abs(artistTag.hashCode().toLong())
        val firstPreview = posts.first().previewFileUrl ?: posts.first().largeFileUrl.orEmpty()
        val fakeUser = PixivUser(
            id = syntheticUid,
            name = artistTag,
            account = "danbooru:$artistTag",
            profileImageUrls = ProfileImageUrls(medium = firstPreview),
            isFollowed = false
        )
        val sampleIllusts = effectivePosts.take(3).map { p ->
            val preview = p.largeFileUrl ?: p.previewFileUrl.orEmpty()
            val tags = p.tagStringGeneral.split(' ').filter { it.isNotBlank() }.take(12).map { PixivTag(it) }
            PixivIllust(
                id = p.pixivId ?: p.id,
                title = "Danbooru #${p.id}",
                imageUrls = PixivImageUrls(
                    squareMedium = p.previewFileUrl ?: preview,
                    medium = preview,
                    large = p.fileUrl ?: preview
                ),
                user = fakeUser,
                tags = tags,
                totalBookmarks = p.favCount,
                metaSinglePage = PixivMetaSinglePage(originalImageUrl = p.fileUrl ?: preview)
            )
        }
        val avgFav = effectivePosts.map { it.favCount }.average().toInt()
        val reason = when {
            !coOccurrenceSeed.isNullOrBlank() -> "Danbooru 共现 · 关联自 $coOccurrenceSeed · $postCount 图"
            styleTag.isNotBlank() -> "Danbooru 逆向 · #$styleTag · $postCount 图"
            else -> "Danbooru 甜点区 · $postCount 图 (NAI 稳出)"
        }
        val sweetScore = computeNaiSweetSpotScore(postCount)
        return DiscoveredArtistCard(
            user = fakeUser,
            sampleIllusts = sampleIllusts,
            discoveryReason = reason,
            affinityScore = (20.0 * sweetScore * if (coOccurrenceSeed != null) 1.35 else 1.0).toInt().coerceIn(5, 60),
            isFollowed = false,
            inStylePool = false,
            isLikelyAi = false,
            sourceSeedIds = emptyList(),
            avgBookmarks = avgFav,
            hopDepth = if (coOccurrenceSeed != null) 2 else 0,
            danbooruTag = artistTag,
            danbooruPostCount = postCount,
            fromDanbooruReverse = true,
            naiPurityScore = purity,
            dominantCharacter = domChar,
            dominantCharacterRatio = domRatio,
            characterEntropy = charEntropy
        )
    }


    /**
     * Fetches a single Danbooru post by numeric post ID (used by IQDB reverse lookup).
     */
    suspend fun fetchPostById(postId: Long): DanbooruPostDto? = withContext(Dispatchers.IO) {
        reverseRateLimit.withPermit {
            val req = Request.Builder()
                .url("https://danbooru.donmai.us/posts/$postId.json")
                .header("User-Agent", "PixivRadar/3.2.0 (Android)")
                .get()
                .build()
            runCatching {
                apiClient.rawClient().newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    json.decodeFromString(DanbooruPostDto.serializer(), body)
                }
            }.getOrNull()
        }
    }

    /**
     * Attempts to resolve the real Pixiv user ID for a Danbooru artist tag via artist_urls.json.
     */
    suspend fun resolvePixivUidByTag(artistTag: String): Long? = withContext(Dispatchers.IO) {
        val clean = artistTag.trim().lowercase(Locale.ROOT).replace(' ', '_')
        if (clean.isBlank()) return@withContext null
        val url = "https://danbooru.donmai.us/artist_urls.json?search[artist_name]=${URLEncoder.encode(clean, "UTF-8")}&limit=15"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "PixivRadar/3.2.0 (Android)")
            .get()
            .build()
        val pixivRegex = Regex("""pixiv\.net/(?:en/)?users/(\d+)""")
        val memberRegex = Regex("""member(?:_illust)?\.php\?id=(\d+)""")
        runCatching {
            apiClient.rawClient().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                pixivRegex.find(body)?.groupValues?.getOrNull(1)?.toLongOrNull()
                    ?: memberRegex.find(body)?.groupValues?.getOrNull(1)?.toLongOrNull()
            }
        }.getOrNull()
    }

    /**
     * v3.2 Builds a full DiscoveredArtistCard from a Danbooru artist tag (e.g. Kaloscope / IQDB hit),
     * enriching with Danbooru post count, 3 representative artworks, purity score, and real Pixiv UID when available.
     */
    suspend fun buildArtistCardFromTag(
        artistTag: String,
        customReason: String,
        matchPercent: Int = 0
    ): DiscoveredArtistCard? = withContext(Dispatchers.IO) {
        val clean = artistTag.trim().lowercase(Locale.ROOT).replace(' ', '_')
        if (clean.length < 2) return@withContext null

        val (postCount, posts, realPixivUid) = reverseRateLimit.withPermit {
            coroutineScope {
                val countDef = async { queryDanbooruTagCount(clean) }
                val postsDef = async {
                    val url = "https://danbooru.donmai.us/posts.json?tags=${URLEncoder.encode("$clean order:score", "UTF-8")}&limit=14"
                    fetchPosts(url).filter {
                        !it.previewFileUrl.isNullOrBlank() || !it.largeFileUrl.isNullOrBlank()
                    }
                }
                val uidDef = async { resolvePixivUidByTag(clean) }
                Triple(countDef.await(), postsDef.await(), uidDef.await())
            }
        }

        var effectivePosts = posts
        var effectiveCount = postCount
        if (effectivePosts.isEmpty() && gelbooruClient.hasCredentials()) {
            val gelHit = gelbooruClient.lookupExactTag(clean, "Gelbooru补充")
            if (gelHit != null) {
                effectiveCount = maxOf(effectiveCount, gelHit.postCount)
                effectivePosts = gelbooruClient.fetchArtistSamplePosts(gelHit.tagName, limit = 6)
            }
        }
        if (effectivePosts.isEmpty()) return@withContext null

        val purity = computePurityScore(effectivePosts)
        val (domChar, domRatio, charEntropy) = computeCharacterPollution(effectivePosts)
        val effectiveUid = realPixivUid ?: (9_000_000_000L + abs(clean.hashCode().toLong()))
        val firstPreview = effectivePosts.first().previewFileUrl ?: effectivePosts.first().largeFileUrl.orEmpty()
        val user = PixivUser(
            id = effectiveUid,
            name = clean,
            account = if (realPixivUid != null) "pixiv:$realPixivUid" else "danbooru:$clean",
            profileImageUrls = ProfileImageUrls(medium = firstPreview),
            isFollowed = false
        )
        val sampleIllusts = posts.take(3).map { p ->
            val preview = p.largeFileUrl ?: p.previewFileUrl.orEmpty()
            val tags = p.tagStringGeneral.split(' ').filter { it.isNotBlank() }.take(12).map { PixivTag(it) }
            PixivIllust(
                id = p.pixivId ?: p.id,
                title = "Danbooru #${p.id}",
                imageUrls = PixivImageUrls(
                    squareMedium = p.previewFileUrl ?: preview,
                    medium = preview,
                    large = p.fileUrl ?: preview
                ),
                user = user,
                tags = tags,
                totalBookmarks = p.favCount,
                metaSinglePage = PixivMetaSinglePage(originalImageUrl = p.fileUrl ?: preview)
            )
        }
        val avgFav = posts.map { it.favCount }.average().toInt()
        DiscoveredArtistCard(
            user = user,
            sampleIllusts = sampleIllusts,
            discoveryReason = customReason,
            affinityScore = matchPercent.coerceIn(1, 99),
            isFollowed = false,
            inStylePool = false,
            isLikelyAi = false,
            sourceSeedIds = emptyList(),
            avgBookmarks = avgFav,
            hopDepth = 0,
            danbooruTag = clean,
            danbooruPostCount = effectiveCount,
            fromDanbooruReverse = realPixivUid == null,
            memoryMatchPercent = matchPercent.coerceIn(0, 99),
            naiPurityScore = purity,
            dominantCharacter = domChar,
            dominantCharacterRatio = domRatio,
            characterEntropy = charEntropy
        )
    }

    private fun queryDanbooruByPixivUid(pixivUid: Long): Result<BooruArtistHit?> = runCatching {
        val client = apiClient.rawClient()
        val req = Request.Builder()
            .url("https://danbooru.donmai.us/artists.json?search[url_matches]=https://www.pixiv.net/users/$pixivUid&limit=3")
            .header("User-Agent", "PixivRadar/3.0.0 (Android)")
            .get()
            .build()
        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("Danbooru HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }
        val artists = json.decodeFromString(ListSerializer(DanbooruArtistDto.serializer()), body)
        val matched = artists.firstOrNull { !it.isDeleted && it.name.isNotBlank() } ?: return@runCatching null
        val postCount = queryDanbooruTagCount(matched.name)
        BooruArtistHit(BooruSource.DANBOORU, matched.name, postCount, "UID 直查")
    }

    private fun queryDanbooruTagCount(tagName: String): Int {
        val req = Request.Builder()
            .url("https://danbooru.donmai.us/tags.json?search[name]=${URLEncoder.encode(tagName, "UTF-8")}&search[category]=1&limit=1")
            .header("User-Agent", "PixivRadar/3.0.0 (Android)")
            .get()
            .build()
        return runCatching {
            apiClient.rawClient().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use 0
                val body = resp.body?.string().orEmpty()
                val tags = json.decodeFromString(ListSerializer(DanbooruTagDto.serializer()), body)
                tags.firstOrNull()?.postCount ?: 0
            }
        }.getOrDefault(0)
    }

    private fun fetchTags(url: String): List<DanbooruTagDto> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "PixivRadar/3.0.0 (Android)")
            .get()
            .build()
        return runCatching {
            apiClient.rawClient().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string().orEmpty()
                json.decodeFromString(ListSerializer(DanbooruTagDto.serializer()), body)
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchPosts(url: String): List<DanbooruPostDto> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "PixivRadar/3.0.0 (Android)")
            .get()
            .build()
        return runCatching {
            apiClient.rawClient().newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string().orEmpty()
                json.decodeFromString(ListSerializer(DanbooruPostDto.serializer()), body)
            }
        }.getOrDefault(emptyList())
    }
}

package com.pixivradar.app.pixiv

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PixivAuthSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMs: Long,
    val userId: Long,
    val userName: String,
    val userAccount: String,
    val avatarUrl: String = ""
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs >= expiresAtMs - 60_000L
}

@Serializable
data class OAuthTokenResponse(
    @SerialName("access_token") val accessToken: String = "",
    @SerialName("refresh_token") val refreshToken: String = "",
    @SerialName("expires_in") val expiresIn: Long = 3600L,
    val user: OAuthUser? = null
)

@Serializable
data class OAuthUser(
    val id: String = "0",
    val name: String = "",
    val account: String = "",
    @SerialName("profile_image_urls") val profileImageUrls: ProfileImageUrls = ProfileImageUrls()
)

@Serializable
data class ProfileImageUrls(
    val medium: String = "",
    @SerialName("px_170x170") val px170: String = ""
) {
    val best: String get() = medium.ifBlank { px170 }
}

@Serializable
data class PixivUser(
    val id: Long = 0L,
    val name: String = "",
    val account: String = "",
    @SerialName("profile_image_urls") val profileImageUrls: ProfileImageUrls = ProfileImageUrls(),
    @SerialName("is_followed") val isFollowed: Boolean = false,
    val comment: String = ""
)

@Serializable
data class PixivTag(
    val name: String = "",
    @SerialName("translated_name") val translatedName: String? = null
)

@Serializable
data class PixivImageUrls(
    @SerialName("square_medium") val squareMedium: String = "",
    val medium: String = "",
    val large: String = ""
) {
    val bestPreview: String get() = medium.ifBlank { large.ifBlank { squareMedium } }
}

@Serializable
data class PixivMetaSinglePage(
    @SerialName("original_image_url") val originalImageUrl: String? = null
)

@Serializable
data class PixivMetaPage(
    @SerialName("image_urls") val imageUrls: PixivMetaPageImageUrls = PixivMetaPageImageUrls()
)

@Serializable
data class PixivMetaPageImageUrls(
    @SerialName("square_medium") val squareMedium: String = "",
    val medium: String = "",
    val large: String = "",
    val original: String = ""
)

@Serializable
data class PixivIllust(
    val id: Long = 0L,
    val title: String = "",
    val type: String = "illust",
    @SerialName("image_urls") val imageUrls: PixivImageUrls = PixivImageUrls(),
    val caption: String = "",
    val user: PixivUser = PixivUser(),
    val tags: List<PixivTag> = emptyList(),
    @SerialName("create_date") val createDate: String = "",
    @SerialName("page_count") val pageCount: Int = 1,
    val width: Int = 0,
    val height: Int = 0,
    @SerialName("total_view") val totalView: Int = 0,
    @SerialName("total_bookmarks") val totalBookmarks: Int = 0,
    @SerialName("is_bookmarked") val isBookmarked: Boolean = false,
    @SerialName("illust_ai_type") val illustAiType: Int = 0,
    @SerialName("meta_single_page") val metaSinglePage: PixivMetaSinglePage = PixivMetaSinglePage(),
    @SerialName("meta_pages") val metaPages: List<PixivMetaPage> = emptyList()
) {
    val isAiGenerated: Boolean
        get() {
            if (illustAiType == 2) return true
            return tags.any { tag ->
                val n = tag.name.lowercase()
                n == "ai生成" || n == "aiイラスト" || n == "ai_generated" ||
                    n == "novelai" || n == "stablediffusion" || n == "stable_diffusion"
            }
        }

    fun originalUrls(): List<String> {
        if (metaPages.isNotEmpty()) {
            return metaPages.mapNotNull { page ->
                page.imageUrls.original.ifBlank { page.imageUrls.large }.ifBlank { null }
            }
        }
        val single = metaSinglePage.originalImageUrl?.takeIf { it.isNotBlank() }
            ?: imageUrls.large.takeIf { it.isNotBlank() }
        return listOfNotNull(single)
    }
}

@Serializable
data class PixivIllustsResponse(
    val illusts: List<PixivIllust> = emptyList(),
    @SerialName("next_url") val nextUrl: String? = null
)

@Serializable
data class PixivUserPreview(
    val user: PixivUser = PixivUser(),
    val illusts: List<PixivIllust> = emptyList(),
    @SerialName("is_muted") val isMuted: Boolean = false
)

@Serializable
data class PixivUserPreviewsResponse(
    @SerialName("user_previews") val userPreviews: List<PixivUserPreview> = emptyList(),
    @SerialName("next_url") val nextUrl: String? = null
)

@Serializable
data class PixivUserProfile(
    @SerialName("total_follow_users") val totalFollowUsers: Int = 0,
    @SerialName("total_illusts") val totalIllusts: Int = 0,
    @SerialName("total_manga") val totalManga: Int = 0,
    @SerialName("total_illust_bookmarks_public") val totalBookmarksPublic: Int = 0,
    @SerialName("twitter_account") val twitterAccount: String? = null,
    @SerialName("webpage") val webpage: String? = null
)

@Serializable
data class PixivUserDetailResponse(
    val user: PixivUser = PixivUser(),
    val profile: PixivUserProfile = PixivUserProfile()
)


@Serializable
data class PixivComment(
    val id: Long = 0L,
    val comment: String = "",
    val date: String = "",
    val user: PixivUser = PixivUser()
)

@Serializable
data class PixivCommentsResponse(
    val comments: List<PixivComment> = emptyList(),
    @SerialName("next_url") val nextUrl: String? = null
)

@Serializable
data class PixivCommentAddResponse(
    val comment: PixivComment? = null
)

// --- Booru & NovelAI Models ---

enum class BooruSource(val label: String) {
    DANBOORU("Danbooru"),
    GELBOORU("Gelbooru")
}

data class BooruArtistHit(
    val source: BooruSource,
    val tagName: String,
    val postCount: Int,
    val matchMethod: String = ""
)

data class DanbooruArtistInfo(
    val pixivUid: Long,
    val hits: List<BooruArtistHit> = emptyList(),
    val error: String? = null
) {
    val bestHit: BooruArtistHit?
        get() = hits.sortedWith(
            compareByDescending<BooruArtistHit> { it.source == BooruSource.DANBOORU }
                .thenByDescending { it.postCount }
        ).firstOrNull()

    val bestTag: String get() = bestHit?.tagName.orEmpty()
    val bestPostCount: Int get() = bestHit?.postCount ?: 0
    val isNaiReady: Boolean get() = bestPostCount >= 50
}

@Serializable
data class DanbooruArtistDto(
    val id: Long = 0L,
    val name: String = "",
    @SerialName("is_deleted") val isDeleted: Boolean = false
)

@Serializable
data class DanbooruRelatedTagItemDto(
    val tag: DanbooruTagDto = DanbooruTagDto(),
    @SerialName("cosine_similarity") val cosineSimilarity: Double = 0.0,
    @SerialName("jaccard_similarity") val jaccardSimilarity: Double = 0.0
)

@Serializable
data class DanbooruRelatedTagResponse(
    @SerialName("related_tags") val relatedTags: List<DanbooruRelatedTagItemDto> = emptyList()
)

@Serializable
data class DanbooruTagDto(
    val id: Long = 0L,
    val name: String = "",
    val category: Int = 0,
    @SerialName("post_count") val postCount: Int = 0
)

@Serializable
data class DanbooruPostDto(
    val id: Long = 0L,
    @SerialName("preview_file_url") val previewFileUrl: String? = null,
    @SerialName("large_file_url") val largeFileUrl: String? = null,
    @SerialName("file_url") val fileUrl: String? = null,
    @SerialName("tag_string_artist") val tagStringArtist: String = "",
    @SerialName("tag_string_general") val tagStringGeneral: String = "",
    @SerialName("tag_string_character") val tagStringCharacter: String = "",
    val score: Int = 0,
    @SerialName("fav_count") val favCount: Int = 0,
    val source: String = "",
    @SerialName("pixiv_id") val pixivId: Long? = null
)

// --- Discovery Modes & Filters ---

enum class DiscoveryMode(val title: String, val subtitle: String) {
    RELATED_ARTISTS("关联画师", "基于关注/跳板画师分页深挖关联圈"),
    BOOKMARK_RIPPLE("收藏扩散", "沿你收藏的作品向外扩散相似画风"),
    FOLLOWING_GRAPH("关注图谱", "挖掘大神们也在关注的宝藏画师"),
    ANTI_BUBBLE_FEED("破茧推荐", "跳出舒适圈探索全站冷门画风"),
    DANBOORU_REVERSE("Danbooru 逆向", "直接按图量与标签找 100% NAI 可用画师")
}

enum class CreatorTypeFilter(val label: String) {
    ALL("全部画师"),
    HUMAN_ONLY("仅手绘"),
    AI_ONLY("仅 AI")
}

enum class NicheLevel(val label: String, val gamma: Double) {
    BALANCED("均衡", 0.65),
    NICHE("偏小众", 1.25),
    DEEP_NICHE("极度小众", 1.90)
}

enum class DanbooruPostRange(val label: String, val minPosts: Int, val maxPosts: Int) {
    SWEET_SPOT("50~300 图 (小众稳出)", 50, 300),
    MID_TIER("300~1000 图 (高稳画风)", 300, 1000),
    VETERAN("1000+ 图 (经典大触)", 1000, 200_000),
    ALL_NAI("50+ 图 (全部 NAI 可用)", 50, 200_000)
}

enum class NaiTagFormat(val label: String) {
    V4_ARTIST_PREFIX("V4/V4.5/V5: artist:tag"),
    BY_PREFIX("V3 风格: by tag"),
    RAW_TAG("纯标签: tag");

    fun format(rawTag: String): String {
        val clean = rawTag.trim().replace(' ', '_')
        if (clean.isBlank()) return ""
        return when (this) {
            V4_ARTIST_PREFIX -> "artist:$clean"
            BY_PREFIX -> "by ${clean.replace('_', ' ')}"
            RAW_TAG -> clean
        }
    }
}

data class DiscoveredArtistCard(
    val user: PixivUser,
    val sampleIllusts: List<PixivIllust>,
    val discoveryReason: String,
    val affinityScore: Int = 1,
    val isFollowed: Boolean = false,
    val inStylePool: Boolean = false,
    val isLikelyAi: Boolean = false,
    val sourceSeedIds: List<Long> = emptyList(),
    val avgBookmarks: Int = 0,
    val hopDepth: Int = 1,
    val danbooruTag: String? = null,
    val danbooruPostCount: Int? = null,
    val fromDanbooruReverse: Boolean = false,
    val memoryMatchPercent: Int = 0,
    val matchedStyleTags: List<String> = emptyList(),
    val canonicalStyleTags: List<String> = emptyList(),
    val naiPurityScore: Float = 1.0f,
    val dominantCharacter: String? = null,
    val dominantCharacterRatio: Float = 0f,
    val characterEntropy: Float = 1f
) {
    val hasCharacterBleedRisk: Boolean
        get() = !dominantCharacter.isNullOrBlank() && dominantCharacterRatio >= 0.65f

    val isPureStyleClean: Boolean
        get() = (danbooruPostCount ?: 0) >= 30 && naiPurityScore >= 0.85f && dominantCharacterRatio < 0.45f
}

object NaiTagNormalizer {
    private val prefixRegex = Regex("^(artist:|by\\s+)", RegexOption.IGNORE_CASE)
    private val weightPrefixRegex = Regex("^-?\\d+(?:\\.\\d+)?::")
    private val bracketChars = charArrayOf('{', '}', '[', ']', '(', ')')

    fun normalize(input: String): String {
        var s = input.trim()
        s = s.trim(*bracketChars).trim()
        s = weightPrefixRegex.replace(s, "")
        s = s.removeSuffix("::").trim()
        s = prefixRegex.replace(s, "").trim()
        s = s.replace("\\(", "(").replace("\\)", ")")
        s = s.lowercase().replace(Regex("\\s+"), "_")
        return s.trim('_', ',')
    }

    fun parseBulkTags(raw: String): List<Pair<String, String>> {
        if (raw.isBlank()) return emptyList()
        return raw.split(',', '\n', '\r', ';', '，')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .mapNotNull { token ->
                val norm = normalize(token)
                if (norm.length >= 2) norm to token else null
            }
            .distinctBy { it.first }
    }
}

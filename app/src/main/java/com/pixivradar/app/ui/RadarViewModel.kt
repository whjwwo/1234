package com.pixivradar.app.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.ImageLoader
import com.pixivradar.app.PixivRadarApp
import com.pixivradar.app.data.ArtistStateEntity
import com.pixivradar.app.data.FollowedArtistEntity
import com.pixivradar.app.data.ImportedNaiTagEntity
import com.pixivradar.app.data.StylePoolArtistEntity
import com.pixivradar.app.engine.DiscoveryEngine
import com.pixivradar.app.engine.MicroMemoryModel
import com.pixivradar.app.pixiv.CreatorTypeFilter
import com.pixivradar.app.pixiv.DanbooruArtistInfo
import com.pixivradar.app.pixiv.DanbooruPostRange
import com.pixivradar.app.pixiv.DiscoveredArtistCard
import com.pixivradar.app.pixiv.DiscoveryMode
import com.pixivradar.app.pixiv.ImageArtistMatch
import com.pixivradar.app.pixiv.ImageArtistSearchClient
import com.pixivradar.app.pixiv.ImageSearchEngineConfig
import com.pixivradar.app.pixiv.IqdbEngineResult
import com.pixivradar.app.pixiv.KaloscopeEngineResult
import com.pixivradar.app.pixiv.ThirdEngineResult
import com.pixivradar.app.pixiv.NaiTagFormat
import com.pixivradar.app.pixiv.NaiTagNormalizer
import com.pixivradar.app.pixiv.NicheLevel
import com.pixivradar.app.pixiv.PixivApiClient
import com.pixivradar.app.pixiv.PixivAuthSession
import com.pixivradar.app.pixiv.PixivComment
import com.pixivradar.app.pixiv.PixivIllust
import com.pixivradar.app.pixiv.PixivUser
import com.pixivradar.app.pixiv.PixivUserDetailResponse
import com.pixivradar.app.pixiv.PixivUserPreview
import com.pixivradar.app.ui.theme.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ExploreTabMode(val label: String) {
    RANKING("排行榜"),
    SEARCH_ILLUSTS("搜作品"),
    SEARCH_USERS("搜画师")
}

enum class RankingMode(val apiValue: String, val label: String) {
    DAY("day", "日榜"),
    WEEK("week", "周榜"),
    MONTH("month", "月榜"),
    DAY_ROOKIE("day_rookie", "新人榜"),
    DAY_AI("day_ai", "AI 榜")
}

data class RadarUiState(
    val mode: DiscoveryMode = DiscoveryMode.RELATED_ARTISTS,
    val creatorFilter: CreatorTypeFilter = CreatorTypeFilter.HUMAN_ONLY,
    val nicheLevel: NicheLevel = NicheLevel.NICHE,
    val excludeFollowed: Boolean = true,
    val excludeSeen: Boolean = true,
    val excludeStylePool: Boolean = true,
    val multiHopEnabled: Boolean = true,
    val enableNaiPrecheck: Boolean = true,
    val onlyNaiAvailable: Boolean = false,
    val danbooruPostRange: DanbooruPostRange = DanbooruPostRange.SWEET_SPOT,
    val danbooruStyleTag: String = "",
    val softSeenExpireDays: Int = 0, // 0 = strict zero-repeat
    val naiTagFormat: NaiTagFormat = NaiTagFormat.V4_ARTIST_PREFIX,
    val pinnedSeedArtist: PixivUser? = null,
    val cards: List<DiscoveredArtistCard> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null
)

data class ExploreUiState(
    val tabMode: ExploreTabMode = ExploreTabMode.RANKING,
    val rankingMode: RankingMode = RankingMode.DAY,
    val query: String = "",
    val excludeFollowed: Boolean = false,
    val illusts: List<PixivIllust> = emptyList(),
    val users: List<PixivUserPreview> = emptyList(),
    val nextUrl: String? = null,
    val loading: Boolean = false,
    val error: String? = null
)

data class ArtistProfileUiState(
    val user: PixivUser,
    val detail: PixivUserDetailResponse? = null,
    val works: List<PixivIllust> = emptyList(),
    val nextUrl: String? = null,
    val booruInfo: DanbooruArtistInfo? = null,
    val loading: Boolean = false,
    val error: String? = null
)

data class IllustDetailUiState(
    val illusts: List<PixivIllust>,
    val currentIndex: Int = 0,
    val downloading: Boolean = false,
    val comments: List<PixivComment> = emptyList(),
    val commentsLoading: Boolean = false,
    val commentsError: String? = null,
    val sendingComment: Boolean = false,
    val artistDetail: PixivUserDetailResponse? = null
) {
    val illust: PixivIllust get() = illusts.getOrElse(currentIndex) { illusts.first() }
}

data class FollowFeedUiState(
    val illusts: List<PixivIllust> = emptyList(),
    val nextUrl: String? = null,
    val loading: Boolean = false,
    val error: String? = null
)

data class MyBookmarksUiState(
    val illusts: List<PixivIllust> = emptyList(),
    val nextUrl: String? = null,
    val loading: Boolean = false,
    val error: String? = null
)

data class MyFollowingUiState(
    val users: List<PixivUserPreview> = emptyList(),
    val nextUrl: String? = null,
    val loading: Boolean = false,
    val error: String? = null
)

data class ImageSearchUiState(
    val sourceLabel: String = "",
    val previewUri: Uri? = null,
    val previewUrl: String? = null,
    val imageBytes: ByteArray? = null,
    val selectedModel: String = ImageArtistSearchClient.DEFAULT_KALOSCOPE_MODEL,
    val topK: Int = 12,
    val enableSaucenao: Boolean = true,
    val enableAscii2d: Boolean = false,
    val hideBlacklisted: Boolean = false,
    val loading: Boolean = false,
    val kaloscopeLoading: Boolean = false,
    val iqdbLoading: Boolean = false,
    val saucenaoLoading: Boolean = false,
    val ascii2dLoading: Boolean = false,
    val kaloscopeResult: KaloscopeEngineResult? = null,
    val iqdbResult: IqdbEngineResult? = null,
    val saucenaoResult: ThirdEngineResult? = null,
    val ascii2dResult: ThirdEngineResult? = null,
    val matches: List<ImageArtistMatch> = emptyList(),
    val totalElapsedMs: Long = 0L,
    val error: String? = null
)

class RadarViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PixivRadarApp
    private val dao = app.database.radarDao()
    private val authManager = app.authManager
    private val apiClient = app.apiClient
    private val danbooruClient = app.danbooruClient
    private val gelbooruClient = app.gelbooruClient
    private val memoryModel = app.microMemoryModel
    private val engine = app.discoveryEngine
    private val imageSearchClient = app.imageArtistSearchClient
    private val backupManager = app.backupManager
    private val settingsPrefs = application.getSharedPreferences("pixiv_radar_v2_prefs", Context.MODE_PRIVATE)

    @Volatile
    var imageLoader: ImageLoader = apiClient.buildPixivImageLoader()
        private set

    val session: StateFlow<PixivAuthSession?> = authManager.session

    val followedArtists: StateFlow<List<FollowedArtistEntity>> = dao.observeFollowed()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val mutedArtists: StateFlow<List<ArtistStateEntity>> = dao.observeMuted()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val stylePool: StateFlow<List<StylePoolArtistEntity>> = dao.observeStylePool()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val seenCount: StateFlow<Int> = dao.observeSeenCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val importedNaiTagCount: StateFlow<Int> = dao.observeImportedNaiTagCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val memoryEpisodeCount: StateFlow<Int> = dao.observeMemoryEpisodeCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _memoryReport = MutableStateFlow<MicroMemoryModel.MemoryConsolidationReport?>(null)
    val memoryReport: StateFlow<MicroMemoryModel.MemoryConsolidationReport?> = _memoryReport.asStateFlow()

    private val _activeTab = MutableStateFlow(0)
    val activeTab: StateFlow<Int> = _activeTab.asStateFlow()

    private val _themeMode = MutableStateFlow(loadInitialThemeMode())
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    private val _radarUi = MutableStateFlow(loadInitialRadarUi())
    val radarUi: StateFlow<RadarUiState> = _radarUi.asStateFlow()

    private val _exploreUi = MutableStateFlow(ExploreUiState())
    val exploreUi: StateFlow<ExploreUiState> = _exploreUi.asStateFlow()

    private val _artistSheet = MutableStateFlow<ArtistProfileUiState?>(null)
    val artistSheet: StateFlow<ArtistProfileUiState?> = _artistSheet.asStateFlow()

    private val _illustSheet = MutableStateFlow<IllustDetailUiState?>(null)
    val illustSheet: StateFlow<IllustDetailUiState?> = _illustSheet.asStateFlow()

    private val _followFeedSheet = MutableStateFlow<FollowFeedUiState?>(null)
    val followFeedSheet: StateFlow<FollowFeedUiState?> = _followFeedSheet.asStateFlow()

    private val _myBookmarksSheet = MutableStateFlow<MyBookmarksUiState?>(null)
    val myBookmarksSheet: StateFlow<MyBookmarksUiState?> = _myBookmarksSheet.asStateFlow()

    private val _myFollowingSheet = MutableStateFlow<MyFollowingUiState?>(null)
    private val _imageSearchSheet = MutableStateFlow<ImageSearchUiState?>(null)
    val imageSearchSheet: StateFlow<ImageSearchUiState?> = _imageSearchSheet.asStateFlow()

    private val _testingKaloscope = MutableStateFlow(false)
    val testingKaloscope: StateFlow<Boolean> = _testingKaloscope.asStateFlow()

    private val _kaloscopeTestResult = MutableStateFlow<String?>(null)
    val kaloscopeTestResult: StateFlow<String?> = _kaloscopeTestResult.asStateFlow()
    val myFollowingSheet: StateFlow<MyFollowingUiState?> = _myFollowingSheet.asStateFlow()

    private val _myProfile = MutableStateFlow<PixivUserDetailResponse?>(null)
    val myProfile: StateFlow<PixivUserDetailResponse?> = _myProfile.asStateFlow()

    private val _syncingFollowing = MutableStateFlow(false)
    val syncingFollowing: StateFlow<Boolean> = _syncingFollowing.asStateFlow()

    private val _testingProxy = MutableStateFlow(false)
    val testingProxy: StateFlow<Boolean> = _testingProxy.asStateFlow()

    private val _proxyTestResult = MutableStateFlow<String?>(null)
    val proxyTestResult: StateFlow<String?> = _proxyTestResult.asStateFlow()

    private val _testingGelbooru = MutableStateFlow(false)
    val testingGelbooru: StateFlow<Boolean> = _testingGelbooru.asStateFlow()

    private val _gelbooruTestResult = MutableStateFlow<String?>(null)
    val gelbooruTestResult: StateFlow<String?> = _gelbooruTestResult.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val interactedInBatch = hashSetOf<Long>()

    private fun loadInitialRadarUi(): RadarUiState {
        val formatName = settingsPrefs.getString("nai_tag_format", NaiTagFormat.V4_ARTIST_PREFIX.name)
        val format = runCatching { NaiTagFormat.valueOf(formatName!!) }.getOrDefault(NaiTagFormat.V4_ARTIST_PREFIX)
        val expireDays = settingsPrefs.getInt("soft_seen_expire_days", 0)
        return RadarUiState(
            naiTagFormat = format,
            softSeenExpireDays = expireDays
        )
    }

    private fun loadInitialThemeMode(): AppThemeMode {
        val raw = settingsPrefs.getString("app_theme_mode", AppThemeMode.LIGHT.name)
        return runCatching { AppThemeMode.valueOf(raw!!) }.getOrDefault(AppThemeMode.LIGHT)
    }

    fun setThemeMode(mode: AppThemeMode) {
        _themeMode.value = mode
        settingsPrefs.edit().putString("app_theme_mode", mode.name).apply()
    }

    fun selectTab(index: Int) {
        _activeTab.value = index
    }

    // --- v3.0 On-Device Dual-Memory Micro Model ---
    fun consolidateMemory() {
        viewModelScope.launch {
            val report = memoryModel.consolidateMemory()
            _memoryReport.value = report
        }
    }

    fun resetMicroMemory() {
        viewModelScope.launch {
            memoryModel.clearAllMemory()
            _memoryReport.value = memoryModel.consolidateMemory()
            toast("已清空本地小记忆模型权重与突触")
        }
    }

    fun localizeStyleTag(tag: String): String = memoryModel.localizeStyleLabel(tag)

    fun copyClusterMixPrompt(tags: List<String>) {
        val fmt = _radarUi.value.naiTagFormat
        val clean = tags.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (clean.isEmpty()) {
            toast("该星团暂无已填 Tag 的画师，可先点「查 Tag」")
            return
        }
        val formatted = clean.joinToString(", ") { fmt.format(it) }
        copyToClipboard("NAI Neural Cluster Mix", formatted)
        toast("已复制星团画风串 (${clean.size} 位画师)")
    }

    // --- Auth & Account ---
    fun startPixivOAuthLogin(): Uri = authManager.beginPkceLoginUrl()

    fun handleOAuthCallback(code: String) {
        viewModelScope.launch {
            val res = authManager.exchangeAuthorizationCode(code, apiClient.rawClient())
            res.onSuccess {
                toast("Pixiv 登录成功：${it.userName}")
                syncFollowingAndDiscover()
            }.onFailure {
                toast("OAuth 登录失败：${it.message}")
            }
        }
    }

    fun loginWithRefreshToken(token: String) {
        viewModelScope.launch {
            val res = authManager.refreshAccessToken(token, apiClient.rawClient())
            res.onSuccess {
                toast("登录成功：${it.userName}")
                syncFollowingAndDiscover()
            }.onFailure {
                toast("Token 登录失败：${it.message}")
            }
        }
    }

    fun logoutPixiv() {
        viewModelScope.launch {
            authManager.logout()
            _myProfile.value = null
            toast("已退出 Pixiv 登录")
        }
    }

    fun refreshMyProfile() {
        val uid = session.value?.userId ?: return
        viewModelScope.launch {
            runCatching { apiClient.getUserDetail(uid) }
                .onSuccess { _myProfile.value = it }
        }
    }

    fun syncFollowingList() {
        val uid = session.value?.userId ?: run {
            toast("请先登录 Pixiv")
            return
        }
        viewModelScope.launch {
            _syncingFollowing.value = true
            runCatching { engine.syncFollowingList(uid) }
                .onSuccess { toast("已同步 $it 位关注画师") }
                .onFailure { toast("同步失败：${it.message}") }
            _syncingFollowing.value = false
        }
    }

    fun syncFollowingAndDiscover() {
        val uid = session.value?.userId ?: return
        viewModelScope.launch {
            _syncingFollowing.value = true
            runCatching { engine.syncFollowingList(uid) }
            _syncingFollowing.value = false
            refreshDiscovery(markCurrentAsSeen = false)
        }
    }

    // --- v3.0 Radar Discovery ---
    fun setDiscoveryMode(mode: DiscoveryMode) {
        _radarUi.update { it.copy(mode = mode, error = null) }
        refreshDiscovery(markCurrentAsSeen = false)
    }

    fun setCreatorFilter(filter: CreatorTypeFilter) {
        _radarUi.update { it.copy(creatorFilter = filter) }
        refreshDiscovery(markCurrentAsSeen = false)
    }

    fun setNicheLevel(level: NicheLevel) {
        _radarUi.update { it.copy(nicheLevel = level) }
        refreshDiscovery(markCurrentAsSeen = false)
    }

    fun toggleExcludeFollowed() {
        _radarUi.update { it.copy(excludeFollowed = !it.excludeFollowed) }
        refreshDiscovery(markCurrentAsSeen = false)
    }

    fun toggleExcludeSeen() {
        _radarUi.update { it.copy(excludeSeen = !it.excludeSeen) }
        refreshDiscovery(markCurrentAsSeen = false)
    }

    fun toggleMultiHop() {
        _radarUi.update { it.copy(multiHopEnabled = !it.multiHopEnabled) }
    }

    fun toggleNaiPrecheck() {
        _radarUi.update { it.copy(enableNaiPrecheck = !it.enableNaiPrecheck) }
    }

    fun toggleOnlyNaiAvailable() {
        _radarUi.update {
            val next = !it.onlyNaiAvailable
            it.copy(onlyNaiAvailable = next, enableNaiPrecheck = if (next) true else it.enableNaiPrecheck)
        }
        refreshDiscovery(markCurrentAsSeen = false)
    }

    fun setDanbooruPostRange(range: DanbooruPostRange) {
        _radarUi.update { it.copy(danbooruPostRange = range) }
        if (_radarUi.value.mode == DiscoveryMode.DANBOORU_REVERSE) {
            refreshDiscovery(markCurrentAsSeen = false)
        }
    }

    fun setDanbooruStyleTag(tag: String) {
        _radarUi.update { it.copy(danbooruStyleTag = tag) }
    }

    fun setSoftSeenExpireDays(days: Int) {
        settingsPrefs.edit().putInt("soft_seen_expire_days", days).apply()
        _radarUi.update { it.copy(softSeenExpireDays = days) }
        toast(if (days == 0) "已启用严格零重复模式（永久过滤已看）" else "软已看将于 $days 天后解冻，主动跳过仍永久过滤")
    }

    fun setNaiTagFormat(format: NaiTagFormat) {
        settingsPrefs.edit().putString("nai_tag_format", format.name).apply()
        _radarUi.update { it.copy(naiTagFormat = format) }
    }

    fun pinSeedArtist(user: PixivUser) {
        val nextMode = if (_radarUi.value.mode == DiscoveryMode.DANBOORU_REVERSE) {
            DiscoveryMode.RELATED_ARTISTS
        } else {
            _radarUi.value.mode
        }
        val matchedCard = _radarUi.value.cards.firstOrNull { it.user.id == user.id }
        if (matchedCard != null && matchedCard.canonicalStyleTags.isNotEmpty()) {
            viewModelScope.launch {
                memoryModel.recordInteraction(
                    artistId = user.id,
                    artistName = user.name,
                    action = MicroMemoryModel.ActionType.PIN_SEED,
                    canonicalTags = matchedCard.canonicalStyleTags
                )
            }
        }
        _radarUi.update { it.copy(pinnedSeedArtist = user, mode = nextMode) }
        _activeTab.value = 0
        toast("已锁定跳板画师：${user.name}（2-Hop 深挖）")
        refreshDiscovery(markCurrentAsSeen = false)
    }

    fun clearPinnedSeed() {
        _radarUi.update { it.copy(pinnedSeedArtist = null) }
        refreshDiscovery(markCurrentAsSeen = false)
    }

    fun refreshDiscovery(markCurrentAsSeen: Boolean = true) {
        val cur = _radarUi.value
        val uid = session.value?.userId ?: 0L
        if (cur.mode != DiscoveryMode.DANBOORU_REVERSE && uid <= 0L) {
            _radarUi.update { it.copy(error = "请先在「我的」页登录 Pixiv，或切换至「Danbooru 逆向」免登录寻师") }
            return
        }

        viewModelScope.launch {
            _radarUi.update { it.copy(loading = true, error = null) }

            if (markCurrentAsSeen && cur.cards.isNotEmpty()) {
                val now = System.currentTimeMillis()
                val skippedSeeds = cur.cards
                    .filter { it.user.id !in interactedInBatch }
                    .flatMap { it.sourceSeedIds }
                    .distinct()
                withContext(Dispatchers.IO) {
                    for (card in cur.cards) {
                        dao.recordSeenSafe(
                            userId = card.user.id,
                            name = card.user.name,
                            avatarUrl = card.user.profileImageUrls.best,
                            seenAtMs = now,
                            permanentSkip = false
                        )
                    }
                    if (skippedSeeds.isNotEmpty()) {
                        engine.recordSeedFeedback(skippedSeeds, deltaAlpha = 0.0, deltaBeta = 0.20)
                    }
                }
                interactedInBatch.clear()
            }

            val opts = DiscoveryEngine.DiscoveryOptions(
                mode = cur.mode,
                creatorFilter = cur.creatorFilter,
                nicheLevel = cur.nicheLevel,
                excludeFollowed = cur.excludeFollowed,
                excludeSeen = cur.excludeSeen,
                excludeStylePool = cur.excludeStylePool,
                softSeenExpireDays = cur.softSeenExpireDays,
                multiHopEnabled = cur.multiHopEnabled,
                enableNaiPrecheck = cur.enableNaiPrecheck,
                onlyNaiAvailable = cur.onlyNaiAvailable,
                danbooruPostRange = cur.danbooruPostRange,
                danbooruStyleTag = cur.danbooruStyleTag,
                pinnedSeedArtist = cur.pinnedSeedArtist
            )

            runCatching { engine.discoverArtists(uid, opts) }
                .onSuccess { cards ->
                    val emptyMsg = if (cards.isEmpty()) {
                        "本轮未筛出新画师，可再点「换一批」自动换种子，或重置分页游标/放宽筛选"
                    } else null
                    _radarUi.update { it.copy(cards = cards, loading = false, error = emptyMsg) }
                }
                .onFailure { e ->
                    _radarUi.update { it.copy(loading = false, error = e.message ?: "网络请求失败") }
                }
        }
    }

    // --- One-Hand Fast Actions on Radar Cards (wired to MicroMemoryModel) ---
    fun skipArtistPermanently(card: DiscoveredArtistCard) {
        viewModelScope.launch {
            val tags = card.canonicalStyleTags.ifEmpty { memoryModel.extractCanonicalTags(card.sampleIllusts) }
            withContext(Dispatchers.IO) {
                dao.recordSeenSafe(
                    userId = card.user.id,
                    name = card.user.name,
                    avatarUrl = card.user.profileImageUrls.best,
                    seenAtMs = System.currentTimeMillis(),
                    permanentSkip = true
                )
                if (card.sourceSeedIds.isNotEmpty()) {
                    engine.recordSeedFeedback(card.sourceSeedIds, deltaAlpha = 0.0, deltaBeta = 0.35)
                }
                if (tags.isNotEmpty()) {
                    memoryModel.recordInteraction(
                        artistId = card.user.id,
                        artistName = card.user.name,
                        action = MicroMemoryModel.ActionType.SKIP,
                        canonicalTags = tags
                    )
                }
            }
            _radarUi.update { state ->
                state.copy(cards = state.cards.filterNot { it.user.id == card.user.id })
            }
        }
    }

    fun quickAddToStylePoolAndCopy(card: DiscoveredArtistCard) {
        viewModelScope.launch {
            interactedInBatch.add(card.user.id)
            val tag = card.danbooruTag.orEmpty()
            val tags = card.canonicalStyleTags.ifEmpty { memoryModel.extractCanonicalTags(card.sampleIllusts) }
            withContext(Dispatchers.IO) {
                dao.upsertStylePool(
                    StylePoolArtistEntity(
                        userId = card.user.id,
                        name = card.user.name,
                        account = card.user.account,
                        avatarUrl = card.user.profileImageUrls.best,
                        sampleImageUrl = card.sampleIllusts.firstOrNull()?.imageUrls?.bestPreview.orEmpty(),
                        suggestedTag = tag,
                        styleNote = card.discoveryReason,
                        status = "KEEP",
                        isAiCreator = card.isLikelyAi,
                        addedAtMs = System.currentTimeMillis(),
                        styleTagsCsv = tags.joinToString(",")
                    )
                )
                if (card.sourceSeedIds.isNotEmpty()) {
                    engine.recordSeedFeedback(card.sourceSeedIds, deltaAlpha = 1.5, deltaBeta = 0.0)
                }
                if (tags.isNotEmpty()) {
                    memoryModel.recordInteraction(
                        artistId = card.user.id,
                        artistName = card.user.name,
                        action = MicroMemoryModel.ActionType.KEEP,
                        canonicalTags = tags
                    )
                }
            }
            _radarUi.update { state ->
                state.copy(cards = state.cards.map {
                    if (it.user.id == card.user.id) it.copy(inStylePool = true) else it
                })
            }
            if (tag.isNotBlank()) {
                val formatted = _radarUi.value.naiTagFormat.format(tag)
                copyToClipboard("NAI Artist Tag", formatted)
                toast("已加入画风池并复制：$formatted")
            } else {
                toast("已加入画风池：${card.user.name}")
            }
        }
    }

    fun muteArtist(user: PixivUser, sourceSeedIds: List<Long> = emptyList()) {
        val matchedCard = _radarUi.value.cards.firstOrNull { it.user.id == user.id }
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                dao.upsertState(
                    ArtistStateEntity(
                        userId = user.id,
                        name = user.name,
                        avatarUrl = user.profileImageUrls.best,
                        muted = true,
                        seenAtMs = System.currentTimeMillis(),
                        permanentSkip = true
                    )
                )
                if (sourceSeedIds.isNotEmpty()) {
                    engine.recordSeedFeedback(sourceSeedIds, deltaAlpha = 0.0, deltaBeta = 0.8)
                }
                val tags = matchedCard?.canonicalStyleTags.orEmpty()
                if (tags.isNotEmpty()) {
                    memoryModel.recordInteraction(
                        artistId = user.id,
                        artistName = user.name,
                        action = MicroMemoryModel.ActionType.MUTE,
                        canonicalTags = tags
                    )
                }
            }
            _radarUi.update { s -> s.copy(cards = s.cards.filterNot { it.user.id == user.id }) }
            toast("已永久屏蔽：${user.name}")
        }
    }

    fun unmuteArtist(userId: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { dao.deleteState(userId) }
            toast("已取消屏蔽")
        }
    }

    fun clearAllMuted() {
        viewModelScope.launch {
            val muted = mutedArtists.value
            withContext(Dispatchers.IO) { muted.forEach { dao.deleteState(it.userId) } }
            toast("已清空屏蔽列表")
        }
    }

    fun clearSeenHistory() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { dao.clearSeenOnly() }
            toast("已清空已看记录")
        }
    }

    fun resetBanditLearning() {
        viewModelScope.launch {
            engine.resetBanditStats()
            toast("已重置多臂老虎机与多跳探索队列")
        }
    }

    fun resetSeedCursors() {
        viewModelScope.launch {
            engine.resetSeedCursors()
            toast("已重置所有种子的分页游标")
        }
    }

    // --- NovelAI Tag Blacklist Import ---
    fun importNaiTagBlacklist(rawText: String) {
        viewModelScope.launch {
            val parsed = NaiTagNormalizer.parseBulkTags(rawText)
            if (parsed.isEmpty()) {
                toast("未解析到有效画师 Tag")
                return@launch
            }
            val now = System.currentTimeMillis()
            val entities = parsed.map { (norm, raw) ->
                ImportedNaiTagEntity(normalizedTag = norm, rawText = raw, importedAtMs = now)
            }
            withContext(Dispatchers.IO) { dao.insertImportedNaiTags(entities) }
            toast("已导入 ${entities.size} 个已知 NAI 画师 Tag 到去重库")
        }
    }

    fun clearImportedNaiTags() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { dao.clearImportedNaiTags() }
            toast("已清空导入的 NAI 画师去重库")
        }
    }

    fun copyFormattedNaiTag(rawTag: String) {
        val formatted = _radarUi.value.naiTagFormat.format(rawTag)
        if (formatted.isNotBlank()) {
            copyToClipboard("NAI Artist Tag", formatted)
            toast("已复制：$formatted")
        }
    }

    fun copyAllKeepStylePoolPrompt() {
        val fmt = _radarUi.value.naiTagFormat
        val tags = stylePool.value
            .filter { it.status == "KEEP" && it.suggestedTag.isNotBlank() }
            .map { fmt.format(it.suggestedTag) }
        if (tags.isEmpty()) {
            toast("画风池中暂无已填写 Tag 的 KEEP 画师")
            return
        }
        copyToClipboard("NAI Style Pool", tags.joinToString(", "))
        toast("已复制 ${tags.size} 个 KEEP 画师 Tag")
    }

    // --- Style Pool Operations ---
    fun toggleStylePool(user: PixivUser, sampleUrl: String, isAi: Boolean, tag: String = "") {
        viewModelScope.launch {
            val exists = stylePool.value.any { it.userId == user.id }
            val matchedCard = _radarUi.value.cards.firstOrNull { it.user.id == user.id }
            val sheetWorks = _artistSheet.value?.takeIf { it.user.id == user.id }?.works.orEmpty()
            val canonicalTags = when {
                matchedCard != null && matchedCard.canonicalStyleTags.isNotEmpty() -> matchedCard.canonicalStyleTags
                sheetWorks.isNotEmpty() -> memoryModel.extractCanonicalTags(sheetWorks.take(6))
                else -> emptyList()
            }
            withContext(Dispatchers.IO) {
                if (exists) {
                    dao.deleteFromStylePool(user.id)
                } else {
                    dao.upsertStylePool(
                        StylePoolArtistEntity(
                            userId = user.id,
                            name = user.name,
                            account = user.account,
                            avatarUrl = user.profileImageUrls.best,
                            sampleImageUrl = sampleUrl,
                            suggestedTag = tag,
                            status = "KEEP",
                            isAiCreator = isAi,
                            addedAtMs = System.currentTimeMillis(),
                            styleTagsCsv = canonicalTags.joinToString(",")
                        )
                    )
                    if (canonicalTags.isNotEmpty()) {
                        memoryModel.recordInteraction(
                            artistId = user.id,
                            artistName = user.name,
                            action = MicroMemoryModel.ActionType.KEEP,
                            canonicalTags = canonicalTags
                        )
                    }
                }
            }
            _radarUi.update { s ->
                s.copy(cards = s.cards.map {
                    if (it.user.id == user.id) it.copy(inStylePool = !exists) else it
                })
            }
            toast(if (exists) "已移出画风池" else "已加入画风池")
        }
    }

    fun updateStylePoolItem(userId: Long, tag: String, note: String, status: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                dao.updateStylePoolEntry(userId, tag.trim(), note.trim(), status)
                // Also extract any style keywords typed by the user in styleNote into styleTagsCsv
                val existing = stylePool.value.firstOrNull { it.userId == userId }
                if (existing != null && note.isNotBlank()) {
                    val noteTags = memoryModel.extractCanonicalTags(emptyList(), extraNote = note)
                    val merged = (existing.styleTagsCsv.split(',').filter { it.isNotBlank() } + noteTags)
                        .distinct()
                        .take(12)
                    if (merged.isNotEmpty()) {
                        dao.updateStylePoolTagsCsv(userId, merged.joinToString(","))
                    }
                }
            }
            toast("已保存画风池记录")
        }
    }

    fun removeFromStylePool(userId: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { dao.deleteFromStylePool(userId) }
            toast("已移出画风池")
        }
    }

    fun lookupDanbooruForStylePool(item: StylePoolArtistEntity) {
        viewModelScope.launch {
            toast("正在反查 ${item.name} 的 Danbooru/Gelbooru Tag...")
            val info = danbooruClient.lookupArtist(
                pixivUid = item.userId,
                userName = item.name,
                account = item.account
            )
            val best = info.bestHit
            if (best != null) {
                withContext(Dispatchers.IO) { dao.updateStylePoolTag(item.userId, best.tagName) }
                toast("命中 ${best.source.label}：${best.tagName}（${best.postCount} 图）")
            } else {
                toast("未在 Danbooru/Gelbooru 查到该画师")
            }
        }
    }

    // --- Follow & Bookmark Actions ---
    fun toggleFollowArtist(user: PixivUser, currentlyFollowed: Boolean) {
        if (user.id >= 9_000_000_000L) {
            toast("该卡片来自 Danbooru 逆向发现，暂未绑定 Pixiv 关注")
            return
        }
        val matchedCard = _radarUi.value.cards.firstOrNull { it.user.id == user.id }
        viewModelScope.launch {
            interactedInBatch.add(user.id)
            runCatching {
                if (currentlyFollowed) {
                    apiClient.unfollowUser(user.id)
                    withContext(Dispatchers.IO) { dao.deleteFollowed(user.id) }
                } else {
                    apiClient.followUser(user.id)
                    withContext(Dispatchers.IO) {
                        dao.upsertSingleFollowed(
                            FollowedArtistEntity(
                                userId = user.id,
                                name = user.name,
                                account = user.account,
                                avatarUrl = user.profileImageUrls.best,
                                syncedAtMs = System.currentTimeMillis()
                            )
                        )
                        val tags = matchedCard?.canonicalStyleTags.orEmpty()
                        if (tags.isNotEmpty()) {
                            memoryModel.recordInteraction(
                                artistId = user.id,
                                artistName = user.name,
                                action = MicroMemoryModel.ActionType.FOLLOW,
                                canonicalTags = tags
                            )
                        }
                    }
                }
            }.onSuccess {
                val nowFollowed = !currentlyFollowed
                _radarUi.update { s ->
                    s.copy(cards = s.cards.map {
                        if (it.user.id == user.id) it.copy(isFollowed = nowFollowed) else it
                    })
                }
                _artistSheet.update { st ->
                    if (st?.user?.id == user.id) st.copy(user = st.user.copy(isFollowed = nowFollowed)) else st
                }
                toast(if (nowFollowed) "已关注 ${user.name}" else "已取消关注")
            }.onFailure {
                toast("操作失败：${it.message}")
            }
        }
    }

    fun toggleBookmarkIllust(illust: PixivIllust) {
        viewModelScope.launch {
            runCatching {
                if (illust.isBookmarked) apiClient.unbookmarkIllust(illust.id)
                else apiClient.bookmarkIllust(illust.id)
            }.onSuccess {
                val next = !illust.isBookmarked
                _illustSheet.update { st ->
                    st?.copy(
                        illusts = st.illusts.map { item ->
                            if (item.id == illust.id) item.copy(isBookmarked = next) else item
                        }
                    )
                }
                toast(if (next) "已收藏作品" else "已取消收藏")
            }.onFailure {
                toast("收藏操作失败：${it.message}")
            }
        }
    }

    // --- Explore Tab ---
    fun loadExplore(
        tabMode: ExploreTabMode = _exploreUi.value.tabMode,
        rankingMode: RankingMode = _exploreUi.value.rankingMode,
        query: String = _exploreUi.value.query,
        loadMore: Boolean = false
    ) {
        viewModelScope.launch {
            val nextUrl = if (loadMore) _exploreUi.value.nextUrl else null
            _exploreUi.update {
                it.copy(tabMode = tabMode, rankingMode = rankingMode, query = query, loading = true, error = null)
            }
            runCatching {
                when (tabMode) {
                    ExploreTabMode.RANKING -> {
                        val resp = apiClient.getRankingIllusts(rankingMode.apiValue, nextUrl)
                        _exploreUi.update {
                            val merged = if (loadMore) it.illusts + resp.illusts else resp.illusts
                            it.copy(illusts = merged, nextUrl = resp.nextUrl, loading = false)
                        }
                    }
                    ExploreTabMode.SEARCH_ILLUSTS -> {
                        if (query.isBlank()) {
                            _exploreUi.update { it.copy(loading = false, error = "请输入关键词") }
                        } else {
                            val resp = apiClient.searchIllusts(query, "date_desc", nextUrl)
                            _exploreUi.update {
                                val merged = if (loadMore) it.illusts + resp.illusts else resp.illusts
                                it.copy(illusts = merged, nextUrl = resp.nextUrl, loading = false)
                            }
                        }
                    }
                    ExploreTabMode.SEARCH_USERS -> {
                        if (query.isBlank()) {
                            _exploreUi.update { it.copy(loading = false, error = "请输入画师名") }
                        } else {
                            val resp = apiClient.searchUsers(query, nextUrl)
                            _exploreUi.update {
                                val merged = if (loadMore) it.users + resp.userPreviews else resp.userPreviews
                                it.copy(users = merged, nextUrl = resp.nextUrl, loading = false)
                            }
                        }
                    }
                }
            }.onFailure { e ->
                _exploreUi.update { it.copy(loading = false, error = e.message ?: "加载失败") }
            }
        }
    }

    fun searchTagFromIllust(tagName: String) {
        _illustSheet.value = null
        _activeTab.value = 1
        loadExplore(tabMode = ExploreTabMode.SEARCH_ILLUSTS, query = tagName, loadMore = false)
    }

    // --- Artist Profile & Illust Detail Sheets ---
    fun openArtistProfile(user: PixivUser) {
        interactedInBatch.add(user.id)
        _artistSheet.value = ArtistProfileUiState(user = user, loading = true)
        if (user.id >= 9_000_000_000L) {
            _artistSheet.update { it?.copy(loading = false, error = "Danbooru 逆向画师卡片：可直接复制 Tag 或在浏览器查看") }
            return
        }
        viewModelScope.launch {
            runCatching {
                val detail = apiClient.getUserDetail(user.id)
                val works = apiClient.getUserIllusts(user.id)
                detail to works
            }.onSuccess { (detail, works) ->
                _artistSheet.update {
                    it?.copy(
                        user = detail.user,
                        detail = detail,
                        works = works.illusts,
                        nextUrl = works.nextUrl,
                        loading = false
                    )
                }
                val booru = danbooruClient.lookupArtist(
                    pixivUid = detail.user.id,
                    userName = detail.user.name,
                    account = detail.user.account,
                    twitterAccount = detail.profile.twitterAccount.orEmpty(),
                    sampleIllustIds = works.illusts.take(3).map { it.id }
                )
                _artistSheet.update { it?.copy(booruInfo = booru) }
            }.onFailure { e ->
                _artistSheet.update { it?.copy(loading = false, error = e.message) }
            }
        }
    }

    fun loadMoreArtistWorks() {
        val st = _artistSheet.value ?: return
        val nextUrl = st.nextUrl ?: return
        viewModelScope.launch {
            runCatching { apiClient.getUserIllusts(st.user.id, nextUrl) }
                .onSuccess { resp ->
                    _artistSheet.update {
                        it?.copy(works = it.works + resp.illusts, nextUrl = resp.nextUrl)
                    }
                }
        }
    }

    fun closeArtistProfile() { _artistSheet.value = null }

    fun openIllustDetail(illust: PixivIllust, list: List<PixivIllust> = listOf(illust)) {
        val safeList = if (list.isEmpty()) listOf(illust) else list
        val idx = safeList.indexOfFirst { it.id == illust.id }.let { if (it >= 0) it else 0 }
        _illustSheet.value = IllustDetailUiState(
            illusts = safeList,
            currentIndex = idx,
            commentsLoading = session.value != null && illust.user.id < 9_000_000_000L
        )
        loadIllustExtras(safeList[idx])
    }

    fun onIllustPageChanged(index: Int) {
        val st = _illustSheet.value ?: return
        if (index !in st.illusts.indices || index == st.currentIndex) return
        val target = st.illusts[index]
        _illustSheet.update {
            it?.copy(
                currentIndex = index,
                comments = emptyList(),
                commentsError = null,
                commentsLoading = session.value != null && target.user.id < 9_000_000_000L,
                artistDetail = if (it.artistDetail?.user?.id == target.user.id) it.artistDetail else null
            )
        }
        loadIllustExtras(target)
    }

    private fun loadIllustExtras(illust: PixivIllust) {
        if (session.value == null || illust.user.id >= 9_000_000_000L || illust.id <= 0L) {
            _illustSheet.update { it?.copy(commentsLoading = false) }
            return
        }
        viewModelScope.launch {
            runCatching { apiClient.getIllustComments(illust.id) }
                .onSuccess { resp ->
                    _illustSheet.update { st ->
                        if (st?.illust?.id == illust.id) {
                            st.copy(comments = resp.comments, commentsLoading = false, commentsError = null)
                        } else st
                    }
                }
                .onFailure { e ->
                    _illustSheet.update { st ->
                        if (st?.illust?.id == illust.id) {
                            st.copy(commentsLoading = false, commentsError = e.message)
                        } else st
                    }
                }
        }
        if (_illustSheet.value?.artistDetail?.user?.id != illust.user.id && illust.user.id > 0L) {
            viewModelScope.launch {
                runCatching { apiClient.getUserDetail(illust.user.id) }
                    .onSuccess { detail ->
                        _illustSheet.update { st ->
                            if (st?.illust?.user?.id == illust.user.id) st.copy(artistDetail = detail) else st
                        }
                    }
            }
        }
    }

    fun postIllustComment(illustId: Long, text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        if (session.value == null) {
            toast("请先登录 Pixiv 账号后再发表评论")
            return
        }
        viewModelScope.launch {
            _illustSheet.update { it?.copy(sendingComment = true) }
            runCatching { apiClient.postIllustComment(illustId, clean) }
                .onSuccess { posted ->
                    _illustSheet.update { st ->
                        if (st?.illust?.id == illustId) {
                            val updated = if (posted != null) listOf(posted) + st.comments else st.comments
                            st.copy(comments = updated, sendingComment = false)
                        } else st?.copy(sendingComment = false)
                    }
                    toast("评论已发送")
                }
                .onFailure { e ->
                    _illustSheet.update { it?.copy(sendingComment = false) }
                    toast("评论发送失败：${e.message}")
                }
        }
    }

    fun closeIllustDetail() { _illustSheet.value = null }

    fun downloadIllustOriginal(illust: PixivIllust) {
        val url = illust.originalUrls().firstOrNull() ?: run {
            toast("未找到原图链接")
            return
        }
        viewModelScope.launch {
            _illustSheet.update { it?.copy(downloading = true) }
            apiClient.downloadOriginalToGallery(url, "pixiv_${illust.id}")
                .onSuccess { path -> toast("已保存原图：$path") }
                .onFailure { toast("下载失败：${it.message}") }
            _illustSheet.update { it?.copy(downloading = false) }
        }
    }

    // --- Account Sheets ---
    fun openFollowFeed() {
        _followFeedSheet.value = FollowFeedUiState(loading = true)
        loadFollowFeed(false)
    }

    fun loadFollowFeed(loadMore: Boolean) {
        val next = if (loadMore) _followFeedSheet.value?.nextUrl else null
        viewModelScope.launch {
            _followFeedSheet.update { (it ?: FollowFeedUiState()).copy(loading = true, error = null) }
            runCatching { apiClient.getFollowIllusts("all", next) }
                .onSuccess { resp ->
                    _followFeedSheet.update {
                        val merged = if (loadMore) it?.illusts.orEmpty() + resp.illusts else resp.illusts
                        FollowFeedUiState(illusts = merged, nextUrl = resp.nextUrl, loading = false)
                    }
                }
                .onFailure { e -> _followFeedSheet.update { it?.copy(loading = false, error = e.message) } }
        }
    }

    fun closeFollowFeed() { _followFeedSheet.value = null }

    fun openMyBookmarks() {
        _myBookmarksSheet.value = MyBookmarksUiState(loading = true)
        loadMyBookmarks(false)
    }

    fun loadMyBookmarks(loadMore: Boolean) {
        val uid = session.value?.userId ?: return
        val next = if (loadMore) _myBookmarksSheet.value?.nextUrl else null
        viewModelScope.launch {
            _myBookmarksSheet.update { (it ?: MyBookmarksUiState()).copy(loading = true, error = null) }
            runCatching { apiClient.getUserBookmarks(uid, "public", next) }
                .onSuccess { resp ->
                    _myBookmarksSheet.update {
                        val merged = if (loadMore) it?.illusts.orEmpty() + resp.illusts else resp.illusts
                        MyBookmarksUiState(illusts = merged, nextUrl = resp.nextUrl, loading = false)
                    }
                }
                .onFailure { e -> _myBookmarksSheet.update { it?.copy(loading = false, error = e.message) } }
        }
    }

    fun closeMyBookmarks() { _myBookmarksSheet.value = null }

    fun openMyFollowing() {
        _myFollowingSheet.value = MyFollowingUiState(loading = true)
        loadMyFollowing(false)
    }

    fun loadMyFollowing(loadMore: Boolean) {
        val uid = session.value?.userId ?: return
        val next = if (loadMore) _myFollowingSheet.value?.nextUrl else null
        viewModelScope.launch {
            _myFollowingSheet.update { (it ?: MyFollowingUiState()).copy(loading = true, error = null) }
            runCatching { apiClient.getUserFollowing(uid, "public", next) }
                .onSuccess { resp ->
                    _myFollowingSheet.update {
                        val merged = if (loadMore) it?.users.orEmpty() + resp.userPreviews else resp.userPreviews
                        MyFollowingUiState(users = merged, nextUrl = resp.nextUrl, loading = false)
                    }
                }
                .onFailure { e -> _myFollowingSheet.update { it?.copy(loading = false, error = e.message) } }
        }
    }

    fun closeMyFollowing() { _myFollowingSheet.value = null }

    // --- Proxy & Gelbooru Settings ---
    fun getSavedProxy(): PixivApiClient.ProxySettings = apiClient.getSavedProxy()

    fun updateProxy(host: String, port: Int?, isSocks5: Boolean) {
        apiClient.updateProxy(host, port, isSocks5)
        imageLoader = apiClient.buildPixivImageLoader()
        toast(if (host.isBlank()) "已关闭代理（直连模式）" else "代理已更新：$host:${port ?: 7890}")
    }

    fun testPixivConnection() {
        viewModelScope.launch {
            _testingProxy.value = true
            _proxyTestResult.value = null
            apiClient.testConnection()
                .onSuccess { ms -> _proxyTestResult.value = "连通正常 (${ms}ms)" }
                .onFailure { e -> _proxyTestResult.value = "连接失败：${e.message}" }
            _testingProxy.value = false
        }
    }

    fun getGelbooruCredentials(): Pair<String, String> =
        gelbooruClient.getUserId() to gelbooruClient.getApiKey()

    fun saveGelbooruCredentials(userId: String, apiKey: String) {
        gelbooruClient.saveCredentials(userId, apiKey)
        danbooruClient.clearCache()
        toast("Gelbooru 凭据已保存")
    }

    fun testGelbooruConnection() {
        viewModelScope.launch {
            _testingGelbooru.value = true
            _gelbooruTestResult.value = null
            gelbooruClient.testConnection()
                .onSuccess { ms -> _gelbooruTestResult.value = "Gelbooru 连通 (${ms}ms)" }
                .onFailure { e -> _gelbooruTestResult.value = "失败：${e.message}" }
            _testingGelbooru.value = false
        }
    }

    // --- v3.3 Multi-Engine Image-to-Artist Search (Kaloscope + IQDB + SauceNAO + ASCII2D) ---
    fun openImageArtistSearch() {
        val cfg = imageSearchClient.getConfig()
        _imageSearchSheet.value = ImageSearchUiState(
            selectedModel = cfg.kaloscopeModel,
            enableSaucenao = cfg.enableSaucenao,
            enableAscii2d = cfg.enableAscii2d
        )
    }

    fun closeImageArtistSearch() {
        _imageSearchSheet.value = null
    }

    fun setImageSearchHideBlacklisted(hide: Boolean) {
        _imageSearchSheet.update { it?.copy(hideBlacklisted = hide) }
    }

    fun toggleImageSearchThirdEngines(enableSaucenao: Boolean, enableAscii2d: Boolean) {
        imageSearchClient.setThirdEngineToggles(enableSaucenao, enableAscii2d)
        val current = _imageSearchSheet.value ?: return
        _imageSearchSheet.update {
            it?.copy(enableSaucenao = enableSaucenao, enableAscii2d = enableAscii2d)
        }
        val bytes = current.imageBytes ?: return
        if (!current.loading) {
            reanalyzeCurrentImage(current.selectedModel, current.topK)
        }
    }

    fun searchSimilarArtistsFromIllust(illust: PixivIllust) {
        val url = illust.imageUrls.large
            .ifBlank { illust.imageUrls.medium }
            .ifBlank { illust.imageUrls.squareMedium }
        if (url.isBlank()) {
            toast("该作品暂无可用图片链接")
            return
        }
        val cfg = imageSearchClient.getConfig()
        _imageSearchSheet.value = ImageSearchUiState(
            sourceLabel = "${illust.title.ifBlank { "作品 #${illust.id}" }} · ${illust.user.name}",
            previewUrl = url,
            selectedModel = cfg.kaloscopeModel,
            enableSaucenao = cfg.enableSaucenao,
            enableAscii2d = cfg.enableAscii2d,
            loading = true,
            kaloscopeLoading = true,
            iqdbLoading = true,
            saucenaoLoading = cfg.enableSaucenao,
            ascii2dLoading = cfg.enableAscii2d
        )
        viewModelScope.launch {
            val bytesRes = imageSearchClient.fetchImageBytesFromUrl(url)
            bytesRes.onSuccess { bytes ->
                _imageSearchSheet.update { it?.copy(imageBytes = bytes) }
                runDualEngineImageSearch(bytes, cfg.kaloscopeModel, 12, cfg.enableSaucenao, cfg.enableAscii2d)
            }.onFailure { e ->
                _imageSearchSheet.update {
                    it?.copy(
                        loading = false,
                        kaloscopeLoading = false,
                        iqdbLoading = false,
                        saucenaoLoading = false,
                        ascii2dLoading = false,
                        error = "加载作品图片失败：${e.message}"
                    )
                }
            }
        }
    }

    fun analyzeImageFromUri(uri: Uri) {
        val cfg = imageSearchClient.getConfig()
        val current = _imageSearchSheet.value ?: ImageSearchUiState(
            selectedModel = cfg.kaloscopeModel,
            enableSaucenao = cfg.enableSaucenao,
            enableAscii2d = cfg.enableAscii2d
        )
        _imageSearchSheet.value = current.copy(
            sourceLabel = "本地相册图片",
            previewUri = uri,
            previewUrl = null,
            loading = true,
            kaloscopeLoading = true,
            iqdbLoading = true,
            saucenaoLoading = current.enableSaucenao,
            ascii2dLoading = current.enableAscii2d,
            kaloscopeResult = null,
            iqdbResult = null,
            saucenaoResult = null,
            ascii2dResult = null,
            matches = emptyList(),
            error = null
        )
        viewModelScope.launch {
            val bytesRes = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("无法读取所选图片")
                }
            }
            bytesRes.onSuccess { bytes ->
                if (bytes.isEmpty()) {
                    _imageSearchSheet.update {
                        it?.copy(
                            loading = false, kaloscopeLoading = false, iqdbLoading = false,
                            saucenaoLoading = false, ascii2dLoading = false, error = "图片内容为空"
                        )
                    }
                    return@onSuccess
                }
                _imageSearchSheet.update { it?.copy(imageBytes = bytes) }
                val st = _imageSearchSheet.value ?: return@onSuccess
                runDualEngineImageSearch(bytes, st.selectedModel, st.topK, st.enableSaucenao, st.enableAscii2d)
            }.onFailure { e ->
                _imageSearchSheet.update {
                    it?.copy(
                        loading = false, kaloscopeLoading = false, iqdbLoading = false,
                        saucenaoLoading = false, ascii2dLoading = false,
                        error = "读取相册图片失败：${e.message}"
                    )
                }
            }
        }
    }

    fun analyzeImageFromUrl(url: String) {
        val clean = url.trim()
        if (clean.isBlank()) {
            toast("请先输入图片链接")
            return
        }
        val cfg = imageSearchClient.getConfig()
        val current = _imageSearchSheet.value ?: ImageSearchUiState(
            selectedModel = cfg.kaloscopeModel,
            enableSaucenao = cfg.enableSaucenao,
            enableAscii2d = cfg.enableAscii2d
        )
        _imageSearchSheet.value = current.copy(
            sourceLabel = "网络图片链接",
            previewUri = null,
            previewUrl = clean,
            loading = true,
            kaloscopeLoading = true,
            iqdbLoading = true,
            saucenaoLoading = current.enableSaucenao,
            ascii2dLoading = current.enableAscii2d,
            kaloscopeResult = null,
            iqdbResult = null,
            saucenaoResult = null,
            ascii2dResult = null,
            matches = emptyList(),
            error = null
        )
        viewModelScope.launch {
            val bytesRes = imageSearchClient.fetchImageBytesFromUrl(clean)
            bytesRes.onSuccess { bytes ->
                _imageSearchSheet.update { it?.copy(imageBytes = bytes) }
                val st = _imageSearchSheet.value ?: return@onSuccess
                runDualEngineImageSearch(bytes, st.selectedModel, st.topK, st.enableSaucenao, st.enableAscii2d)
            }.onFailure { e ->
                _imageSearchSheet.update {
                    it?.copy(
                        loading = false, kaloscopeLoading = false, iqdbLoading = false,
                        saucenaoLoading = false, ascii2dLoading = false,
                        error = "下载图片失败：${e.message}"
                    )
                }
            }
        }
    }

    fun reanalyzeCurrentImage(model: String, topK: Int) {
        imageSearchClient.saveSelectedModel(model)
        val current = _imageSearchSheet.value ?: return
        val bytes = current.imageBytes
        _imageSearchSheet.update {
            it?.copy(selectedModel = model, topK = topK)
        }
        if (bytes == null) return
        _imageSearchSheet.update {
            it?.copy(
                loading = true,
                kaloscopeLoading = true,
                iqdbLoading = true,
                saucenaoLoading = it.enableSaucenao,
                ascii2dLoading = it.enableAscii2d,
                kaloscopeResult = null,
                iqdbResult = null,
                saucenaoResult = null,
                ascii2dResult = null,
                matches = emptyList(),
                error = null
            )
        }
        val st = _imageSearchSheet.value ?: return
        viewModelScope.launch {
            runDualEngineImageSearch(bytes, model, topK, st.enableSaucenao, st.enableAscii2d)
        }
    }

    private suspend fun runDualEngineImageSearch(
        bytes: ByteArray,
        model: String,
        topK: Int,
        useSaucenao: Boolean,
        useAscii2d: Boolean
    ) {
        runCatching {
            imageSearchClient.searchSimilarArtists(
                rawImageBytes = bytes,
                modelName = model,
                topK = topK,
                enableSaucenaoOverride = useSaucenao,
                enableAscii2dOverride = useAscii2d,
                onKaloscopeDone = { kRes ->
                    _imageSearchSheet.update { it?.copy(kaloscopeLoading = false, kaloscopeResult = kRes) }
                },
                onIqdbDone = { iRes ->
                    _imageSearchSheet.update { it?.copy(iqdbLoading = false, iqdbResult = iRes) }
                },
                onSauceNaoDone = { sRes ->
                    _imageSearchSheet.update { it?.copy(saucenaoLoading = false, saucenaoResult = sRes) }
                },
                onAscii2dDone = { aRes ->
                    _imageSearchSheet.update { it?.copy(ascii2dLoading = false, ascii2dResult = aRes) }
                }
            )
        }.onSuccess { dual ->
            val poolIds = stylePool.value.map { it.userId }.toSet()
            val poolTags = stylePool.value.mapNotNull {
                val n = NaiTagNormalizer.normalize(it.suggestedTag)
                n.takeIf { s -> s.isNotBlank() }
            }.toSet()
            val enrichedMatches = dual.matches.map { m ->
                val inPool = m.card.user.id in poolIds ||
                    NaiTagNormalizer.normalize(m.artistTag) in poolTags
                m.copy(card = m.card.copy(inStylePool = inPool))
            }
            val errMsg = if (enrichedMatches.isEmpty()) {
                listOfNotNull(
                    dual.kaloscope.error?.let { "Kaloscope: $it" },
                    dual.iqdb.error?.let { "IQDB: $it" },
                    dual.saucenao.error?.let { "SauceNAO: $it" }
                ).joinToString(" | ").ifBlank { "未匹配到可用画师，请换一张图片或切换模型重试" }
            } else null

            _imageSearchSheet.update {
                it?.copy(
                    loading = false,
                    kaloscopeLoading = false,
                    iqdbLoading = false,
                    saucenaoLoading = false,
                    ascii2dLoading = false,
                    kaloscopeResult = dual.kaloscope,
                    iqdbResult = dual.iqdb,
                    saucenaoResult = dual.saucenao,
                    ascii2dResult = dual.ascii2d,
                    matches = enrichedMatches,
                    totalElapsedMs = dual.totalElapsedMs,
                    error = errMsg
                )
            }
        }.onFailure { e ->
            _imageSearchSheet.update {
                it?.copy(
                    loading = false,
                    kaloscopeLoading = false,
                    iqdbLoading = false,
                    saucenaoLoading = false,
                    ascii2dLoading = false,
                    error = "多引擎分析异常：${e.message}"
                )
            }
        }
    }

    fun copyTopImageSearchNaiTags(count: Int = 5) {
        val matches = _imageSearchSheet.value?.matches.orEmpty()
        val tags = matches.map { it.artistTag }.distinct().take(count)
        if (tags.isEmpty()) {
            toast("暂无可复制的画师标签")
            return
        }
        val fmt = _radarUi.value.naiTagFormat
        val combined = tags.joinToString(", ") { fmt.format(it) }
        copyToClipboard("NAI_MIX_STYLE", combined)
        toast("已复制 Top-${tags.size} 混合画师串：$combined")
    }

    fun deepDigFromImageArtist(match: ImageArtistMatch) {
        val card = match.card
        closeImageArtistSearch()
        if (!card.fromDanbooruReverse && card.user.id < 9_000_000_000L) {
            pinSeedArtist(card.user)
            selectTab(0)
        } else {
            setDanbooruStyleTag(match.artistTag)
            setDiscoveryMode(DiscoveryMode.DANBOORU_REVERSE)
            selectTab(0)
            refreshDiscovery(markCurrentAsSeen = false)
        }
    }

    fun getImageSearchConfig(): ImageSearchEngineConfig = imageSearchClient.getConfig()

    fun saveImageSearchConfig(
        kaloscopeUrl: String,
        danbooruLogin: String,
        danbooruApiKey: String,
        saucenaoApiKey: String = imageSearchClient.getConfig().saucenaoApiKey
    ) {
        imageSearchClient.saveConfig(
            kaloscopeBaseUrl = kaloscopeUrl,
            danbooruLogin = danbooruLogin,
            danbooruApiKey = danbooruApiKey,
            saucenaoApiKey = saucenaoApiKey
        )
        toast("以图寻师引擎配置已保存")
    }

    fun testKaloscopeConnection() {
        viewModelScope.launch {
            _testingKaloscope.value = true
            _kaloscopeTestResult.value = null
            imageSearchClient.testKaloscopeConnection()
                .onSuccess { ms -> _kaloscopeTestResult.value = "Kaloscope 连通 (${ms}ms)" }
                .onFailure { e -> _kaloscopeTestResult.value = "连接失败：${e.message}" }
            _testingKaloscope.value = false
        }
    }

    // --- v3.3 Full Data & MicroMemoryModel Backup / Restore ---
    fun exportFullBackupToUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val (jsonStr, summary) = withContext(Dispatchers.IO) {
                    backupManager.exportToJson()
                }
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(jsonStr.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("无法写入备份文件")
                }
                summary
            }.onSuccess { summary ->
                toast(summary.formatText("备份已导出"))
            }.onFailure { e ->
                toast("导出备份失败：${e.message}")
            }
        }
    }

    fun importFullBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("无法读取备份文件")
                }
                withContext(Dispatchers.IO) {
                    backupManager.importFromJson(raw)
                }
            }.onSuccess { summary ->
                consolidateMemory()
                toast(summary.formatText("备份已恢复"))
            }.onFailure { e ->
                toast("恢复备份失败：${e.message}")
            }
        }
    }

    fun shareToExternalApp(text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        app.startActivity(Intent.createChooser(intent, "分享").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun copyToClipboard(label: String, text: String) {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun toast(msg: String) {
        _toastEvents.tryEmit(msg)
    }
}

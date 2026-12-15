package com.pixivradar.app.engine

import com.pixivradar.app.data.FollowedArtistEntity
import com.pixivradar.app.data.HopFrontierEntity
import com.pixivradar.app.data.RadarDao
import com.pixivradar.app.data.SeedBanditEntity
import com.pixivradar.app.data.SeedCursorEntity
import com.pixivradar.app.pixiv.CreatorTypeFilter
import com.pixivradar.app.pixiv.DanbooruClient
import com.pixivradar.app.pixiv.DanbooruPostRange
import com.pixivradar.app.pixiv.DiscoveredArtistCard
import com.pixivradar.app.pixiv.DiscoveryMode
import com.pixivradar.app.pixiv.NaiTagNormalizer
import com.pixivradar.app.pixiv.NicheLevel
import com.pixivradar.app.pixiv.PixivApiClient
import com.pixivradar.app.pixiv.PixivIllust
import com.pixivradar.app.pixiv.PixivUser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.ArrayDeque
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * PixivRadar v3.0 DiscoveryEngine
 *
 * Research-grounded recommendation architecture:
 * 1. On-Device Dual-Memory Micro Model (MicroMemoryModel): Short-term Ebbinghaus mood +
 *    Long-term L2-SGD semantic taste + Hebbian co-occurrence synapses.
 * 2. Adamic-Adar & Personalized PageRank (PPR) inverse-outdegree seed weighting to suppress hubs.
 * 3. Danbooru /related_tag.json co-occurrence expansion + NovelAI V4/V4.5 sweet-spot curve +
 *    style purity scoring (penalizing comic/monochrome/sketch-heavy portfolios).
 * 4. NeurIPS 2018 Fast Greedy DPP (O(k^2 N) Cholesky incremental update) + Hard Scattering
 *    (same primary seed separated by >= 2 slots) replacing naive MMR.
 * 5. Persistent pagination cursors, Discounted Thompson Sampling, 2-Hop/3-Hop Multi-Hop Frontier.
 */
class DiscoveryEngine(
    private val api: PixivApiClient,
    private val danbooruClient: DanbooruClient,
    private val dao: RadarDao,
    private val memoryModel: MicroMemoryModel
) {
    companion object {
        private const val TARGET_CARD_COUNT = 20
        private const val MIN_ACCEPTABLE_CARDS = 14
        private const val MAX_TOP_UP_ROUNDS = 3
        private const val SEED_BATCH_COOLDOWN = 5L
        private const val SEED_TIME_COOLDOWN_MS = 6L * 60L * 60L * 1000L // 6 hours
        private const val BANDIT_DECAY_GAMMA = 0.95
        private const val EPSILON_EXPLORE_RATIO = 0.30
        private const val RECENT_STYLE_WINDOW = 100
        private const val HARD_SCATTER_MIN_GAP = 2
    }

    private val rng = Random(System.currentTimeMillis())
    private val batchCounter = AtomicLong(0L)
    private val recentExposedTagSets = ArrayDeque<Set<String>>()
    @Volatile
    private var lastAutoSyncMs: Long = 0L

    data class DiscoveryOptions(
        val mode: DiscoveryMode = DiscoveryMode.RELATED_ARTISTS,
        val creatorFilter: CreatorTypeFilter = CreatorTypeFilter.HUMAN_ONLY,
        val nicheLevel: NicheLevel = NicheLevel.NICHE,
        val excludeFollowed: Boolean = true,
        val excludeSeen: Boolean = true,
        val excludeStylePool: Boolean = true,
        /** 0 = strict permanent zero-repeat; >0 = soft-seen expires after N days (explicit skip stays permanent) */
        val softSeenExpireDays: Int = 0,
        val multiHopEnabled: Boolean = true,
        val enableNaiPrecheck: Boolean = true,
        val onlyNaiAvailable: Boolean = false,
        val danbooruPostRange: DanbooruPostRange = DanbooruPostRange.SWEET_SPOT,
        val danbooruStyleTag: String = "",
        val pinnedSeedArtist: PixivUser? = null
    )

    suspend fun syncFollowingList(myUserId: Long): Int = withContext(Dispatchers.IO) {
        val collected = linkedMapOf<Long, FollowedArtistEntity>()
        val now = System.currentTimeMillis()
        for (restrict in listOf("public", "private")) {
            var nextUrl: String? = null
            var pages = 0
            while (pages < 30) {
                val resp = runCatching {
                    api.getUserFollowing(myUserId, restrict, nextUrl)
                }.getOrNull() ?: break
                for (preview in resp.userPreviews) {
                    val u = preview.user
                    if (u.id > 0) {
                        collected[u.id] = FollowedArtistEntity(
                            userId = u.id,
                            name = u.name,
                            account = u.account,
                            avatarUrl = u.profileImageUrls.best,
                            syncedAtMs = now
                        )
                    }
                }
                nextUrl = resp.nextUrl
                pages++
                if (nextUrl.isNullOrBlank()) break
            }
        }
        if (collected.isNotEmpty()) {
            dao.clearFollowed()
            dao.upsertFollowed(collected.values.toList())
            lastAutoSyncMs = now
        }
        collected.size
    }

    private suspend fun syncFollowingIncrementalIfStale(myUserId: Long) {
        if (myUserId <= 0L) return
        val now = System.currentTimeMillis()
        if (now - lastAutoSyncMs < 15 * 60 * 1000L) return
        lastAutoSyncMs = now
        runCatching {
            val fresh = mutableListOf<FollowedArtistEntity>()
            for (restrict in listOf("public", "private")) {
                var nextUrl: String? = null
                repeat(2) {
                    val resp = api.getUserFollowing(myUserId, restrict, nextUrl)
                    resp.userPreviews.forEach { p ->
                        if (p.user.id > 0) {
                            fresh.add(
                                FollowedArtistEntity(
                                    userId = p.user.id,
                                    name = p.user.name,
                                    account = p.user.account,
                                    avatarUrl = p.user.profileImageUrls.best,
                                    syncedAtMs = now
                                )
                            )
                        }
                    }
                    nextUrl = resp.nextUrl
                    if (nextUrl.isNullOrBlank()) return@repeat
                }
            }
            if (fresh.isNotEmpty()) {
                dao.upsertFollowed(fresh)
            }
        }
    }

    suspend fun recordSeedFeedback(
        seedIds: List<Long>,
        deltaAlpha: Double = 0.0,
        deltaBeta: Double = 0.0
    ) = withContext(Dispatchers.IO) {
        if (seedIds.isEmpty()) return@withContext
        val updates = mutableListOf<SeedBanditEntity>()
        for (sid in seedIds.distinct()) {
            if (sid <= 0L) continue
            val existing = dao.getSeedBandit(sid) ?: SeedBanditEntity(seedUserId = sid)
            val decayedAlpha = max(1.0, existing.alpha * BANDIT_DECAY_GAMMA) + deltaAlpha
            val decayedBeta = max(1.0, existing.beta * BANDIT_DECAY_GAMMA) + deltaBeta
            updates.add(existing.copy(alpha = decayedAlpha, beta = decayedBeta))
        }
        if (updates.isNotEmpty()) dao.upsertSeedBandits(updates)
    }

    suspend fun resetBanditStats() = withContext(Dispatchers.IO) {
        dao.clearSeedBandits()
        dao.clearHopFrontier()
        synchronized(recentExposedTagSets) { recentExposedTagSets.clear() }
    }

    suspend fun resetSeedCursors() = withContext(Dispatchers.IO) {
        dao.clearSeedCursors()
    }

    suspend fun discoverArtists(
        myUserId: Long,
        options: DiscoveryOptions
    ): List<DiscoveredArtistCard> = withContext(Dispatchers.IO) {
        val currentBatch = batchCounter.incrementAndGet()
        val memorySnap = memoryModel.loadSnapshot()

        // Build 4-layer exclusion sets
        val mutedIds = dao.getMutedIds().toHashSet()
        val seenIds = if (!options.excludeSeen) {
            emptySet()
        } else if (options.softSeenExpireDays > 0) {
            val cutoff = System.currentTimeMillis() - options.softSeenExpireDays * 24L * 60L * 60L * 1000L
            dao.getActiveSeenIds(cutoff).toHashSet()
        } else {
            dao.getSeenIds().toHashSet()
        }
        val stylePoolIds = dao.getStylePoolIds().toHashSet()
        val importedNaiTags = dao.getImportedNaiTagSet().toHashSet()
        val keepPool = dao.getKeepStylePoolArtists()
        val stylePoolTags = dao.getStylePoolTags().map { NaiTagNormalizer.normalize(it) }.filter { it.isNotBlank() }.toHashSet()
        val excludedNaiTags = (importedNaiTags + stylePoolTags).toHashSet()

        // --- Mode 5: Booru-First Reverse Discovery (v3.0 co-occurrence + MicroMemory + DPP) ---
        if (options.mode == DiscoveryMode.DANBOORU_REVERSE) {
            val seedNaiTags = keepPool.mapNotNull { it.suggestedTag.trim().takeIf { t -> t.isNotBlank() } }
            val rawReverse = danbooruClient.discoverArtistsReverse(
                postRange = options.danbooruPostRange,
                styleTag = options.danbooruStyleTag,
                excludedNormalizedTags = excludedNaiTags,
                seedNaiTags = seedNaiTags,
                limit = TARGET_CARD_COUNT + 10
            )
            val filtered = rawReverse.filter { card ->
                val uid = card.user.id
                uid !in mutedIds &&
                    (!options.excludeSeen || uid !in seenIds) &&
                    (!options.excludeStylePool || uid !in stylePoolIds)
            }
            val scoredReverse = filtered.map { card ->
                val canonical = memoryModel.extractCanonicalTags(card.sampleIllusts)
                val match = memoryModel.scoreCandidate(canonical, memorySnap)
                val sweet = DanbooruClient.computeNaiSweetSpotScore(card.danbooruPostCount)
                val quality = card.affinityScore.toDouble() * (0.55 + 0.90 * match.score) * sweet * card.naiPurityScore
                val enriched = card.copy(
                    memoryMatchPercent = if (memorySnap.totalEpisodes > 0) match.matchPercent else 0,
                    matchedStyleTags = match.matchedTags,
                    canonicalStyleTags = canonical
                )
                Triple(enriched, quality, canonical.toSet())
            }
            val dppPicked = applyHardScattering(
                rerankWithFastGreedyDpp(scoredReverse, TARGET_CARD_COUNT)
            )
            recordExposedStyleWindow(dppPicked)
            return@withContext dppPicked
        }

        // --- Pixiv Discovery Modes ---
        if (myUserId > 0L) {
            syncFollowingIncrementalIfStale(myUserId)
        }
        var followedList = dao.getAllFollowed()
        if (followedList.isEmpty() && myUserId > 0L) {
            syncFollowingList(myUserId)
            followedList = dao.getAllFollowed()
        }
        val followedIds = followedList.mapTo(HashSet()) { it.userId }

        val isExcluded: (Long, Boolean) -> Boolean = { uid, apiFollowed ->
            when {
                uid <= 0L || uid == myUserId || uid in mutedIds -> true
                options.excludeFollowed && (uid in followedIds || apiFollowed) -> true
                options.excludeSeen && uid in seenIds -> true
                options.excludeStylePool && uid in stylePoolIds -> true
                else -> false
            }
        }

        // Auto-Top-Up Loop
        val accumulated = linkedMapOf<Long, DiscoveredArtistCard>()
        val maxRounds = if (options.pinnedSeedArtist != null) 1 else MAX_TOP_UP_ROUNDS
        val usedSeedsThisCall = hashSetOf<Long>()

        for (round in 0 until maxRounds) {
            val roundRaw = when (options.mode) {
                DiscoveryMode.RELATED_ARTISTS -> discoverViaRelatedArtists(
                    followedList = followedList,
                    pinnedSeed = options.pinnedSeedArtist,
                    isExcluded = isExcluded,
                    followedIds = followedIds,
                    stylePoolIds = stylePoolIds,
                    currentBatch = currentBatch,
                    multiHopEnabled = options.multiHopEnabled,
                    excludeSeedIds = usedSeedsThisCall
                )
                DiscoveryMode.BOOKMARK_RIPPLE -> discoverViaBookmarkRipple(
                    myUserId = myUserId,
                    pinnedSeed = options.pinnedSeedArtist,
                    isExcluded = isExcluded,
                    followedIds = followedIds,
                    stylePoolIds = stylePoolIds
                )
                DiscoveryMode.FOLLOWING_GRAPH -> discoverViaFollowingGraph(
                    followedList = followedList,
                    pinnedSeed = options.pinnedSeedArtist,
                    isExcluded = isExcluded,
                    followedIds = followedIds,
                    stylePoolIds = stylePoolIds,
                    currentBatch = currentBatch,
                    multiHopEnabled = options.multiHopEnabled,
                    excludeSeedIds = usedSeedsThisCall
                )
                DiscoveryMode.ANTI_BUBBLE_FEED -> discoverViaAntiBubbleFeed(
                    isExcluded = isExcluded,
                    followedIds = followedIds,
                    stylePoolIds = stylePoolIds
                )
                DiscoveryMode.DANBOORU_REVERSE -> emptyList()
            }

            for (card in roundRaw) {
                if (card.sampleIllusts.isEmpty()) continue
                if (!matchesCreatorFilter(options.creatorFilter, card.isLikelyAi)) continue
                val normAcc = NaiTagNormalizer.normalize(card.user.account)
                val normName = NaiTagNormalizer.normalize(card.user.name)
                if (normAcc in excludedNaiTags || normName in excludedNaiTags) continue
                accumulated.putIfAbsent(card.user.id, card)
            }
            if (accumulated.size >= MIN_ACCEPTABLE_CARDS) break
        }

        if (accumulated.isEmpty()) return@withContext emptyList()

        // v3.0 Composite Quality Scoring: MicroMemory × Purity × HopBonus / HubPenalty
        val scored = accumulated.values.map { card ->
            val avgBm = card.sampleIllusts.map { max(it.totalBookmarks, 0) }.average()
            val hubPenalty = max(log10(10.0 + avgBm), 1.0).pow(options.nicheLevel.gamma)
            val hopBonus = if (card.hopDepth >= 2) 1.25 else 1.0
            val canonicalTags = memoryModel.extractCanonicalTags(card.sampleIllusts)
            val match = memoryModel.scoreCandidate(canonicalTags, memorySnap)
            val purity = computeIllustPurity(card.sampleIllusts)
            val memoryMultiplier = 0.55 + 0.90 * match.score
            val baseScore = (card.affinityScore.toDouble() * hopBonus * memoryMultiplier * purity) / hubPenalty

            val enriched = card.copy(
                avgBookmarks = avgBm.toInt(),
                memoryMatchPercent = if (memorySnap.totalEpisodes > 0) match.matchPercent else 0,
                matchedStyleTags = match.matchedTags,
                canonicalStyleTags = canonicalTags,
                naiPurityScore = purity
            )
            Triple(enriched, baseScore, canonicalTags.toSet())
        }

        // v3.0 Fast Greedy DPP + Hard Scattering
        var reranked = applyHardScattering(
            rerankWithFastGreedyDpp(
                items = scored,
                limit = if (options.onlyNaiAvailable) TARGET_CARD_COUNT + 10 else TARGET_CARD_COUNT
            )
        )

        // Optional lightweight Danbooru NAI availability pre-check + Sweet-Spot boost
        if (options.enableNaiPrecheck || options.onlyNaiAvailable) {
            reranked = coroutineScope {
                reranked.map { card ->
                    async {
                        val hit = danbooruClient.quickCheckNaiAvailability(
                            pixivUid = card.user.id,
                            userName = card.user.name,
                            account = card.user.account,
                            sampleIllustIds = card.sampleIllusts.map { it.id }
                        )
                        if (hit != null) {
                            card.copy(danbooruTag = hit.tagName, danbooruPostCount = hit.postCount)
                        } else card
                    }
                }.awaitAll()
            }
            reranked = reranked.filter { card ->
                val dTag = card.danbooruTag?.let { NaiTagNormalizer.normalize(it) }
                val inBlacklist = dTag != null && dTag in excludedNaiTags
                val meetsNai = !options.onlyNaiAvailable || ((card.danbooruPostCount ?: 0) >= 50)
                !inBlacklist && meetsNai
            }.take(TARGET_CARD_COUNT)
        }

        // Feed top fresh unfollowed discoveries into 2-Hop Frontier
        if (options.multiHopEnabled && reranked.isNotEmpty()) {
            val now = System.currentTimeMillis()
            val frontierUpdates = reranked
                .filter { !it.isFollowed && !it.fromDanbooruReverse && it.user.id > 0L }
                .take(8)
                .map { card ->
                    HopFrontierEntity(
                        userId = card.user.id,
                        name = card.user.name,
                        hopDepth = (card.hopDepth + 1).coerceAtMost(3),
                        score = card.affinityScore.toDouble(),
                        addedAtMs = now
                    )
                }
            if (frontierUpdates.isNotEmpty()) {
                runCatching { dao.upsertHopFrontier(frontierUpdates) }
            }
        }

        recordExposedStyleWindow(reranked)
        reranked
    }

    private fun computeIllustPurity(illusts: List<PixivIllust>): Float {
        if (illusts.isEmpty()) return 1.0f
        var impureCount = 0
        for (ill in illusts) {
            val hasImpure = ill.tags.any { t ->
                val raw = t.name.trim().lowercase(Locale.ROOT)
                val trans = t.translatedName?.trim()?.lowercase(Locale.ROOT).orEmpty()
                raw in MicroMemoryModel.NOISE_PURITY_TAGS ||
                    trans in MicroMemoryModel.NOISE_PURITY_TAGS ||
                    raw.contains("漫画") || raw.contains("落書き") || raw.contains("モノクロ")
            }
            if (hasImpure) impureCount++
        }
        val ratio = impureCount.toFloat() / illusts.size.toFloat()
        return (1.0f - ratio * 0.45f).coerceIn(0.50f, 1.0f)
    }

    private data class CandidateSeed(
        val userId: Long,
        val name: String,
        val isBoosted: Boolean,
        val hopDepth: Int
    )

    private data class ScoredSeed(
        val seed: CandidateSeed,
        val bandit: SeedBanditEntity,
        val sampleScore: Double
    )

    private suspend fun selectSeedsWithThompsonSampling(
        followedList: List<FollowedArtistEntity>,
        modeKey: String,
        count: Int,
        currentBatch: Long,
        multiHopEnabled: Boolean,
        excludeSeedIds: MutableSet<Long>
    ): List<CandidateSeed> {
        val pool = linkedMapOf<Long, CandidateSeed>()

        for (sp in dao.getKeepStylePoolArtists()) {
            if (sp.userId < 9_000_000_000L) {
                pool[sp.userId] = CandidateSeed(sp.userId, sp.name, isBoosted = true, hopDepth = 1)
            }
        }
        for (f in followedList) {
            pool.putIfAbsent(f.userId, CandidateSeed(f.userId, f.name, isBoosted = false, hopDepth = 1))
        }
        if (multiHopEnabled) {
            for (h in dao.getTopHopFrontier(60)) {
                pool.putIfAbsent(h.userId, CandidateSeed(h.userId, h.name, isBoosted = false, hopDepth = h.hopDepth))
            }
        }

        if (pool.isEmpty()) return emptyList()

        val cursorMap = dao.getSeedCursorsByMode(modeKey).associateBy { it.seedUserId }
        val banditMap = dao.getAllSeedBandits().associateBy { it.seedUserId }
        val now = System.currentTimeMillis()

        var available = pool.values.filter { seed ->
            seed.userId !in excludeSeedIds && cursorMap[seed.userId]?.exhausted != true
        }
        if (available.isEmpty()) {
            available = pool.values.filter { it.userId !in excludeSeedIds }
        }
        if (available.isEmpty()) return emptyList()

        val scored = available.map { seed ->
            val bandit = banditMap[seed.userId] ?: SeedBanditEntity(
                seedUserId = seed.userId,
                alpha = if (seed.isBoosted) 3.0 else 1.5,
                beta = 1.0,
                pulls = 0,
                lastPulledAtMs = 0L,
                lastPulledBatch = 0L
            )
            val batchGap = currentBatch - bandit.lastPulledBatch
            val timeGap = now - bandit.lastPulledAtMs
            val inCooldown = bandit.pulls > 0 && (batchGap in 0 until SEED_BATCH_COOLDOWN || timeGap < SEED_TIME_COOLDOWN_MS)
            val cooldownFactor = if (inCooldown) 0.15 else 1.0
            val hopBonus = if (seed.hopDepth >= 2) 1.15 else 1.0
            val sample = sampleBeta(bandit.alpha, bandit.beta) * cooldownFactor * hopBonus
            ScoredSeed(seed, bandit, sample)
        }

        val chosen = mutableListOf<ScoredSeed>()
        val chosenIds = hashSetOf<Long>()

        val exploreSlots = max(1, (count * EPSILON_EXPLORE_RATIO).toInt())
        val coldSeeds = scored
            .sortedWith(compareBy<ScoredSeed> { it.bandit.pulls }.thenBy { it.bandit.lastPulledAtMs })
            .take(exploreSlots * 3)
            .shuffled(rng)
        for (s in coldSeeds) {
            if (chosen.size >= exploreSlots) break
            if (chosenIds.add(s.seed.userId)) chosen.add(s)
        }

        for (s in scored.sortedByDescending { it.sampleScore }) {
            if (chosen.size >= count) break
            if (chosenIds.add(s.seed.userId)) chosen.add(s)
        }

        val updatedBandits = chosen.map { s ->
            s.bandit.copy(
                pulls = s.bandit.pulls + 1,
                lastPulledAtMs = now,
                lastPulledBatch = currentBatch
            )
        }
        dao.upsertSeedBandits(updatedBandits)
        excludeSeedIds.addAll(chosenIds)
        return chosen.map { it.seed }
    }

    private suspend fun discoverViaRelatedArtists(
        followedList: List<FollowedArtistEntity>,
        pinnedSeed: PixivUser?,
        isExcluded: (Long, Boolean) -> Boolean,
        followedIds: Set<Long>,
        stylePoolIds: Set<Long>,
        currentBatch: Long,
        multiHopEnabled: Boolean,
        excludeSeedIds: MutableSet<Long>
    ): List<DiscoveredArtistCard> = coroutineScope {
        val modeKey = DiscoveryMode.RELATED_ARTISTS.name
        val seeds = if (pinnedSeed != null) {
            listOf(CandidateSeed(pinnedSeed.id, pinnedSeed.name, true, hopDepth = 2))
        } else {
            selectSeedsWithThompsonSampling(followedList, modeKey, 6, currentBatch, multiHopEnabled, excludeSeedIds)
        }
        if (seeds.isEmpty()) return@coroutineScope emptyList()

        val results = seeds.map { seed ->
            async {
                val cursor = dao.getSeedCursor(seed.userId, modeKey)
                val resp = runCatching { api.getRelatedUsers(seed.userId, cursor?.nextUrl) }.getOrNull()
                Triple(seed, cursor, resp)
            }
        }.awaitAll()

        data class Acc(
            val user: PixivUser,
            val illusts: LinkedHashMap<Long, PixivIllust> = linkedMapOf(),
            val seedNames: LinkedHashSet<String> = linkedSetOf(),
            val seedIds: LinkedHashSet<Long> = linkedSetOf(),
            var pprWeight: Double = 0.0,
            var minHop: Int = 1
        )

        val accMap = linkedMapOf<Long, Acc>()
        val now = System.currentTimeMillis()

        for ((seed, oldCursor, resp) in results) {
            val previews = resp?.userPreviews.orEmpty()
            // Adamic-Adar / PPR inverse-outdegree normalization: 1 / ln(2 + outDegree)
            val seedVote = (if (seed.isBoosted) 1.45 else 1.0) / ln(2.0 + previews.size.toDouble())
            var newFromSeed = 0
            for (preview in previews) {
                if (preview.isMuted || preview.illusts.isEmpty()) continue
                if (isExcluded(preview.user.id, preview.user.isFollowed)) continue
                newFromSeed++
                val acc = accMap.getOrPut(preview.user.id) {
                    Acc(user = preview.user, minHop = seed.hopDepth)
                }
                preview.illusts.forEach { acc.illusts[it.id] = it }
                acc.seedNames.add(seed.name)
                acc.seedIds.add(seed.userId)
                acc.pprWeight += seedVote
                if (seed.hopDepth < acc.minHop) acc.minHop = seed.hopDepth
            }
            val nextUrl = resp?.nextUrl?.takeIf { it.isNotBlank() }
            val emptyStreak = if (newFromSeed == 0) (oldCursor?.emptyStreak ?: 0) + 1 else 0
            val exhausted = nextUrl == null || emptyStreak >= 2
            dao.upsertSeedCursor(
                SeedCursorEntity(
                    seedUserId = seed.userId,
                    mode = modeKey,
                    nextUrl = nextUrl,
                    pageDepth = (oldCursor?.pageDepth ?: 0) + 1,
                    exhausted = exhausted,
                    emptyStreak = emptyStreak,
                    updatedAtMs = now
                )
            )
        }

        accMap.values.map { acc ->
            val illustList = acc.illusts.values.take(3)
            val isAi = illustList.count { it.isAiGenerated } * 2 >= illustList.size.coerceAtLeast(1)
            val hopLabel = if (acc.minHop >= 2) " · ${acc.minHop}跳破圈" else ""
            val reason = "关联自 ${acc.seedNames.take(2).joinToString(" / ")}$hopLabel"
            DiscoveredArtistCard(
                user = acc.user,
                sampleIllusts = illustList,
                discoveryReason = reason,
                affinityScore = (acc.pprWeight * 12.0).toInt().coerceAtLeast(1) + illustList.size,
                isFollowed = acc.user.id in followedIds || acc.user.isFollowed,
                inStylePool = acc.user.id in stylePoolIds,
                isLikelyAi = isAi,
                sourceSeedIds = acc.seedIds.toList(),
                hopDepth = acc.minHop
            )
        }
    }

    private suspend fun discoverViaFollowingGraph(
        followedList: List<FollowedArtistEntity>,
        pinnedSeed: PixivUser?,
        isExcluded: (Long, Boolean) -> Boolean,
        followedIds: Set<Long>,
        stylePoolIds: Set<Long>,
        currentBatch: Long,
        multiHopEnabled: Boolean,
        excludeSeedIds: MutableSet<Long>
    ): List<DiscoveredArtistCard> = coroutineScope {
        val modeKey = DiscoveryMode.FOLLOWING_GRAPH.name
        val seeds = if (pinnedSeed != null) {
            listOf(CandidateSeed(pinnedSeed.id, pinnedSeed.name, true, hopDepth = 2))
        } else {
            selectSeedsWithThompsonSampling(followedList, modeKey, 6, currentBatch, multiHopEnabled, excludeSeedIds)
        }
        if (seeds.isEmpty()) return@coroutineScope emptyList()

        val results = seeds.map { seed ->
            async {
                val cursor = dao.getSeedCursor(seed.userId, modeKey)
                val resp = runCatching { api.getUserFollowing(seed.userId, "public", cursor?.nextUrl) }.getOrNull()
                Triple(seed, cursor, resp)
            }
        }.awaitAll()

        data class Acc(
            val user: PixivUser,
            val illusts: LinkedHashMap<Long, PixivIllust> = linkedMapOf(),
            val followedByNames: LinkedHashSet<String> = linkedSetOf(),
            val followedByIds: LinkedHashSet<Long> = linkedSetOf(),
            var pprWeight: Double = 0.0,
            var minHop: Int = 2
        )

        val accMap = linkedMapOf<Long, Acc>()
        val now = System.currentTimeMillis()

        for ((seed, oldCursor, resp) in results) {
            val previews = resp?.userPreviews.orEmpty()
            val seedVote = (if (seed.isBoosted) 1.5 else 1.0) / ln(2.0 + previews.size.toDouble())
            var newFromSeed = 0
            for (preview in previews) {
                if (preview.isMuted || preview.illusts.isEmpty()) continue
                if (isExcluded(preview.user.id, preview.user.isFollowed)) continue
                newFromSeed++
                val acc = accMap.getOrPut(preview.user.id) {
                    Acc(user = preview.user, minHop = (seed.hopDepth + 1).coerceAtMost(3))
                }
                preview.illusts.forEach { acc.illusts[it.id] = it }
                acc.followedByNames.add(seed.name)
                acc.followedByIds.add(seed.userId)
                acc.pprWeight += seedVote
            }
            val nextUrl = resp?.nextUrl?.takeIf { it.isNotBlank() }
            val emptyStreak = if (newFromSeed == 0) (oldCursor?.emptyStreak ?: 0) + 1 else 0
            val exhausted = nextUrl == null || emptyStreak >= 2
            dao.upsertSeedCursor(
                SeedCursorEntity(
                    seedUserId = seed.userId,
                    mode = modeKey,
                    nextUrl = nextUrl,
                    pageDepth = (oldCursor?.pageDepth ?: 0) + 1,
                    exhausted = exhausted,
                    emptyStreak = emptyStreak,
                    updatedAtMs = now
                )
            )
        }

        accMap.values.map { acc ->
            val illustList = acc.illusts.values.take(3)
            val isAi = illustList.count { it.isAiGenerated } * 2 >= illustList.size.coerceAtLeast(1)
            val reason = "${acc.followedByNames.take(2).joinToString("、")} 等关注"
            DiscoveredArtistCard(
                user = acc.user,
                sampleIllusts = illustList,
                discoveryReason = reason,
                affinityScore = (acc.pprWeight * 15.0).toInt().coerceAtLeast(1) + illustList.size,
                isFollowed = acc.user.id in followedIds || acc.user.isFollowed,
                inStylePool = acc.user.id in stylePoolIds,
                isLikelyAi = isAi,
                sourceSeedIds = acc.followedByIds.toList(),
                hopDepth = acc.minHop
            )
        }
    }

    private suspend fun discoverViaBookmarkRipple(
        myUserId: Long,
        pinnedSeed: PixivUser?,
        isExcluded: (Long, Boolean) -> Boolean,
        followedIds: Set<Long>,
        stylePoolIds: Set<Long>
    ): List<DiscoveredArtistCard> = coroutineScope {
        val modeKey = DiscoveryMode.BOOKMARK_RIPPLE.name
        val seedIllusts = if (pinnedSeed != null) {
            runCatching { api.getUserIllusts(pinnedSeed.id).illusts }.getOrDefault(emptyList())
                .shuffled(rng).take(5)
        } else {
            val bmCursor = dao.getSeedCursor(myUserId, modeKey)
            val pub = runCatching { api.getUserBookmarks(myUserId, "public", bmCursor?.nextUrl) }.getOrNull()
            val nextBmUrl = pub?.nextUrl?.takeIf { it.isNotBlank() }
            dao.upsertSeedCursor(
                SeedCursorEntity(
                    seedUserId = myUserId,
                    mode = modeKey,
                    nextUrl = nextBmUrl,
                    pageDepth = (bmCursor?.pageDepth ?: 0) + 1,
                    exhausted = false,
                    emptyStreak = 0,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            pub?.illusts.orEmpty().shuffled(rng).take(5)
        }
        if (seedIllusts.isEmpty()) return@coroutineScope emptyList()

        val relatedLists = seedIllusts.map { seedIllust ->
            async {
                val related = runCatching { api.getRelatedIllusts(seedIllust.id).illusts }.getOrDefault(emptyList())
                seedIllust to related
            }
        }.awaitAll()

        data class Acc(
            val user: PixivUser,
            val illusts: LinkedHashMap<Long, PixivIllust> = linkedMapOf(),
            val matchedTitles: LinkedHashSet<String> = linkedSetOf(),
            val matchedSeedIds: LinkedHashSet<Long> = linkedSetOf()
        )

        val accMap = linkedMapOf<Long, Acc>()
        for ((seed, relList) in relatedLists) {
            for (ill in relList) {
                if (isExcluded(ill.user.id, ill.user.isFollowed)) continue
                val acc = accMap.getOrPut(ill.user.id) { Acc(ill.user) }
                acc.illusts[ill.id] = ill
                acc.matchedTitles.add(seed.title.take(12))
                if (seed.user.id > 0) acc.matchedSeedIds.add(seed.user.id)
            }
        }

        accMap.values.map { acc ->
            val illustList = acc.illusts.values.take(3)
            val isAi = illustList.count { it.isAiGenerated } * 2 >= illustList.size.coerceAtLeast(1)
            val reason = "相似于收藏「${acc.matchedTitles.firstOrNull().orEmpty()}」"
            DiscoveredArtistCard(
                user = acc.user,
                sampleIllusts = illustList,
                discoveryReason = reason,
                affinityScore = acc.matchedTitles.size * 3 + illustList.size,
                isFollowed = acc.user.id in followedIds || acc.user.isFollowed,
                inStylePool = acc.user.id in stylePoolIds,
                isLikelyAi = isAi,
                sourceSeedIds = acc.matchedSeedIds.toList(),
                hopDepth = 2
            )
        }
    }

    private suspend fun discoverViaAntiBubbleFeed(
        isExcluded: (Long, Boolean) -> Boolean,
        followedIds: Set<Long>,
        stylePoolIds: Set<Long>
    ): List<DiscoveredArtistCard> {
        val modeKey = DiscoveryMode.ANTI_BUBBLE_FEED.name
        val cursor = dao.getSeedCursor(0L, modeKey)
        val resp = runCatching { api.getRecommendedIllusts(cursor?.nextUrl) }.getOrNull() ?: return emptyList()
        dao.upsertSeedCursor(
            SeedCursorEntity(
                seedUserId = 0L,
                mode = modeKey,
                nextUrl = resp.nextUrl?.takeIf { it.isNotBlank() },
                pageDepth = (cursor?.pageDepth ?: 0) + 1,
                exhausted = false,
                emptyStreak = 0,
                updatedAtMs = System.currentTimeMillis()
            )
        )
        val grouped = linkedMapOf<Long, MutableList<PixivIllust>>()
        for (ill in resp.illusts) {
            if (isExcluded(ill.user.id, ill.user.isFollowed)) continue
            grouped.getOrPut(ill.user.id) { mutableListOf() }.add(ill)
        }
        return grouped.values.map { list ->
            val u = list.first().user
            val samples = list.take(3)
            val isAi = samples.count { it.isAiGenerated } * 2 >= samples.size.coerceAtLeast(1)
            DiscoveredArtistCard(
                user = u,
                sampleIllusts = samples,
                discoveryReason = "破茧推荐 · 全站分页挖掘",
                affinityScore = samples.size + 1,
                isFollowed = u.id in followedIds || u.isFollowed,
                inStylePool = u.id in stylePoolIds,
                isLikelyAi = isAi,
                sourceSeedIds = emptyList(),
                hopDepth = 2
            )
        }
    }

    private fun matchesCreatorFilter(filter: CreatorTypeFilter, isAi: Boolean): Boolean = when (filter) {
        CreatorTypeFilter.ALL -> true
        CreatorTypeFilter.HUMAN_ONLY -> !isAi
        CreatorTypeFilter.AI_ONLY -> isAi
    }

    private fun tagCosineSimilarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var inter = 0
        for (x in a) if (x in b) inter++
        if (inter == 0) return 0.0
        return inter.toDouble() / sqrt(a.size.toDouble() * b.size.toDouble())
    }

    private fun recordExposedStyleWindow(cards: List<DiscoveredArtistCard>) {
        synchronized(recentExposedTagSets) {
            for (card in cards) {
                val tags = card.canonicalStyleTags.toSet()
                if (tags.isNotEmpty()) {
                    recentExposedTagSets.addLast(tags)
                    while (recentExposedTagSets.size > RECENT_STYLE_WINDOW) {
                        recentExposedTagSets.removeFirst()
                    }
                }
            }
        }
    }

    /**
     * NeurIPS 2018 Fast Greedy MAP Inference for Determinantal Point Processes (DPP)
     * Complexity: O(k^2 * N) using incremental Cholesky factorization of kernel L_ij = q_i * S_ij * q_j.
     * Balances item quality (q_i) and global geometric diversity (det(L_Y)) far better than pairwise MMR.
     */
    private fun rerankWithFastGreedyDpp(
        items: List<Triple<DiscoveredArtistCard, Double, Set<String>>>,
        limit: Int
    ): List<DiscoveredArtistCard> {
        val n = items.size
        if (n <= 2) {
            return items.sortedByDescending { it.second }.map { it.first }
        }
        val k = minOf(limit, n)
        val maxRel = items.maxOf { it.second }
        val minRel = items.minOf { it.second }
        val span = max(maxRel - minRel, 1e-6)

        val recentSnapshot: List<Set<String>> = synchronized(recentExposedTagSets) {
            recentExposedTagSets.toList()
        }

        // Normalized positive quality vector q_i in [0.25, 2.0] with cross-batch fatigue damping
        val q = DoubleArray(n) { i ->
            val normRel = (items[i].second - minRel) / span
            val tags = items[i].third
            val fatigue = if (recentSnapshot.isEmpty() || tags.isEmpty()) {
                0.0
            } else {
                recentSnapshot.maxOf { prev -> tagCosineSimilarity(tags, prev) } * 0.28
            }
            (0.35 + (normRel - fatigue).coerceAtLeast(0.0) * 1.65).coerceAtLeast(0.20)
        }

        // Kernel diagonal d_i^2 = L_ii = q_i^2 (since S_ii = 1.0)
        val di2 = DoubleArray(n) { i -> q[i] * q[i] }
        val c = Array(k) { DoubleArray(n) }
        val selectedIndices = mutableListOf<Int>()
        val selectedMask = BooleanArray(n)

        var bestIdx = (0 until n).maxByOrNull { di2[it] } ?: 0
        selectedIndices.add(bestIdx)
        selectedMask[bestIdx] = true

        while (selectedIndices.size < k) {
            val iter = selectedIndices.size - 1
            val j = selectedIndices[iter]
            val dj = sqrt(max(di2[j], 1e-9))

            for (i in 0 until n) {
                if (selectedMask[i]) continue
                val sim = tagCosineSimilarity(items[j].third, items[i].third)
                // Add slight similarity if sharing the exact same primary seed
                val seedSim = if (items[j].first.sourceSeedIds.isNotEmpty() &&
                    items[j].first.sourceSeedIds.first() == items[i].first.sourceSeedIds.firstOrNull()
                ) 0.18 else 0.0
                val lij = q[j] * q[i] * (sim + seedSim).coerceAtMost(0.95)
                var dot = 0.0
                for (prev in 0 until iter) {
                    dot += c[prev][j] * c[prev][i]
                }
                val e_i = (lij - dot) / dj
                c[iter][i] = e_i
                di2[i] = max(0.0, di2[i] - e_i * e_i)
            }

            var nextBest = -1
            var nextVal = -1.0
            for (i in 0 until n) {
                if (!selectedMask[i] && di2[i] > nextVal) {
                    nextVal = di2[i]
                    nextBest = i
                }
            }
            if (nextBest == -1) break
            selectedIndices.add(nextBest)
            selectedMask[nextBest] = true
        }

        return selectedIndices.map { items[it].first }
    }

    /**
     * Industrial Hard Scattering: ensures cards originating from the exact same primary seed
     * are separated by at least HARD_SCATTER_MIN_GAP (2) slots in the final feed.
     */
    private fun applyHardScattering(cards: List<DiscoveredArtistCard>): List<DiscoveredArtistCard> {
        if (cards.size <= 3) return cards
        val pool = cards.toMutableList()
        val result = mutableListOf<DiscoveredArtistCard>()

        while (pool.isNotEmpty()) {
            val recentSeeds = result.takeLast(HARD_SCATTER_MIN_GAP)
                .mapNotNull { it.sourceSeedIds.firstOrNull() }
                .toSet()
            val pickIdx = pool.indexOfFirst { card ->
                val primary = card.sourceSeedIds.firstOrNull()
                primary == null || primary !in recentSeeds
            }.let { if (it >= 0) it else 0 }
            result.add(pool.removeAt(pickIdx))
        }
        return result
    }

    private fun sampleBeta(alpha: Double, beta: Double): Double {
        val x = sampleGamma(alpha.coerceAtLeast(0.1))
        val y = sampleGamma(beta.coerceAtLeast(0.1))
        return if (x + y <= 0.0) 0.5 else x / (x + y)
    }

    private fun sampleGamma(shape: Double): Double {
        if (shape < 1.0) {
            return sampleGamma(shape + 1.0) * rng.nextDouble().coerceAtLeast(1e-9).pow(1.0 / shape)
        }
        val d = shape - 1.0 / 3.0
        val c = 1.0 / sqrt(9.0 * d)
        while (true) {
            val z = nextGaussian()
            val v = 1.0 + c * z
            if (v > 0.0) {
                val v3 = v * v * v
                val u = rng.nextDouble().coerceAtLeast(1e-9)
                val z2 = z * z
                if (u < 1.0 - 0.0331 * z2 * z2 || ln(u) < 0.5 * z2 + d * (1.0 - v3 + ln(v3))) {
                    return d * v3
                }
            }
        }
    }

    private fun nextGaussian(): Double {
        val u1 = rng.nextDouble().coerceAtLeast(1e-9)
        val u2 = rng.nextDouble()
        return sqrt(-2.0 * ln(u1)) * cos(2.0 * Math.PI * u2)
    }
}

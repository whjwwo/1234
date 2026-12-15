package com.pixivradar.app.engine

import com.pixivradar.app.data.MemoryEpisodeEntity
import com.pixivradar.app.data.MemorySynapseEntity
import com.pixivradar.app.data.MemoryTagNodeEntity
import com.pixivradar.app.data.RadarDao
import com.pixivradar.app.pixiv.PixivIllust
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * PixivRadar v3.0 — On-Device Dual-Memory Micro Model (Zero Cloud LLM, Zero NDK)
 *
 * Inspired by Complementary Learning Systems (CLS):
 * 1. Short-Term Working Memory: Ebbinghaus exponential decay (tau = 24h) captures what style
 *    the user is actively hunting *right now*.
 * 2. Long-Term Semantic Memory: Online L2-regularized SGD updates over canonical style tags +
 *    Hebbian co-occurrence synapses ("tags liked together wire together").
 * 3. Memory Consolidation: Automatically clusters Hebbian synapses into 3-5 Taste Archetypes
 *    and detects fatigue / negative triggers.
 */
class MicroMemoryModel(private val dao: RadarDao) {

    companion object {
        private const val SHORT_TERM_TAU_MS = 24.0 * 60.0 * 60.0 * 1000.0 // 24 hours
        private const val L2_DECAY = 0.985
        private const val SYNAPSE_DECAY = 0.96
        private const val MIN_WEIGHT = -5.0
        private const val MAX_WEIGHT = 8.0

        private val STOP_TAGS = setOf(
            "r-18", "r-18g", "r18", "nsfw", "original", "オリジナル", "女の子", "男の子",
            "1girl", "1boy", "solo", "female", "male", "pixiv", "illust", "イラスト",
            "ai生成", "aiイラスト", "ai", "ai_generated", "novelai", "stablediffusion",
            "stable_diffusion", "comfyui", "highres", "absurdres", "commentary_request",
            "translated", "translation_request", "looking_at_viewer", "smile", "blush",
            "long_hair", "short_hair", "open_mouth", "upper_body", "portrait", "solo_focus"
        )

        /**
         * Bilingual Pixiv/Danbooru style canonicalization dictionary.
         * Bridges Japanese Pixiv tags and English Danbooru tags into one unified style space!
         */
        private val CANONICAL_STYLE_MAP: Map<String, String> = mapOf(
            // Painting & Rendering
            "厚塗り" to "painterly",
            "厚涂" to "painterly",
            "impasto" to "painterly",
            "painterly" to "painterly",
            "油絵" to "oil_painting",
            "oil_painting_(medium)" to "oil_painting",
            "水彩" to "watercolor",
            "透明水彩" to "watercolor",
            "watercolor_(medium)" to "watercolor",
            "watercolor" to "watercolor",
            "アニメ塗り" to "cel_shading",
            "ギャルゲ塗り" to "cel_shading",
            "赛璐璐" to "cel_shading",
            "cel_shading" to "cel_shading",
            "flat_color" to "flat_color",
            "平涂" to "flat_color",
            "鉛筆" to "sketch",
            "落書き" to "sketch",
            "線画" to "lineart",
            "lineart" to "lineart",
            "モノクロ" to "monochrome",
            "白黒" to "monochrome",
            "monochrome" to "monochrome",
            "greyscale" to "monochrome",
            "漫画" to "comic",
            "4コマ" to "comic",
            "comic" to "comic",
            "4koma" to "comic",
            "ドット絵" to "pixel_art",
            "pixel_art" to "pixel_art",
            // Lighting & Color Atmosphere
            "逆光" to "backlighting",
            "backlighting" to "backlighting",
            "光" to "dramatic_lighting",
            "光影" to "dramatic_lighting",
            "dramatic_lighting" to "dramatic_lighting",
            "cinematic_lighting" to "dramatic_lighting",
            "chiaroscuro" to "dramatic_lighting",
            "パステル" to "pastel_colors",
            "淡い" to "pastel_colors",
            "pastel_colors" to "pastel_colors",
            "pale_color" to "pastel_colors",
            "ネオン" to "neon_colors",
            "neon" to "neon_colors",
            "cyberpunk" to "cyberpunk",
            "サイバーパンク" to "cyberpunk",
            "レトロ" to "retro_artstyle",
            "昭和レトロ" to "retro_artstyle",
            "1990s_(style)" to "retro_artstyle",
            "1980s_(style)" to "retro_artstyle",
            "retro_artstyle" to "retro_artstyle",
            // Scene & Aesthetics
            "背景" to "scenery",
            "風景" to "scenery",
            "情景" to "scenery",
            "scenery" to "scenery",
            "detailed_background" to "scenery",
            "ゴシック" to "gothic",
            "gothic" to "gothic",
            "ファンタジー" to "fantasy",
            "fantasy" to "fantasy",
            "和風" to "japanese_style",
            "着物" to "japanese_style",
            "中華風" to "chinese_style",
            "チャイナ" to "chinese_style",
            "ダーク" to "dark_atmosphere",
            "dark" to "dark_atmosphere",
            "幻想的" to "ethereal",
            "透明感" to "transparent_glow",
            "美少女" to "bishoujo",
            "メカ" to "mecha",
            "mecha" to "mecha",
            "sf" to "sci_fi",
            "sci-fi" to "sci_fi",
            "science_fiction" to "sci_fi",
            "ケモノ" to "furry",
            "furry" to "furry",
            "ちび" to "chibi",
            "sd" to "chibi",
            "chibi" to "chibi"
        )

        val NOISE_PURITY_TAGS = setOf("comic", "4koma", "monochrome", "greyscale", "sketch", "manga", "lineart")
    }

    enum class ActionType(val code: String, val reward: Double) {
        KEEP("KEEP", 1.45),
        PIN_SEED("PIN_SEED", 1.25),
        FOLLOW("FOLLOW", 1.05),
        SKIP("SKIP", -0.45),
        MUTE("MUTE", -1.00)
    }

    data class MemorySnapshot(
        val effectiveWeights: Map<String, Double>,
        val shortTermWeights: Map<String, Double>,
        val longTermWeights: Map<String, Double>,
        val synapses: Map<String, List<Pair<String, Double>>>,
        val totalEpisodes: Int
    )

    data class MatchExplanation(
        /** 0.0 .. 1.0 normalized match score (0.5 = neutral cold start) */
        val score: Double,
        val matchPercent: Int,
        val matchedTags: List<String>,
        val avoidedTags: List<String>
    )

    data class TasteArchetype(
        val title: String,
        val coreTags: List<String>,
        val strength: Double
    )

    data class MemoryConsolidationReport(
        val totalEpisodes: Int,
        val totalTagNodes: Int,
        val totalSynapses: Int,
        val archetypes: List<TasteArchetype>,
        val shortTermMood: List<Pair<String, Double>>,
        val topLongTermTags: List<Pair<String, Double>>,
        val negativeTriggers: List<Pair<String, Double>>
    )

    /**
     * Extract canonical bilingual style tags from Pixiv/Danbooru sample works.
     */
    fun extractCanonicalTags(illusts: List<PixivIllust>, extraNote: String = ""): List<String> {
        val counts = linkedMapOf<String, Int>()
        for (illust in illusts) {
            for (tag in illust.tags) {
                val raw = tag.name.trim().lowercase(Locale.ROOT)
                val trans = tag.translatedName?.trim()?.lowercase(Locale.ROOT)
                val canonical = canonicalizeTag(raw) ?: trans?.let { canonicalizeTag(it) }
                if (canonical != null) {
                    counts[canonical] = (counts[canonical] ?: 0) + 1
                }
            }
        }
        if (extraNote.isNotBlank()) {
            extraNote.split(',', ' ', '，', '、', '/', '\n', '#')
                .map { it.trim().lowercase(Locale.ROOT) }
                .forEach { tok ->
                    canonicalizeTag(tok)?.let { c ->
                        counts[c] = (counts[c] ?: 0) + 2
                    }
                }
        }
        return counts.entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(12)
    }

    fun canonicalizeTag(rawInput: String): String? {
        val clean = rawInput.trim().lowercase(Locale.ROOT).replace(' ', '_')
        if (clean.length < 2 || clean in STOP_TAGS) return null
        if (clean.endsWith("users入り")) return null
        CANONICAL_STYLE_MAP[clean]?.let { return it }
        // Substring check for Japanese compound style tags
        for ((k, v) in CANONICAL_STYLE_MAP) {
            if (k.length >= 2 && clean.contains(k)) return v
        }
        // Keep clean Danbooru-style English tags as long-tail descriptors
        if (clean.length in 3..28 && clean.all { it in 'a'..'z' || it in '0'..'9' || it == '_' }) {
            return clean
        }
        return null
    }

    /**
     * Online learning step triggered immediately on KEEP / FOLLOW / PIN_SEED / SKIP / MUTE.
     */
    suspend fun recordInteraction(
        artistId: Long,
        artistName: String,
        action: ActionType,
        canonicalTags: List<String>
    ) = withContext(Dispatchers.IO) {
        val tags = canonicalTags.distinct().take(10)
        if (tags.isEmpty()) return@withContext
        val now = System.currentTimeMillis()

        dao.insertMemoryEpisode(
            MemoryEpisodeEntity(
                artistId = artistId,
                artistName = artistName,
                action = action.code,
                tagsCsv = tags.joinToString(","),
                createdAtMs = now
            )
        )
        dao.trimOldMemoryEpisodes()

        // 1. Dual-memory tag node update (Ebbinghaus decay + Online SGD)
        val updatedNodes = mutableListOf<MemoryTagNodeEntity>()
        val isPositive = action.reward > 0.0
        for (tag in tags) {
            val prev = dao.getMemoryTagNode(tag)
            val decayedShort = if (prev != null) {
                val dt = max(0L, now - prev.lastUpdatedMs).toDouble()
                prev.shortTermWeight * exp(-dt / SHORT_TERM_TAU_MS)
            } else 0.0

            val newShort = (decayedShort + action.reward).coerceIn(MIN_WEIGHT, MAX_WEIGHT)
            val prevLong = prev?.longTermWeight ?: 0.0
            // Online SGD with L2 regularization
            val lr = if (isPositive) 0.42 else 0.30
            val newLong = (prevLong * L2_DECAY + lr * action.reward).coerceIn(MIN_WEIGHT, MAX_WEIGHT)

            updatedNodes.add(
                MemoryTagNodeEntity(
                    tag = tag,
                    longTermWeight = newLong,
                    shortTermWeight = newShort,
                    positiveCount = (prev?.positiveCount ?: 0) + if (isPositive) 1 else 0,
                    negativeCount = (prev?.negativeCount ?: 0) + if (!isPositive) 1 else 0,
                    lastUpdatedMs = now
                )
            )
        }
        if (updatedNodes.isNotEmpty()) {
            dao.upsertMemoryTagNodes(updatedNodes)
        }

        // 2. Hebbian Synapse Learning ("tags liked together wire together")
        if (isPositive && tags.size >= 2) {
            val topForSynapse = tags.take(6)
            val synapseUpdates = mutableListOf<MemorySynapseEntity>()
            for (i in 0 until topForSynapse.size) {
                for (j in i + 1 until topForSynapse.size) {
                    val a = minOf(topForSynapse[i], topForSynapse[j])
                    val b = maxOf(topForSynapse[i], topForSynapse[j])
                    val prev = dao.getMemorySynapse(a, b)
                    val newStrength = ((prev?.strength ?: 0.0) * SYNAPSE_DECAY + 0.55 * action.reward)
                        .coerceIn(0.0, 12.0)
                    synapseUpdates.add(
                        MemorySynapseEntity(
                            tagA = a,
                            tagB = b,
                            strength = newStrength,
                            coCount = (prev?.coCount ?: 0) + 1,
                            lastUpdatedMs = now
                        )
                    )
                }
            }
            if (synapseUpdates.isNotEmpty()) {
                dao.upsertMemorySynapses(synapseUpdates)
            }
        }
    }

    /**
     * Load a fast in-memory snapshot of the Dual-Memory state for scoring a discovery batch.
     */
    suspend fun loadSnapshot(): MemorySnapshot = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val nodes = dao.getAllMemoryTagNodes()
        val synapsesRaw = dao.getTopMemorySynapses(200)
        val episodes = dao.getRecentMemoryEpisodes(200)

        val shortMap = HashMap<String, Double>(nodes.size)
        val longMap = HashMap<String, Double>(nodes.size)
        val effMap = HashMap<String, Double>(nodes.size)

        for (n in nodes) {
            val dt = max(0L, now - n.lastUpdatedMs).toDouble()
            val decayedShort = n.shortTermWeight * exp(-dt / SHORT_TERM_TAU_MS)
            shortMap[n.tag] = decayedShort
            longMap[n.tag] = n.longTermWeight
            // 40% Short-Term Working Memory + 60% Long-Term Semantic Memory
            effMap[n.tag] = 0.40 * decayedShort + 0.60 * n.longTermWeight
        }

        val synAdj = HashMap<String, MutableList<Pair<String, Double>>>()
        for (s in synapsesRaw) {
            if (s.strength >= 0.4) {
                synAdj.getOrPut(s.tagA) { mutableListOf() }.add(s.tagB to s.strength)
                synAdj.getOrPut(s.tagB) { mutableListOf() }.add(s.tagA to s.strength)
            }
        }

        MemorySnapshot(
            effectiveWeights = effMap,
            shortTermWeights = shortMap,
            longTermWeights = longMap,
            synapses = synAdj,
            totalEpisodes = episodes.size
        )
    }

    /**
     * Score an artist's canonical tags against the Dual-Memory Micro Model.
     * Uses cosine-like normalized dot product + Hebbian synapse pair synergy.
     */
    fun scoreCandidate(candidateTags: List<String>, snapshot: MemorySnapshot): MatchExplanation {
        if (snapshot.effectiveWeights.isEmpty() || candidateTags.isEmpty()) {
            return MatchExplanation(score = 0.50, matchPercent = 50, matchedTags = emptyList(), avoidedTags = emptyList())
        }
        val tagSet = candidateTags.distinct()
        var rawDot = 0.0
        val matched = mutableListOf<Pair<String, Double>>()
        val avoided = mutableListOf<Pair<String, Double>>()

        for (t in tagSet) {
            val w = snapshot.effectiveWeights[t] ?: 0.0
            if (w > 0.25) {
                rawDot += w
                matched.add(t to w)
            } else if (w < -0.25) {
                rawDot += w * 1.15
                avoided.add(t to w)
            }
        }

        // Hebbian Synergy Bonus: if two candidate tags have a strong learned synapse, boost score!
        var synergy = 0.0
        for (i in 0 until tagSet.size) {
            val neighbors = snapshot.synapses[tagSet[i]] ?: continue
            for (j in i + 1 until tagSet.size) {
                val pairStrength = neighbors.firstOrNull { it.first == tagSet[j] }?.second ?: 0.0
                if (pairStrength > 0.5) {
                    synergy += ln(1.0 + pairStrength) * 0.35
                }
            }
        }

        val norm = sqrt(tagSet.size.toDouble().coerceAtLeast(1.0)) * 2.2
        val logit = (rawDot + synergy) / norm
        // Logistic sigmoid maps (-inf, +inf) cleanly to (0.05, 0.98)
        val prob = (1.0 / (1.0 + exp(-logit))).coerceIn(0.05, 0.98)
        return MatchExplanation(
            score = prob,
            matchPercent = (prob * 100.0).toInt().coerceIn(5, 99),
            matchedTags = matched.sortedByDescending { it.second }.map { it.first }.take(3),
            avoidedTags = avoided.sortedBy { it.second }.map { it.first }.take(2)
        )
    }

    /**
     * Memory Consolidation: clusters Hebbian synapses into Taste Archetypes and detects fatigue/avoidance.
     */
    suspend fun consolidateMemory(): MemoryConsolidationReport = withContext(Dispatchers.IO) {
        val snap = loadSnapshot()
        val synapses = dao.getTopMemorySynapses(120).filter { it.strength >= 0.55 }

        // Connected-component clustering over positive tags with strong Hebbian links
        val positiveTags = snap.effectiveWeights.filterValues { it > 0.35 }.keys.toMutableSet()
        val adj = HashMap<String, MutableList<Pair<String, Double>>>()
        for (s in synapses) {
            if (s.tagA in positiveTags && s.tagB in positiveTags) {
                adj.getOrPut(s.tagA) { mutableListOf() }.add(s.tagB to s.strength)
                adj.getOrPut(s.tagB) { mutableListOf() }.add(s.tagA to s.strength)
            }
        }

        val visited = hashSetOf<String>()
        val archetypes = mutableListOf<TasteArchetype>()
        val orderedSeeds = positiveTags.sortedByDescending { snap.effectiveWeights[it] ?: 0.0 }

        for (seed in orderedSeeds) {
            if (!visited.add(seed)) continue
            val cluster = mutableListOf(seed)
            val queue = ArrayDeque<String>()
            queue.add(seed)
            while (queue.isNotEmpty() && cluster.size < 6) {
                val cur = queue.removeFirst()
                val neighbors = adj[cur].orEmpty().sortedByDescending { it.second }
                for ((nb, _) in neighbors) {
                    if (cluster.size < 6 && visited.add(nb)) {
                        cluster.add(nb)
                        queue.add(nb)
                    }
                }
            }
            val score = cluster.sumOf { snap.effectiveWeights[it] ?: 0.0 } / sqrt(cluster.size.toDouble())
            val title = cluster.take(2).joinToString(" × ") { localizeStyleLabel(it) }
            archetypes.add(
                TasteArchetype(
                    title = title,
                    coreTags = cluster.sortedByDescending { snap.effectiveWeights[it] ?: 0.0 },
                    strength = score
                )
            )
            if (archetypes.size >= 5) break
        }

        val shortMood = snap.shortTermWeights.entries
            .filter { it.value > 0.3 }
            .sortedByDescending { it.value }
            .take(6)
            .map { it.key to it.value }

        val longTop = snap.longTermWeights.entries
            .filter { it.value > 0.25 }
            .sortedByDescending { it.value }
            .take(8)
            .map { it.key to it.value }

        val negatives = snap.effectiveWeights.entries
            .filter { it.value < -0.35 }
            .sortedBy { it.value }
            .take(6)
            .map { it.key to it.value }

        MemoryConsolidationReport(
            totalEpisodes = snap.totalEpisodes,
            totalTagNodes = snap.effectiveWeights.size,
            totalSynapses = synapses.size,
            archetypes = archetypes.sortedByDescending { it.strength },
            shortTermMood = shortMood,
            topLongTermTags = longTop,
            negativeTriggers = negatives
        )
    }

    suspend fun clearAllMemory() = withContext(Dispatchers.IO) {
        dao.clearMemoryTagNodes()
        dao.clearMemorySynapses()
        dao.clearMemoryEpisodes()
    }

    fun localizeStyleLabel(tag: String): String = when (tag) {
        "painterly" -> "厚涂肌理"
        "watercolor" -> "透明水彩"
        "cel_shading" -> "赛璐璐"
        "flat_color" -> "平涂色块"
        "oil_painting" -> "油画质感"
        "backlighting" -> "逆光通透"
        "dramatic_lighting" -> "强光影氛围"
        "pastel_colors" -> "淡彩粉调"
        "neon_colors" -> "霓虹赛博"
        "cyberpunk" -> "赛博朋克"
        "retro_artstyle" -> "复古画风"
        "scenery" -> "精致场景"
        "gothic" -> "哥特暗黑"
        "fantasy" -> "奇幻史诗"
        "japanese_style" -> "和风雅韵"
        "chinese_style" -> "国风古韵"
        "dark_atmosphere" -> "深沉暗调"
        "ethereal" -> "空灵幻想"
        "transparent_glow" -> "空气透明感"
        "monochrome" -> "黑白单色"
        "comic" -> "漫画分镜"
        "sketch" -> "线稿草图"
        else -> tag
    }
}

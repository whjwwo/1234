package com.pixivradar.app.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupStylePoolItem(
    val userId: Long,
    val name: String,
    val account: String = "",
    val avatarUrl: String = "",
    val sampleImageUrl: String = "",
    val suggestedTag: String = "",
    val styleNote: String = "",
    val status: String = "KEEP",
    val isAiCreator: Boolean = false,
    val addedAtMs: Long = 0L,
    val styleTagsCsv: String = ""
)

@Serializable
data class BackupArtistStateItem(
    val userId: Long,
    val name: String = "",
    val avatarUrl: String = "",
    val muted: Boolean = false,
    val seenAtMs: Long = 0L,
    val permanentSkip: Boolean = false,
    val exposureCount: Int = 1
)

@Serializable
data class BackupImportedNaiTagItem(
    val normalizedTag: String,
    val rawText: String,
    val importedAtMs: Long = 0L
)

@Serializable
data class BackupSeedBanditItem(
    val seedUserId: Long,
    val alpha: Double = 1.5,
    val beta: Double = 1.0,
    val pulls: Int = 0,
    val lastPulledAtMs: Long = 0L,
    val lastPulledBatch: Long = 0L
)

@Serializable
data class BackupMemoryTagNodeItem(
    val tag: String,
    val longTermWeight: Double = 0.0,
    val shortTermWeight: Double = 0.0,
    val positiveCount: Int = 0,
    val negativeCount: Int = 0,
    val lastUpdatedMs: Long = 0L
)

@Serializable
data class BackupMemorySynapseItem(
    val tagA: String,
    val tagB: String,
    val strength: Double = 0.0,
    val coCount: Int = 0,
    val lastUpdatedMs: Long = 0L
)

@Serializable
data class BackupMemoryEpisodeItem(
    val artistId: Long,
    val artistName: String,
    val action: String,
    val tagsCsv: String,
    val createdAtMs: Long
)

@Serializable
data class PixivRadarBackupV1(
    val schemaVersion: Int = 1,
    val appVersion: String = "3.3.0",
    val exportedAtMs: Long = System.currentTimeMillis(),
    val stylePool: List<BackupStylePoolItem> = emptyList(),
    val artistStates: List<BackupArtistStateItem> = emptyList(),
    val importedNaiTags: List<BackupImportedNaiTagItem> = emptyList(),
    val seedBandits: List<BackupSeedBanditItem> = emptyList(),
    val memoryTagNodes: List<BackupMemoryTagNodeItem> = emptyList(),
    val memorySynapses: List<BackupMemorySynapseItem> = emptyList(),
    val memoryEpisodes: List<BackupMemoryEpisodeItem> = emptyList()
)

data class BackupSummary(
    val stylePoolCount: Int,
    val artistStateCount: Int,
    val importedNaiCount: Int,
    val memoryNodeCount: Int,
    val memorySynapseCount: Int,
    val memoryEpisodeCount: Int
) {
    fun formatText(prefix: String): String =
        "$prefix：画风池 $stylePoolCount 位 · 已看/屏蔽 $artistStateCount 条 · NAI黑名单 $importedNaiCount 个 · 记忆权重 $memoryNodeCount 节点 / $memorySynapseCount 突触"
}

class BackupManager(private val dao: RadarDao) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    suspend fun exportToJson(): Pair<String, BackupSummary> {
        val stylePool = dao.getAllStylePoolArtists()
        val states = dao.getAllArtistStates()
        val naiTags = dao.getAllImportedNaiTags()
        val bandits = dao.getAllSeedBandits()
        val memNodes = dao.getAllMemoryTagNodes()
        val memSynapses = dao.getAllMemorySynapses()
        val memEpisodes = dao.getRecentMemoryEpisodes(200)

        val payload = PixivRadarBackupV1(
            stylePool = stylePool.map {
                BackupStylePoolItem(
                    userId = it.userId,
                    name = it.name,
                    account = it.account,
                    avatarUrl = it.avatarUrl,
                    sampleImageUrl = it.sampleImageUrl,
                    suggestedTag = it.suggestedTag,
                    styleNote = it.styleNote,
                    status = it.status,
                    isAiCreator = it.isAiCreator,
                    addedAtMs = it.addedAtMs,
                    styleTagsCsv = it.styleTagsCsv
                )
            },
            artistStates = states.map {
                BackupArtistStateItem(
                    userId = it.userId,
                    name = it.name,
                    avatarUrl = it.avatarUrl,
                    muted = it.muted,
                    seenAtMs = it.seenAtMs,
                    permanentSkip = it.permanentSkip,
                    exposureCount = it.exposureCount
                )
            },
            importedNaiTags = naiTags.map {
                BackupImportedNaiTagItem(
                    normalizedTag = it.normalizedTag,
                    rawText = it.rawText,
                    importedAtMs = it.importedAtMs
                )
            },
            seedBandits = bandits.map {
                BackupSeedBanditItem(
                    seedUserId = it.seedUserId,
                    alpha = it.alpha,
                    beta = it.beta,
                    pulls = it.pulls,
                    lastPulledAtMs = it.lastPulledAtMs,
                    lastPulledBatch = it.lastPulledBatch
                )
            },
            memoryTagNodes = memNodes.map {
                BackupMemoryTagNodeItem(
                    tag = it.tag,
                    longTermWeight = it.longTermWeight,
                    shortTermWeight = it.shortTermWeight,
                    positiveCount = it.positiveCount,
                    negativeCount = it.negativeCount,
                    lastUpdatedMs = it.lastUpdatedMs
                )
            },
            memorySynapses = memSynapses.map {
                BackupMemorySynapseItem(
                    tagA = it.tagA,
                    tagB = it.tagB,
                    strength = it.strength,
                    coCount = it.coCount,
                    lastUpdatedMs = it.lastUpdatedMs
                )
            },
            memoryEpisodes = memEpisodes.map {
                BackupMemoryEpisodeItem(
                    artistId = it.artistId,
                    artistName = it.artistName,
                    action = it.action,
                    tagsCsv = it.tagsCsv,
                    createdAtMs = it.createdAtMs
                )
            }
        )

        val summary = BackupSummary(
            stylePoolCount = stylePool.size,
            artistStateCount = states.size,
            importedNaiCount = naiTags.size,
            memoryNodeCount = memNodes.size,
            memorySynapseCount = memSynapses.size,
            memoryEpisodeCount = memEpisodes.size
        )
        return json.encodeToString(payload) to summary
    }

    suspend fun importFromJson(rawJson: String): BackupSummary {
        val backup = json.decodeFromString(PixivRadarBackupV1.serializer(), rawJson)

        if (backup.stylePool.isNotEmpty()) {
            dao.upsertStylePoolBatch(
                backup.stylePool.map {
                    StylePoolArtistEntity(
                        userId = it.userId,
                        name = it.name,
                        account = it.account,
                        avatarUrl = it.avatarUrl,
                        sampleImageUrl = it.sampleImageUrl,
                        suggestedTag = it.suggestedTag,
                        styleNote = it.styleNote,
                        status = it.status,
                        isAiCreator = it.isAiCreator,
                        addedAtMs = it.addedAtMs,
                        styleTagsCsv = it.styleTagsCsv
                    )
                }
            )
        }
        if (backup.artistStates.isNotEmpty()) {
            dao.upsertStates(
                backup.artistStates.map {
                    ArtistStateEntity(
                        userId = it.userId,
                        name = it.name,
                        avatarUrl = it.avatarUrl,
                        muted = it.muted,
                        seenAtMs = it.seenAtMs,
                        permanentSkip = it.permanentSkip,
                        exposureCount = it.exposureCount
                    )
                }
            )
        }
        if (backup.importedNaiTags.isNotEmpty()) {
            dao.insertImportedNaiTags(
                backup.importedNaiTags.map {
                    ImportedNaiTagEntity(
                        normalizedTag = it.normalizedTag,
                        rawText = it.rawText,
                        importedAtMs = it.importedAtMs
                    )
                }
            )
        }
        if (backup.seedBandits.isNotEmpty()) {
            dao.upsertSeedBandits(
                backup.seedBandits.map {
                    SeedBanditEntity(
                        seedUserId = it.seedUserId,
                        alpha = it.alpha,
                        beta = it.beta,
                        pulls = it.pulls,
                        lastPulledAtMs = it.lastPulledAtMs,
                        lastPulledBatch = it.lastPulledBatch
                    )
                }
            )
        }
        if (backup.memoryTagNodes.isNotEmpty()) {
            dao.upsertMemoryTagNodes(
                backup.memoryTagNodes.map {
                    MemoryTagNodeEntity(
                        tag = it.tag,
                        longTermWeight = it.longTermWeight,
                        shortTermWeight = it.shortTermWeight,
                        positiveCount = it.positiveCount,
                        negativeCount = it.negativeCount,
                        lastUpdatedMs = it.lastUpdatedMs
                    )
                }
            )
        }
        if (backup.memorySynapses.isNotEmpty()) {
            dao.upsertMemorySynapses(
                backup.memorySynapses.map {
                    MemorySynapseEntity(
                        tagA = it.tagA,
                        tagB = it.tagB,
                        strength = it.strength,
                        coCount = it.coCount,
                        lastUpdatedMs = it.lastUpdatedMs
                    )
                }
            )
        }
        if (backup.memoryEpisodes.isNotEmpty()) {
            dao.clearMemoryEpisodes()
            dao.insertMemoryEpisodes(
                backup.memoryEpisodes.map {
                    MemoryEpisodeEntity(
                        artistId = it.artistId,
                        artistName = it.artistName,
                        action = it.action,
                        tagsCsv = it.tagsCsv,
                        createdAtMs = it.createdAtMs
                    )
                }
            )
            dao.trimOldMemoryEpisodes()
        }

        return BackupSummary(
            stylePoolCount = backup.stylePool.size,
            artistStateCount = backup.artistStates.size,
            importedNaiCount = backup.importedNaiTags.size,
            memoryNodeCount = backup.memoryTagNodes.size,
            memorySynapseCount = backup.memorySynapses.size,
            memoryEpisodeCount = backup.memoryEpisodes.size
        )
    }
}

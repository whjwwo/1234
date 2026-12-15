package com.pixivradar.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "followed_artists")
data class FollowedArtistEntity(
    @PrimaryKey val userId: Long,
    val name: String,
    val account: String,
    val avatarUrl: String,
    val syncedAtMs: Long
)

@Entity(tableName = "artist_states")
data class ArtistStateEntity(
    @PrimaryKey val userId: Long,
    val name: String,
    val avatarUrl: String,
    val muted: Boolean = false,
    val seenAtMs: Long = 0L,
    val permanentSkip: Boolean = false,
    val exposureCount: Int = 1
)

@Entity(tableName = "style_pool_artists")
data class StylePoolArtistEntity(
    @PrimaryKey val userId: Long,
    val name: String,
    val account: String,
    val avatarUrl: String,
    val sampleImageUrl: String,
    val suggestedTag: String = "",
    val styleNote: String = "",
    /** KEEP / MAYBE / ARCHIVE */
    val status: String = "KEEP",
    val isAiCreator: Boolean = false,
    val addedAtMs: Long,
    /** v3.0: Canonical style tags CSV powering the Neural Style Graph & Micro Memory Model */
    val styleTagsCsv: String = ""
)

@Entity(tableName = "seed_bandit_stats")
data class SeedBanditEntity(
    @PrimaryKey val seedUserId: Long,
    val alpha: Double = 1.5,
    val beta: Double = 1.0,
    val pulls: Int = 0,
    val lastPulledAtMs: Long = 0L,
    val lastPulledBatch: Long = 0L
)

@Entity(
    tableName = "seed_cursors",
    primaryKeys = ["seedUserId", "mode"]
)
data class SeedCursorEntity(
    val seedUserId: Long,
    val mode: String,
    val nextUrl: String? = null,
    val pageDepth: Int = 0,
    val exhausted: Boolean = false,
    val emptyStreak: Int = 0,
    val updatedAtMs: Long = 0L
)

@Entity(tableName = "hop_frontier")
data class HopFrontierEntity(
    @PrimaryKey val userId: Long,
    val name: String,
    val hopDepth: Int = 2,
    val score: Double = 1.0,
    val addedAtMs: Long = 0L
)

@Entity(tableName = "imported_nai_tags")
data class ImportedNaiTagEntity(
    @PrimaryKey val normalizedTag: String,
    val rawText: String,
    val importedAtMs: Long
)

/**
 * v3.0 On-Device Micro Memory Model: Dual-Memory style tag weights
 * (Short-Term Working Memory with Ebbinghaus decay + Long-Term Semantic Memory).
 */
@Entity(tableName = "memory_tag_nodes")
data class MemoryTagNodeEntity(
    @PrimaryKey val tag: String,
    val longTermWeight: Double = 0.0,
    val shortTermWeight: Double = 0.0,
    val positiveCount: Int = 0,
    val negativeCount: Int = 0,
    val lastUpdatedMs: Long = 0L
)

/**
 * v3.0 On-Device Micro Memory Model: Hebbian co-occurrence synapses between style tags.
 * Always stored with tagA < tagB.
 */
@Entity(
    tableName = "memory_synapses",
    primaryKeys = ["tagA", "tagB"]
)
data class MemorySynapseEntity(
    val tagA: String,
    val tagB: String,
    val strength: Double = 0.0,
    val coCount: Int = 0,
    val lastUpdatedMs: Long = 0L
)

/**
 * v3.0 On-Device Micro Memory Model: Episodic interaction log (sliding window).
 */
@Entity(tableName = "memory_episodes")
data class MemoryEpisodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val artistId: Long,
    val artistName: String,
    val action: String,
    val tagsCsv: String,
    val createdAtMs: Long
)

@Dao
interface RadarDao {
    // --- Followed ---
    @Query("SELECT * FROM followed_artists ORDER BY syncedAtMs DESC")
    fun observeFollowed(): Flow<List<FollowedArtistEntity>>

    @Query("SELECT * FROM followed_artists")
    suspend fun getAllFollowed(): List<FollowedArtistEntity>

    @Query("SELECT userId FROM followed_artists")
    suspend fun getFollowedIds(): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFollowed(items: List<FollowedArtistEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSingleFollowed(item: FollowedArtistEntity)

    @Query("DELETE FROM followed_artists WHERE userId = :userId")
    suspend fun deleteFollowed(userId: Long)

    @Query("DELETE FROM followed_artists")
    suspend fun clearFollowed()

    // --- Artist States (Seen / Muted / PermanentSkip) ---
    @Query("SELECT * FROM artist_states WHERE muted = 1 ORDER BY seenAtMs DESC")
    fun observeMuted(): Flow<List<ArtistStateEntity>>

    @Query("SELECT userId FROM artist_states WHERE muted = 1")
    suspend fun getMutedIds(): List<Long>

    @Query("SELECT userId FROM artist_states WHERE seenAtMs > 0 OR permanentSkip = 1")
    suspend fun getSeenIds(): List<Long>

    @Query("SELECT userId FROM artist_states WHERE permanentSkip = 1 OR seenAtMs >= :cutoffMs")
    suspend fun getActiveSeenIds(cutoffMs: Long): List<Long>

    @Query("SELECT COUNT(*) FROM artist_states WHERE seenAtMs > 0 OR permanentSkip = 1")
    fun observeSeenCount(): Flow<Int>

    @Query("SELECT * FROM artist_states WHERE userId = :userId LIMIT 1")
    suspend fun getArtistState(userId: Long): ArtistStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStates(items: List<ArtistStateEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertState(item: ArtistStateEntity)

    @Query("DELETE FROM artist_states WHERE userId = :userId")
    suspend fun deleteState(userId: Long)

    @Query(
        """
        INSERT INTO artist_states (userId, name, avatarUrl, muted, seenAtMs, permanentSkip, exposureCount)
        VALUES (:userId, :name, :avatarUrl, 0, :seenAtMs, :permanentSkip, 1)
        ON CONFLICT(userId) DO UPDATE SET
            name = CASE WHEN excluded.name != '' THEN excluded.name ELSE artist_states.name END,
            avatarUrl = CASE WHEN excluded.avatarUrl != '' THEN excluded.avatarUrl ELSE artist_states.avatarUrl END,
            seenAtMs = MAX(artist_states.seenAtMs, excluded.seenAtMs),
            permanentSkip = MAX(artist_states.permanentSkip, excluded.permanentSkip),
            exposureCount = artist_states.exposureCount + 1
        """
    )
    suspend fun recordSeenSafe(
        userId: Long,
        name: String,
        avatarUrl: String,
        seenAtMs: Long,
        permanentSkip: Boolean = false
    )

    @Query("UPDATE artist_states SET muted = 0 WHERE userId = :userId")
    suspend fun unmuteArtist(userId: Long)

    @Query("UPDATE artist_states SET muted = 0")
    suspend fun clearAllMuted()

    @Query("UPDATE artist_states SET seenAtMs = 0, permanentSkip = 0, exposureCount = 0 WHERE muted = 0")
    suspend fun clearSeenHistory()

    @Query("UPDATE artist_states SET seenAtMs = 0, permanentSkip = 0, exposureCount = 0 WHERE muted = 0")
    suspend fun clearSeenOnly()

    // --- Style Pool ---
    @Query("SELECT * FROM style_pool_artists ORDER BY addedAtMs DESC")
    fun observeStylePool(): Flow<List<StylePoolArtistEntity>>

    @Query("SELECT * FROM style_pool_artists WHERE status = 'KEEP' ORDER BY addedAtMs DESC")
    suspend fun getKeepStylePoolArtists(): List<StylePoolArtistEntity>

    @Query("SELECT * FROM style_pool_artists ORDER BY addedAtMs DESC")
    suspend fun getAllStylePoolArtists(): List<StylePoolArtistEntity>

    @Query("SELECT userId FROM style_pool_artists")
    suspend fun getStylePoolIds(): List<Long>

    @Query("SELECT suggestedTag FROM style_pool_artists WHERE suggestedTag != ''")
    suspend fun getStylePoolTags(): List<String>

    @Query("SELECT * FROM style_pool_artists WHERE userId = :userId LIMIT 1")
    suspend fun getStylePoolArtist(userId: Long): StylePoolArtistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStylePool(item: StylePoolArtistEntity)

    @Query("UPDATE style_pool_artists SET suggestedTag = :tag, styleNote = :note, status = :status WHERE userId = :userId")
    suspend fun updateStylePoolDetails(userId: Long, tag: String, note: String, status: String)

    @Query("UPDATE style_pool_artists SET styleTagsCsv = :tagsCsv WHERE userId = :userId")
    suspend fun updateStylePoolTagsCsv(userId: Long, tagsCsv: String)

    @Query("UPDATE style_pool_artists SET suggestedTag = :tag, styleNote = :note, status = :status WHERE userId = :userId")
    suspend fun updateStylePoolEntry(userId: Long, tag: String, note: String, status: String)

    @Query("UPDATE style_pool_artists SET suggestedTag = :tag WHERE userId = :userId")
    suspend fun updateStylePoolTag(userId: Long, tag: String)

    @Query("DELETE FROM style_pool_artists WHERE userId = :userId")
    suspend fun deleteStylePool(userId: Long)

    @Query("DELETE FROM style_pool_artists WHERE userId = :userId")
    suspend fun deleteFromStylePool(userId: Long)

    // --- Seed Bandit Stats ---
    @Query("SELECT * FROM seed_bandit_stats")
    suspend fun getAllSeedBandits(): List<SeedBanditEntity>

    @Query("SELECT * FROM seed_bandit_stats WHERE seedUserId = :seedUserId LIMIT 1")
    suspend fun getSeedBandit(seedUserId: Long): SeedBanditEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSeedBandits(items: List<SeedBanditEntity>)

    @Query("DELETE FROM seed_bandit_stats")
    suspend fun clearSeedBandits()

    // --- Seed Pagination Cursors ---
    @Query("SELECT * FROM seed_cursors WHERE mode = :mode")
    suspend fun getSeedCursorsByMode(mode: String): List<SeedCursorEntity>

    @Query("SELECT * FROM seed_cursors WHERE seedUserId = :seedUserId AND mode = :mode LIMIT 1")
    suspend fun getSeedCursor(seedUserId: Long, mode: String): SeedCursorEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSeedCursor(cursor: SeedCursorEntity)

    @Query("DELETE FROM seed_cursors")
    suspend fun clearSeedCursors()

    // --- Multi-Hop Frontier ---
    @Query("SELECT * FROM hop_frontier ORDER BY score DESC, addedAtMs DESC LIMIT :limit")
    suspend fun getTopHopFrontier(limit: Int = 60): List<HopFrontierEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHopFrontier(items: List<HopFrontierEntity>)

    @Query("DELETE FROM hop_frontier")
    suspend fun clearHopFrontier()

    // --- Imported NovelAI Tag Blacklist ---
    @Query("SELECT * FROM imported_nai_tags ORDER BY importedAtMs DESC")
    fun observeImportedNaiTags(): Flow<List<ImportedNaiTagEntity>>

    @Query("SELECT normalizedTag FROM imported_nai_tags")
    suspend fun getImportedNaiTagSet(): List<String>

    @Query("SELECT COUNT(*) FROM imported_nai_tags")
    fun observeImportedNaiTagCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertImportedNaiTags(items: List<ImportedNaiTagEntity>)

    @Query("DELETE FROM imported_nai_tags")
    suspend fun clearImportedNaiTags()

    // --- v3.0 Micro Memory Model ---
    @Query("SELECT * FROM memory_tag_nodes")
    suspend fun getAllMemoryTagNodes(): List<MemoryTagNodeEntity>

    @Query("SELECT * FROM memory_tag_nodes WHERE tag = :tag LIMIT 1")
    suspend fun getMemoryTagNode(tag: String): MemoryTagNodeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemoryTagNodes(items: List<MemoryTagNodeEntity>)

    @Query("SELECT * FROM memory_synapses ORDER BY strength DESC LIMIT :limit")
    suspend fun getTopMemorySynapses(limit: Int = 200): List<MemorySynapseEntity>

    @Query("SELECT * FROM memory_synapses WHERE tagA = :tagA AND tagB = :tagB LIMIT 1")
    suspend fun getMemorySynapse(tagA: String, tagB: String): MemorySynapseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemorySynapses(items: List<MemorySynapseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemoryEpisode(item: MemoryEpisodeEntity)

    @Query("SELECT * FROM memory_episodes ORDER BY createdAtMs DESC LIMIT :limit")
    suspend fun getRecentMemoryEpisodes(limit: Int = 50): List<MemoryEpisodeEntity>

    @Query("SELECT COUNT(*) FROM memory_episodes")
    fun observeMemoryEpisodeCount(): Flow<Int>

    @Query("DELETE FROM memory_episodes WHERE id NOT IN (SELECT id FROM memory_episodes ORDER BY createdAtMs DESC LIMIT 200)")
    suspend fun trimOldMemoryEpisodes()

    @Query("DELETE FROM memory_tag_nodes")
    suspend fun clearMemoryTagNodes()

    @Query("DELETE FROM memory_synapses")
    suspend fun clearMemorySynapses()

    @Query("DELETE FROM memory_episodes")
    suspend fun clearMemoryEpisodes()

    // --- v3.3 Full Backup & Restore Helpers ---
    @Query("SELECT * FROM artist_states")
    suspend fun getAllArtistStates(): List<ArtistStateEntity>

    @Query("SELECT * FROM imported_nai_tags")
    suspend fun getAllImportedNaiTags(): List<ImportedNaiTagEntity>

    @Query("SELECT * FROM memory_synapses")
    suspend fun getAllMemorySynapses(): List<MemorySynapseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStylePoolBatch(items: List<StylePoolArtistEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMemoryEpisodes(items: List<MemoryEpisodeEntity>)
}

@Database(
    entities = [
        FollowedArtistEntity::class,
        ArtistStateEntity::class,
        StylePoolArtistEntity::class,
        SeedBanditEntity::class,
        SeedCursorEntity::class,
        HopFrontierEntity::class,
        ImportedNaiTagEntity::class,
        MemoryTagNodeEntity::class,
        MemorySynapseEntity::class,
        MemoryEpisodeEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class RadarDatabase : RoomDatabase() {
    abstract fun radarDao(): RadarDao

    companion object {
        @Volatile
        private var INSTANCE: RadarDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `seed_bandit_stats` (
                        `seedUserId` INTEGER NOT NULL,
                        `alpha` REAL NOT NULL,
                        `beta` REAL NOT NULL,
                        `pulls` INTEGER NOT NULL,
                        `lastPulledAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`seedUserId`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `artist_states` ADD COLUMN `permanentSkip` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `artist_states` ADD COLUMN `exposureCount` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `seed_bandit_stats` ADD COLUMN `lastPulledBatch` INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `seed_cursors` (
                        `seedUserId` INTEGER NOT NULL,
                        `mode` TEXT NOT NULL,
                        `nextUrl` TEXT,
                        `pageDepth` INTEGER NOT NULL,
                        `exhausted` INTEGER NOT NULL,
                        `emptyStreak` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`seedUserId`, `mode`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hop_frontier` (
                        `userId` INTEGER NOT NULL,
                        `name` TEXT NOT NULL,
                        `hopDepth` INTEGER NOT NULL,
                        `score` REAL NOT NULL,
                        `addedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`userId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `imported_nai_tags` (
                        `normalizedTag` TEXT NOT NULL,
                        `rawText` TEXT NOT NULL,
                        `importedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`normalizedTag`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `style_pool_artists` ADD COLUMN `styleTagsCsv` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `memory_tag_nodes` (
                        `tag` TEXT NOT NULL,
                        `longTermWeight` REAL NOT NULL,
                        `shortTermWeight` REAL NOT NULL,
                        `positiveCount` INTEGER NOT NULL,
                        `negativeCount` INTEGER NOT NULL,
                        `lastUpdatedMs` INTEGER NOT NULL,
                        PRIMARY KEY(`tag`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `memory_synapses` (
                        `tagA` TEXT NOT NULL,
                        `tagB` TEXT NOT NULL,
                        `strength` REAL NOT NULL,
                        `coCount` INTEGER NOT NULL,
                        `lastUpdatedMs` INTEGER NOT NULL,
                        PRIMARY KEY(`tagA`, `tagB`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `memory_episodes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `artistId` INTEGER NOT NULL,
                        `artistName` TEXT NOT NULL,
                        `action` TEXT NOT NULL,
                        `tagsCsv` TEXT NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): RadarDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RadarDatabase::class.java,
                    "pixiv_radar.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

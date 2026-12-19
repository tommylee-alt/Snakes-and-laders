package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Query("SELECT * FROM guest_profile WHERE id = 1")
    fun observeGuestProfile(): Flow<GuestProfileEntity?>

    @Query("SELECT * FROM guest_profile WHERE id = 1")
    suspend fun getGuestProfile(): GuestProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGuestProfile(profile: GuestProfileEntity)

    @Query("SELECT * FROM local_matches ORDER BY playedAtMs DESC LIMIT 100")
    fun observeMatches(): Flow<List<LocalMatchEntity>>

    @Query("SELECT * FROM local_matches WHERE syncedToCloud = 0")
    suspend fun getUnsyncedMatches(): List<LocalMatchEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMatch(match: LocalMatchEntity)

    @Query("UPDATE local_matches SET syncedToCloud = 1 WHERE matchId = :matchId")
    suspend fun markMatchSynced(matchId: String)

    @Query("SELECT * FROM local_achievements")
    fun observeAchievements(): Flow<List<AchievementEntity>>

    @Query("SELECT * FROM local_achievements")
    suspend fun getAchievements(): List<AchievementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAchievements(items: List<AchievementEntity>)

    @Query("SELECT * FROM local_cosmetics")
    fun observeCosmetics(): Flow<List<CosmeticItemEntity>>

    @Query("SELECT * FROM local_cosmetics")
    suspend fun getCosmetics(): List<CosmeticItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCosmetics(items: List<CosmeticItemEntity>)

    @Query("SELECT * FROM local_missions")
    fun observeMissions(): Flow<List<MissionEntity>>

    @Query("SELECT * FROM local_missions")
    suspend fun getMissions(): List<MissionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMissions(items: List<MissionEntity>)

    @Query("SELECT * FROM saved_matches WHERE slotId = 'active_offline'")
    fun observeActiveMatch(): Flow<SavedMatchEntity?>

    @Query("SELECT * FROM saved_matches WHERE slotId = 'active_offline'")
    suspend fun getActiveMatch(): SavedMatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveActiveMatch(entity: SavedMatchEntity)

    @Query("DELETE FROM saved_matches WHERE slotId = 'active_offline'")
    suspend fun clearActiveMatch()

    @Query("SELECT COUNT(*) FROM claimed_rewards WHERE rewardKey = :rewardKey")
    suspend fun countClaimedReward(rewardKey: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertClaimedReward(entity: ClaimedRewardEntity): Long
}

@Database(
    entities = [
        GuestProfileEntity::class,
        LocalMatchEntity::class,
        AchievementEntity::class,
        CosmeticItemEntity::class,
        MissionEntity::class,
        SavedMatchEntity::class,
        ClaimedRewardEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * Explicit non-destructive migration from schema v1 -> v2 preserving all existing player
         * profiles, match history, achievements, cosmetics, and missions while introducing
         * coins, frames, trails, cosmetic rarity/cost, saved unfinished matches, and reward dedupe.
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE guest_profile ADD COLUMN coins INTEGER NOT NULL DEFAULT 100")
                db.execSQL("ALTER TABLE guest_profile ADD COLUMN selectedFrame TEXT NOT NULL DEFAULT 'frame_obsidian'")
                db.execSQL("ALTER TABLE guest_profile ADD COLUMN selectedTrail TEXT NOT NULL DEFAULT 'trail_gold'")
                db.execSQL("ALTER TABLE local_cosmetics ADD COLUMN rarity TEXT NOT NULL DEFAULT 'COMMON'")
                db.execSQL("ALTER TABLE local_cosmetics ADD COLUMN coinCost INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS saved_matches (
                        slotId TEXT NOT NULL PRIMARY KEY,
                        matchId TEXT NOT NULL,
                        gameMode TEXT NOT NULL,
                        boardSize INTEGER NOT NULL,
                        turnNumber INTEGER NOT NULL,
                        stateJson TEXT NOT NULL,
                        tournamentJson TEXT NOT NULL,
                        schemaVersion INTEGER NOT NULL,
                        updatedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS claimed_rewards (
                        rewardKey TEXT NOT NULL PRIMARY KEY,
                        rewardType TEXT NOT NULL,
                        xpAmount INTEGER NOT NULL,
                        coinsAmount INTEGER NOT NULL,
                        claimedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "snakes_ladders_local.db"
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
            }
        }
    }
}

package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "guest_profile")
data class GuestProfileEntity(
    @PrimaryKey val id: Int = 1,
    val username: String = "Guest Adventurer",
    val avatarId: String = "avatar_knight",
    val titleId: String = "title_wanderer",
    val experiencePoints: Int = 0,
    val playerLevel: Int = 1,
    val coins: Int = 100,
    val totalGames: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val currentWinStreak: Int = 0,
    val longestWinStreak: Int = 0,
    val totalDiceRolls: Int = 0,
    val sumDiceRolls: Int = 0,
    val bestComeback: Int = 0,
    val favoriteMode: String = "OFFLINE_AI",
    val selectedTheme: String = "CLASSIC_WOOD",
    val selectedPiece: String = "CROWN",
    val selectedDiceSkin: String = "IVORY_GOLD",
    val selectedVictoryAnim: String = "CONFETTI_BURST",
    val selectedFrame: String = "frame_obsidian",
    val selectedTrail: String = "trail_gold",
    val guestLinkedToUid: String = ""
)

@Entity(tableName = "local_matches")
data class LocalMatchEntity(
    @PrimaryKey val matchId: String,
    val gameMode: String,
    val boardSize: Int,
    val playersSummary: String,
    val result: String, // WIN, LOSS, DRAW
    val winnerName: String,
    val durationSeconds: Int,
    val turns: Int,
    val rewardsEarned: Int,
    val verifiedRanked: Boolean = false,
    val syncedToCloud: Boolean = false,
    val playedAtMs: Long
)

@Entity(tableName = "local_achievements")
data class AchievementEntity(
    @PrimaryKey val achievementId: String,
    val title: String,
    val description: String,
    val category: String,
    val progress: Int,
    val target: Int,
    val unlocked: Boolean,
    val unlockedAtMs: Long? = null
)

@Entity(tableName = "local_cosmetics")
data class CosmeticItemEntity(
    @PrimaryKey val itemId: String,
    val name: String,
    val itemType: String, // AVATAR, DICE_SKIN, BOARD_THEME, PIECE_SKIN, VICTORY_ANIM, TITLE, PROFILE_FRAME, MOVEMENT_TRAIL, SOUND_THEME
    val unlockLevel: Int,
    val unlocked: Boolean,
    val selected: Boolean,
    val rarity: String = "COMMON", // COMMON, RARE, EPIC, LEGENDARY
    val coinCost: Int = 0
)

@Entity(tableName = "local_missions")
data class MissionEntity(
    @PrimaryKey val missionId: String,
    val title: String,
    val description: String,
    val isWeekly: Boolean,
    val progress: Int,
    val target: Int,
    val xpReward: Int,
    val claimed: Boolean,
    val periodKey: String
)

/**
 * Persistent snapshot of the current unfinished local/offline/pass-and-play match.
 * Allows seamless recovery after app close, reboot, or Android process termination.
 */
@Entity(tableName = "saved_matches")
data class SavedMatchEntity(
    @PrimaryKey val slotId: String = "active_offline",
    val matchId: String,
    val gameMode: String,
    val boardSize: Int,
    val turnNumber: Int,
    val stateJson: String,
    val tournamentJson: String,
    val schemaVersion: Int = 2,
    val updatedAtMs: Long
)

/**
 * Persistent deduplication ledger preventing duplicate XP, coins, or mission claims
 * across crashes, retries, or match restorations.
 */
@Entity(tableName = "claimed_rewards")
data class ClaimedRewardEntity(
    @PrimaryKey val rewardKey: String,
    val rewardType: String, // MATCH_COMPLETION, MISSION_CLAIM
    val xpAmount: Int,
    val coinsAmount: Int,
    val claimedAtMs: Long
)

package com.example.data.local

import com.example.game.engine.GameMatchState
import com.example.game.engine.GameMode
import com.example.game.engine.PlayerState
import com.example.ui.viewmodel.TournamentState
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class LocalProgressRepository(private val dao: AppDao) {

    val guestProfile: Flow<GuestProfileEntity?> = dao.observeGuestProfile()
    val matchHistory: Flow<List<LocalMatchEntity>> = dao.observeMatches()
    val achievements: Flow<List<AchievementEntity>> = dao.observeAchievements()
    val cosmetics: Flow<List<CosmeticItemEntity>> = dao.observeCosmetics()
    val missions: Flow<List<MissionEntity>> = dao.observeMissions()
    val activeSavedMatch: Flow<SavedMatchEntity?> = dao.observeActiveMatch()

    fun currentDailyKey(nowMs: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))

    fun currentWeeklyKey(nowMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            timeInMillis = nowMs
        }
        return "${cal.get(Calendar.YEAR)}-W${cal.get(Calendar.WEEK_OF_YEAR).toString().padStart(2, '0')}"
    }

    suspend fun ensureSeeded() {
        if (dao.getGuestProfile() == null) {
            dao.upsertGuestProfile(GuestProfileEntity())
        }
        val existingAch = dao.getAchievements()
        val defaultAch = defaultAchievements()
        if (existingAch.isEmpty()) {
            dao.upsertAchievements(defaultAch)
        } else {
            val ids = existingAch.map { it.achievementId }.toSet()
            val missing = defaultAch.filter { it.achievementId !in ids }
            if (missing.isNotEmpty()) dao.upsertAchievements(missing)
        }

        val existingCosmetics = dao.getCosmetics()
        val defaults = defaultCosmetics()
        if (existingCosmetics.isEmpty()) {
            dao.upsertCosmetics(defaults)
        } else {
            val existingIds = existingCosmetics.map { it.itemId }.toSet()
            val missing = defaults.filter { it.itemId !in existingIds }
            if (missing.isNotEmpty()) {
                dao.upsertCosmetics(missing)
            }
        }

        val todayKey = currentDailyKey()
        val weekKey = currentWeeklyKey()
        val existingMissions = dao.getMissions()
        val updatedDaily = if (existingMissions.none { !it.isWeekly && it.periodKey == todayKey }) {
            defaultDailyMissions(todayKey)
        } else emptyList()
        val updatedWeekly = if (existingMissions.none { it.isWeekly && it.periodKey == weekKey }) {
            defaultWeeklyMissions(weekKey)
        } else emptyList()
        if (updatedDaily.isNotEmpty() || updatedWeekly.isNotEmpty()) {
            dao.upsertMissions(updatedDaily + updatedWeekly)
        }
    }

    suspend fun saveActiveMatch(state: GameMatchState, tournamentState: TournamentState) {
        if (state.isFinished || state.isOnlineMatch) return
        val entity = SavedMatchEntity(
            slotId = "active_offline",
            matchId = state.matchId,
            gameMode = state.config.gameMode.name,
            boardSize = state.board.boardSize.totalTiles,
            turnNumber = state.turnNumber,
            stateJson = MatchSnapshotSerializer.encodeMatch(state),
            tournamentJson = MatchSnapshotSerializer.encodeTournament(tournamentState),
            schemaVersion = 2,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.saveActiveMatch(entity)
    }

    suspend fun loadActiveMatch(): Pair<GameMatchState, TournamentState>? {
        val saved = dao.getActiveMatch() ?: return null
        val match = MatchSnapshotSerializer.decodeMatch(saved.stateJson) ?: return null
        if (match.isFinished) {
            dao.clearActiveMatch()
            return null
        }
        val tournament = MatchSnapshotSerializer.decodeTournament(saved.tournamentJson)
        return match to tournament
    }

    suspend fun clearActiveMatch() {
        dao.clearActiveMatch()
    }

    suspend fun updateGuestCustomization(
        username: String? = null,
        avatarId: String? = null,
        titleId: String? = null,
        themeId: String? = null,
        pieceId: String? = null,
        diceSkinId: String? = null,
        victoryAnimId: String? = null,
        frameId: String? = null,
        trailId: String? = null
    ) {
        ensureSeeded()
        val cur = dao.getGuestProfile() ?: GuestProfileEntity()
        dao.upsertGuestProfile(
            cur.copy(
                username = username?.take(30)?.ifBlank { cur.username } ?: cur.username,
                avatarId = avatarId ?: cur.avatarId,
                titleId = titleId ?: cur.titleId,
                selectedTheme = themeId ?: cur.selectedTheme,
                selectedPiece = pieceId ?: cur.selectedPiece,
                selectedDiceSkin = diceSkinId ?: cur.selectedDiceSkin,
                selectedVictoryAnim = victoryAnimId ?: cur.selectedVictoryAnim,
                selectedFrame = frameId ?: cur.selectedFrame,
                selectedTrail = trailId ?: cur.selectedTrail
            )
        )
        val items = dao.getCosmetics().map { item ->
            when {
                avatarId != null && item.itemType == "AVATAR" -> item.copy(selected = item.itemId == avatarId)
                titleId != null && item.itemType == "TITLE" -> item.copy(selected = item.itemId == titleId)
                themeId != null && item.itemType == "BOARD_THEME" -> item.copy(selected = item.itemId == themeId)
                pieceId != null && item.itemType == "PIECE_SKIN" -> item.copy(selected = item.itemId == pieceId)
                diceSkinId != null && item.itemType == "DICE_SKIN" -> item.copy(selected = item.itemId == diceSkinId)
                victoryAnimId != null && item.itemType == "VICTORY_ANIM" -> item.copy(selected = item.itemId == victoryAnimId)
                frameId != null && item.itemType == "PROFILE_FRAME" -> item.copy(selected = item.itemId == frameId)
                trailId != null && item.itemType == "MOVEMENT_TRAIL" -> item.copy(selected = item.itemId == trailId)
                else -> item
            }
        }
        dao.upsertCosmetics(items)
    }

    /**
     * Unlocks a cosmetic strictly using gameplay-earned coins (no real-money purchases or loot boxes).
     */
    suspend fun unlockCosmeticWithCoins(itemId: String): Result<Int> {
        ensureSeeded()
        val items = dao.getCosmetics()
        val target = items.firstOrNull { it.itemId == itemId }
            ?: return Result.failure(IllegalArgumentException("Cosmetic not found."))
        if (target.unlocked) return Result.success(0)
        val cur = dao.getGuestProfile() ?: GuestProfileEntity()
        val cost = target.coinCost.coerceAtLeast(0)
        if (cost <= 0 || cur.coins < cost) {
            return Result.failure(IllegalStateException("Need $cost coins (earned by playing matches & quests)."))
        }
        dao.upsertGuestProfile(cur.copy(coins = cur.coins - cost))
        dao.upsertCosmetics(items.map { if (it.itemId == itemId) it.copy(unlocked = true) else it })
        return Result.success(cost)
    }

    suspend fun recordMatchCompletion(
        matchState: GameMatchState,
        primaryHumanId: String,
        tournamentWon: Boolean = false
    ): LocalMatchEntity? {
        ensureSeeded()
        // Transactional deduplication: never double-award XP/coins/stats if match completes or recovers twice
        val rewardKey = "match:${matchState.matchId}"
        val inserted = dao.insertClaimedReward(
            ClaimedRewardEntity(
                rewardKey = rewardKey,
                rewardType = "MATCH_COMPLETION",
                xpAmount = 0,
                coinsAmount = 0,
                claimedAtMs = System.currentTimeMillis()
            )
        )
        if (inserted == -1L) {
            dao.clearActiveMatch()
            return null
        }

        val cur = dao.getGuestProfile() ?: GuestProfileEntity()
        val primaryPlayer: PlayerState = matchState.players.firstOrNull { it.id == primaryHumanId }
            ?: matchState.players.first()
        val winner = matchState.players.firstOrNull { it.id == matchState.winnerId }
        val isWin = if (matchState.config.gameMode == GameMode.TEAM) {
            matchState.winningTeamIndex == primaryPlayer.teamIndex
        } else {
            matchState.winnerId == primaryPlayer.id
        }

        val modeMult = matchState.config.gameMode.rewardMultiplier
        val durationSec = ((System.currentTimeMillis() - matchState.startedAtMs) / 1000L).toInt().coerceAtLeast(5)
        val baseXp = (if (isWin) 90 else 35) + primaryPlayer.xpEarned.coerceAtMost(250)
        val xpGained = (baseXp * modeMult).toInt().coerceIn(25, 450)
        val coinsGained = ((if (isWin) 65 else 25) + primaryPlayer.laddersClimbed * 4 + primaryPlayer.rewardsCollected * 6).coerceIn(20, 220)
        val newXp = cur.experiencePoints + xpGained
        val newLevel = (1 + newXp / 250).coerceAtLeast(1)
        val newStreak = if (isWin) cur.currentWinStreak + 1 else 0
        val maxTile = matchState.board.boardSize.totalTiles
        val comebackSpan = if (isWin) (maxTile - primaryPlayer.lowestDip).coerceAtLeast(0) else 0

        val updatedProfile = cur.copy(
            experiencePoints = newXp,
            playerLevel = newLevel,
            coins = cur.coins + coinsGained,
            totalGames = cur.totalGames + 1,
            wins = cur.wins + if (isWin) 1 else 0,
            losses = cur.losses + if (!isWin) 1 else 0,
            currentWinStreak = newStreak,
            longestWinStreak = maxOf(cur.longestWinStreak, newStreak),
            totalDiceRolls = cur.totalDiceRolls + primaryPlayer.rollsCount,
            sumDiceRolls = cur.sumDiceRolls + primaryPlayer.rollSum,
            bestComeback = maxOf(cur.bestComeback, comebackSpan),
            favoriteMode = matchState.config.gameMode.name
        )
        dao.upsertGuestProfile(updatedProfile)

        // Unlock level-gated cosmetics automatically
        val cosmetics = dao.getCosmetics().map { item ->
            if (!item.unlocked && newLevel >= item.unlockLevel) item.copy(unlocked = true) else item
        }
        dao.upsertCosmetics(cosmetics)

        // Update achievements
        val achList = dao.getAchievements().map { ach ->
            var prog = ach.progress
            when (ach.achievementId) {
                "first_victory" -> if (isWin) prog = 1
                "snake_survivor" -> prog += primaryPlayer.trapsTriggered
                "lucky_player" -> prog += primaryPlayer.laddersClimbed
                "treasure_hunter" -> prog += primaryPlayer.rewardsCollected.coerceAtLeast(if (primaryPlayer.xpEarned >= 25) 1 else 0)
                "comeback_king" -> if (isWin && comebackSpan >= 35) prog = 1
                "untouchable" -> if (isWin && primaryPlayer.trapsTriggered == 0) prog = 1
                "speed_champion" -> if (isWin && matchState.turnNumber <= 22) prog = 1
                "trap_master" -> prog += primaryPlayer.trapsBlocked
                "tournament_champion" -> if (tournamentWon) prog = 1
                "social_player" -> if (matchState.isOnlineMatch || matchState.players.count { it.isHuman } >= 2) prog += 1
                "power_tactician" -> prog += primaryPlayer.powerUpsUsed
                "extended_explorer" -> if (maxTile >= 150) prog += 1
                "daily_challenger" -> if (matchState.config.gameMode == GameMode.DAILY_CHALLENGE) prog += 1
            }
            val nowUnlocked = ach.unlocked || prog >= ach.target
            ach.copy(
                progress = prog.coerceAtMost(ach.target),
                unlocked = nowUnlocked,
                unlockedAtMs = if (nowUnlocked && ach.unlockedAtMs == null) System.currentTimeMillis() else ach.unlockedAtMs
            )
        }
        dao.upsertAchievements(achList)

        // Update daily/weekly missions
        val missions = dao.getMissions().map { m ->
            val delta = when (m.missionId) {
                "daily_play" -> 1
                "daily_win" -> if (isWin) 1 else 0
                "daily_ladders" -> primaryPlayer.laddersClimbed
                "daily_powerups" -> primaryPlayer.powerUpsUsed
                "weekly_matches" -> 1
                "weekly_traps_blocked" -> primaryPlayer.trapsBlocked
                "weekly_big_board" -> if (maxTile >= 150) 1 else 0
                "weekly_multiplayer" -> if (matchState.isOnlineMatch || matchState.isPassAndPlay) 1 else 0
                else -> 0
            }
            m.copy(progress = (m.progress + delta).coerceAtMost(m.target))
        }
        dao.upsertMissions(missions)

        val record = LocalMatchEntity(
            matchId = matchState.matchId,
            gameMode = matchState.config.gameMode.name,
            boardSize = matchState.board.boardSize.totalTiles,
            playersSummary = matchState.players.joinToString(" vs ") { it.name }.take(190),
            result = if (isWin) "WIN" else "LOSS",
            winnerName = winner?.name ?: "Unknown",
            durationSeconds = durationSec,
            turns = matchState.turnNumber,
            rewardsEarned = xpGained,
            verifiedRanked = matchState.isOnlineMatch,
            syncedToCloud = false,
            playedAtMs = System.currentTimeMillis()
        )
        dao.insertMatch(record)
        dao.clearActiveMatch()
        return record
    }

    suspend fun claimMissionReward(missionId: String): Pair<Int, Int> {
        val missions = dao.getMissions()
        val target = missions.firstOrNull { it.missionId == missionId } ?: return 0 to 0
        if (target.claimed || target.progress < target.target) return 0 to 0
        val claimKey = "mission:${target.missionId}:${target.periodKey}"
        val coinsBonus = if (target.isWeekly) 120 else 45
        val inserted = dao.insertClaimedReward(
            ClaimedRewardEntity(
                rewardKey = claimKey,
                rewardType = "MISSION_CLAIM",
                xpAmount = target.xpReward,
                coinsAmount = coinsBonus,
                claimedAtMs = System.currentTimeMillis()
            )
        )
        if (inserted == -1L) return 0 to 0

        val updatedMissions = missions.map {
            if (it.missionId == missionId) it.copy(claimed = true) else it
        }
        dao.upsertMissions(updatedMissions)
        val cur = dao.getGuestProfile() ?: GuestProfileEntity()
        val nextXp = cur.experiencePoints + target.xpReward
        dao.upsertGuestProfile(
            cur.copy(
                experiencePoints = nextXp,
                coins = cur.coins + coinsBonus,
                playerLevel = (1 + nextXp / 250).coerceAtLeast(1)
            )
        )
        return target.xpReward to coinsBonus
    }

    suspend fun getUnsyncedMatches(): List<LocalMatchEntity> = dao.getUnsyncedMatches()
    suspend fun markMatchSynced(matchId: String) = dao.markMatchSynced(matchId)
    suspend fun getCurrentGuestProfile(): GuestProfileEntity = dao.getGuestProfile() ?: GuestProfileEntity()
    suspend fun markGuestLinked(uid: String) {
        val cur = dao.getGuestProfile() ?: return
        dao.upsertGuestProfile(cur.copy(guestLinkedToUid = uid))
    }

    private fun defaultAchievements() = listOf(
        AchievementEntity("first_victory", "First Victory", "Win your first Snakes & Ladders match.", "Milestones", 0, 1, false),
        AchievementEntity("snake_survivor", "Snake Survivor", "Survive 10 snakes or traps across matches.", "Resilience", 0, 10, false),
        AchievementEntity("lucky_player", "Lucky Player", "Climb 15 magic ladders.", "Mastery", 0, 15, false),
        AchievementEntity("treasure_hunter", "Treasure Hunter", "Collect 25 reward tiles.", "Exploration", 0, 25, false),
        AchievementEntity("comeback_king", "Comeback King", "Win after recovering from a 35+ tile deficit.", "Milestones", 0, 1, false),
        AchievementEntity("untouchable", "Untouchable", "Win a match without triggering any traps.", "Mastery", 0, 1, false),
        AchievementEntity("speed_champion", "Speed Champion", "Win a match in 22 turns or fewer.", "Mastery", 0, 1, false),
        AchievementEntity("trap_master", "Trap Master", "Block or counter 10 traps with shields or immunity.", "Resilience", 0, 10, false),
        AchievementEntity("tournament_champion", "Tournament Champion", "Win a multi-round Championship series.", "Milestones", 0, 1, false),
        AchievementEntity("social_player", "Social Player", "Complete 3 multiplayer matches.", "Social", 0, 3, false),
        AchievementEntity("power_tactician", "Power Tactician", "Use 15 tactical power-ups in matches.", "Mastery", 0, 15, false),
        AchievementEntity("extended_explorer", "Grand Explorer", "Complete 3 matches on 150–300 tile boards.", "Exploration", 0, 3, false),
        AchievementEntity("daily_challenger", "Daily Contender", "Finish 3 Daily Challenge matches.", "Milestones", 0, 3, false)
    )

    private fun defaultCosmetics() = listOf(
        CosmeticItemEntity("avatar_knight", "Royal Knight", "AVATAR", 1, true, true, "COMMON", 0),
        CosmeticItemEntity("avatar_dragon", "Emerald Dragon", "AVATAR", 2, false, false, "RARE", 150),
        CosmeticItemEntity("avatar_phoenix", "Solar Phoenix", "AVATAR", 4, false, false, "EPIC", 300),
        CosmeticItemEntity("avatar_wizard", "Arcane Sage", "AVATAR", 6, false, false, "LEGENDARY", 500),
        CosmeticItemEntity("CROWN", "Crown Token", "PIECE_SKIN", 1, true, true, "COMMON", 0),
        CosmeticItemEntity("DRAGON", "Dragon Crest", "PIECE_SKIN", 2, false, false, "RARE", 160),
        CosmeticItemEntity("STAR", "Starlight Gem", "PIECE_SKIN", 3, false, false, "EPIC", 260),
        CosmeticItemEntity("SHIELD", "Guardian Emblem", "PIECE_SKIN", 5, false, false, "LEGENDARY", 420),
        CosmeticItemEntity("IVORY_GOLD", "Ivory & Gold", "DICE_SKIN", 1, true, true, "COMMON", 0),
        CosmeticItemEntity("NEON_CYAN", "Neon Prism", "DICE_SKIN", 3, false, false, "RARE", 180),
        CosmeticItemEntity("OBSIDIAN_RUBY", "Obsidian Ruby", "DICE_SKIN", 5, false, false, "LEGENDARY", 450),
        CosmeticItemEntity("CLASSIC_WOOD", "Classic Wood", "BOARD_THEME", 1, true, true, "COMMON", 0),
        CosmeticItemEntity("JUNGLE", "Enchanted Forest", "BOARD_THEME", 1, true, false, "COMMON", 0),
        CosmeticItemEntity("FANTASY_KINGDOM", "Royal Palace", "BOARD_THEME", 1, true, false, "RARE", 0),
        CosmeticItemEntity("TREASURE_ISLAND", "Ancient Temple", "BOARD_THEME", 1, true, false, "RARE", 0),
        CosmeticItemEntity("NEON_ARCADE", "Neon Cyber Arena", "BOARD_THEME", 1, true, false, "EPIC", 0),
        CosmeticItemEntity("ELEMENTAL_WORLDS", "Cosmic Galaxy", "BOARD_THEME", 1, true, false, "EPIC", 0),
        CosmeticItemEntity("VOLCANIC_KINGDOM", "Volcanic Kingdom", "BOARD_THEME", 1, true, false, "LEGENDARY", 0),
        CosmeticItemEntity("FROZEN_REALM", "Frozen Realm", "BOARD_THEME", 1, true, false, "LEGENDARY", 0),
        CosmeticItemEntity("CONFETTI_BURST", "Confetti Burst", "VICTORY_ANIM", 1, true, true, "COMMON", 0),
        CosmeticItemEntity("FIREWORKS_ROYAL", "Royal Fireworks", "VICTORY_ANIM", 3, false, false, "EPIC", 280),
        CosmeticItemEntity("title_wanderer", "Board Wanderer", "TITLE", 1, true, true, "COMMON", 0),
        CosmeticItemEntity("title_strategist", "Trap Tactician", "TITLE", 3, false, false, "RARE", 160),
        CosmeticItemEntity("title_grandmaster", "Grandmaster", "TITLE", 6, false, false, "LEGENDARY", 480),
        CosmeticItemEntity("frame_obsidian", "Obsidian Rim", "PROFILE_FRAME", 1, true, true, "COMMON", 0),
        CosmeticItemEntity("frame_brass", "Gilded Brass", "PROFILE_FRAME", 2, false, false, "RARE", 140),
        CosmeticItemEntity("frame_emerald", "Emerald Sovereign", "PROFILE_FRAME", 4, false, false, "EPIC", 290),
        CosmeticItemEntity("trail_gold", "Golden Spark", "MOVEMENT_TRAIL", 1, true, true, "COMMON", 0),
        CosmeticItemEntity("trail_cyan", "Neon Pulse", "MOVEMENT_TRAIL", 3, false, false, "RARE", 175),
        CosmeticItemEntity("trail_ember", "Dragon Ember", "MOVEMENT_TRAIL", 5, false, false, "LEGENDARY", 390)
    )

    private fun defaultDailyMissions(dayKey: String) = listOf(
        MissionEntity("daily_play", "Daily Explorer", "Complete 2 matches today.", false, 0, 2, 60, false, dayKey),
        MissionEntity("daily_win", "Daily Triumph", "Win 1 match in any mode.", false, 0, 1, 90, false, dayKey),
        MissionEntity("daily_ladders", "Sky Climber", "Climb 4 ladders today.", false, 0, 4, 70, false, dayKey),
        MissionEntity("daily_powerups", "Tactician", "Use 3 power-ups today.", false, 0, 3, 65, false, dayKey)
    )

    private fun defaultWeeklyMissions(weekKey: String) = listOf(
        MissionEntity("weekly_matches", "Weekly Challenger", "Complete 8 matches this week.", true, 0, 8, 220, false, weekKey),
        MissionEntity("weekly_traps_blocked", "Iron Defense", "Block 5 traps with Shields or Immunity.", true, 0, 5, 180, false, weekKey),
        MissionEntity("weekly_big_board", "Epic Journey", "Finish 2 matches on 150+ tile boards.", true, 0, 2, 240, false, weekKey),
        MissionEntity("weekly_multiplayer", "Table Champion", "Play 3 Pass & Play or Online matches.", true, 0, 3, 210, false, weekKey)
    )
}

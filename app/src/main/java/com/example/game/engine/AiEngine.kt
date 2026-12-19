package com.example.game.engine

import kotlin.random.Random

data class AiDecision(
    val powerUp: PowerUpType? = null,
    val targetPlayerIndex: Int? = null,
    val targetTile: Int? = null
)

/**
 * Fair, personality-driven AI engine.
 *
 * STRICT FAIRNESS INVARIANT:
 * When Hidden Mystery Board is enabled, the AI ONLY inspects tiles already revealed
 * to players (`state.revealedBoardTiles + ai.revealedHiddenTiles`). It never peeks at
 * hidden snakes, hidden ladders, or hidden traps, and never alters dice results or rules.
 */
object AiEngine {

    fun decidePowerUpBeforeRoll(state: GameMatchState, aiIndex: Int, rng: Random = Random): AiDecision {
        val ai = state.players[aiIndex]
        val difficulty = ai.aiDifficulty ?: AiDifficulty.NORMAL
        val personality = ai.aiPersonality ?: AiPersonality.BALANCED
        val maxTile = state.board.boardSize.totalTiles

        val usable = ai.inventory.entries
            .filter { (type, count) ->
                count > 0 &&
                    (ai.cooldowns[type] ?: 0) <= 0 &&
                    (ai.usesRemaining[type] ?: 0) > 0
            }
            .map { it.key }

        if (usable.isEmpty()) return AiDecision()

        val visibleTiles = if (state.config.hiddenBoard) {
            state.revealedBoardTiles + ai.revealedHiddenTiles
        } else {
            null // null = all non-hidden features visible to all players
        }

        val unknownAhead = if (visibleTiles != null) {
            (1..6).count { offset ->
                val t = ai.position + offset
                t < maxTile && t !in visibleTiles
            }
        } else 0

        val visibleDanger1to6 = countVisibleTrapsInRange(state, ai.position, 1..6, visibleTiles)
        val visibleDanger7to12 = countVisibleTrapsInRange(state, ai.position, 7..12, visibleTiles)
        val visibleLadder1to6 = countVisibleLaddersInRange(state, ai.position, 1..6, visibleTiles)
        val visibleLadder7to12 = countVisibleLaddersInRange(state, ai.position, 7..12, visibleTiles)
        val leaderIndex = findLeadingOpponentIndex(state, aiIndex)
        val leader = leaderIndex?.let { state.players[it] }
        val lowHpInSurvival = state.config.gameMode == GameMode.SURVIVAL && ai.hp <= 1
        val leadGapOverLeader = if (leader != null) ai.position - leader.position else 0
        val comfortLeadThreshold = (maxTile * 0.14f).toInt().coerceAtLeast(12)
        val hasBigLead = leader != null && leadGapOverLeader >= comfortLeadThreshold
        val opponentIsAhead = leader != null && leader.position >= ai.position

        // Unpredictable personality occasionally takes a quirky valid move (never attacks a trailing player)
        if (personality == AiPersonality.UNPREDICTABLE && !hasBigLead && rng.nextFloat() < 0.20f) {
            val pick = usable.filterNot {
                !opponentIsAhead && (it == PowerUpType.FREEZE_OPPONENT || it == PowerUpType.TRAP_PLACEMENT)
            }.randomOrNull(rng)
            if (pick != null) {
                val targetIdx = if (pick.needsTargetPlayer) leaderIndex else null
                val targetTile = if (pick == PowerUpType.TELEPORT) {
                    chooseBestVisibleTeleportTile(state, ai.position, visibleTiles)
                } else if (pick == PowerUpType.TRAP_PLACEMENT && leader != null) {
                    chooseBestTrapPlacementTile(state, leader.position)
                } else null
                if (!pick.needsTargetPlayer || targetIdx != null) {
                    if (!pick.needsTargetTile || targetTile != null) {
                        return AiDecision(pick, targetIdx, targetTile)
                    }
                }
            }
        }

        return when (difficulty) {
            AiDifficulty.EASY -> {
                // Friendly pacing: often plays plain fair dice rolls like a casual player
                val threshold = when {
                    hasBigLead -> 0.08f
                    personality == AiPersonality.CAUTIOUS -> 0.28f
                    personality == AiPersonality.AGGRESSIVE -> 0.24f
                    else -> 0.20f
                }
                if (rng.nextFloat() > threshold) return AiDecision()
                val preferred = when (personality) {
                    AiPersonality.CAUTIOUS -> listOf(PowerUpType.SHIELD, PowerUpType.RESCUE_ROPE, PowerUpType.TRAP_SCANNER)
                    AiPersonality.AGGRESSIVE -> buildList {
                        add(PowerUpType.DOUBLE_DICE)
                        add(PowerUpType.LUCKY_REROLL)
                        if (opponentIsAhead && !hasBigLead) add(PowerUpType.FREEZE_OPPONENT)
                    }
                    else -> listOf(PowerUpType.SHIELD, PowerUpType.DOUBLE_DICE, PowerUpType.LUCKY_REROLL)
                }
                val picked = usable.filter { it in preferred }.randomOrNull(rng) ?: return AiDecision()
                val target = if (picked == PowerUpType.FREEZE_OPPONENT) leaderIndex else null
                if (picked.needsTargetPlayer && target == null) return AiDecision()
                AiDecision(powerUp = picked, targetPlayerIndex = target)
            }

            AiDifficulty.NORMAL -> {
                // Survival HP protection first
                if (lowHpInSurvival && ai.shields == 0 && ai.immunityTurns == 0) {
                    if (PowerUpType.IMMUNITY in usable) return AiDecision(PowerUpType.IMMUNITY)
                    if (PowerUpType.SHIELD in usable) return AiDecision(PowerUpType.SHIELD)
                    if (PowerUpType.RESCUE_ROPE in usable) return AiDecision(PowerUpType.RESCUE_ROPE)
                }

                // Ease off offensive/snowball items when already comfortably ahead
                if (hasBigLead && rng.nextFloat() < 0.72f) return AiDecision()
                // Human-like pacing: don't trigger a power-up on every single eligible turn
                if (rng.nextFloat() < 0.38f) return AiDecision()

                // Personality-weighted defense
                val defendNeeded = when (personality) {
                    AiPersonality.CAUTIOUS -> visibleDanger1to6 >= 1 || unknownAhead >= 4
                    else -> visibleDanger1to6 >= 2
                }
                if (defendNeeded && ai.shields == 0 && ai.immunityTurns == 0 && PowerUpType.SHIELD in usable) {
                    return AiDecision(PowerUpType.SHIELD)
                }

                // Leader disruption only when opponent is meaningfully ahead late in the game
                val freezeTrigger = if (personality == AiPersonality.AGGRESSIVE) maxTile * 0.60 else maxTile * 0.74
                if (opponentIsAhead && leader != null && leader.position > ai.position + 14 &&
                    leader.position > freezeTrigger && leader.frozenTurns == 0 && leader.immunityTurns == 0 &&
                    PowerUpType.FREEZE_OPPONENT in usable && rng.nextFloat() < 0.55f
                ) {
                    return AiDecision(PowerUpType.FREEZE_OPPONENT, targetPlayerIndex = leaderIndex)
                }

                // Scanner when fog-of-war hides most upcoming tiles
                if (!hasBigLead && state.config.hiddenBoard && unknownAhead >= 4 && PowerUpType.TRAP_SCANNER in usable &&
                    (personality == AiPersonality.CAUTIOUS || rng.nextFloat() < 0.45f)
                ) {
                    return AiDecision(PowerUpType.TRAP_SCANNER)
                }

                if (!hasBigLead && ai.position < maxTile - 16 && PowerUpType.DOUBLE_DICE in usable &&
                    visibleDanger1to6 <= 1 && rng.nextFloat() < 0.65f
                ) {
                    return AiDecision(PowerUpType.DOUBLE_DICE)
                }
                AiDecision()
            }

            AiDifficulty.HARD -> {
                // 1. Critical Survival preservation
                if (lowHpInSurvival && ai.shields == 0 && ai.immunityTurns == 0) {
                    if (PowerUpType.IMMUNITY in usable) return AiDecision(PowerUpType.IMMUNITY)
                    if (PowerUpType.COUNTERATTACK in usable && !ai.counterattackActive) return AiDecision(PowerUpType.COUNTERATTACK)
                    if (PowerUpType.SHIELD in usable) return AiDecision(PowerUpType.SHIELD)
                }

                // Restrain snowballing when already far ahead of all opponents
                if (hasBigLead) return AiDecision()

                // 2. Leader shutdown only when an opponent is actually ahead and nearing finish
                val threatDistance = if (personality == AiPersonality.AGGRESSIVE) 12 else 9
                if (opponentIsAhead && leader != null && leader.position >= maxTile - threatDistance && rng.nextFloat() < 0.72f) {
                    if (PowerUpType.FREEZE_OPPONENT in usable && leader.frozenTurns == 0 && leader.immunityTurns == 0) {
                        return AiDecision(PowerUpType.FREEZE_OPPONENT, targetPlayerIndex = leaderIndex)
                    }
                    if (PowerUpType.TRAP_PLACEMENT in usable) {
                        val trapTarget = chooseBestTrapPlacementTile(state, leader.position)
                        if (trapTarget != null) {
                            return AiDecision(PowerUpType.TRAP_PLACEMENT, targetTile = trapTarget)
                        }
                    }
                }

                // Slight human-like hesitation so Hard feels sharp rather than robotic
                if (rng.nextFloat() < 0.24f) return AiDecision()

                // 3. Gather missing intel fairly using Trap Scanner before jumping blind
                if (state.config.hiddenBoard && PowerUpType.TRAP_SCANNER in usable && unknownAhead >= 4 &&
                    (personality == AiPersonality.CAUTIOUS || ai.position < maxTile - 10)
                ) {
                    return AiDecision(PowerUpType.TRAP_SCANNER)
                }

                // 4. Strategic Teleport strictly evaluating visible tiles
                if (PowerUpType.TELEPORT in usable && ai.position < maxTile - 12 && rng.nextFloat() < 0.70f) {
                    val bestTile = chooseBestVisibleTeleportTile(state, ai.position, visibleTiles)
                    if (bestTile != null) {
                        return AiDecision(PowerUpType.TELEPORT, targetTile = bestTile)
                    }
                }

                // 5. High-value protection against visible threats
                val shieldThreshold = if (personality == AiPersonality.CAUTIOUS) 1 else 2
                if (visibleDanger1to6 >= shieldThreshold && ai.immunityTurns == 0 && ai.shields == 0) {
                    if (PowerUpType.IMMUNITY in usable) return AiDecision(PowerUpType.IMMUNITY)
                    if (PowerUpType.COUNTERATTACK in usable && !ai.counterattackActive && personality == AiPersonality.AGGRESSIVE) {
                        return AiDecision(PowerUpType.COUNTERATTACK)
                    }
                    if (PowerUpType.SHIELD in usable) return AiDecision(PowerUpType.SHIELD)
                    if (PowerUpType.COUNTERATTACK in usable && !ai.counterattackActive) {
                        return AiDecision(PowerUpType.COUNTERATTACK)
                    }
                }

                // 6. Measured Double Dice when visible 7..12 looks rewarding
                if (PowerUpType.DOUBLE_DICE in usable && ai.position < maxTile - 16 &&
                    (visibleLadder7to12 > visibleLadder1to6 || (visibleDanger7to12 == 0 && personality != AiPersonality.CAUTIOUS))
                ) {
                    return AiDecision(PowerUpType.DOUBLE_DICE)
                }

                // 7. Lucky Reroll near finish or to leap over visible near traps
                val closeDanger = countVisibleTrapsInRange(state, ai.position, 1..3, visibleTiles)
                if (PowerUpType.LUCKY_REROLL in usable && (closeDanger >= 2 || maxTile - ai.position in 4..6)) {
                    return AiDecision(PowerUpType.LUCKY_REROLL)
                }

                AiDecision()
            }
        }
    }

    private fun countVisibleTrapsInRange(
        state: GameMatchState,
        pos: Int,
        range: IntRange,
        visibleTiles: Set<Int>?
    ): Int {
        val maxTile = state.board.boardSize.totalTiles
        val snakeHeads = state.board.snakes.map { it.head }.toSet()
        return range.count { offset ->
            val t = pos + offset
            if (t > maxTile) return@count false
            if (visibleTiles != null && t !in visibleTiles) return@count false
            val spec = state.board.specials[t]
            val visibleSpecialTrap = spec?.trapType != null && (visibleTiles != null || !spec.hidden)
            t in snakeHeads || visibleSpecialTrap
        }
    }

    private fun countVisibleLaddersInRange(
        state: GameMatchState,
        pos: Int,
        range: IntRange,
        visibleTiles: Set<Int>?
    ): Int {
        val maxTile = state.board.boardSize.totalTiles
        val ladderBottoms = state.board.ladders.map { it.bottom }.toSet()
        return range.count { offset ->
            val t = pos + offset
            if (t > maxTile) return@count false
            if (visibleTiles != null && t !in visibleTiles) return@count false
            t in ladderBottoms || state.board.specials[t]?.rewardType != null
        }
    }

    private fun findLeadingOpponentIndex(state: GameMatchState, selfIndex: Int): Int? {
        val self = state.players[selfIndex]
        return state.players.indices
            .filter { idx ->
                idx != selfIndex &&
                    (state.config.gameMode != GameMode.TEAM || state.players[idx].teamIndex != self.teamIndex)
            }
            .maxByOrNull { state.players[it].position }
    }

    private fun chooseBestVisibleTeleportTile(
        state: GameMatchState,
        currentPos: Int,
        visibleTiles: Set<Int>?
    ): Int? {
        val maxTile = state.board.boardSize.totalTiles
        val snakeHeads = state.board.snakes.map { it.head }.toSet()
        val ladderMap = state.board.ladders.associateBy { it.bottom }

        return (4..9)
            .map { currentPos + it }
            .filter { tile ->
                if (tile >= maxTile) return@filter false
                val isKnown = visibleTiles == null || tile in visibleTiles
                if (!isKnown) return@filter true // Unknown tile is legally eligible without peeking
                val spec = state.board.specials[tile]
                val knownTrap = tile in snakeHeads || (spec?.trapType != null && (visibleTiles != null || !spec.hidden))
                !knownTrap
            }
            .maxByOrNull { tile ->
                val isKnown = visibleTiles == null || tile in visibleTiles
                if (!isKnown) {
                    tile // Score solely by distance — never peek at hidden ladder/reward
                } else {
                    val ladderBoost = ladderMap[tile]?.let { it.top - tile } ?: 0
                    val rewardBoost = if (state.board.specials[tile]?.rewardType != null) 6 else 0
                    tile + ladderBoost + rewardBoost
                }
            }
    }

    private fun chooseBestTrapPlacementTile(state: GameMatchState, targetPos: Int): Int? {
        val maxTile = state.board.boardSize.totalTiles
        val visibleOccupied = if (state.config.hiddenBoard) {
            state.revealedBoardTiles
        } else {
            state.board.snakes.map { it.head }.toSet() +
                state.board.ladders.map { it.bottom }.toSet() +
                state.board.specials.keys
        }
        return (2..5)
            .map { targetPos + it }
            .firstOrNull { it < maxTile && it !in visibleOccupied }
    }
}

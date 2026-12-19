package com.example.game.engine

import kotlin.math.max
import kotlin.random.Random

object GameEngine {

    fun isRulesVersionCompatible(localVersion: Int = RULES_VERSION, remoteVersion: Int): Boolean =
        localVersion == remoteVersion

    fun createMatch(
        matchId: String,
        config: MatchConfig,
        playerSpecs: List<PlayerSpec>,
        isOnlineMatch: Boolean = false,
        isPassAndPlay: Boolean = false
    ): GameMatchState {
        val board = BoardGenerator.generateBoard(config)
        val rng = Random(config.seed)
        val allPowerUps = PowerUpType.entries

        val players = playerSpecs.mapIndexed { index, spec ->
            val initialPowerUps = mutableMapOf<PowerUpType, Int>()
            repeat(config.startingPowerUps.coerceIn(0, 5)) {
                val p = allPowerUps[rng.nextInt(allPowerUps.size)]
                initialPowerUps[p] = (initialPowerUps[p] ?: 0) + 1
            }
            val uses = PowerUpType.entries.associateWith { it.maxUsesPerMatch }
            PlayerState(
                id = spec.id,
                name = spec.name,
                isHuman = spec.isHuman,
                aiDifficulty = spec.aiDifficulty,
                aiPersonality = spec.aiPersonality,
                teamIndex = spec.teamIndex,
                colorIndex = index,
                pieceId = spec.pieceId,
                diceSkinId = spec.diceSkinId,
                position = 1,
                previousPosition = 1,
                hp = 3,
                maxHp = 3,
                shields = if (config.gameMode == GameMode.TEAM) 1 else 0,
                inventory = initialPowerUps,
                usesRemaining = uses
            )
        }

        return GameMatchState(
            matchId = matchId,
            config = config,
            board = board,
            players = players,
            currentTurnIndex = 0,
            turnNumber = 1,
            eventLog = listOf("Match started on ${config.boardSize.label} (${config.gameMode.displayName})!"),
            isOnlineMatch = isOnlineMatch,
            isPassAndPlay = isPassAndPlay
        )
    }

    fun rollDice(
        diceType: DiceType,
        doubleDiceActive: Boolean,
        luckyRerollActive: Boolean,
        curseTurns: Int,
        rng: Random = Random
    ): List<Int> {
        fun singleRoll(): Int {
            val base = when (diceType) {
                DiceType.STANDARD -> rng.nextInt(1, 7)
                DiceType.LUCKY -> listOf(2, 3, 4, 4, 5, 5, 6, 6).random(rng)
                DiceType.RISK -> listOf(0, 1, 2, 5, 6, 8).random(rng)
                DiceType.DOUBLE -> rng.nextInt(1, 7)
                DiceType.MYSTERY -> rng.nextInt(1, 7)
                DiceType.CURSED -> {
                    val r = rng.nextInt(1, 7)
                    if (rng.nextFloat() < 0.2f) (r + 3) else r
                }
            }
            return if (luckyRerollActive) max(4, base) else base
        }

        val count = if (doubleDiceActive || diceType == DiceType.DOUBLE) 2 else 1
        val raw = List(count) { singleRoll() }
        return if (curseTurns > 0) {
            raw.mapIndexed { i, v -> if (i == 0) (v - 1).coerceAtLeast(1) else v }
        } else {
            raw
        }
    }

    fun activatePowerUp(
        state: GameMatchState,
        playerIndex: Int,
        powerUp: PowerUpType,
        targetPlayerIndex: Int? = null,
        targetTile: Int? = null
    ): Pair<GameMatchState, String> {
        if (state.isFinished || playerIndex != state.currentTurnIndex) {
            return state to "Cannot use power-up right now."
        }
        val players = state.players.toMutableList()
        var player = players[playerIndex]
        val available = player.inventory[powerUp] ?: 0
        val cooldown = player.cooldowns[powerUp] ?: 0
        val usesLeft = player.usesRemaining[powerUp] ?: 0

        if (available <= 0 || cooldown > 0 || usesLeft <= 0) {
            return state to "${powerUp.displayName} is not ready."
        }

        val updatedInv = player.inventory.toMutableMap().apply {
            val nextCount = available - 1
            if (nextCount <= 0) remove(powerUp) else put(powerUp, nextCount)
        }
        val updatedCd = player.cooldowns.toMutableMap().apply { put(powerUp, powerUp.cooldownTurns) }
        val updatedUses = player.usesRemaining.toMutableMap().apply { put(powerUp, usesLeft - 1) }

        player = player.copy(
            inventory = updatedInv,
            cooldowns = updatedCd,
            usesRemaining = updatedUses,
            powerUpsUsed = player.powerUpsUsed + 1
        )

        var newBoard = state.board
        val maxTile = state.board.boardSize.totalTiles
        var notice: String

        when (powerUp) {
            PowerUpType.SHIELD -> {
                player = player.copy(shields = player.shields + 1)
                notice = "${player.name} activated Shield (+1 protection)!"
            }
            PowerUpType.RESCUE_ROPE -> {
                // Converts into an extra shield-like trap mitigator or grants +3 emergency climb
                player = player.copy(shields = player.shields + 1)
                notice = "${player.name} readied Rescue Rope!"
            }
            PowerUpType.DOUBLE_DICE -> {
                player = player.copy(doubleDiceActive = true)
                notice = "${player.name} activated Double Dice for this roll!"
            }
            PowerUpType.LUCKY_ESCAPE -> {
                player = player.copy(shields = player.shields + 1, position = (player.position + 1).coerceAtMost(maxTile - 1))
                notice = "${player.name} used Lucky Escape (+1 tile & trap protection)!"
            }
            PowerUpType.TELEPORT -> {
                val dest = (targetTile ?: (player.position + 6)).coerceIn(player.position + 1, maxTile - 1)
                player = player.copy(previousPosition = player.position, position = dest)
                notice = "${player.name} teleported to tile $dest!"
            }
            PowerUpType.FREEZE_OPPONENT -> {
                val targetIdx = targetPlayerIndex ?: players.indices.filter { it != playerIndex }.maxByOrNull { players[it].position }
                if (targetIdx != null && targetIdx != playerIndex) {
                    val target = players[targetIdx]
                    if (target.immunityTurns > 0) {
                        notice = "${target.name}'s Immunity blocked Freeze!"
                    } else {
                        players[targetIdx] = target.copy(frozenTurns = target.frozenTurns + 1)
                        notice = "${player.name} froze ${target.name} for 1 turn!"
                    }
                } else {
                    notice = "No opponent available to freeze."
                }
            }
            PowerUpType.TRAP_SCANNER -> {
                val range = (player.position + 1)..(player.position + 12).coerceAtMost(maxTile)
                val snakeTiles = state.board.snakes.filter { it.head in range }.flatMap { listOf(it.head, it.tail) }
                val ladderTiles = state.board.ladders.filter { it.bottom in range }.flatMap { listOf(it.bottom, it.top) }
                val specialTiles = range.filter { state.board.specials[it] != null }
                val revealed = (snakeTiles + ladderTiles + specialTiles).toSet()
                player = player.copy(revealedHiddenTiles = player.revealedHiddenTiles + revealed)
                val updatedState = state.copy(
                    board = newBoard,
                    players = players.also { it[playerIndex] = player },
                    revealedBoardTiles = state.revealedBoardTiles + revealed,
                    eventLog = (listOf("${player.name} scanned ahead (${revealed.size} tiles revealed)!") + state.eventLog).take(30)
                )
                return updatedState to "${player.name} scanned ahead (${revealed.size} tiles revealed)!"
            }
            PowerUpType.TRAP_PLACEMENT -> {
                val placeTile = (targetTile ?: (player.position + 4)).coerceIn(2, maxTile - 1)
                val updatedSpecials = state.board.specials.toMutableMap()
                if (updatedSpecials[placeTile] == null) {
                    updatedSpecials[placeTile] = SpecialTile(placeTile, trapType = TrapType.BEAR_TRAP, hidden = true)
                    newBoard = state.board.copy(specials = updatedSpecials)
                    notice = "${player.name} set a hidden Bear Trap on tile $placeTile!"
                } else {
                    notice = "Tile $placeTile already has a feature."
                }
            }
            PowerUpType.COUNTERATTACK -> {
                player = player.copy(counterattackActive = true)
                notice = "${player.name} armed Counterattack!"
            }
            PowerUpType.IMMUNITY -> {
                player = player.copy(immunityTurns = player.immunityTurns + 2)
                notice = "${player.name} gained 2 turns of full Immunity!"
            }
            PowerUpType.LUCKY_REROLL -> {
                player = player.copy(luckyRerollActive = true)
                notice = "${player.name} activated Lucky Reroll (guaranteed 4+)!"
            }
        }

        players[playerIndex] = player
        val updatedState = state.copy(
            board = newBoard,
            players = players,
            eventLog = (listOf(notice) + state.eventLog).take(30)
        )
        return updatedState to notice
    }

    fun executeTurn(
        state: GameMatchState,
        diceValues: List<Int>,
        rng: Random = Random
    ): GameMatchState {
        if (state.isFinished) return state

        val players = state.players.toMutableList()
        val idx = state.currentTurnIndex
        var player = players[idx]
        val maxTile = state.board.boardSize.totalTiles

        // Handle Frozen Skip
        if (player.frozenTurns > 0) {
            val decremented = tickCooldowns(player).copy(frozenTurns = player.frozenTurns - 1)
            players[idx] = decremented
            val msg = "${player.name} is frozen and skips this turn!"
            val nextIdx = (idx + 1) % players.size
            val event = TurnEvent(
                playerId = player.id,
                playerName = player.name,
                diceValues = listOf(0),
                totalRoll = 0,
                stepPath = listOf(player.position),
                fromTile = player.position,
                landedTile = player.position,
                toTile = player.position,
                effectHeadline = "Frozen!",
                effectDetail = msg,
                isNegativeEffect = true,
                soundCue = SoundCue.FROZEN_SKIP
            )
            return state.copy(
                players = players,
                currentTurnIndex = nextIdx,
                turnNumber = state.turnNumber + 1,
                lastTurnEvent = event,
                eventLog = (listOf(msg) + state.eventLog).take(30)
            )
        }

        val totalRoll = diceValues.sum()
        val startPos = player.position
        var stepPos = startPos
        val path = mutableListOf(startPos)

        // Exact finish / bounce calculation
        var overshootBounced = false
        val rawTarget = startPos + totalRoll
        if (rawTarget <= maxTile) {
            for (t in (startPos + 1)..rawTarget) path.add(t)
            stepPos = rawTarget
        } else {
            if (state.config.exactFinish) {
                if (state.config.gameMode == GameMode.CHAOS) {
                    // Bounce back from finish
                    for (t in (startPos + 1)..maxTile) path.add(t)
                    val overflow = rawTarget - maxTile
                    val bounced = (maxTile - overflow).coerceAtLeast(1)
                    for (t in (maxTile - 1) downTo bounced) path.add(t)
                    stepPos = bounced
                    overshootBounced = true
                } else {
                    // Exact finish: stay put
                    stepPos = startPos
                    overshootBounced = true
                }
            } else {
                for (t in (startPos + 1)..maxTile) path.add(t)
                stepPos = maxTile
            }
        }

        player = tickCooldowns(player).copy(
            previousPosition = startPos,
            position = stepPos,
            doubleDiceActive = false,
            luckyRerollActive = false,
            rollsCount = player.rollsCount + diceValues.size,
            rollSum = player.rollSum + totalRoll,
            curseTurns = (player.curseTurns - 1).coerceAtLeast(0),
            immunityTurns = (player.immunityTurns - 1).coerceAtLeast(0)
        )

        var effectHeadline = "Moved to tile $stepPos"
        var effectDetail = "${player.name} rolled ${diceValues.joinToString(" + ")}."
        var isPositive = false
        var isNegative = false
        var bonusRoll = (totalRoll == 6 || (diceValues.size == 2 && diceValues[0] == diceValues[1])) &&
            stepPos < maxTile && state.config.gameMode != GameMode.SPEED_RACE

        // Check Mystery Dice bonus effect
        if (state.config.diceType == DiceType.MYSTERY && rng.nextFloat() < 0.25f) {
            player = player.copy(shields = player.shields + 1)
            effectDetail += " Mystery Dice granted +1 Shield!"
        }

        // Resolve Ladder, Snake, or Special Tile
        val landedTile = stepPos
        var updatedRevealed = state.revealedBoardTiles
        var newlyRevealedTile: Int? = null
        var revealHeadline: String? = null
        var revealKind: String? = null
        var isBigTrap = false
        var soundCue = if (overshootBounced) SoundCue.OVERSHOOT_BOUNCE else SoundCue.NORMAL_MOVE

        val finalBoard = state.board
        val ladder = state.board.ladders.firstOrNull { it.bottom == stepPos }
        val snake = state.board.snakes.firstOrNull { it.head == stepPos }
        val special = state.board.specials[stepPos]

        if (ladder != null) {
            val wasHidden = state.config.hiddenBoard && ladder.bottom !in updatedRevealed
            updatedRevealed = updatedRevealed + ladder.bottom + ladder.top
            if (wasHidden) newlyRevealedTile = ladder.bottom
            revealHeadline = "MAGIC LADDER!"
            revealKind = "LADDER"
            stepPos = ladder.top
            path.add(stepPos)
            player = player.copy(
                position = stepPos,
                laddersClimbed = player.laddersClimbed + 1,
                xpEarned = player.xpEarned + 20
            )
            effectHeadline = "Magic Ladder!"
            effectDetail = "${player.name} climbed from ${ladder.bottom} up to $stepPos!"
            isPositive = true
            soundCue = SoundCue.LADDER_CLIMB
        } else if (snake != null) {
            val wasHidden = state.config.hiddenBoard && snake.head !in updatedRevealed
            updatedRevealed = updatedRevealed + snake.head + snake.tail
            if (wasHidden) newlyRevealedTile = snake.head
            revealHeadline = "SNAKE TRAP!"
            revealKind = "SNAKE"
            isBigTrap = true
            val blocked = tryBlockTrap(player, players, idx, snake.head - snake.tail)
            if (blocked.wasBlocked) {
                player = blocked.updatedPlayer
                if (blocked.reflectedTargetIndex != null && blocked.reflectedPlayer != null) {
                    players[blocked.reflectedTargetIndex] = blocked.reflectedPlayer
                }
                effectHeadline = blocked.headline
                effectDetail = blocked.detail
                isPositive = true
                isBigTrap = false
                soundCue = blocked.soundCue
            } else {
                stepPos = snake.tail
                path.add(stepPos)
                player = applyTrapDamage(state.config, player, stepPos).copy(
                    snakesEncountered = player.snakesEncountered + 1
                )
                effectHeadline = "Snake Bite!"
                effectDetail = "${player.name} slid from ${snake.head} down to $stepPos!"
                isNegative = true
                soundCue = SoundCue.SNAKE_SLIDE
            }
        } else if (special != null) {
            val wasHidden = (state.config.hiddenBoard || special.hidden) && landedTile !in updatedRevealed
            updatedRevealed = updatedRevealed + landedTile
            if (wasHidden) newlyRevealedTile = landedTile

            if (special.trapType != null) {
                revealHeadline = "${special.trapType.label.uppercase()}!"
                revealKind = "TRAP"
                val blocked = tryBlockTrap(player, players, idx, 6)
                if (blocked.wasBlocked) {
                    player = blocked.updatedPlayer
                    if (blocked.reflectedTargetIndex != null && blocked.reflectedPlayer != null) {
                        players[blocked.reflectedTargetIndex] = blocked.reflectedPlayer
                    }
                    effectHeadline = blocked.headline
                    effectDetail = blocked.detail
                    isPositive = true
                    soundCue = blocked.soundCue
                } else {
                    val trapOutcome = applyNegativeTrap(state, player, players, idx, special.trapType, rng)
                    player = trapOutcome.player
                    stepPos = player.position
                    if (stepPos != path.last()) path.add(stepPos)
                    effectHeadline = special.trapType.label
                    effectDetail = trapOutcome.detail
                    isNegative = true
                    isBigTrap = true
                    soundCue = trapCueFor(special.trapType)
                }
            } else if (special.rewardType != null) {
                revealHeadline = "${special.rewardType.label.uppercase()}!"
                revealKind = "REWARD"
                val rewardOutcome = applyPositiveReward(state, player, special.rewardType, rng)
                player = rewardOutcome.player.copy(rewardsCollected = player.rewardsCollected + 1)
                stepPos = player.position
                if (stepPos != path.last()) path.add(stepPos)
                if (rewardOutcome.bonusRoll) bonusRoll = true
                effectHeadline = special.rewardType.label
                effectDetail = rewardOutcome.detail
                isPositive = true
                soundCue = rewardCueFor(special.rewardType)
            } else if (special.specialType != null) {
                revealHeadline = "${special.specialType.label.uppercase()}!"
                revealKind = "SPECIAL"
                val specOutcome = applySpecialTile(state, player, players, idx, special.specialType, rng)
                player = specOutcome.player
                stepPos = player.position
                if (stepPos != path.last()) path.add(stepPos)
                specOutcome.otherUpdatedPlayerIndex?.let { otherIdx ->
                    specOutcome.otherUpdatedPlayer?.let { players[otherIdx] = it }
                }
                if (special.specialType == SpecialTileType.TRAP_SCANNER) {
                    val scanRange = (landedTile + 1)..(landedTile + 15).coerceAtMost(maxTile)
                    updatedRevealed = updatedRevealed +
                        state.board.snakes.filter { it.head in scanRange }.flatMap { listOf(it.head, it.tail) } +
                        scanRange.filter { state.board.specials[it] != null }
                }
                effectHeadline = special.specialType.label
                effectDetail = specOutcome.detail
                isPositive = specOutcome.positive
                isNegative = !specOutcome.positive
                isBigTrap = !specOutcome.positive
                soundCue = specialCueFor(special.specialType, specOutcome.positive)
            }
        }

        // Survival Mode HP check
        if (state.config.gameMode == GameMode.SURVIVAL && player.hp <= 0) {
            val checkpoint = ((player.position - 1) / 25) * 25 + 1
            player = player.copy(hp = player.maxHp, position = checkpoint)
            effectDetail += " Out of HP! Respawned at checkpoint $checkpoint."
        }

        player = player.copy(lowestDip = minOf(player.lowestDip, player.position))
        players[idx] = player

        // Environmental event every 5 turns if enabled
        var envNotice: String? = null
        if (state.config.environmentalEvents && state.turnNumber % 5 == 0 && stepPos < maxTile) {
            val shift = rng.nextInt(3)
            envNotice = when (shift) {
                0 -> "Solar Wind! Every player receives +1 Shield or +15 XP."
                1 -> "Cosmic Surge! All players glide +2 tiles forward."
                else -> "Shifting Board! Hidden Mystery gift spawns!"
            }
            if (shift == 1) {
                for (i in players.indices) {
                    val p = players[i]
                    if (p.position < maxTile - 2) {
                        players[i] = p.copy(position = (p.position + 2).coerceAtMost(maxTile - 1))
                    }
                }
            } else if (shift == 0) {
                for (i in players.indices) {
                    players[i] = players[i].copy(xpEarned = players[i].xpEarned + 15)
                }
            }
        }

        // Check win conditions
        var winnerId: String? = null
        var winningTeam: Int? = null
        if (players[idx].position >= maxTile) {
            winnerId = players[idx].id
            winningTeam = if (state.config.gameMode == GameMode.TEAM) players[idx].teamIndex else null
            bonusRoll = false
            effectHeadline = "Victory!"
            effectDetail = "${players[idx].name} reached tile $maxTile and won the match!"
        }

        val nextTurnIdx = if (winnerId != null || bonusRoll) idx else (idx + 1) % players.size
        val turnEvent = TurnEvent(
            playerId = player.id,
            playerName = player.name,
            diceValues = diceValues,
            totalRoll = totalRoll,
            stepPath = path,
            fromTile = startPos,
            landedTile = landedTile,
            toTile = players[idx].position,
            effectHeadline = effectHeadline,
            effectDetail = effectDetail,
            isPositiveEffect = isPositive,
            isNegativeEffect = isNegative,
            bonusTurnGranted = bonusRoll,
            winnerId = winnerId,
            environmentNotice = envNotice,
            newlyRevealedTile = newlyRevealedTile,
            revealHeadline = revealHeadline,
            revealKind = revealKind,
            isBigTrap = isBigTrap,
            soundCue = if (envNotice != null && soundCue == SoundCue.NORMAL_MOVE) SoundCue.ENVIRONMENTAL_SURGE else soundCue,
            overshootBounced = overshootBounced
        )

        val logEntries = buildList {
            add(effectDetail)
            if (envNotice != null) add(envNotice)
        } + state.eventLog

        return state.copy(
            board = finalBoard,
            players = players,
            currentTurnIndex = nextTurnIdx,
            turnNumber = state.turnNumber + 1,
            winnerId = winnerId,
            winningTeamIndex = winningTeam,
            lastTurnEvent = turnEvent,
            revealedBoardTiles = updatedRevealed,
            eventLog = logEntries.take(35)
        )
    }

    private fun tickCooldowns(player: PlayerState): PlayerState {
        val nextCd = player.cooldowns.mapValues { (_, v) -> (v - 1).coerceAtLeast(0) }
            .filterValues { it > 0 }
        return player.copy(cooldowns = nextCd)
    }

    private fun trapCueFor(trap: TrapType): SoundCue = when (trap) {
        TrapType.SNAKE -> SoundCue.SNAKE_SLIDE
        TrapType.ICE_TRAP, TrapType.BEAR_TRAP -> SoundCue.ICE_FREEZE_TRAP
        TrapType.VOLCANO, TrapType.FALLING_ROCKS, TrapType.BROKEN_BRIDGE -> SoundCue.EXPLOSION_TRAP
        TrapType.BLACK_HOLE, TrapType.REVERSE_PORTAL, TrapType.TIME_TRAP, TrapType.TORNADO -> SoundCue.WARP_TRAP
        TrapType.POISON_SWAMP, TrapType.CURSED_TILE, TrapType.QUICKSAND -> SoundCue.POISON_CURSE_TRAP
        TrapType.ROBBER, TrapType.GHOST_TRAP -> SoundCue.ROBBER_GHOST_TRAP
    }

    private fun rewardCueFor(reward: RewardType): SoundCue = when (reward) {
        RewardType.MAGIC_LADDER, RewardType.GOLDEN_ELEVATOR, RewardType.GOLDEN_BRIDGE -> SoundCue.LADDER_CLIMB
        RewardType.TELEPORT_PORTAL, RewardType.ROCKET_BOOST, RewardType.GOLDEN_WINGS -> SoundCue.WARP_REWARD
        RewardType.LUCKY_STAR -> SoundCue.BONUS_STAR_REWARD
        RewardType.SHIELD_TILE -> SoundCue.SHIELD_BLOCK
        RewardType.HEALING_FOUNTAIN -> SoundCue.HEAL_SANCTUARY
        RewardType.JACKPOT_TILE, RewardType.TREASURE_CHEST, RewardType.MYSTERY_GIFT,
        RewardType.DOUBLE_DICE_TILE, RewardType.RESCUE_ROPE_TILE, RewardType.LUCKY_ESCAPE_TILE -> SoundCue.JACKPOT_TREASURE
    }

    private fun specialCueFor(special: SpecialTileType, positive: Boolean): SoundCue = when (special) {
        SpecialTileType.SAFE_ZONE -> SoundCue.HEAL_SANCTUARY
        SpecialTileType.TRAP_SCANNER -> SoundCue.SCANNER_REVEAL
        SpecialTileType.CHAOS_TILE -> SoundCue.CHAOS_SWAP
        SpecialTileType.HIDDEN_TREASURE -> SoundCue.JACKPOT_TREASURE
        SpecialTileType.DUEL_TILE, SpecialTileType.CHALLENGE_TILE, SpecialTileType.FINAL_CHALLENGE -> SoundCue.DUEL_CHALLENGE
        SpecialTileType.MYSTERY_TILE -> if (positive) SoundCue.JACKPOT_TREASURE else SoundCue.POISON_CURSE_TRAP
    }

    private data class BlockResult(
        val wasBlocked: Boolean,
        val updatedPlayer: PlayerState,
        val headline: String = "",
        val detail: String = "",
        val reflectedTargetIndex: Int? = null,
        val reflectedPlayer: PlayerState? = null,
        val soundCue: SoundCue = SoundCue.SHIELD_BLOCK
    )

    private fun tryBlockTrap(
        player: PlayerState,
        players: MutableList<PlayerState>,
        playerIdx: Int,
        knockback: Int
    ): BlockResult {
        if (player.immunityTurns > 0) {
            return BlockResult(
                wasBlocked = true,
                updatedPlayer = player.copy(trapsBlocked = player.trapsBlocked + 1, xpEarned = player.xpEarned + 15),
                headline = "Immunity!",
                detail = "${player.name}'s Immunity negated the trap!",
                soundCue = SoundCue.IMMUNITY_BLOCK
            )
        }
        if (player.counterattackActive) {
            val leaderIdx = players.indices.filter { it != playerIdx }.maxByOrNull { players[it].position }
            val updatedSelf = player.copy(counterattackActive = false, trapsBlocked = player.trapsBlocked + 1)
            if (leaderIdx != null) {
                val leader = players[leaderIdx]
                val pushed = (leader.position - knockback.coerceAtLeast(4)).coerceAtLeast(1)
                return BlockResult(
                    wasBlocked = true,
                    updatedPlayer = updatedSelf,
                    headline = "Counterattack!",
                    detail = "${player.name} reflected the trap onto ${leader.name} (dropped to $pushed)!",
                    reflectedTargetIndex = leaderIdx,
                    reflectedPlayer = leader.copy(position = pushed),
                    soundCue = SoundCue.COUNTERATTACK_REFLECT
                )
            }
            return BlockResult(true, updatedSelf, "Counterattack!", "${player.name} deflected the trap!", soundCue = SoundCue.COUNTERATTACK_REFLECT)
        }
        if (player.shields > 0) {
            return BlockResult(
                wasBlocked = true,
                updatedPlayer = player.copy(
                    shields = player.shields - 1,
                    trapsBlocked = player.trapsBlocked + 1,
                    xpEarned = player.xpEarned + 15
                ),
                headline = "Shield Blocked!",
                detail = "${player.name}'s Shield absorbed the trap!",
                soundCue = SoundCue.SHIELD_BLOCK
            )
        }
        return BlockResult(false, player)
    }

    private fun applyTrapDamage(config: MatchConfig, player: PlayerState, newPos: Int): PlayerState {
        val nextHp = if (config.gameMode == GameMode.SURVIVAL) (player.hp - 1).coerceAtLeast(0) else player.hp
        return player.copy(
            position = newPos,
            hp = nextHp,
            trapsTriggered = player.trapsTriggered + 1
        )
    }

    private data class TrapOutcome(val player: PlayerState, val detail: String)

    private fun applyNegativeTrap(
        state: GameMatchState,
        player: PlayerState,
        players: List<PlayerState>,
        selfIdx: Int,
        trap: TrapType,
        rng: Random
    ): TrapOutcome {
        val pos = player.position
        var updated = player
        val detail: String

        when (trap) {
            TrapType.SNAKE -> {
                val dest = (pos - 10).coerceAtLeast(1)
                updated = applyTrapDamage(state.config, player, dest)
                detail = "${player.name} slid down a Snake to $dest!"
            }
            TrapType.QUICKSAND -> {
                val dest = (pos - 4).coerceAtLeast(1)
                updated = applyTrapDamage(state.config, player.copy(curseTurns = 1), dest)
                detail = "${player.name} sank in Quicksand to $dest!"
            }
            TrapType.FALLING_ROCKS -> {
                val dest = (pos - 5).coerceAtLeast(1)
                updated = applyTrapDamage(state.config, player, dest)
                detail = "Falling Rocks knocked ${player.name} back to $dest!"
            }
            TrapType.BLACK_HOLE -> {
                val dest = (pos - rng.nextInt(8, 15)).coerceAtLeast(1)
                updated = applyTrapDamage(state.config, player, dest)
                detail = "Black Hole pulled ${player.name} back to $dest!"
            }
            TrapType.BEAR_TRAP -> {
                updated = applyTrapDamage(state.config, player.copy(frozenTurns = player.frozenTurns + 1), pos)
                detail = "${player.name} stepped in a Bear Trap (skip next turn)!"
            }
            TrapType.POISON_SWAMP -> {
                updated = applyTrapDamage(state.config, player.copy(curseTurns = player.curseTurns + 2), pos)
                detail = "${player.name} was poisoned (-1 roll for 2 turns)!"
            }
            TrapType.BROKEN_BRIDGE -> {
                val dest = (pos - 6).coerceAtLeast(1)
                updated = applyTrapDamage(state.config, player, dest)
                detail = "Broken Bridge collapsed! ${player.name} fell to $dest!"
            }
            TrapType.TORNADO -> {
                val dest = (pos - rng.nextInt(3, 12)).coerceAtLeast(1)
                updated = applyTrapDamage(state.config, player, dest)
                detail = "Tornado swept ${player.name} to tile $dest!"
            }
            TrapType.GHOST_TRAP -> {
                val dest = (pos - 7).coerceAtLeast(1)
                updated = applyTrapDamage(state.config, player, dest)
                detail = "Ghost Trap spooked ${player.name} back to $dest!"
            }
            TrapType.TIME_TRAP -> {
                val dest = player.previousPosition.coerceAtLeast(1)
                updated = applyTrapDamage(state.config, player, dest)
                detail = "Time Trap rewound ${player.name} back to $dest!"
            }
            TrapType.REVERSE_PORTAL -> {
                val dest = (pos - 10).coerceAtLeast(1)
                updated = applyTrapDamage(state.config, player, dest)
                detail = "Reverse Portal warped ${player.name} back to $dest!"
            }
            TrapType.ROBBER -> {
                val stolen = player.inventory.keys.firstOrNull()
                val newInv = if (stolen != null) {
                    player.inventory.toMutableMap().apply {
                        val left = (this[stolen] ?: 1) - 1
                        if (left <= 0) remove(stolen) else put(stolen, left)
                    }
                } else player.inventory
                val dest = (pos - 3).coerceAtLeast(1)
                updated = applyTrapDamage(state.config, player.copy(inventory = newInv), dest)
                detail = if (stolen != null) {
                    "Robber stole ${stolen.displayName} and pushed ${player.name} to $dest!"
                } else {
                    "Robber pushed ${player.name} back to $dest!"
                }
            }
            TrapType.ICE_TRAP -> {
                updated = applyTrapDamage(state.config, player.copy(frozenTurns = player.frozenTurns + 1), pos)
                detail = "Ice Trap froze ${player.name} for 1 turn!"
            }
            TrapType.VOLCANO -> {
                val dest = (pos - 9).coerceAtLeast(1)
                updated = applyTrapDamage(state.config, player, dest)
                detail = "Volcano erupted! ${player.name} blasted back to $dest!"
            }
            TrapType.CURSED_TILE -> {
                val dest = (pos - 2).coerceAtLeast(1)
                updated = applyTrapDamage(state.config, player.copy(curseTurns = player.curseTurns + 2), dest)
                detail = "Cursed Tile! ${player.name} dropped to $dest and is cursed!"
            }
        }
        return TrapOutcome(updated, detail)
    }

    private data class RewardOutcome(val player: PlayerState, val detail: String, val bonusRoll: Boolean = false)

    private fun applyPositiveReward(
        state: GameMatchState,
        player: PlayerState,
        reward: RewardType,
        rng: Random
    ): RewardOutcome {
        val maxTile = state.board.boardSize.totalTiles
        val pos = player.position

        fun grantPowerUp(p: PlayerState, type: PowerUpType): PlayerState {
            val inv = p.inventory.toMutableMap()
            inv[type] = (inv[type] ?: 0) + 1
            return p.copy(inventory = inv)
        }

        return when (reward) {
            RewardType.MAGIC_LADDER, RewardType.GOLDEN_ELEVATOR -> {
                val dest = (pos + 10).coerceAtMost(maxTile)
                RewardOutcome(player.copy(position = dest, xpEarned = player.xpEarned + 25), "${player.name} rode ${reward.label} up to $dest!")
            }
            RewardType.ROCKET_BOOST -> {
                val dest = (pos + 7).coerceAtMost(maxTile)
                RewardOutcome(player.copy(position = dest, xpEarned = player.xpEarned + 20), "${player.name} blasted forward with Rocket Boost to $dest!")
            }
            RewardType.TELEPORT_PORTAL -> {
                val dest = (pos + rng.nextInt(8, 13)).coerceAtMost(maxTile)
                RewardOutcome(player.copy(position = dest, xpEarned = player.xpEarned + 25), "${player.name} warped forward to tile $dest!")
            }
            RewardType.GOLDEN_WINGS -> {
                val dest = (pos + 6).coerceAtMost(maxTile)
                RewardOutcome(player.copy(position = dest, xpEarned = player.xpEarned + 20), "${player.name} soared on Golden Wings to $dest!")
            }
            RewardType.LUCKY_STAR -> {
                RewardOutcome(player.copy(xpEarned = player.xpEarned + 20), "${player.name} caught a Lucky Star (bonus roll!)", bonusRoll = true)
            }
            RewardType.SHIELD_TILE -> {
                RewardOutcome(player.copy(shields = player.shields + 1), "${player.name} claimed +1 Shield!")
            }
            RewardType.DOUBLE_DICE_TILE -> {
                RewardOutcome(grantPowerUp(player, PowerUpType.DOUBLE_DICE), "${player.name} picked up a Double Dice power-up!")
            }
            RewardType.RESCUE_ROPE_TILE -> {
                RewardOutcome(grantPowerUp(player, PowerUpType.RESCUE_ROPE), "${player.name} found a Rescue Rope!")
            }
            RewardType.TREASURE_CHEST -> {
                val gift = PowerUpType.entries.random(rng)
                RewardOutcome(
                    grantPowerUp(player.copy(xpEarned = player.xpEarned + 40), gift),
                    "${player.name} opened Treasure Chest (+40 XP & ${gift.displayName})!"
                )
            }
            RewardType.LUCKY_ESCAPE_TILE -> {
                RewardOutcome(grantPowerUp(player, PowerUpType.LUCKY_ESCAPE), "${player.name} gained Lucky Escape!")
            }
            RewardType.HEALING_FOUNTAIN -> {
                val dest = (pos + 3).coerceAtMost(maxTile)
                val healed = (player.hp + 1).coerceAtMost(player.maxHp)
                RewardOutcome(
                    player.copy(hp = healed, curseTurns = 0, position = dest),
                    "${player.name} drank from Healing Fountain (+1 HP, cleansed & +3 steps)!"
                )
            }
            RewardType.GOLDEN_BRIDGE -> {
                val dest = (pos + 5).coerceAtMost(maxTile)
                RewardOutcome(player.copy(position = dest), "${player.name} crossed Golden Bridge to $dest!")
            }
            RewardType.JACKPOT_TILE -> {
                val dest = (pos + 4).coerceAtMost(maxTile)
                RewardOutcome(
                    player.copy(position = dest, shields = player.shields + 1, xpEarned = player.xpEarned + 75),
                    "JACKPOT! ${player.name} gained +75 XP, +1 Shield & jumped to $dest!"
                )
            }
            RewardType.MYSTERY_GIFT -> {
                val g1 = PowerUpType.entries.random(rng)
                val g2 = PowerUpType.entries.random(rng)
                val p1 = grantPowerUp(grantPowerUp(player, g1), g2)
                RewardOutcome(p1, "${player.name} unwrapped Mystery Gift (${g1.displayName} + ${g2.displayName})!")
            }
        }
    }

    private data class SpecialOutcome(
        val player: PlayerState,
        val detail: String,
        val positive: Boolean = true,
        val otherUpdatedPlayerIndex: Int? = null,
        val otherUpdatedPlayer: PlayerState? = null
    )

    private fun applySpecialTile(
        state: GameMatchState,
        player: PlayerState,
        players: List<PlayerState>,
        selfIdx: Int,
        specialType: SpecialTileType,
        rng: Random
    ): SpecialOutcome {
        val maxTile = state.board.boardSize.totalTiles
        return when (specialType) {
            SpecialTileType.MYSTERY_TILE -> {
                if (rng.nextBoolean()) {
                    val gift = PowerUpType.entries.random(rng)
                    val inv = player.inventory.toMutableMap().apply { put(gift, (this[gift] ?: 0) + 1) }
                    SpecialOutcome(player.copy(inventory = inv, xpEarned = player.xpEarned + 25), "Mystery Tile gifted ${gift.displayName} & +25 XP!", true)
                } else {
                    val shift = rng.nextInt(-3, 5)
                    val dest = (player.position + shift).coerceIn(1, maxTile)
                    SpecialOutcome(player.copy(position = dest), "Mystery Tile shifted ${player.name} to $dest!", shift >= 0)
                }
            }
            SpecialTileType.SAFE_ZONE -> {
                SpecialOutcome(player.copy(immunityTurns = max(player.immunityTurns, 1)), "${player.name} entered Safe Zone (1 turn Immunity)!", true)
            }
            SpecialTileType.DUEL_TILE -> {
                val rivalIdx = players.indices.filter { it != selfIdx }.maxByOrNull { players[it].position }
                if (rivalIdx != null) {
                    val myRoll = rng.nextInt(1, 7)
                    val rivalRoll = rng.nextInt(1, 7)
                    if (myRoll >= rivalRoll) {
                        val dest = (player.position + 5).coerceAtMost(maxTile)
                        SpecialOutcome(player.copy(position = dest, xpEarned = player.xpEarned + 30), "Duel won ($myRoll vs $rivalRoll)! ${player.name} surged to $dest!", true)
                    } else {
                        val dest = (player.position - 3).coerceAtLeast(1)
                        SpecialOutcome(player.copy(position = dest), "Duel lost ($myRoll vs $rivalRoll)! ${player.name} fell to $dest.", false)
                    }
                } else {
                    SpecialOutcome(player.copy(xpEarned = player.xpEarned + 20), "Duel Shrine blessed ${player.name} (+20 XP)!", true)
                }
            }
            SpecialTileType.CHALLENGE_TILE -> {
                val roll = rng.nextInt(1, 7)
                if (roll >= 4) {
                    val dest = (player.position + 6).coerceAtMost(maxTile)
                    SpecialOutcome(player.copy(position = dest, xpEarned = player.xpEarned + 30), "Challenge passed (rolled $roll)! Boosted to $dest!", true)
                } else {
                    val dest = (player.position - 2).coerceAtLeast(1)
                    SpecialOutcome(player.copy(position = dest), "Challenge missed (rolled $roll). Slipped to $dest.", false)
                }
            }
            SpecialTileType.CHAOS_TILE -> {
                val otherIdx = players.indices.filter { it != selfIdx }.randomOrNull(rng)
                if (otherIdx != null && rng.nextFloat() < 0.5f) {
                    val other = players[otherIdx]
                    val myPos = player.position
                    SpecialOutcome(
                        player = player.copy(position = other.position),
                        detail = "Chaos Tile swapped ${player.name} and ${other.name}!",
                        positive = other.position >= myPos,
                        otherUpdatedPlayerIndex = otherIdx,
                        otherUpdatedPlayer = other.copy(position = myPos)
                    )
                } else {
                    val dest = (player.position + rng.nextInt(-5, 8)).coerceIn(1, maxTile)
                    SpecialOutcome(player.copy(position = dest), "Chaos Surge warped ${player.name} to $dest!", dest >= player.position)
                }
            }
            SpecialTileType.HIDDEN_TREASURE -> {
                val gift = PowerUpType.entries.random(rng)
                val inv = player.inventory.toMutableMap().apply { put(gift, (this[gift] ?: 0) + 1) }
                SpecialOutcome(player.copy(inventory = inv, xpEarned = player.xpEarned + 50), "Hidden Treasure found! +50 XP & ${gift.displayName}!", true)
            }
            SpecialTileType.TRAP_SCANNER -> {
                val revealed = ((player.position + 1)..(player.position + 15).coerceAtMost(maxTile))
                    .filter { state.board.specials[it]?.hidden == true }.toSet()
                val inv = player.inventory.toMutableMap().apply { put(PowerUpType.TRAP_SCANNER, (this[PowerUpType.TRAP_SCANNER] ?: 0) + 1) }
                SpecialOutcome(player.copy(inventory = inv, revealedHiddenTiles = player.revealedHiddenTiles + revealed), "Scanner Shrine revealed ${revealed.size} traps & granted Scanner!", true)
            }
            SpecialTileType.FINAL_CHALLENGE -> {
                if (player.shields > 0 || rng.nextInt(1, 7) >= 3) {
                    val dest = (player.position + 2).coerceAtMost(maxTile)
                    SpecialOutcome(player.copy(position = dest), "Final Challenge cleared! Advanced to $dest!", true)
                } else {
                    val dest = (player.position - 3).coerceAtLeast(1)
                    SpecialOutcome(player.copy(position = dest), "Final Challenge pushed ${player.name} back to $dest!", false)
                }
            }
        }
    }
}

data class PlayerSpec(
    val id: String,
    val name: String,
    val isHuman: Boolean,
    val aiDifficulty: AiDifficulty? = null,
    val aiPersonality: AiPersonality? = null,
    val teamIndex: Int = 0,
    val pieceId: String = "CROWN",
    val diceSkinId: String = "IVORY_GOLD"
)

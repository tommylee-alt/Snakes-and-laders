package com.example.game.engine

enum class BoardSize(val totalTiles: Int, val rows: Int, val cols: Int, val label: String) {
    EASY_50(50, 5, 10, "1–50 Quick"),
    CLASSIC_100(100, 10, 10, "1–100 Classic"),
    GRAND_150(150, 15, 10, "1–150 Grand"),
    TITAN_200(200, 20, 10, "1–200 Titan"),
    MYTHIC_250(250, 25, 10, "1–250 Mythic"),
    LEGEND_300(300, 30, 10, "1–300 Legend");

    fun defaultSnakeCount(): Int = when (this) {
        EASY_50 -> 4
        CLASSIC_100 -> 8
        GRAND_150 -> 12
        TITAN_200 -> 16
        MYTHIC_250 -> 20
        LEGEND_300 -> 24
    }

    fun defaultLadderCount(): Int = when (this) {
        EASY_50 -> 5
        CLASSIC_100 -> 8
        GRAND_150 -> 12
        TITAN_200 -> 16
        MYTHIC_250 -> 20
        LEGEND_300 -> 24
    }

    fun maxSliderLinks(): Int = when (this) {
        EASY_50 -> 8
        CLASSIC_100 -> 14
        GRAND_150 -> 18
        TITAN_200 -> 22
        MYTHIC_250 -> 25
        LEGEND_300 -> 28
    }
}

enum class BoardEnvironment {
    WOOD,
    FOREST,
    PALACE,
    TEMPLE_ISLAND,
    CYBER,
    ELEMENTAL,
    VOLCANO,
    FROST
}

enum class BoardTheme(
    val displayName: String,
    val description: String,
    val lightTileHex: Long,
    val darkTileHex: Long,
    val boardBgHex: Long,
    val accentHex: Long,
    val snakeHex: Long,
    val ladderHex: Long,
    val environment: BoardEnvironment = BoardEnvironment.WOOD
) {
    CLASSIC_WOOD("Classic Wood", "Warm mahogany & ivory parlor", 0xFFF3E5C8, 0xFF8C5A32, 0xFF2E1A0E, 0xFFE9B44C, 0xFFD94848, 0xFFE3A43B, BoardEnvironment.WOOD),
    JUNGLE("Enchanted Forest", "Ancient moss, vines & fireflies", 0xFFD9F2D0, 0xFF265C43, 0xFF0E291D, 0xFF42D697, 0xFFE86343, 0xFFD9AE6E, BoardEnvironment.FOREST),
    FANTASY_KINGDOM("Royal Palace", "Obsidian marble & royal gold", 0xFFEAE3FF, 0xFF41336E, 0xFF16112C, 0xFFF6C75E, 0xFFFF4D6D, 0xFFFFD166, BoardEnvironment.PALACE),
    TREASURE_ISLAND("Ancient Temple", "Sunlit sandstone & lagoon", 0xFFFCECD0, 0xFF1D628F, 0xFF0B253A, 0xFFF4B942, 0xFFEA580C, 0xFF7CD4FD, BoardEnvironment.TEMPLE_ISLAND),
    NEON_ARCADE("Neon Cyber Arena", "Obsidian grid & synth glow", 0xFF1D293D, 0xFF0E1728, 0xFF050812, 0xFF00F0D2, 0xFFFF2478, 0xFF4CC3FF, BoardEnvironment.CYBER),
    ELEMENTAL_WORLDS("Cosmic Galaxy", "Starlit slate & aurora gold", 0xFFDCE6F2, 0xFF2C3E66, 0xFF0F172E, 0xFFA78BFA, 0xFFFF7A59, 0xFF67E8F9, BoardEnvironment.ELEMENTAL),
    VOLCANIC_KINGDOM("Volcanic Kingdom", "Basalt stone & molten brass", 0xFF3E2723, 0xFF211311, 0xFF120807, 0xFFFF8C42, 0xFFFF3B3B, 0xFFFBBF24, BoardEnvironment.VOLCANO),
    FROZEN_REALM("Frozen Realm", "Glacier ivory & frostbite blue", 0xFFE6F6FF, 0xFF2B5B7F, 0xFF0C2033, 0xFF7DD3FC, 0xFFFB7185, 0xFFE0F2FE, BoardEnvironment.FROST)
}

const val RULES_VERSION: Int = 2

enum class GameMode(
    val displayName: String,
    val summary: String,
    val rulesList: List<String> = emptyList(),
    val recommendedSize: BoardSize = BoardSize.CLASSIC_100,
    val rewardMultiplier: Float = 1.0f,
    val isOptionalNewMode: Boolean = false
) {
    CLASSIC(
        displayName = "Classic Mode",
        summary = "Traditional Snakes & Ladders climb with balanced links and exact finish.",
        rulesList = listOf(
            "Pure snakes, ladders & fair 1–6 dice",
            "Exact roll required to land on finish tile",
            "Rolling a 6 grants an extra turn"
        ),
        recommendedSize = BoardSize.CLASSIC_100,
        rewardMultiplier = 1.0f
    ),
    ADVENTURE(
        displayName = "Adventure Mode",
        summary = "Rich traps, treasure quests, scanner shrines & strategic power-ups.",
        rulesList = listOf(
            "Start with 3 tactical power-ups",
            "Mystery tiles, scanners & environmental shifts",
            "Bonus XP for treasures & ladder climbs"
        ),
        recommendedSize = BoardSize.CLASSIC_100,
        rewardMultiplier = 1.25f
    ),
    CHAOS(
        displayName = "Chaos Mode",
        summary = "High trap density, Chaos tiles, bounce-back finish & storms every 5 turns.",
        rulesList = listOf(
            "Start with 4 power-ups & Mystery Dice",
            "Overshooting finish bounces you backward",
            "Environmental events strike every 5 turns"
        ),
        recommendedSize = BoardSize.CLASSIC_100,
        rewardMultiplier = 1.35f
    ),
    SPEED_RACE(
        displayName = "Speed Race",
        summary = "Double-speed pace, rocket boosts & overshoot-wins rapid finish!",
        rulesList = listOf(
            "No bounce-back: passing finish wins immediately",
            "No extra turns on 6 to keep turns brisk",
            "Best for quick 50-tile matches"
        ),
        recommendedSize = BoardSize.EASY_50,
        rewardMultiplier = 1.0f
    ),
    SURVIVAL(
        displayName = "Survival Mode",
        summary = "Start with 3 HP. Traps drain HP; fountains heal; 0 HP sends you back to a checkpoint!",
        rulesList = listOf(
            "Each player has 3 HP hearts",
            "Snakes & traps deal -1 HP damage",
            "0 HP resets you to the nearest 25-tile checkpoint"
        ),
        recommendedSize = BoardSize.CLASSIC_100,
        rewardMultiplier = 1.3f
    ),
    TEAM(
        displayName = "Team Battle (2v2)",
        summary = "2v2 Alliance! Red & Blue teams start with shields and win together.",
        rulesList = listOf(
            "Seats 1 & 3 vs Seats 2 & 4",
            "Teammates start with +1 bonus Shield",
            "First player to finish wins for their whole team"
        ),
        recommendedSize = BoardSize.CLASSIC_100,
        rewardMultiplier = 1.2f
    ),
    TOURNAMENT(
        displayName = "Tournament Mode",
        summary = "3-match championship series with points standings and trophy podium.",
        rulesList = listOf(
            "Best total points across 3 matches wins",
            "10 pts for 1st, 5 pts for 2nd, 2 pts for 3rd",
            "Standings persist between rounds"
        ),
        recommendedSize = BoardSize.EASY_50,
        rewardMultiplier = 1.4f
    ),
    CHALLENGE(
        displayName = "Challenge Mode",
        summary = "Special tactical gauntlet against Hard bots with higher stakes.",
        rulesList = listOf(
            "Elevated snake & trap density",
            "Faces strategic Hard AI opponents",
            "Extra XP & coins for winning"
        ),
        recommendedSize = BoardSize.GRAND_150,
        rewardMultiplier = 1.5f
    ),
    DAILY_CHALLENGE(
        displayName = "Daily Challenge",
        summary = "Same deterministic daily board & objective for everyone today.",
        rulesList = listOf(
            "Board seed rotates once per calendar day",
            "Play offline anytime to earn bonus XP & coins",
            "Consistent rules for fair daily practice"
        ),
        recommendedSize = BoardSize.CLASSIC_100,
        rewardMultiplier = 1.45f,
        isOptionalNewMode = true
    ),
    CHAMPIONSHIP(
        displayName = "Championship",
        summary = "Extended 5-round championship series with cumulative podium points.",
        rulesList = listOf(
            "5-round multi-size progression series",
            "Cumulative points decide the Grand Champion",
            "Higher reward multiplier for completing all rounds"
        ),
        recommendedSize = BoardSize.CLASSIC_100,
        rewardMultiplier = 1.6f,
        isOptionalNewMode = true
    ),
    PARTY(
        displayName = "Party Mode",
        summary = "Lively local multiplayer with Mystery Dice, chaos shifts & frequent surprises!",
        rulesList = listOf(
            "Mystery Dice grant surprise shields",
            "Frequent rewards, traps & environmental storms",
            "Designed for 2–4 friends on one device"
        ),
        recommendedSize = BoardSize.EASY_50,
        rewardMultiplier = 1.15f,
        isOptionalNewMode = true
    ),
    CUSTOM(
        displayName = "Custom Match",
        summary = "Tailor board size, snakes, ladders, traps, dice & environmental events.",
        rulesList = listOf(
            "Full control over snakes, ladders & densities",
            "Toggle Hidden Mystery Board ON or OFF",
            "Choose dice type & exact-finish rules"
        ),
        recommendedSize = BoardSize.CLASSIC_100,
        rewardMultiplier = 1.0f
    ),
    OFFLINE_AI(
        displayName = "Offline AI",
        summary = "Instant offline solo play against Easy, Normal, or Hard smart bots.",
        rulesList = listOf(
            "100% offline with fair fog-of-war AI",
            "Pick AI difficulty & personality style",
            "Supports 50 to 300 tile boards"
        ),
        recommendedSize = BoardSize.CLASSIC_100,
        rewardMultiplier = 1.0f
    )
}

enum class AiDifficulty(val label: String, val description: String) {
    EASY("Easy AI", "Relaxed decisions, occasional slip-ups, basic power-ups."),
    NORMAL("Normal AI", "Evaluates visible trap risks and uses power-ups sensibly."),
    HARD("Hard AI", "Calculates roll odds, counters leaders & times shields cleanly.")
}

enum class AiPersonality(val label: String, val description: String) {
    BALANCED("Balanced", "Mixes defense, speed & smart disruption."),
    CAUTIOUS("Cautious", "Prioritizes shields, immunity & trap scanning."),
    AGGRESSIVE("Aggressive", "Targets leaders with freezes, traps & double dice."),
    UNPREDICTABLE("Unpredictable", "Varies timing & occasionally takes bold risks.")
}

enum class RandomizationLevel(val label: String) {
    BALANCED("Balanced"),
    DYNAMIC("Dynamic"),
    CHAOTIC("Chaotic")
}

enum class DiceType(val displayName: String, val summary: String) {
    STANDARD("Standard Dice", "Fair 1–6 roll."),
    LUCKY("Lucky Dice", "Weighted 2–6 favoring higher climbs."),
    RISK("Risk Dice", "High variance: 0, 1, 2, 5, 6, or 8!"),
    DOUBLE("Double Dice", "Roll two dice every turn."),
    MYSTERY("Mystery Dice", "1–6 plus surprise shield or bonus step."),
    CURSED("Cursed Dice", "1–6 with chance of +3 surge or -2 curse.")
}

enum class TrapType(val label: String, val shortCode: String, val description: String) {
    SNAKE("Snake", "SNK", "Slides you down to its tail."),
    QUICKSAND("Quicksand", "QKS", "Sinks you back 4 tiles and slows next roll."),
    FALLING_ROCKS("Falling Rocks", "RCK", "Knocks you back 5 tiles."),
    BLACK_HOLE("Black Hole", "BHL", "Warps you backward 8–14 tiles."),
    BEAR_TRAP("Bear Trap", "TRP", "Locks you in place for 1 turn."),
    POISON_SWAMP("Poison Swamp", "PSN", "Drains 1 HP / curses you for 2 turns (-1 roll)."),
    BROKEN_BRIDGE("Broken Bridge", "BRK", "Collapses, dropping you 6 tiles."),
    TORNADO("Tornado", "TRN", "Whirls you to a random lower or nearby tile."),
    GHOST_TRAP("Ghost Trap", "GST", "Haunts you backward 7 tiles."),
    TIME_TRAP("Time Trap", "TIM", "Rewinds you to your previous position."),
    REVERSE_PORTAL("Reverse Portal", "RVP", "Teleports you backward 10 tiles."),
    ROBBER("Robber", "RBR", "Steals 1 power-up and pushes you back 3 tiles."),
    ICE_TRAP("Ice Trap", "ICE", "Freezes you for 1 turn."),
    VOLCANO("Volcano", "VLC", "Erupts, blasting you back 9 tiles."),
    CURSED_TILE("Cursed Tile", "CRS", "Applies curse (-2 on next roll) and -2 steps.")
}

enum class RewardType(val label: String, val shortCode: String, val description: String) {
    MAGIC_LADDER("Magic Ladder", "LDR", "Climbs high up the board!"),
    ROCKET_BOOST("Rocket Boost", "RKT", "Blasts forward +7 tiles."),
    TELEPORT_PORTAL("Teleport Portal", "PRT", "Warps forward +8 to +12 tiles."),
    GOLDEN_WINGS("Golden Wings", "WNG", "Soars +6 tiles over obstacles."),
    LUCKY_STAR("Lucky Star", "STR", "Grants an immediate bonus roll!"),
    SHIELD_TILE("Shield Shrine", "SHD", "Grants +1 Shield charge."),
    DOUBLE_DICE_TILE("Double Dice Orb", "2X", "Grants +1 Double Dice power-up."),
    RESCUE_ROPE_TILE("Rescue Rope", "ROP", "Grants +1 Rescue Rope power-up."),
    TREASURE_CHEST("Treasure Chest", "TRS", "Grants +40 XP & a random power-up."),
    GOLDEN_ELEVATOR("Golden Elevator", "ELV", "Lifts you up 1 full row (+10 tiles)."),
    LUCKY_ESCAPE_TILE("Lucky Escape", "ESC", "Grants +1 Lucky Escape charge."),
    HEALING_FOUNTAIN("Healing Fountain", "HEL", "Cleanses curses & restores +1 HP (+3 steps)."),
    GOLDEN_BRIDGE("Golden Bridge", "GBG", "Crosses safely forward +5 tiles."),
    JACKPOT_TILE("Jackpot Tile", "JCK", "Awards +75 XP, +1 Shield & +4 steps!"),
    MYSTERY_GIFT("Mystery Gift", "GFT", "Grants 2 random power-ups.")
}

enum class SpecialTileType(val label: String, val shortCode: String, val description: String) {
    MYSTERY_TILE("Mystery Tile", "?", "Triggers a random reward or quirky twist."),
    SAFE_ZONE("Safe Zone", "SAF", "Sanctuary: grants temporary Immunity for 1 turn."),
    DUEL_TILE("Duel Tile", "DUL", "Roll-off against the leader! Winner leaps +5."),
    CHALLENGE_TILE("Challenge Tile", "CHL", "Roll 4+ for +6 boost, otherwise -2."),
    CHAOS_TILE("Chaos Tile", "CHS", "Swaps positions with a random player or shifts tiles!"),
    HIDDEN_TREASURE("Hidden Treasure", "HID", "Discovers +50 XP & a rare power-up."),
    TRAP_SCANNER("Scanner Shrine", "SCN", "Reveals hidden traps & grants Trap Scanner."),
    FINAL_CHALLENGE("Final Challenge", "FIN", "Near-finish test: shield up or surge +2!")
}

enum class PowerUpType(
    val displayName: String,
    val shortCode: String,
    val description: String,
    val cooldownTurns: Int,
    val maxUsesPerMatch: Int,
    val needsTargetPlayer: Boolean = false,
    val needsTargetTile: Boolean = false
) {
    SHIELD("Shield", "SHD", "Blocks the next negative trap or snake.", 2, 3),
    RESCUE_ROPE("Rescue Rope", "ROP", "Halves snake/trap knockback automatically.", 2, 2),
    DOUBLE_DICE("Double Dice", "2X", "Roll two dice on this turn.", 2, 3),
    LUCKY_ESCAPE("Lucky Escape", "ESC", "Escapes a trap completely and moves +2.", 3, 2),
    TELEPORT("Teleport", "TLP", "Jump forward +4 to +9 tiles cleanly.", 4, 1, needsTargetTile = true),
    FREEZE_OPPONENT("Freeze Opponent", "FRZ", "Skips chosen opponent's next turn.", 3, 2, needsTargetPlayer = true),
    TRAP_SCANNER("Trap Scanner", "SCN", "Reveals hidden traps within 12 tiles ahead.", 2, 3),
    TRAP_PLACEMENT("Trap Placement", "PLT", "Places a Bear Trap on a chosen tile ahead.", 4, 2, needsTargetTile = true),
    COUNTERATTACK("Counterattack", "CTR", "Reflects next trap's knockback onto the leader.", 3, 2),
    IMMUNITY("Immunity", "IMM", "2 turns of full immunity to all traps & freezes.", 4, 1),
    LUCKY_REROLL("Lucky Reroll", "RRL", "Guarantees minimum roll of 4+ this turn.", 2, 3)
}

data class SnakeLink(
    val head: Int,
    val tail: Int,
    val trapType: TrapType = TrapType.SNAKE
)

data class LadderLink(
    val bottom: Int,
    val top: Int,
    val rewardType: RewardType = RewardType.MAGIC_LADDER
)

data class SpecialTile(
    val tile: Int,
    val trapType: TrapType? = null,
    val rewardType: RewardType? = null,
    val specialType: SpecialTileType? = null,
    val hidden: Boolean = false
)

data class PlayerState(
    val id: String,
    val name: String,
    val isHuman: Boolean,
    val aiDifficulty: AiDifficulty? = null,
    val aiPersonality: AiPersonality? = null,
    val teamIndex: Int = 0, // 0 = Solo/Team A, 1 = Team B
    val colorIndex: Int = 0,
    val pieceId: String = "CROWN",
    val diceSkinId: String = "IVORY_GOLD",
    val position: Int = 1,
    val previousPosition: Int = 1,
    val hp: Int = 3,
    val maxHp: Int = 3,
    val frozenTurns: Int = 0,
    val curseTurns: Int = 0,
    val immunityTurns: Int = 0,
    val shields: Int = 0,
    val counterattackActive: Boolean = false,
    val doubleDiceActive: Boolean = false,
    val luckyRerollActive: Boolean = false,
    val revealedHiddenTiles: Set<Int> = emptySet(),
    val inventory: Map<PowerUpType, Int> = emptyMap(),
    val cooldowns: Map<PowerUpType, Int> = emptyMap(),
    val usesRemaining: Map<PowerUpType, Int> = emptyMap(),
    val rollsCount: Int = 0,
    val rollSum: Int = 0,
    val trapsTriggered: Int = 0,
    val trapsBlocked: Int = 0,
    val laddersClimbed: Int = 0,
    val snakesEncountered: Int = 0,
    val rewardsCollected: Int = 0,
    val powerUpsUsed: Int = 0,
    val xpEarned: Int = 0,
    val lowestDip: Int = 1
)

data class MatchConfig(
    val boardSize: BoardSize = BoardSize.CLASSIC_100,
    val theme: BoardTheme = BoardTheme.CLASSIC_WOOD,
    val gameMode: GameMode = GameMode.CLASSIC,
    val diceType: DiceType = DiceType.STANDARD,
    val randomizationLevel: RandomizationLevel = RandomizationLevel.BALANCED,
    val snakeCount: Int = 8,
    val ladderCount: Int = 8,
    val trapFrequency: Float = 0.12f,
    val rewardFrequency: Float = 0.12f,
    val hiddenTraps: Boolean = true,
    val hiddenBoard: Boolean = true,
    val exactFinish: Boolean = true,
    val environmentalEvents: Boolean = false,
    val startingPowerUps: Int = 2,
    val turnTimerSeconds: Int = 0, // 0 = unlimited
    val seed: Long = System.currentTimeMillis(),
    val rulesVersion: Int = RULES_VERSION,
    val dailyDateKey: String? = null
) {
    companion object {
        fun presetStandard(size: BoardSize = BoardSize.CLASSIC_100) = MatchConfig(
            boardSize = size,
            gameMode = GameMode.CLASSIC,
            snakeCount = size.defaultSnakeCount(),
            ladderCount = size.defaultLadderCount(),
            trapFrequency = 0.08f,
            rewardFrequency = 0.10f,
            hiddenTraps = true,
            hiddenBoard = true,
            exactFinish = true,
            environmentalEvents = false,
            startingPowerUps = 2
        )

        fun presetAdvanced(size: BoardSize = BoardSize.CLASSIC_100) = MatchConfig(
            boardSize = size,
            gameMode = GameMode.ADVENTURE,
            randomizationLevel = RandomizationLevel.DYNAMIC,
            snakeCount = (size.defaultSnakeCount() + 2).coerceAtMost(size.maxSliderLinks()),
            ladderCount = (size.defaultLadderCount() + 1).coerceAtMost(size.maxSliderLinks()),
            trapFrequency = 0.15f,
            rewardFrequency = 0.15f,
            hiddenTraps = true,
            hiddenBoard = true,
            exactFinish = true,
            environmentalEvents = true,
            startingPowerUps = 3
        )

        fun presetChaos(size: BoardSize = BoardSize.CLASSIC_100) = MatchConfig(
            boardSize = size,
            gameMode = GameMode.CHAOS,
            diceType = DiceType.MYSTERY,
            randomizationLevel = RandomizationLevel.CHAOTIC,
            snakeCount = (size.defaultSnakeCount() + 3).coerceAtMost(size.maxSliderLinks()),
            ladderCount = (size.defaultLadderCount() + 2).coerceAtMost(size.maxSliderLinks()),
            trapFrequency = 0.22f,
            rewardFrequency = 0.20f,
            hiddenTraps = true,
            hiddenBoard = true,
            exactFinish = false,
            environmentalEvents = true,
            startingPowerUps = 4
        )
    }
}

data class BoardConfig(
    val boardSize: BoardSize,
    val snakes: List<SnakeLink>,
    val ladders: List<LadderLink>,
    val specials: Map<Int, SpecialTile>
)

enum class SoundCue {
    NORMAL_MOVE,
    OVERSHOOT_BOUNCE,
    FROZEN_SKIP,
    LADDER_CLIMB,
    SNAKE_SLIDE,
    SHIELD_BLOCK,
    IMMUNITY_BLOCK,
    COUNTERATTACK_REFLECT,
    ICE_FREEZE_TRAP,
    EXPLOSION_TRAP,
    WARP_TRAP,
    POISON_CURSE_TRAP,
    ROBBER_GHOST_TRAP,
    HEAL_SANCTUARY,
    JACKPOT_TREASURE,
    WARP_REWARD,
    BONUS_STAR_REWARD,
    DUEL_CHALLENGE,
    SCANNER_REVEAL,
    CHAOS_SWAP,
    ENVIRONMENTAL_SURGE
}

data class TurnEvent(
    val playerId: String,
    val playerName: String,
    val diceValues: List<Int>,
    val totalRoll: Int,
    val stepPath: List<Int>,
    val fromTile: Int,
    val landedTile: Int,
    val toTile: Int,
    val effectHeadline: String,
    val effectDetail: String,
    val isPositiveEffect: Boolean = false,
    val isNegativeEffect: Boolean = false,
    val bonusTurnGranted: Boolean = false,
    val winnerId: String? = null,
    val environmentNotice: String? = null,
    val newlyRevealedTile: Int? = null,
    val revealHeadline: String? = null,
    val revealKind: String? = null,
    val isBigTrap: Boolean = false,
    val soundCue: SoundCue = SoundCue.NORMAL_MOVE,
    val overshootBounced: Boolean = false
)

data class GameMatchState(
    val matchId: String,
    val config: MatchConfig,
    val board: BoardConfig,
    val players: List<PlayerState>,
    val currentTurnIndex: Int = 0,
    val turnNumber: Int = 1,
    val winnerId: String? = null,
    val winningTeamIndex: Int? = null,
    val eventLog: List<String> = emptyList(),
    val lastTurnEvent: TurnEvent? = null,
    val revealedBoardTiles: Set<Int> = emptySet(),
    val startedAtMs: Long = System.currentTimeMillis(),
    val isOnlineMatch: Boolean = false,
    val isPassAndPlay: Boolean = false,
    val rulesVersion: Int = RULES_VERSION
) {
    val currentPlayer: PlayerState get() = players[currentTurnIndex]
    val isFinished: Boolean get() = winnerId != null
}

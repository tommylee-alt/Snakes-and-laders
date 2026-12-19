package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AchievementEntity
import com.example.data.local.CosmeticItemEntity
import com.example.data.local.GameSettings
import com.example.data.local.GameSpeed
import com.example.data.local.GuestProfileEntity
import com.example.data.local.LocalMatchEntity
import com.example.data.local.LocalProgressRepository
import com.example.data.local.MissionEntity
import com.example.data.local.SettingsPreferences
import com.example.game.audio.MusicMood
import com.example.game.audio.SoundEngine
import com.example.game.audio.SoundTheme
import com.example.game.engine.AiDifficulty
import com.example.game.engine.AiEngine
import com.example.game.engine.AiPersonality
import com.example.game.engine.BoardGenerator
import com.example.game.engine.BoardSize
import com.example.game.engine.BoardTheme
import com.example.game.engine.GameEngine
import com.example.game.engine.GameMatchState
import com.example.game.engine.GameMode
import com.example.game.engine.MatchConfig
import com.example.game.engine.PlayerSpec
import com.example.game.engine.PowerUpType
import com.example.game.engine.RULES_VERSION
import com.example.game.engine.SoundCue
import com.example.ui.components.BoardPathSlide
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class LocalSeatSpec(
    val name: String,
    val isHuman: Boolean = true,
    val aiDifficulty: AiDifficulty = AiDifficulty.NORMAL,
    val aiPersonality: AiPersonality = AiPersonality.BALANCED,
    val pieceId: String = "CROWN",
    val diceSkinId: String = "IVORY_GOLD"
)

data class TournamentState(
    val active: Boolean = false,
    val currentRound: Int = 1,
    val totalRounds: Int = 3,
    val standings: Map<String, Int> = emptyMap(),
    val aiDifficulty: AiDifficulty = AiDifficulty.NORMAL
)

class OfflineAppViewModel(
    private val localRepo: LocalProgressRepository,
    private val settingsPrefs: SettingsPreferences,
    private val soundEngine: SoundEngine
) : ViewModel() {

    val guestProfile: StateFlow<GuestProfileEntity?> = localRepo.guestProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val localMatches: StateFlow<List<LocalMatchEntity>> = localRepo.matchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val achievements: StateFlow<List<AchievementEntity>> = localRepo.achievements
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val cosmetics: StateFlow<List<CosmeticItemEntity>> = localRepo.cosmetics
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val missions: StateFlow<List<MissionEntity>> = localRepo.missions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val settings: StateFlow<GameSettings> = settingsPrefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), GameSettings())

    private val _matchState = MutableStateFlow<GameMatchState?>(null)
    val matchState: StateFlow<GameMatchState?> = _matchState.asStateFlow()

    private val _isRolling = MutableStateFlow(false)
    val isRolling: StateFlow<Boolean> = _isRolling.asStateFlow()

    private val _showFreeRoamingDice = MutableStateFlow(false)
    val showFreeRoamingDice: StateFlow<Boolean> = _showFreeRoamingDice.asStateFlow()

    private val _diceBonusBurst = MutableStateFlow(false)
    val diceBonusBurst: StateFlow<Boolean> = _diceBonusBurst.asStateFlow()

    private val _diceFaceValues = MutableStateFlow(listOf(6))
    val diceFaceValues: StateFlow<List<Int>> = _diceFaceValues.asStateFlow()

    private val _diceLaunchImpulse = MutableStateFlow(0f to -1f)
    val diceLaunchImpulse: StateFlow<Pair<Float, Float>> = _diceLaunchImpulse.asStateFlow()

    private val _diceLaunchNonce = MutableStateFlow(0)
    val diceLaunchNonce: StateFlow<Int> = _diceLaunchNonce.asStateFlow()

    private val _animatingTileOverride = MutableStateFlow<Pair<String, Int>?>(null)
    val animatingTileOverride: StateFlow<Pair<String, Int>?> = _animatingTileOverride.asStateFlow()

    private val _activeSlide = MutableStateFlow<BoardPathSlide?>(null)
    val activeSlide: StateFlow<BoardPathSlide?> = _activeSlide.asStateFlow()

    private val _animatingTrailTiles = MutableStateFlow<List<Int>>(emptyList())
    val animatingTrailTiles: StateFlow<List<Int>> = _animatingTrailTiles.asStateFlow()

    private val _justRevealedTile = MutableStateFlow<Int?>(null)
    val justRevealedTile: StateFlow<Int?> = _justRevealedTile.asStateFlow()

    private val _revealKind = MutableStateFlow<String?>(null)
    val revealKind: StateFlow<String?> = _revealKind.asStateFlow()

    private val _revealBannerText = MutableStateFlow<String?>(null)
    val revealBannerText: StateFlow<String?> = _revealBannerText.asStateFlow()

    private val _visibleRevealedTiles = MutableStateFlow<Set<Int>>(emptySet())
    val visibleRevealedTiles: StateFlow<Set<Int>> = _visibleRevealedTiles.asStateFlow()

    private val _screenShakeTrigger = MutableStateFlow(0)
    val screenShakeTrigger: StateFlow<Int> = _screenShakeTrigger.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _tournamentState = MutableStateFlow(TournamentState())
    val tournamentState: StateFlow<TournamentState> = _tournamentState.asStateFlow()

    private val _awaitingPassHandoff = MutableStateFlow(false)
    val awaitingPassHandoff: StateFlow<Boolean> = _awaitingPassHandoff.asStateFlow()

    private val _lastMatchRewards = MutableStateFlow<Pair<Int, Int>?>(null)
    val lastMatchRewards: StateFlow<Pair<Int, Int>?> = _lastMatchRewards.asStateFlow()

    private var lastPromptedTurnPlayerId: String? = null

    private var turnJob: Job? = null

    init {
        viewModelScope.launch {
            localRepo.ensureSeeded()
            // Restore unfinished offline match across cold restarts / process death
            if (_matchState.value == null) {
                val restored = localRepo.loadActiveMatch()
                if (restored != null && !restored.first.isFinished) {
                    _matchState.value = restored.first
                    _visibleRevealedTiles.value = restored.first.revealedBoardTiles
                    _tournamentState.value = restored.second ?: TournamentState()
                    _awaitingPassHandoff.value = restored.first.isPassAndPlay && restored.first.currentPlayer.isHuman
                    lastPromptedTurnPlayerId = restored.first.currentPlayer.id
                }
            }
        }
        viewModelScope.launch {
            settingsPrefs.settingsFlow.collect { s ->
                soundEngine.updateSettings(s)
            }
        }
    }

    fun startOfflineAiMatch(
        boardSize: BoardSize,
        gameMode: GameMode,
        aiCount: Int,
        aiDifficulty: AiDifficulty,
        humanCount: Int = 1,
        customConfig: MatchConfig? = null,
        isTournament: Boolean = false,
        tournamentRounds: Int = 3,
        hiddenBoard: Boolean = true,
        aiPersonality: AiPersonality = AiPersonality.BALANCED,
        dailyDateKey: String = ""
    ) {
        turnJob?.cancel()
        _lastMatchRewards.value = null
        val guest = guestProfile.value ?: GuestProfileEntity()
        val theme = BoardTheme.entries.firstOrNull { it.name == guest.selectedTheme } ?: BoardTheme.CLASSIC_WOOD
        val isPureClassic = gameMode == GameMode.CLASSIC && customConfig == null
        val effectiveHidden = if (isPureClassic) false else hiddenBoard
        val config = (customConfig ?: MatchConfig(
            boardSize = boardSize,
            theme = theme,
            gameMode = gameMode,
            snakeCount = boardSize.defaultSnakeCount(),
            ladderCount = boardSize.defaultLadderCount(),
            trapFrequency = when {
                isPureClassic -> 0.0f
                gameMode == GameMode.CHAOS || gameMode == GameMode.PARTY -> 0.22f
                gameMode == GameMode.SURVIVAL -> 0.18f
                else -> 0.12f
            },
            rewardFrequency = when {
                isPureClassic -> 0.0f
                gameMode == GameMode.CHAOS || gameMode == GameMode.PARTY -> 0.20f
                else -> 0.14f
            },
            hiddenTraps = !isPureClassic,
            hiddenBoard = effectiveHidden,
            exactFinish = gameMode != GameMode.SPEED_RACE,
            environmentalEvents = gameMode == GameMode.CHAOS || gameMode == GameMode.ADVENTURE || gameMode == GameMode.PARTY,
            seed = if (dailyDateKey.isNotEmpty()) BoardGenerator.dailySeed(dailyDateKey) else System.currentTimeMillis(),
            rulesVersion = RULES_VERSION,
            dailyDateKey = dailyDateKey
        )).copy(theme = customConfig?.theme ?: theme, rulesVersion = RULES_VERSION)

        val specs = mutableListOf<PlayerSpec>()
        for (h in 1..humanCount.coerceIn(1, 4)) {
            specs.add(
                PlayerSpec(
                    id = if (h == 1) "human_1" else "human_$h",
                    name = if (h == 1) guest.username else "Player $h",
                    isHuman = true,
                    teamIndex = if (gameMode == GameMode.TEAM) (h - 1) % 2 else 0,
                    pieceId = if (h == 1) guest.selectedPiece else listOf("STAR", "DRAGON", "SHIELD")[(h - 2).coerceIn(0, 2)],
                    diceSkinId = if (h == 1) guest.selectedDiceSkin else listOf("NEON_CYAN", "OBSIDIAN_RUBY", "IVORY_GOLD")[(h - 2).coerceIn(0, 2)]
                )
            )
        }
        val botNames = listOf("Astra Bot", "Vortex Bot", "Atlas Bot")
        val personalities = listOf(aiPersonality, AiPersonality.CAUTIOUS, AiPersonality.AGGRESSIVE)
        for (b in 1..aiCount.coerceIn(0, 4 - specs.size)) {
            val totalIdx = specs.size
            specs.add(
                PlayerSpec(
                    id = "ai_$b",
                    name = "${botNames[(b - 1) % botNames.size]} (${aiDifficulty.name.first()})",
                    isHuman = false,
                    aiDifficulty = aiDifficulty,
                    aiPersonality = personalities[(b - 1) % personalities.size],
                    teamIndex = if (gameMode == GameMode.TEAM) totalIdx % 2 else 0,
                    pieceId = "DRAGON",
                    diceSkinId = "OBSIDIAN_RUBY"
                )
            )
        }
        if (specs.size < 2) {
            specs.add(
                PlayerSpec(
                    "ai_1",
                    "Astra Bot",
                    isHuman = false,
                    aiDifficulty = aiDifficulty,
                    aiPersonality = aiPersonality,
                    diceSkinId = "OBSIDIAN_RUBY"
                )
            )
        }

        if (isTournament && !_tournamentState.value.active) {
            _tournamentState.value = TournamentState(
                active = true,
                currentRound = 1,
                totalRounds = tournamentRounds.coerceIn(2, 7),
                standings = specs.associate { it.name to 0 },
                aiDifficulty = aiDifficulty
            )
        } else if (!isTournament) {
            _tournamentState.value = TournamentState()
        }

        val isPassPlay = specs.count { it.isHuman } >= 2
        resetAnimationStates()
        val created = GameEngine.createMatch(
            matchId = if (dailyDateKey.isNotEmpty()) "daily_${dailyDateKey}_${UUID.randomUUID().toString().take(4)}" else "local_${UUID.randomUUID().toString().take(8)}",
            config = config,
            playerSpecs = specs,
            isOnlineMatch = false,
            isPassAndPlay = isPassPlay
        )
        _matchState.value = created
        _awaitingPassHandoff.value = isPassPlay && created.currentPlayer.isHuman
        lastPromptedTurnPlayerId = created.currentPlayer.id
        _bannerMessage.value = when {
            dailyDateKey.isNotEmpty() -> "Daily Challenge ($dailyDateKey): Same board for every player today!"
            config.hiddenBoard -> "Mystery Board active! Land on tiles to reveal hidden snakes & ladders."
            else -> "${gameMode.displayName} ready — tap or flick the die to throw!"
        }
        soundEngine.setMusicMood(
            if (gameMode == GameMode.SURVIVAL || gameMode == GameMode.TOURNAMENT || gameMode == GameMode.CHAMPIONSHIP) {
                MusicMood.COMPETITIVE
            } else {
                MusicMood.CALM
            }
        )
        persistActiveMatch(created)
        scheduleAiTurnIfNeeded()
    }

    fun startDailyChallenge(aiDifficulty: AiDifficulty = AiDifficulty.NORMAL) {
        val dateKey = localRepo.currentDailyKey()
        startOfflineAiMatch(
            boardSize = BoardSize.CLASSIC_100,
            gameMode = GameMode.DAILY_CHALLENGE,
            aiCount = 2,
            aiDifficulty = aiDifficulty,
            hiddenBoard = true,
            dailyDateKey = dateKey
        )
    }

    fun startChampionship(aiDifficulty: AiDifficulty = AiDifficulty.HARD) {
        _tournamentState.value = TournamentState()
        startOfflineAiMatch(
            boardSize = BoardSize.CLASSIC_100,
            gameMode = GameMode.CHAMPIONSHIP,
            aiCount = 3,
            aiDifficulty = aiDifficulty,
            isTournament = true,
            tournamentRounds = 5,
            hiddenBoard = true
        )
    }

    fun startLocalMultiplayer(
        playerNames: List<String>,
        boardSize: BoardSize,
        gameMode: GameMode,
        hiddenBoard: Boolean = true,
        randomizeTurnOrder: Boolean = false
    ) {
        val pieces = listOf("CROWN", "STAR", "DRAGON", "SHIELD")
        val diceSkins = listOf("IVORY_GOLD", "NEON_CYAN", "OBSIDIAN_RUBY", "IVORY_GOLD")
        val seats = playerNames.take(4).mapIndexed { i, raw ->
            LocalSeatSpec(
                name = raw,
                isHuman = true,
                pieceId = pieces[i % pieces.size],
                diceSkinId = diceSkins[i % diceSkins.size]
            )
        }
        startPassAndPlay(seats, boardSize, gameMode, hiddenBoard, randomizeTurnOrder)
    }

    fun startPassAndPlay(
        seats: List<LocalSeatSpec>,
        boardSize: BoardSize,
        gameMode: GameMode,
        hiddenBoard: Boolean = true,
        randomizeTurnOrder: Boolean = false
    ) {
        turnJob?.cancel()
        _lastMatchRewards.value = null
        _tournamentState.value = TournamentState()
        val guest = guestProfile.value ?: GuestProfileEntity()
        val theme = BoardTheme.entries.firstOrNull { it.name == guest.selectedTheme } ?: BoardTheme.CLASSIC_WOOD
        val isPureClassic = gameMode == GameMode.CLASSIC
        val config = MatchConfig(
            boardSize = boardSize,
            theme = theme,
            gameMode = gameMode,
            snakeCount = boardSize.defaultSnakeCount(),
            ladderCount = boardSize.defaultLadderCount(),
            trapFrequency = when {
                isPureClassic -> 0f
                gameMode == GameMode.PARTY || gameMode == GameMode.CHAOS -> 0.22f
                else -> 0.12f
            },
            rewardFrequency = when {
                isPureClassic -> 0f
                gameMode == GameMode.PARTY || gameMode == GameMode.CHAOS -> 0.20f
                else -> 0.14f
            },
            hiddenTraps = !isPureClassic,
            hiddenBoard = if (isPureClassic) false else hiddenBoard,
            exactFinish = gameMode != GameMode.SPEED_RACE,
            environmentalEvents = gameMode == GameMode.PARTY || gameMode == GameMode.CHAOS || gameMode == GameMode.ADVENTURE,
            rulesVersion = RULES_VERSION
        )
        val pieces = listOf("CROWN", "STAR", "DRAGON", "SHIELD")
        val diceSkins = listOf("IVORY_GOLD", "NEON_CYAN", "OBSIDIAN_RUBY", "IVORY_GOLD")
        val cleanSeats = seats.take(4).toMutableList()
        while (cleanSeats.size < 2) {
            cleanSeats.add(
                LocalSeatSpec(
                    name = "Bot ${cleanSeats.size + 1}",
                    isHuman = false,
                    aiDifficulty = AiDifficulty.NORMAL,
                    aiPersonality = AiPersonality.BALANCED,
                    pieceId = pieces[cleanSeats.size % pieces.size],
                    diceSkinId = diceSkins[cleanSeats.size % diceSkins.size]
                )
            )
        }
        // Guarantee at least one human player
        if (cleanSeats.none { it.isHuman }) {
            cleanSeats[0] = cleanSeats[0].copy(isHuman = true)
        }
        val orderedSeats = if (randomizeTurnOrder) cleanSeats.shuffled() else cleanSeats
        var humanCounter = 0
        var aiCounter = 0
        val specs = orderedSeats.mapIndexed { i, seat ->
            val id = if (seat.isHuman) {
                humanCounter += 1
                "human_$humanCounter"
            } else {
                aiCounter += 1
                "ai_$aiCounter"
            }
            PlayerSpec(
                id = id,
                name = seat.name.trim().ifBlank { if (seat.isHuman) "Player ${i + 1}" else "Bot ${i + 1}" },
                isHuman = seat.isHuman,
                aiDifficulty = if (seat.isHuman) null else seat.aiDifficulty,
                aiPersonality = if (seat.isHuman) AiPersonality.BALANCED else seat.aiPersonality,
                teamIndex = if (gameMode == GameMode.TEAM) i % 2 else 0,
                pieceId = seat.pieceId.ifBlank { pieces[i % pieces.size] },
                diceSkinId = seat.diceSkinId.ifBlank { diceSkins[i % diceSkins.size] }
            )
        }
        val isPassPlay = specs.count { it.isHuman } >= 2
        resetAnimationStates()
        val created = GameEngine.createMatch(
            matchId = "local_${UUID.randomUUID().toString().take(8)}",
            config = config,
            playerSpecs = specs,
            isOnlineMatch = false,
            isPassAndPlay = isPassPlay
        )
        _matchState.value = created
        _awaitingPassHandoff.value = isPassPlay && created.currentPlayer.isHuman
        lastPromptedTurnPlayerId = created.currentPlayer.id
        _bannerMessage.value = when {
            randomizeTurnOrder -> "Turn order shuffled! ${created.currentPlayer.name} goes first."
            config.hiddenBoard -> "Mystery Board active! Land on tiles to uncover hidden surprises."
            else -> null
        }
        soundEngine.setMusicMood(MusicMood.CALM)
        persistActiveMatch(created)
        scheduleAiTurnIfNeeded()
    }

    fun confirmPassHandoff() {
        soundEngine.playUiClick()
        _awaitingPassHandoff.value = false
    }

    private fun resetAnimationStates() {
        _isRolling.value = false
        _showFreeRoamingDice.value = false
        _diceBonusBurst.value = false
        _awaitingPassHandoff.value = false
        lastPromptedTurnPlayerId = null
        _animatingTileOverride.value = null
        _activeSlide.value = null
        _animatingTrailTiles.value = emptyList()
        _justRevealedTile.value = null
        _revealKind.value = null
        _revealBannerText.value = null
        _visibleRevealedTiles.value = emptySet()
    }

    fun rollHumanTurn(impulseX: Float = 0f, impulseY: Float = -1f) {
        val state = _matchState.value ?: return
        if (_isRolling.value || _awaitingPassHandoff.value || state.isFinished || !state.currentPlayer.isHuman) return
        _diceLaunchImpulse.value = impulseX.coerceIn(-1.45f, 1.45f) to impulseY.coerceIn(-1.65f, -0.35f)
        _diceLaunchNonce.value += 1
        executeAnimatedTurn()
    }

    fun usePowerUp(powerUp: PowerUpType, targetPlayerIndex: Int? = null, targetTile: Int? = null) {
        val state = _matchState.value ?: return
        if (_isRolling.value || state.isFinished || !state.currentPlayer.isHuman) return
        val (updated, notice) = GameEngine.activatePowerUp(
            state = state,
            playerIndex = state.currentTurnIndex,
            powerUp = powerUp,
            targetPlayerIndex = targetPlayerIndex,
            targetTile = targetTile
        )
        _matchState.value = updated
        _visibleRevealedTiles.value = updated.revealedBoardTiles
        _bannerMessage.value = notice
        soundEngine.playPowerUp(powerUp)
        persistActiveMatch(updated)
    }

    fun playUiClick() = soundEngine.playUiClick()

    fun previewSoundTheme(theme: SoundTheme) = soundEngine.playThemePreview(theme)

    fun playOnlineTurnNotification() = soundEngine.playOnlineTurnReady()

    fun setMusicMood(mood: MusicMood) = soundEngine.setMusicMood(mood)

    fun playOnlineDiceSequence(rolledValue: Int, reducedMotion: Boolean) {
        viewModelScope.launch {
            if (reducedMotion) {
                soundEngine.playDiceSettle()
            } else {
                soundEngine.playDiceLaunch()
                delay(240L)
                soundEngine.playDiceBounce(0)
                delay(220L)
                soundEngine.playDiceBounce(1)
                delay(180L)
                soundEngine.playDiceBounce(2)
                delay(160L)
                soundEngine.playDiceSettle()
            }
            if (rolledValue == 6) {
                soundEngine.playDiceBonusBurst()
            }
        }
    }

    private fun executeAnimatedTurn() {
        turnJob = viewModelScope.launch {
            val startState = _matchState.value ?: return@launch
            if (startState.isFinished) return@launch
            _isRolling.value = true

            val currentPlayer = startState.currentPlayer
            val reducedMotion = settings.value.reducedMotion
            val speed = if (reducedMotion) GameSpeed.INSTANT else settings.value.gameSpeed

            // AI tactical pre-roll power-up decision (strictly fog-of-war fair)
            var activeState = startState
            if (!currentPlayer.isHuman) {
                val aiSweep = ((activeState.turnNumber * 37) % 100) / 100f - 0.5f
                _diceLaunchImpulse.value = (aiSweep * 0.9f) to (-0.88f - (activeState.turnNumber % 3) * 0.14f)
                _diceLaunchNonce.value += 1
                delay(when (speed) {
                    GameSpeed.INSTANT -> 70L
                    GameSpeed.FAST -> 180L
                    GameSpeed.NORMAL -> 320L
                    GameSpeed.RELAXED -> 480L
                })
                val aiDecision = AiEngine.decidePowerUpBeforeRoll(activeState, activeState.currentTurnIndex)
                if (aiDecision.powerUp != null) {
                    val (withPower, notice) = GameEngine.activatePowerUp(
                        activeState,
                        activeState.currentTurnIndex,
                        aiDecision.powerUp,
                        aiDecision.targetPlayerIndex,
                        aiDecision.targetTile
                    )
                    activeState = withPower
                    _matchState.value = activeState
                    _visibleRevealedTiles.value = activeState.revealedBoardTiles
                    _bannerMessage.value = notice
                    soundEngine.playPowerUp(aiDecision.powerUp)
                    delay(if (speed == GameSpeed.INSTANT) 80L else 280L)
                }
            }

            // Compute legitimate authoritative dice roll independently of flick gesture
            val diceResult = GameEngine.rollDice(
                diceType = activeState.config.diceType,
                doubleDiceActive = activeState.currentPlayer.doubleDiceActive,
                luckyRerollActive = activeState.currentPlayer.luckyRerollActive,
                curseTurns = activeState.currentPlayer.curseTurns
            )
            _diceFaceValues.value = diceResult
            _diceBonusBurst.value = false
            _showFreeRoamingDice.value = true

            if (reducedMotion || speed == GameSpeed.INSTANT) {
                soundEngine.playDiceSettle()
                delay(180L)
            } else {
                // Physics bounce clacks scaled cleanly with GameSpeed duration
                val dur = speed.diceDurationMs.toFloat()
                soundEngine.playDiceLaunch()
                delay((dur * 0.44f).toLong().coerceAtLeast(90L))
                soundEngine.playDiceBounce(0)
                delay((dur * 0.28f).toLong().coerceAtLeast(70L))
                soundEngine.playDiceBounce(1)
                delay((dur * 0.14f).toLong().coerceAtLeast(45L))
                soundEngine.playDiceSettle()
            }

            val isBonusRoll = diceResult.sum() == 6 || (diceResult.size > 1 && diceResult[0] == diceResult[1])
            if (isBonusRoll) {
                _diceBonusBurst.value = true
                soundEngine.playDiceBonusBurst()
            }
            delay(when (speed) {
                GameSpeed.INSTANT -> 140L
                GameSpeed.FAST -> 260L
                GameSpeed.NORMAL -> 400L
                GameSpeed.RELAXED -> 540L
            })
            _showFreeRoamingDice.value = false
            _diceBonusBurst.value = false

            val nextState = GameEngine.executeTurn(activeState, diceResult)
            val turnEvent = nextState.lastTurnEvent

            if (turnEvent != null) {
                val playerId = turnEvent.playerId
                val landed = turnEvent.landedTile
                val walkSteps = if (turnEvent.toTile != landed && turnEvent.stepPath.size >= 2) {
                    turnEvent.stepPath.dropLast(1)
                } else {
                    turnEvent.stepPath
                }

                // 1. Tile-by-tile hopping with glowing trail & pitch-escalating steps
                if (speed.stepDelayMs > 0L && walkSteps.size > 1) {
                    val trail = mutableListOf(walkSteps.first())
                    walkSteps.drop(1).forEachIndexed { stepIdx, tile ->
                        _animatingTileOverride.value = playerId to tile
                        trail.add(tile)
                        _animatingTrailTiles.value = trail.takeLast(5)
                        soundEngine.playStep(stepIdx)
                        delay(speed.stepDelayMs)
                    }
                }

                if (turnEvent.overshootBounced && turnEvent.soundCue == SoundCue.OVERSHOOT_BOUNCE) {
                    soundEngine.playOvershootBounce()
                }

                // 2. Dramatic Mystery Board Reveal on landing tile (before sliding/climbing)
                if (turnEvent.revealHeadline != null && landed > 1) {
                    _justRevealedTile.value = landed
                    _revealKind.value = turnEvent.revealKind
                    _revealBannerText.value = turnEvent.revealHeadline
                    _visibleRevealedTiles.value = _visibleRevealedTiles.value + landed +
                        if (turnEvent.revealKind == "SNAKE" || turnEvent.revealKind == "LADDER") {
                            setOf(turnEvent.toTile)
                        } else emptySet()

                    soundEngine.playTileReveal(turnEvent.revealKind, turnEvent.isPositiveEffect)
                    if (turnEvent.isBigTrap) {
                        _screenShakeTrigger.value += 1
                    }
                    delay(speed.revealDelayMs)
                }

                // 3. Smoothly slide down snake curve or climb up ladder rails
                if (turnEvent.soundCue != SoundCue.NORMAL_MOVE && turnEvent.soundCue != SoundCue.OVERSHOOT_BOUNCE) {
                    soundEngine.playSoundCue(turnEvent.soundCue)
                }
                if (turnEvent.toTile != landed && speed.slideDurationMs > 0L) {
                    val isSnakeSlide = turnEvent.toTile < landed
                    val snakeIdx = nextState.board.snakes.indexOfFirst { it.head == landed && it.tail == turnEvent.toTile }.coerceAtLeast(0)
                    val frameSteps = 18
                    val frameDelay = (speed.slideDurationMs / frameSteps).coerceAtLeast(16L)
                    _animatingTileOverride.value = null
                    _animatingTrailTiles.value = listOf(landed, turnEvent.toTile)
                    for (f in 0..frameSteps) {
                        val p = f.toFloat() / frameSteps
                        val eased = p * p * (3f - 2f * p) // smoothstep
                        _activeSlide.value = BoardPathSlide(
                            playerId = playerId,
                            fromTile = landed,
                            toTile = turnEvent.toTile,
                            isSnake = isSnakeSlide,
                            linkIndex = snakeIdx,
                            progress = eased
                        )
                        delay(frameDelay)
                    }
                    _activeSlide.value = null
                }
            }

            _animatingTileOverride.value = null
            _activeSlide.value = null
            _animatingTrailTiles.value = emptyList()
            _justRevealedTile.value = null
            _revealKind.value = null
            _revealBannerText.value = null
            _visibleRevealedTiles.value = nextState.revealedBoardTiles
            _matchState.value = nextState

            if (turnEvent != null) {
                _bannerMessage.value = turnEvent.effectDetail
                if (turnEvent.winnerId != null) {
                    val humanWon = nextState.players.any { it.isHuman && it.id == turnEvent.winnerId }
                    if (humanWon) soundEngine.playVictory() else soundEngine.playDefeat()
                    handleMatchFinished(nextState)
                } else {
                    persistActiveMatch(nextState)
                    if (turnEvent.environmentNotice != null && turnEvent.soundCue != SoundCue.ENVIRONMENTAL_SURGE) {
                        soundEngine.playEnvironmentalSurge()
                    }
                }
            }

            _isRolling.value = false
            if (!nextState.isFinished && nextState.isPassAndPlay && nextState.currentPlayer.isHuman) {
                val nextId = nextState.currentPlayer.id
                if (nextId != lastPromptedTurnPlayerId) {
                    _awaitingPassHandoff.value = true
                    lastPromptedTurnPlayerId = nextId
                }
            } else {
                lastPromptedTurnPlayerId = nextState.currentPlayer.id
            }
            scheduleAiTurnIfNeeded()
        }
    }

    private fun scheduleAiTurnIfNeeded() {
        val state = _matchState.value ?: return
        if (!state.isFinished && !state.currentPlayer.isHuman) {
            executeAnimatedTurn()
        }
    }

    private suspend fun handleMatchFinished(finishedState: GameMatchState) {
        val tState = _tournamentState.value
        var tournamentChampion = false
        if (tState.active) {
            val winnerName = finishedState.players.firstOrNull { it.id == finishedState.winnerId }?.name
            val nextStandings = tState.standings.toMutableMap()
            if (winnerName != null) {
                nextStandings[winnerName] = (nextStandings[winnerName] ?: 0) + 10
            }
            if (tState.currentRound >= tState.totalRounds) {
                val topPlayer = nextStandings.maxByOrNull { it.value }?.key
                tournamentChampion = topPlayer == finishedState.players.firstOrNull { it.isHuman }?.name
                _tournamentState.value = tState.copy(standings = nextStandings, active = false)
            } else {
                _tournamentState.value = tState.copy(
                    currentRound = tState.currentRound + 1,
                    standings = nextStandings
                )
            }
        }
        val recorded = localRepo.recordMatchCompletion(
            matchState = finishedState,
            primaryHumanId = "human_1",
            tournamentWon = tournamentChampion
        )
        if (recorded != null) {
            val earnedCoins = if (recorded.result == "WIN") (30 * finishedState.config.gameMode.rewardMultiplier).toInt() else 12
            _lastMatchRewards.value = recorded.rewardsEarned to earnedCoins
        }
        soundEngine.setMusicMood(MusicMood.MENU)
    }

    fun nextTournamentRound() {
        val tState = _tournamentState.value
        val currentBoardSize = _matchState.value?.config?.boardSize ?: BoardSize.EASY_50
        val mode = _matchState.value?.config?.gameMode ?: GameMode.TOURNAMENT
        startOfflineAiMatch(
            boardSize = currentBoardSize,
            gameMode = if (mode == GameMode.CHAMPIONSHIP) GameMode.CHAMPIONSHIP else GameMode.TOURNAMENT,
            aiCount = if (mode == GameMode.CHAMPIONSHIP) 3 else 2,
            aiDifficulty = tState.aiDifficulty,
            isTournament = true,
            tournamentRounds = tState.totalRounds
        )
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    private fun persistActiveMatch(state: GameMatchState) {
        if (state.isFinished) return
        viewModelScope.launch {
            localRepo.saveActiveMatch(state, _tournamentState.value)
        }
    }

    fun pauseAndReturnToMenu() {
        turnJob?.cancel()
        _isRolling.value = false
        _showFreeRoamingDice.value = false
        _activeSlide.value = null
        _animatingTileOverride.value = null
        _animatingTrailTiles.value = emptyList()
        _justRevealedTile.value = null
        _revealKind.value = null
        _revealBannerText.value = null
        _matchState.value?.let { if (!it.isFinished) persistActiveMatch(it) }
        soundEngine.setMusicMood(MusicMood.MENU)
    }

    fun resumeUnfinishedMatch() {
        val state = _matchState.value ?: return
        soundEngine.setMusicMood(
            if (state.config.gameMode == GameMode.SURVIVAL || state.config.gameMode == GameMode.CHAMPIONSHIP) {
                MusicMood.COMPETITIVE
            } else {
                MusicMood.CALM
            }
        )
        if (!state.isFinished && !state.currentPlayer.isHuman && turnJob?.isActive != true) {
            scheduleAiTurnIfNeeded()
        }
    }

    fun exitMatch() {
        turnJob?.cancel()
        resetAnimationStates()
        _lastMatchRewards.value = null
        _matchState.value = null
        _tournamentState.value = TournamentState()
        viewModelScope.launch { localRepo.clearActiveMatch() }
        soundEngine.setMusicMood(MusicMood.MENU)
    }

    fun discardSavedMatch() = exitMatch()

    fun updateGuestCustomization(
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
        viewModelScope.launch {
            localRepo.updateGuestCustomization(
                username = username,
                avatarId = avatarId,
                titleId = titleId,
                themeId = themeId,
                pieceId = pieceId,
                diceSkinId = diceSkinId,
                victoryAnimId = victoryAnimId,
                frameId = frameId,
                trailId = trailId
            )
        }
    }

    fun unlockCosmeticWithCoins(itemId: String) {
        viewModelScope.launch {
            val result = localRepo.unlockCosmeticWithCoins(itemId)
            result.onSuccess {
                soundEngine.playAchievementUnlock()
                _bannerMessage.value = "Cosmetic unlocked with earned coins!"
            }.onFailure { err ->
                _bannerMessage.value = err.message ?: "Unable to unlock cosmetic."
            }
        }
    }

    fun claimMission(missionId: String) {
        viewModelScope.launch {
            val (xp, coins) = localRepo.claimMissionReward(missionId)
            if (xp > 0 || coins > 0) {
                soundEngine.playAchievementUnlock()
                _bannerMessage.value = "Mission claimed! +$xp XP • +$coins Coins"
            }
        }
    }

    fun updateSettings(transform: (GameSettings) -> GameSettings) {
        viewModelScope.launch {
            settingsPrefs.updateSettings(transform)
        }
    }

    override fun onCleared() {
        super.onCleared()
        soundEngine.stopAmbientMusic()
    }
}

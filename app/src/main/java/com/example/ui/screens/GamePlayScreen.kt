package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.GameSpeed
import com.example.game.engine.AiDifficulty
import com.example.game.engine.GameMatchState
import com.example.game.engine.GameMode
import com.example.game.engine.PowerUpType
import com.example.ui.components.FreeRoaming3DDiceOverlay
import com.example.ui.components.GameBoardCanvas
import com.example.ui.components.PlayerPieceAvatar
import com.example.ui.components.RollActionTrigger
import com.example.ui.components.VictoryOverlay
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MidnightObsidian
import com.example.ui.theme.PlayerColors
import com.example.ui.theme.RoyalIndigo
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface
import androidx.compose.ui.text.style.TextAlign
import com.example.ui.viewmodel.LocalSeatSpec
import com.example.ui.viewmodel.OfflineAppViewModel
import kotlin.math.roundToInt

@Composable
fun GamePlayScreen(
    viewModel: OfflineAppViewModel,
    onExitToMenu: () -> Unit,
    onPauseToMenu: () -> Unit = onExitToMenu,
    onViewStats: (() -> Unit)? = null
) {
    val state by viewModel.matchState.collectAsStateWithLifecycle()
    val isRolling by viewModel.isRolling.collectAsStateWithLifecycle()
    val showRoamingDice by viewModel.showFreeRoamingDice.collectAsStateWithLifecycle()
    val diceBonusBurst by viewModel.diceBonusBurst.collectAsStateWithLifecycle()
    val diceValues by viewModel.diceFaceValues.collectAsStateWithLifecycle()
    val diceLaunchImpulse by viewModel.diceLaunchImpulse.collectAsStateWithLifecycle()
    val diceLaunchNonce by viewModel.diceLaunchNonce.collectAsStateWithLifecycle()
    val animatingOverride by viewModel.animatingTileOverride.collectAsStateWithLifecycle()
    val activeSlide by viewModel.activeSlide.collectAsStateWithLifecycle()
    val trailTiles by viewModel.animatingTrailTiles.collectAsStateWithLifecycle()
    val justRevealedTile by viewModel.justRevealedTile.collectAsStateWithLifecycle()
    val revealKind by viewModel.revealKind.collectAsStateWithLifecycle()
    val revealBanner by viewModel.revealBannerText.collectAsStateWithLifecycle()
    val visibleRevealed by viewModel.visibleRevealedTiles.collectAsStateWithLifecycle()
    val shakeTrigger by viewModel.screenShakeTrigger.collectAsStateWithLifecycle()
    val banner by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val guest by viewModel.guestProfile.collectAsStateWithLifecycle()
    val tournament by viewModel.tournamentState.collectAsStateWithLifecycle()
    val awaitingPassHandoff by viewModel.awaitingPassHandoff.collectAsStateWithLifecycle()
    val lastMatchRewards by viewModel.lastMatchRewards.collectAsStateWithLifecycle()

    var showPowerUps by remember { mutableStateOf(true) }
    var showLogDialog by remember { mutableStateOf(false) }
    var showPauseDialog by remember { mutableStateOf(false) }
    var pendingPowerUp by remember { mutableStateOf<PowerUpType?>(null) }
    var selectedTargetIdx by remember { mutableIntStateOf(0) }
    var selectedTileOffset by remember { mutableFloatStateOf(6f) }

    // Screen shake animation when hitting big traps/snakes
    val shakeOffset = remember { Animatable(0f) }
    LaunchedEffect(shakeTrigger) {
        if (shakeTrigger > 0 && !settings.reducedMotion) {
            listOf(-18f, 16f, -12f, 10f, -6f, 0f).forEach { target ->
                shakeOffset.animateTo(target, tween(45))
            }
        }
    }

    BackHandler {
        if (state?.isFinished == true) {
            viewModel.exitMatch()
            onExitToMenu()
        } else {
            showPauseDialog = true
        }
    }

    val match = state
    if (match == null) {
        Box(Modifier.fillMaxSize().background(MidnightObsidian), contentAlignment = Alignment.Center) {
            Button(onClick = onExitToMenu) { Text("Return to Menu") }
        }
        return
    }

    val currentPlayer = match.currentPlayer
    val humanTurn = currentPlayer.isHuman && !match.isFinished
    val activeDiceSkin = if (match.isPassAndPlay) {
        currentPlayer.diceSkinId
    } else {
        guest?.selectedDiceSkin ?: currentPlayer.diceSkinId
    }
    val allRevealed = visibleRevealed + match.players.flatMap { it.revealedHiddenTiles }

    Scaffold(
        containerColor = MidnightObsidian,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = {
                        viewModel.playUiClick()
                        showPauseDialog = true
                    },
                    modifier = Modifier.testTag("exit_game_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Pause or leave match")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = match.config.gameMode.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = AmberGold
                        )
                        if (match.config.hiddenBoard) {
                            Icon(
                                imageVector = Icons.Default.VisibilityOff,
                                contentDescription = "Mystery Board Active",
                                tint = ElectricCyan,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = "Turn ${match.turnNumber} • ${match.config.boardSize.label}" +
                            if (tournament.active) " • Rd ${tournament.currentRound}/${tournament.totalRounds}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            viewModel.playUiClick()
                            showLogDialog = true
                        },
                        modifier = Modifier.testTag("match_log_button")
                    ) {
                        Icon(Icons.Default.History, contentDescription = "Match event log")
                    }
                    IconButton(
                        onClick = {
                            viewModel.playUiClick()
                            showPauseDialog = true
                        },
                        modifier = Modifier.testTag("pause_game_button")
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = "Pause and settings", tint = AmberGold)
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .graphicsLayer { translationX = shakeOffset.value }
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWide = maxWidth >= 720.dp

                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1.35f)
                                .fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            GameBoardCanvas(
                                board = match.board,
                                theme = match.config.theme,
                                players = match.players,
                                currentPlayerId = currentPlayer.id,
                                hiddenBoard = match.config.hiddenBoard,
                                animatingOverride = animatingOverride,
                                activeSlide = activeSlide,
                                trailTiles = trailTiles,
                                revealedHiddenTiles = allRevealed,
                                justRevealedTile = justRevealedTile,
                                revealKind = revealKind,
                                reducedMotion = settings.reducedMotion,
                                autoCameraTracking = settings.autoCameraTracking
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PlayerStrip(match)
                            EventBannerCard(banner)
                            RollActionTrigger(
                                isRolling = isRolling,
                                lastValues = diceValues,
                                enabled = humanTurn && !awaitingPassHandoff,
                                label = "ROLL DICE",
                                diceSkinId = activeDiceSkin,
                                boardTheme = match.config.theme,
                                reducedMotion = settings.reducedMotion,
                                hapticsEnabled = settings.hapticsEnabled,
                                modifier = Modifier.fillMaxWidth(),
                                onRollClick = { viewModel.rollHumanTurn() },
                                onRollWithImpulse = { vx, vy -> viewModel.rollHumanTurn(vx, vy) }
                            )
                            PowerUpPanel(
                                match = match,
                                enabled = humanTurn && !isRolling && !awaitingPassHandoff,
                                expanded = showPowerUps,
                                onToggleExpand = {
                                    viewModel.playUiClick()
                                    showPowerUps = !showPowerUps
                                },
                                onSelectPowerUp = { p ->
                                    viewModel.playUiClick()
                                    selectedTargetIdx = match.players.indices.firstOrNull { it != match.currentTurnIndex } ?: 0
                                    selectedTileOffset = 6f
                                    pendingPowerUp = p
                                }
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        PlayerStrip(match)

                        GameBoardCanvas(
                            board = match.board,
                            theme = match.config.theme,
                            players = match.players,
                            currentPlayerId = currentPlayer.id,
                            hiddenBoard = match.config.hiddenBoard,
                            animatingOverride = animatingOverride,
                            activeSlide = activeSlide,
                            trailTiles = trailTiles,
                            revealedHiddenTiles = allRevealed,
                            justRevealedTile = justRevealedTile,
                            revealKind = revealKind,
                            reducedMotion = settings.reducedMotion,
                            autoCameraTracking = settings.autoCameraTracking,
                            modifier = Modifier.widthIn(max = 520.dp)
                        )

                        EventBannerCard(banner)

                        RollActionTrigger(
                            isRolling = isRolling,
                            lastValues = diceValues,
                            enabled = humanTurn && !awaitingPassHandoff,
                            label = "ROLL DICE",
                            diceSkinId = activeDiceSkin,
                            boardTheme = match.config.theme,
                            reducedMotion = settings.reducedMotion,
                            hapticsEnabled = settings.hapticsEnabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 520.dp),
                            onRollClick = { viewModel.rollHumanTurn() },
                            onRollWithImpulse = { vx, vy -> viewModel.rollHumanTurn(vx, vy) }
                        )

                        PowerUpPanel(
                            match = match,
                            enabled = humanTurn && !isRolling && !awaitingPassHandoff,
                            expanded = showPowerUps,
                            onToggleExpand = {
                                viewModel.playUiClick()
                                showPowerUps = !showPowerUps
                            },
                            onSelectPowerUp = { p ->
                                viewModel.playUiClick()
                                selectedTargetIdx = match.players.indices.firstOrNull { it != match.currentTurnIndex } ?: 0
                                selectedTileOffset = 6f
                                pendingPowerUp = p
                            }
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }

            // Dramatic floating reveal banner ("SNAKE TRAP!", "MAGIC LADDER!", etc.)
            AnimatedVisibility(
                visible = !revealBanner.isNullOrBlank(),
                enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.72f),
                exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp)
            ) {
                val isBad = revealKind == "SNAKE" || revealKind == "TRAP"
                val accent = if (isBad) CoralCrimson else EmeraldMint
                Surface(
                    color = MidnightObsidian.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .shadow(14.dp, RoundedCornerShape(18.dp))
                        .border(2.dp, accent, RoundedCornerShape(18.dp))
                ) {
                    Text(
                        text = revealBanner.orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                        color = accent,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp)
                    )
                }
            }

            // Free-Roaming 3D Dice launching across the board/screen then vanishing cleanly
            FreeRoaming3DDiceOverlay(
                visible = showRoamingDice,
                values = diceValues,
                diceSkinId = activeDiceSkin,
                boardTheme = match.config.theme,
                isBonusBurst = diceBonusBurst,
                reducedMotion = settings.reducedMotion,
                launchImpulse = diceLaunchImpulse,
                launchNonce = diceLaunchNonce,
                durationMillis = if (settings.reducedMotion) 140 else settings.gameSpeed.diceDurationMs,
                modifier = Modifier.fillMaxSize()
            )

            // Pass & Play privacy handoff gate so the previous turn's trap reveal isn't spoiled
            AnimatedVisibility(
                visible = awaitingPassHandoff && !match.isFinished && currentPlayer.isHuman,
                enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.94f),
                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.96f),
                modifier = Modifier.fillMaxSize()
            ) {
                val seatColor = PlayerColors[currentPlayer.colorIndex % PlayerColors.size]
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MidnightObsidian.copy(alpha = 0.95f))
                        .clickable(enabled = true) {},
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = RoyalIndigo),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .widthIn(max = 420.dp)
                            .padding(24.dp)
                            .border(2.dp, seatColor.copy(alpha = 0.78f), RoundedCornerShape(24.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(seatColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = (currentPlayer.name.firstOrNull()?.uppercaseChar() ?: 'P').toString(),
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MidnightObsidian
                                )
                            }
                            Text(
                                text = "Pass the phone to",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = currentPlayer.name,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = seatColor,
                                textAlign = TextAlign.Center
                            )
                            Surface(
                                color = MidnightObsidian.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.border(
                                    1.dp,
                                    seatColor.copy(alpha = 0.35f),
                                    RoundedCornerShape(12.dp)
                                )
                            ) {
                                Text(
                                    text = "Piece: ${currentPlayer.pieceId} • Dice: ${currentPlayer.diceSkinId.replace('_', ' ')} • Tile ${currentPlayer.position}/${match.board.boardSize.totalTiles}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                            Text(
                                text = "Tap below when ready so nobody spoils the board!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { viewModel.confirmPassHandoff() },
                                colors = ButtonDefaults.buttonColors(containerColor = seatColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("pass_handoff_ready_button")
                            ) {
                                Text(
                                    text = "I'm Ready — Show My Turn",
                                    color = MidnightObsidian,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }

            if (match.isFinished) {
                VictoryOverlay(
                    state = match,
                    reducedMotion = settings.reducedMotion,
                    hasNextTournamentRound = tournament.active,
                    onPlayAgain = {
                        if (match.isPassAndPlay) {
                            viewModel.startPassAndPlay(
                                seats = match.players.map {
                                    LocalSeatSpec(
                                        name = it.name,
                                        isHuman = it.isHuman,
                                        aiDifficulty = it.aiDifficulty ?: AiDifficulty.NORMAL,
                                        pieceId = it.pieceId,
                                        diceSkinId = it.diceSkinId
                                    )
                                },
                                boardSize = match.config.boardSize,
                                gameMode = match.config.gameMode,
                                hiddenBoard = match.config.hiddenBoard
                            )
                        } else {
                            val aiCount = match.players.count { !it.isHuman }
                            val diff = match.players.firstOrNull { !it.isHuman }?.aiDifficulty
                            if (aiCount > 0 && diff != null) {
                                viewModel.startOfflineAiMatch(
                                    boardSize = match.config.boardSize,
                                    gameMode = match.config.gameMode,
                                    aiCount = aiCount,
                                    aiDifficulty = diff,
                                    customConfig = match.config.copy(seed = System.currentTimeMillis())
                                )
                            } else {
                                viewModel.startLocalMultiplayer(
                                    playerNames = match.players.map { it.name },
                                    boardSize = match.config.boardSize,
                                    gameMode = match.config.gameMode,
                                    hiddenBoard = match.config.hiddenBoard
                                )
                            }
                        }
                    },
                    onNextTournamentRound = { viewModel.nextTournamentRound() },
                    onExitToMenu = {
                        viewModel.exitMatch()
                        onExitToMenu()
                    },
                    onViewStats = onViewStats?.let { cb ->
                        {
                            viewModel.exitMatch()
                            cb()
                        }
                    },
                    earnedCoins = lastMatchRewards?.second ?: 0
                )
            }
        }
    }

    // Power-up confirmation & target selection dialog
    pendingPowerUp?.let { powerUp ->
        val maxTile = match.board.boardSize.totalTiles
        AlertDialog(
            onDismissRequest = { pendingPowerUp = null },
            title = { Text("Activate ${powerUp.displayName}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(powerUp.description)
                    if (powerUp.needsTargetPlayer) {
                        Text("Select Target Player:", fontWeight = FontWeight.SemiBold)
                        match.players.forEachIndexed { idx, p ->
                            if (idx != match.currentTurnIndex) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selectedTargetIdx == idx) AmberGold.copy(alpha = 0.25f) else SlateSurface)
                                        .clickable { selectedTargetIdx = idx }
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(p.name)
                                    Text("Tile ${p.position}", color = AmberGold)
                                }
                            }
                        }
                    }
                    if (powerUp.needsTargetTile) {
                        val base = currentPlayer.position
                        val minOff = if (powerUp == PowerUpType.TELEPORT) 4f else 2f
                        val maxOff = if (powerUp == PowerUpType.TELEPORT) 9f else 8f
                        val chosenTile = (base + selectedTileOffset.roundToInt()).coerceIn(2, maxTile - 1)
                        Text("Target Tile: $chosenTile", fontWeight = FontWeight.SemiBold, color = ElectricCyan)
                        Slider(
                            value = selectedTileOffset,
                            onValueChange = { selectedTileOffset = it },
                            valueRange = minOff..maxOff
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val targetTile = (currentPlayer.position + selectedTileOffset.roundToInt()).coerceIn(2, maxTile - 1)
                    viewModel.usePowerUp(
                        powerUp = powerUp,
                        targetPlayerIndex = if (powerUp.needsTargetPlayer) selectedTargetIdx else null,
                        targetTile = if (powerUp.needsTargetTile) targetTile else null
                    )
                    pendingPowerUp = null
                }) {
                    Text("Activate")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPowerUp = null }) { Text("Cancel") }
            }
        )
    }

    if (showLogDialog) {
        AlertDialog(
            onDismissRequest = { showLogDialog = false },
            title = { Text("Match Event History") },
            text = {
                LazyColumn(
                    modifier = Modifier.height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(match.eventLog) { entry ->
                        Text("• $entry", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLogDialog = false }) { Text("Close") }
            }
        )
    }

    if (showPauseDialog) {
        AlertDialog(
            onDismissRequest = { showPauseDialog = false },
            containerColor = RoyalIndigo,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Pause, contentDescription = null, tint = AmberGold)
                    Text("Match Paused", color = AmberGold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Speed, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                            Text("Gameplay Speed", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GameSpeed.entries.forEach { spd ->
                                FilterChip(
                                    selected = settings.gameSpeed == spd,
                                    onClick = { viewModel.updateSettings { it.copy(gameSpeed = spd) } },
                                    label = { Text(spd.displayName) },
                                    modifier = Modifier.testTag("pause_speed_${spd.name.lowercase()}")
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto Camera Follow", style = MaterialTheme.typography.bodyMedium)
                            Text("Tracks active player smoothly", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = settings.autoCameraTracking,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(autoCameraTracking = enabled) }
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sound Effects", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = settings.sfxEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(sfxEnabled = enabled) }
                            }
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            showPauseDialog = false
                            viewModel.exitMatch()
                            onExitToMenu()
                        },
                        modifier = Modifier.fillMaxWidth().testTag("abandon_match_button")
                    ) {
                        Text("Abandon Match", color = CoralCrimson)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showPauseDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint)
                ) { Text("Resume", color = MidnightObsidian, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPauseDialog = false
                        viewModel.pauseAndReturnToMenu()
                        onPauseToMenu()
                    },
                    modifier = Modifier.testTag("save_return_menu_button")
                ) { Text("Menu (Keep Match)", color = AmberGold) }
            }
        )
    }
}

@Composable
private fun PlayerStrip(match: GameMatchState) {
    val maxTile = match.board.boardSize.totalTiles.coerceAtLeast(1)
    val leader = match.players.maxByOrNull { it.position }
    val leaderRemaining = ((maxTile - (leader?.position ?: 1))).coerceAtLeast(0)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Compact single-row player pills (saves vertical board space)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            match.players.forEachIndexed { idx, p ->
                val isTurn = idx == match.currentTurnIndex && !match.isFinished
                val color = PlayerColors[p.colorIndex % PlayerColors.size]
                val statusTag = when {
                    p.frozenTurns > 0 -> "ICE"
                    p.immunityTurns > 0 -> "IMM"
                    p.doubleDiceActive -> "2X"
                    p.counterattackActive -> "CTR"
                    p.curseTurns > 0 -> "CRS"
                    else -> null
                }
                Surface(
                    color = if (isTurn) SlateElevated else RoyalIndigo,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.border(
                        width = if (isTurn) 1.5.dp else 0.8.dp,
                        color = if (isTurn) color else Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(10.dp)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        PlayerPieceAvatar(
                            pieceId = p.pieceId,
                            color = color,
                            isActive = isTurn,
                            size = 20.dp
                        )
                        Text(
                            text = p.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isTurn) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (isTurn) color else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.widthIn(max = 78.dp)
                        )
                        Text(
                            text = "#${p.position}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isTurn) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (p.shields > 0) {
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = "Shields",
                                tint = ElectricCyan,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                        if (match.config.gameMode == GameMode.SURVIVAL) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Favorite,
                                    contentDescription = "HP",
                                    tint = CoralCrimson,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "${p.hp}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CoralCrimson
                                )
                            }
                        }
                        if (statusTag != null) {
                            Text(
                                text = statusTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (statusTag == "CRS") Color(0xFFC084FC) else AmberGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Unified compact race track showing every player relative to Finish
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "1",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val animatedFracs = match.players.map { p ->
                val targetFrac = (p.position.toFloat() / maxTile).coerceIn(0f, 1f)
                animateFloatAsState(
                    targetValue = targetFrac,
                    animationSpec = tween(durationMillis = 360),
                    label = "raceMarker_${p.id}"
                ).value
            }
            val leadFrac = animatedFracs.maxOrNull() ?: 0f
            val leadColor = leader?.let { PlayerColors[it.colorIndex % PlayerColors.size] } ?: AmberGold

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(16.dp)
            ) {
                val trackH = 5.dp.toPx()
                val cy = size.height / 2f
                val trackTop = cy - trackH / 2f
                val usableW = (size.width - 12.dp.toPx()).coerceAtLeast(1f)
                val startX = 6.dp.toPx()

                // Base rail
                drawRoundRect(
                    color = RoyalIndigo,
                    topLeft = Offset(startX, trackTop),
                    size = androidx.compose.ui.geometry.Size(usableW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )

                // Quarter milestone ticks (25%, 50%, 75%)
                listOf(0.25f, 0.5f, 0.75f).forEach { tick ->
                    val tx = startX + usableW * tick
                    drawLine(
                        color = Color.White.copy(alpha = 0.22f),
                        start = Offset(tx, trackTop - 2.dp.toPx()),
                        end = Offset(tx, trackTop + trackH + 2.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Finish line notch
                val endX = startX + usableW
                drawLine(
                    color = AmberGold,
                    start = Offset(endX, cy - 6.dp.toPx()),
                    end = Offset(endX, cy + 6.dp.toPx()),
                    strokeWidth = 2.dp.toPx()
                )

                // Leader progress fill
                drawRoundRect(
                    color = leadColor.copy(alpha = 0.58f),
                    topLeft = Offset(startX, trackTop),
                    size = androidx.compose.ui.geometry.Size(usableW * leadFrac, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f)
                )

                // Draw each player's animated marker along the shared race track
                match.players.forEachIndexed { idx, p ->
                    val cx = startX + usableW * animatedFracs[idx]
                    val isTurn = idx == match.currentTurnIndex && !match.isFinished
                    val color = PlayerColors[p.colorIndex % PlayerColors.size]
                    val radius = if (isTurn) 5.5.dp.toPx() else 4.dp.toPx()
                    drawCircle(
                        color = MidnightObsidian,
                        radius = radius + 1.3.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        color = color,
                        radius = radius,
                        center = Offset(cx, cy)
                    )
                }
            }
            Text(
                text = if (leader != null) "$leaderRemaining left" else "$maxTile",
                style = MaterialTheme.typography.labelSmall,
                color = AmberGold,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EventBannerCard(banner: String?) {
    AnimatedVisibility(
        visible = !banner.isNullOrBlank(),
        enter = fadeIn(tween(180)) + expandVertically(tween(180)),
        exit = fadeOut(tween(150)) + shrinkVertically(tween(150))
    ) {
        val text = banner.orEmpty()
        val lower = text.lowercase()
        val accent = when {
            lower.contains("snake") || lower.contains("trap") || lower.contains("curse") || lower.contains("poison") || lower.contains("volcano") || lower.contains("hole") -> CoralCrimson
            lower.contains("ladder") || lower.contains("reward") || lower.contains("rocket") || lower.contains("boost") || lower.contains("heal") || lower.contains("jackpot") || lower.contains("bonus") -> EmeraldMint
            lower.contains("shield") || lower.contains("freeze") || lower.contains("frozen") || lower.contains("immune") || lower.contains("teleport") -> ElectricCyan
            else -> AmberGold
        }
        Surface(
            color = MidnightObsidian.copy(alpha = 0.84f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .height(IntrinsicSize.Min)
                    .padding(end = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .background(accent, RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp))
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun PowerUpPanel(
    match: GameMatchState,
    enabled: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelectPowerUp: (PowerUpType) -> Unit
) {
    val player = match.currentPlayer
    val items = player.inventory.entries.toList()
    Card(
        colors = CardDefaults.cardColors(containerColor = RoyalIndigo),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier
                .background(Brush.verticalGradient(listOf(SlateElevated.copy(alpha = 0.35f), RoyalIndigo)))
                .padding(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggleExpand)
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Bolt, contentDescription = "Power-ups", tint = AmberGold, modifier = Modifier.size(18.dp))
                    Text(
                        text = "${player.name}'s Power-Ups (${items.sumOf { it.value }})",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Text(
                    text = if (expanded) "Hide" else "Show",
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan
                )
            }
            AnimatedVisibility(visible = expanded) {
                if (items.isEmpty()) {
                    Text(
                        text = "Land on Mystery Tiles or Treasure Chests to collect power-ups!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items.forEach { (type, count) ->
                            val cd = player.cooldowns[type] ?: 0
                            val usesLeft = player.usesRemaining[type] ?: 0
                            val ready = enabled && cd == 0 && usesLeft > 0
                            Surface(
                                color = if (ready) SlateElevated else SlateSurface.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .border(
                                        1.dp,
                                        if (ready) EmeraldMint.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.1f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable(enabled = ready) { onSelectPowerUp(type) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "${type.shortCode} x$count",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ready) EmeraldMint else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = type.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (cd > 0) {
                                        Text("CD: $cd", style = MaterialTheme.typography.labelSmall, color = CoralCrimson)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

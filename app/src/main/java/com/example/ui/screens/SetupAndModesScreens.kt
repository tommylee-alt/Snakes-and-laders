package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.game.engine.AiDifficulty
import com.example.game.engine.AiPersonality
import com.example.game.engine.BoardSize
import com.example.game.engine.BoardTheme
import com.example.game.engine.DiceType
import com.example.game.engine.GameMode
import com.example.game.engine.MatchConfig
import com.example.game.engine.PowerUpType
import com.example.game.engine.RandomizationLevel
import com.example.game.engine.RewardType
import com.example.game.engine.SpecialTileType
import com.example.game.engine.TrapType
import com.example.ui.components.BoardSizeSelector
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MidnightObsidian
import com.example.ui.theme.PlayerColors
import com.example.ui.theme.RoyalIndigo
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface
import com.example.ui.viewmodel.LocalSeatSpec
import kotlin.math.roundToInt

@Composable
fun OfflineAiSetupScreen(
    onBack: () -> Unit,
    onStartMatch: (BoardSize, GameMode, Int, AiDifficulty, Int, Boolean, AiPersonality) -> Unit
) {
    var boardSize by remember { mutableStateOf(BoardSize.CLASSIC_100) }
    var difficulty by remember { mutableStateOf(AiDifficulty.NORMAL) }
    var personality by remember { mutableStateOf(AiPersonality.BALANCED) }
    var aiCount by remember { mutableIntStateOf(1) }
    var humanCount by remember { mutableIntStateOf(1) }
    var mode by remember { mutableStateOf(GameMode.OFFLINE_AI) }
    var hiddenBoard by remember { mutableStateOf(true) }

    Scaffold(
        containerColor = MidnightObsidian,
        topBar = { SimpleTopBar("Offline AI Battle", onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Board Size", style = MaterialTheme.typography.titleMedium)
            BoardSizeSelector(
                selectedSize = boardSize,
                onSelect = { boardSize = it },
                testTagPrefix = "offline_size"
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalIndigo),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ElectricCyan.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hidden Board (Mystery Mode)", fontWeight = FontWeight.Bold, color = ElectricCyan)
                        Text(
                            "Snakes, ladders & traps stay hidden until landed on.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = hiddenBoard, onCheckedChange = { hiddenBoard = it })
                }
            }

            Text("AI Difficulty", style = MaterialTheme.typography.titleMedium)
            AiDifficulty.entries.forEach { diff ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (difficulty == diff) SlateSurface else RoyalIndigo
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.5.dp,
                            if (difficulty == diff) AmberGold else Color.White.copy(alpha = 0.08f),
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { difficulty = diff }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(diff.label, fontWeight = FontWeight.Bold, color = AmberGold)
                        Text(diff.description, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            Text("Human Players ($humanCount) & AI Opponents ($aiCount)", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2).forEach { h ->
                    FilterChip(selected = humanCount == h, onClick = { humanCount = h }, label = { Text("$h Human") })
                }
                listOf(1, 2, 3).forEach { a ->
                    if (humanCount + a <= 4) {
                        FilterChip(selected = aiCount == a, onClick = { aiCount = a }, label = { Text("$a AI") })
                    }
                }
            }

            Text("AI Personality", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AiPersonality.entries.forEach { p ->
                    FilterChip(
                        selected = personality == p,
                        onClick = { personality = p },
                        label = { Text(p.label) }
                    )
                }
            }
            Text(
                personality.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text("Rule Style", style = MaterialTheme.typography.titleMedium)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(GameMode.OFFLINE_AI, GameMode.CLASSIC, GameMode.ADVENTURE, GameMode.CHAOS, GameMode.SURVIVAL, GameMode.SPEED_RACE, GameMode.PARTY, GameMode.DAILY_CHALLENGE).forEach { m ->
                    FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.displayName) })
                }
            }
            if (mode.rulesList.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateSurface),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("${mode.displayName} Rules", style = MaterialTheme.typography.labelLarge, color = AmberGold)
                        mode.rulesList.forEach { r ->
                            Text("• $r", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onStartMatch(boardSize, mode, aiCount, difficulty, humanCount, hiddenBoard, personality) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("start_offline_ai_button"),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint)
            ) {
                Text("Start Offline Match", color = MidnightObsidian, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun LocalMultiplayerSetupScreen(
    onBack: () -> Unit,
    onStartMatch: (List<LocalSeatSpec>, BoardSize, GameMode, Boolean, Boolean) -> Unit
) {
    var playerCount by remember { mutableIntStateOf(2) }
    val seats = remember {
        mutableStateListOf(
            LocalSeatSpec(name = "Player 1", isHuman = true, pieceId = "CROWN", diceSkinId = "IVORY_GOLD"),
            LocalSeatSpec(name = "Player 2", isHuman = true, pieceId = "STAR", diceSkinId = "NEON_CYAN"),
            LocalSeatSpec(name = "Player 3", isHuman = true, pieceId = "DRAGON", diceSkinId = "OBSIDIAN_RUBY"),
            LocalSeatSpec(name = "Player 4", isHuman = false, aiDifficulty = AiDifficulty.NORMAL, aiPersonality = AiPersonality.CAUTIOUS, pieceId = "SHIELD", diceSkinId = "IVORY_GOLD")
        )
    }
    var boardSize by remember { mutableStateOf(BoardSize.CLASSIC_100) }
    var mode by remember { mutableStateOf(GameMode.CLASSIC) }
    var hiddenBoard by remember { mutableStateOf(true) }
    var randomizeTurnOrder by remember { mutableStateOf(false) }

    val pieceOptions = remember {
        listOf("CROWN" to "Crown", "STAR" to "Star", "DRAGON" to "Dragon", "SHIELD" to "Shield")
    }
    val diceOptions = remember {
        listOf("IVORY_GOLD" to "Ivory & Gold", "NEON_CYAN" to "Neon Prism", "OBSIDIAN_RUBY" to "Obsidian Ruby")
    }

    val activeHumanCount = seats.take(playerCount).count { it.isHuman }

    Scaffold(
        containerColor = MidnightObsidian,
        topBar = { SimpleTopBar("Pass & Play", onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "2–4 seats on one device, 100% offline. A handoff screen hides the board between human turns so nobody spoils a trap reveal.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (2..4).forEach { count ->
                    FilterChip(
                        selected = playerCount == count,
                        onClick = { playerCount = count },
                        label = { Text("$count Players") }
                    )
                }
            }

            for (i in 0 until playerCount) {
                val seat = seats[i]
                val seatColor = PlayerColors[i % PlayerColors.size]
                val canSwitchToBot = activeHumanCount > 1 || !seat.isHuman

                Card(
                    colors = CardDefaults.cardColors(containerColor = RoyalIndigo),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, seatColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(seatColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = (seat.name.firstOrNull()?.uppercaseChar() ?: ('1' + i)).toString(),
                                    color = MidnightObsidian,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            OutlinedTextField(
                                value = seat.name,
                                onValueChange = { seats[i] = seat.copy(name = it.take(24)) },
                                label = { Text("Seat ${i + 1} Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = seat.isHuman,
                                onClick = { seats[i] = seat.copy(isHuman = true) },
                                label = { Text("Human") }
                            )
                            FilterChip(
                                selected = !seat.isHuman,
                                onClick = {
                                    if (canSwitchToBot) {
                                        seats[i] = seat.copy(isHuman = false)
                                    }
                                },
                                enabled = canSwitchToBot,
                                label = { Text("Bot") }
                            )
                        }

                        if (!seat.isHuman) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AiDifficulty.entries.forEach { diff ->
                                    FilterChip(
                                        selected = seat.aiDifficulty == diff,
                                        onClick = { seats[i] = seat.copy(aiDifficulty = diff) },
                                        label = { Text(diff.label) }
                                    )
                                }
                            }
                        }

                        Text(
                            "Piece",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pieceOptions.forEach { (id, label) ->
                                FilterChip(
                                    selected = seat.pieceId == id,
                                    onClick = { seats[i] = seat.copy(pieceId = id) },
                                    label = { Text(label) }
                                )
                            }
                        }

                        Text(
                            "Dice Skin",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            diceOptions.forEach { (id, label) ->
                                FilterChip(
                                    selected = seat.diceSkinId == id,
                                    onClick = { seats[i] = seat.copy(diceSkinId = id) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            Text("Board & Mode", style = MaterialTheme.typography.titleMedium)
            BoardSizeSelector(
                selectedSize = boardSize,
                onSelect = { boardSize = it },
                testTagPrefix = "pass_size"
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(GameMode.CLASSIC, GameMode.CHAOS, GameMode.TEAM, GameMode.SURVIVAL, GameMode.SPEED_RACE).forEach { m ->
                    FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.displayName) })
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalIndigo),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ElectricCyan.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hidden Board (Mystery Mode)", fontWeight = FontWeight.Bold, color = ElectricCyan)
                        Text(
                            "Keep snakes, ladders & traps hidden until landed on.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = hiddenBoard, onCheckedChange = { hiddenBoard = it })
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalIndigo),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, AmberGold.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Randomize Turn Order", fontWeight = FontWeight.Bold, color = AmberGold)
                        Text(
                            "Shuffle seat order fairly when the match starts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = randomizeTurnOrder, onCheckedChange = { randomizeTurnOrder = it })
                }
            }

            Button(
                onClick = {
                    val activeSeats = seats.take(playerCount).mapIndexed { idx, s ->
                        s.copy(
                            name = s.name.trim().ifBlank { "Player ${idx + 1}" },
                            isHuman = if (activeHumanCount == 0 && idx == 0) true else s.isHuman
                        )
                    }
                    onStartMatch(activeSeats, boardSize, mode, hiddenBoard, randomizeTurnOrder)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("launch_pass_and_play_button"),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan)
            ) {
                Text("Launch Pass & Play", color = MidnightObsidian, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ModesHubScreen(
    onBack: () -> Unit,
    onStartMode: (BoardSize, GameMode, Int, AiDifficulty, Boolean) -> Unit
) {
    Scaffold(
        containerColor = MidnightObsidian,
        topBar = { SimpleTopBar("Game Modes", onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GameMode.entries.filter { it != GameMode.CUSTOM }.forEach { m ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = RoyalIndigo),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, AmberGold.copy(alpha = 0.2f), RoundedCornerShape(18.dp))
                ) {
                    Column(
                        modifier = Modifier
                            .background(Brush.verticalGradient(listOf(SlateElevated.copy(alpha = 0.3f), RoyalIndigo)))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(m.displayName, style = MaterialTheme.typography.titleMedium, color = AmberGold)
                            if (m.isOptionalNewMode) {
                                Text(
                                    "NEW • ${m.rewardMultiplier}x XP",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldMint,
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Text(
                                    "${m.recommendedSize.totalTiles} rec • ${m.rewardMultiplier}x XP",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ElectricCyan
                                )
                            }
                        }
                        Text(m.summary, style = MaterialTheme.typography.bodyMedium)
                        m.rulesList.forEach { rule ->
                            Text("• $rule", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BoardSize.entries.forEach { size ->
                                val isQuick = size == BoardSize.EASY_50
                                if (isQuick) {
                                    Button(
                                        onClick = {
                                            onStartMode(
                                                size,
                                                m,
                                                if (m == GameMode.TEAM) 3 else 2,
                                                if (m == GameMode.CHALLENGE) AiDifficulty.HARD else AiDifficulty.NORMAL,
                                                m == GameMode.TOURNAMENT
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint)
                                    ) {
                                        Text("${size.totalTiles} Tiles", color = MidnightObsidian, fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            onStartMode(
                                                size,
                                                m,
                                                if (m == GameMode.TEAM) 3 else 2,
                                                if (m == GameMode.CHALLENGE) AiDifficulty.HARD else AiDifficulty.NORMAL,
                                                m == GameMode.TOURNAMENT
                                            )
                                        }
                                    ) {
                                        Text("${size.totalTiles} Tiles")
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

@Composable
fun CustomMatchCreatorScreen(
    onBack: () -> Unit,
    onStartCustom: (MatchConfig, Int, AiDifficulty) -> Unit
) {
    var config by remember { mutableStateOf(MatchConfig.presetStandard()) }
    var aiCount by remember { mutableIntStateOf(2) }
    var aiDiff by remember { mutableStateOf(AiDifficulty.NORMAL) }
    var snakeSlider by remember { mutableFloatStateOf(config.snakeCount.toFloat()) }
    var ladderSlider by remember { mutableFloatStateOf(config.ladderCount.toFloat()) }
    var trapFreq by remember { mutableFloatStateOf(config.trapFrequency) }
    var rewardFreq by remember { mutableFloatStateOf(config.rewardFrequency) }

    Scaffold(
        containerColor = MidnightObsidian,
        topBar = { SimpleTopBar("Custom Game Creator", onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Quick Presets", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val p = MatchConfig.presetStandard(config.boardSize).copy(hiddenBoard = config.hiddenBoard)
                    config = p; snakeSlider = p.snakeCount.toFloat(); ladderSlider = p.ladderCount.toFloat()
                    trapFreq = p.trapFrequency; rewardFreq = p.rewardFrequency
                }) { Text("Standard") }
                OutlinedButton(onClick = {
                    val p = MatchConfig.presetAdvanced(config.boardSize).copy(hiddenBoard = config.hiddenBoard)
                    config = p; snakeSlider = p.snakeCount.toFloat(); ladderSlider = p.ladderCount.toFloat()
                    trapFreq = p.trapFrequency; rewardFreq = p.rewardFrequency
                }) { Text("Advanced") }
                OutlinedButton(onClick = {
                    val p = MatchConfig.presetChaos(config.boardSize).copy(hiddenBoard = config.hiddenBoard)
                    config = p; snakeSlider = p.snakeCount.toFloat(); ladderSlider = p.ladderCount.toFloat()
                    trapFreq = p.trapFrequency; rewardFreq = p.rewardFrequency
                }) { Text("Random Chaos") }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalIndigo),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hidden Board (Mystery Mode)", fontWeight = FontWeight.Bold, color = ElectricCyan)
                        Text(
                            if (config.hiddenBoard) "ON: Snakes, ladders, traps & rewards reveal only when landed on." else "OFF: Classic visible board with all paths shown.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = config.hiddenBoard,
                        onCheckedChange = { config = config.copy(hiddenBoard = it) }
                    )
                }
            }

            Text("Board Size & Theme", style = MaterialTheme.typography.titleMedium)
            BoardSizeSelector(
                selectedSize = config.boardSize,
                onSelect = { size ->
                    config = config.copy(boardSize = size)
                    snakeSlider = size.defaultSnakeCount().toFloat()
                    ladderSlider = size.defaultLadderCount().toFloat()
                },
                testTagPrefix = "custom_size"
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BoardTheme.entries.forEach { t ->
                    FilterChip(selected = config.theme == t, onClick = { config = config.copy(theme = t) }, label = { Text(t.displayName) })
                }
            }

            Text("Dice Type", style = MaterialTheme.typography.titleMedium)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DiceType.entries.forEach { d ->
                    FilterChip(selected = config.diceType == d, onClick = { config = config.copy(diceType = d) }, label = { Text(d.displayName) })
                }
            }

            val maxLinks = config.boardSize.maxSliderLinks().toFloat()
            Text("Snakes: ${snakeSlider.roundToInt()}", style = MaterialTheme.typography.bodyLarge)
            Slider(value = snakeSlider.coerceIn(2f, maxLinks), onValueChange = { snakeSlider = it }, valueRange = 2f..maxLinks)

            Text("Ladders: ${ladderSlider.roundToInt()}", style = MaterialTheme.typography.bodyLarge)
            Slider(value = ladderSlider.coerceIn(2f, maxLinks), onValueChange = { ladderSlider = it }, valueRange = 2f..maxLinks)

            Text("Trap Density: ${(trapFreq * 100).roundToInt()}%", style = MaterialTheme.typography.bodyLarge)
            Slider(value = trapFreq, onValueChange = { trapFreq = it }, valueRange = 0.04f..0.28f)

            Text("Reward Density: ${(rewardFreq * 100).roundToInt()}%", style = MaterialTheme.typography.bodyLarge)
            Slider(value = rewardFreq, onValueChange = { rewardFreq = it }, valueRange = 0.04f..0.28f)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Hidden Traps")
                Switch(checked = config.hiddenTraps, onCheckedChange = { config = config.copy(hiddenTraps = it) })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Exact-Finish Rule")
                Switch(checked = config.exactFinish, onCheckedChange = { config = config.copy(exactFinish = it) })
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Environmental Events")
                Switch(checked = config.environmentalEvents, onCheckedChange = { config = config.copy(environmentalEvents = it) })
            }

            Text("AI Opponents ($aiCount) & Difficulty", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..3).forEach { c ->
                    FilterChip(selected = aiCount == c, onClick = { aiCount = c }, label = { Text("$c AI") })
                }
                AiDifficulty.entries.forEach { d ->
                    FilterChip(selected = aiDiff == d, onClick = { aiDiff = d }, label = { Text(d.name) })
                }
            }

            Button(
                onClick = {
                    onStartCustom(
                        config.copy(
                            snakeCount = snakeSlider.roundToInt(),
                            ladderCount = ladderSlider.roundToInt(),
                            trapFrequency = trapFreq,
                            rewardFrequency = rewardFreq,
                            randomizationLevel = RandomizationLevel.DYNAMIC,
                            seed = System.currentTimeMillis()
                        ),
                        aiCount,
                        aiDiff
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = AmberGold)
            ) {
                Text("Create & Play Custom Match", color = MidnightObsidian, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun HowToPlayContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Mystery Board & Core Rules", style = MaterialTheme.typography.headlineSmall, color = AmberGold)
        Text(
            "• By default, snakes, ladders, traps & rewards are hidden under mystery tiles until a player lands on them or scans ahead with Trap Scanner.\n" +
                "• Tap or flick the interactive 3D dice to launch it across the board (1–50, 1–100, and Extended Levels 1–150 up to 1–300). Rolling a 6 grants a bonus turn!\n" +
                "• Ladders & Rewards lift you forward or grant shields & power-ups.\n" +
                "• Snakes & Traps knock you backward, freeze, or steal items unless blocked by Shield, Immunity, or Counterattack.",
            style = MaterialTheme.typography.bodyLarge
        )

        Text("15 Negative Traps", style = MaterialTheme.typography.titleMedium, color = CoralCrimson)
        TrapType.entries.forEach {
            Text("• ${it.label} (${it.shortCode}): ${it.description}", style = MaterialTheme.typography.bodyMedium)
        }

        Text("15 Positive Rewards", style = MaterialTheme.typography.titleMedium, color = EmeraldMint)
        RewardType.entries.forEach {
            Text("• ${it.label} (${it.shortCode}): ${it.description}", style = MaterialTheme.typography.bodyMedium)
        }

        Text("8 Special Tiles", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
        SpecialTileType.entries.forEach {
            Text("• ${it.label} (${it.shortCode}): ${it.description}", style = MaterialTheme.typography.bodyMedium)
        }

        Text("11 Tactical Power-Ups", style = MaterialTheme.typography.titleMedium, color = AmberGold)
        PowerUpType.entries.forEach {
            Text("• ${it.displayName} (CD ${it.cooldownTurns}t): ${it.description}", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun HowToPlayScreen(
    onBack: () -> Unit,
    onTutorialComplete: (() -> Unit)? = null
) {
    val steps = remember {
        listOf(
            "1. Tap or Flick the 3D Die" to "There is no Roll button — tap or flick the dice tray directly. Flick velocity controls where the die bounces across the table, while rolls stay strictly fair.",
            "2. Climb Ladders & Dodge Snakes" to "Land at a ladder's base to surge upward. Landing on a snake's head slides you down unless protected by a Shield, Immunity, or Counterattack.",
            "3. Mystery Board Fog-of-War" to "When Mystery Mode is ON, hidden snakes, ladders, traps & rewards reveal dramatically when someone lands on them — or when you use a Trap Scanner!",
            "4. Extended Levels (50–300 Tiles)" to "Play crisp 50-tile sprints, classic 100-tile matches, or grand marathons up to 300 tiles with pinch-to-zoom, drag panning, and the tactical minimap.",
            "5. Power-Ups & Strategy" to "Collect shields, freeze, double dice, teleport, rescue rope, and more from treasure tiles. Check AI personalities and mode rules before every match.",
            "6. Offline, Pass & Play, Bluetooth & Online" to "Unfinished offline matches auto-save safely. Pass & Play hides the board between turns. Host nearby over Bluetooth (2–4 players) or sign in for online rooms."
        )
    }
    var stepIndex by remember { mutableIntStateOf(0) }
    var showFullEncyclopedia by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MidnightObsidian,
        topBar = { SimpleTopBar("Interactive Tutorial & Rules", onBack) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            if (!showFullEncyclopedia) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val (title, body) = steps[stepIndex]
                    Card(
                        colors = CardDefaults.cardColors(containerColor = RoyalIndigo),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.5.dp, AmberGold.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Step ${stepIndex + 1} of ${steps.size}", style = MaterialTheme.typography.labelLarge, color = ElectricCyan)
                            Text(title, style = MaterialTheme.typography.headlineSmall, color = AmberGold, fontWeight = FontWeight.Bold)
                            Text(body, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (stepIndex > 0) stepIndex-- else showFullEncyclopedia = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (stepIndex > 0) "Previous" else "Skip Tutorial")
                        }
                        Button(
                            onClick = {
                                if (stepIndex < steps.lastIndex) {
                                    stepIndex++
                                } else {
                                    onTutorialComplete?.invoke()
                                    showFullEncyclopedia = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (stepIndex < steps.lastIndex) "Next Tip" else "Finish", color = MidnightObsidian, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = {
                        stepIndex = 0
                        showFullEncyclopedia = false
                    }) { Text("Replay Tutorial") }
                }
                HowToPlayContent(modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
fun SimpleTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Text(title, style = MaterialTheme.typography.headlineSmall)
    }
}

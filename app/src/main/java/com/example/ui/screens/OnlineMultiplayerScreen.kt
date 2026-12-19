package com.example.ui.screens

import android.content.Intent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.AppReleaseConfigDoc
import com.example.data.remote.MatchPresenceDoc
import com.example.data.remote.OnlineMatchDoc
import com.example.data.remote.OnlineMultiplayerRepository
import com.example.data.remote.UiState
import com.example.distribution.AppDistributionHelper
import com.example.game.engine.BoardSize
import com.example.game.engine.BoardTheme
import com.example.game.engine.GameMode
import com.example.game.engine.PlayerState
import com.example.ui.components.BoardSizeSelector
import com.example.ui.components.FreeRoaming3DDiceOverlay
import com.example.ui.components.GameBoardCanvas
import com.example.ui.components.GameStatusBadge
import com.example.ui.components.GoogleSignInCard
import com.example.ui.components.ObsidianBoardCard
import com.example.ui.components.RollActionTrigger
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MidnightObsidian
import com.example.ui.theme.RoyalIndigo
import com.example.ui.theme.SlateElevated
import com.example.ui.theme.SlateSurface
import com.example.ui.viewmodel.CloudSessionViewModel
import kotlinx.coroutines.delay

@Composable
fun OnlineMultiplayerScreen(
    cloudVm: CloudSessionViewModel?,
    reducedMotion: Boolean,
    onDiceRollAudio: (Int) -> Unit = {},
    onTurnReadyAudio: () -> Unit = {},
    onUiClick: () -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    if (onBack != null) {
        Scaffold(
            containerColor = MidnightObsidian,
            topBar = { SimpleTopBar("Online Multiplayer", onBack) }
        ) { padding ->
            OnlineMultiplayerContent(
                cloudVm = cloudVm,
                reducedMotion = reducedMotion,
                onDiceRollAudio = onDiceRollAudio,
                onTurnReadyAudio = onTurnReadyAudio,
                onUiClick = onUiClick,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding()
            )
        }
    } else {
        OnlineMultiplayerContent(
            cloudVm = cloudVm,
            reducedMotion = reducedMotion,
            onDiceRollAudio = onDiceRollAudio,
            onTurnReadyAudio = onTurnReadyAudio,
            onUiClick = onUiClick,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun OnlineMultiplayerContent(
    cloudVm: CloudSessionViewModel?,
    reducedMotion: Boolean,
    onDiceRollAudio: (Int) -> Unit = {},
    onTurnReadyAudio: () -> Unit = {},
    onUiClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (cloudVm == null) {
        Column(
            modifier = modifier.padding(16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            GoogleSignInCard(
                title = "Sign In for Online Multiplayer",
                subtitle = "Join public or private rooms with 6-character codes, Mystery Board sync, in-game chat, and verified ranked leaderboards."
            )
        }
        return
    }

    val activeMatch by cloudVm.activeOnlineMatch.collectAsStateWithLifecycle()
    val messages by cloudVm.activeMatchMessages.collectAsStateWithLifecycle()
    val presenceList by cloudVm.activeMatchPresence.collectAsStateWithLifecycle()
    val myActiveMatches by cloudVm.myActiveMatches.collectAsStateWithLifecycle()
    val publicRoomsState by cloudVm.publicRooms.collectAsStateWithLifecycle()
    val latestRelease by cloudVm.latestRelease.collectAsStateWithLifecycle()
    val banner by cloudVm.statusBanner.collectAsStateWithLifecycle()

    if (activeMatch != null) {
        ActiveOnlineRoomView(
            match = activeMatch!!,
            messages = messages,
            presenceList = presenceList,
            latestRelease = latestRelease,
            currentUid = cloudVm.currentUserId,
            reducedMotion = reducedMotion,
            banner = banner,
            cloudVm = cloudVm,
            onDiceRollAudio = onDiceRollAudio,
            onTurnReadyAudio = onTurnReadyAudio,
            onUiClick = onUiClick,
            modifier = modifier
        )
    } else {
        LobbyBrowserView(
            myActiveMatches = myActiveMatches,
            publicRoomsState = publicRoomsState,
            latestRelease = latestRelease,
            banner = banner,
            cloudVm = cloudVm,
            modifier = modifier
        )
    }
}

@Composable
private fun LobbyBrowserView(
    myActiveMatches: List<OnlineMatchDoc>,
    publicRoomsState: UiState<List<OnlineMatchDoc>>,
    latestRelease: AppReleaseConfigDoc?,
    banner: String?,
    cloudVm: CloudSessionViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prof = (cloudVm.userProfile.collectAsStateWithLifecycle().value as? UiState.Success)?.data
    var roomCodeInput by remember { mutableStateOf("") }
    var boardSize by remember { mutableStateOf(BoardSize.EASY_50) }
    var gameMode by remember { mutableStateOf(GameMode.CLASSIC) }
    var boardTheme by remember { mutableStateOf(BoardTheme.CLASSIC_WOOD) }
    var isPublic by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!banner.isNullOrBlank()) {
            Surface(color = SlateSurface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(banner, color = AmberGold, modifier = Modifier.padding(12.dp))
            }
        }

        // Reconnect banner if player disconnected / backed out of an active room
        if (myActiveMatches.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SlateElevated),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.border(1.5.dp, EmeraldMint.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Wifi, contentDescription = null, tint = EmeraldMint)
                        Text("Active Matches to Reconnect", style = MaterialTheme.typography.titleMedium, color = EmeraldMint)
                    }
                    myActiveMatches.forEach { m ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Room ${m.roomCode} • ${m.gameStatus.uppercase()}", fontWeight = FontWeight.Bold, color = AmberGold)
                                Text("${m.boardSize} Tiles • ${m.playerIds.size}/4 Players • Turn ${m.turnNumber}", style = MaterialTheme.typography.labelSmall)
                            }
                            Button(
                                onClick = { cloudVm.reconnectToMatch(m.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint)
                            ) {
                                Text("Reconnect", color = MidnightObsidian, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        ObsidianBoardCard(accent = AmberGold, elevated = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Create Friends / Online Room", style = MaterialTheme.typography.titleMedium, color = AmberGold, fontWeight = FontWeight.Bold)
                GameStatusBadge(text = if (isPublic) "PUBLIC" else "PRIVATE", accent = if (isPublic) EmeraldMint else AmberGold)
            }
            BoardSizeSelector(
                selectedSize = boardSize,
                onSelect = { boardSize = it },
                testTagPrefix = "online_size"
            )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(GameMode.CLASSIC, GameMode.ADVENTURE, GameMode.CHAOS, GameMode.SURVIVAL, GameMode.SPEED_RACE).forEach { m ->
                        FilterChip(selected = gameMode == m, onClick = { gameMode = m }, label = { Text(m.displayName) })
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BoardTheme.entries.forEach { t ->
                        FilterChip(selected = boardTheme == t, onClick = { boardTheme = t }, label = { Text(t.displayName) })
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(if (isPublic) "Public Room (Visible in Lobby)" else "Private Room (Invite Code Only)")
                        Text("Supports 2–4 friends with real-time sync.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = isPublic, onCheckedChange = { isPublic = it })
                }
                Button(
                    onClick = {
                        cloudVm.createOnlineRoom(boardSize, gameMode, boardTheme, isPublic)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("create_online_room_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint)
                ) {
                    Text("Create Room", color = MidnightObsidian, fontWeight = FontWeight.Bold)
                }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = RoyalIndigo),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.border(1.dp, ElectricCyan.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Join by Room Code", style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = roomCodeInput,
                        onValueChange = { roomCodeInput = it.uppercase().take(6) },
                        label = { Text("6-Char Code") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { cloudVm.joinByCode(roomCodeInput) },
                        enabled = roomCodeInput.length == 6,
                        modifier = Modifier.testTag("join_room_code_button")
                    ) {
                        Text("Join")
                    }
                }
                OutlinedButton(
                    onClick = {
                        AppDistributionHelper.shareInviteText(
                            context = context,
                            apkUrl = latestRelease?.apkUrl,
                            publicPlayerId = prof?.publicPlayerId
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Invite Friends via WhatsApp / Share")
                }
            }
        }

        Text("Public Rooms", style = MaterialTheme.typography.titleMedium)
        when (publicRoomsState) {
            is UiState.Loading -> CircularProgressIndicator()
            is UiState.Error -> Text(publicRoomsState.message, color = MaterialTheme.colorScheme.error)
            is UiState.Success -> {
                if (publicRoomsState.data.isEmpty()) {
                    Text("No open public rooms right now. Create one above!", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    publicRoomsState.data.forEach { room ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SlateSurface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Room ${room.roomCode}", fontWeight = FontWeight.Bold, color = AmberGold)
                                    Text(
                                        "${room.boardSize} Tiles • ${room.playerIds.size}/4 Players",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                Button(onClick = { cloudVm.joinPublicRoom(room.id) }) {
                                    Text("Join")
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
private fun ActiveOnlineRoomView(
    match: OnlineMatchDoc,
    messages: List<com.example.data.remote.MatchChatMessage>,
    presenceList: List<MatchPresenceDoc>,
    latestRelease: AppReleaseConfigDoc?,
    currentUid: String,
    reducedMotion: Boolean,
    banner: String?,
    cloudVm: CloudSessionViewModel,
    onDiceRollAudio: (Int) -> Unit,
    onTurnReadyAudio: () -> Unit,
    onUiClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repo = remember(context) { OnlineMultiplayerRepository(context) }
    val prof = (cloudVm.userProfile.collectAsStateWithLifecycle().value as? UiState.Success)?.data
    val diceSkinId = prof?.selectedDiceSkin ?: "IVORY_GOLD"
    var chatInput by remember { mutableStateOf("") }
    var showOnlineDice by remember { mutableStateOf(false) }
    var localDiceImpulse by remember { mutableStateOf(0f to -1f) }
    var diceLaunchNonce by remember { mutableIntStateOf(0) }
    var lastSeenTurn by remember(match.id) { mutableIntStateOf(match.turnNumber.toInt()) }
    var lastTurnPlayerId by remember(match.id) { mutableStateOf<String?>(null) }
    var copiedNotice by remember { mutableStateOf<String?>(null) }

    // Periodic live presence heartbeat while inside the room
    LaunchedEffect(match.id, match.playerIds.size) {
        while (true) {
            cloudVm.sendPresenceHeartbeat(true)
            delay(12_000L)
        }
    }

    DisposableEffect(match.id) {
        onDispose {
            cloudVm.sendPresenceHeartbeat(false)
        }
    }

    LaunchedEffect(match.gameStatus, match.id) {
        if (match.gameStatus == "finished") {
            cloudVm.claimVerifiedWinIfFinished(match)
        }
    }

    LaunchedEffect(match.turnNumber) {
        val turn = match.turnNumber.toInt()
        if (turn > lastSeenTurn && match.lastDiceRoll > 0L) {
            lastSeenTurn = turn
            showOnlineDice = true
            onDiceRollAudio(match.lastDiceRoll.toInt())
            delay(if (reducedMotion) 450L else 1250L)
            showOnlineDice = false
            localDiceImpulse = 0f to -1f
        } else {
            lastSeenTurn = turn
        }
    }

    val currentTurnUid = match.playerIds.getOrNull(match.currentTurnIndex.toInt())
    LaunchedEffect(currentTurnUid, match.gameStatus) {
        if (match.gameStatus == "playing" && currentTurnUid == currentUid && lastTurnPlayerId != currentUid) {
            onTurnReadyAudio()
        }
        lastTurnPlayerId = currentTurnUid
    }

    val isHost = match.hostId == currentUid
    val isReady = currentUid in match.readyPlayerIds
    val nowSec = System.currentTimeMillis() / 1000L
    val presenceByUid = remember(presenceList) { presenceList.associateBy { it.userId } }
    fun isPlayerOnline(uid: String): Boolean {
        if (uid == currentUid) return true
        val p = presenceByUid[uid] ?: return false
        val seenSec = p.lastSeenAt?.seconds ?: 0L
        return p.online && (nowSec - seenSec) <= 45L
    }

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Room Code: ${match.roomCode}", style = MaterialTheme.typography.titleMedium, color = AmberGold)
                    Text("Status: ${match.gameStatus.uppercase()} • ${match.gameMode} • Turn ${match.turnNumber}", style = MaterialTheme.typography.labelSmall)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        AppDistributionHelper.copyToClipboard(context, "Room Code", match.roomCode)
                        copiedNotice = "Copied room code ${match.roomCode}!"
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy room code")
                    }
                    IconButton(onClick = {
                        AppDistributionHelper.shareInviteText(
                            context = context,
                            roomCode = match.roomCode,
                            apkUrl = latestRelease?.apkUrl
                        )
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Invite friends to room")
                    }
                    OutlinedButton(onClick = { cloudVm.leaveOnlineRoom() }) {
                        Text("Leave")
                    }
                }
            }

            val topNotice = copiedNotice ?: banner
            if (!topNotice.isNullOrBlank()) {
                Text(topNotice, color = AmberGold, style = MaterialTheme.typography.bodyMedium)
            }

            if (match.gameStatus == "waiting") {
                Card(colors = CardDefaults.cardColors(containerColor = RoyalIndigo)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Players (${match.playersState.size}/4) • Waiting Room", style = MaterialTheme.typography.titleMedium)
                        match.playersState.forEach { p ->
                            val pUid = p["uid"] as? String ?: ""
                            val pName = p["name"] as? String ?: "Player"
                            val pId = p["publicId"] as? String ?: ""
                            val pReady = pUid in match.readyPlayerIds
                            val pOnline = isPlayerOnline(pUid)
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(if (pOnline) EmeraldMint else AmberGold)
                                    )
                                    Text("$pName ($pId)")
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (pReady) Icon(Icons.Default.CheckCircle, contentDescription = "Ready", tint = EmeraldMint)
                                    Text(
                                        text = when {
                                            !pOnline -> "Reconnecting"
                                            pReady -> "Online • Ready"
                                            else -> "Online • Waiting"
                                        },
                                        color = if (pReady && pOnline) EmeraldMint else AmberGold,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                AppDistributionHelper.shareInviteText(
                                    context = context,
                                    roomCode = match.roomCode,
                                    apkUrl = latestRelease?.apkUrl
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Invite Friends via WhatsApp / Share")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { cloudVm.toggleReady() }, modifier = Modifier.weight(1f)) {
                                Text(if (isReady) "Unready" else "Ready Up")
                            }
                            if (isHost) {
                                Button(
                                    onClick = { cloudVm.startOnlineMatch() },
                                    enabled = match.playerIds.size >= 2 || match.publicRoom,
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint)
                                ) {
                                    Text("Start Match", color = MidnightObsidian, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            } else {
                val board = remember(match.boardSnakes, match.boardLadders, match.boardSpecials, match.boardSize) {
                    repo.decodeBoardConfig(match)
                }
                val theme = BoardTheme.entries.firstOrNull { it.name == match.themeId } ?: BoardTheme.CLASSIC_WOOD
                val players = match.playersState.mapIndexed { idx, p ->
                    PlayerState(
                        id = p["uid"] as? String ?: "p_$idx",
                        name = p["name"] as? String ?: "Player ${idx + 1}",
                        isHuman = true,
                        colorIndex = (p["colorIndex"] as? Number)?.toInt() ?: idx,
                        position = (p["position"] as? Number)?.toInt() ?: 1
                    )
                }
                val revealedSet = remember(match.playersState) {
                    match.playersState.flatMap { p ->
                        (p["revealedTiles"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty()
                    }.toSet()
                }
                val turnIdx = match.currentTurnIndex.toInt().coerceIn(0, (players.size - 1).coerceAtLeast(0))
                val activePlayer = players.getOrNull(turnIdx)
                val isMyTurn = activePlayer?.id == currentUid && match.gameStatus == "playing"
                val activePlayerOnline = activePlayer?.id?.let { isPlayerOnline(it) } ?: true

                // Compact live presence strip
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    players.forEachIndexed { idx, pl ->
                        val online = isPlayerOnline(pl.id)
                        val isTurn = idx == turnIdx && match.gameStatus == "playing"
                        Surface(
                            color = if (isTurn) SlateElevated else RoyalIndigo,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.border(
                                1.dp,
                                if (isTurn) AmberGold else Color.White.copy(alpha = 0.12f),
                                RoundedCornerShape(10.dp)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (online) EmeraldMint else CoralCrimson)
                                )
                                Text(
                                    text = "${pl.name} (#${pl.position})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isTurn) AmberGold else Color.White
                                )
                            }
                        }
                    }
                }

                GameBoardCanvas(
                    board = board,
                    theme = theme,
                    players = players,
                    currentPlayerId = activePlayer?.id ?: "",
                    hiddenBoard = true,
                    revealedHiddenTiles = revealedSet,
                    reducedMotion = reducedMotion
                )

                Surface(color = SlateSurface, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(match.lastEventText, color = AmberGold, modifier = Modifier.padding(10.dp))
                }

                if (match.gameStatus == "finished") {
                    val winnerName = players.firstOrNull { it.id == match.winnerId }?.name ?: "Winner"
                    Card(colors = CardDefaults.cardColors(containerColor = SlateSurface), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("$winnerName Won Ranked Match!", style = MaterialTheme.typography.titleMedium, color = EmeraldMint)
                            if (isHost) {
                                Button(onClick = { cloudVm.requestRematch() }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Rematch")
                                }
                            }
                        }
                    }
                } else {
                    RollActionTrigger(
                        isRolling = showOnlineDice,
                        lastValues = if (match.lastDiceRoll > 0) listOf(match.lastDiceRoll.toInt()) else emptyList(),
                        enabled = isMyTurn,
                        label = if (isMyTurn) "ROLL ONLINE DICE" else "WAITING FOR ${activePlayer?.name?.uppercase() ?: "PLAYER"}",
                        diceSkinId = diceSkinId,
                        boardTheme = theme,
                        reducedMotion = reducedMotion,
                        modifier = Modifier.fillMaxWidth(),
                        onRollClick = {
                            localDiceImpulse = 0f to -1f
                            diceLaunchNonce += 1
                            cloudVm.rollOnlineTurn()
                        },
                        onRollWithImpulse = { vx, vy ->
                            localDiceImpulse = vx to vy
                            diceLaunchNonce += 1
                            cloudVm.rollOnlineTurn()
                        }
                    )
                    if (isHost && !activePlayerOnline && players.size >= 2) {
                        OutlinedButton(
                            onClick = { cloudVm.skipDisconnectedTurn() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pass Disconnected Player's Turn")
                        }
                    }
                }
            }

            // Chat & Emoji Reactions
            Card(colors = CardDefaults.cardColors(containerColor = RoyalIndigo), shape = RoundedCornerShape(16.dp)) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Match Chat & Reactions", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("🔥", "😂", "👏", "🐍", "🪜", "GG!").forEach { reaction ->
                            Surface(
                                color = SlateSurface,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.clickable {
                                    onUiClick()
                                    cloudVm.sendChat(reaction, isEmoji = true)
                                }
                            ) {
                                Text(reaction, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                    }
                    messages.takeLast(8).forEach { msg ->
                        Text("${msg.senderName}: ${msg.text}", style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = chatInput,
                            onValueChange = { chatInput = it.take(160) },
                            placeholder = { Text("Send message...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        IconButton(onClick = {
                            if (chatInput.isNotBlank()) {
                                cloudVm.sendChat(chatInput, isEmoji = false)
                                chatInput = ""
                            }
                        }) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send chat")
                        }
                    }
                }
            }
        }

        FreeRoaming3DDiceOverlay(
            visible = showOnlineDice,
            values = listOf(match.lastDiceRoll.toInt().coerceIn(1, 6)),
            diceSkinId = diceSkinId,
            boardTheme = BoardTheme.entries.firstOrNull { it.name == match.themeId } ?: BoardTheme.CLASSIC_WOOD,
            isBonusBurst = match.lastDiceRoll == 6L,
            reducedMotion = reducedMotion,
            launchImpulse = localDiceImpulse,
            launchNonce = diceLaunchNonce,
            modifier = Modifier.fillMaxSize()
        )
    }
}

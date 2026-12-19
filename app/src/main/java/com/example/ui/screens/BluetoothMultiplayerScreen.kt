package com.example.ui.screens

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothSearching
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bluetooth.BluetoothMultiplayerManager
import com.example.bluetooth.BtRole
import com.example.ui.components.BoardSizeSelector
import com.example.ui.components.FreeRoaming3DDiceOverlay
import com.example.ui.components.GameBoardCanvas
import com.example.ui.components.GameStatusBadge
import com.example.ui.components.ObsidianBoardCard
import com.example.ui.components.RollActionTrigger
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MidnightObsidian
import com.example.ui.theme.PlayerColors
import com.example.ui.theme.RoyalIndigo
import com.example.ui.theme.SlateElevated
import com.example.ui.viewmodel.OfflineAppViewModel

private fun requiredBluetoothPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_ADVERTISE
        )
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

@Composable
fun BluetoothMultiplayerScreen(
    offlineVm: OfflineAppViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val guest by offlineVm.guestProfile.collectAsStateWithLifecycle()
    val settings by offlineVm.settings.collectAsStateWithLifecycle()

    val manager = remember(context) {
        BluetoothMultiplayerManager(
            context = context,
            onTurnAudio = { rolled, rm -> offlineVm.playOnlineDiceSequence(rolled, rm) },
            onTurnReady = { offlineVm.playOnlineTurnNotification() }
        )
    }
    val btState by manager.state.collectAsStateWithLifecycle()

    var permissionsGranted by remember {
        mutableStateOf(
            requiredBluetoothPermissions().all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        )
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = requiredBluetoothPermissions().all { results[it] == true }
        permissionsGranted = allGranted
        permissionDeniedOnce = !allGranted
        manager.refreshAdapterState()
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        manager.refreshAdapterState()
    }

    val discoverableLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { }

    LaunchedEffect(guest?.username, guest?.selectedPiece, guest?.selectedDiceSkin, settings.reducedMotion) {
        manager.setLocalIdentity(
            name = guest?.username ?: "Player",
            pieceId = guest?.selectedPiece ?: "CROWN",
            diceSkinId = guest?.selectedDiceSkin ?: "IVORY_GOLD",
            reducedMotionFlag = settings.reducedMotion
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            manager.release()
        }
    }

    BackHandler {
        manager.stopAll()
        onBack()
    }

    Scaffold(
        containerColor = MidnightObsidian,
        topBar = { SimpleTopBar("Bluetooth Nearby Play", { manager.stopAll(); onBack() }) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
        ) {
            val activeMatch = btState.matchState

            if (activeMatch == null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Status / Role Header
                    ObsidianBoardCard(accent = if (btState.isConnected) EmeraldMint else ElectricCyan, elevated = true) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = when {
                                        btState.isConnected -> Icons.Default.BluetoothConnected
                                        btState.isScanning -> Icons.Default.BluetoothSearching
                                        else -> Icons.Default.Bluetooth
                                    },
                                    contentDescription = "Bluetooth status",
                                    tint = if (btState.isConnected) EmeraldMint else ElectricCyan,
                                    modifier = Modifier.size(28.dp)
                                )
                                Column {
                                    Text(
                                        text = "Nearby Play (2–4 Players)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = AmberGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = btState.statusText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            GameStatusBadge(
                                text = when {
                                    !btState.isBluetoothSupported -> "UNAVAILABLE"
                                    !permissionsGranted -> "PERMISSION"
                                    btState.role == BtRole.HOST -> "HOST"
                                    btState.role == BtRole.CLIENT -> "JOIN"
                                    else -> "OFFLINE"
                                },
                                accent = if (btState.isConnected) EmeraldMint else AmberGold
                            )
                        }

                        if (!btState.isBluetoothSupported) {
                            Text(
                                text = "This device does not report a Bluetooth adapter. You can still play Pass & Play on one phone or Online Rooms.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CoralCrimson
                            )
                        } else if (!permissionsGranted) {
                            val isApi31Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                            Text(
                                text = when {
                                    isApi31Plus && permissionDeniedOnce ->
                                        "Nearby Devices permissions are needed on Android 12+ to scan, advertise, and connect over Bluetooth."
                                    isApi31Plus ->
                                        "Allow Nearby Devices (BLUETOOTH_SCAN, BLUETOOTH_CONNECT, BLUETOOTH_ADVERTISE) to host or join a local match."
                                    permissionDeniedOnce ->
                                        "Location permission is required by Android 7–11 to discover nearby Bluetooth devices. Paired devices can still connect."
                                    else ->
                                        "On Android 7–11, allow Location permission so this device can scan for nearby Bluetooth hosts."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { permLauncher.launch(requiredBluetoothPermissions()) },
                                colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("bt_request_permissions_button")
                            ) {
                                Text(
                                    text = if (isApi31Plus) "Grant Nearby Devices Access" else "Grant Bluetooth Scan Access",
                                    color = MidnightObsidian,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else if (!btState.isBluetoothEnabled) {
                            Button(
                                onClick = {
                                    runCatching {
                                        enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("bt_enable_button")
                            ) {
                                Text("Turn On Bluetooth", color = MidnightObsidian, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (btState.isBluetoothSupported && permissionsGranted && btState.isBluetoothEnabled) {
                        // Primary Host / Join Action Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    offlineVm.playUiClick()
                                    manager.startHosting()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (btState.role == BtRole.HOST) EmeraldMint else AmberGold
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("bt_host_button")
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, tint = MidnightObsidian, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Host Room", color = MidnightObsidian, fontWeight = FontWeight.ExtraBold)
                            }
                            Button(
                                onClick = {
                                    offlineVm.playUiClick()
                                    manager.startDiscovery()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("bt_scan_button")
                            ) {
                                Icon(Icons.Default.Radar, contentDescription = null, tint = MidnightObsidian, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Join Nearby", color = MidnightObsidian, fontWeight = FontWeight.ExtraBold)
                            }
                        }

                        // Host Configuration Lobby
                        if (btState.role == BtRole.HOST) {
                            ObsidianBoardCard(accent = EmeraldMint) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Host Lobby (${btState.seats.size}/4)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = EmeraldMint,
                                        fontWeight = FontWeight.Bold
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val discIntent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                                                putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 180)
                                            }
                                            discoverableLauncher.launch(discIntent)
                                        },
                                        modifier = Modifier.testTag("bt_discoverable_button")
                                    ) {
                                        Text("Make Discoverable")
                                    }
                                }

                                Text("Board Size", style = MaterialTheme.typography.labelLarge, color = AmberGold)
                                BoardSizeSelector(
                                    selectedSize = btState.boardSize,
                                    onSelect = { manager.updateHostMatchOptions(it, btState.hiddenBoard) },
                                    testTagPrefix = "bt_size"
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Mystery Board (Fog of War)", fontWeight = FontWeight.SemiBold, color = ElectricCyan)
                                        Text(
                                            "Host syncs revealed tiles strictly to all players.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = btState.hiddenBoard,
                                        onCheckedChange = { manager.updateHostMatchOptions(btState.boardSize, it) }
                                    )
                                }

                                SeatList(btState.seats)

                                Button(
                                    onClick = { manager.startHostMatch() },
                                    enabled = btState.seats.size >= 2,
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("bt_start_match_button")
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MidnightObsidian)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (btState.seats.size >= 2) "Start Bluetooth Match" else "Waiting for Players (${btState.seats.size}/2 min)",
                                        color = MidnightObsidian,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }

                        // Client Discovery & Connected Lobby
                        if (btState.role == BtRole.CLIENT) {
                            if (btState.isConnected && btState.seats.isNotEmpty()) {
                                ObsidianBoardCard(accent = EmeraldMint) {
                                    Text(
                                        text = "Connected Lobby (${btState.seats.size}/4) • You are Seat ${btState.localSeatIndex + 1}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = EmeraldMint
                                    )
                                    Text(
                                        text = "Board: ${btState.boardSize.totalTiles} tiles • Mystery Mode: ${if (btState.hiddenBoard) "ON" else "OFF"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    SeatList(btState.seats)
                                }
                            } else {
                                ObsidianBoardCard(accent = ElectricCyan) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Nearby & Paired Devices",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = ElectricCyan
                                        )
                                        if (btState.isScanning || btState.isConnecting) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ElectricCyan)
                                        }
                                    }
                                    if (btState.discoveredDevices.isEmpty()) {
                                        Text(
                                            text = "No devices listed yet. Ask the host to tap 'Host Room' and 'Make Discoverable'.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        btState.discoveredDevices.forEach { dev ->
                                            Surface(
                                                color = MidnightObsidian.copy(alpha = 0.65f),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                                    .clickable(enabled = !btState.isConnecting) {
                                                        manager.connectToHost(dev.address)
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(12.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(dev.name, fontWeight = FontWeight.Bold, color = Color.White)
                                                        Text(dev.address, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                    GameStatusBadge(
                                                        text = if (dev.bonded) "PAIRED" else "NEARBY",
                                                        accent = if (dev.bonded) EmeraldMint else ElectricCyan
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Active Bluetooth Match View
                val currentPlayer = activeMatch.currentPlayer
                val isMyTurn = activeMatch.currentTurnIndex == btState.localSeatIndex && !activeMatch.isFinished
                val allRevealed = activeMatch.players.flatMap { it.revealedHiddenTiles }.toSet()

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        activeMatch.players.forEachIndexed { idx, p ->
                            val isTurn = idx == activeMatch.currentTurnIndex && !activeMatch.isFinished
                            val pColor = PlayerColors[p.colorIndex % PlayerColors.size]
                            Surface(
                                color = if (isTurn) SlateElevated else RoyalIndigo,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.border(
                                    1.2.dp,
                                    if (isTurn) pColor else Color.White.copy(alpha = 0.14f),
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
                                            .background(pColor)
                                    )
                                    Text(
                                        text = "${p.name} (#${p.position})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isTurn) pColor else Color.White
                                    )
                                }
                            }
                        }
                    }

                    GameBoardCanvas(
                        board = activeMatch.board,
                        theme = activeMatch.config.theme,
                        players = activeMatch.players,
                        currentPlayerId = currentPlayer.id,
                        hiddenBoard = activeMatch.config.hiddenBoard,
                        revealedHiddenTiles = allRevealed,
                        reducedMotion = settings.reducedMotion
                    )

                    if (!btState.lastEventBanner.isNullOrBlank()) {
                        Surface(
                            color = SlateElevated,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, AmberGold.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        ) {
                            Text(
                                text = btState.lastEventBanner.orEmpty(),
                                color = AmberGold,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (activeMatch.isFinished) {
                        val winner = activeMatch.players.firstOrNull { it.id == activeMatch.winnerId }?.name ?: "Winner"
                        ObsidianBoardCard(accent = EmeraldMint, elevated = true) {
                            Text(
                                text = "$winner Won Bluetooth Match!",
                                style = MaterialTheme.typography.titleMedium,
                                color = EmeraldMint,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (btState.role == BtRole.HOST) {
                                Button(
                                    onClick = { manager.requestRematch() },
                                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Rematch", color = MidnightObsidian, fontWeight = FontWeight.Bold)
                                }
                            }
                            OutlinedButton(
                                onClick = { manager.stopAll() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Leave Room")
                            }
                        }
                    } else {
                        RollActionTrigger(
                            isRolling = btState.isRollingAnim,
                            lastValues = btState.lastDiceValues,
                            enabled = isMyTurn,
                            label = if (isMyTurn) "YOUR TURN" else "WAITING FOR ${currentPlayer.name}",
                            diceSkinId = currentPlayer.diceSkinId,
                            boardTheme = btState.matchState?.config?.theme ?: com.example.game.engine.BoardTheme.CLASSIC_WOOD,
                            reducedMotion = settings.reducedMotion,
                            hapticsEnabled = settings.hapticsEnabled,
                            onRollClick = { manager.rollDice() },
                            onRollWithImpulse = { vx, vy -> manager.rollDice(vx, vy) }
                        )
                    }
                }
            }

            FreeRoaming3DDiceOverlay(
                visible = btState.isRollingAnim,
                values = btState.lastDiceValues.ifEmpty { listOf(6) },
                diceSkinId = btState.matchState?.currentPlayer?.diceSkinId ?: "IVORY_GOLD",
                boardTheme = btState.matchState?.config?.theme ?: com.example.game.engine.BoardTheme.CLASSIC_WOOD,
                isBonusBurst = btState.lastDiceValues.sum() == 6,
                reducedMotion = settings.reducedMotion,
                launchImpulse = btState.lastImpulse,
                launchNonce = btState.diceLaunchNonce,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun SeatList(seats: List<com.example.bluetooth.BluetoothProtocol.BtSeat>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        seats.forEach { s ->
            val color = PlayerColors[s.seatIndex % PlayerColors.size]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MidnightObsidian.copy(alpha = 0.55f))
                    .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(color)
                    )
                    Text(
                        text = "Seat ${s.seatIndex + 1}: ${s.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                GameStatusBadge(
                    text = if (s.isHost) "HOST" else s.pieceId,
                    accent = if (s.isHost) AmberGold else EmeraldMint
                )
            }
        }
    }
}

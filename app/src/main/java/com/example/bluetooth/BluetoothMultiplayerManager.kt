package com.example.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.game.engine.BoardSize
import com.example.game.engine.GameEngine
import com.example.game.engine.GameMatchState
import com.example.game.engine.GameMode
import com.example.game.engine.MatchConfig
import com.example.game.engine.PlayerSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

data class DiscoveredBtDevice(
    val name: String,
    val address: String,
    val bonded: Boolean
)

enum class BtRole { NONE, HOST, CLIENT }

data class BtUiState(
    val role: BtRole = BtRole.NONE,
    val isBluetoothSupported: Boolean = true,
    val isBluetoothEnabled: Boolean = false,
    val isScanning: Boolean = false,
    val isHosting: Boolean = false,
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val statusText: String = "Choose Host or Join Nearby to play over Bluetooth.",
    val localSeatIndex: Int = 0,
    val boardSize: BoardSize = BoardSize.CLASSIC_100,
    val hiddenBoard: Boolean = true,
    val gameMode: GameMode = GameMode.CLASSIC,
    val seats: List<BluetoothProtocol.BtSeat> = emptyList(),
    val discoveredDevices: List<DiscoveredBtDevice> = emptyList(),
    val matchState: GameMatchState? = null,
    val isRollingAnim: Boolean = false,
    val lastDiceValues: List<Int> = emptyList(),
    val lastImpulse: Pair<Float, Float> = 0f to -1f,
    val diceLaunchNonce: Int = 0,
    val lastEventBanner: String? = null
)

/**
 * Manages Bluetooth RFCOMM host/client sessions for 2–4 nearby players.
 * The host is strictly authoritative for seed generation, dice rolls, turn order,
 * and Mystery Board fog-of-war revealed tiles.
 */
@SuppressLint("MissingPermission")
class BluetoothMultiplayerManager(
    private val context: Context,
    private val onTurnAudio: (rolledValue: Int, reducedMotion: Boolean) -> Unit = { _, _ -> },
    private val onTurnReady: () -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val serviceUuid: UUID = UUID.fromString(BluetoothProtocol.SERVICE_UUID)

    private val localClientId = "bt_${UUID.randomUUID().toString().take(8)}"

    private val _state = MutableStateFlow(
        BtUiState(
            isBluetoothSupported = adapter != null,
            isBluetoothEnabled = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
        )
    )
    val state: StateFlow<BtUiState> = _state.asStateFlow()

    private var serverSocket: BluetoothServerSocket? = null
    private var acceptJob: Job? = null
    private var clientSocket: BluetoothSocket? = null
    private var clientWriter: BufferedWriter? = null
    private var clientReadJob: Job? = null
    private var receiverRegistered = false
    private var reducedMotion = false
    private val actionTracker = BluetoothProtocol.ProcessedActionTracker()

    private data class RemoteClient(
        val socket: BluetoothSocket,
        val writer: BufferedWriter,
        var seatIndex: Int = -1,
        var clientId: String = "",
        var readJob: Job? = null
    )

    private val connectedClients = CopyOnWriteArrayList<RemoteClient>()
    private var localProfileName = "Player 1"
    private var localPieceId = "CROWN"
    private var localDiceSkinId = "IVORY_GOLD"

    private val discoveryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    @Suppress("DEPRECATION")
                    val device: BluetoothDevice? = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    if (device != null && !device.address.isNullOrBlank()) {
                        val safeName = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Nearby Device"
                        val entry = DiscoveredBtDevice(
                            name = safeName,
                            address = device.address,
                            bonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
                        )
                        val existing = _state.value.discoveredDevices
                        if (existing.none { it.address == entry.address }) {
                            _state.value = _state.value.copy(discoveredDevices = existing + entry)
                        }
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _state.value = _state.value.copy(
                        isScanning = false,
                        statusText = if (_state.value.discoveredDevices.isEmpty()) {
                            "No nearby devices found. Ensure host tapped 'Make Discoverable'."
                        } else {
                            "Found ${_state.value.discoveredDevices.size} device(s). Tap one to join."
                        }
                    )
                }
            }
        }
    }

    fun refreshAdapterState() {
        _state.value = _state.value.copy(
            isBluetoothSupported = adapter != null,
            isBluetoothEnabled = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
        )
    }

    fun setLocalIdentity(name: String, pieceId: String, diceSkinId: String, reducedMotionFlag: Boolean) {
        localProfileName = name.trim().take(24).ifBlank { "Player" }
        localPieceId = pieceId.ifBlank { "CROWN" }
        localDiceSkinId = diceSkinId.ifBlank { "IVORY_GOLD" }
        reducedMotion = reducedMotionFlag
    }

    fun updateHostMatchOptions(boardSize: BoardSize, hiddenBoard: Boolean) {
        if (_state.value.role != BtRole.HOST || _state.value.matchState != null) return
        _state.value = _state.value.copy(boardSize = boardSize, hiddenBoard = hiddenBoard)
        broadcastToAllClients(
            BluetoothProtocol.encodeLobbyState(boardSize, hiddenBoard, _state.value.gameMode, _state.value.seats)
        )
    }

    fun startHosting() {
        val bt = adapter ?: run {
            _state.value = _state.value.copy(statusText = "Bluetooth hardware is not available on this device.")
            return
        }
        if (!runCatching { bt.isEnabled }.getOrDefault(false)) {
            _state.value = _state.value.copy(isBluetoothEnabled = false, statusText = "Turn on Bluetooth first.")
            return
        }
        stopAll()
        val hostSeat = BluetoothProtocol.BtSeat(
            seatIndex = 0,
            id = localClientId,
            name = localProfileName,
            pieceId = localPieceId,
            diceSkinId = localDiceSkinId,
            isHost = true
        )
        _state.value = _state.value.copy(
            role = BtRole.HOST,
            isHosting = true,
            isConnected = true,
            isBluetoothEnabled = true,
            localSeatIndex = 0,
            seats = listOf(hostSeat),
            matchState = null,
            lastEventBanner = null,
            statusText = "Hosting room (1/4 players). Waiting for nearby friends..."
        )

        acceptJob = scope.launch {
            try {
                val server = bt.listenUsingRfcommWithServiceRecord(BluetoothProtocol.SERVICE_NAME, serviceUuid)
                serverSocket = server
                while (connectedClients.size < BluetoothProtocol.MAX_PLAYERS - 1) {
                    val socket = server.accept() ?: break
                    val writer = BufferedWriter(OutputStreamWriter(socket.outputStream, Charsets.UTF_8))
                    val reader = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))
                    val client = RemoteClient(socket = socket, writer = writer)
                    connectedClients.add(client)
                    client.readJob = scope.launch {
                        handleClientStreamOnHost(client, reader)
                    }
                }
            } catch (e: Exception) {
                if (_state.value.isHosting) {
                    _state.value = _state.value.copy(
                        isHosting = false,
                        statusText = "Host socket closed: ${e.localizedMessage ?: "disconnected"}"
                    )
                }
            }
        }
    }

    private fun handleClientStreamOnHost(client: RemoteClient, reader: BufferedReader) {
        try {
            while (true) {
                val line = reader.readLine() ?: break
                val json = BluetoothProtocol.parseJsonSafe(line) ?: continue
                if (!BluetoothProtocol.isProtocolCompatible(json) || !BluetoothProtocol.isRulesCompatible(json)) {
                    sendLine(
                        client.writer,
                        BluetoothProtocol.encodeError("Version mismatch. Update both devices to the same Snakes & Ladders APK.")
                    )
                    continue
                }
                val actionId = json.optString("actionId", "")
                if (!actionTracker.markIfNew(actionId)) continue
                when (json.optString("type")) {
                    BluetoothProtocol.TYPE_PING -> {
                        sendLine(client.writer, BluetoothProtocol.encodePong(json.optLong("ts", 0L)))
                    }
                    BluetoothProtocol.TYPE_RECONNECT_REQUEST -> {
                        val cid = json.optString("clientId", "")
                        val match = _state.value.matchState
                        val matchingSeat = _state.value.seats.firstOrNull { it.id == cid }
                        if (matchingSeat != null && match != null) {
                            client.seatIndex = matchingSeat.seatIndex
                            client.clientId = cid
                            sendLine(client.writer, BluetoothProtocol.encodeSeatAssigned(matchingSeat.seatIndex, cid))
                            sendLine(
                                client.writer,
                                BluetoothProtocol.encodeSyncSnapshot(
                                    seed = match.config.seed,
                                    boardSize = match.config.boardSize,
                                    hiddenBoard = match.config.hiddenBoard,
                                    gameMode = match.config.gameMode,
                                    seats = _state.value.seats,
                                    turnNumber = match.turnNumber,
                                    currentTurnIndex = match.currentTurnIndex,
                                    positions = match.players.map { it.position },
                                    revealedTiles = match.revealedBoardTiles,
                                    eventText = "Reconnected! Synced to turn ${match.turnNumber}.",
                                    isFinished = match.isFinished,
                                    winnerSeatIndex = match.players.indexOfFirst { it.id == match.winnerId }
                                )
                            )
                            _state.value = _state.value.copy(statusText = "${matchingSeat.name} reconnected!")
                        } else {
                            sendLine(client.writer, BluetoothProtocol.encodeError("No active seat found to reconnect."))
                        }
                    }
                    BluetoothProtocol.TYPE_PLAYER_READY -> {
                        val seatIdx = json.optInt("seatIndex", -1)
                        val ready = json.optBoolean("ready", false)
                        if (seatIdx == client.seatIndex && _state.value.matchState == null) {
                            val updatedSeats = _state.value.seats.map {
                                if (it.seatIndex == seatIdx) it.copy(isReady = ready) else it
                            }
                            _state.value = _state.value.copy(seats = updatedSeats)
                            broadcastToAllClients(
                                BluetoothProtocol.encodeLobbyState(
                                    _state.value.boardSize,
                                    _state.value.hiddenBoard,
                                    _state.value.gameMode,
                                    updatedSeats
                                )
                            )
                        }
                    }
                    BluetoothProtocol.TYPE_JOIN_REQUEST -> {
                        val currentSeats = _state.value.seats
                        val cid = json.optString("clientId", "bt_guest").take(40)
                        if (_state.value.matchState != null || currentSeats.size >= BluetoothProtocol.MAX_PLAYERS) {
                            sendLine(client.writer, BluetoothProtocol.encodeError("Lobby is full or match already started."))
                            continue
                        }
                        val nextSeatIdx = (0 until BluetoothProtocol.MAX_PLAYERS)
                            .firstOrNull { idx -> currentSeats.none { it.seatIndex == idx } } ?: continue
                        val name = json.optString("name", "Player ${nextSeatIdx + 1}").take(24)
                        val piece = json.optString("pieceId", "STAR").take(20)
                        val diceSkin = json.optString("diceSkinId", "NEON_CYAN").take(24)
                        client.seatIndex = nextSeatIdx
                        client.clientId = cid
                        val newSeat = BluetoothProtocol.BtSeat(
                            seatIndex = nextSeatIdx,
                            id = cid,
                            name = name,
                            pieceId = piece,
                            diceSkinId = diceSkin,
                            isHost = false,
                            isReady = true
                        )
                        val updatedSeats = (currentSeats + newSeat).sortedBy { it.seatIndex }
                        _state.value = _state.value.copy(
                            seats = updatedSeats,
                            statusText = "$name joined (${updatedSeats.size}/4 players)."
                        )
                        sendLine(client.writer, BluetoothProtocol.encodeSeatAssigned(nextSeatIdx, cid))
                        broadcastToAllClients(
                            BluetoothProtocol.encodeLobbyState(
                                _state.value.boardSize,
                                _state.value.hiddenBoard,
                                _state.value.gameMode,
                                updatedSeats
                            )
                        )
                    }
                    BluetoothProtocol.TYPE_ROLL_REQUEST -> {
                        val requestedSeat = json.optInt("seatIndex", -1)
                        val vx = json.optDouble("vx", 0.0).toFloat().coerceIn(-1.45f, 1.45f)
                        val vy = json.optDouble("vy", -1.0).toFloat().coerceIn(-1.65f, -0.35f)
                        if (client.seatIndex == requestedSeat && requestedSeat in 0 until BluetoothProtocol.MAX_PLAYERS) {
                            executeHostAuthoritativeRoll(requestedSeat, vx, vy)
                        } else {
                            sendLine(client.writer, BluetoothProtocol.encodeError("Unauthorized roll request."))
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Client disconnected cleanly or unexpectedly
        } finally {
            connectedClients.remove(client)
            runCatching { client.socket.close() }
            if (client.seatIndex > 0) {
                val remaining = _state.value.seats.filterNot { it.seatIndex == client.seatIndex }
                _state.value = _state.value.copy(
                    seats = remaining,
                    statusText = "A nearby player disconnected (${remaining.size}/4 in lobby)."
                )
                broadcastToAllClients(
                    BluetoothProtocol.encodeLobbyState(
                        _state.value.boardSize,
                        _state.value.hiddenBoard,
                        _state.value.gameMode,
                        remaining
                    )
                )
            }
        }
    }

    fun startHostMatch() {
        val st = _state.value
        if (st.role != BtRole.HOST) return
        if (st.seats.size < 2) {
            _state.value = st.copy(statusText = "Wait for at least 1 nearby friend to join (2–4 players).")
            return
        }
        val seed = System.currentTimeMillis()
        val config = MatchConfig(
            boardSize = st.boardSize,
            gameMode = st.gameMode,
            snakeCount = st.boardSize.defaultSnakeCount(),
            ladderCount = st.boardSize.defaultLadderCount(),
            hiddenBoard = st.hiddenBoard,
            hiddenTraps = true,
            exactFinish = st.gameMode != GameMode.SPEED_RACE,
            seed = seed
        )
        val specs = st.seats.sortedBy { it.seatIndex }.map {
            PlayerSpec(
                id = it.id,
                name = it.name,
                isHuman = true,
                pieceId = it.pieceId,
                diceSkinId = it.diceSkinId
            )
        }
        val created = GameEngine.createMatch(
            matchId = "bt_${seed % 100000}",
            config = config,
            playerSpecs = specs,
            isOnlineMatch = true
        )
        _state.value = st.copy(
            matchState = created,
            lastDiceValues = emptyList(),
            lastEventBanner = if (st.hiddenBoard) "Bluetooth Mystery Match started! Host controls dice & fog-of-war." else "Bluetooth Match started!",
            statusText = "Turn: ${created.currentPlayer.name}"
        )
        broadcastToAllClients(
            BluetoothProtocol.encodeMatchStart(seed, st.boardSize, st.hiddenBoard, st.gameMode, st.seats)
        )
    }

    fun requestRematch() {
        if (_state.value.role == BtRole.HOST) {
            startHostMatch()
        } else {
            _state.value = _state.value.copy(statusText = "Waiting for host to start rematch.")
        }
    }

    fun rollDice(impulseX: Float = 0f, impulseY: Float = -1f) {
        val st = _state.value
        val match = st.matchState ?: return
        if (match.isFinished || st.isRollingAnim) return
        if (match.currentTurnIndex != st.localSeatIndex) {
            _state.value = st.copy(statusText = "Wait for ${match.currentPlayer.name}'s turn.")
            return
        }
        if (st.role == BtRole.HOST) {
            executeHostAuthoritativeRoll(st.localSeatIndex, impulseX, impulseY)
        } else {
            val writer = clientWriter ?: return
            scope.launch {
                sendLine(writer, BluetoothProtocol.encodeRollRequest(st.localSeatIndex, impulseX, impulseY))
            }
        }
    }

    private fun executeHostAuthoritativeRoll(seatIndex: Int, vx: Float, vy: Float) {
        val st = _state.value
        val match = st.matchState ?: return
        if (match.isFinished || st.isRollingAnim) return
        if (match.currentTurnIndex != seatIndex) return

        val dice = GameEngine.rollDice(
            diceType = match.config.diceType,
            doubleDiceActive = match.currentPlayer.doubleDiceActive,
            luckyRerollActive = match.currentPlayer.luckyRerollActive,
            curseTurns = match.currentPlayer.curseTurns
        )
        val nextState = GameEngine.executeTurn(match, dice)
        val winnerIdx = nextState.players.indexOfFirst { it.id == nextState.winnerId }
        val payload = BluetoothProtocol.BtTurnPayload(
            seatIndex = seatIndex,
            diceValues = dice,
            impulseX = vx,
            impulseY = vy,
            turnNumber = nextState.turnNumber,
            nextTurnIndex = nextState.currentTurnIndex,
            positions = nextState.players.map { it.position },
            revealedTiles = nextState.revealedBoardTiles,
            eventText = nextState.lastTurnEvent?.effectDetail ?: nextState.eventLog.firstOrNull().orEmpty(),
            isFinished = nextState.isFinished,
            winnerSeatIndex = winnerIdx
        )
        broadcastToAllClients(BluetoothProtocol.encodeTurnResult(payload))
        applyTurnPayloadWithAnimation(nextState, payload)
    }

    private fun applyTurnPayloadWithAnimation(nextState: GameMatchState, payload: BluetoothProtocol.BtTurnPayload) {
        scope.launch {
            _state.value = _state.value.copy(
                isRollingAnim = true,
                lastDiceValues = payload.diceValues,
                lastImpulse = payload.impulseX to payload.impulseY,
                diceLaunchNonce = _state.value.diceLaunchNonce + 1
            )
            onTurnAudio(payload.diceValues.firstOrNull() ?: 1, reducedMotion)
            delay(if (reducedMotion) 400L else 1180L)
            _state.value = _state.value.copy(
                matchState = nextState,
                isRollingAnim = false,
                lastEventBanner = payload.eventText,
                statusText = if (nextState.isFinished) {
                    val winner = nextState.players.firstOrNull { it.id == nextState.winnerId }?.name ?: "Winner"
                    "$winner wins the Bluetooth match!"
                } else {
                    "Turn: ${nextState.currentPlayer.name}"
                }
            )
            if (!nextState.isFinished && nextState.currentTurnIndex == _state.value.localSeatIndex) {
                onTurnReady()
            }
        }
    }

    fun startDiscovery() {
        val bt = adapter ?: run {
            _state.value = _state.value.copy(statusText = "Bluetooth hardware is not available on this device.")
            return
        }
        if (!runCatching { bt.isEnabled }.getOrDefault(false)) {
            _state.value = _state.value.copy(isBluetoothEnabled = false, statusText = "Turn on Bluetooth first.")
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !isLocationEnabledForLegacyDiscovery()) {
            _state.value = _state.value.copy(
                isScanning = false,
                statusText = "On Android 7–11, turn on Location (GPS) to scan for nearby Bluetooth hosts, or pick a paired device."
            )
            return
        }
        val paired = runCatching { bt.bondedDevices.orEmpty() }.getOrDefault(emptySet()).map { d ->
            DiscoveredBtDevice(
                name = runCatching { d.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Paired Device",
                address = d.address,
                bonded = true
            )
        }
        _state.value = _state.value.copy(
            role = BtRole.CLIENT,
            isScanning = true,
            isBluetoothEnabled = true,
            discoveredDevices = paired,
            statusText = "Scanning for nearby Bluetooth hosts..."
        )
        registerDiscoveryReceiver()
        runCatching {
            if (bt.isDiscovering) bt.cancelDiscovery()
            bt.startDiscovery()
        }.onFailure {
            _state.value = _state.value.copy(
                isScanning = false,
                statusText = "Could not start scan: ${it.localizedMessage ?: "permission required"}"
            )
        }
    }

    fun connectToHost(address: String) {
        val bt = adapter ?: return
        runCatching { if (bt.isDiscovering) bt.cancelDiscovery() }
        _state.value = _state.value.copy(isConnecting = true, isScanning = false, statusText = "Connecting to host...")
        scope.launch {
            try {
                val device = bt.getRemoteDevice(address)
                val socket = device.createRfcommSocketToServiceRecord(serviceUuid)
                socket.connect()
                val writer = BufferedWriter(OutputStreamWriter(socket.outputStream, Charsets.UTF_8))
                val reader = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))
                clientSocket = socket
                clientWriter = writer
                _state.value = _state.value.copy(
                    role = BtRole.CLIENT,
                    isConnecting = false,
                    isConnected = true,
                    statusText = "Connected! Joining room..."
                )
                sendLine(
                    writer,
                    BluetoothProtocol.encodeJoinRequest(localClientId, localProfileName, localPieceId, localDiceSkinId)
                )
                clientReadJob = scope.launch {
                    listenAsClient(reader)
                }
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isConnecting = false,
                    isConnected = false,
                    statusText = "Connection failed: ${e.localizedMessage ?: "host not ready"}"
                )
            }
        }
    }

    private fun listenAsClient(reader: BufferedReader) {
        try {
            while (true) {
                val line = reader.readLine() ?: break
                val json = BluetoothProtocol.parseJsonSafe(line) ?: continue
                when (json.optString("type")) {
                    BluetoothProtocol.TYPE_SEAT_ASSIGNED -> {
                        val seat = json.optInt("seatIndex", 1)
                        _state.value = _state.value.copy(
                            localSeatIndex = seat,
                            statusText = "Joined as Seat ${seat + 1}! Waiting for host to start."
                        )
                    }
                    BluetoothProtocol.TYPE_LOBBY_STATE -> {
                        val size = BoardSize.entries.firstOrNull { it.name == json.optString("boardSize") } ?: BoardSize.CLASSIC_100
                        val hidden = json.optBoolean("hiddenBoard", true)
                        val mode = GameMode.entries.firstOrNull { it.name == json.optString("gameMode") } ?: GameMode.CLASSIC
                        val seats = BluetoothProtocol.parseSeats(json.optJSONArray("seats"))
                        _state.value = _state.value.copy(
                            boardSize = size,
                            hiddenBoard = hidden,
                            gameMode = mode,
                            seats = seats,
                            statusText = "Lobby (${seats.size}/4 players). Waiting for host to start."
                        )
                    }
                    BluetoothProtocol.TYPE_MATCH_START -> {
                        val seed = json.optLong("seed", 1L)
                        val size = BoardSize.entries.firstOrNull { it.name == json.optString("boardSize") } ?: BoardSize.CLASSIC_100
                        val hidden = json.optBoolean("hiddenBoard", true)
                        val mode = GameMode.entries.firstOrNull { it.name == json.optString("gameMode") } ?: GameMode.CLASSIC
                        val seats = BluetoothProtocol.parseSeats(json.optJSONArray("seats"))
                        val config = MatchConfig(
                            boardSize = size,
                            gameMode = mode,
                            snakeCount = size.defaultSnakeCount(),
                            ladderCount = size.defaultLadderCount(),
                            hiddenBoard = hidden,
                            hiddenTraps = true,
                            exactFinish = mode != GameMode.SPEED_RACE,
                            seed = seed
                        )
                        val specs = seats.map {
                            PlayerSpec(
                                id = it.id,
                                name = it.name,
                                isHuman = true,
                                pieceId = it.pieceId,
                                diceSkinId = it.diceSkinId
                            )
                        }
                        val created = GameEngine.createMatch(
                            matchId = "bt_${seed % 100000}",
                            config = config,
                            playerSpecs = specs,
                            isOnlineMatch = true
                        )
                        _state.value = _state.value.copy(
                            boardSize = size,
                            hiddenBoard = hidden,
                            gameMode = mode,
                            seats = seats,
                            matchState = created,
                            lastDiceValues = emptyList(),
                            lastEventBanner = if (hidden) "Mystery Match started! Synced with host." else "Match started!",
                            statusText = "Turn: ${created.currentPlayer.name}"
                        )
                    }
                    BluetoothProtocol.TYPE_SYNC_SNAPSHOT -> {
                        val seed = json.optLong("seed", 1L)
                        val size = BoardSize.entries.firstOrNull { it.name == json.optString("boardSize") } ?: BoardSize.CLASSIC_100
                        val hidden = json.optBoolean("hiddenBoard", true)
                        val mode = GameMode.entries.firstOrNull { it.name == json.optString("gameMode") } ?: GameMode.CLASSIC
                        val seats = BluetoothProtocol.parseSeats(json.optJSONArray("seats"))
                        val posArr = json.optJSONArray("positions")
                        val revArr = json.optJSONArray("revealedTiles")
                        val positions = (0 until (posArr?.length() ?: 0)).map { posArr!!.optInt(it, 1) }
                        val revealed = buildSet {
                            if (revArr != null) {
                                for (i in 0 until revArr.length()) add(revArr.optInt(i))
                            }
                        }
                        val config = MatchConfig(
                            boardSize = size,
                            gameMode = mode,
                            snakeCount = size.defaultSnakeCount(),
                            ladderCount = size.defaultLadderCount(),
                            hiddenBoard = hidden,
                            hiddenTraps = true,
                            exactFinish = mode != GameMode.SPEED_RACE,
                            seed = seed
                        )
                        val specs = seats.map {
                            PlayerSpec(it.id, it.name, isHuman = true, pieceId = it.pieceId, diceSkinId = it.diceSkinId)
                        }
                        val base = GameEngine.createMatch("bt_${seed % 100000}", config, specs, isOnlineMatch = true)
                        val winnerSeat = json.optInt("winnerSeatIndex", -1)
                        val updatedPlayers = base.players.mapIndexed { idx, p ->
                            p.copy(position = positions.getOrNull(idx) ?: p.position, revealedHiddenTiles = revealed)
                        }
                        val synced = base.copy(
                            players = updatedPlayers,
                            turnNumber = json.optInt("turnNumber", 1),
                            currentTurnIndex = json.optInt("currentTurnIndex", 0).coerceIn(0, (updatedPlayers.size - 1).coerceAtLeast(0)),
                            revealedBoardTiles = revealed,
                            winnerId = if (json.optBoolean("isFinished", false) && winnerSeat in updatedPlayers.indices) updatedPlayers[winnerSeat].id else null
                        )
                        _state.value = _state.value.copy(
                            boardSize = size,
                            hiddenBoard = hidden,
                            gameMode = mode,
                            seats = seats,
                            matchState = synced,
                            lastEventBanner = json.optString("eventText", "Synced with host."),
                            statusText = "Reconnected! Turn: ${synced.currentPlayer.name}"
                        )
                    }
                    BluetoothProtocol.TYPE_TURN_RESULT -> {
                        val payload = BluetoothProtocol.parseTurnResult(json) ?: continue
                        if (!actionTracker.markIfNew(payload.actionId)) continue
                        val cur = _state.value.matchState ?: continue
                        val updatedPlayers = cur.players.mapIndexed { idx, p ->
                            p.copy(
                                position = payload.positions.getOrNull(idx) ?: p.position,
                                revealedHiddenTiles = payload.revealedTiles
                            )
                        }
                        val winnerId = if (payload.isFinished && payload.winnerSeatIndex in updatedPlayers.indices) {
                            updatedPlayers[payload.winnerSeatIndex].id
                        } else null
                        val synced = cur.copy(
                            players = updatedPlayers,
                            turnNumber = payload.turnNumber,
                            currentTurnIndex = payload.nextTurnIndex.coerceIn(0, (updatedPlayers.size - 1).coerceAtLeast(0)),
                            winnerId = winnerId,
                            revealedBoardTiles = cur.revealedBoardTiles + payload.revealedTiles,
                            eventLog = (listOf(payload.eventText) + cur.eventLog).take(60)
                        )
                        applyTurnPayloadWithAnimation(synced, payload)
                    }
                    BluetoothProtocol.TYPE_ERROR -> {
                        _state.value = _state.value.copy(statusText = json.optString("message", "Bluetooth error"))
                    }
                }
            }
        } catch (_: Exception) {
            _state.value = _state.value.copy(
                isConnected = false,
                isRollingAnim = false,
                statusText = "Host left or Bluetooth connection was lost. Return to lobby to host or rejoin."
            )
        }
    }

    private fun broadcastToAllClients(line: String) {
        scope.launch {
            connectedClients.forEach { c ->
                sendLine(c.writer, line)
            }
        }
    }

    private fun sendLine(writer: BufferedWriter, line: String) {
        runCatching {
            synchronized(writer) {
                writer.write(line)
                writer.newLine()
                writer.flush()
            }
        }
    }

    private fun isLocationEnabledForLegacyDiscovery(): Boolean {
        val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return true
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { lm.isLocationEnabled }.getOrDefault(true)
        } else {
            @Suppress("DEPRECATION")
            val mode = runCatching {
                Settings.Secure.getInt(appContext.contentResolver, Settings.Secure.LOCATION_MODE)
            }.getOrDefault(Settings.Secure.LOCATION_MODE_OFF)
            mode != Settings.Secure.LOCATION_MODE_OFF
        }
    }

    private fun registerDiscoveryReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        runCatching {
            ContextCompat.registerReceiver(appContext, discoveryReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
            receiverRegistered = true
        }.onFailure {
            _state.value = _state.value.copy(
                isScanning = false,
                statusText = "Could not listen for nearby devices: ${it.localizedMessage ?: "system error"}"
            )
        }
    }

    fun stopAll() {
        acceptJob?.cancel()
        acceptJob = null
        clientReadJob?.cancel()
        clientReadJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { clientSocket?.close() }
        clientSocket = null
        clientWriter = null
        connectedClients.forEach { c ->
            c.readJob?.cancel()
            runCatching { c.socket.close() }
        }
        connectedClients.clear()
        runCatching {
            if (adapter?.isDiscovering == true) adapter.cancelDiscovery()
        }
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(discoveryReceiver) }
            receiverRegistered = false
        }
        actionTracker.clear()
        _state.value = BtUiState(
            isBluetoothSupported = adapter != null,
            isBluetoothEnabled = runCatching { adapter?.isEnabled == true }.getOrDefault(false)
        )
    }

    fun release() {
        stopAll()
        scope.cancel()
    }
}

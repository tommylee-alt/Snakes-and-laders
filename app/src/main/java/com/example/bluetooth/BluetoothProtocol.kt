package com.example.bluetooth

import com.example.game.engine.BoardSize
import com.example.game.engine.GameMode
import com.example.game.engine.PowerUpType
import com.example.game.engine.RULES_VERSION
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Lightweight, dependency-free JSON message protocol for Bluetooth RFCOMM multiplayer (v2).
 * Host is strictly authoritative for seed, dice rolls, turn order, and Mystery Board fog-of-war.
 */
object BluetoothProtocol {

    const val PROTOCOL_VERSION = 2
    const val SERVICE_NAME = "SnakesLaddersUltimate"
    const val SERVICE_UUID = "8b4f7c2e-3a91-4d58-b7f2-9c1d6e4a5b20"
    const val MAX_LINE_BYTES = 32_768
    const val MAX_PLAYERS = 4

    const val TYPE_JOIN_REQUEST = "JOIN_REQUEST"
    const val TYPE_SEAT_ASSIGNED = "SEAT_ASSIGNED"
    const val TYPE_LOBBY_STATE = "LOBBY_STATE"
    const val TYPE_PLAYER_READY = "PLAYER_READY"
    const val TYPE_MATCH_START = "MATCH_START"
    const val TYPE_ROLL_REQUEST = "ROLL_REQUEST"
    const val TYPE_TURN_RESULT = "TURN_RESULT"
    const val TYPE_RECONNECT_REQUEST = "RECONNECT_REQUEST"
    const val TYPE_SYNC_SNAPSHOT = "SYNC_SNAPSHOT"
    const val TYPE_PING = "PING"
    const val TYPE_PONG = "PONG"
    const val TYPE_ERROR = "ERROR"
    const val TYPE_REMATCH = "REMATCH"

    data class BtSeat(
        val seatIndex: Int,
        val id: String,
        val name: String,
        val pieceId: String,
        val diceSkinId: String,
        val isHost: Boolean = false,
        val isReady: Boolean = isHost
    )

    data class BtTurnPayload(
        val seatIndex: Int,
        val diceValues: List<Int>,
        val impulseX: Float,
        val impulseY: Float,
        val turnNumber: Int,
        val nextTurnIndex: Int,
        val positions: List<Int>,
        val revealedTiles: Set<Int>,
        val eventText: String,
        val isFinished: Boolean,
        val winnerSeatIndex: Int,
        val actionId: String = newActionId()
    )

    /**
     * Bounded FIFO tracker rejecting duplicate Bluetooth actionId messages (e.g. retried packets).
     */
    class ProcessedActionTracker(private val maxEntries: Int = 256) {
        private val seen = LinkedHashSet<String>()

        @Synchronized
        fun markIfNew(actionId: String?): Boolean {
            if (actionId.isNullOrBlank()) return true
            if (seen.contains(actionId)) return false
            if (seen.size >= maxEntries) {
                val oldest = seen.iterator().next()
                seen.remove(oldest)
            }
            seen.add(actionId)
            return true
        }

        @Synchronized
        fun clear() = seen.clear()
    }

    fun newActionId(): String = UUID.randomUUID().toString().take(12)

    fun isProtocolCompatible(json: JSONObject): Boolean {
        val v = json.optInt("protocolVersion", PROTOCOL_VERSION)
        return v == PROTOCOL_VERSION
    }

    fun isRulesCompatible(json: JSONObject): Boolean {
        val rv = json.optInt("rulesVersion", RULES_VERSION)
        return rv == RULES_VERSION
    }

    fun validatePowerUpName(name: String?): PowerUpType? {
        if (name.isNullOrBlank()) return null
        if (name.equals("SWAP_POSITION", ignoreCase = true)) return null
        return PowerUpType.entries.firstOrNull { it.name == name }
    }

    private fun base(type: String, actionId: String = newActionId()): JSONObject =
        JSONObject()
            .put("type", type)
            .put("protocolVersion", PROTOCOL_VERSION)
            .put("rulesVersion", RULES_VERSION)
            .put("actionId", actionId)

    fun encodeJoinRequest(
        clientId: String,
        name: String,
        pieceId: String,
        diceSkinId: String,
        actionId: String = newActionId()
    ): String =
        base(TYPE_JOIN_REQUEST, actionId)
            .put("clientId", clientId.take(40))
            .put("name", name.trim().take(24).ifBlank { "Player" })
            .put("pieceId", pieceId.take(20))
            .put("diceSkinId", diceSkinId.take(24))
            .toString()

    fun encodeReconnectRequest(clientId: String, seatIndex: Int): String =
        base(TYPE_RECONNECT_REQUEST)
            .put("clientId", clientId.take(40))
            .put("seatIndex", seatIndex)
            .toString()

    fun encodePlayerReady(seatIndex: Int, ready: Boolean, actionId: String = newActionId()): String =
        base(TYPE_PLAYER_READY, actionId)
            .put("seatIndex", seatIndex)
            .put("ready", ready)
            .toString()

    fun encodeSeatAssigned(seatIndex: Int, clientId: String): String =
        base(TYPE_SEAT_ASSIGNED)
            .put("seatIndex", seatIndex)
            .put("clientId", clientId)
            .toString()

    fun encodeLobbyState(
        boardSize: BoardSize,
        hiddenBoard: Boolean,
        gameMode: GameMode,
        seats: List<BtSeat>
    ): String {
        val arr = JSONArray()
        seats.forEach { s ->
            arr.put(
                JSONObject()
                    .put("seatIndex", s.seatIndex)
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("pieceId", s.pieceId)
                    .put("diceSkinId", s.diceSkinId)
                    .put("isHost", s.isHost)
                    .put("isReady", s.isReady)
            )
        }
        return base(TYPE_LOBBY_STATE)
            .put("boardSize", boardSize.name)
            .put("hiddenBoard", hiddenBoard)
            .put("gameMode", gameMode.name)
            .put("seats", arr)
            .toString()
    }

    fun encodeMatchStart(
        seed: Long,
        boardSize: BoardSize,
        hiddenBoard: Boolean,
        gameMode: GameMode,
        seats: List<BtSeat>
    ): String {
        val arr = JSONArray()
        seats.forEach { s ->
            arr.put(
                JSONObject()
                    .put("seatIndex", s.seatIndex)
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("pieceId", s.pieceId)
                    .put("diceSkinId", s.diceSkinId)
                    .put("isHost", s.isHost)
                    .put("isReady", s.isReady)
            )
        }
        return base(TYPE_MATCH_START)
            .put("seed", seed)
            .put("boardSize", boardSize.name)
            .put("hiddenBoard", hiddenBoard)
            .put("gameMode", gameMode.name)
            .put("seats", arr)
            .toString()
    }

    fun encodeSyncSnapshot(
        seed: Long,
        boardSize: BoardSize,
        hiddenBoard: Boolean,
        gameMode: GameMode,
        seats: List<BtSeat>,
        turnNumber: Int,
        currentTurnIndex: Int,
        positions: List<Int>,
        revealedTiles: Set<Int>,
        eventText: String,
        isFinished: Boolean,
        winnerSeatIndex: Int
    ): String {
        val seatsArr = JSONArray()
        seats.forEach { s ->
            seatsArr.put(
                JSONObject()
                    .put("seatIndex", s.seatIndex)
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("pieceId", s.pieceId)
                    .put("diceSkinId", s.diceSkinId)
                    .put("isHost", s.isHost)
                    .put("isReady", s.isReady)
            )
        }
        val posArr = JSONArray().apply { positions.forEach { put(it) } }
        val revArr = JSONArray().apply { revealedTiles.sorted().forEach { put(it) } }
        return base(TYPE_SYNC_SNAPSHOT)
            .put("seed", seed)
            .put("boardSize", boardSize.name)
            .put("hiddenBoard", hiddenBoard)
            .put("gameMode", gameMode.name)
            .put("seats", seatsArr)
            .put("turnNumber", turnNumber)
            .put("currentTurnIndex", currentTurnIndex)
            .put("positions", posArr)
            .put("revealedTiles", revArr)
            .put("eventText", eventText.take(240))
            .put("isFinished", isFinished)
            .put("winnerSeatIndex", winnerSeatIndex)
            .toString()
    }

    fun encodeRollRequest(
        seatIndex: Int,
        impulseX: Float,
        impulseY: Float,
        actionId: String = newActionId()
    ): String =
        base(TYPE_ROLL_REQUEST, actionId)
            .put("seatIndex", seatIndex)
            .put("vx", impulseX.coerceIn(-1.45f, 1.45f).toDouble())
            .put("vy", impulseY.coerceIn(-1.65f, -0.35f).toDouble())
            .toString()

    fun encodeTurnResult(payload: BtTurnPayload): String {
        val diceArr = JSONArray().apply { payload.diceValues.forEach { put(it) } }
        val posArr = JSONArray().apply { payload.positions.forEach { put(it) } }
        val revArr = JSONArray().apply { payload.revealedTiles.sorted().forEach { put(it) } }
        return base(TYPE_TURN_RESULT, payload.actionId)
            .put("seatIndex", payload.seatIndex)
            .put("diceValues", diceArr)
            .put("vx", payload.impulseX.toDouble())
            .put("vy", payload.impulseY.toDouble())
            .put("turnNumber", payload.turnNumber)
            .put("nextTurnIndex", payload.nextTurnIndex)
            .put("positions", posArr)
            .put("revealedTiles", revArr)
            .put("eventText", payload.eventText.take(240))
            .put("isFinished", payload.isFinished)
            .put("winnerSeatIndex", payload.winnerSeatIndex)
            .toString()
    }

    fun encodePing(tsMs: Long = System.currentTimeMillis()): String =
        base(TYPE_PING).put("ts", tsMs).toString()

    fun encodePong(tsMs: Long): String =
        base(TYPE_PONG).put("ts", tsMs).toString()

    fun encodeError(message: String): String =
        base(TYPE_ERROR)
            .put("message", message.take(180))
            .toString()

    fun encodeRematch(): String = base(TYPE_REMATCH).toString()

    fun parseJsonSafe(rawLine: String): JSONObject? {
        if (rawLine.isBlank() || rawLine.length > MAX_LINE_BYTES) return null
        return runCatching { JSONObject(rawLine) }.getOrNull()
    }

    fun parseSeats(arr: JSONArray?): List<BtSeat> {
        if (arr == null) return emptyList()
        val list = mutableListOf<BtSeat>()
        for (i in 0 until arr.length().coerceAtMost(MAX_PLAYERS)) {
            val obj = arr.optJSONObject(i) ?: continue
            val isHost = obj.optBoolean("isHost", i == 0)
            list.add(
                BtSeat(
                    seatIndex = obj.optInt("seatIndex", i).coerceIn(0, MAX_PLAYERS - 1),
                    id = obj.optString("id", "bt_$i").take(40),
                    name = obj.optString("name", "Player ${i + 1}").take(24),
                    pieceId = obj.optString("pieceId", "CROWN").take(20),
                    diceSkinId = obj.optString("diceSkinId", "IVORY_GOLD").take(24),
                    isHost = isHost,
                    isReady = obj.optBoolean("isReady", isHost)
                )
            )
        }
        return list.sortedBy { it.seatIndex }
    }

    fun parseTurnResult(json: JSONObject): BtTurnPayload? {
        if (json.optString("type") != TYPE_TURN_RESULT) return null
        val seatIndex = json.optInt("seatIndex", -1)
        if (seatIndex !in 0 until MAX_PLAYERS) return null
        val diceArr = json.optJSONArray("diceValues") ?: return null
        val posArr = json.optJSONArray("positions") ?: return null
        val revArr = json.optJSONArray("revealedTiles")

        val dice = (0 until diceArr.length().coerceAtMost(4)).map { diceArr.optInt(it, 1).coerceIn(1, 6) }
        val positions = (0 until posArr.length().coerceAtMost(MAX_PLAYERS)).map { posArr.optInt(it, 1).coerceAtLeast(1) }
        val revealed = buildSet {
            if (revArr != null) {
                for (i in 0 until revArr.length().coerceAtMost(320)) {
                    add(revArr.optInt(i))
                }
            }
        }
        return BtTurnPayload(
            seatIndex = seatIndex,
            diceValues = dice.ifEmpty { listOf(1) },
            impulseX = json.optDouble("vx", 0.0).toFloat().coerceIn(-1.45f, 1.45f),
            impulseY = json.optDouble("vy", -1.0).toFloat().coerceIn(-1.65f, -0.35f),
            turnNumber = json.optInt("turnNumber", 1).coerceAtLeast(1),
            nextTurnIndex = json.optInt("nextTurnIndex", 0).coerceIn(0, MAX_PLAYERS - 1),
            positions = positions,
            revealedTiles = revealed,
            eventText = json.optString("eventText", "").take(240),
            isFinished = json.optBoolean("isFinished", false),
            winnerSeatIndex = json.optInt("winnerSeatIndex", -1),
            actionId = json.optString("actionId", "")
        )
    }
}

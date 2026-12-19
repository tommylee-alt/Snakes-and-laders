package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.game.engine.BoardConfig
import com.example.game.engine.BoardGenerator
import com.example.game.engine.BoardSize
import com.example.game.engine.BoardTheme
import com.example.game.engine.GameEngine
import com.example.game.engine.GameMatchState
import com.example.game.engine.GameMode
import com.example.game.engine.LadderLink
import com.example.game.engine.MatchConfig
import com.example.game.engine.PlayerState
import com.example.game.engine.RULES_VERSION
import com.example.game.engine.RewardType
import com.example.game.engine.SnakeLink
import com.example.game.engine.SpecialTile
import com.example.game.engine.SpecialTileType
import com.example.game.engine.TrapType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom

class OnlineMultiplayerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val random = SecureRandom()

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Google Sign-In required for online multiplayer.")

    fun observePublicRooms(): Flow<List<OnlineMatchDoc>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "matches"
        emitAll(
            db.collection("matches")
                .whereEqualTo("publicRoom", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(OnlineMatchDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.gameStatus == "waiting" }
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    val ex = fe ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMatch(matchId: String): Flow<OnlineMatchDoc?> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || matchId.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "matches/$matchId"
        emitAll(
            db.collection("matches").document(matchId)
                .snapshots()
                .map { it.toObject(OnlineMatchDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    val ex = fe ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMyActiveMatches(): Flow<List<OnlineMatchDoc>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "matches"
        emitAll(
            db.collection("matches")
                .whereArrayContains("playerIds", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(OnlineMatchDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.gameStatus == "waiting" || it.gameStatus == "playing" }
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    val ex = fe ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMatchPresence(matchId: String): Flow<List<MatchPresenceDoc>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || matchId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "matches/$matchId/presence"
        emitAll(
            db.collection("matches").document(matchId).collection("presence")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MatchPresenceDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    val ex = fe ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeLatestRelease(): Flow<AppReleaseConfigDoc?> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(null)
            return@flow
        }
        val path = "appReleases/latest"
        emitAll(
            db.collection("appReleases").document("latest")
                .snapshots()
                .map { it.toObject(AppReleaseConfigDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    val ex = fe ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun fetchLatestReleaseOnce(): Result<AppReleaseConfigDoc?> {
        val path = "appReleases/latest"
        return try {
            requireUserId()
            val ref = db.collection("appReleases").document("latest")
            val snap = try {
                ref.get(Source.SERVER).await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ref.get(Source.DEFAULT).await()
            }
            val doc = snap.toObject(AppReleaseConfigDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(doc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    fun observeMessages(matchId: String): Flow<List<MatchChatMessage>> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank() || matchId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "matches/$matchId/messages"
        emitAll(
            db.collection("matches").document(matchId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(MatchChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    val ex = fe ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createRoom(
        hostName: String,
        hostPublicId: String,
        hostPieceId: String,
        boardSize: BoardSize,
        gameMode: GameMode,
        theme: BoardTheme,
        publicRoom: Boolean
    ): Result<String> {
        var docPath = "matches"
        return try {
            val uid = requireUserId()
            val matchRef = db.collection("matches").document()
            val matchId = matchRef.id
            docPath = matchRef.path
            val roomCode = generateRoomCode()
            val board = BoardGenerator.generateBoard(
                MatchConfig(boardSize = boardSize, gameMode = gameMode, theme = theme)
            )

            val hostPlayerMap = mapOf(
                "uid" to uid,
                "name" to hostName.take(30).ifBlank { "Host" },
                "publicId" to hostPublicId,
                "pieceId" to hostPieceId,
                "position" to 1,
                "shields" to 0,
                "frozenTurns" to 0,
                "colorIndex" to 0
            )

            val specialsList = board.specials.values.toList()
            val cappedSpecials = if (specialsList.size > 40) {
                val step = specialsList.size.toDouble() / 40.0
                (0 until 40).map { i -> specialsList[(i * step).toInt().coerceAtMost(specialsList.lastIndex)] }
            } else specialsList

            val payload = mapOf(
                "hostId" to uid,
                "roomCode" to roomCode,
                "publicRoom" to publicRoom,
                "boardSize" to boardSize.totalTiles,
                "gameMode" to gameMode.name,
                "themeId" to theme.name,
                "gameStatus" to "waiting",
                "playerIds" to listOf(uid),
                "readyPlayerIds" to listOf(uid),
                "playersState" to listOf(hostPlayerMap),
                "boardSnakes" to board.snakes.take(30).map { mapOf("head" to it.head, "tail" to it.tail, "type" to it.trapType.name) },
                "boardLadders" to board.ladders.take(30).map { mapOf("bottom" to it.bottom, "top" to it.top, "type" to it.rewardType.name) },
                "boardSpecials" to cappedSpecials.map { s ->
                    mapOf(
                        "tile" to s.tile,
                        "trap" to (s.trapType?.name ?: ""),
                        "reward" to (s.rewardType?.name ?: ""),
                        "special" to (s.specialType?.name ?: "")
                    )
                },
                "currentTurnIndex" to 0,
                "lastDiceRoll" to 0,
                "lastEventText" to "$hostName created room $roomCode",
                "winnerId" to "",
                "turnNumber" to 0,
                "rulesVersion" to RULES_VERSION,
                "turnTimerSeconds" to 45,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            matchRef.set(payload).await()
            db.collection("roomCodes").document(roomCode).set(
                mapOf(
                    "hostId" to uid,
                    "matchId" to matchId,
                    "roomCode" to roomCode,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(matchId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun joinByRoomCode(
        code: String,
        playerName: String,
        publicId: String,
        pieceId: String
    ): Result<String> {
        val cleanCode = code.trim().uppercase()
        if (cleanCode.length != 6) return Result.failure(IllegalArgumentException("Room code must be 6 characters"))
        return try {
            requireUserId()
            val codeDoc = db.collection("roomCodes").document(cleanCode).get().await()
            val matchId = codeDoc.getString("matchId")
                ?: return Result.failure(IllegalStateException("Room code '$cleanCode' not found"))
            joinRoomById(matchId, playerName, publicId, pieceId).map { matchId }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "roomCodes/$cleanCode")
            Result.failure(e)
        }
    }

    suspend fun joinRoomById(
        matchId: String,
        playerName: String,
        publicId: String,
        pieceId: String
    ): Result<Unit> {
        val path = "matches/$matchId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("matches").document(matchId)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val doc = snap.toObject(OnlineMatchDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Match room does not exist")

                if (uid in doc.playerIds) return@runTransaction
                if (doc.gameStatus != "waiting") throw IllegalStateException("Match already started")
                if (doc.playerIds.size >= 4) throw IllegalStateException("Room is full")
                if (!GameEngine.isRulesVersionCompatible(RULES_VERSION, doc.rulesVersion.toInt())) {
                    throw IllegalStateException("Update the app to match this room's rules version (${doc.rulesVersion}).")
                }

                val newPlayer = mapOf(
                    "uid" to uid,
                    "name" to playerName.take(30).ifBlank { "Player" },
                    "publicId" to publicId,
                    "pieceId" to pieceId,
                    "position" to 1,
                    "shields" to 0,
                    "frozenTurns" to 0,
                    "colorIndex" to doc.playerIds.size
                )
                tx.update(
                    docRef,
                    mapOf(
                        "playerIds" to (doc.playerIds + uid),
                        "playersState" to (doc.playersState + newPlayer),
                        "lastEventText" to "$playerName joined the room!",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleReady(match: OnlineMatchDoc): Result<Unit> {
        val path = "matches/${match.id}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("matches").document(match.id)
            db.runTransaction { tx ->
                val live = tx.get(docRef).toObject(OnlineMatchDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Match no longer exists")
                if (live.gameStatus != "waiting") return@runTransaction
                val nextReady = if (uid in live.readyPlayerIds) {
                    live.readyPlayerIds - uid
                } else {
                    live.readyPlayerIds + uid
                }
                tx.update(
                    docRef,
                    mapOf(
                        "readyPlayerIds" to nextReady,
                        "lastEventText" to if (uid in nextReady) "Player ready!" else "Player unreadied.",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun startMatch(match: OnlineMatchDoc): Result<Unit> {
        val path = "matches/${match.id}"
        return try {
            val uid = requireUserId()
            if (match.hostId != uid) return Result.failure(IllegalStateException("Only host can start"))
            val docRef = db.collection("matches").document(match.id)
            db.runTransaction { tx ->
                val live = tx.get(docRef).toObject(OnlineMatchDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Match not found")
                if (live.hostId != uid) throw IllegalStateException("Only host can start")
                if (live.gameStatus != "waiting") throw IllegalStateException("Match already active")
                tx.update(
                    docRef,
                    mapOf(
                        "gameStatus" to "playing",
                        "currentTurnIndex" to 0,
                        "turnNumber" to 1,
                        "lastEventText" to "Match started! Roll the dice!",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun findCompatiblePublicRoom(boardSize: BoardSize? = null, gameMode: GameMode? = null): Result<OnlineMatchDoc?> {
        return try {
            requireUserId()
            val snap = db.collection("matches")
                .whereEqualTo("publicRoom", true)
                .get()
                .await()
            val match = snap.toObjects(OnlineMatchDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.gameStatus == "waiting" && it.playerIds.size < 4 }
                .filter { GameEngine.isRulesVersionCompatible(RULES_VERSION, it.rulesVersion.toInt()) }
                .filter { boardSize == null || it.boardSize == boardSize.totalTiles.toLong() }
                .filter { gameMode == null || it.gameMode == gameMode.name }
                .maxByOrNull { it.playerIds.size }
            Result.success(match)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Executes a turn using the exact same deterministic GameEngine rules as offline/local/Bluetooth modes.
     * Note: For competitive ranked tamper-resistance against modified clients, dice RNG and turn execution
     * must be moved into a Firebase Cloud Function (not deployable from this offline sandbox).
     */
    suspend fun submitOnlineRoll(match: OnlineMatchDoc): Result<Int> {
        val path = "matches/${match.id}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("matches").document(match.id)
            val rollValue = db.runTransaction { tx ->
                val live = tx.get(docRef).toObject(OnlineMatchDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Match not found")
                if (live.gameStatus != "playing") throw IllegalStateException("Match not playing")
                val turnIdx = live.currentTurnIndex.toInt().coerceIn(0, (live.playerIds.size - 1).coerceAtLeast(0))
                if (live.playerIds.getOrNull(turnIdx) != uid) {
                    throw IllegalStateException("Not your turn")
                }

                val size = BoardSize.entries.firstOrNull { it.totalTiles.toLong() == live.boardSize } ?: BoardSize.CLASSIC_100
                val mode = GameMode.entries.firstOrNull { it.name == live.gameMode } ?: GameMode.CLASSIC
                val theme = BoardTheme.entries.firstOrNull { it.name == live.themeId } ?: BoardTheme.CLASSIC_WOOD
                val board = decodeBoardConfig(live)
                val playerMaps = live.playersState.map { it.toMutableMap() }
                val sharedRevealed = playerMaps.flatMap { m ->
                    (m["revealedTiles"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty()
                }.toMutableSet()

                val playerStates = playerMaps.mapIndexed { idx, m ->
                    PlayerState(
                        id = (m["uid"] as? String) ?: live.playerIds.getOrElse(idx) { "p_$idx" },
                        name = (m["name"] as? String) ?: "Player ${idx + 1}",
                        isHuman = true,
                        position = ((m["position"] as? Number)?.toInt() ?: 1).coerceIn(1, size.totalTiles),
                        shields = ((m["shields"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                        frozenTurns = ((m["frozenTurns"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                        immunityTurns = ((m["immunityTurns"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                        curseTurns = ((m["curseTurns"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                        hp = ((m["health"] as? Number)?.toInt() ?: 3).coerceIn(0, 5),
                        rewardsCollected = ((m["rewardsCollected"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                        revealedHiddenTiles = sharedRevealed.toSet()
                    )
                }

                val engineState = GameMatchState(
                    matchId = live.id,
                    config = MatchConfig(
                        boardSize = size,
                        theme = theme,
                        gameMode = mode,
                        snakeCount = board.snakes.size,
                        ladderCount = board.ladders.size,
                        hiddenTraps = true,
                        hiddenBoard = mode != GameMode.CLASSIC,
                        exactFinish = mode != GameMode.SPEED_RACE,
                        environmentalEvents = mode == GameMode.CHAOS || mode == GameMode.ADVENTURE || mode == GameMode.PARTY,
                        rulesVersion = live.rulesVersion.toInt()
                    ),
                    board = board,
                    players = playerStates,
                    currentTurnIndex = turnIdx,
                    turnNumber = live.turnNumber.toInt(),
                    winnerId = live.winnerId.ifBlank { null },
                    isOnlineMatch = true,
                    revealedBoardTiles = sharedRevealed.toSet()
                )

                val roll = random.nextInt(6) + 1
                val nextEngine = GameEngine.executeTurn(engineState, listOf(roll))
                val updatedRevealed = nextEngine.revealedBoardTiles.toList()

                val updatedMaps = playerMaps.mapIndexed { idx, m ->
                    val ps = nextEngine.players.getOrNull(idx)
                    if (ps != null) {
                        m["position"] = ps.position
                        m["shields"] = ps.shields
                        m["frozenTurns"] = ps.frozenTurns
                        m["immunityTurns"] = ps.immunityTurns
                        m["curseTurns"] = ps.curseTurns
                        m["health"] = ps.hp
                        m["rewardsCollected"] = ps.rewardsCollected
                        m["revealedTiles"] = updatedRevealed.take(120)
                    }
                    m
                }

                val won = nextEngine.isFinished
                val eventText = nextEngine.lastTurnEvent?.effectDetail
                    ?: "${playerStates[turnIdx].name} rolled $roll"

                tx.update(
                    docRef,
                    mapOf(
                        "playersState" to updatedMaps,
                        "currentTurnIndex" to nextEngine.currentTurnIndex,
                        "lastDiceRoll" to roll,
                        "lastEventText" to eventText.take(240),
                        "gameStatus" to if (won) "finished" else "playing",
                        "winnerId" to (nextEngine.winnerId ?: ""),
                        "turnNumber" to (live.turnNumber + 1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                roll
            }.await()
            Result.success(rollValue)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun skipDisconnectedTurn(match: OnlineMatchDoc): Result<Unit> {
        val path = "matches/${match.id}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("matches").document(match.id)
            db.runTransaction { tx ->
                val live = tx.get(docRef).toObject(OnlineMatchDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Match not found")
                if (live.hostId != uid) throw IllegalStateException("Only host can skip a stalled turn")
                if (live.gameStatus != "playing" || live.playerIds.size < 2) {
                    throw IllegalStateException("Cannot skip turn")
                }
                val curIdx = live.currentTurnIndex.toInt().coerceIn(0, live.playerIds.size - 1)
                val nextIdx = (curIdx + 1) % live.playerIds.size
                val skippedName = (live.playersState.getOrNull(curIdx)?.get("name") as? String) ?: "Player"
                tx.update(
                    docRef,
                    mapOf(
                        "currentTurnIndex" to nextIdx,
                        "lastEventText" to "Host passed $skippedName's disconnected turn.",
                        "turnNumber" to (live.turnNumber + 1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMatchPresence(match: OnlineMatchDoc, online: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: return Result.success(Unit)
        if (uid !in match.playerIds) return Result.success(Unit)
        val path = "matches/${match.id}/presence/$uid"
        return try {
            val ref = db.collection("matches").document(match.id).collection("presence").document(uid)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "matchId" to match.id,
                        "memberUids" to match.playerIds,
                        "online" to online,
                        "lastSeenAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "memberUids" to match.playerIds,
                        "online" to online,
                        "lastSeenAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun publishReleaseLink(
        versionCode: Int,
        versionName: String,
        apkUrl: String,
        releaseNotes: String
    ): Result<Unit> {
        val cleanUrl = apkUrl.trim()
        if (!cleanUrl.startsWith("https://")) {
            return Result.failure(IllegalArgumentException("APK link must start with https://"))
        }
        val cleanVerName = versionName.trim().take(32)
        if (cleanVerName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Version name cannot be empty"))
        }
        val path = "appReleases/latest"
        return try {
            val uid = requireUserId()
            val ref = db.collection("appReleases").document("latest")
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "ownerUid" to uid,
                        "versionCode" to versionCode.coerceIn(1, 1000000),
                        "versionName" to cleanVerName,
                        "apkUrl" to cleanUrl.take(500),
                        "releaseNotes" to releaseNotes.trim().take(400),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "versionCode" to versionCode.coerceIn(1, 1000000),
                        "versionName" to cleanVerName,
                        "apkUrl" to cleanUrl.take(500),
                        "releaseNotes" to releaseNotes.trim().take(400),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun requestRematch(match: OnlineMatchDoc): Result<Unit> {
        val path = "matches/${match.id}"
        return try {
            val uid = requireUserId()
            if (match.hostId != uid) return Result.failure(IllegalStateException("Only host can trigger rematch"))
            val resetPlayers = match.playersState.map { p ->
                p.toMutableMap().apply {
                    put("position", 1)
                    put("shields", 0)
                    put("frozenTurns", 0)
                }
            }
            db.collection("matches").document(match.id).update(
                mapOf(
                    "gameStatus" to "waiting",
                    "readyPlayerIds" to listOf(uid),
                    "playersState" to resetPlayers,
                    "currentTurnIndex" to 0,
                    "lastDiceRoll" to 0,
                    "lastEventText" to "Host started a rematch lobby!",
                    "winnerId" to "",
                    "turnNumber" to 0,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        match: OnlineMatchDoc,
        senderName: String,
        text: String,
        isEmoji: Boolean
    ): Result<Unit> {
        val clean = text.trim().take(200)
        if (clean.isEmpty()) return Result.success(Unit)
        val path = "matches/${match.id}/messages"
        return try {
            val uid = requireUserId()
            db.collection("matches").document(match.id).collection("messages").document().set(
                mapOf(
                    "senderId" to uid,
                    "senderName" to senderName.take(30).ifBlank { "Player" },
                    "text" to clean,
                    "emojiReaction" to isEmoji,
                    "memberUids" to match.playerIds,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun claimVerifiedMatchRank(
        matchId: String,
        isWin: Boolean,
        pointsDelta: Int,
        username: String,
        avatarId: String,
        playerLevel: Int
    ): Result<Unit> {
        val path = "leaderboards/${auth.currentUser?.uid ?: "unauth"}"
        return try {
            val uid = requireUserId()
            val lbRef = db.collection("leaderboards").document(uid)
            val claimRef = db.collection("users").document(uid).collection("claimedRewards").document(matchId)
            db.runTransaction { tx ->
                val claimSnap = tx.get(claimRef)
                if (claimSnap.exists()) return@runTransaction
                val lbSnap = tx.get(lbRef)
                if (!lbSnap.exists()) return@runTransaction
                val lastClaimed = lbSnap.getString("lastVerifiedMatchId") ?: ""
                if (lastClaimed == matchId) return@runTransaction
                val curWins = lbSnap.getLong("wins") ?: 0L
                val curPoints = lbSnap.getLong("points") ?: 0L
                val safeDelta = pointsDelta.coerceIn(0, 250)
                tx.set(
                    claimRef,
                    mapOf(
                        "userId" to uid,
                        "matchId" to matchId,
                        "pointsDelta" to safeDelta,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    lbRef,
                    mapOf(
                        "username" to username.take(30).ifBlank { "Player" },
                        "avatarId" to avatarId,
                        "wins" to (curWins + if (isWin) 1L else 0L),
                        "points" to (curPoints + safeDelta),
                        "playerLevel" to playerLevel.coerceAtLeast(1),
                        "lastVerifiedMatchId" to matchId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun decodeBoardConfig(match: OnlineMatchDoc): BoardConfig {
        val size = BoardSize.entries.firstOrNull { it.totalTiles.toLong() == match.boardSize }
            ?: BoardSize.CLASSIC_100
        val snakes = match.boardSnakes.mapNotNull { m ->
            val h = (m["head"] as? Number)?.toInt() ?: return@mapNotNull null
            val t = (m["tail"] as? Number)?.toInt() ?: return@mapNotNull null
            val typeName = m["type"] as? String ?: "SNAKE"
            val type = TrapType.entries.firstOrNull { it.name == typeName } ?: TrapType.SNAKE
            SnakeLink(h, t, type)
        }
        val ladders = match.boardLadders.mapNotNull { m ->
            val b = (m["bottom"] as? Number)?.toInt() ?: return@mapNotNull null
            val top = (m["top"] as? Number)?.toInt() ?: return@mapNotNull null
            val typeName = m["type"] as? String ?: "MAGIC_LADDER"
            val type = RewardType.entries.firstOrNull { it.name == typeName } ?: RewardType.MAGIC_LADDER
            LadderLink(b, top, type)
        }
        val specials = mutableMapOf<Int, SpecialTile>()
        match.boardSpecials.forEach { m ->
            val tile = (m["tile"] as? Number)?.toInt() ?: return@forEach
            val trapName = m["trap"] as? String ?: ""
            val rewName = m["reward"] as? String ?: ""
            val specName = m["special"] as? String ?: ""
            specials[tile] = SpecialTile(
                tile = tile,
                trapType = TrapType.entries.firstOrNull { it.name == trapName },
                rewardType = RewardType.entries.firstOrNull { it.name == rewName },
                specialType = SpecialTileType.entries.firstOrNull { it.name == specName }
            )
        }
        return BoardConfig(size, snakes, ladders, specials)
    }

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) { append(chars[random.nextInt(chars.length)]) }
        }
    }
}

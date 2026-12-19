package com.example.data.local

import com.example.game.engine.AiDifficulty
import com.example.game.engine.AiPersonality
import com.example.game.engine.BoardConfig
import com.example.game.engine.BoardSize
import com.example.game.engine.BoardTheme
import com.example.game.engine.DiceType
import com.example.game.engine.GameMatchState
import com.example.game.engine.GameMode
import com.example.game.engine.LadderLink
import com.example.game.engine.MatchConfig
import com.example.game.engine.PlayerState
import com.example.game.engine.PowerUpType
import com.example.game.engine.RULES_VERSION
import com.example.game.engine.RandomizationLevel
import com.example.game.engine.RewardType
import com.example.game.engine.SnakeLink
import com.example.game.engine.SpecialTile
import com.example.game.engine.SpecialTileType
import com.example.game.engine.TrapType
import com.example.ui.viewmodel.TournamentState
import org.json.JSONArray
import org.json.JSONObject

/**
 * Dependency-free JSON serializer for persisting unfinished matches and tournament state
 * safely inside Room without introducing fragile Java serialization or extra dependencies.
 */
object MatchSnapshotSerializer {

    fun encodeMatch(state: GameMatchState): String {
        val root = JSONObject()
        root.put("matchId", state.matchId)
        root.put("rulesVersion", state.rulesVersion)
        root.put("currentTurnIndex", state.currentTurnIndex)
        root.put("turnNumber", state.turnNumber)
        root.put("winnerId", state.winnerId ?: "")
        root.put("winningTeamIndex", state.winningTeamIndex ?: -1)
        root.put("startedAtMs", state.startedAtMs)
        root.put("isOnlineMatch", state.isOnlineMatch)
        root.put("isPassAndPlay", state.isPassAndPlay)

        val c = state.config
        root.put(
            "config",
            JSONObject()
                .put("boardSize", c.boardSize.name)
                .put("theme", c.theme.name)
                .put("gameMode", c.gameMode.name)
                .put("diceType", c.diceType.name)
                .put("randomizationLevel", c.randomizationLevel.name)
                .put("snakeCount", c.snakeCount)
                .put("ladderCount", c.ladderCount)
                .put("trapFrequency", c.trapFrequency.toDouble())
                .put("rewardFrequency", c.rewardFrequency.toDouble())
                .put("hiddenTraps", c.hiddenTraps)
                .put("hiddenBoard", c.hiddenBoard)
                .put("exactFinish", c.exactFinish)
                .put("environmentalEvents", c.environmentalEvents)
                .put("startingPowerUps", c.startingPowerUps)
                .put("turnTimerSeconds", c.turnTimerSeconds)
                .put("seed", c.seed)
                .put("rulesVersion", c.rulesVersion)
                .put("dailyDateKey", c.dailyDateKey ?: "")
        )

        val b = state.board
        val snakesArr = JSONArray().apply {
            b.snakes.forEach {
                put(JSONObject().put("head", it.head).put("tail", it.tail).put("trapType", it.trapType.name))
            }
        }
        val laddersArr = JSONArray().apply {
            b.ladders.forEach {
                put(JSONObject().put("bottom", it.bottom).put("top", it.top).put("rewardType", it.rewardType.name))
            }
        }
        val specialsArr = JSONArray().apply {
            b.specials.values.forEach { s ->
                put(
                    JSONObject()
                        .put("tile", s.tile)
                        .put("trapType", s.trapType?.name ?: "")
                        .put("rewardType", s.rewardType?.name ?: "")
                        .put("specialType", s.specialType?.name ?: "")
                        .put("hidden", s.hidden)
                )
            }
        }
        root.put(
            "board",
            JSONObject()
                .put("boardSize", b.boardSize.name)
                .put("snakes", snakesArr)
                .put("ladders", laddersArr)
                .put("specials", specialsArr)
        )

        val playersArr = JSONArray()
        state.players.forEach { p ->
            val invObj = JSONObject().apply { p.inventory.forEach { (k, v) -> put(k.name, v) } }
            val cdObj = JSONObject().apply { p.cooldowns.forEach { (k, v) -> put(k.name, v) } }
            val usesObj = JSONObject().apply { p.usesRemaining.forEach { (k, v) -> put(k.name, v) } }
            val revArr = JSONArray().apply { p.revealedHiddenTiles.forEach { put(it) } }
            playersArr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("isHuman", p.isHuman)
                    .put("aiDifficulty", p.aiDifficulty?.name ?: "")
                    .put("aiPersonality", p.aiPersonality?.name ?: "")
                    .put("teamIndex", p.teamIndex)
                    .put("colorIndex", p.colorIndex)
                    .put("pieceId", p.pieceId)
                    .put("diceSkinId", p.diceSkinId)
                    .put("position", p.position)
                    .put("previousPosition", p.previousPosition)
                    .put("hp", p.hp)
                    .put("maxHp", p.maxHp)
                    .put("frozenTurns", p.frozenTurns)
                    .put("curseTurns", p.curseTurns)
                    .put("immunityTurns", p.immunityTurns)
                    .put("shields", p.shields)
                    .put("counterattackActive", p.counterattackActive)
                    .put("doubleDiceActive", p.doubleDiceActive)
                    .put("luckyRerollActive", p.luckyRerollActive)
                    .put("revealedHiddenTiles", revArr)
                    .put("inventory", invObj)
                    .put("cooldowns", cdObj)
                    .put("usesRemaining", usesObj)
                    .put("rollsCount", p.rollsCount)
                    .put("rollSum", p.rollSum)
                    .put("trapsTriggered", p.trapsTriggered)
                    .put("trapsBlocked", p.trapsBlocked)
                    .put("laddersClimbed", p.laddersClimbed)
                    .put("snakesEncountered", p.snakesEncountered)
                    .put("rewardsCollected", p.rewardsCollected)
                    .put("powerUpsUsed", p.powerUpsUsed)
                    .put("xpEarned", p.xpEarned)
                    .put("lowestDip", p.lowestDip)
            )
        }
        root.put("players", playersArr)
        root.put("revealedBoardTiles", JSONArray().apply { state.revealedBoardTiles.forEach { put(it) } })
        root.put("eventLog", JSONArray().apply { state.eventLog.take(35).forEach { put(it) } })
        return root.toString()
    }

    fun decodeMatch(rawJson: String): GameMatchState? = runCatching {
        val root = JSONObject(rawJson)
        val cObj = root.getJSONObject("config")
        val size = BoardSize.entries.firstOrNull { it.name == cObj.optString("boardSize") } ?: BoardSize.CLASSIC_100
        val config = MatchConfig(
            boardSize = size,
            theme = BoardTheme.entries.firstOrNull { it.name == cObj.optString("theme") } ?: BoardTheme.CLASSIC_WOOD,
            gameMode = GameMode.entries.firstOrNull { it.name == cObj.optString("gameMode") } ?: GameMode.CLASSIC,
            diceType = DiceType.entries.firstOrNull { it.name == cObj.optString("diceType") } ?: DiceType.STANDARD,
            randomizationLevel = RandomizationLevel.entries.firstOrNull { it.name == cObj.optString("randomizationLevel") }
                ?: RandomizationLevel.BALANCED,
            snakeCount = cObj.optInt("snakeCount", size.defaultSnakeCount()),
            ladderCount = cObj.optInt("ladderCount", size.defaultLadderCount()),
            trapFrequency = cObj.optDouble("trapFrequency", 0.12).toFloat(),
            rewardFrequency = cObj.optDouble("rewardFrequency", 0.12).toFloat(),
            hiddenTraps = cObj.optBoolean("hiddenTraps", true),
            hiddenBoard = cObj.optBoolean("hiddenBoard", true),
            exactFinish = cObj.optBoolean("exactFinish", true),
            environmentalEvents = cObj.optBoolean("environmentalEvents", false),
            startingPowerUps = cObj.optInt("startingPowerUps", 2),
            turnTimerSeconds = cObj.optInt("turnTimerSeconds", 0),
            seed = cObj.optLong("seed", 1L),
            rulesVersion = cObj.optInt("rulesVersion", RULES_VERSION),
            dailyDateKey = cObj.optString("dailyDateKey", "").ifBlank { null }
        )

        val bObj = root.getJSONObject("board")
        val snakesArr = bObj.optJSONArray("snakes") ?: JSONArray()
        val snakes = (0 until snakesArr.length()).map { i ->
            val o = snakesArr.getJSONObject(i)
            SnakeLink(
                head = o.getInt("head"),
                tail = o.getInt("tail"),
                trapType = TrapType.entries.firstOrNull { it.name == o.optString("trapType") } ?: TrapType.SNAKE
            )
        }
        val laddersArr = bObj.optJSONArray("ladders") ?: JSONArray()
        val ladders = (0 until laddersArr.length()).map { i ->
            val o = laddersArr.getJSONObject(i)
            LadderLink(
                bottom = o.getInt("bottom"),
                top = o.getInt("top"),
                rewardType = RewardType.entries.firstOrNull { it.name == o.optString("rewardType") } ?: RewardType.MAGIC_LADDER
            )
        }
        val specialsArr = bObj.optJSONArray("specials") ?: JSONArray()
        val specials = mutableMapOf<Int, SpecialTile>()
        for (i in 0 until specialsArr.length()) {
            val o = specialsArr.getJSONObject(i)
            val tile = o.getInt("tile")
            specials[tile] = SpecialTile(
                tile = tile,
                trapType = TrapType.entries.firstOrNull { it.name == o.optString("trapType") },
                rewardType = RewardType.entries.firstOrNull { it.name == o.optString("rewardType") },
                specialType = SpecialTileType.entries.firstOrNull { it.name == o.optString("specialType") },
                hidden = o.optBoolean("hidden", false)
            )
        }
        val board = BoardConfig(size, snakes, ladders, specials)

        fun readPowerUpMap(obj: JSONObject?): Map<PowerUpType, Int> {
            if (obj == null) return emptyMap()
            val out = mutableMapOf<PowerUpType, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val type = PowerUpType.entries.firstOrNull { it.name == k } ?: continue
                out[type] = obj.optInt(k, 0)
            }
            return out
        }

        val playersArr = root.getJSONArray("players")
        val players = (0 until playersArr.length()).map { i ->
            val o = playersArr.getJSONObject(i)
            val revArr = o.optJSONArray("revealedHiddenTiles") ?: JSONArray()
            val revSet = (0 until revArr.length()).map { revArr.getInt(it) }.toSet()
            PlayerState(
                id = o.getString("id"),
                name = o.getString("name"),
                isHuman = o.optBoolean("isHuman", true),
                aiDifficulty = AiDifficulty.entries.firstOrNull { it.name == o.optString("aiDifficulty") },
                aiPersonality = AiPersonality.entries.firstOrNull { it.name == o.optString("aiPersonality") },
                teamIndex = o.optInt("teamIndex", 0),
                colorIndex = o.optInt("colorIndex", i),
                pieceId = o.optString("pieceId", "CROWN"),
                diceSkinId = o.optString("diceSkinId", "IVORY_GOLD"),
                position = o.optInt("position", 1).coerceIn(1, size.totalTiles),
                previousPosition = o.optInt("previousPosition", 1).coerceIn(1, size.totalTiles),
                hp = o.optInt("hp", 3),
                maxHp = o.optInt("maxHp", 3),
                frozenTurns = o.optInt("frozenTurns", 0),
                curseTurns = o.optInt("curseTurns", 0),
                immunityTurns = o.optInt("immunityTurns", 0),
                shields = o.optInt("shields", 0),
                counterattackActive = o.optBoolean("counterattackActive", false),
                doubleDiceActive = o.optBoolean("doubleDiceActive", false),
                luckyRerollActive = o.optBoolean("luckyRerollActive", false),
                revealedHiddenTiles = revSet,
                inventory = readPowerUpMap(o.optJSONObject("inventory")),
                cooldowns = readPowerUpMap(o.optJSONObject("cooldowns")),
                usesRemaining = readPowerUpMap(o.optJSONObject("usesRemaining")),
                rollsCount = o.optInt("rollsCount", 0),
                rollSum = o.optInt("rollSum", 0),
                trapsTriggered = o.optInt("trapsTriggered", 0),
                trapsBlocked = o.optInt("trapsBlocked", 0),
                laddersClimbed = o.optInt("laddersClimbed", 0),
                snakesEncountered = o.optInt("snakesEncountered", 0),
                rewardsCollected = o.optInt("rewardsCollected", 0),
                powerUpsUsed = o.optInt("powerUpsUsed", 0),
                xpEarned = o.optInt("xpEarned", 0),
                lowestDip = o.optInt("lowestDip", 1)
            )
        }
        if (players.isEmpty()) return@runCatching null

        val boardRevArr = root.optJSONArray("revealedBoardTiles") ?: JSONArray()
        val boardRev = (0 until boardRevArr.length()).map { boardRevArr.getInt(it) }.toSet()
        val logArr = root.optJSONArray("eventLog") ?: JSONArray()
        val logs = (0 until logArr.length()).map { logArr.optString(it) }
        val winnerRaw = root.optString("winnerId", "").ifBlank { null }
        val winTeamRaw = root.optInt("winningTeamIndex", -1).takeIf { it >= 0 }

        GameMatchState(
            matchId = root.getString("matchId"),
            config = config,
            board = board,
            players = players,
            currentTurnIndex = root.optInt("currentTurnIndex", 0).coerceIn(0, players.lastIndex),
            turnNumber = root.optInt("turnNumber", 1).coerceAtLeast(1),
            winnerId = winnerRaw,
            winningTeamIndex = winTeamRaw,
            eventLog = logs,
            revealedBoardTiles = boardRev,
            startedAtMs = root.optLong("startedAtMs", System.currentTimeMillis()),
            isOnlineMatch = root.optBoolean("isOnlineMatch", false),
            isPassAndPlay = root.optBoolean("isPassAndPlay", false),
            rulesVersion = root.optInt("rulesVersion", RULES_VERSION)
        )
    }.getOrNull()

    fun encodeTournament(state: TournamentState): String {
        val standingsObj = JSONObject().apply {
            state.standings.forEach { (k, v) -> put(k, v) }
        }
        return JSONObject()
            .put("active", state.active)
            .put("currentRound", state.currentRound)
            .put("totalRounds", state.totalRounds)
            .put("standings", standingsObj)
            .put("aiDifficulty", state.aiDifficulty.name)
            .toString()
    }

    fun decodeTournament(rawJson: String): TournamentState = runCatching {
        if (rawJson.isBlank()) return@runCatching TournamentState()
        val o = JSONObject(rawJson)
        val sObj = o.optJSONObject("standings")
        val standings = mutableMapOf<String, Int>()
        if (sObj != null) {
            val keys = sObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                standings[k] = sObj.optInt(k, 0)
            }
        }
        TournamentState(
            active = o.optBoolean("active", false),
            currentRound = o.optInt("currentRound", 1),
            totalRounds = o.optInt("totalRounds", 3),
            standings = standings,
            aiDifficulty = AiDifficulty.entries.firstOrNull { it.name == o.optString("aiDifficulty") } ?: AiDifficulty.NORMAL
        )
    }.getOrDefault(TournamentState())
}

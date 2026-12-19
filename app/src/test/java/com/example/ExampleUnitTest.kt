package com.example

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.example.bluetooth.BluetoothProtocol
import com.example.data.local.GameSpeed
import com.example.distribution.RemoteUpdateManager
import com.example.game.engine.AiDifficulty
import com.example.game.engine.BoardGenerator
import com.example.game.engine.BoardSize
import com.example.game.engine.BoardTheme
import com.example.game.engine.GameEngine
import com.example.game.engine.MatchConfig
import com.example.game.engine.PlayerSpec
import com.example.game.engine.PowerUpType
import com.example.ui.components.BoardCurveMath
import org.junit.Assert.*
import org.junit.Test

/**
 * Local unit tests for board generation, serpentine coordinate mapping, turn execution,
 * SWAP_POSITION removal, Bluetooth power-up filtering, and remote manifest URL/SHA-256 checks.
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun extendedBoardsBeyond100_generateValidReachableLayouts() {
    BoardSize.entries.forEach { size ->
      val config = MatchConfig(
        boardSize = size,
        snakeCount = size.defaultSnakeCount(),
        ladderCount = size.defaultLadderCount(),
        seed = 12345L + size.totalTiles
      )
      val board = BoardGenerator.generateBoard(config)
      assertEquals(size.totalTiles, board.boardSize.totalTiles)
      assertTrue(board.snakes.size <= 30)
      assertTrue(board.ladders.size <= 30)
      assertTrue(board.snakes.all { it.head > it.tail && it.head < size.totalTiles && it.tail >= 2 })
      assertTrue(board.ladders.all { it.top > it.bottom && it.top < size.totalTiles && it.bottom >= 2 })

      // Verify tile 1 -> totalTiles reachability via BFS
      val maxTile = size.totalTiles
      val snakeMap = board.snakes.associateBy { it.head }
      val ladderMap = board.ladders.associateBy { it.bottom }
      val visited = BooleanArray(maxTile + 1)
      val queue = ArrayDeque<Int>()
      queue.add(1)
      visited[1] = true
      var reachedFinish = false
      while (queue.isNotEmpty()) {
        val cur = queue.removeFirst()
        if (cur == maxTile) {
          reachedFinish = true
          break
        }
        for (roll in 1..6) {
          var next = cur + roll
          if (next > maxTile) continue
          ladderMap[next]?.let { next = it.top }
          snakeMap[next]?.let { next = it.tail }
          if (!visited[next]) {
            visited[next] = true
            queue.add(next)
          }
        }
      }
      assertTrue("Finish tile $maxTile should be reachable", reachedFinish)
    }
  }

  @Test
  fun serpentineGridMapping_handles300TileLegendBoard() {
    val (row1, col1) = BoardGenerator.tileToGrid(1, BoardSize.LEGEND_300)
    assertEquals(29, row1)
    assertEquals(0, col1)

    val (row300, col300) = BoardGenerator.tileToGrid(300, BoardSize.LEGEND_300)
    assertEquals(0, row300)
    assertEquals(0, col300) // rowFromBottom = 29 (odd) -> right-to-left -> tile 300 at col 0
  }

  @Test
  fun gameEngine_executesTurnsOnExtendedBoard() {
    val config = MatchConfig.presetStandard(BoardSize.LEGEND_300)
    val match = GameEngine.createMatch(
      matchId = "test_300",
      config = config,
      playerSpecs = listOf(
        PlayerSpec(id = "p1", name = "Hero", isHuman = true),
        PlayerSpec(id = "ai1", name = "Bot", isHuman = false)
      )
    )
    val afterTurn = GameEngine.executeTurn(match, listOf(6))
    assertEquals(2, afterTurn.turnNumber)
    assertTrue(afterTurn.players[0].position >= 2)
  }

  @Test
  fun passAndPlayMatch_preservesSeatsSkinsAndMysteryReveals() {
    val config = MatchConfig.presetStandard(BoardSize.EASY_50).copy(hiddenBoard = true, seed = 99L)
    val match = GameEngine.createMatch(
      matchId = "pass_play_test",
      config = config,
      playerSpecs = listOf(
        PlayerSpec(id = "p1", name = "Maya", isHuman = true, pieceId = "CROWN", diceSkinId = "IVORY_GOLD"),
        PlayerSpec(id = "p2", name = "Leo", isHuman = true, pieceId = "STAR", diceSkinId = "NEON_CYAN"),
        PlayerSpec(id = "b1", name = "Ace Bot", isHuman = false, aiDifficulty = AiDifficulty.HARD, pieceId = "DRAGON", diceSkinId = "OBSIDIAN_RUBY")
      ),
      isPassAndPlay = true
    )

    assertTrue(match.isPassAndPlay)
    assertTrue(match.config.hiddenBoard)
    assertEquals("IVORY_GOLD", match.players[0].diceSkinId)
    assertEquals("STAR", match.players[1].pieceId)
    assertEquals("NEON_CYAN", match.players[1].diceSkinId)
    assertEquals("OBSIDIAN_RUBY", match.players[2].diceSkinId)
    assertEquals(AiDifficulty.HARD, match.players[2].aiDifficulty)

    // Execute two turns and verify revealedHiddenTiles never shrinks across turns
    val afterT1 = GameEngine.executeTurn(match, listOf(4))
    val revealedAfterT1 = afterT1.players.flatMap { it.revealedHiddenTiles }.toSet()
    val afterT2 = GameEngine.executeTurn(afterT1, listOf(3))
    val revealedAfterT2 = afterT2.players.flatMap { it.revealedHiddenTiles }.toSet()
    assertTrue(revealedAfterT2.containsAll(revealedAfterT1))
  }

  @Test
  fun swapPositionPowerUp_isCompletelyRemoved() {
    assertEquals(11, PowerUpType.entries.size)
    assertTrue(PowerUpType.entries.none { it.name == "SWAP_POSITION" })
    assertNull(BluetoothProtocol.validatePowerUpName("SWAP_POSITION"))
    assertNull(BluetoothProtocol.validatePowerUpName("swap_position"))
    assertEquals(PowerUpType.SHIELD, BluetoothProtocol.validatePowerUpName("SHIELD"))
  }

  @Test
  fun remoteUpdateManager_validatesSafeHttpsUrlsAndSha256() {
    assertNotNull(RemoteUpdateManager.validateSafeHttpsUrl("https://example.com/updates/manifest.json"))
    assertNull(RemoteUpdateManager.validateSafeHttpsUrl("http://example.com/updates/manifest.json"))
    assertNull(RemoteUpdateManager.validateSafeHttpsUrl("https://localhost/manifest.json"))
    assertNull(RemoteUpdateManager.validateSafeHttpsUrl("https://127.0.0.1/manifest.json"))
    assertNull(RemoteUpdateManager.validateSafeHttpsUrl("https://192.168.1.1/manifest.json"))
    assertNull(RemoteUpdateManager.validateSafeHttpsUrl("https://10.0.0.5/manifest.json"))
    assertNull(RemoteUpdateManager.validateSafeHttpsUrl("https://169.254.169.254/latest/meta-data"))
    assertNull(RemoteUpdateManager.validateSafeHttpsUrl("https://printer.local/manifest.json"))

    assertTrue(RemoteUpdateManager.isValidSha256Hex(""))
    assertTrue(RemoteUpdateManager.isValidSha256Hex("a".repeat(64)))
    assertTrue(RemoteUpdateManager.isValidSha256Hex("0123456789abcdef".repeat(4)))
    assertFalse(RemoteUpdateManager.isValidSha256Hex("not-a-hash"))
    assertFalse(RemoteUpdateManager.isValidSha256Hex("a".repeat(63)))
  }

  @Test
  fun boardThemes_preserveLegacyNamesAndIncludeNewRealms() {
    val names = BoardTheme.entries.map { it.name }.toSet()
    assertEquals(8, names.size)
    val expected = setOf(
      "CLASSIC_WOOD",
      "JUNGLE",
      "FANTASY_KINGDOM",
      "TREASURE_ISLAND",
      "NEON_ARCADE",
      "ELEMENTAL_WORLDS",
      "VOLCANIC_KINGDOM",
      "FROZEN_REALM"
    )
    assertEquals(expected, names)
  }

  @Test
  fun gameSpeeds_orderMonotonicallyFromRelaxedToInstant() {
    assertEquals(
      listOf(GameSpeed.RELAXED, GameSpeed.NORMAL, GameSpeed.FAST, GameSpeed.INSTANT),
      GameSpeed.entries.toList()
    )
    val delays = GameSpeed.entries.map { it.stepDelayMs }
    assertTrue(delays.zipWithNext().all { (a, b) -> a > b })
    assertEquals(0L, GameSpeed.INSTANT.stepDelayMs)
  }

  @Test
  fun boardCurveMath_evalCubicHitsExactEndpoints() {
    val head = Offset(120f, 80f)
    val tail = Offset(300f, 440f)
    val curve = BoardCurveMath.snakeCurve(head = head, tail = tail, cellW = 60f, index = 0)
    val start = BoardCurveMath.evalCubic(curve, 0f)
    val end = BoardCurveMath.evalCubic(curve, 1f)
    val mid = BoardCurveMath.evalCubic(curve, 0.5f)
    assertEquals(head.x, start.x, 0.001f)
    assertEquals(head.y, start.y, 0.001f)
    assertEquals(tail.x, end.x, 0.001f)
    assertEquals(tail.y, end.y, 0.001f)
    assertTrue(mid.y > head.y && mid.y < tail.y)
  }

  @Test
  fun boardCurveMath_clampPanOffsetBoundsScaledContent() {
    val viewport = Size(400f, 600f)
    val content = Size(400f, 600f)
    // At 1x zoom, panning is locked to origin
    assertEquals(
      Offset.Zero,
      BoardCurveMath.clampPanOffset(Offset(150f, -200f), zoom = 1f, viewportSize = viewport, contentSize = content)
    )
    // At 2x zoom, max pan is (200, 300)
    val clamped = BoardCurveMath.clampPanOffset(
      Offset(500f, -450f),
      zoom = 2f,
      viewportSize = viewport,
      contentSize = content
    )
    assertEquals(200f, clamped.x, 0.001f)
    assertEquals(-300f, clamped.y, 0.001f)
  }

  @Test
  fun dailySeed_isDeterministicAndVariesByDate() {
    val s1 = BoardGenerator.dailySeed("2026-12-19")
    val s2 = BoardGenerator.dailySeed("2026-12-19")
    val s3 = BoardGenerator.dailySeed("2026-12-20")
    assertEquals(s1, s2)
    assertNotEquals(s1, s3)
  }

  @Test
  fun boardGenerator_validatesAllSizesAndPureClassicMode() {
    BoardSize.entries.forEach { size ->
      val board = BoardGenerator.generateBoard(
        MatchConfig(
          boardSize = size,
          snakeCount = size.defaultSnakeCount(),
          ladderCount = size.defaultLadderCount(),
          seed = 777L + size.totalTiles
        )
      )
      assertTrue("Board ${size.name} must pass validation", BoardGenerator.isValidBoard(board))
    }

    val pureClassic = BoardGenerator.generateBoard(
      MatchConfig(
        boardSize = BoardSize.CLASSIC_100,
        gameMode = com.example.game.engine.GameMode.CLASSIC,
        snakeCount = 8,
        ladderCount = 8,
        trapFrequency = 0f,
        rewardFrequency = 0f,
        seed = 42L
      )
    )
    assertTrue("Pure classic should omit non-snake special traps/rewards", pureClassic.specials.isEmpty())
    assertTrue(BoardGenerator.isValidBoard(pureClassic))
  }

  @Test
  fun rulesVersionCompatibility_andTurnStatTracking() {
    assertTrue(GameEngine.isRulesVersionCompatible(remoteVersion = com.example.game.engine.RULES_VERSION))
    assertFalse(GameEngine.isRulesVersionCompatible(remoteVersion = com.example.game.engine.RULES_VERSION + 1))

    val config = MatchConfig.presetStandard(BoardSize.EASY_50).copy(seed = 123L, startingPowerUps = 1)
    val match = GameEngine.createMatch(
      matchId = "rules_test",
      config = config,
      playerSpecs = listOf(
        PlayerSpec(id = "p1", name = "A", isHuman = true),
        PlayerSpec(id = "ai1", name = "B", isHuman = false, aiDifficulty = AiDifficulty.HARD, aiPersonality = com.example.game.engine.AiPersonality.CAUTIOUS)
      )
    )
    assertEquals(com.example.game.engine.RULES_VERSION, match.rulesVersion)
    assertEquals(com.example.game.engine.AiPersonality.CAUTIOUS, match.players[1].aiPersonality)
    val next = GameEngine.executeTurn(match, listOf(3))
    assertTrue(next.players[0].rollsCount >= 1)
    assertTrue(next.players[0].rollSum >= 3)
  }

  @Test
  fun aiEngine_respectsFogOfWarFairnessAndSurvivalLowHp() {
    assertEquals(4, com.example.game.engine.AiPersonality.entries.size)

    val hiddenConfig = MatchConfig(
      boardSize = BoardSize.EASY_50,
      gameMode = com.example.game.engine.GameMode.SURVIVAL,
      hiddenBoard = true,
      hiddenTraps = true,
      startingPowerUps = 0,
      seed = 55L
    )
    val base = GameEngine.createMatch(
      matchId = "ai_fairness",
      config = hiddenConfig,
      playerSpecs = listOf(
        PlayerSpec(id = "p1", name = "Human", isHuman = true),
        PlayerSpec(id = "ai1", name = "FairBot", isHuman = false, aiDifficulty = AiDifficulty.NORMAL, aiPersonality = com.example.game.engine.AiPersonality.BALANCED)
      )
    )
    // Give AI a shield and low HP in Survival mode -> should prioritize protection
    val lowHpPlayers = base.players.mapIndexed { idx, ps ->
      if (idx == 1) ps.copy(
        hp = 1,
        shields = 0,
        immunityTurns = 0,
        inventory = mapOf(PowerUpType.SHIELD to 1),
        usesRemaining = mapOf(PowerUpType.SHIELD to 1)
      ) else ps
    }
    val survivalDecision = com.example.game.engine.AiEngine.decidePowerUpBeforeRoll(
      state = base.copy(players = lowHpPlayers),
      aiIndex = 1
    )
    assertEquals(PowerUpType.SHIELD, survivalDecision.powerUp)

    // With full HP and an unrevealed trap ahead, AI must NOT react specifically with SHIELD to an unseen tile
    val healthyPlayers = base.players.mapIndexed { idx, ps ->
      if (idx == 1) ps.copy(
        hp = 3,
        position = 1,
        inventory = mapOf(PowerUpType.SHIELD to 1),
        usesRemaining = mapOf(PowerUpType.SHIELD to 1)
      ) else ps
    }
    val boardWithHiddenTrapAt3 = base.board.copy(
      specials = mapOf(
        3 to com.example.game.engine.SpecialTile(
          tile = 3,
          trapType = com.example.game.engine.TrapType.VOLCANO,
          hidden = true
        )
      ),
      snakes = emptyList(),
      ladders = emptyList()
    )
    val hiddenDecision = com.example.game.engine.AiEngine.decidePowerUpBeforeRoll(
      state = base.copy(
        board = boardWithHiddenTrapAt3,
        players = healthyPlayers,
        revealedBoardTiles = emptySet()
      ),
      aiIndex = 1,
      rng = kotlin.random.Random(1)
    )
    assertNull("AI must not peek at unrevealed hidden trap tile", hiddenDecision.powerUp)
  }

  @Test
  fun bluetoothProtocolV2_deduplicatesActionIds() {
    assertEquals(2, BluetoothProtocol.PROTOCOL_VERSION)
    val tracker = BluetoothProtocol.ProcessedActionTracker(maxEntries = 3)
    assertTrue(tracker.markIfNew("act_1"))
    assertFalse("Duplicate actionId must be rejected", tracker.markIfNew("act_1"))
    assertTrue(tracker.markIfNew("act_2"))
    assertTrue(tracker.markIfNew("act_3"))
    assertTrue(tracker.markIfNew("act_4")) // evicts act_1
    assertTrue("Evicted actionId may be processed again", tracker.markIfNew("act_1"))
    tracker.clear()
    assertTrue(tracker.markIfNew("act_2"))
  }

  @Test
  fun appDatabaseMigration1To2_hasExpectedVersions() {
    assertEquals(1, com.example.data.local.AppDatabase.MIGRATION_1_2.startVersion)
    assertEquals(2, com.example.data.local.AppDatabase.MIGRATION_1_2.endVersion)
  }

  @Test
  fun gameModes_preserveCoreAndAddOptionalModes() {
    val names = com.example.game.engine.GameMode.entries.map { it.name }.toSet()
    assertTrue(names.contains("CLASSIC"))
    assertTrue(names.contains("ADVENTURE"))
    assertTrue(names.contains("SURVIVAL"))
    assertTrue(names.contains("DAILY_CHALLENGE"))
    assertTrue(names.contains("CHAMPIONSHIP"))
    assertTrue(names.contains("PARTY"))
    assertTrue(com.example.game.engine.GameMode.DAILY_CHALLENGE.isOptionalNewMode)
    assertFalse(com.example.game.engine.GameMode.CLASSIC.isOptionalNewMode)
    assertTrue(com.example.game.engine.GameMode.CLASSIC.rulesList.isNotEmpty())
  }

  @Test
  fun aiEngine_holdsBackWhenFarAheadAndNeverAttacksTrailingHuman() {
    val config = MatchConfig(
      boardSize = BoardSize.CLASSIC_100,
      gameMode = com.example.game.engine.GameMode.ADVENTURE,
      hiddenBoard = false,
      startingPowerUps = 0,
      seed = 101L
    )
    val base = GameEngine.createMatch(
      matchId = "ai_lead_restraint",
      config = config,
      playerSpecs = listOf(
        PlayerSpec(id = "p1", name = "Human", isHuman = true),
        PlayerSpec(
          id = "ai1",
          name = "HardBot",
          isHuman = false,
          aiDifficulty = AiDifficulty.HARD,
          aiPersonality = com.example.game.engine.AiPersonality.AGGRESSIVE
        )
      )
    )
    val leadingAiPlayers = base.players.mapIndexed { idx, ps ->
      when (idx) {
        0 -> ps.copy(position = 20)
        else -> ps.copy(
          position = 50,
          inventory = mapOf(
            PowerUpType.FREEZE_OPPONENT to 2,
            PowerUpType.DOUBLE_DICE to 2,
            PowerUpType.TELEPORT to 2
          ),
          usesRemaining = mapOf(
            PowerUpType.FREEZE_OPPONENT to 2,
            PowerUpType.DOUBLE_DICE to 2,
            PowerUpType.TELEPORT to 2
          )
        )
      }
    }
    repeat(10) { seed ->
      val decision = com.example.game.engine.AiEngine.decidePowerUpBeforeRoll(
        state = base.copy(players = leadingAiPlayers),
        aiIndex = 1,
        rng = kotlin.random.Random(seed)
      )
      assertNull("Hard AI must restrain power-ups when far ahead of the human", decision.powerUp)
    }
  }
}

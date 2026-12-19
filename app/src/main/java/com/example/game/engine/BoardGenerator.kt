package com.example.game.engine

import kotlin.math.abs
import kotlin.random.Random

object BoardGenerator {

    /**
     * Generates a deterministic seed for a given calendar date key (e.g. "2026-12-19").
     */
    fun dailySeed(dateKey: String): Long {
        var h = 1125899906842597L
        for (ch in dateKey) {
            h = 31L * h + ch.code.toLong()
        }
        return if (h == 0L) 20261219L else h
    }

    /**
     * Validates structural invariants: bounds, link directions, no loops, and no overlap with start/finish.
     */
    fun isValidBoard(board: BoardConfig): Boolean {
        val maxTile = board.boardSize.totalTiles
        if (board.snakes.any { it.head <= it.tail || it.head >= maxTile || it.tail < 2 }) return false
        if (board.ladders.any { it.top <= it.bottom || it.top >= maxTile || it.bottom < 2 }) return false
        val snakeHeads = board.snakes.map { it.head }.toSet()
        val ladderBottoms = board.ladders.map { it.bottom }.toSet()
        if (snakeHeads.size != board.snakes.size) return false
        if (ladderBottoms.size != board.ladders.size) return false
        if (snakeHeads.intersect(ladderBottoms).isNotEmpty()) return false
        return true
    }

    /**
     * Converts a 1-based tile number to (rowFromTop, colFromLeft) using alternating serpentine numbering.
     * Row 0 at bottom goes left-to-right (1..10), row 1 above goes right-to-left (20..11), etc.
     */
    fun tileToGrid(tile: Int, boardSize: BoardSize): Pair<Int, Int> {
        val clamped = tile.coerceIn(1, boardSize.totalTiles)
        val zeroBased = clamped - 1
        val rowFromBottom = zeroBased / boardSize.cols
        val colInRow = zeroBased % boardSize.cols
        val colFromLeft = if (rowFromBottom % 2 == 0) colInRow else (boardSize.cols - 1 - colInRow)
        val rowFromTop = (boardSize.rows - 1) - rowFromBottom
        return rowFromTop to colFromLeft
    }

    fun generateBoard(config: MatchConfig): BoardConfig {
        val rng = Random(config.seed)
        val maxTile = config.boardSize.totalTiles
        val occupied = mutableSetOf(1, maxTile)
        val snakes = mutableListOf<SnakeLink>()
        val ladders = mutableListOf<LadderLink>()
        val specials = mutableMapOf<Int, SpecialTile>()

        val minJump = when {
            maxTile <= 50 -> 6
            maxTile <= 100 -> 9
            maxTile <= 150 -> 11
            maxTile <= 200 -> 13
            maxTile <= 250 -> 15
            else -> 17
        }
        val maxJump = when {
            maxTile <= 50 -> 20
            maxTile <= 100 -> 36
            maxTile <= 150 -> 46
            maxTile <= 200 -> 56
            maxTile <= 250 -> 66
            else -> 76
        }

        val maxLinks = config.boardSize.maxSliderLinks()
        val targetLadders = config.ladderCount.coerceIn(2, maxLinks)
        val targetSnakes = config.snakeCount.coerceIn(2, maxLinks)
        val maxAttempts = (maxTile * 6).coerceAtLeast(500)

        // 1. Place Ladders (bottom < top)
        var attempts = 0
        while (ladders.size < targetLadders && attempts < maxAttempts) {
            attempts++
            val bottom = rng.nextInt(2, maxTile - minJump)
            val jump = rng.nextInt(minJump, maxJump + 1)
            val top = (bottom + jump).coerceAtMost(maxTile - 1)
            if (top - bottom < minJump) continue
            if (bottom in occupied || top in occupied) continue
            // Avoid clustering two ladder starts on adjacent tiles
            if (ladders.any { abs(it.bottom - bottom) <= 2 }) continue
            occupied.add(bottom)
            occupied.add(top)
            ladders.add(LadderLink(bottom, top, RewardType.MAGIC_LADDER))
        }

        // 2. Place Snakes (head > tail) ensuring no endless loops or overlap with ladders
        attempts = 0
        while (snakes.size < targetSnakes && attempts < maxAttempts) {
            attempts++
            val head = rng.nextInt(minJump + 3, maxTile - 1)
            val drop = rng.nextInt(minJump, maxJump + 1)
            val tail = (head - drop).coerceAtLeast(2)
            if (head - tail < minJump) continue
            if (head in occupied || tail in occupied) continue
            if (snakes.any { abs(it.head - head) <= 2 }) continue
            // Prevent immediate head near finish unless chaos
            if (config.randomizationLevel == RandomizationLevel.BALANCED && head >= maxTile - 2) continue
            occupied.add(head)
            occupied.add(tail)
            snakes.add(SnakeLink(head, tail, TrapType.SNAKE))
        }

        // 3. Place Negative Traps, Positive Rewards, and Special Tiles
        val nonSnakeTraps = TrapType.entries.filter { it != TrapType.SNAKE }
        val nonLadderRewards = RewardType.entries.filter { it != RewardType.MAGIC_LADDER }
        val specialTypes = SpecialTileType.entries

        val availableTiles = (2 until maxTile).filter { it !in occupied }.shuffled(rng).toMutableList()

        val densityBoost = when (config.randomizationLevel) {
            RandomizationLevel.BALANCED -> 1.0f
            RandomizationLevel.DYNAMIC -> 1.25f
            RandomizationLevel.CHAOTIC -> 1.5f
        }
        val trapCount = if (config.gameMode == GameMode.CLASSIC && config.trapFrequency <= 0.08f) {
            0
        } else {
            ((maxTile * config.trapFrequency * densityBoost).toInt())
                .coerceIn(2, (availableTiles.size / 3).coerceAtLeast(2))
        }
        val rewardCount = if (config.gameMode == GameMode.CLASSIC && config.rewardFrequency <= 0.10f) {
            0
        } else {
            ((maxTile * config.rewardFrequency * densityBoost).toInt())
                .coerceIn(2, (availableTiles.size / 3).coerceAtLeast(2))
        }
        val specialCount = if (config.gameMode == GameMode.CLASSIC && trapCount == 0 && rewardCount == 0) {
            0
        } else {
            (maxTile / 12).coerceIn(4, 18)
                .coerceAtMost((availableTiles.size - trapCount - rewardCount).coerceAtLeast(0))
        }

        // Ensure Final Challenge near the end if room
        val finalCandidate = (maxTile - 4 until maxTile).firstOrNull { it in availableTiles }
        if (finalCandidate != null && specialCount > 0) {
            availableTiles.remove(finalCandidate)
            specials[finalCandidate] = SpecialTile(
                tile = finalCandidate,
                specialType = SpecialTileType.FINAL_CHALLENGE,
                hidden = false
            )
        }

        var idx = 0
        repeat(trapCount) { i ->
            if (idx >= availableTiles.size) return@repeat
            val tile = availableTiles[idx++]
            // Avoid blocking 6 consecutive tiles with traps
            val nearbyTraps = ((tile - 3)..(tile + 3)).count { specials[it]?.trapType != null || snakes.any { s -> s.head == it } }
            if (nearbyTraps < 2) {
                val trap = nonSnakeTraps[i % nonSnakeTraps.size]
                val isHidden = config.hiddenTraps && rng.nextFloat() < 0.45f
                specials[tile] = SpecialTile(tile = tile, trapType = trap, hidden = isHidden)
            }
        }

        repeat(rewardCount) { i ->
            if (idx >= availableTiles.size) return@repeat
            val tile = availableTiles[idx++]
            val reward = nonLadderRewards[i % nonLadderRewards.size]
            specials[tile] = SpecialTile(tile = tile, rewardType = reward, hidden = false)
        }

        repeat(specialCount) { i ->
            if (idx >= availableTiles.size) return@repeat
            val tile = availableTiles[idx++]
            val st = specialTypes[i % specialTypes.size]
            if (st != SpecialTileType.FINAL_CHALLENGE) {
                specials[tile] = SpecialTile(tile = tile, specialType = st, hidden = false)
            }
        }

        val generated = BoardConfig(
            boardSize = config.boardSize,
            snakes = snakes,
            ladders = ladders,
            specials = specials
        )

        // 4. Verify reachability from tile 1 to maxTile via BFS; if unreachable, trim offending snakes
        return ensureReachable(generated)
    }

    private fun ensureReachable(board: BoardConfig): BoardConfig {
        val maxTile = board.boardSize.totalTiles
        val snakeMap = board.snakes.associateBy { it.head }.toMutableMap()
        val ladderMap = board.ladders.associateBy { it.bottom }

        fun canReachFinish(): Boolean {
            val visited = BooleanArray(maxTile + 1)
            val queue = ArrayDeque<Int>()
            queue.add(1)
            visited[1] = true
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                if (cur == maxTile) return true
                for (roll in 1..6) {
                    var next = cur + roll
                    if (next > maxTile) continue
                    // Resolve single snake or ladder jump
                    ladderMap[next]?.let { next = it.top }
                    snakeMap[next]?.let { next = it.tail }
                    if (!visited[next]) {
                        visited[next] = true
                        queue.add(next)
                    }
                }
            }
            return false
        }

        if (canReachFinish()) return board

        // Remove highest-blocking snakes until finish is reachable
        val mutableSnakes = board.snakes.sortedByDescending { it.head }.toMutableList()
        while (!canReachFinish() && mutableSnakes.isNotEmpty()) {
            val removed = mutableSnakes.removeAt(0)
            snakeMap.remove(removed.head)
        }
        return board.copy(snakes = mutableSnakes)
    }
}

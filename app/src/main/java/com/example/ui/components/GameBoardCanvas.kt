package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.engine.BoardConfig
import com.example.game.engine.BoardGenerator
import com.example.game.engine.BoardTheme
import com.example.game.engine.PlayerState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralCrimson
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightObsidian
import com.example.ui.theme.PlayerColors
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun GameBoardCanvas(
    board: BoardConfig,
    theme: BoardTheme,
    players: List<PlayerState>,
    currentPlayerId: String,
    hiddenBoard: Boolean = true,
    animatingOverride: Pair<String, Int>? = null,
    activeSlide: BoardPathSlide? = null,
    trailTiles: List<Int> = emptyList(),
    revealedHiddenTiles: Set<Int> = emptySet(),
    justRevealedTile: Int? = null,
    revealKind: String? = null,
    reducedMotion: Boolean = false,
    autoCameraTracking: Boolean = true,
    onTileClick: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val scope = rememberCoroutineScope()
    val infiniteTransition = rememberInfiniteTransition(label = "boardAmbient")

    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "tokenPulse"
    )
    val shimmer by infiniteTransition.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "mysteryShimmer"
    )
    val ambientPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(6400, easing = LinearEasing), RepeatMode.Restart),
        label = "ambientPhase"
    )
    val snakeLife by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart),
        label = "snakeLife"
    )

    val effectivePulse = if (reducedMotion) 1f else pulse
    val effectiveShimmer = if (reducedMotion) 0.18f else shimmer
    val effectiveSnakeLife = if (reducedMotion) 0f else snakeLife

    val revealAnim = remember { Animatable(1f) }
    LaunchedEffect(justRevealedTile) {
        if (justRevealedTile != null && !reducedMotion) {
            revealAnim.snapTo(0.05f)
            revealAnim.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
        } else {
            revealAnim.snapTo(1f)
        }
    }

    val cols = board.boardSize.cols
    val rows = board.boardSize.rows
    val boardAspect = cols.toFloat() / rows.toFloat()
    val isTallBoard = rows > 10
    val viewportAspect = if (isTallBoard) 10f / 10.6f else boardAspect

    // Intelligent Camera State (never fights manual user pinch/pan gestures)
    val camZoom = remember { Animatable(1f) }
    val camPanX = remember { Animatable(0f) }
    val camPanY = remember { Animatable(0f) }
    var userControllingCamera by remember { mutableStateOf(false) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var lastFocusedTile by remember { mutableFloatStateOf(-1f) }

    val activeFocusTile = when {
        activeSlide != null -> {
            val f = activeSlide.fromTile
            val t = activeSlide.toTile
            (f + (t - f) * activeSlide.progress).toInt().coerceIn(1, board.boardSize.totalTiles)
        }
        animatingOverride != null -> animatingOverride.second
        else -> players.firstOrNull { it.id == currentPlayerId }?.position ?: 1
    }

    // Helper: compute content pixel size when board fits viewport width
    fun boardContentSize(vp: IntSize): Size {
        if (vp.width <= 0 || vp.height <= 0) return Size(1f, 1f)
        val w = vp.width.toFloat()
        val h = w / boardAspect
        return Size(w, h)
    }

    fun targetPanForTile(tile: Int, zoom: Float, vp: IntSize): Offset {
        val content = boardContentSize(vp)
        val (r, c) = BoardGenerator.tileToGrid(tile, board.boardSize)
        val tileCenterX = (c + 0.5f) / cols * content.width
        val tileCenterY = (r + 0.5f) / rows * content.height
        val rawX = (content.width / 2f - tileCenterX) * zoom
        val rawY = (content.height / 2f - tileCenterY) * zoom
        return BoardCurveMath.clampPanOffset(
            offset = Offset(rawX, rawY),
            zoom = zoom,
            viewportSize = Size(vp.width.toFloat(), vp.height.toFloat()),
            contentSize = content
        )
    }

    // Smoothly track active/sliding player unless user manually panned/zoomed away
    LaunchedEffect(activeFocusTile, board.boardSize, viewportSize, autoCameraTracking, userControllingCamera) {
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return@LaunchedEffect
        if (!autoCameraTracking || userControllingCamera) return@LaunchedEffect
        if (!isTallBoard && camZoom.value <= 1.02f) return@LaunchedEffect
        if (abs(lastFocusedTile - activeFocusTile) < 0.5f && activeSlide == null) return@LaunchedEffect

        lastFocusedTile = activeFocusTile.toFloat()
        val target = targetPanForTile(activeFocusTile, camZoom.value, viewportSize)
        if (reducedMotion || activeSlide != null) {
            camPanX.snapTo(target.x)
            camPanY.snapTo(target.y)
        } else {
            launch { camPanX.animateTo(target.x, tween(420, easing = FastOutSlowInEasing)) }
            launch { camPanY.animateTo(target.y, tween(420, easing = FastOutSlowInEasing)) }
        }
    }

    // Reset manual override when switching board sizes
    LaunchedEffect(board.boardSize) {
        userControllingCamera = false
        camZoom.snapTo(1f)
        val vp = viewportSize
        if (vp.width > 0 && isTallBoard) {
            val startPan = targetPanForTile(activeFocusTile, 1f, vp)
            camPanX.snapTo(startPan.x)
            camPanY.snapTo(startPan.y)
        } else {
            camPanX.snapTo(0f)
            camPanY.snapTo(0f)
        }
    }

    val lightTile = Color(theme.lightTileHex)
    val darkTile = Color(theme.darkTileHex)
    val boardBg = Color(theme.boardBgHex)
    val accent = Color(theme.accentHex)
    val snakeColor = Color(theme.snakeHex)
    val ladderColor = Color(theme.ladderHex)

    val contentSize = boardContentSize(viewportSize)
    val maxPanY = ((contentSize.height * camZoom.value - viewportSize.height) / 2f).coerceAtLeast(1f)
    val viewportTopFrac = if (isTallBoard && viewportSize.height > 0) {
        val visibleH = viewportSize.height.toFloat()
        val totalH = contentSize.height * camZoom.value
        val offsetFromTop = ((totalH - visibleH) / 2f - camPanY.value).coerceIn(0f, (totalH - visibleH).coerceAtLeast(0f))
        (offsetFromTop / totalH).coerceIn(0f, 1f)
    } else 0f
    val viewportHeightFrac = if (isTallBoard && contentSize.height > 0f) {
        (viewportSize.height.toFloat() / (contentSize.height * camZoom.value)).coerceIn(0.18f, 1f)
    } else 1f

    val isPannedOrZoomed = camZoom.value > 1.04f || userControllingCamera

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(viewportAspect)
            .shadow(16.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    listOf(boardBg, boardBg.copy(alpha = 0.94f), MidnightObsidian)
                )
            )
            .border(
                width = 2.6.dp,
                brush = Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.92f), accent.copy(alpha = 0.45f), accent.copy(alpha = 0.85f))
                ),
                shape = RoundedCornerShape(22.dp)
            )
            .padding(6.dp)
            .onSizeChanged { viewportSize = it },
        contentAlignment = Alignment.Center
    ) {
        // Multi-touch pinch-to-zoom + smooth pan gesture layer (never fights manual input)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .pointerInput(board.boardSize, viewportSize) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val pointerCount = event.changes.count { it.pressed }
                            val shouldHandle = pointerCount >= 2 || camZoom.value > 1.03f || isTallBoard

                            if (shouldHandle && (abs(zoomChange - 1f) > 0.008f || panChange != Offset.Zero)) {
                                if (abs(zoomChange - 1f) > 0.015f || panChange.getDistance() > 3.5f) {
                                    userControllingCamera = true
                                }
                                val nextZoom = (camZoom.value * zoomChange).coerceIn(1f, 2.5f)
                                val cs = boardContentSize(viewportSize)
                                val clamped = BoardCurveMath.clampPanOffset(
                                    offset = Offset(camPanX.value + panChange.x, camPanY.value + panChange.y),
                                    zoom = nextZoom,
                                    viewportSize = Size(viewportSize.width.toFloat(), viewportSize.height.toFloat()),
                                    contentSize = cs
                                )
                                scope.launch {
                                    camZoom.snapTo(nextZoom)
                                    camPanX.snapTo(clamped.x)
                                    camPanY.snapTo(clamped.y)
                                }
                                event.changes.forEach {
                                    if (it.positionChanged()) it.consume()
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(boardAspect)
                    .graphicsLayer {
                        scaleX = camZoom.value
                        scaleY = camZoom.value
                        translationX = camPanX.value
                        translationY = camPanY.value
                    }
                    .then(
                        if (onTileClick != null) Modifier.clickable { } else Modifier
                    )
            ) {
                val cellW = size.width / cols
                val cellH = size.height / rows

                fun centerOf(tile: Int): Offset {
                    val (r, c) = BoardGenerator.tileToGrid(tile, board.boardSize)
                    return Offset((c + 0.5f) * cellW, (r + 0.5f) * cellH)
                }

                // 1. Dimensional Beveled Tiles
                for (tile in 1..board.boardSize.totalTiles) {
                    val (r, c) = BoardGenerator.tileToGrid(tile, board.boardSize)
                    val x = c * cellW
                    val y = r * cellH
                    val isLight = (r + c) % 2 == 0
                    val baseColor = if (isLight) lightTile else darkTile
                    val isStart = tile == 1
                    val isFinish = tile == board.boardSize.totalTiles
                    val isRevealed = !hiddenBoard || tile in revealedHiddenTiles || isStart || isFinish
                    val isJustRevealed = justRevealedTile == tile
                    val flipScaleX = if (isJustRevealed && !reducedMotion) {
                        abs(cos((1f - revealAnim.value) * PI.toFloat())).coerceAtLeast(0.08f)
                    } else 1f
                    val tileCenter = Offset(x + cellW / 2f, y + cellH / 2f)
                    val isDarkBg = (baseColor.red * 0.299f + baseColor.green * 0.587f + baseColor.blue * 0.114f) < 0.52f

                    scale(scaleX = flipScaleX, scaleY = 1f, pivot = tileCenter) {
                        val inset = 1.4f
                        val tileCorner = CornerRadius(6.5f, 6.5f)

                        // Recessed tile drop groove
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.28f),
                            topLeft = Offset(x + inset, y + inset + 1.4f),
                            size = Size(cellW - inset * 2f, cellH - inset * 2f),
                            cornerRadius = tileCorner
                        )

                        // Main beveled tile face
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(
                                    baseColor.copy(alpha = if (isRevealed) 1f else 0.94f),
                                    baseColor.copy(alpha = if (isRevealed) 0.84f else 0.76f)
                                )
                            ),
                            topLeft = Offset(x + inset, y + inset),
                            size = Size(cellW - inset * 2f, cellH - inset * 2f),
                            cornerRadius = tileCorner
                        )

                        // Top specular lip highlight
                        drawLine(
                            color = Color.White.copy(alpha = if (isDarkBg) 0.16f else 0.42f),
                            start = Offset(x + inset + 5f, y + inset + 1.2f),
                            end = Offset(x + cellW - inset - 5f, y + inset + 1.2f),
                            strokeWidth = 1.4f,
                            cap = StrokeCap.Round
                        )

                        // Unrevealed Mystery Mode etched border & shimmering rune
                        if (hiddenBoard && !isRevealed) {
                            val runeTint = if (isDarkBg) accent.copy(alpha = effectiveShimmer) else Color(0xFF1E293B).copy(alpha = effectiveShimmer * 0.72f)
                            drawRoundRect(
                                color = accent.copy(alpha = effectiveShimmer * 0.35f),
                                topLeft = Offset(x + 3.5f, y + 3.5f),
                                size = Size(cellW - 7f, cellH - 7f),
                                cornerRadius = CornerRadius(4.5f, 4.5f),
                                style = Stroke(width = 1f)
                            )
                            val qMark = textMeasurer.measure(
                                text = "?",
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (rows <= 5) 14.sp else 9.5.sp,
                                    color = runeTint
                                )
                            )
                            drawText(
                                textLayoutResult = qMark,
                                topLeft = Offset(
                                    x + (cellW - qMark.size.width) / 2f,
                                    y + (cellH - qMark.size.height) / 2f + 2f
                                )
                            )
                        }

                        // Ornate Start & Finish tiles
                        if (isStart || isFinish) {
                            val ringCol = if (isFinish) AmberGold else EmeraldMint
                            drawRoundRect(
                                brush = Brush.radialGradient(
                                    listOf(ringCol.copy(alpha = 0.38f), Color.Transparent),
                                    center = tileCenter,
                                    radius = cellW * 0.65f
                                ),
                                topLeft = Offset(x + 2f, y + 2f),
                                size = Size(cellW - 4f, cellH - 4f),
                                cornerRadius = tileCorner
                            )
                            drawRoundRect(
                                color = ringCol.copy(alpha = 0.90f),
                                topLeft = Offset(x + 2.2f, y + 2.2f),
                                size = Size(cellW - 4.4f, cellH - 4.4f),
                                cornerRadius = tileCorner,
                                style = Stroke(width = 2.6f)
                            )
                            val tagText = textMeasurer.measure(
                                text = if (isFinish) "GOAL" else "GO",
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = if (rows <= 5) 8.sp else 6.2.sp,
                                    color = ringCol
                                )
                            )
                            drawText(
                                textLayoutResult = tagText,
                                topLeft = Offset(
                                    x + (cellW - tagText.size.width) / 2f,
                                    y + cellH - tagText.size.height - 3.5f
                                )
                            )
                        }

                        // Tile number (crisp & high contrast)
                        val numColor = if (isDarkBg) Color(0xFFF6F8FC) else Color(0xFF151B28)
                        val numFontSize = when {
                            rows <= 5 -> 10.sp
                            tile >= 100 -> 6.8.sp
                            else -> 7.8.sp
                        }
                        val measuredNum = textMeasurer.measure(
                            text = tile.toString(),
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = numFontSize,
                                color = numColor.copy(alpha = 0.90f)
                            )
                        )
                        drawText(measuredNum, topLeft = Offset(x + 4f, y + 2.8f))

                        // Revealed Special / Trap / Reward badge with subtle glow
                        val spec = board.specials[tile]
                        val specVisible = if (hiddenBoard) {
                            tile in revealedHiddenTiles
                        } else {
                            spec?.hidden != true || tile in revealedHiddenTiles
                        }
                        if (spec != null && specVisible) {
                            val (badgeCode, badgeColor) = when {
                                spec.trapType != null -> spec.trapType.shortCode to CoralCrimson
                                spec.rewardType != null -> spec.rewardType.shortCode to EmeraldMint
                                spec.specialType != null -> spec.specialType.shortCode to Color(0xFF818CF8)
                                else -> "" to Color.Transparent
                            }
                            if (badgeCode.isNotEmpty()) {
                                val badgeW = cellW * 0.74f
                                val badgeH = cellH * 0.34f
                                // Subtle pulsing glow for revealed reward tiles
                                if (spec.rewardType != null) {
                                    drawRoundRect(
                                        color = badgeColor.copy(alpha = 0.16f * effectivePulse),
                                        topLeft = Offset(x + 2f, y + 2f),
                                        size = Size(cellW - 4f, cellH - 4f),
                                        cornerRadius = tileCorner
                                    )
                                }
                                drawRoundRect(
                                    color = badgeColor.copy(alpha = 0.95f),
                                    topLeft = Offset(x + (cellW - badgeW) / 2f, y + cellH - badgeH - 3f),
                                    size = Size(badgeW, badgeH),
                                    cornerRadius = CornerRadius(5f, 5f)
                                )
                                val measuredBadge = textMeasurer.measure(
                                    text = badgeCode,
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = if (rows <= 5) 7.5.sp else 6.0.sp,
                                        color = Color.White
                                    )
                                )
                                drawText(
                                    measuredBadge,
                                    topLeft = Offset(
                                        x + (cellW - measuredBadge.size.width) / 2f,
                                        y + cellH - badgeH - 2f
                                    )
                                )
                            }
                        }
                    }

                    // Active player tile highlight frame
                    val activePos = players.firstOrNull { it.id == currentPlayerId }?.position
                    if (activePos == tile) {
                        val activeColor = players.firstOrNull { it.id == currentPlayerId }
                            ?.let { PlayerColors[it.colorIndex % PlayerColors.size] } ?: AmberGold
                        drawRoundRect(
                            color = activeColor.copy(alpha = 0.55f * effectivePulse.coerceAtMost(1.1f)),
                            topLeft = Offset(x + 1.8f, y + 1.8f),
                            size = Size(cellW - 3.6f, cellH - 3.6f),
                            cornerRadius = CornerRadius(7f, 7f),
                            style = Stroke(width = 2.4f)
                        )
                    }

                    // Dramatic mystery flip burst + expanding shockwave + radial sparks
                    if (isJustRevealed) {
                        val burstColor = when (revealKind) {
                            "SNAKE", "TRAP" -> CoralCrimson
                            "LADDER", "REWARD" -> EmeraldMint
                            else -> ElectricCyan
                        }
                        val t = revealAnim.value
                        drawRoundRect(
                            color = burstColor.copy(alpha = (1f - t * 0.35f).coerceIn(0.3f, 1f)),
                            topLeft = Offset(x + 1f, y + 1f),
                            size = Size(cellW - 2f, cellH - 2f),
                            cornerRadius = CornerRadius(8f, 8f),
                            style = Stroke(width = 4.6f)
                        )
                        drawCircle(
                            color = burstColor.copy(alpha = (1f - t) * 0.52f),
                            radius = (cellW * 0.55f) + t * cellW * 0.80f,
                            center = tileCenter
                        )
                        for (s in 0 until 8) {
                            val ang = s * (2f * PI.toFloat() / 8f) + t * 0.5f
                            val sparkR = cellW * (0.28f + t * 0.72f)
                            drawCircle(
                                color = burstColor.copy(alpha = (1f - t).coerceIn(0f, 1f)),
                                radius = (4.2f * (1f - t * 0.6f)).coerceAtLeast(1.5f),
                                center = Offset(tileCenter.x + cos(ang) * sparkR, tileCenter.y + sin(ang) * sparkR)
                            )
                        }
                    }
                }

                // 2. Dimensional Ladders with double-lit rails, bevelled rungs & brass rivets
                board.ladders.forEach { ladder ->
                    if (hiddenBoard && ladder.bottom !in revealedHiddenTiles) return@forEach
                    val grow = if (justRevealedTile == ladder.bottom) revealAnim.value else 1f
                    val start = centerOf(ladder.bottom)
                    val fullEnd = centerOf(ladder.top)
                    val end = Offset(
                        start.x + (fullEnd.x - start.x) * grow,
                        start.y + (fullEnd.y - start.y) * grow
                    )
                    val angle = atan2(end.y - start.y, end.x - start.x)
                    val halfWidth = (cellW * 0.145f).coerceAtLeast(4.5f)
                    val perpX = -sin(angle) * halfWidth
                    val perpY = cos(angle) * halfWidth

                    val r1s = Offset(start.x + perpX, start.y + perpY)
                    val r1e = Offset(end.x + perpX, end.y + perpY)
                    val r2s = Offset(start.x - perpX, start.y - perpY)
                    val r2e = Offset(end.x - perpX, end.y - perpY)

                    // Ground shadows
                    val shadowOff = Offset(2.5f, 3.8f)
                    drawLine(Color.Black.copy(alpha = 0.34f), r1s + shadowOff, r1e + shadowOff, strokeWidth = 5.6f, cap = StrokeCap.Round)
                    drawLine(Color.Black.copy(alpha = 0.34f), r2s + shadowOff, r2e + shadowOff, strokeWidth = 5.6f, cap = StrokeCap.Round)

                    // Rungs underneath rail sheen
                    val rungs = (6 * grow).toInt().coerceAtLeast(1)
                    for (i in 1..rungs) {
                        val frac = i.toFloat() / (rungs + 1)
                        val a = Offset(r1s.x + (r1e.x - r1s.x) * frac, r1s.y + (r1e.y - r1s.y) * frac)
                        val b = Offset(r2s.x + (r2e.x - r2s.x) * frac, r2s.y + (r2e.y - r2s.y) * frac)
                        drawLine(Color.Black.copy(alpha = 0.28f), a + Offset(1.5f, 2f), b + Offset(1.5f, 2f), strokeWidth = 3.4f, cap = StrokeCap.Round)
                        drawLine(ladderColor, a, b, strokeWidth = 3.2f, cap = StrokeCap.Round)
                        drawLine(Color.White.copy(alpha = 0.45f), a + Offset(0f, -0.8f), b + Offset(0f, -0.8f), strokeWidth = 1.0f, cap = StrokeCap.Round)
                    }

                    // Side rails + specular highlight
                    drawLine(ladderColor.copy(alpha = 0.85f), r1s, r1e, strokeWidth = 4.8f, cap = StrokeCap.Round)
                    drawLine(ladderColor.copy(alpha = 0.85f), r2s, r2e, strokeWidth = 4.8f, cap = StrokeCap.Round)
                    drawLine(Color.White.copy(alpha = 0.55f), r1s, r1e, strokeWidth = 1.5f, cap = StrokeCap.Round)
                    drawLine(Color.White.copy(alpha = 0.55f), r2s, r2e, strokeWidth = 1.5f, cap = StrokeCap.Round)

                    // Brass end caps
                    listOf(r1s, r1e, r2s, r2e).forEach { cap ->
                        drawCircle(AmberGold, radius = 2.6f, center = cap)
                    }
                }

                // 3. Detailed Curved Snakes with Animated Eyes, Slit Pupils, Tongue & Scale Pattern
                board.snakes.forEachIndexed { idx, snake ->
                    if (hiddenBoard && snake.head !in revealedHiddenTiles) return@forEachIndexed
                    val grow = if (justRevealedTile == snake.head) revealAnim.value else 1f
                    val head = centerOf(snake.head)
                    val fullTail = centerOf(snake.tail)
                    val tail = Offset(head.x + (fullTail.x - head.x) * grow, head.y + (fullTail.y - head.y) * grow)
                    val sway = if (reducedMotion) 0f else sin(effectiveSnakeLife * 2f * PI.toFloat() + idx * 1.4f) * (cellW * 0.08f)
                    val curve = BoardCurveMath.snakeCurve(head, tail, cellW, idx, sway)

                    val bodyPath = Path().apply {
                        moveTo(curve.head.x, curve.head.y)
                        cubicTo(curve.mid1.x, curve.mid1.y, curve.mid2.x, curve.mid2.y, curve.tail.x, curve.tail.y)
                    }

                    // Drop shadow & dark contour
                    drawPath(bodyPath, Color.Black.copy(alpha = 0.36f), style = Stroke(width = 12.2f, cap = StrokeCap.Round))
                    drawPath(bodyPath, Color(0xFF1A0E0E).copy(alpha = 0.72f), style = Stroke(width = 9.4f, cap = StrokeCap.Round))
                    drawPath(
                        bodyPath,
                        brush = Brush.linearGradient(
                            colors = listOf(snakeColor, snakeColor.copy(alpha = 0.78f), Color(0xFF4A1919)),
                            start = head,
                            end = tail
                        ),
                        style = Stroke(width = 6.8f, cap = StrokeCap.Round)
                    )

                    // Scale diamond markings along the snake curve
                    val scaleCount = (8 * grow).toInt().coerceAtLeast(1)
                    for (s in 1..scaleCount) {
                        val frac = s.toFloat() / (scaleCount + 1)
                        val pt = BoardCurveMath.evalCubic(curve, frac)
                        val rScale = ((1f - frac * 0.45f) * 2.4f).coerceAtLeast(1.1f)
                        drawCircle(Color(0xFFFFE599).copy(alpha = 0.46f), radius = rScale, center = pt)
                    }

                    // Tapered tail rattle accent
                    drawCircle(Color(0xFFFFE082).copy(alpha = 0.75f), radius = 2.8f, center = tail)

                    // Viper head with forked tongue flicker & animated blinking eyes
                    val headRadius = (cellW * 0.22f).coerceIn(6.8f, 13.5f) * (if (justRevealedTile == snake.head) 1.28f else 1f)
                    val tongueFlick = !reducedMotion && ((effectiveSnakeLife + idx * 0.31f) % 1f) < 0.22f
                    if (tongueFlick) {
                        val tongueStart = head + Offset(0f, -headRadius * 0.7f)
                        val tip = tongueStart + Offset(0f, -headRadius * 0.85f)
                        drawLine(Color(0xFFFF4D6D), tongueStart, tip, strokeWidth = 1.6f, cap = StrokeCap.Round)
                        drawLine(Color(0xFFFF4D6D), tip, tip + Offset(-3.2f, -3.5f), strokeWidth = 1.3f, cap = StrokeCap.Round)
                        drawLine(Color(0xFFFF4D6D), tip, tip + Offset(3.2f, -3.5f), strokeWidth = 1.3f, cap = StrokeCap.Round)
                    }

                    drawCircle(Color.Black.copy(alpha = 0.42f), radius = headRadius * 1.06f, center = head + Offset(1.5f, 2.5f))
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.32f), snakeColor, Color(0xFF2B0B0B)),
                            center = head + Offset(-headRadius * 0.25f, -headRadius * 0.28f),
                            radius = headRadius * 1.3f
                        ),
                        radius = headRadius,
                        center = head
                    )

                    val isBlinking = !reducedMotion && ((effectiveSnakeLife + idx * 0.47f) % 1f) in 0.88f..0.94f
                    val eyeL = head + Offset(-headRadius * 0.34f, -headRadius * 0.22f)
                    val eyeR = head + Offset(headRadius * 0.34f, -headRadius * 0.22f)
                    if (isBlinking) {
                        drawLine(Color(0xFF1A0E0E), eyeL + Offset(-2f, 0f), eyeL + Offset(2f, 0f), strokeWidth = 1.6f)
                        drawLine(Color(0xFF1A0E0E), eyeR + Offset(-2f, 0f), eyeR + Offset(2f, 0f), strokeWidth = 1.6f)
                    } else {
                        drawCircle(Color(0xFFFFF8D6), radius = headRadius * 0.27f, center = eyeL)
                        drawCircle(Color(0xFFFFF8D6), radius = headRadius * 0.27f, center = eyeR)
                        drawOval(Color(0xFF14090A), topLeft = eyeL - Offset(headRadius * 0.08f, headRadius * 0.19f), size = Size(headRadius * 0.16f, headRadius * 0.38f))
                        drawOval(Color(0xFF14090A), topLeft = eyeR - Offset(headRadius * 0.08f, headRadius * 0.19f), size = Size(headRadius * 0.16f, headRadius * 0.38f))
                    }
                }

                // 4. Movement Trail Glow Orbs
                if (trailTiles.isNotEmpty() && !reducedMotion) {
                    val trailSize = trailTiles.size
                    trailTiles.forEachIndexed { i, tTile ->
                        val frac = (i + 1).toFloat() / trailSize
                        val c = centerOf(tTile)
                        drawCircle(
                            color = AmberGold.copy(alpha = 0.40f * frac),
                            radius = (cellW * 0.20f) * frac,
                            center = c
                        )
                    }
                }

                // 5. Player Pieces (with unique silhouettes + Bezier snake slide & ladder climb interpolation!)
                val slidingPlayerId = activeSlide?.playerId
                val grouped = players
                    .filter { it.id != slidingPlayerId }
                    .groupBy { p -> if (animatingOverride?.first == p.id) animatingOverride.second else p.position }

                grouped.forEach { (tile, tilePlayers) ->
                    val center = centerOf(tile)
                    val count = tilePlayers.size
                    tilePlayers.forEachIndexed { localIdx, p ->
                        val offsetAngle = (2 * PI * localIdx / count).toFloat()
                        val spread = if (count > 1) cellW * 0.20f else 0f
                        val px = center.x + cos(offsetAngle) * spread
                        val py = center.y + sin(offsetAngle) * spread
                        val tokenColor = PlayerColors[p.colorIndex % PlayerColors.size]
                        val isCurrent = p.id == currentPlayerId
                        val isHopping = animatingOverride?.first == p.id && !reducedMotion
                        val hopLift = if (isHopping) cellH * 0.18f else 0f
                        val drawY = py - hopLift
                        val baseR = ((cellW * 0.26f).coerceIn(8f, 19f)) * (if (isHopping) 1.18f else 1f)

                        if (isCurrent) {
                            drawCircle(
                                color = tokenColor.copy(alpha = 0.34f),
                                radius = baseR * 1.48f * effectivePulse,
                                center = Offset(px, drawY)
                            )
                        }
                        if (p.immunityTurns > 0) {
                            drawCircle(ElectricCyan.copy(alpha = 0.78f), baseR * 1.28f, Offset(px, drawY), style = Stroke(2.4f))
                        } else if (p.frozenTurns > 0) {
                            drawCircle(Color(0xFF7DD3FC).copy(alpha = 0.88f), baseR * 1.28f, Offset(px, drawY), style = Stroke(2.4f))
                        } else if (p.counterattackActive) {
                            drawCircle(CoralCrimson.copy(alpha = 0.85f), baseR * 1.28f, Offset(px, drawY), style = Stroke(2.4f))
                        } else if (p.curseTurns > 0) {
                            drawCircle(Color(0xFFC084FC).copy(alpha = 0.85f), baseR * 1.28f, Offset(px, drawY), style = Stroke(2.2f))
                        }

                        // Ground shadow
                        drawCircle(
                            color = Color.Black.copy(alpha = if (isHopping) 0.32f else 0.50f),
                            radius = baseR * (if (isHopping) 0.86f else 1f),
                            center = Offset(px + 1.6f, py + 3.0f)
                        )
                        drawPieceSilhouette(
                            pieceId = p.pieceId,
                            center = Offset(px, drawY),
                            radius = baseR,
                            color = tokenColor,
                            rimColor = if (p.shields > 0) AmberGold else Color.White,
                            strokeWidth = if (p.shields > 0) 2.8f else 2.0f
                        )

                        val initial = p.name.firstOrNull()?.uppercaseChar()?.toString() ?: "P"
                        val measuredInit = textMeasurer.measure(
                            text = initial,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = if (rows <= 5) 9.5.sp else 7.8.sp,
                                color = Color(0xFF0A0F1A)
                            )
                        )
                        drawText(
                            measuredInit,
                            topLeft = Offset(px - measuredInit.size.width / 2f, drawY - measuredInit.size.height / 2f + 0.5f)
                        )
                    }
                }

                // Draw actively sliding/climbing token along exact snake Bezier or ladder line
                if (activeSlide != null) {
                    val slider = players.firstOrNull { it.id == activeSlide.playerId }
                    if (slider != null) {
                        val startPos = centerOf(activeSlide.fromTile)
                        val endPos = centerOf(activeSlide.toTile)
                        val pos = if (activeSlide.isSnake) {
                            val sway = if (reducedMotion) 0f else sin(effectiveSnakeLife * 2f * PI.toFloat() + activeSlide.linkIndex * 1.4f) * (cellW * 0.08f)
                            val curve = BoardCurveMath.snakeCurve(startPos, endPos, cellW, activeSlide.linkIndex, sway)
                            BoardCurveMath.evalCubic(curve, activeSlide.progress)
                        } else {
                            Offset(
                                x = startPos.x + (endPos.x - startPos.x) * activeSlide.progress,
                                y = startPos.y + (endPos.y - startPos.y) * activeSlide.progress
                            )
                        }
                        val tokenColor = PlayerColors[slider.colorIndex % PlayerColors.size]
                        val slideR = (cellW * 0.28f).coerceIn(9f, 20f)
                        drawCircle(tokenColor.copy(alpha = 0.42f), radius = slideR * 1.55f, center = pos)
                        drawPieceSilhouette(
                            pieceId = slider.pieceId,
                            center = pos,
                            radius = slideR,
                            color = tokenColor,
                            rimColor = if (activeSlide.isSnake) CoralCrimson else EmeraldMint,
                            strokeWidth = 2.6f
                        )
                        val init = slider.name.firstOrNull()?.uppercaseChar()?.toString() ?: "P"
                        val mi = textMeasurer.measure(
                            text = init,
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = if (rows <= 5) 10.sp else 8.sp,
                                color = Color(0xFF0A0F1A)
                            )
                        )
                        drawText(mi, topLeft = Offset(pos.x - mi.size.width / 2f, pos.y - mi.size.height / 2f))
                    }
                }

                // 6. Theme-specific subtle atmospheric particles
                drawBoardAtmosphere(theme = theme, phase = ambientPhase, reducedMotion = reducedMotion)
            }
        }

        // Camera control pills (Fit & Return-to-Player when user pans/zooms)
        AnimatedVisibility(
            visible = isPannedOrZoomed,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    color = MidnightObsidian.copy(alpha = 0.86f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                        .clickable {
                            userControllingCamera = false
                            scope.launch {
                                launch { camZoom.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                val target = if (isTallBoard && viewportSize.width > 0) {
                                    targetPanForTile(activeFocusTile, 1f, viewportSize)
                                } else Offset.Zero
                                launch { camPanX.animateTo(target.x, spring(stiffness = Spring.StiffnessMediumLow)) }
                                launch { camPanY.animateTo(target.y, spring(stiffness = Spring.StiffnessMediumLow)) }
                            }
                        }
                        .testTag("camera_follow_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.CenterFocusStrong, contentDescription = "Follow active player", tint = accent, modifier = Modifier.size(14.dp))
                        Text("Follow", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                    }
                }
                if (camZoom.value > 1.04f) {
                    Surface(
                        color = MidnightObsidian.copy(alpha = 0.86f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                            .clickable {
                                userControllingCamera = false
                                scope.launch {
                                    launch { camZoom.animateTo(1f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                    launch { camPanX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                    launch { camPanY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                                }
                            }
                            .testTag("camera_fit_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.ZoomOutMap, contentDescription = "Reset zoom", tint = Color.White, modifier = Modifier.size(14.dp))
                            Text("Fit", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Interactive Board Minimap for tall boards (150–300 tiles)
        if (isTallBoard) {
            BoardMinimap(
                board = board,
                players = players,
                currentPlayerId = currentPlayerId,
                viewportTopFrac = viewportTopFrac,
                viewportHeightFrac = viewportHeightFrac,
                accent = accent,
                onJumpToRowFrac = { rowFrac ->
                    userControllingCamera = true
                    val targetTile = ((1f - rowFrac) * board.boardSize.totalTiles).toInt().coerceIn(1, board.boardSize.totalTiles)
                    val target = targetPanForTile(targetTile, camZoom.value, viewportSize)
                    scope.launch {
                        launch { camPanX.animateTo(target.x, tween(280, easing = FastOutSlowInEasing)) }
                        launch { camPanY.animateTo(target.y, tween(280, easing = FastOutSlowInEasing)) }
                    }
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 6.dp)
            )
            Surface(
                color = MidnightObsidian.copy(alpha = 0.80f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            ) {
                Text(
                    text = "1–${board.boardSize.totalTiles} • Pinch/Pan",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

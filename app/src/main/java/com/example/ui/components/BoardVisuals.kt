package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.game.engine.BoardConfig
import com.example.game.engine.BoardEnvironment
import com.example.game.engine.BoardGenerator
import com.example.game.engine.BoardTheme
import com.example.game.engine.PlayerState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.MidnightObsidian
import com.example.ui.theme.PlayerColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Represents an in-flight token slide along a snake's exact Bezier curve or ladder rail climb.
 */
data class BoardPathSlide(
    val playerId: String,
    val fromTile: Int,
    val toTile: Int,
    val isSnake: Boolean,
    val linkIndex: Int = 0,
    val progress: Float = 0f
)

/**
 * Exact cubic Bezier evaluation shared between snake rendering and player sliding animation
 * so tokens visually hug the snake curve from head to tail.
 */
object BoardCurveMath {
    data class SnakeCurve(val head: Offset, val mid1: Offset, val mid2: Offset, val tail: Offset)

    fun snakeCurve(
        head: Offset,
        tail: Offset,
        cellW: Float,
        index: Int,
        swayPx: Float = 0f
    ): SnakeCurve {
        val sign = if (index % 2 == 0) 1f else -1f
        val bend = cellW * 0.72f * sign
        val mid1 = Offset(
            x = head.x + (tail.x - head.x) * 0.32f + bend + swayPx,
            y = head.y + (tail.y - head.y) * 0.32f
        )
        val mid2 = Offset(
            x = head.x + (tail.x - head.x) * 0.68f - bend * 0.92f - swayPx * 0.65f,
            y = head.y + (tail.y - head.y) * 0.68f
        )
        return SnakeCurve(head, mid1, mid2, tail)
    }

    fun evalCubic(curve: SnakeCurve, t: Float): Offset {
        val u = (1f - t).coerceIn(0f, 1f)
        val s = t.coerceIn(0f, 1f)
        val uu = u * u
        val uuu = uu * u
        val ss = s * s
        val sss = ss * s
        return Offset(
            x = uuu * curve.head.x + 3f * uu * s * curve.mid1.x + 3f * u * ss * curve.mid2.x + sss * curve.tail.x,
            y = uuu * curve.head.y + 3f * uu * s * curve.mid1.y + 3f * u * ss * curve.mid2.y + sss * curve.tail.y
        )
    }

    fun clampPanOffset(
        offset: Offset,
        zoom: Float,
        viewportSize: Size,
        contentSize: Size
    ): Offset {
        val scaledW = contentSize.width * zoom
        val scaledH = contentSize.height * zoom
        val maxX = ((scaledW - viewportSize.width) / 2f).coerceAtLeast(0f)
        val maxY = ((scaledH - viewportSize.height) / 2f).coerceAtLeast(0f)
        return Offset(
            x = if (maxX == 0f) 0f else offset.x.coerceIn(-maxX, maxX),
            y = if (maxY == 0f) 0f else offset.y.coerceIn(-maxY, maxY)
        )
    }
}

/**
 * Draws distinctive 3D metallic token silhouettes so players are immediately recognizable
 * by shape (Crown, Dragon Crest, Starlight Gem, Guardian Shield) in addition to color.
 */
fun DrawScope.drawPieceSilhouette(
    pieceId: String,
    center: Offset,
    radius: Float,
    color: Color,
    rimColor: Color,
    strokeWidth: Float = 2.1f
) {
    val bodyBrush = Brush.radialGradient(
        colors = listOf(Color.White.copy(alpha = 0.85f), color, color.copy(alpha = 0.72f)),
        center = Offset(center.x - radius * 0.28f, center.y - radius * 0.32f),
        radius = radius * 1.45f
    )
    val path = Path()
    when (pieceId.uppercase()) {
        "CROWN" -> {
            // 3-point royal crown badge resting inside a solid disc
            drawCircle(brush = bodyBrush, radius = radius, center = center)
            drawCircle(color = rimColor, radius = radius, center = center, style = Stroke(width = strokeWidth))
            path.moveTo(center.x - radius * 0.56f, center.y + radius * 0.34f)
            path.lineTo(center.x - radius * 0.62f, center.y - radius * 0.24f)
            path.lineTo(center.x - radius * 0.24f, center.y + radius * 0.04f)
            path.lineTo(center.x, center.y - radius * 0.44f)
            path.lineTo(center.x + radius * 0.24f, center.y + radius * 0.04f)
            path.lineTo(center.x + radius * 0.62f, center.y - radius * 0.24f)
            path.lineTo(center.x + radius * 0.56f, center.y + radius * 0.34f)
            path.close()
            drawPath(path, color = Color(0xFF0A0F1A).copy(alpha = 0.28f))
            drawPath(path, color = Color(0xFFFFF8DC).copy(alpha = 0.90f), style = Stroke(width = (radius * 0.12f).coerceAtLeast(1.1f), join = StrokeJoin.Round))
        }
        "STAR" -> {
            // 8-point bevelled starlight gem medallion
            val points = 10
            for (i in 0 until points) {
                val r = if (i % 2 == 0) radius * 1.12f else radius * 0.62f
                val ang = -PI.toFloat() / 2f + i * (2f * PI.toFloat() / points)
                val px = center.x + cos(ang) * r
                val py = center.y + sin(ang) * r
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, brush = bodyBrush)
            drawPath(path, color = rimColor, style = Stroke(width = strokeWidth, join = StrokeJoin.Round))
        }
        "SHIELD" -> {
            // Heraldic guardian shield silhouette
            path.moveTo(center.x, center.y - radius * 1.05f)
            path.lineTo(center.x + radius * 0.88f, center.y - radius * 0.66f)
            path.lineTo(center.x + radius * 0.78f, center.y + radius * 0.18f)
            path.quadraticTo(center.x + radius * 0.45f, center.y + radius * 0.82f, center.x, center.y + radius * 1.1f)
            path.quadraticTo(center.x - radius * 0.45f, center.y + radius * 0.82f, center.x - radius * 0.78f, center.y + radius * 0.18f)
            path.lineTo(center.x - radius * 0.88f, center.y - radius * 0.66f)
            path.close()
            drawPath(path, brush = bodyBrush)
            drawPath(path, color = rimColor, style = Stroke(width = strokeWidth, join = StrokeJoin.Round))
        }
        "DRAGON" -> {
            // Angular diamond-hex dragon crest silhouette
            path.moveTo(center.x, center.y - radius * 1.12f)
            path.lineTo(center.x + radius * 0.92f, center.y - radius * 0.25f)
            path.lineTo(center.x + radius * 0.62f, center.y + radius * 0.92f)
            path.lineTo(center.x, center.y + radius * 0.56f)
            path.lineTo(center.x - radius * 0.62f, center.y + radius * 0.92f)
            path.lineTo(center.x - radius * 0.92f, center.y - radius * 0.25f)
            path.close()
            drawPath(path, brush = bodyBrush)
            drawPath(path, color = rimColor, style = Stroke(width = strokeWidth, join = StrokeJoin.Round))
        }
        else -> {
            drawCircle(brush = bodyBrush, radius = radius, center = center)
            drawCircle(color = rimColor, radius = radius, center = center, style = Stroke(width = strokeWidth))
        }
    }
    // Glossy upper-left specular glint
    drawCircle(
        color = Color.White.copy(alpha = 0.42f),
        radius = radius * 0.22f,
        center = Offset(center.x - radius * 0.30f, center.y - radius * 0.34f)
    )
}

/**
 * Compact circular player emblem reusing the exact board piece silhouette for HUD & menu.
 */
@Composable
fun PlayerPieceAvatar(
    pieceId: String,
    color: Color,
    isActive: Boolean = false,
    size: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MidnightObsidian.copy(alpha = 0.72f))
            .border(
                width = if (isActive) 1.8.dp else 1.dp,
                color = if (isActive) color else Color.White.copy(alpha = 0.16f),
                shape = CircleShape
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawPieceSilhouette(
                pieceId = pieceId,
                center = Offset(this.size.width / 2f, this.size.height / 2f),
                radius = this.size.minDimension * 0.34f,
                color = color,
                rimColor = if (isActive) Color.White else color.copy(alpha = 0.75f),
                strokeWidth = 1.6f
            )
        }
    }
}

private data class AmbientSeed(val x: Float, val y: Float, val size: Float, val speed: Float, val phase: Float)

/**
 * Renders subtle theme-specific atmospheric effects over the board frame without obscuring tile readability.
 */
fun DrawScope.drawBoardAtmosphere(
    theme: BoardTheme,
    phase: Float,
    reducedMotion: Boolean
) {
    if (reducedMotion) return
    val accent = Color(theme.accentHex)
    val count = 16
    val rng = Random(theme.ordinal * 997 + 13)
    for (i in 0 until count) {
        val sx = rng.nextFloat()
        val sy = rng.nextFloat()
        val sr = 1.8f + rng.nextFloat() * 3.0f
        val speed = 0.4f + rng.nextFloat() * 0.8f
        val p = (phase * speed + rng.nextFloat()) % 1f
        when (theme.environment) {
            BoardEnvironment.VOLCANO -> {
                // Rising glowing embers
                val y = size.height * (1f - p)
                val x = size.width * sx + sin(p * 6.28f + i) * 14f
                val alpha = (1f - p) * 0.34f
                drawCircle(Color(0xFFFF8C42).copy(alpha = alpha), sr * 1.15f, Offset(x, y))
            }
            BoardEnvironment.FROST -> {
                // Gently drifting snowflakes
                val y = size.height * p
                val x = size.width * sx + sin(p * 6.28f + i * 0.8f) * 18f
                val alpha = (0.14f + sin(p * PI.toFloat()) * 0.24f)
                drawCircle(Color.White.copy(alpha = alpha), sr, Offset(x, y))
            }
            BoardEnvironment.FOREST -> {
                // Soft emerald-gold fireflies
                val x = size.width * sx + cos(p * 6.28f + i) * 14f
                val y = size.height * sy + sin(p * 6.28f + i * 1.3f) * 12f
                val blink = ((sin(p * 6.28f) + 1f) / 2f) * 0.28f
                drawCircle(Color(0xFFA7F3D0).copy(alpha = blink), sr * 1.25f, Offset(x, y))
            }
            BoardEnvironment.CYBER -> {
                // Subtle scanning pulse lines
                if (i < 2) {
                    val scanY = size.height * ((phase + i * 0.5f) % 1f)
                    drawLine(
                        color = accent.copy(alpha = 0.14f),
                        start = Offset(0f, scanY),
                        end = Offset(size.width, scanY),
                        strokeWidth = 2.2f
                    )
                }
            }
            BoardEnvironment.ELEMENTAL -> {
                // Twinkling starfield dust
                val twinkle = ((sin(p * 6.28f) + 1f) / 2f) * 0.30f
                drawCircle(Color.White.copy(alpha = twinkle), sr * 0.85f, Offset(size.width * sx, size.height * sy))
            }
            BoardEnvironment.PALACE, BoardEnvironment.TEMPLE_ISLAND, BoardEnvironment.WOOD -> {
                // Floating royal brass motes
                val x = size.width * sx + sin(p * 6.28f + i) * 8f
                val y = size.height * sy - p * 22f
                val alpha = sin(p * PI.toFloat()).coerceAtLeast(0f) * 0.18f
                drawCircle(accent.copy(alpha = alpha), sr * 0.9f, Offset(x, y))
            }
        }
    }
}

/**
 * Compact interactive minimap for tall boards (150–300 tiles) showing player positions,
 * viewport location, and tap-to-jump navigation.
 */
@Composable
fun BoardMinimap(
    board: BoardConfig,
    players: List<PlayerState>,
    currentPlayerId: String,
    viewportTopFrac: Float,
    viewportHeightFrac: Float,
    accent: Color,
    onJumpToRowFrac: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val totalRows = board.boardSize.rows.coerceAtLeast(1)
    val totalCols = board.boardSize.cols.coerceAtLeast(1)
    val shape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .width(42.dp)
            .height(116.dp)
            .clip(shape)
            .background(MidnightObsidian.copy(alpha = 0.84f))
            .border(1.2.dp, accent.copy(alpha = 0.62f), shape)
            .pointerInput(totalRows) {
                detectTapGestures { offset ->
                    val frac = (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                    onJumpToRowFrac(frac)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pad = 4f
            val innerW = size.width - pad * 2f
            val innerH = size.height - pad * 2f

            // Subtle row banding
            for (r in 0 until totalRows step 3) {
                val y = pad + (r.toFloat() / totalRows) * innerH
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(pad, y),
                    end = Offset(size.width - pad, y),
                    strokeWidth = 1f
                )
            }

            // Finish marker (top row) & Start marker (bottom row)
            drawRoundRect(
                color = AmberGold.copy(alpha = 0.65f),
                topLeft = Offset(pad, pad),
                size = Size(innerW, 4f),
                cornerRadius = CornerRadius(2f, 2f)
            )
            drawRoundRect(
                color = EmeraldMint.copy(alpha = 0.55f),
                topLeft = Offset(pad, size.height - pad - 4f),
                size = Size(innerW, 4f),
                cornerRadius = CornerRadius(2f, 2f)
            )

            // Current viewport rectangle
            val vpTop = pad + viewportTopFrac.coerceIn(0f, 1f) * innerH
            val vpH = (viewportHeightFrac.coerceIn(0.18f, 1f) * innerH).coerceAtMost(innerH - (vpTop - pad))
            drawRoundRect(
                color = accent.copy(alpha = 0.16f),
                topLeft = Offset(pad, vpTop),
                size = Size(innerW, vpH),
                cornerRadius = CornerRadius(4f, 4f)
            )
            drawRoundRect(
                color = accent.copy(alpha = 0.80f),
                topLeft = Offset(pad, vpTop),
                size = Size(innerW, vpH),
                cornerRadius = CornerRadius(4f, 4f),
                style = Stroke(width = 1.6f)
            )

            // Player dots
            players.forEach { p ->
                val (r, c) = BoardGenerator.tileToGrid(p.position, board.boardSize)
                val px = pad + ((c + 0.5f) / totalCols) * innerW
                val py = pad + ((r + 0.5f) / totalRows) * innerH
                val col = PlayerColors[p.colorIndex % PlayerColors.size]
                val isCur = p.id == currentPlayerId
                if (isCur) {
                    drawCircle(col.copy(alpha = 0.35f), radius = 7f, center = Offset(px, py))
                }
                drawCircle(col, radius = if (isCur) 4.2f else 3.2f, center = Offset(px, py))
                drawCircle(Color.White, radius = if (isCur) 4.2f else 3.2f, center = Offset(px, py), style = Stroke(width = 1f))
            }
        }
    }
}

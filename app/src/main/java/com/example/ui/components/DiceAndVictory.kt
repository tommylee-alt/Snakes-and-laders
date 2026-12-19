package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.SwipeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.hypot
import com.example.game.engine.BoardTheme
import com.example.game.engine.GameMatchState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightObsidian
import com.example.ui.theme.PlayerColors
import com.example.ui.theme.RoyalIndigo
import com.example.ui.theme.WarmGoldBright
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

@Composable
fun RollActionTrigger(
    isRolling: Boolean,
    lastValues: List<Int>,
    enabled: Boolean,
    label: String,
    modifier: Modifier = Modifier,
    diceSkinId: String = "IVORY_GOLD",
    boardTheme: BoardTheme = BoardTheme.CLASSIC_WOOD,
    reducedMotion: Boolean = false,
    hapticsEnabled: Boolean = true,
    onRollClick: () -> Unit = {},
    onRollWithImpulse: ((Float, Float) -> Unit)? = null
) {
    val canInteract = enabled && !isRolling
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val skin = remember(diceSkinId, boardTheme) { diceSkinPaletteFor(diceSkinId, boardTheme) }
    val scope = rememberCoroutineScope()

    var isActivelyGrabbed by remember { mutableStateOf(false) }
    val dragX = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }
    var spinOffsetX by remember { mutableFloatStateOf(0f) }
    var spinOffsetY by remember { mutableFloatStateOf(0f) }
    var spinOffsetZ by remember { mutableFloatStateOf(0f) }

    val dieScale by animateFloatAsState(
        targetValue = when {
            isActivelyGrabbed && canInteract -> 1.12f
            canInteract -> 1f
            else -> 0.92f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "ludoDieScale"
    )

    val shimmerTransition = rememberInfiniteTransition(label = "ludoReadyPulse")
    val readyGlow by shimmerTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "ludoGlow"
    )
    val idleTilt by shimmerTransition.animateFloat(
        initialValue = -0.14f,
        targetValue = 0.14f,
        animationSpec = infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "ludoIdleTilt"
    )

    val maxDragPx = with(density) { 42.dp.toPx() }
    val dragThresholdPx = with(density) { 12.dp.toPx() }
    val displayDieValue = lastValues.firstOrNull()?.takeIf { it in 1..6 } ?: 6

    fun triggerRoll(vx: Float, vy: Float) {
        if (!canInteract) return
        if (hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        if (onRollWithImpulse != null) {
            onRollWithImpulse(vx, vy)
        } else {
            onRollClick()
        }
    }

    val ringBorderColor = when {
        isActivelyGrabbed -> ElectricCyan
        canInteract -> AmberGold.copy(alpha = 0.45f + 0.5f * readyGlow)
        else -> Color.White.copy(alpha = 0.14f)
    }

    Column(
        modifier = modifier
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Standalone Ludo-style 3D die ring: NO button bar — tap or flick the 3D die directly!
        Box(
            modifier = Modifier
                .size(104.dp)
                .graphicsLayer {
                    scaleX = dieScale
                    scaleY = dieScale
                }
                .shadow(if (canInteract) 14.dp else 2.dp, RoundedCornerShape(52.dp))
                .clip(RoundedCornerShape(52.dp))
                .background(
                    Brush.radialGradient(
                        if (canInteract) {
                            listOf(
                                skin.accentGlow.copy(alpha = 0.22f * readyGlow),
                                Color(0xFF14202E),
                                MidnightObsidian
                            )
                        } else {
                            listOf(Color(0xFF161F2A), MidnightObsidian)
                        }
                    )
                )
                .border(
                    width = if (isActivelyGrabbed) 3.dp else if (canInteract) 2.2.dp else 1.2.dp,
                    color = ringBorderColor,
                    shape = RoundedCornerShape(52.dp)
                )
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = "$label. Tap or flick the 3D die directly to throw it."
                    if (canInteract) {
                        onClick {
                            triggerRoll(0f, -1.08f)
                            true
                        }
                    }
                }
                .pointerInput(canInteract) {
                    if (!canInteract) return@pointerInput
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                        isActivelyGrabbed = true
                        var totalDist = 0f
                        var hapticAccum = 0f
                        var lastPos = down.position
                        var released = false

                        while (!released) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                released = true
                                break
                            }
                            val delta = change.position - lastPos
                            lastPos = change.position
                            velocityTracker.addPosition(change.uptimeMillis, change.position)

                            val stepDist = hypot(delta.x, delta.y)
                            totalDist += stepDist
                            hapticAccum += stepDist

                            if (totalDist > touchSlop) {
                                change.consume()
                            }

                            val nextX = (dragX.value + delta.x).coerceIn(-maxDragPx, maxDragPx)
                            val nextY = (dragY.value + delta.y).coerceIn(-maxDragPx, maxDragPx)
                            scope.launch {
                                dragX.snapTo(nextX)
                                dragY.snapTo(nextY)
                            }
                            spinOffsetY += delta.x * 0.032f
                            spinOffsetX -= delta.y * 0.032f
                            spinOffsetZ += (delta.x - delta.y) * 0.009f

                            if (hapticAccum >= 16f) {
                                if (hapticsEnabled) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                hapticAccum = 0f
                            }
                        }

                        val currentDragX = dragX.value
                        val currentDragY = dragY.value
                        isActivelyGrabbed = false
                        scope.launch {
                            dragX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                        }
                        scope.launch {
                            dragY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                        }

                        val vel = velocityTracker.calculateVelocity()
                        val velMag = hypot(vel.x, vel.y)
                        val isFlick = totalDist >= dragThresholdPx || velMag >= 320f

                        if (isFlick) {
                            val (vx, vy) = when {
                                vel.y < -180f -> {
                                    (vel.x / 900f).coerceIn(-1.45f, 1.45f) to
                                        (vel.y / 980f).coerceIn(-1.65f, -0.58f)
                                }
                                currentDragY > 6f -> {
                                    (-currentDragX / maxDragPx * 1.4f).coerceIn(-1.45f, 1.45f) to
                                        (-0.82f - (currentDragY / maxDragPx) * 0.80f).coerceIn(-1.65f, -0.58f)
                                }
                                else -> {
                                    val rawVx = if (abs(vel.x) > 100f) vel.x / 900f else (currentDragX / maxDragPx) * 1.3f
                                    rawVx.coerceIn(-1.45f, 1.45f) to -1.12f
                                }
                            }
                            triggerRoll(vx, vy)
                        } else {
                            // Crisp natural tap-to-toss with slight random sideways spin
                            val rngTilt = (Random.nextFloat() - 0.5f) * 0.65f
                            triggerRoll(rngTilt, -1.06f)
                        }
                    }
                }
                .testTag("roll_dice_button"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                val ringR = size.minDimension * 0.43f

                // Subtle brass tick marks around the die ring (board-game turntable feel)
                for (i in 0 until 12) {
                    val ang = i * (2f * PI.toFloat() / 12f)
                    val inner = Offset(center.x + cos(ang) * (ringR - 4f), center.y + sin(ang) * (ringR - 4f))
                    val outer = Offset(center.x + cos(ang) * ringR, center.y + sin(ang) * ringR)
                    drawLine(
                        color = if (canInteract) AmberGold.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.12f),
                        start = inner,
                        end = outer,
                        strokeWidth = 2f,
                        cap = StrokeCap.Round
                    )
                }

                // Hide the resting die while the thrown 3D die is tumbling across the screen
                if (isRolling) return@Canvas

                val dieCenter = Offset(
                    x = center.x + dragX.value * 0.42f,
                    y = center.y + dragY.value * 0.42f
                )
                val radius = size.minDimension * 0.23f

                // Directional launch arrow while player grabs/flicks the die
                val dragMag = hypot(dragX.value, dragY.value)
                if (isActivelyGrabbed && dragMag > 6f) {
                    val dirY = if (dragY.value > 6f) -dragY.value else dragY.value - 14f
                    val dirX = if (dragY.value > 6f) -dragX.value else dragX.value
                    val norm = hypot(dirX, dirY).coerceAtLeast(1f)
                    val tip = Offset(
                        x = dieCenter.x + (dirX / norm) * 42f,
                        y = dieCenter.y + (dirY / norm) * 42f
                    )
                    drawLine(
                        color = ElectricCyan.copy(alpha = 0.90f),
                        start = dieCenter,
                        end = tip,
                        strokeWidth = 4.5f,
                        cap = StrokeCap.Round
                    )
                    drawCircle(
                        color = ElectricCyan,
                        radius = 6f,
                        center = tip
                    )
                }

                // Floor shadow inside the felt ring
                drawOval(
                    color = Color.Black.copy(alpha = 0.55f),
                    topLeft = Offset(dieCenter.x - radius * 1.15f, dieCenter.y + radius * 0.78f),
                    size = Size(radius * 2.3f, radius * 0.56f)
                )

                val idleX = if (reducedMotion || isActivelyGrabbed || !canInteract) 0f else idleTilt * 0.45f
                val idleY = if (reducedMotion || isActivelyGrabbed || !canInteract) 0f else idleTilt
                drawVolumetric3DDie(
                    center = dieCenter,
                    radius = radius,
                    scaleX = if (isActivelyGrabbed) 1.08f else 1f,
                    scaleY = if (isActivelyGrabbed) 1.08f else 1f,
                    rolledValue = displayDieValue,
                    spinX = 0.28f + idleX + spinOffsetX,
                    spinY = -0.28f + idleY + spinOffsetY,
                    spinZ = 0.03f + spinOffsetZ,
                    settled = true,
                    skin = skin,
                    textMeasurer = textMeasurer
                )
            }
        }

        // Minimal non-button status caption below the 3D die
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (!isRolling && canInteract) {
                Icon(
                    imageVector = Icons.Default.SwipeUp,
                    contentDescription = null,
                    tint = AmberGold.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = when {
                    isRolling -> "Throwing..."
                    isActivelyGrabbed -> "Release to throw!"
                    canInteract -> "Tap or flick the die"
                    else -> label.lowercase().replaceFirstChar { it.uppercase() }
                },
                style = MaterialTheme.typography.labelMedium,
                color = when {
                    isActivelyGrabbed -> ElectricCyan
                    canInteract -> AmberGold
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                fontWeight = FontWeight.SemiBold
            )
            if (lastValues.isNotEmpty() && lastValues.any { it > 0 }) {
                Surface(
                    color = MidnightObsidian.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.border(
                        1.dp,
                        if (canInteract) EmeraldMint.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.14f),
                        RoundedCornerShape(8.dp)
                    )
                ) {
                    Text(
                        text = lastValues.joinToString("+"),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (canInteract) EmeraldMint else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class CubeFaceSpec(
    val value: Int,
    val corners: List<Vec3>,
    val normal: Vec3,
    val uAxis: Vec3,
    val vAxis: Vec3
)

private data class DiceSkinPalette(
    val lightFace: Color,
    val shadeFace: Color,
    val edgeTrim: Color,
    val pipColor: Color,
    val pipRim: Color,
    val accentGlow: Color
)

private val CUBE_FACES: List<CubeFaceSpec> = listOf(
    // +Z front = 1
    CubeFaceSpec(
        value = 1,
        corners = listOf(Vec3(-1f, -1f, 1f), Vec3(1f, -1f, 1f), Vec3(1f, 1f, 1f), Vec3(-1f, 1f, 1f)),
        normal = Vec3(0f, 0f, 1f),
        uAxis = Vec3(1f, 0f, 0f),
        vAxis = Vec3(0f, 1f, 0f)
    ),
    // -Z back = 6
    CubeFaceSpec(
        value = 6,
        corners = listOf(Vec3(1f, -1f, -1f), Vec3(-1f, -1f, -1f), Vec3(-1f, 1f, -1f), Vec3(1f, 1f, -1f)),
        normal = Vec3(0f, 0f, -1f),
        uAxis = Vec3(-1f, 0f, 0f),
        vAxis = Vec3(0f, 1f, 0f)
    ),
    // +X right = 3
    CubeFaceSpec(
        value = 3,
        corners = listOf(Vec3(1f, -1f, 1f), Vec3(1f, -1f, -1f), Vec3(1f, 1f, -1f), Vec3(1f, 1f, 1f)),
        normal = Vec3(1f, 0f, 0f),
        uAxis = Vec3(0f, 0f, -1f),
        vAxis = Vec3(0f, 1f, 0f)
    ),
    // -X left = 4
    CubeFaceSpec(
        value = 4,
        corners = listOf(Vec3(-1f, -1f, -1f), Vec3(-1f, -1f, 1f), Vec3(-1f, 1f, 1f), Vec3(-1f, 1f, -1f)),
        normal = Vec3(-1f, 0f, 0f),
        uAxis = Vec3(0f, 0f, 1f),
        vAxis = Vec3(0f, 1f, 0f)
    ),
    // -Y top = 2
    CubeFaceSpec(
        value = 2,
        corners = listOf(Vec3(-1f, -1f, -1f), Vec3(1f, -1f, -1f), Vec3(1f, -1f, 1f), Vec3(-1f, -1f, 1f)),
        normal = Vec3(0f, -1f, 0f),
        uAxis = Vec3(1f, 0f, 0f),
        vAxis = Vec3(0f, 0f, 1f)
    ),
    // +Y bottom = 5
    CubeFaceSpec(
        value = 5,
        corners = listOf(Vec3(-1f, 1f, 1f), Vec3(1f, 1f, 1f), Vec3(1f, 1f, -1f), Vec3(-1f, 1f, -1f)),
        normal = Vec3(0f, 1f, 0f),
        uAxis = Vec3(1f, 0f, 0f),
        vAxis = Vec3(0f, 0f, -1f)
    )
)

private fun dicePaletteForBoardTheme(boardTheme: BoardTheme): DiceSkinPalette = when (boardTheme) {
    BoardTheme.CLASSIC_WOOD -> DiceSkinPalette(
        lightFace = Color(0xFFFFFFFF),
        shadeFace = Color(0xFFD2D8E2),
        edgeTrim = Color(0xFFE2E8F0),
        pipColor = Color(0xFF0C0E12),
        pipRim = Color(0xFF64748B),
        accentGlow = Color(0xFFF8FAFC)
    )
    BoardTheme.JUNGLE -> DiceSkinPalette(
        lightFace = Color(0xFFE9F7EC),
        shadeFace = Color(0xFF96C7A6),
        edgeTrim = Color(0xFF42D697),
        pipColor = Color(0xFF0E291D),
        pipRim = Color(0xFF265C43),
        accentGlow = Color(0xFF42D697)
    )
    BoardTheme.FANTASY_KINGDOM -> DiceSkinPalette(
        lightFace = Color(0xFFF4EEFF),
        shadeFace = Color(0xFFB6A5DC),
        edgeTrim = Color(0xFFF6C75E),
        pipColor = Color(0xFF1A1038),
        pipRim = Color(0xFF634EA3),
        accentGlow = Color(0xFFF6C75E)
    )
    BoardTheme.TREASURE_ISLAND -> DiceSkinPalette(
        lightFace = Color(0xFFFFF3D9),
        shadeFace = Color(0xFFDFC18A),
        edgeTrim = Color(0xFFF4B942),
        pipColor = Color(0xFF0B253A),
        pipRim = Color(0xFF1D628F),
        accentGlow = Color(0xFFF4B942)
    )
    BoardTheme.NEON_ARCADE -> DiceSkinPalette(
        lightFace = Color(0xFF1B2740),
        shadeFace = Color(0xFF090F1E),
        edgeTrim = Color(0xFF00F0D2),
        pipColor = Color(0xFF00F0D2),
        pipRim = Color(0xFFFFFFFF),
        accentGlow = Color(0xFF00F0D2)
    )
    BoardTheme.ELEMENTAL_WORLDS -> DiceSkinPalette(
        lightFace = Color(0xFF29385E),
        shadeFace = Color(0xFF10172D),
        edgeTrim = Color(0xFFA78BFA),
        pipColor = Color(0xFF67E8F9),
        pipRim = Color(0xFFE0E7FF),
        accentGlow = Color(0xFFA78BFA)
    )
    BoardTheme.VOLCANIC_KINGDOM -> DiceSkinPalette(
        lightFace = Color(0xFF3E2621),
        shadeFace = Color(0xFF170B09),
        edgeTrim = Color(0xFFFF8C42),
        pipColor = Color(0xFFFBBF24),
        pipRim = Color(0xFFFF3B3B),
        accentGlow = Color(0xFFFF8C42)
    )
    BoardTheme.FROZEN_REALM -> DiceSkinPalette(
        lightFace = Color(0xFFF2FBFF),
        shadeFace = Color(0xFF9CD0EA),
        edgeTrim = Color(0xFFE0F2FE),
        pipColor = Color(0xFF0C3554),
        pipRim = Color(0xFF2B5B7F),
        accentGlow = Color(0xFF7DD3FC)
    )
}

private fun diceSkinPaletteFor(diceSkinId: String, boardTheme: BoardTheme = BoardTheme.CLASSIC_WOOD): DiceSkinPalette = when (diceSkinId) {
    "NEON_CYAN" -> DiceSkinPalette(
        lightFace = Color(0xFF162742),
        shadeFace = Color(0xFF0A1324),
        edgeTrim = ElectricCyan,
        pipColor = ElectricCyan,
        pipRim = Color.White,
        accentGlow = ElectricCyan
    )
    "OBSIDIAN_RUBY" -> DiceSkinPalette(
        lightFace = Color(0xFF3A1424),
        shadeFace = Color(0xFF1B0810),
        edgeTrim = AmberGold,
        pipColor = Color(0xFFFF5C77),
        pipRim = Color(0xFFFFD166),
        accentGlow = Color(0xFFFF5C77)
    )
    else -> dicePaletteForBoardTheme(boardTheme)
}

private fun bounceInRange(value: Float, minVal: Float, maxVal: Float): Float {
    val span = maxVal - minVal
    if (span <= 0f) return minVal
    var rel = (value - minVal) % (2f * span)
    if (rel < 0f) rel += 2f * span
    return if (rel <= span) minVal + rel else maxVal - (rel - span)
}

@Composable
fun FreeRoaming3DDiceOverlay(
    visible: Boolean,
    values: List<Int>,
    diceSkinId: String,
    isBonusBurst: Boolean,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    boardTheme: BoardTheme = BoardTheme.CLASSIC_WOOD,
    launchImpulse: Pair<Float, Float> = 0f to -1f,
    launchNonce: Int = 0,
    durationMillis: Int = 1050
) {
    val textMeasurer = rememberTextMeasurer()
    val progress = remember { Animatable(0f) }

    LaunchedEffect(visible, values, launchNonce) {
        if (visible) {
            if (reducedMotion || durationMillis <= 150) {
                progress.snapTo(1f)
            } else {
                progress.snapTo(0f)
                progress.animateTo(1f, animationSpec = tween(durationMillis = durationMillis, easing = LinearEasing))
            }
        }
    }

    val skin = remember(diceSkinId, boardTheme) { diceSkinPaletteFor(diceSkinId, boardTheme) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(110)) + scaleIn(initialScale = 0.86f, animationSpec = tween(160)),
        exit = fadeOut(tween(220)) + scaleOut(targetScale = 0.90f, animationSpec = tween(200)),
        modifier = modifier
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val t = progress.value
            val diceList = values.ifEmpty { listOf(6) }.take(2)

            Canvas(modifier = Modifier.fillMaxSize()) {
                val widthPx = size.width
                val heightPx = size.height

                // Smooth locked-off dark matte studio backdrop subtly tinted to the active board theme
                val stageCenter = Offset(widthPx * 0.50f, heightPx * 0.56f)
                val stageRadius = maxOf(widthPx, heightPx) * 0.62f
                val themeBackdrop = lerpColor(Color(0xFF141820), Color(boardTheme.boardBgHex), 0.38f)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            themeBackdrop.copy(alpha = 0.72f),
                            Color(0xFF0A0D12).copy(alpha = 0.44f),
                            Color.Transparent
                        ),
                        center = stageCenter,
                        radius = stageRadius
                    )
                )

                // Heavy two-bounce casino physics curve:
                // 0.00..0.44: airborne entry arc from left -> heavy 1st impact
                // 0.44..0.72: weighted 2nd bounce -> 2nd impact
                // 0.72..1.00: heavy damped tumble to a crisp complete stop in center
                fun bounceHeightAt(uTime: Float): Float = when {
                    reducedMotion -> 0f
                    uTime < 0.44f -> {
                        val u = uTime / 0.44f
                        (4f * u * (1f - u))
                    }
                    uTime < 0.72f -> {
                        val u = (uTime - 0.44f) / 0.28f
                        0.42f * 4f * u * (1f - u)
                    }
                    uTime < 0.86f -> {
                        val u = (uTime - 0.72f) / 0.14f
                        0.09f * 4f * u * (1f - u)
                    }
                    else -> 0f
                }

                val bounceHeight = bounceHeightAt(t)
                val impactPulse = when {
                    reducedMotion -> 0f
                    t in 0.40f..0.49f -> {
                        val d = kotlin.math.abs(t - 0.44f) / 0.05f
                        (1f - d).coerceIn(0f, 1f)
                    }
                    t in 0.68f..0.76f -> {
                        val d = kotlin.math.abs(t - 0.72f) / 0.04f
                        (1f - d).coerceIn(0f, 1f) * 0.68f
                    }
                    else -> 0f
                }

                // Enter cleanly from the left on tap; blend player flick impulse naturally when flicked
                val rawVx = launchImpulse.first.coerceIn(-1.45f, 1.45f)
                val rawVy = launchImpulse.second.coerceIn(-1.65f, -0.35f)
                val hasCustomFlick = kotlin.math.abs(rawVx) > 0.18f
                val flickStrength = hypot(rawVx, rawVy).coerceIn(0.85f, 1.65f)

                fun groundPosAt(uTime: Float): Offset {
                    val ease = 1f - (1f - uTime).pow(2.65f)
                    val xFrac = if (hasCustomFlick) {
                        val startX = if (rawVx < 0f) 0.86f else 0.14f
                        val drifted = startX + (0.50f - startX) * ease + rawVx * 0.14f * (1f - ease) * sin(uTime * 3.1f)
                        bounceInRange(drifted, 0.18f, 0.82f)
                    } else {
                        // Signature cinematic entry from the left edge rolling to dead center
                        0.08f + (0.50f - 0.08f) * ease
                    }
                    val yFrac = 0.60f - 0.04f * ease + (if (uTime < 0.72f) sin(uTime * 2.2f) * (1f - ease) * 0.02f else 0f)
                    return Offset(widthPx * xFrac, heightPx * yFrac)
                }

                val groundPos = groundPosAt(t)
                val arcLiftBase = heightPx * (0.24f + 0.03f * flickStrength)
                val arcLiftPx = arcLiftBase * bounceHeight

                // Heavy squash & stretch on impacts + subtle perspective scale
                val squashX = 1f + impactPulse * 0.10f
                val squashY = 1f - impactPulse * 0.09f
                val airScale = 0.94f + bounceHeight * 0.22f
                val cubeRadius = (min(widthPx, heightPx) * 0.115f).coerceIn(40f, 70f) * airScale

                // Subtle expanding studio impact rings at the two heavy bounces (0.44 and 0.72)
                if (!reducedMotion) {
                    listOf(0.44f to 1.0f, 0.72f to 0.62f).forEach { (bt, strength) ->
                        val dt = t - bt
                        if (dt in 0f..0.22f) {
                            val bPos = groundPosAt(bt)
                            val ringFrac = dt / 0.22f
                            drawOval(
                                color = Color.White.copy(alpha = (1f - ringFrac) * 0.24f * strength),
                                topLeft = Offset(
                                    bPos.x - cubeRadius * (0.9f + ringFrac * 1.15f),
                                    bPos.y + cubeRadius * 0.70f - cubeRadius * (0.26f + ringFrac * 0.30f)
                                ),
                                size = Size(
                                    cubeRadius * 2f * (0.9f + ringFrac * 1.15f),
                                    cubeRadius * 2f * (0.26f + ringFrac * 0.30f)
                                ),
                                style = Stroke(width = (2.6f * (1f - ringFrac)).coerceAtLeast(0.8f))
                            )
                        }
                    }
                }

                // Subtle bonus glow when landing a 6 or doubles
                if (isBonusBurst && t > 0.76f) {
                    val burstFrac = ((t - 0.76f) / 0.24f).coerceIn(0f, 1f)
                    val burstCenter = Offset(groundPos.x, groundPos.y - arcLiftPx)
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(
                                WarmGoldBright.copy(alpha = 0.32f * burstFrac),
                                Color.White.copy(alpha = 0.14f * burstFrac),
                                Color.Transparent
                            ),
                            center = burstCenter,
                            radius = cubeRadius * 2.9f
                        ),
                        radius = cubeRadius * 2.9f,
                        center = burstCenter
                    )
                }

                // Compute smooth heavy rotational tumble that settles cleanly facing straight up
                fun spinAnglesAt(uTime: Float, idx: Int): Triple<Float, Float, Float> {
                    val ease = 1f - (1f - uTime).pow(2.65f)
                    val decay = if (reducedMotion) 0f else (1f - ease).pow(1.42f)
                    val settleWobble = if (!reducedMotion && uTime > 0.72f) {
                        val s = (uTime - 0.72f) / 0.28f
                        sin(s * 14f) * (1f - s).pow(1.6f) * 0.08f
                    } else 0f
                    val dirSign = if (hasCustomFlick && rawVx < 0f) -1f else 1f
                    // Rapid mid-air spin decelerating smoothly with heavy inertia to exact resting pose
                    val extraX = decay * (2f * PI.toFloat() * (2.6f * flickStrength + idx * 0.5f)) + settleWobble
                    val extraY = dirSign * decay * (2f * PI.toFloat() * (3.2f * flickStrength - idx * 0.4f)) + settleWobble * 0.7f
                    val extraZ = dirSign * decay * (2f * PI.toFloat() * (1.2f + idx * 0.3f))
                    // Clean top-down 3/4 isometric resting angle so the rolled face reads crystal-clear
                    val restX = 0.14f
                    val restY = if (diceList.size == 1) -0.10f else if (idx == 0) -0.16f else 0.16f
                    val restZ = if (diceList.size == 1) 0.02f else if (idx == 0) -0.03f else 0.03f
                    return Triple(restX + extraX, restY + extraY, restZ + extraZ)
                }

                // Draw each die (1 or 2 dice side-by-side)
                val spacing = if (diceList.size == 2) cubeRadius * 2.55f else 0f
                diceList.forEachIndexed { idx, rolledValue ->
                    val offsetSign = if (diceList.size == 2) (if (idx == 0) -0.5f else 0.5f) else 0f
                    val dieCenterX = groundPos.x + offsetSign * spacing
                    val dieCenterY = groundPos.y - arcLiftPx + (if (idx == 1) sin(t * 7f) * (1f - t) * 10f else 0f)
                    val shadowCenterY = groundPos.y + cubeRadius * 0.80f

                    // Dual-layer soft realistic contact shadow:
                    // Layer 1: wide diffused studio ambient shadow
                    val penumbraScale = (1.15f + bounceHeight * 0.35f).coerceIn(1.05f, 1.55f)
                    val penumbraAlpha = (0.42f * (1f - bounceHeight * 0.55f)).coerceIn(0.14f, 0.44f)
                    drawOval(
                        brush = Brush.radialGradient(
                            listOf(Color.Black.copy(alpha = penumbraAlpha), Color.Transparent),
                            center = Offset(dieCenterX + 8f * bounceHeight, shadowCenterY + 2f),
                            radius = cubeRadius * 1.65f * penumbraScale
                        ),
                        topLeft = Offset(
                            dieCenterX + 8f * bounceHeight - cubeRadius * 1.55f * penumbraScale,
                            shadowCenterY - cubeRadius * 0.48f * penumbraScale
                        ),
                        size = Size(cubeRadius * 3.10f * penumbraScale, cubeRadius * 0.96f * penumbraScale)
                    )
                    // Layer 2: tight dark contact occlusion directly under the die
                    val contactScale = (1.0f - bounceHeight * 0.52f).coerceIn(0.36f, 1.04f)
                    val contactAlpha = (0.72f * (1f - bounceHeight * 0.68f)).coerceIn(0.10f, 0.72f)
                    drawOval(
                        brush = Brush.radialGradient(
                            listOf(Color.Black.copy(alpha = contactAlpha), Color.Transparent),
                            center = Offset(dieCenterX, shadowCenterY),
                            radius = cubeRadius * 1.05f * contactScale
                        ),
                        topLeft = Offset(
                            dieCenterX - cubeRadius * 1.08f * contactScale,
                            shadowCenterY - cubeRadius * 0.28f * contactScale
                        ),
                        size = Size(cubeRadius * 2.16f * contactScale, cubeRadius * 0.56f * contactScale)
                    )

                    // Subtle translucent motion-blur ghost frames during fast mid-air spin
                    if (!reducedMotion && t < 0.68f) {
                        val blurFade = (1f - t / 0.68f).coerceIn(0f, 1f)
                        for (g in 3 downTo 1) {
                            val gt = (t - g * 0.018f).coerceAtLeast(0f)
                            val gGround = groundPosAt(gt)
                            val gBounce = bounceHeightAt(gt)
                            val gLift = arcLiftBase * gBounce
                            val gRadius = (min(widthPx, heightPx) * 0.115f).coerceIn(40f, 70f) * (0.94f + gBounce * 0.22f)
                            val (gx, gy, gz) = spinAnglesAt(gt, idx)
                            drawVolumetric3DDie(
                                center = Offset(gGround.x + offsetSign * spacing, gGround.y - gLift),
                                radius = gRadius,
                                scaleX = 1f,
                                scaleY = 1f,
                                rolledValue = rolledValue,
                                spinX = gx,
                                spinY = gy,
                                spinZ = gz,
                                settled = false,
                                skin = skin,
                                textMeasurer = textMeasurer,
                                opacity = blurFade * (0.16f - g * 0.036f)
                            )
                        }
                    }

                    // Primary crisp 60fps glossy die
                    val (sx, sy, sz) = spinAnglesAt(t, idx)
                    drawVolumetric3DDie(
                        center = Offset(dieCenterX, dieCenterY),
                        radius = cubeRadius,
                        scaleX = squashX,
                        scaleY = squashY,
                        rolledValue = rolledValue,
                        spinX = sx,
                        spinY = sy,
                        spinZ = sz,
                        settled = t >= 0.80f || reducedMotion,
                        skin = skin,
                        textMeasurer = textMeasurer,
                        opacity = 1f
                    )
                }
            }
        }
    }
}

private fun rotateVec3(v: Vec3, rx: Float, ry: Float, rz: Float): Vec3 {
    // Rotate X
    val cosX = cos(rx)
    val sinX = sin(rx)
    val y1 = v.y * cosX - v.z * sinX
    val z1 = v.y * sinX + v.z * cosX
    // Rotate Y
    val cosY = cos(ry)
    val sinY = sin(ry)
    val x2 = v.x * cosY + z1 * sinY
    val z2 = -v.x * sinY + z1 * cosY
    // Rotate Z
    val cosZ = cos(rz)
    val sinZ = sin(rz)
    val x3 = x2 * cosZ - y1 * sinZ
    val y3 = x2 * sinZ + y1 * cosZ
    return Vec3(x3, y3, z2)
}

private fun baseAnglesForValue(value: Int): Pair<Float, Float> {
    val halfPi = (PI / 2.0).toFloat()
    val pi = PI.toFloat()
    return when (value) {
        1 -> 0f to 0f
        2 -> -halfPi to 0f
        3 -> 0f to -halfPi
        4 -> 0f to halfPi
        5 -> halfPi to 0f
        6 -> 0f to pi
        else -> 0f to 0f
    }
}

private fun pipCoordsForFace(value: Int): List<Pair<Float, Float>> = when (value) {
    1 -> listOf(0f to 0f)
    2 -> listOf(-0.46f to -0.46f, 0.46f to 0.46f)
    3 -> listOf(-0.50f to -0.50f, 0f to 0f, 0.50f to 0.50f)
    4 -> listOf(-0.46f to -0.46f, 0.46f to -0.46f, -0.46f to 0.46f, 0.46f to 0.46f)
    5 -> listOf(-0.48f to -0.48f, 0.48f to -0.48f, 0f to 0f, -0.48f to 0.48f, 0.48f to 0.48f)
    6 -> listOf(
        -0.46f to -0.54f, 0.46f to -0.54f,
        -0.46f to 0f, 0.46f to 0f,
        -0.46f to 0.54f, 0.46f to 0.54f
    )
    else -> emptyList()
}

private fun lerpColor(a: Color, b: Color, t: Float): Color {
    val clamped = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * clamped,
        green = a.green + (b.green - a.green) * clamped,
        blue = a.blue + (b.blue - a.blue) * clamped,
        alpha = a.alpha + (b.alpha - a.alpha) * clamped
    )
}

private fun DrawScope.drawVolumetric3DDie(
    center: Offset,
    radius: Float,
    scaleX: Float,
    scaleY: Float,
    rolledValue: Int,
    spinX: Float,
    spinY: Float,
    spinZ: Float,
    settled: Boolean,
    skin: DiceSkinPalette,
    textMeasurer: TextMeasurer,
    opacity: Float = 1f
) {
    val alpha = opacity.coerceIn(0f, 1f)
    val (baseRx, baseRy) = baseAnglesForValue(rolledValue)
    val fov = 4.9f

    fun transform(p: Vec3): Vec3 {
        val aligned = rotateVec3(p, baseRx, baseRy, 0f)
        return rotateVec3(aligned, spinX, spinY, spinZ)
    }

    fun project(p: Vec3): Offset {
        val persp = fov / (fov - p.z.coerceAtMost(2.5f))
        return Offset(
            x = center.x + p.x * radius * scaleX * persp,
            y = center.y + p.y * radius * scaleY * persp
        )
    }

    // Key studio light vector from upper-left-front
    val lx = -0.34f
    val ly = -0.52f
    val lz = 0.78f

    data class VisibleFace(
        val spec: CubeFaceSpec,
        val centroidZ: Float,
        val tCorners: List<Offset>,
        val tNormal: Vec3,
        val tU: Vec3,
        val tV: Vec3
    )

    val visibleFaces = CUBE_FACES.mapNotNull { face ->
        val tNorm = transform(face.normal)
        if (tNorm.z <= 0.02f) return@mapNotNull null
        val tCorners3D = face.corners.map(::transform)
        val centroidZ = tCorners3D.map { it.z }.average().toFloat()
        VisibleFace(
            spec = face,
            centroidZ = centroidZ,
            tCorners = tCorners3D.map(::project),
            tNormal = tNorm,
            tU = transform(face.uAxis),
            tV = transform(face.vAxis)
        )
    }.sortedBy { it.centroidZ }

    visibleFaces.forEach { vf ->
        val dot = (vf.tNormal.x * lx + vf.tNormal.y * ly + vf.tNormal.z * lz).coerceIn(-0.4f, 1f)
        val lightFactor = ((dot + 0.35f) / 1.35f).coerceIn(0f, 1f)
        val fillColor = lerpColor(skin.shadeFace, skin.lightFace, lightFactor).copy(alpha = alpha)

        val facePath = Path().apply {
            moveTo(vf.tCorners[0].x, vf.tCorners[0].y)
            lineTo(vf.tCorners[1].x, vf.tCorners[1].y)
            lineTo(vf.tCorners[2].x, vf.tCorners[2].y)
            lineTo(vf.tCorners[3].x, vf.tCorners[3].y)
            close()
        }

        val p0 = vf.tCorners[0]
        val p1 = vf.tCorners[1]
        val p2 = vf.tCorners[2]
        val faceCenter = vf.tCorners.fold(Offset.Zero) { acc, o -> acc + o } / 4f

        // Glossy studio ceramic face gradient
        drawPath(
            path = facePath,
            brush = Brush.linearGradient(
                colors = listOf(
                    lerpColor(fillColor, Color.White, 0.22f * lightFactor).copy(alpha = alpha),
                    fillColor,
                    lerpColor(fillColor, skin.shadeFace, 0.34f).copy(alpha = alpha)
                ),
                start = p0,
                end = p2
            )
        )

        // Glossy studio reflection pool near upper-left corner
        val highlightCenter = Offset(
            x = faceCenter.x + (p0.x - faceCenter.x) * 0.44f,
            y = faceCenter.y + (p0.y - faceCenter.y) * 0.44f
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.26f * lightFactor * alpha), Color.Transparent),
                center = highlightCenter,
                radius = radius * 0.68f
            ),
            radius = radius * 0.68f,
            center = highlightCenter
        )

        // Chamfered outer bezel shadow + crisp studio rim light stroke
        drawPath(
            path = facePath,
            color = Color.Black.copy(alpha = 0.30f * alpha),
            style = Stroke(width = 4.8f, join = StrokeJoin.Round, cap = StrokeCap.Round)
        )
        drawPath(
            path = facePath,
            color = skin.edgeTrim.copy(alpha = (0.58f + lightFactor * 0.42f) * alpha),
            style = Stroke(width = 2.4f, join = StrokeJoin.Round, cap = StrokeCap.Round)
        )

        // Crisp studio rim highlight along the top leading edge
        drawLine(
            color = Color.White.copy(alpha = (0.48f + 0.22f * lightFactor) * alpha),
            start = Offset(p0.x + (p1.x - p0.x) * 0.12f, p0.y + (p1.y - p0.y) * 0.12f),
            end = Offset(p0.x + (p1.x - p0.x) * 0.88f, p0.y + (p1.y - p0.y) * 0.88f),
            strokeWidth = 1.9f,
            cap = StrokeCap.Round
        )

        // Skip intricate pips on ultra-faint motion-blur ghosts to keep 60fps silky smooth
        if (alpha < 0.25f) return@forEach

        // Special Risk/Cursed die value (0 or >6) on target face when settled
        val isTargetFace = vf.spec.value == 1 && (rolledValue == 0 || rolledValue > 6)
        if (isTargetFace && settled) {
            val centerProj = vf.tCorners.fold(Offset.Zero) { acc, o -> acc + o } / 4f
            val measured = textMeasurer.measure(
                text = rolledValue.toString(),
                style = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 24.sp,
                    color = skin.pipColor.copy(alpha = alpha)
                )
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(centerProj.x - measured.size.width / 2f, centerProj.y - measured.size.height / 2f)
            )
        } else {
            val pips = pipCoordsForFace(vf.spec.value)
            val faceNormal = vf.tNormal
            val foreshorten = faceNormal.z.coerceIn(0.22f, 1f)
            val pipBaseR = radius * 0.172f

            pips.forEach { (pu, pv) ->
                val pipCenter3D = Vec3(
                    x = faceNormal.x + vf.tU.x * pu + vf.tV.x * pv,
                    y = faceNormal.y + vf.tU.y * pu + vf.tV.y * pv,
                    z = faceNormal.z + vf.tU.z * pu + vf.tV.z * pv
                )
                val pipProj = project(pipCenter3D)
                val persp = fov / (fov - pipCenter3D.z.coerceAtMost(2.5f))
                val rxPip = pipBaseR * persp * scaleX
                val ryPip = pipBaseR * persp * scaleY * foreshorten

                // Tilt pip ellipse along projected face U axis for accurate 3D foreshortening
                val uLen = sqrt(vf.tU.x * vf.tU.x + vf.tU.y * vf.tU.y).coerceAtLeast(0.001f)
                val angleDeg = (kotlin.math.atan2(vf.tU.y / uLen, vf.tU.x / uLen) * 180.0 / PI).toFloat()

                rotate(degrees = angleDeg, pivot = pipProj) {
                    // Lower-right bright bevel lip catching studio light
                    drawOval(
                        color = Color.White.copy(alpha = 0.55f * lightFactor * alpha),
                        topLeft = Offset(pipProj.x - rxPip * 1.02f + 1.1f, pipProj.y - ryPip * 1.02f + 1.1f),
                        size = Size(rxPip * 2.08f, ryPip * 2.08f)
                    )
                    // Recessed outer cavity rim shadow
                    drawOval(
                        color = skin.pipRim.copy(alpha = 0.42f * alpha),
                        topLeft = Offset(pipProj.x - rxPip * 1.09f - 0.5f, pipProj.y - ryPip * 1.09f - 0.5f),
                        size = Size(rxPip * 2.18f, ryPip * 2.18f)
                    )
                    // Deep high-contrast recessed pip core
                    drawOval(
                        color = skin.pipColor.copy(alpha = alpha),
                        topLeft = Offset(pipProj.x - rxPip, pipProj.y - ryPip),
                        size = Size(rxPip * 2f, ryPip * 2f)
                    )
                    // Tiny concave glossy glint inside the bottom edge of the pip
                    drawOval(
                        color = Color.White.copy(alpha = 0.14f * alpha),
                        topLeft = Offset(pipProj.x - rxPip * 0.42f, pipProj.y + ryPip * 0.18f),
                        size = Size(rxPip * 0.84f, ryPip * 0.46f)
                    )
                }
            }
        }
    }
}

private data class ConfettiPiece(
    val xFraction: Float,
    val speed: Float,
    val phase: Float,
    val color: Color,
    val radius: Float
)

@Composable
fun VictoryOverlay(
    state: GameMatchState,
    reducedMotion: Boolean,
    hasNextTournamentRound: Boolean,
    onPlayAgain: () -> Unit,
    onNextTournamentRound: () -> Unit,
    onExitToMenu: () -> Unit,
    onViewStats: (() -> Unit)? = null,
    earnedCoins: Int = 0
) {
    val winner = state.players.firstOrNull { it.id == state.winnerId } ?: state.players.first()
    val humanWon = winner.isHuman
    val anyHuman = state.players.any { it.isHuman }
    val showVictoryTone = humanWon || !anyHuman
    var skipCelebration by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(reducedMotion) }

    val confetti = remember {
        val rng = Random(42)
        val palette = listOf(AmberGold, EmeraldMint, Color(0xFF38BDF8), Color(0xFFF25C6E), Color(0xFFA78BFA))
        List(52) {
            ConfettiPiece(
                xFraction = rng.nextFloat(),
                speed = 0.6f + rng.nextFloat() * 0.85f,
                phase = rng.nextFloat(),
                color = palette[it % palette.size],
                radius = 5f + rng.nextFloat() * 7.5f
            )
        }
    }
    val infiniteTransition = rememberInfiniteTransition(label = "confetti")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "confettiFall"
    )
    val accent = if (showVictoryTone) AmberGold else Color(0xFF94A3B8)
    val primaryHuman = state.players.firstOrNull { it.isHuman } ?: winner

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightObsidian.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center
    ) {
        if (showVictoryTone && !skipCelebration) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                confetti.forEach { piece ->
                    val y = ((progress * piece.speed + piece.phase) % 1f) * size.height
                    val x = piece.xFraction * size.width + sin(progress * 6.28f + piece.phase * 10f) * 26f
                    drawCircle(piece.color.copy(alpha = 0.88f), radius = piece.radius, center = Offset(x, y))
                }
                val burstR = (progress * 125f) % 125f
                val alpha = (1f - burstR / 125f).coerceIn(0f, 1f)
                for (i in 0 until 12) {
                    val ang = i * 0.523f
                    drawCircle(
                        AmberGold.copy(alpha = alpha),
                        radius = 4.5f,
                        center = Offset(size.width * 0.2f + cos(ang) * burstR, size.height * 0.18f + sin(ang) * burstR)
                    )
                    drawCircle(
                        EmeraldMint.copy(alpha = alpha),
                        radius = 4.5f,
                        center = Offset(size.width * 0.8f + cos(ang) * burstR, size.height * 0.2f + sin(ang) * burstR)
                    )
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .border(2.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(26.dp))
                .padding(4.dp),
            colors = CardDefaults.cardColors(containerColor = RoyalIndigo),
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showVictoryTone && !skipCelebration) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { skipCelebration = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("victory_skip_effects_button")
                        ) {
                            Text("Skip Effects", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PlayerPieceAvatar(
                        pieceId = winner.pieceId,
                        color = PlayerColors[winner.colorIndex % PlayerColors.size],
                        isActive = showVictoryTone,
                        size = 48.dp
                    )
                    Icon(
                        imageVector = Icons.Default.EmojiEvents,
                        contentDescription = if (showVictoryTone) "Victory Trophy" else "Match Complete",
                        tint = accent,
                        modifier = Modifier.size(54.dp)
                    )
                }
                Text(
                    text = if (showVictoryTone) "${winner.name} Wins!" else "Good Game — ${winner.name} Won",
                    style = MaterialTheme.typography.headlineSmall,
                    color = accent,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = if (showVictoryTone) {
                        "Finished in ${state.turnNumber} turns • ${state.config.gameMode.displayName}"
                    } else {
                        "So close! Only ${(state.board.boardSize.totalTiles - primaryHuman.position).coerceAtLeast(0)} tiles left — ready for a rematch?"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Full Match Statistics Summary
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MidnightObsidian.copy(alpha = 0.65f))
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${primaryHuman.laddersClimbed}", color = EmeraldMint, fontWeight = FontWeight.Bold)
                        Text("Ladders", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${primaryHuman.snakesEncountered}", color = Color(0xFFF25C6E), fontWeight = FontWeight.Bold)
                        Text("Snakes", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${primaryHuman.trapsTriggered}", color = Color(0xFFFB923C), fontWeight = FontWeight.Bold)
                        Text("Traps", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${primaryHuman.rewardsCollected}", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                        Text("Rewards", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${primaryHuman.powerUpsUsed}", color = AmberGold, fontWeight = FontWeight.Bold)
                        Text("Powers", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (primaryHuman.xpEarned > 0 || earnedCoins > 0) {
                    Text(
                        text = "+${primaryHuman.xpEarned} XP" + if (earnedCoins > 0) "  •  +$earnedCoins Coins Earned" else "",
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldMint,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MidnightObsidian.copy(alpha = 0.58f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.players.sortedByDescending { it.position }.forEachIndexed { rank, p ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "#${rank + 1} ${p.name}",
                                color = PlayerColors[p.colorIndex % PlayerColors.size],
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Tile ${p.position}/${state.board.boardSize.totalTiles} • +${p.xpEarned} XP",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                if (hasNextTournamentRound) {
                    Button(
                        onClick = onNextTournamentRound,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("victory_next_round_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldMint)
                    ) {
                        Text("Next Round", color = MidnightObsidian, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = onPlayAgain,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("victory_play_again_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = if (showVictoryTone) AmberGold else EmeraldMint)
                    ) {
                        Text(if (showVictoryTone) "Play Again" else "Rematch Now", color = MidnightObsidian, fontWeight = FontWeight.Bold)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onViewStats != null) {
                        OutlinedButton(
                            onClick = onViewStats,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("victory_stats_button")
                        ) {
                            Text("View Stats")
                        }
                    }
                    OutlinedButton(
                        onClick = onExitToMenu,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("victory_home_button")
                    ) {
                        Text("Home")
                    }
                }
            }
        }
    }
}

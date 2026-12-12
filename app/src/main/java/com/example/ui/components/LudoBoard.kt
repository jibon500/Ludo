package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.GameState
import com.example.domain.BoardPoint
import com.example.domain.LudoEngine
import com.example.ui.theme.BoardCream
import com.example.ui.theme.BoardGridLine
import com.example.ui.theme.BoardSafeTile
import com.example.ui.theme.LudoBlue
import com.example.ui.theme.LudoBlueDark
import com.example.ui.theme.LudoBlueLight
import com.example.ui.theme.LudoGreen
import com.example.ui.theme.LudoGreenDark
import com.example.ui.theme.LudoGreenLight
import com.example.ui.theme.LudoRed
import com.example.ui.theme.LudoRedDark
import com.example.ui.theme.LudoRedLight
import com.example.ui.theme.LudoYellow
import com.example.ui.theme.LudoYellowDark
import com.example.ui.theme.LudoYellowLight
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyMidnight
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class TokenVisualKey(val seat: Int, val tokenIndex: Int)

private data class CaptureBurst(
    val point: BoardPoint,
    val color: Color,
    val createdAt: Long = System.currentTimeMillis()
)

@Composable
fun ClassicLudoBoard(
    gameState: GameState,
    mySeat: Int?,
    reducedMotion: Boolean,
    onTokenTap: (Int) -> Unit,
    onStepSound: () -> Unit = {},
    onTokenOutSound: () -> Unit = {},
    onCaptureSound: () -> Unit = {},
    onHomeSound: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activeSeats = remember(gameState.players) {
        gameState.players.filter { !it.left }.map { it.seat }.toSet()
    }
    val isMyTurnToMove = mySeat != null && gameState.turn == mySeat && gameState.canCurrentPlayerMove()
    val movableIndices = remember(gameState, mySeat) {
        if (!isMyTurnToMove || mySeat == null) emptySet()
        else {
            val myPlayer = gameState.players.firstOrNull { it.seat == mySeat && !it.left }
            myPlayer?.tokens?.mapIndexedNotNull { idx, pos ->
                if (LudoEngine.canTokenMove(pos, gameState.dice)) idx else null
            }?.toSet() ?: emptySet()
        }
    }

    // Track previous server positions for step-by-step, capture & sound effects
    val previousPositions = remember(gameState.code) { mutableStateMapOf<TokenVisualKey, Int>() }
    val animatedPositions = remember(gameState.code) { mutableStateMapOf<TokenVisualKey, BoardPoint>() }
    var captureBurst by remember(gameState.code) { mutableStateOf<CaptureBurst?>(null) }

    LaunchedEffect(gameState.players, reducedMotion) {
        coroutineScope {
            val currentKeys = mutableSetOf<TokenVisualKey>()
            var playedOutSound = false
            var playedCaptureSound = false
            var playedHomeSound = false
            var playedStepSound = false

            gameState.players.forEach { player ->
                player.tokens.forEachIndexed { idx, targetPos ->
                    val key = TokenVisualKey(player.seat, idx)
                    currentKeys.add(key)
                    val oldPos = previousPositions[key]
                    previousPositions[key] = targetPos

                    if (player.left) {
                        animatedPositions[key] = LudoEngine.getCellCenter(player.seat, targetPos, idx)
                    } else if (oldPos == null || oldPos == targetPos) {
                        animatedPositions[key] = LudoEngine.getCellCenter(player.seat, targetPos, idx)
                    } else if (reducedMotion) {
                        animatedPositions[key] = LudoEngine.getCellCenter(player.seat, targetPos, idx)
                        when {
                            oldPos == -1 && targetPos >= 0 && !playedOutSound -> {
                                playedOutSound = true
                                onTokenOutSound()
                            }
                            oldPos >= 0 && targetPos == -1 && !playedCaptureSound -> {
                                playedCaptureSound = true
                                onCaptureSound()
                            }
                            oldPos < 56 && targetPos == 56 && !playedHomeSound -> {
                                playedHomeSound = true
                                onHomeSound()
                            }
                            !playedStepSound -> {
                                playedStepSound = true
                                onStepSound()
                            }
                        }
                    } else if (oldPos >= 0 && targetPos == -1) {
                        // Captured: show burst at oldPos and smoothly return to base
                        if (!playedCaptureSound) {
                            playedCaptureSound = true
                            onCaptureSound()
                        }
                        val oldPoint = LudoEngine.getCellCenter(player.seat, oldPos, idx)
                        val basePoint = LudoEngine.getCellCenter(player.seat, -1, idx)
                        captureBurst = CaptureBurst(oldPoint, seatColor(player.seat))
                        launch {
                            val animX = Animatable(oldPoint.col)
                            val animY = Animatable(oldPoint.row)
                            launch { animX.animateTo(basePoint.col, tween(340, easing = FastOutSlowInEasing)) }
                            launch { animY.animateTo(basePoint.row, tween(340, easing = FastOutSlowInEasing)) }
                            while (animX.isRunning || animY.isRunning) {
                                animatedPositions[key] = BoardPoint(animX.value, animY.value)
                                delay(16)
                            }
                            animatedPositions[key] = basePoint
                        }
                    } else {
                        val leavingBase = oldPos == -1 && targetPos >= 0
                        val reachingHome = oldPos < 56 && targetPos == 56
                        if (leavingBase && !playedOutSound) {
                            playedOutSound = true
                            onTokenOutSound()
                        }
                        val steps = LudoEngine.buildStepPath(oldPos, targetPos)
                        launch {
                            for (stepPos in steps.drop(1)) {
                                val nextPt = LudoEngine.getCellCenter(player.seat, stepPos, idx)
                                animatedPositions[key] = nextPt
                                if (!leavingBase) {
                                    onStepSound()
                                }
                                delay(95L)
                            }
                            animatedPositions[key] = LudoEngine.getCellCenter(player.seat, targetPos, idx)
                            if (reachingHome && !playedHomeSound) {
                                playedHomeSound = true
                                onHomeSound()
                            }
                        }
                    }
                }
            }
            if (captureBurst != null) {
                launch {
                    delay(650L)
                    captureBurst = null
                }
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "movable_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (reducedMotion) 1.0f else 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val renderedTokens = remember(gameState.players, animatedPositions.toMap()) {
        // Group tokens sharing almost identical board cell centers so stacked pawns offset cleanly
        val raw = gameState.players.filter { !it.left }.flatMap { player ->
            player.tokens.mapIndexed { idx, pos ->
                val key = TokenVisualKey(player.seat, idx)
                val pt = animatedPositions[key] ?: LudoEngine.getCellCenter(player.seat, pos, idx)
                Triple(key, pos, pt)
            }
        }
        val grouped = raw.groupBy { (_, pos, pt) ->
            if (pos == -1 || pos == 56) {
                // Keep home & center points independent
                "${pt.col}_${pt.row}_${pos}"
            } else {
                "${(pt.col * 10).toInt()}_${(pt.row * 10).toInt()}"
            }
        }
        grouped.values.flatMap { group ->
            if (group.size <= 1) {
                group.map { (key, pos, pt) -> Triple(key, pos, pt to 1f) }
            } else {
                val n = group.size
                group.mapIndexed { i, (key, pos, pt) ->
                    val angle = (2.0 * PI * i) / n
                    val spread = if (n == 2) 0.16f else 0.21f
                    val offsetPt = BoardPoint(
                        col = pt.col + (cos(angle) * spread).toFloat(),
                        row = pt.row + (sin(angle) * spread).toFloat()
                    )
                    Triple(key, pos, offsetPt to 0.78f)
                }
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp))
            .background(BoardCream)
            .border(2.5.dp, NavyBorder, RoundedCornerShape(18.dp))
            .padding(3.dp)
            .testTag("ludo_board")
            .pointerInput(isMyTurnToMove, movableIndices, renderedTokens) {
                detectTapGestures { tapOffset ->
                    if (!isMyTurnToMove || mySeat == null || movableIndices.isEmpty()) return@detectTapGestures
                    val cell = size.width / 15f
                    var bestIdx: Int? = null
                    var bestDist = cell * 1.15f
                    renderedTokens.forEach { (key, _, ptAndScale) ->
                        if (key.seat == mySeat && key.tokenIndex in movableIndices) {
                            val pt = ptAndScale.first
                            val cx = pt.col * cell
                            val cy = pt.row * cell
                            val d = hypot(tapOffset.x - cx, tapOffset.y - cy)
                            if (d < bestDist) {
                                bestDist = d
                                bestIdx = key.tokenIndex
                            }
                        }
                    }
                    bestIdx?.let(onTokenTap)
                }
            }
    ) {
        val cell = size.width / 15f

        // 1. Draw base 15x15 white grid tracks
        drawRect(color = BoardCream, size = size)

        // 2. Draw colored start cells & home columns
        // Seat 0 Red home column (1..5, 7) and start (1, 6)
        for (c in 1..5) fillCell(c, 7, cell, LudoRed)
        fillCell(1, 6, cell, LudoRed)

        // Seat 1 Green home column (7, 1..5) and start (8, 1)
        for (r in 1..5) fillCell(7, r, cell, LudoGreen)
        fillCell(8, 1, cell, LudoGreen)

        // Seat 2 Yellow home column (9..13, 7) and start (13, 8)
        for (c in 9..13) fillCell(c, 7, cell, LudoYellow)
        fillCell(13, 8, cell, LudoYellow)

        // Seat 3 Blue home column (7, 9..13) and start (6, 13)
        for (r in 9..13) fillCell(7, r, cell, LudoBlue)
        fillCell(6, 13, cell, LudoBlue)

        // 3. Draw safe star squares
        LudoEngine.SAFE_ABSOLUTE.forEach { absIdx ->
            val (col, row) = LudoEngine.OUTER_TRACK[absIdx]
            val isStart = absIdx in LudoEngine.START
            if (!isStart) {
                fillCell(col, row, cell, BoardSafeTile)
            }
            drawStar(
                center = Offset((col + 0.5f) * cell, (row + 0.5f) * cell),
                outerRadius = cell * 0.34f,
                innerRadius = cell * 0.15f,
                color = if (isStart) Color.White.copy(alpha = 0.92f) else NavyMidnight.copy(alpha = 0.5f)
            )
        }

        // 4. Draw grid lines over track cells
        for (c in 0 until 15) {
            for (r in 0 until 15) {
                val inYard = (c < 6 || c >= 9) && (r < 6 || r >= 9)
                val inCenter = c in 6..8 && r in 6..8
                if (!inYard && !inCenter) {
                    drawRect(
                        color = BoardGridLine,
                        topLeft = Offset(c * cell, r * cell),
                        size = Size(cell, cell),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }
        }

        // 5. Draw 4 colored 6x6 Home Yards
        drawHomeYard(0, 0, cell, LudoRed, LudoRedLight, LudoRedDark, gameState.turn == 0, 0 in activeSeats)
        drawHomeYard(9, 0, cell, LudoGreen, LudoGreenLight, LudoGreenDark, gameState.turn == 1, 1 in activeSeats)
        drawHomeYard(9, 9, cell, LudoYellow, LudoYellowLight, LudoYellowDark, gameState.turn == 2, 2 in activeSeats)
        drawHomeYard(0, 9, cell, LudoBlue, LudoBlueLight, LudoBlueDark, gameState.turn == 3, 3 in activeSeats)

        // 6. Draw 3x3 Center Home Finishing Triangles
        drawCenterHome(cell)

        // 7. Capture burst effect
        captureBurst?.let { burst ->
            val cx = burst.point.col * cell
            val cy = burst.point.row * cell
            drawCircle(
                color = burst.color.copy(alpha = 0.35f),
                radius = cell * 0.72f,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color.White,
                radius = cell * 0.55f,
                center = Offset(cx, cy),
                style = Stroke(width = 3.dp.toPx())
            )
        }

        // 8. Draw all tokens (non-movable first, movable on top)
        val sortedTokens = renderedTokens.sortedBy { (key, _, _) ->
            if (key.seat == mySeat && key.tokenIndex in movableIndices) 1 else 0
        }
        sortedTokens.forEach { (key, _, ptAndScale) ->
            val pt = ptAndScale.first
            val scale = ptAndScale.second
            val isMovable = key.seat == mySeat && key.tokenIndex in movableIndices
            val center = Offset(pt.col * cell, pt.row * cell)
            val baseRadius = cell * 0.37f * scale

            if (isMovable) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.92f),
                    radius = baseRadius * pulseScale * 1.25f,
                    center = center
                )
                drawCircle(
                    color = seatColor(key.seat).copy(alpha = 0.45f),
                    radius = baseRadius * pulseScale * 1.45f,
                    center = center,
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }

            drawPawn(
                center = center,
                radius = if (isMovable) baseRadius * 1.08f else baseRadius,
                fill = seatColor(key.seat),
                dark = seatDarkColor(key.seat),
                isMovable = isMovable
            )
        }
    }
}

private fun DrawScope.fillCell(col: Int, row: Int, cell: Float, color: Color) {
    drawRect(
        color = color,
        topLeft = Offset(col * cell, row * cell),
        size = Size(cell, cell)
    )
}

private fun DrawScope.drawHomeYard(
    startCol: Int,
    startRow: Int,
    cell: Float,
    mainColor: Color,
    lightColor: Color,
    darkColor: Color,
    isActiveTurn: Boolean,
    isSeatPresent: Boolean
) {
    val left = startCol * cell
    val top = startRow * cell
    val yardSize = cell * 6f

    drawRect(
        color = if (isSeatPresent) mainColor else mainColor.copy(alpha = 0.78f),
        topLeft = Offset(left, top),
        size = Size(yardSize, yardSize)
    )

    if (isActiveTurn) {
        drawRect(
            color = Color.White.copy(alpha = 0.38f),
            topLeft = Offset(left + 2.dp.toPx(), top + 2.dp.toPx()),
            size = Size(yardSize - 4.dp.toPx(), yardSize - 4.dp.toPx()),
            style = Stroke(width = 3.dp.toPx())
        )
    }

    val innerPad = cell * 0.85f
    val innerSize = yardSize - innerPad * 2f
    drawRoundRect(
        color = if (isSeatPresent) Color.White else Color.White.copy(alpha = 0.86f),
        topLeft = Offset(left + innerPad, top + innerPad),
        size = Size(innerSize, innerSize),
        cornerRadius = CornerRadius(cell * 0.55f, cell * 0.55f)
    )
    drawRoundRect(
        color = darkColor.copy(alpha = if (isSeatPresent) 0.28f else 0.14f),
        topLeft = Offset(left + innerPad, top + innerPad),
        size = Size(innerSize, innerSize),
        cornerRadius = CornerRadius(cell * 0.55f, cell * 0.55f),
        style = Stroke(width = 1.5.dp.toPx())
    )

    val spots = listOf(
        Offset(left + cell * 2.05f, top + cell * 2.05f),
        Offset(left + cell * 3.95f, top + cell * 2.05f),
        Offset(left + cell * 2.05f, top + cell * 3.95f),
        Offset(left + cell * 3.95f, top + cell * 3.95f)
    )
    spots.forEach { pt ->
        drawCircle(
            color = if (isSeatPresent) lightColor else lightColor.copy(alpha = 0.55f),
            radius = cell * 0.56f,
            center = pt
        )
        drawCircle(
            color = mainColor.copy(alpha = if (isSeatPresent) 0.65f else 0.35f),
            radius = cell * 0.56f,
            center = pt,
            style = Stroke(width = 1.5.dp.toPx())
        )
    }
}

private fun DrawScope.drawCenterHome(cell: Float) {
    val left = 6f * cell
    val top = 6f * cell
    val right = 9f * cell
    val bottom = 9f * cell
    val center = Offset(7.5f * cell, 7.5f * cell)

    // Left (Red), Top (Green), Right (Yellow), Bottom (Blue)
    drawPath(Path().apply {
        moveTo(left, top); lineTo(center.x, center.y); lineTo(left, bottom); close()
    }, color = LudoRed)

    drawPath(Path().apply {
        moveTo(left, top); lineTo(right, top); lineTo(center.x, center.y); close()
    }, color = LudoGreen)

    drawPath(Path().apply {
        moveTo(right, top); lineTo(right, bottom); lineTo(center.x, center.y); close()
    }, color = LudoYellow)

    drawPath(Path().apply {
        moveTo(left, bottom); lineTo(center.x, center.y); lineTo(right, bottom); close()
    }, color = LudoBlue)

    drawRect(
        color = NavyMidnight.copy(alpha = 0.6f),
        topLeft = Offset(left, top),
        size = Size(cell * 3f, cell * 3f),
        style = Stroke(width = 1.5.dp.toPx())
    )
    drawLine(NavyMidnight.copy(alpha = 0.5f), Offset(left, top), Offset(right, bottom), 1.5.dp.toPx())
    drawLine(NavyMidnight.copy(alpha = 0.5f), Offset(right, top), Offset(left, bottom), 1.5.dp.toPx())
    drawCircle(color = Color.White.copy(alpha = 0.9f), radius = cell * 0.36f, center = center)
    drawStar(center = center, outerRadius = cell * 0.25f, innerRadius = cell * 0.11f, color = NavyMidnight)
}

private fun DrawScope.drawPawn(
    center: Offset,
    radius: Float,
    fill: Color,
    dark: Color,
    isMovable: Boolean
) {
    // Soft ambient shadow below pawn
    drawCircle(
        color = Color.Black.copy(alpha = 0.40f),
        radius = radius * 1.04f,
        center = Offset(center.x, center.y + radius * 0.22f)
    )
    // Lower bevel rim (3D base)
    drawCircle(
        color = dark,
        radius = radius,
        center = Offset(center.x, center.y + radius * 0.06f)
    )
    // Crisp white outer collar
    drawCircle(
        color = Color.White,
        radius = radius * 0.96f,
        center = center
    )
    // Saturated radial dome body
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(fill.copy(alpha = 1f), fill, dark),
            center = Offset(center.x - radius * 0.24f, center.y - radius * 0.28f),
            radius = radius * 1.15f
        ),
        radius = radius * 0.80f,
        center = center
    )
    // Inner crown ring for 3D depth
    drawCircle(
        color = Color.White.copy(alpha = if (isMovable) 0.55f else 0.30f),
        radius = radius * 0.52f,
        center = Offset(center.x, center.y - radius * 0.04f),
        style = Stroke(width = (radius * 0.10f).coerceAtLeast(1.2f))
    )
    // Specular glossy highlight
    drawCircle(
        color = Color.White.copy(alpha = if (isMovable) 0.92f else 0.68f),
        radius = radius * 0.24f,
        center = Offset(center.x - radius * 0.22f, center.y - radius * 0.24f)
    )
}

private fun DrawScope.drawStar(
    center: Offset,
    outerRadius: Float,
    innerRadius: Float,
    color: Color
) {
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outerRadius else innerRadius
        val angle = -PI / 2.0 + (i * PI / 5.0)
        val x = center.x + (r * cos(angle)).toFloat()
        val y = center.y + (r * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path = path, color = color)
}

fun seatColor(seat: Int): Color = when (seat) {
    0 -> LudoRed
    1 -> LudoGreen
    2 -> LudoYellow
    3 -> LudoBlue
    else -> LudoRed
}

fun seatDarkColor(seat: Int): Color = when (seat) {
    0 -> LudoRedDark
    1 -> LudoGreenDark
    2 -> LudoYellowDark
    3 -> LudoBlueDark
    else -> LudoRedDark
}

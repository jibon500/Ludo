package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyMidnight
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun LudoDiceWidget(
    diceValue: Int?,
    canRoll: Boolean,
    isRolling: Boolean,
    seatColor: Color,
    reducedMotion: Boolean,
    onRollClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "dice_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (canRoll && !reducedMotion) 1.09f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dice_scale"
    )
    val spinZ by animateFloatAsState(
        targetValue = if (isRolling && !reducedMotion) 360f else 0f,
        animationSpec = tween(420),
        label = "dice_spin_z"
    )
    val tiltX by animateFloatAsState(
        targetValue = if (isRolling && !reducedMotion) 24f else 0f,
        animationSpec = tween(220),
        label = "dice_tilt_x"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(64.dp)
                .scale(pulseScale)
                .graphicsLayer {
                    rotationZ = spinZ
                    rotationX = tiltX
                    cameraDistance = 12f * density
                }
                .shadow(
                    elevation = if (canRoll) 10.dp else 4.dp,
                    shape = RoundedCornerShape(16.dp),
                    ambientColor = if (canRoll) GoldPrimary else seatColor,
                    spotColor = if (canRoll) GoldPrimary else Color.Black
                )
                .clip(RoundedCornerShape(16.dp))
                .border(
                    width = if (canRoll) 2.5.dp else 1.5.dp,
                    color = if (canRoll) GoldPrimary else seatColor.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(16.dp)
                )
                .clickable(enabled = canRoll && !isRolling, onClick = onRollClick)
                .testTag("roll_dice_button")
                .semantics {
                    contentDescription = if (canRoll) "Roll dice" else "Dice value ${diceValue ?: 0}"
                }
        ) {
            DiceCubeCanvas(
                value = diceValue ?: 0,
                isWhiteCube = true,
                accentColor = if (canRoll) GoldPrimary else seatColor,
                modifier = Modifier.size(64.dp)
            )
        }
        Text(
            text = when {
                isRolling -> "Rolling…"
                canRoll -> "Tap to Roll"
                diceValue != null -> "Rolled: $diceValue"
                else -> "Wait…"
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (canRoll) GoldPrimary else TextSecondary,
            maxLines = 1
        )
    }
}

/**
 * Per-seat dice control embedded directly inside each player's card.
 * Only the authenticated seat owner can tap to roll during their roll window;
 * all other seats stay locked and visually disabled.
 */
@Composable
fun SeatDiceButton(
    seat: Int,
    diceValue: Int?,
    lastDiceValue: Int? = null,
    isSeatTurn: Boolean,
    isMySeat: Boolean,
    canRoll: Boolean,
    isRolling: Boolean,
    seatColor: Color,
    reducedMotion: Boolean,
    size: Dp = 44.dp,
    onRollClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactive = isMySeat && isSeatTurn && canRoll && !isRolling
    val shownValue = if (isSeatTurn) (diceValue ?: 0) else (lastDiceValue ?: 0)
    val pulseTransition = rememberInfiniteTransition(label = "seat_dice_$seat")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (interactive && !reducedMotion) 1.10f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(550, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "seat_dice_scale_$seat"
    )
    val spinZ by animateFloatAsState(
        targetValue = if (isSeatTurn && isRolling && !reducedMotion) 360f else 0f,
        animationSpec = tween(360),
        label = "seat_dice_spin_$seat"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(size)
                .scale(pulseScale)
                .graphicsLayer { rotationZ = spinZ }
                .alpha(if (isSeatTurn) 1f else 0.36f)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    when {
                        interactive || isSeatTurn -> Brush.linearGradient(listOf(Color.White, Color(0xFFE2E8F0)))
                        else -> Brush.linearGradient(listOf(NavySurfaceElevated, NavyMidnight))
                    }
                )
                .border(
                    width = if (interactive) 2.5.dp else if (isSeatTurn) 1.8.dp else 1.dp,
                    color = when {
                        interactive -> GoldPrimary
                        isSeatTurn -> seatColor
                        else -> NavyBorder
                    },
                    shape = RoundedCornerShape(11.dp)
                )
                .clickable(enabled = interactive, onClick = onRollClick)
                .testTag("seat_dice_button_$seat")
                .semantics {
                    contentDescription = when {
                        interactive -> "Roll dice for your turn"
                        isSeatTurn -> "Player dice value $shownValue"
                        else -> "Locked dice for seat $seat"
                    }
                }
        ) {
            DiceCubeCanvas(
                value = shownValue,
                isWhiteCube = interactive || isSeatTurn,
                accentColor = if (interactive) GoldPrimary else seatColor,
                modifier = Modifier.size(size)
            )
        }

        if (isSeatTurn && diceValue != null && diceValue in 1..6) {
            Surface(
                color = GoldPrimary,
                shape = CircleShape,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .size(18.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = diceValue.toString(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = NavyMidnight
                    )
                }
            }
        }
    }
}

@Composable
private fun DiceCubeCanvas(
    value: Int,
    isWhiteCube: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        if (isWhiteCube) {
            // 3D beveled white cube shell
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFE2E8F0), Color(0xFFCBD5E1)),
                    start = Offset(0f, 0f),
                    end = Offset(w, h)
                ),
                size = size
            )
            // Bottom / right shadow bevel
            drawRoundRect(
                color = Color(0xFF94A3B8).copy(alpha = 0.5f),
                topLeft = Offset(w * 0.06f, h * 0.08f),
                size = Size(w * 0.88f, h * 0.88f),
                cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
                style = Stroke(width = w * 0.04f)
            )
            // Raised ivory top face
            drawRoundRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFFF8FAFC), Color(0xFFE2E8F0)),
                    center = Offset(w * 0.32f, h * 0.30f),
                    radius = w * 0.78f
                ),
                topLeft = Offset(w * 0.08f, h * 0.06f),
                size = Size(w * 0.84f, h * 0.84f),
                cornerRadius = CornerRadius(w * 0.18f, w * 0.18f)
            )
            // Subtle top specular edge
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(w * 0.09f, h * 0.07f),
                size = Size(w * 0.82f, h * 0.82f),
                cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
                style = Stroke(width = w * 0.025f)
            )
        } else {
            drawRect(
                color = NavyMidnight,
                size = size
            )
            drawRoundRect(
                color = accentColor.copy(alpha = 0.2f),
                topLeft = Offset(w * 0.08f, h * 0.08f),
                size = Size(w * 0.84f, h * 0.84f),
                cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
                style = Stroke(width = w * 0.03f)
            )
        }

        val pipColor = if (isWhiteCube) NavyMidnight else TextMuted
        val pad = w * 0.25f
        val r = w * 0.082f
        val left = pad
        val midX = w * 0.50f
        val right = w - pad
        val top = pad
        val midY = h * 0.50f
        val bottom = h - pad

        val pts = when (value) {
            1 -> listOf(Offset(midX, midY))
            2 -> listOf(Offset(left, top), Offset(right, bottom))
            3 -> listOf(Offset(left, top), Offset(midX, midY), Offset(right, bottom))
            4 -> listOf(Offset(left, top), Offset(right, top), Offset(left, bottom), Offset(right, bottom))
            5 -> listOf(
                Offset(left, top), Offset(right, top),
                Offset(midX, midY),
                Offset(left, bottom), Offset(right, bottom)
            )
            6 -> listOf(
                Offset(left, top), Offset(right, top),
                Offset(left, midY), Offset(right, midY),
                Offset(left, bottom), Offset(right, bottom)
            )
            else -> listOf(Offset(midX, midY))
        }

        pts.forEach { pt ->
            val alpha = if (value in 1..6) 1f else 0.24f
            // Tiny recessed pip highlight
            drawCircle(
                color = Color.White.copy(alpha = alpha * 0.55f),
                radius = r,
                center = Offset(pt.x, pt.y + r * 0.18f)
            )
            drawCircle(
                color = pipColor.copy(alpha = alpha),
                radius = r,
                center = pt
            )
        }
    }
}

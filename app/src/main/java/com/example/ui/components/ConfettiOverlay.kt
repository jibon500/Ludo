package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LudoBlue
import com.example.ui.theme.LudoGreen
import com.example.ui.theme.LudoRed
import com.example.ui.theme.LudoYellow
import kotlinx.coroutines.delay
import kotlin.math.sin
import kotlin.random.Random

private data class ConfettiPiece(
    val xFraction: Float,
    val startY: Float,
    val speed: Float,
    val swayFreq: Float,
    val sizeDp: Float,
    val colorIndex: Int
)

@Composable
fun ConfettiOverlay(
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    if (reducedMotion) return

    val colors = remember { listOf(LudoRed, LudoGreen, LudoYellow, LudoBlue, GoldPrimary) }
    val pieces = remember {
        val rng = Random(42)
        List(56) {
            ConfettiPiece(
                xFraction = rng.nextFloat(),
                startY = rng.nextFloat() * -0.8f,
                speed = 0.35f + rng.nextFloat() * 0.45f,
                swayFreq = 2f + rng.nextFloat() * 3f,
                sizeDp = 6f + rng.nextFloat() * 7f,
                colorIndex = it % 5
            )
        }
    }

    var elapsedMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(16L)
            elapsedMs += 16L
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val t = elapsedMs / 1000f
        pieces.forEach { p ->
            val yProgress = (p.startY + t * p.speed) % 1.25f
            val y = yProgress * size.height
            val x = (p.xFraction * size.width) + sin(t * p.swayFreq + p.xFraction * 10f) * 28f
            val px = p.sizeDp * density
            drawRect(
                color = colors[p.colorIndex].copy(alpha = 0.88f),
                topLeft = Offset(x, y),
                size = Size(px, px * 0.55f)
            )
        }
    }
}

package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueDeep
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonDeep
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.LudoBlue
import com.example.ui.theme.LudoGreen
import com.example.ui.theme.LudoRed
import com.example.ui.theme.LudoYellow
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyDeepSpace
import com.example.ui.theme.NavyMidnight
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VioletAccent
import kotlin.random.Random

@Composable
fun CosmicBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val stars = androidx.compose.runtime.remember {
        val rng = Random(2026)
        List(36) {
            Triple(rng.nextFloat(), rng.nextFloat(), 1f + rng.nextFloat() * 2f)
        }
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(NavyMidnight, NavyDeepSpace, Color(0xFF0E1A47))
                )
            )
            .drawBehind {
                // Cosmic radial blue/purple ambient glows
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ElectricBlue.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.16f),
                        radius = size.width * 0.85f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(VioletAccent.copy(alpha = 0.18f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.65f),
                        radius = size.width * 0.7f
                    )
                )
                stars.forEach { (fx, fy, r) ->
                    drawCircle(
                        color = Color.White.copy(alpha = 0.35f),
                        radius = r * density * 0.7f,
                        center = Offset(fx * size.width, fy * size.height)
                    )
                }
            }
    ) {
        content()
    }
}

@Composable
fun NeonCard(
    modifier: Modifier = Modifier,
    glowColors: List<Color> = listOf(CyanAccent.copy(alpha = 0.75f), ElectricBlue.copy(alpha = 0.65f)),
    containerBrush: Brush = Brush.verticalGradient(listOf(NavySurfaceElevated, NavySurface)),
    cornerRadius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = modifier
        .clip(shape)
        .background(containerBrush)
        .border(BorderStroke(1.5.dp, Brush.linearGradient(glowColors)), shape)
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }

    Column(
        modifier = baseModifier,
        content = content
    )
}

enum class GlossyStyle {
    GREEN,
    BLUE,
    RED,
    GOLD
}

@Composable
fun GlossyPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: GlossyStyle = GlossyStyle.GREEN,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    icon: ImageVector? = null,
    height: Dp = 52.dp
) {
    val (topColor, bottomColor, borderColor, textColor) = when (style) {
        GlossyStyle.GREEN -> listOf(Color(0xFF4ADE80), EmeraldDeep, Color(0xFF86EFAC), Color.White)
        GlossyStyle.BLUE -> listOf(Color(0xFF60A5FA), ElectricBlueDeep, Color(0xFF93C5FD), Color.White)
        GlossyStyle.RED -> listOf(Color(0xFFF87171), ErrorCrimsonDeep, Color(0xFFFCA5A5), Color.White)
        GlossyStyle.GOLD -> listOf(GoldPrimary, GoldAmber, Color(0xFFFEF08A), NavyMidnight)
    }

    val shape = RoundedCornerShape(16.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(height)
            .clip(shape)
            .background(
                if (enabled) Brush.verticalGradient(listOf(topColor, bottomColor))
                else Brush.verticalGradient(listOf(NavySurfaceElevated, NavySurface))
            )
            .border(
                width = 1.5.dp,
                color = if (enabled) borderColor.copy(alpha = 0.7f) else NavyBorder,
                shape = shape
            )
            .clickable(enabled = enabled && !isLoading, onClick = onClick)
            .padding(horizontal = 16.dp)
    ) {
        if (isLoading) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    color = textColor,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = textColor
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (enabled) textColor else TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) textColor else TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

enum class BottomNavTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    GAMES("Games", Icons.Filled.Casino, Icons.Outlined.Casino, "nav_games"),
    WALLET("Wallet", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_wallet"),
    PROFILE("Profile", Icons.Filled.Person, Icons.Outlined.Person, "nav_profile"),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
}

@Composable
fun LudoBottomNavBar(
    selectedTab: BottomNavTab,
    onTabSelect: (BottomNavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = NavyMidnight.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, NavyBorder.copy(alpha = 0.8f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(vertical = 6.dp, horizontal = 4.dp)
        ) {
            BottomNavTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onTabSelect(tab) }
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .testTag(tab.tag)
                ) {
                    Icon(
                        imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tab.label,
                        tint = if (isSelected) GoldPrimary else TextMuted,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) GoldPrimary else TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun LudoStarEmblemCanvas(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h * 0.56f

        // Pedestal glow ring
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(GoldPrimary.copy(alpha = 0.45f), CyanAccent.copy(alpha = 0.2f), Color.Transparent),
                center = Offset(cx, cy + h * 0.16f),
                radius = w * 0.48f
            )
        )

        // Golden Crown at top
        val crownTop = h * 0.04f
        val crownBottom = h * 0.24f
        val crownPath = Path().apply {
            moveTo(cx - w * 0.22f, crownBottom)
            lineTo(cx - w * 0.26f, crownTop + h * 0.05f)
            lineTo(cx - w * 0.11f, crownTop + h * 0.12f)
            lineTo(cx, crownTop)
            lineTo(cx + w * 0.11f, crownTop + h * 0.12f)
            lineTo(cx + w * 0.26f, crownTop + h * 0.05f)
            lineTo(cx + w * 0.22f, crownBottom)
            close()
        }
        drawPath(
            path = crownPath,
            brush = Brush.verticalGradient(listOf(Color(0xFFFEF08A), GoldAmber))
        )

        // Glowing shield badge
        drawCircle(
            brush = Brush.verticalGradient(listOf(ElectricBlue, Color(0xFF1E3A8A))),
            radius = w * 0.30f,
            center = Offset(cx, h * 0.38f)
        )
        drawCircle(
            color = GoldPrimary,
            radius = w * 0.30f,
            center = Offset(cx, h * 0.38f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx())
        )

        // Pedestal disc
        drawOval(
            brush = Brush.horizontalGradient(listOf(GoldAmber, GoldPrimary, GoldAmber)),
            topLeft = Offset(cx - w * 0.38f, h * 0.72f),
            size = androidx.compose.ui.geometry.Size(w * 0.76f, h * 0.16f)
        )
        drawOval(
            color = Color(0xFF1E293B),
            topLeft = Offset(cx - w * 0.33f, h * 0.74f),
            size = androidx.compose.ui.geometry.Size(w * 0.66f, h * 0.11f)
        )

        // 4 glossy Ludo pawns standing around the dice
        val pawnPositions = listOf(
            Offset(cx - w * 0.28f, h * 0.62f) to LudoRed,
            Offset(cx - w * 0.17f, h * 0.72f) to LudoGreen,
            Offset(cx + w * 0.28f, h * 0.62f) to LudoYellow,
            Offset(cx + w * 0.16f, h * 0.72f) to LudoBlue
        )
        pawnPositions.forEach { (pt, color) ->
            // Cone body
            val body = Path().apply {
                moveTo(pt.x, pt.y - h * 0.08f)
                lineTo(pt.x + w * 0.065f, pt.y + h * 0.11f)
                lineTo(pt.x - w * 0.065f, pt.y + h * 0.11f)
                close()
            }
            drawPath(body, color)
            // Head sphere
            drawCircle(color = color, radius = w * 0.052f, center = Offset(pt.x, pt.y - h * 0.10f))
            drawCircle(
                color = Color.White.copy(alpha = 0.55f),
                radius = w * 0.018f,
                center = Offset(pt.x - w * 0.015f, pt.y - h * 0.115f)
            )
        }

        // Central 3D white die
        val dieSize = w * 0.24f
        val dieLeft = cx - dieSize / 2f
        val dieTop = h * 0.54f
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(dieLeft, dieTop),
            size = androidx.compose.ui.geometry.Size(dieSize, dieSize),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx(), 10.dp.toPx())
        )
        drawRoundRect(
            color = Color(0xFFCBD5E1),
            topLeft = Offset(dieLeft, dieTop),
            size = androidx.compose.ui.geometry.Size(dieSize, dieSize),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx(), 10.dp.toPx()),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
        )
        // Die 5 pips
        val pipR = dieSize * 0.09f
        listOf(
            Offset(dieLeft + dieSize * 0.26f, dieTop + dieSize * 0.26f),
            Offset(dieLeft + dieSize * 0.74f, dieTop + dieSize * 0.26f),
            Offset(dieLeft + dieSize * 0.50f, dieTop + dieSize * 0.50f),
            Offset(dieLeft + dieSize * 0.26f, dieTop + dieSize * 0.74f),
            Offset(dieLeft + dieSize * 0.74f, dieTop + dieSize * 0.74f)
        ).forEach { pip ->
            drawCircle(color = Color(0xFF0F172A), radius = pipR, center = pip)
        }
    }
}

package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.AppConfig
import com.example.data.model.SocketConnectionStatus
import com.example.ui.components.BottomNavTab
import com.example.ui.components.ConnectionChip
import com.example.ui.components.CosmicBackground
import com.example.ui.components.EmptyOrErrorCard
import com.example.ui.components.LudoBottomNavBar
import com.example.ui.components.LudoTopBar
import com.example.ui.components.NeonCard
import com.example.ui.components.ServerCapabilityNoticeCard
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    username: String?,
    soundEnabled: Boolean,
    vibrationEnabled: Boolean,
    reducedMotion: Boolean,
    socketStatus: SocketConnectionStatus,
    onSoundChange: (Boolean) -> Unit,
    onVibrationChange: (Boolean) -> Unit,
    onReducedMotionChange: (Boolean) -> Unit,
    onReconnectSocket: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenForgotPassword: () -> Unit,
    onLogout: () -> Unit,
    onTabSelect: (BottomNavTab) -> Unit,
    onBack: () -> Unit
) {
    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { LudoTopBar(title = "Settings", onBack = onBack) },
            bottomBar = {
                LudoBottomNavBar(selectedTab = BottomNavTab.SETTINGS, onTabSelect = onTabSelect)
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.widthIn(max = 580.dp).fillMaxSize()
                ) {
                    item {
                        NeonCard(
                            glowColors = listOf(CyanAccent.copy(alpha = 0.7f), NavyBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SettingsRow(
                                    icon = Icons.Filled.VolumeUp,
                                    iconTint = CyanAccent,
                                    title = "Game Sound Effects",
                                    subtitle = "Toggle dice and board audio cues",
                                    trailing = {
                                        Switch(
                                            checked = soundEnabled,
                                            onCheckedChange = onSoundChange,
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = CyanAccent
                                            ),
                                            modifier = Modifier.testTag("settings_sound_switch")
                                        )
                                    }
                                )
                                HorizontalDivider(color = NavyBorder.copy(alpha = 0.5f))

                                SettingsRow(
                                    icon = Icons.Filled.Vibration,
                                    iconTint = CyanAccent,
                                    title = "Vibration",
                                    subtitle = "Haptic feedback on dice roll and token moves",
                                    trailing = {
                                        Switch(
                                            checked = vibrationEnabled,
                                            onCheckedChange = onVibrationChange,
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = CyanAccent
                                            ),
                                            modifier = Modifier.testTag("settings_vibration_switch")
                                        )
                                    }
                                )
                                HorizontalDivider(color = NavyBorder.copy(alpha = 0.5f))

                                SettingsRow(
                                    icon = Icons.Filled.Info,
                                    iconTint = CyanAccent,
                                    title = "Reduced Motion",
                                    subtitle = "Minimize confetti and dice spin animations",
                                    trailing = {
                                        Switch(
                                            checked = reducedMotion,
                                            onCheckedChange = onReducedMotionChange,
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = CyanAccent
                                            ),
                                            modifier = Modifier.testTag("settings_reduced_motion_switch")
                                        )
                                    }
                                )
                                HorizontalDivider(color = NavyBorder.copy(alpha = 0.5f))

                                SettingsRow(
                                    icon = Icons.Filled.SupportAgent,
                                    iconTint = CyanAccent,
                                    title = "Live Support",
                                    subtitle = "Message the support team and view replies",
                                    onClick = onOpenSupport,
                                    modifier = Modifier.testTag("settings_live_support_button"),
                                    trailing = {
                                        Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                                    }
                                )
                                HorizontalDivider(color = NavyBorder.copy(alpha = 0.5f))

                                SettingsRow(
                                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                                    iconTint = CyanAccent,
                                    title = "Help & FAQ",
                                    subtitle = "Ludo rules, wallet, and matchmaking guide",
                                    onClick = onOpenHelp,
                                    trailing = {
                                        Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                                    }
                                )
                                HorizontalDivider(color = NavyBorder.copy(alpha = 0.5f))

                                SettingsRow(
                                    icon = Icons.Filled.LockReset,
                                    iconTint = GoldPrimary,
                                    title = "Reset Password via Email",
                                    subtitle = "Verify via Gmail OTP to set a new password",
                                    onClick = onOpenForgotPassword,
                                    modifier = Modifier.testTag("settings_reset_password_button"),
                                    trailing = {
                                        Icon(Icons.AutoMirrored.Filled.ArrowForwardIos, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                                    }
                                )
                                HorizontalDivider(color = NavyBorder.copy(alpha = 0.5f))

                                SettingsRow(
                                    icon = Icons.Filled.Refresh,
                                    iconTint = GoldPrimary,
                                    title = "Server Connection",
                                    subtitle = "${AppConfig.SERVER_URL} • ${username ?: ""}",
                                    onClick = onReconnectSocket,
                                    trailing = { ConnectionChip(status = socketStatus) }
                                )
                                HorizontalDivider(color = NavyBorder.copy(alpha = 0.5f))

                                SettingsRow(
                                    icon = Icons.AutoMirrored.Filled.ExitToApp,
                                    iconTint = ErrorCrimson,
                                    title = "Logout",
                                    titleColor = ErrorCrimson,
                                    onClick = onLogout,
                                    modifier = Modifier.testTag("settings_logout_button")
                                )
                            }
                        }
                    }

                    item {
                        ServerCapabilityNoticeCard(
                            title = "Push Notification Preferences",
                            description = "Push subscription preferences are omitted because the server does not currently expose a device push-token endpoint."
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String? = null,
    titleColor: Color = TextPrimary,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(iconTint.copy(alpha = 0.16f))
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = titleColor)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        trailing()
    }
}

private data class FaqItem(val question: String, val answer: String)

@Composable
fun HelpScreen(onBack: () -> Unit) {
    val faqs = remember {
        listOf(
            FaqItem(
                "How do I play Ludo?",
                "Each player has 4 tokens. Roll a 6 to move a token out of your home yard onto the 52-tile outer track, race around into your colored home column, and reach the center finish zone. Starred squares are safe zones where tokens cannot be captured."
            ),
            FaqItem(
                "How do I start a multiplayer Ludo match?",
                "Pick any active entry-fee tier on Home or the Games tab and tap 'Find Match'. The server matches you automatically with other players in that tier and launches the Ludo board as soon as the match is ready."
            ),
            FaqItem(
                "How do entry fees, deposits, withdrawals, and gifts work?",
                "Entry tiers load live from GET /api/tiers, wallet balances and methods load from GET /api/wallet, deposits submit to POST /api/deposit, withdrawals submit to POST /api/withdraw, and history loads from GET /api/history. Automatic queue matching requires the matchmaking queue handler on https://ludo.8com.shop."
            ),
            FaqItem(
                "What should I do if I lose connection?",
                "The app automatically attempts to reconnect to Socket.IO. You can also tap 'Reconnect' in the top banner or Settings to restore your active match session."
            )
        )
    }

    var expandedIndex by remember { mutableStateOf<Int?>(0) }

    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { LudoTopBar(title = "Help & Support", onBack = onBack) }
        ) { innerPadding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.widthIn(max = 580.dp).fillMaxSize()
                ) {
                    item {
                        Text("Frequently Asked Questions", style = MaterialTheme.typography.titleLarge, color = GoldPrimary)
                    }

                    itemsIndexed(faqs) { index, faq ->
                        val expanded = expandedIndex == index
                        NeonCard(
                            glowColors = if (expanded) listOf(GoldPrimary, CyanAccent) else listOf(NavyBorder, NavyBorder),
                            onClick = { expandedIndex = if (expanded) null else index },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = faq.question,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    Icon(
                                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = if (expanded) "Collapse" else "Expand",
                                        tint = GoldPrimary
                                    )
                                }
                                AnimatedVisibility(visible = expanded) {
                                    Text(
                                        text = faq.answer,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary,
                                        modifier = Modifier.padding(top = 10.dp)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        ServerCapabilityNoticeCard(
                            title = "Need Direct Help?",
                            description = "Use Live Support from your Profile or Settings to send messages to the support team via /api/support/threads."
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NotFoundScreen(onReturnHome: () -> Unit) {
    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { LudoTopBar(title = "Page Not Found") }
        ) { innerPadding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyOrErrorCard(
                    icon = Icons.Filled.SearchOff,
                    title = "Screen Not Found",
                    description = "The page you requested is not available.",
                    actionLabel = "Back to Home",
                    onAction = onReturnHome,
                    modifier = Modifier.widthIn(max = 460.dp)
                )
            }
        }
    }
}

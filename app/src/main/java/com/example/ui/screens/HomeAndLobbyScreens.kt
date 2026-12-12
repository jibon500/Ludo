package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppMessages
import com.example.data.model.GameState
import com.example.data.model.MatchmakingState
import com.example.data.model.SocketConnectionStatus
import com.example.data.model.TierDto
import com.example.ui.AppUiState
import com.example.ui.components.BottomNavTab
import com.example.ui.components.CoinBadge
import com.example.ui.components.ConnectionChip
import com.example.ui.components.CosmicBackground
import com.example.ui.components.EmptyOrErrorCard
import com.example.ui.components.GlossyPillButton
import com.example.ui.components.GlossyStyle
import com.example.ui.components.InlineErrorBanner
import com.example.ui.components.LudoBottomNavBar
import com.example.ui.components.LudoStarEmblemCanvas
import com.example.ui.components.LudoTopBar
import com.example.ui.components.NeonCard
import com.example.ui.components.ServerCapabilityNoticeCard
import com.example.ui.components.SocketStatusBanner
import com.example.ui.components.seatColor
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueDeep
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyMidnight
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VioletAccent
import com.example.ui.theme.VioletDeep
import com.example.ui.theme.WarningAmber

@Composable
fun HomeScreen(
    uiState: AppUiState,
    socketStatus: SocketConnectionStatus,
    socketError: String?,
    onRefreshProfile: () -> Unit,
    onRefreshTiers: () -> Unit,
    onReconnectSocket: () -> Unit,
    onResumeSavedMatch: () -> Unit,
    onPlayNowClick: () -> Unit,
    onPlayerCountSelect: (Int) -> Unit,
    onTierSelect: (Int, Int) -> Unit,
    onWalletClick: () -> Unit,
    onInviteClick: () -> Unit,
    onTransactionsClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onProfileClick: () -> Unit,
    onHelpClick: () -> Unit,
    onTabSelect: (BottomNavTab) -> Unit
) {
    val balance = uiState.currentUser?.coinsValue ?: 0.0
    val selectedPlayers = uiState.selectedPlayerCount.coerceIn(2, 4)
    val paidTiers = uiState.tiers.filter { it.hasValidCommission }

    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                LudoBottomNavBar(
                    selectedTab = BottomNavTab.HOME,
                    onTabSelect = onTabSelect
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    // Header: Avatar + Name + Online indicator | Coin Badge (+) + Notifications Bell
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = onProfileClick)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_avatar_player_1797049809103),
                                    contentDescription = "Player avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, CyanAccent, CircleShape)
                                )
                                Column {
                                    Text(
                                        text = uiState.currentUser?.username ?: "Player",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        val statusColor = when (socketStatus) {
                                            SocketConnectionStatus.CONNECTED -> EmeraldAccent
                                            SocketConnectionStatus.CONNECTING,
                                            SocketConnectionStatus.RECONNECTING -> GoldPrimary
                                            else -> WarningAmber
                                        }
                                        val statusLabel = when (socketStatus) {
                                            SocketConnectionStatus.CONNECTED -> "Online"
                                            SocketConnectionStatus.CONNECTING,
                                            SocketConnectionStatus.RECONNECTING -> "Connecting…"
                                            else -> "Offline"
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(statusColor)
                                        )
                                        Text(
                                            text = statusLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = statusColor,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CoinBadge(
                                    coinsValue = balance,
                                    showPlus = true,
                                    onClick = onWalletClick
                                )
                                IconButton(
                                    onClick = onNotificationsClick,
                                    modifier = Modifier.testTag("home_notifications_button")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (uiState.unreadNotificationCount > 0) {
                                                Badge { Text("${uiState.unreadNotificationCount}") }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Notifications,
                                            contentDescription = "Notifications",
                                            tint = GoldPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SocketStatusBanner(
                            status = socketStatus,
                            errorMessage = socketError,
                            onReconnect = onReconnectSocket
                        )
                    }

                    val activeSavedCode = uiState.savedRoomCode
                    if (!activeSavedCode.isNullOrBlank()) {
                        item {
                            NeonCard(
                                glowColors = listOf(EmeraldAccent, CyanAccent),
                                containerBrush = Brush.horizontalGradient(
                                    listOf(Color(0xFF0B3B28), NavySurfaceElevated)
                                ),
                                cornerRadius = 18.dp,
                                onClick = onResumeSavedMatch,
                                modifier = Modifier.fillMaxWidth().testTag("home_resume_match_card")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Active Match Ready",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = EmeraldAccent,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Tap to return to your ongoing Ludo match",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary
                                        )
                                    }
                                    GlossyPillButton(
                                        text = "Resume",
                                        icon = Icons.Filled.PlayArrow,
                                        style = GlossyStyle.GREEN,
                                        height = 40.dp,
                                        onClick = onResumeSavedMatch,
                                        modifier = Modifier.testTag("home_resume_match_button")
                                    )
                                }
                            }
                        }
                    }

                    val liveNotice = uiState.walletOverview?.instructions?.trim()
                    if (!liveNotice.isNullOrBlank()) {
                        item {
                            NeonCard(
                                glowColors = listOf(GoldPrimary.copy(alpha = 0.65f), CyanAccent.copy(alpha = 0.5f)),
                                containerBrush = Brush.horizontalGradient(
                                    listOf(Color(0xFF2B2209), NavySurface)
                                ),
                                cornerRadius = 16.dp,
                                modifier = Modifier.fillMaxWidth().testTag("home_admin_notice")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(GoldPrimary.copy(alpha = 0.18f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Campaign,
                                            contentDescription = "Announcement",
                                            tint = GoldPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Notice",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = GoldPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = liveNotice,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextPrimary,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Welcome Banner
                    item {
                        NeonCard(
                            glowColors = listOf(GoldPrimary.copy(alpha = 0.85f), VioletAccent.copy(alpha = 0.85f)),
                            containerBrush = Brush.horizontalGradient(
                                listOf(VioletDeep.copy(alpha = 0.92f), ElectricBlueDeep.copy(alpha = 0.88f))
                            ),
                            cornerRadius = 20.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Welcome to\nLudo Arena!",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Instant Live Matchmaking",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = GoldPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                LudoStarEmblemCanvas(modifier = Modifier.size(92.dp))
                            }
                        }
                    }

                    // Featured Ludo Game Card with Play Now CTA
                    item {
                        NeonCard(
                            glowColors = listOf(CyanAccent, ElectricBlue),
                            containerBrush = Brush.linearGradient(
                                listOf(Color(0xFF1E3A8A), Color(0xFF0F1E4E))
                            ),
                            cornerRadius = 22.dp,
                            onClick = onPlayNowClick,
                            modifier = Modifier.fillMaxWidth().testTag("home_play_now_card")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxWidth().padding(18.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(Color.White.copy(alpha = 0.12f))
                                        .border(1.5.dp, CyanAccent.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Casino,
                                        contentDescription = "Ludo Game",
                                        tint = Color.White,
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Play Live Ludo",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                    GlossyPillButton(
                                        text = "Play Now",
                                        icon = Icons.AutoMirrored.Filled.ArrowForward,
                                        style = GlossyStyle.GREEN,
                                        height = 44.dp,
                                        onClick = onPlayNowClick,
                                        modifier = Modifier.testTag("home_play_now_button")
                                    )
                                }
                            }
                        }
                    }

                    // Server-Validated Entry Fee Tiers (from GET /api/tiers)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Quick Match (${selectedPlayers}P)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Balance: ${AppMessages.formatTaka(balance)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = GoldPrimary
                                )
                            }

                            PlayerCountSelectorRow(
                                selectedCount = selectedPlayers,
                                onSelectCount = onPlayerCountSelect
                            )

                            if (!uiState.matchmakingError.isNullOrBlank()) {
                                InlineErrorBanner(message = uiState.matchmakingError)
                            }

                            when {
                                uiState.isTiersLoading && paidTiers.isEmpty() -> {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxWidth().padding(20.dp)
                                    ) {
                                        CircularProgressIndicator(color = GoldPrimary)
                                    }
                                }
                                !uiState.tiersError.isNullOrBlank() && paidTiers.isEmpty() -> {
                                    EmptyOrErrorCard(
                                        icon = Icons.Filled.Casino,
                                        title = "Unable to Load Tiers",
                                        description = uiState.tiersError,
                                        actionLabel = "Retry",
                                        onAction = onRefreshTiers
                                    )
                                }
                                paidTiers.isEmpty() -> {
                                    EmptyOrErrorCard(
                                        icon = Icons.Filled.Casino,
                                        title = "No Commission Tiers Available",
                                        description = "No active paid tiers with admin commission are configured right now.",
                                        actionLabel = "Refresh",
                                        onAction = onRefreshTiers
                                    )
                                }
                                else -> {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
                                        modifier = Modifier.fillMaxWidth().testTag("home_tier_carousel")
                                    ) {
                                        items(paidTiers, key = { it.id }) { tier ->
                                            TierQuickCard(
                                                tier = tier,
                                                playerCount = selectedPlayers,
                                                affordable = balance >= tier.feeValue,
                                                enabled = !uiState.isMatchmakingActionLoading,
                                                onClick = { onTierSelect(tier.id, selectedPlayers) },
                                                modifier = Modifier
                                                    .width(150.dp)
                                                    .testTag("home_tier_${tier.id}")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Quick Shortcuts: Wallet / Invite / Profile / Help
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            HomeColorfulTile(
                                title = "Wallet",
                                icon = Icons.Filled.AccountBalanceWallet,
                                borderColor = GoldPrimary,
                                bgBrush = Brush.verticalGradient(listOf(Color(0xFF422F05), NavySurface)),
                                iconTint = GoldPrimary,
                                onClick = onWalletClick,
                                modifier = Modifier.weight(1f).testTag("menu_wallet")
                            )
                            HomeColorfulTile(
                                title = "Invite",
                                icon = Icons.Filled.GroupAdd,
                                borderColor = CyanAccent,
                                bgBrush = Brush.verticalGradient(listOf(Color(0xFF0A334B), NavySurface)),
                                iconTint = CyanAccent,
                                onClick = onInviteClick,
                                modifier = Modifier.weight(1f).testTag("menu_invite")
                            )
                            HomeColorfulTile(
                                title = "Profile",
                                icon = Icons.Filled.Person,
                                borderColor = VioletAccent,
                                bgBrush = Brush.verticalGradient(listOf(Color(0xFF331B6B), NavySurface)),
                                iconTint = Color(0xFFC4B5FD),
                                onClick = onProfileClick,
                                modifier = Modifier.weight(1f).testTag("menu_profile")
                            )
                            HomeColorfulTile(
                                title = "Help",
                                icon = Icons.AutoMirrored.Filled.HelpOutline,
                                borderColor = EmeraldAccent,
                                bgBrush = Brush.verticalGradient(listOf(Color(0xFF073B23), NavySurface)),
                                iconTint = EmeraldAccent,
                                onClick = onHelpClick,
                                modifier = Modifier.weight(1f).testTag("menu_help")
                            )
                        }
                    }

                    // Recent Activity from GET /api/history
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Recent Activity",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "History",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = GoldPrimary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(onClick = onTransactionsClick)
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                                Text(
                                    text = "Refresh ↻",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyanAccent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(onClick = onRefreshProfile)
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        val recent = uiState.walletTransactions.take(3)
                        if (recent.isEmpty()) {
                            NeonCard(
                                glowColors = listOf(GoldPrimary.copy(alpha = 0.55f), NavyBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(GoldPrimary.copy(alpha = 0.16f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.EmojiEvents,
                                            contentDescription = null,
                                            tint = GoldPrimary,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "No Recent Activity Yet",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = GoldPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Tap any entry-fee tier above to join an automatic live Ludo match.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                recent.forEach { tx ->
                                    val statusColor = when (tx.status.lowercase()) {
                                        "approved", "paid", "success", "completed" -> EmeraldAccent
                                        "pending" -> WarningAmber
                                        else -> MaterialTheme.colorScheme.error
                                    }
                                    NeonCard(
                                        glowColors = listOf(CyanAccent.copy(alpha = 0.45f), NavyBorder),
                                        onClick = onTransactionsClick,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth().padding(12.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${tx.type.replaceFirstChar { it.uppercase() }}${tx.method?.let { " • $it" }.orEmpty()}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = TextPrimary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (!tx.createdAt.isNullOrBlank()) {
                                                    Text(
                                                        text = tx.createdAt,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = TextMuted
                                                    )
                                                }
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                val signedAmount = tx.formattedSignedAmount()
                                                Text(
                                                    text = signedAmount,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = if (signedAmount.startsWith("-")) WarningAmber else GoldPrimary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = tx.status.replaceFirstChar { it.uppercase() },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = statusColor
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerCountSelectorRow(
    selectedCount: Int,
    onSelectCount: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        listOf(2, 3, 4).forEach { count ->
            val selected = selectedCount == count
            Surface(
                onClick = { onSelectCount(count) },
                color = if (selected) GoldPrimary.copy(alpha = 0.22f) else NavySurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) GoldPrimary else NavyBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("player_count_$count")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Group,
                        contentDescription = null,
                        tint = if (selected) GoldPrimary else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "$count Players",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) GoldPrimary else TextPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun TierQuickCard(
    tier: TierDto,
    playerCount: Int,
    affordable: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prizePool = tier.estimatedPrizePool(playerCount)
    NeonCard(
        glowColors = if (affordable) listOf(GoldPrimary, GoldAmber) else listOf(NavyBorder, NavyBorder),
        containerBrush = if (affordable) Brush.verticalGradient(listOf(Color(0xFF332607), NavySurface))
        else Brush.verticalGradient(listOf(NavySurfaceElevated, NavySurface)),
        cornerRadius = 16.dp,
        onClick = if (enabled) onClick else null,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.MonetizationOn,
                contentDescription = tier.name,
                tint = if (affordable) GoldPrimary else TextMuted,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = AppMessages.formatTaka(tier.feeValue),
                fontFamily = DisplayFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = if (affordable) GoldPrimary else TextSecondary
            )
            Text(
                text = tier.name,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Win ${AppMessages.formatTaka(prizePool)} (${playerCount}P)",
                style = MaterialTheme.typography.labelSmall,
                color = CyanAccent,
                maxLines = 1
            )
            Text(
                text = if (!affordable) "Low Balance" else "Tap to Play",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (affordable) EmeraldAccent else WarningAmber,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HomeColorfulTile(
    title: String,
    icon: ImageVector,
    borderColor: Color,
    bgBrush: Brush,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    NeonCard(
        glowColors = listOf(borderColor, borderColor.copy(alpha = 0.45f)),
        containerBrush = bgBrush,
        cornerRadius = 18.dp,
        onClick = onClick,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp)
        ) {
            Icon(icon, contentDescription = title, tint = iconTint, modifier = Modifier.size(28.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun GamesScreen(
    uiState: AppUiState,
    socketStatus: SocketConnectionStatus,
    socketError: String?,
    onReconnectSocket: () -> Unit,
    onRefreshTiers: () -> Unit,
    onSelectPlayerCount: (Int) -> Unit,
    onFindMatch: (tierId: Int, playerCount: Int) -> Unit,
    onOpenWallet: () -> Unit,
    onTabSelect: (BottomNavTab) -> Unit,
    onBack: () -> Unit
) {
    val balance = uiState.currentUser?.coinsValue ?: 0.0
    val selectedPlayers = uiState.selectedPlayerCount.coerceIn(2, 4)
    val tiers = uiState.tiers.filter { it.hasValidCommission }
    var selectedTierId by remember(tiers) {
        mutableIntStateOf(
            uiState.selectedTierId?.takeIf { id -> tiers.any { it.id == id } }
                ?: tiers.firstOrNull()?.id
                ?: -1
        )
    }
    val selectedTier = tiers.firstOrNull { it.id == selectedTierId } ?: tiers.firstOrNull()

    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                LudoTopBar(
                    title = "Play Live Ludo",
                    onBack = onBack,
                    actions = {
                        IconButton(onClick = onRefreshTiers, enabled = !uiState.isTiersLoading) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh tiers", tint = CyanAccent)
                        }
                        ConnectionChip(socketStatus)
                    }
                )
            },
            bottomBar = {
                LudoBottomNavBar(
                    selectedTab = BottomNavTab.GAMES,
                    onTabSelect = onTabSelect
                )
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
                        SocketStatusBanner(
                            status = socketStatus,
                            errorMessage = socketError,
                            onReconnect = onReconnectSocket
                        )
                    }

                    // Balance Header Card
                    item {
                        NeonCard(
                            glowColors = listOf(GoldPrimary, CyanAccent),
                            containerBrush = Brush.horizontalGradient(listOf(Color(0xFF332607), NavySurfaceElevated)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth().padding(16.dp)
                            ) {
                                Column {
                                    Text("Available Balance", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                                    Text(
                                        text = AppMessages.formatTaka(balance),
                                        fontFamily = DisplayFontFamily,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GoldPrimary
                                    )
                                }
                                GlossyPillButton(
                                    text = "Add Funds",
                                    style = GlossyStyle.BLUE,
                                    height = 42.dp,
                                    onClick = onOpenWallet
                                )
                            }
                        }
                    }

                    // 2P / 3P / 4P Player Count Selector
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Select Match Size",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            PlayerCountSelectorRow(
                                selectedCount = selectedPlayers,
                                onSelectCount = onSelectPlayerCount
                            )
                        }
                    }

                    item {
                        Text(
                            text = "Select Entry Fee Tier",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }

                    when {
                        uiState.isTiersLoading && tiers.isEmpty() -> {
                            item {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxWidth().padding(32.dp)
                                ) {
                                    CircularProgressIndicator(color = GoldPrimary)
                                }
                            }
                        }
                        !uiState.tiersError.isNullOrBlank() && tiers.isEmpty() -> {
                            item {
                                EmptyOrErrorCard(
                                    icon = Icons.Filled.Casino,
                                    title = "Tiers Unavailable",
                                    description = uiState.tiersError,
                                    actionLabel = "Retry",
                                    onAction = onRefreshTiers
                                )
                            }
                        }
                        tiers.isEmpty() -> {
                            item {
                                EmptyOrErrorCard(
                                    icon = Icons.Filled.Casino,
                                    title = "No Active Tiers",
                                    description = "All live matches require an entry fee with active admin commission.",
                                    actionLabel = "Refresh",
                                    onAction = onRefreshTiers
                                )
                            }
                        }
                        else -> {
                            items(tiers.size, key = { idx -> tiers[idx].id }) { idx ->
                                val tier = tiers[idx]
                                val affordable = balance >= tier.feeValue
                                val isSelected = selectedTier?.id == tier.id
                                TierSelectCard(
                                    tier = tier,
                                    playerCount = selectedPlayers,
                                    affordable = affordable,
                                    selected = isSelected,
                                    onClick = { selectedTierId = tier.id },
                                    modifier = Modifier.fillMaxWidth().testTag("games_tier_${tier.id}")
                                )
                            }
                        }
                    }

                    if (!uiState.matchmakingError.isNullOrBlank()) {
                        item { InlineErrorBanner(message = uiState.matchmakingError) }
                    }

                    if (selectedTier != null) {
                        val affordable = balance >= selectedTier.feeValue
                        item {
                            GlossyPillButton(
                                text = when {
                                    uiState.isMatchmakingActionLoading -> "Entering Queue…"
                                    !affordable -> "Insufficient Balance (Need ${AppMessages.formatTaka(selectedTier.feeValue)})"
                                    else -> "Find ${selectedPlayers}P Match • ${AppMessages.formatTaka(selectedTier.feeValue)}"
                                },
                                icon = Icons.Filled.PlayArrow,
                                style = if (affordable) GlossyStyle.GREEN else GlossyStyle.RED,
                                enabled = !uiState.isMatchmakingActionLoading && affordable,
                                isLoading = uiState.isMatchmakingActionLoading,
                                onClick = { onFindMatch(selectedTier.id, selectedPlayers) },
                                modifier = Modifier.fillMaxWidth().testTag("find_match_button")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TierSelectCard(
    tier: TierDto,
    playerCount: Int,
    affordable: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val commPer = tier.effectiveCommissionPerPlayer()
    val estPrize = tier.estimatedPrizePool(playerCount)
    val commLabel = if (tier.commissionPercent > 0.0) {
        "${AppMessages.formatAmount(tier.commissionPercent)}% (${AppMessages.formatTaka(commPer)}/p)"
    } else {
        "${AppMessages.formatTaka(commPer)}/player"
    }

    NeonCard(
        glowColors = when {
            selected -> listOf(GoldPrimary, GoldAmber)
            affordable -> listOf(CyanAccent.copy(alpha = 0.6f), VioletAccent.copy(alpha = 0.5f))
            else -> listOf(NavyBorder, NavyBorder)
        },
        containerBrush = if (selected) Brush.verticalGradient(listOf(Color(0xFF422E06), NavySurface))
        else Brush.verticalGradient(listOf(NavySurfaceElevated, NavySurface)),
        cornerRadius = 18.dp,
        onClick = onClick,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (affordable) GoldPrimary.copy(alpha = 0.16f) else NavyMidnight)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MonetizationOn,
                        contentDescription = null,
                        tint = if (affordable) GoldPrimary else TextMuted,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = tier.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    Text(
                        text = "Winner Prize (${playerCount}P): ${AppMessages.formatTaka(estPrize)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Admin fee: $commLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = AppMessages.formatTaka(tier.feeValue),
                    fontFamily = DisplayFontFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (affordable) GoldPrimary else TextMuted
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Selected",
                        tint = EmeraldAccent,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Text(
                        text = if (affordable) "Ready" else "Low Balance",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (affordable) EmeraldAccent else MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
fun MatchmakingScreen(
    tierId: Int,
    playerCount: Int = 2,
    uiState: AppUiState,
    matchmakingState: MatchmakingState,
    gameState: GameState?,
    socketStatus: SocketConnectionStatus,
    socketError: String?,
    onReconnectSocket: () -> Unit,
    onRetryMatchmaking: (Int, Int) -> Unit,
    onCancelMatchmaking: () -> Unit,
    onNavigateToGame: (String) -> Unit
) {
    BackHandler {
        onCancelMatchmaking()
    }

    LaunchedEffect(gameState?.isPlaying) {
        if (gameState != null && gameState.isPlaying) {
            onNavigateToGame(gameState.code)
        }
    }

    val tier = uiState.tiers.firstOrNull { it.id == tierId }
    val displayTierName = matchmakingState.tierName.ifBlank { tier?.name ?: "Matchmaking" }
    val displayFee = if (matchmakingState.tierId != null) matchmakingState.entryFeeValue else (tier?.feeValue ?: 0.0)
    val myBalance = uiState.currentUser?.coinsValue ?: 0.0
    val myName = uiState.currentUser?.username ?: "You"
    val targetCount = playerCount.coerceIn(2, 4)

    val pulse = rememberInfiniteTransition(label = "mm_pulse")
    val spinAngle by pulse.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "mm_spin"
    )
    val emptyAlpha by pulse.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "mm_slot_alpha"
    )

    val shownError = matchmakingState.error ?: uiState.matchmakingError
    val matchedPlayers = remember(matchmakingState.matchedPlayers, myName) {
        if (matchmakingState.matchedPlayers.isNotEmpty()) matchmakingState.matchedPlayers
        else if (matchmakingState.isSearching) listOf(myName)
        else emptyList()
    }
    val requiredCount = (if (matchmakingState.tierId != null) matchmakingState.requiredPlayers else targetCount).coerceIn(2, 4)

    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                LudoTopBar(
                    title = "Finding ${requiredCount}P Match",
                    onBack = onCancelMatchmaking,
                    actions = { ConnectionChip(socketStatus) }
                )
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
                        SocketStatusBanner(
                            status = socketStatus,
                            errorMessage = socketError,
                            onReconnect = onReconnectSocket
                        )
                    }

                    // Tier & Balance Card
                    item {
                        NeonCard(
                            glowColors = listOf(GoldPrimary, CyanAccent),
                            containerBrush = Brush.horizontalGradient(listOf(Color(0xFF332607), NavySurfaceElevated)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth().padding(16.dp)
                            ) {
                                Column {
                                    Text("$displayTierName • ${requiredCount} Players", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                                    Text(
                                        text = "${AppMessages.formatTaka(displayFee)} Entry",
                                        fontFamily = DisplayFontFamily,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GoldPrimary
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Your Balance", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                                    Text(
                                        text = AppMessages.formatTaka(myBalance),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldAccent
                                    )
                                }
                            }
                        }
                    }

                    // Radar / Dice Searching Card
                    item {
                        NeonCard(
                            glowColors = listOf(CyanAccent, VioletAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth().padding(20.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(CircleShape)
                                        .background(ElectricBlueDeep.copy(alpha = 0.5f))
                                        .border(2.dp, CyanAccent, CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Casino,
                                        contentDescription = "Searching for opponents",
                                        tint = GoldPrimary,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .then(
                                                if (!uiState.reducedMotion && shownError == null) {
                                                    Modifier.rotate(spinAngle)
                                                } else {
                                                    Modifier
                                                }
                                            )
                                    )
                                }

                                Text(
                                    text = if (shownError == null) "Searching for Opponents…" else "Matchmaking Paused",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (shownError == null) matchmakingState.statusMessage else shownError,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (shownError == null) CyanAccent else MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // Live Player Slots (Strictly server-provided, never fake opponents)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (rowStart in 0 until requiredCount step 2) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    for (seat in rowStart until minOf(rowStart + 2, requiredCount)) {
                                        val playerName = matchedPlayers.getOrNull(seat)
                                        QueueSlotCard(
                                            seat = seat,
                                            playerName = playerName,
                                            alpha = if (playerName != null || uiState.reducedMotion) 1f else emptyAlpha,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!shownError.isNullOrBlank()) {
                        item { InlineErrorBanner(message = shownError) }
                    }

                    if (matchmakingState.unsupportedOnServer) {
                        item {
                            ServerCapabilityNoticeCard(
                                title = "Matchmaking Queue",
                                description = "Unable to confirm queue status with the game server right now. Check your connection and tap Retry."
                            )
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (shownError != null) {
                                GlossyPillButton(
                                    text = "Retry Matchmaking",
                                    icon = Icons.Filled.Refresh,
                                    style = GlossyStyle.GREEN,
                                    enabled = !uiState.isMatchmakingActionLoading,
                                    isLoading = uiState.isMatchmakingActionLoading,
                                    onClick = { onRetryMatchmaking(tierId, requiredCount) },
                                    modifier = Modifier.fillMaxWidth().testTag("retry_matchmaking_button")
                                )
                            }

                            GlossyPillButton(
                                text = "Cancel & Refund",
                                icon = Icons.Filled.Close,
                                style = GlossyStyle.RED,
                                onClick = onCancelMatchmaking,
                                modifier = Modifier.fillMaxWidth().testTag("cancel_matchmaking_button")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueSlotCard(
    seat: Int,
    playerName: String?,
    alpha: Float,
    modifier: Modifier = Modifier
) {
    val sColor = seatColor(seat)
    val seatName = AppMessages.seatColorName(seat)
    val ready = !playerName.isNullOrBlank()

    NeonCard(
        glowColors = if (ready) listOf(sColor, CyanAccent) else listOf(NavyBorder, NavyBorder),
        cornerRadius = 18.dp,
        modifier = modifier.alpha(alpha)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(14.dp)
        ) {
            if (ready) {
                Image(
                    painter = painterResource(id = R.drawable.img_avatar_player_1797049809103),
                    contentDescription = playerName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .border(2.dp, sColor, CircleShape)
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(sColor.copy(alpha = 0.16f))
                        .border(1.5.dp, sColor.copy(alpha = 0.5f), CircleShape)
                ) {
                    Text(seatName.take(1), color = sColor, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                text = playerName ?: "Searching…",
                style = MaterialTheme.typography.labelLarge,
                color = if (ready) TextPrimary else TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (ready) "Ready • $seatName" else "$seatName Seat",
                style = MaterialTheme.typography.bodySmall,
                color = if (ready) EmeraldAccent else TextMuted
            )
        }
    }
}

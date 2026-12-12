package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppMessages
import com.example.data.model.ReferralLevelInfo
import com.example.ui.AppUiState
import com.example.ui.components.CosmicBackground
import com.example.ui.components.EmptyOrErrorCard
import com.example.ui.components.GlossyPillButton
import com.example.ui.components.GlossyStyle
import com.example.ui.components.InlineErrorBanner
import com.example.ui.components.LudoTopBar
import com.example.ui.components.NeonCard
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.GoldContainer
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
fun InviteScreen(
    uiState: AppUiState,
    onRefresh: () -> Unit,
    onBack: () -> Unit
) {
    LaunchedEffect(Unit) {
        onRefresh()
    }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var copiedCode by remember { mutableStateOf(false) }

    val ref = uiState.referralOverview
    val overview = uiState.walletOverview
    val referralCode = ref?.referralCode
        ?: uiState.currentUser?.referralCode
        ?: overview?.referralCode
        ?: "—"
    val referralMode = (ref?.referralMode ?: overview?.referralMode ?: "single").lowercase()
    val isMultiLevel = referralMode == "multi"
    val bonusType = (ref?.referralBonusType ?: overview?.referralBonusType ?: "fixed").lowercase()
    val referralOn = (ref?.referralOn ?: overview?.referralOn ?: "first_deposit").lowercase()
    val signupBonus = ref?.signupBonus ?: overview?.signupBonus ?: 0.0
    val levels = remember(ref, overview) {
        val src = ref?.levels?.takeIf { it.isNotEmpty() }
            ?: overview?.referralLevels?.takeIf { it.isNotEmpty() }
            ?: listOf(ReferralLevelInfo(level = 1, bonus = ref?.referralBonus ?: overview?.referralBonus ?: 0.0))
        src.sortedBy { it.level }
    }
    val directCount = ref?.directCount ?: overview?.referralCount ?: 0
    val teamCount = ref?.teamCount ?: directCount
    val totalEarned = ref?.totalEarned ?: overview?.referralTotalEarned ?: 0.0
    val shareMessage = ref?.inviteMessage?.takeIf { it.isNotBlank() }
        ?: "Join Ludo Arena with my referral code $referralCode and play live Ludo!"

    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                LudoTopBar(
                    title = "Invite & Earn",
                    onBack = onBack,
                    actions = {
                        IconButton(onClick = onRefresh, enabled = !uiState.isReferralLoading) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh referral stats", tint = CyanAccent)
                        }
                    }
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
                    modifier = Modifier.widthIn(max = 600.dp).fillMaxSize()
                ) {
                    if (!uiState.referralError.isNullOrBlank()) {
                        item {
                            InlineErrorBanner(message = uiState.referralError)
                        }
                    }

                    // Hero Banner with Mode & Signup Bonus Pills
                    item {
                        NeonCard(
                            glowColors = listOf(GoldPrimary, VioletAccent),
                            containerBrush = Brush.linearGradient(
                                listOf(VioletDeep.copy(alpha = 0.9f), NavySurfaceElevated)
                            ),
                            cornerRadius = 22.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth().padding(18.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(CircleShape)
                                                .background(GoldContainer)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.GroupAdd,
                                                contentDescription = null,
                                                tint = GoldPrimary,
                                                modifier = Modifier.size(26.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = "Refer Friends, Earn Real Rewards",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = if (referralOn == "signup") {
                                                    "Instant commission credited when friends register."
                                                } else {
                                                    "Commission credited on invited friend's 1st approved deposit."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                        }
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Surface(
                                        color = if (isMultiLevel) EmeraldContainer else GoldContainer,
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isMultiLevel) EmeraldAccent else GoldPrimary
                                        )
                                    ) {
                                        Text(
                                            text = if (isMultiLevel) "Multi-Level (${levels.size} Levels)" else "Single Level",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isMultiLevel) EmeraldAccent else GoldPrimary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                    if (signupBonus > 0.0) {
                                        Surface(
                                            color = CyanAccent.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.55f))
                                        ) {
                                            Text(
                                                text = "Signup Bonus: ${AppMessages.formatTaka(signupBonus)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = CyanAccent,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Referral Code Card + Copy / Share
                    item {
                        NeonCard(
                            glowColors = listOf(GoldPrimary.copy(alpha = 0.85f), CyanAccent.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth().padding(16.dp)
                            ) {
                                Text(
                                    text = "Your Referral Code",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextSecondary
                                )
                                Surface(
                                    color = NavyMidnight,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.5.dp, GoldPrimary.copy(alpha = 0.65f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        Text(
                                            text = referralCode,
                                            fontFamily = DisplayFontFamily,
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = GoldPrimary,
                                            modifier = Modifier.testTag("invite_referral_code")
                                        )
                                        IconButton(
                                            onClick = {
                                                if (referralCode != "—") {
                                                    clipboard.setText(AnnotatedString(referralCode))
                                                    copiedCode = true
                                                }
                                            },
                                            modifier = Modifier.testTag("invite_copy_button")
                                        ) {
                                            Icon(
                                                imageVector = if (copiedCode) Icons.Filled.CheckCircle else Icons.Filled.ContentCopy,
                                                contentDescription = "Copy referral code",
                                                tint = if (copiedCode) EmeraldAccent else CyanAccent
                                            )
                                        }
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    GlossyPillButton(
                                        text = if (copiedCode) "Copied!" else "Copy Code",
                                        icon = if (copiedCode) Icons.Filled.CheckCircle else Icons.Filled.ContentCopy,
                                        style = GlossyStyle.BLUE,
                                        onClick = {
                                            if (referralCode != "—") {
                                                clipboard.setText(AnnotatedString(referralCode))
                                                copiedCode = true
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    GlossyPillButton(
                                        text = "Share Invite",
                                        icon = Icons.Filled.Share,
                                        style = GlossyStyle.GREEN,
                                        onClick = {
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, shareMessage)
                                            }
                                            context.startActivity(Intent.createChooser(intent, "Invite Friends to Ludo Arena"))
                                        },
                                        modifier = Modifier.weight(1f).testTag("invite_share_button")
                                    )
                                }
                            }
                        }
                    }

                    // Summary Metrics
                    item {
                        NeonCard(
                            glowColors = listOf(CyanAccent.copy(alpha = 0.65f), ElectricBlue.copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp)
                            ) {
                                InviteMetricColumn(label = "Direct", value = "$directCount")
                                InviteMetricColumn(label = "Total Team", value = "$teamCount", valueColor = CyanAccent)
                                InviteMetricColumn(
                                    label = "Total Earned",
                                    value = AppMessages.formatTaka(totalEarned),
                                    valueColor = GoldPrimary
                                )
                            }
                        }
                    }

                    // Commission Tiers Breakdown
                    item {
                        NeonCard(
                            glowColors = listOf(EmeraldAccent.copy(alpha = 0.55f), NavyBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth().padding(16.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Filled.CardGiftcard, contentDescription = null, tint = EmeraldAccent)
                                    Text(
                                        text = if (isMultiLevel) "Multi-Level Commission Structure" else "Referral Commission",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                }
                                levels.forEachIndexed { idx, lvl ->
                                    if (idx > 0) {
                                        HorizontalDivider(color = NavyBorder.copy(alpha = 0.5f))
                                    }
                                    val rewardLabel = if (bonusType == "percent" && referralOn != "signup") {
                                        "${AppMessages.formatAmount(lvl.bonus)}%"
                                    } else {
                                        AppMessages.formatTaka(lvl.bonus)
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column {
                                            Text(
                                                text = "Level ${lvl.level}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = "${lvl.count} members in level",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                        }
                                        Surface(
                                            color = GoldContainer,
                                            shape = RoundedCornerShape(50),
                                            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.5f))
                                        ) {
                                            Text(
                                                text = rewardLabel,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = GoldPrimary,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Loading Indicator
                    if (uiState.isReferralLoading && ref == null) {
                        item {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxWidth().padding(24.dp)
                            ) {
                                CircularProgressIndicator(color = GoldPrimary)
                            }
                        }
                    }

                    // Commission Earnings Ledger
                    val commissions = ref?.recentCommissions.orEmpty()
                    item {
                        Text(
                            text = "Commission Earnings",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    if (commissions.isEmpty()) {
                        item {
                            EmptyOrErrorCard(
                                icon = Icons.Filled.MonetizationOn,
                                title = "No Commissions Yet",
                                description = "Share your referral code with friends to start earning level commissions."
                            )
                        }
                    } else {
                        items(commissions, key = { "rc_${it.id}" }) { item ->
                            NeonCard(
                                glowColors = listOf(GoldPrimary.copy(alpha = 0.45f), NavyBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth().padding(14.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Level ${item.level} • ${item.fromUsername}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (item.source == "signup") "Signup commission" else "First deposit commission",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                        if (!item.createdAt.isNullOrBlank()) {
                                            Text(
                                                text = item.createdAt,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted
                                            )
                                        }
                                    }
                                    Text(
                                        text = "+${AppMessages.formatTaka(item.amount)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldAccent
                                    )
                                }
                            }
                        }
                    }

                    // Direct Invited Friends
                    val friends = ref?.recentReferrals.orEmpty()
                    item {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Invited Friends (${friends.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    if (friends.isEmpty()) {
                        item {
                            EmptyOrErrorCard(
                                icon = Icons.Filled.GroupAdd,
                                title = "No Invited Friends Yet",
                                description = "Players who sign up using $referralCode will appear here."
                            )
                        }
                    } else {
                        items(friends, key = { "fr_${it.id}" }) { friend ->
                            NeonCard(
                                glowColors = listOf(CyanAccent.copy(alpha = 0.4f), NavyBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth().padding(14.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = friend.username,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                        if (!friend.createdAt.isNullOrBlank()) {
                                            Text(
                                                text = friend.createdAt,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted
                                            )
                                        }
                                    }
                                    Surface(
                                        color = (if (friend.firstDepositPaid) EmeraldAccent else WarningAmber).copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(
                                            1.dp,
                                            (if (friend.firstDepositPaid) EmeraldAccent else WarningAmber).copy(alpha = 0.5f)
                                        )
                                    ) {
                                        Text(
                                            text = if (friend.firstDepositPaid) "Qualified" else "Joined",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (friend.firstDepositPaid) EmeraldAccent else WarningAmber,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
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

@Composable
private fun InviteMetricColumn(
    label: String,
    value: String,
    valueColor: Color = TextPrimary
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Text(
            text = value,
            fontFamily = DisplayFontFamily,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

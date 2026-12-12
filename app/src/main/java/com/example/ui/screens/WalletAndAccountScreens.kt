package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Wallet
import coil.compose.AsyncImage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppMessages
import com.example.data.model.ServerNotificationDto
import com.example.data.model.SocketConnectionStatus
import com.example.data.model.WalletMethodInfo
import com.example.data.model.WalletOverview
import com.example.data.model.WalletTransactionDto
import com.example.ui.AppUiState
import com.example.ui.components.BottomNavTab
import com.example.ui.components.CosmicBackground
import com.example.ui.components.EmptyOrErrorCard
import com.example.ui.components.GlossyPillButton
import com.example.ui.components.GlossyStyle
import com.example.ui.components.InlineErrorBanner
import com.example.ui.components.LudoBottomNavBar
import com.example.ui.components.LudoTopBar
import com.example.ui.components.NeonCard
import com.example.ui.components.ServerCapabilityNoticeCard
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
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun WalletScreen(
    uiState: AppUiState,
    onLoadWallet: () -> Unit,
    onLoadTransactions: () -> Unit,
    onRefreshBalance: () -> Unit,
    onSubmitDeposit: (amount: String, method: String, senderNumber: String, trxId: String) -> Unit,
    onSubmitWithdraw: (amount: String, method: String, number: String) -> Unit,
    onDepositClick: () -> Unit,
    onWithdrawClick: () -> Unit,
    onTransactionsClick: () -> Unit,
    onClearWalletMessages: () -> Unit,
    onTabSelect: (BottomNavTab) -> Unit,
    onBack: () -> Unit
) {
    LaunchedEffect(Unit) {
        onLoadWallet()
        onLoadTransactions()
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Deposit, 1 = Withdraw
    val overview = uiState.walletOverview
    val depositMethods = remember(overview) {
        if (overview == null) listOf("bKash", "Nagad", "Rocket")
        else overview.methods.filter { it.enabled }.map { it.name }
    }
    val availableMethods = remember(overview, selectedTab, depositMethods) {
        if (selectedTab == 1) {
            if (overview == null) listOf("bKash", "Nagad", "Rocket")
            else overview.withdrawMethods
        } else {
            depositMethods
        }
    }

    var selectedMethod by remember { mutableStateOf(availableMethods.firstOrNull().orEmpty()) }
    LaunchedEffect(availableMethods) {
        if (selectedMethod !in availableMethods) {
            selectedMethod = availableMethods.firstOrNull().orEmpty()
        }
    }

    var amountInput by remember { mutableStateOf("100") }
    var senderOrAccountNumber by remember { mutableStateOf("") }
    var trxIdInput by remember { mutableStateOf("") }

    LaunchedEffect(uiState.walletSubmitSuccessTick) {
        if (uiState.walletSubmitSuccessTick > 0) {
            trxIdInput = ""
        }
    }

    val selectedMethodInfo = remember(overview, selectedTab, selectedMethod) {
        if (selectedTab == 1) {
            overview?.withdrawMethodItems?.firstOrNull { it.name.equals(selectedMethod, ignoreCase = true) }
                ?: overview?.methods?.firstOrNull { it.name.equals(selectedMethod, ignoreCase = true) }
        } else {
            overview?.methods?.firstOrNull { it.name.equals(selectedMethod, ignoreCase = true) }
        }
    }

    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                LudoTopBar(
                    title = "My Wallet",
                    onBack = onBack,
                    actions = {
                        IconButton(
                            onClick = {
                                onLoadWallet()
                                onLoadTransactions()
                                onRefreshBalance()
                            },
                            enabled = !uiState.isRefreshingProfile && !uiState.isWalletOverviewLoading
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh balance", tint = CyanAccent)
                        }
                    }
                )
            },
            bottomBar = {
                LudoBottomNavBar(selectedTab = BottomNavTab.WALLET, onTabSelect = onTabSelect)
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
                    // Gold Balance Card
                    item {
                        NeonCard(
                            glowColors = listOf(GoldPrimary, GoldAmber),
                            containerBrush = Brush.linearGradient(listOf(Color(0xFF332607), NavySurface)),
                            cornerRadius = 22.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxWidth().padding(20.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(CircleShape)
                                        .background(Brush.verticalGradient(listOf(GoldPrimary, GoldAmber)))
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MonetizationOn,
                                        contentDescription = null,
                                        tint = NavyMidnight,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = AppMessages.formatTaka(overview?.balanceValue ?: uiState.currentUser?.coinsValue ?: 0.0),
                                        fontFamily = DisplayFontFamily,
                                        fontSize = 30.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = GoldPrimary
                                    )
                                    Text(
                                        text = "Available Balance",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    // Segmented Deposit | Withdraw Toggle
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(NavySurface)
                                .border(1.dp, NavyBorder, RoundedCornerShape(16.dp))
                                .padding(4.dp)
                        ) {
                            WalletSegmentButton(
                                label = "Deposit",
                                selected = selectedTab == 0,
                                onClick = {
                                    selectedTab = 0
                                    onClearWalletMessages()
                                },
                                modifier = Modifier.weight(1f).testTag("wallet_deposit_row")
                            )
                            WalletSegmentButton(
                                label = "Withdraw",
                                selected = selectedTab == 1,
                                onClick = {
                                    selectedTab = 1
                                    onClearWalletMessages()
                                },
                                modifier = Modifier.weight(1f).testTag("wallet_withdraw_row")
                            )
                        }
                    }

                    // Payment Form Card
                    item {
                        NeonCard(
                            glowColors = listOf(CyanAccent.copy(alpha = 0.6f), ElectricBlue.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                if (!uiState.walletError.isNullOrBlank()) {
                                    InlineErrorBanner(message = uiState.walletError)
                                }
                                if (!uiState.walletActionMessage.isNullOrBlank()) {
                                    WalletSuccessBanner(message = uiState.walletActionMessage)
                                }

                                Text(
                                    text = if (selectedTab == 0) "Deposit Method:" else "Withdrawal Method:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary
                                )
                                if (availableMethods.isEmpty()) {
                                    InlineErrorBanner(
                                        message = "No ${if (selectedTab == 0) "deposit" else "withdrawal"} payment methods are configured by the server right now."
                                    )
                                } else {
                                    PaymentMethodSelectorRow(
                                        methods = availableMethods,
                                        selectedMethod = selectedMethod,
                                        isWithdraw = selectedTab == 1,
                                        overview = overview,
                                        onSelect = { selectedMethod = it }
                                    )
                                }

                                // Server-configured payment instructions & account number (for deposits & withdraws)
                                val methodAccount = selectedMethodInfo?.accountNumber
                                val methodInstructions = selectedMethodInfo?.instructions ?: overview?.instructions
                                val restrictionNote = if (selectedTab == 1) overview?.withdrawRestriction else null
                                if ((selectedTab == 0 && (!methodAccount.isNullOrBlank() || !methodInstructions.isNullOrBlank())) ||
                                    (selectedTab == 1 && !selectedMethodInfo?.instructions.isNullOrBlank())
                                ) {
                                    Surface(
                                        color = NavyMidnight,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.padding(12.dp)
                                        ) {
                                            val instrUrl = selectedMethodInfo?.imageUrl
                                            var instrImgError by remember(instrUrl) { mutableStateOf(false) }
                                            if (!instrUrl.isNullOrBlank() && !instrImgError) {
                                                AsyncImage(
                                                    model = instrUrl,
                                                    contentDescription = "$selectedMethod logo",
                                                    contentScale = ContentScale.Crop,
                                                    onError = { instrImgError = true },
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Color.White)
                                                )
                                            }
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                if (selectedTab == 0 && !methodAccount.isNullOrBlank()) {
                                                    Text(
                                                        text = "$selectedMethod Send Money Number: $methodAccount",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = GoldPrimary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                if (!methodInstructions.isNullOrBlank()) {
                                                    Text(
                                                        text = methodInstructions,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = TextSecondary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (!restrictionNote.isNullOrBlank()) {
                                    Text(
                                        text = restrictionNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WarningAmber
                                    )
                                }

                                val minLimit = if (selectedTab == 0) {
                                    selectedMethodInfo?.minDeposit ?: overview?.minDeposit
                                } else {
                                    selectedMethodInfo?.minWithdraw ?: overview?.minWithdraw
                                }
                                val maxLimit = if (selectedTab == 0) {
                                    selectedMethodInfo?.maxDeposit ?: overview?.maxDeposit
                                } else {
                                    selectedMethodInfo?.maxWithdraw ?: overview?.maxWithdraw
                                }
                                if (minLimit != null || maxLimit != null) {
                                    Text(
                                        text = buildString {
                                            append("Limits: ")
                                            if (minLimit != null) append("Min ${AppMessages.formatTaka(minLimit)}")
                                            if (minLimit != null && maxLimit != null) append(" • ")
                                            if (maxLimit != null) append("Max ${AppMessages.formatTaka(maxLimit)}")
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = CyanAccent
                                    )
                                }

                                Text("Amount", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    listOf("50", "100", "200").forEach { preset ->
                                        val active = amountInput == preset
                                        Surface(
                                            onClick = { amountInput = preset },
                                            color = if (active) GoldContainer else NavyMidnight,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, if (active) GoldPrimary else NavyBorder),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = "৳$preset",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (active) GoldPrimary else TextPrimary,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(vertical = 8.dp)
                                            )
                                        }
                                    }
                                }

                                OutlinedTextField(
                                    value = amountInput,
                                    onValueChange = { input ->
                                        var seenDot = false
                                        amountInput = input.filter { ch ->
                                            when {
                                                ch.isDigit() -> true
                                                ch == '.' && !seenDot -> {
                                                    seenDot = true
                                                    true
                                                }
                                                else -> false
                                            }
                                        }
                                        onClearWalletMessages()
                                    },
                                    label = { Text("Amount (৳)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    enabled = !uiState.isWalletSubmitting,
                                    colors = ludoFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                OutlinedTextField(
                                    value = senderOrAccountNumber,
                                    onValueChange = {
                                        senderOrAccountNumber = it
                                        onClearWalletMessages()
                                    },
                                    label = {
                                        Text(
                                            if (selectedTab == 0) "Sender ${selectedMethod.ifBlank { "Wallet" }} Number"
                                            else "${selectedMethod.ifBlank { "Wallet" }} Account Number"
                                        )
                                    },
                                    placeholder = { Text("01XXXXXXXXX") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    enabled = !uiState.isWalletSubmitting,
                                    colors = ludoFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (selectedTab == 0) {
                                    OutlinedTextField(
                                        value = trxIdInput,
                                        onValueChange = {
                                            trxIdInput = it.filter { ch -> ch.isLetterOrDigit() }.uppercase().take(20)
                                            onClearWalletMessages()
                                        },
                                        label = { Text("Transaction ID (TrxID)") },
                                        placeholder = { Text("e.g. 9K8A7B6C5D") },
                                        singleLine = true,
                                        enabled = !uiState.isWalletSubmitting,
                                        colors = ludoFieldColors(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                val canSubmitForm = !uiState.isWalletSubmitting &&
                                    availableMethods.isNotEmpty() &&
                                    (selectedTab == 0 || overview?.canWithdraw != false)

                                GlossyPillButton(
                                    text = if (uiState.isWalletSubmitting) "Submitting…"
                                    else if (selectedTab == 0) "Submit Deposit"
                                    else "Request Withdrawal",
                                    style = if (selectedTab == 0) GlossyStyle.GREEN else GlossyStyle.BLUE,
                                    enabled = canSubmitForm,
                                    isLoading = uiState.isWalletSubmitting,
                                    onClick = {
                                        if (selectedTab == 0) {
                                            onSubmitDeposit(amountInput, selectedMethod, senderOrAccountNumber, trxIdInput)
                                        } else {
                                            onSubmitWithdraw(amountInput, selectedMethod, senderOrAccountNumber)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("wallet_submit_button")
                                )

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    TextButton(
                                        onClick = if (selectedTab == 0) onDepositClick else onWithdrawClick,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = if (selectedTab == 0) "Deposit Form" else "Withdraw Form",
                                            color = CyanAccent,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = onTransactionsClick,
                                        modifier = Modifier.weight(1f).testTag("wallet_transactions_row")
                                    ) {
                                        Text(
                                            text = "History",
                                            color = GoldPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Recent Wallet History",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "View All",
                                style = MaterialTheme.typography.labelLarge,
                                color = GoldPrimary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onTransactionsClick)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        val recentHistory = uiState.walletTransactions.take(5)
                        when {
                            uiState.isWalletLoading && recentHistory.isEmpty() -> {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxWidth().padding(20.dp)
                                ) {
                                    CircularProgressIndicator(color = GoldPrimary, modifier = Modifier.size(28.dp))
                                }
                            }
                            recentHistory.isEmpty() -> {
                                NeonCard(
                                    glowColors = listOf(NavyBorder, NavyBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "No deposits or withdrawals yet. Newly submitted requests appear here immediately as Pending.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                            else -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    recentHistory.forEach { tx ->
                                        TransactionRowCard(tx)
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

private fun methodVisuals(name: String): Pair<ImageVector, Color> = when {
    name.contains("bkash", ignoreCase = true) -> Icons.Filled.PhoneAndroid to Color(0xFFE2136E)
    name.contains("nagad", ignoreCase = true) -> Icons.Filled.Wallet to Color(0xFFF97316)
    name.contains("rocket", ignoreCase = true) -> Icons.Filled.Phone to Color(0xFF8B5CF6)
    else -> Icons.Filled.AccountBalance to ElectricBlue
}

@Composable
private fun WalletSuccessBanner(message: String) {
    Surface(
        color = EmeraldContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldAccent)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        }
    }
}

@Composable
private fun WalletSegmentButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) Brush.verticalGradient(listOf(GoldPrimary, GoldAmber))
                else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (selected) NavyMidnight else TextSecondary
        )
    }
}

@Composable
private fun PaymentMethodSelectorRow(
    methods: List<String>,
    selectedMethod: String,
    isWithdraw: Boolean,
    overview: WalletOverview?,
    onSelect: (String) -> Unit
) {
    fun resolveMeta(name: String): WalletMethodInfo? = if (isWithdraw) {
        overview?.withdrawMethodItems?.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: overview?.methods?.firstOrNull { it.name.equals(name, ignoreCase = true) }
    } else {
        overview?.methods?.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }

    if (methods.size <= 4) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            methods.forEach { m ->
                val (icon, tint) = methodVisuals(m)
                val methodMeta = resolveMeta(m)
                PaymentMethodChip(
                    name = m,
                    imageUrl = methodMeta?.imageUrl,
                    icon = icon,
                    tint = tint,
                    selected = selectedMethod == m,
                    onClick = { onSelect(m) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    } else {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(methods) { m ->
                val (icon, tint) = methodVisuals(m)
                val methodMeta = resolveMeta(m)
                PaymentMethodChip(
                    name = m,
                    imageUrl = methodMeta?.imageUrl,
                    icon = icon,
                    tint = tint,
                    selected = selectedMethod == m,
                    onClick = { onSelect(m) },
                    modifier = Modifier.width(96.dp)
                )
            }
        }
    }
}

@Composable
private fun PaymentMethodChip(
    name: String,
    imageUrl: String? = null,
    icon: ImageVector,
    tint: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var imgLoadFailed by remember(imageUrl) { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(if (selected) 2.5.dp else 1.dp, if (selected) GoldPrimary else NavyBorder),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
        ) {
            if (!imageUrl.isNullOrBlank() && !imgLoadFailed) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = "$name logo",
                    contentScale = ContentScale.Fit,
                    onError = { imgLoadFailed = true },
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
            } else {
                Icon(icon, contentDescription = name, tint = tint, modifier = Modifier.size(24.dp))
            }
            Text(
                text = name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = NavyMidnight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun DepositScreen(
    uiState: AppUiState,
    onLoadWallet: () -> Unit,
    onSubmitDeposit: (amount: String, method: String, senderNumber: String, trxId: String) -> Unit,
    onClearMessages: () -> Unit,
    onBack: () -> Unit
) {
    DepositOrWithdrawScreen(
        initialMode = 0,
        uiState = uiState,
        onLoadWallet = onLoadWallet,
        onSubmitDeposit = onSubmitDeposit,
        onSubmitWithdraw = { _, _, _ -> },
        onClearMessages = onClearMessages,
        onBack = onBack
    )
}

@Composable
fun WithdrawScreen(
    uiState: AppUiState,
    onLoadWallet: () -> Unit,
    onSubmitWithdraw: (amount: String, method: String, number: String) -> Unit,
    onClearMessages: () -> Unit,
    onBack: () -> Unit
) {
    DepositOrWithdrawScreen(
        initialMode = 1,
        uiState = uiState,
        onLoadWallet = onLoadWallet,
        onSubmitDeposit = { _, _, _, _ -> },
        onSubmitWithdraw = onSubmitWithdraw,
        onClearMessages = onClearMessages,
        onBack = onBack
    )
}

@Composable
private fun DepositOrWithdrawScreen(
    initialMode: Int,
    uiState: AppUiState,
    onLoadWallet: () -> Unit,
    onSubmitDeposit: (amount: String, method: String, senderNumber: String, trxId: String) -> Unit,
    onSubmitWithdraw: (amount: String, method: String, number: String) -> Unit,
    onClearMessages: () -> Unit,
    onBack: () -> Unit
) {
    LaunchedEffect(Unit) {
        onLoadWallet()
    }

    var mode by remember { mutableIntStateOf(initialMode) }
    val overview = uiState.walletOverview
    val depositMethods = remember(overview) {
        if (overview == null) listOf("bKash", "Nagad", "Rocket")
        else overview.methods.filter { it.enabled }.map { it.name }
    }
    val availableMethods = remember(overview, mode, depositMethods) {
        if (mode == 1) {
            if (overview == null) listOf("bKash", "Nagad", "Rocket")
            else overview.withdrawMethods
        } else {
            depositMethods
        }
    }

    var amount by remember { mutableStateOf("200") }
    var method by remember { mutableStateOf(availableMethods.firstOrNull().orEmpty()) }
    LaunchedEffect(availableMethods) {
        if (method !in availableMethods) {
            method = availableMethods.firstOrNull().orEmpty()
        }
    }

    var senderOrNumber by remember { mutableStateOf("") }
    var trxId by remember { mutableStateOf("") }

    LaunchedEffect(uiState.walletSubmitSuccessTick) {
        if (uiState.walletSubmitSuccessTick > 0) {
            trxId = ""
        }
    }

    val selectedMethodInfo = remember(overview, mode, method) {
        if (mode == 1) {
            overview?.withdrawMethodItems?.firstOrNull { it.name.equals(method, ignoreCase = true) }
                ?: overview?.methods?.firstOrNull { it.name.equals(method, ignoreCase = true) }
        } else {
            overview?.methods?.firstOrNull { it.name.equals(method, ignoreCase = true) }
        }
    }

    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { LudoTopBar(title = "Deposit & Withdrawal", onBack = onBack) }
        ) { innerPadding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.widthIn(max = 560.dp).fillMaxSize()
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(NavySurface)
                                .border(1.dp, NavyBorder, RoundedCornerShape(16.dp))
                                .padding(4.dp)
                        ) {
                            WalletSegmentButton(
                                label = "Deposit",
                                selected = mode == 0,
                                onClick = {
                                    mode = 0
                                    onClearMessages()
                                },
                                modifier = Modifier.weight(1f)
                            )
                            WalletSegmentButton(
                                label = "Withdraw",
                                selected = mode == 1,
                                onClick = {
                                    mode = 1
                                    onClearMessages()
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        NeonCard(glowColors = listOf(CyanAccent, ElectricBlue), modifier = Modifier.fillMaxWidth()) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Text(
                                    text = "Available Balance: ${AppMessages.formatTaka(overview?.balanceValue ?: uiState.currentUser?.coinsValue ?: 0.0)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = GoldPrimary,
                                    fontWeight = FontWeight.Bold
                                )

                                if (!uiState.walletError.isNullOrBlank()) {
                                    InlineErrorBanner(message = uiState.walletError)
                                }
                                if (!uiState.walletActionMessage.isNullOrBlank()) {
                                    WalletSuccessBanner(message = uiState.walletActionMessage)
                                }

                                OutlinedTextField(
                                    value = amount,
                                    onValueChange = { input ->
                                        var seenDot = false
                                        amount = input.filter { ch ->
                                            when {
                                                ch.isDigit() -> true
                                                ch == '.' && !seenDot -> {
                                                    seenDot = true
                                                    true
                                                }
                                                else -> false
                                            }
                                        }
                                        onClearMessages()
                                    },
                                    label = { Text(if (mode == 0) "Deposit Amount (৳)" else "Withdrawal Amount (৳)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    enabled = !uiState.isWalletSubmitting,
                                    colors = ludoFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Text("Select Method", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                if (availableMethods.isEmpty()) {
                                    InlineErrorBanner(
                                        message = "No ${if (mode == 0) "deposit" else "withdrawal"} payment methods are configured by the server right now."
                                    )
                                } else {
                                    PaymentMethodSelectorRow(
                                        methods = availableMethods,
                                        selectedMethod = method,
                                        isWithdraw = mode == 1,
                                        overview = overview,
                                        onSelect = { method = it }
                                    )
                                }

                                val methodAccount = selectedMethodInfo?.accountNumber
                                val methodInstructions = selectedMethodInfo?.instructions ?: overview?.instructions
                                val restrictionNote = if (mode == 1) overview?.withdrawRestriction else null
                                if ((mode == 0 && (!methodAccount.isNullOrBlank() || !methodInstructions.isNullOrBlank())) ||
                                    (mode == 1 && !selectedMethodInfo?.instructions.isNullOrBlank())
                                ) {
                                    Surface(
                                        color = NavyMidnight,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.padding(12.dp)
                                        ) {
                                            val instrUrl = selectedMethodInfo?.imageUrl
                                            var instrImgError by remember(instrUrl) { mutableStateOf(false) }
                                            if (!instrUrl.isNullOrBlank() && !instrImgError) {
                                                AsyncImage(
                                                    model = instrUrl,
                                                    contentDescription = "$method logo",
                                                    contentScale = ContentScale.Crop,
                                                    onError = { instrImgError = true },
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Color.White)
                                                )
                                            }
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                if (mode == 0 && !methodAccount.isNullOrBlank()) {
                                                    Text(
                                                        text = "Send Money to $method: $methodAccount",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = GoldPrimary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                if (!methodInstructions.isNullOrBlank()) {
                                                    Text(
                                                        text = methodInstructions,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = TextSecondary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (!restrictionNote.isNullOrBlank()) {
                                    Text(
                                        text = restrictionNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WarningAmber
                                    )
                                }

                                OutlinedTextField(
                                    value = senderOrNumber,
                                    onValueChange = {
                                        senderOrNumber = it
                                        onClearMessages()
                                    },
                                    label = {
                                        Text(if (mode == 0) "Sender $method Number" else "$method Account Number")
                                    },
                                    placeholder = { Text("01XXXXXXXXX") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    enabled = !uiState.isWalletSubmitting,
                                    colors = ludoFieldColors(),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (mode == 0) {
                                    OutlinedTextField(
                                        value = trxId,
                                        onValueChange = {
                                            trxId = it.filter { ch -> ch.isLetterOrDigit() }.uppercase().take(20)
                                            onClearMessages()
                                        },
                                        label = { Text("Transaction ID (TrxID)") },
                                        placeholder = { Text("e.g. TXN88291A") },
                                        singleLine = true,
                                        enabled = !uiState.isWalletSubmitting,
                                        colors = ludoFieldColors(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                val canSubmitMode = !uiState.isWalletSubmitting &&
                                    availableMethods.isNotEmpty() &&
                                    (mode == 0 || overview?.canWithdraw != false)

                                GlossyPillButton(
                                    text = if (uiState.isWalletSubmitting) "Submitting…"
                                    else if (mode == 0) "Submit Deposit Request"
                                    else "Submit Withdrawal Request",
                                    style = if (mode == 0) GlossyStyle.GREEN else GlossyStyle.BLUE,
                                    enabled = canSubmitMode,
                                    isLoading = uiState.isWalletSubmitting,
                                    onClick = {
                                        if (mode == 0) {
                                            onSubmitDeposit(amount, method, senderOrNumber, trxId)
                                        } else {
                                            onSubmitWithdraw(amount, method, senderOrNumber)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    item {
                        ServerCapabilityNoticeCard(
                            title = if (mode == 0) "Deposit Verification" else "Withdrawal Verification",
                            description = "New requests appear immediately as Pending in your Transaction History until reviewed."
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TransactionsScreen(
    uiState: AppUiState,
    onLoadTransactions: () -> Unit,
    onBack: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf("All") }
    val filters = listOf("All", "Deposit", "Withdraw", "Game")

    LaunchedEffect(Unit) {
        onLoadTransactions()
    }

    val filtered = remember(uiState.walletTransactions, selectedFilter) {
        when (selectedFilter) {
            "All" -> uiState.walletTransactions
            "Deposit" -> uiState.walletTransactions.filter { it.type.equals("deposit", ignoreCase = true) }
            "Withdraw" -> uiState.walletTransactions.filter {
                val t = it.type.lowercase()
                t == "withdraw" || t == "withdraw_refund"
            }
            "Game" -> uiState.walletTransactions.filter {
                val t = it.type.lowercase()
                t == "game" || t == "win" || t == "match" || t == "refund" || t == "entry" || t == "gift"
            }
            else -> uiState.walletTransactions
        }
    }

    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                LudoTopBar(
                    title = "Transaction History",
                    onBack = onBack,
                    actions = {
                        IconButton(onClick = onLoadTransactions, enabled = !uiState.isWalletLoading) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh history", tint = CyanAccent)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.widthIn(max = 580.dp).fillMaxSize()
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filters) { f ->
                            val active = selectedFilter == f
                            Surface(
                                onClick = { selectedFilter = f },
                                color = if (active) ElectricBlue else NavySurface,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, if (active) CyanAccent else NavyBorder)
                            ) {
                                Text(
                                    text = f,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) Color.White else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    when {
                        uiState.isWalletLoading -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxWidth().padding(32.dp)
                            ) {
                                CircularProgressIndicator(color = GoldPrimary)
                            }
                        }
                        !uiState.walletError.isNullOrBlank() -> {
                            EmptyOrErrorCard(
                                icon = Icons.Filled.History,
                                title = "History Unavailable",
                                description = uiState.walletError,
                                actionLabel = "Retry",
                                onAction = onLoadTransactions
                            )
                        }
                        filtered.isEmpty() -> {
                            EmptyOrErrorCard(
                                icon = Icons.Filled.History,
                                title = "No Transactions Found",
                                description = "No $selectedFilter transactions found yet.",
                                actionLabel = "Refresh",
                                onAction = onLoadTransactions
                            )
                        }
                        else -> {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(filtered, key = { it.id }) { tx ->
                                    TransactionRowCard(tx)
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
private fun TransactionRowCard(tx: WalletTransactionDto) {
    val statusColor = when (tx.status.lowercase()) {
        "approved", "paid", "success", "completed" -> EmeraldAccent
        "pending" -> WarningAmber
        else -> MaterialTheme.colorScheme.error
    }
    val detailText = listOfNotNull(
        tx.trxId?.takeIf { it.isNotBlank() }?.let { "TrxID: $it" },
        tx.senderNumber?.takeIf { it.isNotBlank() }?.let { "From: $it" },
        tx.number?.takeIf { it.isNotBlank() }?.let { "To: $it" },
        tx.adminNote?.takeIf { it.isNotBlank() } ?: tx.note?.takeIf { it.isNotBlank() }
    ).joinToString(" • ")

    val formattedType = tx.type
        .split('_', '-')
        .filter { it.isNotBlank() }
        .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }

    NeonCard(
        glowColors = listOf(CyanAccent.copy(alpha = 0.5f), NavyBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(14.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$formattedType${tx.method?.let { " • $it" }.orEmpty()}",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                if (detailText.isNotBlank()) {
                    Text(
                        text = detailText,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                if (!tx.createdAt.isNullOrBlank()) {
                    Text(
                        text = tx.createdAt,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                val signedAmount = tx.formattedSignedAmount()
                Text(
                    text = signedAmount,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (signedAmount.startsWith("-")) WarningAmber else GoldPrimary,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    color = statusColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = tx.status.replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                val balAfter = tx.balanceAfterValue
                if (balAfter != null) {
                    Text(
                        text = "Bal: ${AppMessages.formatTaka(balAfter)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@Composable
fun NotificationsScreen(
    uiState: AppUiState,
    onRefresh: () -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onJoinMatch: (tierId: Int, playerCount: Int) -> Unit,
    onBack: () -> Unit
) {
    LaunchedEffect(Unit) {
        onRefresh()
    }

    val notifications = uiState.notifications

    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                LudoTopBar(
                    title = "Notifications",
                    onBack = onBack,
                    actions = {
                        IconButton(
                            onClick = onRefresh,
                            enabled = !uiState.isNotificationsLoading
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh notifications", tint = CyanAccent)
                        }
                        if (notifications.any { !it.isRead }) {
                            TextButton(
                                onClick = onMarkAllRead,
                                modifier = Modifier.testTag("notifications_mark_all_read")
                            ) {
                                Text("Mark All Read", color = GoldPrimary)
                            }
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
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.widthIn(max = 580.dp).fillMaxSize()
                ) {
                    when {
                        uiState.isNotificationsLoading && notifications.isEmpty() -> {
                            item {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxWidth().padding(32.dp)
                                ) {
                                    CircularProgressIndicator(color = GoldPrimary)
                                }
                            }
                        }
                        !uiState.notificationsError.isNullOrBlank() && notifications.isEmpty() -> {
                            item {
                                EmptyOrErrorCard(
                                    icon = Icons.Filled.NotificationsNone,
                                    title = "Notifications Unavailable",
                                    description = uiState.notificationsError,
                                    actionLabel = "Retry",
                                    onAction = onRefresh
                                )
                            }
                        }
                        notifications.isEmpty() -> {
                            item {
                                EmptyOrErrorCard(
                                    icon = Icons.Filled.NotificationsNone,
                                    title = "No Notifications Yet",
                                    description = "Deposit updates, withdrawal alerts, match results, and support replies from the server will appear here.",
                                    actionLabel = "Refresh",
                                    onAction = onRefresh
                                )
                            }
                        }
                        else -> {
                            items(notifications, key = { it.id }) { item ->
                                ServerNotificationCard(
                                    item = item,
                                    onClick = { onMarkRead(item.id) },
                                    onJoinMatch = { tierId, players ->
                                        onMarkRead(item.id)
                                        onJoinMatch(tierId, players)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerNotificationCard(
    item: ServerNotificationDto,
    onClick: () -> Unit,
    onJoinMatch: (tierId: Int, playerCount: Int) -> Unit
) {
    NeonCard(
        glowColors = if (item.isRead) listOf(NavyBorder, NavyBorder)
        else listOf(GoldPrimary, CyanAccent),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("notification_${item.id}")
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (item.isRead) NavyMidnight else GoldContainer)
            ) {
                Icon(
                    imageVector = Icons.Filled.Notifications,
                    contentDescription = null,
                    tint = if (item.isRead) TextMuted else GoldPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Surface(
                        color = NavyMidnight,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, CyanAccent.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = item.type.replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                if (item.body.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(item.body, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                if (!item.createdAt.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(item.createdAt, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                }
                if (item.type.equals("match_invite", ignoreCase = true) && item.tierId != null) {
                    Spacer(Modifier.height(8.dp))
                    GlossyPillButton(
                        text = "Join ${item.playerCount ?: 2}P Match Now",
                        icon = Icons.Filled.PlayArrow,
                        style = GlossyStyle.GREEN,
                        height = 38.dp,
                        onClick = { onJoinMatch(item.tierId, item.playerCount ?: 2) },
                        modifier = Modifier.testTag("notification_join_match_${item.id}")
                    )
                }
            }
            if (!item.isRead) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(GoldPrimary)
                )
            }
        }
    }
}

@Composable
fun ProfileScreen(
    uiState: AppUiState,
    socketStatus: SocketConnectionStatus,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInvite: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSupport: () -> Unit,
    onTabSelect: (BottomNavTab) -> Unit,
    onBack: () -> Unit
) {
    val user = uiState.currentUser
    val overview = uiState.walletOverview
    val referralCode = user?.referralCode ?: overview?.referralCode
    val clipboard = LocalClipboardManager.current
    var copiedReferral by remember { mutableStateOf(false) }

    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                LudoTopBar(
                    title = "My Profile",
                    onBack = onBack,
                    actions = {
                        IconButton(onClick = onRefresh, enabled = !uiState.isRefreshingProfile) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh profile", tint = CyanAccent)
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = TextPrimary)
                        }
                    }
                )
            },
            bottomBar = {
                LudoBottomNavBar(selectedTab = BottomNavTab.PROFILE, onTabSelect = onTabSelect)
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
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_avatar_player_1797049809103),
                                contentDescription = "Profile avatar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(CircleShape)
                                    .border(3.dp, CyanAccent, CircleShape)
                            )
                            Text(
                                text = user?.username ?: "Player",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (socketStatus == SocketConnectionStatus.CONNECTED) EmeraldAccent else GoldPrimary
                                        )
                                )
                                Text(
                                    text = if (socketStatus == SocketConnectionStatus.CONNECTED) "Online" else "Connecting",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (socketStatus == SocketConnectionStatus.CONNECTED) EmeraldAccent else GoldPrimary
                                )
                            }
                        }
                    }

                    // Account & Referral Details Card (strictly backed by /api/me and /api/wallet)
                    item {
                        NeonCard(
                            glowColors = listOf(CyanAccent.copy(alpha = 0.6f), NavyBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                ProfileDetailRow(Icons.Filled.Person, "Username", user?.username ?: "—")
                                HorizontalDivider(color = NavyBorder.copy(alpha = 0.5f))
                                ProfileDetailRow(Icons.Filled.Email, "Email", user?.email ?: "—")
                                HorizontalDivider(color = NavyBorder.copy(alpha = 0.5f))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Filled.CardGiftcard, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
                                    Text("Referral Code", style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.weight(0.4f))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.End,
                                        modifier = Modifier.weight(0.6f)
                                    ) {
                                        Text(
                                            text = referralCode ?: "—",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = GoldPrimary,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!referralCode.isNullOrBlank()) {
                                            IconButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(referralCode))
                                                    copiedReferral = true
                                                },
                                                modifier = Modifier.size(32.dp).testTag("copy_referral_button")
                                            ) {
                                                Icon(
                                                    imageVector = if (copiedReferral) Icons.Filled.CheckCircle else Icons.Filled.ContentCopy,
                                                    contentDescription = "Copy referral code",
                                                    tint = if (copiedReferral) EmeraldAccent else CyanAccent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider(color = NavyBorder.copy(alpha = 0.5f))
                                val referralSummary = buildString {
                                    append("${overview?.referralCount ?: 0} invited")
                                    if ((overview?.referralBonus ?: 0.0) > 0.0) {
                                        append(" • +${AppMessages.formatTaka(overview!!.referralBonus)} bonus")
                                    }
                                }
                                ProfileDetailRow(Icons.Filled.Group, "Referrals", referralSummary)
                            }
                        }
                    }

                    // 3-Column Stat Card (honest server-backed values)
                    item {
                        NeonCard(
                            glowColors = listOf(CyanAccent.copy(alpha = 0.7f), ElectricBlue.copy(alpha = 0.7f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp, horizontal = 10.dp)
                            ) {
                                ProfileStatColumn("Referrals", "${overview?.referralCount ?: 0}")
                                ProfileStatColumn(
                                    "Bonus / Ref",
                                    if ((overview?.referralBonus ?: 0.0) > 0.0) {
                                        AppMessages.formatTaka(overview!!.referralBonus)
                                    } else {
                                        "—"
                                    }
                                )
                                ProfileStatColumn("Balance", AppMessages.formatTaka(user?.coinsValue ?: 0.0), GoldPrimary)
                            }
                        }
                    }

                    // Primary Live Support + Notifications Actions
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            GlossyPillButton(
                                text = if (uiState.unreadSupportCount > 0) {
                                    "Live Support (${uiState.unreadSupportCount})"
                                } else {
                                    "Live Support"
                                },
                                icon = Icons.Filled.SupportAgent,
                                style = GlossyStyle.GREEN,
                                onClick = onOpenSupport,
                                modifier = Modifier.weight(1f).testTag("profile_live_support_button")
                            )
                            GlossyPillButton(
                                text = if (uiState.unreadNotificationCount > 0) {
                                    "Alerts (${uiState.unreadNotificationCount})"
                                } else {
                                    "Notifications"
                                },
                                icon = Icons.Filled.Notifications,
                                style = GlossyStyle.GOLD,
                                onClick = onOpenNotifications,
                                modifier = Modifier.weight(1f).testTag("profile_notifications_button")
                            )
                        }
                    }

                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            GlossyPillButton(
                                text = "Invite & Earn",
                                icon = Icons.Filled.GroupAdd,
                                style = GlossyStyle.GOLD,
                                onClick = onOpenInvite,
                                modifier = Modifier.weight(1f).testTag("profile_invite_button")
                            )
                            GlossyPillButton(
                                text = "Transactions",
                                icon = Icons.Filled.History,
                                style = GlossyStyle.BLUE,
                                onClick = onOpenTransactions,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        GlossyPillButton(
                            text = "Refresh Account",
                            icon = Icons.Filled.BarChart,
                            style = GlossyStyle.BLUE,
                            onClick = onRefresh,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    item {
                        ServerCapabilityNoticeCard(
                            title = "Account, Stats & Live Support",
                            description = "Balance, notifications (/api/notifications), and live support (/api/support/threads) sync directly with https://ludo.8com.shop. Total games and win rate await a dedicated /api/stats endpoint."
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileDetailRow(icon: ImageVector, label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(icon, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.weight(0.4f))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.6f)
        )
    }
}

@Composable
private fun ProfileStatColumn(label: String, value: String, valueColor: Color = TextPrimary) {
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

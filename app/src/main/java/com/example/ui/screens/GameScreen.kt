package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.AppMessages
import com.example.data.model.ChatMessage
import com.example.data.model.GameState
import com.example.data.model.GiftEvent
import com.example.data.model.GiftItem
import com.example.data.model.PlayerState
import com.example.data.model.SocketConnectionStatus
import com.example.domain.LudoEngine
import com.example.ui.AppUiState
import com.example.ui.components.ClassicLudoBoard
import com.example.ui.components.CoinBadge
import com.example.ui.components.ConfettiOverlay
import com.example.ui.components.ConnectionChip
import com.example.ui.components.CosmicBackground
import com.example.ui.components.GlossyPillButton
import com.example.ui.components.GlossyStyle
import com.example.ui.components.LudoDiceWidget
import com.example.ui.components.LudoTopBar
import com.example.ui.components.NeonCard
import com.example.ui.components.SeatDiceButton
import com.example.ui.components.SocketStatusBanner
import com.example.ui.components.seatColor
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyMidnight
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.delay

@Composable
fun GameScreen(
    roomCode: String,
    uiState: AppUiState,
    gameState: GameState?,
    chatMessages: List<ChatMessage>,
    socketStatus: SocketConnectionStatus,
    socketError: String?,
    onReconnectSocket: () -> Unit,
    onRollDice: () -> Unit,
    onMoveToken: (Int) -> Unit,
    onSendChat: (String) -> Unit,
    onToggleMic: (hasPermission: Boolean) -> Unit,
    onMicPermissionResult: (Boolean) -> Unit,
    onToggleSpeaker: () -> Unit,
    onLoadGifts: () -> Unit,
    onSendGift: (GiftItem, () -> Unit) -> Unit,
    onClearGiftError: () -> Unit,
    onLeaveRoom: () -> Unit,
    onPlayAgain: () -> Unit
) {
    val context = LocalContext.current
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onMicPermissionResult(granted)
    }

    val handleMicClick = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onToggleMic(true)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    var sheetOpen by remember { mutableStateOf(false) }
    var sheetInitialTab by remember { mutableIntStateOf(0) }
    var showLeaveDialog by remember { mutableStateOf(false) }
    var lastSeenChatCount by remember { mutableIntStateOf(chatMessages.size) }

    LaunchedEffect(sheetOpen, chatMessages.size) {
        if (sheetOpen) {
            lastSeenChatCount = chatMessages.size
        }
    }
    val unreadChats = (chatMessages.size - lastSeenChatCount).coerceAtLeast(0)

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(gameState?.deadlineMillis, gameState?.turn) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(250L)
        }
    }

    val myUsername = uiState.currentUser?.username.orEmpty()
    val myPlayer = gameState?.players?.firstOrNull { it.name.equals(myUsername, ignoreCase = true) }
    val mySeat = myPlayer?.seat

    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                val titleText = gameState?.entryFeeValue?.let { fee ->
                    if (fee > 0.0) "Ludo • ${AppMessages.formatTaka(fee)}" else "Practice Match"
                } ?: "Ludo Match"
                LudoTopBar(
                    title = titleText,
                    actions = {
                        IconButton(
                            onClick = handleMicClick,
                            modifier = Modifier.testTag("game_mic_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.micEnabled) Icons.Filled.Mic else Icons.Filled.MicOff,
                                contentDescription = if (uiState.micEnabled) "Mute microphone" else "Enable microphone",
                                tint = if (uiState.micEnabled) EmeraldAccent else TextSecondary
                            )
                        }
                        IconButton(
                            onClick = onToggleSpeaker,
                            modifier = Modifier.testTag("game_speaker_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.speakerEnabled) {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                },
                                contentDescription = if (uiState.speakerEnabled) "Mute speaker" else "Unmute speaker",
                                tint = if (uiState.speakerEnabled) CyanAccent else TextMuted
                            )
                        }
                        IconButton(
                            onClick = {
                                sheetInitialTab = 0
                                sheetOpen = true
                            },
                            modifier = Modifier.testTag("game_chat_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadChats > 0) Badge { Text("$unreadChats") }
                                }
                            ) {
                                Icon(Icons.Filled.Chat, contentDescription = "Chat", tint = CyanAccent)
                            }
                        }
                        IconButton(
                            onClick = {
                                sheetInitialTab = 1
                                sheetOpen = true
                            },
                            modifier = Modifier.testTag("game_gift_button")
                        ) {
                            Icon(Icons.Filled.CardGiftcard, contentDescription = "Send Gift", tint = GoldPrimary)
                        }
                        IconButton(
                            onClick = { showLeaveDialog = true },
                            modifier = Modifier.testTag("game_leave_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = "Leave match", tint = TextSecondary)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                if (gameState == null) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            CircularProgressIndicator(color = GoldPrimary)
                            Text("Loading match state…", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            SocketStatusBanner(socketStatus, socketError, onReconnectSocket)
                        }
                    }
                } else {
                    val activePlayers = remember(gameState.players) {
                        gameState.players.sortedBy { it.seat }
                    }
                    val activePlayer = activePlayers.firstOrNull { it.seat == gameState.turn }
                    val isMyTurn = mySeat != null && gameState.turn == mySeat
                    val canRoll = isMyTurn && gameState.canCurrentPlayerRoll()
                    val canMove = isMyTurn && gameState.canCurrentPlayerMove()
                    val remainingSeconds = gameState.deadlineMillis?.let {
                        ((it - nowMillis) / 1000L).coerceAtLeast(0L)
                    }

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isWide = maxWidth >= 780.dp
                        if (isWide) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxSize().padding(16.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1.2f)) {
                                    ClassicLudoBoard(
                                        gameState = gameState,
                                        mySeat = mySeat,
                                        reducedMotion = uiState.reducedMotion,
                                        onTokenTap = onMoveToken,
                                        modifier = Modifier.widthIn(max = 560.dp)
                                    )
                                }
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(0.9f).verticalScroll(rememberScrollState())
                                ) {
                                    SocketStatusBanner(socketStatus, socketError, onReconnectSocket)
                                    MatchHeaderStrip(
                                        balanceValue = uiState.currentUser?.coinsValue ?: 0.0,
                                        prizePoolValue = gameState.prizePoolValue,
                                        micEnabled = uiState.micEnabled,
                                        speakerEnabled = uiState.speakerEnabled,
                                        micPermissionDenied = uiState.micPermissionDenied
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        TurnStatusPill(
                                            gameState = gameState,
                                            activePlayer = activePlayer,
                                            isMyTurn = isMyTurn,
                                            canRoll = canRoll,
                                            canMove = canMove,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.size(8.dp))
                                        TimerCircleBadge(remainingSeconds)
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        activePlayers.forEach { p ->
                                            GamePlayerCard(
                                                player = p,
                                                isTurn = gameState.turn == p.seat && !gameState.isFinished,
                                                isMe = mySeat == p.seat,
                                                diceValue = gameState.dice,
                                                canRoll = canRoll,
                                                isRolling = uiState.isDiceRolling,
                                                reducedMotion = uiState.reducedMotion,
                                                onRollDice = onRollDice,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                                        LudoDiceWidget(
                                            diceValue = gameState.dice,
                                            canRoll = canRoll,
                                            isRolling = uiState.isDiceRolling,
                                            seatColor = seatColor(gameState.turn),
                                            reducedMotion = uiState.reducedMotion,
                                            onRollClick = onRollDice
                                        )
                                    }
                                }
                            }
                        } else {
                            val topPlayers = activePlayers.take(2)
                            val bottomPlayers = activePlayers.drop(2)

                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                SocketStatusBanner(socketStatus, socketError, onReconnectSocket)
                                MatchHeaderStrip(
                                    balanceValue = uiState.currentUser?.coinsValue ?: 0.0,
                                    prizePoolValue = gameState.prizePoolValue,
                                    micEnabled = uiState.micEnabled,
                                    speakerEnabled = uiState.speakerEnabled,
                                    micPermissionDenied = uiState.micPermissionDenied
                                )

                                // Adaptive Top Seat Row (renders only active players)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    topPlayers.getOrNull(0)?.let { p ->
                                        GamePlayerCard(
                                            player = p,
                                            isTurn = gameState.turn == p.seat && !gameState.isFinished,
                                            isMe = mySeat == p.seat,
                                            diceValue = gameState.dice,
                                            canRoll = canRoll,
                                            isRolling = uiState.isDiceRolling,
                                            reducedMotion = uiState.reducedMotion,
                                            onRollDice = onRollDice,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    TimerCircleBadge(remainingSeconds = remainingSeconds)
                                    topPlayers.getOrNull(1)?.let { p ->
                                        GamePlayerCard(
                                            player = p,
                                            isTurn = gameState.turn == p.seat && !gameState.isFinished,
                                            isMe = mySeat == p.seat,
                                            diceValue = gameState.dice,
                                            canRoll = canRoll,
                                            isRolling = uiState.isDiceRolling,
                                            reducedMotion = uiState.reducedMotion,
                                            onRollDice = onRollDice,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                ClassicLudoBoard(
                                    gameState = gameState,
                                    mySeat = mySeat,
                                    reducedMotion = uiState.reducedMotion,
                                    onTokenTap = onMoveToken,
                                    modifier = Modifier.widthIn(max = 520.dp)
                                )

                                // Adaptive Bottom Row (2p: center die; 3p: die + player 3; 4p: seat 3 + die + seat 2)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    when (bottomPlayers.size) {
                                        0 -> {
                                            LudoDiceWidget(
                                                diceValue = gameState.dice,
                                                canRoll = canRoll,
                                                isRolling = uiState.isDiceRolling,
                                                seatColor = seatColor(gameState.turn),
                                                reducedMotion = uiState.reducedMotion,
                                                onRollClick = onRollDice
                                            )
                                        }
                                        1 -> {
                                            val p = bottomPlayers.first()
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                LudoDiceWidget(
                                                    diceValue = gameState.dice,
                                                    canRoll = canRoll,
                                                    isRolling = uiState.isDiceRolling,
                                                    seatColor = seatColor(gameState.turn),
                                                    reducedMotion = uiState.reducedMotion,
                                                    onRollClick = onRollDice
                                                )
                                                GamePlayerCard(
                                                    player = p,
                                                    isTurn = gameState.turn == p.seat && !gameState.isFinished,
                                                    isMe = mySeat == p.seat,
                                                    diceValue = gameState.dice,
                                                    canRoll = canRoll,
                                                    isRolling = uiState.isDiceRolling,
                                                    reducedMotion = uiState.reducedMotion,
                                                    onRollDice = onRollDice,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                        else -> {
                                            val ordered = bottomPlayers.sortedByDescending { it.seat }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                GamePlayerCard(
                                                    player = ordered[0],
                                                    isTurn = gameState.turn == ordered[0].seat && !gameState.isFinished,
                                                    isMe = mySeat == ordered[0].seat,
                                                    diceValue = gameState.dice,
                                                    canRoll = canRoll,
                                                    isRolling = uiState.isDiceRolling,
                                                    reducedMotion = uiState.reducedMotion,
                                                    onRollDice = onRollDice,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                LudoDiceWidget(
                                                    diceValue = gameState.dice,
                                                    canRoll = canRoll,
                                                    isRolling = uiState.isDiceRolling,
                                                    seatColor = seatColor(gameState.turn),
                                                    reducedMotion = uiState.reducedMotion,
                                                    onRollClick = onRollDice
                                                )
                                                GamePlayerCard(
                                                    player = ordered[1],
                                                    isTurn = gameState.turn == ordered[1].seat && !gameState.isFinished,
                                                    isMe = mySeat == ordered[1].seat,
                                                    diceValue = gameState.dice,
                                                    canRoll = canRoll,
                                                    isRolling = uiState.isDiceRolling,
                                                    reducedMotion = uiState.reducedMotion,
                                                    onRollDice = onRollDice,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }

                                TurnStatusPill(gameState, activePlayer, isMyTurn, canRoll, canMove)
                            }
                        }
                    }

                    // Floating Gift Celebration Banner
                    AnimatedVisibility(
                        visible = uiState.activeGiftOverlay != null,
                        enter = fadeIn() + slideInVertically { -it },
                        exit = fadeOut() + slideOutVertically { -it },
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp, start = 16.dp, end = 16.dp)
                    ) {
                        uiState.activeGiftOverlay?.let { gift ->
                            GiftCelebrationBanner(gift = gift)
                        }
                    }

                    if (gameState.isFinished) {
                        WinnerOverlay(
                            gameState = gameState,
                            reducedMotion = uiState.reducedMotion,
                            onReturnHome = onLeaveRoom,
                            onPlayAgain = onPlayAgain
                        )
                    }
                }
            }
        }
    }

    if (sheetOpen) {
        ChatAndGiftsBottomSheet(
            initialTab = sheetInitialTab,
            messages = chatMessages,
            myUsername = myUsername,
            coinsValue = uiState.currentUser?.coinsValue ?: 0.0,
            catalog = uiState.giftCatalog,
            isGiftsLoading = uiState.isGiftsLoading,
            giftsLoadError = uiState.giftsLoadError,
            isSendingChat = uiState.isSendingChat,
            isSendingGift = uiState.isSendingGift,
            giftSendError = uiState.giftActionError,
            micEnabled = uiState.micEnabled,
            speakerEnabled = uiState.speakerEnabled,
            micPermissionDenied = uiState.micPermissionDenied,
            socketStatus = socketStatus,
            onToggleMic = handleMicClick,
            onToggleSpeaker = onToggleSpeaker,
            onSendMessage = onSendChat,
            onRefreshCatalog = onLoadGifts,
            onSendGift = { gift -> onSendGift(gift) { sheetOpen = false } },
            onClearGiftError = onClearGiftError,
            onDismiss = { sheetOpen = false }
        )
    }

    if (showLeaveDialog) {
        val isLiveMatch = gameState?.let { it.isPlaying && !it.isFinished } == true
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            containerColor = NavySurfaceElevated,
            title = { Text("Leave Match?", color = TextPrimary) },
            text = {
                Text(
                    text = if (isLiveMatch) {
                        "Leaving returns you to Home while this live match continues with auto-play until finished. Entry fees are not refunded mid-match."
                    } else {
                        "Are you sure you want to exit this match and return to Home?"
                    },
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveDialog = false
                        onLeaveRoom()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Leave")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) {
                    Text("Keep Playing", color = GoldPrimary)
                }
            }
        )
    }
}

@Composable
private fun MatchHeaderStrip(
    balanceValue: Double,
    prizePoolValue: Double?,
    micEnabled: Boolean,
    speakerEnabled: Boolean,
    micPermissionDenied: Boolean
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CoinBadge(coinsValue = balanceValue)
                if (prizePoolValue != null && prizePoolValue > 0.0) {
                    Surface(
                        color = GoldContainer,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "Prize: ${AppMessages.formatTaka(prizePoolValue)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = GoldPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VoiceStateChip(
                    label = when {
                        micPermissionDenied -> "Mic Denied"
                        micEnabled -> "Mic ON"
                        else -> "Mic OFF"
                    },
                    active = micEnabled,
                    warning = micPermissionDenied
                )
                VoiceStateChip(
                    label = if (speakerEnabled) "Speaker ON" else "Speaker OFF",
                    active = speakerEnabled,
                    warning = false
                )
            }
        }

        if (micEnabled) {
            Surface(
                color = NavySurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().testTag("voice_status_banner")
            ) {
                Text(
                    text = "Microphone is active locally. Live server voice relay is currently unavailable.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WarningAmber,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun VoiceStateChip(
    label: String,
    active: Boolean,
    warning: Boolean
) {
    val tint = when {
        warning -> MaterialTheme.colorScheme.error
        active -> EmeraldAccent
        else -> TextMuted
    }
    Surface(
        color = tint.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.5f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun TimerCircleBadge(remainingSeconds: Long?) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(NavySurfaceElevated)
            .border(2.dp, GoldPrimary, CircleShape)
    ) {
        Text(
            text = remainingSeconds?.toString() ?: "—",
            fontFamily = DisplayFontFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
    }
}

@Composable
private fun GamePlayerCard(
    player: PlayerState,
    isTurn: Boolean,
    isMe: Boolean,
    diceValue: Int?,
    canRoll: Boolean,
    isRolling: Boolean,
    reducedMotion: Boolean,
    onRollDice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sColor = seatColor(player.seat)
    val finished = player.tokens.count { it >= 56 }

    NeonCard(
        glowColors = if (isTurn) listOf(GoldPrimary, sColor) else listOf(sColor.copy(alpha = 0.55f), NavyBorder),
        containerBrush = if (isTurn) Brush.verticalGradient(listOf(sColor.copy(alpha = 0.28f), NavySurface))
        else Brush.verticalGradient(listOf(NavySurfaceElevated, NavySurface)),
        cornerRadius = 14.dp,
        modifier = modifier.testTag("game_player_card_${player.seat}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 7.dp, vertical = 6.dp)
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Image(
                    painter = painterResource(id = R.drawable.img_avatar_player_1797049809103),
                    contentDescription = player.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .border(2.dp, sColor, CircleShape)
                )
                if (isTurn) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = "Active Turn",
                        tint = GoldPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isMe) "${player.name} (You)" else player.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (player.online) EmeraldAccent else TextMuted)
                    )
                    Text(
                        text = "${AppMessages.seatColorName(player.seat)} • $finished/4",
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 10.sp,
                        color = if (isTurn) GoldPrimary else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            SeatDiceButton(
                seat = player.seat,
                diceValue = diceValue,
                isSeatTurn = isTurn,
                isMySeat = isMe,
                canRoll = canRoll,
                isRolling = isRolling,
                seatColor = sColor,
                reducedMotion = reducedMotion,
                size = 34.dp,
                onRollClick = onRollDice
            )
        }
    }
}

@Composable
private fun TurnStatusPill(
    gameState: GameState,
    activePlayer: PlayerState?,
    isMyTurn: Boolean,
    canRoll: Boolean,
    canMove: Boolean,
    modifier: Modifier = Modifier
) {
    val hasLegalMove = remember(activePlayer?.tokens, gameState.dice) {
        activePlayer?.tokens?.any { LudoEngine.canTokenMove(it, gameState.dice) } == true
    }
    val statusText = when {
        gameState.isFinished -> "Match completed!"
        isMyTurn && canRoll -> "Your turn — Tap your dice to roll!"
        isMyTurn && canMove && hasLegalMove -> "Your turn — Tap a highlighted token!"
        isMyTurn && canMove && !hasLegalMove -> "No valid moves — passing turn…"
        activePlayer != null -> "${activePlayer.name}'s turn… Please wait."
        else -> "Syncing match turn…"
    }
    val badgeColor = when {
        gameState.isFinished -> EmeraldAccent
        isMyTurn -> GoldPrimary
        else -> CyanAccent
    }
    val badgeLabel = when {
        gameState.isFinished -> "DONE"
        isMyTurn -> "YOUR TURN"
        else -> "WAIT"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NavySurface.copy(alpha = 0.85f))
            .border(1.dp, if (isMyTurn) GoldPrimary.copy(alpha = 0.7f) else NavyBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelLarge,
            color = if (isMyTurn) GoldPrimary else TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Surface(
            color = badgeColor.copy(alpha = 0.16f),
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.6f))
        ) {
            Text(
                text = badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun GiftCelebrationBanner(gift: GiftEvent) {
    Surface(
        color = GoldContainer,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.5.dp, GoldPrimary),
        shadowElevation = 8.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Text(text = gift.icon, fontSize = 26.sp)
            Text(
                text = "${gift.sender} sent a ${gift.giftName}!",
                style = MaterialTheme.typography.labelLarge,
                color = GoldPrimary
            )
        }
    }
}

@Composable
private fun WinnerOverlay(
    gameState: GameState,
    reducedMotion: Boolean,
    onReturnHome: () -> Unit,
    onPlayAgain: () -> Unit
) {
    val winnerPlayer = gameState.resolvedWinnerPlayer
    val winnerName = winnerPlayer?.name ?: gameState.winnerName ?: "Winner"
    val winnerSeat = winnerPlayer?.seat ?: gameState.winnerSeat ?: 0
    val winnerColor = seatColor(winnerSeat)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyMidnight.copy(alpha = 0.90f)),
        contentAlignment = Alignment.Center
    ) {
        ConfettiOverlay(reducedMotion = reducedMotion)

        NeonCard(
            glowColors = listOf(GoldPrimary, CyanAccent),
            cornerRadius = 26.dp,
            modifier = Modifier.widthIn(max = 420.dp).padding(24.dp).testTag("winner_overlay")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth().padding(24.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(GoldContainer)
                        .border(2.dp, GoldPrimary, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Filled.EmojiEvents,
                        contentDescription = "Winner",
                        tint = GoldPrimary,
                        modifier = Modifier.size(40.dp)
                    )
                }

                Text("Congratulations!", style = MaterialTheme.typography.headlineMedium, color = GoldPrimary)
                Text(
                    text = winnerName,
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Surface(
                    color = winnerColor.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, winnerColor)
                ) {
                    Text(
                        text = "${AppMessages.seatColorName(winnerSeat)} Team Wins",
                        style = MaterialTheme.typography.labelLarge,
                        color = winnerColor,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
                val prizeText = gameState.prizePoolValue?.let { " Prize Pool: ${AppMessages.formatTaka(it)}" }.orEmpty()
                Text(
                    text = "Your Ludo match is complete.$prizeText",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(4.dp))

                GlossyPillButton(
                    text = "Play Again",
                    style = GlossyStyle.GREEN,
                    onClick = onPlayAgain,
                    modifier = Modifier.fillMaxWidth().testTag("winner_play_again_button")
                )
                OutlinedButton(
                    onClick = onReturnHome,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("winner_home_button")
                ) {
                    Text("Back to Home", color = TextPrimary)
                }
            }
        }
    }
}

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppMessages
import com.example.data.model.ChatMessage
import com.example.data.model.GiftItem
import com.example.data.model.SocketConnectionStatus
import com.example.ui.components.CoinBadge
import com.example.ui.components.EmptyOrErrorCard
import com.example.ui.components.GlossyPillButton
import com.example.ui.components.GlossyStyle
import com.example.ui.components.InlineErrorBanner
import com.example.ui.components.NeonCard
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueDeep
import com.example.ui.theme.EmeraldAccent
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatAndGiftsBottomSheet(
    initialTab: Int,
    messages: List<ChatMessage>,
    myUsername: String,
    coinsValue: Double,
    catalog: List<GiftItem>,
    isGiftsLoading: Boolean,
    giftsLoadError: String?,
    isSendingChat: Boolean,
    isSendingGift: Boolean,
    giftSendError: String?,
    micEnabled: Boolean,
    speakerEnabled: Boolean,
    micPermissionDenied: Boolean,
    socketStatus: SocketConnectionStatus,
    onToggleMic: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onSendMessage: (String) -> Unit,
    onRefreshCatalog: () -> Unit,
    onSendGift: (GiftItem) -> Unit,
    onClearGiftError: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember { mutableIntStateOf(initialTab) }
    val listState = rememberLazyListState()
    var draft by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var selectedGift by remember { mutableStateOf<GiftItem?>(null) }

    LaunchedEffect(Unit) {
        if (catalog.isEmpty() && !isGiftsLoading) {
            onRefreshCatalog()
        }
    }

    LaunchedEffect(messages.size, activeTab) {
        if (activeTab == 0 && messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    fun submitChat() {
        val trimmed = draft.trim()
        when {
            trimmed.isEmpty() -> validationError = "Please enter a message before sending."
            trimmed.length > 250 -> validationError = "Message cannot exceed 250 characters."
            else -> {
                onSendMessage(trimmed)
                draft = ""
                validationError = null
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = NavySurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Segmented Tab Header: Chat | Gifts + Coin badge + Mic toggle + Close
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(NavyMidnight)
                        .border(1.dp, NavyBorder, RoundedCornerShape(14.dp))
                        .padding(4.dp)
                ) {
                    SheetTabButton(
                        title = "Chat",
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        modifier = Modifier.weight(1f).testTag("sheet_tab_chat")
                    )
                    SheetTabButton(
                        title = "Gifts",
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        modifier = Modifier.weight(1f).testTag("sheet_tab_gifts")
                    )
                }
                IconButton(
                    onClick = onToggleMic,
                    modifier = Modifier.testTag("sheet_mic_toggle")
                ) {
                    Icon(
                        imageVector = if (micEnabled) Icons.Filled.Mic else Icons.Filled.MicOff,
                        contentDescription = if (micEnabled) "Mute microphone" else "Enable microphone",
                        tint = if (micEnabled) EmeraldAccent else TextSecondary
                    )
                }
                IconButton(
                    onClick = onToggleSpeaker,
                    modifier = Modifier.testTag("sheet_speaker_toggle")
                ) {
                    Icon(
                        imageVector = if (speakerEnabled) {
                            Icons.AutoMirrored.Filled.VolumeUp
                        } else {
                            Icons.AutoMirrored.Filled.VolumeOff
                        },
                        contentDescription = if (speakerEnabled) "Mute speaker" else "Unmute speaker",
                        tint = if (speakerEnabled) CyanAccent else TextMuted
                    )
                }
                CoinBadge(coinsValue = coinsValue)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = TextSecondary)
                }
            }

            if (activeTab == 0) {
                if (socketStatus != SocketConnectionStatus.CONNECTED) {
                    InlineErrorBanner("Disconnected from chat server. Messages can be sent once reconnected.")
                }

                if (micEnabled || micPermissionDenied) {
                    Surface(
                        color = NavySurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (micPermissionDenied) MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                            else EmeraldAccent.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (micPermissionDenied) {
                                "Microphone access was denied. Enable permission in Android Settings to use voice chat."
                            } else {
                                "Microphone ON (${if (speakerEnabled) "Speaker ON" else "Speaker Muted"}). Live server voice relay is currently unavailable."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (messages.isEmpty()) {
                        EmptyOrErrorCard(
                            icon = Icons.Filled.ChatBubbleOutline,
                            title = "No messages yet",
                            description = "Say hello to the other players in this room."
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                MockupChatRow(
                                    msg = msg,
                                    isMine = msg.sender.equals(myUsername, ignoreCase = true)
                                )
                            }
                        }
                    }
                }

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            validationError = null
                        },
                        placeholder = { Text("Type a message…") },
                        singleLine = true,
                        enabled = socketStatus == SocketConnectionStatus.CONNECTED && !isSendingChat,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submitChat() }),
                        colors = ludoFieldColors(),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f).testTag("chat_message_input")
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(
                                if (socketStatus == SocketConnectionStatus.CONNECTED && !isSendingChat)
                                    Brush.verticalGradient(listOf(CyanAccent, ElectricBlueDeep))
                                else Brush.verticalGradient(listOf(NavySurfaceElevated, NavySurfaceElevated))
                            )
                            .clickable(
                                enabled = socketStatus == SocketConnectionStatus.CONNECTED && !isSendingChat,
                                onClick = { submitChat() }
                            )
                            .testTag("chat_send_button")
                    ) {
                        if (isSendingChat) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = Color.White)
                        }
                    }
                }

                if (catalog.isNotEmpty()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    ) {
                        Text(
                            text = "Send Gift",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(catalog, key = { it.id }) { gift ->
                                NeonCard(
                                    glowColors = listOf(GoldPrimary.copy(alpha = 0.7f), VioletAccent),
                                    cornerRadius = 14.dp,
                                    onClick = {
                                        selectedGift = gift
                                        activeTab = 1
                                        onClearGiftError()
                                    },
                                    modifier = Modifier.width(78.dp)
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp)
                                    ) {
                                        Text(gift.icon, fontSize = 24.sp)
                                        Text(
                                            text = AppMessages.formatTaka(gift.priceValue),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = GoldPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Spacer(Modifier.height(10.dp))
                }
            } else {
                if (!giftSendError.isNullOrBlank()) {
                    InlineErrorBanner(message = giftSendError)
                }

                when {
                    isGiftsLoading -> {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(color = GoldPrimary)
                                Text("Loading gift catalog…", color = TextSecondary)
                            }
                        }
                    }
                    !giftsLoadError.isNullOrBlank() -> {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            EmptyOrErrorCard(
                                icon = Icons.Filled.CardGiftcard,
                                title = "Unable to load gifts",
                                description = giftsLoadError,
                                actionLabel = "Retry",
                                onAction = onRefreshCatalog
                            )
                        }
                    }
                    catalog.isEmpty() -> {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            EmptyOrErrorCard(
                                icon = Icons.Filled.CardGiftcard,
                                title = "No gifts available",
                                description = "No gifts are currently returned by the server.",
                                actionLabel = "Refresh",
                                onAction = onRefreshCatalog
                            )
                        }
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        ) {
                            items(catalog, key = { it.id }) { gift ->
                                val isSelected = selectedGift?.id == gift.id
                                NeonCard(
                                    glowColors = if (isSelected) listOf(GoldPrimary, GoldAmber)
                                    else listOf(CyanAccent.copy(alpha = 0.55f), NavyBorder),
                                    containerBrush = if (isSelected) Brush.verticalGradient(listOf(GoldContainer, NavySurface))
                                    else Brush.verticalGradient(listOf(NavySurfaceElevated, NavySurface)),
                                    cornerRadius = 16.dp,
                                    onClick = {
                                        selectedGift = gift
                                        onClearGiftError()
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("gift_item_${gift.id}")
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.fillMaxWidth().padding(14.dp)
                                    ) {
                                        Text(text = gift.icon, fontSize = 32.sp)
                                        Text(
                                            text = gift.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Filled.MonetizationOn, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(16.dp))
                                            Text(
                                                text = AppMessages.formatTaka(gift.priceValue),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = GoldPrimary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val currentSelection = selectedGift
                        if (currentSelection != null) {
                            NeonCard(
                                glowColors = listOf(GoldPrimary, CyanAccent),
                                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    Text(
                                        text = "Selected: ${currentSelection.icon} ${currentSelection.name} • Cost: ${AppMessages.formatTaka(currentSelection.priceValue)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = { selectedGift = null },
                                            enabled = !isSendingGift,
                                            modifier = Modifier.weight(1f).height(46.dp)
                                        ) {
                                            Text("Cancel", color = TextSecondary)
                                        }
                                        GlossyPillButton(
                                            text = if (isSendingGift) "Sending…" else "Send Gift",
                                            style = GlossyStyle.GOLD,
                                            height = 46.dp,
                                            enabled = !isSendingGift,
                                            isLoading = isSendingGift,
                                            onClick = { onSendGift(currentSelection) },
                                            modifier = Modifier.weight(1f).testTag("confirm_send_gift_button")
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Select a gift above to send it to the room.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetTabButton(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) Brush.verticalGradient(listOf(CyanAccent.copy(alpha = 0.4f), ElectricBlue))
                else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else TextSecondary
        )
    }
}

@Composable
private fun MockupChatRow(msg: ChatMessage, isMine: Boolean) {
    val timeText = remember(msg.timestampMillis) {
        msg.timestampMillis?.let {
            SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(it))
        }.orEmpty()
    }

    if (msg.isGiftNotice) {
        Surface(
            color = GoldContainer.copy(alpha = 0.8f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "${msg.sender}: ${msg.text}",
                style = MaterialTheme.typography.bodySmall,
                color = GoldPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
        return
    }

    Surface(
        color = if (isMine) NavySurfaceElevated else NavyMidnight.copy(alpha = 0.65f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, if (isMine) CyanAccent.copy(alpha = 0.4f) else NavyBorder.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_avatar_player_1797049809103),
                contentDescription = msg.sender,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, if (isMine) GoldPrimary else CyanAccent, CircleShape)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isMine) "You" else msg.sender,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isMine) GoldPrimary else CyanAccent,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = msg.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
            }
            if (timeText.isNotEmpty()) {
                Text(text = timeText, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }
    }
}

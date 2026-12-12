package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.Badge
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.SocketConnectionStatus
import com.example.data.model.SupportMessageDto
import com.example.data.model.SupportThreadDto
import com.example.ui.AppUiState
import com.example.ui.components.ConnectionChip
import com.example.ui.components.CosmicBackground
import com.example.ui.components.EmptyOrErrorCard
import com.example.ui.components.GlossyPillButton
import com.example.ui.components.GlossyStyle
import com.example.ui.components.InlineErrorBanner
import com.example.ui.components.LudoTopBar
import com.example.ui.components.NeonCard
import com.example.ui.components.ServerCapabilityNoticeCard
import com.example.ui.components.SocketStatusBanner
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueDeep
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.EmeraldContainer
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
fun SupportThreadsScreen(
    uiState: AppUiState,
    socketStatus: SocketConnectionStatus,
    socketError: String?,
    onLoadThreads: () -> Unit,
    onCreateThread: (subject: String, message: String, onCreated: (String) -> Unit) -> Unit,
    onOpenThread: (String) -> Unit,
    onReconnectSocket: () -> Unit,
    onClearErrors: () -> Unit,
    onBack: () -> Unit
) {
    LaunchedEffect(Unit) {
        onLoadThreads()
    }

    var showNewComposer by remember { mutableStateOf(false) }
    var subjectInput by remember { mutableStateOf("") }
    var messageInput by remember { mutableStateOf("") }

    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                LudoTopBar(
                    title = "Live Support",
                    onBack = onBack,
                    actions = {
                        IconButton(
                            onClick = onLoadThreads,
                            enabled = !uiState.isSupportThreadsLoading
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh conversations", tint = CyanAccent)
                        }
                        ConnectionChip(status = socketStatus)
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
                    item {
                        SocketStatusBanner(
                            status = socketStatus,
                            errorMessage = socketError,
                            onReconnect = onReconnectSocket
                        )
                    }

                    // Action Card to open or hide new conversation form
                    item {
                        NeonCard(
                            glowColors = listOf(GoldPrimary.copy(alpha = 0.8f), CyanAccent.copy(alpha = 0.7f)),
                            containerBrush = Brush.horizontalGradient(
                                listOf(NavySurfaceElevated, NavySurface)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(16.dp)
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
                                                .size(42.dp)
                                                .clip(CircleShape)
                                                .background(EmeraldContainer)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.SupportAgent,
                                                contentDescription = null,
                                                tint = EmeraldAccent,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = "Need Help?",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = "Start a conversation with support",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            showNewComposer = !showNewComposer
                                            onClearErrors()
                                        },
                                        modifier = Modifier.testTag("support_new_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (showNewComposer) Icons.Filled.Close else Icons.Filled.AddComment,
                                            contentDescription = null,
                                            tint = GoldPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.size(4.dp))
                                        Text(
                                            text = if (showNewComposer) "Close" else "New Chat",
                                            color = GoldPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = showNewComposer) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(top = 6.dp)
                                    ) {
                                        HorizontalDivider(color = NavyBorder.copy(alpha = 0.5f))
                                        if (!uiState.supportCreateError.isNullOrBlank()) {
                                            InlineErrorBanner(message = uiState.supportCreateError)
                                        }
                                        OutlinedTextField(
                                            value = subjectInput,
                                            onValueChange = {
                                                subjectInput = it
                                                onClearErrors()
                                            },
                                            label = { Text("Subject") },
                                            placeholder = { Text("e.g. Deposit verification or match issue") },
                                            singleLine = true,
                                            enabled = !uiState.isCreatingSupportThread,
                                            colors = ludoFieldColors(),
                                            modifier = Modifier.fillMaxWidth().testTag("support_subject_input")
                                        )
                                        OutlinedTextField(
                                            value = messageInput,
                                            onValueChange = {
                                                messageInput = it
                                                onClearErrors()
                                            },
                                            label = { Text("Message") },
                                            placeholder = { Text("Write your message to support…") },
                                            minLines = 3,
                                            maxLines = 5,
                                            enabled = !uiState.isCreatingSupportThread,
                                            colors = ludoFieldColors(),
                                            modifier = Modifier.fillMaxWidth().testTag("support_message_input")
                                        )
                                        GlossyPillButton(
                                            text = if (uiState.isCreatingSupportThread) "Starting Conversation…" else "Send & Start Chat",
                                            icon = Icons.AutoMirrored.Filled.Send,
                                            style = GlossyStyle.GREEN,
                                            enabled = !uiState.isCreatingSupportThread,
                                            isLoading = uiState.isCreatingSupportThread,
                                            onClick = {
                                                onCreateThread(subjectInput, messageInput) { newId ->
                                                    subjectInput = ""
                                                    messageInput = ""
                                                    showNewComposer = false
                                                    onOpenThread(newId)
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth().testTag("support_create_submit")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Your Conversations",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }

                    when {
                        uiState.isSupportThreadsLoading && uiState.supportThreads.isEmpty() -> {
                            item {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxWidth().padding(32.dp)
                                ) {
                                    CircularProgressIndicator(color = GoldPrimary)
                                }
                            }
                        }
                        !uiState.supportThreadsError.isNullOrBlank() && uiState.supportThreads.isEmpty() -> {
                            item {
                                EmptyOrErrorCard(
                                    icon = Icons.Filled.Forum,
                                    title = "Support Unavailable",
                                    description = uiState.supportThreadsError,
                                    actionLabel = "Retry",
                                    onAction = onLoadThreads
                                )
                            }
                        }
                        uiState.supportThreads.isEmpty() -> {
                            item {
                                EmptyOrErrorCard(
                                    icon = Icons.Filled.Forum,
                                    title = "No Conversations Yet",
                                    description = "Tap 'New Chat' above to contact the support team.",
                                    actionLabel = "Start Conversation",
                                    onAction = { showNewComposer = true }
                                )
                            }
                        }
                        else -> {
                            items(uiState.supportThreads, key = { it.id }) { thread ->
                                SupportThreadCard(
                                    thread = thread,
                                    onClick = { onOpenThread(thread.id) }
                                )
                            }
                        }
                    }

                    item {
                        ServerCapabilityNoticeCard(
                            title = "Live Support via Web & Telegram",
                            description = "Messages sync directly with https://ludo.8com.shop Admin Panel and connected Admin Telegram support for fast two-way replies."
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SupportThreadCard(
    thread: SupportThreadDto,
    onClick: () -> Unit
) {
    val isClosed = thread.status.equals("closed", ignoreCase = true) ||
        thread.status.equals("resolved", ignoreCase = true)
    val statusColor = if (isClosed) TextMuted else EmeraldAccent

    NeonCard(
        glowColors = if (thread.unreadCount > 0) listOf(GoldPrimary, CyanAccent)
        else listOf(CyanAccent.copy(alpha = 0.5f), NavyBorder),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("support_thread_${thread.id}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = thread.subject,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (thread.unreadCount > 0) {
                        Badge(containerColor = GoldPrimary, contentColor = NavyMidnight) {
                            Text("${thread.unreadCount}")
                        }
                    }
                    Surface(
                        color = statusColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = thread.status.replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (!thread.lastMessage.isNullOrBlank()) {
                Text(
                    text = thread.lastMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val ts = thread.updatedAt ?: thread.createdAt
            if (!ts.isNullOrBlank()) {
                Text(
                    text = ts,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
fun SupportChatScreen(
    threadId: String,
    uiState: AppUiState,
    socketStatus: SocketConnectionStatus,
    socketError: String?,
    onOpenThread: (String) -> Unit,
    onRefreshMessages: (String) -> Unit,
    onPollMessages: (String) -> Unit,
    onSendMessage: (threadId: String, message: String, onSent: () -> Unit) -> Unit,
    onCloseThread: () -> Unit,
    onReconnectSocket: () -> Unit,
    onClearErrors: () -> Unit,
    onBack: () -> Unit
) {
    val thread = uiState.supportThreads.firstOrNull { it.id == threadId }
    val isClosed = thread?.status.equals("closed", ignoreCase = true) ||
        thread?.status.equals("resolved", ignoreCase = true)
    val messages = uiState.supportMessages
    val listState = rememberLazyListState()
    var composerText by remember { mutableStateOf("") }

    DisposableEffect(threadId) {
        onOpenThread(threadId)
        onDispose { onCloseThread() }
    }

    // Periodic polling fallback so replies refresh automatically even if Socket.IO does not push support events
    LaunchedEffect(threadId) {
        while (true) {
            delay(5000L)
            onPollMessages(threadId)
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    CosmicBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                LudoTopBar(
                    title = thread?.subject ?: "Support Chat",
                    onBack = onBack,
                    actions = {
                        IconButton(
                            onClick = { onRefreshMessages(threadId) },
                            enabled = !uiState.isSupportMessagesLoading
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh messages", tint = CyanAccent)
                        }
                        ConnectionChip(status = socketStatus)
                    }
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .navigationBarsPadding(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 620.dp).fillMaxSize()
                ) {
                    if (socketStatus != SocketConnectionStatus.CONNECTED) {
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            SocketStatusBanner(
                                status = socketStatus,
                                errorMessage = socketError,
                                onReconnect = onReconnectSocket
                            )
                        }
                    }

                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        when {
                            uiState.isSupportMessagesLoading && messages.isEmpty() -> {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    CircularProgressIndicator(color = GoldPrimary)
                                }
                            }
                            !uiState.supportMessagesError.isNullOrBlank() && messages.isEmpty() -> {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize().padding(16.dp)
                                ) {
                                    EmptyOrErrorCard(
                                        icon = Icons.Filled.Forum,
                                        title = "Messages Unavailable",
                                        description = uiState.supportMessagesError,
                                        actionLabel = "Retry",
                                        onAction = { onRefreshMessages(threadId) }
                                    )
                                }
                            }
                            messages.isEmpty() -> {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize().padding(16.dp)
                                ) {
                                    EmptyOrErrorCard(
                                        icon = Icons.Filled.SupportAgent,
                                        title = "No Messages Yet",
                                        description = "Send a message below to chat with our support team."
                                    )
                                }
                            }
                            else -> {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(messages, key = { it.id }) { msg ->
                                        SupportMessageBubble(message = msg)
                                    }
                                }
                            }
                        }
                    }

                    // Bottom message composer
                    Surface(
                        color = NavySurface,
                        border = BorderStroke(1.dp, NavyBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            if (isClosed) {
                                InlineErrorBanner(message = "This support ticket is closed. Start a new chat if you need more help.")
                            } else if (!uiState.supportSendError.isNullOrBlank()) {
                                InlineErrorBanner(message = uiState.supportSendError)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedTextField(
                                    value = composerText,
                                    onValueChange = {
                                        composerText = it
                                        if (uiState.supportSendError != null) onClearErrors()
                                    },
                                    placeholder = { Text(if (isClosed) "Ticket closed" else "Type your reply…") },
                                    maxLines = 4,
                                    enabled = !isClosed && !uiState.isSendingSupportMessage,
                                    colors = ludoFieldColors(),
                                    modifier = Modifier.weight(1f).testTag("support_chat_input")
                                )
                                Surface(
                                    onClick = {
                                        if (!isClosed && composerText.isNotBlank() && !uiState.isSendingSupportMessage) {
                                            onSendMessage(threadId, composerText) {
                                                composerText = ""
                                            }
                                        }
                                    },
                                    enabled = !isClosed && composerText.isNotBlank() && !uiState.isSendingSupportMessage,
                                    shape = CircleShape,
                                    color = if (!isClosed && composerText.isNotBlank() && !uiState.isSendingSupportMessage) {
                                        ElectricBlue
                                    } else {
                                        NavySurfaceElevated
                                    },
                                    modifier = Modifier.size(48.dp).testTag("support_chat_send")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (uiState.isSendingSupportMessage) {
                                            CircularProgressIndicator(
                                                color = Color.White,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Send,
                                                contentDescription = "Send support message",
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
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

@Composable
private fun SupportMessageBubble(message: SupportMessageDto) {
    val isAdmin = message.isAdmin
    Row(
        horizontalArrangement = if (isAdmin) Arrangement.Start else Arrangement.End,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = if (isAdmin) NavySurfaceElevated else ElectricBlueDeep.copy(alpha = 0.85f),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isAdmin) 4.dp else 16.dp,
                bottomEnd = if (isAdmin) 16.dp else 4.dp
            ),
            border = BorderStroke(
                1.dp,
                if (isAdmin) EmeraldAccent.copy(alpha = 0.65f) else CyanAccent.copy(alpha = 0.65f)
            ),
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isAdmin) {
                        Icon(
                            imageVector = Icons.Filled.SupportAgent,
                            contentDescription = null,
                            tint = EmeraldAccent,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = if (isAdmin) {
                            message.senderName?.takeIf { it.isNotBlank() } ?: "Support Team"
                        } else {
                            "You"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isAdmin) EmeraldAccent else GoldPrimary
                    )
                }
                Text(
                    text = message.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
                if (!message.createdAt.isNullOrBlank()) {
                    Text(
                        text = message.createdAt,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

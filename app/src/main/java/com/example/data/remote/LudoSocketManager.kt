package com.example.data.remote

import com.example.core.AppConfig
import com.example.data.model.AppMessages
import com.example.data.model.ChatMessage
import com.example.data.model.DiceRollInfo
import com.example.data.model.GameState
import com.example.data.model.GiftEvent
import com.example.data.model.MatchmakingState
import com.example.data.model.PlayerState
import com.example.data.model.ServerNotificationDto
import com.example.data.model.SocketAckResult
import com.example.data.model.SocketConnectionStatus
import io.socket.client.Ack
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.roundToLong

object LudoStateParser {

    private val stateJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parseGameState(raw: Any?): GameState? {
        val rawStr = when (raw) {
            is String -> raw
            is JSONObject -> raw.toString()
            else -> return null
        }.trim()
        if (rawStr.isEmpty()) return null

        val obj = runCatching { stateJson.parseToJsonElement(rawStr) as? JsonObject }.getOrNull() ?: return null
        val root = (obj["state"] as? JsonObject) ?: obj

        val code = root.str("code").trim().uppercase()
        if (code.isEmpty()) return null

        val status = root.str("status", "waiting")
        val turn = root.intVal("turn", 0)

        val dice: Int? = root.intNullable("dice")?.takeIf { it in 1..6 }

        val canRollExplicit: Boolean? = when {
            root.boolNullable("canRoll") != null -> root.boolNullable("canRoll")
            root.boolNullable("rolled") != null -> root.boolNullable("rolled")?.not()
            root.boolNullable("diceRolled") != null -> root.boolNullable("diceRolled")?.not()
            else -> null
        }

        var winnerSeat: Int? = null
        var winnerName: String? = null
        val winnerEl = root["winner"]
        when (winnerEl) {
            is JsonPrimitive -> if (winnerEl !is JsonNull) {
                val intVal = winnerEl.intOrNull
                if (intVal != null) {
                    winnerSeat = intVal
                } else {
                    val strVal = winnerEl.content.trim()
                    val parsed = strVal.toIntOrNull()
                    if (parsed != null) winnerSeat = parsed else if (strVal.isNotBlank()) winnerName = strVal
                }
            }
            is JsonObject -> {
                winnerSeat = winnerEl.intNullable("seat")
                winnerName = winnerEl.str("name").takeIf { it.isNotBlank() }
            }
            else -> Unit
        }

        val deadlineMillis: Long? = root.longNullable("deadline")?.let { rawDeadline ->
            when {
                rawDeadline <= 0L -> null
                rawDeadline < 10_000_000_000L -> rawDeadline * 1000L
                else -> rawDeadline
            }
        }

        val hostName = root.str("host").takeIf { it.isNotBlank() }
            ?: root.str("hostName").takeIf { it.isNotBlank() }
        val hostSeat = root.intNullable("hostSeat")
        val tierId = root.intNullable("tierId")
        val entryFeeValue = root.doubleNullable("entryFee") ?: root.doubleNullable("fee")
        val prizePoolValue = root.doubleNullable("prizePool") ?: root.doubleNullable("prize")

        val lastRollObj = root["lastRoll"] as? JsonObject
        val lastRoll = lastRollObj?.let { lr ->
            val lrSeat = lr.intNullable("seat")
            val lrVal = lr.intNullable("value")?.takeIf { it in 1..6 }
            val lrSeq = lr.longNullable("seq") ?: 0L
            if (lrSeat != null && lrVal != null) DiceRollInfo(seat = lrSeat, value = lrVal, seq = lrSeq) else null
        }

        val playersArray = root["players"] as? JsonArray ?: JsonArray(emptyList())
        val players = mutableListOf<PlayerState>()
        for ((i, el) in playersArray.withIndex()) {
            val pObj = el as? JsonObject ?: continue
            val seat = pObj.intVal("seat", i)
            val name = pObj.str("name").ifBlank {
                pObj.str("username", "Player ${seat + 1}")
            }
            val online = pObj.boolNullable("online") ?: true
            val left = pObj.boolNullable("left") ?: false
            val tokensJson = pObj["tokens"] as? JsonArray ?: JsonArray(emptyList())
            val tokens = MutableList(4) { idx ->
                (tokensJson.getOrNull(idx) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.intOrNull ?: -1
            }
            players.add(PlayerState(seat = seat, name = name, tokens = tokens, online = online, left = left))
        }

        return GameState(
            code = code,
            status = status,
            turn = turn,
            dice = dice,
            canRollExplicit = canRollExplicit,
            winnerSeat = winnerSeat,
            winnerName = winnerName,
            deadlineMillis = deadlineMillis,
            hostName = hostName,
            hostSeat = hostSeat,
            players = players.sortedBy { it.seat },
            lastRoll = lastRoll,
            tierId = tierId,
            entryFee = entryFeeValue?.roundToLong(),
            prizePool = prizePoolValue?.roundToLong(),
            entryFeeValue = entryFeeValue,
            prizePoolValue = prizePoolValue
        )
    }

    private fun JsonObject.str(key: String, default: String = ""): String =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content ?: default

    private fun JsonObject.intVal(key: String, default: Int): Int =
        intNullable(key) ?: default

    private fun JsonObject.intNullable(key: String): Int? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let {
            it.intOrNull ?: it.doubleOrNull?.toInt()
        }

    private fun JsonObject.longNullable(key: String): Long? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let {
            it.longOrNull ?: it.doubleOrNull?.toLong()
        }

    private fun JsonObject.doubleNullable(key: String): Double? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.doubleOrNull?.takeIf { !it.isNaN() }

    private fun JsonObject.boolNullable(key: String): Boolean? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let {
            it.booleanOrNull ?: it.intOrNull?.let { n -> n != 0 }
        }

    fun parseChatMessage(raw: Any?): ChatMessage? {
        val obj = when (raw) {
            is JSONObject -> raw
            is String -> runCatching { JSONObject(raw) }.getOrNull()
                ?: return ChatMessage(
                    id = UUID.randomUUID().toString(),
                    sender = "System",
                    text = raw,
                    timestampMillis = System.currentTimeMillis()
                )
            else -> return null
        }

        val sender = obj.optString("sender", "").ifBlank {
            obj.optString("name", "").ifBlank {
                obj.optString("username", "Player")
            }
        }
        val text = obj.optString("text", "").ifBlank {
            obj.optString("message", "").ifBlank {
                obj.optString("msg", "")
            }
        }
        if (text.isBlank()) return null

        val tsRaw = obj.optLong("timestamp", obj.optLong("ts", 0L))
        val ts = when {
            tsRaw <= 0L -> System.currentTimeMillis()
            tsRaw < 10_000_000_000L -> tsRaw * 1000L
            else -> tsRaw
        }
        return ChatMessage(
            id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() },
            sender = sender,
            text = text,
            timestampMillis = ts,
            isGiftNotice = obj.optBoolean("isGift", false)
        )
    }

    fun parseGiftEvent(raw: Any?): GiftEvent? {
        val obj = when (raw) {
            is JSONObject -> raw
            is String -> runCatching { JSONObject(raw) }.getOrNull()
            else -> null
        } ?: return null

        val sender = obj.optString("sender", "").ifBlank {
            obj.optString("from", "").ifBlank {
                obj.optString("username", "Player")
            }
        }
        val giftObj = obj.optJSONObject("gift") ?: obj
        val giftId = giftObj.optString("giftId", giftObj.optString("id", ""))
        val giftName = giftObj.optString("name", giftObj.optString("giftName", "Gift"))
        val icon = giftObj.optString("icon", "🎁")
        val price = if (giftObj.has("price") && !giftObj.isNull("price")) giftObj.optLong("price") else null

        return GiftEvent(
            id = UUID.randomUUID().toString(),
            sender = sender,
            giftId = giftId,
            giftName = giftName,
            icon = icon,
            price = price
        )
    }

    fun isAuthConnectError(raw: Any?): Boolean {
        val text = when (raw) {
            is JSONObject -> "${raw.optString("message")} ${raw.optString("error")} ${raw.optString("data")}"
            is Throwable -> raw.message.orEmpty()
            else -> raw?.toString().orEmpty()
        }.lowercase()

        return "unauthorized" in text ||
            "invalid token" in text ||
            "jwt" in text ||
            "authentication" in text ||
            "auth failed" in text ||
            "token expired" in text ||
            text.trim() == "auth" ||
            "\"auth\"" in text
    }
}

class LudoSocketManager(
    private val serverUrl: String = AppConfig.SERVER_URL
) {
    private var socket: Socket? = null
    private var activeToken: String? = null

    private val _connectionStatus = MutableStateFlow(SocketConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<SocketConnectionStatus> = _connectionStatus.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _gameState = MutableStateFlow<GameState?>(null)
    val gameState: StateFlow<GameState?> = _gameState.asStateFlow()

    private val _matchmakingState = MutableStateFlow(MatchmakingState())
    val matchmakingState: StateFlow<MatchmakingState> = _matchmakingState.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _giftEvents = MutableSharedFlow<GiftEvent>(extraBufferCapacity = 16)
    val giftEvents: SharedFlow<GiftEvent> = _giftEvents.asSharedFlow()

    private val _balanceUpdates = MutableSharedFlow<Double>(extraBufferCapacity = 8)
    val balanceUpdates: SharedFlow<Double> = _balanceUpdates.asSharedFlow()

    private val _notificationSignals = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val notificationSignals: SharedFlow<Unit> = _notificationSignals.asSharedFlow()

    private val _liveNotifications = MutableSharedFlow<ServerNotificationDto>(extraBufferCapacity = 8)
    val liveNotifications: SharedFlow<ServerNotificationDto> = _liveNotifications.asSharedFlow()

    private val _supportSignals = MutableSharedFlow<String?>(extraBufferCapacity = 8)
    val supportSignals: SharedFlow<String?> = _supportSignals.asSharedFlow()

    private val _authRejected = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val authRejected: SharedFlow<String> = _authRejected.asSharedFlow()

    @Volatile
    private var pendingJoinDeferred: CompletableDeferred<SocketAckResult<MatchmakingState>>? = null

    @Synchronized
    fun connect(token: String) {
        if (token.isBlank()) return
        val existing = socket
        if (existing != null && activeToken == token) {
            if (!existing.connected()) {
                _connectionStatus.value = SocketConnectionStatus.CONNECTING
                existing.connect()
            }
            return
        }

        disconnectInternal(clearState = false)
        activeToken = token

        val options = IO.Options().apply {
            auth = mapOf("token" to token)
            reconnection = true
            reconnectionAttempts = 8
            reconnectionDelay = 1500
            reconnectionDelayMax = 6000
            timeout = 10000
        }

        val newSocket = IO.socket(serverUrl, options)
        registerListeners(newSocket)
        socket = newSocket
        _connectionStatus.value = SocketConnectionStatus.CONNECTING
        _lastError.value = null
        newSocket.connect()
    }

    private fun registerListeners(s: Socket) {
        s.off()

        s.on(Socket.EVENT_CONNECT) {
            _connectionStatus.value = SocketConnectionStatus.CONNECTED
            _lastError.value = null
        }

        s.on(Socket.EVENT_DISCONNECT) { args ->
            val reason = args.firstOrNull()?.toString().orEmpty()
            if (reason == "io client disconnect") {
                _connectionStatus.value = SocketConnectionStatus.DISCONNECTED
            } else {
                _connectionStatus.value = SocketConnectionStatus.RECONNECTING
                _lastError.value = "Connection lost. Reconnecting to server..."
            }
        }

        s.on(Socket.EVENT_CONNECT_ERROR) { args ->
            val raw = args.firstOrNull()
            if (LudoStateParser.isAuthConnectError(raw)) {
                _connectionStatus.value = SocketConnectionStatus.AUTH_ERROR
                val msg = "Your session has expired. Please log in again."
                _lastError.value = msg
                _authRejected.tryEmit(msg)
                disconnectInternal(clearState = true)
            } else {
                _connectionStatus.value = SocketConnectionStatus.DISCONNECTED
                _lastError.value = "Unable to connect to real-time server. Check your internet connection."
            }
        }

        s.io().on("reconnect_attempt") {
            _connectionStatus.value = SocketConnectionStatus.RECONNECTING
        }

        s.io().on("reconnect_failed") {
            _connectionStatus.value = SocketConnectionStatus.DISCONNECTED
            _lastError.value = "Reconnection failed. Tap Reconnect to try again."
        }

        s.on("wallet") { args ->
            val obj = parseJsonObject(args.firstOrNull()) ?: return@on
            extractBalance(obj)?.let { _balanceUpdates.tryEmit(it) }
        }

        s.on("state") { args ->
            val parsed = LudoStateParser.parseGameState(args.firstOrNull())
            if (parsed != null) {
                _gameState.value = parsed
                if (parsed.isPlaying) {
                    val readyState = _matchmakingState.value.copy(
                        isSearching = false,
                        error = null,
                        unsupportedOnServer = false
                    )
                    _matchmakingState.value = readyState
                    pendingJoinDeferred?.let { def ->
                        if (!def.isCompleted) {
                            def.complete(SocketAckResult(ok = true, data = readyState))
                        }
                    }
                }
            }
        }

        s.on("game_started") { args ->
            val parsed = LudoStateParser.parseGameState(args.firstOrNull())
            if (parsed != null) {
                _gameState.value = parsed
            }
            val readyState = _matchmakingState.value.copy(
                isSearching = false,
                error = null,
                unsupportedOnServer = false
            )
            _matchmakingState.value = readyState
            pendingJoinDeferred?.let { def ->
                if (!def.isCompleted) {
                    def.complete(SocketAckResult(ok = true, data = readyState))
                }
            }
        }

        s.on("matchmaking_status") { args ->
            val obj = parseJsonObject(args.firstOrNull()) ?: return@on
            val statusStr = obj.optString("status", "").trim().lowercase()
            if (statusStr == "cancelled") {
                val cancelledState = MatchmakingState(isSearching = false)
                _matchmakingState.value = cancelledState
                pendingJoinDeferred?.let { def ->
                    if (!def.isCompleted) {
                        def.complete(SocketAckResult(ok = false, error = "Matchmaking was cancelled."))
                    }
                }
                return@on
            }
            if (statusStr == "disconnected") {
                val discMsg = "Disconnected from matchmaking queue."
                _matchmakingState.value = _matchmakingState.value.copy(
                    isSearching = false,
                    error = discMsg
                )
                pendingJoinDeferred?.let { def ->
                    if (!def.isCompleted) {
                        def.complete(SocketAckResult(ok = false, error = discMsg))
                    }
                }
                return@on
            }

            val playersArr = obj.optJSONArray("players") ?: obj.optJSONArray("queue")
            val playersList = mutableListOf<String>()
            if (playersArr != null) {
                for (i in 0 until playersArr.length()) {
                    val p = playersArr.opt(i)
                    when (p) {
                        is String -> if (p.isNotBlank()) playersList.add(p)
                        is JSONObject -> p.optString("name", p.optString("username", "")).takeIf { it.isNotBlank() }?.let { playersList.add(it) }
                    }
                }
            }
            val current = _matchmakingState.value
            val qSize = when {
                obj.has("queued") && !obj.isNull("queued") -> obj.optInt("queued", playersList.size)
                obj.has("queueSize") && !obj.isNull("queueSize") -> obj.optInt("queueSize", playersList.size)
                obj.has("count") && !obj.isNull("count") -> obj.optInt("count", playersList.size)
                else -> playersList.size.coerceAtLeast(current.queueSize)
            }
            val reqPlayers = when {
                obj.has("requiredPlayers") && !obj.isNull("requiredPlayers") -> obj.optInt("requiredPlayers", 2)
                obj.has("maxPlayers") && !obj.isNull("maxPlayers") -> obj.optInt("maxPlayers", 4)
                else -> maxOf(2, qSize).coerceAtMost(4)
            }
            val defaultMsg = if (statusStr == "still_searching") {
                "Still searching for real opponents ($qSize / $reqPlayers ready)…"
            } else {
                "Searching for players ($qSize / $reqPlayers ready)…"
            }
            val updated = current.copy(
                isSearching = true,
                tierName = obj.optString("tierName", "").ifBlank { current.tierName },
                queueSize = qSize,
                requiredPlayers = reqPlayers,
                matchedPlayers = playersList,
                statusMessage = obj.optString("message", "").ifBlank { defaultMsg },
                error = null,
                unsupportedOnServer = false
            )
            _matchmakingState.value = updated
            pendingJoinDeferred?.let { def ->
                if (!def.isCompleted) {
                    def.complete(SocketAckResult(ok = true, data = updated))
                }
            }
        }

        s.on("match_found") { args ->
            val obj = parseJsonObject(args.firstOrNull())
            val playersAny = obj?.opt("players")
            if (playersAny is JSONArray) {
                LudoStateParser.parseGameState(obj)?.let { _gameState.value = it }
            }
            val matchedCount = (playersAny as? Number)?.toInt()
                ?: _matchmakingState.value.queueSize.coerceAtLeast(2)
            val done = _matchmakingState.value.copy(
                isSearching = false,
                queueSize = matchedCount,
                requiredPlayers = matchedCount,
                statusMessage = "Match found! Starting game…",
                error = null,
                unsupportedOnServer = false
            )
            _matchmakingState.value = done
            pendingJoinDeferred?.let { def ->
                if (!def.isCompleted) {
                    def.complete(SocketAckResult(ok = true, data = done))
                }
            }
        }

        s.on("matchmaking_cancelled") { args ->
            parseJsonObject(args.firstOrNull())?.let { extractBalance(it) }?.let {
                _balanceUpdates.tryEmit(it)
            }
            val cancelledState = MatchmakingState(isSearching = false)
            _matchmakingState.value = cancelledState
            pendingJoinDeferred?.let { def ->
                if (!def.isCompleted) {
                    def.complete(SocketAckResult(ok = false, error = "Matchmaking was cancelled."))
                }
            }
        }

        s.on("matchmaking_error") { args ->
            val obj = parseJsonObject(args.firstOrNull())
            val err = obj?.optString("error", "")?.ifBlank { obj.optString("message", "") }
                ?: "Matchmaking failed."
            val formatted = AppMessages.formatServerError(err)
            _matchmakingState.value = _matchmakingState.value.copy(
                isSearching = false,
                error = formatted
            )
            pendingJoinDeferred?.let { def ->
                if (!def.isCompleted) {
                    def.complete(SocketAckResult(ok = false, error = formatted))
                }
            }
        }

        s.on("chat") { args ->
            val msg = LudoStateParser.parseChatMessage(args.firstOrNull())
            if (msg != null) {
                _chatMessages.value = (_chatMessages.value + msg).takeLast(120)
            }
        }

        s.on("gift") { args ->
            val gift = LudoStateParser.parseGiftEvent(args.firstOrNull())
            if (gift != null) {
                _giftEvents.tryEmit(gift)
                val notice = ChatMessage(
                    id = "gift_${gift.id}",
                    sender = gift.sender,
                    text = "Sent ${gift.icon} ${gift.giftName}!",
                    timestampMillis = gift.timestampMillis,
                    isGiftNotice = true
                )
                _chatMessages.value = (_chatMessages.value + notice).takeLast(120)
            }
        }

        s.on("notification") { args ->
            _notificationSignals.tryEmit(Unit)
            val rawStr = when (val first = args.firstOrNull()) {
                is JSONObject -> first.toString()
                is String -> first
                else -> null
            }
            if (!rawStr.isNullOrBlank()) {
                LudoJsonParsers.parseSingleNotificationRaw(rawStr)?.let {
                    _liveNotifications.tryEmit(it)
                }
            }
        }

        s.on("support_message") { args ->
            val obj = parseJsonObject(args.firstOrNull())
            val threadId = obj?.opt("threadId")?.toString()?.takeIf { it.isNotBlank() && it != "null" }
                ?: obj?.optString("thread_id", "")?.ifBlank { null }
            _supportSignals.tryEmit(threadId)
            _notificationSignals.tryEmit(Unit)
        }

        s.on("support_reply") { args ->
            val obj = parseJsonObject(args.firstOrNull())
            val threadId = obj?.opt("threadId")?.toString()?.takeIf { it.isNotBlank() && it != "null" }
                ?: obj?.optString("thread_id", "")?.ifBlank { null }
            _supportSignals.tryEmit(threadId)
            _notificationSignals.tryEmit(Unit)
        }

        s.on("support_closed") { args ->
            val obj = parseJsonObject(args.firstOrNull())
            val threadId = obj?.opt("threadId")?.toString()?.takeIf { it.isNotBlank() && it != "null" }
            _supportSignals.tryEmit(threadId)
            _notificationSignals.tryEmit(Unit)
        }
    }

    fun manualReconnect() {
        val token = activeToken ?: return
        val s = socket
        if (s != null) {
            _connectionStatus.value = SocketConnectionStatus.RECONNECTING
            _lastError.value = null
            s.connect()
        } else {
            connect(token)
        }
    }

    fun disconnect(clearRoomState: Boolean = true) {
        disconnectInternal(clearState = clearRoomState)
    }

    fun clearRoomData() {
        _gameState.value = null
        _chatMessages.value = emptyList()
        _matchmakingState.value = MatchmakingState()
    }

    private fun disconnectInternal(clearState: Boolean) {
        pendingJoinDeferred?.let { def ->
            if (!def.isCompleted) {
                def.complete(SocketAckResult(ok = false, error = "Disconnected from server."))
            }
        }
        pendingJoinDeferred = null
        socket?.let {
            it.off()
            it.disconnect()
        }
        socket = null
        activeToken = null
        _connectionStatus.value = SocketConnectionStatus.DISCONNECTED
        if (clearState) {
            _gameState.value = null
            _chatMessages.value = emptyList()
            _matchmakingState.value = MatchmakingState()
        }
    }

    suspend fun joinMatchmaking(
        tierId: Int,
        tierName: String,
        feeValue: Double,
        playerCount: Int = 2
    ): SocketAckResult<MatchmakingState> {
        val clampedPlayers = playerCount.coerceIn(2, 4)
        val s = socket
        if (s == null || !s.connected()) {
            val err = "Not connected to the matchmaking server."
            _matchmakingState.value = MatchmakingState(
                isSearching = false,
                tierId = tierId,
                tierName = tierName,
                entryFee = feeValue.roundToLong(),
                entryFeeValue = feeValue,
                requiredPlayers = clampedPlayers,
                error = err
            )
            return SocketAckResult(ok = false, error = err)
        }

        _matchmakingState.value = MatchmakingState(
            isSearching = true,
            tierId = tierId,
            tierName = tierName,
            entryFee = feeValue.roundToLong(),
            entryFeeValue = feeValue,
            requiredPlayers = clampedPlayers,
            statusMessage = "Joining $tierName (${clampedPlayers}P) matchmaking queue…"
        )

        val payload = JSONObject()
            .put("tierId", tierId)
            .put("playerCount", clampedPlayers)

        val deferred = CompletableDeferred<SocketAckResult<MatchmakingState>>()
        pendingJoinDeferred = deferred
        val ack = Ack { ackArgs ->
            if (!deferred.isCompleted) {
                val obj = parseJsonObject(ackArgs.firstOrNull())
                if (obj == null) {
                    deferred.complete(
                        SocketAckResult(
                            ok = false,
                            error = "Automatic matchmaking returned an invalid response from the server.",
                            isUnsupported = true
                        )
                    )
                } else {
                    val ok = if (obj.has("ok")) obj.optBoolean("ok", true) else !obj.has("error")
                    val err = obj.optString("error", "").ifBlank { obj.optString("message", "") }
                    extractBalance(obj)?.let { _balanceUpdates.tryEmit(it) }

                    val parsedState = LudoStateParser.parseGameState(obj)
                    if (parsedState != null) {
                        _gameState.value = parsedState
                    }
                    if (ok) {
                        val playersArr = obj.optJSONArray("players") ?: obj.optJSONArray("queue")
                        val playersList = mutableListOf<String>()
                        if (playersArr != null) {
                            for (i in 0 until playersArr.length()) {
                                val p = playersArr.opt(i)
                                when (p) {
                                    is String -> if (p.isNotBlank()) playersList.add(p)
                                    is JSONObject -> p.optString("name", p.optString("username", "")).takeIf { it.isNotBlank() }?.let { playersList.add(it) }
                                }
                            }
                        }
                        val qSize = when {
                            obj.has("queued") && !obj.isNull("queued") -> obj.optInt("queued", 1)
                            obj.has("queueSize") && !obj.isNull("queueSize") -> obj.optInt("queueSize", 1)
                            obj.has("count") && !obj.isNull("count") -> obj.optInt("count", 1)
                            playersList.isNotEmpty() -> playersList.size
                            else -> 1
                        }
                        val reqPlayers = when {
                            obj.has("requiredPlayers") && !obj.isNull("requiredPlayers") -> obj.optInt("requiredPlayers", clampedPlayers)
                            obj.has("maxPlayers") && !obj.isNull("maxPlayers") -> obj.optInt("maxPlayers", clampedPlayers)
                            else -> clampedPlayers
                        }.coerceIn(2, 4)
                        val nextState = _matchmakingState.value.copy(
                            isSearching = parsedState?.isPlaying != true,
                            queueSize = qSize,
                            requiredPlayers = reqPlayers,
                            matchedPlayers = if (playersList.isNotEmpty()) playersList else _matchmakingState.value.matchedPlayers,
                            statusMessage = obj.optString("message", "").ifBlank {
                                "Searching for ${reqPlayers}P match ($qSize / $reqPlayers ready)…"
                            },
                            error = null,
                            unsupportedOnServer = false
                        )
                        _matchmakingState.value = nextState
                        deferred.complete(SocketAckResult(ok = true, data = nextState))
                    } else {
                        val formatted = AppMessages.formatServerError(err)
                        _matchmakingState.value = _matchmakingState.value.copy(
                            isSearching = false,
                            error = formatted
                        )
                        deferred.complete(SocketAckResult(ok = false, error = formatted))
                    }
                }
            }
        }

        try {
            s.emit("matchmaking_join", arrayOf<Any?>(payload), ack)
        } catch (e: Exception) {
            pendingJoinDeferred = null
            val formatted = AppMessages.formatServerError(e.localizedMessage)
            _matchmakingState.value = _matchmakingState.value.copy(isSearching = false, error = formatted)
            return SocketAckResult(ok = false, error = formatted)
        }

        val result = withTimeoutOrNull(8000L) { deferred.await() }
        if (pendingJoinDeferred === deferred) {
            pendingJoinDeferred = null
        }
        return if (result != null) {
            result
        } else {
            val msg = "The live server at ${AppConfig.SERVER_URL} did not acknowledge 'matchmaking_join'. Please check your connection and try again."
            _matchmakingState.value = _matchmakingState.value.copy(
                isSearching = false,
                error = msg,
                unsupportedOnServer = true
            )
            SocketAckResult(ok = false, error = msg, isUnsupported = true)
        }
    }

    suspend fun cancelMatchmaking(): SocketAckResult<Double?> {
        val prev = _matchmakingState.value
        val wasSearching = prev.isSearching && !prev.unsupportedOnServer
        pendingJoinDeferred?.let { def ->
            if (!def.isCompleted) {
                def.complete(SocketAckResult(ok = false, error = "Matchmaking cancelled."))
            }
        }
        pendingJoinDeferred = null
        val s = socket
        _matchmakingState.value = MatchmakingState(isSearching = false)
        if (s == null || !s.connected()) {
            return SocketAckResult(ok = true, data = null)
        }
        if (!wasSearching) {
            runCatching { s.emit("matchmaking_cancel") }
            return SocketAckResult(ok = true, data = null)
        }
        return emitWithAck(
            event = "matchmaking_cancel",
            args = emptyArray(),
            timeoutMs = 3500L
        ) { ackArgs ->
            val obj = parseJsonObject(ackArgs.firstOrNull())
            val coins = obj?.let { extractBalance(it) }
            if (coins != null) _balanceUpdates.tryEmit(coins)
            SocketAckResult(ok = true, data = coins)
        }
    }

    // Internal reconnection helper only — never exposed as manual Join Room UI
    suspend fun reconnectInternalRoom(code: String): SocketAckResult<GameState?> {
        val s = socket
        if (s == null || !s.connected()) {
            return SocketAckResult(ok = false, error = "Not connected to server.")
        }
        val normalized = code.trim().uppercase()
        val payload = JSONObject().put("code", normalized)
        return emitWithAck(
            event = "join_room",
            args = arrayOf<Any?>(payload)
        ) { ackArgs ->
            val obj = parseJsonObject(ackArgs.firstOrNull())
            if (obj == null) {
                SocketAckResult(ok = false, error = "Unable to restore active match.")
            } else {
                val ok = if (obj.has("ok")) obj.optBoolean("ok", true) else !obj.has("error")
                val err = obj.optString("error", "").ifBlank { obj.optString("message", "") }
                val parsedState = LudoStateParser.parseGameState(obj)
                if (parsedState != null) {
                    _gameState.value = parsedState
                }
                if (ok) SocketAckResult(ok = true, data = parsedState)
                else SocketAckResult(ok = false, error = AppMessages.formatServerError(err))
            }
        }
    }

    suspend fun leaveRoom(): SocketAckResult<Unit> {
        val s = socket
        if (s == null || !s.connected()) {
            return SocketAckResult(ok = true, data = Unit)
        }
        return emitWithAck(
            event = "leave_room",
            args = arrayOf<Any?>(null),
            timeoutMs = 3000L
        ) { ackArgs ->
            parseBooleanAck(ackArgs, defaultOk = true)
        }
    }

    fun rollDice(): SocketAckResult<Unit> {
        val s = socket
        if (s == null || !s.connected()) {
            return SocketAckResult(ok = false, error = "Not connected to server.")
        }
        return runCatching {
            s.emit("roll_dice")
            SocketAckResult(ok = true, data = Unit)
        }.getOrElse { e ->
            SocketAckResult(ok = false, error = AppMessages.formatServerError(e.localizedMessage))
        }
    }

    fun moveToken(tokenIndex: Int): SocketAckResult<Unit> {
        val s = socket
        if (s == null || !s.connected()) {
            return SocketAckResult(ok = false, error = "Not connected to server.")
        }
        return runCatching {
            s.emit("move_token", tokenIndex)
            SocketAckResult(ok = true, data = Unit)
        }.getOrElse { e ->
            SocketAckResult(ok = false, error = AppMessages.formatServerError(e.localizedMessage))
        }
    }

    fun sendChat(text: String): SocketAckResult<Unit> {
        val s = socket
        if (s == null || !s.connected()) {
            return SocketAckResult(ok = false, error = "Cannot send message while disconnected.")
        }
        return runCatching {
            s.emit("chat", text.trim())
            SocketAckResult(ok = true, data = Unit)
        }.getOrElse { e ->
            SocketAckResult(ok = false, error = AppMessages.formatServerError(e.localizedMessage))
        }
    }

    suspend fun joinSupportThread(threadId: String): SocketAckResult<Unit> {
        val s = socket
        if (s == null || !s.connected()) {
            return SocketAckResult(ok = false, error = "Not connected to server.")
        }
        val idVal: Any = threadId.trim().toLongOrNull() ?: threadId.trim()
        val payload = JSONObject().put("threadId", idVal)
        return emitWithAck(
            event = "support_join_thread",
            args = arrayOf<Any?>(payload),
            timeoutMs = 4000L
        ) { ackArgs ->
            parseBooleanAck(ackArgs, defaultOk = true)
        }
    }

    suspend fun sendGift(giftId: String): SocketAckResult<Double?> {
        val s = socket
        if (s == null || !s.connected()) {
            return SocketAckResult(ok = false, error = "Not connected to server.")
        }
        val idVal: Any = giftId.trim().toLongOrNull() ?: giftId.trim()
        val payload = JSONObject().put("giftId", idVal)
        return emitWithAck(event = "send_gift", args = arrayOf<Any?>(payload)) { ackArgs ->
            val obj = parseJsonObject(ackArgs.firstOrNull())
            if (obj == null) {
                SocketAckResult(ok = false, error = "No acknowledgment received for gift.")
            } else {
                val ok = obj.optBoolean("ok", false)
                if (ok) {
                    val coins = extractBalance(obj)
                    if (coins != null) _balanceUpdates.tryEmit(coins)
                    SocketAckResult(ok = true, data = coins)
                } else {
                    val err = obj.optString("error", "").ifBlank { obj.optString("message", "") }
                    SocketAckResult(ok = false, error = AppMessages.formatServerError(err))
                }
            }
        }
    }

    private fun extractBalance(obj: JSONObject): Double? = when {
        obj.has("balance") && !obj.isNull("balance") ->
            obj.optDouble("balance", Double.NaN).takeIf { !it.isNaN() }
        obj.has("coins") && !obj.isNull("coins") ->
            obj.optDouble("coins", Double.NaN).takeIf { !it.isNaN() }
        else -> null
    }

    private fun parseJsonObject(raw: Any?): JSONObject? = when (raw) {
        is JSONObject -> raw
        is String -> runCatching { JSONObject(raw) }.getOrNull()
        else -> null
    }

    private fun parseBooleanAck(ackArgs: Array<Any?>, defaultOk: Boolean): SocketAckResult<Unit> {
        val first = ackArgs.firstOrNull() ?: return SocketAckResult(ok = defaultOk, data = Unit)
        val obj = parseJsonObject(first) ?: return SocketAckResult(ok = defaultOk, data = Unit)
        val ok = if (obj.has("ok")) obj.optBoolean("ok", defaultOk) else !obj.has("error")
        return if (ok) {
            SocketAckResult(ok = true, data = Unit)
        } else {
            val err = obj.optString("error", "").ifBlank { obj.optString("message", "") }
            SocketAckResult(ok = false, error = AppMessages.formatServerError(err))
        }
    }

    private suspend fun <T> emitWithAck(
        event: String,
        args: Array<Any?>,
        timeoutMs: Long = 10_000L,
        parser: (Array<Any?>) -> SocketAckResult<T>
    ): SocketAckResult<T> {
        val s = socket ?: return SocketAckResult(ok = false, error = "Not connected to server.")
        val deferred = CompletableDeferred<SocketAckResult<T>>()
        val ack = Ack { ackArgs ->
            if (!deferred.isCompleted) {
                deferred.complete(parser(ackArgs))
            }
        }
        try {
            s.emit(event, args, ack)
        } catch (e: Exception) {
            return SocketAckResult(ok = false, error = AppMessages.formatServerError(e.localizedMessage))
        }

        return withTimeoutOrNull(timeoutMs) {
            deferred.await()
        } ?: SocketAckResult(
            ok = false,
            error = "Server timed out. Please try again."
        )
    }
}

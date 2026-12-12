package com.example.ui

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppConfig
import com.example.core.LudoSoundEngine
import com.example.data.local.SessionStore
import com.example.data.model.ApiResult
import com.example.data.model.AppMessages
import com.example.data.model.ChatMessage
import com.example.data.model.DepositRequest
import com.example.data.model.GameState
import com.example.data.model.GiftEvent
import com.example.data.model.GiftItem
import com.example.data.model.MatchmakingState
import com.example.data.model.ReferralOverview
import com.example.data.model.RegisterRequest
import com.example.data.model.ServerNotificationDto
import com.example.data.model.SocketConnectionStatus
import com.example.data.model.SupportMessageDto
import com.example.data.model.SupportThreadDto
import com.example.data.model.TierDto
import com.example.data.model.UserDto
import com.example.data.model.WalletOverview
import com.example.data.model.WalletTransactionDto
import com.example.data.model.WithdrawRequest
import com.example.data.remote.LudoApiClient
import com.example.data.remote.LudoSocketManager
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToLong

sealed interface SplashUiState {
    data object Loading : SplashUiState
    data object Authenticated : SplashUiState
    data object Unauthenticated : SplashUiState
    data class ServerUnavailable(val message: String) : SplashUiState
}

sealed interface NavigationEvent {
    data object ToLogin : NavigationEvent
    data object ToHome : NavigationEvent
    data class ToGame(val code: String) : NavigationEvent
}

data class AppUiState(
    val splashState: SplashUiState = SplashUiState.Loading,
    val currentUser: UserDto? = null,
    val token: String? = null,
    val savedRoomCode: String? = null,
    val isAuthSubmitting: Boolean = false,
    val authError: String? = null,
    val forgotPasswordInfo: String? = null,
    val isRefreshingProfile: Boolean = false,
    val tiers: List<TierDto> = emptyList(),
    val isTiersLoading: Boolean = false,
    val tiersError: String? = null,
    val isMatchmakingActionLoading: Boolean = false,
    val matchmakingError: String? = null,
    val selectedTierId: Int? = null,
    val selectedPlayerCount: Int = 2,
    val isDiceRolling: Boolean = false,
    val isTokenMoving: Boolean = false,
    val isSendingChat: Boolean = false,
    val isSendingGift: Boolean = false,
    val giftActionError: String? = null,
    val giftCatalog: List<GiftItem> = emptyList(),
    val isGiftsLoading: Boolean = false,
    val giftsLoadError: String? = null,
    val activeGiftOverlay: GiftEvent? = null,
    val walletOverview: WalletOverview? = null,
    val isWalletOverviewLoading: Boolean = false,
    val isWalletLoading: Boolean = false,
    val isWalletSubmitting: Boolean = false,
    val walletTransactions: List<WalletTransactionDto> = emptyList(),
    val walletError: String? = null,
    val walletActionMessage: String? = null,
    val walletSubmitSuccessTick: Int = 0,
    val referralOverview: ReferralOverview? = null,
    val isReferralLoading: Boolean = false,
    val referralError: String? = null,
    val notifications: List<ServerNotificationDto> = emptyList(),
    val isNotificationsLoading: Boolean = false,
    val notificationsError: String? = null,
    val supportThreads: List<SupportThreadDto> = emptyList(),
    val isSupportThreadsLoading: Boolean = false,
    val supportThreadsError: String? = null,
    val isCreatingSupportThread: Boolean = false,
    val supportCreateError: String? = null,
    val activeSupportThreadId: String? = null,
    val supportMessages: List<SupportMessageDto> = emptyList(),
    val isSupportMessagesLoading: Boolean = false,
    val supportMessagesError: String? = null,
    val isSendingSupportMessage: Boolean = false,
    val supportSendError: String? = null,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val micEnabled: Boolean = false,
    val speakerEnabled: Boolean = true,
    val micPermissionDenied: Boolean = false,
    val snackbarMessage: String? = null
) {
    val unreadNotificationCount: Int
        get() = notifications.count { !it.isRead }

    val unreadSupportCount: Int
        get() = supportThreads.sumOf { it.unreadCount }
}

class LudoAppViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionStore = SessionStore(application)
    private val apiClient = LudoApiClient()
    private val socketManager = LudoSocketManager()
    private val soundEngine = LudoSoundEngine(application)

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    val socketStatus: StateFlow<SocketConnectionStatus> = socketManager.connectionStatus
    val socketError: StateFlow<String?> = socketManager.lastError
    val gameState: StateFlow<GameState?> = socketManager.gameState
    val matchmakingState: StateFlow<MatchmakingState> = socketManager.matchmakingState
    val chatMessages: StateFlow<List<ChatMessage>> = socketManager.chatMessages

    private val _navEvents = MutableSharedFlow<NavigationEvent>(extraBufferCapacity = 8)
    val navEvents: SharedFlow<NavigationEvent> = _navEvents.asSharedFlow()

    private var lastObservedStatus: SocketConnectionStatus? = null
    private var lastObservedRoomStatus: String? = null
    private var hadNetworkLoss: Boolean = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        observePreferences()
        observeSocketEvents()
        registerNetworkObserver()
        checkStartupSession()
    }

    private fun registerNetworkObserver() {
        val ctx = getApplication<Application>()
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (hadNetworkLoss) {
                    hadNetworkLoss = false
                    viewModelScope.launch {
                        val token = _uiState.value.token
                        if (!token.isNullOrBlank()) {
                            reconnectSocket()
                            refreshProfile()
                            loadWallet()
                            loadHistory(force = true)
                        }
                    }
                }
            }

            override fun onLost(network: Network) {
                hadNetworkLoss = true
            }
        }
        networkCallback = callback
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                cm.registerDefaultNetworkCallback(callback)
            } else {
                val req = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                cm.registerNetworkCallback(req, callback)
            }
        }
    }

    private fun observePreferences() {
        viewModelScope.launch {
            sessionStore.sessionFlow.collect { stored ->
                _uiState.update {
                    val existing = it.currentUser
                    val hydratedUser = when {
                        existing != null -> existing.copy(
                            email = existing.email ?: stored.email,
                            referralCode = existing.referralCode ?: stored.referralCode
                        )
                        stored.username != null -> UserDto(
                            username = stored.username,
                            email = stored.email,
                            coins = 0L,
                            referralCode = stored.referralCode,
                            coinsValue = 0.0
                        )
                        else -> null
                    }
                    it.copy(
                        token = stored.token,
                        savedRoomCode = stored.currentRoomCode,
                        soundEnabled = stored.soundEnabled,
                        vibrationEnabled = stored.vibrationEnabled,
                        reducedMotion = stored.reducedMotion,
                        currentUser = hydratedUser
                    )
                }
            }
        }
    }

    private fun observeSocketEvents() {
        viewModelScope.launch {
            socketManager.authRejected.collect { msg ->
                sessionStore.clearSession()
                _uiState.update {
                    it.copy(
                        currentUser = null,
                        token = null,
                        savedRoomCode = null,
                        walletOverview = null,
                        notifications = emptyList(),
                        supportThreads = emptyList(),
                        supportMessages = emptyList(),
                        snackbarMessage = msg
                    )
                }
                _navEvents.tryEmit(NavigationEvent.ToLogin)
            }
        }

        viewModelScope.launch {
            socketManager.balanceUpdates.collect { newCoins ->
                val rounded = newCoins.roundToLong()
                _uiState.update { state ->
                    state.copy(
                        currentUser = state.currentUser?.copy(coins = rounded, coinsValue = newCoins),
                        walletOverview = state.walletOverview?.copy(balance = rounded, balanceValue = newCoins)
                    )
                }
            }
        }

        viewModelScope.launch {
            socketManager.giftEvents.collect { gift ->
                _uiState.update { it.copy(activeGiftOverlay = gift) }
                delay(3200L)
                _uiState.update { state ->
                    if (state.activeGiftOverlay?.id == gift.id) state.copy(activeGiftOverlay = null) else state
                }
            }
        }

        viewModelScope.launch {
            socketManager.notificationSignals.collect {
                loadNotifications(silent = true)
                loadSupportThreads(silent = true)
            }
        }

        viewModelScope.launch {
            socketManager.liveNotifications.collect { notif ->
                val text = listOf(notif.title, notif.body).filter { it.isNotBlank() }.joinToString(": ")
                if (text.isNotBlank()) {
                    _uiState.update { it.copy(snackbarMessage = text) }
                }
            }
        }

        viewModelScope.launch {
            socketManager.supportSignals.collect { signaledThreadId ->
                loadSupportThreads(silent = true)
                val activeId = _uiState.value.activeSupportThreadId
                if (!activeId.isNullOrBlank() && (signaledThreadId == null || signaledThreadId == activeId)) {
                    loadSupportMessages(activeId, silent = true, markRead = true)
                }
            }
        }

        viewModelScope.launch {
            socketManager.connectionStatus.collect { status ->
                if (lastObservedStatus != status) {
                    if (lastObservedStatus != SocketConnectionStatus.CONNECTED &&
                        status == SocketConnectionStatus.CONNECTED
                    ) {
                        val activeThread = _uiState.value.activeSupportThreadId
                        if (!activeThread.isNullOrBlank()) {
                            socketManager.joinSupportThread(activeThread)
                        }
                        val savedCode = _uiState.value.savedRoomCode
                        if (!savedCode.isNullOrBlank() && gameState.value?.isFinished != true) {
                            val res = socketManager.reconnectInternalRoom(savedCode)
                            if (!res.ok) {
                                sessionStore.saveRoomCode(null)
                                _uiState.update { it.copy(savedRoomCode = null) }
                            }
                        }
                        loadNotifications(silent = true)
                        loadSupportThreads(silent = true)
                    }
                    lastObservedStatus = status
                }
            }
        }

        viewModelScope.launch {
            socketManager.gameState.collect { state ->
                if (state != null) {
                    if (state.isFinished) {
                        sessionStore.saveRoomCode(null)
                        _uiState.update { it.copy(savedRoomCode = null) }
                    } else {
                        sessionStore.saveRoomCode(state.code)
                    }
                    val prevStatus = lastObservedRoomStatus
                    if (prevStatus != state.status) {
                        if (state.isPlaying) {
                            triggerHaptic(durationMs = 55L)
                            _navEvents.tryEmit(NavigationEvent.ToGame(state.code))
                        }
                        if (state.isFinished) {
                            refreshProfile()
                            loadWallet()
                            loadHistory(force = true)
                            loadNotifications(silent = true)
                        }
                        lastObservedRoomStatus = state.status
                    }
                } else {
                    lastObservedRoomStatus = null
                }
            }
        }
    }

    fun onAppForegrounded() {
        val token = _uiState.value.token ?: return
        viewModelScope.launch {
            val status = socketStatus.value
            if (status == SocketConnectionStatus.DISCONNECTED || status == SocketConnectionStatus.RECONNECTING) {
                socketManager.connect(token)
            } else if (status == SocketConnectionStatus.CONNECTED) {
                val savedCode = _uiState.value.savedRoomCode
                if (!savedCode.isNullOrBlank() && gameState.value?.isFinished != true) {
                    val res = socketManager.reconnectInternalRoom(savedCode)
                    if (!res.ok) {
                        sessionStore.saveRoomCode(null)
                        _uiState.update { it.copy(savedRoomCode = null) }
                    }
                }
            }
            loadNotifications(silent = true)
        }
    }

    fun checkStartupSession() {
        viewModelScope.launch {
            _uiState.update { it.copy(splashState = SplashUiState.Loading) }
            val minAnimJob = async { delay(AppConfig.SPLASH_MIN_DURATION_MS) }
            val stored = sessionStore.getSnapshot()
            val token = stored.token

            if (token.isNullOrBlank()) {
                minAnimJob.await()
                _uiState.update { it.copy(splashState = SplashUiState.Unauthenticated) }
                return@launch
            }

            val meResult = apiClient.getMe(token)
            minAnimJob.await()

            when (meResult) {
                is ApiResult.Success -> {
                    val user = UserDto(
                        username = meResult.data.username,
                        email = meResult.data.email ?: stored.email,
                        coins = meResult.data.coins,
                        referralCode = meResult.data.referralCode ?: stored.referralCode,
                        coinsValue = meResult.data.coinsValue
                    )
                    sessionStore.saveAuth(
                        token = token,
                        username = user.username,
                        email = user.email,
                        referralCode = user.referralCode
                    )
                    socketManager.connect(token)
                    _uiState.update {
                        it.copy(
                            currentUser = user,
                            token = token,
                            splashState = SplashUiState.Authenticated
                        )
                    }
                    loadTiers()
                    loadWallet()
                    loadReferral(silent = true)
                    loadHistory()
                    loadNotifications(silent = true)
                    loadSupportThreads(silent = true)
                }
                is ApiResult.Error -> {
                    if (meResult.isAuthError) {
                        sessionStore.clearSession()
                        _uiState.update {
                            it.copy(
                                currentUser = null,
                                token = null,
                                savedRoomCode = null,
                                splashState = SplashUiState.Unauthenticated,
                                authError = meResult.message
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(splashState = SplashUiState.ServerUnavailable(meResult.message))
                        }
                    }
                }
            }
        }
    }

    fun proceedToLoginFromSplash() {
        _uiState.update { it.copy(splashState = SplashUiState.Unauthenticated) }
    }

    fun login(username: String, password: String) {
        val trimmed = username.trim()
        val validationError = when {
            trimmed.isEmpty() -> "Please enter your username."
            password.isEmpty() -> "Please enter your password."
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(authError = validationError) }
            return
        }

        if (_uiState.value.isAuthSubmitting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthSubmitting = true, authError = null) }
            when (val res = apiClient.login(trimmed, password)) {
                is ApiResult.Success -> {
                    val auth = res.data
                    sessionStore.saveAuth(
                        token = auth.token,
                        username = auth.user.username,
                        email = auth.user.email,
                        referralCode = auth.user.referralCode
                    )
                    socketManager.connect(auth.token)
                    _uiState.update {
                        it.copy(
                            isAuthSubmitting = false,
                            currentUser = auth.user,
                            token = auth.token,
                            authError = null
                        )
                    }
                    loadTiers()
                    loadWallet()
                    loadReferral(silent = true)
                    loadHistory()
                    loadNotifications(silent = true)
                    loadSupportThreads(silent = true)
                    _navEvents.tryEmit(NavigationEvent.ToHome)
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isAuthSubmitting = false, authError = res.message)
                    }
                }
            }
        }
    }

    fun register(
        username: String,
        email: String,
        password: String,
        confirmPassword: String,
        referralCode: String
    ) {
        val cleanUsername = username.trim()
        val cleanEmail = email.trim().lowercase()
        val cleanReferral = referralCode.trim().uppercase()

        val validationError = when {
            !AppMessages.isValidUsername(cleanUsername) ->
                "Username must be 3–20 characters (letters, numbers, or _)."
            !AppMessages.isValidEmail(cleanEmail) ->
                "Please enter a valid email address."
            !AppMessages.isValidPassword(password) ->
                "Password must be between 6 and 72 characters."
            password != confirmPassword ->
                "Password and confirm password do not match."
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(authError = validationError) }
            return
        }

        if (_uiState.value.isAuthSubmitting) return

        val request = RegisterRequest(
            username = cleanUsername,
            email = cleanEmail,
            password = password,
            confirmPassword = confirmPassword,
            referral = cleanReferral.ifEmpty { null }
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isAuthSubmitting = true, authError = null) }
            when (val res = apiClient.register(request)) {
                is ApiResult.Success -> {
                    val auth = res.data
                    sessionStore.saveAuth(
                        token = auth.token,
                        username = auth.user.username,
                        email = auth.user.email ?: cleanEmail,
                        referralCode = auth.user.referralCode
                    )
                    socketManager.connect(auth.token)
                    _uiState.update {
                        it.copy(
                            isAuthSubmitting = false,
                            currentUser = auth.user.copy(email = auth.user.email ?: cleanEmail),
                            token = auth.token,
                            authError = null,
                            snackbarMessage = if (auth.user.coinsValue > 0.0) {
                                "Welcome! ${AppMessages.formatTaka(auth.user.coinsValue)} signup bonus credited to your wallet."
                            } else {
                                it.snackbarMessage
                            }
                        )
                    }
                    loadTiers()
                    loadWallet()
                    loadReferral(silent = true)
                    loadHistory()
                    loadNotifications(silent = true)
                    loadSupportThreads(silent = true)
                    _navEvents.tryEmit(NavigationEvent.ToHome)
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isAuthSubmitting = false, authError = res.message)
                    }
                }
            }
        }
    }

    fun forgotPassword(email: String, onCodeSent: (String) -> Unit) {
        val cleanEmail = email.trim().lowercase()
        if (!AppMessages.isValidEmail(cleanEmail)) {
            _uiState.update { it.copy(authError = "Please enter a valid Gmail or email address.") }
            return
        }
        if (_uiState.value.isAuthSubmitting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthSubmitting = true, authError = null, forgotPasswordInfo = null) }
            when (val res = apiClient.forgotPassword(cleanEmail)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isAuthSubmitting = false,
                            authError = null,
                            forgotPasswordInfo = res.data
                        )
                    }
                    onCodeSent(cleanEmail)
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isAuthSubmitting = false, authError = res.message)
                    }
                }
            }
        }
    }

    fun resetPassword(
        email: String,
        code: String,
        newPassword: String,
        confirmPassword: String,
        onResetSuccess: () -> Unit
    ) {
        val cleanEmail = email.trim().lowercase()
        val cleanCode = code.trim()
        val validationError = when {
            !AppMessages.isValidEmail(cleanEmail) ->
                "Please enter a valid email address."
            !Regex("^\\d{6}$").matches(cleanCode) ->
                "Enter the 6-digit verification code from your email."
            !AppMessages.isValidPassword(newPassword) ->
                "New password must be between 6 and 72 characters."
            newPassword != confirmPassword ->
                "New password and confirm password do not match."
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(authError = validationError) }
            return
        }
        if (_uiState.value.isAuthSubmitting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthSubmitting = true, authError = null) }
            when (val res = apiClient.resetPassword(cleanEmail, cleanCode, newPassword, confirmPassword)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isAuthSubmitting = false,
                            authError = null,
                            forgotPasswordInfo = null,
                            snackbarMessage = res.data
                        )
                    }
                    onResetSuccess()
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isAuthSubmitting = false, authError = res.message)
                    }
                }
            }
        }
    }

    fun clearAuthError() {
        _uiState.update { it.copy(authError = null) }
    }

    fun setSelectedPlayerCount(count: Int) {
        _uiState.update { it.copy(selectedPlayerCount = count.coerceIn(2, 4)) }
    }

    fun clearMatchmakingError() {
        _uiState.update { it.copy(matchmakingError = null) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun clearGiftError() {
        _uiState.update { it.copy(giftActionError = null) }
    }

    fun clearWalletMessages() {
        _uiState.update { it.copy(walletError = null, walletActionMessage = null) }
    }

    fun refreshProfile() {
        val token = _uiState.value.token ?: return
        if (_uiState.value.isRefreshingProfile) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingProfile = true) }
            when (val res = apiClient.getMe(token)) {
                is ApiResult.Success -> {
                    val prevCode = _uiState.value.currentUser?.referralCode
                    val prevEmail = _uiState.value.currentUser?.email
                    val resolvedRef = res.data.referralCode ?: prevCode
                    val resolvedEmail = res.data.email ?: prevEmail
                    sessionStore.saveAuth(
                        token = token,
                        username = res.data.username,
                        email = resolvedEmail,
                        referralCode = resolvedRef
                    )
                    _uiState.update { state ->
                        val user = UserDto(
                            username = res.data.username,
                            email = resolvedEmail,
                            coins = res.data.coins,
                            referralCode = resolvedRef,
                            coinsValue = res.data.coinsValue
                        )
                        state.copy(isRefreshingProfile = false, currentUser = user)
                    }
                }
                is ApiResult.Error -> {
                    if (res.isAuthError) {
                        logoutWithReason(res.message)
                    } else {
                        _uiState.update {
                            it.copy(isRefreshingProfile = false, snackbarMessage = res.message)
                        }
                    }
                }
            }
        }
    }

    fun loadTiers() {
        if (_uiState.value.isTiersLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isTiersLoading = true, tiersError = null) }
            when (val res = apiClient.getTiers()) {
                is ApiResult.Success -> {
                    val validTiers = res.data.filter { it.hasValidCommission }.sortedBy { t -> t.feeValue }
                    _uiState.update {
                        it.copy(
                            isTiersLoading = false,
                            tiers = validTiers,
                            tiersError = null
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isTiersLoading = false, tiersError = res.message)
                    }
                }
            }
        }
    }

    fun loadWallet() {
        val token = _uiState.value.token ?: return
        if (_uiState.value.isWalletOverviewLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isWalletOverviewLoading = true) }
            when (val res = apiClient.getWallet(token)) {
                is ApiResult.Success -> {
                    val data = res.data
                    val resolvedUsername = _uiState.value.currentUser?.username
                    val resolvedEmail = _uiState.value.currentUser?.email
                    val resolvedRef = data.referralCode ?: _uiState.value.currentUser?.referralCode
                    if (!resolvedUsername.isNullOrBlank() && !resolvedRef.isNullOrBlank()) {
                        sessionStore.saveAuth(
                            token = token,
                            username = resolvedUsername,
                            email = resolvedEmail,
                            referralCode = resolvedRef
                        )
                    }
                    _uiState.update { state ->
                        state.copy(
                            isWalletOverviewLoading = false,
                            walletOverview = data,
                            currentUser = state.currentUser?.copy(
                                coins = data.balance,
                                coinsValue = data.balanceValue,
                                referralCode = resolvedRef
                            )
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update { it.copy(isWalletOverviewLoading = false) }
                    if (res.isAuthError) logoutWithReason(res.message)
                }
            }
        }
    }

    fun loadReferral(silent: Boolean = false) {
        val token = _uiState.value.token ?: return
        if (_uiState.value.isReferralLoading) return
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isReferralLoading = true, referralError = null) }
            }
            when (val res = apiClient.getReferral(token)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isReferralLoading = false,
                            referralOverview = res.data,
                            referralError = null
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isReferralLoading = false,
                            referralError = when {
                                res.isEndpointMissing -> null
                                silent && it.referralOverview != null -> null
                                else -> res.message
                            }
                        )
                    }
                    if (res.isAuthError) logoutWithReason(res.message)
                }
            }
        }
    }

    fun loadHistory(force: Boolean = false) {
        val token = _uiState.value.token ?: return
        if (!force && _uiState.value.isWalletLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isWalletLoading = true, walletError = null) }
            when (val res = apiClient.getHistory(token)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isWalletLoading = false,
                            walletTransactions = res.data,
                            walletError = null
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isWalletLoading = false, walletError = res.message)
                    }
                    if (res.isAuthError) logoutWithReason(res.message)
                }
            }
        }
    }

    fun submitDeposit(
        amountText: String,
        method: String,
        senderNumber: String,
        trxId: String
    ) {
        val token = _uiState.value.token ?: return
        val amount = amountText.trim().toDoubleOrNull()
        val cleanSender = AppMessages.normalizePhone(senderNumber)
        val cleanTrx = trxId.trim().uppercase()
        val overview = _uiState.value.walletOverview
        val hasEnabledDepositMethod = overview == null || overview.methods.any { it.enabled }
        val methodInfo = overview?.methods?.firstOrNull { it.name.equals(method, ignoreCase = true) }
        val minDeposit = methodInfo?.minDeposit ?: overview?.minDeposit
        val maxDeposit = methodInfo?.maxDeposit ?: overview?.maxDeposit

        val validationError = when {
            !hasEnabledDepositMethod -> "Deposits are currently unavailable. No payment accounts are configured."
            method.isBlank() -> "Please select a deposit method."
            amount == null || amount <= 0.0 -> "Please enter a valid deposit amount."
            minDeposit != null && amount < minDeposit ->
                "Minimum deposit amount is ${AppMessages.formatTaka(minDeposit)}."
            maxDeposit != null && amount > maxDeposit ->
                "Maximum deposit amount is ${AppMessages.formatTaka(maxDeposit)}."
            !AppMessages.isValidPhone(cleanSender) ->
                "Please enter a valid $method sender number (8–15 digits)."
            !AppMessages.isValidTrxId(cleanTrx) ->
                "TrxID must be 6–20 letters or numbers."
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(walletError = validationError, walletActionMessage = null) }
            return
        }
        if (_uiState.value.isWalletSubmitting) return

        viewModelScope.launch {
            _uiState.update { it.copy(isWalletSubmitting = true, walletError = null, walletActionMessage = null) }
            val req = DepositRequest(
                method = method,
                senderNumber = cleanSender,
                trxId = cleanTrx,
                amount = amount!!
            )
            when (val res = apiClient.submitDeposit(token, req)) {
                is ApiResult.Success -> {
                    val data = res.data
                    _uiState.update { state ->
                        val updatedUser = data.balanceValue?.let { bv ->
                            state.currentUser?.copy(coins = bv.roundToLong(), coinsValue = bv)
                        } ?: state.currentUser
                        val updatedList = data.transaction?.let { listOf(it) + state.walletTransactions }
                            ?: state.walletTransactions
                        state.copy(
                            isWalletSubmitting = false,
                            currentUser = updatedUser,
                            walletTransactions = updatedList,
                            walletActionMessage = data.message,
                            walletError = null,
                            walletSubmitSuccessTick = state.walletSubmitSuccessTick + 1
                        )
                    }
                    loadWallet()
                    loadHistory(force = true)
                    refreshProfile()
                    loadNotifications(silent = true)
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isWalletSubmitting = false,
                            walletError = res.message,
                            walletActionMessage = null
                        )
                    }
                }
            }
        }
    }

    fun submitWithdraw(
        amountText: String,
        method: String,
        number: String
    ) {
        val token = _uiState.value.token ?: return
        val amount = amountText.trim().toDoubleOrNull()
        val cleanNumber = AppMessages.normalizePhone(number)
        val balanceVal = _uiState.value.currentUser?.coinsValue ?: 0.0
        val overview = _uiState.value.walletOverview
        val methodInfo = overview?.methods?.firstOrNull { it.name.equals(method, ignoreCase = true) }
        val minWithdraw = methodInfo?.minWithdraw ?: overview?.minWithdraw
        val maxWithdraw = methodInfo?.maxWithdraw ?: overview?.maxWithdraw

        val validationError = when {
            overview != null && !overview.canWithdraw ->
                overview.withdrawRestriction?.takeIf { it.isNotBlank() }
                    ?: "Withdrawals require an approved deposit first."
            method.isBlank() -> "Please select a withdrawal method."
            amount == null || amount <= 0.0 -> "Please enter a valid withdrawal amount."
            minWithdraw != null && amount < minWithdraw ->
                "Minimum withdrawal amount is ${AppMessages.formatTaka(minWithdraw)}."
            maxWithdraw != null && amount > maxWithdraw ->
                "Maximum withdrawal amount is ${AppMessages.formatTaka(maxWithdraw)}."
            amount > balanceVal ->
                "Insufficient balance. Available balance is ${AppMessages.formatTaka(balanceVal)}."
            !AppMessages.isValidPhone(cleanNumber) ->
                "Please enter a valid $method account number (8–15 digits)."
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(walletError = validationError, walletActionMessage = null) }
            return
        }
        if (_uiState.value.isWalletSubmitting) return

        viewModelScope.launch {
            _uiState.update { it.copy(isWalletSubmitting = true, walletError = null, walletActionMessage = null) }
            val req = WithdrawRequest(
                method = method,
                number = cleanNumber,
                amount = amount!!
            )
            when (val res = apiClient.submitWithdraw(token, req)) {
                is ApiResult.Success -> {
                    val data = res.data
                    _uiState.update { state ->
                        val updatedUser = data.balanceValue?.let { bv ->
                            state.currentUser?.copy(coins = bv.roundToLong(), coinsValue = bv)
                        } ?: state.currentUser
                        val updatedList = data.transaction?.let { listOf(it) + state.walletTransactions }
                            ?: state.walletTransactions
                        state.copy(
                            isWalletSubmitting = false,
                            currentUser = updatedUser,
                            walletTransactions = updatedList,
                            walletActionMessage = data.message,
                            walletError = null,
                            walletSubmitSuccessTick = state.walletSubmitSuccessTick + 1
                        )
                    }
                    loadWallet()
                    loadHistory(force = true)
                    refreshProfile()
                    loadNotifications(silent = true)
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isWalletSubmitting = false,
                            walletError = res.message,
                            walletActionMessage = null
                        )
                    }
                }
            }
        }
    }

    fun startMatchmakingForTier(
        tierId: Int,
        playerCount: Int = _uiState.value.selectedPlayerCount,
        onNavigateToQueue: (Int, Int) -> Unit
    ) {
        if (_uiState.value.isMatchmakingActionLoading || matchmakingState.value.isSearching) return
        val validCount = playerCount.coerceIn(2, 4)

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isMatchmakingActionLoading = true,
                    matchmakingError = null,
                    selectedPlayerCount = validCount
                )
            }

            var verifiedTier = _uiState.value.tiers.firstOrNull { it.id == tierId }
            if (verifiedTier == null) {
                when (val res = apiClient.getTiers()) {
                    is ApiResult.Success -> {
                        val sorted = res.data.filter { it.hasValidCommission }.sortedBy { it.feeValue }
                        _uiState.update { it.copy(tiers = sorted, tiersError = null) }
                        verifiedTier = sorted.firstOrNull { it.id == tierId }
                    }
                    is ApiResult.Error -> {
                        _uiState.update {
                            it.copy(
                                isMatchmakingActionLoading = false,
                                matchmakingError = res.message,
                                snackbarMessage = res.message
                            )
                        }
                        return@launch
                    }
                }
            }

            if (verifiedTier == null || !verifiedTier.hasValidCommission) {
                val msg = "Selected tier is unavailable or missing required admin commission."
                _uiState.update {
                    it.copy(isMatchmakingActionLoading = false, matchmakingError = msg, snackbarMessage = msg)
                }
                return@launch
            }

            val token = _uiState.value.token
            if (token != null && verifiedTier.feeValue > 0.0) {
                when (val meRes = apiClient.getMe(token)) {
                    is ApiResult.Success -> {
                        _uiState.update { state ->
                            state.copy(
                                currentUser = state.currentUser?.copy(
                                    coins = meRes.data.coins,
                                    coinsValue = meRes.data.coinsValue
                                )
                            )
                        }
                    }
                    is ApiResult.Error -> {
                        if (meRes.isAuthError) {
                            _uiState.update { it.copy(isMatchmakingActionLoading = false) }
                            logoutWithReason(meRes.message)
                            return@launch
                        }
                    }
                }
            }

            val balanceVal = _uiState.value.currentUser?.coinsValue ?: 0.0
            if (balanceVal < verifiedTier.feeValue) {
                val msg = "Insufficient balance for ${verifiedTier.name} (${AppMessages.formatTaka(verifiedTier.feeValue)} required, ${AppMessages.formatTaka(balanceVal)} available)."
                _uiState.update {
                    it.copy(
                        isMatchmakingActionLoading = false,
                        matchmakingError = msg,
                        snackbarMessage = msg
                    )
                }
                return@launch
            }

            _uiState.update {
                it.copy(
                    selectedTierId = verifiedTier.id,
                    selectedPlayerCount = validCount,
                    matchmakingError = null
                )
            }

            if (socketStatus.value != SocketConnectionStatus.CONNECTED) {
                ensureSocketConnected()
                withTimeoutOrNull(4000L) {
                    socketStatus.first {
                        it == SocketConnectionStatus.CONNECTED || it == SocketConnectionStatus.AUTH_ERROR
                    }
                }
            }

            socketManager.clearRoomData()
            onNavigateToQueue(verifiedTier.id, validCount)

            val result = socketManager.joinMatchmaking(
                tierId = verifiedTier.id,
                tierName = verifiedTier.name,
                feeValue = verifiedTier.feeValue,
                playerCount = validCount
            )
            _uiState.update {
                it.copy(
                    isMatchmakingActionLoading = false,
                    matchmakingError = if (result.ok) null else result.error
                )
            }
            refreshProfile()
            loadWallet()
        }
    }

    fun resumeSavedMatch(onNavigateToGame: (String) -> Unit) {
        val code = _uiState.value.savedRoomCode ?: return
        viewModelScope.launch {
            val active = gameState.value
            if (active != null && active.code.equals(code, ignoreCase = true) && !active.isFinished) {
                onNavigateToGame(active.code)
                return@launch
            }
            if (socketStatus.value != SocketConnectionStatus.CONNECTED) {
                ensureSocketConnected()
                withTimeoutOrNull(4000L) {
                    socketStatus.first {
                        it == SocketConnectionStatus.CONNECTED || it == SocketConnectionStatus.AUTH_ERROR
                    }
                }
            }
            val res = socketManager.reconnectInternalRoom(code)
            if (res.ok && res.data != null && !res.data.isFinished) {
                onNavigateToGame(res.data.code)
            } else {
                sessionStore.saveRoomCode(null)
                _uiState.update {
                    it.copy(
                        savedRoomCode = null,
                        snackbarMessage = res.error ?: "That match is no longer active."
                    )
                }
            }
        }
    }

    fun cancelMatchmaking(onExitQueue: () -> Unit) {
        viewModelScope.launch {
            val res = socketManager.cancelMatchmaking()
            if (res.data != null) {
                val rounded = res.data.roundToLong()
                _uiState.update { state ->
                    state.copy(
                        currentUser = state.currentUser?.copy(coins = rounded, coinsValue = res.data),
                        walletOverview = state.walletOverview?.copy(balance = rounded, balanceValue = res.data),
                        matchmakingError = null,
                        snackbarMessage = "Matchmaking cancelled. Balance updated."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        matchmakingError = null,
                        snackbarMessage = "Matchmaking search cancelled."
                    )
                }
            }
            refreshProfile()
            loadWallet()
            onExitQueue()
        }
    }

    fun ensureSocketConnected() {
        val token = _uiState.value.token ?: return
        socketManager.connect(token)
    }

    fun reconnectSocket() {
        val token = _uiState.value.token
        if (token.isNullOrBlank()) {
            _navEvents.tryEmit(NavigationEvent.ToLogin)
            return
        }
        socketManager.manualReconnect()
    }

    private val isGameAudioActive: Boolean
        get() = _uiState.value.soundEnabled && _uiState.value.speakerEnabled

    fun playDiceSound() {
        if (isGameAudioActive) soundEngine.playDiceRoll()
    }

    fun playTokenStepSound() {
        if (isGameAudioActive) soundEngine.playTokenStep()
    }

    fun playTokenOutSound() {
        if (isGameAudioActive) soundEngine.playTokenOut()
    }

    fun playCaptureSound() {
        if (isGameAudioActive) soundEngine.playCapture()
    }

    fun playTokenHomeSound() {
        if (isGameAudioActive) soundEngine.playTokenHome()
    }

    fun playYourTurnSound() {
        if (isGameAudioActive) soundEngine.playYourTurn()
    }

    fun playWinSound() {
        if (isGameAudioActive) soundEngine.playWinFanfare()
    }

    fun rollDice() {
        val current = gameState.value
        if (current != null && !current.canCurrentPlayerRoll()) return
        if (_uiState.value.isDiceRolling) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDiceRolling = true) }
            triggerHaptic(35L)
            playDiceSound()
            val result = socketManager.rollDice()
            if (result.ok) {
                delay(280L)
            }
            _uiState.update {
                it.copy(
                    isDiceRolling = false,
                    snackbarMessage = if (!result.ok) result.error else null
                )
            }
        }
    }

    fun moveToken(tokenIndex: Int) {
        val current = gameState.value
        if (current != null && !current.canCurrentPlayerMove()) return
        if (_uiState.value.isTokenMoving) return
        _uiState.update { it.copy(isTokenMoving = true) }
        triggerHaptic(25L)
        val result = socketManager.moveToken(tokenIndex)
        _uiState.update {
            it.copy(
                isTokenMoving = false,
                snackbarMessage = if (!result.ok) result.error else null
            )
        }
    }

    fun sendChat(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _uiState.value.isSendingChat) return
        _uiState.update { it.copy(isSendingChat = true) }
        val result = socketManager.sendChat(trimmed)
        _uiState.update {
            it.copy(
                isSendingChat = false,
                snackbarMessage = if (!result.ok) result.error else null
            )
        }
    }

    fun toggleMicrophone(hasPermission: Boolean) {
        if (!hasPermission) {
            _uiState.update {
                it.copy(
                    micEnabled = false,
                    micPermissionDenied = true,
                    snackbarMessage = "Microphone permission is required to enable voice chat."
                )
            }
            return
        }
        _uiState.update { state ->
            val next = !state.micEnabled
            applyAudioHardwareState(micOn = next, speakerOn = state.speakerEnabled)
            state.copy(
                micEnabled = next,
                micPermissionDenied = false
            )
        }
    }

    fun onMicPermissionResult(granted: Boolean) {
        if (granted) {
            _uiState.update { state ->
                applyAudioHardwareState(micOn = true, speakerOn = state.speakerEnabled)
                state.copy(micEnabled = true, micPermissionDenied = false)
            }
        } else {
            _uiState.update {
                it.copy(
                    micEnabled = false,
                    micPermissionDenied = true,
                    snackbarMessage = "Microphone access denied."
                )
            }
        }
    }

    fun toggleSpeaker() {
        _uiState.update { state ->
            val next = !state.speakerEnabled
            applyAudioHardwareState(micOn = state.micEnabled, speakerOn = next)
            state.copy(speakerEnabled = next)
        }
    }

    private fun applyAudioHardwareState(micOn: Boolean, speakerOn: Boolean) {
        val ctx = getApplication<Application>()
        runCatching {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return@runCatching
            am.isMicrophoneMute = !micOn
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = speakerOn
        }
    }

    fun loadGifts() {
        if (_uiState.value.isGiftsLoading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isGiftsLoading = true, giftsLoadError = null) }
            when (val res = apiClient.getGifts(_uiState.value.token)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isGiftsLoading = false,
                            giftCatalog = res.data,
                            giftsLoadError = null
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isGiftsLoading = false, giftsLoadError = res.message)
                    }
                }
            }
        }
    }

    fun sendGift(gift: GiftItem, onSuccess: () -> Unit) {
        if (_uiState.value.isSendingGift) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingGift = true, giftActionError = null) }
            val res = socketManager.sendGift(gift.id)
            if (res.ok) {
                _uiState.update { state ->
                    val newVal = res.data
                    val updatedUser = newVal?.let {
                        state.currentUser?.copy(coins = it.roundToLong(), coinsValue = it)
                    } ?: state.currentUser
                    val updatedOverview = newVal?.let {
                        state.walletOverview?.copy(balance = it.roundToLong(), balanceValue = it)
                    } ?: state.walletOverview
                    state.copy(
                        isSendingGift = false,
                        currentUser = updatedUser,
                        walletOverview = updatedOverview,
                        giftActionError = null,
                        snackbarMessage = "${gift.icon} ${gift.name} sent successfully!"
                    )
                }
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isSendingGift = false,
                        giftActionError = res.error ?: "Unable to send gift."
                    )
                }
            }
        }
    }

    fun leaveCurrentMatch() {
        viewModelScope.launch {
            val leaveRes = socketManager.leaveRoom()
            sessionStore.saveRoomCode(null)
            socketManager.clearRoomData()
            if (!leaveRes.ok) {
                val token = _uiState.value.token
                socketManager.disconnect(clearRoomState = true)
                if (!token.isNullOrBlank()) {
                    socketManager.connect(token)
                }
            }
            applyAudioHardwareState(micOn = false, speakerOn = true)
            _uiState.update {
                it.copy(
                    savedRoomCode = null,
                    matchmakingError = null,
                    micEnabled = false,
                    speakerEnabled = true,
                    micPermissionDenied = false
                )
            }
            refreshProfile()
            loadWallet()
            loadHistory(force = true)
        }
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch {
            sessionStore.setSoundEnabled(enabled)
        }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            sessionStore.setVibrationEnabled(enabled)
            if (enabled) triggerHaptic(30L)
        }
    }

    fun setReducedMotion(enabled: Boolean) {
        viewModelScope.launch {
            sessionStore.setReducedMotion(enabled)
        }
    }

    fun loadNotifications(silent: Boolean = false) {
        val token = _uiState.value.token ?: return
        if (_uiState.value.isNotificationsLoading) return
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isNotificationsLoading = true, notificationsError = null) }
            }
            when (val res = apiClient.getNotifications(token)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isNotificationsLoading = false,
                            notifications = res.data,
                            notificationsError = null
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isNotificationsLoading = false,
                            notificationsError = if (silent && it.notifications.isNotEmpty()) null else res.message
                        )
                    }
                    if (res.isAuthError) logoutWithReason(res.message)
                }
            }
        }
    }

    fun markNotificationRead(id: String) {
        val token = _uiState.value.token ?: return
        val existing = _uiState.value.notifications.firstOrNull { it.id == id }
        if (existing?.isRead == true) return
        _uiState.update { state ->
            state.copy(
                notifications = state.notifications.map {
                    if (it.id == id) it.copy(isRead = true) else it
                }
            )
        }
        viewModelScope.launch {
            when (val res = apiClient.markNotificationRead(token, id)) {
                is ApiResult.Success -> Unit
                is ApiResult.Error -> {
                    if (res.isAuthError) {
                        logoutWithReason(res.message)
                    } else {
                        _uiState.update { state ->
                            state.copy(
                                notifications = state.notifications.map {
                                    if (it.id == id && existing != null) existing else it
                                },
                                snackbarMessage = res.message
                            )
                        }
                    }
                }
            }
        }
    }

    fun markAllNotificationsRead() {
        val token = _uiState.value.token ?: return
        val previous = _uiState.value.notifications
        if (previous.none { !it.isRead }) return
        _uiState.update { state ->
            state.copy(notifications = state.notifications.map { it.copy(isRead = true) })
        }
        viewModelScope.launch {
            when (val res = apiClient.markAllNotificationsRead(token)) {
                is ApiResult.Success -> Unit
                is ApiResult.Error -> {
                    if (res.isAuthError) {
                        logoutWithReason(res.message)
                    } else {
                        _uiState.update {
                            it.copy(notifications = previous, snackbarMessage = res.message)
                        }
                    }
                }
            }
        }
    }

    fun loadSupportThreads(silent: Boolean = false) {
        val token = _uiState.value.token ?: return
        if (_uiState.value.isSupportThreadsLoading) return
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isSupportThreadsLoading = true, supportThreadsError = null) }
            }
            when (val res = apiClient.getSupportThreads(token)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSupportThreadsLoading = false,
                            supportThreads = res.data,
                            supportThreadsError = null
                        )
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSupportThreadsLoading = false,
                            supportThreadsError = if (silent && it.supportThreads.isNotEmpty()) null else res.message
                        )
                    }
                    if (res.isAuthError) logoutWithReason(res.message)
                }
            }
        }
    }

    fun createSupportThread(
        subject: String,
        message: String,
        onCreated: (String) -> Unit
    ) {
        val token = _uiState.value.token ?: return
        val cleanSubject = subject.trim()
        val cleanMessage = message.trim()
        val validationError = when {
            cleanSubject.length < 3 -> "Please enter a short subject (at least 3 characters)."
            cleanMessage.isEmpty() -> "Please describe your issue or question."
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(supportCreateError = validationError) }
            return
        }
        if (_uiState.value.isCreatingSupportThread) return

        viewModelScope.launch {
            _uiState.update { it.copy(isCreatingSupportThread = true, supportCreateError = null) }
            when (val res = apiClient.createSupportThread(token, cleanSubject)) {
                is ApiResult.Success -> {
                    val created = res.data
                    val initialMsgRes = apiClient.sendSupportMessage(token, created.id, cleanMessage)
                    val initialMsg = (initialMsgRes as? ApiResult.Success)?.data
                    val enrichedThread = created.copy(
                        lastMessage = initialMsg?.body ?: cleanMessage
                    )
                    _uiState.update { state ->
                        val merged = listOf(enrichedThread) + state.supportThreads.filterNot { it.id == created.id }
                        state.copy(
                            isCreatingSupportThread = false,
                            supportCreateError = null,
                            supportThreads = merged
                        )
                    }
                    launch { socketManager.joinSupportThread(created.id) }
                    onCreated(created.id)
                    loadSupportThreads(silent = true)
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isCreatingSupportThread = false, supportCreateError = res.message)
                    }
                    if (res.isAuthError) logoutWithReason(res.message)
                }
            }
        }
    }

    fun openSupportThread(threadId: String) {
        _uiState.update {
            it.copy(
                activeSupportThreadId = threadId,
                supportMessages = if (it.activeSupportThreadId == threadId) it.supportMessages else emptyList(),
                supportMessagesError = null,
                supportSendError = null
            )
        }
        viewModelScope.launch {
            socketManager.joinSupportThread(threadId)
        }
        loadSupportMessages(threadId = threadId, silent = false, markRead = true)
    }

    fun closeActiveSupportThread() {
        _uiState.update { it.copy(activeSupportThreadId = null) }
    }

    fun loadSupportMessages(
        threadId: String,
        silent: Boolean = false,
        markRead: Boolean = false
    ) {
        val token = _uiState.value.token ?: return
        if (!silent && _uiState.value.isSupportMessagesLoading) return
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isSupportMessagesLoading = true, supportMessagesError = null) }
            }
            when (val res = apiClient.getSupportMessages(token, threadId)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        if (state.activeSupportThreadId == null || state.activeSupportThreadId == threadId) {
                            state.copy(
                                isSupportMessagesLoading = false,
                                supportMessages = res.data,
                                supportMessagesError = null
                            )
                        } else {
                            state.copy(isSupportMessagesLoading = false)
                        }
                    }
                    if (markRead) {
                        markSupportThreadRead(threadId)
                    }
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSupportMessagesLoading = false,
                            supportMessagesError = if (silent && it.supportMessages.isNotEmpty()) null else res.message
                        )
                    }
                    if (res.isAuthError) logoutWithReason(res.message)
                }
            }
        }
    }

    fun markSupportThreadRead(threadId: String) {
        val token = _uiState.value.token ?: return
        viewModelScope.launch {
            when (val res = apiClient.markSupportThreadRead(token, threadId)) {
                is ApiResult.Success -> {
                    _uiState.update { state ->
                        state.copy(
                            supportThreads = state.supportThreads.map {
                                if (it.id == threadId) it.copy(unreadCount = 0) else it
                            }
                        )
                    }
                    loadNotifications(silent = true)
                }
                is ApiResult.Error -> {
                    if (res.isAuthError) logoutWithReason(res.message)
                }
            }
        }
    }

    fun sendSupportMessage(
        threadId: String,
        message: String,
        onSent: () -> Unit
    ) {
        val token = _uiState.value.token ?: return
        val cleanMessage = message.trim()
        if (cleanMessage.isEmpty() || _uiState.value.isSendingSupportMessage) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSendingSupportMessage = true, supportSendError = null) }
            when (val res = apiClient.sendSupportMessage(token, threadId, cleanMessage)) {
                is ApiResult.Success -> {
                    val sentMsg = res.data
                    _uiState.update { state ->
                        val updatedMessages = if (sentMsg != null && state.supportMessages.none { it.id == sentMsg.id }) {
                            state.supportMessages + sentMsg
                        } else {
                            state.supportMessages
                        }
                        state.copy(
                            isSendingSupportMessage = false,
                            supportSendError = null,
                            supportMessages = updatedMessages
                        )
                    }
                    onSent()
                    loadSupportMessages(threadId = threadId, silent = true, markRead = false)
                    loadSupportThreads(silent = true)
                }
                is ApiResult.Error -> {
                    _uiState.update {
                        it.copy(isSendingSupportMessage = false, supportSendError = res.message)
                    }
                    if (res.isAuthError) logoutWithReason(res.message)
                }
            }
        }
    }

    fun clearSupportErrors() {
        _uiState.update {
            it.copy(
                supportCreateError = null,
                supportMessagesError = null,
                supportSendError = null
            )
        }
    }

    fun logout() {
        logoutWithReason(null)
    }

    private fun logoutWithReason(reason: String?) {
        viewModelScope.launch {
            socketManager.disconnect(clearRoomState = true)
            sessionStore.clearSession()
            _uiState.update {
                AppUiState(
                    splashState = SplashUiState.Unauthenticated,
                    soundEnabled = it.soundEnabled,
                    vibrationEnabled = it.vibrationEnabled,
                    reducedMotion = it.reducedMotion,
                    snackbarMessage = reason
                )
            }
            _navEvents.tryEmit(NavigationEvent.ToLogin)
        }
    }

    private fun triggerHaptic(durationMs: Long) {
        if (!_uiState.value.vibrationEnabled) return
        val ctx = getApplication<Application>()
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                @Suppress("DEPRECATION")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    vibrator?.vibrate(durationMs)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        val ctx = getApplication<Application>()
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        networkCallback?.let { cb ->
            runCatching { cm?.unregisterNetworkCallback(cb) }
        }
        soundEngine.release()
        socketManager.disconnect(clearRoomState = true)
    }
}

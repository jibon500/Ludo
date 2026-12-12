package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.ui.LudoAppViewModel
import com.example.ui.NavigationEvent
import com.example.ui.components.BottomNavTab
import com.example.ui.navigation.AppRoute
import com.example.ui.screens.DepositScreen
import com.example.ui.screens.ForgotPasswordScreen
import com.example.ui.screens.GameScreen
import com.example.ui.screens.GamesScreen
import com.example.ui.screens.HelpScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InviteScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MatchmakingScreen
import com.example.ui.screens.NotFoundScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RegisterScreen
import com.example.ui.screens.ResetPasswordScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.SupportChatScreen
import com.example.ui.screens.SupportThreadsScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.screens.WalletScreen
import com.example.ui.screens.WithdrawScreen
import com.example.ui.theme.LudoBanglaTheme
import com.example.ui.theme.NavyMidnight

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            LudoBanglaTheme {
                LudoBanglaRoot()
            }
        }
    }
}

private fun navigateFromBottomTab(navController: NavHostController, tab: BottomNavTab) {
    val destination: AppRoute = when (tab) {
        BottomNavTab.HOME -> AppRoute.Home
        BottomNavTab.GAMES -> AppRoute.Games
        BottomNavTab.WALLET -> AppRoute.Wallet
        BottomNavTab.PROFILE -> AppRoute.Profile
        BottomNavTab.SETTINGS -> AppRoute.Settings
    }
    navController.navigate(destination) {
        popUpTo(AppRoute.Home) { inclusive = (tab == BottomNavTab.HOME) }
        launchSingleTop = true
    }
}

@Composable
fun LudoBanglaRoot(
    viewModel: LudoAppViewModel = viewModel()
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val socketStatus by viewModel.socketStatus.collectAsStateWithLifecycle()
    val socketError by viewModel.socketError.collectAsStateWithLifecycle()
    val gameState by viewModel.gameState.collectAsStateWithLifecycle()
    val matchmakingState by viewModel.matchmakingState.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAppForegrounded()
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.navEvents.collect { event ->
            when (event) {
                is NavigationEvent.ToLogin -> {
                    navController.navigate(AppRoute.Login) {
                        popUpTo(0) { inclusive = true }
                    }
                }
                is NavigationEvent.ToHome -> {
                    navController.navigate(AppRoute.Home) {
                        popUpTo(0) { inclusive = true }
                    }
                }
                is NavigationEvent.ToGame -> {
                    navController.navigate(AppRoute.Game(event.code)) {
                        popUpTo(AppRoute.Home) { inclusive = false }
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    Scaffold(
        containerColor = NavyMidnight,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = AppRoute.Splash
            ) {
                composable<AppRoute.Splash> {
                    SplashScreen(
                        splashState = uiState.splashState,
                        onAuthenticated = {
                            navController.navigate(AppRoute.Home) {
                                popUpTo(AppRoute.Splash) { inclusive = true }
                            }
                        },
                        onUnauthenticated = {
                            navController.navigate(AppRoute.Login) {
                                popUpTo(AppRoute.Splash) { inclusive = true }
                            }
                        },
                        onRetry = viewModel::checkStartupSession,
                        onGoToLogin = viewModel::proceedToLoginFromSplash
                    )
                }

                composable<AppRoute.Login> {
                    LoginScreen(
                        isLoading = uiState.isAuthSubmitting,
                        errorMessage = uiState.authError,
                        onLogin = viewModel::login,
                        onNavigateToRegister = { navController.navigate(AppRoute.Register) },
                        onNavigateToForgotPassword = { navController.navigate(AppRoute.ForgotPassword) },
                        onClearError = viewModel::clearAuthError
                    )
                }

                composable<AppRoute.Register> {
                    RegisterScreen(
                        isLoading = uiState.isAuthSubmitting,
                        errorMessage = uiState.authError,
                        onRegister = viewModel::register,
                        onNavigateToLogin = { navController.popBackStack() },
                        onClearError = viewModel::clearAuthError
                    )
                }

                composable<AppRoute.ForgotPassword> {
                    ForgotPasswordScreen(
                        isLoading = uiState.isAuthSubmitting,
                        errorMessage = uiState.authError,
                        onSendCode = { email ->
                            viewModel.forgotPassword(email) { sentEmail ->
                                navController.navigate(AppRoute.ResetPassword(sentEmail)) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onAlreadyHaveCode = { email ->
                            navController.navigate(AppRoute.ResetPassword(email)) {
                                launchSingleTop = true
                            }
                        },
                        onClearError = viewModel::clearAuthError,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.ResetPassword> { entry ->
                    val route = entry.toRoute<AppRoute.ResetPassword>()
                    ResetPasswordScreen(
                        initialEmail = route.email,
                        isLoading = uiState.isAuthSubmitting,
                        errorMessage = uiState.authError,
                        infoMessage = uiState.forgotPasswordInfo,
                        onResetPassword = { email, code, newPass, confirmPass ->
                            viewModel.resetPassword(email, code, newPass, confirmPass) {
                                navController.navigate(AppRoute.Login) {
                                    popUpTo(0) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        },
                        onResendCode = { email ->
                            viewModel.forgotPassword(email) {}
                        },
                        onClearError = viewModel::clearAuthError,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.Home> {
                    HomeScreen(
                        uiState = uiState,
                        socketStatus = socketStatus,
                        socketError = socketError,
                        onRefreshProfile = {
                            viewModel.refreshProfile()
                            viewModel.loadWallet()
                            viewModel.loadHistory()
                            viewModel.loadNotifications(silent = true)
                            viewModel.loadSupportThreads(silent = true)
                        },
                        onRefreshTiers = viewModel::loadTiers,
                        onReconnectSocket = viewModel::reconnectSocket,
                        onResumeSavedMatch = {
                            viewModel.resumeSavedMatch { code ->
                                navController.navigate(AppRoute.Game(code)) {
                                    launchSingleTop = true
                                }
                            }
                        },
                        onPlayNowClick = {
                            viewModel.clearMatchmakingError()
                            navController.navigate(AppRoute.Games)
                        },
                        onPlayerCountSelect = viewModel::setSelectedPlayerCount,
                        onTierSelect = { tierId, playerCount ->
                            viewModel.startMatchmakingForTier(tierId, playerCount) { verifiedTierId, count ->
                                navController.navigate(AppRoute.Matchmaking(verifiedTierId, count))
                            }
                        },
                        onWalletClick = { navController.navigate(AppRoute.Wallet) },
                        onInviteClick = { navController.navigate(AppRoute.Invite) },
                        onTransactionsClick = { navController.navigate(AppRoute.Transactions) },
                        onNotificationsClick = { navController.navigate(AppRoute.Notifications) },
                        onProfileClick = { navController.navigate(AppRoute.Profile) },
                        onHelpClick = { navController.navigate(AppRoute.Help) },
                        onTabSelect = { tab -> navigateFromBottomTab(navController, tab) }
                    )
                }

                composable<AppRoute.Games> {
                    GamesScreen(
                        uiState = uiState,
                        socketStatus = socketStatus,
                        socketError = socketError,
                        onReconnectSocket = viewModel::reconnectSocket,
                        onRefreshTiers = viewModel::loadTiers,
                        onSelectPlayerCount = viewModel::setSelectedPlayerCount,
                        onFindMatch = { tierId, playerCount ->
                            viewModel.startMatchmakingForTier(tierId, playerCount) { verifiedTierId, count ->
                                navController.navigate(AppRoute.Matchmaking(verifiedTierId, count))
                            }
                        },
                        onOpenWallet = { navController.navigate(AppRoute.Wallet) },
                        onTabSelect = { tab -> navigateFromBottomTab(navController, tab) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.Matchmaking> { entry ->
                    val route = entry.toRoute<AppRoute.Matchmaking>()
                    MatchmakingScreen(
                        tierId = route.tierId,
                        playerCount = route.playerCount,
                        uiState = uiState,
                        matchmakingState = matchmakingState,
                        gameState = gameState,
                        socketStatus = socketStatus,
                        socketError = socketError,
                        onReconnectSocket = viewModel::reconnectSocket,
                        onRetryMatchmaking = { retryTierId, retryCount ->
                            viewModel.startMatchmakingForTier(retryTierId, retryCount) { _, _ -> }
                        },
                        onCancelMatchmaking = {
                            viewModel.cancelMatchmaking {
                                navController.popBackStack()
                            }
                        },
                        onNavigateToGame = { code ->
                            navController.navigate(AppRoute.Game(code)) {
                                popUpTo(AppRoute.Matchmaking(route.tierId, route.playerCount)) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    )
                }

                composable<AppRoute.Game> { entry ->
                    val route = entry.toRoute<AppRoute.Game>()
                    GameScreen(
                        roomCode = route.code,
                        uiState = uiState,
                        gameState = gameState,
                        chatMessages = chatMessages,
                        socketStatus = socketStatus,
                        socketError = socketError,
                        onReconnectSocket = viewModel::reconnectSocket,
                        onRollDice = viewModel::rollDice,
                        onMoveToken = viewModel::moveToken,
                        onSendChat = viewModel::sendChat,
                        onToggleMic = viewModel::toggleMicrophone,
                        onMicPermissionResult = viewModel::onMicPermissionResult,
                        onToggleSpeaker = viewModel::toggleSpeaker,
                        onLoadGifts = viewModel::loadGifts,
                        onSendGift = viewModel::sendGift,
                        onClearGiftError = viewModel::clearGiftError,
                        onLeaveRoom = {
                            viewModel.leaveCurrentMatch()
                            navController.navigate(AppRoute.Home) {
                                popUpTo(AppRoute.Home) { inclusive = true }
                            }
                        },
                        onPlayAgain = {
                            viewModel.leaveCurrentMatch()
                            navController.navigate(AppRoute.Games) {
                                popUpTo(AppRoute.Home) { inclusive = false }
                            }
                        },
                        onPlayDiceSound = viewModel::playDiceSound,
                        onPlayTokenStepSound = viewModel::playTokenStepSound,
                        onPlayTokenOutSound = viewModel::playTokenOutSound,
                        onPlayCaptureSound = viewModel::playCaptureSound,
                        onPlayHomeSound = viewModel::playTokenHomeSound,
                        onPlayTurnSound = viewModel::playYourTurnSound,
                        onPlayWinSound = viewModel::playWinSound
                    )
                }

                composable<AppRoute.Wallet> {
                    WalletScreen(
                        uiState = uiState,
                        onLoadWallet = viewModel::loadWallet,
                        onLoadTransactions = { viewModel.loadHistory(force = false) },
                        onRefreshBalance = viewModel::refreshProfile,
                        onSubmitDeposit = viewModel::submitDeposit,
                        onSubmitWithdraw = viewModel::submitWithdraw,
                        onDepositClick = {
                            viewModel.clearWalletMessages()
                            navController.navigate(AppRoute.Deposit)
                        },
                        onWithdrawClick = {
                            viewModel.clearWalletMessages()
                            navController.navigate(AppRoute.Withdraw)
                        },
                        onTransactionsClick = { navController.navigate(AppRoute.Transactions) },
                        onClearWalletMessages = viewModel::clearWalletMessages,
                        onTabSelect = { tab -> navigateFromBottomTab(navController, tab) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.Deposit> {
                    DepositScreen(
                        uiState = uiState,
                        onLoadWallet = viewModel::loadWallet,
                        onSubmitDeposit = viewModel::submitDeposit,
                        onClearMessages = viewModel::clearWalletMessages,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.Withdraw> {
                    WithdrawScreen(
                        uiState = uiState,
                        onLoadWallet = viewModel::loadWallet,
                        onSubmitWithdraw = viewModel::submitWithdraw,
                        onClearMessages = viewModel::clearWalletMessages,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.Transactions> {
                    TransactionsScreen(
                        uiState = uiState,
                        onLoadTransactions = viewModel::loadHistory,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.Notifications> {
                    NotificationsScreen(
                        uiState = uiState,
                        onRefresh = { viewModel.loadNotifications(silent = false) },
                        onMarkRead = viewModel::markNotificationRead,
                        onMarkAllRead = viewModel::markAllNotificationsRead,
                        onJoinMatch = { tierId, playerCount ->
                            viewModel.startMatchmakingForTier(tierId, playerCount) { verifiedTierId, count ->
                                navController.navigate(AppRoute.Matchmaking(verifiedTierId, count))
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.Invite> {
                    InviteScreen(
                        uiState = uiState,
                        onRefresh = {
                            viewModel.loadReferral(silent = false)
                            viewModel.loadWallet()
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.Profile> {
                    ProfileScreen(
                        uiState = uiState,
                        socketStatus = socketStatus,
                        onRefresh = {
                            viewModel.refreshProfile()
                            viewModel.loadWallet()
                            viewModel.loadReferral(silent = true)
                            viewModel.loadNotifications(silent = true)
                            viewModel.loadSupportThreads(silent = true)
                        },
                        onOpenSettings = { navController.navigate(AppRoute.Settings) },
                        onOpenInvite = { navController.navigate(AppRoute.Invite) },
                        onOpenTransactions = { navController.navigate(AppRoute.Transactions) },
                        onOpenNotifications = { navController.navigate(AppRoute.Notifications) },
                        onOpenSupport = { navController.navigate(AppRoute.Support) },
                        onTabSelect = { tab -> navigateFromBottomTab(navController, tab) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.Settings> {
                    SettingsScreen(
                        username = uiState.currentUser?.username,
                        soundEnabled = uiState.soundEnabled,
                        vibrationEnabled = uiState.vibrationEnabled,
                        reducedMotion = uiState.reducedMotion,
                        socketStatus = socketStatus,
                        onSoundChange = viewModel::setSoundEnabled,
                        onVibrationChange = viewModel::setVibrationEnabled,
                        onReducedMotionChange = viewModel::setReducedMotion,
                        onReconnectSocket = viewModel::reconnectSocket,
                        onOpenSupport = { navController.navigate(AppRoute.Support) },
                        onOpenHelp = { navController.navigate(AppRoute.Help) },
                        onOpenForgotPassword = { navController.navigate(AppRoute.ForgotPassword) },
                        onLogout = viewModel::logout,
                        onTabSelect = { tab -> navigateFromBottomTab(navController, tab) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.Support> {
                    SupportThreadsScreen(
                        uiState = uiState,
                        socketStatus = socketStatus,
                        socketError = socketError,
                        onLoadThreads = { viewModel.loadSupportThreads(silent = false) },
                        onCreateThread = viewModel::createSupportThread,
                        onOpenThread = { threadId ->
                            navController.navigate(AppRoute.SupportThread(threadId))
                        },
                        onReconnectSocket = viewModel::reconnectSocket,
                        onClearErrors = viewModel::clearSupportErrors,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.SupportThread> { entry ->
                    val route = entry.toRoute<AppRoute.SupportThread>()
                    SupportChatScreen(
                        threadId = route.threadId,
                        uiState = uiState,
                        socketStatus = socketStatus,
                        socketError = socketError,
                        onOpenThread = viewModel::openSupportThread,
                        onRefreshMessages = { id -> viewModel.loadSupportMessages(id, silent = false, markRead = true) },
                        onPollMessages = { id -> viewModel.loadSupportMessages(id, silent = true, markRead = true) },
                        onSendMessage = viewModel::sendSupportMessage,
                        onCloseThread = viewModel::closeActiveSupportThread,
                        onReconnectSocket = viewModel::reconnectSocket,
                        onClearErrors = viewModel::clearSupportErrors,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<AppRoute.Help> {
                    HelpScreen(onBack = { navController.popBackStack() })
                }

                composable<AppRoute.NotFound> {
                    NotFoundScreen(
                        onReturnHome = {
                            navController.navigate(AppRoute.Home) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    )
                }
            }
        }
    }
}

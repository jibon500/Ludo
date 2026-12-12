package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface AppRoute {
    @Serializable data object Splash : AppRoute
    @Serializable data object Login : AppRoute
    @Serializable data object Register : AppRoute
    @Serializable data object ForgotPassword : AppRoute
    @Serializable data class ResetPassword(val email: String = "") : AppRoute
    @Serializable data object Home : AppRoute
    @Serializable data object Games : AppRoute
    @Serializable data class Matchmaking(val tierId: Int, val playerCount: Int = 2) : AppRoute
    @Serializable data class Game(val code: String = "") : AppRoute
    @Serializable data object Wallet : AppRoute
    @Serializable data object Deposit : AppRoute
    @Serializable data object Withdraw : AppRoute
    @Serializable data object Transactions : AppRoute
    @Serializable data object Notifications : AppRoute
    @Serializable data object Invite : AppRoute
    @Serializable data object Profile : AppRoute
    @Serializable data object Settings : AppRoute
    @Serializable data object Support : AppRoute
    @Serializable data class SupportThread(val threadId: String) : AppRoute
    @Serializable data object Help : AppRoute
    @Serializable data object NotFound : AppRoute
}

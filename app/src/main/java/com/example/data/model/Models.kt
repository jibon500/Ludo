package com.example.data.model

import com.squareup.moshi.JsonClass
import java.util.Locale
import kotlin.math.abs

@JsonClass(generateAdapter = true)
data class AuthRequest(
    val username: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class RegisterRequest(
    val username: String,
    val email: String,
    val password: String,
    val confirmPassword: String,
    val referral: String? = null
)

@JsonClass(generateAdapter = true)
data class ForgotPasswordRequest(
    val email: String
)

@JsonClass(generateAdapter = true)
data class ResetPasswordRequest(
    val email: String,
    val code: String,
    val newPassword: String,
    val confirmPassword: String
)

@JsonClass(generateAdapter = true)
data class MessageResponse(
    val ok: Boolean? = null,
    val message: String? = null,
    val error: String? = null
)

@JsonClass(generateAdapter = true)
data class UserDto(
    val username: String,
    val email: String? = null,
    val coins: Long = 0L,
    val referralCode: String? = null,
    val coinsValue: Double = coins.toDouble()
)

@JsonClass(generateAdapter = true)
data class AuthResponse(
    val token: String,
    val user: UserDto
)

@JsonClass(generateAdapter = true)
data class MeResponse(
    val username: String,
    val email: String? = null,
    val coins: Long = 0L,
    val referralCode: String? = null,
    val coinsValue: Double = coins.toDouble()
)

@JsonClass(generateAdapter = true)
data class TierDto(
    val id: Int,
    val name: String,
    val fee: Long,
    val commissionPerPlayer: Double = 0.0,
    val commissionPercent: Double = 0.0,
    val feeValue: Double = fee.toDouble()
) {
    val hasValidCommission: Boolean
        get() = feeValue > 0.0 && (commissionPerPlayer > 0.0 || commissionPercent > 0.0)

    fun effectiveCommissionPerPlayer(): Double = when {
        commissionPerPlayer > 0.0 -> commissionPerPlayer
        commissionPercent > 0.0 -> (feeValue * commissionPercent) / 100.0
        else -> 0.0
    }

    fun estimatedPrizePool(playerCount: Int): Double {
        val n = playerCount.coerceIn(2, 4)
        return ((feeValue - effectiveCommissionPerPlayer()) * n).coerceAtLeast(0.0)
    }
}

@JsonClass(generateAdapter = true)
data class GiftItem(
    val id: String,
    val name: String,
    val icon: String,
    val price: Long,
    val priceValue: Double = price.toDouble()
)

@JsonClass(generateAdapter = true)
data class DepositRequest(
    val method: String,
    val senderNumber: String,
    val trxId: String,
    val amount: Double
) {
    constructor(
        method: String,
        senderNumber: String,
        trxId: String,
        amount: Long
    ) : this(method = method, senderNumber = senderNumber, trxId = trxId, amount = amount.toDouble())
}

@JsonClass(generateAdapter = true)
data class WithdrawRequest(
    val method: String,
    val number: String,
    val amount: Double
) {
    constructor(
        method: String,
        number: String,
        amount: Long
    ) : this(method = method, number = number, amount = amount.toDouble())
}

data class WalletMethodInfo(
    val name: String,
    val accountNumber: String? = null,
    val instructions: String? = null,
    val imageUrl: String? = null,
    val minDeposit: Double? = null,
    val maxDeposit: Double? = null,
    val minWithdraw: Double? = null,
    val maxWithdraw: Double? = null,
    val enabled: Boolean = true
)

data class ReferralLevelInfo(
    val level: Int,
    val bonus: Double,
    val count: Int = 0
)

data class ReferredMemberDto(
    val id: String,
    val username: String,
    val firstDepositPaid: Boolean = false,
    val createdAt: String? = null
)

data class ReferralCommissionDto(
    val id: String,
    val level: Int,
    val amount: Double,
    val source: String = "first_deposit",
    val fromUsername: String = "Player",
    val createdAt: String? = null
)

data class ReferralOverview(
    val referralCode: String? = null,
    val inviteMessage: String? = null,
    val referralMode: String = "single", // "single" or "multi"
    val referralOn: String = "first_deposit", // "signup" or "first_deposit"
    val referralBonusType: String = "fixed", // "fixed" or "percent"
    val signupBonus: Double = 0.0,
    val referralBonus: Double = 0.0,
    val levels: List<ReferralLevelInfo> = emptyList(),
    val directCount: Int = 0,
    val teamCount: Int = 0,
    val totalEarned: Double = 0.0,
    val recentReferrals: List<ReferredMemberDto> = emptyList(),
    val recentCommissions: List<ReferralCommissionDto> = emptyList()
)

data class WalletOverview(
    val balance: Long,
    val methods: List<WalletMethodInfo> = emptyList(),
    val withdrawMethods: List<String> = emptyList(),
    val withdrawMethodItems: List<WalletMethodInfo> = emptyList(),
    val minDeposit: Double? = null,
    val maxDeposit: Double? = null,
    val minWithdraw: Double? = null,
    val maxWithdraw: Double? = null,
    val instructions: String? = null,
    val withdrawRestriction: String? = null,
    val canWithdraw: Boolean = true,
    val signupBonus: Double = 0.0,
    val referralCode: String? = null,
    val referralBonus: Double = 0.0,
    val referralCount: Int = 0,
    val referralOn: String? = null,
    val referralMode: String = "single",
    val referralBonusType: String = "fixed",
    val referralLevels: List<ReferralLevelInfo> = emptyList(),
    val referralTotalEarned: Double = 0.0,
    val balanceValue: Double = balance.toDouble()
)

data class WalletActionResponse(
    val message: String,
    val balance: Long? = null,
    val transaction: WalletTransactionDto? = null,
    val balanceValue: Double? = balance?.toDouble()
)

data class WalletTransactionDto(
    val id: String,
    val type: String, // "deposit", "withdraw", "withdraw_refund", "entry", "refund", "win", "gift", "signup_bonus", "referral_bonus"
    val amount: Long,
    val balanceAfter: Long? = null,
    val method: String? = null,
    val senderNumber: String? = null,
    val trxId: String? = null,
    val number: String? = null,
    val status: String, // "pending", "approved", "rejected", "paid", "success", "failed"
    val createdAt: String? = null,
    val note: String? = null,
    val adminNote: String? = null,
    val amountValue: Double = amount.toDouble(),
    val balanceAfterValue: Double? = balanceAfter?.toDouble()
) {
    fun formattedSignedAmount(): String {
        val numText = AppMessages.formatAmount(abs(amountValue))
        return when {
            amountValue < 0.0 -> "-৳$numText"
            type.equals("withdraw", ignoreCase = true) -> "-৳$numText"
            else -> "+৳$numText"
        }
    }
}

data class ServerNotificationDto(
    val id: String,
    val title: String,
    val body: String,
    val type: String = "system",
    val link: String? = null,
    val tierId: Int? = null,
    val playerCount: Int? = null,
    val isRead: Boolean = false,
    val createdAt: String? = null
)

data class SupportThreadDto(
    val id: String,
    val subject: String,
    val status: String = "open",
    val unreadCount: Int = 0,
    val lastMessage: String? = null,
    val updatedAt: String? = null,
    val createdAt: String? = null
)

data class SupportMessageDto(
    val id: String,
    val threadId: String,
    val senderRole: String, // "user" or "admin"
    val senderName: String? = null,
    val body: String,
    val createdAt: String? = null
) {
    val isAdmin: Boolean
        get() = senderRole.equals("admin", ignoreCase = true) ||
            senderRole.equals("support", ignoreCase = true) ||
            senderRole.equals("staff", ignoreCase = true)
}

@JsonClass(generateAdapter = true)
data class CreateSupportThreadRequest(
    val subject: String
)

@JsonClass(generateAdapter = true)
data class SendSupportMessageRequest(
    val message: String
)

@JsonClass(generateAdapter = true)
data class ErrorResponse(
    val error: String? = null,
    val message: String? = null
)

data class MatchmakingState(
    val isSearching: Boolean = false,
    val tierId: Int? = null,
    val tierName: String = "",
    val entryFee: Long = 0L,
    val entryFeeValue: Double = entryFee.toDouble(),
    val queueSize: Int = 0,
    val requiredPlayers: Int = 4,
    val matchedPlayers: List<String> = emptyList(),
    val statusMessage: String = "Connecting to matchmaking queue…",
    val error: String? = null,
    val unsupportedOnServer: Boolean = false
)

data class PlayerState(
    val seat: Int,
    val name: String,
    val tokens: List<Int>,
    val online: Boolean,
    val left: Boolean = false
)

data class DiceRollInfo(
    val seat: Int,
    val value: Int,
    val seq: Long = 0L
)

data class GameState(
    val code: String,
    val status: String,
    val turn: Int,
    val dice: Int?,
    val canRollExplicit: Boolean?,
    val winnerSeat: Int?,
    val winnerName: String?,
    val deadlineMillis: Long?,
    val hostName: String?,
    val hostSeat: Int?,
    val players: List<PlayerState>,
    val lastRoll: DiceRollInfo? = null,
    val tierId: Int? = null,
    val entryFee: Long? = null,
    val prizePool: Long? = null,
    val entryFeeValue: Double? = entryFee?.toDouble(),
    val prizePoolValue: Double? = prizePool?.toDouble()
) {
    val isWaiting: Boolean
        get() = status.equals("waiting", ignoreCase = true) || status.equals("lobby", ignoreCase = true)

    val isPlaying: Boolean
        get() = status.equals("playing", ignoreCase = true) ||
            status.equals("active", ignoreCase = true) ||
            status.equals("started", ignoreCase = true)

    val isFinished: Boolean
        get() = winnerSeat != null ||
            !winnerName.isNullOrBlank() ||
            status.equals("finished", ignoreCase = true) ||
            status.equals("ended", ignoreCase = true) ||
            status.equals("over", ignoreCase = true)

    val resolvedWinnerPlayer: PlayerState?
        get() = when {
            winnerSeat != null -> players.firstOrNull { it.seat == winnerSeat }
            !winnerName.isNullOrBlank() -> players.firstOrNull { it.name == winnerName }
            else -> null
        }

    fun canCurrentPlayerRoll(): Boolean {
        if (!isPlaying || isFinished) return false
        return canRollExplicit ?: (dice == null || dice <= 0)
    }

    fun canCurrentPlayerMove(): Boolean {
        if (!isPlaying || isFinished) return false
        val d = dice ?: return false
        if (d <= 0) return false
        return canRollExplicit != true
    }
}

data class ChatMessage(
    val id: String,
    val sender: String,
    val text: String,
    val timestampMillis: Long?,
    val isGiftNotice: Boolean = false
)

data class GiftEvent(
    val id: String,
    val sender: String,
    val giftId: String,
    val giftName: String,
    val icon: String,
    val price: Long?,
    val timestampMillis: Long = System.currentTimeMillis()
)

enum class SocketConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    AUTH_ERROR
}

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(
        val message: String,
        val isAuthError: Boolean = false,
        val isTimeout: Boolean = false,
        val isNetworkError: Boolean = false,
        val isEndpointMissing: Boolean = false
    ) : ApiResult<Nothing>()
}

data class SocketAckResult<T>(
    val ok: Boolean,
    val data: T? = null,
    val error: String? = null,
    val isUnsupported: Boolean = false
)

object AppMessages {
    private val USERNAME_REGEX = Regex("^[A-Za-z0-9_]{3,20}$")
    private val EMAIL_REGEX = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$")
    private val PHONE_REGEX = Regex("^[0-9+]{8,15}$")
    private val TRX_REGEX = Regex("^[A-Za-z0-9]{6,20}$")

    fun isValidUsername(username: String): Boolean = USERNAME_REGEX.matches(username.trim())

    fun isValidEmail(email: String): Boolean {
        val clean = email.trim()
        return clean.length in 5..120 && EMAIL_REGEX.matches(clean)
    }

    fun isValidPassword(password: String): Boolean = password.length in 6..72

    fun normalizePhone(raw: String): String = raw.trim().replace(Regex("[\\s-]+"), "")

    fun isValidPhone(raw: String): Boolean = PHONE_REGEX.matches(normalizePhone(raw))

    fun isValidTrxId(raw: String): Boolean = TRX_REGEX.matches(raw.trim())

    fun formatAmount(value: Double): String {
        val rounded = kotlin.math.round(value * 100.0) / 100.0
        return if (rounded % 1.0 == 0.0) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    fun formatTaka(value: Double): String = "৳${formatAmount(value)}"

    fun formatServerError(raw: String?): String {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return "An unexpected error occurred. Please try again."
        val lower = text.lowercase()
        return when {
            "insufficient" in lower || "not enough coins" in lower ->
                "Insufficient coin balance."
            "already started" in lower || "in progress" in lower ->
                "This match has already started."
            "permission" in lower || "forbidden" in lower ->
                "You do not have permission to perform this action."
            "unauthorized" in lower || "invalid token" in lower || "jwt" in lower || "expired" in lower ->
                "Your session has expired. Please log in again."
            "invalid credentials" in lower || "wrong password" in lower || "wrong username" in lower || "incorrect" in lower ->
                "Wrong username or password."
            "email already" in lower ->
                "An account with this email is already registered."
            "already exists" in lower || "taken" in lower || "duplicate" in lower ->
                "An account with this username already exists."
            "timeout" in lower || "timed out" in lower ->
                "Server request timed out. Please try again."
            "not your turn" in lower ->
                "It is not your turn right now."
            "disconnect" in lower || "not connected" in lower ->
                "Not connected to the game server. Please reconnect."
            else -> text
        }
    }

    fun seatColorName(seat: Int): String = when (seat) {
        0 -> "Red"
        1 -> "Green"
        2 -> "Yellow"
        3 -> "Blue"
        else -> "Unknown"
    }
}

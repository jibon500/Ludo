package com.example.data.remote

import com.example.core.AppConfig
import com.example.data.model.ApiResult
import com.example.data.model.AppMessages
import com.example.data.model.AuthRequest
import com.example.data.model.AuthResponse
import com.example.data.model.CreateSupportThreadRequest
import com.example.data.model.DepositRequest
import com.example.data.model.ErrorResponse
import com.example.data.model.ForgotPasswordRequest
import com.example.data.model.GiftItem
import com.example.data.model.MeResponse
import com.example.data.model.ReferralCommissionDto
import com.example.data.model.ReferralLevelInfo
import com.example.data.model.ReferralOverview
import com.example.data.model.ReferredMemberDto
import com.example.data.model.RegisterRequest
import com.example.data.model.ResetPasswordRequest
import com.example.data.model.SendSupportMessageRequest
import com.example.data.model.ServerNotificationDto
import com.example.data.model.SupportMessageDto
import com.example.data.model.SupportThreadDto
import com.example.data.model.TierDto
import com.example.data.model.UserDto
import com.example.data.model.WalletActionResponse
import com.example.data.model.WalletMethodInfo
import com.example.data.model.WalletOverview
import com.example.data.model.WalletTransactionDto
import com.example.data.model.WithdrawRequest
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

interface LudoRetrofitApi {
    @POST("api/register")
    suspend fun register(@Body body: RegisterRequest): Response<ResponseBody>

    @POST("api/login")
    suspend fun login(@Body body: AuthRequest): Response<ResponseBody>

    @POST("api/forgot-password")
    suspend fun forgotPassword(@Body body: ForgotPasswordRequest): Response<ResponseBody>

    @POST("api/reset-password")
    suspend fun resetPassword(@Body body: ResetPasswordRequest): Response<ResponseBody>

    @GET("api/me")
    suspend fun me(@Header("Authorization") authHeader: String): Response<ResponseBody>

    @GET("api/tiers")
    suspend fun tiers(): Response<ResponseBody>

    @GET("api/gifts")
    suspend fun gifts(@Header("Authorization") authHeader: String?): Response<ResponseBody>

    @GET("api/wallet")
    suspend fun wallet(@Header("Authorization") authHeader: String): Response<ResponseBody>

    @GET("api/referral")
    suspend fun referral(@Header("Authorization") authHeader: String): Response<ResponseBody>

    @POST("api/deposit")
    suspend fun deposit(
        @Header("Authorization") authHeader: String,
        @Body body: DepositRequest
    ): Response<ResponseBody>

    @POST("api/withdraw")
    suspend fun withdraw(
        @Header("Authorization") authHeader: String,
        @Body body: WithdrawRequest
    ): Response<ResponseBody>

    @GET("api/history")
    suspend fun history(@Header("Authorization") authHeader: String): Response<ResponseBody>

    @GET("api/notifications")
    suspend fun notifications(@Header("Authorization") authHeader: String): Response<ResponseBody>

    @POST("api/notifications/{id}/read")
    suspend fun markNotificationRead(
        @Header("Authorization") authHeader: String,
        @Path("id") id: String
    ): Response<ResponseBody>

    @POST("api/notifications/read-all")
    suspend fun markAllNotificationsRead(@Header("Authorization") authHeader: String): Response<ResponseBody>

    @GET("api/support/threads")
    suspend fun supportThreads(@Header("Authorization") authHeader: String): Response<ResponseBody>

    @POST("api/support/threads")
    suspend fun createSupportThread(
        @Header("Authorization") authHeader: String,
        @Body body: CreateSupportThreadRequest
    ): Response<ResponseBody>

    @GET("api/support/threads/{id}/messages")
    suspend fun supportMessages(
        @Header("Authorization") authHeader: String,
        @Path("id") threadId: String
    ): Response<ResponseBody>

    @POST("api/support/threads/{id}/messages")
    suspend fun sendSupportMessage(
        @Header("Authorization") authHeader: String,
        @Path("id") threadId: String,
        @Body body: SendSupportMessageRequest
    ): Response<ResponseBody>

    @POST("api/support/threads/{id}/read")
    suspend fun markSupportThreadRead(
        @Header("Authorization") authHeader: String,
        @Path("id") threadId: String
    ): Response<ResponseBody>
}

object LudoJsonParsers {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parseAuthResponse(raw: String): AuthResponse {
        val obj = parseObject(raw)
        val token = obj.optString("token", "").trim()
        val uObj = obj.optObject("user") ?: obj
        val coinsVal = optNullableDouble(uObj, "coins", "balance")
            ?: optNullableDouble(obj, "coins", "balance")
            ?: 0.0
        val username = firstNonBlank(uObj, "username")
            ?: firstNonBlank(obj, "username")
            ?: ""
        val email = firstNonBlank(uObj, "email")
            ?: firstNonBlank(obj, "email")
        val referralCode = firstNonBlank(uObj, "referralCode", "referral_code")
            ?: firstNonBlank(obj, "referralCode", "referral_code")
        return AuthResponse(
            token = token,
            user = UserDto(
                username = username,
                email = email,
                coins = coinsVal.roundToLong(),
                referralCode = referralCode,
                coinsValue = coinsVal
            )
        )
    }

    fun parseMeResponse(raw: String): MeResponse {
        val obj = parseObject(raw)
        val uObj = obj.optObject("user") ?: obj
        val coinsVal = optNullableDouble(uObj, "coins", "balance")
            ?: optNullableDouble(obj, "coins", "balance")
            ?: 0.0
        val username = firstNonBlank(uObj, "username")
            ?: firstNonBlank(obj, "username")
            ?: ""
        val email = firstNonBlank(uObj, "email")
            ?: firstNonBlank(obj, "email")
        val referralCode = firstNonBlank(uObj, "referralCode", "referral_code")
            ?: firstNonBlank(obj, "referralCode", "referral_code")
        return MeResponse(
            username = username,
            email = email,
            coins = coinsVal.roundToLong(),
            referralCode = referralCode,
            coinsValue = coinsVal
        )
    }

    fun parseMessageResponse(raw: String, fallback: String): String {
        val obj = runCatching { parseObject(raw) }.getOrNull() ?: return fallback
        return firstNonBlank(obj, "message", "error") ?: fallback
    }

    fun parseTiersList(raw: String): List<TierDto> {
        val arr = parseArrayOrObject(raw, "tiers", "data")
        return buildList {
            for (el in arr) {
                val o = el as? JsonObject ?: continue
                val id = o.optInt("id", 0)
                if (id <= 0) continue
                val name = firstNonBlank(o, "name") ?: "Tier #$id"
                val feeVal = optNullableDouble(o, "fee") ?: 0.0
                val commissionPct = optNullableDouble(o, "commissionPercent", "commission_percent", "commission_value") ?: 0.0
                val commissionRaw = optNullableDouble(o, "commissionPerPlayer", "commission_per_player")
                val commissionPer = commissionRaw
                    ?: if (commissionPct > 0.0 && feeVal > 0.0) (feeVal * commissionPct) / 100.0 else 0.0
                val tier = TierDto(
                    id = id,
                    name = name,
                    fee = feeVal.roundToLong(),
                    commissionPerPlayer = commissionPer,
                    commissionPercent = commissionPct,
                    feeValue = feeVal
                )
                if (tier.hasValidCommission) {
                    add(tier)
                }
            }
        }
    }

    fun parseGiftsList(raw: String): List<GiftItem> {
        val arr = parseArrayOrObject(raw, "gifts", "data")
        return buildList {
            for (el in arr) {
                val o = el as? JsonObject ?: continue
                val id = extractId(o)
                val name = firstNonBlank(o, "name") ?: "Gift"
                val icon = firstNonBlank(o, "icon") ?: "🎁"
                val priceVal = optNullableDouble(o, "price") ?: 0.0
                add(
                    GiftItem(
                        id = id,
                        name = name,
                        icon = icon,
                        price = priceVal.roundToLong(),
                        priceValue = priceVal
                    )
                )
            }
        }
    }

    fun parseWalletOverview(raw: String): WalletOverview {
        val obj = parseObject(raw)
        val walletObj = obj.optObject("wallet") ?: obj
        val settingsObj = obj.optObject("settings") ?: walletObj.optObject("settings")
        val userObj = obj.optObject("user")

        val balanceVal = optNullableDouble(walletObj, "balance", "coins")
            ?: optNullableDouble(obj, "balance", "coins")
            ?: userObj?.let { optNullableDouble(it, "coins", "balance") }
            ?: 0.0

        val methods = mutableListOf<WalletMethodInfo>()
        val methodsArr = walletObj.optArray("methods")
            ?: walletObj.optArray("paymentMethods")
            ?: walletObj.optArray("payAccounts")
            ?: walletObj.optArray("pay_accounts")
            ?: obj.optArray("methods")
            ?: obj.optArray("paymentMethods")
            ?: obj.optArray("payAccounts")
            ?: obj.optArray("pay_accounts")
            ?: settingsObj?.optArray("pay_accounts")

        if (methodsArr != null) {
            for (el in methodsArr) {
                when (el) {
                    is JsonPrimitive -> {
                        val name = el.takeIf { it !is JsonNull }?.content?.trim().orEmpty()
                        if (name.isNotBlank()) methods.add(WalletMethodInfo(name = name))
                    }
                    is JsonObject -> {
                        val name = el.optString("name", "")
                            .ifBlank { el.optString("method", "") }
                        if (name.isNotBlank()) {
                            methods.add(
                                WalletMethodInfo(
                                    name = name,
                                    accountNumber = firstNonBlank(el, "number", "accountNumber"),
                                    instructions = firstNonBlank(el, "instructions", "note"),
                                    imageUrl = resolveAssetUrl(firstNonBlank(el, "imageUrl", "image_url", "logo", "icon")),
                                    minDeposit = optNullableDouble(el, "minDeposit", "min_deposit"),
                                    maxDeposit = optNullableDouble(el, "maxDeposit", "max_deposit"),
                                    minWithdraw = optNullableDouble(el, "minWithdraw", "min_withdraw"),
                                    maxWithdraw = optNullableDouble(el, "maxWithdraw", "max_withdraw"),
                                    enabled = if (el.hasNonNull("enabled")) el.optBoolean("enabled", true) else true
                                )
                            )
                        }
                    }
                    else -> Unit
                }
            }
        } else {
            val numbersObj = walletObj.optObject("depositNumbers")
                ?: walletObj.optObject("numbers")
                ?: obj.optObject("depositNumbers")
                ?: obj.optObject("accounts")
            if (numbersObj != null) {
                for ((key, value) in numbersObj) {
                    val num = (value as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.ifBlank { null }
                    methods.add(WalletMethodInfo(name = key, accountNumber = num))
                }
            }
        }

        val withdrawMethods = mutableListOf<String>()
        val wmArr = walletObj.optArray("withdrawMethods")
            ?: walletObj.optArray("withdraw_methods")
            ?: obj.optArray("withdrawMethods")
            ?: obj.optArray("withdraw_methods")
            ?: settingsObj?.optArray("withdraw_methods")
        if (wmArr != null) {
            for (el in wmArr) {
                val s = (el as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.trim().orEmpty()
                if (s.isNotBlank()) withdrawMethods.add(s)
            }
        }

        val withdrawMethodItems = mutableListOf<WalletMethodInfo>()
        val wmiArr = walletObj.optArray("withdrawMethodItems")
            ?: walletObj.optArray("withdraw_method_items")
            ?: obj.optArray("withdrawMethodItems")
            ?: obj.optArray("withdraw_method_items")
            ?: settingsObj?.optArray("withdraw_method_items")
        if (wmiArr != null) {
            for (el in wmiArr) {
                val o = el as? JsonObject ?: continue
                val name = firstNonBlank(o, "method", "name") ?: continue
                withdrawMethodItems.add(
                    WalletMethodInfo(
                        name = name,
                        instructions = firstNonBlank(o, "note", "instructions"),
                        imageUrl = resolveAssetUrl(firstNonBlank(o, "imageUrl", "image_url", "logo", "icon"))
                    )
                )
            }
        }

        val instructions = firstNonBlank(walletObj, "instructions", "depositInstructions", "notice")
            ?: firstNonBlank(obj, "instructions", "depositInstructions", "notice")
            ?: settingsObj?.let { firstNonBlank(it, "notice", "instructions") }

        val requiresDeposit = when {
            walletObj.hasNonNull("withdrawRequiresDeposit") -> walletObj.optBoolean("withdrawRequiresDeposit", false)
            walletObj.hasNonNull("withdraw_requires_deposit") -> walletObj.optBoolean("withdraw_requires_deposit", false)
            obj.hasNonNull("withdrawRequiresDeposit") -> obj.optBoolean("withdrawRequiresDeposit", false)
            settingsObj?.hasNonNull("withdraw_requires_deposit") == true -> settingsObj.optBoolean("withdraw_requires_deposit", false)
            else -> false
        }

        val canWithdraw = when {
            walletObj.hasNonNull("canWithdraw") -> walletObj.optBoolean("canWithdraw", true)
            obj.hasNonNull("canWithdraw") -> obj.optBoolean("canWithdraw", true)
            else -> !requiresDeposit
        }

        val withdrawRestriction = if (!canWithdraw) {
            firstNonBlank(walletObj, "withdrawRestriction", "withdrawNote")
                ?: firstNonBlank(obj, "withdrawRestriction", "withdrawNote")
                ?: "At least 1 approved deposit is required before withdrawal."
        } else {
            null
        }

        val signupBonus = optNullableDouble(walletObj, "signupBonus", "signup_bonus")
            ?: optNullableDouble(obj, "signupBonus", "signup_bonus")
            ?: 0.0
        val referralCode = firstNonBlank(walletObj, "referralCode", "referral_code")
            ?: firstNonBlank(obj, "referralCode", "referral_code")
            ?: userObj?.let { firstNonBlank(it, "referralCode", "referral_code") }
        val referralBonus = optNullableDouble(walletObj, "referralBonus", "referral_bonus")
            ?: optNullableDouble(obj, "referralBonus", "referral_bonus")
            ?: 0.0
        val referralCount = when {
            walletObj.hasNonNull("referralCount") -> walletObj.optInt("referralCount", 0)
            obj.hasNonNull("referralCount") -> obj.optInt("referralCount", 0)
            else -> 0
        }
        val referralOn = firstNonBlank(walletObj, "referralOn", "referral_on")
            ?: firstNonBlank(obj, "referralOn", "referral_on")
        val referralMode = firstNonBlank(walletObj, "referralMode", "referral_mode")
            ?: firstNonBlank(obj, "referralMode", "referral_mode")
            ?: "single"
        val referralBonusType = firstNonBlank(walletObj, "referralBonusType", "referral_bonus_type")
            ?: firstNonBlank(obj, "referralBonusType", "referral_bonus_type")
            ?: "fixed"
        val referralTotalEarned = optNullableDouble(walletObj, "referralTotalEarned", "referral_total_earned")
            ?: optNullableDouble(obj, "referralTotalEarned", "referral_total_earned")
            ?: 0.0
        val referralLevels = buildList {
            val arr = walletObj.optArray("referralLevels") ?: obj.optArray("referralLevels")
            if (arr != null) {
                for (el in arr) {
                    val o = el as? JsonObject ?: continue
                    val lvl = o.optInt("level", 0)
                    val bonus = optNullableDouble(o, "bonus") ?: 0.0
                    if (lvl > 0) add(ReferralLevelInfo(level = lvl, bonus = bonus))
                }
            }
        }

        return WalletOverview(
            balance = balanceVal.roundToLong(),
            methods = methods,
            withdrawMethods = withdrawMethods,
            withdrawMethodItems = withdrawMethodItems,
            minDeposit = optNullableDouble(walletObj, "minDeposit", "min_deposit")
                ?: optNullableDouble(obj, "minDeposit", "min_deposit")
                ?: settingsObj?.let { optNullableDouble(it, "minDeposit", "min_deposit") },
            maxDeposit = optNullableDouble(walletObj, "maxDeposit", "max_deposit")
                ?: optNullableDouble(obj, "maxDeposit", "max_deposit")
                ?: settingsObj?.let { optNullableDouble(it, "maxDeposit", "max_deposit") },
            minWithdraw = optNullableDouble(walletObj, "minWithdraw", "min_withdraw")
                ?: optNullableDouble(obj, "minWithdraw", "min_withdraw")
                ?: settingsObj?.let { optNullableDouble(it, "minWithdraw", "min_withdraw") },
            maxWithdraw = optNullableDouble(walletObj, "maxWithdraw", "max_withdraw")
                ?: optNullableDouble(obj, "maxWithdraw", "max_withdraw")
                ?: settingsObj?.let { optNullableDouble(it, "maxWithdraw", "max_withdraw") },
            instructions = instructions,
            withdrawRestriction = withdrawRestriction,
            canWithdraw = canWithdraw,
            signupBonus = signupBonus,
            referralCode = referralCode,
            referralBonus = referralBonus,
            referralCount = referralCount,
            referralOn = referralOn,
            referralMode = referralMode,
            referralBonusType = referralBonusType,
            referralLevels = referralLevels,
            referralTotalEarned = referralTotalEarned,
            balanceValue = balanceVal
        )
    }

    fun parseReferralOverview(raw: String): ReferralOverview {
        val obj = parseObject(raw)
        val countMap = mutableMapOf<Int, Int>()
        obj.optArray("levelCounts")?.forEach { el ->
            val o = el as? JsonObject ?: return@forEach
            val lvl = o.optInt("level", 0)
            val cnt = o.optInt("count", 0)
            if (lvl > 0) countMap[lvl] = cnt
        }

        val levels = buildList {
            obj.optArray("levels")?.forEach { el ->
                val o = el as? JsonObject ?: return@forEach
                val lvl = o.optInt("level", 0)
                val bonus = optNullableDouble(o, "bonus") ?: 0.0
                if (lvl > 0) {
                    add(
                        ReferralLevelInfo(
                            level = lvl,
                            bonus = bonus,
                            count = countMap[lvl] ?: o.optInt("count", 0)
                        )
                    )
                }
            }
        }

        val recentReferrals = buildList {
            obj.optArray("recentReferrals")?.forEach { el ->
                val o = el as? JsonObject ?: return@forEach
                val id = extractId(o)
                val username = firstNonBlank(o, "username") ?: "Player"
                val firstDepositPaid = o.optBoolean("firstDepositPaid", false)
                val createdAt = firstNonBlank(o, "createdAt", "created_at")
                add(ReferredMemberDto(id = id, username = username, firstDepositPaid = firstDepositPaid, createdAt = createdAt))
            }
        }

        val recentCommissions = buildList {
            obj.optArray("recentCommissions")?.forEach { el ->
                val o = el as? JsonObject ?: return@forEach
                val id = extractId(o)
                val level = o.optInt("level", 1)
                val amount = optNullableDouble(o, "amount") ?: 0.0
                val source = firstNonBlank(o, "source") ?: "first_deposit"
                val fromUsername = firstNonBlank(o, "fromUsername", "from_username") ?: "Player"
                val createdAt = firstNonBlank(o, "createdAt", "created_at")
                add(
                    ReferralCommissionDto(
                        id = id,
                        level = level,
                        amount = amount,
                        source = source,
                        fromUsername = fromUsername,
                        createdAt = createdAt
                    )
                )
            }
        }

        return ReferralOverview(
            referralCode = firstNonBlank(obj, "referralCode", "referral_code"),
            inviteMessage = firstNonBlank(obj, "inviteMessage", "invite_message"),
            referralMode = firstNonBlank(obj, "referralMode", "referral_mode") ?: "single",
            referralOn = firstNonBlank(obj, "referralOn", "referral_on") ?: "first_deposit",
            referralBonusType = firstNonBlank(obj, "referralBonusType", "referral_bonus_type") ?: "fixed",
            signupBonus = optNullableDouble(obj, "signupBonus", "signup_bonus") ?: 0.0,
            referralBonus = optNullableDouble(obj, "referralBonus", "referral_bonus") ?: 0.0,
            levels = levels,
            directCount = obj.optInt("directCount", recentReferrals.size),
            teamCount = obj.optInt("teamCount", recentReferrals.size),
            totalEarned = optNullableDouble(obj, "totalEarned", "total_earned") ?: 0.0,
            recentReferrals = recentReferrals,
            recentCommissions = recentCommissions
        )
    }

    fun parseWalletActionResponse(
        raw: String,
        defaultType: String,
        fallbackAmount: Double,
        fallbackMethod: String,
        fallbackSenderNumber: String?,
        fallbackTrxId: String?,
        fallbackNumber: String?,
        fallbackMsg: String
    ): WalletActionResponse {
        val obj = parseObject(raw)
        val balanceVal = optNullableDouble(obj, "balance", "coins")
            ?: obj.optObject("user")?.let { optNullableDouble(it, "coins", "balance") }
        val balance = balanceVal?.roundToLong()
        val txObj = obj.optObject("deposit")
            ?: obj.optObject("withdraw")
            ?: obj.optObject("transaction")
            ?: obj.optObject("data")
        val prefix = if (defaultType == "deposit") "dep" else "wd"
        val tx = when {
            txObj != null -> parseTransactionObject(txObj, defaultType, fallbackAmount, fallbackMethod, prefix)
            obj.hasNonNull("id") -> {
                val rawId = extractId(obj)
                val status = firstNonBlank(obj, "status") ?: "pending"
                WalletTransactionDto(
                    id = "${prefix}_$rawId",
                    type = defaultType,
                    amount = fallbackAmount.roundToLong(),
                    balanceAfter = balance,
                    method = fallbackMethod,
                    senderNumber = fallbackSenderNumber,
                    trxId = fallbackTrxId,
                    number = fallbackNumber,
                    status = status,
                    amountValue = fallbackAmount,
                    balanceAfterValue = balanceVal
                )
            }
            else -> null
        }
        val message = obj.optString("message", "").ifBlank {
            tx?.status?.let {
                "${defaultType.replaceFirstChar { c -> c.uppercase() }} request submitted (${it.replaceFirstChar { c -> c.uppercase() }})."
            } ?: fallbackMsg
        }
        return WalletActionResponse(
            message = message,
            balance = balance,
            transaction = tx,
            balanceValue = balanceVal
        )
    }

    fun parseHistoryList(raw: String): List<WalletTransactionDto> {
        val trimmed = raw.trim()
        val rootEl = json.parseToJsonElement(trimmed)
        if (rootEl is JsonArray) {
            return rootEl.mapNotNull { el ->
                (el as? JsonObject)?.let { parseTransactionObject(it, "history", 0.0, null, "tx") }
            }
        }
        val obj = rootEl as? JsonObject ?: return emptyList()
        val combined = mutableListOf<WalletTransactionDto>()

        // api.js GET /api/history returns { transactions, deposits, withdrawals }
        val depositsArr = obj.optArray("deposits")
        if (depositsArr != null) {
            for (el in depositsArr) {
                (el as? JsonObject)?.let {
                    combined.add(parseTransactionObject(it, "deposit", 0.0, null, "dep"))
                }
            }
        }

        val withdrawalsArr = obj.optArray("withdrawals")
        if (withdrawalsArr != null) {
            for (el in withdrawalsArr) {
                (el as? JsonObject)?.let {
                    combined.add(parseTransactionObject(it, "withdraw", 0.0, null, "wd"))
                }
            }
        }

        val txArr = obj.optArray("history")
            ?: obj.optArray("transactions")
            ?: obj.optArray("items")
            ?: obj.optArray("data")
        val hasStructuredSublists = depositsArr != null || withdrawalsArr != null
        if (txArr != null) {
            for (el in txArr) {
                val item = el as? JsonObject ?: continue
                val parsed = parseTransactionObject(item, "history", 0.0, null, "tx")
                val isCoveredBySublist = hasStructuredSublists && (
                    parsed.type.equals("deposit", ignoreCase = true) ||
                        parsed.type.equals("withdraw", ignoreCase = true)
                    )
                if (!isCoveredBySublist) {
                    combined.add(parsed)
                }
            }
        }

        obj.optArray("matches")?.let { arr ->
            for (el in arr) {
                (el as? JsonObject)?.let { combined.add(parseTransactionObject(it, "game", 0.0, null, "match")) }
            }
        }
        obj.optArray("ledger")?.let { arr ->
            for (el in arr) {
                (el as? JsonObject)?.let { combined.add(parseTransactionObject(it, "history", 0.0, null, "ledger")) }
            }
        }

        return combined.sortedByDescending { it.createdAt.orEmpty() }
    }

    fun parseTransactionObject(
        obj: JsonObject,
        defaultType: String,
        fallbackAmount: Double,
        fallbackMethod: String?,
        idPrefix: String = "tx"
    ): WalletTransactionDto {
        val rawId = extractId(obj)
        val id = "${idPrefix}_$rawId"
        val type = firstNonBlank(obj, "type", "kind") ?: defaultType
        val amountDouble = optNullableDouble(obj, "amount") ?: fallbackAmount
        val amount = amountDouble.roundToLong()
        val balanceAfterVal = optNullableDouble(obj, "balanceAfter", "balance_after")
        val balanceAfter = balanceAfterVal?.roundToLong()
        val method = firstNonBlank(obj, "method", "channel") ?: fallbackMethod
        val senderNumber = firstNonBlank(obj, "senderNumber", "sender_number", "sender")
        val trxId = firstNonBlank(obj, "trxId", "trx_id", "transactionId")
        val number = firstNonBlank(obj, "number", "accountNumber", "account_number")
        val status = firstNonBlank(obj, "status") ?: "completed"
        val createdAt = firstNonBlank(obj, "createdAt", "created_at", "date", "timestamp")
        val note = firstNonBlank(obj, "note", "description", "message")
        val adminNote = firstNonBlank(obj, "adminNote", "admin_note")
        return WalletTransactionDto(
            id = id,
            type = type,
            amount = amount,
            balanceAfter = balanceAfter,
            method = method,
            senderNumber = senderNumber,
            trxId = trxId,
            number = number,
            status = status,
            createdAt = createdAt,
            note = note,
            adminNote = adminNote,
            amountValue = amountDouble,
            balanceAfterValue = balanceAfterVal
        )
    }

    fun parseNotificationsList(raw: String): List<ServerNotificationDto> {
        val arr = parseArrayOrObject(raw, "notifications", "items", "data")
        return buildList {
            for (el in arr) {
                val o = el as? JsonObject ?: continue
                add(parseSingleNotificationObject(o))
            }
        }
    }

    fun parseSingleNotificationRaw(raw: String): ServerNotificationDto? {
        val obj = runCatching { parseObject(raw) }.getOrNull() ?: return null
        return parseSingleNotificationObject(obj)
    }

    private fun parseSingleNotificationObject(o: JsonObject): ServerNotificationDto {
        val id = extractId(o)
        val title = firstNonBlank(o, "title", "subject") ?: "Notification"
        val body = firstNonBlank(o, "body", "message", "text", "description") ?: ""
        val type = firstNonBlank(o, "type", "category") ?: "system"
        val link = firstNonBlank(o, "link")
        val tierId = link?.let { Regex("[?&]tierId=(\\d+)").find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }
        val playerCount = link?.let { Regex("[?&]players=(\\d+)").find(it)?.groupValues?.getOrNull(1)?.toIntOrNull() }
        val isRead = when {
            o.hasNonNull("isRead") -> o.optBoolean("isRead", false)
            o.hasNonNull("is_read") -> o.optInt("is_read", 0) == 1 || o.optBoolean("is_read", false)
            o.hasNonNull("read") -> o.optInt("read", 0) == 1 || o.optBoolean("read", false)
            o.hasNonNull("read_at") -> o.optString("read_at", "").isNotBlank()
            o.hasNonNull("readAt") -> o.optString("readAt", "").isNotBlank()
            else -> false
        }
        val createdAt = firstNonBlank(o, "createdAt", "created_at", "timestamp")
        return ServerNotificationDto(
            id = id,
            title = title,
            body = body,
            type = type,
            link = link,
            tierId = tierId,
            playerCount = playerCount,
            isRead = isRead,
            createdAt = createdAt
        )
    }

    private fun resolveAssetUrl(rawUrl: String?): String? {
        val clean = rawUrl?.trim().orEmpty()
        if (clean.isEmpty()) return null
        return when {
            clean.startsWith("http://", ignoreCase = true) ||
                clean.startsWith("https://", ignoreCase = true) ||
                clean.startsWith("data:", ignoreCase = true) -> clean
            clean.startsWith("/") -> AppConfig.SERVER_URL.trimEnd('/') + clean
            else -> AppConfig.SERVER_URL.trimEnd('/') + "/" + clean
        }
    }

    fun parseSupportThreads(raw: String): List<SupportThreadDto> {
        val arr = parseArrayOrObject(raw, "threads", "conversations", "items", "data")
        return buildList {
            for (el in arr) {
                (el as? JsonObject)?.let { add(parseSupportThreadObject(it)) }
            }
        }
    }

    fun parseSingleSupportThread(
        raw: String,
        fallbackSubject: String,
        fallbackMessage: String
    ): SupportThreadDto {
        val obj = parseObject(raw)
        val threadObj = obj.optObject("thread")
            ?: obj.optObject("conversation")
            ?: obj.optObject("data")
            ?: obj
        val parsed = parseSupportThreadObject(threadObj)
        return parsed.copy(
            subject = parsed.subject.ifBlank { fallbackSubject },
            lastMessage = parsed.lastMessage ?: fallbackMessage
        )
    }

    fun parseSupportThreadObject(o: JsonObject): SupportThreadDto {
        val id = extractId(o)
        val subject = firstNonBlank(o, "subject", "title", "topic") ?: "Support Conversation #$id"
        val status = firstNonBlank(o, "status") ?: "open"
        val unread = when {
            o.hasNonNull("unread") -> o.optInt("unread", 0)
            o.hasNonNull("unreadCount") -> o.optInt("unreadCount", 0)
            o.hasNonNull("unread_count") -> o.optInt("unread_count", 0)
            o.hasNonNull("userUnread") -> o.optInt("userUnread", 0)
            o.hasNonNull("user_unread") -> o.optInt("user_unread", 0)
            else -> 0
        }
        val lastMsg = firstNonBlank(o, "lastMessage", "last_message", "preview", "message")
        val updatedAt = firstNonBlank(o, "updatedAt", "updated_at", "lastMessageAt", "last_message_at")
        val createdAt = firstNonBlank(o, "createdAt", "created_at")
        return SupportThreadDto(
            id = id,
            subject = subject,
            status = status,
            unreadCount = unread,
            lastMessage = lastMsg,
            updatedAt = updatedAt,
            createdAt = createdAt
        )
    }

    fun parseSupportMessages(raw: String, fallbackThreadId: String): List<SupportMessageDto> {
        val arr = parseArrayOrObject(raw, "messages", "items", "data")
        return buildList {
            for (el in arr) {
                (el as? JsonObject)?.let { add(parseSupportMessageObject(it, fallbackThreadId)) }
            }
        }
    }

    fun parseSingleSupportMessage(raw: String, fallbackThreadId: String): SupportMessageDto? {
        val obj = runCatching { parseObject(raw) }.getOrNull() ?: return null
        val msgObj = obj.optObject("message")
            ?: obj.optObject("data")
            ?: if (obj.containsKey("id") || obj.containsKey("body") || obj.containsKey("text")) obj else null
        return msgObj?.let { parseSupportMessageObject(it, fallbackThreadId) }
    }

    fun parseSupportMessageObject(o: JsonObject, fallbackThreadId: String): SupportMessageDto {
        val id = extractId(o)
        val threadId = firstNonBlank(o, "threadId", "thread_id") ?: fallbackThreadId
        val isAdminFlag = (o.hasNonNull("isAdmin") && o.optBoolean("isAdmin", false)) ||
            (o.hasNonNull("is_admin") && (o.optInt("is_admin", 0) == 1 || o.optBoolean("is_admin", false)))
        val role = firstNonBlank(o, "senderRole", "sender_role", "senderType", "sender_type", "role", "sender")
            ?: if (isAdminFlag) "admin" else "user"
        val senderName = firstNonBlank(o, "senderName", "sender_name", "username")
        val body = firstNonBlank(o, "message", "body", "text", "content") ?: ""
        val createdAt = firstNonBlank(o, "createdAt", "created_at", "timestamp")
        return SupportMessageDto(
            id = id,
            threadId = threadId,
            senderRole = role,
            senderName = senderName,
            body = body,
            createdAt = createdAt
        )
    }

    private fun parseObject(raw: String): JsonObject =
        json.parseToJsonElement(raw.trim()).jsonObject

    private fun parseArrayOrObject(raw: String, vararg arrayKeys: String): JsonArray {
        val el = json.parseToJsonElement(raw.trim())
        if (el is JsonArray) return el
        val obj = el as? JsonObject ?: return JsonArray(emptyList())
        for (key in arrayKeys) {
            obj.optArray(key)?.let { return it }
        }
        return JsonArray(emptyList())
    }

    private fun JsonObject.optObject(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.optArray(key: String): JsonArray? = this[key] as? JsonArray

    private fun JsonObject.hasNonNull(key: String): Boolean {
        val el = this[key] ?: return false
        return el !is JsonNull
    }

    private fun JsonObject.optString(key: String, default: String = ""): String =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content ?: default

    private fun JsonObject.optInt(key: String, default: Int = 0): Int =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let {
            it.intOrNull ?: it.doubleOrNull?.toInt()
        } ?: default

    private fun JsonObject.optBoolean(key: String, default: Boolean = false): Boolean =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let {
            it.booleanOrNull ?: it.intOrNull?.let { n -> n != 0 }
        } ?: default

    private fun extractId(obj: JsonObject): String =
        firstNonBlank(obj, "id") ?: UUID.randomUUID().toString()

    private fun firstNonBlank(obj: JsonObject, vararg keys: String): String? {
        for (k in keys) {
            val prim = obj[k] as? JsonPrimitive ?: continue
            if (prim is JsonNull) continue
            val v = prim.content.trim()
            if (v.isNotEmpty() && v != "null") return v
        }
        return null
    }

    private fun optNullableDouble(obj: JsonObject, vararg keys: String): Double? {
        for (key in keys) {
            val prim = obj[key] as? JsonPrimitive ?: continue
            if (prim is JsonNull) continue
            val v = prim.doubleOrNull
            if (v != null && !v.isNaN()) return v
        }
        return null
    }
}

class LudoApiClient(
    baseUrl: String = AppConfig.API_BASE_URL
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val errorAdapter = moshi.adapter(ErrorResponse::class.java)

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(AppConfig.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(AppConfig.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(AppConfig.REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
        )
        .build()

    private val api: LudoRetrofitApi = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(LudoRetrofitApi::class.java)

    suspend fun register(request: RegisterRequest): ApiResult<AuthResponse> =
        safeRawCall(missingEndpointLabel = "POST /api/register", call = { api.register(request) }) { raw ->
            LudoJsonParsers.parseAuthResponse(raw)
        }

    suspend fun login(username: String, password: String): ApiResult<AuthResponse> =
        safeRawCall(
            missingEndpointLabel = "POST /api/login",
            call = { api.login(AuthRequest(username.trim(), password)) }
        ) { raw ->
            LudoJsonParsers.parseAuthResponse(raw)
        }

    suspend fun forgotPassword(email: String): ApiResult<String> =
        safeRawCall(
            missingEndpointLabel = "POST /api/forgot-password",
            call = { api.forgotPassword(ForgotPasswordRequest(email.trim().lowercase())) }
        ) { raw ->
            LudoJsonParsers.parseMessageResponse(
                raw,
                "If an account exists for that email, a 6-digit verification code has been sent."
            )
        }

    suspend fun resetPassword(
        email: String,
        code: String,
        newPassword: String,
        confirmPassword: String
    ): ApiResult<String> =
        safeRawCall(
            missingEndpointLabel = "POST /api/reset-password",
            call = {
                api.resetPassword(
                    ResetPasswordRequest(
                        email = email.trim().lowercase(),
                        code = code.trim(),
                        newPassword = newPassword,
                        confirmPassword = confirmPassword
                    )
                )
            }
        ) { raw ->
            LudoJsonParsers.parseMessageResponse(
                raw,
                "Password updated successfully. You can now sign in."
            )
        }

    suspend fun getMe(token: String): ApiResult<MeResponse> =
        safeRawCall(missingEndpointLabel = "GET /api/me", call = { api.me("Bearer $token") }) { raw ->
            LudoJsonParsers.parseMeResponse(raw)
        }

    suspend fun getTiers(): ApiResult<List<TierDto>> =
        safeRawCall(missingEndpointLabel = "GET /api/tiers", call = { api.tiers() }) { raw ->
            LudoJsonParsers.parseTiersList(raw)
        }

    suspend fun getGifts(token: String?): ApiResult<List<GiftItem>> =
        safeRawCall(missingEndpointLabel = "GET /api/gifts", call = { api.gifts(token?.let { "Bearer $it" }) }) { raw ->
            LudoJsonParsers.parseGiftsList(raw)
        }

    suspend fun getWallet(token: String): ApiResult<WalletOverview> =
        safeRawCall(missingEndpointLabel = "GET /api/wallet", call = { api.wallet("Bearer $token") }) { raw ->
            LudoJsonParsers.parseWalletOverview(raw)
        }

    suspend fun getReferral(token: String): ApiResult<ReferralOverview> =
        safeRawCall(missingEndpointLabel = "GET /api/referral", call = { api.referral("Bearer $token") }) { raw ->
            LudoJsonParsers.parseReferralOverview(raw)
        }

    suspend fun submitDeposit(token: String, request: DepositRequest): ApiResult<WalletActionResponse> =
        safeRawCall(missingEndpointLabel = "POST /api/deposit", call = { api.deposit("Bearer $token", request) }) { raw ->
            LudoJsonParsers.parseWalletActionResponse(
                raw = raw,
                defaultType = "deposit",
                fallbackAmount = request.amount,
                fallbackMethod = request.method,
                fallbackSenderNumber = request.senderNumber,
                fallbackTrxId = request.trxId,
                fallbackNumber = null,
                fallbackMsg = "Deposit request submitted (Pending approval)."
            )
        }

    suspend fun submitWithdraw(token: String, request: WithdrawRequest): ApiResult<WalletActionResponse> =
        safeRawCall(missingEndpointLabel = "POST /api/withdraw", call = { api.withdraw("Bearer $token", request) }) { raw ->
            LudoJsonParsers.parseWalletActionResponse(
                raw = raw,
                defaultType = "withdraw",
                fallbackAmount = request.amount,
                fallbackMethod = request.method,
                fallbackSenderNumber = null,
                fallbackTrxId = null,
                fallbackNumber = request.number,
                fallbackMsg = "Withdrawal request submitted (Pending)."
            )
        }

    suspend fun getHistory(token: String): ApiResult<List<WalletTransactionDto>> =
        safeRawCall(missingEndpointLabel = "GET /api/history", call = { api.history("Bearer $token") }) { raw ->
            LudoJsonParsers.parseHistoryList(raw)
        }

    suspend fun getNotifications(token: String): ApiResult<List<ServerNotificationDto>> =
        safeRawCall(missingEndpointLabel = "GET /api/notifications", call = { api.notifications("Bearer $token") }) { raw ->
            LudoJsonParsers.parseNotificationsList(raw)
        }

    suspend fun markNotificationRead(token: String, id: String): ApiResult<Unit> =
        safeRawCall(missingEndpointLabel = "POST /api/notifications/$id/read", call = { api.markNotificationRead("Bearer $token", id) }) {
            Unit
        }

    suspend fun markAllNotificationsRead(token: String): ApiResult<Unit> =
        safeRawCall(missingEndpointLabel = "POST /api/notifications/read-all", call = { api.markAllNotificationsRead("Bearer $token") }) {
            Unit
        }

    suspend fun getSupportThreads(token: String): ApiResult<List<SupportThreadDto>> =
        safeRawCall(missingEndpointLabel = "GET /api/support/threads", call = { api.supportThreads("Bearer $token") }) { raw ->
            LudoJsonParsers.parseSupportThreads(raw)
        }

    suspend fun createSupportThread(token: String, subject: String): ApiResult<SupportThreadDto> =
        safeRawCall(
            missingEndpointLabel = "POST /api/support/threads",
            call = { api.createSupportThread("Bearer $token", CreateSupportThreadRequest(subject.trim())) }
        ) { raw ->
            LudoJsonParsers.parseSingleSupportThread(raw, fallbackSubject = subject.trim(), fallbackMessage = "")
        }

    suspend fun getSupportMessages(token: String, threadId: String): ApiResult<List<SupportMessageDto>> =
        safeRawCall(
            missingEndpointLabel = "GET /api/support/threads/$threadId/messages",
            call = { api.supportMessages("Bearer $token", threadId) }
        ) { raw ->
            LudoJsonParsers.parseSupportMessages(raw, threadId)
        }

    suspend fun sendSupportMessage(token: String, threadId: String, message: String): ApiResult<SupportMessageDto?> =
        safeRawCall(
            missingEndpointLabel = "POST /api/support/threads/$threadId/messages",
            call = { api.sendSupportMessage("Bearer $token", threadId, SendSupportMessageRequest(message.trim())) }
        ) { raw ->
            LudoJsonParsers.parseSingleSupportMessage(raw, threadId)
        }

    suspend fun markSupportThreadRead(token: String, threadId: String): ApiResult<Unit> =
        safeRawCall(
            missingEndpointLabel = "POST /api/support/threads/$threadId/read",
            call = { api.markSupportThreadRead("Bearer $token", threadId) }
        ) {
            Unit
        }

    private suspend fun <T> safeRawCall(
        missingEndpointLabel: String? = null,
        call: suspend () -> Response<ResponseBody>,
        mapper: (String) -> T
    ): ApiResult<T> {
        return try {
            val response = call()
            if (response.isSuccessful) {
                val raw = response.body()?.string().orEmpty()
                if (raw.isBlank()) {
                    ApiResult.Error("Server returned an empty response body.")
                } else {
                    ApiResult.Success(mapper(raw))
                }
            } else {
                mapErrorResponse(response.code(), response.errorBody()?.string(), missingEndpointLabel)
            }
        } catch (_: SocketTimeoutException) {
            ApiResult.Error(
                message = "Server request timed out. Please check your internet connection and try again.",
                isTimeout = true,
                isNetworkError = true
            )
        } catch (_: IOException) {
            ApiResult.Error(
                message = "Unable to connect to ${AppConfig.SERVER_URL}. Please verify your internet connection.",
                isNetworkError = true
            )
        } catch (e: Exception) {
            ApiResult.Error(message = AppMessages.formatServerError(e.localizedMessage))
        }
    }

    private fun mapErrorResponse(
        code: Int,
        rawError: String?,
        missingEndpointLabel: String?
    ): ApiResult.Error {
        val parsedMsg = runCatching {
            if (!rawError.isNullOrBlank()) {
                val err = errorAdapter.fromJson(rawError)
                err?.error ?: err?.message
            } else null
        }.getOrNull()

        val isAuth = code == 401 || code == 403
        val isMissing = code == 404 || code == 405 || code == 501
        val message = when {
            isMissing && missingEndpointLabel != null ->
                "Backend endpoint $missingEndpointLabel is not implemented on the server yet."
            !parsedMsg.isNullOrBlank() -> AppMessages.formatServerError(parsedMsg)
            code == 401 || code == 403 -> "Your session has expired or authentication failed. Please log in again."
            code == 404 -> "Requested server endpoint was not found (404)."
            code >= 500 -> "Server encountered an internal error ($code). Please try again later."
            else -> "Request failed with HTTP status $code."
        }
        return ApiResult.Error(
            message = message,
            isAuthError = isAuth,
            isEndpointMissing = isMissing
        )
    }
}

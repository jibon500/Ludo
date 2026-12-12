package com.example

import com.example.data.model.AppMessages
import com.example.data.model.DepositRequest
import com.example.data.model.ForgotPasswordRequest
import com.example.data.model.GameState
import com.example.data.model.PlayerState
import com.example.data.model.RegisterRequest
import com.example.data.model.ResetPasswordRequest
import com.example.data.model.ServerNotificationDto
import com.example.data.model.SupportMessageDto
import com.example.data.model.SupportThreadDto
import com.example.data.model.TierDto
import com.example.data.model.WalletTransactionDto
import com.example.data.model.WithdrawRequest
import com.example.data.remote.LudoJsonParsers
import com.example.data.remote.LudoStateParser
import com.example.domain.LudoEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LudoUnitTest {

    @Test
    fun ludoEngineGeometryAndMovesAreExact() {
        assertEquals(52, LudoEngine.OUTER_TRACK.size)
        assertEquals(0, LudoEngine.absTrackSquare(0, 0))
        assertEquals(13, LudoEngine.absTrackSquare(1, 0))
        assertEquals(26, LudoEngine.absTrackSquare(2, 0))
        assertEquals(39, LudoEngine.absTrackSquare(3, 0))
        assertEquals(11, LudoEngine.absTrackSquare(1, 50))

        // Verify all 8 safe squares on the 15x15 grid
        for (safeIdx in LudoEngine.SAFE_ABSOLUTE) {
            val (c, r) = LudoEngine.OUTER_TRACK[safeIdx]
            assertTrue("Expected ($c, $r) at $safeIdx to be safe", LudoEngine.isSafeCell(c, r))
        }

        // Token move legality
        assertFalse(LudoEngine.canTokenMove(-1, 5))
        assertTrue(LudoEngine.canTokenMove(-1, 6))
        assertTrue(LudoEngine.canTokenMove(50, 6))
        assertFalse(LudoEngine.canTokenMove(52, 5))
        assertFalse(LudoEngine.canTokenMove(56, 1))
        assertFalse(LudoEngine.canTokenMove(-1, 3))

        // Step path generation
        assertEquals(listOf(4, 5, 6, 7), LudoEngine.buildStepPath(4, 7))
        assertEquals(listOf(12, -1), LudoEngine.buildStepPath(12, -1))
    }

    @Test
    fun gameStateTurnAndMoveRulesWork() {
        val rollingState = GameState(
            code = "MM101",
            status = "playing",
            turn = 1,
            dice = null,
            canRollExplicit = null,
            winnerSeat = null,
            winnerName = null,
            deadlineMillis = 1765500000000L,
            hostName = "Sagor",
            hostSeat = 0,
            players = listOf(
                PlayerState(0, "Sagor", listOf(-1, 0, 14, 56), true),
                PlayerState(1, "Rahim", listOf(2, 5, -1, -1), false)
            ),
            tierId = 3,
            entryFee = 30L,
            prizePool = 117L
        )
        assertTrue(rollingState.isPlaying)
        assertFalse(rollingState.isFinished)
        assertTrue(rollingState.canCurrentPlayerRoll())
        assertFalse(rollingState.canCurrentPlayerMove())

        val movingState = rollingState.copy(dice = 6)
        assertFalse(movingState.canCurrentPlayerRoll())
        assertTrue(movingState.canCurrentPlayerMove())
    }

    @Test
    fun winnerResolutionHandlesSeatOrName() {
        val bySeat = GameState(
            code = "WIN01",
            status = "finished",
            turn = 0,
            dice = null,
            canRollExplicit = false,
            winnerSeat = 2,
            winnerName = null,
            deadlineMillis = null,
            hostName = "A",
            hostSeat = 0,
            players = listOf(
                PlayerState(0, "A", listOf(56, 10, 0, -1), true),
                PlayerState(2, "Karim", listOf(56, 56, 56, 56), true)
            )
        )
        assertTrue(bySeat.isFinished)
        assertEquals("Karim", bySeat.resolvedWinnerPlayer?.name)

        val byName = bySeat.copy(winnerSeat = null, winnerName = "A")
        assertEquals(0, byName.resolvedWinnerPlayer?.seat)
    }

    @Test
    fun errorTranslationsAndWalletTierContractsAreValid() {
        assertEquals("Insufficient coin balance.", AppMessages.formatServerError("Insufficient coins"))
        assertEquals("This match has already started.", AppMessages.formatServerError("Game already started"))
        assertEquals("Red", AppMessages.seatColorName(0))
        assertTrue(LudoStateParser.isAuthConnectError("Invalid JWT token"))
        assertTrue(LudoStateParser.isAuthConnectError("auth"))
        assertFalse(LudoStateParser.isAuthConnectError("java.net.SocketTimeoutException"))

        val tier = TierDto(id = 3, name = "30 Taka", fee = 30L, commissionPerPlayer = 0.6)
        assertEquals(30L, tier.fee)

        val dep = DepositRequest(method = "bKash", senderNumber = "01711111111", trxId = "TRX999", amount = 100L)
        assertEquals("01711111111", dep.senderNumber)
        assertEquals("TRX999", dep.trxId)

        val wd = WithdrawRequest(method = "Nagad", number = "01822222222", amount = 200L)
        assertEquals("01822222222", wd.number)
    }

    @Test
    fun serverNotificationsSupportChatAndTransactionsModelsAreValid() {
        val notif = ServerNotificationDto(
            id = "n1",
            title = "Deposit Approved",
            body = "৳200 credited to your wallet",
            type = "deposit",
            isRead = false,
            createdAt = "2026-12-12 06:00:00"
        )
        assertFalse(notif.isRead)
        assertEquals("deposit", notif.type)

        val thread = SupportThreadDto(
            id = "t1",
            subject = "Deposit Pending",
            status = "open",
            unreadCount = 2,
            lastMessage = "Please share TrxID"
        )
        assertEquals(2, thread.unreadCount)

        val userMsg = SupportMessageDto(
            id = "m1",
            threadId = "t1",
            senderRole = "user",
            senderName = "Rafi",
            body = "Sent TrxID"
        )
        val adminMsg = SupportMessageDto(
            id = "m2",
            threadId = "t1",
            senderRole = "admin",
            senderName = "Admin",
            body = "Approved"
        )
        val staffMsg = adminMsg.copy(id = "m3", senderRole = "support")
        assertFalse(userMsg.isAdmin)
        assertTrue(adminMsg.isAdmin)
        assertTrue(staffMsg.isAdmin)

        val tx = WalletTransactionDto(
            id = "tx1",
            type = "withdraw_refund",
            amount = 200L,
            balanceAfter = 1250L,
            method = "bKash",
            number = "01711111111",
            status = "approved",
            adminNote = "Refunded due to invalid number"
        )
        assertEquals(1250L, tx.balanceAfter)
        assertEquals("Refunded due to invalid number", tx.adminNote)

        val mm = com.example.data.model.MatchmakingState(
            isSearching = true,
            tierId = 2,
            tierName = "20 Taka",
            entryFee = 20L,
            queueSize = 1,
            requiredPlayers = 2,
            matchedPlayers = listOf("Rafi")
        )
        assertTrue(mm.isSearching)
        assertEquals(2, mm.tierId)
        assertEquals(20L, mm.entryFee)
        assertEquals(1, mm.matchedPlayers.size)

        val reg = RegisterRequest(
            username = "rafi_007",
            email = "rafi@gmail.com",
            password = "secret123",
            confirmPassword = "secret123",
            referral = "REF2026"
        )
        assertEquals("rafi@gmail.com", reg.email)
        assertEquals("secret123", reg.confirmPassword)
        assertEquals("REF2026", reg.referral)
        assertEquals("Not enough balance", AppMessages.formatServerError("Not enough balance"))

        val forgot = ForgotPasswordRequest(email = "rafi@gmail.com")
        assertEquals("rafi@gmail.com", forgot.email)
        val reset = ResetPasswordRequest(
            email = "rafi@gmail.com",
            code = "482910",
            newPassword = "newpass123",
            confirmPassword = "newpass123"
        )
        assertEquals("482910", reset.code)
    }

    @Test
    fun pendingWalletHistoryFormattingAndVoiceDefaultsAreValid() {
        val pendingDeposit = WalletTransactionDto(
            id = "dep_42",
            type = "deposit",
            amount = 500L,
            method = "bKash",
            senderNumber = "01711111111",
            trxId = "TRX8899",
            status = "pending",
            amountValue = 500.0
        )
        assertEquals("+৳500", pendingDeposit.formattedSignedAmount())

        val pendingWithdraw = WalletTransactionDto(
            id = "wd_19",
            type = "withdraw",
            amount = 200L,
            method = "Nagad",
            number = "01822222222",
            status = "pending",
            amountValue = 200.0
        )
        assertEquals("-৳200", pendingWithdraw.formattedSignedAmount())

        val entryDeduction = WalletTransactionDto(
            id = "tx_77",
            type = "entry",
            amount = 30L,
            status = "completed",
            amountValue = -30.5
        )
        assertEquals("-৳30.5", entryDeduction.formattedSignedAmount())

        val voiceDefaults = com.example.ui.AppUiState()
        assertFalse(voiceDefaults.micEnabled)
        assertTrue(voiceDefaults.speakerEnabled)
        assertFalse(voiceDefaults.micPermissionDenied)

        val threePlayerState = GameState(
            code = "MM300",
            status = "playing",
            turn = 2,
            dice = 4,
            canRollExplicit = false,
            winnerSeat = null,
            winnerName = null,
            deadlineMillis = null,
            hostName = null,
            hostSeat = null,
            players = listOf(
                PlayerState(0, "P1", listOf(-1, -1, -1, -1), true),
                PlayerState(1, "P2", listOf(0, -1, -1, -1), true),
                PlayerState(2, "P3", listOf(5, -1, -1, -1), true)
            )
        )
        assertEquals(listOf(0, 1, 2), threePlayerState.players.map { it.seat }.sorted())
        assertTrue(threePlayerState.canCurrentPlayerMove())
    }

    @Test
    fun backendJsonParsersHandleFractionalDecimalsUnreadAndCanWithdraw() {
        val authRaw = """
            {"token":"jwt123","user":{"username":"rafi_007","email":"rafi@gmail.com","coins":58.8,"referralCode":"RAFI99"}}
        """.trimIndent()
        val auth = LudoJsonParsers.parseAuthResponse(authRaw)
        assertEquals("jwt123", auth.token)
        assertEquals("rafi_007", auth.user.username)
        assertEquals("rafi@gmail.com", auth.user.email)
        assertEquals(58.8, auth.user.coinsValue, 0.001)
        assertEquals("RAFI99", auth.user.referralCode)

        val me = LudoJsonParsers.parseMeResponse("""{"username":"rafi_007","email":"rafi@gmail.com","coins":39.2,"referralCode":"RAFI99"}""")
        assertEquals("rafi@gmail.com", me.email)
        assertEquals(39.2, me.coinsValue, 0.001)
        assertEquals("RAFI99", me.referralCode)

        // parseTiersList must filter out free or 0%-commission tiers
        val tiers = LudoJsonParsers.parseTiersList(
            """[
                {"id":1,"name":"Free Practice","fee":0,"commissionPerPlayer":0},
                {"id":2,"name":"Zero Comm","fee":50,"commissionPercent":0,"commissionPerPlayer":0},
                {"id":3,"name":"30 Taka","fee":30,"commissionPercent":5,"commissionPerPlayer":1.5}
            ]"""
        )
        assertEquals(1, tiers.size)
        assertEquals(30.0, tiers[0].feeValue, 0.001)
        assertEquals(5.0, tiers[0].commissionPercent, 0.001)
        assertEquals(1.5, tiers[0].commissionPerPlayer, 0.001)
        assertTrue(tiers[0].hasValidCommission)
        assertEquals(57.0, tiers[0].estimatedPrizePool(2), 0.001)
        assertEquals(85.5, tiers[0].estimatedPrizePool(3), 0.001)
        assertEquals(114.0, tiers[0].estimatedPrizePool(4), 0.001)

        // When canWithdraw=true and withdrawRequiresDeposit=true, withdrawRestriction must stay null
        val walletAllowed = LudoJsonParsers.parseWalletOverview(
            """
            {
              "balance": 158.8,
              "canWithdraw": true,
              "withdrawRequiresDeposit": true,
              "withdrawMethods": ["bKash", "Nagad"],
              "referralCode": "RAFI99",
              "referralBonus": 25.5,
              "referralCount": 3,
              "referralOn": "first_deposit",
              "pay_accounts": [{"method": "bKash", "number": "01700000000", "enabled": true}],
              "minDeposit": 50,
              "maxDeposit": 10000,
              "minWithdraw": 100,
              "maxWithdraw": 5000
            }
            """.trimIndent()
        )
        assertEquals(158.8, walletAllowed.balanceValue, 0.001)
        assertTrue(walletAllowed.canWithdraw)
        assertNull(walletAllowed.withdrawRestriction)
        assertEquals("RAFI99", walletAllowed.referralCode)
        assertEquals(25.5, walletAllowed.referralBonus, 0.001)
        assertEquals(3, walletAllowed.referralCount)
        assertEquals(listOf("bKash", "Nagad"), walletAllowed.withdrawMethods)

        val walletRestricted = LudoJsonParsers.parseWalletOverview(
            """{"balance": 50, "canWithdraw": false, "withdrawRequiresDeposit": true}"""
        )
        assertFalse(walletRestricted.canWithdraw)
        assertTrue(walletRestricted.withdrawRestriction?.contains("approved deposit") == true)

        val supportThreads = LudoJsonParsers.parseSupportThreads(
            """{"threads":[{"id": 12, "subject": "Pending Deposit", "status": "open", "unread": 3, "lastMessage": "Hi"}]}"""
        )
        assertEquals(1, supportThreads.size)
        assertEquals("12", supportThreads[0].id)
        assertEquals(3, supportThreads[0].unreadCount)

        val game = LudoStateParser.parseGameState(
            """{"code":"MM42","status":"playing","turn":0,"entryFee":30,"prizePool":58.8,"players":[{"seat":0,"name":"rafi_007","tokens":[-1,-1,-1,-1],"online":true}]}"""
        )
        assertEquals(58.8, game?.prizePoolValue ?: 0.0, 0.001)
        assertEquals(30.0, game?.entryFeeValue ?: 0.0, 0.001)
    }

    @Test
    fun appMessagesValidationAndFormattingHelpersMatchServerRules() {
        assertTrue(AppMessages.isValidUsername("rafi_007"))
        assertFalse(AppMessages.isValidUsername("ab"))
        assertFalse(AppMessages.isValidUsername("rafi@gmail.com"))
        assertTrue(AppMessages.isValidEmail("rafi_007@gmail.com"))
        assertFalse(AppMessages.isValidEmail("invalid-email"))
        assertFalse(AppMessages.isValidEmail("rafi@domain"))
        assertTrue(AppMessages.isValidPassword("123456"))
        assertFalse(AppMessages.isValidPassword("12345"))
        assertEquals("+8801711223344", AppMessages.normalizePhone(" +880 1711-223344 "))
        assertTrue(AppMessages.isValidPhone("+880 1711-223344"))
        assertFalse(AppMessages.isValidPhone("12345"))
        assertTrue(AppMessages.isValidTrxId("9K8A7B6C5D"))
        assertFalse(AppMessages.isValidTrxId("AB-12"))
        assertEquals("৳58.8", AppMessages.formatTaka(58.8))
        assertEquals("৳100", AppMessages.formatTaka(100.0))
    }

    @Test
    fun referralPaymentImagesAndMatchInviteNotificationParsersWork() {
        val wallet = LudoJsonParsers.parseWalletOverview(
            """
            {
              "balance": 240,
              "signupBonus": 20,
              "referralCode": "JIBON1",
              "referralMode": "multi",
              "referralBonusType": "percent",
              "referralTotalEarned": 75.5,
              "referralLevels": [
                {"level": 1, "bonus": 5},
                {"level": 2, "bonus": 2},
                {"level": 3, "bonus": 1}
              ],
              "payAccounts": [
                {"method": "bKash", "number": "01711111111", "note": "Send Money", "imageUrl": "/uploads/payments/bkash.png"}
              ],
              "withdrawMethods": ["bKash", "Nagad"],
              "withdrawMethodItems": [
                {"method": "Nagad", "note": "Personal", "imageUrl": "https://cdn.example.com/nagad.png"}
              ]
            }
            """.trimIndent()
        )
        assertEquals(20.0, wallet.signupBonus, 0.001)
        assertEquals("multi", wallet.referralMode)
        assertEquals("percent", wallet.referralBonusType)
        assertEquals(75.5, wallet.referralTotalEarned, 0.001)
        assertEquals(3, wallet.referralLevels.size)
        assertEquals("https://ludo.8com.shop/uploads/payments/bkash.png", wallet.methods.first().imageUrl)
        assertEquals("https://cdn.example.com/nagad.png", wallet.withdrawMethodItems.first().imageUrl)

        val referral = LudoJsonParsers.parseReferralOverview(
            """
            {
              "referralCode": "JIBON1",
              "inviteMessage": "Join now!",
              "referralMode": "multi",
              "referralOn": "first_deposit",
              "referralBonusType": "fixed",
              "signupBonus": 20,
              "referralBonus": 15,
              "levels": [{"level": 1, "bonus": 15}, {"level": 2, "bonus": 5}],
              "levelCounts": [{"level": 1, "count": 4}, {"level": 2, "count": 9}],
              "directCount": 4,
              "teamCount": 13,
              "totalEarned": 105,
              "recentReferrals": [{"id": 7, "username": "karim", "firstDepositPaid": true}],
              "recentCommissions": [{"id": 22, "level": 2, "amount": 5, "source": "first_deposit", "fromUsername": "rahim"}]
            }
            """.trimIndent()
        )
        assertEquals("JIBON1", referral.referralCode)
        assertEquals("multi", referral.referralMode)
        assertEquals(13, referral.teamCount)
        assertEquals(105.0, referral.totalEarned, 0.001)
        assertEquals(2, referral.levels.size)
        assertEquals(9, referral.levels[1].count)
        assertEquals("karim", referral.recentReferrals[0].username)
        assertTrue(referral.recentReferrals[0].firstDepositPaid)
        assertEquals(2, referral.recentCommissions[0].level)
        assertEquals("rahim", referral.recentCommissions[0].fromUsername)

        val notifs = LudoJsonParsers.parseNotificationsList(
            """
            {
              "notifications": [
                {
                  "id": 99,
                  "title": "Match Starting!",
                  "body": "Rafi is waiting in 30 Taka (4P)",
                  "type": "match_invite",
                  "link": "/match?tierId=3&players=4"
                }
              ]
            }
            """.trimIndent()
        )
        assertEquals(1, notifs.size)
        assertEquals("match_invite", notifs[0].type)
        assertEquals(3, notifs[0].tierId)
        assertEquals(4, notifs[0].playerCount)
    }

    @Test
    fun twoPlayerOppositeSeatsLastRollAndLeftParsingWork() {
        val state = LudoStateParser.parseGameState(
            """
            {
              "code": "OP202",
              "status": "playing",
              "turn": 2,
              "dice": 6,
              "lastRoll": {"seat": 2, "value": 6, "seq": 5},
              "players": [
                {"seat": 0, "name": "RedPlayer", "tokens": [10, -1, -1, -1], "online": true, "left": false},
                {"seat": 2, "name": "YellowPlayer", "tokens": [22, 0, -1, -1], "online": true, "left": false}
              ]
            }
            """.trimIndent()
        )
        assertNotNull(state)
        assertEquals(listOf(0, 2), state!!.players.map { it.seat })
        assertEquals(2, state.turn)
        assertEquals(6, state.dice)
        assertNotNull(state.lastRoll)
        assertEquals(2, state.lastRoll!!.seat)
        assertEquals(6, state.lastRoll!!.value)
        assertEquals(5L, state.lastRoll!!.seq)
        assertFalse(state.players[0].left)

        val afterLeave = LudoStateParser.parseGameState(
            """
            {
              "code": "OP303",
              "status": "playing",
              "turn": 1,
              "dice": null,
              "players": [
                {"seat": 0, "name": "Leaver", "tokens": [-1, -1, -1, -1], "online": false, "left": true},
                {"seat": 1, "name": "P2", "tokens": [5, -1, -1, -1], "online": true, "left": false},
                {"seat": 2, "name": "P3", "tokens": [12, -1, -1, -1], "online": true, "left": false}
              ]
            }
            """.trimIndent()
        )
        assertNotNull(afterLeave)
        assertTrue(afterLeave!!.players[0].left)
        assertFalse(afterLeave.players[1].left)
        assertTrue(com.example.ui.AppUiState().soundEnabled)
    }
}

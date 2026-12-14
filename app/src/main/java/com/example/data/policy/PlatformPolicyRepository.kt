package com.example.data.policy

import com.example.data.WalletEconomyCalculator
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Firestore repository for LALA LIVE CEO-editable Platform Policies, Tiered Exchanges,
 * Verified Task Claims, Golden Host Applications, Referrals, Host Violations, and Leaderboard Claims.
 */
class PlatformPolicyRepository(
    private val db: FirebaseFirestore
) {
    private fun policyActiveRef() = db.collection("platform_policy_configs").document("active")

    fun observeActivePolicy(): Flow<PlatformPolicyConfig> = callbackFlow {
        val reg = policyActiveRef().addSnapshotListener { snap, err ->
            if (err != null) {
                trySend(PlatformPolicyConfig())
                return@addSnapshotListener
            }
            val parsed = snap?.toObject(PlatformPolicyConfig::class.java)
            if (parsed != null && parsed.agentLevels.size == 5) {
                trySend(parsed)
            } else if (parsed != null) {
                trySend(parsed.copy(agentLevels = PlatformPolicyConfig.defaultFiveAgentLevels()))
            } else {
                trySend(PlatformPolicyConfig())
            }
        }
        awaitClose { reg.remove() }
    }

    fun observeMyExchangeTransactions(uid: String): Flow<List<ExchangeTransactionRecord>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("exchange_transactions")
            .whereEqualTo("userId", uid)
            .limit(80)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents.orEmpty()
                    .mapNotNull { doc -> doc.toObject(ExchangeTransactionRecord::class.java)?.copy(id = doc.id) }
                    .sortedByDescending { it.createdAtMillis }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeMyTaskClaims(uid: String): Flow<List<TaskClaimRecord>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("task_claims")
            .whereEqualTo("userId", uid)
            .limit(120)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents.orEmpty()
                    .mapNotNull { doc -> doc.toObject(TaskClaimRecord::class.java)?.copy(id = doc.id) }
                    .sortedByDescending { it.createdAtMillis }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeMyGoldenHostApplications(uid: String): Flow<List<GoldenHostApplicationRecord>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("golden_host_applications")
            .whereEqualTo("hostUid", uid)
            .limit(20)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents.orEmpty()
                    .mapNotNull { doc -> doc.toObject(GoldenHostApplicationRecord::class.java)?.copy(id = doc.id) }
                    .sortedByDescending { it.createdAtMillis }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeMyReferrals(uid: String): Flow<List<ReferralRecord>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("referrals")
            .whereEqualTo("inviterUid", uid)
            .limit(100)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents.orEmpty()
                    .mapNotNull { doc -> doc.toObject(ReferralRecord::class.java)?.copy(id = doc.id) }
                    .sortedByDescending { it.createdAtMillis }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeHostViolations(uid: String, isAgencyOwner: Boolean): Flow<List<HostViolationRecord>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val field = if (isAgencyOwner) "agencyUid" else "hostUid"
        val reg = db.collection("host_violations")
            .whereEqualTo(field, uid)
            .limit(50)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents.orEmpty()
                    .mapNotNull { doc -> doc.toObject(HostViolationRecord::class.java)?.copy(id = doc.id) }
                    .sortedByDescending { it.createdAtMillis }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeMyLeaderboardClaims(uid: String): Flow<List<LeaderboardClaimRecord>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("leaderboard_claims")
            .whereEqualTo("userId", uid)
            .limit(40)
            .addSnapshotListener { snap, _ ->
                val list = snap?.documents.orEmpty()
                    .mapNotNull { doc -> doc.toObject(LeaderboardClaimRecord::class.java)?.copy(id = doc.id) }
                    .sortedByDescending { it.createdAtMillis }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Atomic Tiered Gem -> User Wallet Coins OR Agency Tradable Coins exchange.
     * Enforces zero-minting invariant (`coinsCredited <= gemsSpent`) and records an immutable
     * `exchange_transactions/{txId}` + `walletTransactions` + `coinEconomyLedger` trail.
     */
    suspend fun executeTieredGemExchange(
        uid: String,
        userName: String,
        gemsAmount: Long,
        targetWalletType: String,
        policy: PlatformPolicyConfig
    ): Result<ExchangeTransactionRecord> = runCatching {
        val userRef = db.collection("users").document(uid)
        val nowMillis = System.currentTimeMillis()
        val txId = WalletEconomyCalculator.deterministicLedgerId("exch", "${uid}_${nowMillis}")
        val exRef = db.collection("exchange_transactions").document(txId)
        val walletTxRef = userRef.collection("walletTransactions").document(txId)
        val ecoRef = db.collection("coinEconomyLedger").document(txId)
        val isTradingWallet = targetWalletType == "agency_tradable_coins"

        var createdRecord: ExchangeTransactionRecord? = null

        db.runTransaction { tx ->
            val userSnap = tx.get(userRef)
            com.example.data.security.OwnerFinancialSecurityRepository.assertUserSnapshotNotRestricted(
                snap = userSnap,
                operation = com.example.data.security.FinancialOperationType.COIN_EXCHANGE
            )
            val curCoins = (userSnap.getLong("coinsBalance") ?: 0L).coerceAtLeast(0L)
            val curTradable = (userSnap.getLong("tradableCoinsBalance") ?: 0L).coerceAtLeast(0L)
            val curPoints = (userSnap.getLong("pointsBalance") ?: 0L).coerceAtLeast(0L)
            val curReward = (userSnap.getLong("rewardPointsBalance") ?: 0L).coerceAtLeast(0L)
            val curWd = (userSnap.getLong("withdrawalDiamonds") ?: curReward).coerceAtLeast(0L)
            val availableGems = maxOf(curReward, curWd) + curPoints

            val quote = PlatformPolicyEngine.computeTieredGemToCoinExchange(
                gemsToExchange = gemsAmount,
                availableGems = availableGems,
                targetWalletType = targetWalletType,
                config = policy
            ).getOrThrow()

            val debit = WalletEconomyCalculator.computePointsDebitLong(
                pointsBalance = curPoints,
                rewardPointsBalance = curReward,
                withdrawalDiamonds = curWd,
                debitAmount = quote.gemsInput,
                minimumAllowed = 1L
            ).getOrThrow()

            val newCoinsBalance = if (isTradingWallet) curCoins else curCoins + quote.coinsOutput
            val newTradableBalance = if (isTradingWallet) curTradable + quote.coinsOutput else curTradable
            val updatedTargetBalance = if (isTradingWallet) newTradableBalance else newCoinsBalance

            val userUpdates = mutableMapOf<String, Any>(
                "pointsBalance" to debit.newPointsBalance,
                "rewardPointsBalance" to debit.newRewardPointsBalance,
                "withdrawalDiamonds" to debit.newWithdrawalDiamonds,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isTradingWallet) {
                userUpdates["tradableCoinsBalance"] = newTradableBalance
            } else {
                userUpdates["coinsBalance"] = newCoinsBalance
            }
            tx.update(userRef, userUpdates)

            val rec = ExchangeTransactionRecord(
                id = txId,
                userId = uid,
                userName = userName.ifBlank { "Creator" }.take(60),
                targetWalletType = targetWalletType,
                gemsSpent = quote.gemsInput,
                tierLabel = quote.tierLabel,
                appliedMultiplier = quote.appliedMultiplier,
                feeGems = quote.feeGems,
                coinsCredited = quote.coinsOutput,
                policyVersion = policy.version,
                status = "completed",
                createdAtMillis = nowMillis
            )
            createdRecord = rec

            tx.set(
                exRef,
                mapOf(
                    "id" to rec.id,
                    "userId" to rec.userId,
                    "userName" to rec.userName,
                    "targetWalletType" to rec.targetWalletType,
                    "gemsSpent" to rec.gemsSpent,
                    "tierLabel" to rec.tierLabel,
                    "appliedMultiplier" to rec.appliedMultiplier,
                    "feeGems" to rec.feeGems,
                    "coinsCredited" to rec.coinsCredited,
                    "policyVersion" to rec.policyVersion,
                    "status" to rec.status,
                    "createdAtMillis" to rec.createdAtMillis,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                walletTxRef,
                mapOf(
                    "userId" to uid,
                    "type" to "point_exchange",
                    "direction" to "gain",
                    "title" to "Exchange ${quote.gemsInput} Gems → ${quote.coinsOutput} Coins (${if (isTradingWallet) "Agent Wallet" else "User Wallet"} @ 1:${quote.appliedMultiplier})".take(120),
                    "accountType" to if (isTradingWallet) "Agent Account" else "Coins account",
                    "targetId" to txId.take(64),
                    "amount" to quote.coinsOutput,
                    "balanceAfter" to updatedTargetBalance,
                    "status" to "completed",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                ecoRef,
                WalletEconomyCalculator.buildEconomyLedgerPayload(
                    txId = txId,
                    senderUid = uid,
                    senderName = rec.userName,
                    receiverUid = uid,
                    receiverName = rec.userName,
                    transactionType = "points_exchange",
                    coinAmount = quote.coinsOutput,
                    diamondAmount = quote.gemsInput,
                    previousBalance = if (isTradingWallet) curTradable else curCoins,
                    newBalance = updatedTargetBalance,
                    currency = "MIXED",
                    status = "completed",
                    note = "${quote.tierLabel} @ 1:${quote.appliedMultiplier} -> ${if (isTradingWallet) "Coin Trading Wallet" else "User Wallet"}",
                    createdAtMillis = nowMillis,
                    serverTimestampValue = FieldValue.serverTimestamp()
                )
            )
        }.await()

        createdRecord ?: error("Exchange transaction failed.")
    }

    /**
     * Submits a policy-validated withdrawal request with transparent USD/local calculation
     * and atomic hold into `pendingWithdrawalDiamonds` + `withdrawalRequests` + `withdrawal_point_ledger`.
     */
    suspend fun saveBoundWithdrawalAccount(
        uid: String,
        countryName: String,
        methodId: String,
        methodName: String,
        accountAddress: String,
        holderName: String
    ): Result<Unit> = runCatching {
        require(uid.isNotBlank()) { "Sign in required." }
        val cleanAccount = accountAddress.trim().take(120)
        require(cleanAccount.length >= 3) { "Please enter a valid wallet address, Pay ID, or account number." }
        db.collection("users").document(uid).update(
            mapOf(
                "boundWithdrawalCountry" to countryName.trim().take(60),
                "boundWithdrawalMethodId" to methodId.trim().take(60),
                "boundWithdrawalMethodName" to methodName.trim().take(76),
                "boundWithdrawalAccount" to cleanAccount,
                "boundWithdrawalHolder" to holderName.trim().take(76),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    /**
     * Submits a policy-validated withdrawal request with transparent USD/local calculation
     * and atomic hold into `pendingWithdrawalDiamonds` + `withdrawalRequests` + `withdrawal_point_ledger` + `walletTransactions`.
     */
    suspend fun submitPolicyWithdrawal(
        uid: String,
        userName: String,
        gemsAmount: Long,
        paymentMethodId: String,
        currencyCode: String,
        accountDetails: String,
        roleType: String, // host | agent | agency
        policy: PlatformPolicyConfig,
        countryCode: String = "",
        countryName: String = ""
    ): Result<PlatformPolicyEngine.WithdrawalCalculationQuote> = runCatching {
        val cleanAccount = accountDetails.trim().take(110)
        require(cleanAccount.length >= 3) { "Please enter valid payout account details." }

        val userRef = db.collection("users").document(uid)
        val nowMillis = System.currentTimeMillis()
        val reqId = WalletEconomyCalculator.deterministicLedgerId("wdp", "${uid}_${nowMillis}")
        val reqRef = db.collection("withdrawalRequests").document(reqId)
        val walletTxRef = userRef.collection("walletTransactions").document(reqId)
        val ledgerRef = db.collection("withdrawal_point_ledger").document(reqId)
        val ecoRef = db.collection("coinEconomyLedger").document(reqId)

        var finalQuote: PlatformPolicyEngine.WithdrawalCalculationQuote? = null
        var resolvedHostLalaId = ""
        var resolvedHolderName = userName
        var resolvedCountryCode = countryCode
        var resolvedCountryName = countryName

        db.runTransaction { tx ->
            val snap = tx.get(userRef)
            com.example.data.security.OwnerFinancialSecurityRepository.assertUserSnapshotNotRestricted(
                snap = snap,
                operation = com.example.data.security.FinancialOperationType.DIAMOND_WITHDRAW
            )
            resolvedHostLalaId = snap.getString("lalaId").orEmpty()
            resolvedHolderName = snap.getString("boundWithdrawalHolder").orEmpty().ifBlank { userName }
            if (resolvedCountryCode.isBlank()) {
                resolvedCountryCode = snap.getString("countryCode").orEmpty()
            }
            if (resolvedCountryName.isBlank()) {
                resolvedCountryName = snap.getString("boundWithdrawalCountry").orEmpty()
                    .ifBlank { snap.getString("countryName").orEmpty() }
            }
            val curPoints = (snap.getLong("pointsBalance") ?: 0L).coerceAtLeast(0L)
            val curReward = (snap.getLong("rewardPointsBalance") ?: 0L).coerceAtLeast(0L)
            val curWd = (snap.getLong("withdrawalDiamonds") ?: curReward).coerceAtLeast(0L)
            val curPending = (snap.getLong("pendingWithdrawalDiamonds") ?: 0L).coerceAtLeast(0L)
            val available = maxOf(curReward, curWd) + curPoints

            val quote = PlatformPolicyEngine.computeWithdrawalQuote(
                gemsAmount = gemsAmount,
                availableGems = available,
                paymentMethodId = paymentMethodId,
                currencyOverride = currencyCode,
                config = policy
            ).getOrThrow()

            val debit = WalletEconomyCalculator.computePointsDebitLong(
                pointsBalance = curPoints,
                rewardPointsBalance = curReward,
                withdrawalDiamonds = curWd,
                debitAmount = quote.gemsAmount,
                minimumAllowed = 1L
            ).getOrThrow()

            val newPending = curPending + quote.gemsAmount
            finalQuote = quote

            tx.update(
                userRef,
                mapOf(
                    "pointsBalance" to debit.newPointsBalance,
                    "rewardPointsBalance" to debit.newRewardPointsBalance,
                    "withdrawalDiamonds" to debit.newWithdrawalDiamonds,
                    "pendingWithdrawalDiamonds" to newPending,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                reqRef,
                mapOf(
                    "id" to reqId,
                    "userId" to uid,
                    "userName" to userName.ifBlank { "Creator" }.take(60),
                    "amountPoints" to quote.gemsAmount,
                    "withdrawalPoints" to quote.withdrawalPoints,
                    "payoutMethod" to quote.methodName.take(60),
                    "methodId" to paymentMethodId,
                    "paymentMethodId" to paymentMethodId,
                    "accountHint" to cleanAccount,
                    "countryCode" to resolvedCountryCode.take(8),
                    "countryName" to resolvedCountryName.take(60),
                    "currencyCode" to quote.currencyCode,
                    "grossUsd" to quote.grossUsd,
                    "grossLocalAmount" to quote.grossLocalAmount,
                    "feeUsd" to quote.feeUsd,
                    "feePercent" to quote.feePercent,
                    "minFeeUsd" to quote.minFeeUsd,
                    "taxUsd" to quote.taxUsd,
                    "taxPercent" to quote.taxPercent,
                    "netUsd" to quote.netUsdPayout,
                    "netUsdPayout" to quote.netUsdPayout,
                    "netLocalAmount" to quote.netLocalPayout,
                    "netLocalPayout" to quote.netLocalPayout,
                    "roleType" to roleType,
                    "policyVersion" to policy.version,
                    "status" to "pending",
                    "createdAtMillis" to nowMillis,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                walletTxRef,
                mapOf(
                    "userId" to uid,
                    "type" to "withdrawal",
                    "direction" to "expense",
                    "title" to "Withdraw $${"%.2f".format(quote.grossUsd)} via ${quote.methodName} (Net $${"%.2f".format(quote.netUsdPayout)})".take(120),
                    "accountType" to "Reward Wallet",
                    "targetId" to reqId.take(64),
                    "amount" to quote.gemsAmount,
                    "balanceAfter" to debit.totalRemainingPoints,
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                ledgerRef,
                mapOf(
                    "id" to reqId,
                    "userId" to uid,
                    "roleType" to roleType,
                    "gemsLocked" to quote.gemsAmount,
                    "withdrawalPoints" to quote.withdrawalPoints,
                    "grossUsd" to quote.grossUsd,
                    "netLocalPayout" to quote.netLocalPayout,
                    "currencyCode" to quote.currencyCode,
                    "methodName" to quote.methodName,
                    "policyVersion" to policy.version,
                    "status" to "pending",
                    "createdAtMillis" to nowMillis,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                ecoRef,
                WalletEconomyCalculator.buildEconomyLedgerPayload(
                    txId = reqId,
                    senderUid = uid,
                    senderName = userName,
                    receiverUid = "platform_payout",
                    receiverName = quote.methodName,
                    transactionType = "withdrawal_submit",
                    diamondAmount = quote.gemsAmount,
                    previousBalance = available,
                    newBalance = debit.totalRemainingPoints,
                    currency = "DIAMONDS",
                    status = "pending",
                    note = "${quote.methodName} • Net $${"%.2f".format(quote.netUsdPayout)} (${"%.2f".format(quote.netLocalPayout)} ${quote.currencyCode})",
                    createdAtMillis = nowMillis,
                    serverTimestampValue = FieldValue.serverTimestamp()
                )
            )
        }.await()

        val committedQuote = finalQuote ?: error("Withdrawal quote failed.")

        // Publish automatically into the live P2P Payroll Pool with generated 20-digit Order Number
        com.example.data.payroll.PayrollRepository.publishPayrollOrderWithDb(
            db = db,
            withdrawalRequestId = reqId,
            hostUid = uid,
            hostName = userName,
            hostLalaId = resolvedHostLalaId,
            countryCode = resolvedCountryCode,
            countryName = resolvedCountryName,
            payoutMethod = committedQuote.methodName,
            accountHolderName = resolvedHolderName,
            accountNumber = cleanAccount,
            grossGems = committedQuote.gemsAmount
        )

        committedQuote
    }

    /**
     * Records an idempotent task reward claim (`task_claims/{uid}_{taskId}_{cycleKey}`).
     */
    suspend fun claimTaskReward(
        uid: String,
        task: PlatformTaskItemConfig,
        policyVersion: Int
    ): Result<TaskClaimRecord> = runCatching {
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT+8")
        }
        val cycleKey = fmt.format(Date())
        val claimId = WalletEconomyCalculator.deterministicLedgerId("tclm", "${uid}_${task.taskId}_${cycleKey}")
        val claimRef = db.collection("task_claims").document(claimId)
        val nowMillis = System.currentTimeMillis()

        val record = TaskClaimRecord(
            id = claimId,
            userId = uid,
            taskId = task.taskId,
            category = task.category,
            title = task.title.take(80),
            rewardAmount = task.rewardAmount,
            rewardCurrency = task.rewardCurrency,
            cycleKey = cycleKey,
            policyVersion = policyVersion,
            status = "claimed",
            createdAtMillis = nowMillis
        )

        val userRef = db.collection("users").document(uid)
        db.runTransaction { tx ->
            if (tx.get(claimRef).exists()) {
                throw IllegalStateException("Task already claimed for today's GMT+8 cycle.")
            }
            val userSnap = tx.get(userRef)
            val currentPoints = userSnap.getLong("rewardPointsBalance") ?: 0L
            val currentDiamonds = userSnap.getLong("withdrawalDiamonds") ?: 0L
            val currentTotalEarned = userSnap.getLong("totalEarnedDiamonds") ?: 0L

            tx.set(
                claimRef,
                mapOf(
                    "id" to record.id,
                    "userId" to record.userId,
                    "taskId" to record.taskId,
                    "category" to record.category,
                    "title" to record.title,
                    "rewardAmount" to record.rewardAmount,
                    "rewardCurrency" to record.rewardCurrency,
                    "cycleKey" to record.cycleKey,
                    "policyVersion" to record.policyVersion,
                    "status" to record.status,
                    "createdAtMillis" to record.createdAtMillis,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (record.rewardAmount > 0L && userSnap.exists()) {
                tx.update(
                    userRef,
                    mapOf(
                        "rewardPointsBalance" to (currentPoints + record.rewardAmount),
                        "withdrawalDiamonds" to (currentDiamonds + record.rewardAmount),
                        "totalEarnedDiamonds" to (currentTotalEarned + record.rewardAmount),
                        "lastTaskClaimId" to record.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()

        record
    }

    suspend fun submitGoldenHostApplication(
        hostUid: String,
        hostName: String,
        hostLalaId: String,
        agencyUid: String,
        agencyName: String,
        avgDailyMinutes: Int,
        targetTier: String,
        note: String
    ): Result<Unit> = runCatching {
        val nowMillis = System.currentTimeMillis()
        val appId = WalletEconomyCalculator.deterministicLedgerId("ghapp", "${hostUid}_${nowMillis}")
        db.collection("golden_host_applications").document(appId).set(
            mapOf(
                "id" to appId,
                "hostUid" to hostUid,
                "hostName" to hostName.ifBlank { "Host" }.take(60),
                "hostLalaId" to hostLalaId.take(24),
                "agencyUid" to agencyUid.take(128),
                "agencyName" to agencyName.take(80),
                "avgDailyLiveMinutes" to avgDailyMinutes.coerceIn(30, 1440),
                "weeklyTargetTier" to targetTier.take(40),
                "note" to note.trim().take(240),
                "status" to "pending",
                "createdAtMillis" to nowMillis,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun bindReferralCode(
        inviterCode: String,
        inviteeUid: String,
        inviteeName: String,
        inviteeVerified: Boolean,
        policy: PlatformPolicyConfig
    ): Result<Unit> = runCatching {
        val cleanCode = inviterCode.trim()
        require(cleanCode.length >= 4) { "Enter a valid inviter ID or referral code." }

        // Resolve inviter by lalaId or inviteCode from publicProfiles
        val matches = db.collection("publicProfiles")
            .whereEqualTo("lalaId", cleanCode)
            .limit(1)
            .get()
            .await()
        val inviterDoc = matches.documents.firstOrNull()
            ?: throw IllegalArgumentException("No LALA LIVE inviter found for code '$cleanCode'.")
        val inviterUid = inviterDoc.id

        val refId = WalletEconomyCalculator.deterministicLedgerId("ref", "${inviterUid}_${inviteeUid}")
        val existingSnap = db.collection("referrals").document(refId).get().await()
        val existingKeys = if (existingSnap.exists()) setOf("${inviterUid}_${inviteeUid}") else emptySet()

        PlatformPolicyEngine.validateReferralEligibility(
            inviterUid = inviterUid,
            inviteeUid = inviteeUid,
            inviteeVerified = inviteeVerified,
            alreadyClaimedPairKeys = existingKeys,
            config = policy
        ).getOrThrow()

        db.collection("referrals").document(refId).set(
            mapOf(
                "id" to refId,
                "inviterUid" to inviterUid,
                "inviterCode" to cleanCode.take(32),
                "inviteeUid" to inviteeUid,
                "inviteeName" to inviteeName.ifBlank { "Creator" }.take(60),
                "referralType" to "user",
                "stage" to if (inviteeVerified) "verified" else "registered",
                "rewardEarnedCoins" to policy.referralPolicy.directUserRegistrationBonusCoins,
                "antiFraudPassed" to true,
                "createdAtMillis" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun claimYesterdayLeaderboardReward(
        uid: String,
        boardType: String,
        rankPosition: Int,
        rewardGems: Long
    ): Result<LeaderboardClaimRecord> = runCatching {
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT+8")
        }
        val yesterdayMillis = System.currentTimeMillis() - 86_400_000L
        val dateKey = fmt.format(Date(yesterdayMillis))
        val claimId = WalletEconomyCalculator.deterministicLedgerId("lbclm", "${uid}_${boardType}_${dateKey}")
        val claimRef = db.collection("leaderboard_claims").document(claimId)

        val record = LeaderboardClaimRecord(
            id = claimId,
            userId = uid,
            boardType = boardType,
            cycleDateKey = dateKey,
            rankPosition = rankPosition.coerceIn(1, 100),
            rewardGems = rewardGems.coerceAtLeast(1L),
            status = "claimed",
            createdAtMillis = System.currentTimeMillis()
        )

        db.runTransaction { tx ->
            if (tx.get(claimRef).exists()) {
                throw IllegalStateException("Yesterday's $boardType leaderboard reward was already claimed.")
            }
            tx.set(
                claimRef,
                mapOf(
                    "id" to record.id,
                    "userId" to record.userId,
                    "boardType" to record.boardType,
                    "cycleDateKey" to record.cycleDateKey,
                    "rankPosition" to record.rankPosition,
                    "rewardGems" to record.rewardGems,
                    "status" to record.status,
                    "createdAtMillis" to record.createdAtMillis,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        record
    }
}

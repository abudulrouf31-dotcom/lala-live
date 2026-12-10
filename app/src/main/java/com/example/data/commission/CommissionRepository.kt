package com.example.data.commission

import android.util.Log
import com.example.data.AgentProfile
import com.example.data.GiftTransaction
import com.example.data.HostRecord
import com.example.data.StaffRole
import com.example.data.UserProfile
import com.example.data.WalletEconomyCalculator
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Locale
import java.util.UUID

/**
 * Firebase Firestore data layer for LALA LIVE's Monthly Agency Commission,
 * Host Eligible Coin Tracking, Direct 70/30 Coin Transfers, Separate Team Commission,
 * Audited Adjustments, Idempotent Payouts, and Commission Settings.
 *
 * Uses real Firestore data and atomic transactions; zero fake/mock entries.
 */
class CommissionRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private fun uid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User not authenticated")

    private suspend fun <T> safeCall(op: String, path: String, block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: Exception) {
            Log.e("CommissionRepository", "Firestore $op failed on $path: ${e.message}", e)
            Result.failure(e)
        }

    // ─────────────────────────────────────────────────────────────────────────
    // 1. REAL-TIME OBSERVERS
    // ─────────────────────────────────────────────────────────────────────────

    fun observeCommissionConfig(): Flow<AgencyCommissionConfig> = callbackFlow {
        val reg = db.collection("agencyCommissionConfigs").document("current")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(AgencyCommissionConfig())
                    return@addSnapshotListener
                }
                val parsed = snap?.toObject(
                    AgencyCommissionConfig::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: AgencyCommissionConfig()
                trySend(parsed)
            }
        awaitClose { reg.remove() }
    }

    fun observeAgencyMonthlyPerformance(monthKey: String, agencyUidFilter: String? = null): Flow<List<AgencyMonthlyPerformance>> =
        callbackFlow {
            var query: Query = db.collection("agencyMonthlyPerformance")
                .whereEqualTo("monthKey", monthKey)
            if (!agencyUidFilter.isNullOrBlank()) {
                query = query.whereEqualTo("agencyUid", agencyUidFilter)
            }
            val reg = query.limit(300).addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(AgencyMonthlyPerformance::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }.orEmpty().sortedByDescending { it.eligibleHostCoins }
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

    fun observeHostMonthlyPerformance(monthKey: String, agencyUidFilter: String? = null): Flow<List<HostMonthlyPerformance>> =
        callbackFlow {
            var query: Query = db.collection("hostMonthlyPerformance")
                .whereEqualTo("monthKey", monthKey)
            if (!agencyUidFilter.isNullOrBlank()) {
                query = query.whereEqualTo("agencyUid", agencyUidFilter)
            }
            val reg = query.limit(500).addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(HostMonthlyPerformance::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }.orEmpty().sortedByDescending { it.eligibleCoins }
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

    fun observeAgencyStatements(monthKey: String? = null, agencyUidFilter: String? = null): Flow<List<AgencyCommissionStatement>> =
        callbackFlow {
            var query: Query = db.collection("agencyCommissionStatements")
            if (!monthKey.isNullOrBlank()) {
                query = query.whereEqualTo("monthKey", monthKey)
            }
            if (!agencyUidFilter.isNullOrBlank()) {
                query = query.whereEqualTo("agencyUid", agencyUidFilter)
            }
            val reg = query.limit(400).addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(AgencyCommissionStatement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }.orEmpty().sortedWith(
                    compareByDescending<AgencyCommissionStatement> { it.monthKey }
                        .thenByDescending { it.totalEligibleCoins }
                )
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

    fun observeTeamStatements(monthKey: String? = null): Flow<List<TeamCommissionStatement>> =
        callbackFlow {
            var query: Query = db.collection("teamCommissionStatements")
            if (!monthKey.isNullOrBlank()) {
                query = query.whereEqualTo("monthKey", monthKey)
            }
            val reg = query.limit(400).addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(TeamCommissionStatement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }.orEmpty().sortedByDescending { it.earnedCommission }
                trySend(list)
            }
            awaitClose { reg.remove() }
        }

    fun observeCommissionAdjustments(): Flow<List<CommissionAdjustmentRecord>> = callbackFlow {
        val reg = db.collection("commissionAdjustments")
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(200)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(CommissionAdjustmentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeCommissionPayments(): Flow<List<CommissionPaymentRecord>> = callbackFlow {
        val reg = db.collection("commissionPayments")
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(200)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(CommissionPaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeCommissionAuditLogs(): Flow<List<CommissionAuditLog>> = callbackFlow {
        val reg = db.collection("commissionAuditLogs")
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(200)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(CommissionAuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeDirectCoinTransfers(userUid: String? = null): Flow<List<DirectCoinTransferRecord>> = callbackFlow {
        val query: Query = if (!userUid.isNullOrBlank()) {
            db.collection("directCoinTransfers").whereEqualTo("senderUid", userUid).limit(100)
        } else {
            db.collection("directCoinTransfers").orderBy("createdAtMillis", Query.Direction.DESCENDING).limit(200)
        }
        val reg = query.addSnapshotListener { snap, err ->
            if (err != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull { doc ->
                doc.toObject(DirectCoinTransferRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.copy(id = doc.id)
            }.orEmpty().sortedByDescending { it.createdAtMillis }
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 2. DIRECT COIN SENDING (STRICT 70% RECEIVER / 30% PLATFORM FORMULA)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Atomically sends coins directly to a recipient applying the strict 70/30 formula:
     * 10 coins sent -> 7 withdrawal diamonds/points to receiver, 3 platform accounting share.
     * Atomically debits sender coins, credits receiver withdrawalDiamonds/rewardPointsBalance/totalEarnedDiamonds
     * via FieldValue.increment (preserving PII isolation), prevents duplicate execution by idempotencyKey,
     * and writes immutable records to `directCoinTransfers`, `walletTransactions`, and `coinEconomyLedger`.
     */
    suspend fun sendDirectCoinsWithFormula(
        sender: UserProfile,
        receiverUid: String,
        receiverName: String,
        coinsAmount: Long,
        timezoneId: String = "UTC",
        idempotencyKey: String? = null
    ): Result<DirectCoinTransferRecord> {
        val myUid = uid()
        if (receiverUid.isBlank() || receiverUid == myUid) {
            return Result.failure(IllegalArgumentException("Choose a valid recipient account."))
        }
        if (coinsAmount <= 0L) {
            return Result.failure(IllegalArgumentException("Coins amount must be greater than zero."))
        }

        val split = MonthlyCommissionEngine.computeDirectSendSplit(coinsAmount, 70, 30)
        val nowMs = System.currentTimeMillis()
        val period = MonthlyCommissionEngine.getMonthPeriodForTimestamp(nowMs, timezoneId)
        val cleanKey = idempotencyKey?.trim()?.replace(Regex("[^a-zA-Z0-9_-]"), "")?.take(48)
        val txId = if (!cleanKey.isNullOrBlank()) {
            "dct_$cleanKey"
        } else {
            "dct_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        }

        // Resolve receiver's verified agency relationship if receiver is a bound host
        val hostSnap = runCatching { db.collection("hosts").document(receiverUid).get().await() }.getOrNull()
        val hostRecord = hostSnap?.toObject(HostRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val rawAgencyUid = hostRecord?.agencyUid.orEmpty()
        val boundAgencyUid = if (hostRecord != null && hostRecord.status == "active" && rawAgencyUid.isNotBlank()) {
            rawAgencyUid
        } else {
            ""
        }
        val boundAgencyName = if (boundAgencyUid.isNotBlank()) hostRecord?.agencyName.orEmpty() else ""

        return safeCall("CREATE", "directCoinTransfers/$txId") {
            val senderRef = db.collection("users").document(myUid)
            val receiverRef = db.collection("users").document(receiverUid)
            val senderTxRef = senderRef.collection("walletTransactions").document("wt_$txId")
            val receiverTxRef = receiverRef.collection("walletTransactions").document("wr_$txId")
            val transferRef = db.collection("directCoinTransfers").document(txId)
            val economyLedgerRef = db.collection("coinEconomyLedger").document(txId)

            val record = db.runTransaction { tx ->
                // Strict idempotency guard: reject duplicate submission
                if (tx.get(transferRef).exists()) {
                    throw IllegalStateException("Direct transfer $txId was already processed.")
                }

                val senderSnap = tx.get(senderRef)
                com.example.data.security.OwnerFinancialSecurityRepository.assertUserSnapshotNotRestricted(
                    snap = senderSnap,
                    operation = com.example.data.security.FinancialOperationType.COIN_TRANSFER
                )
                val liveCoins = (senderSnap.getLong("coinsBalance") ?: 0L).coerceAtLeast(0L)
                if (liveCoins < coinsAmount) {
                    throw IllegalStateException("Insufficient coins balance ($liveCoins available, need $coinsAmount).")
                }
                val newSenderCoins = (liveCoins - coinsAmount).coerceAtLeast(0L)
                tx.update(
                    senderRef,
                    mapOf(
                        "coinsBalance" to newSenderCoins,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                // Atomically credit receiver's withdrawal diamonds without reading receiver PII
                if (split.receiverWithdrawalPoints > 0L) {
                    tx.update(
                        receiverRef,
                        mapOf(
                            "withdrawalDiamonds" to FieldValue.increment(split.receiverWithdrawalPoints),
                            "rewardPointsBalance" to FieldValue.increment(split.receiverWithdrawalPoints),
                            "totalEarnedDiamonds" to FieldValue.increment(split.receiverWithdrawalPoints),
                            "lastDirectCoinTxId" to txId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val rec = DirectCoinTransferRecord(
                    id = txId,
                    senderUid = myUid,
                    senderName = sender.displayName.take(60),
                    receiverUid = receiverUid,
                    receiverName = receiverName.take(60),
                    coinsSent = split.coinsSent,
                    receiverWithdrawalPoints = split.receiverWithdrawalPoints,
                    platformShareCoins = split.platformShareCoins,
                    receiverPercent = split.receiverPercent,
                    platformPercent = split.platformPercent,
                    agencyUid = boundAgencyUid,
                    agencyName = boundAgencyName.take(80),
                    monthKey = period.monthKey,
                    status = "completed",
                    createdAtMillis = nowMs
                )

                tx.set(
                    transferRef,
                    mapOf(
                        "id" to rec.id,
                        "senderUid" to rec.senderUid,
                        "senderName" to rec.senderName,
                        "receiverUid" to rec.receiverUid,
                        "receiverName" to rec.receiverName,
                        "coinsSent" to rec.coinsSent,
                        "receiverWithdrawalPoints" to rec.receiverWithdrawalPoints,
                        "platformShareCoins" to rec.platformShareCoins,
                        "receiverPercent" to rec.receiverPercent,
                        "platformPercent" to rec.platformPercent,
                        "agencyUid" to rec.agencyUid,
                        "agencyName" to rec.agencyName,
                        "monthKey" to rec.monthKey,
                        "status" to rec.status,
                        "createdAtMillis" to rec.createdAtMillis,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    economyLedgerRef,
                    WalletEconomyCalculator.buildEconomyLedgerPayload(
                        txId = txId,
                        senderUid = myUid,
                        senderName = sender.displayName,
                        receiverUid = receiverUid,
                        receiverName = receiverName,
                        transactionType = "user_transfer",
                        coinAmount = split.coinsSent,
                        diamondAmount = split.receiverWithdrawalPoints,
                        platformShareCoins = split.platformShareCoins,
                        previousBalance = liveCoins,
                        newBalance = newSenderCoins,
                        currency = "MIXED",
                        status = "completed",
                        note = "Direct Coin Transfer (70% diamonds / 30% platform)",
                        createdAtMillis = nowMs,
                        serverTimestampValue = FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    senderTxRef,
                    mapOf(
                        "userId" to myUid,
                        "type" to "direct_sent",
                        "direction" to "expense",
                        "title" to "Direct Sent ${split.coinsSent} Coins to ${receiverName.take(30)}".take(120),
                        "accountType" to "Coins account",
                        "targetId" to receiverUid.take(64),
                        "amount" to split.coinsSent,
                        "balanceAfter" to newSenderCoins,
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    receiverTxRef,
                    mapOf(
                        "userId" to receiverUid,
                        "type" to "direct_received",
                        "direction" to "gain",
                        "title" to "Direct Received ${split.receiverWithdrawalPoints} 💎 (70%) from ${sender.displayName.take(26)}".take(120),
                        "accountType" to "Reward Wallet",
                        "targetId" to myUid.take(64),
                        "amount" to split.receiverWithdrawalPoints,
                        "balanceAfter" to split.receiverWithdrawalPoints,
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                rec
            }.await()

            record
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 3. CEO COMMISSION CONFIGURATION (AUDITED, NON-DESTRUCTIVE TO HISTORY)
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun saveCommissionConfig(
        adminName: String,
        newConfig: AgencyCommissionConfig,
        reason: String
    ): Result<AgencyCommissionConfig> {
        val adminUid = uid()
        val validated = MonthlyCommissionEngine.validateConfig(newConfig)
        if (validated.isFailure) return validated
        val clean = validated.getOrThrow()
        val cleanReason = reason.trim().ifBlank { "CEO updated commission tier configuration" }.take(240)

        return safeCall("UPDATE", "agencyCommissionConfigs/current") {
            val cfgRef = db.collection("agencyCommissionConfigs").document("current")
            val nowMs = System.currentTimeMillis()
            val auditId = "caud_cfg_$nowMs"
            val auditRef = db.collection("commissionAuditLogs").document(auditId)

            db.runTransaction { tx ->
                val prevSnap = tx.get(cfgRef)
                val prevVersion = (prevSnap.getLong("version") ?: 0L).toInt()
                val nextVersion = prevVersion + 1

                val tiersPayload = clean.tiers.map { t ->
                    mapOf(
                        "tierId" to t.tierId.ifBlank { "tier_${t.ratePercent}" },
                        "label" to t.label.trim().take(60),
                        "minCoins" to t.minCoins.coerceAtLeast(0L),
                        "ratePercent" to t.ratePercent.coerceIn(0, 100),
                        "enabled" to t.enabled
                    )
                }

                tx.set(
                    cfgRef,
                    mapOf(
                        "id" to "current",
                        "defaultRatePercent" to clean.defaultRatePercent,
                        "tiers" to tiersPayload,
                        "timezoneId" to clean.timezoneId.take(48),
                        "version" to nextVersion,
                        "effectiveFromMillis" to (clean.effectiveFromMillis.takeIf { it > 0L } ?: nowMs),
                        "directSendReceiverPercent" to 70,
                        "directSendPlatformPercent" to 30,
                        "teamRoleRates" to clean.teamRoleRates,
                        "updatedByUid" to adminUid,
                        "updatedByName" to adminName.take(60),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    auditRef,
                    mapOf(
                        "id" to auditId,
                        "adminUid" to adminUid,
                        "adminName" to adminName.take(60),
                        "actionType" to "CONFIG_UPDATED",
                        "targetId" to "agencyCommissionConfigs/current",
                        "agencyUid" to "",
                        "previousValue" to if (prevSnap.exists()) "v$prevVersion" else "default",
                        "newValue" to "v$nextVersion (${clean.tiers.size} tiers, default ${clean.defaultRatePercent}%)",
                        "reason" to cleanReason,
                        "createdAtMillis" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                clean.copy(
                    version = nextVersion,
                    updatedByUid = adminUid,
                    updatedByName = adminName
                )
            }.await()
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 4. MONTHLY RECONCILIATION & LIVE SYNC (REAL FIRESTORE DATA ONLY)
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Reconciles all verified real Firebase collections (`agents`, `hosts`, `giftTransactions`,
     * `directCoinTransfers`, `staffRoles`) for [year]/[month] into `hostMonthlyPerformance`,
     * `agencyMonthlyPerformance`, `agencyCommissionStatements`, and separate `teamCommissionStatements`.
     * Preserves all historical closed/paid statements without overwriting them.
     */
    suspend fun syncAndReconcileMonth(
        year: Int,
        month: Int,
        config: AgencyCommissionConfig,
        adminName: String
    ): Result<Pair<Int, Int>> = safeCall("WRITE", "agencyCommissionStatements") {
        val adminUid = uid()
        val period = MonthlyCommissionEngine.getMonthPeriodBounds(year, month, config.timezoneId)

        // 1. Fetch real agencies, hosts, gifts, direct transfers, existing statements, and staff roles
        val agentsSnap = db.collection("agents").limit(500).get().await()
        val agencies = agentsSnap.documents.mapNotNull { doc ->
            doc.toObject(AgentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.copy(agentUid = doc.id)
        }
        val agencyMap: Map<String, Pair<String, String>> = agencies.associate { ag ->
            ag.agentUid to (ag.agencyIdCode.orEmpty() to ag.agencyName)
        }

        val hostsSnap = db.collection("hosts").limit(1000).get().await()
        val bindings = hostsSnap.documents.mapNotNull { doc ->
            val h = doc.toObject(HostRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return@mapNotNull null
            val hostUid = h.hostUid.ifBlank { doc.id }
            val agencyUid = h.agencyUid.orEmpty()
            if (agencyUid.isBlank()) return@mapNotNull null
            val agMeta = agencyMap[agencyUid]
            HostAgencyBindingWindow(
                hostUid = hostUid,
                hostName = h.hostName,
                hostLalaId = h.hostLalaId,
                agencyUid = agencyUid,
                agencyIdCode = agMeta?.first.orEmpty(),
                agencyName = h.agencyName.orEmpty().ifBlank { agMeta?.second.orEmpty() },
                active = h.status == "active",
                verified = h.verified || h.status == "active",
                effectiveFromMillis = h.createdAt?.toDate()?.time ?: 0L,
                effectiveUntilMillis = 0L
            )
        }

        val giftsSnap = db.collection("giftTransactions").limit(2000).get().await()
        val giftTxs = giftsSnap.documents.mapNotNull { doc ->
            val g = doc.toObject(GiftTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return@mapNotNull null
            val ts = g.createdAt?.toDate()?.time ?: return@mapNotNull null
            EligibleEarningTransaction(
                txId = "gift_${doc.id}",
                sourceType = "gift",
                senderUid = g.senderUid,
                hostUid = g.receiverUid,
                agencyUid = g.agencyUid.orEmpty(),
                coinsAmount = g.coinsSpent.toLong(),
                status = "completed",
                timestampMillis = ts
            )
        }

        val directSnap = db.collection("directCoinTransfers")
            .whereEqualTo("monthKey", period.monthKey)
            .limit(2000)
            .get()
            .await()
        val directTxs = directSnap.documents.mapNotNull { doc ->
            val d = doc.toObject(DirectCoinTransferRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return@mapNotNull null
            EligibleEarningTransaction(
                txId = "direct_${doc.id}",
                sourceType = "direct_send",
                senderUid = d.senderUid,
                hostUid = d.receiverUid,
                agencyUid = d.agencyUid,
                coinsAmount = d.coinsSent,
                status = d.status,
                timestampMillis = d.createdAtMillis.takeIf { it > 0L } ?: (d.createdAt?.toDate()?.time ?: 0L)
            )
        }

        val existingStmtSnap = db.collection("agencyCommissionStatements")
            .whereEqualTo("monthKey", period.monthKey)
            .limit(500)
            .get()
            .await()
        val existingStatementsByAgency = existingStmtSnap.documents.mapNotNull { doc ->
            doc.toObject(AgencyCommissionStatement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.copy(id = doc.id)
        }.associateBy { it.agencyUid }

        val (agencyPerfs, hostPerfs) = MonthlyCommissionEngine.aggregateMonthlyAgencyPerformance(
            period = period,
            transactions = giftTxs + directTxs,
            bindings = bindings,
            agencies = agencyMap,
            config = config,
            existingAdjustmentsByAgency = existingStatementsByAgency.mapValues { it.value.adjustmentsTotal },
            existingPaidByAgency = existingStatementsByAgency.mapValues { it.value.paidAmount },
            existingStatusByAgency = existingStatementsByAgency.mapValues { it.value.status }
        )

        // Write hostMonthlyPerformance, agencyMonthlyPerformance, and agencyCommissionStatements in batches
        val batch = db.batch()
        for (hp in hostPerfs) {
            batch.set(
                db.collection("hostMonthlyPerformance").document(hp.id),
                mapOf(
                    "id" to hp.id,
                    "monthKey" to hp.monthKey,
                    "year" to hp.year,
                    "month" to hp.month,
                    "agencyUid" to hp.agencyUid,
                    "agencyIdCode" to hp.agencyIdCode,
                    "agencyName" to hp.agencyName,
                    "hostUid" to hp.hostUid,
                    "hostName" to hp.hostName,
                    "hostLalaId" to hp.hostLalaId,
                    "active" to hp.active,
                    "verifiedRelationship" to hp.verifiedRelationship,
                    "effectiveFromMillis" to hp.effectiveFromMillis,
                    "effectiveUntilMillis" to hp.effectiveUntilMillis,
                    "eligibleCoins" to hp.eligibleCoins,
                    "giftCoins" to hp.giftCoins,
                    "directSendCoins" to hp.directSendCoins,
                    "txCount" to hp.txCount,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
        }

        val perfByAgency = agencyPerfs.associateBy { it.agencyUid }
        for (ap in agencyPerfs) {
            batch.set(
                db.collection("agencyMonthlyPerformance").document(ap.id),
                mapOf(
                    "id" to ap.id,
                    "monthKey" to ap.monthKey,
                    "year" to ap.year,
                    "month" to ap.month,
                    "agencyUid" to ap.agencyUid,
                    "agencyIdCode" to ap.agencyIdCode,
                    "agencyName" to ap.agencyName,
                    "eligibleHostCoins" to ap.eligibleHostCoins,
                    "eligibleGiftCoins" to ap.eligibleGiftCoins,
                    "eligibleDirectSendCoins" to ap.eligibleDirectSendCoins,
                    "eligibleTxCount" to ap.eligibleTxCount,
                    "activeHostCount" to ap.activeHostCount,
                    "inactiveHostCount" to ap.inactiveHostCount,
                    "totalHostCount" to ap.totalHostCount,
                    "achievedTierId" to ap.achievedTierId,
                    "achievedTierLabel" to ap.achievedTierLabel,
                    "commissionRatePercent" to ap.commissionRatePercent,
                    "nextTierLabel" to ap.nextTierLabel,
                    "nextTierMinCoins" to ap.nextTierMinCoins,
                    "remainingToNextTier" to ap.remainingToNextTier,
                    "commissionableBase" to ap.commissionableBase,
                    "estimatedCommission" to ap.estimatedCommission,
                    "adjustedAmount" to ap.adjustedAmount,
                    "netCommission" to ap.netCommission,
                    "pendingCommission" to ap.pendingCommission,
                    "paidCommission" to ap.paidCommission,
                    "status" to ap.status,
                    "periodStartMillis" to ap.periodStartMillis,
                    "periodEndMillis" to ap.periodEndMillis,
                    "configVersion" to ap.configVersion,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )

            val existingStmt = existingStatementsByAgency[ap.agencyUid]
            val stmt = MonthlyCommissionEngine.buildAgencyStatement(ap, config, existingStmt)
            if (existingStmt == null || existingStmt.status !in setOf("paid", "reversed")) {
                val tiersPayload = stmt.tiersSnapshot.map { t ->
                    mapOf(
                        "tierId" to t.tierId,
                        "label" to t.label,
                        "minCoins" to t.minCoins,
                        "ratePercent" to t.ratePercent,
                        "enabled" to t.enabled
                    )
                }
                val stmtPayload = mutableMapOf<String, Any>(
                    "id" to stmt.id,
                    "statementRef" to stmt.statementRef,
                    "monthKey" to stmt.monthKey,
                    "year" to stmt.year,
                    "month" to stmt.month,
                    "agencyUid" to stmt.agencyUid,
                    "agencyIdCode" to stmt.agencyIdCode,
                    "agencyName" to stmt.agencyName,
                    "eligibleHostCount" to stmt.eligibleHostCount,
                    "activeHostCount" to stmt.activeHostCount,
                    "totalEligibleCoins" to stmt.totalEligibleCoins,
                    "achievedTierLabel" to stmt.achievedTierLabel,
                    "commissionRatePercent" to stmt.commissionRatePercent,
                    "commissionableBase" to stmt.commissionableBase,
                    "grossCommission" to stmt.grossCommission,
                    "adjustmentsTotal" to stmt.adjustmentsTotal,
                    "netCommission" to stmt.netCommission,
                    "pendingAmount" to stmt.pendingAmount,
                    "paidAmount" to stmt.paidAmount,
                    "status" to stmt.status,
                    "paymentRefId" to stmt.paymentRefId,
                    "paidAtMillis" to stmt.paidAtMillis,
                    "approvedByUid" to stmt.approvedByUid,
                    "approvedByName" to stmt.approvedByName,
                    "closedAtMillis" to stmt.closedAtMillis,
                    "configVersionSnapshot" to stmt.configVersionSnapshot,
                    "tiersSnapshot" to tiersPayload,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (existingStmt == null) {
                    stmtPayload["createdAt"] = FieldValue.serverTimestamp()
                }
                batch.set(db.collection("agencyCommissionStatements").document(stmt.id), stmtPayload, SetOptions.merge())
            }
        }

        // Separate Team Commission Sync: Agent V1/V2 parent-child overrides + configured Staff role rates
        var teamCount = 0
        for (childAg in agencies) {
            val parentUid = childAg.parentAgentUid.orEmpty().takeIf { it.isNotBlank() && it != childAg.agentUid } ?: continue
            val parentAg = agencies.firstOrNull { it.agentUid == parentUid } ?: continue
            val childPerf = perfByAgency[childAg.agentUid] ?: continue
            val parentRate = perfByAgency[parentUid]?.commissionRatePercent ?: parentAg.commissionRate
            val childRate = childPerf.commissionRatePercent
            val diffRate = (parentRate - childRate).coerceAtLeast(0)
            val (earned, _, pending) = MonthlyCommissionEngine.calculateSeparateTeamCommission(
                eligibleVolumeCoins = childPerf.eligibleHostCoins,
                configuredRoleRatePercent = diffRate
            )
            val teamId = "tstmt_${period.monthKey}_agent_${parentUid}_${childAg.agentUid.take(8)}"
            batch.set(
                db.collection("teamCommissionStatements").document(teamId),
                mapOf(
                    "id" to teamId,
                    "monthKey" to period.monthKey,
                    "year" to period.year,
                    "month" to period.month,
                    "recipientUid" to parentUid,
                    "recipientName" to parentAg.agencyName.ifBlank { parentAg.ownerName.orEmpty() }.take(60),
                    "recipientRole" to "agent",
                    "parentUid" to parentAg.parentAgentUid.orEmpty(),
                    "parentName" to parentAg.parentAgencyName.orEmpty().take(60),
                    "childAgencyUid" to childAg.agentUid,
                    "childAgencyName" to childAg.agencyName.take(80),
                    "sourceHostUid" to "",
                    "sourceHostName" to "${childPerf.activeHostCount} active hosts",
                    "eligibleVolumeCoins" to childPerf.eligibleHostCoins,
                    "commissionRatePercent" to diffRate,
                    "earnedCommission" to earned,
                    "pendingCommission" to pending,
                    "paidCommission" to 0L,
                    "adjustedCommission" to 0L,
                    "status" to "open",
                    "referenceId" to "TEAM-${period.monthKey}-${parentUid.take(6).uppercase(Locale.US)}",
                    "accountingLedger" to "team_commission_separate",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
            teamCount += 1
        }

        // Staff roles (BD Staff, Admin, Super Admin) ONLY if explicitly configured in config.teamRoleRates
        if (config.teamRoleRates.isNotEmpty()) {
            val totalEligibleMonth = agencyPerfs.sumOf { it.eligibleHostCoins }
            val staffSnap = runCatching { db.collection("staffRoles").limit(200).get().await() }.getOrNull()
            val staffList = staffSnap?.documents?.mapNotNull { doc ->
                doc.toObject(StaffRole::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.orEmpty().filter { it.active }
            for (staff in staffList) {
                val roleKey = staff.role.lowercase(Locale.US)
                val mappedRole = when {
                    roleKey.contains("super") -> "super_admin"
                    roleKey.contains("bd") -> "bd_staff"
                    roleKey.contains("admin") -> "admin"
                    else -> continue
                }
                val rate = config.teamRoleRates[mappedRole] ?: continue
                val (earned, _, pending) = MonthlyCommissionEngine.calculateSeparateTeamCommission(
                    eligibleVolumeCoins = totalEligibleMonth,
                    configuredRoleRatePercent = rate
                )
                val teamId = "tstmt_${period.monthKey}_${mappedRole}_${staff.userId}"
                batch.set(
                    db.collection("teamCommissionStatements").document(teamId),
                    mapOf(
                        "id" to teamId,
                        "monthKey" to period.monthKey,
                        "year" to period.year,
                        "month" to period.month,
                        "recipientUid" to staff.userId,
                        "recipientName" to staff.displayName.take(60),
                        "recipientRole" to mappedRole,
                        "parentUid" to adminUid,
                        "parentName" to adminName.take(60),
                        "childAgencyUid" to "",
                        "childAgencyName" to "All Eligible Agencies",
                        "sourceHostUid" to "",
                        "sourceHostName" to "${agencyPerfs.size} agencies",
                        "eligibleVolumeCoins" to totalEligibleMonth,
                        "commissionRatePercent" to rate,
                        "earnedCommission" to earned,
                        "pendingCommission" to pending,
                        "paidCommission" to 0L,
                        "adjustedCommission" to 0L,
                        "status" to "open",
                        "referenceId" to "STAFF-${period.monthKey}-${staff.userId.take(6).uppercase(Locale.US)}",
                        "accountingLedger" to "team_commission_separate",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                teamCount += 1
            }
        }

        batch.commit().await()
        agencyPerfs.size to teamCount
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 5. CEO STATEMENT APPROVAL, IDEMPOTENT PAYOUT, ADJUSTMENT & REVERSAL
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun approveStatement(statementId: String, adminName: String, note: String = ""): Result<Unit> =
        safeCall("UPDATE", "agencyCommissionStatements/$statementId") {
            val adminUid = uid()
            val stmtRef = db.collection("agencyCommissionStatements").document(statementId)
            val nowMs = System.currentTimeMillis()
            val auditId = "caud_apr_$nowMs"
            val auditRef = db.collection("commissionAuditLogs").document(auditId)

            db.runTransaction { tx ->
                val snap = tx.get(stmtRef)
                if (!snap.exists()) throw IllegalStateException("Statement not found.")
                val status = snap.getString("status").orEmpty()
                if (status == "paid" || status == "reversed") {
                    throw IllegalStateException("Finalized statement cannot be re-approved.")
                }
                val agencyUid = snap.getString("agencyUid").orEmpty()
                tx.update(
                    stmtRef,
                    mapOf(
                        "status" to "approved",
                        "approvedByUid" to adminUid,
                        "approvedByName" to adminName.take(60),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    auditRef,
                    mapOf(
                        "id" to auditId,
                        "adminUid" to adminUid,
                        "adminName" to adminName.take(60),
                        "actionType" to "STATEMENT_APPROVED",
                        "targetId" to statementId,
                        "agencyUid" to agencyUid,
                        "previousValue" to status,
                        "newValue" to "approved",
                        "reason" to note.trim().ifBlank { "CEO approved monthly statement" }.take(240),
                        "createdAtMillis" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        }

    /**
     * Marks a commission statement as PAID using a deterministic idempotency key so
     * duplicate payment attempts are rejected atomically.
     */
    suspend fun markStatementPaid(
        statementId: String,
        adminName: String,
        paymentRefInput: String,
        idempotencyKey: String = "final",
        note: String = ""
    ): Result<CommissionPaymentRecord> = safeCall("WRITE", "commissionPayments") {
        val adminUid = uid()
        val stmtRef = db.collection("agencyCommissionStatements").document(statementId)
        val payId = MonthlyCommissionEngine.buildPaymentIdempotencyDocId(statementId, idempotencyKey)
        val payRef = db.collection("commissionPayments").document(payId)
        val nowMs = System.currentTimeMillis()
        val auditId = "caud_pay_$nowMs"
        val auditRef = db.collection("commissionAuditLogs").document(auditId)

        db.runTransaction { tx ->
            val stmtSnap = tx.get(stmtRef)
            val existingPay = tx.get(payRef)
            if (!stmtSnap.exists()) throw IllegalStateException("Statement not found.")
            if (existingPay.exists() || stmtSnap.getString("status") == "paid") {
                throw IllegalStateException("Duplicate payment rejected: statement is already paid.")
            }
            val pending = (stmtSnap.getLong("pendingAmount") ?: 0L).coerceAtLeast(0L)
            if (pending <= 0L) {
                throw IllegalStateException("No pending commission balance available to pay.")
            }
            val prevPaid = (stmtSnap.getLong("paidAmount") ?: 0L).coerceAtLeast(0L)
            val agencyUid = stmtSnap.getString("agencyUid").orEmpty()
            val agencyName = stmtSnap.getString("agencyName").orEmpty()
            val monthKey = stmtSnap.getString("monthKey").orEmpty()
            val cleanPayRef = paymentRefInput.trim().ifBlank { "PAY-$monthKey-${nowMs % 100000}" }.take(80)

            val payRecord = CommissionPaymentRecord(
                id = payId,
                statementId = statementId,
                agencyUid = agencyUid,
                agencyName = agencyName,
                monthKey = monthKey,
                amount = pending,
                paidByUid = adminUid,
                paidByName = adminName.take(60),
                paymentRef = cleanPayRef,
                status = "paid",
                idempotencyKey = idempotencyKey,
                createdAtMillis = nowMs
            )

            tx.set(
                payRef,
                mapOf(
                    "id" to payRecord.id,
                    "statementId" to payRecord.statementId,
                    "agencyUid" to payRecord.agencyUid,
                    "agencyName" to payRecord.agencyName,
                    "monthKey" to payRecord.monthKey,
                    "amount" to payRecord.amount,
                    "paidByUid" to payRecord.paidByUid,
                    "paidByName" to payRecord.paidByName,
                    "paymentRef" to payRecord.paymentRef,
                    "status" to payRecord.status,
                    "idempotencyKey" to payRecord.idempotencyKey,
                    "createdAtMillis" to payRecord.createdAtMillis,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                stmtRef,
                mapOf(
                    "status" to "paid",
                    "paidAmount" to (prevPaid + pending),
                    "pendingAmount" to 0L,
                    "paymentRefId" to cleanPayRef,
                    "paidAtMillis" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                auditRef,
                mapOf(
                    "id" to auditId,
                    "adminUid" to adminUid,
                    "adminName" to adminName.take(60),
                    "actionType" to "STATEMENT_PAID",
                    "targetId" to statementId,
                    "agencyUid" to agencyUid,
                    "previousValue" to "pending=$pending",
                    "newValue" to "paid=${prevPaid + pending} ref=$cleanPayRef",
                    "reason" to note.trim().ifBlank { "CEO marked commission statement paid" }.take(240),
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            payRecord
        }.await()
    }

    /**
     * Creates an audited commission adjustment (delta != 0) or full audited reversal without
     * silently deleting or erasing historical records.
     */
    suspend fun adjustOrReverseStatement(
        statementId: String,
        adminName: String,
        deltaAmount: Long,
        isReversal: Boolean,
        reason: String
    ): Result<CommissionAdjustmentRecord> = safeCall("WRITE", "commissionAdjustments") {
        val adminUid = uid()
        val cleanReason = reason.trim()
        if (cleanReason.length < 4) {
            throw IllegalArgumentException("Please provide an audit reason (at least 4 characters).")
        }
        if (!isReversal && deltaAmount == 0L) {
            throw IllegalArgumentException("Adjustment amount must be non-zero.")
        }

        val stmtRef = db.collection("agencyCommissionStatements").document(statementId)
        val nowMs = System.currentTimeMillis()
        val adjId = "cadj_${statementId.take(40)}_$nowMs"
        val adjRef = db.collection("commissionAdjustments").document(adjId)
        val auditId = "caud_${if (isReversal) "rev" else "adj"}_$nowMs"
        val auditRef = db.collection("commissionAuditLogs").document(auditId)

        db.runTransaction { tx ->
            val snap = tx.get(stmtRef)
            if (!snap.exists()) throw IllegalStateException("Statement not found.")
            val gross = snap.getLong("grossCommission") ?: 0L
            val prevAdj = snap.getLong("adjustmentsTotal") ?: 0L
            val prevNet = snap.getLong("netCommission") ?: 0L
            val prevPaid = snap.getLong("paidAmount") ?: 0L
            val agencyUid = snap.getString("agencyUid").orEmpty()
            val agencyName = snap.getString("agencyName").orEmpty()
            val monthKey = snap.getString("monthKey").orEmpty()
            val prevStatus = snap.getString("status").orEmpty().ifBlank { "open" }

            val effectiveDelta = if (isReversal) -prevNet else deltaAmount
            val newAdjTotal = prevAdj + effectiveDelta
            val newNet = (gross + newAdjTotal).coerceAtLeast(0L)
            val newPending = (newNet - prevPaid).coerceAtLeast(0L)
            val newStatus = if (isReversal) "reversed" else prevStatus
            val txRef = "${if (isReversal) "REV" else "ADJ"}-$nowMs"

            val adjRecord = CommissionAdjustmentRecord(
                id = adjId,
                statementId = statementId,
                agencyUid = agencyUid,
                agencyName = agencyName,
                monthKey = monthKey,
                adminUid = adminUid,
                adminName = adminName.take(60),
                originalAmount = prevNet,
                adjustedAmount = newNet,
                deltaAmount = effectiveDelta,
                adjustmentType = if (isReversal) "reversal" else "adjustment",
                reason = cleanReason.take(240),
                transactionRef = txRef,
                approvalStatus = "approved",
                createdAtMillis = nowMs
            )

            tx.set(
                adjRef,
                mapOf(
                    "id" to adjRecord.id,
                    "statementId" to adjRecord.statementId,
                    "agencyUid" to adjRecord.agencyUid,
                    "agencyName" to adjRecord.agencyName,
                    "monthKey" to adjRecord.monthKey,
                    "adminUid" to adjRecord.adminUid,
                    "adminName" to adjRecord.adminName,
                    "originalAmount" to adjRecord.originalAmount,
                    "adjustedAmount" to adjRecord.adjustedAmount,
                    "deltaAmount" to adjRecord.deltaAmount,
                    "adjustmentType" to adjRecord.adjustmentType,
                    "reason" to adjRecord.reason,
                    "transactionRef" to adjRecord.transactionRef,
                    "approvalStatus" to adjRecord.approvalStatus,
                    "createdAtMillis" to adjRecord.createdAtMillis,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                stmtRef,
                mapOf(
                    "adjustmentsTotal" to newAdjTotal,
                    "netCommission" to newNet,
                    "pendingAmount" to newPending,
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                auditRef,
                mapOf(
                    "id" to auditId,
                    "adminUid" to adminUid,
                    "adminName" to adminName.take(60),
                    "actionType" to if (isReversal) "COMMISSION_REVERSED" else "COMMISSION_ADJUSTED",
                    "targetId" to statementId,
                    "agencyUid" to agencyUid,
                    "previousValue" to "net=$prevNet status=$prevStatus",
                    "newValue" to "net=$newNet delta=$effectiveDelta status=$newStatus",
                    "reason" to cleanReason.take(240),
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            adjRecord
        }.await()
    }
}

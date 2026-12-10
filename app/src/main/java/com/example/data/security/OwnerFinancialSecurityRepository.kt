package com.example.data.security

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.AgentProfile
import com.example.data.CEO_ADMIN_EMAIL
import com.example.data.CoinEconomyLedgerEntry
import com.example.data.CoinSeller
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
 * Strictly Owner-only Firebase Firestore repository for LALA LIVE's Financial Security Center:
 * - Immutable ID Account Search (User UID, Lala ID, Agent/Agency ID, Coin Seller ID)
 * - Non-Destructive Freeze (Options A–E) & Unfreeze (5 Options)
 * - Verified Transaction Recovery (Full & Partial) into Segregated Recovery Pools
 * - Compatible Wallet Transfers from Recovered Pools (Never mixes Coins & Diamonds)
 * - Owner-Only Non-Revenue Asset Generator (Strictly isolated from Coin Seller)
 * - Private Fraud Investigation Cases, Non-Accusatory Suspicious Alerts & Append-Only Audit History
 */
class OwnerFinancialSecurityRepository(context: Context) {

    private val appContext = context.applicationContext
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    companion object {
        private const val TAG = "OwnerFinancialSecRepo"

        /**
         * Enforces owner-imposed financial freeze restrictions inside any Firestore transaction
         * across gifts, coin transfers, coin trading, withdrawals, store purchases, and exchanges.
         */
        fun assertUserSnapshotNotRestricted(
            snap: DocumentSnapshot,
            operation: FinancialOperationType,
            isVerifiedOwner: Boolean = false
        ) {
            if (!snap.exists()) return
            val check = OwnerFinancialSecurityEngine.evaluateFinancialRestrictionRaw(
                financialFreezeMode = snap.getString("financialFreezeMode"),
                completeFinancialFreeze = snap.getBoolean("completeFinancialFreeze") ?: false,
                coinFreezeActive = snap.getBoolean("coinFreezeActive") ?: false,
                diamondFreezeActive = snap.getBoolean("diamondFreezeActive") ?: false,
                financialFreezeReason = snap.getString("financialFreezeReason"),
                operation = operation,
                isVerifiedOwner = isVerifiedOwner
            )
            if (!check.allowed) {
                throw IllegalStateException(check.reason)
            }
        }
    }

    fun isVerifiedOwner(): Boolean {
        val u = auth.currentUser ?: return false
        return OwnerFinancialSecurityEngine.isVerifiedOwnerAuth(
            email = u.email,
            emailVerified = u.isEmailVerified
        )
    }

    private fun requireVerifiedOwnerUid(): String {
        val u = auth.currentUser ?: throw SecurityException("Authentication required.")
        if (!OwnerFinancialSecurityEngine.isVerifiedOwnerAuth(u.email, u.isEmailVerified)) {
            throw SecurityException("Access denied: Owner verification ($CEO_ADMIN_EMAIL) required.")
        }
        return u.uid
    }

    private suspend fun <T> ownerCall(op: String, block: suspend (ownerUid: String) -> T): Result<T> {
        return try {
            val ownerUid = requireVerifiedOwnerUid()
            Result.success(block(ownerUid))
        } catch (e: Exception) {
            Log.e(TAG, "Owner security op [$op] failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 1. REAL-TIME OBSERVERS (STRICTLY OWNER-ONLY)
    // ─────────────────────────────────────────────────────────────────────────

    fun observeFreezeRecords(limit: Long = 150L): Flow<List<FinancialFreezeRecord>> = callbackFlow {
        if (!isVerifiedOwner()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("financialFreezeRecords")
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(20L, 300L))
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(FinancialFreezeRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeInvestigationCases(limit: Long = 150L): Flow<List<FinancialInvestigationCase>> = callbackFlow {
        if (!isVerifiedOwner()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("financialInvestigations")
            .orderBy("updatedAtMillis", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(20L, 300L))
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(FinancialInvestigationCase::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeRecoveryRecords(limit: Long = 150L): Flow<List<FinancialRecoveryRecord>> = callbackFlow {
        if (!isVerifiedOwner()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("financialRecoveryRecords")
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(20L, 300L))
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(FinancialRecoveryRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeRecoveryPools(): Flow<Map<String, FinancialRecoveryPoolDoc>> = callbackFlow {
        if (!isVerifiedOwner()) {
            trySend(emptyMap())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("financialRecoveryPool")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyMap())
                    return@addSnapshotListener
                }
                val map = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(FinancialRecoveryPoolDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }.associateBy { it.assetType.ifBlank { it.id }.uppercase(Locale.US) }
                trySend(map)
            }
        awaitClose { reg.remove() }
    }

    fun observeSuspiciousAlerts(limit: Long = 150L): Flow<List<SuspiciousTransactionAlert>> = callbackFlow {
        if (!isVerifiedOwner()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("suspiciousTransactions")
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(20L, 300L))
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(SuspiciousTransactionAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeOwnerAuditLogs(limit: Long = 250L): Flow<List<OwnerFinancialAuditLog>> = callbackFlow {
        if (!isVerifiedOwner()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("ownerFinancialAuditLogs")
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(20L, 400L))
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(OwnerFinancialAuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeRecentEconomyLedger(limit: Long = 120L): Flow<List<CoinEconomyLedgerEntry>> = callbackFlow {
        if (!isVerifiedOwner()) {
            trySend(emptyList())
            awaitClose { }
            return@callbackFlow
        }
        val reg = db.collection("coinEconomyLedger")
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(20L, 250L))
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents.orEmpty().mapNotNull { doc ->
                    doc.toObject(CoinEconomyLedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = doc.id)
                }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 2. IMMUTABLE ID ACCOUNT SEARCH & RECENT TRANSACTIONS
    // ─────────────────────────────────────────────────────────────────────────

    data class AccountSearchBundle(
        val account: OwnerFinancialSecurityEngine.ResolvedFinancialAccount,
        val recentLedger: List<CoinEconomyLedgerEntry>
    )

    suspend fun searchAccountByImmutableId(rawQuery: String): Result<AccountSearchBundle> =
        ownerCall("searchAccountByImmutableId") {
            val q = rawQuery.trim()
            require(q.isNotEmpty()) { "Enter a User ID (Lala ID), Agent ID, Agency ID, Coin Seller ID, or UID." }
            val stripped = q.replace(Regex("^id\\s*[:#-]?\\s*", RegexOption.IGNORE_CASE), "")
                .removePrefix("#")
                .trim()

            var foundUid: String? = null
            var matchedBy = "User UID"

            // 1. Direct UID lookup
            val directUser = runCatching { db.collection("users").document(q).get().await() }.getOrNull()
            if (directUser != null && directUser.exists()) {
                foundUid = directUser.id
                matchedBy = "User UID"
            }

            // 2. Exact Lala ID lookup
            if (foundUid == null && stripped.isNotEmpty()) {
                val byLala = runCatching {
                    db.collection("users").whereEqualTo("lalaId", stripped).limit(1).get().await()
                }.getOrNull()?.documents?.firstOrNull()
                if (byLala != null) {
                    foundUid = byLala.id
                    matchedBy = "User ID (Lala ID)"
                }
            }

            // 3. Exact Coin Seller Code lookup
            if (foundUid == null && stripped.isNotEmpty()) {
                val sellerByCode = runCatching {
                    db.collection("coinSellers").whereEqualTo("sellerCode", stripped).limit(1).get().await()
                }.getOrNull()?.documents?.firstOrNull()
                    ?: runCatching {
                        db.collection("coinSellers").whereEqualTo("sellerCode", stripped.uppercase(Locale.US)).limit(1).get().await()
                    }.getOrNull()?.documents?.firstOrNull()
                if (sellerByCode != null) {
                    foundUid = sellerByCode.getString("sellerUid")?.takeIf { it.isNotBlank() } ?: sellerByCode.id
                    matchedBy = "Coin Seller ID"
                }
            }

            // 4. Exact Agency ID Code or Invite Code lookup
            if (foundUid == null && stripped.isNotEmpty()) {
                val agByCode = runCatching {
                    db.collection("agents").whereEqualTo("agencyIdCode", stripped).limit(1).get().await()
                }.getOrNull()?.documents?.firstOrNull()
                    ?: runCatching {
                        db.collection("agents").whereEqualTo("inviteCode", stripped).limit(1).get().await()
                    }.getOrNull()?.documents?.firstOrNull()
                    ?: runCatching {
                        db.collection("agents").whereEqualTo("inviteCode", stripped.uppercase(Locale.US)).limit(1).get().await()
                    }.getOrNull()?.documents?.firstOrNull()
                if (agByCode != null) {
                    foundUid = agByCode.getString("agentUid")?.takeIf { it.isNotBlank() } ?: agByCode.id
                    matchedBy = "Agency / Agent ID"
                }
            }

            val uid = foundUid ?: throw NoSuchElementException("No verified account found for ID \"$q\".")
            val userSnap = db.collection("users").document(uid).get().await()
            val user = userSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.copy(id = userSnap.id, userId = userSnap.getString("userId")?.ifBlank { userSnap.id } ?: userSnap.id)
                ?: throw NoSuchElementException("Account document missing for UID $uid.")
            val seller = runCatching {
                db.collection("coinSellers").document(uid).get().await()
                    .toObject(CoinSeller::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.copy(id = uid)
            }.getOrNull()
            val agency = runCatching {
                db.collection("agents").document(uid).get().await()
                    .toObject(AgentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.copy(id = uid)
            }.getOrNull()

            val resolved = OwnerFinancialSecurityEngine.buildResolved(user, matchedBy, seller, agency)

            // Recent ledger activity for this account (as receiver or sender)
            val asReceiver = runCatching {
                db.collection("coinEconomyLedger").whereEqualTo("receiverUid", uid).limit(25).get().await()
                    .documents.mapNotNull { it.toObject(CoinEconomyLedgerEntry::class.java)?.copy(id = it.id) }
            }.getOrDefault(emptyList())
            val asSender = runCatching {
                db.collection("coinEconomyLedger").whereEqualTo("senderUid", uid).limit(25).get().await()
                    .documents.mapNotNull { it.toObject(CoinEconomyLedgerEntry::class.java)?.copy(id = it.id) }
            }.getOrDefault(emptyList())
            val combined = (asReceiver + asSender)
                .distinctBy { it.txId.ifBlank { it.id } }
                .sortedByDescending { it.createdAtMillis }
                .take(30)

            AccountSearchBundle(resolved, combined)
        }

    // ─────────────────────────────────────────────────────────────────────────
    // 3. OWNER FREEZE ACCOUNT ASSETS (OPTIONS A–E, NON-DESTRUCTIVE)
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun freezeAccountAssets(
        targetUid: String,
        freezeMode: FinancialFreezeMode,
        amountMode: FreezeAmountMode,
        specificAmount: Long = 0L,
        reason: String,
        investigationCategory: FraudInvestigationCategory,
        internalNotes: String = "",
        relatedTransactionId: String = "",
        privateEvidenceUrls: List<String> = emptyList(),
        idempotencyKey: String? = null
    ): Result<OwnerFinancialSecurityEngine.FreezePlan> = ownerCall("freezeAccountAssets") { ownerUid ->
        val cleanKey = OwnerFinancialSecurityEngine.sanitizeKey(
            idempotencyKey ?: UUID.randomUUID().toString().replace("-", "").take(16),
            "frz"
        )
        val freezeId = "frz_$cleanKey"
        val caseId = "inv_$cleanKey"
        val auditId = "aud_frz_$cleanKey"
        val nowMs = System.currentTimeMillis()
        val cleanEvidence = privateEvidenceUrls.map { it.trim() }.filter { it.isNotBlank() }.take(10)

        val userRef = db.collection("users").document(targetUid)
        val freezeRef = db.collection("financialFreezeRecords").document(freezeId)
        val caseRef = db.collection("financialInvestigations").document(caseId)
        val auditRef = db.collection("ownerFinancialAuditLogs").document(auditId)
        val notifRef = db.collection("users").document(targetUid).collection("notifications").document("not_$freezeId")

        db.runTransaction { tx ->
            if (tx.get(freezeRef).exists()) {
                throw IllegalStateException("Freeze operation $freezeId was already executed.")
            }
            val snap = tx.get(userRef)
            if (!snap.exists()) throw NoSuchElementException("Target account $targetUid not found.")
            val liveUser = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.copy(id = snap.id, userId = snap.id)
                ?: throw IllegalStateException("Unable to read target account state.")

            val plan = OwnerFinancialSecurityEngine.computeFreezePlan(
                user = liveUser,
                freezeMode = freezeMode,
                amountMode = amountMode,
                specificAmount = specificAmount,
                reason = reason,
                investigationCategory = investigationCategory,
                relatedTransactionId = relatedTransactionId,
                idempotencyKey = cleanKey
            ).getOrThrow()

            val prevStatus = liveUser.financialFreezeMode.ifBlank { "none" }
            val appId = liveUser.lalaId.ifBlank { targetUid }
            val targetName = liveUser.displayName.ifBlank { "User" }.take(60)
            val targetAccountType = when {
                liveUser.coinSellerActive -> "coin_seller"
                liveUser.hostVerified -> "host"
                liveUser.role.isNotBlank() -> liveUser.role
                else -> "user"
            }

            // Update user balances & freeze flags atomically (never auto-suspends accountStatus)
            tx.update(
                userRef,
                mapOf(
                    "coinsBalance" to plan.nextAvailableCoins,
                    "frozenCoins" to plan.nextFrozenCoins,
                    "frozenRechargeCoins" to plan.nextFrozenRechargeCoins,
                    "withdrawalDiamonds" to plan.nextAvailableDiamonds,
                    "rewardPointsBalance" to plan.nextAvailableDiamonds,
                    "frozenDiamonds" to plan.nextFrozenDiamonds,
                    "frozenWithdrawalDiamonds" to plan.nextFrozenWithdrawalDiamonds,
                    "financialFreezeActive" to plan.nextFinancialFreezeActive,
                    "financialFreezeMode" to plan.effectiveMode.wireValue,
                    "coinFreezeActive" to plan.nextCoinFreezeActive,
                    "diamondFreezeActive" to plan.nextDiamondFreezeActive,
                    "completeFinancialFreeze" to plan.nextCompleteFinancialFreeze,
                    "financialFreezeReason" to plan.reason,
                    "financialFreezeCaseId" to caseId,
                    "financialFrozenAtMillis" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                freezeRef,
                mapOf(
                    "freezeId" to freezeId,
                    "targetUid" to targetUid,
                    "targetAppId" to appId,
                    "targetName" to targetName,
                    "targetAccountType" to targetAccountType,
                    "ownerUid" to ownerUid,
                    "freezeMode" to plan.freezeMode.wireValue,
                    "amountMode" to plan.amountMode.wireValue,
                    "assetType" to plan.assetType,
                    "frozenCoinsAmount" to plan.coinsFrozenDelta,
                    "frozenRechargeCoinsAmount" to plan.rechargeCoinsFrozenDelta,
                    "frozenDiamondsAmount" to plan.diamondsFrozenDelta,
                    "frozenWithdrawalDiamondsAmount" to plan.withdrawalDiamondsFrozenDelta,
                    "status" to "active",
                    "reason" to plan.reason,
                    "investigationCategory" to plan.investigationCategory.wireValue,
                    "investigationCaseId" to caseId,
                    "relatedTransactionId" to plan.relatedTransactionId,
                    "unfreezeReason" to "",
                    "unfrozenAtMillis" to 0L,
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                caseRef,
                mapOf(
                    "caseId" to caseId,
                    "targetUid" to targetUid,
                    "targetAppId" to appId,
                    "targetName" to targetName,
                    "targetAccountType" to targetAccountType,
                    "ownerUid" to ownerUid,
                    "category" to plan.investigationCategory.wireValue,
                    "status" to "under_review",
                    "restrictionStatus" to plan.effectiveMode.wireValue,
                    "reason" to plan.reason,
                    "internalNotes" to internalNotes.trim().take(1000),
                    "relatedTransactionId" to plan.relatedTransactionId,
                    "privateEvidenceUrls" to cleanEvidence,
                    "humanReviewRequired" to true,
                    "createdAtMillis" to nowMs,
                    "updatedAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                auditRef,
                mapOf(
                    "actionId" to auditId,
                    "ownerUid" to ownerUid,
                    "targetUid" to targetUid,
                    "targetAppId" to appId,
                    "actionType" to plan.actionType,
                    "assetType" to plan.assetType,
                    "amount" to (plan.coinsFrozenDelta + plan.diamondsFrozenDelta),
                    "previousStatus" to prevStatus,
                    "newStatus" to plan.effectiveMode.wireValue,
                    "reason" to plan.reason,
                    "relatedTransactionId" to plan.relatedTransactionId,
                    "idempotencyKey" to cleanKey,
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                notifRef,
                mapOf(
                    "userId" to targetUid,
                    "type" to "system",
                    "title" to "Financial Security Hold Applied",
                    "body" to "${plan.freezeMode.label}: ${plan.reason}".take(220),
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            plan
        }.await()
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 4. OWNER UNFREEZE ACCOUNT ASSETS (5 OPTIONS)
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun unfreezeAccountAssets(
        targetUid: String,
        option: UnfreezeOption,
        specificAmount: Long = 0L,
        reason: String,
        originalFreezeId: String = "",
        idempotencyKey: String? = null
    ): Result<OwnerFinancialSecurityEngine.UnfreezePlan> = ownerCall("unfreezeAccountAssets") { ownerUid ->
        val cleanKey = OwnerFinancialSecurityEngine.sanitizeKey(
            idempotencyKey ?: UUID.randomUUID().toString().replace("-", "").take(16),
            "unfrz"
        )
        val auditId = "aud_unfrz_$cleanKey"
        val nowMs = System.currentTimeMillis()

        val userRef = db.collection("users").document(targetUid)
        val auditRef = db.collection("ownerFinancialAuditLogs").document(auditId)
        val origFreezeRef = originalFreezeId.trim().takeIf { it.isNotBlank() }?.let {
            db.collection("financialFreezeRecords").document(it)
        }
        val notifRef = db.collection("users").document(targetUid).collection("notifications").document("not_unfrz_$cleanKey")

        db.runTransaction { tx ->
            if (tx.get(auditRef).exists()) {
                throw IllegalStateException("Unfreeze action $auditId already executed.")
            }
            val snap = tx.get(userRef)
            if (!snap.exists()) throw NoSuchElementException("Target account $targetUid not found.")
            val liveUser = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.copy(id = snap.id, userId = snap.id)
                ?: throw IllegalStateException("Unable to read target account state.")

            val origFreezeSnap = origFreezeRef?.let { tx.get(it) }
            val plan = OwnerFinancialSecurityEngine.computeUnfreezePlan(
                user = liveUser,
                option = option,
                specificAmount = specificAmount,
                reason = reason,
                originalFreezeId = originalFreezeId,
                idempotencyKey = cleanKey
            ).getOrThrow()

            val appId = liveUser.lalaId.ifBlank { targetUid }

            tx.update(
                userRef,
                mapOf(
                    "coinsBalance" to plan.nextAvailableCoins,
                    "frozenCoins" to plan.nextFrozenCoins,
                    "frozenRechargeCoins" to plan.nextFrozenRechargeCoins,
                    "withdrawalDiamonds" to plan.nextAvailableDiamonds,
                    "rewardPointsBalance" to plan.nextAvailableDiamonds,
                    "frozenDiamonds" to plan.nextFrozenDiamonds,
                    "frozenWithdrawalDiamonds" to plan.nextFrozenWithdrawalDiamonds,
                    "financialFreezeActive" to plan.nextFinancialFreezeActive,
                    "financialFreezeMode" to plan.nextMode.wireValue,
                    "coinFreezeActive" to plan.nextCoinFreezeActive,
                    "diamondFreezeActive" to plan.nextDiamondFreezeActive,
                    "completeFinancialFreeze" to plan.nextCompleteFinancialFreeze,
                    "financialFreezeReason" to if (plan.nextFinancialFreezeActive) liveUser.financialFreezeReason.orEmpty() else "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (origFreezeRef != null && origFreezeSnap != null && origFreezeSnap.exists()) {
                val nextFreezeStatus = if (plan.nextFinancialFreezeActive) "partially_unfrozen" else "unfrozen"
                tx.update(
                    origFreezeRef,
                    mapOf(
                        "status" to nextFreezeStatus,
                        "unfreezeReason" to plan.reason,
                        "unfrozenAtMillis" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            tx.set(
                auditRef,
                mapOf(
                    "actionId" to auditId,
                    "ownerUid" to ownerUid,
                    "targetUid" to targetUid,
                    "targetAppId" to appId,
                    "actionType" to "account_unfreeze",
                    "assetType" to plan.assetType,
                    "amount" to (plan.coinsUnfrozenDelta + plan.diamondsUnfrozenDelta),
                    "previousStatus" to plan.previousMode.wireValue,
                    "newStatus" to plan.nextMode.wireValue,
                    "reason" to plan.reason,
                    "relatedTransactionId" to plan.originalFreezeId,
                    "idempotencyKey" to cleanKey,
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                notifRef,
                mapOf(
                    "userId" to targetUid,
                    "type" to "system",
                    "title" to "Financial Security Hold Released",
                    "body" to "${option.label}: ${plan.reason}".take(220),
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            plan
        }.await()
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 5. OWNER SECURE ASSET RECOVERY (FULL & PARTIAL, NEVER ALTERS HISTORY)
    // ─────────────────────────────────────────────────────────────────────────

    data class VerifiedOriginalTransaction(
        val txId: String,
        val assetType: String,
        val originalAmount: Long,
        val alreadyRecovered: Long,
        val sourceCollection: String
    )

    suspend fun verifyOriginalTransaction(txId: String, assetType: String): Result<VerifiedOriginalTransaction> =
        ownerCall("verifyOriginalTransaction") {
            val cleanId = txId.trim()
            require(cleanId.length >= 3) { "Enter a valid transaction ID." }
            val cleanAsset = assetType.trim().uppercase(Locale.US)

            var amount = 0L
            var sourceCol = ""
            val ecoSnap = db.collection("coinEconomyLedger").document(cleanId).get().await()
            if (ecoSnap.exists()) {
                sourceCol = "coinEconomyLedger"
                amount = if (cleanAsset == "COINS") {
                    (ecoSnap.getLong("coinAmount") ?: 0L)
                } else {
                    (ecoSnap.getLong("diamondAmount") ?: 0L)
                }
            }
            if (amount <= 0L && cleanAsset == "COINS") {
                val rSnap = db.collection("coinRecharges").document(cleanId).get().await()
                if (rSnap.exists()) {
                    sourceCol = "coinRecharges"
                    amount = rSnap.getLong("amountCoins") ?: 0L
                }
            }
            if (amount <= 0L) {
                val dSnap = db.collection("directCoinTransfers").document(cleanId).get().await()
                if (dSnap.exists()) {
                    sourceCol = "directCoinTransfers"
                    amount = if (cleanAsset == "COINS") {
                        dSnap.getLong("coinsSent") ?: 0L
                    } else {
                        dSnap.getLong("receiverWithdrawalPoints") ?: 0L
                    }
                }
            }
            if (amount <= 0L) {
                val gSnap = db.collection("giftTransactions").document(cleanId).get().await()
                if (gSnap.exists()) {
                    sourceCol = "giftTransactions"
                    amount = if (cleanAsset == "COINS") {
                        gSnap.getLong("totalCoins") ?: 0L
                    } else {
                        gSnap.getLong("receiverRewardPoints") ?: 0L
                    }
                }
            }
            if (amount <= 0L) {
                throw NoSuchElementException("Original $cleanAsset transaction \"$cleanId\" was not found.")
            }

            val prevRecoveries = db.collection("financialRecoveryRecords")
                .whereEqualTo("originalTransactionId", cleanId)
                .get().await()
            val alreadyRec = prevRecoveries.documents
                .filter { (it.getString("assetType") ?: "").equals(cleanAsset, ignoreCase = true) }
                .sumOf { (it.getLong("recoveredAmount") ?: 0L).coerceAtLeast(0L) }

            VerifiedOriginalTransaction(cleanId, cleanAsset, amount, alreadyRec, sourceCol)
        }

    suspend fun recoverAccountAssets(
        sourceUid: String,
        assetType: String,
        originalTransactionId: String,
        requestedAmount: Long = 0L,
        allowPartialRecovery: Boolean = true,
        reason: String,
        idempotencyKey: String? = null
    ): Result<OwnerFinancialSecurityEngine.RecoveryPlan> = ownerCall("recoverAccountAssets") { ownerUid ->
        val verified = verifyOriginalTransaction(originalTransactionId, assetType).getOrThrow()
        val cleanKey = OwnerFinancialSecurityEngine.sanitizeKey(
            idempotencyKey ?: UUID.randomUUID().toString().replace("-", "").take(16),
            "rec"
        )
        val recoveryId = "rec_$cleanKey"
        val auditId = "aud_rec_$cleanKey"
        val nowMs = System.currentTimeMillis()
        val cleanAsset = verified.assetType

        val sourceRef = db.collection("users").document(sourceUid)
        val poolRef = db.collection("financialRecoveryPool").document(cleanAsset.lowercase(Locale.US))
        val recRef = db.collection("financialRecoveryRecords").document(recoveryId)
        val ecoRef = db.collection("coinEconomyLedger").document(recoveryId)
        val auditRef = db.collection("ownerFinancialAuditLogs").document(auditId)
        val walletTxRef = sourceRef.collection("walletTransactions").document(recoveryId)

        db.runTransaction { tx ->
            if (tx.get(recRef).exists()) {
                throw IllegalStateException("Recovery $recoveryId was already processed.")
            }
            val sourceSnap = tx.get(sourceRef)
            if (!sourceSnap.exists()) throw NoSuchElementException("Source account $sourceUid not found.")
            val liveUser = sourceSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.copy(id = sourceSnap.id, userId = sourceSnap.id)
                ?: throw IllegalStateException("Unable to read source account.")
            val poolSnap = tx.get(poolRef)

            val plan = OwnerFinancialSecurityEngine.computeRecoveryPlan(
                user = liveUser,
                assetType = cleanAsset,
                originalTransactionId = verified.txId,
                originalCreditedAmount = verified.originalAmount,
                alreadyRecoveredForTx = verified.alreadyRecovered,
                requestedAmount = requestedAmount,
                includeFrozen = true,
                allowPartialRecovery = allowPartialRecovery,
                reason = reason,
                idempotencyKey = cleanKey
            ).getOrThrow()

            val appId = liveUser.lalaId.ifBlank { sourceUid }
            val sourceName = liveUser.displayName.ifBlank { "User" }.take(60)
            val prevPoolAvail = (poolSnap.getLong("availableBalance") ?: 0L).coerceAtLeast(0L)
            val prevPoolRec = (poolSnap.getLong("totalRecovered") ?: 0L).coerceAtLeast(0L)
            val prevPoolTx = (poolSnap.getLong("totalTransferred") ?: 0L).coerceAtLeast(0L)

            if (cleanAsset == "COINS") {
                tx.update(
                    sourceRef,
                    mapOf(
                        "coinsBalance" to plan.nextAvailableBalance,
                        "frozenCoins" to plan.nextFrozenBalance,
                        "frozenRechargeCoins" to plan.nextCategoryFrozenBalance,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                tx.update(
                    sourceRef,
                    mapOf(
                        "withdrawalDiamonds" to plan.nextAvailableBalance,
                        "rewardPointsBalance" to plan.nextAvailableBalance,
                        "frozenDiamonds" to plan.nextFrozenBalance,
                        "frozenWithdrawalDiamonds" to plan.nextCategoryFrozenBalance,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            tx.set(
                poolRef,
                mapOf(
                    "assetType" to cleanAsset,
                    "availableBalance" to (prevPoolAvail + plan.recoveredAmount),
                    "totalRecovered" to (prevPoolRec + plan.recoveredAmount),
                    "totalTransferred" to prevPoolTx,
                    "updatedAtMillis" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )

            tx.set(
                recRef,
                mapOf(
                    "recoveryId" to recoveryId,
                    "ownerUid" to ownerUid,
                    "sourceUid" to sourceUid,
                    "sourceAppId" to appId,
                    "sourceName" to sourceName,
                    "originalTransactionId" to verified.txId,
                    "assetType" to cleanAsset,
                    "originalAmount" to plan.originalAmount,
                    "recoveredAmount" to plan.recoveredAmount,
                    "unrecoverableAmount" to plan.unrecoverableAmount,
                    "transferredAmount" to 0L,
                    "partialRecovery" to plan.partialRecovery,
                    "status" to "recovered",
                    "reason" to plan.reason,
                    "idempotencyKey" to cleanKey,
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val prevSourceBal = if (cleanAsset == "COINS") liveUser.coinsBalance else maxOf(liveUser.withdrawalDiamonds, liveUser.rewardPointsBalance)
            tx.set(
                ecoRef,
                WalletEconomyCalculator.buildEconomyLedgerPayload(
                    txId = recoveryId,
                    senderUid = sourceUid,
                    senderName = sourceName,
                    receiverUid = ownerUid,
                    receiverName = "Owner Recovery Pool ($cleanAsset)",
                    transactionType = plan.actionType,
                    coinAmount = if (cleanAsset == "COINS") plan.recoveredAmount else 0L,
                    diamondAmount = if (cleanAsset == "DIAMONDS") plan.recoveredAmount else 0L,
                    previousBalance = prevSourceBal,
                    newBalance = plan.nextAvailableBalance,
                    currency = cleanAsset,
                    status = "completed",
                    note = "Owner recovery (${verified.txId}): ${plan.reason}".take(160),
                    createdAtMillis = nowMs,
                    serverTimestampValue = FieldValue.serverTimestamp()
                )
            )

            tx.set(
                walletTxRef,
                mapOf(
                    "userId" to sourceUid,
                    "type" to "admin_deduct",
                    "direction" to "expense",
                    "title" to "Owner Recovery (${verified.txId}): ${plan.reason}".take(120),
                    "accountType" to if (cleanAsset == "COINS") "Coins account" else "Withdrawal Diamonds",
                    "targetId" to recoveryId,
                    "amount" to plan.recoveredAmount,
                    "balanceAfter" to plan.nextAvailableBalance,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                auditRef,
                mapOf(
                    "actionId" to auditId,
                    "ownerUid" to ownerUid,
                    "targetUid" to sourceUid,
                    "targetAppId" to appId,
                    "actionType" to plan.actionType,
                    "assetType" to cleanAsset,
                    "amount" to plan.recoveredAmount,
                    "previousStatus" to "eligible_${plan.requestedAmount}",
                    "newStatus" to if (plan.partialRecovery) "partial_recovered_${plan.recoveredAmount}" else "recovered_${plan.recoveredAmount}",
                    "reason" to plan.reason,
                    "relatedTransactionId" to verified.txId,
                    "idempotencyKey" to cleanKey,
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            plan
        }.await()
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 6. TRANSFER RECOVERED BALANCES TO COMPATIBLE WALLET ONLY
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun transferRecoveredAssets(
        assetType: String,
        destination: RecoveryWalletDestination,
        recipientUid: String,
        amount: Long,
        reason: String,
        relatedRecoveryId: String = "",
        idempotencyKey: String? = null
    ): Result<OwnerFinancialSecurityEngine.RecoveredTransferPlan> = ownerCall("transferRecoveredAssets") { ownerUid ->
        val cleanAsset = assetType.trim().uppercase(Locale.US)
        val cleanKey = OwnerFinancialSecurityEngine.sanitizeKey(
            idempotencyKey ?: UUID.randomUUID().toString().replace("-", "").take(16),
            "rectx"
        )
        val transferId = "rectx_$cleanKey"
        val auditId = "aud_rectx_$cleanKey"
        val nowMs = System.currentTimeMillis()

        val poolRef = db.collection("financialRecoveryPool").document(cleanAsset.lowercase(Locale.US))
        val recipientRef = db.collection("users").document(recipientUid)
        val sellerRef = if (destination == RecoveryWalletDestination.COIN_SELLER_INVENTORY) {
            db.collection("coinSellers").document(recipientUid)
        } else null
        val ecoRef = db.collection("coinEconomyLedger").document(transferId)
        val walletTxRef = recipientRef.collection("walletTransactions").document(transferId)
        val auditRef = db.collection("ownerFinancialAuditLogs").document(auditId)
        val notifRef = recipientRef.collection("notifications").document("not_$transferId")

        db.runTransaction { tx ->
            if (tx.get(auditRef).exists()) {
                throw IllegalStateException("Recovered transfer $transferId was already executed.")
            }
            val poolSnap = tx.get(poolRef)
            val poolAvail = (poolSnap.getLong("availableBalance") ?: 0L).coerceAtLeast(0L)
            val poolRec = (poolSnap.getLong("totalRecovered") ?: 0L).coerceAtLeast(0L)
            val poolTx = (poolSnap.getLong("totalTransferred") ?: 0L).coerceAtLeast(0L)

            val recSnap = tx.get(recipientRef)
            if (!recSnap.exists()) throw NoSuchElementException("Recipient account $recipientUid not found.")
            val recipient = recSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.copy(id = recSnap.id, userId = recSnap.id)
                ?: throw IllegalStateException("Unable to read recipient profile.")
            val sellerSnap = sellerRef?.let { tx.get(it) }

            val plan = OwnerFinancialSecurityEngine.computeRecoveredTransferPlan(
                assetType = cleanAsset,
                destination = destination,
                poolAvailableAmount = poolAvail,
                transferAmount = amount,
                recipient = recipient,
                reason = reason,
                idempotencyKey = cleanKey
            ).getOrThrow()

            val recAppId = recipient.lalaId.ifBlank { recipientUid }
            val recName = recipient.displayName.ifBlank { "User" }.take(60)
            val prevBal: Long
            val newBal: Long

            when (destination) {
                RecoveryWalletDestination.USER_WALLET,
                RecoveryWalletDestination.AGENT_WALLET -> {
                    prevBal = recipient.coinsBalance.coerceAtLeast(0L)
                    newBal = prevBal + plan.amount
                    tx.update(recipientRef, mapOf("coinsBalance" to newBal, "updatedAt" to FieldValue.serverTimestamp()))
                }
                RecoveryWalletDestination.COIN_TRADING_WALLET -> {
                    prevBal = recipient.tradableCoinsBalance.coerceAtLeast(0L)
                    newBal = prevBal + plan.amount
                    tx.update(recipientRef, mapOf("tradableCoinsBalance" to newBal, "updatedAt" to FieldValue.serverTimestamp()))
                }
                RecoveryWalletDestination.COIN_SELLER_INVENTORY -> {
                    if (sellerRef == null || sellerSnap == null || !sellerSnap.exists()) {
                        throw IllegalStateException("Recipient does not have an active Coin Seller inventory.")
                    }
                    prevBal = (sellerSnap.getLong("coinBalance") ?: 0L).coerceAtLeast(0L)
                    newBal = prevBal + plan.amount
                    tx.update(sellerRef, mapOf("coinBalance" to newBal, "updatedAt" to FieldValue.serverTimestamp()))
                }
                RecoveryWalletDestination.ELIGIBLE_DIAMOND_WALLET -> {
                    prevBal = maxOf(recipient.withdrawalDiamonds.coerceAtLeast(0L), recipient.rewardPointsBalance.coerceAtLeast(0L))
                    newBal = prevBal + plan.amount
                    tx.update(
                        recipientRef,
                        mapOf(
                            "withdrawalDiamonds" to newBal,
                            "rewardPointsBalance" to newBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            tx.set(
                poolRef,
                mapOf(
                    "assetType" to cleanAsset,
                    "availableBalance" to plan.poolRemainingAfter,
                    "totalRecovered" to poolRec,
                    "totalTransferred" to (poolTx + plan.amount),
                    "updatedAtMillis" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )

            tx.set(
                ecoRef,
                WalletEconomyCalculator.buildEconomyLedgerPayload(
                    txId = transferId,
                    senderUid = ownerUid,
                    senderName = "Owner Recovered Pool ($cleanAsset)",
                    receiverUid = recipientUid,
                    receiverName = recName,
                    transactionType = "recovered_balance_transfer",
                    coinAmount = if (cleanAsset == "COINS") plan.amount else 0L,
                    diamondAmount = if (cleanAsset == "DIAMONDS") plan.amount else 0L,
                    previousBalance = prevBal,
                    newBalance = newBal,
                    currency = cleanAsset,
                    status = "completed",
                    note = "Recovered $cleanAsset -> ${destination.label}: ${plan.reason}".take(160),
                    createdAtMillis = nowMs,
                    serverTimestampValue = FieldValue.serverTimestamp()
                )
            )

            tx.set(
                walletTxRef,
                mapOf(
                    "userId" to recipientUid,
                    "type" to "admin_add",
                    "direction" to "gain",
                    "title" to "Recovered $cleanAsset Credit (${destination.label})".take(120),
                    "accountType" to destination.label.take(40),
                    "targetId" to transferId,
                    "amount" to plan.amount,
                    "balanceAfter" to newBal,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                auditRef,
                mapOf(
                    "actionId" to auditId,
                    "ownerUid" to ownerUid,
                    "targetUid" to recipientUid,
                    "targetAppId" to recAppId,
                    "actionType" to "recovered_balance_transfer",
                    "assetType" to cleanAsset,
                    "amount" to plan.amount,
                    "previousStatus" to "pool_$poolAvail",
                    "newStatus" to "credited_${destination.wireValue}",
                    "reason" to plan.reason,
                    "relatedTransactionId" to relatedRecoveryId.trim().take(128),
                    "idempotencyKey" to cleanKey,
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                notifRef,
                mapOf(
                    "userId" to recipientUid,
                    "type" to "system",
                    "title" to "Recovered $cleanAsset Received",
                    "body" to "${plan.amount} $cleanAsset credited to ${destination.label}.".take(220),
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            plan
        }.await()
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 7. OWNER COIN & DIAMOND GENERATOR (NON-REVENUE, ISOLATED FROM COIN SELLER)
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun generateOwnerAssets(
        targetUid: String,
        assetType: String,
        destination: RecoveryWalletDestination,
        amount: Long,
        reason: String,
        idempotencyKey: String? = null
    ): Result<OwnerFinancialSecurityEngine.OwnerGenerationPlan> = ownerCall("generateOwnerAssets") { ownerUid ->
        val cleanAsset = assetType.trim().uppercase(Locale.US)
        val cleanKey = OwnerFinancialSecurityEngine.sanitizeKey(
            idempotencyKey ?: UUID.randomUUID().toString().replace("-", "").take(16),
            "ogen"
        )
        val txId = "ogen_$cleanKey"
        val auditId = "aud_ogen_$cleanKey"
        val nowMs = System.currentTimeMillis()

        val targetRef = db.collection("users").document(targetUid)
        val sellerRef = if (destination == RecoveryWalletDestination.COIN_SELLER_INVENTORY) {
            db.collection("coinSellers").document(targetUid)
        } else null
        val ecoRef = db.collection("coinEconomyLedger").document(txId)
        val walletTxRef = targetRef.collection("walletTransactions").document(txId)
        val auditRef = db.collection("ownerFinancialAuditLogs").document(auditId)

        db.runTransaction { tx ->
            if (tx.get(auditRef).exists()) {
                throw IllegalStateException("Owner generation $txId was already executed.")
            }
            val snap = tx.get(targetRef)
            if (!snap.exists()) throw NoSuchElementException("Target account $targetUid not found.")
            val target = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.copy(id = snap.id, userId = snap.id)
                ?: throw IllegalStateException("Unable to read target account.")
            val sellerSnap = sellerRef?.let { tx.get(it) }

            val curBal = when (destination) {
                RecoveryWalletDestination.USER_WALLET,
                RecoveryWalletDestination.AGENT_WALLET -> target.coinsBalance.coerceAtLeast(0L)
                RecoveryWalletDestination.COIN_TRADING_WALLET -> target.tradableCoinsBalance.coerceAtLeast(0L)
                RecoveryWalletDestination.COIN_SELLER_INVENTORY -> {
                    if (sellerRef == null || sellerSnap == null || !sellerSnap.exists()) {
                        throw IllegalStateException("Target does not have an active Coin Seller inventory.")
                    }
                    (sellerSnap.getLong("coinBalance") ?: 0L).coerceAtLeast(0L)
                }
                RecoveryWalletDestination.ELIGIBLE_DIAMOND_WALLET ->
                    maxOf(target.withdrawalDiamonds.coerceAtLeast(0L), target.rewardPointsBalance.coerceAtLeast(0L))
            }

            val plan = OwnerFinancialSecurityEngine.computeOwnerGenerationPlan(
                assetType = cleanAsset,
                destination = destination,
                amount = amount,
                currentBalance = curBal,
                reason = reason,
                idempotencyKey = cleanKey
            ).getOrThrow()

            when (destination) {
                RecoveryWalletDestination.USER_WALLET,
                RecoveryWalletDestination.AGENT_WALLET ->
                    tx.update(targetRef, mapOf("coinsBalance" to plan.newBalance, "updatedAt" to FieldValue.serverTimestamp()))
                RecoveryWalletDestination.COIN_TRADING_WALLET ->
                    tx.update(targetRef, mapOf("tradableCoinsBalance" to plan.newBalance, "updatedAt" to FieldValue.serverTimestamp()))
                RecoveryWalletDestination.COIN_SELLER_INVENTORY ->
                    tx.update(sellerRef!!, mapOf("coinBalance" to plan.newBalance, "updatedAt" to FieldValue.serverTimestamp()))
                RecoveryWalletDestination.ELIGIBLE_DIAMOND_WALLET ->
                    tx.update(
                        targetRef,
                        mapOf(
                            "withdrawalDiamonds" to plan.newBalance,
                            "rewardPointsBalance" to plan.newBalance,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
            }

            val targetAppId = target.lalaId.ifBlank { targetUid }
            val targetName = target.displayName.ifBlank { "User" }.take(60)
            val ecoMap = WalletEconomyCalculator.buildEconomyLedgerPayload(
                txId = txId,
                senderUid = ownerUid,
                senderName = "Owner Non-Revenue Generator",
                receiverUid = targetUid,
                receiverName = targetName,
                transactionType = plan.actionType,
                coinAmount = if (cleanAsset == "COINS") plan.amount else 0L,
                diamondAmount = if (cleanAsset == "DIAMONDS") plan.amount else 0L,
                previousBalance = plan.previousBalance,
                newBalance = plan.newBalance,
                currency = cleanAsset,
                status = "completed",
                note = "[Non-Revenue Owner Issuance] ${plan.reason}".take(160),
                createdAtMillis = nowMs,
                serverTimestampValue = FieldValue.serverTimestamp()
            ) + mapOf("isCustomerRevenue" to false)
            tx.set(ecoRef, ecoMap)

            tx.set(
                walletTxRef,
                mapOf(
                    "userId" to targetUid,
                    "type" to "admin_add",
                    "direction" to "gain",
                    "title" to "Owner Issuance (${destination.label})".take(120),
                    "accountType" to destination.label.take(40),
                    "targetId" to txId,
                    "amount" to plan.amount,
                    "balanceAfter" to plan.newBalance,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                auditRef,
                mapOf(
                    "actionId" to auditId,
                    "ownerUid" to ownerUid,
                    "targetUid" to targetUid,
                    "targetAppId" to targetAppId,
                    "actionType" to plan.actionType,
                    "assetType" to cleanAsset,
                    "amount" to plan.amount,
                    "previousStatus" to "bal_${plan.previousBalance}",
                    "newStatus" to "non_revenue_bal_${plan.newBalance}",
                    "reason" to plan.reason,
                    "relatedTransactionId" to txId,
                    "idempotencyKey" to cleanKey,
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            plan
        }.await()
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 8. INVESTIGATIONS & SUSPICIOUS ALERTS (HUMAN REVIEW REQUIRED)
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun updateInvestigationCase(
        caseId: String,
        newStatus: String,
        internalNotes: String,
        privateEvidenceUrls: List<String>,
        reason: String
    ): Result<Unit> = ownerCall("updateInvestigationCase") { ownerUid ->
        val cleanStatus = newStatus.trim().lowercase(Locale.US)
        require(cleanStatus in setOf("pending", "under_review", "completed", "dismissed")) {
            "Invalid investigation status."
        }
        val cleanReason = reason.trim()
        require(cleanReason.length in 3..300) { "Enter a valid status change reason (3–300 chars)." }
        val nowMs = System.currentTimeMillis()
        val key = OwnerFinancialSecurityEngine.sanitizeKey(UUID.randomUUID().toString().replace("-", "").take(14), "inv")
        val caseRef = db.collection("financialInvestigations").document(caseId)
        val auditRef = db.collection("ownerFinancialAuditLogs").document("aud_inv_$key")

        db.runTransaction { tx ->
            val snap = tx.get(caseRef)
            if (!snap.exists()) throw NoSuchElementException("Investigation case $caseId not found.")
            val prevStatus = snap.getString("status") ?: "pending"
            val targetUid = snap.getString("targetUid") ?: "unknown"
            val targetAppId = snap.getString("targetAppId") ?: targetUid

            tx.update(
                caseRef,
                mapOf(
                    "status" to cleanStatus,
                    "internalNotes" to internalNotes.trim().take(1000),
                    "privateEvidenceUrls" to privateEvidenceUrls.map { it.trim() }.filter { it.isNotBlank() }.take(10),
                    "updatedAtMillis" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                auditRef,
                mapOf(
                    "actionId" to "aud_inv_$key",
                    "ownerUid" to ownerUid,
                    "targetUid" to targetUid,
                    "targetAppId" to targetAppId,
                    "actionType" to "investigation_status_change",
                    "assetType" to "ALL",
                    "amount" to 0L,
                    "previousStatus" to prevStatus,
                    "newStatus" to cleanStatus,
                    "reason" to cleanReason,
                    "relatedTransactionId" to caseId,
                    "idempotencyKey" to key,
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()
    }

    suspend fun persistSuspiciousAlerts(alerts: List<SuspiciousTransactionAlert>): Result<Int> =
        ownerCall("persistSuspiciousAlerts") {
            var created = 0
            for (alert in alerts.take(25)) {
                val ref = db.collection("suspiciousTransactions").document(alert.alertId)
                val exists = runCatching { ref.get().await().exists() }.getOrDefault(false)
                if (!exists) {
                    ref.set(
                        mapOf(
                            "alertId" to alert.alertId,
                            "txId" to alert.txId,
                            "targetUid" to alert.targetUid,
                            "targetAppId" to alert.targetAppId.ifBlank { alert.targetUid },
                            "targetName" to alert.targetName.ifBlank { "Account" }.take(60),
                            "alertType" to alert.alertType,
                            "investigationCategory" to alert.investigationCategory,
                            "severity" to alert.severity,
                            "assetType" to alert.assetType,
                            "amount" to alert.amount,
                            "summary" to alert.summary.take(300),
                            "reviewStatus" to "pending_review",
                            "humanReviewRequired" to true,
                            "createdAtMillis" to alert.createdAtMillis,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    created++
                }
            }
            created
        }

    suspend fun updateSuspiciousAlertStatus(alertId: String, newStatus: String): Result<Unit> =
        ownerCall("updateSuspiciousAlertStatus") {
            val clean = newStatus.trim().lowercase(Locale.US)
            require(clean in setOf("pending_review", "under_review", "cleared", "escalated")) {
                "Invalid alert review status."
            }
            db.collection("suspiciousTransactions").document(alertId).update("reviewStatus", clean).await()
        }
}

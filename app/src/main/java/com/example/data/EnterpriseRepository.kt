package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.random.Random

class EnterpriseRepository(context: Context) {

    private val db: FirebaseFirestore =
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))

    private val estimate = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    private fun <T> observeCollection(
        query: Query,
        clazz: Class<T>
    ): Flow<List<T>> = callbackFlow {
        val reg = query.addSnapshotListener { snap, err ->
            if (err != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull { it.toObject(clazz, estimate) } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    // --- REAL-TIME STREAMS ---

    fun observeMyStaffRole(uid: String): Flow<StaffRole?> = callbackFlow {
        val reg = db.collection("staffRoles").document(uid).addSnapshotListener { snap, err ->
            if (err != null) {
                trySend(null)
                return@addSnapshotListener
            }
            trySend(snap?.toObject(StaffRole::class.java, estimate))
        }
        awaitClose { reg.remove() }
    }

    fun observeMyCoinSeller(uid: String): Flow<CoinSeller?> = callbackFlow {
        val reg = db.collection("coinSellers").document(uid).addSnapshotListener { snap, err ->
            if (err != null) {
                trySend(null)
                return@addSnapshotListener
            }
            trySend(snap?.toObject(CoinSeller::class.java, estimate))
        }
        awaitClose { reg.remove() }
    }

    fun observeMyHostRecord(uid: String): Flow<HostRecord?> = callbackFlow {
        val reg = db.collection("hosts").document(uid).addSnapshotListener { snap, err ->
            if (err != null) {
                trySend(null)
                return@addSnapshotListener
            }
            trySend(snap?.toObject(HostRecord::class.java, estimate))
        }
        awaitClose { reg.remove() }
    }

    fun observeAppSettings(): Flow<AppSettings> = callbackFlow {
        val reg = db.collection("appSettings").document("global").addSnapshotListener { snap, err ->
            if (err != null) {
                trySend(AppSettings())
                return@addSnapshotListener
            }
            trySend(snap?.toObject(AppSettings::class.java, estimate) ?: AppSettings())
        }
        awaitClose { reg.remove() }
    }

    fun observeActiveBanners(): Flow<List<PromoBanner>> =
        observeCollection(
            db.collection("promoBanners").whereEqualTo("active", true).limit(30),
            PromoBanner::class.java
        )

    fun observeAllBanners(): Flow<List<PromoBanner>> =
        observeCollection(
            db.collection("promoBanners").orderBy("createdAt", Query.Direction.DESCENDING).limit(60),
            PromoBanner::class.java
        )

    fun observeAllUsers(): Flow<List<UserProfile>> =
        observeCollection(
            db.collection("users").orderBy("updatedAt", Query.Direction.DESCENDING).limit(200),
            UserProfile::class.java
        )

    fun observeAllStaffRoles(): Flow<List<StaffRole>> =
        observeCollection(
            db.collection("staffRoles").orderBy("updatedAt", Query.Direction.DESCENDING).limit(100),
            StaffRole::class.java
        )

    fun observeAllCoinSellers(activeOnly: Boolean = false): Flow<List<CoinSeller>> {
        val q = if (activeOnly) {
            db.collection("coinSellers").whereEqualTo("active", true).limit(100)
        } else {
            db.collection("coinSellers").orderBy("updatedAt", Query.Direction.DESCENDING).limit(100)
        }
        return observeCollection(q, CoinSeller::class.java)
    }

    fun observeCoinRecharges(actorUidFilter: String? = null): Flow<List<CoinRecharge>> {
        val q = if (actorUidFilter != null) {
            db.collection("coinRecharges").whereEqualTo("actorUid", actorUidFilter).limit(100)
        } else {
            db.collection("coinRecharges").orderBy("createdAt", Query.Direction.DESCENDING).limit(150)
        }
        return observeCollection(q, CoinRecharge::class.java)
    }

    fun observeAllAgencies(bdUidFilter: String? = null): Flow<List<AgentProfile>> {
        val q = if (bdUidFilter != null) {
            db.collection("agents").whereEqualTo("bdManagerUid", bdUidFilter).limit(100)
        } else {
            db.collection("agents").orderBy("updatedAt", Query.Direction.DESCENDING).limit(120)
        }
        return observeCollection(q, AgentProfile::class.java)
    }

    fun observeAllHosts(agencyUidFilter: String? = null): Flow<List<HostRecord>> {
        val q = if (agencyUidFilter != null) {
            db.collection("hosts").whereEqualTo("agencyUid", agencyUidFilter).limit(150)
        } else {
            db.collection("hosts").orderBy("updatedAt", Query.Direction.DESCENDING).limit(150)
        }
        return observeCollection(q, HostRecord::class.java)
    }

    fun observeAllLiveRooms(): Flow<List<LiveRoom>> =
        observeCollection(
            db.collection("liveRooms").orderBy("updatedAt", Query.Direction.DESCENDING).limit(100),
            LiveRoom::class.java
        )

    fun observeRewardsPayouts(recipientUidFilter: String? = null): Flow<List<RewardPayout>> {
        val q = if (recipientUidFilter != null) {
            db.collection("rewardsPayouts").whereEqualTo("recipientUid", recipientUidFilter).limit(100)
        } else {
            db.collection("rewardsPayouts").orderBy("createdAt", Query.Direction.DESCENDING).limit(150)
        }
        return observeCollection(q, RewardPayout::class.java)
    }

    fun observeAllWithdrawals(): Flow<List<WithdrawalRequest>> =
        observeCollection(
            db.collection("withdrawalRequests").orderBy("createdAt", Query.Direction.DESCENDING).limit(120),
            WithdrawalRequest::class.java
        )

    fun observeAuditLogs(): Flow<List<AuditLog>> =
        observeCollection(
            db.collection("auditLogs").orderBy("createdAt", Query.Direction.DESCENDING).limit(150),
            AuditLog::class.java
        )

    fun observeAdminAuditLogs(): Flow<List<AdminAuditLog>> =
        observeCollection(
            db.collection("admin_audit_logs").orderBy("timestamp", Query.Direction.DESCENDING).limit(200),
            AdminAuditLog::class.java
        )

    fun observeSellerInventoryLedger(sellerUidFilter: String? = null): Flow<List<CoinSellerInventoryTx>> {
        val q = if (sellerUidFilter != null) {
            db.collection("coinSellerInventoryLedger")
                .whereEqualTo("sellerUid", sellerUidFilter)
                .limit(150)
        } else {
            db.collection("coinSellerInventoryLedger")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(200)
        }
        return observeCollection(q, CoinSellerInventoryTx::class.java)
    }

    fun observeAllDiamondLedger(): Flow<List<DiamondLedgerEntry>> =
        observeCollection(
            db.collection("diamondLedger").orderBy("createdAt", Query.Direction.DESCENDING).limit(200),
            DiamondLedgerEntry::class.java
        )

    fun observeCoinEconomyLedger(limit: Long = 200L): Flow<List<CoinEconomyLedgerEntry>> =
        observeCollection(
            db.collection("coinEconomyLedger").orderBy("createdAt", Query.Direction.DESCENDING).limit(limit.coerceIn(20L, 250L)),
            CoinEconomyLedgerEntry::class.java
        )

    fun observeBadgeCatalog(): Flow<List<BadgeCatalogItem>> =
        observeCollection(
            db.collection("badgeCatalog").limit(80),
            BadgeCatalogItem::class.java
        )

    fun observeFrameCatalog(): Flow<List<FrameCatalogItem>> =
        observeCollection(
            db.collection("frameCatalog").limit(80),
            FrameCatalogItem::class.java
        )

    // --- IMMUTABLE AUDIT LOGGER (admin_audit_logs + legacy auditLogs) ---

    suspend fun logAudit(
        actorUid: String,
        actorName: String,
        actorRole: String,
        actionType: String,
        targetId: String,
        summary: String,
        affectedUserId: String = targetId,
        targetResourceId: String? = null,
        financialOperation: Boolean = false,
        previousValue: String = "",
        newValue: String = "",
        previousNumericValue: Long? = null,
        newNumericValue: Long? = null,
        deltaAmount: Long? = null,
        currency: String? = null,
        receiptRef: String? = null
    ) {
        val rawSuffix = UUID.randomUUID().toString().replace("-", "").take(14)
        val nowMs = System.currentTimeMillis()
        val safeAdminName = actorName.ifBlank { "Staff" }.take(60)
        val safeRole = actorRole.ifBlank { "ceo" }.take(32)
        val safeAction = actionType.ifBlank { "admin_action" }.take(64)
        val safeAffectedUid = affectedUserId.take(128)
        val safeSummary = summary.ifBlank { safeAction }.take(400)
        val safePrev = if (financialOperation && previousValue.isBlank()) "unspecified" else previousValue.take(400)
        val safeNew = if (financialOperation && newValue.isBlank()) safeSummary.take(400) else newValue.take(400)

        val adminAuditPayload = mutableMapOf<String, Any?>(
            "adminUid" to actorUid.take(128),
            "adminName" to safeAdminName,
            "adminRole" to safeRole,
            "actionType" to safeAction,
            "affectedUserId" to safeAffectedUid,
            "targetResourceId" to targetResourceId?.take(128)?.ifBlank { null },
            "financialOperation" to financialOperation,
            "previousValue" to safePrev,
            "newValue" to safeNew,
            "previousNumericValue" to previousNumericValue,
            "newNumericValue" to newNumericValue,
            "deltaAmount" to deltaAmount,
            "currency" to currency?.take(24)?.ifBlank { null },
            "receiptRef" to receiptRef?.take(64)?.ifBlank { null },
            "summary" to safeSummary,
            "timestamp" to FieldValue.serverTimestamp(),
            "createdAtMillis" to nowMs
        ).filterValues { it != null }

        runCatching {
            db.collection("admin_audit_logs").document("aal_$rawSuffix").set(adminAuditPayload).await()
        }

        val legacyPayload = mapOf(
            "actorUid" to actorUid,
            "actorName" to safeAdminName,
            "actorRole" to safeRole,
            "actionType" to safeAction.take(48),
            "targetId" to targetId.take(128),
            "summary" to safeSummary.take(300),
            "createdAt" to FieldValue.serverTimestamp()
        )
        runCatching { db.collection("auditLogs").document("aud_${rawSuffix.take(12)}").set(legacyPayload).await() }
    }

    // --- USER MANAGEMENT (WITH DUPLICATE-ID PROTECTION) ---

    suspend fun findUserByQuery(query: String): UserProfile? {
        val norm = CeoAdminEconomyEngine.normalizeQuery(query).strippedId
        if (norm.isEmpty()) return null
        val trimmed = query.trim()
        // 1. Direct UID lookup
        val byUid = runCatching {
            db.collection("users").document(trimmed).get().await()
                .toObject(UserProfile::class.java, estimate)
        }.getOrNull()
        if (byUid != null) return byUid
        // 2. Numeric lalaId lookup (supports "ID:1111" or "1111")
        val byId = runCatching {
            db.collection("users").whereEqualTo("lalaId", norm).limit(1).get().await()
                .documents.firstOrNull()?.toObject(UserProfile::class.java, estimate)
        }.getOrNull()
        if (byId != null) return byId
        // 3. Coin Seller code lookup (e.g. CS-2488)
        if (norm.startsWith("cs-") || norm.startsWith("cs")) {
            val sellerUid = runCatching {
                db.collection("coinSellers").whereEqualTo("sellerCode", trimmed.uppercase()).limit(1).get().await()
                    .documents.firstOrNull()?.getString("sellerUid")
            }.getOrNull()
            if (!sellerUid.isNullOrBlank()) {
                val sellerUser = runCatching {
                    db.collection("users").document(sellerUid).get().await()
                        .toObject(UserProfile::class.java, estimate)
                }.getOrNull()
                if (sellerUser != null) return sellerUser
            }
        }
        // 4. Agency code / Agency ID lookup
        val agencyUid = runCatching {
            db.collection("agents").whereEqualTo("agencyIdCode", trimmed.uppercase()).limit(1).get().await()
                .documents.firstOrNull()?.getString("agentUid")
                ?: db.collection("agents").whereEqualTo("inviteCode", trimmed.uppercase()).limit(1).get().await()
                    .documents.firstOrNull()?.getString("agentUid")
        }.getOrNull()
        if (!agencyUid.isNullOrBlank()) {
            val agencyUser = runCatching {
                db.collection("users").document(agencyUid).get().await()
                    .toObject(UserProfile::class.java, estimate)
            }.getOrNull()
            if (agencyUser != null) return agencyUser
        }
        // 5. Bounded global multi-field scan (username, displayName, phone, IDs)
        val snap = runCatching { db.collection("users").limit(250).get().await() }.getOrNull()
        return snap?.documents?.mapNotNull { it.toObject(UserProfile::class.java, estimate) }
            ?.firstOrNull { user ->
                CeoAdminEconomyEngine.matchUser(query, user) != null
            }
    }

    suspend fun loadUser360Summary(
        user: UserProfile,
        sellers: List<CoinSeller>,
        agencies: List<AgentProfile>,
        hosts: List<HostRecord>
    ): User360Summary {
        val uid = user.userId
        val freshUser = runCatching {
            db.collection("users").document(uid).get().await()
                .toObject(UserProfile::class.java, estimate)
        }.getOrNull() ?: user

        val seller = sellers.firstOrNull { it.sellerUid == uid } ?: runCatching {
            db.collection("coinSellers").document(uid).get().await()
                .toObject(CoinSeller::class.java, estimate)
        }.getOrNull()

        val agency = agencies.firstOrNull {
            it.agentUid == uid || it.agentUid == freshUser.hostAgencyUid
        } ?: freshUser.hostAgencyUid?.takeIf { it.isNotBlank() }?.let { agUid ->
            runCatching {
                db.collection("agents").document(agUid).get().await()
                    .toObject(AgentProfile::class.java, estimate)
            }.getOrNull()
        }

        val parentAgency = agency?.parentAgentUid?.takeIf { it.isNotBlank() }?.let { pUid ->
            agencies.firstOrNull { it.agentUid == pUid } ?: runCatching {
                db.collection("agents").document(pUid).get().await()
                    .toObject(AgentProfile::class.java, estimate)
            }.getOrNull()
        }

        val hostRec = hosts.firstOrNull { it.hostUid == uid } ?: runCatching {
            db.collection("hosts").document(uid).get().await()
                .toObject(HostRecord::class.java, estimate)
        }.getOrNull()

        val sentGifts = runCatching {
            db.collection("giftTransactions").whereEqualTo("senderUid", uid).limit(40).get().await()
                .documents.mapNotNull { it.toObject(GiftTransaction::class.java, estimate) }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }.getOrDefault(emptyList())

        val receivedGifts = runCatching {
            db.collection("giftTransactions").whereEqualTo("receiverUid", uid).limit(40).get().await()
                .documents.mapNotNull { it.toObject(GiftTransaction::class.java, estimate) }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }.getOrDefault(emptyList())

        val diamonds = runCatching {
            db.collection("diamondLedger").whereEqualTo("hostUid", uid).limit(50).get().await()
                .documents.mapNotNull { it.toObject(DiamondLedgerEntry::class.java, estimate) }
                .sortedByDescending { it.createdAtMillis }
        }.getOrDefault(emptyList())

        val recharges = runCatching {
            db.collection("coinRecharges").whereEqualTo("targetUid", uid).limit(40).get().await()
                .documents.mapNotNull { it.toObject(CoinRecharge::class.java, estimate) }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }.getOrDefault(emptyList())

        val withdrawals = runCatching {
            db.collection("withdrawalRequests").whereEqualTo("userId", uid).limit(40).get().await()
                .documents.mapNotNull { it.toObject(WithdrawalRequest::class.java, estimate) }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }.getOrDefault(emptyList())

        val sellerLedger = if (seller != null) {
            runCatching {
                db.collection("coinSellerInventoryLedger").whereEqualTo("sellerUid", uid).limit(40).get().await()
                    .documents.mapNotNull { it.toObject(CoinSellerInventoryTx::class.java, estimate) }
                    .sortedByDescending { it.createdAtMillis }
            }.getOrDefault(emptyList())
        } else emptyList()

        return User360Summary(
            user = freshUser,
            coinSeller = seller,
            agency = agency,
            parentAgency = parentAgency,
            hostRecord = hostRec,
            sentGifts = sentGifts,
            receivedGifts = receivedGifts,
            diamondLedger = diamonds,
            recharges = recharges,
            withdrawals = withdrawals,
            sellerInventoryHistory = sellerLedger
        )
    }

    suspend fun loadUserWalletHistory(targetUid: String): List<WalletTransaction> =
        runCatching {
            db.collection("users").document(targetUid).collection("walletTransactions")
                .orderBy("createdAt", Query.Direction.DESCENDING).limit(50).get().await()
                .documents.mapNotNull { it.toObject(WalletTransaction::class.java, estimate) }
        }.getOrDefault(emptyList())

    suspend fun updateUserByStaff(
        actorUid: String,
        actorName: String,
        actorRole: String,
        target: UserProfile,
        newDisplayName: String,
        newLalaId: String,
        newVipTier: Int,
        newSpecialBadge: String,
        newAccountStatus: String
    ): Result<Unit> = runCatching {
        val cleanId = newLalaId.trim()
        require(cleanId.length in 4..24) { "User ID must be 4–24 characters." }
        if (cleanId != target.lalaId) {
            val dupes = db.collection("users").whereEqualTo("lalaId", cleanId).limit(1).get().await()
            val duplicateExists = dupes.documents.any { it.id != target.userId }
            require(!duplicateExists) { "ID $cleanId is already assigned to another user." }
        }
        val updates = mapOf(
            "displayName" to newDisplayName.trim().ifBlank { target.displayName }.take(60),
            "lalaId" to cleanId,
            "vipTier" to newVipTier.coerceIn(0, 10),
            "specialBadge" to newSpecialBadge.trim().take(40),
            "accountStatus" to newAccountStatus,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("users").document(target.userId).update(updates).await()
        logAudit(
            actorUid = actorUid,
            actorName = actorName,
            actorRole = actorRole,
            actionType = "user_update",
            targetId = target.userId,
            summary = "Updated ${target.displayName}: ID=$cleanId, VIP=$newVipTier, Status=$newAccountStatus",
            affectedUserId = target.userId,
            previousValue = "name=${target.displayName}, id=${target.lalaId}, vip=${target.vipTier}, status=${target.accountStatus}",
            newValue = "name=${newDisplayName.trim().ifBlank { target.displayName }}, id=$cleanId, vip=${newVipTier.coerceIn(0, 10)}, status=$newAccountStatus"
        )
    }

    // --- COIN ADJUSTMENTS & OFFICIAL COIN SELLER RECHARGE ---

    suspend fun adjustUserCoins(
        actorUid: String,
        actorName: String,
        actorRole: String, // "ceo", "admin", "coin_seller"
        target: UserProfile,
        amountCoins: Long,
        direction: String, // "add" or "deduct"
        packageLabel: String,
        note: String,
        sellerRecord: CoinSeller? = null,
        idempotencyKey: String? = null
    ): Result<String> = runCatching {
        require(amountCoins > 0L) { "Amount must be greater than zero." }
        if (actorRole == "coin_seller") {
            require(direction == "add") { "Coin Sellers can only transfer/add coins to customers." }
            require(actorUid != target.userId) { "Coin Sellers cannot transfer coins to themselves." }
        }
        val receipt = "RC-${Random.nextInt(100000, 999999)}"
        val cleanKey = idempotencyKey?.trim()?.replace(Regex("[^a-zA-Z0-9_-]"), "")?.take(48)
        val rechargeId = if (!cleanKey.isNullOrBlank()) {
            "chg_$cleanKey"
        } else {
            "chg_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        }
        val txId = "wt_$rechargeId"
        val nowMs = System.currentTimeMillis()
        val targetRef = db.collection("users").document(target.userId)
        val sellerRef = if (actorRole == "coin_seller" && sellerRecord != null) {
            db.collection("coinSellers").document(sellerRecord.sellerUid)
        } else null
        val rechargeRef = db.collection("coinRecharges").document(rechargeId)
        val ledgerRef = targetRef.collection("walletTransactions").document(txId)
        val sellerLedgerRef = db.collection("coinSellerInventoryLedger").document(rechargeId)
        val economyLedgerRef = db.collection("coinEconomyLedger").document(rechargeId)

        // Atomic Firestore transaction: prevents stock overspend, balance race conditions, and duplicate ledger rows
        var prevUserCoinsAudit = target.coinsBalance
        var newUserCoinsAudit = target.coinsBalance
        var prevSellerStockAudit: Long? = null
        var newSellerStockAudit: Long? = null
        db.runTransaction { tx ->
            if (tx.get(rechargeRef).exists()) {
                throw IllegalStateException("Coin transaction $rechargeId was already processed.")
            }
            val targetSnap = tx.get(targetRef)
            val liveUserCoins = (targetSnap.getLong("coinsBalance") ?: 0L).coerceAtLeast(0L)
            prevUserCoinsAudit = liveUserCoins
            val computed = WalletEconomyCalculator.computeAdminCoinAdjustment(
                currentCoinsBalance = liveUserCoins,
                amountCoins = amountCoins,
                direction = direction
            ).getOrThrow()
            val newBalance = computed.newBalance
            newUserCoinsAudit = newBalance

            var commission = 0L
            if (sellerRef != null && sellerRecord != null) {
                val sellerSnap = tx.get(sellerRef)
                val liveSellerActive = sellerSnap.getBoolean("active") ?: false
                val liveStock = (sellerSnap.getLong("coinBalance") ?: 0L).coerceAtLeast(0L)
                prevSellerStockAudit = liveStock
                val liveDailyLimit = (sellerSnap.getLong("dailyLimit") ?: 0L).coerceAtLeast(0L)
                val liveMaxPerTx = (sellerSnap.getLong("maxPerTx") ?: 0L).coerceAtLeast(0L)
                val liveCommRate = (sellerSnap.getLong("commissionRate") ?: 0L).toInt().coerceIn(0, 40)
                val liveSold = (sellerSnap.getLong("totalCoinsSold") ?: 0L).coerceAtLeast(0L)
                val liveOrders = (sellerSnap.getLong("totalOrders") ?: 0L).toInt()
                val liveCommTotal = (sellerSnap.getLong("totalCommission") ?: 0L).coerceAtLeast(0L)
                val liveSellerCode = sellerSnap.getString("sellerCode") ?: sellerRecord.sellerCode
                val liveSellerName = sellerSnap.getString("displayName") ?: sellerRecord.displayName

                val transferPlan = CeoAdminEconomyEngine.computeSellerTransfer(
                    sellerUid = sellerRecord.sellerUid,
                    sellerActive = liveSellerActive,
                    sellerStock = liveStock,
                    sellerDailyLimit = liveDailyLimit,
                    sellerMaxPerTx = liveMaxPerTx,
                    sellerCommissionRate = liveCommRate,
                    recipientUid = target.userId,
                    recipientCoins = liveUserCoins,
                    amountCoins = amountCoins
                ).getOrThrow()
                commission = transferPlan.commissionCoins
                newSellerStockAudit = transferPlan.sellerNewStock

                tx.update(
                    sellerRef,
                    mapOf(
                        "coinBalance" to transferPlan.sellerNewStock,
                        "totalCoinsSold" to (liveSold + amountCoins),
                        "totalOrders" to (liveOrders + 1),
                        "totalCommission" to (liveCommTotal + commission),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    sellerLedgerRef,
                    mapOf(
                        "id" to rechargeId,
                        "sellerUid" to sellerRecord.sellerUid,
                        "sellerCode" to liveSellerCode.take(32),
                        "sellerName" to liveSellerName.take(60),
                        "actorUid" to actorUid,
                        "actorName" to actorName.ifBlank { liveSellerName }.take(60),
                        "direction" to "sale_transfer",
                        "amount" to amountCoins,
                        "amountCoins" to amountCoins,
                        "previousStock" to liveStock,
                        "newStock" to transferPlan.sellerNewStock,
                        "recipientUid" to target.userId,
                        "recipientName" to target.displayName.take(60),
                        "recipientLalaId" to target.lalaId.take(24),
                        "targetUserUid" to target.userId,
                        "targetUserName" to target.displayName.take(60),
                        "reason" to (note.trim().ifBlank { "Sold to ${target.displayName} (ID ${target.lalaId})" }).take(240),
                        "receiptRef" to receipt,
                        "createdAtMillis" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            tx.update(
                targetRef,
                mapOf("coinsBalance" to newBalance, "updatedAt" to FieldValue.serverTimestamp())
            )

            val rechargeMap = mapOf(
                "receiptNumber" to receipt,
                "actorUid" to actorUid,
                "actorName" to actorName.ifBlank { "Staff" }.take(60),
                "actorRole" to actorRole,
                "targetUid" to target.userId,
                "targetLalaId" to target.lalaId.ifBlank { "0000" },
                "targetName" to target.displayName.ifBlank { "User" }.take(60),
                "amountCoins" to amountCoins,
                "direction" to direction,
                "packageLabel" to packageLabel.ifBlank { "Custom Recharge" }.take(60),
                "commissionCoins" to commission,
                "note" to note.trim().take(200).ifBlank { null },
                "status" to "completed",
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            tx.set(rechargeRef, rechargeMap)

            val txType = if (actorRole == "coin_seller") "coin_recharge" else "admin_adjust"
            val txTitle = if (direction == "add") {
                "Coins Recharged ($packageLabel) • $receipt"
            } else {
                "Admin Coin Deduction • $receipt"
            }
            val txMap = mapOf(
                "userId" to target.userId,
                "type" to txType,
                "direction" to if (direction == "add") "gain" else "expense",
                "title" to txTitle.take(120),
                "accountType" to "Coins account",
                "targetId" to target.lalaId,
                "amount" to amountCoins,
                "balanceAfter" to newBalance,
                "status" to "completed",
                "createdAt" to FieldValue.serverTimestamp()
            )
            tx.set(ledgerRef, txMap)

            val ledgerType = when {
                actorRole == "coin_seller" -> "seller_transfer"
                direction == "add" -> "admin_credit"
                else -> "admin_deduct"
            }
            tx.set(
                economyLedgerRef,
                WalletEconomyCalculator.buildEconomyLedgerPayload(
                    txId = rechargeId,
                    senderUid = actorUid,
                    senderName = actorName.ifBlank { if (actorRole == "ceo") "CEO Admin" else "Staff" },
                    receiverUid = target.userId,
                    receiverName = target.displayName.ifBlank { "User" },
                    transactionType = ledgerType,
                    coinAmount = amountCoins,
                    previousBalance = liveUserCoins,
                    newBalance = newBalance,
                    currency = "COINS",
                    status = "completed",
                    note = "${packageLabel.ifBlank { "Coins" }} • $receipt ${note.trim()}".trim(),
                    createdAtMillis = nowMs,
                    serverTimestampValue = FieldValue.serverTimestamp()
                )
            )
        }.await()

        // Notify target user
        val notifId = "ntf_$rechargeId"
        runCatching {
            db.collection("users").document(target.userId).collection("notifications").document(notifId).set(
                mapOf(
                    "userId" to target.userId,
                    "category" to "system_message",
                    "title" to if (direction == "add") "Coin Recharge Received" else "Coin Balance Adjusted",
                    "body" to "${if (direction == "add") "+" else "-"}$amountCoins coins ($packageLabel). Receipt: $receipt.",
                    "verifiedOfficial" to true,
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        // Immutable Admin Audit Log (records exact previous/new financial values)
        val prevDesc = buildString {
            append("userCoins=$prevUserCoinsAudit")
            prevSellerStockAudit?.let { append(" | sellerStock=$it") }
        }
        val newDesc = buildString {
            append("userCoins=$newUserCoinsAudit")
            newSellerStockAudit?.let { append(" | sellerStock=$it") }
        }
        logAudit(
            actorUid = actorUid,
            actorName = actorName,
            actorRole = actorRole,
            actionType = if (actorRole == "coin_seller") "coin_seller_transfer" else "coin_$direction",
            targetId = target.userId,
            summary = "$direction $amountCoins coins for ${target.displayName} (ID ${target.lalaId}) • Receipt $receipt",
            affectedUserId = target.userId,
            targetResourceId = rechargeId,
            financialOperation = true,
            previousValue = prevDesc,
            newValue = newDesc,
            previousNumericValue = prevUserCoinsAudit,
            newNumericValue = newUserCoinsAudit,
            deltaAmount = if (direction == "add") amountCoins else -amountCoins,
            currency = "COINS",
            receiptRef = receipt
        )
        receipt
    }

    // --- COIN SELLER MANAGEMENT (ATOMIC ROLE + BADGE + INVENTORY SYNC) ---

    suspend fun appointOrUpdateCoinSeller(
        actorUid: String,
        actorName: String,
        actorRole: String,
        target: UserProfile,
        coinBalance: Long,
        dailyLimit: Long = 0L,
        maxPerTx: Long = 0L,
        commissionRate: Int,
        active: Boolean,
        customSellerCode: String? = null,
        badgeOverride: Boolean = false
    ): Result<String> = runCatching {
        require(coinBalance >= 0L) { "Coin stock cannot be negative." }
        require(dailyLimit >= 0L && maxPerTx >= 0L) { "Limits cannot be negative." }

        val sellerRef = db.collection("coinSellers").document(target.userId)
        val userRef = db.collection("users").document(target.userId)
        val pubRef = db.collection("publicProfiles").document(target.userId)
        val assignRef = db.collection("userBadgeAssignments").document(target.userId)

        var resolvedCode = ""
        db.runTransaction { tx ->
            val sellerSnap = tx.get(sellerRef)
            val userSnap = tx.get(userRef)
            val pubSnap = tx.get(pubRef)

            val existingCode = sellerSnap.getString("sellerCode").orEmpty()
            val candidateCode = customSellerCode?.trim()?.uppercase()?.takeIf { it.length >= 3 }
                ?: existingCode.ifBlank { "CS-${Random.nextInt(1000, 9999)}" }

            val liveRole = userSnap.getString("role") ?: target.role
            @Suppress("UNCHECKED_CAST")
            val liveBadges = (userSnap.get("assignedBadges") as? List<String>) ?: target.assignedBadges
            @Suppress("UNCHECKED_CAST")
            val liveFrames = (userSnap.get("assignedFrames") as? List<String>) ?: target.assignedFrames
            val liveCoinSellerBadge = userSnap.getBoolean("coinSellerBadge") ?: target.coinSellerBadge
            val liveOverride = if (badgeOverride) true else (userSnap.getBoolean("coinSellerBadgeOverride") ?: false)

            val plan = CeoAdminEconomyEngine.planCoinSellerAssignment(
                currentRole = liveRole,
                existingBadges = liveBadges,
                active = active,
                sellerCode = candidateCode,
                badgeOverride = liveOverride,
                existingCoinSellerBadge = liveCoinSellerBadge
            )
            resolvedCode = plan.sellerCode

            if (!sellerSnap.exists()) {
                tx.set(
                    sellerRef,
                    mapOf(
                        "sellerUid" to target.userId,
                        "sellerCode" to plan.sellerCode,
                        "displayName" to target.displayName.take(60),
                        "lalaId" to target.lalaId.ifBlank { "0000" },
                        "active" to active,
                        "coinBalance" to coinBalance,
                        "dailyLimit" to dailyLimit,
                        "maxPerTx" to maxPerTx,
                        "commissionRate" to commissionRate.coerceIn(0, 40),
                        "totalCoinsSold" to 0L,
                        "totalOrders" to 0,
                        "totalCommission" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                tx.update(
                    sellerRef,
                    mapOf(
                        "sellerCode" to plan.sellerCode,
                        "displayName" to target.displayName.take(60),
                        "lalaId" to target.lalaId.ifBlank { "0000" },
                        "active" to active,
                        "coinBalance" to coinBalance,
                        "dailyLimit" to dailyLimit,
                        "maxPerTx" to maxPerTx,
                        "commissionRate" to commissionRate.coerceIn(0, 40),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (userSnap.exists()) {
                tx.update(
                    userRef,
                    mapOf(
                        "role" to plan.nextRole,
                        "coinSellerActive" to plan.coinSellerActive,
                        "coinSellerCode" to plan.sellerCode,
                        "coinSellerBadge" to plan.coinSellerBadge,
                        "coinSellerBadgeOverride" to liveOverride,
                        "assignedBadges" to plan.assignedBadges,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (pubSnap.exists()) {
                tx.update(
                    pubRef,
                    mapOf(
                        "coinSellerActive" to plan.coinSellerActive,
                        "coinSellerCode" to plan.sellerCode,
                        "coinSellerBadge" to plan.coinSellerBadge,
                        "assignedBadges" to plan.assignedBadges,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            tx.set(
                assignRef,
                mapOf(
                    "userId" to target.userId,
                    "assignedBadges" to plan.assignedBadges,
                    "assignedFrames" to liveFrames,
                    "coinSellerBadge" to plan.coinSellerBadge,
                    "coinSellerBadgeOverride" to liveOverride,
                    "updatedByUid" to actorUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                com.google.firebase.firestore.SetOptions.merge()
            )
            null
        }.await()

        logAudit(
            actorUid = actorUid,
            actorName = actorName,
            actorRole = actorRole,
            actionType = "coin_seller_config",
            targetId = target.userId,
            summary = "Coin Seller ${target.displayName} ($resolvedCode): active=$active, stock=$coinBalance, limits=unlimited",
            affectedUserId = target.userId,
            targetResourceId = resolvedCode,
            financialOperation = true,
            previousValue = "role=${target.role}, sellerActive=${target.coinSellerActive}, code=${target.coinSellerCode ?: "none"}",
            newValue = "sellerActive=$active, code=$resolvedCode, stock=$coinBalance, dailyLimit=$dailyLimit, maxPerTx=$maxPerTx",
            newNumericValue = coinBalance,
            currency = "COINS"
        )
        resolvedCode
    }

    suspend fun removeCoinSellerRole(
        actorUid: String,
        actorName: String,
        actorRole: String,
        target: UserProfile,
        reason: String
    ): Result<Unit> = runCatching {
        val sellerRef = db.collection("coinSellers").document(target.userId)
        val userRef = db.collection("users").document(target.userId)
        val pubRef = db.collection("publicProfiles").document(target.userId)
        val assignRef = db.collection("userBadgeAssignments").document(target.userId)

        db.runTransaction { tx ->
            val sellerSnap = tx.get(sellerRef)
            val userSnap = tx.get(userRef)
            val pubSnap = tx.get(pubRef)

            val liveRole = userSnap.getString("role") ?: target.role
            @Suppress("UNCHECKED_CAST")
            val liveBadges = (userSnap.get("assignedBadges") as? List<String>) ?: target.assignedBadges
            @Suppress("UNCHECKED_CAST")
            val liveFrames = (userSnap.get("assignedFrames") as? List<String>) ?: target.assignedFrames
            val liveOverride = userSnap.getBoolean("coinSellerBadgeOverride") ?: false
            val liveBadge = userSnap.getBoolean("coinSellerBadge") ?: false

            val removal = CeoAdminEconomyEngine.planCoinSellerRemoval(
                currentRole = liveRole,
                existingBadges = liveBadges,
                badgeOverride = liveOverride,
                existingCoinSellerBadge = liveBadge
            )

            if (sellerSnap.exists()) {
                tx.update(
                    sellerRef,
                    mapOf(
                        "active" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (userSnap.exists()) {
                tx.update(
                    userRef,
                    mapOf(
                        "role" to removal.nextRole,
                        "coinSellerActive" to false,
                        "coinSellerBadge" to removal.coinSellerBadge,
                        "assignedBadges" to removal.assignedBadges,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (pubSnap.exists()) {
                tx.update(
                    pubRef,
                    mapOf(
                        "coinSellerActive" to false,
                        "coinSellerBadge" to removal.coinSellerBadge,
                        "assignedBadges" to removal.assignedBadges,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            tx.set(
                assignRef,
                mapOf(
                    "userId" to target.userId,
                    "assignedBadges" to removal.assignedBadges,
                    "assignedFrames" to liveFrames,
                    "coinSellerBadge" to removal.coinSellerBadge,
                    "updatedByUid" to actorUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                com.google.firebase.firestore.SetOptions.merge()
            )
            null
        }.await()

        logAudit(
            actorUid = actorUid,
            actorName = actorName,
            actorRole = actorRole,
            actionType = "coin_seller_remove",
            targetId = target.userId,
            summary = "Removed Coin Seller role from ${target.displayName} (ID ${target.lalaId}). Reason: ${reason.ifBlank { "CEO administrative removal" }}",
            affectedUserId = target.userId,
            previousValue = "role=${target.role}, coinSellerActive=${target.coinSellerActive}, coinSellerBadge=${target.coinSellerBadge}",
            newValue = "coinSellerActive=false, coinSellerBadge=false"
        )
    }

    suspend fun adjustCoinSellerInventory(
        actorUid: String,
        actorName: String,
        actorRole: String,
        seller: CoinSeller,
        amountCoins: Long,
        direction: String, // "add" or "deduct"
        reason: String,
        idempotencyKey: String? = null
    ): Result<Long> = runCatching {
        require(amountCoins > 0L) { "Amount must be greater than zero." }
        val cleanReason = reason.trim().ifBlank {
            if (direction == "deduct") "CEO stock deduction" else "CEO unlimited stock credit"
        }
        val ledgerId = if (!idempotencyKey.isNullOrBlank()) {
            "inv_${idempotencyKey.trim().replace(Regex("[^a-zA-Z0-9_-]"), "").take(48)}"
        } else {
            "inv_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        }
        val receipt = "INV-${Random.nextInt(100000, 999999)}"
        val nowMs = System.currentTimeMillis()
        val sellerRef = db.collection("coinSellers").document(seller.sellerUid)
        val ledgerRef = db.collection("coinSellerInventoryLedger").document(ledgerId)
        val economyLedgerRef = db.collection("coinEconomyLedger").document(ledgerId)

        var prevStockAudit = seller.coinBalance
        val nextStock = db.runTransaction { tx ->
            if (tx.get(ledgerRef).exists()) {
                throw IllegalStateException("Inventory transaction $ledgerId was already processed.")
            }
            val sellerSnap = tx.get(sellerRef)
            require(sellerSnap.exists()) { "Coin Seller record not found." }
            val currentStock = (sellerSnap.getLong("coinBalance") ?: 0L).coerceAtLeast(0L)
            prevStockAudit = currentStock
            val adj = CeoAdminEconomyEngine.computeInventoryAdjustment(
                currentStock = currentStock,
                amount = amountCoins,
                direction = direction,
                reason = cleanReason
            ).getOrThrow()

            tx.update(
                sellerRef,
                mapOf(
                    "coinBalance" to adj.newStock,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                ledgerRef,
                mapOf(
                    "id" to ledgerId,
                    "sellerUid" to seller.sellerUid,
                    "sellerCode" to seller.sellerCode.take(32),
                    "sellerName" to seller.displayName.take(60),
                    "actorUid" to actorUid,
                    "actorName" to actorName.ifBlank { "CEO" }.take(60),
                    "direction" to if (direction == "deduct") "deduct" else "add",
                    "amount" to amountCoins,
                    "amountCoins" to amountCoins,
                    "previousStock" to adj.previousStock,
                    "newStock" to adj.newStock,
                    "reason" to cleanReason.take(240),
                    "receiptRef" to receipt,
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.set(
                economyLedgerRef,
                WalletEconomyCalculator.buildEconomyLedgerPayload(
                    txId = ledgerId,
                    senderUid = actorUid,
                    senderName = actorName.ifBlank { "CEO Admin" },
                    receiverUid = seller.sellerUid,
                    receiverName = "${seller.displayName} (${seller.sellerCode})",
                    transactionType = if (direction == "deduct") "seller_stock_deduct" else "seller_stock_add",
                    coinAmount = amountCoins,
                    previousBalance = adj.previousStock,
                    newBalance = adj.newStock,
                    currency = "COINS",
                    status = "completed",
                    note = "$cleanReason • $receipt",
                    createdAtMillis = nowMs,
                    serverTimestampValue = FieldValue.serverTimestamp()
                )
            )
            adj.newStock
        }.await()

        logAudit(
            actorUid = actorUid,
            actorName = actorName,
            actorRole = actorRole,
            actionType = "seller_inventory_$direction",
            targetId = seller.sellerUid,
            summary = "${if (direction == "add") "+" else "-"}$amountCoins stock for ${seller.displayName} (${seller.sellerCode}) -> $nextStock • $cleanReason ($receipt)",
            affectedUserId = seller.sellerUid,
            targetResourceId = ledgerId,
            financialOperation = true,
            previousValue = "sellerStock=$prevStockAudit",
            newValue = "sellerStock=$nextStock",
            previousNumericValue = prevStockAudit,
            newNumericValue = nextStock,
            deltaAmount = if (direction == "add") amountCoins else -amountCoins,
            currency = "COINS",
            receiptRef = receipt
        )
        nextStock
    }

    // --- BADGE, FRAME & OFFICIAL IDENTITY MANAGEMENT ---

    suspend fun mutateUserBadgeOrFrame(
        actorUid: String,
        actorName: String,
        actorRole: String,
        target: UserProfile,
        isBadge: Boolean,
        action: String, // "assign", "remove", "replace"
        itemId: String,
        replaceWithId: String? = null,
        reason: String = ""
    ): Result<List<String>> = runCatching {
        val userRef = db.collection("users").document(target.userId)
        val pubRef = db.collection("publicProfiles").document(target.userId)
        val assignRef = db.collection("userBadgeAssignments").document(target.userId)

        val updatedList = db.runTransaction { tx ->
            val userSnap = tx.get(userRef)
            val pubSnap = tx.get(pubRef)
            require(userSnap.exists()) { "User record not found." }

            @Suppress("UNCHECKED_CAST")
            val curBadges = (userSnap.get("assignedBadges") as? List<String>) ?: target.assignedBadges
            @Suppress("UNCHECKED_CAST")
            val curFrames = (userSnap.get("assignedFrames") as? List<String>) ?: target.assignedFrames

            val nextList = CeoAdminEconomyEngine.mutateBadgesOrFrames(
                existing = if (isBadge) curBadges else curFrames,
                action = action,
                itemId = itemId,
                replaceWithId = replaceWithId
            ).getOrThrow()

            val nextBadges = if (isBadge) nextList else curBadges
            val nextFrames = if (isBadge) curFrames else nextList
            val hasCoinSellerBadge = nextBadges.contains("coin_seller")
            val hasBdBadge = nextBadges.contains("bd")
            val hasAgencyBadge = nextBadges.contains("agency") || nextBadges.contains("sub_agency")
            val topSpecialBadge = nextBadges.firstOrNull {
                it !in setOf("coin_seller", "bd", "agency", "sub_agency")
            } ?: ""
            val curEquippedFrame = userSnap.getString("equippedFrameId")
            val nextEquippedFrame = when {
                isBadge -> curEquippedFrame
                action == "assign" -> itemId.trim()
                action == "replace" -> replaceWithId?.trim()
                action == "remove" && curEquippedFrame == itemId.trim() -> nextFrames.firstOrNull()
                else -> curEquippedFrame
            }

            val userUpdates = mutableMapOf<String, Any?>(
                "assignedBadges" to nextBadges,
                "assignedFrames" to nextFrames,
                "coinSellerBadge" to hasCoinSellerBadge,
                "bdBadge" to hasBdBadge,
                "agencyBadge" to hasAgencyBadge,
                "specialBadge" to topSpecialBadge.take(40),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!isBadge) {
                userUpdates["equippedFrameId"] = nextEquippedFrame ?: ""
            }
            tx.update(userRef, userUpdates.filterValues { it != null })

            if (pubSnap.exists()) {
                val pubUpdates = mutableMapOf<String, Any?>(
                    "assignedBadges" to nextBadges,
                    "assignedFrames" to nextFrames,
                    "coinSellerBadge" to hasCoinSellerBadge,
                    "bdBadge" to hasBdBadge,
                    "agencyBadge" to hasAgencyBadge,
                    "specialBadge" to topSpecialBadge.take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!isBadge) {
                    pubUpdates["equippedFrameId"] = nextEquippedFrame ?: ""
                }
                tx.update(pubRef, pubUpdates.filterValues { it != null })
            }

            tx.set(
                assignRef,
                mapOf(
                    "userId" to target.userId,
                    "assignedBadges" to nextBadges,
                    "assignedFrames" to nextFrames,
                    "equippedFrameId" to (nextEquippedFrame ?: ""),
                    "coinSellerBadge" to hasCoinSellerBadge,
                    "bdBadge" to hasBdBadge,
                    "agencyBadge" to hasAgencyBadge,
                    "updatedByUid" to actorUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                com.google.firebase.firestore.SetOptions.merge()
            )
            nextList
        }.await()

        val kind = if (isBadge) "badge" else "frame"
        logAudit(
            actorUid = actorUid,
            actorName = actorName,
            actorRole = actorRole,
            actionType = "${kind}_$action",
            targetId = target.userId,
            summary = "[$kind:$action] $itemId${if (!replaceWithId.isNullOrBlank()) " -> $replaceWithId" else ""} for ${target.displayName} (ID ${target.lalaId}). ${reason.trim()}",
            affectedUserId = target.userId,
            previousValue = (if (isBadge) target.assignedBadges else target.assignedFrames).joinToString(",").ifBlank { "none" },
            newValue = updatedList.joinToString(",").ifBlank { "none" }
        )
        updatedList
    }

    suspend fun setCoinSellerBadgeOverride(
        actorUid: String,
        actorName: String,
        actorRole: String,
        target: UserProfile,
        overrideEnabled: Boolean,
        showBadge: Boolean
    ): Result<Unit> = runCatching {
        val userRef = db.collection("users").document(target.userId)
        val pubRef = db.collection("publicProfiles").document(target.userId)
        db.runTransaction { tx ->
            val userSnap = tx.get(userRef)
            val pubSnap = tx.get(pubRef)
            @Suppress("UNCHECKED_CAST")
            val curBadges = ((userSnap.get("assignedBadges") as? List<String>) ?: target.assignedBadges).toMutableList()
            val effectiveShow = if (overrideEnabled) showBadge else (userSnap.getBoolean("coinSellerActive") ?: false)
            if (effectiveShow && !curBadges.contains("coin_seller")) curBadges.add("coin_seller")
            if (!effectiveShow) curBadges.removeAll { it == "coin_seller" }

            tx.update(
                userRef,
                mapOf(
                    "coinSellerBadgeOverride" to overrideEnabled,
                    "coinSellerBadge" to effectiveShow,
                    "assignedBadges" to curBadges,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (pubSnap.exists()) {
                tx.update(
                    pubRef,
                    mapOf(
                        "coinSellerBadge" to effectiveShow,
                        "assignedBadges" to curBadges,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            null
        }.await()

        logAudit(
            actorUid, actorName, actorRole, "badge_override", target.userId,
            "Coin Seller badge override=$overrideEnabled (show=$showBadge) for ${target.displayName}"
        )
    }

    suspend fun upsertBadgeCatalogItem(
        actorUid: String,
        actorName: String,
        item: BadgeCatalogItem
    ): Result<Unit> = runCatching {
        val cleanId = item.id.trim().ifBlank { "bdg_${UUID.randomUUID().toString().replace("-", "").take(10)}" }
        db.collection("badgeCatalog").document(cleanId).set(
            mapOf(
                "id" to cleanId,
                "name" to item.name.trim().take(60),
                "category" to item.category.trim().ifBlank { "custom" }.take(32),
                "emoji" to item.emoji.trim().ifBlank { "🏅" }.take(16),
                "iconUrl" to item.iconUrl.trim().take(240000),
                "colorHex" to item.colorHex.trim().ifBlank { "#F5C451" }.take(16),
                "active" to item.active,
                "createdByUid" to actorUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        logAudit(actorUid, actorName, "ceo", "badge_catalog_save", cleanId, "Saved official badge '${item.name}' (${item.category})")
    }

    suspend fun upsertFrameCatalogItem(
        actorUid: String,
        actorName: String,
        item: FrameCatalogItem
    ): Result<Unit> = runCatching {
        val cleanId = item.id.trim().ifBlank { "frm_${UUID.randomUUID().toString().replace("-", "").take(10)}" }
        db.collection("frameCatalog").document(cleanId).set(
            mapOf(
                "id" to cleanId,
                "name" to item.name.trim().take(60),
                "rarity" to item.rarity.trim().ifBlank { "Gold" }.take(32),
                "emoji" to item.emoji.trim().ifBlank { "👑" }.take(16),
                "previewUrl" to item.previewUrl.trim().take(240000),
                "accentHex" to item.accentHex.trim().ifBlank { "#F5C451" }.take(16),
                "active" to item.active,
                "createdByUid" to actorUid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        logAudit(actorUid, actorName, "ceo", "frame_catalog_save", cleanId, "Saved official frame '${item.name}' (${item.rarity})")
    }

    // --- AGENCY MANAGEMENT ---

    suspend fun createOrUpdateAgency(
        actorUid: String,
        actorName: String,
        actorRole: String,
        owner: UserProfile,
        agencyName: String,
        country: String,
        agentLevel: String,
        commissionRate: Int,
        dailyTarget: Int,
        monthlyTarget: Int,
        bdManagerUid: String?,
        bdManagerName: String?,
        enabled: Boolean
    ): Result<Unit> = runCatching {
        val docRef = db.collection("agents").document(owner.userId)
        val existing = docRef.get().await().toObject(AgentProfile::class.java, estimate)
        val agencyIdCode = existing?.agencyIdCode?.ifBlank { null } ?: "AG-${Random.nextInt(10000, 99999)}"
        val inviteCode = existing?.inviteCode?.ifBlank { null } ?: "LL${Random.nextInt(100000, 999999)}"
        val status = if (enabled) "approved" else "suspended"

        if (existing == null) {
            val payload = mapOf(
                "agentUid" to owner.userId,
                "agencyName" to agencyName.trim().take(80),
                "country" to country.trim().ifBlank { "Global" }.take(40),
                "agentLevel" to agentLevel,
                "commissionRate" to commissionRate.coerceIn(0, 50),
                "inviteCode" to inviteCode,
                "status" to status,
                "hostCount" to 0,
                "subAgentCount" to 0,
                "earnedToday" to 0,
                "accumulatedEarnings" to 0,
                "agencyIdCode" to agencyIdCode,
                "ownerName" to owner.displayName.take(60),
                "ownerLalaId" to owner.lalaId.take(24),
                "bdManagerUid" to bdManagerUid?.ifBlank { null },
                "bdManagerName" to bdManagerName?.ifBlank { null },
                "dailyTargetPoints" to dailyTarget.coerceAtLeast(0),
                "monthlyTargetPoints" to monthlyTarget.coerceAtLeast(0),
                "enabled" to enabled,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
        } else {
            val updates = mapOf(
                "agencyName" to agencyName.trim().take(80),
                "country" to country.trim().ifBlank { existing.country }.take(40),
                "agentLevel" to agentLevel,
                "commissionRate" to commissionRate.coerceIn(0, 50),
                "status" to status,
                "bdManagerUid" to (bdManagerUid ?: existing.bdManagerUid ?: ""),
                "bdManagerName" to (bdManagerName ?: existing.bdManagerName ?: ""),
                "dailyTargetPoints" to dailyTarget.coerceAtLeast(0),
                "monthlyTargetPoints" to monthlyTarget.coerceAtLeast(0),
                "enabled" to enabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
        }

        if (owner.role != "ceo") {
            db.collection("users").document(owner.userId).update(
                mapOf(
                    "agentActive" to enabled,
                    "agencyName" to agencyName.trim().take(80),
                    "agencyCode" to inviteCode,
                    "agencyIdCode" to agencyIdCode,
                    "agentLevel" to agentLevel,
                    "role" to if (enabled) "agency_owner" else "user",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        runCatching {
            db.collection("publicProfiles").document(owner.userId).update(
                mapOf(
                    "agencyUid" to owner.userId,
                    "agencyName" to agencyName.trim().take(80),
                    "agencyCode" to inviteCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        logAudit(
            actorUid, actorName, actorRole, "agency_config", owner.userId,
            "Agency '$agencyName' ($agencyIdCode) owner=${owner.displayName}, rate=$commissionRate%, enabled=$enabled"
        )
    }

    suspend fun transferAgencyOwnership(
        actorUid: String,
        actorName: String,
        actorRole: String,
        agency: AgentProfile,
        newOwner: UserProfile
    ): Result<Unit> = runCatching {
        require(agency.agentUid != newOwner.userId) { "Target user already owns this agency." }
        // Create under new owner
        val newPayload = mapOf(
            "agentUid" to newOwner.userId,
            "agencyName" to agency.agencyName,
            "country" to agency.country,
            "agentLevel" to agency.agentLevel,
            "commissionRate" to agency.commissionRate,
            "inviteCode" to agency.inviteCode,
            "status" to agency.status,
            "hostCount" to agency.hostCount,
            "subAgentCount" to agency.subAgentCount,
            "earnedToday" to agency.earnedToday,
            "accumulatedEarnings" to agency.accumulatedEarnings,
            "agencyIdCode" to (agency.agencyIdCode ?: "AG-${Random.nextInt(10000, 99999)}"),
            "ownerName" to newOwner.displayName.take(60),
            "ownerLalaId" to newOwner.lalaId.take(24),
            "bdManagerUid" to agency.bdManagerUid,
            "bdManagerName" to agency.bdManagerName,
            "dailyTargetPoints" to agency.dailyTargetPoints,
            "monthlyTargetPoints" to agency.monthlyTargetPoints,
            "enabled" to agency.enabled,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        db.collection("agents").document(newOwner.userId).set(newPayload).await()
        db.collection("agents").document(agency.agentUid).delete().await()

        if (newOwner.role != "ceo") {
            db.collection("users").document(newOwner.userId).update(
                mapOf(
                    "agentActive" to true,
                    "agencyName" to agency.agencyName,
                    "agencyCode" to agency.inviteCode,
                    "agencyIdCode" to (agency.agencyIdCode ?: ""),
                    "agentLevel" to agency.agentLevel,
                    "role" to "agency_owner",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        runCatching {
            db.collection("publicProfiles").document(newOwner.userId).update(
                mapOf(
                    "agencyUid" to newOwner.userId,
                    "agencyName" to agency.agencyName,
                    "agencyCode" to agency.inviteCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        // Clear previous owner's agency flags (preserve CEO role if applicable)
        runCatching {
            val oldSnap = db.collection("users").document(agency.agentUid).get().await()
            val oldRole = oldSnap.getString("role") ?: "user"
            val clearMap = mutableMapOf<String, Any>(
                "agentActive" to false,
                "agencyName" to "",
                "agencyCode" to "",
                "agencyIdCode" to "",
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (oldRole != "ceo") clearMap["role"] = "user"
            db.collection("users").document(agency.agentUid).update(clearMap).await()
            db.collection("publicProfiles").document(agency.agentUid).update(
                mapOf(
                    "agencyUid" to "",
                    "agencyName" to "",
                    "agencyCode" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        // Re-point hosts, user profiles, and publicProfiles from old agencyUid to newOwner.userId
        val hosts = db.collection("hosts").whereEqualTo("agencyUid", agency.agentUid).get().await()
        for (doc in hosts.documents) {
            doc.reference.update(
                mapOf("agencyUid" to newOwner.userId, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            val hostUid = doc.getString("hostUid") ?: doc.id
            runCatching {
                db.collection("users").document(hostUid).update(
                    mapOf(
                        "hostAgencyUid" to newOwner.userId,
                        "agencyName" to agency.agencyName,
                        "agencyCode" to agency.inviteCode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            runCatching {
                db.collection("publicProfiles").document(hostUid).update(
                    mapOf(
                        "agencyUid" to newOwner.userId,
                        "agencyName" to agency.agencyName,
                        "agencyCode" to agency.inviteCode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }

        logAudit(
            actorUid, actorName, actorRole, "agency_transfer", newOwner.userId,
            "Transferred agency '${agency.agencyName}' from ${agency.ownerName ?: agency.agentUid} to ${newOwner.displayName}"
        )
    }

    // --- HOST MANAGEMENT ---

    suspend fun upsertHost(
        actorUid: String,
        actorName: String,
        actorRole: String,
        target: UserProfile,
        agency: AgentProfile?,
        verified: Boolean,
        status: String,
        commissionRate: Int,
        monthlySalaryCoins: Int
    ): Result<Unit> = runCatching {
        val docRef = db.collection("hosts").document(target.userId)
        val existing = docRef.get().await().toObject(HostRecord::class.java, estimate)
        if (existing == null) {
            val payload = mapOf(
                "hostUid" to target.userId,
                "hostName" to target.displayName.take(60),
                "hostLalaId" to target.lalaId.ifBlank { "0000" },
                "agencyUid" to agency?.agentUid,
                "agencyName" to agency?.agencyName,
                "verified" to verified,
                "status" to status,
                "commissionRate" to commissionRate.coerceIn(0, 80),
                "monthlySalaryCoins" to monthlySalaryCoins.coerceAtLeast(0),
                "workingHours" to 0,
                "liveSessions" to 0,
                "totalPointsEarned" to target.pointsBalance,
                "bonusEarned" to 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
        } else {
            docRef.update(
                mapOf(
                    "agencyUid" to (agency?.agentUid ?: ""),
                    "agencyName" to (agency?.agencyName ?: "Independent"),
                    "verified" to verified,
                    "status" to status,
                    "commissionRate" to commissionRate.coerceIn(0, 80),
                    "monthlySalaryCoins" to monthlySalaryCoins.coerceAtLeast(0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        if (target.role != "ceo") {
            db.collection("users").document(target.userId).update(
                mapOf(
                    "hostVerified" to verified,
                    "hostAgencyUid" to (agency?.agentUid ?: ""),
                    "agencyName" to (agency?.agencyName ?: ""),
                    "role" to if (status == "active") "host" else target.role,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        logAudit(
            actorUid, actorName, actorRole, "host_upsert", target.userId,
            "Host ${target.displayName}: status=$status, verified=$verified, agency=${agency?.agencyName ?: "None"}, salary=$monthlySalaryCoins"
        )
    }

    // --- LIVE ROOM MANAGEMENT & BOOST ---

    suspend fun updateLiveRoomModeration(
        actorUid: String,
        actorName: String,
        actorRole: String,
        room: LiveRoom,
        newStatus: String,
        bannerText: String,
        moderationLocked: Boolean
    ): Result<Unit> = runCatching {
        db.collection("liveRooms").document(room.id).update(
            mapOf(
                "status" to newStatus,
                "bannerText" to bannerText.trim().take(120),
                "moderationLocked" to moderationLocked,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        logAudit(
            actorUid, actorName, actorRole, "room_moderation", room.id,
            "Room '${room.title}' -> status=$newStatus, locked=$moderationLocked"
        )
    }

    suspend fun updateLiveRoomBoost(
        actorUid: String,
        actorName: String,
        actorRole: String,
        room: LiveRoom,
        boosted: Boolean,
        featured: Boolean,
        boostMultiplier: Int,
        bannerText: String
    ): Result<Unit> = runCatching {
        db.collection("liveRooms").document(room.id).update(
            mapOf(
                "boosted" to boosted,
                "featured" to featured,
                "boostMultiplier" to boostMultiplier.coerceIn(1, 20),
                "bannerText" to bannerText.trim().take(120),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        logAudit(
            actorUid, actorName, actorRole, "room_boost", room.id,
            "Boosted room '${room.title}': boosted=$boosted, featured=$featured, x$boostMultiplier"
        )
    }

    // --- PROMO BANNERS (GLOBAL REAL-TIME DELIVERY + 20-SHARD ANALYTICS) ---

    private val bannerClickThrottle = com.example.core.ClientRateThrottle(minIntervalMs = 3_000L)
    private val bannerImpressionThrottle = com.example.core.ClientRateThrottle(minIntervalMs = 60_000L)

    suspend fun createPromoBanner(
        actorUid: String,
        actorName: String,
        actorRole: String,
        title: String,
        subtitle: String,
        placement: String,
        actionTarget: String,
        startDate: String,
        endDate: String,
        mediaType: String = "image",
        mediaUrl: String? = null,
        autoPlay: Boolean = true,
        promoCategory: String = "banner",
        description: String = "",
        placements: List<String> = emptyList(),
        priority: Int = 50,
        published: Boolean = true,
        targetAudience: String = "all",
        thumbnailUrl: String? = null
    ): Result<Unit> = runCatching {
        val id = "bnr_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        val startMs = com.example.data.banner.BannerDeliveryEngine.parseScheduleDateMillis(startDate, endOfDay = false) ?: 0L
        val endMs = com.example.data.banner.BannerDeliveryEngine.parseScheduleDateMillis(endDate, endOfDay = true) ?: 0L
        val normalizedPlacements = placements.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(6)
        val effectivePrimary = placement.trim().ifEmpty { normalizedPlacements.firstOrNull() ?: "all" }
        val payload = mutableMapOf<String, Any?>(
            "title" to title.trim().ifBlank { "Official Banner" }.take(80),
            "subtitle" to subtitle.trim().take(160),
            "description" to description.trim().take(320),
            "placement" to effectivePrimary,
            "placements" to normalizedPlacements,
            "actionTarget" to actionTarget.trim().ifBlank { "ranking" }.take(160),
            "startDate" to startDate.trim().take(24),
            "endDate" to endDate.trim().take(24),
            "startAtMillis" to startMs,
            "endAtMillis" to endMs,
            "active" to true,
            "published" to published,
            "priority" to priority.coerceIn(0, 1000),
            "targetAudience" to targetAudience.trim().ifEmpty { "all" }.take(24),
            "impressions" to 0,
            "clicks" to 0,
            "createdByUid" to actorUid,
            "mediaType" to if (mediaType == "video") "video" else "image",
            "mediaUrl" to mediaUrl?.trim()?.ifBlank { null }?.take(248000),
            "thumbnailUrl" to thumbnailUrl?.trim()?.ifBlank { null }?.take(248000),
            "autoPlay" to autoPlay,
            "promoCategory" to promoCategory,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        db.collection("promoBanners").document(id).set(payload).await()
        logAudit(
            actorUid, actorName, actorRole, "banner_create", id,
            "Created $mediaType banner '$title' (placement=$effectivePrimary, priority=$priority, published=$published, audience=$targetAudience)"
        )
    }

    suspend fun updatePromoBanner(
        actorUid: String,
        actorName: String,
        actorRole: String,
        banner: PromoBanner,
        title: String,
        subtitle: String,
        description: String,
        placement: String,
        placements: List<String>,
        actionTarget: String,
        startDate: String,
        endDate: String,
        mediaType: String,
        mediaUrl: String?,
        thumbnailUrl: String?,
        autoPlay: Boolean,
        priority: Int,
        published: Boolean,
        active: Boolean,
        targetAudience: String
    ): Result<Unit> = runCatching {
        val startMs = com.example.data.banner.BannerDeliveryEngine.parseScheduleDateMillis(startDate, endOfDay = false) ?: 0L
        val endMs = com.example.data.banner.BannerDeliveryEngine.parseScheduleDateMillis(endDate, endOfDay = true) ?: 0L
        val normalizedPlacements = placements.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(6)
        val effectivePrimary = placement.trim().ifEmpty { normalizedPlacements.firstOrNull() ?: "all" }
        val updates = mutableMapOf<String, Any>(
            "title" to title.trim().ifBlank { "Official Banner" }.take(80),
            "subtitle" to subtitle.trim().take(160),
            "description" to description.trim().take(320),
            "placement" to effectivePrimary,
            "placements" to normalizedPlacements,
            "actionTarget" to actionTarget.trim().ifBlank { "ranking" }.take(160),
            "startDate" to startDate.trim().take(24),
            "endDate" to endDate.trim().take(24),
            "startAtMillis" to startMs,
            "endAtMillis" to endMs,
            "active" to active,
            "published" to published,
            "priority" to priority.coerceIn(0, 1000),
            "targetAudience" to targetAudience.trim().ifEmpty { "all" }.take(24),
            "mediaType" to if (mediaType == "video") "video" else "image",
            "autoPlay" to autoPlay,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        mediaUrl?.trim()?.ifBlank { null }?.take(248000)?.let { updates["mediaUrl"] = it }
        thumbnailUrl?.trim()?.ifBlank { null }?.take(248000)?.let { updates["thumbnailUrl"] = it }
        db.collection("promoBanners").document(banner.id).update(updates).await()
        logAudit(
            actorUid, actorName, actorRole, "banner_update", banner.id,
            "Updated banner '${title.trim()}' (placement=$effectivePrimary, priority=$priority, published=$published, active=$active)"
        )
    }

    suspend fun toggleBannerActive(
        actorUid: String,
        actorName: String,
        actorRole: String,
        banner: PromoBanner,
        active: Boolean
    ): Result<Unit> = runCatching {
        db.collection("promoBanners").document(banner.id).update(
            mapOf("active" to active, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        logAudit(actorUid, actorName, actorRole, "banner_toggle", banner.id, "Banner '${banner.title}' active=$active")
    }

    suspend fun setBannerPublished(
        actorUid: String,
        actorName: String,
        actorRole: String,
        banner: PromoBanner,
        published: Boolean
    ): Result<Unit> = runCatching {
        db.collection("promoBanners").document(banner.id).update(
            mapOf("published" to published, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        logAudit(actorUid, actorName, actorRole, "banner_publish", banner.id, "Banner '${banner.title}' published=$published")
    }

    suspend fun updateBannerPriority(
        actorUid: String,
        actorName: String,
        actorRole: String,
        banner: PromoBanner,
        newPriority: Int
    ): Result<Unit> = runCatching {
        val clamped = newPriority.coerceIn(0, 1000)
        db.collection("promoBanners").document(banner.id).update(
            mapOf("priority" to clamped, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        logAudit(actorUid, actorName, actorRole, "banner_priority", banner.id, "Banner '${banner.title}' priority=$clamped")
    }

    suspend fun deletePromoBanner(
        actorUid: String,
        actorName: String,
        actorRole: String,
        banner: PromoBanner
    ): Result<Unit> = runCatching {
        db.collection("promoBanners").document(banner.id).delete().await()
        logAudit(actorUid, actorName, actorRole, "banner_delete", banner.id, "Deleted banner '${banner.title}'")
    }

    /**
     * 10M-user scalable sharded banner click tracking:
     * Spreads writes across 20 distributed subcollection shards (`analyticsShards/shard_0..19`)
     * with per-session throttling so concurrent clicks never contend on the parent banner doc.
     */
    suspend fun trackBannerClick(banner: PromoBanner, userUid: String = "") {
        if (banner.id.isBlank()) return
        if (!bannerClickThrottle.tryAcquire("click_${banner.id}")) return
        runCatching {
            val shardId = com.example.data.banner.BannerDeliveryEngine.selectAnalyticsShardId(banner.id, userUid)
            db.collection("promoBanners").document(banner.id)
                .collection("analyticsShards").document(shardId)
                .set(
                    mapOf(
                        "clicks" to FieldValue.increment(1),
                        "impressions" to FieldValue.increment(1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                ).await()
        }
    }

    suspend fun trackBannerImpression(banner: PromoBanner, userUid: String = "") {
        if (banner.id.isBlank()) return
        if (!bannerImpressionThrottle.tryAcquire("imp_${banner.id}")) return
        runCatching {
            val shardId = com.example.data.banner.BannerDeliveryEngine.selectAnalyticsShardId(banner.id, userUid)
            db.collection("promoBanners").document(banner.id)
                .collection("analyticsShards").document(shardId)
                .set(
                    mapOf(
                        "impressions" to FieldValue.increment(1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                ).await()
        }
    }

    // --- ADMIN & 14-TOGGLE PERMISSION MANAGEMENT ---

    suspend fun saveStaffRole(
        actorUid: String,
        actorName: String,
        actorRole: String,
        target: UserProfile,
        roleType: StaffRoleType,
        active: Boolean,
        coinAdjustLimit: Long,
        enabledPerms: Set<AdminPermission>
    ): Result<Unit> = runCatching {
        val docRef = db.collection("staffRoles").document(target.userId)
        val exists = docRef.get().await().exists()
        val permMap = AdminPermission.entries.associate { p -> p.firestoreKey to (p in enabledPerms) }
        val base = mutableMapOf<String, Any>(
            "userId" to target.userId,
            "displayName" to target.displayName.take(60),
            "role" to roleType.code,
            "active" to active,
            "coinAdjustLimit" to coinAdjustLimit.coerceAtLeast(0L),
            "assignedByUid" to actorUid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        target.email?.let { base["email"] = it.take(120) }
        target.lalaId.takeIf { it.isNotBlank() }?.let { base["lalaId"] = it.take(24) }
        base.putAll(permMap)
        if (!exists) {
            base["createdAt"] = FieldValue.serverTimestamp()
            docRef.set(base).await()
        } else {
            docRef.update(base).await()
        }

        if (target.role != "ceo" && roleType != StaffRoleType.CEO) {
            runCatching {
                db.collection("users").document(target.userId).update(
                    mapOf("role" to if (active) roleType.code else "user", "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
        }

        logAudit(
            actorUid, actorName, actorRole, "staff_permissions", target.userId,
            "Role ${roleType.displayName} for ${target.displayName}: active=$active, ${enabledPerms.size}/14 perms"
        )
    }

    // --- REWARDS, SALARIES & WITHDRAWALS ---

    suspend fun createRewardPayout(
        actorUid: String,
        actorName: String,
        actorRole: String,
        recipient: UserProfile,
        recipientRole: String,
        cycle: String,
        title: String,
        amountCoins: Int
    ): Result<Unit> = runCatching {
        val id = "rwd_${UUID.randomUUID().toString().replace("-", "").take(10)}"
        db.collection("rewardsPayouts").document(id).set(
            mapOf(
                "recipientUid" to recipient.userId,
                "recipientName" to recipient.displayName.take(60),
                "recipientLalaId" to recipient.lalaId.take(24),
                "recipientRole" to recipientRole,
                "cycle" to cycle,
                "title" to title.trim().take(100),
                "amountCoins" to amountCoins.coerceAtLeast(1),
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        logAudit(
            actorUid = actorUid,
            actorName = actorName,
            actorRole = actorRole,
            actionType = "reward_create",
            targetId = recipient.userId,
            summary = "Created $cycle reward '$title' ($amountCoins coins) for ${recipient.displayName}",
            affectedUserId = recipient.userId,
            targetResourceId = id,
            financialOperation = true,
            previousValue = "reward=none",
            newValue = "reward=$id | status=pending | amount=${amountCoins.coerceAtLeast(1)} coins",
            previousNumericValue = 0L,
            newNumericValue = amountCoins.coerceAtLeast(1).toLong(),
            deltaAmount = amountCoins.coerceAtLeast(1).toLong(),
            currency = "COINS"
        )
    }

    suspend fun updateRewardStatus(
        actorUid: String,
        actorName: String,
        actorRole: String,
        reward: RewardPayout,
        newStatus: String
    ): Result<Unit> = runCatching {
        val rewardRef = db.collection("rewardsPayouts").document(reward.id)
        val userRef = db.collection("users").document(reward.recipientUid)
        val receipt = if (newStatus == "paid") "PAY-${Random.nextInt(100000, 999999)}" else reward.receiptRef
        val ledgerRef = userRef.collection("walletTransactions").document("rwd_${reward.id}")

        var prevStatusAudit = reward.status
        var prevCoinsAudit: Long? = null
        var newCoinsAudit: Long? = null
        // Atomic transaction prevents double-paying the same reward payout
        db.runTransaction { tx ->
            val rSnap = tx.get(rewardRef)
            val currentStatus = rSnap.getString("status") ?: "pending"
            prevStatusAudit = currentStatus
            require(currentStatus != "paid") { "This reward payout has already been paid." }

            val updates = mutableMapOf<String, Any>(
                "status" to newStatus,
                "approvedByUid" to actorUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (receipt != null) updates["receiptRef"] = receipt

            if (newStatus == "paid") {
                val uSnap = tx.get(userRef)
                val liveCoins = (uSnap.getLong("coinsBalance") ?: 0L).coerceAtLeast(0L)
                val newBal = liveCoins + reward.amountCoins.toLong()
                prevCoinsAudit = liveCoins
                newCoinsAudit = newBal
                tx.update(
                    userRef,
                    mapOf("coinsBalance" to newBal, "updatedAt" to FieldValue.serverTimestamp())
                )
                tx.set(
                    ledgerRef,
                    mapOf(
                        "userId" to reward.recipientUid,
                        "type" to "salary_payout",
                        "direction" to "gain",
                        "title" to "${reward.title} • ${receipt ?: "PAID"}".take(120),
                        "accountType" to "Coins account",
                        "targetId" to reward.recipientLalaId,
                        "amount" to reward.amountCoins,
                        "balanceAfter" to newBal,
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            tx.update(rewardRef, updates)
        }.await()

        logAudit(
            actorUid = actorUid,
            actorName = actorName,
            actorRole = actorRole,
            actionType = "reward_$newStatus",
            targetId = reward.id,
            summary = "Reward '${reward.title}' (${reward.amountCoins} coins) -> $newStatus",
            affectedUserId = reward.recipientUid,
            targetResourceId = reward.id,
            financialOperation = true,
            previousValue = "status=$prevStatusAudit" + (prevCoinsAudit?.let { " | coins=$it" } ?: ""),
            newValue = "status=$newStatus" + (newCoinsAudit?.let { " | coins=$it" } ?: ""),
            previousNumericValue = prevCoinsAudit,
            newNumericValue = newCoinsAudit,
            deltaAmount = if (newStatus == "paid") reward.amountCoins.toLong() else 0L,
            currency = "COINS",
            receiptRef = receipt
        )
    }

    suspend fun updateWithdrawalStatus(
        actorUid: String,
        actorName: String,
        actorRole: String,
        request: WithdrawalRequest,
        newStatus: String
    ): Result<Unit> = runCatching {
        val reqRef = db.collection("withdrawalRequests").document(request.id)
        val userRef = db.collection("users").document(request.userId)
        val refundLedgerRef = userRef.collection("walletTransactions").document("wdr_${request.id}")
        val economyTxId = "wdst_${request.id}_$newStatus".take(96)
        val economyLedgerRef = db.collection("coinEconomyLedger").document(economyTxId)

        var prevWdStatus = request.status
        var prevAvailWd = 0L
        var nextAvailWd = 0L
        var prevPendingWd = 0L
        var nextPendingWd = 0L
        // Atomic transaction: prevents modifying finalized requests, updates pendingWithdrawalDiamonds,
        // refunds withdrawalDiamonds + rewardPointsBalance exactly once on rejection, and logs immutable economy ledger
        db.runTransaction { tx ->
            val reqSnap = tx.get(reqRef)
            val currentStatus = reqSnap.getString("status") ?: "pending"
            prevWdStatus = currentStatus
            require(currentStatus != "paid" && currentStatus != "rejected") {
                "Withdrawal request is already finalized ($currentStatus)."
            }

            val uSnap = tx.get(userRef)
            val livePoints = (uSnap.getLong("pointsBalance") ?: 0L).coerceAtLeast(0L)
            val liveReward = (uSnap.getLong("rewardPointsBalance") ?: 0L).coerceAtLeast(0L)
            val liveWd = (uSnap.getLong("withdrawalDiamonds") ?: liveReward).coerceAtLeast(0L)
            val livePending = (uSnap.getLong("pendingWithdrawalDiamonds") ?: 0L).coerceAtLeast(0L)
            prevAvailWd = liveWd
            prevPendingWd = livePending
            nextAvailWd = liveWd
            nextPendingWd = livePending

            if (newStatus == "rejected" || newStatus == "paid") {
                val nextPending = (livePending - request.amountPoints).coerceAtLeast(0L)
                nextPendingWd = nextPending

                if (newStatus == "rejected") {
                    val refundedWd = liveWd + request.amountPoints
                    val refundedReward = liveReward + request.amountPoints
                    nextAvailWd = refundedWd
                    tx.update(
                        userRef,
                        mapOf(
                            "withdrawalDiamonds" to refundedWd,
                            "rewardPointsBalance" to refundedReward,
                            "pendingWithdrawalDiamonds" to nextPending,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        refundLedgerRef,
                        mapOf(
                            "userId" to request.userId,
                            "type" to "withdrawal",
                            "direction" to "gain",
                            "title" to "Withdrawal Diamonds Refunded (${request.payoutMethod})".take(120),
                            "accountType" to "Points",
                            "targetId" to request.id.take(64),
                            "amount" to request.amountPoints,
                            "balanceAfter" to (livePoints + refundedWd),
                            "status" to "completed",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    nextAvailWd = liveWd
                    tx.update(
                        userRef,
                        mapOf(
                            "pendingWithdrawalDiamonds" to nextPending,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            tx.update(
                reqRef,
                mapOf(
                    "status" to newStatus,
                    "approvedByUid" to actorUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val ledgerType = when (newStatus) {
                "approved" -> "withdrawal_approved"
                "paid" -> "withdrawal_paid"
                "rejected" -> "withdrawal_rejected_refund"
                else -> "withdrawal_approved"
            }
            val nowMs = System.currentTimeMillis()
            tx.set(
                economyLedgerRef,
                WalletEconomyCalculator.buildEconomyLedgerPayload(
                    txId = economyTxId,
                    senderUid = actorUid,
                    senderName = actorName,
                    receiverUid = request.userId,
                    receiverName = request.userName,
                    transactionType = ledgerType,
                    diamondAmount = request.amountPoints,
                    previousBalance = prevAvailWd,
                    newBalance = nextAvailWd,
                    currency = "DIAMONDS",
                    status = if (newStatus == "rejected") "refunded" else newStatus,
                    note = "Withdrawal ${request.id} (${request.payoutMethod}) -> $newStatus",
                    createdAtMillis = nowMs,
                    serverTimestampValue = FieldValue.serverTimestamp()
                )
            )
        }.await()

        logAudit(
            actorUid = actorUid,
            actorName = actorName,
            actorRole = actorRole,
            actionType = "withdrawal_$newStatus",
            targetId = request.id,
            summary = "Withdrawal ${request.amountPoints} diamonds for ${request.userName} -> $newStatus",
            affectedUserId = request.userId,
            targetResourceId = request.id,
            financialOperation = true,
            previousValue = "status=$prevWdStatus | availDiamonds=$prevAvailWd | pending=$prevPendingWd",
            newValue = "status=$newStatus | availDiamonds=$nextAvailWd | pending=$nextPendingWd",
            previousNumericValue = prevAvailWd,
            newNumericValue = nextAvailWd,
            deltaAmount = if (newStatus == "rejected") request.amountPoints else -request.amountPoints,
            currency = "DIAMONDS",
            receiptRef = request.id
        )
    }

    // --- CEO-ONLY APPLICATION SETTINGS ---

    suspend fun saveAppSettings(
        actorUid: String,
        actorName: String,
        settings: AppSettings
    ): Result<Unit> = runCatching {
        db.collection("appSettings").document("global").set(
            mapOf(
                "appName" to settings.appName.trim().ifBlank { "Lala Live" }.take(40),
                "announcementText" to settings.announcementText.trim().take(240),
                "maintenanceMode" to settings.maintenanceMode,
                "registrationOpen" to settings.registrationOpen,
                "twoFactorEnforced" to settings.twoFactorEnforced,
                "minWithdrawalPoints" to settings.minWithdrawalPoints.coerceAtLeast(1000),
                "defaultAgencyCommission" to settings.defaultAgencyCommission.coerceIn(0, 50),
                "defaultHostCommission" to settings.defaultHostCommission.coerceIn(0, 80),
                "receiverRewardPercent" to settings.receiverRewardPercent.coerceIn(1, 99),
                "platformSharePercent" to settings.platformSharePercent.coerceIn(1, 99),
                "pointToCoinRate" to settings.pointToCoinRate.coerceIn(1, 1000),
                "separateRewardWallet" to settings.separateRewardWallet,
                "allowMultiAgency" to settings.allowMultiAgency,
                "callsEnabled" to settings.callsEnabled,
                "partyRoomsEnabled" to settings.partyRoomsEnabled,
                "coinPackagesSummary" to settings.coinPackagesSummary.take(240),
                "vipConfigSummary" to settings.vipConfigSummary.take(240),
                "supportHours" to settings.supportHours.take(60),
                "termsVersion" to settings.termsVersion.take(32),
                "updatedByUid" to actorUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        logAudit(
            actorUid, actorName, "ceo", "app_settings_update", "global",
            "Updated global app settings: split=${settings.receiverRewardPercent}/${settings.platformSharePercent}, agency=${settings.defaultAgencyCommission}%, calls=${settings.callsEnabled}"
        )
    }
}

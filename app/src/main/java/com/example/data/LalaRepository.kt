package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.level.StreamingLevelEngine
import com.example.data.level.StreamingSessionXpEvaluation
import com.example.data.live.LiveRoomLifecycleEngine
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.math.abs

class LalaRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in")

    fun isCurrentUserCeo(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email.equals(CEO_ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
    }

    private suspend fun <T> safeCall(
        operation: OperationType,
        path: String,
        block: suspend () -> T
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            val fsCause = generateSequence<Throwable>(e) { it.cause }
                .firstOrNull { it is FirebaseFirestoreException }
            if (fsCause != null) {
                handleFirestoreError(fsCause, operation, path)
                Result.failure(fsCause)
            } else {
                throw e
            }
        } catch (e: Exception) {
            handleFirestoreError(e, operation, path)
            Result.failure(e)
        }
    }

    // --- 1. USER PROFILE & BOOTSTRAP ---
    @Volatile
    var newlyCreatedProfileUid: String? = null
        private set

    suspend fun ensureUserProfile(policyVersion: String = CURRENT_POLICY_VERSION): Result<UserProfile> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val path = "users/$uid"
        return safeCall(OperationType.WRITE, path) {
            val docRef = db.collection("users").document(uid)
            val numericHash = abs(uid.hashCode()).toString().padStart(7, '5').take(7)
            val lalaId = numericHash
            val isCeo = isCurrentUserCeo()
            val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: "Creator ${numericHash.take(4)}").take(60)

            // Enforce live CEO Admin Panel registrationOpen gate for brand-new non-CEO sign-ups
            if (!isCeo) {
                val preSnap = runCatching { docRef.get().await() }.getOrNull()
                if (preSnap == null || !preSnap.exists()) {
                    val settingsSnap = runCatching {
                        db.collection("appSettings").document("global").get().await()
                    }.getOrNull()
                    if (settingsSnap != null && settingsSnap.exists() && settingsSnap.getBoolean("registrationOpen") == false) {
                        throw IllegalStateException("New account registration is currently paused by LALA LIVE administration.")
                    }
                }
            }

            var createdNewProfile = false
            val ensured = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    val existing = snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (existing != null) {
                        val isRestricted = existing.accountStatus.equals("banned", ignoreCase = true) ||
                            existing.accountStatus.equals("suspended", ignoreCase = true)
                        if (!isRestricted && existing.policyVersion != policyVersion) {
                            tx.update(
                                docRef,
                                mapOf(
                                    "policyVersion" to policyVersion,
                                    "policyAcceptedAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        return@runTransaction existing
                    }
                }

                createdNewProfile = true
                val profileMap = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "lalaId" to lalaId,
                    "displayName" to displayName,
                    "email" to user.email?.take(120),
                    "countryCode" to "US",
                    "countryName" to "United States",
                    "bio" to "Welcome to my Lala Live stage!",
                    "gender" to "unspecified",
                    "vipTier" to 0,
                    "vipExpiresAtMillis" to 0L,
                    "userLevel" to 1,
                    "totalGiftedCoins" to 0L,
                    "wealthLevel" to 1,
                    "charmLevel" to 1,
                    "coinsBalance" to 0,
                    "pointsBalance" to 0,
                    "unconfirmedPoints" to 0,
                    "friendsCount" to 0,
                    "followingCount" to 0,
                    "followersCount" to 0,
                    "visitorsCount" to 0,
                    "policyVersion" to policyVersion,
                    "policyAcceptedAt" to FieldValue.serverTimestamp(),
                    "role" to if (isCeo) "ceo" else "user",
                    "accountStatus" to "active",
                    "agentActive" to false,
                    "agentLevel" to "NONE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }

                tx.set(docRef, profileMap)
                UserProfile(
                    id = uid,
                    userId = uid,
                    lalaId = lalaId,
                    displayName = displayName,
                    email = user.email,
                    countryCode = "US",
                    countryName = "United States",
                    bio = "Welcome to my Lala Live stage!",
                    role = if (isCeo) "ceo" else "user",
                    policyVersion = policyVersion
                )
            }.await()

            if (createdNewProfile) {
                newlyCreatedProfileUid = uid
                // Seed initial real official onboarding notifications once for brand-new accounts
                runCatching {
                    val notifCol = docRef.collection("notifications")
                    val welcomeNotifs = listOf(
                        Triple(
                            "official_announcement",
                            "Welcome to Lala Live",
                            "Your verified Lala Live account ($lalaId) is active. Explore Live Rooms, Voice Parties, and Moments."
                        ),
                        Triple(
                            "account_security",
                            "Account Security Center",
                            "Google Credential Manager sign-in and Legal Agreement v$policyVersion were verified for your account."
                        )
                    )
                    val batch = db.batch()
                    welcomeNotifs.forEach { (cat, title, body) ->
                        val nid = "init_${cat}"
                        batch.set(
                            notifCol.document(nid),
                            mapOf(
                                "userId" to uid,
                                "category" to cat,
                                "title" to title,
                                "body" to body,
                                "verifiedOfficial" to true,
                                "read" to false,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.commit().await()
                }
            }

            ensured
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = callbackFlow {
        val path = "users/$uid"
        val reg = db.collection("users").document(uid)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, path)
                    close(error)
                    return@addSnapshotListener
                }
                val profile = snap?.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                trySend(profile)
            }
        awaitClose { reg.remove() }
    }

    /** Server-first profile & wallet refresh used after reconnects or financial actions to eliminate delayed wallet updates. */
    suspend fun fetchUserProfileDirect(uid: String): Result<UserProfile?> =
        safeCall(OperationType.GET, "users/$uid") {
            val docRef = db.collection("users").document(uid)
            val snap = runCatching {
                docRef.get(com.google.firebase.firestore.Source.SERVER).await()
            }.getOrElse {
                docRef.get().await()
            }
            if (snap.exists()) {
                snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else {
                null
            }
        }

    /** Safely re-enables Firestore networking on connectivity restoration so stalled streams recover immediately. */
    suspend fun refreshFirestoreNetworkConnection() {
        runCatching { db.enableNetwork().await() }
    }

    /** Writes a persistent, idempotent notification history entry to `users/{targetUid}/notifications/{notifId}`. */
    suspend fun writeUserNotification(
        targetUid: String,
        category: String,
        title: String,
        body: String,
        notifId: String? = null,
        verifiedOfficial: Boolean = false
    ): Result<Unit> {
        if (targetUid.isBlank()) return Result.success(Unit)
        val safeId = notifId?.replace(Regex("[^a-zA-Z0-9_-]"), "")?.take(64)?.takeIf { it.isNotBlank() }
            ?: "n_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "users/$targetUid/notifications/$safeId"
        return safeCall(OperationType.CREATE, path) {
            db.collection("users").document(targetUid)
                .collection("notifications").document(safeId)
                .set(
                    mapOf(
                        "userId" to targetUid,
                        "category" to category,
                        "title" to title.trim().ifBlank { "LALA LIVE" }.take(120),
                        "body" to body.trim().ifBlank { "Open LALA LIVE to view details." }.take(1000),
                        "verifiedOfficial" to verifiedOfficial,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    /** Records persistent "Live Started" notifications for up to 50 followers when a host goes live. */
    suspend fun notifyFollowersLiveStarted(room: LiveRoom): Result<Int> {
        if (room.privateRoom || room.hostUid.isBlank() || room.id.isBlank()) return Result.success(0)
        val path = "follows"
        return safeCall(OperationType.LIST, path) {
            val snap = db.collection("follows")
                .whereEqualTo("targetUid", room.hostUid)
                .limit(50L)
                .get()
                .await()
            val followerUids = snap.documents
                .mapNotNull { it.getString("followerUid")?.takeIf { id -> id.isNotBlank() && id != room.hostUid } }
                .distinct()
            if (followerUids.isEmpty()) return@safeCall 0
            val label = if (room.roomType == "voice_party") "started a Party Room" else "went Live"
            val notifId = "live_${room.id.replace(Regex("[^a-zA-Z0-9_-]"), "").take(40)}"
            val body = "${room.hostName} $label: \"${room.title.take(80)}\". Tap to join now!"
            var sent = 0
            followerUids.forEach { fUid ->
                runCatching {
                    db.collection("users").document(fUid)
                        .collection("notifications").document(notifId)
                        .set(
                            mapOf(
                                "userId" to fUid,
                                "category" to "live_started",
                                "title" to "${room.hostName} is Live Now".take(120),
                                "body" to body.take(1000),
                                "verifiedOfficial" to false,
                                "read" to false,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    sent++
                }
            }
            sent
        }
    }

    suspend fun updateProfile(
        displayName: String,
        bio: String,
        countryCode: String,
        countryName: String,
        gender: String
    ): Result<Unit> {
        val uid = requireUserId()
        val path = "users/$uid"
        return safeCall(OperationType.UPDATE, path) {
            val updates = mapOf<String, Any>(
                "displayName" to displayName.trim().take(60).ifEmpty { "Creator" },
                "bio" to bio.trim().take(240),
                "countryCode" to countryCode.take(8),
                "countryName" to countryName.take(60),
                "gender" to gender,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).update(updates).await()
        }
    }

    suspend fun recordLegalConsent(policyVersion: String = CURRENT_POLICY_VERSION): Result<Unit> {
        val uid = requireUserId()
        val path = "users/$uid"
        return safeCall(OperationType.UPDATE, path) {
            val updates = mapOf<String, Any>(
                "policyVersion" to policyVersion.trim().take(32).ifEmpty { CURRENT_POLICY_VERSION },
                "policyAcceptedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).update(updates).await()
        }
    }

    suspend fun updateUserCover(coverUri: String): Result<Unit> {
        val uid = requireUserId()
        val path = "users/$uid"
        return safeCall(OperationType.UPDATE, path) {
            val safeCover = WalletEconomyCalculator.sanitizeMediaUri(coverUri) ?: ""
            db.collection("users").document(uid).update(
                mapOf(
                    "coverUri" to safeCover,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                db.collection("publicProfiles").document(uid).update(
                    mapOf(
                        "coverUri" to safeCover,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    // --- 2. WALLET LEDGER, INVENTORY, WATCH HISTORY, BLOCKED USERS, NOTIFICATIONS ---

    fun observeWalletTransactions(uid: String, limit: Long = 100L): Flow<List<WalletTransaction>> = callbackFlow {
        val path = "users/$uid/walletTransactions"
        val reg = db.collection("users").document(uid).collection("walletTransactions")
            .limit(limit.coerceIn(10L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull {
                    it.toObject(WalletTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    suspend fun recordWalletTransaction(
        type: String,
        direction: String,
        title: String,
        accountType: String,
        amount: Int,
        balanceAfter: Number,
        status: String = "completed",
        targetId: String? = null
    ): Result<Unit> {
        val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        return recordWalletTransactionWithId(
            txId = txId,
            type = type,
            direction = direction,
            title = title,
            accountType = accountType,
            amount = amount,
            balanceAfter = balanceAfter,
            status = status,
            targetId = targetId
        )
    }

    /**
     * Records a wallet ledger row with a deterministic document ID inside a transaction
     * so duplicate retries or rapid double-taps cannot create duplicate transactions.
     */
    suspend fun recordWalletTransactionWithId(
        txId: String,
        type: String,
        direction: String,
        title: String,
        accountType: String,
        amount: Int,
        balanceAfter: Number,
        status: String = "completed",
        targetId: String? = null
    ): Result<Unit> {
        val uid = requireUserId()
        val safeTxId = txId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
        val path = "users/$uid/walletTransactions/$safeTxId"
        return safeCall(OperationType.CREATE, path) {
            val docRef = db.collection("users").document(uid)
                .collection("walletTransactions").document(safeTxId)
            val data = mapOf<String, Any?>(
                "userId" to uid,
                "type" to type,
                "direction" to direction,
                "title" to title.take(120),
                "accountType" to accountType,
                "targetId" to targetId?.take(64),
                "amount" to amount.coerceAtLeast(1),
                "balanceAfter" to balanceAfter.toLong().coerceAtLeast(0L),
                "status" to status,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.runTransaction { tx ->
                val existing = tx.get(docRef)
                if (existing.exists()) {
                    throw IllegalStateException("This reward or transaction has already been recorded.")
                }
                tx.set(docRef, data)
                null
            }.await()
        }
    }

    /**
     * Atomically purchases a store item: verifies user coins balance and non-ownership,
     * decrements users/{uid}.coinsBalance, adds inventory item, and writes a single
     * deterministic walletTransactions record.
     */
    suspend fun acquireStoreItemAtomic(item: StoreCatalogItem): Result<Long> {
        val uid = requireUserId()
        val invId = "inv_${item.id}"
        val txId = WalletEconomyCalculator.deterministicLedgerId("store", item.id)
        val path = "users/$uid/inventory/$invId"
        return safeCall(OperationType.WRITE, path) {
            val userRef = db.collection("users").document(uid)
            val invRef = userRef.collection("inventory").document(invId)
            val txRef = userRef.collection("walletTransactions").document(txId)
            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val invSnap = tx.get(invRef)
                if (invSnap.exists()) {
                    throw IllegalStateException("You already own ${item.name}.")
                }
                val currentCoins = (userSnap.getLong("coinsBalance") ?: 0L).coerceAtLeast(0L)
                val cost = item.priceCoins.coerceAtLeast(0).toLong()
                if (currentCoins < cost) {
                    throw IllegalStateException("Need $cost Coins (you have $currentCoins).")
                }
                val nextCoins = currentCoins - cost
                if (cost > 0L) {
                    tx.update(
                        userRef,
                        mapOf(
                            "coinsBalance" to nextCoins,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        txRef,
                        mapOf(
                            "userId" to uid,
                            "type" to "transfer",
                            "direction" to "expense",
                            "title" to "Store: ${item.name}".take(120),
                            "accountType" to "Coins account",
                            "targetId" to item.id.take(64),
                            "amount" to cost,
                            "balanceAfter" to nextCoins,
                            "status" to "completed",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                tx.set(
                    invRef,
                    mapOf(
                        "userId" to uid,
                        "storeItemId" to item.id,
                        "name" to item.name,
                        "category" to item.category,
                        "rarity" to item.rarity,
                        "equipped" to false,
                        "expiresLabel" to item.durationLabel,
                        "acquiredAt" to FieldValue.serverTimestamp()
                    )
                )
                nextCoins
            }.await()
        }
    }

    /**
     * Atomically exchanges user Withdrawal Diamonds / Points (withdrawalDiamonds + rewardPointsBalance + pointsBalance)
     * into Coins strictly capped at <= 1:1 to satisfy Firestore zero-minting rules and lockstep debit invariants.
     */
    suspend fun exchangePointsToCoinsAtomic(pointsCost: Int, coinsReceived: Int): Result<Long> =
        exchangePointsToCoinsAtomic(pointsCost.toLong(), coinsReceived.toLong())

    suspend fun exchangePointsToCoinsAtomic(pointsCost: Long, coinsReceived: Long): Result<Long> {
        val uid = requireUserId()
        if (pointsCost <= 0L || coinsReceived <= 0L) {
            return Result.failure(IllegalArgumentException("Exchange amount must be greater than zero."))
        }
        if (coinsReceived > pointsCost) {
            return Result.failure(IllegalArgumentException("Coins received cannot exceed points spent."))
        }
        val exchId = UUID.randomUUID().toString().replace("-", "").take(14)
        val ledgerTxId = "exch_$exchId"
        val nowMs = System.currentTimeMillis()
        val path = "users/$uid"
        return safeCall(OperationType.UPDATE, path) {
            val userRef = db.collection("users").document(uid)
            val ptsTxRef = userRef.collection("walletTransactions").document("exch_pts_$exchId")
            val coinsTxRef = userRef.collection("walletTransactions").document("exch_coins_$exchId")
            val economyLedgerRef = db.collection("coinEconomyLedger").document(ledgerTxId)
            db.runTransaction { tx ->
                val snap = tx.get(userRef)
                com.example.data.security.OwnerFinancialSecurityRepository.assertUserSnapshotNotRestricted(
                    snap = snap,
                    operation = com.example.data.security.FinancialOperationType.COIN_EXCHANGE
                )
                val curCoins = (snap.getLong("coinsBalance") ?: 0L).coerceAtLeast(0L)
                val curPoints = (snap.getLong("pointsBalance") ?: 0L).coerceAtLeast(0L)
                val curReward = (snap.getLong("rewardPointsBalance") ?: 0L).coerceAtLeast(0L)
                val curWd = (snap.getLong("withdrawalDiamonds") ?: curReward).coerceAtLeast(0L)
                val displayName = snap.getString("displayName") ?: "User"

                val debit = WalletEconomyCalculator.computePointsDebitLong(
                    pointsBalance = curPoints,
                    rewardPointsBalance = curReward,
                    withdrawalDiamonds = curWd,
                    debitAmount = pointsCost,
                    minimumAllowed = 1L
                ).getOrElse { throw it }

                if (coinsReceived > WalletEconomyCalculator.SAFE_MAX_LEDGER_BALANCE - curCoins) {
                    throw IllegalStateException("Coin balance overflow.")
                }
                val nextCoins = curCoins + coinsReceived

                tx.update(
                    userRef,
                    mapOf(
                        "pointsBalance" to debit.newPointsBalance,
                        "rewardPointsBalance" to debit.newRewardPointsBalance,
                        "withdrawalDiamonds" to debit.newWithdrawalDiamonds,
                        "coinsBalance" to nextCoins,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    economyLedgerRef,
                    WalletEconomyCalculator.buildEconomyLedgerPayload(
                        txId = ledgerTxId,
                        senderUid = uid,
                        senderName = displayName,
                        receiverUid = uid,
                        receiverName = displayName,
                        transactionType = "points_exchange",
                        coinAmount = coinsReceived,
                        diamondAmount = pointsCost,
                        previousBalance = curCoins,
                        newBalance = nextCoins,
                        currency = "MIXED",
                        status = "completed",
                        note = "Exchanged $pointsCost 💎/Pts → $coinsReceived Coins",
                        createdAtMillis = nowMs,
                        serverTimestampValue = FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    ptsTxRef,
                    mapOf(
                        "userId" to uid,
                        "type" to "point_exchange",
                        "direction" to "expense",
                        "title" to "Exchange Points → Coins",
                        "accountType" to "Points",
                        "amount" to pointsCost,
                        "balanceAfter" to debit.totalRemainingPoints,
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    coinsTxRef,
                    mapOf(
                        "userId" to uid,
                        "type" to "point_exchange",
                        "direction" to "gain",
                        "title" to "Coins Trading Package",
                        "accountType" to "Coins account",
                        "amount" to coinsReceived,
                        "balanceAfter" to nextCoins,
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                nextCoins
            }.await()
        }
    }

    fun observeInventory(uid: String, limit: Long = 100L): Flow<List<InventoryItem>> = callbackFlow {
        val path = "users/$uid/inventory"
        val reg = db.collection("users").document(uid).collection("inventory")
            .limit(limit.coerceIn(10L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull {
                    it.toObject(InventoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.acquiredAt?.seconds ?: 0L } ?: emptyList()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    suspend fun acquireStoreItem(item: StoreCatalogItem): Result<Unit> {
        return acquireStoreItemAtomic(item).map { Unit }
    }

    suspend fun toggleInventoryEquip(itemId: String, equipped: Boolean): Result<Unit> {
        val uid = requireUserId()
        val path = "users/$uid/inventory/$itemId"
        return safeCall(OperationType.UPDATE, path) {
            db.collection("users").document(uid).collection("inventory")
                .document(itemId).update(mapOf("equipped" to equipped)).await()
        }
    }

    /**
     * Atomically unlocks a Profile Frame or Entry Effect using the user's real coin balance,
     * writes a deterministic wallet ledger record, records inventory ownership + expiry,
     * and equips the cosmetic on both users/{uid} and publicProfiles/{uid}.
     */
    suspend fun acquireCosmeticAtomic(
        cosmeticId: String,
        name: String,
        itemType: String, // "frame" or "entry_effect"
        category: String,
        rarity: String,
        priceCoins: Int,
        durationDays: Int
    ): Result<Long> {
        val uid = requireUserId()
        if (priceCoins <= 0) return Result.failure(IllegalArgumentException("Invalid cosmetic price"))
        val opKey = UUID.randomUUID().toString().replace("-", "").take(16)
        val userRef = db.collection("users").document(uid)
        val invId = "cos_${cosmeticId}_${opKey.take(6)}"
        val invRef = userRef.collection("inventory").document(invId)
        val txRef = userRef.collection("walletTransactions").document("cos_$opKey")
        val nowMillis = System.currentTimeMillis()
        val isPermanent = durationDays <= 0
        val expiresAtMillis = if (isPermanent) 0L else nowMillis + durationDays.toLong() * 86_400_000L
        val expiresLabel = if (isPermanent) "Permanent" else "$durationDays Days"

        return safeCall(OperationType.WRITE, "users/$uid/inventory/$invId") {
            val remainingCoins = db.runTransaction { tx ->
                val snap = tx.get(userRef)
                val curCoins = (snap.getLong("coinsBalance") ?: 0L).coerceAtLeast(0L)
                if (curCoins < priceCoins.toLong()) {
                    throw IllegalStateException("Insufficient coins. Need $priceCoins coins (balance: $curCoins).")
                }
                val nextCoins = curCoins - priceCoins.toLong()
                val userUpdate = mutableMapOf<String, Any>(
                    "coinsBalance" to nextCoins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (itemType == "frame") {
                    userUpdate["equippedFrameId"] = cosmeticId
                } else if (itemType == "entry_effect") {
                    userUpdate["equippedEntryEffectId"] = cosmeticId
                }
                tx.update(userRef, userUpdate)
                tx.set(
                    invRef,
                    mapOf(
                        "userId" to uid,
                        "storeItemId" to cosmeticId,
                        "name" to name.take(80),
                        "category" to category.take(40),
                        "itemType" to itemType,
                        "rarity" to rarity.take(20),
                        "equipped" to true,
                        "permanent" to isPermanent,
                        "expiresAtMillis" to expiresAtMillis,
                        "expiresLabel" to expiresLabel,
                        "acquiredAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "type" to "store_purchase",
                        "direction" to "expense",
                        "title" to "Cosmetic: ${name.take(50)}",
                        "accountType" to "Coins account",
                        "targetId" to cosmeticId,
                        "amount" to priceCoins,
                        "balanceAfter" to nextCoins,
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                nextCoins
            }.await()

            // Sync equipped cosmetic to publicProfiles/{uid} so chat, search, live rooms & moments show it immediately
            runCatching {
                val field = if (itemType == "frame") "equippedFrameId" else "equippedEntryEffectId"
                db.collection("publicProfiles").document(uid).set(
                    mapOf(field to cosmeticId, "updatedAt" to FieldValue.serverTimestamp()),
                    SetOptions.merge()
                ).await()
            }
            remainingCoins
        }
    }

    /**
     * Atomically activates an official 30-day Guardian tier (Silver, Gold, or Royal King)
     * by checking account freeze status, deducting real coins, recording an immutable wallet
     * transaction, and adding the active Guardian badge to the user's Backpack inventory.
     */
    suspend fun purchaseGuardianTierAtomic(
        tierId: String,
        tierTitle: String,
        costCoins: Long,
        targetHostUid: String? = null,
        targetHostName: String? = null
    ): Result<Long> {
        val uid = requireUserId()
        if (costCoins <= 0L) return Result.failure(IllegalArgumentException("Invalid Guardian cost"))
        val cleanTierId = tierId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "").take(32).ifBlank { "guardian" }
        val opKey = UUID.randomUUID().toString().replace("-", "").take(16)
        val userRef = db.collection("users").document(uid)
        val invId = "grd_${cleanTierId}_${opKey.take(6)}"
        val invRef = userRef.collection("inventory").document(invId)
        val txRef = userRef.collection("walletTransactions").document("grd_$opKey")
        val nowMillis = System.currentTimeMillis()
        val expiresAtMillis = nowMillis + 30L * 86_400_000L
        val badgeTitle = if (!targetHostName.isNullOrBlank()) {
            "$tierTitle • ${targetHostName.trim().take(24)}"
        } else {
            tierTitle
        }
        val rarity = when {
            cleanTierId.contains("king", ignoreCase = true) -> "mythic"
            cleanTierId.contains("gold", ignoreCase = true) -> "legendary"
            else -> "epic"
        }

        return safeCall(OperationType.WRITE, "users/$uid/inventory/$invId") {
            db.runTransaction { tx ->
                val snap = tx.get(userRef)
                val coinFrozen = snap.getBoolean("coinFreezeActive") == true
                val completeFrozen = snap.getBoolean("completeFinancialFreeze") == true
                if (coinFrozen || completeFrozen) {
                    throw IllegalStateException("Account coins are currently restricted by admin security.")
                }
                val curCoins = (snap.getLong("coinsBalance") ?: 0L).coerceAtLeast(0L)
                if (curCoins < costCoins) {
                    throw IllegalStateException("Insufficient coins. Need $costCoins coins (balance: $curCoins).")
                }
                val nextCoins = curCoins - costCoins
                tx.update(
                    userRef,
                    mapOf(
                        "coinsBalance" to nextCoins,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    invRef,
                    mapOf(
                        "userId" to uid,
                        "storeItemId" to "guardian_$cleanTierId",
                        "name" to badgeTitle.take(80),
                        "category" to "Guardian",
                        "itemType" to "guardian_badge",
                        "rarity" to rarity,
                        "equipped" to true,
                        "permanent" to false,
                        "expiresAtMillis" to expiresAtMillis,
                        "expiresLabel" to "30 Days",
                        "acquiredAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "type" to "store_purchase",
                        "direction" to "expense",
                        "title" to badgeTitle.take(60),
                        "accountType" to "Coins account",
                        "targetId" to (targetHostUid?.take(64) ?: "guardian_$cleanTierId"),
                        "amount" to costCoins,
                        "balanceAfter" to nextCoins,
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                nextCoins
            }.await()
        }
    }

    /** Equips or unequips a verified owned/unlocked Profile Frame or Entry Effect across user & public profile. */
    suspend fun equipCosmetic(itemType: String, cosmeticId: String?): Result<Unit> {
        val uid = requireUserId()
        val field = when (itemType) {
            "frame" -> "equippedFrameId"
            "entry_effect" -> "equippedEntryEffectId"
            else -> return Result.failure(IllegalArgumentException("Unsupported cosmetic type"))
        }
        return safeCall(OperationType.UPDATE, "users/$uid") {
            val value: Any = cosmeticId?.take(64) ?: FieldValue.delete()
            db.collection("users").document(uid).update(
                mapOf(field to value, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            runCatching {
                db.collection("publicProfiles").document(uid).set(
                    mapOf(field to value, "updatedAt" to FieldValue.serverTimestamp()),
                    SetOptions.merge()
                ).await()
            }
        }
    }

    /**
     * Evaluates a completed live session with StreamingLevelEngine anti-abuse rules
     * and persists verified Streaming Level (1..25) XP & stats without touching User Level (1..100) or wallet balances.
     */
    suspend fun recordVerifiedStreamingSessionXp(
        sessionId: String,
        durationSeconds: Int,
        verifiedHeartbeats: Int,
        peakViewers: Int,
        giftPointsEarned: Int,
        backgroundOnly: Boolean = false
    ): Result<StreamingSessionXpEvaluation> {
        val uid = requireUserId()
        val userRef = db.collection("users").document(uid)
        val processedRef = userRef.collection("streamingSessions").document(sessionId.take(80))
        return safeCall(OperationType.WRITE, "users/$uid") {
            val outcome = db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val alreadyProcessed = tx.get(processedRef).exists()
                val curXp = (userSnap.getLong("streamingXp") ?: 0L).coerceAtLeast(0L)
                val curMinutes = (userSnap.getLong("validStreamingMinutes") ?: 0L).toInt().coerceAtLeast(0)
                val curSessions = (userSnap.getLong("monthlyValidSessions") ?: 0L).toInt().coerceAtLeast(0)

                val evaluated = StreamingLevelEngine.evaluateCompletedLiveSession(
                    currentStreamingXp = curXp,
                    processedSessionIds = if (alreadyProcessed) setOf(sessionId) else emptySet(),
                    sessionId = sessionId,
                    durationSeconds = durationSeconds,
                    verifiedHeartbeatsCount = verifiedHeartbeats,
                    peakViewers = peakViewers,
                    giftPointsReceived = giftPointsEarned,
                    wasBackgroundedOnly = backgroundOnly
                )
                if (evaluated.accepted) {
                    val addedMinutes = evaluated.validMinutesCredited.coerceAtLeast(1)
                    tx.update(
                        userRef,
                        mapOf(
                            "streamingXp" to evaluated.newTotalXp,
                            "streamingLevel" to evaluated.newLevel,
                            "validStreamingMinutes" to (curMinutes + addedMinutes),
                            "monthlyValidSessions" to (curSessions + 1),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        processedRef,
                        mapOf(
                            "sessionId" to sessionId,
                            "durationSeconds" to durationSeconds,
                            "verifiedHeartbeats" to verifiedHeartbeats,
                            "xpAwarded" to evaluated.awardedXp,
                            "newLevel" to evaluated.newLevel,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                evaluated
            }.await()

            if (outcome.accepted) {
                runCatching {
                    db.collection("publicProfiles").document(uid).set(
                        mapOf(
                            "streamingLevel" to outcome.newLevel,
                            "streamingXp" to outcome.newTotalXp,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                }
            }
            outcome
        }
    }

    fun observeWatchHistory(uid: String, limit: Long = 50L): Flow<List<WatchHistoryItem>> = callbackFlow {
        val path = "users/$uid/watchHistory"
        val reg = db.collection("users").document(uid).collection("watchHistory")
            .limit(limit.coerceIn(10L, 100L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull {
                    it.toObject(WatchHistoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.watchedAt?.seconds ?: 0L } ?: emptyList()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    suspend fun recordWatchHistory(room: LiveRoom): Result<Unit> {
        val uid = requireUserId()
        val historyId = "wh_${room.id.take(40)}"
        val path = "users/$uid/watchHistory/$historyId"
        return safeCall(OperationType.WRITE, path) {
            val docRef = db.collection("users").document(uid).collection("watchHistory").document(historyId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "hostName" to room.hostName.take(60),
                        "category" to room.category.take(40),
                        "watchedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val data = mapOf<String, Any?>(
                    "userId" to uid,
                    "roomId" to room.id,
                    "hostName" to room.hostName.take(60),
                    "hostLalaId" to room.hostLalaId.take(24),
                    "category" to room.category.take(40),
                    "watchedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(data).await()
            }
        }
    }

    suspend fun clearWatchHistoryItem(historyId: String): Result<Unit> {
        val uid = requireUserId()
        val path = "users/$uid/watchHistory/$historyId"
        return safeCall(OperationType.DELETE, path) {
            db.collection("users").document(uid).collection("watchHistory").document(historyId).delete().await()
        }
    }

    fun observeBlockedUsers(uid: String, limit: Long = 100L): Flow<List<BlockedUser>> = callbackFlow {
        val path = "users/$uid/blockedUsers"
        val reg = db.collection("users").document(uid).collection("blockedUsers")
            .limit(limit.coerceIn(10L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull {
                    it.toObject(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } ?: emptyList()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    private val chatClearPrefs by lazy {
        appContext.getSharedPreferences("lala_chat_clear_prefs", Context.MODE_PRIVATE)
    }

    fun getChatClearedAtMillis(uid: String, convId: String): Long {
        val convMark = chatClearPrefs.getLong("chat_cleared_at_${uid}_$convId", 0L)
        val inboxMark = chatClearPrefs.getLong("inbox_cleared_at_$uid", 0L)
        return maxOf(convMark, inboxMark)
    }

    fun markChatClearedNow(uid: String, convId: String, nowMs: Long = System.currentTimeMillis()) {
        chatClearPrefs.edit().putLong("chat_cleared_at_${uid}_$convId", nowMs).apply()
    }

    fun markInboxClearedNow(uid: String, nowMs: Long = System.currentTimeMillis()) {
        chatClearPrefs.edit().putLong("inbox_cleared_at_$uid", nowMs).apply()
    }

    private fun safeBlockedDocId(uid: String): String =
        uid.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(80)

    /**
     * Mutual blacklist check: returns true if [myUid] blocked [peerUid] OR [peerUid] blocked [myUid].
     * Enforced before creating conversations, sending DMs, or initiating calls.
     */
    suspend fun isBlockedBetween(myUid: String, peerUid: String): Boolean {
        val a = myUid.trim()
        val b = peerUid.trim()
        if (a.isBlank() || b.isBlank() || a == b) return false
        val iBlockedPeer = runCatching {
            db.collection("users").document(a)
                .collection("blockedUsers").document(safeBlockedDocId(b))
                .get().await().exists()
        }.getOrDefault(false)
        if (iBlockedPeer) return true
        return runCatching {
            db.collection("users").document(b)
                .collection("blockedUsers").document(safeBlockedDocId(a))
                .get().await().exists()
        }.getOrDefault(false)
    }

    suspend fun blockUser(targetUid: String, targetName: String, targetLalaId: String?): Result<Unit> {
        val uid = requireUserId()
        val safeTargetId = safeBlockedDocId(targetUid)
        val path = "users/$uid/blockedUsers/$safeTargetId"
        return safeCall(OperationType.CREATE, path) {
            val data = mapOf<String, Any?>(
                "userId" to uid,
                "targetUserId" to targetUid.take(128),
                "targetName" to targetName.take(60),
                "targetLalaId" to targetLalaId?.take(24),
                "blockedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("users").document(uid).collection("blockedUsers").document(safeTargetId).set(data).await()
        }
    }

    suspend fun unblockUser(docId: String): Result<Unit> {
        val uid = requireUserId()
        val path = "users/$uid/blockedUsers/$docId"
        return safeCall(OperationType.DELETE, path) {
            db.collection("users").document(uid).collection("blockedUsers").document(docId).delete().await()
        }
    }

    fun observeNotifications(uid: String, limit: Long = 80L): Flow<List<AppNotification>> = callbackFlow {
        val path = "users/$uid/notifications"
        val reg = db.collection("users").document(uid).collection("notifications")
            .limit(limit.coerceIn(10L, 150L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull {
                    it.toObject(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    suspend fun markNotificationRead(notifId: String): Result<Unit> {
        val uid = requireUserId()
        val path = "users/$uid/notifications/$notifId"
        return safeCall(OperationType.UPDATE, path) {
            db.collection("users").document(uid).collection("notifications")
                .document(notifId).update(mapOf("read" to true)).await()
        }
    }

    suspend fun markNotificationsRead(notifIds: List<String>): Result<Unit> {
        if (notifIds.isEmpty()) return Result.success(Unit)
        val uid = requireUserId()
        val path = "users/$uid/notifications"
        return safeCall(OperationType.UPDATE, path) {
            val col = db.collection("users").document(uid).collection("notifications")
            notifIds.distinct().forEach { id ->
                runCatching { col.document(id).update(mapOf("read" to true)).await() }
            }
        }
    }

    suspend fun logDeviceLoginSecurityEvent(
        email: String?,
        providerLabel: String,
        deviceName: String,
        osVersion: String,
        loginDateTime: String
    ): Result<Unit> {
        val uid = requireUserId()
        val notifId = "sec_login_${System.currentTimeMillis()}"
        val path = "users/$uid/notifications/$notifId"
        val accountText = email?.takeIf { it.isNotBlank() } ?: "Verified Account"
        val body = buildString {
            append("Your account has been logged in. Please confirm it was you.\n")
            append("Gmail / Account: $accountText\n")
            append("Device: $deviceName (Android $osVersion)\n")
            append("Login Method: $providerLabel\n")
            append("Date & Time: $loginDateTime")
        }.take(980)
        return safeCall(OperationType.CREATE, path) {
            db.collection("users").document(uid).collection("notifications")
                .document(notifId)
                .set(
                    mapOf(
                        "userId" to uid,
                        "category" to "account_security",
                        "title" to "Account Login Notice",
                        "body" to body,
                        "verifiedOfficial" to true,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    // --- 3. LIVE ROOMS, VOICE PARTIES, SEATS, CHAT, EVENTS ---

    fun observePublicLiveRooms(limit: Long = 200L): Flow<List<LiveRoom>> = callbackFlow {
        val path = "liveRooms"
        val currentUid = auth.currentUser?.uid
        // Single-field equality filter on status == "live" uses Firestore's automatic single-field index,
        // matches firestore.rules directly for EVERY signed-in user, and guarantees old ended rooms
        // can NEVER crowd out active Video Live or Party Live broadcasts.
        // Note: Freshness filtering runs reactively in MainViewModel (after server clock calibration + 10s sweeper)
        // so rooms are NEVER permanently dropped when a snapshot arrives before clock calibration completes.
        val reg = db.collection("liveRooms")
            .whereEqualTo("status", "live")
            .limit(limit.coerceIn(50L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val rooms = snap?.documents
                    ?.mapNotNull {
                        it.toObject(LiveRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    ?.filter { room ->
                        room.status.equals("live", ignoreCase = true) &&
                            room.endedAtMillis <= 0L &&
                            (!room.privateRoom || room.hostUid == currentUid)
                    }
                    ?.sortedByDescending { maxOf(it.lastHeartbeatMillis, (it.updatedAt?.seconds ?: 0L) * 1000L) }
                    ?: emptyList()
                trySend(rooms)
            }
        awaitClose { reg.remove() }
    }

    /** Direct server-backed fetch of active live rooms used on tab switch / reconnect for instant visibility. */
    suspend fun fetchActiveLiveRoomsOnce(limit: Long = 200L): Result<List<LiveRoom>> =
        safeCall(OperationType.LIST, "liveRooms") {
            val currentUid = auth.currentUser?.uid
            val query = db.collection("liveRooms")
                .whereEqualTo("status", "live")
                .limit(limit.coerceIn(50L, 200L))
            val snap = runCatching {
                query.get(com.google.firebase.firestore.Source.SERVER).await()
            }.getOrElse {
                query.get().await()
            }
            snap.documents
                .mapNotNull { it.toObject(LiveRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .filter { room ->
                    room.status.equals("live", ignoreCase = true) &&
                        room.endedAtMillis <= 0L &&
                        (!room.privateRoom || room.hostUid == currentUid)
                }
                .sortedByDescending { maxOf(it.lastHeartbeatMillis, (it.updatedAt?.seconds ?: 0L) * 1000L) }
        }

    /** Paginated loader for public live rooms beyond the initial live window. */
    suspend fun loadMorePublicLiveRooms(
        lastRoomId: String? = null,
        pageSize: Long = 30L
    ): Result<List<LiveRoom>> = safeCall(OperationType.LIST, "liveRooms") {
        val currentUid = auth.currentUser?.uid
        var query = db.collection("liveRooms")
            .whereEqualTo("status", "live")
            .limit(pageSize.coerceIn(10L, 80L))
        if (!lastRoomId.isNullOrBlank()) {
            val anchor = db.collection("liveRooms").document(lastRoomId).get().await()
            if (anchor.exists()) {
                query = query.startAfter(anchor)
            }
        }
        val nowMillis = System.currentTimeMillis()
        query.get().await().documents
            .mapNotNull { it.toObject(LiveRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .filter { room ->
                LiveRoomLifecycleEngine.isRoomActiveAndFresh(room, nowMillis) &&
                    (!room.privateRoom || room.hostUid == currentUid)
            }
    }

    fun observeHostLiveRooms(uid: String, limit: Long = 30L): Flow<List<LiveRoom>> = callbackFlow {
        val path = "liveRooms"
        val reg = db.collection("liveRooms")
            .whereEqualTo("hostUid", uid)
            .limit(limit.coerceIn(5L, 100L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val rooms = snap?.documents?.mapNotNull {
                    it.toObject(LiveRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(rooms)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Direct real-time listener on a single `liveRooms/{roomId}` document so both hosts and
     * viewers receive immediate authoritative state updates (especially `status == "ended"`,
     * `viewerCount`, `kickedUids`, and `moderationLocked`) even after the room leaves the
     * `status == "live"` discovery feed.
     */
    fun observeSingleLiveRoom(roomId: String): Flow<LiveRoom?> = callbackFlow {
        if (roomId.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val reg = db.collection("liveRooms").document(roomId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    close(err)
                    return@addSnapshotListener
                }
                val room = if (snap != null && snap.exists()) {
                    snap.toObject(LiveRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else {
                    null
                }
                trySend(room)
            }
        awaitClose { reg.remove() }
    }

    /** Finds any currently active & fresh ("live") room hosted by [uid] to prevent duplicate live rooms. */
    suspend fun findActiveLiveRoomForHost(uid: String): Result<LiveRoom?> =
        safeCall(OperationType.LIST, "liveRooms") {
            val snap = db.collection("liveRooms")
                .whereEqualTo("hostUid", uid)
                .limit(20)
                .get()
                .await()
            snap.documents
                .mapNotNull { it.toObject(LiveRoom::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .filter { it.status.equals("live", ignoreCase = true) && it.endedAtMillis <= 0L }
                .firstOrNull { LiveRoomLifecycleEngine.isRoomActiveAndFresh(it) }
        }

    /** Ends any other lingering "live" rooms owned by [uid] in a single batch write (zero ghost/duplicate streams). */
    suspend fun cleanupOtherLiveRoomsForHost(uid: String, excludeRoomId: String? = null) {
        runCatching {
            val nowMillis = System.currentTimeMillis()
            val byId = linkedMapOf<String, com.google.firebase.firestore.DocumentSnapshot>()
            // Query active live rooms first so hosts with 25+ past ended rooms never miss stuck live docs
            runCatching {
                db.collection("liveRooms")
                    .whereEqualTo("status", "live")
                    .limit(150)
                    .get()
                    .await()
                    .documents
                    .forEach { doc ->
                        if (doc.getString("hostUid") == uid && doc.id != excludeRoomId) {
                            byId[doc.id] = doc
                        }
                    }
            }
            runCatching {
                db.collection("liveRooms")
                    .whereEqualTo("hostUid", uid)
                    .limit(50)
                    .get()
                    .await()
                    .documents
                    .forEach { doc ->
                        val status = doc.getString("status") ?: ""
                        if (doc.id != excludeRoomId && status.equals("live", ignoreCase = true)) {
                            byId[doc.id] = doc
                        }
                    }
            }
            if (byId.isNotEmpty()) {
                val batch = db.batch()
                byId.values.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "status" to "ended",
                            "endedAtMillis" to nowMillis,
                            "pkActive" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
        }
    }

    /**
     * Step 2 & 3 background initializer for a newly registered LiveRoom:
     * Creates party seats (`seats/seat_1..N`), host `activeSeatLocks/{uid}`, welcome message,
     * and cleans up any older lingering live rooms for this host — never blocks room opening.
     */
    suspend fun initializeLiveRoomSubcollections(
        room: LiveRoom,
        profile: UserProfile
    ) {
        val uid = room.hostUid
        val roomRef = db.collection("liveRooms").document(room.id)
        val effectiveSeats = if (room.roomType == "voice_party") room.seatCount.coerceIn(3, 25) else 0
        val safeHostName = profile.displayName.trim().ifBlank { room.hostName.trim() }.ifBlank { "Lala Host" }.take(60)
        val safeRoomTitle = room.title.trim().ifBlank { "${safeHostName}'s Stage" }.take(100)
        runCatching {
            val seatNow = System.currentTimeMillis()
            val seatLeaseExpires = seatNow + com.example.data.live.DEFAULT_SEAT_LEASE_SECONDS * 1000L
            val setupBatch = db.batch()
            for (i in 1..effectiveSeats) {
                val seatId = "seat_$i"
                val seatMap = mutableMapOf<String, Any?>(
                    "roomId" to room.id,
                    "hostUid" to uid,
                    "seatNumber" to i,
                    "occupantUid" to if (i == 1) uid else null,
                    "occupantName" to if (i == 1) safeHostName else null,
                    "occupantLevel" to if (i == 1) profile.userLevel.coerceIn(1, 100) else 1,
                    "occupantVipTier" to if (i == 1) profile.vipTier.coerceIn(0, 10) else 0,
                    "avatarUri" to if (i == 1) profile.avatarUri?.take(248_000)?.takeIf { it.isNotBlank() } else null,
                    "giftTotal" to 0,
                    "videoEnabled" to (i == 1 && (room.videoParty || room.roomType == "video")),
                    "muted" to false,
                    "hostMuted" to false,
                    "locked" to false,
                    "leaseExpiresAtMillis" to if (i == 1) seatLeaseExpires else 0L,
                    "lastHeartbeatMillis" to if (i == 1) seatNow else 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                setupBatch.set(roomRef.collection("seats").document(seatId), seatMap)
            }
            if (effectiveSeats >= 1) {
                setupBatch.set(
                    db.collection("activeSeatLocks").document(uid),
                    mapOf(
                        "userId" to uid,
                        "userName" to safeHostName,
                        "roomId" to room.id,
                        "roomTitle" to safeRoomTitle,
                        "seatId" to "seat_1",
                        "seatNumber" to 1,
                        "sessionId" to "host_${room.id}",
                        "backgrounded" to false,
                        "leaseExpiresAtMillis" to seatLeaseExpires,
                        "lastHeartbeatMillis" to seatNow,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            setupBatch.set(
                roomRef.collection("messages").document("msg_welcome"),
                mapOf(
                    "roomId" to room.id,
                    "senderUid" to uid,
                    "senderName" to "Lala Safety",
                    "type" to "system",
                    "text" to (room.roomIntro?.takeIf { it.isNotBlank() }
                        ?: "Welcome to Lala Live! Please keep chat respectful. Harassment, nudity, and off-platform coin scams are strictly prohibited."),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            setupBatch.commit().await()
        }
        cleanupOtherLiveRoomsForHost(uid, excludeRoomId = room.id)
    }

    suspend fun createLiveRoom(
        profile: UserProfile,
        title: String,
        description: String?,
        category: String,
        language: String,
        roomType: String,
        seatCount: Int,
        privateRoom: Boolean,
        coverUri: String? = null,
        coverMode: String = "professional",
        allowAudienceGifts: Boolean = true,
        invisibleSpectators: Boolean = false,
        micApprovalRequired: Boolean = true,
        micRequestScope: String = "all",
        roomIntro: String? = null,
        roomPassword: String? = null,
        videoParty: Boolean = false,
        roomTheme: String = "Obsidian Velvet",
        preGeneratedRoomId: String? = null,
        initializeSubcollectionsInline: Boolean = false
    ): Result<LiveRoom> {
        val uid = requireUserId()
        val roomId = preGeneratedRoomId?.takeIf { it.isNotBlank() }
            ?: "room_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.CREATE, path) {
            val cleanCover = (coverUri ?: profile.coverUri)?.take(248_000)?.takeIf { it.isNotBlank() }
            val cleanPwd = roomPassword?.trim()?.take(24)?.takeIf { it.isNotEmpty() }
            val cleanIntro = roomIntro?.trim()?.take(300)?.takeIf { it.isNotEmpty() }
            val cleanLalaId = profile.lalaId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "").let {
                if (it.length >= 4) it else "5000000"
            }.take(24)
            // Strict VIDEO vs AUDIO separation: Video Live rooms ALWAYS have seatCount = 0; Party rooms support 3..25 seats.
            val normalizedRoomType = if (roomType == "voice_party") "voice_party" else "video"
            val effectiveSeats = if (normalizedRoomType == "voice_party") seatCount.coerceIn(3, 25) else 0
            val sessionId = LiveRoomLifecycleEngine.generateSessionId(uid)
            val nowMillis = System.currentTimeMillis()
            val safeHostName = profile.displayName.trim().ifBlank { "Lala Host" }.take(60)
            val safeHostCountry = (profile.countryName ?: profile.countryCode).trim().ifBlank { "Global" }.take(32)
            val safeCategory = category.trim().ifBlank { "Chatting" }.take(40)
            val safeLanguage = language.trim().ifBlank { "English" }.take(40)
            val resolvedTitle = title.trim().take(100).ifEmpty { "${safeHostName}'s Stage" }

            val isVideoBroadcast = normalizedRoomType == "video" || (normalizedRoomType == "voice_party" && videoParty)
            val canonicalLiveType = if (isVideoBroadcast) "VIDEO" else "AUDIO"
            val deterministicStreamId = com.example.live.zego.ZegoStreamNaming.streamIdFor(roomId, uid, isHost = true)

            val roomData = mapOf<String, Any?>(
                "hostUid" to uid,
                "hostName" to safeHostName,
                "hostLalaId" to cleanLalaId,
                "hostCountry" to safeHostCountry,
                "title" to resolvedTitle,
                "description" to description?.trim()?.take(240)?.takeIf { it.isNotEmpty() },
                "category" to safeCategory,
                "language" to safeLanguage,
                "roomType" to normalizedRoomType,
                "liveType" to canonicalLiveType,
                "streamId" to deterministicStreamId,
                "streamPublished" to true,
                "seatCount" to effectiveSeats,
                "privateRoom" to privateRoom,
                "status" to "live",
                "sessionId" to sessionId,
                "lastHeartbeatMillis" to nowMillis,
                "endedAtMillis" to 0L,
                "hostStreamingLevel" to profile.streamingLevel.coerceIn(0, 300),
                "hostFrameId" to profile.equippedFrameId?.take(64),
                "pkActive" to false,
                "viewerCount" to 0,
                "pointsEarned" to 0,
                "durationSeconds" to 0,
                "newFollowers" to 0,
                "roomTheme" to roomTheme.take(2048),
                "roomPassword" to cleanPwd,
                "videoParty" to (normalizedRoomType == "voice_party" && videoParty),
                "coverUri" to cleanCover,
                "coverMode" to if (coverMode == "chill") "chill" else "professional",
                "allowAudienceGifts" to allowAudienceGifts,
                "invisibleSpectators" to invisibleSpectators,
                "micApprovalRequired" to micApprovalRequired,
                "micRequestScope" to if (micRequestScope in listOf("all", "fans", "fan_club")) micRequestScope else "all",
                "roomIntro" to cleanIntro,
                "textBubbleStyle" to "default",
                "wishTarget" to 166,
                "wishProgress" to 0,
                "pkScoreHost" to 0,
                "pkScoreOpponent" to 0,
                "pkDurationSeconds" to 240,
                "guardianCount" to 0,
                "ambientSoundEnabled" to false,
                "noiseReductionEnabled" to true,
                "effectsEnabled" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val roomRef = db.collection("liveRooms").document(roomId)
            // Step 1 (Authoritative): Register the live room document immediately in Firestore
            roomRef.set(roomData).await()

            val createdRoom = LiveRoom(
                id = roomId,
                hostUid = uid,
                hostName = safeHostName,
                hostLalaId = cleanLalaId,
                hostCountry = safeHostCountry,
                title = resolvedTitle,
                description = description,
                category = safeCategory,
                language = safeLanguage,
                roomType = normalizedRoomType,
                liveType = canonicalLiveType,
                streamId = deterministicStreamId,
                streamPublished = true,
                seatCount = effectiveSeats,
                privateRoom = privateRoom,
                status = "live",
                sessionId = sessionId,
                lastHeartbeatMillis = nowMillis,
                endedAtMillis = 0L,
                hostStreamingLevel = profile.streamingLevel.coerceIn(1, 25),
                hostFrameId = profile.equippedFrameId,
                viewerCount = 0,
                roomTheme = roomTheme,
                roomPassword = cleanPwd,
                videoParty = normalizedRoomType == "voice_party" && videoParty,
                coverUri = cleanCover,
                coverMode = if (coverMode == "chill") "chill" else "professional",
                allowAudienceGifts = allowAudienceGifts,
                invisibleSpectators = invisibleSpectators,
                micApprovalRequired = micApprovalRequired,
                micRequestScope = micRequestScope,
                roomIntro = cleanIntro,
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            if (initializeSubcollectionsInline) {
                initializeLiveRoomSubcollections(createdRoom, profile)
            }
            createdRoom
        }
    }

    /** Sends periodic host heartbeat so active live rooms remain fresh and viewerCount stays authoritative. */
    suspend fun sendLiveRoomHeartbeat(
        roomId: String,
        durationSeconds: Int,
        viewerCount: Int? = null
    ): Result<Unit> {
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            val payload = mutableMapOf<String, Any>(
                "lastHeartbeatMillis" to System.currentTimeMillis(),
                "durationSeconds" to durationSeconds.coerceAtLeast(0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (viewerCount != null) {
                payload["viewerCount"] = viewerCount.coerceAtLeast(0)
            }
            db.collection("liveRooms").document(roomId).update(payload).await()
        }
    }

    /** Cleanly terminates a live room with endedAtMillis and broadcasts ROOM_ENDED to all viewers. */
    suspend fun endLiveRoomWithBroadcast(
        roomId: String,
        hostProfile: UserProfile,
        durationSeconds: Int
    ): Result<Unit> {
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            val now = System.currentTimeMillis()
            val roomRef = db.collection("liveRooms").document(roomId)
            roomRef.update(
                mapOf(
                    "status" to "ended",
                    "endedAtMillis" to now,
                    "durationSeconds" to durationSeconds.coerceAtLeast(0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val safeHostUid = hostProfile.userId.ifBlank { requireUserId() }
            val safeHostName = hostProfile.displayName.trim().ifBlank { "Host" }.take(60)
            val endBroadcastText = LiveRoomLifecycleEngine.buildRoomEndedBroadcast(
                hostName = safeHostName,
                durationSeconds = durationSeconds
            )
            runCatching {
                roomRef.collection("messages").document("msg_room_ended").set(
                    mapOf(
                        "roomId" to roomId,
                        "senderUid" to safeHostUid,
                        "senderName" to safeHostName,
                        "type" to "system",
                        "text" to endBroadcastText,
                        "stickerCode" to LiveRoomLifecycleEngine.ROOM_ENDED_EVENT_PREFIX,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    suspend fun muteUserInRoom(roomId: String, targetUid: String, mute: Boolean): Result<Unit> {
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            val op = if (mute) FieldValue.arrayUnion(targetUid) else FieldValue.arrayRemove(targetUid)
            db.collection("liveRooms").document(roomId).update(
                mapOf("mutedUserUids" to op, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        }
    }

    suspend fun deleteRoomMessage(roomId: String, messageId: String): Result<Unit> {
        val path = "liveRooms/$roomId/messages/$messageId"
        return safeCall(OperationType.DELETE, path) {
            db.collection("liveRooms").document(roomId).collection("messages").document(messageId).delete().await()
        }
    }

    suspend fun updateLiveRoomHostControls(
        roomId: String,
        status: String? = null,
        pkActive: Boolean? = null,
        durationSeconds: Int? = null,
        viewerCount: Int? = null
    ): Result<Unit> {
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            val map = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            status?.let {
                map["status"] = it
                if (it == "ended") map["endedAtMillis"] = System.currentTimeMillis()
            }
            pkActive?.let { map["pkActive"] = it }
            durationSeconds?.let { map["durationSeconds"] = it.coerceAtLeast(0) }
            viewerCount?.let { map["viewerCount"] = it.coerceAtLeast(0) }
            db.collection("liveRooms").document(roomId).update(map).await()
        }
    }

    suspend fun updateLiveRoomSettings(roomId: String, fields: Map<String, Any?>): Result<Unit> {
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            val map = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            fields.forEach { (k, v) ->
                if (v == null) map[k] = FieldValue.delete() else map[k] = v
            }
            db.collection("liveRooms").document(roomId).update(map).await()
        }
    }

    suspend fun resizeLiveRoomSeats(
        roomId: String,
        hostUid: String,
        newSeatCount: Int,
        currentSeats: List<LiveRoomSeat>,
        hostName: String? = null,
        reserveHostSeatOne: Boolean = false
    ): Result<Unit> {
        val safeCount = newSeatCount.coerceIn(3, 25)
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            val roomRef = db.collection("liveRooms").document(roomId)
            val existingByNum = currentSeats.associateBy { it.seatNumber }
            for (i in 1..safeCount) {
                if (!existingByNum.containsKey(i)) {
                    val seatData = mutableMapOf<String, Any>(
                        "roomId" to roomId,
                        "hostUid" to hostUid,
                        "seatNumber" to i,
                        "giftTotal" to 0,
                        "videoEnabled" to (reserveHostSeatOne && i == 1),
                        "muted" to false,
                        "locked" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (reserveHostSeatOne && i == 1) {
                        seatData["occupantUid"] = hostUid
                        seatData["occupantName"] = (hostName?.ifBlank { "Host" } ?: "Host").take(60)
                    }
                    roomRef.collection("seats").document("seat_$i").set(seatData).await()
                }
            }
            currentSeats.filter { it.seatNumber > safeCount }.forEach { seat ->
                runCatching { roomRef.collection("seats").document(seat.id).delete().await() }
            }
            roomRef.update(
                mapOf(
                    "seatCount" to safeCount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun kickUserFromRoom(
        roomId: String,
        targetUid: String,
        targetName: String
    ): Result<Unit> {
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            val roomRef = db.collection("liveRooms").document(roomId)
            roomRef.update(
                mapOf(
                    "kickedUids" to FieldValue.arrayUnion(targetUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            // Clear any seat held by the kicked user in this room
            runCatching {
                val seatsSnap = roomRef.collection("seats")
                    .whereEqualTo("occupantUid", targetUid)
                    .get()
                    .await()
                seatsSnap.documents.forEach { seatDoc ->
                    seatDoc.reference.update(
                        mapOf(
                            "occupantUid" to FieldValue.delete(),
                            "occupantName" to FieldValue.delete(),
                            "avatarUri" to FieldValue.delete(),
                            "occupantSessionId" to FieldValue.delete(),
                            "muted" to false,
                            "hostMuted" to false,
                            "videoEnabled" to false,
                            "leaseExpiresAtMillis" to 0L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            runCatching {
                db.collection("activeSeatLocks").document(targetUid).delete().await()
            }
            val actorUid = auth.currentUser?.uid ?: "host"
            runCatching {
                roomRef.collection("messages").add(
                    mapOf(
                        "roomId" to roomId,
                        "senderUid" to actorUid,
                        "senderName" to "Room Moderation",
                        "type" to "system",
                        "text" to "$targetName was kicked out of this live room by the host.",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    suspend fun unkickUserFromRoom(roomId: String, targetUid: String): Result<Unit> {
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            db.collection("liveRooms").document(roomId).update(
                mapOf(
                    "kickedUids" to FieldValue.arrayRemove(targetUid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun startPkBattle(
        roomId: String,
        opponentUid: String,
        opponentName: String,
        opponentAvatar: String?,
        durationSeconds: Int = 180,
        opponentRoomId: String? = null,
        pkMode: String = "random"
    ): Result<Unit> {
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            val map = mutableMapOf<String, Any>(
                "pkActive" to true,
                "pkOpponentUid" to opponentUid.take(128),
                "pkOpponentName" to opponentName.take(60),
                "pkMode" to pkMode.take(24),
                "pkStartedAtMillis" to System.currentTimeMillis(),
                "pkScoreHost" to 0,
                "pkScoreOpponent" to 0,
                "pkDurationSeconds" to durationSeconds.coerceIn(60, 1800),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!opponentAvatar.isNullOrBlank()) {
                map["pkOpponentAvatar"] = opponentAvatar.take(248_000)
            }
            if (!opponentRoomId.isNullOrBlank()) {
                map["pkOpponentRoomId"] = opponentRoomId.take(128)
            }
            db.collection("liveRooms").document(roomId).update(map).await()
        }
    }

    suspend fun endPkBattle(roomId: String): Result<Unit> {
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            db.collection("liveRooms").document(roomId).update(
                mapOf(
                    "pkActive" to false,
                    "pkStartedAtMillis" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    fun observePkInvitations(limit: Long = 60L): Flow<List<PkInvitation>> = callbackFlow {
        val path = "pkInvitations"
        val reg = db.collection("pkInvitations")
            .limit(limit.coerceIn(10L, 120L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val cutoff = System.currentTimeMillis() - 10 * 60_000L
                val list = snap?.documents?.mapNotNull {
                    it.toObject(PkInvitation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.filter { it.createdAtMillis == 0L || it.createdAtMillis >= cutoff }
                    ?.sortedByDescending { it.createdAtMillis } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun startRandomPkSearch(
        fromRoom: LiveRoom,
        durationSeconds: Int = 180
    ): Result<PkInvitation> {
        val uid = requireUserId()
        val path = "pkInvitations"
        return safeCall(OperationType.CREATE, path) {
            val nowMs = System.currentTimeMillis()
            val freshCutoff = nowMs - 120_000L
            // Check if another live host is already searching for Random PK
            val waitingSnap = db.collection("pkInvitations")
                .whereEqualTo("mode", "random")
                .whereEqualTo("status", "searching")
                .limit(20)
                .get()
                .await()
            val matchDoc = waitingSnap.documents.firstOrNull { doc ->
                val fUid = doc.getString("fromUid") ?: ""
                val createdMs = doc.getLong("createdAtMillis") ?: 0L
                fUid.isNotBlank() && fUid != uid && createdMs >= freshCutoff
            }
            if (matchDoc != null) {
                val oppUid = matchDoc.getString("fromUid") ?: ""
                val oppName = matchDoc.getString("fromName") ?: "Live Host"
                val oppAvatar = matchDoc.getString("fromAvatar")
                val oppRoomId = matchDoc.getString("fromRoomId") ?: ""
                val dur = (matchDoc.getLong("durationSeconds") ?: durationSeconds.toLong()).toInt().coerceIn(60, 1800)
                matchDoc.reference.update(
                    mapOf(
                        "status" to "accepted",
                        "targetUid" to uid,
                        "targetName" to fromRoom.hostName.take(60),
                        "targetAvatar" to (fromRoom.coverUri?.take(248_000) ?: ""),
                        "targetRoomId" to fromRoom.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                PkInvitation(
                    id = matchDoc.id,
                    mode = "random",
                    status = "accepted",
                    fromUid = oppUid,
                    fromName = oppName,
                    fromAvatar = oppAvatar,
                    fromRoomId = oppRoomId,
                    targetUid = uid,
                    targetName = fromRoom.hostName,
                    targetAvatar = fromRoom.coverUri,
                    targetRoomId = fromRoom.id,
                    durationSeconds = dur,
                    createdAtMillis = nowMs
                )
            } else {
                val inviteId = "pkr_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                val data = mapOf<String, Any>(
                    "mode" to "random",
                    "status" to "searching",
                    "fromUid" to uid,
                    "fromName" to fromRoom.hostName.take(60),
                    "fromAvatar" to (fromRoom.coverUri?.take(248_000) ?: ""),
                    "fromRoomId" to fromRoom.id,
                    "targetUid" to "",
                    "targetName" to "",
                    "targetAvatar" to "",
                    "targetRoomId" to "",
                    "durationSeconds" to durationSeconds.coerceIn(60, 1800),
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("pkInvitations").document(inviteId).set(data).await()
                PkInvitation(
                    id = inviteId,
                    mode = "random",
                    status = "searching",
                    fromUid = uid,
                    fromName = fromRoom.hostName,
                    fromAvatar = fromRoom.coverUri,
                    fromRoomId = fromRoom.id,
                    durationSeconds = durationSeconds.coerceIn(60, 1800),
                    createdAtMillis = nowMs
                )
            }
        }
    }

    suspend fun sendPkInvitation(
        fromRoom: LiveRoom,
        targetRoom: LiveRoom,
        mode: String = "friends",
        durationSeconds: Int = 180
    ): Result<PkInvitation> {
        val uid = requireUserId()
        val inviteId = "pki_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "pkInvitations/$inviteId"
        return safeCall(OperationType.CREATE, path) {
            val nowMs = System.currentTimeMillis()
            val cleanMode = if (mode in listOf("friends", "team")) mode else "friends"
            val data = mapOf<String, Any>(
                "mode" to cleanMode,
                "status" to "pending",
                "fromUid" to uid,
                "fromName" to fromRoom.hostName.take(60),
                "fromAvatar" to (fromRoom.coverUri?.take(248_000) ?: ""),
                "fromRoomId" to fromRoom.id,
                "targetUid" to targetRoom.hostUid,
                "targetName" to targetRoom.hostName.take(60),
                "targetAvatar" to (targetRoom.coverUri?.take(248_000) ?: ""),
                "targetRoomId" to targetRoom.id,
                "durationSeconds" to durationSeconds.coerceIn(60, 1800),
                "createdAtMillis" to nowMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("pkInvitations").document(inviteId).set(data).await()
            PkInvitation(
                id = inviteId,
                mode = cleanMode,
                status = "pending",
                fromUid = uid,
                fromName = fromRoom.hostName,
                fromAvatar = fromRoom.coverUri,
                fromRoomId = fromRoom.id,
                targetUid = targetRoom.hostUid,
                targetName = targetRoom.hostName,
                targetAvatar = targetRoom.coverUri,
                targetRoomId = targetRoom.id,
                durationSeconds = durationSeconds.coerceIn(60, 1800),
                createdAtMillis = nowMs
            )
        }
    }

    suspend fun updatePkInvitationStatus(inviteId: String, status: String): Result<Unit> {
        val path = "pkInvitations/$inviteId"
        return safeCall(OperationType.UPDATE, path) {
            db.collection("pkInvitations").document(inviteId).update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun boostPkScore(roomId: String, forHost: Boolean, delta: Int): Result<Unit> {
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            val docRef = db.collection("liveRooms").document(roomId)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) return@runTransaction null
                val key = if (forHost) "pkScoreHost" else "pkScoreOpponent"
                val cur = (snap.getLong(key) ?: 0L).toInt()
                tx.update(
                    docRef,
                    mapOf(
                        key to (cur + delta).coerceAtLeast(0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
        }
    }

    suspend fun incrementWishProgress(roomId: String, delta: Int): Result<Unit> {
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            val docRef = db.collection("liveRooms").document(roomId)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) return@runTransaction null
                val curWish = (snap.getLong("wishProgress") ?: 0L).toInt()
                val curPts = (snap.getLong("pointsEarned") ?: 0L).toInt()
                tx.update(
                    docRef,
                    mapOf(
                        "wishProgress" to (curWish + delta).coerceAtLeast(0),
                        "pointsEarned" to (curPts + delta).coerceAtLeast(0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
        }
    }

    suspend fun incrementGuardianCount(roomId: String): Result<Unit> {
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            val docRef = db.collection("liveRooms").document(roomId)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) return@runTransaction null
                val cur = (snap.getLong("guardianCount") ?: 0L).toInt()
                tx.update(
                    docRef,
                    mapOf(
                        "guardianCount" to (cur + 1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
        }
    }

    suspend fun adjustRoomViewerCount(roomId: String, delta: Int): Result<Unit> {
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            val docRef = db.collection("liveRooms").document(roomId)
            val txResult = runCatching {
                db.runTransaction { tx ->
                    val snap = tx.get(docRef)
                    if (!snap.exists()) return@runTransaction null
                    val status = snap.getString("status") ?: "ended"
                    if (!status.equals("live", ignoreCase = true)) return@runTransaction null
                    val cur = (snap.getLong("viewerCount") ?: 0L).toInt()
                    val next = (cur + delta).coerceAtLeast(0)
                    tx.update(
                        docRef,
                        mapOf(
                            "viewerCount" to next,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    null
                }.await()
            }
            if (txResult.isFailure && delta > 0) {
                // Contention-free atomic fallback when multiple viewers join simultaneously
                docRef.update(
                    mapOf(
                        "viewerCount" to FieldValue.increment(delta.toLong()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                txResult.getOrThrow()
            }
        }
    }

    /** Registers or heartbeats a real-time active viewer inside `liveRooms/{roomId}/viewers/{uid}`. */
    suspend fun upsertRoomViewerPresence(
        roomId: String,
        profile: UserProfile,
        joinedAtMillis: Long = System.currentTimeMillis()
    ): Result<Unit> {
        val viewerUid = requireUserId()
        if (roomId.isBlank()) return Result.success(Unit)
        val path = "liveRooms/$roomId/viewers/$viewerUid"
        return safeCall(OperationType.UPDATE, path) {
            val nowMs = System.currentTimeMillis()
            val payload = mapOf<String, Any?>(
                "roomId" to roomId,
                "userId" to viewerUid,
                "displayName" to profile.displayName.trim().ifBlank { "Viewer" }.take(60),
                "lalaId" to profile.lalaId.trim().take(24),
                "avatarUri" to profile.avatarUri?.take(248_000)?.takeIf { it.isNotBlank() },
                "countryName" to (profile.countryName ?: profile.countryCode).trim().ifBlank { "Global" }.take(32),
                "userLevel" to maxOf(profile.userLevel, profile.wealthLevel).coerceIn(1, 300),
                "vipTier" to profile.vipTier.coerceIn(0, 10),
                "joinedAtMillis" to joinedAtMillis.coerceAtLeast(0L),
                "lastSeenAtMillis" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("liveRooms").document(roomId)
                .collection("viewers").document(viewerUid)
                .set(payload)
                .await()
        }
    }

    /** Removes a viewer's active presence doc immediately upon leaving or switching rooms. */
    suspend fun removeRoomViewerPresence(roomId: String, viewerUid: String = auth.currentUser?.uid.orEmpty()): Result<Unit> {
        if (roomId.isBlank() || viewerUid.isBlank()) return Result.success(Unit)
        val path = "liveRooms/$roomId/viewers/$viewerUid"
        return safeCall(OperationType.DELETE, path) {
            db.collection("liveRooms").document(roomId)
                .collection("viewers").document(viewerUid)
                .delete()
                .await()
        }
    }

    /** Streams currently active viewers watching `liveRooms/{roomId}` in real time. */
    fun observeRoomViewers(roomId: String, limit: Long = 150L): Flow<List<LiveRoomViewer>> = callbackFlow {
        if (roomId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val path = "liveRooms/$roomId/viewers"
        val reg = db.collection("liveRooms").document(roomId)
            .collection("viewers")
            .limit(limit.coerceIn(20L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val nowMs = System.currentTimeMillis()
                val viewers = snap?.documents
                    ?.mapNotNull {
                        it.toObject(LiveRoomViewer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }
                    ?.filter { viewer ->
                        viewer.userId.isNotBlank() && LiveRoomLifecycleEngine.isViewerPresenceFresh(
                            updatedAtMillis = viewer.updatedAt?.toDate()?.time ?: 0L,
                            lastSeenAtMillis = viewer.lastSeenAtMillis,
                            nowMillis = nowMs
                        )
                    }
                    ?.sortedWith(
                        compareByDescending<LiveRoomViewer> { it.vipTier }
                            .thenByDescending { it.userLevel }
                            .thenByDescending { it.joinedAtMillis }
                    )
                    ?: emptyList()
                trySend(viewers)
            }
        awaitClose { reg.remove() }
    }

    fun observeRoomMessages(roomId: String, limit: Long = 120L): Flow<List<LiveRoomMessage>> = callbackFlow {
        val path = "liveRooms/$roomId/messages"
        val reg = db.collection("liveRooms").document(roomId).collection("messages")
            .whereEqualTo("roomId", roomId)
            .limit(limit.coerceIn(20L, 250L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val msgs = snap?.documents?.mapNotNull {
                    it.toObject(LiveRoomMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE } ?: emptyList()
                trySend(msgs)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendRoomMessage(
        roomId: String,
        profile: UserProfile,
        text: String,
        type: String = "chat",
        giftName: String? = null,
        giftValue: Int? = null,
        stickerCode: String? = null,
        bubbleStyle: String? = null,
        isModerator: Boolean = false,
        entryEffectId: String? = null
    ): Result<Unit> {
        val uid = requireUserId()
        val msgId = "m_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "liveRooms/$roomId/messages/$msgId"
        return safeCall(OperationType.CREATE, path) {
            val data = mapOf<String, Any?>(
                "roomId" to roomId,
                "senderUid" to uid,
                "senderName" to profile.displayName.take(60),
                "senderLevel" to profile.userLevel.coerceIn(1, 100),
                "senderAvatarUri" to profile.avatarUri?.take(1024)?.takeIf { it.isNotBlank() },
                "senderVipTier" to profile.vipTier.coerceIn(0, 10),
                "senderFrameId" to profile.equippedFrameId?.take(64)?.takeIf { it.isNotBlank() },
                "senderAgencyBadge" to profile.agencyName?.take(32)?.takeIf { it.isNotBlank() },
                "senderIsModerator" to isModerator,
                "senderStreamingLevel" to profile.streamingLevel.coerceIn(1, 25),
                "entryEffectId" to entryEffectId?.take(64)?.takeIf { it.isNotBlank() },
                "type" to type,
                "text" to text.trim().take(300),
                "giftName" to giftName?.take(60),
                "giftValue" to giftValue,
                "stickerCode" to stickerCode?.take(40),
                "bubbleStyle" to bubbleStyle?.take(40),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("liveRooms").document(roomId).collection("messages").document(msgId).set(data).await()
        }
    }

    fun observeRoomSeats(roomId: String): Flow<List<LiveRoomSeat>> = callbackFlow {
        val path = "liveRooms/$roomId/seats"
        val reg = db.collection("liveRooms").document(roomId).collection("seats")
            .whereEqualTo("roomId", roomId)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val seats = snap?.documents?.mapNotNull {
                    it.toObject(LiveRoomSeat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedBy { it.seatNumber } ?: emptyList()
                trySend(seats)
            }
        awaitClose { reg.remove() }
    }

    suspend fun updateSeat(
        roomId: String,
        seatId: String,
        occupantUid: String?,
        occupantName: String?,
        muted: Boolean,
        locked: Boolean? = null,
        avatarUri: String? = null,
        videoEnabled: Boolean? = null,
        seatReaction: String? = null
    ): Result<Unit> {
        val path = "liveRooms/$roomId/seats/$seatId"
        return safeCall(OperationType.UPDATE, path) {
            val updates = mutableMapOf<String, Any>(
                "occupantUid" to (occupantUid ?: FieldValue.delete()),
                "occupantName" to (occupantName ?: FieldValue.delete()),
                "muted" to muted,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (locked != null) updates["locked"] = locked
            if (occupantUid == null) {
                updates["avatarUri"] = FieldValue.delete()
                updates["seatReaction"] = FieldValue.delete()
                updates["videoEnabled"] = false
            } else {
                if (!avatarUri.isNullOrBlank()) updates["avatarUri"] = avatarUri.take(248_000)
                if (videoEnabled != null) updates["videoEnabled"] = videoEnabled
                if (seatReaction != null) updates["seatReaction"] = seatReaction.take(40)
            }
            db.collection("liveRooms").document(roomId).collection("seats").document(seatId).update(updates).await()
        }
    }

    suspend fun setSeatReaction(roomId: String, seatId: String, reaction: String): Result<Unit> {
        val path = "liveRooms/$roomId/seats/$seatId"
        return safeCall(OperationType.UPDATE, path) {
            db.collection("liveRooms").document(roomId).collection("seats").document(seatId)
                .update(
                    mapOf(
                        "seatReaction" to reaction.take(40),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    suspend fun removeMicRequest(roomId: String, requestEntry: String): Result<Unit> {
        val path = "liveRooms/$roomId"
        return safeCall(OperationType.UPDATE, path) {
            db.collection("liveRooms").document(roomId).update(
                mapOf(
                    "micRequests" to FieldValue.arrayRemove(requestEntry),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    fun observePublicLiveEvents(limit: Long = 40L): Flow<List<LiveEvent>> = callbackFlow {
        val path = "liveEvents"
        val reg = db.collection("liveEvents")
            .whereEqualTo("visibility", "public")
            .limit(limit.coerceIn(10L, 100L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val events = snap?.documents?.mapNotNull {
                    it.toObject(LiveEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(events)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createLiveEvent(profile: UserProfile, title: String, category: String, scheduledLabel: String): Result<Unit> {
        val uid = requireUserId()
        val eventId = "evt_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "liveEvents/$eventId"
        return safeCall(OperationType.CREATE, path) {
            db.collection("liveEvents").document(eventId).set(
                mapOf(
                    "hostUid" to uid,
                    "hostName" to profile.displayName.take(60),
                    "title" to title.trim().take(100),
                    "category" to category.take(40),
                    "scheduledLabel" to scheduledLabel.trim().take(60),
                    "visibility" to "public",
                    "reminderCount" to 0,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    // --- 4. SQUARE SOCIAL FEED ---

    fun observePublicSquarePosts(limit: Long = 250L): Flow<List<SquarePost>> = callbackFlow {
        val path = "squarePosts"
        val reg = db.collection("squarePosts")
            .whereIn("visibility", listOf("public", "followers", "friends"))
            .limit(limit.coerceIn(20L, 300L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val posts = snap?.documents?.mapNotNull {
                    it.toObject(SquarePost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.filter { it.feedVersion >= 2 }
                    ?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(posts)
            }
        awaitClose { reg.remove() }
    }

    /** Direct server fetch of fresh Moments posts (feedVersion >= 2) for instant manual refresh. */
    suspend fun fetchFreshSquarePosts(limit: Long = 250L): Result<List<SquarePost>> =
        safeCall(OperationType.LIST, "squarePosts") {
            val query = db.collection("squarePosts")
                .whereIn("visibility", listOf("public", "followers", "friends"))
                .limit(limit.coerceIn(20L, 300L))
            val snap = runCatching {
                query.get(com.google.firebase.firestore.Source.SERVER).await()
            }.getOrElse {
                query.get().await()
            }
            snap.documents
                .mapNotNull { it.toObject(SquarePost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .filter { it.feedVersion >= 2 }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }

    /** Paginated loader for Moments posts beyond the live feed window. */
    suspend fun loadMorePublicSquarePosts(
        lastPostId: String? = null,
        pageSize: Long = 40L
    ): Result<List<SquarePost>> = safeCall(OperationType.LIST, "squarePosts") {
        var query = db.collection("squarePosts")
            .whereIn("visibility", listOf("public", "followers", "friends"))
            .limit(pageSize.coerceIn(10L, 80L))
        if (!lastPostId.isNullOrBlank()) {
            val anchor = db.collection("squarePosts").document(lastPostId).get().await()
            if (anchor.exists()) {
                query = query.startAfter(anchor)
            }
        }
        query.get().await().documents.mapNotNull {
            it.toObject(SquarePost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.filter { it.feedVersion >= 2 }
    }

    suspend fun createSquarePost(
        profile: UserProfile,
        content: String,
        topicTag: String?,
        mediaType: String = "text",
        visibility: String = "public"
    ): Result<Unit> {
        val uid = requireUserId()
        val postId = "post_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "squarePosts/$postId"
        return safeCall(OperationType.CREATE, path) {
            val cleanId = profile.lalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" }.take(24)
            val data = mapOf<String, Any?>(
                "authorUid" to uid,
                "authorName" to profile.displayName.take(60),
                "authorLalaId" to cleanId,
                "authorCountry" to (profile.countryName ?: profile.countryCode).take(32),
                "authorAvatarUri" to profile.avatarUri?.take(240000)?.takeIf { it.isNotBlank() },
                "authorGender" to profile.gender?.take(24)?.takeIf { it.isNotBlank() },
                "topicTag" to topicTag?.trim()?.take(40)?.takeIf { it.isNotEmpty() },
                "content" to content.trim().take(3000),
                "mediaType" to mediaType,
                "sharesCount" to 0,
                "likesCount" to 0,
                "commentsCount" to 0,
                "likedByUids" to emptyList<String>(),
                "sharedByUids" to emptyList<String>(),
                "giftsCount" to 0,
                "giftCoinsTotal" to 0,
                "visibility" to visibility,
                "feedVersion" to 2,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("squarePosts").document(postId).set(data).await()
        }
    }

    /** Enforces strictly max 1 like per unique account UID (Gmail) using an atomic Firestore transaction. */
    suspend fun toggleSquarePostLike(postId: String): Result<Boolean> {
        val uid = requireUserId()
        val path = "squarePosts/$postId"
        return safeCall(OperationType.UPDATE, path) {
            val docRef = db.collection("squarePosts").document(postId)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val existingList = (snap.get("likedByUids") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.distinct()
                    ?: emptyList()
                val nowLiked: Boolean
                val updatedList: List<String>
                if (uid in existingList) {
                    nowLiked = false
                    updatedList = existingList.filterNot { it == uid }
                } else {
                    nowLiked = true
                    updatedList = (existingList + uid).take(2000)
                }
                tx.update(
                    docRef,
                    mapOf(
                        "likedByUids" to updatedList,
                        "likesCount" to updatedList.size,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                nowLiked
            }.await()
        }
    }

    /** Enforces strictly max 1 counted share per unique account UID using an atomic Firestore transaction. */
    suspend fun recordUniquePostShare(postId: String): Result<Boolean> {
        val uid = requireUserId()
        val path = "squarePosts/$postId"
        return safeCall(OperationType.UPDATE, path) {
            val docRef = db.collection("squarePosts").document(postId)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val existingList = (snap.get("sharedByUids") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.distinct()
                    ?: emptyList()
                if (uid in existingList) {
                    return@runTransaction false
                }
                val updatedList = (existingList + uid).take(2000)
                tx.update(
                    docRef,
                    mapOf(
                        "sharedByUids" to updatedList,
                        "sharesCount" to updatedList.size,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                true
            }.await()
        }
    }

    suspend fun recordPostGift(postId: String, quantity: Int, totalCoins: Int): Result<Unit> {
        val path = "squarePosts/$postId"
        return safeCall(OperationType.UPDATE, path) {
            val docRef = db.collection("squarePosts").document(postId)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val curGifts = (snap.getLong("giftsCount") ?: 0L).toInt()
                val curCoins = (snap.getLong("giftCoinsTotal") ?: 0L).toInt()
                tx.update(
                    docRef,
                    mapOf(
                        "giftsCount" to (curGifts + quantity.coerceAtLeast(1)),
                        "giftCoinsTotal" to (curCoins + totalCoins.coerceAtLeast(0)),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
        }
    }

    suspend fun deleteSquarePost(postId: String): Result<Unit> {
        val path = "squarePosts/$postId"
        return safeCall(OperationType.DELETE, path) {
            db.collection("squarePosts").document(postId).delete().await()
        }
    }

    fun observeSquareComments(postId: String, limit: Long = 100L): Flow<List<SquareComment>> = callbackFlow {
        val path = "squarePosts/$postId/comments"
        val reg = db.collection("squarePosts").document(postId).collection("comments")
            .whereEqualTo("postId", postId)
            .limit(limit.coerceIn(10L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(SquareComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun addSquareComment(postId: String, profile: UserProfile, text: String, currentCount: Int): Result<Unit> {
        val uid = requireUserId()
        val commentId = "c_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "squarePosts/$postId/comments/$commentId"
        return safeCall(OperationType.CREATE, path) {
            val postRef = db.collection("squarePosts").document(postId)
            postRef.collection("comments").document(commentId).set(
                mapOf(
                    "postId" to postId,
                    "authorUid" to uid,
                    "authorName" to profile.displayName.take(60),
                    "text" to text.trim().take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            postRef.update(
                mapOf(
                    "commentsCount" to (currentCount + 1),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    // --- 5. PRIVATE CONVERSATIONS & DIRECT MESSAGES ---

    fun observeConversations(uid: String, limit: Long = 60L): Flow<List<Conversation>> = callbackFlow {
        val path = "conversations"
        val reg = db.collection("conversations")
            .whereArrayContains("participantUids", uid)
            .limit(limit.coerceIn(10L, 120L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val inboxClearMs = chatClearPrefs.getLong("inbox_cleared_at_$uid", 0L)
                val list = snap?.documents?.mapNotNull {
                    it.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.filter { conv ->
                    val updatedMs = conv.updatedAt?.toDate()?.time ?: 0L
                    val convClearMs = maxOf(inboxClearMs, chatClearPrefs.getLong("chat_cleared_at_${uid}_${conv.id}", 0L))
                    if (convClearMs > 0L && updatedMs > 0L && updatedMs <= convClearMs && conv.lastMessage.isBlank()) {
                        false
                    } else if (inboxClearMs > 0L && updatedMs > 0L && updatedMs <= inboxClearMs) {
                        false
                    } else {
                        true
                    }
                }?.sortedByDescending { it.updatedAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createOrOpenConversation(
        peerUid: String,
        peerName: String,
        peerLalaId: String?,
        initialMessage: String = ""
    ): Result<String> {
        val uid = requireUserId()
        val cleanPeerUid = peerUid.trim()
        if (cleanPeerUid.isBlank() || cleanPeerUid == uid || cleanPeerUid.startsWith("peer_")) {
            return Result.failure(IllegalArgumentException("Cannot message this user ID."))
        }
        if (isBlockedBetween(uid, cleanPeerUid)) {
            return Result.failure(IllegalStateException("Messaging unavailable: user is in Blacklist."))
        }
        val sortedPair = listOf(uid, cleanPeerUid).sorted()
        val deterministicConvId = "dm_${sortedPair[0]}_${sortedPair[1]}".take(120)
        val path = "conversations/$deterministicConvId"
        val trimmedInitial = initialMessage.trim()
        return safeCall(OperationType.CREATE, path) {
            // Check if a deterministic 1-on-1 thread already exists first
            val detRef = db.collection("conversations").document(deterministicConvId)
            val detSnap = runCatching { detRef.get().await() }.getOrNull()
            val targetConvId: String
            val targetConvRef = if (detSnap != null && detSnap.exists()) {
                targetConvId = deterministicConvId
                detRef
            } else {
                // Also check if a legacy conv_<uuid> thread already exists between these two real users
                val existingLegacy = runCatching {
                    db.collection("conversations")
                        .whereArrayContains("participantUids", uid)
                        .limit(80L)
                        .get()
                        .await()
                        .documents
                        .firstOrNull { doc ->
                            val isGrp = doc.getBoolean("isGroup") == true
                            @Suppress("UNCHECKED_CAST")
                            val pUids = (doc.get("participantUids") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                            !isGrp && pUids.size == 2 && pUids.contains(cleanPeerUid)
                        }
                }.getOrNull()

                if (existingLegacy != null) {
                    targetConvId = existingLegacy.id
                    existingLegacy.reference
                } else {
                    targetConvId = deterministicConvId
                    val data = mapOf<String, Any?>(
                        "participantUids" to sortedPair,
                        "peerName" to peerName.trim().ifBlank { "Lala User" }.take(60),
                        "peerLalaId" to peerLalaId?.trim()?.take(24)?.takeIf { it.isNotEmpty() },
                        "isGroup" to false,
                        "lastMessage" to trimmedInitial.take(500),
                        "lastSenderUid" to if (trimmedInitial.isNotBlank()) uid else null,
                        "lastReadBy" to listOf(uid),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null }
                    detRef.set(data).await()
                    detRef
                }
            }

            if (trimmedInitial.isNotBlank()) {
                val msgId = "dm_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                val batch = db.batch()
                batch.set(
                    targetConvRef.collection("messages").document(msgId),
                    mapOf(
                        "convId" to targetConvId,
                        "participantUids" to sortedPair,
                        "senderUid" to uid,
                        "senderName" to (auth.currentUser?.displayName?.ifBlank { "Creator" } ?: "Creator").take(60),
                        "text" to trimmedInitial.take(1000),
                        "msgType" to "text",
                        "deliveryStatus" to "sent",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    targetConvRef,
                    mapOf(
                        "lastMessage" to trimmedInitial.take(500),
                        "lastSenderUid" to uid,
                        "lastReadBy" to listOf(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
            }
            targetConvId
        }
    }

    suspend fun createGroupConversation(
        groupName: String,
        memberProfiles: List<PublicProfile>,
        myProfile: UserProfile
    ): Result<String> {
        val uid = requireUserId()
        val participants = (listOf(uid) + memberProfiles.map { it.userId }).distinct().take(50)
        if (participants.size < 2) {
            return Result.failure(IllegalArgumentException("Select at least 1 member to create a group"))
        }
        val convId = "grp_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "conversations/$convId"
        val cleanName = groupName.trim().ifBlank { "Lala Live Group" }.take(60)
        return safeCall(OperationType.CREATE, path) {
            val convRef = db.collection("conversations").document(convId)
            convRef.set(
                mapOf(
                    "participantUids" to participants,
                    "peerName" to cleanName,
                    "peerLalaId" to "GROUP • ${participants.size}",
                    "isGroup" to true,
                    "lastMessage" to "",
                    "lastReadBy" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            convId
        }
    }

    suspend fun clearConversationChat(convId: String): Result<Unit> {
        val uid = requireUserId()
        val cleanConvId = convId.trim()
        if (cleanConvId.isBlank()) return Result.success(Unit)
        val nowMs = System.currentTimeMillis()
        markChatClearedNow(uid, cleanConvId, nowMs)
        val path = "conversations/$cleanConvId/messages"
        return safeCall(OperationType.DELETE, path) {
            val convRef = db.collection("conversations").document(cleanConvId)
            val myMsgs = runCatching {
                convRef.collection("messages")
                    .whereEqualTo("senderUid", uid)
                    .limit(150L)
                    .get()
                    .await()
                    .documents
            }.getOrDefault(emptyList())
            myMsgs.chunked(400).forEach { chunk ->
                runCatching {
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            runCatching {
                convRef.update(
                    mapOf(
                        "lastMessage" to "",
                        "lastReadBy" to FieldValue.arrayUnion(uid)
                    )
                ).await()
            }
        }
    }

    suspend fun deleteConversations(convIds: List<String>): Result<Int> {
        if (convIds.isEmpty()) return Result.success(0)
        val uid = requireUserId()
        val nowMs = System.currentTimeMillis()
        val path = "conversations"
        return safeCall(OperationType.DELETE, path) {
            var count = 0
            convIds.distinct().forEach { id ->
                markChatClearedNow(uid, id, nowMs)
                runCatching {
                    val convRef = db.collection("conversations").document(id)
                    val myMsgs = runCatching {
                        convRef.collection("messages")
                            .whereEqualTo("senderUid", uid)
                            .limit(150L)
                            .get()
                            .await()
                            .documents
                    }.getOrDefault(emptyList())
                    myMsgs.chunked(400).forEach { chunk ->
                        runCatching {
                            val batch = db.batch()
                            chunk.forEach { batch.delete(it.reference) }
                            batch.commit().await()
                        }
                    }
                    convRef.delete().await()
                    count++
                }
            }
            count
        }
    }

    suspend fun markConversationsRead(convIds: List<String>): Result<Unit> {
        if (convIds.isEmpty()) return Result.success(Unit)
        val uid = requireUserId()
        val path = "conversations"
        return safeCall(OperationType.UPDATE, path) {
            convIds.distinct().forEach { id ->
                runCatching {
                    db.collection("conversations").document(id).update(
                        mapOf(
                            "lastReadBy" to FieldValue.arrayUnion(uid),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
        }
    }

    fun observeDirectMessages(convId: String, uid: String, limit: Long = 100L): Flow<List<DirectMessage>> = callbackFlow {
        val path = "conversations/$convId/messages"
        val reg = db.collection("conversations").document(convId).collection("messages")
            .whereArrayContains("participantUids", uid)
            .limit(limit.coerceIn(20L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val clearedAtMs = getChatClearedAtMillis(uid, convId)
                val raw = snap?.documents?.mapNotNull {
                    it.toObject(DirectMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.filter { msg ->
                    if (clearedAtMs <= 0L) true
                    else {
                        val createdMs = msg.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                        createdMs > clearedAtMs
                    }
                } ?: emptyList()
                // Phase 9: Remove unnecessary system messages & deduplicate by ID inside normal chat threads
                val cleaned = com.example.data.chat.ChatDeliveryStateMachine.filterUserVisibleChatMessages(raw)
                trySend(cleaned)
            }
        awaitClose { reg.remove() }
    }

    suspend fun sendDirectMessage(
        conversation: Conversation,
        profile: UserProfile,
        text: String,
        msgType: String = "text"
    ): Result<Unit> {
        val uid = requireUserId()
        val trimmedText = text.trim()
        if (trimmedText.isEmpty()) return Result.success(Unit)
        val participants = conversation.participantUids.filter { it.isNotBlank() }.distinct()
        if (participants.size < 2 || uid !in participants) {
            return Result.failure(IllegalArgumentException("Invalid conversation participants."))
        }
        if (!conversation.isGroup) {
            val peerUid = participants.firstOrNull { it != uid }.orEmpty()
            if (peerUid.isNotBlank() && isBlockedBetween(uid, peerUid)) {
                return Result.failure(IllegalStateException("Message blocked: one of you is in Blacklist."))
            }
        }
        // Never allow system message types into normal user-to-user chat conversations
        val safeMsgType = msgType.trim().lowercase().takeIf {
            it in setOf("text", "image", "video", "voice", "sticker")
        } ?: "text"
        val msgId = "dm_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "conversations/${conversation.id}/messages/$msgId"
        return safeCall(OperationType.CREATE, path) {
            val convRef = db.collection("conversations").document(conversation.id)
            val convSnap = runCatching { convRef.get().await() }.getOrNull()
            if (convSnap == null || !convSnap.exists()) {
                val initData = mapOf<String, Any?>(
                    "participantUids" to participants,
                    "peerName" to conversation.peerName.trim().ifBlank { "Lala User" }.take(60),
                    "peerLalaId" to conversation.peerLalaId?.trim()?.take(24)?.takeIf { it.isNotEmpty() },
                    "isGroup" to conversation.isGroup,
                    "lastMessage" to trimmedText.take(500),
                    "lastSenderUid" to uid,
                    "lastReadBy" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                convRef.set(initData).await()
            }
            val batch = db.batch()
            batch.set(
                convRef.collection("messages").document(msgId),
                mapOf(
                    "convId" to conversation.id,
                    "participantUids" to participants,
                    "senderUid" to uid,
                    "senderName" to profile.displayName.ifBlank { "Creator" }.take(60),
                    "text" to trimmedText.take(1000),
                    "msgType" to safeMsgType,
                    "deliveryStatus" to "sent",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                convRef,
                mapOf(
                    "lastMessage" to trimmedText.take(500),
                    "lastSenderUid" to uid,
                    "lastReadBy" to listOf(uid),
                    "typingUids" to FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
        }
    }

    // --- 6. AGENT & AGENCY SYSTEM ---

    fun observeMyAgentProfile(uid: String): Flow<AgentProfile?> = callbackFlow {
        val path = "agents/$uid"
        val reg = db.collection("agents").document(uid)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, path)
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snap?.toObject(AgentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
        awaitClose { reg.remove() }
    }

    fun observeApprovedAgents(limit: Long = 80L): Flow<List<AgentProfile>> = callbackFlow {
        val path = "agents"
        val safeLimit = limit.coerceIn(10L, 150L)
        val query = if (isCurrentUserCeo()) {
            db.collection("agents").limit(safeLimit)
        } else {
            db.collection("agents").whereEqualTo("status", "approved").limit(safeLimit)
        }
        val reg = query.addSnapshotListener { snap, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, path)
                close(error)
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(AgentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }?.sortedByDescending { it.accumulatedEarnings } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    suspend fun applyAsAgent(agencyName: String, country: String): Result<Unit> {
        val uid = requireUserId()
        val path = "agents/$uid"
        return safeCall(OperationType.CREATE, path) {
            val code = "AG${abs(uid.hashCode()).toString().take(6)}"
            val initialStatus = if (isCurrentUserCeo()) "approved" else "pending"
            db.collection("agents").document(uid).set(
                mapOf(
                    "agentUid" to uid,
                    "agencyName" to agencyName.trim().take(80),
                    "country" to country.trim().take(40),
                    "agentLevel" to "D",
                    "commissionRate" to 8,
                    "inviteCode" to code,
                    "status" to initialStatus,
                    "hostCount" to 0,
                    "subAgentCount" to 0,
                    "earnedToday" to 0,
                    "accumulatedEarnings" to 0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("users").document(uid).update(
                mapOf(
                    "agencyName" to agencyName.trim().take(80),
                    "agentActive" to (initialStatus == "approved"),
                    "agentLevel" to "D",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun reviewAgentAsCeo(agentUid: String, newStatus: String, level: String = "D"): Result<Unit> {
        val path = "agents/$agentUid"
        return safeCall(OperationType.UPDATE, path) {
            db.collection("agents").document(agentUid).update(
                mapOf(
                    "status" to newStatus,
                    "agentLevel" to level,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    fun observeHostApplications(agentUid: String, limit: Long = 80L): Flow<List<HostApplication>> = callbackFlow {
        val path = "agents/$agentUid/hostApplications"
        val reg = db.collection("agents").document(agentUid).collection("hostApplications")
            .limit(limit.coerceIn(10L, 150L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(HostApplication::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createHostApplication(
        agentUid: String,
        hostName: String,
        hostLalaId: String,
        requestType: String = "join"
    ): Result<Unit> {
        val uid = requireUserId()
        val appId = "ha_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "agents/$agentUid/hostApplications/$appId"
        return safeCall(OperationType.CREATE, path) {
            db.collection("agents").document(agentUid).collection("hostApplications").document(appId).set(
                mapOf(
                    "agentUid" to agentUid,
                    "hostUid" to uid,
                    "hostName" to hostName.trim().take(60),
                    "hostLalaId" to hostLalaId.trim().take(24),
                    "requestType" to requestType,
                    "status" to "pending",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun updateHostApplicationStatus(agentUid: String, appId: String, status: String): Result<Unit> {
        val path = "agents/$agentUid/hostApplications/$appId"
        return safeCall(OperationType.UPDATE, path) {
            db.collection("agents").document(agentUid).collection("hostApplications").document(appId).update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    // --- 7. HELP CENTER, DRAFTS, SUPPORT TICKETS & CEO ROUTING ---

    fun observeSupportDraft(uid: String): Flow<SupportDraft?> = callbackFlow {
        val path = "users/$uid/supportDrafts/current"
        val reg = db.collection("users").document(uid).collection("supportDrafts").document("current")
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, path)
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snap?.toObject(SupportDraft::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
            }
        awaitClose { reg.remove() }
    }

    suspend fun saveSupportDraft(
        category: String,
        issueDetail: String?,
        description: String,
        reportedUserId: String?
    ): Result<Unit> {
        val uid = requireUserId()
        val path = "users/$uid/supportDrafts/current"
        return safeCall(OperationType.WRITE, path) {
            val data = mapOf<String, Any?>(
                "userId" to uid,
                "category" to category.take(60),
                "issueDetail" to issueDetail?.take(80)?.takeIf { it.isNotBlank() },
                "description" to description.take(250),
                "reportedUserId" to reportedUserId?.take(40)?.takeIf { it.isNotBlank() },
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("users").document(uid).collection("supportDrafts").document("current")
                .set(data, SetOptions.merge()).await()
        }
    }

    suspend fun clearSupportDraft(): Result<Unit> {
        val uid = requireUserId()
        val path = "users/$uid/supportDrafts/current"
        return safeCall(OperationType.DELETE, path) {
            db.collection("users").document(uid).collection("supportDrafts").document("current").delete().await()
        }
    }

    fun observeMySupportTickets(uid: String, limit: Long = 60L): Flow<List<SupportTicket>> = callbackFlow {
        val path = "supportTickets"
        val reg = db.collection("supportTickets")
            .whereEqualTo("userId", uid)
            .limit(limit.coerceIn(10L, 120L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(SupportTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.updatedAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllSupportTicketsForCeo(limit: Long = 100L): Flow<List<SupportTicket>> = callbackFlow {
        if (!isCurrentUserCeo()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val path = "supportTickets"
        val reg = db.collection("supportTickets")
            .limit(limit.coerceIn(10L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(SupportTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.updatedAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun createSupportTicket(
        profile: UserProfile,
        category: String,
        issueDetail: String,
        description: String,
        reportedUserId: String?,
        assigneeRole: String = "ceo"
    ): Result<SupportTicket> {
        val uid = requireUserId()
        val resolvedAssignee = if (assigneeRole == "customer_support") "customer_support" else "ceo"
        val ticketId = "tkt_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val ticketNumber = if (resolvedAssignee == "customer_support") {
            "CS-${(100000..999999).random()}"
        } else {
            "LL-${(100000..999999).random()}"
        }
        val path = "supportTickets/$ticketId"
        return safeCall(OperationType.CREATE, path) {
            val priority = if (category == "Report Complaints") "urgent" else "normal"
            val data = mapOf<String, Any?>(
                "userId" to uid,
                "userName" to profile.displayName.take(60),
                "userLalaId" to profile.lalaId.take(24),
                "ticketNumber" to ticketNumber,
                "category" to category,
                "issueDetail" to issueDetail.take(80),
                "description" to description.trim().take(250),
                "reportedUserId" to reportedUserId?.trim()?.take(40)?.takeIf { it.isNotEmpty() },
                "priority" to priority,
                "status" to "pending",
                "assigneeRole" to resolvedAssignee,
                "lastMessage" to description.trim().take(500),
                "unreadForUser" to false,
                "unreadForStaff" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val ticketRef = db.collection("supportTickets").document(ticketId)
            ticketRef.set(data).await()

            val firstMsgId = "sm_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            ticketRef.collection("messages").document(firstMsgId).set(
                mapOf(
                    "ticketId" to ticketId,
                    "ticketOwnerUid" to uid,
                    "senderUid" to uid,
                    "senderName" to profile.displayName.take(60),
                    "senderType" to "user",
                    "text" to description.trim().take(1000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Clear draft after submission
            runCatching { clearSupportDraft() }

            SupportTicket(
                id = ticketId,
                userId = uid,
                userName = profile.displayName,
                userLalaId = profile.lalaId,
                ticketNumber = ticketNumber,
                category = category,
                issueDetail = issueDetail,
                description = description,
                priority = priority,
                status = "pending",
                assigneeRole = resolvedAssignee,
                lastMessage = description
            )
        }
    }

    fun observeSupportMessages(ticketId: String, ticketOwnerUid: String, limit: Long = 100L): Flow<List<SupportMessage>> = callbackFlow {
        val path = "supportTickets/$ticketId/messages"
        val safeLimit = limit.coerceIn(20L, 200L)
        val query = if (isCurrentUserCeo()) {
            db.collection("supportTickets").document(ticketId).collection("messages").limit(safeLimit)
        } else {
            db.collection("supportTickets").document(ticketId).collection("messages")
                .whereEqualTo("ticketOwnerUid", ticketOwnerUid)
                .limit(safeLimit)
        }
        val reg = query.addSnapshotListener { snap, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, path)
                close(error)
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(SupportMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }?.sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    suspend fun sendSupportMessage(
        ticket: SupportTicket,
        profile: UserProfile,
        text: String,
        asCeo: Boolean
    ): Result<Unit> {
        val uid = requireUserId()
        val msgId = "sm_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "supportTickets/${ticket.id}/messages/$msgId"
        return safeCall(OperationType.CREATE, path) {
            val ticketRef = db.collection("supportTickets").document(ticket.id)
            ticketRef.collection("messages").document(msgId).set(
                mapOf(
                    "ticketId" to ticket.id,
                    "ticketOwnerUid" to ticket.userId,
                    "senderUid" to uid,
                    "senderName" to if (asCeo) "CEO Support Desk" else profile.displayName.take(60),
                    "senderType" to if (asCeo) "ceo_support" else "user",
                    "text" to text.trim().take(1000),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            ticketRef.update(
                mapOf(
                    "status" to if (asCeo) "waiting_user" else "pending",
                    "lastMessage" to text.trim().take(500),
                    "unreadForUser" to asCeo,
                    "unreadForStaff" to !asCeo,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun updateTicketStatusOrRating(
        ticketId: String,
        status: String,
        ratingStars: Int? = null,
        ratingComment: String? = null
    ): Result<Unit> {
        val path = "supportTickets/$ticketId"
        return safeCall(OperationType.UPDATE, path) {
            val updates = mutableMapOf<String, Any>(
                "status" to status,
                "unreadForUser" to false,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ratingStars?.let { updates["ratingStars"] = it.coerceIn(1, 5) }
            ratingComment?.takeIf { it.isNotBlank() }?.let { updates["ratingComment"] = it.trim().take(300) }
            db.collection("supportTickets").document(ticketId).update(updates).await()
        }
    }

    // --- 8. WITHDRAWALS & SAFETY REPORTS ---

    fun observeWithdrawalRequests(uid: String, allForCeo: Boolean = false, limit: Long = 100L): Flow<List<WithdrawalRequest>> = callbackFlow {
        val path = "withdrawalRequests"
        val safeLimit = limit.coerceIn(10L, 200L)
        val query = if (allForCeo && isCurrentUserCeo()) {
            db.collection("withdrawalRequests").limit(safeLimit)
        } else {
            db.collection("withdrawalRequests").whereEqualTo("userId", uid).limit(safeLimit)
        }
        val reg = query.addSnapshotListener { snap, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, path)
                close(error)
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(WithdrawalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    /**
     * Atomically debits withdrawal diamonds/points from users/{uid} (withdrawalDiamonds & rewardPointsBalance
     * in lockstep first, then pointsBalance), increments pendingWithdrawalDiamonds, creates the
     * withdrawalRequests record, and writes immutable walletTransactions + coinEconomyLedger entries.
     */
    suspend fun submitWithdrawalRequestAtomic(
        profile: UserProfile,
        amountPoints: Long,
        payoutMethod: String,
        accountHint: String,
        minWithdrawalPoints: Long = 1000L,
        idempotencyKey: String? = null
    ): Result<Unit> {
        val uid = requireUserId()
        val cleanKey = idempotencyKey?.trim()?.replace(Regex("[^a-zA-Z0-9_-]"), "")?.take(48)
        val reqId = if (!cleanKey.isNullOrBlank()) "wd_$cleanKey" else "wd_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val nowMs = System.currentTimeMillis()
        val path = "withdrawalRequests/$reqId"
        return safeCall(OperationType.CREATE, path) {
            val userRef = db.collection("users").document(uid)
            val reqRef = db.collection("withdrawalRequests").document(reqId)
            val txRef = userRef.collection("walletTransactions").document(reqId)
            val economyLedgerRef = db.collection("coinEconomyLedger").document(reqId)
            db.runTransaction { tx ->
                if (tx.get(reqRef).exists()) {
                    throw IllegalStateException("Withdrawal request $reqId was already submitted.")
                }
                val userSnap = tx.get(userRef)
                com.example.data.security.OwnerFinancialSecurityRepository.assertUserSnapshotNotRestricted(
                    snap = userSnap,
                    operation = com.example.data.security.FinancialOperationType.DIAMOND_WITHDRAW
                )
                val curPoints = (userSnap.getLong("pointsBalance") ?: 0L).coerceAtLeast(0L)
                val curReward = (userSnap.getLong("rewardPointsBalance") ?: 0L).coerceAtLeast(0L)
                val curWithdrawalDiamonds = (userSnap.getLong("withdrawalDiamonds") ?: curReward).coerceAtLeast(0L)
                val curPending = (userSnap.getLong("pendingWithdrawalDiamonds") ?: 0L).coerceAtLeast(0L)
                val prevAvailable = maxOf(curReward, curWithdrawalDiamonds) + curPoints

                val debit = WalletEconomyCalculator.computePointsDebitLong(
                    pointsBalance = curPoints,
                    rewardPointsBalance = curReward,
                    withdrawalDiamonds = curWithdrawalDiamonds,
                    debitAmount = amountPoints,
                    minimumAllowed = minWithdrawalPoints
                ).getOrElse { throw it }

                tx.update(
                    userRef,
                    mapOf(
                        "pointsBalance" to debit.newPointsBalance,
                        "rewardPointsBalance" to debit.newRewardPointsBalance,
                        "withdrawalDiamonds" to debit.newWithdrawalDiamonds,
                        "pendingWithdrawalDiamonds" to (curPending + amountPoints),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    reqRef,
                    mapOf(
                        "userId" to uid,
                        "userName" to profile.displayName.take(60),
                        "amountPoints" to amountPoints,
                        "payoutMethod" to payoutMethod.take(60),
                        "accountHint" to accountHint.trim().take(80),
                        "status" to "pending",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    economyLedgerRef,
                    WalletEconomyCalculator.buildEconomyLedgerPayload(
                        txId = reqId,
                        senderUid = uid,
                        senderName = profile.displayName,
                        receiverUid = uid,
                        receiverName = profile.displayName,
                        transactionType = "withdrawal_submit",
                        diamondAmount = amountPoints,
                        previousBalance = prevAvailable,
                        newBalance = debit.totalRemainingPoints,
                        currency = "DIAMONDS",
                        status = "pending",
                        note = "Withdrawal via $payoutMethod (${accountHint.trim().take(32)})",
                        createdAtMillis = nowMs,
                        serverTimestampValue = FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "type" to "withdrawal",
                        "direction" to "expense",
                        "title" to "Diamond Withdrawal Request ($payoutMethod)".take(120),
                        "accountType" to "Points",
                        "targetId" to reqId,
                        "amount" to amountPoints,
                        "balanceAfter" to debit.totalRemainingPoints,
                        "status" to "pending",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()

            com.example.data.payroll.PayrollRepository.publishPayrollOrderWithDb(
                db = db,
                withdrawalRequestId = reqId,
                hostUid = uid,
                hostName = profile.displayName,
                hostLalaId = profile.lalaId,
                countryCode = profile.countryCode.orEmpty(),
                countryName = profile.boundWithdrawalCountry.orEmpty().ifBlank { profile.countryName.orEmpty() },
                payoutMethod = payoutMethod,
                accountHolderName = profile.boundWithdrawalHolder.orEmpty().ifBlank { profile.displayName },
                accountNumber = accountHint.trim(),
                grossGems = amountPoints
            )
        }
    }

    suspend fun submitWithdrawalRequest(
        profile: UserProfile,
        amountPoints: Long,
        payoutMethod: String,
        accountHint: String
    ): Result<Unit> = submitWithdrawalRequestAtomic(profile, amountPoints, payoutMethod, accountHint)

    /**
     * Atomically reviews a withdrawal request as CEO. Prevents double-payout or double-refund,
     * updates pendingWithdrawalDiamonds, automatically refunds withdrawalDiamonds/rewardPointsBalance if rejected,
     * and writes an immutable entry to `coinEconomyLedger`.
     */
    suspend fun reviewWithdrawalAsCeo(requestId: String, status: String): Result<Unit> {
        val actorUid = requireUserId()
        val nowMs = System.currentTimeMillis()
        val path = "withdrawalRequests/$requestId"
        return safeCall(OperationType.UPDATE, path) {
            val reqRef = db.collection("withdrawalRequests").document(requestId)
            val economyTxId = "wdrev_${requestId}_${status}".take(120)
            val economyLedgerRef = db.collection("coinEconomyLedger").document(economyTxId)
            db.runTransaction { tx ->
                val reqSnap = tx.get(reqRef)
                if (!reqSnap.exists()) throw IllegalStateException("Withdrawal request not found.")
                val currentStatus = reqSnap.getString("status") ?: "pending"
                if (currentStatus == "paid" || currentStatus == "rejected") {
                    throw IllegalStateException("Withdrawal already finalized ($currentStatus).")
                }
                val targetUid = reqSnap.getString("userId").orEmpty()
                val targetName = reqSnap.getString("userName") ?: "Host"
                val payoutMethod = reqSnap.getString("payoutMethod") ?: "Payout"
                val amountPoints = (reqSnap.getLong("amountPoints") ?: 0L).coerceAtLeast(0L)
                var prevBal = 0L
                var newBal = 0L

                if (targetUid.isNotBlank() && amountPoints > 0L && (status == "paid" || status == "rejected")) {
                    val userRef = db.collection("users").document(targetUid)
                    val userSnap = tx.get(userRef)
                    val curPts = (userSnap.getLong("pointsBalance") ?: 0L).coerceAtLeast(0L)
                    val curReward = (userSnap.getLong("rewardPointsBalance") ?: 0L).coerceAtLeast(0L)
                    val curWd = (userSnap.getLong("withdrawalDiamonds") ?: curReward).coerceAtLeast(0L)
                    val curPending = (userSnap.getLong("pendingWithdrawalDiamonds") ?: 0L).coerceAtLeast(0L)
                    val nextPending = (curPending - amountPoints).coerceAtLeast(0L)

                    if (status == "rejected") {
                        prevBal = curWd
                        val refundedWd = curWd + amountPoints
                        val refundedReward = curReward + amountPoints
                        newBal = refundedWd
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
                            userRef.collection("walletTransactions").document("wdr_$requestId"),
                            mapOf(
                                "userId" to targetUid,
                                "type" to "withdrawal",
                                "direction" to "gain",
                                "title" to "Withdrawal Diamonds Refunded",
                                "accountType" to "Points",
                                "targetId" to requestId,
                                "amount" to amountPoints,
                                "balanceAfter" to (curPts + refundedWd),
                                "status" to "completed",
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else if (status == "paid") {
                        prevBal = curPending
                        newBal = nextPending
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
                        "status" to status,
                        "approvedByUid" to actorUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (targetUid.isNotBlank() && amountPoints > 0L) {
                    val ledgerType = when (status) {
                        "approved" -> "withdrawal_approved"
                        "paid" -> "withdrawal_paid"
                        else -> "withdrawal_rejected_refund"
                    }
                    tx.set(
                        economyLedgerRef,
                        WalletEconomyCalculator.buildEconomyLedgerPayload(
                            txId = economyTxId,
                            senderUid = actorUid,
                            senderName = "CEO Admin",
                            receiverUid = targetUid,
                            receiverName = targetName,
                            transactionType = ledgerType,
                            diamondAmount = amountPoints,
                            previousBalance = prevBal,
                            newBalance = newBal,
                            currency = "DIAMONDS",
                            status = if (status == "rejected") "refunded" else status,
                            note = "Withdrawal $status ($payoutMethod) • Req $requestId",
                            createdAtMillis = nowMs,
                            serverTimestampValue = FieldValue.serverTimestamp()
                        )
                    )
                }
                null
            }.await()
        }
    }

    fun observeSafetyReports(uid: String, allForCeo: Boolean = false, limit: Long = 100L): Flow<List<SafetyReport>> = callbackFlow {
        val path = "reports"
        val safeLimit = limit.coerceIn(10L, 200L)
        val query = if (allForCeo && isCurrentUserCeo()) {
            db.collection("reports").limit(safeLimit)
        } else {
            db.collection("reports").whereEqualTo("reporterUid", uid).limit(safeLimit)
        }
        val reg = query.addSnapshotListener { snap, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, path)
                close(error)
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(SafetyReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    suspend fun submitSafetyReport(targetType: String, targetId: String, reason: String, details: String?): Result<Unit> {
        val uid = requireUserId()
        val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "reports/$reportId"
        return safeCall(OperationType.CREATE, path) {
            val data = mapOf<String, Any?>(
                "reporterUid" to uid,
                "targetType" to targetType,
                "targetId" to targetId.take(128),
                "reason" to reason.take(80),
                "details" to details?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "status" to "open",
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("reports").document(reportId).set(data).await()
        }
    }

    suspend fun resolveReportAsCeo(reportId: String, status: String): Result<Unit> {
        val path = "reports/$reportId"
        return safeCall(OperationType.UPDATE, path) {
            db.collection("reports").document(reportId).update(mapOf("status" to status)).await()
        }
    }
}

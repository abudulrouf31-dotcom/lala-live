package com.example.data.game

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.UserProfile
import com.example.data.live.LiveRoomLifecycleEngine
import com.google.firebase.Timestamp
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
import java.util.UUID

/**
 * Firestore repository for real-time multiplayer FRUIT ROLLER.
 * Uses atomic transactions for:
 * - Bet placement & immediate coin deduction (or isolated test balance in Staging Mode)
 * - Create-once immutable round resolution (`fruitRollerRounds/{roundId}`)
 * - Idempotent winning payout settlement (`fruitRollerPayouts/payout_{roundId}_{uid}`)
 * - Authorized CEO/Admin configuration updates with append-only audit logs
 */
class FruitRollerRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    private val configRef get() = db.collection("fruitRollerConfig").document("default")
    private val roundsCol get() = db.collection("fruitRollerRounds")
    private val betsCol get() = db.collection("fruitRollerBets")
    private val payoutsCol get() = db.collection("fruitRollerPayouts")
    private val playersCol get() = db.collection("fruitRollerPlayers")
    private val leaderboardCol get() = db.collection("fruitRollerLeaderboard")
    private val auditCol get() = db.collection("fruitRollerAuditLogs")

    fun currentUid(): String? = auth.currentUser?.uid

    /**
     * Real-time Firestore listener on `users/{uid}.coinsBalance` so Fruit Roller always displays
     * the exact authoritative wallet balance immediately after every bet cut and every win credit.
     */
    fun observeUserLiveCoins(uid: String): Flow<Long> = callbackFlow {
        if (uid.isBlank()) {
            close()
            return@callbackFlow
        }
        val reg = db.collection("users").document(uid).addSnapshotListener { snap, err ->
            if (err != null) {
                handleFirestoreError(err, OperationType.GET, "users/$uid")
                return@addSnapshotListener
            }
            if (snap != null && snap.exists()) {
                trySend((snap.getLong("coinsBalance") ?: 0L).coerceAtLeast(0L))
            }
        }
        awaitClose { reg.remove() }
    }

    fun observeConfig(): Flow<FruitRollerConfig> = callbackFlow {
        val reg = configRef.addSnapshotListener { snap, err ->
            if (err != null) {
                handleFirestoreError(err, OperationType.GET, "fruitRollerConfig/default")
                return@addSnapshotListener
            }
            trySend(snap?.let(::parseConfig) ?: FruitRollerConfig())
        }
        awaitClose { reg.remove() }
    }

    fun observeRound(roundId: String): Flow<FruitRollerRound?> = callbackFlow {
        if (roundId.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val reg = roundsCol.document(roundId).addSnapshotListener { snap, err ->
            if (err != null) {
                handleFirestoreError(err, OperationType.GET, "fruitRollerRounds/$roundId")
                return@addSnapshotListener
            }
            trySend(if (snap != null && snap.exists()) parseRound(snap) else null)
        }
        awaitClose { reg.remove() }
    }

    fun observeRecentRounds(limit: Long = 20L): Flow<List<FruitRollerRound>> = callbackFlow {
        val reg = roundsCol
            .orderBy("roundNumber", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "fruitRollerRounds")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull(::parseRound).orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeRoundBets(roundId: String): Flow<List<FruitRollerBet>> = callbackFlow {
        if (roundId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = betsCol
            .whereEqualTo("roundId", roundId)
            .limit(150L)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "fruitRollerBets")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull(::parseBet).orEmpty()
                    .sortedByDescending { it.createdAtMillis }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeUserBets(uid: String, limit: Long = 60L): Flow<List<FruitRollerBet>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = betsCol
            .whereEqualTo("uid", uid)
            .limit(limit)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "fruitRollerBets")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull(::parseBet).orEmpty()
                    .sortedByDescending { it.createdAtMillis }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeUserPayouts(uid: String, limit: Long = 50L): Flow<List<FruitRollerPayout>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = payoutsCol
            .whereEqualTo("uid", uid)
            .limit(limit)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "fruitRollerPayouts")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull(::parsePayout).orEmpty()
                    .sortedByDescending { it.createdAtMillis }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeActivePlayers(limit: Long = 80L): Flow<List<FruitRollerActivePlayer>> = callbackFlow {
        val reg = playersCol
            .orderBy("lastActiveAtMillis", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "fruitRollerPlayers")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull(::parseActivePlayer).orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeLeaderboard(limit: Long = 50L): Flow<List<FruitRollerRankEntry>> = callbackFlow {
        val reg = leaderboardCol
            .orderBy("totalWonCoins", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "fruitRollerLeaderboard")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull(::parseRankEntry).orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAuditLogs(limit: Long = 40L): Flow<List<FruitRollerAuditLog>> = callbackFlow {
        val reg = auditCol
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "fruitRollerAuditLogs")
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull(::parseAuditLog).orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun upsertPresence(
        profile: UserProfile,
        roundId: String,
        initialTestCoins: Long
    ) {
        val uid = profile.userId.ifBlank { currentUid() ?: return }
        val now = LiveRoomLifecycleEngine.calibratedNowMillis()
        try {
            val docRef = playersCol.document(uid)
            db.runTransaction { tx ->
                val existing = tx.get(docRef)
                val data = hashMapOf<String, Any>(
                    "uid" to uid,
                    "lalaId" to profile.lalaId,
                    "displayName" to profile.displayName.ifBlank { "Player" },
                    "avatarUri" to profile.avatarUri.orEmpty(),
                    "lastRoundId" to roundId,
                    "lastActiveAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!existing.exists()) {
                    data["sessionBetCoins"] = 0L
                    data["sessionWonCoins"] = 0L
                    data["testCoinsBalance"] = initialTestCoins.coerceAtLeast(0L)
                }
                tx.set(docRef, data, SetOptions.merge())
            }.await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "fruitRollerPlayers/$uid")
        }
    }

    suspend fun clearPresence(uid: String) {
        if (uid.isBlank()) return
        try {
            playersCol.document(uid).set(
                mapOf(
                    "lastActiveAtMillis" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        } catch (_: Exception) {
            // Non-critical cleanup on exit
        }
    }

    /**
     * Atomically validates live balance, deducts coins (real wallet OR isolated staging test balance),
     * records the immutable bet document, and writes the wallet transaction ledger entry.
     */
    suspend fun placeBetAtomic(
        profile: UserProfile,
        config: FruitRollerConfig,
        window: SynchronizedRoundWindow,
        slot: FruitSlotConfig,
        amount: Long,
        existingUserBetOnFruitThisRound: Long,
        existingUserDailyBetTotal: Long
    ): Result<Pair<FruitRollerBet, Long>> {
        val uid = profile.userId.ifBlank { currentUid() ?: return Result.failure(IllegalStateException("Not signed in")) }
        val now = LiveRoomLifecycleEngine.calibratedNowMillis()
        val betId = "bet_${window.roundNumber}_${uid.take(8)}_${UUID.randomUUID().toString().replace("-", "").take(10)}"

        return try {
            val createdPair = db.runTransaction { tx ->
                val userRef = db.collection("users").document(uid)
                val playerRef = playersCol.document(uid)
                val betRef = betsCol.document(betId)
                val userSnap = tx.get(userRef)
                val playerSnap = tx.get(playerRef)

                val currentBalance = if (config.stagingTestMode) {
                    if (playerSnap.exists()) {
                        playerSnap.getLong("testCoinsBalance") ?: config.initialTestCoins
                    } else {
                        config.initialTestCoins
                    }
                } else {
                    val isFrozen = userSnap.getBoolean("coinFreezeActive") == true ||
                        userSnap.getBoolean("completeFinancialFreeze") == true
                    if (isFrozen) {
                        throw IllegalStateException("COIN_FROZEN|Your coin wallet is currently frozen by Admin.")
                    }
                    userSnap.getLong("coinsBalance") ?: 0L
                }

                val check = FruitRollerEngine.validateBet(
                    config = config,
                    window = window,
                    serverNowMillis = now,
                    fruitId = slot.id,
                    amount = amount,
                    availableBalance = currentBalance,
                    existingUserBetOnFruitThisRound = existingUserBetOnFruitThisRound,
                    existingUserDailyBetTotal = existingUserDailyBetTotal,
                    candidateBetId = betId
                )
                if (!check.allowed) {
                    throw IllegalStateException("${check.errorCode}|${check.errorMessage}")
                }

                val newBalance = (currentBalance - amount).coerceAtLeast(0L)
                val mult = FruitRollerEngine.effectiveMultiplier(slot)

                if (config.stagingTestMode) {
                    val prevSessionBet = playerSnap.getLong("sessionBetCoins") ?: 0L
                    tx.set(
                        playerRef,
                        mapOf(
                            "uid" to uid,
                            "lalaId" to profile.lalaId,
                            "displayName" to profile.displayName.ifBlank { "Player" },
                            "avatarUri" to profile.avatarUri.orEmpty(),
                            "lastRoundId" to window.roundId,
                            "testCoinsBalance" to newBalance,
                            "sessionBetCoins" to (prevSessionBet + amount),
                            "lastActiveAtMillis" to now,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    )
                } else {
                    tx.update(
                        userRef,
                        mapOf(
                            "coinsBalance" to newBalance,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val txDocRef = userRef.collection("walletTransactions").document(betId)
                    tx.set(
                        txDocRef,
                        mapOf(
                            "userId" to uid,
                            "type" to "game_bet",
                            "direction" to "expense",
                            "title" to "Fruit Roller Bet (${slot.name})",
                            "accountType" to "Coins account",
                            "targetId" to window.roundId,
                            "amount" to amount,
                            "balanceAfter" to newBalance,
                            "status" to "completed",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val prevSessionBet = playerSnap.getLong("sessionBetCoins") ?: 0L
                    tx.set(
                        playerRef,
                        mapOf(
                            "uid" to uid,
                            "lalaId" to profile.lalaId,
                            "displayName" to profile.displayName.ifBlank { "Player" },
                            "avatarUri" to profile.avatarUri.orEmpty(),
                            "lastRoundId" to window.roundId,
                            "sessionBetCoins" to (prevSessionBet + amount),
                            "lastActiveAtMillis" to now,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    )
                }

                val betMap = mapOf(
                    "betId" to betId,
                    "roundId" to window.roundId,
                    "roundNumber" to window.roundNumber,
                    "uid" to uid,
                    "lalaId" to profile.lalaId,
                    "displayName" to profile.displayName.ifBlank { "Player" },
                    "avatarUri" to profile.avatarUri.orEmpty(),
                    "fruitId" to slot.id,
                    "fruitName" to slot.name,
                    "amount" to amount,
                    "effectiveMultiplier" to mult,
                    "stagingTestMode" to config.stagingTestMode,
                    "createdAtMillis" to now,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                tx.set(betRef, betMap)

                FruitRollerBet(
                    betId = betId,
                    roundId = window.roundId,
                    roundNumber = window.roundNumber,
                    uid = uid,
                    lalaId = profile.lalaId,
                    displayName = profile.displayName.ifBlank { "Player" },
                    avatarUri = profile.avatarUri.orEmpty(),
                    fruitId = slot.id,
                    fruitName = slot.name,
                    amount = amount,
                    effectiveMultiplier = mult,
                    stagingTestMode = config.stagingTestMode,
                    createdAtMillis = now
                ) to newBalance
            }.await()
            Result.success(createdPair)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "fruitRollerBets/$betId")
            Result.failure(e)
        }
    }

    /**
     * Create-once authoritative round resolver.
     * If `fruitRollerRounds/{roundId}` already exists, returns the existing immutable result without overwriting.
     */
    suspend fun ensureRoundResolved(
        window: SynchronizedRoundWindow,
        config: FruitRollerConfig,
        totalTableBetCoins: Long,
        activePlayersCount: Int
    ): Result<FruitRollerRound> {
        val docRef = roundsCol.document(window.roundId)
        return try {
            val resolved = db.runTransaction { tx ->
                val existing = tx.get(docRef)
                if (existing.exists()) {
                    parseRound(existing) ?: FruitRollerEngine.resolveAuditableRoundOutcome(
                        roundId = window.roundId,
                        roundNumber = window.roundNumber,
                        config = config,
                        startedAtMillis = window.roundStartAtMillis,
                        closedAtMillis = window.betCloseAtMillis
                    )
                } else {
                    val computed = FruitRollerEngine.resolveAuditableRoundOutcome(
                        roundId = window.roundId,
                        roundNumber = window.roundNumber,
                        config = config,
                        startedAtMillis = window.roundStartAtMillis,
                        closedAtMillis = window.betCloseAtMillis
                    ).copy(
                        totalTableBetCoins = totalTableBetCoins.coerceAtLeast(0L),
                        activePlayersCount = activePlayersCount.coerceAtLeast(1)
                    )
                    tx.set(
                        docRef,
                        mapOf(
                            "roundId" to computed.roundId,
                            "roundNumber" to computed.roundNumber,
                            "configVersion" to computed.configVersion,
                            "specialMode" to computed.specialMode,
                            "primaryStopIndex" to computed.primaryStopIndex,
                            "winningStopIndices" to computed.winningStopIndices,
                            "winningFruitIds" to computed.winningFruitIds,
                            "winningMultipliers" to computed.winningMultipliers,
                            "totalTableBetCoins" to computed.totalTableBetCoins,
                            "activePlayersCount" to computed.activePlayersCount,
                            "auditHash" to computed.auditHash,
                            "stagingTestMode" to computed.stagingTestMode,
                            "startedAtMillis" to computed.startedAtMillis,
                            "closedAtMillis" to computed.closedAtMillis,
                            "resolvedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    computed
                }
            }.await()
            Result.success(resolved)
        } catch (e: Exception) {
            // If concurrent create raced, fetch the authoritative stored round cleanly.
            try {
                val snap = docRef.get().await()
                val existing = if (snap.exists()) parseRound(snap) else null
                if (existing != null) return Result.success(existing)
            } catch (_: Exception) {
            }
            handleFirestoreError(e, OperationType.WRITE, "fruitRollerRounds/${window.roundId}")
            Result.failure(e)
        }
    }

    /**
     * Atomically and idempotently settles a user's accepted bets for a completed round.
     * Payout document ID `payout_{roundId}_{uid}` guarantees each user is credited AT MOST ONCE.
     */
    suspend fun settleUserRoundAtomic(
        profile: UserProfile,
        round: FruitRollerRound,
        userRoundBets: List<FruitRollerBet>,
        config: FruitRollerConfig
    ): Result<RoundSettlementSummary> {
        val uid = profile.userId.ifBlank { currentUid() ?: return Result.failure(IllegalStateException("Not signed in")) }
        val summary = FruitRollerEngine.evaluateUserRoundBets(round, userRoundBets, config)
        if (summary.totalBetCoins <= 0L) {
            return Result.success(summary)
        }

        val payoutId = "payout_${round.roundId}_${uid.take(18)}"
        val payoutRef = payoutsCol.document(payoutId)
        val roundRef = roundsCol.document(round.roundId)
        val userRef = db.collection("users").document(uid)
        val playerRef = playersCol.document(uid)
        val rankRef = leaderboardCol.document(uid)
        val now = LiveRoomLifecycleEngine.calibratedNowMillis()

        // Ensure authoritative round doc exists before payout transaction so rules `exists(fruitRollerRounds/{roundId})` always passes.
        if (!round.stagingTestMode && summary.totalPayoutCoins > 0L) {
            try {
                val rSnap = roundRef.get().await()
                if (!rSnap.exists()) {
                    ensureRoundResolved(
                        window = SynchronizedRoundWindow(
                            roundNumber = round.roundNumber,
                            roundId = round.roundId,
                            phase = FruitRoundPhase.AWARDING,
                            roundStartAtMillis = round.startedAtMillis,
                            betCloseAtMillis = round.closedAtMillis,
                            spinEndAtMillis = round.closedAtMillis + config.spinDurationMillis,
                            roundEndAtMillis = round.startedAtMillis + config.totalCycleMillis,
                            bettingSecondsRemaining = 0,
                            phaseElapsedMillis = 0L,
                            phaseDurationMillis = 4_000L
                        ),
                        config = config,
                        totalTableBetCoins = round.totalTableBetCoins,
                        activePlayersCount = round.activePlayersCount.coerceAtLeast(1)
                    )
                }
            } catch (_: Exception) {
                // Proceed to transaction; if round still missing, failure is handled gracefully.
            }
        }

        return try {
            val balanceAfterTx = db.runTransaction { tx ->
                val existingPayout = tx.get(payoutRef)
                val userSnap = tx.get(userRef)
                val playerSnap = tx.get(playerRef)
                val rankSnap = tx.get(rankRef)

                val currentBal = if (round.stagingTestMode) {
                    playerSnap.getLong("testCoinsBalance") ?: config.initialTestCoins
                } else {
                    userSnap.getLong("coinsBalance") ?: 0L
                }

                if (existingPayout.exists()) {
                    // Already settled idempotently — never double-credit!
                    return@runTransaction currentBal
                }

                val payoutData = mapOf(
                    "payoutId" to payoutId,
                    "roundId" to round.roundId,
                    "roundNumber" to round.roundNumber,
                    "uid" to uid,
                    "lalaId" to profile.lalaId,
                    "displayName" to profile.displayName.ifBlank { "Player" },
                    "totalBetCoins" to summary.totalBetCoins,
                    "payoutCoins" to summary.totalPayoutCoins,
                    "netProfitCoins" to summary.netProfitCoins,
                    "winningFruitIds" to summary.winningFruitIds,
                    "betTier" to summary.betTier.name,
                    "stagingTestMode" to round.stagingTestMode,
                    "createdAtMillis" to now,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                tx.set(payoutRef, payoutData)

                var finalBalance = currentBal
                if (summary.totalPayoutCoins > 0L) {
                    if (round.stagingTestMode) {
                        val newTestBal = currentBal + summary.totalPayoutCoins
                        finalBalance = newTestBal
                        val oldWon = playerSnap.getLong("sessionWonCoins") ?: 0L
                        tx.set(
                            playerRef,
                            mapOf(
                                "uid" to uid,
                                "testCoinsBalance" to newTestBal,
                                "sessionWonCoins" to (oldWon + summary.totalPayoutCoins),
                                "lastActiveAtMillis" to now,
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        )
                    } else {
                        val newCoins = currentBal + summary.totalPayoutCoins
                        finalBalance = newCoins
                        tx.update(
                            userRef,
                            mapOf(
                                "coinsBalance" to newCoins,
                                "lastGamePayoutTxId" to payoutId,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        val walletTxRef = userRef.collection("walletTransactions").document(payoutId)
                        tx.set(
                            walletTxRef,
                            mapOf(
                                "userId" to uid,
                                "type" to "game_win",
                                "direction" to "gain",
                                "title" to "Fruit Roller Win (#${round.roundNumber % 10000})",
                                "accountType" to "Coins account",
                                "targetId" to round.roundId,
                                "amount" to summary.totalPayoutCoins,
                                "balanceAfter" to newCoins,
                                "status" to "completed",
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        val oldWon = playerSnap.getLong("sessionWonCoins") ?: 0L
                        tx.set(
                            playerRef,
                            mapOf(
                                "uid" to uid,
                                "sessionWonCoins" to (oldWon + summary.totalPayoutCoins),
                                "lastActiveAtMillis" to now,
                                "updatedAt" to FieldValue.serverTimestamp()
                            ),
                            SetOptions.merge()
                        )
                    }
                }

                // Update persistent leaderboard stats
                val prevTotalWon = rankSnap.getLong("totalWonCoins") ?: 0L
                val prevTotalBet = rankSnap.getLong("totalBetCoins") ?: 0L
                val prevRounds = rankSnap.getLong("roundsPlayed") ?: 0L
                val prevWins = rankSnap.getLong("roundsWon") ?: 0L
                val prevBiggest = rankSnap.getLong("biggestWinCoins") ?: 0L

                tx.set(
                    rankRef,
                    mapOf(
                        "uid" to uid,
                        "lalaId" to profile.lalaId,
                        "displayName" to profile.displayName.ifBlank { "Player" },
                        "avatarUri" to profile.avatarUri.orEmpty(),
                        "totalWonCoins" to (prevTotalWon + summary.totalPayoutCoins),
                        "totalBetCoins" to (prevTotalBet + summary.totalBetCoins),
                        "roundsPlayed" to (prevRounds + 1L),
                        "roundsWon" to (prevWins + if (summary.totalPayoutCoins > 0L) 1L else 0L),
                        "biggestWinCoins" to maxOf(prevBiggest, summary.totalPayoutCoins),
                        "updatedAtMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                finalBalance
            }.await()
            Result.success(summary.copy(walletBalanceAfter = balanceAfterTx))
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "fruitRollerPayouts/$payoutId")
            Result.failure(e)
        }
    }

    suspend fun refillStagingTestCoins(uid: String, targetBalance: Long): Result<Long> {
        if (uid.isBlank()) return Result.failure(IllegalStateException("Not signed in"))
        val safeTarget = targetBalance.coerceAtLeast(10_000L)
        return try {
            playersCol.document(uid).set(
                mapOf(
                    "uid" to uid,
                    "testCoinsBalance" to safeTarget,
                    "lastActiveAtMillis" to LiveRoomLifecycleEngine.calibratedNowMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
            Result.success(safeTarget)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "fruitRollerPlayers/$uid")
            Result.failure(e)
        }
    }

    /**
     * Authorized CEO/Admin configuration update. Writes config + immutable audit log atomically.
     * Fairness lock: never writes or modifies any round outcome.
     */
    suspend fun saveAdminConfig(
        actorUid: String,
        actorName: String,
        newConfig: FruitRollerConfig,
        changeSummary: String
    ): Result<FruitRollerConfig> {
        val now = LiveRoomLifecycleEngine.calibratedNowMillis()
        val nextVersion = (newConfig.configVersion.coerceAtLeast(1L)) + 1L
        val logId = "fr_audit_${now}_${UUID.randomUUID().toString().take(6)}"

        return try {
            val sanitized = newConfig.copy(
                minBet = newConfig.minBet.coerceAtLeast(1L),
                maxBet = newConfig.maxBet.coerceAtLeast(newConfig.minBet.coerceAtLeast(1L)),
                roundDurationSeconds = newConfig.roundDurationSeconds.coerceIn(10, 60),
                spinDurationSeconds = newConfig.spinDurationSeconds.coerceIn(4, 12),
                resultDurationSeconds = newConfig.resultDurationSeconds.coerceIn(3, 10),
                availableChips = newConfig.availableChips.filter { it > 0L }.distinct().sorted().ifEmpty {
                    listOf(100L, 1_000L, 5_000L, 10_000L, 100_000L)
                },
                configVersion = nextVersion,
                updatedByUid = actorUid,
                updatedByName = actorName
            )
            val batch = db.batch()
            batch.set(
                configRef,
                mapOf(
                    "enabled" to sanitized.enabled,
                    "bettingEnabled" to sanitized.bettingEnabled,
                    "maintenanceMode" to sanitized.maintenanceMode,
                    "maintenanceMessage" to sanitized.maintenanceMessage,
                    "stagingTestMode" to sanitized.stagingTestMode,
                    "initialTestCoins" to sanitized.initialTestCoins,
                    "minBet" to sanitized.minBet,
                    "maxBet" to sanitized.maxBet,
                    "availableChips" to sanitized.availableChips,
                    "roundDurationSeconds" to sanitized.roundDurationSeconds,
                    "spinDurationSeconds" to sanitized.spinDurationSeconds,
                    "resultDurationSeconds" to sanitized.resultDurationSeconds,
                    "maxPayoutPerRound" to sanitized.maxPayoutPerRound,
                    "dailyUserBetLimit" to sanitized.dailyUserBetLimit,
                    "dailyUserPayoutLimit" to sanitized.dailyUserPayoutLimit,
                    "bigLuckWeight" to sanitized.bigLuckWeight,
                    "superLuckWeight" to sanitized.superLuckWeight,
                    "economyMode" to sanitized.economyMode,
                    "targetWinRatePercent" to sanitized.targetWinRatePercent.coerceIn(15.0, 80.0),
                    "smallBetThreshold" to sanitized.smallBetThreshold.coerceAtLeast(100L),
                    "midBetThreshold" to sanitized.midBetThreshold.coerceAtLeast(sanitized.smallBetThreshold + 100L),
                    "smallBetPayoutCap" to sanitized.smallBetPayoutCap.coerceAtLeast(1_000L),
                    "midBetPayoutCap" to sanitized.midBetPayoutCap.coerceAtLeast(10_000L),
                    "highBetPayoutCap" to sanitized.highBetPayoutCap.coerceAtLeast(50_000L),
                    "highBetRiskControlEnabled" to sanitized.highBetRiskControlEnabled,
                    "fruits" to sanitized.fruits.map { slot ->
                        mapOf(
                            "id" to slot.id,
                            "name" to slot.name,
                            "emoji" to slot.emoji,
                            "imageUrl" to slot.imageUrl,
                            "gridRow" to slot.gridRow,
                            "gridCol" to slot.gridCol,
                            "payoutMultiplier" to slot.payoutMultiplier,
                            "returnRatePercent" to slot.returnRatePercent,
                            "usePercentReturn" to slot.usePercentReturn,
                            "winProbabilityWeight" to slot.winProbabilityWeight,
                            "maxBetPerRound" to slot.maxBetPerRound,
                            "enabled" to slot.enabled
                        )
                    },
                    "configVersion" to sanitized.configVersion,
                    "updatedByUid" to actorUid,
                    "updatedByName" to actorName,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
            batch.set(
                auditCol.document(logId),
                mapOf(
                    "logId" to logId,
                    "actorUid" to actorUid,
                    "actorName" to actorName,
                    "action" to "UPDATE_FRUIT_ROLLER_CONFIG",
                    "summary" to changeSummary.take(280),
                    "configVersion" to sanitized.configVersion,
                    "createdAtMillis" to now,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(sanitized)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "fruitRollerConfig/default")
            Result.failure(e)
        }
    }

    private fun parseConfig(doc: DocumentSnapshot): FruitRollerConfig {
        if (!doc.exists()) return FruitRollerConfig()
        val rawFruits = doc.get("fruits") as? List<*>
        val parsedFruits = rawFruits?.mapNotNull { item ->
            val m = item as? Map<*, *> ?: return@mapNotNull null
            val id = m["id"]?.toString().orEmpty()
            if (id.isBlank()) return@mapNotNull null
            FruitSlotConfig(
                id = id,
                name = m["name"]?.toString().orEmpty().ifBlank { id.replaceFirstChar { it.uppercase() } },
                emoji = m["emoji"]?.toString().orEmpty(),
                imageUrl = m["imageUrl"]?.toString().orEmpty(),
                gridRow = (m["gridRow"] as? Number)?.toInt() ?: 0,
                gridCol = (m["gridCol"] as? Number)?.toInt() ?: 0,
                payoutMultiplier = (m["payoutMultiplier"] as? Number)?.toDouble()?.coerceAtLeast(1.0) ?: 4.0,
                returnRatePercent = (m["returnRatePercent"] as? Number)?.toDouble()?.coerceAtLeast(100.0) ?: 400.0,
                usePercentReturn = (m["usePercentReturn"] as? Boolean) ?: false,
                winProbabilityWeight = (m["winProbabilityWeight"] as? Number)?.toDouble()?.coerceAtLeast(0.0) ?: 10.0,
                maxBetPerRound = (m["maxBetPerRound"] as? Number)?.toLong()?.coerceAtLeast(100L) ?: 2_000_000L,
                enabled = (m["enabled"] as? Boolean) ?: true
            )
        }.orEmpty().ifEmpty { FruitRollerConfig.defaultFruitSlots() }

        val chips = (doc.get("availableChips") as? List<*>)
            ?.mapNotNull { (it as? Number)?.toLong() }
            ?.filter { it > 0L }
            ?.ifEmpty { listOf(100L, 1_000L, 5_000L, 10_000L, 100_000L) }
            ?: listOf(100L, 1_000L, 5_000L, 10_000L, 100_000L)

        return FruitRollerConfig(
            enabled = doc.getBoolean("enabled") ?: true,
            bettingEnabled = doc.getBoolean("bettingEnabled") ?: true,
            maintenanceMode = doc.getBoolean("maintenanceMode") ?: false,
            maintenanceMessage = doc.getString("maintenanceMessage")
                ?: "Fruit Roller is undergoing scheduled maintenance. Please check back shortly.",
            stagingTestMode = doc.getBoolean("stagingTestMode") ?: false,
            initialTestCoins = doc.getLong("initialTestCoins") ?: 50_000L,
            minBet = doc.getLong("minBet") ?: 100L,
            maxBet = doc.getLong("maxBet") ?: 1_000_000L,
            availableChips = chips,
            roundDurationSeconds = (doc.getLong("roundDurationSeconds") ?: 15L).toInt().coerceIn(10, 60),
            spinDurationSeconds = (doc.getLong("spinDurationSeconds") ?: 6L).toInt().coerceIn(4, 12),
            resultDurationSeconds = (doc.getLong("resultDurationSeconds") ?: 4L).toInt().coerceIn(3, 10),
            maxPayoutPerRound = doc.getLong("maxPayoutPerRound") ?: 50_000_000L,
            dailyUserBetLimit = doc.getLong("dailyUserBetLimit") ?: 20_000_000L,
            dailyUserPayoutLimit = doc.getLong("dailyUserPayoutLimit") ?: 100_000_000L,
            bigLuckWeight = doc.getDouble("bigLuckWeight") ?: 4.5,
            superLuckWeight = doc.getDouble("superLuckWeight") ?: 2.5,
            economyMode = doc.getString("economyMode") ?: FruitEconomyMode.BALANCED.name,
            targetWinRatePercent = (doc.getDouble("targetWinRatePercent") ?: 45.0).coerceIn(15.0, 80.0),
            smallBetThreshold = doc.getLong("smallBetThreshold") ?: 1_000L,
            midBetThreshold = doc.getLong("midBetThreshold") ?: 10_000L,
            smallBetPayoutCap = doc.getLong("smallBetPayoutCap") ?: 100_000L,
            midBetPayoutCap = doc.getLong("midBetPayoutCap") ?: 1_500_000L,
            highBetPayoutCap = doc.getLong("highBetPayoutCap") ?: 15_000_000L,
            highBetRiskControlEnabled = doc.getBoolean("highBetRiskControlEnabled") ?: true,
            fruits = parsedFruits,
            configVersion = doc.getLong("configVersion") ?: 1L,
            updatedByUid = doc.getString("updatedByUid") ?: "",
            updatedByName = doc.getString("updatedByName") ?: "System",
            updatedAt = doc.getTimestamp("updatedAt")
        )
    }

    private fun parseRound(doc: DocumentSnapshot): FruitRollerRound? {
        val id = doc.getString("roundId") ?: doc.id
        if (id.isBlank()) return null
        val multRaw = doc.get("winningMultipliers") as? Map<*, *>
        val multMap = multRaw?.entries?.mapNotNull { (k, v) ->
            val key = k?.toString() ?: return@mapNotNull null
            val num = (v as? Number)?.toDouble() ?: return@mapNotNull null
            key to num
        }?.toMap().orEmpty()
        return FruitRollerRound(
            roundId = id,
            roundNumber = doc.getLong("roundNumber") ?: 0L,
            configVersion = doc.getLong("configVersion") ?: 1L,
            specialMode = doc.getString("specialMode") ?: SpecialLuckMode.NONE.name,
            primaryStopIndex = (doc.getLong("primaryStopIndex") ?: 1L).toInt(),
            winningStopIndices = (doc.get("winningStopIndices") as? List<*>)
                ?.mapNotNull { (it as? Number)?.toInt() }.orEmpty(),
            winningFruitIds = (doc.get("winningFruitIds") as? List<*>)
                ?.mapNotNull { it?.toString() }.orEmpty(),
            winningMultipliers = multMap,
            totalTableBetCoins = doc.getLong("totalTableBetCoins") ?: 0L,
            activePlayersCount = (doc.getLong("activePlayersCount") ?: 0L).toInt(),
            auditHash = doc.getString("auditHash") ?: "",
            stagingTestMode = doc.getBoolean("stagingTestMode") ?: false,
            startedAtMillis = doc.getLong("startedAtMillis") ?: 0L,
            closedAtMillis = doc.getLong("closedAtMillis") ?: 0L,
            resolvedAt = doc.getTimestamp("resolvedAt")
        )
    }

    private fun parseBet(doc: DocumentSnapshot): FruitRollerBet? {
        val roundId = doc.getString("roundId") ?: return null
        return FruitRollerBet(
            betId = doc.getString("betId") ?: doc.id,
            roundId = roundId,
            roundNumber = doc.getLong("roundNumber") ?: 0L,
            uid = doc.getString("uid") ?: "",
            lalaId = doc.getString("lalaId") ?: "",
            displayName = doc.getString("displayName") ?: "Player",
            avatarUri = doc.getString("avatarUri") ?: "",
            fruitId = doc.getString("fruitId") ?: "",
            fruitName = doc.getString("fruitName") ?: "",
            amount = doc.getLong("amount") ?: 0L,
            effectiveMultiplier = doc.getDouble("effectiveMultiplier") ?: 4.0,
            stagingTestMode = doc.getBoolean("stagingTestMode") ?: false,
            createdAtMillis = doc.getLong("createdAtMillis") ?: 0L,
            createdAt = doc.getTimestamp("createdAt")
        )
    }

    private fun parsePayout(doc: DocumentSnapshot): FruitRollerPayout? {
        val roundId = doc.getString("roundId") ?: return null
        return FruitRollerPayout(
            payoutId = doc.getString("payoutId") ?: doc.id,
            roundId = roundId,
            roundNumber = doc.getLong("roundNumber") ?: 0L,
            uid = doc.getString("uid") ?: "",
            lalaId = doc.getString("lalaId") ?: "",
            displayName = doc.getString("displayName") ?: "Player",
            totalBetCoins = doc.getLong("totalBetCoins") ?: 0L,
            payoutCoins = doc.getLong("payoutCoins") ?: 0L,
            netProfitCoins = doc.getLong("netProfitCoins") ?: 0L,
            winningFruitIds = (doc.get("winningFruitIds") as? List<*>)
                ?.mapNotNull { it?.toString() }.orEmpty(),
            stagingTestMode = doc.getBoolean("stagingTestMode") ?: false,
            createdAtMillis = doc.getLong("createdAtMillis") ?: 0L,
            createdAt = doc.getTimestamp("createdAt")
        )
    }

    private fun parseActivePlayer(doc: DocumentSnapshot): FruitRollerActivePlayer? {
        val uid = doc.getString("uid") ?: doc.id
        if (uid.isBlank()) return null
        return FruitRollerActivePlayer(
            uid = uid,
            lalaId = doc.getString("lalaId") ?: "",
            displayName = doc.getString("displayName") ?: "Player",
            avatarUri = doc.getString("avatarUri") ?: "",
            lastRoundId = doc.getString("lastRoundId") ?: "",
            sessionBetCoins = doc.getLong("sessionBetCoins") ?: 0L,
            sessionWonCoins = doc.getLong("sessionWonCoins") ?: 0L,
            testCoinsBalance = doc.getLong("testCoinsBalance") ?: 50_000L,
            lastActiveAtMillis = doc.getLong("lastActiveAtMillis") ?: 0L,
            updatedAt = doc.getTimestamp("updatedAt")
        )
    }

    private fun parseRankEntry(doc: DocumentSnapshot): FruitRollerRankEntry? {
        val uid = doc.getString("uid") ?: doc.id
        if (uid.isBlank()) return null
        return FruitRollerRankEntry(
            uid = uid,
            lalaId = doc.getString("lalaId") ?: "",
            displayName = doc.getString("displayName") ?: "Player",
            avatarUri = doc.getString("avatarUri") ?: "",
            totalWonCoins = doc.getLong("totalWonCoins") ?: 0L,
            totalBetCoins = doc.getLong("totalBetCoins") ?: 0L,
            roundsPlayed = doc.getLong("roundsPlayed") ?: 0L,
            roundsWon = doc.getLong("roundsWon") ?: 0L,
            biggestWinCoins = doc.getLong("biggestWinCoins") ?: 0L,
            updatedAtMillis = doc.getLong("updatedAtMillis") ?: 0L
        )
    }

    private fun parseAuditLog(doc: DocumentSnapshot): FruitRollerAuditLog? {
        val id = doc.getString("logId") ?: doc.id
        return FruitRollerAuditLog(
            logId = id,
            actorUid = doc.getString("actorUid") ?: "",
            actorName = doc.getString("actorName") ?: "Admin",
            action = doc.getString("action") ?: "UPDATE",
            summary = doc.getString("summary") ?: "",
            configVersion = doc.getLong("configVersion") ?: 1L,
            createdAtMillis = doc.getLong("createdAtMillis") ?: 0L,
            createdAt = doc.getTimestamp("createdAt")
        )
    }
}

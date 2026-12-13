package com.example.data.level

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.UserProfile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Firestore repository for:
 * 1. Dynamic CEO-managed Level 1–100 Configuration (`levelConfigs/current`, `levelConfigVersions/{id}`)
 * 2. Separate Paid VIP 1–10 Membership System (`vipConfigs/current`, `vipMemberships/{uid}`, `vipHistory/{id}`)
 *
 * Strictly preserves Phase 1 single-source-of-truth wallet (`users/{uid}.coinsBalance`)
 * and NEVER mixes free User Level (1–100) with paid VIP Membership (VIP 1–10).
 */
class LevelAndVipRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in")

    private suspend fun <T> safeCall(
        operation: OperationType,
        path: String,
        block: suspend () -> T
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            val fs = generateSequence<Throwable>(e) { it.cause }
                .firstOrNull { it is FirebaseFirestoreException }
            if (fs != null) {
                handleFirestoreError(fs, operation, path)
                Result.failure(fs)
            } else throw e
        } catch (e: Exception) {
            handleFirestoreError(e, operation, path)
            Result.failure(e)
        }
    }

    // --- 1. DYNAMIC LEVEL 1–100 CONFIGURATION & VERSIONING ---

    fun observeLevelConfig(): Flow<LevelConfig> = callbackFlow {
        val reg = db.collection("levelConfigs").document("current")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(LevelConfig())
                    return@addSnapshotListener
                }
                val parsed = if (snap != null && snap.exists()) {
                    snap.toObject(LevelConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
                if (parsed != null) {
                    val safeWealth = LevelProgressionEngine.safeWealthThresholds(
                        if (parsed.wealthThresholds.size >= 10) parsed.wealthThresholds else parsed.thresholds
                    )
                    val safeCharm = LevelProgressionEngine.safeCharmThresholds(parsed.charmThresholds)
                    val safe = parsed.copy(
                        thresholds = safeWealth,
                        wealthThresholds = safeWealth,
                        charmThresholds = safeCharm,
                        vehicleLv31MinLevel = parsed.vehicleLv31MinLevel.coerceIn(1, MAX_CONFIGURABLE_LEVEL),
                        vehicleLv54MinLevel = parsed.vehicleLv54MinLevel.coerceIn(1, MAX_CONFIGURABLE_LEVEL)
                    )
                    trySend(safe)
                } else {
                    trySend(LevelConfig())
                }
            }
        awaitClose { reg.remove() }
    }

    fun observeLevelConfigVersions(limit: Long = 30L): Flow<List<LevelConfigVersion>> = callbackFlow {
        val reg = db.collection("levelConfigVersions")
            .orderBy("version", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(5L, 50L))
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(LevelConfigVersion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun publishLevelConfigAsCeo(
        actorUid: String,
        actorName: String,
        draft: LevelConfig,
        changeNote: String
    ): Result<LevelConfig> {
        val wealthInput = if (draft.wealthThresholds.size >= 10) draft.wealthThresholds else draft.thresholds
        val validatedWealth = LevelProgressionEngine.validateDynamicThresholds(wealthInput)
            .getOrElse { return Result.failure(it) }
        val validatedCharm = LevelProgressionEngine.validateDynamicThresholds(
            if (draft.charmThresholds.size >= 10) draft.charmThresholds else LevelProgressionEngine.defaultCharmThresholds()
        ).getOrElse { return Result.failure(it) }
        val lv31 = draft.vehicleLv31MinLevel.coerceIn(1, MAX_CONFIGURABLE_LEVEL)
        val lv54 = draft.vehicleLv54MinLevel.coerceIn(1, MAX_CONFIGURABLE_LEVEL)

        val path = "levelConfigs/current"
        return safeCall(OperationType.WRITE, path) {
            val currentSnap = db.collection("levelConfigs").document("current").get().await()
            val currentVersion = (currentSnap.getLong("version") ?: 0L).toInt()
            val nextVersion = currentVersion + 1
            val note = changeNote.trim().take(200).ifBlank {
                "CEO updated Wealth (Lv.${validatedWealth.lastIndex}) & Charm (Lv.${validatedCharm.lastIndex}) config (v$nextVersion)"
            }

            val payload = mapOf(
                "version" to nextVersion,
                "curveMultiplier" to draft.curveMultiplier.coerceAtLeast(1L),
                "thresholds" to validatedWealth,
                "wealthThresholds" to validatedWealth,
                "charmThresholds" to validatedCharm,
                "vehicleLv31MinLevel" to lv31,
                "vehicleLv54MinLevel" to lv54,
                "levelRewardsEnabled" to draft.levelRewardsEnabled,
                "levelRewardNotes" to draft.levelRewardNotes,
                "customBadgeUrls" to draft.customBadgeUrls,
                "updatedByUid" to actorUid,
                "updatedByName" to actorName.take(60),
                "changeNote" to note,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("levelConfigs").document("current").set(payload).await()

            val versionId = "v_${nextVersion}_${UUID.randomUUID().toString().take(6)}"
            db.collection("levelConfigVersions").document(versionId).set(
                mapOf(
                    "version" to nextVersion,
                    "curveMultiplier" to draft.curveMultiplier.coerceAtLeast(1L),
                    "thresholds" to validatedWealth,
                    "wealthThresholds" to validatedWealth,
                    "charmThresholds" to validatedCharm,
                    "vehicleLv31MinLevel" to lv31,
                    "vehicleLv54MinLevel" to lv54,
                    "levelRewardsEnabled" to draft.levelRewardsEnabled,
                    "levelRewardNotes" to draft.levelRewardNotes,
                    "customBadgeUrls" to draft.customBadgeUrls,
                    "publishedByUid" to actorUid,
                    "publishedByName" to actorName.take(60),
                    "changeNote" to note,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            runCatching {
                db.collection("auditLogs").document("lvl_${UUID.randomUUID().toString().take(12)}").set(
                    mapOf(
                        "actorUid" to actorUid,
                        "actorName" to actorName.take(60),
                        "actorRole" to "ceo",
                        "actionType" to "level_config_publish",
                        "targetId" to "v$nextVersion",
                        "summary" to note.take(280),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            draft.copy(
                version = nextVersion,
                thresholds = validatedWealth,
                wealthThresholds = validatedWealth,
                charmThresholds = validatedCharm,
                vehicleLv31MinLevel = lv31,
                vehicleLv54MinLevel = lv54,
                updatedByUid = actorUid,
                updatedByName = actorName,
                changeNote = note
            )
        }
    }

    suspend fun rollbackLevelConfigAsCeo(
        actorUid: String,
        actorName: String,
        target: LevelConfigVersion
    ): Result<LevelConfig> {
        val draft = LevelConfig(
            version = target.version,
            curveMultiplier = target.curveMultiplier,
            thresholds = target.thresholds,
            wealthThresholds = target.wealthThresholds.ifEmpty { target.thresholds },
            charmThresholds = target.charmThresholds.ifEmpty { LevelProgressionEngine.defaultCharmThresholds() },
            vehicleLv31MinLevel = target.vehicleLv31MinLevel,
            vehicleLv54MinLevel = target.vehicleLv54MinLevel,
            levelRewardsEnabled = target.levelRewardsEnabled,
            levelRewardNotes = target.levelRewardNotes,
            customBadgeUrls = target.customBadgeUrls
        )
        return publishLevelConfigAsCeo(
            actorUid = actorUid,
            actorName = actorName,
            draft = draft,
            changeNote = "Rolled back to Level Config v${target.version}"
        )
    }

    // --- 2. SEPARATE PAID VIP 1–10 SYSTEM ---

    fun observeVipConfig(): Flow<VipConfig> = callbackFlow {
        val reg = db.collection("vipConfigs").document("current")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(VipConfig())
                    return@addSnapshotListener
                }
                val parsed = if (snap != null && snap.exists()) {
                    snap.toObject(VipConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
                if (parsed != null && parsed.tiers.isNotEmpty()) {
                    trySend(parsed)
                } else {
                    trySend(VipConfig())
                }
            }
        awaitClose { reg.remove() }
    }

    suspend fun saveVipConfigAsCeo(
        actorUid: String,
        actorName: String,
        config: VipConfig
    ): Result<Unit> {
        val path = "vipConfigs/current"
        return safeCall(OperationType.WRITE, path) {
            val serializedTiers = config.tiers.map { t ->
                mapOf(
                    "tier" to t.tier.coerceIn(VipEngine.MIN_VIP_TIER, VipEngine.MAX_VIP_TIER),
                    "name" to t.name.take(60),
                    "priceCoins" to t.priceCoins.coerceAtLeast(100),
                    "durationDays" to t.durationDays.coerceIn(1, 3650),
                    "badgeTitle" to t.badgeTitle.take(40),
                    "accentHex" to t.accentHex,
                    "benefits" to t.benefits.take(8).map { it.take(120) },
                    "enabled" to t.enabled
                )
            }
            db.collection("vipConfigs").document("current").set(
                mapOf(
                    "tiers" to serializedTiers,
                    "updatedByUid" to actorUid,
                    "updatedByName" to actorName.take(60),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    fun observeMyVipMembership(uid: String): Flow<VipMembership?> = callbackFlow {
        val reg = db.collection("vipMemberships").document(uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(null)
                    return@addSnapshotListener
                }
                trySend(
                    if (snap != null && snap.exists()) {
                        snap.toObject(VipMembership::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                )
            }
        awaitClose { reg.remove() }
    }

    fun observeAllVipMemberships(limit: Long = 100L): Flow<List<VipMembership>> = callbackFlow {
        val reg = db.collection("vipMemberships")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(10L, 200L))
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(VipMembership::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeMyVipHistory(uid: String, limit: Long = 40L): Flow<List<VipHistoryRecord>> = callbackFlow {
        val reg = db.collection("vipHistory")
            .whereEqualTo("userId", uid)
            .limit(limit.coerceIn(10L, 100L))
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(VipHistoryRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Atomically purchases or renews a paid VIP 1–10 membership using the user's authoritative
     * `users/{uid}.coinsBalance`. NEVER modifies free `userLevel` or `totalGiftedCoins`.
     */
    suspend fun purchaseOrRenewVipAtomic(
        profile: UserProfile,
        tierConfig: VipTierConfig
    ): Result<VipMembership> {
        val myUid = requireUid()
        if (!tierConfig.enabled) {
            return Result.failure(IllegalStateException("${tierConfig.name} is currently disabled by CEO."))
        }
        val price = tierConfig.priceCoins.coerceAtLeast(1)
        val txId = "vip_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "vipMemberships/$myUid"

        return safeCall(OperationType.WRITE, path) {
            val now = System.currentTimeMillis()
            val userRef = db.collection("users").document(myUid)
            val memberRef = db.collection("vipMemberships").document(myUid)
            val historyRef = db.collection("vipHistory").document(txId)
            val walletTxRef = userRef.collection("walletTransactions").document("wt_$txId")

            val resultMembership = db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                val memberSnap = tx.get(memberRef)
                val liveCoins = (userSnap.getLong("coinsBalance") ?: 0L).coerceAtLeast(0L)
                if (liveCoins < price.toLong()) {
                    throw IllegalStateException("Insufficient coins. Need $price coins (have $liveCoins).")
                }
                val balanceAfter = liveCoins - price.toLong()
                val existingMember = if (memberSnap.exists()) {
                    memberSnap.toObject(VipMembership::class.java)
                } else null
                val isRenewal = existingMember != null &&
                    existingMember.tier == tierConfig.tier &&
                    existingMember.expiresAtMillis > now
                val newExpiry = VipEngine.computeNewExpiryMillis(
                    existing = existingMember,
                    targetTier = tierConfig.tier,
                    durationDays = tierConfig.durationDays,
                    nowMillis = now
                )

                // Deduct coins, update vipTier + vipExpiresAtMillis, and auto-equip this tier's VIP Frame & Entry Effect
                val vipFrameId = VipEngine.frameIdForTier(tierConfig.tier)
                val vipEntryId = VipEngine.entryEffectIdForTier(tierConfig.tier)
                tx.update(
                    userRef,
                    mapOf(
                        "coinsBalance" to balanceAfter,
                        "vipTier" to tierConfig.tier,
                        "vipExpiresAtMillis" to newExpiry,
                        "equippedFrameId" to vipFrameId,
                        "equippedEntryEffectId" to vipEntryId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    memberRef,
                    mapOf(
                        "userId" to myUid,
                        "tier" to tierConfig.tier,
                        "tierName" to tierConfig.name.take(60),
                        "activatedAtMillis" to now,
                        "expiresAtMillis" to newExpiry,
                        "autoRenew" to false,
                        "grantedByCeo" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    historyRef,
                    mapOf(
                        "userId" to myUid,
                        "tier" to tierConfig.tier,
                        "action" to if (isRenewal) "renew" else "purchase",
                        "coinsPaid" to price,
                        "durationDays" to tierConfig.durationDays,
                        "expiresAtMillis" to newExpiry,
                        "note" to "${if (isRenewal) "Renewed" else "Activated"} ${tierConfig.name} (${tierConfig.durationDays}d)".take(140),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    walletTxRef,
                    mapOf(
                        "userId" to myUid,
                        "type" to "transfer",
                        "direction" to "expense",
                        "title" to "${if (isRenewal) "VIP Renewal" else "VIP Membership"}: ${tierConfig.name}".take(120),
                        "accountType" to "Coins account",
                        "targetId" to "vip_tier_${tierConfig.tier}",
                        "amount" to price,
                        "balanceAfter" to balanceAfter,
                        "status" to "completed",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                VipMembership(
                    id = myUid,
                    userId = myUid,
                    tier = tierConfig.tier,
                    tierName = tierConfig.name,
                    activatedAtMillis = now,
                    expiresAtMillis = newExpiry,
                    autoRenew = false,
                    grantedByCeo = false
                )
            }.await()

            // Best-effort sync to publicProfiles (including auto-equipped VIP Frame & Entry Effect)
            runCatching {
                db.collection("publicProfiles").document(myUid).set(
                    mapOf(
                        "userId" to myUid,
                        "vipTier" to resultMembership.tier,
                        "vipExpiresAtMillis" to resultMembership.expiresAtMillis,
                        "equippedFrameId" to VipEngine.frameIdForTier(resultMembership.tier),
                        "equippedEntryEffectId" to VipEngine.entryEffectIdForTier(resultMembership.tier),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }

            // Persist VIP activation/renewal notification into user's Notification History
            runCatching {
                db.collection("users").document(myUid)
                    .collection("notifications").document("vip_${txId}")
                    .set(
                        mapOf(
                            "userId" to myUid,
                            "category" to "vip_notification",
                            "title" to "${resultMembership.tierName} Activated".take(120),
                            "body" to "Your ${resultMembership.tierName} membership is now active for ${tierConfig.durationDays} days. Enjoy VIP privileges across LALA LIVE!",
                            "verifiedOfficial" to true,
                            "read" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }

            resultMembership
        }
    }

    /** CEO manual grant or revoke of VIP Membership (does NOT alter user coins or free User Level). */
    suspend fun ceoGrantOrRevokeVip(
        actorUid: String,
        actorName: String,
        target: UserProfile,
        tier: Int,
        durationDays: Int,
        note: String
    ): Result<Unit> {
        val targetUid = target.userId
        val path = "vipMemberships/$targetUid"
        return safeCall(OperationType.WRITE, path) {
            val now = System.currentTimeMillis()
            val clampedTier = tier.coerceIn(0, VipEngine.MAX_VIP_TIER)
            val newExpiry = if (clampedTier == 0) 0L else now + durationDays.coerceIn(1, 3650).toLong() * 86_400_000L
            val tierName = if (clampedTier == 0) "Revoked" else "VIP $clampedTier"

            db.collection("users").document(targetUid).update(
                mapOf(
                    "vipTier" to clampedTier,
                    "vipExpiresAtMillis" to newExpiry,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("vipMemberships").document(targetUid).set(
                mapOf(
                    "userId" to targetUid,
                    "tier" to clampedTier,
                    "tierName" to tierName,
                    "activatedAtMillis" to now,
                    "expiresAtMillis" to newExpiry,
                    "autoRenew" to false,
                    "grantedByCeo" to (clampedTier > 0),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val histId = "vip_ceo_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            db.collection("vipHistory").document(histId).set(
                mapOf(
                    "userId" to targetUid,
                    "tier" to clampedTier,
                    "action" to if (clampedTier == 0) "revoke" else "ceo_grant",
                    "coinsPaid" to 0,
                    "durationDays" to if (clampedTier == 0) 0 else durationDays.coerceIn(1, 3650),
                    "expiresAtMillis" to newExpiry,
                    "note" to note.ifBlank { if (clampedTier == 0) "Revoked by CEO" else "Granted $tierName ($durationDays d) by CEO" }.take(140),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            runCatching {
                db.collection("publicProfiles").document(targetUid).set(
                    mapOf(
                        "userId" to targetUid,
                        "vipTier" to clampedTier,
                        "vipExpiresAtMillis" to newExpiry,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }
            runCatching {
                db.collection("users").document(targetUid)
                    .collection("notifications").document("vip_${histId}")
                    .set(
                        mapOf(
                            "userId" to targetUid,
                            "category" to "vip_notification",
                            "title" to if (clampedTier == 0) "VIP Membership Updated" else "$tierName Granted",
                            "body" to if (clampedTier == 0) {
                                "Your VIP membership status was updated by LALA LIVE administration."
                            } else {
                                "Congratulations! You received $tierName for $durationDays days from LALA LIVE."
                            },
                            "verifiedOfficial" to true,
                            "read" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
        }
    }
}

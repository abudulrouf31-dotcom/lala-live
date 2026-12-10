package com.example.data.schema

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.AppSettings
import com.example.data.CEO_ADMIN_EMAIL
import com.example.data.CURRENT_POLICY_VERSION
import com.example.data.UserProfile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Summary returned after idempotently initializing the signed-in user's real-time Firestore
 * economic schema (Wallets, Platform Finance summary, and Global Economy settings).
 */
data class EconomicSchemaInitResult(
    val userId: String,
    val initializedWalletIds: List<String>,
    val globalSettingsReady: Boolean,
    val financeSummaryReady: Boolean
)

/**
 * Initializes and observes the real-time Firestore schema for LALA LIVE's core economic system:
 * Users, Wallets, Transactions, LiveRooms, and Agency structures.
 *
 * Strictly binds to the provisioned named Firestore database (`R.string.firestore_database_id`)
 * and requires an authenticated Google Sign-In session.
 */
class FirestoreSchemaInitializer(
    context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Authenticated user session required for Firestore schema initialization")
        }
        return uid
    }

    private fun isCurrentUserCeo(): Boolean {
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

    /**
     * Idempotently initializes the signed-in user's dedicated real-time wallet documents under
     * `/users/{userId}/wallets/{walletId}` (`coins`, `reward_points`, plus optional
     * `agency_commission` and `seller_inventory` wallets when active) without overwriting
     * pre-existing balances. When the signed-in user is the verified CEO, also initializes
     * `/appSettings/global` and `/platformFinance/summary` if absent.
     */
    suspend fun initializeCoreEconomicSchema(
        profile: UserProfile? = null
    ): Result<EconomicSchemaInitResult> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val basePath = "${FirestoreCollections.USERS}/$uid/${FirestoreCollections.WALLETS}"
        return safeCall(OperationType.WRITE, basePath) {
            val walletTypesToEnsure = buildList {
                add(WalletAccountType.COINS)
                add(WalletAccountType.REWARD_POINTS)
                if (profile?.agentActive == true) add(WalletAccountType.AGENCY_COMMISSION)
                if (profile?.coinSellerBadge == true) add(WalletAccountType.SELLER_INVENTORY)
            }

            val initializedWallets = mutableListOf<String>()
            val existingWalletsSnap = FirestoreCollections.userWallets(db, uid).get().await()
            val existingIds = existingWalletsSnap.documents.map { it.id }.toSet()

            for (walletType in walletTypesToEnsure) {
                if (walletType.firestoreValue !in existingIds) {
                    val wallet = Wallet(
                        userId = uid,
                        walletType = walletType.firestoreValue,
                        currency = walletType.defaultCurrency.firestoreValue,
                        availableBalance = 0,
                        lockedBalance = 0,
                        lifetimeEarned = 0,
                        lifetimeSpent = 0,
                        conversionRate = 100,
                        status = WalletStatus.ACTIVE.firestoreValue,
                        agencyUid = if (walletType == WalletAccountType.AGENCY_COMMISSION) uid else profile?.hostAgencyUid
                    )
                    FirestoreCollections.userWalletDoc(db, uid, walletType)
                        .set(wallet.toCreateMap())
                        .await()
                    initializedWallets.add(walletType.firestoreValue)
                }
            }

            var globalSettingsReady = false
            var financeSummaryReady = false

            if (isCurrentUserCeo()) {
                val settingsRef = FirestoreCollections.globalAppSettingsDoc(db)
                val settingsSnap = settingsRef.get().await()
                if (!settingsSnap.exists()) {
                    val defaults = AppSettings(updatedByUid = uid)
                    settingsRef.set(
                        mapOf(
                            "appName" to defaults.appName,
                            "announcementText" to defaults.announcementText,
                            "maintenanceMode" to defaults.maintenanceMode,
                            "registrationOpen" to defaults.registrationOpen,
                            "twoFactorEnforced" to defaults.twoFactorEnforced,
                            "minWithdrawalPoints" to defaults.minWithdrawalPoints,
                            "defaultAgencyCommission" to defaults.defaultAgencyCommission,
                            "defaultHostCommission" to defaults.defaultHostCommission,
                            "receiverRewardPercent" to defaults.receiverRewardPercent,
                            "platformSharePercent" to defaults.platformSharePercent,
                            "pointToCoinRate" to defaults.pointToCoinRate,
                            "separateRewardWallet" to defaults.separateRewardWallet,
                            "allowMultiAgency" to defaults.allowMultiAgency,
                            "callsEnabled" to defaults.callsEnabled,
                            "partyRoomsEnabled" to defaults.partyRoomsEnabled,
                            "coinPackagesSummary" to defaults.coinPackagesSummary,
                            "vipConfigSummary" to defaults.vipConfigSummary,
                            "supportHours" to defaults.supportHours,
                            "termsVersion" to CURRENT_POLICY_VERSION,
                            "updatedByUid" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                globalSettingsReady = true

                val financeRef = FirestoreCollections.platformFinanceSummaryDoc(db)
                val financeSnap = financeRef.get().await()
                if (!financeSnap.exists()) {
                    financeRef.set(
                        mapOf(
                            "totalCoinsSpent" to 0,
                            "totalReceiverRewards" to 0,
                            "totalPlatformRevenue" to 0,
                            "totalAgencyCommissions" to 0,
                            "totalGiftCount" to 0,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                financeSummaryReady = true
            }

            EconomicSchemaInitResult(
                userId = uid,
                initializedWalletIds = initializedWallets,
                globalSettingsReady = globalSettingsReady,
                financeSummaryReady = financeSummaryReady
            )
        }
    }

    /** Real-time listener for the signed-in user's dedicated wallets (`/users/{userId}/wallets`). */
    fun observeUserWallets(userId: String): Flow<List<Wallet>> = callbackFlow {
        if (userId.isBlank() || auth.currentUser == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val path = "${FirestoreCollections.USERS}/$userId/${FirestoreCollections.WALLETS}"
        val reg = FirestoreCollections.userWallets(db, userId)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val wallets = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(Wallet::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.orEmpty()
                trySend(wallets)
            }
        awaitClose { reg.remove() }
    }

    /** Real-time listener for the signed-in user's economic profile (`/users/{userId}`). */
    fun observeEconomicUser(userId: String): Flow<EconomicUser?> = callbackFlow {
        if (userId.isBlank() || auth.currentUser == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val path = "${FirestoreCollections.USERS}/$userId"
        val reg = FirestoreCollections.userDoc(db, userId)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, path)
                    close(error)
                    return@addSnapshotListener
                }
                val user = snap?.toObject(
                    EconomicUser::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                trySend(user)
            }
        awaitClose { reg.remove() }
    }

    /** Real-time listener for the user's economic transactions (`/users/{userId}/walletTransactions`). */
    fun observeUserTransactions(userId: String): Flow<List<EconomicTransaction>> = callbackFlow {
        if (userId.isBlank() || auth.currentUser == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val path = "${FirestoreCollections.USERS}/$userId/${FirestoreCollections.WALLET_TRANSACTIONS}"
        val reg = FirestoreCollections.userTransactions(db, userId)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, path)
                    close(error)
                    return@addSnapshotListener
                }
                val txs = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(
                        EconomicTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L }.orEmpty()
                trySend(txs)
            }
        awaitClose { reg.remove() }
    }

    /** Real-time listener for public Live Rooms (strictly filtered to match `firestore.rules`). */
    fun observePublicLiveRooms(): Flow<List<EconomicLiveRoom>> = callbackFlow {
        if (auth.currentUser == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection(FirestoreCollections.LIVE_ROOMS)
            .whereEqualTo("status", RoomStatus.LIVE.firestoreValue)
            .limit(200L)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, FirestoreCollections.LIVE_ROOMS)
                    close(error)
                    return@addSnapshotListener
                }
                val rooms = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(
                        EconomicLiveRoom::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }?.filter { it.status == RoomStatus.LIVE.firestoreValue && !it.privateRoom }
                    ?.sortedByDescending { it.popularityScore }
                    .orEmpty()
                trySend(rooms)
            }
        awaitClose { reg.remove() }
    }

    /** Real-time listener for an Agency structure (`/agents/{agentUid}`). */
    fun observeAgency(agentUid: String): Flow<Agency?> = callbackFlow {
        if (agentUid.isBlank() || auth.currentUser == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val path = "${FirestoreCollections.AGENCIES}/$agentUid"
        val reg = FirestoreCollections.agencyDoc(db, agentUid)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, path)
                    close(error)
                    return@addSnapshotListener
                }
                val agency = snap?.toObject(
                    Agency::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                trySend(agency)
            }
        awaitClose { reg.remove() }
    }
}

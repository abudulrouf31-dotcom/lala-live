package com.example.data.payroll

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.example.R
import com.example.data.UserProfile
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * Real-time Firestore Repository powering the complete P2P Payroll Payout Agent system:
 * - CEO per-country exchange rates & 3% withdrawal fee config (`payrollConfig/global`)
 * - CEO-authorized country-scoped Payroll Agents (`payrollAgents/{uid}`)
 * - Live Payroll Orders (`payrollOrders/{orderId}`) with atomic Grab, Paid Receipt upload,
 *   Host Receipt Confirmation (atomic 100% full gems credit to Payroll Agent's Withdrawal Diamonds!),
 *   and Host/Payroll Issue Disputes routed straight to CEO Admin Panel.
 */
class PayrollRepository(private val context: Context) {

    private val db: FirebaseFirestore =
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))

    private fun configRef() = db.collection("payrollConfig").document("global")
    private fun agentsCol() = db.collection("payrollAgents")
    private fun ordersCol() = db.collection("payrollOrders")

    fun observePayrollConfig(): Flow<PayrollConfig> = callbackFlow {
        val reg = configRef().addSnapshotListener { snap, err ->
            if (err != null) {
                trySend(PayrollConfig())
                return@addSnapshotListener
            }
            val parsed = snap?.toObject(PayrollConfig::class.java) ?: PayrollConfig()
            trySend(parsed)
        }
        awaitClose { reg.remove() }
    }

    suspend fun getPayrollConfigOnce(): PayrollConfig = runCatching {
        configRef().get().await().toObject(PayrollConfig::class.java) ?: PayrollConfig()
    }.getOrDefault(PayrollConfig())

    fun observeMyPayrollAgent(uid: String): Flow<PayrollAgentRecord?> = callbackFlow {
        if (uid.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val reg = agentsCol().document(uid).addSnapshotListener { snap, err ->
            if (err != null) {
                trySend(null)
                return@addSnapshotListener
            }
            if (snap == null || !snap.exists()) {
                trySend(null)
            } else {
                trySend(snap.toObject(PayrollAgentRecord::class.java))
            }
        }
        awaitClose { reg.remove() }
    }

    fun observeAllPayrollAgents(): Flow<List<PayrollAgentRecord>> = callbackFlow {
        val reg = agentsCol().limit(200).addSnapshotListener { snap, err ->
            if (err != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull { it.toObject(PayrollAgentRecord::class.java) }
                ?.sortedByDescending { it.active }
                ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    fun observeAvailableOrders(): Flow<List<PayrollOrder>> = callbackFlow {
        val reg = ordersCol()
            .whereEqualTo("status", "available")
            .limit(120)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { it.toObject(PayrollOrder::class.java) }
                    ?.sortedByDescending { it.createdAtMillis }
                    ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeMyPayrollOrders(agentUid: String): Flow<List<PayrollOrder>> = callbackFlow {
        if (agentUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = ordersCol()
            .whereEqualTo("payrollUid", agentUid)
            .limit(150)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { it.toObject(PayrollOrder::class.java) }
                    ?.sortedByDescending { it.createdAtMillis }
                    ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeMyHostPayrollOrders(hostUid: String): Flow<List<PayrollOrder>> = callbackFlow {
        if (hostUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = ordersCol()
            .whereEqualTo("hostUid", hostUid)
            .limit(80)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { it.toObject(PayrollOrder::class.java) }
                    ?.sortedByDescending { it.createdAtMillis }
                    ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllPayrollOrders(): Flow<List<PayrollOrder>> = callbackFlow {
        val reg = ordersCol()
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(200)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { it.toObject(PayrollOrder::class.java) }
                    ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Publishes a newly submitted withdrawal straight into the live Payroll Pool (`payrollOrders`)
     * with a generated 20-digit Order Number, CEO-configured 3% fee, and per-country rate.
     */
    suspend fun createPayrollOrderForWithdrawal(
        withdrawalRequestId: String,
        hostUid: String,
        hostName: String,
        hostLalaId: String,
        countryCode: String,
        countryName: String,
        payoutMethod: String,
        accountHolderName: String,
        accountNumber: String,
        grossGems: Long
    ): Result<PayrollOrder> = publishPayrollOrderWithDb(
        db = db,
        withdrawalRequestId = withdrawalRequestId,
        hostUid = hostUid,
        hostName = hostName,
        hostLalaId = hostLalaId,
        countryCode = countryCode,
        countryName = countryName,
        payoutMethod = payoutMethod,
        accountHolderName = accountHolderName,
        accountNumber = accountNumber,
        grossGems = grossGems
    )

    companion object {
        suspend fun publishPayrollOrderWithDb(
            db: FirebaseFirestore,
            withdrawalRequestId: String,
            hostUid: String,
            hostName: String,
            hostLalaId: String,
            countryCode: String,
            countryName: String,
            payoutMethod: String,
            accountHolderName: String,
            accountNumber: String,
            grossGems: Long
        ): Result<PayrollOrder> = runCatching {
            val cfg = runCatching {
                db.collection("payrollConfig").document("global").get().await()
                    .toObject(PayrollConfig::class.java) ?: PayrollConfig()
            }.getOrDefault(PayrollConfig())

            val nowMs = System.currentTimeMillis()
            val iso = countryCode.trim().uppercase(Locale.US).ifBlank { "PK" }
            val resolvedName = countryName.trim().ifBlank { cfg.nameForCountry(iso) }
            val flag = cfg.flagForCountry(iso)
            val canonicalMethod = PayrollPaymentMethodCatalog.canonicalMethodName(payoutMethod)
            val comp = PayrollCalculator.compute(grossGems, iso, canonicalMethod, cfg)
            val orderNum = PayrollCalculator.generateOrderNumber(nowMs)
            val docId = "po_${withdrawalRequestId.replace(Regex("[^a-zA-Z0-9_-]"), "").take(48)}"

            val order = PayrollOrder(
                id = docId,
                orderNumber = orderNum,
                withdrawalRequestId = withdrawalRequestId,
                hostUid = hostUid,
                hostName = hostName.ifBlank { "Host" }.take(60),
                hostLalaId = hostLalaId.take(24),
                countryCode = iso,
                countryName = resolvedName.take(60),
                countryFlag = flag,
                payoutMethod = canonicalMethod,
                accountHolderName = accountHolderName.trim().ifBlank { hostName.ifBlank { "Account Holder" } }.take(76),
                accountNumber = accountNumber.trim().take(110),
                grossGems = comp.grossGems,
                feePercent = comp.feePercent,
                orderIncomeGems = comp.orderIncomeGems,
                platformRewardGems = comp.platformRewardGems,
                grossUsd = comp.grossUsd,
                netUsd = comp.netUsd,
                currencyCode = comp.currencyCode,
                localRate = comp.localRate,
                grossLocalAmount = comp.grossLocalAmount,
                netLocalAmount = comp.netLocalAmount,
                status = "available",
                createdAtMillis = nowMs
            )

            db.collection("payrollOrders").document(docId).set(
                mapOf(
                    "orderNumber" to order.orderNumber,
                    "withdrawalRequestId" to order.withdrawalRequestId,
                    "hostUid" to order.hostUid,
                    "hostName" to order.hostName,
                    "hostLalaId" to order.hostLalaId,
                    "countryCode" to order.countryCode,
                    "countryName" to order.countryName,
                    "countryFlag" to order.countryFlag,
                    "payoutMethod" to order.payoutMethod,
                    "accountHolderName" to order.accountHolderName,
                    "accountNumber" to order.accountNumber,
                    "grossGems" to order.grossGems,
                    "feePercent" to order.feePercent,
                    "orderIncomeGems" to order.orderIncomeGems,
                    "platformRewardGems" to order.platformRewardGems,
                    "grossUsd" to order.grossUsd,
                    "netUsd" to order.netUsd,
                    "currencyCode" to order.currencyCode,
                    "localRate" to order.localRate,
                    "grossLocalAmount" to order.grossLocalAmount,
                    "netLocalAmount" to order.netLocalAmount,
                    "status" to "available",
                    "payrollUid" to "",
                    "payrollName" to "",
                    "payrollLalaId" to "",
                    "paymentTxRef" to "",
                    "paidAtMillis" to 0L,
                    "confirmedAtMillis" to 0L,
                    "issueReason" to "",
                    "issueReportedBy" to "",
                    "ceoResolutionNote" to "",
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            order
        }
    }

    suspend fun setOnlineGrabbing(agentUid: String, online: Boolean): Result<Unit> = runCatching {
        agentsCol().document(agentUid).update(
            mapOf(
                "onlineGrabbing" to online,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    /**
     * Atomic Grab Order: guarantees two Payroll Agents cannot grab the same order concurrently.
     * Moves order from `available` -> `to_pay` and binds to the Payroll Agent's "My order".
     */
    suspend fun grabOrderAtomic(order: PayrollOrder, agent: PayrollAgentRecord): Result<Unit> = runCatching {
        require(agent.active) { "Your Payroll account is not active." }
        require(agent.canHandleCountry(order.countryCode)) {
            "Your Payroll account is not authorized for ${order.countryFlag} ${order.countryName}."
        }
        require(order.hostUid != agent.agentUid) { "You cannot grab your own withdrawal order." }

        val orderRef = ordersCol().document(order.id)
        val wdRef = order.withdrawalRequestId.takeIf { it.isNotBlank() }?.let {
            db.collection("withdrawalRequests").document(it)
        }
        db.runTransaction { tx ->
            val snap = tx.get(orderRef)
            require(snap.exists()) { "Order no longer exists." }
            val currentStatus = snap.getString("status") ?: ""
            require(currentStatus == "available") { "Order was already grabbed by another Payroll Agent." }

            tx.update(
                orderRef,
                mapOf(
                    "status" to "to_pay",
                    "payrollUid" to agent.agentUid,
                    "payrollName" to agent.displayName.take(60),
                    "payrollLalaId" to agent.lalaId.take(24),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (wdRef != null) {
                val wdSnap = tx.get(wdRef)
                if (wdSnap.exists()) {
                    val wdStatus = wdSnap.getString("status") ?: ""
                    if (wdStatus != "paid" && wdStatus != "rejected") {
                        tx.update(
                            wdRef,
                            mapOf(
                                "status" to "processing",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }
            null
        }.await()
    }

    /**
     * Payroll Agent confirms they paid the Host's account, optionally attaching a compressed payment receipt.
     * Moves order `to_pay` -> `host_confirming` and pushes a real-time notification to the Host!
     */
    suspend fun markOrderPaidByPayroll(
        order: PayrollOrder,
        receiptUri: Uri?,
        txRef: String
    ): Result<Unit> = runCatching {
        val dataUrl = receiptUri?.let { encodeReceiptThumbnail(it) }
        val nowMs = System.currentTimeMillis()
        val updates = mutableMapOf<String, Any>(
            "status" to "host_confirming",
            "paymentTxRef" to txRef.trim().take(80),
            "paidAtMillis" to nowMs,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (!dataUrl.isNullOrBlank()) {
            updates["paymentReceiptDataUrl"] = dataUrl
        }
        ordersCol().document(order.id).update(updates).await()

        // Notify the withdrawing Host immediately so they can verify and confirm receipt!
        val amtLabel = PayrollCalculator.formatPayoutAmount(order.currencyCode, order.netLocalAmount)
        runCatching {
            db.collection("users").document(order.hostUid)
                .collection("notifications")
                .document("pay_${order.id}")
                .set(
                    mapOf(
                        "userId" to order.hostUid,
                        "category" to "withdrawal_notification",
                        "title" to "Withdrawal Paid — Please Confirm Receipt",
                        "body" to "Order #${order.orderNumber}: $amtLabel sent to your ${order.payoutMethod} (${order.accountNumber}). Open My Income to confirm receipt or report Not Received.",
                        "verifiedOfficial" to false,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    /**
     * Payroll Agent reports an issue (e.g., wrong account number / bank account closed) -> escalates to CEO!
     */
    suspend fun reportIssueByPayroll(order: PayrollOrder, reason: String): Result<Unit> = runCatching {
        val clean = reason.trim().take(240)
        require(clean.length >= 3) { "Please describe the issue (e.g., wrong account number)." }
        ordersCol().document(order.id).update(
            mapOf(
                "status" to "issue",
                "issueReason" to clean,
                "issueReportedBy" to "payroll",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        order.withdrawalRequestId.takeIf { it.isNotBlank() }?.let { wdId ->
            runCatching {
                db.collection("withdrawalRequests").document(wdId).update(
                    mapOf(
                        "status" to "under_review",
                        "reviewNote" to "Payroll issue: $clean".take(200),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    /**
     * Host confirms they RECEIVED the payment!
     * Atomic Firestore Transaction:
     * 1. Marks payrollOrders/{id} -> `completed`
     * 2. Decrements Host's `pendingWithdrawalDiamonds`
     * 3. Credits 100% of `grossGems` straight into Payroll Agent's `withdrawalDiamonds` + `rewardPointsBalance`
     * 4. Increments `payrollAgents/{payrollUid}` totalGemIncome, totalPlatformRewards, completedOrdersCount
     * 5. Marks linked `withdrawalRequests/{id}` -> `paid`
     */
    suspend fun confirmReceiptByHostAtomic(hostUid: String, order: PayrollOrder): Result<Unit> = runCatching {
        require(order.hostUid == hostUid) { "Only the withdrawing Host can confirm this payout." }
        require(order.payrollUid.isNotBlank()) { "No Payroll Agent assigned to this order." }
        val orderRef = ordersCol().document(order.id)
        val hostRef = db.collection("users").document(hostUid)
        val agentUserRef = db.collection("users").document(order.payrollUid)
        val agentRecordRef = agentsCol().document(order.payrollUid)
        val wdRef = order.withdrawalRequestId.takeIf { it.isNotBlank() }?.let {
            db.collection("withdrawalRequests").document(it)
        }
        val nowMs = System.currentTimeMillis()

        db.runTransaction { tx ->
            val ordSnap = tx.get(orderRef)
            require(ordSnap.getString("status") == "host_confirming") {
                "Order is not awaiting host confirmation."
            }
            val hostSnap = tx.get(hostRef)
            val curPending = (hostSnap.getLong("pendingWithdrawalDiamonds") ?: 0L).coerceAtLeast(0L)
            val nextPending = (curPending - order.grossGems).coerceAtLeast(0L)

            val wdExists = wdRef?.let { tx.get(it).exists() } == true

            tx.update(
                orderRef,
                mapOf(
                    "status" to "completed",
                    "confirmedAtMillis" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                hostRef,
                mapOf(
                    "pendingWithdrawalDiamonds" to nextPending,
                    "lastPayrollOrderId" to order.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Credit 100% of full withdrawal diamonds into Payroll Agent's withdrawal wallet without reading private user fields!
            tx.update(
                agentUserRef,
                mapOf(
                    "withdrawalDiamonds" to FieldValue.increment(order.grossGems),
                    "rewardPointsBalance" to FieldValue.increment(order.grossGems),
                    "lastPayrollOrderId" to order.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                agentRecordRef,
                mapOf(
                    "totalGemIncome" to FieldValue.increment(order.grossGems),
                    "totalPlatformRewards" to FieldValue.increment(order.platformRewardGems),
                    "completedOrdersCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (wdRef != null && wdExists) {
                tx.update(
                    wdRef,
                    mapOf(
                        "status" to "paid",
                        "reviewNote" to "Confirmed by Host via Payroll Order #${order.orderNumber}".take(200),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            null
        }.await()
    }

    /**
     * Host taps "Not Received" -> moves order to `issue` and escalates immediately to CEO Admin Panel!
     */
    suspend fun reportNotReceivedByHost(hostUid: String, order: PayrollOrder, reason: String): Result<Unit> = runCatching {
        require(order.hostUid == hostUid) { "Only the withdrawing Host can dispute this order." }
        val clean = reason.trim().ifBlank { "Host reported payment not received" }.take(240)
        ordersCol().document(order.id).update(
            mapOf(
                "status" to "issue",
                "issueReason" to clean,
                "issueReportedBy" to "host",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        order.withdrawalRequestId.takeIf { it.isNotBlank() }?.let { wdId ->
            runCatching {
                db.collection("withdrawalRequests").document(wdId).update(
                    mapOf(
                        "status" to "under_review",
                        "reviewNote" to "Host dispute: $clean".take(200),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    // --- CEO ADMIN CONTROLS ---

    suspend fun ceoSavePayrollConfig(actorUid: String, config: PayrollConfig): Result<Unit> = runCatching {
        configRef().set(
            mapOf(
                "withdrawalFeePercent" to config.withdrawalFeePercent.coerceIn(0.0, 25.0),
                "gemsPerUsd" to config.gemsPerUsd.coerceAtLeast(100L),
                "countryRates" to config.countryRates,
                "countryCurrencies" to config.countryCurrencies,
                "countryNames" to config.countryNames,
                "countryFlags" to config.countryFlags,
                "updatedByUid" to actorUid,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun ceoAssignOrUpdatePayrollAgent(
        actorUid: String,
        targetUser: UserProfile,
        active: Boolean,
        allowedCountries: List<String>,
        allowedCountryFlags: List<String>
    ): Result<Unit> = runCatching {
        val ref = agentsCol().document(targetUser.userId)
        val snap = ref.get().await()
        val safeCountries = allowedCountries.ifEmpty { listOf("ALL") }
        val safeFlags = allowedCountryFlags.ifEmpty { listOf("🌍") }
        val payload = mutableMapOf<String, Any>(
            "agentUid" to targetUser.userId,
            "displayName" to targetUser.displayName.ifBlank { "Payroll Agent" }.take(60),
            "lalaId" to targetUser.lalaId.take(24),
            "active" to active,
            "allowedCountries" to safeCountries,
            "allowedCountryFlags" to safeFlags,
            "assignedByUid" to actorUid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        targetUser.email?.let { payload["email"] = it.take(120) }
        if (!snap.exists()) {
            payload["onlineGrabbing"] = true
            payload["totalGemIncome"] = 0L
            payload["totalPlatformRewards"] = 0L
            payload["completedOrdersCount"] = 0
            payload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(payload).await()
        } else {
            ref.update(payload).await()
        }
    }

    suspend fun ceoResolveIssueCreditPayrollAtomic(
        actorUid: String,
        order: PayrollOrder,
        note: String
    ): Result<Unit> = runCatching {
        require(order.payrollUid.isNotBlank()) { "No Payroll Agent assigned to credit." }
        val orderRef = ordersCol().document(order.id)
        val hostRef = db.collection("users").document(order.hostUid)
        val agentUserRef = db.collection("users").document(order.payrollUid)
        val agentRecordRef = agentsCol().document(order.payrollUid)
        val wdRef = order.withdrawalRequestId.takeIf { it.isNotBlank() }?.let {
            db.collection("withdrawalRequests").document(it)
        }
        val nowMs = System.currentTimeMillis()
        db.runTransaction { tx ->
            val ordSnap = tx.get(orderRef)
            val st = ordSnap.getString("status") ?: ""
            require(st != "completed" && st != "rejected") { "Order already finalized ($st)." }
            val hostSnap = tx.get(hostRef)
            val curPending = (hostSnap.getLong("pendingWithdrawalDiamonds") ?: 0L).coerceAtLeast(0L)
            val wdExists = wdRef?.let { tx.get(it).exists() } == true

            tx.update(
                orderRef,
                mapOf(
                    "status" to "completed",
                    "confirmedAtMillis" to nowMs,
                    "ceoResolutionNote" to note.ifBlank { "Approved by CEO — Gems released to Payroll Agent" }.take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                hostRef,
                mapOf(
                    "pendingWithdrawalDiamonds" to (curPending - order.grossGems).coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                agentUserRef,
                mapOf(
                    "withdrawalDiamonds" to FieldValue.increment(order.grossGems),
                    "rewardPointsBalance" to FieldValue.increment(order.grossGems),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                agentRecordRef,
                mapOf(
                    "totalGemIncome" to FieldValue.increment(order.grossGems),
                    "totalPlatformRewards" to FieldValue.increment(order.platformRewardGems),
                    "completedOrdersCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (wdRef != null && wdExists) {
                tx.update(
                    wdRef,
                    mapOf(
                        "status" to "paid",
                        "approvedByUid" to actorUid,
                        "reviewNote" to note.ifBlank { "CEO resolved Payroll Order #${order.orderNumber} -> Paid" }.take(200),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            null
        }.await()
    }

    suspend fun ceoResolveIssueRefundHostAtomic(
        actorUid: String,
        order: PayrollOrder,
        note: String
    ): Result<Unit> = runCatching {
        val orderRef = ordersCol().document(order.id)
        val hostRef = db.collection("users").document(order.hostUid)
        val wdRef = order.withdrawalRequestId.takeIf { it.isNotBlank() }?.let {
            db.collection("withdrawalRequests").document(it)
        }
        db.runTransaction { tx ->
            val ordSnap = tx.get(orderRef)
            val st = ordSnap.getString("status") ?: ""
            require(st != "completed" && st != "rejected") { "Order already finalized ($st)." }
            val hostSnap = tx.get(hostRef)
            val curPending = (hostSnap.getLong("pendingWithdrawalDiamonds") ?: 0L).coerceAtLeast(0L)
            val wdExists = wdRef?.let { tx.get(it).exists() } == true

            tx.update(
                orderRef,
                mapOf(
                    "status" to "rejected",
                    "ceoResolutionNote" to note.ifBlank { "Rejected by CEO — Diamonds refunded to Host" }.take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                hostRef,
                mapOf(
                    "withdrawalDiamonds" to FieldValue.increment(order.grossGems),
                    "rewardPointsBalance" to FieldValue.increment(order.grossGems),
                    "pendingWithdrawalDiamonds" to (curPending - order.grossGems).coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (wdRef != null && wdExists) {
                tx.update(
                    wdRef,
                    mapOf(
                        "status" to "rejected",
                        "approvedByUid" to actorUid,
                        "reviewNote" to note.ifBlank { "CEO rejected Payroll Order #${order.orderNumber} & refunded" }.take(200),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            null
        }.await()
    }

    suspend fun ceoReturnOrderToPool(order: PayrollOrder, note: String): Result<Unit> = runCatching {
        ordersCol().document(order.id).update(
            mapOf(
                "status" to "available",
                "payrollUid" to "",
                "payrollName" to "",
                "payrollLalaId" to "",
                "issueReason" to "",
                "issueReportedBy" to "",
                "ceoResolutionNote" to note.ifBlank { "Returned to Payroll Pool by CEO" }.take(240),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    private suspend fun encodeReceiptThumbnail(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openInputStream(uri) ?: return@runCatching null
            val original = stream.use { BitmapFactory.decodeStream(it) } ?: return@runCatching null
            val maxDim = 480f
            val scale = minOf(maxDim / original.width.coerceAtLeast(1), maxDim / original.height.coerceAtLeast(1), 1f)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    original,
                    (original.width * scale).toInt().coerceAtLeast(1),
                    (original.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                original
            }
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 72, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            "data:image/jpeg;base64,$b64"
        }.getOrNull()
    }
}

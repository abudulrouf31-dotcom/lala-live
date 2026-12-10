package com.example.data.agent

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.*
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

class AgentManagementRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    private fun requireUid(): String = auth.currentUser?.uid ?: throw IllegalStateException("Not signed in")

    fun isCurrentUserCeo(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email.equals(CEO_ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
    }

    private suspend fun <T> safeCall(
        op: OperationType,
        path: String,
        block: suspend () -> T
    ): Result<T> {
        return try {
            Result.success(block())
        } catch (e: CancellationException) {
            val fs = generateSequence<Throwable>(e) { it.cause }
                .firstOrNull { it is FirebaseFirestoreException }
            if (fs != null) {
                handleFirestoreError(fs, op, path)
                Result.failure(fs)
            } else throw e
        } catch (e: Exception) {
            handleFirestoreError(e, op, path)
            Result.failure(e)
        }
    }

    private suspend fun writeAuditLog(actionType: String, targetId: String, summary: String) {
        val actor = auth.currentUser ?: return
        runCatching {
            val id = "alog_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            db.collection("auditLogs").document(id).set(
                mapOf(
                    "actorUid" to actor.uid,
                    "actorName" to (actor.displayName ?: actor.email ?: "CEO").take(60),
                    "actorRole" to if (isCurrentUserCeo()) "ceo" else "agent",
                    "actionType" to actionType.take(60),
                    "targetId" to targetId.take(128),
                    "summary" to summary.take(300),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    private suspend fun sendNotification(targetUid: String, title: String, body: String, category: String = "system_message") {
        if (targetUid.isBlank()) return
        runCatching {
            val nid = "ntf_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            db.collection("users").document(targetUid).collection("notifications").document(nid).set(
                mapOf(
                    "userId" to targetUid,
                    "category" to category,
                    "title" to title.take(100),
                    "body" to body.take(400),
                    "verifiedOfficial" to isCurrentUserCeo(),
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    // =========================================================================
    // 1. REAL-TIME OBSERVERS (SCOPED & BOUNDED)
    // =========================================================================

    fun observeMyAgentWallet(agentUid: String): Flow<AgentWallet?> = callbackFlow {
        val reg = db.collection("agentWallets").document(agentUid)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, "agentWallets/$agentUid")
                    trySend(null)
                    return@addSnapshotListener
                }
                val wallet = snap?.takeIf { it.exists() }
                    ?.toObject(AgentWallet::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                trySend(wallet)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllAgentWallets(limit: Long = 100L): Flow<List<AgentWallet>> = callbackFlow {
        val reg = db.collection("agentWallets")
            .orderBy("totalEarnedCoins", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(10L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "agentWallets")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                trySend(
                    snap?.documents?.mapNotNull {
                        it.toObject(AgentWallet::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } ?: emptyList()
                )
            }
        awaitClose { reg.remove() }
    }

    fun observeSubAgencies(parentAgentUid: String, limit: Long = 150L): Flow<List<AgentProfile>> = callbackFlow {
        val reg = db.collection("agents")
            .whereEqualTo("parentAgentUid", parentAgentUid)
            .limit(limit.coerceIn(10L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.LIST, "agents")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(AgentProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.accumulatedEarnings } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeCommissionLedger(agentUid: String?, allForCeo: Boolean, limit: Long = 150L): Flow<List<AgentCommissionLedgerEntry>> = callbackFlow {
        val safeLimit = limit.coerceIn(20L, 250L)
        val query = if (allForCeo) {
            db.collection("agentCommissionLedger").orderBy("createdAt", Query.Direction.DESCENDING).limit(safeLimit)
        } else {
            db.collection("agentCommissionLedger").whereEqualTo("agentUid", agentUid ?: "").limit(safeLimit)
        }
        val reg = query.addSnapshotListener { snap, error ->
            if (error != null) {
                handleFirestoreError(error, OperationType.LIST, "agentCommissionLedger")
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(AgentCommissionLedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }?.sortedByDescending { it.createdAt?.seconds ?: (it.createdAtMillis / 1000L) } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    fun observeAgencyTransferRequests(myUid: String, allForCeo: Boolean, limit: Long = 100L): Flow<List<AgencyTransferRequest>> = callbackFlow {
        val safeLimit = limit.coerceIn(20L, 200L)
        if (allForCeo) {
            val reg = db.collection("agencyTransferRequests")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(safeLimit)
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    trySend(snap?.documents?.mapNotNull {
                        it.toObject(AgencyTransferRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } ?: emptyList())
                }
            awaitClose { reg.remove() }
        } else {
            val byRequester = mutableMapOf<String, AgencyTransferRequest>()
            val byFrom = mutableMapOf<String, AgencyTransferRequest>()
            fun emitMerged() {
                trySend((byRequester + byFrom).values.sortedByDescending { it.createdAt?.seconds ?: 0L })
            }
            val r1 = db.collection("agencyTransferRequests").whereEqualTo("requestedByUid", myUid).limit(safeLimit)
                .addSnapshotListener { snap, _ ->
                    byRequester.clear()
                    snap?.documents?.mapNotNull { it.toObject(AgencyTransferRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                        ?.forEach { byRequester[it.id] = it }
                    emitMerged()
                }
            val r2 = db.collection("agencyTransferRequests").whereEqualTo("fromAgentUid", myUid).limit(safeLimit)
                .addSnapshotListener { snap, _ ->
                    byFrom.clear()
                    snap?.documents?.mapNotNull { it.toObject(AgencyTransferRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                        ?.forEach { byFrom[it.id] = it }
                    emitMerged()
                }
            awaitClose { r1.remove(); r2.remove() }
        }
    }

    fun observeAgencyRemovalRequests(myUid: String, allForCeo: Boolean, limit: Long = 100L): Flow<List<AgencyRemovalRequest>> = callbackFlow {
        val safeLimit = limit.coerceIn(20L, 200L)
        if (allForCeo) {
            val reg = db.collection("agencyRemovalRequests")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(safeLimit)
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    trySend(snap?.documents?.mapNotNull {
                        it.toObject(AgencyRemovalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } ?: emptyList())
                }
            awaitClose { reg.remove() }
        } else {
            val byAgent = mutableMapOf<String, AgencyRemovalRequest>()
            val byOwner = mutableMapOf<String, AgencyRemovalRequest>()
            fun emitMerged() {
                trySend((byAgent + byOwner).values.sortedByDescending { it.createdAt?.seconds ?: 0L })
            }
            val r1 = db.collection("agencyRemovalRequests").whereEqualTo("currentAgentUid", myUid).limit(safeLimit)
                .addSnapshotListener { snap, _ ->
                    byAgent.clear()
                    snap?.documents?.mapNotNull { it.toObject(AgencyRemovalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                        ?.forEach { byAgent[it.id] = it }
                    emitMerged()
                }
            val r2 = db.collection("agencyRemovalRequests").whereEqualTo("agencyOwnerUid", myUid).limit(safeLimit)
                .addSnapshotListener { snap, _ ->
                    byOwner.clear()
                    snap?.documents?.mapNotNull { it.toObject(AgencyRemovalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                        ?.forEach { byOwner[it.id] = it }
                    emitMerged()
                }
            awaitClose { r1.remove(); r2.remove() }
        }
    }

    fun observeHostTransferRequests(myUid: String, allForCeo: Boolean, limit: Long = 100L): Flow<List<HostTransferRequest>> = callbackFlow {
        val safeLimit = limit.coerceIn(20L, 200L)
        val query = if (allForCeo) {
            db.collection("hostTransferRequests").orderBy("createdAt", Query.Direction.DESCENDING).limit(safeLimit)
        } else {
            db.collection("hostTransferRequests").whereEqualTo("requestedByUid", myUid).limit(safeLimit)
        }
        val reg = query.addSnapshotListener { snap, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            trySend(
                snap?.documents?.mapNotNull {
                    it.toObject(HostTransferRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
            )
        }
        awaitClose { reg.remove() }
    }

    fun observeHostRemovalRequests(myUid: String, allForCeo: Boolean, limit: Long = 100L): Flow<List<HostRemovalRequest>> = callbackFlow {
        val safeLimit = limit.coerceIn(20L, 200L)
        if (allForCeo) {
            val reg = db.collection("hostRemovalRequests")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(safeLimit)
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    trySend(snap?.documents?.mapNotNull {
                        it.toObject(HostRemovalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } ?: emptyList())
                }
            awaitClose { reg.remove() }
        } else {
            val byAgent = mutableMapOf<String, HostRemovalRequest>()
            val byHost = mutableMapOf<String, HostRemovalRequest>()
            fun emitMerged() {
                trySend((byAgent + byHost).values.sortedByDescending { it.createdAt?.seconds ?: 0L })
            }
            val r1 = db.collection("hostRemovalRequests").whereEqualTo("agentUid", myUid).limit(safeLimit)
                .addSnapshotListener { snap, _ ->
                    byAgent.clear()
                    snap?.documents?.mapNotNull { it.toObject(HostRemovalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                        ?.forEach { byAgent[it.id] = it }
                    emitMerged()
                }
            val r2 = db.collection("hostRemovalRequests").whereEqualTo("hostUid", myUid).limit(safeLimit)
                .addSnapshotListener { snap, _ ->
                    byHost.clear()
                    snap?.documents?.mapNotNull { it.toObject(HostRemovalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                        ?.forEach { byHost[it.id] = it }
                    emitMerged()
                }
            awaitClose { r1.remove(); r2.remove() }
        }
    }

    fun observeAgentWithdrawals(agentUid: String, allForCeo: Boolean, limit: Long = 100L): Flow<List<AgentWithdrawalRequest>> = callbackFlow {
        val safeLimit = limit.coerceIn(20L, 200L)
        val query = if (allForCeo) {
            db.collection("agentWithdrawals").orderBy("createdAt", Query.Direction.DESCENDING).limit(safeLimit)
        } else {
            db.collection("agentWithdrawals").whereEqualTo("agentUid", agentUid).limit(safeLimit)
        }
        val reg = query.addSnapshotListener { snap, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            trySend(
                snap?.documents?.mapNotNull {
                    it.toObject(AgentWithdrawalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.sortedByDescending { it.createdAt?.seconds ?: 0L } ?: emptyList()
            )
        }
        awaitClose { reg.remove() }
    }

    fun observeManagedHostsForAgency(agencyUid: String, limit: Long = 150L): Flow<List<HostRecord>> = callbackFlow {
        val reg = db.collection("hosts")
            .whereEqualTo("agencyUid", agencyUid)
            .limit(limit.coerceIn(20L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                trySend(
                    snap?.documents?.mapNotNull {
                        it.toObject(HostRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    }?.sortedByDescending { it.totalPointsEarned } ?: emptyList()
                )
            }
        awaitClose { reg.remove() }
    }

    // =========================================================================
    // 2. CEO PANEL OPERATIONS (STRICT CEO CONTROL OVER ALL AGENTS & HIERARCHIES)
    // =========================================================================

    suspend fun ceoCreateOrPromoteAgent(
        targetUser: UserProfile,
        agencyName: String,
        country: String,
        commissionRate: Int,
        agentLevel: String,
        canCreateSubAgency: Boolean,
        canManageSubAgencies: Boolean,
        canTransferAgencies: Boolean,
        canApproveHostRequests: Boolean,
        existingAgencies: List<AgentProfile>
    ): Result<AgentProfile> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can create or promote Agents"))
        val ceoUid = requireUid()
        val safeRate = commissionRate.coerceIn(0, 50)
        val cleanName = agencyName.trim().take(80)
        if (cleanName.length < 2) return Result.failure(IllegalArgumentException("Agency name must be at least 2 characters"))

        return safeCall(OperationType.WRITE, "agents/${targetUser.userId}") {
            val agentRef = db.collection("agents").document(targetUser.userId)
            val existingSnap = agentRef.get().await()
            val existing = existingSnap.toObject(AgentProfile::class.java)

            val existingCodes = existingAgencies.map { it.inviteCode }.toSet()
            val existingIdCodes = existingAgencies.mapNotNull { it.agencyIdCode }.toSet()
            val inviteCode = existing?.inviteCode?.takeIf { it.length >= 4 }
                ?: AgentHierarchyAndCommissionEngine.generateUniqueAgencyCode(cleanName, existingCodes, targetUser.userId.hashCode())
            val agencyIdCode = existing?.agencyIdCode?.takeIf { it.isNotBlank() }
                ?: AgentHierarchyAndCommissionEngine.generateUniqueAgencyIdCode(existingIdCodes, targetUser.userId.hashCode())

            val nowMillis = System.currentTimeMillis()
            val agentMap = mutableMapOf<String, Any?>(
                "agentUid" to targetUser.userId,
                "agencyName" to cleanName,
                "country" to country.trim().ifBlank { "Global" }.take(40),
                "agentLevel" to agentLevel.takeIf { it in listOf("D", "C", "B", "A", "S") }.orEmpty().ifBlank { "A" },
                "commissionRate" to safeRate,
                "inviteCode" to inviteCode,
                "status" to "approved",
                "hostCount" to (existing?.hostCount ?: 0),
                "subAgentCount" to (existing?.subAgentCount ?: 0),
                "earnedToday" to (existing?.earnedToday ?: 0),
                "accumulatedEarnings" to (existing?.accumulatedEarnings ?: 0),
                "agencyIdCode" to agencyIdCode,
                "ownerName" to targetUser.displayName.take(60),
                "ownerLalaId" to targetUser.lalaId.take(24),
                "dailyTargetPoints" to (existing?.dailyTargetPoints ?: 500_000),
                "monthlyTargetPoints" to (existing?.monthlyTargetPoints ?: 15_000_000),
                "enabled" to true,
                "parentAgentUid" to existing?.parentAgentUid,
                "parentAgencyName" to existing?.parentAgencyName,
                "agentPrivilegeActive" to true,
                "agentPrivilegeStatus" to "active",
                "canCreateSubAgency" to canCreateSubAgency,
                "canManageSubAgencies" to canManageSubAgencies,
                "canTransferAgencies" to canTransferAgencies,
                "canApproveHostRequests" to canApproveHostRequests,
                "subAgencyCount" to (existing?.subAgencyCount ?: 0),
                "hierarchyDepth" to (existing?.hierarchyDepth ?: 0),
                "agentActivatedByUid" to ceoUid,
                "agentActivatedAtMillis" to nowMillis,
                "createdAt" to (existing?.createdAt ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            agentRef.set(agentMap, SetOptions.merge()).await()

            // Initialize separate Agent Earnings Wallet if it does not exist yet
            val walletRef = db.collection("agentWallets").document(targetUser.userId)
            val walletSnap = walletRef.get().await()
            if (!walletSnap.exists()) {
                walletRef.set(
                    mapOf(
                        "agentUid" to targetUser.userId,
                        "agencyName" to cleanName,
                        "totalEarnedCoins" to 0L,
                        "availableCoins" to 0L,
                        "pendingCoins" to 0L,
                        "withdrawnCoins" to 0L,
                        "todayEarnedCoins" to 0L,
                        "todayDateKey" to AgentHierarchyAndCommissionEngine.formatUtcDateKey(nowMillis),
                        "hostCommissionTotal" to 0L,
                        "subAgencyCommissionTotal" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                walletRef.update(
                    mapOf(
                        "agencyName" to cleanName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Update user record agency metadata
            runCatching {
                db.collection("users").document(targetUser.userId).update(
                    mapOf(
                        "agentActive" to true,
                        "agencyName" to cleanName,
                        "agencyCode" to inviteCode,
                        "agencyIdCode" to agencyIdCode,
                        "agentLevel" to agentLevel,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            writeAuditLog(
                actionType = "ceo_agent_activated",
                targetId = targetUser.userId,
                summary = "CEO activated Agent $cleanName ($agencyIdCode) at $safeRate% • canCreateSubAgency=$canCreateSubAgency"
            )
            sendNotification(
                targetUid = targetUser.userId,
                title = "Agent Privilege Activated",
                body = "CEO activated your LALA LIVE Agent account ($cleanName, $safeRate%). Open Me → Agent to access your Agent Dashboard."
            )

            AgentProfile(
                id = targetUser.userId,
                agentUid = targetUser.userId,
                agencyName = cleanName,
                country = country,
                agentLevel = agentLevel,
                commissionRate = safeRate,
                inviteCode = inviteCode,
                status = "approved",
                agencyIdCode = agencyIdCode,
                ownerName = targetUser.displayName,
                ownerLalaId = targetUser.lalaId,
                enabled = true,
                agentPrivilegeActive = true,
                agentPrivilegeStatus = "active",
                canCreateSubAgency = canCreateSubAgency,
                canManageSubAgencies = canManageSubAgencies,
                canTransferAgencies = canTransferAgencies,
                canApproveHostRequests = canApproveHostRequests
            )
        }
    }

    suspend fun ceoUpdateAgentPermissions(
        agentUid: String,
        agencyName: String,
        commissionRate: Int,
        agentLevel: String,
        agentPrivilegeActive: Boolean,
        agentPrivilegeStatus: String,
        canCreateSubAgency: Boolean,
        canManageSubAgencies: Boolean,
        canTransferAgencies: Boolean,
        canApproveHostRequests: Boolean
    ): Result<Unit> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can modify Agent permissions"))
        val safeRate = commissionRate.coerceIn(0, 50)
        val safeStatus = if (agentPrivilegeStatus in listOf("none", "active", "suspended", "removed")) agentPrivilegeStatus else "active"
        return safeCall(OperationType.UPDATE, "agents/$agentUid") {
            db.collection("agents").document(agentUid).update(
                mapOf(
                    "commissionRate" to safeRate,
                    "agentLevel" to agentLevel.takeIf { it in listOf("D", "C", "B", "A", "S") }.orEmpty().ifBlank { "A" },
                    "agentPrivilegeActive" to agentPrivilegeActive,
                    "agentPrivilegeStatus" to safeStatus,
                    "canCreateSubAgency" to (agentPrivilegeActive && canCreateSubAgency),
                    "canManageSubAgencies" to (agentPrivilegeActive && canManageSubAgencies),
                    "canTransferAgencies" to (agentPrivilegeActive && canTransferAgencies),
                    "canApproveHostRequests" to canApproveHostRequests,
                    "enabled" to (safeStatus != "suspended"),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(
                actionType = "ceo_agent_permissions_updated",
                targetId = agentUid,
                summary = "CEO updated Agent $agencyName: status=$safeStatus, rate=$safeRate%, canCreateSubAgency=$canCreateSubAgency"
            )
            sendNotification(
                targetUid = agentUid,
                title = "Agent Permissions Updated",
                body = "Your Agent status is now ${safeStatus.uppercase()} (Rate: $safeRate%, Sub-Agency Creation: ${if (agentPrivilegeActive && canCreateSubAgency) "ON" else "OFF"})."
            )
        }
    }

    /**
     * CEO Remove Agent — NEVER deletes child agencies or financial records.
     * CEO chooses whether child agencies become directly managed (`reassignToAgentUid == null`)
     * or reassigned to another active Agent.
     */
    suspend fun ceoRemoveAgentPreserveChildren(
        agent: AgentProfile,
        reassignToAgent: AgentProfile?,
        reason: String
    ): Result<Int> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can remove Agents"))
        return safeCall(OperationType.UPDATE, "agents/${agent.agentUid}") {
            val childrenSnap = db.collection("agents")
                .whereEqualTo("parentAgentUid", agent.agentUid)
                .get().await()
            val batch = db.batch()
            val agentRef = db.collection("agents").document(agent.agentUid)
            batch.update(
                agentRef,
                mapOf(
                    "agentPrivilegeActive" to false,
                    "agentPrivilegeStatus" to "removed",
                    "canCreateSubAgency" to false,
                    "canManageSubAgencies" to false,
                    "canTransferAgencies" to false,
                    "subAgencyCount" to 0,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            var reassignedCount = 0
            childrenSnap.documents.forEach { childDoc ->
                if (childDoc.id != reassignToAgent?.agentUid) {
                    val updates = mutableMapOf<String, Any>(
                        "parentAgentUid" to (reassignToAgent?.agentUid ?: ""),
                        "parentAgencyName" to (reassignToAgent?.agencyName ?: ""),
                        "hierarchyDepth" to if (reassignToAgent != null) (reassignToAgent.hierarchyDepth + 1) else 0,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    batch.update(childDoc.reference, updates)
                    reassignedCount++
                }
            }
            if (reassignToAgent != null && reassignedCount > 0) {
                batch.update(
                    db.collection("agents").document(reassignToAgent.agentUid),
                    mapOf(
                        "subAgencyCount" to FieldValue.increment(reassignedCount.toLong()),
                        "subAgentCount" to FieldValue.increment(reassignedCount.toLong()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            val targetDesc = reassignToAgent?.agencyName ?: "Direct CEO Management"
            writeAuditLog(
                actionType = "ceo_agent_removed",
                targetId = agent.agentUid,
                summary = "CEO removed Agent ${agent.agencyName}; $reassignedCount child agencies preserved & moved to $targetDesc. Reason: ${reason.take(120)}"
            )
            sendNotification(
                targetUid = agent.agentUid,
                title = "Agent Privileges Revoked",
                body = "Your Agent privileges were revoked by CEO. Your historical earnings and wallet records remain intact."
            )
            reassignedCount
        }
    }

    /**
     * CEO Direct Agency Transfer / Assignment with strict circular hierarchy validation.
     * Preserves all historical balances and commission ledger entries.
     */
    suspend fun ceoTransferAgency(
        agency: AgentProfile,
        targetParentAgent: AgentProfile?,
        allAgencies: List<AgentProfile>,
        reason: String
    ): Result<Unit> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can directly transfer agencies"))
        val byUid = allAgencies.associateBy { it.agentUid }
        if (AgentHierarchyAndCommissionEngine.wouldCreateHierarchyCycle(agency.agentUid, targetParentAgent?.agentUid, byUid)) {
            return Result.failure(IllegalArgumentException("Transfer rejected: would create a circular agency hierarchy"))
        }
        return safeCall(OperationType.UPDATE, "agents/${agency.agentUid}") {
            val oldParentUid = agency.parentAgentUid?.takeIf { it.isNotBlank() }
            val newParentUid = targetParentAgent?.agentUid?.takeIf { it.isNotBlank() }
            val newDepth = AgentHierarchyAndCommissionEngine.computeHierarchyDepth(newParentUid, byUid)

            val batch = db.batch()
            batch.update(
                db.collection("agents").document(agency.agentUid),
                mapOf(
                    "parentAgentUid" to (newParentUid ?: ""),
                    "parentAgencyName" to (targetParentAgent?.agencyName ?: ""),
                    "hierarchyDepth" to newDepth,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (oldParentUid != null && oldParentUid != newParentUid) {
                batch.update(
                    db.collection("agents").document(oldParentUid),
                    mapOf(
                        "subAgencyCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            if (newParentUid != null && newParentUid != oldParentUid) {
                batch.update(
                    db.collection("agents").document(newParentUid),
                    mapOf(
                        "subAgencyCount" to FieldValue.increment(1L),
                        "subAgentCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            writeAuditLog(
                actionType = "ceo_agency_transferred",
                targetId = agency.agentUid,
                summary = "CEO transferred ${agency.agencyName} to ${targetParentAgent?.agencyName ?: "Direct CEO Management"} (${reason.take(120)})"
            )
            sendNotification(
                targetUid = agency.agentUid,
                title = "Agency Assignment Updated",
                body = "Your agency ${agency.agencyName} is now managed under ${targetParentAgent?.agencyName ?: "Direct Platform Management"}."
            )
        }
    }

    suspend fun ceoReviewAgencyTransferRequest(
        request: AgencyTransferRequest,
        approve: Boolean,
        note: String,
        allAgencies: List<AgentProfile>
    ): Result<Unit> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can review agency transfers"))
        val ceoUid = requireUid()
        if (approve) {
            val agency = allAgencies.firstOrNull { it.agentUid == request.agencyUid }
                ?: return Result.failure(IllegalStateException("Target agency not found"))
            val toParent = request.toAgentUid?.takeIf { it.isNotBlank() }?.let { uid ->
                allAgencies.firstOrNull { it.agentUid == uid }
            }
            val transferRes = ceoTransferAgency(agency, toParent, allAgencies, request.reason)
            if (transferRes.isFailure) return transferRes
        }
        return safeCall(OperationType.UPDATE, "agencyTransferRequests/${request.id}") {
            db.collection("agencyTransferRequests").document(request.id).update(
                mapOf(
                    "status" to if (approve) "approved" else "rejected",
                    "reviewedByUid" to ceoUid,
                    "reviewNote" to note.trim().take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(
                actionType = "ceo_agency_transfer_${if (approve) "approved" else "rejected"}",
                targetId = request.agencyUid,
                summary = "CEO ${if (approve) "approved" else "rejected"} transfer of ${request.agencyName}"
            )
        }
    }

    /**
     * Stage 2 (Final) of 2-Stage Agency Removal Request — CEO Only.
     */
    suspend fun ceoReviewAgencyRemovalRequest(
        request: AgencyRemovalRequest,
        approve: Boolean,
        reassignToAgent: AgentProfile?,
        note: String,
        allAgencies: List<AgentProfile>
    ): Result<Unit> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can perform final agency removal approval"))
        val ceoUid = requireUid()
        val nextStatus = AgentHierarchyAndCommissionEngine.validateRemovalTransition(
            currentStatus = request.status,
            actorRole = "ceo",
            approve = approve
        ).getOrElse { return Result.failure(it) }

        if (approve) {
            val agency = allAgencies.firstOrNull { it.agentUid == request.agencyUid }
            if (agency != null) {
                val transferRes = ceoTransferAgency(
                    agency = agency,
                    targetParentAgent = reassignToAgent,
                    allAgencies = allAgencies,
                    reason = "Approved Agency Removal Request (${request.id})"
                )
                if (transferRes.isFailure) return transferRes
            }
        }
        return safeCall(OperationType.UPDATE, "agencyRemovalRequests/${request.id}") {
            val updates = mutableMapOf<String, Any?>(
                "status" to nextStatus,
                "ceoDecisionByUid" to ceoUid,
                "ceoDecisionNote" to note.trim().take(240),
                "reassignedToAgentUid" to reassignToAgent?.agentUid,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("agencyRemovalRequests").document(request.id).update(updates).await()
            writeAuditLog(
                actionType = "ceo_agency_removal_$nextStatus",
                targetId = request.agencyUid,
                summary = "CEO set removal request for ${request.agencyName} to $nextStatus"
            )
            sendNotification(
                targetUid = request.agencyOwnerUid,
                title = "Agency Removal Request ${if (approve) "Approved" else "Rejected"}",
                body = "CEO ${if (approve) "approved" else "rejected"} your removal request for ${request.agencyName}. ${note.take(120)}"
            )
            sendNotification(
                targetUid = request.currentAgentUid,
                title = "Agency Removal Finalized",
                body = "CEO ${if (approve) "approved" else "rejected"} removal of ${request.agencyName} from your Agent network."
            )
        }
    }

    suspend fun ceoReviewHostTransferRequest(
        request: HostTransferRequest,
        approve: Boolean,
        note: String
    ): Result<Unit> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can finalize host transfers"))
        val ceoUid = requireUid()
        return safeCall(OperationType.UPDATE, "hostTransferRequests/${request.id}") {
            if (approve) {
                val targetAgencySnap = db.collection("agents").document(request.toAgencyUid).get().await()
                val targetAgency = targetAgencySnap.toObject(AgentProfile::class.java)
                val batch = db.batch()
                batch.update(
                    db.collection("hosts").document(request.hostUid),
                    mapOf(
                        "agencyUid" to request.toAgencyUid,
                        "agencyName" to (targetAgency?.agencyName ?: request.toAgencyName),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("users").document(request.hostUid),
                    mapOf(
                        "hostAgencyUid" to request.toAgencyUid,
                        "agencyName" to (targetAgency?.agencyName ?: request.toAgencyName),
                        "agencyCode" to (targetAgency?.inviteCode ?: ""),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("publicProfiles").document(request.hostUid),
                    mapOf(
                        "userId" to request.hostUid,
                        "agencyUid" to request.toAgencyUid,
                        "agencyName" to (targetAgency?.agencyName ?: request.toAgencyName),
                        "agencyCode" to (targetAgency?.inviteCode ?: ""),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                batch.commit().await()
            }
            db.collection("hostTransferRequests").document(request.id).update(
                mapOf(
                    "status" to if (approve) "approved" else "rejected",
                    "reviewedByUid" to ceoUid,
                    "reviewNote" to note.trim().take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(
                actionType = "ceo_host_transfer_${if (approve) "approved" else "rejected"}",
                targetId = request.hostUid,
                summary = "CEO ${if (approve) "approved" else "rejected"} host ${request.hostName} transfer to ${request.toAgencyName}"
            )
        }
    }

    suspend fun ceoReviewHostRemovalRequest(
        request: HostRemovalRequest,
        approve: Boolean,
        note: String
    ): Result<Unit> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can finalize host removals"))
        val nextStatus = AgentHierarchyAndCommissionEngine.validateRemovalTransition(
            currentStatus = request.status,
            actorRole = "ceo",
            approve = approve
        ).getOrElse { return Result.failure(it) }

        return safeCall(OperationType.UPDATE, "hostRemovalRequests/${request.id}") {
            if (approve) {
                val batch = db.batch()
                batch.update(
                    db.collection("hosts").document(request.hostUid),
                    mapOf(
                        "agencyUid" to "",
                        "agencyName" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("users").document(request.hostUid),
                    mapOf(
                        "hostAgencyUid" to "",
                        "agencyName" to "",
                        "agencyCode" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("publicProfiles").document(request.hostUid),
                    mapOf(
                        "userId" to request.hostUid,
                        "agencyUid" to "",
                        "agencyName" to "",
                        "agencyCode" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                batch.commit().await()
            }
            db.collection("hostRemovalRequests").document(request.id).update(
                mapOf(
                    "status" to nextStatus,
                    "ceoDecisionNote" to note.trim().take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeAuditLog(
                actionType = "ceo_host_removal_$nextStatus",
                targetId = request.hostUid,
                summary = "CEO set host removal for ${request.hostName} (${request.agencyName}) to $nextStatus"
            )
            sendNotification(
                targetUid = request.hostUid,
                title = "Host Removal Request ${if (approve) "Approved" else "Rejected"}",
                body = "Your request to leave ${request.agencyName} was ${if (approve) "approved" else "rejected"} by CEO."
            )
        }
    }

    suspend fun ceoReviewAgentWithdrawal(
        withdrawal: AgentWithdrawalRequest,
        approveAndPay: Boolean,
        note: String
    ): Result<Unit> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can approve Agent withdrawals"))
        val ceoUid = requireUid()
        if (withdrawal.status !in listOf("pending", "approved")) {
            return Result.failure(IllegalStateException("Withdrawal is already finalized (${withdrawal.status})"))
        }
        return safeCall(OperationType.UPDATE, "agentWithdrawals/${withdrawal.id}") {
            val wRef = db.collection("agentWithdrawals").document(withdrawal.id)
            val walletRef = db.collection("agentWallets").document(withdrawal.agentUid)
            db.runTransaction { tx ->
                val wSnap = tx.get(wRef)
                val liveStatus = wSnap.getString("status") ?: "pending"
                if (liveStatus !in listOf("pending", "approved")) {
                    throw IllegalStateException("Withdrawal already processed")
                }
                val walletSnap = tx.get(walletRef)
                val avail = walletSnap.getLong("availableCoins") ?: 0L
                val pend = walletSnap.getLong("pendingCoins") ?: 0L
                val withdrawn = walletSnap.getLong("withdrawnCoins") ?: 0L
                val amt = withdrawal.amountCoins.coerceAtLeast(0L)

                if (approveAndPay) {
                    tx.update(
                        walletRef,
                        mapOf(
                            "pendingCoins" to (pend - amt).coerceAtLeast(0L),
                            "withdrawnCoins" to (withdrawn + amt),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(
                        wRef,
                        mapOf(
                            "status" to "paid",
                            "reviewedByUid" to ceoUid,
                            "reviewNote" to note.trim().take(240),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    // Reject: refund pendingCoins back to availableCoins
                    tx.update(
                        walletRef,
                        mapOf(
                            "pendingCoins" to (pend - amt).coerceAtLeast(0L),
                            "availableCoins" to (avail + amt),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(
                        wRef,
                        mapOf(
                            "status" to "rejected",
                            "reviewedByUid" to ceoUid,
                            "reviewNote" to note.trim().take(240),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            writeAuditLog(
                actionType = "ceo_agent_withdrawal_${if (approveAndPay) "paid" else "rejected"}",
                targetId = withdrawal.agentUid,
                summary = "CEO ${if (approveAndPay) "paid" else "rejected"} Agent withdrawal of ${withdrawal.amountCoins} coins (${withdrawal.agencyName})"
            )
            sendNotification(
                targetUid = withdrawal.agentUid,
                title = "Agent Withdrawal ${if (approveAndPay) "Paid" else "Rejected"}",
                body = "Your Agent wallet withdrawal of ${withdrawal.amountCoins} coins was ${if (approveAndPay) "approved and paid" else "rejected and refunded to available balance"}."
            )
        }
    }

    /**
     * CEO Admin Coin Adjustment on Agent Wallet with mandatory reason & immutable ledger + audit entry.
     */
    suspend fun ceoAdjustAgentWallet(
        agent: AgentProfile,
        amountCoins: Long,
        addCoins: Boolean,
        mandatoryReason: String
    ): Result<Unit> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can adjust Agent wallets"))
        val cleanReason = mandatoryReason.trim()
        if (cleanReason.length < 4) return Result.failure(IllegalArgumentException("Mandatory adjustment reason is required"))
        if (amountCoins <= 0L) return Result.failure(IllegalArgumentException("Adjustment amount must be positive"))

        return safeCall(OperationType.UPDATE, "agentWallets/${agent.agentUid}") {
            val walletRef = db.collection("agentWallets").document(agent.agentUid)
            val adjId = "adj_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val ledgerRef = db.collection("agentCommissionLedger").document("${adjId}_${agent.agentUid}")
            val nowMs = System.currentTimeMillis()

            db.runTransaction { tx ->
                val snap = tx.get(walletRef)
                val avail = snap.getLong("availableCoins") ?: 0L
                val total = snap.getLong("totalEarnedCoins") ?: 0L
                val newAvail = if (addCoins) avail + amountCoins else {
                    if (avail < amountCoins) throw IllegalStateException("Cannot deduct more than available coins ($avail)")
                    avail - amountCoins
                }
                val newTotal = if (addCoins) total + amountCoins else total

                if (snap.exists()) {
                    tx.update(
                        walletRef,
                        mapOf(
                            "availableCoins" to newAvail,
                            "totalEarnedCoins" to newTotal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        walletRef,
                        mapOf(
                            "agentUid" to agent.agentUid,
                            "agencyName" to agent.agencyName,
                            "totalEarnedCoins" to newTotal,
                            "availableCoins" to newAvail,
                            "pendingCoins" to 0L,
                            "withdrawnCoins" to 0L,
                            "todayEarnedCoins" to 0L,
                            "todayDateKey" to AgentHierarchyAndCommissionEngine.formatUtcDateKey(nowMs),
                            "hostCommissionTotal" to 0L,
                            "subAgencyCommissionTotal" to 0L,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.set(
                    ledgerRef,
                    mapOf(
                        "sourceTxId" to adjId,
                        "agentUid" to agent.agentUid,
                        "parentAgencyUid" to agent.agentUid,
                        "childAgencyUid" to agent.agentUid,
                        "childAgencyName" to agent.agencyName.take(80),
                        "sourceHostUid" to "",
                        "sourceHostName" to "CEO Adjustment",
                        "grossCoins" to amountCoins.toInt(),
                        "parentCommissionRate" to agent.commissionRate,
                        "childCommissionRate" to 0,
                        "diffCommissionRate" to 0,
                        "commissionCoins" to if (addCoins) amountCoins.toInt() else -amountCoins.toInt(),
                        "commissionCategory" to "admin_adjustment",
                        "note" to cleanReason.take(240),
                        "createdAtMillis" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            writeAuditLog(
                actionType = "ceo_agent_wallet_adjust",
                targetId = agent.agentUid,
                summary = "CEO ${if (addCoins) "credited +" else "deducted -"}$amountCoins coins on ${agent.agencyName} Agent Wallet. Reason: $cleanReason"
            )
            sendNotification(
                targetUid = agent.agentUid,
                title = "Agent Wallet Adjusted",
                body = "CEO ${if (addCoins) "credited +" else "deducted -"}$amountCoins coins on your Agent Wallet. Reason: $cleanReason"
            )
        }
    }

    // =========================================================================
    // 3. AGENT OPERATIONS (STRICTLY GATED BY CEO PERMISSIONS & OWNERSHIP)
    // =========================================================================

    /**
     * Create Sub-Agency under an authorized Agent.
     * Enforces:
     * 1. CEO must have activated Agent & enabled `canCreateSubAgency`.
     * 2. Child commission rate <= Parent Agent commission rate.
     * 3. Unique Agency ID & Agency Code generated automatically.
     * 4. Strict anti-cycle validation.
     */
    suspend fun agentCreateSubAgency(
        parentAgent: AgentProfile,
        ownerUid: String,
        ownerName: String,
        ownerLalaId: String,
        agencyName: String,
        country: String,
        childCommissionRate: Int,
        existingAgencies: List<AgentProfile>
    ): Result<AgentProfile> {
        val myUid = requireUid()
        if (parentAgent.agentUid != myUid && !isCurrentUserCeo()) {
            return Result.failure(IllegalAccessException("Unauthorized Agent identity"))
        }
        AgentHierarchyAndCommissionEngine.validateAgentCanCreateSubAgency(parentAgent)
            .onFailure { return Result.failure(it) }
        AgentHierarchyAndCommissionEngine.validateSubAgencyCommissionRate(parentAgent.commissionRate, childCommissionRate)
            .onFailure { return Result.failure(it) }

        val cleanOwnerUid = ownerUid.trim()
        val cleanName = agencyName.trim().take(80)
        if (cleanOwnerUid.isBlank()) return Result.failure(IllegalArgumentException("Sub-agency owner UID is required"))
        if (cleanOwnerUid == parentAgent.agentUid) {
            return Result.failure(IllegalArgumentException("Cannot create a sub-agency under yourself (circular hierarchy)"))
        }
        if (cleanName.length < 2) return Result.failure(IllegalArgumentException("Sub-agency name must be at least 2 characters"))

        val byUid = existingAgencies.associateBy { it.agentUid }
        if (AgentHierarchyAndCommissionEngine.wouldCreateHierarchyCycle(cleanOwnerUid, parentAgent.agentUid, byUid)) {
            return Result.failure(IllegalArgumentException("Rejected: would create a circular agency hierarchy"))
        }

        return safeCall(OperationType.CREATE, "agents/$cleanOwnerUid") {
            val targetRef = db.collection("agents").document(cleanOwnerUid)
            val existingDoc = targetRef.get().await()
            if (existingDoc.exists()) {
                throw IllegalStateException("This user already owns an agency. Use Agency Transfer instead.")
            }

            val existingCodes = existingAgencies.map { it.inviteCode }.toSet()
            val existingIds = existingAgencies.mapNotNull { it.agencyIdCode }.toSet()
            val inviteCode = AgentHierarchyAndCommissionEngine.generateUniqueAgencyCode(cleanName, existingCodes, cleanOwnerUid.hashCode())
            val agencyIdCode = AgentHierarchyAndCommissionEngine.generateUniqueAgencyIdCode(existingIds, cleanOwnerUid.hashCode())
            val depth = AgentHierarchyAndCommissionEngine.computeHierarchyDepth(parentAgent.agentUid, byUid)

            val childMap = mapOf(
                "agentUid" to cleanOwnerUid,
                "agencyName" to cleanName,
                "country" to country.trim().ifBlank { parentAgent.country }.take(40),
                "agentLevel" to "D",
                "commissionRate" to childCommissionRate,
                "inviteCode" to inviteCode,
                "status" to "approved",
                "hostCount" to 0,
                "subAgentCount" to 0,
                "earnedToday" to 0,
                "accumulatedEarnings" to 0,
                "agencyIdCode" to agencyIdCode,
                "ownerName" to ownerName.trim().ifBlank { "Agency Owner" }.take(60),
                "ownerLalaId" to ownerLalaId.trim().take(24),
                "dailyTargetPoints" to 500_000,
                "monthlyTargetPoints" to 15_000_000,
                "enabled" to true,
                "parentAgentUid" to parentAgent.agentUid,
                "parentAgencyName" to parentAgent.agencyName.take(80),
                "agentPrivilegeActive" to false,
                "agentPrivilegeStatus" to "none",
                "canCreateSubAgency" to false,
                "canManageSubAgencies" to false,
                "canTransferAgencies" to false,
                "canApproveHostRequests" to true,
                "subAgencyCount" to 0,
                "hierarchyDepth" to depth,
                "agentActivatedAtMillis" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(targetRef, childMap)
            batch.update(
                db.collection("agents").document(parentAgent.agentUid),
                mapOf(
                    "subAgencyCount" to FieldValue.increment(1L),
                    "subAgentCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            sendNotification(
                targetUid = cleanOwnerUid,
                title = "Sub-Agency Created",
                body = "${parentAgent.agencyName} registered your agency $cleanName ($agencyIdCode • Code: $inviteCode • Commission: $childCommissionRate%)."
            )

            AgentProfile(
                id = cleanOwnerUid,
                agentUid = cleanOwnerUid,
                agencyName = cleanName,
                country = country,
                agentLevel = "D",
                commissionRate = childCommissionRate,
                inviteCode = inviteCode,
                status = "approved",
                agencyIdCode = agencyIdCode,
                ownerName = ownerName,
                ownerLalaId = ownerLalaId,
                enabled = true,
                parentAgentUid = parentAgent.agentUid,
                parentAgencyName = parentAgent.agencyName,
                hierarchyDepth = depth
            )
        }
    }

    suspend fun agentToggleSubAgencyEnabled(
        parentAgent: AgentProfile,
        childAgency: AgentProfile,
        enabled: Boolean
    ): Result<Unit> {
        val myUid = requireUid()
        if (!AgentHierarchyAndCommissionEngine.isAgentPrivilegeCurrentlyActive(parentAgent) && !isCurrentUserCeo()) {
            return Result.failure(IllegalAccessException("Agent privileges are inactive or suspended"))
        }
        if (childAgency.parentAgentUid != myUid && !isCurrentUserCeo()) {
            return Result.failure(IllegalAccessException("You can only manage sub-agencies assigned under your Agent account"))
        }
        return safeCall(OperationType.UPDATE, "agents/${childAgency.agentUid}") {
            db.collection("agents").document(childAgency.agentUid).update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun agentSubmitAgencyTransferRequest(
        parentAgent: AgentProfile,
        childAgency: AgentProfile,
        toAgentUid: String?,
        toAgentName: String?,
        reason: String,
        allAgencies: List<AgentProfile>
    ): Result<Unit> {
        val myUid = requireUid()
        if (!AgentHierarchyAndCommissionEngine.isAgentPrivilegeCurrentlyActive(parentAgent) && !isCurrentUserCeo()) {
            return Result.failure(IllegalAccessException("Agent privilege is inactive"))
        }
        if (childAgency.parentAgentUid != myUid && !isCurrentUserCeo()) {
            return Result.failure(IllegalAccessException("You can only transfer sub-agencies under your account"))
        }
        val byUid = allAgencies.associateBy { it.agentUid }
        if (AgentHierarchyAndCommissionEngine.wouldCreateHierarchyCycle(childAgency.agentUid, toAgentUid, byUid)) {
            return Result.failure(IllegalArgumentException("Transfer blocked: circular hierarchy detected"))
        }

        val reqId = "atr_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        return safeCall(OperationType.CREATE, "agencyTransferRequests/$reqId") {
            db.collection("agencyTransferRequests").document(reqId).set(
                mapOf(
                    "agencyUid" to childAgency.agentUid,
                    "agencyName" to childAgency.agencyName.take(80),
                    "fromAgentUid" to parentAgent.agentUid,
                    "fromAgentName" to parentAgent.agencyName.take(80),
                    "toAgentUid" to (toAgentUid?.trim()?.take(128) ?: ""),
                    "toAgentName" to (toAgentName?.trim()?.take(80) ?: "Direct CEO Management"),
                    "requestedByUid" to myUid,
                    "requestedByName" to parentAgent.agencyName.take(60),
                    "reason" to reason.trim().ifBlank { "Agent requested transfer" }.take(240),
                    "status" to "pending_ceo",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    /**
     * Stage 1 of 2-Stage Agency Removal Workflow — Assigned Agent Review.
     * Accepting moves status from `pending_agent` -> `pending_ceo` (NEVER directly `approved`).
     */
    suspend fun agentReviewAgencyRemovalRequest(
        request: AgencyRemovalRequest,
        acceptAndForwardToCeo: Boolean,
        note: String
    ): Result<String> {
        val myUid = requireUid()
        if (request.currentAgentUid != myUid) {
            return Result.failure(IllegalAccessException("Only the assigned Agent can review Stage 1 of this removal request"))
        }
        val nextStatus = AgentHierarchyAndCommissionEngine.validateRemovalTransition(
            currentStatus = request.status,
            actorRole = "agent",
            approve = acceptAndForwardToCeo
        ).getOrElse { return Result.failure(it) }

        return safeCall(OperationType.UPDATE, "agencyRemovalRequests/${request.id}") {
            db.collection("agencyRemovalRequests").document(request.id).update(
                mapOf(
                    "status" to nextStatus,
                    "agentDecisionByUid" to myUid,
                    "agentDecisionNote" to note.trim().take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendNotification(
                targetUid = request.agencyOwnerUid,
                title = if (acceptAndForwardToCeo) "Removal Forwarded to CEO" else "Removal Request Rejected by Agent",
                body = if (acceptAndForwardToCeo) {
                    "Your Agent accepted your removal request for ${request.agencyName}. It is now awaiting final CEO approval."
                } else {
                    "Your Agent rejected your removal request for ${request.agencyName}. Note: ${note.take(120)}"
                }
            )
            nextStatus
        }
    }

    suspend fun agentSubmitAgencyRemovalToCeo(
        parentAgent: AgentProfile,
        childAgency: AgentProfile,
        reason: String
    ): Result<Unit> {
        val myUid = requireUid()
        if (childAgency.parentAgentUid != myUid) {
            return Result.failure(IllegalAccessException("You can only request removal for your own sub-agencies"))
        }
        val reqId = "arr_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        return safeCall(OperationType.CREATE, "agencyRemovalRequests/$reqId") {
            db.collection("agencyRemovalRequests").document(reqId).set(
                mapOf(
                    "agencyUid" to childAgency.agentUid,
                    "agencyName" to childAgency.agencyName.take(80),
                    "agencyOwnerUid" to childAgency.agentUid,
                    "currentAgentUid" to parentAgent.agentUid,
                    "currentAgentName" to parentAgent.agencyName.take(80),
                    "requestedByUid" to myUid,
                    "requestedByRole" to "agent",
                    "reason" to reason.trim().ifBlank { "Agent requested CEO unlink review" }.take(240),
                    "status" to "pending_ceo",
                    "agentDecisionByUid" to myUid,
                    "agentDecisionNote" to "Initiated by assigned Agent for CEO final review",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun agentSubmitHostTransferRequest(
        host: HostRecord,
        toAgency: AgentProfile,
        requesterName: String,
        reason: String
    ): Result<Unit> {
        val myUid = requireUid()
        val reqId = "htr_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        return safeCall(OperationType.CREATE, "hostTransferRequests/$reqId") {
            db.collection("hostTransferRequests").document(reqId).set(
                mapOf(
                    "hostUid" to host.hostUid,
                    "hostName" to host.hostName.take(60),
                    "fromAgencyUid" to (host.agencyUid ?: ""),
                    "fromAgencyName" to (host.agencyName ?: "Independent").take(80),
                    "toAgencyUid" to toAgency.agentUid,
                    "toAgencyName" to toAgency.agencyName.take(80),
                    "requestedByUid" to myUid,
                    "requestedByName" to requesterName.take(60),
                    "reason" to reason.trim().ifBlank { "Agent requested host transfer" }.take(240),
                    "status" to "pending_ceo",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun agentReviewHostRemovalRequest(
        request: HostRemovalRequest,
        acceptAndRelease: Boolean,
        note: String
    ): Result<String> {
        val myUid = requireUid()
        if (request.agentUid != myUid && request.agencyUid != myUid) {
            return Result.failure(IllegalAccessException("Only the Agency Owner can review this host quit request"))
        }
        if (request.status != "pending_agent") {
            return Result.failure(IllegalStateException("This quit request is already finalized (${request.status})"))
        }
        val nextStatus = if (acceptAndRelease) "approved" else "rejected_by_agent"

        return safeCall(OperationType.UPDATE, "hostRemovalRequests/${request.id}") {
            if (acceptAndRelease) {
                runCatching {
                    db.collection("users").document(request.hostUid).update(
                        mapOf(
                            "hostAgencyUid" to "",
                            "agencyName" to "",
                            "agencyCode" to "",
                            "hostVerified" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                runCatching {
                    db.collection("publicProfiles").document(request.hostUid).update(
                        mapOf(
                            "agencyUid" to "",
                            "agencyName" to "",
                            "agencyCode" to "",
                            "hostVerified" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                runCatching {
                    val hostRef = db.collection("hosts").document(request.hostUid)
                    if (hostRef.get().await().exists()) {
                        hostRef.update(
                            mapOf(
                                "agencyUid" to "",
                                "agencyName" to "",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }
            db.collection("hostRemovalRequests").document(request.id).update(
                mapOf(
                    "status" to nextStatus,
                    "agentDecisionNote" to note.trim().take(240),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendNotification(
                targetUid = request.hostUid,
                title = if (acceptAndRelease) "Quit Agency Approved" else "Quit Agency Declined",
                body = if (acceptAndRelease) {
                    "Your Agency Owner approved your request to leave ${request.agencyName}. You are now free to join another agency."
                } else {
                    "Your Agency Owner declined your quit request for ${request.agencyName}. ${note.take(120)}"
                }
            )
            nextStatus
        }
    }

    /**
     * Separate Agent Wallet Withdrawal Request.
     * Atomically locks coins: `availableCoins -= amount`, `pendingCoins += amount`.
     */
    suspend fun agentSubmitWithdrawal(
        agent: AgentProfile,
        amountCoins: Long,
        payoutMethod: String,
        accountHint: String
    ): Result<Unit> {
        val myUid = requireUid()
        if (agent.agentUid != myUid) return Result.failure(IllegalAccessException("Unauthorized wallet owner"))
        if (accountHint.trim().length < 3) return Result.failure(IllegalArgumentException("Enter payout account details"))

        val reqId = "awd_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        return safeCall(OperationType.CREATE, "agentWithdrawals/$reqId") {
            val walletRef = db.collection("agentWallets").document(myUid)
            val wdRef = db.collection("agentWithdrawals").document(reqId)

            val userRef = db.collection("users").document(myUid)
            db.runTransaction { tx ->
                val userSnap = tx.get(userRef)
                com.example.data.security.OwnerFinancialSecurityRepository.assertUserSnapshotNotRestricted(
                    snap = userSnap,
                    operation = com.example.data.security.FinancialOperationType.DIAMOND_WITHDRAW
                )
                val wSnap = tx.get(walletRef)
                val avail = wSnap.getLong("availableCoins") ?: 0L
                val pend = wSnap.getLong("pendingCoins") ?: 0L
                val newAvail = AgentHierarchyAndCommissionEngine.validateAgentWithdrawal(
                    availableCoins = avail,
                    requestedCoins = amountCoins
                ).getOrThrow()

                tx.update(
                    walletRef,
                    mapOf(
                        "availableCoins" to newAvail,
                        "pendingCoins" to (pend + amountCoins),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    wdRef,
                    mapOf(
                        "agentUid" to myUid,
                        "agentName" to (agent.ownerName ?: agent.agencyName).take(60),
                        "agencyName" to agent.agencyName.take(80),
                        "amountCoins" to amountCoins,
                        "payoutMethod" to payoutMethod.take(40),
                        "accountHint" to accountHint.trim().take(120),
                        "status" to "pending",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
        }
    }

    // =========================================================================
    // 4. AGENCY OWNER & HOST REMOVAL REQUEST SUBMISSION (STAGE 1 INITIATION)
    // =========================================================================

    suspend fun agencyOwnerSubmitRemovalRequest(
        myAgency: AgentProfile,
        reason: String
    ): Result<Unit> {
        val myUid = requireUid()
        val parentUid = myAgency.parentAgentUid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Your agency is not currently assigned under an Agent"))
        if (myAgency.agentUid != myUid) {
            return Result.failure(IllegalAccessException("Only the Agency Owner can submit an Agency Removal Request"))
        }
        val cleanReason = reason.trim()
        if (cleanReason.length < 4) return Result.failure(IllegalArgumentException("Please enter a reason for removal"))

        return safeCall(OperationType.CREATE, "agencyRemovalRequests") {
            // Prevent duplicate pending requests
            val existing = db.collection("agencyRemovalRequests")
                .whereEqualTo("agencyUid", myAgency.agentUid)
                .get().await()
                .documents
                .any { it.getString("status") in listOf("pending_agent", "pending_ceo") }
            if (existing) {
                throw IllegalStateException("An active Agency Removal Request is already pending review")
            }

            val reqId = "arr_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            db.collection("agencyRemovalRequests").document(reqId).set(
                mapOf(
                    "agencyUid" to myAgency.agentUid,
                    "agencyName" to myAgency.agencyName.take(80),
                    "agencyOwnerUid" to myUid,
                    "currentAgentUid" to parentUid,
                    "currentAgentName" to (myAgency.parentAgencyName ?: "Parent Agent").take(80),
                    "requestedByUid" to myUid,
                    "requestedByRole" to "agency_owner",
                    "reason" to cleanReason.take(240),
                    "status" to "pending_agent",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            sendNotification(
                targetUid = parentUid,
                title = "Agency Removal Request",
                body = "${myAgency.agencyName} submitted a request to leave your Agent hierarchy. Review it in Agent → Manage → Removal Requests."
            )
        }
    }

    suspend fun hostSubmitRemovalRequest(
        hostRecord: HostRecord,
        reason: String
    ): Result<Unit> {
        val myUid = requireUid()
        val agencyUid = hostRecord.agencyUid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("You are not currently bound to an agency"))
        if (hostRecord.hostUid != myUid) {
            return Result.failure(IllegalAccessException("Only the Host can submit a Host Removal Request"))
        }
        val cleanReason = reason.trim()
        if (cleanReason.length < 4) return Result.failure(IllegalArgumentException("Please provide a reason"))

        return safeCall(OperationType.CREATE, "hostRemovalRequests") {
            val existing = db.collection("hostRemovalRequests")
                .whereEqualTo("hostUid", myUid)
                .get().await()
                .documents
                .any { it.getString("status") in listOf("pending_agent", "pending_ceo") }
            if (existing) {
                throw IllegalStateException("You already have a pending Host Removal Request")
            }

            val reqId = "hrr_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            db.collection("hostRemovalRequests").document(reqId).set(
                mapOf(
                    "hostUid" to myUid,
                    "hostName" to hostRecord.hostName.take(60),
                    "agencyUid" to agencyUid,
                    "agencyName" to (hostRecord.agencyName ?: "Agency").take(80),
                    "agentUid" to agencyUid,
                    "requestedByUid" to myUid,
                    "reason" to cleanReason.take(240),
                    "status" to "pending_agent",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            sendNotification(
                targetUid = agencyUid,
                title = "Host Quit Agency Request",
                body = "${hostRecord.hostName} requested to leave ${hostRecord.agencyName ?: "your agency"}. Open Agent Center to Approve or Reject."
            )
        }
    }

    /**
     * Submits a Quit Agency request directly from the user's current `UserProfile` agency binding,
     * routed directly to their Agency Owner for approval or rejection.
     */
    suspend fun hostSubmitQuitAgencyRequest(
        me: UserProfile,
        reason: String
    ): Result<Unit> {
        val myUid = requireUid()
        val agencyUid = me.hostAgencyUid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("You are not currently joined in any agency"))
        if (me.userId != myUid) {
            return Result.failure(IllegalAccessException("Only the host can submit a quit agency request"))
        }
        val cleanReason = reason.trim()
        if (cleanReason.length < 4) {
            return Result.failure(IllegalArgumentException("Please enter a valid reason (at least 4 characters)"))
        }
        return safeCall(OperationType.CREATE, "hostRemovalRequests") {
            val existing = db.collection("hostRemovalRequests")
                .whereEqualTo("hostUid", myUid)
                .get().await()
                .documents
                .any { it.getString("status") in listOf("pending_agent", "pending_ceo") }
            if (existing) {
                throw IllegalStateException("You already have a pending quit request awaiting your Agency Owner's review.")
            }

            val reqId = "hrr_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val agencyLabel = me.agencyName?.takeIf { it.isNotBlank() } ?: "Agency"
            db.collection("hostRemovalRequests").document(reqId).set(
                mapOf(
                    "hostUid" to myUid,
                    "hostName" to me.displayName.ifBlank { "Lala Host" }.take(60),
                    "agencyUid" to agencyUid,
                    "agencyName" to agencyLabel.take(80),
                    "agentUid" to agencyUid,
                    "requestedByUid" to myUid,
                    "reason" to cleanReason.take(240),
                    "status" to "pending_agent",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            sendNotification(
                targetUid = agencyUid,
                title = "Host Quit Agency Request",
                body = "${me.displayName} requested to quit $agencyLabel. Reason: ${cleanReason.take(120)}"
            )
        }
    }
}

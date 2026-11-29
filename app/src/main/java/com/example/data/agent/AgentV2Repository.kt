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

/**
 * V2 Firestore Repository for LALA LIVE Advanced Agent Management System.
 * Handles:
 * - CEO-configurable Agent Rank Rules (`agentRankConfigs/current`)
 * - Monthly Agency Targets (`agencyTargets/{agencyUid}`)
 * - Agent Team Members & Granular Non-CEO Permissions (`agentTeamMembers/{memberId}`)
 * - Real-time Smart Notifications (`agentNotifications/{notifId}`)
 * - Fraud Detection Alerts & CEO Investigation (`fraudAlerts/{alertId}`)
 * - Agent Support & Financial Dispute Tickets (`agentSupportTickets/{ticketId}` + `replies`)
 * - Structured CEO Admin Audit Logs (`ceoAdminAuditLogs/{logId}`)
 * - Bulk Agency Assignment & Bulk Host Reassignment
 */
class AgentV2Repository(context: Context) {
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

    suspend fun writeStructuredCeoAudit(
        actionType: String,
        targetUid: String,
        agencyId: String,
        previousValue: String,
        newValue: String,
        reason: String
    ) {
        val actor = auth.currentUser ?: return
        if (!isCurrentUserCeo()) return
        runCatching {
            val id = "caud_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val nowMs = System.currentTimeMillis()
            db.collection("ceoAdminAuditLogs").document(id).set(
                mapOf(
                    "adminUid" to actor.uid,
                    "adminName" to (actor.displayName ?: actor.email ?: "CEO").take(60),
                    "actionType" to actionType.take(60),
                    "targetUid" to targetUid.take(128),
                    "agencyId" to agencyId.take(128),
                    "previousValue" to previousValue.take(200),
                    "newValue" to newValue.take(200),
                    "reason" to reason.trim().ifBlank { "CEO administrative action" }.take(240),
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    // =========================================================================
    // 1. REAL-TIME OBSERVERS
    // =========================================================================

    fun observeRankConfig(): Flow<AgentRankConfig> = callbackFlow {
        val reg = db.collection("agentRankConfigs").document("current")
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(AgentRankConfig())
                    return@addSnapshotListener
                }
                val cfg = snap?.takeIf { it.exists() }
                    ?.toObject(AgentRankConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.takeIf { it.rules.isNotEmpty() }
                    ?: AgentRankConfig()
                trySend(cfg)
            }
        awaitClose { reg.remove() }
    }

    fun observeMonthlyTarget(agencyUid: String): Flow<AgencyMonthlyTarget?> = callbackFlow {
        val reg = db.collection("agencyTargets").document(agencyUid)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(null)
                    return@addSnapshotListener
                }
                val target = snap?.takeIf { it.exists() }
                    ?.toObject(AgencyMonthlyTarget::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                trySend(target)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllMonthlyTargets(limit: Long = 150L): Flow<List<AgencyMonthlyTarget>> = callbackFlow {
        val reg = db.collection("agencyTargets")
            .limit(limit.coerceIn(20L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                trySend(
                    snap?.documents?.mapNotNull {
                        it.toObject(AgencyMonthlyTarget::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } ?: emptyList()
                )
            }
        awaitClose { reg.remove() }
    }

    fun observeTeamMembers(agentUid: String?, allForCeo: Boolean, limit: Long = 100L): Flow<List<AgentTeamMember>> = callbackFlow {
        val safeLimit = limit.coerceIn(20L, 200L)
        val query = if (allForCeo) {
            db.collection("agentTeamMembers").limit(safeLimit)
        } else {
            db.collection("agentTeamMembers").whereEqualTo("agentUid", agentUid ?: "").limit(safeLimit)
        }
        val reg = query.addSnapshotListener { snap, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            trySend(
                snap?.documents?.mapNotNull {
                    it.toObject(AgentTeamMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } ?: emptyList()
            )
        }
        awaitClose { reg.remove() }
    }

    fun observeMyTeamAssignment(myUid: String): Flow<AgentTeamMember?> = callbackFlow {
        val reg = db.collection("agentTeamMembers")
            .whereEqualTo("userUid", myUid)
            .limit(5L)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(null)
                    return@addSnapshotListener
                }
                val member = snap?.documents?.mapNotNull {
                    it.toObject(AgentTeamMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }?.firstOrNull { it.active }
                trySend(member)
            }
        awaitClose { reg.remove() }
    }

    fun observeAgentNotifications(recipientUid: String, forCeo: Boolean, limit: Long = 80L): Flow<List<AgentNotification>> = callbackFlow {
        val safeLimit = limit.coerceIn(20L, 150L)
        val query = if (forCeo) {
            db.collection("agentNotifications").whereEqualTo("recipientRole", "ceo").limit(safeLimit)
        } else {
            db.collection("agentNotifications").whereEqualTo("recipientUid", recipientUid).limit(safeLimit)
        }
        val reg = query.addSnapshotListener { snap, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(AgentNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }?.sortedByDescending { it.createdAt?.seconds ?: (it.createdAtMillis / 1000L) } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    fun observeFraudAlerts(limit: Long = 100L): Flow<List<FraudAlert>> = callbackFlow {
        val reg = db.collection("fraudAlerts")
            .orderBy("detectedAtMillis", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(20L, 150L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                trySend(
                    snap?.documents?.mapNotNull {
                        it.toObject(FraudAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } ?: emptyList()
                )
            }
        awaitClose { reg.remove() }
    }

    fun observeSupportTickets(agentUid: String?, allForCeo: Boolean, limit: Long = 100L): Flow<List<AgentSupportTicket>> = callbackFlow {
        val safeLimit = limit.coerceIn(20L, 150L)
        val query = if (allForCeo) {
            db.collection("agentSupportTickets").orderBy("createdAtMillis", Query.Direction.DESCENDING).limit(safeLimit)
        } else {
            db.collection("agentSupportTickets").whereEqualTo("agentUid", agentUid ?: "").limit(safeLimit)
        }
        val reg = query.addSnapshotListener { snap, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(AgentSupportTicket::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }?.sortedByDescending { it.createdAtMillis } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    fun observeTicketReplies(ticketId: String, includeInternalForCeo: Boolean = false): Flow<List<AgentSupportReply>> = callbackFlow {
        if (ticketId.isBlank()) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        val base = db.collection("agentSupportTickets").document(ticketId).collection("replies")
        val query = if (includeInternalForCeo) {
            base.orderBy("createdAtMillis", Query.Direction.ASCENDING).limit(100L)
        } else {
            base.whereEqualTo("internalOnly", false).limit(100L)
        }
        val reg = query.addSnapshotListener { snap, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snap?.documents?.mapNotNull {
                it.toObject(AgentSupportReply::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }?.sortedBy { it.createdAtMillis } ?: emptyList()
            trySend(list)
        }
        awaitClose { reg.remove() }
    }

    fun observeStructuredCeoAuditLogs(limit: Long = 120L): Flow<List<CeoStructuredAuditLog>> = callbackFlow {
        val reg = db.collection("ceoAdminAuditLogs")
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(20L, 200L))
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                trySend(
                    snap?.documents?.mapNotNull {
                        it.toObject(CeoStructuredAuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } ?: emptyList()
                )
            }
        awaitClose { reg.remove() }
    }

    // =========================================================================
    // 2. CEO CONFIGURATIONS: AGENT RANKING RULES & MONTHLY AGENCY TARGETS
    // =========================================================================

    suspend fun ceoSaveRankConfig(rules: List<AgentRankRule>, reason: String): Result<Unit> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can configure Agent Rank rules"))
        val ceoUid = requireUid()
        if (rules.isEmpty()) return Result.failure(IllegalArgumentException("At least one rank rule is required"))
        return safeCall(OperationType.WRITE, "agentRankConfigs/current") {
            val serialized = rules.map { r ->
                mapOf(
                    "rank" to r.rank,
                    "minActiveAgencies" to r.minActiveAgencies.coerceAtLeast(0),
                    "minValidHosts" to r.minValidHosts.coerceAtLeast(0),
                    "monthlyGiftingTargetCoins" to r.monthlyGiftingTargetCoins.coerceAtLeast(0L),
                    "performanceScoreMin" to r.performanceScoreMin.coerceIn(0, 100),
                    "downgradeGraceDays" to r.downgradeGraceDays.coerceIn(1, 90),
                    "benefitsSummary" to r.benefitsSummary.take(180)
                )
            }
            db.collection("agentRankConfigs").document("current").set(
                mapOf(
                    "rules" to serialized,
                    "updatedByUid" to ceoUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeStructuredCeoAudit(
                actionType = "ceo_rank_config_updated",
                targetUid = "global",
                agencyId = "global",
                previousValue = "Previous Rank Config",
                newValue = "Updated ${rules.size} S-F rank thresholds",
                reason = reason
            )
        }
    }

    suspend fun ceoAssignMonthlyTarget(
        agency: AgentProfile,
        monthlyGiftingTargetCoins: Long,
        activeHostsTarget: Int,
        newHostsTarget: Int,
        validHostsTarget: Int,
        growthTargetPercent: Int,
        reason: String
    ): Result<Unit> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can assign agency targets"))
        val ceoUid = requireUid()
        val monthKey = AgentV2IntelligenceEngine.currentMonthKeyUtc()
        return safeCall(OperationType.WRITE, "agencyTargets/${agency.agentUid}") {
            val docRef = db.collection("agencyTargets").document(agency.agentUid)
            val prevSnap = docRef.get().await()
            val prevTarget = prevSnap.getLong("monthlyGiftingTargetCoins") ?: 0L
            docRef.set(
                mapOf(
                    "agencyUid" to agency.agentUid,
                    "agencyName" to agency.agencyName.take(80),
                    "monthKey" to monthKey,
                    "monthlyGiftingTargetCoins" to monthlyGiftingTargetCoins.coerceAtLeast(1000L),
                    "activeHostsTarget" to activeHostsTarget.coerceAtLeast(1),
                    "newHostsTarget" to newHostsTarget.coerceAtLeast(0),
                    "validHostsTarget" to validHostsTarget.coerceAtLeast(1),
                    "growthTargetPercent" to growthTargetPercent.coerceIn(0, 500),
                    "assignedByUid" to ceoUid,
                    "createdAt" to (prevSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendAgentSmartNotification(
                recipientUid = agency.agentUid,
                recipientRole = "agent",
                category = "monthly_target",
                title = "Monthly Agency Target Updated ($monthKey)",
                body = "CEO set your monthly gifting target to $monthlyGiftingTargetCoins coins & $validHostsTarget valid hosts.",
                referenceId = agency.agentUid,
                severity = "info"
            )
            writeStructuredCeoAudit(
                actionType = "ceo_monthly_target_assigned",
                targetUid = agency.agentUid,
                agencyId = agency.agencyIdCode ?: agency.agentUid,
                previousValue = "$prevTarget coins",
                newValue = "$monthlyGiftingTargetCoins coins / $validHostsTarget valid hosts",
                reason = reason
            )
        }
    }

    // =========================================================================
    // 3. AGENT TEAM MANAGEMENT (GRANULAR NON-CEO ROLES)
    // =========================================================================

    suspend fun ceoAssignAgentTeamMember(
        agent: AgentProfile,
        user: UserProfile,
        role: AgentTeamRole,
        canManageHosts: Boolean,
        canManageRecruitment: Boolean,
        canViewFinance: Boolean,
        canViewSubAgencies: Boolean,
        canOpenDisputes: Boolean,
        active: Boolean,
        reason: String
    ): Result<Unit> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can assign Agent team roles"))
        val ceoUid = requireUid()
        if (user.userId == agent.agentUid) {
            return Result.failure(IllegalArgumentException("Agency owner already holds full owner permissions"))
        }
        val memberId = "${agent.agentUid}_${user.userId}"
        // Strictly enforce role boundaries (Host Manager never views finance; Finance Viewer never manages hosts)
        val safeManageHosts = if (role == AgentTeamRole.FINANCE_VIEWER) false else canManageHosts
        val safeViewFinance = if (role == AgentTeamRole.HOST_MANAGER || role == AgentTeamRole.RECRUITMENT_MANAGER) false else canViewFinance

        return safeCall(OperationType.WRITE, "agentTeamMembers/$memberId") {
            val ref = db.collection("agentTeamMembers").document(memberId)
            val prev = ref.get().await()
            val prevRole = prev.getString("role") ?: "none"
            ref.set(
                mapOf(
                    "agentUid" to agent.agentUid,
                    "agencyName" to agent.agencyName.take(80),
                    "userUid" to user.userId,
                    "userName" to user.displayName.take(60),
                    "userLalaId" to user.lalaId.take(24),
                    "role" to role.code,
                    "canManageHosts" to safeManageHosts,
                    "canManageRecruitment" to canManageRecruitment,
                    "canViewFinance" to safeViewFinance,
                    "canViewSubAgencies" to canViewSubAgencies,
                    "canOpenDisputes" to canOpenDisputes,
                    "active" to active,
                    "assignedByCeoUid" to ceoUid,
                    "createdAt" to (prev.getTimestamp("createdAt") ?: FieldValue.serverTimestamp()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendAgentSmartNotification(
                recipientUid = agent.agentUid,
                recipientRole = "agent",
                category = "team_update",
                title = "Team Role Assigned: ${role.label}",
                body = "${user.displayName} (${user.lalaId}) was assigned as ${role.label} under ${agent.agencyName}.",
                referenceId = memberId,
                severity = "info"
            )
            writeStructuredCeoAudit(
                actionType = "ceo_team_member_assigned",
                targetUid = user.userId,
                agencyId = agent.agentUid,
                previousValue = prevRole,
                newValue = "${role.code} (active=$active, finance=$safeViewFinance, hosts=$safeManageHosts)",
                reason = reason
            )
        }
    }

    // =========================================================================
    // 4. SMART NOTIFICATION CENTER
    // =========================================================================

    suspend fun sendAgentSmartNotification(
        recipientUid: String,
        recipientRole: String = "agent",
        category: String,
        title: String,
        body: String,
        referenceId: String? = null,
        severity: String = "info"
    ): Result<Unit> {
        val cleanRecipient = recipientUid.trim()
        if (cleanRecipient.isBlank() && recipientRole != "ceo") {
            return Result.failure(IllegalArgumentException("Recipient UID required"))
        }
        val nid = "anot_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        return safeCall(OperationType.CREATE, "agentNotifications/$nid") {
            db.collection("agentNotifications").document(nid).set(
                mapOf(
                    "recipientUid" to cleanRecipient.ifBlank { "ceo_broadcast" },
                    "recipientRole" to if (recipientRole == "ceo") "ceo" else "agent",
                    "category" to category.take(40),
                    "title" to title.take(100),
                    "body" to body.take(360),
                    "referenceId" to (referenceId ?: "").take(128),
                    "severity" to if (severity in listOf("info", "success", "warning", "security")) severity else "info",
                    "read" to false,
                    "createdAtMillis" to System.currentTimeMillis(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun markNotificationRead(notifId: String): Result<Unit> =
        safeCall(OperationType.UPDATE, "agentNotifications/$notifId") {
            db.collection("agentNotifications").document(notifId)
                .update(mapOf("read" to true))
                .await()
        }

    suspend fun markAllNotificationsRead(notifications: List<AgentNotification>): Result<Unit> =
        safeCall(OperationType.UPDATE, "agentNotifications") {
            val unread = notifications.filter { !it.read }.take(40)
            if (unread.isEmpty()) return@safeCall
            val batch = db.batch()
            unread.forEach { n ->
                batch.update(db.collection("agentNotifications").document(n.id), mapOf("read" to true))
            }
            batch.commit().await()
        }

    // =========================================================================
    // 5. FRAUD DETECTION & CEO INVESTIGATION (NO AUTO-CONFISCATION)
    // =========================================================================

    suspend fun ceoPublishFraudAlert(alert: FraudAlert): Result<Unit> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can persist fraud alerts"))
        val id = alert.id.ifBlank { "fa_${UUID.randomUUID().toString().replace("-", "").take(12)}" }
        return safeCall(OperationType.WRITE, "fraudAlerts/$id") {
            val ref = db.collection("fraudAlerts").document(id)
            val snap = ref.get().await()
            if (snap.exists()) return@safeCall
            ref.set(
                mapOf(
                    "riskLevel" to alert.riskLevel,
                    "riskCategory" to alert.riskCategory,
                    "transactionRef" to alert.transactionRef.take(128),
                    "relatedUid" to alert.relatedUid.take(128),
                    "relatedName" to alert.relatedName.take(80),
                    "agencyId" to alert.agencyId.take(128),
                    "agencyName" to alert.agencyName.take(80),
                    "riskReason" to alert.riskReason.take(300),
                    "investigationStatus" to "open",
                    "detectedAtMillis" to (if (alert.detectedAtMillis > 0L) alert.detectedAtMillis else System.currentTimeMillis()),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun ceoUpdateFraudInvestigation(
        alert: FraudAlert,
        newStatus: String,
        ceoNote: String
    ): Result<Unit> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can review fraud alerts"))
        val ceoUid = requireUid()
        if (newStatus !in listOf("open", "investigating", "cleared", "escalated", "confirmed")) {
            return Result.failure(IllegalArgumentException("Invalid investigation status"))
        }
        return safeCall(OperationType.UPDATE, "fraudAlerts/${alert.id}") {
            db.collection("fraudAlerts").document(alert.id).update(
                mapOf(
                    "investigationStatus" to newStatus,
                    "ceoNote" to ceoNote.trim().take(240),
                    "reviewedByUid" to ceoUid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            writeStructuredCeoAudit(
                actionType = "ceo_fraud_review",
                targetUid = alert.relatedUid,
                agencyId = alert.agencyId,
                previousValue = alert.investigationStatus,
                newValue = newStatus,
                reason = ceoNote.ifBlank { "Fraud alert ${alert.id} reviewed" }
            )
        }
    }

    // =========================================================================
    // 6. AGENT SUPPORT & DISPUTE CENTER
    // =========================================================================

    suspend fun createSupportTicket(
        agent: AgentProfile,
        category: String,
        transactionRef: String,
        subject: String,
        description: String,
        screenshotUrl: String
    ): Result<AgentSupportTicket> {
        val myUid = requireUid()
        val cleanSubject = subject.trim().take(100)
        val cleanDesc = description.trim().take(600)
        if (cleanSubject.length < 3) return Result.failure(IllegalArgumentException("Enter a clear subject"))
        if (cleanDesc.length < 8) return Result.failure(IllegalArgumentException("Provide more details about the issue"))
        val safeCategory = if (category in listOf("commission_issue", "missing_earnings", "agency_ownership", "host_transfer", "general")) {
            category
        } else "general"
        val id = "ast_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val ticketNo = "AGT-${(System.currentTimeMillis() % 900000 + 100000)}"
        val nowMs = System.currentTimeMillis()

        return safeCall(OperationType.CREATE, "agentSupportTickets/$id") {
            db.collection("agentSupportTickets").document(id).set(
                mapOf(
                    "ticketNumber" to ticketNo,
                    "agentUid" to myUid,
                    "agentName" to (agent.ownerName ?: agent.agencyName).take(60),
                    "agencyName" to agent.agencyName.take(80),
                    "category" to safeCategory,
                    "transactionRef" to transactionRef.trim().take(128),
                    "subject" to cleanSubject,
                    "description" to cleanDesc,
                    "screenshotUrl" to screenshotUrl.trim().take(600),
                    "status" to "open",
                    "lastReplyText" to cleanDesc.take(200),
                    "createdAtMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendAgentSmartNotification(
                recipientUid = "ceo_broadcast",
                recipientRole = "ceo",
                category = "support_dispute",
                title = "New Agent Dispute $ticketNo",
                body = "${agent.agencyName} opened a $safeCategory ticket: $cleanSubject",
                referenceId = id,
                severity = "warning"
            )
            AgentSupportTicket(
                id = id,
                ticketNumber = ticketNo,
                agentUid = myUid,
                agentName = agent.ownerName ?: agent.agencyName,
                agencyName = agent.agencyName,
                category = safeCategory,
                transactionRef = transactionRef.trim(),
                subject = cleanSubject,
                description = cleanDesc,
                screenshotUrl = screenshotUrl.trim(),
                status = "open",
                createdAtMillis = nowMs
            )
        }
    }

    suspend fun replyToSupportTicket(
        ticket: AgentSupportTicket,
        senderName: String,
        text: String,
        internalOnly: Boolean = false
    ): Result<Unit> {
        val myUid = requireUid()
        val isCeo = isCurrentUserCeo()
        if (internalOnly && !isCeo) return Result.failure(IllegalAccessException("Internal notes are CEO-only"))
        val cleanText = text.trim().take(600)
        if (cleanText.isBlank()) return Result.failure(IllegalArgumentException("Reply cannot be empty"))
        val replyId = "rep_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val nowMs = System.currentTimeMillis()

        return safeCall(OperationType.CREATE, "agentSupportTickets/${ticket.id}/replies/$replyId") {
            db.collection("agentSupportTickets").document(ticket.id)
                .collection("replies").document(replyId)
                .set(
                    mapOf(
                        "ticketId" to ticket.id,
                        "ticketAgentUid" to ticket.agentUid,
                        "senderUid" to myUid,
                        "senderName" to senderName.take(60),
                        "senderRole" to if (isCeo) "ceo" else "agent",
                        "text" to cleanText,
                        "internalOnly" to internalOnly,
                        "createdAtMillis" to nowMs,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            if (!internalOnly) {
                val nextStatus = if (isCeo && ticket.status == "open") "waiting_for_agent" else ticket.status
                db.collection("agentSupportTickets").document(ticket.id).update(
                    mapOf(
                        "lastReplyText" to cleanText.take(200),
                        "status" to nextStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            if (isCeo && !internalOnly) {
                sendAgentSmartNotification(
                    recipientUid = ticket.agentUid,
                    recipientRole = "agent",
                    category = "support_reply",
                    title = "CEO Replied to ${ticket.ticketNumber}",
                    body = cleanText.take(200),
                    referenceId = ticket.id,
                    severity = "info"
                )
            }
        }
    }

    suspend fun ceoUpdateSupportTicket(
        ticket: AgentSupportTicket,
        newStatus: String,
        assignedStaffUid: String?,
        assignedStaffName: String?,
        internalNotes: String
    ): Result<Unit> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can update support ticket status"))
        if (newStatus !in listOf("open", "in_progress", "waiting_for_agent", "resolved", "rejected")) {
            return Result.failure(IllegalArgumentException("Invalid ticket status"))
        }
        return safeCall(OperationType.UPDATE, "agentSupportTickets/${ticket.id}") {
            db.collection("agentSupportTickets").document(ticket.id).update(
                mapOf(
                    "status" to newStatus,
                    "assignedStaffUid" to (assignedStaffUid ?: ""),
                    "assignedStaffName" to (assignedStaffName ?: ""),
                    "internalNotes" to internalNotes.trim().take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendAgentSmartNotification(
                recipientUid = ticket.agentUid,
                recipientRole = "agent",
                category = "support_status",
                title = "Ticket ${ticket.ticketNumber} → ${newStatus.replace("_", " ").uppercase()}",
                body = "Your support dispute (${ticket.subject}) was updated by CEO Support.",
                referenceId = ticket.id,
                severity = if (newStatus == "resolved") "success" else "info"
            )
            writeStructuredCeoAudit(
                actionType = "ceo_support_ticket_updated",
                targetUid = ticket.agentUid,
                agencyId = ticket.agentUid,
                previousValue = ticket.status,
                newValue = "$newStatus (txRef=${ticket.transactionRef})",
                reason = internalNotes.ifBlank { "Updated ticket ${ticket.ticketNumber}" }
            )
        }
    }

    // =========================================================================
    // 7. CEO BULK OPERATIONS (BULK AGENCY ASSIGNMENT & BULK HOST REASSIGNMENT)
    // =========================================================================

    suspend fun ceoBulkAssignAgencies(
        selectedAgencies: List<AgentProfile>,
        targetParentAgent: AgentProfile?,
        allAgencies: List<AgentProfile>,
        reason: String
    ): Result<Int> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can perform bulk agency assignments"))
        if (selectedAgencies.isEmpty()) return Result.failure(IllegalArgumentException("Select at least one agency"))
        val byUid = allAgencies.associateBy { it.agentUid }.toMutableMap()

        // Validate every agency for circular hierarchy BEFORE writing a single doc
        selectedAgencies.forEach { ag ->
            if (AgentHierarchyAndCommissionEngine.wouldCreateHierarchyCycle(ag.agentUid, targetParentAgent?.agentUid, byUid)) {
                return Result.failure(IllegalArgumentException("Bulk assignment blocked: ${ag.agencyName} would create a circular hierarchy"))
            }
        }

        return safeCall(OperationType.UPDATE, "agents") {
            val batch = db.batch()
            val newParentUid = targetParentAgent?.agentUid ?: ""
            val newParentName = targetParentAgent?.agencyName ?: ""
            val newDepth = AgentHierarchyAndCommissionEngine.computeHierarchyDepth(targetParentAgent?.agentUid, byUid)
            var count = 0

            selectedAgencies.take(30).forEach { ag ->
                if (ag.agentUid != newParentUid) {
                    batch.update(
                        db.collection("agents").document(ag.agentUid),
                        mapOf(
                            "parentAgentUid" to newParentUid,
                            "parentAgencyName" to newParentName,
                            "hierarchyDepth" to newDepth,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    count++
                }
            }
            if (targetParentAgent != null && count > 0) {
                batch.update(
                    db.collection("agents").document(targetParentAgent.agentUid),
                    mapOf(
                        "subAgencyCount" to FieldValue.increment(count.toLong()),
                        "subAgentCount" to FieldValue.increment(count.toLong()),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            writeStructuredCeoAudit(
                actionType = "ceo_bulk_agency_assignment",
                targetUid = newParentUid.ifBlank { "direct_ceo" },
                agencyId = newParentUid.ifBlank { "direct_ceo" },
                previousValue = "${selectedAgencies.size} selected agencies",
                newValue = "Assigned $count agencies to ${newParentName.ifBlank { "Direct CEO" }}",
                reason = reason
            )
            count
        }
    }

    suspend fun ceoBulkReassignHosts(
        selectedHosts: List<HostRecord>,
        targetAgency: AgentProfile,
        reason: String
    ): Result<Int> {
        if (!isCurrentUserCeo()) return Result.failure(IllegalAccessException("Only CEO can perform bulk host reassignment"))
        if (selectedHosts.isEmpty()) return Result.failure(IllegalArgumentException("Select at least one host"))
        return safeCall(OperationType.UPDATE, "hosts") {
            val batch = db.batch()
            var count = 0
            selectedHosts.take(25).forEach { host ->
                batch.update(
                    db.collection("hosts").document(host.hostUid),
                    mapOf(
                        "agencyUid" to targetAgency.agentUid,
                        "agencyName" to targetAgency.agencyName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("publicProfiles").document(host.hostUid),
                    mapOf(
                        "userId" to host.hostUid,
                        "agencyUid" to targetAgency.agentUid,
                        "agencyName" to targetAgency.agencyName,
                        "agencyCode" to targetAgency.inviteCode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                count++
            }
            batch.commit().await()
            writeStructuredCeoAudit(
                actionType = "ceo_bulk_host_reassignment",
                targetUid = targetAgency.agentUid,
                agencyId = targetAgency.agencyIdCode ?: targetAgency.agentUid,
                previousValue = "${selectedHosts.size} hosts",
                newValue = "Reassigned $count hosts to ${targetAgency.agencyName}",
                reason = reason
            )
            count
        }
    }
}

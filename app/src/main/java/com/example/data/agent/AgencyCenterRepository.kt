package com.example.data.agent

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.PublicProfile
import com.example.data.UserProfile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.UUID

/**
 * Production Firestore Repository for the Complete LALA LIVE Agency, Agent & Host Management System.
 * Always connects to the provisioned named Firestore database (`R.string.firestore_database_id`).
 */
class AgencyCenterRepository(
    context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private fun uid(): String = auth.currentUser?.uid.orEmpty()

    // --- 1. AGENCY BADGES (/agency_badges/{agencyUid}) ---

    fun observeMyAgencyBadge(agencyUid: String): Flow<AgencyBadgeRecord?> = callbackFlow {
        if (agencyUid.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val reg = db.collection("agency_badges").document(agencyUid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w("AgencyCenterRepo", "observeMyAgencyBadge error: ${err.message}")
                    trySend(null)
                    return@addSnapshotListener
                }
                trySend(snap?.toObject(AgencyBadgeRecord::class.java))
            }
        awaitClose { reg.remove() }
    }

    fun observeApprovedAgencyBadges(limitCount: Long = 100): Flow<List<AgencyBadgeRecord>> = callbackFlow {
        val reg = db.collection("agency_badges")
            .whereEqualTo("status", "approved")
            .limit(limitCount)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w("AgencyCenterRepo", "observeApprovedAgencyBadges error: ${err.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { it.toObject(AgencyBadgeRecord::class.java) }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllAgencyBadgesForCeo(limitCount: Long = 100): Flow<List<AgencyBadgeRecord>> = callbackFlow {
        val reg = db.collection("agency_badges")
            .limit(limitCount)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { it.toObject(AgencyBadgeRecord::class.java) }
                    .orEmpty()
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun submitAgencyBadgeRequest(
        agency: AgentProfile,
        badgeText: String,
        current30dIncome: Long,
        minIncomeRequired: Long = AgencyCenterEngine.DEFAULT_BADGE_MIN_30D_INCOME,
        badgeColorHex: String = "#D99B26"
    ): Result<AgencyBadgeRecord> = runCatching {
        val actorUid = uid()
        require(actorUid.isNotBlank() && actorUid == agency.agentUid) { "Only the agency owner can submit a badge." }
        val docRef = db.collection("agency_badges").document(agency.agentUid)
        val existing = docRef.get().await().toObject(AgencyBadgeRecord::class.java)
        val validated = AgencyCenterEngine.validateBadgeSubmission(
            badgeText = badgeText,
            existingBadge = existing,
            current30dIncome = current30dIncome,
            minIncomeRequired = minIncomeRequired
        ).getOrThrow()

        val monthKey = AgencyCenterEngine.currentMonthKey()
        val nextCount = if (existing?.monthKey == monthKey) existing.modificationsThisMonth + 1 else 1
        val levelNum = AgencyCenterEngine.resolveAgencyLevelProgress(current30dIncome, agency.commissionRate).levelNumber

        val payload = hashMapOf<String, Any>(
            "agencyUid" to agency.agentUid,
            "agencyName" to agency.agencyName.take(80),
            "agencyCode" to (agency.agencyIdCode ?: agency.inviteCode).take(24),
            "badgeText" to validated,
            "badgeLevel" to levelNum,
            "badgeIconUrl" to (existing?.badgeIconUrl.orEmpty()),
            "badgeColorHex" to badgeColorHex.take(16),
            "status" to "pending",
            "modificationsThisMonth" to nextCount,
            "monthKey" to monthKey,
            "minMonthlyIncomeRequired" to minIncomeRequired.coerceAtLeast(0L),
            "current30dIncome" to current30dIncome.coerceAtLeast(0L),
            "reviewNote" to "",
            "reviewedByUid" to "",
            "approvedAtMillis" to 0L,
            "createdAt" to (existing?.createdAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.set(payload, SetOptions.merge()).await()
        AgencyBadgeRecord(
            agencyUid = agency.agentUid,
            agencyName = agency.agencyName,
            agencyCode = agency.agencyIdCode ?: agency.inviteCode,
            badgeText = validated,
            badgeLevel = levelNum,
            badgeColorHex = badgeColorHex,
            status = "pending",
            modificationsThisMonth = nextCount,
            monthKey = monthKey,
            minMonthlyIncomeRequired = minIncomeRequired,
            current30dIncome = current30dIncome
        )
    }

    suspend fun ceoReviewAgencyBadge(
        agencyUid: String,
        approve: Boolean,
        reviewNote: String
    ): Result<String> = runCatching {
        val actorUid = uid()
        require(actorUid.isNotBlank()) { "Authentication required." }
        val status = if (approve) "approved" else "rejected"
        val now = System.currentTimeMillis()
        db.collection("agency_badges").document(agencyUid).update(
            mapOf(
                "status" to status,
                "reviewNote" to reviewNote.trim().take(240),
                "reviewedByUid" to actorUid,
                "approvedAtMillis" to if (approve) now else 0L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        sendInAppNotification(
            targetUid = agencyUid,
            category = "admin_announcement",
            title = if (approve) "Agency Badge Approved" else "Agency Badge Rejected",
            body = if (approve) {
                "Your custom Agency Badge has been approved and is now displayed on your agency and eligible host profiles."
            } else {
                "Your Agency Badge request was declined. ${reviewNote.ifBlank { "Please revise and resubmit." }}"
            }
        )
        status
    }

    // --- 2. ADD HOST INVITE WORKFLOW (/host_invites/{inviteId}) ---

    fun observeAgencyHostInvites(agencyUid: String, limitCount: Long = 80): Flow<List<HostInviteRecord>> = callbackFlow {
        if (agencyUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("host_invites")
            .whereEqualTo("agencyUid", agencyUid)
            .limit(limitCount)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w("AgencyCenterRepo", "observeAgencyHostInvites error: ${err.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { it.toObject(HostInviteRecord::class.java) }
                    .orEmpty()
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeIncomingHostInvitesForMe(myUid: String, limitCount: Long = 40): Flow<List<HostInviteRecord>> = callbackFlow {
        if (myUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("host_invites")
            .whereEqualTo("hostUid", myUid)
            .limit(limitCount)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w("AgencyCenterRepo", "observeIncomingHostInvites error: ${err.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { it.toObject(HostInviteRecord::class.java) }
                    .orEmpty()
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Step 1-4 of Add Host Workflow:
     * Validates Host ID against Firestore `publicProfiles`, verifies host is not already bound to another agency,
     * prevents duplicate pending invite, writes `/host_invites/{inviteId}`, and delivers inbox notification to host.
     */
    suspend fun sendAddHostInvite(
        agency: AgentProfile,
        hostIdInput: String,
        note: String = ""
    ): Result<HostInviteRecord> = runCatching {
        val actorUid = uid()
        require(actorUid.isNotBlank() && actorUid == agency.agentUid) { "Only the agency owner can send host invitations." }
        require(agency.status.equals("approved", ignoreCase = true) && agency.enabled) { "Your agency must be active and approved." }
        val cleanInput = hostIdInput.trim()
        require(cleanInput.length >= 3) { "Please enter a valid Host ID." }

        // Look up target host in publicProfiles by lalaId, lalaIdLower, or direct userId
        val targetProfile = findPublicProfileByHostId(cleanInput)
            ?: throw IllegalArgumentException("Host ID \"$cleanInput\" was not found.")

        require(targetProfile.userId != actorUid) { "You cannot invite yourself as a host." }
        if (!targetProfile.agencyUid.isNullOrBlank()) {
            throw IllegalStateException("${targetProfile.displayName} already belongs to an agency (${targetProfile.agencyName ?: "Active Agency"}). Hosts cannot join multiple agencies simultaneously.")
        }

        // Prevent duplicate pending invite from this agency to this host
        val existingInvites = db.collection("host_invites")
            .whereEqualTo("agencyUid", agency.agentUid)
            .whereEqualTo("hostUid", targetProfile.userId)
            .get()
            .await()
        val hasPending = existingInvites.documents.any { it.getString("status") == "pending" }
        require(!hasPending) { "A pending invitation has already been sent to ${targetProfile.displayName}." }

        val inviteId = "hinv_${agency.agentUid.take(8)}_${targetProfile.userId.take(8)}_${System.currentTimeMillis()}"
        val now = System.currentTimeMillis()
        val expiresAt = now + 7L * 86_400_000L
        val agencyCode = (agency.agencyIdCode ?: agency.inviteCode).ifBlank { agency.agentUid.take(8) }

        val data = hashMapOf<String, Any>(
            "agencyUid" to agency.agentUid,
            "agencyName" to agency.agencyName.take(80),
            "agencyCode" to agencyCode.take(24),
            "invitedByUid" to actorUid,
            "hostUid" to targetProfile.userId,
            "hostName" to targetProfile.displayName.ifBlank { "LALA Host" }.take(60),
            "hostLalaId" to targetProfile.lalaId.ifBlank { cleanInput }.take(24),
            "hostAvatarUri" to targetProfile.avatarUri.orEmpty().take(250_000),
            "status" to "pending",
            "note" to note.trim().take(200),
            "respondedAtMillis" to 0L,
            "expiresAtMillis" to expiresAt,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("host_invites").document(inviteId).set(data).await()

        sendInAppNotification(
            targetUid = targetProfile.userId,
            category = "system_message",
            title = "Agency Host Invitation",
            body = "${agency.agencyName} (ID: $agencyCode) invited you to join as an official host. Open My Agency to Accept or Reject."
        )

        HostInviteRecord(
            id = inviteId,
            agencyUid = agency.agentUid,
            agencyName = agency.agencyName,
            agencyCode = agencyCode,
            invitedByUid = actorUid,
            hostUid = targetProfile.userId,
            hostName = targetProfile.displayName,
            hostLalaId = targetProfile.lalaId,
            hostAvatarUri = targetProfile.avatarUri.orEmpty(),
            status = "pending",
            note = note,
            expiresAtMillis = expiresAt
        )
    }

    /**
     * Step 5-8 of Add Host Workflow:
     * Invited host Accepts or Rejects the agency invitation.
     * On Accept, atomically updates `host_invites`, `users/{hostUid}`, `publicProfiles/{hostUid}`, and notifies the agency owner.
     */
    suspend fun respondToHostInvite(
        invite: HostInviteRecord,
        accept: Boolean,
        myProfile: UserProfile
    ): Result<String> = runCatching {
        val actorUid = uid()
        require(actorUid.isNotBlank() && actorUid == invite.hostUid) { "Only the invited host can respond to this invitation." }
        require(invite.status == "pending") { "This invitation has already been processed (${invite.status})." }

        val now = System.currentTimeMillis()
        if (!accept) {
            db.collection("host_invites").document(invite.id).update(
                mapOf(
                    "status" to "rejected",
                    "respondedAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendInAppNotification(
                targetUid = invite.agencyUid,
                category = "system_message",
                title = "Host Invitation Declined",
                body = "${myProfile.displayName.ifBlank { invite.hostName }} declined your agency joining invitation."
            )
            return@runCatching "rejected"
        }

        if (!myProfile.hostAgencyUid.isNullOrBlank()) {
            throw IllegalStateException("You are already a member of an agency. Quit your current agency first.")
        }

        val batch = db.batch()
        batch.update(
            db.collection("host_invites").document(invite.id),
            mapOf(
                "status" to "accepted",
                "respondedAtMillis" to now,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.update(
            db.collection("users").document(actorUid),
            mapOf(
                "hostAgencyUid" to invite.agencyUid,
                "agencyName" to invite.agencyName,
                "agencyCode" to invite.agencyCode,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            db.collection("publicProfiles").document(actorUid),
            mapOf(
                "userId" to actorUid,
                "lalaId" to myProfile.lalaId.ifBlank { invite.hostLalaId },
                "displayName" to myProfile.displayName.ifBlank { invite.hostName },
                "agencyUid" to invite.agencyUid,
                "agencyName" to invite.agencyName,
                "agencyCode" to invite.agencyCode,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        )
        batch.commit().await()

        // Ensure host record exists in `hosts/{hostUid}` for agency dashboard visibility
        runCatching {
            val hostRef = db.collection("hosts").document(actorUid)
            hostRef.set(
                mapOf(
                    "hostUid" to actorUid,
                    "hostName" to myProfile.displayName.ifBlank { invite.hostName }.take(60),
                    "hostLalaId" to myProfile.lalaId.ifBlank { invite.hostLalaId }.take(24),
                    "agencyUid" to invite.agencyUid,
                    "agencyName" to invite.agencyName.take(80),
                    "verified" to true,
                    "status" to "active",
                    "commissionRate" to 70,
                    "monthlySalaryCoins" to 0,
                    "workingHours" to 0,
                    "liveSessions" to 0,
                    "totalPointsEarned" to myProfile.totalEarnedDiamonds.toInt().coerceAtLeast(0),
                    "bonusEarned" to 0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }

        sendInAppNotification(
            targetUid = invite.agencyUid,
            category = "system_message",
            title = "Host Joined Your Agency",
            body = "${myProfile.displayName.ifBlank { invite.hostName }} (ID: ${myProfile.lalaId}) accepted your invitation and joined ${invite.agencyName}!"
        )
        "accepted"
    }

    // --- 3. AGENCY REVIEW MODE SETTINGS ---

    suspend fun updateAgencyReviewMode(agencyUid: String, mode: AgencyReviewMode): Result<Unit> = runCatching {
        val actorUid = uid()
        require(actorUid.isNotBlank() && actorUid == agencyUid) { "Only the agency owner can update review settings." }
        db.collection("agents").document(agencyUid).update(
            mapOf(
                "reviewMode" to mode.firestoreValue,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    // --- 4. UNIQUE REFERRAL ATTRIBUTION (/referral_attributions/{userUid}) ---

    suspend fun registerReferralAttribution(
        newUserProfile: UserProfile,
        inviteCodeOrAgentUid: String,
        roleType: String = "host"
    ): Result<AgentReferralAttribution> = runCatching {
        val actorUid = uid()
        require(actorUid.isNotBlank() && actorUid == newUserProfile.userId) { "Authentication mismatch." }
        val attrRef = db.collection("referral_attributions").document(actorUid)
        if (attrRef.get().await().exists()) {
            throw IllegalStateException("Referral attribution is already locked for this account.")
        }

        val clean = inviteCodeOrAgentUid.trim().uppercase()
        val agentsSnap = db.collection("agents").whereEqualTo("status", "approved").limit(100).get().await()
        val matched = agentsSnap.documents
            .mapNotNull { it.toObject(AgentProfile::class.java) }
            .firstOrNull { ag ->
                ag.enabled && (
                    ag.inviteCode.equals(clean, ignoreCase = true) ||
                        ag.agencyIdCode.equals(clean, ignoreCase = true) ||
                        ag.agentUid == inviteCodeOrAgentUid.trim()
                    )
            } ?: throw IllegalArgumentException("Invalid or inactive referral code.")

        require(matched.agentUid != actorUid) { "Self-referral is not allowed." }
        val parentAgencyUid = matched.parentAgentUid?.takeIf { it.isNotBlank() } ?: matched.agentUid
        val record = hashMapOf<String, Any>(
            "userUid" to actorUid,
            "userName" to newUserProfile.displayName.take(60),
            "userLalaId" to newUserProfile.lalaId.take(24),
            "referrerAgentUid" to matched.agentUid,
            "referrerInviteCode" to matched.inviteCode.take(24),
            "parentAgencyUid" to parentAgencyUid,
            "roleType" to if (roleType == "agent") "agent" else "host",
            "createdAt" to FieldValue.serverTimestamp()
        )
        attrRef.set(record).await()
        AgentReferralAttribution(
            userUid = actorUid,
            userName = newUserProfile.displayName,
            userLalaId = newUserProfile.lalaId,
            referrerAgentUid = matched.agentUid,
            referrerInviteCode = matched.inviteCode,
            parentAgencyUid = parentAgencyUid,
            roleType = if (roleType == "agent") "agent" else "host"
        )
    }

    // --- 5. ALL ACTIVE HOSTS STREAM FOR 4-CATEGORY AGENCY RANKINGS ---

    fun observeAllActiveHostsForRanking(limitCount: Long = 200): Flow<List<HostRecord>> = callbackFlow {
        val reg = db.collection("hosts")
            .limit(limitCount)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { it.toObject(HostRecord::class.java) }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    // --- 6. REMOVE HOST (PRESERVES ALL HISTORICAL COMMISSIONS & RECORDS) ---

    suspend fun removeHostPreservingHistory(
        agency: AgentProfile,
        host: HostRecord,
        reason: String
    ): Result<Unit> = runCatching {
        val actorUid = uid()
        require(actorUid.isNotBlank() && actorUid == agency.agentUid) { "Only the agency owner can remove hosts." }
        require(host.agencyUid == agency.agentUid) { "Host does not belong to your agency." }

        val reqId = "hrm_owner_${host.hostUid.take(8)}_${System.currentTimeMillis()}"
        // Record removal history without deleting any prior earnings or commissions
        db.collection("hostRemovalRequests").document(reqId).set(
            mapOf(
                "hostUid" to host.hostUid,
                "hostName" to host.hostName.take(60),
                "agencyUid" to agency.agentUid,
                "agencyName" to agency.agencyName.take(80),
                "agentUid" to agency.agentUid,
                "requestedByUid" to actorUid,
                "reason" to reason.ifBlank { "Removed by Agency Owner" }.take(240),
                "status" to "pending_agent",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        runCatching {
            db.collection("users").document(host.hostUid).update(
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
            db.collection("publicProfiles").document(host.hostUid).update(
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
            db.collection("hosts").document(host.hostUid).update(
                mapOf(
                    "agencyUid" to "",
                    "agencyName" to "",
                    "status" to "suspended",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        sendInAppNotification(
            targetUid = host.hostUid,
            category = "system_message",
            title = "Removed From Agency",
            body = "You have been removed from ${agency.agencyName}. Reason: ${reason.ifBlank { "Agency management update" }}. Your historical earnings remain preserved."
        )
    }

    // --- 7. CEO / ADMIN AGENCY CENTER MANAGEMENT (UNIFIED NEW SYSTEM) ---

    fun observeAllAgenciesForCeo(limitCount: Long = 200): Flow<List<AgentProfile>> = callbackFlow {
        val reg = db.collection("agents")
            .limit(limitCount)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { it.toObject(AgentProfile::class.java) }.orEmpty()
                    .sortedByDescending { it.accumulatedEarnings }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllHostViolationsForCeo(limitCount: Long = 150): Flow<List<com.example.data.policy.HostViolationRecord>> = callbackFlow {
        val reg = db.collection("host_violations")
            .limit(limitCount)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(com.example.data.policy.HostViolationRecord::class.java)?.copy(id = it.id)
                }.orEmpty().sortedByDescending { it.createdAtMillis }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeAllHostInvitesForCeo(limitCount: Long = 150): Flow<List<HostInviteRecord>> = callbackFlow {
        val reg = db.collection("host_invites")
            .limit(limitCount)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(HostInviteRecord::class.java)?.copy(id = it.id)
                }.orEmpty().sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun ceoUpdateAgencyStatusAndRate(
        agency: AgentProfile,
        newStatus: String,
        newCommissionRate: Int,
        newReviewMode: AgencyReviewMode? = null
    ): Result<Unit> = runCatching {
        val actorUid = uid()
        require(actorUid.isNotBlank()) { "Sign in required." }
        val cleanStatus = newStatus.lowercase().takeIf { it in listOf("pending", "approved", "suspended", "rejected") }
            ?: throw IllegalArgumentException("Invalid agency status: $newStatus")
        val clampedRate = newCommissionRate.coerceIn(4, 20)
        val levelCode = when {
            clampedRate >= 20 -> "A5"
            clampedRate >= 16 -> "A4"
            clampedRate >= 12 -> "A3"
            clampedRate >= 8 -> "A2"
            else -> "A1"
        }
        val updates = hashMapOf<String, Any>(
            "status" to cleanStatus,
            "enabled" to (cleanStatus == "approved"),
            "agentPrivilegeActive" to (cleanStatus == "approved"),
            "commissionRate" to clampedRate,
            "agentLevel" to levelCode,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (newReviewMode != null) {
            updates["reviewMode"] = newReviewMode.firestoreValue
        }
        db.collection("agents").document(agency.agentUid).update(updates).await()

        sendInAppNotification(
            targetUid = agency.agentUid,
            category = "system_message",
            title = "Agency Status Updated",
            body = "Your agency ${agency.agencyName} is now ${cleanStatus.uppercase()} at $levelCode ($clampedRate% commission on 70% host base)."
        )
    }

    /**
     * CEO Panel → Open Agency directly for any user by User ID.
     * The target user's numeric User ID automatically becomes their Agency Code (`inviteCode` & `agencyIdCode`),
     * and their "Agent" (My Agent) panel unlocks immediately on their Me screen.
     */
    suspend fun ceoOpenAgencyForUser(
        targetUser: UserProfile,
        agencyName: String,
        country: String,
        commissionRate: Int,
        actorName: String
    ): Result<AgentProfile> = runCatching {
        val actorUid = uid()
        require(actorUid.isNotBlank()) { "Sign in required." }
        require(targetUser.userId.isNotBlank()) { "Please select a valid user first." }
        val cleanName = agencyName.trim().ifBlank { "${targetUser.displayName.ifBlank { "Official" }} Agency" }.take(80)
        require(cleanName.length >= 2) { "Agency name must be at least 2 characters." }
        val cleanCountry = country.trim().ifBlank { targetUser.countryName?.ifBlank { "Pakistan" } ?: "Pakistan" }.take(40)
        val clampedRate = commissionRate.coerceIn(4, 20)
        val levelCode = when {
            clampedRate >= 20 -> "A5"
            clampedRate >= 16 -> "A4"
            clampedRate >= 12 -> "A3"
            clampedRate >= 8 -> "A2"
            else -> "A1"
        }
        val numericAgencyCode = AgencyCenterEngine.resolveCanonicalAgencyCode(targetUser.lalaId, targetUser.userId)
        val nowMillis = System.currentTimeMillis()
        val agentRef = db.collection("agents").document(targetUser.userId)
        val existing = runCatching { agentRef.get(Source.SERVER).await() }
            .getOrElse { agentRef.get().await() }
            .toObject(AgentProfile::class.java)

        val agentData = hashMapOf<String, Any>(
            "agentUid" to targetUser.userId,
            "agencyName" to cleanName,
            "country" to cleanCountry,
            "agentLevel" to levelCode,
            "commissionRate" to clampedRate,
            "inviteCode" to numericAgencyCode,
            "agencyIdCode" to numericAgencyCode,
            "ownerName" to targetUser.displayName.ifBlank { "Agent" }.take(60),
            "ownerLalaId" to numericAgencyCode,
            "status" to "approved",
            "enabled" to true,
            "hostCount" to (existing?.hostCount ?: 0),
            "subAgentCount" to (existing?.subAgentCount ?: 0),
            "subAgencyCount" to (existing?.subAgencyCount ?: 0),
            "earnedToday" to (existing?.earnedToday ?: 0),
            "accumulatedEarnings" to (existing?.accumulatedEarnings ?: 0),
            "dailyTargetPoints" to (existing?.dailyTargetPoints ?: 500_000),
            "monthlyTargetPoints" to (existing?.monthlyTargetPoints ?: 15_000_000),
            "agentPrivilegeActive" to true,
            "agentPrivilegeStatus" to "active",
            "canCreateSubAgency" to true,
            "canManageSubAgencies" to true,
            "canTransferAgencies" to false,
            "canApproveHostRequests" to true,
            "hierarchyDepth" to (existing?.hierarchyDepth ?: 0),
            "agentActivatedByUid" to actorUid,
            "agentActivatedAtMillis" to nowMillis,
            "reviewMode" to (existing?.reviewMode?.ifBlank { "auto_approve" } ?: "auto_approve"),
            "createdAt" to (existing?.createdAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        existing?.parentAgentUid?.takeIf { it.isNotBlank() }?.let { agentData["parentAgentUid"] = it }
        existing?.parentAgencyName?.takeIf { it.isNotBlank() }?.let { agentData["parentAgencyName"] = it }

        agentRef.set(agentData, SetOptions.merge()).await()

        // Initialize Agent Wallet if absent
        runCatching {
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
            }
        }

        // Immediately activate Agent flag, agency_owner role & numeric Agency Code on users/{uid} and publicProfiles/{uid}
        val effectiveRole = if (targetUser.role.equals("ceo", ignoreCase = true)) "ceo" else "agency_owner"
        val cleanLalaId = targetUser.lalaId.ifBlank { numericAgencyCode }
        val cleanDisplayName = targetUser.displayName.ifBlank { cleanName }
        runCatching {
            db.collection("users").document(targetUser.userId).update(
                mapOf(
                    "agentActive" to true,
                    "agencyBadge" to true,
                    "role" to effectiveRole,
                    "agencyName" to cleanName,
                    "agencyCode" to numericAgencyCode,
                    "agencyIdCode" to numericAgencyCode,
                    "agentLevel" to levelCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        runCatching {
            db.collection("publicProfiles").document(targetUser.userId).set(
                mapOf(
                    "userId" to targetUser.userId,
                    "lalaId" to cleanLalaId,
                    "lalaIdLower" to cleanLalaId.lowercase(),
                    "displayName" to cleanDisplayName,
                    "displayNameLower" to cleanDisplayName.lowercase(),
                    "agencyUid" to targetUser.userId,
                    "agencyName" to cleanName,
                    "agencyCode" to numericAgencyCode,
                    "agencyBadge" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        }

        sendInAppNotification(
            targetUid = targetUser.userId,
            category = "system_message",
            title = "Agency Opened! Agent Option Unlocked",
            body = "${actorName.ifBlank { "CEO" }} opened your agency \"$cleanName\" ($levelCode • $clampedRate%). Your Agency Code is $numericAgencyCode. Share this code with hosts to join your agency, and open Me → Agent to manage your Hosts and Sub-Agents!"
        )

        AgentProfile(
            id = targetUser.userId,
            agentUid = targetUser.userId,
            agencyName = cleanName,
            country = cleanCountry,
            agentLevel = levelCode,
            commissionRate = clampedRate,
            inviteCode = numericAgencyCode,
            agencyIdCode = numericAgencyCode,
            ownerName = targetUser.displayName,
            ownerLalaId = numericAgencyCode,
            status = "approved",
            enabled = true,
            agentPrivilegeActive = true,
            agentPrivilegeStatus = "active",
            canCreateSubAgency = true,
            canManageSubAgencies = true,
            canApproveHostRequests = true
        )
    }

    // --- 8. SUB-AGENT LINK + INBOX VERIFICATION CODE (OTP) FLOW ---

    suspend fun lookupUserProfileById(input: String): Result<PublicProfile> = runCatching {
        val clean = input.trim()
        require(clean.length >= 3) { "Please enter a valid User ID." }
        findPublicProfileByHostId(clean)
            ?: throw IllegalArgumentException("No user found with ID \"$clean\".")
    }

    suspend fun lookupSponsorAgentByLinkOrCode(rawInput: String): Result<AgentProfile> = runCatching {
        val code = AgencyCenterEngine.extractSponsorCodeFromInput(rawInput)
        require(code.length >= 3) { "Please enter a valid Agent Link or Sponsor Agent ID." }
        val digits = code.filter { it.isDigit() }
        val snap = runCatching {
            db.collection("agents").whereEqualTo("status", "approved").get(Source.SERVER).await()
        }.getOrElse {
            db.collection("agents").whereEqualTo("status", "approved").get().await()
        }
        val matched = snap.documents
            .mapNotNull { it.toObject(AgentProfile::class.java) }
            .firstOrNull { ag ->
                ag.enabled && (
                    ag.inviteCode.equals(code, ignoreCase = true) ||
                        ag.agencyIdCode.equals(code, ignoreCase = true) ||
                        ag.ownerLalaId.equals(code, ignoreCase = true) ||
                        ag.agentUid == code ||
                        (digits.length >= 4 && (
                            ag.ownerLalaId.orEmpty().filter { it.isDigit() } == digits ||
                                ag.agencyIdCode.orEmpty().filter { it.isDigit() } == digits ||
                                ag.inviteCode.filter { it.isDigit() } == digits
                            ))
                    )
            } ?: throw IllegalArgumentException("No active Sponsor Agency found for \"$code\".")
        matched
    }

    /**
     * Step 1 of Sub-Agent Opening Flow:
     * Looks up the target user by ID (the person opening/creating the new agency),
     * generates a 6-digit verification code stored at `/agencyVerificationCodes/{targetUid}`,
     * and delivers that code directly to the TARGET USER'S Inbox (the person creating the agency).
     */
    suspend fun requestSubAgentVerificationCode(
        sponsorAgent: AgentProfile,
        targetUserIdInput: String
    ): Result<SubAgentVerificationCodeRecord> = runCatching {
        val actorUid = uid()
        require(actorUid.isNotBlank()) { "Please sign in first." }
        require(sponsorAgent.status.equals("approved", ignoreCase = true) && sponsorAgent.enabled) {
            "Sponsor agency is not active."
        }
        val target = findPublicProfileByHostId(targetUserIdInput.trim())
            ?: throw IllegalArgumentException("User ID \"${targetUserIdInput.trim()}\" was not found.")
        require(target.userId != sponsorAgent.agentUid) {
            "You cannot register your own account as your sub-agent."
        }
        require(actorUid == target.userId || actorUid == sponsorAgent.agentUid) {
            "Only the account holder or the sponsor agent can request this verification code."
        }

        // Prevent duplicating an already approved agency
        val existingAgent = runCatching {
            db.collection("agents").document(target.userId).get(Source.SERVER).await()
        }.getOrElse {
            db.collection("agents").document(target.userId).get().await()
        }.toObject(AgentProfile::class.java)
        if (existingAgent != null && existingAgent.status.equals("approved", ignoreCase = true)) {
            throw IllegalStateException("${target.displayName} already has an active Agency (${existingAgent.agencyName}).")
        }

        val code = (100_000 + SecureRandom().nextInt(900_000)).toString()
        val now = System.currentTimeMillis()
        val expiresAt = now + 10L * 60_000L
        val sponsorCode = AgencyCenterEngine.resolveCanonicalAgencyCode(
            sponsorAgent.ownerLalaId ?: sponsorAgent.agencyIdCode ?: sponsorAgent.inviteCode,
            sponsorAgent.agentUid
        )
        val targetNumericId = AgencyCenterEngine.resolveCanonicalAgencyCode(target.lalaId, target.userId)

        val payload = hashMapOf<String, Any>(
            "targetUid" to target.userId,
            "targetLalaId" to targetNumericId,
            "targetName" to target.displayName.ifBlank { "User" }.take(60),
            "sponsorAgentUid" to sponsorAgent.agentUid,
            "sponsorAgencyName" to sponsorAgent.agencyName.take(80),
            "sponsorCode" to sponsorCode,
            "code" to code,
            "used" to false,
            "expiresAtMillis" to expiresAt,
            "requestedByUid" to actorUid,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("agencyVerificationCodes").document(target.userId).set(payload).await()

        // Deliver the 6-digit code to the INBOX of the user who is creating/becoming the agency!
        sendInAppNotification(
            targetUid = target.userId,
            category = "system_message",
            title = "Agency Verification Code: $code",
            body = "Your verification code to open an agency under ${sponsorAgent.agencyName} (Sponsor ID: $sponsorCode) is $code. Enter this code to activate your Agent option. Valid for 10 minutes."
        )

        SubAgentVerificationCodeRecord(
            targetUid = target.userId,
            targetLalaId = targetNumericId,
            targetName = target.displayName,
            sponsorAgentUid = sponsorAgent.agentUid,
            sponsorAgencyName = sponsorAgent.agencyName,
            sponsorCode = sponsorCode,
            code = code,
            used = false,
            expiresAtMillis = expiresAt,
            requestedByUid = actorUid
        )
    }

    /**
     * Step 2 of Sub-Agent Opening Flow:
     * Verifies the 6-digit Inbox code for the target user, marks it used,
     * opens the user's Agency under `sponsorAgent` (with the user's own numeric ID as their Agency Code),
     * unlocks their Agent option, and adds them immediately to the sponsor's Sub-Agent list.
     */
    suspend fun verifyAndOpenSubAgency(
        sponsorAgent: AgentProfile,
        targetUserIdInput: String,
        verificationCode: String,
        customAgencyName: String = "",
        country: String = "Pakistan"
    ): Result<AgentProfile> = runCatching {
        val actorUid = uid()
        require(actorUid.isNotBlank()) { "Please sign in first." }
        val cleanCode = verificationCode.trim().filter { it.isDigit() }
        require(cleanCode.length == 6) { "Please enter the 6-digit verification code from Inbox." }

        val target = findPublicProfileByHostId(targetUserIdInput.trim())
            ?: throw IllegalArgumentException("User ID \"${targetUserIdInput.trim()}\" was not found.")
        require(target.userId != sponsorAgent.agentUid) { "Sponsor cannot register themselves." }
        require(actorUid == target.userId || actorUid == sponsorAgent.agentUid) {
            "Not authorized to verify this agency registration."
        }

        val codeRef = db.collection("agencyVerificationCodes").document(target.userId)
        val codeSnap = runCatching { codeRef.get(Source.SERVER).await() }.getOrElse { codeRef.get().await() }
        val codeRec = codeSnap.toObject(SubAgentVerificationCodeRecord::class.java)
            ?: throw IllegalStateException("No verification code found. Tap 'Get Code' first.")
        require(!codeRec.used) { "This verification code has already been used. Tap 'Get Code' for a new one." }
        require(codeRec.sponsorAgentUid == sponsorAgent.agentUid) {
            "Verification code belongs to a different sponsor agent. Tap 'Get Code' again."
        }
        require(System.currentTimeMillis() <= codeRec.expiresAtMillis) {
            "Verification code has expired. Tap 'Get Code' to receive a fresh code in Inbox."
        }
        require(codeRec.code == cleanCode) {
            "Incorrect verification code. Please check the 6-digit code in ${target.displayName}'s Inbox."
        }

        val numericAgencyCode = AgencyCenterEngine.resolveCanonicalAgencyCode(target.lalaId, target.userId)
        val resolvedName = customAgencyName.trim()
            .ifBlank { "${target.displayName.ifBlank { "Agent $numericAgencyCode" }} Agency" }
            .take(80)
        val resolvedCountry = country.trim().ifBlank { target.countryName?.ifBlank { sponsorAgent.country } ?: "Pakistan" }.take(40)
        val subRate = minOf(sponsorAgent.commissionRate.coerceIn(4, 20), 8).coerceAtLeast(4)
        val subLevel = when {
            subRate >= 20 -> "A5"
            subRate >= 16 -> "A4"
            subRate >= 12 -> "A3"
            subRate >= 8 -> "A2"
            else -> "A1"
        }
        val nowMillis = System.currentTimeMillis()

        // 1. Mark code as used first
        codeRef.update(
            mapOf(
                "used" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        // 2. Create / activate Sub-Agent document under sponsorAgent
        val agentRef = db.collection("agents").document(target.userId)
        val agentPayload = hashMapOf<String, Any>(
            "agentUid" to target.userId,
            "agencyName" to resolvedName,
            "country" to resolvedCountry,
            "agentLevel" to subLevel,
            "commissionRate" to subRate,
            "inviteCode" to numericAgencyCode,
            "agencyIdCode" to numericAgencyCode,
            "ownerName" to target.displayName.ifBlank { "Agent" }.take(60),
            "ownerLalaId" to numericAgencyCode,
            "status" to "approved",
            "enabled" to true,
            "hostCount" to 0,
            "subAgentCount" to 0,
            "subAgencyCount" to 0,
            "earnedToday" to 0,
            "accumulatedEarnings" to 0,
            "dailyTargetPoints" to 500_000,
            "monthlyTargetPoints" to 15_000_000,
            "parentAgentUid" to sponsorAgent.agentUid,
            "parentAgencyName" to sponsorAgent.agencyName.take(80),
            "agentPrivilegeActive" to true,
            "agentPrivilegeStatus" to "active",
            "canCreateSubAgency" to true,
            "canManageSubAgencies" to true,
            "canTransferAgencies" to false,
            "canApproveHostRequests" to true,
            "hierarchyDepth" to (sponsorAgent.hierarchyDepth + 1).coerceAtMost(10),
            "agentActivatedByUid" to sponsorAgent.agentUid,
            "agentActivatedAtMillis" to nowMillis,
            "reviewMode" to "auto_approve",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        agentRef.set(agentPayload).await()

        // 3. Initialize Agent Wallet
        runCatching {
            val walletRef = db.collection("agentWallets").document(target.userId)
            if (!walletRef.get().await().exists()) {
                walletRef.set(
                    mapOf(
                        "agentUid" to target.userId,
                        "agencyName" to resolvedName,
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
            }
        }

        // 4. Activate Agent metadata on target user's profile & publicProfile
        runCatching {
            db.collection("users").document(target.userId).update(
                mapOf(
                    "agentActive" to true,
                    "agencyName" to resolvedName,
                    "agencyCode" to numericAgencyCode,
                    "agencyIdCode" to numericAgencyCode,
                    "agentLevel" to subLevel,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        runCatching {
            db.collection("publicProfiles").document(target.userId).update(
                mapOf(
                    "agencyUid" to target.userId,
                    "agencyName" to resolvedName,
                    "agencyCode" to numericAgencyCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        // 5. Increment sponsor's sub-agency counter
        runCatching {
            db.collection("agents").document(sponsorAgent.agentUid).update(
                mapOf(
                    "subAgencyCount" to FieldValue.increment(1L),
                    "subAgentCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }

        // 6. Notify both the new Sub-Agent and the Sponsor Agent
        sendInAppNotification(
            targetUid = target.userId,
            category = "system_message",
            title = "Congratulations! Your Agency is Active",
            body = "You are now an official Agent under ${sponsorAgent.agencyName}! Your Agency Code is $numericAgencyCode. Open Me → Agent to manage your Hosts and Sub-Agents."
        )
        sendInAppNotification(
            targetUid = sponsorAgent.agentUid,
            category = "system_message",
            title = "New Sub-Agent Joined Your Network",
            body = "${target.displayName} (ID: $numericAgencyCode) verified their code and opened \"$resolvedName\" as your Sub-Agent!"
        )

        AgentProfile(
            id = target.userId,
            agentUid = target.userId,
            agencyName = resolvedName,
            country = resolvedCountry,
            agentLevel = subLevel,
            commissionRate = subRate,
            inviteCode = numericAgencyCode,
            agencyIdCode = numericAgencyCode,
            ownerName = target.displayName,
            ownerLalaId = numericAgencyCode,
            status = "approved",
            enabled = true,
            parentAgentUid = sponsorAgent.agentUid,
            parentAgencyName = sponsorAgent.agencyName,
            agentPrivilegeActive = true,
            agentPrivilegeStatus = "active",
            canCreateSubAgency = true,
            canManageSubAgencies = true,
            canApproveHostRequests = true
        )
    }

    suspend fun ceoSaveAgencyCommissionTiers(
        currentPolicy: com.example.data.policy.PlatformPolicyConfig,
        tierPercents: List<Int>,
        actorName: String
    ): Result<Int> = runCatching {
        val actorUid = uid()
        require(actorUid.isNotBlank()) { "Sign in required." }
        require(tierPercents.size == 5) { "Exactly 5 agency commission tiers (L1–L5) are required." }
        val sanitized = tierPercents.map { it.coerceIn(1, 20) }
        for (i in 1 until sanitized.size) {
            require(sanitized[i] >= sanitized[i - 1]) { "Tier percentages must be non-decreasing from L1 to L5 (max 20%)." }
        }
        val baseLevels = AgencyCenterEngine.resolveAgencyCommissionLevels(currentPolicy)
        val updatedLevels = baseLevels.mapIndexed { idx, rule ->
            mapOf(
                "levelCode" to "A${idx + 1}",
                "displayName" to rule.displayName,
                "monthlyIncomeTargetGems" to rule.monthlyIncomeTargetGems,
                "commissionPercent" to sanitized[idx].toDouble(),
                "minActiveHosts" to rule.minActiveHosts,
                "active" to true
            )
        }
        val nextVersion = (currentPolicy.version + 1).coerceAtLeast(1)
        val giftDist = mapOf(
            "customDistributionActive" to currentPolicy.giftDistribution.customDistributionActive,
            "hostPercent" to currentPolicy.giftDistribution.hostPercent,
            "agencyPercent" to currentPolicy.giftDistribution.agencyPercent,
            "agentPercent" to currentPolicy.giftDistribution.agentPercent,
            "platformPercent" to currentPolicy.giftDistribution.platformPercent,
            "preventDoubleCommission" to currentPolicy.giftDistribution.preventDoubleCommission
        )
        db.collection("platform_policy_configs").document("active").set(
            mapOf(
                "version" to nextVersion,
                "status" to "active",
                "agentLevels" to updatedLevels,
                "giftDistribution" to giftDist,
                "updatedByUid" to actorUid,
                "updatedByName" to actorName.ifBlank { "CEO" }.take(60),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
        nextVersion
    }

    suspend fun ceoIssueHostViolation(
        host: HostRecord,
        severity: String,
        reason: String,
        evidenceUrl: String,
        banDurationHours: Int,
        permanentBan: Boolean,
        actorName: String
    ): Result<Unit> = runCatching {
        val actorUid = uid()
        require(actorUid.isNotBlank()) { "Sign in required." }
        val cleanReason = reason.trim()
        require(cleanReason.length >= 4) { "Please provide a clear violation reason." }
        val cleanSeverity = severity.lowercase().takeIf { it in listOf("warning", "fine", "suspend", "ban") } ?: "warning"
        val now = System.currentTimeMillis()
        val expiresAt = if (!permanentBan && banDurationHours > 0) now + banDurationHours.toLong() * 3_600_000L else 0L
        val vioId = "hvio_${host.hostUid.take(8)}_$now"
        val hostAgencyUid = host.agencyUid.orEmpty()
        db.collection("host_violations").document(vioId).set(
            mapOf(
                "hostUid" to host.hostUid,
                "hostName" to host.hostName.take(60),
                "agencyUid" to hostAgencyUid,
                "severity" to cleanSeverity,
                "reason" to cleanReason.take(300),
                "penaltySummary" to cleanReason.take(300),
                "evidenceUrl" to evidenceUrl.trim().take(400),
                "banDurationHours" to if (permanentBan) 0 else banDurationHours.coerceAtLeast(0),
                "permanentBan" to permanentBan,
                "banExpiresAtMillis" to expiresAt,
                "status" to "active",
                "issuedByUid" to actorUid,
                "issuedByName" to actorName.ifBlank { "CEO" }.take(60),
                "createdAtMillis" to now,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()

        val durationLabel = when {
            permanentBan -> "Permanent"
            banDurationHours > 0 -> "${banDurationHours}h"
            else -> "Warning"
        }
        sendInAppNotification(
            targetUid = host.hostUid,
            category = "system_message",
            title = "Host Violation Notice (${cleanSeverity.uppercase()})",
            body = "Reason: $cleanReason • Duration: $durationLabel"
        )
        if (hostAgencyUid.isNotBlank() && hostAgencyUid != host.hostUid) {
            sendInAppNotification(
                targetUid = hostAgencyUid,
                category = "system_message",
                title = "Agency Host Violation: ${host.hostName}",
                body = "${cleanSeverity.uppercase()} ($durationLabel) — $cleanReason"
            )
        }
    }

    // --- HELPERS ---

    private suspend fun findPublicProfileByHostId(input: String): PublicProfile? {
        val parsed = com.example.data.CeoAdminEconomyEngine.normalizeQuery(input)
        val clean = parsed.raw
        val stripped = parsed.strippedId
        val digits = parsed.digitsOnly
        if (clean.isEmpty()) return null

        suspend fun queryServerFirst(q: com.google.firebase.firestore.Query): List<com.google.firebase.firestore.DocumentSnapshot> =
            runCatching { q.get(com.google.firebase.firestore.Source.SERVER).await().documents }
                .getOrElse { runCatching { q.get().await().documents }.getOrDefault(emptyList()) }

        // 1. Direct UID lookup
        if (clean.length >= 6 && !clean.contains(" ")) {
            val byUid = runCatching {
                val ref = db.collection("publicProfiles").document(clean)
                val snap = runCatching { ref.get(com.google.firebase.firestore.Source.SERVER).await() }
                    .getOrElse { ref.get().await() }
                snap.toObject(PublicProfile::class.java)
            }.getOrNull()
            if (byUid != null && byUid.userId.isNotBlank()) return byUid
        }

        // 2. Exact lalaId match across normalized candidates (supports "123456", "ID:123456", "#123456", custom IDs)
        val candidates = linkedSetOf<String>().apply {
            if (digits.isNotEmpty()) add(digits)
            if (stripped.isNotEmpty()) {
                add(stripped)
                add(stripped.uppercase())
            }
            add(clean)
        }
        for (cand in candidates) {
            val byLala = queryServerFirst(
                db.collection("publicProfiles").whereEqualTo("lalaId", cand).limit(1)
            ).firstOrNull()?.toObject(PublicProfile::class.java)
            if (byLala != null) return byLala
        }

        // 3. Lowercase lalaIdLower match
        if (stripped.isNotEmpty()) {
            val byLower = queryServerFirst(
                db.collection("publicProfiles").whereEqualTo("lalaIdLower", stripped).limit(1)
            ).firstOrNull()?.toObject(PublicProfile::class.java)
            if (byLower != null) return byLower
        }

        // 4. Bounded fallback across publicProfiles (server-first)
        if (digits.length >= 3 || stripped.length >= 3) {
            val docs = queryServerFirst(db.collection("publicProfiles").limit(300))
            return docs
                .mapNotNull { it.toObject(PublicProfile::class.java) }
                .firstOrNull { p ->
                    p.lalaId.equals(clean, ignoreCase = true) ||
                        p.lalaId.equals(stripped, ignoreCase = true) ||
                        (digits.isNotEmpty() && p.lalaId.filter { it.isDigit() } == digits)
                }
        }
        return null
    }

    private suspend fun sendInAppNotification(
        targetUid: String,
        category: String,
        title: String,
        body: String
    ) {
        if (targetUid.isBlank()) return
        runCatching {
            val notifId = "ag_${UUID.randomUUID().toString().take(12)}"
            db.collection("users").document(targetUid)
                .collection("notifications").document(notifId)
                .set(
                    mapOf(
                        "userId" to targetUid,
                        "category" to category,
                        "title" to title.take(120),
                        "body" to body.take(1000),
                        "verifiedOfficial" to false,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }
}

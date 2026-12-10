package com.example.data.live

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.LiveRoom
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Firestore repository for Phase 6 Room Owner/Admin/Moderator roles, configurable permissions,
 * persistent timed/lifetime room bans, automatic ban expiry cleanup, and room chat clearing.
 *
 * Always targets the named Firestore database from R.string.firestore_database_id.
 */
class RoomModerationRepository(context: Context) {

    private val appContext = context.applicationContext
    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }
    private val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    private fun requireUid(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in first.")

    private fun rolesCollection(roomId: String) =
        db.collection("liveRooms").document(roomId).collection("roles")

    private fun bansCollection(roomId: String) =
        db.collection("liveRooms").document(roomId).collection("bans")

    /** Real-time stream of all assigned Room Admins and Moderators in a room. */
    fun observeRoomRoles(roomId: String): Flow<List<RoomRoleAssignment>> = callbackFlow {
        if (roomId.isBlank() || auth.currentUser?.uid.isNullOrBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = rolesCollection(roomId)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    Log.w("RoomModerationRepo", "observeRoomRoles failed for $roomId: ${error.message}")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(RoomRoleAssignment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let { if (it.targetUid.isBlank()) it.copy(targetUid = doc.id) else it }
                }?.sortedWith(
                    compareByDescending<RoomRoleAssignment> { it.resolvedRole().rank }
                        .thenBy { it.displayName.lowercase() }
                ) ?: emptyList()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    /** Real-time stream of room bans for Owner & authorized Room Staff. */
    fun observeRoomBans(roomId: String): Flow<List<RoomBanRecord>> = callbackFlow {
        if (roomId.isBlank() || auth.currentUser?.uid.isNullOrBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = bansCollection(roomId)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    // Non-staff viewers do not have list access on bans; safely emit empty list
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val items = snap?.documents?.mapNotNull { doc ->
                    doc.toObject(RoomBanRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.let { if (it.targetUid.isBlank()) it.copy(targetUid = doc.id) else it }
                }?.sortedByDescending { it.bannedAtMillis } ?: emptyList()
                trySend(items)
            }
        awaitClose { reg.remove() }
    }

    /** Real-time stream of the current user's own ban document inside an active room (instant ejection). */
    fun observeMyRoomBan(roomId: String, myUid: String): Flow<RoomBanRecord?> = callbackFlow {
        if (roomId.isBlank() || myUid.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val reg = bansCollection(roomId).document(myUid)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(null)
                    return@addSnapshotListener
                }
                if (snap == null || !snap.exists()) {
                    trySend(null)
                    return@addSnapshotListener
                }
                val rec = snap.toObject(RoomBanRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.let { if (it.targetUid.isBlank()) it.copy(targetUid = snap.id) else it }
                trySend(rec)
            }
        awaitClose { reg.remove() }
    }

    /**
     * Checks backend ban status before entering a room.
     * - Returns the active RoomBanRecord if the user is currently banned (temporary or lifetime).
     * - Automatically cleans up expired temporary bans and returns null so the user can enter.
     */
    suspend fun checkAndCleanActiveBan(roomId: String, targetUid: String): Result<RoomBanRecord?> {
        val path = "liveRooms/$roomId/bans/$targetUid"
        return try {
            if (roomId.isBlank() || targetUid.isBlank()) return Result.success(null)
            val snap = bansCollection(roomId).document(targetUid).get().await()
            if (!snap.exists()) return Result.success(null)
            val record = snap.toObject(RoomBanRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.let { if (it.targetUid.isBlank()) it.copy(targetUid = snap.id) else it }
                ?: return Result.success(null)
            val nowMs = System.currentTimeMillis()
            if (record.isActiveAt(nowMs)) {
                Result.success(record)
            } else {
                // Temporary ban has expired: auto-cleanup backend doc best-effort
                runCatching { bansCollection(roomId).document(targetUid).delete().await() }
                Result.success(null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    /**
     * Owner assigns or updates a Room Admin or Room Moderator with configurable permissions.
     * Also keeps liveRooms/{roomId}.moderatorUids in sync for backward compatibility.
     */
    suspend fun assignOrUpdateRole(
        room: LiveRoom,
        targetUid: String,
        targetName: String,
        targetAvatarUri: String?,
        role: RoomRole,
        permissions: RoomAdminPermissions
    ): Result<RoomRoleAssignment> {
        val cleanTarget = targetUid.trim()
        val path = "liveRooms/${room.id}/roles/$cleanTarget"
        return try {
            val actorUid = requireUid()
            if (cleanTarget.isBlank() || cleanTarget == room.hostUid) {
                return Result.failure(IllegalArgumentException("Cannot assign a staff role to the room owner."))
            }
            if (role != RoomRole.ADMIN && role != RoomRole.MODERATOR) {
                return Result.failure(IllegalArgumentException("Role must be Admin or Moderator."))
            }
            val effectivePerms = if (role == RoomRole.MODERATOR) {
                permissions.copy(
                    canRemoveUsers = false,
                    canManageSeatRequests = false,
                    canManageAnnouncements = false
                )
            } else {
                permissions
            }
            val roleDocRef = rolesCollection(room.id).document(cleanTarget)
            val existingSnap = runCatching { roleDocRef.get().await() }.getOrNull()
            val payload = mutableMapOf<String, Any>(
                "roomId" to room.id,
                "targetUid" to cleanTarget,
                "displayName" to targetName.trim().ifBlank { "Member" }.take(60),
                "role" to role.wireValue,
                "assignedByUid" to actorUid,
                "canMuteUsers" to effectivePerms.canMuteUsers,
                "canModerateChat" to effectivePerms.canModerateChat,
                "canRemoveUsers" to effectivePerms.canRemoveUsers,
                "canManageSeatRequests" to effectivePerms.canManageSeatRequests,
                "canManageAnnouncements" to effectivePerms.canManageAnnouncements,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!targetAvatarUri.isNullOrBlank()) {
                payload["avatarUri"] = targetAvatarUri.take(240_000)
            }
            if (existingSnap == null || !existingSnap.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                roleDocRef.set(payload).await()
            } else {
                roleDocRef.set(payload, SetOptions.merge()).await()
            }

            // Keep liveRooms/{roomId}.moderatorUids in sync for legacy queries & badges
            runCatching {
                db.collection("liveRooms").document(room.id).update(
                    mapOf(
                        "moderatorUids" to FieldValue.arrayUnion(cleanTarget),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(
                RoomRoleAssignment(
                    id = cleanTarget,
                    roomId = room.id,
                    targetUid = cleanTarget,
                    displayName = targetName.trim().ifBlank { "Member" }.take(60),
                    avatarUri = targetAvatarUri,
                    role = role.wireValue,
                    assignedByUid = actorUid,
                    canMuteUsers = effectivePerms.canMuteUsers,
                    canModerateChat = effectivePerms.canModerateChat,
                    canRemoveUsers = effectivePerms.canRemoveUsers,
                    canManageSeatRequests = effectivePerms.canManageSeatRequests,
                    canManageAnnouncements = effectivePerms.canManageAnnouncements
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /** Owner removes a Room Admin or Moderator, reverting them to Regular User. */
    suspend fun removeRole(room: LiveRoom, targetUid: String): Result<Unit> {
        val cleanTarget = targetUid.trim()
        val path = "liveRooms/${room.id}/roles/$cleanTarget"
        return try {
            requireUid()
            if (cleanTarget.isBlank() || cleanTarget == room.hostUid) {
                return Result.failure(IllegalArgumentException("Cannot remove the room owner."))
            }
            rolesCollection(room.id).document(cleanTarget).delete().await()
            runCatching {
                db.collection("liveRooms").document(room.id).update(
                    mapOf(
                        "moderatorUids" to FieldValue.arrayRemove(cleanTarget),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Bans a user from the room for 1m, 1h, 1d, 7d, or Lifetime.
     * - Enforces role hierarchy and Owner-only Lifetime bans locally and on the backend via firestore.rules.
     * - Automatically removes the banned user from any occupied audio/video seat and releases their seat lock.
     */
    suspend fun banUserInRoom(
        room: LiveRoom,
        actorName: String,
        actorRole: RoomRole,
        actorPermissions: RoomAdminPermissions,
        targetUid: String,
        targetName: String,
        targetRole: RoomRole,
        duration: RoomBanDuration,
        reason: String = "",
        isPlatformCeo: Boolean = false
    ): Result<RoomBanRecord> {
        val cleanTarget = targetUid.trim()
        val path = "liveRooms/${room.id}/bans/$cleanTarget"
        return try {
            val actorUid = requireUid()
            if (cleanTarget.isBlank() || cleanTarget == room.hostUid) {
                return Result.failure(IllegalArgumentException("Cannot ban the room owner."))
            }
            val requiredAction = if (duration.lifetime) {
                RoomPermissionAction.LIFETIME_BAN_USER
            } else {
                RoomPermissionAction.TEMP_BAN_USER
            }
            if (!RoomPermissionEngine.canPerform(requiredAction, actorRole, actorPermissions, targetRole, isPlatformCeo)) {
                return Result.failure(
                    SecurityException(
                        if (duration.lifetime) "Only the Room Owner can issue a Lifetime ban."
                        else "You do not have permission to ban this user."
                    )
                )
            }

            val nowMs = System.currentTimeMillis()
            val expiresAtMs = RoomPermissionEngine.computeBanExpiryMillis(duration, nowMs)
            val cleanReason = reason.trim().take(160)
            val cleanTargetName = targetName.trim().ifBlank { "User" }.take(60)
            val cleanActorName = actorName.trim().ifBlank { actorRole.label }.take(60)

            val payload = mapOf(
                "roomId" to room.id,
                "targetUid" to cleanTarget,
                "targetName" to cleanTargetName,
                "bannedByUid" to actorUid,
                "bannedByName" to cleanActorName,
                "bannedByRole" to actorRole.wireValue,
                "durationKey" to duration.key,
                "lifetime" to duration.lifetime,
                "reason" to cleanReason,
                "bannedAtMillis" to nowMs,
                "expiresAtMillis" to expiresAtMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            bansCollection(room.id).document(cleanTarget).set(payload).await()

            // Remove banned user from any seat & clear global seat lock
            val roomRef = db.collection("liveRooms").document(room.id)
            runCatching {
                val seatsSnap = roomRef.collection("seats")
                    .whereEqualTo("occupantUid", cleanTarget)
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
            runCatching { db.collection("activeSeatLocks").document(cleanTarget).delete().await() }

            // Broadcast moderation notice in room chat
            runCatching {
                val durText = if (duration.lifetime) "permanently (Lifetime)" else "for ${duration.label}"
                roomRef.collection("messages").add(
                    mapOf(
                        "roomId" to room.id,
                        "senderUid" to actorUid,
                        "senderName" to "Room Moderation",
                        "type" to "system",
                        "text" to "$cleanTargetName was banned $durText by $cleanActorName.",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(
                RoomBanRecord(
                    id = cleanTarget,
                    roomId = room.id,
                    targetUid = cleanTarget,
                    targetName = cleanTargetName,
                    bannedByUid = actorUid,
                    bannedByName = cleanActorName,
                    bannedByRole = actorRole.wireValue,
                    durationKey = duration.key,
                    lifetime = duration.lifetime,
                    reason = cleanReason,
                    bannedAtMillis = nowMs,
                    expiresAtMillis = expiresAtMs
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Lifts an active or expired ban.
     * Lifetime bans can ONLY be removed by an authorized Room Owner (or platform CEO), enforced both here and in firestore.rules.
     */
    suspend fun unbanUserInRoom(
        room: LiveRoom,
        actorRole: RoomRole,
        actorPermissions: RoomAdminPermissions,
        ban: RoomBanRecord,
        isPlatformCeo: Boolean = false
    ): Result<Unit> {
        val cleanTarget = ban.targetUid.ifBlank { ban.id }.trim()
        val path = "liveRooms/${room.id}/bans/$cleanTarget"
        return try {
            requireUid()
            val action = if (ban.isPermanent()) {
                RoomPermissionAction.UNBAN_LIFETIME_USER
            } else {
                RoomPermissionAction.UNBAN_TEMP_USER
            }
            if (!RoomPermissionEngine.canPerform(action, actorRole, actorPermissions, null, isPlatformCeo)) {
                return Result.failure(
                    SecurityException(
                        if (ban.isPermanent()) "Only the Room Owner can remove a Lifetime ban."
                        else "You do not have permission to unban users."
                    )
                )
            }
            bansCollection(room.id).document(cleanTarget).delete().await()
            // Also remove from legacy kickedUids if present
            runCatching {
                db.collection("liveRooms").document(room.id).update(
                    mapOf(
                        "kickedUids" to FieldValue.arrayRemove(cleanTarget),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Persistently clears room chat for all connected viewers and new joiners by updating
     * liveRooms/{roomId}.chatClearedAtMillis and deleting prior chat messages.
     */
    suspend fun clearRoomChat(
        room: LiveRoom,
        actorName: String,
        actorRole: RoomRole,
        actorPermissions: RoomAdminPermissions,
        isPlatformCeo: Boolean = false
    ): Result<Long> {
        val path = "liveRooms/${room.id}"
        return try {
            val actorUid = requireUid()
            if (!RoomPermissionEngine.canPerform(RoomPermissionAction.CLEAR_ROOM_CHAT, actorRole, actorPermissions, null, isPlatformCeo)) {
                return Result.failure(SecurityException("You do not have permission to clear room chat."))
            }
            val clearedAt = System.currentTimeMillis()
            val roomRef = db.collection("liveRooms").document(room.id)
            roomRef.update(
                mapOf(
                    "chatClearedAtMillis" to clearedAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Best-effort delete recent messages in Firestore so cleared messages are also pruned from storage
            runCatching {
                val recentSnap = roomRef.collection("messages").limit(80).get().await()
                recentSnap.documents.forEach { doc ->
                    runCatching { doc.reference.delete().await() }
                }
            }
            runCatching {
                roomRef.collection("messages").add(
                    mapOf(
                        "roomId" to room.id,
                        "senderUid" to actorUid,
                        "senderName" to "Room Moderation",
                        "type" to "system",
                        "text" to "Room chat was cleared by ${actorName.trim().ifBlank { actorRole.label }}.",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(clearedAt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}

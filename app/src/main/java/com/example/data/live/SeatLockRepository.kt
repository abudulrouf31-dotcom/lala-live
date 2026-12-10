package com.example.data.live

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.LiveRoom
import com.example.data.LiveRoomSeat
import com.example.data.PublicProfile
import com.example.data.UserProfile
import com.example.data.WalletEconomyCalculator
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Firestore-backed atomic seat exclusivity (`ONE USER = ONE ACTIVE SEAT`) repository.
 *
 * Every seat join, switch, leave, kick, and room close executes atomically against:
 * - `activeSeatLocks/{uid}` (single global seat lock per user across all rooms & devices)
 * - `liveRooms/{roomId}/seats/{seatId}` (seat occupancy, host mute, lease expiry, heartbeat)
 * - `liveRooms/{roomId}/seatInvitations/{inviteId}` (host-to-audience seat invitations)
 */
class SeatLockRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    /** Stable session identifier for this app process to prevent dual-device duplicate seats. */
    val deviceSessionId: String = "sess_${UUID.randomUUID().toString().replace("-", "").take(12)}"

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

    /**
     * Atomically acquires [seatId] in [room] for [targetUid] (defaults to current signed-in user).
     * If the user already occupies another seat in the same OR any other room, that old seat is
     * cleared inside the EXACT SAME Firestore transaction (`ONE USER = ONE ACTIVE SEAT`).
     */
    suspend fun acquireOrSwitchSeatAtomic(
        room: LiveRoom,
        seatId: String,
        seatNumber: Int,
        occupantUid: String,
        occupantName: String,
        occupantAvatarUri: String?,
        occupantLevel: Int,
        occupantVipTier: Int,
        videoEnabled: Boolean = false,
        sameRoomPreviousSeatId: String? = null
    ): Result<SeatOpResult> {
        val path = "liveRooms/${room.id}/seats/$seatId"
        return safeCall(OperationType.UPDATE, path) {
            val now = System.currentTimeMillis()
            val leaseExpires = now + DEFAULT_SEAT_LEASE_SECONDS * 1000L
            val lockRef = db.collection("activeSeatLocks").document(occupantUid)
            val targetSeatRef = db.collection("liveRooms").document(room.id)
                .collection("seats").document(seatId)

            db.runTransaction { tx ->
                val lockSnap = tx.get(lockRef)
                val targetSnap = tx.get(targetSeatRef)

                val existingOldRoomId = lockSnap.getString("roomId")
                val existingOldSeatId = lockSnap.getString("seatId")
                val hasDifferentOldSeat = lockSnap.exists() &&
                    !existingOldRoomId.isNullOrBlank() &&
                    !existingOldSeatId.isNullOrBlank() &&
                    (existingOldRoomId != room.id || existingOldSeatId != seatId)

                val oldSeatRef = if (hasDifferentOldSeat) {
                    db.collection("liveRooms").document(existingOldRoomId!!)
                        .collection("seats").document(existingOldSeatId!!)
                } else null
                val oldSeatSnap = oldSeatRef?.let { tx.get(it) }

                // Extra duplicate-seat guard inside the same room if lock was missing or stale
                val duplicateSameRoomSeatRef = if (
                    !sameRoomPreviousSeatId.isNullOrBlank() &&
                    sameRoomPreviousSeatId != seatId &&
                    !(hasDifferentOldSeat && existingOldRoomId == room.id && existingOldSeatId == sameRoomPreviousSeatId)
                ) {
                    db.collection("liveRooms").document(room.id)
                        .collection("seats").document(sameRoomPreviousSeatId)
                } else null
                val duplicateSameRoomSeatSnap = duplicateSameRoomSeatRef?.let { tx.get(it) }

                val locked = targetSnap.getBoolean("locked") ?: false
                if (locked && room.hostUid != occupantUid) {
                    return@runTransaction SeatOpResult.Rejected("Seat #$seatNumber is locked by the host.")
                }

                val currentOccupant = targetSnap.getString("occupantUid")
                val currentLease = targetSnap.getLong("leaseExpiresAtMillis") ?: 0L
                val isOccupiedByOther = !currentOccupant.isNullOrBlank() &&
                    currentOccupant != occupantUid &&
                    (currentLease == 0L || now <= currentLease)

                if (isOccupiedByOther) {
                    val otherName = targetSnap.getString("occupantName") ?: "another user"
                    return@runTransaction SeatOpResult.Rejected("Seat #$seatNumber is already occupied by $otherName.")
                }

                // Clear stale occupant's lock if their lease expired
                if (!currentOccupant.isNullOrBlank() && currentOccupant != occupantUid && currentLease in 1 until now) {
                    val staleLockRef = db.collection("activeSeatLocks").document(currentOccupant)
                    val staleSnap = tx.get(staleLockRef)
                    if (staleSnap.exists() &&
                        staleSnap.getString("roomId") == room.id &&
                        staleSnap.getString("seatId") == seatId
                    ) {
                        tx.delete(staleLockRef)
                    }
                }

                // Atomically release user's previous seat in same or different room
                if (oldSeatRef != null && oldSeatSnap != null && oldSeatSnap.exists() &&
                    oldSeatSnap.getString("occupantUid") == occupantUid
                ) {
                    tx.update(
                        oldSeatRef,
                        mapOf(
                            "occupantUid" to FieldValue.delete(),
                            "occupantName" to FieldValue.delete(),
                            "occupantSessionId" to FieldValue.delete(),
                            "avatarUri" to FieldValue.delete(),
                            "occupantLevel" to 1,
                            "occupantVipTier" to 0,
                            "videoEnabled" to false,
                            "muted" to false,
                            "hostMuted" to false,
                            "leaseExpiresAtMillis" to 0L,
                            "lastHeartbeatMillis" to 0L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // Atomically clear any fallback duplicate seat in the same room
                if (duplicateSameRoomSeatRef != null && duplicateSameRoomSeatSnap != null &&
                    duplicateSameRoomSeatSnap.exists() &&
                    duplicateSameRoomSeatSnap.getString("occupantUid") == occupantUid
                ) {
                    tx.update(
                        duplicateSameRoomSeatRef,
                        mapOf(
                            "occupantUid" to FieldValue.delete(),
                            "occupantName" to FieldValue.delete(),
                            "occupantSessionId" to FieldValue.delete(),
                            "avatarUri" to FieldValue.delete(),
                            "occupantLevel" to 1,
                            "occupantVipTier" to 0,
                            "videoEnabled" to false,
                            "muted" to false,
                            "hostMuted" to false,
                            "leaseExpiresAtMillis" to 0L,
                            "lastHeartbeatMillis" to 0L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // Occupy target seat (create atomically if seat doc does not yet exist, e.g. Video Live guest call)
                val cleanAvatar = WalletEconomyCalculator.sanitizeMediaUri(occupantAvatarUri)
                if (!targetSnap.exists()) {
                    val createSeatData = mutableMapOf<String, Any>(
                        "roomId" to room.id,
                        "hostUid" to room.hostUid,
                        "seatNumber" to seatNumber.coerceIn(1, 25),
                        "occupantUid" to occupantUid,
                        "occupantName" to occupantName.ifBlank { "Creator" }.take(60),
                        "occupantLevel" to occupantLevel.coerceIn(0, 300),
                        "occupantVipTier" to occupantVipTier.coerceIn(0, 10),
                        "occupantSessionId" to deviceSessionId,
                        "giftTotal" to 0,
                        "videoEnabled" to videoEnabled,
                        "muted" to false,
                        "hostMuted" to false,
                        "locked" to false,
                        "leaseExpiresAtMillis" to leaseExpires,
                        "lastHeartbeatMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (cleanAvatar != null) {
                        createSeatData["avatarUri"] = cleanAvatar
                    }
                    tx.set(targetSeatRef, createSeatData)
                } else {
                    val targetUpdates = mutableMapOf<String, Any>(
                        "occupantUid" to occupantUid,
                        "occupantName" to occupantName.ifBlank { "Creator" }.take(60),
                        "occupantLevel" to occupantLevel.coerceIn(0, 300),
                        "occupantVipTier" to occupantVipTier.coerceIn(0, 10),
                        "occupantSessionId" to deviceSessionId,
                        "videoEnabled" to videoEnabled,
                        "muted" to false,
                        "hostMuted" to false,
                        "leaseExpiresAtMillis" to leaseExpires,
                        "lastHeartbeatMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (cleanAvatar != null) {
                        targetUpdates["avatarUri"] = cleanAvatar
                    } else {
                        targetUpdates["avatarUri"] = FieldValue.delete()
                    }
                    tx.update(targetSeatRef, targetUpdates)
                }

                // Write global single-seat lock
                tx.set(
                    lockRef,
                    mapOf(
                        "userId" to occupantUid,
                        "userName" to occupantName.ifBlank { "Creator" }.take(60),
                        "roomId" to room.id,
                        "roomTitle" to room.title.take(100),
                        "seatId" to seatId,
                        "seatNumber" to seatNumber,
                        "sessionId" to deviceSessionId,
                        "backgrounded" to false,
                        "leaseExpiresAtMillis" to leaseExpires,
                        "lastHeartbeatMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                SeatOpResult.Acquired(
                    roomId = room.id,
                    seatId = seatId,
                    seatNumber = seatNumber,
                    releasedPreviousRoomId = if (hasDifferentOldSeat) existingOldRoomId else null,
                    releasedPreviousSeatId = if (hasDifferentOldSeat) existingOldSeatId else null
                )
            }.await()
        }
    }

    /** Convenience overload for the currently signed-in user. */
    suspend fun acquireOrSwitchMySeat(
        room: LiveRoom,
        seat: LiveRoomSeat,
        profile: UserProfile,
        videoEnabled: Boolean = false,
        sameRoomPreviousSeatId: String? = null
    ): Result<SeatOpResult> {
        val uid = requireUid()
        return acquireOrSwitchSeatAtomic(
            room = room,
            seatId = seat.id.ifBlank { "seat_${seat.seatNumber}" },
            seatNumber = seat.seatNumber,
            occupantUid = uid,
            occupantName = profile.displayName,
            occupantAvatarUri = profile.avatarUri,
            occupantLevel = profile.userLevel,
            occupantVipTier = profile.vipTier,
            videoEnabled = videoEnabled,
            sameRoomPreviousSeatId = sameRoomPreviousSeatId
        )
    }

    /** Atomically releases a seat and deletes the occupant's global seat lock if pointing here. */
    suspend fun releaseSeatAtomic(roomId: String, seatId: String): Result<SeatOpResult> {
        val path = "liveRooms/$roomId/seats/$seatId"
        return safeCall(OperationType.UPDATE, path) {
            val seatRef = db.collection("liveRooms").document(roomId)
                .collection("seats").document(seatId)

            db.runTransaction { tx ->
                val seatSnap = tx.get(seatRef)
                if (!seatSnap.exists()) {
                    return@runTransaction SeatOpResult.Released(roomId, seatId)
                }
                val occUid = seatSnap.getString("occupantUid")
                val lockRef = if (!occUid.isNullOrBlank()) {
                    db.collection("activeSeatLocks").document(occUid)
                } else null
                val lockSnap = lockRef?.let { tx.get(it) }

                tx.update(
                    seatRef,
                    mapOf(
                        "occupantUid" to FieldValue.delete(),
                        "occupantName" to FieldValue.delete(),
                        "occupantSessionId" to FieldValue.delete(),
                        "avatarUri" to FieldValue.delete(),
                        "occupantLevel" to 1,
                        "occupantVipTier" to 0,
                        "videoEnabled" to false,
                        "muted" to false,
                        "hostMuted" to false,
                        "leaseExpiresAtMillis" to 0L,
                        "lastHeartbeatMillis" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (lockRef != null && lockSnap != null && lockSnap.exists() &&
                    lockSnap.getString("roomId") == roomId &&
                    lockSnap.getString("seatId") == seatId
                ) {
                    tx.delete(lockRef)
                }
                SeatOpResult.Released(roomId, seatId)
            }.await()
        }
    }

    /** Refreshes the user's active seat lease (called every 15s, including while minimized). */
    suspend fun sendSeatHeartbeat(
        roomId: String,
        seatId: String,
        backgrounded: Boolean
    ): Result<Boolean> {
        val myUid = auth.currentUser?.uid ?: return Result.success(false)
        val path = "activeSeatLocks/$myUid"
        return safeCall(OperationType.UPDATE, path) {
            val now = System.currentTimeMillis()
            val newExpiry = now + DEFAULT_SEAT_LEASE_SECONDS * 1000L
            val lockRef = db.collection("activeSeatLocks").document(myUid)
            val seatRef = db.collection("liveRooms").document(roomId).collection("seats").document(seatId)

            db.runTransaction { tx ->
                val lockSnap = tx.get(lockRef)
                val seatSnap = tx.get(seatRef)
                if (!lockSnap.exists() || !seatSnap.exists()) return@runTransaction false
                if (seatSnap.getString("occupantUid") != myUid) return@runTransaction false
                val seatSession = seatSnap.getString("occupantSessionId")
                if (!seatSession.isNullOrBlank() && seatSession != deviceSessionId) return@runTransaction false

                tx.update(
                    seatRef,
                    mapOf(
                        "leaseExpiresAtMillis" to newExpiry,
                        "lastHeartbeatMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    lockRef,
                    mapOf(
                        "backgrounded" to backgrounded,
                        "leaseExpiresAtMillis" to newExpiry,
                        "lastHeartbeatMillis" to now,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                true
            }.await()
        }
    }

    suspend fun toggleSeatMute(
        roomId: String,
        seatId: String,
        muted: Boolean,
        hostMuted: Boolean? = null
    ): Result<Unit> {
        val path = "liveRooms/$roomId/seats/$seatId"
        return safeCall(OperationType.UPDATE, path) {
            val updates = mutableMapOf<String, Any>(
                "muted" to muted,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (hostMuted != null) updates["hostMuted"] = hostMuted
            db.collection("liveRooms").document(roomId)
                .collection("seats").document(seatId)
                .update(updates).await()
        }
    }

    suspend fun toggleSeatLock(roomId: String, seatId: String, locked: Boolean): Result<Unit> {
        val path = "liveRooms/$roomId/seats/$seatId"
        return safeCall(OperationType.UPDATE, path) {
            db.collection("liveRooms").document(roomId)
                .collection("seats").document(seatId)
                .update(
                    mapOf(
                        "locked" to locked,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        }
    }

    /** Releases every occupied seat & activeSeatLock belonging to [roomId] when the room closes. */
    suspend fun cleanupAllRoomSeatsOnClose(roomId: String): Result<Int> {
        val path = "liveRooms/$roomId/seats"
        return safeCall(OperationType.UPDATE, path) {
            val seatsSnap = db.collection("liveRooms").document(roomId)
                .collection("seats")
                .get()
                .await()
            var releasedCount = 0
            for (doc in seatsSnap.documents) {
                val occUid = doc.getString("occupantUid")
                if (!occUid.isNullOrBlank()) {
                    runCatching { releaseSeatAtomic(roomId, doc.id) }
                    releasedCount++
                }
            }
            releasedCount
        }
    }

    // --- SEAT INVITATIONS ---

    suspend fun sendSeatInvitation(
        room: LiveRoom,
        hostName: String,
        target: PublicProfile,
        seat: LiveRoomSeat
    ): Result<Unit> {
        val myUid = requireUid()
        val inviteId = "inv_${target.userId.take(10)}_${seat.seatNumber}_${System.currentTimeMillis().toString().takeLast(6)}"
        val path = "liveRooms/${room.id}/seatInvitations/$inviteId"
        return safeCall(OperationType.CREATE, path) {
            db.collection("liveRooms").document(room.id)
                .collection("seatInvitations").document(inviteId)
                .set(
                    mapOf(
                        "roomId" to room.id,
                        "roomTitle" to room.title.take(100),
                        "hostUid" to myUid,
                        "hostName" to hostName.take(60),
                        "targetUid" to target.userId,
                        "targetName" to target.displayName.take(60),
                        "seatId" to seat.id.ifBlank { "seat_${seat.seatNumber}" },
                        "seatNumber" to seat.seatNumber,
                        "status" to "pending",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            if (target.userId.isNotBlank() && target.userId != myUid) {
                runCatching {
                    db.collection("users").document(target.userId)
                        .collection("notifications").document("sinv_${inviteId.take(48)}")
                        .set(
                            mapOf(
                                "userId" to target.userId,
                                "category" to "audio_room_invite",
                                "title" to "Audio Room Invitation",
                                "body" to "$hostName invited you to Seat #${seat.seatNumber} in \"${room.title.take(60)}\".",
                                "verifiedOfficial" to false,
                                "read" to false,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                }
            }
        }
    }

    suspend fun respondSeatInvitation(
        invitation: SeatInvitation,
        accept: Boolean,
        room: LiveRoom?,
        profile: UserProfile?,
        sameRoomPreviousSeatId: String? = null
    ): Result<SeatOpResult?> {
        val path = "liveRooms/${invitation.roomId}/seatInvitations/${invitation.id}"
        return safeCall(OperationType.UPDATE, path) {
            db.collection("liveRooms").document(invitation.roomId)
                .collection("seatInvitations").document(invitation.id)
                .update(
                    mapOf(
                        "status" to if (accept) "accepted" else "declined",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            if (accept && room != null && profile != null) {
                acquireOrSwitchSeatAtomic(
                    room = room,
                    seatId = invitation.seatId.ifBlank { "seat_${invitation.seatNumber}" },
                    seatNumber = invitation.seatNumber,
                    occupantUid = profile.userId.ifBlank { requireUid() },
                    occupantName = profile.displayName,
                    occupantAvatarUri = profile.avatarUri,
                    occupantLevel = profile.userLevel,
                    occupantVipTier = profile.vipTier,
                    videoEnabled = room.videoParty || room.roomType.equals("video", ignoreCase = true),
                    sameRoomPreviousSeatId = sameRoomPreviousSeatId
                ).getOrThrow()
            } else {
                null
            }
        }
    }

    fun observeRoomSeatInvitations(roomId: String): Flow<List<SeatInvitation>> = callbackFlow {
        val reg = db.collection("liveRooms").document(roomId)
            .collection("seatInvitations")
            .whereEqualTo("status", "pending")
            .limit(30L)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(SeatInvitation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeMyActiveSeatLock(uid: String): Flow<ActiveSeatLock?> = callbackFlow {
        val reg = db.collection("activeSeatLocks").document(uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(null)
                    return@addSnapshotListener
                }
                trySend(
                    if (snap != null && snap.exists()) {
                        snap.toObject(ActiveSeatLock::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                )
            }
        awaitClose { reg.remove() }
    }

    /** Real-time global monitor for CEO Super Admin Seat & Room Control Center. */
    fun observeAllActiveSeatLocks(limit: Long = 100L): Flow<List<ActiveSeatLock>> = callbackFlow {
        val reg = db.collection("activeSeatLocks")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(limit.coerceIn(10L, 200L))
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    handleFirestoreError(err, OperationType.LIST, "activeSeatLocks")
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull {
                    it.toObject(ActiveSeatLock::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }
}

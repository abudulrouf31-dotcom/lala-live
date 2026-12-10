package com.example.data.live

import androidx.annotation.Keep
import com.example.data.LiveRoom
import com.example.data.LiveRoomSeat
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * LALA LIVE — Atomic Seat Exclusivity (`ONE USER = ONE ACTIVE SEAT`) & Live Session Lifecycle Engine.
 *
 * Pure JVM logic — 100% unit-testable for concurrency, seat switching, minimize/restore,
 * lease expiration, reconnection grace period, host kick, and duplicate live room prevention.
 */

const val DEFAULT_SEAT_LEASE_SECONDS = 45L
const val SEAT_HEARTBEAT_INTERVAL_SECONDS = 15L

enum class NetworkQualityLevel(val label: String, val badgeHex: Long) {
    EXCELLENT("HD • Excellent", 0xFF10B981),
    GOOD("Good", 0xFF34D399),
    FAIR("Fair", 0xFFF59E0B),
    RECONNECTING("Reconnecting...", 0xFFEF4444)
}

@Keep
@IgnoreExtraProperties
data class ActiveSeatLock(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val roomId: String = "",
    val roomTitle: String = "",
    val seatId: String = "",
    val seatNumber: Int = 1,
    val sessionId: String = "",
    val backgrounded: Boolean = false,
    val leaseExpiresAtMillis: Long = 0L,
    val lastHeartbeatMillis: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SeatInvitation(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val roomTitle: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val targetUid: String = "",
    val targetName: String = "",
    val seatId: String = "",
    val seatNumber: Int = 2,
    val status: String = "pending", // pending, accepted, declined, expired
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Represents an actively running Live or Audio Party session minimized into the floating
 * in-app mini player (or Android PiP) without ending the stream or dropping the seat.
 */
data class MinimizedLiveSession(
    val room: LiveRoom,
    val isHost: Boolean,
    val cameraEnabled: Boolean,
    val micMuted: Boolean,
    val useFrontCamera: Boolean,
    val startedAtMillis: Long,
    val baseElapsedSeconds: Int,
    val occupiedSeatId: String? = null,
    val occupiedSeatNumber: Int? = null
) {
    fun currentElapsedSeconds(nowMillis: Long = System.currentTimeMillis()): Int {
        val delta = ((nowMillis - startedAtMillis) / 1000L).toInt().coerceAtLeast(0)
        return baseElapsedSeconds + delta
    }
}

/**
 * Pure JVM seat slot model used by [SeatExclusivityCoordinator] to verify all atomic seat
 * invariants before and alongside Firestore transactions.
 */
data class SeatSlotState(
    val roomId: String,
    val seatId: String,
    val seatNumber: Int,
    val hostUid: String,
    val occupantUid: String? = null,
    val occupantName: String? = null,
    val occupantSessionId: String? = null,
    val locked: Boolean = false,
    val muted: Boolean = false,
    val hostMuted: Boolean = false,
    val leaseExpiresAtMillis: Long = 0L,
    val lastHeartbeatMillis: Long = 0L
) {
    fun isEffectivelyOccupied(nowMillis: Long): Boolean {
        if (occupantUid.isNullOrBlank()) return false
        // If lease is tracked (>0), expired leases are treated as stale/reclaimable
        return leaseExpiresAtMillis == 0L || nowMillis <= leaseExpiresAtMillis
    }
}

sealed class SeatOpResult {
    data class Acquired(
        val roomId: String,
        val seatId: String,
        val seatNumber: Int,
        val releasedPreviousRoomId: String? = null,
        val releasedPreviousSeatId: String? = null
    ) : SeatOpResult()

    data class Released(val roomId: String, val seatId: String) : SeatOpResult()
    data class Rejected(val reason: String) : SeatOpResult()
}

sealed class HostStartResolution {
    data class ResumeExistingLive(val room: LiveRoom) : HostStartResolution()
    data object CreateNewLive : HostStartResolution()
}

/**
 * Pure JVM thread-safe coordinator implementing the EXACT same atomic transaction rules
 * as [SeatLockRepository] in Firestore:
 * - Strictly ONE active seat per UID across all rooms and devices.
 * - Automatic release of prior seat inside the same atomic unit when switching seats/rooms.
 * - Occupied / locked conflict rejection.
 * - Heartbeat lease extension (including while minimized / backgrounded).
 * - Stale lease expiration & automatic reclaim.
 * - Host kick & room closure cleanup.
 */
class SeatExclusivityCoordinator(
    private val leaseDurationMillis: Long = DEFAULT_SEAT_LEASE_SECONDS * 1000L
) {
    private val lockMonitor = Any()
    private val seatsByKey = mutableMapOf<String, SeatSlotState>() // "$roomId/$seatId"
    private val activeLocksByUid = mutableMapOf<String, ActiveSeatLock>()

    private fun key(roomId: String, seatId: String) = "$roomId/$seatId"

    fun registerRoomSeats(roomId: String, hostUid: String, seatCount: Int) = synchronized(lockMonitor) {
        for (i in 1..seatCount) {
            val sid = "seat_$i"
            seatsByKey[key(roomId, sid)] = SeatSlotState(
                roomId = roomId,
                seatId = sid,
                seatNumber = i,
                hostUid = hostUid
            )
        }
    }

    fun getSeat(roomId: String, seatId: String): SeatSlotState? = synchronized(lockMonitor) {
        seatsByKey[key(roomId, seatId)]
    }

    fun getActiveLock(uid: String): ActiveSeatLock? = synchronized(lockMonitor) {
        activeLocksByUid[uid]
    }

    fun activeSeatCountForUser(uid: String, nowMillis: Long): Int = synchronized(lockMonitor) {
        seatsByKey.values.count { it.occupantUid == uid && it.isEffectivelyOccupied(nowMillis) }
    }

    fun setSeatLocked(roomId: String, seatId: String, locked: Boolean) = synchronized(lockMonitor) {
        val k = key(roomId, seatId)
        seatsByKey[k]?.let { seatsByKey[k] = it.copy(locked = locked) }
    }

    /**
     * Atomically acquires [targetSeatId] in [targetRoomId] for [uid] ([sessionId]).
     * Automatically releases any prior seat held by [uid] in the same or any other room.
     */
    fun acquireOrSwitchSeat(
        uid: String,
        userName: String,
        sessionId: String,
        targetRoomId: String,
        targetSeatId: String,
        nowMillis: Long
    ): SeatOpResult = synchronized(lockMonitor) {
        val targetKey = key(targetRoomId, targetSeatId)
        val target = seatsByKey[targetKey]
            ?: return SeatOpResult.Rejected("Target seat does not exist.")

        if (target.locked && target.hostUid != uid) {
            return SeatOpResult.Rejected("Seat #${target.seatNumber} is locked by the host.")
        }

        // Check if occupied by another active (non-expired) user
        if (!target.occupantUid.isNullOrBlank() &&
            target.occupantUid != uid &&
            target.isEffectivelyOccupied(nowMillis)
        ) {
            return SeatOpResult.Rejected("Seat #${target.seatNumber} is already occupied by ${target.occupantName ?: "another user"}.")
        }

        // If occupied by someone whose lease expired, clean up their stale lock
        if (!target.occupantUid.isNullOrBlank() && target.occupantUid != uid && !target.isEffectivelyOccupied(nowMillis)) {
            val staleUid = target.occupantUid
            val staleLock = activeLocksByUid[staleUid]
            if (staleLock != null && staleLock.roomId == targetRoomId && staleLock.seatId == targetSeatId) {
                activeLocksByUid.remove(staleUid)
            }
        }

        // Check existing global lock for THIS user (single-seat & multi-device protection)
        val existingLock = activeLocksByUid[uid]
        var prevRoomId: String? = null
        var prevSeatId: String? = null
        if (existingLock != null && (existingLock.roomId != targetRoomId || existingLock.seatId != targetSeatId)) {
            val oldKey = key(existingLock.roomId, existingLock.seatId)
            val oldSeat = seatsByKey[oldKey]
            if (oldSeat != null && oldSeat.occupantUid == uid) {
                seatsByKey[oldKey] = oldSeat.copy(
                    occupantUid = null,
                    occupantName = null,
                    occupantSessionId = null,
                    muted = false,
                    hostMuted = false,
                    leaseExpiresAtMillis = 0L,
                    lastHeartbeatMillis = 0L
                )
            }
            prevRoomId = existingLock.roomId
            prevSeatId = existingLock.seatId
        }

        val leaseExpires = nowMillis + leaseDurationMillis
        seatsByKey[targetKey] = target.copy(
            occupantUid = uid,
            occupantName = userName,
            occupantSessionId = sessionId,
            muted = false,
            hostMuted = false,
            leaseExpiresAtMillis = leaseExpires,
            lastHeartbeatMillis = nowMillis
        )
        activeLocksByUid[uid] = ActiveSeatLock(
            id = uid,
            userId = uid,
            userName = userName,
            roomId = targetRoomId,
            seatId = targetSeatId,
            seatNumber = target.seatNumber,
            sessionId = sessionId,
            backgrounded = false,
            leaseExpiresAtMillis = leaseExpires,
            lastHeartbeatMillis = nowMillis
        )
        return SeatOpResult.Acquired(
            roomId = targetRoomId,
            seatId = targetSeatId,
            seatNumber = target.seatNumber,
            releasedPreviousRoomId = prevRoomId,
            releasedPreviousSeatId = prevSeatId
        )
    }

    /** Refreshes heartbeat lease (works both foreground and minimized/backgrounded). */
    fun heartbeat(
        uid: String,
        sessionId: String,
        backgrounded: Boolean,
        nowMillis: Long
    ): Boolean = synchronized(lockMonitor) {
        val lock = activeLocksByUid[uid] ?: return false
        if (lock.sessionId != sessionId) return false
        val seatKey = key(lock.roomId, lock.seatId)
        val seat = seatsByKey[seatKey] ?: return false
        if (seat.occupantUid != uid || seat.occupantSessionId != sessionId) return false
        val newExpiry = nowMillis + leaseDurationMillis
        seatsByKey[seatKey] = seat.copy(
            leaseExpiresAtMillis = newExpiry,
            lastHeartbeatMillis = nowMillis
        )
        activeLocksByUid[uid] = lock.copy(
            backgrounded = backgrounded,
            leaseExpiresAtMillis = newExpiry,
            lastHeartbeatMillis = nowMillis
        )
        return true
    }

    /** Atomically releases a user's seat (by user, host kick, or admin force-release). */
    fun releaseSeat(
        roomId: String,
        seatId: String,
        actorUid: String,
        isAdminOrCeo: Boolean = false
    ): SeatOpResult = synchronized(lockMonitor) {
        val k = key(roomId, seatId)
        val seat = seatsByKey[k] ?: return SeatOpResult.Rejected("Seat not found.")
        val occupant = seat.occupantUid ?: return SeatOpResult.Released(roomId, seatId)
        val allowed = occupant == actorUid || seat.hostUid == actorUid || isAdminOrCeo
        if (!allowed) {
            return SeatOpResult.Rejected("Not authorized to remove another user from this seat.")
        }
        seatsByKey[k] = seat.copy(
            occupantUid = null,
            occupantName = null,
            occupantSessionId = null,
            muted = false,
            hostMuted = false,
            leaseExpiresAtMillis = 0L,
            lastHeartbeatMillis = 0L
        )
        val lock = activeLocksByUid[occupant]
        if (lock != null && lock.roomId == roomId && lock.seatId == seatId) {
            activeLocksByUid.remove(occupant)
        }
        return SeatOpResult.Released(roomId, seatId)
    }

    /** Releases all seats & active locks belonging to a room when the room ends or is suspended. */
    fun cleanupRoomOnClose(roomId: String): Int = synchronized(lockMonitor) {
        var cleared = 0
        seatsByKey.keys.filter { it.startsWith("$roomId/") }.forEach { k ->
            val seat = seatsByKey[k] ?: return@forEach
            val occ = seat.occupantUid
            if (!occ.isNullOrBlank()) {
                cleared++
                val lock = activeLocksByUid[occ]
                if (lock != null && lock.roomId == roomId) {
                    activeLocksByUid.remove(occ)
                }
                seatsByKey[k] = seat.copy(
                    occupantUid = null,
                    occupantName = null,
                    occupantSessionId = null,
                    muted = false,
                    hostMuted = false,
                    leaseExpiresAtMillis = 0L,
                    lastHeartbeatMillis = 0L
                )
            }
        }
        cleared
    }

    /** Sweeps all stale seats whose lease expired past [nowMillis]. */
    fun sweepExpiredLeases(nowMillis: Long): Int = synchronized(lockMonitor) {
        var swept = 0
        seatsByKey.entries.toList().forEach { (k, seat) ->
            if (!seat.occupantUid.isNullOrBlank() && !seat.isEffectivelyOccupied(nowMillis)) {
                val occ = seat.occupantUid
                swept++
                seatsByKey[k] = seat.copy(
                    occupantUid = null,
                    occupantName = null,
                    occupantSessionId = null,
                    muted = false,
                    hostMuted = false,
                    leaseExpiresAtMillis = 0L,
                    lastHeartbeatMillis = 0L
                )
                val lock = activeLocksByUid[occ]
                if (lock != null && lock.roomId == seat.roomId && lock.seatId == seat.seatId) {
                    activeLocksByUid.remove(occ)
                }
            }
        }
        swept
    }

    /** Checks whether a reconnecting user can safely restore their exact seat within grace period. */
    fun canRestoreSeatOnReconnect(uid: String, roomId: String, nowMillis: Long): SeatSlotState? = synchronized(lockMonitor) {
        val lock = activeLocksByUid[uid] ?: return null
        if (lock.roomId != roomId || nowMillis > lock.leaseExpiresAtMillis) return null
        val seat = seatsByKey[key(lock.roomId, lock.seatId)] ?: return null
        return if (seat.occupantUid == uid && seat.isEffectivelyOccupied(nowMillis)) seat else null
    }

    companion object {
        /** Prevents duplicate live rooms when a host already has an active live session. */
        fun resolveHostStartAction(
            hostUid: String,
            minimizedSession: MinimizedLiveSession?,
            existingHostRooms: List<LiveRoom>
        ): HostStartResolution {
            if (minimizedSession != null && minimizedSession.isHost && minimizedSession.room.status == "live") {
                return HostStartResolution.ResumeExistingLive(minimizedSession.room)
            }
            val alreadyLive = existingHostRooms.firstOrNull { it.hostUid == hostUid && it.status == "live" }
            if (alreadyLive != null) {
                return HostStartResolution.ResumeExistingLive(alreadyLive)
            }
            return HostStartResolution.CreateNewLive
        }
    }
}

/**
 * Enforces the 4-person video call participant cap (1 Host + max 3 video call guests = 4 total)
 * in Video Live rooms (`roomType == "video"`), reserving `seat_1` for the Host and `seat_2..seat_4`
 * for active video guests.
 */
object VideoCallSeatPolicy {
    const val MAX_TOTAL_PARTICIPANTS = 4
    const val MAX_VIDEO_GUESTS = 3
    const val HOST_SEAT_NUMBER = 1
    val GUEST_SEAT_NUMBERS: IntRange = 2..MAX_TOTAL_PARTICIPANTS

    fun isVideoCallRoom(room: LiveRoom): Boolean =
        room.roomType.equals("video", ignoreCase = true)

    fun activeGuestSeats(room: LiveRoom, seats: List<LiveRoomSeat>): List<LiveRoomSeat> =
        seats.filter { seat ->
            val occ = seat.occupantUid
            !occ.isNullOrBlank() && occ != room.hostUid
        }.sortedBy { it.seatNumber }

    fun totalParticipantCount(room: LiveRoom, seats: List<LiveRoomSeat>): Int =
        1 + activeGuestSeats(room, seats).size

    fun canAdmitGuest(room: LiveRoom, seats: List<LiveRoomSeat>, targetUid: String): Boolean {
        if (!isVideoCallRoom(room)) return true
        if (targetUid == room.hostUid) return true
        val activeGuests = activeGuestSeats(room, seats)
        if (activeGuests.any { it.occupantUid == targetUid }) return true
        return activeGuests.size < MAX_VIDEO_GUESTS
    }

    /**
     * Resolves the next available guest seat number (`2..4`) for a Video Live call.
     * Never assigns `seat_1` (reserved for the Host) and returns `null` when 4/4 slots are full.
     */
    fun resolveNextGuestSeatNumber(
        room: LiveRoom,
        seats: List<LiveRoomSeat>,
        targetUid: String
    ): Int? {
        if (!canAdmitGuest(room, seats, targetUid)) return null
        val existingForUser = seats.firstOrNull {
            it.occupantUid == targetUid && it.seatNumber in GUEST_SEAT_NUMBERS
        }
        if (existingForUser != null) return existingForUser.seatNumber
        val occupiedOrLocked = seats
            .filter { !it.occupantUid.isNullOrBlank() || it.locked }
            .map { it.seatNumber }
            .toSet()
        return GUEST_SEAT_NUMBERS.firstOrNull { it !in occupiedOrLocked }
    }
}


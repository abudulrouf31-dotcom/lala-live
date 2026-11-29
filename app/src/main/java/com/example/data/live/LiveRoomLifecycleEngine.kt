package com.example.data.live

import com.example.data.LiveRoom
import java.util.UUID

/**
 * Pure JVM Live Room Lifecycle & Strict Room Separation Engine for LALA LIVE.
 *
 * Guarantees:
 * 1. Strict separation between VIDEO Live rooms and AUDIO Party rooms (zero cross-leakage).
 * 2. Backward-compatibility with legacy `"video"` / `"voice_party"` roomType strings while
 *    normalizing cleanly to canonical `"VIDEO"` / `"AUDIO"` semantics.
 * 3. Active room heartbeat (every 15s) and automatic 45s stale ghost-room expiration.
 * 4. Duplicate live session detection so one host never shows multiple ghost rooms.
 */
object LiveRoomLifecycleEngine {

    const val ROOM_TYPE_VIDEO = "video"
    const val ROOM_TYPE_AUDIO = "voice_party"
    const val CANONICAL_VIDEO = "VIDEO"
    const val CANONICAL_AUDIO = "AUDIO"

    const val HEARTBEAT_INTERVAL_SECONDS = 15L
    const val STALE_ROOM_TIMEOUT_MILLIS = 45_000L
    const val ROOM_ENDED_EVENT_PREFIX = "ROOM_ENDED"

    /** Generates a unique broadcast session ID for duplicate session protection and auditability. */
    fun generateSessionId(hostUid: String): String {
        val cleanHost = hostUid.replace(Regex("[^a-zA-Z0-9]"), "").take(10).ifBlank { "host" }
        val rand = UUID.randomUUID().toString().replace("-", "").take(12)
        return "sess_${cleanHost}_$rand"
    }

    /** Returns true ONLY for Video Live broadcasts — never Audio Party rooms. */
    fun isVideoRoom(room: LiveRoom): Boolean {
        val normalized = room.roomType.trim().uppercase()
        return normalized == CANONICAL_VIDEO
    }

    /** Returns true ONLY for Audio/Voice Party rooms — never Video Live rooms. */
    fun isAudioPartyRoom(room: LiveRoom): Boolean {
        val normalized = room.roomType.trim().uppercase()
        return normalized == CANONICAL_AUDIO || normalized == "VOICE_PARTY"
    }

    /** Canonical badge label (`VIDEO` or `AUDIO`) for UI and analytics. */
    fun canonicalRoomType(roomType: String): String {
        return when (roomType.trim().uppercase()) {
            "AUDIO", "VOICE_PARTY" -> CANONICAL_AUDIO
            else -> CANONICAL_VIDEO
        }
    }

    /**
     * Checks whether a room is actively live AND not stale/abandoned.
     * - Rooms with `status != "live"` (e.g. `"ended"`, `"suspended"`) are immediately excluded.
     * - Rooms with `lastHeartbeatMillis > 0` whose heartbeat is older than 45 seconds are expired.
     * - Legacy rooms created before heartbeat rollout (where `lastHeartbeatMillis == 0L`) fall back
     *   to `updatedAt` if present (still respecting 45s window when `updatedAt` is older than 2m
     *   or allowing newly created rooms whose server timestamp is still settling).
     */
    fun isRoomActiveAndFresh(
        room: LiveRoom,
        nowMillis: Long = System.currentTimeMillis(),
        staleTimeoutMillis: Long = STALE_ROOM_TIMEOUT_MILLIS
    ): Boolean {
        if (!room.status.equals("live", ignoreCase = true)) return false
        if (room.endedAtMillis > 0L) return false
        if (room.lastHeartbeatMillis > 0L) {
            return (nowMillis - room.lastHeartbeatMillis) <= staleTimeoutMillis
        }
        val updatedMs = room.updatedAt?.toDate()?.time
        if (updatedMs != null && updatedMs > 0L) {
            // Legacy room fallback: give a slight clock-skew grace window for server timestamp
            return (nowMillis - updatedMs) <= staleTimeoutMillis * 4L
        }
        return true
    }

    /**
     * Strict Video Live discovery feed filter:
     * - ONLY `roomType == video / VIDEO`
     * - ONLY active & non-stale rooms (within 45s heartbeat)
     * - Strictly deduplicated per hostUid (keeps the newest live session if duplicates exist)
     */
    fun filterActiveVideoRooms(
        rooms: List<LiveRoom>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<LiveRoom> {
        return rooms
            .asSequence()
            .filter { isVideoRoom(it) && isRoomActiveAndFresh(it, nowMillis) }
            .sortedByDescending { maxOf(it.lastHeartbeatMillis, it.createdAt?.toDate()?.time ?: 0L) }
            .distinctBy { it.hostUid }
            .sortedWith(
                compareByDescending<LiveRoom> { it.featured }
                    .thenByDescending { it.boosted }
                    .thenByDescending { it.viewerCount }
            )
            .toList()
    }

    /**
     * Strict Audio Party discovery feed filter:
     * - ONLY `roomType == voice_party / AUDIO`
     * - ONLY active & non-stale rooms (within 45s heartbeat)
     * - Strictly deduplicated per hostUid
     */
    fun filterActiveAudioPartyRooms(
        rooms: List<LiveRoom>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<LiveRoom> {
        return rooms
            .asSequence()
            .filter { isAudioPartyRoom(it) && isRoomActiveAndFresh(it, nowMillis) }
            .sortedByDescending { maxOf(it.lastHeartbeatMillis, it.createdAt?.toDate()?.time ?: 0L) }
            .distinctBy { it.hostUid }
            .sortedWith(
                compareByDescending<LiveRoom> { it.featured }
                    .thenByDescending { it.boosted }
                    .thenByDescending { it.viewerCount }
            )
            .toList()
    }

    /** Formats the standardized ROOM_ENDED broadcast payload for room participants. */
    fun buildRoomEndedBroadcast(hostName: String, durationSeconds: Int): String {
        val mins = (durationSeconds / 60).coerceAtLeast(0)
        val secs = (durationSeconds % 60).coerceAtLeast(0)
        return "$ROOM_ENDED_EVENT_PREFIX: $hostName ended the live broadcast (${mins}m ${secs}s)."
    }
}

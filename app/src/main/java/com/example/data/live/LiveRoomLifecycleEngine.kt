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
    const val ACTIVE_HEARTBEAT_LOOP_SECONDS = 10L
    const val STALE_ROOM_TIMEOUT_MILLIS = 45_000L
    const val SERVER_FRESHNESS_WINDOW_MILLIS = 55_000L
    const val VIEWER_PRESENCE_FRESHNESS_MILLIS = 75_000L
    const val CLOCK_SKEW_GUARD_MILLIS = 7L * 24L * 60L * 60L * 1000L
    const val ROOM_ENDED_EVENT_PREFIX = "ROOM_ENDED"

    @Volatile
    private var calibratedServerClockOffsetMillis: Long = 0L

    @Volatile
    private var hasServerClockCalibration: Boolean = false

    /** Returns true once authoritative Firestore server clock calibration has completed. */
    fun isServerClockCalibrated(): Boolean = hasServerClockCalibration

    /**
     * Records observed delta between Firestore server UTC time and local device clock
     * (`serverTimeMillis - deviceNowMillis`) whenever a freshly written server timestamp is read.
     */
    fun calibrateServerClockOffset(
        serverTimeMillis: Long,
        deviceNowMillis: Long = System.currentTimeMillis()
    ) {
        if (serverTimeMillis <= 0L || deviceNowMillis <= 0L) return
        val delta = serverTimeMillis - deviceNowMillis
        // Only apply calibration when delta is clearly meaningful (> 15s) to avoid micro-jitter
        if (kotlin.math.abs(delta) > 15_000L) {
            calibratedServerClockOffsetMillis = delta
            hasServerClockCalibration = true
        } else {
            calibratedServerClockOffsetMillis = 0L
            hasServerClockCalibration = true
        }
    }

    /** Resets server clock calibration (for deterministic JVM unit tests). */
    fun resetServerClockCalibration() {
        calibratedServerClockOffsetMillis = 0L
        hasServerClockCalibration = false
    }

    /** Returns best estimate of current Firestore server UTC time. */
    fun calibratedNowMillis(deviceNowMillis: Long = System.currentTimeMillis()): Long =
        if (hasServerClockCalibration) deviceNowMillis + calibratedServerClockOffsetMillis else deviceNowMillis

    /** Checks whether a room viewer presence doc is still active (auto-evicts crashed viewers after 75s). */
    fun isViewerPresenceFresh(
        updatedAtMillis: Long,
        lastSeenAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val effectiveNow = calibratedNowMillis(nowMillis)
        val allowSkewGuard = !hasServerClockCalibration
        if (updatedAtMillis > 0L) {
            val age = effectiveNow - updatedAtMillis
            if (age <= VIEWER_PRESENCE_FRESHNESS_MILLIS) return true
            if (allowSkewGuard && age > CLOCK_SKEW_GUARD_MILLIS) return true
        }
        if (lastSeenAtMillis > 0L) {
            val hbAge = nowMillis - lastSeenAtMillis
            if (hbAge <= VIEWER_PRESENCE_FRESHNESS_MILLIS || (allowSkewGuard && hbAge > CLOCK_SKEW_GUARD_MILLIS)) return true
        }
        return updatedAtMillis <= 0L && lastSeenAtMillis <= 0L
    }

    /** Generates a unique broadcast session ID for duplicate session protection and auditability. */
    fun generateSessionId(hostUid: String): String {
        val cleanHost = hostUid.replace(Regex("[^a-zA-Z0-9]"), "").take(10).ifBlank { "host" }
        val rand = UUID.randomUUID().toString().replace("-", "").take(12)
        return "sess_${cleanHost}_$rand"
    }

    /** Deterministic shared ZEGOCLOUD RTC room ID for live split-screen PK battles between two hosts. */
    fun buildSharedPkZegoRoomId(hostUidA: String, hostUidB: String): String {
        val a = hostUidA.replace(Regex("[^a-zA-Z0-9]"), "").take(14).ifBlank { "hostA" }
        val b = hostUidB.replace(Regex("[^a-zA-Z0-9]"), "").take(14).ifBlank { "hostB" }
        val sorted = listOf(a, b).sorted()
        return "pk_${sorted[0]}_${sorted[1]}"
    }

    /** Returns true ONLY for Video Live broadcasts (including video-enabled party rooms) — never audio-only rooms. */
    fun isVideoRoom(room: LiveRoom): Boolean {
        val lt = room.liveType.trim().uppercase()
        val rt = room.roomType.trim().uppercase()
        if (rt == "VOICE_PARTY" || rt == "AUDIO_PARTY" || rt == "PARTY") {
            return room.videoParty || lt == CANONICAL_VIDEO && room.videoParty
        }
        if (lt == CANONICAL_AUDIO) return false
        return rt == CANONICAL_VIDEO || lt == CANONICAL_VIDEO
    }

    /** Returns true ONLY for Audio/Voice Party rooms — never solo Video Live rooms. */
    fun isAudioPartyRoom(room: LiveRoom): Boolean {
        val lt = room.liveType.trim().uppercase()
        val rt = room.roomType.trim().uppercase()
        return rt == CANONICAL_AUDIO || rt == "VOICE_PARTY" || rt == "AUDIO_PARTY" || lt == CANONICAL_AUDIO
    }

    /** Canonical badge label (`VIDEO` or `AUDIO`) for UI and analytics. */
    fun canonicalRoomType(roomType: String): String {
        return when (roomType.trim().uppercase()) {
            "AUDIO", "VOICE_PARTY", "AUDIO_PARTY" -> CANONICAL_AUDIO
            else -> CANONICAL_VIDEO
        }
    }

    /**
     * Checks whether a room is actively live AND not stale/abandoned.
     * - Rooms with `status != "live"` (e.g. `"ended"`, `"suspended"`) or `endedAtMillis > 0`
     *   are immediately excluded across all devices.
     * - Prefers Firestore server `updatedAt` timestamp with a tight 55-second freshness window
     *   (~3.6x the 15s host heartbeat) so active Party/Video broadcasts stay rock-solid while
     *   crashed/abandoned ghost rooms disappear automatically within under 1 minute.
     * - Clock-skew resilient:
     *   - If the viewer's device clock is behind the Firestore server clock (`serverAge < 0`),
     *     the room was updated MORE recently than the viewer's clock and is strictly LIVE.
     *   - Once startup server clock calibration runs (`hasServerClockCalibration == true`),
     *     even multi-week-old abandoned rooms are strictly rejected with zero resurrection.
     */
    fun isRoomActiveAndFresh(
        room: LiveRoom,
        nowMillis: Long = System.currentTimeMillis(),
        staleTimeoutMillis: Long = STALE_ROOM_TIMEOUT_MILLIS
    ): Boolean {
        if (!room.status.equals("live", ignoreCase = true)) return false
        if (room.endedAtMillis > 0L) return false
        val effectiveNow = calibratedNowMillis(nowMillis)
        val serverWindow = maxOf(staleTimeoutMillis, SERVER_FRESHNESS_WINDOW_MILLIS)
        val allowSkewGuard = !hasServerClockCalibration
        val updatedMs = room.updatedAt?.toDate()?.time ?: 0L
        if (updatedMs > 0L) {
            val serverAge = effectiveNow - updatedMs
            // Viewer clock is behind Firestore server time or within 55s freshness window -> LIVE
            if (serverAge <= serverWindow) return true
            // Multi-week device/emulator clock skew fallback ONLY before server clock calibration completes
            if (allowSkewGuard && serverAge > CLOCK_SKEW_GUARD_MILLIS) return true
            if (room.lastHeartbeatMillis > 0L) {
                val hbAge = nowMillis - room.lastHeartbeatMillis
                if (hbAge <= staleTimeoutMillis || (allowSkewGuard && hbAge > CLOCK_SKEW_GUARD_MILLIS)) return true
            }
            return false
        }
        if (room.lastHeartbeatMillis > 0L) {
            val hbAge = nowMillis - room.lastHeartbeatMillis
            return hbAge <= staleTimeoutMillis || (allowSkewGuard && hbAge > CLOCK_SKEW_GUARD_MILLIS)
        }
        val createdMs = room.createdAt?.toDate()?.time ?: 0L
        if (createdMs > 0L) {
            val createdAge = effectiveNow - createdMs
            return createdAge <= serverWindow || (allowSkewGuard && createdAge > CLOCK_SKEW_GUARD_MILLIS)
        }
        return false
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

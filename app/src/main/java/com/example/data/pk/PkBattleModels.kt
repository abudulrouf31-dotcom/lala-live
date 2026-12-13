package com.example.data.pk

import com.google.firebase.functions.FirebaseFunctionsException

/**
 * Authoritative PK Matchmaking Queue entry mirrored from `pk_match_queue/{userId}`.
 */
data class PkMatchQueueDoc(
    val userId: String = "",
    val liveRoomId: String = "",
    val streamId: String = "",
    val hostName: String = "",
    val hostLalaId: String = "",
    val status: String = "searching", // searching, matched, cancelled, expired
    val durationSeconds: Int = 300,
    val joinedAtMillis: Long = 0L,
    val lastHeartbeatMillis: Long = 0L
)

/**
 * Authoritative PK Battle session mirrored in real time from `pk_battles/{battleId}`.
 * Scores, timers, stream IDs, and winner outcomes are strictly written by Cloud Functions.
 */
data class PkBattleDoc(
    val battleId: String = "",
    val mode: String = "random",
    val hostAId: String = "",
    val hostAName: String = "",
    val hostALalaId: String = "",
    val hostAAvatar: String? = null,
    val hostBId: String = "",
    val hostBName: String = "",
    val hostBLalaId: String = "",
    val hostBAvatar: String? = null,
    val roomAId: String = "",
    val roomBId: String = "",
    val streamAId: String = "",
    val streamBId: String = "",
    val status: String = "active", // pending, active, ended, cancelled
    val scoreA: Int = 0,
    val scoreB: Int = 0,
    val durationSeconds: Int = 300,
    val startedAtMillis: Long = 0L,
    val endsAtMillis: Long = 0L,
    val endedAtMillis: Long = 0L,
    val winnerId: String? = null, // hostAId, hostBId, or "draw"
    val winnerName: String? = null,
    val endReason: String? = null
) {
    val active: Boolean
        get() = status.equals("active", ignoreCase = true)

    fun scoreForHost(hostUid: String): Int = when (hostUid) {
        hostAId -> scoreA
        hostBId -> scoreB
        else -> scoreA
    }

    fun opponentScoreForHost(hostUid: String): Int = when (hostUid) {
        hostAId -> scoreB
        hostBId -> scoreA
        else -> scoreB
    }

    fun opponentUidForHost(hostUid: String): String = when (hostUid) {
        hostAId -> hostBId
        hostBId -> hostAId
        else -> hostBId
    }

    fun opponentNameForHost(hostUid: String): String = when (hostUid) {
        hostAId -> hostBName
        hostBId -> hostAName
        else -> hostBName
    }

    fun opponentStreamIdForHost(hostUid: String): String = when (hostUid) {
        hostAId -> streamBId
        hostBId -> streamAId
        else -> streamBId
    }

    fun opponentRoomIdForHost(hostUid: String): String = when (hostUid) {
        hostAId -> roomBId
        hostBId -> roomAId
        else -> roomBId
    }

    fun remainingSeconds(nowMillis: Long = System.currentTimeMillis()): Int {
        if (!active || endsAtMillis <= 0L) return 0
        return ((endsAtMillis - nowMillis).coerceAtLeast(0L) / 1000L).toInt()
    }
}

/**
 * Winner / Loser / Draw announcement shown cleanly when a PK Battle ends.
 */
data class PkBattleResultAnnouncement(
    val battleId: String,
    val myScore: Int,
    val opponentScore: Int,
    val opponentName: String,
    val winnerId: String,
    val winnerName: String,
    val outcome: PkResultType,
    val endReason: String = "timer_expired"
)

enum class PkResultType {
    WIN,
    LOSE,
    DRAW
}

data class PkMatchAttemptResult(
    val matched: Boolean,
    val queued: Boolean = false,
    val battleId: String? = null,
    val opponentName: String? = null,
    val opponentStreamId: String? = null,
    val message: String = ""
)

data class PkSendInviteResult(
    val invitationId: String,
    val receiverId: String,
    val receiverName: String,
    val expiresAtMillis: Long,
    val durationSeconds: Int
)

data class PkAcceptInviteResult(
    val battleId: String,
    val durationSeconds: Int,
    val endsAtMillis: Long,
    val streamAId: String,
    val streamBId: String
)

data class PkEndBattleResult(
    val battleId: String,
    val winnerId: String,
    val winnerName: String,
    val draw: Boolean,
    val scoreA: Int,
    val scoreB: Int,
    val endReason: String
)

/**
 * Maps Cloud Function & network exceptions into clear, actionable user-facing messages
 * covering all 11 PK Battle error cases (no opponent, offline, audio-only, busy, expired,
 * rejected, network disconnected, stream failed, transaction failed, unauthorized, duplicate).
 */
object PkErrorMapper {
    fun toUserMessage(error: Throwable, fallback: String = "PK action failed. Please try again."): String {
        val raw = error.message?.trim().orEmpty()
        if (error is FirebaseFunctionsException) {
            return when (error.code) {
                FirebaseFunctionsException.Code.UNAUTHENTICATED ->
                    "Please sign in again to start or join a PK Battle."
                FirebaseFunctionsException.Code.PERMISSION_DENIED ->
                    raw.ifBlank { "You are not authorized for this PK action." }
                FirebaseFunctionsException.Code.DEADLINE_EXCEEDED ->
                    "This PK invitation has expired."
                FirebaseFunctionsException.Code.ALREADY_EXISTS ->
                    raw.ifBlank { "A duplicate PK invitation or match is already active." }
                FirebaseFunctionsException.Code.NOT_FOUND ->
                    raw.ifBlank { "Target host is offline or no longer live." }
                FirebaseFunctionsException.Code.FAILED_PRECONDITION ->
                    raw.ifBlank { "Host is busy or not broadcasting live video." }
                FirebaseFunctionsException.Code.UNAVAILABLE ->
                    "Network disconnected or PK server unavailable. Check your connection and try again."
                FirebaseFunctionsException.Code.ABORTED ->
                    "PK match conflict detected. Please tap again to retry."
                else -> raw.ifBlank { fallback }
            }
        }
        val lower = raw.lowercase()
        return when {
            lower.contains("unable to resolve host") || lower.contains("network") || lower.contains("timeout") ->
                "Network disconnected. Please check your internet connection."
            lower.contains("not_found") || lower.contains("not found") ->
                "PK backend function is not deployed yet or target host is offline."
            raw.isNotBlank() -> raw
            else -> fallback
        }
    }
}

package com.example.data.pk

import android.content.Context
import com.example.R
import com.example.data.PkInvitation
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.functions.functions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Server-authoritative PK Battle Repository for LALA LIVE.
 *
 * - All mutations (queueing, matchmaking, invitations, accept/reject/cancel, start, verified gift scoring,
 *   and final winner resolution) execute strictly via Firebase Cloud Functions v2 (`asia-southeast1`).
 * - Clients NEVER directly mutate `pk_match_queue`, `pk_invitations`, `pk_battles`, or `liveRooms.pkScore*`.
 * - Real-time UI state streams cleanly from the named Firestore database (`R.string.firestore_database_id`).
 */
class PkBattleRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val functions = Firebase.functions("asia-southeast1")

    // =========================================================================
    // 1. REAL-TIME OBSERVERS (Firestore Named Database)
    // =========================================================================

    fun observeMyQueueEntry(uid: String): Flow<PkMatchQueueDoc?> = callbackFlow {
        if (uid.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val reg = db.collection("pk_match_queue").document(uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(null)
                    return@addSnapshotListener
                }
                if (snap == null || !snap.exists()) {
                    trySend(null)
                } else {
                    trySend(snap.toPkMatchQueueDoc())
                }
            }
        awaitClose { reg.remove() }
    }

    /**
     * Observes ALL PK invitations where the signed-in host is either sender or receiver
     * using two rule-compliant scoped queries (`senderId == uid` and `receiverId == uid`).
     */
    fun observeMyPkInvitations(uid: String): Flow<List<PkInvitation>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val incomingMap = LinkedHashMap<String, PkInvitation>()
        val outgoingMap = LinkedHashMap<String, PkInvitation>()

        fun emitMerged() {
            val merged = LinkedHashMap<String, PkInvitation>()
            incomingMap.forEach { (k, v) -> merged[k] = v }
            outgoingMap.forEach { (k, v) -> merged[k] = v }
            val sorted = merged.values.sortedByDescending { it.createdAtMillis }
            trySend(sorted)
        }

        val regs = mutableListOf<ListenerRegistration>()
        regs += db.collection("pk_invitations")
            .whereEqualTo("receiverId", uid)
            .limit(40)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                incomingMap.clear()
                snap?.documents?.forEach { doc ->
                    doc.toPkInvitation()?.let { incomingMap[it.id] = it }
                }
                emitMerged()
            }

        regs += db.collection("pk_invitations")
            .whereEqualTo("senderId", uid)
            .limit(40)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                outgoingMap.clear()
                snap?.documents?.forEach { doc ->
                    doc.toPkInvitation()?.let { outgoingMap[it.id] = it }
                }
                emitMerged()
            }

        awaitClose { regs.forEach { it.remove() } }
    }

    /**
     * Observes an active or recently ended PK battle document in real time for hosts & viewers.
     */
    fun observePkBattle(battleId: String): Flow<PkBattleDoc?> = callbackFlow {
        val cleanId = battleId.trim()
        if (cleanId.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val reg = db.collection("pk_battles").document(cleanId)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(null)
                    return@addSnapshotListener
                }
                if (snap == null || !snap.exists()) {
                    trySend(null)
                } else {
                    trySend(snap.toPkBattleDoc())
                }
            }
        awaitClose { reg.remove() }
    }

    /**
     * Observes the host's completed PK battle history (`hostAId == uid` and `hostBId == uid`).
     */
    fun observeMyPkHistory(uid: String): Flow<List<PkBattleDoc>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val sideA = LinkedHashMap<String, PkBattleDoc>()
        val sideB = LinkedHashMap<String, PkBattleDoc>()

        fun emitMerged() {
            val merged = LinkedHashMap<String, PkBattleDoc>()
            sideA.forEach { (k, v) -> merged[k] = v }
            sideB.forEach { (k, v) -> merged[k] = v }
            trySend(
                merged.values
                    .filter { it.status == "ended" }
                    .sortedByDescending { it.endedAtMillis.coerceAtLeast(it.startedAtMillis) }
                    .take(25)
            )
        }

        val regs = mutableListOf<ListenerRegistration>()
        regs += db.collection("pk_battles")
            .whereEqualTo("hostAId", uid)
            .limit(25)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                sideA.clear()
                snap?.documents?.forEach { d -> sideA[d.id] = d.toPkBattleDoc() }
                emitMerged()
            }

        regs += db.collection("pk_battles")
            .whereEqualTo("hostBId", uid)
            .limit(25)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                sideB.clear()
                snap?.documents?.forEach { d -> sideB[d.id] = d.toPkBattleDoc() }
                emitMerged()
            }

        awaitClose { regs.forEach { it.remove() } }
    }

    // =========================================================================
    // 2. SERVER-AUTHORITATIVE CLOUD FUNCTION CALLABLES
    // =========================================================================

    suspend fun joinPkQueue(
        liveRoomId: String,
        durationSeconds: Int? = null
    ): Result<PkMatchAttemptResult> = runCatching {
        ensureSignedIn()
        val payload = hashMapOf<String, Any>(
            "liveRoomId" to liveRoomId.trim()
        )
        if (durationSeconds != null && durationSeconds >= 60) {
            payload["durationSeconds"] = durationSeconds
        }
        val raw = callFunction("joinPkQueue", payload)
        parseMatchAttempt(raw)
    }

    suspend fun findRandomOpponent(
        liveRoomId: String,
        durationSeconds: Int? = null
    ): Result<PkMatchAttemptResult> = runCatching {
        ensureSignedIn()
        val payload = hashMapOf<String, Any>(
            "liveRoomId" to liveRoomId.trim()
        )
        if (durationSeconds != null && durationSeconds >= 60) {
            payload["durationSeconds"] = durationSeconds
        }
        val raw = callFunction("findRandomOpponent", payload)
        parseMatchAttempt(raw)
    }

    suspend fun cancelPkQueue(): Result<Unit> = runCatching {
        ensureSignedIn()
        callFunction("cancelPkQueue", emptyMap())
        Unit
    }

    suspend fun sendPkInvitation(
        senderRoomId: String,
        targetUid: String? = null,
        targetLalaId: String? = null,
        durationSeconds: Int? = null,
        mode: String = "friends"
    ): Result<PkSendInviteResult> = runCatching {
        ensureSignedIn()
        val payload = hashMapOf<String, Any>(
            "senderRoomId" to senderRoomId.trim(),
            "mode" to mode
        )
        if (!targetUid.isNullOrBlank()) payload["targetUid"] = targetUid.trim()
        if (!targetLalaId.isNullOrBlank()) payload["targetLalaId"] = targetLalaId.trim()
        if (durationSeconds != null && durationSeconds >= 60) {
            payload["durationSeconds"] = durationSeconds
        }
        val raw = callFunction("sendPkInvitation", payload)
        PkSendInviteResult(
            invitationId = raw["invitationId"]?.toString().orEmpty(),
            receiverId = raw["receiverId"]?.toString().orEmpty(),
            receiverName = raw["receiverName"]?.toString().orEmpty(),
            expiresAtMillis = (raw["expiresAtMillis"] as? Number)?.toLong() ?: 0L,
            durationSeconds = (raw["durationSeconds"] as? Number)?.toInt() ?: (durationSeconds ?: 300)
        )
    }

    suspend fun acceptPkInvitation(invitationId: String): Result<PkAcceptInviteResult> = runCatching {
        ensureSignedIn()
        val raw = callFunction("acceptPkInvitation", mapOf("invitationId" to invitationId.trim()))
        PkAcceptInviteResult(
            battleId = raw["battleId"]?.toString().orEmpty(),
            durationSeconds = (raw["durationSeconds"] as? Number)?.toInt() ?: 300,
            endsAtMillis = (raw["endsAtMillis"] as? Number)?.toLong() ?: 0L,
            streamAId = raw["streamAId"]?.toString().orEmpty(),
            streamBId = raw["streamBId"]?.toString().orEmpty()
        )
    }

    suspend fun rejectPkInvitation(invitationId: String): Result<Unit> = runCatching {
        ensureSignedIn()
        callFunction("rejectPkInvitation", mapOf("invitationId" to invitationId.trim()))
        Unit
    }

    suspend fun cancelPkInvitation(invitationId: String): Result<Unit> = runCatching {
        ensureSignedIn()
        callFunction("cancelPkInvitation", mapOf("invitationId" to invitationId.trim()))
        Unit
    }

    suspend fun startPkBattle(battleId: String): Result<String> = runCatching {
        ensureSignedIn()
        val raw = callFunction("startPkBattle", mapOf("battleId" to battleId.trim()))
        raw["battleId"]?.toString().orEmpty()
    }

    /**
     * Authoritative verified gift-to-PK scoring backup call.
     * Note: `syncPkScoreOnGiftCreated` Firestore trigger ALSO runs automatically on every verified
     * `giftTransactions/{txId}` creation, and both share the exact same atomic idempotency lock
     * (`pk_battles/{battleId}/processedGifts/{txId}`) so zero double-counting can ever occur!
     */
    suspend fun updatePkGiftScore(battleId: String, giftTransactionId: String): Result<Unit> = runCatching {
        ensureSignedIn()
        callFunction(
            "updatePkGiftScore",
            mapOf(
                "battleId" to battleId.trim(),
                "giftTransactionId" to giftTransactionId.trim()
            )
        )
        Unit
    }

    suspend fun endPkBattle(
        battleId: String,
        reason: String = "manual_end"
    ): Result<PkEndBattleResult> = runCatching {
        ensureSignedIn()
        val raw = callFunction(
            "endPkBattle",
            mapOf(
                "battleId" to battleId.trim(),
                "reason" to reason
            )
        )
        PkEndBattleResult(
            battleId = raw["battleId"]?.toString().orEmpty().ifBlank { battleId },
            winnerId = raw["winnerId"]?.toString().orEmpty().ifBlank { "draw" },
            winnerName = raw["winnerName"]?.toString().orEmpty().ifBlank { "Draw" },
            draw = raw["isDraw"] == true || raw["winnerId"]?.toString() == "draw",
            scoreA = (raw["scoreA"] as? Number)?.toInt() ?: 0,
            scoreB = (raw["scoreB"] as? Number)?.toInt() ?: 0,
            endReason = raw["endReason"]?.toString().orEmpty().ifBlank { reason }
        )
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    private fun ensureSignedIn() {
        if (auth.currentUser == null) {
            error("Please sign in to participate in PK Battle.")
        }
    }

    private suspend fun callFunction(name: String, data: Map<String, Any>): Map<String, Any?> {
        val result = functions
            .getHttpsCallable(name)
            .call(data)
            .await()
        @Suppress("UNCHECKED_CAST")
        return result.getData() as? Map<String, Any?> ?: emptyMap()
    }

    private fun parseMatchAttempt(raw: Map<String, Any?>): PkMatchAttemptResult {
        val matched = raw["matched"] == true
        val queued = raw["queued"] == true
        @Suppress("UNCHECKED_CAST")
        val opponent = raw["opponent"] as? Map<String, Any?>
        return PkMatchAttemptResult(
            matched = matched,
            queued = queued,
            battleId = raw["battleId"]?.toString()?.takeIf { it.isNotBlank() },
            opponentName = opponent?.get("hostName")?.toString(),
            opponentStreamId = opponent?.get("streamId")?.toString(),
            message = raw["message"]?.toString().orEmpty()
        )
    }

    private fun DocumentSnapshot.toPkMatchQueueDoc(): PkMatchQueueDoc = PkMatchQueueDoc(
        userId = getString("userId").orEmpty().ifBlank { id },
        liveRoomId = getString("liveRoomId").orEmpty(),
        streamId = getString("streamId").orEmpty(),
        hostName = getString("hostName").orEmpty(),
        hostLalaId = getString("hostLalaId").orEmpty(),
        status = getString("status").orEmpty().ifBlank { "searching" },
        durationSeconds = getLong("durationSeconds")?.toInt() ?: 300,
        joinedAtMillis = getLong("joinedAtMillis") ?: getTimestamp("joinedAt")?.toMillis() ?: 0L,
        lastHeartbeatMillis = getLong("lastHeartbeatMillis") ?: getTimestamp("lastHeartbeat")?.toMillis() ?: 0L
    )

    private fun DocumentSnapshot.toPkInvitation(): PkInvitation? {
        val senderId = getString("senderId").orEmpty()
        val receiverId = getString("receiverId").orEmpty()
        if (senderId.isBlank() || receiverId.isBlank()) return null
        return PkInvitation(
            id = getString("invitationId").orEmpty().ifBlank { id },
            mode = getString("mode").orEmpty().ifBlank { "friends" },
            status = getString("status").orEmpty().ifBlank { "pending" },
            fromUid = senderId,
            fromName = getString("senderName").orEmpty().ifBlank { "Host" },
            fromLalaId = getString("senderLalaId").orEmpty(),
            fromAvatar = getString("senderAvatar"),
            fromRoomId = getString("senderRoomId").orEmpty(),
            targetUid = receiverId,
            targetName = getString("receiverName").orEmpty().ifBlank { "Host" },
            targetLalaId = getString("receiverLalaId").orEmpty(),
            targetAvatar = getString("receiverAvatar"),
            targetRoomId = getString("receiverRoomId").orEmpty(),
            durationSeconds = getLong("durationSeconds")?.toInt() ?: 300,
            createdAtMillis = getLong("createdAtMillis") ?: getTimestamp("createdAt")?.toMillis() ?: 0L,
            expiresAtMillis = getLong("expiresAtMillis") ?: getTimestamp("expiresAt")?.toMillis() ?: 0L,
            battleId = getString("battleId"),
            createdAt = getTimestamp("createdAt"),
            updatedAt = getTimestamp("updatedAt")
        )
    }

    private fun DocumentSnapshot.toPkBattleDoc(): PkBattleDoc = PkBattleDoc(
        battleId = getString("battleId").orEmpty().ifBlank { id },
        mode = getString("mode").orEmpty().ifBlank { "random" },
        hostAId = getString("hostAId").orEmpty(),
        hostAName = getString("hostAName").orEmpty(),
        hostALalaId = getString("hostALalaId").orEmpty(),
        hostAAvatar = getString("hostAAvatar"),
        hostBId = getString("hostBId").orEmpty(),
        hostBName = getString("hostBName").orEmpty(),
        hostBLalaId = getString("hostBLalaId").orEmpty(),
        hostBAvatar = getString("hostBAvatar"),
        roomAId = getString("roomAId").orEmpty(),
        roomBId = getString("roomBId").orEmpty(),
        streamAId = getString("streamAId").orEmpty(),
        streamBId = getString("streamBId").orEmpty(),
        status = getString("status").orEmpty().ifBlank { "active" },
        scoreA = getLong("scoreA")?.toInt() ?: 0,
        scoreB = getLong("scoreB")?.toInt() ?: 0,
        durationSeconds = getLong("durationSeconds")?.toInt() ?: 300,
        startedAtMillis = getLong("startedAtMillis") ?: getTimestamp("startedAt")?.toMillis() ?: 0L,
        endsAtMillis = getLong("endsAtMillis") ?: getTimestamp("endsAt")?.toMillis() ?: 0L,
        endedAtMillis = getLong("endedAtMillis") ?: getTimestamp("endedAt")?.toMillis() ?: 0L,
        winnerId = getString("winnerId"),
        winnerName = getString("winnerName"),
        endReason = getString("endReason")
    )

    private fun Timestamp.toMillis(): Long = seconds * 1000L + nanoseconds / 1_000_000L
}

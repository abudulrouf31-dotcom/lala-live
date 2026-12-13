package com.example.data.live

import com.example.live.zego.ZegoIssuedToken
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.tasks.await

data class LiveSessionInitResult(
    val roomId: String,
    val streamId: String,
    val liveType: String,
    val roomType: String,
    val videoParty: Boolean,
    val createdAtMillis: Long,
    val zegoToken: ZegoIssuedToken?
)

data class LiveSessionJoinResult(
    val roomId: String,
    val hostUid: String,
    val streamId: String,
    val liveType: String,
    val roomType: String,
    val viewerCount: Int,
    val zegoToken: ZegoIssuedToken?
)

data class LiveHeartbeatAck(
    val roomId: String,
    val status: String,
    val viewerCount: Int,
    val lastHeartbeatMillis: Long
)

/**
 * Repository for LALA LIVE's server-authoritative Audio & Video Live Streaming Cloud Functions v2
 * (region: asia-southeast1).
 *
 * Guarantees:
 * - Live sessions start in `status = "initializing"` and are ONLY promoted to `status = "live"`
 *   via [confirmLiveSessionPublished] AFTER ZEGOCLOUD confirms `ZegoPublisherState.PUBLISHING`.
 * - Tokens are minted strictly server-side (`ZEGO_SERVER_SECRET` never leaves Cloud Functions).
 * - Live Off atomically cleans up discovery, seats, PK queues/battles, and notifies viewers.
 */
class LiveSessionRepository(
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance("asia-southeast1")
) {
    suspend fun startLiveSession(
        title: String,
        country: String,
        category: String,
        roomType: String,
        liveType: String,
        videoParty: Boolean,
        seatCount: Int,
        coverUri: String,
        tags: List<String> = emptyList(),
        privateRoom: Boolean = false,
        roomPasswordHash: String = ""
    ): Result<LiveSessionInitResult> = runCatching {
        val payload = hashMapOf<String, Any>(
            "title" to title,
            "country" to country,
            "category" to category,
            "roomType" to roomType,
            "liveType" to liveType,
            "videoParty" to videoParty,
            "seatCount" to seatCount,
            "coverUri" to coverUri,
            "tags" to tags,
            "privateRoom" to privateRoom,
            "roomPasswordHash" to roomPasswordHash
        )
        val raw = functions.getHttpsCallable("startLiveSession").call(payload).await().getData()
        @Suppress("UNCHECKED_CAST")
        val map = raw as? Map<String, Any?> ?: error("Empty response from startLiveSession")
        val roomId = (map["roomId"] as? String).orEmpty()
        val streamId = (map["streamId"] as? String).orEmpty()
        if (roomId.isBlank() || streamId.isBlank()) {
            error("Invalid session payload from startLiveSession")
        }
        val tokenStr = (map["zegoToken"] as? String).orEmpty()
        val appId = (map["zegoAppId"] as? Number)?.toLong() ?: 0L
        val expMs = (map["zegoExpiresAtMillis"] as? Number)?.toLong() ?: 0L
        val issuedToken = if (tokenStr.startsWith("04") && appId > 0L) {
            ZegoIssuedToken(
                token = tokenStr,
                appId = appId,
                roomId = roomId,
                userId = "",
                canPublish = true,
                expiresAtMillis = expMs
            )
        } else {
            null
        }
        LiveSessionInitResult(
            roomId = roomId,
            streamId = streamId,
            liveType = (map["liveType"] as? String).orEmpty().ifBlank { liveType },
            roomType = (map["roomType"] as? String).orEmpty().ifBlank { roomType },
            videoParty = (map["videoParty"] as? Boolean) ?: videoParty,
            createdAtMillis = (map["createdAtMillis"] as? Number)?.toLong() ?: System.currentTimeMillis(),
            zegoToken = issuedToken
        )
    }

    suspend fun confirmLiveSessionPublished(
        roomId: String,
        streamId: String
    ): Result<Boolean> = runCatching {
        val payload = hashMapOf<String, Any>(
            "roomId" to roomId,
            "streamId" to streamId
        )
        val raw = functions.getHttpsCallable("confirmLiveSessionPublished").call(payload).await().getData()
        @Suppress("UNCHECKED_CAST")
        val map = raw as? Map<String, Any?>
        (map?.get("ok") as? Boolean) ?: true
    }

    suspend fun sendHeartbeat(
        roomId: String,
        durationSeconds: Int,
        streamPublished: Boolean
    ): Result<LiveHeartbeatAck> = runCatching {
        val payload = hashMapOf<String, Any>(
            "roomId" to roomId,
            "durationSeconds" to durationSeconds,
            "streamPublished" to streamPublished
        )
        val raw = functions.getHttpsCallable("liveSessionHeartbeat").call(payload).await().getData()
        @Suppress("UNCHECKED_CAST")
        val map = raw as? Map<String, Any?> ?: emptyMap()
        LiveHeartbeatAck(
            roomId = (map["roomId"] as? String).orEmpty().ifBlank { roomId },
            status = (map["status"] as? String).orEmpty().ifBlank { "live" },
            viewerCount = (map["viewerCount"] as? Number)?.toInt() ?: 0,
            lastHeartbeatMillis = (map["lastHeartbeatMillis"] as? Number)?.toLong() ?: System.currentTimeMillis()
        )
    }

    suspend fun joinLiveSession(roomId: String): Result<LiveSessionJoinResult> = runCatching {
        val raw = functions.getHttpsCallable("joinLiveSession")
            .call(hashMapOf("roomId" to roomId))
            .await()
            .getData()
        @Suppress("UNCHECKED_CAST")
        val map = raw as? Map<String, Any?> ?: error("Empty response from joinLiveSession")
        val tokenStr = (map["zegoToken"] as? String).orEmpty()
        val appId = (map["zegoAppId"] as? Number)?.toLong() ?: 0L
        val expMs = (map["zegoExpiresAtMillis"] as? Number)?.toLong() ?: 0L
        val isHost = (map["isHost"] as? Boolean) ?: false
        val issuedToken = if (tokenStr.startsWith("04") && appId > 0L) {
            ZegoIssuedToken(
                token = tokenStr,
                appId = appId,
                roomId = roomId,
                userId = "",
                canPublish = isHost,
                expiresAtMillis = expMs
            )
        } else {
            null
        }
        LiveSessionJoinResult(
            roomId = (map["roomId"] as? String).orEmpty().ifBlank { roomId },
            hostUid = (map["hostUid"] as? String).orEmpty(),
            streamId = (map["streamId"] as? String).orEmpty(),
            liveType = (map["liveType"] as? String).orEmpty().ifBlank { "VIDEO" },
            roomType = (map["roomType"] as? String).orEmpty().ifBlank { "video" },
            viewerCount = (map["viewerCount"] as? Number)?.toInt() ?: 0,
            zegoToken = issuedToken
        )
    }

    suspend fun leaveLiveSession(roomId: String): Result<Unit> = runCatching {
        functions.getHttpsCallable("leaveLiveSession")
            .call(hashMapOf("roomId" to roomId))
            .await()
        Unit
    }

    suspend fun endLiveSession(
        roomId: String,
        durationSeconds: Int = 0,
        reason: String = "host_ended"
    ): Result<Unit> = runCatching {
        functions.getHttpsCallable("endLiveSession")
            .call(
                hashMapOf(
                    "roomId" to roomId,
                    "durationSeconds" to durationSeconds,
                    "reason" to reason
                )
            )
            .await()
        Unit
    }
}

package com.example.live.zego

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ZegoIssuedToken(
    val token: String,
    val appId: Long,
    val roomId: String,
    val userId: String,
    val canPublish: Boolean,
    val expiresAtMillis: Long
)

/**
 * Zero-Trust ZEGOCLOUD Token04 Client for LALA LIVE.
 *
 * - Primary mode (`FIREBASE_FUNCTIONS`): calls the authenticated Firebase Cloud Function
 *   `generateZegoToken` (asia-southeast1), where `ZEGO_SERVER_SECRET` is stored strictly server-side.
 * - Optional mode (`TOKEN_SERVER`): calls a custom HTTPS Token04 server with `Authorization: Bearer <idToken>`.
 * - Never embeds, stores, or transmits ZEGOCLOUD `AppSign` or `ServerSecret` in the Android client.
 */
class ZegoTokenClient(
    private val config: ZegoClientConfig,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val functions: FirebaseFunctions = FirebaseFunctions.getInstance("asia-southeast1"),
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
) {
    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    suspend fun fetchRoomToken(
        roomId: String,
        role: ZegoStreamRole,
        streamId: String? = null
    ): Result<ZegoIssuedToken> = withContext(Dispatchers.IO) {
        runCatching {
            val validationErr = config.validationError
            if (validationErr != null) {
                throw IllegalStateException(validationErr)
            }
            val user = auth.currentUser
                ?: throw IllegalStateException("Google Sign-In required before requesting a live streaming token.")

            if (config.usesFirebaseFunctionsToken) {
                fetchViaFirebaseFunctions(roomId = roomId, role = role, uid = user.uid, streamId = streamId)
            } else {
                fetchViaCustomHttpsTokenServer(roomId = roomId, role = role, uid = user.uid, streamId = streamId)
            }
        }
    }

    private suspend fun fetchViaFirebaseFunctions(
        roomId: String,
        role: ZegoStreamRole,
        uid: String,
        streamId: String?
    ): ZegoIssuedToken {
        val payload = hashMapOf<String, Any>(
            "roomId" to roomId,
            "role" to role.apiValue
        ).apply {
            if (!streamId.isNullOrBlank()) {
                put("streamId", streamId)
            }
        }
        val result = functions
            .getHttpsCallable("generateZegoToken")
            .call(payload)
            .await()
        @Suppress("UNCHECKED_CAST")
        val map = result.getData() as? Map<String, Any?>
            ?: throw IOException("Token backend returned an empty response.")
        val token = (map["token"] as? String).orEmpty()
        if (!token.startsWith("04") || token.length < 32) {
            throw IOException("Token backend returned an invalid Token04 payload.")
        }
        val appId = (map["appId"] as? Number)?.toLong()?.takeIf { it > 0L } ?: config.appId
        val canPublish = (map["canPublish"] as? Boolean) ?: role.canPublish
        val expiresAtMillis = (map["expiresAtMillis"] as? Number)?.toLong()
            ?: (System.currentTimeMillis() + 3600_000L)

        return ZegoIssuedToken(
            token = token,
            appId = appId,
            roomId = (map["roomId"] as? String).orEmpty().ifBlank { roomId },
            userId = (map["userId"] as? String).orEmpty().ifBlank { uid },
            canPublish = canPublish,
            expiresAtMillis = expiresAtMillis
        )
    }

    private suspend fun fetchViaCustomHttpsTokenServer(
        roomId: String,
        role: ZegoStreamRole,
        uid: String,
        streamId: String?
    ): ZegoIssuedToken {
        val user = auth.currentUser
            ?: throw IllegalStateException("Google Sign-In required before requesting a live streaming token.")
        val idToken = user.getIdToken(false).await()?.token
            ?: throw IllegalStateException("Could not acquire Firebase Auth ID token.")

        val payloadJson = JSONObject().apply {
            put("roomId", roomId)
            put("role", role.apiValue)
            if (!streamId.isNullOrBlank()) {
                put("streamId", streamId)
            }
        }.toString()

        val request = Request.Builder()
            .url(config.tokenServerUrl)
            .header("Authorization", "Bearer $idToken")
            .header("Accept", "application/json")
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val serverError = runCatching { JSONObject(rawBody).optString("error") }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                throw IOException(
                    serverError ?: "Token server rejected request (HTTP ${response.code})."
                )
            }

            val json = JSONObject(rawBody)
            val token = json.optString("token")
            if (!token.startsWith("04") || token.length < 32) {
                throw IOException("Token server returned an invalid Token04 payload.")
            }

            return ZegoIssuedToken(
                token = token,
                appId = json.optLong("appId", config.appId),
                roomId = json.optString("roomId", roomId),
                userId = json.optString("userId", uid),
                canPublish = json.optBoolean("canPublish", role.canPublish),
                expiresAtMillis = json.optLong("expiresAtMillis", System.currentTimeMillis() + 3600_000L)
            )
        }
    }
}

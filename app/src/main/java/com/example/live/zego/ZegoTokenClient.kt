package com.example.live.zego

import com.google.firebase.auth.FirebaseAuth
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
 * Zero-Trust HTTPS client for LALA LIVE's ZEGOCLOUD Token04 Server.
 *
 * - Authenticates every request with the signed-in user's Firebase Auth ID token (`Authorization: Bearer <idToken>`).
 * - Never sends or stores ZEGOCLOUD `AppSign` or `ServerSecret`.
 * - Enforces HTTPS and safe request timeouts.
 */
class ZegoTokenClient(
    private val config: ZegoClientConfig,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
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

                ZegoIssuedToken(
                    token = token,
                    appId = json.optLong("appId", config.appId),
                    roomId = json.optString("roomId", roomId),
                    userId = json.optString("userId", user.uid),
                    canPublish = json.optBoolean("canPublish", role.canPublish),
                    expiresAtMillis = json.optLong("expiresAtMillis", System.currentTimeMillis() + 3600_000L)
                )
            }
        }
    }
}

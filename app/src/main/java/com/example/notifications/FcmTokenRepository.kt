package com.example.notifications

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.example.R
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Manages FCM registration token lifecycle in Firestore (`users/{uid}/fcmTokens/{deviceId}`).
 *
 * - Always resolves the named Firestore database (`R.string.firestore_database_id`).
 * - Uses an app-scoped UUID installation identifier (Google Play Policy compliant — no hardware IDs).
 * - Cleans up the device's token doc on Sign Out (`NonCancellable`) so logged-out devices never
 *   receive pushes intended for the previous account.
 */
object FcmTokenRepository {
    private const val TAG = "FcmTokenRepository"
    private const val PREFS_NAME = "lala_fcm_device_v1"
    private const val KEY_DEVICE_ID = "installation_device_id"
    private const val KEY_LAST_TOKEN = "last_fcm_token"

    fun getOrCreateDeviceId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_DEVICE_ID, null)?.trim()
        if (!existing.isNullOrBlank()) return existing
        val generated = "and_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
        return generated
    }

    fun cacheTokenLocally(context: Context, token: String) {
        if (token.isBlank()) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_TOKEN, token)
            .apply()
    }

    suspend fun syncCurrentDeviceToken(
        context: Context,
        userId: String,
        explicitToken: String? = null
    ): Result<String> {
        if (userId.isBlank()) {
            return Result.failure(IllegalStateException("Cannot sync FCM token without signed-in userId"))
        }
        return withContext(Dispatchers.IO) {
            try {
                val appCtx = context.applicationContext
                val token = explicitToken?.takeIf { it.isNotBlank() }
                    ?: runCatching { FirebaseMessaging.getInstance().token.await() }.getOrNull()
                    ?: appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .getString(KEY_LAST_TOKEN, null)
                        ?.takeIf { it.isNotBlank() }
                    ?: return@withContext Result.failure(IllegalStateException("FCM token unavailable yet"))

                cacheTokenLocally(appCtx, token)
                val deviceId = getOrCreateDeviceId(appCtx)
                val db = FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
                val notificationsEnabled = NotificationPermissionHelper.hasNotificationPermission(appCtx)

                val payload = mapOf(
                    "userId" to userId,
                    "deviceId" to deviceId,
                    "token" to token,
                    "platform" to "android",
                    "appVersion" to BuildConfig.VERSION_NAME.take(32),
                    "sdkInt" to Build.VERSION.SDK_INT,
                    "notificationsEnabled" to notificationsEnabled,
                    "active" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp()
                )

                db.collection("users")
                    .document(userId)
                    .collection("fcmTokens")
                    .document(deviceId)
                    .set(payload, SetOptions.merge())
                    .await()

                Result.success(token)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                Log.w(TAG, "FCM token sync deferred for $userId: ${t.message}")
                Result.failure(t)
            }
        }
    }

    /**
     * Removes this device's FCM token document when the user explicitly signs out.
     * Runs inside `NonCancellable` so teardown completes reliably before auth session clears.
     */
    suspend fun unregisterCurrentDeviceToken(context: Context, userId: String) {
        if (userId.isBlank()) return
        withContext(NonCancellable + Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val deviceId = getOrCreateDeviceId(appCtx)
                val db = FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
                db.collection("users")
                    .document(userId)
                    .collection("fcmTokens")
                    .document(deviceId)
                    .delete()
                    .await()
            }.onFailure { err ->
                Log.w(TAG, "FCM token cleanup skipped on sign-out: ${err.message}")
            }
        }
    }
}

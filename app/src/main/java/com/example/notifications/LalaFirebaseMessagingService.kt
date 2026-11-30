package com.example.notifications

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Production Firebase Cloud Messaging service for LALA LIVE.
 *
 * Handles:
 * - Token rotation (`onNewToken`) persisted securely to `users/{uid}/fcmTokens/{deviceId}`.
 * - Real-time incoming data + notification pushes for Direct Messages, Calls, Gifts,
 *   Host Live Alerts, and Official/System Broadcasts across foreground, background,
 *   and terminated app states with strict deduplication and zero crash risk.
 */
class LalaFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        runCatching {
            FcmTokenRepository.cacheTokenLocally(applicationContext, token)
            val currentUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
            if (!currentUid.isNullOrBlank()) {
                serviceScope.launch {
                    FcmTokenRepository.syncCurrentDeviceToken(
                        context = applicationContext,
                        userId = currentUid,
                        explicitToken = token
                    )
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "onNewToken handling notice: ${err.message}")
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        runCatching {
            val payload = LalaNotificationPayload.fromDataMap(
                data = remoteMessage.data,
                fallbackTitle = remoteMessage.notification?.title,
                fallbackBody = remoteMessage.notification?.body,
                messageId = remoteMessage.messageId
            ) ?: return

            LalaNotificationDispatcher.handleIncomingPayload(
                context = applicationContext,
                payload = payload
            )
        }.onFailure { err ->
            Log.e(TAG, "onMessageReceived error: ${err.message}", err)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LalaFcmService"
    }
}

package com.example.notifications

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.calling.IncomingCallActivity

enum class NotificationDispatchOutcome {
    SUPPRESSED_ACTIVE_CONTEXT,
    SUPPRESSED_USER_PREFERENCE,
    SKIPPED_DUPLICATE,
    DELIVERED_FOREGROUND_BANNER,
    DELIVERED_SYSTEM_TRAY,
    DELIVERED_FOREGROUND_AND_TRAY,
    BLOCKED_MISSING_PERMISSION
}

/**
 * Central notification router for LALA LIVE across foreground, background, and terminated states.
 *
 * Enforces:
 * - Per-category notification preferences & mute toggles via [NotificationPreferencesStore]
 * - Zero duplicate notifications via [NotificationDeduplicator]
 * - Zero noisy banners when viewing the exact same conversation/room in foreground
 * - WhatsApp-style full-screen incoming call wake-up via [IncomingCallActivity]
 * - Strict Android 13+ (`POST_NOTIFICATIONS`) runtime permission check before posting tray alerts
 */
object LalaNotificationDispatcher {
    private const val TAG = "LalaNotifDispatcher"

    fun handleIncomingPayload(
        context: Context,
        payload: LalaNotificationPayload,
        deduplicator: NotificationDeduplicator = NotificationDeduplicator.getInstance(context),
        isForeground: Boolean = AppForegroundTracker.isAppInForeground,
        hasPermission: Boolean = NotificationPermissionHelper.hasNotificationPermission(context),
        nowMillis: Long = System.currentTimeMillis()
    ): NotificationDispatchOutcome {
        if (!NotificationPreferencesStore.isTypeEnabled(context, payload.type)) {
            return NotificationDispatchOutcome.SUPPRESSED_USER_PREFERENCE
        }
        if (AppForegroundTracker.shouldSuppress(payload)) {
            return NotificationDispatchOutcome.SUPPRESSED_ACTIVE_CONTEXT
        }
        if (!deduplicator.shouldProcess(payload.dedupKey(), nowMillis)) {
            return NotificationDispatchOutcome.SKIPPED_DUPLICATE
        }

        if (isForeground) {
            AppForegroundTracker.emitForegroundNotification(payload)
            if (payload.type == LalaNotificationType.CALL && hasPermission) {
                postSystemNotification(context, payload)
                return NotificationDispatchOutcome.DELIVERED_FOREGROUND_AND_TRAY
            }
            return NotificationDispatchOutcome.DELIVERED_FOREGROUND_BANNER
        }

        if (!hasPermission) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted on Android 13+; skipping tray notification for ${payload.type.wireKey}")
            return NotificationDispatchOutcome.BLOCKED_MISSING_PERMISSION
        }

        postSystemNotification(context, payload)
        return NotificationDispatchOutcome.DELIVERED_SYSTEM_TRAY
    }

    @SuppressLint("MissingPermission")
    fun postSystemNotification(context: Context, payload: LalaNotificationPayload) {
        val appCtx = context.applicationContext
        LalaNotificationChannels.ensureCreated(appCtx)

        val tapIntent = Intent(appCtx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            payload.writeToIntent(this)
        }
        val notifId = payload.stableNotificationId()
        val pendingIntent = PendingIntent.getActivity(
            appCtx,
            notifId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val category = when (payload.type) {
            LalaNotificationType.CALL -> NotificationCompat.CATEGORY_CALL
            LalaNotificationType.MESSAGE -> NotificationCompat.CATEGORY_MESSAGE
            LalaNotificationType.GIFT,
            LalaNotificationType.HOST_LIVE,
            LalaNotificationType.FOLLOWER,
            LalaNotificationType.ROOM_INVITE -> NotificationCompat.CATEGORY_SOCIAL
            LalaNotificationType.VIP,
            LalaNotificationType.SYSTEM -> NotificationCompat.CATEGORY_STATUS
        }

        val builder = NotificationCompat.Builder(appCtx, payload.type.channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(payload.title)
            .setContentText(payload.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(payload.body))
            .setPriority(LalaNotificationChannels.compatPriorityFor(payload.type))
            .setCategory(category)
            .setGroup(payload.type.groupKey)
            .setAutoCancel(payload.type != LalaNotificationType.CALL)
            .setContentIntent(pendingIntent)
            .setVisibility(
                if (payload.type == LalaNotificationType.CALL) NotificationCompat.VISIBILITY_PUBLIC
                else NotificationCompat.VISIBILITY_PRIVATE
            )
            .setWhen(payload.sentAtMillis)

        if (payload.type == LalaNotificationType.CALL) {
            val fullScreenIntent = IncomingCallActivity.createIntent(
                context = appCtx,
                callId = payload.callId ?: payload.eventId,
                callerName = payload.senderName ?: payload.title,
                callerAvatar = "",
                callType = payload.callType ?: "video"
            )
            val fullScreenPendingIntent = PendingIntent.getActivity(
                appCtx,
                notifId + 100,
                fullScreenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val acceptIntent = Intent(appCtx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                payload.writeToIntent(this)
                putExtra("lala_notif_type", "call")
                putExtra("lala_call_id", payload.callId ?: payload.eventId)
                putExtra("lala_call_action", "accept")
            }
            val declineIntent = Intent(appCtx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                payload.writeToIntent(this)
                putExtra("lala_notif_type", "call")
                putExtra("lala_call_id", payload.callId ?: payload.eventId)
                putExtra("lala_call_action", "reject")
            }
            val acceptPendingIntent = PendingIntent.getActivity(
                appCtx,
                notifId + 200,
                acceptIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val declinePendingIntent = PendingIntent.getActivity(
                appCtx,
                notifId + 300,
                declineIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            builder
                .setOngoing(true)
                .setTimeoutAfter(45_000L)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setFullScreenIntent(fullScreenPendingIntent, true)
                .addAction(0, "Accept", acceptPendingIntent)
                .addAction(0, "Decline", declinePendingIntent)
        }

        runCatching {
            NotificationManagerCompat.from(appCtx).notify(notifId, builder.build())
        }.onFailure { err ->
            Log.e(TAG, "Failed to post system notification (${payload.type.wireKey}): ${err.message}", err)
        }
    }

    fun cancelForConversation(context: Context, convId: String) {
        if (convId.isBlank()) return
        val id = ("msg:$convId".hashCode() and 0x7FFFFFFF).coerceAtLeast(1001)
        runCatching { NotificationManagerCompat.from(context.applicationContext).cancel(id) }
    }

    fun cancelForCall(context: Context, callId: String) {
        if (callId.isBlank()) return
        val id = ("call:$callId".hashCode() and 0x7FFFFFFF).coerceAtLeast(1001)
        runCatching { NotificationManagerCompat.from(context.applicationContext).cancel(id) }
    }
}

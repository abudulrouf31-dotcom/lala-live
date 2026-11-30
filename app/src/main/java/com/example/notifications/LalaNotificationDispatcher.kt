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

enum class NotificationDispatchOutcome {
    SUPPRESSED_ACTIVE_CONTEXT,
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
 * - Zero duplicate notifications via [NotificationDeduplicator]
 * - Zero noisy banners when viewing the exact same conversation/room in foreground
 * - Strict Android 13+ (`POST_NOTIFICATIONS`) runtime permission check before posting tray alerts
 * - Deterministic notification IDs and deep-link `PendingIntent` routing into [MainActivity]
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
        if (AppForegroundTracker.shouldSuppress(payload)) {
            return NotificationDispatchOutcome.SUPPRESSED_ACTIVE_CONTEXT
        }
        if (!deduplicator.shouldProcess(payload.dedupKey(), nowMillis)) {
            return NotificationDispatchOutcome.SKIPPED_DUPLICATE
        }

        if (isForeground) {
            AppForegroundTracker.emitForegroundNotification(payload)
            // Calls also surface in system tray with high priority if permission is granted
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
            LalaNotificationType.GIFT, LalaNotificationType.HOST_LIVE -> NotificationCompat.CATEGORY_SOCIAL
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
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setWhen(payload.sentAtMillis)

        if (payload.type == LalaNotificationType.CALL) {
            builder.setTimeoutAfter(45_000L)
            builder.setDefaults(NotificationCompat.DEFAULT_ALL)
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

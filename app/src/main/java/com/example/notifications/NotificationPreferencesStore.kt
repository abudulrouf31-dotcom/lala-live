package com.example.notifications

import android.content.Context

data class NotificationPreferences(
    val liveAlertsEnabled: Boolean = true,
    val messageAlertsEnabled: Boolean = true,
    val callAlertsEnabled: Boolean = true,
    val giftAlertsEnabled: Boolean = true,
    val systemAlertsEnabled: Boolean = true
) {
    fun isAllowed(type: LalaNotificationType): Boolean = when (type) {
        LalaNotificationType.HOST_LIVE,
        LalaNotificationType.ROOM_INVITE -> liveAlertsEnabled
        LalaNotificationType.MESSAGE -> messageAlertsEnabled
        LalaNotificationType.CALL -> callAlertsEnabled
        LalaNotificationType.GIFT -> giftAlertsEnabled
        LalaNotificationType.FOLLOWER,
        LalaNotificationType.VIP,
        LalaNotificationType.SYSTEM -> systemAlertsEnabled
    }
}

/**
 * Synchronous SharedPreferences-backed store for per-category push notification preferences
 * so both the Compose Settings UI and background [LalaFirebaseMessagingService] enforce mute
 * toggles reliably with zero latency.
 */
object NotificationPreferencesStore {
    private const val PREFS_NAME = "lala_notification_prefs"
    private const val KEY_LIVE = "live_alerts"
    private const val KEY_MESSAGE = "message_alerts"
    private const val KEY_CALL = "call_alerts"
    private const val KEY_GIFT = "gift_alerts"
    private const val KEY_SYSTEM = "system_alerts"

    fun load(context: Context): NotificationPreferences {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return NotificationPreferences(
            liveAlertsEnabled = prefs.getBoolean(KEY_LIVE, true),
            messageAlertsEnabled = prefs.getBoolean(KEY_MESSAGE, true),
            callAlertsEnabled = prefs.getBoolean(KEY_CALL, true),
            giftAlertsEnabled = prefs.getBoolean(KEY_GIFT, true),
            systemAlertsEnabled = prefs.getBoolean(KEY_SYSTEM, true)
        )
    }

    fun save(context: Context, value: NotificationPreferences) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_LIVE, value.liveAlertsEnabled)
            .putBoolean(KEY_MESSAGE, value.messageAlertsEnabled)
            .putBoolean(KEY_CALL, value.callAlertsEnabled)
            .putBoolean(KEY_GIFT, value.giftAlertsEnabled)
            .putBoolean(KEY_SYSTEM, value.systemAlertsEnabled)
            .apply()
    }

    fun isTypeEnabled(context: Context, type: LalaNotificationType): Boolean =
        load(context).isAllowed(type)
}

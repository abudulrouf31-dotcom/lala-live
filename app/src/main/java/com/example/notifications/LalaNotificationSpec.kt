package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * Strongly-typed notification categories for LALA LIVE FCM pushes across
 * foreground, background, and terminated app states.
 */
enum class LalaNotificationType(
    val wireKey: String,
    val channelId: String,
    val channelName: String,
    val channelDescription: String,
    val importance: Int,
    val groupKey: String
) {
    MESSAGE(
        wireKey = "message",
        channelId = "lala_messages",
        channelName = "Direct Messages",
        channelDescription = "Private chat messages, voice notes, photos, and videos.",
        importance = NotificationManager.IMPORTANCE_HIGH,
        groupKey = "com.example.group.MESSAGES"
    ),
    CALL(
        wireKey = "call",
        channelId = "lala_calls",
        channelName = "Audio & Video Calls",
        channelDescription = "Incoming 1-on-1 audio and video calls.",
        importance = NotificationManager.IMPORTANCE_HIGH,
        groupKey = "com.example.group.CALLS"
    ),
    GIFT(
        wireKey = "gift",
        channelId = "lala_gifts",
        channelName = "Gifts & Diamonds",
        channelDescription = "Luxury gifts and diamond rewards received.",
        importance = NotificationManager.IMPORTANCE_DEFAULT,
        groupKey = "com.example.group.GIFTS"
    ),
    HOST_LIVE(
        wireKey = "host_live",
        channelId = "lala_host_live",
        channelName = "Host Live Alerts",
        channelDescription = "Instant alerts when hosts you follow go live.",
        importance = NotificationManager.IMPORTANCE_HIGH,
        groupKey = "com.example.group.HOST_LIVE"
    ),
    FOLLOWER(
        wireKey = "new_follower",
        channelId = "lala_followers",
        channelName = "New Followers",
        channelDescription = "Alerts when someone starts following your profile.",
        importance = NotificationManager.IMPORTANCE_DEFAULT,
        groupKey = "com.example.group.FOLLOWERS"
    ),
    ROOM_INVITE(
        wireKey = "audio_room_invite",
        channelId = "lala_room_invites",
        channelName = "Room Invitations",
        channelDescription = "Audio party seat invitations and live room join invites.",
        importance = NotificationManager.IMPORTANCE_HIGH,
        groupKey = "com.example.group.ROOM_INVITES"
    ),
    VIP(
        wireKey = "vip_notification",
        channelId = "lala_vip",
        channelName = "VIP Membership",
        channelDescription = "VIP activations, renewals, upgrades, and expiration alerts.",
        importance = NotificationManager.IMPORTANCE_DEFAULT,
        groupKey = "com.example.group.VIP"
    ),
    SYSTEM(
        wireKey = "system",
        channelId = "lala_system",
        channelName = "System & Official",
        channelDescription = "Official admin announcements, security, verification, and account updates.",
        importance = NotificationManager.IMPORTANCE_DEFAULT,
        groupKey = "com.example.group.SYSTEM"
    );

    companion object {
        fun fromWire(raw: String?): LalaNotificationType {
            val normalized = raw?.trim()?.lowercase().orEmpty()
            return when (normalized) {
                "message", "chat", "dm", "voice_message" -> MESSAGE
                "call", "audio_call", "video_call", "incoming_call", "video_call_request", "call_request" -> CALL
                "gift", "diamond", "gift_received" -> GIFT
                "host_live", "live", "party_live", "go_live", "live_started" -> HOST_LIVE
                "new_follower", "follower", "follow", "new_follow" -> FOLLOWER
                "audio_room_invite", "room_invite", "seat_invite", "party_invite" -> ROOM_INVITE
                "vip", "vip_notification", "vip_activated", "vip_expired" -> VIP
                else -> SYSTEM
            }
        }
    }
}

/**
 * Normalized FCM push payload parsed from `RemoteMessage.data` + optional fallback notification block
 * or from cold-start launcher `Intent.extras` when tapped from a terminated state.
 */
data class LalaNotificationPayload(
    val eventId: String,
    val type: LalaNotificationType,
    val title: String,
    val body: String,
    val convId: String? = null,
    val roomId: String? = null,
    val callId: String? = null,
    val callType: String? = null,
    val senderUid: String? = null,
    val senderName: String? = null,
    val giftName: String? = null,
    val coinAmount: Long = 0L,
    val deepRoute: String? = null,
    val sentAtMillis: Long = System.currentTimeMillis()
) {
    /**
     * Deterministic notification ID so updates for the same call/event replace the existing tray item
     * instead of stacking duplicate banners.
     */
    fun stableNotificationId(): Int {
        val anchor = when (type) {
            LalaNotificationType.CALL -> "call:${callId ?: eventId}"
            LalaNotificationType.MESSAGE -> "msg:${convId ?: eventId}"
            LalaNotificationType.HOST_LIVE -> "live:${roomId ?: eventId}"
            LalaNotificationType.GIFT -> "gift:$eventId"
            LalaNotificationType.FOLLOWER -> "follow:${senderUid ?: eventId}"
            LalaNotificationType.ROOM_INVITE -> "invite:${roomId ?: eventId}"
            LalaNotificationType.VIP -> "vip:$eventId"
            LalaNotificationType.SYSTEM -> "sys:$eventId"
        }
        return (anchor.hashCode() and 0x7FFFFFFF).coerceAtLeast(1001)
    }

    fun dedupKey(): String {
        if (eventId.isNotBlank()) return "${type.wireKey}:$eventId"
        val target = convId ?: callId ?: roomId ?: senderUid ?: ""
        return "${type.wireKey}:$target:${title.take(40)}:${body.take(60)}"
    }

    fun writeToIntent(intent: Intent): Intent = intent.apply {
        putExtra(EXTRA_FROM_FCM_NOTIFICATION, true)
        putExtra(EXTRA_EVENT_ID, eventId)
        putExtra(EXTRA_TYPE, this@LalaNotificationPayload.type.wireKey)
        putExtra(EXTRA_TITLE, title)
        putExtra(EXTRA_BODY, body)
        if (!convId.isNullOrBlank()) putExtra(EXTRA_CONV_ID, convId)
        if (!roomId.isNullOrBlank()) putExtra(EXTRA_ROOM_ID, roomId)
        if (!callId.isNullOrBlank()) putExtra(EXTRA_CALL_ID, callId)
        if (!callType.isNullOrBlank()) putExtra(EXTRA_CALL_TYPE, callType)
        if (!senderUid.isNullOrBlank()) putExtra(EXTRA_SENDER_UID, senderUid)
        if (!senderName.isNullOrBlank()) putExtra(EXTRA_SENDER_NAME, senderName)
        if (!giftName.isNullOrBlank()) putExtra(EXTRA_GIFT_NAME, giftName)
        if (coinAmount > 0L) putExtra(EXTRA_COIN_AMOUNT, coinAmount)
        if (!deepRoute.isNullOrBlank()) putExtra(EXTRA_DEEP_ROUTE, deepRoute)
    }

    companion object {
        const val EXTRA_FROM_FCM_NOTIFICATION = "lala_from_fcm_notification"
        const val EXTRA_EVENT_ID = "eventId"
        const val EXTRA_TYPE = "type"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        const val EXTRA_CONV_ID = "convId"
        const val EXTRA_ROOM_ID = "roomId"
        const val EXTRA_CALL_ID = "callId"
        const val EXTRA_CALL_TYPE = "callType"
        const val EXTRA_SENDER_UID = "senderUid"
        const val EXTRA_SENDER_NAME = "senderName"
        const val EXTRA_GIFT_NAME = "giftName"
        const val EXTRA_COIN_AMOUNT = "coinAmount"
        const val EXTRA_DEEP_ROUTE = "deepRoute"

        fun fromDataMap(
            data: Map<String, String>,
            fallbackTitle: String? = null,
            fallbackBody: String? = null,
            messageId: String? = null
        ): LalaNotificationPayload? {
            val rawType = data["type"] ?: data["notifType"] ?: data["category"]
            val type = LalaNotificationType.fromWire(rawType)
            val title = (data["title"]?.takeIf { it.isNotBlank() }
                ?: fallbackTitle?.takeIf { it.isNotBlank() }
                ?: defaultTitleFor(type)).trim().take(120)
            val body = (data["body"]?.takeIf { it.isNotBlank() }
                ?: data["message"]?.takeIf { it.isNotBlank() }
                ?: fallbackBody?.takeIf { it.isNotBlank() }
                ?: "").trim().take(500)
            if (title.isBlank() && body.isBlank()) return null

            val eventId = data["eventId"]?.takeIf { it.isNotBlank() }
                ?: data["dedupKey"]?.takeIf { it.isNotBlank() }
                ?: messageId?.takeIf { it.isNotBlank() }
                ?: "${type.wireKey}_${data["convId"] ?: data["callId"] ?: data["roomId"] ?: System.currentTimeMillis()}"

            return LalaNotificationPayload(
                eventId = eventId,
                type = type,
                title = title,
                body = body.ifBlank { defaultBodyFor(type) },
                convId = data["convId"]?.takeIf { it.isNotBlank() },
                roomId = data["roomId"]?.takeIf { it.isNotBlank() },
                callId = data["callId"]?.takeIf { it.isNotBlank() },
                callType = data["callType"]?.takeIf { it.isNotBlank() },
                senderUid = data["senderUid"]?.takeIf { it.isNotBlank() },
                senderName = data["senderName"]?.takeIf { it.isNotBlank() },
                giftName = data["giftName"]?.takeIf { it.isNotBlank() },
                coinAmount = data["coinAmount"]?.toLongOrNull() ?: 0L,
                deepRoute = data["deepRoute"]?.takeIf { it.isNotBlank() },
                sentAtMillis = data["sentAtMillis"]?.toLongOrNull() ?: System.currentTimeMillis()
            )
        }

        /**
         * Parses a notification tap Intent — supports BOTH our custom `PendingIntent` extras AND
         * raw FCM terminated-state system-tray extras (where FCM injects the `data` map directly
         * onto the launcher Activity Intent).
         */
        fun fromLaunchIntent(intent: Intent?): LalaNotificationPayload? {
            val extras = intent?.extras ?: return null
            val hasCustomFlag = extras.getBoolean(EXTRA_FROM_FCM_NOTIFICATION, false)
            val hasFcmKeys = extras.containsKey(EXTRA_TYPE) ||
                extras.containsKey(EXTRA_CONV_ID) ||
                extras.containsKey(EXTRA_ROOM_ID) ||
                extras.containsKey(EXTRA_CALL_ID) ||
                extras.containsKey("google.message_id")
            if (!hasCustomFlag && !hasFcmKeys) return null

            val map = buildMap<String, String> {
                for (key in extras.keySet()) {
                    val value = extras.get(key)
                    if (value is String && value.isNotBlank()) {
                        put(key, value)
                    } else if (value is Number) {
                        put(key, value.toString())
                    }
                }
            }
            return fromDataMap(
                data = map,
                messageId = extras.getString("google.message_id")
            )
        }

        private fun defaultTitleFor(type: LalaNotificationType): String = when (type) {
            LalaNotificationType.MESSAGE -> "New Message"
            LalaNotificationType.CALL -> "Incoming Call"
            LalaNotificationType.GIFT -> "Gift Received"
            LalaNotificationType.HOST_LIVE -> "Host is Live Now"
            LalaNotificationType.FOLLOWER -> "New Follower"
            LalaNotificationType.ROOM_INVITE -> "Audio Room Invitation"
            LalaNotificationType.VIP -> "VIP Membership"
            LalaNotificationType.SYSTEM -> "LALA LIVE"
        }

        private fun defaultBodyFor(type: LalaNotificationType): String = when (type) {
            LalaNotificationType.MESSAGE -> "You received a new message."
            LalaNotificationType.CALL -> "Tap to answer call."
            LalaNotificationType.GIFT -> "Someone sent you a luxury gift."
            LalaNotificationType.HOST_LIVE -> "Tap to join the live stream."
            LalaNotificationType.FOLLOWER -> "Someone started following you on LALA LIVE."
            LalaNotificationType.ROOM_INVITE -> "You were invited to join a microphone seat."
            LalaNotificationType.VIP -> "Your VIP membership status has been updated."
            LalaNotificationType.SYSTEM -> "Open LALA LIVE to view details."
        }
    }
}

object LalaNotificationChannels {
    fun ensureCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        LalaNotificationType.entries.forEach { type ->
            val channel = NotificationChannel(type.channelId, type.channelName, type.importance).apply {
                description = type.channelDescription
                enableVibration(
                    type == LalaNotificationType.CALL ||
                        type == LalaNotificationType.MESSAGE ||
                        type == LalaNotificationType.HOST_LIVE ||
                        type == LalaNotificationType.ROOM_INVITE
                )
                setShowBadge(true)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                if (type == LalaNotificationType.CALL) {
                    val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    val audioAttrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    setSound(ringtoneUri, audioAttrs)
                }
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun compatPriorityFor(type: LalaNotificationType): Int = when (type) {
        LalaNotificationType.CALL -> NotificationCompat.PRIORITY_MAX
        LalaNotificationType.MESSAGE,
        LalaNotificationType.HOST_LIVE,
        LalaNotificationType.ROOM_INVITE -> NotificationCompat.PRIORITY_HIGH
        LalaNotificationType.GIFT,
        LalaNotificationType.FOLLOWER,
        LalaNotificationType.VIP,
        LalaNotificationType.SYSTEM -> NotificationCompat.PRIORITY_DEFAULT
    }
}

object NotificationPermissionHelper {
    fun requiresRuntimePermission(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt >= Build.VERSION_CODES.TIRAMISU

    fun hasNotificationPermission(context: Context): Boolean {
        if (!requiresRuntimePermission()) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }
}

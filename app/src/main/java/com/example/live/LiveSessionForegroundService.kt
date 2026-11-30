package com.example.live

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Android Foreground Service that keeps an active LALA LIVE broadcast or Audio Party session
 * alive smoothly when the user minimizes the live room, opens another screen, or switches apps.
 *
 * Strictly complies with Android 14+ (API 34–36) Foreground Service Type rules:
 * - Always binds MEDIA_PLAYBACK for live audio/room continuity.
 * - Dynamically adds CAMERA / MICROPHONE flags ONLY when the user is an active host/speaker
 *   AND the corresponding runtime permissions are already granted.
 */
class LiveSessionForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START, ACTION_UPDATE, null -> {
                val roomTitle = intent?.getStringExtra(EXTRA_ROOM_TITLE)?.ifBlank { "LALA LIVE Stage" } ?: "LALA LIVE Stage"
                val hostName = intent?.getStringExtra(EXTRA_HOST_NAME)?.ifBlank { "Live Host" } ?: "Live Host"
                val isHost = intent?.getBooleanExtra(EXTRA_IS_HOST, false) == true
                val isParty = intent?.getBooleanExtra(EXTRA_IS_PARTY, false) == true
                val cameraOn = intent?.getBooleanExtra(EXTRA_CAMERA_ON, false) == true
                val micMuted = intent?.getBooleanExtra(EXTRA_MIC_MUTED, false) == true
                val statusText = intent?.getStringExtra(EXTRA_STATUS_TEXT)?.trim().orEmpty()

                ensureChannel()
                val notification = buildNotification(roomTitle, hostName, isHost, isParty, micMuted, statusText)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val fgsType = resolveForegroundServiceType(isHost, cameraOn, micMuted)
                    try {
                        startForeground(NOTIFICATION_ID, notification, fgsType)
                    } catch (_: SecurityException) {
                        // Graceful fallback to mediaPlayback if OS revokes camera/mic while backgrounded
                        runCatching {
                            startForeground(
                                NOTIFICATION_ID,
                                notification,
                                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                            )
                        }
                    } catch (_: IllegalStateException) {
                        // Android 12+ ForegroundServiceStartNotAllowedException when app is already backgrounded
                        stopSelf()
                        return START_NOT_STICKY
                    }
                } else {
                    runCatching { startForeground(NOTIFICATION_ID, notification) }
                }
            }
        }
        return START_STICKY
    }

    private fun resolveForegroundServiceType(isHost: Boolean, cameraOn: Boolean, micMuted: Boolean): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        }
        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        val hasCameraPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val hasAudioPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

        if (isHost && cameraOn && hasCameraPerm) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        }
        if (isHost && !micMuted && hasAudioPerm) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        return type
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "LALA LIVE Active Broadcast",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps your live broadcast or voice party running while minimized."
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(
        roomTitle: String,
        hostName: String,
        isHost: Boolean,
        isParty: Boolean,
        micMuted: Boolean,
        statusText: String = ""
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_RESTORE_LIVE_ROOM, true)
        }
        val openPending = PendingIntent.getActivity(
            this,
            1001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val roleLabel = when {
            isHost && isParty -> "Hosting Audio Party"
            isHost -> "Live Broadcast Active"
            isParty -> "In Audio Party"
            else -> "Watching Live"
        }
        val micStatus = if (isHost) {
            if (micMuted) " • Mic Muted" else " • Mic Live"
        } else {
            ""
        }
        val subtitle = if (statusText.isNotBlank()) {
            "$statusText • Host: $hostName — Tap to return"
        } else {
            "Host: $hostName$micStatus — Tap to return to stage"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$roleLabel: $roomTitle")
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "lala_live_active_session"
        private const val NOTIFICATION_ID = 4201

        const val ACTION_START = "com.example.live.ACTION_START"
        const val ACTION_UPDATE = "com.example.live.ACTION_UPDATE"
        const val ACTION_STOP = "com.example.live.ACTION_STOP"

        const val EXTRA_ROOM_TITLE = "extra_room_title"
        const val EXTRA_HOST_NAME = "extra_host_name"
        const val EXTRA_IS_HOST = "extra_is_host"
        const val EXTRA_IS_PARTY = "extra_is_party"
        const val EXTRA_CAMERA_ON = "extra_camera_on"
        const val EXTRA_MIC_MUTED = "extra_mic_muted"
        const val EXTRA_STATUS_TEXT = "extra_status_text"
        const val EXTRA_RESTORE_LIVE_ROOM = "extra_restore_live_room"

        fun startOrUpdate(
            context: Context,
            roomTitle: String,
            hostName: String,
            isHost: Boolean,
            isParty: Boolean,
            cameraOn: Boolean,
            micMuted: Boolean,
            statusText: String = ""
        ) {
            runCatching {
                val intent = Intent(context, LiveSessionForegroundService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_ROOM_TITLE, roomTitle)
                    putExtra(EXTRA_HOST_NAME, hostName)
                    putExtra(EXTRA_IS_HOST, isHost)
                    putExtra(EXTRA_IS_PARTY, isParty)
                    putExtra(EXTRA_CAMERA_ON, cameraOn)
                    putExtra(EXTRA_MIC_MUTED, micMuted)
                    putExtra(EXTRA_STATUS_TEXT, statusText)
                }
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, LiveSessionForegroundService::class.java).apply {
                    action = ACTION_STOP
                }
                context.stopService(intent)
            }
        }
    }
}

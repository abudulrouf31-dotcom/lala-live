package com.example.calling

import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/**
 * Manages real Android looping ringtone & vibration for WhatsApp-style incoming 1v1 calls.
 * Guarantees immediate stop on accept, reject, end call, or 45-second timeout.
 */
object CallRingtoneController {
    private const val TAG = "CallRingtoneCtrl"
    private const val AUTO_TIMEOUT_MS = 45_000L

    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile
    private var activeRingtone: Ringtone? = null
    @Volatile
    private var activeVibrator: Vibrator? = null
    @Volatile
    private var activeCallId: String? = null
    private var timeoutRunnable: Runnable? = null

    fun startRinging(context: Context, callId: String, onTimeout: (() -> Unit)? = null) {
        if (activeCallId == callId && activeRingtone?.isPlaying == true) return
        stopRinging()
        activeCallId = callId
        val appCtx = context.applicationContext

        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val rt = RingtoneManager.getRingtone(appCtx, uri)
            if (rt != null) {
                rt.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    rt.isLooping = true
                }
                rt.play()
                activeRingtone = rt
            }
        }.onFailure { err ->
            Log.w(TAG, "Ringtone start notice: ${err.message}")
        }

        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                appCtx.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            activeVibrator = vibrator
            val pattern = longArrayOf(0L, 600L, 400L, 600L, 900L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        }.onFailure { err ->
            Log.w(TAG, "Vibrator start notice: ${err.message}")
        }

        val runnable = Runnable {
            stopRinging()
            onTimeout?.invoke()
        }
        timeoutRunnable = runnable
        mainHandler.postDelayed(runnable, AUTO_TIMEOUT_MS)
    }

    fun stopRinging() {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
        activeCallId = null
        runCatching { activeRingtone?.stop() }
        activeRingtone = null
        runCatching { activeVibrator?.cancel() }
        activeVibrator = null
    }
}

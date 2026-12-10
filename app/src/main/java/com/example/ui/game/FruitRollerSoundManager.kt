package com.example.ui.game

import android.media.AudioManager
import android.media.ToneGenerator

/**
 * Lightweight, zero-asset synthesized sound effect manager for Fruit Roller.
 * Respects the user's Sound ON/OFF toggle and releases hardware resources cleanly.
 */
class FruitRollerSoundManager {
    @Volatile
    var enabled: Boolean = true

    private var toneGenerator: ToneGenerator? = null

    private fun ensureTone(): ToneGenerator? {
        if (!enabled) return null
        return try {
            toneGenerator ?: ToneGenerator(AudioManager.STREAM_MUSIC, 65).also {
                toneGenerator = it
            }
        } catch (_: Exception) {
            null
        }
    }

    fun playChipDrop() {
        runCatching { ensureTone()?.startTone(ToneGenerator.TONE_PROP_BEEP, 45) }
    }

    fun playSpinTick() {
        runCatching { ensureTone()?.startTone(ToneGenerator.TONE_PROP_ACK, 26) }
    }

    fun playCountdownTick() {
        runCatching { ensureTone()?.startTone(ToneGenerator.TONE_DTMF_1, 35) }
    }

    fun playSpecialLuckTrigger() {
        runCatching { ensureTone()?.startTone(ToneGenerator.TONE_PROP_BEEP2, 180) }
    }

    fun playWinFanfare() {
        runCatching { ensureTone()?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 260) }
    }

    fun playError() {
        runCatching { ensureTone()?.startTone(ToneGenerator.TONE_PROP_NACK, 90) }
    }

    fun release() {
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }
}

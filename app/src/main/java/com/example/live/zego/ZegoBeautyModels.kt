package com.example.live.zego

import kotlin.math.roundToInt

/**
 * Curated real-time ZEGOCLOUD GPU Beauty Studio presets mapped directly to
 * `ZegoEffectsBeautyParam` (`smoothIntensity`, `whitenIntensity`, `rosyIntensity`, `sharpenIntensity`).
 */
enum class ZegoBeautyPreset(
    val key: String,
    val label: String,
    val smooth: Int,
    val whiten: Int,
    val rosy: Int,
    val sharpen: Int,
    val master: Int
) {
    OFF("off", "Off", smooth = 0, whiten = 0, rosy = 0, sharpen = 0, master = 0),
    NATURAL("natural", "Natural", smooth = 40, whiten = 30, rosy = 22, sharpen = 18, master = 75),
    SOFT_GLOW("soft_glow", "Soft Glow", smooth = 60, whiten = 48, rosy = 35, sharpen = 24, master = 85),
    STUDIO_GLAM("studio_glam", "Studio Glam", smooth = 78, whiten = 62, rosy = 45, sharpen = 32, master = 95),
    CLEAR("clear", "HD Clear", smooth = 28, whiten = 22, rosy = 15, sharpen = 45, master = 80),
    CUSTOM("custom", "Custom", smooth = 45, whiten = 35, rosy = 25, sharpen = 20, master = 80);

    companion object {
        fun fromKey(key: String?): ZegoBeautyPreset =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: NATURAL
    }
}

/**
 * Effective clamped (0..100) parameters passed directly into ZEGOCLOUD `ZegoEffectsBeautyParam`.
 */
data class EffectiveZegoBeautyParams(
    val active: Boolean,
    val smoothIntensity: Int,
    val whitenIntensity: Int,
    val rosyIntensity: Int,
    val sharpenIntensity: Int
)

/**
 * Persistent user beauty configuration for ZEGOCLOUD Express SDK (`enableEffectsBeauty` + `setEffectsBeautyParam`).
 * Saved in DataStore so pre-live preview and in-live adjustments persist across app restarts.
 */
data class ZegoBeautySettings(
    val enabled: Boolean = true,
    val smoothIntensity: Int = 45,
    val whitenIntensity: Int = 35,
    val rosyIntensity: Int = 25,
    val sharpenIntensity: Int = 20,
    val masterIntensity: Int = 80,
    val lowLightAuto: Boolean = true,
    val presetKey: String = ZegoBeautyPreset.NATURAL.key
) {
    fun clamped(): ZegoBeautySettings = copy(
        smoothIntensity = smoothIntensity.coerceIn(0, 100),
        whitenIntensity = whitenIntensity.coerceIn(0, 100),
        rosyIntensity = rosyIntensity.coerceIn(0, 100),
        sharpenIntensity = sharpenIntensity.coerceIn(0, 100),
        masterIntensity = masterIntensity.coerceIn(0, 100),
        presetKey = presetKey.ifBlank { ZegoBeautyPreset.CUSTOM.key }
    )

    fun withPreset(preset: ZegoBeautyPreset): ZegoBeautySettings {
        if (preset == ZegoBeautyPreset.OFF) {
            return copy(
                enabled = false,
                presetKey = ZegoBeautyPreset.OFF.key
            )
        }
        return copy(
            enabled = true,
            smoothIntensity = preset.smooth,
            whitenIntensity = preset.whiten,
            rosyIntensity = preset.rosy,
            sharpenIntensity = preset.sharpen,
            masterIntensity = preset.master,
            presetKey = preset.key
        ).clamped()
    }

    /**
     * Scales each individual beauty parameter by `masterIntensity` (0..100%) and clamps to Zego's 0..100 range.
     */
    fun toEffectiveParams(): EffectiveZegoBeautyParams {
        val safe = clamped()
        if (!safe.enabled || safe.masterIntensity <= 0) {
            return EffectiveZegoBeautyParams(
                active = false,
                smoothIntensity = 0,
                whitenIntensity = 0,
                rosyIntensity = 0,
                sharpenIntensity = 0
            )
        }
        val scale = safe.masterIntensity / 100f
        val effSmooth = (safe.smoothIntensity * scale).roundToInt().coerceIn(0, 100)
        val effWhiten = (safe.whitenIntensity * scale).roundToInt().coerceIn(0, 100)
        val effRosy = (safe.rosyIntensity * scale).roundToInt().coerceIn(0, 100)
        val effSharpen = (safe.sharpenIntensity * scale).roundToInt().coerceIn(0, 100)
        val hasEffect = (effSmooth + effWhiten + effRosy + effSharpen) > 0
        return EffectiveZegoBeautyParams(
            active = hasEffect,
            smoothIntensity = effSmooth,
            whitenIntensity = effWhiten,
            rosyIntensity = effRosy,
            sharpenIntensity = effSharpen
        )
    }

    val summaryLabel: String
        get() {
            val eff = toEffectiveParams()
            if (!eff.active) return "Off"
            val preset = ZegoBeautyPreset.fromKey(presetKey)
            return if (preset != ZegoBeautyPreset.CUSTOM && preset != ZegoBeautyPreset.OFF) {
                "${preset.label} ${masterIntensity}%"
            } else {
                "${masterIntensity}%"
            }
        }
}

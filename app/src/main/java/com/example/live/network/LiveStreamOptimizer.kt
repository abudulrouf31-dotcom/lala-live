package com.example.live.network

import com.example.data.live.NetworkQualityLevel

/**
 * Real-time upload/download quality telemetry emitted by ZEGOCLOUD Express SDK callbacks
 * (`onPublisherQualityUpdate`, `onPlayerQualityUpdate`, and `onNetworkQuality`).
 */
data class LiveStreamTelemetry(
    val uploadKbps: Double = 0.0,
    val uploadFps: Double = 0.0,
    val uploadRttMs: Int = 0,
    val uploadPacketLossPct: Double = 0.0,
    val isHardwareEncode: Boolean = true,
    val upstreamQuality: NetworkQualityLevel = NetworkQualityLevel.EXCELLENT,
    val downloadKbps: Double = 0.0,
    val downloadFps: Double = 0.0,
    val downloadDelayMs: Int = 0,
    val downloadPacketLossPct: Double = 0.0,
    val videoBreakRate: Double = 0.0,
    val isHardwareDecode: Boolean = true,
    val downstreamQuality: NetworkQualityLevel = NetworkQualityLevel.EXCELLENT,
    val autoQualityEnabled: Boolean = true,
    val userTargetPreset: String = VideoQualityLadder.HD_720P,
    val effectiveVideoPreset: String = VideoQualityLadder.HD_720P,
    val adaptiveNotice: String? = null,
    val lastUpdatedMillis: Long = 0L
) {
    val activePingMs: Int
        get() = if (uploadRttMs > 0) uploadRttMs else downloadDelayMs
}

/**
 * Ordered live broadcast resolution presets supported by ZEGOCLOUD Express SDK.
 */
object VideoQualityLadder {
    const val SD_360P = "SD 360p"
    const val SD_540P = "SD 540p"
    const val HD_720P = "HD 720p"
    const val FULL_HD_1080P = "Full HD 1080p"

    val orderedLowestToHighest: List<String> = listOf(
        SD_360P,
        SD_540P,
        HD_720P,
        FULL_HD_1080P
    )

    fun indexOf(preset: String): Int {
        val idx = orderedLowestToHighest.indexOfFirst { it.equals(preset.trim(), ignoreCase = true) }
        return if (idx >= 0) idx else orderedLowestToHighest.indexOf(HD_720P)
    }

    fun stepDown(currentPreset: String): String {
        val idx = indexOf(currentPreset)
        return orderedLowestToHighest[(idx - 1).coerceAtLeast(0)]
    }

    fun stepUp(currentPreset: String, maxTargetPreset: String): String {
        val idx = indexOf(currentPreset)
        val maxIdx = indexOf(maxTargetPreset)
        return orderedLowestToHighest[(idx + 1).coerceAtMost(maxIdx)]
    }
}

data class AdaptiveQualityDecision(
    val nextPreset: String,
    val changed: Boolean,
    val reason: String? = null
)

/**
 * Pure JVM hysteresis-protected adaptive video quality controller.
 *
 * - Downgrades promptly (after 2 consecutive poor telemetry samples) to prevent buffering,
 *   frame freezes, and upload stalls on weak cellular/Wi-Fi connections.
 * - Upgrades conservatively (after 5 consecutive strong samples) toward the broadcaster's
 *   preferred target preset (`userTargetPreset`), avoiding rapid resolution oscillation.
 */
class LiveStreamQualityOptimizer(
    private val downgradeThresholdSamples: Int = 2,
    private val upgradeThresholdSamples: Int = 5
) {
    private var consecutivePoorSamples = 0
    private var consecutiveGoodSamples = 0

    fun reset() {
        consecutivePoorSamples = 0
        consecutiveGoodSamples = 0
    }

    fun evaluate(
        autoEnabled: Boolean,
        currentPreset: String,
        userTargetPreset: String,
        qualityLevel: NetworkQualityLevel,
        rttMs: Int,
        packetLossPct: Double,
        sendFps: Double
    ): AdaptiveQualityDecision {
        if (!autoEnabled) {
            reset()
            return AdaptiveQualityDecision(nextPreset = userTargetPreset, changed = currentPreset != userTargetPreset)
        }

        val isSeverePoor = qualityLevel == NetworkQualityLevel.RECONNECTING ||
            rttMs >= 380 ||
            packetLossPct >= 8.0 ||
            (sendFps > 0.0 && sendFps < 10.0)

        val isModeratePoor = qualityLevel == NetworkQualityLevel.FAIR ||
            rttMs >= 260 ||
            packetLossPct >= 4.5

        val isStrong = (qualityLevel == NetworkQualityLevel.EXCELLENT || qualityLevel == NetworkQualityLevel.GOOD) &&
            rttMs in 0..130 &&
            packetLossPct < 1.5 &&
            (sendFps <= 0.0 || sendFps >= 18.0)

        return when {
            isSeverePoor || isModeratePoor -> {
                consecutiveGoodSamples = 0
                consecutivePoorSamples += if (isSeverePoor) 2 else 1
                if (consecutivePoorSamples >= downgradeThresholdSamples) {
                    val stepped = VideoQualityLadder.stepDown(currentPreset)
                    consecutivePoorSamples = 0
                    if (stepped != currentPreset) {
                        AdaptiveQualityDecision(
                            nextPreset = stepped,
                            changed = true,
                            reason = "Weak network detected — auto-adjusted to $stepped to keep stream smooth"
                        )
                    } else {
                        AdaptiveQualityDecision(
                            nextPreset = currentPreset,
                            changed = false,
                            reason = "Low-bandwidth protection active ($currentPreset)"
                        )
                    }
                } else {
                    AdaptiveQualityDecision(nextPreset = currentPreset, changed = false)
                }
            }

            isStrong -> {
                consecutivePoorSamples = 0
                val currentIdx = VideoQualityLadder.indexOf(currentPreset)
                val targetIdx = VideoQualityLadder.indexOf(userTargetPreset)
                if (currentIdx < targetIdx) {
                    consecutiveGoodSamples++
                    if (consecutiveGoodSamples >= upgradeThresholdSamples) {
                        val stepped = VideoQualityLadder.stepUp(currentPreset, userTargetPreset)
                        consecutiveGoodSamples = 0
                        AdaptiveQualityDecision(
                            nextPreset = stepped,
                            changed = stepped != currentPreset,
                            reason = if (stepped != currentPreset) "Network stabilized — restored quality to $stepped" else null
                        )
                    } else {
                        AdaptiveQualityDecision(nextPreset = currentPreset, changed = false)
                    }
                } else {
                    consecutiveGoodSamples = 0
                    AdaptiveQualityDecision(nextPreset = currentPreset, changed = false)
                }
            }

            else -> {
                consecutivePoorSamples = 0
                consecutiveGoodSamples = 0
                AdaptiveQualityDecision(nextPreset = currentPreset, changed = false)
            }
        }
    }
}

/**
 * Pure JVM reconnection & duplicate-live-room protection coordinator.
 *
 * Guarantees:
 * - Prevents duplicate `createLiveRoom` calls while a room creation is in flight or an active room exists.
 * - Computes bounded exponential backoff delays for ZEGOCLOUD + Firestore session recovery.
 * - Blocks automatic reconnection after explicit leave/end or host kick-out.
 */
class LiveReconnectCoordinator(
    private val maxAutoAttempts: Int = 5
) {
    private val backoffScheduleMs = longArrayOf(1_500L, 3_000L, 6_000L, 10_000L, 15_000L)

    @Volatile
    private var launchInFlight: Boolean = false

    @Volatile
    private var activeRoomId: String? = null

    @Volatile
    private var explicitExitRequested: Boolean = false

    private var attemptCount: Int = 0

    fun tryAcquireRoomLaunchLock(): Boolean {
        synchronized(this) {
            if (launchInFlight) return false
            launchInFlight = true
            return true
        }
    }

    fun releaseRoomLaunchLock() {
        synchronized(this) {
            launchInFlight = false
        }
    }

    fun markSessionActive(roomId: String) {
        synchronized(this) {
            activeRoomId = roomId
            explicitExitRequested = false
            attemptCount = 0
            launchInFlight = false
        }
    }

    fun markSessionConnected() {
        synchronized(this) {
            attemptCount = 0
        }
    }

    fun markExplicitExit() {
        synchronized(this) {
            explicitExitRequested = true
            activeRoomId = null
            attemptCount = 0
            launchInFlight = false
        }
    }

    fun currentProtectedRoomId(): String? = activeRoomId

    /**
     * Returns the next backoff delay in ms if automatic reconnection should run,
     * or `null` if the user explicitly exited, no room is active, or retries are exhausted.
     */
    fun nextReconnectDelayMs(resetBudgetOnNetworkReturn: Boolean = false): Long? {
        synchronized(this) {
            if (explicitExitRequested || activeRoomId.isNullOrBlank()) return null
            if (resetBudgetOnNetworkReturn) {
                attemptCount = 0
            }
            if (attemptCount >= maxAutoAttempts) return null
            val delay = backoffScheduleMs[attemptCount.coerceAtMost(backoffScheduleMs.lastIndex)]
            attemptCount++
            return delay
        }
    }

    fun currentAttempt(): Int = synchronized(this) { attemptCount }
}

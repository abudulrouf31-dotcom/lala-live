package com.example.live.network

import com.example.live.zego.ZegoConnectionState

/**
 * High-level stream recovery lifecycle surfaced to Live Room & Party Room UI.
 * Separates transient fluctuations and native SDK recovery from escalated session reconnects
 * so the user experiences smooth, non-alarming visual transitions instead of jarring error flashes.
 */
enum class ZegoRecoveryPhase(val label: String) {
    HEALTHY("Live"),
    NETWORK_FLUCTUATING("Weak Signal"),
    RECONNECTING_SDK("Reconnecting..."),
    RECONNECTING_SESSION("Restoring Stream..."),
    RECOVERED("Stream Restored"),
    NEEDS_MANUAL_RETRY("Connection Lost");

    val isRecovering: Boolean
        get() = this == RECONNECTING_SDK || this == RECONNECTING_SESSION
}

/**
 * Snapshot of current stream recovery state for smooth Compose rendering and telemetry.
 */
data class ZegoRecoverySnapshot(
    val phase: ZegoRecoveryPhase = ZegoRecoveryPhase.HEALTHY,
    val attempt: Int = 0,
    val maxAttempts: Int = 5,
    val retryCountdownSec: Int = 0,
    val statusMessage: String? = null,
    val reconnectingSinceMillis: Long = 0L,
    val recoveredAtMillis: Long = 0L
)

enum class StreamRecoveryAction {
    NONE,
    SOFT_REPUBLISH,
    SOFT_REPLAY,
    FULL_RECONNECT
}

/**
 * Pure JVM deterministic recovery coordinator for ZEGOCLOUD live broadcasts and viewers.
 *
 * Responsibilities:
 * 1. Protects ZEGOCLOUD's built-in fast socket reconnect (grace window) so brief Wi-Fi/5G blips
 *    recover seamlessly WITHOUT logging out of the room or flashing a black camera screen.
 * 2. Detects silent stream stalls (consecutive zero-throughput telemetry samples) and escalates
 *    progressively: soft stream refresh -> full session reconnect.
 * 3. Tracks bounded per-stream playback retry budgets (host, seated co-hosts, PK opponents).
 * 4. Tracks bounded token-renewal retries during network fluctuations.
 * 5. Classifies fatal configuration/auth errors vs transient network errors.
 */
class ZegoStreamRecoveryController(
    private val sdkReconnectGraceMs: Long = 6_000L,
    private val stallThresholdSamples: Int = 3,
    private val softRefreshCooldownMs: Long = 12_000L
) {
    private val playerRetryBackoffMs = longArrayOf(1_000L, 2_000L, 4_000L, 6_000L)
    private val tokenRenewalBackoffMs = longArrayOf(2_000L, 5_000L, 10_000L)

    private var sdkReconnectStartedAtMs: Long = 0L
    private var consecutivePublishStallSamples: Int = 0
    private var lastSoftRepublishAtMs: Long = 0L

    private val consecutivePlayStallByStream = mutableMapOf<String, Int>()
    private val lastSoftReplayAtByStream = mutableMapOf<String, Long>()
    private val playerRetryCountByStream = mutableMapOf<String, Int>()

    private var tokenRenewalAttemptCount: Int = 0
    private var wasActivelyPublishingInSession: Boolean = false

    companion object {
        /**
         * ZEGOCLOUD error codes caused by permanent credentials/config issues rather than
         * transient network fluctuations — retrying these in a loop only wastes battery.
         */
        private val NON_RECOVERABLE_CONFIG_ERRORS = setOf(
            1001004, // Invalid AppID
            1002050, // Token verification failed (invalid signature/secret)
            1002051, // Token format invalid
            1002052  // Token privilege denied
        )

        fun isRecoverableErrorCode(errorCode: Int): Boolean =
            errorCode == 0 || errorCode !in NON_RECOVERABLE_CONFIG_ERRORS

        fun friendlyReconnectMessage(
            phase: ZegoRecoveryPhase,
            attempt: Int,
            maxAttempts: Int,
            transportLabel: String? = null
        ): String? = when (phase) {
            ZegoRecoveryPhase.HEALTHY -> null
            ZegoRecoveryPhase.NETWORK_FLUCTUATING ->
                if (!transportLabel.isNullOrBlank()) {
                    "Network fluctuating on $transportLabel — stabilizing stream..."
                } else {
                    "Weak signal — stabilizing stream..."
                }
            ZegoRecoveryPhase.RECONNECTING_SDK ->
                if (!transportLabel.isNullOrBlank()) {
                    "Reconnecting smoothly on $transportLabel..."
                } else {
                    "Reconnecting stream smoothly..."
                }
            ZegoRecoveryPhase.RECONNECTING_SESSION ->
                if (attempt > 0) {
                    "Restoring live stream ($attempt/$maxAttempts)..."
                } else {
                    "Restoring live stream..."
                }
            ZegoRecoveryPhase.RECOVERED -> "Stream connection restored"
            ZegoRecoveryPhase.NEEDS_MANUAL_RETRY -> "Connection paused — tap Retry to resume"
        }
    }

    fun resetAll() = synchronized(this) {
        sdkReconnectStartedAtMs = 0L
        consecutivePublishStallSamples = 0
        lastSoftRepublishAtMs = 0L
        consecutivePlayStallByStream.clear()
        lastSoftReplayAtByStream.clear()
        playerRetryCountByStream.clear()
        tokenRenewalAttemptCount = 0
        wasActivelyPublishingInSession = false
    }

    fun markSdkReconnectingStarted(nowMs: Long = System.currentTimeMillis()) = synchronized(this) {
        if (sdkReconnectStartedAtMs == 0L) {
            sdkReconnectStartedAtMs = nowMs
        }
    }

    fun markSdkConnected() = synchronized(this) {
        sdkReconnectStartedAtMs = 0L
        consecutivePublishStallSamples = 0
        consecutivePlayStallByStream.clear()
        playerRetryCountByStream.clear()
        tokenRenewalAttemptCount = 0
    }

    fun markPublisherActive() = synchronized(this) {
        wasActivelyPublishingInSession = true
        consecutivePublishStallSamples = 0
    }

    fun wasPublishingBeforeFluctuation(): Boolean = synchronized(this) {
        wasActivelyPublishingInSession
    }

    /**
     * Returns true when ZEGOCLOUD's built-in fast reconnect is actively running within its
     * grace window, meaning callers should NOT forcefully logout/re-login and interrupt the
     * camera preview or native socket recovery.
     */
    fun shouldDeferToNativeSdkReconnect(
        connectionState: ZegoConnectionState,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean = synchronized(this) {
        if (connectionState != ZegoConnectionState.RECONNECTING) return false
        if (sdkReconnectStartedAtMs <= 0L) return false
        (nowMs - sdkReconnectStartedAtMs) < sdkReconnectGraceMs
    }

    fun remainingSdkGraceMs(nowMs: Long = System.currentTimeMillis()): Long = synchronized(this) {
        if (sdkReconnectStartedAtMs <= 0L) return 0L
        (sdkReconnectGraceMs - (nowMs - sdkReconnectStartedAtMs)).coerceAtLeast(0L)
    }

    /**
     * Evaluates publisher telemetry for silent stalls (e.g., carrier NAT drop or dead Wi-Fi interface
     * where OS still reports connected). Escalates from soft stream republish to full room reconnect.
     */
    fun recordPublisherTelemetry(
        uploadKbps: Double,
        uploadFps: Double,
        isVideoRoom: Boolean,
        cameraEnabled: Boolean,
        isPublishing: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): StreamRecoveryAction = synchronized(this) {
        if (!isPublishing) {
            consecutivePublishStallSamples = 0
            return StreamRecoveryAction.NONE
        }

        val stalled = if (isVideoRoom && cameraEnabled) {
            uploadKbps <= 1.0 && uploadFps <= 0.5
        } else {
            // Audio-only broadcast: 0 kbps reported consistently indicates stalled uplink
            uploadKbps <= 0.1 && uploadFps <= 0.0
        }

        if (!stalled) {
            consecutivePublishStallSamples = 0
            return StreamRecoveryAction.NONE
        }

        consecutivePublishStallSamples++
        if (consecutivePublishStallSamples < stallThresholdSamples) {
            return StreamRecoveryAction.NONE
        }

        consecutivePublishStallSamples = 0
        return if (lastSoftRepublishAtMs == 0L || (nowMs - lastSoftRepublishAtMs) >= softRefreshCooldownMs) {
            lastSoftRepublishAtMs = nowMs
            StreamRecoveryAction.SOFT_REPUBLISH
        } else {
            StreamRecoveryAction.FULL_RECONNECT
        }
    }

    /**
     * Evaluates viewer playback telemetry for a specific remote stream. Triggers a lightweight
     * stream replay before escalating to a room-level reconnect if the stream remains frozen.
     */
    fun recordPlayerTelemetry(
        streamId: String,
        downloadKbps: Double,
        downloadFps: Double,
        isVideoRoom: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): StreamRecoveryAction = synchronized(this) {
        if (streamId.isBlank()) return StreamRecoveryAction.NONE
        val stalled = if (isVideoRoom) {
            downloadKbps <= 1.0 && downloadFps <= 0.5
        } else {
            downloadKbps <= 0.1
        }
        if (!stalled) {
            consecutivePlayStallByStream.remove(streamId)
            return StreamRecoveryAction.NONE
        }

        val count = (consecutivePlayStallByStream[streamId] ?: 0) + 1
        consecutivePlayStallByStream[streamId] = count
        if (count < stallThresholdSamples) {
            return StreamRecoveryAction.NONE
        }

        consecutivePlayStallByStream[streamId] = 0
        val lastReplay = lastSoftReplayAtByStream[streamId] ?: 0L
        return if (lastReplay == 0L || (nowMs - lastReplay) >= softRefreshCooldownMs) {
            lastSoftReplayAtByStream[streamId] = nowMs
            StreamRecoveryAction.SOFT_REPLAY
        } else {
            StreamRecoveryAction.FULL_RECONNECT
        }
    }

    /**
     * Computes bounded exponential backoff delay for restarting a single dropped remote stream.
     * Returns null when the per-stream retry budget is exhausted.
     */
    fun nextPlayerRetryDelayMs(streamId: String): Long? = synchronized(this) {
        val count = playerRetryCountByStream[streamId] ?: 0
        if (count >= playerRetryBackoffMs.size) return null
        val delay = playerRetryBackoffMs[count]
        playerRetryCountByStream[streamId] = count + 1
        delay
    }

    fun markPlayerStreamHealthy(streamId: String) = synchronized(this) {
        playerRetryCountByStream.remove(streamId)
        consecutivePlayStallByStream.remove(streamId)
    }

    fun removePlayerStream(streamId: String) = synchronized(this) {
        playerRetryCountByStream.remove(streamId)
        consecutivePlayStallByStream.remove(streamId)
        lastSoftReplayAtByStream.remove(streamId)
    }

    /**
     * Computes bounded retry delay for `onRoomTokenWillExpire` renewal failures during brief
     * network fluctuations.
     */
    fun nextTokenRenewalRetryDelayMs(): Long? = synchronized(this) {
        if (tokenRenewalAttemptCount >= tokenRenewalBackoffMs.size) return null
        val delay = tokenRenewalBackoffMs[tokenRenewalAttemptCount]
        tokenRenewalAttemptCount++
        delay
    }

    fun markTokenRenewed() = synchronized(this) {
        tokenRenewalAttemptCount = 0
    }
}

package com.example.live.zego

import com.example.data.LiveRoom
import com.example.data.LiveRoomSeat
import com.example.data.live.ActiveSeatLock
import com.example.data.live.NetworkQualityLevel
import com.example.live.network.LiveStreamTelemetry
import com.example.live.network.ZegoRecoverySnapshot

enum class ZegoAuthMode {
    UNCONFIGURED,
    FIREBASE_FUNCTIONS,
    TOKEN_SERVER,
    APP_SIGN
}

/**
 * Client configuration for ZEGOCLOUD Express SDK.
 *
 * Production authentication modes (NEVER embeds ZEGO_SERVER_SECRET or ZEGO_APP_SIGN in release APK):
 * 1. Custom HTTPS Token04 Server (`ZEGO_APP_ID` + public HTTPS `ZEGO_TOKEN_SERVER_URL`).
 * 2. Firebase Cloud Function Token04 (`ZEGO_APP_ID` + `generateZegoToken` callable in asia-southeast1) — DEFAULT!
 * 3. Direct AppSign (`ZEGO_APP_ID` + 64-char hex `ZEGO_APP_SIGN`) — legacy/unit-test only.
 */
data class ZegoClientConfig(
    val appId: Long,
    val tokenServerUrl: String,
    val appSign: String = "",
    val enableFirebaseFunctionsAuth: Boolean = false
) {
    val authMode: ZegoAuthMode
        get() = resolveAuthMode(appId, tokenServerUrl, appSign, enableFirebaseFunctionsAuth)

    val usesTokenServer: Boolean
        get() = authMode == ZegoAuthMode.TOKEN_SERVER || authMode == ZegoAuthMode.FIREBASE_FUNCTIONS

    val usesFirebaseFunctionsToken: Boolean
        get() = authMode == ZegoAuthMode.FIREBASE_FUNCTIONS

    val usesAppSignAuth: Boolean
        get() = authMode == ZegoAuthMode.APP_SIGN

    val validationError: String?
        get() = validate(appId, tokenServerUrl, appSign, enableFirebaseFunctionsAuth)

    val isConfigured: Boolean
        get() = validationError == null

    companion object {
        private val APP_SIGN_HEX_REGEX = Regex("^[0-9a-fA-F]{64}$")

        private fun isPlaceholder(value: String): Boolean {
            val trimmed = value.trim()
            return trimmed.isBlank() || trimmed.equals("UNCONFIGURED", ignoreCase = true)
        }

        fun isValidAppSign(raw: String): Boolean {
            val cleaned = raw.trim()
            return !isPlaceholder(cleaned) && APP_SIGN_HEX_REGEX.matches(cleaned)
        }

        fun fromStrings(
            appIdRaw: String?,
            tokenServerUrlRaw: String?,
            appSignRaw: String? = null,
            enableFirebaseFunctionsAuth: Boolean = false
        ): ZegoClientConfig {
            val parsedId = appIdRaw?.trim()?.toLongOrNull() ?: 0L
            return ZegoClientConfig(
                appId = parsedId,
                tokenServerUrl = tokenServerUrlRaw?.trim().orEmpty(),
                appSign = appSignRaw?.trim().orEmpty(),
                enableFirebaseFunctionsAuth = enableFirebaseFunctionsAuth
            )
        }

        private fun isZegoConsoleWebSocketUrl(value: String): Boolean {
            val trimmed = value.trim()
            return trimmed.startsWith("wss://", ignoreCase = true) ||
                trimmed.startsWith("ws://", ignoreCase = true)
        }

        fun resolveAuthMode(
            appId: Long,
            tokenServerUrl: String,
            appSign: String = "",
            enableFirebaseFunctionsAuth: Boolean = false
        ): ZegoAuthMode {
            if (appId <= 0L) return ZegoAuthMode.UNCONFIGURED
            if (!isPlaceholder(tokenServerUrl) && validateTokenServerUrl(tokenServerUrl) == null) {
                return ZegoAuthMode.TOKEN_SERVER
            }
            if (enableFirebaseFunctionsAuth && (isPlaceholder(tokenServerUrl) || isZegoConsoleWebSocketUrl(tokenServerUrl))) {
                return ZegoAuthMode.FIREBASE_FUNCTIONS
            }
            if (isValidAppSign(appSign) && (isPlaceholder(tokenServerUrl) || isZegoConsoleWebSocketUrl(tokenServerUrl))) {
                return ZegoAuthMode.APP_SIGN
            }
            return ZegoAuthMode.UNCONFIGURED
        }

        fun validate(
            appId: Long,
            tokenServerUrl: String,
            appSign: String = "",
            enableFirebaseFunctionsAuth: Boolean = false
        ): String? {
            if (appId <= 0L) {
                return "ZEGO_APP_ID is not set in AI Studio Secrets."
            }
            if (!isPlaceholder(tokenServerUrl) && validateTokenServerUrl(tokenServerUrl) == null) {
                return null
            }
            if (enableFirebaseFunctionsAuth && (isPlaceholder(tokenServerUrl) || isZegoConsoleWebSocketUrl(tokenServerUrl))) {
                return null
            }
            if (isValidAppSign(appSign) && (isPlaceholder(tokenServerUrl) || isZegoConsoleWebSocketUrl(tokenServerUrl))) {
                return null
            }
            if (!isPlaceholder(tokenServerUrl)) {
                return validateTokenServerUrl(tokenServerUrl)
            }
            if (!isPlaceholder(appSign)) {
                return "ZEGO_APP_SIGN must be a valid 64-character hex string from the ZEGOCLOUD Console."
            }
            return "Set ZEGO_APP_ID and configure server-side Token04 (Firebase Functions or ZEGO_TOKEN_SERVER_URL) to enable live audio/video."
        }

        private fun validateTokenServerUrl(tokenServerUrl: String): String? {
            val url = tokenServerUrl.trim()
            if (url.isBlank()) {
                return "ZEGO_TOKEN_SERVER_URL is not set in AI Studio Secrets."
            }
            if (!url.startsWith("https://", ignoreCase = true)) {
                return "ZEGO_TOKEN_SERVER_URL must use HTTPS (TLS) in production."
            }
            val host = extractHost(url).lowercase()
            if (host.isBlank() || isBlockedLocalOrPrivateHost(host)) {
                return "ZEGO_TOKEN_SERVER_URL must point to a public HTTPS host, not localhost or a private IP."
            }
            return null
        }

        private fun extractHost(url: String): String {
            val withoutScheme = url.substringAfter("://", "")
            val authority = withoutScheme.substringBefore("/").substringBefore("?").substringBefore("#")
            val hostPort = authority.substringAfter("@")
            return hostPort.substringBefore(":")
        }

        private fun isBlockedLocalOrPrivateHost(host: String): Boolean {
            if (host == "localhost" || host == "127.0.0.1" || host == "0.0.0.0" || host == "::1" || host == "10.0.2.2") {
                return true
            }
            if (host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("169.254.")) {
                return true
            }
            if (host.startsWith("172.")) {
                val second = host.removePrefix("172.").substringBefore(".").toIntOrNull()
                if (second != null && second in 16..31) return true
            }
            return false
        }
    }
}

enum class ZegoStreamRole(val apiValue: String, val canPublish: Boolean) {
    HOST("host", true),
    COHOST_SEATED("cohost", true),
    AUDIENCE("audience", false)
}

enum class ZegoConnectionState(val label: String) {
    UNCONFIGURED("RTC Setup Pending"),
    IDLE("Ready"),
    FETCHING_TOKEN("Authenticating RTC"),
    CONNECTING("Connecting RTC"),
    CONNECTED("RTC Live"),
    RECONNECTING("Reconnecting RTC"),
    DISCONNECTED("RTC Disconnected"),
    ERROR("RTC Error")
}

data class ZegoRemoteStreamInfo(
    val streamId: String,
    val userId: String,
    val userName: String,
    val isHostStream: Boolean,
    val playing: Boolean = false
)

data class ZegoSessionUiState(
    val isConfigured: Boolean = false,
    val configurationNotice: String? = null,
    val connectionState: ZegoConnectionState = ZegoConnectionState.UNCONFIGURED,
    val activeRoomId: String? = null,
    val role: ZegoStreamRole = ZegoStreamRole.AUDIENCE,
    val isVideoRoom: Boolean = false,
    val isPublishing: Boolean = false,
    val localStreamId: String? = null,
    val cameraEnabled: Boolean = true,
    val useFrontCamera: Boolean = true,
    val micMuted: Boolean = false,
    val speakerRouteEnabled: Boolean = true,
    val micCaptureVolume: Int = 110,
    val roomPlayVolume: Int = 110,
    val ansEnabled: Boolean = true,
    val aecEnabled: Boolean = true,
    val agcEnabled: Boolean = true,
    val voiceReverbPreset: String = "Natural",
    val videoQualityPreset: String = "HD 720p",
    val audioQualityPreset: String = "HD Voice",
    val soundLevelByUid: Map<String, Float> = emptyMap(),
    val remoteStreams: List<ZegoRemoteStreamInfo> = emptyList(),
    val networkQuality: NetworkQualityLevel = NetworkQualityLevel.EXCELLENT,
    val beautySettings: ZegoBeautySettings = ZegoBeautySettings(),
    val effectsEnvReady: Boolean = false,
    val telemetry: LiveStreamTelemetry = LiveStreamTelemetry(),
    val recovery: ZegoRecoverySnapshot = ZegoRecoverySnapshot(),
    val autoReconnectAttempt: Int = 0,
    val isPreLivePreviewActive: Boolean = false,
    val lastError: String? = null
) {
    val primaryRemoteVideoStream: ZegoRemoteStreamInfo?
        get() = remoteStreams.firstOrNull { it.isHostStream } ?: remoteStreams.firstOrNull()

    fun remoteStreamForUser(uid: String?): ZegoRemoteStreamInfo? {
        if (uid.isNullOrBlank()) return null
        return remoteStreams.firstOrNull { it.userId == uid }
    }

    fun soundLevelForUser(uid: String?): Float {
        if (uid.isNullOrBlank()) return 0f
        return soundLevelByUid[uid] ?: 0f
    }
}

/**
 * Deterministic, sanitized Zego stream naming tied directly to Firestore room & user IDs.
 */
object ZegoStreamNaming {
    private val UNSAFE_CHARS = Regex("[^a-zA-Z0-9_-]")

    fun sanitizeToken(raw: String, maxLen: Int = 24): String {
        val cleaned = UNSAFE_CHARS.replace(raw.trim(), "")
        return cleaned.take(maxLen).ifBlank { "user" }
    }

    fun streamIdFor(roomId: String, uid: String, isHost: Boolean): String {
        val safeRoom = sanitizeToken(roomId, 28)
        val safeUid = sanitizeToken(uid, 24)
        val kind = if (isHost) "host" else "u"
        return "lala_${safeRoom}_${kind}_${safeUid}"
    }

    fun isHostStreamId(streamId: String): Boolean = streamId.contains("_host_")

    fun parseOwnerUidPrefix(streamId: String): String? {
        val hostMarker = "_host_"
        val userMarker = "_u_"
        return when {
            streamId.contains(hostMarker) -> streamId.substringAfterLast(hostMarker).ifBlank { null }
            streamId.contains(userMarker) -> streamId.substringAfterLast(userMarker).ifBlank { null }
            else -> null
        }
    }
}

/**
 * Pure JVM planner synchronizing Phase 3's atomic single-seat lock (`ONE USER = ONE ACTIVE SEAT`)
 * and host mute state with Phase 4's ZEGOCLOUD publish/mute lifecycle.
 */
sealed interface ZegoSeatSyncCommand {
    data object NoOp : ZegoSeatSyncCommand
    data class UpgradeAndPublish(
        val roomId: String,
        val enableVideo: Boolean,
        val micMuted: Boolean
    ) : ZegoSeatSyncCommand

    data class DowngradeStopPublish(val roomId: String) : ZegoSeatSyncCommand
    data class ApplyMicMute(val muted: Boolean, val forcedByHost: Boolean) : ZegoSeatSyncCommand
    data class ApplyVideoToggle(val enabled: Boolean) : ZegoSeatSyncCommand
}

object ZegoSeatAudioSyncPlanner {
    /**
     * Computes exact Zego actions required when room seats or seat locks change.
     * - Hosts retain HOST publish authority regardless of seat transitions.
     * - Non-host users ONLY publish while occupying an active seat in the connected room.
     * - If the user is kicked, leaves their seat, or loses their atomic lock, publishing stops immediately.
     * - If the host mutes a seated user (`seat.hostMuted == true`), local microphone mute is enforced immediately.
     */
    fun plan(
        room: LiveRoom?,
        currentUid: String,
        seats: List<LiveRoomSeat>,
        activeSeatLock: ActiveSeatLock?,
        zegoState: ZegoSessionUiState
    ): List<ZegoSeatSyncCommand> {
        if (room == null || !zegoState.isConfigured || zegoState.activeRoomId != room.id) {
            return emptyList()
        }
        if (zegoState.connectionState != ZegoConnectionState.CONNECTED &&
            zegoState.connectionState != ZegoConnectionState.RECONNECTING
        ) {
            return emptyList()
        }

        val isHost = room.hostUid == currentUid
        val mySeat = seats.firstOrNull { it.occupantUid == currentUid }
        val lockMatchesRoom = activeSeatLock == null || activeSeatLock.roomId == room.id
        val isSeatedHere = mySeat != null && lockMatchesRoom

        if (isHost) {
            val commands = mutableListOf<ZegoSeatSyncCommand>()
            if (mySeat != null && mySeat.muted != zegoState.micMuted) {
                commands += ZegoSeatSyncCommand.ApplyMicMute(
                    muted = mySeat.muted,
                    forcedByHost = false
                )
            }
            return commands
        }

        // Non-host participant in an Audio Party, Video Party, or 4-person Video Live call
        if (mySeat != null && lockMatchesRoom) {
            val isVideoEnabledRoom = room.videoParty || room.roomType.equals("video", ignoreCase = true)
            val shouldPublishVideo = isVideoEnabledRoom && mySeat.videoEnabled
            val effectiveMute = mySeat.muted || mySeat.hostMuted
            val commands = mutableListOf<ZegoSeatSyncCommand>()
            if (!zegoState.isPublishing || zegoState.role != ZegoStreamRole.COHOST_SEATED) {
                commands += ZegoSeatSyncCommand.UpgradeAndPublish(
                    roomId = room.id,
                    enableVideo = shouldPublishVideo,
                    micMuted = effectiveMute
                )
            } else {
                if (effectiveMute != zegoState.micMuted) {
                    commands += ZegoSeatSyncCommand.ApplyMicMute(
                        muted = effectiveMute,
                        forcedByHost = mySeat.hostMuted
                    )
                }
                if (shouldPublishVideo != zegoState.cameraEnabled) {
                    commands += ZegoSeatSyncCommand.ApplyVideoToggle(enabled = shouldPublishVideo)
                }
            }
            return commands
        }

        // User is NOT seated (left seat, kicked by host, or moved to another room): stop publishing immediately!
        if (zegoState.isPublishing || zegoState.role == ZegoStreamRole.COHOST_SEATED) {
            return listOf(ZegoSeatSyncCommand.DowngradeStopPublish(roomId = room.id))
        }

        return emptyList()
    }
}

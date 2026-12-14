package com.example.live.zego

import android.app.Application
import android.util.Log
import android.view.TextureView
import com.example.BuildConfig
import com.example.data.live.NetworkQualityLevel
import com.example.live.network.LiveReconnectCoordinator
import com.example.live.network.LiveStreamQualityOptimizer
import com.example.live.network.LiveStreamTelemetry
import com.example.live.network.NetworkTransportType
import com.example.live.network.StreamRecoveryAction
import com.example.live.network.VideoQualityLadder
import com.example.live.network.ZegoRecoveryPhase
import com.example.live.network.ZegoRecoverySnapshot
import com.example.live.network.ZegoStreamRecoveryController
import im.zego.zegoexpress.ZegoExpressEngine
import im.zego.zegoexpress.ZegoMediaPlayer
import im.zego.zegoexpress.callback.IZegoEventHandler
import im.zego.zegoexpress.constants.ZegoAudioConfigPreset
import im.zego.zegoexpress.constants.ZegoLowlightEnhancementMode
import im.zego.zegoexpress.constants.ZegoNetworkMode
import im.zego.zegoexpress.constants.ZegoPlayerState
import im.zego.zegoexpress.constants.ZegoPublishChannel
import im.zego.zegoexpress.constants.ZegoPublisherState
import im.zego.zegoexpress.constants.ZegoReverbPreset
import im.zego.zegoexpress.constants.ZegoRoomStateChangedReason
import im.zego.zegoexpress.constants.ZegoScenario
import im.zego.zegoexpress.constants.ZegoStreamQualityLevel
import im.zego.zegoexpress.constants.ZegoTrafficControlMinVideoBitrateMode
import im.zego.zegoexpress.constants.ZegoTrafficControlProperty
import im.zego.zegoexpress.constants.ZegoUpdateType
import im.zego.zegoexpress.constants.ZegoVideoConfigPreset
import im.zego.zegoexpress.constants.ZegoVideoMirrorMode
import im.zego.zegoexpress.constants.ZegoViewMode
import im.zego.zegoexpress.entity.ZegoAudioConfig
import im.zego.zegoexpress.entity.ZegoCanvas
import im.zego.zegoexpress.entity.ZegoEffectsBeautyParam
import im.zego.zegoexpress.entity.ZegoEngineProfile
import im.zego.zegoexpress.entity.ZegoPlayStreamQuality
import im.zego.zegoexpress.entity.ZegoPublishStreamQuality
import im.zego.zegoexpress.entity.ZegoRoomConfig
import im.zego.zegoexpress.entity.ZegoStream
import im.zego.zegoexpress.entity.ZegoUser
import im.zego.zegoexpress.entity.ZegoVideoConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

/**
 * ZEGOCLOUD Express Video SDK controller for LALA LIVE.
 *
 * Key guarantees:
 * - Zero-Trust Server Token04 authentication via Firebase Cloud Function `generateZegoToken` (or custom HTTPS `ZEGO_TOKEN_SERVER_URL`).
 *   NEVER embeds ZEGO_SERVER_SECRET or ZEGO_APP_SIGN in the Android APK.
 * - Real built-in ZEGOCLOUD GPU Beauty Studio (`startEffectsEnv`, `enableEffectsBeauty`,
 *   `setEffectsBeautyParam`, `setLowlightEnhancement`) for BOTH pre-live preview and live broadcast.
 * - Hardware encoder/decoder + adaptive traffic control + upload/download telemetry + hysteresis quality optimizer.
 * - Deterministic `joinRoomAndAwaitPublish` so Live On ONLY marks a host LIVE after `ZegoPublisherState.PUBLISHING`.
 * - Strict Audio-only camera guard: Audio Live sessions NEVER activate the camera.
 * - Bounded exponential auto-reconnect & seamless recovery without creating duplicate live rooms.
 */
class ZegoExpressManager(
    private val application: Application,
    val config: ZegoClientConfig = ZegoClientConfig.fromStrings(
        appIdRaw = BuildConfig.ZEGO_APP_ID,
        tokenServerUrlRaw = BuildConfig.ZEGO_TOKEN_SERVER_URL,
        appSignRaw = null,
        enableFirebaseFunctionsAuth = true
    ),
    private val reconnectCoordinator: LiveReconnectCoordinator = LiveReconnectCoordinator(),
    private val recoveryController: ZegoStreamRecoveryController = ZegoStreamRecoveryController()
) {
    companion object {
        private const val TAG = "ZegoExpressManager"
        private const val RECOVERED_BADGE_HOLD_MS = 2_400L
        private const val PUBLISH_RECOVERY_WATCHDOG_MS = 5_000L
    }

    private data class ActiveSessionSpec(
        val roomId: String,
        val uid: String,
        val displayName: String,
        val role: ZegoStreamRole,
        val isVideoRoom: Boolean,
        val cameraEnabled: Boolean,
        val useFrontCamera: Boolean,
        val micMuted: Boolean
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val tokenClient = ZegoTokenClient(config)
    private val qualityOptimizer = LiveStreamQualityOptimizer()

    private var engine: ZegoExpressEngine? = null
    private var mediaPlayer: ZegoMediaPlayer? = null
    private var activeJoinJob: Job? = null
    private var reconnectJob: Job? = null
    private var sdkReconnectWatchdogJob: Job? = null
    private var publishRecoveryWatchdogJob: Job? = null
    private var tokenRenewalJob: Job? = null
    private var recoveryBadgeClearJob: Job? = null
    private var transportHandoffCheckJob: Job? = null
    private val playerRetryJobs = ConcurrentHashMap<String, Job>()

    private var localPreviewViewRef: WeakReference<TextureView>? = null
    private var isLocalPreviewStreaming: Boolean = false
    private val remoteVideoViews = ConcurrentHashMap<String, WeakReference<TextureView>>()
    private val activeRemoteBoundViews = ConcurrentHashMap<String, WeakReference<TextureView>>()

    private var effectsEnvInitialized: Boolean = false
    private var currentUid: String? = null
    private var currentDisplayName: String = "Creator"
    private var lastSessionSpec: ActiveSessionSpec? = null
    @Volatile
    private var activeZegoRoomId: String? = null
    @Volatile
    private var expectedHostStreamIdForRoom: String? = null
    @Volatile
    private var pendingPublishDeferred: CompletableDeferred<Result<String>>? = null
    @Volatile
    private var activePkOpponentStreamId: String? = null
    @Volatile
    private var activePkOpponentUid: String? = null
    @Volatile
    private var activePkOpponentName: String = "Opponent"
    @Volatile
    private var pkOpponentAudioMuted: Boolean = false
    private val playingStreamIds: MutableSet<String> =
        java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

    private val _state = MutableStateFlow(
        ZegoSessionUiState(
            isConfigured = config.isConfigured,
            configurationNotice = config.validationError,
            connectionState = if (config.isConfigured) {
                ZegoConnectionState.IDLE
            } else {
                ZegoConnectionState.UNCONFIGURED
            }
        )
    )
    val state: StateFlow<ZegoSessionUiState> = _state.asStateFlow()

    private val eventHandler = object : IZegoEventHandler() {
        override fun onRoomStateChanged(
            roomID: String?,
            reason: ZegoRoomStateChangedReason?,
            errorCode: Int,
            extendedData: JSONObject?
        ) {
            Log.d(TAG, "onRoomStateChanged room=$roomID reason=$reason code=$errorCode active=$activeZegoRoomId")
            val expectedRoomId = activeZegoRoomId
            if (!roomID.isNullOrBlank() && expectedRoomId != null && roomID != expectedRoomId) {
                Log.d(TAG, "Ignoring stale onRoomStateChanged for old room=$roomID (active=$expectedRoomId)")
                return
            }
            if (expectedRoomId == null &&
                reason != ZegoRoomStateChangedReason.LOGOUT &&
                reason != ZegoRoomStateChangedReason.LOGOUT_FAILED
            ) {
                Log.d(TAG, "Ignoring late onRoomStateChanged ($reason) after explicit leave")
                return
            }
            when (reason) {
                ZegoRoomStateChangedReason.LOGINING -> {
                    _state.update { it.copy(connectionState = ZegoConnectionState.CONNECTING, lastError = null) }
                }
                ZegoRoomStateChangedReason.LOGINED -> {
                    cancelRecoveryTimers()
                    reconnectCoordinator.markSessionConnected()
                    recoveryController.markSdkConnected()
                    val now = System.currentTimeMillis()
                    val wasRecovering = _state.value.recovery.phase != ZegoRecoveryPhase.HEALTHY
                    _state.update {
                        it.copy(
                            connectionState = ZegoConnectionState.CONNECTED,
                            networkQuality = NetworkQualityLevel.EXCELLENT,
                            autoReconnectAttempt = 0,
                            recovery = if (wasRecovering) {
                                ZegoRecoverySnapshot(
                                    phase = ZegoRecoveryPhase.RECOVERED,
                                    statusMessage = ZegoStreamRecoveryController.friendlyReconnectMessage(
                                        ZegoRecoveryPhase.RECOVERED, 0, 5
                                    ),
                                    recoveredAtMillis = now
                                )
                            } else {
                                ZegoRecoverySnapshot(phase = ZegoRecoveryPhase.HEALTHY)
                            },
                            lastError = null
                        )
                    }
                    if (wasRecovering) scheduleRecoveredClear(now)
                    applyBeautySettingsInternal(_state.value.beautySettings)
                }
                ZegoRoomStateChangedReason.RECONNECTING -> {
                    val now = System.currentTimeMillis()
                    recoveryController.markSdkReconnectingStarted(now)
                    _state.update { cur ->
                        val startedAt = cur.recovery.reconnectingSinceMillis.takeIf { it > 0L } ?: now
                        cur.copy(
                            connectionState = ZegoConnectionState.RECONNECTING,
                            networkQuality = NetworkQualityLevel.RECONNECTING,
                            recovery = ZegoRecoverySnapshot(
                                phase = ZegoRecoveryPhase.RECONNECTING_SDK,
                                attempt = cur.autoReconnectAttempt,
                                statusMessage = ZegoStreamRecoveryController.friendlyReconnectMessage(
                                    ZegoRecoveryPhase.RECONNECTING_SDK, cur.autoReconnectAttempt, 5
                                ),
                                reconnectingSinceMillis = startedAt
                            ),
                            telemetry = cur.telemetry.copy(
                                adaptiveNotice = "Network fluctuating — reconnecting stream..."
                            ),
                            lastError = null
                        )
                    }
                    if (!roomID.isNullOrBlank()) {
                        startSdkReconnectWatchdog(roomID)
                    }
                }
                ZegoRoomStateChangedReason.RECONNECTED -> {
                    cancelRecoveryTimers()
                    reconnectCoordinator.markSessionConnected()
                    recoveryController.markSdkConnected()
                    val now = System.currentTimeMillis()
                    _state.update {
                        it.copy(
                            connectionState = ZegoConnectionState.CONNECTED,
                            networkQuality = NetworkQualityLevel.GOOD,
                            autoReconnectAttempt = 0,
                            recovery = ZegoRecoverySnapshot(
                                phase = ZegoRecoveryPhase.RECOVERED,
                                statusMessage = ZegoStreamRecoveryController.friendlyReconnectMessage(
                                    ZegoRecoveryPhase.RECOVERED, 0, 5
                                ),
                                recoveredAtMillis = now
                            ),
                            telemetry = it.telemetry.copy(adaptiveNotice = null),
                            lastError = null
                        )
                    }
                    scheduleRecoveredClear(now)
                    rebindActiveSurfacesAfterReconnect()
                }
                ZegoRoomStateChangedReason.LOGIN_FAILED,
                ZegoRoomStateChangedReason.RECONNECT_FAILED -> {
                    sdkReconnectWatchdogJob?.cancel()
                    val recoverable = ZegoStreamRecoveryController.isRecoverableErrorCode(errorCode)
                    if (recoverable) {
                        _state.update { cur ->
                            val now = System.currentTimeMillis()
                            cur.copy(
                                connectionState = ZegoConnectionState.RECONNECTING,
                                networkQuality = NetworkQualityLevel.RECONNECTING,
                                recovery = cur.recovery.copy(
                                    phase = ZegoRecoveryPhase.RECONNECTING_SESSION,
                                    reconnectingSinceMillis = cur.recovery.reconnectingSinceMillis.takeIf { it > 0L } ?: now
                                ),
                                lastError = null
                            )
                        }
                        scheduleAutoReconnect(resetBudget = false)
                    } else {
                        _state.update {
                            it.copy(
                                connectionState = ZegoConnectionState.ERROR,
                                networkQuality = NetworkQualityLevel.RECONNECTING,
                                recovery = ZegoRecoverySnapshot(
                                    phase = ZegoRecoveryPhase.NEEDS_MANUAL_RETRY,
                                    statusMessage = "Stream auth issue (code $errorCode)"
                                ),
                                lastError = "RTC connection error (code $errorCode)"
                            )
                        }
                    }
                }
                ZegoRoomStateChangedReason.KICK_OUT -> {
                    cancelRecoveryTimers()
                    reconnectCoordinator.markExplicitExit()
                    recoveryController.resetAll()
                    _state.update {
                        it.copy(
                            connectionState = ZegoConnectionState.DISCONNECTED,
                            isPublishing = false,
                            autoReconnectAttempt = 0,
                            recovery = ZegoRecoverySnapshot(
                                phase = ZegoRecoveryPhase.NEEDS_MANUAL_RETRY,
                                statusMessage = "Disconnected from live room"
                            ),
                            lastError = "Disconnected from RTC room (code $errorCode)"
                        )
                    }
                }
                ZegoRoomStateChangedReason.LOGOUT,
                ZegoRoomStateChangedReason.LOGOUT_FAILED -> {
                    _state.update {
                        it.copy(
                            connectionState = ZegoConnectionState.IDLE,
                            isPublishing = false,
                            remoteStreams = emptyList(),
                            recovery = ZegoRecoverySnapshot(phase = ZegoRecoveryPhase.HEALTHY)
                        )
                    }
                }
                null -> Unit
            }
        }

        override fun onRoomTokenWillExpire(roomID: String?, remainTimeInSecond: Int) {
            if (!config.usesTokenServer) return
            val targetRoomId = roomID ?: _state.value.activeRoomId ?: return
            val role = _state.value.role
            val streamId = _state.value.localStreamId
            Log.d(TAG, "Token expiring in ${remainTimeInSecond}s for room=$targetRoomId; renewing...")
            tokenRenewalJob?.cancel()
            tokenRenewalJob = scope.launch {
                renewRoomTokenWithRetry(targetRoomId, role, streamId)
            }
        }

        override fun onRoomStreamUpdate(
            roomID: String?,
            updateType: ZegoUpdateType?,
            streamList: ArrayList<ZegoStream>?,
            extendedData: JSONObject?
        ) {
            val streams = streamList.orEmpty()
            if (streams.isEmpty()) return

            val expectedRoomId = activeZegoRoomId
            if (expectedRoomId == null || (!roomID.isNullOrBlank() && roomID != expectedRoomId)) {
                // Hard audio-leak guard: never play streams from an already-left or previous room
                streams.forEach { zStream ->
                    zStream.streamID?.let { sid ->
                        runCatching { engine?.stopPlayingStream(sid) }
                        playingStreamIds.remove(sid)
                    }
                }
                Log.d(TAG, "Blocked stale stream update for old room=$roomID (active=$expectedRoomId)")
                return
            }

            when (updateType) {
                ZegoUpdateType.ADD -> {
                    val addedInfos = streams.mapNotNull { zStream ->
                        val sid = zStream.streamID ?: return@mapNotNull null
                        val ownerId = zStream.user?.userID?.takeIf { it.isNotBlank() }
                            ?: ZegoStreamNaming.parseOwnerUidPrefix(sid)
                            ?: sid
                        if (ownerId == currentUid) return@mapNotNull null
                        val ownerName = zStream.user?.userName?.takeIf { it.isNotBlank() } ?: "Speaker"

                        val boundView = remoteVideoViews[sid]?.get()
                        startPlayingInternal(sid, boundView, forceRebind = true)

                        ZegoRemoteStreamInfo(
                            streamId = sid,
                            userId = ownerId,
                            userName = ownerName,
                            isHostStream = ZegoStreamNaming.isHostStreamId(sid),
                            playing = true
                        )
                    }
                    _state.update { current ->
                        val existingById = current.remoteStreams.associateBy { it.streamId }.toMutableMap()
                        addedInfos.forEach { existingById[it.streamId] = it }
                        current.copy(remoteStreams = existingById.values.toList())
                    }
                }
                ZegoUpdateType.DELETE -> {
                    val removedIds = streams.mapNotNull { it.streamID }.toSet()
                    removedIds.forEach { sid ->
                        playerRetryJobs.remove(sid)?.cancel()
                        recoveryController.removePlayerStream(sid)
                        runCatching { engine?.stopPlayingStream(sid) }
                        playingStreamIds.remove(sid)
                        remoteVideoViews.remove(sid)
                        activeRemoteBoundViews.remove(sid)
                    }
                    _state.update { current ->
                        current.copy(
                            remoteStreams = current.remoteStreams.filterNot { it.streamId in removedIds }
                        )
                    }
                }
                null -> Unit
            }
        }

        override fun onPublisherStateUpdate(
            streamID: String?,
            state: ZegoPublisherState?,
            errorCode: Int,
            extendedData: JSONObject?
        ) {
            val publishing = state == ZegoPublisherState.PUBLISHING && errorCode == 0
            val resolvedSid = streamID?.takeIf { it.isNotBlank() } ?: _state.value.localStreamId.orEmpty()
            val now = System.currentTimeMillis()
            val prevPhase = _state.value.recovery.phase
            val isMidBroadcastRequesting = state == ZegoPublisherState.PUBLISH_REQUESTING &&
                recoveryController.wasPublishingBeforeFluctuation() &&
                activeZegoRoomId != null

            if (publishing) {
                publishRecoveryWatchdogJob?.cancel()
                recoveryController.markPublisherActive()
            }

            _state.update { current ->
                val nextRecovery = when {
                    publishing && (prevPhase.isRecovering || prevPhase == ZegoRecoveryPhase.NETWORK_FLUCTUATING) ->
                        ZegoRecoverySnapshot(
                            phase = ZegoRecoveryPhase.RECOVERED,
                            statusMessage = ZegoStreamRecoveryController.friendlyReconnectMessage(
                                ZegoRecoveryPhase.RECOVERED, 0, 5
                            ),
                            recoveredAtMillis = now
                        )
                    publishing -> ZegoRecoverySnapshot(phase = ZegoRecoveryPhase.HEALTHY)
                    isMidBroadcastRequesting -> ZegoRecoverySnapshot(
                        phase = ZegoRecoveryPhase.RECONNECTING_SDK,
                        attempt = current.autoReconnectAttempt,
                        statusMessage = "Reconnecting broadcast stream...",
                        reconnectingSinceMillis = current.recovery.reconnectingSinceMillis.takeIf { it > 0L } ?: now
                    )
                    else -> current.recovery
                }
                current.copy(
                    isPublishing = publishing,
                    recovery = nextRecovery,
                    lastError = when {
                        publishing -> null
                        errorCode != 0 && !ZegoStreamRecoveryController.isRecoverableErrorCode(errorCode) ->
                            "Publish issue (code $errorCode)"
                        else -> current.lastError
                    }
                )
            }

            if (publishing && resolvedSid.isNotBlank()) {
                if (prevPhase.isRecovering || prevPhase == ZegoRecoveryPhase.NETWORK_FLUCTUATING) {
                    scheduleRecoveredClear(now)
                }
                pendingPublishDeferred?.complete(Result.success(resolvedSid))
                pendingPublishDeferred = null
            } else if (isMidBroadcastRequesting && resolvedSid.isNotBlank()) {
                startPublishRecoveryWatchdog(resolvedSid)
            } else if (errorCode != 0 && state == ZegoPublisherState.NO_PUBLISH) {
                pendingPublishDeferred?.complete(
                    Result.failure(IllegalStateException("Stream publish failed (code $errorCode)"))
                )
                pendingPublishDeferred = null
                if (_state.value.role.canPublish && activeZegoRoomId != null) {
                    if (ZegoStreamRecoveryController.isRecoverableErrorCode(errorCode)) {
                        if (_state.value.connectionState == ZegoConnectionState.CONNECTED) {
                            softRepublishCurrentStream()
                        } else {
                            scheduleAutoReconnect(resetBudget = false)
                        }
                    } else {
                        _state.update {
                            it.copy(
                                recovery = ZegoRecoverySnapshot(
                                    phase = ZegoRecoveryPhase.NEEDS_MANUAL_RETRY,
                                    statusMessage = "Broadcast publish rejected (code $errorCode)"
                                )
                            )
                        }
                    }
                }
            }
        }

        override fun onPlayerStateUpdate(
            streamID: String?,
            state: ZegoPlayerState?,
            errorCode: Int,
            extendedData: JSONObject?
        ) {
            val sid = streamID ?: return
            val isPlaying = state == ZegoPlayerState.PLAYING && errorCode == 0
            val now = System.currentTimeMillis()
            val curBefore = _state.value

            if (isPlaying) {
                playerRetryJobs.remove(sid)?.cancel()
                recoveryController.markPlayerStreamHealthy(sid)
            }

            _state.update { current ->
                val viewerRecovering = !current.role.canPublish &&
                    (current.recovery.phase.isRecovering || current.recovery.phase == ZegoRecoveryPhase.NETWORK_FLUCTUATING)
                val nextRecovery = when {
                    isPlaying && viewerRecovering -> ZegoRecoverySnapshot(
                        phase = ZegoRecoveryPhase.RECOVERED,
                        statusMessage = ZegoStreamRecoveryController.friendlyReconnectMessage(
                            ZegoRecoveryPhase.RECOVERED, 0, 5
                        ),
                        recoveredAtMillis = now
                    )
                    state == ZegoPlayerState.PLAY_REQUESTING &&
                        !current.role.canPublish &&
                        current.connectionState == ZegoConnectionState.CONNECTED &&
                        current.recovery.phase == ZegoRecoveryPhase.HEALTHY ->
                        ZegoRecoverySnapshot(
                            phase = ZegoRecoveryPhase.NETWORK_FLUCTUATING,
                            statusMessage = "Buffering — stabilizing live stream...",
                            reconnectingSinceMillis = now
                        )
                    else -> current.recovery
                }
                current.copy(
                    remoteStreams = current.remoteStreams.map {
                        if (it.streamId == sid) it.copy(playing = isPlaying) else it
                    },
                    recovery = nextRecovery
                )
            }

            if (isPlaying && !curBefore.role.canPublish &&
                (curBefore.recovery.phase.isRecovering || curBefore.recovery.phase == ZegoRecoveryPhase.NETWORK_FLUCTUATING)
            ) {
                scheduleRecoveredClear(now)
            }

            // Bounded exponential per-stream playback recovery if playback drops while connected
            if (errorCode != 0 && state == ZegoPlayerState.NO_PLAY && activeZegoRoomId != null && playingStreamIds.contains(sid)) {
                val retryDelayMs = recoveryController.nextPlayerRetryDelayMs(sid)
                if (retryDelayMs != null) {
                    Log.w(TAG, "Playback interrupted for stream=$sid code=$errorCode; retrying in ${retryDelayMs}ms")
                    playerRetryJobs.remove(sid)?.cancel()
                    playerRetryJobs[sid] = scope.launch {
                        delay(retryDelayMs)
                        if (activeZegoRoomId != null && playingStreamIds.contains(sid)) {
                            startPlayingInternal(sid, remoteVideoViews[sid]?.get(), forceRebind = true)
                        }
                    }
                } else if (ZegoStreamNaming.isHostStreamId(sid) && !_state.value.role.canPublish) {
                    Log.w(TAG, "Per-stream playback retries exhausted for host stream=$sid; refreshing session")
                    scheduleAutoReconnect(resetBudget = false)
                }
            }
        }

        override fun onPublisherQualityUpdate(streamID: String?, quality: ZegoPublishStreamQuality?) {
            val q = quality ?: return
            val mappedLevel = mapQuality(q.level)
            val lossPct = (q.packetLostRate * 100.0).coerceIn(0.0, 100.0)
            val now = System.currentTimeMillis()
            val cur = _state.value

            val decision = if (cur.isVideoRoom && cur.cameraEnabled && cur.isPublishing) {
                qualityOptimizer.evaluate(
                    autoEnabled = cur.telemetry.autoQualityEnabled,
                    currentPreset = cur.telemetry.effectiveVideoPreset,
                    userTargetPreset = cur.telemetry.userTargetPreset,
                    qualityLevel = mappedLevel,
                    rttMs = q.rtt,
                    packetLossPct = lossPct,
                    sendFps = q.videoSendFPS
                )
            } else {
                null
            }

            if (decision != null && decision.changed) {
                applyVideoConfigPresetInternal(decision.nextPreset)
            }

            val stallAction = if (cur.connectionState == ZegoConnectionState.CONNECTED) {
                recoveryController.recordPublisherTelemetry(
                    uploadKbps = q.videoKBPS.coerceAtLeast(0.0),
                    uploadFps = q.videoSendFPS.coerceAtLeast(0.0),
                    isVideoRoom = cur.isVideoRoom,
                    cameraEnabled = cur.cameraEnabled,
                    isPublishing = cur.isPublishing,
                    nowMs = now
                )
            } else {
                StreamRecoveryAction.NONE
            }

            _state.update { state ->
                val nextEffective = decision?.nextPreset ?: state.telemetry.effectiveVideoPreset
                val nextNotice = when {
                    decision?.reason != null -> decision.reason
                    mappedLevel == NetworkQualityLevel.EXCELLENT && nextEffective == state.telemetry.userTargetPreset -> null
                    else -> state.telemetry.adaptiveNotice
                }
                val nextRecovery = when {
                    state.connectionState == ZegoConnectionState.CONNECTED &&
                        (mappedLevel == NetworkQualityLevel.RECONNECTING || lossPct >= 10.0) &&
                        state.recovery.phase == ZegoRecoveryPhase.HEALTHY ->
                        ZegoRecoverySnapshot(
                            phase = ZegoRecoveryPhase.NETWORK_FLUCTUATING,
                            statusMessage = "Weak signal — stabilizing stream...",
                            reconnectingSinceMillis = now
                        )
                    state.connectionState == ZegoConnectionState.CONNECTED &&
                        (mappedLevel == NetworkQualityLevel.EXCELLENT || mappedLevel == NetworkQualityLevel.GOOD) &&
                        lossPct < 4.0 &&
                        state.recovery.phase == ZegoRecoveryPhase.NETWORK_FLUCTUATING ->
                        ZegoRecoverySnapshot(phase = ZegoRecoveryPhase.HEALTHY)
                    else -> state.recovery
                }
                state.copy(
                    networkQuality = mappedLevel,
                    videoQualityPreset = nextEffective,
                    recovery = nextRecovery,
                    telemetry = state.telemetry.copy(
                        uploadKbps = q.videoKBPS.coerceAtLeast(0.0),
                        uploadFps = q.videoSendFPS.coerceAtLeast(0.0),
                        uploadRttMs = q.rtt.coerceAtLeast(0),
                        uploadPacketLossPct = lossPct,
                        isHardwareEncode = q.isHardwareEncode,
                        upstreamQuality = mappedLevel,
                        effectiveVideoPreset = nextEffective,
                        adaptiveNotice = nextNotice,
                        lastUpdatedMillis = now
                    )
                )
            }

            when (stallAction) {
                StreamRecoveryAction.SOFT_REPUBLISH -> {
                    Log.w(TAG, "Detected silent publisher stall; performing soft republish")
                    softRepublishCurrentStream()
                }
                StreamRecoveryAction.FULL_RECONNECT -> {
                    Log.w(TAG, "Repeated publisher stall detected; escalating to session reconnect")
                    reconnectCurrentSession(resetRetryBudget = false)
                }
                else -> Unit
            }
        }

        override fun onPlayerQualityUpdate(streamID: String?, quality: ZegoPlayStreamQuality?) {
            val q = quality ?: return
            val sid = streamID.orEmpty()
            val mappedLevel = mapQuality(q.level)
            val lossPct = (q.packetLostRate * 100.0).coerceIn(0.0, 100.0)
            val now = System.currentTimeMillis()
            val cur = _state.value

            val playerStallAction = if (cur.connectionState == ZegoConnectionState.CONNECTED && sid.isNotBlank()) {
                recoveryController.recordPlayerTelemetry(
                    streamId = sid,
                    downloadKbps = q.videoKBPS.coerceAtLeast(0.0),
                    downloadFps = q.videoRenderFPS.coerceAtLeast(0.0),
                    isVideoRoom = cur.isVideoRoom,
                    nowMs = now
                )
            } else {
                StreamRecoveryAction.NONE
            }

            _state.update { state ->
                val effectiveNet = if (state.isPublishing) state.networkQuality else mappedLevel
                val playerNotice = when {
                    !state.isPublishing && (q.videoBreakRate >= 3.0 || lossPct >= 6.0 || q.delay >= 650) ->
                        "Weak connection — buffering protection active"
                    !state.isPublishing && mappedLevel == NetworkQualityLevel.EXCELLENT -> null
                    else -> state.telemetry.adaptiveNotice
                }
                val nextRecovery = when {
                    !state.isPublishing && state.connectionState == ZegoConnectionState.CONNECTED &&
                        (mappedLevel == NetworkQualityLevel.RECONNECTING || q.videoBreakRate >= 4.0 || lossPct >= 10.0) &&
                        state.recovery.phase == ZegoRecoveryPhase.HEALTHY ->
                        ZegoRecoverySnapshot(
                            phase = ZegoRecoveryPhase.NETWORK_FLUCTUATING,
                            statusMessage = "Weak signal — buffering protection active",
                            reconnectingSinceMillis = now
                        )
                    !state.isPublishing && state.connectionState == ZegoConnectionState.CONNECTED &&
                        (mappedLevel == NetworkQualityLevel.EXCELLENT || mappedLevel == NetworkQualityLevel.GOOD) &&
                        lossPct < 4.0 &&
                        state.recovery.phase == ZegoRecoveryPhase.NETWORK_FLUCTUATING ->
                        ZegoRecoverySnapshot(phase = ZegoRecoveryPhase.HEALTHY)
                    else -> state.recovery
                }
                state.copy(
                    networkQuality = effectiveNet,
                    recovery = nextRecovery,
                    telemetry = state.telemetry.copy(
                        downloadKbps = q.videoKBPS.coerceAtLeast(0.0),
                        downloadFps = q.videoRenderFPS.coerceAtLeast(0.0),
                        downloadDelayMs = q.delay.coerceAtLeast(0),
                        downloadPacketLossPct = lossPct,
                        videoBreakRate = q.videoBreakRate.coerceAtLeast(0.0),
                        isHardwareDecode = q.isHardwareDecode,
                        downstreamQuality = mappedLevel,
                        adaptiveNotice = playerNotice,
                        lastUpdatedMillis = now
                    )
                )
            }

            when (playerStallAction) {
                StreamRecoveryAction.SOFT_REPLAY -> {
                    if (activeZegoRoomId != null && sid.isNotBlank()) {
                        Log.w(TAG, "Detected silent playback stall for $sid; performing soft replay")
                        startPlayingInternal(sid, remoteVideoViews[sid]?.get(), forceRebind = true)
                    }
                }
                StreamRecoveryAction.FULL_RECONNECT -> {
                    if (activeZegoRoomId != null && !cur.role.canPublish) {
                        Log.w(TAG, "Repeated playback stall detected; escalating to session reconnect")
                        reconnectCurrentSession(resetRetryBudget = false)
                    }
                }
                else -> Unit
            }
        }

        override fun onNetworkModeChanged(mode: ZegoNetworkMode?) {
            Log.d(TAG, "onNetworkModeChanged mode=$mode")
            val activeRoom = activeZegoRoomId
            if (mode == ZegoNetworkMode.OFFLINE) {
                reconnectJob?.cancel()
                val now = System.currentTimeMillis()
                _state.update {
                    it.copy(
                        networkQuality = NetworkQualityLevel.RECONNECTING,
                        recovery = ZegoRecoverySnapshot(
                            phase = ZegoRecoveryPhase.RECONNECTING_SDK,
                            attempt = it.autoReconnectAttempt,
                            statusMessage = "Network offline — waiting to reconnect",
                            reconnectingSinceMillis = it.recovery.reconnectingSinceMillis.takeIf { ts -> ts > 0L } ?: now
                        ),
                        telemetry = it.telemetry.copy(adaptiveNotice = "Network offline — waiting to reconnect")
                    )
                }
            } else if (mode != null && activeRoom != null) {
                val cur = _state.value
                // If ZEGOCLOUD's built-in fast reconnect is already running within its grace window,
                // let it finish smoothly without logging out or interrupting the camera preview!
                if (recoveryController.shouldDeferToNativeSdkReconnect(cur.connectionState)) {
                    startSdkReconnectWatchdog(activeRoom)
                    return
                }
                if (cur.connectionState == ZegoConnectionState.ERROR ||
                    cur.connectionState == ZegoConnectionState.DISCONNECTED ||
                    cur.connectionState == ZegoConnectionState.RECONNECTING ||
                    cur.recovery.phase == ZegoRecoveryPhase.NEEDS_MANUAL_RETRY
                ) {
                    reconnectCurrentSession(resetRetryBudget = true)
                }
            }
        }

        override fun onNetworkQuality(
            userID: String?,
            upstreamQuality: ZegoStreamQualityLevel?,
            downstreamQuality: ZegoStreamQualityLevel?
        ) {
            // Empty userID represents the local user's network quality in Zego Express SDK
            if (!userID.isNullOrEmpty() && userID != currentUid) return
            val up = mapQuality(upstreamQuality)
            val down = mapQuality(downstreamQuality)
            val mapped = if (_state.value.isPublishing) up else down
            _state.update { cur ->
                cur.copy(
                    networkQuality = mapped,
                    telemetry = cur.telemetry.copy(
                        upstreamQuality = up,
                        downstreamQuality = down
                    )
                )
            }
        }

        override fun onCapturedSoundLevelUpdate(soundLevel: Float) {
            val uid = currentUid ?: return
            val normalized = if (_state.value.micMuted) 0f else (soundLevel / 100f).coerceIn(0f, 1f)
            _state.update { cur ->
                val prev = cur.soundLevelByUid[uid] ?: 0f
                val isSpeakingNow = normalized > 0.08f
                val wasSpeaking = prev > 0.08f
                if (!isSpeakingNow && !wasSpeaking) {
                    if (cur.soundLevelByUid.containsKey(uid)) {
                        cur.copy(soundLevelByUid = cur.soundLevelByUid - uid)
                    } else cur
                } else if (kotlin.math.abs(prev - normalized) < 0.03f && isSpeakingNow == wasSpeaking) {
                    cur
                } else {
                    val updated = cur.soundLevelByUid.toMutableMap()
                    if (isSpeakingNow) updated[uid] = normalized else updated.remove(uid)
                    cur.copy(soundLevelByUid = updated)
                }
            }
        }

        override fun onRemoteSoundLevelUpdate(soundLevels: HashMap<String, Float>?) {
            val incoming = soundLevels ?: emptyMap()
            _state.update { cur ->
                val localUid = currentUid
                val updated = mutableMapOf<String, Float>()
                // Preserve local captured sound level untouched by remote callbacks
                if (localUid != null) {
                    cur.soundLevelByUid[localUid]?.takeIf { it > 0.08f }?.let { updated[localUid] = it }
                }
                val streamOwnerLookup = cur.remoteStreams.associate { it.streamId to it.userId }
                incoming.forEach { (streamId, rawLevel) ->
                    val ownerUid = streamOwnerLookup[streamId]
                        ?: ZegoStreamNaming.parseOwnerUidPrefix(streamId)
                        ?: return@forEach
                    if (ownerUid == localUid) return@forEach
                    val norm = (rawLevel / 100f).coerceIn(0f, 1f)
                    if (norm > 0.08f) updated[ownerUid] = norm
                }
                if (updated == cur.soundLevelByUid) cur else cur.copy(soundLevelByUid = updated)
            }
        }
    }

    private fun ensureEngine(): ZegoExpressEngine? {
        if (!config.isConfigured) return null
        engine?.let { return it }
        return runCatching {
            val profile = ZegoEngineProfile().apply {
                appID = config.appId
                appSign = if (config.usesAppSignAuth) config.appSign else ""
                scenario = ZegoScenario.BROADCAST
                application = this@ZegoExpressManager.application
            }
            ZegoExpressEngine.createEngine(profile, eventHandler).also { created ->
                engine = created
                created.enableAudioCaptureDevice(true)
                created.muteMicrophone(false)
                created.muteSpeaker(false)
                created.setAudioRouteToSpeaker(true)
                val cur = _state.value

                // 1. Hardware acceleration & CPU/battery optimization
                runCatching { created.enableHardwareEncoder(true) }
                runCatching { created.enableHardwareDecoder(true) }

                // 2. Real-time adaptive traffic control to prevent video freeze & buffering on weak links
                runCatching {
                    val trafficMask = ZegoTrafficControlProperty.BASIC.value() or
                        ZegoTrafficControlProperty.ADAPTIVE_FPS.value() or
                        ZegoTrafficControlProperty.ADAPTIVE_RESOLUTION.value() or
                        ZegoTrafficControlProperty.ADAPTIVE_AUDIO_BITRATE.value()
                    created.enableTrafficControl(true, trafficMask)
                    created.setMinVideoBitrateForTrafficControl(
                        180,
                        ZegoTrafficControlMinVideoBitrateMode.ULTRA_LOW_FPS
                    )
                    created.setMinVideoFpsForTrafficControl(10, ZegoPublishChannel.MAIN)
                    created.setMinVideoResolutionForTrafficControl(360, 640, ZegoPublishChannel.MAIN)
                    created.enableCameraAdaptiveFPS(true, 15, 24, ZegoPublishChannel.MAIN)
                }

                // 3. Audio clarity defaults (48kHz stereo voice + ANS/AEC/AGC) & natural viewer orientation
                created.enableANS(cur.ansEnabled)
                created.enableAEC(cur.aecEnabled)
                created.enableAGC(cur.agcEnabled)
                created.setCaptureVolume(cur.micCaptureVolume.coerceIn(0, 200))
                created.setAudioConfig(ZegoAudioConfig(mapAudioPreset(cur.audioQualityPreset)))
                created.setVideoConfig(buildVideoConfig(cur.telemetry.effectiveVideoPreset))
                runCatching { created.setVideoMirrorMode(ZegoVideoMirrorMode.ONLY_PREVIEW_MIRROR) }

                // 4. Initialize ZEGOCLOUD GPU Beauty Studio environment BEFORE preview/publish
                runCatching {
                    created.startEffectsEnv()
                    effectsEnvInitialized = true
                    _state.update { it.copy(effectsEnvReady = true) }
                }.onFailure { beautyErr ->
                    effectsEnvInitialized = false
                    Log.w(TAG, "startEffectsEnv failed: ${beautyErr.message}")
                    _state.update { it.copy(effectsEnvReady = false) }
                }
                applyBeautySettingsInternal(cur.beautySettings)
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed to initialize ZegoExpressEngine: ${err.message}", err)
            _state.update {
                it.copy(
                    connectionState = ZegoConnectionState.ERROR,
                    lastError = "SDK init error: ${err.localizedMessage}"
                )
            }
        }.getOrNull()
    }

    /**
     * Real-time ZEGOCLOUD GPU Beauty filter application.
     * Works seamlessly BOTH during pre-live camera preview AND while actively broadcasting!
     */
    fun updateBeautySettings(settings: ZegoBeautySettings) {
        val clamped = settings.clamped()
        _state.update { it.copy(beautySettings = clamped) }
        applyBeautySettingsInternal(clamped)
    }

    private fun applyBeautySettingsInternal(settings: ZegoBeautySettings) {
        val zego = engine ?: return
        val clamped = settings.clamped()
        val effective = clamped.toEffectiveParams()
        runCatching {
            if (!effectsEnvInitialized) {
                zego.startEffectsEnv()
                effectsEnvInitialized = true
                _state.update { it.copy(effectsEnvReady = true) }
            }
            zego.enableEffectsBeauty(effective.active)
            val param = ZegoEffectsBeautyParam().apply {
                smoothIntensity = effective.smoothIntensity
                whitenIntensity = effective.whitenIntensity
                rosyIntensity = effective.rosyIntensity
                sharpenIntensity = effective.sharpenIntensity
            }
            zego.setEffectsBeautyParam(param)
            val lowLightMode = if (clamped.lowLightAuto) {
                ZegoLowlightEnhancementMode.AUTO
            } else {
                ZegoLowlightEnhancementMode.OFF
            }
            zego.setLowlightEnhancement(lowLightMode, ZegoPublishChannel.MAIN)
        }.onFailure { err ->
            Log.w(TAG, "applyBeautySettingsInternal failed: ${err.message}")
        }
    }

    /**
     * Starts real-time ZEGOCLOUD camera preview WITH live GPU beauty filters on the Go Live setup
     * screen before logging into any room.
     */
    fun bindPreLivePreview(textureView: TextureView, useFrontCamera: Boolean = _state.value.useFrontCamera) {
        if (!config.isConfigured) return
        val zego = ensureEngine() ?: return
        val sameViewAlreadyStreaming = isLocalPreviewStreaming && localPreviewViewRef?.get() === textureView
        localPreviewViewRef = WeakReference(textureView)
        _state.update { it.copy(useFrontCamera = useFrontCamera, isPreLivePreviewActive = true) }
        applyBeautySettingsInternal(_state.value.beautySettings)
        if (sameViewAlreadyStreaming) {
            runCatching { zego.useFrontCamera(useFrontCamera) }
            return
        }
        runCatching {
            zego.useFrontCamera(useFrontCamera)
            zego.enableCamera(true)
            val canvas = ZegoCanvas(textureView).apply { viewMode = ZegoViewMode.ASPECT_FILL }
            zego.startPreview(canvas)
            isLocalPreviewStreaming = true
        }.onFailure { err ->
            Log.w(TAG, "bindPreLivePreview failed: ${err.message}")
        }
    }

    /**
     * Stops pre-live camera preview cleanly when leaving Go Live setup WITHOUT starting a room.
     * If a room is already active, keeps preview/broadcast uninterrupted.
     */
    fun stopPreLivePreview(textureView: TextureView? = null) {
        if (textureView != null && localPreviewViewRef?.get() !== textureView) {
            return
        }
        _state.update { it.copy(isPreLivePreviewActive = false) }
        if (_state.value.activeRoomId != null) {
            // Live room is active — never stop preview/broadcast during transition!
            return
        }
        localPreviewViewRef = null
        isLocalPreviewStreaming = false
        runCatching {
            engine?.stopPreview()
            engine?.enableCamera(false)
        }
    }

    /**
     * Joins a room as a publishing host and suspends until ZEGOCLOUD actually confirms
     * `ZegoPublisherState.PUBLISHING` (or fails fast on auth/login/hardware/timeout error).
     * Guarantees the app NEVER marks a host LIVE before real streaming starts!
     */
    suspend fun joinRoomAndAwaitPublish(
        roomId: String,
        uid: String,
        displayName: String,
        isVideoRoom: Boolean,
        cameraEnabled: Boolean = isVideoRoom,
        useFrontCamera: Boolean = true,
        micMuted: Boolean = false,
        prefetchedToken: ZegoIssuedToken? = null,
        timeoutMillis: Long = 15_000L
    ): Result<String> {
        if (!config.isConfigured) {
            return Result.failure(
                IllegalStateException(config.validationError ?: "ZEGOCLOUD streaming is not configured.")
            )
        }
        val deferred = CompletableDeferred<Result<String>>()
        pendingPublishDeferred?.cancel()
        pendingPublishDeferred = deferred

        joinRoom(
            roomId = roomId,
            uid = uid,
            displayName = displayName,
            role = ZegoStreamRole.HOST,
            isVideoRoom = isVideoRoom,
            cameraEnabled = isVideoRoom && cameraEnabled,
            useFrontCamera = useFrontCamera,
            micMuted = micMuted,
            forceReconnect = true,
            prefetchedToken = prefetchedToken
        )

        val result = withTimeoutOrNull(timeoutMillis) { deferred.await() }
        if (pendingPublishDeferred === deferred) {
            pendingPublishDeferred = null
        }
        return result ?: run {
            leaveRoom()
            Result.failure(
                IllegalStateException(
                    _state.value.lastError ?: "Live stream timed out before publishing started. Please check your connection."
                )
            )
        }
    }

    /**
     * Joins a ZEGOCLOUD room using a fresh Token04 fetched from the authenticated server.
     * If already connected to the same room (e.g. restoring from MiniLivePlayerOverlay or PiP),
     * this is a safe no-op that keeps the live stream unbroken!
     */
    fun joinRoom(
        roomId: String,
        uid: String,
        displayName: String,
        role: ZegoStreamRole,
        isVideoRoom: Boolean,
        cameraEnabled: Boolean = isVideoRoom,
        useFrontCamera: Boolean = true,
        micMuted: Boolean = false,
        forceReconnect: Boolean = false,
        prefetchedToken: ZegoIssuedToken? = null,
        expectedHostStreamId: String? = null
    ) {
        val effectiveCameraEnabled = isVideoRoom && cameraEnabled
        currentUid = uid
        currentDisplayName = displayName.ifBlank { "Creator" }
        expectedHostStreamIdForRoom = expectedHostStreamId?.trim()?.takeIf { it.isNotBlank() }
        lastSessionSpec = ActiveSessionSpec(
            roomId = roomId,
            uid = uid,
            displayName = currentDisplayName,
            role = role,
            isVideoRoom = isVideoRoom,
            cameraEnabled = effectiveCameraEnabled,
            useFrontCamera = useFrontCamera,
            micMuted = micMuted
        )

        if (!config.isConfigured) {
            val errMsg = config.validationError ?: "ZEGOCLOUD is not configured."
            _state.update {
                it.copy(
                    isConfigured = false,
                    configurationNotice = errMsg,
                    connectionState = ZegoConnectionState.UNCONFIGURED,
                    activeRoomId = roomId,
                    role = role,
                    isVideoRoom = isVideoRoom,
                    cameraEnabled = effectiveCameraEnabled,
                    useFrontCamera = useFrontCamera,
                    micMuted = micMuted
                )
            }
            pendingPublishDeferred?.complete(Result.failure(IllegalStateException(errMsg)))
            pendingPublishDeferred = null
            return
        }

        // Preserve unbroken connection when restoring the exact same minimized/PiP room!
        val current = _state.value
        if (!forceReconnect &&
            current.activeRoomId == roomId &&
            (current.connectionState == ZegoConnectionState.CONNECTED ||
                current.connectionState == ZegoConnectionState.CONNECTING ||
                current.connectionState == ZegoConnectionState.RECONNECTING)
        ) {
            return
        }

        reconnectCoordinator.markSessionActive(roomId)
        reconnectJob?.cancel()
        activeJoinJob?.cancel()
        val previousRoomId = activeZegoRoomId ?: current.activeRoomId
        val isSwitchingRooms = previousRoomId != null && previousRoomId != roomId
        if (isSwitchingRooms) {
            cancelRecoveryTimers()
            recoveryController.resetAll()
        }
        if (previousRoomId != null && (isSwitchingRooms || forceReconnect)) {
            logoutBeforeSwitchOrReconnect(previousRoomId, isRoomSwitch = isSwitchingRooms)
        }
        activeZegoRoomId = roomId

        val targetStreamId = if (role.canPublish) {
            ZegoStreamNaming.streamIdFor(roomId, uid, isHost = role == ZegoStreamRole.HOST)
        } else {
            null
        }
        val now = System.currentTimeMillis()
        val attemptNum = reconnectCoordinator.currentAttempt()

        _state.update {
            it.copy(
                isConfigured = true,
                configurationNotice = null,
                connectionState = when {
                    forceReconnect -> ZegoConnectionState.RECONNECTING
                    config.usesTokenServer && prefetchedToken == null -> ZegoConnectionState.FETCHING_TOKEN
                    else -> ZegoConnectionState.CONNECTING
                },
                activeRoomId = roomId,
                role = role,
                isVideoRoom = isVideoRoom,
                isPublishing = false,
                localStreamId = targetStreamId,
                cameraEnabled = effectiveCameraEnabled,
                useFrontCamera = useFrontCamera,
                micMuted = micMuted,
                isPreLivePreviewActive = false,
                remoteStreams = if (forceReconnect) it.remoteStreams else emptyList(),
                recovery = if (forceReconnect) {
                    ZegoRecoverySnapshot(
                        phase = ZegoRecoveryPhase.RECONNECTING_SESSION,
                        attempt = attemptNum,
                        maxAttempts = 5,
                        statusMessage = ZegoStreamRecoveryController.friendlyReconnectMessage(
                            ZegoRecoveryPhase.RECONNECTING_SESSION,
                            attemptNum,
                            5
                        ),
                        reconnectingSinceMillis = it.recovery.reconnectingSinceMillis.takeIf { ts -> ts > 0L } ?: now
                    )
                } else {
                    ZegoRecoverySnapshot(phase = ZegoRecoveryPhase.HEALTHY)
                },
                lastError = null
            )
        }

        activeJoinJob = scope.launch {
            val zego = ensureEngine() ?: run {
                val initErr = _state.value.lastError ?: "Failed to initialize streaming engine."
                pendingPublishDeferred?.complete(Result.failure(IllegalStateException(initErr)))
                pendingPublishDeferred = null
                return@launch
            }
            if (config.usesTokenServer) {
                val tokenResult = if (prefetchedToken != null && prefetchedToken.token.startsWith("04")) {
                    Result.success(prefetchedToken)
                } else {
                    tokenClient.fetchRoomToken(
                        roomId = roomId,
                        role = role,
                        streamId = targetStreamId
                    )
                }
                tokenResult
                    .onFailure { err ->
                        val msg = err.message ?: "Unable to fetch live streaming token"
                        Log.w(TAG, "Token fetch failed for room=$roomId: $msg")
                        if (pendingPublishDeferred != null) {
                            _state.update {
                                it.copy(
                                    connectionState = ZegoConnectionState.ERROR,
                                    lastError = msg
                                )
                            }
                            pendingPublishDeferred?.complete(Result.failure(IllegalStateException(msg)))
                            pendingPublishDeferred = null
                        } else {
                            scheduleAutoReconnect(resetBudget = false, fallbackErrorMessage = msg)
                        }
                    }
                    .onSuccess { issued ->
                        loginRoomInternal(
                            zego = zego,
                            roomId = roomId,
                            uid = uid,
                            role = role,
                            isVideoRoom = isVideoRoom,
                            cameraEnabled = effectiveCameraEnabled,
                            useFrontCamera = useFrontCamera,
                            micMuted = micMuted,
                            targetStreamId = targetStreamId,
                            authToken = issued.token,
                            canPublishAllowed = issued.canPublish
                        )
                    }
            } else {
                // Legacy/unit-test AppSign mode (never enabled in production builds)
                loginRoomInternal(
                    zego = zego,
                    roomId = roomId,
                    uid = uid,
                    role = role,
                    isVideoRoom = isVideoRoom,
                    cameraEnabled = effectiveCameraEnabled,
                    useFrontCamera = useFrontCamera,
                    micMuted = micMuted,
                    targetStreamId = targetStreamId,
                    authToken = null,
                    canPublishAllowed = role.canPublish
                )
            }
        }
    }

    private fun loginRoomInternal(
        zego: ZegoExpressEngine,
        roomId: String,
        uid: String,
        role: ZegoStreamRole,
        isVideoRoom: Boolean,
        cameraEnabled: Boolean,
        useFrontCamera: Boolean,
        micMuted: Boolean,
        targetStreamId: String?,
        authToken: String?,
        canPublishAllowed: Boolean
    ) {
        _state.update {
            it.copy(
                connectionState = if (it.connectionState == ZegoConnectionState.RECONNECTING) {
                    ZegoConnectionState.RECONNECTING
                } else {
                    ZegoConnectionState.CONNECTING
                }
            )
        }
        val roomConfig = ZegoRoomConfig().apply {
            isUserStatusNotify = true
            if (!authToken.isNullOrBlank()) {
                token = authToken
            }
        }
        val zegoUser = ZegoUser(uid, currentDisplayName)
        zego.loginRoom(roomId, zegoUser, roomConfig) { errorCode, _ ->
            if (activeZegoRoomId != roomId) {
                // User already left or switched to another room while login was in flight
                runCatching { zego.logoutRoom(roomId) }
                Log.d(TAG, "Aborted late loginRoom callback for old room=$roomId (active=$activeZegoRoomId)")
                return@loginRoom
            }
            if (errorCode != 0) {
                Log.e(TAG, "loginRoom failed room=$roomId code=$errorCode")
                val readableError = when (errorCode) {
                    1002050, 1002051, 1002052 ->
                        "Zego token authentication failed ($errorCode): Verify ZEGO_APP_ID and server ZEGO_SERVER_SECRET."
                    1001004 ->
                        "Invalid ZEGO_APP_ID ($errorCode): Verify AppID in AI Studio Secrets."
                    else -> "Zego login failed (code $errorCode)"
                }
                val recoverable = ZegoStreamRecoveryController.isRecoverableErrorCode(errorCode)
                if (pendingPublishDeferred != null) {
                    _state.update {
                        it.copy(
                            connectionState = ZegoConnectionState.ERROR,
                            recovery = ZegoRecoverySnapshot(
                                phase = ZegoRecoveryPhase.NEEDS_MANUAL_RETRY,
                                statusMessage = readableError
                            ),
                            lastError = readableError
                        )
                    }
                    pendingPublishDeferred?.complete(Result.failure(IllegalStateException(readableError)))
                    pendingPublishDeferred = null
                } else if (recoverable) {
                    scheduleAutoReconnect(resetBudget = false, fallbackErrorMessage = readableError)
                } else {
                    _state.update {
                        it.copy(
                            connectionState = ZegoConnectionState.ERROR,
                            recovery = ZegoRecoverySnapshot(
                                phase = ZegoRecoveryPhase.NEEDS_MANUAL_RETRY,
                                statusMessage = readableError
                            ),
                            lastError = readableError
                        )
                    }
                }
            } else {
                val now = System.currentTimeMillis()
                val wasRecovering = _state.value.recovery.phase.isRecovering ||
                    _state.value.recovery.phase == ZegoRecoveryPhase.NEEDS_MANUAL_RETRY ||
                    _state.value.recovery.phase == ZegoRecoveryPhase.NETWORK_FLUCTUATING
                sdkReconnectWatchdogJob?.cancel()
                reconnectJob?.cancel()
                reconnectCoordinator.markSessionConnected()
                recoveryController.markSdkConnected()
                _state.update {
                    it.copy(
                        connectionState = ZegoConnectionState.CONNECTED,
                        networkQuality = NetworkQualityLevel.EXCELLENT,
                        autoReconnectAttempt = 0,
                        recovery = if (wasRecovering) {
                            ZegoRecoverySnapshot(
                                phase = ZegoRecoveryPhase.RECOVERED,
                                statusMessage = ZegoStreamRecoveryController.friendlyReconnectMessage(
                                    ZegoRecoveryPhase.RECOVERED, 0, 5
                                ),
                                recoveredAtMillis = now
                            )
                        } else {
                            ZegoRecoverySnapshot(phase = ZegoRecoveryPhase.HEALTHY)
                        },
                        telemetry = it.telemetry.copy(adaptiveNotice = null),
                        lastError = null
                    )
                }
                if (wasRecovering) {
                    scheduleRecoveredClear(now)
                }
                runCatching { zego.startSoundLevelMonitor(250) }
                if (isVideoRoom) {
                    applyBeautySettingsInternal(_state.value.beautySettings)
                }
                if (role.canPublish && canPublishAllowed && targetStreamId != null) {
                    startPublishingInternal(
                        streamId = targetStreamId,
                        enableVideo = isVideoRoom && cameraEnabled,
                        useFront = useFrontCamera,
                        micMuted = micMuted
                    )
                } else {
                    // Audience join: make sure camera & mic hardware are explicitly released
                    runCatching {
                        zego.stopPreview()
                        zego.enableCamera(false)
                        zego.muteMicrophone(true)
                        zego.mutePublishStreamAudio(true)
                        zego.mutePublishStreamVideo(true)
                        zego.enableAudioCaptureDevice(false)
                        zego.muteSpeaker(false)
                        zego.setAudioRouteToSpeaker(_state.value.speakerRouteEnabled)
                    }
                    isLocalPreviewStreaming = false
                    // Proactively pull host's deterministic streamId if onRoomStreamUpdate hasn't fired yet
                    val hostSid = expectedHostStreamIdForRoom
                    if (!hostSid.isNullOrBlank() && _state.value.remoteStreams.none { it.streamId == hostSid }) {
                        val boundView = remoteVideoViews[hostSid]?.get()
                        startPlayingInternal(hostSid, boundView, forceRebind = false)
                        val hostOwnerUid = ZegoStreamNaming.parseOwnerUidPrefix(hostSid) ?: hostSid
                        _state.update { cur ->
                            if (cur.remoteStreams.any { it.streamId == hostSid }) cur
                            else cur.copy(
                                remoteStreams = cur.remoteStreams + ZegoRemoteStreamInfo(
                                    streamId = hostSid,
                                    userId = hostOwnerUid,
                                    userName = "Host",
                                    isHostStream = true,
                                    playing = true
                                )
                            )
                        }
                    }
                }
                // Re-attach active cross-room PK opponent stream immediately once room login completes
                val pkSid = activePkOpponentStreamId
                val pkUid = activePkOpponentUid
                if (!pkSid.isNullOrBlank() && !pkUid.isNullOrBlank()) {
                    startPkOpponentStream(pkSid, pkUid, activePkOpponentName)
                }
            }
        }
    }

    /**
     * Triggers an immediate, safe session recovery into the existing live room when internet returns
     * or the user taps Retry. Respects ZEGOCLOUD's built-in fast reconnect grace window unless
     * `forceOverride = true` (explicit manual Retry), and never creates a duplicate room.
     */
    fun reconnectCurrentSession(
        resetRetryBudget: Boolean = false,
        forceOverride: Boolean = false
    ) {
        if (!config.isConfigured) return
        val spec = lastSessionSpec ?: return
        val cur = _state.value
        if (cur.activeRoomId == null) return

        // If ZEGOCLOUD's built-in socket reconnect is already underway within its grace window,
        // avoid tearing down the session unless the user explicitly tapped Retry.
        if (!forceOverride && recoveryController.shouldDeferToNativeSdkReconnect(cur.connectionState)) {
            startSdkReconnectWatchdog(spec.roomId)
            return
        }

        if (cur.connectionState == ZegoConnectionState.CONNECTED) {
            if (cur.role.canPublish && !cur.isPublishing) {
                softRepublishCurrentStream()
            } else {
                rebindActiveSurfacesAfterReconnect()
            }
            return
        }

        if (resetRetryBudget) {
            reconnectCoordinator.markSessionActive(spec.roomId)
        }
        sdkReconnectWatchdogJob?.cancel()
        reconnectJob?.cancel()
        joinRoom(
            roomId = spec.roomId,
            uid = spec.uid,
            displayName = spec.displayName,
            role = cur.role,
            isVideoRoom = cur.isVideoRoom,
            cameraEnabled = cur.cameraEnabled,
            useFrontCamera = cur.useFrontCamera,
            micMuted = cur.micMuted,
            forceReconnect = true
        )
    }

    /**
     * Called when the device smoothly hands off between Wi-Fi and Cellular (or vice versa)
     * during an active live broadcast. Gives ZEGOCLOUD's native socket a brief moment to migrate,
     * then verifies publishing/playback health without interrupting the camera preview.
     */
    fun onNetworkTransportSwitched(from: NetworkTransportType, to: NetworkTransportType) {
        if (!config.isConfigured) return
        val roomId = activeZegoRoomId ?: return
        val cur = _state.value
        val now = System.currentTimeMillis()
        Log.d(TAG, "Transport switched ${from.label} -> ${to.label} during room=$roomId (state=${cur.connectionState})")

        if (cur.connectionState == ZegoConnectionState.CONNECTED && cur.recovery.phase == ZegoRecoveryPhase.HEALTHY) {
            _state.update {
                it.copy(
                    recovery = ZegoRecoverySnapshot(
                        phase = ZegoRecoveryPhase.NETWORK_FLUCTUATING,
                        statusMessage = ZegoStreamRecoveryController.friendlyReconnectMessage(
                            ZegoRecoveryPhase.NETWORK_FLUCTUATING, 0, 5, transportLabel = to.label
                        ),
                        reconnectingSinceMillis = now
                    )
                )
            }
        }

        transportHandoffCheckJob?.cancel()
        transportHandoffCheckJob = scope.launch {
            delay(1_800L)
            if (activeZegoRoomId != roomId) return@launch
            val latest = _state.value
            when (latest.connectionState) {
                ZegoConnectionState.CONNECTED -> {
                    if (latest.role.canPublish && !latest.isPublishing) {
                        softRepublishCurrentStream()
                    } else {
                        rebindActiveSurfacesAfterReconnect()
                        if (latest.recovery.phase == ZegoRecoveryPhase.NETWORK_FLUCTUATING) {
                            val recoveredAt = System.currentTimeMillis()
                            _state.update {
                                it.copy(
                                    recovery = ZegoRecoverySnapshot(
                                        phase = ZegoRecoveryPhase.RECOVERED,
                                        statusMessage = "Switched to ${to.label} — stream stable",
                                        recoveredAtMillis = recoveredAt
                                    )
                                )
                            }
                            scheduleRecoveredClear(recoveredAt)
                        }
                    }
                }
                ZegoConnectionState.RECONNECTING -> {
                    if (recoveryController.shouldDeferToNativeSdkReconnect(latest.connectionState)) {
                        startSdkReconnectWatchdog(roomId)
                    } else {
                        reconnectCurrentSession(resetRetryBudget = true)
                    }
                }
                ZegoConnectionState.ERROR,
                ZegoConnectionState.DISCONNECTED -> {
                    reconnectCurrentSession(resetRetryBudget = true)
                }
                else -> Unit
            }
        }
    }

    /**
     * Called when a sub-2.5s connectivity blip resolves cleanly. Silently verifies stream health
     * without flashing global disconnect banners or tearing down an active room.
     */
    fun onBriefNetworkBlipRecovered() {
        if (!config.isConfigured) return
        val roomId = activeZegoRoomId ?: return
        val cur = _state.value
        when (cur.connectionState) {
            ZegoConnectionState.CONNECTED -> {
                if (cur.role.canPublish && !cur.isPublishing) {
                    softRepublishCurrentStream()
                } else {
                    rebindActiveSurfacesAfterReconnect()
                }
            }
            ZegoConnectionState.RECONNECTING -> {
                if (recoveryController.shouldDeferToNativeSdkReconnect(cur.connectionState)) {
                    startSdkReconnectWatchdog(roomId)
                } else {
                    reconnectCurrentSession(resetRetryBudget = true)
                }
            }
            ZegoConnectionState.ERROR,
            ZegoConnectionState.DISCONNECTED -> {
                reconnectCurrentSession(resetRetryBudget = true)
            }
            else -> Unit
        }
    }

    /**
     * Called when app returns from background or screen unlock. Ensures active camera preview and
     * beauty parameters are cleanly bound without disrupting an ongoing stream or native SDK reconnect.
     */
    fun ensurePreviewActiveOnResume() {
        val zego = engine ?: return
        val cur = _state.value
        applyBeautySettingsInternal(cur.beautySettings)
        val view = localPreviewViewRef?.get()
        if (view != null && ((cur.activeRoomId != null && cur.isVideoRoom && cur.role.canPublish && cur.cameraEnabled) || cur.isPreLivePreviewActive)) {
            runCatching {
                val canvas = ZegoCanvas(view).apply { viewMode = ZegoViewMode.ASPECT_FILL }
                zego.enableCamera(true)
                zego.startPreview(canvas)
                isLocalPreviewStreaming = true
            }
        }
        if (cur.activeRoomId != null &&
            (cur.connectionState == ZegoConnectionState.ERROR ||
                cur.connectionState == ZegoConnectionState.DISCONNECTED ||
                (cur.connectionState == ZegoConnectionState.RECONNECTING &&
                    !recoveryController.shouldDeferToNativeSdkReconnect(cur.connectionState)))
        ) {
            reconnectCurrentSession(resetRetryBudget = true)
        }
    }

    /**
     * Restarts microphone capture, camera preview, and stream publishing immediately after
     * Android runtime CAMERA / RECORD_AUDIO permissions are granted.
     */
    fun restartMediaCaptureAfterPermission() {
        if (!config.isConfigured) return
        val zego = ensureEngine() ?: return
        val cur = _state.value

        runCatching {
            zego.enableAudioCaptureDevice(true)
            zego.muteSpeaker(false)
            zego.setAudioRouteToSpeaker(cur.speakerRouteEnabled)
            zego.muteMicrophone(cur.micMuted)
            zego.mutePublishStreamAudio(cur.micMuted)
        }

        if (cur.isPreLivePreviewActive) {
            localPreviewViewRef?.get()?.let { view ->
                isLocalPreviewStreaming = false
                bindPreLivePreview(view, cur.useFrontCamera)
            }
            return
        }

        if (cur.activeRoomId != null) {
            if (cur.connectionState == ZegoConnectionState.ERROR || cur.connectionState == ZegoConnectionState.DISCONNECTED) {
                reconnectCurrentSession(resetRetryBudget = true)
                return
            }
            if (cur.role.canPublish) {
                val enableVideo = cur.isVideoRoom && cur.cameraEnabled
                runCatching {
                    zego.useFrontCamera(cur.useFrontCamera)
                    zego.enableCamera(enableVideo)
                    zego.mutePublishStreamVideo(!enableVideo)
                    if (enableVideo) {
                        localPreviewViewRef?.get()?.let { view ->
                            val canvas = ZegoCanvas(view).apply { viewMode = ZegoViewMode.ASPECT_FILL }
                            zego.stopPreview()
                            zego.startPreview(canvas)
                            isLocalPreviewStreaming = true
                        }
                    }
                    val streamId = cur.localStreamId
                    if (cur.connectionState == ZegoConnectionState.CONNECTED && streamId != null) {
                        zego.startPublishingStream(streamId)
                        _state.update { it.copy(isPublishing = true, lastError = null) }
                    }
                }
            }
        }
    }

    private fun scheduleAutoReconnect(
        resetBudget: Boolean,
        fallbackErrorMessage: String? = null
    ) {
        val spec = lastSessionSpec ?: return
        val delayMs = reconnectCoordinator.nextReconnectDelayMs(resetBudgetOnNetworkReturn = resetBudget)
        if (delayMs == null) {
            // Bounded auto-retry budget exhausted: surface clean manual Retry CTA instead of looping forever
            val msg = ZegoStreamRecoveryController.friendlyReconnectMessage(
                ZegoRecoveryPhase.NEEDS_MANUAL_RETRY, 5, 5
            )
            _state.update {
                it.copy(
                    connectionState = ZegoConnectionState.ERROR,
                    networkQuality = NetworkQualityLevel.RECONNECTING,
                    recovery = ZegoRecoverySnapshot(
                        phase = ZegoRecoveryPhase.NEEDS_MANUAL_RETRY,
                        attempt = 5,
                        maxAttempts = 5,
                        retryCountdownSec = 0,
                        statusMessage = msg
                    ),
                    telemetry = it.telemetry.copy(adaptiveNotice = msg),
                    lastError = fallbackErrorMessage ?: it.lastError ?: msg
                )
            }
            return
        }

        val attempt = reconnectCoordinator.currentAttempt()
        val now = System.currentTimeMillis()
        val initialSeconds = ((delayMs + 999L) / 1000L).toInt().coerceAtLeast(1)
        val statusMsg = ZegoStreamRecoveryController.friendlyReconnectMessage(
            ZegoRecoveryPhase.RECONNECTING_SESSION, attempt, 5
        )
        reconnectJob?.cancel()
        _state.update {
            it.copy(
                connectionState = ZegoConnectionState.RECONNECTING,
                networkQuality = NetworkQualityLevel.RECONNECTING,
                autoReconnectAttempt = attempt,
                recovery = ZegoRecoverySnapshot(
                    phase = ZegoRecoveryPhase.RECONNECTING_SESSION,
                    attempt = attempt,
                    maxAttempts = 5,
                    retryCountdownSec = initialSeconds,
                    statusMessage = statusMsg,
                    reconnectingSinceMillis = it.recovery.reconnectingSinceMillis.takeIf { ts -> ts > 0L } ?: now
                ),
                telemetry = it.telemetry.copy(adaptiveNotice = statusMsg),
                lastError = null
            )
        }
        reconnectJob = scope.launch {
            var remainingMs = delayMs
            while (remainingMs > 0L) {
                val sec = ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(1)
                _state.update { cur ->
                    if (cur.recovery.phase == ZegoRecoveryPhase.RECONNECTING_SESSION && cur.recovery.retryCountdownSec != sec) {
                        cur.copy(recovery = cur.recovery.copy(retryCountdownSec = sec))
                    } else cur
                }
                val step = minOf(1_000L, remainingMs)
                delay(step)
                remainingMs -= step
            }
            val cur = _state.value
            if (cur.activeRoomId == spec.roomId && cur.connectionState != ZegoConnectionState.CONNECTED) {
                _state.update { s ->
                    s.copy(recovery = s.recovery.copy(retryCountdownSec = 0))
                }
                joinRoom(
                    roomId = spec.roomId,
                    uid = spec.uid,
                    displayName = spec.displayName,
                    role = cur.role,
                    isVideoRoom = cur.isVideoRoom,
                    cameraEnabled = cur.cameraEnabled,
                    useFrontCamera = cur.useFrontCamera,
                    micMuted = cur.micMuted,
                    forceReconnect = true
                )
            }
        }
    }

    private fun cancelRecoveryTimers() {
        sdkReconnectWatchdogJob?.cancel()
        sdkReconnectWatchdogJob = null
        publishRecoveryWatchdogJob?.cancel()
        publishRecoveryWatchdogJob = null
        tokenRenewalJob?.cancel()
        tokenRenewalJob = null
        recoveryBadgeClearJob?.cancel()
        recoveryBadgeClearJob = null
        transportHandoffCheckJob?.cancel()
        transportHandoffCheckJob = null
        playerRetryJobs.values.forEach { it.cancel() }
        playerRetryJobs.clear()
    }

    private fun scheduleRecoveredClear(recoveredAtMs: Long) {
        recoveryBadgeClearJob?.cancel()
        recoveryBadgeClearJob = scope.launch {
            delay(RECOVERED_BADGE_HOLD_MS)
            _state.update { cur ->
                if (cur.recovery.phase == ZegoRecoveryPhase.RECOVERED &&
                    cur.recovery.recoveredAtMillis == recoveredAtMs
                ) {
                    cur.copy(recovery = ZegoRecoverySnapshot(phase = ZegoRecoveryPhase.HEALTHY))
                } else {
                    cur
                }
            }
        }
    }

    private fun startSdkReconnectWatchdog(roomId: String) {
        if (sdkReconnectWatchdogJob?.isActive == true) return
        val waitMs = recoveryController.remainingSdkGraceMs().coerceAtLeast(1_500L)
        sdkReconnectWatchdogJob = scope.launch {
            delay(waitMs)
            val cur = _state.value
            if (activeZegoRoomId == roomId &&
                cur.connectionState == ZegoConnectionState.RECONNECTING &&
                cur.recovery.phase == ZegoRecoveryPhase.RECONNECTING_SDK
            ) {
                Log.w(TAG, "Native SDK reconnect grace window elapsed for room=$roomId; escalating to session reconnect")
                scheduleAutoReconnect(resetBudget = false)
            }
        }
    }

    private fun startPublishRecoveryWatchdog(streamId: String) {
        publishRecoveryWatchdogJob?.cancel()
        publishRecoveryWatchdogJob = scope.launch {
            delay(PUBLISH_RECOVERY_WATCHDOG_MS)
            val cur = _state.value
            if (activeZegoRoomId != null &&
                cur.role.canPublish &&
                cur.localStreamId == streamId &&
                !cur.isPublishing
            ) {
                Log.w(TAG, "Publish recovery watchdog fired for stream=$streamId; attempting soft republish")
                if (cur.connectionState == ZegoConnectionState.CONNECTED) {
                    softRepublishCurrentStream()
                } else {
                    reconnectCurrentSession(resetRetryBudget = false)
                }
            }
        }
    }

    private fun softRepublishCurrentStream() {
        val zego = engine ?: return
        val cur = _state.value
        val streamId = cur.localStreamId ?: return
        if (!cur.role.canPublish || activeZegoRoomId == null) return
        val now = System.currentTimeMillis()
        _state.update {
            it.copy(
                recovery = ZegoRecoverySnapshot(
                    phase = ZegoRecoveryPhase.RECONNECTING_SDK,
                    attempt = it.autoReconnectAttempt,
                    statusMessage = "Refreshing live stream...",
                    reconnectingSinceMillis = it.recovery.reconnectingSinceMillis.takeIf { ts -> ts > 0L } ?: now
                )
            )
        }
        runCatching {
            // Stop and restart publishing ONLY — never stop local camera preview so video stays smooth
            zego.stopPublishingStream()
            startPublishingInternal(
                streamId = streamId,
                enableVideo = cur.isVideoRoom && cur.cameraEnabled,
                useFront = cur.useFrontCamera,
                micMuted = cur.micMuted
            )
            startPublishRecoveryWatchdog(streamId)
        }.onFailure { err ->
            Log.w(TAG, "softRepublishCurrentStream failed: ${err.message}")
            scheduleAutoReconnect(resetBudget = false)
        }
    }

    private suspend fun renewRoomTokenWithRetry(
        roomId: String,
        role: ZegoStreamRole,
        streamId: String?
    ) {
        while (activeZegoRoomId == roomId) {
            val result = tokenClient.fetchRoomToken(
                roomId = roomId,
                role = role,
                streamId = streamId
            )
            if (result.isSuccess) {
                val issued = result.getOrNull() ?: return
                if (activeZegoRoomId == roomId) {
                    runCatching { engine?.renewToken(roomId, issued.token) }
                    recoveryController.markTokenRenewed()
                    Log.d(TAG, "Renewed Zego token cleanly for room=$roomId")
                }
                return
            }
            val err = result.exceptionOrNull()
            val retryDelayMs = recoveryController.nextTokenRenewalRetryDelayMs()
            if (retryDelayMs == null) {
                Log.w(TAG, "Token renewal failed after retries for room=$roomId: ${err?.message}")
                return
            }
            Log.w(TAG, "Token renewal failed for room=$roomId (${err?.message}); retrying in ${retryDelayMs}ms")
            delay(retryDelayMs)
        }
    }

    private fun rebindActiveSurfacesAfterReconnect() {
        val zego = engine ?: return
        val cur = _state.value
        applyBeautySettingsInternal(cur.beautySettings)
        if (cur.role.canPublish) {
            val enableVideo = cur.isVideoRoom && cur.cameraEnabled
            if (enableVideo) {
                localPreviewViewRef?.get()?.let { view ->
                    runCatching {
                        val canvas = ZegoCanvas(view).apply { viewMode = ZegoViewMode.ASPECT_FILL }
                        zego.enableCamera(true)
                        zego.startPreview(canvas)
                        isLocalPreviewStreaming = true
                    }
                }
            }
            val streamId = cur.localStreamId
            if (streamId != null && !cur.isPublishing) {
                startPublishingInternal(
                    streamId = streamId,
                    enableVideo = enableVideo,
                    useFront = cur.useFrontCamera,
                    micMuted = cur.micMuted
                )
            }
        }
        cur.remoteStreams.forEach { remote ->
            val view = remoteVideoViews[remote.streamId]?.get()
            startPlayingInternal(remote.streamId, view, forceRebind = true)
        }
        val pkSid = activePkOpponentStreamId
        val pkUid = activePkOpponentUid
        if (!pkSid.isNullOrBlank() && !pkUid.isNullOrBlank()) {
            startPkOpponentStream(pkSid, pkUid, activePkOpponentName)
        }
    }

    /**
     * Upgrades an already-connected audience member to an active seated publisher
     * after Firestore's atomic single-seat lock (`activeSeatLocks/{uid}`) succeeds.
     */
    fun upgradeToPublisher(
        roomId: String,
        uid: String,
        enableVideo: Boolean,
        micMuted: Boolean
    ) {
        if (!config.isConfigured || _state.value.activeRoomId != roomId) return
        val zego = engine ?: return
        val streamId = ZegoStreamNaming.streamIdFor(roomId, uid, isHost = false)

        scope.launch {
            if (config.usesTokenServer) {
                tokenClient.fetchRoomToken(roomId, ZegoStreamRole.COHOST_SEATED, streamId)
                    .onSuccess { issued ->
                        if (!issued.canPublish) {
                            _state.update { it.copy(lastError = "Seat publish authorization denied by server.") }
                            return@onSuccess
                        }
                        runCatching { zego.renewToken(roomId, issued.token) }
                        completeUpgradeToPublisher(streamId, enableVideo, micMuted)
                    }
                    .onFailure { err ->
                        Log.w(TAG, "Could not upgrade seat token: ${err.message}")
                        _state.update { it.copy(lastError = err.message) }
                    }
            } else {
                completeUpgradeToPublisher(streamId, enableVideo, micMuted)
            }
        }
    }

    private fun completeUpgradeToPublisher(
        streamId: String,
        enableVideo: Boolean,
        micMuted: Boolean
    ) {
        lastSessionSpec = lastSessionSpec?.copy(
            role = ZegoStreamRole.COHOST_SEATED,
            isVideoRoom = (lastSessionSpec?.isVideoRoom == true) || enableVideo,
            cameraEnabled = enableVideo,
            micMuted = micMuted
        )
        _state.update {
            it.copy(
                role = ZegoStreamRole.COHOST_SEATED,
                isVideoRoom = it.isVideoRoom || enableVideo,
                localStreamId = streamId,
                cameraEnabled = enableVideo,
                micMuted = micMuted,
                lastError = null
            )
        }
        applyBeautySettingsInternal(_state.value.beautySettings)
        startPublishingInternal(
            streamId = streamId,
            enableVideo = enableVideo,
            useFront = _state.value.useFrontCamera,
            micMuted = micMuted
        )
    }

    /**
     * Immediately stops publishing and releases microphone/camera capture hardware when a
     * non-host leaves their seat or is removed by the host, while staying connected as audience.
     */
    fun downgradeToAudience(roomId: String) {
        if (_state.value.activeRoomId != roomId) return
        runCatching {
            engine?.stopPreview()
            engine?.stopPublishingStream()
            engine?.mutePublishStreamAudio(true)
            engine?.mutePublishStreamVideo(true)
            engine?.enableCamera(false)
            engine?.muteMicrophone(true)
            engine?.enableAudioCaptureDevice(false)
            engine?.muteSpeaker(false)
        }
        isLocalPreviewStreaming = false
        lastSessionSpec = lastSessionSpec?.copy(
            role = ZegoStreamRole.AUDIENCE,
            cameraEnabled = false,
            micMuted = true
        )
        _state.update {
            it.copy(
                role = ZegoStreamRole.AUDIENCE,
                isPublishing = false,
                localStreamId = null,
                cameraEnabled = false,
                micMuted = true
            )
        }
    }

    fun bindLocalPreview(textureView: TextureView) {
        val sameViewAlreadyBound = isLocalPreviewStreaming &&
            localPreviewViewRef?.get() === textureView &&
            textureView.isAttachedToWindow
        localPreviewViewRef = WeakReference(textureView)
        if (sameViewAlreadyBound) return

        val cur = _state.value
        val zego = engine ?: if (cur.isConfigured) ensureEngine() else null
        if (zego == null) return
        if (cur.isConfigured && cur.isVideoRoom && cur.role.canPublish && cur.cameraEnabled) {
            runCatching {
                applyBeautySettingsInternal(cur.beautySettings)
                val canvas = ZegoCanvas(textureView).apply {
                    viewMode = ZegoViewMode.ASPECT_FILL
                }
                zego.useFrontCamera(cur.useFrontCamera)
                zego.enableCamera(true)
                zego.mutePublishStreamVideo(false)
                zego.startPreview(canvas)
                isLocalPreviewStreaming = true
            }
        } else if (!cur.isVideoRoom && cur.activeRoomId != null) {
            // Strict Audio-only guard: never activate camera in an audio live room
            runCatching {
                zego.stopPreview()
                zego.enableCamera(false)
                zego.mutePublishStreamVideo(true)
            }
            isLocalPreviewStreaming = false
        }
    }

    fun unbindLocalPreview(textureView: TextureView) {
        if (localPreviewViewRef?.get() === textureView) {
            localPreviewViewRef = null
            isLocalPreviewStreaming = false
            // Note: DO NOT stopPublishingStream() here! Unbinding the surface on minimize/PiP
            // keeps the audio/video broadcast alive until explicitly ended.
            runCatching { engine?.stopPreview() }
        }
    }

    fun bindRemoteStreamView(streamId: String, textureView: TextureView) {
        remoteVideoViews[streamId] = WeakReference(textureView)
        if (activeRemoteBoundViews[streamId]?.get() === textureView && textureView.isAttachedToWindow) {
            return
        }
        startPlayingInternal(streamId, textureView, forceRebind = false)
    }

    fun unbindRemoteStreamView(streamId: String, textureView: TextureView) {
        val currentRef = remoteVideoViews[streamId]?.get()
        if (currentRef === textureView) {
            remoteVideoViews.remove(streamId)
            activeRemoteBoundViews.remove(streamId)
            // Keep audio playing in background/minimized mode by re-attaching with null canvas!
            if (_state.value.remoteStreams.any { it.streamId == streamId }) {
                startPlayingInternal(streamId, null, forceRebind = true)
            }
        }
    }

    /**
     * Connects a live PK Battle's cross-room opponent ZEGOCLOUD video & audio stream.
     * Works for BOTH competing hosts AND ALL viewers in BOTH live rooms using ZEGOCLOUD's
     * direct stream playback (`startPlayingStream(opponentStreamId, canvas)`).
     */
    fun startPkOpponentStream(
        opponentStreamId: String,
        opponentUid: String,
        opponentName: String
    ) {
        val cleanSid = opponentStreamId.trim()
        val cleanUid = opponentUid.trim()
        if (cleanSid.isBlank() || cleanUid.isBlank() || cleanUid == currentUid) return

        val previousSid = activePkOpponentStreamId
        if (!previousSid.isNullOrBlank() && previousSid != cleanSid) {
            stopPkOpponentStream()
        }

        activePkOpponentStreamId = cleanSid
        activePkOpponentUid = cleanUid
        activePkOpponentName = opponentName.ifBlank { "Opponent" }

        _state.update { current ->
            val existingById = current.remoteStreams.associateBy { it.streamId }.toMutableMap()
            existingById[cleanSid] = ZegoRemoteStreamInfo(
                streamId = cleanSid,
                userId = cleanUid,
                userName = activePkOpponentName,
                isHostStream = false,
                playing = true
            )
            current.copy(remoteStreams = existingById.values.toList())
        }

        if (!config.isConfigured) return
        val zego = engine ?: ensureEngine() ?: return
        val boundView = remoteVideoViews[cleanSid]?.get()
        startPlayingInternal(cleanSid, boundView, forceRebind = false)
        runCatching { zego.mutePlayStreamAudio(cleanSid, pkOpponentAudioMuted) }
    }

    /**
     * Cleanly stops and detaches the PK opponent's cross-room ZEGOCLOUD stream so there are
     * zero lingering video surfaces or audio leaks after PK finishes or disconnects.
     */
    fun stopPkOpponentStream() {
        val sid = activePkOpponentStreamId
        activePkOpponentStreamId = null
        activePkOpponentUid = null
        activePkOpponentName = "Opponent"
        pkOpponentAudioMuted = false
        if (sid.isNullOrBlank()) return

        runCatching { engine?.stopPlayingStream(sid) }
        playingStreamIds.remove(sid)
        remoteVideoViews.remove(sid)
        activeRemoteBoundViews.remove(sid)
        _state.update { current ->
            current.copy(remoteStreams = current.remoteStreams.filterNot { it.streamId == sid })
        }
    }

    /**
     * Mutes or unmutes the PK opponent's live audio stream without disrupting video playback.
     */
    fun setPkOpponentAudioMuted(muted: Boolean) {
        pkOpponentAudioMuted = muted
        val sid = activePkOpponentStreamId ?: return
        runCatching { engine?.mutePlayStreamAudio(sid, muted) }
    }

    fun setCameraEnabled(enabled: Boolean) {
        lastSessionSpec = lastSessionSpec?.copy(cameraEnabled = enabled)
        _state.update { it.copy(cameraEnabled = enabled) }
        val zego = engine ?: return
        runCatching {
            zego.enableCamera(enabled)
            zego.mutePublishStreamVideo(!enabled)
            if (enabled) {
                applyBeautySettingsInternal(_state.value.beautySettings)
                localPreviewViewRef?.get()?.let { view ->
                    val canvas = ZegoCanvas(view).apply { viewMode = ZegoViewMode.ASPECT_FILL }
                    zego.startPreview(canvas)
                    isLocalPreviewStreaming = true
                }
            } else {
                zego.stopPreview()
                isLocalPreviewStreaming = false
            }
        }
    }

    fun switchCamera(useFront: Boolean) {
        lastSessionSpec = lastSessionSpec?.copy(useFrontCamera = useFront)
        _state.update { it.copy(useFrontCamera = useFront) }
        runCatching { engine?.useFrontCamera(useFront) }
    }

    fun setMicMuted(muted: Boolean) {
        lastSessionSpec = lastSessionSpec?.copy(micMuted = muted)
        _state.update { it.copy(micMuted = muted) }
        runCatching {
            if (!muted) engine?.enableAudioCaptureDevice(true)
            engine?.muteMicrophone(muted)
            engine?.mutePublishStreamAudio(muted)
        }
    }

    fun setSpeakerRoute(speakerEnabled: Boolean) {
        _state.update { it.copy(speakerRouteEnabled = speakerEnabled) }
        runCatching { engine?.setAudioRouteToSpeaker(speakerEnabled) }
    }

    /** Adjusts live microphone capture volume independently from background music (0..200). */
    fun setMicCaptureVolume(percent: Int) {
        val safe = percent.coerceIn(0, 200)
        _state.update { it.copy(micCaptureVolume = safe) }
        runCatching { engine?.setCaptureVolume(safe) }
    }

    /** Adjusts live speaker playback volume for all remote speakers in the room (0..200). */
    fun setRoomPlayVolume(percent: Int) {
        val safe = percent.coerceIn(0, 200)
        _state.update { it.copy(roomPlayVolume = safe) }
        val zego = engine ?: return
        _state.value.remoteStreams.forEach { remote ->
            runCatching { zego.setPlayVolume(remote.streamId, safe) }
        }
    }

    /** Enables/disables crystal-clear voice audio processing (Noise Suppression, Echo Cancel, Auto Gain). */
    fun setAudioEnhancements(ans: Boolean, aec: Boolean, agc: Boolean) {
        _state.update { it.copy(ansEnabled = ans, aecEnabled = aec, agcEnabled = agc) }
        val zego = engine ?: return
        runCatching {
            zego.enableANS(ans)
            zego.enableAEC(aec)
            zego.enableAGC(agc)
        }
    }

    /** Applies a studio voice reverb effect preset ("Natural", "Studio Warm", "Concert", "KTV"). */
    fun setVoiceReverbPreset(preset: String) {
        _state.update { it.copy(voiceReverbPreset = preset) }
        val mapped = when (preset) {
            "Studio Warm" -> ZegoReverbPreset.RECORDING_STUDIO
            "Concert" -> ZegoReverbPreset.CONCERT_HALL
            "KTV" -> ZegoReverbPreset.KTV
            else -> ZegoReverbPreset.NONE
        }
        runCatching { engine?.setReverbPreset(mapped) }
    }

    /** Enables or disables automatic adaptive video quality optimization based on network conditions. */
    fun setAutoQualityEnabled(enabled: Boolean) {
        qualityOptimizer.reset()
        val target = _state.value.telemetry.userTargetPreset
        _state.update { cur ->
            cur.copy(
                videoQualityPreset = if (!enabled) target else cur.videoQualityPreset,
                telemetry = cur.telemetry.copy(
                    autoQualityEnabled = enabled,
                    effectiveVideoPreset = if (!enabled) target else cur.telemetry.effectiveVideoPreset,
                    adaptiveNotice = if (enabled) "Auto quality optimization enabled" else null
                )
            )
        }
        if (!enabled) {
            applyVideoConfigPresetInternal(target)
        }
    }

    /** Changes live broadcast video resolution preset ("SD 360p", "SD 540p", "HD 720p", "Full HD 1080p"). */
    fun setVideoQualityPreset(preset: String) {
        qualityOptimizer.reset()
        _state.update { cur ->
            cur.copy(
                videoQualityPreset = preset,
                telemetry = cur.telemetry.copy(
                    userTargetPreset = preset,
                    effectiveVideoPreset = preset,
                    adaptiveNotice = null
                )
            )
        }
        applyVideoConfigPresetInternal(preset)
    }

    private fun applyVideoConfigPresetInternal(preset: String) {
        runCatching { engine?.setVideoConfig(buildVideoConfig(preset)) }
    }

    /** Changes live broadcast audio clarity preset ("Standard", "HD Voice", "Hi-Fi Studio"). */
    fun setAudioQualityPreset(preset: String) {
        _state.update { it.copy(audioQualityPreset = preset) }
        runCatching { engine?.setAudioConfig(ZegoAudioConfig(mapAudioPreset(preset))) }
    }

    private fun buildVideoConfig(preset: String): ZegoVideoConfig {
        val base = when (preset) {
            VideoQualityLadder.SD_360P -> ZegoVideoConfig(ZegoVideoConfigPreset.PRESET_360P).apply {
                fps = 24
                bitrate = 650
            }
            VideoQualityLadder.SD_540P -> ZegoVideoConfig(ZegoVideoConfigPreset.PRESET_540P).apply {
                fps = 24
                bitrate = 1100
            }
            VideoQualityLadder.FULL_HD_1080P -> ZegoVideoConfig(ZegoVideoConfigPreset.PRESET_1080P).apply {
                fps = 30
                bitrate = 2800
            }
            else -> ZegoVideoConfig(ZegoVideoConfigPreset.PRESET_720P).apply {
                fps = 30
                bitrate = 1800
            }
        }
        return base
    }

    private fun mapAudioPreset(preset: String): ZegoAudioConfigPreset = when (preset) {
        "Standard" -> ZegoAudioConfigPreset.STANDARD_QUALITY
        "Hi-Fi Studio" -> ZegoAudioConfigPreset.HIGH_QUALITY_STEREO
        else -> ZegoAudioConfigPreset.HIGH_QUALITY_STEREO
    }

    /**
     * Plays a background music track directly through ZegoMediaPlayer with aux mixing enabled
     * so all listeners in the Live Room hear synchronized audio alongside the host's microphone.
     * Returns true if Zego RTC handled playback, false if caller should use local fallback player.
     */
    fun playAuxMusic(
        sourcePathOrUrl: String,
        volumePercent: Int,
        onError: (String) -> Unit = {}
    ): Boolean {
        val zego = engine ?: return false
        if (_state.value.connectionState != ZegoConnectionState.CONNECTED) return false
        return runCatching {
            val player = mediaPlayer ?: zego.createMediaPlayer()?.also { created ->
                created.enableAux(true)
                created.enableRepeat(false)
                mediaPlayer = created
            } ?: return false
            player.setVolume(volumePercent.coerceIn(0, 100))
            player.loadResource(sourcePathOrUrl) { errorCode ->
                if (errorCode == 0) {
                    runCatching { player.start() }
                } else {
                    Log.w(TAG, "ZegoMediaPlayer loadResource failed code=$errorCode")
                    onError("Unable to mix audio track (code $errorCode)")
                }
            }
            true
        }.getOrElse { err ->
            Log.w(TAG, "playAuxMusic error: ${err.message}")
            false
        }
    }

    fun pauseAuxMusic(): Boolean {
        val player = mediaPlayer ?: return false
        return runCatching { player.pause(); true }.getOrDefault(false)
    }

    fun resumeAuxMusic(): Boolean {
        val player = mediaPlayer ?: return false
        return runCatching { player.resume(); true }.getOrDefault(false)
    }

    fun setAuxMusicVolume(percent: Int) {
        runCatching { mediaPlayer?.setVolume(percent.coerceIn(0, 100)) }
    }

    fun stopAuxMusic() {
        runCatching { mediaPlayer?.stop() }
    }

    /**
     * Leaves the active ZEGOCLOUD room cleanly. Call ONLY on explicit leave/end or ViewModel destruction —
     * NEVER when minimizing into MiniLivePlayerOverlay or entering Android PiP!
     */
    fun leaveRoom() {
        leaveRoomInternal(resetEngine = false)
    }

    fun releaseEngine() {
        leaveRoomInternal(resetEngine = true)
    }

    private fun startPublishingInternal(
        streamId: String,
        enableVideo: Boolean,
        useFront: Boolean,
        micMuted: Boolean
    ) {
        val zego = engine ?: return
        runCatching {
            applyBeautySettingsInternal(_state.value.beautySettings)
            zego.enableAudioCaptureDevice(true)
            zego.muteSpeaker(false)
            zego.useFrontCamera(useFront)
            zego.enableCamera(enableVideo)
            zego.mutePublishStreamVideo(!enableVideo)
            zego.muteMicrophone(micMuted)
            zego.mutePublishStreamAudio(micMuted)
            zego.setAudioRouteToSpeaker(_state.value.speakerRouteEnabled)
            if (enableVideo) {
                localPreviewViewRef?.get()?.let { view ->
                    val canvas = ZegoCanvas(view).apply { viewMode = ZegoViewMode.ASPECT_FILL }
                    zego.startPreview(canvas)
                    isLocalPreviewStreaming = true
                }
            } else {
                zego.stopPreview()
                zego.enableCamera(false)
                zego.mutePublishStreamVideo(true)
                isLocalPreviewStreaming = false
            }
            _state.update { it.copy(localStreamId = streamId) }
            zego.startPublishingStream(streamId)
        }.onFailure { err ->
            Log.e(TAG, "startPublishingStream failed: ${err.message}")
            val errMsg = "Could not start broadcast: ${err.localizedMessage}"
            _state.update { it.copy(isPublishing = false, lastError = errMsg) }
            pendingPublishDeferred?.complete(Result.failure(IllegalStateException(errMsg)))
            pendingPublishDeferred = null
        }
    }

    private fun startPlayingInternal(streamId: String, textureView: TextureView?, forceRebind: Boolean) {
        val zego = engine ?: return
        if (!forceRebind && textureView != null &&
            activeRemoteBoundViews[streamId]?.get() === textureView &&
            textureView.isAttachedToWindow
        ) {
            return
        }
        runCatching {
            zego.muteSpeaker(false)
            zego.setAudioRouteToSpeaker(_state.value.speakerRouteEnabled)
            if (textureView != null) {
                val canvas = ZegoCanvas(textureView).apply { viewMode = ZegoViewMode.ASPECT_FILL }
                zego.startPlayingStream(streamId, canvas)
                activeRemoteBoundViews[streamId] = WeakReference(textureView)
            } else {
                zego.startPlayingStream(streamId)
                activeRemoteBoundViews.remove(streamId)
            }
            playingStreamIds.add(streamId)
            val shouldMuteAudio = (streamId == activePkOpponentStreamId) && pkOpponentAudioMuted
            zego.mutePlayStreamAudio(streamId, shouldMuteAudio)
            zego.mutePlayStreamVideo(streamId, false)
            zego.setPlayVolume(streamId, _state.value.roomPlayVolume.coerceIn(0, 200))
        }.onFailure { err ->
            Log.e(TAG, "startPlayingStream failed for $streamId: ${err.message}")
        }
    }

    private fun logoutBeforeSwitchOrReconnect(roomId: String, isRoomSwitch: Boolean) {
        val zego = engine ?: return
        val cur = _state.value
        runCatching {
            runCatching { zego.stopSoundLevelMonitor() }
            if (isRoomSwitch) {
                activePkOpponentStreamId = null
                activePkOpponentUid = null
                pkOpponentAudioMuted = false
                mediaPlayer?.let { mp ->
                    runCatching { mp.stop() }
                    runCatching { zego.destroyMediaPlayer(mp) }
                }
                mediaPlayer = null
                runCatching { zego.stopPreview() }
            }
            runCatching { zego.stopPublishingStream() }
            if (isRoomSwitch) {
                runCatching { zego.enableCamera(false) }
                runCatching { zego.muteMicrophone(true) }
                runCatching { zego.mutePublishStreamAudio(true) }
                runCatching { zego.mutePublishStreamVideo(true) }
                runCatching { zego.enableAudioCaptureDevice(false) }
                isLocalPreviewStreaming = false
            }
            val streamsToStop = (playingStreamIds + cur.remoteStreams.map { it.streamId }).toSet()
            streamsToStop.forEach { sid ->
                playerRetryJobs.remove(sid)?.cancel()
                runCatching { zego.stopPlayingStream(sid) }
            }
            playingStreamIds.clear()
            runCatching { zego.logoutRoom(roomId) }
        }
        if (isRoomSwitch) {
            remoteVideoViews.clear()
        }
        activeRemoteBoundViews.clear()
    }

    private fun leaveRoomInternal(resetEngine: Boolean) {
        val roomIdToLeave = activeZegoRoomId ?: _state.value.activeRoomId
        activeZegoRoomId = null
        expectedHostStreamIdForRoom = null
        pendingPublishDeferred?.cancel()
        pendingPublishDeferred = null
        activePkOpponentStreamId = null
        activePkOpponentUid = null
        activePkOpponentName = "Opponent"
        pkOpponentAudioMuted = false
        reconnectCoordinator.markExplicitExit()
        recoveryController.resetAll()
        cancelRecoveryTimers()
        reconnectJob?.cancel()
        reconnectJob = null
        activeJoinJob?.cancel()
        activeJoinJob = null
        lastSessionSpec = null
        qualityOptimizer.reset()

        val cur = _state.value
        val zego = engine
        if (zego != null) {
            runCatching {
                runCatching { zego.stopSoundLevelMonitor() }
                mediaPlayer?.let { mp ->
                    runCatching { mp.stop() }
                    runCatching { zego.destroyMediaPlayer(mp) }
                }
                mediaPlayer = null
                runCatching { zego.stopPreview() }
                runCatching { zego.stopPublishingStream() }
                runCatching { zego.enableCamera(false) }
                runCatching { zego.muteMicrophone(true) }
                runCatching { zego.mutePublishStreamAudio(true) }
                runCatching { zego.mutePublishStreamVideo(true) }
                runCatching { zego.enableAudioCaptureDevice(false) }
                val streamsToStop = (playingStreamIds + cur.remoteStreams.map { it.streamId }).toSet()
                streamsToStop.forEach { sid ->
                    runCatching { zego.stopPlayingStream(sid) }
                }
                playingStreamIds.clear()
                if (!roomIdToLeave.isNullOrBlank()) {
                    runCatching { zego.logoutRoom(roomIdToLeave) }
                } else {
                    runCatching { zego.logoutRoom() }
                }
            }
            if (resetEngine) {
                runCatching {
                    if (effectsEnvInitialized) {
                        zego.stopEffectsEnv()
                    }
                }
                effectsEnvInitialized = false
                engine = null
                runCatching { ZegoExpressEngine.destroyEngine(null) }
            }
        }
        playingStreamIds.clear()
        remoteVideoViews.clear()
        activeRemoteBoundViews.clear()
        localPreviewViewRef = null
        isLocalPreviewStreaming = false

        _state.value = ZegoSessionUiState(
            isConfigured = config.isConfigured,
            configurationNotice = config.validationError,
            connectionState = if (config.isConfigured) {
                ZegoConnectionState.IDLE
            } else {
                ZegoConnectionState.UNCONFIGURED
            },
            beautySettings = cur.beautySettings,
            effectsEnvReady = if (resetEngine) false else effectsEnvInitialized,
            videoQualityPreset = cur.telemetry.userTargetPreset,
            audioQualityPreset = cur.audioQualityPreset,
            telemetry = LiveStreamTelemetry(
                autoQualityEnabled = cur.telemetry.autoQualityEnabled,
                userTargetPreset = cur.telemetry.userTargetPreset,
                effectiveVideoPreset = cur.telemetry.userTargetPreset
            )
        )
    }

    private fun mapQuality(level: ZegoStreamQualityLevel?): NetworkQualityLevel = when (level) {
        ZegoStreamQualityLevel.EXCELLENT -> NetworkQualityLevel.EXCELLENT
        ZegoStreamQualityLevel.GOOD -> NetworkQualityLevel.GOOD
        ZegoStreamQualityLevel.MEDIUM -> NetworkQualityLevel.FAIR
        ZegoStreamQualityLevel.BAD,
        ZegoStreamQualityLevel.DIE -> NetworkQualityLevel.RECONNECTING
        else -> NetworkQualityLevel.GOOD
    }
}

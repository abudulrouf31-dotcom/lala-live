package com.example.live

import com.example.live.network.StreamRecoveryAction
import com.example.live.network.ZegoRecoveryPhase
import com.example.live.network.ZegoStreamRecoveryController
import com.example.live.zego.ZegoConnectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZegoStreamRecoveryControllerTest {

    @Test
    fun nativeSdkReconnectGraceWindowDefersThenEscalates() {
        val controller = ZegoStreamRecoveryController(sdkReconnectGraceMs = 6_000L)
        controller.markSdkReconnectingStarted(nowMs = 10_000L)

        // Within grace window: defer to ZEGOCLOUD's built-in fast reconnect
        assertTrue(
            controller.shouldDeferToNativeSdkReconnect(
                connectionState = ZegoConnectionState.RECONNECTING,
                nowMs = 12_500L
            )
        )
        assertEquals(3_500L, controller.remainingSdkGraceMs(nowMs = 12_500L))

        // Once grace window elapses: allow escalation to full session reconnect
        assertFalse(
            controller.shouldDeferToNativeSdkReconnect(
                connectionState = ZegoConnectionState.RECONNECTING,
                nowMs = 16_000L
            )
        )
        assertEquals(0L, controller.remainingSdkGraceMs(nowMs = 16_000L))

        // After SDK reports connected, grace window resets cleanly
        controller.markSdkConnected()
        assertFalse(
            controller.shouldDeferToNativeSdkReconnect(
                connectionState = ZegoConnectionState.RECONNECTING,
                nowMs = 16_500L
            )
        )
    }

    @Test
    fun publisherSilentStallEscalatesFromSoftRepublishToFullReconnect() {
        val controller = ZegoStreamRecoveryController(
            stallThresholdSamples = 3,
            softRefreshCooldownMs = 12_000L
        )
        controller.markPublisherActive()
        assertTrue(controller.wasPublishingBeforeFluctuation())

        // First two zero-throughput samples stay silent (absorb momentary jitter)
        assertEquals(
            StreamRecoveryAction.NONE,
            controller.recordPublisherTelemetry(0.0, 0.0, isVideoRoom = true, cameraEnabled = true, isPublishing = true, nowMs = 1_000L)
        )
        assertEquals(
            StreamRecoveryAction.NONE,
            controller.recordPublisherTelemetry(0.5, 0.0, isVideoRoom = true, cameraEnabled = true, isPublishing = true, nowMs = 4_000L)
        )
        // Third consecutive stall triggers lightweight soft republish first
        assertEquals(
            StreamRecoveryAction.SOFT_REPUBLISH,
            controller.recordPublisherTelemetry(0.0, 0.0, isVideoRoom = true, cameraEnabled = true, isPublishing = true, nowMs = 7_000L)
        )

        // If stream stalls again within softRefreshCooldownMs, escalate to full session reconnect
        assertEquals(
            StreamRecoveryAction.NONE,
            controller.recordPublisherTelemetry(0.0, 0.0, isVideoRoom = true, cameraEnabled = true, isPublishing = true, nowMs = 10_000L)
        )
        assertEquals(
            StreamRecoveryAction.NONE,
            controller.recordPublisherTelemetry(0.0, 0.0, isVideoRoom = true, cameraEnabled = true, isPublishing = true, nowMs = 13_000L)
        )
        assertEquals(
            StreamRecoveryAction.FULL_RECONNECT,
            controller.recordPublisherTelemetry(0.0, 0.0, isVideoRoom = true, cameraEnabled = true, isPublishing = true, nowMs = 16_000L)
        )
    }

    @Test
    fun healthyTelemetryResetsStallCounter() {
        val controller = ZegoStreamRecoveryController(stallThresholdSamples = 3)
        controller.recordPublisherTelemetry(0.0, 0.0, isVideoRoom = true, cameraEnabled = true, isPublishing = true, nowMs = 1_000L)
        controller.recordPublisherTelemetry(0.0, 0.0, isVideoRoom = true, cameraEnabled = true, isPublishing = true, nowMs = 2_000L)
        // Healthy frame arrives -> resets counter
        assertEquals(
            StreamRecoveryAction.NONE,
            controller.recordPublisherTelemetry(1_200.0, 29.0, isVideoRoom = true, cameraEnabled = true, isPublishing = true, nowMs = 3_000L)
        )
        // Single zero sample after recovery must NOT immediately trigger republish
        assertEquals(
            StreamRecoveryAction.NONE,
            controller.recordPublisherTelemetry(0.0, 0.0, isVideoRoom = true, cameraEnabled = true, isPublishing = true, nowMs = 4_000L)
        )
    }

    @Test
    fun viewerPlaybackStallTriggersSoftReplayThenEscalates() {
        val controller = ZegoStreamRecoveryController(
            stallThresholdSamples = 3,
            softRefreshCooldownMs = 12_000L
        )
        val sid = "room1_host_abc"

        assertEquals(StreamRecoveryAction.NONE, controller.recordPlayerTelemetry(sid, 0.0, 0.0, isVideoRoom = true, nowMs = 1_000L))
        assertEquals(StreamRecoveryAction.NONE, controller.recordPlayerTelemetry(sid, 0.0, 0.0, isVideoRoom = true, nowMs = 4_000L))
        assertEquals(StreamRecoveryAction.SOFT_REPLAY, controller.recordPlayerTelemetry(sid, 0.0, 0.0, isVideoRoom = true, nowMs = 7_000L))

        assertEquals(StreamRecoveryAction.NONE, controller.recordPlayerTelemetry(sid, 0.0, 0.0, isVideoRoom = true, nowMs = 9_000L))
        assertEquals(StreamRecoveryAction.NONE, controller.recordPlayerTelemetry(sid, 0.0, 0.0, isVideoRoom = true, nowMs = 11_000L))
        assertEquals(StreamRecoveryAction.FULL_RECONNECT, controller.recordPlayerTelemetry(sid, 0.0, 0.0, isVideoRoom = true, nowMs = 13_000L))
    }

    @Test
    fun perStreamPlayerBackoffIsBoundedAndResetsOnHealthy() {
        val controller = ZegoStreamRecoveryController()
        val sid = "room1_seat_guest"

        assertEquals(1_000L, controller.nextPlayerRetryDelayMs(sid))
        assertEquals(2_000L, controller.nextPlayerRetryDelayMs(sid))
        assertEquals(4_000L, controller.nextPlayerRetryDelayMs(sid))
        assertEquals(6_000L, controller.nextPlayerRetryDelayMs(sid))
        assertNull(controller.nextPlayerRetryDelayMs(sid))

        controller.markPlayerStreamHealthy(sid)
        assertEquals(1_000L, controller.nextPlayerRetryDelayMs(sid))
    }

    @Test
    fun tokenRenewalBackoffIsBoundedAndResetsOnSuccess() {
        val controller = ZegoStreamRecoveryController()

        assertEquals(2_000L, controller.nextTokenRenewalRetryDelayMs())
        assertEquals(5_000L, controller.nextTokenRenewalRetryDelayMs())
        assertEquals(10_000L, controller.nextTokenRenewalRetryDelayMs())
        assertNull(controller.nextTokenRenewalRetryDelayMs())

        controller.markTokenRenewed()
        assertEquals(2_000L, controller.nextTokenRenewalRetryDelayMs())
    }

    @Test
    fun errorCodeClassificationSeparatesConfigAuthErrorsFromNetworkFluctuations() {
        assertFalse(ZegoStreamRecoveryController.isRecoverableErrorCode(1001004))
        assertFalse(ZegoStreamRecoveryController.isRecoverableErrorCode(1002050))
        assertFalse(ZegoStreamRecoveryController.isRecoverableErrorCode(1002051))
        assertFalse(ZegoStreamRecoveryController.isRecoverableErrorCode(1002052))

        assertTrue(ZegoStreamRecoveryController.isRecoverableErrorCode(0))
        assertTrue(ZegoStreamRecoveryController.isRecoverableErrorCode(1002001))
        assertTrue(ZegoStreamRecoveryController.isRecoverableErrorCode(1002099))
    }

    @Test
    fun friendlyReconnectMessagesAreConciseAndUserFriendly() {
        assertNull(ZegoStreamRecoveryController.friendlyReconnectMessage(ZegoRecoveryPhase.HEALTHY, 0, 5))
        assertEquals(
            "Network fluctuating on Wi-Fi — stabilizing stream...",
            ZegoStreamRecoveryController.friendlyReconnectMessage(ZegoRecoveryPhase.NETWORK_FLUCTUATING, 0, 5, "Wi-Fi")
        )
        assertEquals(
            "Restoring live stream (2/5)...",
            ZegoStreamRecoveryController.friendlyReconnectMessage(ZegoRecoveryPhase.RECONNECTING_SESSION, 2, 5)
        )
        assertEquals(
            "Stream connection restored",
            ZegoStreamRecoveryController.friendlyReconnectMessage(ZegoRecoveryPhase.RECOVERED, 0, 5)
        )
    }
}

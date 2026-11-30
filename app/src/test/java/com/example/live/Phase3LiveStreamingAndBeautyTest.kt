package com.example.live

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.PreferencesStore
import com.example.data.live.NetworkQualityLevel
import com.example.live.network.LiveReconnectCoordinator
import com.example.live.network.LiveStreamQualityOptimizer
import com.example.live.network.SmartConnectivityMonitor
import com.example.live.network.VideoQualityLadder
import com.example.live.zego.ZegoBeautyPreset
import com.example.live.zego.ZegoBeautySettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase3LiveStreamingAndBeautyTest {

    @Test
    fun beautySettings_clampsOutOfRangeValuesAndScalesByMasterIntensity() {
        val raw = ZegoBeautySettings(
            enabled = true,
            smoothIntensity = 140,
            whitenIntensity = 80,
            rosyIntensity = -15,
            sharpenIntensity = 50,
            masterIntensity = 50,
            lowLightAuto = true,
            presetKey = ZegoBeautyPreset.CUSTOM.key
        )
        val clamped = raw.clamped()
        assertEquals(100, clamped.smoothIntensity)
        assertEquals(80, clamped.whitenIntensity)
        assertEquals(0, clamped.rosyIntensity)
        assertEquals(50, clamped.sharpenIntensity)
        assertEquals(50, clamped.masterIntensity)

        val effective = clamped.toEffectiveParams()
        assertTrue(effective.active)
        assertEquals(50, effective.smoothIntensity)
        assertEquals(40, effective.whitenIntensity)
        assertEquals(0, effective.rosyIntensity)
        assertEquals(25, effective.sharpenIntensity)
    }

    @Test
    fun beautySettings_offPresetDisablesEffectsAndZeroesAllParameters() {
        val off = ZegoBeautySettings().withPreset(ZegoBeautyPreset.OFF)
        assertFalse(off.enabled)
        assertEquals("Off", off.summaryLabel)

        val effective = off.toEffectiveParams()
        assertFalse(effective.active)
        assertEquals(0, effective.smoothIntensity)
        assertEquals(0, effective.whitenIntensity)
        assertEquals(0, effective.rosyIntensity)
        assertEquals(0, effective.sharpenIntensity)
    }

    @Test
    fun beautySettings_persistsRoundTripInDataStorePreferences() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = PreferencesStore(context)

        val targetBeauty = ZegoBeautySettings(
            enabled = true,
            smoothIntensity = 72,
            whitenIntensity = 58,
            rosyIntensity = 41,
            sharpenIntensity = 33,
            masterIntensity = 90,
            lowLightAuto = false,
            presetKey = ZegoBeautyPreset.STUDIO_GLAM.key
        )
        store.saveBeautySettings(targetBeauty)
        store.setAutoStreamQuality(false)
        store.setPreferredVideoQuality(VideoQualityLadder.FULL_HD_1080P)

        val loaded = store.preferencesFlow.first()
        assertEquals(targetBeauty, loaded.beautySettings)
        assertFalse(loaded.autoStreamQuality)
        assertEquals(VideoQualityLadder.FULL_HD_1080P, loaded.preferredVideoQuality)
    }

    @Test
    fun qualityOptimizer_downgradesOnWeakNetworkAndUpgradesConservatively() {
        val optimizer = LiveStreamQualityOptimizer(downgradeThresholdSamples = 2, upgradeThresholdSamples = 5)
        var current = VideoQualityLadder.FULL_HD_1080P
        val target = VideoQualityLadder.FULL_HD_1080P

        // 1st moderate poor sample -> holds steady (hysteresis prevents single-spike flutter)
        val s1 = optimizer.evaluate(true, current, target, NetworkQualityLevel.FAIR, rttMs = 280, packetLossPct = 5.0, sendFps = 18.0)
        assertFalse(s1.changed)
        assertEquals(VideoQualityLadder.FULL_HD_1080P, s1.nextPreset)

        // 2nd moderate poor sample -> steps down to HD 720p
        val s2 = optimizer.evaluate(true, current, target, NetworkQualityLevel.FAIR, rttMs = 290, packetLossPct = 5.5, sendFps = 16.0)
        assertTrue(s2.changed)
        assertEquals(VideoQualityLadder.HD_720P, s2.nextPreset)
        assertNotNull(s2.reason)
        current = s2.nextPreset

        // Severe packet loss / high RTT -> immediately steps down to SD 540p
        val s3 = optimizer.evaluate(true, current, target, NetworkQualityLevel.RECONNECTING, rttMs = 450, packetLossPct = 11.0, sendFps = 8.0)
        assertTrue(s3.changed)
        assertEquals(VideoQualityLadder.SD_540P, s3.nextPreset)
        current = s3.nextPreset

        // 4 consecutive strong samples -> still holding to avoid oscillation
        repeat(4) {
            val good = optimizer.evaluate(true, current, target, NetworkQualityLevel.EXCELLENT, rttMs = 45, packetLossPct = 0.2, sendFps = 24.0)
            assertFalse(good.changed)
            assertEquals(VideoQualityLadder.SD_540P, good.nextPreset)
        }

        // 5th consecutive strong sample -> upgrades 1 step to HD 720p (never jumping past ladder)
        val upgrade = optimizer.evaluate(true, current, target, NetworkQualityLevel.EXCELLENT, rttMs = 40, packetLossPct = 0.1, sendFps = 24.0)
        assertTrue(upgrade.changed)
        assertEquals(VideoQualityLadder.HD_720P, upgrade.nextPreset)
    }

    @Test
    fun qualityOptimizer_respectsManualQualityLockWhenAutoDisabled() {
        val optimizer = LiveStreamQualityOptimizer()
        val decision = optimizer.evaluate(
            autoEnabled = false,
            currentPreset = VideoQualityLadder.SD_360P,
            userTargetPreset = VideoQualityLadder.HD_720P,
            qualityLevel = NetworkQualityLevel.RECONNECTING,
            rttMs = 600,
            packetLossPct = 15.0,
            sendFps = 6.0
        )
        assertTrue(decision.changed)
        assertEquals(VideoQualityLadder.HD_720P, decision.nextPreset)
    }

    @Test
    fun reconnectCoordinator_preventsDuplicateRoomLaunchAndEnforcesBackoffAndExitStop() {
        val coordinator = LiveReconnectCoordinator(maxAutoAttempts = 5)

        // Duplicate launch lock prevents double-tap / race condition room creation
        assertTrue(coordinator.tryAcquireRoomLaunchLock())
        assertFalse(coordinator.tryAcquireRoomLaunchLock())
        coordinator.releaseRoomLaunchLock()
        assertTrue(coordinator.tryAcquireRoomLaunchLock())

        coordinator.markSessionActive("room_live_101")
        assertEquals("room_live_101", coordinator.currentProtectedRoomId())

        // Exponential backoff schedule up to 5 attempts
        assertEquals(1_500L, coordinator.nextReconnectDelayMs())
        assertEquals(3_000L, coordinator.nextReconnectDelayMs())
        assertEquals(6_000L, coordinator.nextReconnectDelayMs())
        assertEquals(10_000L, coordinator.nextReconnectDelayMs())
        assertEquals(15_000L, coordinator.nextReconnectDelayMs())
        assertNull(coordinator.nextReconnectDelayMs()) // Exhausted until network returns

        // Internet returns -> resets retry budget for the SAME protected room
        assertEquals(1_500L, coordinator.nextReconnectDelayMs(resetBudgetOnNetworkReturn = true))
        assertEquals("room_live_101", coordinator.currentProtectedRoomId())

        // Explicit exit stops all future auto-reconnects
        coordinator.markExplicitExit()
        assertNull(coordinator.currentProtectedRoomId())
        assertNull(coordinator.nextReconnectDelayMs(resetBudgetOnNetworkReturn = true))
    }

    @Test
    fun smartConnectivityMonitor_startsStopsAndUpdatesLiveRecoveryFlagsSafely() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val monitor = SmartConnectivityMonitor(context)
        monitor.start()
        monitor.setReconnectingLiveSession(true)
        assertTrue(monitor.state.value.reconnectingLiveSession)

        monitor.setReconnectingLiveSession(false)
        assertFalse(monitor.state.value.reconnectingLiveSession)

        monitor.clearRestoredNotice()
        assertFalse(monitor.state.value.wasDisconnected)

        monitor.stop()
        // Idempotent second stop
        monitor.stop()
    }
}

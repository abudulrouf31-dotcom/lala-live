package com.example

import com.example.data.InventoryItem
import com.example.data.LiveRoom
import com.example.data.WalletEconomyCalculator
import com.example.data.cosmetics.CosmeticsCatalogAndEngine
import com.example.data.cosmetics.EntryEffectCategory
import com.example.data.cosmetics.FrameCategory
import com.example.data.level.LevelProgressionEngine
import com.example.data.level.MAX_STREAMING_LEVEL
import com.example.data.level.MAX_USER_LEVEL
import com.example.data.level.StreamingLevelEngine
import com.example.data.level.StreamingLevelTier
import com.example.data.live.LiveRoomLifecycleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive JVM QA Test Suite for LALA LIVE Ultimate Production Upgrade:
 * 1. Strict Video Live vs Audio Party separation & zero cross-leakage
 * 2. 45s stale room heartbeat expiration & duplicate host deduplication
 * 3. User Level 1-100 10-band progression & monotonicity
 * 4. Separate Streaming Level 1-25 progression & anti-abuse enforcement
 * 5. Profile Frame (8 categories) & Entry Effect (6 categories) ownership, expiry & equip gating
 * 6. Preservation of Phase 1 70/30 wallet & agency commission formulas
 */
class LalaProductionUpgradeTest {

    @Test
    fun strictVideoVsAudioSeparationHasZeroCrossLeakage() {
        val now = 1_700_000_100_000L
        val videoRoom = LiveRoom(
            id = "r_vid_1",
            hostUid = "host_video",
            hostName = "Aria Live",
            roomType = "video",
            seatCount = 0,
            status = "live",
            lastHeartbeatMillis = now - 5_000L,
            viewerCount = 42
        )
        val audioRoom = LiveRoom(
            id = "r_aud_1",
            hostUid = "host_audio",
            hostName = "Zain Party",
            roomType = "voice_party",
            seatCount = 9,
            status = "live",
            lastHeartbeatMillis = now - 10_000L,
            viewerCount = 18
        )
        val canonicalVideo = LiveRoom(
            id = "r_vid_2",
            hostUid = "host_video_2",
            roomType = "VIDEO",
            seatCount = 0,
            status = "live",
            lastHeartbeatMillis = now - 2_000L,
            viewerCount = 99
        )
        val canonicalAudio = LiveRoom(
            id = "r_aud_2",
            hostUid = "host_audio_2",
            roomType = "AUDIO",
            seatCount = 12,
            status = "live",
            lastHeartbeatMillis = now - 3_000L,
            viewerCount = 65
        )
        val all = listOf(videoRoom, audioRoom, canonicalVideo, canonicalAudio)

        val videoFeed = LiveRoomLifecycleEngine.filterActiveVideoRooms(all, now)
        val audioFeed = LiveRoomLifecycleEngine.filterActiveAudioPartyRooms(all, now)

        assertEquals(2, videoFeed.size)
        assertTrue(videoFeed.all { LiveRoomLifecycleEngine.isVideoRoom(it) })
        assertTrue(videoFeed.none { LiveRoomLifecycleEngine.isAudioPartyRoom(it) })

        assertEquals(2, audioFeed.size)
        assertTrue(audioFeed.all { LiveRoomLifecycleEngine.isAudioPartyRoom(it) })
        assertTrue(audioFeed.none { LiveRoomLifecycleEngine.isVideoRoom(it) })
    }

    @Test
    fun staleRoomsExceeding45sAndEndedRoomsAreImmediatelyFilteredAndDeduplicated() {
        val now = 1_700_000_200_000L
        val freshRoom = LiveRoom(
            id = "r_fresh",
            hostUid = "host_a",
            roomType = "video",
            status = "live",
            lastHeartbeatMillis = now - 12_000L,
            viewerCount = 10
        )
        val olderDuplicateSameHost = LiveRoom(
            id = "r_dup_old",
            hostUid = "host_a",
            roomType = "video",
            status = "live",
            lastHeartbeatMillis = now - 30_000L,
            viewerCount = 50
        )
        val staleGhostRoom = LiveRoom(
            id = "r_ghost",
            hostUid = "host_ghost",
            roomType = "video",
            status = "live",
            lastHeartbeatMillis = now - 46_000L,
            viewerCount = 500
        )
        val endedRoom = LiveRoom(
            id = "r_ended",
            hostUid = "host_ended",
            roomType = "video",
            status = "ended",
            lastHeartbeatMillis = now - 1_000L,
            endedAtMillis = now - 1_000L
        )

        val active = LiveRoomLifecycleEngine.filterActiveVideoRooms(
            listOf(freshRoom, olderDuplicateSameHost, staleGhostRoom, endedRoom),
            now
        )

        assertEquals(1, active.size)
        assertEquals("r_fresh", active.first().id)
        assertFalse(LiveRoomLifecycleEngine.isRoomActiveAndFresh(staleGhostRoom, now))
        assertFalse(LiveRoomLifecycleEngine.isRoomActiveAndFresh(endedRoom, now))
        assertTrue(
            LiveRoomLifecycleEngine.buildRoomEndedBroadcast("Aria", 125)
                .startsWith(LiveRoomLifecycleEngine.ROOM_ENDED_EVENT_PREFIX)
        )
    }

    @Test
    fun serverTimestampAbandonedRoomExpiresAfter90sAndAudioPartyRecognized() {
        val now = 1_700_000_500_000L
        val abandonedServerRoom = LiveRoom(
            id = "r_abandoned_server",
            hostUid = "host_abandoned",
            roomType = "video",
            status = "live",
            lastHeartbeatMillis = now - 120_000L,
            updatedAt = com.google.firebase.Timestamp(java.util.Date(now - 95_000L))
        )
        val freshServerRoom = LiveRoom(
            id = "r_fresh_server",
            hostUid = "host_live",
            roomType = "video",
            status = "live",
            lastHeartbeatMillis = now - 15_000L,
            updatedAt = com.google.firebase.Timestamp(java.util.Date(now - 20_000L))
        )
        val endedAtMarkedRoom = LiveRoom(
            id = "r_ended_millis",
            hostUid = "host_closed",
            roomType = "video",
            status = "live",
            endedAtMillis = now - 1_000L,
            updatedAt = com.google.firebase.Timestamp(java.util.Date(now - 1_000L))
        )
        val audioPartyAliasRoom = LiveRoom(
            id = "r_audio_alias",
            hostUid = "host_audio_alias",
            roomType = "audio_party",
            seatCount = 9,
            status = "live",
            lastHeartbeatMillis = now - 5_000L
        )

        assertFalse(LiveRoomLifecycleEngine.isRoomActiveAndFresh(abandonedServerRoom, now))
        assertTrue(LiveRoomLifecycleEngine.isRoomActiveAndFresh(freshServerRoom, now))
        assertFalse(LiveRoomLifecycleEngine.isRoomActiveAndFresh(endedAtMarkedRoom, now))
        assertTrue(LiveRoomLifecycleEngine.isAudioPartyRoom(audioPartyAliasRoom))
        assertFalse(LiveRoomLifecycleEngine.isVideoRoom(audioPartyAliasRoom))
    }

    @Test
    fun userLevel1To100RemainsMonotonicAcrossAll10ColorBands() {
        var prev = -1L
        for (lvl in 1..MAX_USER_LEVEL) {
            val threshold = LevelProgressionEngine.defaultThresholdForLevel(lvl)
            assertTrue("Threshold must strictly increase at Lv.$lvl", threshold > prev)
            prev = threshold
            val snap = LevelProgressionEngine.calculateProgress(threshold)
            assertEquals(lvl, snap.level)
        }
        assertEquals(100, LevelProgressionEngine.calculateProgress(Long.MAX_VALUE / 4).level)
    }

    @Test
    fun streamingLevel1To25IsSeparateAndEnforcesAntiAbuseRules() {
        assertEquals(25, MAX_STREAMING_LEVEL)
        assertEquals(5, StreamingLevelTier.entries.size)

        // Monotonic curve 1..25
        var prev = -1L
        for (lvl in 1..MAX_STREAMING_LEVEL) {
            val threshold = StreamingLevelEngine.thresholdForLevel(lvl)
            assertTrue("Streaming threshold must increase at Lv.$lvl", threshold > prev)
            prev = threshold
            assertEquals(lvl, StreamingLevelEngine.calculateProgress(threshold).level)
        }

        // 1. Reject short session (<60s)
        val shortEval = StreamingLevelEngine.evaluateCompletedLiveSession(
            currentStreamingXp = 0L,
            processedSessionIds = emptySet(),
            sessionId = "sess_short",
            durationSeconds = 45,
            verifiedHeartbeatsCount = 3,
            peakViewers = 20,
            giftPointsReceived = 500
        )
        assertFalse(shortEval.accepted)
        assertEquals(0L, shortEval.awardedXp)

        // 2. Reject background-only abuse
        val bgEval = StreamingLevelEngine.evaluateCompletedLiveSession(
            currentStreamingXp = 0L,
            processedSessionIds = emptySet(),
            sessionId = "sess_bg",
            durationSeconds = 600,
            verifiedHeartbeatsCount = 40,
            peakViewers = 5,
            giftPointsReceived = 0,
            wasBackgroundedOnly = true
        )
        assertFalse(bgEval.accepted)

        // 3. Reject missing/forged heartbeats (claimed 20 mins with only 2 heartbeats)
        val lowBeatsEval = StreamingLevelEngine.evaluateCompletedLiveSession(
            currentStreamingXp = 0L,
            processedSessionIds = emptySet(),
            sessionId = "sess_fake_clock",
            durationSeconds = 1200,
            verifiedHeartbeatsCount = 2,
            peakViewers = 10,
            giftPointsReceived = 100
        )
        assertFalse(lowBeatsEval.accepted)

        // 4. Reject duplicate session replay
        val replayEval = StreamingLevelEngine.evaluateCompletedLiveSession(
            currentStreamingXp = 300L,
            processedSessionIds = setOf("sess_done"),
            sessionId = "sess_done",
            durationSeconds = 1800,
            verifiedHeartbeatsCount = 120,
            peakViewers = 25,
            giftPointsReceived = 2000
        )
        assertFalse(replayEval.accepted)

        // 5. Accept verified active session and advance Streaming Level cleanly
        val validEval = StreamingLevelEngine.evaluateCompletedLiveSession(
            currentStreamingXp = 0L,
            processedSessionIds = emptySet(),
            sessionId = "sess_verified_01",
            durationSeconds = 1800, // 30 mins
            verifiedHeartbeatsCount = 120,
            peakViewers = 20,
            giftPointsReceived = 1000
        )
        assertTrue(validEval.accepted)
        assertEquals(30, validEval.validMinutesCredited)
        assertTrue(validEval.awardedXp > 0L)
        assertTrue(validEval.newLevel >= 2)
    }

    @Test
    fun profileFrames8CategoriesAndEntryEffects6CategoriesEnforceOwnershipAndExpiry() {
        // Verify all 8 frame categories and all 6 entry effect categories are populated
        assertEquals(8, FrameCategory.entries.size)
        assertEquals(6, EntryEffectCategory.entries.size)
        val coveredFrameCats = CosmeticsCatalogAndEngine.profileFrames.map { it.category }.toSet()
        val coveredEffectCats = CosmeticsCatalogAndEngine.entryEffects.map { it.category }.toSet()
        assertEquals(FrameCategory.entries.toSet(), coveredFrameCats)
        assertEquals(EntryEffectCategory.entries.toSet(), coveredEffectCats)

        val now = 1_700_000_500_000L
        val inventory = listOf(
            InventoryItem(
                id = "inv_1",
                storeItemId = "frame_royal_violet",
                name = "Royal Sovereign Halo",
                itemType = "frame",
                permanent = false,
                expiresAtMillis = now + 86_400_000L
            ),
            InventoryItem(
                id = "inv_2",
                storeItemId = "frame_gold_champagne",
                name = "Champagne Bullion Ring",
                itemType = "frame",
                permanent = false,
                expiresAtMillis = now - 5_000L // expired!
            ),
            InventoryItem(
                id = "inv_3",
                storeItemId = "entry_legendary_sovereign",
                name = "Sovereign Imperial Crown",
                itemType = "entry_effect",
                permanent = true,
                expiresAtMillis = 0L
            )
        )

        // Free basic frame always allowed
        assertTrue(CosmeticsCatalogAndEngine.canUserEquipFrame("frame_basic_silver", emptyList(), 0, 1, now).isSuccess)
        // Owned unexpired frame allowed
        assertTrue(CosmeticsCatalogAndEngine.canUserEquipFrame("frame_royal_violet", inventory, 0, 1, now).isSuccess)
        // Expired frame blocked
        assertTrue(CosmeticsCatalogAndEngine.canUserEquipFrame("frame_gold_champagne", inventory, 0, 1, now).isFailure)
        // Unowned frame blocked
        assertTrue(CosmeticsCatalogAndEngine.canUserEquipFrame("frame_diamond_prism", inventory, 0, 1, now).isFailure)
        // VIP-gated frame blocked when VIP == 0
        assertTrue(CosmeticsCatalogAndEngine.canUserEquipFrame("frame_vip_amber", inventory, 0, 1, now).isFailure)
        // Permanent owned legendary entry effect allowed
        assertTrue(CosmeticsCatalogAndEngine.canUserEquipEntryEffect("entry_legendary_sovereign", inventory, 0, now).isSuccess)
        // Legacy ride ID maps seamlessly
        assertNotNull(CosmeticsCatalogAndEngine.entryEffectById("ride_comet"))
    }

    @Test
    fun phase1Wallet7030AndAgencyCommissionFormulasRemainUntouched() {
        val breakdown = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 5000,
            unitCoinCost = 1000,
            quantity = 1,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 12,
            agencyActiveAndApproved = true
        ).getOrThrow()
        assertEquals(1000, breakdown.totalCoins)
        assertEquals(4000, breakdown.senderBalanceAfter)
        assertEquals(700, breakdown.receiverRewardPoints)
        assertEquals(300, breakdown.platformShareCoins)
        assertEquals(84, breakdown.agencyCommissionPoints)
    }
}

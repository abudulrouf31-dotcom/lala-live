package com.example

import com.example.data.GlobalUserSearchStore
import com.example.data.LiveRoom
import com.example.data.PublicProfile
import com.example.data.WalletEconomyCalculator
import com.example.data.live.LiveRoomLifecycleEngine
import com.example.ui.screens.formatPureNumericId
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Date

class LiveVisibilityAndOwnerIdSearchTest {

    @Before
    fun resetClockCalibration() {
        LiveRoomLifecycleEngine.resetServerClockCalibration()
    }

    @Test
    fun activeLiveRoomRemainsVisibleUnderClockSkewWhileEndedAndGhostRoomsStayHidden() {
        val deviceNow = 1_796_600_000_000L // e.g. emulator clock in late 2026
        val serverNow = 1_750_000_000_000L // real UTC clock months earlier

        val liveUnderSkew = LiveRoom(
            id = "room_skew_live",
            hostUid = "host_1",
            roomType = "video",
            status = "live",
            lastHeartbeatMillis = serverNow - 10_000L,
            updatedAt = Timestamp(Date(serverNow - 5_000L))
        )
        val liveViewerClockBehind = LiveRoom(
            id = "room_behind_live",
            hostUid = "host_2",
            roomType = "voice_party",
            seatCount = 8,
            status = "live",
            lastHeartbeatMillis = deviceNow + 300_000L,
            updatedAt = Timestamp(Date(deviceNow + 300_000L)) // 5 min ahead of viewer clock
        )
        val endedUnderSkew = liveUnderSkew.copy(id = "room_skew_ended", status = "ended")
        val endedTimestampRoom = liveUnderSkew.copy(id = "room_skew_ended_ts", endedAtMillis = serverNow)

        // Same-clock genuinely abandoned room (updated 110s ago, heartbeat 120s ago) must STILL expire
        val sameClockGhost = LiveRoom(
            id = "room_ghost",
            hostUid = "host_ghost",
            roomType = "video",
            status = "live",
            lastHeartbeatMillis = deviceNow - 120_000L,
            updatedAt = Timestamp(Date(deviceNow - 110_000L))
        )

        assertTrue("Active live room must stay visible even with multi-month device clock skew",
            LiveRoomLifecycleEngine.isRoomActiveAndFresh(liveUnderSkew, deviceNow))
        assertTrue("Active live room must stay visible when viewer device clock lags behind server UTC",
            LiveRoomLifecycleEngine.isRoomActiveAndFresh(liveViewerClockBehind, deviceNow))
        assertFalse("Ended room must always be hidden",
            LiveRoomLifecycleEngine.isRoomActiveAndFresh(endedUnderSkew, deviceNow))
        assertFalse("Room with endedAtMillis > 0 must always be hidden",
            LiveRoomLifecycleEngine.isRoomActiveAndFresh(endedTimestampRoom, deviceNow))
        assertFalse("Genuinely abandoned same-clock ghost room must expire",
            LiveRoomLifecycleEngine.isRoomActiveAndFresh(sameClockGhost, deviceNow))
    }

    @Test
    fun globalSearchRanksExactNumericPrefixedAndChangedCustomIdsFirst() {
        val numericUser = PublicProfile(userId = "u1", lalaId = "5751172", displayName = "Ali")
        val changedNumeric = PublicProfile(userId = "u2", lalaId = "111111", displayName = "Zain")
        val changedCustom = PublicProfile(userId = "u3", lalaId = "VIP786", displayName = "Owner VIP")
        val all = listOf(numericUser, changedNumeric, changedCustom)

        assertEquals("u1", GlobalUserSearchStore.rankPublicProfilesByQuery(all, "5751172").firstOrNull()?.userId)
        assertEquals("u1", GlobalUserSearchStore.rankPublicProfilesByQuery(all, "ID:5751172").firstOrNull()?.userId)
        assertEquals("u2", GlobalUserSearchStore.rankPublicProfilesByQuery(all, "#111111").firstOrNull()?.userId)
        assertEquals("u3", GlobalUserSearchStore.rankPublicProfilesByQuery(all, "vip786").firstOrNull()?.userId)
        assertEquals("u3", GlobalUserSearchStore.rankPublicProfilesByQuery(all, "ID:VIP786").firstOrNull()?.userId)
        assertEquals("VIP786", formatPureNumericId("ID:VIP786"))
        assertEquals("111111", formatPureNumericId("#111111"))
    }

    @Test
    fun ownerUnlimitedCoinAdjustmentSupportsMultiBillionAmounts() {
        val res = WalletEconomyCalculator.computeAdminCoinAdjustment(
            currentCoinsBalance = 5_000_000_000L,
            amountCoins = 25_000_000_000L,
            direction = "add"
        ).getOrThrow()
        assertEquals(30_000_000_000L, res.newBalance)
    }

    @Test
    fun stalePartyAndVideoGhostRoomsDisappearWhileActiveAudioAndVideoStayStrictlySeparated() {
        val now = 1_760_000_000_000L
        LiveRoomLifecycleEngine.calibrateServerClockOffset(now, now)

        val activeParty = LiveRoom(
            id = "party_live_1",
            hostUid = "host_party_1",
            roomType = "voice_party",
            status = "live",
            lastHeartbeatMillis = now - 10_000L,
            updatedAt = Timestamp(Date(now - 8_000L))
        )
        val stalePartyOneMin = LiveRoom(
            id = "party_stale_1m",
            hostUid = "host_party_2",
            roomType = "voice_party",
            status = "live",
            lastHeartbeatMillis = now - 65_000L,
            updatedAt = Timestamp(Date(now - 65_000L))
        )
        val stalePartyYesterday = LiveRoom(
            id = "party_stale_24h",
            hostUid = "host_party_3",
            roomType = "voice_party",
            status = "live",
            lastHeartbeatMillis = now - 24L * 60L * 60L * 1000L,
            updatedAt = Timestamp(Date(now - 24L * 60L * 60L * 1000L))
        )
        val activeVideo = LiveRoom(
            id = "video_live_1",
            hostUid = "host_video_1",
            roomType = "video",
            status = "live",
            lastHeartbeatMillis = now - 12_000L,
            updatedAt = Timestamp(Date(now - 10_000L))
        )
        val endedVideo = activeVideo.copy(id = "video_ended_1", hostUid = "host_video_2", status = "ended")
        val all = listOf(activeParty, stalePartyOneMin, stalePartyYesterday, activeVideo, endedVideo)

        val partyFeed = LiveRoomLifecycleEngine.filterActiveAudioPartyRooms(all, now)
        val videoFeed = LiveRoomLifecycleEngine.filterActiveVideoRooms(all, now)

        assertEquals(listOf("party_live_1"), partyFeed.map { it.id })
        assertEquals(listOf("video_live_1"), videoFeed.map { it.id })
    }

    @Test
    fun coinSellerCountryHelperResolvesFlagsAndStrictCountryCodes() {
        val pk = com.example.ui.screens.CoinSellerCountryHelper.resolveCountry("PK")
        val india = com.example.ui.screens.CoinSellerCountryHelper.resolveCountry("India")
        assertEquals("PK", pk.isoCode)
        assertEquals("🇵🇰", pk.flag)
        assertEquals("IN", india.isoCode)
        assertEquals("🇮🇳", india.flag)
        assertTrue(com.example.ui.screens.CoinSellerCountryHelper.presetBanksForCountry("PK").contains("Easypaisa"))
        assertTrue(com.example.ui.screens.CoinSellerCountryHelper.presetBanksForCountry("IN").contains("UPI"))
    }

    @Test
    fun ownerIdSearchHandlesUrduDigitsBidiMarksPrefixedAndSelfAccount() {
        val ceoProfile = com.example.data.UserProfile(
            id = "ceo_uid_999",
            userId = "ceo_uid_999",
            lalaId = "5751172",
            displayName = "Abdul Rouf CEO",
            email = "abudulrouf31@gmail.com",
            role = "ceo"
        )
        val prefixedLegacyUser = ceoProfile.copy(
            id = "legacy_uid_1",
            userId = "legacy_uid_1",
            lalaId = "ID: 8822446",
            displayName = "Legacy Host"
        )

        // Urdu digits (۵۷۵۱۱۷۲) & Arabic-Indic digits (٥٧٥١١٧٢)
        assertTrue(com.example.data.CeoAdminEconomyEngine.matchUser(ceoProfile, "۵۷۵۱۱۷۲").matched)
        assertTrue(com.example.data.CeoAdminEconomyEngine.matchUser(ceoProfile, "٥٧٥١١٧٢").matched)
        // Invisible BiDi / zero-width marks pasted from RTL UI
        assertTrue(com.example.data.CeoAdminEconomyEngine.matchUser(ceoProfile, "\u200EID: 5751172\u200F").matched)
        assertTrue(com.example.data.CeoAdminEconomyEngine.matchUser(ceoProfile, "\uFEFF575 1172\u200B").matched)
        // Legacy stored ID with "ID: " prefix matched by pure numeric query
        assertTrue(com.example.data.CeoAdminEconomyEngine.matchUser(prefixedLegacyUser, "8822446").matched)
        // Email & Display Name matching
        assertTrue(com.example.data.CeoAdminEconomyEngine.matchUser(ceoProfile, "ABUDULROUF31@GMAIL.COM").matched)
        assertTrue(com.example.data.CeoAdminEconomyEngine.matchUser(ceoProfile, "Abdul Rouf").matched)
    }
}

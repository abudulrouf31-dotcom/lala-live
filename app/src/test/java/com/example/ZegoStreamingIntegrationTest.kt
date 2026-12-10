package com.example

import com.example.data.LiveRoom
import com.example.data.LiveRoomSeat
import com.example.data.live.ActiveSeatLock
import com.example.live.zego.ZegoClientConfig
import com.example.live.zego.ZegoConnectionState
import com.example.live.zego.ZegoSeatAudioSyncPlanner
import com.example.live.zego.ZegoSeatSyncCommand
import com.example.live.zego.ZegoSessionUiState
import com.example.live.zego.ZegoStreamNaming
import com.example.live.zego.ZegoStreamRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZegoStreamingIntegrationTest {

    @Test
    fun configValidator_rejectsZeroAppId_httpUrl_andLocalhostOrPrivateIps() {
        assertFalse(ZegoClientConfig.fromStrings("0", "https://token.lalalive.example/api/zego/token").isConfigured)
        assertFalse(ZegoClientConfig.fromStrings("", "https://token.lalalive.example/api/zego/token").isConfigured)
        assertFalse(ZegoClientConfig.fromStrings("123456", "").isConfigured)
        assertFalse(ZegoClientConfig.fromStrings("123456", "http://token.lalalive.example/api/zego/token").isConfigured)
        assertFalse(ZegoClientConfig.fromStrings("123456", "https://localhost:8080/api/zego/token").isConfigured)
        assertFalse(ZegoClientConfig.fromStrings("123456", "https://127.0.0.1/api/zego/token").isConfigured)
        assertFalse(ZegoClientConfig.fromStrings("123456", "https://10.0.2.2/api/zego/token").isConfigured)
        assertFalse(ZegoClientConfig.fromStrings("123456", "https://192.168.1.50/api/zego/token").isConfigured)

        val valid = ZegoClientConfig.fromStrings("1842901234", "https://zego-token.lalalive.app/api/zego/token")
        assertTrue(valid.isConfigured)
        assertTrue(valid.usesTokenServer)
        assertFalse(valid.usesAppSignAuth)
        assertNull(valid.validationError)
        assertEquals(1842901234L, valid.appId)

        val validAppSign = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
        val appSignConfig = ZegoClientConfig.fromStrings("1842901234", "UNCONFIGURED", validAppSign)
        assertTrue(appSignConfig.isConfigured)
        assertTrue(appSignConfig.usesAppSignAuth)
        assertFalse(appSignConfig.usesTokenServer)
        assertNull(appSignConfig.validationError)

        val wssFallbackConfig = ZegoClientConfig.fromStrings(
            "1842901234",
            "wss://webliveroom1842901234-api.coolzcloud.com/ws",
            validAppSign
        )
        assertTrue(wssFallbackConfig.isConfigured)
        assertTrue(wssFallbackConfig.usesAppSignAuth)
        assertFalse(wssFallbackConfig.usesTokenServer)
        assertNull(wssFallbackConfig.validationError)

        val invalidAppSign = ZegoClientConfig.fromStrings("1842901234", "UNCONFIGURED", "short-invalid-sign")
        assertFalse(invalidAppSign.isConfigured)
        assertNotNull(invalidAppSign.validationError)
    }

    @Test
    fun streamNaming_producesSanitizedDeterministicHostAndSpeakerIds() {
        val hostStream = ZegoStreamNaming.streamIdFor("room#100!", "uid@Host/99", isHost = true)
        assertTrue(hostStream.startsWith("lala_room100_host_uidHost99"))
        assertTrue(ZegoStreamNaming.isHostStreamId(hostStream))
        assertEquals("uidHost99", ZegoStreamNaming.parseOwnerUidPrefix(hostStream))

        val speakerStream = ZegoStreamNaming.streamIdFor("party_room_8", "user_42", isHost = false)
        assertEquals("lala_party_room_8_u_user_42", speakerStream)
        assertFalse(ZegoStreamNaming.isHostStreamId(speakerStream))
        assertEquals("user_42", ZegoStreamNaming.parseOwnerUidPrefix(speakerStream))
    }

    @Test
    fun seatSyncPlanner_upgradesAudienceToPublisherWhenSeatAcquired_andStopsWhenKickedOrLeft() {
        val partyRoom = LiveRoom(
            id = "party_room_1",
            hostUid = "host_uid",
            hostName = "Host",
            roomType = "voice_party",
            videoParty = false
        )
        val seatedState = listOf(
            LiveRoomSeat(id = "seat_1", seatNumber = 1, occupantUid = "host_uid", occupantName = "Host"),
            LiveRoomSeat(id = "seat_2", seatNumber = 2, occupantUid = "guest_uid", occupantName = "Guest", muted = false)
        )
        val lock = ActiveSeatLock(userId = "guest_uid", roomId = "party_room_1", seatId = "seat_2", seatNumber = 2)

        val connectedAudience = ZegoSessionUiState(
            isConfigured = true,
            connectionState = ZegoConnectionState.CONNECTED,
            activeRoomId = "party_room_1",
            role = ZegoStreamRole.AUDIENCE,
            isPublishing = false
        )

        // 1. Acquiring seat triggers UpgradeAndPublish with audio-only for voice party
        val acquireCmds = ZegoSeatAudioSyncPlanner.plan(
            room = partyRoom,
            currentUid = "guest_uid",
            seats = seatedState,
            activeSeatLock = lock,
            zegoState = connectedAudience
        )
        assertEquals(1, acquireCmds.size)
        val upgrade = acquireCmds.first() as ZegoSeatSyncCommand.UpgradeAndPublish
        assertEquals("party_room_1", upgrade.roomId)
        assertFalse(upgrade.enableVideo)
        assertFalse(upgrade.micMuted)

        // 2. Host mutes guest seat -> enforces local mic mute immediately
        val hostMutedSeats = seatedState.map {
            if (it.id == "seat_2") it.copy(muted = true, hostMuted = true) else it
        }
        val publishingCohost = connectedAudience.copy(
            role = ZegoStreamRole.COHOST_SEATED,
            isPublishing = true,
            cameraEnabled = false,
            micMuted = false
        )
        val muteCmds = ZegoSeatAudioSyncPlanner.plan(
            room = partyRoom,
            currentUid = "guest_uid",
            seats = hostMutedSeats,
            activeSeatLock = lock,
            zegoState = publishingCohost
        )
        assertEquals(1, muteCmds.size)
        val muteCmd = muteCmds.first() as ZegoSeatSyncCommand.ApplyMicMute
        assertTrue(muteCmd.muted)
        assertTrue(muteCmd.forcedByHost)

        // 3. Host kicks guest or guest leaves seat -> immediately downgrades and stops publishing
        val kickedSeats = seatedState.map {
            if (it.id == "seat_2") it.copy(occupantUid = null, occupantName = null) else it
        }
        val kickCmds = ZegoSeatAudioSyncPlanner.plan(
            room = partyRoom,
            currentUid = "guest_uid",
            seats = kickedSeats,
            activeSeatLock = null,
            zegoState = publishingCohost
        )
        assertEquals(1, kickCmds.size)
        val downgrade = kickCmds.first() as ZegoSeatSyncCommand.DowngradeStopPublish
        assertEquals("party_room_1", downgrade.roomId)
    }

    @Test
    fun seatSyncPlanner_enablesVideoPublishingForVideoPartySeat_andNeverDowngradesHost() {
        val videoPartyRoom = LiveRoom(
            id = "vparty_7",
            hostUid = "host_uid",
            roomType = "voice_party",
            videoParty = true
        )
        val seats = listOf(
            LiveRoomSeat(id = "seat_1", seatNumber = 1, occupantUid = "host_uid", muted = false, videoEnabled = true),
            LiveRoomSeat(id = "seat_2", seatNumber = 2, occupantUid = "cohost_9", muted = false, videoEnabled = true)
        )
        val lock = ActiveSeatLock(userId = "cohost_9", roomId = "vparty_7", seatId = "seat_2", seatNumber = 2)

        val cmds = ZegoSeatAudioSyncPlanner.plan(
            room = videoPartyRoom,
            currentUid = "cohost_9",
            seats = seats,
            activeSeatLock = lock,
            zegoState = ZegoSessionUiState(
                isConfigured = true,
                connectionState = ZegoConnectionState.CONNECTED,
                activeRoomId = "vparty_7",
                role = ZegoStreamRole.AUDIENCE,
                isPublishing = false
            )
        )
        val upgrade = cmds.firstOrNull() as? ZegoSeatSyncCommand.UpgradeAndPublish
        assertNotNull(upgrade)
        assertTrue(upgrade!!.enableVideo)

        // Host publishing is never downgraded even if seat list temporarily refreshes empty
        val hostCmds = ZegoSeatAudioSyncPlanner.plan(
            room = videoPartyRoom,
            currentUid = "host_uid",
            seats = emptyList(),
            activeSeatLock = null,
            zegoState = ZegoSessionUiState(
                isConfigured = true,
                connectionState = ZegoConnectionState.CONNECTED,
                activeRoomId = "vparty_7",
                role = ZegoStreamRole.HOST,
                isPublishing = true
            )
        )
        assertTrue(hostCmds.isEmpty())
    }
}

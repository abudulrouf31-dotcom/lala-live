package com.example

import com.example.data.LiveRoom
import com.example.data.LiveRoomSeat
import com.example.data.live.ActiveSeatLock
import com.example.data.live.SeatExclusivityCoordinator
import com.example.data.live.SeatOpResult
import com.example.data.live.VideoCallSeatPolicy
import com.example.live.zego.ZegoConnectionState
import com.example.live.zego.ZegoSeatAudioSyncPlanner
import com.example.live.zego.ZegoSeatSyncCommand
import com.example.live.zego.ZegoSessionUiState
import com.example.live.zego.ZegoStreamRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase3AudioSeatsAndVideoCallTest {

    private fun connectedAudienceState(roomId: String, isVideoRoom: Boolean): ZegoSessionUiState =
        ZegoSessionUiState(
            isConfigured = true,
            connectionState = ZegoConnectionState.CONNECTED,
            activeRoomId = roomId,
            role = ZegoStreamRole.AUDIENCE,
            isVideoRoom = isVideoRoom,
            isPublishing = false,
            cameraEnabled = false,
            micMuted = true
        )

    private fun connectedSeatedState(
        roomId: String,
        isVideoRoom: Boolean,
        cameraEnabled: Boolean,
        micMuted: Boolean = false
    ): ZegoSessionUiState = ZegoSessionUiState(
        isConfigured = true,
        connectionState = ZegoConnectionState.CONNECTED,
        activeRoomId = roomId,
        role = ZegoStreamRole.COHOST_SEATED,
        isVideoRoom = isVideoRoom,
        isPublishing = true,
        cameraEnabled = cameraEnabled,
        micMuted = micMuted
    )

    @Test
    fun acceptedAudioPartySeatUpgradesAudienceToAudioOnlyPublisher() {
        val room = LiveRoom(
            id = "party_101",
            hostUid = "host_1",
            roomType = "voice_party",
            videoParty = false,
            seatCount = 8,
            status = "live"
        )
        val seat2 = LiveRoomSeat(
            id = "seat_2",
            roomId = room.id,
            hostUid = room.hostUid,
            seatNumber = 2,
            occupantUid = "user_guest_1",
            occupantName = "Guest 1",
            videoEnabled = false,
            muted = false
        )
        val lock = ActiveSeatLock(userId = "user_guest_1", roomId = room.id, seatId = "seat_2", seatNumber = 2)

        val commands = ZegoSeatAudioSyncPlanner.plan(
            room = room,
            currentUid = "user_guest_1",
            seats = listOf(seat2),
            activeSeatLock = lock,
            zegoState = connectedAudienceState(room.id, isVideoRoom = false)
        )

        assertEquals(
            listOf(
                ZegoSeatSyncCommand.UpgradeAndPublish(
                    roomId = room.id,
                    enableVideo = false,
                    micMuted = false
                )
            ),
            commands
        )
    }

    @Test
    fun acceptedVideoCallGuestPublishesCameraAndAudioInVideoLiveRoom() {
        val videoRoom = LiveRoom(
            id = "video_202",
            hostUid = "host_1",
            roomType = "video",
            videoParty = false,
            seatCount = 4,
            status = "live"
        )
        val guestSeat = LiveRoomSeat(
            id = "seat_2",
            roomId = videoRoom.id,
            hostUid = videoRoom.hostUid,
            seatNumber = 2,
            occupantUid = "guest_uid_2",
            occupantName = "Guest Two",
            videoEnabled = true,
            muted = false
        )
        val lock = ActiveSeatLock(userId = "guest_uid_2", roomId = videoRoom.id, seatId = "seat_2", seatNumber = 2)

        val commands = ZegoSeatAudioSyncPlanner.plan(
            room = videoRoom,
            currentUid = "guest_uid_2",
            seats = listOf(guestSeat),
            activeSeatLock = lock,
            zegoState = connectedAudienceState(videoRoom.id, isVideoRoom = true)
        )

        assertEquals(
            listOf(
                ZegoSeatSyncCommand.UpgradeAndPublish(
                    roomId = videoRoom.id,
                    enableVideo = true,
                    micMuted = false
                )
            ),
            commands
        )
    }

    @Test
    fun seatedGuestMuteCameraToggleAndLeaveOrKickProduceExactZegoCommands() {
        val videoRoom = LiveRoom(
            id = "video_303",
            hostUid = "host_1",
            roomType = "video",
            seatCount = 4,
            status = "live"
        )
        val guestSeatMutedAndCamOff = LiveRoomSeat(
            id = "seat_2",
            roomId = videoRoom.id,
            hostUid = videoRoom.hostUid,
            seatNumber = 2,
            occupantUid = "guest_uid_2",
            occupantName = "Guest Two",
            videoEnabled = false,
            muted = true,
            hostMuted = true
        )
        val lock = ActiveSeatLock(userId = "guest_uid_2", roomId = videoRoom.id, seatId = "seat_2", seatNumber = 2)

        val updateCommands = ZegoSeatAudioSyncPlanner.plan(
            room = videoRoom,
            currentUid = "guest_uid_2",
            seats = listOf(guestSeatMutedAndCamOff),
            activeSeatLock = lock,
            zegoState = connectedSeatedState(videoRoom.id, isVideoRoom = true, cameraEnabled = true, micMuted = false)
        )
        assertTrue(ZegoSeatSyncCommand.ApplyMicMute(muted = true, forcedByHost = true) in updateCommands)
        assertTrue(ZegoSeatSyncCommand.ApplyVideoToggle(enabled = false) in updateCommands)

        // When host kicks guest or guest leaves seat -> immediate downgrade & hardware release
        val removedCommands = ZegoSeatAudioSyncPlanner.plan(
            room = videoRoom,
            currentUid = "guest_uid_2",
            seats = emptyList(),
            activeSeatLock = null,
            zegoState = connectedSeatedState(videoRoom.id, isVideoRoom = true, cameraEnabled = false, micMuted = true)
        )
        assertEquals(listOf(ZegoSeatSyncCommand.DowngradeStopPublish(videoRoom.id)), removedCommands)
    }

    @Test
    fun videoCallPolicyStrictlyEnforcesMaxFourParticipantsIncludingHost() {
        val videoRoom = LiveRoom(
            id = "video_4p",
            hostUid = "host_1",
            roomType = "video",
            seatCount = 4,
            status = "live"
        )
        val hostSeat = LiveRoomSeat(id = "seat_1", roomId = videoRoom.id, hostUid = "host_1", seatNumber = 1, occupantUid = "host_1")

        // Empty guest slots: first guest always gets seat #2 (never steals host's seat #1)
        assertEquals(1, VideoCallSeatPolicy.totalParticipantCount(videoRoom, listOf(hostSeat)))
        assertEquals(2, VideoCallSeatPolicy.resolveNextGuestSeatNumber(videoRoom, listOf(hostSeat), "guest_a"))

        val seat2 = LiveRoomSeat(id = "seat_2", roomId = videoRoom.id, hostUid = "host_1", seatNumber = 2, occupantUid = "guest_a")
        val seat3 = LiveRoomSeat(id = "seat_3", roomId = videoRoom.id, hostUid = "host_1", seatNumber = 3, occupantUid = "guest_b")
        val seat4 = LiveRoomSeat(id = "seat_4", roomId = videoRoom.id, hostUid = "host_1", seatNumber = 4, occupantUid = "guest_c")

        assertEquals(3, VideoCallSeatPolicy.resolveNextGuestSeatNumber(videoRoom, listOf(hostSeat, seat2), "guest_b"))
        assertEquals(4, VideoCallSeatPolicy.resolveNextGuestSeatNumber(videoRoom, listOf(hostSeat, seat2, seat3), "guest_c"))

        // At 4/4 (Host + 3 guests), a 5th participant MUST be rejected
        val fullSeats = listOf(hostSeat, seat2, seat3, seat4)
        assertEquals(4, VideoCallSeatPolicy.totalParticipantCount(videoRoom, fullSeats))
        assertFalse(VideoCallSeatPolicy.canAdmitGuest(videoRoom, fullSeats, "guest_d"))
        assertNull(VideoCallSeatPolicy.resolveNextGuestSeatNumber(videoRoom, fullSeats, "guest_d"))

        // Already-seated guest stays admitted and maps to their existing seat
        assertTrue(VideoCallSeatPolicy.canAdmitGuest(videoRoom, fullSeats, "guest_b"))
        assertEquals(3, VideoCallSeatPolicy.resolveNextGuestSeatNumber(videoRoom, fullSeats, "guest_b"))

        // Once guest_b leaves or is removed, seat #3 opens immediately for guest_d
        val afterRemoval = listOf(hostSeat, seat2, seat3.copy(occupantUid = null), seat4)
        assertEquals(3, VideoCallSeatPolicy.totalParticipantCount(videoRoom, afterRemoval))
        assertTrue(VideoCallSeatPolicy.canAdmitGuest(videoRoom, afterRemoval, "guest_d"))
        assertEquals(3, VideoCallSeatPolicy.resolveNextGuestSeatNumber(videoRoom, afterRemoval, "guest_d"))
    }

    @Test
    fun seatExclusivityPreventsDuplicateSeatsInSameRoomAndAcrossRooms() {
        val coordinator = SeatExclusivityCoordinator()
        val now = 1_700_000_000_000L
        coordinator.registerRoomSeats("room_a", "host_a", seatCount = 8)
        coordinator.registerRoomSeats("room_b", "host_b", seatCount = 8)

        val first = coordinator.acquireOrSwitchSeat("user_1", "Alice", "sess_1", "room_a", "seat_2", now)
        assertTrue(first is SeatOpResult.Acquired)

        // Switching to seat_4 in the SAME room must release seat_2 automatically (no duplicate seats)
        val switchedSameRoom = coordinator.acquireOrSwitchSeat("user_1", "Alice", "sess_1", "room_a", "seat_4", now + 1_000L)
        assertTrue(switchedSameRoom is SeatOpResult.Acquired)
        assertEquals("seat_2", (switchedSameRoom as SeatOpResult.Acquired).releasedPreviousSeatId)
        assertNull(coordinator.getSeat("room_a", "seat_2")?.occupantUid)
        assertEquals("user_1", coordinator.getSeat("room_a", "seat_4")?.occupantUid)
        assertEquals(1, coordinator.activeSeatCountForUser("user_1", now + 1_000L))

        // Switching to room_b must release room_a's seat_4 automatically
        val switchedCrossRoom = coordinator.acquireOrSwitchSeat("user_1", "Alice", "sess_1", "room_b", "seat_3", now + 2_000L)
        assertTrue(switchedCrossRoom is SeatOpResult.Acquired)
        assertNull(coordinator.getSeat("room_a", "seat_4")?.occupantUid)
        assertEquals("user_1", coordinator.getSeat("room_b", "seat_3")?.occupantUid)
        assertEquals(1, coordinator.activeSeatCountForUser("user_1", now + 2_000L))
    }
}

package com.example

import com.example.data.LiveRoom
import com.example.data.live.HostStartResolution
import com.example.data.live.MinimizedLiveSession
import com.example.data.live.SeatExclusivityCoordinator
import com.example.data.live.SeatOpResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

/**
 * Phase 3 Unit Tests — Live Session Lifecycle, Minimize Without Ending, Duplicate Room Prevention,
 * and Atomic Single-Seat Exclusivity (`ONE USER = ONE ACTIVE SEAT`) including multi-thread races.
 */
class LiveSessionAndSeatTest {

    private fun sampleLiveRoom(id: String, hostUid: String, status: String = "live"): LiveRoom =
        LiveRoom(
            id = id,
            hostUid = hostUid,
            hostName = "Host $hostUid",
            title = "Room $id",
            status = status,
            roomType = "voice_party",
            seatCount = 8
        )

    @Test
    fun duplicateLiveRoomPrevention_resumesMinimizedOrExistingLive() {
        val room1 = sampleLiveRoom("room_1", "host_1", status = "live")
        val mini = MinimizedLiveSession(
            room = room1,
            isHost = true,
            cameraEnabled = true,
            micMuted = false,
            useFrontCamera = true,
            startedAtMillis = 1_000L,
            baseElapsedSeconds = 42,
            occupiedSeatId = "seat_1",
            occupiedSeatNumber = 1
        )

        // 1. Minimized live room takes precedence
        val res1 = SeatExclusivityCoordinator.resolveHostStartAction("host_1", mini, emptyList())
        assertTrue(res1 is HostStartResolution.ResumeExistingLive)
        assertEquals("room_1", (res1 as HostStartResolution.ResumeExistingLive).room.id)

        // 2. Active room on server prevents duplicate live creation
        val res2 = SeatExclusivityCoordinator.resolveHostStartAction("host_1", null, listOf(room1))
        assertTrue(res2 is HostStartResolution.ResumeExistingLive)
        assertEquals("room_1", (res2 as HostStartResolution.ResumeExistingLive).room.id)

        // 3. Ended rooms allow creating a fresh broadcast
        val endedRoom = sampleLiveRoom("room_old", "host_1", status = "ended")
        val res3 = SeatExclusivityCoordinator.resolveHostStartAction("host_1", null, listOf(endedRoom))
        assertEquals(HostStartResolution.CreateNewLive, res3)
    }

    @Test
    fun minimizeSession_advancesElapsedTimerWithoutDroppingState() {
        val room = sampleLiveRoom("room_mini", "host_1")
        val mini = MinimizedLiveSession(
            room = room,
            isHost = true,
            cameraEnabled = true,
            micMuted = false,
            useFrontCamera = true,
            startedAtMillis = 10_000L,
            baseElapsedSeconds = 120,
            occupiedSeatId = "seat_1",
            occupiedSeatNumber = 1
        )
        assertEquals(120, mini.currentElapsedSeconds(10_000L))
        assertEquals(155, mini.currentElapsedSeconds(45_000L))
        assertEquals("seat_1", mini.occupiedSeatId)
        assertEquals(1, mini.occupiedSeatNumber)
    }

    @Test
    fun oneUserOneActiveSeat_sameRoomSwitchAutomaticallyReleasesPreviousSeat() {
        val coord = SeatExclusivityCoordinator(leaseDurationMillis = 45_000L)
        coord.registerRoomSeats("room_a", "host_a", 8)

        val t0 = 1_000_000L
        val join2 = coord.acquireOrSwitchSeat("user_1", "Ali", "sess_1", "room_a", "seat_2", t0)
        assertTrue(join2 is SeatOpResult.Acquired)
        assertEquals(1, coord.activeSeatCountForUser("user_1", t0))

        // Switching to seat_5 in same room must atomically clear seat_2
        val join5 = coord.acquireOrSwitchSeat("user_1", "Ali", "sess_1", "room_a", "seat_5", t0 + 1000)
        assertTrue(join5 is SeatOpResult.Acquired)
        val acq5 = join5 as SeatOpResult.Acquired
        assertEquals("room_a", acq5.releasedPreviousRoomId)
        assertEquals("seat_2", acq5.releasedPreviousSeatId)

        assertNull(coord.getSeat("room_a", "seat_2")?.occupantUid)
        assertEquals("user_1", coord.getSeat("room_a", "seat_5")?.occupantUid)
        assertEquals(1, coord.activeSeatCountForUser("user_1", t0 + 1000))
        assertEquals("seat_5", coord.getActiveLock("user_1")?.seatId)
    }

    @Test
    fun oneUserOneActiveSeat_crossRoomAndMultiDeviceSessionsNeverDuplicateUser() {
        val coord = SeatExclusivityCoordinator(leaseDurationMillis = 45_000L)
        coord.registerRoomSeats("room_a", "host_a", 8)
        coord.registerRoomSeats("room_b", "host_b", 8)

        val t0 = 2_000_000L
        coord.acquireOrSwitchSeat("user_1", "Ali", "device_A_sess", "room_a", "seat_3", t0)
        assertEquals("user_1", coord.getSeat("room_a", "seat_3")?.occupantUid)

        // Same user logs in from second device and takes a seat in Room B -> Room A seat_3 MUST be released!
        val crossJoin = coord.acquireOrSwitchSeat("user_1", "Ali", "device_B_sess", "room_b", "seat_4", t0 + 500)
        assertTrue(crossJoin is SeatOpResult.Acquired)
        val acq = crossJoin as SeatOpResult.Acquired
        assertEquals("room_a", acq.releasedPreviousRoomId)
        assertEquals("seat_3", acq.releasedPreviousSeatId)

        assertNull(coord.getSeat("room_a", "seat_3")?.occupantUid)
        assertEquals("user_1", coord.getSeat("room_b", "seat_4")?.occupantUid)
        assertEquals("device_B_sess", coord.getActiveLock("user_1")?.sessionId)
        assertEquals(1, coord.activeSeatCountForUser("user_1", t0 + 500))

        // Old device session heartbeat MUST be rejected because active session changed
        assertFalse(coord.heartbeat("user_1", "device_A_sess", backgrounded = false, nowMillis = t0 + 2000))
    }

    @Test
    fun occupiedAndLockedSeatConflicts_rejectedCleanly() {
        val coord = SeatExclusivityCoordinator(leaseDurationMillis = 45_000L)
        coord.registerRoomSeats("room_a", "host_a", 4)
        coord.setSeatLocked("room_a", "seat_4", locked = true)

        val t0 = 3_000_000L
        val ok = coord.acquireOrSwitchSeat("user_1", "Ali", "s1", "room_a", "seat_2", t0)
        assertTrue(ok is SeatOpResult.Acquired)

        // Another user tries to take occupied seat_2
        val conflict = coord.acquireOrSwitchSeat("user_2", "Sara", "s2", "room_a", "seat_2", t0 + 1000)
        assertTrue(conflict is SeatOpResult.Rejected)
        assertEquals("user_1", coord.getSeat("room_a", "seat_2")?.occupantUid)

        // Non-host user tries to take locked seat_4
        val lockedConflict = coord.acquireOrSwitchSeat("user_2", "Sara", "s2", "room_a", "seat_4", t0 + 1000)
        assertTrue(lockedConflict is SeatOpResult.Rejected)

        // Host can still occupy locked seat
        val hostJoin = coord.acquireOrSwitchSeat("host_a", "Host", "sh", "room_a", "seat_4", t0 + 1000)
        assertTrue(hostJoin is SeatOpResult.Acquired)
    }

    @Test
    fun leaveSeat_hostKick_andUnauthorizedKick() {
        val coord = SeatExclusivityCoordinator(leaseDurationMillis = 45_000L)
        coord.registerRoomSeats("room_a", "host_a", 4)
        val t0 = 4_000_000L
        coord.acquireOrSwitchSeat("user_1", "Ali", "s1", "room_a", "seat_2", t0)

        // Random guest cannot kick user_1
        val badKick = coord.releaseSeat("room_a", "seat_2", actorUid = "random_guest")
        assertTrue(badKick is SeatOpResult.Rejected)
        assertEquals("user_1", coord.getSeat("room_a", "seat_2")?.occupantUid)

        // Host kicks user_1 -> immediately frees seat and global lock
        val hostKick = coord.releaseSeat("room_a", "seat_2", actorUid = "host_a")
        assertTrue(hostKick is SeatOpResult.Released)
        assertNull(coord.getSeat("room_a", "seat_2")?.occupantUid)
        assertNull(coord.getActiveLock("user_1"))
    }

    @Test
    fun heartbeatWhileMinimized_keepsSeatAlive_andExpiredLeaseAutoReclaims() {
        val coord = SeatExclusivityCoordinator(leaseDurationMillis = 45_000L)
        coord.registerRoomSeats("room_a", "host_a", 4)
        val t0 = 5_000_000L
        coord.acquireOrSwitchSeat("user_1", "Ali", "s1", "room_a", "seat_2", t0)

        // Backgrounded heartbeat at +30s extends lease to +75s
        assertTrue(coord.heartbeat("user_1", "s1", backgrounded = true, nowMillis = t0 + 30_000L))
        assertTrue(coord.getActiveLock("user_1")?.backgrounded == true)

        // At +60s (within extended 75s lease), user_1 can reconnect and restore exact seat
        val restored = coord.canRestoreSeatOnReconnect("user_1", "room_a", t0 + 60_000L)
        assertNotNull(restored)
        assertEquals("seat_2", restored?.seatId)

        // At +80s (past 75s expiry), lease is stale -> user_2 can reclaim seat cleanly!
        val reclaim = coord.acquireOrSwitchSeat("user_2", "Sara", "s2", "room_a", "seat_2", t0 + 80_000L)
        assertTrue(reclaim is SeatOpResult.Acquired)
        assertEquals("user_2", coord.getSeat("room_a", "seat_2")?.occupantUid)
        assertNull(coord.getActiveLock("user_1"))
    }

    @Test
    fun roomCloseCleanup_releasesAllSeatsAndLocks() {
        val coord = SeatExclusivityCoordinator(leaseDurationMillis = 45_000L)
        coord.registerRoomSeats("room_a", "host_a", 4)
        val t0 = 6_000_000L
        coord.acquireOrSwitchSeat("host_a", "Host", "sh", "room_a", "seat_1", t0)
        coord.acquireOrSwitchSeat("user_1", "Ali", "s1", "room_a", "seat_2", t0)
        coord.acquireOrSwitchSeat("user_2", "Sara", "s2", "room_a", "seat_3", t0)

        val cleared = coord.cleanupRoomOnClose("room_a")
        assertEquals(3, cleared)
        assertNull(coord.getActiveLock("host_a"))
        assertNull(coord.getActiveLock("user_1"))
        assertNull(coord.getActiveLock("user_2"))
        assertNull(coord.getSeat("room_a", "seat_2")?.occupantUid)
    }

    @Test
    fun concurrentRaceCondition_tenUsersRacingForSameSeat_strictlyOneWinner() {
        val coord = SeatExclusivityCoordinator(leaseDurationMillis = 45_000L)
        coord.registerRoomSeats("room_race", "host_r", 4)
        val t0 = 7_000_000L

        val threads = 10
        val executor = Executors.newFixedThreadPool(threads)
        val startGate = CountDownLatch(1)
        val tasks = (1..threads).map { idx ->
            Callable {
                startGate.await()
                coord.acquireOrSwitchSeat("racer_$idx", "Racer $idx", "sess_$idx", "room_race", "seat_2", t0)
            }
        }
        val futures = tasks.map { executor.submit(it) }
        startGate.countDown()
        val results = futures.map { it.get() }
        executor.shutdown()

        val winners = results.filterIsInstance<SeatOpResult.Acquired>()
        val rejected = results.filterIsInstance<SeatOpResult.Rejected>()
        assertEquals(1, winners.size)
        assertEquals(threads - 1, rejected.size)

        val winnerUid = coord.getSeat("room_race", "seat_2")?.occupantUid
        assertNotNull(winnerUid)
        assertEquals(1, coord.activeSeatCountForUser(winnerUid!!, t0))
    }
}

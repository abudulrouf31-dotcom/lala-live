package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.LiveRoom
import com.example.data.LiveRoomSeat
import com.example.data.UserProfile
import com.example.data.live.GoLiveReadinessGate
import com.example.data.live.LiveRoomLifecycleEngine
import com.example.ui.screens.GoLiveSetupScreen
import com.example.ui.screens.LiveLaunchConfig
import com.example.ui.screens.LiveRoomScreen
import com.example.ui.theme.LalaLiveTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Robolectric Compose UI verification for LALA LIVE:
 * 1. Party Mode launches instantaneously without requiring a cover photo, renders Party Room ambient stage lights,
 *    and displays the interactive Party Seat grid & Live HUD.
 * 2. Video Live launches instantaneously without requiring a cover photo and opens the Video Live Room HUD cleanly.
 * 3. GoLiveReadinessGate allows immediate launch with zero cover photo and even with a minimal fallback profile.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiveAndPartyLaunchRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testHostProfile = UserProfile(
        userId = "host_uid_party_1",
        lalaId = "20052849",
        displayName = "Ali Party Host",
        email = "ali@example.com",
        countryCode = "PK",
        countryName = "Pakistan",
        coverUri = null // Explicitly verify NO cover photo is required
    )

    @Test
    fun partyLiveModeOpensInstantlyWithStageLightsAndSeats() {
        var launchedConfig: LiveLaunchConfig? = null
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            LalaLiveTheme(darkTheme = false) {
                var activeRoom by remember { mutableStateOf<LiveRoom?>(null) }
                var activeSeats by remember { mutableStateOf<List<LiveRoomSeat>>(emptyList()) }

                val room = activeRoom
                if (room == null) {
                    GoLiveSetupScreen(
                        initialPartyMode = true,
                        profile = testHostProfile,
                        onBack = {},
                        onOpenRanking = {},
                        onLaunchConfigured = { cfg ->
                            launchedConfig = cfg
                            val created = LiveRoom(
                                id = "room_party_test_1",
                                hostUid = testHostProfile.userId,
                                hostName = testHostProfile.displayName,
                                hostLalaId = testHostProfile.lalaId,
                                title = cfg.title,
                                category = cfg.category,
                                roomType = cfg.roomType,
                                seatCount = cfg.seatCount,
                                status = "live",
                                lastHeartbeatMillis = System.currentTimeMillis(),
                                roomTheme = cfg.roomTheme,
                                videoParty = cfg.videoParty
                            )
                            activeSeats = (1..cfg.seatCount).map { idx ->
                                LiveRoomSeat(
                                    id = "seat_$idx",
                                    roomId = created.id,
                                    hostUid = created.hostUid,
                                    seatNumber = idx,
                                    occupantUid = if (idx == 1) testHostProfile.userId else null,
                                    occupantName = if (idx == 1) testHostProfile.displayName else null
                                )
                            }
                            activeRoom = created
                        }
                    )
                } else {
                    LiveRoomScreen(
                        currentUid = testHostProfile.userId,
                        room = room,
                        messages = emptyList(),
                        seats = activeSeats,
                        effectiveCoins = 1000L,
                        onSendChat = {},
                        onSendGift = { _, _ -> },
                        onSeatAction = { _, _ -> },
                        onReportRoom = {},
                        onEndOrLeave = {}
                    )
                }
            }
        }

        // Advance Compose frame without waiting forever on infinite animations
        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onNodeWithTag("party_room_stage_lights").assertExists()
        composeRule.onNodeWithTag("go_live_start_button").assertIsDisplayed().performClick()

        composeRule.mainClock.advanceTimeBy(300L)
        val cfg = launchedConfig
        assertNotNull("Party launch callback must fire immediately on tap", cfg)
        assertEquals("voice_party", cfg?.roomType)
        assertTrue("Party mode should configure seats", (cfg?.seatCount ?: 0) >= 6)

        // Verify the Party Live Room opened with stage lights ON, host HUD, and seat controls
        composeRule.onNodeWithTag("party_room_stage_lights").assertExists()
        composeRule.onNodeWithTag("live_host_profile_pill").assertExists()
        composeRule.onNodeWithTag("live_room_exit_button").assertExists()
        composeRule.onNodeWithTag("live_room_gift_button").assertExists()
    }

    @Test
    fun videoLiveModeOpensInstantlyWithoutCoverPhoto() {
        var launchedConfig: LiveLaunchConfig? = null
        composeRule.mainClock.autoAdvance = false

        composeRule.setContent {
            LalaLiveTheme(darkTheme = false) {
                var activeRoom by remember { mutableStateOf<LiveRoom?>(null) }

                val room = activeRoom
                if (room == null) {
                    GoLiveSetupScreen(
                        initialPartyMode = false,
                        profile = testHostProfile,
                        onBack = {},
                        onOpenRanking = {},
                        onLaunchConfigured = { cfg ->
                            launchedConfig = cfg
                            activeRoom = LiveRoom(
                                id = "room_video_test_1",
                                hostUid = testHostProfile.userId,
                                hostName = testHostProfile.displayName,
                                hostLalaId = testHostProfile.lalaId,
                                title = cfg.title,
                                category = cfg.category,
                                roomType = cfg.roomType,
                                seatCount = 0,
                                status = "live",
                                lastHeartbeatMillis = System.currentTimeMillis()
                            )
                        }
                    )
                } else {
                    LiveRoomScreen(
                        currentUid = testHostProfile.userId,
                        room = room,
                        messages = emptyList(),
                        seats = emptyList(),
                        effectiveCoins = 1000L,
                        onSendChat = {},
                        onSendGift = { _, _ -> },
                        onSeatAction = { _, _ -> },
                        onReportRoom = {},
                        onEndOrLeave = {}
                    )
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(300L)
        composeRule.onNodeWithTag("go_live_start_button").assertIsDisplayed().performClick()

        composeRule.mainClock.advanceTimeBy(300L)
        val cfg = launchedConfig
        assertNotNull("Video Live launch callback must fire immediately on tap", cfg)
        assertEquals("video", cfg?.roomType)
        assertTrue("Video Live room must classify strictly as Video room", LiveRoomLifecycleEngine.isVideoRoom(
            LiveRoom(id = "r_v", hostUid = "u1", roomType = cfg!!.roomType, status = "live", lastHeartbeatMillis = System.currentTimeMillis())
        ))

        // Verify the Video Live Room HUD opened cleanly
        composeRule.onNodeWithTag("live_host_profile_pill").assertExists()
        composeRule.onNodeWithTag("live_room_pk_toggle").assertExists()
        composeRule.onNodeWithTag("live_room_gift_button").assertExists()
        composeRule.onNodeWithTag("live_room_exit_button").assertExists()
    }

    @Test
    fun readinessGateAllowsImmediateGoLiveWithoutCoverOrLoadedProfile() {
        val fallbackProfile = UserProfile(
            userId = "new_host_uid",
            lalaId = "5012345",
            displayName = "Host",
            coverUri = null
        )
        val readiness = GoLiveReadinessGate.evaluate(
            profile = fallbackProfile,
            selectedCoverUri = null,
            requireFaceVerification = false,
            requireProfileAndCover = false,
            requireCoverPhoto = false
        )
        assertTrue("Go Live must be allowed without cover photo", readiness.canGoLive)
    }
}

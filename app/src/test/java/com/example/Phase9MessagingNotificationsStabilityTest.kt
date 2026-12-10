package com.example

import com.example.data.Conversation
import com.example.data.DirectMessage
import com.example.data.LiveRoom
import com.example.data.PublicProfile
import com.example.data.chat.ChatDeliveryStateMachine
import com.example.data.chat.ChatDeliveryStatus
import com.example.data.live.LiveRoomLifecycleEngine
import com.example.notifications.LalaNotificationPayload
import com.example.notifications.LalaNotificationType
import com.example.notifications.NotificationPreferences
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 9 JVM unit tests verifying:
 * - System message stripping & deduplication in normal chat threads
 * - Unread/read conversation tracking and monotonic receipt transitions
 * - Freshness-checked online presence (rejecting stale force-closed sessions)
 * - Notification type mapping, payload parsing, stable dedup IDs, and preference routing
 * - Ghost/stale/ended live room filtering
 */
class Phase9MessagingNotificationsStabilityTest {

    @Test
    fun `filterUserVisibleChatMessages removes system notices and deduplicates chronologically`() {
        val raw = listOf(
            DirectMessage(
                id = "m_sys_1",
                senderUid = "system",
                senderName = "System",
                text = "Welcome to LALA LIVE",
                msgType = "system",
                createdAt = Timestamp(100, 0)
            ),
            DirectMessage(
                id = "m_sys_2",
                senderUid = "u1",
                senderName = "LALA Safety",
                text = "Safety reminder",
                msgType = "system_notice",
                createdAt = Timestamp(101, 0)
            ),
            DirectMessage(
                id = "m_2",
                senderUid = "u2",
                senderName = "Bob",
                text = "Second message",
                msgType = "text",
                createdAt = Timestamp(200, 0)
            ),
            DirectMessage(
                id = "m_1",
                senderUid = "u1",
                senderName = "Alice",
                text = "First message",
                msgType = "text",
                createdAt = Timestamp(150, 0)
            ),
            DirectMessage(
                id = "m_1",
                senderUid = "u1",
                senderName = "Alice",
                text = "First message duplicate",
                msgType = "text",
                createdAt = Timestamp(150, 0)
            )
        )

        val cleaned = ChatDeliveryStateMachine.filterUserVisibleChatMessages(raw)
        assertEquals(2, cleaned.size)
        assertEquals("m_1", cleaned[0].id)
        assertEquals("m_2", cleaned[1].id)
        assertTrue(ChatDeliveryStateMachine.isSystemChatMessage(raw[0]))
        assertTrue(ChatDeliveryStateMachine.isSystemChatMessage(raw[1]))
        assertFalse(ChatDeliveryStateMachine.isSystemChatMessage(raw[2]))
    }

    @Test
    fun `conversation unread predicate and monotonic receipt transitions`() {
        val convFromBob = Conversation(
            id = "c1",
            participantUids = listOf("alice", "bob"),
            lastSenderUid = "bob",
            lastReadBy = listOf("bob")
        )
        assertTrue(ChatDeliveryStateMachine.isConversationUnread(convFromBob, "alice"))
        assertFalse(ChatDeliveryStateMachine.isConversationUnread(convFromBob, "bob"))

        val convReadByAlice = convFromBob.copy(lastReadBy = listOf("bob", "alice"))
        assertFalse(ChatDeliveryStateMachine.isConversationUnread(convReadByAlice, "alice"))

        // Monotonic receipt progression: sent -> delivered -> read (never regresses)
        assertEquals("delivered", ChatDeliveryStateMachine.nextStatusOrNull("sent", ChatDeliveryStatus.DELIVERED))
        assertEquals("read", ChatDeliveryStateMachine.nextStatusOrNull("delivered", ChatDeliveryStatus.READ))
        assertNull(ChatDeliveryStateMachine.nextStatusOrNull("read", ChatDeliveryStatus.DELIVERED))
        assertNull(ChatDeliveryStateMachine.nextStatusOrNull("read", ChatDeliveryStatus.SENT))
    }

    @Test
    fun `presence freshness rejects stale online flags after 3 minutes`() {
        val nowMs = 1_750_000_000_000L
        val freshSec = (nowMs - 45_000L) / 1000L
        val staleSec = (nowMs - 6L * 60_000L) / 1000L

        val freshUser = PublicProfile(
            userId = "u1",
            displayName = "Alice",
            online = true,
            updatedAt = Timestamp(freshSec, 0)
        )
        val staleUser = PublicProfile(
            userId = "u2",
            displayName = "Bob",
            online = true,
            updatedAt = Timestamp(staleSec, 0)
        )
        val offlineUser = PublicProfile(
            userId = "u3",
            displayName = "Cara",
            online = false,
            updatedAt = Timestamp(freshSec, 0)
        )

        assertTrue(ChatDeliveryStateMachine.isEffectivelyOnline(freshUser, nowMs))
        assertEquals("Online", ChatDeliveryStateMachine.formatPresenceLabel(freshUser, false, nowMs))

        assertFalse(ChatDeliveryStateMachine.isEffectivelyOnline(staleUser, nowMs))
        assertEquals("Last seen 6m ago", ChatDeliveryStateMachine.formatPresenceLabel(staleUser, false, nowMs))

        assertFalse(ChatDeliveryStateMachine.isEffectivelyOnline(offlineUser, nowMs))
        assertEquals("Typing...", ChatDeliveryStateMachine.formatPresenceLabel(staleUser, true, nowMs))
    }

    @Test
    fun `notification types, payload parsing, stable IDs, and preferences cover all Phase 9 categories`() {
        assertEquals(LalaNotificationType.FOLLOWER, LalaNotificationType.fromWire("new_follower"))
        assertEquals(LalaNotificationType.HOST_LIVE, LalaNotificationType.fromWire("live_started"))
        assertEquals(LalaNotificationType.GIFT, LalaNotificationType.fromWire("gift_received"))
        assertEquals(LalaNotificationType.ROOM_INVITE, LalaNotificationType.fromWire("audio_room_invite"))
        assertEquals(LalaNotificationType.CALL, LalaNotificationType.fromWire("video_call_request"))
        assertEquals(LalaNotificationType.VIP, LalaNotificationType.fromWire("vip_notification"))
        assertEquals(LalaNotificationType.SYSTEM, LalaNotificationType.fromWire("admin_announcement"))

        val invitePayload = LalaNotificationPayload.fromDataMap(
            mapOf(
                "type" to "audio_room_invite",
                "eventId" to "sinv_101",
                "roomId" to "room_42",
                "title" to "Audio Room Invitation",
                "body" to "Host invited you to Seat #3"
            )
        )
        assertNotNull(invitePayload)
        assertEquals(LalaNotificationType.ROOM_INVITE, invitePayload!!.type)
        assertEquals("room_42", invitePayload.roomId)
        assertEquals(invitePayload.stableNotificationId(), invitePayload.copy(body = "Updated").stableNotificationId())

        val vipPayload = LalaNotificationPayload.fromDataMap(
            mapOf(
                "type" to "vip_notification",
                "eventId" to "vip_77",
                "title" to "VIP Gold Active",
                "body" to "Your VIP Gold membership is active."
            )
        )
        assertNotNull(vipPayload)
        assertEquals(LalaNotificationType.VIP, vipPayload!!.type)
        assertNotEquals(invitePayload.stableNotificationId(), vipPayload.stableNotificationId())

        val prefs = NotificationPreferences(
            liveAlertsEnabled = false,
            messageAlertsEnabled = true,
            callAlertsEnabled = true,
            giftAlertsEnabled = false,
            systemAlertsEnabled = true
        )
        assertFalse(prefs.isAllowed(LalaNotificationType.HOST_LIVE))
        assertFalse(prefs.isAllowed(LalaNotificationType.ROOM_INVITE))
        assertFalse(prefs.isAllowed(LalaNotificationType.GIFT))
        assertTrue(prefs.isAllowed(LalaNotificationType.MESSAGE))
        assertTrue(prefs.isAllowed(LalaNotificationType.CALL))
        assertTrue(prefs.isAllowed(LalaNotificationType.FOLLOWER))
        assertTrue(prefs.isAllowed(LalaNotificationType.VIP))
        assertTrue(prefs.isAllowed(LalaNotificationType.SYSTEM))
    }

    @Test
    fun `live room freshness rejects ended and stale ghost rooms`() {
        val nowMs = 1_750_000_000_000L
        val freshRoom = LiveRoom(
            id = "r_fresh",
            status = "live",
            lastHeartbeatMillis = nowMs - 15_000L,
            updatedAt = Timestamp((nowMs - 15_000L) / 1000L, 0)
        )
        val endedRoom = freshRoom.copy(id = "r_ended", status = "ended")
        val endedTimestampRoom = freshRoom.copy(id = "r_ended_ts", endedAtMillis = nowMs - 10_000L)
        val staleGhostRoom = LiveRoom(
            id = "r_stale",
            status = "live",
            lastHeartbeatMillis = nowMs - 10L * 60_000L,
            updatedAt = Timestamp((nowMs - 10L * 60_000L) / 1000L, 0)
        )

        assertTrue(LiveRoomLifecycleEngine.isRoomActiveAndFresh(freshRoom, nowMs))
        assertFalse(LiveRoomLifecycleEngine.isRoomActiveAndFresh(endedRoom, nowMs))
        assertFalse(LiveRoomLifecycleEngine.isRoomActiveAndFresh(endedTimestampRoom, nowMs))
        assertFalse(LiveRoomLifecycleEngine.isRoomActiveAndFresh(staleGhostRoom, nowMs))
    }
}

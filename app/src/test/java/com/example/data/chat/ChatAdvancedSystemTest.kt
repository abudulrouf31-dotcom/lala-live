package com.example.data.chat

import com.example.data.DirectMessage
import com.example.data.PublicProfile
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Phase 2 Advanced Chat System Unit Tests:
 * - Monotonic sent -> delivered -> read transitions (never regresses)
 * - Batch delivered & read ack filtering for peer messages only
 * - Online / Offline / Last Seen / Typing presence formatting
 * - Voice message duration formatting
 */
class ChatAdvancedSystemTest {

    @Test
    fun deliveryStatusTransitionsMonotonicallyAndNeverRegresses() {
        assertEquals("delivered", ChatDeliveryStateMachine.nextStatusOrNull("sent", ChatDeliveryStatus.DELIVERED))
        assertEquals("read", ChatDeliveryStateMachine.nextStatusOrNull("sent", ChatDeliveryStatus.READ))
        assertEquals("read", ChatDeliveryStateMachine.nextStatusOrNull("delivered", ChatDeliveryStatus.READ))

        // Must never regress or issue redundant updates
        assertNull(ChatDeliveryStateMachine.nextStatusOrNull("delivered", ChatDeliveryStatus.DELIVERED))
        assertNull(ChatDeliveryStateMachine.nextStatusOrNull("read", ChatDeliveryStatus.DELIVERED))
        assertNull(ChatDeliveryStateMachine.nextStatusOrNull("read", ChatDeliveryStatus.SENT))
        assertNull(ChatDeliveryStateMachine.nextStatusOrNull("read", ChatDeliveryStatus.READ))
    }

    @Test
    fun filtersPeerMessagesForDeliveredAndReadAcknowledgements() {
        val messages = listOf(
            DirectMessage(id = "m1", senderUid = "me", deliveryStatus = "sent"),
            DirectMessage(id = "m2", senderUid = "peer", deliveryStatus = "sent"),
            DirectMessage(id = "m3", senderUid = "peer", deliveryStatus = "delivered"),
            DirectMessage(id = "m4", senderUid = "peer", deliveryStatus = "read")
        )

        assertEquals(listOf("m2"), ChatDeliveryStateMachine.messagesNeedingDeliveredAck(messages, "me"))
        assertEquals(listOf("m2", "m3"), ChatDeliveryStateMachine.messagesNeedingReadAck(messages, "me"))
    }

    @Test
    fun computesEffectiveReceiptStatusCorrectly() {
        val sentMsg = DirectMessage(id = "m1", senderUid = "me", deliveryStatus = "sent")
        val deliveredMsg = DirectMessage(id = "m2", senderUid = "me", deliveryStatus = "delivered")
        val readMsg = DirectMessage(id = "m3", senderUid = "me", deliveryStatus = "read")

        assertEquals(ChatDeliveryStatus.SENT, ChatDeliveryStateMachine.effectiveReceiptStatus(sentMsg, peerHasReadConversation = false))
        assertEquals(ChatDeliveryStatus.DELIVERED, ChatDeliveryStateMachine.effectiveReceiptStatus(deliveredMsg, peerHasReadConversation = false))
        assertEquals(ChatDeliveryStatus.READ, ChatDeliveryStateMachine.effectiveReceiptStatus(sentMsg, peerHasReadConversation = true))
        assertEquals(ChatDeliveryStatus.READ, ChatDeliveryStateMachine.effectiveReceiptStatus(readMsg, peerHasReadConversation = false))
    }

    @Test
    fun formatsOnlineOfflineTypingAndLastSeenPresenceLabels() {
        val nowMs = 1_700_000_000_000L
        val onlinePeer = PublicProfile(userId = "p1", displayName = "Amina", online = true)
        val offline5mPeer = PublicProfile(
            userId = "p2",
            displayName = "Bilal",
            online = false,
            updatedAt = Timestamp((nowMs - 5 * 60_000L) / 1000L, 0)
        )
        val offline3hPeer = PublicProfile(
            userId = "p3",
            displayName = "Sara",
            online = false,
            updatedAt = Timestamp((nowMs - 3 * 3_600_000L) / 1000L, 0)
        )

        assertEquals("Typing...", ChatDeliveryStateMachine.formatPresenceLabel(onlinePeer, isPeerTyping = true, nowMillis = nowMs))
        assertEquals("Online", ChatDeliveryStateMachine.formatPresenceLabel(onlinePeer, isPeerTyping = false, nowMillis = nowMs))
        assertEquals("Last seen 5m ago", ChatDeliveryStateMachine.formatPresenceLabel(offline5mPeer, isPeerTyping = false, nowMillis = nowMs))
        assertEquals("Last seen 3h ago", ChatDeliveryStateMachine.formatPresenceLabel(offline3hPeer, isPeerTyping = false, nowMillis = nowMs))
        assertEquals("Offline", ChatDeliveryStateMachine.formatPresenceLabel(null, isPeerTyping = false, nowMillis = nowMs))
    }

    @Test
    fun formatsVoiceDurationWithinBounds() {
        assertEquals("0:00", ChatDeliveryStateMachine.formatVoiceDuration(0))
        assertEquals("0:07", ChatDeliveryStateMachine.formatVoiceDuration(7))
        assertEquals("1:25", ChatDeliveryStateMachine.formatVoiceDuration(85))
        assertEquals("10:00", ChatDeliveryStateMachine.formatVoiceDuration(999)) // Clamped safely to 600s
    }
}

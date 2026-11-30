package com.example.data.chat

import com.example.data.DirectMessage
import com.example.data.PublicProfile

/**
 * Pure, deterministic state machine for Phase 2 Advanced Chat:
 * - Monotonic delivery receipts: sent -> delivered -> read (never regresses)
 * - Unread & undelivered batch identification for incoming messages
 * - Human-readable online / last-seen presence formatting
 * - Voice note duration formatting
 */
enum class ChatDeliveryStatus(val wireValue: String, val rank: Int) {
    SENT("sent", 1),
    DELIVERED("delivered", 2),
    READ("read", 3);

    companion object {
        fun fromWire(raw: String?): ChatDeliveryStatus = when (raw?.trim()?.lowercase()) {
            "read", "seen" -> READ
            "delivered" -> DELIVERED
            else -> SENT
        }
    }
}

object ChatDeliveryStateMachine {

    /**
     * Enforces monotonic receipt transitions (`sent -> delivered -> read`).
     * Returns null if no update is needed (already at or beyond [target]).
     */
    fun nextStatusOrNull(currentRaw: String?, target: ChatDeliveryStatus): String? {
        val current = ChatDeliveryStatus.fromWire(currentRaw)
        return if (target.rank > current.rank) target.wireValue else null
    }

    /**
     * Returns IDs of peer messages that should be promoted from `sent` -> `delivered`.
     */
    fun messagesNeedingDeliveredAck(messages: List<DirectMessage>, currentUid: String): List<String> {
        if (currentUid.isBlank()) return emptyList()
        return messages
            .filter { it.senderUid != currentUid && it.id.isNotBlank() }
            .filter { nextStatusOrNull(it.deliveryStatus, ChatDeliveryStatus.DELIVERED) != null }
            .map { it.id }
    }

    /**
     * Returns IDs of peer messages that should be promoted to `read` (seen) when the user views the thread.
     */
    fun messagesNeedingReadAck(messages: List<DirectMessage>, currentUid: String): List<String> {
        if (currentUid.isBlank()) return emptyList()
        return messages
            .filter { it.senderUid != currentUid && it.id.isNotBlank() }
            .filter { nextStatusOrNull(it.deliveryStatus, ChatDeliveryStatus.READ) != null }
            .map { it.id }
    }

    /**
     * Computes effective visual receipt state for a message sent by the current user.
     */
    fun effectiveReceiptStatus(message: DirectMessage, peerHasReadConversation: Boolean): ChatDeliveryStatus {
        val ownStatus = ChatDeliveryStatus.fromWire(message.deliveryStatus)
        if (ownStatus == ChatDeliveryStatus.READ) return ChatDeliveryStatus.READ
        if (peerHasReadConversation) return ChatDeliveryStatus.READ
        return ownStatus
    }

    /**
     * Formats peer presence subtitle cleanly (`Online`, `Last seen just now`, `Last seen 5m ago`, `Offline`).
     */
    fun formatPresenceLabel(
        peerProfile: PublicProfile?,
        isPeerTyping: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        if (isPeerTyping) return "Typing..."
        if (peerProfile == null) return "Offline"
        if (peerProfile.online) return "Online"
        val updatedSec = peerProfile.updatedAt?.seconds ?: 0L
        if (updatedSec <= 0L) return "Offline"
        val diffMin = ((nowMillis - updatedSec * 1000L) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin < 1L -> "Last seen just now"
            diffMin < 60L -> "Last seen ${diffMin}m ago"
            diffMin < 1440L -> "Last seen ${diffMin / 60L}h ago"
            else -> "Last seen ${diffMin / 1440L}d ago"
        }
    }

    fun formatVoiceDuration(seconds: Int): String {
        val safe = seconds.coerceIn(0, 600)
        val mins = safe / 60
        val secs = safe % 60
        return "%d:%02d".format(mins, secs)
    }
}

package com.example.data.chat

import com.example.data.Conversation
import com.example.data.DirectMessage
import com.example.data.PublicProfile

/**
 * Pure, deterministic state machine for Phase 9 Advanced Chat & Presence:
 * - Monotonic delivery receipts: sent -> delivered -> read (never regresses)
 * - Unread & undelivered batch identification for incoming messages
 * - Filters unnecessary system/auto-generated messages out of normal chat threads
 * - Freshness-aware online / last-seen presence formatting (prevents stale "Online" status)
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
     * A user marked `online = true` is treated as offline automatically if their presence
     * heartbeat (`updatedAt`) is older than 3 minutes (e.g. force-close, crash, or network drop).
     */
    const val PRESENCE_FRESHNESS_MILLIS = 3L * 60_000L

    private val SYSTEM_MSG_TYPES = setOf(
        "system",
        "system_message",
        "system_notice",
        "announcement",
        "official_announcement",
        "auto_system"
    )

    /**
     * Enforces monotonic receipt transitions (`sent -> delivered -> read`).
     * Returns null if no update is needed (already at or beyond [target]).
     */
    fun nextStatusOrNull(currentRaw: String?, target: ChatDeliveryStatus): String? {
        val current = ChatDeliveryStatus.fromWire(currentRaw)
        return if (target.rank > current.rank) target.wireValue else null
    }

    /**
     * Returns true when a direct-chat document is an unnecessary system/auto notice
     * that should NOT clutter normal 1-on-1 or group chat conversations.
     */
    fun isSystemChatMessage(message: DirectMessage): Boolean {
        val type = message.msgType.trim().lowercase()
        if (type in SYSTEM_MSG_TYPES) return true
        val senderUid = message.senderUid.trim().lowercase()
        if (senderUid == "system" || senderUid == "lala_system" || senderUid == "official") return true
        val senderName = message.senderName.trim().lowercase()
        if (senderName == "system" || senderName == "lala safety" || senderName == "system message") return true
        return false
    }

    /**
     * Keeps only authentic user-to-user chat messages, deduplicated by message ID and sorted
     * chronologically so duplicate snapshots or legacy system notices never pollute the chat UI.
     */
    fun filterUserVisibleChatMessages(messages: List<DirectMessage>): List<DirectMessage> {
        if (messages.isEmpty()) return emptyList()
        val seen = LinkedHashSet<String>(messages.size)
        val result = ArrayList<DirectMessage>(messages.size)
        for (msg in messages) {
            if (isSystemChatMessage(msg)) continue
            val key = msg.id.ifBlank { "${msg.senderUid}_${msg.createdAt?.seconds ?: 0L}_${msg.text.hashCode()}" }
            if (seen.add(key)) {
                result.add(msg)
            }
        }
        return result.sortedWith(
            compareBy<DirectMessage>(
                { it.createdAt?.seconds ?: Long.MAX_VALUE },
                { it.createdAt?.nanoseconds ?: 0 },
                { it.id }
            )
        )
    }

    /**
     * Canonical unread-state predicate shared by the inbox list, unread filter, tab badges,
     * and live-room unread counter.
     */
    fun isConversationUnread(conversation: Conversation, currentUid: String): Boolean {
        if (currentUid.isBlank()) return false
        val lastSender = conversation.lastSenderUid?.takeIf { it.isNotBlank() } ?: return false
        if (lastSender == currentUid) return false
        return currentUid !in conversation.lastReadBy
    }

    /**
     * Returns IDs of peer messages that should be promoted from `sent` -> `delivered`.
     */
    fun messagesNeedingDeliveredAck(messages: List<DirectMessage>, currentUid: String): List<String> {
        if (currentUid.isBlank()) return emptyList()
        return messages
            .filter { !isSystemChatMessage(it) && it.senderUid != currentUid && it.id.isNotBlank() }
            .filter { nextStatusOrNull(it.deliveryStatus, ChatDeliveryStatus.DELIVERED) != null }
            .map { it.id }
            .distinct()
    }

    /**
     * Returns IDs of peer messages that should be promoted to `read` (seen) when the user views the thread.
     */
    fun messagesNeedingReadAck(messages: List<DirectMessage>, currentUid: String): List<String> {
        if (currentUid.isBlank()) return emptyList()
        return messages
            .filter { !isSystemChatMessage(it) && it.senderUid != currentUid && it.id.isNotBlank() }
            .filter { nextStatusOrNull(it.deliveryStatus, ChatDeliveryStatus.READ) != null }
            .map { it.id }
            .distinct()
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
     * Freshness-checked online status so force-closed/crashed sessions never appear permanently
     * stuck "Online". Uses calibrated Firestore server time so active users remain reliably visible
     * across devices with differing system clocks while still expiring crashed sessions after 3 minutes.
     */
    fun isEffectivelyOnline(
        peerProfile: PublicProfile?,
        nowMillis: Long = System.currentTimeMillis(),
        freshnessMillis: Long = PRESENCE_FRESHNESS_MILLIS
    ): Boolean {
        if (peerProfile == null || !peerProfile.online) return false
        val updatedSec = peerProfile.updatedAt?.seconds ?: 0L
        if (updatedSec <= 0L) return true
        val effectiveNow = com.example.data.live.LiveRoomLifecycleEngine.calibratedNowMillis(nowMillis)
        val ageMillis = effectiveNow - (updatedSec * 1000L)
        if (ageMillis in -90_000L..freshnessMillis) return true
        if (!com.example.data.live.LiveRoomLifecycleEngine.isServerClockCalibrated() &&
            ageMillis > com.example.data.live.LiveRoomLifecycleEngine.CLOCK_SKEW_GUARD_MILLIS
        ) {
            return true
        }
        return false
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
        if (isEffectivelyOnline(peerProfile, nowMillis)) return "Online"
        val updatedSec = peerProfile.updatedAt?.seconds ?: 0L
        if (updatedSec <= 0L) return "Offline"
        val effectiveNow = com.example.data.live.LiveRoomLifecycleEngine.calibratedNowMillis(nowMillis)
        val diffMin = ((effectiveNow - updatedSec * 1000L) / 60_000L).coerceAtLeast(0L)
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

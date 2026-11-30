package com.example.notifications

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Lightweight, zero-overhead lifecycle tracker used by `LalaFirebaseMessagingService` and
 * `LalaNotificationDispatcher` to distinguish foreground vs background/terminated states
 * and suppress redundant banners for the exact conversation or live room the user is currently viewing.
 */
object AppForegroundTracker {
    private val foregroundFlag = AtomicBoolean(false)
    private val activeConvIdRef = AtomicReference<String?>(null)
    private val activeLiveRoomIdRef = AtomicReference<String?>(null)
    private val activeUserUidRef = AtomicReference<String?>(null)

    private val _foregroundEvents = MutableSharedFlow<LalaNotificationPayload>(extraBufferCapacity = 16)
    val foregroundEvents: SharedFlow<LalaNotificationPayload> = _foregroundEvents.asSharedFlow()

    val isAppInForeground: Boolean
        get() = foregroundFlag.get()

    val activeConversationId: String?
        get() = activeConvIdRef.get()

    val activeLiveRoomId: String?
        get() = activeLiveRoomIdRef.get()

    val activeUserUid: String?
        get() = activeUserUidRef.get()

    fun setForeground(inForeground: Boolean) {
        foregroundFlag.set(inForeground)
        if (!inForeground) {
            activeConvIdRef.set(null)
            activeLiveRoomIdRef.set(null)
        }
    }

    fun setActiveUserUid(uid: String?) {
        activeUserUidRef.set(uid?.takeIf { it.isNotBlank() })
    }

    fun setActiveConversation(convId: String?) {
        activeConvIdRef.set(convId?.takeIf { it.isNotBlank() })
    }

    fun setActiveLiveRoom(roomId: String?) {
        activeLiveRoomIdRef.set(roomId?.takeIf { it.isNotBlank() })
    }

    fun emitForegroundNotification(payload: LalaNotificationPayload) {
        _foregroundEvents.tryEmit(payload)
    }

    /**
     * Decides whether a notification should be completely suppressed because the user is already
     * actively looking at the exact same conversation/room in foreground or sent it themselves.
     */
    fun shouldSuppress(payload: LalaNotificationPayload): Boolean {
        val currentUid = activeUserUidRef.get()
        if (!currentUid.isNullOrBlank() && payload.senderUid == currentUid) {
            return true
        }
        if (!foregroundFlag.get()) return false
        return when (payload.type) {
            LalaNotificationType.MESSAGE -> {
                !payload.convId.isNullOrBlank() && payload.convId == activeConvIdRef.get()
            }
            LalaNotificationType.HOST_LIVE -> {
                !payload.roomId.isNullOrBlank() && payload.roomId == activeLiveRoomIdRef.get()
            }
            else -> false
        }
    }

    fun resetForTest() {
        foregroundFlag.set(false)
        activeConvIdRef.set(null)
        activeLiveRoomIdRef.set(null)
        activeUserUidRef.set(null)
    }
}

package com.example.notifications

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * Phase 1 Comprehensive FCM Push Notification Verification Suite (Robolectric SDK 36):
 * - Tests all 5 notification categories (Message, Call, Gift, Host Live, System)
 * - Tests Foreground, Background, and Terminated cold-start states
 * - Tests Android 13+ POST_NOTIFICATIONS permission enforcement
 * - Tests duplicate notification suppression (in-memory & persisted across restart)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FcmPushNotificationTest {

    private lateinit var context: Context
    private lateinit var deduplicator: NotificationDeduplicator
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AppForegroundTracker.resetForTest()
        deduplicator = NotificationDeduplicator(
            prefs = context.getSharedPreferences("test_fcm_dedup", Context.MODE_PRIVATE)
        )
        deduplicator.clear()
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancelAll()
        LalaNotificationChannels.ensureCreated(context)
    }

    @After
    fun tearDown() {
        AppForegroundTracker.resetForTest()
        deduplicator.clear()
    }

    @Test
    fun createsAllFiveNotificationChannelsWithExpectedIds() {
        val channelIds = notificationManager.notificationChannels.map { it.id }.toSet()
        assertTrue(channelIds.contains("lala_messages"))
        assertTrue(channelIds.contains("lala_calls"))
        assertTrue(channelIds.contains("lala_gifts"))
        assertTrue(channelIds.contains("lala_host_live"))
        assertTrue(channelIds.contains("lala_system"))
    }

    @Test
    fun android13PlusPermissionGateBlocksTrayPostWhenDeniedAndAllowsWhenGranted() {
        assertTrue(NotificationPermissionHelper.requiresRuntimePermission(Build.VERSION_CODES.TIRAMISU))
        assertFalse(NotificationPermissionHelper.requiresRuntimePermission(Build.VERSION_CODES.S_V2))

        val payload = LalaNotificationPayload.fromDataMap(
            mapOf(
                "type" to "system",
                "eventId" to "sys_perm_1",
                "title" to "System Alert",
                "body" to "Security check complete"
            )
        )!!

        val deniedOutcome = LalaNotificationDispatcher.handleIncomingPayload(
            context = context,
            payload = payload,
            deduplicator = NotificationDeduplicator(),
            isForeground = false,
            hasPermission = false
        )
        assertEquals(NotificationDispatchOutcome.BLOCKED_MISSING_PERMISSION, deniedOutcome)
        assertEquals(0, Shadows.shadowOf(notificationManager).allNotifications.size)

        val grantedOutcome = LalaNotificationDispatcher.handleIncomingPayload(
            context = context,
            payload = payload,
            deduplicator = NotificationDeduplicator(),
            isForeground = false,
            hasPermission = true
        )
        assertEquals(NotificationDispatchOutcome.DELIVERED_SYSTEM_TRAY, grantedOutcome)
        assertEquals(1, Shadows.shadowOf(notificationManager).allNotifications.size)
    }

    @Test
    fun backgroundStateDeliversAllFiveNotificationTypesToDedicatedChannels() {
        val payloads = listOf(
            mapOf("type" to "message", "eventId" to "m1", "convId" to "c1", "title" to "Amina", "body" to "Hi!"),
            mapOf("type" to "call", "eventId" to "cl1", "callId" to "call_7", "callType" to "video", "title" to "Incoming Video Call", "body" to "Zain is calling"),
            mapOf("type" to "gift", "eventId" to "g1", "giftName" to "Crown", "coinAmount" to "500", "title" to "Gift Received", "body" to "500 coins"),
            mapOf("type" to "host_live", "eventId" to "l1", "roomId" to "r99", "title" to "Sara is LIVE", "body" to "Join the party"),
            mapOf("type" to "system", "eventId" to "s1", "title" to "Official", "body" to "Maintenance done")
        ).map { LalaNotificationPayload.fromDataMap(it)!! }

        payloads.forEach { p ->
            val outcome = LalaNotificationDispatcher.handleIncomingPayload(
                context = context,
                payload = p,
                deduplicator = deduplicator,
                isForeground = false,
                hasPermission = true
            )
            assertEquals("Expected tray delivery for ${p.type}", NotificationDispatchOutcome.DELIVERED_SYSTEM_TRAY, outcome)
        }

        val postedChannels = Shadows.shadowOf(notificationManager).allNotifications.map { it.channelId }.toSet()
        assertEquals(
            setOf("lala_messages", "lala_calls", "lala_gifts", "lala_host_live", "lala_system"),
            postedChannels
        )
    }

    @Test
    fun foregroundStateRoutesToBannerSuppressesActiveChatAndPostsHighPriorityCall() = runTest {
        AppForegroundTracker.setForeground(true)
        AppForegroundTracker.setActiveUserUid("me_uid")
        AppForegroundTracker.setActiveConversation("conv_open")

        // 1. Message for currently open chat is suppressed cleanly
        val activeChatMsg = LalaNotificationPayload.fromDataMap(
            mapOf("type" to "message", "eventId" to "m_open", "convId" to "conv_open", "senderUid" to "other", "title" to "Ali", "body" to "Hey")
        )!!
        assertEquals(
            NotificationDispatchOutcome.SUPPRESSED_ACTIVE_CONTEXT,
            LalaNotificationDispatcher.handleIncomingPayload(context, activeChatMsg, deduplicator, isForeground = true, hasPermission = true)
        )

        // 2. Message for another chat emits foreground banner (no redundant tray spam)
        val otherChatMsg = LalaNotificationPayload.fromDataMap(
            mapOf("type" to "message", "eventId" to "m_other", "convId" to "conv_other", "senderUid" to "other", "title" to "Nadia", "body" to "Voice note")
        )!!
        var receivedBanner: LalaNotificationPayload? = null
        val job = launch { receivedBanner = AppForegroundTracker.foregroundEvents.first() }
        testScheduler.runCurrent()

        val bannerOutcome = LalaNotificationDispatcher.handleIncomingPayload(
            context, otherChatMsg, deduplicator, isForeground = true, hasPermission = true
        )
        testScheduler.runCurrent()
        job.cancel()
        assertEquals(NotificationDispatchOutcome.DELIVERED_FOREGROUND_BANNER, bannerOutcome)
        assertEquals("m_other", receivedBanner?.eventId)

        // 3. Incoming call in foreground delivers both in-app banner AND high-priority system call tray
        val callPayload = LalaNotificationPayload.fromDataMap(
            mapOf("type" to "call", "eventId" to "call_fg_1", "callId" to "c_88", "senderUid" to "other", "title" to "Incoming Call", "body" to "Tap to answer")
        )!!
        val callOutcome = LalaNotificationDispatcher.handleIncomingPayload(
            context, callPayload, deduplicator, isForeground = true, hasPermission = true
        )
        assertEquals(NotificationDispatchOutcome.DELIVERED_FOREGROUND_AND_TRAY, callOutcome)
    }

    @Test
    fun terminatedStateColdStartIntentReconstructsBothCustomAndRawFcmExtras() {
        // Case A: Raw FCM system-tray cold start extras (app was terminated)
        val rawFcmIntent = Intent().apply {
            putExtra("google.message_id", "0:1700000123%abc")
            putExtra("type", "host_live")
            putExtra("roomId", "room_777")
            putExtra("title", "Host Zara is LIVE")
            putExtra("body", "Music Party")
        }
        val parsedRaw = LalaNotificationPayload.fromLaunchIntent(rawFcmIntent)
        assertNotNull(parsedRaw)
        assertEquals(LalaNotificationType.HOST_LIVE, parsedRaw!!.type)
        assertEquals("room_777", parsedRaw.roomId)

        // Case B: Custom PendingIntent extras written by LalaNotificationDispatcher
        val original = LalaNotificationPayload(
            eventId = "msg_c9_m9",
            type = LalaNotificationType.MESSAGE,
            title = "Bilal",
            body = "Sent a voice message (12s)",
            convId = "conv_9",
            senderUid = "u_bilal"
        )
        val pendingTapIntent = original.writeToIntent(Intent())
        val parsedCustom = LalaNotificationPayload.fromLaunchIntent(pendingTapIntent)
        assertNotNull(parsedCustom)
        assertEquals(LalaNotificationType.MESSAGE, parsedCustom!!.type)
        assertEquals("conv_9", parsedCustom.convId)
        assertEquals("msg_c9_m9", parsedCustom.eventId)
    }

    @Test
    fun preventsDuplicateNotificationsAcrossRetriesAndAppRestarts() {
        val prefs = context.getSharedPreferences("test_restart_dedup", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        val firstInstance = NotificationDeduplicator(prefs = prefs, ttlMillis = 600_000L)
        val payload = LalaNotificationPayload.fromDataMap(
            mapOf("type" to "gift", "eventId" to "gift_tx_555", "title" to "Gift", "body" to "Sports Car")
        )!!

        val first = LalaNotificationDispatcher.handleIncomingPayload(
            context, payload, firstInstance, isForeground = false, hasPermission = true, nowMillis = 1_000_000L
        )
        val duplicateRetry = LalaNotificationDispatcher.handleIncomingPayload(
            context, payload, firstInstance, isForeground = false, hasPermission = true, nowMillis = 1_005_000L
        )

        // Simulate app process kill & restart hydrating from SharedPreferences
        val restartedInstance = NotificationDeduplicator(prefs = prefs, ttlMillis = 600_000L)
        val duplicateAfterRestart = LalaNotificationDispatcher.handleIncomingPayload(
            context, payload, restartedInstance, isForeground = false, hasPermission = true, nowMillis = 1_010_000L
        )

        assertEquals(NotificationDispatchOutcome.DELIVERED_SYSTEM_TRAY, first)
        assertEquals(NotificationDispatchOutcome.SKIPPED_DUPLICATE, duplicateRetry)
        assertEquals(NotificationDispatchOutcome.SKIPPED_DUPLICATE, duplicateAfterRestart)
        assertEquals(1, Shadows.shadowOf(notificationManager).allNotifications.size)
    }
}

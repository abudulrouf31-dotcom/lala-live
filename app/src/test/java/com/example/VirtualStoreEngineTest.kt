package com.example

import com.example.data.virtualstore.UserVirtualItem
import com.example.data.virtualstore.VirtualItem
import com.example.data.virtualstore.VirtualItemDurationOption
import com.example.data.virtualstore.VirtualItemType
import com.example.data.virtualstore.VirtualStoreEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VirtualStoreEngineTest {

    @Test
    fun generatesDeterministicPrefixedItemIds() {
        assertEquals("FRAME-000001", VirtualStoreEngine.generatePrefixedItemId(VirtualItemType.PROFILE_FRAME, 1L))
        assertEquals("IDFRAME-000025", VirtualStoreEngine.generatePrefixedItemId(VirtualItemType.ID_FRAME, 25L))
        assertEquals("LIVEFRAME-000108", VirtualStoreEngine.generatePrefixedItemId(VirtualItemType.LIVE_FRAME, 108L))
        assertEquals("ENTRY-000003", VirtualStoreEngine.generatePrefixedItemId(VirtualItemType.ENTRY_ANIMATION, 3L))
        assertEquals("BADGE-000019", VirtualStoreEngine.generatePrefixedItemId(VirtualItemType.BADGE, 19L))
        assertEquals("EFFECT-000009", VirtualStoreEngine.generatePrefixedItemId(VirtualItemType.EFFECT, 9L))
    }

    @Test
    fun custom25DayPriceAndAuthoritativePriceValidation() {
        val options = listOf(
            VirtualItemDurationOption("opt_7d", "7 Days", 7, 1000L, active = true),
            VirtualItemDurationOption("opt_custom_25d", "25 Days", 25, 2750L, active = true),
            VirtualItemDurationOption("opt_30d", "30 Days", 30, 3000L, active = false),
            VirtualItemDurationOption("opt_perm", "Permanent", 0, 45000L, active = true)
        )
        assertTrue(VirtualStoreEngine.validateDurationOptions(options).isSuccess)

        val item = VirtualItem(
            itemId = "FRAME-000001",
            name = "Imperial Dragon Frame",
            published = true,
            archived = false,
            durationOptions = options
        )

        val resolved25 = VirtualStoreEngine.resolveAuthoritativePrice(item, "opt_custom_25d").getOrThrow()
        assertEquals(2750L, resolved25.priceCoins)
        assertEquals(25, resolved25.durationDays)

        // Disabled option must fail
        assertTrue(VirtualStoreEngine.resolveAuthoritativePrice(item, "opt_30d").isFailure)
        // Unpublished item must fail
        assertTrue(VirtualStoreEngine.resolveAuthoritativePrice(item.copy(published = false), "opt_7d").isFailure)
        // Archived item must fail
        assertTrue(VirtualStoreEngine.resolveAuthoritativePrice(item.copy(archived = true), "opt_7d").isFailure)
    }

    @Test
    fun expirationExtensionAndUsabilityRules() {
        val now = 1_760_000_000_000L
        val exp7 = VirtualStoreEngine.computeExpirationMillis(now, 7)
        assertEquals(now + 7L * VirtualStoreEngine.MILLIS_PER_DAY, exp7)
        assertEquals(0L, VirtualStoreEngine.computeExpirationMillis(now, 0))

        val activeItem = UserVirtualItem(
            assignmentId = "ASN-001",
            userId = "u1",
            itemId = "FRAME-000001",
            active = true,
            revoked = false,
            permanent = false,
            expiresAtMillis = exp7
        )
        assertTrue(VirtualStoreEngine.isItemUsable(activeItem, now))
        assertFalse(VirtualStoreEngine.isItemUsable(activeItem, exp7 + 1L))
        assertFalse(VirtualStoreEngine.isItemUsable(activeItem.copy(revoked = true), now))

        // Extending from active expiry adds days on top of current expiry
        val extended = VirtualStoreEngine.computeExtendedExpirationMillis(exp7, now + 1000L, 15)
        assertEquals(exp7 + 15L * VirtualStoreEngine.MILLIS_PER_DAY, extended)
    }

    @Test
    fun entryAnimationDuplicatePlaybackGuard() {
        val played = mutableSetOf<String>()
        val lastPlay = mutableMapOf<String, Long>()
        val t0 = 1_760_000_000_000L

        assertTrue(VirtualStoreEngine.shouldPlayEntryAnimation("evt_1", "u1", t0, played, lastPlay, cooldownMs = 4000L))
        // Exact duplicate event ID blocked
        assertFalse(VirtualStoreEngine.shouldPlayEntryAnimation("evt_1", "u1", t0 + 10000L, played, lastPlay, cooldownMs = 4000L))
        // Rapid re-join within cooldown blocked
        assertFalse(VirtualStoreEngine.shouldPlayEntryAnimation("evt_2", "u1", t0 + 2000L, played, lastPlay, cooldownMs = 4000L))
        // After cooldown with new event ID allowed
        assertTrue(VirtualStoreEngine.shouldPlayEntryAnimation("evt_3", "u1", t0 + 5000L, played, lastPlay, cooldownMs = 4000L))
    }
}

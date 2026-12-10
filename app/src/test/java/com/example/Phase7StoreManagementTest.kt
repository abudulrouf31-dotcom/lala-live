package com.example

import com.example.data.GiftCenterItem
import com.example.data.config.CentralConfigValidator
import com.example.data.virtualstore.UserVirtualItem
import com.example.data.virtualstore.VirtualItem
import com.example.data.virtualstore.VirtualItemDurationOption
import com.example.data.virtualstore.VirtualItemStatus
import com.example.data.virtualstore.VirtualItemType
import com.example.data.virtualstore.VirtualStoreCategory
import com.example.data.virtualstore.VirtualStoreEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase7StoreManagementTest {

    @Test
    fun allNineDigitalItemCategoriesAndUniquePrefixedIdsAreSupported() {
        val primaryTypes = VirtualItemType.primaryStoreTypes
        assertEquals(9, primaryTypes.size)
        assertEquals(9, VirtualStoreCategory.primaryStoreCategories.size)

        val expectedPrefixes = mapOf(
            VirtualItemType.GIFT to "GIFT-000001",
            VirtualItemType.PROFILE_FRAME to "FRAME-000001",
            VirtualItemType.ENTRY_ANIMATION to "ENTRY-000001",
            VirtualItemType.NAME_DECORATION to "NAME-000001",
            VirtualItemType.BADGE to "BADGE-000001",
            VirtualItemType.CHAT_BUBBLE to "BUBBLE-000001",
            VirtualItemType.ROOM_DECORATION to "ROOM-000001",
            VirtualItemType.EFFECT to "EFFECT-000001",
            VirtualItemType.VIP_DECORATION to "VIPDEC-000001"
        )
        for ((type, expectedId) in expectedPrefixes) {
            assertTrue("Missing primary store type $type", type in primaryTypes)
            assertEquals(expectedId, VirtualStoreEngine.generatePrefixedItemId(type, 1L))
            assertEquals(type, VirtualItemType.fromCode(type.code))
        }
    }

    @Test
    fun validatorEnforcesRequiredFieldsDisplayOrderVipTierAndStatus() {
        val validOptions = listOf(
            VirtualItemDurationOption("opt_7d", "7 Days", 7, 500L, active = true),
            VirtualItemDurationOption("opt_30d", "30 Days", 30, 1500L, active = true)
        )
        val validUrl = "https://storage.googleapis.com/lala-live/store/name_royal.webp"

        assertNull(
            CentralConfigValidator.validateVirtualStoreItem(
                name = "Royal Neon Nameplate",
                itemType = VirtualItemType.NAME_DECORATION,
                assetUrl = validUrl,
                fileFormat = "webp",
                durationOptions = validOptions,
                displayOrder = 10,
                status = VirtualItemStatus.ACTIVE,
                minVipTier = 2
            )
        )

        assertNotNull(
            CentralConfigValidator.validateVirtualStoreItem(
                name = "",
                itemType = VirtualItemType.CHAT_BUBBLE,
                assetUrl = validUrl,
                fileFormat = "png",
                durationOptions = validOptions
            )
        )
        assertNotNull(
            CentralConfigValidator.validateVirtualStoreItem(
                name = "Bad Order",
                itemType = VirtualItemType.ROOM_DECORATION,
                assetUrl = validUrl,
                fileFormat = "png",
                durationOptions = validOptions,
                displayOrder = -1
            )
        )
        assertNotNull(
            CentralConfigValidator.validateVirtualStoreItem(
                name = "Bad VIP",
                itemType = VirtualItemType.VIP_DECORATION,
                assetUrl = validUrl,
                fileFormat = "gif",
                durationOptions = validOptions,
                minVipTier = 11
            )
        )
        assertNotNull(
            CentralConfigValidator.validateVirtualStoreItem(
                name = "Bad Status",
                itemType = VirtualItemType.BADGE,
                assetUrl = validUrl,
                fileFormat = "png",
                durationOptions = validOptions,
                status = "draft_invalid"
            )
        )
        assertNotNull(
            CentralConfigValidator.validateVirtualStoreItem(
                name = "No Active Price",
                itemType = VirtualItemType.EFFECT,
                assetUrl = validUrl,
                fileFormat = "gif",
                durationOptions = listOf(VirtualItemDurationOption("opt_7d", "7 Days", 7, 0L, active = true)),
                status = VirtualItemStatus.ACTIVE
            )
        )
    }

    @Test
    fun storeFilteringAndSortingFollowDisplayOrderAndExcludeInactiveOrRemovedItems() {
        val opts = listOf(VirtualItemDurationOption("opt_7d", "7 Days", 7, 1000L, active = true))
        val itemOrder30 = VirtualItem(
            id = "FRAME-000001",
            itemId = "FRAME-000001",
            name = "Third Frame",
            itemType = VirtualItemType.PROFILE_FRAME.code,
            category = VirtualStoreCategory.PROFILE_FRAMES.code,
            assetUrl = "https://cdn.lala.app/f1.png",
            durationOptions = opts,
            published = true,
            archived = false,
            status = VirtualItemStatus.ACTIVE,
            displayOrder = 30,
            createdAtMillis = 1000L
        )
        val itemOrder5 = itemOrder30.copy(
            id = "NAME-000001",
            itemId = "NAME-000001",
            name = "First Nameplate",
            itemType = VirtualItemType.NAME_DECORATION.code,
            category = VirtualStoreCategory.NAME_DECORATIONS.code,
            displayOrder = 5,
            createdAtMillis = 900L
        )
        val itemOrder5Newer = itemOrder5.copy(
            id = "BUBBLE-000001",
            itemId = "BUBBLE-000001",
            name = "Newer First Bubble",
            itemType = VirtualItemType.CHAT_BUBBLE.code,
            category = VirtualStoreCategory.CHAT_BUBBLES.code,
            displayOrder = 5,
            createdAtMillis = 2000L
        )
        val inactiveItem = itemOrder30.copy(
            id = "ROOM-000001",
            itemId = "ROOM-000001",
            name = "Paused Room Theme",
            published = false,
            status = VirtualItemStatus.INACTIVE,
            displayOrder = 1
        )
        val removedItem = itemOrder30.copy(
            id = "VIPDEC-000001",
            itemId = "VIPDEC-000001",
            name = "Removed VIP Aura",
            published = false,
            archived = true,
            status = VirtualItemStatus.REMOVED,
            displayOrder = 0
        )

        val activeForStore = VirtualStoreEngine.filterActiveStoreItems(
            listOf(itemOrder30, inactiveItem, itemOrder5, removedItem, itemOrder5Newer)
        )

        assertEquals(listOf("BUBBLE-000001", "NAME-000001", "FRAME-000001"), activeForStore.map { it.itemId })
        assertEquals(VirtualItemStatus.INACTIVE, inactiveItem.resolvedStatus())
        assertEquals(VirtualItemStatus.REMOVED, removedItem.resolvedStatus())
        assertFalse(inactiveItem.isPurchasableInStore())
        assertFalse(removedItem.isPurchasableInStore())
    }

    @Test
    fun authoritativePurchaseResolverEnforcesVipTierAndCatalogStatus() {
        val options = listOf(
            VirtualItemDurationOption("opt_30d", "30 Days", 30, 2500L, active = true),
            VirtualItemDurationOption("opt_disabled", "1 Day", 1, 200L, active = false)
        )
        val vipItem = VirtualItem(
            id = "VIPDEC-000001",
            itemId = "VIPDEC-000001",
            name = "Emperor VIP Aura",
            itemType = VirtualItemType.VIP_DECORATION.code,
            category = VirtualStoreCategory.VIP_DECORATIONS.code,
            assetUrl = "https://cdn.lala.app/vip_aura.gif",
            fileFormat = "gif",
            durationOptions = options,
            published = true,
            archived = false,
            status = VirtualItemStatus.ACTIVE,
            minVipTier = 3
        )

        // VIP 0 buyer denied
        assertTrue(VirtualStoreEngine.resolveAuthoritativePrice(vipItem, "opt_30d", buyerVipTier = 0).isFailure)
        // VIP 3 buyer allowed at exact authoritative coin price
        val resolved = VirtualStoreEngine.resolveAuthoritativePrice(vipItem, "opt_30d", buyerVipTier = 3)
        assertTrue(resolved.isSuccess)
        assertEquals(2500L, resolved.getOrThrow().priceCoins)
        // Disabled duration rejected
        assertTrue(VirtualStoreEngine.resolveAuthoritativePrice(vipItem, "opt_disabled", buyerVipTier = 5).isFailure)
        // Removed item rejected for new purchases even for VIP 10
        val removed = vipItem.copy(status = VirtualItemStatus.REMOVED, published = false, archived = true)
        assertTrue(VirtualStoreEngine.resolveAuthoritativePrice(removed, "opt_30d", buyerVipTier = 10).isFailure)
    }

    @Test
    fun previouslyPurchasedInventoryPreservedUntilExpiryAndEnforcesVipOnEquip() {
        val nowMs = 1_700_000_000_000L
        val ownedTimed = UserVirtualItem(
            id = "PUR-ABC123",
            assignmentId = "PUR-ABC123",
            userId = "user_alice",
            itemId = "NAME-000001",
            itemName = "Royal Neon Nameplate",
            itemType = VirtualItemType.NAME_DECORATION.code,
            category = VirtualStoreCategory.NAME_DECORATIONS.code,
            assetUrl = "https://cdn.lala.app/name.webp",
            permanent = false,
            active = true,
            revoked = false,
            expiresAtMillis = VirtualStoreEngine.computeExpirationMillis(nowMs, 7),
            minVipTier = 0
        )

        // Usable and equippable during 7-day validity even if catalog item was removed
        assertTrue(VirtualStoreEngine.isItemUsable(ownedTimed, nowMs + VirtualStoreEngine.MILLIS_PER_DAY * 3))
        assertTrue(VirtualStoreEngine.canUserEquipItem(ownedTimed, userVipTier = 0, nowMs = nowMs + 1000L).isSuccess)

        // Expired after 7 days -> cannot equip
        val afterExpiry = nowMs + VirtualStoreEngine.MILLIS_PER_DAY * 8
        assertFalse(VirtualStoreEngine.isItemUsable(ownedTimed, afterExpiry))
        assertTrue(VirtualStoreEngine.canUserEquipItem(ownedTimed, userVipTier = 0, nowMs = afterExpiry).isFailure)
        assertEquals("Expired", VirtualStoreEngine.remainingValidityLabel(ownedTimed, afterExpiry))

        // Permanent VIP-gated item stays usable forever for eligible VIP, blocked if VIP tier drops
        val ownedVipPerm = ownedTimed.copy(
            id = "PUR-VIP999",
            assignmentId = "PUR-VIP999",
            itemType = VirtualItemType.VIP_DECORATION.code,
            permanent = true,
            expiresAtMillis = 0L,
            minVipTier = 3
        )
        assertTrue(VirtualStoreEngine.isItemUsable(ownedVipPerm, afterExpiry))
        assertEquals("Permanent", VirtualStoreEngine.remainingValidityLabel(ownedVipPerm, afterExpiry))
        assertTrue(VirtualStoreEngine.canUserEquipItem(ownedVipPerm, userVipTier = 2, nowMs = afterExpiry).isFailure)
        assertTrue(VirtualStoreEngine.canUserEquipItem(ownedVipPerm, userVipTier = 3, nowMs = afterExpiry).isSuccess)
    }

    @Test
    fun giftCatalogRespectsDisplayOrderAndHidesRemovedGifts() {
        val g1 = GiftCenterItem(
            id = "gift_crown",
            name = "Diamond Crown",
            category = "Luxury",
            coinCost = 5000,
            priceCoins = 5000,
            emoji = "👑",
            enabled = true,
            deleted = false,
            displayOrder = 2
        )
        val g2 = GiftCenterItem(
            id = "gift_rose",
            name = "Rose",
            category = "Hot",
            coinCost = 10,
            priceCoins = 10,
            emoji = "🌹",
            enabled = true,
            deleted = false,
            displayOrder = 10
        )
        val gRemoved = GiftCenterItem(
            id = "gift_old",
            name = "Legacy Rocket",
            category = "Hot",
            coinCost = 999,
            priceCoins = 999,
            emoji = "🚀",
            enabled = false,
            deleted = true,
            displayOrder = 1
        )

        val resolved = CentralConfigValidator.resolveActiveGiftCatalog(
            remoteItems = listOf(g2, gRemoved, g1),
            catalogAuthoritative = true
        )
        assertEquals(listOf("gift_crown", "gift_rose"), resolved.map { it.id })
    }
}

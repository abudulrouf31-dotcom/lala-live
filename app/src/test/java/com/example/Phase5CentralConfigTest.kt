package com.example

import com.example.data.AppSettings
import com.example.data.GiftCenterItem
import com.example.data.PromoBanner
import com.example.data.SocialEconomyCatalogs
import com.example.data.WalletEconomyCalculator
import com.example.data.banner.BannerDeliveryEngine
import com.example.data.config.CentralConfigDefaults
import com.example.data.config.CentralConfigValidator
import com.example.data.config.CoinPackageConfig
import com.example.data.level.LevelConfig
import com.example.data.level.LevelProgressionEngine
import com.example.data.level.VipConfig
import com.example.data.level.VipTierConfig
import com.example.data.virtualstore.VirtualItemDurationOption
import com.example.data.virtualstore.VirtualItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 5 Comprehensive Unit Tests verifying ALL 16 Admin Panel Configuration domains individually:
 * 1. Posters & banners
 * 2. Gift prices
 * 3. Gift commission (per-gift split)
 * 4. Host receiving percentage
 * 5. Platform commission
 * 6. Agency commission
 * 7. Coin packages
 * 8. Diamond conversion
 * 9. User levels
 * 10. Experience requirements
 * 11. Profile frames
 * 12. Entrance effects
 * 13. Store items
 * 14. VIP settings
 * 15. Withdrawal limits
 * 16. Application announcements
 */
class Phase5CentralConfigTest {

    @Test
    fun `1 posters and banners validate and deliver sorted by priority and placement`() {
        assertNull(
            CentralConfigValidator.validateBanner(
                title = "Ramadan Gala",
                subtitle = "Win 1M Coins",
                placement = "explore_top",
                actionTarget = "ranking",
                priority = 90,
                mediaUrl = "https://cdn.lalalive.app/ramadan.webp"
            )
        )
        assertNotNull(
            CentralConfigValidator.validateBanner(
                title = "",
                subtitle = "Invalid",
                placement = "explore_top",
                actionTarget = "ranking",
                priority = 10,
                mediaUrl = null
            )
        )
        assertNotNull(
            CentralConfigValidator.validateBanner(
                title = "Bad Placement",
                subtitle = "",
                placement = "unknown_slot",
                actionTarget = "",
                priority = 10,
                mediaUrl = null
            )
        )

        val b1 = PromoBanner(id = "b1", title = "Low Prio", placement = "explore_top", priority = 10, active = true, published = true)
        val b2 = PromoBanner(id = "b2", title = "High Prio", placement = "all", priority = 95, active = true, published = true)
        val b3 = PromoBanner(id = "b3", title = "Paused", placement = "explore_top", priority = 100, active = false, published = false)
        val delivered = BannerDeliveryEngine.filterAndOrderBanners(
            banners = listOf(b1, b2, b3),
            placement = "explore_top",
            nowMillis = System.currentTimeMillis()
        )
        assertEquals(listOf("b2", "b1"), delivered.map { it.id })
    }

    @Test
    fun `2 gift price change applies authoritatively and removed gift is excluded and rejected`() {
        val roseDefault = SocialEconomyCatalogs.defaultGiftCatalog.first()
        val updatedRose = roseDefault.copy(coinCost = 250, priceCoins = 250, enabled = true, deleted = false)
        val removedGift = SocialEconomyCatalogs.defaultGiftCatalog[1].copy(enabled = false, deleted = true)

        val activeCatalog = CentralConfigValidator.resolveActiveGiftCatalog(
            remoteItems = listOf(updatedRose, removedGift),
            catalogAuthoritative = false
        )
        assertEquals(250, activeCatalog.first { it.id == roseDefault.id }.effectiveCoinCost())
        assertFalse(activeCatalog.any { it.id == removedGift.id })

        // Sending updated gift uses authoritative 250 coin price (ignores frontend stale price)
        val verified = WalletEconomyCalculator.resolveAuthoritativeGiftItem(
            requestedGiftId = roseDefault.id,
            serverCatalogItem = updatedRose
        ).getOrThrow()
        assertEquals(250, verified.effectiveCoinCost())

        // Sending removed gift MUST FAIL
        val removedAttempt = WalletEconomyCalculator.resolveAuthoritativeGiftItem(
            requestedGiftId = removedGift.id,
            serverCatalogItem = removedGift
        )
        assertTrue(removedAttempt.isFailure)

        // Authoritative catalog mode never resurrects deleted items absent from Firestore
        val deletedHardAttempt = WalletEconomyCalculator.resolveAuthoritativeGiftItem(
            requestedGiftId = roseDefault.id,
            serverCatalogItem = null,
            catalogAuthoritative = true
        )
        assertTrue(deletedHardAttempt.isFailure)
    }

    @Test
    fun `3 4 5 6 gift commission, host receiving pct, platform commission, and agency commission compute accurately`() {
        // Default 70/30
        val defaultSettings = AppSettings(receiverRewardPercent = 70, platformSharePercent = 30, defaultAgencyCommission = 4)
        assertNull(CentralConfigValidator.validateEconomySettings(defaultSettings))

        // Invalid split (must sum to 100)
        assertNotNull(
            CentralConfigValidator.validateEconomySettings(
                defaultSettings.copy(receiverRewardPercent = 75, platformSharePercent = 30)
            )
        )

        // Updated Admin Panel split: 80% Host / 20% Platform + 8% Agency
        val customSettings = defaultSettings.copy(receiverRewardPercent = 80, platformSharePercent = 20, defaultAgencyCommission = 8)
        assertNull(CentralConfigValidator.validateEconomySettings(customSettings))

        val (hostPct, platPct) = CentralConfigValidator.resolveGiftRevenueSplit(null, customSettings)
        assertEquals(80, hostPct)
        assertEquals(20, platPct)

        val split = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 5_000L,
            unitCoinCost = 1_000,
            quantity = 1,
            receiverRewardPercent = hostPct,
            platformSharePercent = platPct,
            agencyCommissionRatePercent = customSettings.defaultAgencyCommission,
            agencyActiveAndApproved = true
        ).getOrThrow()
        assertEquals(1_000, split.totalCoins)
        assertEquals(800, split.receiverRewardPoints)
        assertEquals(200, split.platformShareCoins)
        assertEquals(64, split.agencyCommissionPoints)
        assertEquals(4_000L, split.senderBalanceAfter)

        // Per-gift commission override (65% Host / 35% Platform) overrides global 80/20
        val vipGift = GiftCenterItem(
            id = "vip_crown",
            name = "Royal Crown",
            category = "VIP",
            coinCost = 2_000,
            emoji = "👑",
            enabled = true,
            receiverRewardPercent = 65,
            platformSharePercent = 35
        )
        assertNull(CentralConfigValidator.validateGiftItem(vipGift))
        val (gHost, gPlat) = CentralConfigValidator.resolveGiftRevenueSplit(vipGift, customSettings)
        assertEquals(65, gHost)
        assertEquals(35, gPlat)
    }

    @Test
    fun `7 coin packages validate cleanly and convert to live official packages`() {
        val validPkg = CoinPackageConfig(
            id = "pkg_promo",
            label = "Eid Mega Pack",
            coins = 20_000L,
            bonusCoins = 2_000L,
            priceUsdCents = 1999L,
            priceLabel = "$19.99",
            badge = "+10%",
            active = true,
            sortOrder = 2
        )
        assertNull(CentralConfigValidator.validateCoinPackage(validPkg))
        assertEquals(22_000, validPkg.toOfficialPackage().coins)
        assertTrue(CentralConfigDefaults.defaultCoinPackages.all { CentralConfigValidator.validateCoinPackage(it) == null })

        // Negative or zero coins rejected
        assertNotNull(CentralConfigValidator.validateCoinPackage(validPkg.copy(coins = 0L)))
        assertNotNull(CentralConfigValidator.validateCoinPackage(validPkg.copy(bonusCoins = -5L)))
    }

    @Test
    fun `8 and 15 diamond conversion rate and withdrawal limits validate strictly`() {
        val valid = AppSettings(pointToCoinRate = 120, minWithdrawalPoints = 25_000)
        assertNull(CentralConfigValidator.validateEconomySettings(valid))

        assertNotNull(CentralConfigValidator.validateEconomySettings(valid.copy(pointToCoinRate = 0)))
        assertNotNull(CentralConfigValidator.validateEconomySettings(valid.copy(pointToCoinRate = 5_000)))
        assertNotNull(CentralConfigValidator.validateEconomySettings(valid.copy(minWithdrawalPoints = 500)))
    }

    @Test
    fun `9 and 10 user levels and experience requirements validate and calculate progression`() {
        val scaledThresholds = LevelProgressionEngine.defaultWealthThresholds().mapIndexed { idx, v ->
            if (idx == 0) 0L else v * 2L
        }
        val levelCfg = LevelConfig(
            version = 3,
            curveMultiplier = 2L,
            thresholds = scaledThresholds,
            wealthThresholds = scaledThresholds,
            levelRewardsEnabled = true
        )
        assertNull(CentralConfigValidator.validateLevelConfig(levelCfg))

        val progress = LevelProgressionEngine.calculateWealthProgress(scaledThresholds[5], scaledThresholds)
        assertEquals(5, progress.level)

        // Non-ascending thresholds MUST fail validation
        val broken = scaledThresholds.toMutableList().apply { this[3] = this[2] }
        assertNotNull(CentralConfigValidator.validateLevelConfig(levelCfg.copy(thresholds = broken)))
    }

    @Test
    fun `11 12 13 profile frames, entrance effects, and store items validate cleanly`() {
        val opts = listOf(
            VirtualItemDurationOption("opt_7d", "7 Days", 7, 1_500L, true),
            VirtualItemDurationOption("opt_perm", "Permanent", 0, 15_000L, true)
        )
        assertNull(
            CentralConfigValidator.validateVirtualStoreItem(
                name = "Golden Dragon Frame",
                itemType = VirtualItemType.PROFILE_FRAME,
                assetUrl = "https://cdn.lalalive.app/frames/dragon.webp",
                fileFormat = "webp",
                durationOptions = opts
            )
        )
        assertNull(
            CentralConfigValidator.validateVirtualStoreItem(
                name = "Lamborghini Entrance",
                itemType = VirtualItemType.ENTRY_ANIMATION,
                assetUrl = "https://cdn.lalalive.app/entries/lambo.mp4",
                fileFormat = "mp4",
                durationOptions = opts
            )
        )
        assertNull(
            CentralConfigValidator.validateVirtualStoreItem(
                name = "Royal Store Bundle",
                itemType = VirtualItemType.BAG,
                assetUrl = "https://cdn.lalalive.app/store/bundle.png",
                fileFormat = "png",
                durationOptions = opts
            )
        )
        assertNotNull(
            CentralConfigValidator.validateVirtualStoreItem(
                name = "",
                itemType = VirtualItemType.PROFILE_FRAME,
                assetUrl = "https://cdn.lalalive.app/x.png",
                fileFormat = "png",
                durationOptions = opts
            )
        )
    }

    @Test
    fun `14 VIP settings validate tier uniqueness, pricing, and duration`() {
        val validVip = VipConfig(
            tiers = listOf(
                VipTierConfig(tier = 1, name = "Knight", priceCoins = 1_500, durationDays = 30, enabled = true),
                VipTierConfig(tier = 2, name = "Duke", priceCoins = 4_500, durationDays = 30, enabled = true)
            )
        )
        assertNull(CentralConfigValidator.validateVipConfig(validVip))

        // Duplicate tier rejected
        val dupVip = VipConfig(
            tiers = listOf(
                VipTierConfig(tier = 1, name = "Knight", priceCoins = 1_500, durationDays = 30),
                VipTierConfig(tier = 1, name = "Duplicate", priceCoins = 2_000, durationDays = 30)
            )
        )
        assertNotNull(CentralConfigValidator.validateVipConfig(dupVip))

        // Zero price rejected
        assertNotNull(
            CentralConfigValidator.validateVipConfig(
                VipConfig(tiers = listOf(VipTierConfig(tier = 1, name = "Free", priceCoins = 0, durationDays = 30)))
            )
        )
    }

    @Test
    fun `16 application announcements validate title, body, and target`() {
        assertNull(
            CentralConfigValidator.validateAnnouncement(
                title = "System Upgrade Complete",
                body = "All new gifts, coin packages, and VIP privileges are now live!",
                actionTarget = "vip"
            )
        )
        assertNotNull(CentralConfigValidator.validateAnnouncement("", "Missing title", "vip"))
        assertNotNull(CentralConfigValidator.validateAnnouncement("Hi", "ab", "vip"))
    }
}

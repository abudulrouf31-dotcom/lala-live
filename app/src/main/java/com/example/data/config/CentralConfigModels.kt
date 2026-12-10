package com.example.data.config

import androidx.annotation.Keep
import com.example.data.AppSettings
import com.example.data.GiftCenterItem
import com.example.data.OfficialCoinPackage
import com.example.data.SocialEconomyCatalogs
import com.example.data.level.LevelConfig
import com.example.data.level.VipConfig
import com.example.data.level.VipTierConfig
import com.example.data.virtualstore.VirtualItemDurationOption
import com.example.data.virtualstore.VirtualItemType
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ConfigSyncSource(val label: String) {
    DEFAULT("Bootstrap"),
    LOCAL_CACHE("Cached"),
    REMOTE_LIVE("Live Backend")
}

data class ConfigSyncMetadata(
    val configVersion: Long = 1L,
    val lastChangedDomain: String = "initial",
    val updatedByUid: String = "",
    val updatedByName: String = "",
    val updatedAtMillis: Long = 0L,
    val lastSyncedAtMillis: Long = 0L,
    val source: ConfigSyncSource = ConfigSyncSource.DEFAULT,
    val cacheInvalidationsCount: Int = 0
)

@Keep
@IgnoreExtraProperties
data class CoinPackageConfig(
    @DocumentId val id: String = "",
    val label: String = "",
    val coins: Long = 1_000L,
    val bonusCoins: Long = 0L,
    val priceUsdCents: Long = 99L,
    val priceLabel: String = "$0.99",
    val badge: String = "",
    val active: Boolean = true,
    val sortOrder: Int = 1,
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toOfficialPackage(): OfficialCoinPackage = OfficialCoinPackage(
        id = id,
        label = if (bonusCoins > 0) "$label (+$bonusCoins Bonus)" else label,
        coins = (coins + bonusCoins).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        badge = badge.ifBlank { priceLabel }
    )
}

@Keep
@IgnoreExtraProperties
data class ConfigVersionEntry(
    @DocumentId val id: String = "",
    val version: Long = 1L,
    val domain: String = "economy_settings",
    val summary: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val actorRole: String = "ceo",
    val previousJson: String = "",
    val newJson: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class ConfigMutationResult(
    val success: Boolean,
    val domain: String,
    val newVersion: Long,
    val message: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

object CentralConfigDomains {
    const val ECONOMY_SETTINGS = "economy_settings"
    const val GIFT_CATALOG = "gift_catalog"
    const val BANNERS = "promo_banners"
    const val COIN_PACKAGES = "coin_packages"
    const val LEVEL_CONFIG = "level_config"
    const val VIP_CONFIG = "vip_config"
    const val VIRTUAL_STORE = "virtual_store"
    const val ANNOUNCEMENTS = "announcements"
    const val ROLLBACK = "config_rollback"
}

object CentralConfigDefaults {
    val defaultCoinPackages: List<CoinPackageConfig> = listOf(
        CoinPackageConfig(
            id = "pkg_1k",
            label = "1,000 Coins Starter",
            coins = 1_000L,
            bonusCoins = 0L,
            priceUsdCents = 99L,
            priceLabel = "$0.99",
            badge = "FAST",
            active = true,
            sortOrder = 1
        ),
        CoinPackageConfig(
            id = "pkg_5k",
            label = "5,000 Coins Popular",
            coins = 5_000L,
            bonusCoins = 250L,
            priceUsdCents = 499L,
            priceLabel = "$4.99",
            badge = "HOT",
            active = true,
            sortOrder = 2
        ),
        CoinPackageConfig(
            id = "pkg_10k",
            label = "10,000 Coins Supporter",
            coins = 10_000L,
            bonusCoins = 500L,
            priceUsdCents = 999L,
            priceLabel = "$9.99",
            badge = "+5%",
            active = true,
            sortOrder = 3
        ),
        CoinPackageConfig(
            id = "pkg_25k",
            label = "25,000 Coins VIP Pack",
            coins = 25_000L,
            bonusCoins = 1_500L,
            priceUsdCents = 2499L,
            priceLabel = "$24.99",
            badge = "VIP",
            active = true,
            sortOrder = 4
        ),
        CoinPackageConfig(
            id = "pkg_50k",
            label = "50,000 Coins Agency Pack",
            coins = 50_000L,
            bonusCoins = 4_000L,
            priceUsdCents = 4999L,
            priceLabel = "$49.99",
            badge = "PRO",
            active = true,
            sortOrder = 5
        ),
        CoinPackageConfig(
            id = "pkg_100k",
            label = "100,000 Coins Royal Pack",
            coins = 100_000L,
            bonusCoins = 10_000L,
            priceUsdCents = 9999L,
            priceLabel = "$99.99",
            badge = "SSR",
            active = true,
            sortOrder = 6
        )
    )
}

/**
 * Pure, authoritative validation and resolution helpers shared across UI, Repository,
 * Financial Engine, and JVM unit tests.
 */
object CentralConfigValidator {

    val allowedGiftCategories = setOf(
        "Hot", "Lucky", "Kings", "Level", "Normal", "Premium", "Luxury", "VIP",
        "Animated", "Voice", "Vehicle", "Royal", "Festival", "Special Event", "Exclusive",
        "Entry Effects", "Profile Decorations"
    )

    val allowedBannerPlacements = setOf(
        "all", "explore_top", "square_top", "party_banner", "live_room_banner"
    )

    fun validateEconomySettings(settings: AppSettings): String? {
        if (settings.appName.trim().length !in 2..40) {
            return "App name must be 2 to 40 characters."
        }
        if (settings.announcementText.length > 240) {
            return "Global announcement text cannot exceed 240 characters."
        }
        if (settings.receiverRewardPercent !in 1..99) {
            return "Host receiving percentage must be between 1% and 99%."
        }
        if (settings.platformSharePercent !in 1..99) {
            return "Platform commission percentage must be between 1% and 99%."
        }
        if (settings.receiverRewardPercent + settings.platformSharePercent != 100) {
            return "Host receiving % (${settings.receiverRewardPercent}%) + Platform commission % (${settings.platformSharePercent}%) must equal 100%."
        }
        if (settings.defaultAgencyCommission !in 0..50) {
            return "Agency commission must be between 0% and 50%."
        }
        if (settings.defaultHostCommission !in 0..80) {
            return "Default host commission must be between 0% and 80%."
        }
        if (settings.pointToCoinRate !in 1..1000) {
            return "Diamond conversion rate must be between 1 and 1,000."
        }
        if (settings.minWithdrawalPoints < 1000) {
            return "Minimum withdrawal limit must be at least 1,000 diamonds."
        }
        return null
    }

    fun validateGiftItem(item: GiftCenterItem): String? {
        if (item.name.trim().length !in 1..60) {
            return "Gift name must be 1 to 60 characters."
        }
        if (item.category !in allowedGiftCategories) {
            return "Unsupported gift category '${item.category}'."
        }
        if (item.effectiveCoinCost() < 1 || item.effectiveCoinCost() > 100_000_000) {
            return "Gift price must be at least 1 coin."
        }
        if (item.emoji.trim().isEmpty() || item.emoji.length > 16) {
            return "Gift icon/emoji is required (max 16 chars)."
        }
        val recvPct = item.receiverRewardPercent
        val platPct = item.platformSharePercent
        if (recvPct != null || platPct != null) {
            if (recvPct == null || platPct == null) {
                return "Both per-gift host % and platform % must be provided together."
            }
            if (recvPct !in 1..99 || platPct !in 1..99 || recvPct + platPct != 100) {
                return "Per-gift host % + platform % must equal 100%."
            }
        }
        return null
    }

    fun validateCoinPackage(pkg: CoinPackageConfig): String? {
        if (pkg.label.trim().length !in 2..64) {
            return "Package title must be 2 to 64 characters."
        }
        if (pkg.coins < 1L || pkg.coins > 500_000_000L) {
            return "Package coins must be between 1 and 500,000,000."
        }
        if (pkg.bonusCoins < 0L || pkg.bonusCoins > 500_000_000L) {
            return "Bonus coins cannot be negative."
        }
        if (pkg.priceUsdCents < 0L || pkg.priceUsdCents > 100_000_000L) {
            return "Package price must be 0 or greater."
        }
        if (pkg.sortOrder !in 0..999) {
            return "Sort order must be between 0 and 999."
        }
        return null
    }

    fun validateBanner(
        title: String,
        subtitle: String,
        placement: String,
        actionTarget: String,
        priority: Int,
        mediaUrl: String?
    ): String? {
        if (title.trim().length !in 1..80) {
            return "Banner title must be 1 to 80 characters."
        }
        if (subtitle.length > 160) {
            return "Banner subtitle cannot exceed 160 characters."
        }
        if (placement !in allowedBannerPlacements) {
            return "Invalid banner placement '$placement'."
        }
        if (actionTarget.length > 240) {
            return "Banner action target cannot exceed 240 characters."
        }
        if (priority !in 0..1000) {
            return "Banner priority must be between 0 and 1,000."
        }
        if (!mediaUrl.isNullOrBlank() && mediaUrl.length > 250_000) {
            return "Banner image payload is too large."
        }
        return null
    }

    fun validateLevelConfig(config: LevelConfig): String? {
        if (config.curveMultiplier < 1L) {
            return "Level curve multiplier must be at least 1."
        }
        if (config.thresholds.size !in 10..301) {
            return "Level thresholds must contain between 10 and 301 entries."
        }
        if (config.thresholds.first() != 0L) {
            return "Level 0 XP threshold must be exactly 0."
        }
        for (i in 1 until config.thresholds.size) {
            if (config.thresholds[i] <= config.thresholds[i - 1]) {
                return "XP requirement at Level $i (${config.thresholds[i]}) must exceed Level ${i - 1} (${config.thresholds[i - 1]})."
            }
        }
        return null
    }

    fun validateVipConfig(config: VipConfig): String? {
        if (config.tiers.isEmpty() || config.tiers.size > 10) {
            return "VIP configuration must contain between 1 and 10 tiers."
        }
        val seen = mutableSetOf<Int>()
        for (tier in config.tiers) {
            val err = validateVipTier(tier)
            if (err != null) return err
            if (!seen.add(tier.tier)) {
                return "Duplicate VIP tier number: VIP ${tier.tier}."
            }
        }
        return null
    }

    fun validateVipTier(tier: VipTierConfig): String? {
        if (tier.tier !in 1..10) return "VIP tier must be between 1 and 10."
        if (tier.name.trim().length !in 2..40) return "VIP ${tier.tier} name must be 2 to 40 characters."
        if (tier.priceCoins < 1) return "VIP ${tier.tier} price must be at least 1 coin."
        if (tier.durationDays !in 1..3650) return "VIP ${tier.tier} duration must be 1 to 3,650 days."
        return null
    }

    fun validateVirtualStoreItem(
        name: String,
        itemType: VirtualItemType,
        assetUrl: String,
        fileFormat: String,
        durationOptions: List<VirtualItemDurationOption>,
        displayOrder: Int = 100,
        status: String = com.example.data.virtualstore.VirtualItemStatus.ACTIVE,
        minVipTier: Int = 0
    ): String? {
        if (name.trim().length !in 1..80) {
            return "Item name must be 1 to 80 characters."
        }
        if (assetUrl.trim().length !in 8..250_000) {
            return "A valid asset URL or uploaded image/animation is required."
        }
        if (displayOrder !in 0..100_000) {
            return "Display order must be between 0 and 100,000."
        }
        if (minVipTier !in 0..10) {
            return "Minimum VIP tier must be between 0 and 10."
        }
        if (status.lowercase() !in com.example.data.virtualstore.VirtualItemStatus.validStatuses) {
            return "Status must be active, inactive, or removed."
        }
        if (durationOptions.isEmpty() || durationOptions.size > 20) {
            return "Provide between 1 and 20 pricing/duration options."
        }
        if (status.equals(com.example.data.virtualstore.VirtualItemStatus.ACTIVE, ignoreCase = true) &&
            durationOptions.none { it.active && it.priceCoins > 0L }
        ) {
            return "Active items must have at least one active duration option with a price > 0 coins."
        }
        for (opt in durationOptions) {
            if (opt.priceCoins < 0L) {
                return "Duration option '${opt.label}' cannot have a negative price."
            }
            if (opt.durationDays < 0 || opt.durationDays > 36500) {
                return "Duration option '${opt.label}' days must be between 0 (Permanent) and 36,500."
            }
        }
        val safeFmt = fileFormat.trim().lowercase()
        if (itemType.code.isBlank() || safeFmt !in setOf("png", "gif", "webp", "mp4", "json", "svga")) {
            return "Unsupported virtual item format '$fileFormat'."
        }
        return null
    }

    fun validateAnnouncement(title: String, body: String, actionTarget: String): String? {
        if (title.trim().length !in 2..100) {
            return "Announcement title must be 2 to 100 characters."
        }
        if (body.trim().length !in 4..1500) {
            return "Announcement body must be 4 to 1,500 characters."
        }
        if (actionTarget.length > 240) {
            return "Action target cannot exceed 240 characters."
        }
        return null
    }

    /**
     * Authoritative Gift Catalog merger:
     * - Never resurrects a gift that the Admin Panel disabled (`enabled == false`) or removed (`deleted == true`).
     * - When `catalogAuthoritative == true`, ONLY Firestore-backed active gifts are returned so
     *   hard-deleted catalog items stay permanently removed.
     * - Returns active, purchasable gifts sorted by displayOrder ascending then effective coin price ascending.
     */
    fun resolveActiveGiftCatalog(
        remoteItems: List<GiftCenterItem>,
        catalogAuthoritative: Boolean = false
    ): List<GiftCenterItem> {
        if (catalogAuthoritative) {
            return remoteItems
                .filter { it.isAvailableForPurchase() }
                .sortedWith(compareBy<GiftCenterItem> { it.displayOrder }.thenBy { it.effectiveCoinCost() })
        }
        val byId = SocialEconomyCatalogs.defaultGiftCatalog.associateBy { it.id }.toMutableMap()
        remoteItems.forEach { remote ->
            if (!remote.isAvailableForPurchase()) {
                byId.remove(remote.id)
            } else {
                byId[remote.id] = remote.copy(coinCost = remote.effectiveCoinCost())
            }
        }
        return byId.values
            .filter { it.isAvailableForPurchase() }
            .sortedWith(compareBy<GiftCenterItem> { it.displayOrder }.thenBy { it.effectiveCoinCost() })
    }

    /**
     * Resolves the effective Host Receiving % and Platform Commission % for a specific gift:
     * Uses per-gift override if configured (1..99 and summing to 100), otherwise global AppSettings
     * (default 70% Host / 30% Platform).
     */
    fun resolveGiftRevenueSplit(
        gift: GiftCenterItem?,
        appSettings: AppSettings
    ): Pair<Int, Int> {
        val gRecv = gift?.receiverRewardPercent
        val gPlat = gift?.platformSharePercent
        if (gRecv != null && gPlat != null && gRecv in 1..99 && gPlat in 1..99 && gRecv + gPlat == 100) {
            return gRecv to gPlat
        }
        val recv = appSettings.receiverRewardPercent.coerceIn(1, 99)
        val plat = (100 - recv).coerceIn(1, 99)
        return recv to plat
    }
}

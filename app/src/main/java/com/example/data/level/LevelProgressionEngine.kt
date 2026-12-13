package com.example.data.level

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * LALA LIVE — Complete Level 1–100 Progression Engine, Separate VIP 1–10 Engine,
 * and Separate Host Level / Agency Ranking Engine.
 *
 * Pure JVM logic — 100% unit-testable without Android/Firestore dependencies.
 *
 * Core Invariants:
 * - Free User Level (1–100) advances ONLY from verified completed gift sending.
 * - Receiving gifts NEVER increases sender level.
 * - Failed, refunded, reversed, or duplicate transactions NEVER count.
 * - Top-ups, withdrawals, and point conversions NEVER count.
 * - Level calculation NEVER modifies wallet balances.
 * - Paid VIP Membership (VIP 1–10) is completely separate from free User Level (1–100).
 * - Host Level (1–50) and Agency Ranking (D..Royal) are completely separate from User Level.
 */

const val MIN_USER_LEVEL = 1
const val MAX_USER_LEVEL = 100
const val DEFAULT_MAX_LEVEL = 150
const val MAX_CONFIGURABLE_LEVEL = 300
const val DEFAULT_CURVE_MULTIPLIER = 100L

/**
 * Exact 12-Tier Wealth Level Badge system (LV.0–LV.150+) matching LALA LIVE luxury visual identity.
 * Used uniformly across Me screen, Profile Detail, User DP popups, Live/Party chat, Viewers, and My Level.
 */
enum class WealthBadgeTier(
    val id: String,
    val label: String,
    val rangeLabel: String,
    val minLevel: Int,
    val maxLevel: Int,
    val startHex: Long,
    val endHex: Long,
    val borderHex: Long,
    val emblemBgHex: Long,
    val entryRibbonStartHex: Long,
    val entryRibbonEndHex: Long
) {
    TIER_1_9(
        id = "wealth_1_9",
        label = "Emerald Sprout",
        rangeLabel = "LV.1-LV.9",
        minLevel = 0,
        maxLevel = 9,
        startHex = 0xFF7ED321,
        endHex = 0xFFA3E635,
        borderHex = 0xFFD9F99D,
        emblemBgHex = 0xFF5CA812,
        entryRibbonStartHex = 0xFF55A81A,
        entryRibbonEndHex = 0xFF8CD928
    ),
    TIER_10_19(
        id = "wealth_10_19",
        label = "Bronze Ember",
        rangeLabel = "LV.10-LV.19",
        minLevel = 10,
        maxLevel = 19,
        startHex = 0xFFC57B5E,
        endHex = 0xFFE2A085,
        borderHex = 0xFFFED7AA,
        emblemBgHex = 0xFF9F5B40,
        entryRibbonStartHex = 0xFFB0664B,
        entryRibbonEndHex = 0xFFDB967B
    ),
    TIER_20_29(
        id = "wealth_20_29",
        label = "Sunlit Gold",
        rangeLabel = "LV.20-LV.29",
        minLevel = 20,
        maxLevel = 29,
        startHex = 0xFFEAB308,
        endHex = 0xFFFDE047,
        borderHex = 0xFFFEF9C3,
        emblemBgHex = 0xFFCA8A04,
        entryRibbonStartHex = 0xFFCA8A04,
        entryRibbonEndHex = 0xFFFACC15
    ),
    TIER_30_39(
        id = "wealth_30_39",
        label = "Amber Flame",
        rangeLabel = "LV.30-LV.39",
        minLevel = 30,
        maxLevel = 39,
        startHex = 0xFFEA580C,
        endHex = 0xFFFB923C,
        borderHex = 0xFFFFEDD5,
        emblemBgHex = 0xFFC2410C,
        entryRibbonStartHex = 0xFFDC5208,
        entryRibbonEndHex = 0xFFF97316
    ),
    TIER_40_49(
        id = "wealth_40_49",
        label = "Sky Sapphire",
        rangeLabel = "LV.40-LV.49",
        minLevel = 40,
        maxLevel = 49,
        startHex = 0xFF0284C7,
        endHex = 0xFF38BDF8,
        borderHex = 0xFFBAE6FD,
        emblemBgHex = 0xFF0369A1,
        entryRibbonStartHex = 0xFF0284C7,
        entryRibbonEndHex = 0xFF38BDF8
    ),
    TIER_50_59(
        id = "wealth_50_59",
        label = "Indigo Mystic",
        rangeLabel = "LV.50-LV.59",
        minLevel = 50,
        maxLevel = 59,
        startHex = 0xFF4F46E5,
        endHex = 0xFF9333EA,
        borderHex = 0xFFE9D5FF,
        emblemBgHex = 0xFF4338CA,
        entryRibbonStartHex = 0xFF4F46E5,
        entryRibbonEndHex = 0xFF9333EA
    ),
    TIER_60_69(
        id = "wealth_60_69",
        label = "Royal Amethyst",
        rangeLabel = "LV.60-LV.69",
        minLevel = 60,
        maxLevel = 69,
        startHex = 0xFFA21CAF,
        endHex = 0xFFEC4899,
        borderHex = 0xFFFBCFE8,
        emblemBgHex = 0xFF86198F,
        entryRibbonStartHex = 0xFF9333EA,
        entryRibbonEndHex = 0xFFEC4899
    ),
    TIER_70_79(
        id = "wealth_70_79",
        label = "Ruby Crimson",
        rangeLabel = "LV.70-LV.79",
        minLevel = 70,
        maxLevel = 79,
        startHex = 0xFFBE123C,
        endHex = 0xFFFB7185,
        borderHex = 0xFFFFE4E6,
        emblemBgHex = 0xFF9F1239,
        entryRibbonStartHex = 0xFFBE123C,
        entryRibbonEndHex = 0xFFF43F5E
    ),
    TIER_80_89(
        id = "wealth_80_89",
        label = "Solar Coral",
        rangeLabel = "LV.80-LV.89",
        minLevel = 80,
        maxLevel = 89,
        startHex = 0xFFF59E0B,
        endHex = 0xFFEC4899,
        borderHex = 0xFFFDE68A,
        emblemBgHex = 0xFFD97706,
        entryRibbonStartHex = 0xFFF59E0B,
        entryRibbonEndHex = 0xFFEC4899
    ),
    TIER_90_109(
        id = "wealth_90_109",
        label = "Imperial Crown",
        rangeLabel = "LV.90-LV.109",
        minLevel = 90,
        maxLevel = 109,
        startHex = 0xFFB91C1C,
        endHex = 0xFFF59E0B,
        borderHex = 0xFFFDE047,
        emblemBgHex = 0xFF991B1B,
        entryRibbonStartHex = 0xFFBE123C,
        entryRibbonEndHex = 0xFFF59E0B
    ),
    TIER_110_129(
        id = "wealth_110_129",
        label = "Celestial Monarch",
        rangeLabel = "LV.110-LV.129",
        minLevel = 110,
        maxLevel = 129,
        startHex = 0xFF6B21A8,
        endHex = 0xFFEC4899,
        borderHex = 0xFFFDE047,
        emblemBgHex = 0xFF581C87,
        entryRibbonStartHex = 0xFF6B21A8,
        entryRibbonEndHex = 0xFFEC4899
    ),
    TIER_130_PLUS(
        id = "wealth_130_plus",
        label = "Sovereign Legend",
        rangeLabel = "LV.130-LV.150",
        minLevel = 130,
        maxLevel = MAX_CONFIGURABLE_LEVEL,
        startHex = 0xFF18181B,
        endHex = 0xFF92400E,
        borderHex = 0xFFFDE047,
        emblemBgHex = 0xFF27272A,
        entryRibbonStartHex = 0xFF1C1917,
        entryRibbonEndHex = 0xFFD97706
    )
}

/**
 * Exact 7-Tier Charm Level Badge system (LV.0–LV.150+) earned by receiving gifts/gems.
 */
enum class CharmBadgeTier(
    val id: String,
    val label: String,
    val rangeLabel: String,
    val minLevel: Int,
    val maxLevel: Int,
    val startHex: Long,
    val endHex: Long,
    val borderHex: Long,
    val heartTintHex: Long
) {
    CHARM_1_9(
        id = "charm_1_9",
        label = "Sky Charm",
        rangeLabel = "LV.1-LV.9",
        minLevel = 0,
        maxLevel = 9,
        startHex = 0xFF60A5FA,
        endHex = 0xFF38BDF8,
        borderHex = 0xFFE0F2FE,
        heartTintHex = 0xFFFFFFFF
    ),
    CHARM_10_19(
        id = "charm_10_19",
        label = "Aqua Grace",
        rangeLabel = "LV.10-LV.19",
        minLevel = 10,
        maxLevel = 19,
        startHex = 0xFF2DD4BF,
        endHex = 0xFF22D3EE,
        borderHex = 0xFFCCFBF1,
        heartTintHex = 0xFFFDE047
    ),
    CHARM_20_29(
        id = "charm_20_29",
        label = "Orchid Allure",
        rangeLabel = "LV.20-LV.29",
        minLevel = 20,
        maxLevel = 29,
        startHex = 0xFF9333EA,
        endHex = 0xFFC084FC,
        borderHex = 0xFFF3E8FF,
        heartTintHex = 0xFFFDE68A
    ),
    CHARM_30_39(
        id = "charm_30_39",
        label = "Golden Radiance",
        rangeLabel = "LV.30-LV.39",
        minLevel = 30,
        maxLevel = 39,
        startHex = 0xFFD97706,
        endHex = 0xFFFB923C,
        borderHex = 0xFFFEF3C7,
        heartTintHex = 0xFFFFFBEB
    ),
    CHARM_40_59(
        id = "charm_40_59",
        label = "Rose Empress",
        rangeLabel = "LV.40-LV.59",
        minLevel = 40,
        maxLevel = 59,
        startHex = 0xFFDB2777,
        endHex = 0xFFF43F5E,
        borderHex = 0xFFFCE7F3,
        heartTintHex = 0xFFFDE047
    ),
    CHARM_60_89(
        id = "charm_60_89",
        label = "Crimson Queen",
        rangeLabel = "LV.60-LV.89",
        minLevel = 60,
        maxLevel = 89,
        startHex = 0xFFBE123C,
        endHex = 0xFFF59E0B,
        borderHex = 0xFFFDE68A,
        heartTintHex = 0xFFFFFBEB
    ),
    CHARM_90_PLUS(
        id = "charm_90_plus",
        label = "Imperial Diva",
        rangeLabel = "LV.90-LV.150",
        minLevel = 90,
        maxLevel = MAX_CONFIGURABLE_LEVEL,
        startHex = 0xFF312E81,
        endHex = 0xFFEC4899,
        borderHex = 0xFFFDE047,
        heartTintHex = 0xFFFDE047
    )
}

enum class LevelExclusiveVehicle(
    val id: String,
    val title: String,
    val subtitle: String,
    val defaultUnlockLevel: Int
) {
    GOLDEN_MOTORCYCLE(
        id = "vehicle_gold_moto",
        title = "3D Golden Motorcycle",
        subtitle = "Luxury Golden Chopper Entrance",
        defaultUnlockLevel = 31
    ),
    BLUE_SUPERCAR(
        id = "vehicle_blue_supercar",
        title = "3D Blue Supercar",
        subtitle = "Hyper-Neon Electric Supercar Entrance",
        defaultUnlockLevel = 54
    )
}

data class DynamicLevelProgress(
    val level: Int,
    val totalExp: Long,
    val currentLevelThreshold: Long,
    val nextLevelThreshold: Long?,
    val remainingToNext: Long,
    val progressFraction: Float,
    val isMaxLevel: Boolean,
    val maxLevel: Int
)

enum class LevelBadgeTier(
    val id: String,
    val displayName: String,
    val minLevel: Int,
    val maxLevel: Int,
    val primaryHex: Long,
    val secondaryHex: Long,
    val borderHex: Long,
    val emblemSymbol: String
) {
    BRONZE_SILVER(
        id = "bronze_silver",
        displayName = "Bronze Silver",
        minLevel = 1,
        maxLevel = 10,
        primaryHex = 0xFF8C6239,
        secondaryHex = 0xFFC0C7D0,
        borderHex = 0xFFE5DFD5,
        emblemSymbol = "◆"
    ),
    STEEL_SILVER(
        id = "steel_silver",
        displayName = "Emerald Teal",
        minLevel = 11,
        maxLevel = 20,
        primaryHex = 0xFF0F766E,
        secondaryHex = 0xFF2DD4BF,
        borderHex = 0xFFCCFBF1,
        emblemSymbol = "◈"
    ),
    GOLD(
        id = "gold",
        displayName = "Azure Cyan",
        minLevel = 21,
        maxLevel = 30,
        primaryHex = 0xFF1D4ED8,
        secondaryHex = 0xFF38BDF8,
        borderHex = 0xFFBAE6FD,
        emblemSymbol = "★"
    ),
    PREMIUM_GOLD(
        id = "premium_gold",
        displayName = "Amethyst Violet",
        minLevel = 31,
        maxLevel = 40,
        primaryHex = 0xFF6D28D9,
        secondaryHex = 0xFFA855F7,
        borderHex = 0xFFE9D5FF,
        emblemSymbol = "✦"
    ),
    PLATINUM(
        id = "platinum",
        displayName = "Royal Metallic",
        minLevel = 41,
        maxLevel = 50,
        primaryHex = 0xFF4C1D95,
        secondaryHex = 0xFFC084FC,
        borderHex = 0xFFE2E8F0,
        emblemSymbol = "❖"
    ),
    SAPPHIRE(
        id = "sapphire",
        displayName = "Imperial Gold",
        minLevel = 51,
        maxLevel = 60,
        primaryHex = 0xFFB45309,
        secondaryHex = 0xFFFACC15,
        borderHex = 0xFFFEF08A,
        emblemSymbol = "⬢"
    ),
    RUBY(
        id = "ruby",
        displayName = "Solar Gold",
        minLevel = 61,
        maxLevel = 70,
        primaryHex = 0xFFEA580C,
        secondaryHex = 0xFFF59E0B,
        borderHex = 0xFFFDE68A,
        emblemSymbol = "♦"
    ),
    DIAMOND(
        id = "diamond",
        displayName = "Crimson Ruby",
        minLevel = 71,
        maxLevel = 80,
        primaryHex = 0xFF9F1239,
        secondaryHex = 0xFFFB7185,
        borderHex = 0xFFFFE4E6,
        emblemSymbol = "❖"
    ),
    ROYAL_ELITE(
        id = "royal_elite",
        displayName = "Diamond Platinum",
        minLevel = 81,
        maxLevel = 90,
        primaryHex = 0xFF0E7490,
        secondaryHex = 0xFF67E8F9,
        borderHex = 0xFFF0F9FF,
        emblemSymbol = "♛"
    ),
    LEGENDARY(
        id = "legendary",
        displayName = "Royal Obsidian Gold",
        minLevel = 91,
        maxLevel = 99,
        primaryHex = 0xFF111118,
        secondaryHex = 0xFFD97706,
        borderHex = 0xFF7DD3FC,
        emblemSymbol = "✧"
    ),
    SIGNATURE_100(
        id = "signature_100",
        displayName = "Sovereign Obsidian 100",
        minLevel = 100,
        maxLevel = 100,
        primaryHex = 0xFF09090F,
        secondaryHex = 0xFFF59E0B,
        borderHex = 0xFFBAE6FD,
        emblemSymbol = "♛"
    )
}

@Keep
@IgnoreExtraProperties
data class LevelConfig(
    @DocumentId val id: String = "current",
    val version: Int = 1,
    val curveMultiplier: Long = DEFAULT_CURVE_MULTIPLIER,
    val thresholds: List<Long> = LevelProgressionEngine.defaultWealthThresholds(),
    val wealthThresholds: List<Long> = emptyList(),
    val charmThresholds: List<Long> = LevelProgressionEngine.defaultCharmThresholds(),
    val vehicleLv31MinLevel: Int = 31,
    val vehicleLv54MinLevel: Int = 54,
    val levelRewardsEnabled: Boolean = false,
    val levelRewardNotes: Map<String, String> = emptyMap(),
    val customBadgeUrls: Map<String, String> = emptyMap(),
    val updatedByUid: String = "system",
    val updatedByName: String = "LALA LIVE System",
    val changeNote: String = "Default LALA LIVE Wealth & Charm Level tables (Lv.0–Lv.150)",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    /** Returns the active Wealth EXP table indexed by level (0 = Lv.0, 1 = Lv.1, ..., N = Lv.N). */
    fun effectiveWealthThresholds(): List<Long> {
        val primary = if (wealthThresholds.size >= 10) wealthThresholds else thresholds
        return LevelProgressionEngine.safeWealthThresholds(primary)
    }

    /** Returns the active Charm EXP table indexed by level (0 = Lv.0, 1 = Lv.1, ..., N = Lv.N). */
    fun effectiveCharmThresholds(): List<Long> {
        return LevelProgressionEngine.safeCharmThresholds(charmThresholds)
    }
}

@Keep
@IgnoreExtraProperties
data class LevelConfigVersion(
    @DocumentId val id: String = "",
    val version: Int = 1,
    val curveMultiplier: Long = DEFAULT_CURVE_MULTIPLIER,
    val thresholds: List<Long> = emptyList(),
    val wealthThresholds: List<Long> = emptyList(),
    val charmThresholds: List<Long> = emptyList(),
    val vehicleLv31MinLevel: Int = 31,
    val vehicleLv54MinLevel: Int = 54,
    val levelRewardsEnabled: Boolean = false,
    val levelRewardNotes: Map<String, String> = emptyMap(),
    val customBadgeUrls: Map<String, String> = emptyMap(),
    val publishedByUid: String = "",
    val publishedByName: String = "",
    val changeNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class LevelProgressSnapshot(
    val level: Int,
    val totalGiftedCoins: Long,
    val currentLevelThreshold: Long,
    val nextLevelThreshold: Long?,
    val remainingCoinsToNext: Long,
    val progressFraction: Float,
    val isMaxLevel: Boolean,
    val tier: LevelBadgeTier
)

data class GiftProgressionOutcome(
    val accepted: Boolean,
    val reason: String,
    val previousLevel: Int,
    val newLevel: Int,
    val leveledUp: Boolean,
    val newTotalGiftedCoins: Long,
    val processedTxIds: Set<String>
)

data class LevelThresholdImpactPreview(
    val totalUsersEvaluated: Int,
    val usersLevelIncreased: Int,
    val usersLevelDecreased: Int,
    val usersUnchanged: Int,
    val maxLevelJump: Int,
    val maxLevelDrop: Int
)

object LevelProgressionEngine {

    /**
     * Exact LALA LIVE Wealth Level EXP table (Lv.0..Lv.150, 151 entries: index == level).
     * CEO can edit any value or append additional levels beyond Lv.150 (up to Lv.300).
     */
    fun defaultWealthThresholds(): List<Long> {
        val exactPrefix = listOf(
            0L, 500L, 1_300L, 2_500L, 4_500L, 16_500L, 36_500L, 66_500L, 106_500L, 156_500L,
            216_500L, 376_500L, 556_500L, 756_500L, 976_500L, 1_216_500L, 1_480_000L, 1_770_000L, 2_090_000L, 2_440_000L,
            2_830_000L, 3_250_000L, 3_720_000L, 4_240_000L, 4_800_000L, 5_420_000L, 6_110_000L, 6_860_000L, 7_690_000L, 8_600_000L,
            9_600_000L, 10_710_000L, 11_920_000L, 13_250_000L, 14_720_000L, 16_340_000L, 18_110_000L, 20_070_000L, 22_220_000L, 24_580_000L,
            27_180_000L, 30_040_000L, 33_190_000L, 36_650_000L, 40_460_000L, 44_640_000L, 49_250_000L, 54_320_000L, 59_890_000L, 66_020_000L,
            72_770_000L, 80_190_000L, 88_350_000L, 97_320_000L, 107_200_000L, 118_060_000L, 130_010_000L, 143_150_000L, 157_610_000L, 173_510_000L,
            191_010_000L, 210_250_000L, 231_420_000L, 254_700_000L, 280_310_000L, 308_490_000L, 339_480_000L, 373_570_000L,
            411_070_000L, 452_320_000L, 497_700_000L, 547_620_000L, 602_530_000L, 662_930_000L, 729_370_000L, 802_450_000L,
            882_840_000L, 971_270_000L, 1_068_540_000L, 1_175_540_000L, 1_293_240_000L, 1_422_710_000L,
            1_565_020_000L, 1_721_660_000L, 1_893_970_000L, 2_083_510_000L, 2_292_000_000L, 2_521_340_000L,
            2_773_620_000L, 3_051_130_000L, 3_356_380_000L, 3_692_160_000L, 4_061_520_000L, 4_467_810_000L,
            4_914_740_000L, 5_406_350_000L, 5_947_130_000L, 6_541_990_000L, 7_196_330_000L, 7_916_100_000L
        )
        val out = exactPrefix.toMutableList()
        var current = out.last()
        for (lvl in out.size..DEFAULT_MAX_LEVEL) {
            val nextRaw = (current.toDouble() * 1.075).toLong()
            val rounded = ((nextRaw + 500_000L) / 1_000_000L) * 1_000_000L
            current = maxOf(current + 1_000_000L, rounded)
            out.add(current)
        }
        return out
    }

    /**
     * Exact LALA LIVE Charm Level EXP table (Lv.0..Lv.150, 151 entries: index == level).
     * 1 Gem received = 1 Charm EXP. CEO can edit or extend up to Lv.300.
     */
    fun defaultCharmThresholds(): List<Long> {
        val exactPrefix = listOf(
            0L, 15_000L, 65_000L, 165_000L, 465_000L, 1_015_000L, 2_015_000L, 4_015_000L, 7_015_000L, 11_015_000L,
            16_015_000L, 22_015_000L, 29_015_000L, 37_015_000L, 46_015_000L, 56_015_000L, 67_020_000L, 79_120_000L, 92_430_000L, 107_070_000L,
            123_170_000L, 140_890_000L, 160_370_000L, 181_810_000L, 205_390_000L, 231_330_000L, 259_860_000L, 291_240_000L, 325_760_000L, 363_740_000L,
            405_510_000L, 451_460_000L, 502_010_000L, 557_610_000L
        )
        val out = exactPrefix.toMutableList()
        var current = out.last()
        for (lvl in out.size..DEFAULT_MAX_LEVEL) {
            val nextRaw = (current.toDouble() * 1.085).toLong()
            val rounded = ((nextRaw + 50_000L) / 100_000L) * 100_000L
            current = maxOf(current + 100_000L, rounded)
            out.add(current)
        }
        return out
    }

    /** Validates any dynamic Lv.0..Lv.N threshold list (10..301 items, starts at 0, strictly increasing). */
    fun validateDynamicThresholds(thresholds: List<Long>): Result<List<Long>> {
        if (thresholds.size < 10 || thresholds.size > MAX_CONFIGURABLE_LEVEL + 1) {
            return Result.failure(
                IllegalArgumentException("Thresholds must have 10..${MAX_CONFIGURABLE_LEVEL + 1} levels (found ${thresholds.size}).")
            )
        }
        if (thresholds.first() != 0L) {
            return Result.failure(IllegalArgumentException("Level 0 threshold must be 0 EXP."))
        }
        for (i in 1 until thresholds.size) {
            val prev = thresholds[i - 1]
            val cur = thresholds[i]
            if (cur <= prev) {
                return Result.failure(IllegalArgumentException("Lv.$i ($cur) must be strictly greater than Lv.${i - 1} ($prev)."))
            }
        }
        return Result.success(thresholds)
    }

    fun safeWealthThresholds(thresholds: List<Long>?): List<Long> {
        if (thresholds == null || thresholds.size < 10) return defaultWealthThresholds()
        // If Firestore still stores an older 100-entry quadratic table, upgrade seamlessly to the 151-entry Wealth table
        if (thresholds.size == 100 && thresholds.getOrNull(1) == 100L && thresholds.getOrNull(2) == 400L) {
            return defaultWealthThresholds()
        }
        return validateDynamicThresholds(thresholds).getOrElse { defaultWealthThresholds() }
    }

    fun safeCharmThresholds(thresholds: List<Long>?): List<Long> {
        if (thresholds == null || thresholds.size < 10) return defaultCharmThresholds()
        return validateDynamicThresholds(thresholds).getOrElse { defaultCharmThresholds() }
    }

    /** Binary-search O(log N) progress calculation on any dynamic Lv.0..Lv.N threshold table. */
    fun calculateDynamicProgress(totalExp: Long, thresholds: List<Long>): DynamicLevelProgress {
        val valid = validateDynamicThresholds(thresholds).getOrElse { defaultWealthThresholds() }
        val safeExp = totalExp.coerceAtLeast(0L)
        var lo = 0
        var hi = valid.lastIndex
        var bestIdx = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (valid[mid] <= safeExp) {
                bestIdx = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        val maxLvl = valid.lastIndex
        val isMax = bestIdx >= maxLvl
        val curThreshold = valid[bestIdx]
        val nextThreshold = if (isMax) null else valid[bestIdx + 1]
        val remaining = if (nextThreshold == null) 0L else (nextThreshold - safeExp).coerceAtLeast(0L)
        val fraction = if (nextThreshold == null) {
            1f
        } else {
            val span = (nextThreshold - curThreshold).coerceAtLeast(1L)
            ((safeExp - curThreshold).toDouble() / span.toDouble()).toFloat().coerceIn(0f, 1f)
        }
        return DynamicLevelProgress(
            level = bestIdx,
            totalExp = safeExp,
            currentLevelThreshold = curThreshold,
            nextLevelThreshold = nextThreshold,
            remainingToNext = remaining,
            progressFraction = fraction,
            isMaxLevel = isMax,
            maxLevel = maxLvl
        )
    }

    fun calculateWealthProgress(
        totalWealthExp: Long,
        thresholds: List<Long> = defaultWealthThresholds()
    ): DynamicLevelProgress = calculateDynamicProgress(totalWealthExp, safeWealthThresholds(thresholds))

    fun calculateCharmProgress(
        totalEarnedGems: Long,
        thresholds: List<Long> = defaultCharmThresholds()
    ): DynamicLevelProgress = calculateDynamicProgress(totalEarnedGems, safeCharmThresholds(thresholds))

    /** Maps any Wealth level (0..300) to its exact 12-tier visual badge style. */
    fun wealthBadgeTierForLevel(level: Int): WealthBadgeTier {
        val clamped = level.coerceIn(0, MAX_CONFIGURABLE_LEVEL)
        return WealthBadgeTier.entries.firstOrNull { clamped in it.minLevel..it.maxLevel }
            ?: WealthBadgeTier.TIER_130_PLUS
    }

    /** Maps any Charm level (0..300) to its exact 7-tier heart badge style. */
    fun charmBadgeTierForLevel(level: Int): CharmBadgeTier {
        val clamped = level.coerceIn(0, MAX_CONFIGURABLE_LEVEL)
        return CharmBadgeTier.entries.firstOrNull { clamped in it.minLevel..it.maxLevel }
            ?: CharmBadgeTier.CHARM_90_PLUS
    }

    /** Returns the next tier upgrade milestone level (e.g. Lv.63 -> Lv.70, Lv.8 -> Lv.10). */
    fun nextWealthTierLevel(level: Int): Int? {
        val clamped = level.coerceIn(0, MAX_CONFIGURABLE_LEVEL)
        val tiers = WealthBadgeTier.entries
        val idx = tiers.indexOfFirst { clamped in it.minLevel..it.maxLevel }
        if (idx < 0 || idx >= tiers.lastIndex) return null
        return tiers[idx + 1].minLevel
    }

    fun nextCharmTierLevel(level: Int): Int? {
        val clamped = level.coerceIn(0, MAX_CONFIGURABLE_LEVEL)
        val tiers = CharmBadgeTier.entries
        val idx = tiers.indexOfFirst { clamped in it.minLevel..it.maxLevel }
        if (idx < 0 || idx >= tiers.lastIndex) return null
        return tiers[idx + 1].minLevel
    }

    /** Returns the auto-unlocked 3D Exclusive Vehicle for a user's Wealth Level (Lv.31 Moto, Lv.54 Supercar). */
    fun exclusiveVehicleForLevel(
        wealthLevel: Int,
        lv31Min: Int = 31,
        lv54Min: Int = 54
    ): LevelExclusiveVehicle? = when {
        wealthLevel >= lv54Min -> LevelExclusiveVehicle.BLUE_SUPERCAR
        wealthLevel >= lv31Min -> LevelExclusiveVehicle.GOLDEN_MOTORCYCLE
        else -> null
    }

    /** Exact default legacy formula: requiredCoins(level) = multiplier * (level - 1)^2 */
    fun defaultThresholdForLevel(level: Int, multiplier: Long = DEFAULT_CURVE_MULTIPLIER): Long {
        require(level in MIN_USER_LEVEL..MAX_USER_LEVEL) { "Level must be in $MIN_USER_LEVEL..$MAX_USER_LEVEL" }
        require(multiplier >= 1L) { "Curve multiplier must be >= 1" }
        val delta = (level - 1).toLong()
        return multiplier * delta * delta
    }

    fun generateDefaultThresholds(multiplier: Long = DEFAULT_CURVE_MULTIPLIER): List<Long> {
        val safeMult = multiplier.coerceAtLeast(1L)
        return (MIN_USER_LEVEL..MAX_USER_LEVEL).map { lvl -> defaultThresholdForLevel(lvl, safeMult) }
    }

    /**
     * Validates a 100-level threshold table (legacy compatibility):
     * - Exactly 100 entries (index 0 = Level 1 .. index 99 = Level 100)
     * - Level 1 threshold must be 0
     * - All values non-negative and strictly monotonic increasing
     */
    fun validateThresholds(thresholds: List<Long>): Result<List<Long>> {
        if (thresholds.size != MAX_USER_LEVEL) {
            return Result.failure(IllegalArgumentException("Thresholds must contain exactly $MAX_USER_LEVEL levels (found ${thresholds.size})."))
        }
        if (thresholds.first() != 0L) {
            return Result.failure(IllegalArgumentException("Level 1 threshold must be 0 coins."))
        }
        for (i in 1 until thresholds.size) {
            val prev = thresholds[i - 1]
            val cur = thresholds[i]
            if (cur < 0L) {
                return Result.failure(IllegalArgumentException("Level ${i + 1} threshold cannot be negative."))
            }
            if (cur <= prev) {
                return Result.failure(
                    IllegalArgumentException(
                        "Level ${i + 1} ($cur) must be strictly greater than Level $i ($prev)."
                    )
                )
            }
        }
        return Result.success(thresholds)
    }

    /** Safely normalizes legacy 100-level thresholds (falling back to defaults if corrupted/empty). */
    fun safeThresholds(thresholds: List<Long>?): List<Long> {
        if (thresholds == null) return generateDefaultThresholds()
        return validateThresholds(thresholds).getOrElse { generateDefaultThresholds() }
    }

    /** Binary-search O(log 100) calculation of current user level and progress snapshot. */
    fun calculateProgress(
        totalGiftedCoins: Long,
        thresholds: List<Long> = generateDefaultThresholds()
    ): LevelProgressSnapshot {
        val valid = safeThresholds(thresholds)
        val safeCoins = totalGiftedCoins.coerceAtLeast(0L)

        var lo = 0
        var hi = valid.lastIndex
        var bestIdx = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (valid[mid] <= safeCoins) {
                bestIdx = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        val level = (bestIdx + 1).coerceIn(MIN_USER_LEVEL, MAX_USER_LEVEL)
        val isMax = level >= MAX_USER_LEVEL
        val currentThreshold = valid[bestIdx]
        val nextThreshold = if (isMax) null else valid[bestIdx + 1]
        val remaining = if (nextThreshold == null) 0L else (nextThreshold - safeCoins).coerceAtLeast(0L)
        val progress = if (nextThreshold == null) {
            1f
        } else {
            val span = (nextThreshold - currentThreshold).coerceAtLeast(1L)
            ((safeCoins - currentThreshold).toDouble() / span.toDouble()).toFloat().coerceIn(0f, 1f)
        }
        return LevelProgressSnapshot(
            level = level,
            totalGiftedCoins = safeCoins,
            currentLevelThreshold = currentThreshold,
            nextLevelThreshold = nextThreshold,
            remainingCoinsToNext = remaining,
            progressFraction = progress,
            isMaxLevel = isMax,
            tier = badgeTierForLevel(level)
        )
    }

    /**
     * Applies a single gift event to a sender's verified progression.
     * - Strictly requires eventType == "gift_sent" and status == "completed".
     * - Deduplicates by txId (retries never double-count).
     * - Rejects non-gift events (topup, withdrawal, conversion, gift_received).
     * - Handles verified refund/reversal if status == "refunded" or "reversed" on a previously counted txId.
     */
    fun applyVerifiedGiftEvent(
        currentTotalGiftedCoins: Long,
        processedTxIds: Set<String>,
        txId: String,
        eventType: String,
        status: String,
        coinsSpent: Long,
        thresholds: List<Long> = generateDefaultThresholds()
    ): GiftProgressionOutcome {
        val safeCurrent = currentTotalGiftedCoins.coerceAtLeast(0L)
        val beforeSnap = calculateProgress(safeCurrent, thresholds)

        if (txId.isBlank()) {
            return GiftProgressionOutcome(false, "Missing transaction ID", beforeSnap.level, beforeSnap.level, false, safeCurrent, processedTxIds)
        }
        if (eventType != "gift_sent") {
            return GiftProgressionOutcome(false, "Only verified gift sending counts toward user level (ignored: $eventType)", beforeSnap.level, beforeSnap.level, false, safeCurrent, processedTxIds)
        }
        if (coinsSpent <= 0L) {
            return GiftProgressionOutcome(false, "Gift coin amount must be positive", beforeSnap.level, beforeSnap.level, false, safeCurrent, processedTxIds)
        }

        if (status == "refunded" || status == "reversed") {
            if (txId !in processedTxIds) {
                return GiftProgressionOutcome(false, "Refund ignored for uncounted transaction", beforeSnap.level, beforeSnap.level, false, safeCurrent, processedTxIds)
            }
            val reduced = (safeCurrent - coinsSpent).coerceAtLeast(0L)
            val afterSnap = calculateProgress(reduced, thresholds)
            return GiftProgressionOutcome(
                accepted = true,
                reason = "Reversed refunded gift progression",
                previousLevel = beforeSnap.level,
                newLevel = afterSnap.level,
                leveledUp = false,
                newTotalGiftedCoins = reduced,
                processedTxIds = processedTxIds - txId
            )
        }

        if (status != "completed") {
            return GiftProgressionOutcome(false, "Non-completed gift ($status) does not grant level progression", beforeSnap.level, beforeSnap.level, false, safeCurrent, processedTxIds)
        }
        if (txId in processedTxIds) {
            return GiftProgressionOutcome(false, "Duplicate gift transaction $txId rejected", beforeSnap.level, beforeSnap.level, false, safeCurrent, processedTxIds)
        }

        val updatedTotal = (safeCurrent + coinsSpent).coerceAtLeast(safeCurrent)
        val afterSnap = calculateProgress(updatedTotal, thresholds)
        return GiftProgressionOutcome(
            accepted = true,
            reason = "Applied +$coinsSpent verified gift coins",
            previousLevel = beforeSnap.level,
            newLevel = afterSnap.level,
            leveledUp = afterSnap.level > beforeSnap.level,
            newTotalGiftedCoins = updatedTotal,
            processedTxIds = processedTxIds + txId
        )
    }

    /** Computes impact preview for CEO before publishing updated level thresholds. */
    fun previewThresholdImpact(
        userGiftedTotals: List<Long>,
        oldThresholds: List<Long>,
        newThresholds: List<Long>
    ): LevelThresholdImpactPreview {
        var inc = 0
        var dec = 0
        var same = 0
        var maxJump = 0
        var maxDrop = 0
        userGiftedTotals.forEach { total ->
            val oldLvl = calculateProgress(total, oldThresholds).level
            val newLvl = calculateProgress(total, newThresholds).level
            val diff = newLvl - oldLvl
            when {
                diff > 0 -> {
                    inc++
                    if (diff > maxJump) maxJump = diff
                }
                diff < 0 -> {
                    dec++
                    if (-diff > maxDrop) maxDrop = -diff
                }
                else -> same++
            }
        }
        return LevelThresholdImpactPreview(
            totalUsersEvaluated = userGiftedTotals.size,
            usersLevelIncreased = inc,
            usersLevelDecreased = dec,
            usersUnchanged = same,
            maxLevelJump = maxJump,
            maxLevelDrop = maxDrop
        )
    }

    /** Maps every level 1..100 to its exact badge tier. */
    fun badgeTierForLevel(level: Int): LevelBadgeTier {
        val clamped = level.coerceIn(MIN_USER_LEVEL, MAX_USER_LEVEL)
        return LevelBadgeTier.entries.first { clamped in it.minLevel..it.maxLevel }
    }

    /** Distinct per-level visual title & sub-rank motif across all 100 levels. */
    fun badgeTitleForLevel(level: Int): String {
        val clamped = level.coerceIn(MIN_USER_LEVEL, MAX_USER_LEVEL)
        val tier = badgeTierForLevel(clamped)
        if (clamped == 100) return "LALA LIVE Sovereign 100"
        val subRank = ((clamped - tier.minLevel) + 1)
        val roman = listOf("I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X")
            .getOrElse(subRank - 1) { "$subRank" }
        return "${tier.displayName} $roman"
    }

    private fun jsonEscape(value: String): String = buildString(value.length + 8) {
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }

    private fun jsonUnescape(value: String): String = buildString(value.length) {
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (val next = value[i + 1]) {
                    '\\' -> append('\\')
                    '"' -> append('"')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    't' -> append('\t')
                    else -> append(next)
                }
                i += 2
            } else {
                append(c)
                i++
            }
        }
    }

    private fun parseStringMapBlock(json: String, fieldName: String): Map<String, String> {
        val blockMatch = Regex("\"$fieldName\"\\s*:\\s*\\{([^}]*)\\}", RegexOption.DOT_MATCHES_ALL)
            .find(json) ?: return emptyMap()
        val body = blockMatch.groupValues[1]
        val entryRegex = Regex("\"((?:\\\\.|[^\"\\\\])*)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
        val result = linkedMapOf<String, String>()
        entryRegex.findAll(body).forEach { m ->
            result[jsonUnescape(m.groupValues[1])] = jsonUnescape(m.groupValues[2])
        }
        return result
    }

    /** Exports LevelConfig to clean RFC-8259 JSON for CEO backup/import (pure Kotlin, zero Android stub deps). */
    fun exportConfigJson(config: LevelConfig): String {
        val safe = safeThresholds(config.thresholds)
        return buildString {
            appendLine("{")
            appendLine("  \"version\": ${config.version},")
            appendLine("  \"curveMultiplier\": ${config.curveMultiplier},")
            appendLine("  \"levelRewardsEnabled\": ${config.levelRewardsEnabled},")
            appendLine("  \"changeNote\": \"${jsonEscape(config.changeNote)}\",")
            appendLine("  \"thresholds\": [${safe.joinToString(", ")}],")
            append("  \"levelRewardNotes\": {")
            append(
                config.levelRewardNotes.entries.joinToString(", ") { (k, v) ->
                    "\"${jsonEscape(k)}\": \"${jsonEscape(v)}\""
                }
            )
            appendLine("},")
            append("  \"customBadgeUrls\": {")
            append(
                config.customBadgeUrls.entries.joinToString(", ") { (k, v) ->
                    "\"${jsonEscape(k)}\": \"${jsonEscape(v)}\""
                }
            )
            appendLine("}")
            append("}")
        }
    }

    /** Imports and strictly validates a LevelConfig JSON payload (pure Kotlin). */
    fun importConfigJson(jsonText: String): Result<LevelConfig> {
        return runCatching {
            val trimmed = jsonText.trim()
            require(trimmed.startsWith("{") && trimmed.endsWith("}")) { "Invalid JSON object" }

            val thresholdsMatch = Regex("\"thresholds\"\\s*:\\s*\\[([^\\]]*)\\]", RegexOption.DOT_MATCHES_ALL)
                .find(trimmed) ?: throw IllegalArgumentException("Missing thresholds array")
            val parsedThresholds = thresholdsMatch.groupValues[1]
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { it.toLongOrNull() ?: throw IllegalArgumentException("Invalid threshold number: $it") }
            val validated = validateThresholds(parsedThresholds).getOrThrow()

            val version = Regex("\"version\"\\s*:\\s*(\\d+)").find(trimmed)?.groupValues?.get(1)?.toIntOrNull() ?: 1
            val multiplier = Regex("\"curveMultiplier\"\\s*:\\s*(\\d+)").find(trimmed)?.groupValues?.get(1)?.toLongOrNull() ?: DEFAULT_CURVE_MULTIPLIER
            val rewardsEnabled = Regex("\"levelRewardsEnabled\"\\s*:\\s*(true|false)").find(trimmed)?.groupValues?.get(1)?.toBooleanStrictOrNull() ?: false
            val changeNote = Regex("\"changeNote\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(trimmed)?.groupValues?.get(1)?.let(::jsonUnescape) ?: "Imported level configuration"

            LevelConfig(
                version = version.coerceAtLeast(1),
                curveMultiplier = multiplier.coerceAtLeast(1L),
                thresholds = validated,
                levelRewardsEnabled = rewardsEnabled,
                levelRewardNotes = parseStringMapBlock(trimmed, "levelRewardNotes"),
                customBadgeUrls = parseStringMapBlock(trimmed, "customBadgeUrls"),
                changeNote = changeNote.take(200)
            )
        }
    }
}

// =========================================================================
// SEPARATE PAID VIP MEMBERSHIP SYSTEM (VIP 1–10) — NEVER MIXED WITH LEVEL!
// =========================================================================

@Keep
@IgnoreExtraProperties
data class VipTierConfig(
    val tier: Int = 1,
    val name: String = "VIP 1",
    val priceCoins: Int = 1000,
    val durationDays: Int = 30,
    val badgeTitle: String = "Bronze VIP",
    val accentHex: Long = 0xFFD97706,
    val benefits: List<String> = emptyList(),
    val enabled: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class VipConfig(
    @DocumentId val id: String = "current",
    val tiers: List<VipTierConfig> = VipEngine.defaultTiers(),
    val updatedByUid: String = "system",
    val updatedByName: String = "LALA LIVE System",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VipMembership(
    @DocumentId val id: String = "",
    val userId: String = "",
    val tier: Int = 0, // 0 = no active VIP, 1..10 = active VIP tier
    val tierName: String = "",
    val activatedAtMillis: Long = 0L,
    val expiresAtMillis: Long = 0L,
    val autoRenew: Boolean = false,
    val grantedByCeo: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VipHistoryRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val tier: Int = 1,
    val action: String = "purchase", // purchase, renew, ceo_grant, revoke, expire
    val coinsPaid: Int = 0,
    val durationDays: Int = 30,
    val expiresAtMillis: Long = 0L,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

object VipEngine {
    const val MIN_VIP_TIER = 1
    const val MAX_VIP_TIER = 10

    fun frameIdForTier(tier: Int): String = "vip_frame_${tier.coerceIn(MIN_VIP_TIER, MAX_VIP_TIER)}"
    fun entryEffectIdForTier(tier: Int): String = "vip_entry_${tier.coerceIn(MIN_VIP_TIER, MAX_VIP_TIER)}"

    fun supportsStealthEntry(vipTier: Int): Boolean = vipTier >= 9
    fun hasAntiKickImmunity(vipTier: Int): Boolean = vipTier >= 10

    fun defaultTiers(): List<VipTierConfig> = listOf(
        VipTierConfig(1, "VIP 1", 1_200, 30, "VIP 1", 0xFFCD7F32, listOf("VIP 1 Star Crest Frame (Auto-Equipped)", "VIP 1 Starlight Room Arrival Banner", "Priority Customer Support")),
        VipTierConfig(2, "VIP 2", 2_500, 30, "VIP 2", 0xFF94A3B8, listOf("VIP 2 Silver Halo Frame (Auto-Equipped)", "VIP 2 Silver Mist Room Entry", "5% Store Privilege Discount")),
        VipTierConfig(3, "VIP 3", 5_000, 30, "VIP 3", 0xFFF59E0B, listOf("VIP 3 Animated Golden Aureole Frame", "VIP 3 Golden Ribbon Entrance", "Highlighted Room Chat Name")),
        VipTierConfig(4, "VIP 4", 9_000, 30, "VIP 4", 0xFF38BDF8, listOf("VIP 4 Platinum Crown Frame", "VIP 4 Platinum Wave Arrival", "Priority Party Seat Request • 10% Store Off")),
        VipTierConfig(5, "VIP 5", 15_000, 30, "VIP 5", 0xFF10B981, listOf("VIP 5 Emerald Gemstone Frame", "VIP 5 Emerald Aurora Entrance", "Custom Luxury Room Chat Bubble")),
        VipTierConfig(6, "VIP 6", 25_000, 30, "VIP 6", 0xFF3B82F6, listOf("VIP 6 Royal Sapphire Frame", "VIP 6 Sapphire Comet Arrival", "Anti-Mute Shield in Public Chat • Megaphone x3/day")),
        VipTierConfig(7, "VIP 7", 40_000, 30, "VIP 7", 0xFFE11D48, listOf("VIP 7 Ruby Monarch Frame", "VIP 7 Ruby Supercar Stage Arrival", "Dedicated VIP Host Concierge")),
        VipTierConfig(8, "VIP 8", 65_000, 30, "VIP 8", 0xFF06B6D4, listOf("VIP 8 Diamond Prism Frame", "VIP 8 Diamond Phoenix Arrival", "Rare Numeric ID Reservation Access")),
        VipTierConfig(9, "VIP 9", 100_000, 30, "VIP 9", 0xFF8B5CF6, listOf("VIP 9 Imperial Dragon Frame & Full Arrival", "Stealth / Hidden Room Entry (Invisible Mode)", "24/7 Executive VIP Desk")),
        VipTierConfig(10, "VIP 10", 180_000, 30, "VIP 10", 0xFFFFD700, listOf("VIP 10 Sovereign Emperor Frame & Crown Arrival", "Anti-Kick Immunity (Cannot be kicked from rooms)", "Stealth / Hidden Room Entry + Sovereign Spotlight"))
    )

    fun isActive(membership: VipMembership?, nowMillis: Long): Boolean {
        if (membership == null) return false
        return membership.tier in MIN_VIP_TIER..MAX_VIP_TIER && membership.expiresAtMillis > nowMillis
    }

    fun effectiveVipTier(membership: VipMembership?, nowMillis: Long): Int {
        return if (isActive(membership, nowMillis)) membership!!.tier else 0
    }

    fun remainingDays(membership: VipMembership?, nowMillis: Long): Int {
        if (!isActive(membership, nowMillis)) return 0
        val diff = membership!!.expiresAtMillis - nowMillis
        return ((diff + 86_399_999L) / 86_400_000L).toInt().coerceAtLeast(1)
    }

    /** Computes updated expiry millis when purchasing or extending VIP without mutating user level. */
    fun computeNewExpiryMillis(
        existing: VipMembership?,
        targetTier: Int,
        durationDays: Int,
        nowMillis: Long
    ): Long {
        val safeDays = durationDays.coerceIn(1, 3650).toLong()
        val addMillis = safeDays * 86_400_000L
        val base = if (existing != null && existing.tier == targetTier && existing.expiresAtMillis > nowMillis) {
            existing.expiresAtMillis
        } else {
            nowMillis
        }
        return base + addMillis
    }
}

// =========================================================================
// SEPARATE HOST LEVEL (1–50) & AGENCY RANKING (D..ROYAL) ENGINE
// =========================================================================

data class HostRankResult(
    val hostLevel: Int,
    val title: String,
    val score: Long,
    val nextLevelScore: Long?,
    val progressFraction: Float
)

data class AgencyRankResult(
    val tier: String, // D, C, B, A, S, ROYAL
    val displayName: String,
    val totalScore: Long,
    val nextTierScore: Long?,
    val progressFraction: Float
)

object HostAndAgencyRankingEngine {
    const val MAX_HOST_LEVEL = 50

    /**
     * Computes Host Level (1..50) strictly from verified host broadcast performance
     * (points received, valid sessions, working hours) — completely independent from sender gifting level.
     */
    fun computeHostLevel(
        totalPointsEarned: Long,
        liveSessions: Int,
        workingHours: Int
    ): HostRankResult {
        val score = totalPointsEarned.coerceAtLeast(0L) +
            (liveSessions.coerceAtLeast(0).toLong() * 500L) +
            (workingHours.coerceAtLeast(0).toLong() * 1_000L)
        val thresholds = (1..MAX_HOST_LEVEL).map { lvl ->
            val d = (lvl - 1).toLong()
            2_500L * d * d
        }
        var level = 1
        for (i in thresholds.indices) {
            if (score >= thresholds[i]) level = i + 1 else break
        }
        val cur = thresholds[level - 1]
        val next = if (level >= MAX_HOST_LEVEL) null else thresholds[level]
        val progress = if (next == null) 1f else ((score - cur).toFloat() / (next - cur).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        val title = when {
            level >= 45 -> "Global Star Host"
            level >= 30 -> "Diamond Host"
            level >= 18 -> "Gold Host"
            level >= 8 -> "Rising Host"
            else -> "Verified Host"
        }
        return HostRankResult(level, title, score, next, progress)
    }

    /**
     * Computes Agency Ranking (D..ROYAL) strictly from active host count and agency earnings
     * — completely independent from user gifting level and VIP.
     */
    fun computeAgencyRank(
        activeHostsCount: Int,
        accumulatedEarnings: Long
    ): AgencyRankResult {
        val score = accumulatedEarnings.coerceAtLeast(0L) + (activeHostsCount.coerceAtLeast(0).toLong() * 25_000L)
        val tiers = listOf(
            Triple("D", "Starter Agency", 0L),
            Triple("C", "Growth Agency", 500_000L),
            Triple("B", "Premier Agency", 2_000_000L),
            Triple("A", "Diamond Agency", 5_000_000L),
            Triple("S", "Top Partner Agency", 15_000_000L),
            Triple("ROYAL", "Royal Executive Agency", 40_000_000L)
        )
        var idx = 0
        for (i in tiers.indices) {
            if (score >= tiers[i].third) idx = i else break
        }
        val current = tiers[idx]
        val next = tiers.getOrNull(idx + 1)
        val progress = if (next == null) 1f else ((score - current.third).toFloat() / (next.third - current.third).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        return AgencyRankResult(
            tier = current.first,
            displayName = current.second,
            totalScore = score,
            nextTierScore = next?.third,
            progressFraction = progress
        )
    }
}

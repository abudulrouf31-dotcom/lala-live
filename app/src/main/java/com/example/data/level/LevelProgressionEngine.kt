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
const val DEFAULT_CURVE_MULTIPLIER = 100L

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
    val thresholds: List<Long> = LevelProgressionEngine.generateDefaultThresholds(DEFAULT_CURVE_MULTIPLIER),
    val levelRewardsEnabled: Boolean = false,
    val levelRewardNotes: Map<String, String> = emptyMap(),
    val customBadgeUrls: Map<String, String> = emptyMap(),
    val updatedByUid: String = "system",
    val updatedByName: String = "LALA LIVE System",
    val changeNote: String = "Default quadratic curve: 100 * (level - 1)^2",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LevelConfigVersion(
    @DocumentId val id: String = "",
    val version: Int = 1,
    val curveMultiplier: Long = DEFAULT_CURVE_MULTIPLIER,
    val thresholds: List<Long> = emptyList(),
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

    /** Exact default formula: requiredCoins(level) = multiplier * (level - 1)^2 */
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
     * Validates a 100-level threshold table before CEO publish or import:
     * - Exactly 100 entries (index 0 = Level 1 .. index 99 = Level 100)
     * - Level 1 threshold must be 0
     * - All values non-negative and strictly monotonic increasing (no duplicates, no regressions)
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

    /** Safely normalizes thresholds from Firestore (falling back to defaults if corrupted/empty). */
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

    fun defaultTiers(): List<VipTierConfig> = listOf(
        VipTierConfig(1, "VIP 1 • Star", 1_200, 30, "Star VIP", 0xFFCD7F32, listOf("VIP 1 profile crest", "Highlighted room join notice", "Priority support queue")),
        VipTierConfig(2, "VIP 2 • Silver", 2_500, 30, "Silver VIP", 0xFF94A3B8, listOf("All VIP 1 perks", "Exclusive Silver chat frame", "5% Store privilege discount")),
        VipTierConfig(3, "VIP 3 • Gold", 5_000, 30, "Gold VIP", 0xFFF59E0B, listOf("All VIP 2 perks", "Golden room entrance ribbon", "Visitor stealth mode")),
        VipTierConfig(4, "VIP 4 • Platinum", 9_000, 30, "Platinum VIP", 0xFFE2E8F0, listOf("All VIP 3 perks", "Priority seat request badge", "10% Store privilege discount")),
        VipTierConfig(5, "VIP 5 • Emerald", 15_000, 30, "Emerald VIP", 0xFF10B981, listOf("All VIP 4 perks", "Emerald entrance animation", "Custom room chat bubble")),
        VipTierConfig(6, "VIP 6 • Sapphire", 25_000, 30, "Sapphire VIP", 0xFF3B82F6, listOf("All VIP 5 perks", "Global room megaphone x3/day", "Anti-mute protection in public chat")),
        VipTierConfig(7, "VIP 7 • Ruby", 40_000, 30, "Ruby VIP", 0xFFE11D48, listOf("All VIP 6 perks", "Ruby royal entrance ride", "Dedicated VIP host concierge")),
        VipTierConfig(8, "VIP 8 • Diamond", 65_000, 30, "Diamond VIP", 0xFF06B6D4, listOf("All VIP 7 perks", "Diamond halo avatar frame", "Rare ID reservation access")),
        VipTierConfig(9, "VIP 9 • Imperial", 100_000, 30, "Imperial VIP", 0xFF8B5CF6, listOf("All VIP 8 perks", "Imperial Dragon stage entrance", "24/7 Executive VIP desk")),
        VipTierConfig(10, "VIP 10 • Sovereign", 180_000, 30, "Sovereign VIP", 0xFFFFD700, listOf("All VIP 9 perks", "Sovereign Crown global spotlight", "Custom animated profile theme"))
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

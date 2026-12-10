package com.example.data.game

import com.google.firebase.Timestamp

/**
 * Authoritative configuration for a single betting area on the Fruit Roller table.
 * Explicitly separates:
 * - [winProbabilityWeight]: relative selection probability weight (never confused with payout).
 * - [payoutMultiplier]: total return multiplier when [usePercentReturn] is false (e.g. 4.0 -> 100 bet returns 400 coins = +300 net profit).
 * - [returnRatePercent]: explicit total-return percentage when [usePercentReturn] is true (e.g. 104.0 -> 100 bet returns 104 coins = +4% net profit).
 */
data class FruitSlotConfig(
    val id: String = "",
    val name: String = "",
    val emoji: String = "",
    val imageUrl: String = "",
    val gridRow: Int = 0,
    val gridCol: Int = 0,
    val payoutMultiplier: Double = 4.0,
    val returnRatePercent: Double = 400.0,
    val usePercentReturn: Boolean = false,
    val winProbabilityWeight: Double = 10.0,
    val maxBetPerRound: Long = 2_000_000L,
    val enabled: Boolean = true
)

enum class FruitEconomyMode(val label: String, val subtitle: String) {
    BALANCED("Balanced", "Balanced house margin & player win frequency"),
    MID_TIER_FOCUS("Mid-Tier Win", "Boosts x4–x15 fruit hits & protects mid-bet rewards"),
    HIGH_HOUSE_RESERVE("High Reserve", "Stronger house profit margin & tighter high-bet caps"),
    PROMO_BOOST("Event Boost", "Boosted win frequency & BIG/SUPER LUCK hits")
}

enum class FruitBetTier(val label: String) {
    SMALL("Small Bet"),
    MID("Mid Bet"),
    HIGH("High Bet")
}

/**
 * Global real-time Fruit Roller configuration controlled exclusively by authorized CEO/Admin.
 * Fairness guarantee: there are NO fields or switches to force a specific user win/loss or override a round.
 * All economy win/loss rates and bet-tier payout limits apply transparently across upcoming rounds.
 */
data class FruitRollerConfig(
    val enabled: Boolean = true,
    val bettingEnabled: Boolean = true,
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "Fruit Roller is undergoing scheduled maintenance. Please check back shortly.",
    val stagingTestMode: Boolean = false,
    val initialTestCoins: Long = 50_000L,
    val minBet: Long = 100L,
    val maxBet: Long = 1_000_000L,
    val availableChips: List<Long> = listOf(100L, 1_000L, 5_000L, 10_000L, 100_000L),
    val roundDurationSeconds: Int = 15,
    val spinDurationSeconds: Int = 6,
    val resultDurationSeconds: Int = 4,
    val maxPayoutPerRound: Long = 50_000_000L,
    val dailyUserBetLimit: Long = 20_000_000L,
    val dailyUserPayoutLimit: Long = 100_000_000L,
    val bigLuckWeight: Double = 4.5,
    val superLuckWeight: Double = 2.5,
    val economyMode: String = FruitEconomyMode.BALANCED.name,
    val targetWinRatePercent: Double = 45.0,
    val smallBetThreshold: Long = 1_000L,
    val midBetThreshold: Long = 10_000L,
    val smallBetPayoutCap: Long = 100_000L,
    val midBetPayoutCap: Long = 1_500_000L,
    val highBetPayoutCap: Long = 15_000_000L,
    val highBetRiskControlEnabled: Boolean = true,
    val fruits: List<FruitSlotConfig> = defaultFruitSlots(),
    val configVersion: Long = 1L,
    val updatedByUid: String = "",
    val updatedByName: String = "System",
    val updatedAt: Timestamp? = null
) {
    val parsedEconomyMode: FruitEconomyMode
        get() = runCatching { FruitEconomyMode.valueOf(economyMode) }.getOrDefault(FruitEconomyMode.BALANCED)

    val houseLossRatePercent: Double
        get() = (100.0 - targetWinRatePercent.coerceIn(15.0, 80.0)).coerceIn(20.0, 85.0)

    val totalCycleSeconds: Int
        get() = (roundDurationSeconds.coerceIn(10, 60) +
            spinDurationSeconds.coerceIn(4, 12) +
            resultDurationSeconds.coerceIn(3, 10))

    val totalCycleMillis: Long
        get() = totalCycleSeconds * 1000L

    val bettingDurationMillis: Long
        get() = roundDurationSeconds.coerceIn(10, 60) * 1000L

    val spinDurationMillis: Long
        get() = spinDurationSeconds.coerceIn(4, 12) * 1000L

    companion object {
        fun defaultFruitSlots(): List<FruitSlotConfig> = listOf(
            FruitSlotConfig(
                id = "bell",
                name = "Golden Bell",
                emoji = "\uD83D\uDD14",
                gridRow = 0,
                gridCol = 0,
                payoutMultiplier = 25.0,
                returnRatePercent = 2500.0,
                usePercentReturn = false,
                winProbabilityWeight = 3.6,
                maxBetPerRound = 500_000L,
                enabled = true
            ),
            FruitSlotConfig(
                id = "banana",
                name = "Banana",
                emoji = "\uD83C\uDF4C",
                gridRow = 0,
                gridCol = 1,
                payoutMultiplier = 4.0,
                returnRatePercent = 400.0,
                usePercentReturn = false,
                winProbabilityWeight = 18.0,
                maxBetPerRound = 2_000_000L,
                enabled = true
            ),
            FruitSlotConfig(
                id = "apple",
                name = "Apple",
                emoji = "\uD83C\uDF4E",
                gridRow = 0,
                gridCol = 2,
                payoutMultiplier = 4.0,
                returnRatePercent = 400.0,
                usePercentReturn = false,
                winProbabilityWeight = 18.0,
                maxBetPerRound = 2_000_000L,
                enabled = true
            ),
            FruitSlotConfig(
                id = "peach",
                name = "Peach",
                emoji = "\uD83C\uDF51",
                gridRow = 0,
                gridCol = 3,
                payoutMultiplier = 4.0,
                returnRatePercent = 400.0,
                usePercentReturn = false,
                winProbabilityWeight = 18.0,
                maxBetPerRound = 2_000_000L,
                enabled = true
            ),
            FruitSlotConfig(
                id = "clown",
                name = "Royal Wild",
                emoji = "\uD83E\uDD21",
                gridRow = 1,
                gridCol = 0,
                payoutMultiplier = 50.0,
                returnRatePercent = 5000.0,
                usePercentReturn = false,
                winProbabilityWeight = 1.6,
                maxBetPerRound = 250_000L,
                enabled = true
            ),
            FruitSlotConfig(
                id = "watermelon",
                name = "Watermelon",
                emoji = "\uD83C\uDF49",
                gridRow = 1,
                gridCol = 1,
                payoutMultiplier = 4.0,
                returnRatePercent = 400.0,
                usePercentReturn = false,
                winProbabilityWeight = 18.0,
                maxBetPerRound = 2_000_000L,
                enabled = true
            ),
            FruitSlotConfig(
                id = "orange",
                name = "Orange",
                emoji = "\uD83C\uDF4A",
                gridRow = 1,
                gridCol = 2,
                payoutMultiplier = 15.0,
                returnRatePercent = 1500.0,
                usePercentReturn = false,
                winProbabilityWeight = 5.6,
                maxBetPerRound = 750_000L,
                enabled = true
            ),
            FruitSlotConfig(
                id = "grapes",
                name = "Grapes",
                emoji = "\uD83C\uDF47",
                gridRow = 1,
                gridCol = 3,
                payoutMultiplier = 8.0,
                returnRatePercent = 800.0,
                usePercentReturn = false,
                winProbabilityWeight = 10.2,
                maxBetPerRound = 1_000_000L,
                enabled = true
            )
        )
    }
}

enum class TrackStopKind {
    FRUIT,
    BIG_LUCK,
    SUPER_LUCK
}

data class FruitRollerTrackStop(
    val index: Int,
    val kind: TrackStopKind,
    val fruitId: String = ""
)

enum class FruitRoundPhase {
    BETTING,
    SPINNING,
    AWARDING
}

enum class SpecialLuckMode(val label: String, val winnerCount: Int) {
    NONE("Standard", 1),
    BIG_LUCK("BIG LUCK", 2),
    SUPER_LUCK("SUPER LUCK", 3)
}

/**
 * Synchronized round timing window computed from calibrated server UTC time so
 * all devices observe the exact same roundId, phase, and countdown.
 */
data class SynchronizedRoundWindow(
    val roundNumber: Long,
    val roundId: String,
    val phase: FruitRoundPhase,
    val roundStartAtMillis: Long,
    val betCloseAtMillis: Long,
    val spinEndAtMillis: Long,
    val roundEndAtMillis: Long,
    val bettingSecondsRemaining: Int,
    val phaseElapsedMillis: Long,
    val phaseDurationMillis: Long
)

/**
 * Transparent payout breakdown shown to players BEFORE placing any bet.
 */
data class FruitPayoutBreakdown(
    val fruitId: String,
    val fruitName: String,
    val betAmount: Long,
    val winProbabilityPercent: Double,
    val effectiveMultiplier: Double,
    val totalReturnCoins: Long,
    val netProfitCoins: Long,
    val returnModeLabel: String
)

/**
 * Immutable authoritative round result document stored at `fruitRollerRounds/{roundId}`.
 * Created once at betting close; never overwritten or altered.
 */
data class FruitRollerRound(
    val roundId: String = "",
    val roundNumber: Long = 0L,
    val configVersion: Long = 1L,
    val specialMode: String = SpecialLuckMode.NONE.name,
    val primaryStopIndex: Int = 1,
    val winningStopIndices: List<Int> = emptyList(),
    val winningFruitIds: List<String> = emptyList(),
    val winningMultipliers: Map<String, Double> = emptyMap(),
    val totalTableBetCoins: Long = 0L,
    val activePlayersCount: Int = 0,
    val auditHash: String = "",
    val stagingTestMode: Boolean = false,
    val startedAtMillis: Long = 0L,
    val closedAtMillis: Long = 0L,
    val resolvedAt: Timestamp? = null
) {
    val parsedSpecialMode: SpecialLuckMode
        get() = runCatching { SpecialLuckMode.valueOf(specialMode) }.getOrDefault(SpecialLuckMode.NONE)
}

/**
 * Immutable user bet record stored at `fruitRollerBets/{betId}`.
 */
data class FruitRollerBet(
    val betId: String = "",
    val roundId: String = "",
    val roundNumber: Long = 0L,
    val uid: String = "",
    val lalaId: String = "",
    val displayName: String = "",
    val avatarUri: String = "",
    val fruitId: String = "",
    val fruitName: String = "",
    val amount: Long = 0L,
    val effectiveMultiplier: Double = 4.0,
    val stagingTestMode: Boolean = false,
    val createdAtMillis: Long = 0L,
    val createdAt: Timestamp? = null
)

/**
 * Idempotent settlement receipt stored at `fruitRollerPayouts/payout_{roundId}_{uid}`.
 * Guarantees every user is credited AT MOST ONCE per winning round.
 */
data class FruitRollerPayout(
    val payoutId: String = "",
    val roundId: String = "",
    val roundNumber: Long = 0L,
    val uid: String = "",
    val lalaId: String = "",
    val displayName: String = "",
    val totalBetCoins: Long = 0L,
    val payoutCoins: Long = 0L,
    val netProfitCoins: Long = 0L,
    val winningFruitIds: List<String> = emptyList(),
    val stagingTestMode: Boolean = false,
    val createdAtMillis: Long = 0L,
    val createdAt: Timestamp? = null
)

/**
 * Active presence document stored at `fruitRollerPlayers/{uid}` for real-time player count & TOP5 bar.
 */
data class FruitRollerActivePlayer(
    val uid: String = "",
    val lalaId: String = "",
    val displayName: String = "",
    val avatarUri: String = "",
    val lastRoundId: String = "",
    val sessionBetCoins: Long = 0L,
    val sessionWonCoins: Long = 0L,
    val testCoinsBalance: Long = 50_000L,
    val lastActiveAtMillis: Long = 0L,
    val updatedAt: Timestamp? = null
)

/**
 * Persistent leaderboard entry stored at `fruitRollerLeaderboard/{uid}`.
 */
data class FruitRollerRankEntry(
    val uid: String = "",
    val lalaId: String = "",
    val displayName: String = "",
    val avatarUri: String = "",
    val totalWonCoins: Long = 0L,
    val totalBetCoins: Long = 0L,
    val roundsPlayed: Long = 0L,
    val roundsWon: Long = 0L,
    val biggestWinCoins: Long = 0L,
    val updatedAtMillis: Long = 0L
)

/**
 * Append-only admin configuration audit entry stored at `fruitRollerAuditLogs/{logId}`.
 */
data class FruitRollerAuditLog(
    val logId: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val summary: String = "",
    val configVersion: Long = 1L,
    val createdAtMillis: Long = 0L,
    val createdAt: Timestamp? = null
)

data class BetValidationResult(
    val allowed: Boolean,
    val errorCode: String = "",
    val errorMessage: String = "",
    val insufficientBalance: Boolean = false
)

data class RoundSettlementSummary(
    val roundId: String,
    val totalBetCoins: Long,
    val totalPayoutCoins: Long,
    val netProfitCoins: Long,
    val winningFruitIds: List<String>,
    val perFruitPayouts: Map<String, Long>,
    val betTier: FruitBetTier = FruitBetTier.SMALL,
    val walletBalanceAfter: Long? = null
)

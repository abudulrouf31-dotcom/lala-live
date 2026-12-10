package com.example.data.game

import java.nio.ByteBuffer
import java.security.MessageDigest
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Pure-JVM deterministic engine for FRUIT ROLLER.
 * Handles:
 * 1. Exact 24-stop oval turntable topology (BIG LUCK at 0, SUPER LUCK at 12, 22 fruit stops).
 * 2. Synchronized server-time round window & countdown calculation across all devices.
 * 3. Cryptographically hashed (SHA-256) auditable outcome selection with ZERO rigging hooks.
 * 4. Transparent payout math strictly distinguishing Win Probability %, Payout Multiplier,
 *    Net Profit, and Total Returned Coins.
 * 5. Atomic bet validation (deadlines, min/max, balance, area limits, daily limits, maintenance).
 */
object FruitRollerEngine {

    private const val ENGINE_SALT = "LALA_FRUIT_ROLLER_PROVABLY_FAIR_V1"

    /**
     * Exact 24-stop perimeter layout clockwise starting at Top Center (index 0 = BIG LUCK)
     * and Bottom Center (index 12 = SUPER LUCK), matching the oval turntable design.
     */
    val TRACK_STOPS: List<FruitRollerTrackStop> = listOf(
        FruitRollerTrackStop(0, TrackStopKind.BIG_LUCK, ""),
        FruitRollerTrackStop(1, TrackStopKind.FRUIT, "bell"),
        FruitRollerTrackStop(2, TrackStopKind.FRUIT, "banana"),
        FruitRollerTrackStop(3, TrackStopKind.FRUIT, "apple"),
        FruitRollerTrackStop(4, TrackStopKind.FRUIT, "peach"),
        FruitRollerTrackStop(5, TrackStopKind.FRUIT, "clown"),
        FruitRollerTrackStop(6, TrackStopKind.FRUIT, "watermelon"),
        FruitRollerTrackStop(7, TrackStopKind.FRUIT, "orange"),
        FruitRollerTrackStop(8, TrackStopKind.FRUIT, "grapes"),
        FruitRollerTrackStop(9, TrackStopKind.FRUIT, "bell"),
        FruitRollerTrackStop(10, TrackStopKind.FRUIT, "banana"),
        FruitRollerTrackStop(11, TrackStopKind.FRUIT, "apple"),
        FruitRollerTrackStop(12, TrackStopKind.SUPER_LUCK, ""),
        FruitRollerTrackStop(13, TrackStopKind.FRUIT, "peach"),
        FruitRollerTrackStop(14, TrackStopKind.FRUIT, "clown"),
        FruitRollerTrackStop(15, TrackStopKind.FRUIT, "watermelon"),
        FruitRollerTrackStop(16, TrackStopKind.FRUIT, "orange"),
        FruitRollerTrackStop(17, TrackStopKind.FRUIT, "grapes"),
        FruitRollerTrackStop(18, TrackStopKind.FRUIT, "bell"),
        FruitRollerTrackStop(19, TrackStopKind.FRUIT, "banana"),
        FruitRollerTrackStop(20, TrackStopKind.FRUIT, "apple"),
        FruitRollerTrackStop(21, TrackStopKind.FRUIT, "peach"),
        FruitRollerTrackStop(22, TrackStopKind.FRUIT, "watermelon"),
        FruitRollerTrackStop(23, TrackStopKind.FRUIT, "grapes")
    )

    val TRACK_SIZE: Int = TRACK_STOPS.size

    fun trackIndicesForFruit(fruitId: String): List<Int> =
        TRACK_STOPS.filter { it.kind == TrackStopKind.FRUIT && it.fruitId == fruitId }.map { it.index }

    /**
     * Computes the synchronized round window from calibrated UTC server epoch millis.
     * Every connected player receives the exact same roundNumber, roundId, phase, and countdown.
     */
    fun computeSynchronizedRoundWindow(
        serverNowMillis: Long,
        config: FruitRollerConfig
    ): SynchronizedRoundWindow {
        val cycleMillis = config.totalCycleMillis.coerceAtLeast(18_000L)
        val betDurationMs = config.bettingDurationMillis.coerceIn(10_000L, cycleMillis - 7_000L)
        val spinDurationMs = config.spinDurationMillis.coerceIn(4_000L, cycleMillis - betDurationMs - 3_000L)

        val safeNow = serverNowMillis.coerceAtLeast(0L)
        val roundNumber = safeNow / cycleMillis
        val roundStart = roundNumber * cycleMillis
        val betClose = roundStart + betDurationMs
        val spinEnd = betClose + spinDurationMs
        val roundEnd = roundStart + cycleMillis
        val elapsedInCycle = (safeNow - roundStart).coerceIn(0L, cycleMillis)

        val phase = when {
            safeNow < betClose -> FruitRoundPhase.BETTING
            safeNow < spinEnd -> FruitRoundPhase.SPINNING
            else -> FruitRoundPhase.AWARDING
        }

        val bettingRemainingMs = (betClose - safeNow).coerceAtLeast(0L)
        val bettingSecondsRemaining = if (phase == FruitRoundPhase.BETTING) {
            ((bettingRemainingMs + 999L) / 1000L).toInt().coerceIn(0, config.roundDurationSeconds)
        } else {
            0
        }

        val (phaseElapsed, phaseDuration) = when (phase) {
            FruitRoundPhase.BETTING -> elapsedInCycle to betDurationMs
            FruitRoundPhase.SPINNING -> (safeNow - betClose).coerceAtLeast(0L) to spinDurationMs
            FruitRoundPhase.AWARDING -> (safeNow - spinEnd).coerceAtLeast(0L) to (roundEnd - spinEnd).coerceAtLeast(1_000L)
        }

        return SynchronizedRoundWindow(
            roundNumber = roundNumber,
            roundId = "fr_${config.roundDurationSeconds}s_$roundNumber",
            phase = phase,
            roundStartAtMillis = roundStart,
            betCloseAtMillis = betClose,
            spinEndAtMillis = spinEnd,
            roundEndAtMillis = roundEnd,
            bettingSecondsRemaining = bettingSecondsRemaining,
            phaseElapsedMillis = phaseElapsed,
            phaseDurationMillis = phaseDuration
        )
    }

    /**
     * Effective total return multiplier for a fruit slot.
     * - When [FruitSlotConfig.usePercentReturn] is false: uses [FruitSlotConfig.payoutMultiplier] directly (e.g. 4.0 -> 4x total return).
     * - When [FruitSlotConfig.usePercentReturn] is true: uses [FruitSlotConfig.returnRatePercent] / 100.0 (e.g. 104% -> 1.04x total return, i.e., +4% net profit).
     */
    fun effectiveMultiplier(slot: FruitSlotConfig): Double {
        return if (slot.usePercentReturn) {
            (slot.returnRatePercent / 100.0).coerceAtLeast(1.0)
        } else {
            slot.payoutMultiplier.coerceAtLeast(1.0)
        }
    }

    /**
     * Explicitly computes & separates:
     * - Win Probability % (derived from normalized probability weight across enabled slots + luck stops)
     * - Effective Payout Multiplier (e.g., 4x or 1.04x)
     * - Total Returned Coins (bet * effectiveMultiplier)
     * - Net Profit Coins (totalReturned - bet)
     */
    fun calculatePayoutBreakdown(
        betAmount: Long,
        slot: FruitSlotConfig,
        config: FruitRollerConfig
    ): FruitPayoutBreakdown {
        val enabledFruits = config.fruits.filter { it.enabled && it.winProbabilityWeight > 0.0 }
        val totalWeight = enabledFruits.sumOf { it.winProbabilityWeight } +
            config.bigLuckWeight.coerceAtLeast(0.0) +
            config.superLuckWeight.coerceAtLeast(0.0)
        val winProbPct = if (totalWeight > 0.0 && slot.enabled) {
            (slot.winProbabilityWeight.coerceAtLeast(0.0) / totalWeight) * 100.0
        } else {
            0.0
        }
        val mult = effectiveMultiplier(slot)
        val safeBet = betAmount.coerceAtLeast(0L)
        val totalReturn = floor(safeBet.toDouble() * mult).roundToLong().coerceAtLeast(0L)
        val netProfit = (totalReturn - safeBet).coerceAtLeast(0L)
        val modeLabel = if (slot.usePercentReturn) {
            "${formatDecimal(slot.returnRatePercent)}% return (${formatDecimal(slot.returnRatePercent - 100.0)}% net)"
        } else {
            "x${formatDecimal(mult)} total return"
        }
        return FruitPayoutBreakdown(
            fruitId = slot.id,
            fruitName = slot.name,
            betAmount = safeBet,
            winProbabilityPercent = winProbPct,
            effectiveMultiplier = mult,
            totalReturnCoins = totalReturn,
            netProfitCoins = netProfit,
            returnModeLabel = modeLabel
        )
    }

    /**
     * Deterministic, auditable SHA-256 weighted round outcome resolver.
     * - Produces the exact same result for a given (roundId, configVersion) on every device.
     * - Honors BIG LUCK (2 distinct fruit winners, never re-hitting BIG/SUPER LUCK) and
     *   SUPER LUCK (3 distinct fruit winners, never re-hitting BIG/SUPER LUCK).
     * - Contains ZERO hidden rigging or user-targeted manipulation hooks.
     */
    fun resolveAuditableRoundOutcome(
        roundId: String,
        roundNumber: Long,
        config: FruitRollerConfig,
        startedAtMillis: Long = 0L,
        closedAtMillis: Long = 0L
    ): FruitRollerRound {
        val enabledFruits = config.fruits.filter { it.enabled && it.winProbabilityWeight > 0.0 }
            .ifEmpty { FruitRollerConfig.defaultFruitSlots() }

        val seedInput = "$ENGINE_SALT|$roundId|v${config.configVersion}"
        val digestBytes = sha256(seedInput)
        val auditHash = digestBytes.joinToString("") { "%02x".format(it) }

        val u0 = bytesToUnitDouble(digestBytes, 0)
        val fruitWeightSum = enabledFruits.sumOf { it.winProbabilityWeight }
        val bigW = config.bigLuckWeight.coerceAtLeast(0.0)
        val superW = config.superLuckWeight.coerceAtLeast(0.0)
        val totalWeight = (fruitWeightSum + bigW + superW).coerceAtLeast(0.0001)

        var cursor = u0 * totalWeight
        var chosenMode = SpecialLuckMode.NONE
        var primaryFruit: FruitSlotConfig? = null

        for (slot in enabledFruits) {
            cursor -= slot.winProbabilityWeight
            if (cursor <= 0.0) {
                primaryFruit = slot
                break
            }
        }
        if (primaryFruit == null) {
            cursor -= bigW
            if (cursor <= 0.0 && bigW > 0.0) {
                chosenMode = SpecialLuckMode.BIG_LUCK
            } else if (superW > 0.0) {
                chosenMode = SpecialLuckMode.SUPER_LUCK
            } else {
                primaryFruit = enabledFruits.last()
            }
        }

        val winningFruits: List<FruitSlotConfig>
        val primaryStopIndex: Int
        val winningStopIndices: List<Int>

        when (chosenMode) {
            SpecialLuckMode.NONE -> {
                val winner = primaryFruit ?: enabledFruits.first()
                winningFruits = listOf(winner)
                val stopIdx = pickTrackStopForFruit(winner.id, digestBytes, offset = 8)
                primaryStopIndex = stopIdx
                winningStopIndices = listOf(stopIdx)
            }
            SpecialLuckMode.BIG_LUCK -> {
                primaryStopIndex = 0
                winningFruits = drawDistinctFruits(enabledFruits, count = 2, seedInput = "$seedInput|BIG_LUCK")
                winningStopIndices = winningFruits.mapIndexed { idx, slot ->
                    val subHash = sha256("$seedInput|BIG_STOP_$idx")
                    pickTrackStopForFruit(slot.id, subHash, offset = 0)
                }
            }
            SpecialLuckMode.SUPER_LUCK -> {
                primaryStopIndex = 12
                winningFruits = drawDistinctFruits(enabledFruits, count = 3, seedInput = "$seedInput|SUPER_LUCK")
                winningStopIndices = winningFruits.mapIndexed { idx, slot ->
                    val subHash = sha256("$seedInput|SUPER_STOP_$idx")
                    pickTrackStopForFruit(slot.id, subHash, offset = 0)
                }
            }
        }

        val multMap = winningFruits.associate { it.id to effectiveMultiplier(it) }

        return FruitRollerRound(
            roundId = roundId,
            roundNumber = roundNumber,
            configVersion = config.configVersion,
            specialMode = chosenMode.name,
            primaryStopIndex = primaryStopIndex,
            winningStopIndices = winningStopIndices,
            winningFruitIds = winningFruits.map { it.id },
            winningMultipliers = multMap,
            auditHash = auditHash,
            stagingTestMode = config.stagingTestMode,
            startedAtMillis = startedAtMillis,
            closedAtMillis = closedAtMillis
        )
    }

    /**
     * Validates a candidate bet strictly BEFORE touching the user's wallet.
     */
    fun validateBet(
        config: FruitRollerConfig,
        window: SynchronizedRoundWindow,
        serverNowMillis: Long,
        fruitId: String,
        amount: Long,
        availableBalance: Long,
        existingUserBetOnFruitThisRound: Long,
        existingUserDailyBetTotal: Long,
        existingBetIds: Set<String> = emptySet(),
        candidateBetId: String = ""
    ): BetValidationResult {
        if (!config.enabled) {
            return BetValidationResult(false, "GAME_DISABLED", "Fruit Roller is currently disabled by Admin.")
        }
        if (config.maintenanceMode) {
            return BetValidationResult(false, "MAINTENANCE", config.maintenanceMessage.ifBlank { "Game under maintenance." })
        }
        if (!config.bettingEnabled) {
            return BetValidationResult(false, "BETTING_PAUSED", "Betting is currently paused by Admin.")
        }
        if (window.phase != FruitRoundPhase.BETTING || serverNowMillis >= window.betCloseAtMillis) {
            return BetValidationResult(false, "BETTING_CLOSED", "Betting time ended for this round. Wait for the next round!")
        }
        if (candidateBetId.isNotBlank() && candidateBetId in existingBetIds) {
            return BetValidationResult(false, "DUPLICATE_BET", "Duplicate bet transaction rejected.")
        }
        val slot = config.fruits.firstOrNull { it.id == fruitId && it.enabled }
            ?: return BetValidationResult(false, "INVALID_FRUIT", "Selected fruit betting area is unavailable.")
        if (amount <= 0L) {
            return BetValidationResult(false, "INVALID_AMOUNT", "Bet amount must be positive.")
        }
        if (amount < config.minBet) {
            return BetValidationResult(false, "BELOW_MIN_BET", "Minimum bet is ${formatCompactCoins(config.minBet)} coins.")
        }
        if (amount > config.maxBet) {
            return BetValidationResult(false, "ABOVE_MAX_BET", "Maximum single bet is ${formatCompactCoins(config.maxBet)} coins.")
        }
        if (existingUserBetOnFruitThisRound + amount > slot.maxBetPerRound) {
            return BetValidationResult(
                false,
                "AREA_LIMIT_REACHED",
                "${slot.name} area limit (${formatCompactCoins(slot.maxBetPerRound)}) reached for this round."
            )
        }
        if (config.dailyUserBetLimit > 0L && existingUserDailyBetTotal + amount > config.dailyUserBetLimit) {
            return BetValidationResult(
                false,
                "DAILY_LIMIT_REACHED",
                "Daily betting limit (${formatCompactCoins(config.dailyUserBetLimit)}) reached."
            )
        }
        if (availableBalance < amount) {
            return BetValidationResult(
                allowed = false,
                errorCode = "INSUFFICIENT_COINS",
                errorMessage = "Insufficient coin balance. Tap Buy Coins to recharge.",
                insufficientBalance = true
            )
        }
        return BetValidationResult(allowed = true)
    }

    /**
     * Classifies a player's round wager into Small / Mid / High bet tiers using Admin thresholds.
     */
    fun resolveBetTier(totalRoundBet: Long, config: FruitRollerConfig): FruitBetTier {
        val smallMax = config.smallBetThreshold.coerceAtLeast(100L)
        val midMax = config.midBetThreshold.coerceAtLeast(smallMax + 100L)
        return when {
            totalRoundBet <= smallMax -> FruitBetTier.SMALL
            totalRoundBet <= midMax -> FruitBetTier.MID
            else -> FruitBetTier.HIGH
        }
    }

    /**
     * Returns the transparent maximum payout cap for a given bet tier when risk control is enabled.
     */
    fun payoutCapForTier(tier: FruitBetTier, config: FruitRollerConfig): Long {
        val globalCap = config.maxPayoutPerRound.coerceAtLeast(1_000L)
        if (!config.highBetRiskControlEnabled) return globalCap
        val tierCap = when (tier) {
            FruitBetTier.SMALL -> config.smallBetPayoutCap
            FruitBetTier.MID -> config.midBetPayoutCap
            FruitBetTier.HIGH -> config.highBetPayoutCap
        }
        return if (tierCap > 0L) min(tierCap, globalCap) else globalCap
    }

    /**
     * Transparently recalculates fruit probability weights & special-luck frequencies from an Admin
     * Economy Mode + Target Win Rate % (15%–80%). Every resulting weight is visible in Rules and
     * hashed deterministically per roundId via SHA-256 with ZERO hidden per-user rigging.
     */
    fun applyEconomyProfile(
        config: FruitRollerConfig,
        mode: FruitEconomyMode,
        targetWinRatePercent: Double = config.targetWinRatePercent
    ): FruitRollerConfig {
        val clampedWinRate = targetWinRatePercent.coerceIn(15.0, 80.0)
        // Scale factor around 45% baseline: higher win rate lifts x4/x8 & BIG/SUPER LUCK frequency;
        // lower win rate (stronger house loss margin) shifts distribution & trims multi-winner luck.
        val winFactor = (clampedWinRate / 45.0).coerceIn(0.45, 1.75)

        val (lowMultBoost, midMultBoost, highMultBoost, bigLuckBase, superLuckBase, smallCap, midCap, highCap) =
            when (mode) {
                FruitEconomyMode.BALANCED -> EconomyPresetNumbers(
                    lowBoost = 1.0 * winFactor,
                    midBoost = 1.0,
                    highBoost = 1.0 / winFactor.coerceAtLeast(0.75),
                    bigLuck = (4.5 * winFactor).coerceIn(1.0, 12.0),
                    superLuck = (2.5 * winFactor).coerceIn(0.5, 7.0),
                    smallCap = 100_000L,
                    midCap = 1_500_000L,
                    highCap = 15_000_000L
                )
                FruitEconomyMode.MID_TIER_FOCUS -> EconomyPresetNumbers(
                    lowBoost = 1.08 * winFactor,
                    midBoost = 1.38 * winFactor.coerceIn(0.85, 1.35),
                    highBoost = 0.68,
                    bigLuck = (5.2 * winFactor).coerceIn(1.5, 13.0),
                    superLuck = (2.8 * winFactor).coerceIn(0.8, 7.5),
                    smallCap = 80_000L,
                    midCap = 2_500_000L,
                    highCap = 8_000_000L
                )
                FruitEconomyMode.HIGH_HOUSE_RESERVE -> EconomyPresetNumbers(
                    lowBoost = 0.85 * winFactor,
                    midBoost = 0.90,
                    highBoost = 0.55,
                    bigLuck = (2.0 * winFactor).coerceIn(0.5, 6.0),
                    superLuck = (1.0 * winFactor).coerceIn(0.2, 3.5),
                    smallCap = 50_000L,
                    midCap = 1_000_000L,
                    highCap = 5_000_000L
                )
                FruitEconomyMode.PROMO_BOOST -> EconomyPresetNumbers(
                    lowBoost = 1.20 * winFactor,
                    midBoost = 1.25 * winFactor,
                    highBoost = 1.15,
                    bigLuck = (7.5 * winFactor).coerceIn(2.0, 16.0),
                    superLuck = (4.5 * winFactor).coerceIn(1.0, 10.0),
                    smallCap = 200_000L,
                    midCap = 3_000_000L,
                    highCap = 25_000_000L
                )
            }

        val defaultsById = FruitRollerConfig.defaultFruitSlots().associateBy { it.id }
        val updatedFruits = config.fruits.map { slot ->
            val baseWeight = defaultsById[slot.id]?.winProbabilityWeight ?: slot.winProbabilityWeight
            val mult = effectiveMultiplier(slot)
            val adjusted = when {
                mult <= 5.0 -> baseWeight * lowMultBoost
                mult <= 16.0 -> baseWeight * midMultBoost
                else -> baseWeight * highMultBoost
            }
            val rounded = ((adjusted.coerceIn(0.4, 40.0)) * 10.0).roundToLong() / 10.0
            slot.copy(winProbabilityWeight = rounded)
        }

        return config.copy(
            economyMode = mode.name,
            targetWinRatePercent = (clampedWinRate * 10.0).roundToLong() / 10.0,
            bigLuckWeight = ((bigLuckBase * 10.0).roundToLong() / 10.0),
            superLuckWeight = ((superLuckBase * 10.0).roundToLong() / 10.0),
            smallBetPayoutCap = smallCap,
            midBetPayoutCap = midCap,
            highBetPayoutCap = highCap,
            fruits = updatedFruits
        )
    }

    private data class EconomyPresetNumbers(
        val lowBoost: Double,
        val midBoost: Double,
        val highBoost: Double,
        val bigLuck: Double,
        val superLuck: Double,
        val smallCap: Long,
        val midCap: Long,
        val highCap: Long
    )

    /**
     * Evaluates all accepted bets of a user for a completed round.
     * - Winning bets return floor(betAmount * multiplier), capped by tier/round payout limits.
     * - Losing bets return 0 coins (already deducted atomically from real wallet at bet placement).
     */
    fun evaluateUserRoundBets(
        round: FruitRollerRound,
        userBets: List<FruitRollerBet>,
        config: FruitRollerConfig
    ): RoundSettlementSummary {
        val roundBets = userBets.filter { it.roundId == round.roundId && it.amount > 0L }
        val totalBet = roundBets.sumOf { it.amount }
        val betTier = resolveBetTier(totalBet, config)
        val winningSet = round.winningFruitIds.toSet()

        val perFruitPayout = linkedMapOf<String, Long>()
        var rawTotalPayout = 0L

        for (bet in roundBets) {
            if (bet.fruitId in winningSet) {
                val mult = round.winningMultipliers[bet.fruitId]
                    ?: config.fruits.firstOrNull { it.id == bet.fruitId }?.let { effectiveMultiplier(it) }
                    ?: bet.effectiveMultiplier.coerceAtLeast(1.0)
                val reward = floor(bet.amount.toDouble() * mult).roundToLong().coerceAtLeast(0L)
                rawTotalPayout += reward
                perFruitPayout[bet.fruitId] = (perFruitPayout[bet.fruitId] ?: 0L) + reward
            }
        }

        val effectiveCap = payoutCapForTier(betTier, config)
        val cappedPayout = if (effectiveCap > 0L) {
            min(rawTotalPayout, effectiveCap)
        } else {
            rawTotalPayout
        }

        return RoundSettlementSummary(
            roundId = round.roundId,
            totalBetCoins = totalBet,
            totalPayoutCoins = cappedPayout,
            netProfitCoins = cappedPayout - totalBet,
            winningFruitIds = round.winningFruitIds,
            perFruitPayouts = perFruitPayout,
            betTier = betTier
        )
    }

    /**
     * Validates whether a Repeat Bet request can be placed using the user's previous round bets.
     */
    fun validateRepeatBetBundle(
        previousRoundBetsByFruit: Map<String, Long>,
        config: FruitRollerConfig,
        window: SynchronizedRoundWindow,
        serverNowMillis: Long,
        availableBalance: Long,
        currentRoundUserBetsByFruit: Map<String, Long>,
        existingUserDailyBetTotal: Long
    ): BetValidationResult {
        if (previousRoundBetsByFruit.isEmpty()) {
            return BetValidationResult(false, "NO_PREVIOUS_BET", "Place a bet first before using Repeat.")
        }
        val totalNeeded = previousRoundBetsByFruit.values.sum()
        if (totalNeeded <= 0L) {
            return BetValidationResult(false, "NO_PREVIOUS_BET", "No previous round bets found.")
        }
        if (availableBalance < totalNeeded) {
            return BetValidationResult(
                allowed = false,
                errorCode = "INSUFFICIENT_COINS",
                errorMessage = "Need ${formatCompactCoins(totalNeeded)} coins to repeat previous bet.",
                insufficientBalance = true
            )
        }
        var runningBalance = availableBalance
        var runningDaily = existingUserDailyBetTotal
        for ((fruitId, amount) in previousRoundBetsByFruit) {
            val check = validateBet(
                config = config,
                window = window,
                serverNowMillis = serverNowMillis,
                fruitId = fruitId,
                amount = amount,
                availableBalance = runningBalance,
                existingUserBetOnFruitThisRound = currentRoundUserBetsByFruit[fruitId] ?: 0L,
                existingUserDailyBetTotal = runningDaily
            )
            if (!check.allowed) return check
            runningBalance -= amount
            runningDaily += amount
        }
        return BetValidationResult(allowed = true)
    }

    /**
     * Computes live Top 5 players for the header strip from active table players + leaderboard.
     */
    fun computeTopPlayers(
        activePlayers: List<FruitRollerActivePlayer>,
        nowMillis: Long,
        activeWindowMillis: Long = 120_000L,
        limit: Int = 5
    ): List<FruitRollerActivePlayer> {
        return activePlayers
            .filter { (nowMillis - it.lastActiveAtMillis) <= activeWindowMillis || it.sessionWonCoins > 0L || it.sessionBetCoins > 0L }
            .sortedWith(
                compareByDescending<FruitRollerActivePlayer> { it.sessionWonCoins }
                    .thenByDescending { it.sessionBetCoins }
                    .thenByDescending { it.lastActiveAtMillis }
            )
            .take(limit)
    }

    fun countActivePlayers(
        activePlayers: List<FruitRollerActivePlayer>,
        nowMillis: Long,
        activeWindowMillis: Long = 120_000L
    ): Int {
        return activePlayers.count { (nowMillis - it.lastActiveAtMillis) <= activeWindowMillis }
    }

    /**
     * Computes ranked winners list (Top 3 podium + full rankings) sorted by totalWonCoins descending.
     */
    fun sortLeaderboard(entries: List<FruitRollerRankEntry>): List<FruitRollerRankEntry> {
        return entries
            .filter { it.totalWonCoins > 0L || it.roundsPlayed > 0L }
            .sortedWith(
                compareByDescending<FruitRollerRankEntry> { it.totalWonCoins }
                    .thenByDescending { it.roundsWon }
                    .thenByDescending { it.biggestWinCoins }
            )
    }

    private fun drawDistinctFruits(
        enabledFruits: List<FruitSlotConfig>,
        count: Int,
        seedInput: String
    ): List<FruitSlotConfig> {
        val pool = enabledFruits.toMutableList()
        val picked = mutableListOf<FruitSlotConfig>()
        val targetCount = min(count, pool.size)
        for (i in 0 until targetCount) {
            val hash = sha256("$seedInput|PICK_$i")
            val u = bytesToUnitDouble(hash, 0)
            val sumW = pool.sumOf { it.winProbabilityWeight.coerceAtLeast(0.001) }
            var c = u * sumW
            var chosenIdx = pool.lastIndex
            for (idx in pool.indices) {
                c -= pool[idx].winProbabilityWeight.coerceAtLeast(0.001)
                if (c <= 0.0) {
                    chosenIdx = idx
                    break
                }
            }
            picked += pool.removeAt(chosenIdx)
        }
        return picked
    }

    private fun pickTrackStopForFruit(fruitId: String, hashBytes: ByteArray, offset: Int): Int {
        val candidates = trackIndicesForFruit(fruitId)
        if (candidates.isEmpty()) return 1
        val raw = ByteBuffer.wrap(hashBytes, offset.coerceIn(0, hashBytes.size - 4), 4).int
        val positive = raw and 0x7FFFFFFF
        return candidates[positive % candidates.size]
    }

    private fun sha256(input: String): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(input.toByteArray(Charsets.UTF_8))
    }

    private fun bytesToUnitDouble(bytes: ByteArray, offset: Int): Double {
        val safeOff = offset.coerceIn(0, max(0, bytes.size - 8))
        val rawLong = ByteBuffer.wrap(bytes, safeOff, 8).long
        val positive53 = (rawLong ushr 11) // 53 bits of precision in [0, 2^53)
        return positive53.toDouble() / 9007199254740992.0 // 2^53
    }

    fun formatCompactCoins(amount: Long): String {
        val abs = kotlin.math.abs(amount)
        val sign = if (amount < 0) "-" else ""
        return when {
            abs >= 1_000_000_000L -> "${sign}${"%.1f".format(abs / 1_000_000_000.0).removeSuffix(".0")}B"
            abs >= 1_000_000L -> "${sign}${"%.1f".format(abs / 1_000_000.0).removeSuffix(".0")}M"
            abs >= 1_000L -> "${sign}${"%.1f".format(abs / 1_000.0).removeSuffix(".0")}K"
            else -> "$sign$abs"
        }
    }

    fun formatDecimal(value: Double): String {
        val rounded = (value * 100.0).roundToLong() / 100.0
        return if (rounded == rounded.toLong().toDouble()) {
            rounded.toLong().toString()
        } else {
            "%.2f".format(rounded).trimEnd('0').trimEnd('.')
        }
    }
}

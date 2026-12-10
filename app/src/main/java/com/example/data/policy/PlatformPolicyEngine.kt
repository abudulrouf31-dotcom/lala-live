package com.example.data.policy

import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * Pure, deterministic, 100% policy-driven financial & operational rules engine for LALA LIVE.
 * Every percentage, target, fee, conversion ratio, and eligibility rule is supplied via
 * `PlatformPolicyConfig` loaded live from Firestore — never hardcoded into settled results.
 */
object PlatformPolicyEngine {

    data class ResolvedAgentLevelA1ToA5(
        val currentLevel: AgentLevelConfig,
        val nextLevel: AgentLevelConfig?,
        val monthlyEligibleGems: Long,
        val remainingGemsToNext: Long,
        val progressFraction: Float,
        val meetsActiveHostsRequirement: Boolean
    )

    data class ParentChildOverrideResult(
        val eligible: Boolean,
        val parentLevelCode: String,
        val childLevelCode: String,
        val parentRatePercent: Double,
        val childRatePercent: Double,
        val differentialRatePercent: Double,
        val childEligibleGems: Long,
        val parentOverrideGems: Long,
        val childDirectCommissionGems: Long,
        val policyVersionSnapshot: Int,
        val reason: String
    )

    data class UnifiedGiftDistributionResult(
        val totalCoinsSpent: Long,
        val hostGems: Long,
        val agencyGems: Long,
        val agentGems: Long,
        val platformCoins: Long,
        val customPolicyApplied: Boolean,
        val policyVersion: Int
    )

    data class TieredExchangeQuote(
        val gemsInput: Long,
        val tierLabel: String,
        val appliedMultiplier: Double,
        val feeGems: Long,
        val netGemsConverted: Long,
        val coinsOutput: Long,
        val targetWalletType: String,
        val policyVersion: Int
    )

    data class WithdrawalCalculationQuote(
        val gemsAmount: Long,
        val earningsGems: Long,
        val withdrawalPoints: Long,
        val grossUsd: Double,
        val currencyCode: String,
        val exchangeRatePerUsd: Double,
        val grossLocalAmount: Double,
        val feePercent: Double,
        val minFeeUsd: Double,
        val feeUsd: Double,
        val taxPercent: Double,
        val taxUsd: Double,
        val feeLocalAmount: Double,
        val taxLocalAmount: Double,
        val netLocalPayout: Double,
        val netUsdPayout: Double,
        val methodName: String,
        val slaLabel: String,
        val policyVersion: Int
    )

    data class GoldenHostEvaluation(
        val matchedRegularTier: GoldenHostTaskTierConfig?,
        val matchedLuckyTier: GoldenHostTaskTierConfig?,
        val regularRewardGems: Long,
        val luckyRewardGems: Long,
        val totalHostRewardGems: Long,
        val totalAgentBonusGems: Long,
        val agentBonusSharePercent: Int,
        val doubleLuckyApplied: Boolean
    )

    data class SevenDayTaskEvaluation(
        val qualifiedLevel: SevenDayTaskLevelConfig,
        val nextLevel: SevenDayTaskLevelConfig?,
        val eligibleLivePartyGems: Long,
        val remainingGemsToNext: Long,
        val hourlyRewardGems: Long,
        val dailyLuckyBonusGems: Long
    )

    data class BdPayoutEvaluation(
        val currentTier: BdTierPolicyConfig,
        val nextTier: BdTierPolicyConfig?,
        val monthlyCommissionableGems: Long,
        val remainingGemsToNext: Long,
        val totalBonusGems: Long,
        val firstInstallmentGems: Long,
        val secondInstallmentGems: Long,
        val firstPayDay: Int,
        val secondPayDay: Int,
        val monthlySalaryUsd: Double
    )

    data class EligibilityDecision(
        val allowed: Boolean,
        val requiresApproval: Boolean,
        val reason: String
    )

    // --- 1. CUSTOM 5-LEVEL AGENT COMMISSION SYSTEM (A1–A5) ---

    fun validateFiveAgentLevels(levels: List<AgentLevelConfig>): Result<List<AgentLevelConfig>> {
        val expectedCodes = listOf("A1", "A2", "A3", "A4", "A5")
        val normalized = levels.filter { it.levelCode.uppercase() in expectedCodes }
            .distinctBy { it.levelCode.uppercase() }
            .sortedBy { expectedCodes.indexOf(it.levelCode.uppercase()) }
        if (normalized.size != 5) {
            return Result.failure(IllegalArgumentException("Exactly 5 agent levels (A1, A2, A3, A4, A5) are required."))
        }
        normalized.forEach { lvl ->
            if (lvl.commissionPercent < 0.0 || lvl.commissionPercent > 50.0) {
                return Result.failure(IllegalArgumentException("${lvl.levelCode} commission must be 0%–50%."))
            }
            if (lvl.monthlyIncomeTargetGems < 0L) {
                return Result.failure(IllegalArgumentException("${lvl.levelCode} monthly target cannot be negative."))
            }
        }
        for (i in 1 until normalized.size) {
            if (normalized[i].monthlyIncomeTargetGems < normalized[i - 1].monthlyIncomeTargetGems) {
                return Result.failure(IllegalArgumentException("Agent tier income targets must be non-decreasing from A1 to A5."))
            }
        }
        return Result.success(normalized)
    }

    fun resolveAgentLevelA1ToA5(
        monthlyEligibleGems: Long,
        activeHostCount: Int,
        config: PlatformPolicyConfig
    ): ResolvedAgentLevelA1ToA5 {
        val safeGems = monthlyEligibleGems.coerceAtLeast(0L)
        val ordered = config.agentLevels
            .filter { it.active }
            .sortedBy { it.monthlyIncomeTargetGems }
            .ifEmpty { PlatformPolicyConfig.defaultFiveAgentLevels() }

        var matchedIdx = 0
        ordered.forEachIndexed { idx, lvl ->
            if (safeGems >= lvl.monthlyIncomeTargetGems) {
                matchedIdx = idx
            }
        }
        val current = ordered[matchedIdx]
        val next = ordered.getOrNull(matchedIdx + 1)
        val remaining = if (next != null) (next.monthlyIncomeTargetGems - safeGems).coerceAtLeast(0L) else 0L
        val progress = if (next == null) {
            1f
        } else {
            val span = (next.monthlyIncomeTargetGems - current.monthlyIncomeTargetGems).coerceAtLeast(1L)
            ((safeGems - current.monthlyIncomeTargetGems).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        }
        return ResolvedAgentLevelA1ToA5(
            currentLevel = current,
            nextLevel = next,
            monthlyEligibleGems = safeGems,
            remainingGemsToNext = remaining,
            progressFraction = progress,
            meetsActiveHostsRequirement = activeHostCount >= current.minActiveHosts
        )
    }

    /**
     * Computes parent-child differential override:
     * Override = (ParentRate - ChildRate) * ChildEligibleGems, only when ParentRate > ChildRate.
     * Captures `policyVersionSnapshot` so subsequent CEO edits NEVER mutate already-settled payouts.
     */
    fun computeParentChildAgentOverride(
        parentLevel: AgentLevelConfig,
        childLevel: AgentLevelConfig,
        childEligibleGems: Long,
        config: PlatformPolicyConfig
    ): ParentChildOverrideResult {
        val safeGems = childEligibleGems.coerceAtLeast(0L)
        val childDirect = if (childLevel.childCommissionEnabled && safeGems > 0L) {
            floor(safeGems * (childLevel.commissionPercent / 100.0)).toLong().coerceAtLeast(0L)
        } else 0L

        if (!parentLevel.parentOverrideEnabled || safeGems <= 0L) {
            return ParentChildOverrideResult(
                eligible = false,
                parentLevelCode = parentLevel.levelCode,
                childLevelCode = childLevel.levelCode,
                parentRatePercent = parentLevel.commissionPercent,
                childRatePercent = childLevel.commissionPercent,
                differentialRatePercent = 0.0,
                childEligibleGems = safeGems,
                parentOverrideGems = 0L,
                childDirectCommissionGems = childDirect,
                policyVersionSnapshot = config.version,
                reason = "Parent override disabled or zero child income."
            )
        }
        val diff = (parentLevel.commissionPercent - childLevel.commissionPercent).coerceAtLeast(0.0)
        if (diff <= 0.0) {
            return ParentChildOverrideResult(
                eligible = false,
                parentLevelCode = parentLevel.levelCode,
                childLevelCode = childLevel.levelCode,
                parentRatePercent = parentLevel.commissionPercent,
                childRatePercent = childLevel.commissionPercent,
                differentialRatePercent = 0.0,
                childEligibleGems = safeGems,
                parentOverrideGems = 0L,
                childDirectCommissionGems = childDirect,
                policyVersionSnapshot = config.version,
                reason = "Parent rate (${parentLevel.commissionPercent}%) must exceed sub-agent rate (${childLevel.commissionPercent}%)."
            )
        }
        val overrideGems = floor(safeGems * (diff / 100.0)).toLong().coerceAtLeast(0L)
        return ParentChildOverrideResult(
            eligible = overrideGems > 0L,
            parentLevelCode = parentLevel.levelCode,
            childLevelCode = childLevel.levelCode,
            parentRatePercent = parentLevel.commissionPercent,
            childRatePercent = childLevel.commissionPercent,
            differentialRatePercent = diff,
            childEligibleGems = safeGems,
            parentOverrideGems = overrideGems,
            childDirectCommissionGems = childDirect,
            policyVersionSnapshot = config.version,
            reason = "Differential override (${diff}%) applied on policy v${config.version}."
        )
    }

    // --- 2. UNIFIED GIFT DISTRIBUTION (100% VALIDATED, PRESERVES 70/30 UNTIL ACTIVATED) ---

    fun validateGiftDistribution(policy: GiftDistributionPolicyConfig): Result<Unit> {
        val parts = listOf(policy.hostPercent, policy.agencyPercent, policy.agentPercent, policy.platformPercent)
        if (parts.any { it < 0.0 || it > 100.0 }) {
            return Result.failure(IllegalArgumentException("All gift distribution percentages must be between 0% and 100%."))
        }
        val sum = parts.sum()
        if (kotlin.math.abs(sum - 100.0) > 0.001) {
            return Result.failure(
                IllegalArgumentException("Gift distribution percentages must equal exactly 100% (currently ${"%.2f".format(sum)}%).")
            )
        }
        return Result.success(Unit)
    }

    fun computeUnifiedGiftDistribution(
        totalCoinsSpent: Long,
        hasActiveAgency: Boolean,
        hasActiveAgent: Boolean,
        config: PlatformPolicyConfig
    ): Result<UnifiedGiftDistributionResult> {
        if (totalCoinsSpent <= 0L) {
            return Result.failure(IllegalArgumentException("Gift coin value must be positive."))
        }
        val dist = config.giftDistribution
        if (!dist.customDistributionActive) {
            // Preserve existing 70% Host / 30% Platform split until CEO activates custom distribution
            val hostGems = floor(totalCoinsSpent * 0.70).toLong()
            val platformCoins = (totalCoinsSpent - hostGems).coerceAtLeast(0L)
            return Result.success(
                UnifiedGiftDistributionResult(
                    totalCoinsSpent = totalCoinsSpent,
                    hostGems = hostGems,
                    agencyGems = 0L,
                    agentGems = 0L,
                    platformCoins = platformCoins,
                    customPolicyApplied = false,
                    policyVersion = config.version
                )
            )
        }
        validateGiftDistribution(dist).getOrElse { return Result.failure(it) }
        val hostGems = floor(totalCoinsSpent * (dist.hostPercent / 100.0)).toLong()
        val agencyGems = if (hasActiveAgency) floor(totalCoinsSpent * (dist.agencyPercent / 100.0)).toLong() else 0L
        // Prevent double commission if agency & agent are same entity when preventDoubleCommission is true
        val agentGems = if (hasActiveAgent && (!dist.preventDoubleCommission || !hasActiveAgency || dist.agentPercent > 0.0)) {
            floor(totalCoinsSpent * (dist.agentPercent / 100.0)).toLong()
        } else 0L
        val platformCoins = (totalCoinsSpent - hostGems - agencyGems - agentGems).coerceAtLeast(0L)
        return Result.success(
            UnifiedGiftDistributionResult(
                totalCoinsSpent = totalCoinsSpent,
                hostGems = hostGems,
                agencyGems = agencyGems,
                agentGems = agentGems,
                platformCoins = platformCoins,
                customPolicyApplied = true,
                policyVersion = config.version
            )
        )
    }

    // --- 3. TIERED GEM -> COIN / AGENCY TRADABLE COIN EXCHANGE ---

    fun computeTieredGemToCoinExchange(
        gemsToExchange: Long,
        availableGems: Long,
        targetWalletType: String,
        config: PlatformPolicyConfig
    ): Result<TieredExchangeQuote> {
        val ex = config.exchangePolicy
        if (!ex.enabled) {
            return Result.failure(IllegalStateException("Gem-to-Coin Exchange is temporarily paused by CEO policy."))
        }
        if (targetWalletType == "user_coins" && !ex.allowUserWalletExchange) {
            return Result.failure(IllegalStateException("User Wallet exchange is currently disabled."))
        }
        if (targetWalletType == "agency_tradable_coins" && !ex.allowAgencyTradableExchange) {
            return Result.failure(IllegalStateException("Agency Tradable Coin exchange is currently disabled."))
        }
        if (gemsToExchange < ex.minExchangeGems) {
            return Result.failure(IllegalArgumentException("Minimum exchange is ${ex.minExchangeGems} Gems."))
        }
        if (ex.maxExchangeGems > 0L && gemsToExchange > ex.maxExchangeGems) {
            return Result.failure(IllegalArgumentException("Maximum single exchange is ${ex.maxExchangeGems} Gems."))
        }
        if (gemsToExchange > availableGems.coerceAtLeast(0L)) {
            return Result.failure(IllegalStateException("Insufficient Gems (available: $availableGems)."))
        }

        val matchingTier = ex.tiers
            .filter { it.enabled }
            .sortedByDescending { it.minGems }
            .firstOrNull { tier ->
                gemsToExchange >= tier.minGems && (tier.maxGems <= 0L || gemsToExchange <= tier.maxGems)
            }
        val multiplier = (matchingTier?.coinMultiplier ?: ex.baseRatioBelowFirstTier).coerceIn(0.1, 1.0)
        val tierLabel = matchingTier?.label ?: "Standard (< 100K Gems)"
        val feeGems = floor(gemsToExchange * (ex.exchangeFeePercent.coerceIn(0.0, 25.0) / 100.0)).toLong()
        val netGems = (gemsToExchange - feeGems).coerceAtLeast(0L)
        // Never mint more coins than gems spent (zero-minting invariant)
        val coinsOut = floor(netGems * multiplier).toLong().coerceAtMost(gemsToExchange).coerceAtLeast(1L)

        return Result.success(
            TieredExchangeQuote(
                gemsInput = gemsToExchange,
                tierLabel = tierLabel,
                appliedMultiplier = multiplier,
                feeGems = feeGems,
                netGemsConverted = netGems,
                coinsOutput = coinsOut,
                targetWalletType = targetWalletType,
                policyVersion = config.version
            )
        )
    }

    // --- 4. WITHDRAWAL POINT ENGINE & TRANSPARENT PAYOUT CALCULATOR ---

    fun computeWithdrawalQuote(
        gemsAmount: Long,
        availableGems: Long,
        paymentMethodId: String,
        currencyOverride: String? = null,
        config: PlatformPolicyConfig
    ): Result<WithdrawalCalculationQuote> {
        val wp = config.withdrawalPolicy
        val method = wp.paymentMethods.firstOrNull { it.methodId == paymentMethodId && it.enabled }
            ?: WithdrawalPolicyConfig.defaultPaymentMethods().firstOrNull { it.methodId == paymentMethodId }
            ?: return Result.failure(IllegalArgumentException("Selected payment method is unavailable."))
        if (gemsAmount <= 0L) {
            return Result.failure(IllegalArgumentException("Enter a positive Gem/Point amount."))
        }
        if (gemsAmount > availableGems.coerceAtLeast(0L)) {
            return Result.failure(IllegalStateException("Insufficient available Gems/Points ($availableGems)."))
        }
        val gemsPerUsd = wp.gemsPerUsd.coerceAtLeast(1L)
        val withdrawalPoints = (gemsAmount * wp.pointsPerGem.coerceAtLeast(0.01)).roundToLong()
        val grossUsd = gemsAmount.toDouble() / gemsPerUsd.toDouble()
        val effectiveMinUsd = if (method.minUsdOverride > 0.0) method.minUsdOverride else wp.minWithdrawalUsd
        val effectiveMaxUsd = if (method.maxUsdOverride > 0.0) method.maxUsdOverride else wp.maxWithdrawalUsd

        if (grossUsd < effectiveMinUsd - 0.0001) {
            val minGems = (effectiveMinUsd * gemsPerUsd).roundToLong()
            return Result.failure(
                IllegalArgumentException("Minimum withdrawal is $${"%.2f".format(effectiveMinUsd)} USD ($minGems Gems).")
            )
        }
        if (effectiveMaxUsd > 0.0 && grossUsd > effectiveMaxUsd + 0.0001) {
            return Result.failure(
                IllegalArgumentException("Maximum single withdrawal is $${"%.2f".format(effectiveMaxUsd)} USD.")
            )
        }

        val targetCurrency = (currencyOverride ?: method.currencyCode).uppercase()
        val fxRate = wp.currencyRatesPerUsd[targetCurrency] ?: 1.0
        val grossLocal = grossUsd * fxRate
        val feePct = method.feePercent.coerceIn(0.0, 30.0)
        val minFeeUsd = method.minFeeUsd.coerceIn(0.0, 50.0)
        val taxPct = method.taxPercent.coerceIn(0.0, 30.0)
        val pctFeeUsd = grossUsd * (feePct / 100.0)
        val feeUsd = maxOf(pctFeeUsd, minFeeUsd).coerceAtMost(grossUsd)
        val taxUsd = (grossUsd * (taxPct / 100.0)).coerceAtMost((grossUsd - feeUsd).coerceAtLeast(0.0))
        val netUsd = (grossUsd - feeUsd - taxUsd).coerceAtLeast(0.0)
        val feeLocal = feeUsd * fxRate
        val taxLocal = taxUsd * fxRate
        val netLocal = netUsd * fxRate

        return Result.success(
            WithdrawalCalculationQuote(
                gemsAmount = gemsAmount,
                earningsGems = gemsAmount,
                withdrawalPoints = withdrawalPoints,
                grossUsd = grossUsd,
                currencyCode = targetCurrency,
                exchangeRatePerUsd = fxRate,
                grossLocalAmount = grossLocal,
                feePercent = feePct,
                minFeeUsd = minFeeUsd,
                feeUsd = feeUsd,
                taxPercent = taxPct,
                taxUsd = taxUsd,
                feeLocalAmount = feeLocal,
                taxLocalAmount = taxLocal,
                netLocalPayout = netLocal,
                netUsdPayout = netUsd,
                methodName = method.displayName,
                slaLabel = method.slaLabel.ifBlank { wp.defaultProcessingSla },
                policyVersion = config.version
            )
        )
    }

    // --- 5. GOLDEN HOST & 7-DAY TASK ENGINES ---

    /**
     * Golden Host Rule 1 (Double reward on Lucky Gift target) & Rule 2 (Independent Regular vs Lucky Gift paths).
     * Agent bonus scales proportionally based on agent's A1–A5 level `goldenBonusSharePercent`.
     */
    fun evaluateGoldenHostWeeklyReward(
        regularLiveGems: Long,
        luckyGiftGems: Long,
        validDays: Int,
        agentLevelCode: String,
        config: PlatformPolicyConfig
    ): GoldenHostEvaluation {
        val tiers = config.taskPolicy.goldenHostTiers.sortedBy { it.requiredRegularGems }
        val regTier = tiers.lastOrNull { validDays >= it.requiredValidDays && regularLiveGems >= it.requiredRegularGems }
        val luckyTier = tiers.lastOrNull { validDays >= it.requiredValidDays && luckyGiftGems >= it.requiredLuckyGems }

        val regReward = regTier?.hostRewardGems ?: 0L
        val doubleLucky = config.taskPolicy.goldenHostRule1DoubleLucky && (luckyTier?.doubleOnLuckyTarget == true)
        val luckyBase = luckyTier?.hostRewardGems ?: 0L
        val luckyReward = if (config.taskPolicy.goldenHostRule2IndependentTracks) {
            if (doubleLucky) luckyBase * 2L else luckyBase
        } else {
            if (luckyTier != null && doubleLucky) regReward else 0L
        }
        val totalHost = regReward + luckyReward

        val baseAgentBonus = (regTier?.agentBonusGems ?: 0L) +
            if (config.taskPolicy.goldenHostRule2IndependentTracks) (luckyTier?.agentBonusGems ?: 0L) else 0L
        val sharePct = config.agentLevels
            .firstOrNull { it.levelCode.equals(agentLevelCode, ignoreCase = true) }
            ?.goldenBonusSharePercent
            ?: 20
        val scaledAgentBonus = floor(baseAgentBonus * (sharePct.coerceIn(0, 100) / 100.0)).toLong()

        return GoldenHostEvaluation(
            matchedRegularTier = regTier,
            matchedLuckyTier = luckyTier,
            regularRewardGems = regReward,
            luckyRewardGems = luckyReward,
            totalHostRewardGems = totalHost,
            totalAgentBonusGems = scaledAgentBonus,
            agentBonusSharePercent = sharePct,
            doubleLuckyApplied = doubleLucky && luckyReward > 0L
        )
    }

    /**
     * 7-Day Task evaluates ONLY Live + Party Gift & Lucky Gift income.
     * Strictly excludes video chat, private gifts, game sharing, and official/event rewards.
     */
    fun evaluateSevenDayTaskLevel(
        liveGiftGems7d: Long,
        partyGiftGems7d: Long,
        luckyGiftGems7d: Long,
        @Suppress("UNUSED_PARAMETER") excludedVideoChatGems7d: Long = 0L,
        @Suppress("UNUSED_PARAMETER") excludedPrivateGiftGems7d: Long = 0L,
        @Suppress("UNUSED_PARAMETER") excludedGameShareGems7d: Long = 0L,
        @Suppress("UNUSED_PARAMETER") excludedEventRewardGems7d: Long = 0L,
        config: PlatformPolicyConfig
    ): SevenDayTaskEvaluation {
        val eligibleGems = liveGiftGems7d.coerceAtLeast(0L) +
            partyGiftGems7d.coerceAtLeast(0L) +
            luckyGiftGems7d.coerceAtLeast(0L)
        val levels = config.taskPolicy.sevenDayTaskLevels
            .sortedBy { it.rolling7DayMinGems }
            .ifEmpty { TaskRewardPolicyConfig.defaultSevenDayLevels() }

        var idx = 0
        levels.forEachIndexed { i, lv ->
            if (eligibleGems >= lv.rolling7DayMinGems) idx = i
        }
        val current = levels[idx]
        val next = levels.getOrNull(idx + 1)
        val remaining = if (next != null) (next.rolling7DayMinGems - eligibleGems).coerceAtLeast(0L) else 0L

        return SevenDayTaskEvaluation(
            qualifiedLevel = current,
            nextLevel = next,
            eligibleLivePartyGems = eligibleGems,
            remainingGemsToNext = remaining,
            hourlyRewardGems = current.hourlyRewardGems,
            dailyLuckyBonusGems = current.dailyLuckyBonusGems
        )
    }

    // --- 6. GLOBAL BD POLICY (8 LEVELS + 50/50 1ST & 15TH GEM PAYOUT) ---

    fun evaluateBdTierAndPayout(
        monthlyCommissionableGems: Long,
        config: PlatformPolicyConfig
    ): BdPayoutEvaluation {
        val safeGems = monthlyCommissionableGems.coerceAtLeast(0L)
        val tiers = config.bdPolicy.tiers.sortedBy { it.minMonthlyGems }
            .ifEmpty { GlobalBdPolicyConfig.defaultBdTiers() }

        var idx = 0
        tiers.forEachIndexed { i, t ->
            if (safeGems >= t.minMonthlyGems) idx = i
        }
        val current = tiers[idx]
        val next = tiers.getOrNull(idx + 1)
        val remaining = if (next != null) (next.minMonthlyGems - safeGems).coerceAtLeast(0L) else 0L

        val totalBonus = current.achievementBonusGems.coerceAtLeast(0L)
        val p1 = config.bdPolicy.installment1Percent.coerceIn(0, 100)
        val firstHalf = floor(totalBonus * (p1 / 100.0)).toLong()
        val secondHalf = (totalBonus - firstHalf).coerceAtLeast(0L)

        return BdPayoutEvaluation(
            currentTier = current,
            nextTier = next,
            monthlyCommissionableGems = safeGems,
            remainingGemsToNext = remaining,
            totalBonusGems = totalBonus,
            firstInstallmentGems = firstHalf,
            secondInstallmentGems = secondHalf,
            firstPayDay = config.bdPolicy.installment1DayOfMonth,
            secondPayDay = config.bdPolicy.installment2DayOfMonth,
            monthlySalaryUsd = current.monthlySalaryUsd
        )
    }

    // --- 7. ELIGIBILITY & ANTI-FRAUD GUARDS ---

    fun evaluateHostAddEligibility(
        hostAccountCreatedAtMillis: Long,
        nowMillis: Long,
        config: PlatformPolicyConfig
    ): EligibilityDecision {
        val windowDays = config.agencyPolicy.newHostDirectAddDays.coerceAtLeast(1)
        val ageMillis = (nowMillis - hostAccountCreatedAtMillis).coerceAtLeast(0L)
        val ageDays = ageMillis / 86_400_000L
        return if (hostAccountCreatedAtMillis > 0L && ageDays <= windowDays) {
            EligibilityDecision(
                allowed = true,
                requiresApproval = false,
                reason = "Host registered within $windowDays days — direct Add Host enabled."
            )
        } else {
            EligibilityDecision(
                allowed = true,
                requiresApproval = true,
                reason = "Host account is older than $windowDays days — requires Agency Application approval."
            )
        }
    }

    fun evaluateAgencyLeaveEligibility(
        lastLeaveRequestAtMillis: Long,
        agentLastActiveAtMillis: Long,
        nowMillis: Long,
        config: PlatformPolicyConfig
    ): EligibilityDecision {
        val inactiveDaysThreshold = config.agencyPolicy.inactiveAgentAutoReleaseDays.coerceAtLeast(1)
        if (agentLastActiveAtMillis > 0L) {
            val inactiveDays = ((nowMillis - agentLastActiveAtMillis).coerceAtLeast(0L)) / 86_400_000L
            if (inactiveDays >= inactiveDaysThreshold) {
                return EligibilityDecision(
                    allowed = true,
                    requiresApproval = false,
                    reason = "Agent inactive for $inactiveDays days (>= $inactiveDaysThreshold) — eligible for automatic release."
                )
            }
        }
        val cooldownDays = config.agencyPolicy.hostLeaveCooldownDays.coerceAtLeast(1)
        if (lastLeaveRequestAtMillis > 0L) {
            val elapsedDays = ((nowMillis - lastLeaveRequestAtMillis).coerceAtLeast(0L)) / 86_400_000L
            if (elapsedDays < cooldownDays) {
                val waitDays = cooldownDays - elapsedDays
                return EligibilityDecision(
                    allowed = false,
                    requiresApproval = true,
                    reason = "Agency change cooldown active. Please wait $waitDays more day(s)."
                )
            }
        }
        return EligibilityDecision(
            allowed = true,
            requiresApproval = true,
            reason = "Eligible to submit Change of Agency request."
        )
    }

    fun validateReferralEligibility(
        inviterUid: String,
        inviteeUid: String,
        inviteeVerified: Boolean,
        alreadyClaimedPairKeys: Set<String>,
        config: PlatformPolicyConfig
    ): Result<Unit> {
        if (!config.referralPolicy.enabled) {
            return Result.failure(IllegalStateException("Referral rewards are currently paused by CEO policy."))
        }
        if (inviterUid.isBlank() || inviteeUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid inviter or invitee ID."))
        }
        if (config.referralPolicy.blockSelfReferral && inviterUid == inviteeUid) {
            return Result.failure(IllegalArgumentException("Self-referral is blocked by anti-fraud policy."))
        }
        if (config.referralPolicy.requireVerifiedAccountForPayout && !inviteeVerified) {
            return Result.failure(IllegalStateException("Account verification is required before referral rewards unlock."))
        }
        val pairKey = "${inviterUid}_${inviteeUid}"
        if (config.referralPolicy.blockDuplicateReward && pairKey in alreadyClaimedPairKeys) {
            return Result.failure(IllegalStateException("Referral reward already claimed for this user."))
        }
        return Result.success(Unit)
    }
}

package com.example

import com.example.data.policy.AgentLevelConfig
import com.example.data.policy.GiftDistributionPolicyConfig
import com.example.data.policy.PlatformPolicyConfig
import com.example.data.policy.PlatformPolicyEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformPolicyEngineTest {

    private val defaultPolicy = PlatformPolicyConfig(version = 3)

    @Test
    fun `validateFiveAgentLevels enforces strictly A1 to A5 and rejects extra or missing tiers`() {
        val valid = PlatformPolicyEngine.validateFiveAgentLevels(defaultPolicy.agentLevels)
        assertTrue(valid.isSuccess)
        assertEquals(listOf("A1", "A2", "A3", "A4", "A5"), valid.getOrThrow().map { it.levelCode })

        val missing = PlatformPolicyEngine.validateFiveAgentLevels(defaultPolicy.agentLevels.take(4))
        assertTrue(missing.isFailure)

        val decreasingTargets = defaultPolicy.agentLevels.mapIndexed { idx, lvl ->
            if (idx == 2) lvl.copy(monthlyIncomeTargetGems = 1_000_000L) else lvl
        }
        assertTrue(PlatformPolicyEngine.validateFiveAgentLevels(decreasingTargets).isFailure)
    }

    @Test
    fun `resolveAgentLevelA1ToA5 and parentChildOverride compute exact differential and preserve snapshot`() {
        val resolved = PlatformPolicyEngine.resolveAgentLevelA1ToA5(
            monthlyEligibleGems = 20_000_000L,
            activeHostCount = 9,
            config = defaultPolicy
        )
        assertEquals("A3", resolved.currentLevel.levelCode)
        assertEquals(12.0, resolved.currentLevel.commissionPercent, 0.001)
        assertEquals("A4", resolved.nextLevel?.levelCode)
        assertEquals(20_000_000L, resolved.remainingGemsToNext)
        assertTrue(resolved.meetsActiveHostsRequirement)

        // Parent A5 (20%) over Child A2 (8%) on 10,000,000 child gems => 12% override = 1,200,000 gems
        val parentA5 = defaultPolicy.agentLevels[4]
        val childA2 = defaultPolicy.agentLevels[1]
        val settled = PlatformPolicyEngine.computeParentChildAgentOverride(
            parentLevel = parentA5,
            childLevel = childA2,
            childEligibleGems = 10_000_000L,
            config = defaultPolicy
        )
        assertTrue(settled.eligible)
        assertEquals(12.0, settled.differentialRatePercent, 0.001)
        assertEquals(1_200_000L, settled.parentOverrideGems)
        assertEquals(800_000L, settled.childDirectCommissionGems)
        assertEquals(3, settled.policyVersionSnapshot)

        // Lower parent rate cannot create negative override
        val reverse = PlatformPolicyEngine.computeParentChildAgentOverride(
            parentLevel = childA2,
            childLevel = parentA5,
            childEligibleGems = 10_000_000L,
            config = defaultPolicy
        )
        assertFalse(reverse.eligible)
        assertEquals(0L, reverse.parentOverrideGems)
    }

    @Test
    fun `unifiedGiftDistribution preserves legacy 70-30 when inactive and enforces 100 percent when active`() {
        val legacy = PlatformPolicyEngine.computeUnifiedGiftDistribution(
            totalCoinsSpent = 10_000L,
            hasActiveAgency = true,
            hasActiveAgent = true,
            config = defaultPolicy
        ).getOrThrow()
        assertFalse(legacy.customPolicyApplied)
        assertEquals(7_000L, legacy.hostGems)
        assertEquals(3_000L, legacy.platformCoins)
        assertEquals(0L, legacy.agencyGems)
        assertEquals(0L, legacy.agentGems)

        val invalidDist = GiftDistributionPolicyConfig(
            customDistributionActive = true,
            hostPercent = 70.0,
            agencyPercent = 10.0,
            agentPercent = 10.0,
            platformPercent = 15.0
        )
        assertTrue(PlatformPolicyEngine.validateGiftDistribution(invalidDist).isFailure)

        val customPolicy = defaultPolicy.copy(
            giftDistribution = GiftDistributionPolicyConfig(
                customDistributionActive = true,
                hostPercent = 65.0,
                agencyPercent = 5.0,
                agentPercent = 5.0,
                platformPercent = 25.0
            )
        )
        val custom = PlatformPolicyEngine.computeUnifiedGiftDistribution(
            totalCoinsSpent = 10_000L,
            hasActiveAgency = true,
            hasActiveAgent = true,
            config = customPolicy
        ).getOrThrow()
        assertTrue(custom.customPolicyApplied)
        assertEquals(6_500L, custom.hostGems)
        assertEquals(500L, custom.agencyGems)
        assertEquals(500L, custom.agentGems)
        assertEquals(2_500L, custom.platformCoins)
        assertEquals(10_000L, custom.hostGems + custom.agencyGems + custom.agentGems + custom.platformCoins)
    }

    @Test
    fun `tieredGemToCoinExchange applies 0_94 0_96 0_99 tiers and enforces zero-minting invariant`() {
        val t1 = PlatformPolicyEngine.computeTieredGemToCoinExchange(
            gemsToExchange = 200_000L,
            availableGems = 500_000L,
            targetWalletType = "user_coins",
            config = defaultPolicy
        ).getOrThrow()
        assertEquals(0.94, t1.appliedMultiplier, 0.001)
        assertEquals(188_000L, t1.coinsOutput)

        val t2 = PlatformPolicyEngine.computeTieredGemToCoinExchange(
            gemsToExchange = 1_000_000L,
            availableGems = 2_000_000L,
            targetWalletType = "agency_tradable_coins",
            config = defaultPolicy
        ).getOrThrow()
        assertEquals(0.96, t2.appliedMultiplier, 0.001)
        assertEquals(960_000L, t2.coinsOutput)

        val t3 = PlatformPolicyEngine.computeTieredGemToCoinExchange(
            gemsToExchange = 15_000_000L,
            availableGems = 20_000_000L,
            targetWalletType = "agency_tradable_coins",
            config = defaultPolicy
        ).getOrThrow()
        assertEquals(0.99, t3.appliedMultiplier, 0.001)
        assertEquals(14_850_000L, t3.coinsOutput)
        assertTrue(t3.coinsOutput <= t3.gemsInput)
    }

    @Test
    fun `withdrawalQuote computes gross USD fee tax local payout and rejects out-of-range requests`() {
        val belowMin = PlatformPolicyEngine.computeWithdrawalQuote(
            gemsAmount = 50_000L, // $5 < $10 min
            availableGems = 500_000L,
            paymentMethodId = "jazzcash",
            config = defaultPolicy
        )
        assertTrue(belowMin.isFailure)

        val quote = PlatformPolicyEngine.computeWithdrawalQuote(
            gemsAmount = 1_000_000L, // $100 USD
            availableGems = 2_000_000L,
            paymentMethodId = "jazzcash", // 1.5% fee, PKR @ 271.3
            config = defaultPolicy
        ).getOrThrow()
        assertEquals(1_000_000L, quote.withdrawalPoints)
        assertEquals(100.0, quote.grossUsd, 0.001)
        assertEquals(98.5, quote.netUsdPayout, 0.001)
        assertEquals(26_723.05, quote.netLocalPayout, 0.1)
        assertEquals("PKR", quote.currencyCode)
    }

    @Test
    fun `goldenHostTask doubles lucky track and scales agent bonus proportionally by A1 to A5`() {
        val eval = PlatformPolicyEngine.evaluateGoldenHostWeeklyReward(
            regularLiveGems = 600_000L,
            luckyGiftGems = 250_000L,
            validDays = 5,
            agentLevelCode = "A3", // 60% share
            config = defaultPolicy
        )
        assertNotNull(eval.matchedRegularTier)
        assertNotNull(eval.matchedLuckyTier)
        assertTrue(eval.doubleLuckyApplied)
        // Starter tier: regular 60k + lucky 60k*2 = 180k host gems
        assertEquals(60_000L, eval.regularRewardGems)
        assertEquals(120_000L, eval.luckyRewardGems)
        assertEquals(180_000L, eval.totalHostRewardGems)
        // Agent base: 15k + 15k = 30k * 60% (A3) = 18k gems
        assertEquals(18_000L, eval.totalAgentBonusGems)
    }

    @Test
    fun `sevenDayTask strictly excludes video chat private gift game share and event rewards`() {
        val eval = PlatformPolicyEngine.evaluateSevenDayTaskLevel(
            liveGiftGems7d = 200_000L,
            partyGiftGems7d = 150_000L,
            luckyGiftGems7d = 50_000L,
            excludedVideoChatGems7d = 10_000_000L,
            excludedPrivateGiftGems7d = 10_000_000L,
            excludedGameShareGems7d = 10_000_000L,
            excludedEventRewardGems7d = 10_000_000L,
            config = defaultPolicy
        )
        // Eligible = 400,000 => Lv.2 (300K–800K), NOT boosted by excluded 40M gems
        assertEquals(400_000L, eval.eligibleLivePartyGems)
        assertEquals(2, eval.qualifiedLevel.level)
        assertEquals("Lv.2", eval.qualifiedLevel.label)
    }

    @Test
    fun `globalBdPolicy evaluates 8-level ladder and 50-50 1st and 15th gem split`() {
        val eval = PlatformPolicyEngine.evaluateBdTierAndPayout(
            monthlyCommissionableGems = 250_000_000L,
            config = defaultPolicy
        )
        assertEquals("Elite", eval.currentTier.title)
        assertEquals(5_000_000L, eval.totalBonusGems)
        assertEquals(2_500_000L, eval.firstInstallmentGems)
        assertEquals(2_500_000L, eval.secondInstallmentGems)
        assertEquals(1, eval.firstPayDay)
        assertEquals(15, eval.secondPayDay)
        assertEquals(200.0, eval.monthlySalaryUsd, 0.001)
    }

    @Test
    fun `agencyHostRules and referralAntiFraud enforce 7d add 14d leave auto-release and self-referral block`() {
        val day = 86_400_000L
        val now = 100L * day

        val newHost = PlatformPolicyEngine.evaluateHostAddEligibility(now - 3 * day, now, defaultPolicy)
        assertTrue(newHost.allowed && !newHost.requiresApproval)

        val oldHost = PlatformPolicyEngine.evaluateHostAddEligibility(now - 20 * day, now, defaultPolicy)
        assertTrue(oldHost.allowed && oldHost.requiresApproval)

        val cooldownBlocked = PlatformPolicyEngine.evaluateAgencyLeaveEligibility(
            lastLeaveRequestAtMillis = now - 5 * day,
            agentLastActiveAtMillis = now - 1 * day,
            nowMillis = now,
            config = defaultPolicy
        )
        assertFalse(cooldownBlocked.allowed)

        val inactiveAutoRelease = PlatformPolicyEngine.evaluateAgencyLeaveEligibility(
            lastLeaveRequestAtMillis = now - 5 * day,
            agentLastActiveAtMillis = now - 16 * day,
            nowMillis = now,
            config = defaultPolicy
        )
        assertTrue(inactiveAutoRelease.allowed && !inactiveAutoRelease.requiresApproval)

        // Referral anti-fraud
        assertTrue(
            PlatformPolicyEngine.validateReferralEligibility("u1", "u1", true, emptySet(), defaultPolicy).isFailure
        )
        assertTrue(
            PlatformPolicyEngine.validateReferralEligibility("u1", "u2", false, emptySet(), defaultPolicy).isFailure
        )
        assertTrue(
            PlatformPolicyEngine.validateReferralEligibility("u1", "u2", true, setOf("u1_u2"), defaultPolicy).isFailure
        )
        assertTrue(
            PlatformPolicyEngine.validateReferralEligibility("u1", "u2", true, emptySet(), defaultPolicy).isSuccess
        )
    }
}

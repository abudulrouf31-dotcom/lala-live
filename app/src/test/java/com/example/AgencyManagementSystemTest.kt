package com.example

import com.example.data.AgencyCommissionRecord
import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.WalletEconomyCalculator
import com.example.data.agent.AgencyBadgeRecord
import com.example.data.agent.AgencyCenterEngine
import com.example.data.agent.AgencyDateRangePreset
import com.example.data.agent.AgencyRankingCategory
import com.example.data.agent.AgencyRankingPeriod
import com.example.data.agent.AgentCommissionLedgerEntry
import com.example.data.schema.GiftEconomySplit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * End-to-end JVM unit test suite for LALA LIVE Complete Agency, Agent & Host Management System:
 * - Exact 70% Host Base × Agency % commission formula across all 5 tiers (4%, 8%, 12%, 16%, 20%)
 * - Cross-engine parity across AgencyCenterEngine, WalletEconomyCalculator, GiftEconomySplit
 * - Unique trackable Agent Referral Link generation
 * - Agency Badge eligibility (20-char cap, 2 edits/month, 5M 30-day income threshold)
 * - 4-Category Agency Rankings (Host Earnings, Total Hosts, Live Duration, Overall Performance)
 * - Date-range commission chart buckets
 */
class AgencyManagementSystemTest {

    @Test
    fun exactFiveTierCommissionFormulaOn100kCoinsGift() {
        val tiers = listOf(
            4 to 2_800L,
            8 to 5_600L,
            12 to 8_400L,
            16 to 11_200L,
            20 to 14_000L
        )
        tiers.forEach { (rate, expectedAgencyCommission) ->
            val calc = AgencyCenterEngine.calculateAgencyCommissionFromGift(
                totalGiftCoins = 100_000L,
                hostReceivePercent = 70,
                agencyRatePercent = rate
            )
            assertEquals(70_000L, calc.hostReceivingAmount)
            assertEquals(expectedAgencyCommission, calc.agencyCommissionAmount)

            val walletSplit = WalletEconomyCalculator.computeGiftSplitLong(
                senderCoinsBalance = 500_000L,
                unitCoinCost = 100_000L,
                quantity = 1,
                receiverRewardPercent = 70,
                platformSharePercent = 30,
                agencyCommissionRatePercent = rate,
                agencyActiveAndApproved = true
            ).getOrThrow()
            assertEquals(70_000L, walletSplit.receiverRewardDiamonds)
            assertEquals(expectedAgencyCommission, walletSplit.agencyCommissionPoints)

            val coreSplit = GiftEconomySplit.calculate(
                coinsSpent = 100_000,
                receiverPercent = 70,
                agencyCommissionRate = rate
            )
            assertEquals(70_000, coreSplit.receiverRewardPoints)
            assertEquals(expectedAgencyCommission.toInt(), coreSplit.agencyCommissionPoints)
        }

        // Verify 20% hard cap even if misconfigured higher
        val capped = AgencyCenterEngine.calculateAgencyCommissionFromGift(
            totalGiftCoins = 100_000L,
            hostReceivePercent = 70,
            agencyRatePercent = 35
        )
        assertEquals(20, capped.agencyCommissionPercent)
        assertEquals(14_000L, capped.agencyCommissionAmount)
    }

    @Test
    fun agencyLevelProgressResolvesAllFiveTiers() {
        val l1 = AgencyCenterEngine.resolveAgencyLevelProgress(monthlyIncomeGems = 500_000L)
        assertEquals(1, l1.levelNumber)
        assertEquals(4, l1.commissionPercent)
        assertEquals("A2", l1.nextLevelCode)

        val l5 = AgencyCenterEngine.resolveAgencyLevelProgress(monthlyIncomeGems = 150_000_000L)
        assertEquals(5, l5.levelNumber)
        assertEquals(20, l5.commissionPercent)
        assertEquals(null, l5.nextLevelCode)
    }

    @Test
    fun uniqueTrackableReferralLinkPreservesParentHierarchy() {
        val subAgent = AgentProfile(
            agentUid = "sub_uid_99",
            agencyName = "Royal Stars Agency",
            inviteCode = "ROYAL99",
            parentAgentUid = "main_uid_01"
        )
        val bundle = AgencyCenterEngine.buildUniqueAgentReferralLink(subAgent)
        assertEquals("ROYAL99", bundle.inviteCode)
        assertEquals("main_uid_01", bundle.parentAgencyUid)
        assertTrue(bundle.shareUrl.contains("code=ROYAL99"))
        assertTrue(bundle.shareUrl.contains("ref=sub_uid_99"))
        assertTrue(bundle.shareUrl.contains("parent=main_uid_01"))
    }

    @Test
    fun agencyBadgeValidationEnforcesLengthIncomeAndMonthlyEditLimit() {
        val now = System.currentTimeMillis()
        val monthKey = AgencyCenterEngine.currentMonthKey(now)

        // Fails if below 5,000,000 income
        val lowIncome = AgencyCenterEngine.validateBadgeSubmission(
            badgeText = "VIP Crown",
            existingBadge = null,
            current30dIncome = 1_200_000L,
            nowMillis = now
        )
        assertTrue(lowIncome.isFailure)

        // Fails if > 20 characters
        val tooLong = AgencyCenterEngine.validateBadgeSubmission(
            badgeText = "Super Ultra Long Agency Name 12345",
            existingBadge = null,
            current30dIncome = 8_000_000L,
            nowMillis = now
        )
        assertTrue(tooLong.isFailure)

        // Fails if already edited 2 times this month
        val exhausted = AgencyCenterEngine.validateBadgeSubmission(
            badgeText = "Royal Team",
            existingBadge = AgencyBadgeRecord(monthKey = monthKey, modificationsThisMonth = 2),
            current30dIncome = 8_000_000L,
            nowMillis = now
        )
        assertTrue(exhausted.isFailure)

        // Succeeds when all rules satisfied
        val ok = AgencyCenterEngine.validateBadgeSubmission(
            badgeText = "Global Elite",
            existingBadge = AgencyBadgeRecord(monthKey = monthKey, modificationsThisMonth = 1),
            current30dIncome = 6_500_000L,
            nowMillis = now
        )
        assertTrue(ok.isSuccess)
        assertEquals("Global Elite", ok.getOrThrow())
    }

    @Test
    fun fourCategoryAgencyRankingsAndCommissionChartBuckets() {
        val a1 = AgentProfile(agentUid = "ag1", agencyName = "Alpha", status = "approved", enabled = true, hostCount = 40, accumulatedEarnings = 2_000_000)
        val a2 = AgentProfile(agentUid = "ag2", agencyName = "Beta", status = "approved", enabled = true, hostCount = 12, accumulatedEarnings = 9_000_000)
        val hosts = listOf(
            HostRecord(hostUid = "h1", agencyUid = "ag1", totalPointsEarned = 1_000_000, workingHours = 320),
            HostRecord(hostUid = "h2", agencyUid = "ag2", totalPointsEarned = 8_500_000, workingHours = 80)
        )
        val byEarnings = AgencyCenterEngine.computeAgencyRankings(
            category = AgencyRankingCategory.HOST_EARNINGS,
            period = AgencyRankingPeriod.MONTHLY,
            agencies = listOf(a1, a2),
            allHosts = hosts,
            commissions = emptyList()
        )
        assertEquals("ag2", byEarnings.first().agencyUid)

        val byHostCount = AgencyCenterEngine.computeAgencyRankings(
            category = AgencyRankingCategory.TOTAL_HOSTS,
            period = AgencyRankingPeriod.MONTHLY,
            agencies = listOf(a1, a2),
            allHosts = hosts,
            commissions = emptyList()
        )
        assertEquals("ag1", byHostCount.first().agencyUid)

        val byDuration = AgencyCenterEngine.computeAgencyRankings(
            category = AgencyRankingCategory.LIVE_DURATION,
            period = AgencyRankingPeriod.MONTHLY,
            agencies = listOf(a1, a2),
            allHosts = hosts,
            commissions = emptyList()
        )
        assertEquals("ag1", byDuration.first().agencyUid)

        val now = System.currentTimeMillis()
        val (start, end) = AgencyCenterEngine.resolveDateWindowMillis(AgencyDateRangePreset.LAST_7_DAYS, nowMillis = now)
        val buckets = AgencyCenterEngine.buildCommissionChartBuckets(
            preset = AgencyDateRangePreset.LAST_7_DAYS,
            startMillis = start,
            endMillis = end,
            agentLedger = listOf(
                AgentCommissionLedgerEntry(id = "l1", commissionCoins = 1_500, createdAtMillis = now - 3_600_000L)
            ),
            hostCommissions = listOf(
                AgencyCommissionRecord(id = "c1", commissionPoints = 2_800)
            ),
            bucketCount = 7
        )
        assertEquals(7, buckets.size)
        assertTrue(buckets.sumOf { it.agentCommission } == 1_500L)
    }
}

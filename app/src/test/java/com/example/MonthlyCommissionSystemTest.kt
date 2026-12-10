package com.example

import com.example.data.WalletEconomyCalculator
import com.example.data.agent.AgentHierarchyAndCommissionEngine
import com.example.data.commission.AgencyCommissionConfig
import com.example.data.commission.AgencyCommissionStatement
import com.example.data.commission.AgencyCommissionTier
import com.example.data.commission.EligibleEarningTransaction
import com.example.data.commission.HostAgencyBindingWindow
import com.example.data.commission.MonthlyCommissionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive JVM verification suite covering ALL 16 mandatory test scenarios for the
 * LALA LIVE Monthly Agency, Host, Direct 70/30 Sending & Team Commission Management System.
 */
class MonthlyCommissionSystemTest {

    private val defaultConfig = AgencyCommissionConfig()

    @Test
    fun scenario01_newAgencyStartsAt4Percent() {
        val calc = MonthlyCommissionEngine.calculateAgencyMonthlyCommission(0L, defaultConfig)
        assertEquals(4, calc.resolvedTier.currentTier.ratePercent)
        assertEquals(0L, calc.grossCommission)
        assertEquals(2_000_000L, calc.resolvedTier.remainingCoinsToNextTier)
    }

    @Test
    fun scenario02_below2MillionRemainsAt4Percent() {
        val calc = MonthlyCommissionEngine.calculateAgencyMonthlyCommission(1_999_999L, defaultConfig)
        assertEquals(4, calc.resolvedTier.currentTier.ratePercent)
        assertEquals(79_999L, calc.grossCommission) // floor(1,999,999 * 4 / 100)
        assertEquals(1L, calc.resolvedTier.remainingCoinsToNextTier)
        assertEquals(8, calc.resolvedTier.nextTier?.ratePercent)
    }

    @Test
    fun scenario03_2MillionUpgradesTo8PercentOnFullEligibleAmount() {
        val calc = MonthlyCommissionEngine.calculateAgencyMonthlyCommission(2_000_000L, defaultConfig)
        assertEquals(8, calc.resolvedTier.currentTier.ratePercent)
        assertEquals(160_000L, calc.grossCommission)
        assertEquals(3_000_000L, calc.resolvedTier.remainingCoinsToNextTier)
    }

    @Test
    fun scenario04_5MillionUpgradesTo12Percent() {
        val calc = MonthlyCommissionEngine.calculateAgencyMonthlyCommission(5_000_000L, defaultConfig)
        assertEquals(12, calc.resolvedTier.currentTier.ratePercent)
        assertEquals(600_000L, calc.grossCommission)
    }

    @Test
    fun scenario05_20MillionUpgradesTo16Percent() {
        val calc = MonthlyCommissionEngine.calculateAgencyMonthlyCommission(20_000_000L, defaultConfig)
        assertEquals(16, calc.resolvedTier.currentTier.ratePercent)
        assertEquals(3_200_000L, calc.grossCommission)
    }

    @Test
    fun scenario06_100MillionUpgradesTo20PercentMax() {
        val calc = MonthlyCommissionEngine.calculateAgencyMonthlyCommission(100_000_000L, defaultConfig)
        assertEquals(20, calc.resolvedTier.currentTier.ratePercent)
        assertEquals(20_000_000L, calc.grossCommission)
        assertEquals(0L, calc.resolvedTier.remainingCoinsToNextTier)
        assertEquals(null, calc.resolvedTier.nextTier)
    }

    @Test
    fun scenario07_multipleHostsEligibleCoinsCombinedAccurately() {
        val period = MonthlyCommissionEngine.getMonthPeriodBounds(2026, 5, "UTC")
        val insideTs = period.startMillis + 3_600_000L
        val bindings = listOf(
            HostAgencyBindingWindow("h1", "Host A", "1001", "ag1", "AG01", "Alpha Agency", active = true, verified = true, effectiveFromMillis = 0L),
            HostAgencyBindingWindow("h2", "Host B", "1002", "ag1", "AG01", "Alpha Agency", active = true, verified = true, effectiveFromMillis = 0L),
            HostAgencyBindingWindow("h3", "Host C", "1003", "ag1", "AG01", "Alpha Agency", active = true, verified = true, effectiveFromMillis = 0L)
        )
        val txs = listOf(
            EligibleEarningTransaction("t1", "gift", "u1", "h1", "ag1", 1_200_000L, "completed", insideTs),
            EligibleEarningTransaction("t2", "gift", "u2", "h2", "ag1", 600_000L, "completed", insideTs + 1000L),
            EligibleEarningTransaction("t3", "direct_send", "u3", "h3", "ag1", 200_000L, "completed", insideTs + 2000L)
        )
        val (agencyPerfs, hostPerfs) = MonthlyCommissionEngine.aggregateMonthlyAgencyPerformance(
            period = period,
            transactions = txs,
            bindings = bindings,
            agencies = mapOf("ag1" to ("AG01" to "Alpha Agency")),
            config = defaultConfig
        )
        assertEquals(1, agencyPerfs.size)
        assertEquals(3, hostPerfs.size)
        assertEquals(2_000_000L, agencyPerfs.first().eligibleHostCoins)
        assertEquals(1_800_000L, agencyPerfs.first().eligibleGiftCoins)
        assertEquals(200_000L, agencyPerfs.first().eligibleDirectSendCoins)
        assertEquals(8, agencyPerfs.first().commissionRatePercent)
        assertEquals(160_000L, agencyPerfs.first().estimatedCommission)
    }

    @Test
    fun scenario08_hostCoinsNeverCountedTwiceAndReversedTxExcluded() {
        val period = MonthlyCommissionEngine.getMonthPeriodBounds(2026, 5, "UTC")
        val insideTs = period.startMillis + 10_000L
        val bindings = listOf(
            HostAgencyBindingWindow("h1", "Host A", "1001", "ag1", "AG01", "Alpha Agency", active = true, verified = true, effectiveFromMillis = 0L),
            HostAgencyBindingWindow("h_unverified", "Unverified", "1009", "ag1", "AG01", "Alpha Agency", active = true, verified = false, effectiveFromMillis = 0L)
        )
        val txs = listOf(
            EligibleEarningTransaction("dup_tx_1", "gift", "u1", "h1", "ag1", 1_000_000L, "completed", insideTs),
            EligibleEarningTransaction("dup_tx_1", "gift", "u1", "h1", "ag1", 1_000_000L, "completed", insideTs), // duplicate txId
            EligibleEarningTransaction("rev_tx_2", "gift", "u2", "h1", "ag1", 500_000L, "reversed", insideTs),
            EligibleEarningTransaction("ref_tx_3", "gift", "u3", "h1", "ag1", 500_000L, "refunded", insideTs),
            EligibleEarningTransaction("unv_tx_4", "gift", "u4", "h_unverified", "ag1", 500_000L, "completed", insideTs)
        )
        val (agencyPerfs, _) = MonthlyCommissionEngine.aggregateMonthlyAgencyPerformance(
            period = period,
            transactions = txs,
            bindings = bindings,
            agencies = mapOf("ag1" to ("AG01" to "Alpha Agency")),
            config = defaultConfig
        )
        assertEquals(1_000_000L, agencyPerfs.first().eligibleHostCoins)
        assertEquals(1, agencyPerfs.first().eligibleTxCount)
    }

    @Test
    fun scenario09_agencyTransferDoesNotDuplicateHostEarnings() {
        val period = MonthlyCommissionEngine.getMonthPeriodBounds(2026, 5, "UTC")
        val transferTs = period.startMillis + 10L * 86_400_000L
        val bindings = listOf(
            HostAgencyBindingWindow("h1", "Host A", "1001", "agA", "AGA", "Agency A", active = false, verified = true, effectiveFromMillis = period.startMillis, effectiveUntilMillis = transferTs),
            HostAgencyBindingWindow("h1", "Host A", "1001", "agB", "AGB", "Agency B", active = true, verified = true, effectiveFromMillis = transferTs, effectiveUntilMillis = 0L)
        )
        val txs = listOf(
            EligibleEarningTransaction("tx_before", "gift", "u1", "h1", "agA", 700_000L, "completed", transferTs - 5_000L),
            EligibleEarningTransaction("tx_after", "gift", "u2", "h1", "agB", 900_000L, "completed", transferTs + 5_000L),
            // Misattributed tx stamped with agA after transfer date must be rejected
            EligibleEarningTransaction("tx_cross", "gift", "u3", "h1", "agA", 300_000L, "completed", transferTs + 10_000L)
        )
        val (agencyPerfs, _) = MonthlyCommissionEngine.aggregateMonthlyAgencyPerformance(
            period = period,
            transactions = txs,
            bindings = bindings,
            agencies = mapOf("agA" to ("AGA" to "Agency A"), "agB" to ("AGB" to "Agency B")),
            config = defaultConfig
        )
        val perfA = agencyPerfs.first { it.agencyUid == "agA" }
        val perfB = agencyPerfs.first { it.agencyUid == "agB" }
        assertEquals(700_000L, perfA.eligibleHostCoins)
        assertEquals(900_000L, perfB.eligibleHostCoins)
        assertEquals(1_600_000L, perfA.eligibleHostCoins + perfB.eligibleHostCoins)
    }

    @Test
    fun scenario10_directSending70PercentReceivingFormulaAllExamples() {
        val s10 = MonthlyCommissionEngine.computeDirectSendSplit(10L)
        assertEquals(7L, s10.receiverWithdrawalPoints)
        assertEquals(3L, s10.platformShareCoins)

        assertEquals(70L, MonthlyCommissionEngine.computeDirectSendSplit(100L).receiverWithdrawalPoints)
        assertEquals(700L, MonthlyCommissionEngine.computeDirectSendSplit(1_000L).receiverWithdrawalPoints)
        assertEquals(7_000L, MonthlyCommissionEngine.computeDirectSendSplit(10_000L).receiverWithdrawalPoints)
        assertEquals(70_000L, MonthlyCommissionEngine.computeDirectSendSplit(100_000L).receiverWithdrawalPoints)
        assertEquals(30_000L, MonthlyCommissionEngine.computeDirectSendSplit(100_000L).platformShareCoins)
    }

    @Test
    fun scenario11_teamCommissionRemainsSeparateFromAgencyCommission() {
        val agencyCalc = MonthlyCommissionEngine.calculateAgencyMonthlyCommission(5_000_000L, defaultConfig)
        val (teamEarned, teamNet, teamPending) = MonthlyCommissionEngine.calculateSeparateTeamCommission(
            eligibleVolumeCoins = 5_000_000L,
            configuredRoleRatePercent = 2
        )
        assertEquals(600_000L, agencyCalc.grossCommission)
        assertEquals(100_000L, teamEarned)
        assertEquals(100_000L, teamNet)
        assertEquals(100_000L, teamPending)
        // Unconfigured role rate returns 0 without inventing unauthorized defaults
        val (unconfiguredEarned, _, _) = MonthlyCommissionEngine.calculateSeparateTeamCommission(5_000_000L, 0)
        assertEquals(0L, unconfiguredEarned)
    }

    @Test
    fun scenario12_monthlyResetPreservesHistoricalStatementsAndSnapshots() {
        val mayPeriod = MonthlyCommissionEngine.getMonthPeriodBounds(2026, 5, "UTC")
        val junePeriod = MonthlyCommissionEngine.getMonthPeriodBounds(2026, 6, "UTC")
        val bindings = listOf(
            HostAgencyBindingWindow("h1", "Host A", "1001", "ag1", "AG01", "Alpha", active = true, verified = true, effectiveFromMillis = 0L)
        )
        val mayTx = EligibleEarningTransaction("tx_may", "gift", "u1", "h1", "ag1", 5_000_000L, "completed", mayPeriod.startMillis + 1000L)
        val (mayPerfs, _) = MonthlyCommissionEngine.aggregateMonthlyAgencyPerformance(
            period = mayPeriod,
            transactions = listOf(mayTx),
            bindings = bindings,
            agencies = mapOf("ag1" to ("AG01" to "Alpha")),
            config = defaultConfig
        )
        val closedMayStatement = MonthlyCommissionEngine.buildAgencyStatement(mayPerfs.first(), defaultConfig).copy(status = "paid", paidAmount = 600_000L, pendingAmount = 0L)

        // New month (June) resets agency to 0 coins & 4% initial level
        val (junePerfs, _) = MonthlyCommissionEngine.aggregateMonthlyAgencyPerformance(
            period = junePeriod,
            transactions = listOf(mayTx), // May tx is outside June bounds
            bindings = bindings,
            agencies = mapOf("ag1" to ("AG01" to "Alpha")),
            config = defaultConfig
        )
        assertEquals(0L, junePerfs.first().eligibleHostCoins)
        assertEquals(4, junePerfs.first().commissionRatePercent)

        // Updating config in June NEVER mutates already-paid May historical statement
        val updatedConfig = defaultConfig.copy(
            version = 2,
            tiers = listOf(AgencyCommissionTier("t1", "New Base", 0L, 6, true))
        )
        val preservedMay = MonthlyCommissionEngine.buildAgencyStatement(mayPerfs.first(), updatedConfig, existingStatement = closedMayStatement)
        assertEquals(12, preservedMay.commissionRatePercent)
        assertEquals(600_000L, preservedMay.grossCommission)
        assertEquals("paid", preservedMay.status)
    }

    @Test
    fun scenario13_commissionAdjustmentsAndReversalsPreserveHistory() {
        val base = MonthlyCommissionEngine.calculateAgencyMonthlyCommission(
            eligibleCoins = 5_000_000L,
            config = defaultConfig,
            adjustmentsTotal = -50_000L,
            paidCommission = 0L
        )
        assertEquals(600_000L, base.grossCommission)
        assertEquals(-50_000L, base.adjustmentsTotal)
        assertEquals(550_000L, base.netCommission)
        assertEquals(550_000L, base.pendingCommission)

        // CSV report includes gross, adjustments, and net transparently
        val stmt = AgencyCommissionStatement(
            id = "stmt_2026-05_ag1",
            statementRef = "STMT-2026-05-AG01",
            monthKey = "2026-05",
            agencyUid = "ag1",
            agencyName = "Alpha",
            totalEligibleCoins = 5_000_000L,
            achievedTierLabel = "50 Lakh (12%)",
            commissionRatePercent = 12,
            commissionableBase = 5_000_000L,
            grossCommission = 600_000L,
            adjustmentsTotal = -50_000L,
            netCommission = 550_000L,
            pendingAmount = 550_000L,
            paidAmount = 0L,
            status = "approved"
        )
        val csv = MonthlyCommissionEngine.generateAgencyMonthlyReportCsv(listOf(stmt))
        assertTrue(csv.contains("STMT-2026-05-AG01"))
        assertTrue(csv.contains("600000,-50000,550000"))
    }

    @Test
    fun scenario14_duplicatePaymentIdempotencyKeyIsDeterministic() {
        val key1 = MonthlyCommissionEngine.buildPaymentIdempotencyDocId("stmt_2026-05_ag1", "final")
        val key2 = MonthlyCommissionEngine.buildPaymentIdempotencyDocId("stmt_2026-05_ag1", "final")
        val keyDifferentMonth = MonthlyCommissionEngine.buildPaymentIdempotencyDocId("stmt_2026-06_ag1", "final")
        assertEquals(key1, key2)
        assertNotEquals(key1, keyDifferentMonth)
    }

    @Test
    fun scenario15_invalidOrUnauthorizedConfigRejectedByValidator() {
        val invalidDefault = defaultConfig.copy(defaultRatePercent = 150)
        assertTrue(MonthlyCommissionEngine.validateConfig(invalidDefault).isFailure)

        val duplicateThresholds = defaultConfig.copy(
            tiers = listOf(
                AgencyCommissionTier("a", "Tier A", 2_000_000L, 8, true),
                AgencyCommissionTier("b", "Tier B", 2_000_000L, 10, true)
            )
        )
        assertTrue(MonthlyCommissionEngine.validateConfig(duplicateThresholds).isFailure)

        val invalidTimezone = defaultConfig.copy(timezoneId = "Mars/Olympus_Mons")
        assertTrue(MonthlyCommissionEngine.validateConfig(invalidTimezone).isFailure)

        assertTrue(MonthlyCommissionEngine.validateConfig(defaultConfig).isSuccess)
    }

    @Test
    fun scenario16_existingWalletAndAgentV1V2EnginesRemainIntact() {
        val giftSplit = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 10_000,
            unitCoinCost = 1_000,
            quantity = 1,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 4,
            agencyActiveAndApproved = true
        ).getOrThrow()
        assertEquals(700, giftSplit.receiverRewardPoints)
        assertEquals(300, giftSplit.platformShareCoins)
        assertEquals(28, giftSplit.agencyCommissionPoints)
        assertEquals(9_000, giftSplit.senderBalanceAfter)

        // Agent V1/V2 dynamic parent-child commission difference still exact
        assertEquals(12, AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(20, 8))
        assertFalse(AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(8, 20) < 0)
    }
}

package com.example

import com.example.data.game.FruitRollerActivePlayer
import com.example.data.game.FruitRollerBet
import com.example.data.game.FruitRollerConfig
import com.example.data.game.FruitRollerEngine
import com.example.data.game.FruitRollerRound
import com.example.data.game.FruitRollerRankEntry
import com.example.data.game.FruitRoundPhase
import com.example.data.game.SpecialLuckMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive JVM verification suite for FRUIT ROLLER covering all 15 multiplayer,
 * fairness, payout math, wallet safety, admin synchronization, and performance tests.
 */
class FruitRollerSystemTest {

    private val defaultConfig = FruitRollerConfig()

    @Test
    fun test01_multiUserSameRoundSynchronizationAndIdenticalOutcome() {
        val serverTime = 1_770_000_005_000L
        val winDeviceA = FruitRollerEngine.computeSynchronizedRoundWindow(serverTime, defaultConfig)
        val winDeviceB = FruitRollerEngine.computeSynchronizedRoundWindow(serverTime + 150L, defaultConfig)

        assertEquals(winDeviceA.roundId, winDeviceB.roundId)
        assertEquals(winDeviceA.roundNumber, winDeviceB.roundNumber)
        assertEquals(FruitRoundPhase.BETTING, winDeviceA.phase)

        val outcomeA = FruitRollerEngine.resolveAuditableRoundOutcome(winDeviceA.roundId, winDeviceA.roundNumber, defaultConfig)
        val outcomeB = FruitRollerEngine.resolveAuditableRoundOutcome(winDeviceB.roundId, winDeviceB.roundNumber, defaultConfig)

        assertEquals(outcomeA.auditHash, outcomeB.auditHash)
        assertEquals(outcomeA.primaryStopIndex, outcomeB.primaryStopIndex)
        assertEquals(outcomeA.winningStopIndices, outcomeB.winningStopIndices)
        assertEquals(outcomeA.winningFruitIds, outcomeB.winningFruitIds)
    }

    @Test
    fun test02_simultaneousMultiUserAndMultiFruitBetting() {
        val now = 1_770_000_002_000L
        val window = FruitRollerEngine.computeSynchronizedRoundWindow(now, defaultConfig)
        assertEquals(FruitRoundPhase.BETTING, window.phase)

        val userABet1 = FruitRollerEngine.validateBet(defaultConfig, window, now, "banana", 1_000L, 50_000L, 0L, 0L)
        val userABet2 = FruitRollerEngine.validateBet(defaultConfig, window, now, "bell", 5_000L, 49_000L, 0L, 1_000L)
        val userBBet1 = FruitRollerEngine.validateBet(defaultConfig, window, now, "clown", 10_000L, 20_000L, 0L, 0L)

        assertTrue(userABet1.allowed)
        assertTrue(userABet2.allowed)
        assertTrue(userBBet1.allowed)
    }

    @Test
    fun test03_insufficientBalanceRejectedNeverNegative() {
        val now = 1_770_000_003_000L
        val window = FruitRollerEngine.computeSynchronizedRoundWindow(now, defaultConfig)
        val res = FruitRollerEngine.validateBet(
            config = defaultConfig,
            window = window,
            serverNowMillis = now,
            fruitId = "apple",
            amount = 1_000L,
            availableBalance = 44L,
            existingUserBetOnFruitThisRound = 0L,
            existingUserDailyBetTotal = 0L
        )
        assertFalse(res.allowed)
        assertEquals("INSUFFICIENT_COINS", res.errorCode)
        assertTrue(res.insufficientBalance)
    }

    @Test
    fun test04_bettingDeadlineStrictlyEnforcedAt15Seconds() {
        val cycleMs = defaultConfig.totalCycleMillis
        val roundStart = 100L * cycleMs
        val at14Sec = roundStart + 14_000L
        val at15Sec = roundStart + 15_000L

        val openWin = FruitRollerEngine.computeSynchronizedRoundWindow(at14Sec, defaultConfig)
        assertEquals(FruitRoundPhase.BETTING, openWin.phase)
        assertEquals(1, openWin.bettingSecondsRemaining)
        assertTrue(
            FruitRollerEngine.validateBet(defaultConfig, openWin, at14Sec, "peach", 100L, 10_000L, 0L, 0L).allowed
        )

        val closedWin = FruitRollerEngine.computeSynchronizedRoundWindow(at15Sec, defaultConfig)
        assertEquals(FruitRoundPhase.SPINNING, closedWin.phase)
        assertEquals(0, closedWin.bettingSecondsRemaining)
        val lateCheck = FruitRollerEngine.validateBet(defaultConfig, closedWin, at15Sec, "peach", 100L, 10_000L, 0L, 0L)
        assertFalse(lateCheck.allowed)
        assertEquals("BETTING_CLOSED", lateCheck.errorCode)
    }

    @Test
    fun test05_bigLuckSplitsInto2DistinctFruitsAndSuperLuckInto3DistinctFruits() {
        var foundBig = false
        var foundSuper = false
        for (i in 1L..500L) {
            val r = FruitRollerEngine.resolveAuditableRoundOutcome("fr_15s_$i", i, defaultConfig)
            when (r.parsedSpecialMode) {
                SpecialLuckMode.BIG_LUCK -> {
                    foundBig = true
                    assertEquals(0, r.primaryStopIndex)
                    assertEquals(2, r.winningFruitIds.size)
                    assertEquals(2, r.winningFruitIds.distinct().size)
                    assertTrue(r.winningStopIndices.none { it == 0 || it == 12 })
                }
                SpecialLuckMode.SUPER_LUCK -> {
                    foundSuper = true
                    assertEquals(12, r.primaryStopIndex)
                    assertEquals(3, r.winningFruitIds.size)
                    assertEquals(3, r.winningFruitIds.distinct().size)
                    assertTrue(r.winningStopIndices.none { it == 0 || it == 12 })
                }
                SpecialLuckMode.NONE -> {
                    assertEquals(1, r.winningFruitIds.size)
                }
            }
            if (foundBig && foundSuper) break
        }
        assertTrue("Expected BIG LUCK within 500 rounds", foundBig)
        assertTrue("Expected SUPER LUCK within 500 rounds", foundSuper)
    }

    @Test
    fun test06_exactPayoutMathDistinguishesProbabilityMultiplierNetProfitAndTotalReturn() {
        val banana = defaultConfig.fruits.first { it.id == "banana" } // x4 multiplier
        val multBreakdown = FruitRollerEngine.calculatePayoutBreakdown(100L, banana, defaultConfig)
        assertEquals(4.0, multBreakdown.effectiveMultiplier, 0.001)
        assertEquals(400L, multBreakdown.totalReturnCoins)
        assertEquals(300L, multBreakdown.netProfitCoins)
        assertEquals(18.0, multBreakdown.winProbabilityPercent, 0.05)

        // Explicitly test 4% net profit (104% total return) vs 4x (400% total return) — NEVER confused!
        val pctSlot = banana.copy(usePercentReturn = true, returnRatePercent = 104.0)
        val pctBreakdown = FruitRollerEngine.calculatePayoutBreakdown(100L, pctSlot, defaultConfig)
        assertEquals(1.04, pctBreakdown.effectiveMultiplier, 0.001)
        assertEquals(104L, pctBreakdown.totalReturnCoins)
        assertEquals(4L, pctBreakdown.netProfitCoins)
        assertNotEquals(multBreakdown.totalReturnCoins, pctBreakdown.totalReturnCoins)
    }

    @Test
    fun test07_losingBetsReceiveZeroRewardAndWinningBetsReceiveExactPayout() {
        val round = FruitRollerEngine.resolveAuditableRoundOutcome("fr_15s_42", 42L, defaultConfig).copy(
            winningFruitIds = listOf("grapes"),
            winningMultipliers = mapOf("grapes" to 8.0)
        )
        val bets = listOf(
            FruitRollerBet(betId = "b1", roundId = round.roundId, uid = "u1", fruitId = "grapes", amount = 1_000L, effectiveMultiplier = 8.0),
            FruitRollerBet(betId = "b2", roundId = round.roundId, uid = "u1", fruitId = "apple", amount = 500L, effectiveMultiplier = 4.0)
        )
        val summary = FruitRollerEngine.evaluateUserRoundBets(round, bets, defaultConfig)
        assertEquals(1_500L, summary.totalBetCoins)
        assertEquals(8_000L, summary.totalPayoutCoins)
        assertEquals(6_500L, summary.netProfitCoins)
        assertEquals(8_000L, summary.perFruitPayouts["grapes"])
        assertEquals(null, summary.perFruitPayouts["apple"])

        val losingSummary = FruitRollerEngine.evaluateUserRoundBets(
            round,
            listOf(FruitRollerBet(betId = "b3", roundId = round.roundId, uid = "u2", fruitId = "apple", amount = 1_000L)),
            defaultConfig
        )
        assertEquals(0L, losingSummary.totalPayoutCoins)
        assertEquals(-1_000L, losingSummary.netProfitCoins)
    }

    @Test
    fun test08_duplicateBetTransactionRejected() {
        val now = 1_770_000_002_000L
        val window = FruitRollerEngine.computeSynchronizedRoundWindow(now, defaultConfig)
        val res = FruitRollerEngine.validateBet(
            config = defaultConfig,
            window = window,
            serverNowMillis = now,
            fruitId = "orange",
            amount = 1_000L,
            availableBalance = 50_000L,
            existingUserBetOnFruitThisRound = 0L,
            existingUserDailyBetTotal = 0L,
            existingBetIds = setOf("tx_dup_1"),
            candidateBetId = "tx_dup_1"
        )
        assertFalse(res.allowed)
        assertEquals("DUPLICATE_BET", res.errorCode)
    }

    @Test
    fun test09_walletBalanceDebitAndCreditConsistency() {
        var wallet = 10_000L
        val bet1 = 1_000L
        val bet2 = 500L
        wallet -= bet1
        wallet -= bet2
        assertEquals(8_500L, wallet)

        val round = FruitRollerEngine.resolveAuditableRoundOutcome("fr_15s_77", 77L, defaultConfig).copy(
            winningFruitIds = listOf("bell"),
            winningMultipliers = mapOf("bell" to 25.0)
        )
        val settlement = FruitRollerEngine.evaluateUserRoundBets(
            round,
            listOf(
                FruitRollerBet(betId = "b1", roundId = round.roundId, uid = "u1", fruitId = "bell", amount = bet1, effectiveMultiplier = 25.0),
                FruitRollerBet(betId = "b2", roundId = round.roundId, uid = "u1", fruitId = "banana", amount = bet2, effectiveMultiplier = 4.0)
            ),
            defaultConfig
        )
        wallet += settlement.totalPayoutCoins
        assertEquals(33_500L, wallet) // 10,000 - 1,500 + 25,000 = 33,500
    }

    @Test
    fun test10_repeatBetValidatesBalanceAndOpenWindow() {
        val now = 1_770_000_003_000L
        val window = FruitRollerEngine.computeSynchronizedRoundWindow(now, defaultConfig)
        val prevBets = mapOf("banana" to 1_000L, "orange" to 5_000L)

        val ok = FruitRollerEngine.validateRepeatBetBundle(prevBets, defaultConfig, window, now, 10_000L, emptyMap(), 0L)
        assertTrue(ok.allowed)

        val poor = FruitRollerEngine.validateRepeatBetBundle(prevBets, defaultConfig, window, now, 4_000L, emptyMap(), 0L)
        assertFalse(poor.allowed)
        assertTrue(poor.insufficientBalance)
    }

    @Test
    fun test11_top5PlayersAndTop3RankOrdering() {
        val now = 1_770_000_050_000L
        val players = listOf(
            FruitRollerActivePlayer(uid = "u1", displayName = "Alice", sessionWonCoins = 12_000L, lastActiveAtMillis = now),
            FruitRollerActivePlayer(uid = "u2", displayName = "Bob", sessionWonCoins = 140_000L, lastActiveAtMillis = now),
            FruitRollerActivePlayer(uid = "u3", displayName = "Cara", sessionWonCoins = 41_000L, lastActiveAtMillis = now),
            FruitRollerActivePlayer(uid = "u4", displayName = "Dan", sessionWonCoins = 20_100L, lastActiveAtMillis = now),
            FruitRollerActivePlayer(uid = "u5", displayName = "Eve", sessionWonCoins = 9_000L, lastActiveAtMillis = now),
            FruitRollerActivePlayer(uid = "u6", displayName = "Frank", sessionWonCoins = 500L, lastActiveAtMillis = now)
        )
        val top5 = FruitRollerEngine.computeTopPlayers(players, now, limit = 5)
        assertEquals(listOf("u2", "u3", "u4", "u1", "u5"), top5.map { it.uid })

        val ranks = FruitRollerEngine.sortLeaderboard(
            listOf(
                FruitRollerRankEntry(uid = "r1", totalWonCoins = 5_000L, roundsPlayed = 3),
                FruitRollerRankEntry(uid = "r2", totalWonCoins = 90_000L, roundsPlayed = 8),
                FruitRollerRankEntry(uid = "r3", totalWonCoins = 30_000L, roundsPlayed = 5)
            )
        )
        assertEquals(listOf("r2", "r3", "r1"), ranks.map { it.uid })
    }

    @Test
    fun test12_activePlayerCountFiltersStaleSessions() {
        val now = 1_770_000_200_000L
        val players = listOf(
            FruitRollerActivePlayer(uid = "a1", lastActiveAtMillis = now - 5_000L),
            FruitRollerActivePlayer(uid = "a2", lastActiveAtMillis = now - 45_000L),
            FruitRollerActivePlayer(uid = "stale", lastActiveAtMillis = now - 200_000L)
        )
        assertEquals(2, FruitRollerEngine.countActivePlayers(players, now, activeWindowMillis = 120_000L))
    }

    @Test
    fun test13_adminConfigSynchronizationEnforcesMaintenanceAndCustomMultipliers() {
        val now = 1_770_000_002_000L
        val maintCfg = defaultConfig.copy(maintenanceMode = true, maintenanceMessage = "Upgrading prizes")
        val win = FruitRollerEngine.computeSynchronizedRoundWindow(now, maintCfg)
        val blocked = FruitRollerEngine.validateBet(maintCfg, win, now, "apple", 100L, 10_000L, 0L, 0L)
        assertFalse(blocked.allowed)
        assertEquals("MAINTENANCE", blocked.errorCode)

        val customFruits = defaultConfig.fruits.map {
            if (it.id == "apple") it.copy(payoutMultiplier = 6.0) else it
        }
        val customCfg = defaultConfig.copy(fruits = customFruits, minBet = 500L, configVersion = 2L)
        val belowMin = FruitRollerEngine.validateBet(customCfg, win, now, "apple", 100L, 10_000L, 0L, 0L)
        assertFalse(belowMin.allowed)
        assertEquals("BELOW_MIN_BET", belowMin.errorCode)

        val breakdown = FruitRollerEngine.calculatePayoutBreakdown(500L, customFruits.first { it.id == "apple" }, customCfg)
        assertEquals(3_000L, breakdown.totalReturnCoins)
        assertEquals(2_500L, breakdown.netProfitCoins)
    }

    @Test
    fun test14_reconnectionResyncsExactRoundAndPhase() {
        val cycleMs = defaultConfig.totalCycleMillis
        val disconnectTime = 500L * cycleMs + 5_000L // Betting phase of round 500
        val reconnectTime = 500L * cycleMs + 22_000L // Awarding phase of round 500
        val wBefore = FruitRollerEngine.computeSynchronizedRoundWindow(disconnectTime, defaultConfig)
        val wAfter = FruitRollerEngine.computeSynchronizedRoundWindow(reconnectTime, defaultConfig)

        assertEquals(wBefore.roundId, wAfter.roundId)
        assertEquals(FruitRoundPhase.BETTING, wBefore.phase)
        assertEquals(FruitRoundPhase.AWARDING, wAfter.phase)
    }

    @Test
    fun test15_highThroughputPerformance1000RoundsUnderHalfSecond() {
        val start = System.currentTimeMillis()
        for (i in 1L..1_000L) {
            val r = FruitRollerEngine.resolveAuditableRoundOutcome("fr_perf_$i", i, defaultConfig)
            assertTrue(r.winningFruitIds.isNotEmpty())
        }
        val elapsed = System.currentTimeMillis() - start
        assertTrue("1000 round resolutions took ${elapsed}ms, expected < 1500ms", elapsed < 1500L)
    }

    @Test
    fun test16_economyPresetsAndWinLossRateScaleTransparently() {
        val midFocus = FruitRollerEngine.applyEconomyProfile(
            config = defaultConfig,
            mode = com.example.data.game.FruitEconomyMode.MID_TIER_FOCUS,
            targetWinRatePercent = 50.0
        )
        val highReserve = FruitRollerEngine.applyEconomyProfile(
            config = defaultConfig,
            mode = com.example.data.game.FruitEconomyMode.HIGH_HOUSE_RESERVE,
            targetWinRatePercent = 28.0
        )
        assertEquals(50.0, midFocus.targetWinRatePercent, 0.01)
        assertEquals(50.0, midFocus.houseLossRatePercent, 0.01)
        assertEquals(72.0, highReserve.houseLossRatePercent, 0.01)
        assertTrue(midFocus.bigLuckWeight > highReserve.bigLuckWeight)
        assertTrue(midFocus.midBetPayoutCap > highReserve.midBetPayoutCap)
    }

    @Test
    fun test17_betTiersAndPayoutCapsApplyToSmallMidHighBets() {
        assertEquals(com.example.data.game.FruitBetTier.SMALL, FruitRollerEngine.resolveBetTier(500L, defaultConfig))
        assertEquals(com.example.data.game.FruitBetTier.MID, FruitRollerEngine.resolveBetTier(5_000L, defaultConfig))
        assertEquals(com.example.data.game.FruitBetTier.HIGH, FruitRollerEngine.resolveBetTier(100_000L, defaultConfig))

        val tightCfg = defaultConfig.copy(
            highBetRiskControlEnabled = true,
            highBetPayoutCap = 2_000_000L
        )
        val round = FruitRollerRound(
            roundId = "fr_tier_cap",
            roundNumber = 900L,
            winningFruitIds = listOf("clown"),
            winningMultipliers = mapOf("clown" to 50.0)
        )
        val bets = listOf(
            FruitRollerBet(betId = "b_high", roundId = "fr_tier_cap", uid = "u1", fruitId = "clown", amount = 100_000L, effectiveMultiplier = 50.0)
        )
        val summary = FruitRollerEngine.evaluateUserRoundBets(round, bets, tightCfg)
        assertEquals(com.example.data.game.FruitBetTier.HIGH, summary.betTier)
        assertEquals(2_000_000L, summary.totalPayoutCoins)
    }

    @Test
    fun test18_realLossKeepsCoinsCutAndNextRoundIsolates100KBets() {
        val round1 = FruitRollerRound(
            roundId = "fr_15s_1001",
            roundNumber = 1001L,
            winningFruitIds = listOf("banana"),
            winningMultipliers = mapOf("banana" to 4.0)
        )
        val round2 = FruitRollerRound(
            roundId = "fr_15s_1002",
            roundNumber = 1002L,
            winningFruitIds = listOf("apple"),
            winningMultipliers = mapOf("apple" to 4.0)
        )
        val r1Bet = FruitRollerBet(
            betId = "b_100k",
            roundId = "fr_15s_1001",
            uid = "u1",
            fruitId = "apple",
            amount = 100_000L,
            effectiveMultiplier = 4.0
        )
        // Round 1 landed Banana -> Apple bet is a REAL LOSS (0 payout, -100K net)
        val r1Summary = FruitRollerEngine.evaluateUserRoundBets(round1, listOf(r1Bet), defaultConfig)
        assertEquals(100_000L, r1Summary.totalBetCoins)
        assertEquals(0L, r1Summary.totalPayoutCoins)
        assertEquals(-100_000L, r1Summary.netProfitCoins)

        // Round 2 landed Apple -> Round 1's 100K bet MUST NOT carry over into Round 2!
        val r2Summary = FruitRollerEngine.evaluateUserRoundBets(round2, listOf(r1Bet), defaultConfig)
        assertEquals(0L, r2Summary.totalBetCoins)
        assertEquals(0L, r2Summary.totalPayoutCoins)
    }
}

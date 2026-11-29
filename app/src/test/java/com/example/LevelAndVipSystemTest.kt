package com.example

import com.example.data.level.DEFAULT_CURVE_MULTIPLIER
import com.example.data.level.HostAndAgencyRankingEngine
import com.example.data.level.LevelBadgeTier
import com.example.data.level.LevelConfig
import com.example.data.level.LevelProgressionEngine
import com.example.data.level.MAX_USER_LEVEL
import com.example.data.level.VipEngine
import com.example.data.level.VipMembership
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 3 Unit Tests — Complete Level 1–100 System, Validation, Gift-Only Progression,
 * CEO Threshold Config / Impact Preview / JSON Export-Import, Separate Paid VIP 1–10,
 * and Separate Host Level (1–50) & Agency Ranking (D..ROYAL).
 */
class LevelAndVipSystemTest {

    @Test
    fun defaultQuadraticFormula_exactExpectedThresholdsAcross1To100() {
        val thresholds = LevelProgressionEngine.generateDefaultThresholds(DEFAULT_CURVE_MULTIPLIER)
        assertEquals(100, thresholds.size)
        assertEquals(0L, thresholds[0])        // Level 1
        assertEquals(100L, thresholds[1])      // Level 2
        assertEquals(400L, thresholds[2])      // Level 3
        assertEquals(900L, thresholds[3])      // Level 4
        assertEquals(1_600L, thresholds[4])    // Level 5
        assertEquals(8_100L, thresholds[9])    // Level 10
        assertEquals(36_100L, thresholds[19])  // Level 20
        assertEquals(240_100L, thresholds[49]) // Level 50
        assertEquals(980_100L, thresholds[99]) // Level 100
        assertTrue(LevelProgressionEngine.validateThresholds(thresholds).isSuccess)
    }

    @Test
    fun thresholdValidation_rejectsMalformedNonZeroNegativeDuplicateOrDecreasing() {
        val valid = LevelProgressionEngine.generateDefaultThresholds()

        // Wrong size
        assertTrue(LevelProgressionEngine.validateThresholds(valid.take(50)).isFailure)

        // Non-zero Level 1
        val badL1 = valid.toMutableList().apply { this[0] = 10L }
        assertTrue(LevelProgressionEngine.validateThresholds(badL1).isFailure)

        // Duplicate adjacent thresholds
        val dup = valid.toMutableList().apply { this[5] = this[4] }
        assertTrue(LevelProgressionEngine.validateThresholds(dup).isFailure)

        // Decreasing thresholds
        val dec = valid.toMutableList().apply { this[10] = this[9] - 1L }
        assertTrue(LevelProgressionEngine.validateThresholds(dec).isFailure)

        // Negative threshold
        val neg = valid.toMutableList().apply { this[1] = -50L }
        assertTrue(LevelProgressionEngine.validateThresholds(neg).isFailure)
    }

    @Test
    fun progressCalculation_exactBoundariesAndMaxLevelCap() {
        val t = LevelProgressionEngine.generateDefaultThresholds()

        val l1 = LevelProgressionEngine.calculateProgress(0L, t)
        assertEquals(1, l1.level)
        assertEquals(100L, l1.remainingCoinsToNext)
        assertEquals(0f, l1.progressFraction, 0.001f)
        assertFalse(l1.isMaxLevel)

        val midL1 = LevelProgressionEngine.calculateProgress(50L, t)
        assertEquals(1, midL1.level)
        assertEquals(50L, midL1.remainingCoinsToNext)
        assertEquals(0.5f, midL1.progressFraction, 0.001f)

        val exactL10 = LevelProgressionEngine.calculateProgress(8_100L, t)
        assertEquals(10, exactL10.level)
        assertEquals(10_000L, exactL10.nextLevelThreshold)
        assertEquals(1_900L, exactL10.remainingCoinsToNext)

        // Cap strictly at Level 100 even with huge gifting totals
        val maxCap = LevelProgressionEngine.calculateProgress(9_999_999L, t)
        assertEquals(MAX_USER_LEVEL, maxCap.level)
        assertTrue(maxCap.isMaxLevel)
        assertNull(maxCap.nextLevelThreshold)
        assertEquals(0L, maxCap.remainingCoinsToNext)
        assertEquals(1f, maxCap.progressFraction, 0.001f)
    }

    @Test
    fun giftProgression_onlyCompletedGiftSentCounts_allOtherEventsRejected() {
        val t = LevelProgressionEngine.generateDefaultThresholds()

        // 1. Verified completed gift_sent advances level (multi-level jump L1 -> L5 on 1,600 coins)
        val ok = LevelProgressionEngine.applyVerifiedGiftEvent(
            currentTotalGiftedCoins = 0L,
            processedTxIds = emptySet(),
            txId = "tx_1",
            eventType = "gift_sent",
            status = "completed",
            coinsSpent = 1_600L,
            thresholds = t
        )
        assertTrue(ok.accepted)
        assertEquals(1, ok.previousLevel)
        assertEquals(5, ok.newLevel)
        assertTrue(ok.leveledUp)
        assertEquals(1_600L, ok.newTotalGiftedCoins)
        assertTrue("tx_1" in ok.processedTxIds)

        // 2. Duplicate retry of tx_1 MUST be rejected (zero double-counting!)
        val dup = LevelProgressionEngine.applyVerifiedGiftEvent(
            currentTotalGiftedCoins = ok.newTotalGiftedCoins,
            processedTxIds = ok.processedTxIds,
            txId = "tx_1",
            eventType = "gift_sent",
            status = "completed",
            coinsSpent = 1_600L,
            thresholds = t
        )
        assertFalse(dup.accepted)
        assertEquals(1_600L, dup.newTotalGiftedCoins)

        // 3. Receiver gift_received, coin_topup, withdrawal, point_exchange MUST be rejected
        listOf("gift_received", "coin_topup", "withdrawal", "point_exchange", "vip_purchase").forEach { forbiddenType ->
            val rej = LevelProgressionEngine.applyVerifiedGiftEvent(
                currentTotalGiftedCoins = ok.newTotalGiftedCoins,
                processedTxIds = ok.processedTxIds,
                txId = "tx_$forbiddenType",
                eventType = forbiddenType,
                status = "completed",
                coinsSpent = 50_000L,
                thresholds = t
            )
            assertFalse("Type $forbiddenType must be rejected", rej.accepted)
            assertEquals(1_600L, rej.newTotalGiftedCoins)
        }

        // 4. Failed / pending status MUST be rejected
        listOf("failed", "pending", "cancelled").forEach { badStatus ->
            val rej = LevelProgressionEngine.applyVerifiedGiftEvent(
                currentTotalGiftedCoins = ok.newTotalGiftedCoins,
                processedTxIds = ok.processedTxIds,
                txId = "tx_$badStatus",
                eventType = "gift_sent",
                status = badStatus,
                coinsSpent = 5_000L,
                thresholds = t
            )
            assertFalse("Status $badStatus must be rejected", rej.accepted)
        }

        // 5. Verified refund reverses previously counted tx_1 cleanly
        val refunded = LevelProgressionEngine.applyVerifiedGiftEvent(
            currentTotalGiftedCoins = ok.newTotalGiftedCoins,
            processedTxIds = ok.processedTxIds,
            txId = "tx_1",
            eventType = "gift_sent",
            status = "refunded",
            coinsSpent = 1_600L,
            thresholds = t
        )
        assertTrue(refunded.accepted)
        assertEquals(0L, refunded.newTotalGiftedCoins)
        assertEquals(1, refunded.newLevel)
        assertFalse("tx_1" in refunded.processedTxIds)
    }

    @Test
    fun ceoThresholdEdit_impactPreviewAndJsonExportImportRoundtrip() {
        val oldT = LevelProgressionEngine.generateDefaultThresholds(100L)
        val easierT = LevelProgressionEngine.generateDefaultThresholds(50L)

        // Impact preview on sample users
        val preview = LevelProgressionEngine.previewThresholdImpact(
            userGiftedTotals = listOf(0L, 500L, 10_000L, 1_000_000L),
            oldThresholds = oldT,
            newThresholds = easierT
        )
        assertEquals(4, preview.totalUsersEvaluated)
        assertTrue(preview.usersLevelIncreased >= 2)
        assertEquals(0, preview.usersLevelDecreased)

        // JSON export/import roundtrip
        val cfg = LevelConfig(
            version = 4,
            curveMultiplier = 50L,
            thresholds = easierT,
            levelRewardsEnabled = true,
            levelRewardNotes = mapOf("10" to "Custom Badge Frame"),
            customBadgeUrls = mapOf("100" to "https://storage.googleapis.com/lala/lv100.webp"),
            changeNote = "Holiday 2x faster curve"
        )
        val json = LevelProgressionEngine.exportConfigJson(cfg)
        val imported = LevelProgressionEngine.importConfigJson(json)
        assertTrue(imported.isSuccess)
        val parsed = imported.getOrThrow()
        assertEquals(4, parsed.version)
        assertEquals(50L, parsed.curveMultiplier)
        assertEquals(easierT, parsed.thresholds)
        assertTrue(parsed.levelRewardsEnabled)
        assertEquals("https://storage.googleapis.com/lala/lv100.webp", parsed.customBadgeUrls["100"])
    }

    @Test
    fun hundredUniqueBadges_allLevelsMappedToDistinctTitlesAndTiers() {
        val titles = (1..100).map { LevelProgressionEngine.badgeTitleForLevel(it) }
        assertEquals(100, titles.toSet().size)
        assertEquals(LevelBadgeTier.BRONZE_SILVER, LevelProgressionEngine.badgeTierForLevel(1))
        assertEquals(LevelBadgeTier.GOLD, LevelProgressionEngine.badgeTierForLevel(25))
        assertEquals(LevelBadgeTier.PLATINUM, LevelProgressionEngine.badgeTierForLevel(45))
        assertEquals(LevelBadgeTier.DIAMOND, LevelProgressionEngine.badgeTierForLevel(75))
        assertEquals(LevelBadgeTier.LEGENDARY, LevelProgressionEngine.badgeTierForLevel(95))
        assertEquals(LevelBadgeTier.SIGNATURE_100, LevelProgressionEngine.badgeTierForLevel(100))
    }

    @Test
    fun paidVipSystem_strictlySeparateFromUserLevel_andComputesExpiryAccurately() {
        val tiers = VipEngine.defaultTiers()
        assertEquals(10, tiers.size)
        assertEquals(1, tiers.first().tier)
        assertEquals(10, tiers.last().tier)

        val now = 1_700_000_000_000L
        val exp30 = VipEngine.computeNewExpiryMillis(null, targetTier = 3, durationDays = 30, nowMillis = now)
        val activeMember = VipMembership(userId = "u1", tier = 3, tierName = "VIP 3", activatedAtMillis = now, expiresAtMillis = exp30)

        assertTrue(VipEngine.isActive(activeMember, now + 1000L))
        assertEquals(3, VipEngine.effectiveVipTier(activeMember, now + 1000L))
        assertEquals(30, VipEngine.remainingDays(activeMember, now + 1000L))

        // Renewal stacks onto existing remaining days
        val renewedExp = VipEngine.computeNewExpiryMillis(activeMember, targetTier = 3, durationDays = 30, nowMillis = now + 86_400_000L)
        assertEquals(exp30 + 30L * 86_400_000L, renewedExp)

        // Expired VIP returns effective tier 0
        assertFalse(VipEngine.isActive(activeMember, exp30 + 1L))
        assertEquals(0, VipEngine.effectiveVipTier(activeMember, exp30 + 1L))
        assertEquals(0, VipEngine.remainingDays(activeMember, exp30 + 1L))
    }

    @Test
    fun hostLevelAndAgencyRanking_independentFromUserLevelAndVip() {
        val starterHost = HostAndAgencyRankingEngine.computeHostLevel(0L, 0, 0)
        assertEquals(1, starterHost.hostLevel)

        val proHost = HostAndAgencyRankingEngine.computeHostLevel(totalPointsEarned = 1_500_000L, liveSessions = 80, workingHours = 120)
        assertTrue(proHost.hostLevel in 20..50)

        val starterAgency = HostAndAgencyRankingEngine.computeAgencyRank(activeHostsCount = 1, accumulatedEarnings = 10_000L)
        assertEquals("D", starterAgency.tier)

        val royalAgency = HostAndAgencyRankingEngine.computeAgencyRank(activeHostsCount = 120, accumulatedEarnings = 45_000_000L)
        assertEquals("ROYAL", royalAgency.tier)
    }
}

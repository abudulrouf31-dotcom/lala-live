package com.example

import com.example.data.SocialEconomyCatalogs
import com.example.data.UserProfile
import com.example.data.WalletEconomyCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive Phase 1 verification tests for LA LA LIVE wallet calculations,
 * gifting & agency commission splits, anti-duplicate deterministic IDs,
 * cover/avatar URI preservation, and branding cleanup.
 */
class WalletEconomyTest {

    @Test
    fun `authoritative wallet balances never double-count ledger rows`() {
        val profile = UserProfile(
            userId = "u_1",
            coinsBalance = 12_500,
            pointsBalance = 3_400,
            rewardPointsBalance = 1_600
        )
        // Authoritative coins strictly equals profile.coinsBalance (no ledger sum added on top)
        assertEquals(12_500L, WalletEconomyCalculator.authoritativeCoins(profile))
        // Authoritative points strictly equals pointsBalance + rewardPointsBalance
        assertEquals(5_000, WalletEconomyCalculator.authoritativePoints(profile))

        // Negative or null profiles clamp cleanly to 0
        assertEquals(0L, WalletEconomyCalculator.authoritativeCoins(null))
        assertEquals(0, WalletEconomyCalculator.authoritativePoints(null))
        assertEquals(0L, WalletEconomyCalculator.authoritativeCoins(UserProfile(coinsBalance = -500L)))
        assertEquals(0, WalletEconomyCalculator.authoritativePoints(UserProfile(pointsBalance = -10, rewardPointsBalance = -20)))
    }

    @Test
    fun `gift split computes exact 70-30 host-platform split and separate 4 percent agency commission`() {
        val result = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 20_000,
            unitCoinCost = 1_000,
            quantity = 10,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 4,
            agencyActiveAndApproved = true
        )
        assertTrue(result.isSuccess)
        val split = result.getOrThrow()
        assertEquals(10, split.quantity)
        assertEquals(10_000, split.totalCoins)
        assertEquals(10_000L, split.senderBalanceAfter)
        // Host gets full 70% (7,000 pts), never reduced by agency commission
        assertEquals(7_000, split.receiverRewardPoints)
        // Platform share is 30% (3,000 coins)
        assertEquals(3_000, split.platformShareCoins)
        // Active approved agency receives separate 4% of 70% host receiving amount (7,000 * 4% = 280 pts)
        assertEquals(4, split.agencyCommissionRate)
        assertEquals(280, split.agencyCommissionPoints)
    }

    @Test
    fun `inactive or unapproved agency receives zero commission`() {
        val result = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 5_000,
            unitCoinCost = 500,
            quantity = 2,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 8,
            agencyActiveAndApproved = false
        ).getOrThrow()

        assertEquals(1_000, result.totalCoins)
        assertEquals(4_000L, result.senderBalanceAfter)
        assertEquals(700, result.receiverRewardPoints)
        assertEquals(300, result.platformShareCoins)
        assertEquals(0, result.agencyCommissionRate)
        assertEquals(0, result.agencyCommissionPoints)
    }

    @Test
    fun `gift split rejects insufficient balance, invalid cost, and overflow`() {
        val insufficient = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 99,
            unitCoinCost = 100,
            quantity = 1,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 4,
            agencyActiveAndApproved = false
        )
        assertTrue(insufficient.isFailure)

        val zeroCost = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 5_000,
            unitCoinCost = 0,
            quantity = 1,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 4,
            agencyActiveAndApproved = false
        )
        assertTrue(zeroCost.isFailure)

        val overflow = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = Int.MAX_VALUE,
            unitCoinCost = 10_000_000,
            quantity = 500,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 4,
            agencyActiveAndApproved = false
        )
        assertTrue(overflow.isFailure)
    }

    @Test
    fun `points debit draws from rewardPointsBalance first then pointsBalance and blocks negative or below minimum`() {
        val debit = WalletEconomyCalculator.computePointsDebit(
            pointsBalance = 2_000,
            rewardPointsBalance = 600,
            debitAmount = 1_000,
            minimumAllowed = 500
        ).getOrThrow()

        assertEquals(1_000, debit.amountDebited)
        assertEquals(0, debit.newRewardPointsBalance)
        assertEquals(1_600, debit.newPointsBalance)
        assertEquals(1_600, debit.totalRemainingPoints)

        // Below minimum rejected
        val belowMin = WalletEconomyCalculator.computePointsDebit(
            pointsBalance = 2_000,
            rewardPointsBalance = 600,
            debitAmount = 400,
            minimumAllowed = 500
        )
        assertTrue(belowMin.isFailure)

        // Insufficient total points rejected
        val insufficient = WalletEconomyCalculator.computePointsDebit(
            pointsBalance = 400,
            rewardPointsBalance = 300,
            debitAmount = 1_000,
            minimumAllowed = 500
        )
        assertTrue(insufficient.isFailure)
    }

    @Test
    fun `points to coins conversion respects rate and caps at 100 percent anti-inflation ceiling`() {
        val conv = WalletEconomyCalculator.computePointsToCoinsConversion(
            coinsBalance = 500,
            pointsBalance = 1_000,
            rewardPointsBalance = 1_000,
            pointsToConvert = 1_500,
            conversionRatePercent = 80
        ).getOrThrow()

        assertEquals(1_500, conv.pointsConverted)
        assertEquals(1_200, conv.coinsGained)
        assertEquals(1_700L, conv.newCoinsBalance)
        assertEquals(0, conv.newRewardPointsBalance)
        assertEquals(500, conv.newPointsBalance)

        // Attempted rate > 100% is clamped to 100% (never mints more coins than points spent)
        val capped = WalletEconomyCalculator.computePointsToCoinsConversion(
            coinsBalance = 0,
            pointsBalance = 500,
            rewardPointsBalance = 0,
            pointsToConvert = 500,
            conversionRatePercent = 250
        ).getOrThrow()
        assertEquals(500, capped.coinsGained)
        assertEquals(500L, capped.newCoinsBalance)
    }

    @Test
    fun `deterministic ledger IDs prevent duplicate mission, promo, and store transactions`() {
        val id1 = WalletEconomyCalculator.deterministicLedgerId("mission", "daily_login_1")
        val id2 = WalletEconomyCalculator.deterministicLedgerId("mission", "  daily_login_1 ")
        assertEquals(id1, id2)
        assertEquals("mission_DAILY_LOGIN_1", id1)

        val promo1 = WalletEconomyCalculator.deterministicLedgerId("redeem", "lalalive")
        val promo2 = WalletEconomyCalculator.deterministicLedgerId("redeem", "LALALIVE")
        assertEquals(promo1, promo2)
    }

    @Test
    fun `cover and avatar URI sanitization preserves full Base64 data URIs without 2000-char truncation`() {
        val largeBase64Cover = "data:image/jpeg;base64," + "A".repeat(150_000)
        val sanitized = WalletEconomyCalculator.sanitizeMediaUri(largeBase64Cover)
        assertNotNull(sanitized)
        assertEquals(largeBase64Cover.length, sanitized!!.length)

        // Still caps safely at Firestore document limit ceiling (248,000 chars)
        val oversized = "data:image/jpeg;base64," + "B".repeat(300_000)
        assertEquals(WalletEconomyCalculator.MAX_MEDIA_URI_LENGTH, WalletEconomyCalculator.sanitizeMediaUri(oversized)!!.length)

        // Blank or null returns null
        assertNull(WalletEconomyCalculator.sanitizeMediaUri("   "))
        assertNull(WalletEconomyCalculator.sanitizeMediaUri(null))
    }

    @Test
    fun `gift catalog contains zero residual Rouf branding`() {
        val offending = SocialEconomyCatalogs.defaultGiftCatalog.filter { item ->
            item.name.contains("rouf", ignoreCase = true) ||
                item.effectLabel?.contains("rouf", ignoreCase = true) == true
        }
        assertTrue("Found legacy Rouf branding in gifts: $offending", offending.isEmpty())
        assertFalse(SocialEconomyCatalogs.defaultGiftCatalog.isEmpty())
    }
}

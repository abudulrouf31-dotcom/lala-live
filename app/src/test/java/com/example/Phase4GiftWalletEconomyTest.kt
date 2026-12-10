package com.example

import com.example.data.GiftCatalogItem
import com.example.data.GiftCenterItem
import com.example.data.SocialEconomyCatalogs
import com.example.data.WalletEconomyCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

class Phase4GiftWalletEconomyTest {

    @Test
    fun successfulGift_default70_30Split_conserves100Percent() {
        val result = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 5_000L,
            unitCoinCost = 1_000,
            quantity = 2,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 0,
            agencyActiveAndApproved = false
        ).getOrThrow()

        assertEquals(2, result.quantity)
        assertEquals(2_000, result.totalCoins)
        assertEquals(3_000L, result.senderBalanceAfter)
        assertEquals(1_400, result.receiverRewardPoints) // 70% host diamonds
        assertEquals(600, result.platformShareCoins)     // 30% platform commission
        assertEquals(result.totalCoins, result.receiverRewardPoints + result.platformShareCoins)
    }

    @Test
    fun successfulGift_oddAndSingleCoinEdgeCases_alwaysConserve100Percent() {
        // 199 coins at 70/30 -> floor(199 * 70 / 100) = 139 host, 60 platform (139 + 60 = 199)
        val oddRes = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 500L,
            unitCoinCost = 199,
            quantity = 1,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 0,
            agencyActiveAndApproved = false
        ).getOrThrow()
        assertEquals(139, oddRes.receiverRewardPoints)
        assertEquals(60, oddRes.platformShareCoins)
        assertEquals(199, oddRes.receiverRewardPoints + oddRes.platformShareCoins)

        // 1-coin edge case -> min 1 diamond to host, 0 platform -> 1 + 0 = 1 (exact parity with firestore.rules)
        val oneCoinRes = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 1L,
            unitCoinCost = 1,
            quantity = 1,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 0,
            agencyActiveAndApproved = false
        ).getOrThrow()
        assertEquals(0L, oneCoinRes.senderBalanceAfter)
        assertEquals(1, oneCoinRes.receiverRewardPoints)
        assertEquals(0, oneCoinRes.platformShareCoins)
        assertEquals(1, oneCoinRes.receiverRewardPoints + oneCoinRes.platformShareCoins)
    }

    @Test
    fun configurableAdminSplitPercentages_recomputeAccurately() {
        val res6040 = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 10_000L,
            unitCoinCost = 500,
            quantity = 2,
            receiverRewardPercent = 60,
            platformSharePercent = 40,
            agencyCommissionRatePercent = 0,
            agencyActiveAndApproved = false
        ).getOrThrow()
        assertEquals(1_000, res6040.totalCoins)
        assertEquals(600, res6040.receiverRewardPoints)
        assertEquals(400, res6040.platformShareCoins)

        val res8020 = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 10_000L,
            unitCoinCost = 500,
            quantity = 2,
            receiverRewardPercent = 80,
            platformSharePercent = 20,
            agencyCommissionRatePercent = 0,
            agencyActiveAndApproved = false
        ).getOrThrow()
        assertEquals(800, res8020.receiverRewardPoints)
        assertEquals(200, res8020.platformShareCoins)
    }

    @Test
    fun failedGift_insufficientCoins_andNegativeBalance_areStrictlyRejected() {
        val insufficient = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 49L,
            unitCoinCost = 50,
            quantity = 1,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 0,
            agencyActiveAndApproved = false
        )
        assertTrue(insufficient.isFailure)
        assertTrue(insufficient.exceptionOrNull()?.message.orEmpty().contains("Insufficient coins"))

        val negativeBalance = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = -100L,
            unitCoinCost = 10,
            quantity = 1,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 0,
            agencyActiveAndApproved = false
        )
        assertTrue(negativeBalance.isFailure)
    }

    @Test
    fun failedGift_invalidPriceOrQuantity_isRejected() {
        val zeroPrice = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 1_000L,
            unitCoinCost = 0,
            quantity = 1,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 0,
            agencyActiveAndApproved = false
        )
        assertTrue(zeroPrice.isFailure)

        val negativePrice = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 1_000L,
            unitCoinCost = -50,
            quantity = 1,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 0,
            agencyActiveAndApproved = false
        )
        assertTrue(negativePrice.isFailure)

        val zeroQty = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 1_000L,
            unitCoinCost = 50,
            quantity = 0,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 0,
            agencyActiveAndApproved = false
        )
        assertTrue(zeroQty.isFailure)

        val excessiveQty = WalletEconomyCalculator.computeGiftSplit(
            senderCoinsBalance = 1_000_000L,
            unitCoinCost = 50,
            quantity = 1_000,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 0,
            agencyActiveAndApproved = false
        )
        assertTrue(excessiveQty.isFailure)
    }

    @Test
    fun authoritativeGiftCatalogResolution_neverTrustsFrontendPrice() {
        // Server catalog has Rose at 500 coins; frontend tampered price is completely ignored
        val serverDoc = GiftCenterItem(
            id = "gc_hot_rose",
            name = "Red Rose",
            category = "Hot",
            coinCost = 500,
            emoji = "🌹",
            enabled = true
        )
        val resolved = WalletEconomyCalculator.resolveAuthoritativeGiftItem(
            requestedGiftId = "gc_hot_rose",
            serverCatalogItem = serverDoc
        ).getOrThrow()
        assertEquals(500, resolved.coinCost)

        // Disabled server gift is strictly rejected
        val disabledRes = WalletEconomyCalculator.resolveAuthoritativeGiftItem(
            requestedGiftId = "gc_hot_rose",
            serverCatalogItem = serverDoc.copy(enabled = false)
        )
        assertTrue(disabledRes.isFailure)

        // Unknown gift ID not in server or canonical catalog is rejected
        val unknownRes = WalletEconomyCalculator.resolveAuthoritativeGiftItem(
            requestedGiftId = "gc_forged_1coin_gift",
            serverCatalogItem = null
        )
        assertTrue(unknownRes.isFailure)

        // Built-in canonical catalog fallback works when Firestore catalog is not seeded yet
        val defaultRose = SocialEconomyCatalogs.defaultGiftCatalog.first { it.id == "gc_hot_rose" }
        val fallbackRes = WalletEconomyCalculator.resolveAuthoritativeGiftItem(
            requestedGiftId = "gc_hot_rose",
            serverCatalogItem = null
        ).getOrThrow()
        assertEquals(defaultRose.coinCost, fallbackRes.coinCost)

        // Legacy live room gift catalog fallback works cleanly
        val legacyRes = WalletEconomyCalculator.resolveAuthoritativeGiftItem(
            requestedGiftId = "g_crown",
            serverCatalogItem = null,
            canonicalFallbackCatalog = emptyList(),
            legacyFallbackCatalog = listOf(GiftCatalogItem("g_crown", "Royal Crown", "Privilege", 999, "👑"))
        ).getOrThrow()
        assertEquals(999, legacyRes.coinCost)
    }

    @Test
    fun repeatedAndInterruptedTransactions_preventDuplicateDeductionOrDoubleCredit() {
        // Simulated atomic ledger mimicking Firestore transaction + idempotency marker
        var senderCoins = 1_000L
        var hostDiamonds = 0L
        var platformCommission = 0L
        val processedTxIds = mutableSetOf<String>()
        val inFlightLock = AtomicBoolean(false)

        fun executeAtomicGift(txId: String, unitCost: Int, qty: Int, simulateNetworkInterruptBeforeCommit: Boolean = false): Result<Unit> {
            if (!inFlightLock.compareAndSet(false, true)) {
                return Result.failure(IllegalStateException("Concurrent duplicate send blocked"))
            }
            return try {
                if (txId in processedTxIds) {
                    return Result.failure(WalletEconomyCalculator.DuplicateGiftTransactionException(txId))
                }
                val split = WalletEconomyCalculator.computeGiftSplit(
                    senderCoinsBalance = senderCoins,
                    unitCoinCost = unitCost,
                    quantity = qty,
                    receiverRewardPercent = 70,
                    platformSharePercent = 30,
                    agencyCommissionRatePercent = 0,
                    agencyActiveAndApproved = false
                ).getOrElse { return Result.failure(it) }
                if (simulateNetworkInterruptBeforeCommit) {
                    // Interrupted before commit -> NO balances mutated, NO txId recorded!
                    return Result.failure(IllegalStateException("Network interrupted"))
                }
                senderCoins = split.senderBalanceAfter
                hostDiamonds += split.receiverRewardPoints
                platformCommission += split.platformShareCoins
                processedTxIds.add(txId)
                Result.success(Unit)
            } finally {
                inFlightLock.set(false)
            }
        }

        // 1. Interrupted transaction leaves balances completely untouched
        val interrupted = executeAtomicGift("gtx_retry_01", 200, 1, simulateNetworkInterruptBeforeCommit = true)
        assertTrue(interrupted.isFailure)
        assertEquals(1_000L, senderCoins)
        assertEquals(0L, hostDiamonds)
        assertEquals(0L, platformCommission)

        // 2. Retry with same txId succeeds cleanly once
        val retrySuccess = executeAtomicGift("gtx_retry_01", 200, 1, simulateNetworkInterruptBeforeCommit = false)
        assertTrue(retrySuccess.isSuccess)
        assertEquals(800L, senderCoins)
        assertEquals(140L, hostDiamonds)
        assertEquals(60L, platformCommission)

        // 3. Repeated/duplicate replay with same txId is rejected with zero double-deduction or double-credit
        val duplicateReplay = executeAtomicGift("gtx_retry_01", 200, 1, simulateNetworkInterruptBeforeCommit = false)
        assertTrue(duplicateReplay.isFailure)
        assertTrue(duplicateReplay.exceptionOrNull() is WalletEconomyCalculator.DuplicateGiftTransactionException)
        assertEquals(800L, senderCoins)
        assertEquals(140L, hostDiamonds)
        assertEquals(60L, platformCommission)

        // 4. Subsequent distinct gift deducts accurately until insufficient
        val secondGift = executeAtomicGift("gtx_02", 800, 1)
        assertTrue(secondGift.isSuccess)
        assertEquals(0L, senderCoins)
        assertEquals(700L, hostDiamonds)
        assertEquals(300L, platformCommission)

        val thirdGiftFails = executeAtomicGift("gtx_03", 10, 1)
        assertFalse(thirdGiftFails.isSuccess)
        assertEquals(0L, senderCoins) // Never negative!
    }
}

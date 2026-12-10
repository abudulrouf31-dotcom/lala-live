package com.example

import com.example.data.*
import com.example.data.commission.MonthlyCommissionEngine
import org.junit.Assert.*
import org.junit.Test

/**
 * Comprehensive verification suite for the LALA LIVE Complete Coin, Gift, Diamond & Withdrawal
 * Economy System Upgrade covering all financial invariants, 64-bit numeric safety, unlimited
 * CEO/Admin coin controls, lockstep anti-double-spend exchange, 70/30 splits, separate 4%-20%
 * monthly agency commission, Coin Seller stock, and unified immutable coinEconomyLedger payloads.
 */
class CoinEconomySystemTest {

    @Test
    fun test01_adminUnlimitedCoinCreditDeductAndOverflowProtection() {
        // Admin / CEO can credit billions (crores+) with zero artificial hard cap
        val bigCredit = WalletEconomyCalculator.computeAdminCoinAdjustment(
            currentCoinsBalance = 250_000L,
            amountCoins = 5_000_000_000L,
            direction = "add"
        ).getOrThrow()
        assertEquals(250_000L, bigCredit.previousBalance)
        assertEquals(5_000_250_000L, bigCredit.newBalance)
        assertEquals(5_000_000_000L, bigCredit.amountCoins)
        assertEquals("add", bigCredit.direction)

        // Deduction succeeds cleanly when balance is sufficient
        val deduct = WalletEconomyCalculator.computeAdminCoinAdjustment(
            currentCoinsBalance = bigCredit.newBalance,
            amountCoins = 1_500_000_000L,
            direction = "deduct"
        ).getOrThrow()
        assertEquals(3_500_250_000L, deduct.newBalance)

        // Insufficient balance deduction rejected
        val overDeduct = WalletEconomyCalculator.computeAdminCoinAdjustment(
            currentCoinsBalance = 1_000L,
            amountCoins = 1_001L,
            direction = "deduct"
        )
        assertTrue(overDeduct.isFailure)

        // 64-bit overflow guard blocks exceeding SAFE_MAX_LEDGER_BALANCE
        val overflow = WalletEconomyCalculator.computeAdminCoinAdjustment(
            currentCoinsBalance = WalletEconomyCalculator.SAFE_MAX_LEDGER_BALANCE - 10L,
            amountCoins = 100L,
            direction = "add"
        )
        assertTrue(overflow.isFailure)

        // Zero or negative amount rejected
        assertTrue(WalletEconomyCalculator.computeAdminCoinAdjustment(1_000L, 0L, "add").isFailure)
        assertTrue(WalletEconomyCalculator.computeAdminCoinAdjustment(1_000L, -50L, "add").isFailure)

        // Default staff coin limits have no unnecessary hard cap (0L = Unlimited)
        assertEquals(0L, StaffRoleType.CEO.defaultCoinLimit)
        assertEquals(0L, StaffRoleType.MAIN_ADMIN.defaultCoinLimit)
        assertEquals(0L, StaffRoleType.FINANCE_ADMIN.defaultCoinLimit)
    }

    @Test
    fun test02_userToUserDirectCoinTransferExact70_30Split() {
        val split = MonthlyCommissionEngine.computeDirectSendSplit(
            coinsSent = 10_000_000L,
            receiverPercent = 70,
            platformPercent = 30
        )
        assertEquals(10_000_000L, split.coinsSent)
        assertEquals(7_000_000L, split.receiverWithdrawalPoints)
        assertEquals(3_000_000L, split.platformShareCoins)
        assertEquals(70, split.receiverPercent)
        assertEquals(30, split.platformPercent)
    }

    @Test
    fun test03_livePkPartyMomentsGiftSend64BitAnd70_30HostDiamondSplit() {
        val giftSplit = WalletEconomyCalculator.computeGiftSplitLong(
            senderCoinsBalance = 2_000_000_000L,
            unitCoinCost = 500_000L,
            quantity = 100,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyCommissionRatePercent = 16,
            agencyActiveAndApproved = true
        ).getOrThrow()

        assertEquals(50_000_000L, giftSplit.totalCoins)
        assertEquals(1_950_000_000L, giftSplit.senderBalanceAfter)
        // Host gets FULL 70% = 35,000,000 diamonds (NEVER reduced by agency commission)
        assertEquals(35_000_000L, giftSplit.receiverRewardDiamonds)
        // Platform share = 30% = 15,000,000 coins
        assertEquals(15_000_000L, giftSplit.platformShareCoins)
        // Agency gets separate 16% of 70% Host Receiving Amount (35,000,000 * 16% = 5,600,000)
        assertEquals(16, giftSplit.agencyCommissionRate)
        assertEquals(5_600_000L, giftSplit.agencyCommissionPoints)

        // 64-bit settlement engine parity check
        val settlement = CeoAdminEconomyEngine.computeGiftDiamondSettlementLong(
            txId = "gtx_64bit_001",
            senderUid = "u_sender",
            senderCoinsBalance = 2_000_000_000L,
            receiverUid = "u_host",
            receiverWithdrawalDiamonds = 100_000_000L,
            receiverRewardPoints = 100_000_000L,
            coinsSpent = 50_000_000L,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyActive = true,
            agencyCommissionPercent = 16
        ).getOrThrow()
        assertEquals(35_000_000L, settlement.diamondsAwarded)
        assertEquals(135_000_000L, settlement.receiverWithdrawalDiamondsAfter)
        assertEquals(135_000_000L, settlement.receiverRewardPointsAfter)
        assertEquals(5_600_000L, settlement.agencyCommissionCoins)
    }

    @Test
    fun test04_separateMonthlyAgencyCommissionTiers4To20PercentPreserved() {
        val t4 = MonthlyCommissionEngine.calculateAgencyMonthlyCommission(eligibleCoins = 500_000L)
        assertEquals(4, t4.resolvedTier.currentTier.ratePercent)
        assertEquals(20_000L, t4.grossCommission)

        val t8 = MonthlyCommissionEngine.calculateAgencyMonthlyCommission(eligibleCoins = 2_000_000L)
        assertEquals(8, t8.resolvedTier.currentTier.ratePercent)
        assertEquals(160_000L, t8.grossCommission)

        val t12 = MonthlyCommissionEngine.calculateAgencyMonthlyCommission(eligibleCoins = 5_000_000L)
        assertEquals(12, t12.resolvedTier.currentTier.ratePercent)
        assertEquals(600_000L, t12.grossCommission)

        val t16 = MonthlyCommissionEngine.calculateAgencyMonthlyCommission(eligibleCoins = 20_000_000L)
        assertEquals(16, t16.resolvedTier.currentTier.ratePercent)
        assertEquals(3_200_000L, t16.grossCommission)

        val t20 = MonthlyCommissionEngine.calculateAgencyMonthlyCommission(eligibleCoins = 100_000_000L)
        assertEquals(20, t20.resolvedTier.currentTier.ratePercent)
        assertEquals(20_000_000L, t20.grossCommission)
    }

    @Test
    fun test05_lockstepPointsAndDiamondsExchangeEliminatesDoubleSpend() {
        // Host has 10,000 withdrawalDiamonds (mirroring rewardPointsBalance = 10,000) and 2,000 pointsBalance
        val conv = WalletEconomyCalculator.computePointsToCoinsConversionLong(
            coinsBalance = 500L,
            pointsBalance = 2_000L,
            rewardPointsBalance = 10_000L,
            withdrawalDiamonds = 10_000L,
            pointsToConvert = 7_000L,
            conversionRatePercent = 100
        ).getOrThrow()

        // CRITICAL ANTI-DOUBLE-SPEND: BOTH withdrawalDiamonds AND rewardPointsBalance drop in lockstep from 10,000 -> 3,000!
        assertEquals(7_000L, conv.pointsConverted)
        assertEquals(7_000L, conv.coinsGained)
        assertEquals(7_500L, conv.newCoinsBalance)
        assertEquals(3_000L, conv.newWithdrawalDiamonds)
        assertEquals(3_000L, conv.newRewardPointsBalance)
        assertEquals(2_000L, conv.newPointsBalance)

        // Attempting to withdraw more than remaining 5,000 (3,000 diamonds + 2,000 points) MUST fail
        val secondAttempt = WalletEconomyCalculator.computePointsDebitLong(
            pointsBalance = conv.newPointsBalance,
            rewardPointsBalance = conv.newRewardPointsBalance,
            withdrawalDiamonds = conv.newWithdrawalDiamonds,
            debitAmount = 6_000L,
            minimumAllowed = 1_000L
        )
        assertTrue(secondAttempt.isFailure)

        // Authoritative points balance matches exact remaining total (5,000L)
        val updatedProfile = UserProfile(
            userId = "host_1",
            coinsBalance = conv.newCoinsBalance,
            pointsBalance = conv.newPointsBalance,
            rewardPointsBalance = conv.newRewardPointsBalance,
            withdrawalDiamonds = conv.newWithdrawalDiamonds
        )
        assertEquals(5_000L, WalletEconomyCalculator.authoritativePointsLong(updatedProfile))
    }

    @Test
    fun test06_withdrawalDebitAndLockstepBalanceTracking() {
        val debit = WalletEconomyCalculator.computePointsDebitLong(
            pointsBalance = 1_000L,
            rewardPointsBalance = 8_000L,
            withdrawalDiamonds = 8_000L,
            debitAmount = 8_500L,
            minimumAllowed = 1_000L
        ).getOrThrow()

        assertEquals(8_500L, debit.amountDebited)
        assertEquals(0L, debit.newWithdrawalDiamonds)
        assertEquals(0L, debit.newRewardPointsBalance)
        assertEquals(500L, debit.newPointsBalance)
        assertEquals(500L, debit.totalRemainingPoints)
    }

    @Test
    fun test07_coinSellerUnlimitedStockAndCustomerTransferGuards() {
        val stockAdd = CeoAdminEconomyEngine.computeInventoryAdjustment(
            currentStock = 1_000_000L,
            amount = 20_000_000_000L,
            direction = "add",
            reason = "CEO bulk stock",
            idempotencyKey = "bulk_01"
        ).getOrThrow()
        assertEquals(20_001_000_000L, stockAdd.newStock)

        val seller = CoinSeller(
            sellerUid = "seller_1",
            sellerCode = "CS-7777",
            displayName = "Official Seller",
            active = true,
            coinBalance = stockAdd.newStock,
            commissionRate = 5
        )
        val customer = UserProfile(userId = "cust_1", lalaId = "990011", displayName = "Customer", coinsBalance = 500L)
        val sale = CeoAdminEconomyEngine.computeSellerTransfer(
            seller = seller,
            recipient = customer,
            amount = 1_000_000L,
            idempotencyKey = "sale_01"
        ).getOrThrow()
        assertEquals(20_000_000_000L, sale.sellerStockAfter)
        assertEquals(1_000_500L, sale.recipientCoinsAfter)

        // Self-transfer blocked
        assertTrue(
            CeoAdminEconomyEngine.computeSellerTransfer(
                seller = seller,
                recipient = customer.copy(userId = "seller_1"),
                amount = 1_000L,
                idempotencyKey = "self_01"
            ).isFailure
        )
    }

    @Test
    fun test08_unifiedImmutableEconomyLedgerPayloadAndIdempotency() {
        val payload = WalletEconomyCalculator.buildEconomyLedgerPayload(
            txId = "gtx_live_9001",
            senderUid = "uid_viewer",
            senderName = "Viewer",
            receiverUid = "uid_host",
            receiverName = "Host Star",
            transactionType = "pk_gift",
            coinAmount = 10_000L,
            diamondAmount = 7_000L,
            platformShareCoins = 3_000L,
            agencyCommissionCoins = 1_200L,
            giftId = "gift_crown",
            giftName = "Royal Crown",
            giftQuantity = 2,
            roomId = "room_pk_1",
            previousBalance = 50_000L,
            newBalance = 40_000L,
            currency = "MIXED",
            status = "completed",
            note = "PK Battle Gift",
            createdAtMillis = 1_760_000_000_000L,
            serverTimestampValue = "SERVER_TS"
        )
        assertEquals("gtx_live_9001", payload["id"])
        assertEquals("gtx_live_9001", payload["txId"])
        assertEquals("uid_viewer", payload["senderUid"])
        assertEquals("uid_host", payload["receiverUid"])
        assertEquals("pk_gift", payload["transactionType"])
        assertEquals(10_000L, payload["coinAmount"])
        assertEquals(7_000L, payload["diamondAmount"])
        assertEquals(3_000L, payload["platformShareCoins"])
        assertEquals(1_200L, payload["agencyCommissionCoins"])
        assertEquals(50_000L, payload["previousBalance"])
        assertEquals(40_000L, payload["newBalance"])
        assertEquals("MIXED", payload["currency"])
        assertEquals("completed", payload["status"])

        // Deterministic idempotency IDs remain stable across retries
        val idA = WalletEconomyCalculator.deterministicLedgerId("admin_credit", "req_42")
        val idB = WalletEconomyCalculator.deterministicLedgerId("admin_credit", "  req_42 ")
        assertEquals(idA, idB)
    }
}

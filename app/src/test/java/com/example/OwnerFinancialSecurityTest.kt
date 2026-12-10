package com.example

import com.example.data.AgentProfile
import com.example.data.CEO_ADMIN_EMAIL
import com.example.data.CoinEconomyLedgerEntry
import com.example.data.CoinSeller
import com.example.data.UserProfile
import com.example.data.security.FinancialFreezeMode
import com.example.data.security.FinancialOperationType
import com.example.data.security.FraudInvestigationCategory
import com.example.data.security.FreezeAmountMode
import com.example.data.security.OwnerFinancialSecurityEngine
import com.example.data.security.RecoveryWalletDestination
import com.example.data.security.UnfreezeOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive 22-scenario JVM test suite for LALA LIVE Project 7:
 * Owner Financial Security, Coin/Diamond Freeze, Unfreeze, Recovery, Compatible Transfers,
 * Immutable ID Search, Owner-Only Role Isolation, Non-Revenue Generation & Non-Accusatory Risk Alerts.
 */
class OwnerFinancialSecurityTest {

    private fun sampleUser(
        uid: String = "u_target",
        lalaId: String = "884422",
        coins: Long = 100_000L,
        diamonds: Long = 50_000L,
        frozenCoins: Long = 0L,
        frozenRechargeCoins: Long = 0L,
        frozenDiamonds: Long = 0L,
        frozenWithdrawalDiamonds: Long = 0L,
        freezeMode: String = "none",
        freezeActive: Boolean = false,
        coinFreeze: Boolean = false,
        diamondFreeze: Boolean = false,
        completeFreeze: Boolean = false,
        reason: String = ""
    ) = UserProfile(
        id = uid,
        userId = uid,
        lalaId = lalaId,
        displayName = "Target Creator",
        role = "user",
        accountStatus = "active",
        coinsBalance = coins,
        tradableCoinsBalance = 20_000L,
        withdrawalDiamonds = diamonds,
        rewardPointsBalance = diamonds,
        frozenCoins = frozenCoins,
        frozenRechargeCoins = frozenRechargeCoins,
        frozenDiamonds = frozenDiamonds,
        frozenWithdrawalDiamonds = frozenWithdrawalDiamonds,
        financialFreezeActive = freezeActive,
        financialFreezeMode = freezeMode,
        coinFreezeActive = coinFreeze,
        diamondFreezeActive = diamondFreeze,
        completeFinancialFreeze = completeFreeze,
        financialFreezeReason = reason
    )

    @Test
    fun scenario01_ownerOnlyAuthAndImmutableIdAccountSearch() {
        // Strict Owner-only auth matrix across all 6 roles
        assertTrue(OwnerFinancialSecurityEngine.isVerifiedOwnerAuth(CEO_ADMIN_EMAIL, emailVerified = true))
        assertFalse(OwnerFinancialSecurityEngine.isVerifiedOwnerAuth(CEO_ADMIN_EMAIL, emailVerified = false))
        assertFalse(OwnerFinancialSecurityEngine.isVerifiedOwnerAuth("admin@lalalive.app", emailVerified = true))
        assertFalse(OwnerFinancialSecurityEngine.isVerifiedOwnerAuth("agency@lalalive.app", emailVerified = true))
        assertFalse(OwnerFinancialSecurityEngine.isVerifiedOwnerAuth("agent@lalalive.app", emailVerified = true))
        assertFalse(OwnerFinancialSecurityEngine.isVerifiedOwnerAuth("seller@lalalive.app", emailVerified = true))
        assertFalse(OwnerFinancialSecurityEngine.isVerifiedOwnerAuth("user@lalalive.app", emailVerified = true))

        // Immutable ID search: matches User UID, Lala ID, Coin Seller ID, Agency ID — never displayName alone
        val u1 = sampleUser(uid = "uid_101", lalaId = "555101")
        val u2 = sampleUser(uid = "uid_202", lalaId = "555202")
        val seller = CoinSeller(id = "uid_202", sellerUid = "uid_202", sellerCode = "CS-909", coinBalance = 75_000L, active = true)
        val agency = AgentProfile(id = "uid_101", agentUid = "uid_101", agencyIdCode = "AG-777", inviteCode = "INV777", status = "approved")

        assertNotNull(OwnerFinancialSecurityEngine.resolveFinancialAccount("555101", listOf(u1, u2), listOf(seller), listOf(agency)))
        assertNotNull(OwnerFinancialSecurityEngine.resolveFinancialAccount("CS-909", listOf(u1, u2), listOf(seller), listOf(agency)))
        assertNotNull(OwnerFinancialSecurityEngine.resolveFinancialAccount("AG-777", listOf(u1, u2), listOf(seller), listOf(agency)))
        assertNull(OwnerFinancialSecurityEngine.resolveFinancialAccount("Target Creator", listOf(u1, u2), listOf(seller), listOf(agency)))
    }

    @Test
    fun scenario02_to_06_allFiveFreezeModesAndPartialFreezeGuards() {
        val user = sampleUser(coins = 80_000L, diamonds = 40_000L)

        // Option A: Freeze Recharge Coins
        val pA = OwnerFinancialSecurityEngine.computeFreezePlan(
            user = user,
            freezeMode = FinancialFreezeMode.FREEZE_RECHARGE_COINS,
            amountMode = FreezeAmountMode.ENTIRE_AVAILABLE,
            reason = "Disputed recharge review",
            investigationCategory = FraudInvestigationCategory.UNAUTHORIZED_COIN_TRANSFER
        ).getOrThrow()
        assertEquals(0L, pA.nextAvailableCoins)
        assertEquals(80_000L, pA.nextFrozenCoins)
        assertEquals(80_000L, pA.nextFrozenRechargeCoins)
        assertTrue(pA.nextCoinFreezeActive)
        assertFalse(pA.nextDiamondFreezeActive)

        // Option B: Freeze Withdraw Diamonds
        val pB = OwnerFinancialSecurityEngine.computeFreezePlan(
            user = user,
            freezeMode = FinancialFreezeMode.FREEZE_WITHDRAW_DIAMONDS,
            amountMode = FreezeAmountMode.ENTIRE_AVAILABLE,
            reason = "Suspicious withdrawal review",
            investigationCategory = FraudInvestigationCategory.SUSPICIOUS_WITHDRAWAL
        ).getOrThrow()
        assertEquals(0L, pB.nextAvailableDiamonds)
        assertEquals(40_000L, pB.nextFrozenWithdrawalDiamonds)
        assertTrue(pB.nextDiamondFreezeActive)
        assertFalse(pB.nextCoinFreezeActive)

        // Option E: Complete Financial Freeze (preserves accountStatus)
        val pE = OwnerFinancialSecurityEngine.computeFreezePlan(
            user = user,
            freezeMode = FinancialFreezeMode.COMPLETE_FINANCIAL_FREEZE,
            amountMode = FreezeAmountMode.ENTIRE_AVAILABLE,
            reason = "Complete financial investigation hold",
            investigationCategory = FraudInvestigationCategory.FINANCIAL_SCAM
        ).getOrThrow()
        assertTrue(pE.nextCompleteFinancialFreeze)
        assertEquals(80_000L, pE.nextFrozenCoins)
        assertEquals(40_000L, pE.nextFrozenDiamonds)
        assertEquals("active", user.accountStatus)

        // Partial Specific-Amount Freeze + over-freeze rejection
        val pPart = OwnerFinancialSecurityEngine.computeFreezePlan(
            user = user,
            freezeMode = FinancialFreezeMode.FREEZE_ALL_COINS,
            amountMode = FreezeAmountMode.SPECIFIC_AMOUNT,
            specificAmount = 25_000L,
            reason = "Lock disputed portion only",
            investigationCategory = FraudInvestigationCategory.UNAUTHORIZED_COIN_TRANSFER
        ).getOrThrow()
        assertEquals(55_000L, pPart.nextAvailableCoins)
        assertEquals(25_000L, pPart.nextFrozenCoins)
        assertFalse(pPart.nextCoinFreezeActive)

        val pOver = OwnerFinancialSecurityEngine.computeFreezePlan(
            user = user,
            freezeMode = FinancialFreezeMode.FREEZE_ALL_COINS,
            amountMode = FreezeAmountMode.SPECIFIC_AMOUNT,
            specificAmount = 999_999L,
            reason = "Over freeze",
            investigationCategory = FraudInvestigationCategory.FINANCIAL_SCAM
        )
        assertTrue(pOver.isFailure)
    }

    @Test
    fun scenario07_to_10_freezeBlocksAllRestrictedFinancialOperations() {
        val coinFrozen = sampleUser(freezeMode = "freeze_all_coins", freezeActive = true, coinFreeze = true, reason = "Coin hold")
        val diamondFrozen = sampleUser(freezeMode = "freeze_withdraw_diamonds", freezeActive = true, diamondFreeze = true, reason = "Diamond hold")
        val completeFrozen = sampleUser(freezeMode = "complete_financial_freeze", freezeActive = true, coinFreeze = true, diamondFreeze = true, completeFreeze = true, reason = "Full hold")

        assertFalse(OwnerFinancialSecurityEngine.evaluateFinancialRestriction(coinFrozen, FinancialOperationType.GIFT_SEND).allowed)
        assertFalse(OwnerFinancialSecurityEngine.evaluateFinancialRestriction(coinFrozen, FinancialOperationType.COIN_TRANSFER).allowed)
        assertFalse(OwnerFinancialSecurityEngine.evaluateFinancialRestriction(coinFrozen, FinancialOperationType.COIN_TRADE).allowed)
        assertFalse(OwnerFinancialSecurityEngine.evaluateFinancialRestriction(coinFrozen, FinancialOperationType.SELLER_TRANSFER).allowed)
        assertFalse(OwnerFinancialSecurityEngine.evaluateFinancialRestriction(coinFrozen, FinancialOperationType.STORE_PURCHASE).allowed)
        assertTrue(OwnerFinancialSecurityEngine.evaluateFinancialRestriction(coinFrozen, FinancialOperationType.DIAMOND_WITHDRAW).allowed)

        assertFalse(OwnerFinancialSecurityEngine.evaluateFinancialRestriction(diamondFrozen, FinancialOperationType.DIAMOND_WITHDRAW).allowed)
        assertFalse(OwnerFinancialSecurityEngine.evaluateFinancialRestriction(diamondFrozen, FinancialOperationType.COIN_EXCHANGE).allowed)

        assertFalse(OwnerFinancialSecurityEngine.evaluateFinancialRestriction(completeFrozen, FinancialOperationType.COIN_RECEIVE).allowed)
        assertFalse(OwnerFinancialSecurityEngine.evaluateFinancialRestriction(completeFrozen, FinancialOperationType.OWNER_WALLET_OP, isVerifiedOwner = false).allowed)
        assertTrue(OwnerFinancialSecurityEngine.evaluateFinancialRestriction(completeFrozen, FinancialOperationType.OWNER_WALLET_OP, isVerifiedOwner = true).allowed)
    }

    @Test
    fun scenario11_to_12_unfreezeEntireAccountAndPartialBalance() {
        val frozen = sampleUser(
            coins = 10_000L,
            frozenCoins = 40_000L,
            frozenRechargeCoins = 40_000L,
            diamonds = 0L,
            frozenDiamonds = 20_000L,
            frozenWithdrawalDiamonds = 20_000L,
            freezeMode = "complete_financial_freeze",
            freezeActive = true,
            coinFreeze = true,
            diamondFreeze = true,
            completeFreeze = true
        )

        val partial = OwnerFinancialSecurityEngine.computeUnfreezePlan(
            user = frozen,
            option = UnfreezeOption.UNFREEZE_SELECTED_COINS,
            specificAmount = 15_000L,
            reason = "Partial coin release",
            originalFreezeId = "frz_10"
        ).getOrThrow()
        assertEquals(25_000L, partial.nextAvailableCoins)
        assertEquals(25_000L, partial.nextFrozenCoins)
        assertTrue(partial.nextFinancialFreezeActive)

        val full = OwnerFinancialSecurityEngine.computeUnfreezePlan(
            user = frozen,
            option = UnfreezeOption.UNFREEZE_ENTIRE_ACCOUNT,
            reason = "Investigation cleared",
            originalFreezeId = "frz_10"
        ).getOrThrow()
        assertEquals(50_000L, full.nextAvailableCoins)
        assertEquals(0L, full.nextFrozenCoins)
        assertEquals(20_000L, full.nextAvailableDiamonds)
        assertEquals(0L, full.nextFrozenDiamonds)
        assertFalse(full.nextFinancialFreezeActive)
        assertEquals(FinancialFreezeMode.NONE, full.nextMode)
    }

    @Test
    fun scenario13_to_16_recoveryFullPartialSpentAndCompatibleWalletTransfer() {
        // Full recovery
        val fullRec = OwnerFinancialSecurityEngine.computeRecoveryPlan(
            user = sampleUser(coins = 20_000L, frozenCoins = 30_000L),
            assetType = "COINS",
            originalTransactionId = "tx_500",
            originalCreditedAmount = 50_000L,
            reason = "Misdirected coin transfer"
        ).getOrThrow()
        assertEquals(50_000L, fullRec.recoveredAmount)
        assertFalse(fullRec.partialRecovery)
        assertEquals(0L, fullRec.nextAvailableBalance)
        assertEquals(0L, fullRec.nextFrozenBalance)

        // Partial recovery when part already spent
        val partRec = OwnerFinancialSecurityEngine.computeRecoveryPlan(
            user = sampleUser(coins = 10_000L, frozenCoins = 0L),
            assetType = "COINS",
            originalTransactionId = "tx_501",
            originalCreditedAmount = 50_000L,
            allowPartialRecovery = true,
            reason = "Recover remaining balance"
        ).getOrThrow()
        assertEquals(10_000L, partRec.recoveredAmount)
        assertEquals(40_000L, partRec.unrecoverableAmount)
        assertTrue(partRec.partialRecovery)

        // Already spent -> refused, never negative
        val spentRec = OwnerFinancialSecurityEngine.computeRecoveryPlan(
            user = sampleUser(coins = 0L, frozenCoins = 0L),
            assetType = "COINS",
            originalTransactionId = "tx_502",
            originalCreditedAmount = 50_000L,
            allowPartialRecovery = true,
            reason = "Attempt recover zero balance"
        )
        assertTrue(spentRec.isFailure)

        // Compatible wallet transfers succeed; incompatible mixes fail
        val recipient = sampleUser(uid = "u_recip")
        val okTx = OwnerFinancialSecurityEngine.computeRecoveredTransferPlan(
            assetType = "COINS",
            destination = RecoveryWalletDestination.AGENT_WALLET,
            poolAvailableAmount = 50_000L,
            transferAmount = 15_000L,
            recipient = recipient,
            reason = "Restore recovered coins"
        ).getOrThrow()
        assertEquals(35_000L, okTx.poolRemainingAfter)

        val badMix = OwnerFinancialSecurityEngine.computeRecoveredTransferPlan(
            assetType = "COINS",
            destination = RecoveryWalletDestination.ELIGIBLE_DIAMOND_WALLET,
            poolAvailableAmount = 50_000L,
            transferAmount = 1_000L,
            recipient = recipient,
            reason = "Invalid cross-asset mix"
        )
        assertTrue(badMix.isFailure)
    }

    @Test
    fun scenario20_to_22_nonRevenueOwnerGeneratorAndNonAccusatoryRiskAlerts() {
        val gen = OwnerFinancialSecurityEngine.computeOwnerGenerationPlan(
            assetType = "DIAMONDS",
            destination = RecoveryWalletDestination.ELIGIBLE_DIAMOND_WALLET,
            amount = 100_000L,
            currentBalance = 5_000L,
            reason = "Official creator tournament reward"
        ).getOrThrow()
        assertFalse(gen.isCustomerRevenue)
        assertEquals(105_000L, gen.newBalance)

        val badGenMix = OwnerFinancialSecurityEngine.computeOwnerGenerationPlan(
            assetType = "DIAMONDS",
            destination = RecoveryWalletDestination.COIN_SELLER_INVENTORY,
            amount = 10_000L,
            currentBalance = 0L,
            reason = "Invalid wallet mix"
        )
        assertTrue(badGenMix.isFailure)

        val alerts = OwnerFinancialSecurityEngine.detectSuspiciousLedgerActivity(
            listOf(
                CoinEconomyLedgerEntry(
                    id = "tx_risk_1",
                    txId = "tx_risk_1",
                    transactionType = "admin_add",
                    coinAmount = 900_000L,
                    receiverUid = "u_99",
                    receiverName = "Account 99",
                    createdAtMillis = 1_700_000_000_000L
                )
            )
        )
        assertEquals(1, alerts.size)
        assertTrue(alerts.first().humanReviewRequired)
        assertEquals("pending_review", alerts.first().reviewStatus)
    }
}

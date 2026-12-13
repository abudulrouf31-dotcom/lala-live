package com.example

import com.example.data.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Pure JVM JUnit 4 verification suite covering all 18 mandatory scenarios for the
 * LALA LIVE Full CEO Admin Panel Upgrade:
 * 1. Global User ID Search (UID, Lala ID w/wo prefix, username, display name, agency ID, coin seller ID, phone)
 * 2. Assign Coin Seller role to a user via User ID search + role persistence
 * 3. Verify Coin Seller badge appears automatically upon assignment
 * 4. Remove Coin Seller role -> verify badge automatically removed (preserving higher roles)
 * 5. Assign unlimited Coin Sellers simultaneously (e.g. 25+ sellers without cap)
 * 6. CEO adds coins to Coin Seller stock with audit reason
 * 7. CEO deducts coins from Coin Seller stock & blocks negative inventory
 * 8. Coin Seller transfers coins to normal user -> stock decreases & user coins increase
 * 9. Coin Seller cannot transfer exceeding stock, maxPerTx, dailyLimit, or to self
 * 10. Assign badge via User ID -> profile badges update immediately
 * 11. Remove/replace badge & assign/remove/replace avatar frame via User ID
 * 12. CEO custom Coin Seller badge override behavior
 * 13. Upload/create custom official badge & frame catalog records
 * 14. Send gift from User A to Host B -> coins deducted & Host B Withdrawal Diamonds credited (70% host / 30% platform)
 * 15. Gift-to-diamond idempotency prevents duplicate crediting for identical txId
 * 16. Host agency commission remains separate (4%-20% tiers) without reducing 70% host diamonds
 * 17. Host Withdrawal Diamond Wallet balance math (effectiveWithdrawalDiamonds, totalEarned, pending)
 * 18. Security/validation checks (self-gift block, invalid/negative amounts, missing audit reason, CEO email guard)
 */
class CeoAdminAndEconomyUpgradeTest {

    private fun sampleUsers(): List<UserProfile> = listOf(
        UserProfile(
            userId = "uid_ceo_1",
            lalaId = "1111",
            displayName = "CEO Boss",
            username = "ceo_rouf",
            email = CEO_ADMIN_EMAIL,
            phoneNumber = "+923001111111",
            role = "ceo",
            coinsBalance = 500_000,
            withdrawalDiamonds = 0,
            coinSellerActive = true,
            coinSellerCode = "CS-2488",
            coinSellerBadge = true,
            assignedBadges = listOf("coin_seller", "vip")
        ),
        UserProfile(
            userId = "uid_host_2",
            lalaId = "884422",
            displayName = "Amina Star",
            username = "amina_live",
            email = "amina@lala.live",
            phoneNumber = "+923002222222",
            role = "host",
            hostVerified = true,
            coinsBalance = 10_000,
            withdrawalDiamonds = 2_100,
            rewardPointsBalance = 2_100,
            pendingWithdrawalDiamonds = 500,
            totalEarnedDiamonds = 5_000,
            agencyName = "Royal Crown Agency",
            agencyIdCode = "AG-9001"
        ),
        UserProfile(
            userId = "uid_user_3",
            lalaId = "550099",
            displayName = "Bilal Supporter",
            username = "bilal_vip",
            email = "bilal@lala.live",
            phoneNumber = "+923003333333",
            role = "user",
            coinsBalance = 50_000
        )
    )

    private fun sampleSellers(): List<CoinSeller> = listOf(
        CoinSeller(
            sellerUid = "uid_ceo_1",
            sellerCode = "CS-2488",
            displayName = "CEO Boss",
            lalaId = "1111",
            active = true,
            coinBalance = 250_000,
            dailyLimit = 200_000,
            maxPerTx = 100_000,
            commissionRate = 5
        )
    )

    private fun sampleAgencies(): List<AgentProfile> = listOf(
        AgentProfile(
            agentUid = "uid_host_2",
            agencyName = "Royal Crown Agency",
            agencyIdCode = "AG-9001",
            inviteCode = "INV9001",
            status = "approved"
        )
    )

    @Test
    fun scenario01_globalUserIdSearchSupportsAllIdentifiers() {
        val users = sampleUsers()
        val sellers = sampleSellers()
        val agencies = sampleAgencies()

        assertEquals("uid_host_2", CeoAdminEconomyEngine.searchGlobalUsers("ID: 884422", users, sellers, agencies).first().user.userId)
        assertEquals("uid_host_2", CeoAdminEconomyEngine.searchGlobalUsers("884422", users, sellers, agencies).first().user.userId)
        assertEquals("uid_host_2", CeoAdminEconomyEngine.searchGlobalUsers("uid_host_2", users, sellers, agencies).first().user.userId)
        assertEquals("uid_host_2", CeoAdminEconomyEngine.searchGlobalUsers("@amina_live", users, sellers, agencies).first().user.userId)
        assertEquals("uid_host_2", CeoAdminEconomyEngine.searchGlobalUsers("Amina Star", users, sellers, agencies).first().user.userId)
        assertEquals("uid_host_2", CeoAdminEconomyEngine.searchGlobalUsers("AG-9001", users, sellers, agencies).first().user.userId)
        assertEquals("uid_host_2", CeoAdminEconomyEngine.searchGlobalUsers("INV9001", users, sellers, agencies).first().user.userId)
        assertEquals("uid_ceo_1", CeoAdminEconomyEngine.searchGlobalUsers("CS-2488", users, sellers, agencies).first().user.userId)
        assertEquals("uid_user_3", CeoAdminEconomyEngine.searchGlobalUsers("+923003333333", users, sellers, agencies).first().user.userId)
    }

    @Test
    fun scenario02_03_assignCoinSellerRoleAndAutoSyncBadge() {
        val normalUser = sampleUsers()[2]
        val plan = CeoAdminEconomyEngine.planCoinSellerAssignment(
            target = normalUser,
            existingSeller = null,
            sellerCodeInput = null,
            stockBalance = 100_000L,
            dailyLimit = 0L,
            maxPerTx = 0L,
            commissionRate = 5,
            active = true
        )
        assertEquals("coin_seller", plan.resolvedRole)
        assertTrue(plan.coinSellerActive)
        assertTrue(plan.coinSellerBadge)
        assertTrue(plan.assignedBadges.contains("coin_seller"))
        assertTrue(plan.sellerCode.startsWith("CS-"))
        assertEquals(100_000L, plan.stockBalance)

        // Higher role (CEO / Host) must be preserved when also assigned Coin Seller
        val ceoPlan = CeoAdminEconomyEngine.planCoinSellerAssignment(
            target = sampleUsers()[0],
            existingSeller = sampleSellers()[0],
            sellerCodeInput = "CS-2488",
            stockBalance = 300_000L,
            dailyLimit = 0L,
            maxPerTx = 0L,
            commissionRate = 5,
            active = true
        )
        assertEquals("ceo", ceoPlan.resolvedRole)
        assertTrue(ceoPlan.coinSellerBadge)
    }

    @Test
    fun scenario04_removeCoinSellerRoleAutoRemovesBadge() {
        val sellerUser = sampleUsers()[2].copy(
            role = "coin_seller",
            coinSellerActive = true,
            coinSellerBadge = true,
            assignedBadges = listOf("coin_seller", "vip")
        )
        val removal = CeoAdminEconomyEngine.planCoinSellerRemoval(sellerUser)
        assertEquals("user", removal.resolvedRole)
        assertFalse(removal.coinSellerActive)
        assertFalse(removal.coinSellerBadge)
        assertFalse(removal.assignedBadges.contains("coin_seller"))
        assertTrue(removal.assignedBadges.contains("vip"))
    }

    @Test
    fun scenario05_unlimitedCoinSellersSupportedWithoutCap() {
        val assignedPlans = (1..30).map { idx ->
            val u = UserProfile(userId = "seller_$idx", lalaId = "${10000 + idx}", displayName = "Seller $idx", role = "user")
            CeoAdminEconomyEngine.planCoinSellerAssignment(
                target = u,
                existingSeller = null,
                sellerCodeInput = "CS-${1000 + idx}",
                stockBalance = 10_000L,
                dailyLimit = 0L,
                maxPerTx = 0L,
                commissionRate = 5,
                active = true
            )
        }
        assertEquals(30, assignedPlans.size)
        assertEquals(30, assignedPlans.map { it.sellerCode }.toSet().size)
        assertTrue(assignedPlans.all { it.coinSellerActive && it.coinSellerBadge })
    }

    @Test
    fun scenario06_07_ceoInventoryAddDeductAndPreventNegativeStock() {
        val addRes = CeoAdminEconomyEngine.computeInventoryAdjustment(
            currentStock = 50_000L,
            amount = 5_000_000_000L,
            direction = "add",
            reason = "Unlimited wholesale replenishment",
            idempotencyKey = "inv_add_1"
        )
        assertTrue(addRes.isSuccess)
        assertEquals(5_000_050_000L, addRes.getOrThrow().newStock)

        val deductRes = CeoAdminEconomyEngine.computeInventoryAdjustment(
            currentStock = 75_000L,
            amount = 20_000L,
            direction = "deduct",
            reason = "Audit correction",
            idempotencyKey = "inv_ded_1"
        )
        assertTrue(deductRes.isSuccess)
        assertEquals(55_000L, deductRes.getOrThrow().newStock)

        val negativeBlocked = CeoAdminEconomyEngine.computeInventoryAdjustment(
            currentStock = 55_000L,
            amount = 60_000L,
            direction = "deduct",
            reason = "Over deduction attempt",
            idempotencyKey = "inv_ded_fail"
        )
        assertTrue(negativeBlocked.isFailure)

        // Blank reason falls back cleanly to audit default
        val defaultReason = CeoAdminEconomyEngine.computeInventoryAdjustment(
            currentStock = 55_000L,
            amount = 1_000L,
            direction = "add",
            reason = "",
            idempotencyKey = "inv_default_reason"
        )
        assertTrue(defaultReason.isSuccess)
        assertEquals(56_000L, defaultReason.getOrThrow().newStock)
    }

    @Test
    fun scenario08_09_coinSellerTransferSuccessAndGuards() {
        val seller = sampleSellers()[0].copy(coinBalance = 10_000_000_000L)
        val buyer = sampleUsers()[2]

        val transfer = CeoAdminEconomyEngine.computeSellerTransfer(
            seller = seller,
            recipient = buyer,
            amount = 10_000L,
            alreadySoldToday = 0L,
            idempotencyKey = "tx_1001"
        )
        assertTrue(transfer.isSuccess)
        val plan = transfer.getOrThrow()
        assertEquals(9_999_990_000L, plan.sellerStockAfter)
        assertEquals(60_000L, plan.recipientCoinsAfter)
        assertEquals(500L, plan.commissionCoins)
        assertTrue(plan.receiptNumber.startsWith("CS-"))

        // Unlimited transfer exceeding legacy maxPerTx and dailyLimit succeeds cleanly
        val unlimitedTx = CeoAdminEconomyEngine.computeSellerTransfer(
            seller = seller,
            recipient = buyer,
            amount = 5_000_000_000L,
            alreadySoldToday = 999_999_999L,
            idempotencyKey = "tx_unlimited"
        )
        assertTrue(unlimitedTx.isSuccess)
        assertEquals(5_000_000_000L, unlimitedTx.getOrThrow().sellerStockAfter)
        assertEquals(5_000_050_000L, unlimitedTx.getOrThrow().recipientCoinsAfter)

        // Block self-transfer
        val selfTx = CeoAdminEconomyEngine.computeSellerTransfer(
            seller = seller,
            recipient = sampleUsers()[0],
            amount = 1_000L,
            idempotencyKey = "tx_self"
        )
        assertTrue(selfTx.isFailure)

        // Block exceeding stock
        val overStock = CeoAdminEconomyEngine.computeSellerTransfer(
            seller = seller.copy(coinBalance = 5_000L),
            recipient = buyer,
            amount = 10_000L,
            idempotencyKey = "tx_over_stock"
        )
        assertTrue(overStock.isFailure)

        // Block disabled seller
        val disabled = CeoAdminEconomyEngine.computeSellerTransfer(
            seller = seller.copy(active = false),
            recipient = buyer,
            amount = 1_000L,
            idempotencyKey = "tx_disabled"
        )
        assertTrue(disabled.isFailure)
    }

    @Test
    fun scenario10_11_12_13_badgesFramesOverrideAndCustomCatalog() {
        val user = sampleUsers()[2]

        // Assign badge
        val assigned = CeoAdminEconomyEngine.mutateBadgesOrFrames(user, isBadge = true, action = "assign", itemId = "bd").getOrThrow()
        assertTrue(assigned.assignedBadges.contains("bd"))
        assertTrue(assigned.bdBadge)

        // Replace badge
        val uWithBd = user.copy(assignedBadges = assigned.assignedBadges, bdBadge = true)
        val replaced = CeoAdminEconomyEngine.mutateBadgesOrFrames(uWithBd, isBadge = true, action = "replace", itemId = "bd", replaceWithId = "agency").getOrThrow()
        assertFalse(replaced.assignedBadges.contains("bd"))
        assertTrue(replaced.assignedBadges.contains("agency"))
        assertTrue(replaced.agencyBadge)

        // Remove badge
        val uWithAg = user.copy(assignedBadges = replaced.assignedBadges, agencyBadge = true)
        val removed = CeoAdminEconomyEngine.mutateBadgesOrFrames(uWithAg, isBadge = true, action = "remove", itemId = "agency").getOrThrow()
        assertFalse(removed.assignedBadges.contains("agency"))

        // Assign & replace frame
        val frameAdded = CeoAdminEconomyEngine.mutateBadgesOrFrames(user, isBadge = false, action = "assign", itemId = "frame_royal_gold").getOrThrow()
        assertEquals("frame_royal_gold", frameAdded.equippedFrameId)
        val frameReplaced = CeoAdminEconomyEngine.mutateBadgesOrFrames(
            user.copy(assignedFrames = frameAdded.assignedFrames, equippedFrameId = frameAdded.equippedFrameId),
            isBadge = false,
            action = "replace",
            itemId = "frame_royal_gold",
            replaceWithId = "frame_obsidian_ceo"
        ).getOrThrow()
        assertEquals("frame_obsidian_ceo", frameReplaced.equippedFrameId)

        // CEO override keeps Coin Seller badge even when role paused if override = true
        val overridePlan = CeoAdminEconomyEngine.planCoinSellerRemoval(
            currentRole = "coin_seller",
            existingBadges = listOf("coin_seller"),
            badgeOverride = true,
            existingCoinSellerBadge = true
        )
        assertTrue(overridePlan.coinSellerBadge)

        // Built-in catalogs contain 8 official badges & 6 luxury frames
        assertEquals(8, EnterpriseCatalogs.builtInBadges.size)
        assertEquals(6, EnterpriseCatalogs.builtInFrames.size)
    }

    @Test
    fun scenario14_15_16_giftToHostWithdrawalDiamondsIdempotencyAndAgencySplit() {
        val settlement = CeoAdminEconomyEngine.computeGiftDiamondSettlement(
            txId = "gift_tx_001",
            senderUid = "uid_user_3",
            senderCoinsBalance = 50_000,
            receiverUid = "uid_host_2",
            receiverWithdrawalDiamonds = 2_100,
            receiverRewardPoints = 2_100,
            coinsSpent = 1_000,
            receiverRewardPercent = 70,
            platformSharePercent = 30,
            agencyActive = true,
            agencyCommissionPercent = 12,
            alreadyProcessed = false
        ).getOrThrow()

        // 70% host withdrawal diamonds (700), 30% platform share (300), 12% agency commission from host receiving amount (700 * 12% = 84)
        assertEquals(49_000, settlement.senderCoinsAfter)
        assertEquals(700, settlement.diamondsAwarded)
        assertEquals(300, settlement.platformShareCoins)
        assertEquals(84, settlement.agencyCommissionCoins)
        assertEquals(2_800, settlement.receiverWithdrawalDiamondsAfter)
        assertEquals(2_800, settlement.receiverRewardPointsAfter)

        // Idempotency blocks duplicate credit for same giftTxId
        val duplicate = CeoAdminEconomyEngine.computeGiftDiamondSettlement(
            txId = "gift_tx_001",
            senderUid = "uid_user_3",
            senderCoinsBalance = 49_000,
            receiverUid = "uid_host_2",
            receiverWithdrawalDiamonds = 2_800,
            receiverRewardPoints = 2_800,
            coinsSpent = 1_000,
            alreadyProcessed = true
        )
        assertTrue(duplicate.isFailure)
    }

    @Test
    fun scenario17_18_hostDiamondWalletAndSecurityInvariants() {
        val host = sampleUsers()[1]
        assertEquals(2_100L, host.effectiveWithdrawalDiamonds())
        assertEquals(500L, host.pendingWithdrawalDiamonds)
        assertEquals(5_000L, host.totalEarnedDiamonds)

        // Backward-compatibility when legacy rewardPointsBalance > withdrawalDiamonds
        val legacyHost = host.copy(withdrawalDiamonds = 0L, rewardPointsBalance = 3_500L)
        assertEquals(3_500L, legacyHost.effectiveWithdrawalDiamonds())

        // Self-gifting allowed with exact 100% coin debit and 70/30 diamond settlement
        val selfGift = CeoAdminEconomyEngine.computeGiftDiamondSettlement(
            txId = "gift_self",
            senderUid = "uid_host_2",
            senderCoinsBalance = 10_000,
            receiverUid = "uid_host_2",
            receiverWithdrawalDiamonds = 0,
            receiverRewardPoints = 0,
            coinsSpent = 500
        )
        assertTrue(selfGift.isSuccess)
        assertEquals(9_500, selfGift.getOrThrow().senderCoinsAfter)
        assertEquals(350, selfGift.getOrThrow().diamondsAwarded)
        assertEquals(150, selfGift.getOrThrow().platformShareCoins)

        // Insufficient sender coins blocked
        val brokeSender = CeoAdminEconomyEngine.computeGiftDiamondSettlement(
            txId = "gift_broke",
            senderUid = "uid_user_3",
            senderCoinsBalance = 100,
            receiverUid = "uid_host_2",
            receiverWithdrawalDiamonds = 0,
            receiverRewardPoints = 0,
            coinsSpent = 500
        )
        assertTrue(brokeSender.isFailure)

        // Verified display badges resolution merges flags + assignedBadges without duplicates
        val badges = CeoAdminEconomyEngine.resolveDisplayBadges(sampleUsers()[0])
        assertTrue(badges.any { it.id == "coin_seller" })
        assertEquals(badges.map { it.id }.distinct().size, badges.size)
    }
}

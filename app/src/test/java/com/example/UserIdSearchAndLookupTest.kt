package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.example.data.AgentProfile
import com.example.data.CeoAdminEconomyEngine
import com.example.data.GlobalUserSearchStore
import com.example.data.PublicProfile
import com.example.data.UserProfile
import com.example.data.policy.PlatformPolicyConfig
import com.example.ui.screens.AgencyCoinTradingScreen
import com.example.ui.screens.WalletScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UserIdSearchAndLookupTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun normalizeQuery_extractsNumericIdFromCommonFormats() {
        val formats = listOf("20052849", "ID: 20052849", "#20052849", "id-20052849", "2005 2849")
        formats.forEach { raw ->
            val parsed = CeoAdminEconomyEngine.normalizeQuery(raw)
            assertEquals("Expected digitsOnly for '$raw'", "20052849", parsed.digitsOnly)
        }
    }

    @Test
    fun rankPublicProfilesByQuery_putsExactNumericIdFirst() {
        val partialIdUser = PublicProfile(
            id = "uid_partial",
            userId = "uid_partial",
            lalaId = "2005284912",
            displayName = "Prefix User",
            online = true,
            userLevel = 99
        )
        val nameMatchUser = PublicProfile(
            id = "uid_name",
            userId = "uid_name",
            lalaId = "99999999",
            displayName = "20052849 Fan",
            online = true,
            userLevel = 50
        )
        val exactUser = PublicProfile(
            id = "uid_exact",
            userId = "uid_exact",
            lalaId = "20052849",
            displayName = "Global Agencies",
            online = false,
            userLevel = 10
        )

        val ranked = GlobalUserSearchStore.rankPublicProfilesByQuery(
            profiles = listOf(partialIdUser, nameMatchUser, exactUser),
            rawQuery = "ID: 20052849"
        )

        assertTrue(ranked.isNotEmpty())
        assertEquals("uid_exact", ranked.first().userId)
        assertEquals("Global Agencies", ranked.first().displayName)
    }

    @Test
    fun rankPublicProfilesByQuery_matchesLegacyPrefixedLalaId() {
        val legacy = PublicProfile(
            id = "uid_legacy",
            userId = "uid_legacy",
            lalaId = "ID:77441122",
            displayName = "Legacy Host"
        )
        val ranked = GlobalUserSearchStore.rankPublicProfilesByQuery(
            profiles = listOf(legacy),
            rawQuery = "77441122"
        )
        assertEquals(1, ranked.size)
        assertEquals("Legacy Host", ranked.first().displayName)
    }

    @Test
    fun agencyCoinTradingScreen_displaysResolvedRecipientNameAndId() {
        val me = UserProfile(
            id = "uid_agent",
            userId = "uid_agent",
            lalaId = "10000001",
            displayName = "Top Agency",
            agentActive = true,
            tradableCoinsBalance = 500_000L
        )
        val resolvedTarget = UserProfile(
            id = "uid_target",
            userId = "uid_target",
            lalaId = "20052849",
            displayName = "Global Agencies",
            countryName = "Pakistan",
            countryCode = "PK"
        )

        composeRule.setContent {
            AgencyCoinTradingScreen(
                currentUid = me.userId,
                profile = me,
                myAgent = AgentProfile(agentUid = me.userId, agencyName = "Top Agency", status = "approved"),
                myCoinSeller = null,
                isCeo = false,
                availableGems = 0L,
                availableCoins = 500_000L,
                lookupUser = resolvedTarget,
                isLookingUpUser = false,
                lookupNotFoundQuery = null,
                recharges = emptyList(),
                lastTransferReceipt = null,
                txBusy = false,
                policy = PlatformPolicyConfig(),
                exchangeHistory = emptyList(),
                walletTransactions = emptyList(),
                onLookupUser = {},
                onAutoLookupUser = {},
                onClearLookupUser = {},
                onAgencyTransferCoins = { _, _, _, _, _ -> },
                onSellerTransferCoins = { _, _, _, _ -> },
                onCeoAdjustCoins = { _, _, _, _ -> },
                onExecuteExchange = { _, _ -> },
                onDismissReceipt = {},
                onOpenDiamondWallet = {},
                onBack = {}
            )
        }
        composeRule.onNodeWithTag("agency_trade_list")
            .performScrollToNode(hasTestTag("agency_trade_found_user_card"))
        composeRule.onNodeWithTag("agency_trade_found_user_card").assertIsDisplayed()
        composeRule.onNodeWithText("Global Agencies", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("ID: 20052849", substring = true).assertIsDisplayed()
    }

    @Test
    fun walletScreen_displaysResolvedRecipientNameInSendByIdCard() {
        val resolvedTarget = UserProfile(
            id = "uid_target",
            userId = "uid_target",
            lalaId = "20052849",
            displayName = "Global Agencies",
            countryName = "Pakistan"
        )

        composeRule.setContent {
            WalletScreen(
                initialTab = "Merchant",
                effectiveCoins = 250_000L,
                effectivePoints = 10_000L,
                myLalaId = "10000001",
                isCoinSeller = false,
                lookupUser = resolvedTarget,
                isLookingUpUser = false,
                transactions = emptyList(),
                withdrawals = emptyList(),
                onLookupUserById = {},
                onAutoLookupUserById = {},
                onClearLookupUser = {},
                onTopUpOrTransferCoins = { _, _, _ -> },
                onSubmitWithdrawal = { _, _, _ -> },
                onOpenCoinsTrading = {},
                onBack = {}
            )
        }
        composeRule.onNodeWithTag("wallet_id_lookup_result_card").assertIsDisplayed()
        composeRule.onNodeWithText("Global Agencies", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("ID: 20052849", substring = true).assertIsDisplayed()
    }
}

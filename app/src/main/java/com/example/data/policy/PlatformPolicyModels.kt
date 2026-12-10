package com.example.data.policy

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Custom 5-Level Agent Commission Configuration (A1–A5).
 * Every parameter is editable by the CEO in real time from Firestore without an app release.
 */
@Keep
@IgnoreExtraProperties
data class AgentLevelConfig(
    val levelCode: String = "A1", // Strictly A1, A2, A3, A4, A5
    val displayName: String = "Agent Level 1",
    val commissionPercent: Double = 4.0,
    val monthlyIncomeTargetGems: Long = 0L,
    val minActiveHosts: Int = 1,
    val qualificationConditions: String = "Active verified agent with valid hosts",
    val upgradeConditions: String = "Reach monthly team eligible gem target",
    val downgradeConditions: String = "Below 60% of tier target for 2 consecutive months",
    val parentOverrideEnabled: Boolean = true,
    val childCommissionEnabled: Boolean = true,
    val goldenBonusSharePercent: Int = 20, // Proportional share of Golden Host agent bonus
    val paymentFrequency: String = "hourly_and_monthly", // hourly | weekly | monthly | hourly_and_monthly
    val active: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class AgencyTierPolicyConfig(
    val tierId: String = "agency_starter",
    val label: String = "Standard Agency",
    val minMonthlyGems: Long = 0L,
    val overrideCapPercent: Double = 20.0,
    val minActiveHostsPer30Days: Int = 7,
    val newHostDirectAddDays: Int = 7,
    val hostLeaveCooldownDays: Int = 14,
    val inactiveAgentAutoReleaseDays: Int = 14
)

@Keep
@IgnoreExtraProperties
data class HostCommissionPolicyConfig(
    val regularGiftHostPercent: Double = 70.0,
    val partyGiftHostPercent: Double = 70.0,
    val chatGiftHostPercent: Double = 70.0,
    val guardianHostSharePercent: Double = 70.0,
    val luckyGiftHostBonusPercent: Double = 4.0,
    val luckyGiftMultipliers: List<Int> = listOf(1, 2, 3, 5, 8, 10, 50),
    val privateCallGemsPerMinute: Long = 1_400L,
    val maleHostLiveMinLevel: Int = 10,
    val maleHostPartyMinLevel: Int = 5,
    val validLiveDayMinMinutes: Int = 60,
    val requireFaceVerificationForLive: Boolean = false,
    val requireProfileAndCoverForLive: Boolean = false
)

/**
 * Unified Gift Distribution Policy.
 * `customDistributionActive` defaults to false to preserve existing 70% Host / 30% Platform
 * wallet settlement until the CEO explicitly activates a new approved policy version.
 */
@Keep
@IgnoreExtraProperties
data class GiftDistributionPolicyConfig(
    val customDistributionActive: Boolean = false,
    val hostPercent: Double = 70.0,
    val agencyPercent: Double = 0.0,
    val agentPercent: Double = 0.0,
    val platformPercent: Double = 30.0,
    val preventDoubleCommission: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class ExchangeTierRule(
    val tierId: String = "ex_tier_1",
    val label: String = "100K – 500K Gems",
    val minGems: Long = 100_000L,
    val maxGems: Long = 500_000L, // 0L means unlimited
    val coinMultiplier: Double = 0.94, // e.g., 1 Gem -> 0.94 Coins
    val enabled: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class CoinGemExchangePolicyConfig(
    val enabled: Boolean = true,
    val allowUserWalletExchange: Boolean = true,
    val allowAgencyTradableExchange: Boolean = true,
    val minExchangeGems: Long = 100_000L,
    val maxExchangeGems: Long = 50_000_000L,
    val exchangeFeePercent: Double = 0.0,
    val baseRatioBelowFirstTier: Double = 0.90,
    val tiers: List<ExchangeTierRule> = defaultExchangeTiers()
) {
    companion object {
        fun defaultExchangeTiers(): List<ExchangeTierRule> = listOf(
            ExchangeTierRule("ex_3", "10M+ Gems (VIP)", 10_000_001L, 0L, 0.99, true),
            ExchangeTierRule("ex_2", "500K – 10M Gems", 500_001L, 10_000_000L, 0.96, true),
            ExchangeTierRule("ex_1", "100K – 500K Gems", 100_000L, 500_000L, 0.94, true)
        )
    }
}

@Keep
@IgnoreExtraProperties
data class PlatformRevenueTopUpPolicyConfig(
    val regularUserCoinsPerUsd: Long = 8_200L,
    val regularAgentCoinsPerUsd: Long = 9_100L,
    val coinSellerMinCoinsPerUsd: Long = 9_700L,
    val coinSellerMaxCoinsPerUsd: Long = 9_900L,
    val coinSellerSingleTopUpThresholdUsd: Double = 1_000.0,
    val roomGamePlayerBonusPoints: Long = 30L,
    val inviteGamePlayerBonusPoints: Long = 20L
)

@Keep
@IgnoreExtraProperties
data class PaymentMethodPolicyConfig(
    val methodId: String = "usdt_binance",
    val displayName: String = "USDT (Binance)",
    val region: String = "Global",
    val currencyCode: String = "USD",
    val feePercent: Double = 1.5,
    val minFeeUsd: Double = 1.5,
    val taxPercent: Double = 0.0,
    val slaLabel: String = "Within 24 Hours",
    val minUsdOverride: Double = 0.0,
    val maxUsdOverride: Double = 0.0,
    val enabled: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class WithdrawalPolicyConfig(
    val gemsPerUsd: Long = 10_000L,
    val pointsPerGem: Double = 1.0,
    val minWithdrawalUsd: Double = 10.0,
    val maxWithdrawalUsd: Double = 2_000.0,
    val dailyLimitUsd: Double = 2_000.0,
    val weeklyLimitUsd: Double = 5_000.0,
    val monthlyLimitUsd: Double = 20_000.0,
    val defaultProcessingSla: String = "Within 24 Hours",
    val currencyRatesPerUsd: Map<String, Double> = defaultCurrencyRates(),
    val paymentMethods: List<PaymentMethodPolicyConfig> = defaultPaymentMethods()
) {
    companion object {
        fun defaultCurrencyRates(): Map<String, Double> = mapOf(
            "USD" to 1.0,
            "PKR" to 271.3,
            "INR" to 84.0,
            "BDT" to 119.5,
            "NPR" to 134.0,
            "PHP" to 58.0,
            "AED" to 3.67,
            "SAR" to 3.75,
            "GBP" to 0.79,
            "EUR" to 0.92,
            "VND" to 25_400.0,
            "BRL" to 5.75
        )

        fun defaultPaymentMethods(): List<PaymentMethodPolicyConfig> = listOf(
            PaymentMethodPolicyConfig("usdt_binance", "USDT (Binance)", "Global", "USD", 1.5, 1.5, 0.0, "Within 24 Hours", enabled = true),
            PaymentMethodPolicyConfig("usdt_binance_pay", "USDT Binance Pay", "Global", "USD", 1.5, 1.5, 0.0, "Instant – 24 Hours", enabled = true),
            PaymentMethodPolicyConfig("usdt_trc20", "USDT (TRC20)", "Global", "USD", 1.5, 1.5, 0.0, "1–6 Hours", enabled = true),
            PaymentMethodPolicyConfig("jazzcash", "JazzCash", "Pakistan", "PKR", 1.5, 1.5, 0.0, "1–12 Hours", enabled = true),
            PaymentMethodPolicyConfig("easypaisa", "EasyPaisa", "Pakistan", "PKR", 1.5, 1.5, 0.0, "1–12 Hours", enabled = true),
            PaymentMethodPolicyConfig("bank_transfer", "Bank Transfer", "Global", "USD", 2.0, 1.5, 0.0, "12–24 Hours", enabled = true),
            PaymentMethodPolicyConfig("epay", "Epay", "Global", "USD", 1.5, 1.5, 0.0, "2–12 Hours", enabled = true),
            PaymentMethodPolicyConfig("gcash", "GCash", "Philippines", "PHP", 1.5, 1.5, 0.0, "1–12 Hours", enabled = true),
            PaymentMethodPolicyConfig("upi_india", "UPI / Paytm / PhonePe", "India", "INR", 1.5, 1.5, 0.0, "1–12 Hours", enabled = true),
            PaymentMethodPolicyConfig("momo_vn", "MoMo", "Vietnam", "VND", 1.5, 1.5, 0.0, "1–12 Hours", enabled = true),
            PaymentMethodPolicyConfig("pix_br", "Pix", "Brazil", "BRL", 1.5, 1.5, 0.0, "1–12 Hours", enabled = true)
        )
    }
}

@Keep
@IgnoreExtraProperties
data class GoldenHostTaskTierConfig(
    val tierId: String = "gh_starter",
    val tierGroup: String = "Starter", // Starter | Growth | Advanced | Elite | Golden1 | Golden2
    val label: String = "Starter Tier 1",
    val requiredValidDays: Int = 5,
    val requiredRegularGems: Long = 500_000L,
    val requiredLuckyGems: Long = 200_000L,
    val hostRewardGems: Long = 50_000L,
    val agentBonusGems: Long = 10_000L,
    val doubleOnLuckyTarget: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class SevenDayTaskLevelConfig(
    val level: Int = 0,
    val label: String = "Lv.0",
    val rolling7DayMinGems: Long = 0L,
    val hourlyRewardGems: Long = 2_000L,
    val dailyLuckyBonusGems: Long = 1_000L
)

@Keep
@IgnoreExtraProperties
data class PlatformTaskItemConfig(
    val taskId: String = "",
    val category: String = "regular_user", // golden_host | seven_day | invite_friends | lala_bond | regular_user
    val title: String = "",
    val description: String = "",
    val targetCount: Long = 1L,
    val rewardAmount: Long = 100L,
    val rewardCurrency: String = "COINS", // COINS | GEMS | POINTS
    val dayNumber: Int = 0, // For 7-day onboarding journey
    val enabled: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class TaskRewardPolicyConfig(
    val goldenHostCycleTimezone: String = "GMT+8",
    val goldenHostClaimWindow: String = "Mondays 12:00 GMT+8",
    val goldenHostRule1DoubleLucky: Boolean = true,
    val goldenHostRule2IndependentTracks: Boolean = true,
    val goldenHostTiers: List<GoldenHostTaskTierConfig> = defaultGoldenHostTiers(),
    val sevenDayTaskLevels: List<SevenDayTaskLevelConfig> = defaultSevenDayLevels(),
    val inviteDualOnboardingMaxCoins: Long = 2_800L,
    val inviteTopUpMaxBonusCoins: Long = 7_000L,
    val inviteHostActivityMaxGems: Long = 230_100L,
    val tasks: List<PlatformTaskItemConfig> = defaultPlatformTasks()
) {
    companion object {
        fun defaultGoldenHostTiers(): List<GoldenHostTaskTierConfig> = listOf(
            GoldenHostTaskTierConfig("gh_starter", "Starter", "Starter Golden Host", 5, 500_000L, 200_000L, 60_000L, 15_000L, true),
            GoldenHostTaskTierConfig("gh_growth", "Growth", "Growth Golden Host", 5, 1_500_000L, 500_000L, 180_000L, 45_000L, true),
            GoldenHostTaskTierConfig("gh_advanced", "Advanced", "Advanced Golden Host", 6, 4_000_000L, 1_200_000L, 480_000L, 120_000L, true),
            GoldenHostTaskTierConfig("gh_elite", "Elite", "Elite Golden Host", 6, 10_000_000L, 3_000_000L, 1_250_000L, 320_000L, true),
            GoldenHostTaskTierConfig("gh_legend", "Golden2", "Crown Golden Host", 7, 25_000_000L, 8_000_000L, 3_200_000L, 800_000L, true)
        )

        fun defaultSevenDayLevels(): List<SevenDayTaskLevelConfig> = listOf(
            SevenDayTaskLevelConfig(0, "Lv.0", 0L, 1_500L, 500L),
            SevenDayTaskLevelConfig(1, "Lv.1", 100_000L, 3_000L, 1_000L),
            SevenDayTaskLevelConfig(2, "Lv.2", 300_000L, 5_000L, 2_000L),
            SevenDayTaskLevelConfig(3, "Lv.3", 800_000L, 8_000L, 3_500L),
            SevenDayTaskLevelConfig(4, "Lv.4", 2_000_000L, 14_000L, 6_000L),
            SevenDayTaskLevelConfig(5, "Lv.5", 5_000_000L, 24_000L, 10_000L),
            SevenDayTaskLevelConfig(6, "Lv.6", 12_000_000L, 40_000L, 18_000L),
            SevenDayTaskLevelConfig(7, "Lv.7", 25_000_000L, 70_000L, 30_000L),
            SevenDayTaskLevelConfig(8, "Lv.8", 50_000_000L, 120_000L, 55_000L)
        )

        fun defaultPlatformTasks(): List<PlatformTaskItemConfig> = listOf(
            // Invite Friends 7-Day Dual Journey
            PlatformTaskItemConfig("inv_d1", "invite_friends", "Day 1: Watch Live 10m", "Invited friend watches any live room for 10 mins", 10, 300, "COINS", 1, true),
            PlatformTaskItemConfig("inv_d2", "invite_friends", "Day 2: Follow 3 Hosts", "Friend follows 3 verified LALA LIVE hosts", 3, 350, "COINS", 2, true),
            PlatformTaskItemConfig("inv_d3", "invite_friends", "Day 3: Send 1 Lucky Gift", "Friend sends a Lucky Gift in Live or Party", 1, 400, "COINS", 3, true),
            PlatformTaskItemConfig("inv_d5", "invite_friends", "Day 5: Play Room Game", "Friend joins a Hunter or Fruit room game", 1, 550, "COINS", 5, true),
            PlatformTaskItemConfig("inv_d7", "invite_friends", "Day 7: Complete 7-Day Streak", "Dual bonus unlocked for both Inviter & Friend", 7, 1_200, "COINS", 7, true),
            PlatformTaskItemConfig("inv_topup", "invite_friends", "Friend First Top-Up Bonus", "Earn bonus when invited friend completes first recharge", 1, 7_000, "COINS", 0, true),
            PlatformTaskItemConfig("inv_host_14h", "invite_friends", "Invited Host 14h Live Milestone", "Invited host broadcasts 14 valid hours in 7 days", 14, 25_000, "GEMS", 0, true),
            // My Crush / Lala Bond Tasks
            PlatformTaskItemConfig("bond_chat", "lala_bond", "Chat with 3 New Friends", "Start genuine conversations to grow Lala Bond intimacy", 3, 500, "POINTS", 0, true),
            PlatformTaskItemConfig("bond_intimacy", "lala_bond", "Boost Intimacy Score +100", "Send gifts or chat together to raise bond tier", 100, 1_200, "POINTS", 0, true),
            PlatformTaskItemConfig("bond_event", "lala_bond", "Activate Duo Live Event", "Join a co-host or voice party with your Lala Bond partner", 1, 2_000, "POINTS", 0, true),
            // Regular User & Game Tasks
            PlatformTaskItemConfig("reg_checkin", "regular_user", "Daily Check-In Streak", "Check in daily to unlock bonus coins & level XP", 1, 200, "COINS", 0, true),
            PlatformTaskItemConfig("reg_pk", "regular_user", "Support a 1v1 PK Battle", "Join a live PK room and cheer with a gift", 1, 450, "POINTS", 0, true),
            PlatformTaskItemConfig("reg_lucky", "regular_user", "Send a Lucky Gift", "Trigger a x1–x50 Lucky Gift multiplier in any room", 1, 600, "POINTS", 0, true),
            PlatformTaskItemConfig("reg_game_room", "regular_user", "Room Game Bonus (+30 pts)", "Host or play Jungle Hunter / Coin Hunt / Sea Hunter in room", 1, 3_000, "POINTS", 0, true),
            PlatformTaskItemConfig("reg_level", "regular_user", "Level Up Milestone", "Advance your Wealth or Charm level", 1, 1_500, "POINTS", 0, true)
        )
    }
}

@Keep
@IgnoreExtraProperties
data class ReferralPolicyConfig(
    val enabled: Boolean = true,
    val maxAgencyReferralCommissionPercent: Double = 16.0,
    val directUserRegistrationBonusCoins: Long = 300L,
    val blockSelfReferral: Boolean = true,
    val requireVerifiedAccountForPayout: Boolean = true,
    val blockDuplicateReward: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class BdTierPolicyConfig(
    val tierId: String = "bd_junior",
    val title: String = "Junior BD",
    val minMonthlyGems: Long = 0L,
    val achievementBonusGems: Long = 0L,
    val monthlySalaryUsd: Double = 0.0,
    val customContract: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class GlobalBdPolicyConfig(
    val enabled: Boolean = true,
    val installment1DayOfMonth: Int = 1,
    val installment2DayOfMonth: Int = 15,
    val installment1Percent: Int = 50,
    val installment2Percent: Int = 50,
    val paidInCurrency: String = "GEMS",
    val tiers: List<BdTierPolicyConfig> = defaultBdTiers()
) {
    companion object {
        fun defaultBdTiers(): List<BdTierPolicyConfig> = listOf(
            BdTierPolicyConfig("bd_junior", "Junior", 0L, 0L, 0.0, false),
            BdTierPolicyConfig("bd_associate", "Associate", 50_000_000L, 2_000_000L, 0.0, false),
            BdTierPolicyConfig("bd_senior", "Senior", 80_000_000L, 2_750_000L, 0.0, false),
            BdTierPolicyConfig("bd_advanced", "Advanced", 100_000_000L, 3_250_000L, 0.0, false),
            BdTierPolicyConfig("bd_elite", "Elite", 200_000_000L, 5_000_000L, 200.0, false),
            BdTierPolicyConfig("bd_principal", "Principal", 500_000_000L, 7_000_000L, 500.0, false),
            BdTierPolicyConfig("bd_regional", "Regional Lead", 1_000_000_000L, 10_000_000L, 1_000.0, false),
            BdTierPolicyConfig("bd_global", "Global Partnership", 2_000_000_000L, 15_000_000L, 0.0, true)
        )
    }
}

@Keep
@IgnoreExtraProperties
data class LeaderboardRewardPolicyConfig(
    val minLiveMinutesToQualify: Int = 120,
    val manualYesterdayClaimEnabled: Boolean = true,
    val hourlyTop1BoostScore: Long = 5_000L,
    val dailyWeekdayTop1Gems: Long = 500_000L,
    val dailyWeekdayPoolUsd: Double = 330.0,
    val dailyWeekendTop1Gems: Long = 800_000L,
    val dailyWeekendPoolUsd: Double = 500.0,
    val weeklyCharmTop1Gems: Long = 5_000_000L,
    val monthlyTopAgencyBonusGems: Long = 10_000_000L
)

/**
 * Master CEO-Editable LALA LIVE Platform Policy Document.
 * Stored at `platform_policy_configs/active` and archived at `platform_policy_configs/v_{version}`.
 * Every rate, target, tier, fee, and limit is live-editable by the CEO without an APK update.
 */
@Keep
@IgnoreExtraProperties
data class PlatformPolicyConfig(
    val id: String = "active",
    val version: Int = 1,
    val status: String = "active", // draft | approved | active
    val effectiveDateIso: String = "2026-01-01",
    val effectiveFromMillis: Long = 0L,
    val changeSummary: String = "Initial LALA LIVE Policy System v1",
    val approvedByUid: String = "",
    val approvedByName: String = "CEO",
    val agentLevels: List<AgentLevelConfig> = defaultFiveAgentLevels(),
    val agencyPolicy: AgencyTierPolicyConfig = AgencyTierPolicyConfig(),
    val hostPolicy: HostCommissionPolicyConfig = HostCommissionPolicyConfig(),
    val giftDistribution: GiftDistributionPolicyConfig = GiftDistributionPolicyConfig(),
    val exchangePolicy: CoinGemExchangePolicyConfig = CoinGemExchangePolicyConfig(),
    val revenueTopUpPolicy: PlatformRevenueTopUpPolicyConfig = PlatformRevenueTopUpPolicyConfig(),
    val withdrawalPolicy: WithdrawalPolicyConfig = WithdrawalPolicyConfig(),
    val taskPolicy: TaskRewardPolicyConfig = TaskRewardPolicyConfig(),
    val referralPolicy: ReferralPolicyConfig = ReferralPolicyConfig(),
    val bdPolicy: GlobalBdPolicyConfig = GlobalBdPolicyConfig(),
    val leaderboardPolicy: LeaderboardRewardPolicyConfig = LeaderboardRewardPolicyConfig(),
    @ServerTimestamp
    val updatedAt: Timestamp? = null
) {
    companion object {
        /**
         * Custom 5-Level Agent Commission Structure (A1–A5) per LALA LIVE requirement.
         * Editable live by CEO in `admin-web` Policy Center; never hardcoded into transactions.
         */
        fun defaultFiveAgentLevels(): List<AgentLevelConfig> = listOf(
            AgentLevelConfig(
                levelCode = "A1",
                displayName = "A1 Starter Agent",
                commissionPercent = 4.0,
                monthlyIncomeTargetGems = 0L,
                minActiveHosts = 1,
                qualificationConditions = "Approved LALA LIVE Agent with >= 1 verified host",
                upgradeConditions = "Reach 5,000,000 monthly eligible team gems",
                downgradeConditions = "Base level (no downgrade)",
                goldenBonusSharePercent = 20,
                paymentFrequency = "hourly_and_monthly",
                active = true
            ),
            AgentLevelConfig(
                levelCode = "A2",
                displayName = "A2 Rising Agent",
                commissionPercent = 8.0,
                monthlyIncomeTargetGems = 5_000_000L,
                minActiveHosts = 3,
                qualificationConditions = "5M+ monthly team gems & 3+ active hosts",
                upgradeConditions = "Reach 15,000,000 monthly eligible team gems",
                downgradeConditions = "Below 3M gems for 2 consecutive months",
                goldenBonusSharePercent = 40,
                paymentFrequency = "hourly_and_monthly",
                active = true
            ),
            AgentLevelConfig(
                levelCode = "A3",
                displayName = "A3 Senior Agent",
                commissionPercent = 12.0,
                monthlyIncomeTargetGems = 15_000_000L,
                minActiveHosts = 7,
                qualificationConditions = "15M+ monthly team gems & 7+ active hosts",
                upgradeConditions = "Reach 40,000,000 monthly eligible team gems",
                downgradeConditions = "Below 10M gems for 2 consecutive months",
                goldenBonusSharePercent = 60,
                paymentFrequency = "hourly_and_monthly",
                active = true
            ),
            AgentLevelConfig(
                levelCode = "A4",
                displayName = "A4 Executive Agent",
                commissionPercent = 16.0,
                monthlyIncomeTargetGems = 40_000_000L,
                minActiveHosts = 15,
                qualificationConditions = "40M+ monthly team gems & 15+ active hosts",
                upgradeConditions = "Reach 100,000,000 monthly eligible team gems",
                downgradeConditions = "Below 25M gems for 2 consecutive months",
                goldenBonusSharePercent = 80,
                paymentFrequency = "hourly_and_monthly",
                active = true
            ),
            AgentLevelConfig(
                levelCode = "A5",
                displayName = "A5 Royal Partner Agent",
                commissionPercent = 20.0,
                monthlyIncomeTargetGems = 100_000_000L,
                minActiveHosts = 25,
                qualificationConditions = "100M+ monthly team gems & 25+ active hosts",
                upgradeConditions = "Highest custom agent tier",
                downgradeConditions = "Below 60M gems for 2 consecutive months",
                goldenBonusSharePercent = 100,
                paymentFrequency = "hourly_and_monthly",
                active = true
            )
        )
    }
}

// --- TRANSACTION & LEDGER RECORDS FOR POLICY MODULES ---

@Keep
@IgnoreExtraProperties
data class ExchangeTransactionRecord(
    val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val targetWalletType: String = "user_coins", // user_coins | agency_tradable_coins
    val gemsSpent: Long = 0L,
    val tierLabel: String = "",
    val appliedMultiplier: Double = 0.94,
    val feeGems: Long = 0L,
    val coinsCredited: Long = 0L,
    val policyVersion: Int = 1,
    val status: String = "completed",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TaskClaimRecord(
    val id: String = "",
    val userId: String = "",
    val taskId: String = "",
    val category: String = "",
    val title: String = "",
    val rewardAmount: Long = 0L,
    val rewardCurrency: String = "COINS",
    val cycleKey: String = "",
    val policyVersion: Int = 1,
    val status: String = "claimed",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GoldenHostApplicationRecord(
    val id: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val hostLalaId: String = "",
    val agencyUid: String = "",
    val agencyName: String = "",
    val avgDailyLiveMinutes: Int = 60,
    val weeklyTargetTier: String = "Starter",
    val note: String = "",
    val status: String = "pending", // pending | approved | rejected
    val createdAtMillis: Long = 0L,
    @ServerTimestamp
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReferralRecord(
    val id: String = "",
    val inviterUid: String = "",
    val inviterCode: String = "",
    val inviteeUid: String = "",
    val inviteeName: String = "",
    val referralType: String = "user", // user | host | agent | agency
    val stage: String = "registered", // registered | verified | active_7d | qualified | paid
    val rewardEarnedCoins: Long = 0L,
    val antiFraudPassed: Boolean = true,
    val createdAtMillis: Long = 0L,
    @ServerTimestamp
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HostViolationRecord(
    val id: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val agencyUid: String = "",
    val violationType: String = "",
    val penaltySummary: String = "",
    val reason: String = "",
    val evidenceUrl: String = "",
    val penaltyDiamonds: Long = 0L,
    val banDurationHours: Int = 0,
    val permanentBan: Boolean = false,
    val banExpiresAtMillis: Long = 0L,
    val status: String = "active",
    val issuedByUid: String = "",
    val issuedByName: String = "",
    val severity: String = "warning", // warning | fine | suspend | ban
    val createdAtMillis: Long = 0L,
    @ServerTimestamp
    val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaderboardClaimRecord(
    val id: String = "",
    val userId: String = "",
    val boardType: String = "daily_charm",
    val cycleDateKey: String = "",
    val rankPosition: Int = 1,
    val rewardGems: Long = 0L,
    val status: String = "claimed",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp
    val createdAt: Timestamp? = null
)

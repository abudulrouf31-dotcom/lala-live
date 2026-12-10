/**
 * Master LALA LIVE Platform Policy Types & Default Seed (18-Section CEO Configuration Center).
 * Mirrors `PlatformPolicyModels.kt` 1:1 so Android, Web CEO Panel, Cloud Functions, and Firestore Rules
 * read and write the exact same live schema at `platform_policy_configs/active`.
 */

export interface AgentLevelConfig {
  levelCode: "A1" | "A2" | "A3" | "A4" | "A5";
  displayName: string;
  commissionPercent: number;
  monthlyIncomeTargetGems: number;
  minActiveHosts: number;
  qualificationConditions: string;
  upgradeConditions: string;
  downgradeConditions: string;
  parentOverrideEnabled: boolean;
  childCommissionEnabled: boolean;
  goldenBonusSharePercent: number;
  paymentFrequency: string;
  active: boolean;
}

export interface AgencyTierPolicyConfig {
  tierId: string;
  label: string;
  minMonthlyGems: number;
  overrideCapPercent: number;
  minActiveHostsPer30Days: number;
  newHostDirectAddDays: number;
  hostLeaveCooldownDays: number;
  inactiveAgentAutoReleaseDays: number;
}

export interface HostCommissionPolicyConfig {
  regularGiftHostPercent: number;
  partyGiftHostPercent: number;
  chatGiftHostPercent: number;
  guardianHostSharePercent: number;
  luckyGiftHostBonusPercent: number;
  luckyGiftMultipliers: number[];
  privateCallGemsPerMinute: number;
  maleHostLiveMinLevel: number;
  maleHostPartyMinLevel: number;
  validLiveDayMinMinutes: number;
  requireFaceVerificationForLive: boolean;
  requireProfileAndCoverForLive: boolean;
}

export interface GiftDistributionPolicyConfig {
  customDistributionActive: boolean;
  hostPercent: number;
  agencyPercent: number;
  agentPercent: number;
  platformPercent: number;
  preventDoubleCommission: boolean;
}

export interface ExchangeTierRule {
  tierId: string;
  label: string;
  minGems: number;
  maxGems: number; // 0 = unlimited
  coinMultiplier: number;
  enabled: boolean;
}

export interface CoinGemExchangePolicyConfig {
  enabled: boolean;
  allowUserWalletExchange: boolean;
  allowAgencyTradableExchange: boolean;
  minExchangeGems: number;
  maxExchangeGems: number;
  exchangeFeePercent: number;
  baseRatioBelowFirstTier: number;
  tiers: ExchangeTierRule[];
}

export interface PlatformRevenueTopUpPolicyConfig {
  regularUserCoinsPerUsd: number;
  regularAgentCoinsPerUsd: number;
  coinSellerMinCoinsPerUsd: number;
  coinSellerMaxCoinsPerUsd: number;
  coinSellerSingleTopUpThresholdUsd: number;
  roomGamePlayerBonusPoints: number;
  inviteGamePlayerBonusPoints: number;
}

export interface PaymentMethodPolicyConfig {
  methodId: string;
  displayName: string;
  region: string;
  currencyCode: string;
  feePercent: number;
  minFeeUsd: number;
  taxPercent: number;
  slaLabel: string;
  minUsdOverride: number;
  maxUsdOverride: number;
  enabled: boolean;
}

export interface WithdrawalPolicyConfig {
  gemsPerUsd: number;
  pointsPerGem: number;
  minWithdrawalUsd: number;
  maxWithdrawalUsd: number;
  dailyLimitUsd: number;
  weeklyLimitUsd: number;
  monthlyLimitUsd: number;
  defaultProcessingSla: string;
  currencyRatesPerUsd: Record<string, number>;
  paymentMethods: PaymentMethodPolicyConfig[];
}

export interface GoldenHostTaskTierConfig {
  tierId: string;
  tierGroup: string;
  label: string;
  requiredValidDays: number;
  requiredRegularGems: number;
  requiredLuckyGems: number;
  hostRewardGems: number;
  agentBonusGems: number;
  doubleOnLuckyTarget: boolean;
}

export interface SevenDayTaskLevelConfig {
  level: number;
  label: string;
  rolling7DayMinGems: number;
  hourlyRewardGems: number;
  dailyLuckyBonusGems: number;
}

export interface PlatformTaskItemConfig {
  taskId: string;
  category: "golden_host" | "seven_day" | "invite_friends" | "lala_bond" | "regular_user";
  title: string;
  description: string;
  targetCount: number;
  rewardAmount: number;
  rewardCurrency: "COINS" | "GEMS" | "POINTS";
  dayNumber: number;
  enabled: boolean;
}

export interface TaskRewardPolicyConfig {
  goldenHostCycleTimezone: string;
  goldenHostClaimWindow: string;
  goldenHostRule1DoubleLucky: boolean;
  goldenHostRule2IndependentTracks: boolean;
  goldenHostTiers: GoldenHostTaskTierConfig[];
  sevenDayTaskLevels: SevenDayTaskLevelConfig[];
  inviteDualOnboardingMaxCoins: number;
  inviteTopUpMaxBonusCoins: number;
  inviteHostActivityMaxGems: number;
  tasks: PlatformTaskItemConfig[];
}

export interface ReferralPolicyConfig {
  enabled: boolean;
  maxAgencyReferralCommissionPercent: number;
  directUserRegistrationBonusCoins: number;
  blockSelfReferral: boolean;
  requireVerifiedAccountForPayout: boolean;
  blockDuplicateReward: boolean;
}

export interface BdTierPolicyConfig {
  tierId: string;
  title: string;
  minMonthlyGems: number;
  achievementBonusGems: number;
  monthlySalaryUsd: number;
  customContract: boolean;
}

export interface GlobalBdPolicyConfig {
  enabled: boolean;
  installment1DayOfMonth: number;
  installment2DayOfMonth: number;
  installment1Percent: number;
  installment2Percent: number;
  paidInCurrency: string;
  tiers: BdTierPolicyConfig[];
}

export interface LeaderboardRewardPolicyConfig {
  minLiveMinutesToQualify: number;
  manualYesterdayClaimEnabled: boolean;
  hourlyTop1BoostScore: number;
  dailyWeekdayTop1Gems: number;
  dailyWeekdayPoolUsd: number;
  dailyWeekendTop1Gems: number;
  dailyWeekendPoolUsd: number;
  weeklyCharmTop1Gems: number;
  monthlyTopAgencyBonusGems: number;
}

export interface PlatformPolicyConfig {
  id: string;
  version: number;
  status: "draft" | "approved" | "active";
  effectiveDateIso: string;
  effectiveFromMillis: number;
  changeSummary: string;
  approvedByUid: string;
  approvedByName: string;
  agentLevels: AgentLevelConfig[];
  agencyPolicy: AgencyTierPolicyConfig;
  hostPolicy: HostCommissionPolicyConfig;
  giftDistribution: GiftDistributionPolicyConfig;
  exchangePolicy: CoinGemExchangePolicyConfig;
  revenueTopUpPolicy: PlatformRevenueTopUpPolicyConfig;
  withdrawalPolicy: WithdrawalPolicyConfig;
  taskPolicy: TaskRewardPolicyConfig;
  referralPolicy: ReferralPolicyConfig;
  bdPolicy: GlobalBdPolicyConfig;
  leaderboardPolicy: LeaderboardRewardPolicyConfig;
  updatedAtMillis?: number;
}

export interface PolicyAuditLogRecord {
  id: string;
  policyVersion: number;
  action: string;
  section: string;
  actorUid: string;
  actorName: string;
  actorEmail: string;
  effectiveDateIso: string;
  summary: string;
  previousVersion: number;
  createdAtMillis: number;
}

export interface GoldenHostApplicationRecord {
  id: string;
  hostUid: string;
  hostName: string;
  hostLalaId: string;
  agencyUid: string;
  agencyName: string;
  avgDailyLiveMinutes: number;
  weeklyTargetTier: string;
  note: string;
  status: "pending" | "approved" | "rejected";
  reviewNote?: string;
  createdAtMillis: number;
}

export interface ExchangeTransactionRecord {
  id: string;
  userId: string;
  userName: string;
  targetWalletType: string;
  gemsSpent: number;
  tierLabel: string;
  appliedMultiplier: number;
  feeGems: number;
  coinsCredited: number;
  policyVersion: number;
  status: string;
  createdAtMillis: number;
}

export interface HostViolationRecord {
  id: string;
  hostUid: string;
  hostName: string;
  agencyUid: string;
  violationType: string;
  penaltySummary: string;
  severity: "warning" | "minor" | "major" | "ban";
  createdAtMillis: number;
}

export type WithdrawalSixStatus =
  | "pending"
  | "under_review"
  | "approved"
  | "processing"
  | "paid"
  | "rejected";

export function createDefaultPlatformPolicy(): PlatformPolicyConfig {
  return {
    id: "active",
    version: 1,
    status: "active",
    effectiveDateIso: new Date().toISOString().slice(0, 10),
    effectiveFromMillis: Date.now(),
    changeSummary: "Initial LALA LIVE Policy System v1",
    approvedByUid: "",
    approvedByName: "CEO",
    agentLevels: [
      {
        levelCode: "A1",
        displayName: "A1 Starter Agent",
        commissionPercent: 4,
        monthlyIncomeTargetGems: 0,
        minActiveHosts: 1,
        qualificationConditions: "Approved LALA LIVE Agent with >= 1 verified host",
        upgradeConditions: "Reach 5,000,000 monthly eligible team gems",
        downgradeConditions: "Base level (no downgrade)",
        parentOverrideEnabled: true,
        childCommissionEnabled: true,
        goldenBonusSharePercent: 20,
        paymentFrequency: "hourly_and_monthly",
        active: true,
      },
      {
        levelCode: "A2",
        displayName: "A2 Rising Agent",
        commissionPercent: 8,
        monthlyIncomeTargetGems: 5_000_000,
        minActiveHosts: 3,
        qualificationConditions: "5M+ monthly team gems & 3+ active hosts",
        upgradeConditions: "Reach 15,000,000 monthly eligible team gems",
        downgradeConditions: "Below 3M gems for 2 consecutive months",
        parentOverrideEnabled: true,
        childCommissionEnabled: true,
        goldenBonusSharePercent: 40,
        paymentFrequency: "hourly_and_monthly",
        active: true,
      },
      {
        levelCode: "A3",
        displayName: "A3 Senior Agent",
        commissionPercent: 12,
        monthlyIncomeTargetGems: 15_000_000,
        minActiveHosts: 7,
        qualificationConditions: "15M+ monthly team gems & 7+ active hosts",
        upgradeConditions: "Reach 40,000,000 monthly eligible team gems",
        downgradeConditions: "Below 10M gems for 2 consecutive months",
        parentOverrideEnabled: true,
        childCommissionEnabled: true,
        goldenBonusSharePercent: 60,
        paymentFrequency: "hourly_and_monthly",
        active: true,
      },
      {
        levelCode: "A4",
        displayName: "A4 Executive Agent",
        commissionPercent: 16,
        monthlyIncomeTargetGems: 40_000_000,
        minActiveHosts: 15,
        qualificationConditions: "40M+ monthly team gems & 15+ active hosts",
        upgradeConditions: "Reach 100,000,000 monthly eligible team gems",
        downgradeConditions: "Below 25M gems for 2 consecutive months",
        parentOverrideEnabled: true,
        childCommissionEnabled: true,
        goldenBonusSharePercent: 80,
        paymentFrequency: "hourly_and_monthly",
        active: true,
      },
      {
        levelCode: "A5",
        displayName: "A5 Royal Partner Agent",
        commissionPercent: 20,
        monthlyIncomeTargetGems: 100_000_000,
        minActiveHosts: 25,
        qualificationConditions: "100M+ monthly team gems & 25+ active hosts",
        upgradeConditions: "Highest custom agent tier",
        downgradeConditions: "Below 60M gems for 2 consecutive months",
        parentOverrideEnabled: true,
        childCommissionEnabled: true,
        goldenBonusSharePercent: 100,
        paymentFrequency: "hourly_and_monthly",
        active: true,
      },
    ],
    agencyPolicy: {
      tierId: "agency_starter",
      label: "Standard LALA Agency",
      minMonthlyGems: 0,
      overrideCapPercent: 20,
      minActiveHostsPer30Days: 7,
      newHostDirectAddDays: 7,
      hostLeaveCooldownDays: 14,
      inactiveAgentAutoReleaseDays: 14,
    },
    hostPolicy: {
      regularGiftHostPercent: 70,
      partyGiftHostPercent: 70,
      chatGiftHostPercent: 70,
      guardianHostSharePercent: 70,
      luckyGiftHostBonusPercent: 4,
      luckyGiftMultipliers: [1, 2, 3, 5, 8, 10, 50],
      privateCallGemsPerMinute: 1_400,
      maleHostLiveMinLevel: 10,
      maleHostPartyMinLevel: 5,
      validLiveDayMinMinutes: 60,
      requireFaceVerificationForLive: false,
      requireProfileAndCoverForLive: false,
    },
    giftDistribution: {
      customDistributionActive: false,
      hostPercent: 70,
      agencyPercent: 0,
      agentPercent: 0,
      platformPercent: 30,
      preventDoubleCommission: true,
    },
    exchangePolicy: {
      enabled: true,
      allowUserWalletExchange: true,
      allowAgencyTradableExchange: true,
      minExchangeGems: 100_000,
      maxExchangeGems: 50_000_000,
      exchangeFeePercent: 0,
      baseRatioBelowFirstTier: 0.9,
      tiers: [
        { tierId: "ex_3", label: "10M+ Gems (VIP)", minGems: 10_000_001, maxGems: 0, coinMultiplier: 0.99, enabled: true },
        { tierId: "ex_2", label: "500K – 10M Gems", minGems: 500_001, maxGems: 10_000_000, coinMultiplier: 0.96, enabled: true },
        { tierId: "ex_1", label: "100K – 500K Gems", minGems: 100_000, maxGems: 500_000, coinMultiplier: 0.94, enabled: true },
      ],
    },
    revenueTopUpPolicy: {
      regularUserCoinsPerUsd: 8_200,
      regularAgentCoinsPerUsd: 9_100,
      coinSellerMinCoinsPerUsd: 9_700,
      coinSellerMaxCoinsPerUsd: 9_900,
      coinSellerSingleTopUpThresholdUsd: 1_000,
      roomGamePlayerBonusPoints: 30,
      inviteGamePlayerBonusPoints: 20,
    },
    withdrawalPolicy: {
      gemsPerUsd: 10_000,
      pointsPerGem: 1,
      minWithdrawalUsd: 10,
      maxWithdrawalUsd: 2_000,
      dailyLimitUsd: 2_000,
      weeklyLimitUsd: 5_000,
      monthlyLimitUsd: 20_000,
      defaultProcessingSla: "Within 24 Hours",
      currencyRatesPerUsd: {
        USD: 1,
        PKR: 271.3,
        INR: 84,
        BDT: 119.5,
        NPR: 134,
        PHP: 58,
        AED: 3.67,
        SAR: 3.75,
        GBP: 0.79,
        EUR: 0.92,
        VND: 25_400,
        BRL: 5.75,
      },
      paymentMethods: [
        { methodId: "usdt_binance", displayName: "USDT (Binance)", region: "Global", currencyCode: "USD", feePercent: 1.5, minFeeUsd: 1.5, taxPercent: 0, slaLabel: "Within 24 Hours", minUsdOverride: 0, maxUsdOverride: 0, enabled: true },
        { methodId: "usdt_binance_pay", displayName: "USDT Binance Pay", region: "Global", currencyCode: "USD", feePercent: 1.5, minFeeUsd: 1.5, taxPercent: 0, slaLabel: "Instant – 24 Hours", minUsdOverride: 0, maxUsdOverride: 0, enabled: true },
        { methodId: "usdt_trc20", displayName: "USDT (TRC20)", region: "Global", currencyCode: "USD", feePercent: 1.5, minFeeUsd: 1.5, taxPercent: 0, slaLabel: "1–6 Hours", minUsdOverride: 0, maxUsdOverride: 0, enabled: true },
        { methodId: "jazzcash", displayName: "JazzCash", region: "Pakistan", currencyCode: "PKR", feePercent: 1.5, minFeeUsd: 1.5, taxPercent: 0, slaLabel: "1–12 Hours", minUsdOverride: 0, maxUsdOverride: 0, enabled: true },
        { methodId: "easypaisa", displayName: "EasyPaisa", region: "Pakistan", currencyCode: "PKR", feePercent: 1.5, minFeeUsd: 1.5, taxPercent: 0, slaLabel: "1–12 Hours", minUsdOverride: 0, maxUsdOverride: 0, enabled: true },
        { methodId: "bank_transfer", displayName: "Bank Transfer", region: "Global", currencyCode: "USD", feePercent: 2.0, minFeeUsd: 1.5, taxPercent: 0, slaLabel: "12–24 Hours", minUsdOverride: 0, maxUsdOverride: 0, enabled: true },
        { methodId: "epay", displayName: "Epay", region: "Global", currencyCode: "USD", feePercent: 1.5, minFeeUsd: 1.5, taxPercent: 0, slaLabel: "2–12 Hours", minUsdOverride: 0, maxUsdOverride: 0, enabled: true },
        { methodId: "gcash", displayName: "GCash", region: "Philippines", currencyCode: "PHP", feePercent: 1.5, minFeeUsd: 1.5, taxPercent: 0, slaLabel: "1–12 Hours", minUsdOverride: 0, maxUsdOverride: 0, enabled: true },
        { methodId: "upi_india", displayName: "UPI / Paytm / PhonePe", region: "India", currencyCode: "INR", feePercent: 1.5, minFeeUsd: 1.5, taxPercent: 0, slaLabel: "1–12 Hours", minUsdOverride: 0, maxUsdOverride: 0, enabled: true },
        { methodId: "momo_vn", displayName: "MoMo", region: "Vietnam", currencyCode: "VND", feePercent: 1.5, minFeeUsd: 1.5, taxPercent: 0, slaLabel: "1–12 Hours", minUsdOverride: 0, maxUsdOverride: 0, enabled: true },
        { methodId: "pix_br", displayName: "Pix", region: "Brazil", currencyCode: "BRL", feePercent: 1.5, minFeeUsd: 1.5, taxPercent: 0, slaLabel: "1–12 Hours", minUsdOverride: 0, maxUsdOverride: 0, enabled: true },
      ],
    },
    taskPolicy: {
      goldenHostCycleTimezone: "GMT+8",
      goldenHostClaimWindow: "Mondays 12:00 GMT+8",
      goldenHostRule1DoubleLucky: true,
      goldenHostRule2IndependentTracks: true,
      goldenHostTiers: [
        { tierId: "gh_starter", tierGroup: "Starter", label: "Starter Golden Host", requiredValidDays: 5, requiredRegularGems: 500_000, requiredLuckyGems: 200_000, hostRewardGems: 60_000, agentBonusGems: 15_000, doubleOnLuckyTarget: true },
        { tierId: "gh_growth", tierGroup: "Growth", label: "Growth Golden Host", requiredValidDays: 5, requiredRegularGems: 1_500_000, requiredLuckyGems: 500_000, hostRewardGems: 180_000, agentBonusGems: 45_000, doubleOnLuckyTarget: true },
        { tierId: "gh_advanced", tierGroup: "Advanced", label: "Advanced Golden Host", requiredValidDays: 6, requiredRegularGems: 4_000_000, requiredLuckyGems: 1_200_000, hostRewardGems: 480_000, agentBonusGems: 120_000, doubleOnLuckyTarget: true },
        { tierId: "gh_elite", tierGroup: "Elite", label: "Elite Golden Host", requiredValidDays: 6, requiredRegularGems: 10_000_000, requiredLuckyGems: 3_000_000, hostRewardGems: 1_250_000, agentBonusGems: 320_000, doubleOnLuckyTarget: true },
        { tierId: "gh_legend", tierGroup: "Golden2", label: "Crown Golden Host", requiredValidDays: 7, requiredRegularGems: 25_000_000, requiredLuckyGems: 8_000_000, hostRewardGems: 3_200_000, agentBonusGems: 800_000, doubleOnLuckyTarget: true },
      ],
      sevenDayTaskLevels: [
        { level: 0, label: "Lv.0", rolling7DayMinGems: 0, hourlyRewardGems: 1_500, dailyLuckyBonusGems: 500 },
        { level: 1, label: "Lv.1", rolling7DayMinGems: 100_000, hourlyRewardGems: 3_000, dailyLuckyBonusGems: 1_000 },
        { level: 2, label: "Lv.2", rolling7DayMinGems: 300_000, hourlyRewardGems: 5_000, dailyLuckyBonusGems: 2_000 },
        { level: 3, label: "Lv.3", rolling7DayMinGems: 800_000, hourlyRewardGems: 8_000, dailyLuckyBonusGems: 3_500 },
        { level: 4, label: "Lv.4", rolling7DayMinGems: 2_000_000, hourlyRewardGems: 14_000, dailyLuckyBonusGems: 6_000 },
        { level: 5, label: "Lv.5", rolling7DayMinGems: 5_000_000, hourlyRewardGems: 24_000, dailyLuckyBonusGems: 10_000 },
        { level: 6, label: "Lv.6", rolling7DayMinGems: 12_000_000, hourlyRewardGems: 40_000, dailyLuckyBonusGems: 18_000 },
        { level: 7, label: "Lv.7", rolling7DayMinGems: 25_000_000, hourlyRewardGems: 70_000, dailyLuckyBonusGems: 30_000 },
        { level: 8, label: "Lv.8", rolling7DayMinGems: 50_000_000, hourlyRewardGems: 120_000, dailyLuckyBonusGems: 55_000 },
      ],
      inviteDualOnboardingMaxCoins: 2_800,
      inviteTopUpMaxBonusCoins: 7_000,
      inviteHostActivityMaxGems: 230_100,
      tasks: [
        { taskId: "inv_d1", category: "invite_friends", title: "Day 1: Watch Live 10m", description: "Invited friend watches any live room for 10 mins", targetCount: 10, rewardAmount: 300, rewardCurrency: "COINS", dayNumber: 1, enabled: true },
        { taskId: "inv_d2", category: "invite_friends", title: "Day 2: Follow 3 Hosts", description: "Friend follows 3 verified LALA LIVE hosts", targetCount: 3, rewardAmount: 350, rewardCurrency: "COINS", dayNumber: 2, enabled: true },
        { taskId: "inv_d3", category: "invite_friends", title: "Day 3: Send 1 Lucky Gift", description: "Friend sends a Lucky Gift in Live or Party", targetCount: 1, rewardAmount: 400, rewardCurrency: "COINS", dayNumber: 3, enabled: true },
        { taskId: "inv_d5", category: "invite_friends", title: "Day 5: Play Room Game", description: "Friend joins a Hunter or Fruit room game", targetCount: 1, rewardAmount: 550, rewardCurrency: "COINS", dayNumber: 5, enabled: true },
        { taskId: "inv_d7", category: "invite_friends", title: "Day 7: Complete 7-Day Streak", description: "Dual bonus unlocked for both Inviter & Friend", targetCount: 7, rewardAmount: 1_200, rewardCurrency: "COINS", dayNumber: 7, enabled: true },
        { taskId: "inv_topup", category: "invite_friends", title: "Friend First Top-Up Bonus", description: "Earn bonus when invited friend completes first recharge", targetCount: 1, rewardAmount: 7_000, rewardCurrency: "COINS", dayNumber: 0, enabled: true },
        { taskId: "inv_host_14h", category: "invite_friends", title: "Invited Host 14h Live Milestone", description: "Invited host broadcasts 14 valid hours in 7 days", targetCount: 14, rewardAmount: 25_000, rewardCurrency: "GEMS", dayNumber: 0, enabled: true },
        { taskId: "bond_chat", category: "lala_bond", title: "Chat with 3 New Friends", description: "Start genuine conversations to grow Lala Bond intimacy", targetCount: 3, rewardAmount: 500, rewardCurrency: "POINTS", dayNumber: 0, enabled: true },
        { taskId: "bond_intimacy", category: "lala_bond", title: "Boost Intimacy Score +100", description: "Send gifts or chat together to raise bond tier", targetCount: 100, rewardAmount: 1_200, rewardCurrency: "POINTS", dayNumber: 0, enabled: true },
        { taskId: "bond_event", category: "lala_bond", title: "Activate Duo Live Event", description: "Join a co-host or voice party with your Lala Bond partner", targetCount: 1, rewardAmount: 2_000, rewardCurrency: "POINTS", dayNumber: 0, enabled: true },
        { taskId: "reg_checkin", category: "regular_user", title: "Daily Check-In Streak", description: "Check in daily to unlock bonus coins & level XP", targetCount: 1, rewardAmount: 200, rewardCurrency: "COINS", dayNumber: 0, enabled: true },
        { taskId: "reg_pk", category: "regular_user", title: "Support a 1v1 PK Battle", description: "Join a live PK room and cheer with a gift", targetCount: 1, rewardAmount: 450, rewardCurrency: "POINTS", dayNumber: 0, enabled: true },
        { taskId: "reg_lucky", category: "regular_user", title: "Send a Lucky Gift", description: "Trigger a x1–x50 Lucky Gift multiplier in any room", targetCount: 1, rewardAmount: 600, rewardCurrency: "POINTS", dayNumber: 0, enabled: true },
        { taskId: "reg_game_room", category: "regular_user", title: "Room Game Bonus (+30 pts)", description: "Host or play Jungle Hunter / Coin Hunt / Sea Hunter in room", targetCount: 1, rewardAmount: 3_000, rewardCurrency: "POINTS", dayNumber: 0, enabled: true },
        { taskId: "reg_level", category: "regular_user", title: "Level Up Milestone", description: "Advance your Wealth or Charm level", targetCount: 1, rewardAmount: 1_500, rewardCurrency: "POINTS", dayNumber: 0, enabled: true },
      ],
    },
    referralPolicy: {
      enabled: true,
      maxAgencyReferralCommissionPercent: 16,
      directUserRegistrationBonusCoins: 300,
      blockSelfReferral: true,
      requireVerifiedAccountForPayout: true,
      blockDuplicateReward: true,
    },
    bdPolicy: {
      enabled: true,
      installment1DayOfMonth: 1,
      installment2DayOfMonth: 15,
      installment1Percent: 50,
      installment2Percent: 50,
      paidInCurrency: "GEMS",
      tiers: [
        { tierId: "bd_junior", title: "Junior", minMonthlyGems: 0, achievementBonusGems: 0, monthlySalaryUsd: 0, customContract: false },
        { tierId: "bd_associate", title: "Associate", minMonthlyGems: 50_000_000, achievementBonusGems: 2_000_000, monthlySalaryUsd: 0, customContract: false },
        { tierId: "bd_senior", title: "Senior", minMonthlyGems: 80_000_000, achievementBonusGems: 2_750_000, monthlySalaryUsd: 0, customContract: false },
        { tierId: "bd_advanced", title: "Advanced", minMonthlyGems: 100_000_000, achievementBonusGems: 3_250_000, monthlySalaryUsd: 0, customContract: false },
        { tierId: "bd_elite", title: "Elite", minMonthlyGems: 200_000_000, achievementBonusGems: 5_000_000, monthlySalaryUsd: 200, customContract: false },
        { tierId: "bd_principal", title: "Principal", minMonthlyGems: 500_000_000, achievementBonusGems: 7_000_000, monthlySalaryUsd: 500, customContract: false },
        { tierId: "bd_regional", title: "Regional Lead", minMonthlyGems: 1_000_000_000, achievementBonusGems: 10_000_000, monthlySalaryUsd: 1_000, customContract: false },
        { tierId: "bd_global", title: "Global Partnership", minMonthlyGems: 2_000_000_000, achievementBonusGems: 15_000_000, monthlySalaryUsd: 0, customContract: true },
      ],
    },
    leaderboardPolicy: {
      minLiveMinutesToQualify: 120,
      manualYesterdayClaimEnabled: true,
      hourlyTop1BoostScore: 5_000,
      dailyWeekdayTop1Gems: 500_000,
      dailyWeekdayPoolUsd: 330,
      dailyWeekendTop1Gems: 800_000,
      dailyWeekendPoolUsd: 500,
      weeklyCharmTop1Gems: 5_000_000,
      monthlyTopAgencyBonusGems: 10_000_000,
    },
  };
}

export function validatePolicyBeforePublish(policy: PlatformPolicyConfig): string[] {
  const errors: string[] = [];
  const expectedCodes = ["A1", "A2", "A3", "A4", "A5"];
  const codes = policy.agentLevels.map((l) => l.levelCode);
  if (codes.length !== 5 || expectedCodes.some((c, i) => codes[i] !== c)) {
    errors.push("Agent commission table must contain exactly 5 ordered levels: A1, A2, A3, A4, A5.");
  }
  for (let i = 0; i < policy.agentLevels.length; i++) {
    const lvl = policy.agentLevels[i];
    if (lvl.commissionPercent < 0 || lvl.commissionPercent > 100) {
      errors.push(`${lvl.levelCode} commission must be between 0% and 100%.`);
    }
    if (i > 0 && lvl.monthlyIncomeTargetGems < policy.agentLevels[i - 1].monthlyIncomeTargetGems) {
      errors.push(`${lvl.levelCode} monthly gem target cannot be lower than ${policy.agentLevels[i - 1].levelCode}.`);
    }
  }
  const g = policy.giftDistribution;
  const sum = Number((g.hostPercent + g.agencyPercent + g.agentPercent + g.platformPercent).toFixed(2));
  if (Math.abs(sum - 100) > 0.01) {
    errors.push(`Gift distribution must sum to 100% (currently ${sum}%).`);
  }
  if (g.hostPercent < 0 || g.agencyPercent < 0 || g.agentPercent < 0 || g.platformPercent < 0) {
    errors.push("Gift distribution percentages cannot be negative.");
  }
  if (policy.withdrawalPolicy.gemsPerUsd <= 0) {
    errors.push("Withdrawal Gems per USD must be greater than 0.");
  }
  if (policy.withdrawalPolicy.minWithdrawalUsd <= 0 || policy.withdrawalPolicy.minWithdrawalUsd > policy.withdrawalPolicy.maxWithdrawalUsd) {
    errors.push("Minimum withdrawal USD must be > 0 and <= Maximum withdrawal USD.");
  }
  for (const tier of policy.exchangePolicy.tiers) {
    if (tier.coinMultiplier <= 0 || tier.coinMultiplier > 1.0) {
      errors.push(`Exchange tier ${tier.label} multiplier (${tier.coinMultiplier}) must be in (0, 1.0] to prevent coin minting.`);
    }
  }
  if (policy.bdPolicy.installment1Percent + policy.bdPolicy.installment2Percent !== 100) {
    errors.push("Global BD 1st & 15th installment percentages must total 100%.");
  }
  return errors;
}

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  validatePlatformPolicyConfig,
  resolveAgentLevelA1ToA5,
  computeParentChildAgentOverride,
  computeUnifiedGiftDistribution,
  computeTieredGemToCoinExchange,
  computeWithdrawalQuote,
  evaluateGoldenHostWeeklyReward,
  validateReferralEligibility,
} = require("./policy.logic");

function samplePolicy() {
  return {
    version: 2,
    agentLevels: [
      { levelCode: "A1", commissionPercent: 4, monthlyIncomeTargetGems: 0, minActiveHosts: 1, parentOverrideEnabled: true, childCommissionEnabled: true, goldenBonusSharePercent: 20, active: true },
      { levelCode: "A2", commissionPercent: 8, monthlyIncomeTargetGems: 5_000_000, minActiveHosts: 3, parentOverrideEnabled: true, childCommissionEnabled: true, goldenBonusSharePercent: 40, active: true },
      { levelCode: "A3", commissionPercent: 12, monthlyIncomeTargetGems: 15_000_000, minActiveHosts: 7, parentOverrideEnabled: true, childCommissionEnabled: true, goldenBonusSharePercent: 60, active: true },
      { levelCode: "A4", commissionPercent: 16, monthlyIncomeTargetGems: 40_000_000, minActiveHosts: 15, parentOverrideEnabled: true, childCommissionEnabled: true, goldenBonusSharePercent: 80, active: true },
      { levelCode: "A5", commissionPercent: 20, monthlyIncomeTargetGems: 100_000_000, minActiveHosts: 25, parentOverrideEnabled: true, childCommissionEnabled: true, goldenBonusSharePercent: 100, active: true },
    ],
    giftDistribution: {
      customDistributionActive: false,
      hostPercent: 70,
      agencyPercent: 0,
      agentPercent: 0,
      platformPercent: 30,
    },
    exchangePolicy: {
      enabled: true,
      minExchangeGems: 10_000,
      maxExchangeGems: 50_000_000,
      exchangeFeePercent: 0,
      baseRatioBelowFirstTier: 0.9,
      tiers: [
        { tierId: "ex_1", label: "100K-500K", minGems: 100_000, maxGems: 500_000, coinMultiplier: 0.94, enabled: true },
        { tierId: "ex_2", label: "500K-10M", minGems: 500_001, maxGems: 10_000_000, coinMultiplier: 0.96, enabled: true },
        { tierId: "ex_3", label: "10M+", minGems: 10_000_001, maxGems: 0, coinMultiplier: 0.99, enabled: true },
      ],
    },
    withdrawalPolicy: {
      gemsPerUsd: 10_000,
      pointsPerGem: 1,
      minWithdrawalUsd: 10,
      maxWithdrawalUsd: 200,
      currencyRatesPerUsd: { USD: 1, PKR: 278, INR: 84 },
      paymentMethods: [
        { methodId: "jazzcash", displayName: "JazzCash", currencyCode: "PKR", feePercent: 1.5, taxPercent: 0, enabled: true },
        { methodId: "usdt_trc20", displayName: "USDT (TRC20)", currencyCode: "USD", feePercent: 1.0, taxPercent: 0, enabled: true },
      ],
    },
    taskPolicy: {
      goldenHostRule1DoubleLucky: true,
      goldenHostTiers: [
        { tierId: "gh_starter", label: "Starter", requiredValidDays: 5, requiredRegularGems: 500_000, requiredLuckyGems: 200_000, hostRewardGems: 60_000, agentBonusGems: 15_000, doubleOnLuckyTarget: true },
      ],
    },
    referralPolicy: {
      enabled: true,
      blockSelfReferral: true,
      requireVerifiedAccountForPayout: true,
      blockDuplicateReward: true,
    },
    bdPolicy: {
      installment1Percent: 50,
      installment2Percent: 50,
    },
  };
}

test("validates exactly 5 agent levels A1-A5 and rejects 10 levels or bad gift sum", () => {
  const valid = samplePolicy();
  assert.deepEqual(validatePlatformPolicyConfig(valid), []);

  const wrongCount = samplePolicy();
  wrongCount.agentLevels.push({ levelCode: "A6", commissionPercent: 22, monthlyIncomeTargetGems: 200_000_000 });
  assert.ok(validatePlatformPolicyConfig(wrongCount).some((e) => e.includes("5 ordered levels")));

  const badSplit = samplePolicy();
  badSplit.giftDistribution = { customDistributionActive: true, hostPercent: 70, agencyPercent: 10, agentPercent: 10, platformPercent: 15 };
  assert.ok(validatePlatformPolicyConfig(badSplit).some((e) => e.includes("100%")));
});

test("resolves custom A1-A5 level and computes parent-child differential override", () => {
  const p = samplePolicy();
  const a3 = resolveAgentLevelA1ToA5(p.agentLevels, 20_000_000, 8);
  assert.equal(a3.levelCode, "A3");
  assert.equal(a3.commissionPercent, 12);

  // Parent A5 (20%) over Child A2 (8%) on 10,000,000 child gems => 12% = 1,200,000 gems
  const parent = p.agentLevels[4];
  const child = p.agentLevels[1];
  const override = computeParentChildAgentOverride(parent, child, 10_000_000);
  assert.equal(override.overrideRatePercent, 12);
  assert.equal(override.overrideGems, 1_200_000);

  // Equal or lower parent never produces negative override
  assert.equal(computeParentChildAgentOverride(child, parent, 10_000_000).overrideGems, 0);
});

test("gift distribution preserves legacy 70/30 when inactive and honors 4-way split when active", () => {
  const p = samplePolicy();
  const legacy = computeUnifiedGiftDistribution(p, 10_000);
  assert.equal(legacy.mode, "legacy_70_30");
  assert.equal(legacy.hostGems, 7_000);
  assert.equal(legacy.platformCoins, 3_000);
  assert.equal(legacy.totalAccounted, 10_000);

  p.giftDistribution = { customDistributionActive: true, hostPercent: 65, agencyPercent: 5, agentPercent: 5, platformPercent: 25 };
  const custom = computeUnifiedGiftDistribution(p, 10_000);
  assert.equal(custom.hostGems, 6_500);
  assert.equal(custom.agencyCoins, 500);
  assert.equal(custom.agentCoins, 500);
  assert.equal(custom.platformCoins, 2_500);
  assert.equal(custom.totalAccounted, 10_000);
});

test("tiered Gem-to-Coin exchange applies 0.94 / 0.96 / 0.99 tiers and prevents coin minting", () => {
  const p = samplePolicy();
  const t1 = computeTieredGemToCoinExchange(p, 200_000);
  assert.equal(t1.valid, true);
  assert.equal(t1.appliedMultiplier, 0.94);
  assert.equal(t1.coinsCredited, 188_000);

  const t2 = computeTieredGemToCoinExchange(p, 1_000_000);
  assert.equal(t2.appliedMultiplier, 0.96);
  assert.equal(t2.coinsCredited, 960_000);

  const t3 = computeTieredGemToCoinExchange(p, 15_000_000);
  assert.equal(t3.appliedMultiplier, 0.99);
  assert.equal(t3.coinsCredited, 14_850_000);
  assert.ok(t3.coinsCredited <= t3.gemsSpent);
});

test("withdrawal quote calculates USD, fee, net PKR, and enforces min/max limits", () => {
  const p = samplePolicy();
  const tooSmall = computeWithdrawalQuote(p, 50_000, "jazzcash"); // $5 < $10
  assert.equal(tooSmall.valid, false);

  const q = computeWithdrawalQuote(p, 1_000_000, "jazzcash"); // $100 gross, 1.5% fee => $98.50 net * 278 PKR
  assert.equal(q.valid, true);
  assert.equal(q.grossUsd, 100);
  assert.equal(q.feeUsd, 1.5);
  assert.equal(q.netUsd, 98.5);
  assert.equal(q.netLocalAmount, 27383);
});

test("Golden Host doubles reward on Lucky target and scales agent bonus proportionally by A1-A5", () => {
  const p = samplePolicy();
  const res = evaluateGoldenHostWeeklyReward(p, 5, 600_000, 250_000, p.agentLevels[2]); // A3 = 60% share
  assert.equal(res.qualified, true);
  assert.equal(res.doubledByLucky, true);
  assert.equal(res.hostRewardGems, 120_000);
  assert.equal(res.agentBonusGems, 18_000); // 15k * 2 * 60%
});

test("referral anti-fraud blocks self-referral, duplicate referral, and unverified account", () => {
  const p = samplePolicy();
  assert.equal(validateReferralEligibility(p, { inviterUid: "u1", inviteeUid: "u1", inviteeVerified: true, alreadyReferred: false }).allowed, false);
  assert.equal(validateReferralEligibility(p, { inviterUid: "u1", inviteeUid: "u2", inviteeVerified: true, alreadyReferred: true }).allowed, false);
  assert.equal(validateReferralEligibility(p, { inviterUid: "u1", inviteeUid: "u2", inviteeVerified: false, alreadyReferred: false }).allowed, false);
  assert.equal(validateReferralEligibility(p, { inviterUid: "u1", inviteeUid: "u2", inviteeVerified: true, alreadyReferred: false }).allowed, true);
});

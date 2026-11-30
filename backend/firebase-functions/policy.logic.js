/**
 * Pure server-authoritative financial & policy engine for the LALA LIVE Platform Policy System.
 * Mirrors `PlatformPolicyEngine.kt` and `admin-web/src/types/policy.ts` 1:1.
 * Every percentage, target, multiplier, fee, and limit is supplied dynamically from Firestore policy.
 */

const REQUIRED_AGENT_LEVELS = ["A1", "A2", "A3", "A4", "A5"];
const VALID_WITHDRAWAL_STATUSES = [
  "pending",
  "under_review",
  "approved",
  "processing",
  "paid",
  "rejected",
];

function validatePlatformPolicyConfig(policy) {
  const errors = [];
  if (!policy || typeof policy !== "object") {
    return ["Policy payload must be a valid object."];
  }

  const levels = Array.isArray(policy.agentLevels) ? policy.agentLevels : [];
  const codes = levels.map((l) => String(l.levelCode || "").trim().toUpperCase());
  if (codes.length !== 5 || REQUIRED_AGENT_LEVELS.some((c, i) => codes[i] !== c)) {
    errors.push("Agent commission table must contain exactly 5 ordered levels: A1, A2, A3, A4, A5.");
  }
  for (let i = 0; i < levels.length; i += 1) {
    const lvl = levels[i];
    const pct = Number(lvl.commissionPercent);
    const target = Number(lvl.monthlyIncomeTargetGems);
    if (!Number.isFinite(pct) || pct < 0 || pct > 100) {
      errors.push(`${lvl.levelCode || `Level ${i + 1}`} commissionPercent must be in [0, 100].`);
    }
    if (!Number.isFinite(target) || target < 0) {
      errors.push(`${lvl.levelCode || `Level ${i + 1}`} monthlyIncomeTargetGems must be >= 0.`);
    }
    if (i > 0 && target < Number(levels[i - 1].monthlyIncomeTargetGems || 0)) {
      errors.push(`${lvl.levelCode} monthlyIncomeTargetGems cannot be lower than ${levels[i - 1].levelCode}.`);
    }
  }

  const gd = policy.giftDistribution || {};
  const hostP = Number(gd.hostPercent ?? 70);
  const agencyP = Number(gd.agencyPercent ?? 0);
  const agentP = Number(gd.agentPercent ?? 0);
  const platP = Number(gd.platformPercent ?? 30);
  if ([hostP, agencyP, agentP, platP].some((v) => !Number.isFinite(v) || v < 0)) {
    errors.push("Gift distribution percentages must be non-negative numbers.");
  }
  const sum = Number((hostP + agencyP + agentP + platP).toFixed(4));
  if (Math.abs(sum - 100) > 0.01) {
    errors.push(`Gift distribution percentages must equal 100% (got ${sum}%).`);
  }

  const ex = policy.exchangePolicy || {};
  const tiers = Array.isArray(ex.tiers) ? ex.tiers : [];
  for (const tier of tiers) {
    const mult = Number(tier.coinMultiplier);
    if (!Number.isFinite(mult) || mult <= 0 || mult > 1.0) {
      errors.push(`Exchange tier ${tier.label || tier.tierId} multiplier must be in (0, 1.0].`);
    }
  }

  const wd = policy.withdrawalPolicy || {};
  const gemsPerUsd = Number(wd.gemsPerUsd ?? 10000);
  const minUsd = Number(wd.minWithdrawalUsd ?? 10);
  const maxUsd = Number(wd.maxWithdrawalUsd ?? 200);
  if (!Number.isFinite(gemsPerUsd) || gemsPerUsd <= 0) {
    errors.push("withdrawalPolicy.gemsPerUsd must be > 0.");
  }
  if (!Number.isFinite(minUsd) || !Number.isFinite(maxUsd) || minUsd <= 0 || minUsd > maxUsd) {
    errors.push("withdrawalPolicy min/max USD limits are invalid.");
  }

  const bd = policy.bdPolicy || {};
  if (bd.installment1Percent != null && bd.installment2Percent != null) {
    if (Number(bd.installment1Percent) + Number(bd.installment2Percent) !== 100) {
      errors.push("Global BD installment percentages must sum to 100%.");
    }
  }

  return errors;
}

function resolveAgentLevelA1ToA5(levels, monthlyEligibleGems, activeHostCount) {
  const activeLevels = (Array.isArray(levels) ? levels : []).filter((l) => l.active !== false);
  if (activeLevels.length === 0) return null;
  let matched = activeLevels[0];
  for (const lvl of activeLevels) {
    if (
      monthlyEligibleGems >= Number(lvl.monthlyIncomeTargetGems || 0) &&
      activeHostCount >= Number(lvl.minActiveHosts || 0)
    ) {
      matched = lvl;
    }
  }
  return matched;
}

function computeParentChildAgentOverride(parentLevel, childLevel, childEligibleGems) {
  if (!parentLevel || !childLevel || childEligibleGems <= 0) {
    return { overrideRatePercent: 0, overrideGems: 0 };
  }
  if (parentLevel.parentOverrideEnabled === false || childLevel.childCommissionEnabled === false) {
    return { overrideRatePercent: 0, overrideGems: 0 };
  }
  const diff = Math.max(0, Number(parentLevel.commissionPercent || 0) - Number(childLevel.commissionPercent || 0));
  const overrideGems = Math.floor((childEligibleGems * diff) / 100);
  return {
    overrideRatePercent: Number(diff.toFixed(4)),
    overrideGems,
  };
}

function computeUnifiedGiftDistribution(policy, grossCoins) {
  const safeGross = Math.max(0, Math.floor(Number(grossCoins) || 0));
  const gd = (policy && policy.giftDistribution) || {};
  if (!gd.customDistributionActive) {
    const hostGems = Math.floor((safeGross * 70) / 100);
    const platformCoins = safeGross - hostGems;
    return {
      mode: "legacy_70_30",
      hostGems,
      agencyCoins: 0,
      agentCoins: 0,
      platformCoins,
      totalAccounted: hostGems + platformCoins,
    };
  }
  const hostGems = Math.floor((safeGross * Number(gd.hostPercent || 0)) / 100);
  const agencyCoins = Math.floor((safeGross * Number(gd.agencyPercent || 0)) / 100);
  const agentCoins = Math.floor((safeGross * Number(gd.agentPercent || 0)) / 100);
  const platformCoins = Math.max(0, safeGross - hostGems - agencyCoins - agentCoins);
  return {
    mode: "custom_policy_v" + String(policy.version || 1),
    hostGems,
    agencyCoins,
    agentCoins,
    platformCoins,
    totalAccounted: hostGems + agencyCoins + agentCoins + platformCoins,
  };
}

function computeTieredGemToCoinExchange(policy, gemsAmount) {
  const ex = (policy && policy.exchangePolicy) || {};
  const amount = Math.floor(Number(gemsAmount) || 0);
  if (ex.enabled === false) {
    return { valid: false, error: "Gem-to-Coin exchange is disabled by CEO policy." };
  }
  const minGems = Number(ex.minExchangeGems ?? 10000);
  const maxGems = Number(ex.maxExchangeGems ?? 50000000);
  if (amount < minGems) {
    return { valid: false, error: `Minimum exchange is ${minGems} gems.` };
  }
  if (maxGems > 0 && amount > maxGems) {
    return { valid: false, error: `Maximum exchange per transaction is ${maxGems} gems.` };
  }

  const tiers = (Array.isArray(ex.tiers) ? ex.tiers : [])
    .filter((t) => t.enabled !== false)
    .sort((a, b) => Number(a.minGems || 0) - Number(b.minGems || 0));

  let appliedTier = null;
  for (const t of tiers) {
    const min = Number(t.minGems || 0);
    const max = Number(t.maxGems || 0);
    if (amount >= min && (max === 0 || amount <= max)) {
      appliedTier = t;
    }
  }
  const rawMultiplier = appliedTier
    ? Number(appliedTier.coinMultiplier)
    : Number(ex.baseRatioBelowFirstTier ?? 0.9);
  // Zero-minting safety cap: never mint more coins than gems spent
  const safeMultiplier = Math.max(0.01, Math.min(1.0, rawMultiplier));
  const feePercent = Math.max(0, Math.min(50, Number(ex.exchangeFeePercent ?? 0)));
  const feeGems = Math.floor((amount * feePercent) / 100);
  const netGems = Math.max(0, amount - feeGems);
  const coinsCredited = Math.min(amount, Math.floor(netGems * safeMultiplier));

  return {
    valid: true,
    gemsSpent: amount,
    feeGems,
    appliedMultiplier: safeMultiplier,
    tierLabel: appliedTier ? String(appliedTier.label || "Standard") : "Base Rate",
    coinsCredited,
  };
}

function computeWithdrawalQuote(policy, gemsAmount, methodId) {
  const wd = (policy && policy.withdrawalPolicy) || {};
  const gems = Math.floor(Number(gemsAmount) || 0);
  const gemsPerUsd = Math.max(1, Number(wd.gemsPerUsd ?? 10000));
  const pointsPerGem = Math.max(0.01, Number(wd.pointsPerGem ?? 1));
  const methods = Array.isArray(wd.paymentMethods) ? wd.paymentMethods : [];
  const method = methods.find((m) => m.methodId === methodId && m.enabled !== false);
  if (!method) {
    return { valid: false, error: "Selected payment method is unavailable." };
  }

  const withdrawalPoints = Math.floor(gems * pointsPerGem);
  const grossUsd = gems / gemsPerUsd;
  const minUsd = Number(method.minUsdOverride > 0 ? method.minUsdOverride : wd.minWithdrawalUsd ?? 10);
  const maxUsd = Number(method.maxUsdOverride > 0 ? method.maxUsdOverride : wd.maxWithdrawalUsd ?? 200);

  if (grossUsd < minUsd) {
    return { valid: false, error: `Minimum withdrawal is $${minUsd} USD (${Math.ceil(minUsd * gemsPerUsd)} gems).` };
  }
  if (grossUsd > maxUsd) {
    return { valid: false, error: `Maximum withdrawal per request is $${maxUsd} USD.` };
  }

  const feePercent = Math.max(0, Number(method.feePercent || 0));
  const taxPercent = Math.max(0, Number(method.taxPercent || 0));
  const feeUsd = Number(((grossUsd * feePercent) / 100).toFixed(4));
  const taxUsd = Number(((grossUsd * taxPercent) / 100).toFixed(4));
  const netUsd = Number(Math.max(0, grossUsd - feeUsd - taxUsd).toFixed(4));
  const fxRates = wd.currencyRatesPerUsd || { USD: 1 };
  const fxRate = Number(fxRates[method.currencyCode] || 1);
  const netLocalAmount = Number((netUsd * fxRate).toFixed(2));

  return {
    valid: true,
    gemsRequested: gems,
    withdrawalPoints,
    grossUsd: Number(grossUsd.toFixed(4)),
    feePercent,
    taxPercent,
    feeUsd,
    taxUsd,
    netUsd,
    currencyCode: method.currencyCode || "USD",
    fxRate,
    netLocalAmount,
    payoutMethod: method.displayName,
    slaLabel: method.slaLabel || wd.defaultProcessingSla || "Within 24 Hours",
  };
}

function evaluateGoldenHostWeeklyReward(policy, validDays, regularGems, luckyGems, agentLevel) {
  const tp = (policy && policy.taskPolicy) || {};
  const tiers = Array.isArray(tp.goldenHostTiers) ? tp.goldenHostTiers : [];
  let matched = null;
  for (const t of tiers) {
    if (
      validDays >= Number(t.requiredValidDays || 0) &&
      regularGems >= Number(t.requiredRegularGems || 0)
    ) {
      matched = t;
    }
  }
  if (!matched) {
    return { qualified: false, hostRewardGems: 0, agentBonusGems: 0, doubledByLucky: false };
  }
  const hitLucky =
    tp.goldenHostRule1DoubleLucky !== false &&
    matched.doubleOnLuckyTarget !== false &&
    luckyGems >= Number(matched.requiredLuckyGems || 0) &&
    Number(matched.requiredLuckyGems || 0) > 0;
  const multiplier = hitLucky ? 2 : 1;
  const hostRewardGems = Math.floor(Number(matched.hostRewardGems || 0) * multiplier);
  const baseAgentBonus = Math.floor(Number(matched.agentBonusGems || 0) * multiplier);
  const sharePct = agentLevel ? Math.max(0, Math.min(100, Number(agentLevel.goldenBonusSharePercent ?? 100))) : 100;
  const agentBonusGems = Math.floor((baseAgentBonus * sharePct) / 100);
  return {
    qualified: true,
    tierId: matched.tierId,
    tierLabel: matched.label,
    doubledByLucky: hitLucky,
    hostRewardGems,
    agentBonusGems,
  };
}

function validateReferralEligibility(policy, { inviterUid, inviteeUid, inviteeVerified, alreadyReferred }) {
  const rp = (policy && policy.referralPolicy) || {};
  if (rp.enabled === false) {
    return { allowed: false, reason: "Referral program is currently disabled by CEO policy." };
  }
  if (!inviterUid || !inviteeUid) {
    return { allowed: false, reason: "Invalid inviter or invitee identifier." };
  }
  if (rp.blockSelfReferral !== false && inviterUid === inviteeUid) {
    return { allowed: false, reason: "Self-referral is strictly prohibited." };
  }
  if (rp.blockDuplicateReward !== false && alreadyReferred) {
    return { allowed: false, reason: "Account already has a bound inviter." };
  }
  if (rp.requireVerifiedAccountForPayout !== false && !inviteeVerified) {
    return { allowed: false, reason: "Invitee account must be verified to unlock referral payout." };
  }
  return { allowed: true, reason: "Verified referral eligible." };
}

module.exports = {
  REQUIRED_AGENT_LEVELS,
  VALID_WITHDRAWAL_STATUSES,
  validatePlatformPolicyConfig,
  resolveAgentLevelA1ToA5,
  computeParentChildAgentOverride,
  computeUnifiedGiftDistribution,
  computeTieredGemToCoinExchange,
  computeWithdrawalQuote,
  evaluateGoldenHostWeeklyReward,
  validateReferralEligibility,
};

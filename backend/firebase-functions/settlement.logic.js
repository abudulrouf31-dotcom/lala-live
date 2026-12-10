/**
 * Pure server-side settlement logic for LALA LIVE Firebase Cloud Functions v2.
 * Never trusts client-supplied commission values, wallet balances, or permissions.
 */

const CEO_EMAIL = "abudulrouf31@gmail.com";

function calculateDiffRate(parentRate, childRate) {
  const safeParent = Math.max(0, Math.min(50, Number(parentRate) || 0));
  const safeChild = Math.max(0, Math.min(50, Number(childRate) || 0));
  return Math.max(0, safeParent - safeChild);
}

function deterministicLedgerId(sourceTxId, agentUid) {
  return `${String(sourceTxId).trim()}_${String(agentUid).trim()}`;
}

function isAgentPrivilegeActive(agentData) {
  if (!agentData) return false;
  return (
    agentData.status === "approved" &&
    agentData.enabled !== false &&
    agentData.agentPrivilegeActive === true &&
    agentData.agentPrivilegeStatus === "active"
  );
}

function computeServerOverrideSettlement({ sourceTxId, grossCoins, parentAgent, childAgency }) {
  const safeGross = Math.max(0, Math.floor(Number(grossCoins) || 0));
  if (!sourceTxId || safeGross <= 0 || !parentAgent || !childAgency) {
    return { eligible: false, diffRate: 0, commissionCoins: 0, ledgerId: "" };
  }
  if (parentAgent.agentUid === childAgency.agentUid) {
    return { eligible: false, diffRate: 0, commissionCoins: 0, ledgerId: "" };
  }
  if (!isAgentPrivilegeActive(parentAgent)) {
    return { eligible: false, diffRate: 0, commissionCoins: 0, ledgerId: "" };
  }
  const diffRate = calculateDiffRate(parentAgent.commissionRate, childAgency.commissionRate);
  if (diffRate <= 0) {
    return { eligible: false, diffRate: 0, commissionCoins: 0, ledgerId: "" };
  }
  const commissionCoins = Math.floor((safeGross * diffRate) / 100);
  if (commissionCoins <= 0) {
    return { eligible: false, diffRate, commissionCoins: 0, ledgerId: "" };
  }
  return {
    eligible: true,
    parentRate: Number(parentAgent.commissionRate) || 0,
    childRate: Number(childAgency.commissionRate) || 0,
    diffRate,
    commissionCoins,
    ledgerId: deterministicLedgerId(sourceTxId, parentAgent.agentUid),
  };
}

function wouldCreateCycle(agencyUid, targetParentUid, agenciesByUid) {
  if (!targetParentUid) return false;
  if (agencyUid === targetParentUid) return true;
  const visited = new Set([agencyUid]);
  let cursor = targetParentUid;
  let hops = 0;
  while (cursor && hops < 20) {
    if (visited.has(cursor)) return true;
    visited.add(cursor);
    cursor = agenciesByUid[cursor]?.parentAgentUid || "";
    hops += 1;
  }
  return false;
}

function isVerifiedCeoToken(authToken) {
  return Boolean(
    authToken &&
      typeof authToken.email === "string" &&
      authToken.email.toLowerCase() === CEO_EMAIL &&
      authToken.email_verified === true
  );
}

const STALE_ROOM_HEARTBEAT_TIMEOUT_MS = 45_000;
const STREAMING_LEVEL_THRESHOLDS = [
  0, 120, 300, 560, 900,
  1350, 1900, 2550, 3300, 4200,
  5300, 6600, 8100, 9800, 11800,
  14200, 17000, 20200, 23800, 28000,
  33000, 38800, 45500, 53500, 63000,
];

function isRoomStale(roomData, nowMillis) {
  if (!roomData || roomData.status !== "live") return false;
  const lastBeat = Number(roomData.lastHeartbeatMillis) || 0;
  if (lastBeat <= 0) {
    const updatedMs =
      roomData.updatedAt && typeof roomData.updatedAt.toMillis === "function"
        ? roomData.updatedAt.toMillis()
        : Number(roomData.updatedAtMillis) || 0;
    if (updatedMs <= 0) return false;
    return nowMillis - updatedMs > STALE_ROOM_HEARTBEAT_TIMEOUT_MS;
  }
  return nowMillis - lastBeat > STALE_ROOM_HEARTBEAT_TIMEOUT_MS;
}

function streamingLevelForXp(xp) {
  const safeXp = Math.max(0, Math.floor(Number(xp) || 0));
  let level = 1;
  for (let i = STREAMING_LEVEL_THRESHOLDS.length - 1; i >= 0; i -= 1) {
    if (safeXp >= STREAMING_LEVEL_THRESHOLDS[i]) {
      level = i + 1;
      break;
    }
  }
  return Math.max(1, Math.min(25, level));
}

function evaluateStreamingSessionXp({
  currentStreamingXp,
  alreadyProcessed,
  durationSeconds,
  verifiedHeartbeats,
  peakViewers,
  giftPointsEarned,
  backgroundOnly,
}) {
  const safeCurXp = Math.max(0, Math.floor(Number(currentStreamingXp) || 0));
  const curLevel = streamingLevelForXp(safeCurXp);
  if (alreadyProcessed) {
    return { accepted: false, reason: "duplicate_session", xpAwarded: 0, newTotalXp: safeCurXp, newLevel: curLevel };
  }
  if (backgroundOnly) {
    return { accepted: false, reason: "background_only", xpAwarded: 0, newTotalXp: safeCurXp, newLevel: curLevel };
  }
  const dur = Math.floor(Number(durationSeconds) || 0);
  const beats = Math.floor(Number(verifiedHeartbeats) || 0);
  if (dur < 60) {
    return { accepted: false, reason: "duration_below_minimum", xpAwarded: 0, newTotalXp: safeCurXp, newLevel: curLevel };
  }
  const requiredBeats = Math.max(3, Math.floor(dur / 30));
  if (beats < requiredBeats) {
    return { accepted: false, reason: "insufficient_heartbeats", xpAwarded: 0, newTotalXp: safeCurXp, newLevel: curLevel };
  }
  const minutes = Math.min(240, Math.floor(dur / 60));
  const durationXp = minutes * 6;
  const viewerXp = Math.min(300, Math.max(0, Math.floor(Number(peakViewers) || 0)) * 3);
  const giftXp = Math.min(600, Math.floor(Math.max(0, Number(giftPointsEarned) || 0) / 50));
  const xpAwarded = Math.min(2500, durationXp + viewerXp + giftXp);
  const newTotalXp = safeCurXp + xpAwarded;
  return {
    accepted: true,
    reason: "verified",
    xpAwarded,
    newTotalXp,
    newLevel: streamingLevelForXp(newTotalXp),
  };
}

function validateCosmeticOwnership(inventoryItems, cosmeticId, itemType, nowMillis) {
  if (!cosmeticId) return { allowed: true, reason: "unequip" };
  const match = (inventoryItems || []).find(
    (item) =>
      item &&
      item.storeItemId === cosmeticId &&
      (!item.itemType || item.itemType === itemType)
  );
  if (!match) return { allowed: false, reason: "not_owned" };
  if (match.permanent === true) return { allowed: true, reason: "permanent_owned" };
  const exp = Number(match.expiresAtMillis) || 0;
  if (exp > 0 && exp < nowMillis) return { allowed: false, reason: "expired" };
  return { allowed: true, reason: "active_owned" };
}

const DEFAULT_AGENCY_TIERS = [
  { tierId: "tier_4", label: "Initial (4%)", minCoins: 0, ratePercent: 4, enabled: true },
  { tierId: "tier_8", label: "20 Lakh (8%)", minCoins: 2_000_000, ratePercent: 8, enabled: true },
  { tierId: "tier_12", label: "50 Lakh (12%)", minCoins: 5_000_000, ratePercent: 12, enabled: true },
  { tierId: "tier_16", label: "2 Crore (16%)", minCoins: 20_000_000, ratePercent: 16, enabled: true },
  { tierId: "tier_20", label: "10 Crore (20%)", minCoins: 100_000_000, ratePercent: 20, enabled: true },
];

const INVALID_COMMISSION_TX_STATUSES = new Set([
  "reversed",
  "refunded",
  "cancelled",
  "canceled",
  "invalid",
  "failed",
]);

function multiplyPercentExact(amount, percent) {
  const safeAmt = Math.max(0, Math.floor(Number(amount) || 0));
  const safePct = Math.max(0, Math.min(100, Math.floor(Number(percent) || 0)));
  if (safeAmt === 0 || safePct === 0) return 0;
  const q = Math.floor(safeAmt / 100);
  const r = safeAmt % 100;
  return q * safePct + Math.floor((r * safePct) / 100);
}

function resolveAgencyTier(eligibleCoins, config = {}) {
  const safeCoins = Math.max(0, Math.floor(Number(eligibleCoins) || 0));
  const defaultRate =
    config && typeof config.defaultRatePercent === "number"
      ? Math.max(0, Math.min(100, Math.floor(config.defaultRatePercent)))
      : 4;
  const rawTiers =
    config && Array.isArray(config.tiers) && config.tiers.length > 0
      ? config.tiers
      : DEFAULT_AGENCY_TIERS;
  const enabledTiers = rawTiers
    .filter(
      (t) =>
        t &&
        t.enabled !== false &&
        Number(t.minCoins) >= 0 &&
        Number(t.ratePercent) >= 0 &&
        Number(t.ratePercent) <= 100
    )
    .sort((a, b) => Number(a.minCoins) - Number(b.minCoins));

  const fallbackTier = {
    tierId: "default_tier",
    label: `Initial (${defaultRate}%)`,
    minCoins: 0,
    ratePercent: defaultRate,
    enabled: true,
  };

  if (enabledTiers.length === 0) {
    return { currentTier: fallbackTier, nextTier: null, remainingToNextTier: 0 };
  }

  let currentTier = fallbackTier;
  for (const tier of enabledTiers) {
    if (safeCoins >= Number(tier.minCoins)) {
      currentTier = tier;
    }
  }
  const nextTier =
    enabledTiers.find(
      (t) => Number(t.minCoins) > safeCoins && Number(t.minCoins) > Number(currentTier.minCoins)
    ) || null;
  const remainingToNextTier = nextTier ? Math.max(0, Number(nextTier.minCoins) - safeCoins) : 0;

  return { currentTier, nextTier, remainingToNextTier };
}

function computeMonthlyAgencyCommission({
  eligibleCoins,
  config = {},
  adjustmentsTotal = 0,
  paidCommission = 0,
}) {
  const safeCoins = Math.max(0, Math.floor(Number(eligibleCoins) || 0));
  const resolved = resolveAgencyTier(safeCoins, config);
  const ratePercent = Math.max(0, Math.min(100, Math.floor(Number(resolved.currentTier.ratePercent) || 0)));
  const grossCommission = multiplyPercentExact(safeCoins, ratePercent);
  const safeAdjustments = Math.trunc(Number(adjustmentsTotal) || 0);
  const netCommission = Math.max(0, grossCommission + safeAdjustments);
  const safePaid = Math.max(0, Math.floor(Number(paidCommission) || 0));
  const pendingCommission = Math.max(0, netCommission - safePaid);
  return {
    eligibleCoins: safeCoins,
    achievedTierId: resolved.currentTier.tierId || "tier_4",
    achievedTierLabel: resolved.currentTier.label || `Tier (${ratePercent}%)`,
    commissionRatePercent: ratePercent,
    nextTierLabel: resolved.nextTier ? resolved.nextTier.label : "Max Tier Reached",
    nextTierMinCoins: resolved.nextTier ? Number(resolved.nextTier.minCoins) : Number(resolved.currentTier.minCoins),
    remainingToNextTier: resolved.remainingToNextTier,
    commissionableBase: safeCoins,
    grossCommission,
    adjustmentsTotal: safeAdjustments,
    netCommission,
    paidCommission: safePaid,
    pendingCommission,
  };
}

function computeDirectSendSplit(coinsSent, receiverPercent = 70, platformPercent = 30) {
  const safeCoins = Math.floor(Number(coinsSent) || 0);
  if (safeCoins <= 0) {
    throw new Error("coinsSent must be greater than zero");
  }
  const safeReceiverPct = Math.max(1, Math.min(100, Math.floor(Number(receiverPercent) || 70)));
  const safePlatformPct =
    safeReceiverPct + Math.floor(Number(platformPercent) || 30) === 100
      ? Math.floor(Number(platformPercent) || 30)
      : Math.max(0, 100 - safeReceiverPct);
  const receiverWithdrawalPoints = multiplyPercentExact(safeCoins, safeReceiverPct);
  const platformShareCoins = Math.max(0, safeCoins - receiverWithdrawalPoints);
  return {
    coinsSent: safeCoins,
    receiverWithdrawalPoints,
    platformShareCoins,
    receiverPercent: safeReceiverPct,
    platformPercent: safePlatformPct,
  };
}

function isTransactionEligibleForAgency(tx, binding) {
  if (!tx || !binding) return false;
  if (!tx.txId || Math.floor(Number(tx.coinsAmount) || 0) <= 0) return false;
  const status = String(tx.status || "completed").toLowerCase();
  if (INVALID_COMMISSION_TX_STATUSES.has(status)) return false;
  if (binding.verified !== true) return false;
  if (!binding.hostUid || !binding.agencyUid) return false;
  if (tx.hostUid !== binding.hostUid) return false;
  if (tx.agencyUid && tx.agencyUid !== binding.agencyUid) return false;
  const ts = Number(tx.timestampMillis) || 0;
  const fromMs = Number(binding.effectiveFromMillis) || 0;
  const untilMs = Number(binding.effectiveUntilMillis) || 0;
  if (ts < fromMs) return false;
  if (untilMs > 0 && ts >= untilMs) return false;
  return true;
}

function getUtcMonthKey(timestampMillis) {
  const d = new Date(Number(timestampMillis) || Date.now());
  const year = d.getUTCFullYear();
  const month = d.getUTCMonth() + 1;
  const monthKey = `${year}-${String(month).padStart(2, "0")}`;
  const periodStartMillis = Date.UTC(year, month - 1, 1, 0, 0, 0, 0);
  const periodEndMillis = Date.UTC(year, month, 1, 0, 0, 0, 0);
  return { year, month, monthKey, periodStartMillis, periodEndMillis };
}

function buildStatementId(monthKey, agencyUid) {
  return `stmt_${String(monthKey).trim()}_${String(agencyUid).trim()}`;
}

function buildPaymentIdempotencyId(statementId, idempotencyKey) {
  const cleanStmt = String(statementId || "").replace(/[^a-zA-Z0-9_-]/g, "");
  const cleanKey = String(idempotencyKey || "").replace(/[^a-zA-Z0-9_-]/g, "");
  return `cpay_${cleanStmt}_${cleanKey}`;
}

function validateAgencyCommissionConfig(config) {
  if (!config || typeof config !== "object") {
    return { valid: false, reason: "missing_config" };
  }
  const defaultRate = Number(config.defaultRatePercent);
  if (!Number.isInteger(defaultRate) || defaultRate < 0 || defaultRate > 100) {
    return { valid: false, reason: "invalid_default_rate" };
  }
  if (!Array.isArray(config.tiers) || config.tiers.length === 0) {
    return { valid: false, reason: "empty_tiers" };
  }
  const seen = new Set();
  for (const t of config.tiers) {
    if (!t || typeof t.label !== "string" || !t.label.trim()) {
      return { valid: false, reason: "invalid_tier_label" };
    }
    const minCoins = Number(t.minCoins);
    const ratePercent = Number(t.ratePercent);
    if (!Number.isFinite(minCoins) || minCoins < 0) {
      return { valid: false, reason: "invalid_tier_threshold" };
    }
    if (!Number.isInteger(ratePercent) || ratePercent < 0 || ratePercent > 100) {
      return { valid: false, reason: "invalid_tier_rate" };
    }
    if (t.enabled !== false) {
      if (seen.has(minCoins)) {
        return { valid: false, reason: "duplicate_enabled_threshold" };
      }
      seen.add(minCoins);
    }
  }
  return { valid: true };
}

const OFFICIAL_BADGE_TYPES = Object.freeze([
  "coin_seller",
  "bd",
  "agency",
  "sub_agency",
  "host",
  "vip",
  "payroll",
  "custom_admin",
]);

function normalizeUserSearchQuery(rawQuery) {
  const trimmed = String(rawQuery || "").trim();
  if (!trimmed) return { raw: "", lower: "", strippedId: "", digitsOnly: "" };
  const lower = trimmed.toLowerCase();
  const strippedId = trimmed
    .replace(/^id\s*[:#-]?\s*/i, "")
    .replace(/^#/, "")
    .trim();
  const digitsOnly = strippedId.replace(/[^0-9]/g, "");
  return {
    raw: trimmed,
    lower,
    strippedId: strippedId.toLowerCase(),
    digitsOnly,
  };
}

function matchesGlobalUserQuery(user, rawQuery, context = {}) {
  const q = normalizeUserSearchQuery(rawQuery);
  if (!q.lower) return { matched: false, score: 0, matchedBy: "" };
  if (!user || typeof user !== "object") return { matched: false, score: 0, matchedBy: "" };

  const uid = String(user.userId || user.uid || "").trim().toLowerCase();
  const lalaId = String(user.lalaId || "").trim().toLowerCase();
  const username = String(user.username || "").trim().toLowerCase();
  const displayName = String(user.displayName || "").trim().toLowerCase();
  const email = String(user.email || "").trim().toLowerCase();
  const phone = String(user.phoneNumber || "").trim().toLowerCase();
  const phoneDigits = phone.replace(/[^0-9]/g, "");
  const sellerCode = String(context.sellerCode || user.coinSellerCode || "").trim().toLowerCase();
  const agencyCode = String(context.agencyIdCode || user.agencyId || "").trim().toLowerCase();
  const agencyInvite = String(context.inviteCode || "").trim().toLowerCase();
  const agencyName = String(context.agencyName || user.agencyName || "").trim().toLowerCase();

  if (uid && (uid === q.lower || uid === q.strippedId)) {
    return { matched: true, score: 100, matchedBy: "uid" };
  }
  if (lalaId && (lalaId === q.strippedId || (q.digitsOnly && lalaId === q.digitsOnly))) {
    return { matched: true, score: 98, matchedBy: "lalaId" };
  }
  if (sellerCode && (sellerCode === q.lower || sellerCode === q.strippedId)) {
    return { matched: true, score: 96, matchedBy: "coinSellerId" };
  }
  if (
    (agencyCode && (agencyCode === q.lower || agencyCode === q.strippedId)) ||
    (agencyInvite && (agencyInvite === q.lower || agencyInvite === q.strippedId))
  ) {
    return { matched: true, score: 95, matchedBy: "agencyId" };
  }
  if (username && username === q.lower.replace(/^@/, "")) {
    return { matched: true, score: 92, matchedBy: "username" };
  }
  if (phone && (phone === q.lower || (q.digitsOnly.length >= 6 && phoneDigits === q.digitsOnly))) {
    return { matched: true, score: 90, matchedBy: "phone" };
  }
  if (email && email === q.lower) {
    return { matched: true, score: 88, matchedBy: "email" };
  }

  // Partial matches
  if (lalaId && q.digitsOnly.length >= 2 && lalaId.includes(q.digitsOnly)) {
    return { matched: true, score: 80, matchedBy: "lalaId_partial" };
  }
  if (sellerCode && sellerCode.includes(q.lower)) {
    return { matched: true, score: 78, matchedBy: "coinSellerId_partial" };
  }
  if (agencyCode && agencyCode.includes(q.lower)) {
    return { matched: true, score: 76, matchedBy: "agencyId_partial" };
  }
  if (username && username.includes(q.lower.replace(/^@/, ""))) {
    return { matched: true, score: 74, matchedBy: "username_partial" };
  }
  if (displayName && displayName.includes(q.lower)) {
    return { matched: true, score: 72, matchedBy: "displayName" };
  }
  if (agencyName && agencyName.includes(q.lower)) {
    return { matched: true, score: 70, matchedBy: "agencyName" };
  }
  if (uid && uid.includes(q.lower)) {
    return { matched: true, score: 65, matchedBy: "uid_partial" };
  }
  if (phoneDigits && q.digitsOnly.length >= 4 && phoneDigits.includes(q.digitsOnly)) {
    return { matched: true, score: 62, matchedBy: "phone_partial" };
  }
  return { matched: false, score: 0, matchedBy: "" };
}

function buildCoinSellerRoleAssignment({
  user,
  existingSeller,
  sellerCode,
  initialInventory = null,
  dailyLimit = 0,
  maxPerTx = 0,
  commissionRate = 5,
  active = true,
  badgeOverride = null,
}) {
  if (!user || !user.userId) {
    throw new Error("Target user is required");
  }
  const safeDaily = Math.max(0, Math.floor(Number(dailyLimit) || 0));
  const safeMaxPerTx = Math.max(0, Math.floor(Number(maxPerTx) || 0));
  const safeRate = Math.max(0, Math.min(50, Math.floor(Number(commissionRate) || 0)));
  const stockBalance =
    initialInventory !== null && initialInventory !== undefined
      ? Math.max(0, Math.floor(Number(initialInventory) || 0))
      : Math.max(0, Math.floor(Number(existingSeller?.stockBalance) || 0));

  const code =
    String(sellerCode || existingSeller?.sellerCode || "").trim() ||
    `CS-${String(user.lalaId || user.userId).slice(-4).toUpperCase()}`;

  const currentRole = String(user.role || "user").trim();
  const preservedHigherRoles = new Set(["ceo", "super_admin", "admin", "agency_owner", "host"]);
  const resolvedRole = active
    ? preservedHigherRoles.has(currentRole)
      ? currentRole
      : "coin_seller"
    : currentRole === "coin_seller"
      ? "user"
      : currentRole;

  const override =
    badgeOverride !== null && badgeOverride !== undefined
      ? Boolean(badgeOverride)
      : Boolean(user.coinSellerBadgeOverride);

  const badgeEnabled = override ? Boolean(user.coinSellerBadge) : Boolean(active);
  const existingBadges = Array.isArray(user.assignedBadges) ? [...user.assignedBadges] : [];
  const filteredBadges = existingBadges.filter((b) => String(b).toLowerCase() !== "coin_seller");
  const nextBadges = badgeEnabled ? [...filteredBadges, "coin_seller"] : filteredBadges;

  return {
    sellerDoc: {
      uid: String(user.userId),
      userName: String(user.displayName || "Coin Seller").slice(0, 80),
      lalaId: String(user.lalaId || "").slice(0, 32),
      sellerCode: code.slice(0, 32),
      active: Boolean(active),
      verifiedBadge: badgeEnabled,
      stockBalance,
      dailyLimit: safeDaily,
      maxPerTx: safeMaxPerTx,
      commissionRate: safeRate,
      totalCoinsSold: Math.max(0, Math.floor(Number(existingSeller?.totalCoinsSold) || 0)),
      totalTransactions: Math.max(0, Math.floor(Number(existingSeller?.totalTransactions) || 0)),
    },
    userPatch: {
      role: resolvedRole,
      coinSellerActive: Boolean(active),
      coinSellerCode: code.slice(0, 32),
      coinSellerBadge: badgeEnabled,
      coinSellerBadgeOverride: override,
      assignedBadges: nextBadges,
    },
    publicProfilePatch: {
      coinSellerActive: Boolean(active),
      coinSellerCode: code.slice(0, 32),
      coinSellerBadge: badgeEnabled,
      assignedBadges: nextBadges,
    },
  };
}

function buildCoinSellerRoleRemoval({ user, existingSeller }) {
  if (!user || !user.userId) {
    throw new Error("Target user is required");
  }
  const currentRole = String(user.role || "user").trim();
  const resolvedRole = currentRole === "coin_seller" ? "user" : currentRole;
  const existingBadges = Array.isArray(user.assignedBadges) ? [...user.assignedBadges] : [];
  const nextBadges = existingBadges.filter((b) => String(b).toLowerCase() !== "coin_seller");

  return {
    sellerPatch: {
      active: false,
      verifiedBadge: false,
      stockBalance: Math.max(0, Math.floor(Number(existingSeller?.stockBalance) || 0)),
    },
    userPatch: {
      role: resolvedRole,
      coinSellerActive: false,
      coinSellerBadge: false,
      coinSellerBadgeOverride: false,
      assignedBadges: nextBadges,
    },
    publicProfilePatch: {
      coinSellerActive: false,
      coinSellerBadge: false,
      assignedBadges: nextBadges,
    },
  };
}

function computeSellerInventoryAdjustment({
  currentStock,
  amount,
  direction,
  reason,
  idempotencyKey,
}) {
  const safeCurrent = Math.max(0, Math.floor(Number(currentStock) || 0));
  const safeAmount = Math.floor(Number(amount) || 0);
  const cleanDir = String(direction || "").toLowerCase();
  const cleanReason =
    String(reason || "").trim() ||
    (cleanDir === "deduct" ? "CEO stock deduction" : "CEO unlimited stock credit");

  if (safeAmount <= 0) {
    return { ok: false, reason: "amount_must_be_positive" };
  }
  if (!["add", "deduct"].includes(cleanDir)) {
    return { ok: false, reason: "invalid_direction" };
  }
  if (cleanDir === "deduct" && safeAmount > safeCurrent) {
    return { ok: false, reason: "insufficient_seller_inventory" };
  }

  const newStock = cleanDir === "add" ? safeCurrent + safeAmount : safeCurrent - safeAmount;
  const cleanKey = String(idempotencyKey || "")
    .replace(/[^a-zA-Z0-9_-]/g, "")
    .slice(0, 64);

  return {
    ok: true,
    direction: cleanDir,
    amount: safeAmount,
    previousStock: safeCurrent,
    newStock,
    reason: cleanReason.slice(0, 240),
    ledgerId: cleanKey ? `csinv_${cleanKey}` : `csinv_${Date.now()}`,
  };
}

function computeSellerToCustomerCoinTransfer({
  seller,
  recipient,
  amount,
  alreadySoldToday = 0,
  idempotencyKey,
}) {
  const safeAmount = Math.floor(Number(amount) || 0);
  if (!seller || !seller.uid) return { ok: false, reason: "seller_not_found" };
  if (seller.active !== true) return { ok: false, reason: "seller_inactive" };
  if (!recipient || !recipient.userId) return { ok: false, reason: "recipient_not_found" };
  if (String(seller.uid) === String(recipient.userId)) {
    return { ok: false, reason: "self_transfer_forbidden" };
  }
  if (safeAmount <= 0) return { ok: false, reason: "amount_must_be_positive" };

  const sellerStock = Math.max(0, Math.floor(Number(seller.stockBalance) || 0));

  if (safeAmount > sellerStock) {
    return { ok: false, reason: "insufficient_seller_inventory" };
  }

  const recipientBefore = Math.max(0, Math.floor(Number(recipient.coinsBalance) || 0));
  const cleanKey = String(idempotencyKey || "")
    .replace(/[^a-zA-Z0-9_-]/g, "")
    .slice(0, 64);

  return {
    ok: true,
    txId: cleanKey ? `cstx_${cleanKey}` : `cstx_${Date.now()}`,
    amount: safeAmount,
    sellerStockBefore: sellerStock,
    sellerStockAfter: sellerStock - safeAmount,
    recipientCoinsBefore: recipientBefore,
    recipientCoinsAfter: recipientBefore + safeAmount,
    newTotalCoinsSold: Math.max(0, Math.floor(Number(seller.totalCoinsSold) || 0)) + safeAmount,
    newTotalTransactions: Math.max(0, Math.floor(Number(seller.totalTransactions) || 0)) + 1,
  };
}

function computeGiftAndDiamondSettlement({
  txId,
  senderUid,
  senderCoinsBalance,
  receiverUid,
  receiverWithdrawalDiamonds = 0,
  receiverRewardPoints = 0,
  coinsSpent,
  receiverRewardPercent = 70,
  platformSharePercent = 30,
  agencyActive = false,
  agencyCommissionPercent = 0,
  parentAgencyRate = 0,
  childAgencyRate = 0,
  alreadyProcessed = false,
}) {
  if (alreadyProcessed) {
    return { ok: false, duplicate: true, reason: "already_processed" };
  }
  if (!senderUid || !receiverUid) {
    return { ok: false, duplicate: false, reason: "invalid_participants" };
  }
  if (String(senderUid) === String(receiverUid)) {
    return { ok: false, duplicate: false, reason: "self_gift_forbidden" };
  }
  const safeCoins = Math.floor(Number(coinsSpent) || 0);
  const safeSenderBal = Math.max(0, Math.floor(Number(senderCoinsBalance) || 0));
  if (safeCoins <= 0) {
    return { ok: false, duplicate: false, reason: "invalid_gift_amount" };
  }
  if (safeSenderBal < safeCoins) {
    return { ok: false, duplicate: false, reason: "insufficient_coins" };
  }

  // Preserve exact LALA LIVE economy: 70% host withdrawal diamonds, 30% platform (configurable via appSettings/global)
  const safeReceiverPct = Math.max(1, Math.min(99, Math.floor(Number(receiverRewardPercent) || 70)));
  const safePlatformPct =
    safeReceiverPct + Math.floor(Number(platformSharePercent) || 30) === 100
      ? Math.floor(Number(platformSharePercent) || 30)
      : Math.max(1, 100 - safeReceiverPct);

  const diamondsAwarded = Math.min(safeCoins, Math.max(1, multiplyPercentExact(safeCoins, safeReceiverPct)));
  const platformShareCoins = Math.max(0, safeCoins - diamondsAwarded);
  const effectiveAgencyPct = agencyActive
    ? Math.max(0, Math.min(20, Math.floor(Number(agencyCommissionPercent) || 0)))
    : 0;
  // Agency Commission = Host Receiving Amount (70% of gift value) * Agency Commission %
  const agencyCommissionCoins = multiplyPercentExact(diamondsAwarded, effectiveAgencyPct);
  const overrideRate = agencyActive
    ? calculateDiffRate(parentAgencyRate, childAgencyRate)
    : 0;
  const parentOverrideCoins = multiplyPercentExact(diamondsAwarded, overrideRate);

  const safePrevDiamonds = Math.max(0, Math.floor(Number(receiverWithdrawalDiamonds) || 0));
  const safePrevReward = Math.max(0, Math.floor(Number(receiverRewardPoints) || 0));
  const senderCoinsAfter = safeSenderBal - safeCoins;
  if (senderCoinsAfter < 0) {
    return { ok: false, duplicate: false, reason: "negative_balance_forbidden" };
  }

  return {
    ok: true,
    duplicate: false,
    txId: String(txId || `gtx_${Date.now()}`),
    coinsSpent: safeCoins,
    senderCoinsBefore: safeSenderBal,
    senderCoinsAfter,
    diamondsAwarded,
    platformShareCoins,
    receiverRewardPercent: safeReceiverPct,
    platformSharePercent: safePlatformPct,
    agencyCommissionCoins,
    parentOverrideCoins,
    receiverWithdrawalDiamondsBefore: safePrevDiamonds,
    receiverWithdrawalDiamondsAfter: safePrevDiamonds + diamondsAwarded,
    receiverRewardPointsAfter: safePrevReward + diamondsAwarded,
  };
}

function resolveAuthoritativeGiftCatalogPrice({ giftId, quantity, catalogDoc }) {
  const cleanId = String(giftId || "").trim();
  if (!cleanId) {
    return { ok: false, reason: "invalid_gift_id" };
  }
  const qty = Math.floor(Number(quantity));
  if (!Number.isFinite(qty) || qty < 1 || qty > 999) {
    return { ok: false, reason: "invalid_quantity" };
  }
  if (!catalogDoc) {
    return { ok: false, reason: "gift_not_found" };
  }
  if (catalogDoc.enabled === false) {
    return { ok: false, reason: "gift_disabled" };
  }
  const unitCoinCost = Math.floor(Number(catalogDoc.coinCost) || 0);
  if (unitCoinCost <= 0) {
    return { ok: false, reason: "invalid_gift_price" };
  }
  return {
    ok: true,
    giftId: cleanId,
    giftName: String(catalogDoc.name || "Gift").slice(0, 60),
    giftEmoji: String(catalogDoc.emoji || "🎁").slice(0, 16),
    giftCategory: String(catalogDoc.category || "Normal").slice(0, 40),
    unitCoinCost,
    quantity: qty,
    coinsSpent: unitCoinCost * qty,
  };
}

function applyBadgeOrFrameMutation({
  user,
  targetKind, // "badge" | "frame"
  action, // "assign" | "remove" | "replace"
  itemId,
  replaceWithId = "",
}) {
  if (!user || !user.userId) return { ok: false, reason: "user_required" };
  const cleanId = String(itemId || "").trim().slice(0, 64);
  if (!cleanId) return { ok: false, reason: "item_id_required" };
  if (!["badge", "frame"].includes(targetKind)) {
    return { ok: false, reason: "invalid_target_kind" };
  }
  if (!["assign", "remove", "replace"].includes(action)) {
    return { ok: false, reason: "invalid_action" };
  }

  const field = targetKind === "badge" ? "assignedBadges" : "assignedFrames";
  const current = Array.isArray(user[field])
    ? user[field].map((x) => String(x).trim()).filter(Boolean)
    : [];

  let next = [...current];
  if (action === "assign") {
    if (!next.includes(cleanId)) next.push(cleanId);
  } else if (action === "remove") {
    next = next.filter((x) => x !== cleanId);
  } else if (action === "replace") {
    const replacement = String(replaceWithId || "").trim().slice(0, 64);
    if (!replacement) return { ok: false, reason: "replacement_id_required" };
    next = next.filter((x) => x !== cleanId && x !== replacement);
    next.push(replacement);
  }

  const patch = { [field]: next };
  if (targetKind === "badge") {
    patch.coinSellerBadge = next.includes("coin_seller");
    patch.bdBadge = next.includes("bd");
    patch.agencyBadge = next.includes("agency") || next.includes("sub_agency");
  } else if (targetKind === "frame") {
    patch.equippedFrameId = next.length > 0 ? next[next.length - 1] : "";
  }

  return {
    ok: true,
    field,
    previous: current,
    next,
    patch,
  };
}

function computeHostDiamondWithdrawalDecision({
  availableDiamonds,
  pendingDiamonds,
  requestAmount,
  currentStatus,
  action, // "submit" | "approve" | "paid" | "reject"
  minWithdrawalDiamonds = 1000,
}) {
  const avail = Math.max(0, Math.floor(Number(availableDiamonds) || 0));
  const pend = Math.max(0, Math.floor(Number(pendingDiamonds) || 0));
  const amt = Math.floor(Number(requestAmount) || 0);
  const status = String(currentStatus || "pending").toLowerCase();

  if (action === "submit") {
    if (amt <= 0) return { ok: false, reason: "invalid_amount" };
    if (amt < minWithdrawalDiamonds) return { ok: false, reason: "below_minimum" };
    if (amt > avail) return { ok: false, reason: "insufficient_withdrawal_diamonds" };
    return {
      ok: true,
      newStatus: "pending",
      newAvailableDiamonds: avail - amt,
      newPendingDiamonds: pend + amt,
    };
  }

  if (status === "paid" || status === "rejected") {
    return { ok: false, reason: "already_finalized" };
  }

  if (action === "approve") {
    return {
      ok: true,
      newStatus: "approved",
      newAvailableDiamonds: avail,
      newPendingDiamonds: pend,
    };
  }

  if (action === "paid") {
    return {
      ok: true,
      newStatus: "paid",
      newAvailableDiamonds: avail,
      newPendingDiamonds: Math.max(0, pend - amt),
    };
  }

  if (action === "reject") {
    return {
      ok: true,
      newStatus: "rejected",
      newAvailableDiamonds: avail + amt,
      newPendingDiamonds: Math.max(0, pend - amt),
    };
  }

  return { ok: false, reason: "invalid_action" };
}

const VIRTUAL_ITEM_PREFIXES = Object.freeze({
  profile_frame: "FRAME",
  id_frame: "IDFRAME",
  live_frame: "LIVEFRAME",
  entry_animation: "ENTRY",
  gift: "GIFT",
  bag: "BAG",
  unique_id: "UID",
  badge: "BADGE",
  effect: "EFFECT",
  custom: "ITEM",
});

function generatePrefixedVirtualItemId(itemType, sequenceNumber) {
  const prefix = VIRTUAL_ITEM_PREFIXES[String(itemType || "").toLowerCase()] || "ITEM";
  const seq = Math.max(1, Math.floor(Number(sequenceNumber) || 1));
  return `${prefix}-${String(seq).padStart(6, "0")}`;
}

function resolveAuthoritativeVirtualItemOption(item, optionId) {
  if (!item || item.published !== true || item.archived === true) {
    return { ok: false, reason: "item_unavailable" };
  }
  const options = Array.isArray(item.durationOptions) ? item.durationOptions : [];
  const opt = options.find((o) => o && o.optionId === optionId);
  if (!opt) return { ok: false, reason: "invalid_duration_option" };
  if (opt.active !== true) return { ok: false, reason: "duration_disabled" };
  const priceCoins = Math.floor(Number(opt.priceCoins) || 0);
  const durationDays = Math.floor(Number(opt.durationDays) || 0);
  if (priceCoins <= 0) return { ok: false, reason: "invalid_price" };
  if (durationDays < 0 || durationDays > 36500) return { ok: false, reason: "invalid_duration" };
  return {
    ok: true,
    option: {
      optionId: String(opt.optionId),
      label: String(opt.label || (durationDays === 0 ? "Permanent" : `${durationDays} Days`)),
      durationDays,
      priceCoins,
      permanent: durationDays === 0,
    },
  };
}

function computeVirtualStorePurchase({ item, optionId, userCoinsBalance, nowMillis }) {
  const resolved = resolveAuthoritativeVirtualItemOption(item, optionId);
  if (!resolved.ok) return resolved;
  const bal = Math.floor(Number(userCoinsBalance) || 0);
  const price = resolved.option.priceCoins;
  if (bal < price) {
    return { ok: false, reason: "insufficient_coins", requiredCoins: price, availableCoins: bal };
  }
  const now = Math.floor(Number(nowMillis) || Date.now());
  const expiresAtMillis = resolved.option.permanent
    ? 0
    : now + resolved.option.durationDays * 86_400_000;
  return {
    ok: true,
    priceCoins: price,
    coinsAfter: bal - price,
    durationDays: resolved.option.durationDays,
    durationLabel: resolved.option.label,
    permanent: resolved.option.permanent,
    expiresAtMillis,
  };
}

function computeAdminVirtualItemAssignment({
  userCoinsBalance,
  durationDays,
  isPaidAssignment = false,
  chargeCoins = 0,
  nowMillis,
}) {
  const days = Math.max(0, Math.floor(Number(durationDays) || 0));
  const bal = Math.floor(Number(userCoinsBalance) || 0);
  const coins = isPaidAssignment ? Math.floor(Number(chargeCoins) || 0) : 0;
  if (isPaidAssignment && coins <= 0) return { ok: false, reason: "invalid_charge_amount" };
  if (isPaidAssignment && bal < coins) return { ok: false, reason: "insufficient_user_coins" };
  const now = Math.floor(Number(nowMillis) || Date.now());
  const permanent = days === 0;
  return {
    ok: true,
    source: isPaidAssignment ? "admin_paid" : "admin_grant",
    coinsPaid: coins,
    coinsAfter: bal - coins,
    durationDays: days,
    permanent,
    expiresAtMillis: permanent ? 0 : now + days * 86_400_000,
  };
}

function isUserVirtualItemUsable(record, nowMillis) {
  if (!record || record.active !== true || record.revoked === true) return false;
  if (record.permanent === true) return true;
  const now = Math.floor(Number(nowMillis) || Date.now());
  return Math.floor(Number(record.expiresAtMillis) || 0) > now;
}

function parseIsoScheduleMillis(dateStr, endOfDay) {
  const clean = String(dateStr || "").trim();
  if (!clean) return 0;
  const parts = clean.split("-");
  if (parts.length !== 3) return 0;
  const year = Number(parts[0]);
  const month = Number(parts[1]);
  const day = Number(parts[2]);
  if (!Number.isInteger(year) || !Number.isInteger(month) || !Number.isInteger(day)) return 0;
  if (month < 1 || month > 12 || day < 1 || day > 31) return 0;
  return endOfDay
    ? Date.UTC(year, month - 1, day, 23, 59, 59, 999)
    : Date.UTC(year, month - 1, day, 0, 0, 0, 0);
}

function evaluateBannerEligibility(banner, placement = "all", audienceContext = "all", nowMs = Date.now()) {
  if (!banner || typeof banner !== "object") {
    return { eligible: false, reason: "missing_banner" };
  }
  if (banner.active !== true) {
    return { eligible: false, reason: "inactive" };
  }
  if (banner.published === false) {
    return { eligible: false, reason: "draft" };
  }
  const now = Math.floor(Number(nowMs) || Date.now());
  const startMs =
    Number(banner.startAtMillis) > 0
      ? Number(banner.startAtMillis)
      : parseIsoScheduleMillis(banner.startDate, false);
  const endMs =
    Number(banner.endAtMillis) > 0
      ? Number(banner.endAtMillis)
      : parseIsoScheduleMillis(banner.endDate, true);

  if (startMs > 0 && now < startMs) {
    return { eligible: false, reason: "scheduled_future" };
  }
  if (endMs > 0 && now > endMs) {
    return { eligible: false, reason: "expired" };
  }

  const reqPlacement = String(placement || "all").trim().toLowerCase();
  const primaryPlacement = String(banner.placement || "all").trim().toLowerCase();
  const placementsList = Array.isArray(banner.placements)
    ? banner.placements.map((p) => String(p || "").trim().toLowerCase()).filter(Boolean)
    : [];
  const placementMatched =
    reqPlacement === "all" ||
    primaryPlacement === "all" ||
    primaryPlacement === reqPlacement ||
    placementsList.includes("all") ||
    placementsList.includes(reqPlacement);
  if (!placementMatched) {
    return { eligible: false, reason: "placement_mismatch" };
  }

  const targetAudience = String(banner.targetAudience || "all").trim().toLowerCase();
  if (targetAudience && targetAudience !== "all") {
    const userAudiences = Array.isArray(audienceContext)
      ? audienceContext.map((a) => String(a || "").trim().toLowerCase())
      : [String(audienceContext || "all").trim().toLowerCase()];
    if (!userAudiences.includes("all") && !userAudiences.includes(targetAudience)) {
      return { eligible: false, reason: "audience_mismatch" };
    }
  }

  return { eligible: true, reason: "live" };
}

function selectBannerShardIndex(bannerId, uid, shardCount = 20) {
  const safeCount = Math.max(1, Math.min(100, Math.floor(Number(shardCount) || 20)));
  const key = `${String(bannerId || "")}:${String(uid || "")}`;
  let hash = 2166136261;
  for (let i = 0; i < key.length; i += 1) {
    hash ^= key.charCodeAt(i);
    hash = Math.imul(hash, 16777619) >>> 0;
  }
  return hash % safeCount;
}

function evaluateRateLimitWindow({ timestamps = [], nowMs = Date.now(), windowMs = 60_000, maxRequests = 30 }) {
  const now = Math.floor(Number(nowMs) || Date.now());
  const safeWindow = Math.max(1000, Math.floor(Number(windowMs) || 60_000));
  const safeMax = Math.max(1, Math.floor(Number(maxRequests) || 30));
  const cutoff = now - safeWindow;
  const activeTimestamps = (Array.isArray(timestamps) ? timestamps : [])
    .map((t) => Number(t) || 0)
    .filter((t) => t > cutoff && t <= now)
    .sort((a, b) => a - b);

  if (activeTimestamps.length >= safeMax) {
    const oldest = activeTimestamps[0];
    const retryAfterMs = Math.max(1, oldest + safeWindow - now);
    return {
      allowed: false,
      remaining: 0,
      retryAfterMs,
      prunedTimestamps: activeTimestamps,
    };
  }

  const nextTimestamps = [...activeTimestamps, now];
  return {
    allowed: true,
    remaining: Math.max(0, safeMax - nextTimestamps.length),
    retryAfterMs: 0,
    prunedTimestamps: nextTimestamps,
  };
}

const SAFE_MAX_LEDGER_BALANCE = Number.MAX_SAFE_INTEGER;

function computeAdminCoinAdjustment({ currentCoinsBalance, amountCoins, direction }) {
  const safeCurrent = Math.max(0, Math.floor(Number(currentCoinsBalance) || 0));
  const safeAmount = Math.floor(Number(amountCoins) || 0);
  const cleanDir = String(direction || "").trim().toLowerCase();
  if (!Number.isSafeInteger(safeAmount) || safeAmount <= 0) {
    return { ok: false, reason: "amount_must_be_positive" };
  }
  if (!["add", "deduct"].includes(cleanDir)) {
    return { ok: false, reason: "invalid_direction" };
  }
  if (cleanDir === "deduct") {
    if (safeAmount > safeCurrent) {
      return { ok: false, reason: "insufficient_user_coins", available: safeCurrent, required: safeAmount };
    }
    return {
      ok: true,
      direction: "deduct",
      amount: safeAmount,
      previousBalance: safeCurrent,
      newBalance: safeCurrent - safeAmount,
    };
  }
  if (safeAmount > SAFE_MAX_LEDGER_BALANCE - safeCurrent) {
    return { ok: false, reason: "balance_overflow_guard" };
  }
  return {
    ok: true,
    direction: "add",
    amount: safeAmount,
    previousBalance: safeCurrent,
    newBalance: safeCurrent + safeAmount,
  };
}

function buildEconomyLedgerEntry({
  txId,
  senderUid = "",
  senderName = "",
  receiverUid = "",
  receiverName = "",
  transactionType = "admin_credit",
  coinAmount = 0,
  diamondAmount = 0,
  platformShareCoins = 0,
  agencyCommissionCoins = 0,
  giftId = "",
  giftName = "",
  giftQuantity = 0,
  roomId = "",
  previousBalance = 0,
  newBalance = 0,
  currency = "COINS",
  status = "completed",
  note = "",
  createdAtMillis = Date.now(),
  serverTimestampValue = null,
}) {
  const cleanTxId = String(txId || "").trim().slice(0, 128);
  const payload = {
    id: cleanTxId,
    txId: cleanTxId,
    senderUid: String(senderUid || "").trim().slice(0, 128),
    senderName: String(senderName || "").trim().slice(0, 80),
    receiverUid: String(receiverUid || "").trim().slice(0, 128),
    receiverName: String(receiverName || "").trim().slice(0, 80),
    transactionType: String(transactionType || "admin_credit").trim().slice(0, 48),
    coinAmount: Math.max(0, Math.floor(Number(coinAmount) || 0)),
    diamondAmount: Math.max(0, Math.floor(Number(diamondAmount) || 0)),
    platformShareCoins: Math.max(0, Math.floor(Number(platformShareCoins) || 0)),
    agencyCommissionCoins: Math.max(0, Math.floor(Number(agencyCommissionCoins) || 0)),
    giftId: String(giftId || "").trim().slice(0, 64),
    giftName: String(giftName || "").trim().slice(0, 80),
    giftQuantity: Math.max(0, Math.floor(Number(giftQuantity) || 0)),
    roomId: String(roomId || "").trim().slice(0, 128),
    previousBalance: Math.max(0, Math.floor(Number(previousBalance) || 0)),
    newBalance: Math.max(0, Math.floor(Number(newBalance) || 0)),
    currency: String(currency || "COINS").trim().toUpperCase().slice(0, 16),
    status: String(status || "completed").trim().toLowerCase().slice(0, 32),
    note: String(note || "").trim().slice(0, 240),
    createdAtMillis: Math.max(0, Math.floor(Number(createdAtMillis) || Date.now())),
  };
  if (serverTimestampValue !== null && serverTimestampValue !== undefined) {
    payload.createdAt = serverTimestampValue;
  }
  return payload;
}

const VALID_ACCOUNT_STATUSES = ["active", "muted", "suspended", "banned"];
const VALID_STAFF_ROLES = [
  "user",
  "host",
  "agent",
  "coin_seller",
  "bd_manager",
  "sub_admin",
  "admin",
];
const STAFF_PERMISSION_KEYS = [
  "permUserManagement",
  "permCoinManagement",
  "permCoinSellerManagement",
  "permGiftManagement",
  "permHostAgencyManagement",
  "permAgentManagement",
  "permCommissionManagement",
  "permWithdrawalManagement",
  "permFaceVerification",
  "permBannerManagement",
  "permVirtualStoreManagement",
  "permBroadcastNotifications",
  "permReportsAnalytics",
  "permAuditLogs",
];

function computeFaceVerificationCeoDecision({ decision, currentStatus = "pending" }) {
  const cleanDecision = String(decision || "").trim().toLowerCase();
  if (!["approve", "reject", "reject_block", "suspend_account"].includes(cleanDecision)) {
    return { ok: false, reason: "invalid_face_decision" };
  }
  if (cleanDecision === "approve") {
    return {
      ok: true,
      requestStatus: "approved",
      userFaceStatus: "verified",
      blueTickVerified: true,
      permanentlyBlocked: false,
      suspendAccount: false,
      previousStatus: String(currentStatus || "pending"),
    };
  }
  if (cleanDecision === "suspend_account") {
    return {
      ok: true,
      requestStatus: "rejected",
      userFaceStatus: "blocked",
      blueTickVerified: false,
      permanentlyBlocked: true,
      suspendAccount: true,
      previousStatus: String(currentStatus || "pending"),
    };
  }
  return {
    ok: true,
    requestStatus: "rejected",
    userFaceStatus: cleanDecision === "reject_block" ? "blocked" : "rejected",
    blueTickVerified: false,
    permanentlyBlocked: cleanDecision === "reject_block",
    suspendAccount: false,
    previousStatus: String(currentStatus || "pending"),
  };
}

function validateUserAccountModeration({
  targetUid,
  actorUid,
  targetEmail = "",
  newStatus = "active",
  newRole = null,
}) {
  const cleanTarget = String(targetUid || "").trim();
  if (!cleanTarget) return { ok: false, reason: "missing_target_uid" };
  if (String(targetEmail || "").trim().toLowerCase() === CEO_EMAIL) {
    return { ok: false, reason: "cannot_moderate_ceo_account" };
  }
  if (cleanTarget === String(actorUid || "").trim()) {
    return { ok: false, reason: "cannot_moderate_self" };
  }
  const cleanStatus = String(newStatus || "active").trim().toLowerCase();
  if (!VALID_ACCOUNT_STATUSES.includes(cleanStatus)) {
    return { ok: false, reason: "invalid_account_status" };
  }
  let validatedRole = null;
  if (newRole !== null && newRole !== undefined && String(newRole).trim() !== "") {
    const candidateRole = String(newRole).trim().toLowerCase();
    if (!VALID_STAFF_ROLES.includes(candidateRole)) {
      return { ok: false, reason: "invalid_user_role" };
    }
    validatedRole = candidateRole;
  }
  return {
    ok: true,
    status: cleanStatus,
    role: validatedRole,
    shouldRevokeTokens: cleanStatus === "banned" || cleanStatus === "suspended",
  };
}

function sanitizeStaffPermissionMatrix(inputPermissions = {}) {
  const normalized = {};
  for (const key of STAFF_PERMISSION_KEYS) {
    normalized[key] = Boolean(inputPermissions && inputPermissions[key] === true);
  }
  return normalized;
}

module.exports = {
  CEO_EMAIL,
  SAFE_MAX_LEDGER_BALANCE,
  STALE_ROOM_HEARTBEAT_TIMEOUT_MS,
  DEFAULT_AGENCY_TIERS,
  OFFICIAL_BADGE_TYPES,
  VIRTUAL_ITEM_PREFIXES,
  VALID_ACCOUNT_STATUSES,
  VALID_STAFF_ROLES,
  STAFF_PERMISSION_KEYS,
  calculateDiffRate,
  deterministicLedgerId,
  isAgentPrivilegeActive,
  computeServerOverrideSettlement,
  wouldCreateCycle,
  isVerifiedCeoToken,
  isRoomStale,
  streamingLevelForXp,
  evaluateStreamingSessionXp,
  validateCosmeticOwnership,
  multiplyPercentExact,
  resolveAgencyTier,
  computeMonthlyAgencyCommission,
  computeDirectSendSplit,
  isTransactionEligibleForAgency,
  getUtcMonthKey,
  buildStatementId,
  buildPaymentIdempotencyId,
  validateAgencyCommissionConfig,
  normalizeUserSearchQuery,
  matchesGlobalUserQuery,
  buildCoinSellerRoleAssignment,
  buildCoinSellerRoleRemoval,
  computeSellerInventoryAdjustment,
  computeSellerToCustomerCoinTransfer,
  computeGiftAndDiamondSettlement,
  resolveAuthoritativeGiftCatalogPrice,
  applyBadgeOrFrameMutation,
  computeHostDiamondWithdrawalDecision,
  generatePrefixedVirtualItemId,
  resolveAuthoritativeVirtualItemOption,
  computeVirtualStorePurchase,
  computeAdminVirtualItemAssignment,
  isUserVirtualItemUsable,
  evaluateBannerEligibility,
  selectBannerShardIndex,
  evaluateRateLimitWindow,
  computeAdminCoinAdjustment,
  buildEconomyLedgerEntry,
  computeFaceVerificationCeoDecision,
  validateUserAccountModeration,
  sanitizeStaffPermissionMatrix,
};

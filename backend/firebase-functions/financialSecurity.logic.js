/**
 * Pure server-side Financial Security, Freeze, Unfreeze, Fraud Investigation,
 * Recovery, and Owner Asset Generation engine for LALA LIVE.
 *
 * Mirrored 1:1 with `OwnerFinancialSecurityEngine.kt` on Android so backend Cloud Functions,
 * Firestore Security Rules, Android repositories, and unit tests enforce identical invariants.
 */

const CEO_OWNER_EMAIL = "abudulrouf31@gmail.com";

const FREEZE_MODES = Object.freeze([
  "none",
  "freeze_recharge_coins",
  "freeze_withdraw_diamonds",
  "freeze_all_coins",
  "freeze_all_diamonds",
  "complete_financial_freeze",
]);

const FREEZE_AMOUNT_MODES = Object.freeze([
  "entire_available",
  "specific_amount",
  "category_only",
]);

const UNFREEZE_OPTIONS = Object.freeze([
  "unfreeze_entire_account",
  "unfreeze_selected_coins",
  "unfreeze_selected_diamonds",
  "unfreeze_recharge_coins",
  "unfreeze_withdrawal_diamonds",
]);

const INVESTIGATION_CATEGORIES = Object.freeze([
  "suspected_fake_coin_generation",
  "unauthorized_coin_transfer",
  "financial_scam",
  "suspicious_withdrawal",
  "unauthorized_wallet_modification",
  "duplicate_or_manipulated_transactions",
  "other_financial_violation",
]);

const INVESTIGATION_STATUSES = Object.freeze([
  "pending",
  "under_review",
  "completed",
  "dismissed",
]);

const COIN_WALLET_DESTINATIONS = Object.freeze([
  "user_wallet",
  "agent_wallet",
  "coin_seller_inventory",
  "coin_trading_wallet",
]);

const DIAMOND_WALLET_DESTINATIONS = Object.freeze([
  "eligible_diamond_wallet",
]);

const AUDIT_ACTION_TYPES = Object.freeze([
  "coin_generation",
  "diamond_generation",
  "coin_transfer",
  "diamond_transfer",
  "coin_recovery",
  "diamond_recovery",
  "recovered_balance_transfer",
  "account_freeze",
  "partial_freeze",
  "complete_financial_freeze",
  "account_unfreeze",
  "withdrawal_restriction",
  "investigation_status_change",
]);

const MAX_SAFE_LEDGER_AMOUNT = 9_000_000_000_000_000; // < Number.MAX_SAFE_INTEGER

function safeInt(v) {
  const n = Math.floor(Number(v) || 0);
  if (!Number.isFinite(n) || n < 0) return 0;
  return Math.min(n, MAX_SAFE_LEDGER_AMOUNT);
}

function sanitizeKey(raw, fallbackPrefix = "op") {
  const cleaned = String(raw || "")
    .replace(/[^a-zA-Z0-9_-]/g, "")
    .slice(0, 64);
  return cleaned || `${fallbackPrefix}_${Date.now()}`;
}

/**
 * Verifies that the caller is the verified application owner (CEO/Owner).
 * Never trusts client profile role fields, local storage, or unverified emails.
 */
function isVerifiedOwnerToken(authToken) {
  if (!authToken || typeof authToken !== "object") return false;
  const email = typeof authToken.email === "string" ? authToken.email.trim().toLowerCase() : "";
  const verifiedEmailOwner = email === CEO_OWNER_EMAIL && authToken.email_verified === true;
  const customClaimOwner = authToken.lalaOwner === true && authToken.email_verified === true;
  return verifiedEmailOwner || customClaimOwner;
}

/**
 * Authoritative financial restriction evaluator for every sensitive financial operation.
 *
 * Supported operationTypes:
 * - "gift_send"
 * - "coin_transfer"
 * - "coin_receive"
 * - "coin_trade"
 * - "coin_exchange"
 * - "diamond_withdraw"
 * - "diamond_transfer"
 * - "seller_transfer"
 * - "store_purchase"
 * - "owner_wallet_op"
 */
function evaluateAccountFinancialRestriction(userDoc, operationType, opts = {}) {
  const u = userDoc || {};
  const mode = String(u.financialFreezeMode || "none").trim().toLowerCase();
  const completeFreeze = Boolean(u.completeFinancialFreeze) || mode === "complete_financial_freeze";
  const coinFreeze =
    completeFreeze ||
    Boolean(u.coinFreezeActive) ||
    mode === "freeze_recharge_coins" ||
    mode === "freeze_all_coins";
  const diamondFreeze =
    completeFreeze ||
    Boolean(u.diamondFreezeActive) ||
    mode === "freeze_withdraw_diamonds" ||
    mode === "freeze_all_diamonds";
  const reason = String(u.financialFreezeReason || "Owner financial security restriction active").trim();

  if (operationType === "owner_wallet_op") {
    if (opts.isVerifiedOwner === true) {
      return { allowed: true, code: "ok", reason: "", mode };
    }
    if (completeFreeze || coinFreeze || diamondFreeze) {
      return {
        allowed: false,
        code: "owner_freeze_override_required",
        reason: `Account has an active financial freeze (${mode}). Only verified Owner may override.`,
        mode,
      };
    }
    return { allowed: true, code: "ok", reason: "", mode };
  }

  if (completeFreeze) {
    return {
      allowed: false,
      code: "complete_financial_freeze",
      reason: `Financial operations blocked (Complete Financial Freeze): ${reason}`,
      mode,
    };
  }

  switch (operationType) {
    case "gift_send":
    case "coin_transfer":
    case "coin_trade":
    case "seller_transfer":
    case "store_purchase":
      if (coinFreeze) {
        return {
          allowed: false,
          code: "coins_frozen",
          reason: `Coin operations are restricted (${mode}): ${reason}`,
          mode,
        };
      }
      return { allowed: true, code: "ok", reason: "", mode };

    case "diamond_withdraw":
    case "diamond_transfer":
      if (diamondFreeze) {
        return {
          allowed: false,
          code: "diamonds_frozen",
          reason: `Diamond withdrawals and transfers are restricted (${mode}): ${reason}`,
          mode,
        };
      }
      return { allowed: true, code: "ok", reason: "", mode };

    case "coin_exchange":
      // Exchanging diamonds to coins requires diamond unlock AND coin unlock.
      if (diamondFreeze || coinFreeze) {
        return {
          allowed: false,
          code: diamondFreeze ? "diamonds_frozen" : "coins_frozen",
          reason: `Coin/Diamond exchange is restricted (${mode}): ${reason}`,
          mode,
        };
      }
      return { allowed: true, code: "ok", reason: "", mode };

    case "coin_receive":
      // Complete freeze already returned blocked above; partial coin/diamond freeze still allows audited receipts unless complete freeze.
      return { allowed: true, code: "ok", reason: "", mode };

    default:
      if (coinFreeze || diamondFreeze) {
        return {
          allowed: false,
          code: "financial_restricted",
          reason: `Financial activity restricted (${mode}): ${reason}`,
          mode,
        };
      }
      return { allowed: true, code: "ok", reason: "", mode };
  }
}

/**
 * Extracts normalized spendable vs frozen balances from a user document.
 */
function extractWalletSnapshot(userDoc) {
  const u = userDoc || {};
  const availableCoins = safeInt(u.coinsBalance);
  const tradableCoins = safeInt(u.tradableCoinsBalance);
  const frozenRechargeCoins = safeInt(u.frozenRechargeCoins);
  const frozenCoins = Math.max(frozenRechargeCoins, safeInt(u.frozenCoins));

  const rawWd = u.withdrawalDiamonds !== undefined ? safeInt(u.withdrawalDiamonds) : safeInt(u.rewardPointsBalance);
  const availableDiamonds = Math.max(rawWd, safeInt(u.rewardPointsBalance));
  const pendingWithdrawalDiamonds = safeInt(u.pendingWithdrawalDiamonds);
  const frozenWithdrawalDiamonds = safeInt(u.frozenWithdrawalDiamonds);
  const frozenDiamonds = Math.max(frozenWithdrawalDiamonds, safeInt(u.frozenDiamonds));

  return {
    availableCoins,
    tradableCoins,
    frozenRechargeCoins,
    frozenCoins,
    availableDiamonds,
    pendingWithdrawalDiamonds,
    frozenWithdrawalDiamonds,
    frozenDiamonds,
  };
}

/**
 * Computes an atomic Owner Freeze plan (A, B, C, D, or E).
 * Never destroys coins/diamonds, never creates negative balances, never suspends accountStatus.
 */
function computeFreezePlan({
  userDoc,
  freezeMode,
  amountMode = "entire_available",
  specificAmount = 0,
  reason = "",
  investigationCategory = "",
  relatedTransactionId = "",
  idempotencyKey = "",
}) {
  const cleanMode = String(freezeMode || "").trim().toLowerCase();
  const cleanAmountMode = String(amountMode || "entire_available").trim().toLowerCase();
  const cleanReason = String(reason || "").trim();
  const cleanCategory = String(investigationCategory || "").trim().toLowerCase();

  if (!FREEZE_MODES.includes(cleanMode) || cleanMode === "none") {
    return { ok: false, reason: "invalid_freeze_mode" };
  }
  if (!FREEZE_AMOUNT_MODES.includes(cleanAmountMode)) {
    return { ok: false, reason: "invalid_amount_mode" };
  }
  if (cleanReason.length < 3 || cleanReason.length > 300) {
    return { ok: false, reason: "reason_required_3_to_300_chars" };
  }
  if (!INVESTIGATION_CATEGORIES.includes(cleanCategory)) {
    return { ok: false, reason: "invalid_investigation_category" };
  }

  const snap = extractWalletSnapshot(userDoc);
  const reqAmt = safeInt(specificAmount);

  let coinsToFreeze = 0;
  let rechargeCoinsToFreeze = 0;
  let diamondsToFreeze = 0;
  let withdrawalDiamondsToFreeze = 0;
  let assetType = "ALL";
  let actionType = "account_freeze";

  const isCoinMode = cleanMode === "freeze_recharge_coins" || cleanMode === "freeze_all_coins";
  const isDiamondMode = cleanMode === "freeze_withdraw_diamonds" || cleanMode === "freeze_all_diamonds";
  const isCompleteMode = cleanMode === "complete_financial_freeze";

  if (isCoinMode) {
    assetType = cleanMode === "freeze_recharge_coins" ? "RECHARGE_COINS" : "COINS";
    if (cleanAmountMode === "specific_amount") {
      if (reqAmt <= 0) return { ok: false, reason: "specific_amount_must_be_positive" };
      if (reqAmt > snap.availableCoins) {
        return { ok: false, reason: `cannot_freeze_more_than_available_coins (${snap.availableCoins})` };
      }
      coinsToFreeze = reqAmt;
      actionType = "partial_freeze";
    } else {
      // entire_available or category_only freezes all currently available coins in that category
      coinsToFreeze = snap.availableCoins;
      actionType = "account_freeze";
    }
    if (cleanMode === "freeze_recharge_coins") {
      rechargeCoinsToFreeze = coinsToFreeze;
    }
  } else if (isDiamondMode) {
    assetType = cleanMode === "freeze_withdraw_diamonds" ? "WITHDRAWAL_DIAMONDS" : "DIAMONDS";
    if (cleanAmountMode === "specific_amount") {
      if (reqAmt <= 0) return { ok: false, reason: "specific_amount_must_be_positive" };
      if (reqAmt > snap.availableDiamonds) {
        return { ok: false, reason: `cannot_freeze_more_than_available_diamonds (${snap.availableDiamonds})` };
      }
      diamondsToFreeze = reqAmt;
      actionType = "partial_freeze";
    } else {
      diamondsToFreeze = snap.availableDiamonds;
      actionType = cleanMode === "freeze_withdraw_diamonds" ? "withdrawal_restriction" : "account_freeze";
    }
    if (cleanMode === "freeze_withdraw_diamonds") {
      withdrawalDiamondsToFreeze = diamondsToFreeze;
    }
  } else if (isCompleteMode) {
    assetType = "ALL";
    actionType = "complete_financial_freeze";
    coinsToFreeze = snap.availableCoins;
    rechargeCoinsToFreeze = snap.availableCoins;
    diamondsToFreeze = snap.availableDiamonds;
    withdrawalDiamondsToFreeze = snap.availableDiamonds;
  }

  const nextAvailableCoins = snap.availableCoins - coinsToFreeze;
  const nextFrozenCoins = snap.frozenCoins + coinsToFreeze;
  const nextFrozenRechargeCoins = snap.frozenRechargeCoins + rechargeCoinsToFreeze;

  const nextAvailableDiamonds = snap.availableDiamonds - diamondsToFreeze;
  const nextFrozenDiamonds = snap.frozenDiamonds + diamondsToFreeze;
  const nextFrozenWithdrawalDiamonds = snap.frozenWithdrawalDiamonds + withdrawalDiamondsToFreeze;

  if (nextAvailableCoins < 0 || nextAvailableDiamonds < 0) {
    return { ok: false, reason: "negative_balance_prevented" };
  }

  // Flag semantics:
  // A partial specific-amount freeze locks the frozen amount away from spendable balance while leaving
  // remaining available balance usable unless entire_available/category_only/complete_financial_freeze is chosen.
  const lockAllCoinSpend =
    isCompleteMode || (isCoinMode && cleanAmountMode !== "specific_amount");
  const lockAllDiamondWithdraw =
    isCompleteMode || (isDiamondMode && cleanAmountMode !== "specific_amount");

  const prevCoinFreeze = Boolean(userDoc && userDoc.coinFreezeActive);
  const prevDiamondFreeze = Boolean(userDoc && userDoc.diamondFreezeActive);
  const prevCompleteFreeze = Boolean(userDoc && userDoc.completeFinancialFreeze);

  const nextCompleteFreeze = prevCompleteFreeze || isCompleteMode;
  const nextCoinFreeze = nextCompleteFreeze || prevCoinFreeze || lockAllCoinSpend;
  const nextDiamondFreeze = nextCompleteFreeze || prevDiamondFreeze || lockAllDiamondWithdraw;
  const nextFinancialFreezeActive =
    nextCompleteFreeze ||
    nextCoinFreeze ||
    nextDiamondFreeze ||
    nextFrozenCoins > 0 ||
    nextFrozenDiamonds > 0;

  const effectiveMode = nextCompleteFreeze
    ? "complete_financial_freeze"
    : cleanMode;

  const cleanKey = sanitizeKey(idempotencyKey, "frz");
  return {
    ok: true,
    freezeId: `frz_${cleanKey}`,
    idempotencyKey: cleanKey,
    actionType,
    assetType,
    freezeMode: cleanMode,
    effectiveMode,
    amountMode: cleanAmountMode,
    coinsFrozenDelta: coinsToFreeze,
    rechargeCoinsFrozenDelta: rechargeCoinsToFreeze,
    diamondsFrozenDelta: diamondsToFreeze,
    withdrawalDiamondsFrozenDelta: withdrawalDiamondsToFreeze,
    previousState: {
      ...snap,
      financialFreezeMode: String((userDoc && userDoc.financialFreezeMode) || "none"),
      financialFreezeActive: Boolean(userDoc && userDoc.financialFreezeActive),
      coinFreezeActive: prevCoinFreeze,
      diamondFreezeActive: prevDiamondFreeze,
      completeFinancialFreeze: prevCompleteFreeze,
    },
    nextState: {
      availableCoins: nextAvailableCoins,
      frozenCoins: nextFrozenCoins,
      frozenRechargeCoins: nextFrozenRechargeCoins,
      availableDiamonds: nextAvailableDiamonds,
      frozenDiamonds: nextFrozenDiamonds,
      frozenWithdrawalDiamonds: nextFrozenWithdrawalDiamonds,
      financialFreezeMode: effectiveMode,
      financialFreezeActive: nextFinancialFreezeActive,
      coinFreezeActive: nextCoinFreeze,
      diamondFreezeActive: nextDiamondFreeze,
      completeFinancialFreeze: nextCompleteFreeze,
    },
    reason: cleanReason,
    investigationCategory: cleanCategory,
    relatedTransactionId: String(relatedTransactionId || "").trim().slice(0, 128),
  };
}

/**
 * Computes an atomic Owner Unfreeze plan.
 */
function computeUnfreezePlan({
  userDoc,
  unfreezeOption,
  specificAmount = 0,
  reason = "",
  originalFreezeId = "",
  idempotencyKey = "",
}) {
  const cleanOption = String(unfreezeOption || "").trim().toLowerCase();
  const cleanReason = String(reason || "").trim();

  if (!UNFREEZE_OPTIONS.includes(cleanOption)) {
    return { ok: false, reason: "invalid_unfreeze_option" };
  }
  if (cleanReason.length < 3 || cleanReason.length > 300) {
    return { ok: false, reason: "unfreeze_reason_required" };
  }

  const snap = extractWalletSnapshot(userDoc);
  const reqAmt = safeInt(specificAmount);

  let coinsToUnfreeze = 0;
  let rechargeCoinsToUnfreeze = 0;
  let diamondsToUnfreeze = 0;
  let withdrawalDiamondsToUnfreeze = 0;
  let assetType = "ALL";

  let nextCoinFreeze = Boolean(userDoc && userDoc.coinFreezeActive);
  let nextDiamondFreeze = Boolean(userDoc && userDoc.diamondFreezeActive);
  let nextCompleteFreeze = Boolean(userDoc && userDoc.completeFinancialFreeze);

  switch (cleanOption) {
    case "unfreeze_entire_account":
      assetType = "ALL";
      coinsToUnfreeze = snap.frozenCoins;
      rechargeCoinsToUnfreeze = snap.frozenRechargeCoins;
      diamondsToUnfreeze = snap.frozenDiamonds;
      withdrawalDiamondsToUnfreeze = snap.frozenWithdrawalDiamonds;
      nextCoinFreeze = false;
      nextDiamondFreeze = false;
      nextCompleteFreeze = false;
      break;

    case "unfreeze_selected_coins":
      assetType = "COINS";
      if (reqAmt > 0) {
        if (reqAmt > snap.frozenCoins) {
          return { ok: false, reason: `cannot_unfreeze_more_than_frozen_coins (${snap.frozenCoins})` };
        }
        coinsToUnfreeze = reqAmt;
        rechargeCoinsToUnfreeze = Math.min(reqAmt, snap.frozenRechargeCoins);
      } else {
        coinsToUnfreeze = snap.frozenCoins;
        rechargeCoinsToUnfreeze = snap.frozenRechargeCoins;
      }
      if (snap.frozenCoins - coinsToUnfreeze === 0) {
        nextCoinFreeze = false;
        nextCompleteFreeze = false;
      }
      break;

    case "unfreeze_recharge_coins":
      assetType = "RECHARGE_COINS";
      if (reqAmt > 0) {
        if (reqAmt > snap.frozenRechargeCoins) {
          return { ok: false, reason: `cannot_unfreeze_more_than_frozen_recharge_coins (${snap.frozenRechargeCoins})` };
        }
        rechargeCoinsToUnfreeze = reqAmt;
        coinsToUnfreeze = Math.min(reqAmt, snap.frozenCoins);
      } else {
        rechargeCoinsToUnfreeze = snap.frozenRechargeCoins;
        coinsToUnfreeze = Math.min(snap.frozenRechargeCoins, snap.frozenCoins);
      }
      if (snap.frozenRechargeCoins - rechargeCoinsToUnfreeze === 0) {
        nextCoinFreeze = false;
        nextCompleteFreeze = false;
      }
      break;

    case "unfreeze_selected_diamonds":
      assetType = "DIAMONDS";
      if (reqAmt > 0) {
        if (reqAmt > snap.frozenDiamonds) {
          return { ok: false, reason: `cannot_unfreeze_more_than_frozen_diamonds (${snap.frozenDiamonds})` };
        }
        diamondsToUnfreeze = reqAmt;
        withdrawalDiamondsToUnfreeze = Math.min(reqAmt, snap.frozenWithdrawalDiamonds);
      } else {
        diamondsToUnfreeze = snap.frozenDiamonds;
        withdrawalDiamondsToUnfreeze = snap.frozenWithdrawalDiamonds;
      }
      if (snap.frozenDiamonds - diamondsToUnfreeze === 0) {
        nextDiamondFreeze = false;
        nextCompleteFreeze = false;
      }
      break;

    case "unfreeze_withdrawal_diamonds":
      assetType = "WITHDRAWAL_DIAMONDS";
      if (reqAmt > 0) {
        if (reqAmt > snap.frozenWithdrawalDiamonds) {
          return { ok: false, reason: `cannot_unfreeze_more_than_frozen_withdrawal_diamonds (${snap.frozenWithdrawalDiamonds})` };
        }
        withdrawalDiamondsToUnfreeze = reqAmt;
        diamondsToUnfreeze = Math.min(reqAmt, snap.frozenDiamonds);
      } else {
        withdrawalDiamondsToUnfreeze = snap.frozenWithdrawalDiamonds;
        diamondsToUnfreeze = Math.min(snap.frozenWithdrawalDiamonds, snap.frozenDiamonds);
      }
      if (snap.frozenWithdrawalDiamonds - withdrawalDiamondsToUnfreeze === 0) {
        nextDiamondFreeze = false;
        nextCompleteFreeze = false;
      }
      break;
  }

  const nextAvailableCoins = snap.availableCoins + coinsToUnfreeze;
  const nextFrozenCoins = Math.max(0, snap.frozenCoins - coinsToUnfreeze);
  const nextFrozenRechargeCoins = Math.max(0, snap.frozenRechargeCoins - rechargeCoinsToUnfreeze);

  const nextAvailableDiamonds = snap.availableDiamonds + diamondsToUnfreeze;
  const nextFrozenDiamonds = Math.max(0, snap.frozenDiamonds - diamondsToUnfreeze);
  const nextFrozenWithdrawalDiamonds = Math.max(0, snap.frozenWithdrawalDiamonds - withdrawalDiamondsToUnfreeze);

  let nextMode = "none";
  if (nextCompleteFreeze) nextMode = "complete_financial_freeze";
  else if (nextCoinFreeze && nextDiamondFreeze) nextMode = "complete_financial_freeze";
  else if (nextCoinFreeze) nextMode = nextFrozenRechargeCoins > 0 ? "freeze_recharge_coins" : "freeze_all_coins";
  else if (nextDiamondFreeze) nextMode = nextFrozenWithdrawalDiamonds > 0 ? "freeze_withdraw_diamonds" : "freeze_all_diamonds";

  const nextFinancialFreezeActive =
    nextCompleteFreeze ||
    nextCoinFreeze ||
    nextDiamondFreeze ||
    nextFrozenCoins > 0 ||
    nextFrozenDiamonds > 0;

  const cleanKey = sanitizeKey(idempotencyKey, "unfrz");
  return {
    ok: true,
    unfreezeId: `unfrz_${cleanKey}`,
    idempotencyKey: cleanKey,
    unfreezeOption: cleanOption,
    assetType,
    coinsUnfrozenDelta: coinsToUnfreeze,
    rechargeCoinsUnfrozenDelta: rechargeCoinsToUnfreeze,
    diamondsUnfrozenDelta: diamondsToUnfreeze,
    withdrawalDiamondsUnfrozenDelta: withdrawalDiamondsToUnfreeze,
    originalFreezeId: String(originalFreezeId || "").trim().slice(0, 128),
    previousMode: String((userDoc && userDoc.financialFreezeMode) || "none"),
    nextMode,
    reason: cleanReason,
    nextState: {
      availableCoins: nextAvailableCoins,
      frozenCoins: nextFrozenCoins,
      frozenRechargeCoins: nextFrozenRechargeCoins,
      availableDiamonds: nextAvailableDiamonds,
      frozenDiamonds: nextFrozenDiamonds,
      frozenWithdrawalDiamonds: nextFrozenWithdrawalDiamonds,
      financialFreezeMode: nextMode,
      financialFreezeActive: nextFinancialFreezeActive,
      coinFreezeActive: nextCoinFreeze,
      diamondFreezeActive: nextDiamondFreeze,
      completeFinancialFreeze: nextCompleteFreeze,
    },
  };
}

/**
 * Computes an atomic Owner Recovery plan for coins or diamonds incorrectly credited to a wrong account.
 * - Never creates negative balances.
 * - Never pretends spent/transferred/withdrawn assets were recovered.
 * - Supports partial recovery when only part of the original amount remains eligible.
 * - Can recover from available balance and (when `includeFrozen` is true) from frozen balance held on the account.
 */
function computeRecoveryPlan({
  userDoc,
  assetType, // "COINS" | "DIAMONDS"
  originalTransactionId,
  originalCreditedAmount,
  alreadyRecoveredForTx = 0,
  requestedRecoveryAmount = 0,
  includeFrozen = true,
  allowPartialRecovery = true,
  reason = "",
  idempotencyKey = "",
}) {
  const cleanAsset = String(assetType || "").trim().toUpperCase();
  const cleanTxId = String(originalTransactionId || "").trim();
  const cleanReason = String(reason || "").trim();

  if (!["COINS", "DIAMONDS"].includes(cleanAsset)) {
    return { ok: false, reason: "invalid_asset_type" };
  }
  if (cleanTxId.length < 3 || cleanTxId.length > 128) {
    return { ok: false, reason: "valid_original_transaction_id_required" };
  }
  if (cleanReason.length < 3 || cleanReason.length > 300) {
    return { ok: false, reason: "recovery_reason_required" };
  }

  const origAmt = safeInt(originalCreditedAmount);
  const prevRecovered = safeInt(alreadyRecoveredForTx);
  if (origAmt <= 0) {
    return { ok: false, reason: "original_credited_amount_must_be_positive" };
  }
  const remainingTxRecoverableCap = Math.max(0, origAmt - prevRecovered);
  if (remainingTxRecoverableCap <= 0) {
    return { ok: false, reason: "transaction_already_fully_recovered" };
  }

  const snap = extractWalletSnapshot(userDoc);
  const availBal = cleanAsset === "COINS" ? snap.availableCoins : snap.availableDiamonds;
  const frozenBal = includeFrozen
    ? (cleanAsset === "COINS" ? snap.frozenCoins : snap.frozenDiamonds)
    : 0;
  const totalEligibleOnAccount = availBal + frozenBal;

  const targetRequested =
    safeInt(requestedRecoveryAmount) > 0
      ? Math.min(safeInt(requestedRecoveryAmount), remainingTxRecoverableCap)
      : remainingTxRecoverableCap;

  if (totalEligibleOnAccount <= 0) {
    return {
      ok: false,
      reason: "assets_unavailable_already_spent_or_withdrawn",
      originalAmount: origAmt,
      availableBalance: availBal,
      frozenBalance: frozenBal,
      recoverableAmount: 0,
      unrecoverableAmount: targetRequested,
    };
  }

  if (totalEligibleOnAccount < targetRequested && !allowPartialRecovery) {
    return {
      ok: false,
      reason: "partial_recovery_not_confirmed",
      originalAmount: origAmt,
      availableBalance: availBal,
      frozenBalance: frozenBal,
      recoverableAmount: totalEligibleOnAccount,
      unrecoverableAmount: targetRequested - totalEligibleOnAccount,
    };
  }

  const recoverableAmount = Math.min(targetRequested, totalEligibleOnAccount);
  const unrecoverableAmount = Math.max(0, targetRequested - recoverableAmount);
  const isPartial = recoverableAmount < targetRequested;

  // Deduct from frozen first (if frozen was holding the disputed assets), then available.
  const deductedFromFrozen = Math.min(frozenBal, recoverableAmount);
  const deductedFromAvailable = recoverableAmount - deductedFromFrozen;

  if (deductedFromAvailable > availBal || deductedFromFrozen > frozenBal) {
    return { ok: false, reason: "negative_balance_prevented" };
  }

  const cleanKey = sanitizeKey(idempotencyKey, "rec");
  if (cleanAsset === "COINS") {
    const nextAvail = snap.availableCoins - deductedFromAvailable;
    const nextFrozen = snap.frozenCoins - deductedFromFrozen;
    const nextFrozenRecharge = Math.max(0, snap.frozenRechargeCoins - deductedFromFrozen);
    return {
      ok: true,
      recoveryId: `rec_${cleanKey}`,
      idempotencyKey: cleanKey,
      assetType: "COINS",
      actionType: "coin_recovery",
      originalTransactionId: cleanTxId,
      originalAmount: origAmt,
      requestedAmount: targetRequested,
      recoveredAmount: recoverableAmount,
      unrecoverableAmount,
      partialRecovery: isPartial,
      deductedFromAvailable,
      deductedFromFrozen,
      reason: cleanReason,
      nextState: {
        availableCoins: nextAvail,
        frozenCoins: nextFrozen,
        frozenRechargeCoins: nextFrozenRecharge,
      },
    };
  }

  const nextAvailD = snap.availableDiamonds - deductedFromAvailable;
  const nextFrozenD = snap.frozenDiamonds - deductedFromFrozen;
  const nextFrozenWd = Math.max(0, snap.frozenWithdrawalDiamonds - deductedFromFrozen);
  return {
    ok: true,
    recoveryId: `rec_${cleanKey}`,
    idempotencyKey: cleanKey,
    assetType: "DIAMONDS",
    actionType: "diamond_recovery",
    originalTransactionId: cleanTxId,
    originalAmount: origAmt,
    requestedAmount: targetRequested,
    recoveredAmount: recoverableAmount,
    unrecoverableAmount,
    partialRecovery: isPartial,
    deductedFromAvailable,
    deductedFromFrozen,
    reason: cleanReason,
    nextState: {
      availableDiamonds: nextAvailD,
      frozenDiamonds: nextFrozenD,
      frozenWithdrawalDiamonds: nextFrozenWd,
    },
  };
}

/**
 * Validates and plans a Transfer of Recovered Balances to a compatible recipient wallet.
 * Strictly forbids mixing Coins and Diamonds or crediting incompatible wallet types.
 */
function computeRecoveredTransferPlan({
  assetType, // "COINS" | "DIAMONDS"
  destinationWalletType,
  poolAvailableAmount,
  transferAmount,
  recipientUid,
  recipientUserDoc,
  reason = "",
  idempotencyKey = "",
}) {
  const cleanAsset = String(assetType || "").trim().toUpperCase();
  const cleanDest = String(destinationWalletType || "").trim().toLowerCase();
  const cleanReason = String(reason || "").trim();
  const amt = safeInt(transferAmount);
  const poolAvail = safeInt(poolAvailableAmount);

  if (!["COINS", "DIAMONDS"].includes(cleanAsset)) {
    return { ok: false, reason: "invalid_asset_type" };
  }
  if (!recipientUid || !recipientUserDoc) {
    return { ok: false, reason: "recipient_not_found" };
  }
  if (amt <= 0) {
    return { ok: false, reason: "transfer_amount_must_be_positive" };
  }
  if (amt > poolAvail) {
    return { ok: false, reason: `insufficient_recovered_pool_balance (${poolAvail})` };
  }
  if (cleanReason.length < 3 || cleanReason.length > 300) {
    return { ok: false, reason: "transfer_reason_required" };
  }

  // Strict asset-to-wallet compatibility check
  if (cleanAsset === "COINS" && !COIN_WALLET_DESTINATIONS.includes(cleanDest)) {
    return {
      ok: false,
      reason: `incompatible_wallet_for_coins (${cleanDest}); allowed: ${COIN_WALLET_DESTINATIONS.join(", ")}`,
    };
  }
  if (cleanAsset === "DIAMONDS" && !DIAMOND_WALLET_DESTINATIONS.includes(cleanDest)) {
    return {
      ok: false,
      reason: `incompatible_wallet_for_diamonds (${cleanDest}); allowed: ${DIAMOND_WALLET_DESTINATIONS.join(", ")}`,
    };
  }

  // Verify recipient is not under complete financial freeze
  const recvCheck = evaluateAccountFinancialRestriction(recipientUserDoc, "coin_receive");
  if (!recvCheck.allowed) {
    return { ok: false, reason: `recipient_frozen: ${recvCheck.reason}` };
  }

  const cleanKey = sanitizeKey(idempotencyKey, "rectx");
  return {
    ok: true,
    transferId: `rectx_${cleanKey}`,
    idempotencyKey: cleanKey,
    assetType: cleanAsset,
    destinationWalletType: cleanDest,
    recipientUid: String(recipientUid),
    amount: amt,
    poolRemainingAfter: poolAvail - amt,
    reason: cleanReason,
  };
}

/**
 * Computes an Owner-only Coin or Diamond generation plan.
 * Strictly tagged `isCustomerRevenue: false` so generated assets are NEVER counted as customer recharge revenue.
 */
function computeOwnerAssetGenerationPlan({
  assetType, // "COINS" | "DIAMONDS"
  destinationWalletType,
  amount,
  currentBalance = 0,
  reason = "",
  idempotencyKey = "",
}) {
  const cleanAsset = String(assetType || "").trim().toUpperCase();
  const cleanDest = String(destinationWalletType || "").trim().toLowerCase();
  const cleanReason = String(reason || "").trim();
  const amt = safeInt(amount);
  const curBal = safeInt(currentBalance);

  if (!["COINS", "DIAMONDS"].includes(cleanAsset)) {
    return { ok: false, reason: "invalid_asset_type" };
  }
  if (amt <= 0) {
    return { ok: false, reason: "generation_amount_must_be_positive" };
  }
  if (curBal > MAX_SAFE_LEDGER_AMOUNT - amt) {
    return { ok: false, reason: "balance_overflow_prevented" };
  }
  if (cleanReason.length < 3 || cleanReason.length > 300) {
    return { ok: false, reason: "generation_reason_required" };
  }
  if (cleanAsset === "COINS" && !COIN_WALLET_DESTINATIONS.includes(cleanDest)) {
    return { ok: false, reason: "incompatible_coin_wallet_destination" };
  }
  if (cleanAsset === "DIAMONDS" && !DIAMOND_WALLET_DESTINATIONS.includes(cleanDest)) {
    return { ok: false, reason: "incompatible_diamond_wallet_destination" };
  }

  const cleanKey = sanitizeKey(idempotencyKey, "ogen");
  return {
    ok: true,
    txId: `ogen_${cleanKey}`,
    idempotencyKey: cleanKey,
    assetType: cleanAsset,
    actionType: cleanAsset === "COINS" ? "coin_generation" : "diamond_generation",
    destinationWalletType: cleanDest,
    amount: amt,
    previousBalance: curBal,
    newBalance: curBal + amt,
    isCustomerRevenue: false,
    revenueClassification: "owner_generated_non_revenue",
    reason: cleanReason,
  };
}

/**
 * Evaluates a list of ledger/withdrawal/transfer transactions to produce non-accusatory
 * human-review risk alerts. Never automatically declares a user guilty or suspends them.
 */
function detectSuspiciousTransactions(transactions = [], thresholds = {}) {
  const largeCoinTx = safeInt(thresholds.largeCoinTx || 500_000);
  const largeDiamondWd = safeInt(thresholds.largeDiamondWithdrawal || 200_000);
  const rapidWindowMs = Number(thresholds.rapidWindowMs || 10 * 60 * 1000);
  const rapidCountTrigger = Number(thresholds.rapidCountTrigger || 4);

  const alerts = [];
  const bySender = new Map();

  for (const tx of transactions) {
    if (!tx) continue;
    const txId = String(tx.txId || tx.id || "");
    const type = String(tx.transactionType || tx.type || "").toLowerCase();
    const coins = safeInt(tx.coinAmount || tx.amountCoins || 0);
    const diamonds = safeInt(tx.diamondAmount || tx.amountPoints || 0);
    const ts = Number(tx.createdAtMillis || 0);
    const uid = String(tx.senderUid || tx.userId || tx.receiverUid || "");

    if (coins >= largeCoinTx && (type.includes("transfer") || type.includes("admin") || type.includes("seller"))) {
      alerts.push({
        alertId: `alert_coin_${txId}`,
        txId,
        targetUid: String(tx.receiverUid || uid),
        alertType: type.includes("admin") ? "unusual_coin_issuance" : "suspicious_coin_transaction",
        investigationCategory: type.includes("admin")
          ? "suspected_fake_coin_generation"
          : "unauthorized_coin_transfer",
        severity: coins >= largeCoinTx * 4 ? "high" : "medium",
        amount: coins,
        assetType: "COINS",
        summary: `Large coin activity (${coins.toLocaleString()} coins) flagged for human review.`,
        reviewStatus: "pending_review",
        humanReviewRequired: true,
        autoGuiltDeclared: false,
        createdAtMillis: ts,
      });
    }

    if (diamonds >= largeDiamondWd && type.includes("withdrawal")) {
      alerts.push({
        alertId: `alert_wd_${txId}`,
        txId,
        targetUid: String(tx.senderUid || tx.userId || ""),
        alertType: "suspicious_diamond_withdrawal",
        investigationCategory: "suspicious_withdrawal",
        severity: diamonds >= largeDiamondWd * 3 ? "high" : "medium",
        amount: diamonds,
        assetType: "DIAMONDS",
        summary: `High-value diamond withdrawal (${diamonds.toLocaleString()} diamonds) flagged for human review.`,
        reviewStatus: "pending_review",
        humanReviewRequired: true,
        autoGuiltDeclared: false,
        createdAtMillis: ts,
      });
    }

    if (uid && ts > 0) {
      if (!bySender.has(uid)) bySender.set(uid, []);
      bySender.get(uid).push({ txId, ts, coins, diamonds, type });
    }
  }

  // Rapid burst detection
  for (const [uid, items] of bySender.entries()) {
    items.sort((a, b) => a.ts - b.ts);
    for (let i = 0; i < items.length; i++) {
      let count = 1;
      for (let j = i + 1; j < items.length; j++) {
        if (items[j].ts - items[i].ts <= rapidWindowMs) count++;
        else break;
      }
      if (count >= rapidCountTrigger) {
        alerts.push({
          alertId: `alert_burst_${uid}_${items[i].txId}`,
          txId: items[i].txId,
          targetUid: uid,
          alertType: "suspicious_transfer_burst",
          investigationCategory: "duplicate_or_manipulated_transactions",
          severity: "medium",
          amount: items[i].coins || items[i].diamonds,
          assetType: items[i].coins >= items[i].diamonds ? "COINS" : "DIAMONDS",
          summary: `${count} rapid financial transactions within ${Math.round(rapidWindowMs / 60000)}m flagged for human review.`,
          reviewStatus: "pending_review",
          humanReviewRequired: true,
          autoGuiltDeclared: false,
          createdAtMillis: items[i].ts,
        });
        break;
      }
    }
  }

  return alerts;
}

/**
 * Builds an immutable, append-only Owner Financial Audit Log entry.
 */
function buildOwnerFinancialAuditRecord({
  actionId,
  ownerUid,
  targetUid,
  targetAppId = "",
  actionType,
  assetType,
  amount = 0,
  previousStatus = "",
  newStatus = "",
  reason = "",
  relatedTransactionId = "",
  idempotencyKey = "",
  createdAtMillis = Date.now(),
  serverTimestampValue = null,
}) {
  return {
    actionId: String(actionId || sanitizeKey(idempotencyKey, "ofa")),
    ownerUid: String(ownerUid || ""),
    targetUid: String(targetUid || ""),
    targetAppId: String(targetAppId || "").slice(0, 64),
    actionType: String(actionType || "account_freeze"),
    assetType: String(assetType || "ALL"),
    amount: safeInt(amount),
    previousStatus: String(previousStatus || "").slice(0, 120),
    newStatus: String(newStatus || "").slice(0, 120),
    reason: String(reason || "").slice(0, 300),
    relatedTransactionId: String(relatedTransactionId || "").slice(0, 128),
    idempotencyKey: String(idempotencyKey || "").slice(0, 64),
    createdAtMillis: Number(createdAtMillis) || Date.now(),
    createdAt: serverTimestampValue || new Date(Number(createdAtMillis) || Date.now()),
  };
}

module.exports = {
  CEO_OWNER_EMAIL,
  FREEZE_MODES,
  FREEZE_AMOUNT_MODES,
  UNFREEZE_OPTIONS,
  INVESTIGATION_CATEGORIES,
  INVESTIGATION_STATUSES,
  COIN_WALLET_DESTINATIONS,
  DIAMOND_WALLET_DESTINATIONS,
  AUDIT_ACTION_TYPES,
  isVerifiedOwnerToken,
  evaluateAccountFinancialRestriction,
  extractWalletSnapshot,
  computeFreezePlan,
  computeUnfreezePlan,
  computeRecoveryPlan,
  computeRecoveredTransferPlan,
  computeOwnerAssetGenerationPlan,
  detectSuspiciousTransactions,
  buildOwnerFinancialAuditRecord,
};

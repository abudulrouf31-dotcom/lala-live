const test = require("node:test");
const assert = require("node:assert/strict");
const {
  CEO_OWNER_EMAIL,
  isVerifiedOwnerToken,
  evaluateAccountFinancialRestriction,
  computeFreezePlan,
  computeUnfreezePlan,
  computeRecoveryPlan,
  computeRecoveredTransferPlan,
  computeOwnerAssetGenerationPlan,
  detectSuspiciousTransactions,
  buildOwnerFinancialAuditRecord,
} = require("./financialSecurity.logic");

function baseUser(overrides = {}) {
  return {
    userId: "user_target_1",
    lalaId: "884422",
    displayName: "Target Creator",
    role: "user",
    accountStatus: "active",
    coinsBalance: 100000,
    tradableCoinsBalance: 25000,
    withdrawalDiamonds: 50000,
    rewardPointsBalance: 50000,
    frozenCoins: 0,
    frozenRechargeCoins: 0,
    frozenDiamonds: 0,
    frozenWithdrawalDiamonds: 0,
    financialFreezeActive: false,
    financialFreezeMode: "none",
    coinFreezeActive: false,
    diamondFreezeActive: false,
    completeFinancialFreeze: false,
    financialFreezeReason: "",
    ...overrides,
  };
}

test("Scenario 1 & 17-19: Strict Owner-only auth matrix across all 6 roles", () => {
  // 1. Verified Application Owner (CEO) -> ALLOWED
  assert.equal(isVerifiedOwnerToken({ email: CEO_OWNER_EMAIL, email_verified: true }), true);
  // Unverified owner email -> DENIED
  assert.equal(isVerifiedOwnerToken({ email: CEO_OWNER_EMAIL, email_verified: false }), false);
  // 2. Ordinary Admin -> DENIED
  assert.equal(isVerifiedOwnerToken({ email: "admin@lalalive.app", email_verified: true, role: "admin" }), false);
  // 3. Agency Owner -> DENIED
  assert.equal(isVerifiedOwnerToken({ email: "agency@lalalive.app", email_verified: true, role: "agency_owner" }), false);
  // 4. Agent -> DENIED
  assert.equal(isVerifiedOwnerToken({ email: "agent@lalalive.app", email_verified: true, role: "agent" }), false);
  // 5. Coin Seller -> DENIED
  assert.equal(isVerifiedOwnerToken({ email: "seller@lalalive.app", email_verified: true, role: "coin_seller" }), false);
  // 6. Normal User -> DENIED
  assert.equal(isVerifiedOwnerToken({ email: "user@lalalive.app", email_verified: true, role: "user" }), false);
});

test("Scenario 2: Freeze Option A (freeze_recharge_coins) locks recharge coins non-destructively & blocks coin spend", () => {
  const user = baseUser({ coinsBalance: 80000 });
  const plan = computeFreezePlan({
    userDoc: user,
    freezeMode: "freeze_recharge_coins",
    amountMode: "entire_available",
    reason: "Suspected unauthorized recharge dispute",
    investigationCategory: "unauthorized_coin_transfer",
    idempotencyKey: "sc2_001",
  });
  assert.equal(plan.ok, true);
  assert.equal(plan.nextState.availableCoins, 0);
  assert.equal(plan.nextState.frozenCoins, 80000);
  assert.equal(plan.nextState.frozenRechargeCoins, 80000);
  assert.equal(plan.nextState.coinFreezeActive, true);
  assert.equal(plan.nextState.diamondFreezeActive, false);
  // Non-destructive total ownership check
  assert.equal(plan.nextState.availableCoins + plan.nextState.frozenCoins, 80000);
});

test("Scenario 3: Freeze Option B (freeze_withdraw_diamonds) locks withdrawal diamonds & blocks withdrawal", () => {
  const user = baseUser({ withdrawalDiamonds: 45000, rewardPointsBalance: 45000 });
  const plan = computeFreezePlan({
    userDoc: user,
    freezeMode: "freeze_withdraw_diamonds",
    amountMode: "entire_available",
    reason: "Suspicious diamond payout pattern",
    investigationCategory: "suspicious_withdrawal",
    idempotencyKey: "sc3_001",
  });
  assert.equal(plan.ok, true);
  assert.equal(plan.nextState.availableDiamonds, 0);
  assert.equal(plan.nextState.frozenDiamonds, 45000);
  assert.equal(plan.nextState.frozenWithdrawalDiamonds, 45000);
  assert.equal(plan.nextState.diamondFreezeActive, true);
  assert.equal(plan.nextState.coinFreezeActive, false);
});

test("Scenario 4: Freeze Option C (freeze_all_coins) & Option D (freeze_all_diamonds)", () => {
  const user = baseUser({ coinsBalance: 60000, withdrawalDiamonds: 30000, rewardPointsBalance: 30000 });
  const cPlan = computeFreezePlan({
    userDoc: user,
    freezeMode: "freeze_all_coins",
    amountMode: "entire_available",
    reason: "All coins hold for audit",
    investigationCategory: "financial_scam",
  });
  assert.equal(cPlan.ok, true);
  assert.equal(cPlan.nextState.frozenCoins, 60000);
  assert.equal(cPlan.nextState.availableCoins, 0);

  const dPlan = computeFreezePlan({
    userDoc: user,
    freezeMode: "freeze_all_diamonds",
    amountMode: "entire_available",
    reason: "All diamonds hold for audit",
    investigationCategory: "financial_scam",
  });
  assert.equal(dPlan.ok, true);
  assert.equal(dPlan.nextState.frozenDiamonds, 30000);
  assert.equal(dPlan.nextState.availableDiamonds, 0);
});

test("Scenario 5: Freeze Option E (complete_financial_freeze) freezes all coins & diamonds without suspending accountStatus", () => {
  const user = baseUser({ coinsBalance: 90000, withdrawalDiamonds: 40000, rewardPointsBalance: 40000 });
  const plan = computeFreezePlan({
    userDoc: user,
    freezeMode: "complete_financial_freeze",
    amountMode: "entire_available",
    reason: "Full financial security hold during fraud audit",
    investigationCategory: "duplicate_or_manipulated_transactions",
  });
  assert.equal(plan.ok, true);
  assert.equal(plan.nextState.completeFinancialFreeze, true);
  assert.equal(plan.nextState.coinFreezeActive, true);
  assert.equal(plan.nextState.diamondFreezeActive, true);
  assert.equal(plan.nextState.availableCoins, 0);
  assert.equal(plan.nextState.frozenCoins, 90000);
  assert.equal(plan.nextState.availableDiamonds, 0);
  assert.equal(plan.nextState.frozenDiamonds, 40000);
  assert.equal(user.accountStatus, "active");
});

test("Scenario 6: Partial specific-amount freeze locks exact amount & refuses freezing more than available", () => {
  const user = baseUser({ coinsBalance: 50000 });
  const okPartial = computeFreezePlan({
    userDoc: user,
    freezeMode: "freeze_all_coins",
    amountMode: "specific_amount",
    specificAmount: 15000,
    reason: "Partial disputed amount lock",
    investigationCategory: "unauthorized_coin_transfer",
  });
  assert.equal(okPartial.ok, true);
  assert.equal(okPartial.actionType, "partial_freeze");
  assert.equal(okPartial.nextState.availableCoins, 35000);
  assert.equal(okPartial.nextState.frozenCoins, 15000);
  assert.equal(okPartial.nextState.coinFreezeActive, false); // Remaining 35,000 still available

  const overFreeze = computeFreezePlan({
    userDoc: user,
    freezeMode: "freeze_all_coins",
    amountMode: "specific_amount",
    specificAmount: 75000,
    reason: "Over-freeze attempt",
    investigationCategory: "unauthorized_coin_transfer",
  });
  assert.equal(overFreeze.ok, false);
});

test("Scenarios 7-10: Backend freeze gates block gift sending, coin transfers, coin trading, withdrawals, store purchases, and non-owner overrides", () => {
  const coinFrozenUser = baseUser({ financialFreezeMode: "freeze_all_coins", coinFreezeActive: true, financialFreezeActive: true, financialFreezeReason: "Audit hold" });
  const diamondFrozenUser = baseUser({ financialFreezeMode: "freeze_withdraw_diamonds", diamondFreezeActive: true, financialFreezeActive: true, financialFreezeReason: "Payout hold" });
  const completeFrozenUser = baseUser({ financialFreezeMode: "complete_financial_freeze", completeFinancialFreeze: true, coinFreezeActive: true, diamondFreezeActive: true, financialFreezeActive: true, financialFreezeReason: "Complete hold" });

  // Scenario 7: Gift sending while coins frozen -> BLOCKED
  assert.equal(evaluateAccountFinancialRestriction(coinFrozenUser, "gift_send").allowed, false);
  // Scenario 8: Coin transfer & trading & seller transfer & store purchase while coins frozen -> BLOCKED
  assert.equal(evaluateAccountFinancialRestriction(coinFrozenUser, "coin_transfer").allowed, false);
  assert.equal(evaluateAccountFinancialRestriction(coinFrozenUser, "coin_trade").allowed, false);
  assert.equal(evaluateAccountFinancialRestriction(coinFrozenUser, "seller_transfer").allowed, false);
  assert.equal(evaluateAccountFinancialRestriction(coinFrozenUser, "store_purchase").allowed, false);
  // Scenario 9: Diamond withdrawal & exchange while diamonds frozen -> BLOCKED
  assert.equal(evaluateAccountFinancialRestriction(diamondFrozenUser, "diamond_withdraw").allowed, false);
  assert.equal(evaluateAccountFinancialRestriction(diamondFrozenUser, "diamond_transfer").allowed, false);
  assert.equal(evaluateAccountFinancialRestriction(diamondFrozenUser, "coin_exchange").allowed, false);
  // Scenario 10: Complete freeze blocks receiving coins too; ordinary admin blocked, verified Owner allowed
  assert.equal(evaluateAccountFinancialRestriction(completeFrozenUser, "coin_receive").allowed, false);
  assert.equal(evaluateAccountFinancialRestriction(completeFrozenUser, "owner_wallet_op", { isVerifiedOwner: false }).allowed, false);
  assert.equal(evaluateAccountFinancialRestriction(completeFrozenUser, "owner_wallet_op", { isVerifiedOwner: true }).allowed, true);
});

test("Scenarios 11-12: Unfreeze entire account and unfreeze selected partial balance cleanly restore exact totals", () => {
  const frozenUser = baseUser({
    coinsBalance: 10000,
    frozenCoins: 40000,
    frozenRechargeCoins: 40000,
    withdrawalDiamonds: 0,
    rewardPointsBalance: 0,
    frozenDiamonds: 20000,
    frozenWithdrawalDiamonds: 20000,
    financialFreezeActive: true,
    financialFreezeMode: "complete_financial_freeze",
    coinFreezeActive: true,
    diamondFreezeActive: true,
    completeFinancialFreeze: true,
  });

  // Scenario 12: Partial coin unfreeze (15,000 of 40,000)
  const partialUnf = computeUnfreezePlan({
    userDoc: frozenUser,
    unfreezeOption: "unfreeze_selected_coins",
    specificAmount: 15000,
    reason: "Verified partial clearance",
    originalFreezeId: "frz_001",
  });
  assert.equal(partialUnf.ok, true);
  assert.equal(partialUnf.nextState.availableCoins, 25000);
  assert.equal(partialUnf.nextState.frozenCoins, 25000);
  assert.equal(partialUnf.nextState.financialFreezeActive, true);

  // Over-unfreeze rejected
  const overUnf = computeUnfreezePlan({
    userDoc: frozenUser,
    unfreezeOption: "unfreeze_selected_coins",
    specificAmount: 99999,
    reason: "Invalid over-unfreeze",
  });
  assert.equal(overUnf.ok, false);

  // Scenario 11: Full account unfreeze
  const fullUnf = computeUnfreezePlan({
    userDoc: frozenUser,
    unfreezeOption: "unfreeze_entire_account",
    reason: "Investigation cleared completely",
    originalFreezeId: "frz_001",
  });
  assert.equal(fullUnf.ok, true);
  assert.equal(fullUnf.nextState.availableCoins, 50000);
  assert.equal(fullUnf.nextState.frozenCoins, 0);
  assert.equal(fullUnf.nextState.availableDiamonds, 20000);
  assert.equal(fullUnf.nextState.frozenDiamonds, 0);
  assert.equal(fullUnf.nextState.financialFreezeActive, false);
  assert.equal(fullUnf.nextState.financialFreezeMode, "none");
});

test("Scenarios 13-15: Full recovery, partial recovery when part was spent, and refusal when fully spent (never negative)", () => {
  // Scenario 13: Full recovery from frozen + available
  const userFull = baseUser({ coinsBalance: 20000, frozenCoins: 30000, frozenRechargeCoins: 30000 });
  const recFull = computeRecoveryPlan({
    userDoc: userFull,
    assetType: "COINS",
    originalTransactionId: "tx_err_100",
    originalCreditedAmount: 50000,
    reason: "Wrong recipient ID transfer recovery",
  });
  assert.equal(recFull.ok, true);
  assert.equal(recFull.recoveredAmount, 50000);
  assert.equal(recFull.unrecoverableAmount, 0);
  assert.equal(recFull.partialRecovery, false);
  assert.equal(recFull.deductedFromFrozen, 30000);
  assert.equal(recFull.deductedFromAvailable, 20000);
  assert.equal(recFull.nextState.availableCoins, 0);
  assert.equal(recFull.nextState.frozenCoins, 0);

  // Scenario 14: Partial recovery (only 12,000 left of 50,000)
  const userPartial = baseUser({ coinsBalance: 12000, frozenCoins: 0 });
  const recPartial = computeRecoveryPlan({
    userDoc: userPartial,
    assetType: "COINS",
    originalTransactionId: "tx_err_101",
    originalCreditedAmount: 50000,
    allowPartialRecovery: true,
    reason: "Partial recovery of remaining balance",
  });
  assert.equal(recPartial.ok, true);
  assert.equal(recPartial.recoveredAmount, 12000);
  assert.equal(recPartial.unrecoverableAmount, 38000);
  assert.equal(recPartial.partialRecovery, true);
  assert.equal(recPartial.nextState.availableCoins, 0);

  // Scenario 15: Already fully spent -> refuses pretending recovery happened & never goes negative
  const userSpent = baseUser({ coinsBalance: 0, frozenCoins: 0 });
  const recSpent = computeRecoveryPlan({
    userDoc: userSpent,
    assetType: "COINS",
    originalTransactionId: "tx_err_102",
    originalCreditedAmount: 50000,
    allowPartialRecovery: true,
    reason: "Attempt recover spent coins",
  });
  assert.equal(recSpent.ok, false);
  assert.equal(recSpent.recoverableAmount, 0);
});

test("Scenario 16: Recovered balance transfer enforces strict Coin vs Diamond wallet compatibility", () => {
  const recipient = baseUser({ userId: "recipient_ok" });
  const validCoinTx = computeRecoveredTransferPlan({
    assetType: "COINS",
    destinationWalletType: "coin_trading_wallet",
    poolAvailableAmount: 50000,
    transferAmount: 20000,
    recipientUid: "recipient_ok",
    recipientUserDoc: recipient,
    reason: "Reissue recovered coins to verified recipient",
  });
  assert.equal(validCoinTx.ok, true);
  assert.equal(validCoinTx.poolRemainingAfter, 30000);

  // Reject COINS -> DIAMOND wallet
  const badMix1 = computeRecoveredTransferPlan({
    assetType: "COINS",
    destinationWalletType: "eligible_diamond_wallet",
    poolAvailableAmount: 50000,
    transferAmount: 1000,
    recipientUid: "recipient_ok",
    recipientUserDoc: recipient,
    reason: "Invalid mix",
  });
  assert.equal(badMix1.ok, false);

  // Reject DIAMONDS -> COIN wallet
  const badMix2 = computeRecoveredTransferPlan({
    assetType: "DIAMONDS",
    destinationWalletType: "user_wallet",
    poolAvailableAmount: 50000,
    transferAmount: 1000,
    recipientUid: "recipient_ok",
    recipientUserDoc: recipient,
    reason: "Invalid mix",
  });
  assert.equal(badMix2.ok, false);

  // Reject transfer to recipient under complete financial freeze
  const frozenRecipient = baseUser({ completeFinancialFreeze: true, financialFreezeMode: "complete_financial_freeze" });
  const blockedRecip = computeRecoveredTransferPlan({
    assetType: "DIAMONDS",
    destinationWalletType: "eligible_diamond_wallet",
    poolAvailableAmount: 50000,
    transferAmount: 5000,
    recipientUid: "recipient_frozen",
    recipientUserDoc: frozenRecipient,
    reason: "Blocked recipient",
  });
  assert.equal(blockedRecip.ok, false);
});

test("Scenarios 20-22: Non-revenue Owner Asset Generator, Non-accusatory Suspicious Alerts & Append-Only Audit Record", () => {
  // Owner generator strictly marks isCustomerRevenue = false
  const gen = computeOwnerAssetGenerationPlan({
    assetType: "COINS",
    destinationWalletType: "user_wallet",
    amount: 250000,
    currentBalance: 1000,
    reason: "Event prize pool issuance",
  });
  assert.equal(gen.ok, true);
  assert.equal(gen.isCustomerRevenue, false);
  assert.equal(gen.newBalance, 251000);

  // Suspicious transaction alerts always require human review
  const alerts = detectSuspiciousTransactions([
    { txId: "tx_big_1", transactionType: "admin_add", coinAmount: 800000, receiverUid: "u1", createdAtMillis: Date.now() },
    { txId: "tx_wd_1", transactionType: "host_withdrawal", diamondAmount: 350000, senderUid: "u2", createdAtMillis: Date.now() },
  ]);
  assert.equal(alerts.length, 2);
  for (const a of alerts) {
    assert.equal(a.humanReviewRequired, true);
    assert.equal(a.reviewStatus, "pending_review");
  }

  // Audit record contains all 13 mandatory fields
  const audit = buildOwnerFinancialAuditRecord({
    actionId: "aud_1",
    ownerUid: "ceo_uid",
    targetUid: "u1",
    targetAppId: "884422",
    actionType: "complete_financial_freeze",
    assetType: "ALL",
    amount: 100000,
    previousStatus: "none",
    newStatus: "complete_financial_freeze",
    reason: "Audit test",
    relatedTransactionId: "tx_1",
    idempotencyKey: "idem_1",
  });
  const requiredFields = [
    "actionId", "ownerUid", "targetUid", "targetAppId", "actionType", "assetType",
    "amount", "previousStatus", "newStatus", "reason", "relatedTransactionId", "idempotencyKey", "createdAt",
  ];
  for (const k of requiredFields) {
    assert.ok(k in audit, `Missing audit field ${k}`);
  }
});

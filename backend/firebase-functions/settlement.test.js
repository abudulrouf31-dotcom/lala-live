const { test } = require("node:test");
const assert = require("node:assert/strict");
const {
  calculateDiffRate,
  computeServerOverrideSettlement,
  wouldCreateCycle,
  isVerifiedCeoToken,
  isRoomStale,
  evaluateStreamingSessionXp,
  validateCosmeticOwnership,
  resolveAgencyTier,
  computeMonthlyAgencyCommission,
  computeDirectSendSplit,
  isTransactionEligibleForAgency,
  getUtcMonthKey,
  buildStatementId,
  buildPaymentIdempotencyId,
  validateAgencyCommissionConfig,
  matchesGlobalUserQuery,
  buildCoinSellerRoleAssignment,
  buildCoinSellerRoleRemoval,
  computeSellerInventoryAdjustment,
  computeSellerToCustomerCoinTransfer,
  computeGiftAndDiamondSettlement,
  resolveAuthoritativeGiftCatalogPrice,
  applyBadgeOrFrameMutation,
  computeHostDiamondWithdrawalDecision,
} = require("./settlement.logic");

test("Server settlement computes exact dynamic commission difference and prevents negative rates", () => {
  assert.equal(calculateDiffRate(20, 8), 12);
  assert.equal(calculateDiffRate(20, 4), 16);
  assert.equal(calculateDiffRate(20, 20), 0);
  assert.equal(calculateDiffRate(8, 12), 0);
});

test("Server settlement produces deterministic idempotency key and blocks suspended parents", () => {
  const activeParent = {
    agentUid: "agent_a",
    commissionRate: 20,
    status: "approved",
    enabled: true,
    agentPrivilegeActive: true,
    agentPrivilegeStatus: "active",
  };
  const child = { agentUid: "sub_c", commissionRate: 8 };
  const s1 = computeServerOverrideSettlement({
    sourceTxId: "gtx_7001",
    grossCoins: 100000,
    parentAgent: activeParent,
    childAgency: child,
  });
  assert.equal(s1.eligible, true);
  assert.equal(s1.diffRate, 12);
  assert.equal(s1.commissionCoins, 12000);
  assert.equal(s1.ledgerId, "gtx_7001_agent_a");

  // Suspended parent receives 0
  const suspended = { ...activeParent, agentPrivilegeStatus: "suspended" };
  const s2 = computeServerOverrideSettlement({
    sourceTxId: "gtx_7002",
    grossCoins: 100000,
    parentAgent: suspended,
    childAgency: child,
  });
  assert.equal(s2.eligible, false);
  assert.equal(s2.commissionCoins, 0);
});

test("Server hierarchy validator rejects self, direct, and multi-hop circular hierarchies", () => {
  const map = {
    A: { agentUid: "A", parentAgentUid: "" },
    B: { agentUid: "B", parentAgentUid: "A" },
    C: { agentUid: "C", parentAgentUid: "B" },
  };
  assert.equal(wouldCreateCycle("A", "A", map), true);
  assert.equal(wouldCreateCycle("A", "B", map), true);
  assert.equal(wouldCreateCycle("A", "C", map), true);
  assert.equal(wouldCreateCycle("D", "C", map), false);
});

test("Server CEO auth check enforces verified email strictly", () => {
  assert.equal(isVerifiedCeoToken({ email: "abudulrouf31@gmail.com", email_verified: true }), true);
  assert.equal(isVerifiedCeoToken({ email: "abudulrouf31@gmail.com", email_verified: false }), false);
  assert.equal(isVerifiedCeoToken({ email: "other@example.com", email_verified: true }), false);
});

test("Server stale live room detector flags abandoned rooms >45s and preserves fresh rooms", () => {
  const now = 1_700_000_100_000;
  assert.equal(isRoomStale({ status: "live", lastHeartbeatMillis: now - 15_000 }, now), false);
  assert.equal(isRoomStale({ status: "live", lastHeartbeatMillis: now - 46_000 }, now), true);
  assert.equal(isRoomStale({ status: "ended", lastHeartbeatMillis: now - 90_000 }, now), false);
});

test("Server Streaming Level 1-25 XP enforces anti-abuse rules and awards verified sessions", () => {
  const shortRes = evaluateStreamingSessionXp({
    currentStreamingXp: 0,
    alreadyProcessed: false,
    durationSeconds: 30,
    verifiedHeartbeats: 4,
    peakViewers: 10,
    giftPointsEarned: 500,
    backgroundOnly: false,
  });
  assert.equal(shortRes.accepted, false);
  assert.equal(shortRes.reason, "duration_below_minimum");

  const dupRes = evaluateStreamingSessionXp({
    currentStreamingXp: 150,
    alreadyProcessed: true,
    durationSeconds: 600,
    verifiedHeartbeats: 40,
    peakViewers: 20,
    giftPointsEarned: 1000,
    backgroundOnly: false,
  });
  assert.equal(dupRes.accepted, false);
  assert.equal(dupRes.reason, "duplicate_session");

  const validRes = evaluateStreamingSessionXp({
    currentStreamingXp: 0,
    alreadyProcessed: false,
    durationSeconds: 1800,
    verifiedHeartbeats: 120,
    peakViewers: 30,
    giftPointsEarned: 5000,
    backgroundOnly: false,
  });
  assert.equal(validRes.accepted, true);
  assert.ok(validRes.xpAwarded > 0);
  assert.ok(validRes.newLevel >= 2 && validRes.newLevel <= 25);
});

test("Server cosmetic ownership validator enforces ownership and expiration", () => {
  const now = 1_700_000_000_000;
  const inv = [
    { storeItemId: "frame_royal_gold", itemType: "frame", permanent: true, expiresAtMillis: 0 },
    { storeItemId: "entry_dragon", itemType: "entry_effect", permanent: false, expiresAtMillis: now - 1000 },
    { storeItemId: "entry_vip_car", itemType: "entry_effect", permanent: false, expiresAtMillis: now + 86_400_000 },
  ];
  assert.equal(validateCosmeticOwnership(inv, "frame_royal_gold", "frame", now).allowed, true);
  assert.equal(validateCosmeticOwnership(inv, "entry_dragon", "entry_effect", now).allowed, false);
  assert.equal(validateCosmeticOwnership(inv, "entry_vip_car", "entry_effect", now).allowed, true);
  assert.equal(validateCosmeticOwnership(inv, "frame_unowned", "frame", now).allowed, false);
});

test("Server Monthly Agency Commission tiers enforce exact thresholds 4%/8%/12%/16%/20%", () => {
  const c0 = computeMonthlyAgencyCommission({ eligibleCoins: 0 });
  assert.equal(c0.commissionRatePercent, 4);
  assert.equal(c0.grossCommission, 0);

  const cBelow2M = computeMonthlyAgencyCommission({ eligibleCoins: 1_999_999 });
  assert.equal(cBelow2M.commissionRatePercent, 4);
  assert.equal(cBelow2M.remainingToNextTier, 1);

  const c2M = computeMonthlyAgencyCommission({ eligibleCoins: 2_000_000 });
  assert.equal(c2M.commissionRatePercent, 8);
  assert.equal(c2M.grossCommission, 160_000);

  const c5M = computeMonthlyAgencyCommission({ eligibleCoins: 5_000_000 });
  assert.equal(c5M.commissionRatePercent, 12);
  assert.equal(c5M.grossCommission, 600_000);

  const c20M = computeMonthlyAgencyCommission({ eligibleCoins: 20_000_000 });
  assert.equal(c20M.commissionRatePercent, 16);
  assert.equal(c20M.grossCommission, 3_200_000);

  const c100M = computeMonthlyAgencyCommission({ eligibleCoins: 100_000_000 });
  assert.equal(c100M.commissionRatePercent, 20);
  assert.equal(c100M.grossCommission, 20_000_000);
  assert.equal(c100M.remainingToNextTier, 0);
});

test("Server Direct Send 70/30 receiving formula calculates exact withdrawal points & platform share", () => {
  assert.deepEqual(computeDirectSendSplit(10), {
    coinsSent: 10,
    receiverWithdrawalPoints: 7,
    platformShareCoins: 3,
    receiverPercent: 70,
    platformPercent: 30,
  });
  assert.equal(computeDirectSendSplit(100).receiverWithdrawalPoints, 70);
  assert.equal(computeDirectSendSplit(1_000).receiverWithdrawalPoints, 700);
  assert.equal(computeDirectSendSplit(10_000).receiverWithdrawalPoints, 7_000);
  assert.equal(computeDirectSendSplit(100_000).receiverWithdrawalPoints, 70_000);
});

test("Server host eligibility enforces verified binding, rejects reversed tx, and isolates agency transfers", () => {
  const transferTs = 1_750_000_000_000;
  const bindingOld = {
    hostUid: "host_1",
    agencyUid: "agency_A",
    verified: true,
    effectiveFromMillis: transferTs - 10_000_000,
    effectiveUntilMillis: transferTs,
  };
  const bindingNew = {
    hostUid: "host_1",
    agencyUid: "agency_B",
    verified: true,
    effectiveFromMillis: transferTs,
    effectiveUntilMillis: 0,
  };
  const txBefore = {
    txId: "tx_before",
    hostUid: "host_1",
    agencyUid: "agency_A",
    coinsAmount: 500_000,
    status: "completed",
    timestampMillis: transferTs - 1_000,
  };
  const txAfter = {
    txId: "tx_after",
    hostUid: "host_1",
    agencyUid: "agency_B",
    coinsAmount: 500_000,
    status: "completed",
    timestampMillis: transferTs + 1_000,
  };
  const txReversed = { ...txAfter, txId: "tx_rev", status: "reversed" };

  assert.equal(isTransactionEligibleForAgency(txBefore, bindingOld), true);
  assert.equal(isTransactionEligibleForAgency(txBefore, bindingNew), false);
  assert.equal(isTransactionEligibleForAgency(txAfter, bindingOld), false);
  assert.equal(isTransactionEligibleForAgency(txAfter, bindingNew), true);
  assert.equal(isTransactionEligibleForAgency(txReversed, bindingNew), false);
});

test("Server config validation, month key bounds, and payment idempotency IDs", () => {
  assert.equal(
    validateAgencyCommissionConfig({
      defaultRatePercent: 4,
      tiers: [
        { tierId: "t1", label: "Base", minCoins: 0, ratePercent: 4, enabled: true },
        { tierId: "t2", label: "Tier 2", minCoins: 2_000_000, ratePercent: 8, enabled: true },
      ],
    }).valid,
    true
  );
  assert.equal(
    validateAgencyCommissionConfig({
      defaultRatePercent: 120,
      tiers: [{ tierId: "t1", label: "Base", minCoins: 0, ratePercent: 4, enabled: true }],
    }).valid,
    false
  );
  const period = getUtcMonthKey(Date.UTC(2026, 4, 15));
  assert.equal(period.monthKey, "2026-05");
  assert.equal(buildStatementId(period.monthKey, "ag_1"), "stmt_2026-05_ag_1");
  assert.equal(buildPaymentIdempotencyId("stmt_2026-05_ag_1", "pay-01"), "cpay_stmt_2026-05_ag_1_pay-01");
  assert.equal(resolveAgencyTier(5_000_000).currentTier.ratePercent, 12);
});

test("Scenario 1 & 2: Global User ID search matches UID, Lala ID (with/without ID:), username, name, Agency ID, Coin Seller ID, and phone", () => {
  const sampleUser = {
    userId: "uid_host_9921",
    lalaId: "1111",
    username: "sara_star",
    displayName: "Sara Queen",
    phoneNumber: "+923001234567",
    coinSellerCode: "CS-2488",
    agencyId: "AG-7701",
    agencyName: "Royal Star Agency",
  };
  const ctx = { sellerCode: "CS-2488", agencyIdCode: "AG-7701", inviteCode: "INV-99", agencyName: "Royal Star Agency" };

  assert.equal(matchesGlobalUserQuery(sampleUser, "uid_host_9921", ctx).matchedBy, "uid");
  assert.equal(matchesGlobalUserQuery(sampleUser, "ID:1111", ctx).matchedBy, "lalaId");
  assert.equal(matchesGlobalUserQuery(sampleUser, "1111", ctx).matchedBy, "lalaId");
  assert.equal(matchesGlobalUserQuery(sampleUser, "@sara_star", ctx).matchedBy, "username");
  assert.equal(matchesGlobalUserQuery(sampleUser, "CS-2488", ctx).matchedBy, "coinSellerId");
  assert.equal(matchesGlobalUserQuery(sampleUser, "AG-7701", ctx).matchedBy, "agencyId");
  assert.equal(matchesGlobalUserQuery(sampleUser, "INV-99", ctx).matchedBy, "agencyId");
  assert.equal(matchesGlobalUserQuery(sampleUser, "923001234567", ctx).matchedBy, "phone");
  assert.equal(matchesGlobalUserQuery(sampleUser, "Sara Queen", ctx).matchedBy, "displayName");
  assert.equal(matchesGlobalUserQuery(sampleUser, "nonexistent_xyz_999", ctx).matched, false);
});

test("Scenario 3, 4, 5: Coin Seller assignment, removal, auto-synced badge, role preservation, and unlimited multiple Coin Sellers", () => {
  const u1 = { userId: "u_seller_1", lalaId: "2001", displayName: "Ali", role: "user", assignedBadges: [] };
  const u2 = { userId: "u_seller_2", lalaId: "2002", displayName: "Bilal", role: "agency_owner", assignedBadges: ["agency"] };

  const assigned1 = buildCoinSellerRoleAssignment({
    user: u1,
    sellerCode: "CS-2001",
    initialInventory: 500_000,
    dailyLimit: 2_000_000,
    maxPerTx: 500_000,
    commissionRate: 6,
    active: true,
  });
  assert.equal(assigned1.sellerDoc.active, true);
  assert.equal(assigned1.sellerDoc.stockBalance, 500_000);
  assert.equal(assigned1.userPatch.role, "coin_seller");
  assert.equal(assigned1.userPatch.coinSellerActive, true);
  assert.equal(assigned1.userPatch.coinSellerBadge, true);
  assert.ok(assigned1.userPatch.assignedBadges.includes("coin_seller"));

  // Second simultaneous Coin Seller preserves agency_owner primary role while granting coin_seller capability & badge
  const assigned2 = buildCoinSellerRoleAssignment({
    user: u2,
    sellerCode: "CS-2002",
    initialInventory: 1_000_000,
    active: true,
  });
  assert.equal(assigned2.userPatch.role, "agency_owner");
  assert.equal(assigned2.userPatch.coinSellerActive, true);
  assert.ok(assigned2.userPatch.assignedBadges.includes("agency"));
  assert.ok(assigned2.userPatch.assignedBadges.includes("coin_seller"));

  // Remove Coin Seller role cleanly removes badge and reverts coin_seller -> user
  const removed = buildCoinSellerRoleRemoval({
    user: { ...u1, ...assigned1.userPatch },
    existingSeller: assigned1.sellerDoc,
  });
  assert.equal(removed.sellerPatch.active, false);
  assert.equal(removed.userPatch.role, "user");
  assert.equal(removed.userPatch.coinSellerActive, false);
  assert.equal(removed.userPatch.coinSellerBadge, false);
  assert.equal(removed.userPatch.assignedBadges.includes("coin_seller"), false);
});

test("Scenario 6 & 7: CEO add/deduct Coin Seller inventory enforces audit reason and prevents negative stock", () => {
  const added = computeSellerInventoryAdjustment({
    currentStock: 100_000,
    amount: 250_000,
    direction: "add",
    reason: "Monthly wholesale allocation",
    idempotencyKey: "alloc_001",
  });
  assert.equal(added.ok, true);
  assert.equal(added.newStock, 350_000);
  assert.equal(added.ledgerId, "csinv_alloc_001");

  const deducted = computeSellerInventoryAdjustment({
    currentStock: 350_000,
    amount: 50_000,
    direction: "deduct",
    reason: "Reconciliation adjustment",
    idempotencyKey: "adj_002",
  });
  assert.equal(deducted.ok, true);
  assert.equal(deducted.newStock, 300_000);

  const overDeduct = computeSellerInventoryAdjustment({
    currentStock: 300_000,
    amount: 300_001,
    direction: "deduct",
    reason: "Invalid over-deduction",
    idempotencyKey: "adj_003",
  });
  assert.equal(overDeduct.ok, false);
  assert.equal(overDeduct.reason, "insufficient_seller_inventory");

  const defaultReason = computeSellerInventoryAdjustment({
    currentStock: 100_000,
    amount: 5_000_000_000,
    direction: "add",
    reason: "",
  });
  assert.equal(defaultReason.ok, true);
  assert.equal(defaultReason.newStock, 5_000_100_000);
  assert.equal(defaultReason.reason, "CEO unlimited stock credit");
});

test("Scenario 8 & 9: Coin Seller transfer supports unlimited amounts up to stock and blocks insufficient/inactive/self transfers", () => {
  const seller = {
    uid: "seller_1",
    active: true,
    stockBalance: 10_000_000_000,
    dailyLimit: 500_000,
    maxPerTx: 80_000,
    totalCoinsSold: 20_000,
    totalTransactions: 2,
  };
  const customer = { userId: "cust_1", coinsBalance: 5_000 };

  const okTx = computeSellerToCustomerCoinTransfer({
    seller,
    recipient: customer,
    amount: 40_000,
    alreadySoldToday: 10_000,
    idempotencyKey: "sale_101",
  });
  assert.equal(okTx.ok, true);
  assert.equal(okTx.sellerStockAfter, 9_999_960_000);
  assert.equal(okTx.recipientCoinsAfter, 45_000);
  assert.equal(okTx.newTotalCoinsSold, 60_000);
  assert.equal(okTx.txId, "cstx_sale_101");

  // Unlimited large transfer (exceeds legacy maxPerTx & dailyLimit) succeeds when stock is sufficient
  const hugeTx = computeSellerToCustomerCoinTransfer({
    seller,
    recipient: customer,
    amount: 5_000_000_000,
    alreadySoldToday: 999_999_999,
    idempotencyKey: "sale_unlimited",
  });
  assert.equal(hugeTx.ok, true);
  assert.equal(hugeTx.sellerStockAfter, 5_000_000_000);
  assert.equal(hugeTx.recipientCoinsAfter, 5_000_005_000);

  // Insufficient inventory
  assert.equal(
    computeSellerToCustomerCoinTransfer({ seller, recipient: customer, amount: 15_000_000_000 }).reason,
    "insufficient_seller_inventory"
  );
  // Inactive seller blocked
  assert.equal(
    computeSellerToCustomerCoinTransfer({ seller: { ...seller, active: false }, recipient: customer, amount: 10_000 }).reason,
    "seller_inactive"
  );
  // Self transfer blocked
  assert.equal(
    computeSellerToCustomerCoinTransfer({ seller, recipient: { userId: "seller_1", coinsBalance: 0 }, amount: 1_000 }).reason,
    "self_transfer_forbidden"
  );
});

test("Scenario 10 & 11: Badge & Frame assignment, multi-badge, replacement, and removal stay consistent", () => {
  let user = { userId: "u_9", assignedBadges: [], assignedFrames: [], equippedFrameId: "" };

  const b1 = applyBadgeOrFrameMutation({ user, targetKind: "badge", action: "assign", itemId: "bd" });
  assert.equal(b1.ok, true);
  assert.equal(b1.patch.bdBadge, true);
  user = { ...user, ...b1.patch };

  const b2 = applyBadgeOrFrameMutation({ user, targetKind: "badge", action: "assign", itemId: "agency" });
  assert.equal(b2.ok, true);
  assert.deepEqual(b2.next, ["bd", "agency"]);
  assert.equal(b2.patch.agencyBadge, true);
  user = { ...user, ...b2.patch };

  const b3 = applyBadgeOrFrameMutation({ user, targetKind: "badge", action: "remove", itemId: "bd" });
  assert.equal(b3.patch.bdBadge, false);
  assert.deepEqual(b3.next, ["agency"]);

  const f1 = applyBadgeOrFrameMutation({ user, targetKind: "frame", action: "assign", itemId: "frame_gold_crown" });
  assert.equal(f1.patch.equippedFrameId, "frame_gold_crown");
  user = { ...user, ...f1.patch };

  const f2 = applyBadgeOrFrameMutation({
    user,
    targetKind: "frame",
    action: "replace",
    itemId: "frame_gold_crown",
    replaceWithId: "frame_obsidian_vip",
  });
  assert.deepEqual(f2.next, ["frame_obsidian_vip"]);
  assert.equal(f2.patch.equippedFrameId, "frame_obsidian_vip");
});

test("Scenario 12, 13, 14, 15, 16: Gift send deducts sender coins, credits exact 70% host withdrawal diamonds, prevents duplicate retry credits, preserves agency commission, and handles host withdrawal approve/reject", () => {
  const gift1 = computeGiftAndDiamondSettlement({
    txId: "gtx_test_001",
    senderUid: "viewer_1",
    senderCoinsBalance: 50_000,
    receiverUid: "host_1",
    receiverWithdrawalDiamonds: 1_000,
    receiverRewardPoints: 1_000,
    coinsSpent: 10_000,
    receiverRewardPercent: 70,
    platformSharePercent: 30,
    agencyActive: true,
    agencyCommissionPercent: 12,
    parentAgencyRate: 20,
    childAgencyRate: 12,
    alreadyProcessed: false,
  });
  assert.equal(gift1.ok, true);
  assert.equal(gift1.senderCoinsAfter, 40_000);
  assert.equal(gift1.diamondsAwarded, 7_000);
  assert.equal(gift1.platformShareCoins, 3_000);
  assert.equal(gift1.agencyCommissionCoins, 840);
  assert.equal(gift1.parentOverrideCoins, 560);
  assert.equal(gift1.receiverWithdrawalDiamondsAfter, 8_000);
  assert.equal(gift1.receiverRewardPointsAfter, 8_000);

  // Verify all 5 Agency Commission tiers on 100,000-coin gift (Host Receiving = 70,000):
  // 4% = 2,800 | 8% = 5,600 | 12% = 8,400 | 16% = 11,200 | 20% = 14,000
  for (const [rate, expectedComm] of [
    [4, 2_800],
    [8, 5_600],
    [12, 8_400],
    [16, 11_200],
    [20, 14_000],
  ]) {
    const tierRes = computeGiftAndDiamondSettlement({
      txId: `gtx_tier_${rate}`,
      senderUid: "viewer_tier",
      senderCoinsBalance: 500_000,
      receiverUid: "host_tier",
      coinsSpent: 100_000,
      receiverRewardPercent: 70,
      platformSharePercent: 30,
      agencyActive: true,
      agencyCommissionPercent: rate,
    });
    assert.equal(tierRes.ok, true);
    assert.equal(tierRes.diamondsAwarded, 70_000);
    assert.equal(tierRes.agencyCommissionCoins, expectedComm);
  }

  // Duplicate retry prevented (Scenario 14)
  const retry = computeGiftAndDiamondSettlement({
    txId: "gtx_test_001",
    senderUid: "viewer_1",
    senderCoinsBalance: 40_000,
    receiverUid: "host_1",
    coinsSpent: 10_000,
    alreadyProcessed: true,
  });
  assert.equal(retry.ok, false);
  assert.equal(retry.duplicate, true);

  // Insufficient coins rejected cleanly
  const broke = computeGiftAndDiamondSettlement({
    txId: "gtx_test_002",
    senderUid: "viewer_1",
    senderCoinsBalance: 500,
    receiverUid: "host_1",
    coinsSpent: 10_000,
  });
  assert.equal(broke.ok, false);
  assert.equal(broke.reason, "insufficient_coins");

  // Host withdrawal request locks diamonds, CEO reject refunds atomically, CEO paid clears pending
  const submit = computeHostDiamondWithdrawalDecision({
    availableDiamonds: 8_000,
    pendingDiamonds: 0,
    requestAmount: 5_000,
    action: "submit",
    minWithdrawalDiamonds: 1_000,
  });
  assert.equal(submit.ok, true);
  assert.equal(submit.newAvailableDiamonds, 3_000);
  assert.equal(submit.newPendingDiamonds, 5_000);

  const reject = computeHostDiamondWithdrawalDecision({
    availableDiamonds: submit.newAvailableDiamonds,
    pendingDiamonds: submit.newPendingDiamonds,
    requestAmount: 5_000,
    currentStatus: "pending",
    action: "reject",
  });
  assert.equal(reject.ok, true);
  assert.equal(reject.newAvailableDiamonds, 8_000);
  assert.equal(reject.newPendingDiamonds, 0);

  const paid = computeHostDiamondWithdrawalDecision({
    availableDiamonds: submit.newAvailableDiamonds,
    pendingDiamonds: submit.newPendingDiamonds,
    requestAmount: 5_000,
    currentStatus: "approved",
    action: "paid",
  });
  assert.equal(paid.ok, true);
  assert.equal(paid.newAvailableDiamonds, 3_000);
  assert.equal(paid.newPendingDiamonds, 0);
});

test("Virtual Store: Prefixed Auto-IDs, Custom 25-Day Pricing, Server Price Validation, Admin Grant/Paid Assignment & Expiry", () => {
  const {
    generatePrefixedVirtualItemId,
    computeVirtualStorePurchase,
    computeAdminVirtualItemAssignment,
    isUserVirtualItemUsable,
  } = require("./settlement.logic");

  assert.equal(generatePrefixedVirtualItemId("profile_frame", 1), "FRAME-000001");
  assert.equal(generatePrefixedVirtualItemId("id_frame", 42), "IDFRAME-000042");
  assert.equal(generatePrefixedVirtualItemId("live_frame", 7), "LIVEFRAME-000007");
  assert.equal(generatePrefixedVirtualItemId("entry_animation", 3), "ENTRY-000003");
  assert.equal(generatePrefixedVirtualItemId("badge", 12), "BADGE-000012");
  assert.equal(generatePrefixedVirtualItemId("effect", 99), "EFFECT-000099");

  const frameItem = {
    itemId: "FRAME-000001",
    name: "Royal Dragon Gold",
    published: true,
    archived: false,
    durationOptions: [
      { optionId: "opt_7d", label: "7 Days", durationDays: 7, priceCoins: 1000, active: true },
      { optionId: "opt_custom_25d", label: "25 Days", durationDays: 25, priceCoins: 2800, active: true },
      { optionId: "opt_30d", label: "30 Days", durationDays: 30, priceCoins: 3000, active: false },
      { optionId: "opt_perm", label: "Permanent", durationDays: 0, priceCoins: 50000, active: true },
    ],
  };

  const now = 1_760_000_000_000;
  // Custom 25-day purchase deducts authoritative 2800 coins and sets exact 25-day expiry
  const buy25 = computeVirtualStorePurchase({
    item: frameItem,
    optionId: "opt_custom_25d",
    userCoinsBalance: 5000,
    nowMillis: now,
  });
  assert.equal(buy25.ok, true);
  assert.equal(buy25.priceCoins, 2800);
  assert.equal(buy25.coinsAfter, 2200);
  assert.equal(buy25.expiresAtMillis, now + 25 * 86_400_000);
  assert.equal(buy25.permanent, false);

  // Disabled option rejected
  const disabledBuy = computeVirtualStorePurchase({
    item: frameItem,
    optionId: "opt_30d",
    userCoinsBalance: 100_000,
    nowMillis: now,
  });
  assert.equal(disabledBuy.ok, false);
  assert.equal(disabledBuy.reason, "duration_disabled");

  // Insufficient coins rejected
  const brokeBuy = computeVirtualStorePurchase({
    item: frameItem,
    optionId: "opt_perm",
    userCoinsBalance: 10_000,
    nowMillis: now,
  });
  assert.equal(brokeBuy.ok, false);
  assert.equal(brokeBuy.reason, "insufficient_coins");

  // Admin Grant (0 coins) vs Paid Assignment
  const grant = computeAdminVirtualItemAssignment({
    userCoinsBalance: 500,
    durationDays: 15,
    isPaidAssignment: false,
    nowMillis: now,
  });
  assert.equal(grant.ok, true);
  assert.equal(grant.coinsPaid, 0);
  assert.equal(grant.coinsAfter, 500);
  assert.equal(grant.source, "admin_grant");

  const paidAsn = computeAdminVirtualItemAssignment({
    userCoinsBalance: 5000,
    durationDays: 0,
    isPaidAssignment: true,
    chargeCoins: 4000,
    nowMillis: now,
  });
  assert.equal(paidAsn.ok, true);
  assert.equal(paidAsn.coinsAfter, 1000);
  assert.equal(paidAsn.permanent, true);
  assert.equal(paidAsn.expiresAtMillis, 0);

  // Expiry & revoke usability enforcement
  assert.equal(isUserVirtualItemUsable({ active: true, revoked: false, permanent: false, expiresAtMillis: now + 1000 }, now), true);
  assert.equal(isUserVirtualItemUsable({ active: true, revoked: false, permanent: false, expiresAtMillis: now - 1 }, now), false);
  assert.equal(isUserVirtualItemUsable({ active: true, revoked: true, permanent: true, expiresAtMillis: 0 }, now), false);
});

test("10M-Scale Banner Eligibility, 20-Shard Analytics Hashing & Sliding-Window Rate Limiter", () => {
  const {
    evaluateBannerEligibility,
    selectBannerShardIndex,
    evaluateRateLimitWindow,
  } = require("./settlement.logic");

  const nowMs = Date.UTC(2026, 10, 28, 12, 0, 0);
  const globalBanner = {
    active: true,
    published: true,
    placement: "all",
    placements: ["explore_top", "party_banner"],
    targetAudience: "all",
    startDate: "2026-11-01",
    endDate: "2026-12-31",
  };
  assert.equal(evaluateBannerEligibility(globalBanner, "explore_top", "all", nowMs).eligible, true);
  assert.equal(evaluateBannerEligibility(globalBanner, "square_top", "all", nowMs).eligible, true);

  // Draft, paused, scheduled future, expired, and audience mismatch must be filtered out
  assert.equal(evaluateBannerEligibility({ ...globalBanner, published: false }, "explore_top", "all", nowMs).reason, "draft");
  assert.equal(evaluateBannerEligibility({ ...globalBanner, active: false }, "explore_top", "all", nowMs).reason, "inactive");
  assert.equal(evaluateBannerEligibility({ ...globalBanner, startDate: "2026-12-10" }, "explore_top", "all", nowMs).reason, "scheduled_future");
  assert.equal(evaluateBannerEligibility({ ...globalBanner, endDate: "2026-11-10" }, "explore_top", "all", nowMs).reason, "expired");
  assert.equal(evaluateBannerEligibility({ ...globalBanner, placement: "party_banner", placements: ["party_banner"] }, "square_top", "all", nowMs).reason, "placement_mismatch");
  assert.equal(evaluateBannerEligibility({ ...globalBanner, targetAudience: "hosts" }, "explore_top", "vip", nowMs).reason, "audience_mismatch");
  assert.equal(evaluateBannerEligibility({ ...globalBanner, targetAudience: "hosts" }, "explore_top", ["hosts", "vip"], nowMs).eligible, true);

  // 20-shard distribution
  const shards = new Set();
  for (let i = 0; i < 200; i += 1) {
    const idx = selectBannerShardIndex("banner_gala_01", `uid_${i}`, 20);
    assert.ok(idx >= 0 && idx < 20);
    shards.add(idx);
  }
  assert.ok(shards.size >= 15, `Expected broad shard spread, got ${shards.size}`);

  // Sliding-window rate limiter
  const r1 = evaluateRateLimitWindow({ timestamps: [1000, 2000], nowMs: 3000, windowMs: 10_000, maxRequests: 3 });
  assert.equal(r1.allowed, true);
  assert.equal(r1.remaining, 0);

  const r2 = evaluateRateLimitWindow({ timestamps: r1.prunedTimestamps, nowMs: 4000, windowMs: 10_000, maxRequests: 3 });
  assert.equal(r2.allowed, false);
  assert.equal(r2.remaining, 0);
  assert.ok(r2.retryAfterMs > 0);

  // After window expires, requests are permitted again
  const r3 = evaluateRateLimitWindow({ timestamps: r1.prunedTimestamps, nowMs: 15_000, windowMs: 10_000, maxRequests: 3 });
  assert.equal(r3.allowed, true);
  assert.equal(r3.remaining, 2);
});

test("Complete Coin Economy Upgrade: Unlimited Admin/CEO Coin Adjustments (Crores/Billions+), Insufficient Deduct Guard, Overflow Guard & Unified Economy Ledger Builder", () => {
  const {
    SAFE_MAX_LEDGER_BALANCE,
    computeAdminCoinAdjustment,
    buildEconomyLedgerEntry,
  } = require("./settlement.logic");

  // Unlimited CEO credit of 10 Billion coins succeeds with exact previous -> new tracking
  const bigAdd = computeAdminCoinAdjustment({
    currentCoinsBalance: 500_000,
    amountCoins: 10_000_000_000,
    direction: "add",
  });
  assert.equal(bigAdd.ok, true);
  assert.equal(bigAdd.previousBalance, 500_000);
  assert.equal(bigAdd.newBalance, 10_000_500_000);

  // Valid deduction succeeds
  const validDeduct = computeAdminCoinAdjustment({
    currentCoinsBalance: bigAdd.newBalance,
    amountCoins: 2_500_000_000,
    direction: "deduct",
  });
  assert.equal(validDeduct.ok, true);
  assert.equal(validDeduct.newBalance, 7_500_500_000);

  // Over-deduction rejected
  const overDeduct = computeAdminCoinAdjustment({
    currentCoinsBalance: 1000,
    amountCoins: 1001,
    direction: "deduct",
  });
  assert.equal(overDeduct.ok, false);
  assert.equal(overDeduct.reason, "insufficient_user_coins");

  // Overflow guard prevents exceeding Number.MAX_SAFE_INTEGER
  const overflow = computeAdminCoinAdjustment({
    currentCoinsBalance: SAFE_MAX_LEDGER_BALANCE - 5,
    amountCoins: 10,
    direction: "add",
  });
  assert.equal(overflow.ok, false);
  assert.equal(overflow.reason, "balance_overflow_guard");

  // Unified immutable coinEconomyLedger builder outputs normalized fields
  const entry = buildEconomyLedgerEntry({
    txId: "chg_admin_001",
    senderUid: "ceo_uid",
    senderName: "CEO",
    receiverUid: "user_1",
    receiverName: "VIP Supporter",
    transactionType: "admin_credit",
    coinAmount: 10_000_000_000,
    previousBalance: 500_000,
    newBalance: 10_000_500_000,
    currency: "coins",
    status: "COMPLETED",
    note: "Unlimited allocation",
    createdAtMillis: 1_760_000_000_000,
  });
  assert.equal(entry.id, "chg_admin_001");
  assert.equal(entry.txId, "chg_admin_001");
  assert.equal(entry.transactionType, "admin_credit");
  assert.equal(entry.coinAmount, 10_000_000_000);
  assert.equal(entry.previousBalance, 500_000);
  assert.equal(entry.newBalance, 10_000_500_000);
  assert.equal(entry.currency, "COINS");
  assert.equal(entry.status, "completed");
});

test("CEO Admin Website Cloud Functions Logic: Face Verification Decisions, Account Moderation Guard & 14-Toggle RBAC Sanitization", () => {
  const {
    CEO_EMAIL,
    STAFF_PERMISSION_KEYS,
    computeFaceVerificationCeoDecision,
    validateUserAccountModeration,
    sanitizeStaffPermissionMatrix,
  } = require("./settlement.logic");

  // Face Verification approval grants Blue Tick and verifies face
  const approve = computeFaceVerificationCeoDecision({ decision: "approve", currentStatus: "pending" });
  assert.equal(approve.ok, true);
  assert.equal(approve.userFaceStatus, "verified");
  assert.equal(approve.blueTickVerified, true);
  assert.equal(approve.permanentlyBlocked, false);

  // Reject + permanently block
  const rejectBlock = computeFaceVerificationCeoDecision({ decision: "reject_block", currentStatus: "pending" });
  assert.equal(rejectBlock.ok, true);
  assert.equal(rejectBlock.userFaceStatus, "blocked");
  assert.equal(rejectBlock.blueTickVerified, false);
  assert.equal(rejectBlock.permanentlyBlocked, true);

  // Suspend account during duplicate face review
  const suspend = computeFaceVerificationCeoDecision({ decision: "suspend_account", currentStatus: "pending" });
  assert.equal(suspend.ok, true);
  assert.equal(suspend.suspendAccount, true);
  assert.equal(suspend.permanentlyBlocked, true);

  // CEO account cannot be banned or suspended
  const protectCeo = validateUserAccountModeration({
    targetUid: "uid_ceo",
    actorUid: "uid_staff",
    targetEmail: CEO_EMAIL,
    newStatus: "banned",
  });
  assert.equal(protectCeo.ok, false);
  assert.equal(protectCeo.reason, "cannot_moderate_ceo_account");

  // Ban triggers token revocation
  const banUser = validateUserAccountModeration({
    targetUid: "uid_bad_actor",
    actorUid: "uid_ceo",
    targetEmail: "bad@example.com",
    newStatus: "banned",
    newRole: "user",
  });
  assert.equal(banUser.ok, true);
  assert.equal(banUser.shouldRevokeTokens, true);
  assert.equal(banUser.status, "banned");

  // 14-permission RBAC matrix strictly sanitizes booleans & rejects unknown keys
  const sanitized = sanitizeStaffPermissionMatrix({
    permCoinManagement: true,
    permFaceVerification: "true", // non-boolean strictly coerced to false
    permInjectedRoot: true,
  });
  assert.equal(Object.keys(sanitized).length, STAFF_PERMISSION_KEYS.length);
  assert.equal(sanitized.permCoinManagement, true);
  assert.equal(sanitized.permFaceVerification, false);
  assert.equal("permInjectedRoot" in sanitized, false);
});

test("Phase 4: Server-authoritative gift catalog pricing and 70/30 conservation", () => {
  const valid = resolveAuthoritativeGiftCatalogPrice({
    giftId: "gc_hot_rose",
    quantity: 3,
    catalogDoc: { name: "Red Rose", emoji: "🌹", category: "Hot", coinCost: 50, enabled: true },
  });
  assert.equal(valid.ok, true);
  assert.equal(valid.coinsSpent, 150);

  const disabled = resolveAuthoritativeGiftCatalogPrice({
    giftId: "gc_hot_rose",
    quantity: 1,
    catalogDoc: { name: "Red Rose", emoji: "🌹", category: "Hot", coinCost: 50, enabled: false },
  });
  assert.equal(disabled.ok, false);
  assert.equal(disabled.reason, "gift_disabled");

  const missing = resolveAuthoritativeGiftCatalogPrice({
    giftId: "gc_fake",
    quantity: 1,
    catalogDoc: null,
  });
  assert.equal(missing.ok, false);
  assert.equal(missing.reason, "gift_not_found");

  // 1-coin edge case conserves 100% (1 host diamond + 0 platform = 1)
  const oneCoin = computeGiftAndDiamondSettlement({
    txId: "gtx_one_coin",
    senderUid: "u1",
    senderCoinsBalance: 1,
    receiverUid: "u2",
    coinsSpent: 1,
    receiverRewardPercent: 70,
    platformSharePercent: 30,
  });
  assert.equal(oneCoin.ok, true);
  assert.equal(oneCoin.diamondsAwarded, 1);
  assert.equal(oneCoin.platformShareCoins, 0);
  assert.equal(oneCoin.senderCoinsAfter, 0);
});





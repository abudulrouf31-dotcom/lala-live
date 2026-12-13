const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { onCall, onRequest, HttpsError } = require("firebase-functions/v2/https");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const admin = require("firebase-admin");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const {
  DEFAULT_AGENCY_TIERS,
  computeServerOverrideSettlement,
  deterministicLedgerId,
  wouldCreateCycle,
  isVerifiedCeoToken,
  isRoomStale,
  evaluateStreamingSessionXp,
  validateCosmeticOwnership,
  computeMonthlyAgencyCommission,
  computeDirectSendSplit,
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
  generatePrefixedVirtualItemId,
  computeVirtualStorePurchase,
  computeAdminVirtualItemAssignment,
  evaluateBannerEligibility,
  selectBannerShardIndex,
  evaluateRateLimitWindow,
  computeAdminCoinAdjustment,
  buildEconomyLedgerEntry,
  computeFaceVerificationCeoDecision,
  validateUserAccountModeration,
  sanitizeStaffPermissionMatrix,
} = require("./settlement.logic");
const {
  buildMessagePushPayload,
  buildCallPushPayload,
  buildGiftPushPayload,
  buildHostLivePushPayload,
  buildFollowerPushPayload,
  buildSeatInvitePushPayload,
  buildVipPushPayload,
  buildAdminAnnouncementPushPayload,
  buildSystemPushPayload,
  buildFcmMulticastMessage,
  chunkTokens,
  extractInvalidTokens,
} = require("./notifications.logic");
const {
  VALID_WITHDRAWAL_STATUSES,
  validatePlatformPolicyConfig,
  computeTieredGemToCoinExchange,
  computeWithdrawalQuote,
  validateReferralEligibility,
} = require("./policy.logic");
const {
  COIN_CARD_PACKAGES,
  findCoinCardPackage,
  verifyStripeWebhookSignature,
  evaluateCardPaymentCredit,
} = require("./cardPayments.logic");

const {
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
} = require("./financialSecurity.logic");
const { createPkBattleFunctions } = require("./pkBattle");
const { createLiveStreamingFunctions } = require("./liveStreaming");

admin.initializeApp();

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-2a849b98-8594-46f8-90a2-c8b7eb783ab1";

const db = getFirestore(DATABASE_ID);

function requireCeo(request) {
  if (!request.auth || !isVerifiedCeoToken(request.auth.token)) {
    throw new HttpsError("permission-denied", "Verified CEO authorization required.");
  }
  return request.auth.uid;
}

function requireVerifiedOwner(request) {
  if (!request.auth || !isVerifiedOwnerToken(request.auth.token)) {
    throw new HttpsError(
      "permission-denied",
      "Verified LALA LIVE Owner authorization is strictly required for this financial security operation."
    );
  }
  return {
    uid: request.auth.uid,
    email: String(request.auth.token.email || ""),
    name: String(request.auth.token.name || "LALA LIVE Owner").slice(0, 60),
  };
}

function assertNotFinanciallyRestricted(userData, operationType, opts = {}) {
  const verdict = evaluateAccountFinancialRestriction(userData, operationType, opts);
  if (!verdict.allowed) {
    throw new HttpsError("failed-precondition", verdict.reason, {
      code: verdict.code,
      freezeMode: verdict.mode,
    });
  }
}

/**
 * Zero-trust server-side enforcement: blocks banned or suspended accounts from
 * executing any Cloud Function, even if called directly via raw API requests.
 */
async function requireActiveAccount(request) {
  if (!request.auth || !request.auth.uid) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  if (isVerifiedCeoToken(request.auth.token)) {
    return request.auth.uid;
  }
  const userSnap = await db.collection("users").doc(request.auth.uid).get();
  if (userSnap.exists) {
    const status = String(userSnap.get("accountStatus") || "active").trim().toLowerCase();
    if (status === "banned" || status === "suspended") {
      throw new HttpsError(
        "permission-denied",
        status === "banned"
          ? "This account has been permanently banned."
          : "This account is currently suspended."
      );
    }
  }
  return request.auth.uid;
}

/**
 * 1. SERVER-AUTHORITATIVE GIFT COMMISSION SETTLEMENT
 * Triggered automatically on verified `giftTransactions/{txId}` creation.
 * Computes parent-child override commission strictly on the server using Firestore rates
 * and deterministic idempotency keys (`${txId}_${agentUid}`), guaranteeing zero double-credits.
 */
exports.settleGiftCommissionOnCreate = onDocumentCreated(
  {
    document: "giftTransactions/{txId}",
    database: DATABASE_ID,
    region: "asia-southeast1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const txId = event.params.txId;
    const gift = snap.data();
    const grossCoins = Number(gift.coinsSpent) || 0;
    const childAgencyUid = String(gift.agencyUid || "").trim();
    if (!childAgencyUid || grossCoins <= 0) return;

    const childSnap = await db.collection("agents").doc(childAgencyUid).get();
    if (!childSnap.exists) return;
    const childAgency = { agentUid: childSnap.id, ...childSnap.data() };

    const parentUid = String(childAgency.parentAgentUid || "").trim();
    if (!parentUid || parentUid === childAgencyUid) return;

    const parentSnap = await db.collection("agents").doc(parentUid).get();
    if (!parentSnap.exists) return;
    const parentAgent = { agentUid: parentSnap.id, ...parentSnap.data() };

    const settlement = computeServerOverrideSettlement({
      sourceTxId: txId,
      grossCoins,
      parentAgent,
      childAgency,
    });
    if (!settlement.eligible) return;

    const ledgerRef = db.collection("agentCommissionLedger").doc(settlement.ledgerId);
    const walletRef = db.collection("agentWallets").doc(parentUid);
    const todayKey = new Date().toISOString().slice(0, 10);

    await db.runTransaction(async (tx) => {
      const existingLedger = await tx.get(ledgerRef);
      if (existingLedger.exists) {
        // Strict server-side idempotency: never pay the same tx twice
        return;
      }
      tx.set(ledgerRef, {
        sourceTxId: txId,
        agentUid: parentUid,
        parentAgencyUid: parentUid,
        childAgencyUid: childAgency.agentUid,
        childAgencyName: String(childAgency.agencyName || "").slice(0, 80),
        sourceHostUid: String(gift.receiverUid || ""),
        sourceHostName: String(gift.receiverName || "").slice(0, 60),
        grossCoins,
        parentCommissionRate: settlement.parentRate,
        childCommissionRate: settlement.childRate,
        diffCommissionRate: settlement.diffRate,
        commissionCoins: settlement.commissionCoins,
        commissionCategory: "sub_agency_override",
        createdAtMillis: Date.now(),
        createdAt: FieldValue.serverTimestamp(),
      });
      tx.set(
        walletRef,
        {
          agentUid: parentUid,
          agencyName: String(parentAgent.agencyName || "").slice(0, 80),
          totalEarnedCoins: FieldValue.increment(settlement.commissionCoins),
          availableCoins: FieldValue.increment(settlement.commissionCoins),
          pendingCoins: FieldValue.increment(0),
          withdrawnCoins: FieldValue.increment(0),
          todayEarnedCoins: FieldValue.increment(settlement.commissionCoins),
          todayDateKey: todayKey,
          hostCommissionTotal: FieldValue.increment(0),
          subAgencyCommissionTotal: FieldValue.increment(settlement.commissionCoins),
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    });
  }
);

/**
 * 2. SERVER-AUTHORITATIVE CEO AGENT WITHDRAWAL PROCESSING
 */
exports.processAgentWithdrawal = onCall({ region: "asia-southeast1" }, async (request) => {
  const ceoUid = requireCeo(request);
  const { withdrawalId, approveAndPay, note } = request.data || {};
  if (!withdrawalId) throw new HttpsError("invalid-argument", "withdrawalId required");

  const wdRef = db.collection("agentWithdrawals").doc(String(withdrawalId));
  await db.runTransaction(async (tx) => {
    const wdSnap = await tx.get(wdRef);
    if (!wdSnap.exists) throw new HttpsError("not-found", "Withdrawal not found");
    const wd = wdSnap.data();
    if (!["pending", "approved"].includes(wd.status)) {
      throw new HttpsError("failed-precondition", "Withdrawal already finalized");
    }
    const walletRef = db.collection("agentWallets").doc(wd.agentUid);
    const wSnap = await tx.get(walletRef);
    const amt = Number(wd.amountCoins) || 0;
    const pend = Number(wSnap.get("pendingCoins")) || 0;
    const avail = Number(wSnap.get("availableCoins")) || 0;
    const withdrawn = Number(wSnap.get("withdrawnCoins")) || 0;

    if (approveAndPay) {
      tx.update(walletRef, {
        pendingCoins: Math.max(0, pend - amt),
        withdrawnCoins: withdrawn + amt,
        updatedAt: FieldValue.serverTimestamp(),
      });
      tx.update(wdRef, {
        status: "paid",
        reviewedByUid: ceoUid,
        reviewNote: String(note || "").slice(0, 240),
        updatedAt: FieldValue.serverTimestamp(),
      });
    } else {
      tx.update(walletRef, {
        pendingCoins: Math.max(0, pend - amt),
        availableCoins: avail + amt,
        updatedAt: FieldValue.serverTimestamp(),
      });
      tx.update(wdRef, {
        status: "rejected",
        reviewedByUid: ceoUid,
        reviewNote: String(note || "").slice(0, 240),
        updatedAt: FieldValue.serverTimestamp(),
      });
    }
  });
  return { ok: true };
});

/**
 * 3. SERVER-AUTHORITATIVE CEO WALLET ADJUSTMENT WITH IDEMPOTENCY & AUDIT LOG
 */
exports.adjustAgentWallet = onCall({ region: "asia-southeast1" }, async (request) => {
  const ceoUid = requireCeo(request);
  const { agentUid, amountCoins, addCoins, reason, idempotencyKey } = request.data || {};
  const amt = Math.floor(Number(amountCoins) || 0);
  if (!agentUid || amt <= 0 || !reason || String(reason).trim().length < 4 || !idempotencyKey) {
    throw new HttpsError("invalid-argument", "agentUid, positive amountCoins, reason, and idempotencyKey are required");
  }

  const ledgerId = deterministicLedgerId(idempotencyKey, agentUid);
  const ledgerRef = db.collection("agentCommissionLedger").doc(ledgerId);
  const walletRef = db.collection("agentWallets").doc(String(agentUid));

  await db.runTransaction(async (tx) => {
    if ((await tx.get(ledgerRef)).exists) return;
    const wSnap = await tx.get(walletRef);
    const avail = Number(wSnap.get("availableCoins")) || 0;
    const total = Number(wSnap.get("totalEarnedCoins")) || 0;
    if (!addCoins && avail < amt) {
      throw new HttpsError("failed-precondition", "Insufficient available balance for deduction");
    }
    const newAvail = addCoins ? avail + amt : avail - amt;
    const newTotal = addCoins ? total + amt : total;

    tx.set(
      walletRef,
      {
        agentUid: String(agentUid),
        availableCoins: newAvail,
        totalEarnedCoins: newTotal,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    tx.set(ledgerRef, {
      sourceTxId: String(idempotencyKey),
      agentUid: String(agentUid),
      parentAgencyUid: String(agentUid),
      childAgencyUid: String(agentUid),
      childAgencyName: String(wSnap.get("agencyName") || "Agency"),
      sourceHostUid: "",
      sourceHostName: "CEO Server Adjustment",
      grossCoins: amt,
      parentCommissionRate: 0,
      childCommissionRate: 0,
      diffCommissionRate: 0,
      commissionCoins: addCoins ? amt : -amt,
      commissionCategory: "admin_adjustment",
      note: String(reason).trim().slice(0, 240),
      createdAtMillis: Date.now(),
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(db.collection("ceoAdminAuditLogs").doc(`caud_${ledgerId}`), {
      adminUid: ceoUid,
      adminName: "CEO Server",
      actionType: "server_wallet_adjustment",
      targetUid: String(agentUid),
      agencyId: String(agentUid),
      previousValue: String(avail),
      newValue: String(newAvail),
      reason: String(reason).trim().slice(0, 240),
      createdAtMillis: Date.now(),
      createdAt: FieldValue.serverTimestamp(),
    });
  });

  return { ok: true, ledgerId };
});

/**
 * 4. SERVER-AUTHORITATIVE AGENCY OWNERSHIP / HIERARCHY TRANSFER (ANTI-CYCLE)
 */
exports.transferAgencyHierarchy = onCall({ region: "asia-southeast1" }, async (request) => {
  const ceoUid = requireCeo(request);
  const { agencyUid, targetParentAgentUid, reason } = request.data || {};
  if (!agencyUid) throw new HttpsError("invalid-argument", "agencyUid required");

  const snap = await db.collection("agents").get();
  const agenciesByUid = {};
  snap.docs.forEach((d) => {
    agenciesByUid[d.id] = { agentUid: d.id, ...d.data() };
  });

  if (!agenciesByUid[agencyUid]) {
    throw new HttpsError("not-found", "Target agency does not exist");
  }
  if (wouldCreateCycle(agencyUid, targetParentAgentUid || "", agenciesByUid)) {
    throw new HttpsError("failed-precondition", "Circular agency hierarchy rejected");
  }

  const prevParent = agenciesByUid[agencyUid].parentAgentUid || "direct_ceo";
  const targetParent = targetParentAgentUid ? agenciesByUid[targetParentAgentUid] : null;
  await db.collection("agents").doc(agencyUid).update({
    parentAgentUid: targetParent ? targetParent.agentUid : "",
    parentAgencyName: targetParent ? targetParent.agencyName : "",
    updatedAt: FieldValue.serverTimestamp(),
  });
  await db.collection("ceoAdminAuditLogs").add({
    adminUid: ceoUid,
    adminName: "CEO Server",
    actionType: "server_agency_transfer",
    targetUid: agencyUid,
    agencyId: agencyUid,
    previousValue: prevParent,
    newValue: targetParent ? targetParent.agentUid : "direct_ceo",
    reason: String(reason || "CEO hierarchy transfer").slice(0, 240),
    createdAtMillis: Date.now(),
    createdAt: FieldValue.serverTimestamp(),
  });
  return { ok: true };
});

/**
 * 5. SCHEDULED STALE LIVE ROOM CLEANUP (Runs every 1 minute)
 * Marks abandoned/crashed live rooms as 'ended' if host heartbeat exceeds 45 seconds
 * and broadcasts a ROOM_ENDED message so connected viewers exit immediately.
 */
exports.cleanupStaleLiveRooms = onSchedule(
  { schedule: "every 1 minutes", region: "asia-southeast1" },
  async () => {
    const nowMillis = Date.now();
    const snap = await db
      .collection("liveRooms")
      .where("status", "==", "live")
      .limit(200)
      .get();

    let closedCount = 0;
    for (const doc of snap.docs) {
      const data = doc.data();
      if (!isRoomStale(data, nowMillis)) continue;
      await doc.ref.update({
        status: "ended",
        endedAtMillis: nowMillis,
        updatedAt: FieldValue.serverTimestamp(),
      });
      await doc.ref.collection("messages").doc("msg_room_ended").set({
        roomId: doc.id,
        senderUid: String(data.hostUid || "system"),
        senderName: String(data.hostName || "LALA LIVE"),
        type: "system",
        text: "This live room ended due to host disconnect.",
        stickerCode: "ROOM_ENDED",
        createdAt: FieldValue.serverTimestamp(),
      });
      closedCount += 1;
    }
    return { closedCount };
  }
);

/**
 * 6. SERVER-AUTHORITATIVE STREAMING LEVEL (1-25) XP SETTLEMENT
 * Verifies anti-abuse criteria (duration >= 60s, heartbeats, non-background, sessionId deduplication)
 * and updates users/{uid}, publicProfiles/{uid}, and immutable streamingSessions/{sessionId}.
 */
exports.awardVerifiedStreamingXp = onCall({ region: "asia-southeast1" }, async (request) => {
  const uid = await requireActiveAccount(request);
  const {
    sessionId,
    durationSeconds,
    verifiedHeartbeats,
    peakViewers,
    giftPointsEarned,
    backgroundOnly,
  } = request.data || {};
  const cleanSessionId = String(sessionId || "").trim().slice(0, 80);
  if (cleanSessionId.length < 4) {
    throw new HttpsError("invalid-argument", "Valid sessionId required");
  }

  const userRef = db.collection("users").doc(uid);
  const sessRef = userRef.collection("streamingSessions").doc(cleanSessionId);

  const outcome = await db.runTransaction(async (tx) => {
    const [userSnap, sessSnap] = await Promise.all([tx.get(userRef), tx.get(sessRef)]);
    const curXp = Number(userSnap.get("streamingXp")) || 0;
    const curMinutes = Number(userSnap.get("validStreamingMinutes")) || 0;
    const curSessions = Number(userSnap.get("monthlyValidSessions")) || 0;

    const evaluated = evaluateStreamingSessionXp({
      currentStreamingXp: curXp,
      alreadyProcessed: sessSnap.exists,
      durationSeconds,
      verifiedHeartbeats,
      peakViewers,
      giftPointsEarned,
      backgroundOnly: Boolean(backgroundOnly),
    });

    if (evaluated.accepted) {
      const addedMinutes = Math.max(1, Math.floor((Number(durationSeconds) || 0) / 60));
      tx.update(userRef, {
        streamingXp: evaluated.newTotalXp,
        streamingLevel: evaluated.newLevel,
        validStreamingMinutes: curMinutes + addedMinutes,
        monthlyValidSessions: curSessions + 1,
        updatedAt: FieldValue.serverTimestamp(),
      });
      tx.set(sessRef, {
        sessionId: cleanSessionId,
        durationSeconds: Math.floor(Number(durationSeconds) || 0),
        verifiedHeartbeats: Math.floor(Number(verifiedHeartbeats) || 0),
        xpAwarded: evaluated.xpAwarded,
        newLevel: evaluated.newLevel,
        createdAt: FieldValue.serverTimestamp(),
      });
    }
    return evaluated;
  });

  if (outcome.accepted) {
    await db.collection("publicProfiles").doc(uid).set(
      {
        streamingLevel: outcome.newLevel,
        streamingXp: outcome.newTotalXp,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
  }
  return outcome;
});

/**
 * 7. SERVER-AUTHORITATIVE COSMETIC EQUIP VERIFICATION (Profile Frames & Entry Effects)
 */
exports.verifyAndEquipCosmetic = onCall({ region: "asia-southeast1" }, async (request) => {
  const uid = await requireActiveAccount(request);
  const { itemType, cosmeticId } = request.data || {};
  if (itemType !== "frame" && itemType !== "entry_effect") {
    throw new HttpsError("invalid-argument", "itemType must be frame or entry_effect");
  }
  const invSnap = await db.collection("users").doc(uid).collection("inventory").limit(200).get();
  const invItems = invSnap.docs.map((d) => d.data());
  const check = validateCosmeticOwnership(invItems, cosmeticId || "", itemType, Date.now());
  if (!check.allowed) {
    throw new HttpsError("failed-precondition", `Cosmetic equip denied: ${check.reason}`);
  }
  const field = itemType === "frame" ? "equippedFrameId" : "equippedEntryEffectId";
  const value = cosmeticId ? String(cosmeticId).slice(0, 64) : FieldValue.delete();
  await db.collection("users").doc(uid).update({
    [field]: value,
    updatedAt: FieldValue.serverTimestamp(),
  });
  await db.collection("publicProfiles").doc(uid).set(
    {
      [field]: value,
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true }
  );
  return { ok: true, equipped: cosmeticId || null };
});

/**
 * Shared server-authoritative helper: idempotently credits a verified host's eligible coins
 * into `hostMonthlyPerformance`, `agencyMonthlyPerformance`, and `agencyCommissionStatements`.
 * Uses `commissionProcessedTx/{txId}` marker inside the transaction to guarantee zero double-counting.
 */
async function recordMonthlyEligibleHostEarning({
  txId,
  sourceType,
  agencyUid,
  agencyIdCode,
  agencyName,
  hostUid,
  hostName,
  coinsAmount,
  timestampMillis,
}) {
  const safeCoins = Math.floor(Number(coinsAmount) || 0);
  if (!txId || !agencyUid || !hostUid || safeCoins <= 0) return null;

  const period = getUtcMonthKey(timestampMillis || Date.now());
  const markerRef = db.collection("commissionProcessedTx").doc(String(txId));
  const configRef = db.collection("agencyCommissionConfigs").doc("current");
  const hostPerfRef = db
    .collection("hostMonthlyPerformance")
    .doc(`${period.monthKey}_${agencyUid}_${hostUid}`);
  const agencyPerfRef = db
    .collection("agencyMonthlyPerformance")
    .doc(`${period.monthKey}_${agencyUid}`);
  const statementId = buildStatementId(period.monthKey, agencyUid);
  const stmtRef = db.collection("agencyCommissionStatements").doc(statementId);

  return db.runTransaction(async (tx) => {
    const [markerSnap, configSnap, hostPerfSnap, agencyPerfSnap, stmtSnap] = await Promise.all([
      tx.get(markerRef),
      tx.get(configRef),
      tx.get(hostPerfRef),
      tx.get(agencyPerfRef),
      tx.get(stmtRef),
    ]);
    if (markerSnap.exists) {
      return { deduplicated: true };
    }
    const config = configSnap.exists
      ? configSnap.data()
      : { defaultRatePercent: 4, tiers: DEFAULT_AGENCY_TIERS, version: 1 };

    const prevHostCoins = Number(hostPerfSnap.get("eligibleCoins")) || 0;
    const prevHostGift = Number(hostPerfSnap.get("giftCoins")) || 0;
    const prevHostDirect = Number(hostPerfSnap.get("directSendCoins")) || 0;
    const prevHostTxCount = Number(hostPerfSnap.get("txCount")) || 0;

    const prevAgencyCoins = Number(agencyPerfSnap.get("eligibleHostCoins")) || 0;
    const prevAgencyGift = Number(agencyPerfSnap.get("eligibleGiftCoins")) || 0;
    const prevAgencyDirect = Number(agencyPerfSnap.get("eligibleDirectSendCoins")) || 0;
    const prevAgencyTxCount = Number(agencyPerfSnap.get("eligibleTxCount")) || 0;
    const prevAdjustments = Number(stmtSnap.get("adjustmentsTotal")) || 0;
    const prevPaid = Number(stmtSnap.get("paidAmount")) || 0;

    const newAgencyCoins = prevAgencyCoins + safeCoins;
    const calc = computeMonthlyAgencyCommission({
      eligibleCoins: newAgencyCoins,
      config,
      adjustmentsTotal: prevAdjustments,
      paidCommission: prevPaid,
    });

    tx.set(markerRef, {
      txId: String(txId),
      sourceType: String(sourceType || "gift"),
      agencyUid: String(agencyUid),
      hostUid: String(hostUid),
      monthKey: period.monthKey,
      coinsAmount: safeCoins,
      processedAtMillis: Date.now(),
      createdAt: FieldValue.serverTimestamp(),
    });

    tx.set(
      hostPerfRef,
      {
        id: hostPerfRef.id,
        monthKey: period.monthKey,
        year: period.year,
        month: period.month,
        agencyUid: String(agencyUid),
        agencyIdCode: String(agencyIdCode || ""),
        agencyName: String(agencyName || ""),
        hostUid: String(hostUid),
        hostName: String(hostName || ""),
        active: true,
        verifiedRelationship: true,
        eligibleCoins: prevHostCoins + safeCoins,
        giftCoins: prevHostGift + (sourceType === "direct_send" ? 0 : safeCoins),
        directSendCoins: prevHostDirect + (sourceType === "direct_send" ? safeCoins : 0),
        txCount: prevHostTxCount + 1,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    tx.set(
      agencyPerfRef,
      {
        id: agencyPerfRef.id,
        monthKey: period.monthKey,
        year: period.year,
        month: period.month,
        agencyUid: String(agencyUid),
        agencyIdCode: String(agencyIdCode || ""),
        agencyName: String(agencyName || ""),
        eligibleHostCoins: newAgencyCoins,
        eligibleGiftCoins: prevAgencyGift + (sourceType === "direct_send" ? 0 : safeCoins),
        eligibleDirectSendCoins: prevAgencyDirect + (sourceType === "direct_send" ? safeCoins : 0),
        eligibleTxCount: prevAgencyTxCount + 1,
        achievedTierId: calc.achievedTierId,
        achievedTierLabel: calc.achievedTierLabel,
        commissionRatePercent: calc.commissionRatePercent,
        nextTierLabel: calc.nextTierLabel,
        nextTierMinCoins: calc.nextTierMinCoins,
        remainingToNextTier: calc.remainingToNextTier,
        commissionableBase: calc.commissionableBase,
        estimatedCommission: calc.grossCommission,
        adjustedAmount: calc.adjustmentsTotal,
        netCommission: calc.netCommission,
        pendingCommission: calc.pendingCommission,
        paidCommission: calc.paidCommission,
        status: String(stmtSnap.get("status") || "open"),
        periodStartMillis: period.periodStartMillis,
        periodEndMillis: period.periodEndMillis,
        configVersion: Number(config.version) || 1,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    // Preserve historical closed/paid statements without silently mutating them
    const currentStmtStatus = String(stmtSnap.get("status") || "open");
    if (!["closed", "paid", "reversed"].includes(currentStmtStatus)) {
      tx.set(
        stmtRef,
        {
          id: statementId,
          statementRef:
            String(stmtSnap.get("statementRef") || "") ||
            `STMT-${period.monthKey}-${String(agencyIdCode || agencyUid).slice(0, 8).toUpperCase()}`,
          monthKey: period.monthKey,
          year: period.year,
          month: period.month,
          agencyUid: String(agencyUid),
          agencyIdCode: String(agencyIdCode || ""),
          agencyName: String(agencyName || ""),
          totalEligibleCoins: newAgencyCoins,
          achievedTierLabel: calc.achievedTierLabel,
          commissionRatePercent: calc.commissionRatePercent,
          commissionableBase: calc.commissionableBase,
          grossCommission: calc.grossCommission,
          adjustmentsTotal: calc.adjustmentsTotal,
          netCommission: calc.netCommission,
          pendingAmount: calc.pendingCommission,
          paidAmount: calc.paidCommission,
          status: currentStmtStatus,
          configVersionSnapshot: Number(config.version) || 1,
          updatedAt: FieldValue.serverTimestamp(),
          ...(stmtSnap.exists ? {} : { createdAt: FieldValue.serverTimestamp() }),
        },
        { merge: true }
      );
    }

    return { deduplicated: false, ...calc };
  });
}

/**
 * 8. SERVER-AUTHORITATIVE MONTHLY GIFT VOLUME TRACKING
 * Triggered on verified `giftTransactions/{txId}` creation to keep monthly host/agency
 * performance & commission statements continuously synced without double-counting.
 */
exports.trackMonthlyGiftAgencyVolume = onDocumentCreated(
  {
    document: "giftTransactions/{txId}",
    database: DATABASE_ID,
    region: "asia-southeast1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const gift = snap.data();
    const coins = Number(gift.coinsSpent) || 0;
    const agencyUid = String(gift.agencyUid || "").trim();
    const hostUid = String(gift.receiverUid || "").trim();
    if (!agencyUid || !hostUid || coins <= 0) return;

    const agencySnap = await db.collection("agents").doc(agencyUid).get();
    if (!agencySnap.exists) return;
    const agencyData = agencySnap.data() || {};

    await recordMonthlyEligibleHostEarning({
      txId: `gift_${event.params.txId}`,
      sourceType: "gift",
      agencyUid,
      agencyIdCode: agencyData.agencyIdCode || "",
      agencyName: agencyData.agencyName || "",
      hostUid,
      hostName: gift.receiverName || "",
      coinsAmount: coins,
      timestampMillis: Date.now(),
    });
  }
);

/**
 * 9. SERVER-AUTHORITATIVE DIRECT COIN SENDING (STRICT 70% RECEIVER / 30% PLATFORM FORMULA)
 */
exports.sendDirectCoins = onCall({ region: "asia-southeast1" }, async (request) => {
  const senderUid = await requireActiveAccount(request);
  const { receiverUid, coinsAmount, idempotencyKey } = request.data || {};
  const cleanReceiverUid = String(receiverUid || "").trim();
  const safeCoins = Math.floor(Number(coinsAmount) || 0);
  if (!cleanReceiverUid || cleanReceiverUid === senderUid || safeCoins <= 0) {
    throw new HttpsError("invalid-argument", "Valid receiverUid and positive coinsAmount required");
  }

  const split = computeDirectSendSplit(safeCoins, 70, 30);
  const txId = idempotencyKey
    ? `dct_${String(idempotencyKey).replace(/[^a-zA-Z0-9_-]/g, "").slice(0, 64)}`
    : `dct_${Date.now()}_${senderUid.slice(0, 6)}`;
  const transferRef = db.collection("directCoinTransfers").doc(txId);
  const senderRef = db.collection("users").doc(senderUid);
  const receiverRef = db.collection("users").doc(cleanReceiverUid);
  const hostRef = db.collection("hosts").doc(cleanReceiverUid);
  const period = getUtcMonthKey(Date.now());

  const result = await db.runTransaction(async (tx) => {
    const [existingTransfer, senderSnap, receiverSnap, hostSnap] = await Promise.all([
      tx.get(transferRef),
      tx.get(senderRef),
      tx.get(receiverRef),
      tx.get(hostRef),
    ]);
    if (existingTransfer.exists) {
      return existingTransfer.data();
    }
    if (!senderSnap.exists || !receiverSnap.exists) {
      throw new HttpsError("not-found", "Sender or receiver account not found");
    }
    assertNotFinanciallyRestricted(senderSnap.data(), "coin_transfer");
    assertNotFinanciallyRestricted(receiverSnap.data(), "coin_receive");
    const senderCoins = Number(senderSnap.get("coinsBalance")) || 0;
    if (senderCoins < safeCoins) {
      throw new HttpsError("failed-precondition", "Insufficient coin balance");
    }
    const hostData = hostSnap.exists ? hostSnap.data() : null;
    const boundAgencyUid =
      hostData && hostData.status === "active" && hostData.agencyUid
        ? String(hostData.agencyUid)
        : "";
    const boundAgencyName = hostData && hostData.agencyName ? String(hostData.agencyName) : "";
    const senderName = String(senderSnap.get("displayName") || "User").slice(0, 60);
    const receiverName = String(receiverSnap.get("displayName") || "User").slice(0, 60);
    const nowMs = Date.now();
    const newSenderCoins = senderCoins - safeCoins;

    tx.update(senderRef, {
      coinsBalance: newSenderCoins,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.update(receiverRef, {
      withdrawalDiamonds: FieldValue.increment(split.receiverWithdrawalPoints),
      rewardPointsBalance: FieldValue.increment(split.receiverWithdrawalPoints),
      totalEarnedDiamonds: FieldValue.increment(split.receiverWithdrawalPoints),
      lastDirectCoinTxId: txId,
      updatedAt: FieldValue.serverTimestamp(),
    });

    const record = {
      id: txId,
      senderUid,
      senderName,
      receiverUid: cleanReceiverUid,
      receiverName,
      coinsSent: split.coinsSent,
      receiverWithdrawalPoints: split.receiverWithdrawalPoints,
      platformShareCoins: split.platformShareCoins,
      receiverPercent: split.receiverPercent,
      platformPercent: split.platformPercent,
      agencyUid: boundAgencyUid,
      agencyName: boundAgencyName,
      monthKey: period.monthKey,
      status: "completed",
      createdAtMillis: nowMs,
      createdAt: FieldValue.serverTimestamp(),
    };
    tx.set(transferRef, record);
    tx.set(
      db.collection("coinEconomyLedger").doc(txId),
      buildEconomyLedgerEntry({
        txId,
        senderUid,
        senderName,
        receiverUid: cleanReceiverUid,
        receiverName,
        transactionType: "user_transfer",
        coinAmount: split.coinsSent,
        diamondAmount: split.receiverWithdrawalPoints,
        platformShareCoins: split.platformShareCoins,
        previousBalance: senderCoins,
        newBalance: newSenderCoins,
        currency: "MIXED",
        status: "completed",
        note: `Direct Coin Transfer (${split.receiverPercent}/${split.platformPercent})`,
        createdAtMillis: nowMs,
        serverTimestampValue: FieldValue.serverTimestamp(),
      })
    );
    return record;
  });

  if (result && result.agencyUid) {
    await recordMonthlyEligibleHostEarning({
      txId: result.id,
      sourceType: "direct_send",
      agencyUid: result.agencyUid,
      agencyIdCode: "",
      agencyName: result.agencyName || "",
      hostUid: cleanReceiverUid,
      hostName: result.receiverName || "",
      coinsAmount: split.coinsSent,
      timestampMillis: result.createdAtMillis || Date.now(),
    });
  }
  return { ok: true, transfer: result };
});

/**
 * 10. SERVER-AUTHORITATIVE CEO COMMISSION SETTINGS SAVE (AUDITED, NON-DESTRUCTIVE TO HISTORY)
 */
exports.saveAgencyCommissionConfig = onCall({ region: "asia-southeast1" }, async (request) => {
  const ceoUid = requireCeo(request);
  const { config, reason } = request.data || {};
  const check = validateAgencyCommissionConfig(config);
  if (!check.valid) {
    throw new HttpsError("invalid-argument", `Invalid commission config: ${check.reason}`);
  }

  const configRef = db.collection("agencyCommissionConfigs").doc("current");
  const auditRef = db.collection("commissionAuditLogs").doc(`caud_cfg_${Date.now()}`);

  const saved = await db.runTransaction(async (tx) => {
    const prevSnap = await tx.get(configRef);
    const prevVersion = prevSnap.exists ? Number(prevSnap.get("version")) || 1 : 0;
    const nextConfig = {
      id: "current",
      defaultRatePercent: Number(config.defaultRatePercent),
      tiers: config.tiers
        .map((t, idx) => ({
          tierId: String(t.tierId || `tier_${idx + 1}`).slice(0, 40),
          label: String(t.label).trim().slice(0, 60),
          minCoins: Math.max(0, Math.floor(Number(t.minCoins) || 0)),
          ratePercent: Math.max(0, Math.min(100, Math.floor(Number(t.ratePercent) || 0))),
          enabled: t.enabled !== false,
        }))
        .sort((a, b) => a.minCoins - b.minCoins),
      timezoneId: String(config.timezoneId || "UTC").slice(0, 48),
      version: prevVersion + 1,
      effectiveFromMillis: Number(config.effectiveFromMillis) || Date.now(),
      directSendReceiverPercent: 70,
      directSendPlatformPercent: 30,
      teamRoleRates: config.teamRoleRates && typeof config.teamRoleRates === "object" ? config.teamRoleRates : {},
      updatedByUid: ceoUid,
      updatedByName: String(request.auth.token.name || "CEO"),
      updatedAt: FieldValue.serverTimestamp(),
    };
    tx.set(configRef, nextConfig, { merge: false });
    tx.set(auditRef, {
      id: auditRef.id,
      adminUid: ceoUid,
      adminName: String(request.auth.token.name || "CEO"),
      actionType: "CONFIG_UPDATED",
      targetId: "agencyCommissionConfigs/current",
      agencyUid: "",
      previousValue: prevSnap.exists ? `v${prevVersion}` : "default",
      newValue: `v${nextConfig.version} (${nextConfig.tiers.length} tiers, default ${nextConfig.defaultRatePercent}%)`,
      reason: String(reason || "CEO updated agency commission tiers").slice(0, 240),
      createdAtMillis: Date.now(),
      createdAt: FieldValue.serverTimestamp(),
    });
    return nextConfig;
  });

  return { ok: true, config: saved };
});

/**
 * 11. SERVER-AUTHORITATIVE CEO STATEMENT APPROVAL & IDEMPOTENT PAYOUT
 */
exports.approveOrPayAgencyCommission = onCall({ region: "asia-southeast1" }, async (request) => {
  const ceoUid = requireCeo(request);
  const { statementId, action, paymentRef, idempotencyKey, note } = request.data || {};
  if (!statementId || !["approve", "pay"].includes(action)) {
    throw new HttpsError("invalid-argument", "statementId and valid action (approve|pay) required");
  }

  const stmtRef = db.collection("agencyCommissionStatements").doc(String(statementId));
  const auditRef = db.collection("commissionAuditLogs").doc(`caud_${action}_${Date.now()}`);

  const outcome = await db.runTransaction(async (tx) => {
    const stmtSnap = await tx.get(stmtRef);
    if (!stmtSnap.exists) {
      throw new HttpsError("not-found", "Commission statement not found");
    }
    const stmt = stmtSnap.data();

    if (action === "approve") {
      if (stmt.status === "paid" || stmt.status === "reversed") {
        throw new HttpsError("failed-precondition", "Cannot approve a finalized/paid statement");
      }
      tx.update(stmtRef, {
        status: "approved",
        approvedByUid: ceoUid,
        approvedByName: String(request.auth.token.name || "CEO"),
        updatedAt: FieldValue.serverTimestamp(),
      });
      tx.set(auditRef, {
        id: auditRef.id,
        adminUid: ceoUid,
        adminName: String(request.auth.token.name || "CEO"),
        actionType: "STATEMENT_APPROVED",
        targetId: String(statementId),
        agencyUid: String(stmt.agencyUid || ""),
        previousValue: String(stmt.status || "open"),
        newValue: "approved",
        reason: String(note || "CEO approved statement").slice(0, 240),
        createdAtMillis: Date.now(),
        createdAt: FieldValue.serverTimestamp(),
      });
      return { status: "approved" };
    }

    // action === "pay" -> strict duplicate payment prevention
    if (stmt.status === "paid") {
      throw new HttpsError("already-exists", "Commission statement has already been paid");
    }
    const pending = Math.max(0, Number(stmt.pendingAmount) || 0);
    if (pending <= 0) {
      throw new HttpsError("failed-precondition", "No pending commission amount to pay");
    }
    const payId = buildPaymentIdempotencyId(statementId, idempotencyKey || paymentRef || "final");
    const payRef = db.collection("commissionPayments").doc(payId);
    const existingPay = await tx.get(payRef);
    if (existingPay.exists) {
      throw new HttpsError("already-exists", "Duplicate payment attempt rejected");
    }

    const nowMs = Date.now();
    const cleanRef = String(paymentRef || `PAY-${stmt.monthKey}-${nowMs}`).slice(0, 80);
    tx.set(payRef, {
      id: payId,
      statementId: String(statementId),
      agencyUid: String(stmt.agencyUid || ""),
      agencyName: String(stmt.agencyName || ""),
      monthKey: String(stmt.monthKey || ""),
      amount: pending,
      paidByUid: ceoUid,
      paidByName: String(request.auth.token.name || "CEO"),
      paymentRef: cleanRef,
      status: "paid",
      idempotencyKey: String(idempotencyKey || "final"),
      createdAtMillis: nowMs,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.update(stmtRef, {
      status: "paid",
      paidAmount: (Number(stmt.paidAmount) || 0) + pending,
      pendingAmount: 0,
      paymentRefId: cleanRef,
      paidAtMillis: nowMs,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.set(auditRef, {
      id: auditRef.id,
      adminUid: ceoUid,
      adminName: String(request.auth.token.name || "CEO"),
      actionType: "STATEMENT_PAID",
      targetId: String(statementId),
      agencyUid: String(stmt.agencyUid || ""),
      previousValue: `pending=${pending}`,
      newValue: `paid=${pending} ref=${cleanRef}`,
      reason: String(note || "CEO marked statement paid").slice(0, 240),
      createdAtMillis: nowMs,
      createdAt: FieldValue.serverTimestamp(),
    });
    return { status: "paid", paymentId: payId, amount: pending, paymentRef: cleanRef };
  });

  return { ok: true, ...outcome };
});

/**
 * 12. SERVER-AUTHORITATIVE CEO COMMISSION ADJUSTMENT OR AUDITED REVERSAL
 */
exports.adjustOrReverseAgencyCommission = onCall({ region: "asia-southeast1" }, async (request) => {
  const ceoUid = requireCeo(request);
  const { statementId, deltaAmount, adjustmentType, reason } = request.data || {};
  const cleanReason = String(reason || "").trim();
  if (!statementId || cleanReason.length < 4 || !["adjustment", "reversal"].includes(adjustmentType)) {
    throw new HttpsError("invalid-argument", "statementId, adjustmentType (adjustment|reversal), and reason (>=4 chars) required");
  }

  const stmtRef = db.collection("agencyCommissionStatements").doc(String(statementId));
  const nowMs = Date.now();
  const adjRef = db.collection("commissionAdjustments").doc(`cadj_${statementId}_${nowMs}`);
  const auditRef = db.collection("commissionAuditLogs").doc(`caud_${adjustmentType}_${nowMs}`);

  const outcome = await db.runTransaction(async (tx) => {
    const stmtSnap = await tx.get(stmtRef);
    if (!stmtSnap.exists) throw new HttpsError("not-found", "Statement not found");
    const stmt = stmtSnap.data();

    const gross = Number(stmt.grossCommission) || 0;
    const prevAdj = Number(stmt.adjustmentsTotal) || 0;
    const prevNet = Number(stmt.netCommission) || 0;
    const prevPaid = Number(stmt.paidAmount) || 0;

    const effectiveDelta =
      adjustmentType === "reversal" ? -prevNet : Math.trunc(Number(deltaAmount) || 0);
    if (adjustmentType === "adjustment" && effectiveDelta === 0) {
      throw new HttpsError("invalid-argument", "Non-zero deltaAmount required for adjustment");
    }

    const newAdjTotal = prevAdj + effectiveDelta;
    const newNet = Math.max(0, gross + newAdjTotal);
    const newPending = Math.max(0, newNet - prevPaid);
    const newStatus = adjustmentType === "reversal" ? "reversed" : String(stmt.status || "open");

    tx.set(adjRef, {
      id: adjRef.id,
      statementId: String(statementId),
      agencyUid: String(stmt.agencyUid || ""),
      agencyName: String(stmt.agencyName || ""),
      monthKey: String(stmt.monthKey || ""),
      adminUid: ceoUid,
      adminName: String(request.auth.token.name || "CEO"),
      originalAmount: prevNet,
      adjustedAmount: newNet,
      deltaAmount: effectiveDelta,
      adjustmentType,
      reason: cleanReason.slice(0, 240),
      transactionRef: `ADJ-${nowMs}`,
      approvalStatus: "approved",
      createdAtMillis: nowMs,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.update(stmtRef, {
      adjustmentsTotal: newAdjTotal,
      netCommission: newNet,
      pendingAmount: newPending,
      status: newStatus,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.set(auditRef, {
      id: auditRef.id,
      adminUid: ceoUid,
      adminName: String(request.auth.token.name || "CEO"),
      actionType: adjustmentType === "reversal" ? "COMMISSION_REVERSED" : "COMMISSION_ADJUSTED",
      targetId: String(statementId),
      agencyUid: String(stmt.agencyUid || ""),
      previousValue: `net=${prevNet}`,
      newValue: `net=${newNet} delta=${effectiveDelta}`,
      reason: cleanReason.slice(0, 240),
      createdAtMillis: nowMs,
      createdAt: FieldValue.serverTimestamp(),
    });
    return { newNet, newPending, newStatus, adjustmentId: adjRef.id };
  });

  return { ok: true, ...outcome };
});

/**
 * 13. SCHEDULED MONTHLY COMMISSION CLOSING & ROLLOVER (1st of every month, 00:05 UTC)
 * Closes the previous calendar month's open statements with immutable snapshots while
 * preserving all historical records and leaving the new calendar month fresh at 0 coins (4%).
 */
exports.closeMonthlyAgencyCommissions = onSchedule(
  { schedule: "5 0 1 * *", timeZone: "UTC", region: "asia-southeast1" },
  async () => {
    const now = new Date();
    const prevMonthDate = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth() - 1, 15));
    const prevPeriod = getUtcMonthKey(prevMonthDate.getTime());

    const openSnap = await db
      .collection("agencyCommissionStatements")
      .where("monthKey", "==", prevPeriod.monthKey)
      .where("status", "==", "open")
      .limit(500)
      .get();

    const closedAtMillis = Date.now();
    let closedCount = 0;
    for (const doc of openSnap.docs) {
      await doc.ref.update({
        status: "pending",
        closedAtMillis,
        updatedAt: FieldValue.serverTimestamp(),
      });
      closedCount += 1;
    }

    await db.collection("commissionAuditLogs").doc(`caud_close_${prevPeriod.monthKey}`).set(
      {
        id: `caud_close_${prevPeriod.monthKey}`,
        adminUid: "system_scheduler",
        adminName: "Monthly Commission Closer",
        actionType: "MONTH_CLOSED",
        targetId: prevPeriod.monthKey,
        agencyUid: "",
        previousValue: "open",
        newValue: `closed=${closedCount}`,
        reason: `Automatic calendar-month closing for ${prevPeriod.monthKey}`,
        createdAtMillis: closedAtMillis,
        createdAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    return { closedMonthKey: prevPeriod.monthKey, closedCount };
  }
);

async function requireCeoOrPermission(request, permField) {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  if (isVerifiedCeoToken(request.auth.token)) {
    return { uid: request.auth.uid, isCeo: true, actorName: String(request.auth.token.name || "CEO") };
  }
  if (!permField) {
    throw new HttpsError("permission-denied", "Verified CEO authorization required.");
  }
  await requireActiveAccount(request);
  const staffSnap = await db.collection("staffRoles").doc(request.auth.uid).get();
  if (!staffSnap.exists || staffSnap.data().active !== true || staffSnap.data()[permField] !== true) {
    throw new HttpsError("permission-denied", `Missing required permission: ${permField}`);
  }
  return {
    uid: request.auth.uid,
    isCeo: false,
    actorName: String(staffSnap.data().userName || request.auth.token.name || "Admin"),
  };
}

/**
 * 14. GLOBAL USER ID SEARCH (CEO & Authorized Staff)
 * Searches users by UID, Lala ID, username, display name, Agency ID, Coin Seller ID, or authorized phone.
 */
exports.searchUsersGlobal = onCall({ region: "asia-southeast1" }, async (request) => {
  await requireCeoOrPermission(request, "permUserManagement");
  const query = String((request.data && request.data.query) || "").trim();
  const limit = Math.max(1, Math.min(50, Number((request.data && request.data.limit) || 25)));
  if (!query) {
    return { ok: true, results: [] };
  }

  const [usersSnap, sellersSnap, agenciesSnap] = await Promise.all([
    db.collection("users").limit(600).get(),
    db.collection("coinSellers").limit(300).get(),
    db.collection("agents").limit(400).get(),
  ]);

  const sellerByUid = {};
  sellersSnap.forEach((d) => {
    sellerByUid[d.id] = { uid: d.id, ...d.data() };
  });
  const agencyByUid = {};
  agenciesSnap.forEach((d) => {
    agencyByUid[d.id] = { agentUid: d.id, ...d.data() };
  });

  const matched = [];
  usersSnap.forEach((doc) => {
    const u = { userId: doc.id, ...doc.data() };
    const seller = sellerByUid[doc.id] || null;
    const agency = agencyByUid[doc.id] || agencyByUid[u.agencyId] || null;
    const res = matchesGlobalUserQuery(u, query, {
      sellerCode: seller ? seller.sellerCode : u.coinSellerCode,
      agencyIdCode: agency ? agency.agencyIdCode : u.agencyId,
      inviteCode: agency ? agency.inviteCode : "",
      agencyName: agency ? agency.agencyName : u.agencyName,
    });
    if (res.matched) {
      matched.push({
        score: res.score,
        matchedBy: res.matchedBy,
        user: {
          userId: doc.id,
          lalaId: String(u.lalaId || ""),
          username: String(u.username || ""),
          displayName: String(u.displayName || ""),
          avatarUri: String(u.avatarUri || ""),
          role: String(u.role || "user"),
          status: String(u.status || "active"),
          coinsBalance: Number(u.coinsBalance || 0),
          withdrawalDiamonds: Number(u.withdrawalDiamonds ?? u.rewardPointsBalance ?? 0),
          pendingWithdrawalDiamonds: Number(u.pendingWithdrawalDiamonds || 0),
          totalEarnedDiamonds: Number(u.totalEarnedDiamonds || 0),
          coinSellerActive: Boolean(seller ? seller.active : u.coinSellerActive),
          coinSellerCode: String(seller ? seller.sellerCode : u.coinSellerCode || ""),
          coinSellerStock: Number(seller ? seller.stockBalance : 0),
          coinSellerSold: Number(seller ? seller.totalCoinsSold : 0),
          coinSellerBadge: Boolean(u.coinSellerBadge),
          bdBadge: Boolean(u.bdBadge),
          agencyBadge: Boolean(u.agencyBadge),
          agencyId: String(u.agencyId || (agency ? agency.agentUid : "")),
          agencyName: String(u.agencyName || (agency ? agency.agencyName : "")),
          assignedBadges: Array.isArray(u.assignedBadges) ? u.assignedBadges : [],
          assignedFrames: Array.isArray(u.assignedFrames) ? u.assignedFrames : [],
          equippedFrameId: String(u.equippedFrameId || ""),
        },
      });
    }
  });

  matched.sort((a, b) => b.score - a.score);
  return { ok: true, results: matched.slice(0, limit) };
});

/**
 * Shared immutable audit payload builder for `admin_audit_logs` collection.
 * Mirrors the exact schema validated in firestore.rules and Android AdminAuditLog.
 */
function buildAdminAuditPayload({
  adminUid,
  adminName,
  adminRole,
  actionType,
  affectedUserId = "",
  targetResourceId = "",
  financialOperation = false,
  previousValue = "",
  newValue = "",
  previousNumericValue = null,
  newNumericValue = null,
  deltaAmount = null,
  currency = "",
  receiptRef = "",
  summary = "",
}) {
  const payload = {
    adminUid: String(adminUid || "system").slice(0, 128),
    adminName: String(adminName || "Admin").slice(0, 60),
    adminRole: String(adminRole || "admin").slice(0, 32),
    actionType: String(actionType || "admin_action").slice(0, 64),
    affectedUserId: String(affectedUserId || "").slice(0, 128),
    financialOperation: Boolean(financialOperation),
    previousValue: String(previousValue || (financialOperation ? "n/a" : "")).slice(0, 400),
    newValue: String(newValue || (financialOperation ? "n/a" : "")).slice(0, 400),
    summary: String(summary || actionType || "Administrative action").slice(0, 400),
    timestamp: FieldValue.serverTimestamp(),
    createdAtMillis: Date.now(),
  };
  if (targetResourceId) payload.targetResourceId = String(targetResourceId).slice(0, 128);
  if (currency) payload.currency = String(currency).slice(0, 24);
  if (receiptRef) payload.receiptRef = String(receiptRef).slice(0, 64);
  if (Number.isInteger(previousNumericValue)) payload.previousNumericValue = previousNumericValue;
  if (Number.isInteger(newNumericValue)) payload.newNumericValue = newNumericValue;
  if (Number.isInteger(deltaAmount)) payload.deltaAmount = deltaAmount;
  return payload;
}

/**
 * 15. ASSIGN / UPDATE COIN SELLER ROLE (Atomic + Auto-Sync Badge)
 */
exports.assignCoinSellerRole = onCall({ region: "asia-southeast1" }, async (request) => {
  const actor = await requireCeoOrPermission(request, "permCoinSellerManagement");
  const {
    targetUid,
    sellerCode,
    initialInventory,
    dailyLimit,
    maxPerTx,
    commissionRate,
    active = true,
    badgeOverride = null,
    reason = "CEO Coin Seller update",
  } = request.data || {};
  if (!targetUid) throw new HttpsError("invalid-argument", "targetUid is required");

  const userRef = db.collection("users").doc(String(targetUid));
  const pubRef = db.collection("publicProfiles").doc(String(targetUid));
  const sellerRef = db.collection("coinSellers").doc(String(targetUid));
  const badgeRef = db.collection("userBadgeAssignments").doc(String(targetUid));
  const auditTs = Date.now();
  const auditRef = db.collection("auditLogs").doc(`cs_role_${targetUid}_${auditTs}`);
  const immutableAuditRef = db.collection("admin_audit_logs").doc(`aal_cs_role_${targetUid}_${auditTs}`);

  const outcome = await db.runTransaction(async (tx) => {
    const [userSnap, sellerSnap] = await Promise.all([tx.get(userRef), tx.get(sellerRef)]);
    if (!userSnap.exists) throw new HttpsError("not-found", "Target user not found");
    const user = { userId: userSnap.id, ...userSnap.data() };
    const existingSeller = sellerSnap.exists ? sellerSnap.data() : null;

    const plan = buildCoinSellerRoleAssignment({
      user,
      existingSeller,
      sellerCode,
      initialInventory,
      dailyLimit,
      maxPerTx,
      commissionRate,
      active,
      badgeOverride,
    });

    tx.set(
      sellerRef,
      {
        ...plan.sellerDoc,
        sellerUid: String(targetUid),
        displayName: plan.sellerDoc.userName,
        coinBalance: plan.sellerDoc.stockBalance,
        totalOrders: plan.sellerDoc.totalTransactions,
        totalCommission: Math.max(0, Math.floor(Number(existingSeller?.totalCommission) || 0)),
        assignedByUid: actor.uid,
        assignedByName: actor.actorName,
        updatedAt: FieldValue.serverTimestamp(),
        createdAt: existingSeller?.createdAt || FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    tx.update(userRef, {
      ...plan.userPatch,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      pubRef,
      {
        ...plan.publicProfilePatch,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    tx.set(
      badgeRef,
      {
        userId: String(targetUid),
        assignedBadges: plan.userPatch.assignedBadges,
        coinSellerBadge: plan.userPatch.coinSellerBadge,
        coinSellerBadgeOverride: plan.userPatch.coinSellerBadgeOverride,
        updatedByUid: actor.uid,
        updatedByName: actor.actorName,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    const prevStock = Number(existingSeller?.coinBalance ?? existingSeller?.stockBalance ?? 0);
    const nextStock = Number(plan.sellerDoc.stockBalance || 0);
    const summaryText = `${plan.sellerDoc.userName} (${plan.sellerDoc.sellerCode}) active=${plan.sellerDoc.active} stock=${nextStock} badge=${plan.userPatch.coinSellerBadge} | ${String(reason).slice(0, 180)}`;
    tx.set(auditRef, {
      actorUid: actor.uid,
      actorName: actor.actorName,
      actorRole: actor.isCeo ? "ceo" : "admin",
      actionType: active ? "coin_seller_assign" : "coin_seller_deactivate",
      targetCollection: "coinSellers",
      targetId: String(targetUid),
      details: summaryText,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      immutableAuditRef,
      buildAdminAuditPayload({
        adminUid: actor.uid,
        adminName: actor.actorName,
        adminRole: actor.isCeo ? "ceo" : "admin",
        actionType: active ? "coin_seller_assign" : "coin_seller_deactivate",
        affectedUserId: String(targetUid),
        targetResourceId: String(plan.sellerDoc.sellerCode || targetUid),
        financialOperation: true,
        previousValue: `active=${Boolean(existingSeller?.active)}, stock=${prevStock}, code=${existingSeller?.sellerCode || "none"}`,
        newValue: `active=${Boolean(plan.sellerDoc.active)}, stock=${nextStock}, code=${plan.sellerDoc.sellerCode}`,
        previousNumericValue: Math.floor(prevStock),
        newNumericValue: Math.floor(nextStock),
        deltaAmount: Math.floor(nextStock - prevStock),
        currency: "COINS",
        summary: summaryText,
      })
    );
    return plan;
  });

  return { ok: true, seller: outcome.sellerDoc, userPatch: outcome.userPatch };
});

/**
 * 16. REMOVE COIN SELLER ROLE (Atomic + Badge Removal)
 */
exports.removeCoinSellerRole = onCall({ region: "asia-southeast1" }, async (request) => {
  const actor = await requireCeoOrPermission(request, "permCoinSellerManagement");
  const { targetUid, reason = "CEO removed Coin Seller role" } = request.data || {};
  if (!targetUid) throw new HttpsError("invalid-argument", "targetUid is required");

  const userRef = db.collection("users").doc(String(targetUid));
  const pubRef = db.collection("publicProfiles").doc(String(targetUid));
  const sellerRef = db.collection("coinSellers").doc(String(targetUid));
  const badgeRef = db.collection("userBadgeAssignments").doc(String(targetUid));
  const remTs = Date.now();
  const auditRef = db.collection("auditLogs").doc(`cs_rem_${targetUid}_${remTs}`);
  const immutableAuditRef = db.collection("admin_audit_logs").doc(`aal_cs_rem_${targetUid}_${remTs}`);

  const outcome = await db.runTransaction(async (tx) => {
    const [userSnap, sellerSnap] = await Promise.all([tx.get(userRef), tx.get(sellerRef)]);
    if (!userSnap.exists) throw new HttpsError("not-found", "Target user not found");
    const user = { userId: userSnap.id, ...userSnap.data() };
    const existingSeller = sellerSnap.exists ? sellerSnap.data() : null;
    const plan = buildCoinSellerRoleRemoval({ user, existingSeller });

    if (sellerSnap.exists) {
      tx.update(sellerRef, { ...plan.sellerPatch, updatedAt: FieldValue.serverTimestamp() });
    }
    tx.update(userRef, { ...plan.userPatch, updatedAt: FieldValue.serverTimestamp() });
    tx.set(pubRef, { ...plan.publicProfilePatch, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    tx.set(
      badgeRef,
      {
        userId: String(targetUid),
        assignedBadges: plan.userPatch.assignedBadges,
        coinSellerBadge: false,
        coinSellerBadgeOverride: false,
        updatedByUid: actor.uid,
        updatedByName: actor.actorName,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    const remSummary = `Removed Coin Seller role for ${user.displayName || targetUid} | ${String(reason).slice(0, 180)}`;
    tx.set(auditRef, {
      actorUid: actor.uid,
      actorName: actor.actorName,
      actorRole: actor.isCeo ? "ceo" : "admin",
      actionType: "coin_seller_remove",
      targetCollection: "coinSellers",
      targetId: String(targetUid),
      details: remSummary,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      immutableAuditRef,
      buildAdminAuditPayload({
        adminUid: actor.uid,
        adminName: actor.actorName,
        adminRole: actor.isCeo ? "ceo" : "admin",
        actionType: "coin_seller_remove",
        affectedUserId: String(targetUid),
        targetResourceId: String(existingSeller?.sellerCode || targetUid),
        financialOperation: false,
        previousValue: `role=${user.role || "user"}, active=${Boolean(existingSeller?.active)}, badge=${Boolean(user.coinSellerBadge)}`,
        newValue: `role=${plan.userPatch.role}, active=false, badge=false`,
        summary: remSummary,
      })
    );
    return plan;
  });

  return { ok: true, userPatch: outcome.userPatch };
});

/**
 * 17. ADJUST COIN SELLER INVENTORY (CEO Add / Deduct Stock — Atomic & Idempotent)
 */
exports.adjustCoinSellerInventory = onCall({ region: "asia-southeast1" }, async (request) => {
  const actor = await requireCeoOrPermission(request, null); // CEO only
  const { sellerUid, amount, direction, reason, idempotencyKey } = request.data || {};
  if (!sellerUid) throw new HttpsError("invalid-argument", "sellerUid required");

  const sellerRef = db.collection("coinSellers").doc(String(sellerUid));
  const cleanKey = String(idempotencyKey || `${sellerUid}_${Date.now()}`).replace(/[^a-zA-Z0-9_-]/g, "");
  const ledgerRef = db.collection("coinSellerInventoryLedger").doc(`csinv_${cleanKey}`);
  const auditRef = db.collection("auditLogs").doc(`csinv_aud_${cleanKey}`);
  const immutableAuditRef = db.collection("admin_audit_logs").doc(`aal_csinv_${cleanKey}`);

  const outcome = await db.runTransaction(async (tx) => {
    const [sellerSnap, existingLedger] = await Promise.all([tx.get(sellerRef), tx.get(ledgerRef)]);
    if (existingLedger.exists) {
      return { duplicate: true, ledgerId: ledgerRef.id, ...existingLedger.data() };
    }
    if (!sellerSnap.exists) throw new HttpsError("not-found", "Coin Seller not found");
    const seller = sellerSnap.data();
    const currentStock =
      seller.coinBalance !== undefined ? seller.coinBalance : seller.stockBalance || 0;

    const calc = computeSellerInventoryAdjustment({
      currentStock,
      amount,
      direction,
      reason,
      idempotencyKey: cleanKey,
    });
    if (!calc.ok) {
      throw new HttpsError("failed-precondition", `Inventory adjustment rejected: ${calc.reason}`);
    }

    tx.update(sellerRef, {
      coinBalance: calc.newStock,
      stockBalance: calc.newStock,
      updatedAt: FieldValue.serverTimestamp(),
    });
    const ledgerEntry = {
      id: ledgerRef.id,
      referenceId: `INV-${cleanKey.slice(-8).toUpperCase()}`,
      sellerUid: String(sellerUid),
      sellerName: String(seller.userName || ""),
      sellerCode: String(seller.sellerCode || ""),
      direction: calc.direction,
      amount: calc.amount,
      previousStock: calc.previousStock,
      newStock: calc.newStock,
      reason: calc.reason,
      adminUid: actor.uid,
      adminName: actor.actorName,
      targetUserUid: "",
      targetUserName: "",
      createdAtMillis: Date.now(),
      createdAt: FieldValue.serverTimestamp(),
    };
    tx.set(ledgerRef, ledgerEntry);
    const invSummary = `${calc.direction.toUpperCase()} ${calc.amount} coins (${calc.previousStock} -> ${calc.newStock}) | ${calc.reason}`;
    tx.set(auditRef, {
      actorUid: actor.uid,
      actorName: actor.actorName,
      actorRole: "ceo",
      actionType: calc.direction === "add" ? "coin_seller_inventory_add" : "coin_seller_inventory_deduct",
      targetCollection: "coinSellers",
      targetId: String(sellerUid),
      details: invSummary,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      immutableAuditRef,
      buildAdminAuditPayload({
        adminUid: actor.uid,
        adminName: actor.actorName,
        adminRole: "ceo",
        actionType: calc.direction === "add" ? "coin_seller_inventory_add" : "coin_seller_inventory_deduct",
        affectedUserId: String(sellerUid),
        targetResourceId: ledgerRef.id,
        financialOperation: true,
        previousValue: `${calc.previousStock} coins`,
        newValue: `${calc.newStock} coins`,
        previousNumericValue: Math.floor(calc.previousStock),
        newNumericValue: Math.floor(calc.newStock),
        deltaAmount: calc.direction === "add" ? Math.floor(calc.amount) : -Math.floor(calc.amount),
        currency: "COINS",
        receiptRef: ledgerEntry.referenceId,
        summary: invSummary,
      })
    );
    tx.set(
      db.collection("coinEconomyLedger").doc(ledgerRef.id),
      buildEconomyLedgerEntry({
        txId: ledgerRef.id,
        senderUid: actor.uid,
        senderName: actor.actorName,
        receiverUid: String(sellerUid),
        receiverName: String(seller.userName || "Coin Seller"),
        transactionType: calc.direction === "add" ? "seller_stock_credit" : "seller_stock_deduct",
        coinAmount: calc.amount,
        previousBalance: calc.previousStock,
        newBalance: calc.newStock,
        currency: "COINS",
        status: "completed",
        note: calc.reason,
        createdAtMillis: ledgerEntry.createdAtMillis,
        serverTimestampValue: FieldValue.serverTimestamp(),
      })
    );
    return { duplicate: false, ledgerId: ledgerRef.id, previousStock: calc.previousStock, newStock: calc.newStock };
  });

  return { ok: true, ...outcome };
});

/**
 * 17B. SERVER-AUTHORITATIVE UNLIMITED ADMIN / CEO COIN ADJUSTMENT
 * Removes unnecessary coin hard limits while guaranteeing atomic balance safety,
 * idempotency, walletTransactions, coinRecharges, coinEconomyLedger & admin_audit_logs.
 */
exports.adminAdjustUserCoins = onCall({ region: "asia-southeast1" }, async (request) => {
  const actor = await requireCeoOrPermission(request, "permCoinManagement");
  const { targetUid, amountCoins, direction = "add", note = "", idempotencyKey } = request.data || {};
  if (!targetUid) throw new HttpsError("invalid-argument", "targetUid required");

  const cleanKey = String(idempotencyKey || `${actor.uid}_${targetUid}_${Date.now()}`)
    .replace(/[^a-zA-Z0-9_-]/g, "")
    .slice(0, 64);
  const txId = `chg_${cleanKey}`;
  const userRef = db.collection("users").doc(String(targetUid));
  const rechargeRef = db.collection("coinRecharges").doc(txId);
  const walletTxRef = userRef.collection("walletTransactions").doc(txId);
  const economyRef = db.collection("coinEconomyLedger").doc(txId);
  const auditRef = db.collection("auditLogs").doc(`aud_${txId}`);
  const immutableAuditRef = db.collection("admin_audit_logs").doc(`aal_${txId}`);

  const outcome = await db.runTransaction(async (tx) => {
    const [existingRecharge, userSnap] = await Promise.all([tx.get(rechargeRef), tx.get(userRef)]);
    if (existingRecharge.exists) {
      return { duplicate: true, txId, ...existingRecharge.data() };
    }
    if (!userSnap.exists) throw new HttpsError("not-found", "Target user not found");

    const user = userSnap.data();
    assertNotFinanciallyRestricted(user, "owner_wallet_op", { isVerifiedOwner: actor.isCeo === true });
    const calc = computeAdminCoinAdjustment({
      currentCoinsBalance: user.coinsBalance,
      amountCoins,
      direction,
    });
    if (!calc.ok) {
      throw new HttpsError("failed-precondition", `Coin adjustment rejected: ${calc.reason}`);
    }

    const nowMs = Date.now();
    const receipt = `LALA-${cleanKey.slice(-8).toUpperCase()}`;
    const targetName = String(user.displayName || "User").slice(0, 60);
    const cleanNote = String(note || (calc.direction === "add" ? "CEO/Admin coin credit" : "CEO/Admin coin deduction")).slice(0, 200);

    tx.update(userRef, {
      coinsBalance: calc.newBalance,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.set(walletTxRef, {
      userId: String(targetUid),
      type: "recharge",
      direction: calc.direction === "add" ? "gain" : "spend",
      title: calc.direction === "add" ? `Admin Credit (${receipt})` : `Admin Deduction (${receipt})`,
      accountType: "Coins",
      targetId: receipt,
      amount: calc.amount,
      balanceAfter: calc.newBalance,
      status: "completed",
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(rechargeRef, {
      id: txId,
      receiptNumber: receipt,
      referenceId: receipt,
      targetUid: String(targetUid),
      targetName,
      targetLalaId: String(user.lalaId || "0000"),
      actorUid: actor.uid,
      actorName: actor.actorName,
      actorRole: actor.isCeo ? "ceo" : "admin",
      direction: calc.direction,
      amountCoins: calc.amount,
      amount: calc.amount,
      packageLabel: actor.isCeo ? "CEO Direct Allocation" : "Admin Coin Allocation",
      note: cleanNote,
      status: "completed",
      createdAtMillis: nowMs,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      economyRef,
      buildEconomyLedgerEntry({
        txId,
        senderUid: actor.uid,
        senderName: actor.actorName,
        receiverUid: String(targetUid),
        receiverName: targetName,
        transactionType: calc.direction === "add" ? "admin_credit" : "admin_deduct",
        coinAmount: calc.amount,
        previousBalance: calc.previousBalance,
        newBalance: calc.newBalance,
        currency: "COINS",
        status: "completed",
        note: `${cleanNote} (${receipt})`,
        createdAtMillis: nowMs,
        serverTimestampValue: FieldValue.serverTimestamp(),
      })
    );
    const summary = `${calc.direction.toUpperCase()} ${calc.amount} coins for ${targetName} (${calc.previousBalance} -> ${calc.newBalance}) | ${cleanNote}`;
    tx.set(auditRef, {
      actorUid: actor.uid,
      actorName: actor.actorName,
      actorRole: actor.isCeo ? "ceo" : "admin",
      actionType: calc.direction === "add" ? "coin_add" : "coin_deduct",
      targetCollection: "users",
      targetId: String(targetUid),
      details: summary,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      immutableAuditRef,
      buildAdminAuditPayload({
        adminUid: actor.uid,
        adminName: actor.actorName,
        adminRole: actor.isCeo ? "ceo" : "admin",
        actionType: calc.direction === "add" ? "coin_add" : "coin_deduct",
        affectedUserId: String(targetUid),
        targetResourceId: receipt,
        financialOperation: true,
        previousValue: `${calc.previousBalance} coins`,
        newValue: `${calc.newBalance} coins`,
        previousNumericValue: calc.previousBalance,
        newNumericValue: calc.newBalance,
        deltaAmount: calc.direction === "add" ? calc.amount : -calc.amount,
        currency: "COINS",
        receiptRef: receipt,
        summary,
      })
    );
    return {
      duplicate: false,
      txId,
      receiptNumber: receipt,
      previousBalance: calc.previousBalance,
      newBalance: calc.newBalance,
      amountCoins: calc.amount,
      direction: calc.direction,
    };
  });

  return { ok: true, ...outcome };
});

/**
 * 18. COIN SELLER TO CUSTOMER/HOST ATOMIC COIN TRANSFER
 */
exports.transferCoinsFromSeller = onCall({ region: "asia-southeast1" }, async (request) => {
  const sellerUid = await requireActiveAccount(request);
  const { targetUid, amount, note = "", idempotencyKey } = request.data || {};
  if (!targetUid) throw new HttpsError("invalid-argument", "targetUid is required");

  const cleanKey = String(idempotencyKey || `${sellerUid}_${targetUid}_${Date.now()}`).replace(/[^a-zA-Z0-9_-]/g, "");
  const txId = `cstx_${cleanKey}`;
  const sellerRef = db.collection("coinSellers").doc(sellerUid);
  const recipientRef = db.collection("users").doc(String(targetUid));
  const rechargeRef = db.collection("coinRecharges").doc(txId);
  const invLedgerRef = db.collection("coinSellerInventoryLedger").doc(txId);
  const walletTxRef = recipientRef.collection("walletTransactions").doc(txId);
  const immutableAuditRef = db.collection("admin_audit_logs").doc(`aal_${txId}`);

  const outcome = await db.runTransaction(async (tx) => {
    const [existingTx, sellerSnap, sellerUserSnap, recipientSnap] = await Promise.all([
      tx.get(rechargeRef),
      tx.get(sellerRef),
      tx.get(db.collection("users").doc(sellerUid)),
      tx.get(recipientRef),
    ]);
    if (existingTx.exists) {
      return { duplicate: true, txId, ...existingTx.data() };
    }
    if (!sellerSnap.exists) throw new HttpsError("permission-denied", "Active Coin Seller account required");
    if (!recipientSnap.exists) throw new HttpsError("not-found", "Recipient user not found");
    if (sellerUserSnap.exists) {
      assertNotFinanciallyRestricted(sellerUserSnap.data(), "seller_transfer");
    }
    assertNotFinanciallyRestricted(recipientSnap.data(), "coin_receive");

    const sellerRaw = sellerSnap.data();
    const seller = {
      uid: sellerSnap.id,
      ...sellerRaw,
      stockBalance:
        sellerRaw.coinBalance !== undefined ? sellerRaw.coinBalance : sellerRaw.stockBalance || 0,
      totalTransactions:
        sellerRaw.totalOrders !== undefined ? sellerRaw.totalOrders : sellerRaw.totalTransactions || 0,
      userName: sellerRaw.displayName || sellerRaw.userName || "Coin Seller",
    };
    const recipient = { userId: recipientSnap.id, ...recipientSnap.data() };
    const calc = computeSellerToCustomerCoinTransfer({
      seller,
      recipient,
      amount,
      alreadySoldToday: 0,
      idempotencyKey: cleanKey,
    });
    if (!calc.ok) {
      throw new HttpsError("failed-precondition", `Transfer rejected: ${calc.reason}`);
    }

    const refCode = `CS-${cleanKey.slice(-8).toUpperCase()}`;
    const commissionEarned = Math.floor((calc.amount * (Number(seller.commissionRate) || 0)) / 100);
    tx.update(sellerRef, {
      coinBalance: calc.sellerStockAfter,
      stockBalance: calc.sellerStockAfter,
      totalCoinsSold: calc.newTotalCoinsSold,
      totalOrders: calc.newTotalTransactions,
      totalTransactions: calc.newTotalTransactions,
      totalCommission: (Number(sellerRaw.totalCommission) || 0) + commissionEarned,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.update(recipientRef, {
      coinsBalance: calc.recipientCoinsAfter,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.set(rechargeRef, {
      id: txId,
      receiptNumber: refCode,
      referenceId: refCode,
      targetUid: String(targetUid),
      targetName: String(recipient.displayName || "User").slice(0, 60),
      targetLalaId: String(recipient.lalaId || "0000"),
      actorUid: sellerUid,
      actorName: String(seller.userName || "Coin Seller").slice(0, 60),
      actorRole: "coin_seller",
      direction: "add",
      amountCoins: calc.amount,
      amount: calc.amount,
      commissionCoins: commissionEarned,
      packageLabel: `Official Coin Seller (${seller.sellerCode || "CS"})`.slice(0, 60),
      note: String(note || "Official coin top-up").slice(0, 200),
      status: "completed",
      createdAtMillis: Date.now(),
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(invLedgerRef, {
      id: txId,
      referenceId: refCode,
      sellerUid,
      sellerName: String(seller.userName || "Coin Seller"),
      sellerCode: String(seller.sellerCode || ""),
      direction: "sale_transfer",
      amount: calc.amount,
      previousStock: calc.sellerStockBefore,
      newStock: calc.sellerStockAfter,
      reason: String(note || `Sold to ${recipient.displayName || targetUid}`).slice(0, 220),
      adminUid: sellerUid,
      adminName: String(seller.userName || "Coin Seller"),
      targetUserUid: String(targetUid),
      targetUserName: String(recipient.displayName || "User"),
      createdAtMillis: Date.now(),
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(walletTxRef, {
      userId: String(targetUid),
      type: "recharge",
      direction: "gain",
      title: `Coin Top-Up by ${seller.sellerCode || "Coin Seller"}`,
      accountType: "Coins",
      targetId: txId,
      amount: calc.amount,
      balanceAfter: calc.recipientCoinsAfter,
      status: "completed",
      createdAt: FieldValue.serverTimestamp(),
    });

    tx.set(
      immutableAuditRef,
      buildAdminAuditPayload({
        adminUid: sellerUid,
        adminName: String(seller.userName || "Coin Seller"),
        adminRole: "coin_seller",
        actionType: "coin_seller_recharge_transfer",
        affectedUserId: String(targetUid),
        targetResourceId: txId,
        financialOperation: true,
        previousValue: `sellerStock=${calc.sellerStockBefore}, recipientCoins=${calc.recipientCoinsBefore ?? (calc.recipientCoinsAfter - calc.amount)}`,
        newValue: `sellerStock=${calc.sellerStockAfter}, recipientCoins=${calc.recipientCoinsAfter}`,
        previousNumericValue: Math.floor(calc.recipientCoinsBefore ?? (calc.recipientCoinsAfter - calc.amount)),
        newNumericValue: Math.floor(calc.recipientCoinsAfter),
        deltaAmount: Math.floor(calc.amount),
        currency: "COINS",
        receiptRef: refCode,
        summary: `Coin Seller ${seller.sellerCode || sellerUid} transferred ${calc.amount} coins to ${recipient.displayName || targetUid} (${refCode})`,
      })
    );

    tx.set(
      db.collection("coinEconomyLedger").doc(txId),
      buildEconomyLedgerEntry({
        txId,
        senderUid: sellerUid,
        senderName: String(seller.userName || "Coin Seller"),
        receiverUid: String(targetUid),
        receiverName: String(recipient.displayName || "User"),
        transactionType: "seller_transfer",
        coinAmount: calc.amount,
        previousBalance: calc.recipientCoinsBefore,
        newBalance: calc.recipientCoinsAfter,
        currency: "COINS",
        status: "completed",
        note: String(note || `Seller top-up (${refCode})`),
        createdAtMillis: Date.now(),
        serverTimestampValue: FieldValue.serverTimestamp(),
      })
    );

    return {
      duplicate: false,
      txId,
      referenceId: refCode,
      amount: calc.amount,
      sellerStockAfter: calc.sellerStockAfter,
      recipientCoinsAfter: calc.recipientCoinsAfter,
    };
  });

  return { ok: true, ...outcome };
});

/**
 * 19. MANAGE USER BADGES & FRAMES (CEO Atomic Assignment / Removal / Replacement)
 */
exports.manageUserBadgesAndFrames = onCall({ region: "asia-southeast1" }, async (request) => {
  const actor = await requireCeoOrPermission(request, "permUserManagement");
  const { targetUid, targetKind, action, itemId, replaceWithId = "", reason = "CEO badge/frame update" } =
    request.data || {};
  if (!targetUid) throw new HttpsError("invalid-argument", "targetUid is required");

  const userRef = db.collection("users").doc(String(targetUid));
  const pubRef = db.collection("publicProfiles").doc(String(targetUid));
  const badgeRef = db.collection("userBadgeAssignments").doc(String(targetUid));
  const bfTs = Date.now();
  const auditRef = db.collection("auditLogs").doc(`bf_${targetUid}_${bfTs}`);
  const immutableAuditRef = db.collection("admin_audit_logs").doc(`aal_bf_${targetUid}_${bfTs}`);

  const outcome = await db.runTransaction(async (tx) => {
    const userSnap = await tx.get(userRef);
    if (!userSnap.exists) throw new HttpsError("not-found", "Target user not found");
    const user = { userId: userSnap.id, ...userSnap.data() };

    const res = applyBadgeOrFrameMutation({
      user,
      targetKind,
      action,
      itemId,
      replaceWithId,
    });
    if (!res.ok) throw new HttpsError("invalid-argument", `Mutation rejected: ${res.reason}`);

    tx.update(userRef, { ...res.patch, updatedAt: FieldValue.serverTimestamp() });
    tx.set(pubRef, { ...res.patch, updatedAt: FieldValue.serverTimestamp() }, { merge: true });
    tx.set(
      badgeRef,
      {
        userId: String(targetUid),
        ...res.patch,
        updatedByUid: actor.uid,
        updatedByName: actor.actorName,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    const bfSummary = `${action.toUpperCase()} ${targetKind} '${itemId}'${replaceWithId ? ` -> '${replaceWithId}'` : ""} | ${String(reason).slice(0, 180)}`;
    tx.set(auditRef, {
      actorUid: actor.uid,
      actorName: actor.actorName,
      actorRole: actor.isCeo ? "ceo" : "admin",
      actionType: `${targetKind}_${action}`,
      targetCollection: "userBadgeAssignments",
      targetId: String(targetUid),
      details: bfSummary,
      createdAt: FieldValue.serverTimestamp(),
    });
    const prevItems = targetKind === "frame"
      ? (Array.isArray(user.assignedFrames) ? user.assignedFrames.join(",") : "")
      : (Array.isArray(user.assignedBadges) ? user.assignedBadges.join(",") : "");
    const nextItems = targetKind === "frame"
      ? (Array.isArray(res.patch.assignedFrames) ? res.patch.assignedFrames.join(",") : "")
      : (Array.isArray(res.patch.assignedBadges) ? res.patch.assignedBadges.join(",") : "");
    tx.set(
      immutableAuditRef,
      buildAdminAuditPayload({
        adminUid: actor.uid,
        adminName: actor.actorName,
        adminRole: actor.isCeo ? "ceo" : "admin",
        actionType: `${targetKind}_${action}`,
        affectedUserId: String(targetUid),
        targetResourceId: String(replaceWithId || itemId || targetUid),
        financialOperation: false,
        previousValue: `${targetKind}s=[${prevItems}]`,
        newValue: `${targetKind}s=[${nextItems}]`,
        summary: bfSummary,
      })
    );
    return res;
  });

  return { ok: true, ...outcome };
});

/**
 * 20. SERVER-AUTHORITATIVE ATOMIC GIFT SEND + HOST WITHDRAWAL DIAMOND CREDIT
 * Deducts sender coins, credits host withdrawalDiamonds + rewardPointsBalance + totalEarnedDiamonds,
 * writes immutable diamondLedger/{txId} & giftDiamondProcessed/{txId}, and prevents double-crediting.
 */
exports.sendGiftAtomic = onCall({ region: "asia-southeast1" }, async (request) => {
  const senderUid = await requireActiveAccount(request);
  const {
    receiverUid,
    giftId = "",
    quantity = 1,
    roomId = "",
    idempotencyKey,
  } = request.data || {};

  if (!receiverUid) throw new HttpsError("invalid-argument", "receiverUid is required");
  if (!giftId || !String(giftId).trim()) throw new HttpsError("invalid-argument", "giftId is required");
  const qty = Math.floor(Number(quantity));
  if (!Number.isFinite(qty) || qty < 1 || qty > 999) {
    throw new HttpsError("invalid-argument", "quantity must be between 1 and 999");
  }
  const cleanGiftId = String(giftId).trim();
  const cleanKey = String(idempotencyKey || `${senderUid}_${receiverUid}_${Date.now()}`).replace(/[^a-zA-Z0-9_-]/g, "");
  const txId = `gtx_${cleanKey}`;

  const senderRef = db.collection("users").doc(senderUid);
  const receiverRef = db.collection("users").doc(String(receiverUid));
  const receiverPubRef = db.collection("publicProfiles").doc(String(receiverUid));
  const settingsRef = db.collection("appSettings").doc("global");
  const giftCatalogRef = db.collection("giftCatalog").doc(cleanGiftId);
  const giftTxRef = db.collection("giftTransactions").doc(txId);
  const diamondLedgerRef = db.collection("diamondLedger").doc(txId);
  const processedRef = db.collection("giftDiamondProcessed").doc(txId);
  const platformFinanceRef = db.collection("platformFinance").doc("summary");
  const senderWalletTxRef = senderRef.collection("walletTransactions").doc(`wt_${txId}`);
  const receiverWalletTxRef = receiverRef.collection("walletTransactions").doc(`wr_${txId}`);

  const outcome = await db.runTransaction(async (tx) => {
    const [procSnap, giftTxSnap, senderSnap, receiverSnap, settingsSnap, catalogSnap] = await Promise.all([
      tx.get(processedRef),
      tx.get(giftTxRef),
      tx.get(senderRef),
      tx.get(receiverRef),
      tx.get(settingsRef),
      tx.get(giftCatalogRef),
    ]);
    if (procSnap.exists || giftTxSnap.exists) {
      return { duplicate: true, txId, ...(procSnap.exists ? procSnap.data() : {}) };
    }
    if (!senderSnap.exists) throw new HttpsError("not-found", "Sender account not found");
    if (!receiverSnap.exists) throw new HttpsError("not-found", "Receiver account not found");

    const catalogItem = catalogSnap.exists ? catalogSnap.data() : null;
    const priceCheck = resolveAuthoritativeGiftCatalogPrice({
      giftId: cleanGiftId,
      quantity: qty,
      catalogDoc: catalogItem,
    });
    if (!priceCheck.ok) {
      throw new HttpsError("failed-precondition", `Gift price check rejected: ${priceCheck.reason}`);
    }

    const sender = senderSnap.data();
    const receiver = receiverSnap.data();
    assertNotFinanciallyRestricted(sender, "gift_send");
    assertNotFinanciallyRestricted(receiver, "coin_receive");
    const settings = settingsSnap.exists ? settingsSnap.data() : {};
    const receiverPct = Math.max(1, Math.min(99, Math.floor(Number(settings.receiverRewardPercent) || 70)));
    const platformPct = 100 - receiverPct;
    const agencyUid = String(receiver.agencyId || "").trim();

    const calc = computeGiftAndDiamondSettlement({
      txId,
      senderUid,
      senderCoinsBalance: sender.coinsBalance,
      receiverUid: String(receiverUid),
      receiverWithdrawalDiamonds:
        receiver.withdrawalDiamonds !== undefined
          ? receiver.withdrawalDiamonds
          : receiver.rewardPointsBalance || 0,
      receiverRewardPoints: receiver.rewardPointsBalance || 0,
      coinsSpent: priceCheck.coinsSpent,
      receiverRewardPercent: receiverPct,
      platformSharePercent: platformPct,
      agencyActive: false,
      agencyCommissionPercent: 0,
    });
    if (!calc.ok) {
      throw new HttpsError("failed-precondition", `Gift send rejected: ${calc.reason}`);
    }

    const nowMs = Date.now();
    const senderName = String(sender.displayName || "User").slice(0, 60);
    const receiverName = String(receiver.displayName || "Host").slice(0, 60);

    tx.update(senderRef, {
      coinsBalance: calc.senderCoinsAfter,
      totalCoinsSpent: FieldValue.increment(priceCheck.coinsSpent),
      sentGiftsCount: FieldValue.increment(priceCheck.quantity),
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.update(receiverRef, {
      withdrawalDiamonds: calc.receiverWithdrawalDiamondsAfter,
      rewardPointsBalance: calc.receiverRewardPointsAfter,
      totalEarnedDiamonds: FieldValue.increment(calc.diamondsAwarded),
      receivedGiftsCount: FieldValue.increment(priceCheck.quantity),
      lastGiftDiamondTxId: txId,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      receiverPubRef,
      {
        rewardPointsTotal: FieldValue.increment(calc.diamondsAwarded),
        receivedGiftsCount: FieldValue.increment(priceCheck.quantity),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    tx.set(giftTxRef, {
      senderUid,
      senderName,
      receiverUid: String(receiverUid),
      receiverName,
      roomId: String(roomId || ""),
      giftId: priceCheck.giftId,
      giftName: priceCheck.giftName,
      giftCategory: priceCheck.giftCategory,
      giftEmoji: priceCheck.giftEmoji,
      quantity: priceCheck.quantity,
      coinsSpent: priceCheck.coinsSpent,
      receiverRewardPoints: calc.diamondsAwarded,
      diamondsAwarded: calc.diamondsAwarded,
      platformShareCoins: calc.platformShareCoins,
      agencyCommissionCoins: 0,
      agencyUid,
      status: "completed",
      createdAtMillis: nowMs,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(diamondLedgerRef, {
      id: txId,
      giftTxId: txId,
      hostUid: String(receiverUid),
      hostName: receiverName,
      senderUid,
      senderName,
      roomId: String(roomId || ""),
      giftId: priceCheck.giftId,
      giftName: priceCheck.giftName,
      giftEmoji: priceCheck.giftEmoji,
      quantity: priceCheck.quantity,
      coinsSpent: priceCheck.coinsSpent,
      diamondsAwarded: calc.diamondsAwarded,
      receiverRewardPercent: calc.receiverRewardPercent,
      platformShareCoins: calc.platformShareCoins,
      diamondsBalanceAfter: calc.receiverWithdrawalDiamondsAfter,
      status: "credited",
      createdAtMillis: nowMs,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(senderWalletTxRef, {
      userId: senderUid,
      type: "gift_sent",
      direction: "expense",
      title: `Sent ${priceCheck.giftName} x${priceCheck.quantity} to ${receiverName}`.slice(0, 120),
      accountType: "Coins account",
      targetId: String(receiverUid).slice(0, 64),
      amount: priceCheck.coinsSpent,
      balanceAfter: calc.senderCoinsAfter,
      status: "completed",
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(receiverWalletTxRef, {
      userId: String(receiverUid),
      type: "gift_received",
      direction: "gain",
      title: `Received ${priceCheck.giftName} x${priceCheck.quantity} from ${senderName} (${calc.receiverRewardPercent}%)`.slice(0, 120),
      accountType: "Reward Wallet",
      targetId: senderUid.slice(0, 64),
      amount: calc.diamondsAwarded,
      balanceAfter: calc.receiverWithdrawalDiamondsAfter,
      status: "completed",
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      platformFinanceRef,
      {
        totalCoinsSpent: FieldValue.increment(priceCheck.coinsSpent),
        totalReceiverRewards: FieldValue.increment(calc.diamondsAwarded),
        totalPlatformRevenue: FieldValue.increment(calc.platformShareCoins),
        totalAgencyCommissions: FieldValue.increment(0),
        totalGiftCount: FieldValue.increment(priceCheck.quantity),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    tx.set(processedRef, {
      txId,
      hostUid: String(receiverUid),
      diamondsAwarded: calc.diamondsAwarded,
      platformShareCoins: calc.platformShareCoins,
      source: "sendGiftAtomic",
      processedAtMillis: nowMs,
      processedAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      db.collection("coinEconomyLedger").doc(txId),
      buildEconomyLedgerEntry({
        txId,
        senderUid,
        senderName,
        receiverUid: String(receiverUid),
        receiverName,
        transactionType: String(request.data?.sourceType || "live_gift"),
        coinAmount: priceCheck.coinsSpent,
        diamondAmount: calc.diamondsAwarded,
        platformShareCoins: calc.platformShareCoins,
        agencyCommissionCoins: 0,
        giftId: priceCheck.giftId,
        giftName: priceCheck.giftName,
        giftQuantity: priceCheck.quantity,
        roomId: String(roomId || ""),
        previousBalance: calc.senderCoinsBefore,
        newBalance: calc.senderCoinsAfter,
        currency: "MIXED",
        status: "completed",
        note: `${priceCheck.quantity}x ${priceCheck.giftName} -> +${calc.diamondsAwarded} diamonds (${calc.receiverRewardPercent}%/${calc.platformSharePercent}%)`,
        createdAtMillis: nowMs,
        serverTimestampValue: FieldValue.serverTimestamp(),
      })
    );
    return {
      duplicate: false,
      txId,
      coinsSpent: priceCheck.coinsSpent,
      senderCoinsAfter: calc.senderCoinsAfter,
      diamondsAwarded: calc.diamondsAwarded,
      platformShareCoins: calc.platformShareCoins,
      receiverWithdrawalDiamondsAfter: calc.receiverWithdrawalDiamondsAfter,
    };
  });

  return { ok: true, ...outcome };
});

/**
 * 21. IDEMPOTENT HOST WITHDRAWAL DIAMOND CREDIT TRIGGER
 * Guarantees that ANY giftTransactions/{txId} created directly by a client transaction
 * still credits host withdrawalDiamonds & diamondLedger/{txId} exactly once if not already
 * processed by sendGiftAtomic or the client's getAfter-verified atomic write.
 */
exports.creditHostDiamondsOnGiftCreate = onDocumentCreated(
  {
    document: "giftTransactions/{txId}",
    database: DATABASE_ID,
    region: "asia-southeast1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const txId = event.params.txId;
    const gift = snap.data();
    const senderUid = String(gift.senderUid || "").trim();
    const receiverUid = String(gift.receiverUid || "").trim();
    const coinsSpent = Math.floor(Number(gift.coinsSpent) || 0);
    if (!senderUid || !receiverUid || senderUid === receiverUid || coinsSpent <= 0) return;

    const processedRef = db.collection("giftDiamondProcessed").doc(txId);
    const diamondLedgerRef = db.collection("diamondLedger").doc(txId);
    const receiverRef = db.collection("users").doc(receiverUid);

    await db.runTransaction(async (tx) => {
      const [procSnap, ledgerSnap, receiverSnap] = await Promise.all([
        tx.get(processedRef),
        tx.get(diamondLedgerRef),
        tx.get(receiverRef),
      ]);
      // Idempotency guard: if already credited by sendGiftAtomic OR atomic client transaction, do NOTHING.
      if (procSnap.exists || ledgerSnap.exists) return;
      if (!receiverSnap.exists) return;

      const receiver = receiverSnap.data();
      const diamondsAwarded =
        Math.floor(Number(gift.receiverRewardPoints) || 0) ||
        computeDirectSendSplit(coinsSpent, 70, 30).receiverWithdrawalPoints;
      if (diamondsAwarded <= 0) return;

      const prevDiamonds = Math.max(
        0,
        Math.floor(
          Number(
            receiver.withdrawalDiamonds !== undefined
              ? receiver.withdrawalDiamonds
              : receiver.rewardPointsBalance || 0
          )
        )
      );
      const prevReward = Math.max(0, Math.floor(Number(receiver.rewardPointsBalance) || 0));
      const nextDiamonds = prevDiamonds + diamondsAwarded;
      const nowMs = Date.now();

      tx.update(receiverRef, {
        withdrawalDiamonds: nextDiamonds,
        rewardPointsBalance: prevReward + diamondsAwarded,
        totalEarnedDiamonds: FieldValue.increment(diamondsAwarded),
        receivedGiftsCount: FieldValue.increment(Math.max(1, Number(gift.quantity) || 1)),
        lastGiftDiamondTxId: txId,
        updatedAt: FieldValue.serverTimestamp(),
      });
      tx.set(diamondLedgerRef, {
        id: txId,
        giftTxId: txId,
        hostUid: receiverUid,
        hostName: String(gift.receiverName || receiver.displayName || "Host").slice(0, 60),
        senderUid,
        senderName: String(gift.senderName || "User").slice(0, 60),
        roomId: String(gift.roomId || ""),
        giftId: String(gift.giftId || ""),
        giftName: String(gift.giftName || "Gift").slice(0, 60),
        giftEmoji: String(gift.giftEmoji || "🎁").slice(0, 12),
        quantity: Math.max(1, Number(gift.quantity) || 1),
        coinsSpent,
        diamondsAwarded,
        receiverRewardPercent: 70,
        platformShareCoins: Math.max(0, coinsSpent - diamondsAwarded),
        diamondsBalanceAfter: nextDiamonds,
        status: "credited",
        createdAtMillis: nowMs,
        createdAt: FieldValue.serverTimestamp(),
      });
      tx.set(processedRef, {
        txId,
        hostUid: receiverUid,
        diamondsAwarded,
        source: "creditHostDiamondsOnGiftCreate",
        processedAtMillis: nowMs,
        processedAt: FieldValue.serverTimestamp(),
      });
    });
  }
);

/**
 * 22. HOST WITHDRAWAL DIAMOND SUBMISSION & CEO REVIEW
 */
exports.submitHostDiamondWithdrawal = onCall({ region: "asia-southeast1" }, async (request) => {
  const uid = await requireActiveAccount(request);
  const { amountDiamonds, payoutMethod = "Bank Transfer", accountHint = "" } = request.data || {};
  const reqId = `wd_${uid.slice(0, 8)}_${Date.now()}`;
  const userRef = db.collection("users").doc(uid);
  const reqRef = db.collection("withdrawalRequests").doc(reqId);
  const settingsRef = db.collection("appSettings").doc("global");

  const outcome = await db.runTransaction(async (tx) => {
    const [userSnap, settingsSnap] = await Promise.all([tx.get(userRef), tx.get(settingsRef)]);
    if (!userSnap.exists) throw new HttpsError("not-found", "User account not found");
    const u = userSnap.data();
    assertNotFinanciallyRestricted(u, "diamond_withdraw");
    const minWd = Number(settingsSnap.exists ? settingsSnap.data().minWithdrawalPoints : 1000) || 1000;
    const avail = Math.max(
      0,
      Math.floor(Number(u.withdrawalDiamonds ?? u.rewardPointsBalance ?? 0)) +
        Math.floor(Number(u.pointsBalance || 0))
    );
    const decision = computeHostDiamondWithdrawalDecision({
      availableDiamonds: avail,
      pendingDiamonds: Number(u.pendingWithdrawalDiamonds || 0),
      requestAmount: amountDiamonds,
      action: "submit",
      minWithdrawalDiamonds: minWd,
    });
    if (!decision.ok) throw new HttpsError("failed-precondition", `Withdrawal rejected: ${decision.reason}`);

    tx.update(userRef, {
      withdrawalDiamonds: decision.newAvailableDiamonds,
      rewardPointsBalance: decision.newAvailableDiamonds,
      pointsBalance: 0,
      pendingWithdrawalDiamonds: decision.newPendingDiamonds,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.set(reqRef, {
      userId: uid,
      userName: String(u.displayName || "Host").slice(0, 60),
      amountPoints: Math.floor(Number(amountDiamonds)),
      payoutMethod: String(payoutMethod).slice(0, 60),
      accountHint: String(accountHint).trim().slice(0, 80),
      status: "pending",
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      db.collection("coinEconomyLedger").doc(reqId),
      buildEconomyLedgerEntry({
        txId: reqId,
        senderUid: uid,
        senderName: String(u.displayName || "Host"),
        receiverUid: uid,
        receiverName: String(u.displayName || "Host"),
        transactionType: "withdrawal_submit",
        diamondAmount: Math.floor(Number(amountDiamonds)),
        previousBalance: avail,
        newBalance: decision.newAvailableDiamonds,
        currency: "DIAMONDS",
        status: "pending",
        note: `Host withdrawal via ${payoutMethod}`,
        createdAtMillis: Date.now(),
        serverTimestampValue: FieldValue.serverTimestamp(),
      })
    );
    return { requestId: reqId, ...decision };
  });

  return { ok: true, ...outcome };
});

exports.reviewHostDiamondWithdrawal = onCall({ region: "asia-southeast1" }, async (request) => {
  const actor = await requireCeoOrPermission(request, "permWithdrawalManagement");
  const { requestId, action, note = "" } = request.data || {};
  if (!requestId || !["approve", "paid", "reject"].includes(action)) {
    throw new HttpsError("invalid-argument", "requestId and action (approve|paid|reject) required");
  }

  const reqRef = db.collection("withdrawalRequests").doc(String(requestId));
  const wdTs = Date.now();
  const auditRef = db.collection("auditLogs").doc(`wd_${action}_${requestId}_${wdTs}`);
  const immutableAuditRef = db.collection("admin_audit_logs").doc(`aal_wd_${action}_${requestId}_${wdTs}`);

  const outcome = await db.runTransaction(async (tx) => {
    const reqSnap = await tx.get(reqRef);
    if (!reqSnap.exists) throw new HttpsError("not-found", "Withdrawal request not found");
    const req = reqSnap.data();
    const userRef = db.collection("users").doc(String(req.userId));
    const userSnap = await tx.get(userRef);
    if (!userSnap.exists) throw new HttpsError("not-found", "Host user not found");
    const u = userSnap.data();

    const decision = computeHostDiamondWithdrawalDecision({
      availableDiamonds: Number(u.withdrawalDiamonds ?? u.rewardPointsBalance ?? 0),
      pendingDiamonds: Number(u.pendingWithdrawalDiamonds || 0),
      requestAmount: Number(req.amountPoints || 0),
      currentStatus: req.status,
      action,
    });
    if (!decision.ok) throw new HttpsError("failed-precondition", `Review rejected: ${decision.reason}`);

    tx.update(reqRef, {
      status: decision.newStatus,
      reviewedByUid: actor.uid,
      reviewedByName: actor.actorName,
      reviewNote: String(note || "").slice(0, 200),
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.update(userRef, {
      withdrawalDiamonds: decision.newAvailableDiamonds,
      rewardPointsBalance: decision.newAvailableDiamonds,
      pendingWithdrawalDiamonds: decision.newPendingDiamonds,
      updatedAt: FieldValue.serverTimestamp(),
    });
    const prevAvail = Number(u.withdrawalDiamonds ?? u.rewardPointsBalance ?? 0);
    const prevPending = Number(u.pendingWithdrawalDiamonds || 0);
    const wdSummary = `Withdrawal ${requestId} -> ${decision.newStatus} (${req.amountPoints} diamonds) ${String(note).slice(0, 120)}`;
    tx.set(auditRef, {
      actorUid: actor.uid,
      actorName: actor.actorName,
      actorRole: actor.isCeo ? "ceo" : "admin",
      actionType: `withdrawal_${decision.newStatus}`,
      targetCollection: "withdrawalRequests",
      targetId: String(requestId),
      details: wdSummary,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      immutableAuditRef,
      buildAdminAuditPayload({
        adminUid: actor.uid,
        adminName: actor.actorName,
        adminRole: actor.isCeo ? "ceo" : "admin",
        actionType: `withdrawal_${decision.newStatus}`,
        affectedUserId: String(req.userId),
        targetResourceId: String(requestId),
        financialOperation: true,
        previousValue: `status=${req.status}, avail=${prevAvail}, pending=${prevPending}`,
        newValue: `status=${decision.newStatus}, avail=${decision.newAvailableDiamonds}, pending=${decision.newPendingDiamonds}`,
        previousNumericValue: Math.floor(prevAvail),
        newNumericValue: Math.floor(decision.newAvailableDiamonds),
        deltaAmount: Math.floor(decision.newAvailableDiamonds - prevAvail),
        currency: "DIAMONDS",
        receiptRef: String(requestId),
        summary: wdSummary,
      })
    );
    const economyWdId = `wdst_${requestId}_${decision.newStatus}`.slice(0, 96);
    tx.set(
      db.collection("coinEconomyLedger").doc(economyWdId),
      buildEconomyLedgerEntry({
        txId: economyWdId,
        senderUid: actor.uid,
        senderName: actor.actorName,
        receiverUid: String(req.userId),
        receiverName: String(req.userName || u.displayName || "Host"),
        transactionType:
          decision.newStatus === "rejected"
            ? "withdrawal_rejected_refund"
            : decision.newStatus === "paid"
              ? "withdrawal_paid"
              : "withdrawal_approved",
        diamondAmount: Number(req.amountPoints || 0),
        previousBalance: prevAvail,
        newBalance: decision.newAvailableDiamonds,
        currency: "DIAMONDS",
        status: decision.newStatus === "rejected" ? "refunded" : decision.newStatus,
        note: wdSummary,
        createdAtMillis: wdTs,
        serverTimestampValue: FieldValue.serverTimestamp(),
      })
    );
    return decision;
  });

  return { ok: true, ...outcome };
});

// --- VIRTUAL ITEMS STORE & CUSTOM FRAMES CLOUD FUNCTIONS V2 ---

exports.purchaseVirtualItemAtomic = onCall({ region: "asia-southeast1" }, async (request) => {
  const uid = await requireActiveAccount(request);
  const { itemId, optionId, idempotencyKey } = request.data || {};
  if (!itemId || !optionId) {
    throw new HttpsError("invalid-argument", "itemId and optionId are required.");
  }
  const cleanKey = String(idempotencyKey || `${uid}_${itemId}_${Date.now()}`).replace(/[^a-zA-Z0-9_-]/g, "").slice(0, 48);
  const purchaseId = `PUR-${cleanKey}`;
  const itemRef = db.collection("virtual_items").doc(String(itemId));
  const userRef = db.collection("users").doc(uid);
  const assignRef = db.collection("user_virtual_items").doc(purchaseId);
  const ledgerRef = userRef.collection("walletTransactions").doc(purchaseId);

  const outcome = await db.runTransaction(async (tx) => {
    const existingAssign = await tx.get(assignRef);
    if (existingAssign.exists) {
      return { duplicate: true, assignmentId: purchaseId, ...existingAssign.data() };
    }
    const [itemSnap, userSnap] = await Promise.all([tx.get(itemRef), tx.get(userRef)]);
    if (!itemSnap.exists) throw new HttpsError("not-found", "Virtual item not found.");
    if (!userSnap.exists) throw new HttpsError("not-found", "User wallet not found.");

    const item = itemSnap.data();
    const user = userSnap.data();
    assertNotFinanciallyRestricted(user, "store_purchase");
    const nowMs = Date.now();
    const calc = computeVirtualStorePurchase({
      item,
      optionId: String(optionId),
      userCoinsBalance: Number(user.coinsBalance || 0),
      nowMillis: nowMs,
    });
    if (!calc.ok) {
      throw new HttpsError("failed-precondition", `Purchase rejected: ${calc.reason}`);
    }

    tx.update(userRef, {
      coinsBalance: calc.coinsAfter,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.update(itemRef, {
      purchaseCount: Number(item.purchaseCount || 0) + 1,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.set(assignRef, {
      assignmentId: purchaseId,
      userId: uid,
      userLalaId: String(user.lalaId || "").slice(0, 24),
      userName: String(user.displayName || "User").slice(0, 60),
      itemId: String(item.itemId || itemSnap.id),
      itemName: String(item.name || "").slice(0, 80),
      itemType: String(item.itemType || "profile_frame"),
      category: String(item.category || "profile_frames"),
      assetUrl: String(item.assetUrl || ""),
      previewUrl: String(item.previewUrl || item.assetUrl || ""),
      fileFormat: String(item.fileFormat || "png"),
      scale: Number(item.scale || 1.24),
      source: "store_purchase",
      durationLabel: calc.durationLabel,
      durationDays: calc.durationDays,
      coinsPaid: calc.priceCoins,
      permanent: calc.permanent,
      active: true,
      equipped: false,
      revoked: false,
      assignedByUid: uid,
      assignedByName: "Virtual Store",
      assignedAtMillis: nowMs,
      expiresAtMillis: calc.expiresAtMillis,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.set(ledgerRef, {
      userId: uid,
      type: "store_purchase",
      direction: "expense",
      title: `Store: ${String(item.name || itemId)} (${calc.durationLabel})`.slice(0, 120),
      accountType: "Coins account",
      targetId: String(item.itemId || itemSnap.id),
      amount: calc.priceCoins,
      balanceAfter: calc.coinsAfter,
      status: "completed",
      createdAt: FieldValue.serverTimestamp(),
    });
    return { duplicate: false, assignmentId: purchaseId, ...calc };
  });

  return { ok: true, ...outcome };
});

exports.assignVirtualItemByCeo = onCall({ region: "asia-southeast1" }, async (request) => {
  const ceoUid = requireCeo(request);
  const {
    targetUid,
    itemId,
    durationDays = 7,
    durationLabel = "7 Days",
    isPaidAssignment = false,
    chargeCoins = 0,
    autoEquip = true,
  } = request.data || {};
  if (!targetUid || !itemId) {
    throw new HttpsError("invalid-argument", "targetUid and itemId are required.");
  }
  const nowMs = Date.now();
  const assignmentId = `ASN-${nowMs.toString(36).toUpperCase()}`;
  const itemRef = db.collection("virtual_items").doc(String(itemId));
  const userRef = db.collection("users").doc(String(targetUid));
  const pubRef = db.collection("publicProfiles").doc(String(targetUid));
  const assignRef = db.collection("user_virtual_items").doc(assignmentId);
  const auditRef = db.collection("admin_audit_logs").doc(`aal_${assignmentId}`);

  const outcome = await db.runTransaction(async (tx) => {
    const [itemSnap, userSnap, pubSnap] = await Promise.all([
      tx.get(itemRef),
      tx.get(userRef),
      tx.get(pubRef),
    ]);
    if (!itemSnap.exists) throw new HttpsError("not-found", "Virtual item not found.");
    if (!userSnap.exists) throw new HttpsError("not-found", "Target user not found.");
    const item = itemSnap.data();
    const user = userSnap.data();
    const calc = computeAdminVirtualItemAssignment({
      userCoinsBalance: Number(user.coinsBalance || 0),
      durationDays,
      isPaidAssignment,
      chargeCoins,
      nowMillis: nowMs,
    });
    if (!calc.ok) throw new HttpsError("failed-precondition", `Assignment rejected: ${calc.reason}`);

    const userPatch = { updatedAt: FieldValue.serverTimestamp() };
    const pubPatch = { updatedAt: FieldValue.serverTimestamp() };
    if (isPaidAssignment) {
      userPatch.coinsBalance = calc.coinsAfter;
    }
    if (autoEquip) {
      if (item.itemType === "profile_frame") {
        userPatch.equippedFrameId = item.itemId;
        userPatch.equippedFrameUrl = item.assetUrl;
        pubPatch.equippedFrameId = item.itemId;
        pubPatch.equippedFrameUrl = item.assetUrl;
      } else if (item.itemType === "id_frame") {
        userPatch.equippedIdFrameId = item.itemId;
        userPatch.equippedIdFrameUrl = item.assetUrl;
        pubPatch.equippedIdFrameId = item.itemId;
        pubPatch.equippedIdFrameUrl = item.assetUrl;
      } else if (item.itemType === "live_frame") {
        userPatch.equippedLiveFrameId = item.itemId;
        userPatch.equippedLiveFrameUrl = item.assetUrl;
        pubPatch.equippedLiveFrameId = item.itemId;
        pubPatch.equippedLiveFrameUrl = item.assetUrl;
      } else if (item.itemType === "entry_animation") {
        userPatch.equippedEntryEffectId = item.itemId;
        userPatch.equippedEntryEffectUrl = item.assetUrl;
        pubPatch.equippedEntryEffectId = item.itemId;
        pubPatch.equippedEntryEffectUrl = item.assetUrl;
      }
    }

    tx.set(assignRef, {
      assignmentId,
      userId: String(targetUid),
      userLalaId: String(user.lalaId || "").slice(0, 24),
      userName: String(user.displayName || "User").slice(0, 60),
      itemId: String(item.itemId || itemSnap.id),
      itemName: String(item.name || "").slice(0, 80),
      itemType: String(item.itemType || "profile_frame"),
      category: String(item.category || "profile_frames"),
      assetUrl: String(item.assetUrl || ""),
      previewUrl: String(item.previewUrl || item.assetUrl || ""),
      fileFormat: String(item.fileFormat || "png"),
      scale: Number(item.scale || 1.24),
      source: calc.source,
      durationLabel: String(durationLabel || (calc.permanent ? "Permanent" : `${calc.durationDays} Days`)).slice(0, 40),
      durationDays: calc.durationDays,
      coinsPaid: calc.coinsPaid,
      permanent: calc.permanent,
      active: true,
      equipped: Boolean(autoEquip),
      revoked: false,
      assignedByUid: ceoUid,
      assignedByName: "CEO",
      assignedAtMillis: nowMs,
      expiresAtMillis: calc.expiresAtMillis,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
    if (Object.keys(userPatch).length > 1) tx.update(userRef, userPatch);
    if (pubSnap.exists && Object.keys(pubPatch).length > 1) tx.update(pubRef, pubPatch);

    tx.set(
      auditRef,
      buildAdminAuditPayload({
        adminUid: ceoUid,
        adminName: "CEO",
        adminRole: "ceo",
        actionType: isPaidAssignment ? "virtual_item_assign_paid" : "virtual_item_assign_grant",
        affectedUserId: String(targetUid),
        targetResourceId: assignmentId,
        financialOperation: Boolean(isPaidAssignment),
        previousValue: `coins=${Number(user.coinsBalance || 0)}`,
        newValue: `item=${item.itemId}, coins=${calc.coinsAfter}, duration=${durationLabel}`,
        previousNumericValue: isPaidAssignment ? Math.floor(Number(user.coinsBalance || 0)) : undefined,
        newNumericValue: isPaidAssignment ? calc.coinsAfter : undefined,
        deltaAmount: isPaidAssignment ? -calc.coinsPaid : undefined,
        currency: isPaidAssignment ? "COINS" : undefined,
        receiptRef: assignmentId,
        summary: `Assigned ${item.name} (${item.itemId}) to ${user.displayName || targetUid} (${durationLabel})`,
      })
    );
    return { assignmentId, ...calc };
  });

  return { ok: true, ...outcome };
});

exports.expireVirtualItemsScheduled = onSchedule(
  { schedule: "every 1 hours", region: "asia-southeast1" },
  async () => {
    const nowMs = Date.now();
    const snap = await db
      .collection("user_virtual_items")
      .where("active", "==", true)
      .where("permanent", "==", false)
      .where("expiresAtMillis", "<=", nowMs)
      .limit(200)
      .get();

    const batch = db.batch();
    let count = 0;
    for (const doc of snap.docs) {
      const data = doc.data();
      if (Number(data.expiresAtMillis || 0) > 0 && Number(data.expiresAtMillis) <= nowMs) {
        batch.update(doc.ref, {
          active: false,
          equipped: false,
          updatedAt: FieldValue.serverTimestamp(),
        });
        count++;
      }
    }
    if (count > 0) await batch.commit();
  }
);

const SCALABLE_V2_OPTS = {
  region: "asia-southeast1",
  maxInstances: 100,
  concurrency: 80,
  memory: "512MiB",
};

const inMemoryRateBuckets = new Map();
function assertInstanceRateLimit(bucketKey, maxRequests, windowMs) {
  const nowMs = Date.now();
  const prev = inMemoryRateBuckets.get(bucketKey) || [];
  const check = evaluateRateLimitWindow({ timestamps: prev, nowMs, windowMs, maxRequests });
  inMemoryRateBuckets.set(bucketKey, check.prunedTimestamps);
  if (inMemoryRateBuckets.size > 10_000) {
    const firstKey = inMemoryRateBuckets.keys().next().value;
    if (firstKey) inMemoryRateBuckets.delete(firstKey);
  }
  if (!check.allowed) {
    throw new HttpsError(
      "resource-exhausted",
      `Rate limit exceeded. Retry after ${Math.ceil(check.retryAfterMs / 1000)}s.`
    );
  }
}

/**
 * 10M-SCALE ENDPOINT 1: Idempotent Transactional Profile Bootstrap for Concurrent Gmail Logins.
 * Never overwrites existing balances, roles, coins, diamonds, or agency bindings.
 */
exports.ensureUserProfileScalable = onCall(SCALABLE_V2_OPTS, async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Authentication required.");
  }
  const uid = request.auth.uid;
  assertInstanceRateLimit(`profile_boot:${uid}`, 20, 60_000);

  const token = request.auth.token || {};
  const displayName = String(
    (request.data && request.data.displayName) || token.name || "Lala Star"
  )
    .trim()
    .slice(0, 60);
  const email = String(token.email || "").trim().slice(0, 120);
  const avatarUri = String((request.data && request.data.avatarUri) || token.picture || "")
    .trim()
    .slice(0, 512);

  const userRef = db.collection("users").doc(uid);
  const pubRef = db.collection("publicProfiles").doc(uid);

  const result = await db.runTransaction(async (tx) => {
    const snap = await tx.get(userRef);
    if (snap.exists) {
      const status = String(snap.get("accountStatus") || "active").trim().toLowerCase();
      if (status === "banned" || status === "suspended") {
        throw new HttpsError(
          "permission-denied",
          status === "banned"
            ? "This account has been permanently banned."
            : "This account is currently suspended."
        );
      }
      return { created: false, lalaId: String(snap.get("lalaId") || "") };
    }
    const generatedLalaId = String(1000000 + (Math.abs(selectBannerShardIndex(uid, "id", 100) * 89999 + (Date.now() % 89999)) % 8999999));
    const isCeo = isVerifiedCeoToken(token);
    const now = FieldValue.serverTimestamp();

    tx.set(userRef, {
      userId: uid,
      lalaId: generatedLalaId,
      displayName: displayName || "Lala Star",
      email,
      avatarUri,
      countryCode: "PK",
      countryName: "Pakistan",
      bio: "",
      gender: "unspecified",
      vipTier: 0,
      wealthLevel: 1,
      charmLevel: 1,
      coinsBalance: 0,
      pointsBalance: 0,
      withdrawalDiamonds: 0,
      unconfirmedPoints: 0,
      friendsCount: 0,
      followingCount: 0,
      followersCount: 0,
      visitorsCount: 0,
      role: isCeo ? "ceo" : "user",
      accountStatus: "active",
      agentActive: false,
      agencyName: "",
      agentLevel: "NONE",
      createdAt: now,
      updatedAt: now,
    });
    tx.set(
      pubRef,
      {
        userId: uid,
        lalaId: generatedLalaId,
        displayName: displayName || "Lala Star",
        avatarUri,
        countryCode: "PK",
        countryName: "Pakistan",
        profilePrivacy: "public",
        online: true,
        followersCount: 0,
        followingCount: 0,
        friendsCount: 0,
        totalLikes: 0,
        receivedGiftsCount: 0,
        rewardPointsTotal: 0,
        updatedAt: now,
      },
      { merge: true }
    );
    return { created: true, lalaId: generatedLalaId };
  });

  return { ok: true, ...result };
});

/**
 * 10M-SCALE ENDPOINT 2: CDN-Cacheable Global Banner Delivery Feed.
 * Edge-cached (`s-maxage=300`) so millions of concurrent app launches do not hammer Firestore.
 */
exports.getActiveBannersFeed = onRequest(
  { ...SCALABLE_V2_OPTS, cors: true },
  async (req, res) => {
    if (req.method !== "GET" && req.method !== "HEAD") {
      res.status(405).json({ ok: false, error: "method_not_allowed" });
      return;
    }
    try {
      const placement = String(req.query.placement || "all").trim().toLowerCase();
      const audience = String(req.query.audience || "all").trim().toLowerCase();
      const nowMs = Date.now();

      const snap = await db
        .collection("promoBanners")
        .where("active", "==", true)
        .limit(60)
        .get();

      const banners = snap.docs
        .map((doc) => ({ id: doc.id, ...doc.data() }))
        .filter((b) => evaluateBannerEligibility(b, placement, audience, nowMs).eligible)
        .sort((a, b) => {
          const prioDiff = (Number(b.priority) || 0) - (Number(a.priority) || 0);
          if (prioDiff !== 0) return prioDiff;
          const aMs = a.updatedAt && typeof a.updatedAt.toMillis === "function" ? a.updatedAt.toMillis() : 0;
          const bMs = b.updatedAt && typeof b.updatedAt.toMillis === "function" ? b.updatedAt.toMillis() : 0;
          if (bMs !== aMs) return bMs - aMs;
          return String(a.id).localeCompare(String(b.id));
        })
        .map((b) => ({
          id: b.id,
          title: String(b.title || ""),
          subtitle: String(b.subtitle || ""),
          description: String(b.description || ""),
          placement: String(b.placement || "all"),
          placements: Array.isArray(b.placements) ? b.placements : [String(b.placement || "all")],
          actionTarget: String(b.actionTarget || ""),
          mediaType: String(b.mediaType || "image"),
          mediaUrl: String(b.mediaUrl || ""),
          thumbnailUrl: String(b.thumbnailUrl || ""),
          priority: Number(b.priority) || 0,
          targetAudience: String(b.targetAudience || "all"),
          startDate: String(b.startDate || ""),
          endDate: String(b.endDate || ""),
          autoPlay: b.autoPlay !== false,
        }));

      res.set("Cache-Control", "public, max-age=60, s-maxage=300, stale-while-revalidate=600");
      res.status(200).json({ ok: true, count: banners.length, generatedAtMillis: nowMs, banners });
    } catch (err) {
      res.status(500).json({ ok: false, error: "banner_feed_unavailable" });
    }
  }
);

/**
 * 10M-SCALE ENDPOINT 3: 20-Shard Banner Impression & Click Analytics (Zero Hot-Doc Contention).
 */
exports.recordBannerAnalyticsSharded = onCall(SCALABLE_V2_OPTS, async (request) => {
  const uid = await requireActiveAccount(request);
  assertInstanceRateLimit(`banner_evt:${uid}`, 60, 60_000);

  const bannerId = String((request.data && request.data.bannerId) || "").trim().slice(0, 80);
  const eventType = String((request.data && request.data.eventType) || "click").trim().toLowerCase();
  if (!bannerId || !["click", "impression"].includes(eventType)) {
    throw new HttpsError("invalid-argument", "Valid bannerId and eventType (click|impression) required.");
  }

  const shardIdx = selectBannerShardIndex(bannerId, uid, 20);
  const shardId = `shard_${shardIdx}`;
  const shardRef = db
    .collection("promoBanners")
    .doc(bannerId)
    .collection("analyticsShards")
    .doc(shardId);

  await shardRef.set(
    {
      clicks: FieldValue.increment(eventType === "click" ? 1 : 0),
      impressions: FieldValue.increment(eventType === "impression" ? 1 : 0),
      updatedAt: FieldValue.serverTimestamp(),
    },
    { merge: true }
  );

  return { ok: true, shardId };
});

/**
 * 10M-SCALE ENDPOINT 4: Scheduled Banner Analytics Rollup (Every 10 Minutes).
 * Safely folds 20 sharded counters back into promoBanners/{id}.impressions & .clicks.
 */
exports.rollupBannerAnalyticsScheduled = onSchedule(
  { schedule: "every 10 minutes", region: "asia-southeast1", memory: "512MiB" },
  async () => {
    const bannersSnap = await db.collection("promoBanners").limit(100).get();
    let rolledUpBanners = 0;

    for (const bannerDoc of bannersSnap.docs) {
      const shardsSnap = await bannerDoc.ref.collection("analyticsShards").limit(30).get();
      if (shardsSnap.empty) continue;

      let totalClicks = 0;
      let totalImpressions = 0;
      for (const s of shardsSnap.docs) {
        totalClicks += Math.max(0, Math.floor(Number(s.get("clicks")) || 0));
        totalImpressions += Math.max(0, Math.floor(Number(s.get("impressions")) || 0));
      }
      if (totalClicks === 0 && totalImpressions === 0) continue;

      await bannerDoc.ref.update({
        clicks: totalClicks,
        impressions: totalImpressions,
        updatedAt: FieldValue.serverTimestamp(),
      });
      rolledUpBanners += 1;
    }
    return { rolledUpBanners };
  }
);

/**
 * 10M-SCALE ENDPOINT 5: Cursor-Paginated Public User Directory (Zero Offset Full Scans).
 */
exports.listPublicDirectoryPaginated = onCall(SCALABLE_V2_OPTS, async (request) => {
  const uid = await requireActiveAccount(request);
  assertInstanceRateLimit(`dir_page:${uid}`, 45, 60_000);

  const pageSize = Math.max(1, Math.min(50, Math.floor(Number((request.data && request.data.pageSize) || 20))));
  const cursorDocId = String((request.data && request.data.cursorDocId) || "").trim().slice(0, 128);
  const countryCode = String((request.data && request.data.countryCode) || "").trim().toUpperCase().slice(0, 8);

  let query = db.collection("publicProfiles");
  if (countryCode && countryCode !== "ALL") {
    query = query.where("countryCode", "==", countryCode);
  }
  query = query.orderBy("rewardPointsTotal", "desc").limit(pageSize + 1);

  if (cursorDocId) {
    const cursorSnap = await db.collection("publicProfiles").doc(cursorDocId).get();
    if (cursorSnap.exists) {
      query = query.startAfter(cursorSnap);
    }
  }

  const snap = await query.get();
  const hasMore = snap.docs.length > pageSize;
  const pageDocs = hasMore ? snap.docs.slice(0, pageSize) : snap.docs;
  const items = pageDocs.map((d) => ({
    userId: d.id,
    lalaId: String(d.get("lalaId") || ""),
    displayName: String(d.get("displayName") || "User"),
    avatarUri: String(d.get("avatarUri") || ""),
    countryCode: String(d.get("countryCode") || ""),
    followersCount: Number(d.get("followersCount") || 0),
    rewardPointsTotal: Number(d.get("rewardPointsTotal") || 0),
    online: Boolean(d.get("online")),
  }));

  return {
    ok: true,
    items,
    nextCursorDocId: hasMore && pageDocs.length > 0 ? pageDocs[pageDocs.length - 1].id : "",
    hasMore,
  };
});

/**
 * 28. CEO FACE VERIFICATION & DUPLICATE FACE REVIEW
 * Atomic approval / permanent rejection / account suspension with full biometric index sync & immutable audit logging.
 */
exports.ceoReviewFaceVerification = onCall(SCALABLE_V2_OPTS, async (request) => {
  const actor = await requireCeoOrPermission(request, "permFaceVerification");
  const { requestId, decision, reviewNote = "" } = request.data || {};
  const cleanReqId = String(requestId || "").trim();
  if (!cleanReqId) {
    throw new HttpsError("invalid-argument", "requestId is required.");
  }
  const reqRef = db.collection("faceVerificationRequests").doc(cleanReqId);
  const nowMs = Date.now();
  const auditId = `aal_face_${cleanReqId}_${nowMs}`;
  const faceLogId = `flog_${cleanReqId}_${nowMs}`;

  const outcome = await db.runTransaction(async (tx) => {
    const reqSnap = await tx.get(reqRef);
    if (!reqSnap.exists) {
      throw new HttpsError("not-found", "Face verification request not found.");
    }
    const reqData = reqSnap.data();
    const targetUid = String(reqData.userId || "").trim();
    if (!targetUid) {
      throw new HttpsError("failed-precondition", "Request missing target userId.");
    }
    const calc = computeFaceVerificationCeoDecision({
      decision,
      currentStatus: reqData.status,
    });
    if (!calc.ok) {
      throw new HttpsError("invalid-argument", `Invalid face verification decision: ${calc.reason}`);
    }

    const userRef = db.collection("users").doc(targetUid);
    const pubRef = db.collection("publicProfiles").doc(targetUid);
    const tplRef = db.collection("faceBiometricTemplates").doc(targetUid);
    const [userSnap, pubSnap] = await Promise.all([tx.get(userRef), tx.get(pubRef)]);
    if (!userSnap.exists) {
      throw new HttpsError("not-found", "Target user profile not found.");
    }
    const userData = userSnap.data();
    const cleanNote = String(reviewNote || "").trim().slice(0, 300);

    tx.update(reqRef, {
      status: calc.requestStatus,
      reviewedByUid: actor.uid,
      reviewedByName: actor.actorName,
      reviewNote: cleanNote,
      permanentlyBlocked: calc.permanentlyBlocked,
      reviewedAtMillis: nowMs,
      reviewedAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    const userPatch = {
      faceVerificationStatus: calc.userFaceStatus,
      blueTickVerified: calc.blueTickVerified,
      verifiedBadge: calc.blueTickVerified,
      faceVerifiedAtMillis: calc.blueTickVerified ? nowMs : Number(userData.faceVerifiedAtMillis || 0),
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (calc.suspendAccount) {
      userPatch.accountStatus = "suspended";
      userPatch.status = "suspended";
      userPatch.suspensionReason = cleanNote || "Suspended during face verification review";
    }
    tx.update(userRef, userPatch);

    if (pubSnap.exists) {
      tx.update(pubRef, {
        faceVerificationStatus: calc.userFaceStatus,
        blueTickVerified: calc.blueTickVerified,
        verifiedBadge: calc.blueTickVerified,
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    const embeddingHash = String(reqData.embeddingHash || "").trim();
    const bucketKey = String(reqData.lshBucketKey || reqData.bucketKey || "").trim();
    if (calc.requestStatus === "approved") {
      tx.set(
        tplRef,
        {
          userId: targetUid,
          lalaId: String(userData.lalaId || ""),
          displayName: String(userData.displayName || "User"),
          status: "verified",
          embeddingHash,
          lshBucketKey: bucketKey,
          approvedByUid: actor.uid,
          updatedAtMillis: nowMs,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
      if (embeddingHash) {
        tx.set(
          db.collection("faceBiometricIndex").doc(embeddingHash.slice(0, 96)),
          {
            embeddingHash,
            ownerUid: targetUid,
            ownerLalaId: String(userData.lalaId || ""),
            status: "verified",
            blocked: false,
            updatedAtMillis: nowMs,
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      }
    } else if (calc.permanentlyBlocked && embeddingHash) {
      tx.set(
        db.collection("faceBiometricIndex").doc(embeddingHash.slice(0, 96)),
        {
          embeddingHash,
          ownerUid: targetUid,
          status: "blocked",
          blocked: true,
          blockedByUid: actor.uid,
          blockReason: cleanNote || "Rejected and permanently blocked by CEO",
          updatedAtMillis: nowMs,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    }

    tx.set(db.collection("faceVerificationLogs").doc(faceLogId), {
      logId: faceLogId,
      requestId: cleanReqId,
      userId: targetUid,
      userName: String(userData.displayName || reqData.userName || "User").slice(0, 60),
      userLalaId: String(userData.lalaId || reqData.userLalaId || ""),
      action: `ceo_${String(decision).toLowerCase()}`,
      previousStatus: calc.previousStatus,
      newStatus: calc.userFaceStatus,
      blueTickGranted: calc.blueTickVerified,
      actorUid: actor.uid,
      actorName: actor.actorName,
      note: cleanNote,
      createdAtMillis: nowMs,
      createdAt: FieldValue.serverTimestamp(),
    });

    tx.set(
      db.collection("admin_audit_logs").doc(auditId),
      buildAdminAuditPayload({
        adminUid: actor.uid,
        adminName: actor.actorName,
        adminRole: actor.isCeo ? "ceo" : "admin",
        actionType: `face_verification_${calc.requestStatus}`,
        affectedUserId: targetUid,
        targetResourceId: cleanReqId,
        financialOperation: false,
        previousValue: `faceStatus=${calc.previousStatus}`,
        newValue: `faceStatus=${calc.userFaceStatus}, blueTick=${calc.blueTickVerified}, suspended=${calc.suspendAccount}`,
        summary: `Face verification ${cleanReqId} -> ${calc.userFaceStatus} (${cleanNote || "CEO review"})`,
      })
    );

    return {
      targetUid,
      requestStatus: calc.requestStatus,
      userFaceStatus: calc.userFaceStatus,
      blueTickVerified: calc.blueTickVerified,
      suspendAccount: calc.suspendAccount,
    };
  });

  if (outcome.suspendAccount) {
    try {
      await admin.auth().revokeRefreshTokens(outcome.targetUid);
    } catch (_err) {
      // Non-fatal if user has no Auth record in test environments
    }
  }

  return { ok: true, ...outcome };
});

/**
 * 29. CEO USER ACCOUNT MODERATION & ROLE UPDATE (Ban / Suspend / Mute / Reactivate + Token Revocation)
 */
exports.ceoSetUserAccountStatus = onCall(SCALABLE_V2_OPTS, async (request) => {
  const actor = await requireCeoOrPermission(request, "permUserManagement");
  const { targetUid, status = "active", role = null, reason = "" } = request.data || {};
  const cleanTarget = String(targetUid || "").trim();
  if (!cleanTarget) {
    throw new HttpsError("invalid-argument", "targetUid is required.");
  }

  const userRef = db.collection("users").doc(cleanTarget);
  const pubRef = db.collection("publicProfiles").doc(cleanTarget);
  const nowMs = Date.now();
  const auditId = `aal_mod_${cleanTarget}_${nowMs}`;

  const outcome = await db.runTransaction(async (tx) => {
    const [userSnap, pubSnap] = await Promise.all([tx.get(userRef), tx.get(pubRef)]);
    if (!userSnap.exists) {
      throw new HttpsError("not-found", "Target user not found.");
    }
    const prev = userSnap.data();
    const check = validateUserAccountModeration({
      targetUid: cleanTarget,
      actorUid: actor.uid,
      targetEmail: prev.email || "",
      newStatus: status,
      newRole: role,
    });
    if (!check.ok) {
      throw new HttpsError("permission-denied", `Account moderation blocked: ${check.reason}`);
    }

    const cleanReason = String(reason || "").trim().slice(0, 240);
    const patch = {
      accountStatus: check.status,
      status: check.status,
      moderationReason: cleanReason,
      moderatedByUid: actor.uid,
      moderatedAtMillis: nowMs,
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (check.role) {
      patch.role = check.role;
    }
    tx.update(userRef, patch);

    if (pubSnap.exists) {
      const pubPatch = {
        accountStatus: check.status,
        online: check.status === "banned" || check.status === "suspended" ? false : Boolean(pubSnap.data().online),
        updatedAt: FieldValue.serverTimestamp(),
      };
      if (check.role) pubPatch.role = check.role;
      tx.update(pubRef, pubPatch);
    }

    const summary = `User ${prev.displayName || cleanTarget} status=${check.status}${check.role ? ` role=${check.role}` : ""} (${cleanReason || "CEO action"})`;
    tx.set(
      db.collection("admin_audit_logs").doc(auditId),
      buildAdminAuditPayload({
        adminUid: actor.uid,
        adminName: actor.actorName,
        adminRole: actor.isCeo ? "ceo" : "admin",
        actionType: `account_${check.status}`,
        affectedUserId: cleanTarget,
        targetResourceId: cleanTarget,
        financialOperation: false,
        previousValue: `status=${prev.accountStatus || prev.status || "active"}, role=${prev.role || "user"}`,
        newValue: `status=${check.status}, role=${check.role || prev.role || "user"}`,
        summary,
      })
    );
    tx.set(db.collection("auditLogs").doc(`mod_${cleanTarget}_${nowMs}`), {
      actorUid: actor.uid,
      actorName: actor.actorName,
      actorRole: actor.isCeo ? "ceo" : "admin",
      actionType: `account_${check.status}`,
      targetCollection: "users",
      targetId: cleanTarget,
      details: summary,
      createdAt: FieldValue.serverTimestamp(),
    });

    return {
      targetUid: cleanTarget,
      status: check.status,
      role: check.role || String(prev.role || "user"),
      shouldRevokeTokens: check.shouldRevokeTokens,
    };
  });

  if (outcome.shouldRevokeTokens) {
    try {
      await admin.auth().revokeRefreshTokens(cleanTarget);
    } catch (_err) {
      // Auth record might not exist for synthetic UIDs
    }
  }

  return { ok: true, ...outcome };
});

/**
 * 30. CEO BLUE TICK VERIFICATION OVERRIDE
 */
exports.ceoSetBlueTickStatus = onCall(SCALABLE_V2_OPTS, async (request) => {
  const actor = await requireCeoOrPermission(request, "permFaceVerification");
  const { targetUid, enabled, reason = "" } = request.data || {};
  const cleanTarget = String(targetUid || "").trim();
  if (!cleanTarget) {
    throw new HttpsError("invalid-argument", "targetUid is required.");
  }
  const grant = Boolean(enabled);
  const nowMs = Date.now();
  const userRef = db.collection("users").doc(cleanTarget);
  const pubRef = db.collection("publicProfiles").doc(cleanTarget);

  await db.runTransaction(async (tx) => {
    const [userSnap, pubSnap] = await Promise.all([tx.get(userRef), tx.get(pubRef)]);
    if (!userSnap.exists) throw new HttpsError("not-found", "Target user not found.");
    const u = userSnap.data();
    const cleanReason = String(reason || "").trim().slice(0, 240);
    const nextFaceStatus = grant
      ? "verified"
      : String(u.faceVerificationStatus || "unverified") === "verified"
        ? "revoked"
        : String(u.faceVerificationStatus || "unverified");

    tx.update(userRef, {
      blueTickVerified: grant,
      verifiedBadge: grant,
      faceVerificationStatus: nextFaceStatus,
      updatedAt: FieldValue.serverTimestamp(),
    });
    if (pubSnap.exists) {
      tx.update(pubRef, {
        blueTickVerified: grant,
        verifiedBadge: grant,
        faceVerificationStatus: nextFaceStatus,
        updatedAt: FieldValue.serverTimestamp(),
      });
    }
    tx.set(db.collection("faceVerificationLogs").doc(`bt_${cleanTarget}_${nowMs}`), {
      logId: `bt_${cleanTarget}_${nowMs}`,
      requestId: "",
      userId: cleanTarget,
      userName: String(u.displayName || "User").slice(0, 60),
      userLalaId: String(u.lalaId || ""),
      action: grant ? "ceo_blue_tick_grant" : "ceo_blue_tick_revoke",
      previousStatus: String(u.faceVerificationStatus || "unverified"),
      newStatus: nextFaceStatus,
      blueTickGranted: grant,
      actorUid: actor.uid,
      actorName: actor.actorName,
      note: cleanReason || (grant ? "Blue Tick granted by CEO" : "Blue Tick revoked by CEO"),
      createdAtMillis: nowMs,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      db.collection("admin_audit_logs").doc(`aal_bt_${cleanTarget}_${nowMs}`),
      buildAdminAuditPayload({
        adminUid: actor.uid,
        adminName: actor.actorName,
        adminRole: actor.isCeo ? "ceo" : "admin",
        actionType: grant ? "blue_tick_grant" : "blue_tick_revoke",
        affectedUserId: cleanTarget,
        targetResourceId: cleanTarget,
        financialOperation: false,
        previousValue: `blueTick=${Boolean(u.blueTickVerified)}`,
        newValue: `blueTick=${grant}`,
        summary: `${grant ? "Granted" : "Revoked"} Blue Tick for ${u.displayName || cleanTarget} (${cleanReason || "CEO override"})`,
      })
    );
  });

  return { ok: true, targetUid: cleanTarget, blueTickVerified: grant };
});

/**
 * 31. CEO SYSTEM BROADCAST NOTIFICATION & OFFICIAL ANNOUNCEMENT
 */
exports.ceoBroadcastSystemNotification = onCall(SCALABLE_V2_OPTS, async (request) => {
  const actor = await requireCeoOrPermission(request, "permBroadcastNotifications");
  const {
    title,
    message,
    audience = "all",
    priority = "high",
    targetUid = "",
    pinned = false,
  } = request.data || {};
  const cleanTitle = String(title || "").trim().slice(0, 120);
  const cleanMsg = String(message || "").trim().slice(0, 1200);
  if (!cleanTitle || !cleanMsg) {
    throw new HttpsError("invalid-argument", "Title and message are required.");
  }
  const nowMs = Date.now();
  const annId = `ann_${nowMs.toString(36)}_${Math.random().toString(36).slice(2, 6)}`;
  const batch = db.batch();

  batch.set(db.collection("officialAnnouncements").doc(annId), {
    id: annId,
    title: cleanTitle,
    body: cleanMsg,
    message: cleanMsg,
    audience: String(audience || "all").trim().toLowerCase().slice(0, 32),
    priority: String(priority || "high").trim().toLowerCase().slice(0, 24),
    pinned: Boolean(pinned),
    active: true,
    createdByUid: actor.uid,
    createdByName: actor.actorName,
    createdAtMillis: nowMs,
    createdAt: FieldValue.serverTimestamp(),
    updatedAt: FieldValue.serverTimestamp(),
  });

  const cleanTargetUid = String(targetUid || "").trim();
  if (cleanTargetUid) {
    batch.set(db.collection("notifications").doc(`notif_${annId}`), {
      userId: cleanTargetUid,
      title: cleanTitle,
      body: cleanMsg,
      type: "system_broadcast",
      read: false,
      senderUid: actor.uid,
      senderName: actor.actorName,
      createdAtMillis: nowMs,
      createdAt: FieldValue.serverTimestamp(),
    });
  }

  batch.set(
    db.collection("admin_audit_logs").doc(`aal_${annId}`),
    buildAdminAuditPayload({
      adminUid: actor.uid,
      adminName: actor.actorName,
      adminRole: actor.isCeo ? "ceo" : "admin",
      actionType: "system_broadcast",
      affectedUserId: cleanTargetUid,
      targetResourceId: annId,
      financialOperation: false,
      previousValue: "",
      newValue: `audience=${audience}, priority=${priority}`,
      summary: `Broadcast "${cleanTitle}" to ${cleanTargetUid || audience}`,
    })
  );

  await batch.commit();
  return { ok: true, announcementId: annId };
});

/**
 * 32. CEO STAFF ROLE & 14-PERMISSION RBAC MATRIX UPDATE (Verified CEO ONLY)
 */
exports.ceoUpdateStaffRolePermissions = onCall(SCALABLE_V2_OPTS, async (request) => {
  const ceoUid = requireCeo(request);
  const {
    targetUid,
    roleTitle = "Admin Manager",
    role = "admin",
    active = true,
    permissions = {},
  } = request.data || {};
  const cleanTarget = String(targetUid || "").trim();
  if (!cleanTarget || cleanTarget === ceoUid) {
    throw new HttpsError("invalid-argument", "Valid non-CEO targetUid is required.");
  }

  const normalizedPerms = sanitizeStaffPermissionMatrix(permissions);
  const nowMs = Date.now();
  const userRef = db.collection("users").doc(cleanTarget);
  const staffRef = db.collection("staffRoles").doc(cleanTarget);

  await db.runTransaction(async (tx) => {
    const [userSnap, staffSnap] = await Promise.all([tx.get(userRef), tx.get(staffRef)]);
    if (!userSnap.exists) throw new HttpsError("not-found", "Target user not found.");
    const u = userSnap.data();
    const allowedRoles = [
      "admin",
      "sub_admin",
      "bd_manager",
      "moderator",
      "finance_manager",
      "agency_manager",
      "support",
      "user",
    ];
    const safeRole = allowedRoles.includes(String(role).toLowerCase())
      ? String(role).toLowerCase()
      : "admin";
    const enabledCount = Object.values(normalizedPerms).filter(Boolean).length;
    const finalActive = Boolean(active) && safeRole !== "user" && enabledCount > 0;

    // Mirror both canonical 14-toggle keys AND legacy Firestore Rules aliases so every rule enforces cleanly
    const ruleCompatibleAliases = {
      permAgencyManagement: Boolean(normalizedPerms.permHostAgencyManagement || normalizedPerms.permAgentManagement),
      permHostManagement: Boolean(normalizedPerms.permHostAgencyManagement),
      permLiveRoomManagement: Boolean(normalizedPerms.permUserManagement || normalizedPerms.permBannerManagement),
      permModeration: Boolean(normalizedPerms.permUserManagement || normalizedPerms.permFaceVerification),
      permLiveBoost: Boolean(normalizedPerms.permBannerManagement),
      permRewardsManagement: Boolean(normalizedPerms.permCommissionManagement || normalizedPerms.permGiftManagement),
      permReports: Boolean(normalizedPerms.permReportsAnalytics || normalizedPerms.permAuditLogs),
      permAdminCreation: false,
      permPermissionManagement: false,
      displayName: String(u.displayName || "Staff").slice(0, 60),
      email: String(u.email || "").slice(0, 120),
      coinAdjustLimit: normalizedPerms.permCoinManagement ? 10000000 : 0,
      assignedByUid: ceoUid,
    };

    tx.set(
      staffRef,
      {
        userId: cleanTarget,
        userName: String(u.displayName || "Staff"),
        userEmail: String(u.email || ""),
        lalaId: String(u.lalaId || ""),
        roleTitle: String(roleTitle || "Admin Manager").trim().slice(0, 60),
        role: finalActive ? safeRole : "user",
        active: finalActive,
        ...normalizedPerms,
        ...ruleCompatibleAliases,
        updatedByUid: ceoUid,
        updatedAtMillis: nowMs,
        createdAt: staffSnap.exists && staffSnap.data().createdAt ? staffSnap.data().createdAt : FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    tx.update(userRef, {
      role: finalActive ? safeRole : "user",
      updatedAt: FieldValue.serverTimestamp(),
    });
    const auditPayload = buildAdminAuditPayload({
      adminUid: ceoUid,
      adminName: "CEO",
      adminRole: "ceo",
      actionType: "staff_rbac_update",
      affectedUserId: cleanTarget,
      targetResourceId: cleanTarget,
      financialOperation: false,
      previousValue: staffSnap.exists ? `active=${Boolean(staffSnap.data().active)}` : "none",
      newValue: `active=${finalActive}, role=${finalActive ? safeRole : "user"}, enabledPerms=${enabledCount}`,
      summary: finalActive
        ? `Granted ${roleTitle || safeRole} access to ${u.displayName || cleanTarget} (${enabledCount}/14 permissions)`
        : `Revoked staff access for ${u.displayName || cleanTarget}`,
    });
    tx.set(db.collection("admin_audit_logs").doc(`aal_rbac_${cleanTarget}_${nowMs}`), auditPayload);
    tx.set(db.collection("permission_audit_logs").doc(`pal_${cleanTarget}_${nowMs}`), auditPayload);
  });

  return { ok: true, targetUid: cleanTarget, active: Boolean(active), permissions: normalizedPerms };
});

/**
 * 33. CEO AGENCY & AGENT V1/V2 PRIVILEGE MANAGEMENT
 */
exports.ceoManageAgencyAndPrivilege = onCall(SCALABLE_V2_OPTS, async (request) => {
  const actor = await requireCeoOrPermission(request, "permAgentManagement");
  const {
    agentUid,
    agencyName,
    status,
    agentPrivilegeActive,
    canCreateSubAgency,
    canManageSubAgencies,
    canTransferAgencies,
    commissionRate,
    agentRank,
    parentAgentUid,
    reason = "",
  } = request.data || {};
  const cleanUid = String(agentUid || "").trim();
  if (!cleanUid) {
    throw new HttpsError("invalid-argument", "agentUid is required.");
  }

  const agentRef = db.collection("agents").doc(cleanUid);
  const userRef = db.collection("users").doc(cleanUid);
  const nowMs = Date.now();

  await db.runTransaction(async (tx) => {
    const [agentSnap, userSnap] = await Promise.all([tx.get(agentRef), tx.get(userRef)]);
    if (!agentSnap.exists && !userSnap.exists) {
      throw new HttpsError("not-found", "Agent or user not found.");
    }
    const prev = agentSnap.exists ? agentSnap.data() : {};
    const nextStatus = status ? String(status).trim().toLowerCase() : String(prev.status || "approved");
    const nextPrivilege =
      agentPrivilegeActive !== undefined ? Boolean(agentPrivilegeActive) : Boolean(prev.agentPrivilegeActive);
    const safeRate =
      commissionRate !== undefined
        ? Math.max(0, Math.min(50, Number(commissionRate) || 0))
        : Number(prev.commissionRate || 10);

    const patch = {
      agentUid: cleanUid,
      agencyName: String(agencyName || prev.agencyName || (userSnap.exists ? userSnap.data().displayName : "Agency")).slice(0, 80),
      status: nextStatus,
      enabled: nextStatus === "approved",
      agentPrivilegeActive: nextPrivilege,
      agentPrivilegeStatus: nextPrivilege ? "active" : "revoked",
      canCreateSubAgency:
        canCreateSubAgency !== undefined ? Boolean(canCreateSubAgency) : Boolean(prev.canCreateSubAgency),
      canManageSubAgencies:
        canManageSubAgencies !== undefined ? Boolean(canManageSubAgencies) : Boolean(prev.canManageSubAgencies),
      canTransferAgencies:
        canTransferAgencies !== undefined ? Boolean(canTransferAgencies) : Boolean(prev.canTransferAgencies),
      commissionRate: safeRate,
      agentRank: String(agentRank || prev.agentRank || "C").trim().toUpperCase().slice(0, 8),
      updatedAt: FieldValue.serverTimestamp(),
    };
    if (parentAgentUid !== undefined) {
      patch.parentAgentUid = String(parentAgentUid || "").trim();
      patch.agencyType = patch.parentAgentUid ? "sub_agency" : "main_agency";
    }
    tx.set(agentRef, patch, { merge: true });

    if (userSnap.exists) {
      tx.update(userRef, {
        agentActive: nextStatus === "approved",
        agencyName: patch.agencyName,
        agencyBadge: nextStatus === "approved",
        role: nextStatus === "approved" && userSnap.data().role === "user" ? "agent" : userSnap.data().role,
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    const summary = `Agency ${patch.agencyName} (${cleanUid}) status=${nextStatus}, privilege=${nextPrivilege}, rate=${safeRate}% (${String(reason).slice(0, 120)})`;
    tx.set(db.collection("ceoAdminAuditLogs").doc(`ag_${cleanUid}_${nowMs}`), {
      actorUid: actor.uid,
      actorName: actor.actorName,
      actionType: "agency_privilege_update",
      targetUid: cleanUid,
      details: summary,
      createdAtMillis: nowMs,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      db.collection("admin_audit_logs").doc(`aal_ag_${cleanUid}_${nowMs}`),
      buildAdminAuditPayload({
        adminUid: actor.uid,
        adminName: actor.actorName,
        adminRole: actor.isCeo ? "ceo" : "admin",
        actionType: "agency_privilege_update",
        affectedUserId: cleanUid,
        targetResourceId: cleanUid,
        financialOperation: false,
        previousValue: `status=${prev.status || "none"}, rate=${prev.commissionRate || 0}%`,
        newValue: `status=${nextStatus}, privilege=${nextPrivilege}, rate=${safeRate}%`,
        summary,
      })
    );
  });

  return { ok: true, agentUid: cleanUid };
});

/**
 * 34. CEO EXECUTIVE REAL-TIME ANALYTICS AGGREGATOR
 */
exports.ceoGetExecutiveAnalytics = onCall(SCALABLE_V2_OPTS, async (request) => {
  await requireCeoOrPermission(request, "permReportsAnalytics");
  const range = String((request.data && request.data.range) || "all").trim().toLowerCase();
  const nowMs = Date.now();
  const cutoffMs =
    range === "day"
      ? nowMs - 86_400_000
      : range === "week"
        ? nowMs - 7 * 86_400_000
        : range === "month"
          ? nowMs - 30 * 86_400_000
          : 0;

  const [
    usersSnap,
    agentsSnap,
    hostsSnap,
    roomsSnap,
    giftsSnap,
    withdrawalsSnap,
    faceSnap,
    bannersSnap,
    itemsSnap,
    rechargesSnap,
  ] = await Promise.all([
    db.collection("users").limit(2000).get(),
    db.collection("agents").limit(500).get(),
    db.collection("hosts").limit(500).get(),
    db.collection("liveRooms").where("status", "==", "live").limit(200).get(),
    db.collection("giftTransactions").limit(1000).get(),
    db.collection("withdrawalRequests").limit(500).get(),
    db.collection("faceVerificationRequests").limit(500).get(),
    db.collection("promoBanners").limit(200).get(),
    db.collection("virtual_items").limit(300).get(),
    db.collection("coinRecharges").limit(500).get(),
  ]);

  let totalCoinsInCirculation = 0;
  let totalDiamondsInCirculation = 0;
  let verifiedBlueTicks = 0;
  let bannedOrSuspendedUsers = 0;
  let activeCoinSellers = 0;
  usersSnap.forEach((d) => {
    const u = d.data();
    totalCoinsInCirculation += Math.max(0, Number(u.coinsBalance || 0));
    totalDiamondsInCirculation += Math.max(0, Number(u.withdrawalDiamonds ?? u.rewardPointsBalance ?? 0));
    if (u.blueTickVerified === true) verifiedBlueTicks += 1;
    const st = String(u.accountStatus || u.status || "active").toLowerCase();
    if (st === "banned" || st === "suspended") bannedOrSuspendedUsers += 1;
    if (u.coinSellerActive === true) activeCoinSellers += 1;
  });

  let giftVolumeCoins = 0;
  let giftPlatformRevenueCoins = 0;
  let giftCount = 0;
  giftsSnap.forEach((d) => {
    const g = d.data();
    const ts = Number(g.createdAtMillis || (g.createdAt && typeof g.createdAt.toMillis === "function" ? g.createdAt.toMillis() : 0));
    if (cutoffMs > 0 && ts > 0 && ts < cutoffMs) return;
    giftCount += 1;
    giftVolumeCoins += Math.max(0, Number(g.coinsSpent || 0));
    giftPlatformRevenueCoins += Math.max(0, Number(g.platformShareCoins || 0));
  });

  let pendingWithdrawals = 0;
  let pendingWithdrawalDiamonds = 0;
  let paidWithdrawalDiamonds = 0;
  withdrawalsSnap.forEach((d) => {
    const w = d.data();
    const st = String(w.status || "pending").toLowerCase();
    const amt = Math.max(0, Number(w.amountPoints || 0));
    if (st === "pending" || st === "approved") {
      pendingWithdrawals += 1;
      pendingWithdrawalDiamonds += amt;
    } else if (st === "paid") {
      paidWithdrawalDiamonds += amt;
    }
  });

  let pendingFaceRequests = 0;
  let duplicateFaceAlerts = 0;
  faceSnap.forEach((d) => {
    const f = d.data();
    if (String(f.status || "pending").toLowerCase() === "pending") pendingFaceRequests += 1;
    if (f.duplicateDetected === true || String(f.requestType || "").toLowerCase().includes("duplicate")) {
      duplicateFaceAlerts += 1;
    }
  });

  let totalRechargeCoins = 0;
  let pendingRecharges = 0;
  rechargesSnap.forEach((d) => {
    const r = d.data();
    const st = String(r.status || "pending").toLowerCase();
    if (st === "pending") pendingRecharges += 1;
    if (st === "approved" || st === "completed") totalRechargeCoins += Math.max(0, Number(r.coins || r.amountCoins || 0));
  });

  return {
    ok: true,
    range,
    generatedAtMillis: nowMs,
    metrics: {
      totalUsers: usersSnap.size,
      verifiedBlueTicks,
      bannedOrSuspendedUsers,
      activeCoinSellers,
      totalAgencies: agentsSnap.size,
      totalHosts: hostsSnap.size,
      liveRoomsCount: roomsSnap.size,
      totalCoinsInCirculation,
      totalDiamondsInCirculation,
      giftCount,
      giftVolumeCoins,
      giftPlatformRevenueCoins,
      pendingWithdrawals,
      pendingWithdrawalDiamonds,
      paidWithdrawalDiamonds,
      pendingFaceRequests,
      duplicateFaceAlerts,
      activeBanners: bannersSnap.docs.filter((d) => d.data().active === true).length,
      virtualStoreItems: itemsSnap.size,
      totalRechargeCoins,
      pendingRecharges,
    },
  };
});

// ============================================================================
// PHASE 1: REAL-TIME FIREBASE CLOUD MESSAGING (FCM) PUSH NOTIFICATION TRIGGERS
// ============================================================================

async function collectUserFcmTokenRecords(userIds) {
  const uniqueUids = Array.from(new Set((userIds || []).map((u) => String(u || "").trim()).filter(Boolean)));
  const tokenRefsByToken = new Map();
  const tokens = [];

  // Bounded parallel reads (chunks of 20 users) to avoid exhausting Firestore concurrency
  for (let i = 0; i < uniqueUids.length; i += 20) {
    const slice = uniqueUids.slice(i, i + 20);
    const snaps = await Promise.all(
      slice.map((uid) =>
        db
          .collection("users")
          .doc(uid)
          .collection("fcmTokens")
          .where("active", "==", true)
          .get()
          .catch(() => null)
      )
    );
    snaps.forEach((snap) => {
      if (!snap || snap.empty) return;
      snap.forEach((doc) => {
        const data = doc.data() || {};
        if (data.notificationsEnabled === false) return;
        const tok = String(data.token || "").trim();
        if (tok.length >= 20) {
          tokens.push(tok);
          tokenRefsByToken.set(tok, doc.ref);
        }
      });
    });
  }

  return { tokens, tokenRefsByToken };
}

async function dispatchFcmToUsers(userIds, payload) {
  const { tokens, tokenRefsByToken } = await collectUserFcmTokenRecords(userIds);
  const batches = chunkTokens(tokens);
  if (batches.length === 0) return { sent: 0, pruned: 0 };

  const messaging = admin.messaging();
  let sent = 0;
  let pruned = 0;

  for (const tokenBatch of batches) {
    const multicast = buildFcmMulticastMessage(tokenBatch, payload);
    const response = await messaging.sendEachForMulticast(multicast);
    sent += response.successCount || 0;

    const staleTokens = extractInvalidTokens(tokenBatch, response);
    if (staleTokens.length > 0) {
      const cleanupBatch = db.batch();
      staleTokens.forEach((badToken) => {
        const ref = tokenRefsByToken.get(badToken);
        if (ref) cleanupBatch.delete(ref);
      });
      await cleanupBatch.commit().catch(() => null);
      pruned += staleTokens.length;
    }
  }

  return { sent, pruned };
}

/**
 * FCM 1: Direct & Group Chat Message Push Notification
 */
exports.pushOnDirectMessageCreated = onDocumentCreated(
  {
    document: "conversations/{convId}/messages/{msgId}",
    database: DATABASE_ID,
    region: "asia-southeast1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const msg = snap.data() || {};
    const msgType = String(msg.msgType || "text").trim().toLowerCase();
    if (msgType === "system" || msgType === "system_message" || msgType === "system_notice") return;
    const senderUid = String(msg.senderUid || "").trim();
    if (!senderUid || senderUid === "system") return;
    const participants = Array.isArray(msg.participantUids) ? msg.participantUids : [];
    const recipients = participants.filter((uid) => String(uid || "").trim() && uid !== senderUid);
    if (recipients.length === 0) return;

    const payload = buildMessagePushPayload({
      convId: event.params.convId,
      msgId: event.params.msgId,
      message: msg,
    });
    await dispatchFcmToUsers(recipients, payload);
  }
);

/**
 * FCM 2: High-Priority Incoming Audio/Video Call Push Notification (data-only)
 */
exports.pushOnCallSessionCreated = onDocumentCreated(
  {
    document: "callSessions/{callId}",
    database: DATABASE_ID,
    region: "asia-southeast1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const call = snap.data() || {};
    const calleeUid = String(call.calleeUid || "").trim();
    const status = String(call.status || "ringing").toLowerCase();
    if (!calleeUid || status !== "ringing") return;

    const payload = buildCallPushPayload({
      callId: event.params.callId,
      call,
    });
    await dispatchFcmToUsers([calleeUid], payload);
  }
);

/**
 * FCM 3: Luxury Gift & Diamond Earnings Push Notification
 */
exports.pushOnGiftTransactionCreated = onDocumentCreated(
  {
    document: "giftTransactions/{txId}",
    database: DATABASE_ID,
    region: "asia-southeast1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const gift = snap.data() || {};
    const receiverUid = String(gift.receiverUid || "").trim();
    const senderUid = String(gift.senderUid || "").trim();
    if (!receiverUid || receiverUid === senderUid) return;

    const payload = buildGiftPushPayload({
      txId: event.params.txId,
      gift,
    });
    await dispatchFcmToUsers([receiverUid], payload);
  }
);

/**
 * FCM 4: Host Went Live Follower Alert Push Notification
 */
exports.pushOnLiveRoomCreated = onDocumentCreated(
  {
    document: "liveRooms/{roomId}",
    database: DATABASE_ID,
    region: "asia-southeast1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const room = snap.data() || {};
    if (room.privateRoom === true || String(room.status || "").toLowerCase() !== "live") return;
    const hostUid = String(room.hostUid || "").trim();
    if (!hostUid) return;

    const followersSnap = await db
      .collection("follows")
      .where("targetUid", "==", hostUid)
      .limit(2000)
      .get()
      .catch(() => null);

    if (!followersSnap || followersSnap.empty) return;
    const followerUids = [];
    followersSnap.forEach((doc) => {
      const fUid = String(doc.get("followerUid") || "").trim();
      if (fUid && fUid !== hostUid) followerUids.push(fUid);
    });
    if (followerUids.length === 0) return;

    const payload = buildHostLivePushPayload({
      roomId: event.params.roomId,
      room,
    });
    await dispatchFcmToUsers(followerUids, payload);
  }
);

/**
 * FCM 5: System / Official / CEO Broadcast Notification Push
 */
exports.pushOnUserNotificationCreated = onDocumentCreated(
  {
    document: "users/{userId}/notifications/{notifId}",
    database: DATABASE_ID,
    region: "asia-southeast1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const notif = snap.data() || {};
    const userId = String(event.params.userId || "").trim();
    if (!userId || notif.read === true) return;

    const payload = buildSystemPushPayload({
      notifId: event.params.notifId,
      notif,
    });
    await dispatchFcmToUsers([userId], payload);
  }
);

/**
 * FCM 6: New Follower Push Notification
 */
exports.pushOnFollowCreated = onDocumentCreated(
  {
    document: "follows/{edgeId}",
    database: DATABASE_ID,
    region: "asia-southeast1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const follow = snap.data() || {};
    const targetUid = String(follow.targetUid || "").trim();
    const followerUid = String(follow.followerUid || "").trim();
    if (!targetUid || targetUid === followerUid) return;

    const payload = buildFollowerPushPayload({
      edgeId: event.params.edgeId,
      follow,
    });
    await dispatchFcmToUsers([targetUid], payload);
  }
);

/**
 * FCM 7: Audio Room Seat Invitation Push Notification
 */
exports.pushOnSeatInvitationCreated = onDocumentCreated(
  {
    document: "liveRooms/{roomId}/seatInvitations/{inviteId}",
    database: DATABASE_ID,
    region: "asia-southeast1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const invite = snap.data() || {};
    const targetUid = String(invite.targetUid || "").trim();
    const hostUid = String(invite.hostUid || "").trim();
    if (!targetUid || targetUid === hostUid || String(invite.status || "pending") !== "pending") return;

    const payload = buildSeatInvitePushPayload({
      roomId: event.params.roomId,
      inviteId: event.params.inviteId,
      invite,
    });
    await dispatchFcmToUsers([targetUid], payload);
  }
);

/**
 * FCM 8: VIP Membership Activation / Update Push Notification
 */
exports.pushOnVipMembershipWritten = onDocumentCreated(
  {
    document: "vipHistory/{histId}",
    database: DATABASE_ID,
    region: "asia-southeast1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const hist = snap.data() || {};
    const userId = String(hist.userId || "").trim();
    if (!userId) return;

    const payload = buildVipPushPayload({
      userId,
      membership: { tier: hist.tier || 0, tierName: `VIP ${hist.tier || 0}` },
    });
    await dispatchFcmToUsers([userId], payload);
  }
);

/**
 * FCM 9: Official Admin Announcement Broadcast Push Notification
 */
exports.pushOnOfficialAnnouncementCreated = onDocumentCreated(
  {
    document: "officialAnnouncements/{annId}",
    database: DATABASE_ID,
    region: "asia-southeast1",
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const ann = snap.data() || {};
    if (ann.active === false) return;

    const usersSnap = await db.collection("users").limit(2000).get().catch(() => null);
    if (!usersSnap || usersSnap.empty) return;
    const targetUids = usersSnap.docs.map((d) => d.id).filter(Boolean);
    if (targetUids.length === 0) return;

    const payload = buildAdminAnnouncementPushPayload({
      annId: event.params.annId,
      announcement: ann,
    });
    await dispatchFcmToUsers(targetUids, payload);
  }
);

// ============================================================================
// LALA LIVE COMPLETE PLATFORM POLICY SYSTEM — SERVER-AUTHORITATIVE CALLABLES
// ============================================================================

async function loadActivePolicyDoc() {
  const snap = await db.collection("platform_policy_configs").doc("active").get();
  return snap.exists ? snap.data() || {} : {};
}

/**
 * POLICY 1: CEO-only versioned Policy Publisher (Draft -> Approved -> Active + Audit Log)
 */
exports.publishPlatformPolicyConfig = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const ceoUid = requireCeo(request);
    const policy = request.data && request.data.policy;
    const section = String((request.data && request.data.section) || "all").slice(0, 80);
    const changeSummary = String((request.data && request.data.changeSummary) || "CEO Policy Activation").slice(0, 240);

    const errors = validatePlatformPolicyConfig(policy);
    if (errors.length > 0) {
      throw new HttpsError("invalid-argument", errors.join(" "));
    }

    const activeRef = db.collection("platform_policy_configs").doc("active");
    const draftRef = db.collection("platform_policy_configs").doc("draft");
    const auditRef = db.collection("policy_audit_logs").doc();
    const now = Date.now();
    const actorEmail = String((request.auth.token && request.auth.token.email) || "");
    const actorName = String((request.auth.token && request.auth.token.name) || "CEO");

    let newVersion = 1;
    await db.runTransaction(async (tx) => {
      const curSnap = await tx.get(activeRef);
      const prevVersion = curSnap.exists ? Number(curSnap.get("version") || 0) : 0;
      newVersion = prevVersion + 1;
      const effectiveIso = String(policy.effectiveDateIso || new Date(now).toISOString().slice(0, 10));
      const effectiveFromMillis = Date.parse(effectiveIso) || now;

      const activeDoc = {
        ...policy,
        id: "active",
        version: newVersion,
        status: "active",
        effectiveDateIso: effectiveIso,
        effectiveFromMillis,
        changeSummary,
        approvedByUid: ceoUid,
        approvedByName: actorName,
        updatedAtMillis: now,
        updatedAt: FieldValue.serverTimestamp(),
      };
      const versionRef = db.collection("platform_policy_configs").doc(`v_${newVersion}`);
      tx.set(activeRef, activeDoc);
      tx.set(versionRef, { ...activeDoc, id: `v_${newVersion}` });
      tx.set(draftRef, { ...activeDoc, id: "draft", status: "approved" });
      tx.set(auditRef, {
        id: auditRef.id,
        policyVersion: newVersion,
        previousVersion: prevVersion,
        action: "POLICY_ACTIVATED",
        section,
        actorUid: ceoUid,
        actorName,
        actorEmail,
        effectiveDateIso: effectiveIso,
        summary: changeSummary,
        createdAtMillis: now,
        createdAt: FieldValue.serverTimestamp(),
      });
    });

    return { ok: true, version: newVersion };
  }
);

/**
 * POLICY 2: Atomic Tiered Gem-to-Coin Exchange (User Coins OR Agency Tradable Coins)
 */
exports.executeTieredGemExchange = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const uid = await requireActiveAccount(request);
    const gemsAmount = Math.floor(Number((request.data && request.data.gemsAmount) || 0));
    const targetWalletType =
      request.data && request.data.targetWalletType === "agency_tradable_coins"
        ? "agency_tradable_coins"
        : "user_coins";

    const policy = await loadActivePolicyDoc();
    const quote = computeTieredGemToCoinExchange(policy, gemsAmount);
    if (!quote.valid) {
      throw new HttpsError("invalid-argument", quote.error);
    }

    const userRef = db.collection("users").doc(uid);
    const agentWalletRef = db.collection("agentWallets").doc(uid);
    const txRef = db.collection("exchange_transactions").doc();
    const now = Date.now();

    await db.runTransaction(async (tx) => {
      const userSnap = await tx.get(userRef);
      if (!userSnap.exists) throw new HttpsError("not-found", "User profile not found.");
      const u = userSnap.data() || {};
      assertNotFinanciallyRestricted(u, "coin_exchange");
      const currentGems = Number(u.withdrawalDiamonds ?? u.rewardPointsBalance ?? 0);
      if (currentGems < quote.gemsSpent) {
        throw new HttpsError("failed-precondition", "Insufficient available gems for exchange.");
      }

      const nextGems = currentGems - quote.gemsSpent;
      if (targetWalletType === "agency_tradable_coins") {
        const awSnap = await tx.get(agentWalletRef);
        const curTradable = awSnap.exists ? Number(awSnap.get("availableCoins") || 0) : 0;
        tx.update(userRef, {
          withdrawalDiamonds: nextGems,
          rewardPointsBalance: nextGems,
        });
        tx.set(
          agentWalletRef,
          {
            agentUid: uid,
            availableCoins: curTradable + quote.coinsCredited,
            updatedAtMillis: now,
          },
          { merge: true }
        );
      } else {
        const currentCoins = Number(u.coinsBalance || 0);
        tx.update(userRef, {
          withdrawalDiamonds: nextGems,
          rewardPointsBalance: nextGems,
          coinsBalance: currentCoins + quote.coinsCredited,
        });
      }

      tx.set(txRef, {
        id: txRef.id,
        userId: uid,
        userName: String(u.displayName || "User"),
        targetWalletType,
        gemsSpent: quote.gemsSpent,
        tierLabel: quote.tierLabel,
        appliedMultiplier: quote.appliedMultiplier,
        feeGems: quote.feeGems,
        coinsCredited: quote.coinsCredited,
        policyVersion: Number(policy.version || 1),
        status: "completed",
        createdAtMillis: now,
        createdAt: FieldValue.serverTimestamp(),
      });
    });

    return { ok: true, txId: txRef.id, ...quote };
  }
);

/**
 * POLICY 3: Server-Validated Withdrawal Submission (Transparent Point/Fee/Tax Pipeline)
 */
exports.submitPolicyWithdrawal = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const uid = await requireActiveAccount(request);
    const gemsAmount = Math.floor(Number((request.data && request.data.gemsAmount) || 0));
    const methodId = String((request.data && request.data.methodId) || "").trim();
    const accountHint = String((request.data && request.data.accountHint) || "").trim().slice(0, 120);
    if (!accountHint) {
      throw new HttpsError("invalid-argument", "Payout account details are required.");
    }

    const policy = await loadActivePolicyDoc();
    const quote = computeWithdrawalQuote(policy, gemsAmount, methodId);
    if (!quote.valid) {
      throw new HttpsError("invalid-argument", quote.error);
    }

    const userRef = db.collection("users").doc(uid);
    const reqRef = db.collection("withdrawalRequests").doc();
    const ledgerRef = db.collection("withdrawal_point_ledger").doc();
    const now = Date.now();

    await db.runTransaction(async (tx) => {
      const userSnap = await tx.get(userRef);
      if (!userSnap.exists) throw new HttpsError("not-found", "User profile not found.");
      const u = userSnap.data() || {};
      assertNotFinanciallyRestricted(u, "diamond_withdraw");
      const currentGems = Number(u.withdrawalDiamonds ?? u.rewardPointsBalance ?? 0);
      const currentPending = Number(u.pendingWithdrawalDiamonds || 0);
      if (currentGems < quote.gemsRequested) {
        throw new HttpsError("failed-precondition", "Insufficient withdrawable gems.");
      }

      const nextGems = currentGems - quote.gemsRequested;
      tx.update(userRef, {
        withdrawalDiamonds: nextGems,
        rewardPointsBalance: nextGems,
        pendingWithdrawalDiamonds: currentPending + quote.gemsRequested,
      });
      tx.set(reqRef, {
        id: reqRef.id,
        userId: uid,
        userName: String(u.displayName || "Host"),
        amountPoints: quote.gemsRequested,
        withdrawalPoints: quote.withdrawalPoints,
        grossUsd: quote.grossUsd,
        feeUsd: quote.feeUsd,
        taxUsd: quote.taxUsd,
        netUsd: quote.netUsd,
        currencyCode: quote.currencyCode,
        netLocalAmount: quote.netLocalAmount,
        methodId,
        payoutMethod: quote.payoutMethod,
        accountHint,
        policyVersion: Number(policy.version || 1),
        status: "pending",
        createdAtMillis: now,
        createdAt: FieldValue.serverTimestamp(),
      });
      tx.set(ledgerRef, {
        id: ledgerRef.id,
        userId: uid,
        requestId: reqRef.id,
        gemsDelta: -quote.gemsRequested,
        pointsDelta: -quote.withdrawalPoints,
        reason: `Withdrawal requested via ${quote.payoutMethod}`,
        policyVersion: Number(policy.version || 1),
        createdAtMillis: now,
        createdAt: FieldValue.serverTimestamp(),
      });
    });

    return { ok: true, requestId: reqRef.id, quote };
  }
);

/**
 * POLICY 4: CEO 6-Status Withdrawal Transition (pending -> under_review -> approved -> processing -> paid | rejected)
 */
exports.reviewPolicyWithdrawal = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const ceoUid = requireCeo(request);
    const requestId = String((request.data && request.data.requestId) || "").trim();
    const targetStatus = String((request.data && request.data.targetStatus) || "").trim();
    const note = String((request.data && request.data.note) || "").trim().slice(0, 240);

    if (!requestId || !VALID_WITHDRAWAL_STATUSES.includes(targetStatus)) {
      throw new HttpsError("invalid-argument", "Valid requestId and 6-status targetStatus required.");
    }

    const reqRef = db.collection("withdrawalRequests").doc(requestId);
    const now = Date.now();
    const actorName = String((request.auth.token && request.auth.token.name) || "CEO");

    await db.runTransaction(async (tx) => {
      const reqSnap = await tx.get(reqRef);
      if (!reqSnap.exists) throw new HttpsError("not-found", "Withdrawal request not found.");
      const r = reqSnap.data() || {};
      const prevStatus = String(r.status || "pending");
      if (prevStatus === "paid" || prevStatus === "rejected") {
        throw new HttpsError("failed-precondition", `Withdrawal already finalized (${prevStatus}).`);
      }

      const userId = String(r.userId || "");
      const amountPoints = Math.max(0, Number(r.amountPoints || 0));
      const userRef = db.collection("users").doc(userId);
      const userSnap = userId ? await tx.get(userRef) : null;

      tx.update(reqRef, {
        status: targetStatus,
        reviewNote: note || `CEO updated -> ${targetStatus}`,
        reviewedByUid: ceoUid,
        reviewedByName: actorName,
        updatedAtMillis: now,
      });

      if (userSnap && userSnap.exists && amountPoints > 0) {
        const u = userSnap.data() || {};
        const curPending = Number(u.pendingWithdrawalDiamonds || 0);
        const curAvail = Number(u.withdrawalDiamonds ?? u.rewardPointsBalance ?? 0);
        if (targetStatus === "paid") {
          tx.update(userRef, {
            pendingWithdrawalDiamonds: Math.max(0, curPending - amountPoints),
          });
        } else if (targetStatus === "rejected") {
          tx.update(userRef, {
            pendingWithdrawalDiamonds: Math.max(0, curPending - amountPoints),
            withdrawalDiamonds: curAvail + amountPoints,
            rewardPointsBalance: curAvail + amountPoints,
          });
        }
      }
    });

    return { ok: true, requestId, status: targetStatus };
  }
);

/**
 * POLICY 5: Idempotent Server-Verified Task Reward Claim
 */
exports.verifyAndClaimTaskReward = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const uid = await requireActiveAccount(request);
    const taskId = String((request.data && request.data.taskId) || "").trim();
    const cycleKey = String((request.data && request.data.cycleKey) || new Date().toISOString().slice(0, 10)).trim();
    if (!taskId) throw new HttpsError("invalid-argument", "taskId is required.");

    const policy = await loadActivePolicyDoc();
    const tasks = Array.isArray(policy.taskPolicy && policy.taskPolicy.tasks) ? policy.taskPolicy.tasks : [];
    const task = tasks.find((t) => t.taskId === taskId && t.enabled !== false);
    if (!task) {
      throw new HttpsError("not-found", "Task is not active in the current CEO policy.");
    }

    const claimId = `${uid}_${taskId}_${cycleKey}`.replace(/[^a-zA-Z0-9_-]/g, "_");
    const claimRef = db.collection("task_claims").doc(claimId);
    const userRef = db.collection("users").doc(uid);
    const now = Date.now();
    const rewardAmount = Math.max(0, Math.floor(Number(task.rewardAmount || 0)));
    const rewardCurrency = String(task.rewardCurrency || "COINS").toUpperCase();

    await db.runTransaction(async (tx) => {
      const existing = await tx.get(claimRef);
      if (existing.exists) {
        throw new HttpsError("already-exists", "Reward already claimed for this cycle.");
      }
      const userSnap = await tx.get(userRef);
      if (!userSnap.exists) throw new HttpsError("not-found", "User not found.");
      const u = userSnap.data() || {};

      if (rewardCurrency === "COINS") {
        tx.update(userRef, { coinsBalance: Number(u.coinsBalance || 0) + rewardAmount });
      } else {
        const curGems = Number(u.withdrawalDiamonds ?? u.rewardPointsBalance ?? 0);
        tx.update(userRef, {
          withdrawalDiamonds: curGems + rewardAmount,
          rewardPointsBalance: curGems + rewardAmount,
          totalEarnedDiamonds: Number(u.totalEarnedDiamonds || 0) + rewardAmount,
        });
      }

      tx.set(claimRef, {
        id: claimId,
        userId: uid,
        taskId,
        category: String(task.category || "regular_user"),
        title: String(task.title || taskId),
        rewardAmount,
        rewardCurrency,
        cycleKey,
        policyVersion: Number(policy.version || 1),
        status: "claimed",
        createdAtMillis: now,
        createdAt: FieldValue.serverTimestamp(),
      });
    });

    return { ok: true, claimId, rewardAmount, rewardCurrency };
  }
);

/**
 * POLICY 6: Anti-Fraud Referral Binding & Registration Bonus
 */
exports.registerAndRewardReferral = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const inviteeUid = await requireActiveAccount(request);
    const inviterCode = String((request.data && request.data.inviterCode) || "").trim();
    if (!inviterCode) throw new HttpsError("invalid-argument", "Referral code is required.");

    const policy = await loadActivePolicyDoc();
    const inviterSnap = await db.collection("users").where("lalaId", "==", inviterCode).limit(1).get();
    if (inviterSnap.empty) {
      throw new HttpsError("not-found", "No LALA LIVE account found with that referral ID.");
    }
    const inviterDoc = inviterSnap.docs[0];
    const inviterUid = inviterDoc.id;

    const referralRef = db.collection("referrals").doc(inviteeUid);
    const inviteeRef = db.collection("users").doc(inviteeUid);
    const inviterRef = db.collection("users").doc(inviterUid);
    const now = Date.now();
    const bonusCoins = Math.max(0, Math.floor(Number((policy.referralPolicy && policy.referralPolicy.directUserRegistrationBonusCoins) ?? 300)));

    await db.runTransaction(async (tx) => {
      const existing = await tx.get(referralRef);
      const inviteeSnap = await tx.get(inviteeRef);
      const inviterFresh = await tx.get(inviterRef);
      if (!inviteeSnap.exists) throw new HttpsError("not-found", "User profile not found.");
      const u = inviteeSnap.data() || {};
      const verified = Boolean(u.blueTickVerified || u.faceVerificationStatus === "approved" || u.email);

      const check = validateReferralEligibility(policy, {
        inviterUid,
        inviteeUid,
        inviteeVerified: verified,
        alreadyReferred: existing.exists,
      });
      if (!check.allowed) {
        throw new HttpsError("failed-precondition", check.reason);
      }

      tx.set(referralRef, {
        id: inviteeUid,
        inviterUid,
        inviterCode,
        inviteeUid,
        inviteeName: String(u.displayName || "User"),
        referralType: "user",
        stage: "verified",
        rewardEarnedCoins: bonusCoins,
        antiFraudPassed: true,
        createdAtMillis: now,
        createdAt: FieldValue.serverTimestamp(),
      });
      if (bonusCoins > 0 && inviterFresh.exists) {
        tx.update(inviterRef, {
          coinsBalance: Number(inviterFresh.get("coinsBalance") || 0) + bonusCoins,
        });
      }
    });

    return { ok: true, inviterUid, bonusCoins };
  }
);

/**
 * POLICY 7: Idempotent Yesterday Leaderboard Manual Diamond Claim
 */
exports.claimYesterdayLeaderboardReward = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const uid = await requireActiveAccount(request);
    const boardType = String((request.data && request.data.boardType) || "charm").trim();
    const dayKey = String((request.data && request.data.dayKey) || "").trim();
    if (!dayKey) throw new HttpsError("invalid-argument", "dayKey (YYYY-MM-DD) is required.");

    const policy = await loadActivePolicyDoc();
    const lp = policy.leaderboardPolicy || {};
    if (lp.manualYesterdayClaimEnabled === false) {
      throw new HttpsError("failed-precondition", "Manual leaderboard claims are currently paused by CEO.");
    }

    const claimId = `${uid}_${boardType}_${dayKey}`.replace(/[^a-zA-Z0-9_-]/g, "_");
    const claimRef = db.collection("leaderboard_claims").doc(claimId);
    const userRef = db.collection("users").doc(uid);
    const now = Date.now();
    // Base verified participation tier reward (capped by CEO daily policy)
    const rewardGems = Math.min(50_000, Math.max(1_000, Math.floor(Number(lp.dailyWeekdayTop1Gems || 500_000) * 0.02)));

    await db.runTransaction(async (tx) => {
      const existing = await tx.get(claimRef);
      if (existing.exists) {
        throw new HttpsError("already-exists", "Yesterday's leaderboard reward was already claimed.");
      }
      const userSnap = await tx.get(userRef);
      if (!userSnap.exists) throw new HttpsError("not-found", "User profile not found.");
      const curGems = Number(userSnap.get("withdrawalDiamonds") ?? userSnap.get("rewardPointsBalance") ?? 0);
      tx.update(userRef, {
        withdrawalDiamonds: curGems + rewardGems,
        rewardPointsBalance: curGems + rewardGems,
        totalEarnedDiamonds: Number(userSnap.get("totalEarnedDiamonds") || 0) + rewardGems,
      });
      tx.set(claimRef, {
        id: claimId,
        userId: uid,
        boardType,
        dayKey,
        rewardGems,
        policyVersion: Number(policy.version || 1),
        status: "claimed",
        createdAtMillis: now,
        createdAt: FieldValue.serverTimestamp(),
      });
    });

    return { ok: true, claimId, rewardGems };
  }
);

// ============================================================================
// CARD PAYMENT GATEWAY (STRIPE CHECKOUT — SERVER-VERIFIED & IDEMPOTENT)
// ============================================================================

async function creditVerifiedCardOrderAtomically({
  orderId,
  stripeSessionId,
  stripePaymentIntentId = "",
  stripePaymentStatus,
  amountTotalCents,
  source = "verify_call",
}) {
  const orderRef = db.collection("card_payment_orders").doc(orderId);
  const now = Date.now();

  return db.runTransaction(async (tx) => {
    const orderSnap = await tx.get(orderRef);
    if (!orderSnap.exists) {
      return { ok: false, credited: false, duplicate: false, reason: "order_not_found" };
    }
    const orderData = orderSnap.data() || {};
    const decision = evaluateCardPaymentCredit(orderData, stripePaymentStatus, amountTotalCents);
    if (decision.duplicate) {
      return {
        ok: true,
        credited: true,
        duplicate: true,
        orderId,
        totalCoins: decision.totalCoins,
        status: "credited",
      };
    }
    if (!decision.shouldCredit) {
      if (String(stripePaymentStatus || "").toLowerCase() === "expired") {
        tx.update(orderRef, {
          status: "expired",
          updatedAtMillis: now,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
      return {
        ok: false,
        credited: false,
        duplicate: false,
        orderId,
        status: orderData.status || "pending",
        reason: decision.reason,
      };
    }

    const userId = String(orderData.userId || "");
    if (!userId) {
      return { ok: false, credited: false, duplicate: false, reason: "missing_order_user" };
    }
    const userRef = db.collection("users").doc(userId);
    const userSnap = await tx.get(userRef);
    if (!userSnap.exists) {
      return { ok: false, credited: false, duplicate: false, reason: "user_not_found" };
    }

    const currentCoins = Number(userSnap.get("coinsBalance") || 0);
    const nextCoins = currentCoins + decision.totalCoins;
    const displayName = String(userSnap.get("displayName") || "Lala User");
    const walletTxRef = userRef.collection("walletTransactions").doc(`card_${orderId}`);
    const economyRef = db.collection("coinEconomyLedger").doc(`card_${orderId}`);
    const auditRef = db.collection("auditLogs").doc(`card_${orderId}`);

    tx.update(userRef, {
      coinsBalance: nextCoins,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.update(orderRef, {
      status: "credited",
      stripeSessionId: String(stripeSessionId || orderData.stripeSessionId || ""),
      stripePaymentIntentId: String(stripePaymentIntentId || ""),
      stripePaymentStatus: String(stripePaymentStatus || "paid"),
      paidAmountCents: decision.paidCents,
      creditedSource: source,
      creditedAtMillis: now,
      updatedAtMillis: now,
      updatedAt: FieldValue.serverTimestamp(),
    });
    tx.set(walletTxRef, {
      id: `card_${orderId}`,
      userId,
      type: "coin_topup",
      direction: "gain",
      title: `Card Top-Up (${orderData.packageTitle || "Coins"} • ${orderData.displayPrice || ""})`,
      accountType: "Coins account",
      targetId: orderId,
      amount: decision.totalCoins,
      balanceAfter: nextCoins,
      status: "completed",
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(
      economyRef,
      buildEconomyLedgerEntry({
        txId: `card_${orderId}`,
        senderUid: "stripe_card_gateway",
        senderName: "Card Payment Gateway",
        receiverUid: userId,
        receiverName: displayName,
        transactionType: "card_coin_topup",
        coinAmount: decision.totalCoins,
        previousBalance: currentCoins,
        newBalance: nextCoins,
        currency: "COINS",
        status: "completed",
        note: `Verified Stripe Checkout ${orderId} (${orderData.displayPrice || ""})`,
        createdAtMillis: now,
        serverTimestampValue: FieldValue.serverTimestamp(),
      })
    );
    tx.set(auditRef, {
      actorUid: userId,
      actorName: displayName,
      actorRole: "user",
      actionType: "card_coin_topup_credited",
      targetCollection: "card_payment_orders",
      targetId: orderId,
      details: `Credited ${decision.totalCoins} coins for verified card order ${orderId} (${orderData.displayPrice || ""}) via ${source}`,
      createdAt: FieldValue.serverTimestamp(),
    });

    return {
      ok: true,
      credited: true,
      duplicate: false,
      orderId,
      totalCoins: decision.totalCoins,
      newCoinsBalance: nextCoins,
      status: "credited",
    };
  });
}

/**
 * CARD PAYMENT 1: Create a server-verified Stripe Checkout Session for Coin Top-Up.
 * Never trusts client price or coin amounts — always resolves from COIN_CARD_PACKAGES.
 */
exports.createStripeCoinCheckoutSession = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const uid = await requireActiveAccount(request);
    const packageId = String((request.data && request.data.packageId) || "").trim();
    const pkg = findCoinCardPackage(packageId);
    if (!pkg) {
      throw new HttpsError("invalid-argument", "Invalid coin package selected.");
    }

    const stripeSecretKey = String(process.env.STRIPE_SECRET_KEY || "").trim();
    if (!stripeSecretKey) {
      throw new HttpsError(
        "failed-precondition",
        "Card payment gateway is not yet configured. Set STRIPE_SECRET_KEY in Firebase Cloud Functions environment."
      );
    }

    const userSnap = await db.collection("users").doc(uid).get();
    const userData = userSnap.exists ? userSnap.data() || {} : {};
    const now = Date.now();
    const orderId = `ord_${uid.slice(0, 10)}_${now}_${Math.floor(Math.random() * 9000 + 1000)}`
      .replace(/[^a-zA-Z0-9_-]/g, "");

    const successUrl =
      String(process.env.STRIPE_SUCCESS_URL || "").trim() ||
      `https://lalalive.app/payment-success?order_id=${encodeURIComponent(orderId)}&session_id={CHECKOUT_SESSION_ID}`;
    const cancelUrl =
      String(process.env.STRIPE_CANCEL_URL || "").trim() ||
      `https://lalalive.app/payment-cancel?order_id=${encodeURIComponent(orderId)}`;

    const form = new URLSearchParams();
    form.append("mode", "payment");
    form.append("payment_method_types[0]", "card");
    form.append("success_url", successUrl);
    form.append("cancel_url", cancelUrl);
    form.append("client_reference_id", orderId);
    form.append("line_items[0][quantity]", "1");
    form.append("line_items[0][price_data][currency]", "usd");
    form.append("line_items[0][price_data][unit_amount]", String(pkg.usdCents));
    form.append(
      "line_items[0][price_data][product_data][name]",
      `LALA LIVE ${pkg.totalCoins.toLocaleString("en-US")} Coins (${pkg.title})`
    );
    form.append(
      "line_items[0][price_data][product_data][description]",
      `Instant coin credit for Lala ID ${String(userData.lalaId || uid)}`
    );
    form.append("metadata[orderId]", orderId);
    form.append("metadata[userId]", uid);
    form.append("metadata[packageId]", pkg.packageId);
    form.append("metadata[totalCoins]", String(pkg.totalCoins));
    if (userData.email) {
      form.append("customer_email", String(userData.email));
    }

    const stripeResp = await fetch("https://api.stripe.com/v1/checkout/sessions", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${stripeSecretKey}`,
        "Content-Type": "application/x-www-form-urlencoded",
        "Idempotency-Key": `checkout_${orderId}`,
      },
      body: form.toString(),
    });
    const stripeJson = await stripeResp.json();
    if (!stripeResp.ok || !stripeJson || !stripeJson.id || !stripeJson.url) {
      throw new HttpsError(
        "internal",
        (stripeJson && stripeJson.error && stripeJson.error.message) ||
          "Unable to create Stripe Checkout session."
      );
    }

    await db.collection("card_payment_orders").doc(orderId).set({
      orderId,
      userId: uid,
      userLalaId: String(userData.lalaId || ""),
      userDisplayName: String(userData.displayName || "Lala User"),
      packageId: pkg.packageId,
      packageTitle: pkg.title,
      coins: pkg.coins,
      bonusCoins: pkg.bonusCoins,
      totalCoins: pkg.totalCoins,
      usdCents: pkg.usdCents,
      displayPrice: pkg.displayPrice,
      currency: "usd",
      provider: "stripe_checkout",
      stripeSessionId: String(stripeJson.id),
      checkoutUrl: String(stripeJson.url),
      status: "pending",
      createdAtMillis: now,
      updatedAtMillis: now,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    return {
      ok: true,
      orderId,
      sessionId: String(stripeJson.id),
      checkoutUrl: String(stripeJson.url),
      packageId: pkg.packageId,
      totalCoins: pkg.totalCoins,
      usdCents: pkg.usdCents,
      displayPrice: pkg.displayPrice,
    };
  }
);

/**
 * CARD PAYMENT 2: Verify Stripe Checkout Session server-side & atomically credit coins.
 */
exports.verifyStripeCoinCheckoutSession = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const uid = await requireActiveAccount(request);
    const orderId = String((request.data && request.data.orderId) || "").trim();
    if (!orderId) {
      throw new HttpsError("invalid-argument", "orderId is required.");
    }

    const orderSnap = await db.collection("card_payment_orders").doc(orderId).get();
    if (!orderSnap.exists) {
      throw new HttpsError("not-found", "Card payment order not found.");
    }
    const order = orderSnap.data() || {};
    if (order.userId !== uid) {
      throw new HttpsError("permission-denied", "You can only verify your own payment order.");
    }
    if (order.status === "credited") {
      return {
        ok: true,
        credited: true,
        duplicate: true,
        orderId,
        totalCoins: Number(order.totalCoins || 0),
        status: "credited",
      };
    }

    const stripeSecretKey = String(process.env.STRIPE_SECRET_KEY || "").trim();
    if (!stripeSecretKey) {
      throw new HttpsError("failed-precondition", "STRIPE_SECRET_KEY is not configured.");
    }
    const sessionId = String(order.stripeSessionId || "").trim();
    if (!sessionId) {
      throw new HttpsError("failed-precondition", "Missing Stripe session reference on order.");
    }

    const stripeResp = await fetch(
      `https://api.stripe.com/v1/checkout/sessions/${encodeURIComponent(sessionId)}`,
      {
        method: "GET",
        headers: {
          Authorization: `Bearer ${stripeSecretKey}`,
        },
      }
    );
    const sessionJson = await stripeResp.json();
    if (!stripeResp.ok || !sessionJson) {
      throw new HttpsError(
        "internal",
        (sessionJson && sessionJson.error && sessionJson.error.message) ||
          "Unable to verify payment status with Stripe."
      );
    }

    const effectiveStatus =
      sessionJson.status === "expired" ? "expired" : String(sessionJson.payment_status || "unpaid");

    return creditVerifiedCardOrderAtomically({
      orderId,
      stripeSessionId: sessionId,
      stripePaymentIntentId: String(sessionJson.payment_intent || ""),
      stripePaymentStatus: effectiveStatus,
      amountTotalCents: Number(sessionJson.amount_total || 0),
      source: "callable_verify",
    });
  }
);

/**
 * CARD PAYMENT 3: Stripe Webhook endpoint (HMAC-SHA256 verified) for automatic background coin crediting.
 */
exports.stripeCoinPaymentWebhook = onRequest(
  { region: "asia-southeast1" },
  async (req, res) => {
    if (req.method !== "POST") {
      res.status(405).send("Method Not Allowed");
      return;
    }
    const webhookSecret = String(process.env.STRIPE_WEBHOOK_SECRET || "").trim();
    const sigHeader = String(req.headers["stripe-signature"] || "");
    const rawBody = req.rawBody || Buffer.from(JSON.stringify(req.body || {}));

    const sigCheck = verifyStripeWebhookSignature(rawBody, sigHeader, webhookSecret);
    if (!sigCheck.valid) {
      res.status(400).json({ ok: false, error: sigCheck.reason });
      return;
    }

    try {
      const event = typeof req.body === "object" && req.body ? req.body : JSON.parse(rawBody.toString("utf8"));
      const eventType = String(event.type || "");
      if (
        eventType === "checkout.session.completed" ||
        eventType === "checkout.session.async_payment_succeeded"
      ) {
        const sessionObj = event.data && event.data.object ? event.data.object : {};
        const orderId = String(
          (sessionObj.metadata && sessionObj.metadata.orderId) ||
            sessionObj.client_reference_id ||
            ""
        ).trim();
        if (orderId) {
          const outcome = await creditVerifiedCardOrderAtomically({
            orderId,
            stripeSessionId: String(sessionObj.id || ""),
            stripePaymentIntentId: String(sessionObj.payment_intent || ""),
            stripePaymentStatus: String(sessionObj.payment_status || ""),
            amountTotalCents: Number(sessionObj.amount_total || 0),
            source: "stripe_webhook",
          });
          res.status(200).json({ received: true, outcome });
          return;
        }
      }
      res.status(200).json({ received: true, ignored: true });
    } catch (err) {
      console.error("[stripeCoinPaymentWebhook] processing failed:", err && err.message ? err.message : err);
      res.status(500).json({ ok: false, error: "webhook_processing_error" });
    }
  }
);

/**
 * AGENCY CENTER 1: CEO / Authorized Admin reviews & approves/rejects an Agency Badge request.
 * Syncs immediately to `/agency_badges/{agencyUid}` and notifies the Agency Owner.
 */
exports.ceoReviewAgencyBadge = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const actor = await requireCeoOrPermission(request, "permAgentManagement");
    const data = request.data || {};
    const agencyUid = String(data.agencyUid || "").trim();
    const approve = data.approve === true;
    const reviewNote = String(data.reviewNote || "").trim().slice(0, 300);

    if (!agencyUid) {
      throw new HttpsError("invalid-argument", "agencyUid is required.");
    }

    const badgeRef = db.collection("agency_badges").doc(agencyUid);
    const badgeSnap = await badgeRef.get();
    if (!badgeSnap.exists) {
      throw new HttpsError("not-found", "Agency badge request not found.");
    }

    const badge = badgeSnap.data() || {};
    const now = Date.now();
    const newStatus = approve ? "approved" : "rejected";

    const batch = db.batch();
    batch.set(
      badgeRef,
      {
        status: newStatus,
        reviewNote,
        reviewedByUid: actor.uid,
        approvedAtMillis: approve ? now : 0,
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    const notifRef = db.collection("notifications").doc();
    batch.set(notifRef, {
      userId: agencyUid,
      type: "system",
      title: approve ? "Agency Badge Approved" : "Agency Badge Rejected",
      body: approve
        ? `Your agency badge "${badge.badgeText || ""}" is now live across your agency and host profiles.`
        : `Your agency badge "${badge.badgeText || ""}" was not approved. ${reviewNote}`.trim(),
      read: false,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    const auditRef = db.collection("adminAuditLogs").doc();
    batch.set(auditRef, {
      actorUid: actor.uid,
      actorName: actor.actorName,
      action: approve ? "approve_agency_badge" : "reject_agency_badge",
      targetUid: agencyUid,
      details: `${badge.agencyName || agencyUid} -> ${badge.badgeText || ""} (${newStatus}) ${reviewNote}`.trim(),
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    await batch.commit();
    return { ok: true, agencyUid, status: newStatus, approvedAtMillis: approve ? now : 0 };
  }
);

/**
 * AGENCY CENTER 2: CEO / Authorized Admin issues a Host Violation / Ban record.
 * Writes authoritative violation reason, evidence URL, duration, and admin UID to `host_violations`,
 * notifies the affected host and authorized agency owner, and updates host/user ban status if requested.
 */
exports.ceoIssueHostViolation = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const actor = await requireCeoOrPermission(request, "permUserManagement");
    const data = request.data || {};
    const hostUid = String(data.hostUid || "").trim();
    const hostName = String(data.hostName || "Host").trim().slice(0, 80);
    const agencyUid = String(data.agencyUid || "").trim();
    const violationType = String(data.violationType || "policy_violation").trim().slice(0, 60);
    const severity = String(data.severity || "warning").trim().toLowerCase();
    const reason = String(data.reason || "").trim().slice(0, 500);
    const evidenceUrl = String(data.evidenceUrl || "").trim().slice(0, 400);
    const penaltyDiamonds = Math.max(0, Math.floor(Number(data.penaltyDiamonds || 0)));
    const banDurationHours = Math.max(0, Math.floor(Number(data.banDurationHours || 0)));
    const permanentBan = data.permanentBan === true || severity === "ban";

    if (!hostUid || !reason) {
      throw new HttpsError("invalid-argument", "hostUid and reason are required.");
    }

    const now = Date.now();
    const expiresAtMillis = permanentBan
      ? 0
      : banDurationHours > 0
      ? now + banDurationHours * 3600 * 1000
      : 0;

    let resolvedAgencyUid = agencyUid;
    if (!resolvedAgencyUid) {
      const hostSnap = await db.collection("hosts").doc(hostUid).get();
      if (hostSnap.exists) {
        resolvedAgencyUid = String(hostSnap.data().agencyUid || "");
      }
    }

    const violationRef = db.collection("host_violations").doc();
    const batch = db.batch();
    batch.set(violationRef, {
      hostUid,
      hostName,
      agencyUid: resolvedAgencyUid,
      violationType,
      severity: ["warning", "fine", "suspend", "ban"].includes(severity) ? severity : "warning",
      reason,
      evidenceUrl,
      penaltyDiamonds,
      banDurationHours,
      permanentBan,
      banExpiresAtMillis: expiresAtMillis,
      status: "active",
      issuedByUid: actor.uid,
      issuedByName: actor.actorName,
      createdAtMillis: now,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
      updatedAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    if (permanentBan || banDurationHours > 0) {
      batch.set(
        db.collection("users").doc(hostUid),
        {
          accountStatus: permanentBan ? "banned" : "suspended",
          banReason: reason,
          banExpiresAtMillis: expiresAtMillis,
          updatedAt: admin.firestore.FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    }

    const durationLabel = permanentBan
      ? "Permanent"
      : banDurationHours > 0
      ? `${banDurationHours}h temporary`
      : "Notice";

    batch.set(db.collection("notifications").doc(), {
      userId: hostUid,
      type: "system",
      title: `Host Violation Record (${durationLabel})`,
      body: `Reason: ${reason}`,
      read: false,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    if (resolvedAgencyUid) {
      batch.set(db.collection("notifications").doc(), {
        userId: resolvedAgencyUid,
        type: "system",
        title: `Agency Host Violation: ${hostName}`,
        body: `${durationLabel} — ${reason}`,
        read: false,
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
      });
    }

    batch.set(db.collection("adminAuditLogs").doc(), {
      actorUid: actor.uid,
      actorName: actor.actorName,
      action: "issue_host_violation",
      targetUid: hostUid,
      details: `[${severity}/${durationLabel}] ${hostName}: ${reason}`,
      createdAt: admin.firestore.FieldValue.serverTimestamp(),
    });

    await batch.commit();
    return {
      ok: true,
      violationId: violationRef.id,
      hostUid,
      agencyUid: resolvedAgencyUid,
      permanentBan,
      banExpiresAtMillis: expiresAtMillis,
    };
  }
);

// ============================================================================
// PROJECT 7: OWNER-ONLY FINANCIAL SECURITY, FREEZE, INVESTIGATION & RECOVERY
// ============================================================================

/**
 * Resolve any valid account strictly by immutable IDs (User UID, Lala ID,
 * Agent ID, Agency ID, or Coin Seller ID) — never editable display names.
 */
exports.ownerSearchFinancialAccount = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    requireVerifiedOwner(request);
    const rawQuery = String((request.data && request.data.query) || "").trim();
    if (!rawQuery) {
      throw new HttpsError("invalid-argument", "Provide a User ID, Agent ID, Agency ID, or Coin Seller ID.");
    }
    const stripped = rawQuery.replace(/^id\s*[:#-]?/i, "").replace(/^#/, "").trim();

    let resolvedUid = "";
    let matchedBy = "";

    // 1. Direct UID lookup
    const directSnap = await db.collection("users").doc(rawQuery).get();
    if (directSnap.exists) {
      resolvedUid = directSnap.id;
      matchedBy = "User UID";
    }

    // 2. Exact Lala ID lookup
    if (!resolvedUid) {
      const lalaSnap = await db.collection("users").where("lalaId", "==", stripped).limit(1).get();
      if (!lalaSnap.empty) {
        resolvedUid = lalaSnap.docs[0].id;
        matchedBy = "User ID (Lala ID)";
      }
    }

    // 3. Coin Seller Code lookup
    if (!resolvedUid) {
      const sellerSnap = await db.collection("coinSellers").where("sellerCode", "==", stripped).limit(1).get();
      if (!sellerSnap.empty) {
        resolvedUid = String(sellerSnap.docs[0].data().sellerUid || sellerSnap.docs[0].id);
        matchedBy = "Coin Seller ID";
      }
    }

    // 4. Agency ID / Invite Code lookup
    if (!resolvedUid) {
      const agByCode = await db.collection("agents").where("agencyIdCode", "==", stripped).limit(1).get();
      if (!agByCode.empty) {
        resolvedUid = String(agByCode.docs[0].data().agentUid || agByCode.docs[0].id);
        matchedBy = "Agency ID";
      }
    }
    if (!resolvedUid) {
      const agByInvite = await db.collection("agents").where("inviteCode", "==", stripped).limit(1).get();
      if (!agByInvite.empty) {
        resolvedUid = String(agByInvite.docs[0].data().agentUid || agByInvite.docs[0].id);
        matchedBy = "Agent Invite ID";
      }
    }

    if (!resolvedUid) {
      return { ok: true, found: false, account: null };
    }

    const [userSnap, sellerSnap, agentSnap, freezeSnap, ledgerRecvSnap, ledgerSendSnap] = await Promise.all([
      db.collection("users").doc(resolvedUid).get(),
      db.collection("coinSellers").doc(resolvedUid).get(),
      db.collection("agents").doc(resolvedUid).get(),
      db.collection("financialFreezeRecords").where("targetUid", "==", resolvedUid).limit(20).get(),
      db.collection("coinEconomyLedger").where("receiverUid", "==", resolvedUid).limit(25).get(),
      db.collection("coinEconomyLedger").where("senderUid", "==", resolvedUid).limit(25).get(),
    ]);

    if (!userSnap.exists) {
      return { ok: true, found: false, account: null };
    }

    const u = userSnap.data() || {};
    const snap = extractWalletSnapshot(u);
    const seller = sellerSnap.exists ? sellerSnap.data() : null;
    const agency = agentSnap.exists ? agentSnap.data() : null;
    const txMap = new Map();
    for (const d of [...ledgerRecvSnap.docs, ...ledgerSendSnap.docs]) {
      txMap.set(d.id, { id: d.id, ...d.data() });
    }
    const recentTransactions = Array.from(txMap.values())
      .sort((a, b) => (Number(b.createdAtMillis) || 0) - (Number(a.createdAtMillis) || 0))
      .slice(0, 30);

    return {
      ok: true,
      found: true,
      account: {
        uid: resolvedUid,
        appId: String(u.lalaId || resolvedUid),
        displayName: String(u.displayName || "User"),
        avatarUri: u.avatarUri || null,
        accountType: seller && seller.active ? "coin_seller" : agency && agency.status === "approved" ? "agency_owner" : String(u.role || "user"),
        accountStatus: String(u.accountStatus || "active"),
        matchedBy,
        ...snap,
        sellerInventoryCoins: seller ? Number(seller.coinBalance || seller.stockBalance || 0) : 0,
        financialFreezeActive: Boolean(u.financialFreezeActive),
        financialFreezeMode: String(u.financialFreezeMode || "none"),
        coinFreezeActive: Boolean(u.coinFreezeActive),
        diamondFreezeActive: Boolean(u.diamondFreezeActive),
        completeFinancialFreeze: Boolean(u.completeFinancialFreeze),
        financialFreezeReason: String(u.financialFreezeReason || ""),
        financialFreezeCaseId: String(u.financialFreezeCaseId || ""),
      },
      freezeHistory: freezeSnap.docs.map((d) => ({ id: d.id, ...d.data() })),
      recentTransactions,
      suspiciousAlerts: detectSuspiciousTransactions(recentTransactions),
    };
  }
);

/**
 * Owner-only atomic freeze (Options A–E) with investigation case, private evidence,
 * append-only audit log, and real-time wallet synchronization.
 */
exports.ownerFreezeAccountAssets = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const owner = requireVerifiedOwner(request);
    const {
      targetUid,
      freezeMode,
      amountMode = "entire_available",
      specificAmount = 0,
      reason = "",
      investigationCategory = "",
      internalNotes = "",
      relatedTransactionId = "",
      evidenceUrls = [],
      idempotencyKey = "",
      confirmedByOwner = false,
    } = request.data || {};

    if (!confirmedByOwner) {
      throw new HttpsError("failed-precondition", "Explicit Owner confirmation is required before freezing assets.");
    }
    const cleanTargetUid = String(targetUid || "").trim();
    if (!cleanTargetUid) {
      throw new HttpsError("invalid-argument", "targetUid is required.");
    }

    const safeEvidence = Array.isArray(evidenceUrls)
      ? evidenceUrls.map((u) => String(u || "").trim()).filter((u) => u.length > 0 && u.length <= 2000).slice(0, 10)
      : [];

    const userRef = db.collection("users").doc(cleanTargetUid);
    const nowMs = Date.now();
    const result = await db.runTransaction(async (tx) => {
      const userSnap = await tx.get(userRef);
      if (!userSnap.exists) throw new HttpsError("not-found", "Target account not found.");
      const u = userSnap.data() || {};

      const plan = computeFreezePlan({
        userDoc: u,
        freezeMode,
        amountMode,
        specificAmount,
        reason,
        investigationCategory,
        relatedTransactionId,
        idempotencyKey: idempotencyKey || `${owner.uid}_${cleanTargetUid}_${nowMs}`,
      });
      if (!plan.ok) {
        throw new HttpsError("failed-precondition", `Freeze rejected: ${plan.reason}`);
      }

      const freezeRef = db.collection("financialFreezeRecords").doc(plan.freezeId);
      const existingFreeze = await tx.get(freezeRef);
      if (existingFreeze.exists) {
        return { duplicate: true, freezeId: plan.freezeId, ...existingFreeze.data() };
      }

      const caseId = `case_${plan.idempotencyKey}`;
      const caseRef = db.collection("financialInvestigations").doc(caseId);
      const auditRef = db.collection("ownerFinancialAuditLogs").doc(`ofa_${plan.freezeId}`);
      const notifRef = userRef.collection("notifications").doc(`nf_${plan.freezeId}`);

      tx.update(userRef, {
        coinsBalance: plan.nextState.availableCoins,
        frozenCoins: plan.nextState.frozenCoins,
        frozenRechargeCoins: plan.nextState.frozenRechargeCoins,
        withdrawalDiamonds: plan.nextState.availableDiamonds,
        rewardPointsBalance: plan.nextState.availableDiamonds,
        frozenDiamonds: plan.nextState.frozenDiamonds,
        frozenWithdrawalDiamonds: plan.nextState.frozenWithdrawalDiamonds,
        financialFreezeActive: plan.nextState.financialFreezeActive,
        financialFreezeMode: plan.nextState.financialFreezeMode,
        coinFreezeActive: plan.nextState.coinFreezeActive,
        diamondFreezeActive: plan.nextState.diamondFreezeActive,
        completeFinancialFreeze: plan.nextState.completeFinancialFreeze,
        financialFreezeReason: plan.reason,
        financialFreezeCaseId: caseId,
        financialFrozenAtMillis: nowMs,
        updatedAt: FieldValue.serverTimestamp(),
      });

      tx.set(freezeRef, {
        freezeId: plan.freezeId,
        targetUid: cleanTargetUid,
        targetAppId: String(u.lalaId || cleanTargetUid).slice(0, 64),
        targetName: String(u.displayName || "User").slice(0, 60),
        targetAccountType: String(u.role || "user").slice(0, 32),
        ownerUid: owner.uid,
        freezeMode: plan.freezeMode,
        amountMode: plan.amountMode,
        assetType: plan.assetType,
        frozenCoinsAmount: plan.coinsFrozenDelta,
        frozenRechargeCoinsAmount: plan.rechargeCoinsFrozenDelta,
        frozenDiamondsAmount: plan.diamondsFrozenDelta,
        frozenWithdrawalDiamondsAmount: plan.withdrawalDiamondsFrozenDelta,
        status: "active",
        reason: plan.reason,
        investigationCategory: plan.investigationCategory,
        investigationCaseId: caseId,
        relatedTransactionId: plan.relatedTransactionId,
        unfreezeReason: "",
        unfrozenAtMillis: 0,
        createdAtMillis: nowMs,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });

      tx.set(caseRef, {
        caseId,
        targetUid: cleanTargetUid,
        targetAppId: String(u.lalaId || cleanTargetUid).slice(0, 64),
        targetName: String(u.displayName || "User").slice(0, 60),
        targetAccountType: String(u.role || "user").slice(0, 32),
        ownerUid: owner.uid,
        category: plan.investigationCategory,
        status: "pending",
        restrictionStatus: plan.effectiveMode,
        reason: plan.reason,
        internalNotes: String(internalNotes || "").trim().slice(0, 1000),
        relatedTransactionId: plan.relatedTransactionId,
        privateEvidenceUrls: safeEvidence,
        humanReviewRequired: true,
        createdAtMillis: nowMs,
        updatedAtMillis: nowMs,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });

      tx.set(
        auditRef,
        buildOwnerFinancialAuditRecord({
          actionId: `ofa_${plan.freezeId}`,
          ownerUid: owner.uid,
          targetUid: cleanTargetUid,
          targetAppId: String(u.lalaId || cleanTargetUid),
          actionType: plan.actionType,
          assetType: plan.assetType,
          amount: plan.coinsFrozenDelta + plan.diamondsFrozenDelta,
          previousStatus: plan.previousState.financialFreezeMode,
          newStatus: plan.nextState.financialFreezeMode,
          reason: plan.reason,
          relatedTransactionId: plan.relatedTransactionId || plan.freezeId,
          idempotencyKey: plan.idempotencyKey,
          createdAtMillis: nowMs,
          serverTimestampValue: FieldValue.serverTimestamp(),
        })
      );

      tx.set(notifRef, {
        userId: cleanTargetUid,
        category: "account_security",
        title: "Financial Security Restriction Notice",
        body: `A temporary financial security hold (${plan.freezeMode.replace(/_/g, " ")}) has been placed on your wallet pending review.`,
        verifiedOfficial: true,
        read: false,
        createdAt: FieldValue.serverTimestamp(),
      });

      return {
        duplicate: false,
        freezeId: plan.freezeId,
        caseId,
        nextState: plan.nextState,
        coinsFrozenDelta: plan.coinsFrozenDelta,
        diamondsFrozenDelta: plan.diamondsFrozenDelta,
      };
    });

    return { ok: true, ...result };
  }
);

/**
 * Owner-only atomic unfreeze with mandatory reason, full linkage to original freeze,
 * append-only audit log, and real-time wallet sync.
 */
exports.ownerUnfreezeAccountAssets = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const owner = requireVerifiedOwner(request);
    const {
      targetUid,
      unfreezeOption = "unfreeze_entire_account",
      specificAmount = 0,
      reason = "",
      originalFreezeId = "",
      idempotencyKey = "",
      confirmedByOwner = false,
    } = request.data || {};

    if (!confirmedByOwner) {
      throw new HttpsError("failed-precondition", "Explicit Owner confirmation is required before unfreezing.");
    }
    const cleanTargetUid = String(targetUid || "").trim();
    if (!cleanTargetUid) throw new HttpsError("invalid-argument", "targetUid is required.");

    const userRef = db.collection("users").doc(cleanTargetUid);
    const nowMs = Date.now();

    const result = await db.runTransaction(async (tx) => {
      const userSnap = await tx.get(userRef);
      if (!userSnap.exists) throw new HttpsError("not-found", "Target account not found.");
      const u = userSnap.data() || {};

      const plan = computeUnfreezePlan({
        userDoc: u,
        unfreezeOption,
        specificAmount,
        reason,
        originalFreezeId,
        idempotencyKey: idempotencyKey || `${owner.uid}_${cleanTargetUid}_${nowMs}`,
      });
      if (!plan.ok) {
        throw new HttpsError("failed-precondition", `Unfreeze rejected: ${plan.reason}`);
      }

      const auditRef = db.collection("ownerFinancialAuditLogs").doc(`ofa_${plan.unfreezeId}`);
      const existingAudit = await tx.get(auditRef);
      if (existingAudit.exists) {
        return { duplicate: true, unfreezeId: plan.unfreezeId, ...existingAudit.data() };
      }

      tx.update(userRef, {
        coinsBalance: plan.nextState.availableCoins,
        frozenCoins: plan.nextState.frozenCoins,
        frozenRechargeCoins: plan.nextState.frozenRechargeCoins,
        withdrawalDiamonds: plan.nextState.availableDiamonds,
        rewardPointsBalance: plan.nextState.availableDiamonds,
        frozenDiamonds: plan.nextState.frozenDiamonds,
        frozenWithdrawalDiamonds: plan.nextState.frozenWithdrawalDiamonds,
        financialFreezeActive: plan.nextState.financialFreezeActive,
        financialFreezeMode: plan.nextState.financialFreezeMode,
        coinFreezeActive: plan.nextState.coinFreezeActive,
        diamondFreezeActive: plan.nextState.diamondFreezeActive,
        completeFinancialFreeze: plan.nextState.completeFinancialFreeze,
        financialFreezeReason: plan.nextState.financialFreezeActive ? String(u.financialFreezeReason || "") : "",
        updatedAt: FieldValue.serverTimestamp(),
      });

      if (plan.originalFreezeId) {
        const origRef = db.collection("financialFreezeRecords").doc(plan.originalFreezeId);
        const origSnap = await tx.get(origRef);
        if (origSnap.exists) {
          tx.update(origRef, {
            status: plan.nextState.financialFreezeActive ? "partially_unfrozen" : "unfrozen",
            unfreezeReason: plan.reason,
            unfrozenAtMillis: nowMs,
            updatedAt: FieldValue.serverTimestamp(),
          });
        }
      }

      tx.set(
        auditRef,
        buildOwnerFinancialAuditRecord({
          actionId: `ofa_${plan.unfreezeId}`,
          ownerUid: owner.uid,
          targetUid: cleanTargetUid,
          targetAppId: String(u.lalaId || cleanTargetUid),
          actionType: "account_unfreeze",
          assetType: plan.assetType,
          amount: plan.coinsUnfrozenDelta + plan.diamondsUnfrozenDelta,
          previousStatus: plan.previousMode,
          newStatus: plan.nextMode,
          reason: plan.reason,
          relatedTransactionId: plan.originalFreezeId || plan.unfreezeId,
          idempotencyKey: plan.idempotencyKey,
          createdAtMillis: nowMs,
          serverTimestampValue: FieldValue.serverTimestamp(),
        })
      );

      tx.set(userRef.collection("notifications").doc(`nf_${plan.unfreezeId}`), {
        userId: cleanTargetUid,
        category: "account_security",
        title: "Wallet Restriction Updated",
        body: plan.nextState.financialFreezeActive
          ? "Selected frozen balances have been released back to your available wallet."
          : "All financial restrictions on your wallet have been lifted.",
        verifiedOfficial: true,
        read: false,
        createdAt: FieldValue.serverTimestamp(),
      });

      return {
        duplicate: false,
        unfreezeId: plan.unfreezeId,
        nextState: plan.nextState,
        coinsUnfrozenDelta: plan.coinsUnfrozenDelta,
        diamondsUnfrozenDelta: plan.diamondsUnfrozenDelta,
      };
    });

    return { ok: true, ...result };
  }
);

/**
 * Owner-only atomic Coin & Diamond Recovery (supports full and partial recovery,
 * never creates negative balances, never alters historical transactions).
 */
exports.ownerRecoverAccountAssets = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const owner = requireVerifiedOwner(request);
    const {
      sourceUid,
      assetType,
      originalTransactionId,
      originalCreditedAmount = 0,
      requestedRecoveryAmount = 0,
      includeFrozen = true,
      allowPartialRecovery = true,
      reason = "",
      idempotencyKey = "",
      confirmedByOwner = false,
    } = request.data || {};

    if (!confirmedByOwner) {
      throw new HttpsError("failed-precondition", "Explicit Owner confirmation is required to execute recovery.");
    }
    const cleanSourceUid = String(sourceUid || "").trim();
    const cleanTxId = String(originalTransactionId || "").trim();
    if (!cleanSourceUid || !cleanTxId) {
      throw new HttpsError("invalid-argument", "sourceUid and originalTransactionId are required.");
    }

    const userRef = db.collection("users").doc(cleanSourceUid);
    const txLedgerRef = db.collection("coinEconomyLedger").doc(cleanTxId);
    const nowMs = Date.now();
    const cleanAsset = String(assetType || "").trim().toUpperCase();
    const poolDocId = cleanAsset === "DIAMONDS" ? "diamonds" : "coins";
    const poolRef = db.collection("financialRecoveryPool").doc(poolDocId);

    const priorRecoveriesSnap = await db
      .collection("financialRecoveryRecords")
      .where("originalTransactionId", "==", cleanTxId)
      .get();
    const alreadyRecoveredForTx = priorRecoveriesSnap.docs.reduce(
      (sum, d) => sum + (Number(d.data().recoveredAmount) || 0),
      0
    );

    const result = await db.runTransaction(async (tx) => {
      const [userSnap, ledgerSnap, poolSnap] = await Promise.all([
        tx.get(userRef),
        tx.get(txLedgerRef),
        tx.get(poolRef),
      ]);
      if (!userSnap.exists) throw new HttpsError("not-found", "Source account not found.");
      const u = userSnap.data() || {};

      // Verify original transaction amount from authoritative ledger if present
      let verifiedOriginalAmount = Math.floor(Number(originalCreditedAmount) || 0);
      if (ledgerSnap.exists) {
        const lg = ledgerSnap.data() || {};
        verifiedOriginalAmount =
          cleanAsset === "DIAMONDS"
            ? Number(lg.diamondAmount || verifiedOriginalAmount)
            : Number(lg.coinAmount || verifiedOriginalAmount);
      }

      const plan = computeRecoveryPlan({
        userDoc: u,
        assetType: cleanAsset,
        originalTransactionId: cleanTxId,
        originalCreditedAmount: verifiedOriginalAmount,
        alreadyRecoveredForTx,
        requestedRecoveryAmount,
        includeFrozen: includeFrozen !== false,
        allowPartialRecovery: allowPartialRecovery !== false,
        reason,
        idempotencyKey: idempotencyKey || `${owner.uid}_${cleanTxId}_${nowMs}`,
      });

      if (!plan.ok) {
        throw new HttpsError("failed-precondition", `Recovery rejected: ${plan.reason}`, {
          recoverableAmount: plan.recoverableAmount || 0,
          unrecoverableAmount: plan.unrecoverableAmount || 0,
        });
      }

      const recRef = db.collection("financialRecoveryRecords").doc(plan.recoveryId);
      const existingRec = await tx.get(recRef);
      if (existingRec.exists) {
        return { duplicate: true, recoveryId: plan.recoveryId, ...existingRec.data() };
      }

      if (plan.assetType === "COINS") {
        tx.update(userRef, {
          coinsBalance: plan.nextState.availableCoins,
          frozenCoins: plan.nextState.frozenCoins,
          frozenRechargeCoins: plan.nextState.frozenRechargeCoins,
          updatedAt: FieldValue.serverTimestamp(),
        });
      } else {
        tx.update(userRef, {
          withdrawalDiamonds: plan.nextState.availableDiamonds,
          rewardPointsBalance: plan.nextState.availableDiamonds,
          frozenDiamonds: plan.nextState.frozenDiamonds,
          frozenWithdrawalDiamonds: plan.nextState.frozenWithdrawalDiamonds,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }

      const prevPoolAvail = poolSnap.exists ? Number(poolSnap.data().availableBalance || 0) : 0;
      const prevPoolRec = poolSnap.exists ? Number(poolSnap.data().totalRecovered || 0) : 0;
      const prevPoolTrans = poolSnap.exists ? Number(poolSnap.data().totalTransferred || 0) : 0;

      tx.set(
        poolRef,
        {
          assetType: plan.assetType,
          availableBalance: prevPoolAvail + plan.recoveredAmount,
          totalRecovered: prevPoolRec + plan.recoveredAmount,
          totalTransferred: prevPoolTrans,
          updatedAtMillis: nowMs,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );

      tx.set(recRef, {
        recoveryId: plan.recoveryId,
        ownerUid: owner.uid,
        sourceUid: cleanSourceUid,
        sourceAppId: String(u.lalaId || cleanSourceUid).slice(0, 64),
        sourceName: String(u.displayName || "User").slice(0, 60),
        originalTransactionId: plan.originalTransactionId,
        assetType: plan.assetType,
        originalAmount: plan.originalAmount,
        recoveredAmount: plan.recoveredAmount,
        unrecoverableAmount: plan.unrecoverableAmount,
        transferredAmount: 0,
        partialRecovery: plan.partialRecovery,
        status: "recovered",
        reason: plan.reason,
        idempotencyKey: plan.idempotencyKey,
        createdAtMillis: nowMs,
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });

      tx.set(
        db.collection("coinEconomyLedger").doc(plan.recoveryId),
        buildEconomyLedgerEntry({
          txId: plan.recoveryId,
          senderUid: cleanSourceUid,
          senderName: String(u.displayName || "User"),
          receiverUid: owner.uid,
          receiverName: "Owner Recovery Pool",
          transactionType: plan.assetType === "COINS" ? "coin_recovery" : "diamond_recovery",
          coinAmount: plan.assetType === "COINS" ? plan.recoveredAmount : 0,
          diamondAmount: plan.assetType === "DIAMONDS" ? plan.recoveredAmount : 0,
          previousBalance:
            plan.assetType === "COINS"
              ? Number(u.coinsBalance || 0)
              : Number(u.withdrawalDiamonds ?? u.rewardPointsBalance ?? 0),
          newBalance:
            plan.assetType === "COINS"
              ? plan.nextState.availableCoins
              : plan.nextState.availableDiamonds,
          currency: plan.assetType,
          status: "completed",
          note: `Owner recovery for tx ${plan.originalTransactionId}: ${plan.reason}`,
          createdAtMillis: nowMs,
          serverTimestampValue: FieldValue.serverTimestamp(),
        })
      );

      tx.set(
        db.collection("ownerFinancialAuditLogs").doc(`ofa_${plan.recoveryId}`),
        buildOwnerFinancialAuditRecord({
          actionId: `ofa_${plan.recoveryId}`,
          ownerUid: owner.uid,
          targetUid: cleanSourceUid,
          targetAppId: String(u.lalaId || cleanSourceUid),
          actionType: plan.actionType,
          assetType: plan.assetType,
          amount: plan.recoveredAmount,
          previousStatus: `orig=${plan.originalAmount}`,
          newStatus: plan.partialRecovery
            ? `partial_recovered=${plan.recoveredAmount},unrecoverable=${plan.unrecoverableAmount}`
            : `recovered=${plan.recoveredAmount}`,
          reason: plan.reason,
          relatedTransactionId: plan.originalTransactionId,
          idempotencyKey: plan.idempotencyKey,
          createdAtMillis: nowMs,
          serverTimestampValue: FieldValue.serverTimestamp(),
        })
      );

      return {
        duplicate: false,
        recoveryId: plan.recoveryId,
        recoveredAmount: plan.recoveredAmount,
        unrecoverableAmount: plan.unrecoverableAmount,
        partialRecovery: plan.partialRecovery,
        poolBalanceAfter: prevPoolAvail + plan.recoveredAmount,
      };
    });

    return { ok: true, ...result };
  }
);

/**
 * Owner-only atomic Transfer of Recovered Balances to a verified compatible wallet.
 */
exports.ownerTransferRecoveredAssets = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const owner = requireVerifiedOwner(request);
    const {
      recipientUid,
      assetType,
      destinationWalletType,
      destinationWallet,
      transferAmount,
      amount,
      recoveryId = "",
      relatedRecoveryId = "",
      reason = "",
      idempotencyKey = "",
      confirmedByOwner = false,
    } = request.data || {};
    const resolvedDestWallet = destinationWalletType || destinationWallet || "";
    const resolvedTransferAmount = transferAmount ?? amount ?? 0;
    const resolvedRecoveryId = recoveryId || relatedRecoveryId || "";

    if (!confirmedByOwner) {
      throw new HttpsError("failed-precondition", "Explicit Owner confirmation is required to transfer recovered balances.");
    }
    const cleanRecipientUid = String(recipientUid || "").trim();
    const cleanAsset = String(assetType || "").trim().toUpperCase();
    const poolDocId = cleanAsset === "DIAMONDS" ? "diamonds" : "coins";
    const poolRef = db.collection("financialRecoveryPool").doc(poolDocId);
    const recipientRef = db.collection("users").doc(cleanRecipientUid);
    const sellerRef = db.collection("coinSellers").doc(cleanRecipientUid);
    const agentWalletRef = db.collection("agentWallets").doc(cleanRecipientUid);
    const nowMs = Date.now();

    const result = await db.runTransaction(async (tx) => {
      const [poolSnap, recipientSnap, sellerSnap, agentWalletSnap] = await Promise.all([
        tx.get(poolRef),
        tx.get(recipientRef),
        tx.get(sellerRef),
        tx.get(agentWalletRef),
      ]);
      if (!recipientSnap.exists) throw new HttpsError("not-found", "Recipient account not found.");
      const poolAvail = poolSnap.exists ? Number(poolSnap.data().availableBalance || 0) : 0;
      const recipient = recipientSnap.data() || {};

      const plan = computeRecoveredTransferPlan({
        assetType: cleanAsset,
        destinationWalletType: resolvedDestWallet,
        poolAvailableAmount: poolAvail,
        transferAmount: resolvedTransferAmount,
        recipientUid: cleanRecipientUid,
        recipientUserDoc: recipient,
        reason,
        idempotencyKey: idempotencyKey || `${owner.uid}_${cleanRecipientUid}_${nowMs}`,
      });
      if (!plan.ok) {
        throw new HttpsError("failed-precondition", `Recovered transfer rejected: ${plan.reason}`);
      }

      const auditRef = db.collection("ownerFinancialAuditLogs").doc(`ofa_${plan.transferId}`);
      if ((await tx.get(auditRef)).exists) {
        return { duplicate: true, transferId: plan.transferId };
      }

      if (plan.destinationWalletType === "coin_seller_inventory" && !sellerSnap.exists) {
        throw new HttpsError("failed-precondition", "Recipient is not a registered Coin Seller.");
      }

      // Deduct from recovery pool
      tx.set(
        poolRef,
        {
          assetType: plan.assetType,
          availableBalance: plan.poolRemainingAfter,
          totalTransferred: (poolSnap.exists ? Number(poolSnap.data().totalTransferred || 0) : 0) + plan.amount,
          updatedAtMillis: nowMs,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );

      // Credit strictly the compatible wallet type
      let prevBal = 0;
      let nextBal = 0;
      switch (plan.destinationWalletType) {
        case "user_wallet":
          prevBal = Number(recipient.coinsBalance || 0);
          nextBal = prevBal + plan.amount;
          tx.update(recipientRef, { coinsBalance: nextBal, updatedAt: FieldValue.serverTimestamp() });
          break;
        case "coin_trading_wallet":
          prevBal = Number(recipient.tradableCoinsBalance || 0);
          nextBal = prevBal + plan.amount;
          tx.update(recipientRef, { tradableCoinsBalance: nextBal, updatedAt: FieldValue.serverTimestamp() });
          break;
        case "coin_seller_inventory":
          prevBal = Number(sellerSnap.data().coinBalance ?? sellerSnap.data().stockBalance ?? 0);
          nextBal = prevBal + plan.amount;
          tx.update(sellerRef, { coinBalance: nextBal, stockBalance: nextBal, updatedAt: FieldValue.serverTimestamp() });
          break;
        case "agent_wallet":
          prevBal = agentWalletSnap.exists ? Number(agentWalletSnap.data().availableCoins || 0) : 0;
          nextBal = prevBal + plan.amount;
          tx.set(
            agentWalletRef,
            {
              agentUid: cleanRecipientUid,
              availableCoins: nextBal,
              totalEarnedCoins: (agentWalletSnap.exists ? Number(agentWalletSnap.data().totalEarnedCoins || 0) : 0) + plan.amount,
              updatedAt: FieldValue.serverTimestamp(),
            },
            { merge: true }
          );
          break;
        case "eligible_diamond_wallet":
          prevBal = Number(recipient.withdrawalDiamonds ?? recipient.rewardPointsBalance ?? 0);
          nextBal = prevBal + plan.amount;
          tx.update(recipientRef, {
            withdrawalDiamonds: nextBal,
            rewardPointsBalance: nextBal,
            updatedAt: FieldValue.serverTimestamp(),
          });
          break;
      }

      if (resolvedRecoveryId) {
        const recRef = db.collection("financialRecoveryRecords").doc(String(resolvedRecoveryId));
        const recSnap = await tx.get(recRef);
        if (recSnap.exists) {
          const rec = recSnap.data() || {};
          const nextTransferred = (Number(rec.transferredAmount) || 0) + plan.amount;
          tx.update(recRef, {
            transferredAmount: nextTransferred,
            status: nextTransferred >= (Number(rec.recoveredAmount) || 0) ? "transferred" : "partially_transferred",
            updatedAt: FieldValue.serverTimestamp(),
          });
        }
      }

      tx.set(
        db.collection("coinEconomyLedger").doc(plan.transferId),
        buildEconomyLedgerEntry({
          txId: plan.transferId,
          senderUid: owner.uid,
          senderName: "Owner Recovery Pool",
          receiverUid: cleanRecipientUid,
          receiverName: String(recipient.displayName || "User"),
          transactionType: "recovered_balance_transfer",
          coinAmount: plan.assetType === "COINS" ? plan.amount : 0,
          diamondAmount: plan.assetType === "DIAMONDS" ? plan.amount : 0,
          previousBalance: prevBal,
          newBalance: nextBal,
          currency: plan.assetType,
          status: "completed",
          note: `Recovered ${plan.assetType} transfer to ${plan.destinationWalletType}: ${plan.reason}`,
          createdAtMillis: nowMs,
          serverTimestampValue: FieldValue.serverTimestamp(),
        })
      );

      tx.set(
        auditRef,
        buildOwnerFinancialAuditRecord({
          actionId: `ofa_${plan.transferId}`,
          ownerUid: owner.uid,
          targetUid: cleanRecipientUid,
          targetAppId: String(recipient.lalaId || cleanRecipientUid),
          actionType: plan.assetType === "COINS" ? "coin_transfer" : "diamond_transfer",
          assetType: plan.assetType,
          amount: plan.amount,
          previousStatus: `pool=${poolAvail},dest=${plan.destinationWalletType}`,
          newStatus: `pool=${plan.poolRemainingAfter},bal=${nextBal}`,
          reason: plan.reason,
          relatedTransactionId: String(resolvedRecoveryId || plan.transferId),
          idempotencyKey: plan.idempotencyKey,
          createdAtMillis: nowMs,
          serverTimestampValue: FieldValue.serverTimestamp(),
        })
      );

      return {
        duplicate: false,
        transferId: plan.transferId,
        amount: plan.amount,
        previousBalance: prevBal,
        newBalance: nextBal,
        poolRemainingAfter: plan.poolRemainingAfter,
      };
    });

    return { ok: true, ...result };
  }
);

/**
 * Owner-only Coin & Diamond Generator — NEVER counted as customer recharge revenue.
 */
exports.ownerGenerateFinancialAssets = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const owner = requireVerifiedOwner(request);
    const {
      targetUid,
      assetType,
      destinationWalletType,
      destinationWallet,
      amount,
      reason = "",
      idempotencyKey = "",
      confirmedByOwner = false,
    } = request.data || {};
    const resolvedDestWallet = destinationWalletType || destinationWallet || "";

    if (!confirmedByOwner) {
      throw new HttpsError("failed-precondition", "Explicit Owner confirmation is required for asset generation.");
    }
    const cleanUid = String(targetUid || "").trim();
    if (!cleanUid) throw new HttpsError("invalid-argument", "targetUid is required.");

    const userRef = db.collection("users").doc(cleanUid);
    const sellerRef = db.collection("coinSellers").doc(cleanUid);
    const agentWalletRef = db.collection("agentWallets").doc(cleanUid);
    const nowMs = Date.now();

    const result = await db.runTransaction(async (tx) => {
      const [userSnap, sellerSnap, agentWalletSnap] = await Promise.all([
        tx.get(userRef),
        tx.get(sellerRef),
        tx.get(agentWalletRef),
      ]);
      if (!userSnap.exists) throw new HttpsError("not-found", "Target account not found.");
      const u = userSnap.data() || {};

      let curBal = 0;
      const dest = String(resolvedDestWallet || "").trim().toLowerCase();
      if (dest === "user_wallet") curBal = Number(u.coinsBalance || 0);
      else if (dest === "coin_trading_wallet") curBal = Number(u.tradableCoinsBalance || 0);
      else if (dest === "coin_seller_inventory") {
        if (!sellerSnap.exists) throw new HttpsError("failed-precondition", "Target is not a Coin Seller.");
        curBal = Number(sellerSnap.data().coinBalance ?? sellerSnap.data().stockBalance ?? 0);
      } else if (dest === "agent_wallet") {
        curBal = agentWalletSnap.exists ? Number(agentWalletSnap.data().availableCoins || 0) : 0;
      } else if (dest === "eligible_diamond_wallet") {
        curBal = Number(u.withdrawalDiamonds ?? u.rewardPointsBalance ?? 0);
      }

      const plan = computeOwnerAssetGenerationPlan({
        assetType,
        destinationWalletType: dest,
        amount,
        currentBalance: curBal,
        reason,
        idempotencyKey: idempotencyKey || `${owner.uid}_${cleanUid}_${nowMs}`,
      });
      if (!plan.ok) {
        throw new HttpsError("failed-precondition", `Generation rejected: ${plan.reason}`);
      }

      const auditRef = db.collection("ownerFinancialAuditLogs").doc(`ofa_${plan.txId}`);
      if ((await tx.get(auditRef)).exists) {
        return { duplicate: true, txId: plan.txId };
      }

      if (dest === "user_wallet") {
        tx.update(userRef, { coinsBalance: plan.newBalance, updatedAt: FieldValue.serverTimestamp() });
      } else if (dest === "coin_trading_wallet") {
        tx.update(userRef, { tradableCoinsBalance: plan.newBalance, updatedAt: FieldValue.serverTimestamp() });
      } else if (dest === "coin_seller_inventory") {
        tx.update(sellerRef, { coinBalance: plan.newBalance, stockBalance: plan.newBalance, updatedAt: FieldValue.serverTimestamp() });
      } else if (dest === "agent_wallet") {
        tx.set(
          agentWalletRef,
          { agentUid: cleanUid, availableCoins: plan.newBalance, updatedAt: FieldValue.serverTimestamp() },
          { merge: true }
        );
      } else if (dest === "eligible_diamond_wallet") {
        tx.update(userRef, {
          withdrawalDiamonds: plan.newBalance,
          rewardPointsBalance: plan.newBalance,
          updatedAt: FieldValue.serverTimestamp(),
        });
      }

      tx.set(db.collection("coinEconomyLedger").doc(plan.txId), {
        ...buildEconomyLedgerEntry({
          txId: plan.txId,
          senderUid: owner.uid,
          senderName: owner.name,
          receiverUid: cleanUid,
          receiverName: String(u.displayName || "User"),
          transactionType: plan.actionType,
          coinAmount: plan.assetType === "COINS" ? plan.amount : 0,
          diamondAmount: plan.assetType === "DIAMONDS" ? plan.amount : 0,
          previousBalance: plan.previousBalance,
          newBalance: plan.newBalance,
          currency: plan.assetType,
          status: "completed",
          note: `[OWNER GENERATED • NON-REVENUE] ${plan.reason}`,
          createdAtMillis: nowMs,
          serverTimestampValue: FieldValue.serverTimestamp(),
        }),
        isCustomerRevenue: false,
        revenueClassification: "owner_generated_non_revenue",
      });

      tx.set(
        auditRef,
        buildOwnerFinancialAuditRecord({
          actionId: `ofa_${plan.txId}`,
          ownerUid: owner.uid,
          targetUid: cleanUid,
          targetAppId: String(u.lalaId || cleanUid),
          actionType: plan.actionType,
          assetType: plan.assetType,
          amount: plan.amount,
          previousStatus: `bal=${plan.previousBalance}`,
          newStatus: `bal=${plan.newBalance},non_revenue`,
          reason: plan.reason,
          relatedTransactionId: plan.txId,
          idempotencyKey: plan.idempotencyKey,
          createdAtMillis: nowMs,
          serverTimestampValue: FieldValue.serverTimestamp(),
        })
      );

      return {
        duplicate: false,
        txId: plan.txId,
        previousBalance: plan.previousBalance,
        newBalance: plan.newBalance,
        isCustomerRevenue: false,
      };
    });

    return { ok: true, ...result };
  }
);

/**
 * Owner-only Fraud Investigation status & private evidence update (append-only audit recorded).
 */
exports.ownerUpdateInvestigationCase = onCall(
  { region: "asia-southeast1" },
  async (request) => {
    const owner = requireVerifiedOwner(request);
    const {
      caseId,
      status = "under_review",
      internalNotes = "",
      evidenceUrls = null,
      reason = "",
    } = request.data || {};
    const cleanCaseId = String(caseId || "").trim();
    if (!cleanCaseId || !["pending", "under_review", "completed", "dismissed"].includes(status)) {
      throw new HttpsError("invalid-argument", "Valid caseId and status required.");
    }
    const cleanReason = String(reason || `Case status updated to ${status}`).trim().slice(0, 300);
    const caseRef = db.collection("financialInvestigations").doc(cleanCaseId);
    const nowMs = Date.now();

    await db.runTransaction(async (tx) => {
      const snap = await tx.get(caseRef);
      if (!snap.exists) throw new HttpsError("not-found", "Investigation case not found.");
      const prev = snap.data() || {};
      const patch = {
        status,
        internalNotes: String(internalNotes || prev.internalNotes || "").trim().slice(0, 1000),
        updatedAtMillis: nowMs,
        updatedAt: FieldValue.serverTimestamp(),
      };
      if (Array.isArray(evidenceUrls)) {
        patch.privateEvidenceUrls = evidenceUrls
          .map((u) => String(u || "").trim())
          .filter((u) => u.length > 0 && u.length <= 2000)
          .slice(0, 10);
      }
      tx.update(caseRef, patch);

      const auditId = `ofa_inv_${cleanCaseId}_${nowMs}`;
      tx.set(
        db.collection("ownerFinancialAuditLogs").doc(auditId),
        buildOwnerFinancialAuditRecord({
          actionId: auditId,
          ownerUid: owner.uid,
          targetUid: String(prev.targetUid || ""),
          targetAppId: String(prev.targetAppId || ""),
          actionType: "investigation_status_change",
          assetType: "ALL",
          amount: 0,
          previousStatus: String(prev.status || "pending"),
          newStatus: status,
          reason: cleanReason,
          relatedTransactionId: String(prev.relatedTransactionId || cleanCaseId),
          idempotencyKey: auditId,
          createdAtMillis: nowMs,
          serverTimestampValue: FieldValue.serverTimestamp(),
        })
      );
    });

    return { ok: true, caseId: cleanCaseId, status };
  }
);

// ============================================================================
// SERVER-AUTHORITATIVE PK BATTLE SYSTEM (Random PK, Direct Invite, Live Scores,
// ZegoCloud Stream Pairing, Timer Authority, Cleanup & Crash Recovery)
// ============================================================================
const pkBattleFunctions = createPkBattleFunctions({
  db,
  databaseId: DATABASE_ID,
  requireActiveAccount,
  isVerifiedCeoToken,
});
Object.assign(exports, pkBattleFunctions);

// ============================================================================
// SERVER-AUTHORITATIVE AUDIO & VIDEO LIVE STREAMING + ZEGOCLOUD TOKEN04 SYSTEM
// ============================================================================
const liveStreamingFunctions = createLiveStreamingFunctions({
  db,
  requireActiveAccount,
  dispatchFcmToUsers,
  buildHostLivePushPayload,
});
Object.assign(exports, liveStreamingFunctions);









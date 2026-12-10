import {
  collection,
  doc,
  limit,
  onSnapshot,
  orderBy,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
  updateDoc,
  type Unsubscribe,
} from "firebase/firestore";
import { getFirebaseServices } from "./firebase";
import { callCloudFn, saveGlobalSettings } from "./adminService";
import {
  createDefaultPlatformPolicy,
  validatePolicyBeforePublish,
  type ExchangeTransactionRecord,
  type GoldenHostApplicationRecord,
  type HostViolationRecord,
  type PlatformPolicyConfig,
  type PolicyAuditLogRecord,
  type WithdrawalSixStatus,
} from "../types/policy";

function toMillis(val: unknown): number {
  if (typeof val === "number" && Number.isFinite(val)) return val;
  if (val && typeof val === "object" && "toMillis" in val && typeof (val as { toMillis: () => number }).toMillis === "function") {
    return (val as { toMillis: () => number }).toMillis();
  }
  return 0;
}

function mergeWithDefaults(raw: Partial<PlatformPolicyConfig> | undefined): PlatformPolicyConfig {
  const def = createDefaultPlatformPolicy();
  if (!raw) return def;
  return {
    ...def,
    ...raw,
    agentLevels: Array.isArray(raw.agentLevels) && raw.agentLevels.length === 5 ? raw.agentLevels : def.agentLevels,
    agencyPolicy: { ...def.agencyPolicy, ...(raw.agencyPolicy || {}) },
    hostPolicy: { ...def.hostPolicy, ...(raw.hostPolicy || {}) },
    giftDistribution: { ...def.giftDistribution, ...(raw.giftDistribution || {}) },
    exchangePolicy: {
      ...def.exchangePolicy,
      ...(raw.exchangePolicy || {}),
      tiers: Array.isArray(raw.exchangePolicy?.tiers) && raw.exchangePolicy.tiers.length > 0 ? raw.exchangePolicy.tiers : def.exchangePolicy.tiers,
    },
    revenueTopUpPolicy: { ...def.revenueTopUpPolicy, ...(raw.revenueTopUpPolicy || {}) },
    withdrawalPolicy: {
      ...def.withdrawalPolicy,
      ...(raw.withdrawalPolicy || {}),
      currencyRatesPerUsd: { ...def.withdrawalPolicy.currencyRatesPerUsd, ...(raw.withdrawalPolicy?.currencyRatesPerUsd || {}) },
      paymentMethods:
        Array.isArray(raw.withdrawalPolicy?.paymentMethods) && raw.withdrawalPolicy.paymentMethods.length > 0
          ? raw.withdrawalPolicy.paymentMethods
          : def.withdrawalPolicy.paymentMethods,
    },
    taskPolicy: {
      ...def.taskPolicy,
      ...(raw.taskPolicy || {}),
      goldenHostTiers:
        Array.isArray(raw.taskPolicy?.goldenHostTiers) && raw.taskPolicy.goldenHostTiers.length > 0
          ? raw.taskPolicy.goldenHostTiers
          : def.taskPolicy.goldenHostTiers,
      sevenDayTaskLevels:
        Array.isArray(raw.taskPolicy?.sevenDayTaskLevels) && raw.taskPolicy.sevenDayTaskLevels.length > 0
          ? raw.taskPolicy.sevenDayTaskLevels
          : def.taskPolicy.sevenDayTaskLevels,
      tasks: Array.isArray(raw.taskPolicy?.tasks) && raw.taskPolicy.tasks.length > 0 ? raw.taskPolicy.tasks : def.taskPolicy.tasks,
    },
    referralPolicy: { ...def.referralPolicy, ...(raw.referralPolicy || {}) },
    bdPolicy: {
      ...def.bdPolicy,
      ...(raw.bdPolicy || {}),
      tiers: Array.isArray(raw.bdPolicy?.tiers) && raw.bdPolicy.tiers.length > 0 ? raw.bdPolicy.tiers : def.bdPolicy.tiers,
    },
    leaderboardPolicy: { ...def.leaderboardPolicy, ...(raw.leaderboardPolicy || {}) },
    updatedAtMillis: toMillis((raw as Record<string, unknown>).updatedAt ?? raw.updatedAtMillis),
  };
}

export function subscribeActivePolicy(cb: (policy: PlatformPolicyConfig, existsInDb: boolean) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(
    doc(db, "platform_policy_configs", "active"),
    (snap) => {
      if (!snap.exists()) {
        cb(createDefaultPlatformPolicy(), false);
        return;
      }
      cb(mergeWithDefaults(snap.data() as Partial<PlatformPolicyConfig>), true);
    },
    () => cb(createDefaultPlatformPolicy(), false)
  );
}

export function subscribePolicyDraft(cb: (draft: PlatformPolicyConfig | null) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(
    doc(db, "platform_policy_configs", "draft"),
    (snap) => {
      if (!snap.exists()) {
        cb(null);
        return;
      }
      cb(mergeWithDefaults(snap.data() as Partial<PlatformPolicyConfig>));
    },
    () => cb(null)
  );
}

export function subscribePolicyAuditLogs(cb: (logs: PolicyAuditLogRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  const q = query(collection(db, "policy_audit_logs"), orderBy("createdAtMillis", "desc"), limit(100));
  return onSnapshot(
    q,
    (snap) => {
      cb(
        snap.docs.map((d) => {
          const r = d.data() as Record<string, unknown>;
          return {
            id: d.id,
            policyVersion: Number(r.policyVersion || 1),
            action: String(r.action || "POLICY_UPDATE"),
            section: String(r.section || "all"),
            actorUid: String(r.actorUid || ""),
            actorName: String(r.actorName || "CEO"),
            actorEmail: String(r.actorEmail || ""),
            effectiveDateIso: String(r.effectiveDateIso || ""),
            summary: String(r.summary || ""),
            previousVersion: Number(r.previousVersion || 0),
            createdAtMillis: toMillis(r.createdAtMillis ?? r.createdAt),
          };
        })
      );
    },
    () => cb([])
  );
}

export function subscribeGoldenHostApplications(cb: (rows: GoldenHostApplicationRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  const q = query(collection(db, "golden_host_applications"), orderBy("createdAtMillis", "desc"), limit(100));
  return onSnapshot(
    q,
    (snap) => {
      cb(
        snap.docs.map((d) => {
          const r = d.data() as Record<string, unknown>;
          return {
            id: d.id,
            hostUid: String(r.hostUid || ""),
            hostName: String(r.hostName || "Host"),
            hostLalaId: String(r.hostLalaId || ""),
            agencyUid: String(r.agencyUid || ""),
            agencyName: String(r.agencyName || ""),
            avgDailyLiveMinutes: Number(r.avgDailyLiveMinutes || 60),
            weeklyTargetTier: String(r.weeklyTargetTier || "Starter"),
            note: String(r.note || ""),
            status: (String(r.status || "pending") as GoldenHostApplicationRecord["status"]),
            reviewNote: String(r.reviewNote || ""),
            createdAtMillis: toMillis(r.createdAtMillis ?? r.createdAt),
          };
        })
      );
    },
    () => cb([])
  );
}

export function subscribeExchangeTransactions(cb: (rows: ExchangeTransactionRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  const q = query(collection(db, "exchange_transactions"), orderBy("createdAtMillis", "desc"), limit(100));
  return onSnapshot(
    q,
    (snap) => {
      cb(
        snap.docs.map((d) => {
          const r = d.data() as Record<string, unknown>;
          return {
            id: d.id,
            userId: String(r.userId || ""),
            userName: String(r.userName || "User"),
            targetWalletType: String(r.targetWalletType || "user_coins"),
            gemsSpent: Number(r.gemsSpent || 0),
            tierLabel: String(r.tierLabel || ""),
            appliedMultiplier: Number(r.appliedMultiplier || 0.94),
            feeGems: Number(r.feeGems || 0),
            coinsCredited: Number(r.coinsCredited || 0),
            policyVersion: Number(r.policyVersion || 1),
            status: String(r.status || "completed"),
            createdAtMillis: toMillis(r.createdAtMillis ?? r.createdAt),
          };
        })
      );
    },
    () => cb([])
  );
}

export function subscribeHostViolations(cb: (rows: HostViolationRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  const q = query(collection(db, "host_violations"), orderBy("createdAtMillis", "desc"), limit(100));
  return onSnapshot(
    q,
    (snap) => {
      cb(
        snap.docs.map((d) => {
          const r = d.data() as Record<string, unknown>;
          return {
            id: d.id,
            hostUid: String(r.hostUid || ""),
            hostName: String(r.hostName || "Host"),
            agencyUid: String(r.agencyUid || ""),
            violationType: String(r.violationType || ""),
            penaltySummary: String(r.penaltySummary || ""),
            severity: (String(r.severity || "warning") as HostViolationRecord["severity"]),
            createdAtMillis: toMillis(r.createdAtMillis ?? r.createdAt),
          };
        })
      );
    },
    () => cb([])
  );
}

export async function savePolicyDraft(draft: PlatformPolicyConfig, sectionLabel: string): Promise<void> {
  const errors = validatePolicyBeforePublish(draft);
  if (errors.length > 0) {
    throw new Error(errors.join(" "));
  }
  const { db, auth } = getFirebaseServices();
  const actor = auth.currentUser;
  const now = Date.now();
  const payload = {
    ...draft,
    id: "draft",
    status: "draft",
    approvedByUid: actor?.uid || "",
    approvedByName: actor?.displayName || "CEO",
    updatedAtMillis: now,
    updatedAt: serverTimestamp(),
  };
  await setDoc(doc(db, "platform_policy_configs", "draft"), payload);
  const auditRef = doc(collection(db, "policy_audit_logs"));
  await setDoc(auditRef, {
    id: auditRef.id,
    policyVersion: draft.version,
    previousVersion: draft.version,
    action: "POLICY_DRAFT_SAVED",
    section: sectionLabel,
    actorUid: actor?.uid || "",
    actorName: actor?.displayName || "CEO",
    actorEmail: actor?.email || "",
    effectiveDateIso: draft.effectiveDateIso,
    summary: draft.changeSummary || `Saved draft changes in ${sectionLabel}`,
    createdAtMillis: now,
    createdAt: serverTimestamp(),
  });
}

export async function approveAndActivatePolicy(
  draft: PlatformPolicyConfig,
  sectionLabel: string,
  changeSummary: string
): Promise<{ newVersion: number }> {
  const errors = validatePolicyBeforePublish(draft);
  if (errors.length > 0) {
    throw new Error(errors.join(" "));
  }
  const { db, auth } = getFirebaseServices();
  const actor = auth.currentUser;
  if (!actor) throw new Error("CEO authentication required.");

  // Try authoritative Cloud Function first; fall back to direct CEO-verified Firestore transaction
  try {
    const res = await callCloudFn<
      { policy: PlatformPolicyConfig; section: string; changeSummary: string },
      { ok: boolean; version: number }
    >("publishPlatformPolicyConfig", {
      policy: draft,
      section: sectionLabel,
      changeSummary: changeSummary || draft.changeSummary || `CEO Activated Policy (${sectionLabel})`,
    });
    if (res?.ok && res.version) {
      return { newVersion: res.version };
    }
  } catch {
    // Cloud Function may not be deployed yet — fall back to direct CEO Firestore transaction (rules enforce isCeo())
  }

  const activeRef = doc(db, "platform_policy_configs", "active");
  const draftRef = doc(db, "platform_policy_configs", "draft");
  const auditRef = doc(collection(db, "policy_audit_logs"));
  const now = Date.now();
  const effectiveMillis = draft.effectiveDateIso ? Date.parse(draft.effectiveDateIso) || now : now;

  let nextVersion = Math.max(1, draft.version);
  await runTransaction(db, async (tx) => {
    const curSnap = await tx.get(activeRef);
    const prevVersion = curSnap.exists() ? Number(curSnap.data().version || 0) : 0;
    nextVersion = prevVersion + 1;
    const finalSummary = changeSummary.trim() || draft.changeSummary || `Activated LALA LIVE Policy v${nextVersion}`;
    const activeDoc = {
      ...draft,
      id: "active",
      version: nextVersion,
      status: "active",
      effectiveFromMillis: effectiveMillis,
      changeSummary: finalSummary,
      approvedByUid: actor.uid,
      approvedByName: actor.displayName || "CEO",
      updatedAtMillis: now,
      updatedAt: serverTimestamp(),
    };
    const snapshotRef = doc(db, "platform_policy_configs", `v_${nextVersion}`);
    tx.set(activeRef, activeDoc);
    tx.set(snapshotRef, { ...activeDoc, id: `v_${nextVersion}` });
    tx.set(draftRef, { ...activeDoc, id: "draft", status: "approved" });
    tx.set(auditRef, {
      id: auditRef.id,
      policyVersion: nextVersion,
      previousVersion: prevVersion,
      action: "POLICY_ACTIVATED",
      section: sectionLabel,
      actorUid: actor.uid,
      actorName: actor.displayName || "CEO",
      actorEmail: actor.email || "",
      effectiveDateIso: draft.effectiveDateIso,
      summary: finalSummary,
      createdAtMillis: now,
      createdAt: serverTimestamp(),
    });
  });

  // Mirror live broadcast gate toggles & economy settings to appSettings/global so Android updates instantaneously
  try {
    const hostPct = Math.max(1, Math.min(99, Math.floor(Number(draft.giftDistribution.hostSharePercent || 70))));
    const firstAgentRate = draft.agentLevels?.[0]?.commissionRatePercent;
    await saveGlobalSettings({
      requireFaceVerificationForLive: Boolean(draft.hostPolicy.requireFaceVerificationForLive),
      requireProfileAndCoverForLive: Boolean(draft.hostPolicy.requireProfileAndCoverForLive),
      receiverRewardPercent: hostPct,
      platformSharePercent: 100 - hostPct,
      minWithdrawalPoints: Math.max(1000, Math.floor(Number(draft.withdrawalPolicy?.minWithdrawGems || 10000))),
      ...(typeof firstAgentRate === "number" ? { defaultAgencyCommission: Math.max(0, Math.min(50, Math.floor(firstAgentRate))) } : {}),
    });
  } catch {
    // Non-blocking mirror
  }

  return { newVersion: nextVersion };
}

export async function reviewGoldenHostApplication(
  applicationId: string,
  status: "approved" | "rejected",
  reviewNote: string
): Promise<void> {
  const { db, auth } = getFirebaseServices();
  const actor = auth.currentUser;
  await updateDoc(doc(db, "golden_host_applications", applicationId), {
    status,
    reviewNote: reviewNote.trim() || `CEO ${status}`,
    reviewedByUid: actor?.uid || "",
    reviewedByName: actor?.displayName || "CEO",
    reviewedAtMillis: Date.now(),
  });
}

export async function recordHostViolation(params: {
  hostUid: string;
  hostName: string;
  agencyUid: string;
  violationType: string;
  penaltySummary: string;
  severity: "warning" | "minor" | "major" | "ban";
}): Promise<void> {
  const { db, auth } = getFirebaseServices();
  const actor = auth.currentUser;
  const ref = doc(collection(db, "host_violations"));
  await setDoc(ref, {
    id: ref.id,
    hostUid: params.hostUid.trim(),
    hostName: params.hostName.trim() || "Host",
    agencyUid: params.agencyUid.trim(),
    violationType: params.violationType.trim(),
    penaltySummary: params.penaltySummary.trim(),
    severity: params.severity,
    recordedByUid: actor?.uid || "",
    recordedByName: actor?.displayName || "CEO",
    createdAtMillis: Date.now(),
    createdAt: serverTimestamp(),
  });
}

export async function updateWithdrawalSixStatus(
  requestId: string,
  targetStatus: WithdrawalSixStatus,
  note: string
): Promise<void> {
  const { db, auth } = getFirebaseServices();
  const actor = auth.currentUser;

  // Prefer server-side callable when deployed
  try {
    await callCloudFn("reviewPolicyWithdrawal", {
      requestId,
      targetStatus,
      note: note || `CEO updated status -> ${targetStatus}`,
    });
    return;
  } catch {
    // Fallback to atomic Firestore transaction enforced by CEO security rules
  }

  const reqRef = doc(db, "withdrawalRequests", requestId);
  const now = Date.now();
  await runTransaction(db, async (tx) => {
    const reqSnap = await tx.get(reqRef);
    if (!reqSnap.exists()) throw new Error("Withdrawal request not found.");
    const data = reqSnap.data() as Record<string, unknown>;
    const prevStatus = String(data.status || "pending");
    if (prevStatus === "paid" || prevStatus === "rejected") {
      throw new Error(`Withdrawal is already finalized (${prevStatus}).`);
    }
    const userId = String(data.userId || "");
    const amountPoints = Number(data.amountPoints || 0);
    const userRef = doc(db, "users", userId);
    const userSnap = await tx.get(userRef);

    tx.update(reqRef, {
      status: targetStatus,
      reviewNote: note.trim() || `CEO marked ${targetStatus}`,
      reviewedByUid: actor?.uid || "",
      reviewedByName: actor?.displayName || "CEO",
      updatedAtMillis: now,
    });

    if (userSnap.exists() && amountPoints > 0) {
      const u = userSnap.data() as Record<string, unknown>;
      const pendingBal = Number(u.pendingWithdrawalDiamonds || 0);
      const availBal = Number(u.withdrawalDiamonds ?? u.rewardPointsBalance ?? 0);
      if (targetStatus === "paid") {
        tx.update(userRef, {
          pendingWithdrawalDiamonds: Math.max(0, pendingBal - amountPoints),
        });
      } else if (targetStatus === "rejected") {
        tx.update(userRef, {
          pendingWithdrawalDiamonds: Math.max(0, pendingBal - amountPoints),
          withdrawalDiamonds: availBal + amountPoints,
          rewardPointsBalance: availBal + amountPoints,
        });
      }
    }
  });
}

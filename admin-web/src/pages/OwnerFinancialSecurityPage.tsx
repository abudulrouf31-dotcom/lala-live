import { useEffect, useMemo, useState } from "react";
import {
  ShieldAlert,
  Lock,
  Unlock,
  Search,
  RotateCcw,
  ArrowRightLeft,
  Coins,
  FileSearch,
  History,
  Download,
  AlertTriangle,
  CheckCircle2,
} from "lucide-react";
import type { AdminAuthState } from "../hooks/useAdminAuth";
import type {
  FinancialFreezeRecordDoc,
  FinancialInvestigationCaseDoc,
  FinancialRecoveryPoolDoc,
  FinancialRecoveryRecordDoc,
  OwnerFinancialAuditLogDoc,
  OwnerResolvedAccountResult,
  SuspiciousTransactionAlertDoc,
} from "../types/admin";
import {
  ownerFreezeAccountAssets,
  ownerGenerateFinancialAssets,
  ownerRecoverAccountAssets,
  ownerSearchFinancialAccount,
  ownerTransferRecoveredAssets,
  ownerUnfreezeAccountAssets,
  ownerUpdateInvestigationCase,
  ownerUpdateSuspiciousAlertStatus,
  subscribeFinancialFreezeRecords,
  subscribeFinancialInvestigations,
  subscribeFinancialRecoveryPools,
  subscribeFinancialRecoveryRecords,
  subscribeOwnerFinancialAuditLogs,
  subscribeSuspiciousTransactions,
} from "../lib/adminService";

const FREEZE_MODES = [
  { value: "freeze_recharge_coins", label: "A. Freeze Recharge Coins" },
  { value: "freeze_withdraw_diamonds", label: "B. Freeze Withdraw Diamonds" },
  { value: "freeze_all_coins", label: "C. Freeze All Coins" },
  { value: "freeze_all_diamonds", label: "D. Freeze All Diamonds" },
  { value: "complete_financial_freeze", label: "E. Complete Financial Freeze" },
];

const UNFREEZE_OPTIONS = [
  { value: "unfreeze_entire_account", label: "Unfreeze Entire Account" },
  { value: "unfreeze_selected_coins", label: "Unfreeze Selected Coins" },
  { value: "unfreeze_selected_diamonds", label: "Unfreeze Selected Diamonds" },
  { value: "unfreeze_recharge_coins", label: "Unfreeze Recharge Coins" },
  { value: "unfreeze_withdrawal_diamonds", label: "Unfreeze Withdrawal Diamonds" },
];

const INVESTIGATION_CATEGORIES = [
  { value: "suspected_fake_coin_generation", label: "Suspected Fake Coin Generation" },
  { value: "unauthorized_coin_transfer", label: "Unauthorized Coin Transfer" },
  { value: "financial_scam", label: "Financial Scam" },
  { value: "suspicious_withdrawal", label: "Suspicious Withdrawal" },
  { value: "unauthorized_wallet_modification", label: "Unauthorized Wallet Modification" },
  { value: "duplicate_or_manipulated_transactions", label: "Duplicate or Manipulated Transactions" },
  { value: "other_financial_violation", label: "Other Financial Violation" },
];

const COIN_WALLETS = [
  { value: "user_wallet", label: "User Wallet (Coins)" },
  { value: "agent_wallet", label: "Agent Wallet (Coins)" },
  { value: "coin_seller_inventory", label: "Coin Seller Inventory (Coins)" },
  { value: "coin_trading_wallet", label: "Coin Trading Wallet (Coins)" },
];

const DIAMOND_WALLETS = [
  { value: "eligible_diamond_wallet", label: "Eligible Diamond Wallet (Diamonds)" },
];

type TabKey = "freeze" | "recovery" | "dashboard" | "audit";

export function OwnerFinancialSecurityPage({ auth }: { auth: AdminAuthState }) {
  const [tab, setTab] = useState<TabKey>("freeze");
  const [busy, setBusy] = useState(false);
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  // Account Search & Target
  const [searchId, setSearchId] = useState("");
  const [target, setTarget] = useState<OwnerResolvedAccountResult | null>(null);

  // Freeze form
  const [freezeMode, setFreezeMode] = useState("freeze_all_coins");
  const [amountMode, setAmountMode] = useState("entire_available");
  const [freezeAmount, setFreezeAmount] = useState("");
  const [freezeReason, setFreezeReason] = useState("");
  const [freezeCategory, setFreezeCategory] = useState("unauthorized_coin_transfer");
  const [internalNotes, setInternalNotes] = useState("");
  const [relatedTxId, setRelatedTxId] = useState("");
  const [evidenceUrl, setEvidenceUrl] = useState("");

  // Unfreeze form
  const [unfreezeOption, setUnfreezeOption] = useState("unfreeze_entire_account");
  const [unfreezeAmount, setUnfreezeAmount] = useState("");
  const [unfreezeReason, setUnfreezeReason] = useState("");

  // Recovery & Transfer & Generator forms
  const [recAsset, setRecAsset] = useState<"COINS" | "DIAMONDS">("COINS");
  const [recTxId, setRecTxId] = useState("");
  const [recAmount, setRecAmount] = useState("");
  const [allowPartial, setAllowPartial] = useState(true);
  const [recReason, setRecReason] = useState("");

  const [txAsset, setTxAsset] = useState<"COINS" | "DIAMONDS">("COINS");
  const [txRecipientId, setTxRecipientId] = useState("");
  const [txRecipient, setTxRecipient] = useState<OwnerResolvedAccountResult | null>(null);
  const [txWallet, setTxWallet] = useState("user_wallet");
  const [txAmount, setTxAmount] = useState("");
  const [txReason, setTxReason] = useState("");

  const [genAsset, setGenAsset] = useState<"COINS" | "DIAMONDS">("COINS");
  const [genWallet, setGenWallet] = useState("user_wallet");
  const [genAmount, setGenAmount] = useState("");
  const [genReason, setGenReason] = useState("");

  // Live collections
  const [freezes, setFreezes] = useState<FinancialFreezeRecordDoc[]>([]);
  const [cases, setCases] = useState<FinancialInvestigationCaseDoc[]>([]);
  const [recoveries, setRecoveries] = useState<FinancialRecoveryRecordDoc[]>([]);
  const [pools, setPools] = useState<Record<string, FinancialRecoveryPoolDoc>>({});
  const [alerts, setAlerts] = useState<SuspiciousTransactionAlertDoc[]>([]);
  const [audits, setAudits] = useState<OwnerFinancialAuditLogDoc[]>([]);

  // Dashboard Filters
  const [filterQ, setFilterQ] = useState("");
  const [filterType, setFilterType] = useState("ALL");
  const [filterStatus, setFilterStatus] = useState("ALL");
  const [filterCategory, setFilterCategory] = useState("ALL");
  const [filterDays, setFilterDays] = useState(0);
  const [auditSearch, setAuditSearch] = useState("");

  useEffect(() => {
    if (!auth.isCeo) return;
    const u1 = subscribeFinancialFreezeRecords(setFreezes);
    const u2 = subscribeFinancialInvestigations(setCases);
    const u3 = subscribeFinancialRecoveryRecords(setRecoveries);
    const u4 = subscribeFinancialRecoveryPools(setPools);
    const u5 = subscribeSuspiciousTransactions(setAlerts);
    const u6 = subscribeOwnerFinancialAuditLogs(setAudits);
    return () => {
      u1(); u2(); u3(); u4(); u5(); u6();
    };
  }, [auth.isCeo]);

  const filteredCases = useMemo(() => {
    const q = filterQ.trim().toLowerCase();
    const minMs = filterDays > 0 ? Date.now() - filterDays * 86_400_000 : 0;
    return cases.filter((c) => {
      if (q && ![c.caseId, c.targetAppId, c.targetName, c.relatedTransactionId].some((s) => s.toLowerCase().includes(q))) {
        return false;
      }
      if (filterType !== "ALL" && c.targetAccountType !== filterType) return false;
      if (filterStatus !== "ALL" && c.status !== filterStatus) return false;
      if (filterCategory !== "ALL" && c.category !== filterCategory) return false;
      if (minMs > 0 && c.createdAtMillis < minMs) return false;
      return true;
    });
  }, [cases, filterQ, filterType, filterStatus, filterCategory, filterDays]);

  const filteredAudits = useMemo(() => {
    const q = auditSearch.trim().toLowerCase();
    if (!q) return audits;
    return audits.filter((a) =>
      [a.actionId, a.actionType, a.targetAppId, a.targetUid, a.reason, a.relatedTransactionId]
        .some((s) => s.toLowerCase().includes(q))
    );
  }, [audits, auditSearch]);

  if (!auth.isCeo) {
    return (
      <div className="rounded-2xl border border-rose-500/40 bg-rose-950/30 p-6 text-rose-200">
        <div className="flex items-center gap-3 text-base font-bold">
          <ShieldAlert className="h-5 w-5 text-rose-400" />
          Owner-Exclusive Financial Security Center
        </div>
        <p className="mt-2 text-xs text-rose-200/80">
          Access denied. Financial freeze, unfreeze, recovery, private fraud evidence, and owner asset issuance are restricted strictly to the verified Application Owner.
        </p>
      </div>
    );
  }

  async function runAction(label: string, fn: () => Promise<void>) {
    setBusy(true);
    setErrorMsg(null);
    setStatusMsg(null);
    try {
      await fn();
      setStatusMsg(label);
    } catch (e: unknown) {
      setErrorMsg(e instanceof Error ? e.message : String(e));
    } finally {
      setBusy(false);
    }
  }

  async function handleSearchAccount(q: string) {
    if (!q.trim()) return;
    await runAction("Verified account loaded.", async () => {
      const res = await ownerSearchFinancialAccount(q.trim());
      setTarget(res);
    });
  }

  async function handleFreeze() {
    if (!target) return;
    if (!window.confirm(`Confirm ${freezeMode} on ${target.displayName} (ID ${target.appId})?\nReason: ${freezeReason}`)) return;
    await runAction("Freeze applied and audited.", async () => {
      await ownerFreezeAccountAssets({
        targetUid: target.uid,
        freezeMode,
        amountMode,
        specificAmount: Number(freezeAmount || 0),
        reason: freezeReason.trim(),
        investigationCategory: freezeCategory,
        internalNotes: internalNotes.trim(),
        relatedTransactionId: relatedTxId.trim(),
        privateEvidenceUrls: evidenceUrl.trim() ? [evidenceUrl.trim()] : [],
      });
      setTarget(await ownerSearchFinancialAccount(target.uid));
    });
  }

  async function handleUnfreeze() {
    if (!target) return;
    if (!window.confirm(`Confirm ${unfreezeOption} on ${target.displayName} (ID ${target.appId})?\nReason: ${unfreezeReason}`)) return;
    const latestFreeze = freezes.find((f) => f.targetUid === target.uid && (f.status === "active" || f.status === "partially_unfrozen"));
    await runAction("Unfreeze executed and audited.", async () => {
      await ownerUnfreezeAccountAssets({
        targetUid: target.uid,
        unfreezeOption,
        specificAmount: Number(unfreezeAmount || 0),
        reason: unfreezeReason.trim(),
        originalFreezeId: latestFreeze?.freezeId || "",
      });
      setTarget(await ownerSearchFinancialAccount(target.uid));
    });
  }

  async function handleRecover() {
    if (!target) return;
    if (!window.confirm(`Confirm recovery of ${recAsset} from ${target.displayName} (Orig Tx: ${recTxId})?`)) return;
    await runAction("Recovery completed into Owner Recovery Pool.", async () => {
      await ownerRecoverAccountAssets({
        sourceUid: target.uid,
        assetType: recAsset,
        originalTransactionId: recTxId.trim(),
        requestedAmount: Number(recAmount || 0),
        allowPartialRecovery: allowPartial,
        reason: recReason.trim(),
      });
      setTarget(await ownerSearchFinancialAccount(target.uid));
    });
  }

  async function handleTransferRecovered() {
    const dest = txRecipient || target;
    if (!dest) return;
    if (!window.confirm(`Transfer ${txAmount} recovered ${txAsset} to ${dest.displayName} (${txWallet})?`)) return;
    await runAction("Recovered balance transferred and audited.", async () => {
      await ownerTransferRecoveredAssets({
        assetType: txAsset,
        destinationWallet: txWallet,
        recipientUid: dest.uid,
        amount: Number(txAmount || 0),
        reason: txReason.trim(),
      });
      if (target) setTarget(await ownerSearchFinancialAccount(target.uid));
    });
  }

  async function handleGenerate() {
    if (!target) return;
    if (!window.confirm(`Generate ${genAmount} Non-Revenue ${genAsset} to ${target.displayName} (${genWallet})?`)) return;
    await runAction("Owner Non-Revenue assets generated and audited.", async () => {
      await ownerGenerateFinancialAssets({
        targetUid: target.uid,
        assetType: genAsset,
        destinationWallet: genWallet,
        amount: Number(genAmount || 0),
        reason: genReason.trim(),
      });
      setTarget(await ownerSearchFinancialAccount(target.uid));
    });
  }

  function exportAuditCsv() {
    const header = "actionId,ownerUid,targetUid,targetAppId,actionType,assetType,amount,previousStatus,newStatus,reason,relatedTransactionId,idempotencyKey,createdAtMillis";
    const rows = filteredAudits.map((a) =>
      [
        a.actionId, a.ownerUid, a.targetUid, a.targetAppId, a.actionType, a.assetType,
        a.amount, a.previousStatus, a.newStatus, `"${a.reason.replace(/"/g, '""')}"`,
        a.relatedTransactionId, a.idempotencyKey, a.createdAtMillis,
      ].join(",")
    );
    const blob = new Blob([[header, ...rows].join("\n")], { type: "text/csv;charset=utf-8;" });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = `owner_financial_audit_${Date.now()}.csv`;
    link.click();
    URL.revokeObjectURL(url);
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-[#F5C451]/35 bg-[#120F1A] p-5">
        <div>
          <div className="flex items-center gap-2 text-lg font-extrabold text-[#FFE6A3]">
            <ShieldAlert className="h-5 w-5 text-[#F5C451]" />
            OWNER FINANCIAL SECURITY CENTER
          </div>
          <p className="mt-1 text-xs text-zinc-400">
            Strictly Verified Owner-only control for Account/Asset Freezes, Unfreezes, Verified Recovery, Segregated Recovery Pools, Fraud Investigation, and Append-Only Audits.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          {[
            { id: "freeze", label: "Lookup, Freeze & Unfreeze", icon: <Lock className="h-3.5 w-3.5" /> },
            { id: "recovery", label: "Recovery, Transfer & Generator", icon: <RotateCcw className="h-3.5 w-3.5" /> },
            { id: "dashboard", label: "Fraud Dashboard", icon: <FileSearch className="h-3.5 w-3.5" /> },
            { id: "audit", label: "Audit History", icon: <History className="h-3.5 w-3.5" /> },
          ].map((t) => (
            <button
              key={t.id}
              type="button"
              onClick={() => setTab(t.id as TabKey)}
              className={`flex items-center gap-1.5 rounded-xl px-3.5 py-2 text-xs font-bold transition ${
                tab === t.id
                  ? "bg-[#F5C451] text-black"
                  : "border border-white/10 bg-black/30 text-zinc-300 hover:bg-white/10"
              }`}
            >
              {t.icon} {t.label}
            </button>
          ))}
        </div>
      </div>

      {(statusMsg || errorMsg) && (
        <div
          className={`flex items-center justify-between rounded-xl border px-4 py-3 text-xs font-semibold ${
            errorMsg
              ? "border-rose-500/40 bg-rose-950/40 text-rose-200"
              : "border-emerald-500/40 bg-emerald-950/40 text-emerald-200"
          }`}
        >
          <span className="flex items-center gap-2">
            {errorMsg ? <AlertTriangle className="h-4 w-4" /> : <CheckCircle2 className="h-4 w-4" />}
            {errorMsg || statusMsg}
          </span>
          <button type="button" onClick={() => { setErrorMsg(null); setStatusMsg(null); }} className="underline">Dismiss</button>
        </div>
      )}

      {/* Persistent Account Lookup Bar */}
      {(tab === "freeze" || tab === "recovery") && (
        <div className="rounded-2xl border border-white/10 bg-[#120F1A] p-4 space-y-4">
          <div className="flex flex-wrap items-center gap-3">
            <input
              value={searchId}
              onChange={(e) => setSearchId(e.target.value)}
              placeholder="Search immutable User ID (Lala ID), Agent ID, Agency ID, Coin Seller ID, or UID..."
              className="flex-1 min-w-[260px] rounded-xl border border-white/15 bg-black/40 px-3.5 py-2.5 text-xs text-white placeholder:text-zinc-500"
            />
            <button
              type="button"
              disabled={busy || !searchId.trim()}
              onClick={() => handleSearchAccount(searchId)}
              className="flex items-center gap-2 rounded-xl bg-[#F5C451] px-4 py-2.5 text-xs font-extrabold text-black disabled:opacity-50"
            >
              <Search className="h-4 w-4" /> Verify Account ID
            </button>
          </div>
          {target && (
            <div className="grid gap-3 md:grid-cols-4 rounded-xl border border-[#F5C451]/25 bg-black/30 p-4 text-xs">
              <div>
                <div className="text-zinc-400">Account ({target.matchedBy})</div>
                <div className="font-bold text-white">{target.displayName}</div>
                <div className="text-[#F5C451]">ID: {target.appId} • {target.accountType.toUpperCase()}</div>
              </div>
              <div>
                <div className="text-zinc-400">Coins (Available / Frozen)</div>
                <div className="font-bold text-emerald-400">{target.wallet.availableCoins.toLocaleString()}</div>
                <div className="font-bold text-rose-400">Frozen: {target.wallet.frozenCoins.toLocaleString()}</div>
              </div>
              <div>
                <div className="text-zinc-400">Diamonds (Available / Frozen)</div>
                <div className="font-bold text-[#F5C451]">{target.wallet.availableDiamonds.toLocaleString()}</div>
                <div className="font-bold text-rose-400">Frozen: {target.wallet.frozenDiamonds.toLocaleString()}</div>
              </div>
              <div>
                <div className="text-zinc-400">Restriction Status</div>
                <div className={`font-extrabold ${target.restriction.financialFreezeActive ? "text-rose-400" : "text-emerald-400"}`}>
                  {target.restriction.financialFreezeActive ? target.restriction.financialFreezeMode.toUpperCase() : "UNRESTRICTED"}
                </div>
                <div className="truncate text-zinc-400">{target.restriction.financialFreezeReason || "No active hold"}</div>
              </div>
            </div>
          )}
        </div>
      )}

      {/* TAB 1: FREEZE & UNFREEZE */}
      {tab === "freeze" && target && (
        <div className="grid gap-6 lg:grid-cols-2">
          <div className="rounded-2xl border border-rose-500/30 bg-[#120F1A] p-5 space-y-3">
            <div className="flex items-center gap-2 text-sm font-extrabold text-rose-300">
              <Lock className="h-4 w-4" /> Freeze Coins / Diamonds / Account (A–E)
            </div>
            <select value={freezeMode} onChange={(e) => setFreezeMode(e.target.value)} className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white">
              {FREEZE_MODES.map((m) => <option key={m.value} value={m.value}>{m.label}</option>)}
            </select>
            {freezeMode !== "complete_financial_freeze" && (
              <div className="grid grid-cols-2 gap-2">
                <select value={amountMode} onChange={(e) => setAmountMode(e.target.value)} className="rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white">
                  <option value="entire_available">Entire Available Balance</option>
                  <option value="specific_amount">Specific Amount</option>
                  <option value="category_only">Selected Category Only</option>
                </select>
                {amountMode === "specific_amount" && (
                  <input value={freezeAmount} onChange={(e) => setFreezeAmount(e.target.value.replace(/\D/g, ""))} placeholder="Exact amount" className="rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
                )}
              </div>
            )}
            <select value={freezeCategory} onChange={(e) => setFreezeCategory(e.target.value)} className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white">
              {INVESTIGATION_CATEGORIES.map((c) => <option key={c.value} value={c.value}>{c.label}</option>)}
            </select>
            <input value={freezeReason} onChange={(e) => setFreezeReason(e.target.value)} placeholder="Mandatory freeze reason (3–300 chars)" className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
            <input value={relatedTxId} onChange={(e) => setRelatedTxId(e.target.value)} placeholder="Related Transaction ID (optional)" className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
            <textarea value={internalNotes} onChange={(e) => setInternalNotes(e.target.value)} placeholder="Private Owner investigation notes (never shown to users/admins)" rows={2} className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
            <input value={evidenceUrl} onChange={(e) => setEvidenceUrl(e.target.value)} placeholder="Private Evidence URL / Attachment Ref (Owner-only)" className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
            <button type="button" disabled={busy || freezeReason.trim().length < 3} onClick={handleFreeze} className="w-full rounded-xl bg-rose-600 py-2.5 text-xs font-extrabold text-white hover:bg-rose-500 disabled:opacity-50">
              Apply Non-Destructive Freeze
            </button>
          </div>

          <div className="rounded-2xl border border-emerald-500/30 bg-[#120F1A] p-5 space-y-3">
            <div className="flex items-center gap-2 text-sm font-extrabold text-emerald-300">
              <Unlock className="h-4 w-4" /> Owner-Only Unfreeze System
            </div>
            <select value={unfreezeOption} onChange={(e) => setUnfreezeOption(e.target.value)} className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white">
              {UNFREEZE_OPTIONS.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
            </select>
            {unfreezeOption !== "unfreeze_entire_account" && (
              <input value={unfreezeAmount} onChange={(e) => setUnfreezeAmount(e.target.value.replace(/\D/g, ""))} placeholder="Specific amount (blank = all frozen in category)" className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
            )}
            <input value={unfreezeReason} onChange={(e) => setUnfreezeReason(e.target.value)} placeholder="Mandatory unfreeze reason (3–300 chars)" className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
            <button type="button" disabled={busy || unfreezeReason.trim().length < 3} onClick={handleUnfreeze} className="w-full rounded-xl bg-emerald-600 py-2.5 text-xs font-extrabold text-white hover:bg-emerald-500 disabled:opacity-50">
              Execute Owner Unfreeze
            </button>
          </div>
        </div>
      )}

      {/* TAB 2: RECOVERY, TRANSFER & GENERATOR */}
      {tab === "recovery" && (
        <div className="space-y-6">
          <div className="grid gap-4 md:grid-cols-2">
            <div className="rounded-2xl border border-[#F5C451]/30 bg-[#120F1A] p-4">
              <div className="text-xs text-zinc-400">Owner Recovered Coins Pool</div>
              <div className="mt-1 text-2xl font-extrabold text-[#F5C451]">{(pools.COINS?.availableBalance || 0).toLocaleString()} Coins</div>
              <div className="text-[11px] text-zinc-500">Total Recovered: {(pools.COINS?.totalRecovered || 0).toLocaleString()} • Transferred: {(pools.COINS?.totalTransferred || 0).toLocaleString()}</div>
            </div>
            <div className="rounded-2xl border border-purple-500/30 bg-[#120F1A] p-4">
              <div className="text-xs text-zinc-400">Owner Recovered Diamonds Pool</div>
              <div className="mt-1 text-2xl font-extrabold text-purple-300">{(pools.DIAMONDS?.availableBalance || 0).toLocaleString()} Diamonds</div>
              <div className="text-[11px] text-zinc-500">Total Recovered: {(pools.DIAMONDS?.totalRecovered || 0).toLocaleString()} • Transferred: {(pools.DIAMONDS?.totalTransferred || 0).toLocaleString()}</div>
            </div>
          </div>

          <div className="grid gap-6 lg:grid-cols-3">
            {/* Recover */}
            <div className="rounded-2xl border border-white/10 bg-[#120F1A] p-5 space-y-3">
              <div className="flex items-center gap-2 text-sm font-extrabold text-rose-300">
                <RotateCcw className="h-4 w-4" /> Recover Coins / Diamonds
              </div>
              <select value={recAsset} onChange={(e) => setRecAsset(e.target.value as "COINS" | "DIAMONDS")} className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white">
                <option value="COINS">COINS</option>
                <option value="DIAMONDS">DIAMONDS</option>
              </select>
              <input value={recTxId} onChange={(e) => setRecTxId(e.target.value)} placeholder="Original Transaction ID (mandatory)" className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
              <input value={recAmount} onChange={(e) => setRecAmount(e.target.value.replace(/\D/g, ""))} placeholder="Requested amount (blank = max eligible)" className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
              <label className="flex items-center gap-2 text-xs text-zinc-300">
                <input type="checkbox" checked={allowPartial} onChange={(e) => setAllowPartial(e.target.checked)} />
                Allow partial recovery if partially spent
              </label>
              <input value={recReason} onChange={(e) => setRecReason(e.target.value)} placeholder="Mandatory recovery reason" className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
              <button type="button" disabled={busy || !target || recTxId.trim().length < 3 || recReason.trim().length < 3} onClick={handleRecover} className="w-full rounded-xl bg-rose-600 py-2.5 text-xs font-extrabold text-white disabled:opacity-50">
                Recover into Owner Pool
              </button>
            </div>

            {/* Transfer Recovered */}
            <div className="rounded-2xl border border-white/10 bg-[#120F1A] p-5 space-y-3">
              <div className="flex items-center gap-2 text-sm font-extrabold text-emerald-300">
                <ArrowRightLeft className="h-4 w-4" /> Transfer Recovered Balances
              </div>
              <select
                value={txAsset}
                onChange={(e) => {
                  const next = e.target.value as "COINS" | "DIAMONDS";
                  setTxAsset(next);
                  setTxWallet(next === "COINS" ? "user_wallet" : "eligible_diamond_wallet");
                }}
                className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white"
              >
                <option value="COINS">Recovered COINS</option>
                <option value="DIAMONDS">Recovered DIAMONDS</option>
              </select>
              <div className="flex gap-2">
                <input value={txRecipientId} onChange={(e) => setTxRecipientId(e.target.value)} placeholder="Recipient ID" className="flex-1 rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
                <button
                  type="button"
                  onClick={() => runAction("Recipient verified.", async () => setTxRecipient(await ownerSearchFinancialAccount(txRecipientId.trim())))}
                  className="rounded-xl border border-[#F5C451]/40 px-3 text-xs font-bold text-[#F5C451]"
                >
                  Verify
                </button>
              </div>
              {(txRecipient || target) && (
                <div className="text-[11px] text-emerald-300">Recipient: {(txRecipient || target)?.displayName} (ID {(txRecipient || target)?.appId})</div>
              )}
              <select value={txWallet} onChange={(e) => setTxWallet(e.target.value)} className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white">
                {(txAsset === "COINS" ? COIN_WALLETS : DIAMOND_WALLETS).map((w) => <option key={w.value} value={w.value}>{w.label}</option>)}
              </select>
              <input value={txAmount} onChange={(e) => setTxAmount(e.target.value.replace(/\D/g, ""))} placeholder="Transfer amount" className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
              <input value={txReason} onChange={(e) => setTxReason(e.target.value)} placeholder="Mandatory transfer reason" className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
              <button type="button" disabled={busy || !(txRecipient || target) || Number(txAmount) <= 0 || txReason.trim().length < 3} onClick={handleTransferRecovered} className="w-full rounded-xl bg-emerald-600 py-2.5 text-xs font-extrabold text-white disabled:opacity-50">
                Transfer to Compatible Wallet
              </button>
            </div>

            {/* Owner Generator */}
            <div className="rounded-2xl border border-[#F5C451]/25 bg-[#120F1A] p-5 space-y-3">
              <div className="flex items-center gap-2 text-sm font-extrabold text-[#F5C451]">
                <Coins className="h-4 w-4" /> Owner Non-Revenue Generator
              </div>
              <p className="text-[11px] text-zinc-400">Strictly tagged <code>isCustomerRevenue: false</code>. Never merged with Coin Seller sales.</p>
              <select
                value={genAsset}
                onChange={(e) => {
                  const next = e.target.value as "COINS" | "DIAMONDS";
                  setGenAsset(next);
                  setGenWallet(next === "COINS" ? "user_wallet" : "eligible_diamond_wallet");
                }}
                className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white"
              >
                <option value="COINS">Generate COINS</option>
                <option value="DIAMONDS">Generate DIAMONDS</option>
              </select>
              <select value={genWallet} onChange={(e) => setGenWallet(e.target.value)} className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white">
                {(genAsset === "COINS" ? COIN_WALLETS : DIAMOND_WALLETS).map((w) => <option key={w.value} value={w.value}>{w.label}</option>)}
              </select>
              <input value={genAmount} onChange={(e) => setGenAmount(e.target.value.replace(/\D/g, ""))} placeholder="Amount to generate" className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
              <input value={genReason} onChange={(e) => setGenReason(e.target.value)} placeholder="Mandatory audit reason" className="w-full rounded-xl border border-white/15 bg-black/50 p-2.5 text-xs text-white" />
              <button type="button" disabled={busy || !target || Number(genAmount) <= 0 || genReason.trim().length < 3} onClick={handleGenerate} className="w-full rounded-xl bg-purple-600 py-2.5 text-xs font-extrabold text-white disabled:opacity-50">
                Generate Non-Revenue {genAsset}
              </button>
            </div>
          </div>

          {recoveries.length > 0 && (
            <div className="rounded-2xl border border-white/10 bg-[#120F1A] p-4">
              <div className="mb-3 text-xs font-extrabold text-[#F5C451]">Recovery Ledger ({recoveries.length})</div>
              <div className="space-y-2 text-xs">
                {recoveries.slice(0, 15).map((r) => (
                  <div key={r.recoveryId} className="flex flex-wrap justify-between gap-2 rounded-xl border border-white/8 bg-black/30 p-3">
                    <div>
                      <span className="font-bold text-white">{r.assetType} {r.recoveredAmount.toLocaleString()} / {r.originalAmount.toLocaleString()}</span>
                      <span className="ml-2 text-zinc-400">from {r.sourceName} (ID {r.sourceAppId}) • Tx {r.originalTransactionId}</span>
                      {r.partialRecovery && <span className="ml-2 text-amber-400">(Partial — Unrecoverable: {r.unrecoverableAmount.toLocaleString()})</span>}
                    </div>
                    <div className="text-zinc-400">{r.reason}</div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </div>
      )}

      {/* TAB 3: FRAUD INVESTIGATION DASHBOARD */}
      {tab === "dashboard" && (
        <div className="space-y-6">
          <div className="grid gap-4 md:grid-cols-3">
            <div className="rounded-2xl border border-rose-500/30 bg-[#120F1A] p-4">
              <div className="text-xs text-zinc-400">Active Frozen Holds</div>
              <div className="text-2xl font-extrabold text-rose-400">{freezes.filter((f) => f.status === "active" || f.status === "partially_unfrozen").length}</div>
            </div>
            <div className="rounded-2xl border border-[#F5C451]/30 bg-[#120F1A] p-4">
              <div className="text-xs text-zinc-400">Open Investigations</div>
              <div className="text-2xl font-extrabold text-[#F5C451]">{cases.filter((c) => c.status === "pending" || c.status === "under_review").length}</div>
            </div>
            <div className="rounded-2xl border border-purple-500/30 bg-[#120F1A] p-4">
              <div className="text-xs text-zinc-400">Pending Suspicious Alerts (Human Review)</div>
              <div className="text-2xl font-extrabold text-purple-300">{alerts.filter((a) => a.reviewStatus === "pending_review" || a.reviewStatus === "under_review").length}</div>
            </div>
          </div>

          {/* Suspicious Alerts */}
          <div className="rounded-2xl border border-white/10 bg-[#120F1A] p-5 space-y-3">
            <div className="text-sm font-extrabold text-amber-300">Suspicious Transaction Risk Alerts (Human Review Required — Never Auto-Guilty)</div>
            {alerts.length === 0 ? (
              <div className="text-xs text-zinc-500">No suspicious transaction alerts flagged.</div>
            ) : (
              <div className="space-y-2">
                {alerts.slice(0, 15).map((a) => (
                  <div key={a.alertId} className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-white/10 bg-black/30 p-3 text-xs">
                    <div>
                      <span className="font-extrabold text-rose-400">{a.severity.toUpperCase()}</span> • {a.assetType} {a.amount.toLocaleString()} • {a.summary}
                      <div className="text-[11px] text-zinc-400">Tx: {a.txId} • Target: {a.targetName} ({a.targetUid}) • Status: {a.reviewStatus}</div>
                    </div>
                    <div className="flex gap-2">
                      <button type="button" onClick={() => { setSearchId(a.targetUid); setTab("freeze"); handleSearchAccount(a.targetUid); }} className="rounded-lg border border-[#F5C451]/40 px-2.5 py-1 text-[11px] text-[#F5C451]">Inspect</button>
                      <button type="button" onClick={() => ownerUpdateSuspiciousAlertStatus(a.alertId, "cleared")} className="rounded-lg border border-emerald-500/40 px-2.5 py-1 text-[11px] text-emerald-300">Clear</button>
                      <button type="button" onClick={() => ownerUpdateSuspiciousAlertStatus(a.alertId, "escalated")} className="rounded-lg border border-rose-500/40 px-2.5 py-1 text-[11px] text-rose-300">Escalate</button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Filters + Cases */}
          <div className="rounded-2xl border border-white/10 bg-[#120F1A] p-5 space-y-4">
            <div className="text-sm font-extrabold text-white">Investigation Cases ({filteredCases.length})</div>
            <div className="grid gap-2 md:grid-cols-5">
              <input value={filterQ} onChange={(e) => setFilterQ(e.target.value)} placeholder="Search ID / Case / Tx" className="rounded-xl border border-white/15 bg-black/50 p-2 text-xs text-white" />
              <select value={filterType} onChange={(e) => setFilterType(e.target.value)} className="rounded-xl border border-white/15 bg-black/50 p-2 text-xs text-white">
                <option value="ALL">All Account Types</option>
                <option value="user">User</option>
                <option value="host">Host</option>
                <option value="agent">Agent</option>
                <option value="agency_owner">Agency Owner</option>
                <option value="coin_seller">Coin Seller</option>
              </select>
              <select value={filterStatus} onChange={(e) => setFilterStatus(e.target.value)} className="rounded-xl border border-white/15 bg-black/50 p-2 text-xs text-white">
                <option value="ALL">All Statuses</option>
                <option value="pending">Pending</option>
                <option value="under_review">Under Review</option>
                <option value="completed">Completed</option>
                <option value="dismissed">Dismissed</option>
              </select>
              <select value={filterCategory} onChange={(e) => setFilterCategory(e.target.value)} className="rounded-xl border border-white/15 bg-black/50 p-2 text-xs text-white">
                <option value="ALL">All Categories</option>
                {INVESTIGATION_CATEGORIES.map((c) => <option key={c.value} value={c.value}>{c.label}</option>)}
              </select>
              <select value={filterDays} onChange={(e) => setFilterDays(Number(e.target.value))} className="rounded-xl border border-white/15 bg-black/50 p-2 text-xs text-white">
                <option value={0}>All Dates</option>
                <option value={1}>Last 24 Hours</option>
                <option value={7}>Last 7 Days</option>
                <option value={30}>Last 30 Days</option>
              </select>
            </div>
            <div className="space-y-2">
              {filteredCases.map((c) => (
                <div key={c.caseId} className="rounded-xl border border-white/10 bg-black/30 p-3.5 text-xs space-y-1">
                  <div className="flex flex-wrap justify-between gap-2">
                    <span className="font-extrabold text-[#F5C451]">{c.caseId} • {c.status.toUpperCase()}</span>
                    <span className="text-zinc-400">{new Date(c.createdAtMillis).toLocaleString()}</span>
                  </div>
                  <div className="font-bold text-white">{c.targetName} (ID {c.targetAppId} • {c.targetAccountType})</div>
                  <div className="text-rose-300">Category: {c.category} • Restriction: {c.restrictionStatus}</div>
                  <div className="text-zinc-300">Reason: {c.reason}</div>
                  {c.internalNotes && <div className="text-zinc-400">Private Notes: {c.internalNotes}</div>}
                  {c.privateEvidenceUrls.length > 0 && (
                    <div className="text-emerald-300">Private Evidence ({c.privateEvidenceUrls.length}): {c.privateEvidenceUrls.join(", ")}</div>
                  )}
                  <div className="flex gap-2 pt-2">
                    {["under_review", "completed", "dismissed"].map((st) => (
                      <button
                        key={st}
                        type="button"
                        onClick={() => {
                          const r = window.prompt(`Reason for marking ${c.caseId} as ${st}:`);
                          if (r && r.trim().length >= 3) {
                            runAction(`Case ${c.caseId} updated to ${st}.`, async () => {
                              await ownerUpdateInvestigationCase({
                                caseId: c.caseId,
                                status: st,
                                internalNotes: c.internalNotes,
                                privateEvidenceUrls: c.privateEvidenceUrls,
                                reason: r.trim(),
                              });
                            });
                          }
                        }}
                        className="rounded-lg border border-white/15 px-2.5 py-1 text-[11px] text-zinc-200 hover:border-[#F5C451]"
                      >
                        Mark {st}
                      </button>
                    ))}
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* TAB 4: APPEND-ONLY AUDIT HISTORY */}
      {tab === "audit" && (
        <div className="rounded-2xl border border-white/10 bg-[#120F1A] p-5 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div>
              <div className="text-sm font-extrabold text-[#F5C451]">Immutable Owner Financial Security Audit History ({filteredAudits.length})</div>
              <div className="text-[11px] text-emerald-400">Append-only database trail — updates and deletions are permanently denied by Firestore Security Rules.</div>
            </div>
            <div className="flex gap-2">
              <input value={auditSearch} onChange={(e) => setAuditSearch(e.target.value)} placeholder="Search audit logs..." className="rounded-xl border border-white/15 bg-black/50 px-3 py-1.5 text-xs text-white" />
              <button type="button" onClick={exportAuditCsv} className="flex items-center gap-1.5 rounded-xl border border-[#F5C451]/40 px-3 py-1.5 text-xs font-bold text-[#F5C451]">
                <Download className="h-3.5 w-3.5" /> CSV
              </button>
            </div>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                <tr>
                  <th className="py-2 pr-3">Time</th>
                  <th className="py-2 pr-3">Action</th>
                  <th className="py-2 pr-3">Target ID</th>
                  <th className="py-2 pr-3">Asset / Amount</th>
                  <th className="py-2 pr-3">Status Transition</th>
                  <th className="py-2 pr-3">Reason & Related Tx</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/5">
                {filteredAudits.map((a) => (
                  <tr key={a.actionId} className="hover:bg-white/5">
                    <td className="py-2 pr-3 text-zinc-400 whitespace-nowrap">{new Date(a.createdAtMillis).toLocaleString()}</td>
                    <td className="py-2 pr-3 font-bold text-[#F5C451]">{a.actionType}</td>
                    <td className="py-2 pr-3 text-white">{a.targetAppId || a.targetUid}</td>
                    <td className="py-2 pr-3 text-emerald-300">{a.assetType} • {a.amount.toLocaleString()}</td>
                    <td className="py-2 pr-3 text-zinc-300">{a.previousStatus} → {a.newStatus}</td>
                    <td className="py-2 pr-3 text-zinc-300">
                      {a.reason}
                      {a.relatedTransactionId && <div className="text-[10px] text-zinc-500">Tx: {a.relatedTransactionId} • Key: {a.idempotencyKey}</div>}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}

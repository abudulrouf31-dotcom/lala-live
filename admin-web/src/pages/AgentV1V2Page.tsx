import { useEffect, useState } from "react";
import { ShieldCheck, Wallet, AlertTriangle, Trophy, LifeBuoy } from "lucide-react";
import {
  callCloudFn,
  fetchCollectionList,
  subscribeAgencies,
  subscribeAgentWallets,
  updateCollectionDoc,
} from "../lib/adminService";
import type { AgencyRecord, AgentWalletRecord } from "../types/admin";
import {
  FeedbackBanner,
  LuxuryCard,
  StatTile,
  StatusPill,
  TabPills,
  btnDangerCls,
  btnSecondaryCls,
  btnSuccessCls,
  formatNumber,
  inputCls,
} from "../components/UiPrimitives";

type VTab = "v1_privileges" | "v2_wallets" | "v2_fraud_tickets";

export function AgentV1V2Page() {
  const [tab, setTab] = useState<VTab>("v1_privileges");
  const [agencies, setAgencies] = useState<AgencyRecord[]>([]);
  const [wallets, setWallets] = useState<AgentWalletRecord[]>([]);
  const [fraudAlerts, setFraudAlerts] = useState<Array<Record<string, unknown> & { id: string }>>([]);
  const [disputes, setDisputes] = useState<Array<Record<string, unknown> & { id: string }>>([]);
  const [walletDelta, setWalletDelta] = useState("10000");
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ tone: "success" | "error"; msg: string } | null>(null);

  const loadV2Ops = async () => {
    const [f, d] = await Promise.all([
      fetchCollectionList("agentFraudAlerts", 100).catch(() => []),
      fetchCollectionList("agentSupportTickets", 100).catch(() => []),
    ]);
    setFraudAlerts(f);
    setDisputes(d);
  };

  useEffect(() => {
    const u1 = subscribeAgencies(setAgencies);
    const u2 = subscribeAgentWallets(setWallets);
    loadV2Ops();
    return () => {
      u1();
      u2();
    };
  }, []);

  const togglePrivilege = async (a: AgencyRecord, patch: Partial<AgencyRecord>) => {
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("ceoManageAgencyAndPrivilege", {
        agentUid: a.agentUid,
        agencyName: a.agencyName,
        status: a.status,
        agentPrivilegeActive: patch.agentPrivilegeActive ?? a.agentPrivilegeActive,
        canCreateSubAgency: patch.canCreateSubAgency ?? a.canCreateSubAgency,
        canManageSubAgencies: patch.canManageSubAgencies ?? a.canManageSubAgencies,
        canTransferAgencies: patch.canTransferAgencies ?? a.canTransferAgencies,
        commissionRate: patch.commissionRate ?? a.commissionRate,
        agentRank: patch.agentRank ?? a.agentRank,
        reason: "CEO Agent V1/V2 toggle",
      });
      setFeedback({ tone: "success", msg: `Updated V1/V2 privileges for ${a.agencyName}.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Privilege update failed." });
    } finally {
      setBusy(false);
    }
  };

  const adjustWallet = async (agentUid: string, direction: "credit" | "debit") => {
    const amt = Math.floor(Number(walletDelta));
    if (!amt || amt <= 0) return;
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("adjustAgentWallet", {
        agentUid,
        amountCoins: direction === "credit" ? amt : -amt,
        reason: `CEO Web ${direction} adjustment`,
      });
      setFeedback({ tone: "success", msg: `Agent wallet ${direction}ed by ${formatNumber(amt)} coins.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Wallet adjustment failed." });
    } finally {
      setBusy(false);
    }
  };

  const resolveDoc = async (col: string, id: string, status: string) => {
    setBusy(true);
    try {
      await updateCollectionDoc(col, id, { status });
      await loadV2Ops();
      setFeedback({ tone: "success", msg: `Record ${id} marked ${status}.` });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      {feedback && <FeedbackBanner message={feedback.msg} tone={feedback.tone} onDismiss={() => setFeedback(null)} />}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatTile label="Active V1 Privileges" value={agencies.filter((a) => a.agentPrivilegeActive).length} icon={<ShieldCheck className="h-5 w-5" />} />
        <StatTile label="Agent Wallets Total" value={wallets.reduce((s, w) => s + w.availableCoins, 0)} icon={<Wallet className="h-5 w-5" />} tone="emerald" />
        <StatTile label="V2 Fraud Alerts" value={fraudAlerts.filter((f) => f.status !== "resolved").length} icon={<AlertTriangle className="h-5 w-5" />} tone="rose" />
        <StatTile label="V2 Support / Disputes" value={disputes.filter((d) => d.status !== "resolved").length} icon={<LifeBuoy className="h-5 w-5" />} tone="amber" />
      </div>

      <TabPills
        tabs={[
          { id: "v1_privileges", label: "Agent V1 Privileges & V2 Ranks (S–F)" },
          { id: "v2_wallets", label: "Agent Wallets & Adjustments" },
          { id: "v2_fraud_tickets", label: "V2 Fraud Alerts & Disputes", badge: fraudAlerts.length + disputes.length },
        ]}
        active={tab}
        onChange={setTab}
      />

      {tab === "v1_privileges" && (
        <LuxuryCard title="Agent V1 Privilege Matrix & V2 Rank Assignment">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">Agency</th>
                  <th className="py-2 pr-3">V1 Privilege</th>
                  <th className="py-2 pr-3">Sub-Agency Rights</th>
                  <th className="py-2 pr-3">V2 Rank</th>
                  <th className="py-2 text-right">Controls</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {agencies.map((a) => (
                  <tr key={a.agentUid}>
                    <td className="py-2.5 pr-3">
                      <div className="font-semibold text-zinc-100">{a.agencyName}</div>
                      <div className="text-[10px] text-zinc-400">Rate: {a.commissionRate}% • {a.agentUid}</div>
                    </td>
                    <td className="py-2.5 pr-3">
                      <StatusPill status={a.agentPrivilegeActive ? "active" : "revoked"} />
                    </td>
                    <td className="py-2.5 pr-3 text-[11px] text-zinc-300">
                      Create: {a.canCreateSubAgency ? "YES" : "NO"} • Manage: {a.canManageSubAgencies ? "YES" : "NO"} • Transfer: {a.canTransferAgencies ? "YES" : "NO"}
                    </td>
                    <td className="py-2.5 pr-3">
                      <span className="inline-flex items-center gap-1 rounded-lg border border-[#F5C451]/35 bg-[#F5C451]/15 px-2 py-0.5 font-bold text-[#FFE6A3]">
                        <Trophy className="h-3 w-3" /> {a.agentRank || "C"}
                      </span>
                    </td>
                    <td className="py-2.5 text-right">
                      <div className="inline-flex flex-wrap justify-end gap-1.5">
                        <button
                          type="button"
                          disabled={busy}
                          onClick={() => togglePrivilege(a, { agentPrivilegeActive: !a.agentPrivilegeActive })}
                          className={a.agentPrivilegeActive ? btnDangerCls : btnSuccessCls}
                        >
                          {a.agentPrivilegeActive ? "Revoke V1" : "Enable V1"}
                        </button>
                        <button
                          type="button"
                          disabled={busy}
                          onClick={() => togglePrivilege(a, { canCreateSubAgency: !a.canCreateSubAgency, canManageSubAgencies: !a.canManageSubAgencies })}
                          className={btnSecondaryCls}
                        >
                          Toggle Sub-Agency
                        </button>
                        <select
                          value={a.agentRank || "C"}
                          onChange={(e) => togglePrivilege(a, { agentRank: e.target.value })}
                          className="rounded-lg border border-white/15 bg-[#0B0910] px-2 py-1 text-[11px] text-[#FFE6A3]"
                        >
                          {["S", "A", "B", "C", "D", "F"].map((r) => (
                            <option key={r} value={r}>Rank {r}</option>
                          ))}
                        </select>
                      </div>
                    </td>
                  </tr>
                ))}
                {agencies.length === 0 && (
                  <tr><td colSpan={5} className="py-8 text-center text-zinc-500">No agencies found.</td></tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      )}

      {tab === "v2_wallets" && (
        <LuxuryCard
          title="Agent Commission Wallets"
          action={
            <input
              type="number"
              value={walletDelta}
              onChange={(e) => setWalletDelta(e.target.value)}
              placeholder="Amount coins"
              className={`${inputCls} w-36 font-mono-num`}
            />
          }
        >
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">Agency</th>
                  <th className="py-2 pr-3 text-right">Available</th>
                  <th className="py-2 pr-3 text-right">Total Earned</th>
                  <th className="py-2 pr-3 text-right">Sub-Agency Override</th>
                  <th className="py-2 text-right">CEO Adjust</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {wallets.map((w) => (
                  <tr key={w.agentUid}>
                    <td className="py-2.5 pr-3 font-semibold text-zinc-100">{w.agencyName}</td>
                    <td className="font-mono-num py-2.5 pr-3 text-right font-bold text-[#F5C451]">{formatNumber(w.availableCoins)}</td>
                    <td className="font-mono-num py-2.5 pr-3 text-right text-emerald-300">{formatNumber(w.totalEarnedCoins)}</td>
                    <td className="font-mono-num py-2.5 pr-3 text-right text-sky-300">{formatNumber(w.subAgencyCommissionTotal)}</td>
                    <td className="py-2.5 text-right">
                      <div className="inline-flex gap-1.5">
                        <button type="button" disabled={busy} onClick={() => adjustWallet(w.agentUid, "credit")} className={btnSuccessCls}>+Credit</button>
                        <button type="button" disabled={busy} onClick={() => adjustWallet(w.agentUid, "debit")} className={btnDangerCls}>-Debit</button>
                      </div>
                    </td>
                  </tr>
                ))}
                {wallets.length === 0 && (
                  <tr><td colSpan={5} className="py-8 text-center text-zinc-500">No agent wallets yet.</td></tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      )}

      {tab === "v2_fraud_tickets" && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
          <LuxuryCard title={`Agent V2 Fraud Alerts (${fraudAlerts.length})`}>
            <div className="space-y-2.5">
              {fraudAlerts.map((f) => (
                <div key={f.id} className="flex items-center justify-between gap-2 rounded-xl border border-rose-500/25 bg-[#0C0A12] p-3 text-xs">
                  <div>
                    <div className="font-semibold text-rose-200">{String(f.reason || f.alertType || "Fraud Alert")}</div>
                    <div className="text-[11px] text-zinc-400">Agent: {String(f.agentUid || f.agencyName || f.id)}</div>
                  </div>
                  <div className="flex items-center gap-2">
                    <StatusPill status={String(f.status || "open")} />
                    <button type="button" disabled={busy} onClick={() => resolveDoc("agentFraudAlerts", f.id, "resolved")} className={btnSecondaryCls}>
                      Resolve
                    </button>
                  </div>
                </div>
              ))}
              {fraudAlerts.length === 0 && <div className="py-8 text-center text-xs text-zinc-500">No fraud alerts detected.</div>}
            </div>
          </LuxuryCard>

          <LuxuryCard title={`Agent Support & Dispute Tickets (${disputes.length})`}>
            <div className="space-y-2.5">
              {disputes.map((d) => (
                <div key={d.id} className="flex items-center justify-between gap-2 rounded-xl border border-white/10 bg-[#0C0A12] p-3 text-xs">
                  <div>
                    <div className="font-semibold text-zinc-100">{String(d.subject || d.title || "Support Ticket")}</div>
                    <div className="text-[11px] text-zinc-400">{String(d.message || d.description || "")}</div>
                  </div>
                  <div className="flex items-center gap-2">
                    <StatusPill status={String(d.status || "open")} />
                    <button type="button" disabled={busy} onClick={() => resolveDoc("agentSupportTickets", d.id, "resolved")} className={btnSuccessCls}>
                      Close
                    </button>
                  </div>
                </div>
              ))}
              {disputes.length === 0 && <div className="py-8 text-center text-xs text-zinc-500">No agent support tickets open.</div>}
            </div>
          </LuxuryCard>
        </div>
      )}
    </div>
  );
}

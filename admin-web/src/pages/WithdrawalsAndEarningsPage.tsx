import { useEffect, useState } from "react";
import { Wallet, Gem, CheckCircle2, XCircle, Banknote, Download } from "lucide-react";
import {
  callCloudFn,
  exportRowsToCsv,
  subscribeAgentWithdrawals,
  subscribeDiamondLedger,
  subscribeHostWithdrawals,
} from "../lib/adminService";
import { updateWithdrawalSixStatus } from "../lib/policyService";
import type { WithdrawalSixStatus } from "../types/policy";
import type { AgentWithdrawalRecord, DiamondLedgerRecord, WithdrawalRequestRecord } from "../types/admin";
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
  formatTime,
  inputCls,
} from "../components/UiPrimitives";

type WdTab = "host_wd" | "agent_wd" | "host_earnings";

export function WithdrawalsAndEarningsPage() {
  const [tab, setTab] = useState<WdTab>("host_wd");
  const [hostWds, setHostWds] = useState<WithdrawalRequestRecord[]>([]);
  const [agentWds, setAgentWds] = useState<AgentWithdrawalRecord[]>([]);
  const [diamondLedger, setDiamondLedger] = useState<DiamondLedgerRecord[]>([]);
  const [note, setNote] = useState("");
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ tone: "success" | "error"; msg: string } | null>(null);

  useEffect(() => {
    const u1 = subscribeHostWithdrawals(setHostWds);
    const u2 = subscribeAgentWithdrawals(setAgentWds);
    const u3 = subscribeDiamondLedger(setDiamondLedger);
    return () => {
      u1();
      u2();
      u3();
    };
  }, []);

  const reviewHostWd = async (requestId: string, targetStatus: WithdrawalSixStatus) => {
    setBusy(true);
    setFeedback(null);
    try {
      await updateWithdrawalSixStatus(requestId, targetStatus, note || `CEO Web ${targetStatus}`);
      setFeedback({ tone: "success", msg: `Host withdrawal ${requestId} updated -> ${targetStatus}.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Host withdrawal review failed." });
    } finally {
      setBusy(false);
    }
  };

  const reviewAgentWd = async (withdrawalId: string, action: "approve" | "paid" | "reject") => {
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("processAgentWithdrawal", {
        withdrawalId,
        action,
        reviewNote: note || `CEO Web ${action}`,
      });
      setFeedback({ tone: "success", msg: `Agent withdrawal ${withdrawalId} updated -> ${action}.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Agent withdrawal review failed." });
    } finally {
      setBusy(false);
    }
  };

  const activeStatuses = new Set(["pending", "under_review", "approved", "processing"]);
  const pendingHost = hostWds.filter((w) => activeStatuses.has(w.status));
  const pendingAgent = agentWds.filter((w) => activeStatuses.has(w.status));
  const totalDiamondsAwarded = diamondLedger.reduce((s, d) => s + d.diamondsAwarded, 0);
  const totalPlatformShare = diamondLedger.reduce((s, d) => s + d.platformShareCoins, 0);

  return (
    <div className="space-y-6">
      {feedback && <FeedbackBanner message={feedback.msg} tone={feedback.tone} onDismiss={() => setFeedback(null)} />}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatTile label="Pending Host Withdrawals" value={pendingHost.length} hint={`${formatNumber(pendingHost.reduce((s, w) => s + w.amountPoints, 0))} 💎`} icon={<Wallet className="h-5 w-5" />} tone="amber" />
        <StatTile label="Pending Agent Withdrawals" value={pendingAgent.length} hint={`${formatNumber(pendingAgent.reduce((s, w) => s + w.amountCoins, 0))} coins`} icon={<Banknote className="h-5 w-5" />} tone="gold" />
        <StatTile label="Host Diamonds Earned" value={totalDiamondsAwarded} icon={<Gem className="h-5 w-5" />} tone="sky" />
        <StatTile label="Platform Gift Share" value={totalPlatformShare} icon={<CheckCircle2 className="h-5 w-5" />} tone="emerald" />
      </div>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <TabPills
          tabs={[
            { id: "host_wd", label: "Host Diamond Withdrawals", badge: pendingHost.length },
            { id: "agent_wd", label: "Agent Commission Withdrawals", badge: pendingAgent.length },
            { id: "host_earnings", label: "Host Earnings & Diamond Ledger" },
          ]}
          active={tab}
          onChange={setTab}
        />
        <input
          value={note}
          onChange={(e) => setNote(e.target.value)}
          placeholder="Optional payout / rejection note..."
          className={`${inputCls} max-w-xs`}
        />
      </div>

      {tab === "host_wd" && (
        <LuxuryCard title={`Host Diamond Withdrawal Requests (${hostWds.length})`}>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">Host</th>
                  <th className="py-2 pr-3 text-right">Diamonds</th>
                  <th className="py-2 pr-3">Payout Method</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2 text-right">CEO Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {hostWds.map((w) => (
                  <tr key={w.id}>
                    <td className="py-2.5 pr-3">
                      <div className="font-semibold text-zinc-100">{w.userName}</div>
                      <div className="text-[10px] text-zinc-400">{w.userId}</div>
                    </td>
                    <td className="font-mono-num py-2.5 pr-3 text-right font-bold text-sky-300">{formatNumber(w.amountPoints)} 💎</td>
                    <td className="py-2.5 pr-3 text-zinc-300">
                      {w.payoutMethod} {w.accountHint ? `(${w.accountHint})` : ""}
                    </td>
                    <td className="py-2.5 pr-3">
                      <StatusPill status={w.status} />
                    </td>
                    <td className="py-2.5 text-right">
                      {activeStatuses.has(w.status) ? (
                        <div className="inline-flex flex-wrap justify-end gap-1.5">
                          {w.status === "pending" && (
                            <button type="button" disabled={busy} onClick={() => reviewHostWd(w.id, "under_review")} className={btnSecondaryCls}>
                              Review
                            </button>
                          )}
                          {(w.status === "pending" || w.status === "under_review") && (
                            <button type="button" disabled={busy} onClick={() => reviewHostWd(w.id, "approved")} className={btnSecondaryCls}>
                              Approve
                            </button>
                          )}
                          {w.status === "approved" && (
                            <button type="button" disabled={busy} onClick={() => reviewHostWd(w.id, "processing")} className={btnSecondaryCls}>
                              Processing
                            </button>
                          )}
                          <button type="button" disabled={busy} onClick={() => reviewHostWd(w.id, "paid")} className={btnSuccessCls}>
                            <CheckCircle2 className="h-3.5 w-3.5" /> Mark Paid
                          </button>
                          <button type="button" disabled={busy} onClick={() => reviewHostWd(w.id, "rejected")} className={btnDangerCls}>
                            <XCircle className="h-3.5 w-3.5" /> Reject & Refund
                          </button>
                        </div>
                      ) : (
                        <span className="text-zinc-500">{w.reviewNote || formatTime(w.createdAtMillis)}</span>
                      )}
                    </td>
                  </tr>
                ))}
                {hostWds.length === 0 && (
                  <tr>
                    <td colSpan={5} className="py-8 text-center text-zinc-500">No host withdrawal requests found.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      )}

      {tab === "agent_wd" && (
        <LuxuryCard title={`Agent Withdrawal Requests (${agentWds.length})`}>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">Agency</th>
                  <th className="py-2 pr-3 text-right">Coins</th>
                  <th className="py-2 pr-3">Method</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {agentWds.map((w) => (
                  <tr key={w.id}>
                    <td className="py-2.5 pr-3">
                      <div className="font-semibold text-zinc-100">{w.agencyName}</div>
                      <div className="text-[10px] text-zinc-400">{w.agentUid}</div>
                    </td>
                    <td className="font-mono-num py-2.5 pr-3 text-right font-bold text-[#F5C451]">{formatNumber(w.amountCoins)}</td>
                    <td className="py-2.5 pr-3 text-zinc-300">{w.payoutMethod} {w.accountDetails}</td>
                    <td className="py-2.5 pr-3"><StatusPill status={w.status} /></td>
                    <td className="py-2.5 text-right">
                      {w.status === "pending" || w.status === "approved" ? (
                        <div className="inline-flex gap-1.5">
                          <button type="button" disabled={busy} onClick={() => reviewAgentWd(w.id, "paid")} className={btnSuccessCls}>Pay</button>
                          <button type="button" disabled={busy} onClick={() => reviewAgentWd(w.id, "reject")} className={btnDangerCls}>Reject</button>
                        </div>
                      ) : (
                        <span className="text-zinc-500">{w.reviewNote || "Processed"}</span>
                      )}
                    </td>
                  </tr>
                ))}
                {agentWds.length === 0 && (
                  <tr>
                    <td colSpan={5} className="py-8 text-center text-zinc-500">No agent withdrawals found.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      )}

      {tab === "host_earnings" && (
        <LuxuryCard
          title={`Host Earnings & Diamond Settlement Ledger (${diamondLedger.length})`}
          action={
            <button
              type="button"
              onClick={() => exportRowsToCsv("lala_host_diamond_ledger.csv", diamondLedger as unknown as Array<Record<string, unknown>>)}
              className={btnSecondaryCls}
            >
              <Download className="h-3.5 w-3.5" /> Export CSV
            </button>
          }
        >
          <div className="max-h-[520px] overflow-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">Time</th>
                  <th className="py-2 pr-3">Host</th>
                  <th className="py-2 pr-3">Sender & Gift</th>
                  <th className="py-2 pr-3 text-right">Coins Spent</th>
                  <th className="py-2 pr-3 text-right">Host Diamonds</th>
                  <th className="py-2 text-right">Platform Share</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {diamondLedger.map((d) => (
                  <tr key={d.id}>
                    <td className="py-2 pr-3 text-[11px] text-zinc-400">{formatTime(d.createdAtMillis)}</td>
                    <td className="py-2 pr-3 font-semibold text-zinc-100">{d.hostName}</td>
                    <td className="py-2 pr-3 text-zinc-300">
                      {d.senderName} • {d.giftEmoji} {d.quantity}× {d.giftName}
                    </td>
                    <td className="font-mono-num py-2 pr-3 text-right text-[#F5C451]">{formatNumber(d.coinsSpent)}</td>
                    <td className="font-mono-num py-2 pr-3 text-right font-bold text-sky-300">+{formatNumber(d.diamondsAwarded)} 💎</td>
                    <td className="font-mono-num py-2 text-right text-emerald-300">{formatNumber(d.platformShareCoins)}</td>
                  </tr>
                ))}
                {diamondLedger.length === 0 && (
                  <tr>
                    <td colSpan={6} className="py-8 text-center text-zinc-500">No diamond earnings recorded yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      )}
    </div>
  );
}

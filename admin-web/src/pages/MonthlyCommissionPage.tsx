import { useEffect, useState } from "react";
import { Percent, CheckCircle2, RotateCcw, CalendarCheck, Download } from "lucide-react";
import { callCloudFn, exportRowsToCsv, subscribeMonthlyCommissions } from "../lib/adminService";
import type { MonthlyCommissionStatement } from "../types/admin";
import {
  FeedbackBanner,
  LuxuryCard,
  StatTile,
  StatusPill,
  btnDangerCls,
  btnSecondaryCls,
  btnSuccessCls,
  formatNumber,
  inputCls,
} from "../components/UiPrimitives";

export function MonthlyCommissionPage() {
  const [statements, setStatements] = useState<MonthlyCommissionStatement[]>([]);
  const [monthKey, setMonthKey] = useState(() => new Date().toISOString().slice(0, 7));
  const [note, setNote] = useState("");
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ tone: "success" | "error"; msg: string } | null>(null);

  useEffect(() => {
    return subscribeMonthlyCommissions(setStatements);
  }, []);

  const handleCloseMonth = async () => {
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("closeMonthlyAgencyCommissions", { monthKey });
      setFeedback({ tone: "success", msg: `Closed & finalized monthly commission statements for ${monthKey}.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Failed to close month." });
    } finally {
      setBusy(false);
    }
  };

  const handleStatementAction = async (st: MonthlyCommissionStatement, action: "approve" | "pay") => {
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("approveOrPayAgencyCommission", {
        statementId: st.id,
        action,
        note: note || `CEO Web ${action}`,
      });
      setFeedback({ tone: "success", msg: `Statement ${st.agencyName} (${st.monthKey}) -> ${action}.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Commission action failed." });
    } finally {
      setBusy(false);
    }
  };

  const handleReverse = async (st: MonthlyCommissionStatement) => {
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("adjustOrReverseAgencyCommission", {
        statementId: st.id,
        action: "reverse",
        reason: note || "CEO Web commission reversal",
      });
      setFeedback({ tone: "success", msg: `Reversed commission statement ${st.id}.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Reversal failed." });
    } finally {
      setBusy(false);
    }
  };

  const totalVolume = statements.reduce((s, r) => s + r.eligibleCoinVolume, 0);
  const totalCommission = statements.reduce((s, r) => s + r.commissionCoins, 0);
  const paidCount = statements.filter((s) => s.status === "paid").length;

  return (
    <div className="space-y-6">
      {feedback && <FeedbackBanner message={feedback.msg} tone={feedback.tone} onDismiss={() => setFeedback(null)} />}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <StatTile label="Eligible Gift Volume" value={totalVolume} icon={<Percent className="h-5 w-5" />} />
        <StatTile label="Total Agency Commissions" value={totalCommission} icon={<CheckCircle2 className="h-5 w-5" />} tone="emerald" />
        <StatTile label="Paid Statements" value={`${paidCount} / ${statements.length}`} icon={<CalendarCheck className="h-5 w-5" />} tone="sky" />
      </div>

      <LuxuryCard
        title="Monthly Agency Commission Settlement Control"
        subtitle="Approve, pay directly into Agency Wallets, reverse disputes, or close the monthly cycle"
        action={
          <div className="flex flex-wrap items-center gap-2">
            <input type="month" value={monthKey} onChange={(e) => setMonthKey(e.target.value)} className={`${inputCls} w-36`} />
            <button type="button" disabled={busy} onClick={handleCloseMonth} className="gold-btn rounded-xl px-4 py-2 text-xs">
              Close Month Cycle
            </button>
            <button
              type="button"
              onClick={() => exportRowsToCsv("lala_monthly_commissions.csv", statements as unknown as Array<Record<string, unknown>>)}
              className={btnSecondaryCls}
            >
              <Download className="h-3.5 w-3.5" /> CSV
            </button>
          </div>
        }
      >
        <div className="mb-4">
          <input
            value={note}
            onChange={(e) => setNote(e.target.value)}
            placeholder="Optional audit note for approve / pay / reverse..."
            className={`${inputCls} max-w-md`}
          />
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead>
              <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                <th className="py-2 pr-3">Month</th>
                <th className="py-2 pr-3">Agency</th>
                <th className="py-2 pr-3">Tier / %</th>
                <th className="py-2 pr-3 text-right">Eligible Volume</th>
                <th className="py-2 pr-3 text-right">Commission</th>
                <th className="py-2 pr-3">Status</th>
                <th className="py-2 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/6">
              {statements.map((st) => (
                <tr key={st.id}>
                  <td className="font-mono-num py-2.5 pr-3 text-[#FFE6A3]">{st.monthKey}</td>
                  <td className="py-2.5 pr-3 font-semibold text-zinc-100">{st.agencyName}</td>
                  <td className="py-2.5 pr-3 text-zinc-300">{st.tierName} ({st.commissionPercent}%)</td>
                  <td className="font-mono-num py-2.5 pr-3 text-right text-zinc-300">{formatNumber(st.eligibleCoinVolume)}</td>
                  <td className="font-mono-num py-2.5 pr-3 text-right font-bold text-[#F5C451]">{formatNumber(st.commissionCoins)}</td>
                  <td className="py-2.5 pr-3"><StatusPill status={st.status} /></td>
                  <td className="py-2.5 text-right">
                    <div className="inline-flex gap-1.5">
                      {st.status !== "paid" && st.status !== "reversed" && (
                        <>
                          <button type="button" disabled={busy} onClick={() => handleStatementAction(st, "approve")} className={btnSecondaryCls}>
                            Approve
                          </button>
                          <button type="button" disabled={busy} onClick={() => handleStatementAction(st, "pay")} className={btnSuccessCls}>
                            Pay Now
                          </button>
                        </>
                      )}
                      {st.status !== "reversed" && (
                        <button type="button" disabled={busy} onClick={() => handleReverse(st)} className={btnDangerCls}>
                          <RotateCcw className="h-3.5 w-3.5" /> Reverse
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
              {statements.length === 0 && (
                <tr><td colSpan={7} className="py-8 text-center text-zinc-500">No monthly commission statements generated yet.</td></tr>
              )}
            </tbody>
          </table>
        </div>
      </LuxuryCard>
    </div>
  );
}

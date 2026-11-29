import { useEffect, useState } from "react";
import { FileBarChart2, Download, RefreshCw, ShieldCheck, ScrollText } from "lucide-react";
import { callCloudFn, exportRowsToCsv, fetchUnifiedAuditHistory } from "../lib/adminService";
import type { UnifiedAuditLogRecord } from "../types/admin";
import {
  LuxuryCard,
  StatTile,
  StatusPill,
  TabPills,
  btnSecondaryCls,
  formatNumber,
  formatTime,
  inputCls,
  selectCls,
} from "../components/UiPrimitives";

export function ReportsAndAuditLogsPage() {
  const [tab, setTab] = useState<"activity" | "audit_history" | "reports">("activity");
  const [logs, setLogs] = useState<UnifiedAuditLogRecord[]>([]);
  const [sourceFilter, setSourceFilter] = useState("all");
  const [search, setSearch] = useState("");
  const [analytics, setAnalytics] = useState<Record<string, number> | null>(null);
  const [loading, setLoading] = useState(true);

  const loadAll = async () => {
    setLoading(true);
    try {
      const [auditRows, reportRes] = await Promise.all([
        fetchUnifiedAuditHistory(100),
        callCloudFn<{ range: string }, { ok: boolean; metrics: Record<string, number> }>("ceoGetExecutiveAnalytics", {
          range: "all",
        }).catch(() => null),
      ]);
      setLogs(auditRows);
      if (reportRes?.metrics) setAnalytics(reportRes.metrics);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadAll();
  }, []);

  const filteredLogs = logs.filter((l) => {
    if (tab === "activity" && l.source !== "admin_audit_logs" && l.source !== "ceoAdminAuditLogs") {
      return false;
    }
    if (sourceFilter !== "all" && l.source !== sourceFilter) return false;
    if (!search.trim()) return true;
    const q = search.trim().toLowerCase();
    return (
      l.summary.toLowerCase().includes(q) ||
      l.actionType.toLowerCase().includes(q) ||
      l.actorName.toLowerCase().includes(q) ||
      l.affectedUserId.toLowerCase().includes(q) ||
      l.targetResourceId.toLowerCase().includes(q)
    );
  });

  return (
    <div className="space-y-6">
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <StatTile label="Total Audit Records Loaded" value={logs.length} icon={<ScrollText className="h-5 w-5" />} />
        <StatTile label="Immutable Financial Ops" value={logs.filter((l) => l.financialOperation).length} icon={<ShieldCheck className="h-5 w-5" />} tone="emerald" />
        <StatTile label="Face & Identity Logs" value={logs.filter((l) => l.source === "faceVerificationLogs").length} icon={<FileBarChart2 className="h-5 w-5" />} tone="sky" />
      </div>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <TabPills
          tabs={[
            { id: "activity", label: "Admin Activity Logs" },
            { id: "audit_history", label: "Unified Audit History (5 Ledgers)" },
            { id: "reports", label: "Executive Reports & Exports" },
          ]}
          active={tab}
          onChange={setTab}
        />
        <div className="flex items-center gap-2">
          <button type="button" onClick={loadAll} disabled={loading} className={btnSecondaryCls}>
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? "animate-spin" : ""}`} /> Refresh
          </button>
          <button
            type="button"
            onClick={() => exportRowsToCsv(`lala_${tab}_${Date.now()}.csv`, filteredLogs as unknown as Array<Record<string, unknown>>)}
            className="gold-btn flex items-center gap-1.5 rounded-xl px-4 py-2 text-xs"
          >
            <Download className="h-3.5 w-3.5" /> Export CSV
          </button>
        </div>
      </div>

      {tab !== "reports" ? (
        <LuxuryCard
          title={tab === "activity" ? "Complete Admin Activity Logs (Immutable)" : "Unified Multi-Ledger Audit History"}
          subtitle="Aggregated across admin_audit_logs, auditLogs, ceoAdminAuditLogs, faceVerificationLogs, and commissionAuditLogs"
        >
          <div className="mb-4 grid grid-cols-1 gap-3 sm:grid-cols-3">
            <input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Filter by action, admin, user UID, or summary..."
              className={`${inputCls} sm:col-span-2`}
            />
            {tab === "audit_history" && (
              <select value={sourceFilter} onChange={(e) => setSourceFilter(e.target.value)} className={selectCls}>
                <option value="all">All 5 Audit Ledgers</option>
                <option value="admin_audit_logs">admin_audit_logs</option>
                <option value="auditLogs">auditLogs</option>
                <option value="ceoAdminAuditLogs">ceoAdminAuditLogs</option>
                <option value="faceVerificationLogs">faceVerificationLogs</option>
                <option value="commissionAuditLogs">commissionAuditLogs</option>
              </select>
            )}
          </div>

          <div className="max-h-[560px] overflow-auto">
            <table className="w-full text-left text-xs">
              <thead className="sticky top-0 bg-[#120F18]">
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">Timestamp</th>
                  <th className="py-2 pr-3">Source</th>
                  <th className="py-2 pr-3">Actor</th>
                  <th className="py-2 pr-3">Action</th>
                  <th className="py-2 pr-3">Target UID / Resource</th>
                  <th className="py-2">Summary / Delta</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {filteredLogs.map((l) => (
                  <tr key={`${l.source}_${l.id}`}>
                    <td className="whitespace-nowrap py-2 pr-3 text-[11px] text-zinc-400">{formatTime(l.createdAtMillis)}</td>
                    <td className="py-2 pr-3 font-mono-num text-[10px] text-zinc-400">{l.source}</td>
                    <td className="py-2 pr-3 font-semibold text-[#FFE6A3]">{l.actorName}</td>
                    <td className="py-2 pr-3"><StatusPill status={l.actionType} /></td>
                    <td className="font-mono-num py-2 pr-3 text-[11px] text-zinc-300">
                      {l.affectedUserId || l.targetResourceId}
                    </td>
                    <td className="py-2 text-zinc-200">
                      <div>{l.summary}</div>
                      {(l.previousValue || l.newValue) && (
                        <div className="font-mono-num text-[10px] text-zinc-500">
                          {l.previousValue} → {l.newValue}
                        </div>
                      )}
                    </td>
                  </tr>
                ))}
                {filteredLogs.length === 0 && (
                  <tr>
                    <td colSpan={6} className="py-10 text-center text-zinc-500">No audit records match your filter.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      ) : (
        <LuxuryCard
          title="Executive Platform Summary Report"
          subtitle="Live aggregated figures directly from production Firestore"
          action={
            analytics && (
              <button
                type="button"
                onClick={() =>
                  exportRowsToCsv(
                    `lala_executive_report_${Date.now()}.csv`,
                    Object.entries(analytics).map(([metric, value]) => ({ metric, value }))
                  )
                }
                className={btnSecondaryCls}
              >
                <Download className="h-3.5 w-3.5" /> Download KPI CSV
              </button>
            )
          }
        >
          {analytics ? (
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
              {Object.entries(analytics).map(([k, v]) => (
                <div key={k} className="rounded-xl border border-white/10 bg-[#0C0A12] p-3.5">
                  <div className="text-[10px] font-semibold uppercase tracking-wider text-zinc-400">
                    {k.replace(/([A-Z])/g, " $1")}
                  </div>
                  <div className="font-mono-num mt-1 text-xl font-bold text-[#F5C451]">{formatNumber(v)}</div>
                </div>
              ))}
            </div>
          ) : (
            <div className="py-10 text-center text-xs text-zinc-500">
              Executive report metrics will appear once Cloud Function `ceoGetExecutiveAnalytics` is deployed.
            </div>
          )}
        </LuxuryCard>
      )}
    </div>
  );
}

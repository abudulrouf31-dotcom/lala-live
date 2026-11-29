import { useEffect, useState, type FormEvent } from "react";
import { Building2, Users, GitBranch, ArrowRightLeft } from "lucide-react";
import { callCloudFn, subscribeAgencies, subscribeHosts, updateCollectionDoc } from "../lib/adminService";
import type { AgencyRecord, HostRecord } from "../types/admin";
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
  selectCls,
} from "../components/UiPrimitives";

type TabKey = "agencies" | "hierarchy" | "hosts";

export function HostAndAgencyPage() {
  const [tab, setTab] = useState<TabKey>("agencies");
  const [agencies, setAgencies] = useState<AgencyRecord[]>([]);
  const [hosts, setHosts] = useState<HostRecord[]>([]);
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ tone: "success" | "error"; msg: string } | null>(null);

  // Hierarchy transfer form
  const [childUid, setChildUid] = useState("");
  const [newParentUid, setNewParentUid] = useState("");
  const [transferReason, setTransferReason] = useState("CEO hierarchy rebalance");

  useEffect(() => {
    const u1 = subscribeAgencies(setAgencies);
    const u2 = subscribeHosts(setHosts);
    return () => {
      u1();
      u2();
    };
  }, []);

  const mainAgencies = agencies.filter((a) => !a.parentAgentUid);
  const subAgencies = agencies.filter((a) => Boolean(a.parentAgentUid));

  const updateAgencyStatus = async (a: AgencyRecord, status: "approved" | "suspended" | "rejected") => {
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("ceoManageAgencyAndPrivilege", {
        agentUid: a.agentUid,
        agencyName: a.agencyName,
        status,
        agentPrivilegeActive: status === "approved" ? a.agentPrivilegeActive : false,
        commissionRate: a.commissionRate,
        reason: `CEO Web set agency status -> ${status}`,
      });
      setFeedback({ tone: "success", msg: `Agency ${a.agencyName} updated -> ${status}.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Failed to update agency." });
    } finally {
      setBusy(false);
    }
  };

  const handleTransferHierarchy = async (e: FormEvent) => {
    e.preventDefault();
    if (!childUid.trim()) return;
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("transferAgencyHierarchy", {
        agencyUid: childUid.trim(),
        newParentAgentUid: newParentUid.trim(),
        reason: transferReason || "CEO transfer",
      });
      setFeedback({ tone: "success", msg: "Agency hierarchy transferred atomically with cycle protection." });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Hierarchy transfer failed." });
    } finally {
      setBusy(false);
    }
  };

  const updateHostStatus = async (host: HostRecord, status: "approved" | "suspended") => {
    setBusy(true);
    setFeedback(null);
    try {
      await updateCollectionDoc("hosts", host.id, { status, verified: status === "approved" });
      setFeedback({ tone: "success", msg: `Host ${host.displayName} updated -> ${status}.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Failed to update host." });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      {feedback && <FeedbackBanner message={feedback.msg} tone={feedback.tone} onDismiss={() => setFeedback(null)} />}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatTile label="Total Agencies" value={agencies.length} icon={<Building2 className="h-5 w-5" />} />
        <StatTile label="Main Agencies" value={mainAgencies.length} icon={<GitBranch className="h-5 w-5" />} tone="gold" />
        <StatTile label="Sub-Agencies" value={subAgencies.length} icon={<ArrowRightLeft className="h-5 w-5" />} tone="sky" />
        <StatTile label="Registered Hosts" value={hosts.length} icon={<Users className="h-5 w-5" />} tone="emerald" />
      </div>

      <TabPills
        tabs={[
          { id: "agencies", label: "Agency Management", badge: agencies.filter((a) => a.status === "pending").length },
          { id: "hierarchy", label: "Main Agency & Sub-Agency Tree" },
          { id: "hosts", label: "Host Management", badge: hosts.length },
        ]}
        active={tab}
        onChange={setTab}
      />

      {tab === "agencies" && (
        <LuxuryCard title={`All Agencies (${agencies.length})`}>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">Agency</th>
                  <th className="py-2 pr-3">Type</th>
                  <th className="py-2 pr-3">Rate / Rank</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2 text-right">CEO Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {agencies.map((a) => (
                  <tr key={a.agentUid}>
                    <td className="py-2.5 pr-3">
                      <div className="font-semibold text-zinc-100">{a.agencyName}</div>
                      <div className="font-mono-num text-[10px] text-zinc-400">{a.agencyIdCode} • {a.agentUid}</div>
                    </td>
                    <td className="py-2.5 pr-3">
                      <StatusPill status={a.parentAgentUid ? "sub_agency" : "main_agency"} />
                    </td>
                    <td className="font-mono-num py-2.5 pr-3 text-[#FFE6A3]">
                      {a.commissionRate}% • Rank {a.agentRank}
                    </td>
                    <td className="py-2.5 pr-3"><StatusPill status={a.status} /></td>
                    <td className="py-2.5 text-right">
                      <div className="inline-flex gap-1.5">
                        <button type="button" disabled={busy} onClick={() => updateAgencyStatus(a, "approved")} className={btnSuccessCls}>
                          Approve
                        </button>
                        <button type="button" disabled={busy} onClick={() => updateAgencyStatus(a, "suspended")} className={btnDangerCls}>
                          Suspend
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
                {agencies.length === 0 && (
                  <tr>
                    <td colSpan={5} className="py-8 text-center text-zinc-500">No agencies registered yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      )}

      {tab === "hierarchy" && (
        <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
          <LuxuryCard
            title="Transfer Main / Sub-Agency Hierarchy"
            subtitle="Server-verified transferAgencyHierarchy Cloud Function with loop/cycle prevention"
            className="xl:col-span-5"
          >
            <form onSubmit={handleTransferHierarchy} className="space-y-3">
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Child Agency</label>
                <select required value={childUid} onChange={(e) => setChildUid(e.target.value)} className={selectCls}>
                  <option value="">Select agency...</option>
                  {agencies.map((a) => (
                    <option key={a.agentUid} value={a.agentUid}>
                      {a.agencyName} ({a.agencyIdCode})
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">New Parent Main Agency (leave empty to promote to Main Agency)</label>
                <select value={newParentUid} onChange={(e) => setNewParentUid(e.target.value)} className={selectCls}>
                  <option value="">None (Top-Level Main Agency)</option>
                  {agencies
                    .filter((a) => a.agentUid !== childUid)
                    .map((a) => (
                      <option key={a.agentUid} value={a.agentUid}>
                        {a.agencyName} ({a.commissionRate}%)
                      </option>
                    ))}
                </select>
              </div>
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Transfer Reason</label>
                <input value={transferReason} onChange={(e) => setTransferReason(e.target.value)} className={inputCls} />
              </div>
              <button type="submit" disabled={busy} className="gold-btn w-full rounded-xl py-2.5 text-xs">
                Execute Hierarchy Transfer
              </button>
            </form>
          </LuxuryCard>

          <LuxuryCard title="Main Agency → Sub-Agency Map" className="xl:col-span-7">
            <div className="space-y-3">
              {mainAgencies.map((main) => {
                const kids = subAgencies.filter((s) => s.parentAgentUid === main.agentUid);
                return (
                  <div key={main.agentUid} className="rounded-xl border border-[#F5C451]/25 bg-[#0C0A12] p-3.5">
                    <div className="flex items-center justify-between">
                      <div>
                        <span className="font-bold text-[#FFE6A3]">{main.agencyName}</span>
                        <span className="ml-2 text-[11px] text-zinc-400">Rate {main.commissionRate}% • {kids.length} sub-agencies</span>
                      </div>
                      <StatusPill status={main.status} />
                    </div>
                    {kids.length > 0 && (
                      <div className="mt-2.5 space-y-1.5 border-l-2 border-[#F5C451]/30 pl-3">
                        {kids.map((k) => (
                          <div key={k.agentUid} className="flex items-center justify-between text-xs text-zinc-300">
                            <span>↳ {k.agencyName} ({k.commissionRate}%)</span>
                            <StatusPill status={k.status} />
                          </div>
                        ))}
                      </div>
                    )}
                  </div>
                );
              })}
              {mainAgencies.length === 0 && <div className="py-8 text-center text-xs text-zinc-500">No main agencies found.</div>}
            </div>
          </LuxuryCard>
        </div>
      )}

      {tab === "hosts" && (
        <LuxuryCard title={`Host Management Directory (${hosts.length})`}>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">Host</th>
                  <th className="py-2 pr-3">Agency</th>
                  <th className="py-2 pr-3 text-right">Diamonds Earned</th>
                  <th className="py-2 pr-3 text-right">Hours / Valid Days</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {hosts.map((h) => (
                  <tr key={h.id}>
                    <td className="py-2.5 pr-3">
                      <div className="font-semibold text-zinc-100">{h.displayName}</div>
                      <div className="font-mono-num text-[10px] text-zinc-400">ID: {h.lalaId || h.userId}</div>
                    </td>
                    <td className="py-2.5 pr-3 text-zinc-300">{h.agencyName || "Independent"}</td>
                    <td className="font-mono-num py-2.5 pr-3 text-right font-bold text-sky-300">{formatNumber(h.totalDiamondsEarned)} 💎</td>
                    <td className="font-mono-num py-2.5 pr-3 text-right text-zinc-300">{h.liveHoursThisMonth}h / {h.validDaysThisMonth}d</td>
                    <td className="py-2.5 pr-3"><StatusPill status={h.status} /></td>
                    <td className="py-2.5 text-right">
                      <div className="inline-flex gap-1.5">
                        <button type="button" disabled={busy} onClick={() => updateHostStatus(h, "approved")} className={btnSecondaryCls}>Approve</button>
                        <button type="button" disabled={busy} onClick={() => updateHostStatus(h, "suspended")} className={btnDangerCls}>Suspend</button>
                      </div>
                    </td>
                  </tr>
                ))}
                {hosts.length === 0 && (
                  <tr>
                    <td colSpan={6} className="py-8 text-center text-zinc-500">No host profiles found.</td>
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

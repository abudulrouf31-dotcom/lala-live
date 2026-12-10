import { useEffect, useState, type FormEvent } from "react";
import { Building2, Users, GitBranch, ArrowRightLeft, ShieldCheck, AlertTriangle } from "lucide-react";
import {
  callCloudFn,
  issueHostViolation,
  reviewAgencyBadge,
  subscribeAgencies,
  subscribeAgencyBadges,
  subscribeHostInvites,
  subscribeHostViolations,
  subscribeHosts,
  updateCollectionDoc,
} from "../lib/adminService";
import type {
  AgencyBadgeAdminRecord,
  AgencyRecord,
  HostInviteAdminRecord,
  HostRecord,
  HostViolationAdminRecord,
} from "../types/admin";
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

import {
  approveAndActivatePolicy,
  subscribeActivePolicy,
} from "../lib/policyService";
import { createDefaultPolicyConfig, type PlatformPolicyConfig } from "../types/policy";

type TabKey = "agencies" | "tiers" | "hierarchy" | "hosts" | "badges" | "invites" | "violations";

export function HostAndAgencyPage() {
  const [tab, setTab] = useState<TabKey>("agencies");
  const [agencies, setAgencies] = useState<AgencyRecord[]>([]);
  const [hosts, setHosts] = useState<HostRecord[]>([]);
  const [badges, setBadges] = useState<AgencyBadgeAdminRecord[]>([]);
  const [invites, setInvites] = useState<HostInviteAdminRecord[]>([]);
  const [violations, setViolations] = useState<HostViolationAdminRecord[]>([]);
  const [policy, setPolicy] = useState<PlatformPolicyConfig>(() => createDefaultPolicyConfig());
  const [tierRates, setTierRates] = useState<number[]>([4, 8, 12, 16, 20]);
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ tone: "success" | "error"; msg: string } | null>(null);

  // Hierarchy transfer form
  const [childUid, setChildUid] = useState("");
  const [newParentUid, setNewParentUid] = useState("");
  const [transferReason, setTransferReason] = useState("CEO hierarchy rebalance");

  // Violation / Ban form
  const [vioHostUid, setVioHostUid] = useState("");
  const [vioSeverity, setVioSeverity] = useState<"warning" | "fine" | "suspend" | "ban">("warning");
  const [vioReason, setVioReason] = useState("");
  const [vioEvidenceUrl, setVioEvidenceUrl] = useState("");
  const [vioDurationHours, setVioDurationHours] = useState("24");
  const [vioPermanent, setVioPermanent] = useState(false);

  useEffect(() => {
    const u1 = subscribeAgencies(setAgencies);
    const u2 = subscribeHosts(setHosts);
    const u3 = subscribeAgencyBadges(setBadges);
    const u4 = subscribeHostInvites(setInvites);
    const u5 = subscribeHostViolations(setViolations);
    const u6 = subscribeActivePolicy((p) => {
      setPolicy(p);
      if (Array.isArray(p.agentLevels) && p.agentLevels.length === 5) {
        setTierRates(p.agentLevels.map((l) => Math.min(20, Math.max(1, Math.round(Number(l.commissionPercent || 4))))));
      }
    });
    return () => {
      u1();
      u2();
      u3();
      u4();
      u5();
      u6();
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

  const handleReviewBadge = async (b: AgencyBadgeAdminRecord, approve: boolean) => {
    setBusy(true);
    setFeedback(null);
    try {
      await reviewAgencyBadge(b.agencyUid, approve, approve ? "Approved by CEO" : "Does not meet badge guidelines");
      setFeedback({ tone: "success", msg: `Badge "${b.badgeText}" ${approve ? "approved and live" : "rejected"}.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Failed to review badge." });
    } finally {
      setBusy(false);
    }
  };

  const handleIssueViolation = async (e: FormEvent) => {
    e.preventDefault();
    const host = hosts.find((h) => h.userId === vioHostUid || h.id === vioHostUid);
    if (!vioHostUid.trim() || !vioReason.trim()) return;
    setBusy(true);
    setFeedback(null);
    try {
      await issueHostViolation({
        hostUid: host?.userId || vioHostUid.trim(),
        hostName: host?.displayName || "Host",
        agencyUid: host?.agencyUid || "",
        violationType: vioSeverity === "ban" ? "host_ban" : "policy_violation",
        severity: vioSeverity,
        reason: vioReason.trim(),
        evidenceUrl: vioEvidenceUrl.trim(),
        banDurationHours: vioPermanent ? 0 : Number(vioDurationHours || 0),
        permanentBan: vioPermanent || vioSeverity === "ban",
      });
      setVioReason("");
      setVioEvidenceUrl("");
      setFeedback({ tone: "success", msg: "Host violation recorded & synced to Host and Agency Owner." });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Failed to record violation." });
    } finally {
      setBusy(false);
    }
  };

      const handleSaveCommissionTiers = async (e: FormEvent) => {
    e.preventDefault();
    const clamped = tierRates.map((r) => Math.min(20, Math.max(1, Math.round(r))));
    for (let i = 1; i < clamped.length; i++) {
      if (clamped[i] < clamped[i - 1]) {
        setFeedback({ tone: "error", msg: "Commission tiers must be non-decreasing from L1 to L5 (max 20%)." });
        return;
      }
    }
    setBusy(true);
    setFeedback(null);
    try {
      const updatedLevels = policy.agentLevels.map((lvl, idx) => ({
        ...lvl,
        levelCode: `A${idx + 1}`,
        commissionPercent: clamped[idx],
      }));
      const res = await approveAndActivatePolicy(
        { ...policy, agentLevels: updatedLevels },
        "Agency Center L1-L5 Tiers",
        `Updated unified L1–L5 agency commission tiers: ${clamped.join("% / ")}% (70% Host Base)`
      );
      setFeedback({ tone: "success", msg: `Published L1–L5 Agency Tiers live (Policy v${res.newVersion}).` });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Failed to publish tiers." });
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
          { id: "agencies", label: "Agencies", badge: agencies.filter((a) => a.status === "pending").length },
          { id: "tiers", label: "L1–L5 Tiers (4–20%)" },
          { id: "hierarchy", label: "Main & Sub-Agency Tree" },
          { id: "hosts", label: "Host Directory", badge: hosts.length },
          { id: "badges", label: "Badge Approvals", badge: badges.filter((b) => b.status === "pending").length },
          { id: "invites", label: "Host Invites", badge: invites.filter((i) => i.status === "pending").length },
          { id: "violations", label: "Violations & Bans", badge: violations.length },
        ]}
        active={tab}
        onChange={setTab}
      />

      {tab === "tiers" && (
        <LuxuryCard
          title="Unified Agency Commission Tiers (L1–L5 • 70% Host Base • Max 20%)"
          subtitle="Single authoritative commission table synced live to every Agent Center and backend gift settlement."
        >
          <form onSubmit={handleSaveCommissionTiers} className="space-y-4 text-xs">
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-5">
              {tierRates.map((rate, idx) => {
                const sample100k = Math.floor((70000 * rate) / 100);
                return (
                  <div key={idx} className="rounded-xl border border-[#F5C451]/25 bg-[#0C0A12] p-3">
                    <div className="font-bold text-[#FFE6A3]">Level {idx + 1} (A{idx + 1})</div>
                    <label className="mt-2 block text-[10px] text-zinc-400">Commission % (1–20)</label>
                    <input
                      type="number"
                      min={1}
                      max={20}
                      value={rate}
                      onChange={(e) => {
                        const next = [...tierRates];
                        next[idx] = Number(e.target.value || 0);
                        setTierRates(next);
                      }}
                      className={`${inputCls} mt-1`}
                    />
                    <div className="mt-2 font-mono-num text-[11px] text-emerald-300">
                      100k gift → {formatNumber(sample100k)} gems
                    </div>
                  </div>
                );
              })}
            </div>
            <button type="submit" disabled={busy} className="gold-btn rounded-xl px-5 py-2.5 text-xs font-bold disabled:opacity-50">
              Publish Unified L1–L5 Commission Tiers Live
            </button>
          </form>
        </LuxuryCard>
      )}

      {tab === "agencies" && (
        <LuxuryCard title={`All Agencies (${agencies.length})`}>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">Agency</th>
                  <th className="py-2 pr-3">Type</th>
                  <th className="py-2 pr-3">Tier / Commission</th>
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
                      {Math.min(20, a.commissionRate)}% (70% base)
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

      {tab === "badges" && (
        <LuxuryCard title={`Agency Badge Approvals (${badges.length})`}>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">Agency</th>
                  <th className="py-2 pr-3">Requested Badge</th>
                  <th className="py-2 pr-3 text-right">30-Day Income</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2 text-right">CEO Decision</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {badges.map((b) => (
                  <tr key={b.agencyUid}>
                    <td className="py-2.5 pr-3">
                      <div className="font-semibold text-zinc-100">{b.agencyName}</div>
                      <div className="font-mono-num text-[10px] text-zinc-400">{b.agencyCode || b.agencyUid}</div>
                    </td>
                    <td className="py-2.5 pr-3">
                      <span className="inline-flex items-center gap-1 rounded-full border border-amber-400/50 bg-amber-950/50 px-2.5 py-0.5 font-bold text-amber-200">
                        <ShieldCheck className="h-3.5 w-3.5" />
                        {b.badgeText}
                      </span>
                      <div className="mt-0.5 text-[10px] text-zinc-500">Edits this month: {b.modificationsThisMonth}/2</div>
                    </td>
                    <td className="font-mono-num py-2.5 pr-3 text-right text-zinc-200">
                      {formatNumber(b.current30dIncome)} / {formatNumber(b.minMonthlyIncomeRequired)}
                    </td>
                    <td className="py-2.5 pr-3"><StatusPill status={b.status} /></td>
                    <td className="py-2.5 text-right">
                      <div className="inline-flex gap-1.5">
                        <button type="button" disabled={busy} onClick={() => handleReviewBadge(b, true)} className={btnSuccessCls}>Approve</button>
                        <button type="button" disabled={busy} onClick={() => handleReviewBadge(b, false)} className={btnDangerCls}>Reject</button>
                      </div>
                    </td>
                  </tr>
                ))}
                {badges.length === 0 && (
                  <tr>
                    <td colSpan={5} className="py-8 text-center text-zinc-500">No agency badge requests submitted yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      )}

      {tab === "invites" && (
        <LuxuryCard title={`Host Add Invitations Audit (${invites.length})`}>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">Agency</th>
                  <th className="py-2 pr-3">Invited Host</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2 pr-3">Note</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {invites.map((inv) => (
                  <tr key={inv.id}>
                    <td className="py-2.5 pr-3 font-semibold text-zinc-100">{inv.agencyName} ({inv.agencyCode})</td>
                    <td className="py-2.5 pr-3 text-zinc-200">{inv.hostName} • ID:{inv.hostLalaId || inv.hostUid}</td>
                    <td className="py-2.5 pr-3"><StatusPill status={inv.status} /></td>
                    <td className="py-2.5 pr-3 text-zinc-400">{inv.note || "—"}</td>
                  </tr>
                ))}
                {invites.length === 0 && (
                  <tr>
                    <td colSpan={4} className="py-8 text-center text-zinc-500">No host invitations recorded yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      )}

      {tab === "violations" && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
          <LuxuryCard title="Issue Host Violation / Ban">
            <form onSubmit={handleIssueViolation} className="space-y-3 text-xs">
              <div>
                <label className="mb-1 block text-zinc-400">Select Host</label>
                <select value={vioHostUid} onChange={(e) => setVioHostUid(e.target.value)} className={selectCls} required>
                  <option value="">Choose a host...</option>
                  {hosts.map((h) => (
                    <option key={h.id} value={h.userId || h.id}>
                      {h.displayName} ({h.agencyName || "Independent"})
                    </option>
                  ))}
                </select>
              </div>
              <div>
                <label className="mb-1 block text-zinc-400">Severity</label>
                <select value={vioSeverity} onChange={(e) => setVioSeverity(e.target.value as "warning" | "fine" | "suspend" | "ban")} className={selectCls}>
                  <option value="warning">Warning</option>
                  <option value="fine">Fine / Deduction</option>
                  <option value="suspend">Temporary Suspension</option>
                  <option value="ban">Permanent Ban</option>
                </select>
              </div>
              <div>
                <label className="mb-1 block text-zinc-400">Violation Reason (Visible to Host & Agency)</label>
                <input value={vioReason} onChange={(e) => setVioReason(e.target.value)} placeholder="e.g. Policy violation during live stream" className={inputCls} required />
              </div>
              <div>
                <label className="mb-1 block text-zinc-400">Evidence URL (Optional)</label>
                <input value={vioEvidenceUrl} onChange={(e) => setVioEvidenceUrl(e.target.value)} placeholder="https://..." className={inputCls} />
              </div>
              <div className="flex items-center gap-3">
                <div className="flex-1">
                  <label className="mb-1 block text-zinc-400">Ban Hours</label>
                  <input type="number" min={0} value={vioDurationHours} onChange={(e) => setVioDurationHours(e.target.value)} disabled={vioPermanent} className={inputCls} />
                </div>
                <label className="mt-5 flex items-center gap-1.5 text-zinc-300">
                  <input type="checkbox" checked={vioPermanent} onChange={(e) => setVioPermanent(e.target.checked)} />
                  Permanent
                </label>
              </div>
              <button type="submit" disabled={busy} className={`${btnDangerCls} w-full py-2.5`}>
                <AlertTriangle className="mr-1.5 inline h-3.5 w-3.5" />
                Record Violation & Notify
              </button>
            </form>
          </LuxuryCard>

          <div className="lg:col-span-2">
            <LuxuryCard title={`Host Violations & Bans Log (${violations.length})`}>
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead>
                    <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                      <th className="py-2 pr-3">Host</th>
                      <th className="py-2 pr-3">Severity / Duration</th>
                      <th className="py-2 pr-3">Reason</th>
                      <th className="py-2 pr-3">Issued By</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-white/6">
                    {violations.map((v) => (
                      <tr key={v.id}>
                        <td className="py-2.5 pr-3 font-semibold text-zinc-100">{v.hostName}</td>
                        <td className="py-2.5 pr-3">
                          <StatusPill status={v.permanentBan ? "permanent_ban" : v.severity} />
                          {!v.permanentBan && v.banDurationHours > 0 && (
                            <span className="ml-1.5 text-[10px] text-amber-300">{v.banDurationHours}h</span>
                          )}
                        </td>
                        <td className="py-2.5 pr-3 text-zinc-300">{v.reason}</td>
                        <td className="py-2.5 pr-3 text-zinc-400">{v.issuedByName}</td>
                      </tr>
                    ))}
                    {violations.length === 0 && (
                      <tr>
                        <td colSpan={4} className="py-8 text-center text-zinc-500">No host violations recorded.</td>
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>
            </LuxuryCard>
          </div>
        </div>
      )}
    </div>
  );
}


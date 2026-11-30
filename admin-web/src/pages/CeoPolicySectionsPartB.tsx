import { useState } from "react";
import {
  CheckCircle2,
  XCircle,
  AlertTriangle,
  Plus,
  Trash2,
  Download,
} from "lucide-react";
import type {
  ExchangeTransactionRecord,
  GoldenHostApplicationRecord,
  HostViolationRecord,
  PlatformPolicyConfig,
  PolicyAuditLogRecord,
} from "../types/policy";
import { exportRowsToCsv } from "../lib/adminService";
import {
  LuxuryCard,
  StatusPill,
  btnDangerCls,
  btnSecondaryCls,
  btnSuccessCls,
  formatNumber,
  formatTime,
  inputCls,
  selectCls,
} from "../components/UiPrimitives";

export type PolicySectionId =
  | "s1_agent_commission"
  | "s2_agency_commission"
  | "s3_host_commission"
  | "s4_gift_distribution"
  | "s5_coin_gem_exchange"
  | "s6_withdrawal_points"
  | "s7_conversion_rates"
  | "s8_withdrawal_fees"
  | "s9_min_max_withdrawal"
  | "s10_host_agency_eligibility"
  | "s11_tasks_rewards"
  | "s12_referral_commission"
  | "s13_agency_tiers_bd"
  | "s14_leaderboard_rewards"
  | "s15_payment_methods"
  | "s16_platform_revenue"
  | "s17_financial_reports"
  | "s18_audit_versions";

interface PartBProps {
  section: PolicySectionId;
  draft: PlatformPolicyConfig;
  setDraft: (updater: (prev: PlatformPolicyConfig) => PlatformPolicyConfig) => void;
  auditLogs: PolicyAuditLogRecord[];
  goldenApps: GoldenHostApplicationRecord[];
  exchanges: ExchangeTransactionRecord[];
  violations: HostViolationRecord[];
  busy: boolean;
  onReviewGoldenApp: (id: string, status: "approved" | "rejected", note: string) => Promise<void>;
  onAddViolation: (payload: {
    hostUid: string;
    hostName: string;
    agencyUid: string;
    violationType: string;
    penaltySummary: string;
    severity: "warning" | "minor" | "major" | "ban";
  }) => Promise<void>;
}

export function CeoPolicySectionsPartB({
  section,
  draft,
  setDraft,
  auditLogs,
  goldenApps,
  exchanges,
  violations,
  busy,
  onReviewGoldenApp,
  onAddViolation,
}: PartBProps) {
  const [reviewNote, setReviewNote] = useState("");
  const [vHostUid, setVHostUid] = useState("");
  const [vHostName, setVHostName] = useState("");
  const [vAgencyUid, setVAgencyUid] = useState("");
  const [vType, setVType] = useState("Policy Violation");
  const [vPenalty, setVPenalty] = useState("Warning & Golden Host eligibility hold");
  const [vSeverity, setVSeverity] = useState<"warning" | "minor" | "major" | "ban">("warning");

  if (section === "s10_host_agency_eligibility") {
    return (
      <div className="space-y-4">
        <LuxuryCard
          title="10. Host & Agency Eligibility & Compliance Rules"
          subtitle="Live verification gates, male host Lv10/Lv5 thresholds, 7-day Add Host, 14-day Leave/Auto-Release & 30-day 7-Active-Host rules"
        >
          <div className="grid grid-cols-1 gap-4 md:grid-cols-3 text-xs">
            <label className="space-y-1">
              <span className="text-zinc-400">Male Host Live Min Level</span>
              <input
                type="number"
                className={inputCls}
                value={draft.hostPolicy.maleHostLiveMinLevel}
                onChange={(e) =>
                  setDraft((p) => ({
                    ...p,
                    hostPolicy: { ...p.hostPolicy, maleHostLiveMinLevel: Number(e.target.value) || 0 },
                  }))
                }
              />
            </label>
            <label className="space-y-1">
              <span className="text-zinc-400">Male Host Party Room Min Level</span>
              <input
                type="number"
                className={inputCls}
                value={draft.hostPolicy.maleHostPartyMinLevel}
                onChange={(e) =>
                  setDraft((p) => ({
                    ...p,
                    hostPolicy: { ...p.hostPolicy, maleHostPartyMinLevel: Number(e.target.value) || 0 },
                  }))
                }
              />
            </label>
            <label className="space-y-1">
              <span className="text-zinc-400">Valid Live Day Min Minutes</span>
              <input
                type="number"
                className={inputCls}
                value={draft.hostPolicy.validLiveDayMinMinutes}
                onChange={(e) =>
                  setDraft((p) => ({
                    ...p,
                    hostPolicy: { ...p.hostPolicy, validLiveDayMinMinutes: Number(e.target.value) || 60 },
                  }))
                }
              />
            </label>
            <label className="space-y-1">
              <span className="text-zinc-400">New Host Direct Add Window (Days)</span>
              <input
                type="number"
                className={inputCls}
                value={draft.agencyPolicy.newHostDirectAddDays}
                onChange={(e) =>
                  setDraft((p) => ({
                    ...p,
                    agencyPolicy: { ...p.agencyPolicy, newHostDirectAddDays: Number(e.target.value) || 7 },
                  }))
                }
              />
            </label>
            <label className="space-y-1">
              <span className="text-zinc-400">Change of Agency Cooldown (Days)</span>
              <input
                type="number"
                className={inputCls}
                value={draft.agencyPolicy.hostLeaveCooldownDays}
                onChange={(e) =>
                  setDraft((p) => ({
                    ...p,
                    agencyPolicy: { ...p.agencyPolicy, hostLeaveCooldownDays: Number(e.target.value) || 14 },
                  }))
                }
              />
            </label>
            <label className="space-y-1">
              <span className="text-zinc-400">Inactive Agent Auto-Release (Days)</span>
              <input
                type="number"
                className={inputCls}
                value={draft.agencyPolicy.inactiveAgentAutoReleaseDays}
                onChange={(e) =>
                  setDraft((p) => ({
                    ...p,
                    agencyPolicy: { ...p.agencyPolicy, inactiveAgentAutoReleaseDays: Number(e.target.value) || 14 },
                  }))
                }
              />
            </label>
            <label className="space-y-1">
              <span className="text-zinc-400">Agency 30-Day Active Host Retention Min</span>
              <input
                type="number"
                className={inputCls}
                value={draft.agencyPolicy.minActiveHostsPer30Days}
                onChange={(e) =>
                  setDraft((p) => ({
                    ...p,
                    agencyPolicy: { ...p.agencyPolicy, minActiveHostsPer30Days: Number(e.target.value) || 7 },
                  }))
                }
              />
            </label>
            <label className="flex items-center gap-2 rounded-xl border border-white/10 bg-[#0C0A12] px-3 py-2">
              <input
                type="checkbox"
                checked={draft.hostPolicy.requireFaceVerificationForLive}
                onChange={(e) =>
                  setDraft((p) => ({
                    ...p,
                    hostPolicy: { ...p.hostPolicy, requireFaceVerificationForLive: e.target.checked },
                  }))
                }
              />
              <span className="text-zinc-200">Require Face Verification Before Live</span>
            </label>
            <label className="flex items-center gap-2 rounded-xl border border-white/10 bg-[#0C0A12] px-3 py-2">
              <input
                type="checkbox"
                checked={draft.hostPolicy.requireProfileAndCoverForLive}
                onChange={(e) =>
                  setDraft((p) => ({
                    ...p,
                    hostPolicy: { ...p.hostPolicy, requireProfileAndCoverForLive: e.target.checked },
                  }))
                }
              />
              <span className="text-zinc-200">Require Profile + Cover Photo Before Live</span>
            </label>
          </div>
        </LuxuryCard>

        <LuxuryCard title="Record Host Violation" subtitle="Logged to host_violations and visible in Agent & Host Portals">
          <div className="grid grid-cols-1 gap-3 md:grid-cols-3 text-xs">
            <input value={vHostUid} onChange={(e) => setVHostUid(e.target.value)} placeholder="Host UID" className={inputCls} />
            <input value={vHostName} onChange={(e) => setVHostName(e.target.value)} placeholder="Host Display Name" className={inputCls} />
            <input value={vAgencyUid} onChange={(e) => setVAgencyUid(e.target.value)} placeholder="Agency UID (optional)" className={inputCls} />
            <input value={vType} onChange={(e) => setVType(e.target.value)} placeholder="Violation Type" className={inputCls} />
            <input value={vPenalty} onChange={(e) => setVPenalty(e.target.value)} placeholder="Penalty Summary" className={inputCls} />
            <div className="flex gap-2">
              <select value={vSeverity} onChange={(e) => setVSeverity(e.target.value as typeof vSeverity)} className={selectCls}>
                <option value="warning">Warning</option>
                <option value="minor">Minor</option>
                <option value="major">Major</option>
                <option value="ban">Ban</option>
              </select>
              <button
                type="button"
                disabled={busy || !vHostUid.trim()}
                onClick={async () => {
                  await onAddViolation({
                    hostUid: vHostUid,
                    hostName: vHostName,
                    agencyUid: vAgencyUid,
                    violationType: vType,
                    penaltySummary: vPenalty,
                    severity: vSeverity,
                  });
                  setVHostUid("");
                  setVHostName("");
                }}
                className={btnDangerCls}
              >
                <AlertTriangle className="h-3.5 w-3.5" /> Record
              </button>
            </div>
          </div>
          {violations.length > 0 && (
            <div className="mt-4 max-h-56 overflow-auto">
              <table className="w-full text-left text-xs">
                <thead>
                  <tr className="border-b border-white/10 text-[10px] uppercase text-zinc-400">
                    <th className="py-1.5 pr-3">Host</th>
                    <th className="py-1.5 pr-3">Violation</th>
                    <th className="py-1.5 pr-3">Penalty</th>
                    <th className="py-1.5 pr-3">Severity</th>
                    <th className="py-1.5 text-right">Time</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-white/6">
                  {violations.slice(0, 20).map((v) => (
                    <tr key={v.id}>
                      <td className="py-2 pr-3 font-semibold text-zinc-100">{v.hostName}</td>
                      <td className="py-2 pr-3 text-zinc-300">{v.violationType}</td>
                      <td className="py-2 pr-3 text-zinc-400">{v.penaltySummary}</td>
                      <td className="py-2 pr-3"><StatusPill status={v.severity} /></td>
                      <td className="py-2 text-right text-zinc-500">{formatTime(v.createdAtMillis)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </LuxuryCard>
      </div>
    );
  }

  if (section === "s11_tasks_rewards") {
    return (
      <div className="space-y-4">
        <LuxuryCard
          title="11. Task & Reward Settings (5 Categories)"
          subtitle="Golden Host (Rule 1 Double Lucky + Rule 2 Independent Tracks), 7-Day Task (Lv0–Lv8 GMT+8), Invite Friends, Lala Bond, Regular User & Games"
        >
          <div className="grid grid-cols-1 gap-3 md:grid-cols-3 text-xs mb-4">
            <label className="space-y-1">
              <span className="text-zinc-400">Golden Host Claim Window</span>
              <input
                className={inputCls}
                value={draft.taskPolicy.goldenHostClaimWindow}
                onChange={(e) =>
                  setDraft((p) => ({
                    ...p,
                    taskPolicy: { ...p.taskPolicy, goldenHostClaimWindow: e.target.value },
                  }))
                }
              />
            </label>
            <label className="flex items-center gap-2 rounded-xl border border-white/10 bg-[#0C0A12] px-3 py-2">
              <input
                type="checkbox"
                checked={draft.taskPolicy.goldenHostRule1DoubleLucky}
                onChange={(e) =>
                  setDraft((p) => ({
                    ...p,
                    taskPolicy: { ...p.taskPolicy, goldenHostRule1DoubleLucky: e.target.checked },
                  }))
                }
              />
              <span className="text-zinc-200">Rule 1: Double Reward on Lucky Target</span>
            </label>
            <label className="flex items-center gap-2 rounded-xl border border-white/10 bg-[#0C0A12] px-3 py-2">
              <input
                type="checkbox"
                checked={draft.taskPolicy.goldenHostRule2IndependentTracks}
                onChange={(e) =>
                  setDraft((p) => ({
                    ...p,
                    taskPolicy: { ...p.taskPolicy, goldenHostRule2IndependentTracks: e.target.checked },
                  }))
                }
              />
              <span className="text-zinc-200">Rule 2: Independent Regular vs Lucky Tracks</span>
            </label>
          </div>

          <div className="text-xs font-bold text-[#FFE6A3] mb-2">Golden Host Weekly Tiers</div>
          <div className="overflow-x-auto mb-5">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[10px] uppercase text-zinc-400">
                  <th className="py-1.5 pr-2">Tier</th>
                  <th className="py-1.5 pr-2">Valid Days</th>
                  <th className="py-1.5 pr-2">Regular Gems</th>
                  <th className="py-1.5 pr-2">Lucky Gems</th>
                  <th className="py-1.5 pr-2">Host Reward 💎</th>
                  <th className="py-1.5">Agent Bonus 💎</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {draft.taskPolicy.goldenHostTiers.map((t, idx) => (
                  <tr key={t.tierId}>
                    <td className="py-1.5 pr-2 font-semibold text-[#FFE6A3]">{t.label}</td>
                    <td className="py-1.5 pr-2">
                      <input
                        type="number"
                        className={`${inputCls} w-16`}
                        value={t.requiredValidDays}
                        onChange={(e) =>
                          setDraft((p) => {
                            const next = [...p.taskPolicy.goldenHostTiers];
                            next[idx] = { ...next[idx], requiredValidDays: Number(e.target.value) || 0 };
                            return { ...p, taskPolicy: { ...p.taskPolicy, goldenHostTiers: next } };
                          })
                        }
                      />
                    </td>
                    <td className="py-1.5 pr-2">
                      <input
                        type="number"
                        className={`${inputCls} w-28`}
                        value={t.requiredRegularGems}
                        onChange={(e) =>
                          setDraft((p) => {
                            const next = [...p.taskPolicy.goldenHostTiers];
                            next[idx] = { ...next[idx], requiredRegularGems: Number(e.target.value) || 0 };
                            return { ...p, taskPolicy: { ...p.taskPolicy, goldenHostTiers: next } };
                          })
                        }
                      />
                    </td>
                    <td className="py-1.5 pr-2">
                      <input
                        type="number"
                        className={`${inputCls} w-28`}
                        value={t.requiredLuckyGems}
                        onChange={(e) =>
                          setDraft((p) => {
                            const next = [...p.taskPolicy.goldenHostTiers];
                            next[idx] = { ...next[idx], requiredLuckyGems: Number(e.target.value) || 0 };
                            return { ...p, taskPolicy: { ...p.taskPolicy, goldenHostTiers: next } };
                          })
                        }
                      />
                    </td>
                    <td className="py-1.5 pr-2">
                      <input
                        type="number"
                        className={`${inputCls} w-28`}
                        value={t.hostRewardGems}
                        onChange={(e) =>
                          setDraft((p) => {
                            const next = [...p.taskPolicy.goldenHostTiers];
                            next[idx] = { ...next[idx], hostRewardGems: Number(e.target.value) || 0 };
                            return { ...p, taskPolicy: { ...p.taskPolicy, goldenHostTiers: next } };
                          })
                        }
                      />
                    </td>
                    <td className="py-1.5">
                      <input
                        type="number"
                        className={`${inputCls} w-28`}
                        value={t.agentBonusGems}
                        onChange={(e) =>
                          setDraft((p) => {
                            const next = [...p.taskPolicy.goldenHostTiers];
                            next[idx] = { ...next[idx], agentBonusGems: Number(e.target.value) || 0 };
                            return { ...p, taskPolicy: { ...p.taskPolicy, goldenHostTiers: next } };
                          })
                        }
                      />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div className="text-xs font-bold text-[#FFE6A3] mb-2">7-Day Rolling Live+Party Task Levels (Lv.0 – Lv.8)</div>
          <div className="overflow-x-auto mb-5">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[10px] uppercase text-zinc-400">
                  <th className="py-1.5 pr-2">Level</th>
                  <th className="py-1.5 pr-2">Rolling 7-Day Min Gems</th>
                  <th className="py-1.5 pr-2">Hourly Reward 💎</th>
                  <th className="py-1.5">Daily Lucky Bonus 💎</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {draft.taskPolicy.sevenDayTaskLevels.map((lv, idx) => (
                  <tr key={lv.level}>
                    <td className="py-1.5 pr-2 font-bold text-[#F5C451]">{lv.label}</td>
                    <td className="py-1.5 pr-2">
                      <input
                        type="number"
                        className={`${inputCls} w-32`}
                        value={lv.rolling7DayMinGems}
                        onChange={(e) =>
                          setDraft((p) => {
                            const next = [...p.taskPolicy.sevenDayTaskLevels];
                            next[idx] = { ...next[idx], rolling7DayMinGems: Number(e.target.value) || 0 };
                            return { ...p, taskPolicy: { ...p.taskPolicy, sevenDayTaskLevels: next } };
                          })
                        }
                      />
                    </td>
                    <td className="py-1.5 pr-2">
                      <input
                        type="number"
                        className={`${inputCls} w-28`}
                        value={lv.hourlyRewardGems}
                        onChange={(e) =>
                          setDraft((p) => {
                            const next = [...p.taskPolicy.sevenDayTaskLevels];
                            next[idx] = { ...next[idx], hourlyRewardGems: Number(e.target.value) || 0 };
                            return { ...p, taskPolicy: { ...p.taskPolicy, sevenDayTaskLevels: next } };
                          })
                        }
                      />
                    </td>
                    <td className="py-1.5">
                      <input
                        type="number"
                        className={`${inputCls} w-28`}
                        value={lv.dailyLuckyBonusGems}
                        onChange={(e) =>
                          setDraft((p) => {
                            const next = [...p.taskPolicy.sevenDayTaskLevels];
                            next[idx] = { ...next[idx], dailyLuckyBonusGems: Number(e.target.value) || 0 };
                            return { ...p, taskPolicy: { ...p.taskPolicy, sevenDayTaskLevels: next } };
                          })
                        }
                      />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div className="flex items-center justify-between mb-2">
            <span className="text-xs font-bold text-[#FFE6A3]">Invite Friends / Lala Bond / Regular User Task Items</span>
            <button
              type="button"
              onClick={() =>
                setDraft((p) => ({
                  ...p,
                  taskPolicy: {
                    ...p.taskPolicy,
                    tasks: [
                      ...p.taskPolicy.tasks,
                      {
                        taskId: `custom_${Date.now()}`,
                        category: "regular_user",
                        title: "New Custom Task",
                        description: "Describe completion rule",
                        targetCount: 1,
                        rewardAmount: 500,
                        rewardCurrency: "COINS",
                        dayNumber: 0,
                        enabled: true,
                      },
                    ],
                  },
                }))
              }
              className={btnSecondaryCls}
            >
              <Plus className="h-3.5 w-3.5" /> Add Task
            </button>
          </div>
          <div className="space-y-2 max-h-80 overflow-auto">
            {draft.taskPolicy.tasks.map((task, idx) => (
              <div key={task.taskId} className="grid grid-cols-1 gap-2 rounded-xl border border-white/8 bg-[#0C0A12] p-2.5 md:grid-cols-12 text-xs">
                <select
                  className={`${selectCls} md:col-span-2`}
                  value={task.category}
                  onChange={(e) =>
                    setDraft((p) => {
                      const next = [...p.taskPolicy.tasks];
                      next[idx] = { ...next[idx], category: e.target.value as typeof task.category };
                      return { ...p, taskPolicy: { ...p.taskPolicy, tasks: next } };
                    })
                  }
                >
                  <option value="invite_friends">Invite Friends</option>
                  <option value="lala_bond">Lala Bond</option>
                  <option value="regular_user">Regular / Game</option>
                  <option value="golden_host">Golden Host</option>
                  <option value="seven_day">7-Day Task</option>
                </select>
                <input
                  className={`${inputCls} md:col-span-4`}
                  value={task.title}
                  onChange={(e) =>
                    setDraft((p) => {
                      const next = [...p.taskPolicy.tasks];
                      next[idx] = { ...next[idx], title: e.target.value };
                      return { ...p, taskPolicy: { ...p.taskPolicy, tasks: next } };
                    })
                  }
                />
                <input
                  type="number"
                  className={`${inputCls} md:col-span-2`}
                  value={task.rewardAmount}
                  onChange={(e) =>
                    setDraft((p) => {
                      const next = [...p.taskPolicy.tasks];
                      next[idx] = { ...next[idx], rewardAmount: Number(e.target.value) || 0 };
                      return { ...p, taskPolicy: { ...p.taskPolicy, tasks: next } };
                    })
                  }
                />
                <select
                  className={`${selectCls} md:col-span-2`}
                  value={task.rewardCurrency}
                  onChange={(e) =>
                    setDraft((p) => {
                      const next = [...p.taskPolicy.tasks];
                      next[idx] = { ...next[idx], rewardCurrency: e.target.value as typeof task.rewardCurrency };
                      return { ...p, taskPolicy: { ...p.taskPolicy, tasks: next } };
                    })
                  }
                >
                  <option value="COINS">COINS</option>
                  <option value="GEMS">GEMS</option>
                  <option value="POINTS">POINTS</option>
                </select>
                <div className="flex items-center justify-end gap-2 md:col-span-2">
                  <input
                    type="checkbox"
                    checked={task.enabled}
                    onChange={(e) =>
                      setDraft((p) => {
                        const next = [...p.taskPolicy.tasks];
                        next[idx] = { ...next[idx], enabled: e.target.checked };
                        return { ...p, taskPolicy: { ...p.taskPolicy, tasks: next } };
                      })
                    }
                  />
                  <button
                    type="button"
                    onClick={() =>
                      setDraft((p) => ({
                        ...p,
                        taskPolicy: { ...p.taskPolicy, tasks: p.taskPolicy.tasks.filter((_, i) => i !== idx) },
                      }))
                    }
                    className="rounded-lg p-1.5 text-rose-400 hover:bg-rose-500/15"
                    aria-label="Remove task"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                  </button>
                </div>
              </div>
            ))}
          </div>
        </LuxuryCard>
      </div>
    );
  }

  if (section === "s12_referral_commission") {
    return (
      <LuxuryCard
        title="12. Referral Commission & Anti-Fraud Settings"
        subtitle="Up to 16% Agency Referral commission cap, registration bonus, self-referral & duplicate-reward blocks"
      >
        <div className="grid grid-cols-1 gap-4 md:grid-cols-3 text-xs">
          <label className="space-y-1">
            <span className="text-zinc-400">Max Agency Referral Commission (%)</span>
            <input
              type="number"
              step="0.5"
              className={inputCls}
              value={draft.referralPolicy.maxAgencyReferralCommissionPercent}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  referralPolicy: { ...p.referralPolicy, maxAgencyReferralCommissionPercent: Number(e.target.value) || 0 },
                }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Direct Registration Bonus (Coins)</span>
            <input
              type="number"
              className={inputCls}
              value={draft.referralPolicy.directUserRegistrationBonusCoins}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  referralPolicy: { ...p.referralPolicy, directUserRegistrationBonusCoins: Number(e.target.value) || 0 },
                }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Invite Dual Onboarding Max (Coins)</span>
            <input
              type="number"
              className={inputCls}
              value={draft.taskPolicy.inviteDualOnboardingMaxCoins}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  taskPolicy: { ...p.taskPolicy, inviteDualOnboardingMaxCoins: Number(e.target.value) || 0 },
                }))
              }
            />
          </label>
          <label className="flex items-center gap-2 rounded-xl border border-white/10 bg-[#0C0A12] px-3 py-2">
            <input
              type="checkbox"
              checked={draft.referralPolicy.enabled}
              onChange={(e) =>
                setDraft((p) => ({ ...p, referralPolicy: { ...p.referralPolicy, enabled: e.target.checked } }))
              }
            />
            <span>Referral Program Enabled</span>
          </label>
          <label className="flex items-center gap-2 rounded-xl border border-white/10 bg-[#0C0A12] px-3 py-2">
            <input
              type="checkbox"
              checked={draft.referralPolicy.blockSelfReferral}
              onChange={(e) =>
                setDraft((p) => ({ ...p, referralPolicy: { ...p.referralPolicy, blockSelfReferral: e.target.checked } }))
              }
            />
            <span>Block Self-Referral (UID Check)</span>
          </label>
          <label className="flex items-center gap-2 rounded-xl border border-white/10 bg-[#0C0A12] px-3 py-2">
            <input
              type="checkbox"
              checked={draft.referralPolicy.requireVerifiedAccountForPayout}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  referralPolicy: { ...p.referralPolicy, requireVerifiedAccountForPayout: e.target.checked },
                }))
              }
            />
            <span>Require Verified Account for Payout</span>
          </label>
        </div>
      </LuxuryCard>
    );
  }

  if (section === "s13_agency_tiers_bd") {
    return (
      <LuxuryCard
        title="13. Agency Tier & Global BD 8-Level Ladder Settings"
        subtitle="Global BD Junior -> Global Partnership tiers + 50% on 1st & 50% on 15th Gem payout schedule"
      >
        <div className="grid grid-cols-1 gap-3 md:grid-cols-4 text-xs mb-4">
          <label className="space-y-1">
            <span className="text-zinc-400">Installment 1 Day</span>
            <input
              type="number"
              className={inputCls}
              value={draft.bdPolicy.installment1DayOfMonth}
              onChange={(e) =>
                setDraft((p) => ({ ...p, bdPolicy: { ...p.bdPolicy, installment1DayOfMonth: Number(e.target.value) || 1 } }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Installment 1 Share (%)</span>
            <input
              type="number"
              className={inputCls}
              value={draft.bdPolicy.installment1Percent}
              onChange={(e) =>
                setDraft((p) => ({ ...p, bdPolicy: { ...p.bdPolicy, installment1Percent: Number(e.target.value) || 50 } }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Installment 2 Day</span>
            <input
              type="number"
              className={inputCls}
              value={draft.bdPolicy.installment2DayOfMonth}
              onChange={(e) =>
                setDraft((p) => ({ ...p, bdPolicy: { ...p.bdPolicy, installment2DayOfMonth: Number(e.target.value) || 15 } }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Installment 2 Share (%)</span>
            <input
              type="number"
              className={inputCls}
              value={draft.bdPolicy.installment2Percent}
              onChange={(e) =>
                setDraft((p) => ({ ...p, bdPolicy: { ...p.bdPolicy, installment2Percent: Number(e.target.value) || 50 } }))
              }
            />
          </label>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead>
              <tr className="border-b border-white/10 text-[10px] uppercase text-zinc-400">
                <th className="py-1.5 pr-2">BD Level</th>
                <th className="py-1.5 pr-2">Min Monthly Gems</th>
                <th className="py-1.5 pr-2">Achievement Bonus 💎</th>
                <th className="py-1.5 pr-2">Monthly Salary (USD)</th>
                <th className="py-1.5">Custom Contract</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/6">
              {draft.bdPolicy.tiers.map((t, idx) => (
                <tr key={t.tierId}>
                  <td className="py-1.5 pr-2 font-bold text-[#FFE6A3]">{t.title}</td>
                  <td className="py-1.5 pr-2">
                    <input
                      type="number"
                      className={`${inputCls} w-36`}
                      value={t.minMonthlyGems}
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.bdPolicy.tiers];
                          next[idx] = { ...next[idx], minMonthlyGems: Number(e.target.value) || 0 };
                          return { ...p, bdPolicy: { ...p.bdPolicy, tiers: next } };
                        })
                      }
                    />
                  </td>
                  <td className="py-1.5 pr-2">
                    <input
                      type="number"
                      className={`${inputCls} w-32`}
                      value={t.achievementBonusGems}
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.bdPolicy.tiers];
                          next[idx] = { ...next[idx], achievementBonusGems: Number(e.target.value) || 0 };
                          return { ...p, bdPolicy: { ...p.bdPolicy, tiers: next } };
                        })
                      }
                    />
                  </td>
                  <td className="py-1.5 pr-2">
                    <input
                      type="number"
                      className={`${inputCls} w-24`}
                      value={t.monthlySalaryUsd}
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.bdPolicy.tiers];
                          next[idx] = { ...next[idx], monthlySalaryUsd: Number(e.target.value) || 0 };
                          return { ...p, bdPolicy: { ...p.bdPolicy, tiers: next } };
                        })
                      }
                    />
                  </td>
                  <td className="py-1.5">
                    <input
                      type="checkbox"
                      checked={t.customContract}
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.bdPolicy.tiers];
                          next[idx] = { ...next[idx], customContract: e.target.checked };
                          return { ...p, bdPolicy: { ...p.bdPolicy, tiers: next } };
                        })
                      }
                    />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </LuxuryCard>
    );
  }

  if (section === "s14_leaderboard_rewards") {
    return (
      <LuxuryCard
        title="14. Leaderboard Reward Settings"
        subtitle="Hourly, Daily Weekday (Mon–Fri) vs Weekend Boost (Sat–Sun), Weekly Charm, Monthly Agency + Yesterday Manual Claim"
      >
        <div className="grid grid-cols-1 gap-4 md:grid-cols-3 text-xs">
          <label className="space-y-1">
            <span className="text-zinc-400">Min Live Minutes to Qualify</span>
            <input
              type="number"
              className={inputCls}
              value={draft.leaderboardPolicy.minLiveMinutesToQualify}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  leaderboardPolicy: { ...p.leaderboardPolicy, minLiveMinutesToQualify: Number(e.target.value) || 120 },
                }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Hourly Top 1 Boost Score</span>
            <input
              type="number"
              className={inputCls}
              value={draft.leaderboardPolicy.hourlyTop1BoostScore}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  leaderboardPolicy: { ...p.leaderboardPolicy, hourlyTop1BoostScore: Number(e.target.value) || 0 },
                }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Daily Weekday Pool (Mon–Fri USD)</span>
            <input
              type="number"
              className={inputCls}
              value={draft.leaderboardPolicy.dailyWeekdayPoolUsd}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  leaderboardPolicy: { ...p.leaderboardPolicy, dailyWeekdayPoolUsd: Number(e.target.value) || 0 },
                }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Daily Weekday Top 1 Gems</span>
            <input
              type="number"
              className={inputCls}
              value={draft.leaderboardPolicy.dailyWeekdayTop1Gems}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  leaderboardPolicy: { ...p.leaderboardPolicy, dailyWeekdayTop1Gems: Number(e.target.value) || 0 },
                }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Daily Weekend Pool (Sat–Sun USD)</span>
            <input
              type="number"
              className={inputCls}
              value={draft.leaderboardPolicy.dailyWeekendPoolUsd}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  leaderboardPolicy: { ...p.leaderboardPolicy, dailyWeekendPoolUsd: Number(e.target.value) || 0 },
                }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Daily Weekend Top 1 Gems</span>
            <input
              type="number"
              className={inputCls}
              value={draft.leaderboardPolicy.dailyWeekendTop1Gems}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  leaderboardPolicy: { ...p.leaderboardPolicy, dailyWeekendTop1Gems: Number(e.target.value) || 0 },
                }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Weekly Charm Top 1 Gems</span>
            <input
              type="number"
              className={inputCls}
              value={draft.leaderboardPolicy.weeklyCharmTop1Gems}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  leaderboardPolicy: { ...p.leaderboardPolicy, weeklyCharmTop1Gems: Number(e.target.value) || 0 },
                }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Monthly Top Agency Bonus Gems</span>
            <input
              type="number"
              className={inputCls}
              value={draft.leaderboardPolicy.monthlyTopAgencyBonusGems}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  leaderboardPolicy: { ...p.leaderboardPolicy, monthlyTopAgencyBonusGems: Number(e.target.value) || 0 },
                }))
              }
            />
          </label>
          <label className="flex items-center gap-2 rounded-xl border border-white/10 bg-[#0C0A12] px-3 py-2">
            <input
              type="checkbox"
              checked={draft.leaderboardPolicy.manualYesterdayClaimEnabled}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  leaderboardPolicy: { ...p.leaderboardPolicy, manualYesterdayClaimEnabled: e.target.checked },
                }))
              }
            />
            <span>Allow Yesterday Manual Diamond Claim</span>
          </label>
        </div>
      </LuxuryCard>
    );
  }

  if (section === "s15_payment_methods") {
    return (
      <LuxuryCard
        title="15. Multi-Region Payment Methods"
        subtitle="Enable/disable payment rails across Pakistan, India, Philippines, Vietnam, Brazil & Global crypto/bank"
        action={
          <button
            type="button"
            onClick={() =>
              setDraft((p) => ({
                ...p,
                withdrawalPolicy: {
                  ...p.withdrawalPolicy,
                  paymentMethods: [
                    ...p.withdrawalPolicy.paymentMethods,
                    {
                      methodId: `method_${Date.now()}`,
                      displayName: "New Payout Rail",
                      region: "Global",
                      currencyCode: "USD",
                      feePercent: 1.5,
                      taxPercent: 0,
                      slaLabel: "Within 24 Hours",
                      minUsdOverride: 0,
                      maxUsdOverride: 0,
                      enabled: true,
                    },
                  ],
                },
              }))
            }
            className={btnSecondaryCls}
          >
            <Plus className="h-3.5 w-3.5" /> Add Method
          </button>
        }
      >
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead>
              <tr className="border-b border-white/10 text-[10px] uppercase text-zinc-400">
                <th className="py-1.5 pr-2">Method</th>
                <th className="py-1.5 pr-2">Region</th>
                <th className="py-1.5 pr-2">Currency</th>
                <th className="py-1.5 pr-2">Fee %</th>
                <th className="py-1.5 pr-2">Tax %</th>
                <th className="py-1.5 pr-2">SLA</th>
                <th className="py-1.5">Active</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/6">
              {draft.withdrawalPolicy.paymentMethods.map((m, idx) => (
                <tr key={m.methodId}>
                  <td className="py-1.5 pr-2">
                    <input
                      className={`${inputCls} w-36`}
                      value={m.displayName}
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.withdrawalPolicy.paymentMethods];
                          next[idx] = { ...next[idx], displayName: e.target.value };
                          return { ...p, withdrawalPolicy: { ...p.withdrawalPolicy, paymentMethods: next } };
                        })
                      }
                    />
                  </td>
                  <td className="py-1.5 pr-2">
                    <input
                      className={`${inputCls} w-28`}
                      value={m.region}
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.withdrawalPolicy.paymentMethods];
                          next[idx] = { ...next[idx], region: e.target.value };
                          return { ...p, withdrawalPolicy: { ...p.withdrawalPolicy, paymentMethods: next } };
                        })
                      }
                    />
                  </td>
                  <td className="py-1.5 pr-2">
                    <input
                      className={`${inputCls} w-20`}
                      value={m.currencyCode}
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.withdrawalPolicy.paymentMethods];
                          next[idx] = { ...next[idx], currencyCode: e.target.value.toUpperCase() };
                          return { ...p, withdrawalPolicy: { ...p.withdrawalPolicy, paymentMethods: next } };
                        })
                      }
                    />
                  </td>
                  <td className="py-1.5 pr-2">
                    <input
                      type="number"
                      step="0.1"
                      className={`${inputCls} w-20`}
                      value={m.feePercent}
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.withdrawalPolicy.paymentMethods];
                          next[idx] = { ...next[idx], feePercent: Number(e.target.value) || 0 };
                          return { ...p, withdrawalPolicy: { ...p.withdrawalPolicy, paymentMethods: next } };
                        })
                      }
                    />
                  </td>
                  <td className="py-1.5 pr-2">
                    <input
                      type="number"
                      step="0.1"
                      className={`${inputCls} w-20`}
                      value={m.taxPercent}
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.withdrawalPolicy.paymentMethods];
                          next[idx] = { ...next[idx], taxPercent: Number(e.target.value) || 0 };
                          return { ...p, withdrawalPolicy: { ...p.withdrawalPolicy, paymentMethods: next } };
                        })
                      }
                    />
                  </td>
                  <td className="py-1.5 pr-2">
                    <input
                      className={`${inputCls} w-28`}
                      value={m.slaLabel}
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.withdrawalPolicy.paymentMethods];
                          next[idx] = { ...next[idx], slaLabel: e.target.value };
                          return { ...p, withdrawalPolicy: { ...p.withdrawalPolicy, paymentMethods: next } };
                        })
                      }
                    />
                  </td>
                  <td className="py-1.5">
                    <input
                      type="checkbox"
                      checked={m.enabled}
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.withdrawalPolicy.paymentMethods];
                          next[idx] = { ...next[idx], enabled: e.target.checked };
                          return { ...p, withdrawalPolicy: { ...p.withdrawalPolicy, paymentMethods: next } };
                        })
                      }
                    />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </LuxuryCard>
    );
  }

  if (section === "s16_platform_revenue") {
    return (
      <LuxuryCard
        title="16. Platform Revenue & Role-Based Coin Top-Up Rates"
        subtitle="Configure Regular User (8,200), Regular Agent (9,100), Coin Seller (9,700–9,900) rates & $1,000 Coin Seller threshold"
      >
        <div className="grid grid-cols-1 gap-4 md:grid-cols-3 text-xs">
          <label className="space-y-1">
            <span className="text-zinc-400">Regular User Coins / $1 USD</span>
            <input
              type="number"
              className={inputCls}
              value={draft.revenueTopUpPolicy.regularUserCoinsPerUsd}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  revenueTopUpPolicy: { ...p.revenueTopUpPolicy, regularUserCoinsPerUsd: Number(e.target.value) || 0 },
                }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Regular Agent Coins / $1 USD</span>
            <input
              type="number"
              className={inputCls}
              value={draft.revenueTopUpPolicy.regularAgentCoinsPerUsd}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  revenueTopUpPolicy: { ...p.revenueTopUpPolicy, regularAgentCoinsPerUsd: Number(e.target.value) || 0 },
                }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Coin Seller Min Coins / $1 USD</span>
            <input
              type="number"
              className={inputCls}
              value={draft.revenueTopUpPolicy.coinSellerMinCoinsPerUsd}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  revenueTopUpPolicy: { ...p.revenueTopUpPolicy, coinSellerMinCoinsPerUsd: Number(e.target.value) || 0 },
                }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Coin Seller Max Coins / $1 USD</span>
            <input
              type="number"
              className={inputCls}
              value={draft.revenueTopUpPolicy.coinSellerMaxCoinsPerUsd}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  revenueTopUpPolicy: { ...p.revenueTopUpPolicy, coinSellerMaxCoinsPerUsd: Number(e.target.value) || 0 },
                }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Coin Seller Single Top-Up Threshold ($)</span>
            <input
              type="number"
              className={inputCls}
              value={draft.revenueTopUpPolicy.coinSellerSingleTopUpThresholdUsd}
              onChange={(e) =>
                setDraft((p) => ({
                  ...p,
                  revenueTopUpPolicy: {
                    ...p.revenueTopUpPolicy,
                    coinSellerSingleTopUpThresholdUsd: Number(e.target.value) || 1000,
                  },
                }))
              }
            />
          </label>
          <label className="space-y-1">
            <span className="text-zinc-400">Room Game / Invite Bonus Points (+30 / +20)</span>
            <div className="flex gap-2">
              <input
                type="number"
                className={inputCls}
                value={draft.revenueTopUpPolicy.roomGamePlayerBonusPoints}
                onChange={(e) =>
                  setDraft((p) => ({
                    ...p,
                    revenueTopUpPolicy: { ...p.revenueTopUpPolicy, roomGamePlayerBonusPoints: Number(e.target.value) || 0 },
                  }))
                }
              />
              <input
                type="number"
                className={inputCls}
                value={draft.revenueTopUpPolicy.inviteGamePlayerBonusPoints}
                onChange={(e) =>
                  setDraft((p) => ({
                    ...p,
                    revenueTopUpPolicy: { ...p.revenueTopUpPolicy, inviteGamePlayerBonusPoints: Number(e.target.value) || 0 },
                  }))
                }
              />
            </div>
          </label>
        </div>
      </LuxuryCard>
    );
  }

  if (section === "s17_financial_reports") {
    const totalExchangedGems = exchanges.reduce((s, r) => s + r.gemsSpent, 0);
    const totalCreditedCoins = exchanges.reduce((s, r) => s + r.coinsCredited, 0);
    const pendingGolden = goldenApps.filter((a) => a.status === "pending");

    return (
      <div className="space-y-4">
        <LuxuryCard
          title="17. Financial Reports & Tiered Exchange Ledger"
          subtitle={`Total Exchanged: ${formatNumber(totalExchangedGems)} Gems -> ${formatNumber(totalCreditedCoins)} Coins across ${exchanges.length} records`}
          action={
            <button
              type="button"
              onClick={() =>
                exportRowsToCsv(
                  "lala_exchange_transactions.csv",
                  exchanges as unknown as Array<Record<string, unknown>>
                )
              }
              className={btnSecondaryCls}
            >
              <Download className="h-3.5 w-3.5" /> Export Exchanges CSV
            </button>
          }
        >
          <div className="max-h-60 overflow-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[10px] uppercase text-zinc-400">
                  <th className="py-1.5 pr-2">User</th>
                  <th className="py-1.5 pr-2">Target Wallet</th>
                  <th className="py-1.5 pr-2 text-right">Gems Spent</th>
                  <th className="py-1.5 pr-2 text-right">Multiplier</th>
                  <th className="py-1.5 pr-2 text-right">Coins Credited</th>
                  <th className="py-1.5 text-right">Policy v</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {exchanges.map((ex) => (
                  <tr key={ex.id}>
                    <td className="py-1.5 pr-2 font-semibold text-zinc-100">{ex.userName}</td>
                    <td className="py-1.5 pr-2 text-zinc-300">{ex.targetWalletType}</td>
                    <td className="py-1.5 pr-2 text-right font-mono-num text-sky-300">{formatNumber(ex.gemsSpent)}</td>
                    <td className="py-1.5 pr-2 text-right font-mono-num text-[#FFE6A3]">×{ex.appliedMultiplier}</td>
                    <td className="py-1.5 pr-2 text-right font-mono-num font-bold text-[#F5C451]">{formatNumber(ex.coinsCredited)}</td>
                    <td className="py-1.5 text-right text-zinc-400">v{ex.policyVersion}</td>
                  </tr>
                ))}
                {exchanges.length === 0 && (
                  <tr>
                    <td colSpan={6} className="py-6 text-center text-zinc-500">No Gem-to-Coin exchanges recorded yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>

        <LuxuryCard
          title={`Golden Host Applications Queue (${pendingGolden.length} pending)`}
          subtitle="Approve or reject host applications for weekly Golden Host salary & agency bonus program"
        >
          <div className="mb-3">
            <input
              value={reviewNote}
              onChange={(e) => setReviewNote(e.target.value)}
              placeholder="Optional approval / rejection note..."
              className={`${inputCls} max-w-md`}
            />
          </div>
          <div className="max-h-64 overflow-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[10px] uppercase text-zinc-400">
                  <th className="py-1.5 pr-2">Host</th>
                  <th className="py-1.5 pr-2">Agency</th>
                  <th className="py-1.5 pr-2">Target Tier</th>
                  <th className="py-1.5 pr-2">Status</th>
                  <th className="py-1.5 text-right">CEO Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {goldenApps.map((app) => (
                  <tr key={app.id}>
                    <td className="py-2 pr-2">
                      <div className="font-semibold text-zinc-100">{app.hostName}</div>
                      <div className="text-[10px] text-zinc-400">{app.hostLalaId || app.hostUid}</div>
                    </td>
                    <td className="py-2 pr-2 text-zinc-300">{app.agencyName || "Independent"}</td>
                    <td className="py-2 pr-2 text-[#FFE6A3]">{app.weeklyTargetTier} ({app.avgDailyLiveMinutes}m/day)</td>
                    <td className="py-2 pr-2"><StatusPill status={app.status} /></td>
                    <td className="py-2 text-right">
                      {app.status === "pending" ? (
                        <div className="inline-flex gap-1.5">
                          <button type="button" disabled={busy} onClick={() => onReviewGoldenApp(app.id, "approved", reviewNote)} className={btnSuccessCls}>
                            <CheckCircle2 className="h-3.5 w-3.5" /> Approve
                          </button>
                          <button type="button" disabled={busy} onClick={() => onReviewGoldenApp(app.id, "rejected", reviewNote)} className={btnDangerCls}>
                            <XCircle className="h-3.5 w-3.5" /> Reject
                          </button>
                        </div>
                      ) : (
                        <span className="text-zinc-500">{app.reviewNote || formatTime(app.createdAtMillis)}</span>
                      )}
                    </td>
                  </tr>
                ))}
                {goldenApps.length === 0 && (
                  <tr>
                    <td colSpan={5} className="py-6 text-center text-zinc-500">No Golden Host applications yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      </div>
    );
  }

  // s18_audit_versions
  return (
    <LuxuryCard
      title={`18. Policy Version History & Immutable Audit Trail (${auditLogs.length})`}
      subtitle="Every draft save and CEO activation is logged in policy_audit_logs with version number & effective date"
      action={
        <button
          type="button"
          onClick={() =>
            exportRowsToCsv("lala_policy_audit_logs.csv", auditLogs as unknown as Array<Record<string, unknown>>)
          }
          className={btnSecondaryCls}
        >
          <Download className="h-3.5 w-3.5" /> Export Audit CSV
        </button>
      }
    >
      <div className="max-h-[480px] overflow-auto">
        <table className="w-full text-left text-xs">
          <thead>
            <tr className="border-b border-white/10 text-[10px] uppercase text-zinc-400">
              <th className="py-2 pr-2">Time</th>
              <th className="py-2 pr-2">Version</th>
              <th className="py-2 pr-2">Action</th>
              <th className="py-2 pr-2">Section</th>
              <th className="py-2 pr-2">Effective Date</th>
              <th className="py-2 pr-2">Actor</th>
              <th className="py-2">Summary</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-white/6">
            {auditLogs.map((log) => (
              <tr key={log.id}>
                <td className="py-2 pr-2 text-zinc-400">{formatTime(log.createdAtMillis)}</td>
                <td className="py-2 pr-2 font-mono-num font-bold text-[#F5C451]">
                  v{log.previousVersion} → v{log.policyVersion}
                </td>
                <td className="py-2 pr-2"><StatusPill status={log.action} /></td>
                <td className="py-2 pr-2 text-zinc-300">{log.section}</td>
                <td className="py-2 pr-2 font-mono-num text-emerald-300">{log.effectiveDateIso}</td>
                <td className="py-2 pr-2 text-zinc-300">{log.actorName}</td>
                <td className="py-2 text-zinc-200">{log.summary}</td>
              </tr>
            ))}
            {auditLogs.length === 0 && (
              <tr>
                <td colSpan={7} className="py-8 text-center text-zinc-500">
                  No policy versions published yet. Click "Approve & Activate Policy" above to publish v1 to Firestore.
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </LuxuryCard>
  );
}

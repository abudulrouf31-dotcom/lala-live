import { useEffect, useState } from "react";
import {
  Crown,
  Save,
  CheckCircle2,
  RotateCcw,
  AlertCircle,
  Plus,
  Trash2,
} from "lucide-react";
import {
  approveAndActivatePolicy,
  recordHostViolation,
  reviewGoldenHostApplication,
  savePolicyDraft,
  subscribeActivePolicy,
  subscribeExchangeTransactions,
  subscribeGoldenHostApplications,
  subscribeHostViolations,
  subscribePolicyAuditLogs,
} from "../lib/policyService";
import {
  createDefaultPlatformPolicy,
  validatePolicyBeforePublish,
  type ExchangeTransactionRecord,
  type GoldenHostApplicationRecord,
  type HostViolationRecord,
  type PlatformPolicyConfig,
  type PolicyAuditLogRecord,
} from "../types/policy";
import {
  CeoPolicySectionsPartB,
  type PolicySectionId,
} from "./CeoPolicySectionsPartB";
import {
  FeedbackBanner,
  LuxuryCard,
  StatTile,
  btnSecondaryCls,
  formatNumber,
  inputCls,
  selectCls,
} from "../components/UiPrimitives";

const POLICY_SECTIONS: Array<{ id: PolicySectionId; num: number; label: string }> = [
  { id: "s1_agent_commission", num: 1, label: "Agent Commission (A1–A5)" },
  { id: "s2_agency_commission", num: 2, label: "Agency Commission" },
  { id: "s3_host_commission", num: 3, label: "Host Commission" },
  { id: "s4_gift_distribution", num: 4, label: "Gift Distribution (100%)" },
  { id: "s5_coin_gem_exchange", num: 5, label: "Coin & Gem Exchange" },
  { id: "s6_withdrawal_points", num: 6, label: "Withdrawal Points" },
  { id: "s7_conversion_rates", num: 7, label: "Conversion Rates" },
  { id: "s8_withdrawal_fees", num: 8, label: "Withdrawal Fees & Tax" },
  { id: "s9_min_max_withdrawal", num: 9, label: "Min & Max Limits" },
  { id: "s10_host_agency_eligibility", num: 10, label: "Host & Agency Eligibility" },
  { id: "s11_tasks_rewards", num: 11, label: "Tasks & Rewards (5)" },
  { id: "s12_referral_commission", num: 12, label: "Referral Commission" },
  { id: "s13_agency_tiers_bd", num: 13, label: "Agency Tiers & Global BD" },
  { id: "s14_leaderboard_rewards", num: 14, label: "Leaderboard Rewards" },
  { id: "s15_payment_methods", num: 15, label: "Payment Methods" },
  { id: "s16_platform_revenue", num: 16, label: "Platform Revenue & Top-Up" },
  { id: "s17_financial_reports", num: 17, label: "Financial Reports & Golden Host" },
  { id: "s18_audit_versions", num: 18, label: "Version History & Audit" },
];

export function CeoPolicyCenterPage() {
  const [activePolicy, setActivePolicy] = useState<PlatformPolicyConfig>(() => createDefaultPlatformPolicy());
  const [draft, setDraft] = useState<PlatformPolicyConfig>(() => createDefaultPlatformPolicy());
  const [existsInDb, setExistsInDb] = useState(false);
  const [hydrated, setHydrated] = useState(false);
  const [section, setSection] = useState<PolicySectionId>("s1_agent_commission");
  const [changeSummary, setChangeSummary] = useState("");
  const [auditLogs, setAuditLogs] = useState<PolicyAuditLogRecord[]>([]);
  const [goldenApps, setGoldenApps] = useState<GoldenHostApplicationRecord[]>([]);
  const [exchanges, setExchanges] = useState<ExchangeTransactionRecord[]>([]);
  const [violations, setViolations] = useState<HostViolationRecord[]>([]);
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ tone: "success" | "error"; msg: string } | null>(null);

  useEffect(() => {
    const u1 = subscribeActivePolicy((p, exists) => {
      setActivePolicy(p);
      setExistsInDb(exists);
      setHydrated((already) => {
        if (!already) setDraft(p);
        return true;
      });
    });
    const u2 = subscribePolicyAuditLogs(setAuditLogs);
    const u3 = subscribeGoldenHostApplications(setGoldenApps);
    const u4 = subscribeExchangeTransactions(setExchanges);
    const u5 = subscribeHostViolations(setViolations);
    return () => {
      u1();
      u2();
      u3();
      u4();
      u5();
    };
  }, []);

  const validationErrors = validatePolicyBeforePublish(draft);
  const giftSum = Number(
    (
      draft.giftDistribution.hostPercent +
      draft.giftDistribution.agencyPercent +
      draft.giftDistribution.agentPercent +
      draft.giftDistribution.platformPercent
    ).toFixed(2)
  );
  const currentSectionMeta = POLICY_SECTIONS.find((s) => s.id === section) || POLICY_SECTIONS[0];

  const handleSaveDraft = async () => {
    setBusy(true);
    setFeedback(null);
    try {
      await savePolicyDraft(draft, currentSectionMeta.label);
      setFeedback({ tone: "success", msg: `Draft saved to Firestore for ${currentSectionMeta.label}.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Failed to save draft." });
    } finally {
      setBusy(false);
    }
  };

  const handleActivate = async () => {
    setBusy(true);
    setFeedback(null);
    try {
      const res = await approveAndActivatePolicy(
        draft,
        currentSectionMeta.label,
        changeSummary || `CEO updated ${currentSectionMeta.label}`
      );
      setChangeSummary("");
      setFeedback({
        tone: "success",
        msg: `Policy v${res.newVersion} approved & activated live in Firestore! Android apps update in real time without an APK release.`,
      });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Failed to activate policy." });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-5">
      {feedback && <FeedbackBanner message={feedback.msg} tone={feedback.tone} onDismiss={() => setFeedback(null)} />}

      {/* Executive Summary Bar */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatTile
          label="Active Policy Version"
          value={`v${activePolicy.version}`}
          hint={existsInDb ? `Live • Effective ${activePolicy.effectiveDateIso}` : "Not yet published to DB"}
          icon={<Crown className="h-5 w-5" />}
          tone="gold"
        />
        <StatTile
          label="Custom Agent Tiers"
          value="A1 – A5 (5)"
          hint={`${draft.agentLevels[0]?.commissionPercent}% → ${draft.agentLevels[4]?.commissionPercent}%`}
          tone="emerald"
        />
        <StatTile
          label="Gift Distribution Sum"
          value={`${giftSum}%`}
          hint={draft.giftDistribution.customDistributionActive ? "Custom Split ACTIVE" : "Legacy 70/30 Preserved"}
          tone={Math.abs(giftSum - 100) < 0.01 ? "sky" : "rose"}
        />
        <StatTile
          label="Withdrawal Rate"
          value={`${formatNumber(draft.withdrawalPolicy.gemsPerUsd)} 💎/$1`}
          hint={`Min $${draft.withdrawalPolicy.minWithdrawalUsd} • Max $${draft.withdrawalPolicy.maxWithdrawalUsd}`}
          tone="amber"
        />
      </div>

      {/* Versioning & Publish Controls */}
      <LuxuryCard
        title="CEO Policy Publishing Workflow (Draft → Approve → Live Activation)"
        subtitle="Every LALA LIVE financial rule updates Android clients instantaneously via platform_policy_configs/active"
      >
        <div className="grid grid-cols-1 gap-3 lg:grid-cols-12 items-end text-xs">
          <div className="lg:col-span-2">
            <label className="mb-1 block text-[10px] uppercase text-zinc-400">Effective Date</label>
            <input
              type="date"
              className={inputCls}
              value={draft.effectiveDateIso}
              onChange={(e) => setDraft((p) => ({ ...p, effectiveDateIso: e.target.value }))}
            />
          </div>
          <div className="lg:col-span-5">
            <label className="mb-1 block text-[10px] uppercase text-zinc-400">Audit Change Summary</label>
            <input
              className={inputCls}
              value={changeSummary}
              onChange={(e) => setChangeSummary(e.target.value)}
              placeholder={`Describe policy update for ${currentSectionMeta.label}...`}
            />
          </div>
          <div className="flex flex-wrap gap-2 lg:col-span-5 lg:justify-end">
            <button
              type="button"
              disabled={busy || !hydrated}
              onClick={() => setDraft(activePolicy)}
              className={btnSecondaryCls}
            >
              <RotateCcw className="h-3.5 w-3.5" /> Reset to Live
            </button>
            <button
              type="button"
              disabled={busy || validationErrors.length > 0}
              onClick={handleSaveDraft}
              className={btnSecondaryCls}
            >
              <Save className="h-3.5 w-3.5" /> Save Draft
            </button>
            <button
              type="button"
              disabled={busy || validationErrors.length > 0}
              onClick={handleActivate}
              className="gold-btn inline-flex items-center gap-1.5 rounded-xl px-4 py-2 text-xs font-bold disabled:opacity-50"
            >
              <CheckCircle2 className="h-3.5 w-3.5" /> Approve & Activate Live
            </button>
          </div>
        </div>
        {validationErrors.length > 0 && (
          <div className="mt-3 rounded-xl border border-rose-500/40 bg-rose-500/10 p-3 text-xs text-rose-200 space-y-1">
            {validationErrors.map((err) => (
              <div key={err} className="flex items-center gap-1.5">
                <AlertCircle className="h-3.5 w-3.5 shrink-0" /> {err}
              </div>
            ))}
          </div>
        )}
      </LuxuryCard>

      {/* 18-Section Navigation + Editor */}
      <div className="grid grid-cols-1 gap-5 xl:grid-cols-12">
        <div className="xl:col-span-3">
          <div className="rounded-2xl border border-[#F5C451]/18 bg-[#120F18] p-2.5 space-y-1">
            <div className="px-2.5 py-1.5 text-[10px] font-bold uppercase tracking-widest text-[#F5C451]">
              18 CEO Policy Sections
            </div>
            {POLICY_SECTIONS.map((item) => {
              const active = item.id === section;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setSection(item.id)}
                  className={`flex w-full items-center gap-2 rounded-xl px-2.5 py-2 text-left text-xs font-semibold transition ${
                    active
                      ? "border border-[#F5C451]/45 bg-[#F5C451]/15 text-[#FFE6A3]"
                      : "border border-transparent text-zinc-400 hover:bg-white/5 hover:text-zinc-100"
                  }`}
                >
                  <span className="font-mono-num flex h-5 w-5 shrink-0 items-center justify-center rounded-md bg-black/40 text-[10px] text-[#F5C451]">
                    {item.num}
                  </span>
                  <span className="truncate">{item.label}</span>
                </button>
              );
            })}
          </div>
        </div>

        <div className="xl:col-span-9 space-y-4">
          {section === "s1_agent_commission" && (
            <LuxuryCard
              title="1. Custom 5-Level Agent Commission Settings (A1 – A5)"
              subtitle="Zero hardcoded rates. Parent Override = (ParentRate − ChildRate) × ChildEligibleGems. Settled ledgers preserve snapshot."
            >
              <div className="space-y-3">
                {draft.agentLevels.map((lvl, idx) => (
                  <div key={lvl.levelCode} className="rounded-xl border border-[#F5C451]/18 bg-[#0C0A12] p-3.5 text-xs space-y-3">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex items-center gap-2">
                        <span className="rounded-lg bg-[#F5C451]/20 px-2.5 py-1 font-mono-num font-extrabold text-[#F5C451]">
                          {lvl.levelCode}
                        </span>
                        <input
                          className={`${inputCls} w-52`}
                          value={lvl.displayName}
                          onChange={(e) =>
                            setDraft((p) => {
                              const next = [...p.agentLevels];
                              next[idx] = { ...next[idx], displayName: e.target.value };
                              return { ...p, agentLevels: next };
                            })
                          }
                        />
                      </div>
                      <div className="flex items-center gap-3">
                        <label className="flex items-center gap-1.5 text-zinc-300">
                          <input
                            type="checkbox"
                            checked={lvl.parentOverrideEnabled}
                            onChange={(e) =>
                              setDraft((p) => {
                                const next = [...p.agentLevels];
                                next[idx] = { ...next[idx], parentOverrideEnabled: e.target.checked };
                                return { ...p, agentLevels: next };
                              })
                            }
                          />
                          Parent Override
                        </label>
                        <label className="flex items-center gap-1.5 text-zinc-300">
                          <input
                            type="checkbox"
                            checked={lvl.childCommissionEnabled}
                            onChange={(e) =>
                              setDraft((p) => {
                                const next = [...p.agentLevels];
                                next[idx] = { ...next[idx], childCommissionEnabled: e.target.checked };
                                return { ...p, agentLevels: next };
                              })
                            }
                          />
                          Child Commission
                        </label>
                        <label className="flex items-center gap-1.5 text-emerald-300">
                          <input
                            type="checkbox"
                            checked={lvl.active}
                            onChange={(e) =>
                              setDraft((p) => {
                                const next = [...p.agentLevels];
                                next[idx] = { ...next[idx], active: e.target.checked };
                                return { ...p, agentLevels: next };
                              })
                            }
                          />
                          Active
                        </label>
                      </div>
                    </div>

                    <div className="grid grid-cols-2 gap-2.5 md:grid-cols-5">
                      <label className="space-y-1">
                        <span className="text-[10px] text-zinc-400">Commission (%)</span>
                        <input
                          type="number"
                          step="0.5"
                          className={inputCls}
                          value={lvl.commissionPercent}
                          onChange={(e) =>
                            setDraft((p) => {
                              const next = [...p.agentLevels];
                              next[idx] = { ...next[idx], commissionPercent: Number(e.target.value) || 0 };
                              return { ...p, agentLevels: next };
                            })
                          }
                        />
                      </label>
                      <label className="space-y-1">
                        <span className="text-[10px] text-zinc-400">Monthly Target (Gems)</span>
                        <input
                          type="number"
                          className={inputCls}
                          value={lvl.monthlyIncomeTargetGems}
                          onChange={(e) =>
                            setDraft((p) => {
                              const next = [...p.agentLevels];
                              next[idx] = { ...next[idx], monthlyIncomeTargetGems: Number(e.target.value) || 0 };
                              return { ...p, agentLevels: next };
                            })
                          }
                        />
                      </label>
                      <label className="space-y-1">
                        <span className="text-[10px] text-zinc-400">Min Active Hosts</span>
                        <input
                          type="number"
                          className={inputCls}
                          value={lvl.minActiveHosts}
                          onChange={(e) =>
                            setDraft((p) => {
                              const next = [...p.agentLevels];
                              next[idx] = { ...next[idx], minActiveHosts: Number(e.target.value) || 0 };
                              return { ...p, agentLevels: next };
                            })
                          }
                        />
                      </label>
                      <label className="space-y-1">
                        <span className="text-[10px] text-zinc-400">Golden Bonus Share (%)</span>
                        <input
                          type="number"
                          className={inputCls}
                          value={lvl.goldenBonusSharePercent}
                          onChange={(e) =>
                            setDraft((p) => {
                              const next = [...p.agentLevels];
                              next[idx] = { ...next[idx], goldenBonusSharePercent: Number(e.target.value) || 0 };
                              return { ...p, agentLevels: next };
                            })
                          }
                        />
                      </label>
                      <label className="space-y-1">
                        <span className="text-[10px] text-zinc-400">Payment Frequency</span>
                        <select
                          className={selectCls}
                          value={lvl.paymentFrequency}
                          onChange={(e) =>
                            setDraft((p) => {
                              const next = [...p.agentLevels];
                              next[idx] = { ...next[idx], paymentFrequency: e.target.value };
                              return { ...p, agentLevels: next };
                            })
                          }
                        >
                          <option value="hourly">Hourly</option>
                          <option value="weekly">Weekly</option>
                          <option value="monthly">Monthly</option>
                          <option value="hourly_and_monthly">Hourly + Monthly</option>
                        </select>
                      </label>
                    </div>

                    <div className="grid grid-cols-1 gap-2 md:grid-cols-3">
                      <input
                        className={inputCls}
                        value={lvl.qualificationConditions}
                        placeholder="Qualification conditions"
                        onChange={(e) =>
                          setDraft((p) => {
                            const next = [...p.agentLevels];
                            next[idx] = { ...next[idx], qualificationConditions: e.target.value };
                            return { ...p, agentLevels: next };
                          })
                        }
                      />
                      <input
                        className={inputCls}
                        value={lvl.upgradeConditions}
                        placeholder="Upgrade conditions"
                        onChange={(e) =>
                          setDraft((p) => {
                            const next = [...p.agentLevels];
                            next[idx] = { ...next[idx], upgradeConditions: e.target.value };
                            return { ...p, agentLevels: next };
                          })
                        }
                      />
                      <input
                        className={inputCls}
                        value={lvl.downgradeConditions}
                        placeholder="Downgrade conditions"
                        onChange={(e) =>
                          setDraft((p) => {
                            const next = [...p.agentLevels];
                            next[idx] = { ...next[idx], downgradeConditions: e.target.value };
                            return { ...p, agentLevels: next };
                          })
                        }
                      />
                    </div>
                  </div>
                ))}
              </div>
            </LuxuryCard>
          )}

          {section === "s2_agency_commission" && (
            <LuxuryCard
              title="2. Agency Commission & Hierarchy Settings"
              subtitle="CEO → Main Agency → Sub-Agency → Agent → Host override caps & retention parameters"
            >
              <div className="grid grid-cols-1 gap-4 md:grid-cols-3 text-xs">
                <label className="space-y-1">
                  <span className="text-zinc-400">Default Agency Tier Label</span>
                  <input
                    className={inputCls}
                    value={draft.agencyPolicy.label}
                    onChange={(e) =>
                      setDraft((p) => ({ ...p, agencyPolicy: { ...p.agencyPolicy, label: e.target.value } }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Agency Override Cap (%)</span>
                  <input
                    type="number"
                    step="0.5"
                    className={inputCls}
                    value={draft.agencyPolicy.overrideCapPercent}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        agencyPolicy: { ...p.agencyPolicy, overrideCapPercent: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Min Monthly Gems for Agency Tier</span>
                  <input
                    type="number"
                    className={inputCls}
                    value={draft.agencyPolicy.minMonthlyGems}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        agencyPolicy: { ...p.agencyPolicy, minMonthlyGems: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
              </div>
            </LuxuryCard>
          )}

          {section === "s3_host_commission" && (
            <LuxuryCard
              title="3. Host Commission & Private Call Settings"
              subtitle="Regular/Party/Chat gift host share (70%), Lucky Gift bonus & multipliers, 1v1 call rate (1,400 gems/min)"
            >
              <div className="grid grid-cols-1 gap-4 md:grid-cols-3 text-xs">
                <label className="space-y-1">
                  <span className="text-zinc-400">Regular Live Gift Host Share (%)</span>
                  <input
                    type="number"
                    className={inputCls}
                    value={draft.hostPolicy.regularGiftHostPercent}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        hostPolicy: { ...p.hostPolicy, regularGiftHostPercent: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Party Room Gift Host Share (%)</span>
                  <input
                    type="number"
                    className={inputCls}
                    value={draft.hostPolicy.partyGiftHostPercent}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        hostPolicy: { ...p.hostPolicy, partyGiftHostPercent: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Chat Gift Host Share (%)</span>
                  <input
                    type="number"
                    className={inputCls}
                    value={draft.hostPolicy.chatGiftHostPercent}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        hostPolicy: { ...p.hostPolicy, chatGiftHostPercent: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Guardian Host Share (%)</span>
                  <input
                    type="number"
                    className={inputCls}
                    value={draft.hostPolicy.guardianHostSharePercent}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        hostPolicy: { ...p.hostPolicy, guardianHostSharePercent: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Lucky Gift Host Bonus (%)</span>
                  <input
                    type="number"
                    step="0.5"
                    className={inputCls}
                    value={draft.hostPolicy.luckyGiftHostBonusPercent}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        hostPolicy: { ...p.hostPolicy, luckyGiftHostBonusPercent: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">1v1 Private Call Rate (Gems / Min)</span>
                  <input
                    type="number"
                    className={inputCls}
                    value={draft.hostPolicy.privateCallGemsPerMinute}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        hostPolicy: { ...p.hostPolicy, privateCallGemsPerMinute: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
              </div>
            </LuxuryCard>
          )}

          {section === "s4_gift_distribution" && (
            <LuxuryCard
              title="4. Unified Gift Distribution Settings (Strict 100% Rule)"
              subtitle="Host % + Agency % + Agent % + Platform % MUST equal 100%. Opt-in toggle preserves existing 70/30 until activated."
            >
              <div className="mb-4 flex flex-wrap items-center gap-4 text-xs">
                <label className="flex items-center gap-2 rounded-xl border border-[#F5C451]/35 bg-[#F5C451]/10 px-3.5 py-2.5 font-semibold text-[#FFE6A3]">
                  <input
                    type="checkbox"
                    checked={draft.giftDistribution.customDistributionActive}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        giftDistribution: { ...p.giftDistribution, customDistributionActive: e.target.checked },
                      }))
                    }
                  />
                  Activate Custom 4-Way Gift Distribution (Unchecked = Preserve Existing 70/30)
                </label>
                <label className="flex items-center gap-2 rounded-xl border border-white/10 bg-[#0C0A12] px-3 py-2.5 text-zinc-200">
                  <input
                    type="checkbox"
                    checked={draft.giftDistribution.preventDoubleCommission}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        giftDistribution: { ...p.giftDistribution, preventDoubleCommission: e.target.checked },
                      }))
                    }
                  />
                  Prevent Double Commission
                </label>
              </div>

              <div className="grid grid-cols-2 gap-4 md:grid-cols-4 text-xs">
                <label className="space-y-1">
                  <span className="text-zinc-400">Host Share (%)</span>
                  <input
                    type="number"
                    step="0.5"
                    className={inputCls}
                    value={draft.giftDistribution.hostPercent}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        giftDistribution: { ...p.giftDistribution, hostPercent: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Agency Share (%)</span>
                  <input
                    type="number"
                    step="0.5"
                    className={inputCls}
                    value={draft.giftDistribution.agencyPercent}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        giftDistribution: { ...p.giftDistribution, agencyPercent: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Agent Share (%)</span>
                  <input
                    type="number"
                    step="0.5"
                    className={inputCls}
                    value={draft.giftDistribution.agentPercent}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        giftDistribution: { ...p.giftDistribution, agentPercent: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Platform Share (%)</span>
                  <input
                    type="number"
                    step="0.5"
                    className={inputCls}
                    value={draft.giftDistribution.platformPercent}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        giftDistribution: { ...p.giftDistribution, platformPercent: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
              </div>
              <div
                className={`mt-4 rounded-xl border px-4 py-2.5 text-xs font-bold ${
                  Math.abs(giftSum - 100) < 0.01
                    ? "border-emerald-500/35 bg-emerald-500/10 text-emerald-300"
                    : "border-rose-500/45 bg-rose-500/15 text-rose-200"
                }`}
              >
                Total Distribution: {giftSum}% {Math.abs(giftSum - 100) < 0.01 ? "✓ Valid 100% Split" : "✗ Must equal exactly 100%"}
              </div>
            </LuxuryCard>
          )}

          {section === "s5_coin_gem_exchange" && (
            <LuxuryCard
              title="5. Tiered Coin & Gem Exchange Settings"
              subtitle="Gems → User Wallet Coins OR Agency Tradable Coins (100K–500K @ 0.94, 500K–10M @ 0.96, 10M+ @ 0.99)"
              action={
                <button
                  type="button"
                  onClick={() =>
                    setDraft((p) => ({
                      ...p,
                      exchangePolicy: {
                        ...p.exchangePolicy,
                        tiers: [
                          ...p.exchangePolicy.tiers,
                          {
                            tierId: `ex_${Date.now()}`,
                            label: "Custom Tier",
                            minGems: 1_000_000,
                            maxGems: 0,
                            coinMultiplier: 0.95,
                            enabled: true,
                          },
                        ],
                      },
                    }))
                  }
                  className={btnSecondaryCls}
                >
                  <Plus className="h-3.5 w-3.5" /> Add Tier
                </button>
              }
            >
              <div className="grid grid-cols-1 gap-3 md:grid-cols-4 text-xs mb-4">
                <label className="space-y-1">
                  <span className="text-zinc-400">Min Exchange Gems</span>
                  <input
                    type="number"
                    className={inputCls}
                    value={draft.exchangePolicy.minExchangeGems}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        exchangePolicy: { ...p.exchangePolicy, minExchangeGems: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Max Exchange Gems</span>
                  <input
                    type="number"
                    className={inputCls}
                    value={draft.exchangePolicy.maxExchangeGems}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        exchangePolicy: { ...p.exchangePolicy, maxExchangeGems: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Exchange Fee (%)</span>
                  <input
                    type="number"
                    step="0.1"
                    className={inputCls}
                    value={draft.exchangePolicy.exchangeFeePercent}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        exchangePolicy: { ...p.exchangePolicy, exchangeFeePercent: Number(e.target.value) || 0 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Base Ratio (&lt; Tier 1)</span>
                  <input
                    type="number"
                    step="0.01"
                    className={inputCls}
                    value={draft.exchangePolicy.baseRatioBelowFirstTier}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        exchangePolicy: { ...p.exchangePolicy, baseRatioBelowFirstTier: Number(e.target.value) || 0.9 },
                      }))
                    }
                  />
                </label>
              </div>
              <div className="space-y-2 text-xs">
                {draft.exchangePolicy.tiers.map((t, idx) => (
                  <div key={t.tierId} className="grid grid-cols-1 gap-2 rounded-xl border border-white/8 bg-[#0C0A12] p-2.5 md:grid-cols-12 items-center">
                    <input
                      className={`${inputCls} md:col-span-3`}
                      value={t.label}
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.exchangePolicy.tiers];
                          next[idx] = { ...next[idx], label: e.target.value };
                          return { ...p, exchangePolicy: { ...p.exchangePolicy, tiers: next } };
                        })
                      }
                    />
                    <input
                      type="number"
                      className={`${inputCls} md:col-span-3`}
                      value={t.minGems}
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.exchangePolicy.tiers];
                          next[idx] = { ...next[idx], minGems: Number(e.target.value) || 0 };
                          return { ...p, exchangePolicy: { ...p.exchangePolicy, tiers: next } };
                        })
                      }
                    />
                    <input
                      type="number"
                      className={`${inputCls} md:col-span-3`}
                      value={t.maxGems}
                      placeholder="0 = Unlimited"
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.exchangePolicy.tiers];
                          next[idx] = { ...next[idx], maxGems: Number(e.target.value) || 0 };
                          return { ...p, exchangePolicy: { ...p.exchangePolicy, tiers: next } };
                        })
                      }
                    />
                    <input
                      type="number"
                      step="0.01"
                      className={`${inputCls} md:col-span-2`}
                      value={t.coinMultiplier}
                      onChange={(e) =>
                        setDraft((p) => {
                          const next = [...p.exchangePolicy.tiers];
                          next[idx] = { ...next[idx], coinMultiplier: Number(e.target.value) || 0.9 };
                          return { ...p, exchangePolicy: { ...p.exchangePolicy, tiers: next } };
                        })
                      }
                    />
                    <button
                      type="button"
                      onClick={() =>
                        setDraft((p) => ({
                          ...p,
                          exchangePolicy: { ...p.exchangePolicy, tiers: p.exchangePolicy.tiers.filter((_, i) => i !== idx) },
                        }))
                      }
                      className="justify-self-end rounded-lg p-1.5 text-rose-400 hover:bg-rose-500/15"
                      aria-label="Remove exchange tier"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                ))}
              </div>
            </LuxuryCard>
          )}

          {section === "s6_withdrawal_points" && (
            <LuxuryCard
              title="6. Withdrawal Point Settings"
              subtitle="Pipeline: Eligible Gems → Earnings → Withdrawal Points → Gross USD/Local → Fee & Tax → Net Payout"
            >
              <div className="grid grid-cols-1 gap-4 md:grid-cols-3 text-xs">
                <label className="space-y-1">
                  <span className="text-zinc-400">Gems per $1 USD (Default 10,000)</span>
                  <input
                    type="number"
                    className={inputCls}
                    value={draft.withdrawalPolicy.gemsPerUsd}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        withdrawalPolicy: { ...p.withdrawalPolicy, gemsPerUsd: Number(e.target.value) || 10_000 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Withdrawal Points per Gem</span>
                  <input
                    type="number"
                    step="0.1"
                    className={inputCls}
                    value={draft.withdrawalPolicy.pointsPerGem}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        withdrawalPolicy: { ...p.withdrawalPolicy, pointsPerGem: Number(e.target.value) || 1 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Default Processing SLA</span>
                  <input
                    className={inputCls}
                    value={draft.withdrawalPolicy.defaultProcessingSla}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        withdrawalPolicy: { ...p.withdrawalPolicy, defaultProcessingSla: e.target.value },
                      }))
                    }
                  />
                </label>
              </div>
            </LuxuryCard>
          )}

          {section === "s7_conversion_rates" && (
            <LuxuryCard
              title="7. Withdrawal Currency Conversion Rates (Per $1 USD)"
              subtitle="Live FX rates applied inside the Android Withdrawal Calculator & Payout Estimator"
            >
              <div className="grid grid-cols-2 gap-4 md:grid-cols-3 text-xs">
                {Object.entries(draft.withdrawalPolicy.currencyRatesPerUsd).map(([code, rate]) => (
                  <label key={code} className="space-y-1">
                    <span className="text-zinc-400">1 USD → {code}</span>
                    <input
                      type="number"
                      step="0.01"
                      className={inputCls}
                      value={rate}
                      onChange={(e) =>
                        setDraft((p) => ({
                          ...p,
                          withdrawalPolicy: {
                            ...p.withdrawalPolicy,
                            currencyRatesPerUsd: {
                              ...p.withdrawalPolicy.currencyRatesPerUsd,
                              [code]: Number(e.target.value) || 1,
                            },
                          },
                        }))
                      }
                    />
                  </label>
                ))}
              </div>
            </LuxuryCard>
          )}

          {section === "s8_withdrawal_fees" && (
            <LuxuryCard
              title="8. Withdrawal Fees, Min Fee & Tax Charges (By Payout Rail)"
              subtitle="Live Fee %, Minimum Fee ($/u), and Tax % synced to Android 'My income' screen"
              action={
                <button
                  type="button"
                  onClick={() =>
                    setDraft((p) => {
                      const existingIds = new Set(p.withdrawalPolicy.paymentMethods.map((m) => m.methodId));
                      const toAdd = [
                        { methodId: "usdt_binance", displayName: "USDT (Binance)", region: "Global", currencyCode: "USD", feePercent: 1.5, minFeeUsd: 1.5, taxPercent: 0, slaLabel: "Within 24 Hours", minUsdOverride: 0, maxUsdOverride: 0, enabled: true },
                        { methodId: "usdt_binance_pay", displayName: "USDT Binance Pay", region: "Global", currencyCode: "USD", feePercent: 1.5, minFeeUsd: 1.5, taxPercent: 0, slaLabel: "Instant – 24 Hours", minUsdOverride: 0, maxUsdOverride: 0, enabled: true },
                      ].filter((m) => !existingIds.has(m.methodId));
                      if (toAdd.length === 0) return p;
                      return {
                        ...p,
                        withdrawalPolicy: {
                          ...p.withdrawalPolicy,
                          paymentMethods: [...toAdd, ...p.withdrawalPolicy.paymentMethods],
                        },
                      };
                    })
                  }
                  className={btnSecondaryCls}
                >
                  + Ensure USDT Binance &amp; Binance Pay
                </button>
              }
            >
              <div className="grid grid-cols-1 gap-3 md:grid-cols-2 text-xs">
                {draft.withdrawalPolicy.paymentMethods.map((m, idx) => (
                  <div key={m.methodId} className="flex items-center justify-between gap-2 rounded-xl border border-white/8 bg-[#0C0A12] p-3">
                    <div>
                      <div className="font-bold text-zinc-100">{m.displayName}</div>
                      <div className="text-[10px] text-zinc-400">{m.region} • {m.currencyCode}</div>
                    </div>
                    <div className="flex gap-1.5">
                      <label className="w-16">
                        <span className="text-[9px] text-zinc-500">Fee %</span>
                        <input
                          type="number"
                          step="0.1"
                          className={inputCls}
                          value={m.feePercent}
                          onChange={(e) =>
                            setDraft((p) => {
                              const next = [...p.withdrawalPolicy.paymentMethods];
                              next[idx] = { ...next[idx], feePercent: Number(e.target.value) || 0 };
                              return { ...p, withdrawalPolicy: { ...p.withdrawalPolicy, paymentMethods: next } };
                            })
                          }
                        />
                      </label>
                      <label className="w-16">
                        <span className="text-[9px] text-zinc-500">Min ($/u)</span>
                        <input
                          type="number"
                          step="0.1"
                          className={inputCls}
                          value={m.minFeeUsd ?? 1.5}
                          onChange={(e) =>
                            setDraft((p) => {
                              const next = [...p.withdrawalPolicy.paymentMethods];
                              next[idx] = { ...next[idx], minFeeUsd: Number(e.target.value) || 0 };
                              return { ...p, withdrawalPolicy: { ...p.withdrawalPolicy, paymentMethods: next } };
                            })
                          }
                        />
                      </label>
                      <label className="w-16">
                        <span className="text-[9px] text-zinc-500">Tax %</span>
                        <input
                          type="number"
                          step="0.1"
                          className={inputCls}
                          value={m.taxPercent}
                          onChange={(e) =>
                            setDraft((p) => {
                              const next = [...p.withdrawalPolicy.paymentMethods];
                              next[idx] = { ...next[idx], taxPercent: Number(e.target.value) || 0 };
                              return { ...p, withdrawalPolicy: { ...p.withdrawalPolicy, paymentMethods: next } };
                            })
                          }
                        />
                      </label>
                    </div>
                  </div>
                ))}
              </div>
            </LuxuryCard>
          )}

          {section === "s9_min_max_withdrawal" && (
            <LuxuryCard
              title="9. Minimum, Maximum & Period Withdrawal Limits"
              subtitle="Enforced in Android UI and server-side withdrawal validation"
            >
              <div className="grid grid-cols-1 gap-4 md:grid-cols-3 text-xs">
                <label className="space-y-1">
                  <span className="text-zinc-400">Min Per Request ($ USD)</span>
                  <input
                    type="number"
                    className={inputCls}
                    value={draft.withdrawalPolicy.minWithdrawalUsd}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        withdrawalPolicy: { ...p.withdrawalPolicy, minWithdrawalUsd: Number(e.target.value) || 10 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Max Per Request ($ USD)</span>
                  <input
                    type="number"
                    className={inputCls}
                    value={draft.withdrawalPolicy.maxWithdrawalUsd}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        withdrawalPolicy: { ...p.withdrawalPolicy, maxWithdrawalUsd: Number(e.target.value) || 200 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Daily Limit ($ USD)</span>
                  <input
                    type="number"
                    className={inputCls}
                    value={draft.withdrawalPolicy.dailyLimitUsd}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        withdrawalPolicy: { ...p.withdrawalPolicy, dailyLimitUsd: Number(e.target.value) || 500 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Weekly Limit ($ USD)</span>
                  <input
                    type="number"
                    className={inputCls}
                    value={draft.withdrawalPolicy.weeklyLimitUsd}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        withdrawalPolicy: { ...p.withdrawalPolicy, weeklyLimitUsd: Number(e.target.value) || 2000 },
                      }))
                    }
                  />
                </label>
                <label className="space-y-1">
                  <span className="text-zinc-400">Monthly Limit ($ USD)</span>
                  <input
                    type="number"
                    className={inputCls}
                    value={draft.withdrawalPolicy.monthlyLimitUsd}
                    onChange={(e) =>
                      setDraft((p) => ({
                        ...p,
                        withdrawalPolicy: { ...p.withdrawalPolicy, monthlyLimitUsd: Number(e.target.value) || 8000 },
                      }))
                    }
                  />
                </label>
              </div>
            </LuxuryCard>
          )}

          {section.startsWith("s1") && section !== "s1_agent_commission" && (
            <CeoPolicySectionsPartB
              section={section}
              draft={draft}
              setDraft={setDraft}
              auditLogs={auditLogs}
              goldenApps={goldenApps}
              exchanges={exchanges}
              violations={violations}
              busy={busy}
              onReviewGoldenApp={async (id, st, n) => {
                setBusy(true);
                setFeedback(null);
                try {
                  await reviewGoldenHostApplication(id, st, n);
                  setFeedback({ tone: "success", msg: `Golden Host application ${st}.` });
                } catch (e) {
                  setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Failed." });
                } finally {
                  setBusy(false);
                }
              }}
              onAddViolation={async (payload) => {
                setBusy(true);
                setFeedback(null);
                try {
                  await recordHostViolation(payload);
                  setFeedback({ tone: "success", msg: `Violation logged for ${payload.hostName || payload.hostUid}.` });
                } catch (e) {
                  setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Failed." });
                } finally {
                  setBusy(false);
                }
              }}
            />
          )}
        </div>
      </div>
    </div>
  );
}

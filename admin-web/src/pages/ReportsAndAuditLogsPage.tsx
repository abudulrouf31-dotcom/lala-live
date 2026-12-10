import { useEffect, useMemo, useRef, useState } from "react";
import {
  Activity,
  ArrowUpRight,
  Building2,
  Calendar,
  CheckCircle2,
  Coins,
  Copy,
  Download,
  Eye,
  FileBarChart2,
  Filter,
  Flag,
  Gift,
  Pause,
  Percent,
  Play,
  Radio,
  RefreshCw,
  RotateCcw,
  ScrollText,
  ShieldAlert,
  UserCog,
  X,
} from "lucide-react";
import {
  callCloudFn,
  exportRowsToCsv,
  subscribeSafetyReports,
  subscribeUnifiedAuditLogs,
  updateSafetyReportStatus,
} from "../lib/adminService";
import type {
  AuditLogSource,
  AuditStreamStatus,
  SafetyReportRecord,
  UnifiedAuditLogRecord,
} from "../types/admin";
import {
  FeedbackBanner,
  LuxuryCard,
  StatTile,
  StatusPill,
  TabPills,
  btnSecondaryCls,
  btnSuccessCls,
  formatNumber,
  formatTime,
  inputCls,
  selectCls,
} from "../components/UiPrimitives";

import {
  type ActivityTypeKey,
  type ResolvedActivityType,
  classifyActivityType,
  matchesActivityType,
  matchesDateRange,
  parseDateRangeBounds,
  toLocalDateInputValue,
} from "../lib/auditLogFilters";

type AuditTabKey = "all_live" | "managers" | "agencies" | "reports";
type TimeWindowKey = "all" | "1h" | "24h" | "7d" | "30d" | "custom";
type RoleFilterKey = "all" | "ceo" | "manager_admin" | "agency_agent" | "coin_seller";

const ACTIVITY_TYPE_META: Record<
  Exclude<ActivityTypeKey, "all">,
  { label: string; badgeCls: string; activePillCls: string }
> = {
  recharge: {
    label: "Recharge",
    badgeCls: "border-sky-500/35 bg-sky-500/12 text-sky-300",
    activePillCls: "border-sky-400/70 bg-sky-500/20 text-sky-200",
  },
  withdrawal: {
    label: "Withdrawal",
    badgeCls: "border-rose-500/35 bg-rose-500/12 text-rose-300",
    activePillCls: "border-rose-400/70 bg-rose-500/20 text-rose-200",
  },
  commission: {
    label: "Commission",
    badgeCls: "border-emerald-500/35 bg-emerald-500/12 text-emerald-300",
    activePillCls: "border-emerald-400/70 bg-emerald-500/20 text-emerald-200",
  },
  gift: {
    label: "Gift",
    badgeCls: "border-[#F5C451]/45 bg-[#F5C451]/15 text-[#FFE6A3]",
    activePillCls: "border-[#F5C451]/80 bg-[#F5C451]/22 text-[#FFE6A3]",
  },
};

const SOURCE_LABELS: Record<AuditLogSource, string> = {
  admin_audit_logs: "Admin Audit Logs",
  auditLogs: "Activity Audit Logs",
  ceoAdminAuditLogs: "CEO Structured Logs",
  commissionAuditLogs: "Commission Audit Logs",
  faceVerificationLogs: "Face Verification Logs",
};

function matchesRoleFilter(record: UnifiedAuditLogRecord, roleFilter: RoleFilterKey): boolean {
  if (roleFilter === "all") return true;
  const r = record.actorRole.toLowerCase();
  if (roleFilter === "ceo") return r === "ceo" || r.includes("super");
  if (roleFilter === "manager_admin") {
    return r.includes("manager") || r.includes("admin") || r.includes("staff") || r.includes("mod");
  }
  if (roleFilter === "agency_agent") {
    return r.includes("agency") || r.includes("agent") || r.includes("bd");
  }
  if (roleFilter === "coin_seller") return r.includes("coin") || r.includes("seller");
  return true;
}

function isManagerModification(record: UnifiedAuditLogRecord): boolean {
  const r = record.actorRole.toLowerCase();
  return (
    record.category === "manager" ||
    record.category === "financial" ||
    record.category === "security" ||
    r.includes("manager") ||
    r.includes("admin") ||
    r.includes("ceo") ||
    r.includes("staff")
  );
}

function isAgencyModification(record: UnifiedAuditLogRecord): boolean {
  const r = record.actorRole.toLowerCase();
  const a = record.actionType.toLowerCase();
  return (
    record.category === "agency" ||
    Boolean(record.agencyId) ||
    record.source === "commissionAuditLogs" ||
    r.includes("agency") ||
    r.includes("agent") ||
    a.includes("agency") ||
    a.includes("agent") ||
    a.includes("host") ||
    a.includes("commission")
  );
}

export function ReportsAndAuditLogsPage() {
  const [tab, setTab] = useState<AuditTabKey>("all_live");
  const [logs, setLogs] = useState<UnifiedAuditLogRecord[]>([]);
  const [reports, setReports] = useState<SafetyReportRecord[]>([]);
  const [streamLive, setStreamLive] = useState(true);
  const [streamStatus, setStreamStatus] = useState<AuditStreamStatus>({
    connectedSources: [],
    restrictedSources: [],
    lastSyncedAtMillis: 0,
  });
  const [loading, setLoading] = useState(true);

  const [sourceFilter, setSourceFilter] = useState<string>("all");
  const [roleFilter, setRoleFilter] = useState<RoleFilterKey>("all");
  const [activityType, setActivityType] = useState<ActivityTypeKey>("all");
  const [timeWindow, setTimeWindow] = useState<TimeWindowKey>("all");
  const [startDate, setStartDate] = useState<string>("");
  const [endDate, setEndDate] = useState<string>("");
  const [financialOnly, setFinancialOnly] = useState(false);
  const [search, setSearch] = useState("");
  const [selectedLog, setSelectedLog] = useState<UnifiedAuditLogRecord | null>(null);

  const [analytics, setAnalytics] = useState<Record<string, number> | null>(null);
  const [loadingAnalytics, setLoadingAnalytics] = useState(false);
  const [reportFilter, setReportFilter] = useState<"all" | "open" | "reviewed" | "resolved">("all");
  const [busyReportId, setBusyReportId] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<{ msg: string; tone: "success" | "error" | "info" } | null>(null);

  const [recentKeys, setRecentKeys] = useState<Set<string>>(new Set());
  const seenKeysRef = useRef<Set<string>>(new Set());
  const hasHydratedRef = useRef(false);

  // Real-time Firestore subscriptions across all 5 audit ledgers + safety reports
  useEffect(() => {
    if (!streamLive) return;
    setLoading(true);

    const unsubAudit = subscribeUnifiedAuditLogs(
      120,
      (rows) => {
        const incomingKeys = new Set(rows.map((r) => `${r.source}_${r.id}`));
        if (hasHydratedRef.current) {
          const newlyArrived = new Set<string>();
          incomingKeys.forEach((key) => {
            if (!seenKeysRef.current.has(key)) newlyArrived.add(key);
          });
          if (newlyArrived.size > 0) {
            setRecentKeys(newlyArrived);
          }
        } else {
          hasHydratedRef.current = true;
        }
        seenKeysRef.current = incomingKeys;
        setLogs(rows);
        setLoading(false);
      },
      (status) => {
        setStreamStatus(status);
      }
    );

    const unsubReports = subscribeSafetyReports(
      100,
      (rows) => setReports(rows),
      () => {
        // Non-moderation staff gracefully skip reports stream
      }
    );

    return () => {
      unsubAudit();
      unsubReports();
    };
  }, [streamLive]);

  const loadExecutiveAnalytics = async () => {
    setLoadingAnalytics(true);
    try {
      const res = await callCloudFn<{ range: string }, { ok: boolean; metrics: Record<string, number> }>(
        "ceoGetExecutiveAnalytics",
        { range: "all" }
      ).catch(() => null);
      if (res?.metrics) {
        setAnalytics(res.metrics);
      }
    } finally {
      setLoadingAnalytics(false);
    }
  };

  useEffect(() => {
    loadExecutiveAnalytics();
  }, []);

  const managerCount = useMemo(() => logs.filter(isManagerModification).length, [logs]);
  const agencyCount = useMemo(() => logs.filter(isAgencyModification).length, [logs]);
  const openReportsCount = useMemo(() => reports.filter((r) => r.status === "open").length, [reports]);
  const financialCount = useMemo(() => logs.filter((l) => l.financialOperation).length, [logs]);

  const dateBounds = useMemo(() => parseDateRangeBounds(startDate, endDate), [startDate, endDate]);

  const applyTimePreset = (next: TimeWindowKey) => {
    setTimeWindow(next);
    if (next === "custom") return;
    if (next === "all" || next === "1h" || next === "24h") {
      setStartDate("");
      setEndDate("");
      return;
    }
    const today = new Date();
    const start = new Date(today);
    const daysBack = next === "7d" ? 6 : 29;
    start.setDate(today.getDate() - daysBack);
    setStartDate(toLocalDateInputValue(start));
    setEndDate(toLocalDateInputValue(today));
  };

  const applyTodayDateRange = () => {
    const todayStr = toLocalDateInputValue(new Date());
    setStartDate(todayStr);
    setEndDate(todayStr);
    setTimeWindow("custom");
  };

  const hasActiveFilters =
    sourceFilter !== "all" ||
    roleFilter !== "all" ||
    activityType !== "all" ||
    timeWindow !== "all" ||
    startDate !== "" ||
    endDate !== "" ||
    financialOnly ||
    search.trim() !== "";

  const clearAllFilters = () => {
    setSourceFilter("all");
    setRoleFilter("all");
    setActivityType("all");
    setTimeWindow("all");
    setStartDate("");
    setEndDate("");
    setFinancialOnly(false);
    setSearch("");
  };

  // Activity-type counts scoped to the current tab so pills reflect relevant volume immediately
  const activityCounts = useMemo(() => {
    const counts: Record<ActivityTypeKey, number> = {
      all: 0,
      recharge: 0,
      withdrawal: 0,
      commission: 0,
      gift: 0,
    };
    logs.forEach((l) => {
      if (tab === "managers" && !isManagerModification(l)) return;
      if (tab === "agencies" && !isAgencyModification(l)) return;
      counts.all += 1;
      const classified = classifyActivityType(l);
      if (classified !== "other") {
        counts[classified] += 1;
      }
    });
    return counts;
  }, [logs, tab]);

  const filteredLogs = useMemo(() => {
    const now = Date.now();
    const rollingMinTs =
      timeWindow === "1h"
        ? now - 60 * 60 * 1000
        : timeWindow === "24h"
          ? now - 24 * 60 * 60 * 1000
          : timeWindow === "7d" && !startDate && !endDate
            ? now - 7 * 24 * 60 * 60 * 1000
            : timeWindow === "30d" && !startDate && !endDate
              ? now - 30 * 24 * 60 * 60 * 1000
              : 0;

    const q = search.trim().toLowerCase();

    return logs.filter((l) => {
      if (tab === "managers" && !isManagerModification(l)) return false;
      if (tab === "agencies" && !isAgencyModification(l)) return false;
      if (sourceFilter !== "all" && l.source !== sourceFilter) return false;
      if (!matchesRoleFilter(l, roleFilter)) return false;
      if (!matchesActivityType(l, activityType)) return false;
      if (financialOnly && !l.financialOperation) return false;
      if (rollingMinTs > 0 && l.createdAtMillis > 0 && l.createdAtMillis < rollingMinTs) return false;
      if (!matchesDateRange(l.createdAtMillis, dateBounds)) return false;
      if (!q) return true;
      return (
        l.summary.toLowerCase().includes(q) ||
        l.actionType.toLowerCase().includes(q) ||
        l.actorName.toLowerCase().includes(q) ||
        l.actorRole.toLowerCase().includes(q) ||
        l.actorUid.toLowerCase().includes(q) ||
        l.affectedUserId.toLowerCase().includes(q) ||
        l.agencyId.toLowerCase().includes(q) ||
        l.targetResourceId.toLowerCase().includes(q) ||
        l.previousValue.toLowerCase().includes(q) ||
        l.newValue.toLowerCase().includes(q) ||
        (l.receiptRef || "").toLowerCase().includes(q)
      );
    });
  }, [logs, tab, sourceFilter, roleFilter, activityType, financialOnly, timeWindow, startDate, endDate, dateBounds, search]);

  const filteredReports = useMemo(
    () => (reportFilter === "all" ? reports : reports.filter((r) => r.status === reportFilter)),
    [reports, reportFilter]
  );

  const handleUpdateReportStatus = async (reportId: string, nextStatus: "reviewed" | "resolved") => {
    setBusyReportId(reportId);
    try {
      await updateSafetyReportStatus(reportId, nextStatus);
      setFeedback({ msg: `Safety report ${reportId} marked ${nextStatus}.`, tone: "success" });
    } catch (err) {
      setFeedback({
        msg: err instanceof Error ? err.message : "Unable to update safety report status.",
        tone: "error",
      });
    } finally {
      setBusyReportId(null);
    }
  };

  const handleCopyJson = async (record: UnifiedAuditLogRecord) => {
    try {
      await navigator.clipboard.writeText(JSON.stringify(record, null, 2));
      setFeedback({ msg: `Copied audit record ${record.id} JSON to clipboard.`, tone: "info" });
    } catch {
      setFeedback({ msg: "Clipboard unavailable in this browser context.", tone: "error" });
    }
  };

  return (
    <div className="space-y-6">
      {/* Real-time Firestore Stream Status Bar */}
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-[#F5C451]/25 bg-[#120F1A] px-4 py-3">
        <div className="flex flex-wrap items-center gap-3">
          <span
            className={`inline-flex items-center gap-2 rounded-full border px-3 py-1 text-[11px] font-bold uppercase tracking-wider ${
              streamLive
                ? "border-emerald-500/45 bg-emerald-500/15 text-emerald-300"
                : "border-amber-500/45 bg-amber-500/15 text-amber-300"
            }`}
          >
            <span
              className={`h-2 w-2 rounded-full ${
                streamLive ? "animate-pulse bg-emerald-400" : "bg-amber-400"
              }`}
            />
            {streamLive ? "Live Firestore Stream" : "Stream Paused"}
          </span>
          <div className="text-xs text-zinc-300">
            <span className="font-semibold text-[#FFE6A3]">
              {streamStatus.connectedSources.length}/5
            </span>{" "}
            audit ledgers connected
            {streamStatus.lastSyncedAtMillis > 0 && (
              <span className="ml-2 text-zinc-500">
                • Last synced {formatTime(streamStatus.lastSyncedAtMillis)}
              </span>
            )}
          </div>
          {streamStatus.restrictedSources.length > 0 && (
            <span className="rounded-lg border border-white/10 bg-white/5 px-2 py-0.5 text-[10px] text-zinc-400">
              Restricted for current role: {streamStatus.restrictedSources.join(", ")}
            </span>
          )}
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setStreamLive((prev) => !prev)}
            className={btnSecondaryCls}
          >
            {streamLive ? <Pause className="h-3.5 w-3.5" /> : <Play className="h-3.5 w-3.5" />}
            {streamLive ? "Pause Stream" : "Resume Live"}
          </button>
          <button
            type="button"
            onClick={() => {
              const rangeTag = startDate || endDate ? `${startDate || "start"}_to_${endDate || "now"}` : timeWindow;
              exportRowsToCsv(
                `lala_audit_${tab}_${activityType}_${rangeTag}_${Date.now()}.csv`,
                filteredLogs as unknown as Array<Record<string, unknown>>
              );
            }}
            disabled={filteredLogs.length === 0}
            className="gold-btn flex items-center gap-1.5 rounded-xl px-4 py-2 text-xs disabled:opacity-45"
          >
            <Download className="h-3.5 w-3.5" /> Export CSV ({filteredLogs.length})
          </button>
        </div>
      </div>

      {feedback && (
        <FeedbackBanner
          message={feedback.msg}
          tone={feedback.tone}
          onDismiss={() => setFeedback(null)}
        />
      )}

      {/* KPI Tiles */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatTile
          label="Live Audit Events"
          value={logs.length}
          hint={`${streamStatus.connectedSources.length} active Firestore listeners`}
          icon={<Radio className="h-5 w-5" />}
        />
        <StatTile
          label="Manager & Admin Changes"
          value={managerCount}
          hint="RBAC, users, settings, bans, payouts"
          icon={<UserCog className="h-5 w-5" />}
          tone="sky"
        />
        <StatTile
          label="Agency & Host Changes"
          value={agencyCount}
          hint="Agencies, V1/V2 agents, commissions"
          icon={<Building2 className="h-5 w-5" />}
          tone="emerald"
        />
        <StatTile
          label="Financial Ops / Open Reports"
          value={`${formatNumber(financialCount)} / ${formatNumber(openReportsCount)}`}
          hint="Immutable coin/diamond ops & moderation"
          icon={<ShieldAlert className="h-5 w-5" />}
          tone={openReportsCount > 0 ? "rose" : "amber"}
        />
      </div>

      {/* Navigation Tabs */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <TabPills
          tabs={[
            { id: "all_live", label: "Live Action Stream", badge: logs.length },
            { id: "managers", label: "Manager Modifications", badge: managerCount },
            { id: "agencies", label: "Agency Modifications", badge: agencyCount },
            { id: "reports", label: "Safety Reports & Executive KPIs", badge: openReportsCount },
          ]}
          active={tab}
          onChange={(next) => {
            setTab(next);
            setSelectedLog(null);
          }}
        />
      </div>

      {tab !== "reports" ? (
        <div className={`grid grid-cols-1 gap-5 ${selectedLog ? "xl:grid-cols-3" : ""}`}>
          <LuxuryCard
            className={selectedLog ? "xl:col-span-2" : ""}
            title={
              tab === "managers"
                ? "Manager & Admin Modifications (Real-Time)"
                : tab === "agencies"
                  ? "Agency, Agent & Host Modifications (Real-Time)"
                  : "Unified Real-Time Admin & Agency Action Logs"
            }
            subtitle="Live Firestore snapshot stream across admin_audit_logs, auditLogs, ceoAdminAuditLogs, commissionAuditLogs, and faceVerificationLogs"
            action={
              <label className="inline-flex cursor-pointer items-center gap-2 rounded-xl border border-white/10 bg-[#0C0A12] px-3 py-1.5 text-[11px] font-semibold text-zinc-300">
                <input
                  type="checkbox"
                  checked={financialOnly}
                  onChange={(e) => setFinancialOnly(e.target.checked)}
                  className="accent-[#F5C451]"
                />
                Financial Ops Only
              </label>
            }
          >
            {/* Activity-Type Quick Filter Bar (Recharge, Withdrawal, Commission, Gift) */}
            <div className="mb-4 space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex flex-wrap items-center gap-2">
                  <span className="inline-flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-zinc-400">
                    <Filter className="h-3.5 w-3.5 text-[#F5C451]" /> Activity Type:
                  </span>
                  {(
                    [
                      { key: "all", label: "All Events", icon: Activity },
                      { key: "recharge", label: "Recharge", icon: Coins },
                      { key: "withdrawal", label: "Withdrawal", icon: ArrowUpRight },
                      { key: "commission", label: "Commission", icon: Percent },
                      { key: "gift", label: "Gift", icon: Gift },
                    ] as const
                  ).map(({ key, label, icon: IconComp }) => {
                    const isActive = activityType === key;
                    const activeClasses =
                      key === "all"
                        ? "border-[#F5C451]/70 bg-[#F5C451]/20 text-[#FFE6A3]"
                        : ACTIVITY_TYPE_META[key].activePillCls;
                    return (
                      <button
                        key={key}
                        type="button"
                        onClick={() => setActivityType(key)}
                        className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1.5 text-[11px] font-semibold transition ${
                          isActive
                            ? activeClasses
                            : "border-white/10 bg-[#0C0A12] text-zinc-300 hover:border-white/25 hover:text-white"
                        }`}
                      >
                        <IconComp className="h-3.5 w-3.5" />
                        <span>{label}</span>
                        <span className="rounded-full bg-black/35 px-1.5 py-0.5 font-mono-num text-[10px]">
                          {activityCounts[key]}
                        </span>
                      </button>
                    );
                  })}
                </div>

                {hasActiveFilters && (
                  <button
                    type="button"
                    onClick={clearAllFilters}
                    className="inline-flex items-center gap-1 rounded-lg border border-white/12 bg-white/5 px-2.5 py-1 text-[11px] font-medium text-zinc-300 transition hover:border-[#F5C451]/50 hover:text-[#FFE6A3]"
                  >
                    <RotateCcw className="h-3 w-3" /> Reset Filters
                  </button>
                )}
              </div>

              {/* Search, Ledger Source, Role & Preset Row */}
              <div className="grid grid-cols-1 gap-3 md:grid-cols-12">
                <input
                  value={search}
                  onChange={(e) => setSearch(e.target.value)}
                  placeholder="Search actor, agency ID, target UID, action, receipt, or before/after delta..."
                  className={`${inputCls} md:col-span-5`}
                />
                <select
                  value={sourceFilter}
                  onChange={(e) => setSourceFilter(e.target.value)}
                  className={`${selectCls} md:col-span-3`}
                >
                  <option value="all">All 5 Audit Ledgers</option>
                  <option value="admin_audit_logs">admin_audit_logs</option>
                  <option value="auditLogs">auditLogs</option>
                  <option value="ceoAdminAuditLogs">ceoAdminAuditLogs</option>
                  <option value="commissionAuditLogs">commissionAuditLogs</option>
                  <option value="faceVerificationLogs">faceVerificationLogs</option>
                </select>
                <select
                  value={roleFilter}
                  onChange={(e) => setRoleFilter(e.target.value as RoleFilterKey)}
                  className={`${selectCls} md:col-span-2`}
                >
                  <option value="all">All Roles</option>
                  <option value="ceo">CEO / Super</option>
                  <option value="manager_admin">Managers / Admins</option>
                  <option value="agency_agent">Agencies / Agents</option>
                  <option value="coin_seller">Coin Sellers</option>
                </select>
                <select
                  value={timeWindow}
                  onChange={(e) => applyTimePreset(e.target.value as TimeWindowKey)}
                  className={`${selectCls} md:col-span-2`}
                  aria-label="Time window preset"
                >
                  <option value="all">All Time</option>
                  <option value="1h">Last 1 Hour</option>
                  <option value="24h">Last 24 Hours</option>
                  <option value="7d">Last 7 Days</option>
                  <option value="30d">Last 30 Days</option>
                  <option value="custom">Custom Date Range</option>
                </select>
              </div>

              {/* Date-Range Picker Bar */}
              <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-white/10 bg-[#0B0912] px-3.5 py-2.5">
                <div className="flex flex-wrap items-center gap-2.5">
                  <span className="inline-flex items-center gap-1.5 text-[11px] font-semibold uppercase tracking-wider text-zinc-400">
                    <Calendar className="h-3.5 w-3.5 text-[#F5C451]" /> Date Range:
                  </span>
                  <label className="inline-flex items-center gap-1.5 text-[11px] text-zinc-400">
                    <span>From</span>
                    <input
                      type="date"
                      value={startDate}
                      max={endDate || undefined}
                      onChange={(e) => {
                        const val = e.target.value;
                        setStartDate(val);
                        setTimeWindow(val || endDate ? "custom" : "all");
                      }}
                      className="rounded-lg border border-white/15 bg-[#14101E] px-2.5 py-1.5 text-xs text-zinc-100 outline-none [color-scheme:dark] focus:border-[#F5C451]/70"
                    />
                  </label>
                  <span className="text-xs text-zinc-500">→</span>
                  <label className="inline-flex items-center gap-1.5 text-[11px] text-zinc-400">
                    <span>To</span>
                    <input
                      type="date"
                      value={endDate}
                      min={startDate || undefined}
                      onChange={(e) => {
                        const val = e.target.value;
                        setEndDate(val);
                        setTimeWindow(startDate || val ? "custom" : "all");
                      }}
                      className="rounded-lg border border-white/15 bg-[#14101E] px-2.5 py-1.5 text-xs text-zinc-100 outline-none [color-scheme:dark] focus:border-[#F5C451]/70"
                    />
                  </label>
                  <button
                    type="button"
                    onClick={applyTodayDateRange}
                    className="rounded-lg border border-white/12 bg-white/5 px-2.5 py-1 text-[11px] font-medium text-zinc-300 transition hover:border-[#F5C451]/50 hover:text-[#FFE6A3]"
                  >
                    Today
                  </button>
                  {(startDate || endDate) && (
                    <button
                      type="button"
                      onClick={() => {
                        setStartDate("");
                        setEndDate("");
                        if (timeWindow === "custom") setTimeWindow("all");
                      }}
                      className="inline-flex items-center gap-1 rounded-lg border border-white/10 px-2 py-1 text-[11px] text-zinc-400 hover:border-rose-400/40 hover:text-rose-300"
                    >
                      <X className="h-3 w-3" /> Clear Dates
                    </button>
                  )}
                </div>

                <div className="text-[11px] text-zinc-400">
                  {dateBounds.isInverted ? (
                    <span className="font-semibold text-rose-300">
                      Start date must be on or before end date.
                    </span>
                  ) : (
                    <span>
                      Showing{" "}
                      <span className="font-mono-num font-bold text-[#FFE6A3]">
                        {formatNumber(filteredLogs.length)}
                      </span>{" "}
                      of{" "}
                      <span className="font-mono-num font-semibold text-zinc-200">
                        {formatNumber(activityCounts.all)}
                      </span>{" "}
                      events
                    </span>
                  )}
                </div>
              </div>
            </div>

            {/* Real-Time Audit Table */}
            <div className="max-h-[580px] overflow-auto rounded-xl border border-white/8">
              <table className="w-full text-left text-xs">
                <thead className="sticky top-0 z-10 bg-[#14101E]">
                  <tr className="border-b border-white/10 text-[11px] uppercase tracking-wider text-zinc-400">
                    <th className="px-3 py-2.5">Timestamp</th>
                    <th className="px-3 py-2.5">Actor & Role</th>
                    <th className="px-3 py-2.5">Action & Ledger</th>
                    <th className="px-3 py-2.5">Target / Agency</th>
                    <th className="px-3 py-2.5">Modification Summary & Diff</th>
                    <th className="px-3 py-2.5 text-right">Inspect</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-white/6">
                  {filteredLogs.map((l) => {
                    const rowKey = `${l.source}_${l.id}`;
                    const isSelected = selectedLog && `${selectedLog.source}_${selectedLog.id}` === rowKey;
                    const isNew = recentKeys.has(rowKey);
                    const resolvedActivity: ResolvedActivityType = classifyActivityType(l);
                    return (
                      <tr
                        key={rowKey}
                        onClick={() => setSelectedLog(l)}
                        className={`cursor-pointer transition ${
                          isSelected
                            ? "bg-[#F5C451]/14"
                            : isNew
                              ? "bg-emerald-500/8 hover:bg-white/6"
                              : "hover:bg-white/5"
                        }`}
                      >
                        <td className="whitespace-nowrap px-3 py-2.5 text-[11px] text-zinc-400">
                          <div>{formatTime(l.createdAtMillis)}</div>
                          {isNew && (
                            <span className="mt-0.5 inline-block rounded bg-emerald-500/20 px-1.5 py-0.5 text-[9px] font-bold uppercase text-emerald-300">
                              New
                            </span>
                          )}
                        </td>
                        <td className="px-3 py-2.5">
                          <div className="font-semibold text-[#FFE6A3]">{l.actorName}</div>
                          <div className="mt-0.5 flex items-center gap-1.5">
                            <StatusPill status={l.actorRole} />
                          </div>
                        </td>
                        <td className="px-3 py-2.5">
                          <div className="flex flex-wrap items-center gap-1.5">
                            <StatusPill status={l.actionType} />
                            {resolvedActivity !== "other" && (
                              <span
                                className={`rounded border px-1.5 py-0.5 text-[9px] font-bold uppercase ${ACTIVITY_TYPE_META[resolvedActivity].badgeCls}`}
                              >
                                {ACTIVITY_TYPE_META[resolvedActivity].label}
                              </span>
                            )}
                            {l.financialOperation && (
                              <span className="rounded border border-emerald-500/35 bg-emerald-500/12 px-1.5 py-0.5 text-[9px] font-bold uppercase text-emerald-300">
                                Finance
                              </span>
                            )}
                          </div>
                          <div className="mt-1 font-mono-num text-[10px] text-zinc-500">{l.source}</div>
                        </td>
                        <td className="px-3 py-2.5 font-mono-num text-[11px] text-zinc-300">
                          {l.agencyId && (
                            <div className="text-emerald-300">Agency: {l.agencyId}</div>
                          )}
                          <div className="truncate max-w-[160px]" title={l.affectedUserId || l.targetResourceId}>
                            {l.affectedUserId || l.targetResourceId || "—"}
                          </div>
                        </td>
                        <td className="px-3 py-2.5 text-zinc-200">
                          <div className="line-clamp-2">{l.summary}</div>
                          {(l.previousValue || l.newValue || typeof l.deltaAmount === "number") && (
                            <div className="mt-1 flex flex-wrap items-center gap-1 font-mono-num text-[10px]">
                              {(l.previousValue || l.newValue) && (
                                <>
                                  <span className="rounded bg-rose-500/12 px-1.5 py-0.5 text-rose-300 line-through">
                                    {l.previousValue || "empty"}
                                  </span>
                                  <span className="text-zinc-500">→</span>
                                  <span className="rounded bg-emerald-500/12 px-1.5 py-0.5 text-emerald-300">
                                    {l.newValue || "updated"}
                                  </span>
                                </>
                              )}
                              {typeof l.deltaAmount === "number" && (
                                <span className="rounded bg-[#F5C451]/15 px-1.5 py-0.5 font-bold text-[#FFE6A3]">
                                  {l.deltaAmount >= 0 ? "+" : ""}
                                  {formatNumber(l.deltaAmount)} {l.currency || ""}
                                </span>
                              )}
                            </div>
                          )}
                        </td>
                        <td className="px-3 py-2.5 text-right">
                          <button
                            type="button"
                            onClick={(e) => {
                              e.stopPropagation();
                              setSelectedLog(l);
                            }}
                            className="inline-flex items-center gap-1 rounded-lg border border-white/10 bg-white/5 px-2.5 py-1 text-[11px] text-zinc-200 hover:border-[#F5C451]/50 hover:text-[#FFE6A3]"
                          >
                            <Eye className="h-3 w-3" /> Details
                          </button>
                        </td>
                      </tr>
                    );
                  })}
                  {loading && filteredLogs.length === 0 && (
                    <tr>
                      <td colSpan={6} className="py-12 text-center text-zinc-400">
                        <Activity className="mx-auto mb-2 h-5 w-5 animate-pulse text-[#F5C451]" />
                        Connecting real-time Firestore audit streams...
                      </td>
                    </tr>
                  )}
                  {!loading && filteredLogs.length === 0 && (
                    <tr>
                      <td colSpan={6} className="py-12 text-center text-zinc-500">
                        <ScrollText className="mx-auto mb-2 h-5 w-5 opacity-60" />
                        No audit modifications match your current filters.
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          </LuxuryCard>

          {/* Modification Diff & Audit Inspector Drawer */}
          {selectedLog && (
            <LuxuryCard
              title="Modification Inspector"
              subtitle={SOURCE_LABELS[selectedLog.source]}
              action={
                <button
                  type="button"
                  onClick={() => setSelectedLog(null)}
                  className="rounded-lg border border-white/10 p-1.5 text-zinc-400 hover:border-white/30 hover:text-white"
                  aria-label="Close inspector"
                >
                  <X className="h-4 w-4" />
                </button>
              }
            >
              <div className="space-y-4 text-xs">
                <div className="flex flex-wrap items-center gap-2">
                  <StatusPill status={selectedLog.actionType} />
                  <StatusPill status={selectedLog.actorRole} />
                  {(() => {
                    const act = classifyActivityType(selectedLog);
                    return act !== "other" ? (
                      <span
                        className={`rounded-full border px-2 py-0.5 text-[10px] font-bold uppercase ${ACTIVITY_TYPE_META[act].badgeCls}`}
                      >
                        {ACTIVITY_TYPE_META[act].label}
                      </span>
                    ) : null;
                  })()}
                  {selectedLog.financialOperation && <StatusPill status="financial" />}
                </div>

                <div className="space-y-2 rounded-xl border border-white/10 bg-[#0B0912] p-3">
                  <DetailRow label="Log ID" value={selectedLog.id} mono />
                  <DetailRow label="Timestamp" value={formatTime(selectedLog.createdAtMillis)} />
                  <DetailRow label="Actor Name" value={selectedLog.actorName} />
                  <DetailRow label="Actor UID" value={selectedLog.actorUid || "—"} mono />
                  <DetailRow label="Target User UID" value={selectedLog.affectedUserId || "—"} mono />
                  <DetailRow label="Agency ID" value={selectedLog.agencyId || "—"} mono />
                  <DetailRow label="Resource ID" value={selectedLog.targetResourceId || "—"} mono />
                  {selectedLog.receiptRef && (
                    <DetailRow label="Receipt Ref" value={selectedLog.receiptRef} mono />
                  )}
                </div>

                <div className="rounded-xl border border-[#F5C451]/25 bg-[#161124] p-3">
                  <div className="mb-2 text-[10px] font-bold uppercase tracking-wider text-[#FFE6A3]">
                    Before → After Modification Diff
                  </div>
                  <div className="space-y-2">
                    <div className="rounded-lg border border-rose-500/25 bg-rose-500/8 p-2">
                      <div className="text-[10px] uppercase text-rose-300">Previous Value</div>
                      <div className="mt-0.5 break-all font-mono-num text-[11px] text-rose-100">
                        {selectedLog.previousValue ||
                          (typeof selectedLog.previousNumericValue === "number"
                            ? formatNumber(selectedLog.previousNumericValue)
                            : "—")}
                      </div>
                    </div>
                    <div className="rounded-lg border border-emerald-500/25 bg-emerald-500/8 p-2">
                      <div className="text-[10px] uppercase text-emerald-300">New Value</div>
                      <div className="mt-0.5 break-all font-mono-num text-[11px] text-emerald-100">
                        {selectedLog.newValue ||
                          (typeof selectedLog.newNumericValue === "number"
                            ? formatNumber(selectedLog.newNumericValue)
                            : "—")}
                      </div>
                    </div>
                    {typeof selectedLog.deltaAmount === "number" && (
                      <div className="flex items-center justify-between rounded-lg border border-[#F5C451]/30 bg-[#F5C451]/10 px-2.5 py-1.5">
                        <span className="text-[10px] uppercase text-[#FFE6A3]">Numeric Delta</span>
                        <span className="font-mono-num font-bold text-[#FFE6A3]">
                          {selectedLog.deltaAmount >= 0 ? "+" : ""}
                          {formatNumber(selectedLog.deltaAmount)} {selectedLog.currency || ""}
                        </span>
                      </div>
                    )}
                  </div>
                </div>

                <div className="rounded-xl border border-white/10 bg-[#0B0912] p-3">
                  <div className="text-[10px] font-bold uppercase tracking-wider text-zinc-400">
                    Summary / Reason
                  </div>
                  <p className="mt-1 leading-relaxed text-zinc-200">{selectedLog.summary}</p>
                  {selectedLog.reason && selectedLog.reason !== selectedLog.summary && (
                    <p className="mt-1.5 text-zinc-400">Reason: {selectedLog.reason}</p>
                  )}
                </div>

                <button
                  type="button"
                  onClick={() => handleCopyJson(selectedLog)}
                  className={`${btnSecondaryCls} w-full`}
                >
                  <Copy className="h-3.5 w-3.5" /> Copy Immutable Record JSON
                </button>
              </div>
            </LuxuryCard>
          )}
        </div>
      ) : (
        <div className="space-y-6">
          {/* Live Safety & Moderation Reports Queue */}
          <LuxuryCard
            title="Real-Time Safety & Compliance Reports"
            subtitle="Live Firestore stream from /reports for immediate moderation triage"
            action={
              <div className="flex items-center gap-2">
                <select
                  value={reportFilter}
                  onChange={(e) => setReportFilter(e.target.value as typeof reportFilter)}
                  className="rounded-xl border border-white/12 bg-[#0B0910] px-3 py-1.5 text-xs text-zinc-100 outline-none focus:border-[#F5C451]/70"
                >
                  <option value="all">All Statuses ({reports.length})</option>
                  <option value="open">Open ({openReportsCount})</option>
                  <option value="reviewed">Reviewed</option>
                  <option value="resolved">Resolved</option>
                </select>
                <button
                  type="button"
                  onClick={() =>
                    exportRowsToCsv(
                      `lala_safety_reports_${Date.now()}.csv`,
                      filteredReports as unknown as Array<Record<string, unknown>>
                    )
                  }
                  disabled={filteredReports.length === 0}
                  className={btnSecondaryCls}
                >
                  <Download className="h-3.5 w-3.5" /> Export Reports CSV
                </button>
              </div>
            }
          >
            <div className="max-h-[420px] overflow-auto rounded-xl border border-white/8">
              <table className="w-full text-left text-xs">
                <thead className="sticky top-0 bg-[#14101E]">
                  <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                    <th className="px-3 py-2.5">Submitted</th>
                    <th className="px-3 py-2.5">Target</th>
                    <th className="px-3 py-2.5">Reason & Details</th>
                    <th className="px-3 py-2.5">Status</th>
                    <th className="px-3 py-2.5 text-right">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-white/6">
                  {filteredReports.map((rep) => (
                    <tr key={rep.id} className="hover:bg-white/4">
                      <td className="whitespace-nowrap px-3 py-2.5 text-[11px] text-zinc-400">
                        {formatTime(rep.createdAtMillis)}
                      </td>
                      <td className="px-3 py-2.5 font-mono-num text-[11px]">
                        <span className="text-[#FFE6A3] uppercase">{rep.targetType}</span>
                        <div className="text-zinc-300">{rep.targetId}</div>
                        <div className="text-[10px] text-zinc-500">By: {rep.reporterUid}</div>
                      </td>
                      <td className="px-3 py-2.5 text-zinc-200">
                        <div className="font-semibold">{rep.reason}</div>
                        {rep.details && <div className="mt-0.5 text-[11px] text-zinc-400">{rep.details}</div>}
                      </td>
                      <td className="px-3 py-2.5">
                        <StatusPill status={rep.status} />
                      </td>
                      <td className="px-3 py-2.5 text-right">
                        <div className="inline-flex items-center gap-1.5">
                          {rep.status === "open" && (
                            <button
                              type="button"
                              disabled={busyReportId === rep.id}
                              onClick={() => handleUpdateReportStatus(rep.id, "reviewed")}
                              className={btnSecondaryCls}
                            >
                              Mark Reviewed
                            </button>
                          )}
                          {rep.status !== "resolved" && (
                            <button
                              type="button"
                              disabled={busyReportId === rep.id}
                              onClick={() => handleUpdateReportStatus(rep.id, "resolved")}
                              className={btnSuccessCls}
                            >
                              <CheckCircle2 className="h-3.5 w-3.5" /> Resolve
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                  {filteredReports.length === 0 && (
                    <tr>
                      <td colSpan={5} className="py-10 text-center text-zinc-500">
                        <Flag className="mx-auto mb-2 h-5 w-5 opacity-60" />
                        No safety reports in this filter.
                      </td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          </LuxuryCard>

          {/* Executive Platform Summary KPIs */}
          <LuxuryCard
            title="Executive Platform Summary Report"
            subtitle="Live aggregated KPIs from production Firestore & Cloud Functions"
            action={
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={loadExecutiveAnalytics}
                  disabled={loadingAnalytics}
                  className={btnSecondaryCls}
                >
                  <RefreshCw className={`h-3.5 w-3.5 ${loadingAnalytics ? "animate-spin" : ""}`} /> Refresh KPIs
                </button>
                {analytics && (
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
                )}
              </div>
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
              <div className="flex flex-col items-center py-10 text-center text-xs text-zinc-500">
                <FileBarChart2 className="mb-2 h-6 w-6 opacity-50" />
                Executive KPI metrics appear automatically when Cloud Function `ceoGetExecutiveAnalytics` is deployed.
              </div>
            )}
          </LuxuryCard>
        </div>
      )}
    </div>
  );
}

function DetailRow({ label, value, mono = false }: { label: string; value: string; mono?: boolean }) {
  return (
    <div className="flex items-start justify-between gap-3">
      <span className="shrink-0 text-[11px] text-zinc-400">{label}</span>
      <span
        className={`break-all text-right text-[11px] text-zinc-100 ${
          mono ? "font-mono-num text-[#FFE6A3]" : "font-medium"
        }`}
      >
        {value}
      </span>
    </div>
  );
}

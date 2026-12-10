import { useEffect, useMemo, useState } from "react";
import {
  Trophy,
  Sparkles,
  Plus,
  RotateCcw,
  Save,
  Search,
  CheckCircle2,
  AlertTriangle,
  Car,
  Heart,
  Star,
} from "lucide-react";
import type { LevelConfigRecord } from "../types/admin";
import {
  defaultCharmThresholds,
  defaultWealthThresholds,
  saveLevelConfig,
  subscribeLevelConfig,
} from "../lib/adminService";

function wealthTierBadgeStyle(level: number): { label: string; bg: string; border: string } {
  if (level <= 9) return { label: "LV.1-9 Emerald", bg: "from-lime-500 to-green-600", border: "border-lime-200/80" };
  if (level <= 19) return { label: "LV.10-19 Bronze", bg: "from-orange-400 to-amber-700", border: "border-amber-200/80" };
  if (level <= 29) return { label: "LV.20-29 Gold", bg: "from-amber-400 to-yellow-500", border: "border-yellow-100/80" };
  if (level <= 39) return { label: "LV.30-39 Sunset", bg: "from-orange-500 to-amber-500", border: "border-amber-200/80" };
  if (level <= 49) return { label: "LV.40-49 Aqua", bg: "from-sky-500 to-cyan-500", border: "border-cyan-200/80" };
  if (level <= 59) return { label: "LV.50-59 Cobalt", bg: "from-blue-600 to-indigo-500", border: "border-blue-200/80" };
  if (level <= 69) return { label: "LV.60-69 Amethyst", bg: "from-purple-600 to-fuchsia-500", border: "border-fuchsia-200/80" };
  if (level <= 79) return { label: "LV.70-79 Ruby", bg: "from-rose-700 to-rose-400", border: "border-rose-200/80" };
  if (level <= 89) return { label: "LV.80-89 Solar", bg: "from-amber-500 to-pink-500", border: "border-amber-200/80" };
  if (level <= 109) return { label: "LV.90-109 Imperial", bg: "from-red-700 to-amber-500", border: "border-yellow-300/90" };
  if (level <= 129) return { label: "LV.110-129 Celestial", bg: "from-purple-800 to-pink-500", border: "border-yellow-300/90" };
  return { label: "LV.130+ Sovereign", bg: "from-zinc-900 to-amber-700", border: "border-yellow-300" };
}

function charmTierBadgeStyle(level: number): { label: string; bg: string; border: string } {
  if (level <= 9) return { label: "LV.1-9 Sky", bg: "from-blue-400 to-sky-400", border: "border-sky-100/80" };
  if (level <= 19) return { label: "LV.10-19 Aqua", bg: "from-teal-400 to-cyan-400", border: "border-teal-100/80" };
  if (level <= 29) return { label: "LV.20-29 Orchid", bg: "from-purple-600 to-purple-400", border: "border-purple-200/80" };
  if (level <= 39) return { label: "LV.30-39 Radiance", bg: "from-amber-600 to-orange-400", border: "border-amber-200/80" };
  if (level <= 59) return { label: "LV.40-59 Rose", bg: "from-pink-600 to-rose-500", border: "border-pink-200/80" };
  if (level <= 89) return { label: "LV.60-89 Crimson", bg: "from-rose-700 to-amber-500", border: "border-amber-200/80" };
  return { label: "LV.90+ Diva", bg: "from-fuchsia-700 to-amber-500", border: "border-yellow-300" };
}

type RangeFilter = "all" | "1_30" | "31_60" | "61_100" | "101_plus";

export function LevelManagementPage() {
  const [liveConfig, setLiveConfig] = useState<LevelConfigRecord | null>(null);
  const [activeTab, setActiveTab] = useState<"wealth" | "charm">("wealth");
  const [wealthDraft, setWealthDraft] = useState<number[]>(() => defaultWealthThresholds());
  const [charmDraft, setCharmDraft] = useState<number[]>(() => defaultCharmThresholds());
  const [lv31Min, setLv31Min] = useState<number>(31);
  const [lv54Min, setLv54Min] = useState<number>(54);
  const [rewardsEnabled, setRewardsEnabled] = useState<boolean>(true);
  const [changeNote, setChangeNote] = useState<string>("");
  const [searchQuery, setSearchQuery] = useState<string>("");
  const [rangeFilter, setRangeFilter] = useState<RangeFilter>("1_30");
  const [dirty, setDirty] = useState<boolean>(false);
  const [saving, setSaving] = useState<boolean>(false);
  const [toast, setToast] = useState<{ type: "ok" | "err"; msg: string } | null>(null);

  useEffect(() => {
    const unsub = subscribeLevelConfig(
      (cfg) => {
        setLiveConfig(cfg);
        if (!dirty) {
          setWealthDraft(cfg.wealthThresholds);
          setCharmDraft(cfg.charmThresholds);
          setLv31Min(cfg.vehicleLv31MinLevel);
          setLv54Min(cfg.vehicleLv54MinLevel);
          setRewardsEnabled(cfg.levelRewardsEnabled);
        }
      },
      (err) => setToast({ type: "err", msg: err.message })
    );
    return () => unsub();
  }, [dirty]);

  const activeList = activeTab === "wealth" ? wealthDraft : charmDraft;

  const updateLevelExp = (levelIdx: number, raw: string) => {
    const cleaned = raw.replace(/[^0-9]/g, "");
    const parsed = cleaned ? Math.min(999_999_999_999, Number(cleaned)) : 0;
    setDirty(true);
    if (activeTab === "wealth") {
      setWealthDraft((prev) => {
        const next = [...prev];
        next[levelIdx] = parsed;
        return next;
      });
    } else {
      setCharmDraft((prev) => {
        const next = [...prev];
        next[levelIdx] = parsed;
        return next;
      });
    }
  };

  const handleAddNewLevel = () => {
    const list = activeTab === "wealth" ? wealthDraft : charmDraft;
    if (list.length >= 301) {
      setToast({ type: "err", msg: "Maximum supported level is Lv.300." });
      return;
    }
    const last = list[list.length - 1] || 0;
    const prev = list[list.length - 2] || 0;
    const step = Math.max(100_000, last - prev);
    const nextVal = last + Math.round(step * 1.08);
    setDirty(true);
    if (activeTab === "wealth") {
      setWealthDraft([...list, nextVal]);
    } else {
      setCharmDraft([...list, nextVal]);
    }
    setRangeFilter("101_plus");
    setToast({
      type: "ok",
      msg: `Added ${activeTab === "wealth" ? "Wealth" : "Charm"} Lv.${list.length} (${nextVal.toLocaleString()} EXP). Click Publish to sync live.`,
    });
  };

  const handleResetDefaults = () => {
    setDirty(true);
    if (activeTab === "wealth") {
      setWealthDraft(defaultWealthThresholds());
    } else {
      setCharmDraft(defaultCharmThresholds());
    }
    setToast({ type: "ok", msg: `Reset ${activeTab === "wealth" ? "Wealth" : "Charm"} table to LALA LIVE Lv.0–Lv.150 defaults.` });
  };

  const handlePublish = async () => {
    setSaving(true);
    setToast(null);
    try {
      const nextVer = await saveLevelConfig(
        {
          currentVersion: liveConfig?.version || 1,
          wealthThresholds: wealthDraft,
          charmThresholds: charmDraft,
          vehicleLv31MinLevel: lv31Min,
          vehicleLv54MinLevel: lv54Min,
          levelRewardsEnabled: rewardsEnabled,
        },
        changeNote || `Updated ${activeTab === "wealth" ? "Wealth" : "Charm"} level thresholds`
      );
      setDirty(false);
      setChangeNote("");
      setToast({
        type: "ok",
        msg: `Published Level Config v${nextVer} live to all LALA LIVE Android apps (Wealth Lv.0–${wealthDraft.length - 1}, Charm Lv.0–${charmDraft.length - 1}).`,
      });
    } catch (e) {
      setToast({ type: "err", msg: e instanceof Error ? e.message : "Failed to publish level config." });
    } finally {
      setSaving(false);
    }
  };

  const visibleRows = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    const rows: Array<{ level: number; exp: number; delta: number }> = [];
    for (let lvl = 1; lvl < activeList.length; lvl++) {
      if (q) {
        const matchesLvl = `lv.${lvl}`.includes(q) || String(lvl) === q;
        if (!matchesLvl) continue;
      } else {
        if (rangeFilter === "1_30" && lvl > 30) continue;
        if (rangeFilter === "31_60" && (lvl < 31 || lvl > 60)) continue;
        if (rangeFilter === "61_100" && (lvl < 61 || lvl > 100)) continue;
        if (rangeFilter === "101_plus" && lvl < 101) continue;
      }
      rows.push({
        level: lvl,
        exp: activeList[lvl],
        delta: activeList[lvl] - activeList[lvl - 1],
      });
    }
    return rows;
  }, [activeList, searchQuery, rangeFilter]);

  return (
    <div className="space-y-6">
      {/* Header & KPI Strip */}
      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <div className="rounded-2xl border border-[#F5C451]/25 bg-[#12101A] p-4">
          <div className="flex items-center justify-between text-xs text-zinc-400">
            <span>Wealth Levels</span>
            <Trophy className="h-4 w-4 text-[#F5C451]" />
          </div>
          <div className="mt-2 font-mono-num text-2xl font-extrabold text-[#FFE6A3]">
            Lv.0 – Lv.{wealthDraft.length - 1}
          </div>
          <div className="mt-1 text-[11px] text-zinc-400">Regular gift: 1 coin = 1 EXP • Lucky: 100 coins = 1 EXP</div>
        </div>

        <div className="rounded-2xl border border-fuchsia-500/25 bg-[#12101A] p-4">
          <div className="flex items-center justify-between text-xs text-zinc-400">
            <span>Charm Levels</span>
            <Heart className="h-4 w-4 text-fuchsia-400" />
          </div>
          <div className="mt-2 font-mono-num text-2xl font-extrabold text-fuchsia-200">
            Lv.0 – Lv.{charmDraft.length - 1}
          </div>
          <div className="mt-1 text-[11px] text-zinc-400">1 Gem received = 1 Charm EXP • Auto-synced on gifts</div>
        </div>

        <div className="rounded-2xl border border-sky-500/25 bg-[#12101A] p-4">
          <div className="flex items-center justify-between text-xs text-zinc-400">
            <span>Exclusive 3D Vehicles</span>
            <Car className="h-4 w-4 text-sky-400" />
          </div>
          <div className="mt-2 font-mono-num text-xl font-extrabold text-sky-200">
            Lv.{lv31Min} Moto • Lv.{lv54Min} Car
          </div>
          <div className="mt-1 text-[11px] text-zinc-400">Auto-triggered when entering any Live or Party room</div>
        </div>

        <div className="rounded-2xl border border-emerald-500/25 bg-[#12101A] p-4">
          <div className="flex items-center justify-between text-xs text-zinc-400">
            <span>Published Version</span>
            <Sparkles className="h-4 w-4 text-emerald-400" />
          </div>
          <div className="mt-2 font-mono-num text-2xl font-extrabold text-emerald-300">
            v{liveConfig?.version || 1}
          </div>
          <div className="mt-1 truncate text-[11px] text-zinc-400">
            {dirty ? "Unsaved CEO changes pending" : liveConfig?.changeNote || "Live synced to Android"}
          </div>
        </div>
      </div>

      {/* Feedback Banner */}
      {toast && (
        <div
          className={`flex items-center gap-3 rounded-xl border px-4 py-3 text-xs font-semibold ${
            toast.type === "ok"
              ? "border-emerald-500/40 bg-emerald-500/12 text-emerald-200"
              : "border-rose-500/40 bg-rose-500/12 text-rose-200"
          }`}
        >
          {toast.type === "ok" ? <CheckCircle2 className="h-4 w-4 shrink-0" /> : <AlertTriangle className="h-4 w-4 shrink-0" />}
          <span>{toast.msg}</span>
        </div>
      )}

      {/* Vehicle & Global Settings Card */}
      <div className="rounded-2xl border border-[#F5C451]/20 bg-[#12101A] p-5">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <div>
            <h2 className="text-sm font-bold text-[#FFE6A3]">3D Exclusive Vehicle Unlock Levels & Global Publish</h2>
            <p className="mt-0.5 text-xs text-zinc-400">
              Control when Golden Motorcycle and Blue Supercar unlock automatically on Live & Party room entry.
            </p>
          </div>
          <label className="inline-flex cursor-pointer items-center gap-2 rounded-xl border border-white/10 bg-black/30 px-3 py-2 text-xs font-semibold text-zinc-200">
            <input
              type="checkbox"
              checked={rewardsEnabled}
              onChange={(e) => {
                setRewardsEnabled(e.target.checked);
                setDirty(true);
              }}
              className="h-4 w-4 accent-[#F5C451]"
            />
            Level Privileges & Rocket Upgrade Enabled
          </label>
        </div>

        <div className="mt-4 grid gap-4 md:grid-cols-4">
          <div>
            <label className="mb-1 block text-[11px] font-semibold text-zinc-400">Golden Motorcycle Min Level</label>
            <input
              type="number"
              min={1}
              max={299}
              value={lv31Min}
              onChange={(e) => {
                setLv31Min(Math.max(1, Number(e.target.value) || 31));
                setDirty(true);
              }}
              className="w-full rounded-xl border border-white/12 bg-black/40 px-3 py-2 font-mono-num text-sm font-bold text-[#FFE6A3] outline-none focus:border-[#F5C451]"
            />
          </div>
          <div>
            <label className="mb-1 block text-[11px] font-semibold text-zinc-400">Blue Supercar Min Level</label>
            <input
              type="number"
              min={2}
              max={300}
              value={lv54Min}
              onChange={(e) => {
                setLv54Min(Math.max(2, Number(e.target.value) || 54));
                setDirty(true);
              }}
              className="w-full rounded-xl border border-white/12 bg-black/40 px-3 py-2 font-mono-num text-sm font-bold text-sky-300 outline-none focus:border-sky-400"
            />
          </div>
          <div className="md:col-span-2">
            <label className="mb-1 block text-[11px] font-semibold text-zinc-400">CEO Release Note</label>
            <div className="flex gap-2">
              <input
                type="text"
                value={changeNote}
                onChange={(e) => setChangeNote(e.target.value)}
                placeholder="e.g. Adjusted Lv.10–Lv.50 thresholds & added Lv.151"
                className="flex-1 rounded-xl border border-white/12 bg-black/40 px-3 py-2 text-xs text-zinc-100 outline-none focus:border-[#F5C451]"
              />
              <button
                type="button"
                disabled={saving}
                onClick={handlePublish}
                className="inline-flex items-center gap-2 rounded-xl bg-gradient-to-r from-[#F5C451] to-[#D97706] px-4 py-2 text-xs font-extrabold text-black shadow-lg transition hover:brightness-110 disabled:opacity-50"
              >
                <Save className="h-4 w-4" />
                {saving ? "Publishing..." : "Save & Publish"}
              </button>
            </div>
          </div>
        </div>
      </div>

      {/* Main Thresholds Editor */}
      <div className="rounded-2xl border border-white/10 bg-[#12101A] p-5">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-white/8 pb-4">
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => setActiveTab("wealth")}
              className={`inline-flex items-center gap-2 rounded-xl px-4 py-2 text-xs font-bold transition ${
                activeTab === "wealth"
                  ? "bg-gradient-to-r from-[#F5C451] to-[#D97706] text-black"
                  : "border border-white/10 bg-black/30 text-zinc-300 hover:bg-white/5"
              }`}
            >
              <Star className="h-3.5 w-3.5" />
              Wealth Level Table (Lv.0–{wealthDraft.length - 1})
            </button>
            <button
              type="button"
              onClick={() => setActiveTab("charm")}
              className={`inline-flex items-center gap-2 rounded-xl px-4 py-2 text-xs font-bold transition ${
                activeTab === "charm"
                  ? "bg-gradient-to-r from-fuchsia-500 to-purple-600 text-white"
                  : "border border-white/10 bg-black/30 text-zinc-300 hover:bg-white/5"
              }`}
            >
              <Heart className="h-3.5 w-3.5" />
              Charm Level Table (Lv.0–{charmDraft.length - 1})
            </button>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={handleAddNewLevel}
              className="inline-flex items-center gap-1.5 rounded-xl border border-emerald-500/40 bg-emerald-500/15 px-3.5 py-2 text-xs font-bold text-emerald-200 transition hover:bg-emerald-500/25"
            >
              <Plus className="h-4 w-4" /> Add Lv.{activeList.length}
            </button>
            <button
              type="button"
              onClick={handleResetDefaults}
              className="inline-flex items-center gap-1.5 rounded-xl border border-white/12 bg-black/30 px-3 py-2 text-xs font-semibold text-zinc-300 transition hover:border-amber-400/40 hover:text-amber-200"
            >
              <RotateCcw className="h-3.5 w-3.5" /> Reset Defaults
            </button>
          </div>
        </div>

        {/* Filter Bar */}
        <div className="mt-4 flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap gap-1.5">
            {(
              [
                ["1_30", "Lv.1–30"],
                ["31_60", "Lv.31–60"],
                ["61_100", "Lv.61–100"],
                ["101_plus", `Lv.101–${activeList.length - 1}`],
                ["all", "All Levels"],
              ] as Array<[RangeFilter, string]>
            ).map(([key, label]) => (
              <button
                key={key}
                type="button"
                onClick={() => setRangeFilter(key)}
                className={`rounded-lg px-3 py-1.5 text-xs font-semibold transition ${
                  rangeFilter === key
                    ? "bg-[#F5C451]/20 text-[#FFE6A3] border border-[#F5C451]/45"
                    : "border border-white/8 bg-black/25 text-zinc-400 hover:text-zinc-200"
                }`}
              >
                {label}
              </button>
            ))}
          </div>

          <div className="relative w-full sm:w-60">
            <Search className="pointer-events-none absolute left-3 top-2.5 h-3.5 w-3.5 text-zinc-500" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Jump to level (e.g. 63)..."
              className="w-full rounded-xl border border-white/10 bg-black/35 py-2 pl-8 pr-3 text-xs text-zinc-100 outline-none focus:border-[#F5C451]"
            />
          </div>
        </div>

        {/* Table */}
        <div className="mt-4 overflow-x-auto rounded-xl border border-white/8">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-white/8 bg-black/40 text-[11px] uppercase tracking-wider text-zinc-400">
              <tr>
                <th className="px-4 py-3">Level</th>
                <th className="px-4 py-3">Unified Badge Preview</th>
                <th className="px-4 py-3">Tier Group</th>
                <th className="px-4 py-3">
                  Required Cumulative {activeTab === "wealth" ? "Coins / EXP" : "Gems / EXP"}
                </th>
                <th className="px-4 py-3">Step from Prev</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/6">
              {visibleRows.map((row) => {
                const style =
                  activeTab === "wealth"
                    ? wealthTierBadgeStyle(row.level)
                    : charmTierBadgeStyle(row.level);
                const invalid = row.delta <= 0;
                return (
                  <tr key={row.level} className="hover:bg-white/[0.02]">
                    <td className="px-4 py-2.5 font-mono-num font-extrabold text-zinc-100">
                      Lv.{row.level}
                      {activeTab === "wealth" && row.level === lv31Min && (
                        <span className="ml-2 rounded-full bg-amber-500/20 px-2 py-0.5 text-[10px] font-bold text-amber-300">
                          Moto
                        </span>
                      )}
                      {activeTab === "wealth" && row.level === lv54Min && (
                        <span className="ml-2 rounded-full bg-sky-500/20 px-2 py-0.5 text-[10px] font-bold text-sky-300">
                          Supercar
                        </span>
                      )}
                    </td>
                    <td className="px-4 py-2.5">
                      <span
                        className={`inline-flex items-center gap-1 rounded-full border bg-gradient-to-r px-2.5 py-0.5 text-[11px] font-extrabold text-white shadow-sm ${style.bg} ${style.border}`}
                      >
                        {activeTab === "wealth" ? (
                          <Star className="h-3 w-3 fill-white text-white" />
                        ) : (
                          <Heart className="h-3 w-3 fill-white text-white" />
                        )}
                        {row.level}
                      </span>
                    </td>
                    <td className="px-4 py-2.5 text-zinc-400">{style.label}</td>
                    <td className="px-4 py-2.5">
                      <input
                        type="text"
                        inputMode="numeric"
                        value={String(row.exp)}
                        onChange={(e) => updateLevelExp(row.level, e.target.value)}
                        className={`w-48 rounded-lg border bg-black/50 px-3 py-1.5 font-mono-num text-xs font-bold outline-none ${
                          invalid
                            ? "border-rose-500 text-rose-300"
                            : "border-white/12 text-[#FFE6A3] focus:border-[#F5C451]"
                        }`}
                      />
                    </td>
                    <td className="px-4 py-2.5 font-mono-num text-zinc-400">
                      {invalid ? (
                        <span className="font-bold text-rose-400">Must be &gt; Lv.{row.level - 1}</span>
                      ) : (
                        `+${row.delta.toLocaleString()}`
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}

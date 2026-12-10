import { useEffect, useMemo, useState } from "react";
import {
  collection,
  doc,
  limit,
  onSnapshot,
  orderBy,
  query,
  serverTimestamp,
  writeBatch,
} from "firebase/firestore";
import {
  CheckCircle2,
  Coins,
  Dices,
  History,
  Save,
  ShieldCheck,
  Sparkles,
  Trophy,
  Users,
  Wrench,
} from "lucide-react";
import { getFirebaseServices } from "../lib/firebase";
import type { AdminAuthState } from "../hooks/useAdminAuth";

interface FruitSlotConfig {
  id: string;
  name: string;
  emoji: string;
  imageUrl: string;
  gridRow: number;
  gridCol: number;
  payoutMultiplier: number;
  returnRatePercent: number;
  usePercentReturn: boolean;
  winProbabilityWeight: number;
  maxBetPerRound: number;
  enabled: boolean;
}

interface FruitRollerConfig {
  enabled: boolean;
  bettingEnabled: boolean;
  maintenanceMode: boolean;
  maintenanceMessage: string;
  stagingTestMode: boolean;
  initialTestCoins: number;
  minBet: number;
  maxBet: number;
  availableChips: number[];
  roundDurationSeconds: number;
  spinDurationSeconds: number;
  resultDurationSeconds: number;
  maxPayoutPerRound: number;
  dailyUserBetLimit: number;
  dailyUserPayoutLimit: number;
  bigLuckWeight: number;
  superLuckWeight: number;
  economyMode: string;
  targetWinRatePercent: number;
  smallBetThreshold: number;
  midBetThreshold: number;
  smallBetPayoutCap: number;
  midBetPayoutCap: number;
  highBetPayoutCap: number;
  highBetRiskControlEnabled: boolean;
  fruits: FruitSlotConfig[];
  configVersion: number;
  updatedByName: string;
}

interface RoundRecord {
  roundId: string;
  roundNumber: number;
  specialMode: string;
  winningFruitIds: string[];
  totalTableBetCoins: number;
  activePlayersCount: number;
  auditHash: string;
  stagingTestMode: boolean;
}

interface BetRecord {
  betId: string;
  roundId: string;
  uid: string;
  lalaId: string;
  displayName: string;
  fruitName: string;
  amount: number;
  effectiveMultiplier: number;
  createdAtMillis: number;
}

interface RankRecord {
  uid: string;
  lalaId: string;
  displayName: string;
  totalWonCoins: number;
  totalBetCoins: number;
  roundsPlayed: number;
  roundsWon: number;
}

interface AuditRecord {
  logId: string;
  actorName: string;
  summary: string;
  configVersion: number;
  createdAtMillis: number;
}

const DEFAULT_FRUITS: FruitSlotConfig[] = [
  { id: "bell", name: "Golden Bell", emoji: "🔔", imageUrl: "", gridRow: 0, gridCol: 0, payoutMultiplier: 25, returnRatePercent: 2500, usePercentReturn: false, winProbabilityWeight: 3.6, maxBetPerRound: 500000, enabled: true },
  { id: "banana", name: "Banana", emoji: "🍌", imageUrl: "", gridRow: 0, gridCol: 1, payoutMultiplier: 4, returnRatePercent: 400, usePercentReturn: false, winProbabilityWeight: 18, maxBetPerRound: 2000000, enabled: true },
  { id: "apple", name: "Apple", emoji: "🍎", imageUrl: "", gridRow: 0, gridCol: 2, payoutMultiplier: 4, returnRatePercent: 400, usePercentReturn: false, winProbabilityWeight: 18, maxBetPerRound: 2000000, enabled: true },
  { id: "peach", name: "Peach", emoji: "🍑", imageUrl: "", gridRow: 0, gridCol: 3, payoutMultiplier: 4, returnRatePercent: 400, usePercentReturn: false, winProbabilityWeight: 18, maxBetPerRound: 2000000, enabled: true },
  { id: "clown", name: "Royal Wild", emoji: "🤡", imageUrl: "", gridRow: 1, gridCol: 0, payoutMultiplier: 50, returnRatePercent: 5000, usePercentReturn: false, winProbabilityWeight: 1.6, maxBetPerRound: 250000, enabled: true },
  { id: "watermelon", name: "Watermelon", emoji: "🍉", imageUrl: "", gridRow: 1, gridCol: 1, payoutMultiplier: 4, returnRatePercent: 400, usePercentReturn: false, winProbabilityWeight: 18, maxBetPerRound: 2000000, enabled: true },
  { id: "orange", name: "Orange", emoji: "🍊", imageUrl: "", gridRow: 1, gridCol: 2, payoutMultiplier: 15, returnRatePercent: 1500, usePercentReturn: false, winProbabilityWeight: 5.6, maxBetPerRound: 750000, enabled: true },
  { id: "grapes", name: "Grapes", emoji: "🍇", imageUrl: "", gridRow: 1, gridCol: 3, payoutMultiplier: 8, returnRatePercent: 800, usePercentReturn: false, winProbabilityWeight: 10.2, maxBetPerRound: 1000000, enabled: true },
];

const DEFAULT_CONFIG: FruitRollerConfig = {
  enabled: true,
  bettingEnabled: true,
  maintenanceMode: false,
  maintenanceMessage: "Fruit Roller is undergoing scheduled maintenance. Please check back shortly.",
  stagingTestMode: false,
  initialTestCoins: 50000,
  minBet: 100,
  maxBet: 1000000,
  availableChips: [100, 1000, 5000, 10000, 100000],
  roundDurationSeconds: 15,
  spinDurationSeconds: 6,
  resultDurationSeconds: 4,
  maxPayoutPerRound: 50000000,
  dailyUserBetLimit: 20000000,
  dailyUserPayoutLimit: 100000000,
  bigLuckWeight: 4.5,
  superLuckWeight: 2.5,
  economyMode: "BALANCED",
  targetWinRatePercent: 45,
  smallBetThreshold: 1000,
  midBetThreshold: 10000,
  smallBetPayoutCap: 100000,
  midBetPayoutCap: 1500000,
  highBetPayoutCap: 15000000,
  highBetRiskControlEnabled: true,
  fruits: DEFAULT_FRUITS,
  configVersion: 1,
  updatedByName: "System",
};

const ECONOMY_PRESETS = [
  { id: "BALANCED", label: "Balanced", desc: "Balanced house margin & player win rate", defaultWin: 45, low: 1.0, mid: 1.0, high: 1.0, big: 4.5, sup: 2.5, sCap: 100000, mCap: 1500000, hCap: 15000000 },
  { id: "MID_TIER_FOCUS", label: "Mid-Tier Win", desc: "Boosts x4–x15 hits & protects mid-bet payouts", defaultWin: 48, low: 1.08, mid: 1.38, high: 0.68, big: 5.2, sup: 2.8, sCap: 80000, mCap: 2500000, hCap: 8000000 },
  { id: "HIGH_HOUSE_RESERVE", label: "High Reserve", desc: "Stronger house margin & tighter high-bet caps", defaultWin: 30, low: 0.85, mid: 0.9, high: 0.55, big: 2.0, sup: 1.0, sCap: 50000, mCap: 1000000, hCap: 5000000 },
  { id: "PROMO_BOOST", label: "Event Boost", desc: "Higher win frequency & BIG/SUPER LUCK hits", defaultWin: 60, low: 1.2, mid: 1.25, high: 1.15, big: 7.5, sup: 4.5, sCap: 200000, mCap: 3000000, hCap: 25000000 },
];

export function FruitRollerAdminPage({ auth }: { auth: AdminAuthState }) {
  const [config, setConfig] = useState<FruitRollerConfig>(DEFAULT_CONFIG);
  const [chipsInput, setChipsInput] = useState("100, 1000, 5000, 10000, 100000");
  const [rounds, setRounds] = useState<RoundRecord[]>([]);
  const [recentBets, setRecentBets] = useState<BetRecord[]>([]);
  const [leaderboard, setLeaderboard] = useState<RankRecord[]>([]);
  const [auditLogs, setAuditLogs] = useState<AuditRecord[]>([]);
  const [activePlayersCount, setActivePlayersCount] = useState(0);
  const [saving, setSaving] = useState(false);
  const [banner, setBanner] = useState<{ ok: boolean; text: string } | null>(null);

  useEffect(() => {
    const { db } = getFirebaseServices();
    const unsubCfg = onSnapshot(doc(db, "fruitRollerConfig", "default"), (snap) => {
      if (!snap.exists()) return;
      const d = snap.data() as Partial<FruitRollerConfig>;
      const merged: FruitRollerConfig = {
        ...DEFAULT_CONFIG,
        ...d,
        fruits: Array.isArray(d.fruits) && d.fruits.length > 0 ? d.fruits : DEFAULT_FRUITS,
        availableChips: Array.isArray(d.availableChips) && d.availableChips.length > 0 ? d.availableChips : DEFAULT_CONFIG.availableChips,
      };
      setConfig(merged);
      setChipsInput(merged.availableChips.join(", "));
    });
    const unsubRounds = onSnapshot(
      query(collection(db, "fruitRollerRounds"), orderBy("roundNumber", "desc"), limit(20)),
      (snap) => setRounds(snap.docs.map((docSnap) => docSnap.data() as RoundRecord))
    );
    const unsubBets = onSnapshot(
      query(collection(db, "fruitRollerBets"), orderBy("createdAtMillis", "desc"), limit(30)),
      (snap) => setRecentBets(snap.docs.map((docSnap) => docSnap.data() as BetRecord))
    );
    const unsubRank = onSnapshot(
      query(collection(db, "fruitRollerLeaderboard"), orderBy("totalWonCoins", "desc"), limit(15)),
      (snap) => setLeaderboard(snap.docs.map((docSnap) => docSnap.data() as RankRecord))
    );
    const unsubPlayers = onSnapshot(
      query(collection(db, "fruitRollerPlayers"), orderBy("lastActiveAtMillis", "desc"), limit(100)),
      (snap) => {
        const cutoff = Date.now() - 120_000;
        const active = snap.docs.filter((d) => Number(d.data().lastActiveAtMillis || 0) >= cutoff).length;
        setActivePlayersCount(active);
      }
    );
    const unsubAudit = onSnapshot(
      query(collection(db, "fruitRollerAuditLogs"), orderBy("createdAtMillis", "desc"), limit(20)),
      (snap) => setAuditLogs(snap.docs.map((docSnap) => docSnap.data() as AuditRecord))
    );
    return () => {
      unsubCfg();
      unsubRounds();
      unsubBets();
      unsubRank();
      unsubPlayers();
      unsubAudit();
    };
  }, []);

  const totalWeight = useMemo(() => {
    const fSum = config.fruits.filter((f) => f.enabled).reduce((acc, f) => acc + Math.max(0, Number(f.winProbabilityWeight || 0)), 0);
    return fSum + Math.max(0, Number(config.bigLuckWeight || 0)) + Math.max(0, Number(config.superLuckWeight || 0));
  }, [config]);

  const totalBetVolume = useMemo(
    () => leaderboard.reduce((acc, r) => acc + Number(r.totalBetCoins || 0), 0),
    [leaderboard]
  );
  const totalRewardVolume = useMemo(
    () => leaderboard.reduce((acc, r) => acc + Number(r.totalWonCoins || 0), 0),
    [leaderboard]
  );

  const handleSave = async () => {
    setSaving(true);
    setBanner(null);
    try {
      const { db } = getFirebaseServices();
      const parsedChips = chipsInput
        .split(",")
        .map((s) => Number(s.trim()))
        .filter((n) => Number.isFinite(n) && n > 0);
      const nextVersion = Number(config.configVersion || 1) + 1;
      const now = Date.now();
      const logId = `fr_audit_${now}`;
      const actorUid = auth.user?.uid || "ceo";
      const actorName = auth.user?.displayName || auth.user?.email || "CEO Admin";

      const payload: FruitRollerConfig = {
        ...config,
        minBet: Math.max(1, Number(config.minBet || 100)),
        maxBet: Math.max(Number(config.minBet || 100), Number(config.maxBet || 100000)),
        roundDurationSeconds: Math.min(60, Math.max(10, Number(config.roundDurationSeconds || 15))),
        availableChips: parsedChips.length > 0 ? Array.from(new Set(parsedChips)).sort((a, b) => a - b) : DEFAULT_CONFIG.availableChips,
        configVersion: nextVersion,
        updatedByName: actorName,
      };

      const batch = writeBatch(db);
      batch.set(
        doc(db, "fruitRollerConfig", "default"),
        { ...payload, updatedByUid: actorUid, updatedAt: serverTimestamp() },
        { merge: true }
      );
      batch.set(doc(db, "fruitRollerAuditLogs", logId), {
        logId,
        actorUid,
        actorName,
        action: "UPDATE_FRUIT_ROLLER_CONFIG",
        summary: `Published v${nextVersion} (enabled=${payload.enabled}, betting=${payload.bettingEnabled}, maintenance=${payload.maintenanceMode}, staging=${payload.stagingTestMode}, timer=${payload.roundDurationSeconds}s)`,
        configVersion: nextVersion,
        createdAtMillis: now,
        createdAt: serverTimestamp(),
      });
      await batch.commit();
      setBanner({ ok: true, text: `Configuration v${nextVersion} published live to all players!` });
    } catch (e: unknown) {
      setBanner({ ok: false, text: e instanceof Error ? e.message : "Failed to save configuration." });
    } finally {
      setSaving(false);
    }
  };

  const updateFruit = (index: number, patch: Partial<FruitSlotConfig>) => {
    setConfig((prev) => ({
      ...prev,
      fruits: prev.fruits.map((f, i) => (i === index ? { ...f, ...patch } : f)),
    }));
  };

  const applyEconomyProfile = (modeId: string, winRatePct: number) => {
    const preset = ECONOMY_PRESETS.find((p) => p.id === modeId) || ECONOMY_PRESETS[0];
    const clampedWin = Math.min(80, Math.max(15, winRatePct));
    const winFactor = Math.min(1.75, Math.max(0.45, clampedWin / 45));
    const defaultsById = Object.fromEntries(DEFAULT_FRUITS.map((f) => [f.id, f]));
    setConfig((prev) => ({
      ...prev,
      economyMode: preset.id,
      targetWinRatePercent: Math.round(clampedWin * 10) / 10,
      bigLuckWeight: Math.round(Math.min(16, Math.max(0.5, preset.big * winFactor)) * 10) / 10,
      superLuckWeight: Math.round(Math.min(10, Math.max(0.2, preset.sup * winFactor)) * 10) / 10,
      smallBetPayoutCap: preset.sCap,
      midBetPayoutCap: preset.mCap,
      highBetPayoutCap: preset.hCap,
      fruits: prev.fruits.map((slot) => {
        const baseW = defaultsById[slot.id]?.winProbabilityWeight ?? slot.winProbabilityWeight;
        const mult = slot.usePercentReturn ? slot.returnRatePercent / 100 : slot.payoutMultiplier;
        const factor = mult <= 5 ? preset.low * winFactor : mult <= 16 ? preset.mid : preset.high;
        return {
          ...slot,
          winProbabilityWeight: Math.round(Math.min(40, Math.max(0.4, baseW * factor)) * 10) / 10,
        };
      }),
    }));
  };

  return (
    <div className="space-y-6">
      {/* Header & Provably Fair Guarantee */}
      <div className="flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-[#F5C451]/30 bg-gradient-to-r from-[#1A1226] via-[#151020] to-[#1D1510] p-5">
        <div className="flex items-center gap-3">
          <div className="flex h-12 w-12 items-center justify-center rounded-xl border border-[#F5C451]/45 bg-[#F5C451]/15">
            <Dices className="h-6 w-6 text-[#F5C451]" />
          </div>
          <div>
            <h1 className="text-xl font-extrabold text-white">FRUIT ROLLER — Live Multiplayer Control</h1>
            <p className="text-xs text-zinc-400">
              Real-time game switches, approved multipliers, return percentages, betting limits, staging test mode & audit trail (v{config.configVersion})
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={handleSave}
          disabled={saving}
          className="flex items-center gap-2 rounded-xl bg-gradient-to-r from-[#F5C451] to-[#D99B26] px-5 py-2.5 text-xs font-extrabold text-black shadow-lg hover:brightness-110 disabled:opacity-60"
        >
          <Save className="h-4 w-4" />
          {saving ? "Publishing..." : "Publish Live Config"}
        </button>
      </div>

      {/* Fairness Lock Notice */}
      <div className="flex items-center gap-3 rounded-xl border border-emerald-500/35 bg-emerald-500/10 px-4 py-3 text-xs text-emerald-200">
        <ShieldCheck className="h-5 w-5 shrink-0 text-emerald-400" />
        <span>
          <strong>Fairness Lock Active:</strong> Outcomes use an immutable, deterministic SHA-256 weighted engine sealed at round close.
          No admin control exists to rig outcomes, force wins/losses, or alter an active or completed round.
        </span>
      </div>

      {banner && (
        <div className={`flex items-center gap-2 rounded-xl border px-4 py-3 text-xs font-semibold ${banner.ok ? "border-emerald-500/40 bg-emerald-500/15 text-emerald-200" : "border-rose-500/40 bg-rose-500/15 text-rose-200"}`}>
          <CheckCircle2 className="h-4 w-4" />
          {banner.text}
        </div>
      )}

      {/* Live KPI Cards */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-4">
        <KpiCard icon={<Users className="h-4 w-4 text-sky-400" />} label="Active Players Now" value={String(activePlayersCount)} />
        <KpiCard icon={<Coins className="h-4 w-4 text-[#F5C451]" />} label="Total Bet Volume" value={totalBetVolume.toLocaleString()} />
        <KpiCard icon={<Trophy className="h-4 w-4 text-emerald-400" />} label="Total Rewards Paid" value={totalRewardVolume.toLocaleString()} />
        <KpiCard icon={<Sparkles className="h-4 w-4 text-purple-400" />} label="Round Mode" value={config.stagingTestMode ? "STAGING TEST COINS" : "LIVE WALLET COINS"} />
      </div>

      {/* Global Switches & Limits */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <div className="rounded-2xl border border-white/10 bg-[#14111B] p-5 space-y-4">
          <div className="flex items-center gap-2 text-sm font-bold text-[#F5C451]">
            <Wrench className="h-4 w-4" /> Lifecycle & Staging Controls
          </div>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <ToggleCard label="Game Enabled" desc="Show and allow entering Fruit Roller" checked={config.enabled} onChange={(v) => setConfig({ ...config, enabled: v })} />
            <ToggleCard label="Betting Enabled" desc="Allow placing bets during 15s timer" checked={config.bettingEnabled} onChange={(v) => setConfig({ ...config, bettingEnabled: v })} />
            <ToggleCard label="Maintenance Mode" desc="Pause play and display notice" checked={config.maintenanceMode} onChange={(v) => setConfig({ ...config, maintenanceMode: v })} />
            <ToggleCard label="Test / Staging Mode" desc="Use isolated test coins for QA" checked={config.stagingTestMode} onChange={(v) => setConfig({ ...config, stagingTestMode: v })} />
          </div>
          <div>
            <label className="text-[11px] font-semibold text-zinc-400">Maintenance Message</label>
            <input
              type="text"
              value={config.maintenanceMessage}
              onChange={(e) => setConfig({ ...config, maintenanceMessage: e.target.value })}
              className="mt-1 w-full rounded-xl border border-white/10 bg-[#0B0910] px-3 py-2 text-xs text-white"
            />
          </div>
        </div>

        <div className="rounded-2xl border border-white/10 bg-[#14111B] p-5 space-y-4">
          <div className="flex items-center gap-2 text-sm font-bold text-[#F5C451]">
            <Coins className="h-4 w-4" /> Betting Limits, Chips & Round Timing
          </div>
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
            <NumField label="Min Bet" value={config.minBet} onChange={(v) => setConfig({ ...config, minBet: v })} />
            <NumField label="Max Single Bet" value={config.maxBet} onChange={(v) => setConfig({ ...config, maxBet: v })} />
            <NumField label="Round Timer (s)" value={config.roundDurationSeconds} onChange={(v) => setConfig({ ...config, roundDurationSeconds: v })} />
            <NumField label="Max Payout / Round" value={config.maxPayoutPerRound} onChange={(v) => setConfig({ ...config, maxPayoutPerRound: v })} />
            <NumField label="Daily User Bet Limit" value={config.dailyUserBetLimit} onChange={(v) => setConfig({ ...config, dailyUserBetLimit: v })} />
            <NumField label="Initial Test Coins" value={config.initialTestCoins} onChange={(v) => setConfig({ ...config, initialTestCoins: v })} />
            <NumField label="BIG LUCK Weight" value={config.bigLuckWeight} step={0.5} onChange={(v) => setConfig({ ...config, bigLuckWeight: v })} />
            <NumField label="SUPER LUCK Weight" value={config.superLuckWeight} step={0.5} onChange={(v) => setConfig({ ...config, superLuckWeight: v })} />
          </div>
          <div>
            <label className="text-[11px] font-semibold text-zinc-400">Available Betting Chips (comma-separated)</label>
            <input
              type="text"
              value={chipsInput}
              onChange={(e) => setChipsInput(e.target.value)}
              className="mt-1 w-full rounded-xl border border-white/10 bg-[#0B0910] px-3 py-2 text-xs text-white"
            />
          </div>
        </div>
      </div>

      {/* Economy Win % / Loss % & Bet-Tier Risk Control Card */}
      <div className="rounded-2xl border border-[#F5C451]/30 bg-[#14111B] p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h2 className="text-sm font-bold text-[#F5C451]">Economy Balance: Win % / House Loss % & Small / Mid / High Bet Tiers</h2>
            <p className="text-[11px] text-zinc-400">
              Transparently configures fruit hit weights, BIG/SUPER LUCK frequency, and tier-based payout caps across upcoming rounds.
            </p>
          </div>
          <div className="flex items-center gap-2 text-xs font-extrabold">
            <span className="rounded-lg border border-emerald-500/40 bg-emerald-500/15 px-3 py-1 text-emerald-300">
              Win {Math.round(config.targetWinRatePercent)}%
            </span>
            <span className="rounded-lg border border-rose-500/40 bg-rose-500/15 px-3 py-1 text-rose-300">
              House Margin {Math.round(100 - config.targetWinRatePercent)}%
            </span>
          </div>
        </div>

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-4">
          {ECONOMY_PRESETS.map((preset) => {
            const active = config.economyMode === preset.id;
            return (
              <button
                key={preset.id}
                type="button"
                onClick={() => applyEconomyProfile(preset.id, preset.defaultWin)}
                className={`rounded-xl border p-3 text-left transition ${active ? "border-[#F5C451] bg-[#F5C451]/15" : "border-white/10 bg-[#0B0910] hover:border-white/25"}`}
              >
                <div className={`text-xs font-extrabold ${active ? "text-[#F5C451]" : "text-white"}`}>{preset.label}</div>
                <div className="mt-1 text-[10px] text-zinc-400">{preset.desc}</div>
              </button>
            );
          })}
        </div>

        <div>
          <label className="flex justify-between text-[11px] font-semibold text-zinc-300">
            <span>Target Win Rate % ({Math.round(config.targetWinRatePercent)}%)</span>
            <span>House Loss Margin ({Math.round(100 - config.targetWinRatePercent)}%)</span>
          </label>
          <input
            type="range"
            min={15}
            max={80}
            value={Math.round(config.targetWinRatePercent)}
            onChange={(e) => applyEconomyProfile(config.economyMode, Number(e.target.value))}
            className="mt-1.5 w-full accent-[#F5C451]"
          />
        </div>

        <div className="grid grid-cols-2 gap-3 sm:grid-cols-6 items-end">
          <div className="col-span-2 sm:col-span-1">
            <ToggleCard
              label="Tier Caps"
              desc="Enforce tier limits"
              checked={config.highBetRiskControlEnabled}
              onChange={(v) => setConfig({ ...config, highBetRiskControlEnabled: v })}
            />
          </div>
          <NumField label="Small Bet <=" value={config.smallBetThreshold} onChange={(v) => setConfig({ ...config, smallBetThreshold: v })} />
          <NumField label="Mid Bet <=" value={config.midBetThreshold} onChange={(v) => setConfig({ ...config, midBetThreshold: v })} />
          <NumField label="Small Payout Cap" value={config.smallBetPayoutCap} onChange={(v) => setConfig({ ...config, smallBetPayoutCap: v })} />
          <NumField label="Mid Payout Cap" value={config.midBetPayoutCap} onChange={(v) => setConfig({ ...config, midBetPayoutCap: v })} />
          <NumField label="High Payout Cap" value={config.highBetPayoutCap} onChange={(v) => setConfig({ ...config, highBetPayoutCap: v })} />
        </div>
      </div>

      {/* 8 Fruit Betting Areas Configuration Table */}
      <div className="rounded-2xl border border-white/10 bg-[#14111B] p-5 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h2 className="text-sm font-bold text-[#F5C451]">Fruit Betting Areas — Transparent Probability & Payout Matrix</h2>
            <p className="text-[11px] text-zinc-400">
              Clearly separates Winning Probability %, Payout Multiplier (x), Return Rate (%), Net Profit, and Total Return per 100 coins bet.
            </p>
          </div>
          <span className="rounded-lg border border-white/10 bg-[#0B0910] px-3 py-1 text-[11px] text-zinc-300">
            Total Weight Pool: <strong>{totalWeight.toFixed(1)}</strong>
          </span>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full min-w-[820px] text-left text-xs">
            <thead className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
              <tr>
                <th className="py-2 pr-3">Fruit</th>
                <th className="py-2 pr-3">Image URL (Optional)</th>
                <th className="py-2 pr-3">Mode</th>
                <th className="py-2 pr-3">Multiplier (x)</th>
                <th className="py-2 pr-3">Return %</th>
                <th className="py-2 pr-3">Prob Weight</th>
                <th className="py-2 pr-3">Win Prob %</th>
                <th className="py-2 pr-3">100 Bet → Return (+Profit)</th>
                <th className="py-2">Area Max Bet</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-white/5">
              {config.fruits.map((slot, idx) => {
                const effMult = slot.usePercentReturn ? Math.max(1, slot.returnRatePercent / 100) : Math.max(1, slot.payoutMultiplier);
                const ret100 = Math.floor(100 * effMult);
                const profit100 = ret100 - 100;
                const probPct = totalWeight > 0 && slot.enabled ? (slot.winProbabilityWeight / totalWeight) * 100 : 0;
                return (
                  <tr key={slot.id} className="text-zinc-200">
                    <td className="py-2.5 pr-3">
                      <div className="flex items-center gap-2">
                        <span className="text-lg">{slot.emoji}</span>
                        <input
                          type="text"
                          value={slot.name}
                          onChange={(e) => updateFruit(idx, { name: e.target.value })}
                          className="w-28 rounded-lg border border-white/10 bg-[#0B0910] px-2 py-1 text-xs text-white"
                        />
                      </div>
                    </td>
                    <td className="py-2.5 pr-3">
                      <input
                        type="text"
                        placeholder="https://..."
                        value={slot.imageUrl}
                        onChange={(e) => updateFruit(idx, { imageUrl: e.target.value })}
                        className="w-36 rounded-lg border border-white/10 bg-[#0B0910] px-2 py-1 text-xs text-zinc-300"
                      />
                    </td>
                    <td className="py-2.5 pr-3">
                      <select
                        value={slot.usePercentReturn ? "percent" : "multiplier"}
                        onChange={(e) => updateFruit(idx, { usePercentReturn: e.target.value === "percent" })}
                        className="rounded-lg border border-white/10 bg-[#0B0910] px-2 py-1 text-xs text-white"
                      >
                        <option value="multiplier">Multiplier (x)</option>
                        <option value="percent">Return %</option>
                      </select>
                    </td>
                    <td className="py-2.5 pr-3">
                      <input
                        type="number"
                        step="0.5"
                        value={slot.payoutMultiplier}
                        onChange={(e) => {
                          const m = Math.max(1, Number(e.target.value || 1));
                          updateFruit(idx, { payoutMultiplier: m, returnRatePercent: m * 100 });
                        }}
                        className="w-20 rounded-lg border border-white/10 bg-[#0B0910] px-2 py-1 text-xs text-[#F5C451]"
                      />
                    </td>
                    <td className="py-2.5 pr-3">
                      <input
                        type="number"
                        step="1"
                        value={slot.returnRatePercent}
                        onChange={(e) => updateFruit(idx, { returnRatePercent: Math.max(100, Number(e.target.value || 100)) })}
                        className="w-20 rounded-lg border border-white/10 bg-[#0B0910] px-2 py-1 text-xs text-sky-300"
                      />
                    </td>
                    <td className="py-2.5 pr-3">
                      <input
                        type="number"
                        step="0.2"
                        value={slot.winProbabilityWeight}
                        onChange={(e) => updateFruit(idx, { winProbabilityWeight: Math.max(0, Number(e.target.value || 0)) })}
                        className="w-20 rounded-lg border border-white/10 bg-[#0B0910] px-2 py-1 text-xs text-white"
                      />
                    </td>
                    <td className="py-2.5 pr-3 font-bold text-sky-400">{probPct.toFixed(2)}%</td>
                    <td className="py-2.5 pr-3 font-semibold text-emerald-400">
                      {ret100} <span className="text-zinc-400">(+{profit100})</span>
                    </td>
                    <td className="py-2.5">
                      <input
                        type="number"
                        value={slot.maxBetPerRound}
                        onChange={(e) => updateFruit(idx, { maxBetPerRound: Math.max(100, Number(e.target.value || 100)) })}
                        className="w-28 rounded-lg border border-white/10 bg-[#0B0910] px-2 py-1 text-xs text-white"
                      />
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </div>

      {/* Live Round History, Recent Bets & Audit Logs */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <div className="rounded-2xl border border-white/10 bg-[#14111B] p-4 space-y-3">
          <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-[#F5C451]">
            <History className="h-4 w-4" /> Recent Rounds ({rounds.length})
          </div>
          <div className="max-h-72 space-y-2 overflow-y-auto pr-1">
            {rounds.map((r) => (
              <div key={r.roundId} className="rounded-xl border border-white/8 bg-[#0B0910] p-2.5 text-xs">
                <div className="flex items-center justify-between font-bold text-white">
                  <span>#{r.roundNumber % 100000} ({r.specialMode})</span>
                  <span className="text-[#F5C451]">{r.winningFruitIds.join(", ")}</span>
                </div>
                <div className="mt-1 flex justify-between text-[11px] text-zinc-400">
                  <span>Pot: {Number(r.totalTableBetCoins || 0).toLocaleString()}</span>
                  <span>SHA {String(r.auditHash || "").slice(0, 10)}</span>
                </div>
              </div>
            ))}
            {rounds.length === 0 && <p className="text-xs text-zinc-500">No rounds recorded yet.</p>}
          </div>
        </div>

        <div className="rounded-2xl border border-white/10 bg-[#14111B] p-4 space-y-3">
          <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-sky-400">
            <Coins className="h-4 w-4" /> Live User Bets ({recentBets.length})
          </div>
          <div className="max-h-72 space-y-2 overflow-y-auto pr-1">
            {recentBets.map((b) => (
              <div key={b.betId} className="rounded-xl border border-white/8 bg-[#0B0910] p-2.5 text-xs">
                <div className="flex items-center justify-between">
                  <span className="font-bold text-white">{b.displayName} <span className="text-zinc-500">({b.lalaId || b.uid.slice(0, 6)})</span></span>
                  <span className="font-extrabold text-[#F5C451]">{Number(b.amount || 0).toLocaleString()}</span>
                </div>
                <div className="mt-0.5 text-[11px] text-zinc-400">
                  {b.fruitName} • x{b.effectiveMultiplier} • {b.roundId}
                </div>
              </div>
            ))}
            {recentBets.length === 0 && <p className="text-xs text-zinc-500">No live bets yet.</p>}
          </div>
        </div>

        <div className="rounded-2xl border border-white/10 bg-[#14111B] p-4 space-y-3">
          <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-emerald-400">
            <ShieldCheck className="h-4 w-4" /> Admin Audit Logs ({auditLogs.length})
          </div>
          <div className="max-h-72 space-y-2 overflow-y-auto pr-1">
            {auditLogs.map((l) => (
              <div key={l.logId} className="rounded-xl border border-white/8 bg-[#0B0910] p-2.5 text-xs">
                <div className="font-bold text-white">v{l.configVersion} • {l.actorName}</div>
                <div className="mt-0.5 text-[11px] text-zinc-400">{l.summary}</div>
              </div>
            ))}
            {auditLogs.length === 0 && <p className="text-xs text-zinc-500">No admin changes logged yet.</p>}
          </div>
        </div>
      </div>
    </div>
  );
}

function KpiCard({ icon, label, value }: { icon: React.ReactNode; label: string; value: string }) {
  return (
    <div className="rounded-2xl border border-white/10 bg-[#14111B] p-4">
      <div className="flex items-center gap-2 text-[11px] font-semibold text-zinc-400">
        {icon} {label}
      </div>
      <div className="mt-2 text-lg font-extrabold text-white">{value}</div>
    </div>
  );
}

function ToggleCard({
  label,
  desc,
  checked,
  onChange,
}: {
  label: string;
  desc: string;
  checked: boolean;
  onChange: (v: boolean) => void;
}) {
  return (
    <label className="flex cursor-pointer items-center justify-between gap-3 rounded-xl border border-white/8 bg-[#0B0910] p-3">
      <div>
        <div className="text-xs font-bold text-white">{label}</div>
        <div className="text-[10px] text-zinc-400">{desc}</div>
      </div>
      <input
        type="checkbox"
        checked={checked}
        onChange={(e) => onChange(e.target.checked)}
        className="h-4 w-4 accent-[#F5C451]"
      />
    </label>
  );
}

function NumField({
  label,
  value,
  step = 1,
  onChange,
}: {
  label: string;
  value: number;
  step?: number;
  onChange: (v: number) => void;
}) {
  return (
    <div>
      <label className="text-[11px] font-semibold text-zinc-400">{label}</label>
      <input
        type="number"
        step={step}
        value={value}
        onChange={(e) => onChange(Number(e.target.value || 0))}
        className="mt-1 w-full rounded-xl border border-white/10 bg-[#0B0910] px-3 py-1.5 text-xs text-white"
      />
    </div>
  );
}

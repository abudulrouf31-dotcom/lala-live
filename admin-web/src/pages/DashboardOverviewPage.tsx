import { useEffect, useState } from "react";
import {
  Users,
  Coins,
  Gem,
  Radio,
  Building2,
  ScanFace,
  Wallet,
  Sparkles,
  RefreshCw,
  BadgeCheck,
  ShieldAlert,
  TrendingUp,
} from "lucide-react";
import {
  callCloudFn,
  subscribeUsers,
  subscribeLiveRooms,
  subscribeHostWithdrawals,
  subscribeFaceVerificationRequests,
} from "../lib/adminService";
import type { AdminNavKey } from "../types/admin";
import { LuxuryCard, StatTile, StatusPill, TabPills, btnSecondaryCls, formatNumber } from "../components/UiPrimitives";

type TimeRange = "day" | "week" | "month" | "all";

interface ExecutiveMetrics {
  totalUsers: number;
  verifiedBlueTicks: number;
  bannedOrSuspendedUsers: number;
  activeCoinSellers: number;
  totalAgencies: number;
  totalHosts: number;
  liveRoomsCount: number;
  totalCoinsInCirculation: number;
  totalDiamondsInCirculation: number;
  giftCount: number;
  giftVolumeCoins: number;
  giftPlatformRevenueCoins: number;
  pendingWithdrawals: number;
  pendingWithdrawalDiamonds: number;
  paidWithdrawalDiamonds: number;
  pendingFaceRequests: number;
  duplicateFaceAlerts: number;
  activeBanners: number;
  virtualStoreItems: number;
  totalRechargeCoins: number;
  pendingRecharges: number;
}

export function DashboardOverviewPage({ onNavigate }: { onNavigate: (key: AdminNavKey) => void }) {
  const [range, setRange] = useState<TimeRange>("month");
  const [metrics, setMetrics] = useState<ExecutiveMetrics | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [liveRoomsCount, setLiveRoomsCount] = useState(0);
  const [pendingWdCount, setPendingWdCount] = useState(0);
  const [pendingFaceCount, setPendingFaceCount] = useState(0);
  const [topUsers, setTopUsers] = useState<Array<{ userId: string; lalaId: string; displayName: string; coinsBalance: number; role: string; blueTickVerified: boolean }>>([]);

  const loadAnalytics = async (selectedRange: TimeRange) => {
    setLoading(true);
    setError("");
    try {
      const res = await callCloudFn<{ range: TimeRange }, { ok: boolean; metrics: ExecutiveMetrics }>(
        "ceoGetExecutiveAnalytics",
        { range: selectedRange }
      );
      if (res?.metrics) setMetrics(res.metrics);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Failed to load executive analytics from Cloud Functions.");
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadAnalytics(range);
  }, [range]);

  useEffect(() => {
    const u1 = subscribeLiveRooms((rooms) => setLiveRoomsCount(rooms.length));
    const u2 = subscribeHostWithdrawals((wds) =>
      setPendingWdCount(wds.filter((w) => w.status === "pending" || w.status === "approved").length)
    );
    const u3 = subscribeFaceVerificationRequests((reqs) =>
      setPendingFaceCount(reqs.filter((r) => r.status === "pending").length)
    );
    const u4 = subscribeUsers(12, (rows) => setTopUsers(rows.slice(0, 8)));
    return () => {
      u1();
      u2();
      u3();
      u4();
    };
  }, []);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <TabPills
          tabs={[
            { id: "day", label: "24 Hours" },
            { id: "week", label: "7 Days" },
            { id: "month", label: "30 Days" },
            { id: "all", label: "All Time" },
          ]}
          active={range}
          onChange={setRange}
        />
        <button type="button" onClick={() => loadAnalytics(range)} disabled={loading} className={btnSecondaryCls}>
          <RefreshCw className={`h-3.5 w-3.5 ${loading ? "animate-spin" : ""}`} />
          Refresh Live Metrics
        </button>
      </div>

      {error && (
        <div className="rounded-xl border border-amber-500/35 bg-amber-500/10 p-3 text-xs text-amber-200">
          {error} — Showing real-time Firestore subscription counts while Cloud Function deploys.
        </div>
      )}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatTile
          label="Total Users"
          value={metrics?.totalUsers ?? topUsers.length}
          hint={`${formatNumber(metrics?.verifiedBlueTicks ?? 0)} Blue Tick verified`}
          icon={<Users className="h-5 w-5" />}
        />
        <StatTile
          label="Coins In Circulation"
          value={metrics?.totalCoinsInCirculation ?? 0}
          hint={`${formatNumber(metrics?.totalRechargeCoins ?? 0)} recharged coins`}
          icon={<Coins className="h-5 w-5" />}
          tone="gold"
        />
        <StatTile
          label="Host Diamonds Balance"
          value={metrics?.totalDiamondsInCirculation ?? 0}
          hint={`${formatNumber(metrics?.paidWithdrawalDiamonds ?? 0)} paid out`}
          icon={<Gem className="h-5 w-5" />}
          tone="sky"
        />
        <StatTile
          label="Gift Volume / Revenue"
          value={metrics?.giftVolumeCoins ?? 0}
          hint={`Platform share: ${formatNumber(metrics?.giftPlatformRevenueCoins ?? 0)} coins`}
          icon={<TrendingUp className="h-5 w-5" />}
          tone="emerald"
        />
        <StatTile
          label="Active Live Rooms"
          value={liveRoomsCount || metrics?.liveRoomsCount || 0}
          hint={`${formatNumber(metrics?.totalHosts ?? 0)} hosts • ${formatNumber(metrics?.totalAgencies ?? 0)} agencies`}
          icon={<Radio className="h-5 w-5" />}
          tone="emerald"
        />
        <StatTile
          label="Pending Withdrawals"
          value={pendingWdCount || metrics?.pendingWithdrawals || 0}
          hint={`${formatNumber(metrics?.pendingWithdrawalDiamonds ?? 0)} diamonds queued`}
          icon={<Wallet className="h-5 w-5" />}
          tone="amber"
        />
        <StatTile
          label="Face Verification Queue"
          value={pendingFaceCount || metrics?.pendingFaceRequests || 0}
          hint={`${formatNumber(metrics?.duplicateFaceAlerts ?? 0)} duplicate face alerts`}
          icon={<ScanFace className="h-5 w-5" />}
          tone="rose"
        />
        <StatTile
          label="Store Items & Banners"
          value={`${metrics?.virtualStoreItems ?? 0} / ${metrics?.activeBanners ?? 0}`}
          hint={`${formatNumber(metrics?.activeCoinSellers ?? 0)} coin sellers • ${formatNumber(metrics?.bannedOrSuspendedUsers ?? 0)} restricted`}
          icon={<Sparkles className="h-5 w-5" />}
          tone="gold"
        />
      </div>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <LuxuryCard
          title="Executive Quick Actions"
          subtitle="Jump directly to high-priority CEO control queues"
          className="lg:col-span-1"
        >
          <div className="grid grid-cols-1 gap-2.5">
            {[
              { key: "users" as AdminNavKey, label: "Global User ID Search & Ban Control", icon: <ShieldAlert className="h-4 w-4 text-rose-400" /> },
              { key: "coins" as AdminNavKey, label: "Unlimited Coin Add / Deduct & Sellers", icon: <Coins className="h-4 w-4 text-[#F5C451]" /> },
              { key: "face_verification" as AdminNavKey, label: `Face ID & Duplicate Queue (${pendingFaceCount})`, icon: <BadgeCheck className="h-4 w-4 text-sky-400" /> },
              { key: "withdrawals" as AdminNavKey, label: `Host & Agent Withdrawals (${pendingWdCount})`, icon: <Wallet className="h-4 w-4 text-emerald-400" /> },
              { key: "hosts_agencies" as AdminNavKey, label: "Main Agency & Sub-Agency Hierarchy", icon: <Building2 className="h-4 w-4 text-amber-300" /> },
              { key: "virtual_store" as AdminNavKey, label: "Gifts, Frames & Entry Studio", icon: <Sparkles className="h-4 w-4 text-[#F5C451]" /> },
            ].map((item) => (
              <button
                key={item.key}
                type="button"
                onClick={() => onNavigate(item.key)}
                className="flex items-center justify-between rounded-xl border border-white/10 bg-[#0C0A12] px-3.5 py-3 text-left text-xs font-semibold text-zinc-200 transition hover:border-[#F5C451]/50 hover:bg-[#171321]"
              >
                <span className="flex items-center gap-2.5">
                  {item.icon}
                  {item.label}
                </span>
                <span className="text-[#F5C451]">→</span>
              </button>
            ))}
          </div>
        </LuxuryCard>

        <LuxuryCard
          title="Top Coin Wallet Holders (Live)"
          subtitle="Real-time Firestore snapshot from production users collection"
          action={
            <button type="button" onClick={() => onNavigate("users")} className={btnSecondaryCls}>
              Open User 360°
            </button>
          }
          className="lg:col-span-2"
        >
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase tracking-wider text-zinc-400">
                  <th className="py-2 pr-3">User</th>
                  <th className="py-2 pr-3">Lala ID</th>
                  <th className="py-2 pr-3">Role</th>
                  <th className="py-2 pr-3">Verified</th>
                  <th className="py-2 text-right">Coins Balance</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {topUsers.map((u) => (
                  <tr key={u.userId} className="hover:bg-white/[0.02]">
                    <td className="py-2.5 pr-3 font-semibold text-zinc-100">{u.displayName}</td>
                    <td className="font-mono-num py-2.5 pr-3 text-[#FFE6A3]">{u.lalaId || u.userId.slice(0, 8)}</td>
                    <td className="py-2.5 pr-3">
                      <StatusPill status={u.role} />
                    </td>
                    <td className="py-2.5 pr-3">
                      {u.blueTickVerified ? (
                        <span className="inline-flex items-center gap-1 text-[11px] font-semibold text-sky-400">
                          <BadgeCheck className="h-3.5 w-3.5" /> Blue Tick
                        </span>
                      ) : (
                        <span className="text-zinc-500">—</span>
                      )}
                    </td>
                    <td className="font-mono-num py-2.5 text-right font-bold text-[#F5C451]">
                      {formatNumber(u.coinsBalance)}
                    </td>
                  </tr>
                ))}
                {topUsers.length === 0 && (
                  <tr>
                    <td colSpan={5} className="py-8 text-center text-zinc-500">
                      No users loaded yet.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      </div>
    </div>
  );
}

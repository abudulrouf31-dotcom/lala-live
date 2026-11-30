import { useEffect, useState, type FormEvent } from "react";
import { Search, ShieldBan, ShieldCheck, BadgeCheck, UserCog, Award } from "lucide-react";
import { callCloudFn, subscribeUsers, updateCollectionDoc } from "../lib/adminService";
import type { AdminUserProfile } from "../types/admin";
import {
  FeedbackBanner,
  LuxuryCard,
  StatusPill,
  btnDangerCls,
  btnSecondaryCls,
  btnSuccessCls,
  formatNumber,
  inputCls,
  selectCls,
} from "../components/UiPrimitives";

const USER_ROLES = ["user", "host", "agent", "coin_seller", "bd_manager", "sub_admin", "admin"];

export function GlobalUserSearchPage() {
  const [users, setUsers] = useState<AdminUserProfile[]>([]);
  const [searchTerm, setSearchTerm] = useState("");
  const [roleFilter, setRoleFilter] = useState("all");
  const [statusFilter, setStatusFilter] = useState("all");
  const [selected, setSelected] = useState<AdminUserProfile | null>(null);
  const [editRole, setEditRole] = useState("user");
  const [editVipTier, setEditVipTier] = useState(0);
  const [modReason, setModReason] = useState("");
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ tone: "success" | "error"; msg: string } | null>(null);
  const [remoteSearchIds, setRemoteSearchIds] = useState<string[] | null>(null);

  useEffect(() => {
    return subscribeUsers(300, (rows) => {
      setUsers(rows);
      setSelected((prev) => (prev ? rows.find((r) => r.userId === prev.userId) || prev : null));
    });
  }, []);

  const handleGlobalSearch = async (e: FormEvent) => {
    e.preventDefault();
    const q = searchTerm.trim();
    if (!q) {
      setRemoteSearchIds(null);
      return;
    }
    setBusy(true);
    setFeedback(null);
    try {
      const res = await callCloudFn<{ query: string; limit: number }, { ok: boolean; results: Array<{ user: { userId: string } }> }>(
        "searchUsersGlobal",
        { query: q, limit: 50 }
      );
      setRemoteSearchIds((res?.results || []).map((r) => r.user.userId));
    } catch {
      // Fallback to instant client filter on loaded users
      setRemoteSearchIds(null);
    } finally {
      setBusy(false);
    }
  };

  const filtered = users.filter((u) => {
    if (roleFilter !== "all" && u.role !== roleFilter) return false;
    const st = (u.accountStatus || u.status || "active").toLowerCase();
    if (statusFilter !== "all" && st !== statusFilter) return false;
    if (remoteSearchIds !== null) {
      return remoteSearchIds.includes(u.userId);
    }
    if (!searchTerm.trim()) return true;
    const q = searchTerm.trim().toLowerCase();
    return (
      u.userId.toLowerCase().includes(q) ||
      u.lalaId.toLowerCase().includes(q) ||
      u.displayName.toLowerCase().includes(q) ||
      u.username.toLowerCase().includes(q) ||
      u.email.toLowerCase().includes(q) ||
      u.agencyName.toLowerCase().includes(q) ||
      u.coinSellerCode.toLowerCase().includes(q)
    );
  });

  const selectUser = (u: AdminUserProfile) => {
    setSelected(u);
    setEditRole(u.role || "user");
    setEditVipTier(u.vipTier || 0);
    setModReason("");
  };

  const runModeration = async (status: "active" | "muted" | "suspended" | "banned", includeRole = false) => {
    if (!selected) return;
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("ceoSetUserAccountStatus", {
        targetUid: selected.userId,
        status,
        role: includeRole ? editRole : null,
        reason: modReason || `CEO action: ${status}`,
      });
      setFeedback({ tone: "success", msg: `Updated ${selected.displayName} (${selected.lalaId}) -> status: ${status}${includeRole ? `, role: ${editRole}` : ""}.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Moderation failed." });
    } finally {
      setBusy(false);
    }
  };

  const toggleBlueTick = async (enabled: boolean) => {
    if (!selected) return;
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("ceoSetBlueTickStatus", {
        targetUid: selected.userId,
        enabled,
        reason: modReason || "CEO User 360 override",
      });
      setFeedback({ tone: "success", msg: `Blue Tick ${enabled ? "granted to" : "revoked from"} ${selected.displayName}.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Blue Tick update failed." });
    } finally {
      setBusy(false);
    }
  };

  const updateVipTier = async () => {
    if (!selected) return;
    setBusy(true);
    setFeedback(null);
    try {
      const safeVip = Math.max(0, Math.min(10, Math.floor(Number(editVipTier) || 0)));
      await updateCollectionDoc("users", selected.userId, { vipTier: safeVip });
      setFeedback({ tone: "success", msg: `VIP Tier set to VIP ${safeVip} for ${selected.displayName}.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "VIP update failed." });
    } finally {
      setBusy(false);
    }
  };

  const toggleOfficialBadge = async (badgeType: string, grant: boolean) => {
    if (!selected) return;
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("manageUserBadgesAndFrames", {
        targetUid: selected.userId,
        action: grant ? "assign_badge" : "remove_badge",
        badgeType,
        reason: modReason || "CEO badge control",
      });
      setFeedback({ tone: "success", msg: `${grant ? "Assigned" : "Removed"} ${badgeType} badge.` });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Badge mutation failed." });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      {feedback && (
        <FeedbackBanner message={feedback.msg} tone={feedback.tone} onDismiss={() => setFeedback(null)} />
      )}

      <LuxuryCard
        title="Global User ID Search & Role Directory"
        subtitle="Search by Lala ID, Firebase UID, username, email, Agency ID, or Coin Seller code"
      >
        <form onSubmit={handleGlobalSearch} className="grid grid-cols-1 gap-3 md:grid-cols-12">
          <div className="relative md:col-span-6">
            <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-zinc-500" />
            <input
              value={searchTerm}
              onChange={(e) => {
                setSearchTerm(e.target.value);
                if (!e.target.value.trim()) setRemoteSearchIds(null);
              }}
              placeholder="Enter Lala ID, UID, email, username, seller code..."
              className={`${inputCls} pl-9`}
            />
          </div>
          <div className="md:col-span-2">
            <select value={roleFilter} onChange={(e) => setRoleFilter(e.target.value)} className={selectCls}>
              <option value="all">All Roles</option>
              {USER_ROLES.map((r) => (
                <option key={r} value={r}>
                  {r.toUpperCase()}
                </option>
              ))}
              <option value="ceo">CEO</option>
            </select>
          </div>
          <div className="md:col-span-2">
            <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className={selectCls}>
              <option value="all">All Statuses</option>
              <option value="active">Active</option>
              <option value="muted">Muted</option>
              <option value="suspended">Suspended</option>
              <option value="banned">Banned</option>
            </select>
          </div>
          <div className="md:col-span-2">
            <button type="submit" disabled={busy} className="gold-btn w-full rounded-xl py-2 text-xs">
              Search Cloud
            </button>
          </div>
        </form>
      </LuxuryCard>

      <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
        <LuxuryCard
          title={`Matched Accounts (${filtered.length})`}
          subtitle="Select any account to inspect User 360° & apply role/ban/verification actions"
          className="xl:col-span-7"
        >
          <div className="max-h-[580px] overflow-auto">
            <table className="w-full text-left text-xs">
              <thead className="sticky top-0 bg-[#120F18]">
                <tr className="border-b border-white/10 text-[11px] uppercase tracking-wider text-zinc-400">
                  <th className="py-2 pr-3">Account</th>
                  <th className="py-2 pr-3">Lala ID</th>
                  <th className="py-2 pr-3">Role</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2 text-right">Coins / Diamonds</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {filtered.map((u) => {
                  const isSel = selected?.userId === u.userId;
                  return (
                    <tr
                      key={u.userId}
                      onClick={() => selectUser(u)}
                      className={`cursor-pointer transition ${isSel ? "bg-[#F5C451]/12" : "hover:bg-white/[0.03]"}`}
                    >
                      <td className="py-2.5 pr-3">
                        <div className="flex items-center gap-1.5 font-semibold text-zinc-100">
                          <span>{u.displayName}</span>
                          {u.blueTickVerified && <BadgeCheck className="h-3.5 w-3.5 text-sky-400" />}
                        </div>
                        <div className="text-[10px] text-zinc-400">{u.email || u.userId}</div>
                      </td>
                      <td className="font-mono-num py-2.5 pr-3 text-[#FFE6A3]">{u.lalaId || "—"}</td>
                      <td className="py-2.5 pr-3">
                        <StatusPill status={u.role} />
                      </td>
                      <td className="py-2.5 pr-3">
                        <StatusPill status={u.accountStatus || u.status} />
                      </td>
                      <td className="font-mono-num py-2.5 text-right">
                        <div className="font-bold text-[#F5C451]">{formatNumber(u.coinsBalance)}</div>
                        <div className="text-[10px] text-sky-300">{formatNumber(u.withdrawalDiamonds)} 💎</div>
                      </td>
                    </tr>
                  );
                })}
                {filtered.length === 0 && (
                  <tr>
                    <td colSpan={5} className="py-10 text-center text-zinc-500">
                      No matching users found.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>

        <LuxuryCard
          title="User 360° Executive Inspector"
          subtitle="Instant role update, VIP tier, official badges, Blue Tick, and ban/suspend enforcement"
          className="xl:col-span-5"
        >
          {!selected ? (
            <div className="py-16 text-center text-xs text-zinc-500">
              Select a user from the table to inspect details and execute CEO controls.
            </div>
          ) : (
            <div className="space-y-4 text-xs">
              <div className="rounded-xl border border-[#F5C451]/25 bg-[#0C0A12] p-4">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="flex items-center gap-1.5 text-sm font-bold text-[#FFE6A3]">
                      {selected.displayName}
                      {selected.blueTickVerified && <BadgeCheck className="h-4 w-4 text-sky-400" />}
                    </div>
                    <div className="font-mono-num mt-0.5 text-[11px] text-zinc-400">
                      Lala ID: {selected.lalaId || "—"} • UID: {selected.userId}
                    </div>
                    <div className="mt-0.5 text-[11px] text-zinc-400">{selected.email || "No email"}</div>
                  </div>
                  <StatusPill status={selected.accountStatus || selected.status} />
                </div>

                <div className="mt-3 grid grid-cols-2 gap-2 border-t border-white/8 pt-3 sm:grid-cols-4">
                  <div>
                    <div className="text-[10px] text-zinc-500">Coins</div>
                    <div className="font-mono-num font-bold text-[#F5C451]">{formatNumber(selected.coinsBalance)}</div>
                  </div>
                  <div>
                    <div className="text-[10px] text-zinc-500">Gems (Avail)</div>
                    <div className="font-mono-num font-bold text-sky-300">{formatNumber(selected.withdrawalDiamonds)}</div>
                  </div>
                  <div>
                    <div className="text-[10px] text-zinc-500">Lifetime Earnings</div>
                    <div className="font-mono-num font-bold text-emerald-300">{formatNumber(selected.totalEarnedDiamonds)} 💎</div>
                  </div>
                  <div>
                    <div className="text-[10px] text-zinc-500">Withdrawal Pts</div>
                    <div className="font-mono-num font-bold text-amber-300">
                      ${(selected.withdrawalDiamonds / 10_000).toFixed(2)}
                    </div>
                  </div>
                </div>
                <div className="mt-2.5 flex flex-wrap gap-2 border-t border-white/8 pt-2.5 text-[10px] text-zinc-400">
                  <span>Pending Hold: <strong className="font-mono-num text-amber-200">{formatNumber(selected.pendingWithdrawalDiamonds)} 💎</strong></span>
                  <span>• Face: <strong className="uppercase text-emerald-300">{selected.faceVerificationStatus}</strong></span>
                  {selected.agencyName && <span>• Agency: <strong className="text-[#FFE6A3]">{selected.agencyName}</strong></span>}
                  {selected.coinSellerActive && <span>• Coin Seller: <strong className="text-[#F5C451]">{selected.coinSellerCode || "Active"}</strong></span>}
                </div>
              </div>

              <div>
                <label className="mb-1 block text-[11px] font-semibold text-zinc-400">Audit Reason / Note</label>
                <input
                  value={modReason}
                  onChange={(e) => setModReason(e.target.value)}
                  placeholder="Optional reason logged in admin_audit_logs..."
                  className={inputCls}
                />
              </div>

              {/* Role & VIP Management */}
              <div className="grid grid-cols-2 gap-3 rounded-xl border border-white/8 bg-[#0C0A12] p-3">
                <div>
                  <label className="mb-1 block text-[10px] uppercase text-zinc-400">User Role</label>
                  <select value={editRole} onChange={(e) => setEditRole(e.target.value)} className={selectCls}>
                    {USER_ROLES.map((r) => (
                      <option key={r} value={r}>
                        {r}
                      </option>
                    ))}
                  </select>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => runModeration((selected.accountStatus as "active") || "active", true)}
                    className={`${btnSecondaryCls} mt-2 w-full`}
                  >
                    <UserCog className="h-3.5 w-3.5" /> Save Role
                  </button>
                </div>
                <div>
                  <label className="mb-1 block text-[10px] uppercase text-zinc-400">VIP Tier (0–10)</label>
                  <input
                    type="number"
                    min={0}
                    max={10}
                    value={editVipTier}
                    onChange={(e) => setEditVipTier(Number(e.target.value))}
                    className={inputCls}
                  />
                  <button type="button" disabled={busy} onClick={updateVipTier} className={`${btnSecondaryCls} mt-2 w-full`}>
                    <Award className="h-3.5 w-3.5" /> Save VIP
                  </button>
                </div>
              </div>

              {/* Official Badges & Blue Tick */}
              <div className="space-y-2 rounded-xl border border-white/8 bg-[#0C0A12] p-3">
                <div className="text-[11px] font-semibold text-[#FFE6A3]">Verification & Official Badges</div>
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => toggleBlueTick(!selected.blueTickVerified)}
                    className={selected.blueTickVerified ? btnDangerCls : btnSuccessCls}
                  >
                    <BadgeCheck className="h-3.5 w-3.5" />
                    {selected.blueTickVerified ? "Revoke Blue Tick" : "Grant Blue Tick"}
                  </button>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => toggleOfficialBadge("official_bd", !selected.bdBadge)}
                    className={btnSecondaryCls}
                  >
                    {selected.bdBadge ? "Remove BD Badge" : "Grant BD Badge"}
                  </button>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => toggleOfficialBadge("official_agency", !selected.agencyBadge)}
                    className={btnSecondaryCls}
                  >
                    {selected.agencyBadge ? "Remove Agency Badge" : "Grant Agency Badge"}
                  </button>
                </div>
              </div>

              {/* Account Status Actions (Approve / Reactivate / Mute / Suspend / Ban) */}
              <div className="space-y-2 rounded-xl border border-rose-500/20 bg-rose-500/[0.04] p-3">
                <div className="text-[11px] font-semibold text-rose-200">
                  Account Access Control (Revokes Auth Tokens Immediately On Ban/Suspend)
                </div>
                <div className="grid grid-cols-2 gap-2">
                  <button type="button" disabled={busy} onClick={() => runModeration("active")} className={btnSuccessCls}>
                    <ShieldCheck className="h-3.5 w-3.5" /> Activate / Unban
                  </button>
                  <button type="button" disabled={busy} onClick={() => runModeration("muted")} className={btnSecondaryCls}>
                    Mute User
                  </button>
                  <button type="button" disabled={busy} onClick={() => runModeration("suspended")} className={btnDangerCls}>
                    Suspend Account
                  </button>
                  <button type="button" disabled={busy} onClick={() => runModeration("banned")} className={btnDangerCls}>
                    <ShieldBan className="h-3.5 w-3.5" /> Permanently Ban
                  </button>
                </div>
              </div>
            </div>
          )}
        </LuxuryCard>
      </div>
    </div>
  );
}

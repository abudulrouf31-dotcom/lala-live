import { useEffect, useState, type FormEvent } from "react";
import { Shield, SlidersHorizontal, Save } from "lucide-react";
import {
  callCloudFn,
  fetchGlobalSettings,
  saveGlobalSettings,
  subscribeStaffRoles,
  subscribeUsers,
} from "../lib/adminService";
import {
  STAFF_PERMISSION_META,
  type AdminUserProfile,
  type StaffPermissionKey,
  type StaffPermissionMap,
  type StaffRoleRecord,
} from "../types/admin";
import {
  FeedbackBanner,
  LuxuryCard,
  StatusPill,
  TabPills,
  btnSecondaryCls,
  inputCls,
  selectCls,
} from "../components/UiPrimitives";

const DEFAULT_MATRIX: StaffPermissionMap = {
  permUserManagement: false,
  permCoinManagement: false,
  permCoinSellerManagement: false,
  permGiftManagement: false,
  permHostAgencyManagement: false,
  permAgentManagement: false,
  permCommissionManagement: false,
  permWithdrawalManagement: false,
  permFaceVerification: false,
  permBannerManagement: false,
  permVirtualStoreManagement: false,
  permBroadcastNotifications: false,
  permReportsAnalytics: false,
  permAuditLogs: false,
};

export function PermissionsAndSettingsPage() {
  const [tab, setTab] = useState<"rbac" | "settings">("rbac");
  const [staff, setStaff] = useState<StaffRoleRecord[]>([]);
  const [users, setUsers] = useState<AdminUserProfile[]>([]);
  const [targetUserQuery, setTargetUserQuery] = useState("");
  const [roleTitle, setRoleTitle] = useState("Operations Manager");
  const [roleType, setRoleType] = useState("admin");
  const [active, setActive] = useState(true);
  const [perms, setPerms] = useState<StaffPermissionMap>(DEFAULT_MATRIX);

  // Global App Settings
  const [minWithdrawalPoints, setMinWithdrawalPoints] = useState("1000");
  const [maintenanceMode, setMaintenanceMode] = useState(false);
  const [hostRewardPercent, setHostRewardPercent] = useState("70");
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ tone: "success" | "error"; msg: string } | null>(null);

  useEffect(() => {
    const u1 = subscribeStaffRoles(setStaff);
    const u2 = subscribeUsers(200, setUsers);
    fetchGlobalSettings().then((s) => {
      if (s.minWithdrawalPoints !== undefined) setMinWithdrawalPoints(String(s.minWithdrawalPoints));
      if (s.maintenanceMode !== undefined) setMaintenanceMode(Boolean(s.maintenanceMode));
      if (s.hostRewardPercent !== undefined) setHostRewardPercent(String(s.hostRewardPercent));
    });
    return () => {
      u1();
      u2();
    };
  }, []);

  const loadStaffIntoEditor = (rec: StaffRoleRecord) => {
    setTargetUserQuery(rec.userId);
    setRoleTitle(rec.roleTitle);
    setRoleType(rec.role);
    setActive(rec.active);
    setPerms({ ...rec.permissions });
  };

  const togglePerm = (key: StaffPermissionKey) => {
    setPerms((prev) => ({ ...prev, [key]: !prev[key] }));
  };

  const handleSaveStaff = async (e: FormEvent) => {
    e.preventDefault();
    const clean = targetUserQuery.trim();
    const matched = users.find((u) => u.userId === clean || u.lalaId === clean || u.email.toLowerCase() === clean.toLowerCase());
    const targetUid = matched ? matched.userId : clean;
    if (!targetUid) return;

    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("ceoUpdateStaffRolePermissions", {
        targetUid,
        roleTitle,
        role: roleType,
        active,
        permissions: perms,
      });
      setFeedback({ tone: "success", msg: `Saved 14-toggle RBAC permissions for ${targetUid}.` });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "RBAC update failed." });
    } finally {
      setBusy(false);
    }
  };

  const handleSaveSettings = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setFeedback(null);
    try {
      await saveGlobalSettings({
        minWithdrawalPoints: Math.max(100, Math.floor(Number(minWithdrawalPoints) || 1000)),
        hostRewardPercent: Math.max(10, Math.min(90, Math.floor(Number(hostRewardPercent) || 70))),
        maintenanceMode,
      });
      setFeedback({ tone: "success", msg: "Platform global settings saved to appSettings/global." });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Settings save failed." });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      {feedback && <FeedbackBanner message={feedback.msg} tone={feedback.tone} onDismiss={() => setFeedback(null)} />}

      <TabPills
        tabs={[
          { id: "rbac", label: "Admin & Manager Permissions (14-Toggle Matrix)", badge: staff.filter((s) => s.active).length },
          { id: "settings", label: "Platform Economy Settings" },
        ]}
        active={tab}
        onChange={setTab}
      />

      {tab === "rbac" && (
        <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
          <LuxuryCard
            title="Configure Staff Role & 14 RBAC Permissions"
            subtitle="Verified CEO ONLY — strictly enforced on Firestore Rules & Cloud Functions"
            className="xl:col-span-7"
          >
            <form onSubmit={handleSaveStaff} className="space-y-4">
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">User ID / Lala ID / Email</label>
                  <input required value={targetUserQuery} onChange={(e) => setTargetUserQuery(e.target.value)} className={inputCls} placeholder="UID or Lala ID" />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Role Title</label>
                  <input value={roleTitle} onChange={(e) => setRoleTitle(e.target.value)} className={inputCls} />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">System Role</label>
                  <select value={roleType} onChange={(e) => setRoleType(e.target.value)} className={selectCls}>
                    <option value="admin">Admin</option>
                    <option value="sub_admin">Sub-Admin</option>
                    <option value="bd_manager">BD Manager</option>
                    <option value="user">Revoke to User</option>
                  </select>
                </div>
              </div>

              <label className="flex items-center gap-2 text-xs font-semibold text-[#FFE6A3]">
                <input type="checkbox" checked={active} onChange={(e) => setActive(e.target.checked)} />
                Staff Access Active (uncheck to immediately revoke Admin Website access)
              </label>

              <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                {STAFF_PERMISSION_META.map((p) => (
                  <label
                    key={p.key}
                    className={`flex cursor-pointer items-start gap-2.5 rounded-xl border p-3 text-xs transition ${
                      perms[p.key]
                        ? "border-[#F5C451]/55 bg-[#F5C451]/10 text-[#FFE6A3]"
                        : "border-white/8 bg-[#0C0A12] text-zinc-400"
                    }`}
                  >
                    <input
                      type="checkbox"
                      checked={perms[p.key]}
                      onChange={() => togglePerm(p.key)}
                      className="mt-0.5"
                    />
                    <div>
                      <div className="font-semibold">{p.label}</div>
                      <div className="text-[10px] opacity-80">{p.desc}</div>
                    </div>
                  </label>
                ))}
              </div>

              <button type="submit" disabled={busy} className="gold-btn flex items-center gap-2 rounded-xl px-6 py-2.5 text-xs">
                <Shield className="h-4 w-4" /> Save Staff RBAC Permissions
              </button>
            </form>
          </LuxuryCard>

          <LuxuryCard title={`Authorized Admin & Manager Staff (${staff.length})`} className="xl:col-span-5">
            <div className="space-y-2.5">
              {staff.map((s) => {
                const count = Object.values(s.permissions).filter(Boolean).length;
                return (
                  <div key={s.userId} className="flex items-center justify-between gap-2 rounded-xl border border-white/10 bg-[#0C0A12] p-3 text-xs">
                    <div>
                      <div className="font-bold text-zinc-100">{s.userName}</div>
                      <div className="text-[10px] text-zinc-400">
                        {s.roleTitle} • {count}/14 perms • {s.userEmail || s.userId}
                      </div>
                    </div>
                    <div className="flex items-center gap-2">
                      <StatusPill status={s.active ? "active" : "revoked"} />
                      <button type="button" onClick={() => loadStaffIntoEditor(s)} className={btnSecondaryCls}>
                        Edit
                      </button>
                    </div>
                  </div>
                );
              })}
              {staff.length === 0 && <div className="py-10 text-center text-xs text-zinc-500">No sub-admins configured yet.</div>}
            </div>
          </LuxuryCard>
        </div>
      )}

      {tab === "settings" && (
        <LuxuryCard title="Platform Global Economy Settings" subtitle="Synced live to appSettings/global">
          <form onSubmit={handleSaveSettings} className="max-w-lg space-y-4">
            <div>
              <label className="mb-1 block text-xs text-zinc-400">Minimum Host Withdrawal (Diamonds)</label>
              <input type="number" min={100} value={minWithdrawalPoints} onChange={(e) => setMinWithdrawalPoints(e.target.value)} className={inputCls} />
            </div>
            <div>
              <label className="mb-1 block text-xs text-zinc-400">Default Host Gift Reward % (default 70%)</label>
              <input type="number" min={10} max={90} value={hostRewardPercent} onChange={(e) => setHostRewardPercent(e.target.value)} className={inputCls} />
            </div>
            <label className="flex items-center gap-2 text-xs text-zinc-200">
              <input type="checkbox" checked={maintenanceMode} onChange={(e) => setMaintenanceMode(e.target.checked)} />
              Enable Global Maintenance Banner
            </label>
            <button type="submit" disabled={busy} className="gold-btn flex items-center gap-2 rounded-xl px-6 py-2.5 text-xs">
              <Save className="h-4 w-4" /> Save Global Settings
            </button>
          </form>
        </LuxuryCard>
      )}
    </div>
  );
}

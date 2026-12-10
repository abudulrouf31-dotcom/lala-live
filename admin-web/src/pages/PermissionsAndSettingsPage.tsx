import { useEffect, useState, type FormEvent } from "react";
import { Shield, Save, UserCheck, UserX, HardDrive, History } from "lucide-react";
import { collection, doc, getDoc, limit, onSnapshot, orderBy, query, setDoc, serverTimestamp } from "firebase/firestore";
import {
  DEFAULT_PAYMENT_GATEWAY_SETTINGS,
  callCloudFn,
  fetchGlobalSettings,
  fetchPaymentGatewaySettings,
  saveGlobalSettings,
  savePaymentGatewaySettings,
  subscribeStaffRoles,
  subscribeUsers,
  type PaymentGatewaySettings,
} from "../lib/adminService";
import { getFirebaseServices } from "../lib/firebase";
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

const ROLE_PRESETS: Record<string, { label: string; title: string; perms: Partial<StaffPermissionMap> }> = {
  admin: {
    label: "Admin (Full Ops)",
    title: "Admin Manager",
    perms: {
      permUserManagement: true,
      permCoinManagement: true,
      permCoinSellerManagement: true,
      permGiftManagement: true,
      permHostAgencyManagement: true,
      permAgentManagement: true,
      permCommissionManagement: true,
      permWithdrawalManagement: true,
      permFaceVerification: true,
      permBannerManagement: true,
      permVirtualStoreManagement: true,
      permBroadcastNotifications: true,
      permReportsAnalytics: true,
      permAuditLogs: true,
    },
  },
  moderator: {
    label: "Moderator",
    title: "Safety & Verification Moderator",
    perms: {
      permUserManagement: true,
      permFaceVerification: true,
      permBannerManagement: true,
      permBroadcastNotifications: true,
      permAuditLogs: true,
    },
  },
  finance_manager: {
    label: "Finance Manager",
    title: "Finance & Withdrawal Manager",
    perms: {
      permCoinManagement: true,
      permCoinSellerManagement: true,
      permGiftManagement: true,
      permCommissionManagement: true,
      permWithdrawalManagement: true,
      permReportsAnalytics: true,
      permAuditLogs: true,
    },
  },
  agency_manager: {
    label: "Agency Manager",
    title: "Agency & Host Operations Manager",
    perms: {
      permHostAgencyManagement: true,
      permAgentManagement: true,
      permCommissionManagement: true,
      permReportsAnalytics: true,
    },
  },
  support: {
    label: "Support",
    title: "Customer Support Specialist",
    perms: {
      permUserManagement: true,
      permFaceVerification: true,
      permReportsAnalytics: true,
    },
  },
};

interface PermissionAuditEntry {
  id: string;
  actorName: string;
  affectedUserId: string;
  previousValue: string;
  newValue: string;
  summary: string;
  createdAtMillis: number;
}

export function PermissionsAndSettingsPage() {
  const [tab, setTab] = useState<"rbac" | "media" | "settings">("rbac");
  const [staff, setStaff] = useState<StaffRoleRecord[]>([]);
  const [users, setUsers] = useState<AdminUserProfile[]>([]);
  const [permAuditLogs, setPermAuditLogs] = useState<PermissionAuditEntry[]>([]);
  const [targetUserQuery, setTargetUserQuery] = useState("");
  const [roleTitle, setRoleTitle] = useState("Admin Manager");
  const [roleType, setRoleType] = useState("admin");
  const [active, setActive] = useState(true);
  const [perms, setPerms] = useState<StaffPermissionMap>({ ...DEFAULT_MATRIX, ...ROLE_PRESETS.admin.perms });

  // Global App Settings
  const [minWithdrawalPoints, setMinWithdrawalPoints] = useState("10000");
  const [maintenanceMode, setMaintenanceMode] = useState(false);
  const [registrationOpen, setRegistrationOpen] = useState(true);
  const [partyRoomsEnabled, setPartyRoomsEnabled] = useState(true);
  const [callsEnabled, setCallsEnabled] = useState(true);
  const [announcementText, setAnnouncementText] = useState("Welcome to Lala Live — Official Global Live Streaming Platform");
  const [receiverRewardPercent, setReceiverRewardPercent] = useState("70");
  const [requireFaceVerificationForLive, setRequireFaceVerificationForLive] = useState(false);
  const [requireProfileAndCoverForLive, setRequireProfileAndCoverForLive] = useState(false);

  // Live Recharge Channel Controls (Merchant default ON; Google Play & Local Pay default OFF)
  const [gatewaySettings, setGatewaySettings] = useState<PaymentGatewaySettings>({
    ...DEFAULT_PAYMENT_GATEWAY_SETTINGS,
  });

  // Firebase-Independent External Media Storage & CDN Settings
  const [mediaProvider, setMediaProvider] = useState<"cloudflare_r2" | "aws_s3" | "custom_cdn" | "firebase_fallback">("cloudflare_r2");
  const [mediaUploadEndpoint, setMediaUploadEndpoint] = useState("");
  const [mediaCdnBaseUrl, setMediaCdnBaseUrl] = useState("");
  const [mediaFallbackCdnUrl, setMediaFallbackCdnUrl] = useState("");
  const [mediaMaxVideoMb, setMediaMaxVideoMb] = useState("100");
  const [mediaFallbackToFirebase, setMediaFallbackToFirebase] = useState(true);

  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ tone: "success" | "error"; msg: string } | null>(null);

  useEffect(() => {
    const u1 = subscribeStaffRoles(setStaff);
    const u2 = subscribeUsers(200, setUsers);
    fetchGlobalSettings().then((s) => {
      if (s.minWithdrawalPoints !== undefined) setMinWithdrawalPoints(String(s.minWithdrawalPoints));
      if (s.maintenanceMode !== undefined) setMaintenanceMode(Boolean(s.maintenanceMode));
      if (s.registrationOpen !== undefined) setRegistrationOpen(Boolean(s.registrationOpen));
      if (s.partyRoomsEnabled !== undefined) setPartyRoomsEnabled(Boolean(s.partyRoomsEnabled));
      if (s.callsEnabled !== undefined) setCallsEnabled(Boolean(s.callsEnabled));
      if (s.announcementText !== undefined) setAnnouncementText(String(s.announcementText));
      if (s.receiverRewardPercent !== undefined) setReceiverRewardPercent(String(s.receiverRewardPercent));
      else if (s.hostRewardPercent !== undefined) setReceiverRewardPercent(String(s.hostRewardPercent));
      if (s.requireFaceVerificationForLive !== undefined) setRequireFaceVerificationForLive(Boolean(s.requireFaceVerificationForLive));
      if (s.requireProfileAndCoverForLive !== undefined) setRequireProfileAndCoverForLive(Boolean(s.requireProfileAndCoverForLive));
    });
    fetchPaymentGatewaySettings()
      .then((g) => setGatewaySettings(g))
      .catch(() => {});

    const { db } = getFirebaseServices();
    getDoc(doc(db, "platform_media_config", "active"))
      .then((snap) => {
        if (snap.exists()) {
          const d = snap.data();
          if (d.provider) setMediaProvider(d.provider);
          if (d.uploadEndpointUrl) setMediaUploadEndpoint(String(d.uploadEndpointUrl));
          if (d.cdnBaseUrl) setMediaCdnBaseUrl(String(d.cdnBaseUrl));
          if (d.fallbackCdnUrl) setMediaFallbackCdnUrl(String(d.fallbackCdnUrl));
          if (d.maxVideoSizeMb) setMediaMaxVideoMb(String(d.maxVideoSizeMb));
          if (d.allowFirebaseFallback !== undefined) setMediaFallbackToFirebase(Boolean(d.allowFirebaseFallback));
        }
      })
      .catch(() => {});

    const unsubAudit = onSnapshot(
      query(collection(db, "admin_audit_logs"), orderBy("createdAtMillis", "desc"), limit(50)),
      (snap) => {
        const list = snap.docs
          .map((d) => {
            const v = d.data();
            return {
              id: d.id,
              actorName: String(v.adminName || v.actorName || "CEO"),
              affectedUserId: String(v.affectedUserId || ""),
              previousValue: String(v.previousValue || ""),
              newValue: String(v.newValue || ""),
              summary: String(v.summary || ""),
              actionType: String(v.actionType || ""),
              createdAtMillis: Number(v.createdAtMillis || 0),
            };
          })
          .filter((x) => x.actionType === "staff_rbac_update" || x.actionType.includes("permission"));
        setPermAuditLogs(list);
      },
      () => {}
    );

    return () => {
      u1();
      u2();
      unsubAudit();
    };
  }, []);

  const loadStaffIntoEditor = (rec: StaffRoleRecord) => {
    setTargetUserQuery(rec.userId);
    setRoleTitle(rec.roleTitle);
    setRoleType(rec.role || "admin");
    setActive(rec.active);
    setPerms({ ...DEFAULT_MATRIX, ...rec.permissions });
  };

  const applyRolePreset = (presetKey: string) => {
    const preset = ROLE_PRESETS[presetKey];
    if (!preset) return;
    setRoleType(presetKey);
    setRoleTitle(preset.title);
    setActive(true);
    setPerms({ ...DEFAULT_MATRIX, ...preset.perms });
  };

  const togglePerm = (key: StaffPermissionKey) => {
    setPerms((prev) => ({ ...prev, [key]: !prev[key] }));
  };

  const executeRbacSave = async (
    uidOrQuery: string,
    nextActive: boolean,
    nextRole: string,
    nextTitle: string,
    nextPerms: StaffPermissionMap
  ) => {
    const clean = uidOrQuery.trim();
    const matched = users.find(
      (u) => u.userId === clean || u.lalaId === clean || u.email.toLowerCase() === clean.toLowerCase()
    );
    const targetUid = matched ? matched.userId : clean;
    if (!targetUid) {
      setFeedback({ tone: "error", msg: "Enter a valid User ID, Lala ID, or Email first." });
      return;
    }

    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("ceoUpdateStaffRolePermissions", {
        targetUid,
        roleTitle: nextTitle,
        role: nextActive ? nextRole : "user",
        active: nextActive,
        permissions: nextActive ? nextPerms : DEFAULT_MATRIX,
      });
      setFeedback({
        tone: "success",
        msg: nextActive
          ? `Granted ${nextTitle} access (${Object.values(nextPerms).filter(Boolean).length}/14 permissions) to ${matched?.displayName || targetUid}. Enforced immediately.`
          : `Revoked Admin Panel access for ${matched?.displayName || targetUid}. Enforced immediately.`,
      });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "RBAC update failed." });
    } finally {
      setBusy(false);
    }
  };

  const handleSaveStaff = async (e: FormEvent) => {
    e.preventDefault();
    await executeRbacSave(targetUserQuery, active, roleType, roleTitle, perms);
  };

  const handleSaveMediaConfig = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setFeedback(null);
    try {
      const { db } = getFirebaseServices();
      await setDoc(
        doc(db, "platform_media_config", "active"),
        {
          provider: mediaProvider,
          uploadEndpointUrl: mediaUploadEndpoint.trim(),
          cdnBaseUrl: mediaCdnBaseUrl.trim(),
          fallbackCdnUrl: mediaFallbackCdnUrl.trim(),
          maxVideoSizeMb: Math.max(10, Math.min(500, Number(mediaMaxVideoMb) || 100)),
          allowFirebaseFallback: mediaFallbackToFirebase,
          updatedAtMillis: Date.now(),
          updatedAt: serverTimestamp(),
        },
        { merge: true }
      );
      setFeedback({
        tone: "success",
        msg: `Saved independent media storage configuration (${mediaProvider.toUpperCase()}). Video uploads and ExoPlayer playback now use this provider.`,
      });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Media config save failed." });
    } finally {
      setBusy(false);
    }
  };

  const handleSaveSettings = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setFeedback(null);
    try {
      const pct = Math.max(10, Math.min(90, Math.floor(Number(receiverRewardPercent) || 70)));
      await saveGlobalSettings({
        minWithdrawalPoints: Math.max(1000, Math.floor(Number(minWithdrawalPoints) || 10000)),
        receiverRewardPercent: pct,
        platformSharePercent: 100 - pct,
        announcementText: announcementText.trim().slice(0, 240),
        maintenanceMode,
        registrationOpen,
        partyRoomsEnabled,
        callsEnabled,
        requireFaceVerificationForLive,
        requireProfileAndCoverForLive,
      });
      setFeedback({
        tone: "success",
        msg: `Platform global settings synced live to appSettings/global — Gift Split: ${pct}/${100 - pct}, Party: ${partyRoomsEnabled ? "ON" : "OFF"}, Calls: ${callsEnabled ? "ON" : "OFF"}, Maintenance: ${maintenanceMode ? "ON" : "OFF"}.`,
      });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Settings save failed." });
    } finally {
      setBusy(false);
    }
  };

  const handleSavePaymentGateways = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setFeedback(null);
    try {
      await savePaymentGatewaySettings(gatewaySettings);
      setFeedback({
        tone: "success",
        msg: `Recharge channels updated live — Merchant: ${gatewaySettings.merchantEnabled ? "ON" : "OFF"}, Google Play: ${gatewaySettings.googlePlayEnabled ? "ON" : "OFF"}, Local Pay: ${gatewaySettings.localPayEnabled ? "ON" : "OFF"}.`,
      });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Recharge channels save failed." });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      {feedback && <FeedbackBanner message={feedback.msg} tone={feedback.tone} onDismiss={() => setFeedback(null)} />}

      <TabPills
        tabs={[
          { id: "rbac", label: "Permissions & Role Access", badge: staff.filter((s) => s.active).length },
          { id: "media", label: "Independent Video Storage & CDN" },
          { id: "settings", label: "Platform Economy Settings" },
        ]}
        active={tab}
        onChange={setTab}
      />

      {tab === "rbac" && (
        <div className="space-y-6">
          <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
            <LuxuryCard
              title="Grant or Revoke Staff Permissions (CEO Control)"
              subtitle="Real-time RBAC enforced across Admin UI, Firestore Security Rules & Cloud Functions"
              className="xl:col-span-7"
            >
              <form onSubmit={handleSaveStaff} className="space-y-4">
                <div className="flex flex-wrap gap-2">
                  {Object.entries(ROLE_PRESETS).map(([key, preset]) => (
                    <button
                      key={key}
                      type="button"
                      onClick={() => applyRolePreset(key)}
                      className={`rounded-lg border px-2.5 py-1 text-[11px] font-semibold transition ${
                        roleType === key
                          ? "border-[#F5C451] bg-[#F5C451]/15 text-[#FFE6A3]"
                          : "border-white/10 bg-[#0C0A12] text-zinc-300 hover:border-white/30"
                      }`}
                    >
                      {preset.label}
                    </button>
                  ))}
                </div>

                <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                  <div>
                    <label className="mb-1 block text-[11px] text-zinc-400">User ID / Lala ID / Email</label>
                    <input
                      required
                      value={targetUserQuery}
                      onChange={(e) => setTargetUserQuery(e.target.value)}
                      className={inputCls}
                      placeholder="UID, Lala ID, or Email"
                    />
                  </div>
                  <div>
                    <label className="mb-1 block text-[11px] text-zinc-400">Role Title</label>
                    <input value={roleTitle} onChange={(e) => setRoleTitle(e.target.value)} className={inputCls} />
                  </div>
                  <div>
                    <label className="mb-1 block text-[11px] text-zinc-400">System Role</label>
                    <select value={roleType} onChange={(e) => setRoleType(e.target.value)} className={selectCls}>
                      <option value="admin">Admin</option>
                      <option value="moderator">Moderator</option>
                      <option value="finance_manager">Finance Manager</option>
                      <option value="agency_manager">Agency Manager</option>
                      <option value="support">Support</option>
                      <option value="sub_admin">Sub-Admin</option>
                      <option value="bd_manager">BD Manager</option>
                      <option value="user">Revoke to Regular User</option>
                    </select>
                  </div>
                </div>

                <label className="flex items-center gap-2 text-xs font-semibold text-[#FFE6A3]">
                  <input type="checkbox" checked={active} onChange={(e) => setActive(e.target.checked)} />
                  Access Active (uncheck or click Revoke Access to remove Admin Website permissions immediately)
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

                <div className="flex flex-wrap gap-3">
                  <button
                    type="submit"
                    disabled={busy}
                    className="gold-btn flex items-center gap-2 rounded-xl px-5 py-2.5 text-xs"
                  >
                    <UserCheck className="h-4 w-4" /> Grant / Save Access
                  </button>
                  <button
                    type="button"
                    disabled={busy || !targetUserQuery.trim()}
                    onClick={() => executeRbacSave(targetUserQuery, false, "user", "Revoked Staff", DEFAULT_MATRIX)}
                    className="flex items-center gap-2 rounded-xl border border-red-500/40 bg-red-500/15 px-5 py-2.5 text-xs font-bold text-red-300 hover:bg-red-500/25 disabled:opacity-40"
                  >
                    <UserX className="h-4 w-4" /> Revoke Access
                  </button>
                </div>
              </form>
            </LuxuryCard>

            <LuxuryCard title={`Authorized Staff Directory (${staff.length})`} className="xl:col-span-5">
              <div className="space-y-2.5">
                {staff.map((s) => {
                  const count = Object.values(s.permissions).filter(Boolean).length;
                  return (
                    <div
                      key={s.userId}
                      className="flex flex-col gap-2 rounded-xl border border-white/10 bg-[#0C0A12] p-3 text-xs"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <div>
                          <div className="font-bold text-zinc-100">{s.userName}</div>
                          <div className="text-[10px] text-zinc-400">
                            {s.roleTitle} ({s.role}) • {count}/14 perms • {s.userEmail || s.userId}
                          </div>
                        </div>
                        <StatusPill status={s.active ? "active" : "revoked"} />
                      </div>
                      <div className="flex flex-wrap gap-2">
                        <button type="button" onClick={() => loadStaffIntoEditor(s)} className={btnSecondaryCls}>
                          <Shield className="mr-1 inline h-3 w-3" /> Edit Permissions
                        </button>
                        {s.active ? (
                          <button
                            type="button"
                            disabled={busy}
                            onClick={() => executeRbacSave(s.userId, false, "user", s.roleTitle, DEFAULT_MATRIX)}
                            className="rounded-lg border border-red-500/35 bg-red-500/10 px-2.5 py-1 text-[11px] font-semibold text-red-300 hover:bg-red-500/20"
                          >
                            Revoke Access
                          </button>
                        ) : (
                          <button
                            type="button"
                            disabled={busy}
                            onClick={() =>
                              executeRbacSave(
                                s.userId,
                                true,
                                s.role === "user" ? "admin" : s.role,
                                s.roleTitle || "Admin Manager",
                                count > 0 ? s.permissions : { ...DEFAULT_MATRIX, ...ROLE_PRESETS.support.perms }
                              )
                            }
                            className="rounded-lg border border-emerald-500/35 bg-emerald-500/10 px-2.5 py-1 text-[11px] font-semibold text-emerald-300 hover:bg-emerald-500/20"
                          >
                            Grant Access
                          </button>
                        )}
                      </div>
                    </div>
                  );
                })}
                {staff.length === 0 && (
                  <div className="py-10 text-center text-xs text-zinc-500">No sub-admins configured yet.</div>
                )}
              </div>
            </LuxuryCard>
          </div>

          <LuxuryCard
            title="Permission Grant & Revoke Audit History"
            subtitle="Immutable log of all CEO RBAC changes"
          >
            <div className="space-y-2">
              {permAuditLogs.slice(0, 15).map((log) => (
                <div
                  key={log.id}
                  className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-white/10 bg-[#0C0A12] px-3 py-2 text-xs"
                >
                  <div className="flex items-center gap-2">
                    <History className="h-3.5 w-3.5 text-[#F5C451]" />
                    <span className="font-semibold text-zinc-100">{log.summary}</span>
                  </div>
                  <div className="text-[10px] text-zinc-400">
                    {log.previousValue} → {log.newValue} •{" "}
                    {log.createdAtMillis ? new Date(log.createdAtMillis).toLocaleString() : "Just now"}
                  </div>
                </div>
              ))}
              {permAuditLogs.length === 0 && (
                <div className="py-6 text-center text-xs text-zinc-500">
                  Permission change logs will appear here whenever access is granted or revoked.
                </div>
              )}
            </div>
          </LuxuryCard>
        </div>
      )}

      {tab === "media" && (
        <LuxuryCard
          title="Firebase-Independent Media Storage & Video CDN Configuration"
          subtitle="Decouples uploaded Moments videos & reels from Firebase Storage (Cloudflare R2, AWS S3, or Custom HTTPS CDN)"
        >
          <form onSubmit={handleSaveMediaConfig} className="max-w-2xl space-y-4">
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              <div>
                <label className="mb-1 block text-xs text-zinc-400">Storage Provider</label>
                <select
                  value={mediaProvider}
                  onChange={(e) => setMediaProvider(e.target.value as typeof mediaProvider)}
                  className={selectCls}
                >
                  <option value="cloudflare_r2">Cloudflare R2 (S3-Compatible + Global CDN)</option>
                  <option value="aws_s3">Amazon S3 + CloudFront CDN</option>
                  <option value="custom_cdn">Custom HTTPS Object Storage / Presigned API</option>
                  <option value="firebase_fallback">Firebase Storage (Fallback Mode)</option>
                </select>
              </div>
              <div>
                <label className="mb-1 block text-xs text-zinc-400">Max Video Upload Size (MB)</label>
                <input
                  type="number"
                  min={10}
                  max={500}
                  value={mediaMaxVideoMb}
                  onChange={(e) => setMediaMaxVideoMb(e.target.value)}
                  className={inputCls}
                />
              </div>
            </div>
            <div>
              <label className="mb-1 block text-xs text-zinc-400">Presigned Upload Endpoint URL (HTTPS PUT/POST)</label>
              <input
                value={mediaUploadEndpoint}
                onChange={(e) => setMediaUploadEndpoint(e.target.value)}
                className={inputCls}
                placeholder="https://media-api.lalalive.app/v1/upload"
              />
            </div>
            <div>
              <label className="mb-1 block text-xs text-zinc-400">Primary CDN Playback Base URL</label>
              <input
                value={mediaCdnBaseUrl}
                onChange={(e) => setMediaCdnBaseUrl(e.target.value)}
                className={inputCls}
                placeholder="https://cdn.lalalive.app"
              />
            </div>
            <div>
              <label className="mb-1 block text-xs text-zinc-400">Fallback Mirror CDN Base URL (Optional)</label>
              <input
                value={mediaFallbackCdnUrl}
                onChange={(e) => setMediaFallbackCdnUrl(e.target.value)}
                className={inputCls}
                placeholder="https://mirror-cdn.lalalive.app"
              />
            </div>
            <label className="flex items-center gap-2 text-xs text-zinc-200">
              <input
                type="checkbox"
                checked={mediaFallbackToFirebase}
                onChange={(e) => setMediaFallbackToFirebase(e.target.checked)}
              />
              Automatically fall back to Firebase Storage if custom upload endpoint is unreachable
            </label>
            <button type="submit" disabled={busy} className="gold-btn flex items-center gap-2 rounded-xl px-6 py-2.5 text-xs">
              <HardDrive className="h-4 w-4" /> Save Media Storage Configuration
            </button>
          </form>
        </LuxuryCard>
      )}

      {tab === "settings" && (
        <div className="grid grid-cols-1 gap-6 xl:grid-cols-2">
          <LuxuryCard
            title="Recharge Channels ON/OFF Control"
            subtitle="Synced live to appSettings/paymentGateways — turn Google Play or Local Pay ON/OFF anytime"
          >
            <form onSubmit={handleSavePaymentGateways} className="space-y-4">
              <div className="space-y-2.5">
                <label className="flex cursor-pointer items-center justify-between rounded-xl border border-white/10 bg-[#0C0A12] px-4 py-3 text-xs">
                  <div>
                    <div className="font-bold text-zinc-100">Merchant (Official Coin Sellers)</div>
                    <div className="text-[11px] text-zinc-400">Default active channel for user coin top-ups</div>
                  </div>
                  <input
                    type="checkbox"
                    checked={gatewaySettings.merchantEnabled}
                    onChange={(e) =>
                      setGatewaySettings((prev) => ({ ...prev, merchantEnabled: e.target.checked }))
                    }
                    className="h-4 w-4 accent-[#F5C451]"
                  />
                </label>

                <label className="flex cursor-pointer items-center justify-between rounded-xl border border-white/10 bg-[#0C0A12] px-4 py-3 text-xs">
                  <div>
                    <div className="font-bold text-zinc-100">Google Play Recharge</div>
                    <div className="text-[11px] text-zinc-400">Off by default — enable when Play Billing SKUs are live</div>
                  </div>
                  <input
                    type="checkbox"
                    checked={gatewaySettings.googlePlayEnabled}
                    onChange={(e) =>
                      setGatewaySettings((prev) => ({ ...prev, googlePlayEnabled: e.target.checked }))
                    }
                    className="h-4 w-4 accent-[#F5C451]"
                  />
                </label>

                <label className="flex cursor-pointer items-center justify-between rounded-xl border border-white/10 bg-[#0C0A12] px-4 py-3 text-xs">
                  <div>
                    <div className="font-bold text-zinc-100">Local Pay Recharge</div>
                    <div className="text-[11px] text-zinc-400">Off by default — enable when Local Pay gateway API is connected</div>
                  </div>
                  <input
                    type="checkbox"
                    checked={gatewaySettings.localPayEnabled}
                    onChange={(e) =>
                      setGatewaySettings((prev) => ({ ...prev, localPayEnabled: e.target.checked }))
                    }
                    className="h-4 w-4 accent-[#F5C451]"
                  />
                </label>
              </div>

              {gatewaySettings.googlePlayEnabled && (
                <div>
                  <label className="mb-1 block text-xs text-zinc-400">Google Play Merchant / Account ID (Optional)</label>
                  <input
                    value={gatewaySettings.googlePlayMerchantId}
                    onChange={(e) =>
                      setGatewaySettings((prev) => ({ ...prev, googlePlayMerchantId: e.target.value }))
                    }
                    className={inputCls}
                    placeholder="GPA-MERCHANT-ID"
                  />
                </div>
              )}

              {gatewaySettings.localPayEnabled && (
                <div>
                  <label className="mb-1 block text-xs text-zinc-400">Local Pay Gateway API Base URL (Optional)</label>
                  <input
                    value={gatewaySettings.localPayApiBaseUrl}
                    onChange={(e) =>
                      setGatewaySettings((prev) => ({
                        ...prev,
                        localPayApiBaseUrl: e.target.value,
                        localPayWebhookConfigured: e.target.value.trim().length > 0,
                      }))
                    }
                    className={inputCls}
                    placeholder="https://pay-api.lalalive.app/v1"
                  />
                </div>
              )}

              <button
                type="submit"
                disabled={busy}
                className="gold-btn flex items-center gap-2 rounded-xl px-6 py-2.5 text-xs"
              >
                <Save className="h-4 w-4" /> Save Recharge Channels
              </button>
            </form>
          </LuxuryCard>

          <LuxuryCard title="Platform Global Economy Settings" subtitle="Synced live to appSettings/global">
            <form onSubmit={handleSaveSettings} className="space-y-4">
              <div>
                <label className="mb-1 block text-xs text-zinc-400">Global Announcement Ticker (Synced to Mobile App)</label>
                <input
                  type="text"
                  maxLength={240}
                  value={announcementText}
                  onChange={(e) => setAnnouncementText(e.target.value)}
                  className={inputCls}
                  placeholder="Official platform announcement banner..."
                />
              </div>
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                <div>
                  <label className="mb-1 block text-xs text-zinc-400">Minimum Host Withdrawal (Diamonds)</label>
                  <input
                    type="number"
                    min={1000}
                    value={minWithdrawalPoints}
                    onChange={(e) => setMinWithdrawalPoints(e.target.value)}
                    className={inputCls}
                  />
                </div>
                <div>
                  <label className="mb-1 block text-xs text-zinc-400">Host Gift Reward % (Platform gets remainder)</label>
                  <input
                    type="number"
                    min={10}
                    max={90}
                    value={receiverRewardPercent}
                    onChange={(e) => setReceiverRewardPercent(e.target.value)}
                    className={inputCls}
                  />
                </div>
              </div>
              <label className="flex cursor-pointer items-center justify-between rounded-xl border border-white/10 bg-[#0C0A12] px-4 py-3 text-xs">
                <div>
                  <div className="font-bold text-zinc-100">Party Rooms Enabled</div>
                  <div className="text-[11px] text-zinc-400">Allow users to start and join multi-seat Voice &amp; Video Party rooms</div>
                </div>
                <input
                  type="checkbox"
                  checked={partyRoomsEnabled}
                  onChange={(e) => setPartyRoomsEnabled(e.target.checked)}
                  className="h-4 w-4 accent-[#F5C451]"
                />
              </label>
              <label className="flex cursor-pointer items-center justify-between rounded-xl border border-white/10 bg-[#0C0A12] px-4 py-3 text-xs">
                <div>
                  <div className="font-bold text-zinc-100">1-on-1 Audio &amp; Video Calls Enabled</div>
                  <div className="text-[11px] text-zinc-400">Allow direct 1-on-1 calling across profiles and chats</div>
                </div>
                <input
                  type="checkbox"
                  checked={callsEnabled}
                  onChange={(e) => setCallsEnabled(e.target.checked)}
                  className="h-4 w-4 accent-[#F5C451]"
                />
              </label>
              <label className="flex cursor-pointer items-center justify-between rounded-xl border border-white/10 bg-[#0C0A12] px-4 py-3 text-xs">
                <div>
                  <div className="font-bold text-zinc-100">New User Registration Open</div>
                  <div className="text-[11px] text-zinc-400">OFF = Only existing registered users and CEO can sign in</div>
                </div>
                <input
                  type="checkbox"
                  checked={registrationOpen}
                  onChange={(e) => setRegistrationOpen(e.target.checked)}
                  className="h-4 w-4 accent-[#F5C451]"
                />
              </label>
              <label className="flex cursor-pointer items-center justify-between rounded-xl border border-white/10 bg-[#0C0A12] px-4 py-3 text-xs">
                <div>
                  <div className="font-bold text-zinc-100">Require Face Verification Before Going Live</div>
                  <div className="text-[11px] text-zinc-400">OFF = Hosts turn Live ON directly; turn ON anytime when Face ID is ready</div>
                </div>
                <input
                  type="checkbox"
                  checked={requireFaceVerificationForLive}
                  onChange={(e) => setRequireFaceVerificationForLive(e.target.checked)}
                  className="h-4 w-4 accent-[#F5C451]"
                />
              </label>
              <label className="flex cursor-pointer items-center justify-between rounded-xl border border-white/10 bg-[#0C0A12] px-4 py-3 text-xs">
                <div>
                  <div className="font-bold text-zinc-100">Require Profile Photo &amp; Live Cover Before Live</div>
                  <div className="text-[11px] text-zinc-400">OFF = Direct Live start without photo checklist; turn ON anytime</div>
                </div>
                <input
                  type="checkbox"
                  checked={requireProfileAndCoverForLive}
                  onChange={(e) => setRequireProfileAndCoverForLive(e.target.checked)}
                  className="h-4 w-4 accent-[#F5C451]"
                />
              </label>
              <label className="flex cursor-pointer items-center justify-between rounded-xl border border-rose-500/30 bg-rose-500/10 px-4 py-3 text-xs">
                <div>
                  <div className="font-bold text-rose-200">Global Maintenance Mode</div>
                  <div className="text-[11px] text-rose-300/80">Shows maintenance gate to non-CEO mobile users immediately</div>
                </div>
                <input
                  type="checkbox"
                  checked={maintenanceMode}
                  onChange={(e) => setMaintenanceMode(e.target.checked)}
                  className="h-4 w-4 accent-rose-500"
                />
              </label>
              <button type="submit" disabled={busy} className="gold-btn flex items-center gap-2 rounded-xl px-6 py-2.5 text-xs">
                <Save className="h-4 w-4" /> Save Global Settings
              </button>
            </form>
          </LuxuryCard>
        </div>
      )}
    </div>
  );
}

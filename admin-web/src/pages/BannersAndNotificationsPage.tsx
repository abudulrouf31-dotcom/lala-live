import { useEffect, useState, type ChangeEvent, type FormEvent } from "react";
import { Image as ImageIcon, Megaphone, Radio, Trash2, Upload, Power } from "lucide-react";
import {
  callCloudFn,
  deletePromoBanner,
  publishOfficialAnnouncement,
  savePromoBanner,
  subscribeAnnouncements,
  subscribeLiveRooms,
  subscribePromoBanners,
  terminateLiveRoom,
  uploadAdminMediaFile,
} from "../lib/adminService";
import type { LiveRoomRecord, OfficialAnnouncementRecord, PromoBannerRecord } from "../types/admin";
import {
  FeedbackBanner,
  LuxuryCard,
  StatTile,
  StatusPill,
  TabPills,
  btnDangerCls,
  btnSecondaryCls,
  formatNumber,
  formatTime,
  inputCls,
  selectCls,
} from "../components/UiPrimitives";

type ContentTab = "banners" | "broadcast" | "rooms";

export function BannersAndNotificationsPage() {
  const [tab, setTab] = useState<ContentTab>("banners");
  const [banners, setBanners] = useState<PromoBannerRecord[]>([]);
  const [announcements, setAnnouncements] = useState<OfficialAnnouncementRecord[]>([]);
  const [rooms, setRooms] = useState<LiveRoomRecord[]>([]);
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ tone: "success" | "error"; msg: string } | null>(null);

  // Banner Studio form
  const [bnTitle, setBnTitle] = useState("");
  const [bnSubtitle, setBnSubtitle] = useState("");
  const [bnPlacement, setBnPlacement] = useState("all");
  const [bnAudience, setBnAudience] = useState("all");
  const [bnPriority, setBnPriority] = useState("80");
  const [bnMediaUrl, setBnMediaUrl] = useState("");
  const [bnTarget, setBnTarget] = useState("");
  const [bnStart, setBnStart] = useState("");
  const [bnEnd, setBnEnd] = useState("");

  // Broadcast form
  const [bcTitle, setBcTitle] = useState("");
  const [bcMessage, setBcMessage] = useState("");
  const [bcAudience, setBcAudience] = useState("all");
  const [bcPriority, setBcPriority] = useState("high");
  const [bcTargetUid, setBcTargetUid] = useState("");
  const [bcPinned, setBcPinned] = useState(true);

  useEffect(() => {
    const u1 = subscribePromoBanners(setBanners);
    const u2 = subscribeAnnouncements(setAnnouncements);
    const u3 = subscribeLiveRooms(setRooms);
    return () => {
      u1();
      u2();
      u3();
    };
  }, []);

  const handleBannerUpload = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setBusy(true);
    try {
      const url = await uploadAdminMediaFile("banners", file);
      setBnMediaUrl(url);
      setFeedback({ tone: "success", msg: `Uploaded banner image ${file.name}.` });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Upload failed." });
    } finally {
      setBusy(false);
    }
  };

  const handleCreateBanner = async (e: FormEvent) => {
    e.preventDefault();
    if (!bnTitle.trim()) return;
    setBusy(true);
    setFeedback(null);
    try {
      await savePromoBanner({
        title: bnTitle,
        subtitle: bnSubtitle,
        placement: bnPlacement,
        placements: [bnPlacement],
        targetAudience: bnAudience,
        priority: Number(bnPriority) || 50,
        mediaUrl: bnMediaUrl,
        thumbnailUrl: bnMediaUrl,
        actionTarget: bnTarget,
        startDate: bnStart,
        endDate: bnEnd,
        active: true,
      });
      setBnTitle("");
      setBnSubtitle("");
      setBnMediaUrl("");
      setFeedback({ tone: "success", msg: "Global banner published live to promoBanners (CDN-fed to Android app)." });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Banner creation failed." });
    } finally {
      setBusy(false);
    }
  };

  const toggleBannerActive = async (b: PromoBannerRecord) => {
    setBusy(true);
    try {
      await savePromoBanner({ ...b, active: !b.active });
      setFeedback({ tone: "success", msg: `Banner "${b.title}" ${!b.active ? "activated" : "paused"}.` });
    } finally {
      setBusy(false);
    }
  };

  const handleDeleteBanner = async (id: string) => {
    setBusy(true);
    try {
      await deletePromoBanner(id);
      setFeedback({ tone: "success", msg: "Banner deleted." });
    } finally {
      setBusy(false);
    }
  };

  const handleBroadcast = async (e: FormEvent) => {
    e.preventDefault();
    if (!bcTitle.trim() || !bcMessage.trim()) return;
    setBusy(true);
    setFeedback(null);
    let cloudDelivered = false;
    try {
      await callCloudFn("ceoBroadcastSystemNotification", {
        title: bcTitle,
        message: bcMessage,
        audience: bcAudience,
        priority: bcPriority,
        targetUid: bcTargetUid.trim(),
        pinned: bcPinned,
      });
      cloudDelivered = true;
    } catch {
      // Cloud Function may not be deployed yet — fall back to direct officialAnnouncements write for global announcements
    }
    try {
      if (!cloudDelivered || bcAudience === "all") {
        await publishOfficialAnnouncement({
          title: bcTitle,
          body: bcMessage,
          actionLabel: "Check for Details",
          actionTarget: "gift_center",
        });
      }
      setBcTitle("");
      setBcMessage("");
      setBcTargetUid("");
      setFeedback({
        tone: "success",
        msg: cloudDelivered
          ? "System broadcast notification & Official Announcement published live to all Android users."
          : "Published live to Official Announcements (deploy Cloud Functions to also dispatch background FCM pushes).",
      });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Broadcast failed." });
    } finally {
      setBusy(false);
    }
  };

  const handleEndRoom = async (roomId: string) => {
    setBusy(true);
    try {
      await terminateLiveRoom(roomId, "Closed from CEO Admin Website");
      setFeedback({ tone: "success", msg: `Terminated live room ${roomId}.` });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      {feedback && <FeedbackBanner message={feedback.msg} tone={feedback.tone} onDismiss={() => setFeedback(null)} />}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <StatTile label="Active Global Banners" value={banners.filter((b) => b.active).length} hint={`${formatNumber(banners.reduce((s, b) => s + b.impressions, 0))} impressions`} icon={<ImageIcon className="h-5 w-5" />} />
        <StatTile label="Official Broadcasts" value={announcements.length} icon={<Megaphone className="h-5 w-5" />} tone="sky" />
        <StatTile label="Active Live Rooms" value={rooms.length} icon={<Radio className="h-5 w-5" />} tone="emerald" />
      </div>

      <TabPills
        tabs={[
          { id: "banners", label: "Global Banner Studio", badge: banners.filter((b) => b.active).length },
          { id: "broadcast", label: "Broadcast System Notifications", badge: announcements.length },
          { id: "rooms", label: "Live Room Moderation", badge: rooms.length },
        ]}
        active={tab}
        onChange={setTab}
      />

      {tab === "banners" && (
        <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
          <LuxuryCard title="Publish Global Banner" className="xl:col-span-4">
            <form onSubmit={handleCreateBanner} className="space-y-3">
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Title</label>
                <input required value={bnTitle} onChange={(e) => setBnTitle(e.target.value)} className={inputCls} placeholder="Ramadan Grand PK Tournament" />
              </div>
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Subtitle</label>
                <input value={bnSubtitle} onChange={(e) => setBnSubtitle(e.target.value)} className={inputCls} placeholder="Win 5,000,000 Gold Coins" />
              </div>
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Placement</label>
                  <select value={bnPlacement} onChange={(e) => setBnPlacement(e.target.value)} className={selectCls}>
                    <option value="all">All Screens</option>
                    <option value="home">Home Feed</option>
                    <option value="live">Live Lobby</option>
                    <option value="party">Party Rooms</option>
                    <option value="profile">Profile</option>
                  </select>
                </div>
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Audience</label>
                  <select value={bnAudience} onChange={(e) => setBnAudience(e.target.value)} className={selectCls}>
                    <option value="all">All Users</option>
                    <option value="hosts">Hosts</option>
                    <option value="agents">Agents</option>
                    <option value="vip">VIP Only</option>
                  </select>
                </div>
              </div>
              <div className="grid grid-cols-3 gap-2">
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Priority</label>
                  <input type="number" value={bnPriority} onChange={(e) => setBnPriority(e.target.value)} className={inputCls} />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Start</label>
                  <input type="date" value={bnStart} onChange={(e) => setBnStart(e.target.value)} className={inputCls} />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">End</label>
                  <input type="date" value={bnEnd} onChange={(e) => setBnEnd(e.target.value)} className={inputCls} />
                </div>
              </div>
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Banner Image / Video URL</label>
                <input value={bnMediaUrl} onChange={(e) => setBnMediaUrl(e.target.value)} className={inputCls} placeholder="https://..." />
                <label className={`${btnSecondaryCls} mt-2 w-full cursor-pointer`}>
                  <Upload className="h-3.5 w-3.5" /> Upload Banner To Storage
                  <input type="file" accept="image/*,video/*" className="hidden" onChange={handleBannerUpload} />
                </label>
              </div>
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Action Deep Link / Target</label>
                <input value={bnTarget} onChange={(e) => setBnTarget(e.target.value)} className={inputCls} placeholder="store | wallet | https://..." />
              </div>
              <button type="submit" disabled={busy} className="gold-btn w-full rounded-xl py-2.5 text-xs">
                Publish Banner
              </button>
            </form>
          </LuxuryCard>

          <LuxuryCard title={`Global Banners (${banners.length})`} className="xl:col-span-8">
            <div className="space-y-3">
              {banners.map((b) => (
                <div key={b.id} className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-white/10 bg-[#0C0A12] p-3">
                  <div className="flex items-center gap-3">
                    {b.mediaUrl ? (
                      <img src={b.mediaUrl} alt={b.title} className="h-14 w-24 rounded-lg object-cover" />
                    ) : (
                      <div className="flex h-14 w-24 items-center justify-center rounded-lg bg-white/5 text-zinc-500">
                        <ImageIcon className="h-5 w-5" />
                      </div>
                    )}
                    <div className="text-xs">
                      <div className="font-bold text-[#FFE6A3]">{b.title}</div>
                      <div className="text-[11px] text-zinc-400">
                        {b.placement.toUpperCase()} • Priority {b.priority} • {formatNumber(b.impressions)} views / {formatNumber(b.clicks)} clicks
                      </div>
                    </div>
                  </div>
                  <div className="flex items-center gap-2">
                    <StatusPill status={b.active ? "active" : "paused"} />
                    <button type="button" disabled={busy} onClick={() => toggleBannerActive(b)} className={btnSecondaryCls}>
                      {b.active ? "Pause" : "Activate"}
                    </button>
                    <button type="button" disabled={busy} onClick={() => handleDeleteBanner(b.id)} className={btnDangerCls} aria-label="Delete banner">
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              ))}
              {banners.length === 0 && <div className="py-8 text-center text-xs text-zinc-500">No banners created yet.</div>}
            </div>
          </LuxuryCard>
        </div>
      )}

      {tab === "broadcast" && (
        <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
          <LuxuryCard title="Broadcast System Notification" className="xl:col-span-5">
            <form onSubmit={handleBroadcast} className="space-y-3">
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Announcement Title</label>
                <input required value={bcTitle} onChange={(e) => setBcTitle(e.target.value)} className={inputCls} placeholder="Important Platform Update" />
              </div>
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Message</label>
                <textarea required rows={4} value={bcMessage} onChange={(e) => setBcMessage(e.target.value)} className={inputCls} placeholder="Write official notice..." />
              </div>
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Audience</label>
                  <select value={bcAudience} onChange={(e) => setBcAudience(e.target.value)} className={selectCls}>
                    <option value="all">All Users</option>
                    <option value="hosts">All Hosts</option>
                    <option value="agents">All Agencies</option>
                    <option value="coin_sellers">Coin Sellers</option>
                  </select>
                </div>
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Priority</label>
                  <select value={bcPriority} onChange={(e) => setBcPriority(e.target.value)} className={selectCls}>
                    <option value="high">High (Alert)</option>
                    <option value="normal">Normal</option>
                    <option value="urgent">Urgent</option>
                  </select>
                </div>
              </div>
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Optional Direct Target UID (leave blank for global)</label>
                <input value={bcTargetUid} onChange={(e) => setBcTargetUid(e.target.value)} className={inputCls} placeholder="Optional single user UID" />
              </div>
              <label className="flex items-center gap-2 text-xs text-zinc-300">
                <input type="checkbox" checked={bcPinned} onChange={(e) => setBcPinned(e.target.checked)} />
                Pin announcement to top of inbox
              </label>
              <button type="submit" disabled={busy} className="gold-btn w-full rounded-xl py-2.5 text-xs">
                Publish System Broadcast
              </button>
            </form>
          </LuxuryCard>

          <LuxuryCard title={`Broadcast History (${announcements.length})`} className="xl:col-span-7">
            <div className="space-y-2.5">
              {announcements.map((a) => (
                <div key={a.id} className="rounded-xl border border-white/10 bg-[#0C0A12] p-3.5 text-xs">
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-bold text-[#FFE6A3]">{a.title}</span>
                    <StatusPill status={a.priority} />
                  </div>
                  <p className="mt-1.5 text-zinc-300">{a.body}</p>
                  <div className="mt-2 text-[10px] text-zinc-500">
                    Audience: {a.audience.toUpperCase()} • By {a.createdByName} • {formatTime(a.createdAtMillis)}
                  </div>
                </div>
              ))}
            </div>
          </LuxuryCard>
        </div>
      )}

      {tab === "rooms" && (
        <LuxuryCard title={`Live Rooms Active Now (${rooms.length})`}>
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">Room</th>
                  <th className="py-2 pr-3">Host</th>
                  <th className="py-2 pr-3 text-right">Viewers</th>
                  <th className="py-2 pr-3 text-right">Gift Coins</th>
                  <th className="py-2 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {rooms.map((r) => (
                  <tr key={r.id}>
                    <td className="py-2.5 pr-3 font-semibold text-zinc-100">{r.title}</td>
                    <td className="py-2.5 pr-3 text-zinc-300">{r.hostName}</td>
                    <td className="font-mono-num py-2.5 pr-3 text-right text-emerald-300">{formatNumber(r.viewerCount)}</td>
                    <td className="font-mono-num py-2.5 pr-3 text-right text-[#F5C451]">{formatNumber(r.totalGiftCoins)}</td>
                    <td className="py-2.5 text-right">
                      <button type="button" disabled={busy} onClick={() => handleEndRoom(r.id)} className={btnDangerCls}>
                        <Power className="h-3.5 w-3.5" /> Force Close Room
                      </button>
                    </td>
                  </tr>
                ))}
                {rooms.length === 0 && (
                  <tr><td colSpan={5} className="py-8 text-center text-zinc-500">No active live rooms right now.</td></tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      )}
    </div>
  );
}

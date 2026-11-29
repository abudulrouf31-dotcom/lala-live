import { useEffect, useState, type ChangeEvent, type FormEvent } from "react";
import { Gift, Sparkles, Send, Upload } from "lucide-react";
import {
  callCloudFn,
  saveGiftCatalogItem,
  saveVirtualStoreItem,
  subscribeGiftCatalog,
  subscribeUsers,
  subscribeVirtualItems,
  uploadAdminMediaFile,
} from "../lib/adminService";
import type { AdminUserProfile, GiftCatalogRecord, VirtualItemRecord } from "../types/admin";
import {
  FeedbackBanner,
  LuxuryCard,
  StatTile,
  StatusPill,
  TabPills,
  btnSecondaryCls,
  formatNumber,
  inputCls,
  selectCls,
} from "../components/UiPrimitives";

type StoreTab = "gifts" | "items" | "assign";

export function VirtualStoreAndGiftsPage() {
  const [tab, setTab] = useState<StoreTab>("items");
  const [gifts, setGifts] = useState<GiftCatalogRecord[]>([]);
  const [items, setItems] = useState<VirtualItemRecord[]>([]);
  const [users, setUsers] = useState<AdminUserProfile[]>([]);
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ tone: "success" | "error"; msg: string } | null>(null);

  // Gift editor state
  const [giftName, setGiftName] = useState("");
  const [giftEmoji, setGiftEmoji] = useState("👑");
  const [giftCategory, setGiftCategory] = useState("Luxury");
  const [giftPrice, setGiftPrice] = useState("1000");
  const [giftHostPct, setGiftHostPct] = useState("70");
  const [giftAnimUrl, setGiftAnimUrl] = useState("");

  // Virtual item creator state (Frames, Entry Effects, Badges, Bags, Unique IDs)
  const [itemName, setItemName] = useState("");
  const [itemType, setItemType] = useState("profile_frame");
  const [itemRarity, setItemRarity] = useState("legendary");
  const [itemPrice, setItemPrice] = useState("50000");
  const [itemDuration, setItemDuration] = useState("30");
  const [itemAssetUrl, setItemAssetUrl] = useState("");
  const [itemFormat, setItemFormat] = useState("png");
  const [itemDesc, setItemDesc] = useState("");

  // Assign item to User ID
  const [assignUserQuery, setAssignUserQuery] = useState("");
  const [assignItemId, setAssignItemId] = useState("");
  const [assignDurationDays, setAssignDurationDays] = useState("30");
  const [assignPaid, setAssignPaid] = useState(false);
  const [assignChargeCoins, setAssignChargeCoins] = useState("0");

  useEffect(() => {
    const u1 = subscribeGiftCatalog(setGifts);
    const u2 = subscribeVirtualItems(setItems);
    const u3 = subscribeUsers(200, setUsers);
    return () => {
      u1();
      u2();
      u3();
    };
  }, []);

  const handleUploadAsset = async (e: ChangeEvent<HTMLInputElement>, target: "gift" | "item") => {
    const file = e.target.files?.[0];
    if (!file) return;
    setBusy(true);
    setFeedback(null);
    try {
      const url = await uploadAdminMediaFile(target === "gift" ? "gifts" : "virtual_items", file);
      if (target === "gift") setGiftAnimUrl(url);
      else {
        setItemAssetUrl(url);
        const ext = file.name.split(".").pop()?.toLowerCase() || "png";
        setItemFormat(ext);
      }
      setFeedback({ tone: "success", msg: `Uploaded ${file.name} to Firebase Storage.` });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Asset upload failed." });
    } finally {
      setBusy(false);
    }
  };

  const handleSaveGift = async (e: FormEvent) => {
    e.preventDefault();
    if (!giftName.trim()) return;
    setBusy(true);
    setFeedback(null);
    try {
      const hostPct = Math.max(1, Math.min(95, Number(giftHostPct) || 70));
      await saveGiftCatalogItem({
        name: giftName,
        emoji: giftEmoji,
        category: giftCategory,
        priceCoins: Number(giftPrice) || 100,
        receiverRewardPercent: hostPct,
        platformSharePercent: 100 - hostPct,
        animationUrl: giftAnimUrl,
        active: true,
      });
      setGiftName("");
      setGiftAnimUrl("");
      setFeedback({ tone: "success", msg: "Gift saved to live giftsCatalog." });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Failed to save gift." });
    } finally {
      setBusy(false);
    }
  };

  const handleSaveVirtualItem = async (e: FormEvent) => {
    e.preventDefault();
    if (!itemName.trim()) return;
    setBusy(true);
    setFeedback(null);
    try {
      const categoryMap: Record<string, string> = {
        profile_frame: "profile_frames",
        id_frame: "id_frames",
        live_frame: "live_frames",
        entry_animation: "entry_effects",
        badge: "badges",
        bag_item: "bags",
        unique_id: "unique_ids",
      };
      const id = await saveVirtualStoreItem({
        name: itemName,
        description: itemDesc,
        itemType,
        category: categoryMap[itemType] || "profile_frames",
        assetUrl: itemAssetUrl,
        previewUrl: itemAssetUrl,
        fileFormat: itemFormat,
        rarity: itemRarity,
        priceCoins: Number(itemPrice) || 0,
        durationDays: Number(itemDuration) || 0,
        active: true,
        storeVisible: true,
      });
      setItemName("");
      setItemDesc("");
      setItemAssetUrl("");
      setFeedback({ tone: "success", msg: `Published store item ${id} to virtual_items.` });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Failed to publish virtual item." });
    } finally {
      setBusy(false);
    }
  };

  const handleAssignToUser = async (e: FormEvent) => {
    e.preventDefault();
    const clean = assignUserQuery.trim();
    const matched = users.find((u) => u.userId === clean || u.lalaId === clean || u.email.toLowerCase() === clean.toLowerCase());
    const targetUid = matched ? matched.userId : clean;
    if (!targetUid || !assignItemId) return;
    setBusy(true);
    setFeedback(null);
    try {
      const days = Math.max(0, Math.floor(Number(assignDurationDays) || 0));
      await callCloudFn("assignVirtualItemByCeo", {
        targetUid,
        itemId: assignItemId,
        durationDays: days,
        durationLabel: days === 0 ? "Permanent" : `${days} Days`,
        isPaidAssignment: assignPaid,
        chargeCoins: assignPaid ? Math.max(0, Math.floor(Number(assignChargeCoins) || 0)) : 0,
        autoEquip: true,
      });
      setFeedback({ tone: "success", msg: `Assigned item ${assignItemId} to ${targetUid} and auto-equipped.` });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Item assignment failed." });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      {feedback && <FeedbackBanner message={feedback.msg} tone={feedback.tone} onDismiss={() => setFeedback(null)} />}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <StatTile label="Active Gifts" value={gifts.filter((g) => g.active).length} icon={<Gift className="h-5 w-5" />} />
        <StatTile label="Store Frames / Entries / Items" value={items.length} icon={<Sparkles className="h-5 w-5" />} tone="emerald" />
        <StatTile label="Total Store Purchases" value={items.reduce((s, i) => s + i.purchaseCount, 0)} icon={<Send className="h-5 w-5" />} tone="sky" />
      </div>

      <TabPills
        tabs={[
          { id: "items", label: "Frames, Entries, Bags, Badges & Unique IDs", badge: items.length },
          { id: "gifts", label: "Gift Catalog Management", badge: gifts.length },
          { id: "assign", label: "Assign Virtual Item To User ID" },
        ]}
        active={tab}
        onChange={setTab}
      />

      {tab === "items" && (
        <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
          <LuxuryCard title="Create / Publish Virtual Store Item" className="xl:col-span-4">
            <form onSubmit={handleSaveVirtualItem} className="space-y-3">
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Item Name</label>
                <input required value={itemName} onChange={(e) => setItemName(e.target.value)} className={inputCls} placeholder="Royal Phoenix Gold Frame" />
              </div>
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Category / Type</label>
                  <select value={itemType} onChange={(e) => setItemType(e.target.value)} className={selectCls}>
                    <option value="profile_frame">Profile Frame</option>
                    <option value="id_frame">ID Card Frame</option>
                    <option value="live_frame">Live Room Frame</option>
                    <option value="entry_animation">Entry Effect</option>
                    <option value="badge">Premium Badge</option>
                    <option value="bag_item">Bag / Ride</option>
                    <option value="unique_id">Unique ID</option>
                  </select>
                </div>
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Rarity</label>
                  <select value={itemRarity} onChange={(e) => setItemRarity(e.target.value)} className={selectCls}>
                    <option value="common">Common</option>
                    <option value="rare">Rare</option>
                    <option value="epic">Epic</option>
                    <option value="legendary">Legendary</option>
                    <option value="mythic">Mythic</option>
                  </select>
                </div>
              </div>
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Price (Coins)</label>
                  <input type="number" min={0} value={itemPrice} onChange={(e) => setItemPrice(e.target.value)} className={inputCls} />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Duration (Days, 0=Perm)</label>
                  <input type="number" min={0} value={itemDuration} onChange={(e) => setItemDuration(e.target.value)} className={inputCls} />
                </div>
              </div>
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Asset URL (PNG / GIF / WebP / SVGA / MP4)</label>
                <input value={itemAssetUrl} onChange={(e) => setItemAssetUrl(e.target.value)} className={inputCls} placeholder="https://..." />
                <label className={`${btnSecondaryCls} mt-2 w-full cursor-pointer`}>
                  <Upload className="h-3.5 w-3.5" /> Upload File To Firebase Storage
                  <input type="file" className="hidden" onChange={(e) => handleUploadAsset(e, "item")} />
                </label>
              </div>
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Description</label>
                <input value={itemDesc} onChange={(e) => setItemDesc(e.target.value)} className={inputCls} placeholder="Luxury VIP cosmetic..." />
              </div>
              <button type="submit" disabled={busy} className="gold-btn w-full rounded-xl py-2.5 text-xs">
                Publish Store Item
              </button>
            </form>
          </LuxuryCard>

          <LuxuryCard title={`Virtual Store Library (${items.length})`} className="xl:col-span-8">
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
              {items.map((it) => (
                <div key={it.itemId} className="flex items-center gap-3 rounded-xl border border-white/10 bg-[#0C0A12] p-3">
                  {it.previewUrl ? (
                    <img src={it.previewUrl} alt={it.name} className="h-14 w-14 rounded-xl border border-[#F5C451]/30 object-cover" />
                  ) : (
                    <div className="flex h-14 w-14 items-center justify-center rounded-xl bg-[#F5C451]/15 text-[#F5C451]">
                      <Sparkles className="h-5 w-5" />
                    </div>
                  )}
                  <div className="min-w-0 flex-1 text-xs">
                    <div className="truncate font-bold text-[#FFE6A3]">{it.name}</div>
                    <div className="font-mono-num text-[10px] text-zinc-400">
                      {it.itemId} • {it.itemType} • {it.rarity.toUpperCase()}
                    </div>
                    <div className="mt-1 flex items-center justify-between">
                      <span className="font-mono-num font-bold text-[#F5C451]">{formatNumber(it.priceCoins)} 🪙</span>
                      <StatusPill status={it.active ? "active" : "inactive"} />
                    </div>
                  </div>
                </div>
              ))}
              {items.length === 0 && <div className="col-span-2 py-8 text-center text-xs text-zinc-500">No virtual store items published yet.</div>}
            </div>
          </LuxuryCard>
        </div>
      )}

      {tab === "gifts" && (
        <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
          <LuxuryCard title="Add / Update Live Room Gift" className="xl:col-span-4">
            <form onSubmit={handleSaveGift} className="space-y-3">
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Gift Name</label>
                <input required value={giftName} onChange={(e) => setGiftName(e.target.value)} className={inputCls} placeholder="Royal Supercar" />
              </div>
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Emoji / Icon</label>
                  <input value={giftEmoji} onChange={(e) => setGiftEmoji(e.target.value)} className={inputCls} />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Category</label>
                  <input value={giftCategory} onChange={(e) => setGiftCategory(e.target.value)} className={inputCls} />
                </div>
              </div>
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Price (Coins)</label>
                  <input type="number" min={1} value={giftPrice} onChange={(e) => setGiftPrice(e.target.value)} className={inputCls} />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Host Share %</label>
                  <input type="number" min={1} max={95} value={giftHostPct} onChange={(e) => setGiftHostPct(e.target.value)} className={inputCls} />
                </div>
              </div>
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Animation / Media URL</label>
                <input value={giftAnimUrl} onChange={(e) => setGiftAnimUrl(e.target.value)} className={inputCls} placeholder="https://..." />
                <label className={`${btnSecondaryCls} mt-2 w-full cursor-pointer`}>
                  <Upload className="h-3.5 w-3.5" /> Upload Gift Media
                  <input type="file" className="hidden" onChange={(e) => handleUploadAsset(e, "gift")} />
                </label>
              </div>
              <button type="submit" disabled={busy} className="gold-btn w-full rounded-xl py-2.5 text-xs">
                Save Live Gift
              </button>
            </form>
          </LuxuryCard>

          <LuxuryCard title={`Live Gift Catalog (${gifts.length})`} className="xl:col-span-8">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead>
                  <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                    <th className="py-2 pr-3">Gift</th>
                    <th className="py-2 pr-3">Category</th>
                    <th className="py-2 pr-3 text-right">Price</th>
                    <th className="py-2 pr-3 text-right">Host / Platform Split</th>
                    <th className="py-2 text-right">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-white/6">
                  {gifts.map((g) => (
                    <tr key={g.id}>
                      <td className="py-2.5 pr-3 font-semibold text-zinc-100">{g.emoji} {g.name}</td>
                      <td className="py-2.5 pr-3 text-zinc-400">{g.category}</td>
                      <td className="font-mono-num py-2.5 pr-3 text-right font-bold text-[#F5C451]">{formatNumber(g.priceCoins)} 🪙</td>
                      <td className="font-mono-num py-2.5 pr-3 text-right text-zinc-300">{g.receiverRewardPercent}% / {g.platformSharePercent}%</td>
                      <td className="py-2.5 text-right"><StatusPill status={g.active ? "active" : "inactive"} /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </LuxuryCard>
        </div>
      )}

      {tab === "assign" && (
        <LuxuryCard
          title="Direct CEO Virtual Item Assignment"
          subtitle="Assign any Frame, Entry Effect, Badge, or Unique ID directly by User ID / Lala ID via assignVirtualItemByCeo"
        >
          <form onSubmit={handleAssignToUser} className="grid grid-cols-1 gap-4 md:grid-cols-2">
            <div>
              <label className="mb-1 block text-[11px] text-zinc-400">Target User ID / Lala ID</label>
              <input required value={assignUserQuery} onChange={(e) => setAssignUserQuery(e.target.value)} className={inputCls} placeholder="Lala ID or UID" />
            </div>
            <div>
              <label className="mb-1 block text-[11px] text-zinc-400">Virtual Store Item</label>
              <select required value={assignItemId} onChange={(e) => setAssignItemId(e.target.value)} className={selectCls}>
                <option value="">Select item...</option>
                {items.map((it) => (
                  <option key={it.itemId} value={it.itemId}>
                    {it.name} ({it.itemId} • {it.itemType})
                  </option>
                ))}
              </select>
            </div>
            <div>
              <label className="mb-1 block text-[11px] text-zinc-400">Duration Days (0 = Permanent)</label>
              <input type="number" min={0} value={assignDurationDays} onChange={(e) => setAssignDurationDays(e.target.value)} className={inputCls} />
            </div>
            <div className="flex items-end gap-3">
              <label className="flex items-center gap-2 text-xs text-zinc-300">
                <input type="checkbox" checked={assignPaid} onChange={(e) => setAssignPaid(e.target.checked)} />
                Deduct Coins?
              </label>
              {assignPaid && (
                <input
                  type="number"
                  min={0}
                  value={assignChargeCoins}
                  onChange={(e) => setAssignChargeCoins(e.target.value)}
                  placeholder="Charge coins"
                  className={inputCls}
                />
              )}
            </div>
            <div className="md:col-span-2">
              <button type="submit" disabled={busy} className="gold-btn rounded-xl px-6 py-2.5 text-xs">
                Assign & Auto-Equip Item
              </button>
            </div>
          </form>
        </LuxuryCard>
      )}
    </div>
  );
}

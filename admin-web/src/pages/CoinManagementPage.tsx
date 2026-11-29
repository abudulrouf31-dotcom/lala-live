import { useEffect, useState, type FormEvent } from "react";
import { Coins, PlusCircle, MinusCircle, Store, Receipt, CheckCircle2, XCircle, Download } from "lucide-react";
import {
  callCloudFn,
  exportRowsToCsv,
  reviewCoinRecharge,
  subscribeCoinRecharges,
  subscribeCoinSellers,
  subscribeEconomyLedger,
  subscribeUsers,
} from "../lib/adminService";
import type { AdminUserProfile, CoinRechargeRecord, CoinSellerRecord, EconomyLedgerRecord } from "../types/admin";
import {
  FeedbackBanner,
  LuxuryCard,
  StatTile,
  StatusPill,
  TabPills,
  btnDangerCls,
  btnSecondaryCls,
  btnSuccessCls,
  formatNumber,
  formatTime,
  inputCls,
  selectCls,
} from "../components/UiPrimitives";

type CoinTab = "direct" | "sellers" | "recharges" | "ledger";

export function CoinManagementPage() {
  const [tab, setTab] = useState<CoinTab>("direct");
  const [users, setUsers] = useState<AdminUserProfile[]>([]);
  const [sellers, setSellers] = useState<CoinSellerRecord[]>([]);
  const [recharges, setRecharges] = useState<CoinRechargeRecord[]>([]);
  const [ledger, setLedger] = useState<EconomyLedgerRecord[]>([]);
  const [feedback, setFeedback] = useState<{ tone: "success" | "error"; msg: string } | null>(null);
  const [busy, setBusy] = useState(false);

  // Unlimited Direct Coin Add / Deduct form
  const [targetUserQuery, setTargetUserQuery] = useState("");
  const [direction, setDirection] = useState<"add" | "deduct">("add");
  const [coinAmount, setCoinAmount] = useState("100000");
  const [coinReason, setCoinReason] = useState("CEO Direct Wallet Allocation");

  // Coin Seller Assign / Stock form
  const [sellerUid, setSellerUid] = useState("");
  const [sellerCode, setSellerCode] = useState("");
  const [sellerStockDelta, setSellerStockDelta] = useState("500000");
  const [sellerDailyLimit, setSellerDailyLimit] = useState("5000000");
  const [sellerMaxTx, setSellerMaxTx] = useState("1000000");
  const [sellerRate, setSellerRate] = useState("5");

  useEffect(() => {
    const u1 = subscribeUsers(250, setUsers);
    const u2 = subscribeCoinSellers(setSellers);
    const u3 = subscribeCoinRecharges(setRecharges);
    const u4 = subscribeEconomyLedger(setLedger);
    return () => {
      u1();
      u2();
      u3();
      u4();
    };
  }, []);

  const resolveUid = (raw: string): string => {
    const clean = raw.trim();
    const match = users.find(
      (u) => u.userId === clean || u.lalaId === clean || u.email.toLowerCase() === clean.toLowerCase()
    );
    return match ? match.userId : clean;
  };

  const handleDirectCoinAdjust = async (e: FormEvent) => {
    e.preventDefault();
    const resolvedUid = resolveUid(targetUserQuery);
    const amount = Math.floor(Number(coinAmount));
    if (!resolvedUid || !Number.isFinite(amount) || amount <= 0) {
      setFeedback({ tone: "error", msg: "Enter a valid User ID / Lala ID and positive coin amount." });
      return;
    }
    setBusy(true);
    setFeedback(null);
    try {
      const res = await callCloudFn<Record<string, unknown>, { newBalance?: number }>("adminAdjustUserCoins", {
        targetUid: resolvedUid,
        amountCoins: amount,
        direction,
        reason: coinReason || "CEO Direct Coin Adjustment",
        idempotencyKey: `web_${resolvedUid}_${Date.now()}`,
      });
      setFeedback({
        tone: "success",
        msg: `${direction === "add" ? "Added" : "Deducted"} ${formatNumber(amount)} coins on ${resolvedUid}. New balance: ${formatNumber(Number(res?.newBalance ?? 0))}.`,
      });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Coin adjustment failed." });
    } finally {
      setBusy(false);
    }
  };

  const handleAssignSeller = async (e: FormEvent) => {
    e.preventDefault();
    const uid = resolveUid(sellerUid);
    if (!uid) return;
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("assignCoinSellerRole", {
        targetUid: uid,
        sellerCode: sellerCode.trim() || `CS-${uid.slice(0, 6).toUpperCase()}`,
        initialInventory: Math.max(0, Math.floor(Number(sellerStockDelta) || 0)),
        dailyLimit: Math.max(1000, Math.floor(Number(sellerDailyLimit) || 5000000)),
        maxPerTx: Math.max(1000, Math.floor(Number(sellerMaxTx) || 1000000)),
        commissionRate: Math.max(0, Math.min(30, Number(sellerRate) || 5)),
        active: true,
        reason: "Assigned via CEO Admin Website",
      });
      setFeedback({ tone: "success", msg: `Coin Seller role & inventory saved for ${uid}.` });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Coin seller update failed." });
    } finally {
      setBusy(false);
    }
  };

  const handleSellerInventory = async (uid: string, dir: "add" | "deduct") => {
    const amount = Math.floor(Number(sellerStockDelta));
    if (!amount || amount <= 0) return;
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("adjustCoinSellerInventory", {
        sellerUid: uid,
        amountCoins: amount,
        direction: dir,
        reason: `CEO Web ${dir} seller stock`,
      });
      setFeedback({ tone: "success", msg: `${dir === "add" ? "Added" : "Deducted"} ${formatNumber(amount)} stock coins.` });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Inventory adjustment failed." });
    } finally {
      setBusy(false);
    }
  };

  const handleRemoveSeller = async (uid: string) => {
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("removeCoinSellerRole", { targetUid: uid, reason: "Revoked via CEO Admin Website" });
      setFeedback({ tone: "success", msg: `Revoked Coin Seller role for ${uid}.` });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Failed to remove seller." });
    } finally {
      setBusy(false);
    }
  };

  const handleRechargeDecision = async (rec: CoinRechargeRecord, action: "approved" | "rejected") => {
    setBusy(true);
    setFeedback(null);
    try {
      await reviewCoinRecharge(rec, action, `CEO Web ${action}`);
      setFeedback({ tone: "success", msg: `Recharge ${rec.referenceCode} marked ${action}.` });
    } catch (err) {
      setFeedback({ tone: "error", msg: err instanceof Error ? err.message : "Recharge review failed." });
    } finally {
      setBusy(false);
    }
  };

  const totalUserCoins = users.reduce((s, u) => s + u.coinsBalance, 0);
  const totalSellerStock = sellers.reduce((s, r) => s + r.stockBalance, 0);
  const totalSellerSold = sellers.reduce((s, r) => s + r.totalCoinsSold, 0);
  const pendingRechargesCount = recharges.filter((r) => r.status === "pending").length;

  return (
    <div className="space-y-6">
      {feedback && <FeedbackBanner message={feedback.msg} tone={feedback.tone} onDismiss={() => setFeedback(null)} />}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatTile label="User Wallets Total" value={totalUserCoins} icon={<Coins className="h-5 w-5" />} />
        <StatTile label="Active Coin Sellers" value={sellers.filter((s) => s.active).length} hint={`Stock: ${formatNumber(totalSellerStock)}`} icon={<Store className="h-5 w-5" />} tone="emerald" />
        <StatTile label="Seller Coins Sold" value={totalSellerSold} icon={<Receipt className="h-5 w-5" />} tone="sky" />
        <StatTile label="Pending Recharges" value={pendingRechargesCount} icon={<PlusCircle className="h-5 w-5" />} tone="amber" />
      </div>

      <TabPills
        tabs={[
          { id: "direct", label: "Direct Coin Add / Deduct (Unlimited)" },
          { id: "sellers", label: "Coin Seller Management", badge: sellers.filter((s) => s.active).length },
          { id: "recharges", label: "Recharge Management", badge: pendingRechargesCount },
          { id: "ledger", label: "Wallet & Transaction History" },
        ]}
        active={tab}
        onChange={setTab}
      />

      {tab === "direct" && (
        <LuxuryCard
          title="Unlimited CEO Direct Coin Add & Deduct"
          subtitle="Atomic server transaction (adminAdjustUserCoins) — supports thousands, lakhs, crores, and billions safely with immutable audit logs"
        >
          <form onSubmit={handleDirectCoinAdjust} className="grid grid-cols-1 gap-4 md:grid-cols-2">
            <div>
              <label className="mb-1 block text-[11px] font-semibold text-zinc-400">Target User ID / Lala ID / Email</label>
              <input
                required
                value={targetUserQuery}
                onChange={(e) => setTargetUserQuery(e.target.value)}
                placeholder="e.g. 1029384 or Firebase UID"
                className={inputCls}
              />
            </div>
            <div>
              <label className="mb-1 block text-[11px] font-semibold text-zinc-400">Operation</label>
              <select value={direction} onChange={(e) => setDirection(e.target.value as "add" | "deduct")} className={selectCls}>
                <option value="add">ADD COINS (Unlimited Credit)</option>
                <option value="deduct">DEDUCT COINS (Wallet Debit)</option>
              </select>
            </div>
            <div>
              <label className="mb-1 block text-[11px] font-semibold text-zinc-400">Coin Amount (No Hard Limit)</label>
              <input
                type="number"
                min={1}
                required
                value={coinAmount}
                onChange={(e) => setCoinAmount(e.target.value)}
                className={`${inputCls} font-mono-num text-sm font-bold text-[#F5C451]`}
              />
              <div className="mt-2 flex flex-wrap gap-1.5">
                {[10000, 100000, 1000000, 10000000, 100000000].map((preset) => (
                  <button
                    key={preset}
                    type="button"
                    onClick={() => setCoinAmount(String(preset))}
                    className="rounded-lg border border-white/10 bg-[#0B0910] px-2 py-1 text-[10px] font-mono-num text-zinc-300 hover:border-[#F5C451]/60 hover:text-[#FFE6A3]"
                  >
                    +{formatNumber(preset)}
                  </button>
                ))}
              </div>
            </div>
            <div>
              <label className="mb-1 block text-[11px] font-semibold text-zinc-400">Audit Note / Receipt Reason</label>
              <input
                value={coinReason}
                onChange={(e) => setCoinReason(e.target.value)}
                placeholder="Reason recorded in admin_audit_logs & coinEconomyLedger"
                className={inputCls}
              />
            </div>
            <div className="md:col-span-2">
              <button type="submit" disabled={busy} className="gold-btn flex items-center gap-2 rounded-xl px-6 py-2.5 text-xs">
                {direction === "add" ? <PlusCircle className="h-4 w-4" /> : <MinusCircle className="h-4 w-4" />}
                {busy ? "Processing Atomic Transaction..." : `Execute ${direction.toUpperCase()} Coins`}
              </button>
            </div>
          </form>
        </LuxuryCard>
      )}

      {tab === "sellers" && (
        <div className="grid grid-cols-1 gap-6 xl:grid-cols-12">
          <LuxuryCard title="Assign / Update Coin Seller" className="xl:col-span-4">
            <form onSubmit={handleAssignSeller} className="space-y-3">
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">User ID / Lala ID</label>
                <input required value={sellerUid} onChange={(e) => setSellerUid(e.target.value)} className={inputCls} placeholder="UID or Lala ID" />
              </div>
              <div>
                <label className="mb-1 block text-[11px] text-zinc-400">Seller Code</label>
                <input value={sellerCode} onChange={(e) => setSellerCode(e.target.value)} className={inputCls} placeholder="CS-GOLD01" />
              </div>
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Stock Amount</label>
                  <input type="number" value={sellerStockDelta} onChange={(e) => setSellerStockDelta(e.target.value)} className={inputCls} />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Commission %</label>
                  <input type="number" value={sellerRate} onChange={(e) => setSellerRate(e.target.value)} className={inputCls} />
                </div>
              </div>
              <div className="grid grid-cols-2 gap-2">
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Daily Limit</label>
                  <input type="number" value={sellerDailyLimit} onChange={(e) => setSellerDailyLimit(e.target.value)} className={inputCls} />
                </div>
                <div>
                  <label className="mb-1 block text-[11px] text-zinc-400">Max Per Tx</label>
                  <input type="number" value={sellerMaxTx} onChange={(e) => setSellerMaxTx(e.target.value)} className={inputCls} />
                </div>
              </div>
              <button type="submit" disabled={busy} className="gold-btn w-full rounded-xl py-2.5 text-xs">
                Save Coin Seller
              </button>
            </form>
          </LuxuryCard>

          <LuxuryCard title={`Authorized Coin Sellers (${sellers.length})`} className="xl:col-span-8">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead>
                  <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                    <th className="py-2 pr-3">Seller</th>
                    <th className="py-2 pr-3">Code</th>
                    <th className="py-2 pr-3 text-right">Stock</th>
                    <th className="py-2 pr-3 text-right">Sold</th>
                    <th className="py-2 text-right">Inventory Controls</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-white/6">
                  {sellers.map((s) => (
                    <tr key={s.uid}>
                      <td className="py-2.5 pr-3">
                        <div className="font-semibold text-zinc-100">{s.userName}</div>
                        <div className="text-[10px] text-zinc-400">{s.uid}</div>
                      </td>
                      <td className="font-mono-num py-2.5 pr-3 text-[#FFE6A3]">{s.sellerCode}</td>
                      <td className="font-mono-num py-2.5 pr-3 text-right font-bold text-[#F5C451]">{formatNumber(s.stockBalance)}</td>
                      <td className="font-mono-num py-2.5 pr-3 text-right text-emerald-300">{formatNumber(s.totalCoinsSold)}</td>
                      <td className="py-2.5 text-right">
                        <div className="inline-flex gap-1.5">
                          <button type="button" disabled={busy} onClick={() => handleSellerInventory(s.uid, "add")} className={btnSuccessCls}>
                            +Stock
                          </button>
                          <button type="button" disabled={busy} onClick={() => handleSellerInventory(s.uid, "deduct")} className={btnSecondaryCls}>
                            -Stock
                          </button>
                          <button type="button" disabled={busy} onClick={() => handleRemoveSeller(s.uid)} className={btnDangerCls}>
                            Revoke
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                  {sellers.length === 0 && (
                    <tr>
                      <td colSpan={5} className="py-8 text-center text-zinc-500">No coin sellers configured yet.</td>
                    </tr>
                  )}
                </tbody>
              </table>
            </div>
          </LuxuryCard>
        </div>
      )}

      {tab === "recharges" && (
        <LuxuryCard title={`Recharge Orders (${recharges.length})`} subtitle="Approve credits user wallet atomically via adminAdjustUserCoins">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">User</th>
                  <th className="py-2 pr-3">Coins</th>
                  <th className="py-2 pr-3">Method / Ref</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {recharges.map((r) => (
                  <tr key={r.id}>
                    <td className="py-2.5 pr-3">
                      <div className="font-semibold text-zinc-100">{r.userName}</div>
                      <div className="text-[10px] text-zinc-400">{r.userId}</div>
                    </td>
                    <td className="font-mono-num py-2.5 pr-3 font-bold text-[#F5C451]">{formatNumber(r.coins)}</td>
                    <td className="py-2.5 pr-3 text-zinc-300">
                      {r.paymentMethod} • <span className="font-mono-num text-zinc-400">{r.referenceCode}</span>
                    </td>
                    <td className="py-2.5 pr-3">
                      <StatusPill status={r.status} />
                    </td>
                    <td className="py-2.5 text-right">
                      {r.status === "pending" ? (
                        <div className="inline-flex gap-1.5">
                          <button type="button" disabled={busy} onClick={() => handleRechargeDecision(r, "approved")} className={btnSuccessCls}>
                            <CheckCircle2 className="h-3.5 w-3.5" /> Approve
                          </button>
                          <button type="button" disabled={busy} onClick={() => handleRechargeDecision(r, "rejected")} className={btnDangerCls}>
                            <XCircle className="h-3.5 w-3.5" /> Reject
                          </button>
                        </div>
                      ) : (
                        <span className="text-zinc-500">{formatTime(r.createdAtMillis)}</span>
                      )}
                    </td>
                  </tr>
                ))}
                {recharges.length === 0 && (
                  <tr>
                    <td colSpan={5} className="py-8 text-center text-zinc-500">No recharge orders recorded yet.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      )}

      {tab === "ledger" && (
        <LuxuryCard
          title={`Unified Coin Economy Ledger (${ledger.length})`}
          subtitle="Immutable record of admin credits, deductions, seller sales, live gifts, and withdrawals"
          action={
            <button
              type="button"
              onClick={() => exportRowsToCsv("lala_coin_economy_ledger.csv", ledger as unknown as Array<Record<string, unknown>>)}
              className={btnSecondaryCls}
            >
              <Download className="h-3.5 w-3.5" /> Export CSV
            </button>
          }
        >
          <div className="max-h-[540px] overflow-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">Time</th>
                  <th className="py-2 pr-3">Type</th>
                  <th className="py-2 pr-3">From → To</th>
                  <th className="py-2 pr-3 text-right">Coins / Diamonds</th>
                  <th className="py-2 pr-3 text-right">Prev → New</th>
                  <th className="py-2">Note</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {ledger.map((l) => (
                  <tr key={l.id}>
                    <td className="whitespace-nowrap py-2 pr-3 text-[11px] text-zinc-400">{formatTime(l.createdAtMillis)}</td>
                    <td className="py-2 pr-3">
                      <StatusPill status={l.transactionType} />
                    </td>
                    <td className="py-2 pr-3 text-zinc-200">
                      {l.senderName || l.senderUid.slice(0, 8)} → {l.receiverName || l.receiverUid.slice(0, 8)}
                    </td>
                    <td className="font-mono-num py-2 pr-3 text-right">
                      {l.coinAmount > 0 && <div className="font-bold text-[#F5C451]">{formatNumber(l.coinAmount)} 🪙</div>}
                      {l.diamondAmount > 0 && <div className="text-sky-300">{formatNumber(l.diamondAmount)} 💎</div>}
                    </td>
                    <td className="font-mono-num py-2 pr-3 text-right text-[11px] text-zinc-400">
                      {formatNumber(l.previousBalance)} → {formatNumber(l.newBalance)}
                    </td>
                    <td className="max-w-xs truncate py-2 text-zinc-400">{l.note}</td>
                  </tr>
                ))}
                {ledger.length === 0 && (
                  <tr>
                    <td colSpan={6} className="py-8 text-center text-zinc-500">No ledger transactions found.</td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      )}
    </div>
  );
}

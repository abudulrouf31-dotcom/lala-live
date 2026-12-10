import { useState, type ReactNode } from "react";
import {
  Crown,
  LayoutDashboard,
  Users,
  Coins,
  Wallet,
  Building2,
  ShieldCheck,
  Percent,
  ScanFace,
  Sparkles,
  Megaphone,
  SlidersHorizontal,
  FileBarChart2,
  LogOut,
  Menu,
  Trophy,
  Dices,
  X,
} from "lucide-react";
import type { AdminAuthState } from "../hooks/useAdminAuth";
import type { AdminNavKey, StaffPermissionKey } from "../types/admin";

interface NavItem {
  key: AdminNavKey;
  label: string;
  group: string;
  icon: ReactNode;
  perm?: StaffPermissionKey;
}

export const ADMIN_NAV_ITEMS: NavItem[] = [
  { key: "dashboard", label: "CEO Dashboard", group: "Executive", icon: <LayoutDashboard className="h-4 w-4" /> },
  { key: "owner_financial_security", label: "Owner Financial Security", group: "Executive", icon: <ShieldCheck className="h-4 w-4" /> },
  { key: "policy_center", label: "CEO Policy Center (18)", group: "Executive", icon: <Crown className="h-4 w-4" /> },
  { key: "levels", label: "Levels (Wealth & Charm)", group: "Economy", icon: <Trophy className="h-4 w-4" /> },
  { key: "users", label: "User ID Search & Roles", group: "Executive", icon: <Users className="h-4 w-4" />, perm: "permUserManagement" },
  { key: "coins", label: "Coins, Sellers & Recharges", group: "Economy", icon: <Coins className="h-4 w-4" />, perm: "permCoinManagement" },
  { key: "withdrawals", label: "Withdrawals & Earnings", group: "Economy", icon: <Wallet className="h-4 w-4" />, perm: "permWithdrawalManagement" },
  { key: "hosts_agencies", label: "Agency Center Control", group: "Operations", icon: <Building2 className="h-4 w-4" />, perm: "permHostAgencyManagement" },
  { key: "face_verification", label: "Face ID & Blue Tick", group: "Trust & Safety", icon: <ScanFace className="h-4 w-4" />, perm: "permFaceVerification" },
  { key: "virtual_store", label: "Gifts, Frames & Store", group: "Content", icon: <Sparkles className="h-4 w-4" />, perm: "permVirtualStoreManagement" },
  { key: "fruit_roller", label: "Fruit Roller Game", group: "Economy", icon: <Dices className="h-4 w-4" />, perm: "permCoinManagement" },
  { key: "banners_broadcast", label: "Banners, Rooms & Broadcast", group: "Content", icon: <Megaphone className="h-4 w-4" />, perm: "permBannerManagement" },
  { key: "permissions_settings", label: "Admin RBAC & Settings", group: "Governance", icon: <SlidersHorizontal className="h-4 w-4" /> },
  { key: "reports_audit", label: "Reports & Audit History", group: "Governance", icon: <FileBarChart2 className="h-4 w-4" />, perm: "permAuditLogs" },
];

export function LuxuryLayout({
  auth,
  activeNav,
  onSelectNav,
  children,
}: {
  auth: AdminAuthState;
  activeNav: AdminNavKey;
  onSelectNav: (key: AdminNavKey) => void;
  children: ReactNode;
}) {
  const [mobileOpen, setMobileOpen] = useState(false);

  const visibleNav = ADMIN_NAV_ITEMS.filter((item) => {
    if (
      item.key === "owner_financial_security" ||
      item.key === "permissions_settings" ||
      item.key === "policy_center" ||
      item.key === "levels"
    ) return auth.isCeo;
    return auth.hasPermission(item.perm);
  });

  const currentNav = visibleNav.find((n) => n.key === activeNav) || visibleNav[0];

  const renderSidebar = () => (
    <div className="flex h-full flex-col bg-[#0B0910] border-r border-[#F5C451]/18">
      <div className="flex items-center justify-between border-b border-white/8 px-5 py-4">
        <div className="flex items-center gap-3">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl border border-[#F5C451]/45 bg-gradient-to-br from-[#F5C451]/25 to-[#C59326]/10">
            <Crown className="h-5 w-5 text-[#F5C451]" />
          </div>
          <div>
            <div className="font-luxury gold-gradient-text text-sm font-extrabold tracking-widest">LALA LIVE</div>
            <div className="text-[10px] font-semibold uppercase tracking-widest text-zinc-400">CEO Command Web</div>
          </div>
        </div>
        <button
          type="button"
          onClick={() => setMobileOpen(false)}
          className="rounded-lg p-1.5 text-zinc-400 hover:bg-white/5 lg:hidden"
          aria-label="Close menu"
        >
          <X className="h-5 w-5" />
        </button>
      </div>

      <nav className="flex-1 space-y-1 overflow-y-auto px-3 py-4">
        {visibleNav.map((item) => {
          const isActive = item.key === activeNav;
          return (
            <button
              key={item.key}
              type="button"
              onClick={() => {
                onSelectNav(item.key);
                setMobileOpen(false);
              }}
              className={`flex w-full items-center gap-3 rounded-xl px-3.5 py-2.5 text-left text-xs font-semibold transition ${
                isActive
                  ? "border border-[#F5C451]/45 bg-gradient-to-r from-[#F5C451]/20 to-transparent text-[#FFE6A3] shadow-[0_0_18px_rgba(245,196,81,0.12)]"
                  : "border border-transparent text-zinc-400 hover:bg-white/5 hover:text-zinc-100"
              }`}
            >
              <span className={isActive ? "text-[#F5C451]" : "text-zinc-500"}>{item.icon}</span>
              <span className="truncate">{item.label}</span>
            </button>
          );
        })}
      </nav>

      <div className="border-t border-white/8 p-4">
        <div className="rounded-xl border border-[#F5C451]/20 bg-[#14111B] p-3">
          <div className="flex items-center justify-between gap-2">
            <span className="truncate text-xs font-bold text-[#FFE6A3]">
              {auth.user?.displayName || auth.roleTitle}
            </span>
            <span className="rounded-full bg-[#F5C451]/20 px-2 py-0.5 text-[9px] font-bold uppercase text-[#F5C451]">
              {auth.isCeo ? "CEO" : "STAFF"}
            </span>
          </div>
          <div className="mt-0.5 truncate text-[10px] text-zinc-400">{auth.user?.email}</div>
          <button
            type="button"
            onClick={() => auth.logout()}
            className="mt-3 flex w-full items-center justify-center gap-1.5 rounded-lg border border-white/10 bg-black/30 py-1.5 text-[11px] font-semibold text-zinc-300 transition hover:border-rose-500/40 hover:text-rose-200"
          >
            <LogOut className="h-3.5 w-3.5" /> Sign Out
          </button>
        </div>
      </div>
    </div>
  );

  return (
    <div className="flex min-h-screen">
      {/* Desktop Sidebar */}
      <aside className="hidden w-64 shrink-0 lg:block lg:sticky lg:top-0 lg:h-screen">
        {renderSidebar()}
      </aside>

      {/* Mobile Drawer */}
      {mobileOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <div className="w-72 max-w-[85vw]">{renderSidebar()}</div>
          <button
            type="button"
            aria-label="Backdrop"
            onClick={() => setMobileOpen(false)}
            className="flex-1 bg-black/70 backdrop-blur-xs"
          />
        </div>
      )}

      {/* Main Content */}
      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-30 flex items-center justify-between gap-4 border-b border-white/8 bg-[#07060A]/90 px-4 py-3.5 backdrop-blur-md lg:px-8">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileOpen(true)}
              className="rounded-xl border border-white/10 bg-[#14111B] p-2 text-zinc-300 lg:hidden"
              aria-label="Open menu"
            >
              <Menu className="h-5 w-5" />
            </button>
            <div>
              <h1 className="text-base font-bold text-[#FFE6A3]">{currentNav?.label || "CEO Dashboard"}</h1>
              <p className="text-[11px] text-zinc-400">
                Production Firebase • <span className="font-mono-num text-[#F5C451]">{auth.services?.projectId}</span>
              </p>
            </div>
          </div>
          <div className="hidden items-center gap-2 sm:flex">
            <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-500/35 bg-emerald-500/12 px-3 py-1 text-[11px] font-semibold text-emerald-300">
              <span className="h-2 w-2 rounded-full bg-emerald-400 animate-pulse" />
              Live Firestore Connected
            </span>
          </div>
        </header>

        <main className="mx-auto w-full max-w-[1440px] flex-1 p-4 lg:p-8">{children}</main>
      </div>
    </div>
  );
}

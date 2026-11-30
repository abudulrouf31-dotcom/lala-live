import type { ReactNode } from "react";

export function formatNumber(n: number): string {
  return new Intl.NumberFormat("en-US").format(Math.floor(Number(n) || 0));
}

export function formatTime(ms: number): string {
  if (!ms) return "—";
  return new Date(ms).toLocaleString("en-US", {
    month: "short",
    day: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}

export function LuxuryCard({
  title,
  subtitle,
  action,
  children,
  className = "",
}: {
  title?: string;
  subtitle?: string;
  action?: ReactNode;
  children: ReactNode;
  className?: string;
}) {
  return (
    <section className={`gold-card rounded-2xl p-5 ${className}`}>
      {(title || action) && (
        <header className="mb-4 flex flex-wrap items-center justify-between gap-3 border-b border-white/8 pb-3">
          <div>
            {title && <h2 className="text-base font-bold tracking-wide text-[#FFE6A3]">{title}</h2>}
            {subtitle && <p className="mt-0.5 text-xs text-zinc-400">{subtitle}</p>}
          </div>
          {action && <div className="flex items-center gap-2">{action}</div>}
        </header>
      )}
      {children}
    </section>
  );
}

export function StatTile({
  label,
  value,
  hint,
  icon,
  tone = "gold",
}: {
  label: string;
  value: string | number;
  hint?: string;
  icon?: ReactNode;
  tone?: "gold" | "emerald" | "sky" | "rose" | "amber";
}) {
  const toneRing: Record<string, string> = {
    gold: "border-[#F5C451]/30 text-[#F5C451]",
    emerald: "border-emerald-500/30 text-emerald-400",
    sky: "border-sky-500/30 text-sky-400",
    rose: "border-rose-500/30 text-rose-400",
    amber: "border-amber-500/30 text-amber-400",
  };
  return (
    <div className={`gold-card rounded-2xl p-4 ${toneRing[tone]}`}>
      <div className="flex items-start justify-between gap-2">
        <span className="text-[11px] font-semibold uppercase tracking-wider text-zinc-400">{label}</span>
        {icon && <span className="opacity-90">{icon}</span>}
      </div>
      <div className="font-mono-num mt-2 text-2xl font-extrabold text-[#F8F5EC]">
        {typeof value === "number" ? formatNumber(value) : value}
      </div>
      {hint && <div className="mt-1 text-[11px] text-zinc-400">{hint}</div>}
    </div>
  );
}

export function StatusPill({ status }: { status: string }) {
  const s = String(status || "unknown").toLowerCase();
  let cls = "bg-zinc-800 text-zinc-300 border-zinc-700";
  if (["active", "approved", "verified", "paid", "completed", "credited", "live", "resolved", "financial"].includes(s)) {
    cls = "bg-emerald-500/15 text-emerald-300 border-emerald-500/30";
  } else if (["pending", "open", "muted", "review"].includes(s)) {
    cls = "bg-amber-500/15 text-amber-300 border-amber-500/30";
  } else if (["reviewed"].includes(s)) {
    cls = "bg-sky-500/15 text-sky-300 border-sky-500/30";
  } else if (["banned", "rejected", "blocked", "suspended", "revoked", "reversed"].includes(s)) {
    cls = "bg-rose-500/15 text-rose-300 border-rose-500/30";
  } else if (["ceo", "super_admin", "admin", "sub_admin", "manager", "agency", "agent", "host", "coin_seller"].includes(s)) {
    cls = "bg-[#F5C451]/15 text-[#FFE6A3] border-[#F5C451]/35";
  }
  return (
    <span className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-[11px] font-semibold uppercase tracking-wide ${cls}`}>
      {status || "unknown"}
    </span>
  );
}

export function TabPills<T extends string>({
  tabs,
  active,
  onChange,
}: {
  tabs: Array<{ id: T; label: string; badge?: number }>;
  active: T;
  onChange: (id: T) => void;
}) {
  return (
    <div className="flex flex-wrap gap-2">
      {tabs.map((t) => {
        const isOn = t.id === active;
        return (
          <button
            key={t.id}
            type="button"
            onClick={() => onChange(t.id)}
            className={`inline-flex items-center gap-2 rounded-xl border px-3.5 py-2 text-xs font-semibold transition ${
              isOn
                ? "border-[#F5C451] bg-[#F5C451]/18 text-[#FFE6A3] shadow-[0_0_16px_rgba(245,196,81,0.18)]"
                : "border-white/10 bg-[#14111B] text-zinc-400 hover:border-[#F5C451]/40 hover:text-zinc-200"
            }`}
          >
            <span>{t.label}</span>
            {typeof t.badge === "number" && t.badge > 0 && (
              <span className="rounded-full bg-[#F5C451] px-1.5 py-0.5 text-[10px] font-bold text-[#09070C]">
                {t.badge}
              </span>
            )}
          </button>
        );
      })}
    </div>
  );
}

export function FeedbackBanner({
  message,
  tone = "success",
  onDismiss,
}: {
  message: string;
  tone?: "success" | "error" | "info";
  onDismiss?: () => void;
}) {
  if (!message) return null;
  const styles =
    tone === "error"
      ? "border-rose-500/40 bg-rose-500/12 text-rose-200"
      : tone === "info"
        ? "border-sky-500/40 bg-sky-500/12 text-sky-200"
        : "border-emerald-500/40 bg-emerald-500/12 text-emerald-200";
  return (
    <div className={`flex items-center justify-between gap-3 rounded-xl border px-4 py-2.5 text-xs font-medium ${styles}`}>
      <span>{message}</span>
      {onDismiss && (
        <button type="button" onClick={onDismiss} className="text-[11px] underline opacity-80 hover:opacity-100">
          Dismiss
        </button>
      )}
    </div>
  );
}

export const inputCls =
  "w-full rounded-xl border border-white/12 bg-[#0B0910] px-3 py-2 text-xs text-zinc-100 placeholder-zinc-500 outline-none transition focus:border-[#F5C451]/70";
export const selectCls =
  "w-full rounded-xl border border-white/12 bg-[#0B0910] px-3 py-2 text-xs text-zinc-100 outline-none transition focus:border-[#F5C451]/70";
export const btnSecondaryCls =
  "inline-flex items-center justify-center gap-1.5 rounded-xl border border-[#F5C451]/30 bg-[#191522] px-3 py-2 text-xs font-semibold text-[#FFE6A3] transition hover:border-[#F5C451] hover:bg-[#231D2F] disabled:opacity-45";
export const btnDangerCls =
  "inline-flex items-center justify-center gap-1.5 rounded-xl border border-rose-500/40 bg-rose-500/15 px-3 py-2 text-xs font-semibold text-rose-200 transition hover:bg-rose-500/25 disabled:opacity-45";
export const btnSuccessCls =
  "inline-flex items-center justify-center gap-1.5 rounded-xl border border-emerald-500/40 bg-emerald-500/15 px-3 py-2 text-xs font-semibold text-emerald-200 transition hover:bg-emerald-500/25 disabled:opacity-45";

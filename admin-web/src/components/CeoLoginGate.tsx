import { useState, type FormEvent } from "react";
import { Crown, Lock, ShieldAlert, KeyRound, LogOut, Server } from "lucide-react";
import type { AdminAuthState } from "../hooks/useAdminAuth";
import { DEFAULT_DATABASE_ID, DEFAULT_PROJECT_ID } from "../lib/firebase";
import { inputCls, btnSecondaryCls } from "./UiPrimitives";

export function CeoLoginGate({ auth }: { auth: AdminAuthState }) {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [submitting, setSubmitting] = useState(false);

  const handleEmailSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setSubmitting(true);
    try {
      await auth.loginWithEmail(email, password);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center p-4">
      <div className="gold-card w-full max-w-md rounded-3xl p-8">
        <div className="mb-6 flex flex-col items-center text-center">
          <div className="mb-3 flex h-16 w-16 items-center justify-center rounded-2xl border border-[#F5C451]/45 bg-gradient-to-br from-[#F5C451]/25 to-[#C59326]/10 shadow-[0_0_30px_rgba(245,196,81,0.25)]">
            <Crown className="h-8 w-8 text-[#F5C451]" />
          </div>
          <h1 className="font-luxury gold-gradient-text text-2xl font-extrabold tracking-widest">
            LALA LIVE
          </h1>
          <p className="mt-1 text-xs font-semibold uppercase tracking-[0.22em] text-zinc-400">
            CEO Executive Command Center
          </p>
          <span className="mt-2 rounded-full border border-[#F5C451]/25 bg-[#F5C451]/8 px-3 py-0.5 text-[10px] font-medium text-[#FFE6A3]">
            admin.crushliveagencyapp.com • Independent Portal
          </span>
        </div>

        {auth.status === "initializing" && (
          <div className="py-10 text-center text-xs text-zinc-400">
            Verifying encrypted Firebase session...
          </div>
        )}

        {auth.status === "needs_config" && (
          <div className="space-y-4">
            <div className="rounded-2xl border border-amber-500/35 bg-amber-500/10 p-4 text-xs text-amber-100">
              <div className="mb-1.5 flex items-center gap-2 font-bold text-amber-300">
                <Server className="h-4 w-4" />
                Firebase Web App Configuration Required
              </div>
              <p className="leading-relaxed text-amber-100/85">{auth.configError}</p>
            </div>
            <div className="rounded-xl border border-white/10 bg-[#0B0910] p-3.5 text-[11px] text-zinc-300">
              <p className="mb-2 font-semibold text-[#FFE6A3]">Existing Production Backend Target:</p>
              <p>Project ID: <code className="text-[#F5C451]">{DEFAULT_PROJECT_ID}</code></p>
              <p className="mt-1 break-all">
                Firestore DB: <code className="text-[#F5C451]">{DEFAULT_DATABASE_ID}</code>
              </p>
              <p className="mt-2 text-zinc-400">
                See <code className="text-zinc-200">admin-web/DEPLOYMENT.md</code> for 2-minute setup instructions.
              </p>
            </div>
          </div>
        )}

        {auth.status === "unauthorized" && (
          <div className="space-y-4 text-center">
            <div className="rounded-2xl border border-rose-500/40 bg-rose-500/12 p-4 text-xs text-rose-200">
              <ShieldAlert className="mx-auto mb-2 h-7 w-7 text-rose-400" />
              <p className="font-bold">Unauthorized Account Blocked</p>
              <p className="mt-1 opacity-90">{auth.error}</p>
              <p className="mt-2 text-[11px] text-rose-300/80">
                Signed in as: {auth.user?.email || auth.user?.uid}
              </p>
            </div>
            <button type="button" onClick={() => auth.logout()} className={`${btnSecondaryCls} w-full`}>
              <LogOut className="h-4 w-4" /> Sign Out & Switch Account
            </button>
          </div>
        )}

        {auth.status === "signed_out" && (
          <div className="space-y-4">
            {auth.error && (
              <div className="rounded-xl border border-rose-500/40 bg-rose-500/12 px-3.5 py-2.5 text-xs text-rose-200">
                {auth.error}
              </div>
            )}

            <button
              type="button"
              onClick={() => auth.loginWithGoogle()}
              className="gold-btn flex w-full items-center justify-center gap-2 rounded-xl px-4 py-3 text-xs tracking-wide"
            >
              <KeyRound className="h-4 w-4" />
              Sign In With Verified CEO Google Account
            </button>

            <div className="flex items-center gap-3 py-1">
              <div className="h-px flex-1 bg-white/10" />
              <span className="text-[10px] uppercase tracking-widest text-zinc-500">Or Staff Email</span>
              <div className="h-px flex-1 bg-white/10" />
            </div>

            <form onSubmit={handleEmailSubmit} className="space-y-3">
              <div>
                <label className="mb-1 block text-[11px] font-medium text-zinc-400">Admin Email</label>
                <input
                  type="email"
                  required
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="ceo@crushliveagencyapp.com"
                  className={inputCls}
                />
              </div>
              <div>
                <label className="mb-1 block text-[11px] font-medium text-zinc-400">Password</label>
                <input
                  type="password"
                  required
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••••••"
                  className={inputCls}
                />
              </div>
              <button type="submit" disabled={submitting} className={`${btnSecondaryCls} w-full py-2.5`}>
                <Lock className="h-3.5 w-3.5" />
                {submitting ? "Authenticating..." : "Sign In With Email"}
              </button>
            </form>

            <p className="pt-2 text-center text-[10px] leading-relaxed text-zinc-500">
              Protected by Zero-Trust Firebase Security Rules, Verified CEO Identity Check, and Immutable Admin Audit Logging.
            </p>
          </div>
        )}
      </div>
    </div>
  );
}

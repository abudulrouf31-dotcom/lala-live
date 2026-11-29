import { useEffect, useState } from "react";
import { ScanFace, BadgeCheck, ShieldAlert, CheckCircle2, Ban, UserX } from "lucide-react";
import { callCloudFn, subscribeFaceVerificationRequests, subscribeUsers } from "../lib/adminService";
import type { AdminUserProfile, FaceVerificationRequestRecord } from "../types/admin";
import {
  FeedbackBanner,
  LuxuryCard,
  StatTile,
  StatusPill,
  TabPills,
  btnDangerCls,
  btnSecondaryCls,
  btnSuccessCls,
  formatTime,
  inputCls,
} from "../components/UiPrimitives";

type FaceTab = "pending" | "duplicates" | "blue_tick" | "all";

export function FaceVerificationPage() {
  const [tab, setTab] = useState<FaceTab>("pending");
  const [requests, setRequests] = useState<FaceVerificationRequestRecord[]>([]);
  const [users, setUsers] = useState<AdminUserProfile[]>([]);
  const [reviewNote, setReviewNote] = useState("");
  const [blueTickSearch, setBlueTickSearch] = useState("");
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState<{ tone: "success" | "error"; msg: string } | null>(null);

  useEffect(() => {
    const u1 = subscribeFaceVerificationRequests(setRequests);
    const u2 = subscribeUsers(300, setUsers);
    return () => {
      u1();
      u2();
    };
  }, []);

  const handleFaceDecision = async (
    req: FaceVerificationRequestRecord,
    decision: "approve" | "reject_block" | "suspend_account"
  ) => {
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("ceoReviewFaceVerification", {
        requestId: req.id,
        decision,
        reviewNote: reviewNote || `CEO Web decision: ${decision}`,
      });
      setFeedback({
        tone: "success",
        msg:
          decision === "approve"
            ? `Approved face verification for ${req.userName}. Face Verified & Blue Tick granted.`
            : decision === "suspend_account"
              ? `Rejected face, permanently blocked biometric hash, and suspended ${req.userName}'s account.`
              : `Rejected and permanently blocked face registration for ${req.userName}.`,
      });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Face verification review failed." });
    } finally {
      setBusy(false);
    }
  };

  const handleBlueTickToggle = async (u: AdminUserProfile, enabled: boolean) => {
    setBusy(true);
    setFeedback(null);
    try {
      await callCloudFn("ceoSetBlueTickStatus", {
        targetUid: u.userId,
        enabled,
        reason: reviewNote || "CEO Blue Tick Management",
      });
      setFeedback({
        tone: "success",
        msg: `${enabled ? "Granted" : "Revoked"} Blue Tick badge for ${u.displayName} (${u.lalaId}).`,
      });
    } catch (e) {
      setFeedback({ tone: "error", msg: e instanceof Error ? e.message : "Blue Tick update failed." });
    } finally {
      setBusy(false);
    }
  };

  const pendingReqs = requests.filter((r) => r.status === "pending");
  const duplicateReqs = requests.filter(
    (r) => r.duplicateDetected || r.requestType.toLowerCase().includes("duplicate")
  );
  const blueTickUsers = users.filter((u) => {
    if (!blueTickSearch.trim()) return u.blueTickVerified || u.faceVerificationStatus !== "unverified";
    const q = blueTickSearch.trim().toLowerCase();
    return (
      u.displayName.toLowerCase().includes(q) ||
      u.lalaId.toLowerCase().includes(q) ||
      u.userId.toLowerCase().includes(q) ||
      u.email.toLowerCase().includes(q)
    );
  });

  const shownReqs = tab === "pending" ? pendingReqs : tab === "duplicates" ? duplicateReqs : requests;

  return (
    <div className="space-y-6">
      {feedback && <FeedbackBanner message={feedback.msg} tone={feedback.tone} onDismiss={() => setFeedback(null)} />}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatTile label="Pending Face Reviews" value={pendingReqs.length} icon={<ScanFace className="h-5 w-5" />} tone="amber" />
        <StatTile label="Duplicate Face Alerts" value={duplicateReqs.length} icon={<ShieldAlert className="h-5 w-5" />} tone="rose" />
        <StatTile label="Blue Tick Verified Users" value={users.filter((u) => u.blueTickVerified).length} icon={<BadgeCheck className="h-5 w-5" />} tone="sky" />
        <StatTile label="Permanently Blocked Faces" value={requests.filter((r) => r.permanentlyBlocked).length} icon={<Ban className="h-5 w-5" />} tone="rose" />
      </div>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <TabPills
          tabs={[
            { id: "pending", label: "Pending Review Queue", badge: pendingReqs.length },
            { id: "duplicates", label: "Duplicate Face Requests", badge: duplicateReqs.length },
            { id: "blue_tick", label: "Blue Tick Verification Management" },
            { id: "all", label: "All Face Requests" },
          ]}
          active={tab}
          onChange={setTab}
        />
        <input
          value={reviewNote}
          onChange={(e) => setReviewNote(e.target.value)}
          placeholder="CEO review / block / Blue Tick audit note..."
          className={`${inputCls} max-w-xs`}
        />
      </div>

      {tab !== "blue_tick" ? (
        <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
          {shownReqs.map((req) => (
            <LuxuryCard
              key={req.id}
              title={`${req.userName} (${req.userLalaId || req.userId.slice(0, 8)})`}
              subtitle={`${req.requestType.replace(/_/g, " ").toUpperCase()} • ${formatTime(req.createdAtMillis)}`}
              action={<StatusPill status={req.status} />}
            >
              <div className="space-y-3 text-xs">
                {req.duplicateDetected && (
                  <div className="rounded-xl border border-rose-500/40 bg-rose-500/12 p-3 text-rose-200">
                    <strong>Duplicate Face Alert:</strong> Matches existing verified account{" "}
                    <span className="font-mono-num font-bold">
                      {req.matchedDuplicateLalaId || req.matchedDuplicateUid || "Existing Account"}
                    </span>
                    . Policy: One Face – One Account unless explicitly overridden by CEO.
                  </div>
                )}

                <div className="grid grid-cols-2 gap-3">
                  <div className="rounded-xl border border-white/10 bg-[#0B0910] p-2.5 text-center">
                    <div className="mb-1.5 text-[10px] font-semibold uppercase text-zinc-400">Uploaded Profile Photo</div>
                    {req.profilePhotoUrl ? (
                      <img
                        src={req.profilePhotoUrl}
                        alt="Profile photo"
                        className="mx-auto h-36 w-full rounded-lg object-cover"
                      />
                    ) : (
                      <div className="flex h-36 items-center justify-center rounded-lg bg-white/5 text-zinc-500">
                        No photo URL
                      </div>
                    )}
                  </div>
                  <div className="rounded-xl border border-white/10 bg-[#0B0910] p-2.5 text-center">
                    <div className="mb-1.5 text-[10px] font-semibold uppercase text-zinc-400">Live Camera Scan</div>
                    {req.liveCaptureUrl ? (
                      <img
                        src={req.liveCaptureUrl}
                        alt="Live camera scan"
                        className="mx-auto h-36 w-full rounded-lg object-cover"
                      />
                    ) : (
                      <div className="flex h-36 items-center justify-center rounded-lg bg-white/5 text-zinc-500">
                        Encrypted template
                      </div>
                    )}
                  </div>
                </div>

                <div className="grid grid-cols-2 gap-2 rounded-xl border border-white/8 bg-[#0C0A12] p-2.5 font-mono-num">
                  <div>
                    <span className="text-zinc-500">Liveness: </span>
                    <span className="font-bold text-emerald-300">{Math.round(req.livenessScore * 100) || req.livenessScore}%</span>
                  </div>
                  <div>
                    <span className="text-zinc-500">Similarity: </span>
                    <span className="font-bold text-[#F5C451]">{Math.round(req.similarityScore * 100) || req.similarityScore}%</span>
                  </div>
                </div>

                {req.reason && <p className="text-zinc-300">User Note: {req.reason}</p>}
                {req.reviewNote && <p className="text-zinc-400">Review Note ({req.reviewedByName}): {req.reviewNote}</p>}

                <div className="flex flex-wrap gap-2 pt-1">
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => handleFaceDecision(req, "approve")}
                    className={btnSuccessCls}
                  >
                    <CheckCircle2 className="h-3.5 w-3.5" /> APPROVE & Grant Blue Tick
                  </button>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => handleFaceDecision(req, "reject_block")}
                    className={btnDangerCls}
                  >
                    <Ban className="h-3.5 w-3.5" /> REJECT & Permanently Block
                  </button>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => handleFaceDecision(req, "suspend_account")}
                    className={btnSecondaryCls}
                  >
                    <UserX className="h-3.5 w-3.5" /> Suspend Account
                  </button>
                </div>
              </div>
            </LuxuryCard>
          ))}
          {shownReqs.length === 0 && (
            <LuxuryCard className="lg:col-span-2">
              <div className="py-12 text-center text-xs text-zinc-500">
                No face verification requests in this queue.
              </div>
            </LuxuryCard>
          )}
        </div>
      ) : (
        <LuxuryCard
          title="Blue Tick Verification Directory & Override"
          subtitle="Search any user ID to grant or revoke official Blue Tick verification"
          action={
            <input
              value={blueTickSearch}
              onChange={(e) => setBlueTickSearch(e.target.value)}
              placeholder="Search Lala ID, name, UID..."
              className={`${inputCls} w-64`}
            />
          }
        >
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-white/10 text-[11px] uppercase text-zinc-400">
                  <th className="py-2 pr-3">User</th>
                  <th className="py-2 pr-3">Lala ID</th>
                  <th className="py-2 pr-3">Face Status</th>
                  <th className="py-2 pr-3">Blue Tick</th>
                  <th className="py-2 text-right">CEO Override</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-white/6">
                {blueTickUsers.map((u) => (
                  <tr key={u.userId}>
                    <td className="py-2.5 pr-3 font-semibold text-zinc-100">{u.displayName}</td>
                    <td className="font-mono-num py-2.5 pr-3 text-[#FFE6A3]">{u.lalaId || u.userId.slice(0, 8)}</td>
                    <td className="py-2.5 pr-3"><StatusPill status={u.faceVerificationStatus} /></td>
                    <td className="py-2.5 pr-3">
                      {u.blueTickVerified ? (
                        <span className="inline-flex items-center gap-1 font-semibold text-sky-400">
                          <BadgeCheck className="h-4 w-4" /> Verified
                        </span>
                      ) : (
                        <span className="text-zinc-500">Not Verified</span>
                      )}
                    </td>
                    <td className="py-2.5 text-right">
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => handleBlueTickToggle(u, !u.blueTickVerified)}
                        className={u.blueTickVerified ? btnDangerCls : btnSuccessCls}
                      >
                        {u.blueTickVerified ? "Revoke Blue Tick" : "Grant Blue Tick"}
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </LuxuryCard>
      )}
    </div>
  );
}

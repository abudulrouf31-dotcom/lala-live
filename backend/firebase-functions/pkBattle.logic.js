"use strict";

/**
 * Pure, server-authoritative PK Battle domain logic for LALA LIVE.
 * Zero external dependencies — deterministic and unit-tested independently of Firestore.
 */

const DEFAULT_PK_DURATION_SECONDS = 300; // 5 minutes default (configurable from CEO Admin Panel)
const MIN_PK_DURATION_SECONDS = 60;
const MAX_PK_DURATION_SECONDS = 1800;
const PK_INVITE_TIMEOUT_MS = 30_000; // 30 seconds default invitation timeout
const PK_QUEUE_STALE_MS = 60_000; // 60 seconds stale matchmaking queue timeout
const PK_ROOM_HEARTBEAT_STALE_MS = 90_000; // 90 seconds room heartbeat freshness window

const UNSAFE_STREAM_CHARS = /[^a-zA-Z0-9_-]/g;

/**
 * Exact 1:1 parity with Android `ZegoStreamNaming.streamIdFor(roomId, uid, isHost = true)`.
 */
function sanitizeStreamToken(raw, maxLen = 24) {
  const cleaned = String(raw || "").trim().replace(UNSAFE_STREAM_CHARS, "");
  return cleaned.slice(0, maxLen) || "user";
}

function buildHostZegoStreamId(roomId, uid) {
  const safeRoom = sanitizeStreamToken(roomId, 28);
  const safeUid = sanitizeStreamToken(uid, 24);
  return `lala_${safeRoom}_host_${safeUid}`;
}

function clampPkDuration(requestedSeconds, adminDefaultSeconds = DEFAULT_PK_DURATION_SECONDS) {
  const fallback = Number.isFinite(Number(adminDefaultSeconds))
    ? Math.floor(Number(adminDefaultSeconds))
    : DEFAULT_PK_DURATION_SECONDS;
  const safeFallback = Math.min(MAX_PK_DURATION_SECONDS, Math.max(MIN_PK_DURATION_SECONDS, fallback));
  if (requestedSeconds === undefined || requestedSeconds === null || requestedSeconds === "") {
    return safeFallback;
  }
  const parsed = Math.floor(Number(requestedSeconds));
  if (!Number.isFinite(parsed) || parsed <= 0) return safeFallback;
  return Math.min(MAX_PK_DURATION_SECONDS, Math.max(MIN_PK_DURATION_SECONDS, parsed));
}

function resolveGiftScoreMultiplier(appSettings) {
  const raw = appSettings && appSettings.pkGiftScoreMultiplier;
  const parsed = Number(raw);
  if (!Number.isFinite(parsed) || parsed <= 0) return 1.0;
  return Math.min(10.0, Math.max(0.1, parsed));
}

function isRoomHeartbeatFresh(room, nowMs = Date.now(), staleMs = PK_ROOM_HEARTBEAT_STALE_MS) {
  if (!room) return false;
  const hb = Number(room.lastHeartbeatMillis || 0);
  // If room was just created and heartbeat hasn't ticked yet, fall back to createdAt/updatedAt millis
  if (hb > 0) {
    return nowMs - hb <= staleMs;
  }
  const updatedMs = toEpochMillis(room.updatedAt) || toEpochMillis(room.createdAt) || 0;
  if (updatedMs > 0) {
    return nowMs - updatedMs <= staleMs * 2;
  }
  return true;
}

function toEpochMillis(ts) {
  if (!ts) return 0;
  if (typeof ts === "number" && Number.isFinite(ts)) return ts;
  if (typeof ts.toMillis === "function") return ts.toMillis();
  if (typeof ts._seconds === "number") return ts._seconds * 1000;
  if (typeof ts.seconds === "number") return ts.seconds * 1000;
  return 0;
}

/**
 * Normalizes a live room into canonical PK liveType: "VIDEO" or "AUDIO".
 * Video rooms ("video", liveType="VIDEO", or videoParty=true) -> "VIDEO".
 * Audio/voice party rooms ("voice_party", liveType="AUDIO", videoParty=false) -> "AUDIO".
 */
function normalizePkLiveType(room) {
  if (!room) return "";
  const lt = String(room.liveType || "").trim().toUpperCase();
  if (lt === "VIDEO" || lt === "AUDIO") return lt;
  const rt = String(room.roomType || "").trim().toLowerCase();
  if (rt === "video" || rt === "solo_video" || rt === "multi_guest_video" || rt === "video_party") {
    return "VIDEO";
  }
  if (rt === "voice_party" || rt === "party" || rt === "audio" || rt === "audio_party") {
    return room.videoParty === true ? "VIDEO" : "AUDIO";
  }
  return "";
}

/**
 * Verifies whether a live room is an active, published, non-ended, non-locked VIDEO or AUDIO broadcast
 * owned by `expectedHostUid` (if provided). Returns canonical `liveType` ("VIDEO" | "AUDIO").
 */
function checkLiveRoomPkEligibility(room, expectedHostUid = null, nowMs = Date.now(), requiredLiveType = null) {
  if (!room) {
    return { eligible: false, code: "HOST_OFFLINE", reason: "Live room not found or host is offline.", liveType: "" };
  }
  const hostUid = String(room.hostUid || room.hostId || "").trim();
  if (!hostUid) {
    return { eligible: false, code: "HOST_OFFLINE", reason: "Live room has no active host.", liveType: "" };
  }
  if (expectedHostUid && hostUid !== expectedHostUid) {
    return { eligible: false, code: "UNAUTHORIZED", reason: "You are not the active host of this live room.", liveType: "" };
  }
  const status = String(room.status || "").trim().toLowerCase();
  const endedAtMillis = Number(room.endedAtMillis || 0);
  if (status !== "live" || endedAtMillis > 0) {
    return { eligible: false, code: "ROOM_ENDED", reason: "Live room is not actively live.", liveType: "" };
  }
  if (room.moderationLocked === true) {
    return { eligible: false, code: "ROOM_LOCKED", reason: "Live room is locked by moderation.", liveType: "" };
  }
  const liveType = normalizePkLiveType(room);
  if (liveType !== "VIDEO" && liveType !== "AUDIO") {
    return {
      eligible: false,
      code: "UNSUPPORTED_LIVE_TYPE",
      reason: "PK Battle requires an active Video Live or Audio Live broadcast.",
      liveType: "",
    };
  }
  if (requiredLiveType && liveType !== requiredLiveType) {
    return {
      eligible: false,
      code: "MIXED_MODE_PK_BLOCKED",
      reason:
        requiredLiveType === "VIDEO"
          ? "Video PK can only match with another Video Live host (Audio Live hosts cannot join Video PK)."
          : "Audio PK can only match with another Audio Live host (Video Live hosts cannot join Audio PK).",
      liveType,
    };
  }
  if (!isRoomHeartbeatFresh(room, nowMs)) {
    return { eligible: false, code: "HOST_OFFLINE", reason: "Host broadcast connection appears offline or stale.", liveType };
  }
  return { eligible: true, code: "OK", reason: "", liveType };
}

/**
 * Backwards-compatible helper preserved for existing callers & tests.
 */
function checkLiveVideoRoomEligibility(room, expectedHostUid = null, nowMs = Date.now()) {
  const res = checkLiveRoomPkEligibility(room, expectedHostUid, nowMs, "VIDEO");
  if (!res.eligible && res.code === "MIXED_MODE_PK_BLOCKED") {
    return {
      eligible: false,
      code: "NOT_VIDEO_BROADCAST",
      reason: "PK Battle requires an active live video broadcast (audio-only rooms are not eligible).",
      liveType: res.liveType,
    };
  }
  return res;
}

function isHostBusyInPk(userDoc, roomDoc) {
  const userInPk = Boolean(userDoc && (userDoc.isInPk === true || String(userDoc.activePkId || "").trim().length > 0));
  const roomInPk = Boolean(roomDoc && (roomDoc.pkActive === true || String(roomDoc.pkBattleId || "").trim().length > 0));
  return userInPk || roomInPk;
}

function isAccountBannedOrSuspended(userDoc) {
  if (!userDoc) return false;
  const st = String(userDoc.accountStatus || "active").trim().toLowerCase();
  return st === "banned" || st === "suspended";
}

/**
 * Selects the best eligible opponent from `pk_match_queue` for atomic Random PK pairing.
 * Enforces STRICT same-mode matching: VIDEO matches ONLY with VIDEO; AUDIO matches ONLY with AUDIO.
 * Prevents self-matching, duplicate matching, offline/ended hosts, and busy hosts.
 */
function selectBestRandomOpponent({
  callerUid,
  callerRoomId,
  callerLiveType = "VIDEO",
  queueEntries = [],
  roomsById = {},
  usersById = {},
  nowMs = Date.now(),
}) {
  const requiredLiveType = String(callerLiveType || "VIDEO").trim().toUpperCase() === "AUDIO" ? "AUDIO" : "VIDEO";
  const sorted = [...queueEntries].sort((a, b) => {
    const aMs = Number(a.joinedAtMillis || toEpochMillis(a.joinedAt) || 0);
    const bMs = Number(b.joinedAtMillis || toEpochMillis(b.joinedAt) || 0);
    return aMs - bMs;
  });

  for (const entry of sorted) {
    if (!entry) continue;
    const oppUid = String(entry.userId || "").trim();
    const oppRoomId = String(entry.liveRoomId || "").trim();
    if (!oppUid || !oppRoomId) continue;
    if (oppUid === callerUid) continue; // Prevent self-match
    if (oppRoomId === callerRoomId) continue; // Prevent same-room match
    if (String(entry.status || "").toLowerCase() !== "searching") continue;

    // Fast filter by queue liveType if present
    const entryLiveType = String(entry.liveType || "").trim().toUpperCase();
    if (entryLiveType && entryLiveType !== requiredLiveType) continue;

    const hbMs = Number(entry.lastHeartbeatMillis || toEpochMillis(entry.lastHeartbeat) || entry.joinedAtMillis || 0);
    if (hbMs > 0 && nowMs - hbMs > PK_QUEUE_STALE_MS) continue;

    const oppUser = usersById[oppUid];
    if (isAccountBannedOrSuspended(oppUser)) continue;

    const oppRoom = roomsById[oppRoomId];
    const roomCheck = checkLiveRoomPkEligibility(oppRoom, oppUid, nowMs, requiredLiveType);
    if (!roomCheck.eligible) continue;

    if (isHostBusyInPk(oppUser, oppRoom)) continue;

    return {
      matched: true,
      opponent: {
        userId: oppUid,
        liveRoomId: oppRoomId,
        liveType: roomCheck.liveType,
        hostName: String(oppRoom.hostName || entry.hostName || "Live Host").slice(0, 60),
        hostLalaId: String(oppRoom.hostLalaId || entry.hostLalaId || "").slice(0, 24),
        hostAvatar: String(oppRoom.coverUri || entry.hostAvatar || "").slice(0, 248000),
        streamId: String(oppRoom.streamId || "").trim() || buildHostZegoStreamId(oppRoomId, oppUid),
        durationSeconds: clampPkDuration(entry.durationSeconds),
        queueEntry: entry,
      },
    };
  }

  return { matched: false, opponent: null };
}

/**
 * Validates all preconditions for sending a Direct PK invitation (Friends / Random Live Host / User ID).
 */
function validateDirectPkInvitation({
  senderUid,
  senderUser,
  senderRoom,
  targetUid,
  targetUser,
  targetRoom,
  existingPendingInvites = [],
  nowMs = Date.now(),
}) {
  if (!senderUid) {
    return { ok: false, code: "UNAUTHORIZED", reason: "Authentication required." };
  }
  if (isAccountBannedOrSuspended(senderUser)) {
    return { ok: false, code: "UNAUTHORIZED", reason: "Account is restricted." };
  }
  if (!targetUid || targetUid === senderUid) {
    return { ok: false, code: "SELF_INVITE", reason: "You cannot invite yourself to a PK battle." };
  }
  const senderRoomCheck = checkLiveRoomPkEligibility(senderRoom, senderUid, nowMs);
  if (!senderRoomCheck.eligible) {
    return { ok: false, code: senderRoomCheck.code, reason: senderRoomCheck.reason };
  }
  if (isHostBusyInPk(senderUser, senderRoom)) {
    return { ok: false, code: "SENDER_BUSY", reason: "You are already participating in an active PK battle." };
  }
  if (isAccountBannedOrSuspended(targetUser)) {
    return { ok: false, code: "TARGET_UNAVAILABLE", reason: "Selected host is currently unavailable." };
  }
  const targetRoomCheck = checkLiveRoomPkEligibility(targetRoom, targetUid, nowMs, senderRoomCheck.liveType);
  if (!targetRoomCheck.eligible) {
    return {
      ok: false,
      code: targetRoomCheck.code,
      reason:
        targetRoomCheck.code === "MIXED_MODE_PK_BLOCKED"
          ? targetRoomCheck.reason
          : "Target host is offline or no longer live.",
    };
  }
  if (isHostBusyInPk(targetUser, targetRoom)) {
    return { ok: false, code: "TARGET_BUSY", reason: "Target host is already in another PK battle." };
  }

  // Enforce: no duplicate invitation AND only one active outgoing pending PK invitation per host
  for (const inv of existingPendingInvites) {
    if (!inv) continue;
    if (String(inv.status || "").toLowerCase() !== "pending") continue;
    const expiresAtMs = Number(inv.expiresAtMillis || toEpochMillis(inv.expiresAt) || 0);
    if (expiresAtMs > 0 && expiresAtMs <= nowMs) continue; // Already expired

    if (inv.senderId === senderUid && inv.receiverId === targetUid) {
      return { ok: false, code: "DUPLICATE_INVITE", reason: "A PK invitation to this host is already pending." };
    }
    if (inv.senderId === senderUid) {
      return {
        ok: false,
        code: "ACTIVE_INVITE_EXISTS",
        reason: "You already have a pending PK invitation. Cancel it or wait for a response first.",
      };
    }
    if (inv.receiverId === targetUid) {
      return {
        ok: false,
        code: "TARGET_HAS_PENDING_INVITE",
        reason: "This host already has an incoming PK invitation pending.",
      };
    }
  }

  return { ok: true, code: "OK", reason: "" };
}

/**
 * Validates acceptance of a pending invitation.
 */
function validateAcceptPkInvitation({
  callerUid,
  invitation,
  senderUser,
  senderRoom,
  receiverUser,
  receiverRoom,
  nowMs = Date.now(),
}) {
  if (!invitation) {
    return { ok: false, code: "NOT_FOUND", reason: "PK invitation not found." };
  }
  if (invitation.receiverId !== callerUid) {
    return { ok: false, code: "UNAUTHORIZED", reason: "Only the invited host can accept this PK request." };
  }
  const status = String(invitation.status || "").toLowerCase();
  if (status === "accepted" && invitation.battleId) {
    return { ok: true, idempotent: true, battleId: invitation.battleId, code: "ALREADY_ACCEPTED", reason: "" };
  }
  if (status !== "pending") {
    return { ok: false, code: "INVALID_STATUS", reason: `PK invitation is already ${status}.` };
  }
  const expiresAtMs = Number(invitation.expiresAtMillis || toEpochMillis(invitation.expiresAt) || 0);
  if (expiresAtMs > 0 && nowMs >= expiresAtMs) {
    return { ok: false, code: "INVITATION_EXPIRED", reason: "This PK invitation has expired." };
  }
  const senderRoomCheck = checkLiveRoomPkEligibility(senderRoom, invitation.senderId, nowMs);
  if (!senderRoomCheck.eligible) {
    return { ok: false, code: "SENDER_OFFLINE", reason: "Inviting host is no longer live." };
  }
  const receiverRoomCheck = checkLiveRoomPkEligibility(receiverRoom, callerUid, nowMs, senderRoomCheck.liveType);
  if (!receiverRoomCheck.eligible) {
    return {
      ok: false,
      code: receiverRoomCheck.code === "MIXED_MODE_PK_BLOCKED" ? "MIXED_MODE_PK_BLOCKED" : "RECEIVER_OFFLINE",
      reason:
        receiverRoomCheck.code === "MIXED_MODE_PK_BLOCKED"
          ? receiverRoomCheck.reason
          : "Your live broadcast must be active to accept PK.",
    };
  }
  if (isHostBusyInPk(senderUser, senderRoom)) {
    return { ok: false, code: "SENDER_BUSY", reason: "Inviting host is already in another PK battle." };
  }
  if (isHostBusyInPk(receiverUser, receiverRoom)) {
    return { ok: false, code: "RECEIVER_BUSY", reason: "You are already in another PK battle." };
  }
  return { ok: true, idempotent: false, code: "OK", reason: "", liveType: senderRoomCheck.liveType };
}

function computePkBattleWindow(nowMs, requestedDurationSeconds, adminDefaultDurationSeconds = DEFAULT_PK_DURATION_SECONDS) {
  const durationSeconds = clampPkDuration(requestedDurationSeconds, adminDefaultDurationSeconds);
  const startedAtMillis = Math.floor(nowMs);
  const endsAtMillis = startedAtMillis + durationSeconds * 1000;
  return { durationSeconds, startedAtMillis, endsAtMillis };
}

/**
 * Authoritatively computes PK score increment strictly from a verified server `giftTransactions/{txId}` doc.
 * Never trusts client-provided coin values; enforces active battle status and battle deadline.
 */
function computePkGiftScoreDelta({ giftTx, battle, appSettings = {}, nowMs = Date.now() }) {
  if (!giftTx) {
    return { eligible: false, side: null, delta: 0, reason: "Verified gift transaction not found." };
  }
  if (!battle) {
    return { eligible: false, side: null, delta: 0, reason: "PK battle not found." };
  }
  if (String(battle.status || "").toLowerCase() !== "active") {
    return { eligible: false, side: null, delta: 0, reason: "PK battle is no longer active." };
  }
  const endsAtMillis = Number(battle.endsAtMillis || toEpochMillis(battle.endsAt) || 0);
  if (endsAtMillis > 0 && nowMs > endsAtMillis) {
    return { eligible: false, side: null, delta: 0, reason: "PK battle timer has already expired." };
  }
  const txRoomId = String(giftTx.roomId || "").trim();
  const receiverUid = String(giftTx.receiverUid || "").trim();
  // Normal gifts sent outside the battle's live rooms must NOT affect PK scores
  if (!txRoomId || (txRoomId !== battle.roomAId && txRoomId !== battle.roomBId)) {
    return { eligible: false, side: null, delta: 0, reason: "Gift was not sent inside a participating PK live room." };
  }

  let side = null;
  if (receiverUid === battle.hostAId) {
    side = "A";
  } else if (receiverUid === battle.hostBId) {
    side = "B";
  } else {
    return { eligible: false, side: null, delta: 0, reason: "Gift recipient is not one of the two PK hosts." };
  }

  const verifiedCoins = Math.floor(Number(giftTx.coinsSpent || giftTx.totalCoins || 0));
  if (!Number.isFinite(verifiedCoins) || verifiedCoins <= 0) {
    return { eligible: false, side: null, delta: 0, reason: "Gift has zero verified coin value." };
  }

  const multiplier = resolveGiftScoreMultiplier(appSettings);
  const delta = Math.max(1, Math.round(verifiedCoins * multiplier));
  return { eligible: true, side, delta, verifiedCoins, multiplier, reason: "" };
}

/**
 * Determines authoritative final winner or draw from verified Firestore scores.
 */
function computePkBattleOutcome(battle) {
  const scoreA = Math.max(0, Math.floor(Number((battle && battle.scoreA) || 0)));
  const scoreB = Math.max(0, Math.floor(Number((battle && battle.scoreB) || 0)));
  if (scoreA > scoreB) {
    return {
      winnerId: battle.hostAId,
      winnerName: battle.hostAName || "Host A",
      isDraw: false,
      scoreA,
      scoreB,
    };
  }
  if (scoreB > scoreA) {
    return {
      winnerId: battle.hostBId,
      winnerName: battle.hostBName || "Host B",
      isDraw: false,
      scoreA,
      scoreB,
    };
  }
  return {
    winnerId: "draw",
    winnerName: "Draw",
    isDraw: true,
    scoreA,
    scoreB,
  };
}

/**
 * Checks whether an active PK battle must be automatically ended/recovered
 * (timer expired, host disconnected, or live stream ended/crashed).
 */
function evaluateBattleRecovery(battle, roomA, roomB, nowMs = Date.now()) {
  if (!battle || String(battle.status || "").toLowerCase() !== "active") {
    return { shouldEnd: false, reason: "" };
  }
  const endsAtMillis = Number(battle.endsAtMillis || toEpochMillis(battle.endsAt) || 0);
  if (endsAtMillis > 0 && nowMs >= endsAtMillis) {
    return { shouldEnd: true, reason: "timer_expired" };
  }
  const requiredType = String(battle.liveType || "").trim().toUpperCase() || null;
  const aCheck = checkLiveRoomPkEligibility(roomA, battle.hostAId, nowMs, requiredType);
  if (!aCheck.eligible) {
    return { shouldEnd: true, reason: "host_a_disconnected" };
  }
  const bCheck = checkLiveRoomPkEligibility(roomB, battle.hostBId, nowMs, requiredType || aCheck.liveType);
  if (!bCheck.eligible) {
    return { shouldEnd: true, reason: "host_b_disconnected" };
  }
  return { shouldEnd: false, reason: "" };
}

module.exports = {
  DEFAULT_PK_DURATION_SECONDS,
  MIN_PK_DURATION_SECONDS,
  MAX_PK_DURATION_SECONDS,
  PK_INVITE_TIMEOUT_MS,
  PK_QUEUE_STALE_MS,
  PK_ROOM_HEARTBEAT_STALE_MS,
  sanitizeStreamToken,
  buildHostZegoStreamId,
  clampPkDuration,
  resolveGiftScoreMultiplier,
  isRoomHeartbeatFresh,
  toEpochMillis,
  normalizePkLiveType,
  checkLiveRoomPkEligibility,
  checkLiveVideoRoomEligibility,
  isHostBusyInPk,
  isAccountBannedOrSuspended,
  selectBestRandomOpponent,
  validateDirectPkInvitation,
  validateAcceptPkInvitation,
  computePkBattleWindow,
  computePkGiftScoreDelta,
  computePkBattleOutcome,
  evaluateBattleRecovery,
};

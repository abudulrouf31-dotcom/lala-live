"use strict";

/**
 * Pure, deterministic business logic for LALA LIVE Audio & Video Live Streaming Backend.
 *
 * Includes:
 *  - Official ZEGOCLOUD Token04 AES-256-CBC generator & privilege payload builder
 *    (strictly server-side; ZEGO_SERVER_SECRET must NEVER be compiled into client APKs)
 *  - Canonical liveType ("VIDEO" | "AUDIO") <-> legacy roomType ("video" | "voice_party") normalization
 *  - Deterministic Zego stream ID builders (1:1 parity with Android ZegoStreamNaming)
 *  - Server-side role & publish privilege validation (host, cohost, audience)
 *  - Publish-before-live transition validation
 *  - Heartbeat & stale live session expiry evaluation
 */

const crypto = require("crypto");

const ROOM_ID_PATTERN = /^[a-zA-Z0-9_-]{3,64}$/;
const USER_ID_PATTERN = /^[a-zA-Z0-9_-]{1,64}$/;
const STREAM_ID_PATTERN = /^[a-zA-Z0-9_-]{3,128}$/;

const LIVE_TYPE_VIDEO = "VIDEO";
const LIVE_TYPE_AUDIO = "AUDIO";

const INITIALIZING_STALE_MS = 45_000;
const LIVE_HEARTBEAT_STALE_MS = 90_000;
const DEFAULT_TOKEN_TTL_SECONDS = 3600;
const MIN_TOKEN_TTL_SECONDS = 120;
const MAX_TOKEN_TTL_SECONDS = 7200;

function makeRandomIv() {
  const chars = "0123456789abcdefghijklmnopqrstuvwxyz";
  const bytes = crypto.randomBytes(16);
  let iv = "";
  for (let i = 0; i < 16; i++) {
    iv += chars[bytes[i] % chars.length];
  }
  return iv;
}

function resolveAesAlgorithm(secretBuffer) {
  switch (secretBuffer.length) {
    case 16:
      return "aes-128-cbc";
    case 24:
      return "aes-192-cbc";
    case 32:
      return "aes-256-cbc";
    default:
      throw new Error(
        `Invalid ZEGO_SERVER_SECRET byte length (${secretBuffer.length}); expected 32 bytes.`
      );
  }
}

/**
 * Builds the ZEGOCLOUD Token04 room privilege payload.
 * Privilege key "1" = room login (1=allow, 0=deny).
 * Privilege key "2" = stream publish (1=allow, 0=deny).
 */
function buildRoomPrivilegePayload({ roomId, canPublish, allowedStreamIds = null }) {
  if (typeof roomId !== "string" || !ROOM_ID_PATTERN.test(roomId)) {
    throw new Error("Invalid roomId format.");
  }
  const streamList = Array.isArray(allowedStreamIds)
    ? allowedStreamIds.filter((s) => typeof s === "string" && STREAM_ID_PATTERN.test(s))
    : null;

  return JSON.stringify({
    room_id: roomId,
    privilege: {
      "1": 1,
      "2": canPublish ? 1 : 0,
    },
    stream_id_list: canPublish && streamList && streamList.length > 0 ? streamList : null,
  });
}

/**
 * Generates an official ZEGOCLOUD Token04 string using AES-256-CBC encryption.
 */
function generateToken04(appId, userId, serverSecret, effectiveTimeInSeconds, payload = "") {
  if (!Number.isInteger(appId) || appId <= 0) {
    throw new Error("appId must be a positive integer.");
  }
  if (typeof userId !== "string" || !USER_ID_PATTERN.test(userId)) {
    throw new Error(
      "userId must be a non-empty alphanumeric/underscore/hyphen string (max 64 chars)."
    );
  }
  if (typeof serverSecret !== "string" || Buffer.byteLength(serverSecret, "utf8") !== 32) {
    throw new Error("serverSecret must be a 32-byte string.");
  }
  if (
    !Number.isInteger(effectiveTimeInSeconds) ||
    effectiveTimeInSeconds < 60 ||
    effectiveTimeInSeconds > 86400
  ) {
    throw new Error("effectiveTimeInSeconds must be an integer between 60 and 86400.");
  }
  if (typeof payload !== "string") {
    throw new Error("payload must be a string.");
  }

  const createTime = Math.floor(Date.now() / 1000);
  const expireTime = createTime + effectiveTimeInSeconds;
  const nonce = crypto.randomInt(-2147483648, 2147483647);

  const tokenInfo = {
    app_id: appId,
    user_id: userId,
    nonce,
    ctime: createTime,
    expire: expireTime,
    payload,
  };

  const plainText = JSON.stringify(tokenInfo);
  const secretBuf = Buffer.from(serverSecret, "utf8");
  const ivStr = makeRandomIv();
  const ivBuf = Buffer.from(ivStr, "utf8");
  const algorithm = resolveAesAlgorithm(secretBuf);

  const cipher = crypto.createCipheriv(algorithm, secretBuf, ivBuf);
  const encryptedBuf = Buffer.concat([cipher.update(plainText, "utf8"), cipher.final()]);

  const b1 = Buffer.alloc(8);
  b1.writeBigInt64BE(BigInt(expireTime), 0);

  const b2 = Buffer.alloc(2);
  b2.writeUInt16BE(ivBuf.length, 0);

  const b3 = Buffer.alloc(2);
  b3.writeUInt16BE(encryptedBuf.length, 0);

  const packed = Buffer.concat([b1, b2, ivBuf, b3, encryptedBuf]);
  return {
    token: "04" + packed.toString("base64"),
    expireTimeSeconds: expireTime,
    expireTimeMillis: expireTime * 1000,
  };
}

/**
 * Unpacks and decrypts a Token04 for server-side verification and automated testing.
 */
function decryptToken04ForVerification(token, serverSecret) {
  if (typeof token !== "string" || !token.startsWith("04")) {
    throw new Error("Token must start with version prefix '04'.");
  }
  const raw = Buffer.from(token.slice(2), "base64");
  if (raw.length < 28) {
    throw new Error("Token binary payload is too short.");
  }
  const expireTime = Number(raw.readBigInt64BE(0));
  const ivLen = raw.readUInt16BE(8);
  const ivBuf = raw.subarray(10, 10 + ivLen);
  const cipherLenOffset = 10 + ivLen;
  const cipherLen = raw.readUInt16BE(cipherLenOffset);
  const cipherBuf = raw.subarray(cipherLenOffset + 2, cipherLenOffset + 2 + cipherLen);

  const secretBuf = Buffer.from(serverSecret, "utf8");
  const algorithm = resolveAesAlgorithm(secretBuf);
  const decipher = crypto.createDecipheriv(algorithm, secretBuf, ivBuf);
  const plainBuf = Buffer.concat([decipher.update(cipherBuf), decipher.final()]);
  const parsed = JSON.parse(plainBuf.toString("utf8"));

  return {
    headerExpireTime: expireTime,
    ivLength: ivLen,
    tokenInfo: parsed,
    parsedPayload: parsed.payload ? JSON.parse(parsed.payload) : null,
  };
}

/**
 * Matches Android ZegoStreamNaming.sanitizeToken exactly.
 */
function sanitizeZegoToken(raw, maxLen = 24) {
  const cleaned = String(raw || "").trim().replace(/[^A-Za-z0-9_-]/g, "");
  return cleaned.slice(0, maxLen) || "user";
}

/**
 * Matches Android ZegoStreamNaming.streamIdFor(roomId, userId, isHost = true).
 */
function buildHostZegoStreamId(roomId, uid) {
  return `lala_${sanitizeZegoToken(roomId, 28)}_host_${sanitizeZegoToken(uid, 24)}`;
}

/**
 * Matches Android ZegoStreamNaming.streamIdFor(roomId, userId, isHost = false).
 */
function buildSeatZegoStreamId(roomId, uid) {
  return `lala_${sanitizeZegoToken(roomId, 28)}_u_${sanitizeZegoToken(uid, 24)}`;
}

/**
 * Normalizes any incoming liveType / roomType / videoParty combination into canonical
 * "VIDEO" or "AUDIO".
 */
function normalizeLiveType({ liveType = "", roomType = "", videoParty = false } = {}) {
  const lt = String(liveType || "").trim().toUpperCase();
  if (lt === LIVE_TYPE_VIDEO) return LIVE_TYPE_VIDEO;
  if (lt === LIVE_TYPE_AUDIO) return LIVE_TYPE_AUDIO;

  const rt = String(roomType || "").trim().toLowerCase();
  if (rt === "video" || rt === "solo_video" || rt === "multi_guest_video" || rt === "video_party") {
    return LIVE_TYPE_VIDEO;
  }
  if (rt === "voice_party" || rt === "party" || rt === "audio" || rt === "audio_party") {
    return videoParty === true ? LIVE_TYPE_VIDEO : LIVE_TYPE_AUDIO;
  }
  return videoParty === true ? LIVE_TYPE_VIDEO : LIVE_TYPE_AUDIO;
}

/**
 * Maps canonical liveType + optional party mode into the legacy roomType string
 * expected by existing Android UI components.
 */
function toLegacyRoomType(liveType, requestedRoomType = "") {
  const rt = String(requestedRoomType || "").trim().toLowerCase();
  if (liveType === LIVE_TYPE_VIDEO) {
    if (rt === "voice_party" || rt === "party") return "voice_party";
    return "video";
  }
  return "voice_party";
}

function clampTokenTtl(rawSeconds) {
  const n = Math.floor(Number(rawSeconds || DEFAULT_TOKEN_TTL_SECONDS));
  if (!Number.isFinite(n)) return DEFAULT_TOKEN_TTL_SECONDS;
  return Math.max(MIN_TOKEN_TTL_SECONDS, Math.min(MAX_TOKEN_TTL_SECONDS, n));
}

/**
 * Validates room membership & ownership before issuing a ZEGOCLOUD Token04.
 *
 * Security rules:
 *  - "host" role requires roomDoc.hostUid === callerUid (or new room creation when allowNewHostRoom is true)
 *  - "cohost" / "guest" / "seat" requires callerUid to be host OR hold an active seat lock OR be an active PK opponent
 *  - "audience" / "viewer" ALWAYS receives canPublish = false (privilege["2"] = 0)
 *  - Ended / suspended rooms NEVER receive publish tokens
 */
function resolveTokenRoleAndPrivileges({
  callerUid,
  roomId,
  requestedRole = "audience",
  roomDoc = null,
  hasActiveSeatLock = false,
  isActivePkOpponent = false,
  allowNewHostRoom = false,
}) {
  const uid = String(callerUid || "").trim();
  const cleanRoomId = String(roomId || "").trim();
  if (!uid || !USER_ID_PATTERN.test(uid)) {
    return { allowed: false, code: "INVALID_USER_ID", reason: "Authenticated user ID is invalid." };
  }
  if (!cleanRoomId || !ROOM_ID_PATTERN.test(cleanRoomId)) {
    return { allowed: false, code: "INVALID_ROOM_ID", reason: "Invalid roomId format." };
  }

  const normalizedRole = String(requestedRole || "audience").trim().toLowerCase();
  const roomStatus = roomDoc ? String(roomDoc.status || "").trim().toLowerCase() : "";
  const isEnded = roomDoc && (roomDoc.endedAtMillis > 0 || roomStatus === "ended" || roomStatus === "suspended");
  const isHostOwner = roomDoc && String(roomDoc.hostUid || roomDoc.hostId || "").trim() === uid;

  if (normalizedRole === "host") {
    if (roomDoc) {
      if (isEnded) {
        return { allowed: false, code: "ROOM_ENDED", reason: "Cannot publish to an ended live room." };
      }
      if (!isHostOwner) {
        return {
          allowed: false,
          code: "HOST_OWNERSHIP_REQUIRED",
          reason: "Only the room host may request a host publish token.",
        };
      }
    } else if (!allowNewHostRoom) {
      return {
        allowed: false,
        code: "ROOM_NOT_FOUND",
        reason: "Live room must be initialized via startLiveSession before issuing a host token.",
      };
    }

    const hostStreamId = buildHostZegoStreamId(cleanRoomId, uid);
    return {
      allowed: true,
      role: "host",
      canPublish: true,
      allowedStreamIds: [hostStreamId],
    };
  }

  if (normalizedRole === "cohost" || normalizedRole === "guest" || normalizedRole === "seat") {
    if (!roomDoc || isEnded) {
      return { allowed: false, code: "ROOM_NOT_ACTIVE", reason: "Live room is not active." };
    }
    if (!isHostOwner && !hasActiveSeatLock && !isActivePkOpponent) {
      return {
        allowed: false,
        code: "SEAT_PERMISSION_REQUIRED",
        reason: "Co-host publish token requires an active seat lock or active PK match.",
      };
    }
    const allowedStreams = isHostOwner
      ? [buildHostZegoStreamId(cleanRoomId, uid)]
      : [buildSeatZegoStreamId(cleanRoomId, uid)];
    return {
      allowed: true,
      role: isHostOwner ? "host" : "cohost",
      canPublish: true,
      allowedStreamIds: allowedStreams,
    };
  }

  // Default: audience / viewer (strictly watch/listen-only, never allowed to publish)
  if (roomDoc && isEnded) {
    return { allowed: false, code: "ROOM_ENDED", reason: "This live broadcast has ended." };
  }
  return {
    allowed: true,
    role: "audience",
    canPublish: false,
    allowedStreamIds: null,
  };
}

/**
 * Validates that only the authenticated host of an initializing/live room can confirm
 * that ZEGOCLOUD has actually entered PUBLISHING state.
 */
function validatePublishConfirmation({ callerUid, roomDoc, streamId }) {
  if (!roomDoc) {
    return { ok: false, code: "ROOM_NOT_FOUND", reason: "Live session does not exist." };
  }
  const hostUid = String(roomDoc.hostUid || roomDoc.hostId || "").trim();
  if (!callerUid || hostUid !== String(callerUid).trim()) {
    return { ok: false, code: "PERMISSION_DENIED", reason: "Only the room host can confirm live publishing." };
  }
  const status = String(roomDoc.status || "").trim().toLowerCase();
  if (status === "ended" || status === "suspended" || Number(roomDoc.endedAtMillis || 0) > 0) {
    return { ok: false, code: "ROOM_ENDED", reason: "Live session has already ended." };
  }
  if (status !== "initializing" && status !== "live") {
    return { ok: false, code: "INVALID_STATE", reason: `Unexpected room status '${status}'.` };
  }
  const expectedStreamId = String(roomDoc.streamId || "").trim() || buildHostZegoStreamId(roomDoc.id || roomDoc.roomId, hostUid);
  const incomingStreamId = String(streamId || "").trim();
  if (incomingStreamId && expectedStreamId && incomingStreamId !== expectedStreamId) {
    return {
      ok: false,
      code: "STREAM_ID_MISMATCH",
      reason: "Confirmed streamId does not match the authorized room host streamId.",
    };
  }
  return {
    ok: true,
    streamId: expectedStreamId,
    liveType: normalizeLiveType({
      liveType: roomDoc.liveType,
      roomType: roomDoc.roomType,
      videoParty: roomDoc.videoParty === true,
    }),
  };
}

/**
 * Evaluates whether a live session in Firestore is stale/crashed and should be auto-ended.
 */
function isLiveSessionStale(roomDoc, nowMs) {
  if (!roomDoc) return false;
  const status = String(roomDoc.status || "").trim().toLowerCase();
  if (status === "ended" || status === "suspended" || Number(roomDoc.endedAtMillis || 0) > 0) {
    return false;
  }

  const createdMs = Number(roomDoc.createdAtMillis || 0);
  const heartbeatMs = Number(roomDoc.lastHeartbeatMillis || createdMs || 0);

  if (status === "initializing") {
    if (createdMs <= 0) return true;
    return nowMs - createdMs > INITIALIZING_STALE_MS;
  }

  if (status === "live") {
    if (heartbeatMs <= 0) return true;
    return nowMs - heartbeatMs > LIVE_HEARTBEAT_STALE_MS;
  }

  return false;
}

module.exports = {
  ROOM_ID_PATTERN,
  USER_ID_PATTERN,
  STREAM_ID_PATTERN,
  LIVE_TYPE_VIDEO,
  LIVE_TYPE_AUDIO,
  INITIALIZING_STALE_MS,
  LIVE_HEARTBEAT_STALE_MS,
  DEFAULT_TOKEN_TTL_SECONDS,
  buildRoomPrivilegePayload,
  generateToken04,
  decryptToken04ForVerification,
  sanitizeZegoToken,
  buildHostZegoStreamId,
  buildSeatZegoStreamId,
  normalizeLiveType,
  toLegacyRoomType,
  clampTokenTtl,
  resolveTokenRoleAndPrivileges,
  validatePublishConfirmation,
  isLiveSessionStale,
};

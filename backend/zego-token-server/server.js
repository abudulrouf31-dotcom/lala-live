"use strict";

const http = require("http");
const {
  ROOM_ID_PATTERN,
  STREAM_ID_PATTERN,
  buildRoomPrivilegePayload,
  generateToken04,
} = require("./token04");

const DEFAULT_TOKEN_TTL_SECONDS = 3600; // 1 hour (renewed automatically via onRoomTokenWillExpire)
const MAX_BODY_BYTES = 8 * 1024;

const DEFAULT_FIRESTORE_DATABASE_ID = "ai-studio-android-2a849b98-8594-46f8-90a2-c8b7eb783ab1";

let adminModule = null;
let firestoreInstance = null;

function initFirebaseAdminIfAvailable() {
  if (adminModule) return adminModule;
  const admin = require("firebase-admin");
  if (!admin.apps.length) {
    admin.initializeApp();
  }
  adminModule = admin;
  const dbId = (process.env.FIRESTORE_DATABASE_ID || DEFAULT_FIRESTORE_DATABASE_ID).trim();
  firestoreInstance = admin.firestore();
  if (dbId && dbId !== "(default)") {
    try {
      const { getFirestore } = require("firebase-admin/firestore");
      firestoreInstance = getFirestore(admin.app(), dbId);
    } catch (_) {
      firestoreInstance = admin.firestore();
    }
  }
  return adminModule;
}

/**
 * Authorizes requested publish privileges against Firestore state:
 * - 1-on-1 calls ("call_*"): verifies active/ringing participant in callSessions/{callId}.
 * - "host" requires liveRooms/{roomId}.hostUid === uid and status !== "ended".
 * - "cohost" requires activeSeatLocks/{uid}.roomId === roomId (atomic single-seat lock) or host ownership.
 * - "audience" strictly receives login-only privilege (publish = 0).
 */
async function resolveAuthorizedPrivilege({ uid, roomId, requestedRole, firestore }) {
  const normalizedRole = String(requestedRole || "audience").toLowerCase();
  if (!["host", "cohost", "audience"].includes(normalizedRole)) {
    const err = new Error("Invalid role. Must be 'host', 'cohost', or 'audience'.");
    err.statusCode = 400;
    throw err;
  }

  if (roomId.startsWith("call_")) {
    let callSnap = await firestore.collection("callSessions").doc(roomId).get();
    if (!callSnap.exists && roomId.startsWith("call_call_")) {
      callSnap = await firestore.collection("callSessions").doc(roomId.slice("call_".length)).get();
    }
    if (callSnap.exists) {
      const callData = callSnap.data() || {};
      const status = String(callData.status || "").toLowerCase();
      if (status !== "ringing" && status !== "active") {
        const err = new Error("Call session is no longer active.");
        err.statusCode = 409;
        throw err;
      }
      const participants = Array.isArray(callData.participantUids) ? callData.participantUids : [];
      const isParticipant =
        participants.includes(uid) || callData.callerUid === uid || callData.calleeUid === uid;
      if (!isParticipant) {
        const err = new Error("Only call participants may join this 1-on-1 call room.");
        err.statusCode = 403;
        throw err;
      }
      return { effectiveRole: "host", canPublish: true };
    }
  }

  if (normalizedRole === "audience") {
    return { effectiveRole: "audience", canPublish: false };
  }

  const roomSnap = await firestore.collection("liveRooms").doc(roomId).get();
  if (!roomSnap.exists) {
    const err = new Error("Live room not found.");
    err.statusCode = 404;
    throw err;
  }
  const roomData = roomSnap.data() || {};
  if (roomData.status === "ended") {
    const err = new Error("Live room has already ended.");
    err.statusCode = 409;
    throw err;
  }

  if (roomData.hostUid === uid) {
    return { effectiveRole: "host", canPublish: true };
  }

  if (normalizedRole === "host") {
    const err = new Error("Only the room host may request a host publish token.");
    err.statusCode = 403;
    throw err;
  }

  // Co-host / seated speaker check: enforce Phase 3 atomic single-seat lock!
  const lockSnap = await firestore.collection("activeSeatLocks").doc(uid).get();
  if (lockSnap.exists) {
    const lockData = lockSnap.data() || {};
    if (lockData.roomId === roomId) {
      return { effectiveRole: "cohost", canPublish: true };
    }
  }

  const err = new Error("Active seat lock in this room is required before publishing.");
  err.statusCode = 403;
  throw err;
}

/**
 * Core Zero-Trust Token Handler shared by standalone Cloud Run HTTP server & Firebase Cloud Functions.
 */
async function handleTokenRequest({
  authHeader,
  body,
  verifyIdToken,
  firestore,
  env = process.env,
}) {
  const appId = Number.parseInt(String(env.ZEGO_APP_ID || ""), 10);
  const serverSecret = String(env.ZEGO_SERVER_SECRET || "");
  if (!Number.isInteger(appId) || appId <= 0 || Buffer.byteLength(serverSecret, "utf8") !== 32) {
    return {
      statusCode: 500,
      body: { error: "Server ZEGOCLOUD credentials are not properly configured." },
    };
  }

  if (typeof authHeader !== "string" || !authHeader.startsWith("Bearer ")) {
    return {
      statusCode: 401,
      body: { error: "Missing or invalid Authorization Bearer token." },
    };
  }
  const idToken = authHeader.slice("Bearer ".length).trim();
  if (!idToken) {
    return { statusCode: 401, body: { error: "Empty Firebase ID token." } };
  }

  let decoded;
  try {
    decoded = await verifyIdToken(idToken);
  } catch (_) {
    return { statusCode: 401, body: { error: "Invalid or expired Firebase ID token." } };
  }

  const uid = decoded && decoded.uid;
  if (!uid) {
    return { statusCode: 401, body: { error: "Verified token missing uid." } };
  }

  const roomId = body && typeof body.roomId === "string" ? body.roomId.trim() : "";
  const requestedRole = body && typeof body.role === "string" ? body.role.trim() : "audience";
  const requestedStreamId =
    body && typeof body.streamId === "string" ? body.streamId.trim() : null;

  if (!ROOM_ID_PATTERN.test(roomId)) {
    return { statusCode: 400, body: { error: "Invalid roomId parameter." } };
  }

  let authz;
  try {
    authz = await resolveAuthorizedPrivilege({
      uid,
      roomId,
      requestedRole,
      firestore,
    });
  } catch (err) {
    return {
      statusCode: err.statusCode || 403,
      body: { error: err.message || "Forbidden." },
    };
  }

  // Pin stream_id_list to the user's own deterministic stream ID when publishing
  const allowedStreamIds =
    authz.canPublish && requestedStreamId && STREAM_ID_PATTERN.test(requestedStreamId) && requestedStreamId.includes(uid.replace(/[^a-zA-Z0-9_-]/g, "").slice(0, 24))
      ? [requestedStreamId]
      : null;

  const ttlSeconds = Math.min(
    Math.max(Number.parseInt(String(env.ZEGO_TOKEN_TTL_SECONDS || DEFAULT_TOKEN_TTL_SECONDS), 10) || DEFAULT_TOKEN_TTL_SECONDS, 300),
    7200
  );

  const privilegePayload = buildRoomPrivilegePayload({
    roomId,
    canPublish: authz.canPublish,
    allowedStreamIds,
  });

  const { token, expireTimeMillis } = generateToken04(
    appId,
    uid,
    serverSecret,
    ttlSeconds,
    privilegePayload
  );

  return {
    statusCode: 200,
    body: {
      token,
      appId,
      roomId,
      userId: uid,
      role: authz.effectiveRole,
      canPublish: authz.canPublish,
      expiresAtMillis: expireTimeMillis,
    },
  };
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    let total = 0;
    const chunks = [];
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > MAX_BODY_BYTES) {
        reject(Object.assign(new Error("Payload too large"), { statusCode: 413 }));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      try {
        const raw = Buffer.concat(chunks).toString("utf8").trim();
        resolve(raw ? JSON.parse(raw) : {});
      } catch (_) {
        reject(Object.assign(new Error("Invalid JSON body"), { statusCode: 400 }));
      }
    });
    req.on("error", reject);
  });
}

function sendJson(res, statusCode, payload) {
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
  });
  res.end(body);
}

/**
 * Firebase Cloud Functions v1/v2 or Cloud Run HTTP handler.
 */
async function zegoTokenHandler(req, res) {
  if (req.method === "GET" && (req.url === "/healthz" || req.url === "/health")) {
    return sendJson(res, 200, { status: "ok", service: "lala-live-zego-token-server" });
  }
  if (req.method !== "POST") {
    return sendJson(res, 405, { error: "Method Not Allowed. Use POST." });
  }

  let body;
  try {
    body = req.body && typeof req.body === "object" ? req.body : await readJsonBody(req);
  } catch (err) {
    return sendJson(res, err.statusCode || 400, { error: err.message });
  }

  const admin = initFirebaseAdminIfAvailable();
  const result = await handleTokenRequest({
    authHeader: req.headers["authorization"] || req.headers["Authorization"],
    body,
    verifyIdToken: (t) => admin.auth().verifyIdToken(t, true),
    firestore: firestoreInstance,
  });

  return sendJson(res, result.statusCode, result.body);
}

if (require.main === module) {
  const port = Number.parseInt(process.env.PORT || "8080", 10);
  const server = http.createServer((req, res) => {
    zegoTokenHandler(req, res).catch(() => {
      sendJson(res, 500, { error: "Internal server error." });
    });
  });
  server.listen(port, () => {
    console.log(`LALA LIVE ZegoCloud Token04 Server listening on port ${port}`);
  });
}

module.exports = {
  handleTokenRequest,
  resolveAuthorizedPrivilege,
  zegoTokenHandler,
};

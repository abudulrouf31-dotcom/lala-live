const express = require("express");
const cors = require("cors");
const helmet = require("helmet");
const admin = require("firebase-admin");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const {
  CEO_EMAIL,
  isVerifiedCeoToken,
  computeAdminCoinAdjustment,
  computeFaceVerificationCeoDecision,
  validateUserAccountModeration,
  sanitizeStaffPermissionMatrix,
  buildEconomyLedgerEntry,
  matchesGlobalUserQuery,
} = require("../../backend/firebase-functions/settlement.logic");

const DEFAULT_DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-2a849b98-8594-46f8-90a2-c8b7eb783ab1";

function parseAllowedOrigins(raw) {
  return String(
    raw ||
      "https://crushliveagencyapp.com,https://www.crushliveagencyapp.com,https://admin.crushliveagencyapp.com,http://localhost:5173,http://localhost:4173"
  )
    .split(",")
    .map((s) => s.trim())
    .filter((s) => Boolean(s) && s !== "*");
}

/**
 * Factory accepting injected auth/db dependencies for deterministic unit testing
 * while defaulting to real Firebase Admin SDK connected to the existing project.
 */
function createAdminApiApp({ authService = null, dbService = null, allowedOrigins = null } = {}) {
  let auth = authService;
  let db = dbService;
  if (!auth || !db) {
    if (!admin.apps.length) {
      admin.initializeApp({
        projectId: process.env.FIREBASE_PROJECT_ID || "gen-lang-client-0187003112",
      });
    }
    auth = auth || admin.auth();
    db = db || getFirestore(DEFAULT_DATABASE_ID);
  }

  const origins = allowedOrigins || parseAllowedOrigins(process.env.ALLOWED_ORIGINS);
  const app = express();
  app.use(helmet());
  app.use(express.json({ limit: "256kb" }));
  app.use(
    cors({
      origin(origin, callback) {
        if (!origin) return callback(null, true);
        if (origins.includes(origin)) return callback(null, true);
        return callback(new Error("Origin not allowed by CEO Admin CORS policy"));
      },
      credentials: true,
    })
  );

  // Strict Bearer Firebase ID Token verification + Verified CEO or active staffRoles RBAC check
  function requireAdmin(permField = null, ceoOnly = false) {
    return async (req, res, next) => {
      try {
        const header = String(req.headers.authorization || "");
        if (!header.startsWith("Bearer ")) {
          return res.status(401).json({ ok: false, error: "missing_bearer_token" });
        }
        const idToken = header.slice(7).trim();
        const decoded = await auth.verifyIdToken(idToken, true);
        if (isVerifiedCeoToken(decoded)) {
          req.adminActor = {
            uid: decoded.uid,
            email: decoded.email,
            actorName: String(decoded.name || "CEO"),
            isCeo: true,
          };
          return next();
        }
        if (ceoOnly) {
          return res.status(403).json({ ok: false, error: "verified_ceo_required" });
        }
        const staffSnap = await db.collection("staffRoles").doc(decoded.uid).get();
        if (!staffSnap.exists) {
          return res.status(403).json({ ok: false, error: "unauthorized_staff" });
        }
        const staffData = staffSnap.data() || {};
        if (staffData.active !== true) {
          return res.status(403).json({ ok: false, error: "staff_inactive" });
        }
        if (permField && staffData[permField] !== true) {
          return res.status(403).json({ ok: false, error: `missing_permission:${permField}` });
        }
        req.adminActor = {
          uid: decoded.uid,
          email: decoded.email || "",
          actorName: String(staffData.userName || decoded.name || "Admin"),
          isCeo: false,
          permissions: staffData,
        };
        return next();
      } catch (err) {
        return res.status(401).json({ ok: false, error: "invalid_or_revoked_token" });
      }
    };
  }

  app.get("/api/health", (_req, res) => {
    res.json({
      ok: true,
      service: "lala-live-ceo-admin-api",
      projectId: process.env.FIREBASE_PROJECT_ID || "gen-lang-client-0187003112",
      databaseId: DEFAULT_DATABASE_ID,
      timestamp: Date.now(),
    });
  });

  app.get("/api/auth/session", requireAdmin(), (req, res) => {
    res.json({
      ok: true,
      actor: req.adminActor,
      ceoEmailPolicy: CEO_EMAIL,
    });
  });

  app.get("/api/users/search", requireAdmin("permUserManagement"), async (req, res) => {
    try {
      const q = String(req.query.q || "").trim();
      const snap = await db.collection("users").limit(400).get();
      const matched = [];
      snap.forEach((d) => {
        const u = { userId: d.id, ...d.data() };
        if (!q) {
          matched.push({ score: 1, user: u });
        } else {
          const hit = matchesGlobalUserQuery(u, q);
          if (hit.matched) matched.push({ score: hit.score, matchedBy: hit.matchedBy, user: u });
        }
      });
      matched.sort((a, b) => b.score - a.score);
      res.json({ ok: true, results: matched.slice(0, 50) });
    } catch (err) {
      res.status(500).json({ ok: false, error: err.message });
    }
  });

  app.post("/api/users/:uid/status", requireAdmin("permUserManagement"), async (req, res) => {
    try {
      const targetUid = String(req.params.uid || "").trim();
      const { status = "active", role = null, reason = "" } = req.body || {};
      const userRef = db.collection("users").doc(targetUid);
      const userSnap = await userRef.get();
      if (!userSnap.exists) return res.status(404).json({ ok: false, error: "user_not_found" });
      const prev = userSnap.data() || {};

      const check = validateUserAccountModeration({
        targetUid,
        actorUid: req.adminActor.uid,
        targetEmail: prev.email || "",
        newStatus: status,
        newRole: role,
      });
      if (!check.ok) return res.status(403).json({ ok: false, error: check.reason });

      const patch = {
        accountStatus: check.status,
        status: check.status,
        moderationReason: String(reason || "").slice(0, 240),
        updatedAt: FieldValue.serverTimestamp(),
      };
      if (check.role) patch.role = check.role;
      await userRef.update(patch);

      if (check.shouldRevokeTokens && typeof auth.revokeRefreshTokens === "function") {
        await auth.revokeRefreshTokens(targetUid).catch(() => {});
      }
      await db.collection("admin_audit_logs").doc(`aal_api_mod_${targetUid}_${Date.now()}`).set({
        adminUid: req.adminActor.uid,
        adminName: req.adminActor.actorName,
        adminRole: req.adminActor.isCeo ? "ceo" : "admin",
        actionType: `account_${check.status}`,
        affectedUserId: targetUid,
        financialOperation: false,
        previousValue: `status=${prev.accountStatus || "active"}`,
        newValue: `status=${check.status}`,
        summary: `API moderation on ${targetUid} -> ${check.status}`,
        createdAtMillis: Date.now(),
        timestamp: FieldValue.serverTimestamp(),
      });

      res.json({ ok: true, targetUid, status: check.status, tokensRevoked: check.shouldRevokeTokens });
    } catch (err) {
      res.status(500).json({ ok: false, error: err.message });
    }
  });

  app.post("/api/users/:uid/coins", requireAdmin("permCoinManagement"), async (req, res) => {
    try {
      const targetUid = String(req.params.uid || "").trim();
      const { amountCoins, direction = "add", reason = "API CEO coin adjust" } = req.body || {};
      const userRef = db.collection("users").doc(targetUid);
      const nowMs = Date.now();
      const txId = `api_coin_${targetUid.slice(0, 8)}_${nowMs}`;

      const outcome = await db.runTransaction(async (tx) => {
        const snap = await tx.get(userRef);
        if (!snap.exists) throw new Error("user_not_found");
        const u = snap.data() || {};
        const calc = computeAdminCoinAdjustment({
          currentCoinsBalance: Number(u.coinsBalance || 0),
          amountCoins,
          direction,
        });
        if (!calc.ok) throw new Error(calc.reason);

        tx.update(userRef, {
          coinsBalance: calc.newBalance,
          updatedAt: FieldValue.serverTimestamp(),
        });
        tx.set(
          db.collection("coinEconomyLedger").doc(txId),
          buildEconomyLedgerEntry({
            txId,
            senderUid: req.adminActor.uid,
            senderName: req.adminActor.actorName,
            receiverUid: targetUid,
            receiverName: String(u.displayName || "User"),
            transactionType: calc.direction === "add" ? "admin_credit" : "admin_deduct",
            coinAmount: calc.amount,
            previousBalance: calc.previousBalance,
            newBalance: calc.newBalance,
            currency: "COINS",
            status: "completed",
            note: String(reason || "").slice(0, 200),
            createdAtMillis: nowMs,
            serverTimestampValue: FieldValue.serverTimestamp(),
          })
        );
        return calc;
      });
      res.json({ ok: true, txId, ...outcome });
    } catch (err) {
      const code = err.message === "user_not_found" ? 404 : 400;
      res.status(code).json({ ok: false, error: err.message });
    }
  });

  app.post("/api/face-verification/:requestId/decision", requireAdmin("permFaceVerification"), async (req, res) => {
    try {
      const requestId = String(req.params.requestId || "").trim();
      const { decision, reviewNote = "" } = req.body || {};
      const calc = computeFaceVerificationCeoDecision({ decision });
      if (!calc.ok) return res.status(400).json({ ok: false, error: calc.reason });

      const reqRef = db.collection("faceVerificationRequests").doc(requestId);
      const reqSnap = await reqRef.get();
      if (!reqSnap.exists) return res.status(404).json({ ok: false, error: "request_not_found" });
      const reqData = reqSnap.data() || {};
      const targetUid = String(reqData.userId || "").trim();

      await reqRef.update({
        status: calc.requestStatus,
        permanentlyBlocked: calc.permanentlyBlocked,
        reviewedByUid: req.adminActor.uid,
        reviewedByName: req.adminActor.actorName,
        reviewNote: String(reviewNote || "").slice(0, 300),
        updatedAt: FieldValue.serverTimestamp(),
      });
      if (targetUid) {
        const patch = {
          faceVerificationStatus: calc.userFaceStatus,
          blueTickVerified: calc.blueTickVerified,
          verifiedBadge: calc.blueTickVerified,
          updatedAt: FieldValue.serverTimestamp(),
        };
        if (calc.suspendAccount) {
          patch.accountStatus = "suspended";
          patch.status = "suspended";
        }
        await db.collection("users").doc(targetUid).update(patch);
      }
      res.json({ ok: true, requestId, ...calc });
    } catch (err) {
      res.status(500).json({ ok: false, error: err.message });
    }
  });

  app.post("/api/staff/:uid/permissions", requireAdmin(null, true), async (req, res) => {
    try {
      const targetUid = String(req.params.uid || "").trim();
      if (!targetUid || targetUid === req.adminActor.uid) {
        return res.status(400).json({ ok: false, error: "invalid_target_uid" });
      }
      const { roleTitle = "Admin Manager", role = "admin", active = true, permissions = {} } = req.body || {};
      const normalized = sanitizeStaffPermissionMatrix(permissions);
      await db.collection("staffRoles").doc(targetUid).set(
        {
          userId: targetUid,
          roleTitle: String(roleTitle).slice(0, 60),
          role: String(role).slice(0, 32),
          active: Boolean(active),
          ...normalized,
          updatedByUid: req.adminActor.uid,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
      res.json({ ok: true, targetUid, active: Boolean(active), permissions: normalized });
    } catch (err) {
      res.status(500).json({ ok: false, error: err.message });
    }
  });

  // Error handler for rejected CORS origins or invalid JSON
  app.use((err, _req, res, _next) => {
    if (err && String(err.message || "").includes("CORS")) {
      return res.status(403).json({ ok: false, error: "cors_origin_denied" });
    }
    return res.status(500).json({ ok: false, error: "internal_server_error" });
  });

  return app;
}

if (require.main === module) {
  const port = Number(process.env.PORT || 8080);
  const app = createAdminApiApp();
  app.listen(port, () => {
    console.log(`LALA LIVE CEO Admin API listening on port ${port}`);
  });
}

module.exports = { createAdminApiApp, parseAllowedOrigins };

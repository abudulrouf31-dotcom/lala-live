"use strict";

/**
 * LALA LIVE — Production Audio & Video Live Streaming Cloud Functions v2.
 *
 * Exports:
 *  - generateZegoToken           : Issues server-signed ZEGOCLOUD Token04 (zero secret in APK)
 *  - startLiveSession            : Initializes a room in status="initializing" (NOT yet live in discovery) + issues host Token04
 *  - confirmLiveSessionPublished : Called ONLY after ZEGOCLOUD reports ZegoPublisherState.PUBLISHING; transitions to status="live", sets user ONLINE, notifies followers
 *  - liveSessionHeartbeat        : Refreshes host heartbeat, live duration, and verified viewer count
 *  - joinLiveSession             : Registers viewer presence, increments viewerCount, issues audience Token04 (canPublish=false)
 *  - leaveLiveSession            : Removes viewer presence and decrements viewerCount safely
 *  - endLiveSession              : Atomically ends live session, clears seats, ends active PK, clears PK queue, notifies viewers, marks host offline
 *  - cleanupStaleLiveSessions    : Scheduled 1-minute watchdog that cleans up crashed/disconnected initializing or live rooms
 */

const crypto = require("crypto");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { FieldValue, Timestamp } = require("firebase-admin/firestore");
const {
  LIVE_TYPE_VIDEO,
  LIVE_TYPE_AUDIO,
  DEFAULT_TOKEN_TTL_SECONDS,
  buildRoomPrivilegePayload,
  generateToken04,
  buildHostZegoStreamId,
  normalizeLiveType,
  toLegacyRoomType,
  clampTokenTtl,
  resolveTokenRoleAndPrivileges,
  validatePublishConfirmation,
  isLiveSessionStale,
} = require("./liveStreaming.logic");
const { computePkBattleOutcome } = require("./pkBattle.logic");

const REGION = "asia-southeast1";

function createLiveStreamingFunctions({
  db,
  requireActiveAccount,
  dispatchFcmToUsers,
  buildHostLivePushPayload,
}) {
  function readZegoServerCredentials() {
    const appIdRaw = String(process.env.ZEGO_APP_ID || "").trim();
    const serverSecret = String(process.env.ZEGO_SERVER_SECRET || "").trim();
    const appId = Number.parseInt(appIdRaw, 10);
    const configured = Number.isInteger(appId) && appId > 0 && Buffer.byteLength(serverSecret, "utf8") === 32;
    return { appId: Number.isInteger(appId) && appId > 0 ? appId : 0, serverSecret, configured };
  }

  function issueServerToken04({ uid, roomId, role, canPublish, allowedStreamIds, ttlSeconds }) {
    const creds = readZegoServerCredentials();
    if (!creds.configured) {
      return {
        configured: false,
        appId: creds.appId,
        token: "",
        expiresAtMillis: 0,
      };
    }
    const effectiveTtl = clampTokenTtl(ttlSeconds || DEFAULT_TOKEN_TTL_SECONDS);
    const payload = buildRoomPrivilegePayload({
      roomId,
      canPublish,
      allowedStreamIds,
    });
    const issued = generateToken04(creds.appId, uid, creds.serverSecret, effectiveTtl, payload);
    return {
      configured: true,
      appId: creds.appId,
      token: issued.token,
      roomId,
      userId: uid,
      role,
      canPublish,
      allowedStreamIds: allowedStreamIds || [],
      expiresAtSeconds: issued.expireTimeSeconds,
      expiresAtMillis: issued.expireTimeMillis,
    };
  }

  async function hasActiveSeatLockForUser(roomId, uid) {
    const seatsSnap = await db
      .collection("liveRooms")
      .doc(roomId)
      .collection("seats")
      .where("userUid", "==", uid)
      .limit(1)
      .get()
      .catch(() => null);
    return Boolean(seatsSnap && !seatsSnap.empty);
  }

  /**
   * Safely cleans up a live room: marks status="ended", resets host user live status,
   * clears seats, clears PK matchmaking queue, ends any active PK battle, and posts ROOM_ENDED.
   */
  async function terminateLiveRoomInternal({ roomId, reason = "host_ended", durationSeconds = 0, nowMs = Date.now() }) {
    const roomRef = db.collection("liveRooms").doc(roomId);
    let hostUid = "";
    let activePkBattleId = "";
    let alreadyEnded = false;

    await db.runTransaction(async (tx) => {
      const roomSnap = await tx.get(roomRef);
      if (!roomSnap.exists) {
        alreadyEnded = true;
        return;
      }
      const room = roomSnap.data() || {};
      hostUid = String(room.hostUid || room.hostId || "").trim();
      activePkBattleId = String(room.pkBattleId || "").trim();
      const status = String(room.status || "").toLowerCase();
      if (status === "ended" && Number(room.endedAtMillis || 0) > 0) {
        alreadyEnded = true;
      }

      tx.update(roomRef, {
        status: "ended",
        streamPublished: false,
        endedAtMillis: Number(room.endedAtMillis || 0) > 0 ? room.endedAtMillis : nowMs,
        endedAt: FieldValue.serverTimestamp(),
        endReason: String(reason || "host_ended").slice(0, 64),
        durationSeconds: Math.max(0, Math.floor(Number(durationSeconds || room.durationSeconds || 0))),
        viewerCount: 0,
        pkActive: false,
        pkBattleId: "",
        pkOpponentUid: "",
        pkOpponentRoomId: "",
        pkOpponentStreamId: "",
        updatedAt: FieldValue.serverTimestamp(),
      });

      if (hostUid) {
        tx.set(
          db.collection("users").doc(hostUid),
          {
            isLive: false,
            liveOnline: false,
            liveType: "",
            currentLiveRoomId: "",
            lastLiveEndedAtMillis: nowMs,
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
        tx.delete(db.collection("pk_match_queue").doc(hostUid));
      }

      if (!alreadyEnded) {
        const endMsgRef = roomRef.collection("messages").doc(`sys_end_${nowMs}`);
        tx.set(endMsgRef, {
          id: endMsgRef.id,
          senderUid: hostUid || "system",
          senderName: "System",
          text: reason === "stale_timeout" ? "Host disconnected. Broadcast ended." : "Live broadcast has ended.",
          type: "ROOM_ENDED",
          timestampMillis: nowMs,
          createdAt: FieldValue.serverTimestamp(),
        });
      }
    });

    // Clean up occupied seat locks so no ghost co-hosts linger
    const seatsSnap = await roomRef.collection("seats").limit(20).get().catch(() => null);
    if (seatsSnap && !seatsSnap.empty) {
      const batch = db.batch();
      seatsSnap.docs.forEach((doc) => batch.delete(doc.ref));
      await batch.commit().catch(() => {});
    }

    // If this room was in an active PK battle, gracefully conclude the battle and release the opponent
    if (activePkBattleId) {
      await concludePkBattleOnHostExit({
        battleId: activePkBattleId,
        exitingHostUid: hostUid,
        reason: reason === "stale_timeout" ? "host_disconnected" : "host_ended_live",
        nowMs,
      }).catch(() => {});
    }

    return { roomId, hostUid, ended: true, alreadyEnded };
  }

  async function concludePkBattleOnHostExit({ battleId, exitingHostUid, reason, nowMs }) {
    const battleRef = db.collection("pk_battles").doc(battleId);
    await db.runTransaction(async (tx) => {
      const bSnap = await tx.get(battleRef);
      if (!bSnap.exists) return;
      const b = bSnap.data() || {};
      if (String(b.status || "").toLowerCase() !== "active") return;

      const outcome = computePkBattleOutcome({
        hostAId: b.hostAId,
        hostBId: b.hostBId,
        scoreA: b.scoreA || 0,
        scoreB: b.scoreB || 0,
        forfeitHostUid: exitingHostUid || null,
      });

      tx.update(battleRef, {
        status: "ended",
        winnerId: outcome.winnerId,
        endReason: reason,
        endedAtMillis: nowMs,
        endedAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });

      const roomIds = [String(b.roomAId || ""), String(b.roomBId || "")].filter(Boolean);
      for (const rId of roomIds) {
        tx.set(
          db.collection("liveRooms").doc(rId),
          {
            pkActive: false,
            pkBattleId: "",
            pkOpponentUid: "",
            pkOpponentRoomId: "",
            pkOpponentStreamId: "",
            pkWinnerId: outcome.winnerId || "",
            pkEndsAtMillis: 0,
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      }

      const hostIds = [String(b.hostAId || ""), String(b.hostBId || "")].filter(Boolean);
      for (const hUid of hostIds) {
        tx.set(
          db.collection("users").doc(hUid),
          {
            isInPk: false,
            activePkId: "",
            updatedAt: FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      }
    });
  }

  /**
   * 1. generateZegoToken
   * Issues a short-lived, room-scoped ZEGOCLOUD Token04 signed strictly on the server.
   */
  const generateZegoToken = onCall({ region: REGION }, async (request) => {
    const uid = await requireActiveAccount(request);

    const data = request.data || {};
    const roomId = String(data.roomId || "").trim();
    const requestedRole = String(data.role || "audience").trim().toLowerCase();
    const ttlSeconds = clampTokenTtl(data.ttlSeconds || DEFAULT_TOKEN_TTL_SECONDS);

    const roomSnap = roomId ? await db.collection("liveRooms").doc(roomId).get() : null;
    const roomDoc = roomSnap && roomSnap.exists ? { id: roomSnap.id, ...roomSnap.data() } : null;

    let hasSeatLock = false;
    let isPkOpp = false;
    if (roomDoc && (requestedRole === "cohost" || requestedRole === "guest" || requestedRole === "seat")) {
      hasSeatLock = await hasActiveSeatLockForUser(roomId, uid);
      isPkOpp = roomDoc.pkActive === true && String(roomDoc.pkOpponentUid || "") === uid;
    }

    const decision = resolveTokenRoleAndPrivileges({
      callerUid: uid,
      roomId,
      requestedRole,
      roomDoc,
      hasActiveSeatLock: hasSeatLock,
      isActivePkOpponent: isPkOpp,
      allowNewHostRoom: false,
    });

    if (!decision.allowed) {
      throw new HttpsError("permission-denied", `${decision.code}: ${decision.reason}`);
    }

    const issued = issueServerToken04({
      uid,
      roomId,
      role: decision.role,
      canPublish: decision.canPublish,
      allowedStreamIds: decision.allowedStreamIds,
      ttlSeconds,
    });

    if (!issued.configured) {
      throw new HttpsError(
        "failed-precondition",
        "ZEGO_TOKEN_BACKEND_UNCONFIGURED: Configure ZEGO_APP_ID and ZEGO_SERVER_SECRET on Firebase Cloud Functions."
      );
    }

    return {
      ok: true,
      appId: issued.appId,
      token: issued.token,
      roomId: issued.roomId,
      userId: issued.userId,
      role: issued.role,
      canPublish: issued.canPublish,
      allowedStreamIds: issued.allowedStreamIds,
      expiresAtSeconds: issued.expiresAtSeconds,
      expiresAtMillis: issued.expiresAtMillis,
    };
  });

  /**
   * 2. startLiveSession
   * Registers a live session in status="initializing" (NOT visible in discovery yet)
   * and returns roomId, streamId, liveType, and fresh host Token04.
   * Closes any stale/duplicate live sessions owned by this host to prevent duplicate listings.
   */
  const startLiveSession = onCall({ region: REGION }, async (request) => {
    const uid = await requireActiveAccount(request);

    const data = request.data || {};
    const nowMs = Date.now();
    const userSnap = await db.collection("users").doc(uid).get();
    const user = userSnap.exists ? userSnap.data() || {} : {};

    const liveType = normalizeLiveType({
      liveType: data.liveType,
      roomType: data.roomType,
      videoParty: data.videoParty === true,
    });
    const roomType = toLegacyRoomType(liveType, data.roomType);
    const videoParty = liveType === LIVE_TYPE_VIDEO && roomType === "voice_party";

    // Prevent duplicate active/initializing rooms for the same host
    const existingRoomsSnap = await db
      .collection("liveRooms")
      .where("hostUid", "==", uid)
      .where("status", "in", ["initializing", "live"])
      .limit(10)
      .get()
      .catch(() => null);

    if (existingRoomsSnap && !existingRoomsSnap.empty) {
      for (const doc of existingRoomsSnap.docs) {
        await terminateLiveRoomInternal({
          roomId: doc.id,
          reason: "replaced_by_new_session",
          nowMs,
        });
      }
    }

    const roomId = `live_${crypto.randomBytes(8).toString("hex")}`;
    const streamId = buildHostZegoStreamId(roomId, uid);
    const title = String(data.title || `${user.name || "Host"}'s Live`).trim().slice(0, 80);
    const country = String(data.country || user.country || "Pakistan").trim().slice(0, 32);
    const language = String(data.language || user.language || "English").trim().slice(0, 40);
    const category = String(data.category || (liveType === LIVE_TYPE_AUDIO ? "Party" : "Video")).trim().slice(0, 32);
    const coverUri = String(data.coverUri || data.coverImage || user.avatarUri || "").slice(0, 248000);
    const seatCount = Math.max(4, Math.min(16, Math.floor(Number(data.seatCount || 9))));
    const tags = Array.isArray(data.tags)
      ? data.tags.map((t) => String(t || "").trim().slice(0, 24)).filter(Boolean).slice(0, 5)
      : [];

    const hostProfile = {
      uid,
      lalaId: String(user.lalaId || "").slice(0, 24),
      name: String(user.name || "Host").slice(0, 60),
      avatarUri: String(user.avatarUri || "").slice(0, 248000),
      vipLevel: Math.max(0, Math.floor(Number(user.vipLevel || 0))),
      wealthLevel: Math.max(1, Math.floor(Number(user.wealthLevel || 1))),
      country,
    };

    const roomDoc = {
      id: roomId,
      roomId,
      hostId: uid,
      hostUid: uid,
      hostLalaId: hostProfile.lalaId,
      hostName: hostProfile.name,
      hostCountry: country,
      hostAvatar: hostProfile.avatarUri,
      hostStreamingLevel: Math.max(1, Math.min(300, Math.floor(Number(user.streamingLevel || 1)))),
      hostFrameId: String(user.equippedFrameId || "").slice(0, 64),
      hostProfile,
      title,
      country,
      language,
      category,
      tags,
      liveType,
      roomType,
      videoParty,
      streamId,
      streamPublished: false,
      status: "initializing",
      coverUri,
      coverImage: coverUri,
      coverMode: String(data.coverMode || "professional") === "chill" ? "chill" : "professional",
      seatCount,
      viewerCount: 0,
      pointsEarned: 0,
      newFollowers: 0,
      likesCount: 0,
      giftTotal: 0,
      durationSeconds: 0,
      privateRoom: data.privateRoom === true,
      roomPasswordHash: String(data.roomPasswordHash || "").slice(0, 128),
      pkActive: false,
      pkBattleId: "",
      pkOpponentUid: "",
      pkOpponentRoomId: "",
      pkOpponentStreamId: "",
      pkScoreHost: 0,
      pkScoreOpponent: 0,
      wishTarget: 0,
      wishProgress: 0,
      chatClearedAtMillis: 0,
      allowAudienceGifts: true,
      invisibleSpectators: false,
      micApprovalRequired: false,
      micRequestScope: "all",
      mutedUserUids: [],
      kickedUids: [],
      startedAt: null,
      createdAtMillis: nowMs,
      lastHeartbeatMillis: nowMs,
      lastHeartbeat: Timestamp.fromMillis(nowMs),
      endedAtMillis: 0,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    };

    await db.collection("liveRooms").doc(roomId).set(roomDoc);

    // Issue host Token04 right away if server credentials are configured
    const issuedToken = issueServerToken04({
      uid,
      roomId,
      role: "host",
      canPublish: true,
      allowedStreamIds: [streamId],
      ttlSeconds: DEFAULT_TOKEN_TTL_SECONDS,
    });

    return {
      ok: true,
      roomId,
      streamId,
      liveType,
      roomType,
      videoParty,
      status: "initializing",
      hostProfile,
      createdAtMillis: nowMs,
      zegoToken: issuedToken.configured ? issuedToken.token : "",
      zegoAppId: issuedToken.appId,
      zegoExpiresAtMillis: issuedToken.expiresAtMillis,
      zegoTokenConfigured: issuedToken.configured,
    };
  });

  /**
   * 3. confirmLiveSessionPublished
   * Called ONLY AFTER ZEGOCLOUD reports ZegoPublisherState.PUBLISHING on the host device.
   * Atomically flips status="live", streamPublished=true, marks user ONLINE/LIVE,
   * makes the room visible in Live Discovery, and notifies followers in real time.
   */
  const confirmLiveSessionPublished = onCall({ region: REGION }, async (request) => {
    const uid = await requireActiveAccount(request);

    const data = request.data || {};
    const roomId = String(data.roomId || "").trim();
    const streamId = String(data.streamId || "").trim();
    if (!roomId) throw new HttpsError("invalid-argument", "roomId is required.");

    const nowMs = Date.now();
    const roomRef = db.collection("liveRooms").doc(roomId);
    let confirmedRoom = null;
    let firstPublishTransition = false;

    await db.runTransaction(async (tx) => {
      const roomSnap = await tx.get(roomRef);
      const roomData = roomSnap.exists ? { id: roomSnap.id, ...roomSnap.data() } : null;
      const check = validatePublishConfirmation({
        callerUid: uid,
        roomDoc: roomData,
        streamId,
      });
      if (!check.ok) {
        throw new HttpsError("failed-precondition", `${check.code}: ${check.reason}`);
      }

      firstPublishTransition = String(roomData.status || "").toLowerCase() !== "live";
      confirmedRoom = {
        ...roomData,
        status: "live",
        streamPublished: true,
        streamId: check.streamId,
        liveType: check.liveType,
      };

      tx.update(roomRef, {
        status: "live",
        streamPublished: true,
        streamId: check.streamId,
        liveType: check.liveType,
        startedAt: roomData.startedAt || Timestamp.fromMillis(nowMs),
        startedAtMillis: Number(roomData.startedAtMillis || 0) > 0 ? roomData.startedAtMillis : nowMs,
        lastHeartbeat: Timestamp.fromMillis(nowMs),
        lastHeartbeatMillis: nowMs,
        updatedAt: FieldValue.serverTimestamp(),
      });

      tx.set(
        db.collection("users").doc(uid),
        {
          online: true,
          isLive: true,
          liveOnline: true,
          liveType: check.liveType,
          currentLiveRoomId: roomId,
          lastSeenMillis: nowMs,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    });

    // Dispatch real-time follower notifications ONLY on the first verified transition to LIVE
    if (firstPublishTransition && confirmedRoom && confirmedRoom.privateRoom !== true) {
      const followersSnap = await db
        .collection("follows")
        .where("targetUid", "==", uid)
        .limit(500)
        .get()
        .catch(() => null);

      if (followersSnap && !followersSnap.empty) {
        const followerUids = [];
        followersSnap.forEach((doc) => {
          const fUid = String(doc.get("followerUid") || "").trim();
          if (fUid && fUid !== uid) followerUids.push(fUid);
        });

        if (followerUids.length > 0 && typeof dispatchFcmToUsers === "function" && typeof buildHostLivePushPayload === "function") {
          const payload = buildHostLivePushPayload({ roomId, room: confirmedRoom });
          await dispatchFcmToUsers(followerUids, payload).catch(() => {});
        }
      }
    }

    return {
      ok: true,
      roomId,
      streamId: confirmedRoom.streamId,
      liveType: confirmedRoom.liveType,
      status: "live",
      streamPublished: true,
      lastHeartbeatMillis: nowMs,
    };
  });

  /**
   * 4. liveSessionHeartbeat
   * Keeps an active, published live session fresh in Live Discovery.
   */
  const liveSessionHeartbeat = onCall({ region: REGION }, async (request) => {
    const uid = request.auth && request.auth.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in required.");

    const data = request.data || {};
    const roomId = String(data.roomId || "").trim();
    if (!roomId) throw new HttpsError("invalid-argument", "roomId is required.");

    const durationSeconds = Math.max(0, Math.floor(Number(data.durationSeconds || 0)));
    const streamPublished = data.streamPublished !== false;
    const nowMs = Date.now();
    const roomRef = db.collection("liveRooms").doc(roomId);

    const result = await db.runTransaction(async (tx) => {
      const snap = await tx.get(roomRef);
      if (!snap.exists) {
        throw new HttpsError("not-found", "Live room not found.");
      }
      const room = snap.data() || {};
      if (String(room.hostUid || room.hostId || "").trim() !== uid) {
        throw new HttpsError("permission-denied", "Only the room host may send live heartbeats.");
      }
      const status = String(room.status || "").toLowerCase();
      if (status === "ended" || status === "suspended" || Number(room.endedAtMillis || 0) > 0) {
        throw new HttpsError("failed-precondition", "ROOM_ENDED: Live session has already ended.");
      }

      tx.update(roomRef, {
        lastHeartbeat: Timestamp.fromMillis(nowMs),
        lastHeartbeatMillis: nowMs,
        durationSeconds: Math.max(Number(room.durationSeconds || 0), durationSeconds),
        streamPublished,
        updatedAt: FieldValue.serverTimestamp(),
      });

      tx.set(
        db.collection("users").doc(uid),
        {
          online: true,
          isLive: status === "live",
          liveOnline: status === "live",
          currentLiveRoomId: roomId,
          lastSeenMillis: nowMs,
        },
        { merge: true }
      );

      return {
        ok: true,
        roomId,
        status,
        viewerCount: Math.max(0, Math.floor(Number(room.viewerCount || 0))),
        lastHeartbeatMillis: nowMs,
      };
    });

    return result;
  });

  /**
   * 5. joinLiveSession
   * Registers viewer presence in liveRooms/{roomId}/viewers/{uid}, updates viewerCount accurately,
   * and returns an audience Token04 (canPublish = false) + authoritative streamId & liveType.
   */
  const joinLiveSession = onCall({ region: REGION }, async (request) => {
    const uid = await requireActiveAccount(request);

    const data = request.data || {};
    const roomId = String(data.roomId || "").trim();
    if (!roomId) throw new HttpsError("invalid-argument", "roomId is required.");

    const nowMs = Date.now();
    const roomRef = db.collection("liveRooms").doc(roomId);
    const viewerRef = roomRef.collection("viewers").doc(uid);

    const joinState = await db.runTransaction(async (tx) => {
      const [roomSnap, viewerSnap, userSnap] = await Promise.all([
        tx.get(roomRef),
        tx.get(viewerRef),
        tx.get(db.collection("users").doc(uid)),
      ]);
      if (!roomSnap.exists) {
        throw new HttpsError("not-found", "Live room not found.");
      }
      const room = roomSnap.data() || {};
      const status = String(room.status || "").toLowerCase();
      if (status !== "live" || Number(room.endedAtMillis || 0) > 0) {
        throw new HttpsError("failed-precondition", "ROOM_NOT_LIVE: This live broadcast is no longer active.");
      }

      const user = userSnap.exists ? userSnap.data() || {} : {};
      const isHost = String(room.hostUid || room.hostId || "").trim() === uid;
      const alreadyPresent = viewerSnap.exists;

      if (!isHost) {
        tx.set(
          viewerRef,
          {
            uid,
            name: String(user.name || "Viewer").slice(0, 60),
            avatarUri: String(user.avatarUri || "").slice(0, 248000),
            wealthLevel: Math.max(1, Math.floor(Number(user.wealthLevel || 1))),
            vipLevel: Math.max(0, Math.floor(Number(user.vipLevel || 0))),
            joinedAtMillis: alreadyPresent ? Number(viewerSnap.get("joinedAtMillis") || nowMs) : nowMs,
            lastActiveMillis: nowMs,
          },
          { merge: true }
        );
        if (!alreadyPresent) {
          tx.update(roomRef, {
            viewerCount: Math.max(1, Math.floor(Number(room.viewerCount || 0)) + 1),
            updatedAt: FieldValue.serverTimestamp(),
          });
        }
      }

      const liveType = normalizeLiveType({
        liveType: room.liveType,
        roomType: room.roomType,
        videoParty: room.videoParty === true,
      });
      const hostUid = String(room.hostUid || room.hostId || "").trim();
      const streamId = String(room.streamId || "").trim() || buildHostZegoStreamId(roomId, hostUid);

      return {
        roomId,
        hostUid,
        streamId,
        liveType,
        roomType: String(room.roomType || toLegacyRoomType(liveType)),
        viewerCount: isHost
          ? Math.max(0, Math.floor(Number(room.viewerCount || 0)))
          : Math.max(1, Math.floor(Number(room.viewerCount || 0)) + (alreadyPresent ? 0 : 1)),
        isHost,
      };
    });

    const issuedToken = issueServerToken04({
      uid,
      roomId,
      role: joinState.isHost ? "host" : "audience",
      canPublish: joinState.isHost,
      allowedStreamIds: joinState.isHost ? [joinState.streamId] : null,
      ttlSeconds: DEFAULT_TOKEN_TTL_SECONDS,
    });

    return {
      ok: true,
      ...joinState,
      zegoToken: issuedToken.configured ? issuedToken.token : "",
      zegoAppId: issuedToken.appId,
      zegoExpiresAtMillis: issuedToken.expiresAtMillis,
      zegoTokenConfigured: issuedToken.configured,
    };
  });

  /**
   * 6. leaveLiveSession
   * Removes viewer presence and decrements viewerCount accurately without dropping below 0.
   */
  const leaveLiveSession = onCall({ region: REGION }, async (request) => {
    const uid = request.auth && request.auth.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in required.");

    const data = request.data || {};
    const roomId = String(data.roomId || "").trim();
    if (!roomId) throw new HttpsError("invalid-argument", "roomId is required.");

    const roomRef = db.collection("liveRooms").doc(roomId);
    const viewerRef = roomRef.collection("viewers").doc(uid);

    await db.runTransaction(async (tx) => {
      const [roomSnap, viewerSnap] = await Promise.all([tx.get(roomRef), tx.get(viewerRef)]);
      if (viewerSnap.exists) {
        tx.delete(viewerRef);
      }
      if (roomSnap.exists && viewerSnap.exists) {
        const current = Math.floor(Number(roomSnap.get("viewerCount") || 0));
        tx.update(roomRef, {
          viewerCount: Math.max(0, current - 1),
          updatedAt: FieldValue.serverTimestamp(),
        });
      }
    });

    return { ok: true, roomId };
  });

  /**
   * 7. endLiveSession
   * Host-only (or verified admin) clean Live Off: stops broadcast in Firestore,
   * removes from Discovery, notifies viewers, clears seats, ends active PK, marks host offline.
   */
  const endLiveSession = onCall({ region: REGION }, async (request) => {
    const uid = request.auth && request.auth.uid;
    if (!uid) throw new HttpsError("unauthenticated", "Sign in required.");

    const data = request.data || {};
    const roomId = String(data.roomId || "").trim();
    if (!roomId) throw new HttpsError("invalid-argument", "roomId is required.");

    const roomSnap = await db.collection("liveRooms").doc(roomId).get();
    if (!roomSnap.exists) {
      return { ok: true, roomId, alreadyEnded: true };
    }
    const room = roomSnap.data() || {};
    const hostUid = String(room.hostUid || room.hostId || "").trim();
    if (hostUid && hostUid !== uid) {
      throw new HttpsError("permission-denied", "Only the room host may end this live session.");
    }

    const durationSeconds = Math.max(0, Math.floor(Number(data.durationSeconds || 0)));
    const reason = String(data.reason || "host_ended").trim().slice(0, 64);

    const res = await terminateLiveRoomInternal({
      roomId,
      reason,
      durationSeconds,
      nowMs: Date.now(),
    });

    return { ok: true, ...res };
  });

  /**
   * 8. cleanupStaleLiveSessions
   * Scheduled every 1 minute to automatically end crashed/disconnected live sessions
   * and abandoned "initializing" sessions so Discovery never shows dead streams.
   */
  const cleanupStaleLiveSessions = onSchedule(
    { schedule: "every 1 minutes", region: REGION },
    async () => {
      const nowMs = Date.now();
      const activeSnap = await db
        .collection("liveRooms")
        .where("status", "in", ["initializing", "live"])
        .limit(100)
        .get()
        .catch(() => null);

      if (!activeSnap || activeSnap.empty) return;

      for (const doc of activeSnap.docs) {
        const room = { id: doc.id, ...doc.data() };
        if (isLiveSessionStale(room, nowMs)) {
          await terminateLiveRoomInternal({
            roomId: doc.id,
            reason: "stale_timeout",
            durationSeconds: Number(room.durationSeconds || 0),
            nowMs,
          }).catch(() => {});
        }
      }
    }
  );

  return {
    generateZegoToken,
    startLiveSession,
    confirmLiveSessionPublished,
    liveSessionHeartbeat,
    joinLiveSession,
    leaveLiveSession,
    endLiveSession,
    cleanupStaleLiveSessions,
  };
}

module.exports = {
  createLiveStreamingFunctions,
};

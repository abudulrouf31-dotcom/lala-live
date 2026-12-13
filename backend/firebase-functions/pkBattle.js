"use strict";

/**
 * LALA LIVE — Production-Ready Server-Authoritative PK Battle Cloud Functions v2.
 *
 * Exports:
 *  - joinPkQueue
 *  - findRandomOpponent
 *  - cancelPkQueue
 *  - sendPkInvitation
 *  - acceptPkInvitation
 *  - rejectPkInvitation
 *  - cancelPkInvitation
 *  - startPkBattle
 *  - updatePkGiftScore
 *  - syncPkScoreOnGiftCreated (automatic Firestore trigger on verified giftTransactions/{txId})
 *  - endPkBattle
 *  - cleanupExpiredInvitations (scheduled)
 *  - cleanupStaleMatchmaking (scheduled)
 *  - recoverAbandonedBattles (scheduled)
 */

const crypto = require("crypto");
const { onCall, HttpsError } = require("firebase-functions/v2/https");
const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { onSchedule } = require("firebase-functions/v2/scheduler");
const { FieldValue, Timestamp } = require("firebase-admin/firestore");
const {
  DEFAULT_PK_DURATION_SECONDS,
  PK_INVITE_TIMEOUT_MS,
  PK_QUEUE_STALE_MS,
  buildHostZegoStreamId,
  clampPkDuration,
  normalizePkLiveType,
  checkLiveRoomPkEligibility,
  isHostBusyInPk,
  selectBestRandomOpponent,
  validateDirectPkInvitation,
  validateAcceptPkInvitation,
  computePkBattleWindow,
  computePkGiftScoreDelta,
  computePkBattleOutcome,
  evaluateBattleRecovery,
} = require("./pkBattle.logic");

const REGION = "asia-southeast1";

function createPkBattleFunctions({ db, databaseId, requireActiveAccount, isVerifiedCeoToken }) {
  async function loadPkSettings() {
    const snap = await db.collection("appSettings").doc("global").get();
    return snap.exists ? snap.data() || {} : {};
  }

  function newId(prefix) {
    return `${prefix}_${crypto.randomBytes(8).toString("hex")}`;
  }

  /**
   * Atomically initializes a PK battle across `pk_battles/{battleId}`, BOTH `liveRooms`,
   * BOTH `users` (setting `activePkId` & `isInPk: true` without overwriting existing profile fields),
   * cleans up queue entries, and posts synchronized system announcements into BOTH rooms.
   */
  function writeBattleStartInTransaction(tx, {
    battleId,
    hostA,
    hostB,
    mode,
    liveType = "VIDEO",
    durationSeconds,
    startedAtMillis,
    endsAtMillis,
    invitationId = null,
  }) {
    const battleRef = db.collection("pk_battles").doc(battleId);
    const roomARef = db.collection("liveRooms").doc(hostA.roomId);
    const roomBRef = db.collection("liveRooms").doc(hostB.roomId);
    const userARef = db.collection("users").doc(hostA.uid);
    const userBRef = db.collection("users").doc(hostB.uid);
    const queueARef = db.collection("pk_match_queue").doc(hostA.uid);
    const queueBRef = db.collection("pk_match_queue").doc(hostB.uid);

    const streamAId = hostA.streamId || buildHostZegoStreamId(hostA.roomId, hostA.uid);
    const streamBId = hostB.streamId || buildHostZegoStreamId(hostB.roomId, hostB.uid);
    const startedTs = Timestamp.fromMillis(startedAtMillis);
    const endsTs = Timestamp.fromMillis(endsAtMillis);
    const normalizedLiveType = String(liveType || "VIDEO").toUpperCase() === "AUDIO" ? "AUDIO" : "VIDEO";

    const battleDoc = {
      battleId,
      hostAId: hostA.uid,
      hostBId: hostB.uid,
      hostAName: hostA.name.slice(0, 60),
      hostBName: hostB.name.slice(0, 60),
      hostAAvatar: String(hostA.avatar || "").slice(0, 248000),
      hostBAvatar: String(hostB.avatar || "").slice(0, 248000),
      hostALalaId: String(hostA.lalaId || "").slice(0, 24),
      hostBLalaId: String(hostB.lalaId || "").slice(0, 24),
      roomAId: hostA.roomId,
      roomBId: hostB.roomId,
      streamAId,
      streamBId,
      liveType: normalizedLiveType,
      mode: mode || "random",
      invitationId: invitationId || null,
      status: "active",
      startedAt: startedTs,
      startedAtMillis,
      endsAt: endsTs,
      endsAtMillis,
      durationSeconds,
      scoreA: 0,
      scoreB: 0,
      winnerId: null,
      endReason: null,
      createdAt: FieldValue.serverTimestamp(),
      endedAt: null,
      updatedAt: FieldValue.serverTimestamp(),
    };

    tx.set(battleRef, battleDoc);

    // Sync BOTH live rooms atomically so both hosts AND both audiences receive identical PK state
    tx.update(roomARef, {
      pkActive: true,
      pkBattleId: battleId,
      pkOpponentUid: hostB.uid,
      pkOpponentName: hostB.name.slice(0, 60),
      pkOpponentAvatar: String(hostB.avatar || "").slice(0, 248000),
      pkOpponentRoomId: hostB.roomId,
      pkOpponentStreamId: streamBId,
      pkMode: mode || "random",
      pkStartedAtMillis: startedAtMillis,
      pkEndsAtMillis: endsAtMillis,
      pkDurationSeconds: durationSeconds,
      pkScoreHost: 0,
      pkScoreOpponent: 0,
      pkWinnerUid: "",
      pkEndedAtMillis: 0,
      updatedAt: FieldValue.serverTimestamp(),
    });

    tx.update(roomBRef, {
      pkActive: true,
      pkBattleId: battleId,
      pkOpponentUid: hostA.uid,
      pkOpponentName: hostA.name.slice(0, 60),
      pkOpponentAvatar: String(hostA.avatar || "").slice(0, 248000),
      pkOpponentRoomId: hostA.roomId,
      pkOpponentStreamId: streamAId,
      pkMode: mode || "random",
      pkStartedAtMillis: startedAtMillis,
      pkEndsAtMillis: endsAtMillis,
      pkDurationSeconds: durationSeconds,
      pkScoreHost: 0,
      pkScoreOpponent: 0,
      pkWinnerUid: "",
      pkEndedAtMillis: 0,
      updatedAt: FieldValue.serverTimestamp(),
    });

    // Update users/{uid} PK lock fields via merge (NEVER overwrites existing profile fields)
    tx.set(
      userARef,
      {
        activePkId: battleId,
        isInPk: true,
        currentLiveRoomId: hostA.roomId,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    tx.set(
      userBRef,
      {
        activePkId: battleId,
        isInPk: true,
        currentLiveRoomId: hostB.roomId,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    // Clear matchmaking queue entries for both hosts
    tx.delete(queueARef);
    tx.delete(queueBRef);

    // Synchronized start announcements in BOTH live rooms
    const msgId = `pkstart_${battleId}`;
    tx.set(roomARef.collection("messages").doc(msgId), {
      roomId: hostA.roomId,
      senderUid: hostA.uid,
      senderName: "LALA PK",
      senderLevel: 1,
      type: "system",
      text: `⚡ PK Battle started vs ${hostB.name}! Send gifts to help ${hostA.name} win!`,
      createdAt: FieldValue.serverTimestamp(),
    });
    tx.set(roomBRef.collection("messages").doc(msgId), {
      roomId: hostB.roomId,
      senderUid: hostB.uid,
      senderName: "LALA PK",
      senderLevel: 1,
      type: "system",
      text: `⚡ PK Battle started vs ${hostA.name}! Send gifts to help ${hostB.name} win!`,
      createdAt: FieldValue.serverTimestamp(),
    });

    return {
      battleId,
      hostAId: hostA.uid,
      hostBId: hostB.uid,
      roomAId: hostA.roomId,
      roomBId: hostB.roomId,
      streamAId,
      streamBId,
      liveType: normalizedLiveType,
      durationSeconds,
      startedAtMillis,
      endsAtMillis,
      status: "active",
    };
  }

  /**
   * Atomically ends an active PK battle, computes verified winner/draw, restores BOTH live rooms,
   * releases BOTH users' PK locks, and posts Winner/Draw announcements to BOTH rooms.
   */
  async function finalizePkBattleAtomic(battleId, { actorUid = null, isCeo = false, reason = "ended" } = {}) {
    const battleRef = db.collection("pk_battles").doc(battleId);
    const nowMs = Date.now();

    return db.runTransaction(async (tx) => {
      const battleSnap = await tx.get(battleRef);
      if (!battleSnap.exists) {
        throw new HttpsError("not-found", "PK battle not found.");
      }
      const battle = battleSnap.data() || {};
      if (String(battle.status || "").toLowerCase() === "ended") {
        // Idempotent: already ended
        return {
          ok: true,
          alreadyEnded: true,
          battleId,
          winnerId: battle.winnerId || "draw",
          scoreA: Number(battle.scoreA || 0),
          scoreB: Number(battle.scoreB || 0),
        };
      }

      const isParticipant = actorUid && (actorUid === battle.hostAId || actorUid === battle.hostBId);
      const isTimerExpired = Number(battle.endsAtMillis || 0) > 0 && nowMs >= Number(battle.endsAtMillis);
      if (actorUid && !isParticipant && !isCeo && !isTimerExpired) {
        throw new HttpsError("permission-denied", "Only a participating host or admin can end an active PK battle.");
      }

      const roomARef = db.collection("liveRooms").doc(battle.roomAId);
      const roomBRef = db.collection("liveRooms").doc(battle.roomBId);
      const [roomASnap, roomBSnap] = await Promise.all([tx.get(roomARef), tx.get(roomBRef)]);

      const outcome = computePkBattleOutcome(battle);

      tx.update(battleRef, {
        status: "ended",
        winnerId: outcome.winnerId,
        endReason: String(reason || "ended").slice(0, 64),
        endedAt: FieldValue.serverTimestamp(),
        endedAtMillis: nowMs,
        updatedAt: FieldValue.serverTimestamp(),
      });

      const roomEndPatchA = {
        pkActive: false,
        pkWinnerUid: outcome.winnerId,
        pkScoreHost: outcome.scoreA,
        pkScoreOpponent: outcome.scoreB,
        pkEndedAtMillis: nowMs,
        pkOpponentStreamId: "",
        updatedAt: FieldValue.serverTimestamp(),
      };
      const roomEndPatchB = {
        pkActive: false,
        pkWinnerUid: outcome.winnerId,
        pkScoreHost: outcome.scoreB,
        pkScoreOpponent: outcome.scoreA,
        pkEndedAtMillis: nowMs,
        pkOpponentStreamId: "",
        updatedAt: FieldValue.serverTimestamp(),
      };

      if (roomASnap.exists) tx.update(roomARef, roomEndPatchA);
      if (roomBSnap.exists) tx.update(roomBRef, roomEndPatchB);

      // Release PK locks on BOTH hosts
      tx.set(
        db.collection("users").doc(battle.hostAId),
        { activePkId: null, isInPk: false, updatedAt: FieldValue.serverTimestamp() },
        { merge: true }
      );
      tx.set(
        db.collection("users").doc(battle.hostBId),
        { activePkId: null, isInPk: false, updatedAt: FieldValue.serverTimestamp() },
        { merge: true }
      );

      // Remove any stale queue entries
      tx.delete(db.collection("pk_match_queue").doc(battle.hostAId));
      tx.delete(db.collection("pk_match_queue").doc(battle.hostBId));

      const resultText = outcome.isDraw
        ? `🤝 PK Battle ended in a DRAW! (${outcome.scoreA} - ${outcome.scoreB})`
        : `🏆 PK Battle Winner: ${outcome.winnerName}! (${outcome.scoreA} - ${outcome.scoreB})`;
      const endMsgId = `pkend_${battleId}`;
      if (roomASnap.exists) {
        tx.set(roomARef.collection("messages").doc(endMsgId), {
          roomId: battle.roomAId,
          senderUid: battle.hostAId,
          senderName: "LALA PK",
          senderLevel: 1,
          type: "system",
          text: resultText,
          createdAt: FieldValue.serverTimestamp(),
        });
      }
      if (roomBSnap.exists) {
        tx.set(roomBRef.collection("messages").doc(endMsgId), {
          roomId: battle.roomBId,
          senderUid: battle.hostBId,
          senderName: "LALA PK",
          senderLevel: 1,
          type: "system",
          text: resultText,
          createdAt: FieldValue.serverTimestamp(),
        });
      }

      return {
        ok: true,
        alreadyEnded: false,
        battleId,
        winnerId: outcome.winnerId,
        winnerName: outcome.winnerName,
        isDraw: outcome.isDraw,
        scoreA: outcome.scoreA,
        scoreB: outcome.scoreB,
        endReason: reason,
      };
    });
  }

  /**
   * Core atomic Random PK Matchmaker shared by `joinPkQueue` and `findRandomOpponent`.
   */
  async function executeAtomicRandomMatch(uid, roomId, requestedDurationSeconds) {
    const settings = await loadPkSettings();
    const durationSeconds = clampPkDuration(requestedDurationSeconds, settings.pkDefaultDurationSeconds);
    const nowMs = Date.now();

    // Pre-fetch searching queue candidates (bounded for scalability)
    const queueSnap = await db
      .collection("pk_match_queue")
      .where("status", "==", "searching")
      .limit(25)
      .get();
    const candidateIds = queueSnap.docs
      .map((d) => d.id)
      .filter((id) => id && id !== uid)
      .slice(0, 12);

    return db.runTransaction(async (tx) => {
      const myUserRef = db.collection("users").doc(uid);
      const myRoomRef = db.collection("liveRooms").doc(roomId);
      const myQueueRef = db.collection("pk_match_queue").doc(uid);

      const [myUserSnap, myRoomSnap] = await Promise.all([tx.get(myUserRef), tx.get(myRoomRef)]);
      const myUser = myUserSnap.exists ? myUserSnap.data() || {} : {};
      const myRoom = myRoomSnap.exists ? myRoomSnap.data() || {} : null;

      const roomCheck = checkLiveRoomPkEligibility(myRoom, uid, nowMs);
      if (!roomCheck.eligible) {
        throw new HttpsError("failed-precondition", roomCheck.reason, { code: roomCheck.code });
      }
      const callerLiveType = roomCheck.liveType;
      if (isHostBusyInPk(myUser, myRoom)) {
        throw new HttpsError("failed-precondition", "You are already in an active PK battle.", {
          code: "ALREADY_IN_PK",
          activePkId: myUser.activePkId || myRoom.pkBattleId || null,
        });
      }

      // Re-read candidate queue docs, rooms, and users INSIDE the transaction for atomic locking
      const queueEntries = [];
      const roomsById = {};
      const usersById = {};

      for (const candUid of candidateIds) {
        const qSnap = await tx.get(db.collection("pk_match_queue").doc(candUid));
        if (!qSnap.exists) continue;
        const qData = qSnap.data() || {};
        if (String(qData.status || "").toLowerCase() !== "searching") continue;
        const candRoomId = String(qData.liveRoomId || "").trim();
        if (!candRoomId || candRoomId === roomId) continue;

        const [candUserSnap, candRoomSnap] = await Promise.all([
          tx.get(db.collection("users").doc(candUid)),
          tx.get(db.collection("liveRooms").doc(candRoomId)),
        ]);
        queueEntries.push(qData);
        if (candUserSnap.exists) usersById[candUid] = candUserSnap.data() || {};
        if (candRoomSnap.exists) roomsById[candRoomId] = candRoomSnap.data() || {};
      }

      const matchResult = selectBestRandomOpponent({
        callerUid: uid,
        callerRoomId: roomId,
        callerLiveType,
        queueEntries,
        roomsById,
        usersById,
        nowMs,
      });

      if (matchResult.matched && matchResult.opponent) {
        const opp = matchResult.opponent;
        const battleId = newId("pkb");
        const finalDuration = clampPkDuration(
          requestedDurationSeconds || opp.durationSeconds,
          settings.pkDefaultDurationSeconds
        );
        const window = computePkBattleWindow(nowMs, finalDuration, settings.pkDefaultDurationSeconds);

        const started = writeBattleStartInTransaction(tx, {
          battleId,
          hostA: {
            uid: opp.userId,
            roomId: opp.liveRoomId,
            name: opp.hostName,
            lalaId: opp.hostLalaId,
            avatar: opp.hostAvatar,
            streamId: opp.streamId,
          },
          hostB: {
            uid,
            roomId,
            name: String(myRoom.hostName || myUser.displayName || "Live Host"),
            lalaId: String(myRoom.hostLalaId || myUser.lalaId || ""),
            avatar: String(myRoom.coverUri || myUser.avatarUri || ""),
            streamId: String(myRoom.streamId || "").trim() || buildHostZegoStreamId(roomId, uid),
          },
          mode: "random",
          liveType: callerLiveType,
          durationSeconds: window.durationSeconds,
          startedAtMillis: window.startedAtMillis,
          endsAtMillis: window.endsAtMillis,
        });

        return {
          ok: true,
          status: "matched",
          battleId: started.battleId,
          liveType: callerLiveType,
          opponentUid: opp.userId,
          opponentName: opp.hostName,
          opponentRoomId: opp.liveRoomId,
          opponentStreamId: opp.streamId,
          durationSeconds: started.durationSeconds,
          startedAtMillis: started.startedAtMillis,
          endsAtMillis: started.endsAtMillis,
        };
      }

      // No same-mode opponent available right now -> register/refresh caller in atomic matchmaking queue
      tx.set(myQueueRef, {
        userId: uid,
        liveRoomId: roomId,
        liveType: callerLiveType,
        hostName: String(myRoom.hostName || myUser.displayName || "Live Host").slice(0, 60),
        hostLalaId: String(myRoom.hostLalaId || myUser.lalaId || "").slice(0, 24),
        hostAvatar: String(myRoom.coverUri || myUser.avatarUri || "").slice(0, 248000),
        streamId: String(myRoom.streamId || "").trim() || buildHostZegoStreamId(roomId, uid),
        durationSeconds,
        status: "searching",
        joinedAt: FieldValue.serverTimestamp(),
        joinedAtMillis: nowMs,
        lastHeartbeat: FieldValue.serverTimestamp(),
        lastHeartbeatMillis: nowMs,
        updatedAt: FieldValue.serverTimestamp(),
      });

      return {
        ok: true,
        status: "searching",
        liveType: callerLiveType,
        queueId: uid,
        durationSeconds,
        message: callerLiveType === "AUDIO" ? "Searching for Audio PK Opponent..." : "Searching for Opponent...",
      };
    });
  }

  /**
   * Authoritatively applies a verified gift transaction's score delta to an active PK battle
   * with strict idempotency (`pk_battles/{battleId}/processedGifts/{txId}`).
   */
  async function applyVerifiedGiftToPkBattle(giftTxId, explicitBattleId = null) {
    const cleanTxId = String(giftTxId || "").trim();
    if (!cleanTxId) {
      throw new HttpsError("invalid-argument", "Valid gift transaction ID required.");
    }

    const [giftSnap, settings] = await Promise.all([
      db.collection("giftTransactions").doc(cleanTxId).get(),
      loadPkSettings(),
    ]);
    if (!giftSnap.exists) {
      throw new HttpsError("not-found", "Verified gift transaction not found.");
    }
    const giftTx = giftSnap.data() || {};
    const txRoomId = String(giftTx.roomId || "").trim();
    if (!txRoomId) {
      return { ok: true, applied: false, reason: "Non-room gift ignored for PK." };
    }

    // Resolve battle ID from explicit param or participating liveRoom
    let battleId = String(explicitBattleId || "").trim();
    if (!battleId) {
      const roomSnap = await db.collection("liveRooms").doc(txRoomId).get();
      if (!roomSnap.exists) {
        return { ok: true, applied: false, reason: "Live room not found." };
      }
      const roomData = roomSnap.data() || {};
      if (!roomData.pkActive || !roomData.pkBattleId) {
        return { ok: true, applied: false, reason: "Live room is not in an active PK battle." };
      }
      battleId = String(roomData.pkBattleId).trim();
    }

    const battleRef = db.collection("pk_battles").doc(battleId);
    const processedRef = battleRef.collection("processedGifts").doc(cleanTxId);
    const nowMs = Date.now();

    return db.runTransaction(async (tx) => {
      const [battleSnap, processedSnap] = await Promise.all([tx.get(battleRef), tx.get(processedRef)]);
      if (processedSnap.exists) {
        return { ok: true, applied: false, duplicate: true, battleId };
      }
      if (!battleSnap.exists) {
        return { ok: true, applied: false, reason: "PK battle document not found." };
      }
      const battle = battleSnap.data() || {};
      const calc = computePkGiftScoreDelta({ giftTx, battle, appSettings: settings, nowMs });
      if (!calc.eligible) {
        return { ok: true, applied: false, reason: calc.reason, battleId };
      }

      const nextScoreA = Math.max(0, Number(battle.scoreA || 0)) + (calc.side === "A" ? calc.delta : 0);
      const nextScoreB = Math.max(0, Number(battle.scoreB || 0)) + (calc.side === "B" ? calc.delta : 0);

      tx.set(processedRef, {
        giftTxId: cleanTxId,
        battleId,
        senderUid: String(giftTx.senderUid || ""),
        receiverUid: String(giftTx.receiverUid || ""),
        side: calc.side,
        verifiedCoins: calc.verifiedCoins,
        multiplier: calc.multiplier,
        scoreDelta: calc.delta,
        processedAt: FieldValue.serverTimestamp(),
      });

      tx.update(battleRef, {
        scoreA: nextScoreA,
        scoreB: nextScoreB,
        updatedAt: FieldValue.serverTimestamp(),
      });

      const roomARef = db.collection("liveRooms").doc(battle.roomAId);
      const roomBRef = db.collection("liveRooms").doc(battle.roomBId);

      // Update BOTH rooms' mirrored PK scores atomically
      tx.update(roomARef, {
        pkScoreHost: nextScoreA,
        pkScoreOpponent: nextScoreB,
        updatedAt: FieldValue.serverTimestamp(),
      });
      tx.update(roomBRef, {
        pkScoreHost: nextScoreB,
        pkScoreOpponent: nextScoreA,
        updatedAt: FieldValue.serverTimestamp(),
      });

      // Mirror the gift animation message into the OPPONENT room so BOTH audiences see the gift animation!
      const opponentRoomId = txRoomId === battle.roomAId ? battle.roomBId : battle.roomAId;
      if (opponentRoomId && opponentRoomId !== txRoomId) {
        const oppMsgRef = db.collection("liveRooms").doc(opponentRoomId).collection("messages").doc(`gm_pk_${cleanTxId}`);
        tx.set(oppMsgRef, {
          roomId: opponentRoomId,
          senderUid: String(giftTx.senderUid || ""),
          senderName: String(giftTx.senderName || "Supporter").slice(0, 60),
          senderLevel: 1,
          type: "gift",
          text: `sent ${giftTx.giftEmoji || "🎁"} ${giftTx.giftName || "Gift"} x${giftTx.quantity || 1} (+${calc.delta} PK)`,
          giftName: String(giftTx.giftName || "Gift").slice(0, 60),
          giftValue: calc.verifiedCoins,
          giftEmoji: String(giftTx.giftEmoji || "🎁").slice(0, 16),
          giftQuantity: Number(giftTx.quantity || 1),
          giftCategory: String(giftTx.giftCategory || "PK").slice(0, 40),
          receiverName: String(giftTx.receiverName || (calc.side === "A" ? battle.hostAName : battle.hostBName)).slice(0, 60),
          createdAt: FieldValue.serverTimestamp(),
        });
      }

      return {
        ok: true,
        applied: true,
        duplicate: false,
        battleId,
        side: calc.side,
        delta: calc.delta,
        scoreA: nextScoreA,
        scoreB: nextScoreB,
      };
    });
  }

  // =========================================================================
  // 1. joinPkQueue — Joins Random PK queue & immediately attempts atomic match
  // =========================================================================
  const joinPkQueue = onCall({ region: REGION }, async (request) => {
    const uid = await requireActiveAccount(request);
    const { liveRoomId, durationSeconds } = request.data || {};
    const cleanRoomId = String(liveRoomId || "").trim();
    if (!cleanRoomId) {
      throw new HttpsError("invalid-argument", "Active liveRoomId is required.");
    }
    return executeAtomicRandomMatch(uid, cleanRoomId, durationSeconds);
  });

  // =========================================================================
  // 2. findRandomOpponent — Searches & atomically pairs waiting Random PK hosts
  // =========================================================================
  const findRandomOpponent = onCall({ region: REGION }, async (request) => {
    const uid = await requireActiveAccount(request);
    const { liveRoomId, durationSeconds } = request.data || {};
    const cleanRoomId = String(liveRoomId || "").trim();
    if (!cleanRoomId) {
      throw new HttpsError("invalid-argument", "Active liveRoomId is required.");
    }
    return executeAtomicRandomMatch(uid, cleanRoomId, durationSeconds);
  });

  // =========================================================================
  // 3. cancelPkQueue — Immediately removes host from Random PK queue
  // =========================================================================
  const cancelPkQueue = onCall({ region: REGION }, async (request) => {
    const uid = await requireActiveAccount(request);
    await db.collection("pk_match_queue").doc(uid).delete();
    return { ok: true, status: "cancelled" };
  });

  // =========================================================================
  // 4. sendPkInvitation — Direct invite (Friends / Random Live Host / exact User ID)
  // =========================================================================
  const sendPkInvitation = onCall({ region: REGION }, async (request) => {
    const uid = await requireActiveAccount(request);
    const {
      senderRoomId,
      targetUid = "",
      targetLalaId = "",
      mode = "friends",
      durationSeconds,
    } = request.data || {};
    const cleanSenderRoomId = String(senderRoomId || "").trim();
    if (!cleanSenderRoomId) {
      throw new HttpsError("invalid-argument", "Active senderRoomId is required.");
    }

    const settings = await loadPkSettings();
    const resolvedDuration = clampPkDuration(durationSeconds, settings.pkDefaultDurationSeconds);
    const cleanMode = ["friends", "random", "team"].includes(String(mode)) ? String(mode) : "friends";

    // Pre-read sender room to prefer same-mode target live room if multiple exist
    const preSenderSnap = await db.collection("liveRooms").doc(cleanSenderRoomId).get();
    const preferredLiveType = preSenderSnap.exists ? normalizePkLiveType(preSenderSnap.data()) : "";

    // Resolve target by exact UID OR exact Lala ID -> find their active live room
    let resolvedTargetUid = String(targetUid || "").trim();
    let targetRoomDoc = null;
    const cleanLalaId = String(targetLalaId || "").trim();

    if (!resolvedTargetUid && cleanLalaId) {
      const byLalaSnap = await db
        .collection("liveRooms")
        .where("hostLalaId", "==", cleanLalaId)
        .where("status", "==", "live")
        .limit(5)
        .get();
      targetRoomDoc =
        byLalaSnap.docs.find((d) => preferredLiveType && normalizePkLiveType(d.data()) === preferredLiveType) ||
        byLalaSnap.docs[0] ||
        null;
      if (targetRoomDoc) {
        resolvedTargetUid = String(targetRoomDoc.data().hostUid || "").trim();
      } else {
        // Fallback: check publicProfiles by lalaId so we return an accurate "Host is offline" message
        const profSnap = await db.collection("publicProfiles").where("lalaId", "==", cleanLalaId).limit(1).get();
        if (profSnap.empty) {
          throw new HttpsError("not-found", `No user found with Lala ID ${cleanLalaId}.`, { code: "USER_NOT_FOUND" });
        }
        throw new HttpsError("failed-precondition", "Target host is currently offline and not broadcasting live.", {
          code: "HOST_OFFLINE",
        });
      }
    }

    if (!resolvedTargetUid) {
      throw new HttpsError("invalid-argument", "Target host UID or exact Lala ID is required.");
    }
    if (resolvedTargetUid === uid) {
      throw new HttpsError("invalid-argument", "You cannot invite yourself to a PK battle.", { code: "SELF_INVITE" });
    }

    if (!targetRoomDoc) {
      const targetRoomsSnap = await db
        .collection("liveRooms")
        .where("hostUid", "==", resolvedTargetUid)
        .where("status", "==", "live")
        .limit(5)
        .get();
      targetRoomDoc =
        targetRoomsSnap.docs.find((d) => preferredLiveType && normalizePkLiveType(d.data()) === preferredLiveType) ||
        targetRoomsSnap.docs[0] ||
        null;
    }

    if (!targetRoomDoc) {
      throw new HttpsError("failed-precondition", "Target host is currently offline.", { code: "HOST_OFFLINE" });
    }

    const targetRoomId = targetRoomDoc.id;
    const nowMs = Date.now();
    const expiresAtMillis = nowMs + PK_INVITE_TIMEOUT_MS;
    const invitationId = newId("pki");

    // Pre-fetch pending invitations involving sender or target
    const [senderPendingSnap, targetPendingSnap] = await Promise.all([
      db.collection("pk_invitations").where("senderId", "==", uid).where("status", "==", "pending").limit(10).get(),
      db.collection("pk_invitations").where("receiverId", "==", resolvedTargetUid).where("status", "==", "pending").limit(10).get(),
    ]);
    const pendingInviteIds = Array.from(
      new Set([...senderPendingSnap.docs.map((d) => d.id), ...targetPendingSnap.docs.map((d) => d.id)])
    );

    const created = await db.runTransaction(async (tx) => {
      const [senderUserSnap, senderRoomSnap, targetUserSnap, targetRoomSnap] = await Promise.all([
        tx.get(db.collection("users").doc(uid)),
        tx.get(db.collection("liveRooms").doc(cleanSenderRoomId)),
        tx.get(db.collection("users").doc(resolvedTargetUid)),
        tx.get(db.collection("liveRooms").doc(targetRoomId)),
      ]);

      const senderUser = senderUserSnap.exists ? senderUserSnap.data() || {} : {};
      const senderRoom = senderRoomSnap.exists ? senderRoomSnap.data() || null : null;
      const targetUser = targetUserSnap.exists ? targetUserSnap.data() || {} : {};
      const targetRoom = targetRoomSnap.exists ? targetRoomSnap.data() || null : null;

      const existingPendingInvites = [];
      for (const pid of pendingInviteIds) {
        const pSnap = await tx.get(db.collection("pk_invitations").doc(pid));
        if (pSnap.exists) existingPendingInvites.push(pSnap.data());
      }

      const validation = validateDirectPkInvitation({
        senderUid: uid,
        senderUser,
        senderRoom,
        targetUid: resolvedTargetUid,
        targetUser,
        targetRoom,
        existingPendingInvites,
        nowMs,
      });
      if (!validation.ok) {
        throw new HttpsError("failed-precondition", validation.reason, { code: validation.code });
      }

      const liveType = normalizePkLiveType(senderRoom) || "VIDEO";
      const invPayload = {
        invitationId,
        senderId: uid,
        senderName: String(senderRoom.hostName || senderUser.displayName || "Live Host").slice(0, 60),
        senderLalaId: String(senderRoom.hostLalaId || senderUser.lalaId || "").slice(0, 24),
        senderAvatar: String(senderRoom.coverUri || senderUser.avatarUri || "").slice(0, 248000),
        senderRoomTitle: String(senderRoom.title || (liveType === "AUDIO" ? "Audio Live" : "Live Video")).slice(0, 100),
        receiverId: resolvedTargetUid,
        receiverName: String(targetRoom.hostName || targetUser.displayName || "Live Host").slice(0, 60),
        receiverLalaId: String(targetRoom.hostLalaId || targetUser.lalaId || "").slice(0, 24),
        receiverAvatar: String(targetRoom.coverUri || targetUser.avatarUri || "").slice(0, 248000),
        senderRoomId: cleanSenderRoomId,
        receiverRoomId: targetRoomId,
        senderStreamId: String(senderRoom.streamId || "").trim() || buildHostZegoStreamId(cleanSenderRoomId, uid),
        receiverStreamId: String(targetRoom.streamId || "").trim() || buildHostZegoStreamId(targetRoomId, resolvedTargetUid),
        liveType,
        mode: cleanMode,
        status: "pending",
        durationSeconds: resolvedDuration,
        battleId: null,
        createdAt: FieldValue.serverTimestamp(),
        createdAtMillis: nowMs,
        expiresAt: Timestamp.fromMillis(expiresAtMillis),
        expiresAtMillis,
        updatedAt: FieldValue.serverTimestamp(),
      };

      tx.set(db.collection("pk_invitations").doc(invitationId), invPayload);
      return invPayload;
    });

    return {
      ok: true,
      invitationId: created.invitationId,
      receiverId: created.receiverId,
      receiverName: created.receiverName,
      receiverRoomId: created.receiverRoomId,
      durationSeconds: created.durationSeconds,
      expiresAtMillis: created.expiresAtMillis,
    };
  });

  // =========================================================================
  // 5. acceptPkInvitation — Atomically accepts invite & connects both live rooms
  // =========================================================================
  const acceptPkInvitation = onCall({ region: REGION }, async (request) => {
    const uid = await requireActiveAccount(request);
    const { invitationId, receiverRoomId = "" } = request.data || {};
    const cleanInvId = String(invitationId || "").trim();
    if (!cleanInvId) {
      throw new HttpsError("invalid-argument", "invitationId is required.");
    }

    const settings = await loadPkSettings();
    const invRef = db.collection("pk_invitations").doc(cleanInvId);
    const nowMs = Date.now();

    return db.runTransaction(async (tx) => {
      const invSnap = await tx.get(invRef);
      if (!invSnap.exists) {
        throw new HttpsError("not-found", "PK invitation not found.", { code: "NOT_FOUND" });
      }
      const inv = invSnap.data() || {};
      const resolvedReceiverRoomId = String(receiverRoomId || inv.receiverRoomId || "").trim();
      const senderRoomId = String(inv.senderRoomId || "").trim();

      const [senderUserSnap, senderRoomSnap, receiverUserSnap, receiverRoomSnap] = await Promise.all([
        tx.get(db.collection("users").doc(inv.senderId)),
        tx.get(db.collection("liveRooms").doc(senderRoomId)),
        tx.get(db.collection("users").doc(uid)),
        tx.get(db.collection("liveRooms").doc(resolvedReceiverRoomId)),
      ]);

      const senderUser = senderUserSnap.exists ? senderUserSnap.data() || {} : {};
      const senderRoom = senderRoomSnap.exists ? senderRoomSnap.data() || null : null;
      const receiverUser = receiverUserSnap.exists ? receiverUserSnap.data() || {} : {};
      const receiverRoom = receiverRoomSnap.exists ? receiverRoomSnap.data() || null : null;

      const check = validateAcceptPkInvitation({
        callerUid: uid,
        invitation: inv,
        senderUser,
        senderRoom,
        receiverUser,
        receiverRoom,
        nowMs,
      });

      if (!check.ok) {
        if (check.code === "INVITATION_EXPIRED") {
          tx.update(invRef, { status: "expired", updatedAt: FieldValue.serverTimestamp() });
        }
        throw new HttpsError("failed-precondition", check.reason, { code: check.code });
      }

      if (check.idempotent && check.battleId) {
        return { ok: true, idempotent: true, battleId: check.battleId, status: "active" };
      }

      const battleId = newId("pkb");
      const window = computePkBattleWindow(nowMs, inv.durationSeconds, settings.pkDefaultDurationSeconds);

      tx.update(invRef, {
        status: "accepted",
        battleId,
        receiverRoomId: resolvedReceiverRoomId,
        acceptedAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });

      const started = writeBattleStartInTransaction(tx, {
        battleId,
        hostA: {
          uid: inv.senderId,
          roomId: senderRoomId,
          name: String(senderRoom.hostName || inv.senderName || "Host A"),
          lalaId: String(senderRoom.hostLalaId || inv.senderLalaId || ""),
          avatar: String(senderRoom.coverUri || inv.senderAvatar || ""),
          streamId: String(senderRoom.streamId || inv.senderStreamId || "").trim() || buildHostZegoStreamId(senderRoomId, inv.senderId),
        },
        hostB: {
          uid,
          roomId: resolvedReceiverRoomId,
          name: String(receiverRoom.hostName || inv.receiverName || "Host B"),
          lalaId: String(receiverRoom.hostLalaId || inv.receiverLalaId || ""),
          avatar: String(receiverRoom.coverUri || inv.receiverAvatar || ""),
          streamId: String(receiverRoom.streamId || inv.receiverStreamId || "").trim() || buildHostZegoStreamId(resolvedReceiverRoomId, uid),
        },
        mode: inv.mode || "friends",
        liveType: check.liveType || inv.liveType || normalizePkLiveType(senderRoom) || "VIDEO",
        durationSeconds: window.durationSeconds,
        startedAtMillis: window.startedAtMillis,
        endsAtMillis: window.endsAtMillis,
        invitationId: cleanInvId,
      });

      return { ok: true, idempotent: false, ...started };
    });
  });

  // =========================================================================
  // 6. rejectPkInvitation — Receiver declines a pending PK request
  // =========================================================================
  const rejectPkInvitation = onCall({ region: REGION }, async (request) => {
    const uid = await requireActiveAccount(request);
    const { invitationId } = request.data || {};
    const cleanInvId = String(invitationId || "").trim();
    if (!cleanInvId) {
      throw new HttpsError("invalid-argument", "invitationId is required.");
    }
    const invRef = db.collection("pk_invitations").doc(cleanInvId);
    return db.runTransaction(async (tx) => {
      const snap = await tx.get(invRef);
      if (!snap.exists) throw new HttpsError("not-found", "PK invitation not found.");
      const inv = snap.data() || {};
      if (inv.receiverId !== uid) {
        throw new HttpsError("permission-denied", "Only the invited host can reject this invitation.");
      }
      if (inv.status === "rejected") {
        return { ok: true, idempotent: true, status: "rejected" };
      }
      if (inv.status !== "pending") {
        throw new HttpsError("failed-precondition", `Cannot reject invitation in status ${inv.status}.`);
      }
      tx.update(invRef, {
        status: "rejected",
        updatedAt: FieldValue.serverTimestamp(),
      });
      return { ok: true, idempotent: false, invitationId: cleanInvId, status: "rejected" };
    });
  });

  // =========================================================================
  // 7. cancelPkInvitation — Sender cancels their pending PK invitation
  // =========================================================================
  const cancelPkInvitation = onCall({ region: REGION }, async (request) => {
    const uid = await requireActiveAccount(request);
    const { invitationId } = request.data || {};
    const cleanInvId = String(invitationId || "").trim();
    if (!cleanInvId) {
      throw new HttpsError("invalid-argument", "invitationId is required.");
    }
    const invRef = db.collection("pk_invitations").doc(cleanInvId);
    return db.runTransaction(async (tx) => {
      const snap = await tx.get(invRef);
      if (!snap.exists) throw new HttpsError("not-found", "PK invitation not found.");
      const inv = snap.data() || {};
      if (inv.senderId !== uid) {
        throw new HttpsError("permission-denied", "Only the invitation sender can cancel it.");
      }
      if (inv.status === "cancelled") {
        return { ok: true, idempotent: true, status: "cancelled" };
      }
      if (inv.status !== "pending") {
        throw new HttpsError("failed-precondition", `Invitation is already ${inv.status}.`);
      }
      tx.update(invRef, {
        status: "cancelled",
        updatedAt: FieldValue.serverTimestamp(),
      });
      return { ok: true, idempotent: false, invitationId: cleanInvId, status: "cancelled" };
    });
  });

  // =========================================================================
  // 8. startPkBattle — Idempotent server-authoritative battle starter for an accepted invite
  // =========================================================================
  const startPkBattle = onCall({ region: REGION }, async (request) => {
    const uid = await requireActiveAccount(request);
    const { invitationId, battleId = "" } = request.data || {};
    const cleanBattleId = String(battleId || "").trim();
    if (cleanBattleId) {
      const bSnap = await db.collection("pk_battles").doc(cleanBattleId).get();
      if (!bSnap.exists) throw new HttpsError("not-found", "PK battle not found.");
      const b = bSnap.data() || {};
      return { ok: true, idempotent: true, battleId: cleanBattleId, ...b };
    }
    const cleanInvId = String(invitationId || "").trim();
    if (!cleanInvId) {
      throw new HttpsError("invalid-argument", "invitationId or battleId is required.");
    }
    const invSnap = await db.collection("pk_invitations").doc(cleanInvId).get();
    if (!invSnap.exists) throw new HttpsError("not-found", "PK invitation not found.");
    const inv = invSnap.data() || {};
    if (inv.senderId !== uid && inv.receiverId !== uid) {
      throw new HttpsError("permission-denied", "Not a participant of this PK invitation.");
    }
    if (inv.battleId) {
      const bSnap = await db.collection("pk_battles").doc(inv.battleId).get();
      if (bSnap.exists) {
        return { ok: true, idempotent: true, battleId: inv.battleId, ...(bSnap.data() || {}) };
      }
    }
    throw new HttpsError("failed-precondition", "Invitation must be accepted by the target host before battle starts.");
  });

  // =========================================================================
  // 9. updatePkGiftScore — Callable + automatic Firestore trigger on verified giftTransactions
  // =========================================================================
  const updatePkGiftScore = onCall({ region: REGION }, async (request) => {
    await requireActiveAccount(request);
    const { giftTxId, battleId = null } = request.data || {};
    return applyVerifiedGiftToPkBattle(giftTxId, battleId);
  });

  const syncPkScoreOnGiftCreated = onDocumentCreated(
    {
      document: "giftTransactions/{txId}",
      database: databaseId,
      region: REGION,
    },
    async (event) => {
      const txId = event.params.txId;
      try {
        await applyVerifiedGiftToPkBattle(txId, null);
      } catch (err) {
        console.error("[syncPkScoreOnGiftCreated] failed for", txId, err);
      }
    }
  );

  // =========================================================================
  // 10. endPkBattle — Timer end, manual end, or host disconnect cleanup
  // =========================================================================
  const endPkBattle = onCall({ region: REGION }, async (request) => {
    const uid = await requireActiveAccount(request);
    const isCeo = Boolean(request.auth && isVerifiedCeoToken(request.auth.token));
    const { battleId = "", roomId = "", reason = "manual_end" } = request.data || {};

    let targetBattleId = String(battleId || "").trim();
    if (!targetBattleId && roomId) {
      const roomSnap = await db.collection("liveRooms").doc(String(roomId).trim()).get();
      if (roomSnap.exists) {
        targetBattleId = String(roomSnap.get("pkBattleId") || "").trim();
      }
    }
    if (!targetBattleId) {
      const userSnap = await db.collection("users").doc(uid).get();
      if (userSnap.exists) {
        targetBattleId = String(userSnap.get("activePkId") || "").trim();
      }
    }
    if (!targetBattleId) {
      // Nothing active to end — ensure caller lock is clean so user is never stuck
      await db.collection("users").doc(uid).set(
        { activePkId: null, isInPk: false, updatedAt: FieldValue.serverTimestamp() },
        { merge: true }
      );
      return { ok: true, alreadyEnded: true, message: "No active PK battle found; status cleared." };
    }

    return finalizePkBattleAtomic(targetBattleId, {
      actorUid: uid,
      isCeo,
      reason: String(reason || "manual_end").slice(0, 64),
    });
  });

  // =========================================================================
  // 11. cleanupExpiredInvitations — Scheduled every 1 minute
  // =========================================================================
  const cleanupExpiredInvitations = onSchedule(
    { schedule: "every 1 minutes", region: REGION },
    async () => {
      const nowMs = Date.now();
      const snap = await db
        .collection("pk_invitations")
        .where("status", "==", "pending")
        .limit(200)
        .get();
      const batch = db.batch();
      let count = 0;
      for (const doc of snap.docs) {
        const d = doc.data() || {};
        const exp = Number(d.expiresAtMillis || 0);
        if (exp > 0 && exp <= nowMs) {
          batch.update(doc.ref, { status: "expired", updatedAt: FieldValue.serverTimestamp() });
          count++;
        }
      }
      if (count > 0) await batch.commit();
    }
  );

  // =========================================================================
  // 12. cleanupStaleMatchmaking — Scheduled every 1 minute
  // =========================================================================
  const cleanupStaleMatchmaking = onSchedule(
    { schedule: "every 1 minutes", region: REGION },
    async () => {
      const nowMs = Date.now();
      const snap = await db.collection("pk_match_queue").limit(200).get();
      const batch = db.batch();
      let count = 0;
      for (const doc of snap.docs) {
        const d = doc.data() || {};
        const hb = Number(d.lastHeartbeatMillis || d.joinedAtMillis || 0);
        let stale = !hb || nowMs - hb > PK_QUEUE_STALE_MS || String(d.status || "") !== "searching";
        if (!stale && d.liveRoomId) {
          const roomSnap = await db.collection("liveRooms").doc(String(d.liveRoomId)).get();
          const roomCheck = checkLiveVideoRoomEligibility(roomSnap.exists ? roomSnap.data() : null, doc.id, nowMs);
          if (!roomCheck.eligible) stale = true;
        }
        if (stale) {
          batch.delete(doc.ref);
          count++;
        }
      }
      if (count > 0) await batch.commit();
    }
  );

  // =========================================================================
  // 13. recoverAbandonedBattles — Scheduled every 1 minute (expired or host crashed)
  // =========================================================================
  const recoverAbandonedBattles = onSchedule(
    { schedule: "every 1 minutes", region: REGION },
    async () => {
      const nowMs = Date.now();
      const activeSnap = await db
        .collection("pk_battles")
        .where("status", "==", "active")
        .limit(100)
        .get();

      for (const doc of activeSnap.docs) {
        const battle = doc.data() || {};
        const [roomASnap, roomBSnap] = await Promise.all([
          battle.roomAId ? db.collection("liveRooms").doc(battle.roomAId).get() : Promise.resolve(null),
          battle.roomBId ? db.collection("liveRooms").doc(battle.roomBId).get() : Promise.resolve(null),
        ]);
        const roomA = roomASnap && roomASnap.exists ? roomASnap.data() : null;
        const roomB = roomBSnap && roomBSnap.exists ? roomBSnap.data() : null;

        const verdict = evaluateBattleRecovery(battle, roomA, roomB, nowMs);
        if (verdict.shouldEnd) {
          try {
            await finalizePkBattleAtomic(doc.id, {
              actorUid: null,
              isCeo: true,
              reason: verdict.reason,
            });
          } catch (err) {
            console.error("[recoverAbandonedBattles] failed for", doc.id, err);
          }
        }
      }
    }
  );

  return {
    joinPkQueue,
    findRandomOpponent,
    cancelPkQueue,
    sendPkInvitation,
    acceptPkInvitation,
    rejectPkInvitation,
    cancelPkInvitation,
    startPkBattle,
    updatePkGiftScore,
    syncPkScoreOnGiftCreated,
    endPkBattle,
    cleanupExpiredInvitations,
    cleanupStaleMatchmaking,
    recoverAbandonedBattles,
  };
}

module.exports = { createPkBattleFunctions };

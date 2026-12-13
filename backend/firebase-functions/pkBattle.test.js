"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  DEFAULT_PK_DURATION_SECONDS,
  PK_INVITE_TIMEOUT_MS,
  PK_QUEUE_STALE_MS,
  buildHostZegoStreamId,
  clampPkDuration,
  resolveGiftScoreMultiplier,
  checkLiveVideoRoomEligibility,
  isHostBusyInPk,
  selectBestRandomOpponent,
  validateDirectPkInvitation,
  validateAcceptPkInvitation,
  computePkBattleWindow,
  computePkGiftScoreDelta,
  computePkBattleOutcome,
  evaluateBattleRecovery,
} = require("./pkBattle.logic");

function makeLiveRoom(overrides = {}) {
  return {
    id: "room_a",
    hostUid: "host_a",
    hostName: "Host A",
    hostLalaId: "100001",
    status: "live",
    roomType: "video",
    moderationLocked: false,
    endedAtMillis: 0,
    lastHeartbeatMillis: 1_700_000_000_000,
    pkActive: false,
    pkBattleId: null,
    ...overrides,
  };
}

function makeUser(overrides = {}) {
  return {
    uid: "host_a",
    accountStatus: "active",
    isInPk: false,
    activePkId: null,
    ...overrides,
  };
}

// ============================================================================
// ZEGOCLOUD STREAM NAMING PARITY (Android ZegoStreamNaming.streamIdFor)
// ============================================================================
test("ZegoCloud host stream ID matches Android ZegoStreamNaming exact format", () => {
  assert.equal(
    buildHostZegoStreamId("room_abc123", "uid_xyz789"),
    "lala_room_abc123_host_uid_xyz789"
  );
  // Sanitizes special characters and truncates roomId to 28, uid to 24
  assert.equal(
    buildHostZegoStreamId("room!@#$" + "a".repeat(40), "uid$%^" + "b".repeat(40)),
    `lala_${"room" + "a".repeat(24)}_host_${"uid" + "b".repeat(21)}`
  );
});

// ============================================================================
// TEST 1: RANDOM PK MATCHING & ELIGIBILITY GUARDS
// ============================================================================
test("TEST 1: Random PK matches two eligible live video hosts and skips self, audio-only, offline, busy, stale, banned", () => {
  const now = 1_700_000_010_000;
  const roomsById = {
    room_self: makeLiveRoom({ id: "room_self", hostUid: "host_a", lastHeartbeatMillis: now - 5_000 }),
    room_audio: makeLiveRoom({ id: "room_audio", hostUid: "host_audio", roomType: "voice_party", lastHeartbeatMillis: now - 5_000 }),
    room_ended: makeLiveRoom({ id: "room_ended", hostUid: "host_ended", status: "ended", endedAtMillis: now - 10_000 }),
    room_stale: makeLiveRoom({ id: "room_stale", hostUid: "host_stale", lastHeartbeatMillis: now - 120_000 }),
    room_busy: makeLiveRoom({ id: "room_busy", hostUid: "host_busy", pkActive: true, pkBattleId: "pk_other", lastHeartbeatMillis: now - 5_000 }),
    room_banned: makeLiveRoom({ id: "room_banned", hostUid: "host_banned", lastHeartbeatMillis: now - 5_000 }),
    room_b: makeLiveRoom({ id: "room_b", hostUid: "host_b", hostName: "Host B", hostLalaId: "100002", lastHeartbeatMillis: now - 3_000 }),
    room_c: makeLiveRoom({ id: "room_c", hostUid: "host_c", hostName: "Host C", hostLalaId: "100003", lastHeartbeatMillis: now - 2_000 }),
  };
  const usersById = {
    host_a: makeUser({ uid: "host_a" }),
    host_audio: makeUser({ uid: "host_audio" }),
    host_ended: makeUser({ uid: "host_ended" }),
    host_stale: makeUser({ uid: "host_stale" }),
    host_busy: makeUser({ uid: "host_busy", isInPk: true, activePkId: "pk_other" }),
    host_banned: makeUser({ uid: "host_banned", accountStatus: "banned" }),
    host_b: makeUser({ uid: "host_b" }),
    host_c: makeUser({ uid: "host_c" }),
  };

  const queueEntries = [
    { userId: "host_a", liveRoomId: "room_self", status: "searching", joinedAtMillis: now - 9_000, lastHeartbeatMillis: now - 2_000 },
    { userId: "host_audio", liveRoomId: "room_audio", status: "searching", joinedAtMillis: now - 8_000, lastHeartbeatMillis: now - 2_000 },
    { userId: "host_ended", liveRoomId: "room_ended", status: "searching", joinedAtMillis: now - 7_000, lastHeartbeatMillis: now - 2_000 },
    { userId: "host_stale", liveRoomId: "room_stale", status: "searching", joinedAtMillis: now - 6_000, lastHeartbeatMillis: now - 2_000 },
    { userId: "host_busy", liveRoomId: "room_busy", status: "searching", joinedAtMillis: now - 5_000, lastHeartbeatMillis: now - 2_000 },
    { userId: "host_banned", liveRoomId: "room_banned", status: "searching", joinedAtMillis: now - 4_500, lastHeartbeatMillis: now - 2_000 },
    // Stale queue heartbeat (> 60s)
    { userId: "host_c", liveRoomId: "room_c", status: "searching", joinedAtMillis: now - 70_000, lastHeartbeatMillis: now - PK_QUEUE_STALE_MS - 5_000 },
    // First valid FIFO opponent
    { userId: "host_b", liveRoomId: "room_b", status: "searching", joinedAtMillis: now - 4_000, lastHeartbeatMillis: now - 1_000, durationSeconds: 300 },
  ];

  const match = selectBestRandomOpponent({
    callerUid: "host_a",
    callerRoomId: "room_self",
    queueEntries,
    roomsById,
    usersById,
    nowMs: now,
  });

  assert.equal(match.matched, true);
  assert.equal(match.opponent.userId, "host_b");
  assert.equal(match.opponent.liveRoomId, "room_b");
  assert.equal(match.opponent.streamId, "lala_room_b_host_host_b");
});

test("TEST 1b: Random PK returns matched=false when no eligible opponent is available (never self-matches)", () => {
  const now = 1_700_000_010_000;
  const match = selectBestRandomOpponent({
    callerUid: "host_a",
    callerRoomId: "room_a",
    queueEntries: [
      { userId: "host_a", liveRoomId: "room_a", status: "searching", joinedAtMillis: now - 1_000, lastHeartbeatMillis: now - 500 },
    ],
    roomsById: { room_a: makeLiveRoom({ id: "room_a", hostUid: "host_a", lastHeartbeatMillis: now - 500 }) },
    usersById: { host_a: makeUser({ uid: "host_a" }) },
    nowMs: now,
  });
  assert.equal(match.matched, false);
  assert.equal(match.opponent, null);
});

// ============================================================================
// TEST 2 & 3 & 4 & 5 & 6: DIRECT PK INVITATION, EXPIRATION, DUPLICATE, ACCEPT
// ============================================================================
test("TEST 4 & 6: Direct PK invitation validates eligibility, prevents self-invite, audio-only, busy, duplicate & multi-pending", () => {
  const now = 1_700_000_020_000;
  const senderUser = makeUser({ uid: "host_a" });
  const targetUser = makeUser({ uid: "host_b" });
  const senderRoom = makeLiveRoom({ id: "room_a", hostUid: "host_a", lastHeartbeatMillis: now - 1_000 });
  const targetRoom = makeLiveRoom({ id: "room_b", hostUid: "host_b", lastHeartbeatMillis: now - 1_000 });

  // Valid invitation
  const ok = validateDirectPkInvitation({
    senderUid: "host_a",
    senderUser,
    senderRoom,
    targetUid: "host_b",
    targetUser,
    targetRoom,
    existingPendingInvites: [],
    nowMs: now,
  });
  assert.equal(ok.ok, true);

  // Self invite rejected
  const selfRes = validateDirectPkInvitation({
    senderUid: "host_a",
    senderUser,
    senderRoom,
    targetUid: "host_a",
    targetUser: senderUser,
    targetRoom: senderRoom,
    nowMs: now,
  });
  assert.equal(selfRes.ok, false);
  assert.equal(selfRes.code, "SELF_INVITE");

  // Mixed-mode (Video -> Audio-only) target rejected
  const audioRes = validateDirectPkInvitation({
    senderUid: "host_a",
    senderUser,
    senderRoom,
    targetUid: "host_b",
    targetUser,
    targetRoom: makeLiveRoom({ id: "room_b", hostUid: "host_b", roomType: "voice_party", lastHeartbeatMillis: now - 1_000 }),
    nowMs: now,
  });
  assert.equal(audioRes.ok, false);
  assert.equal(audioRes.code, "MIXED_MODE_PK_BLOCKED");

  // Busy target rejected
  const busyRes = validateDirectPkInvitation({
    senderUid: "host_a",
    senderUser,
    senderRoom,
    targetUid: "host_b",
    targetUser: makeUser({ uid: "host_b", isInPk: true, activePkId: "pk_active_1" }),
    targetRoom,
    nowMs: now,
  });
  assert.equal(busyRes.ok, false);
  assert.equal(busyRes.code, "TARGET_BUSY");

  // Duplicate invitation rejected
  const dupRes = validateDirectPkInvitation({
    senderUid: "host_a",
    senderUser,
    senderRoom,
    targetUid: "host_b",
    targetUser,
    targetRoom,
    existingPendingInvites: [
      { senderId: "host_a", receiverId: "host_b", status: "pending", expiresAtMillis: now + 20_000 },
    ],
    nowMs: now,
  });
  assert.equal(dupRes.ok, false);
  assert.equal(dupRes.code, "DUPLICATE_INVITE");

  // Only one active outgoing invitation per host
  const multiRes = validateDirectPkInvitation({
    senderUid: "host_a",
    senderUser,
    senderRoom,
    targetUid: "host_b",
    targetUser,
    targetRoom,
    existingPendingInvites: [
      { senderId: "host_a", receiverId: "host_c", status: "pending", expiresAtMillis: now + 20_000 },
    ],
    nowMs: now,
  });
  assert.equal(multiRes.ok, false);
  assert.equal(multiRes.code, "ACTIVE_INVITE_EXISTS");

  // Expired prior invitation does NOT block new invitation
  const afterExpireRes = validateDirectPkInvitation({
    senderUid: "host_a",
    senderUser,
    senderRoom,
    targetUid: "host_b",
    targetUser,
    targetRoom,
    existingPendingInvites: [
      { senderId: "host_a", receiverId: "host_b", status: "pending", expiresAtMillis: now - 1_000 },
    ],
    nowMs: now,
  });
  assert.equal(afterExpireRes.ok, true);
});

test("TEST 2, 3 & 5: Accept PK invitation validates receiver ownership, 30s expiration, idempotency, and live rooms", () => {
  const now = 1_700_000_050_000;
  const senderUser = makeUser({ uid: "host_a" });
  const receiverUser = makeUser({ uid: "host_b" });
  const senderRoom = makeLiveRoom({ id: "room_a", hostUid: "host_a", lastHeartbeatMillis: now - 2_000 });
  const receiverRoom = makeLiveRoom({ id: "room_b", hostUid: "host_b", lastHeartbeatMillis: now - 2_000 });

  const validInvite = {
    invitationId: "pinv_1",
    senderId: "host_a",
    receiverId: "host_b",
    status: "pending",
    expiresAtMillis: now + PK_INVITE_TIMEOUT_MS,
  };

  // Valid acceptance
  const acceptOk = validateAcceptPkInvitation({
    callerUid: "host_b",
    invitation: validInvite,
    senderUser,
    senderRoom,
    receiverUser,
    receiverRoom,
    nowMs: now,
  });
  assert.equal(acceptOk.ok, true);
  assert.equal(acceptOk.idempotent, false);

  // Wrong caller rejected
  const wrongCaller = validateAcceptPkInvitation({
    callerUid: "host_c",
    invitation: validInvite,
    senderUser,
    senderRoom,
    receiverUser,
    receiverRoom,
    nowMs: now,
  });
  assert.equal(wrongCaller.ok, false);
  assert.equal(wrongCaller.code, "UNAUTHORIZED");

  // Expired after 30s rejected
  const expired = validateAcceptPkInvitation({
    callerUid: "host_b",
    invitation: { ...validInvite, expiresAtMillis: now - 1 },
    senderUser,
    senderRoom,
    receiverUser,
    receiverRoom,
    nowMs: now,
  });
  assert.equal(expired.ok, false);
  assert.equal(expired.code, "INVITATION_EXPIRED");

  // Rejected invitation cannot be accepted
  const rejected = validateAcceptPkInvitation({
    callerUid: "host_b",
    invitation: { ...validInvite, status: "rejected" },
    senderUser,
    senderRoom,
    receiverUser,
    receiverRoom,
    nowMs: now,
  });
  assert.equal(rejected.ok, false);
  assert.equal(rejected.code, "INVALID_STATUS");

  // Idempotent retry on already accepted invitation returns existing battleId
  const alreadyAccepted = validateAcceptPkInvitation({
    callerUid: "host_b",
    invitation: { ...validInvite, status: "accepted", battleId: "pk_existing_1" },
    senderUser,
    senderRoom,
    receiverUser,
    receiverRoom,
    nowMs: now,
  });
  assert.equal(alreadyAccepted.ok, true);
  assert.equal(alreadyAccepted.idempotent, true);
  assert.equal(alreadyAccepted.battleId, "pk_existing_1");
});

// ============================================================================
// TEST 7: PK BATTLE TIMER AUTHORITY
// ============================================================================
test("TEST 7: PK Battle duration defaults to 300s (5 minutes), respects CEO default, and clamps bounds", () => {
  const now = 1_700_000_000_000;
  const defWin = computePkBattleWindow(now, undefined, undefined);
  assert.equal(defWin.durationSeconds, DEFAULT_PK_DURATION_SECONDS);
  assert.equal(defWin.endsAtMillis, now + 300_000);

  const ceoWin = computePkBattleWindow(now, null, 600);
  assert.equal(ceoWin.durationSeconds, 600);
  assert.equal(ceoWin.endsAtMillis, now + 600_000);

  assert.equal(clampPkDuration(10, 300), 60); // min 60s
  assert.equal(clampPkDuration(9999, 300), 1800); // max 1800s
});

// ============================================================================
// TEST 8: VERIFIED GIFT SCORING & NON-PK ISOLATION
// ============================================================================
test("TEST 8: Verified gift transactions increment correct host side, apply CEO multiplier, and reject non-PK/expired gifts", () => {
  const now = 1_700_000_100_000;
  const activeBattle = {
    battleId: "pk_1",
    status: "active",
    hostAId: "host_a",
    hostBId: "host_b",
    roomAId: "room_a",
    roomBId: "room_b",
    endsAtMillis: now + 120_000,
  };

  // Gift sent to Host A inside Room A
  const resA = computePkGiftScoreDelta({
    giftTx: { roomId: "room_a", receiverUid: "host_a", coinsSpent: 500 },
    battle: activeBattle,
    appSettings: { pkGiftScoreMultiplier: 1.0 },
    nowMs: now,
  });
  assert.equal(resA.eligible, true);
  assert.equal(resA.side, "A");
  assert.equal(resA.delta, 500);

  // Gift sent to Host B inside Room B with 2x CEO multiplier
  const resB = computePkGiftScoreDelta({
    giftTx: { roomId: "room_b", receiverUid: "host_b", coinsSpent: 250 },
    battle: activeBattle,
    appSettings: { pkGiftScoreMultiplier: 2.0 },
    nowMs: now,
  });
  assert.equal(resB.eligible, true);
  assert.equal(resB.side, "B");
  assert.equal(resB.delta, 500);

  // Normal gift sent in an unrelated room MUST NOT affect PK scores
  const otherRoom = computePkGiftScoreDelta({
    giftTx: { roomId: "room_unrelated", receiverUid: "host_a", coinsSpent: 1000 },
    battle: activeBattle,
    nowMs: now,
  });
  assert.equal(otherRoom.eligible, false);

  // Gift sent to a non-host co-host seat inside Room A does not affect PK host score
  const nonHost = computePkGiftScoreDelta({
    giftTx: { roomId: "room_a", receiverUid: "guest_seat_1", coinsSpent: 1000 },
    battle: activeBattle,
    nowMs: now,
  });
  assert.equal(nonHost.eligible, false);

  // Gift sent AFTER PK deadline is ignored
  const afterEnd = computePkGiftScoreDelta({
    giftTx: { roomId: "room_a", receiverUid: "host_a", coinsSpent: 500 },
    battle: activeBattle,
    nowMs: activeBattle.endsAtMillis + 1,
  });
  assert.equal(afterEnd.eligible, false);

  // Multiplier clamping safety
  assert.equal(resolveGiftScoreMultiplier({ pkGiftScoreMultiplier: 50 }), 10.0);
  assert.equal(resolveGiftScoreMultiplier({ pkGiftScoreMultiplier: 0 }), 1.0);
});

// ============================================================================
// TEST 9: PK END, WINNER & DRAW CALCULATION
// ============================================================================
test("TEST 9: Final PK outcome accurately determines Host A win, Host B win, and Draw", () => {
  const base = { hostAId: "host_a", hostAName: "Alpha", hostBId: "host_b", hostBName: "Beta" };

  const winA = computePkBattleOutcome({ ...base, scoreA: 1200, scoreB: 800 });
  assert.equal(winA.winnerId, "host_a");
  assert.equal(winA.isDraw, false);

  const winB = computePkBattleOutcome({ ...base, scoreA: 400, scoreB: 900 });
  assert.equal(winB.winnerId, "host_b");
  assert.equal(winB.isDraw, false);

  const draw = computePkBattleOutcome({ ...base, scoreA: 750, scoreB: 750 });
  assert.equal(draw.winnerId, "draw");
  assert.equal(draw.isDraw, true);
});

// ============================================================================
// TEST 10: ABNORMAL DISCONNECT / CRASH RECOVERY
// ============================================================================
test("TEST 10: Battle recovery detects expired timer, Host A disconnect, and Host B crash", () => {
  const now = 1_700_000_200_000;
  const battle = {
    battleId: "pk_rec_1",
    status: "active",
    hostAId: "host_a",
    hostBId: "host_b",
    endsAtMillis: now + 60_000,
  };
  const liveA = makeLiveRoom({ id: "room_a", hostUid: "host_a", lastHeartbeatMillis: now - 5_000 });
  const liveB = makeLiveRoom({ id: "room_b", hostUid: "host_b", lastHeartbeatMillis: now - 5_000 });

  // Healthy active battle -> stays live
  assert.equal(evaluateBattleRecovery(battle, liveA, liveB, now).shouldEnd, false);

  // Timer expired -> auto-end
  const expiredRec = evaluateBattleRecovery(battle, liveA, liveB, battle.endsAtMillis + 500);
  assert.equal(expiredRec.shouldEnd, true);
  assert.equal(expiredRec.reason, "timer_expired");

  // Host A ended live room -> auto-end
  const hostAEnded = evaluateBattleRecovery(
    battle,
    makeLiveRoom({ id: "room_a", hostUid: "host_a", status: "ended", endedAtMillis: now - 1_000 }),
    liveB,
    now
  );
  assert.equal(hostAEnded.shouldEnd, true);
  assert.equal(hostAEnded.reason, "host_a_disconnected");

  // Host B app crash (stale heartbeat > 90s) -> auto-end
  const hostBCrash = evaluateBattleRecovery(
    battle,
    liveA,
    makeLiveRoom({ id: "room_b", hostUid: "host_b", lastHeartbeatMillis: now - 100_000 }),
    now
  );
  assert.equal(hostBCrash.shouldEnd, true);
  assert.equal(hostBCrash.reason, "host_b_disconnected");

  // Utility sanity
  assert.equal(isHostBusyInPk(makeUser({ isInPk: true }), liveA), true);
  assert.equal(checkLiveVideoRoomEligibility(liveA, "host_a", now).eligible, true);
});

// ============================================================================
// TEST 11: AUDIO PK & STRICT SAME-MODE ENFORCEMENT (NEVER MIX AUDIO + VIDEO)
// ============================================================================
test("TEST 11: Audio PK matches only Audio hosts, Video PK matches only Video hosts, and mixed-mode PK is strictly blocked", () => {
  const now = 1_700_000_300_000;
  const userA = makeUser({ uid: "audio_a" });
  const userB = makeUser({ uid: "audio_b" });
  const userV = makeUser({ uid: "video_v" });

  const audioRoomA = makeLiveRoom({
    id: "room_audio_a",
    hostUid: "audio_a",
    roomType: "voice_party",
    liveType: "AUDIO",
    videoParty: false,
    lastHeartbeatMillis: now - 2_000,
  });
  const audioRoomB = makeLiveRoom({
    id: "room_audio_b",
    hostUid: "audio_b",
    roomType: "voice_party",
    liveType: "AUDIO",
    videoParty: false,
    lastHeartbeatMillis: now - 2_000,
  });
  const videoRoomV = makeLiveRoom({
    id: "room_video_v",
    hostUid: "video_v",
    roomType: "video",
    liveType: "VIDEO",
    lastHeartbeatMillis: now - 2_000,
  });

  // 1. Audio host random queue skips waiting Video host and matches waiting Audio host
  const audioMatch = selectBestRandomOpponent({
    callerUid: "audio_a",
    callerRoomId: "room_audio_a",
    callerLiveType: "AUDIO",
    queueEntries: [
      { userId: "video_v", liveRoomId: "room_video_v", liveType: "VIDEO", status: "searching", joinedAtMillis: now - 10_000, lastHeartbeatMillis: now - 1_000 },
      { userId: "audio_b", liveRoomId: "room_audio_b", liveType: "AUDIO", status: "searching", joinedAtMillis: now - 5_000, lastHeartbeatMillis: now - 1_000 },
    ],
    roomsById: { room_video_v: videoRoomV, room_audio_b: audioRoomB },
    usersById: { video_v: userV, audio_b: userB },
    nowMs: now,
  });
  assert.equal(audioMatch.matched, true);
  assert.equal(audioMatch.opponent.userId, "audio_b");
  assert.equal(audioMatch.opponent.liveType, "AUDIO");

  // 2. Video host random queue skips waiting Audio host (no cross-mode match)
  const videoNoMatch = selectBestRandomOpponent({
    callerUid: "video_v",
    callerRoomId: "room_video_v",
    callerLiveType: "VIDEO",
    queueEntries: [
      { userId: "audio_b", liveRoomId: "room_audio_b", liveType: "AUDIO", status: "searching", joinedAtMillis: now - 5_000, lastHeartbeatMillis: now - 1_000 },
    ],
    roomsById: { room_audio_b: audioRoomB },
    usersById: { audio_b: userB },
    nowMs: now,
  });
  assert.equal(videoNoMatch.matched, false);

  // 3. Direct Audio-to-Audio invite succeeds
  const audioInviteOk = validateDirectPkInvitation({
    senderUid: "audio_a",
    senderUser: userA,
    senderRoom: audioRoomA,
    targetUid: "audio_b",
    targetUser: userB,
    targetRoom: audioRoomB,
    nowMs: now,
  });
  assert.equal(audioInviteOk.ok, true);

  // 4. Direct Audio-to-Video invite is STRICTLY BLOCKED
  const audioToVideoBlocked = validateDirectPkInvitation({
    senderUid: "audio_a",
    senderUser: userA,
    senderRoom: audioRoomA,
    targetUid: "video_v",
    targetUser: userV,
    targetRoom: videoRoomV,
    nowMs: now,
  });
  assert.equal(audioToVideoBlocked.ok, false);
  assert.equal(audioToVideoBlocked.code, "MIXED_MODE_PK_BLOCKED");

  // 5. Direct Video-to-Audio invite is STRICTLY BLOCKED
  const videoToAudioBlocked = validateDirectPkInvitation({
    senderUid: "video_v",
    senderUser: userV,
    senderRoom: videoRoomV,
    targetUid: "audio_b",
    targetUser: userB,
    targetRoom: audioRoomB,
    nowMs: now,
  });
  assert.equal(videoToAudioBlocked.ok, false);
  assert.equal(videoToAudioBlocked.code, "MIXED_MODE_PK_BLOCKED");

  // 6. Accept Audio-to-Audio invite succeeds and returns liveType="AUDIO"
  const audioAccept = validateAcceptPkInvitation({
    callerUid: "audio_b",
    invitation: {
      invitationId: "pinv_audio_1",
      senderId: "audio_a",
      receiverId: "audio_b",
      status: "pending",
      expiresAtMillis: now + PK_INVITE_TIMEOUT_MS,
    },
    senderUser: userA,
    senderRoom: audioRoomA,
    receiverUser: userB,
    receiverRoom: audioRoomB,
    nowMs: now,
  });
  assert.equal(audioAccept.ok, true);
  assert.equal(audioAccept.liveType, "AUDIO");
});


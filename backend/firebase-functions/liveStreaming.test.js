"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");

const {
  LIVE_TYPE_VIDEO,
  LIVE_TYPE_AUDIO,
  INITIALIZING_STALE_MS,
  LIVE_HEARTBEAT_STALE_MS,
  buildRoomPrivilegePayload,
  generateToken04,
  decryptToken04ForVerification,
  buildHostZegoStreamId,
  buildSeatZegoStreamId,
  normalizeLiveType,
  toLegacyRoomType,
  resolveTokenRoleAndPrivileges,
  validatePublishConfirmation,
  isLiveSessionStale,
} = require("./liveStreaming.logic");

const TEST_APP_ID = 1771380453;
const TEST_SECRET_32 = "0123456789abcdef0123456789abcdef";

test("Token04 round-trip encrypts and decrypts host publish privileges accurately", () => {
  const roomId = "live_abc12345";
  const hostUid = "host_user_001";
  const streamId = buildHostZegoStreamId(roomId, hostUid);
  const payload = buildRoomPrivilegePayload({
    roomId,
    canPublish: true,
    allowedStreamIds: [streamId],
  });

  const { token, expireTimeSeconds, expireTimeMillis } = generateToken04(
    TEST_APP_ID,
    hostUid,
    TEST_SECRET_32,
    1800,
    payload
  );

  assert.ok(token.startsWith("04"));
  assert.equal(expireTimeMillis, expireTimeSeconds * 1000);

  const decoded = decryptToken04ForVerification(token, TEST_SECRET_32);
  assert.equal(decoded.headerExpireTime, expireTimeSeconds);
  assert.equal(decoded.tokenInfo.app_id, TEST_APP_ID);
  assert.equal(decoded.tokenInfo.user_id, hostUid);
  assert.equal(decoded.parsedPayload.room_id, roomId);
  assert.equal(decoded.parsedPayload.privilege["1"], 1);
  assert.equal(decoded.parsedPayload.privilege["2"], 1);
  assert.deepEqual(decoded.parsedPayload.stream_id_list, [streamId]);
});

test("Token04 restricts audience tokens to watch/listen-only (privilege 2 = 0)", () => {
  const roomId = "live_audio_999";
  const viewerUid = "viewer_42";
  const payload = buildRoomPrivilegePayload({
    roomId,
    canPublish: false,
    allowedStreamIds: ["should_not_be_allowed"],
  });

  const { token } = generateToken04(TEST_APP_ID, viewerUid, TEST_SECRET_32, 600, payload);
  const decoded = decryptToken04ForVerification(token, TEST_SECRET_32);

  assert.equal(decoded.parsedPayload.privilege["1"], 1);
  assert.equal(decoded.parsedPayload.privilege["2"], 0);
  assert.equal(decoded.parsedPayload.stream_id_list, null);
});

test("resolveTokenRoleAndPrivileges enforces host ownership and blocks unauthorized publishers", () => {
  const roomDoc = {
    id: "live_room_1",
    hostUid: "host_A",
    status: "initializing",
    endedAtMillis: 0,
  };

  // Legitimate host gets publish token bound to deterministic host stream ID
  const hostDecision = resolveTokenRoleAndPrivileges({
    callerUid: "host_A",
    roomId: "live_room_1",
    requestedRole: "host",
    roomDoc,
  });
  assert.equal(hostDecision.allowed, true);
  assert.equal(hostDecision.canPublish, true);
  assert.deepEqual(hostDecision.allowedStreamIds, [buildHostZegoStreamId("live_room_1", "host_A")]);

  // Intruder trying to spoof host role is blocked
  const intruderDecision = resolveTokenRoleAndPrivileges({
    callerUid: "attacker_X",
    roomId: "live_room_1",
    requestedRole: "host",
    roomDoc,
  });
  assert.equal(intruderDecision.allowed, false);
  assert.equal(intruderDecision.code, "HOST_OWNERSHIP_REQUIRED");

  // Co-host without active seat lock or active PK match is blocked
  const unseatedCohost = resolveTokenRoleAndPrivileges({
    callerUid: "viewer_B",
    roomId: "live_room_1",
    requestedRole: "cohost",
    roomDoc,
    hasActiveSeatLock: false,
    isActivePkOpponent: false,
  });
  assert.equal(unseatedCohost.allowed, false);
  assert.equal(unseatedCohost.code, "SEAT_PERMISSION_REQUIRED");

  // Co-host with verified seat lock gets seat stream publish token
  const seatedCohost = resolveTokenRoleAndPrivileges({
    callerUid: "viewer_B",
    roomId: "live_room_1",
    requestedRole: "cohost",
    roomDoc,
    hasActiveSeatLock: true,
  });
  assert.equal(seatedCohost.allowed, true);
  assert.equal(seatedCohost.canPublish, true);
  assert.deepEqual(seatedCohost.allowedStreamIds, [buildSeatZegoStreamId("live_room_1", "viewer_B")]);

  // Audience always gets canPublish=false
  const audienceDecision = resolveTokenRoleAndPrivileges({
    callerUid: "viewer_C",
    roomId: "live_room_1",
    requestedRole: "audience",
    roomDoc: { ...roomDoc, status: "live" },
  });
  assert.equal(audienceDecision.allowed, true);
  assert.equal(audienceDecision.canPublish, false);
  assert.equal(audienceDecision.allowedStreamIds, null);
});

test("resolveTokenRoleAndPrivileges rejects ended rooms for both host and audience", () => {
  const endedRoom = {
    id: "live_old_1",
    hostUid: "host_A",
    status: "ended",
    endedAtMillis: 1700000000000,
  };
  const hostRes = resolveTokenRoleAndPrivileges({
    callerUid: "host_A",
    roomId: "live_old_1",
    requestedRole: "host",
    roomDoc: endedRoom,
  });
  assert.equal(hostRes.allowed, false);
  assert.equal(hostRes.code, "ROOM_ENDED");

  const viewerRes = resolveTokenRoleAndPrivileges({
    callerUid: "viewer_Z",
    roomId: "live_old_1",
    requestedRole: "audience",
    roomDoc: endedRoom,
  });
  assert.equal(viewerRes.allowed, false);
  assert.equal(viewerRes.code, "ROOM_ENDED");
});

test("normalizeLiveType and toLegacyRoomType map VIDEO and AUDIO consistently", () => {
  assert.equal(normalizeLiveType({ liveType: "VIDEO" }), LIVE_TYPE_VIDEO);
  assert.equal(normalizeLiveType({ liveType: "AUDIO" }), LIVE_TYPE_AUDIO);
  assert.equal(normalizeLiveType({ roomType: "video" }), LIVE_TYPE_VIDEO);
  assert.equal(normalizeLiveType({ roomType: "voice_party", videoParty: false }), LIVE_TYPE_AUDIO);
  assert.equal(normalizeLiveType({ roomType: "voice_party", videoParty: true }), LIVE_TYPE_VIDEO);

  assert.equal(toLegacyRoomType(LIVE_TYPE_VIDEO), "video");
  assert.equal(toLegacyRoomType(LIVE_TYPE_VIDEO, "voice_party"), "voice_party");
  assert.equal(toLegacyRoomType(LIVE_TYPE_AUDIO), "voice_party");
});

test("validatePublishConfirmation enforces host ownership, streamId parity, and active state", () => {
  const roomId = "live_pub_01";
  const hostUid = "host_real";
  const expectedStream = buildHostZegoStreamId(roomId, hostUid);
  const roomDoc = {
    id: roomId,
    hostUid,
    streamId: expectedStream,
    status: "initializing",
    liveType: "AUDIO",
    endedAtMillis: 0,
  };

  const okRes = validatePublishConfirmation({
    callerUid: hostUid,
    roomDoc,
    streamId: expectedStream,
  });
  assert.equal(okRes.ok, true);
  assert.equal(okRes.streamId, expectedStream);
  assert.equal(okRes.liveType, LIVE_TYPE_AUDIO);

  const wrongHost = validatePublishConfirmation({
    callerUid: "fake_user",
    roomDoc,
    streamId: expectedStream,
  });
  assert.equal(wrongHost.ok, false);
  assert.equal(wrongHost.code, "PERMISSION_DENIED");

  const wrongStream = validatePublishConfirmation({
    callerUid: hostUid,
    roomDoc,
    streamId: "spoofed_stream_id",
  });
  assert.equal(wrongStream.ok, false);
  assert.equal(wrongStream.code, "STREAM_ID_MISMATCH");

  const endedRoom = validatePublishConfirmation({
    callerUid: hostUid,
    roomDoc: { ...roomDoc, status: "ended", endedAtMillis: Date.now() },
    streamId: expectedStream,
  });
  assert.equal(endedRoom.ok, false);
  assert.equal(endedRoom.code, "ROOM_ENDED");
});

test("isLiveSessionStale detects abandoned initializing rooms and stale live heartbeats", () => {
  const now = 2_000_000;

  assert.equal(
    isLiveSessionStale({ status: "initializing", createdAtMillis: now - 10_000 }, now),
    false
  );
  assert.equal(
    isLiveSessionStale({ status: "initializing", createdAtMillis: now - INITIALIZING_STALE_MS - 1000 }, now),
    true
  );

  assert.equal(
    isLiveSessionStale({ status: "live", lastHeartbeatMillis: now - 30_000 }, now),
    false
  );
  assert.equal(
    isLiveSessionStale({ status: "live", lastHeartbeatMillis: now - LIVE_HEARTBEAT_STALE_MS - 1000 }, now),
    true
  );

  // Already ended sessions are not flagged stale again
  assert.equal(
    isLiveSessionStale({ status: "ended", endedAtMillis: now - 500_000 }, now),
    false
  );
});

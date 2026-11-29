"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  buildRoomPrivilegePayload,
  generateToken04,
  decryptToken04ForVerification,
} = require("./token04");
const { handleTokenRequest } = require("./server");

const TEST_APP_ID = 123456789;
const TEST_SECRET = "0123456789abcdef0123456789abcdef"; // exact 32-byte test secret

function createFakeFirestore({ rooms = {}, seatLocks = {} }) {
  return {
    collection(name) {
      return {
        doc(id) {
          return {
            async get() {
              const source = name === "liveRooms" ? rooms : seatLocks;
              const data = source[id];
              return {
                exists: Boolean(data),
                data: () => data,
              };
            },
          };
        },
      };
    },
  };
}

test("Token04 roundtrip encrypts & decrypts host publish privileges accurately", () => {
  const payload = buildRoomPrivilegePayload({
    roomId: "room_abc_123",
    canPublish: true,
    allowedStreamIds: ["lala_room_abc_123_host_uidHost01"],
  });

  const { token, expireTimeSeconds } = generateToken04(
    TEST_APP_ID,
    "uidHost01",
    TEST_SECRET,
    3600,
    payload
  );

  assert.ok(token.startsWith("04"), "Token04 must start with version '04'");
  const unpacked = decryptToken04ForVerification(token, TEST_SECRET);
  assert.equal(unpacked.ivLength, 16);
  assert.equal(unpacked.headerExpireTime, expireTimeSeconds);
  assert.equal(unpacked.tokenInfo.app_id, TEST_APP_ID);
  assert.equal(unpacked.tokenInfo.user_id, "uidHost01");
  assert.equal(unpacked.tokenInfo.expire, expireTimeSeconds);
  assert.equal(unpacked.parsedPayload.room_id, "room_abc_123");
  assert.equal(unpacked.parsedPayload.privilege["1"], 1);
  assert.equal(unpacked.parsedPayload.privilege["2"], 1);
  assert.deepEqual(unpacked.parsedPayload.stream_id_list, ["lala_room_abc_123_host_uidHost01"]);
});

test("Token04 enforces audience listen-only privilege (publish=0)", () => {
  const payload = buildRoomPrivilegePayload({
    roomId: "party_room_99",
    canPublish: false,
  });

  const { token } = generateToken04(TEST_APP_ID, "viewer_07", TEST_SECRET, 1800, payload);
  const unpacked = decryptToken04ForVerification(token, TEST_SECRET);
  assert.equal(unpacked.parsedPayload.privilege["1"], 1);
  assert.equal(unpacked.parsedPayload.privilege["2"], 0);
  assert.equal(unpacked.parsedPayload.stream_id_list, null);
});

test("Token04 rejects invalid serverSecret length and invalid TTL", () => {
  assert.throws(() => generateToken04(TEST_APP_ID, "uid1", "too_short_secret", 3600, ""));
  assert.throws(() => generateToken04(0, "uid1", TEST_SECRET, 3600, ""));
  assert.throws(() => generateToken04(TEST_APP_ID, "uid1", TEST_SECRET, 10, ""));
});

test("handleTokenRequest rejects unauthenticated requests with 401", async () => {
  const res = await handleTokenRequest({
    authHeader: "",
    body: { roomId: "room_100", role: "audience" },
    verifyIdToken: async () => ({ uid: "u1" }),
    firestore: createFakeFirestore({}),
    env: { ZEGO_APP_ID: String(TEST_APP_ID), ZEGO_SERVER_SECRET: TEST_SECRET },
  });
  assert.equal(res.statusCode, 401);
});

test("handleTokenRequest blocks non-host from forging host publish token (403)", async () => {
  const firestore = createFakeFirestore({
    rooms: { room_100: { hostUid: "real_host", status: "live" } },
  });
  const res = await handleTokenRequest({
    authHeader: "Bearer valid_token",
    body: { roomId: "room_100", role: "host" },
    verifyIdToken: async () => ({ uid: "attacker_uid" }),
    firestore,
    env: { ZEGO_APP_ID: String(TEST_APP_ID), ZEGO_SERVER_SECRET: TEST_SECRET },
  });
  assert.equal(res.statusCode, 403);
});

test("handleTokenRequest grants publish privilege to seated cohost ONLY with matching atomic seat lock", async () => {
  const firestore = createFakeFirestore({
    rooms: { party_55: { hostUid: "host_1", status: "live" } },
    seatLocks: { seated_user: { roomId: "party_55", seatId: "seat_2" } },
  });

  // Unseated user attempting cohost publish is blocked (403)
  const blocked = await handleTokenRequest({
    authHeader: "Bearer valid_token",
    body: { roomId: "party_55", role: "cohost" },
    verifyIdToken: async () => ({ uid: "unseated_user" }),
    firestore,
    env: { ZEGO_APP_ID: String(TEST_APP_ID), ZEGO_SERVER_SECRET: TEST_SECRET },
  });
  assert.equal(blocked.statusCode, 403);

  // Seated user with matching activeSeatLocks/{uid} receives publish=1 token
  const allowed = await handleTokenRequest({
    authHeader: "Bearer valid_token",
    body: { roomId: "party_55", role: "cohost", streamId: "lala_party_55_u_seated_user" },
    verifyIdToken: async () => ({ uid: "seated_user" }),
    firestore,
    env: { ZEGO_APP_ID: String(TEST_APP_ID), ZEGO_SERVER_SECRET: TEST_SECRET },
  });
  assert.equal(allowed.statusCode, 200);
  assert.equal(allowed.body.canPublish, true);
  assert.equal(allowed.body.role, "cohost");
  const unpacked = decryptToken04ForVerification(allowed.body.token, TEST_SECRET);
  assert.equal(unpacked.parsedPayload.privilege["2"], 1);
  assert.deepEqual(unpacked.parsedPayload.stream_id_list, ["lala_party_55_u_seated_user"]);
});

test("handleTokenRequest grants audience listen-only token for any verified Firebase user", async () => {
  const firestore = createFakeFirestore({
    rooms: { room_77: { hostUid: "host_7", status: "live" } },
  });
  const res = await handleTokenRequest({
    authHeader: "Bearer valid_token",
    body: { roomId: "room_77", role: "audience" },
    verifyIdToken: async () => ({ uid: "viewer_99" }),
    firestore,
    env: { ZEGO_APP_ID: String(TEST_APP_ID), ZEGO_SERVER_SECRET: TEST_SECRET },
  });
  assert.equal(res.statusCode, 200);
  assert.equal(res.body.canPublish, false);
  const unpacked = decryptToken04ForVerification(res.body.token, TEST_SECRET);
  assert.equal(unpacked.parsedPayload.privilege["1"], 1);
  assert.equal(unpacked.parsedPayload.privilege["2"], 0);
});

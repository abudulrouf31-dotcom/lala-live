const test = require("node:test");
const assert = require("node:assert/strict");
const http = require("node:http");
const { createAdminApiApp, parseAllowedOrigins } = require("./index");

function createInMemoryDb(seed = {}) {
  const store = new Map();
  for (const [col, docs] of Object.entries(seed)) {
    const colMap = new Map();
    for (const [id, data] of Object.entries(docs)) {
      colMap.set(id, { ...data });
    }
    store.set(col, colMap);
  }
  const getCol = (name) => {
    if (!store.has(name)) store.set(name, new Map());
    return store.get(name);
  };
  const makeDocRef = (colName, id) => ({
    colName,
    id,
    async get() {
      const col = getCol(colName);
      const exists = col.has(id);
      const val = exists ? { ...col.get(id) } : undefined;
      return { exists, id, data: () => val };
    },
    async set(data, opts = {}) {
      const col = getCol(colName);
      const prev = opts.merge && col.has(id) ? col.get(id) : {};
      col.set(id, { ...prev, ...data });
    },
    async update(patch) {
      const col = getCol(colName);
      if (!col.has(id)) throw new Error("not_found");
      col.set(id, { ...col.get(id), ...patch });
    },
  });
  return {
    collection(colName) {
      return {
        doc: (id) => makeDocRef(colName, id),
        limit() {
          return {
            async get() {
              const col = getCol(colName);
              const docs = [...col.entries()].map(([id, data]) => ({
                id,
                data: () => ({ ...data }),
              }));
              return { forEach: (fn) => docs.forEach(fn), docs };
            },
          };
        },
      };
    },
    async runTransaction(fn) {
      const tx = {
        get: (ref) => ref.get(),
        set: (ref, data, opts) => ref.set(data, opts),
        update: (ref, patch) => ref.update(patch),
      };
      return fn(tx);
    },
    _dump(colName, id) {
      return getCol(colName).get(id);
    },
  };
}

async function withServer(app, fn) {
  const server = http.createServer(app);
  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const { port } = server.address();
  const baseUrl = `http://127.0.0.1:${port}`;
  try {
    await fn(baseUrl);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
}

test("parseAllowedOrigins rejects wildcard '*' and keeps explicit domains", () => {
  const list = parseAllowedOrigins("https://crushliveagencyapp.com, *, http://localhost:5173");
  assert.deepEqual(list, ["https://crushliveagencyapp.com", "http://localhost:5173"]);
});

test("CEO Admin Express API enforces auth, CEO verification, unlimited coins, face approval, and CORS allowlist", async () => {
  const revokedUids = [];
  const db = createInMemoryDb({
    users: {
      uid_target: {
        userId: "uid_target",
        lalaId: "1008899",
        displayName: "Star Host",
        email: "host@example.com",
        coinsBalance: 250_000,
        accountStatus: "active",
        role: "host",
      },
      uid_ceo: {
        userId: "uid_ceo",
        email: "abudulrouf31@gmail.com",
        role: "ceo",
      },
    },
    faceVerificationRequests: {
      req_1: {
        userId: "uid_target",
        status: "pending",
        duplicateDetected: true,
      },
    },
    staffRoles: {
      uid_staff_limited: {
        active: true,
        userName: "Support Staff",
        permUserManagement: true,
        permCoinManagement: false,
      },
    },
  });

  const authService = {
    async verifyIdToken(token) {
      if (token === "ceo_token") {
        return { uid: "uid_ceo", email: "abudulrouf31@gmail.com", email_verified: true, name: "CEO" };
      }
      if (token === "staff_token") {
        return { uid: "uid_staff_limited", email: "staff@example.com", email_verified: true };
      }
      if (token === "normal_user_token") {
        return { uid: "uid_target", email: "host@example.com", email_verified: true };
      }
      throw new Error("invalid_token");
    },
    async revokeRefreshTokens(uid) {
      revokedUids.push(uid);
    },
  };

  const app = createAdminApiApp({
    authService,
    dbService: db,
    allowedOrigins: ["https://crushliveagencyapp.com"],
  });

  await withServer(app, async (baseUrl) => {
    // 1. Unauthenticated request blocked with 401
    const unauth = await fetch(`${baseUrl}/api/auth/session`);
    assert.equal(unauth.status, 401);

    // 2. Normal non-admin user blocked with 403
    const nonAdmin = await fetch(`${baseUrl}/api/auth/session`, {
      headers: { Authorization: "Bearer normal_user_token" },
    });
    assert.equal(nonAdmin.status, 403);

    // 3. Disallowed CORS origin denied with 403
    const badOrigin = await fetch(`${baseUrl}/api/health`, {
      headers: { Origin: "https://evil.example.net" },
    });
    assert.equal(badOrigin.status, 403);

    // 4. Limited staff without permCoinManagement cannot add coins
    const staffDenied = await fetch(`${baseUrl}/api/users/uid_target/coins`, {
      method: "POST",
      headers: {
        Authorization: "Bearer staff_token",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ amountCoins: 50000, direction: "add" }),
    });
    assert.equal(staffDenied.status, 403);

    // 5. Verified CEO can add unlimited coins (e.g. 500,000,000)
    const ceoCoin = await fetch(`${baseUrl}/api/users/uid_target/coins`, {
      method: "POST",
      headers: {
        Authorization: "Bearer ceo_token",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ amountCoins: 500_000_000, direction: "add", reason: "VIP allocation" }),
    });
    assert.equal(ceoCoin.status, 200);
    const coinJson = await ceoCoin.json();
    assert.equal(coinJson.newBalance, 500_250_000);

    // 6. Verified CEO approves face verification -> sets verified + Blue Tick
    const faceRes = await fetch(`${baseUrl}/api/face-verification/req_1/decision`, {
      method: "POST",
      headers: {
        Authorization: "Bearer ceo_token",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ decision: "approve", reviewNote: "Verified live identity" }),
    });
    assert.equal(faceRes.status, 200);
    assert.equal(db._dump("users", "uid_target").blueTickVerified, true);
    assert.equal(db._dump("users", "uid_target").faceVerificationStatus, "verified");

    // 7. Banning a user revokes refresh tokens & writes audit log; CEO cannot be banned
    const banCeo = await fetch(`${baseUrl}/api/users/uid_ceo/status`, {
      method: "POST",
      headers: {
        Authorization: "Bearer staff_token",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ status: "banned" }),
    });
    assert.equal(banCeo.status, 403);

    const banTarget = await fetch(`${baseUrl}/api/users/uid_target/status`, {
      method: "POST",
      headers: {
        Authorization: "Bearer ceo_token",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ status: "banned", reason: "Policy violation" }),
    });
    assert.equal(banTarget.status, 200);
    assert.deepEqual(revokedUids, ["uid_target"]);
  });
});

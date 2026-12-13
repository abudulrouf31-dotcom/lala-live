const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const assert = require("node:assert/strict");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";
const CEO_UID = "ceo_uid_999";
const CEO_EMAIL = "abudulrouf31@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

const pastDate = (offsetMs = 5000) => new Date(Date.now() - offsetMs);

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("liveRooms").where("privateRoom", "==", false).get());
  await assertFails(unauthDb.collection("squarePosts").where("visibility", "==", "public").get());
  await assertFails(unauthDb.collection("supportTickets").where("userId", "==", ALICE_UID).get());
});

test("User profile: owner create/update works; role escalation, PII cross-read, and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "482910",
      displayName: "Alice Star",
      email: "alice@example.com",
      countryCode: "PK",
      countryName: "Pakistan",
      bio: "Live singer",
      gender: "female",
      vipTier: 0,
      wealthLevel: 1,
      charmLevel: 1,
      coinsBalance: 0,
      pointsBalance: 0,
      unconfirmedPoints: 0,
      friendsCount: 0,
      followingCount: 0,
      followersCount: 0,
      visitorsCount: 0,
      policyVersion: "v1.0",
      policyAcceptedAt: created,
      role: "user",
      agentActive: false,
      agencyName: "",
      agentLevel: "NONE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Live",
      bio: "Music & Chat",
      updatedAt: pastDate(1000),
    })
  );

  // Owner cannot self-escalate role or modify coinsBalance directly
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "ceo",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coinsBalance: 999999,
      updatedAt: pastDate(500),
    })
  );

  // Cross-user PII read fails
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // Ghost field & future timestamp rejected
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      lalaId: "112233",
      displayName: "Bob",
      countryCode: "US",
      role: "user",
      ghostField: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      lalaId: "112233",
      displayName: "Bob",
      countryCode: "US",
      role: "user",
      createdAt: new Date(Date.now() + 120000),
      updatedAt: created,
    })
  );
});

test("User subcollections (walletTransactions, watchHistory, inventory, notifications) enforce owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("walletTransactions").doc("tx_1").set({
      userId: ALICE_UID,
      type: "reward_claim",
      direction: "gain",
      title: "Daily Task Reward",
      accountType: "Points",
      targetId: "482910",
      amount: 500,
      balanceAfter: 500,
      status: "completed",
      createdAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("walletTransactions").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("walletTransactions").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("inventory").doc("inv_1").set({
      userId: ALICE_UID,
      storeItemId: "frame_azure",
      name: "Azure Promise",
      category: "Avatar Frame",
      rarity: "SR",
      equipped: false,
      expiresLabel: "30 Days",
      acquiredAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("inventory").doc("inv_1").update({ equipped: true })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("inventory").doc("inv_1").get());
});

test("Live rooms, chat messages, seats, and terminal lock on ended status", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("liveRooms").doc("room_1").set({
      hostUid: ALICE_UID,
      hostName: "Alice Star",
      hostLalaId: "482910",
      hostCountry: "Pakistan",
      title: "Evening Acoustic Session",
      description: "Live singing",
      category: "Singing",
      language: "English",
      roomType: "voice_party",
      seatCount: 9,
      privateRoom: false,
      status: "live",
      pkActive: false,
      viewerCount: 1,
      pointsEarned: 0,
      durationSeconds: 0,
      newFollowers: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered discovery query succeeds; unfiltered query fails
  await assertSucceeds(bobDb.collection("liveRooms").where("privateRoom", "==", false).get());
  await assertFails(bobDb.collection("liveRooms").get());

  // Bob joins chat in room_1
  await assertSucceeds(
    bobDb.collection("liveRooms").doc("room_1").collection("messages").doc("msg_1").set({
      roomId: "room_1",
      senderUid: BOB_UID,
      senderName: "Bob",
      senderLevel: 5,
      type: "chat",
      text: "Great voice!",
      createdAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    bobDb.collection("liveRooms").doc("room_1").collection("messages").where("roomId", "==", "room_1").get()
  );

  // Host creates seat 1 and Bob takes seat 1
  await assertSucceeds(
    aliceDb.collection("liveRooms").doc("room_1").collection("seats").doc("seat_1").set({
      roomId: "room_1",
      hostUid: ALICE_UID,
      seatNumber: 1,
      occupantUid: "",
      occupantName: "",
      muted: false,
      locked: false,
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    bobDb.collection("liveRooms").doc("room_1").collection("seats").doc("seat_1").update({
      occupantUid: BOB_UID,
      occupantName: "Bob",
      updatedAt: pastDate(1000),
    })
  );

  // Host ends room -> terminal lock blocks subsequent non-admin edits
  await assertSucceeds(
    aliceDb.collection("liveRooms").doc("room_1").update({
      status: "ended",
      durationSeconds: 320,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("liveRooms").doc("room_1").update({
      status: "live",
      updatedAt: pastDate(200),
    })
  );
});

test("Square posts, comments, and conversations enforce proper scoping", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("squarePosts").doc("post_1").set({
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorLalaId: "482910",
      authorCountry: "Pakistan",
      topicTag: "#MySignatureMove",
      content: "Going live tonight at 9 PM!",
      mediaType: "text",
      likesCount: 0,
      commentsCount: 0,
      visibility: "public",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(bobDb.collection("squarePosts").where("visibility", "==", "public").get());
  await assertFails(bobDb.collection("squarePosts").get());

  // Bob comments & increments like
  await assertSucceeds(
    bobDb.collection("squarePosts").doc("post_1").collection("comments").doc("c_1").set({
      postId: "post_1",
      authorUid: BOB_UID,
      authorName: "Bob",
      text: "See you there!",
      createdAt: pastDate(1000),
    })
  );
  await assertFails(bobDb.collection("squarePosts").doc("post_1").delete());

  // Conversation participant isolation
  await assertSucceeds(
    aliceDb.collection("conversations").doc("conv_1").set({
      participantUids: [ALICE_UID, BOB_UID],
      peerName: "Bob",
      peerLalaId: "112233",
      lastMessage: "Hey!",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("conversations").where("participantUids", "array-contains", BOB_UID).get()
  );
  const charlieDb = testEnv.authenticatedContext("charlie_uid").firestore();
  await assertFails(charlieDb.collection("conversations").doc("conv_1").get());
});

test("Support tickets: user creates & views own ticket, CEO verified email reads/replies, spoofed email fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const spoofedCeoDb = testEnv.authenticatedContext("spoof_uid", {
    email: CEO_EMAIL,
    email_verified: false,
  }).firestore();
  const ceoDb = testEnv.authenticatedContext(CEO_UID, {
    email: CEO_EMAIL,
    email_verified: true,
  }).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("supportTickets").doc("tkt_1").set({
      userId: ALICE_UID,
      userName: "Alice",
      userLalaId: "482910",
      ticketNumber: "LL-1001",
      category: "Consult",
      issueDetail: "Withdraw",
      description: "Checking my payout status",
      priority: "normal",
      status: "pending",
      assigneeRole: "ceo",
      lastMessage: "Checking my payout status",
      unreadForUser: false,
      unreadForStaff: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice can query her own tickets; Bob and unverified spoofed CEO cannot read
  await assertSucceeds(aliceDb.collection("supportTickets").where("userId", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("supportTickets").doc("tkt_1").get());
  await assertFails(spoofedCeoDb.collection("supportTickets").doc("tkt_1").get());
  await assertFails(spoofedCeoDb.collection("supportTickets").get());

  // Verified CEO reads all tickets and replies
  await assertSucceeds(ceoDb.collection("supportTickets").get());
  await assertSucceeds(
    ceoDb.collection("supportTickets").doc("tkt_1").collection("messages").doc("reply_1").set({
      ticketId: "tkt_1",
      ticketOwnerUid: ALICE_UID,
      senderUid: CEO_UID,
      senderName: "Lala Live CEO Support",
      senderType: "ceo_support",
      text: "Your payout has been verified and queued.",
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    ceoDb.collection("supportTickets").doc("tkt_1").update({
      status: "waiting_user",
      lastMessage: "Your payout has been verified and queued.",
      unreadForUser: true,
      unreadForStaff: false,
      updatedAt: pastDate(500),
    })
  );

  // Alice reads CEO reply
  await assertSucceeds(
    aliceDb.collection("supportTickets").doc("tkt_1").collection("messages").where("ticketOwnerUid", "==", ALICE_UID).get()
  );
});

test("RBAC 14-toggle permission matrix & anti-self-escalation on staffRoles", async () => {
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const mgrUid = "mgr_uid_101";
  const mgrDb = testEnv.authenticatedContext(mgrUid, { email: "mgr@example.com", email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const now = pastDate(5000);

  // Create Alice user profile first
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "550101",
      displayName: "Alice",
      countryCode: "PK",
      role: "user",
      coinsBalance: 100,
      createdAt: now,
      updatedAt: now,
    })
  );

  // CEO creates Manager with permBannerManagement=true and permCoinManagement=false
  await assertSucceeds(
    ceoDb.collection("staffRoles").doc(mgrUid).set({
      userId: mgrUid,
      displayName: "Ops Manager",
      email: "mgr@example.com",
      lalaId: "990101",
      role: "general_manager",
      active: true,
      permUserManagement: false,
      permCoinManagement: false,
      permCoinSellerManagement: false,
      permAgencyManagement: false,
      permHostManagement: false,
      permLiveRoomManagement: false,
      permModeration: false,
      permBannerManagement: true,
      permLiveBoost: false,
      permRewardsManagement: false,
      permWithdrawalManagement: false,
      permReports: false,
      permAdminCreation: true,
      permPermissionManagement: false,
      coinAdjustLimit: 0,
      assignedByUid: CEO_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Manager can create promoBanner because permBannerManagement == true
  await assertSucceeds(
    mgrDb.collection("promoBanners").doc("banner_1").set({
      title: "Spring Festival",
      subtitle: "Double Gifts Tonight",
      placement: "explore_top",
      actionTarget: "ranking",
      startDate: "2026-11-01",
      endDate: "2026-12-01",
      active: true,
      impressions: 0,
      clicks: 0,
      createdByUid: mgrUid,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Manager CANNOT adjust Alice's coins because permCoinManagement == false
  await assertFails(
    mgrDb.collection("users").doc(ALICE_UID).update({
      coinsBalance: 5000,
      updatedAt: pastDate(1000),
    })
  );

  // Manager CANNOT self-escalate own staffRoles document
  await assertFails(
    mgrDb.collection("staffRoles").doc(mgrUid).update({
      permCoinManagement: true,
      updatedAt: pastDate(1000),
    })
  );

  // Manager CANNOT create another staff role with role == 'ceo' or permPermissionManagement == true
  await assertFails(
    mgrDb.collection("staffRoles").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Rogue Admin",
      role: "ceo",
      active: true,
      permUserManagement: true,
      permCoinManagement: true,
      permCoinSellerManagement: false,
      permAgencyManagement: false,
      permHostManagement: false,
      permLiveRoomManagement: false,
      permModeration: false,
      permBannerManagement: false,
      permLiveBoost: false,
      permRewardsManagement: false,
      permWithdrawalManagement: false,
      permReports: false,
      permAdminCreation: false,
      permPermissionManagement: true,
      coinAdjustLimit: 5000,
      assignedByUid: mgrUid,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Manager CANNOT write CEO-only appSettings
  await assertFails(
    mgrDb.collection("appSettings").doc("global").set({
      appName: "LALA LIVE",
      announcementText: "Hijacked",
      maintenanceMode: true,
      registrationOpen: true,
      twoFactorEnforced: false,
      minWithdrawalPoints: 10000,
      defaultAgencyCommission: 12,
      defaultHostCommission: 50,
      coinPackagesSummary: "1k, 5k, 10k",
      vipConfigSummary: "VIP 1-4",
      supportHours: "24/7",
      termsVersion: "2026.11-v1",
      updatedByUid: mgrUid,
      updatedAt: now,
    })
  );

  // CEO CAN write appSettings and all signed-in users can read it
  await assertSucceeds(
    ceoDb.collection("appSettings").doc("global").set({
      appName: "LALA LIVE",
      announcementText: "Welcome to LALA LIVE!",
      maintenanceMode: false,
      registrationOpen: true,
      twoFactorEnforced: false,
      minWithdrawalPoints: 10000,
      defaultAgencyCommission: 12,
      defaultHostCommission: 50,
      coinPackagesSummary: "1000, 5000, 10000, 50000",
      vipConfigSummary: "VIP 1-4 Tiers",
      supportHours: "24/7 Executive Support",
      termsVersion: "2026.11-v1",
      updatedByUid: CEO_UID,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("appSettings").doc("global").get());
});

test("Official Coin Seller appointment, UID recharge, receipts, and immutable audit logs", async () => {
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const sellerUid = "seller_uid_202";
  const sellerDb = testEnv.authenticatedContext(sellerUid, { email: "seller@example.com", email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "660101",
      displayName: "Alice",
      countryCode: "PK",
      role: "user",
      coinsBalance: 500,
      createdAt: now,
      updatedAt: now,
    })
  );

  // CEO appoints sellerUid as Official Coin Seller
  await assertSucceeds(
    ceoDb.collection("coinSellers").doc(sellerUid).set({
      sellerUid,
      sellerCode: "CS-8801",
      displayName: "Official Topup Hub",
      lalaId: "770101",
      active: true,
      coinBalance: 100000,
      dailyLimit: 50000,
      maxPerTx: 10000,
      commissionRate: 5,
      totalCoinsSold: 0,
      totalOrders: 0,
      totalCommission: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Active Coin Seller can list users (for UID lookup), recharge coins, create receipt, and write audit log
  await assertSucceeds(sellerDb.collection("users").where("lalaId", "==", "660101").get());
  await assertSucceeds(
    sellerDb.collection("users").doc(ALICE_UID).update({
      coinsBalance: 1500,
      updatedAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    sellerDb.collection("coinRecharges").doc("rec_1").set({
      receiptNumber: "RC-10001",
      actorUid: sellerUid,
      actorName: "Official Topup Hub",
      actorRole: "coin_seller",
      targetUid: ALICE_UID,
      targetLalaId: "660101",
      targetName: "Alice",
      amountCoins: 1000,
      direction: "add",
      packageLabel: "1,000 Coins Pack",
      commissionCoins: 50,
      status: "completed",
      createdAt: pastDate(1000),
    })
  );
  // Seller cannot deduct coins (only direction == 'add' allowed for coin_seller)
  await assertFails(
    sellerDb.collection("coinRecharges").doc("rec_bad").set({
      receiptNumber: "RC-10002",
      actorUid: sellerUid,
      actorName: "Official Topup Hub",
      actorRole: "coin_seller",
      targetUid: ALICE_UID,
      targetLalaId: "660101",
      targetName: "Alice",
      amountCoins: 500,
      direction: "deduct",
      packageLabel: "Unauthorized Deduct",
      commissionCoins: 0,
      status: "completed",
      createdAt: pastDate(1000),
    })
  );
  // Seller cannot inflate own coinBalance
  await assertFails(
    sellerDb.collection("coinSellers").doc(sellerUid).update({
      coinBalance: 999999,
      updatedAt: pastDate(500),
    })
  );
  // Regular user Bob cannot create a coinRecharge receipt
  await assertFails(
    bobDb.collection("coinRecharges").doc("rec_bob").set({
      receiptNumber: "RC-99999",
      actorUid: BOB_UID,
      actorName: "Bob",
      actorRole: "coin_seller",
      targetUid: ALICE_UID,
      targetLalaId: "660101",
      targetName: "Alice",
      amountCoins: 1000,
      direction: "add",
      packageLabel: "Fake",
      commissionCoins: 0,
      status: "completed",
      createdAt: pastDate(1000),
    })
  );

  // Audit log is create-only and immutable (even CEO cannot update or delete)
  await assertSucceeds(
    sellerDb.collection("auditLogs").doc("log_1").set({
      actorUid: sellerUid,
      actorName: "Official Topup Hub",
      actorRole: "coin_seller",
      actionType: "coin_recharge",
      targetId: ALICE_UID,
      summary: "Recharged 1,000 coins to ID 660101",
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(ceoDb.collection("auditLogs").get());
  await assertFails(aliceDb.collection("auditLogs").get());
  await assertFails(ceoDb.collection("auditLogs").doc("log_1").update({ summary: "Tampered" }));
  await assertFails(ceoDb.collection("auditLogs").doc("log_1").delete());
});

test("Social network (publicProfiles, follows, friendRequests, callSessions) enforces participant isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_uid").firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "LL100001",
      displayName: "Alice Star",
      bio: "Singer",
      countryCode: "PK",
      countryName: "Pakistan",
      profilePrivacy: "public",
      online: true,
      followersCount: 0,
      followingCount: 0,
      friendsCount: 0,
      totalLikes: 0,
      receivedGiftsCount: 0,
      rewardPointsTotal: 0,
      updatedAt: now,
    })
  );
  await assertSucceeds(bobDb.collection("publicProfiles").doc(ALICE_UID).get());

  // Follow & Friend Request
  await assertSucceeds(
    bobDb.collection("follows").doc(`${BOB_UID}_${ALICE_UID}`).set({
      followerUid: BOB_UID,
      targetUid: ALICE_UID,
      followerName: "Bob",
      targetName: "Alice Star",
      createdAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("friendRequests").doc("fr_1").set({
      fromUid: BOB_UID,
      toUid: ALICE_UID,
      fromName: "Bob",
      toName: "Alice Star",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(charlieDb.collection("friendRequests").doc("fr_1").get());
  await assertSucceeds(
    aliceDb.collection("friendRequests").doc("fr_1").update({
      status: "accepted",
      updatedAt: pastDate(1000),
    })
  );

  // Audio/Video Call Session isolation
  await assertSucceeds(
    bobDb.collection("callSessions").doc("call_1").set({
      participantUids: [BOB_UID, ALICE_UID],
      callerUid: BOB_UID,
      callerName: "Bob",
      calleeUid: ALICE_UID,
      calleeName: "Alice Star",
      callType: "video",
      status: "ringing",
      durationSeconds: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("callSessions").doc("call_1").update({
      status: "active",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(charlieDb.collection("callSessions").doc("call_1").get());
});

test("Gift Center (CEO-only catalog), 70/30 Gift Distribution, anti-duplicate Agency Commissions & Agency Join Requests", async () => {
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = pastDate(5000);

  // Only CEO can manage giftCatalog
  await assertFails(
    aliceDb.collection("giftCatalog").doc("g_royal_jet").set({
      name: "Royal Jet",
      category: "Vehicle",
      coinCost: 100000,
      emoji: "✈️",
      effectLabel: "Supersonic Entry",
      enabled: true,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ceoDb.collection("giftCatalog").doc("g_royal_jet").set({
      name: "Royal Jet",
      category: "Vehicle",
      coinCost: 100000,
      emoji: "✈️",
      effectLabel: "Supersonic Entry",
      enabled: true,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("giftCatalog").get());

  // Seed Alice & Bob wallets for Phase 4 atomic 5-doc gift transaction (70% host / 30% platform)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adb = ctx.firestore();
    await adb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID, lalaId: "LL100001", displayName: "Alice", countryCode: "US",
      role: "user", accountStatus: "active", coinsBalance: 200000, pointsBalance: 0,
      rewardPointsBalance: 0, withdrawalDiamonds: 0, totalEarnedDiamonds: 0, totalGiftedCoins: 0,
      createdAt: now, updatedAt: now,
    });
    await adb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID, lalaId: "LL200002", displayName: "Bob Host", countryCode: "US",
      role: "user", accountStatus: "active", coinsBalance: 0, pointsBalance: 0,
      rewardPointsBalance: 0, withdrawalDiamonds: 0, totalEarnedDiamonds: 0, receivedGiftsCount: 0,
      createdAt: now, updatedAt: now,
    });
  });

  // Standalone giftTransactions without atomic coin deduction must fail (Phase 4 anti-forgery)
  await assertFails(
    aliceDb.collection("giftTransactions").doc("gtx_1001_forged").set({
      senderUid: ALICE_UID, senderName: "Alice", receiverUid: BOB_UID, receiverName: "Bob Host",
      roomId: "room_1", giftId: "g_royal_jet", giftName: "Royal Jet", giftCategory: "Vehicle",
      giftEmoji: "✈️", quantity: 1, coinsSpent: 100000, receiverRewardPoints: 70000,
      platformShareCoins: 30000, agencyUid: "agency_owner_1", agencyName: "Lala Elite Agency",
      agencyCommissionRate: 4, agencyCommissionPoints: 4000, createdAt: now,
    })
  );

  // Atomic 5-doc gift transaction with 70% receiver reward / 30% platform share / 4% separate agency commission
  const giftBatch = aliceDb.batch();
  giftBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    coinsBalance: 100000,
    totalGiftedCoins: 100000,
    updatedAt: pastDate(4500),
  });
  giftBatch.update(aliceDb.collection("users").doc(BOB_UID), {
    withdrawalDiamonds: 70000,
    rewardPointsBalance: 70000,
    totalEarnedDiamonds: 70000,
    receivedGiftsCount: 1,
    lastGiftDiamondTxId: "gtx_1001",
    updatedAt: pastDate(4500),
  });
  giftBatch.set(aliceDb.collection("diamondLedger").doc("gtx_1001"), {
    id: "gtx_1001",
    giftTxId: "gtx_1001",
    hostUid: BOB_UID,
    hostName: "Bob Host",
    senderUid: ALICE_UID,
    senderName: "Alice",
    roomId: "room_1",
    giftId: "g_royal_jet",
    giftName: "Royal Jet",
    giftEmoji: "✈️",
    quantity: 1,
    coinsSpent: 100000,
    diamondsAwarded: 70000,
    platformShareCoins: 30000,
    conversionPercent: 70,
    previousDiamonds: 0,
    newDiamonds: 70000,
    sourceType: "live_gift",
    status: "credited",
    createdAtMillis: Date.now(),
    createdAt: now,
  });
  giftBatch.set(aliceDb.collection("giftDiamondProcessed").doc("gtx_1001"), {
    txId: "gtx_1001",
    hostUid: BOB_UID,
    senderUid: ALICE_UID,
    coinsSpent: 100000,
    diamondsAwarded: 70000,
    processedAt: now,
  });
  giftBatch.set(aliceDb.collection("giftTransactions").doc("gtx_1001"), {
    senderUid: ALICE_UID,
    senderName: "Alice",
    receiverUid: BOB_UID,
    receiverName: "Bob Host",
    roomId: "room_1",
    giftId: "g_royal_jet",
    giftName: "Royal Jet",
    giftCategory: "Vehicle",
    giftEmoji: "✈️",
    quantity: 1,
    coinsSpent: 100000,
    receiverRewardPoints: 70000,
    platformShareCoins: 30000,
    agencyUid: "agency_owner_1",
    agencyName: "Lala Elite Agency",
    agencyCommissionRate: 4,
    agencyCommissionPoints: 4000,
    createdAt: now,
  });
  await assertSucceeds(giftBatch.commit());

  // Agency commission record keyed by giftTxId prevents duplicate payout tampering
  await assertSucceeds(
    aliceDb.collection("agencyCommissions").doc("gtx_1001").set({
      giftTxId: "gtx_1001",
      agencyUid: "agency_owner_1",
      agencyName: "Lala Elite Agency",
      hostUid: BOB_UID,
      hostName: "Bob Host",
      senderUid: ALICE_UID,
      giftCoinsSpent: 100000,
      commissionRate: 4,
      commissionPoints: 4000,
      createdAt: now,
    })
  );
  // Duplicate update by non-CEO fails
  await assertFails(
    aliceDb.collection("agencyCommissions").doc("gtx_1001").update({
      commissionPoints: 999999,
    })
  );

  // Agency Join Request workflow
  const agentOwnerDb = testEnv.authenticatedContext("agency_owner_1").firestore();
  await assertSucceeds(
    bobDb.collection("agencyJoinRequests").doc("ajr_1").set({
      userUid: BOB_UID,
      userName: "Bob Host",
      userLalaId: "LL200002",
      targetAgentUid: "agency_owner_1",
      targetAgencyName: "Lala Elite Agency",
      targetAgencyCode: "LALA88",
      requestType: "join",
      status: "pending",
      note: "Applying to join via agency code",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    agentOwnerDb.collection("agencyJoinRequests").doc("ajr_1").update({
      status: "approved",
      updatedAt: pastDate(500),
    })
  );
});

test("Core Economic Wallets (/users/{userId}/wallets/{walletId}): owner zero-init, anti-minting, CEO credit & cross-user isolation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const now = pastDate(5000);

  // Unauthenticated access denied
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("wallets").get());

  // Owner initializes coins wallet at zero balance (matches FirestoreSchemaInitializer.toCreateMap())
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallets").doc("coins").set({
      userId: ALICE_UID,
      walletType: "coins",
      currency: "COINS",
      availableBalance: 0,
      lockedBalance: 0,
      lifetimeEarned: 0,
      lifetimeSpent: 0,
      conversionRate: 100,
      status: "active",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner cannot self-mint coins on create or update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallets").doc("reward_points").set({
      userId: ALICE_UID,
      walletType: "reward_points",
      currency: "POINTS",
      availableBalance: 500000,
      lockedBalance: 0,
      lifetimeEarned: 500000,
      lifetimeSpent: 0,
      conversionRate: 100,
      status: "active",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallets").doc("coins").update({
      availableBalance: 100000,
      updatedAt: pastDate(1000),
    })
  );

  // Ghost field & future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallets").doc("reward_points").set({
      userId: ALICE_UID,
      walletType: "reward_points",
      currency: "POINTS",
      availableBalance: 0,
      lockedBalance: 0,
      lifetimeEarned: 0,
      lifetimeSpent: 0,
      conversionRate: 100,
      status: "active",
      ghostField: "bad",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallets").doc("reward_points").set({
      userId: ALICE_UID,
      walletType: "reward_points",
      currency: "POINTS",
      availableBalance: 0,
      lockedBalance: 0,
      lifetimeEarned: 0,
      lifetimeSpent: 0,
      conversionRate: 100,
      status: "active",
      createdAt: new Date(Date.now() + 120000),
      updatedAt: now,
    })
  );

  // Owner can list own wallets; Bob cannot read or modify Alice's wallets
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("wallets").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("wallets").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("wallets").doc("coins").get());

  // CEO credits Alice's wallet, then Alice can spend (decrease availableBalance)
  await assertSucceeds(
    ceoDb.collection("users").doc(ALICE_UID).collection("wallets").doc("coins").update({
      availableBalance: 10000,
      lifetimeEarned: 10000,
      updatedAt: pastDate(2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wallets").doc("coins").update({
      availableBalance: 9000,
      lifetimeSpent: 1000,
      updatedAt: pastDate(1000),
    })
  );
});

test("Legal policies: CEO can publish; public & users can get /legalPolicies/current; non-CEO writes and list fail", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const now = pastDate(2000);

  const validPolicy = {
    policyVersion: "2026.11-v2",
    lastUpdatedLabel: "November, 2026",
    companyName: "Lala Live Entertainment",
    contactEmail: CEO_EMAIL,
    termsTitle: "Lala Live Terms of Service",
    termsBody: "1. Acceptance of Terms: By using Lala Live you confirm you are 18+ and agree to follow all Google Play safety guidelines.",
    privacyTitle: "Privacy Protection Summary",
    privacyBody: "1. Lala Live Privacy Protection Summary: We respect your privacy and protect your account information securely.",
    updatedByUid: CEO_UID,
    updatedAt: now,
  };

  // Non-CEO and unauthenticated cannot write
  await assertFails(unauthDb.collection("legalPolicies").doc("current").set(validPolicy));
  await assertFails(
    aliceDb.collection("legalPolicies").doc("current").set({
      ...validPolicy,
      updatedByUid: ALICE_UID,
    })
  );

  // CEO publishes successfully
  await assertSucceeds(ceoDb.collection("legalPolicies").doc("current").set(validPolicy));

  // Ghost field rejected even for CEO
  await assertFails(
    ceoDb.collection("legalPolicies").doc("current").set({
      ...validPolicy,
      ghostField: "invalid",
    })
  );

  // Public unauthenticated single-doc get succeeds for Login Screen, but collection list is denied
  await assertSucceeds(unauthDb.collection("legalPolicies").doc("current").get());
  await assertSucceeds(aliceDb.collection("legalPolicies").doc("current").get());
  await assertFails(unauthDb.collection("legalPolicies").get());
  await assertFails(aliceDb.collection("legalPolicies").get());

  // Delete is always forbidden
  await assertFails(ceoDb.collection("legalPolicies").doc("current").delete());
});

test("Official announcements (CEO broadcast) and multi-participant group conversations", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_uid", { email: "charlie@example.com", email_verified: true }).firestore();
  const outsiderDb = testEnv.authenticatedContext("outsider_uid").firestore();
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const now = pastDate(2000);

  const validAnnouncement = {
    title: "Magic Feast is Now Live!",
    body: "The curtain is rising, and the magic begins! The brand-new Magic Feast limited-time Gift Collection is now live.",
    dateLabel: "2026-07-21 13:40",
    imageUrl: "https://example.com/magic-feast.jpg",
    actionLabel: "Check for Details",
    actionTarget: "gift_center",
    themeKey: "magic_feast",
    active: true,
    createdByUid: CEO_UID,
    createdAt: now,
    updatedAt: now,
  };

  // Unauthenticated and regular users cannot publish official announcements
  await assertFails(unauthDb.collection("officialAnnouncements").doc("ann_1").set(validAnnouncement));
  await assertFails(
    aliceDb.collection("officialAnnouncements").doc("ann_1").set({
      ...validAnnouncement,
      createdByUid: ALICE_UID,
    })
  );

  // CEO publishes official announcement
  await assertSucceeds(ceoDb.collection("officialAnnouncements").doc("ann_1").set(validAnnouncement));

  // Ghost field rejected even for CEO
  await assertFails(
    ceoDb.collection("officialAnnouncements").doc("ann_ghost").set({
      ...validAnnouncement,
      ghostField: "bad",
    })
  );

  // All signed-in users can read & list official announcements; unauthenticated cannot
  await assertSucceeds(aliceDb.collection("officialAnnouncements").get());
  await assertSucceeds(bobDb.collection("officialAnnouncements").doc("ann_1").get());
  await assertFails(unauthDb.collection("officialAnnouncements").get());

  // Non-CEO cannot update or delete; CEO can update and delete
  await assertFails(aliceDb.collection("officialAnnouncements").doc("ann_1").delete());
  await assertSucceeds(
    ceoDb.collection("officialAnnouncements").doc("ann_1").update({
      title: "Magic Feast Finale!",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(ceoDb.collection("officialAnnouncements").doc("ann_1").delete());

  // Group conversation with 3 participants works and blocks outsider
  await assertSucceeds(
    aliceDb.collection("conversations").doc("grp_1").set({
      participantUids: [ALICE_UID, BOB_UID, "charlie_uid"],
      peerName: "VIP Host Squad",
      peerLalaId: "GROUP",
      isGroup: true,
      lastMessage: "Welcome to our Lala Live group!",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(charlieDb.collection("conversations").doc("grp_1").get());
  await assertFails(outsiderDb.collection("conversations").doc("grp_1").get());
});

test("Moments 1-like-per-UID, 1-share-per-UID, Post Gifts & CEO Base64 Banner Posters", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const now = pastDate(2000);

  // Alice creates a Moment post with reel mediaType
  await assertSucceeds(
    aliceDb.collection("squarePosts").doc("moment_1").set({
      authorUid: ALICE_UID,
      authorName: "Alice",
      authorLalaId: "5751172",
      authorCountry: "Pakistan",
      authorAvatarUri: "https://example.com/a.jpg",
      authorGender: "female",
      topicTag: "#MySignatureMove",
      content: "Check out my new Moment reel!",
      mediaType: "reel",
      mediaUris: ["https://example.com/reel1.mp4"],
      sharesCount: 0,
      likesCount: 0,
      commentsCount: 0,
      likedByUids: [],
      sharedByUids: [],
      giftsCount: 0,
      giftCoinsTotal: 0,
      visibility: "public",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob likes once (succeeds)
  await assertSucceeds(
    bobDb.collection("squarePosts").doc("moment_1").update({
      likedByUids: [BOB_UID],
      likesCount: 1,
      updatedAt: pastDate(1500),
    })
  );

  // Bob trying to inflate likesCount beyond likedByUids.size() fails!
  await assertFails(
    bobDb.collection("squarePosts").doc("moment_1").update({
      likedByUids: [BOB_UID],
      likesCount: 5,
      updatedAt: pastDate(1400),
    })
  );

  // Bob shares once (succeeds)
  await assertSucceeds(
    bobDb.collection("squarePosts").doc("moment_1").update({
      sharedByUids: [BOB_UID],
      sharesCount: 1,
      updatedAt: pastDate(1300),
    })
  );

  // Bob trying to inflate sharesCount fails!
  await assertFails(
    bobDb.collection("squarePosts").doc("moment_1").update({
      sharedByUids: [BOB_UID],
      sharesCount: 3,
      updatedAt: pastDate(1200),
    })
  );

  // Bob sends a gift on Alice's Moment post (succeeds)
  await assertSucceeds(
    bobDb.collection("squarePosts").doc("moment_1").update({
      giftsCount: 1,
      giftCoinsTotal: 199,
      updatedAt: pastDate(1100),
    })
  );

  // CEO publishes a Base64 poster banner on Moments (square_top)
  const fakeBase64Banner = "data:image/jpeg;base64," + "A".repeat(4000);
  await assertSucceeds(
    ceoDb.collection("promoBanners").doc("banner_moments_1").set({
      title: "MySignatureMove Fest",
      subtitle: "Win up to 73,000 rewards",
      placement: "square_top",
      actionTarget: "moments",
      startDate: "2026-11-16",
      endDate: "2026-11-30",
      active: true,
      impressions: 0,
      clicks: 0,
      createdByUid: CEO_UID,
      mediaType: "image",
      mediaUrl: fakeBase64Banner,
      autoPlay: true,
      promoCategory: "banner",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-CEO cannot create banners
  await assertFails(
    bobDb.collection("promoBanners").doc("banner_bad").set({
      title: "Unauthorized",
      subtitle: "Nope",
      placement: "square_top",
      actionTarget: "moments",
      startDate: "2026-11-16",
      endDate: "2026-11-30",
      active: true,
      impressions: 0,
      clicks: 0,
      createdByUid: BOB_UID,
      mediaType: "image",
      mediaUrl: fakeBase64Banner,
      autoPlay: true,
      promoCategory: "banner",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Party & Video Live Rooms: Cover Photo, PK Split Battle, Stickers, Mic Settings & Tamper Blocks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = pastDate(5000);

  // Host creates a 16-seat Party Live room with cover photo & pre-live settings
  await assertSucceeds(
    aliceDb.collection("liveRooms").doc("party_16").set({
      hostUid: ALICE_UID,
      hostName: "Alice Star",
      hostLalaId: "5751172",
      hostCountry: "Pakistan",
      title: "Midnight Music Party",
      category: "Chatting",
      language: "Urdu",
      roomType: "voice_party",
      seatCount: 16,
      privateRoom: false,
      status: "live",
      pkActive: false,
      viewerCount: 1,
      pointsEarned: 0,
      durationSeconds: 0,
      newFollowers: 0,
      coverUri: "data:image/jpeg;base64,AAAA",
      coverMode: "professional",
      allowAudienceGifts: true,
      invisibleSpectators: false,
      micApprovalRequired: true,
      micRequestScope: "all",
      roomIntro: "Welcome to our official lounge!",
      textBubbleStyle: "cosmic_glow",
      wishTarget: 166,
      wishProgress: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Host creates Seat 1 with videoEnabled & giftTotal
  await assertSucceeds(
    aliceDb.collection("liveRooms").doc("party_16").collection("seats").doc("seat_1").set({
      roomId: "party_16",
      hostUid: ALICE_UID,
      seatNumber: 1,
      occupantUid: ALICE_UID,
      occupantName: "Alice Star",
      giftTotal: 0,
      videoEnabled: true,
      muted: false,
      locked: false,
      updatedAt: now,
    })
  );

  // Host updates mic settings / seatCount; direct client PK state/score mutation is strictly blocked (server-authoritative)
  await assertSucceeds(
    aliceDb.collection("liveRooms").doc("party_16").update({
      micRequestScope: "fans",
      seatCount: 9,
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    aliceDb.collection("liveRooms").doc("party_16").update({
      pkActive: true,
      pkScoreHost: 120,
      pkScoreOpponent: 80,
      updatedAt: pastDate(1900),
    })
  );

  // Viewer Bob sends sticker & dice messages and updates wishProgress (cannot tamper with pkScoreHost)
  await assertSucceeds(
    bobDb.collection("liveRooms").doc("party_16").collection("messages").doc("msg_sticker_1").set({
      roomId: "party_16",
      senderUid: BOB_UID,
      senderName: "Bob",
      senderLevel: 8,
      type: "sticker",
      text: "Nice!!!",
      stickerCode: "stk_nice",
      bubbleStyle: "cosmic_glow",
      createdAt: pastDate(1500),
    })
  );
  await assertSucceeds(
    bobDb.collection("liveRooms").doc("party_16").collection("messages").doc("msg_dice_1").set({
      roomId: "party_16",
      senderUid: BOB_UID,
      senderName: "Bob",
      type: "dice",
      text: "Rolled a 6!",
      stickerCode: "dice_6",
      createdAt: pastDate(1400),
    })
  );
  await assertSucceeds(
    bobDb.collection("liveRooms").doc("party_16").update({
      wishProgress: 10,
      updatedAt: pastDate(1200),
    })
  );
  await assertFails(
    bobDb.collection("liveRooms").doc("party_16").update({
      pkScoreHost: 220,
      updatedAt: pastDate(1150),
    })
  );

  // Non-host Bob CANNOT tamper with host-only allowAudienceGifts or hostUid
  await assertFails(
    bobDb.collection("liveRooms").doc("party_16").update({
      allowAudienceGifts: false,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    bobDb.collection("liveRooms").doc("party_16").update({
      hostUid: BOB_UID,
      updatedAt: pastDate(900),
    })
  );
});

test("Phase 1 Wallet Security: owner points withdrawal/conversion allowed at <=1:1, self-minting & privileged ledger forging blocked", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "778899",
      displayName: "Alice Creator",
      countryCode: "PK",
      role: "user",
      coinsBalance: 0,
      pointsBalance: 0,
      rewardPointsBalance: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // CEO credits Alice with 2,000 pointsBalance and 1,000 rewardPointsBalance
  await assertSucceeds(
    ceoDb.collection("users").doc(ALICE_UID).update({
      pointsBalance: 2000,
      rewardPointsBalance: 1000,
      updatedAt: pastDate(4000),
    })
  );

  // Owner CAN debit pointsBalance for withdrawal (2000 -> 1500)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      pointsBalance: 1500,
      updatedAt: pastDate(3000),
    })
  );

  // Owner CAN convert 500 points (from pointsBalance + rewardPointsBalance) into 400 coins (<= 1:1)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      pointsBalance: 1200,
      rewardPointsBalance: 800,
      coinsBalance: 400,
      updatedAt: pastDate(2000),
    })
  );

  // Owner CANNOT inflate pointsBalance directly
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      pointsBalance: 999999,
      updatedAt: pastDate(1500),
    })
  );

  // Owner CANNOT convert 100 points into 200 coins (> 1:1 minting blocked)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      pointsBalance: 1100,
      coinsBalance: 600,
      updatedAt: pastDate(1000),
    })
  );

  // Owner CANNOT forge privileged walletTransactions types (coin_recharge, admin_adjust, salary_payout)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("walletTransactions").doc("fake_topup").set({
      userId: ALICE_UID,
      type: "coin_recharge",
      direction: "gain",
      title: "Fake Topup",
      accountType: "Coins account",
      amount: 50000,
      balanceAfter: 50400,
      status: "completed",
      createdAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("walletTransactions").doc("fake_admin").set({
      userId: ALICE_UID,
      type: "admin_adjust",
      direction: "gain",
      title: "Fake Admin Credit",
      accountType: "Coins account",
      amount: 50000,
      balanceAfter: 50400,
      status: "completed",
      createdAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("walletTransactions").doc("fake_salary").set({
      userId: ALICE_UID,
      type: "salary_payout",
      direction: "gain",
      title: "Fake Salary",
      accountType: "Points",
      amount: 50000,
      balanceAfter: 51200,
      status: "completed",
      createdAt: pastDate(500),
    })
  );
});

test("Phase 2 Cloud Storage mediaAssets metadata: owner isolation, CEO official banners, HTTPS & MIME enforcement", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const now = pastDate(2000);
  const validSha = "a".repeat(64);

  const aliceAvatarAsset = {
    ownerUid: ALICE_UID,
    category: "user_avatar",
    storagePath: `users/${ALICE_UID}/avatars/abcdef123456.webp`,
    downloadUrl: "https://firebasestorage.googleapis.com/v0/b/gen-lang-client-0187003112.firebasestorage.app/o/avatar.webp?alt=media",
    contentType: "image/webp",
    sizeBytes: 42000,
    width: 512,
    height: 512,
    sha256: validSha,
    sourceType: "upload",
    linkedCollection: "users",
    linkedDocId: ALICE_UID,
    linkedField: "avatarUri",
    createdAt: now,
    updatedAt: now,
  };

  // Unauthenticated cannot create or read
  await assertFails(unauthDb.collection("mediaAssets").doc("asset_alice_1").set(aliceAvatarAsset));

  // Alice creates her own avatar metadata record
  await assertSucceeds(aliceDb.collection("mediaAssets").doc("asset_alice_1").set(aliceAvatarAsset));
  await assertSucceeds(aliceDb.collection("mediaAssets").doc("asset_alice_1").get());

  // Bob CANNOT delete or overwrite Alice's media asset, nor impersonate Alice
  await assertFails(bobDb.collection("mediaAssets").doc("asset_alice_1").delete());
  await assertFails(bobDb.collection("mediaAssets").doc("asset_bob_impersonate").set(aliceAvatarAsset));

  // Reject non-HTTPS downloadUrl (e.g. Base64 or http://) and disallowed MIME type (image/svg+xml)
  await assertFails(
    aliceDb.collection("mediaAssets").doc("asset_bad_url").set({
      ...aliceAvatarAsset,
      downloadUrl: "data:image/jpeg;base64,AAAA",
    })
  );
  await assertFails(
    aliceDb.collection("mediaAssets").doc("asset_bad_mime").set({
      ...aliceAvatarAsset,
      contentType: "image/svg+xml",
    })
  );

  // Regular user CANNOT create official_banner metadata; CEO CAN
  const officialBannerAsset = {
    ...aliceAvatarAsset,
    ownerUid: CEO_UID,
    category: "official_banner",
    storagePath: "official/banners/abcdef123456.webp",
    linkedCollection: "promoBanners",
    linkedDocId: "banner_1",
    linkedField: "mediaUrl",
  };
  await assertFails(
    aliceDb.collection("mediaAssets").doc("asset_banner_bad").set({
      ...officialBannerAsset,
      ownerUid: ALICE_UID,
    })
  );
  await assertSucceeds(ceoDb.collection("mediaAssets").doc("asset_banner_1").set(officialBannerAsset));
  await assertSucceeds(aliceDb.collection("mediaAssets").doc("asset_banner_1").get());
  await assertFails(aliceDb.collection("mediaAssets").doc("asset_banner_1").delete());
  await assertSucceeds(ceoDb.collection("mediaAssets").doc("asset_banner_1").delete());
  await assertSucceeds(aliceDb.collection("mediaAssets").doc("asset_alice_1").delete());
});

test("Phase 3 Level 1–100, Paid VIP 1–10, CEO Configs & Active Seat Locks zero-trust enforcement", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const now = pastDate(3000);

  // Seed Alice profile with 5000 coins via admin context
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      lalaId: "1234567",
      countryCode: "PK",
      countryName: "Pakistan",
      gender: "Female",
      bio: "Hello",
      coinsBalance: 5000,
      pointsBalance: 0,
      rewardPointsBalance: 0,
      wealthLevel: 1,
      userLevel: 1,
      totalGiftedCoins: 0,
      charmLevel: 1,
      vipTier: 0,
      vipExpiresAtMillis: 0,
      agencyStatus: "none",
      role: "user",
      createdAt: now,
      updatedAt: now,
    });
  });

  // 1. Alice CANNOT forge userLevel or totalGiftedCoins without spending coinsBalance
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      totalGiftedCoins: 1000,
      userLevel: 4,
      updatedAt: pastDate(2000),
    })
  );

  // 2. Alice CANNOT forge vipTier without spending coinsBalance
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      vipTier: 5,
      vipExpiresAtMillis: Date.now() + 86400000 * 30,
      updatedAt: pastDate(2000),
    })
  );

  // 3. Alice CAN atomically spend 400 coins and advance totalGiftedCoins + userLevel to Lv.3
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coinsBalance: 4600,
      totalGiftedCoins: 400,
      userLevel: 3,
      wealthLevel: 3,
      updatedAt: pastDate(1500),
    })
  );

  // 4. Alice CAN atomically spend 1200 coins for VIP 1 (separate from userLevel)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coinsBalance: 3400,
      vipTier: 1,
      vipExpiresAtMillis: Date.now() + 86400000 * 30,
      updatedAt: pastDate(1000),
    })
  );

  // 5. CEO Level Config & VIP Config: regular user reads, CANNOT write; CEO CAN write
  const thresholds100 = Array.from({ length: 100 }, (_, i) => 100 * i * i);
  await assertFails(
    aliceDb.collection("levelConfigs").doc("current").set({
      version: 2,
      curveMultiplier: 100,
      thresholds: thresholds100,
      levelRewardsEnabled: false,
      updatedByUid: ALICE_UID,
      updatedByName: "Alice",
      changeNote: "Hack",
      updatedAt: pastDate(900),
    })
  );
  await assertSucceeds(
    ceoDb.collection("levelConfigs").doc("current").set({
      version: 2,
      curveMultiplier: 100,
      thresholds: thresholds100,
      levelRewardsEnabled: true,
      updatedByUid: CEO_UID,
      updatedByName: "CEO",
      changeNote: "CEO verified update",
      updatedAt: pastDate(900),
    })
  );
  await assertSucceeds(aliceDb.collection("levelConfigs").doc("current").get());

  await assertFails(
    aliceDb.collection("vipConfigs").doc("current").set({
      tiers: [{ tier: 1, name: "VIP 1", priceCoins: 1, durationDays: 30 }],
      updatedByUid: ALICE_UID,
      updatedAt: pastDate(800),
    })
  );
  await assertSucceeds(
    ceoDb.collection("vipConfigs").doc("current").set({
      tiers: [{ tier: 1, name: "VIP 1", priceCoins: 1200, durationDays: 30 }],
      updatedByUid: CEO_UID,
      updatedByName: "CEO",
      updatedAt: pastDate(800),
    })
  );
  await assertSucceeds(aliceDb.collection("vipConfigs").doc("current").get());

  // 6. Active Seat Lock (`ONE USER = ONE ACTIVE SEAT`) rules
  await assertSucceeds(
    aliceDb.collection("activeSeatLocks").doc(ALICE_UID).set({
      userId: ALICE_UID,
      userName: "Alice",
      roomId: "room_p3",
      roomTitle: "Party Room",
      seatId: "seat_2",
      seatNumber: 2,
      sessionId: "sess_alice_1",
      backgrounded: false,
      leaseExpiresAtMillis: Date.now() + 45000,
      lastHeartbeatMillis: Date.now(),
      updatedAt: pastDate(700),
    })
  );
  // Bob CANNOT spoof Alice's activeSeatLock
  await assertFails(
    bobDb.collection("activeSeatLocks").doc(ALICE_UID).update({
      seatId: "seat_5",
      seatNumber: 5,
    })
  );
  // CEO CAN force-release Alice's seat lock
  await assertSucceeds(ceoDb.collection("activeSeatLocks").doc(ALICE_UID).delete());
});

test("Agent & Sub-Agency Management: CEO privilege gating, Sub-Agency creation, 2-stage removals, immutable ledger & cross-agent privacy", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const agentAUid = "agent_a_uid";
  const agentBUid = "agent_b_uid";
  const subCUid = "sub_agency_c_uid";
  const hostUid = "host_h_uid";
  const agentADb = testEnv.authenticatedContext(agentAUid, { email: "agenta@example.com", email_verified: true }).firestore();
  const agentBDb = testEnv.authenticatedContext(agentBUid, { email: "agentb@example.com", email_verified: true }).firestore();
  const subCDb = testEnv.authenticatedContext(subCUid, { email: "subc@example.com", email_verified: true }).firestore();
  const hostDb = testEnv.authenticatedContext(hostUid, { email: "host@example.com", email_verified: true }).firestore();
  const now = pastDate(5000);

  // 1. Unauthenticated access denied across all 7 new Agent collections
  await assertFails(unauthDb.collection("agentWallets").doc(agentAUid).get());
  await assertFails(unauthDb.collection("agentCommissionLedger").where("agentUid", "==", agentAUid).get());
  await assertFails(unauthDb.collection("agencyTransferRequests").where("requestedByUid", "==", agentAUid).get());
  await assertFails(unauthDb.collection("agencyRemovalRequests").where("currentAgentUid", "==", agentAUid).get());
  await assertFails(unauthDb.collection("hostTransferRequests").where("requestedByUid", "==", agentAUid).get());
  await assertFails(unauthDb.collection("hostRemovalRequests").where("agentUid", "==", agentAUid).get());
  await assertFails(unauthDb.collection("agentWithdrawals").where("agentUid", "==", agentAUid).get());

  // 2. Non-CEO CANNOT self-grant agentPrivilegeActive or canCreateSubAgency
  await assertFails(
    agentADb.collection("agents").doc(agentAUid).set({
      agentUid: agentAUid,
      agencyName: "Rogue Agent",
      country: "Pakistan",
      agentLevel: "S",
      commissionRate: 20,
      inviteCode: "ROGUE20",
      status: "approved",
      hostCount: 0,
      subAgentCount: 0,
      earnedToday: 0,
      accumulatedEarnings: 0,
      agentPrivilegeActive: true,
      agentPrivilegeStatus: "active",
      canCreateSubAgency: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 3. CEO activates Agent A (20%, canCreateSubAgency=true) and Agent B (12%, canCreateSubAgency=false)
  await assertSucceeds(
    ceoDb.collection("agents").doc(agentAUid).set({
      agentUid: agentAUid,
      agencyName: "Alpha Global Agency",
      country: "Pakistan",
      agentLevel: "S",
      commissionRate: 20,
      inviteCode: "ALPH88",
      agencyIdCode: "AG-88001",
      status: "approved",
      enabled: true,
      hostCount: 0,
      subAgentCount: 0,
      subAgencyCount: 0,
      earnedToday: 0,
      accumulatedEarnings: 0,
      agentPrivilegeActive: true,
      agentPrivilegeStatus: "active",
      canCreateSubAgency: true,
      canManageSubAgencies: true,
      canTransferAgencies: true,
      canApproveHostRequests: true,
      hierarchyDepth: 0,
      agentActivatedByUid: CEO_UID,
      agentActivatedAtMillis: Date.now() - 5000,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ceoDb.collection("agents").doc(agentBUid).set({
      agentUid: agentBUid,
      agencyName: "Beta Talent Agency",
      country: "Pakistan",
      agentLevel: "B",
      commissionRate: 12,
      inviteCode: "BETA12",
      agencyIdCode: "AG-88002",
      status: "approved",
      enabled: true,
      hostCount: 0,
      subAgentCount: 0,
      subAgencyCount: 0,
      earnedToday: 0,
      accumulatedEarnings: 0,
      agentPrivilegeActive: true,
      agentPrivilegeStatus: "active",
      canCreateSubAgency: false,
      canManageSubAgencies: true,
      canTransferAgencies: false,
      canApproveHostRequests: true,
      hierarchyDepth: 0,
      agentActivatedByUid: CEO_UID,
      agentActivatedAtMillis: Date.now() - 5000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 4. Agent B WITHOUT canCreateSubAgency is DENIED from creating a sub-agency
  await assertFails(
    agentBDb.collection("agents").doc("sub_denied_uid").set({
      agentUid: "sub_denied_uid",
      agencyName: "Denied Sub",
      country: "Pakistan",
      agentLevel: "D",
      commissionRate: 8,
      inviteCode: "DENY08",
      status: "approved",
      enabled: true,
      hostCount: 0,
      subAgentCount: 0,
      earnedToday: 0,
      accumulatedEarnings: 0,
      parentAgentUid: agentBUid,
      parentAgencyName: "Beta Talent Agency",
      agentPrivilegeActive: false,
      agentPrivilegeStatus: "none",
      canCreateSubAgency: false,
      hierarchyDepth: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 5. Agent A WITH canCreateSubAgency CANNOT set child commission > parent (25% > 20%) or grant child Agent privileges
  await assertFails(
    agentADb.collection("agents").doc(subCUid).set({
      agentUid: subCUid,
      agencyName: "Sub Agency C",
      country: "Pakistan",
      agentLevel: "D",
      commissionRate: 25,
      inviteCode: "SUBC25",
      status: "approved",
      enabled: true,
      hostCount: 0,
      subAgentCount: 0,
      earnedToday: 0,
      accumulatedEarnings: 0,
      parentAgentUid: agentAUid,
      parentAgencyName: "Alpha Global Agency",
      agentPrivilegeActive: false,
      agentPrivilegeStatus: "none",
      canCreateSubAgency: false,
      hierarchyDepth: 1,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    agentADb.collection("agents").doc(subCUid).set({
      agentUid: subCUid,
      agencyName: "Sub Agency C",
      country: "Pakistan",
      agentLevel: "D",
      commissionRate: 8,
      inviteCode: "SUBC08",
      status: "approved",
      enabled: true,
      hostCount: 0,
      subAgentCount: 0,
      earnedToday: 0,
      accumulatedEarnings: 0,
      parentAgentUid: agentAUid,
      parentAgencyName: "Alpha Global Agency",
      agentPrivilegeActive: true,
      agentPrivilegeStatus: "active",
      canCreateSubAgency: true,
      hierarchyDepth: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 6. Agent A creates Sub-Agency C at 8% (<= 20%) successfully & toggles enabled on own child
  await assertSucceeds(
    agentADb.collection("agents").doc(subCUid).set({
      agentUid: subCUid,
      agencyName: "Sub Agency C",
      country: "Pakistan",
      agentLevel: "D",
      commissionRate: 8,
      inviteCode: "SUBC08",
      agencyIdCode: "AG-88003",
      status: "approved",
      enabled: true,
      hostCount: 0,
      subAgentCount: 0,
      subAgencyCount: 0,
      earnedToday: 0,
      accumulatedEarnings: 0,
      parentAgentUid: agentAUid,
      parentAgencyName: "Alpha Global Agency",
      agentPrivilegeActive: false,
      agentPrivilegeStatus: "none",
      canCreateSubAgency: false,
      canManageSubAgencies: false,
      canTransferAgencies: false,
      canApproveHostRequests: true,
      hierarchyDepth: 1,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    agentADb.collection("agents").doc(subCUid).update({
      enabled: false,
      updatedAt: pastDate(2000),
    })
  );
  // Agent B CANNOT toggle Agent A's sub-agency
  await assertFails(
    agentBDb.collection("agents").doc(subCUid).update({
      enabled: true,
      updatedAt: pastDate(1500),
    })
  );

  // 7. 2-Stage Agency Removal Request Workflow (Owner -> Agent -> CEO Final)
  // Owner C CANNOT create directly as 'approved'
  await assertFails(
    subCDb.collection("agencyRemovalRequests").doc("arr_bad").set({
      agencyUid: subCUid,
      agencyName: "Sub Agency C",
      agencyOwnerUid: subCUid,
      currentAgentUid: agentAUid,
      currentAgentName: "Alpha Global Agency",
      requestedByUid: subCUid,
      requestedByRole: "agency_owner",
      reason: "Want independence",
      status: "approved",
      createdAt: now,
      updatedAt: now,
    })
  );
  // Owner C submits Stage 1 request ('pending_agent')
  await assertSucceeds(
    subCDb.collection("agencyRemovalRequests").doc("arr_1").set({
      agencyUid: subCUid,
      agencyName: "Sub Agency C",
      agencyOwnerUid: subCUid,
      currentAgentUid: agentAUid,
      currentAgentName: "Alpha Global Agency",
      requestedByUid: subCUid,
      requestedByRole: "agency_owner",
      reason: "Requesting transfer to direct management",
      status: "pending_agent",
      createdAt: now,
      updatedAt: now,
    })
  );
  // Assigned Agent A CANNOT jump directly to 'approved' (must go to CEO!)
  await assertFails(
    agentADb.collection("agencyRemovalRequests").doc("arr_1").update({
      status: "approved",
      agentDecisionByUid: agentAUid,
      agentDecisionNote: "Trying to bypass CEO",
      updatedAt: pastDate(1800),
    })
  );
  // Assigned Agent A forwards to CEO ('pending_ceo') -> SUCCEEDS
  await assertSucceeds(
    agentADb.collection("agencyRemovalRequests").doc("arr_1").update({
      status: "pending_ceo",
      agentDecisionByUid: agentAUid,
      agentDecisionNote: "Accepted Stage 1, forwarding to CEO",
      updatedAt: pastDate(1700),
    })
  );
  // CEO finalizes ('approved') -> SUCCEEDS
  await assertSucceeds(
    ceoDb.collection("agencyRemovalRequests").doc("arr_1").update({
      status: "approved",
      ceoDecisionByUid: CEO_UID,
      ceoDecisionNote: "Final CEO approval granted",
      updatedAt: pastDate(1500),
    })
  );

  // 8. 2-Stage Host Removal Request Workflow
  await assertSucceeds(
    hostDb.collection("hostRemovalRequests").doc("hrr_1").set({
      hostUid: hostUid,
      hostName: "Host H",
      agencyUid: agentAUid,
      agencyName: "Alpha Global Agency",
      agentUid: agentAUid,
      requestedByUid: hostUid,
      reason: "Switching schedule",
      status: "pending_agent",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    hostDb.collection("hostRemovalRequests").doc("hrr_1").update({
      status: "approved",
      agentDecisionNote: "Self-approval bypass attempt",
      updatedAt: pastDate(1400),
    })
  );
  await assertSucceeds(
    agentADb.collection("hostRemovalRequests").doc("hrr_1").update({
      status: "pending_ceo",
      agentDecisionNote: "Stage 1 cleared",
      updatedAt: pastDate(1300),
    })
  );
  await assertSucceeds(
    ceoDb.collection("hostRemovalRequests").doc("hrr_1").update({
      status: "approved",
      ceoDecisionNote: "CEO approved host removal",
      updatedAt: pastDate(1200),
    })
  );

  // 9. Separate Agent Wallet, Immutable Commission Ledger & Cross-Agent Privacy
  await assertSucceeds(
    ceoDb.collection("agentWallets").doc(agentAUid).set({
      agentUid: agentAUid,
      agencyName: "Alpha Global Agency",
      totalEarnedCoins: 12000,
      availableCoins: 12000,
      pendingCoins: 0,
      withdrawnCoins: 0,
      todayEarnedCoins: 12000,
      todayDateKey: "2026-11-26",
      hostCommissionTotal: 0,
      subAgencyCommissionTotal: 12000,
      createdAt: now,
      updatedAt: now,
    })
  );
  // Agent A reads own wallet; Agent B CANNOT read Agent A's wallet
  await assertSucceeds(agentADb.collection("agentWallets").doc(agentAUid).get());
  await assertFails(agentBDb.collection("agentWallets").doc(agentAUid).get());
  await assertFails(agentBDb.collection("agentWallets").get());

  // Deterministic Commission Ledger entry created by gift sender (hostDb) -> immutable forever
  const ledgerId = `gtx_9001_${agentAUid}`;
  await assertSucceeds(
    hostDb.collection("agentCommissionLedger").doc(ledgerId).set({
      sourceTxId: "gtx_9001",
      agentUid: agentAUid,
      parentAgencyUid: agentAUid,
      childAgencyUid: subCUid,
      childAgencyName: "Sub Agency C",
      sourceHostUid: hostUid,
      sourceHostName: "Host H",
      grossCoins: 100000,
      parentCommissionRate: 20,
      childCommissionRate: 8,
      diffCommissionRate: 12,
      commissionCoins: 12000,
      commissionCategory: "sub_agency_override",
      createdAtMillis: Date.now() - 3000,
      createdAt: now,
    })
  );
  // Agent A reads own ledger; Agent B CANNOT read Agent A's ledger; update/delete DENIED even for CEO
  await assertSucceeds(agentADb.collection("agentCommissionLedger").where("agentUid", "==", agentAUid).get());
  await assertFails(agentBDb.collection("agentCommissionLedger").doc(ledgerId).get());
  await assertFails(ceoDb.collection("agentCommissionLedger").doc(ledgerId).update({ commissionCoins: 999999 }));
  await assertFails(ceoDb.collection("agentCommissionLedger").doc(ledgerId).delete());

  // 10. Agent Wallet Withdrawal locking & CEO payout
  await assertSucceeds(
    agentADb.collection("agentWallets").doc(agentAUid).update({
      availableCoins: 7000,
      pendingCoins: 5000,
      updatedAt: pastDate(1100),
    })
  );
  await assertSucceeds(
    agentADb.collection("agentWithdrawals").doc("awd_1").set({
      agentUid: agentAUid,
      agentName: "Alpha Owner",
      agencyName: "Alpha Global Agency",
      amountCoins: 5000,
      payoutMethod: "USDT (TRC20)",
      accountHint: "TX99...8821",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  // Agent B CANNOT read Agent A's withdrawal; Agent A CANNOT self-approve
  await assertFails(agentBDb.collection("agentWithdrawals").doc("awd_1").get());
  await assertFails(
    agentADb.collection("agentWithdrawals").doc("awd_1").update({
      status: "paid",
      updatedAt: pastDate(900),
    })
  );
  // CEO marks withdrawal paid
  await assertSucceeds(
    ceoDb.collection("agentWithdrawals").doc("awd_1").update({
      status: "paid",
      reviewedByUid: CEO_UID,
      reviewNote: "Paid via TRC20",
      updatedAt: pastDate(800),
    })
  );
});

test("Agent Management System V2: Rank Config, Monthly Targets, Team Role Boundaries, Smart Notifications, CEO-Only Fraud Alerts, Dispute Tickets (CEO Internal Notes), and Immutable Audit Logs", async () => {
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const agentAUid = "agent_v2_a";
  const agentBUid = "agent_v2_b";
  const staffUid = "staff_v2_1";
  const agentADb = testEnv.authenticatedContext(agentAUid, { email: "agenta@lala.app", email_verified: true }).firestore();
  const agentBDb = testEnv.authenticatedContext(agentBUid, { email: "agentb@lala.app", email_verified: true }).firestore();
  const staffDb = testEnv.authenticatedContext(staffUid, { email: "staff@lala.app", email_verified: true }).firestore();
  const now = pastDate(4000);

  // 1. Agent Rank Config: CEO configures S-F rules; Agent can read, CANNOT modify
  const validRankConfig = {
    rules: [
      { rank: "S", minActiveAgencies: 10, minValidHosts: 50, monthlyGiftingTargetCoins: 10000000, performanceScoreMin: 88, downgradeGraceDays: 30, benefitsSummary: "VIP Priority" },
      { rank: "A", minActiveAgencies: 5, minValidHosts: 25, monthlyGiftingTargetCoins: 4000000, performanceScoreMin: 75, downgradeGraceDays: 21, benefitsSummary: "Spotlight" },
    ],
    updatedByUid: CEO_UID,
    updatedAt: now,
  };
  await assertFails(agentADb.collection("agentRankConfigs").doc("current").set({ ...validRankConfig, updatedByUid: agentAUid }));
  await assertSucceeds(ceoDb.collection("agentRankConfigs").doc("current").set(validRankConfig));
  await assertSucceeds(agentADb.collection("agentRankConfigs").doc("current").get());
  await assertFails(ceoDb.collection("agentRankConfigs").doc("current").delete());

  // 2. Monthly Agency Targets: CEO assigns; Owner reads own; Other Agent CANNOT read or write
  const targetDoc = {
    agencyUid: agentAUid,
    agencyName: "Alpha Global Agency",
    monthKey: "2026-11",
    monthlyGiftingTargetCoins: 5000000,
    activeHostsTarget: 20,
    newHostsTarget: 8,
    validHostsTarget: 15,
    growthTargetPercent: 20,
    assignedByUid: CEO_UID,
    createdAt: now,
    updatedAt: now,
  };
  await assertFails(agentADb.collection("agencyTargets").doc(agentAUid).set(targetDoc));
  await assertSucceeds(ceoDb.collection("agencyTargets").doc(agentAUid).set(targetDoc));
  await assertSucceeds(agentADb.collection("agencyTargets").doc(agentAUid).get());
  await assertFails(agentBDb.collection("agencyTargets").doc(agentAUid).get());
  await assertFails(ceoDb.collection("agencyTargets").doc(agentAUid).delete());

  // 3. Agent Team Members: CEO assigns granular roles; Host Manager CANNOT have canViewFinance=true; Finance Viewer CANNOT have canManageHosts=true
  await assertFails(
    ceoDb.collection("agentTeamMembers").doc(`${agentAUid}_${staffUid}`).set({
      agentUid: agentAUid,
      agencyName: "Alpha Global Agency",
      userUid: staffUid,
      userName: "Ops Staff",
      userLalaId: "880011",
      role: "host_manager",
      canManageHosts: true,
      canManageRecruitment: true,
      canViewFinance: true,
      canViewSubAgencies: false,
      canOpenDisputes: false,
      active: true,
      assignedByCeoUid: CEO_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    ceoDb.collection("agentTeamMembers").doc(`${agentAUid}_${staffUid}`).set({
      agentUid: agentAUid,
      agencyName: "Alpha Global Agency",
      userUid: staffUid,
      userName: "Ops Staff",
      userLalaId: "880011",
      role: "finance_viewer",
      canManageHosts: true,
      canManageRecruitment: false,
      canViewFinance: true,
      canViewSubAgencies: false,
      canOpenDisputes: false,
      active: true,
      assignedByCeoUid: CEO_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ceoDb.collection("agentTeamMembers").doc(`${agentAUid}_${staffUid}`).set({
      agentUid: agentAUid,
      agencyName: "Alpha Global Agency",
      userUid: staffUid,
      userName: "Ops Staff",
      userLalaId: "880011",
      role: "host_manager",
      canManageHosts: true,
      canManageRecruitment: true,
      canViewFinance: false,
      canViewSubAgencies: false,
      canOpenDisputes: false,
      active: true,
      assignedByCeoUid: CEO_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(agentADb.collection("agentTeamMembers").where("agentUid", "==", agentAUid).get());
  await assertSucceeds(staffDb.collection("agentTeamMembers").where("userUid", "==", staffUid).get());
  await assertFails(agentBDb.collection("agentTeamMembers").doc(`${agentAUid}_${staffUid}`).get());
  await assertFails(agentADb.collection("agentTeamMembers").doc(`${agentAUid}_${staffUid}`).update({ canViewFinance: true }));

  // 4. Smart Notification Center: recipient marks read; other Agent isolated
  await assertSucceeds(
    ceoDb.collection("agentNotifications").doc("anot_1").set({
      recipientUid: agentAUid,
      recipientRole: "agent",
      category: "commission_credit",
      title: "Commission Credited",
      body: "+12,000 coins settled",
      referenceId: "gtx_9001",
      severity: "success",
      read: false,
      createdAtMillis: Date.now() - 2000,
      createdAt: now,
    })
  );
  await assertSucceeds(agentADb.collection("agentNotifications").where("recipientUid", "==", agentAUid).get());
  await assertFails(agentBDb.collection("agentNotifications").doc("anot_1").get());
  await assertSucceeds(agentADb.collection("agentNotifications").doc("anot_1").update({ read: true }));
  await assertFails(agentADb.collection("agentNotifications").doc("anot_1").update({ title: "Tampered" }));

  // 5. Fraud Alerts: Strictly CEO-only read/create/update; Agents blocked; Delete denied
  const fraudDoc = {
    riskLevel: "high",
    riskCategory: "unusual_withdrawal",
    transactionRef: "awd_99",
    relatedUid: agentAUid,
    relatedName: "Alpha Owner",
    agencyId: agentAUid,
    agencyName: "Alpha Global Agency",
    riskReason: "Large withdrawal request flagged for CEO review",
    investigationStatus: "open",
    detectedAtMillis: Date.now() - 2000,
    createdAt: now,
    updatedAt: now,
  };
  await assertFails(agentADb.collection("fraudAlerts").doc("fa_1").set(fraudDoc));
  await assertSucceeds(ceoDb.collection("fraudAlerts").doc("fa_1").set(fraudDoc));
  await assertFails(agentADb.collection("fraudAlerts").doc("fa_1").get());
  await assertFails(agentADb.collection("fraudAlerts").get());
  await assertSucceeds(
    ceoDb.collection("fraudAlerts").doc("fa_1").update({
      investigationStatus: "investigating",
      ceoNote: "Reviewing transaction ledger",
      reviewedByUid: CEO_UID,
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(ceoDb.collection("fraudAlerts").doc("fa_1").delete());

  // 6. Agent Support & Dispute Tickets + CEO-only internal notes isolation
  await assertSucceeds(
    agentADb.collection("agentSupportTickets").doc("ast_1").set({
      ticketNumber: "AGT-100201",
      agentUid: agentAUid,
      agentName: "Alpha Owner",
      agencyName: "Alpha Global Agency",
      category: "commission_issue",
      transactionRef: "gtx_9001",
      subject: "Verify override commission",
      description: "Please verify override diff for sub-agency C on gtx_9001.",
      screenshotUrl: "",
      status: "open",
      lastReplyText: "Please verify override diff for sub-agency C on gtx_9001.",
      createdAtMillis: Date.now() - 3000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(agentBDb.collection("agentSupportTickets").doc("ast_1").get());
  await assertFails(
    agentADb.collection("agentSupportTickets").doc("ast_1").update({
      status: "resolved",
      updatedAt: pastDate(1500),
    })
  );
  await assertSucceeds(
    ceoDb.collection("agentSupportTickets").doc("ast_1").collection("replies").doc("rep_pub").set({
      ticketId: "ast_1",
      ticketAgentUid: agentAUid,
      senderUid: CEO_UID,
      senderName: "CEO Support",
      senderRole: "ceo",
      text: "Verified 12% override settled accurately.",
      internalOnly: false,
      createdAtMillis: Date.now() - 1200,
      createdAt: now,
    })
  );
  await assertSucceeds(
    ceoDb.collection("agentSupportTickets").doc("ast_1").collection("replies").doc("rep_priv").set({
      ticketId: "ast_1",
      ticketAgentUid: agentAUid,
      senderUid: CEO_UID,
      senderName: "CEO Support",
      senderRole: "ceo",
      text: "Internal audit note: ledger matches wallet.",
      internalOnly: true,
      createdAtMillis: Date.now() - 1100,
      createdAt: now,
    })
  );
  await assertSucceeds(
    agentADb.collection("agentSupportTickets").doc("ast_1").collection("replies").where("internalOnly", "==", false).get()
  );
  await assertFails(
    agentADb.collection("agentSupportTickets").doc("ast_1").collection("replies").doc("rep_priv").get()
  );
  await assertSucceeds(
    ceoDb.collection("agentSupportTickets").doc("ast_1").update({
      status: "resolved",
      assignedStaffUid: CEO_UID,
      assignedStaffName: "CEO Desk",
      internalNotes: "Verified and closed",
      updatedAt: pastDate(800),
    })
  );

  // 7. Structured CEO Admin Audit Logs: CEO-only create, strictly immutable
  const auditDoc = {
    adminUid: CEO_UID,
    adminName: "CEO",
    actionType: "ceo_monthly_target_assigned",
    targetUid: agentAUid,
    agencyId: agentAUid,
    previousValue: "0 coins",
    newValue: "5000000 coins / 15 valid hosts",
    reason: "November KPI target",
    createdAtMillis: Date.now() - 1000,
    createdAt: now,
  };
  await assertFails(agentADb.collection("ceoAdminAuditLogs").doc("caud_bad").set({ ...auditDoc, adminUid: agentAUid }));
  await assertSucceeds(ceoDb.collection("ceoAdminAuditLogs").doc("caud_1").set(auditDoc));
  await assertFails(agentADb.collection("ceoAdminAuditLogs").get());
  await assertSucceeds(ceoDb.collection("ceoAdminAuditLogs").get());
  await assertFails(ceoDb.collection("ceoAdminAuditLogs").doc("caud_1").update({ reason: "Tampered" }));
  await assertFails(ceoDb.collection("ceoAdminAuditLogs").doc("caud_1").delete());
});

test("Production Upgrade: Streaming Level 1-25 bounds, immutable streamingSessions, Cosmetics inventory/equip, Live heartbeat & moderation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = pastDate(5000);

  // 1. User creation with Streaming Level 1 and cosmetics fields
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "7891234",
      displayName: "Alice Host",
      countryCode: "PK",
      role: "user",
      coinsBalance: 5000,
      userLevel: 1,
      streamingLevel: 1,
      streamingXp: 0,
      validStreamingMinutes: 0,
      monthlyValidSessions: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid verified Streaming XP update (bounded <= 2500 XP delta) + immutable streamingSession record
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      streamingXp: 320,
      streamingLevel: 3,
      validStreamingMinutes: 30,
      monthlyValidSessions: 1,
      equippedFrameId: "frame_royal_gold",
      equippedEntryEffectId: "entry_vip_car",
      updatedAt: pastDate(3000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("streamingSessions").doc("sess_valid_001").set({
      sessionId: "sess_valid_001",
      durationSeconds: 1800,
      verifiedHeartbeats: 120,
      xpAwarded: 320,
      newLevel: 3,
      createdAt: pastDate(3000),
    })
  );

  // Anti-abuse: huge single-write Streaming XP spike (>2500) rejected, short session (<60s) rejected, session replay/delete rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      streamingXp: 65000,
      streamingLevel: 25,
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("streamingSessions").doc("sess_short").set({
      sessionId: "sess_short",
      durationSeconds: 20,
      verifiedHeartbeats: 1,
      xpAwarded: 10,
      newLevel: 1,
      createdAt: pastDate(2000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("streamingSessions").doc("sess_valid_001").delete()
  );

  // 2. Cosmetics inventory item with itemType/permanent/expiresAtMillis + store_purchase wallet ledger + publicProfiles sync
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("inventory").doc("cos_frame_001").set({
      userId: ALICE_UID,
      storeItemId: "frame_royal_gold",
      name: "Royal Gold Crown",
      category: "VIP",
      itemType: "frame",
      rarity: "SSR",
      equipped: true,
      permanent: false,
      expiresAtMillis: Date.now() + 86400000 * 30,
      expiresLabel: "30 Days",
      acquiredAt: pastDate(2500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("walletTransactions").doc("tx_cos_001").set({
      userId: ALICE_UID,
      type: "store_purchase",
      direction: "expense",
      title: "Cosmetic: Royal Gold Crown",
      accountType: "Coins account",
      targetId: "frame_royal_gold",
      amount: 1500,
      balanceAfter: 3500,
      status: "completed",
      createdAt: pastDate(2500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("publicProfiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "7891234",
      displayName: "Alice Host",
      streamingLevel: 3,
      streamingXp: 320,
      equippedFrameId: "frame_royal_gold",
      equippedEntryEffectId: "entry_vip_car",
      updatedAt: pastDate(2000),
    })
  );

  // 3. Video Live Room with sessionId, lastHeartbeatMillis, hostStreamingLevel, hostFrameId, announcementText, mutedUserUids
  await assertSucceeds(
    aliceDb.collection("liveRooms").doc("vid_room_99").set({
      hostUid: ALICE_UID,
      hostName: "Alice Host",
      hostLalaId: "7891234",
      hostCountry: "Pakistan",
      title: "Night Acoustic Video Live",
      category: "Singing",
      language: "English",
      roomType: "video",
      seatCount: 0,
      privateRoom: false,
      status: "live",
      sessionId: "sess_live_vid_99",
      lastHeartbeatMillis: Date.now() - 4000,
      endedAtMillis: 0,
      hostStreamingLevel: 3,
      hostFrameId: "frame_royal_gold",
      pkActive: false,
      viewerCount: 1,
      pointsEarned: 0,
      durationSeconds: 0,
      newFollowers: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Host sends heartbeat, pins announcement, and mutes Bob
  await assertSucceeds(
    aliceDb.collection("liveRooms").doc("vid_room_99").update({
      lastHeartbeatMillis: Date.now() - 1000,
      durationSeconds: 45,
      announcementText: "Welcome! Drop a heart to request a song.",
      mutedUserUids: [BOB_UID],
      updatedAt: pastDate(1500),
    })
  );

  // Bob sends enriched chat message with frame/VIP/entryEffect metadata -> Host deletes it
  await assertSucceeds(
    bobDb.collection("liveRooms").doc("vid_room_99").collection("messages").doc("msg_enriched_1").set({
      roomId: "vid_room_99",
      senderUid: BOB_UID,
      senderName: "Bob Fan",
      senderLevel: 18,
      senderAvatarUri: "https://example.com/bob.jpg",
      senderVipTier: 4,
      senderFrameId: "frame_neon_cyber",
      senderAgencyBadge: "Lala Elite",
      senderIsModerator: false,
      senderStreamingLevel: 2,
      entryEffectId: "entry_vip_car",
      type: "join",
      text: "entered the room!",
      createdAt: pastDate(1200),
    })
  );
  await assertSucceeds(
    aliceDb.collection("liveRooms").doc("vid_room_99").collection("messages").doc("msg_enriched_1").delete()
  );

  // Host cleanly ends room with endedAtMillis
  await assertSucceeds(
    aliceDb.collection("liveRooms").doc("vid_room_99").update({
      status: "ended",
      endedAtMillis: Date.now() - 500,
      durationSeconds: 120,
      updatedAt: pastDate(500),
    })
  );
});

test("Monthly Agency, Host, Direct Send 70/30 & Team Commission rules enforce CEO control, immutability, and exact 70/30 math", async () => {
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = pastDate(3000);

  // 1. CEO creates agencyCommissionConfigs/current -> allowed; Alice (non-CEO) -> denied
  const validConfig = {
    id: "current",
    defaultRatePercent: 4,
    tiers: [
      { tierId: "tier_4", label: "Initial (4%)", minCoins: 0, ratePercent: 4, enabled: true },
      { tierId: "tier_8", label: "20 Lakh (8%)", minCoins: 2000000, ratePercent: 8, enabled: true },
    ],
    timezoneId: "UTC",
    version: 1,
    effectiveFromMillis: Date.now() - 5000,
    directSendReceiverPercent: 70,
    directSendPlatformPercent: 30,
    teamRoleRates: { bd_staff: 2 },
    updatedByUid: CEO_UID,
    updatedByName: "CEO",
    updatedAt: now,
  };
  await assertFails(
    aliceDb.collection("agencyCommissionConfigs").doc("current").set({ ...validConfig, updatedByUid: ALICE_UID })
  );
  await assertSucceeds(
    ceoDb.collection("agencyCommissionConfigs").doc("current").set(validConfig)
  );
  await assertSucceeds(aliceDb.collection("agencyCommissionConfigs").doc("current").get());
  await assertFails(ceoDb.collection("agencyCommissionConfigs").doc("current").delete());

  // 2. Agency Monthly Performance & Host Monthly Performance
  const perfDoc = {
    id: "2026-05_" + ALICE_UID,
    monthKey: "2026-05",
    year: 2026,
    month: 5,
    agencyUid: ALICE_UID,
    agencyIdCode: "AG1001",
    agencyName: "Alice Agency",
    eligibleHostCoins: 2000000,
    eligibleGiftCoins: 1900000,
    eligibleDirectSendCoins: 100000,
    eligibleTxCount: 12,
    activeHostCount: 3,
    inactiveHostCount: 1,
    totalHostCount: 4,
    achievedTierId: "tier_8",
    achievedTierLabel: "20 Lakh (8%)",
    commissionRatePercent: 8,
    nextTierLabel: "50 Lakh (12%)",
    nextTierMinCoins: 5000000,
    remainingToNextTier: 3000000,
    commissionableBase: 2000000,
    estimatedCommission: 160000,
    adjustedAmount: 0,
    netCommission: 160000,
    pendingCommission: 160000,
    paidCommission: 0,
    status: "open",
    periodStartMillis: 1777593600000,
    periodEndMillis: 1780272000000,
    configVersion: 1,
    updatedAt: now,
  };
  await assertFails(aliceDb.collection("agencyMonthlyPerformance").doc(perfDoc.id).set(perfDoc));
  await assertSucceeds(ceoDb.collection("agencyMonthlyPerformance").doc(perfDoc.id).set(perfDoc));
  await assertSucceeds(aliceDb.collection("agencyMonthlyPerformance").doc(perfDoc.id).get());
  await assertFails(bobDb.collection("agencyMonthlyPerformance").doc(perfDoc.id).get());

  // 3. Agency Commission Statements (CEO write, never deletable, own agency read)
  const stmtId = "stmt_2026-05_" + ALICE_UID;
  const stmtDoc = {
    id: stmtId,
    statementRef: "STMT-2026-05-AG1001",
    monthKey: "2026-05",
    year: 2026,
    month: 5,
    agencyUid: ALICE_UID,
    agencyIdCode: "AG1001",
    agencyName: "Alice Agency",
    eligibleHostCount: 4,
    activeHostCount: 3,
    totalEligibleCoins: 2000000,
    achievedTierLabel: "20 Lakh (8%)",
    commissionRatePercent: 8,
    commissionableBase: 2000000,
    grossCommission: 160000,
    adjustmentsTotal: 0,
    netCommission: 160000,
    pendingAmount: 160000,
    paidAmount: 0,
    status: "open",
    paymentRefId: "",
    paidAtMillis: 0,
    approvedByUid: "",
    approvedByName: "",
    closedAtMillis: 0,
    configVersionSnapshot: 1,
    tiersSnapshot: validConfig.tiers,
    createdAt: now,
    updatedAt: now,
  };
  await assertFails(aliceDb.collection("agencyCommissionStatements").doc(stmtId).set(stmtDoc));
  await assertSucceeds(ceoDb.collection("agencyCommissionStatements").doc(stmtId).set(stmtDoc));
  await assertSucceeds(aliceDb.collection("agencyCommissionStatements").doc(stmtId).get());
  await assertFails(bobDb.collection("agencyCommissionStatements").doc(stmtId).get());
  await assertFails(ceoDb.collection("agencyCommissionStatements").doc(stmtId).delete());

  // 4. Separate Team Commission Statements (CEO-only write prevents self-rate tampering)
  const teamId = "tstmt_2026-05_bd_staff_" + BOB_UID;
  const teamDoc = {
    id: teamId,
    monthKey: "2026-05",
    year: 2026,
    month: 5,
    recipientUid: BOB_UID,
    recipientName: "Bob BD",
    recipientRole: "bd_staff",
    parentUid: CEO_UID,
    parentName: "CEO",
    childAgencyUid: ALICE_UID,
    childAgencyName: "Alice Agency",
    sourceHostUid: "",
    sourceHostName: "",
    eligibleVolumeCoins: 2000000,
    commissionRatePercent: 2,
    earnedCommission: 40000,
    pendingCommission: 40000,
    paidCommission: 0,
    adjustedCommission: 0,
    status: "open",
    referenceId: "TEAM-2026-05-BOB",
    accountingLedger: "team_commission_separate",
    createdAt: now,
    updatedAt: now,
  };
  await assertFails(bobDb.collection("teamCommissionStatements").doc(teamId).set(teamDoc));
  await assertSucceeds(ceoDb.collection("teamCommissionStatements").doc(teamId).set(teamDoc));
  await assertSucceeds(bobDb.collection("teamCommissionStatements").doc(teamId).get());
  await assertFails(aliceDb.collection("teamCommissionStatements").doc(teamId).get());

  // 5. Immutable Commission Payments & Adjustments & Audit Logs
  const payId = "cpay_" + stmtId + "_final";
  await assertSucceeds(
    ceoDb.collection("commissionPayments").doc(payId).set({
      id: payId,
      statementId: stmtId,
      agencyUid: ALICE_UID,
      agencyName: "Alice Agency",
      monthKey: "2026-05",
      amount: 160000,
      paidByUid: CEO_UID,
      paidByName: "CEO",
      paymentRef: "PAY-2026-05-001",
      status: "paid",
      idempotencyKey: "final",
      createdAtMillis: Date.now() - 1000,
      createdAt: now,
    })
  );
  // Cannot overwrite or delete payment record
  await assertFails(ceoDb.collection("commissionPayments").doc(payId).update({ amount: 999999 }));
  await assertFails(ceoDb.collection("commissionPayments").doc(payId).delete());

  const adjId = "cadj_" + stmtId + "_1";
  await assertSucceeds(
    ceoDb.collection("commissionAdjustments").doc(adjId).set({
      id: adjId,
      statementId: stmtId,
      agencyUid: ALICE_UID,
      agencyName: "Alice Agency",
      monthKey: "2026-05",
      adminUid: CEO_UID,
      adminName: "CEO",
      originalAmount: 160000,
      adjustedAmount: 150000,
      deltaAmount: -10000,
      adjustmentType: "adjustment",
      reason: "Reversed disputed gift volume",
      transactionRef: "ADJ-001",
      approvalStatus: "approved",
      createdAtMillis: Date.now() - 1000,
      createdAt: now,
    })
  );
  await assertFails(ceoDb.collection("commissionAdjustments").doc(adjId).delete());

  const auditId = "caud_cfg_1";
  await assertSucceeds(
    ceoDb.collection("commissionAuditLogs").doc(auditId).set({
      id: auditId,
      adminUid: CEO_UID,
      adminName: "CEO",
      actionType: "CONFIG_UPDATED",
      targetId: "agencyCommissionConfigs/current",
      agencyUid: "",
      previousValue: "default",
      newValue: "v1",
      reason: "Initialized monthly agency tiers",
      createdAtMillis: Date.now() - 1000,
      createdAt: now,
    })
  );
  await assertFails(aliceDb.collection("commissionAuditLogs").doc(auditId).get());
  await assertFails(ceoDb.collection("commissionAuditLogs").doc(auditId).delete());

  // 6. Direct Coin Transfers strictly enforce 70/30 math (1000 -> 700 points, 300 platform)
  await assertSucceeds(
    aliceDb.collection("directCoinTransfers").doc("dct_valid_1000").set({
      id: "dct_valid_1000",
      senderUid: ALICE_UID,
      senderName: "Alice",
      receiverUid: BOB_UID,
      receiverName: "Bob",
      coinsSent: 1000,
      receiverWithdrawalPoints: 700,
      platformShareCoins: 300,
      receiverPercent: 70,
      platformPercent: 30,
      agencyUid: "",
      agencyName: "",
      monthKey: "2026-05",
      status: "completed",
      createdAtMillis: Date.now() - 1000,
      createdAt: now,
    })
  );
  // Forged 90/10 split rejected by Firestore rules
  await assertFails(
    aliceDb.collection("directCoinTransfers").doc("dct_forged_1000").set({
      id: "dct_forged_1000",
      senderUid: ALICE_UID,
      senderName: "Alice",
      receiverUid: BOB_UID,
      receiverName: "Bob",
      coinsSent: 1000,
      receiverWithdrawalPoints: 900,
      platformShareCoins: 100,
      receiverPercent: 70,
      platformPercent: 30,
      agencyUid: "",
      agencyName: "",
      monthKey: "2026-05",
      status: "completed",
      createdAtMillis: Date.now() - 1000,
      createdAt: now,
    })
  );
});

test("CEO Admin Panel Upgrade: Atomic gift-to-diamond credit, Coin Seller inventory ledger, and Badge/Frame RBAC", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const now = pastDate(2000);

  // Seed Alice (sender with 10,000 coins) and Bob (host with 0 diamonds) via admin context
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "1001",
      displayName: "Alice Sender",
      countryCode: "PK",
      role: "user",
      coinsBalance: 10000,
      pointsBalance: 0,
      rewardPointsBalance: 0,
      withdrawalDiamonds: 0,
      pendingWithdrawalDiamonds: 0,
      totalEarnedDiamonds: 0,
      createdAt: now,
      updatedAt: now,
    });
    await adminDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      lalaId: "2002",
      displayName: "Bob Host",
      countryCode: "PK",
      role: "host",
      coinsBalance: 0,
      pointsBalance: 0,
      rewardPointsBalance: 0,
      withdrawalDiamonds: 0,
      pendingWithdrawalDiamonds: 0,
      totalEarnedDiamonds: 0,
      receivedGiftsCount: 0,
      createdAt: now,
      updatedAt: now,
    });
  });

  // 1. Bob CANNOT self-mint withdrawalDiamonds or forge diamondLedger to himself
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      withdrawalDiamonds: 7000,
      rewardPointsBalance: 7000,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    bobDb.collection("diamondLedger").doc("gtx_self_1").set({
      id: "gtx_self_1",
      giftTxId: "gtx_self_1",
      hostUid: BOB_UID,
      senderUid: BOB_UID,
      coinsSpent: 1000,
      diamondsAwarded: 700,
      status: "credited",
      createdAt: pastDate(500),
    })
  );

  // 2. Alice atomically sends 1000-coin gift to Bob -> Bob receives 700 withdrawalDiamonds + diamondLedger
  const txId = "gtx_atomic_001";
  const batch = aliceDb.batch();
  batch.update(aliceDb.collection("users").doc(ALICE_UID), {
    coinsBalance: 9000,
    updatedAt: pastDate(500),
  });
  batch.update(aliceDb.collection("users").doc(BOB_UID), {
    withdrawalDiamonds: 700,
    rewardPointsBalance: 700,
    totalEarnedDiamonds: 700,
    receivedGiftsCount: 1,
    lastGiftDiamondTxId: txId,
    updatedAt: pastDate(500),
  });
  batch.set(aliceDb.collection("diamondLedger").doc(txId), {
    id: txId,
    giftTxId: txId,
    hostUid: BOB_UID,
    senderUid: ALICE_UID,
    coinsSpent: 1000,
    diamondsAwarded: 700,
    status: "credited",
    createdAt: pastDate(500),
  });
  await assertSucceeds(batch.commit());

  // 3. Replay of same diamondLedger txId fails (immutable & create-once)
  await assertFails(
    aliceDb.collection("diamondLedger").doc(txId).set({
      id: txId,
      giftTxId: txId,
      hostUid: BOB_UID,
      senderUid: ALICE_UID,
      coinsSpent: 1000,
      diamondsAwarded: 700,
      status: "credited",
      createdAt: pastDate(400),
    })
  );

  // 4. Unauthorized user cannot assign badges/frames or create badgeCatalog or write seller inventory ledger
  await assertFails(
    aliceDb.collection("badgeCatalog").doc("badge_vip").set({
      id: "badge_vip",
      name: "VIP Crown",
      category: "vip",
      active: true,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    aliceDb.collection("userBadgeAssignments").doc(BOB_UID).set({
      userId: BOB_UID,
      assignedBadges: ["coin_seller"],
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    aliceDb.collection("coinSellerInventoryLedger").doc("csinv_unauth_1").set({
      id: "csinv_unauth_1",
      sellerUid: ALICE_UID,
      direction: "add",
      amount: 100000,
      previousStock: 0,
      newStock: 100000,
      reason: "Unauthorized mint",
      createdAt: pastDate(400),
    })
  );

  // 5. CEO succeeds on badgeCatalog, frameCatalog, userBadgeAssignments, and coinSellerInventoryLedger
  await assertSucceeds(
    ceoDb.collection("badgeCatalog").doc("badge_coin_seller").set({
      id: "badge_coin_seller",
      name: "Official Coin Seller",
      category: "coin_seller",
      active: true,
      updatedAt: pastDate(300),
    })
  );
  await assertSucceeds(
    ceoDb.collection("frameCatalog").doc("frame_obsidian_gold").set({
      id: "frame_obsidian_gold",
      name: "Obsidian Gold Crown",
      active: true,
      updatedAt: pastDate(300),
    })
  );
  await assertSucceeds(
    ceoDb.collection("userBadgeAssignments").doc(BOB_UID).set({
      userId: BOB_UID,
      assignedBadges: ["coin_seller", "bd"],
      assignedFrames: ["frame_obsidian_gold"],
      updatedAt: pastDate(300),
    })
  );
  await assertSucceeds(
    ceoDb.collection("coinSellerInventoryLedger").doc("csinv_ceo_001").set({
      id: "csinv_ceo_001",
      sellerUid: ALICE_UID,
      direction: "add",
      amount: 250000,
      previousStock: 0,
      newStock: 250000,
      reason: "CEO wholesale stock allocation",
      createdAt: pastDate(300),
    })
  );
  // Ledger entries are strictly immutable even for CEO
  await assertFails(ceoDb.collection("coinSellerInventoryLedger").doc("csinv_ceo_001").delete());
  await assertFails(ceoDb.collection("diamondLedger").doc(txId).delete());
});

test("Immutable admin_audit_logs enforces RBAC, identity integrity, required financial previous/new values, and zero tampering", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const staffUid = "staff_finance_auditor_1";
  const staffDb = testEnv.authenticatedContext(staffUid, { email: "auditor@lala.live", email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const now = pastDate(2000);

  // Seed active staff role with permReports
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("staffRoles").doc(staffUid).set({
      userId: staffUid,
      displayName: "Finance Auditor",
      role: "finance_admin",
      active: true,
      permReports: true,
      permCoinManagement: true,
      coinAdjustLimit: 50000,
      assignedByUid: CEO_UID,
      createdAt: now,
      updatedAt: now,
    });
  });

  const validFinancialAudit = {
    adminUid: CEO_UID,
    adminName: "CEO Boss",
    adminRole: "ceo",
    actionType: "coin_add",
    affectedUserId: ALICE_UID,
    targetResourceId: "chg_abc123",
    financialOperation: true,
    previousValue: "userCoins=5000",
    newValue: "userCoins=15000 (+10000)",
    previousNumericValue: 5000,
    newNumericValue: 15000,
    deltaAmount: 10000,
    currency: "COINS",
    receiptRef: "RC-991122",
    summary: "Added 10000 coins for Alice (Receipt RC-991122)",
    timestamp: now,
    createdAtMillis: Date.now() - 2000,
  };

  // 1. Unauthenticated & normal users cannot write or read admin_audit_logs
  await assertFails(unauthDb.collection("admin_audit_logs").doc("aal_unauth").set(validFinancialAudit));
  await assertFails(unauthDb.collection("admin_audit_logs").get());
  await assertFails(
    aliceDb.collection("admin_audit_logs").doc("aal_alice").set({ ...validFinancialAudit, adminUid: ALICE_UID })
  );
  await assertFails(aliceDb.collection("admin_audit_logs").get());

  // 2. Spoofing another adminUid is rejected even for active staff
  await assertFails(
    staffDb.collection("admin_audit_logs").doc("aal_spoof").set(validFinancialAudit)
  );

  // 3. Financial operation missing previousValue or newValue is rejected
  await assertFails(
    ceoDb.collection("admin_audit_logs").doc("aal_missing_prev").set({
      ...validFinancialAudit,
      previousValue: "",
    })
  );
  await assertFails(
    ceoDb.collection("admin_audit_logs").doc("aal_missing_new").set({
      ...validFinancialAudit,
      newValue: "",
    })
  );

  // 4. Rogue extra fields are rejected by hasOnly whitelist
  await assertFails(
    ceoDb.collection("admin_audit_logs").doc("aal_rogue").set({
      ...validFinancialAudit,
      injectedField: "tamper",
    })
  );

  // 5. CEO & authorized active staff can create valid financial & non-financial audit logs
  await assertSucceeds(
    ceoDb.collection("admin_audit_logs").doc("aal_fin_001").set(validFinancialAudit)
  );
  await assertSucceeds(
    staffDb.collection("admin_audit_logs").doc("aal_nonfin_002").set({
      adminUid: staffUid,
      adminName: "Finance Auditor",
      adminRole: "finance_admin",
      actionType: "user_update",
      affectedUserId: ALICE_UID,
      financialOperation: false,
      previousValue: "status=active",
      newValue: "status=suspended",
      summary: "Suspended Alice account pending review",
      timestamp: pastDate(1500),
      createdAtMillis: Date.now() - 1500,
    })
  );

  // 6. CEO and permReports staff can read/list; normal user cannot get or list
  await assertSucceeds(ceoDb.collection("admin_audit_logs").doc("aal_fin_001").get());
  await assertSucceeds(ceoDb.collection("admin_audit_logs").get());
  await assertSucceeds(staffDb.collection("admin_audit_logs").get());
  await assertFails(aliceDb.collection("admin_audit_logs").doc("aal_fin_001").get());

  // 7. Strictly immutable: update & delete DENIED even for CEO and creator staff
  await assertFails(
    ceoDb.collection("admin_audit_logs").doc("aal_fin_001").update({ summary: "Tampered summary" })
  );
  await assertFails(
    ceoDb.collection("admin_audit_logs").doc("aal_fin_001").delete()
  );
  await assertFails(
    staffDb.collection("admin_audit_logs").doc("aal_nonfin_002").update({ newValue: "status=active" })
  );
  await assertFails(
    staffDb.collection("admin_audit_logs").doc("aal_nonfin_002").delete()
  );
});

test("Custom Virtual Store, PNG/GIF/WebP Frames, Atomic Purchases, CEO Assignments & Gift processedAt Parity", async () => {
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = pastDate(2000);
  const futureExpiry = Date.now() + 7 * 86_400_000;
  const pastExpiry = Date.now() - 60_000;

  const seedUserProfile = async (uid, overrides = {}) => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.firestore().collection("users").doc(uid).set({
        userId: uid,
        lalaId: "100001",
        displayName: "User",
        countryCode: "PK",
        role: "user",
        coinsBalance: 0,
        pointsBalance: 0,
        rewardPointsBalance: 0,
        withdrawalDiamonds: 0,
        pendingWithdrawalDiamonds: 0,
        totalEarnedDiamonds: 0,
        receivedGiftsCount: 0,
        createdAt: now,
        updatedAt: now,
        ...overrides,
      });
    });
  };

  await seedUserProfile(ALICE_UID, { displayName: "Alice", lalaId: "100001", coinsBalance: 5000 });
  await seedUserProfile(BOB_UID, { displayName: "Bob", lalaId: "100002", coinsBalance: 100 });

  // 1. Only CEO can increment virtual_item_counters & create virtual_items
  await assertFails(
    aliceDb.collection("virtual_item_counters").doc("FRAME").set({
      prefix: "FRAME",
      nextSeq: 1,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ceoDb.collection("virtual_item_counters").doc("FRAME").set({
      prefix: "FRAME",
      nextSeq: 1,
      updatedAt: now,
    })
  );

  const validFrameItem = {
    itemId: "FRAME-000001",
    name: "Royal Dragon Gold",
    description: "Transparent PNG luxury avatar frame",
    itemType: "profile_frame",
    category: "profile_frames",
    assetUrl: "https://firebasestorage.googleapis.com/v0/b/lala/o/frame1.png",
    previewUrl: "https://firebasestorage.googleapis.com/v0/b/lala/o/frame1.png",
    fileFormat: "png",
    storagePath: "official/frames/frame1.png",
    displayPositions: ["profile_avatar", "live_room_host"],
    scale: 1.28,
    durationOptions: [
      { optionId: "opt_7d", label: "7 Days", durationDays: 7, priceCoins: 1000, active: true },
      { optionId: "opt_25d", label: "25 Days", durationDays: 25, priceCoins: 2800, active: true },
    ],
    featured: true,
    limitedEdition: false,
    newArrival: true,
    popular: false,
    published: true,
    archived: false,
    purchaseCount: 0,
    createdByUid: CEO_UID,
    createdByName: "CEO",
    createdAtMillis: Date.now() - 2000,
    updatedAtMillis: Date.now() - 2000,
    createdAt: now,
    updatedAt: now,
  };

  await assertFails(aliceDb.collection("virtual_items").doc("FRAME-000001").set(validFrameItem));
  await assertSucceeds(ceoDb.collection("virtual_items").doc("FRAME-000001").set(validFrameItem));
  await assertSucceeds(aliceDb.collection("virtual_items").doc("FRAME-000001").get());

  // 2. Non-atomic / free store purchase exploit is DENIED!
  await assertFails(
    aliceDb.collection("user_virtual_items").doc("PUR-EXPLOIT").set({
      assignmentId: "PUR-EXPLOIT",
      userId: ALICE_UID,
      userLalaId: "100001",
      userName: "Alice",
      itemId: "FRAME-000001",
      itemName: "Royal Dragon Gold",
      itemType: "profile_frame",
      category: "profile_frames",
      assetUrl: validFrameItem.assetUrl,
      previewUrl: validFrameItem.previewUrl,
      fileFormat: "png",
      source: "store_purchase",
      durationLabel: "7 Days",
      durationDays: 7,
      coinsPaid: 1000,
      permanent: false,
      active: true,
      equipped: false,
      revoked: false,
      assignedAtMillis: Date.now() - 1000,
      expiresAtMillis: futureExpiry,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 3. Atomic store purchase (coin deduction + user_virtual_items in same batch/tx) SUCCEEDS!
  const purchaseBatch = aliceDb.batch();
  purchaseBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    coinsBalance: 4000,
    updatedAt: pastDate(1000),
  });
  purchaseBatch.set(aliceDb.collection("user_virtual_items").doc("PUR-VALID01"), {
    assignmentId: "PUR-VALID01",
    userId: ALICE_UID,
    userLalaId: "100001",
    userName: "Alice",
    itemId: "FRAME-000001",
    itemName: "Royal Dragon Gold",
    itemType: "profile_frame",
    category: "profile_frames",
    assetUrl: validFrameItem.assetUrl,
    previewUrl: validFrameItem.previewUrl,
    fileFormat: "png",
    source: "store_purchase",
    durationLabel: "7 Days",
    durationDays: 7,
    coinsPaid: 1000,
    permanent: false,
    active: true,
    equipped: false,
    revoked: false,
    assignedAtMillis: Date.now() - 1000,
    expiresAtMillis: futureExpiry,
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(purchaseBatch.commit());

  // 4. Owner can equip active unexpired item & update user profile frame URL; Bob cannot read/edit Alice's item
  await assertSucceeds(
    aliceDb.collection("user_virtual_items").doc("PUR-VALID01").update({
      equipped: true,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      equippedFrameId: "FRAME-000001",
      equippedFrameUrl: validFrameItem.assetUrl,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(bobDb.collection("user_virtual_items").doc("PUR-VALID01").get());

  // 5. CEO can direct-assign (Admin Grant, 0 coins) an expired test item; owner CANNOT equip an expired item!
  await assertSucceeds(
    ceoDb.collection("user_virtual_items").doc("ASN-EXPIRED1").set({
      assignmentId: "ASN-EXPIRED1",
      userId: BOB_UID,
      userLalaId: "100002",
      userName: "Bob",
      itemId: "FRAME-000001",
      itemName: "Royal Dragon Gold",
      itemType: "profile_frame",
      category: "profile_frames",
      assetUrl: validFrameItem.assetUrl,
      previewUrl: validFrameItem.previewUrl,
      fileFormat: "png",
      source: "admin_grant",
      durationLabel: "1 Day",
      durationDays: 1,
      coinsPaid: 0,
      permanent: false,
      active: true,
      equipped: false,
      revoked: false,
      assignedByUid: CEO_UID,
      assignedByName: "CEO",
      assignedAtMillis: Date.now() - 90_000_000,
      expiresAtMillis: pastExpiry,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("user_virtual_items").doc("ASN-EXPIRED1").update({
      equipped: true,
      updatedAt: pastDate(300),
    })
  );

  // 6. Verify giftDiamondProcessed with processedAt timestamp succeeds (fixes atomic Gift-to-Diamond bug)
  await assertSucceeds(
    aliceDb.collection("giftDiamondProcessed").doc("gtx_parity_001").set({
      txId: "gtx_parity_001",
      hostUid: BOB_UID,
      senderUid: ALICE_UID,
      diamondsAwarded: 700,
      processedAt: now,
    })
  );
});

test("Global CEO Banner Studio ('all' placement, priority, published, audience) & 20-shard analyticsShards security rules", async () => {
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const now = pastDate(2000);

  await assertSucceeds(
    ceoDb.collection("promoBanners").doc("banner_global_001").set({
      title: "LALA Global Gala 2026",
      subtitle: "Live on Every Screen",
      description: "Global CEO promotional banner for Home, Party, and Moments",
      placement: "all",
      placements: ["all", "explore_top", "party_banner", "square_top"],
      actionTarget: "virtual_store",
      startDate: "2026-11-01",
      endDate: "2026-12-31",
      startAtMillis: Date.UTC(2026, 10, 1),
      endAtMillis: Date.UTC(2026, 11, 31, 23, 59, 59),
      active: true,
      published: true,
      priority: 100,
      targetAudience: "all",
      impressions: 0,
      clicks: 0,
      createdByUid: CEO_UID,
      mediaType: "video",
      mediaUrl: "https://storage.googleapis.com/lala-live/official/banners/gala_2026.mp4",
      thumbnailUrl: "https://storage.googleapis.com/lala-live/official/banners/gala_thumb.jpg",
      autoPlay: true,
      promoCategory: "banner",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("promoBanners").where("active", "==", true).get());

  await assertSucceeds(
    aliceDb
      .collection("promoBanners")
      .doc("banner_global_001")
      .collection("analyticsShards")
      .doc("shard_7")
      .set({
        clicks: 1,
        impressions: 1,
        updatedAt: pastDate(500),
      })
  );

  await assertFails(
    aliceDb
      .collection("promoBanners")
      .doc("banner_global_001")
      .collection("analyticsShards")
      .doc("shard_7")
      .set({
        clicks: 1,
        impressions: 1,
        injectedField: "tamper",
        updatedAt: pastDate(500),
      })
  );
  await assertFails(
    aliceDb
      .collection("promoBanners")
      .doc("banner_global_001")
      .collection("analyticsShards")
      .doc("shard_7")
      .get()
  );

  await assertSucceeds(
    ceoDb
      .collection("promoBanners")
      .doc("banner_global_001")
      .collection("analyticsShards")
      .get()
  );
});

test("Complete Coin Economy System: Unlimited CEO Credit, FieldValue.increment Gift & Direct Transfer (Zero PII Read), Lockstep Exchange & Immutable coinEconomyLedger", async () => {
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const charlieUid = "charlie_uid_003";
  const charlieDb = testEnv.authenticatedContext(charlieUid, { email: "charlie@example.com", email_verified: true }).firestore();
  const { createRequire } = require("node:module");
  const rutRequire = createRequire(require.resolve("@firebase/rules-unit-testing"));
  const firebase = rutRequire("firebase/compat/app");
  rutRequire("firebase/compat/firestore");
  const FieldValue = firebase.firestore.FieldValue;
  const now = pastDate(3000);

  // Seed Alice (sender) and Bob (host receiver) via admin bypass
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "100100",
      displayName: "Alice Fan",
      countryCode: "PK",
      role: "user",
      coinsBalance: 50000,
      pointsBalance: 0,
      rewardPointsBalance: 0,
      withdrawalDiamonds: 0,
      pendingWithdrawalDiamonds: 0,
      totalEarnedDiamonds: 0,
      receivedGiftsCount: 0,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      lalaId: "200200",
      displayName: "Bob Host",
      countryCode: "PK",
      role: "host",
      coinsBalance: 1000,
      pointsBalance: 0,
      rewardPointsBalance: 500,
      withdrawalDiamonds: 500,
      pendingWithdrawalDiamonds: 0,
      totalEarnedDiamonds: 500,
      receivedGiftsCount: 0,
      createdAt: now,
      updatedAt: now,
    });
  });

  // 1. CEO can credit unlimited multi-billion coins (5,000,000,000); non-admin Alice CANNOT credit herself or Bob
  await assertSucceeds(
    ceoDb.collection("users").doc(ALICE_UID).update({
      coinsBalance: 5000050000,
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coinsBalance: 9999999999,
      updatedAt: pastDate(1900),
    })
  );

  // 2. Normal user Alice sends gift to Bob using atomic batch + FieldValue.increment (ZERO PII read of Bob!)
  const giftTxId = "gtx_inc_economy_001";
  const giftBatch = aliceDb.batch();
  giftBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    coinsBalance: 5000040000,
    totalGiftedCoins: 10000,
    updatedAt: pastDate(1800),
  });
  giftBatch.update(aliceDb.collection("users").doc(BOB_UID), {
    withdrawalDiamonds: FieldValue.increment(7000),
    rewardPointsBalance: FieldValue.increment(7000),
    totalEarnedDiamonds: FieldValue.increment(7000),
    receivedGiftsCount: FieldValue.increment(1),
    lastGiftDiamondTxId: giftTxId,
    updatedAt: pastDate(1800),
  });
  giftBatch.set(aliceDb.collection("diamondLedger").doc(giftTxId), {
    id: giftTxId,
    giftTxId: giftTxId,
    senderUid: ALICE_UID,
    senderName: "Alice Fan",
    hostUid: BOB_UID,
    hostName: "Bob Host",
    coinsSpent: 10000,
    diamondsAwarded: 7000,
    conversionPercent: 70,
    platformShareCoins: 3000,
    status: "credited",
    createdAt: pastDate(1800),
  });
  giftBatch.set(aliceDb.collection("coinEconomyLedger").doc(giftTxId), {
    id: giftTxId,
    txId: giftTxId,
    senderUid: ALICE_UID,
    senderName: "Alice Fan",
    receiverUid: BOB_UID,
    receiverName: "Bob Host",
    transactionType: "live_gift",
    coinAmount: 10000,
    diamondAmount: 7000,
    platformShareCoins: 3000,
    agencyCommissionCoins: 0,
    previousBalance: 5000050000,
    newBalance: 5000040000,
    currency: "MIXED",
    status: "completed",
    note: "Live gift test",
    createdAtMillis: Date.now() - 1800,
    createdAt: pastDate(1800),
  });
  await assertSucceeds(giftBatch.commit());

  // 3. Forged gift diamond credit WITHOUT debiting Alice's coins MUST FAIL
  const forgedGiftBatch = aliceDb.batch();
  forgedGiftBatch.update(aliceDb.collection("users").doc(BOB_UID), {
    withdrawalDiamonds: FieldValue.increment(7000),
    rewardPointsBalance: FieldValue.increment(7000),
    totalEarnedDiamonds: FieldValue.increment(7000),
    receivedGiftsCount: FieldValue.increment(1),
    lastGiftDiamondTxId: "gtx_forged_002",
    updatedAt: pastDate(1700),
  });
  forgedGiftBatch.set(aliceDb.collection("diamondLedger").doc("gtx_forged_002"), {
    id: "gtx_forged_002",
    giftTxId: "gtx_forged_002",
    senderUid: ALICE_UID,
    hostUid: BOB_UID,
    coinsSpent: 10000,
    diamondsAwarded: 7000,
    status: "credited",
    createdAt: pastDate(1700),
  });
  await assertFails(forgedGiftBatch.commit());

  // 4. Direct User-to-User Coin Transfer (70/30 split) using FieldValue.increment succeeds atomically
  const dctTxId = "dct_inc_economy_001";
  const dctBatch = aliceDb.batch();
  dctBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    coinsBalance: 5000030000,
    updatedAt: pastDate(1600),
  });
  dctBatch.update(aliceDb.collection("users").doc(BOB_UID), {
    withdrawalDiamonds: FieldValue.increment(7000),
    rewardPointsBalance: FieldValue.increment(7000),
    totalEarnedDiamonds: FieldValue.increment(7000),
    lastDirectCoinTxId: dctTxId,
    updatedAt: pastDate(1600),
  });
  dctBatch.set(aliceDb.collection("directCoinTransfers").doc(dctTxId), {
    id: dctTxId,
    senderUid: ALICE_UID,
    senderName: "Alice Fan",
    receiverUid: BOB_UID,
    receiverName: "Bob Host",
    coinsSent: 10000,
    receiverWithdrawalPoints: 7000,
    platformShareCoins: 3000,
    receiverPercent: 70,
    platformPercent: 30,
    status: "completed",
    createdAt: pastDate(1600),
  });
  dctBatch.set(aliceDb.collection("coinEconomyLedger").doc(dctTxId), {
    id: dctTxId,
    txId: dctTxId,
    senderUid: ALICE_UID,
    senderName: "Alice Fan",
    receiverUid: BOB_UID,
    receiverName: "Bob Host",
    transactionType: "user_transfer",
    coinAmount: 10000,
    diamondAmount: 7000,
    platformShareCoins: 3000,
    previousBalance: 5000040000,
    newBalance: 5000030000,
    currency: "MIXED",
    status: "completed",
    note: "Direct coin transfer 70/30",
    createdAtMillis: Date.now() - 1600,
    createdAt: pastDate(1600),
  });
  await assertSucceeds(dctBatch.commit());

  // 5. Bob exchanges 5,000 Withdrawal Diamonds -> 5,000 Coins in lockstep (allowed); minting extra coins FAILS
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).update({
      coinsBalance: 6000,
      withdrawalDiamonds: 9500,
      rewardPointsBalance: 9500,
      updatedAt: pastDate(1400),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      coinsBalance: 20000, // Minted +14,000 coins while only debiting 1,000 diamonds -> BLOCKED
      withdrawalDiamonds: 8500,
      rewardPointsBalance: 8500,
      updatedAt: pastDate(1300),
    })
  );

  // 6. Immutable coinEconomyLedger security: participants & CEO can read; third-party Charlie blocked; update/delete ALWAYS DENIED even for CEO
  await assertSucceeds(aliceDb.collection("coinEconomyLedger").doc(giftTxId).get());
  await assertSucceeds(bobDb.collection("coinEconomyLedger").doc(giftTxId).get());
  await assertSucceeds(ceoDb.collection("coinEconomyLedger").doc(giftTxId).get());
  await assertFails(charlieDb.collection("coinEconomyLedger").doc(giftTxId).get());
  await assertFails(
    ceoDb.collection("coinEconomyLedger").doc(giftTxId).update({
      coinAmount: 0,
      status: "rejected",
    })
  );
  await assertFails(ceoDb.collection("coinEconomyLedger").doc(giftTxId).delete());
});

test("18-seat Party Live Room, Kick Out from Room (kickedUids), Audio/Quality settings & Seat #18", async () => {
  const hostDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const guestDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const modUid = "mod_party_uid";
  const modDb = testEnv.authenticatedContext(modUid, { email: "mod@example.com", email_verified: true }).firestore();
  const now = pastDate(3000);

  await assertSucceeds(
    hostDb.collection("liveRooms").doc("party_18_room").set({
      hostUid: ALICE_UID,
      hostName: "Alice Host",
      hostLalaId: "888818",
      hostCountry: "Pakistan",
      title: "18-Seat Royal Voice Party",
      category: "Music",
      language: "Urdu",
      roomType: "voice_party",
      seatCount: 18,
      privateRoom: false,
      status: "live",
      pkActive: false,
      viewerCount: 1,
      pointsEarned: 0,
      durationSeconds: 0,
      newFollowers: 0,
      moderatorUids: [modUid],
      kickedUids: [],
      streamQuality: "HD 720p",
      audioPreset: "Studio Warm",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    hostDb.collection("liveRooms").doc("party_26_invalid").set({
      hostUid: ALICE_UID,
      hostName: "Alice Host",
      hostLalaId: "888818",
      hostCountry: "Pakistan",
      title: "Invalid 26-Seat Party",
      category: "Music",
      language: "Urdu",
      roomType: "voice_party",
      seatCount: 26,
      privateRoom: false,
      status: "live",
      pkActive: false,
      viewerCount: 1,
      pointsEarned: 0,
      durationSeconds: 0,
      newFollowers: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    hostDb.collection("liveRooms").doc("party_18_room").collection("seats").doc("seat_18").set({
      roomId: "party_18_room",
      hostUid: ALICE_UID,
      seatNumber: 18,
      occupantUid: BOB_UID,
      occupantName: "Bob Guest",
      muted: false,
      locked: false,
      updatedAt: pastDate(2500),
    })
  );
  await assertFails(
    hostDb.collection("liveRooms").doc("party_18_room").collection("seats").doc("seat_26").set({
      roomId: "party_18_room",
      hostUid: ALICE_UID,
      seatNumber: 26,
      muted: false,
      locked: false,
      updatedAt: pastDate(2500),
    })
  );

  await assertSucceeds(
    guestDb.collection("activeSeatLocks").doc(BOB_UID).set({
      userId: BOB_UID,
      userName: "Bob Guest",
      roomId: "party_18_room",
      roomTitle: "18-Seat Royal Voice Party",
      seatId: "seat_18",
      seatNumber: 18,
      sessionId: "sess_18",
      backgrounded: false,
      leaseExpiresAtMillis: Date.now() + 60000,
      lastHeartbeatMillis: Date.now(),
      updatedAt: pastDate(2200),
    })
  );

  await assertFails(
    guestDb.collection("liveRooms").doc("party_18_room").update({
      kickedUids: [modUid],
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    guestDb.collection("liveRooms").doc("party_18_room").update({
      streamQuality: "Full HD 1080p",
      updatedAt: pastDate(2000),
    })
  );

  await assertSucceeds(
    modDb.collection("liveRooms").doc("party_18_room").update({
      kickedUids: [BOB_UID],
      updatedAt: pastDate(1800),
    })
  );
  await assertSucceeds(modDb.collection("activeSeatLocks").doc(BOB_UID).delete());

  await assertSucceeds(
    hostDb.collection("liveRooms").doc("party_18_room").update({
      streamQuality: "Full HD 1080p",
      audioPreset: "Concert",
      updatedAt: pastDate(1500),
    })
  );
});

test("Zero-Trust Banned User Lockout & CEO Virtual Store GIFT/BAG/UNIQUE_ID types", async () => {
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const bannedUid = "banned_user_uid";
  const bannedDb = testEnv.authenticatedContext(bannedUid, { email: "banned@example.com", email_verified: true }).firestore();
  const now = pastDate(3000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(bannedUid).set({
      userId: bannedUid,
      lalaId: "990011",
      displayName: "Restricted User",
      email: "banned@example.com",
      role: "user",
      accountStatus: "banned",
      coinsBalance: 5000,
      rewardPointsBalance: 0,
      vipTier: 0,
      userLevel: 1,
      createdAt: now,
      updatedAt: now,
    });
  });

  await assertSucceeds(bannedDb.collection("users").doc(bannedUid).get());

  await assertFails(
    bannedDb.collection("liveRooms").doc("banned_room").set({
      hostUid: bannedUid,
      hostName: "Restricted User",
      hostLalaId: "990011",
      hostCountry: "Pakistan",
      title: "Should Fail",
      category: "Chatting",
      language: "English",
      roomType: "voice_party",
      seatCount: 6,
      privateRoom: false,
      status: "live",
      pkActive: false,
      viewerCount: 1,
      pointsEarned: 0,
      durationSeconds: 0,
      newFollowers: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bannedDb.collection("users").doc(bannedUid).update({
      displayName: "Bypass Attempt",
      updatedAt: pastDate(1000),
    })
  );

  for (const [itemId, itemType, category] of [
    ["GIFT-000001", "gift", "gifts"],
    ["BAG-000001", "bag", "bags"],
    ["UID-000001", "unique_id", "unique_ids"],
  ]) {
    await assertSucceeds(
      ceoDb.collection("virtual_items").doc(itemId).set({
        itemId,
        name: `Royal ${itemType}`,
        description: "CEO Luxury item",
        itemType,
        category,
        assetUrl: "https://example.com/item.png",
        previewUrl: "https://example.com/item.png",
        fileFormat: "png",
        published: true,
        archived: false,
        durationOptions: [{ optionId: "opt_7d", label: "7 Days", durationDays: 7, priceCoins: 1000, active: true }],
        createdAt: now,
        updatedAt: now,
      })
    );
  }

  await assertSucceeds(
    ceoDb.collection("users").doc(bannedUid).update({
      accountStatus: "active",
      updatedAt: pastDate(900),
    })
  );
  await assertSucceeds(
    bannedDb.collection("liveRooms").doc("unbanned_room").set({
      hostUid: bannedUid,
      hostName: "Restricted User",
      hostLalaId: "990011",
      hostCountry: "Pakistan",
      title: "Back Online!",
      category: "Chatting",
      language: "English",
      roomType: "voice_party",
      seatCount: 6,
      privateRoom: false,
      status: "live",
      pkActive: false,
      viewerCount: 1,
      pointsEarned: 0,
      durationSeconds: 0,
      newFollowers: 0,
      createdAt: pastDate(800),
      updatedAt: pastDate(800),
    })
  );
});

test("Face Verification & Identity Protection: anti-tamper Blue Tick, encrypted templates, CEO-only approvals & immutable logs", async () => {
  const now = pastDate(5000);
  const sampleVector = [
    0.42, 0.18, 0.18, 0.31, 0.24, 0.15, 0.34, 0.21,
    0.26, 0.11, 0.72, 0.78, 0.44, 0.46, 0.29, 0.52,
  ];
  const sampleHash = "a".repeat(64);

  const aliceUid = "fv_alice_uid";
  const bobUid = "fv_bob_uid";
  const staffUid = "fv_staff_uid";

  const aliceDb = testEnv.authenticatedContext(aliceUid, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(bobUid, { email: "bob@example.com", email_verified: true }).firestore();
  const staffDb = testEnv.authenticatedContext(staffUid, { email: "staff@example.com", email_verified: true }).firestore();
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();

  // Seed active staff admin with user management permission (still MUST NOT approve face verification or toggle Blue Tick)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("staffRoles").doc(staffUid).set({
      userId: staffUid,
      role: "main_admin",
      active: true,
      permUserManagement: true,
      permModeration: true,
      createdAt: now,
      updatedAt: now,
    });
    await adminDb.collection("users").doc(aliceUid).set({
      userId: aliceUid,
      lalaId: "77001122",
      displayName: "Alice Creator",
      countryCode: "US",
      role: "user",
      accountStatus: "active",
      faceVerificationStatus: "pending_verification",
      blueTickVerified: false,
      faceRegistrationBlocked: false,
      createdAt: now,
      updatedAt: now,
    });
    await adminDb.collection("publicProfiles").doc(aliceUid).set({
      userId: aliceUid,
      lalaId: "77001122",
      displayName: "Alice Creator",
      faceVerificationStatus: "pending_verification",
      blueTickVerified: false,
      online: true,
      updatedAt: now,
    });
  });

  // 1. User CANNOT create a profile with pre-enabled Blue Tick or Face Verified status
  await assertFails(
    bobDb.collection("users").doc(bobUid).set({
      userId: bobUid,
      lalaId: "77009988",
      displayName: "Bob Spoofer",
      countryCode: "US",
      role: "user",
      accountStatus: "active",
      faceVerificationStatus: "verified",
      blueTickVerified: true,
      createdAt: pastDate(4000),
      updatedAt: pastDate(4000),
    })
  );

  // 2. User CANNOT manually self-enable Blue Tick on users/{uid} or publicProfiles/{uid}
  await assertFails(
    aliceDb.collection("users").doc(aliceUid).update({
      blueTickVerified: true,
      faceVerificationStatus: "verified",
      updatedAt: pastDate(3500),
    })
  );
  await assertFails(
    aliceDb.collection("publicProfiles").doc(aliceUid).update({
      blueTickVerified: true,
      faceVerificationStatus: "verified",
      updatedAt: pastDate(3500),
    })
  );

  // 3. Ordinary staff admin CANNOT enable Blue Tick on users/{uid} or publicProfiles/{uid}
  await assertFails(
    staffDb.collection("users").doc(aliceUid).update({
      blueTickVerified: true,
      faceVerificationStatus: "verified",
      updatedAt: pastDate(3400),
    })
  );
  await assertFails(
    staffDb.collection("publicProfiles").doc(aliceUid).update({
      blueTickVerified: true,
      faceVerificationStatus: "verified",
      updatedAt: pastDate(3400),
    })
  );

  // 4. Clean first-time atomic Face Verification activates Face Verified + Blue Tick
  const firstReqId = "fvr_alice_initial_01";
  const firstBatch = aliceDb.batch();
  firstBatch.set(aliceDb.collection("faceBiometricTemplates").doc(aliceUid), {
    templateId: aliceUid,
    ownerUid: aliceUid,
    ownerLalaId: "77001122",
    ownerName: "Alice Creator",
    encryptedDescriptorBase64: "ZW5jcnlwdGVkX2Flc18yNTZfZ2NtX3BheWxvYWQ=",
    descriptorIvBase64: "MTIzNDU2Nzg5MDEy",
    perceptualSignatureHash: sampleHash,
    featureVectorSummary: sampleVector,
    active: true,
    lockedByCeo: false,
    createdAt: pastDate(3000),
    updatedAt: pastDate(3000),
  });
  firstBatch.set(aliceDb.collection("faceBiometricIndex").doc(aliceUid), {
    ownerUid: aliceUid,
    ownerLalaId: "77001122",
    ownerName: "Alice Creator",
    perceptualSignatureHash: sampleHash,
    featureVectorSummary: sampleVector,
    active: true,
    updatedAt: pastDate(3000),
  });
  firstBatch.set(aliceDb.collection("faceVerificationRequests").doc(firstReqId), {
    requestId: firstReqId,
    userId: aliceUid,
    userLalaId: "77001122",
    userName: "Alice Creator",
    userEmail: "alice@example.com",
    userRole: "user",
    requestType: "initial_registration",
    status: "verified",
    profilePhotoUrl: "https://example.com/alice_profile.jpg",
    liveScanUrl: "https://example.com/alice_live.jpg",
    matchScore: 0.94,
    livenessScore: 0.96,
    antiSpoofPassed: true,
    biometricTemplateHash: sampleHash,
    encryptedDescriptorBase64: "ZW5jcnlwdGVkX2Flc18yNTZfZ2NtX3BheWxvYWQ=",
    descriptorIvBase64: "MTIzNDU2Nzg5MDEy",
    featureVectorSummary: sampleVector,
    permanentlyBlocked: false,
    createdAt: pastDate(3000),
    updatedAt: pastDate(3000),
  });
  firstBatch.update(aliceDb.collection("users").doc(aliceUid), {
    faceVerificationStatus: "verified",
    blueTickVerified: true,
    faceVerifiedAtMillis: Date.now() - 3000,
    faceTemplateId: aliceUid,
    updatedAt: pastDate(3000),
  });
  firstBatch.set(
    aliceDb.collection("publicProfiles").doc(aliceUid),
    {
      userId: aliceUid,
      lalaId: "77001122",
      displayName: "Alice Creator",
      faceVerificationStatus: "verified",
      blueTickVerified: true,
      updatedAt: pastDate(3000),
    },
    { merge: true }
  );
  await assertSucceeds(firstBatch.commit());

  // 5. Encrypted biometric template is strictly private (other users & ordinary staff DENIED; owner & CEO ALLOWED)
  await assertFails(bobDb.collection("faceBiometricTemplates").doc(aliceUid).get());
  await assertFails(staffDb.collection("faceBiometricTemplates").doc(aliceUid).get());
  await assertSucceeds(aliceDb.collection("faceBiometricTemplates").doc(aliceUid).get());
  await assertSucceeds(ceoDb.collection("faceBiometricTemplates").doc(aliceUid).get());

  // 6. Owner CANNOT overwrite/replace or delete their own registered biometric template without CEO
  await assertFails(
    aliceDb.collection("faceBiometricTemplates").doc(aliceUid).update({
      perceptualSignatureHash: "b".repeat(64),
      updatedAt: pastDate(2500),
    })
  );
  await assertFails(aliceDb.collection("faceBiometricTemplates").doc(aliceUid).delete());

  // 7. Face replacement request requires CEO approval; ordinary staff & requester CANNOT self-approve
  const replReqId = "fvr_alice_replace_02";
  await assertSucceeds(
    aliceDb.collection("faceVerificationRequests").doc(replReqId).set({
      requestId: replReqId,
      userId: aliceUid,
      userLalaId: "77001122",
      userName: "Alice Creator",
      userEmail: "alice@example.com",
      userRole: "user",
      requestType: "face_replacement",
      status: "ceo_approval_required",
      profilePhotoUrl: "https://example.com/alice_new.jpg",
      liveScanUrl: "https://example.com/alice_new_live.jpg",
      matchScore: 0.91,
      livenessScore: 0.93,
      antiSpoofPassed: true,
      biometricTemplateHash: "b".repeat(64),
      encryptedDescriptorBase64: "bmV3X2VuY3J5cHRlZF9wYXlsb2FkX2Flc19nY20=",
      descriptorIvBase64: "OTg3NjU0MzIxMDEy",
      featureVectorSummary: sampleVector,
      reason: "Updated appearance after glasses removal",
      permanentlyBlocked: false,
      createdAt: pastDate(2000),
      updatedAt: pastDate(2000),
    })
  );
  await assertFails(
    aliceDb.collection("faceVerificationRequests").doc(replReqId).update({
      status: "verified",
      updatedAt: pastDate(1800),
    })
  );
  await assertFails(
    staffDb.collection("faceVerificationRequests").doc(replReqId).update({
      status: "verified",
      ceoDecisionNote: "Unauthorized staff approval",
      updatedAt: pastDate(1800),
    })
  );

  // 8. CEO CAN approve replacement, replace template, and write immutable faceVerificationLogs
  await assertSucceeds(
    ceoDb.collection("faceVerificationRequests").doc(replReqId).update({
      status: "verified",
      ceoDecisionByUid: CEO_UID,
      ceoDecisionNote: "Approved by CEO",
      reviewedAtMillis: Date.now() - 1500,
      updatedAt: pastDate(1500),
    })
  );
  await assertSucceeds(
    ceoDb.collection("faceBiometricTemplates").doc(aliceUid).update({
      perceptualSignatureHash: "b".repeat(64),
      lockedByCeo: true,
      updatedAt: pastDate(1500),
    })
  );

  const logId = "fvl_ceo_audit_01";
  await assertSucceeds(
    ceoDb.collection("faceVerificationLogs").doc(logId).set({
      logId: logId,
      targetUid: aliceUid,
      targetLalaId: "77001122",
      targetName: "Alice Creator",
      actorUid: CEO_UID,
      actorRole: "ceo",
      action: "ceo_approved",
      statusAfter: "verified",
      requestId: replReqId,
      details: "CEO approved replacement request.",
      createdAt: pastDate(1400),
    })
  );

  // Immutable audit log: NO ONE (not even CEO) can edit or delete faceVerificationLogs, and non-CEO cannot read
  await assertFails(aliceDb.collection("faceVerificationLogs").doc(logId).get());
  await assertFails(staffDb.collection("faceVerificationLogs").doc(logId).get());
  await assertSucceeds(ceoDb.collection("faceVerificationLogs").doc(logId).get());
  await assertFails(
    ceoDb.collection("faceVerificationLogs").doc(logId).update({ details: "tampered" })
  );
  await assertFails(ceoDb.collection("faceVerificationLogs").doc(logId).delete());
});

test("Phase 1 FCM tokens (/users/{userId}/fcmTokens/{deviceId}): strict owner isolation, validation, and cleanup", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const now = pastDate(2000);
  const deviceId = "and_device_0123456789abcdef";
  const validTokenDoc = {
    userId: ALICE_UID,
    deviceId,
    token: "fcm_token_real_android_registration_value_1234567890",
    platform: "android",
    appVersion: "1.0.0",
    sdkInt: 34,
    notificationsEnabled: true,
    active: true,
    createdAt: now,
    updatedAt: now,
  };

  // Unauthenticated access denied
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("fcmTokens").doc(deviceId).set(validTokenDoc)
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("fcmTokens").get()
  );

  // Owner registers device token (matches FcmTokenRepository.syncCurrentDeviceToken payload)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("fcmTokens").doc(deviceId).set(validTokenDoc)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("fcmTokens").doc(deviceId).get()
  );

  // Cross-user read/write/delete strictly denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("fcmTokens").doc(deviceId).get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("fcmTokens").doc(deviceId).set({
      ...validTokenDoc,
      token: "hijacked_token_string_12345678901234567890",
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("fcmTokens").doc(deviceId).delete()
  );

  // Invalid token (too short) and ghost field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("fcmTokens").doc("and_bad_short").set({
      ...validTokenDoc,
      deviceId: "and_bad_short",
      token: "short",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("fcmTokens").doc("and_bad_ghost").set({
      ...validTokenDoc,
      deviceId: "and_bad_ghost",
      ghostField: true,
    })
  );

  // CEO can inspect token registry; owner can unregister on sign-out
  await assertSucceeds(
    ceoDb.collection("users").doc(ALICE_UID).collection("fcmTokens").doc(deviceId).get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("fcmTokens").doc(deviceId).delete()
  );
});

test("Phase 2 Advanced Chat: voice notes (audioDurationSec), video/image media, typing indicator, and sent->delivered->read receipts", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const charlieDb = testEnv.authenticatedContext("charlie_uid_003").firestore();
  const now = pastDate(5000);
  const convId = "conv_phase2_chat_01";

  // 1. Alice starts conversation with Bob
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      participantUids: [ALICE_UID, BOB_UID],
      peerName: "Bob",
      peerLalaId: "112233",
      isGroup: false,
      lastMessage: "🎙️ Voice note (0:18)",
      typingUids: [],
      lastSenderUid: ALICE_UID,
      lastReadBy: [ALICE_UID],
      createdAt: now,
      updatedAt: now,
    })
  );

  // 2. Alice sends a real voice note message with audioDurationSec and initial deliveryStatus="sent"
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_voice_1").set({
      convId,
      participantUids: [ALICE_UID, BOB_UID],
      senderUid: ALICE_UID,
      senderName: "Alice",
      text: "🎙️ Voice note (0:18)",
      msgType: "voice",
      mediaUri: "https://firebasestorage.googleapis.com/v0/b/lala/o/chats%2Fconv_phase2_chat_01%2Fvoice_1.m4a",
      audioDurationSec: 18,
      deliveryStatus: "sent",
      createdAt: pastDate(4000),
    })
  );

  // 3. Invalid audioDurationSec (> 600s) and invalid deliveryStatus rejected
  await assertFails(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_voice_bad").set({
      convId,
      participantUids: [ALICE_UID, BOB_UID],
      senderUid: ALICE_UID,
      senderName: "Alice",
      text: "Too long",
      msgType: "voice",
      audioDurationSec: 999,
      deliveryStatus: "sent",
      createdAt: pastDate(3500),
    })
  );

  // 4. Bob updates typingUids on conversation, marks message delivered -> read, and updates lastReadBy
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).update({
      typingUids: [BOB_UID],
      updatedAt: pastDate(3000),
    })
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_voice_1").update({
      deliveryStatus: "delivered",
    })
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_voice_1").update({
      deliveryStatus: "read",
    })
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).update({
      typingUids: [],
      lastReadBy: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(2000),
    })
  );

  // 5. Bob CANNOT tamper with Alice's message text or audioDurationSec
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_voice_1").update({
      text: "Edited by peer",
    })
  );
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_voice_1").update({
      audioDurationSec: 1,
    })
  );

  // 6. Outsider Charlie cannot read or update deliveryStatus
  await assertFails(
    charlieDb.collection("conversations").doc(convId).collection("messages").doc("msg_voice_1").get()
  );
  await assertFails(
    charlieDb.collection("conversations").doc(convId).collection("messages").doc("msg_voice_1").update({
      deliveryStatus: "read",
    })
  );
});

test("Phase 3: audio room seat invitations (up to seat 25), re-invites, micRequests & 4-person video call seat locks", async () => {
  const CHARLIE_UID = "charlie_uid_003";

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();

  const partyRoomId = "room_phase3_party_25";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("liveRooms").doc(partyRoomId).set({
      hostUid: ALICE_UID,
      hostName: "Host Alice",
      hostLalaId: "100001",
      hostCountry: "Global",
      title: "25-Seat Party Room",
      roomType: "voice_party",
      category: "Party",
      language: "English",
      country: "Global",
      status: "live",
      privateRoom: false,
      seatCount: 25,
      viewerCount: 2,
      pointsEarned: 0,
      pkActive: false,
      durationSeconds: 0,
      newFollowers: 0,
      micRequests: [],
      createdAt: pastDate(10000),
      updatedAt: pastDate(10000),
    });
    await db.collection("liveRooms").doc(partyRoomId).collection("seats").doc("seat_20").set({
      roomId: partyRoomId,
      hostUid: ALICE_UID,
      seatNumber: 20,
      giftTotal: 0,
      videoEnabled: false,
      muted: false,
      locked: false,
      updatedAt: pastDate(9000),
    });
  });

  // 1. Host sends seat invitation on seat #20 (previously blocked by <= 16)
  await assertSucceeds(
    aliceDb.collection("liveRooms").doc(partyRoomId).collection("seatInvitations").doc("inv_bob_20_111111").set({
      roomId: partyRoomId,
      roomTitle: "25-Seat Party Room",
      hostUid: ALICE_UID,
      hostName: "Host Alice",
      targetUid: BOB_UID,
      targetName: "Guest Bob",
      seatId: "seat_20",
      seatNumber: 20,
      status: "pending",
      createdAt: pastDate(8000),
      updatedAt: pastDate(8000),
    })
  );

  // 2. Non-host Charlie CANNOT create a seat invitation
  await assertFails(
    charlieDb.collection("liveRooms").doc(partyRoomId).collection("seatInvitations").doc("inv_charlie_spoof").set({
      roomId: partyRoomId,
      roomTitle: "25-Seat Party Room",
      hostUid: CHARLIE_UID,
      hostName: "Viewer Charlie",
      targetUid: BOB_UID,
      targetName: "Guest Bob",
      seatId: "seat_20",
      seatNumber: 20,
      status: "pending",
      createdAt: pastDate(7500),
      updatedAt: pastDate(7500),
    })
  );

  // 3. Bob declines first invite, then Host re-invites with a fresh unique ID and Bob accepts
  await assertSucceeds(
    bobDb.collection("liveRooms").doc(partyRoomId).collection("seatInvitations").doc("inv_bob_20_111111").update({
      status: "declined",
      updatedAt: pastDate(7000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("liveRooms").doc(partyRoomId).collection("seatInvitations").doc("inv_bob_20_222222").set({
      roomId: partyRoomId,
      roomTitle: "25-Seat Party Room",
      hostUid: ALICE_UID,
      hostName: "Host Alice",
      targetUid: BOB_UID,
      targetName: "Guest Bob",
      seatId: "seat_20",
      seatNumber: 20,
      status: "pending",
      createdAt: pastDate(6500),
      updatedAt: pastDate(6500),
    })
  );
  await assertSucceeds(
    bobDb.collection("liveRooms").doc(partyRoomId).collection("seatInvitations").doc("inv_bob_20_222222").update({
      status: "accepted",
      updatedAt: pastDate(6000),
    })
  );

  // 4. Bob acquires seat #20 and activeSeatLock (previously blocked by <= 18)
  await assertSucceeds(
    bobDb.collection("activeSeatLocks").doc(BOB_UID).set({
      userId: BOB_UID,
      userName: "Guest Bob",
      roomId: partyRoomId,
      roomTitle: "25-Seat Party Room",
      seatId: "seat_20",
      seatNumber: 20,
      sessionId: "sess_bob_1",
      backgrounded: false,
      leaseExpiresAtMillis: Date.now() + 45000,
      lastHeartbeatMillis: Date.now(),
      updatedAt: pastDate(5500),
    })
  );

  // 5. Viewer Charlie submits formatted mic request ("uid:name") and Host approves & writes activeSeatLock for Charlie
  await assertSucceeds(
    charlieDb.collection("liveRooms").doc(partyRoomId).update({
      micRequests: [`${CHARLIE_UID}:Viewer Charlie`],
      updatedAt: pastDate(5000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("activeSeatLocks").doc(CHARLIE_UID).set({
      userId: CHARLIE_UID,
      userName: "Viewer Charlie",
      roomId: partyRoomId,
      roomTitle: "25-Seat Party Room",
      seatId: "seat_2",
      seatNumber: 2,
      sessionId: "sess_host_assign",
      backgrounded: false,
      leaseExpiresAtMillis: Date.now() + 45000,
      lastHeartbeatMillis: Date.now(),
      updatedAt: pastDate(4500),
    })
  );

  // 6. Host removes Bob from seat by deleting Bob's activeSeatLock
  await assertSucceeds(
    aliceDb.collection("activeSeatLocks").doc(BOB_UID).delete()
  );
});

test("Phase 4: Atomic gift economy enforces catalog prices, 70/30 split, platform commission, idempotency, and zero negative balance", async () => {
  const assert = require("node:assert/strict");
  const { createRequire } = require("node:module");
  const rutRequire = createRequire(require.resolve("@firebase/rules-unit-testing"));
  const firebase = rutRequire("firebase/compat/app");
  rutRequire("firebase/compat/firestore");
  const FieldValue = firebase.firestore.FieldValue;
  const seedTs = pastDate(60000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "200401",
      displayName: "Sender Alice",
      countryCode: "US",
      role: "user",
      coinsBalance: 1000,
      pointsBalance: 0,
      rewardPointsBalance: 0,
      withdrawalDiamonds: 0,
      pendingWithdrawalDiamonds: 0,
      totalEarnedDiamonds: 0,
      receivedGiftsCount: 0,
      createdAt: seedTs,
      updatedAt: seedTs,
    });
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      lalaId: "200402",
      displayName: "Host Bob",
      countryCode: "US",
      role: "user",
      coinsBalance: 0,
      pointsBalance: 0,
      rewardPointsBalance: 0,
      withdrawalDiamonds: 0,
      pendingWithdrawalDiamonds: 0,
      totalEarnedDiamonds: 0,
      receivedGiftsCount: 0,
      createdAt: seedTs,
      updatedAt: seedTs,
    });
    await db.collection("giftCatalog").doc("gc_hot_rose").set({
      name: "Red Rose",
      category: "Hot",
      coinCost: 100,
      emoji: "🌹",
      effectLabel: "Petal Sparkle",
      enabled: true,
      updatedAt: seedTs,
    });
    await db.collection("giftCatalog").doc("gc_disabled_test").set({
      name: "Disabled Gift",
      category: "Hot",
      coinCost: 50,
      emoji: "🚫",
      effectLabel: "Disabled",
      enabled: false,
      updatedAt: seedTs,
    });
    await db.collection("liveRooms").doc("phase4_room_1").set({
      hostUid: BOB_UID,
      hostName: "Host Bob",
      title: "Phase 4 Live Room",
      category: "Live",
      roomType: "video_live",
      status: "live",
      viewerCount: 2,
      seatCount: 4,
      pointsEarned: 0,
      popularityScore: 0,
      wishProgress: 0,
      wishTarget: 100,
      pkActive: false,
      pkScoreHost: 0,
      pkScoreOpponent: 0,
      createdAt: seedTs,
      updatedAt: pastDate(5000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  // Helper: execute the exact atomic transaction shape used by SocialEconomyRepository.sendGiftWithEconomy
  async function executeAtomicGift({
    txId,
    giftId = "gc_hot_rose",
    quantity = 2,
    coinsSpent = 200,
    diamondsAwarded = 140,
    platformShareCoins = 60,
    senderAfter = 800,
    totalGiftedAfter = 200,
    receiverPct = 70,
    receiverUid = BOB_UID,
  }) {
    const batch = aliceDb.batch();
    const nowTs = pastDate(2000);
    batch.update(aliceDb.collection("users").doc(ALICE_UID), {
      coinsBalance: senderAfter,
      totalGiftedCoins: totalGiftedAfter,
      userLevel: 1,
      wealthLevel: 1,
      updatedAt: nowTs,
    });
    batch.update(aliceDb.collection("users").doc(receiverUid), {
      withdrawalDiamonds: FieldValue.increment(diamondsAwarded),
      rewardPointsBalance: FieldValue.increment(diamondsAwarded),
      totalEarnedDiamonds: FieldValue.increment(diamondsAwarded),
      receivedGiftsCount: FieldValue.increment(quantity),
      charmLevel: 1,
      lastGiftDiamondTxId: txId,
      updatedAt: nowTs,
    });
    batch.set(aliceDb.collection("diamondLedger").doc(txId), {
      id: txId,
      giftTxId: txId,
      hostUid: receiverUid,
      hostName: "Host Bob",
      senderUid: ALICE_UID,
      senderName: "Sender Alice",
      roomId: "phase4_room_1",
      giftId,
      giftName: "Red Rose",
      giftEmoji: "🌹",
      quantity,
      coinsSpent,
      diamondsAwarded,
      platformShareCoins,
      conversionPercent: receiverPct,
      previousDiamonds: 0,
      newDiamonds: diamondsAwarded,
      sourceType: "live_gift",
      status: "credited",
      createdAtMillis: Date.now(),
      createdAt: nowTs,
    });
    batch.set(aliceDb.collection("giftDiamondProcessed").doc(txId), {
      txId,
      hostUid: receiverUid,
      senderUid: ALICE_UID,
      sourceType: "live_gift",
      diamondsAwarded,
      platformShareCoins,
      processedAt: nowTs,
    });
    batch.set(aliceDb.collection("giftTransactions").doc(txId), {
      senderUid: ALICE_UID,
      senderName: "Sender Alice",
      receiverUid,
      receiverName: "Host Bob",
      roomId: "phase4_room_1",
      sourceType: "live_gift",
      giftId,
      giftName: "Red Rose",
      giftCategory: "Hot",
      giftEmoji: "🌹",
      quantity,
      coinsSpent,
      receiverRewardPoints: diamondsAwarded,
      platformShareCoins,
      agencyUid: "",
      agencyName: "",
      agencyCommissionRate: 0,
      agencyCommissionPoints: 0,
      createdAt: nowTs,
    });
    batch.set(aliceDb.collection("users").doc(ALICE_UID).collection("walletTransactions").doc(`wt_${txId}`), {
      userId: ALICE_UID,
      type: "gift_sent",
      direction: "expense",
      title: `Sent Red Rose x${quantity} to Host Bob`,
      accountType: "Coins account",
      targetId: receiverUid,
      amount: coinsSpent,
      balanceAfter: senderAfter,
      status: "completed",
      createdAt: nowTs,
    });
    batch.set(aliceDb.collection("users").doc(receiverUid).collection("walletTransactions").doc(`wr_${txId}`), {
      userId: receiverUid,
      type: "gift_received",
      direction: "gain",
      title: `Received Red Rose x${quantity} from Sender Alice (${receiverPct}%)`,
      accountType: "Reward Wallet",
      targetId: ALICE_UID,
      amount: diamondsAwarded,
      balanceAfter: diamondsAwarded,
      status: "completed",
      createdAt: nowTs,
    });
    batch.set(
      aliceDb.collection("platformFinance").doc("summary"),
      {
        totalCoinsSpent: FieldValue.increment(coinsSpent),
        totalReceiverRewards: FieldValue.increment(diamondsAwarded),
        totalPlatformRevenue: FieldValue.increment(platformShareCoins),
        totalAgencyCommissions: FieldValue.increment(0),
        totalGiftCount: FieldValue.increment(quantity),
        updatedAt: nowTs,
      },
      { merge: true }
    );
    return batch.commit();
  }

  // 1. Successful atomic first gift (creates platformFinance/summary via merge+increment without requiring get!)
  await assertSucceeds(
    executeAtomicGift({
      txId: "gtx_phase4_ok_1",
      quantity: 2,
      coinsSpent: 200,
      diamondsAwarded: 140,
      platformShareCoins: 60,
      senderAfter: 800,
      totalGiftedAfter: 200,
    })
  );

  // 2. Successful second gift increments existing platformFinance/summary + host diamonds atomically
  await assertSucceeds(
    executeAtomicGift({
      txId: "gtx_phase4_ok_2",
      quantity: 3,
      coinsSpent: 300,
      diamondsAwarded: 210,
      platformShareCoins: 90,
      senderAfter: 500,
      totalGiftedAfter: 500,
    })
  );

  // Verify exact server balances & platform commission totals
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const alice = (await db.collection("users").doc(ALICE_UID).get()).data();
    const bob = (await db.collection("users").doc(BOB_UID).get()).data();
    const pf = (await db.collection("platformFinance").doc("summary").get()).data();
    assert.equal(alice.coinsBalance, 500);
    assert.equal(bob.withdrawalDiamonds, 350);
    assert.equal(bob.rewardPointsBalance, 350);
    assert.equal(bob.totalEarnedDiamonds, 350);
    assert.equal(pf.totalCoinsSpent, 500);
    assert.equal(pf.totalReceiverRewards, 350);
    assert.equal(pf.totalPlatformRevenue, 150);
    assert.equal(pf.totalGiftCount, 5);
  });

  // 3. Repeated/duplicate transaction with same txId MUST FAIL
  await assertFails(
    executeAtomicGift({
      txId: "gtx_phase4_ok_1",
      quantity: 2,
      coinsSpent: 200,
      diamondsAwarded: 140,
      platformShareCoins: 60,
      senderAfter: 300,
      totalGiftedAfter: 700,
    })
  );

  // 4. Tampered gift price (client tries to pay 10 coins for a 100-coin catalog gift) MUST FAIL
  await assertFails(
    executeAtomicGift({
      txId: "gtx_phase4_tampered_price",
      giftId: "gc_hot_rose",
      quantity: 1,
      coinsSpent: 10,
      diamondsAwarded: 7,
      platformShareCoins: 3,
      senderAfter: 490,
      totalGiftedAfter: 510,
    })
  );

  // 5. Disabled catalog gift MUST FAIL
  await assertFails(
    executeAtomicGift({
      txId: "gtx_phase4_disabled_gift",
      giftId: "gc_disabled_test",
      quantity: 1,
      coinsSpent: 50,
      diamondsAwarded: 35,
      platformShareCoins: 15,
      senderAfter: 450,
      totalGiftedAfter: 550,
    })
  );

  // 6. Tampered split (trying to credit 90% instead of 70% to host) MUST FAIL
  await assertFails(
    executeAtomicGift({
      txId: "gtx_phase4_tampered_split",
      giftId: "gc_hot_rose",
      quantity: 1,
      coinsSpent: 100,
      diamondsAwarded: 90,
      platformShareCoins: 10,
      senderAfter: 400,
      totalGiftedAfter: 600,
    })
  );

  // 7. Negative sender balance attempt (spending 600 when balance is 500 -> -100) MUST FAIL
  await assertFails(
    executeAtomicGift({
      txId: "gtx_phase4_negative_bal",
      giftId: "gc_hot_rose",
      quantity: 6,
      coinsSpent: 600,
      diamondsAwarded: 420,
      platformShareCoins: 180,
      senderAfter: -100,
      totalGiftedAfter: 1100,
    })
  );

  // 8. Standalone forged giftTransactions without atomic debit & diamondLedger MUST FAIL
  await assertFails(
    aliceDb.collection("giftTransactions").doc("gtx_phase4_forged_solo").set({
      senderUid: ALICE_UID,
      senderName: "Sender Alice",
      receiverUid: BOB_UID,
      receiverName: "Host Bob",
      roomId: "phase4_room_1",
      sourceType: "live_gift",
      giftId: "gc_hot_rose",
      giftName: "Red Rose",
      giftCategory: "Hot",
      giftEmoji: "🌹",
      quantity: 1,
      coinsSpent: 100,
      receiverRewardPoints: 70,
      platformShareCoins: 30,
      agencyUid: "",
      agencyName: "",
      agencyCommissionRate: 0,
      agencyCommissionPoints: 0,
      createdAt: pastDate(1000),
    })
  );

  // 9. Configurable Admin split (60% host / 40% platform in appSettings/global) is enforced dynamically
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("appSettings").doc("global").set({
      receiverRewardPercent: 60,
      platformSharePercent: 40,
      updatedAt: pastDate(1500),
    });
  });
  await assertFails(
    executeAtomicGift({
      txId: "gtx_phase4_stale_70_when_60",
      giftId: "gc_hot_rose",
      quantity: 1,
      coinsSpent: 100,
      diamondsAwarded: 70,
      platformShareCoins: 30,
      senderAfter: 400,
      totalGiftedAfter: 600,
      receiverPct: 70,
    })
  );
  await assertSucceeds(
    executeAtomicGift({
      txId: "gtx_phase4_dynamic_60_40",
      giftId: "gc_hot_rose",
      quantity: 1,
      coinsSpent: 100,
      diamondsAwarded: 60,
      platformShareCoins: 40,
      senderAfter: 400,
      totalGiftedAfter: 600,
      receiverPct: 60,
    })
  );

  // 10. Real-time room gift animation broadcast message with giftEmoji/giftQuantity/giftCategory/receiverName succeeds
  await assertSucceeds(
    aliceDb.collection("liveRooms").doc("phase4_room_1").collection("messages").doc("gm_gtx_phase4_ok_1").set({
      roomId: "phase4_room_1",
      senderUid: ALICE_UID,
      senderName: "Sender Alice",
      senderLevel: 1,
      type: "gift",
      text: "sent 🌹 Red Rose x2 (200 coins)",
      giftName: "Red Rose",
      giftValue: 200,
      giftEmoji: "🌹",
      giftQuantity: 2,
      giftCategory: "Hot",
      receiverName: "Host Bob",
      createdAt: pastDate(1000),
    })
  );
});

test("Phase 6 Room Owner, Configurable Admin Permissions, Moderator, Regular User & Timed/Lifetime Ban Enforcement", async () => {
  const OWNER_UID = "phase6_owner_uid";
  const ADMIN1_UID = "phase6_admin1_uid";
  const ADMIN2_UID = "phase6_admin2_uid";
  const MOD_UID = "phase6_mod_uid";
  const REGULAR_UID = "phase6_regular_uid";
  const TARGET_UID = "phase6_target_uid";
  const ROOM_ID = "phase6_room_rbac";

  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: "owner6@example.com", email_verified: true }).firestore();
  const admin1Db = testEnv.authenticatedContext(ADMIN1_UID, { email: "admin1@example.com", email_verified: true }).firestore();
  const admin2Db = testEnv.authenticatedContext(ADMIN2_UID, { email: "admin2@example.com", email_verified: true }).firestore();
  const modDb = testEnv.authenticatedContext(MOD_UID, { email: "mod6@example.com", email_verified: true }).firestore();
  const regularDb = testEnv.authenticatedContext(REGULAR_UID, { email: "reg6@example.com", email_verified: true }).firestore();
  const targetDb = testEnv.authenticatedContext(TARGET_UID, { email: "target6@example.com", email_verified: true }).firestore();
  const now = pastDate(5000);

  // Seed active audio room owned by OWNER_UID + open seat_2 + a chat message from TARGET_UID
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("liveRooms").doc(ROOM_ID).set({
      hostUid: OWNER_UID,
      hostName: "Owner Star",
      hostLalaId: "600001",
      hostCountry: "Pakistan",
      title: "Phase 6 RBAC Audio Lounge",
      category: "Chatting",
      language: "English",
      roomType: "voice_party",
      seatCount: 9,
      privateRoom: false,
      pkActive: false,
      status: "live",
      viewerCount: 5,
      pointsEarned: 0,
      durationSeconds: 0,
      newFollowers: 0,
      moderatorUids: [],
      mutedUserUids: [],
      kickedUids: [],
      micRequests: [TARGET_UID],
      announcementText: "Welcome!",
      chatClearedAtMillis: 0,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("liveRooms").doc(ROOM_ID).collection("seats").doc("seat_2").set({
      roomId: ROOM_ID,
      hostUid: OWNER_UID,
      seatNumber: 2,
      occupantUid: "",
      occupantName: "",
      muted: false,
      locked: false,
      updatedAt: now,
    });
    await db.collection("liveRooms").doc(ROOM_ID).collection("messages").doc("msg_target_1").set({
      roomId: ROOM_ID,
      senderUid: TARGET_UID,
      senderName: "Target Viewer",
      senderLevel: 2,
      type: "chat",
      text: "Hello everyone!",
      createdAt: now,
    });
  });

  // 1. ROLE ASSIGNMENT: Only Owner can assign/update/remove roles; non-Owner & targeting hostUid MUST FAIL
  const admin1RolePayload = {
    roomId: ROOM_ID,
    targetUid: ADMIN1_UID,
    displayName: "Admin One",
    role: "admin",
    assignedByUid: OWNER_UID,
    canMuteUsers: true,
    canModerateChat: true,
    canRemoveUsers: true,
    canManageSeatRequests: true,
    canManageAnnouncements: false,
    createdAt: now,
    updatedAt: now,
  };
  await assertFails(
    regularDb.collection("liveRooms").doc(ROOM_ID).collection("roles").doc(REGULAR_UID).set({
      ...admin1RolePayload,
      targetUid: REGULAR_UID,
      assignedByUid: REGULAR_UID,
    })
  );
  await assertFails(
    ownerDb.collection("liveRooms").doc(ROOM_ID).collection("roles").doc(OWNER_UID).set({
      ...admin1RolePayload,
      targetUid: OWNER_UID,
    })
  );
  await assertSucceeds(ownerDb.collection("liveRooms").doc(ROOM_ID).collection("roles").doc(ADMIN1_UID).set(admin1RolePayload));
  await assertSucceeds(
    ownerDb.collection("liveRooms").doc(ROOM_ID).collection("roles").doc(ADMIN2_UID).set({
      ...admin1RolePayload,
      targetUid: ADMIN2_UID,
      displayName: "Admin Two",
    })
  );
  await assertSucceeds(
    ownerDb.collection("liveRooms").doc(ROOM_ID).collection("roles").doc(MOD_UID).set({
      roomId: ROOM_ID,
      targetUid: MOD_UID,
      displayName: "Moderator M",
      role: "moderator",
      assignedByUid: OWNER_UID,
      canMuteUsers: true,
      canModerateChat: true,
      canRemoveUsers: false,
      canManageSeatRequests: false,
      canManageAnnouncements: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  // Admin CANNOT assign or remove another Admin
  await assertFails(
    admin1Db.collection("liveRooms").doc(ROOM_ID).collection("roles").doc(REGULAR_UID).set({
      ...admin1RolePayload,
      targetUid: REGULAR_UID,
      assignedByUid: ADMIN1_UID,
    })
  );
  await assertFails(admin1Db.collection("liveRooms").doc(ROOM_ID).collection("roles").doc(ADMIN2_UID).delete());

  // 2. CONFIGURABLE ADMIN PERMISSIONS:
  // 2a. Admin1 has canManageAnnouncements=false -> updating announcement FAILS; Owner enables it -> SUCCEEDS
  await assertFails(
    admin1Db.collection("liveRooms").doc(ROOM_ID).update({
      announcementText: "Admin unauthorized announcement",
      updatedAt: pastDate(4000),
    })
  );
  await assertSucceeds(
    ownerDb.collection("liveRooms").doc(ROOM_ID).collection("roles").doc(ADMIN1_UID).update({
      canManageAnnouncements: true,
      updatedAt: pastDate(3900),
    })
  );
  await assertSucceeds(
    admin1Db.collection("liveRooms").doc(ROOM_ID).update({
      announcementText: "Admin authorized announcement",
      updatedAt: pastDate(3800),
    })
  );

  // 2b. Admin1 has canMuteUsers=true -> mutes TARGET_UID (SUCCEEDS); muted TARGET_UID CANNOT send chat message!
  await assertSucceeds(
    admin1Db.collection("liveRooms").doc(ROOM_ID).update({
      mutedUserUids: [TARGET_UID],
      updatedAt: pastDate(3700),
    })
  );
  await assertFails(
    targetDb.collection("liveRooms").doc(ROOM_ID).collection("messages").doc("msg_muted_blocked").set({
      roomId: ROOM_ID,
      senderUid: TARGET_UID,
      senderName: "Target Viewer",
      senderLevel: 2,
      type: "chat",
      text: "Trying to talk while muted",
      createdAt: pastDate(3600),
    })
  );
  // Owner toggles Admin1's canMuteUsers=false -> Admin1 can NO LONGER modify mutedUserUids!
  await assertSucceeds(
    ownerDb.collection("liveRooms").doc(ROOM_ID).collection("roles").doc(ADMIN1_UID).update({
      canMuteUsers: false,
      updatedAt: pastDate(3550),
    })
  );
  await assertFails(
    admin1Db.collection("liveRooms").doc(ROOM_ID).update({
      mutedUserUids: [],
      updatedAt: pastDate(3500),
    })
  );
  // Moderator (canMuteUsers=true) CAN unmute TARGET_UID
  await assertSucceeds(
    modDb.collection("liveRooms").doc(ROOM_ID).update({
      mutedUserUids: [],
      updatedAt: pastDate(3450),
    })
  );

  // 2c. Chat moderation & Clear Room Chat:
  // Regular user CANNOT delete another user's message or clear chat
  await assertFails(regularDb.collection("liveRooms").doc(ROOM_ID).collection("messages").doc("msg_target_1").delete());
  await assertFails(
    regularDb.collection("liveRooms").doc(ROOM_ID).update({
      chatClearedAtMillis: Date.now() - 1000,
      updatedAt: pastDate(3400),
    })
  );
  // Admin1 (canModerateChat=true) CAN delete message & clear chat
  await assertSucceeds(admin1Db.collection("liveRooms").doc(ROOM_ID).collection("messages").doc("msg_target_1").delete());
  await assertSucceeds(
    admin1Db.collection("liveRooms").doc(ROOM_ID).update({
      chatClearedAtMillis: Date.now() - 1000,
      updatedAt: pastDate(3350),
    })
  );

  // 2d. Seat requests & seat invitations:
  // Moderator (canManageSeatRequests=false) CANNOT approve mic requests or send seat invites
  await assertFails(
    modDb.collection("liveRooms").doc(ROOM_ID).update({
      micRequests: [],
      updatedAt: pastDate(3300),
    })
  );
  await assertFails(
    modDb.collection("liveRooms").doc(ROOM_ID).collection("seatInvitations").doc("inv_mod_bad").set({
      roomId: ROOM_ID,
      hostUid: OWNER_UID,
      seatNumber: 2,
      targetUid: REGULAR_UID,
      targetName: "Regular User",
      status: "pending",
      createdAt: pastDate(3250),
      updatedAt: pastDate(3250),
    })
  );
  // Admin1 (canManageSeatRequests=true) CAN send seat invitations & approve mic requests
  await assertSucceeds(
    admin1Db.collection("liveRooms").doc(ROOM_ID).collection("seatInvitations").doc("inv_admin_ok").set({
      roomId: ROOM_ID,
      hostUid: OWNER_UID,
      seatNumber: 2,
      targetUid: REGULAR_UID,
      targetName: "Regular User",
      status: "pending",
      createdAt: pastDate(3200),
      updatedAt: pastDate(3200),
    })
  );
  await assertSucceeds(
    admin1Db.collection("liveRooms").doc(ROOM_ID).update({
      micRequests: [],
      updatedAt: pastDate(3150),
    })
  );

  // 3. TIMED BANS (1m, 1h, 1d, 7d), HIERARCHY PROTECTION & AUTOMATIC EXPIRY:
  const activeExpiry = Date.now() + 3600_000;
  // Moderator CANNOT ban anyone
  await assertFails(
    modDb.collection("liveRooms").doc(ROOM_ID).collection("bans").doc(TARGET_UID).set({
      roomId: ROOM_ID,
      targetUid: TARGET_UID,
      targetName: "Target Viewer",
      bannedByUid: MOD_UID,
      bannedByName: "Moderator M",
      bannedByRole: "moderator",
      durationKey: "1m",
      lifetime: false,
      reason: "Mod trying to ban",
      bannedAtMillis: Date.now() - 1000,
      expiresAtMillis: activeExpiry,
      createdAt: pastDate(3100),
      updatedAt: pastDate(3100),
    })
  );
  // Admin1 CANNOT ban Owner or another Admin (ADMIN2_UID)
  await assertFails(
    admin1Db.collection("liveRooms").doc(ROOM_ID).collection("bans").doc(OWNER_UID).set({
      roomId: ROOM_ID,
      targetUid: OWNER_UID,
      targetName: "Owner Star",
      bannedByUid: ADMIN1_UID,
      bannedByName: "Admin One",
      bannedByRole: "admin",
      durationKey: "1m",
      lifetime: false,
      reason: "Attempt against owner",
      bannedAtMillis: Date.now() - 1000,
      expiresAtMillis: activeExpiry,
      createdAt: pastDate(3100),
      updatedAt: pastDate(3100),
    })
  );
  await assertFails(
    admin1Db.collection("liveRooms").doc(ROOM_ID).collection("bans").doc(ADMIN2_UID).set({
      roomId: ROOM_ID,
      targetUid: ADMIN2_UID,
      targetName: "Admin Two",
      bannedByUid: ADMIN1_UID,
      bannedByName: "Admin One",
      bannedByRole: "admin",
      durationKey: "1h",
      lifetime: false,
      reason: "Attempt against peer admin",
      bannedAtMillis: Date.now() - 1000,
      expiresAtMillis: activeExpiry,
      createdAt: pastDate(3100),
      updatedAt: pastDate(3100),
    })
  );
  // Admin1 CANNOT issue a Lifetime ban (Owner-only!)
  await assertFails(
    admin1Db.collection("liveRooms").doc(ROOM_ID).collection("bans").doc(TARGET_UID).set({
      roomId: ROOM_ID,
      targetUid: TARGET_UID,
      targetName: "Target Viewer",
      bannedByUid: ADMIN1_UID,
      bannedByName: "Admin One",
      bannedByRole: "admin",
      durationKey: "lifetime",
      lifetime: true,
      reason: "Admin trying lifetime ban",
      bannedAtMillis: Date.now() - 1000,
      expiresAtMillis: 0,
      createdAt: pastDate(3100),
      updatedAt: pastDate(3100),
    })
  );
  // Admin1 (canRemoveUsers=true) CAN issue a 1-hour temporary ban on TARGET_UID
  await assertSucceeds(
    admin1Db.collection("liveRooms").doc(ROOM_ID).collection("bans").doc(TARGET_UID).set({
      roomId: ROOM_ID,
      targetUid: TARGET_UID,
      targetName: "Target Viewer",
      bannedByUid: ADMIN1_UID,
      bannedByName: "Admin One",
      bannedByRole: "admin",
      durationKey: "1h",
      lifetime: false,
      reason: "Disruptive behavior",
      bannedAtMillis: Date.now() - 1000,
      expiresAtMillis: activeExpiry,
      createdAt: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );

  // Actively banned TARGET_UID is BLOCKED from chat, taking a seat, updating viewerCount, or deleting own active ban!
  await assertFails(
    targetDb.collection("liveRooms").doc(ROOM_ID).collection("messages").doc("msg_banned_blocked").set({
      roomId: ROOM_ID,
      senderUid: TARGET_UID,
      senderName: "Target Viewer",
      senderLevel: 2,
      type: "chat",
      text: "Sneaking back in",
      createdAt: pastDate(2900),
    })
  );
  await assertFails(
    targetDb.collection("liveRooms").doc(ROOM_ID).collection("seats").doc("seat_2").update({
      occupantUid: TARGET_UID,
      occupantName: "Target Viewer",
      updatedAt: pastDate(2850),
    })
  );
  await assertFails(
    targetDb.collection("liveRooms").doc(ROOM_ID).update({
      viewerCount: 6,
      updatedAt: pastDate(2800),
    })
  );
  await assertFails(targetDb.collection("liveRooms").doc(ROOM_ID).collection("bans").doc(TARGET_UID).delete());

  // 4. AUTOMATIC TEMPORARY BAN EXPIRY:
  // Simulate ban timestamp now in the past (expired 5 seconds ago)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("liveRooms").doc(ROOM_ID).collection("bans").doc(TARGET_UID).update({
      expiresAtMillis: Date.now() - 5000,
    });
  });
  // Expired temp ban automatically lifts: TARGET_UID can immediately chat AND auto-clean their expired ban doc!
  await assertSucceeds(
    targetDb.collection("liveRooms").doc(ROOM_ID).collection("messages").doc("msg_after_expiry").set({
      roomId: ROOM_ID,
      senderUid: TARGET_UID,
      senderName: "Target Viewer",
      senderLevel: 2,
      type: "chat",
      text: "Ban expired automatically!",
      createdAt: pastDate(2000),
    })
  );
  await assertSucceeds(targetDb.collection("liveRooms").doc(ROOM_ID).collection("bans").doc(TARGET_UID).delete());

  // 5. LIFETIME BAN: Owner creates Lifetime ban; persists indefinitely; ONLY Owner can remove it!
  await assertSucceeds(
    ownerDb.collection("liveRooms").doc(ROOM_ID).collection("bans").doc(TARGET_UID).set({
      roomId: ROOM_ID,
      targetUid: TARGET_UID,
      targetName: "Target Viewer",
      bannedByUid: OWNER_UID,
      bannedByName: "Owner Star",
      bannedByRole: "owner",
      durationKey: "lifetime",
      lifetime: true,
      reason: "Permanent ban by owner",
      bannedAtMillis: Date.now() - 1000,
      expiresAtMillis: 0,
      createdAt: pastDate(1500),
      updatedAt: pastDate(1500),
    })
  );
  // Target is blocked from chat & cannot delete own Lifetime ban
  await assertFails(
    targetDb.collection("liveRooms").doc(ROOM_ID).collection("messages").doc("msg_lifetime_blocked").set({
      roomId: ROOM_ID,
      senderUid: TARGET_UID,
      senderName: "Target Viewer",
      senderLevel: 2,
      type: "chat",
      text: "Blocked forever",
      createdAt: pastDate(1200),
    })
  );
  await assertFails(targetDb.collection("liveRooms").doc(ROOM_ID).collection("bans").doc(TARGET_UID).delete());
  // Even Admin1 with canRemoveUsers=true CANNOT remove a Lifetime ban!
  await assertFails(admin1Db.collection("liveRooms").doc(ROOM_ID).collection("bans").doc(TARGET_UID).delete());
  // Owner CAN remove the Lifetime ban -> Target can immediately participate again
  await assertSucceeds(ownerDb.collection("liveRooms").doc(ROOM_ID).collection("bans").doc(TARGET_UID).delete());
  await assertSucceeds(
    targetDb.collection("liveRooms").doc(ROOM_ID).collection("messages").doc("msg_after_owner_unban").set({
      roomId: ROOM_ID,
      senderUid: TARGET_UID,
      senderName: "Target Viewer",
      senderLevel: 2,
      type: "chat",
      text: "Unbanned by owner!",
      createdAt: pastDate(1000),
    })
  );

  // 6. Owner removes Admin1 role cleanly
  await assertSucceeds(ownerDb.collection("liveRooms").doc(ROOM_ID).collection("roles").doc(ADMIN1_UID).delete());
});

test("Phase 5: Centralized Admin Panel Config, Version Control, Audit Immutability, Live Gift Price/Split & Deleted Gift Enforcement", async () => {
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = pastDate(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "550101",
      displayName: "Alice Sender",
      countryCode: "US",
      role: "user",
      coinsBalance: 5000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      lalaId: "550102",
      displayName: "Bob Host",
      countryCode: "US",
      role: "user",
      coinsBalance: 100,
      withdrawalDiamonds: 0,
      rewardPointsBalance: 0,
      totalEarnedDiamonds: 0,
      receivedGiftsCount: 0,
      charmLevel: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 1. Invalid split (75% + 30% != 100%) MUST FAIL even for CEO!
  await assertFails(
    ceoDb.collection("appSettings").doc("global").set({
      appName: "Lala Live",
      announcementText: "Bad split",
      maintenanceMode: false,
      registrationOpen: true,
      twoFactorEnforced: false,
      minWithdrawalPoints: 15000,
      defaultAgencyCommission: 8,
      defaultHostCommission: 50,
      receiverRewardPercent: 75,
      platformSharePercent: 30,
      pointToCoinRate: 120,
      coinPackagesSummary: "1k | 5k",
      vipConfigSummary: "VIP 1-10",
      supportHours: "24/7",
      termsVersion: "2026.1",
      configVersion: 2,
      lastChangedDomain: "economy_settings",
      updatedByUid: CEO_UID,
      updatedByName: "CEO",
      updatedAt: now,
    })
  );

  // Regular user CANNOT modify appSettings/global
  await assertFails(
    aliceDb.collection("appSettings").doc("global").set({
      appName: "Lala Live",
      announcementText: "Hacked",
      maintenanceMode: false,
      registrationOpen: true,
      twoFactorEnforced: false,
      minWithdrawalPoints: 10000,
      defaultAgencyCommission: 4,
      defaultHostCommission: 50,
      receiverRewardPercent: 80,
      platformSharePercent: 20,
      pointToCoinRate: 100,
      coinPackagesSummary: "1k",
      vipConfigSummary: "VIP",
      supportHours: "24/7",
      termsVersion: "2026.1",
      configVersion: 2,
      updatedByUid: ALICE_UID,
      updatedAt: now,
    })
  );

  // 2. CEO saves authoritative 80/20 economy split, agency 8%, diamond rate 120, minWithdraw 25000, configVersion 2
  await assertSucceeds(
    ceoDb.collection("appSettings").doc("global").set({
      appName: "Lala Live",
      announcementText: "Phase 5 Live Global Announcement!",
      maintenanceMode: false,
      registrationOpen: true,
      twoFactorEnforced: false,
      minWithdrawalPoints: 25000,
      defaultAgencyCommission: 8,
      defaultHostCommission: 55,
      receiverRewardPercent: 80,
      platformSharePercent: 20,
      pointToCoinRate: 120,
      coinPackagesSummary: "1,000 | 20,000",
      vipConfigSummary: "VIP 1 (1500c)",
      supportHours: "24/7",
      termsVersion: "2026.1",
      configVersion: 2,
      lastChangedDomain: "economy_settings",
      updatedByUid: CEO_UID,
      updatedByName: "CEO",
      updatedAt: now,
    })
  );

  // CEO writes immutable configVersion snapshot; regular user cannot create; nobody can update/delete
  await assertSucceeds(
    ceoDb.collection("configVersions").doc("v_2").set({
      version: 2,
      domain: "economy_settings",
      summary: "Updated split to 80/20",
      actorUid: CEO_UID,
      actorName: "CEO",
      actorRole: "ceo",
      previousJson: "{}",
      newJson: "{\"receiverRewardPercent\":80}",
      createdAtMillis: Date.now() - 1000,
      createdAt: now,
    })
  );
  await assertFails(ceoDb.collection("configVersions").doc("v_2").delete());
  await assertFails(
    aliceDb.collection("configVersions").doc("v_3").set({
      version: 3,
      domain: "economy_settings",
      summary: "Forged",
      actorUid: ALICE_UID,
      actorName: "Alice",
      actorRole: "user",
      createdAt: now,
    })
  );

  // 3. CEO updates gift price to 250 coins -> Alice MUST pay 250 (old 100 rejected) & Bob gets 80% = 200 diamonds!
  await assertSucceeds(
    ceoDb.collection("giftCatalog").doc("gift_phase5_rose").set({
      name: "Golden Rose",
      category: "Hot",
      coinCost: 250,
      priceCoins: 250,
      emoji: "🌹",
      effectLabel: "Gold Sparkle",
      enabled: true,
      deleted: false,
      updatedAt: now,
    })
  );

  const staleBatch = aliceDb.batch();
  staleBatch.update(aliceDb.collection("users").doc(ALICE_UID), { coinsBalance: 4900, updatedAt: pastDate(1000) });
  staleBatch.set(aliceDb.collection("diamondLedger").doc("gtx_p5_stale"), {
    id: "gtx_p5_stale",
    giftTxId: "gtx_p5_stale",
    hostUid: BOB_UID,
    senderUid: ALICE_UID,
    giftId: "gift_phase5_rose",
    coinsSpent: 100,
    diamondsAwarded: 80,
    status: "credited",
    createdAt: pastDate(1000),
  });
  staleBatch.set(aliceDb.collection("giftTransactions").doc("gtx_p5_stale"), {
    senderUid: ALICE_UID,
    senderName: "Alice Sender",
    receiverUid: BOB_UID,
    receiverName: "Bob Host",
    roomId: "room_p5",
    giftId: "gift_phase5_rose",
    giftName: "Golden Rose",
    giftCategory: "Hot",
    giftEmoji: "🌹",
    quantity: 1,
    coinsSpent: 100,
    receiverRewardPoints: 80,
    platformShareCoins: 20,
    agencyUid: "",
    agencyName: "",
    agencyCommissionRate: 0,
    agencyCommissionPoints: 0,
    createdAt: pastDate(1000),
  });
  await assertFails(staleBatch.commit());

  const validBatch = aliceDb.batch();
  validBatch.update(aliceDb.collection("users").doc(ALICE_UID), { coinsBalance: 4750, updatedAt: pastDate(900) });
  validBatch.set(aliceDb.collection("diamondLedger").doc("gtx_p5_valid"), {
    id: "gtx_p5_valid",
    giftTxId: "gtx_p5_valid",
    hostUid: BOB_UID,
    senderUid: ALICE_UID,
    giftId: "gift_phase5_rose",
    coinsSpent: 250,
    diamondsAwarded: 200,
    status: "credited",
    createdAt: pastDate(900),
  });
  validBatch.set(aliceDb.collection("giftTransactions").doc("gtx_p5_valid"), {
    senderUid: ALICE_UID,
    senderName: "Alice Sender",
    receiverUid: BOB_UID,
    receiverName: "Bob Host",
    roomId: "room_p5",
    giftId: "gift_phase5_rose",
    giftName: "Golden Rose",
    giftCategory: "Hot",
    giftEmoji: "🌹",
    quantity: 1,
    coinsSpent: 250,
    receiverRewardPoints: 200,
    platformShareCoins: 50,
    agencyUid: "",
    agencyName: "",
    agencyCommissionRate: 0,
    agencyCommissionPoints: 0,
    createdAt: pastDate(900),
  });
  await assertSucceeds(validBatch.commit());

  // 4. CEO removes the gift (enabled=false, deleted=true) -> sending it MUST NOW FAIL!
  await assertSucceeds(
    ceoDb.collection("giftCatalog").doc("gift_phase5_rose").update({
      enabled: false,
      deleted: true,
      updatedAt: pastDate(800),
    })
  );
  const removedBatch = aliceDb.batch();
  removedBatch.update(aliceDb.collection("users").doc(ALICE_UID), { coinsBalance: 4500, updatedAt: pastDate(700) });
  removedBatch.set(aliceDb.collection("diamondLedger").doc("gtx_p5_removed"), {
    id: "gtx_p5_removed",
    giftTxId: "gtx_p5_removed",
    hostUid: BOB_UID,
    senderUid: ALICE_UID,
    giftId: "gift_phase5_rose",
    coinsSpent: 250,
    diamondsAwarded: 200,
    status: "credited",
    createdAt: pastDate(700),
  });
  removedBatch.set(aliceDb.collection("giftTransactions").doc("gtx_p5_removed"), {
    senderUid: ALICE_UID,
    senderName: "Alice Sender",
    receiverUid: BOB_UID,
    receiverName: "Bob Host",
    roomId: "room_p5",
    giftId: "gift_phase5_rose",
    giftName: "Golden Rose",
    giftCategory: "Hot",
    giftEmoji: "🌹",
    quantity: 1,
    coinsSpent: 250,
    receiverRewardPoints: 200,
    platformShareCoins: 50,
    agencyUid: "",
    agencyName: "",
    agencyCommissionRate: 0,
    agencyCommissionPoints: 0,
    createdAt: pastDate(700),
  });
  await assertFails(removedBatch.commit());

  // 5. Coin Packages & VIP configs: CEO writes succeed, Alice reads succeed, Alice writes FAIL!
  await assertSucceeds(
    ceoDb.collection("coinPackages").doc("pkg_eid").set({
      label: "Eid Mega Pack",
      coins: 20000,
      bonusCoins: 2000,
      priceUsdCents: 1999,
      priceLabel: "$19.99",
      badge: "HOT",
      active: true,
      sortOrder: 1,
      updatedByUid: CEO_UID,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("coinPackages").doc("pkg_eid").get());
  await assertFails(
    aliceDb.collection("coinPackages").doc("pkg_hack").set({
      label: "Free Coins",
      coins: 999999,
      bonusCoins: 0,
      priceUsdCents: 0,
      active: true,
      sortOrder: 1,
      updatedByUid: ALICE_UID,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    ceoDb.collection("vipConfigs").doc("current").set({
      tiers: [{ tier: 1, name: "Knight", priceCoins: 1500, durationDays: 30, enabled: true }],
      updatedByUid: CEO_UID,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("vipConfigs").doc("current").get());
  await assertFails(
    aliceDb.collection("vipConfigs").doc("current").set({
      tiers: [{ tier: 1, name: "Free", priceCoins: 1, durationDays: 999, enabled: true }],
      updatedByUid: ALICE_UID,
      updatedAt: now,
    })
  );
});

test("Phase 7: Complete Store & Digital Items Management (9 categories, displayOrder, VIP gating, atomic purchase, equip/unequip, catalog removal preserves purchased inventory, expiration)", async () => {
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = pastDate(3000);

  // Seed Alice (5,000 coins, VIP 0) and Bob (10,000 coins, VIP 3)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "70001",
      displayName: "Alice Buyer",
      countryCode: "PK",
      role: "user",
      coinsBalance: 5000,
      vipTier: 0,
      createdAt: now,
      updatedAt: now,
    });
    await adminDb.collection("publicProfiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "70001",
      displayName: "Alice Buyer",
      vipTier: 0,
      updatedAt: now,
    });
    await adminDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      lalaId: "70002",
      displayName: "Bob VIP",
      countryCode: "PK",
      role: "user",
      coinsBalance: 10000,
      vipTier: 3,
      createdAt: now,
      updatedAt: now,
    });
    await adminDb.collection("publicProfiles").doc(BOB_UID).set({
      userId: BOB_UID,
      lalaId: "70002",
      displayName: "Bob VIP",
      vipTier: 3,
      updatedAt: now,
    });
  });

  // 1. Non-admin CANNOT upload digital store items
  await assertFails(
    aliceDb.collection("virtual_items").doc("NAME-000001").set({
      itemId: "NAME-000001",
      name: "Unauthorized Name Glow",
      itemType: "name_decoration",
      category: "name_decorations",
      assetUrl: "https://storage.googleapis.com/lala/name_glow.png",
      fileFormat: "png",
      published: true,
      archived: false,
      status: "active",
      displayOrder: 1,
      minVipTier: 0,
      durationOptions: [{ optionId: "d30", label: "30 Days", durationDays: 30, priceCoins: 500, enabled: true }],
      createdAt: now,
      updatedAt: now,
    })
  );

  // 2. CEO creates items across new Phase 7 categories (name_decoration, chat_bubble, room_decoration, vip_decoration)
  const itemsToCreate = [
    {
      itemId: "NAME-000001",
      name: "Royal Neon Nameplate",
      itemType: "name_decoration",
      category: "name_decorations",
      assetUrl: "https://storage.googleapis.com/lala/name_royal.webp",
      fileFormat: "webp",
      published: true,
      archived: false,
      status: "active",
      displayOrder: 10,
      minVipTier: 0,
      durationOptions: [{ optionId: "d30", label: "30 Days", durationDays: 30, priceCoins: 800, enabled: true }],
      createdAt: now,
      updatedAt: now,
    },
    {
      itemId: "BUBBLE-000001",
      name: "Crystal Chat Bubble",
      itemType: "chat_bubble",
      category: "chat_bubbles",
      assetUrl: "https://storage.googleapis.com/lala/bubble_crystal.png",
      fileFormat: "png",
      published: true,
      archived: false,
      status: "active",
      displayOrder: 20,
      minVipTier: 0,
      durationOptions: [{ optionId: "perm", label: "Permanent", durationDays: 0, priceCoins: 1500, enabled: true }],
      createdAt: now,
      updatedAt: now,
    },
    {
      itemId: "ROOM-000001",
      name: "Galaxy Stage Backdrop",
      itemType: "room_decoration",
      category: "room_decorations",
      assetUrl: "https://storage.googleapis.com/lala/room_galaxy.png",
      fileFormat: "png",
      published: true,
      archived: false,
      status: "active",
      displayOrder: 30,
      minVipTier: 0,
      durationOptions: [{ optionId: "d7", label: "7 Days", durationDays: 7, priceCoins: 600, enabled: true }],
      createdAt: now,
      updatedAt: now,
    },
    {
      itemId: "VIPDEC-000001",
      name: "Emperor VIP Aura",
      itemType: "vip_decoration",
      category: "vip_decorations",
      assetUrl: "https://storage.googleapis.com/lala/vip_emperor.gif",
      fileFormat: "gif",
      published: true,
      archived: false,
      status: "active",
      displayOrder: 5,
      minVipTier: 3,
      durationOptions: [{ optionId: "d30", label: "30 Days", durationDays: 30, priceCoins: 2500, enabled: true }],
      createdAt: now,
      updatedAt: now,
    },
  ];
  for (const item of itemsToCreate) {
    await assertSucceeds(ceoDb.collection("virtual_items").doc(item.itemId).set(item));
  }

  // 3. Alice (VIP 0) CANNOT purchase VIP 3-gated item (VIPDEC-000001)
  const vipDeniedBatch = aliceDb.batch();
  vipDeniedBatch.update(aliceDb.collection("users").doc(ALICE_UID), { coinsBalance: 2500, updatedAt: pastDate(2000) });
  vipDeniedBatch.set(aliceDb.collection("user_virtual_items").doc("uvi_alice_vip_denied"), {
    assignmentId: "uvi_alice_vip_denied",
    userId: ALICE_UID,
    itemId: "VIPDEC-000001",
    itemType: "vip_decoration",
    fileFormat: "gif",
    source: "store_purchase",
    coinsPaid: 2500,
    minVipTier: 3,
    permanent: false,
    expiresAtMillis: Date.now() + 86400000 * 30,
    active: true,
    equipped: false,
    revoked: false,
    createdAt: pastDate(2000),
    updatedAt: pastDate(2000),
  });
  await assertFails(vipDeniedBatch.commit());

  // 4. Bob (VIP 3) purchases VIPDEC-000001 atomically -> SUCCEEDS & equips on users + publicProfiles
  const bobVipBatch = bobDb.batch();
  bobVipBatch.update(bobDb.collection("users").doc(BOB_UID), { coinsBalance: 7500, updatedAt: pastDate(1900) });
  bobVipBatch.set(bobDb.collection("user_virtual_items").doc("uvi_bob_vip_1"), {
    assignmentId: "uvi_bob_vip_1",
    userId: BOB_UID,
    itemId: "VIPDEC-000001",
    itemType: "vip_decoration",
    fileFormat: "gif",
    source: "store_purchase",
    coinsPaid: 2500,
    minVipTier: 3,
    permanent: false,
    expiresAtMillis: Date.now() + 86400000 * 30,
    active: true,
    equipped: false,
    revoked: false,
    createdAt: pastDate(1900),
    updatedAt: pastDate(1900),
  });
  await assertSucceeds(bobVipBatch.commit());

  const bobEquipBatch = bobDb.batch();
  bobEquipBatch.update(bobDb.collection("user_virtual_items").doc("uvi_bob_vip_1"), {
    equipped: true,
    updatedAt: pastDate(1800),
  });
  bobEquipBatch.update(bobDb.collection("users").doc(BOB_UID), {
    equippedVipDecorationId: "VIPDEC-000001",
    equippedVipDecorationUrl: "https://storage.googleapis.com/lala/vip_emperor.gif",
    updatedAt: pastDate(1800),
  });
  bobEquipBatch.update(bobDb.collection("publicProfiles").doc(BOB_UID), {
    equippedVipDecorationId: "VIPDEC-000001",
    equippedVipDecorationUrl: "https://storage.googleapis.com/lala/vip_emperor.gif",
    updatedAt: pastDate(1800),
  });
  await assertSucceeds(bobEquipBatch.commit());

  // 5. Alice purchases NAME-000001 atomically -> SUCCEEDS
  const aliceNameBatch = aliceDb.batch();
  aliceNameBatch.update(aliceDb.collection("users").doc(ALICE_UID), { coinsBalance: 4200, updatedAt: pastDate(1700) });
  aliceNameBatch.set(aliceDb.collection("user_virtual_items").doc("uvi_alice_name_1"), {
    assignmentId: "uvi_alice_name_1",
    userId: ALICE_UID,
    itemId: "NAME-000001",
    itemType: "name_decoration",
    fileFormat: "webp",
    source: "store_purchase",
    coinsPaid: 800,
    minVipTier: 0,
    permanent: false,
    expiresAtMillis: Date.now() + 86400000 * 30,
    active: true,
    equipped: false,
    revoked: false,
    createdAt: pastDate(1700),
    updatedAt: pastDate(1700),
  });
  await assertSucceeds(aliceNameBatch.commit());

  // 6. CEO removes NAME-000001 from store (status=removed, published=false, archived=true)
  await assertSucceeds(
    ceoDb.collection("virtual_items").doc("NAME-000001").update({
      status: "removed",
      published: false,
      archived: true,
      updatedAt: pastDate(1600),
    })
  );

  // 7. New purchase of removed item NAME-000001 MUST FAIL
  const removedPurchaseBatch = bobDb.batch();
  removedPurchaseBatch.update(bobDb.collection("users").doc(BOB_UID), { coinsBalance: 6700, updatedAt: pastDate(1500) });
  removedPurchaseBatch.set(bobDb.collection("user_virtual_items").doc("uvi_bob_removed_denied"), {
    assignmentId: "uvi_bob_removed_denied",
    userId: BOB_UID,
    itemId: "NAME-000001",
    itemType: "name_decoration",
    fileFormat: "webp",
    source: "store_purchase",
    coinsPaid: 800,
    minVipTier: 0,
    permanent: false,
    expiresAtMillis: Date.now() + 86400000 * 30,
    active: true,
    equipped: false,
    revoked: false,
    createdAt: pastDate(1500),
    updatedAt: pastDate(1500),
  });
  await assertFails(removedPurchaseBatch.commit());

  // 8. Alice's PREVIOUSLY PURCHASED NAME-000001 is PRESERVED and remains equippable!
  const aliceEquipBatch = aliceDb.batch();
  aliceEquipBatch.update(aliceDb.collection("user_virtual_items").doc("uvi_alice_name_1"), {
    equipped: true,
    updatedAt: pastDate(1400),
  });
  aliceEquipBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    equippedNameDecorationId: "NAME-000001",
    equippedNameDecorationUrl: "https://storage.googleapis.com/lala/name_royal.webp",
    updatedAt: pastDate(1400),
  });
  aliceEquipBatch.update(aliceDb.collection("publicProfiles").doc(ALICE_UID), {
    equippedNameDecorationId: "NAME-000001",
    equippedNameDecorationUrl: "https://storage.googleapis.com/lala/name_royal.webp",
    updatedAt: pastDate(1400),
  });
  await assertSucceeds(aliceEquipBatch.commit());

  // 9. Expired user_virtual_items record CANNOT be equipped by owner
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("user_virtual_items").doc("uvi_alice_expired").set({
      assignmentId: "uvi_alice_expired",
      userId: ALICE_UID,
      itemId: "ROOM-000001",
      itemType: "room_decoration",
      fileFormat: "png",
      source: "store_purchase",
      coinsPaid: 600,
      minVipTier: 0,
      permanent: false,
      expiresAtMillis: Date.now() - 60000,
      active: true,
      equipped: false,
      revoked: false,
      createdAt: pastDate(5000),
      updatedAt: pastDate(5000),
    });
  });
  await assertFails(
    aliceDb.collection("user_virtual_items").doc("uvi_alice_expired").update({
      equipped: true,
      updatedAt: pastDate(1000),
    })
  );
});

test("Phase 9: Notification history categories, cross-user social notifications, and clean direct messaging rules", async () => {
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const unauth = testEnv.unauthenticatedContext().firestore();
  const now = pastDate(3000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    for (const [uid, name, lalaId, role] of [
      [ALICE_UID, "Alice", "90001", "user"],
      [BOB_UID, "Bob", "90002", "user"],
      [CEO_UID, "CEO", "90000", "ceo"],
    ]) {
      await adminDb.collection("users").doc(uid).set({
        userId: uid,
        lalaId,
        displayName: name,
        countryCode: "PK",
        role,
        coinsBalance: 5000,
        createdAt: now,
        updatedAt: now,
      });
    }
  });

  // 1. Cross-user non-official Phase 9 notifications succeed for all social/live/gift/invite/call categories
  const phase9Categories = [
    ["follow_alice_bob", "new_follower", "New Follower", "Alice started following you."],
    ["live_room1_bob", "live_started", "Alice is Live Now", "Tap to join the live broadcast."],
    ["gift_tx1_bob", "gift_received", "Gift Received", "Alice sent you Rose x1."],
    ["sinv_1_bob", "audio_room_invite", "Audio Room Invitation", "Alice invited you to Seat #2."],
    ["call_1_bob", "video_call_request", "Video Call Request", "Alice is calling you."],
  ];
  for (const [docId, category, title, body] of phase9Categories) {
    await assertSucceeds(
      aliceDb.collection("users").doc(BOB_UID).collection("notifications").doc(docId).set({
        userId: BOB_UID,
        category,
        title,
        body,
        verifiedOfficial: false,
        read: false,
        createdAt: pastDate(2000),
      })
    );
  }

  // 2. Owner can write own VIP notification and CEO can write official admin/VIP notifications
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("notifications").doc("vip_bob_self").set({
      userId: BOB_UID,
      category: "vip_notification",
      title: "VIP Activated",
      body: "VIP Gold is active for 30 days.",
      verifiedOfficial: false,
      read: false,
      createdAt: pastDate(1900),
    })
  );
  await assertSucceeds(
    ceoDb.collection("users").doc(BOB_UID).collection("notifications").doc("admin_ann_1").set({
      userId: BOB_UID,
      category: "admin_announcement",
      title: "Official Platform Update",
      body: "New live room audio stability enhancements are live.",
      verifiedOfficial: true,
      read: false,
      createdAt: pastDate(1800),
    })
  );

  // 3. Regular user CANNOT spoof verifiedOfficial=true on another user's notification
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("notifications").doc("spoof_official").set({
      userId: BOB_UID,
      category: "admin_announcement",
      title: "Fake Official",
      body: "Spoofed notice",
      verifiedOfficial: true,
      read: false,
      createdAt: pastDate(1700),
    })
  );

  // 4. Unknown notification category is rejected
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("notifications").doc("bad_cat").set({
      userId: BOB_UID,
      category: "unknown_spam_category",
      title: "Spam",
      body: "Invalid category",
      verifiedOfficial: false,
      read: false,
      createdAt: pastDate(1600),
    })
  );

  // 5. Owner can read and mark notifications read; other users & unauthenticated clients cannot read/update
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).collection("notifications").doc("follow_alice_bob").get());
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("notifications").doc("follow_alice_bob").update({
      read: true,
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("notifications").doc("follow_alice_bob").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("notifications").doc("follow_alice_bob").update({
      read: true,
    })
  );
  await assertFails(unauth.collection("users").doc(BOB_UID).collection("notifications").doc("follow_alice_bob").get());

  // 6. Direct conversation atomic batch messaging + read/unread metadata + system message rejection
  const convId = "conv_phase9_alice_bob";
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      participantUids: [ALICE_UID, BOB_UID],
      peerName: "Bob",
      peerLalaId: "5000002",
      isGroup: false,
      lastMessage: "Hey Bob!",
      lastSenderUid: ALICE_UID,
      lastReadBy: [ALICE_UID],
      typingUids: [],
      createdAt: pastDate(1500),
      updatedAt: pastDate(1500),
    })
  );

  // 7. System message injection into normal chat thread MUST FAIL
  await assertFails(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_sys_denied").set({
      convId,
      participantUids: [ALICE_UID, BOB_UID],
      senderUid: ALICE_UID,
      senderName: "Alice",
      text: "System banner",
      msgType: "system",
      deliveryStatus: "sent",
      createdAt: pastDate(1400),
    })
  );

  // 8. Atomic batch: send clean text message + update conversation lastSenderUid/lastReadBy
  const sendBatch = aliceDb.batch();
  sendBatch.set(aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_clean_1"), {
    convId,
    participantUids: [ALICE_UID, BOB_UID],
    senderUid: ALICE_UID,
    senderName: "Alice",
    text: "Hello Bob!",
    msgType: "text",
    deliveryStatus: "sent",
    createdAt: pastDate(1300),
  });
  sendBatch.update(aliceDb.collection("conversations").doc(convId), {
    lastMessage: "Hello Bob!",
    lastSenderUid: ALICE_UID,
    lastReadBy: [ALICE_UID],
    typingUids: [],
    updatedAt: pastDate(1300),
  });
  await assertSucceeds(sendBatch.commit());

  // 9. Bob marks message as read and adds himself to lastReadBy
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_clean_1").update({
      deliveryStatus: "read",
    })
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).update({
      lastReadBy: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(1200),
    })
  );
});

test("Phase 10: 10-Account End-to-End Production Verification (Live Video/Audio, Permanent Close, 4-Person Call, RBAC, Bans, 70/30 Gift Economy, Admin Sync, Store, Chat & Notifications)", async () => {
  const U_CEO = CEO_UID;
  const U_STAFF = "p10_staff_admin";
  const U_NEWHOST = "p10_new_host";
  const U_RADMIN = "p10_room_admin";
  const U_RMOD = "p10_room_mod";
  const U_G1 = "p10_guest_1";
  const U_G2 = "p10_guest_2";
  const U_G3 = "p10_guest_3";
  const U_G4 = "p10_guest_4";
  const U_BANNED = "p10_banned_user";

  const ceoDb = testEnv.authenticatedContext(U_CEO, { email: CEO_EMAIL, email_verified: true }).firestore();
  const staffDb = testEnv.authenticatedContext(U_STAFF, { email: "staff10@example.com", email_verified: true }).firestore();
  const hostDb = testEnv.authenticatedContext(U_NEWHOST, { email: "newhost10@example.com", email_verified: true }).firestore();
  const rAdminDb = testEnv.authenticatedContext(U_RADMIN, { email: "radmin10@example.com", email_verified: true }).firestore();
  const rModDb = testEnv.authenticatedContext(U_RMOD, { email: "rmod10@example.com", email_verified: true }).firestore();
  const g1Db = testEnv.authenticatedContext(U_G1, { email: "g1_10@example.com", email_verified: true }).firestore();
  const g2Db = testEnv.authenticatedContext(U_G2, { email: "g2_10@example.com", email_verified: true }).firestore();
  const g3Db = testEnv.authenticatedContext(U_G3, { email: "g3_10@example.com", email_verified: true }).firestore();
  const g4Db = testEnv.authenticatedContext(U_G4, { email: "g4_10@example.com", email_verified: true }).firestore();
  const bannedDb = testEnv.authenticatedContext(U_BANNED, { email: "banned10@example.com", email_verified: true }).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = pastDate(4000);

  // Seed all 10 distinct user accounts + delegated staff role + authoritative gift catalog + global config
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const accounts = [
      [U_CEO, "100000", "CEO Admin", "ceo", 100000],
      [U_STAFF, "100001", "Staff Ops", "user", 5000],
      [U_NEWHOST, "100002", "New Creator", "user", 1000],
      [U_RADMIN, "100003", "Room Admin", "user", 2000],
      [U_RMOD, "100004", "Room Mod", "user", 2000],
      [U_G1, "100005", "Guest One", "user", 5000],
      [U_G2, "100006", "Guest Two", "user", 10000],
      [U_G3, "100007", "Guest Three", "user", 10000],
      [U_G4, "100008", "Guest Four", "user", 3000],
      [U_BANNED, "100009", "Troublemaker", "user", 1000],
    ];
    for (const [uid, lalaId, displayName, role, coinsBalance] of accounts) {
      await db.collection("users").doc(uid).set({
        userId: uid,
        lalaId,
        displayName,
        countryCode: "PK",
        role,
        coinsBalance,
        withdrawalDiamonds: 0,
        rewardPointsBalance: 0,
        totalEarnedDiamonds: 0,
        receivedGiftsCount: 0,
        totalGiftedCoins: 0,
        userLevel: 1,
        wealthLevel: 1,
        charmLevel: 1,
        vipTier: 0,
        createdAt: now,
        updatedAt: now,
      });
      await db.collection("publicProfiles").doc(uid).set({
        userId: uid,
        lalaId,
        displayName,
        vipTier: 0,
        online: true,
        updatedAt: now,
      });
    }
    await db.collection("giftCatalog").doc("gift_crown_1000").set({
      id: "gift_crown_1000",
      name: "Royal Crown",
      category: "Luxury",
      coinCost: 1000,
      emoji: "👑",
      effectLabel: "Royal Entrance",
      enabled: true,
      updatedAt: now,
    });
    await db.collection("appSettings").doc("global").set({
      appName: "Lala Live",
      announcementText: "Phase 10 Live",
      maintenanceMode: false,
      registrationOpen: true,
      twoFactorEnforced: false,
      minWithdrawalPoints: 15000,
      defaultAgencyCommission: 8,
      defaultHostCommission: 50,
      receiverRewardPercent: 70,
      platformSharePercent: 30,
      pointToCoinRate: 120,
      coinPackagesSummary: "1k | 5k",
      vipConfigSummary: "VIP 1-10",
      supportHours: "24/7",
      termsVersion: "2026.1",
      configVersion: 1,
      lastChangedDomain: "economy_settings",
      updatedByUid: U_CEO,
      updatedByName: "CEO Admin",
      updatedAt: now,
    });
  });

  // 1-3. New user creates both Video Live & Audio Party rooms and other accounts can immediately see them
  const videoRoomId = "p10_video_room";
  const audioRoomId = "p10_audio_room";
  await assertSucceeds(
    hostDb.collection("liveRooms").doc(videoRoomId).set({
      hostUid: U_NEWHOST,
      hostName: "New Creator",
      hostLalaId: "100002",
      hostCountry: "PK",
      title: "New Creator Video Live",
      category: "Music",
      language: "English",
      roomType: "video",
      seatCount: 4,
      privateRoom: false,
      pkActive: false,
      status: "live",
      viewerCount: 1,
      pointsEarned: 0,
      durationSeconds: 0,
      newFollowers: 0,
      lastHeartbeatMillis: Date.now(),
      endedAtMillis: 0,
      chatClearedAtMillis: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    hostDb.collection("liveRooms").doc(audioRoomId).set({
      hostUid: U_NEWHOST,
      hostName: "New Creator",
      hostLalaId: "100002",
      hostCountry: "PK",
      title: "New Creator Audio Party",
      category: "Chatting",
      language: "English",
      roomType: "voice_party",
      seatCount: 9,
      privateRoom: false,
      pkActive: false,
      status: "live",
      viewerCount: 1,
      pointsEarned: 0,
      durationSeconds: 0,
      newFollowers: 0,
      lastHeartbeatMillis: Date.now(),
      endedAtMillis: 0,
      chatClearedAtMillis: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  // Visibility from other accounts verified; unauthenticated reads denied
  const vSnap = await assertSucceeds(g1Db.collection("liveRooms").doc(videoRoomId).get());
  assert.equal(vSnap.data().status, "live");
  const aSnap = await assertSucceeds(g2Db.collection("liveRooms").doc(audioRoomId).get());
  assert.equal(aSnap.data().roomType, "voice_party");
  await assertFails(unauthDb.collection("liveRooms").doc(videoRoomId).get());

  // 7-9. 4-Person Video Call Seats (Host + 3 Guests) & Audio Seat Invitation + Accept
  for (const [seatNum, occUid, occName] of [
    [1, U_NEWHOST, "New Creator"],
    [2, U_G1, "Guest One"],
    [3, U_G2, "Guest Two"],
    [4, U_G3, "Guest Three"],
  ]) {
    await assertSucceeds(
      hostDb.collection("liveRooms").doc(videoRoomId).collection("seats").doc(`seat_${seatNum}`).set({
        roomId: videoRoomId,
        hostUid: U_NEWHOST,
        seatNumber: seatNum,
        occupantUid: occUid,
        occupantName: occName,
        videoEnabled: true,
        muted: false,
        locked: false,
        updatedAt: now,
      })
    );
  }
  await assertSucceeds(
    hostDb.collection("liveRooms").doc(audioRoomId).collection("seats").doc("seat_2").set({
      roomId: audioRoomId,
      hostUid: U_NEWHOST,
      seatNumber: 2,
      occupantUid: "",
      occupantName: "",
      muted: false,
      locked: false,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    hostDb.collection("liveRooms").doc(audioRoomId).collection("seatInvitations").doc("inv_p10_g1").set({
      roomId: audioRoomId,
      roomTitle: "New Creator Audio Party",
      seatId: "seat_2",
      seatNumber: 2,
      hostUid: U_NEWHOST,
      hostName: "New Creator",
      targetUid: U_G1,
      targetName: "Guest One",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    g1Db.collection("liveRooms").doc(audioRoomId).collection("seatInvitations").doc("inv_p10_g1").update({
      status: "accepted",
      updatedAt: pastDate(3500),
    })
  );

  // 10-11. Owner appoints Room Admin & Mod; Room Admin bans Troublemaker (1m temp + lifetime); banned user blocked
  await assertSucceeds(
    hostDb.collection("liveRooms").doc(audioRoomId).collection("roles").doc(U_RADMIN).set({
      roomId: audioRoomId,
      targetUid: U_RADMIN,
      displayName: "Room Admin",
      role: "admin",
      assignedByUid: U_NEWHOST,
      canMuteUsers: true,
      canModerateChat: true,
      canRemoveUsers: true,
      canManageSeatRequests: true,
      canManageAnnouncements: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    hostDb.collection("liveRooms").doc(audioRoomId).collection("roles").doc(U_RMOD).set({
      roomId: audioRoomId,
      targetUid: U_RMOD,
      displayName: "Room Mod",
      role: "moderator",
      assignedByUid: U_NEWHOST,
      canMuteUsers: true,
      canModerateChat: true,
      canRemoveUsers: false,
      canManageSeatRequests: false,
      canManageAnnouncements: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  // Regular user cannot appoint roles; Moderator without canRemoveUsers cannot ban
  await assertFails(
    g4Db.collection("liveRooms").doc(audioRoomId).collection("roles").doc(U_G4).set({
      roomId: audioRoomId,
      targetUid: U_G4,
      displayName: "Guest Four",
      role: "admin",
      assignedByUid: U_G4,
      canMuteUsers: true,
      canModerateChat: true,
      canRemoveUsers: true,
      canManageSeatRequests: true,
      canManageAnnouncements: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    rModDb.collection("liveRooms").doc(audioRoomId).collection("bans").doc(U_BANNED).set({
      roomId: audioRoomId,
      targetUid: U_BANNED,
      targetName: "Troublemaker",
      bannedByUid: U_RMOD,
      bannedByName: "Room Mod",
      bannedByRole: "moderator",
      durationKey: "1m",
      lifetime: false,
      expiresAtMillis: Date.now() + 60_000,
      reason: "Unauthorized ban",
      bannedAtMillis: Date.now(),
      createdAt: now,
      updatedAt: now,
    })
  );
  // Authorized Room Admin issues 1m ban -> Troublemaker blocked from room chat
  await assertSucceeds(
    rAdminDb.collection("liveRooms").doc(audioRoomId).collection("bans").doc(U_BANNED).set({
      roomId: audioRoomId,
      targetUid: U_BANNED,
      targetName: "Troublemaker",
      bannedByUid: U_RADMIN,
      bannedByName: "Room Admin",
      bannedByRole: "admin",
      durationKey: "1m",
      lifetime: false,
      expiresAtMillis: Date.now() + 60_000,
      reason: "Spamming",
      bannedAtMillis: Date.now(),
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bannedDb.collection("liveRooms").doc(audioRoomId).collection("messages").doc("msg_banned_blocked").set({
      roomId: audioRoomId,
      senderUid: U_BANNED,
      senderName: "Troublemaker",
      senderLevel: 1,
      type: "chat",
      text: "Should be blocked",
      createdAt: pastDate(3000),
    })
  );
  // Owner escalates to Lifetime ban; Troublemaker still cannot remove own ban
  await assertSucceeds(
    hostDb.collection("liveRooms").doc(audioRoomId).collection("bans").doc(U_BANNED).set({
      roomId: audioRoomId,
      targetUid: U_BANNED,
      targetName: "Troublemaker",
      bannedByUid: U_NEWHOST,
      bannedByName: "New Creator",
      bannedByRole: "owner",
      durationKey: "lifetime",
      lifetime: true,
      expiresAtMillis: 0,
      reason: "Repeated abuse",
      bannedAtMillis: Date.now(),
      createdAt: now,
      updatedAt: pastDate(2900),
    })
  );
  await assertFails(bannedDb.collection("liveRooms").doc(audioRoomId).collection("bans").doc(U_BANNED).delete());

  // 12-16. Atomic Gift Economy (Guest 2 sends 1,000-coin gift -> 700 host diamonds + 300 platform commission + ledger)
  const giftTxId = "p10_gift_tx_1";
  const giftTs = pastDate(2800);
  const giftBatch = g2Db.batch();
  giftBatch.update(g2Db.collection("users").doc(U_G2), {
    coinsBalance: 9000,
    totalGiftedCoins: 1000,
    userLevel: 2,
    wealthLevel: 2,
    updatedAt: giftTs,
  });
  giftBatch.update(g2Db.collection("users").doc(U_NEWHOST), {
    withdrawalDiamonds: 700,
    rewardPointsBalance: 700,
    totalEarnedDiamonds: 700,
    receivedGiftsCount: 1,
    charmLevel: 2,
    lastGiftDiamondTxId: giftTxId,
    updatedAt: giftTs,
  });
  giftBatch.set(g2Db.collection("diamondLedger").doc(giftTxId), {
    id: giftTxId,
    giftTxId,
    hostUid: U_NEWHOST,
    hostName: "New Creator",
    senderUid: U_G2,
    senderName: "Guest Two",
    roomId: videoRoomId,
    giftId: "gift_crown_1000",
    giftName: "Royal Crown",
    giftEmoji: "👑",
    quantity: 1,
    coinsSpent: 1000,
    diamondsAwarded: 700,
    platformShareCoins: 300,
    conversionPercent: 70,
    previousDiamonds: 0,
    newDiamonds: 700,
    sourceType: "live_gift",
    status: "credited",
    createdAtMillis: Date.now(),
    createdAt: giftTs,
  });
  giftBatch.set(g2Db.collection("giftDiamondProcessed").doc(giftTxId), {
    txId: giftTxId,
    hostUid: U_NEWHOST,
    senderUid: U_G2,
    sourceType: "live_gift",
    diamondsAwarded: 700,
    platformShareCoins: 300,
    processedAt: giftTs,
  });
  giftBatch.set(g2Db.collection("giftTransactions").doc(giftTxId), {
    senderUid: U_G2,
    senderName: "Guest Two",
    receiverUid: U_NEWHOST,
    receiverName: "New Creator",
    roomId: videoRoomId,
    sourceType: "live_gift",
    giftId: "gift_crown_1000",
    giftName: "Royal Crown",
    giftCategory: "Luxury",
    giftEmoji: "👑",
    quantity: 1,
    coinsSpent: 1000,
    receiverRewardPoints: 700,
    platformShareCoins: 300,
    agencyUid: "",
    agencyName: "",
    agencyCommissionRate: 0,
    agencyCommissionPoints: 0,
    createdAt: giftTs,
  });
  giftBatch.set(g2Db.collection("users").doc(U_G2).collection("walletTransactions").doc(`wt_${giftTxId}`), {
    userId: U_G2,
    type: "gift_sent",
    direction: "expense",
    title: "Sent Royal Crown x1 to New Creator",
    accountType: "Coins account",
    targetId: U_NEWHOST,
    amount: 1000,
    balanceAfter: 9000,
    status: "completed",
    createdAt: giftTs,
  });
  await assertSucceeds(giftBatch.commit());
  // Verify tampered 90/10 split is rejected
  const tamperedBatch = g2Db.batch();
  tamperedBatch.update(g2Db.collection("users").doc(U_G2), { coinsBalance: 8000, updatedAt: pastDate(2700) });
  tamperedBatch.update(g2Db.collection("users").doc(U_NEWHOST), {
    withdrawalDiamonds: 1600,
    rewardPointsBalance: 1600,
    totalEarnedDiamonds: 1600,
    receivedGiftsCount: 2,
    lastGiftDiamondTxId: "p10_gift_tampered",
    updatedAt: pastDate(2700),
  });
  tamperedBatch.set(g2Db.collection("giftTransactions").doc("p10_gift_tampered"), {
    senderUid: U_G2,
    senderName: "Guest Two",
    receiverUid: U_NEWHOST,
    receiverName: "New Creator",
    roomId: videoRoomId,
    sourceType: "live_gift",
    giftId: "gift_crown_1000",
    giftName: "Royal Crown",
    giftCategory: "Luxury",
    giftEmoji: "👑",
    quantity: 1,
    coinsSpent: 1000,
    receiverRewardPoints: 900,
    platformShareCoins: 100,
    agencyUid: "",
    agencyName: "",
    agencyCommissionRate: 0,
    agencyCommissionPoints: 0,
    createdAt: pastDate(2700),
  });
  await assertFails(tamperedBatch.commit());

  // 4. Permanent room closing by host (non-host cannot close host's room)
  await assertFails(
    g4Db.collection("liveRooms").doc(videoRoomId).update({
      status: "ended",
      endedAtMillis: Date.now(),
      updatedAt: pastDate(2600),
    })
  );
  await assertSucceeds(
    hostDb.collection("liveRooms").doc(videoRoomId).update({
      status: "ended",
      endedAtMillis: Date.now(),
      durationSeconds: 120,
      updatedAt: pastDate(2600),
    })
  );
  const closedSnap = await assertSucceeds(g1Db.collection("liveRooms").doc(videoRoomId).get());
  assert.equal(closedSnap.data().status, "ended");
  assert.ok(closedSnap.data().endedAtMillis > 0);

  // 17-21. Admin Panel Sync (Banner, Store Frame & Entrance Effect) + User Purchase & Equip + Non-Admin Denied
  await assertSucceeds(
    ceoDb.collection("promoBanners").doc("p10_banner_1").set({
      title: "Phase 10 Grand Festival",
      subtitle: "Win Royal Frames",
      description: "Official global event",
      placement: "explore_top",
      actionTarget: "store",
      startDate: "2026-01-01",
      endDate: "2027-01-01",
      mediaType: "image",
      mediaUrl: "https://storage.googleapis.com/lala/festival_p10.png",
      thumbnailUrl: "https://storage.googleapis.com/lala/festival_p10.png",
      priority: 100,
      active: true,
      impressions: 0,
      clicks: 0,
      targetAudience: "all",
      createdByUid: U_CEO,
      createdAt: now,
      updatedAt: pastDate(2500),
    })
  );
  await assertFails(
    staffDb.collection("promoBanners").doc("p10_banner_unauth").set({
      title: "Unauthorized Banner",
      subtitle: "Hack",
      placement: "explore_top",
      actionTarget: "store",
      startDate: "2026-01-01",
      endDate: "2027-01-01",
      mediaType: "image",
      mediaUrl: "https://storage.googleapis.com/lala/hack.png",
      priority: 10,
      active: true,
      impressions: 0,
      clicks: 0,
      createdByUid: U_STAFF,
      createdAt: now,
      updatedAt: pastDate(2500),
    })
  );
  await assertSucceeds(
    ceoDb.collection("virtual_items").doc("FRAME-P10001").set({
      itemId: "FRAME-P10001",
      name: "Emerald Crown Frame",
      itemType: "profile_frame",
      category: "profile_frames",
      assetUrl: "https://storage.googleapis.com/lala/frame_emerald.webp",
      fileFormat: "webp",
      published: true,
      archived: false,
      status: "active",
      displayOrder: 1,
      minVipTier: 0,
      durationOptions: [{ optionId: "d30", label: "30 Days", durationDays: 30, priceCoins: 500, enabled: true }],
      createdAt: now,
      updatedAt: pastDate(2400),
    })
  );
  // Guest 3 buys & equips FRAME-P10001
  const storeBuyBatch = g3Db.batch();
  storeBuyBatch.update(g3Db.collection("users").doc(U_G3), { coinsBalance: 9500, updatedAt: pastDate(2300) });
  storeBuyBatch.set(g3Db.collection("user_virtual_items").doc("uvi_p10_g3_frame"), {
    assignmentId: "uvi_p10_g3_frame",
    userId: U_G3,
    itemId: "FRAME-P10001",
    itemType: "profile_frame",
    fileFormat: "webp",
    source: "store_purchase",
    coinsPaid: 500,
    minVipTier: 0,
    permanent: false,
    expiresAtMillis: Date.now() + 86400000 * 30,
    active: true,
    equipped: false,
    revoked: false,
    createdAt: pastDate(2300),
    updatedAt: pastDate(2300),
  });
  await assertSucceeds(storeBuyBatch.commit());

  // 23-25. Messaging, Notification History & Strict Cross-Account Isolation
  await assertSucceeds(
    g4Db.collection("users").doc(U_NEWHOST).collection("notifications").doc("p10_follow_g4").set({
      userId: U_NEWHOST,
      category: "new_follower",
      title: "New Follower",
      body: "Guest Four started following you.",
      verifiedOfficial: false,
      read: false,
      createdAt: pastDate(2200),
    })
  );
  await assertFails(g4Db.collection("users").doc(U_NEWHOST).collection("notifications").doc("p10_follow_g4").get());
  await assertSucceeds(hostDb.collection("users").doc(U_NEWHOST).collection("notifications").doc("p10_follow_g4").get());
});

test("Agency Management System: Agency Badges approval workflow, Host Invites Accept/Reject, Single-Claim Referral Attributions & Review Mode", async () => {
  const OUTSIDER_UID = "outsider_agency_test_uid";
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const agencyDb = testEnv.authenticatedContext(ALICE_UID, { email: "agency@example.com", email_verified: true }).firestore();
  const hostDb = testEnv.authenticatedContext(BOB_UID, { email: "host@example.com", email_verified: true }).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID, { email: "outsider@example.com", email_verified: true }).firestore();
  const now = pastDate(4000);

  // 1. Seed approved agency for ALICE_UID and test reviewMode update
  await assertSucceeds(
    ceoDb.collection("agents").doc(ALICE_UID).set({
      agentUid: ALICE_UID,
      agencyName: "Global Agency",
      country: "Pakistan",
      agentLevel: "A3",
      commissionRate: 12,
      inviteCode: "GLOBAL12",
      status: "approved",
      hostCount: 0,
      subAgentCount: 0,
      earnedToday: 0,
      accumulatedEarnings: 0,
      enabled: true,
      reviewMode: "requires_review",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    agencyDb.collection("agents").doc(ALICE_UID).update({
      reviewMode: "auto_2h",
      updatedAt: pastDate(3000),
    })
  );
  await assertFails(
    outsiderDb.collection("agents").doc(ALICE_UID).update({
      reviewMode: "auto_approve",
      updatedAt: pastDate(2900),
    })
  );

  // 2. Agency Badge: Owner can only submit status='pending' (cannot self-approve); CEO approves -> publicly readable
  await assertFails(
    agencyDb.collection("agency_badges").doc(ALICE_UID).set({
      agencyUid: ALICE_UID,
      agencyName: "Global Agency",
      badgeText: "Royal Elite",
      status: "approved",
      modificationsThisMonth: 1,
      monthKey: "2026-12",
      updatedAt: now,
    })
  );
  await assertSucceeds(
    agencyDb.collection("agency_badges").doc(ALICE_UID).set({
      agencyUid: ALICE_UID,
      agencyName: "Global Agency",
      badgeText: "Royal Elite",
      status: "pending",
      modificationsThisMonth: 1,
      monthKey: "2026-12",
      updatedAt: now,
    })
  );
  // Outsider cannot read pending badge or forge a badge for ALICE_UID
  await assertFails(outsiderDb.collection("agency_badges").doc(ALICE_UID).get());
  await assertFails(
    outsiderDb.collection("agency_badges").doc(ALICE_UID).set({
      agencyUid: ALICE_UID,
      badgeText: "Spoof",
      status: "pending",
      modificationsThisMonth: 1,
    })
  );
  // CEO approves badge -> now readable by any signed-in user
  await assertSucceeds(
    ceoDb.collection("agency_badges").doc(ALICE_UID).update({
      status: "approved",
      reviewedByUid: CEO_UID,
      approvedAtMillis: Date.now() - 1000,
    })
  );
  await assertSucceeds(outsiderDb.collection("agency_badges").doc(ALICE_UID).get());

  // 3. Host Invites: Agency sends pending invite -> Host reads & accepts; outsider denied
  await assertSucceeds(
    agencyDb.collection("host_invites").doc("inv_001").set({
      agencyUid: ALICE_UID,
      agencyName: "Global Agency",
      agencyCode: "GLOBAL12",
      invitedByUid: ALICE_UID,
      hostUid: BOB_UID,
      hostName: "Host Bob",
      hostLalaId: "26640854",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(outsiderDb.collection("host_invites").doc("inv_001").get());
  await assertSucceeds(hostDb.collection("host_invites").doc("inv_001").get());
  await assertFails(outsiderDb.collection("host_invites").doc("inv_001").update({ status: "accepted" }));
  await assertSucceeds(
    hostDb.collection("host_invites").doc("inv_001").update({
      status: "accepted",
      respondedAtMillis: Date.now() - 500,
    })
  );

  // 4. Referral Attribution: Single-claim per user, immutable after claim
  await assertSucceeds(
    hostDb.collection("referral_attributions").doc(BOB_UID).set({
      userUid: BOB_UID,
      referrerAgentUid: ALICE_UID,
      referrerInviteCode: "GLOBAL12",
      parentAgencyUid: ALICE_UID,
      roleType: "host",
      createdAt: now,
    })
  );
  await assertFails(
    hostDb.collection("referral_attributions").doc(BOB_UID).update({ referrerAgentUid: OUTSIDER_UID })
  );
  await assertFails(
    outsiderDb.collection("referral_attributions").doc(BOB_UID).get()
  );
  await assertSucceeds(
    agencyDb.collection("referral_attributions").doc(BOB_UID).get()
  );
});

test("Project 7 Owner Financial Security: 6-Role Auth Matrix, Freeze Blocks on Gifts/Transfers/Withdrawals/Exchange, Private Investigations & Append-Only Audits", async () => {
  const OWNER_DB = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const UNVERIFIED_OWNER_DB = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: false }).firestore();
  const ORDINARY_ADMIN_UID = "ordinary_admin_uid";
  const AGENCY_OWNER_UID = "agency_owner_uid";
  const AGENT_UID = "agent_uid";
  const SELLER_UID = "seller_uid";
  const NORMAL_USER_UID = "normal_user_uid";

  const adminDb = testEnv.authenticatedContext(ORDINARY_ADMIN_UID, { email: "admin@lalalive.app", email_verified: true }).firestore();
  const agencyDb = testEnv.authenticatedContext(AGENCY_OWNER_UID, { email: "agency@lalalive.app", email_verified: true }).firestore();
  const agentDb = testEnv.authenticatedContext(AGENT_UID, { email: "agent@lalalive.app", email_verified: true }).firestore();
  const sellerDb = testEnv.authenticatedContext(SELLER_UID, { email: "seller@lalalive.app", email_verified: true }).firestore();
  const userDb = testEnv.authenticatedContext(NORMAL_USER_UID, { email: "user@lalalive.app", email_verified: true }).firestore();
  const now = pastDate(5000);

  // Seed 6 accounts + active staffRole for Ordinary Admin + active Coin Seller + active Agency
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("staffRoles").doc(ORDINARY_ADMIN_UID).set({
      uid: ORDINARY_ADMIN_UID,
      email: "admin@lalalive.app",
      displayName: "Ops Admin",
      active: true,
      permCoinManagement: true,
      permUserManagement: true,
      permReports: true,
      permAuditLogs: true,
      createdAt: now,
      updatedAt: now,
    });
    const baseDoc = (uid, lalaId, role) => ({
      userId: uid,
      lalaId,
      displayName: role,
      countryCode: "PK",
      role,
      accountStatus: "active",
      coinsBalance: 50000,
      tradableCoinsBalance: 20000,
      pointsBalance: 0,
      rewardPointsBalance: 30000,
      withdrawalDiamonds: 30000,
      frozenCoins: 0,
      frozenRechargeCoins: 0,
      frozenDiamonds: 0,
      frozenWithdrawalDiamonds: 0,
      financialFreezeActive: false,
      financialFreezeMode: "none",
      coinFreezeActive: false,
      diamondFreezeActive: false,
      completeFinancialFreeze: false,
      financialFreezeReason: "",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(NORMAL_USER_UID).set(baseDoc(NORMAL_USER_UID, "700001", "user"));
    await db.collection("users").doc(SELLER_UID).set(baseDoc(SELLER_UID, "700002", "coin_seller"));
    await db.collection("users").doc(AGENCY_OWNER_UID).set(baseDoc(AGENCY_OWNER_UID, "700003", "agency_owner"));
    await db.collection("users").doc(AGENT_UID).set(baseDoc(AGENT_UID, "700004", "agent"));
    await db.collection("users").doc(BOB_UID).set(baseDoc(BOB_UID, "700005", "host"));
    await db.collection("coinSellers").doc(SELLER_UID).set({
      sellerUid: SELLER_UID,
      sellerCode: "CS7002",
      displayName: "Seller Pro",
      coinBalance: 100000,
      active: true,
      createdAt: now,
      updatedAt: now,
    });
  });

  // 1. NON-OWNER ROLES (Ordinary Admin, Agency Owner, Agent, Coin Seller, Normal User, Unverified Owner) CANNOT freeze, create investigations, recover, or write audit logs
  const freezePayload = {
    freezeId: "frz_sec_001",
    targetUid: NORMAL_USER_UID,
    targetAppId: "700001",
    targetName: "user",
    targetAccountType: "user",
    ownerUid: CEO_UID,
    freezeMode: "freeze_all_coins",
    amountMode: "entire_available",
    assetType: "COINS",
    frozenCoinsAmount: 50000,
    frozenRechargeCoinsAmount: 0,
    frozenDiamondsAmount: 0,
    frozenWithdrawalDiamondsAmount: 0,
    status: "active",
    reason: "Suspected unauthorized coin activity",
    investigationCategory: "unauthorized_coin_transfer",
    investigationCaseId: "inv_sec_001",
    relatedTransactionId: "tx_100",
    unfreezeReason: "",
    unfrozenAtMillis: 0,
    createdAtMillis: Date.now() - 2000,
    createdAt: now,
    updatedAt: now,
  };
  for (const nonOwnerDb of [UNVERIFIED_OWNER_DB, adminDb, agencyDb, agentDb, sellerDb, userDb]) {
    await assertFails(nonOwnerDb.collection("financialFreezeRecords").doc("frz_sec_001").set(freezePayload));
    await assertFails(nonOwnerDb.collection("users").doc(NORMAL_USER_UID).update({
      coinFreezeActive: true,
      financialFreezeActive: true,
      financialFreezeMode: "freeze_all_coins",
      updatedAt: pastDate(1000),
    }));
  }

  // 2. VERIFIED OWNER CAN apply freeze, open private investigation, and write append-only audit log
  await assertSucceeds(OWNER_DB.collection("financialFreezeRecords").doc("frz_sec_001").set(freezePayload));
  await assertSucceeds(OWNER_DB.collection("users").doc(NORMAL_USER_UID).update({
    coinsBalance: 0,
    frozenCoins: 50000,
    financialFreezeActive: true,
    financialFreezeMode: "freeze_all_coins",
    coinFreezeActive: true,
    financialFreezeReason: "Suspected unauthorized coin activity",
    updatedAt: pastDate(1500),
  }));
  await assertSucceeds(OWNER_DB.collection("financialInvestigations").doc("inv_sec_001").set({
    caseId: "inv_sec_001",
    targetUid: NORMAL_USER_UID,
    targetAppId: "700001",
    targetName: "user",
    targetAccountType: "user",
    ownerUid: CEO_UID,
    category: "unauthorized_coin_transfer",
    status: "under_review",
    restrictionStatus: "freeze_all_coins",
    reason: "Suspected unauthorized coin activity",
    internalNotes: "Owner private evidence note",
    relatedTransactionId: "tx_100",
    privateEvidenceUrls: ["https://storage.googleapis.com/private/proof1.png"],
    humanReviewRequired: true,
    createdAtMillis: Date.now() - 2000,
    updatedAtMillis: Date.now() - 2000,
    createdAt: now,
    updatedAt: now,
  }));
  await assertSucceeds(OWNER_DB.collection("ownerFinancialAuditLogs").doc("aud_sec_001").set({
    actionId: "aud_sec_001",
    ownerUid: CEO_UID,
    targetUid: NORMAL_USER_UID,
    targetAppId: "700001",
    actionType: "account_freeze",
    assetType: "COINS",
    amount: 50000,
    previousStatus: "none",
    newStatus: "freeze_all_coins",
    reason: "Suspected unauthorized coin activity",
    relatedTransactionId: "tx_100",
    idempotencyKey: "sec_001",
    createdAtMillis: Date.now() - 2000,
    createdAt: now,
  }));

  // 3. PRIVATE INVESTIGATION & AUDIT ISOLATION: Ordinary Admin & Target User CANNOT read private investigations or audit logs, and NO ONE (even CEO) can modify or delete audit logs!
  await assertFails(adminDb.collection("financialInvestigations").doc("inv_sec_001").get());
  await assertFails(userDb.collection("financialInvestigations").doc("inv_sec_001").get());
  await assertFails(adminDb.collection("ownerFinancialAuditLogs").doc("aud_sec_001").get());
  await assertFails(OWNER_DB.collection("ownerFinancialAuditLogs").doc("aud_sec_001").update({ reason: "Tampered" }));
  await assertFails(OWNER_DB.collection("ownerFinancialAuditLogs").doc("aud_sec_001").delete());
  await assertFails(OWNER_DB.collection("financialFreezeRecords").doc("frz_sec_001").delete());
  // Target user CAN read own freeze status record (without seeing private investigation notes)
  await assertSucceeds(userDb.collection("financialFreezeRecords").doc("frz_sec_001").get());

  // 4. FROZEN USER BLOCKS: Coin-frozen user CANNOT self-unfreeze, send gifts, send direct coins, or exchange gems->coins
  await assertFails(userDb.collection("users").doc(NORMAL_USER_UID).update({
    coinFreezeActive: false,
    financialFreezeActive: false,
    coinsBalance: 50000,
    frozenCoins: 0,
    updatedAt: pastDate(900),
  }));
  await assertFails(userDb.collection("directCoinTransfers").doc("dct_blocked_1").set({
    senderUid: NORMAL_USER_UID,
    senderName: "user",
    receiverUid: BOB_UID,
    receiverName: "host",
    coinsSent: 100,
    receiverWithdrawalPoints: 70,
    platformShareCoins: 30,
    receiverPercent: 70,
    platformPercent: 30,
    agencyUid: "",
    agencyName: "",
    monthKey: "2026-12",
    status: "completed",
    createdAtMillis: Date.now() - 1000,
    createdAt: pastDate(1000),
  }));
  await assertFails(userDb.collection("exchange_transactions").doc("exch_blocked_1").set({
    userId: NORMAL_USER_UID,
    gemsSpent: 1000,
    coinsCredited: 1000,
    targetWalletType: "user_coins",
    status: "completed",
    createdAt: pastDate(1000),
  }));

  // Ordinary Admin with permCoinManagement CANNOT override a frozen account's coinsBalance!
  await assertFails(adminDb.collection("users").doc(NORMAL_USER_UID).update({
    coinsBalance: 10000,
    updatedAt: pastDate(800),
  }));

  // 5. DIAMOND FREEZE BLOCKS WITHDRAWALS
  await assertSucceeds(OWNER_DB.collection("users").doc(NORMAL_USER_UID).update({
    withdrawalDiamonds: 0,
    rewardPointsBalance: 0,
    frozenDiamonds: 30000,
    frozenWithdrawalDiamonds: 30000,
    diamondFreezeActive: true,
    completeFinancialFreeze: true,
    financialFreezeMode: "complete_financial_freeze",
    updatedAt: pastDate(700),
  }));
  await assertFails(userDb.collection("withdrawalRequests").doc("wd_blocked_1").set({
    userId: NORMAL_USER_UID,
    userName: "user",
    amountPoints: 1000,
    payoutMethod: "USDT",
    accountHint: "TRC20-ABC",
    status: "pending",
    createdAt: pastDate(500),
    updatedAt: pastDate(500),
  }));
  // Coin seller cannot bypass complete financial freeze to credit a completely frozen recipient
  await assertFails(sellerDb.collection("users").doc(NORMAL_USER_UID).update({
    coinsBalance: 5000,
    updatedAt: pastDate(400),
  }));

  // 6. OWNER RECOVERY RECORDS & POOL (Owner-only)
  await assertSucceeds(OWNER_DB.collection("financialRecoveryPool").doc("COINS").set({
    assetType: "COINS",
    availableBalance: 50000,
    totalRecovered: 50000,
    totalTransferred: 0,
    updatedAtMillis: Date.now() - 300,
    updatedAt: pastDate(300),
  }));
  await assertFails(adminDb.collection("financialRecoveryPool").doc("COINS").get());
  await assertSucceeds(OWNER_DB.collection("financialRecoveryRecords").doc("rec_sec_001").set({
    recoveryId: "rec_sec_001",
    ownerUid: CEO_UID,
    sourceUid: NORMAL_USER_UID,
    sourceAppId: "700001",
    sourceName: "user",
    originalTransactionId: "tx_100",
    assetType: "COINS",
    originalAmount: 50000,
    recoveredAmount: 50000,
    unrecoverableAmount: 0,
    transferredAmount: 0,
    partialRecovery: false,
    status: "recovered",
    reason: "Wrong account credit recovery",
    idempotencyKey: "rec_001",
    createdAtMillis: Date.now() - 250,
    createdAt: pastDate(250),
    updatedAt: pastDate(250),
  }));
  await assertFails(OWNER_DB.collection("financialRecoveryRecords").doc("rec_sec_001").delete());
});

test("Server-Authoritative PK Battle Security Rules: zero client score/winner/timer/queue/invite/user-lock tampering", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const carolUid = "carol_viewer_uid";
  const carolDb = testEnv.authenticatedContext(carolUid, { email: "carol@example.com", email_verified: true }).firestore();
  const ceoDb = testEnv.authenticatedContext(CEO_UID, { email: CEO_EMAIL, email_verified: true }).firestore();
  const now = pastDate(5000);

  // Seed server-written PK documents using Admin bypass (simulating Cloud Functions)
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "100101",
      displayName: "Host Alice",
      countryCode: "PK",
      role: "user",
      isInPk: true,
      activePkId: "pk_battle_001",
      createdAt: now,
      updatedAt: now,
    });
    await adminDb.collection("liveRooms").doc("room_pk_a").set({
      hostUid: ALICE_UID,
      hostName: "Host Alice",
      hostLalaId: "100101",
      hostCountry: "Pakistan",
      title: "Alice Live PK",
      category: "Chat",
      language: "English",
      roomType: "video",
      seatCount: 0,
      privateRoom: false,
      status: "live",
      pkActive: true,
      pkBattleId: "pk_battle_001",
      pkScoreHost: 100,
      pkScoreOpponent: 50,
      viewerCount: 12,
      pointsEarned: 0,
      durationSeconds: 60,
      newFollowers: 0,
      createdAt: now,
      updatedAt: now,
    });
    await adminDb.collection("pk_match_queue").doc(ALICE_UID).set({
      userId: ALICE_UID,
      liveRoomId: "room_pk_a",
      streamId: "lala_room_pk_a_host_alice_uid",
      status: "searching",
      joinedAtMillis: Date.now() - 2000,
    });
    await adminDb.collection("pk_invitations").doc("pinv_001").set({
      invitationId: "pinv_001",
      senderId: ALICE_UID,
      receiverId: BOB_UID,
      senderRoomId: "room_pk_a",
      receiverRoomId: "room_pk_b",
      status: "pending",
      durationSeconds: 300,
    });
    await adminDb.collection("pk_battles").doc("pk_battle_001").set({
      battleId: "pk_battle_001",
      hostAId: ALICE_UID,
      hostBId: BOB_UID,
      roomAId: "room_pk_a",
      roomBId: "room_pk_b",
      streamAId: "lala_room_pk_a_host_alice_uid",
      streamBId: "lala_room_pk_b_host_bob_uid",
      status: "active",
      scoreA: 100,
      scoreB: 50,
      durationSeconds: 300,
      winnerId: null,
    });
    await adminDb.collection("pk_battles").doc("pk_battle_001").collection("processedGifts").doc("gtx_1").set({
      txId: "gtx_1",
      delta: 100,
    });
  });

  // 1. Clients CANNOT create, update, or delete pk_battles (no score/winner/timer forgery!)
  await assertFails(aliceDb.collection("pk_battles").doc("pk_battle_001").update({ scoreA: 999999 }));
  await assertFails(bobDb.collection("pk_battles").doc("pk_battle_001").update({ winnerId: BOB_UID, status: "ended" }));
  await assertFails(carolDb.collection("pk_battles").doc("pk_fake").set({ status: "active", scoreA: 5000 }));
  await assertFails(ceoDb.collection("pk_battles").doc("pk_battle_001").update({ scoreA: 500 }));
  // Signed-in hosts & viewers CAN read pk_battles; unauthenticated CANNOT
  await assertSucceeds(aliceDb.collection("pk_battles").doc("pk_battle_001").get());
  await assertSucceeds(carolDb.collection("pk_battles").doc("pk_battle_001").get());
  await assertFails(unauthDb.collection("pk_battles").doc("pk_battle_001").get());
  // Internal processedGifts idempotency lock is completely hidden from clients
  await assertFails(aliceDb.collection("pk_battles").doc("pk_battle_001").collection("processedGifts").doc("gtx_1").get());
  await assertFails(aliceDb.collection("pk_battles").doc("pk_battle_001").collection("processedGifts").doc("gtx_2").set({ delta: 500 }));

  // 2. pk_match_queue: strictly server-only writes; owner & CEO can read; other users denied
  await assertSucceeds(aliceDb.collection("pk_match_queue").doc(ALICE_UID).get());
  await assertSucceeds(ceoDb.collection("pk_match_queue").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("pk_match_queue").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("pk_match_queue").doc(ALICE_UID).set({ userId: ALICE_UID, status: "searching" }));
  await assertFails(aliceDb.collection("pk_match_queue").doc(ALICE_UID).delete());

  // 3. pk_invitations: strictly server-only writes; sender, receiver, CEO can read; unrelated Carol denied
  await assertSucceeds(aliceDb.collection("pk_invitations").doc("pinv_001").get());
  await assertSucceeds(bobDb.collection("pk_invitations").doc("pinv_001").get());
  await assertFails(carolDb.collection("pk_invitations").doc("pinv_001").get());
  await assertFails(aliceDb.collection("pk_invitations").doc("pinv_001").update({ status: "accepted" }));
  await assertFails(bobDb.collection("pk_invitations").doc("pinv_forged").set({ senderId: BOB_UID, receiverId: ALICE_UID, status: "pending" }));

  // 4. Users CANNOT spoof their own (or another user's) activePkId / isInPk lock fields
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ isInPk: false, activePkId: null, updatedAt: pastDate(1000) }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ isInPk: false, updatedAt: pastDate(1000) }));

  // 5. Neither host nor viewer can create a room with pre-forged pkActive=true or mutate PK scores on liveRooms
  await assertFails(
    bobDb.collection("liveRooms").doc("room_pk_forged").set({
      hostUid: BOB_UID,
      hostName: "Bob",
      hostLalaId: "100102",
      hostCountry: "PK",
      title: "Forged PK",
      category: "Chat",
      language: "English",
      roomType: "video",
      seatCount: 0,
      privateRoom: false,
      status: "live",
      pkActive: true,
      pkScoreHost: 9999,
      viewerCount: 1,
      pointsEarned: 0,
      durationSeconds: 0,
      newFollowers: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("liveRooms").doc("room_pk_a").update({ pkScoreHost: 5000, updatedAt: pastDate(1000) }));
  await assertFails(carolDb.collection("liveRooms").doc("room_pk_a").update({ pkScoreOpponent: 5000, updatedAt: pastDate(1000) }));

  // 6. CEO CAN save valid PK global config (pkDefaultDurationSeconds & pkGiftScoreMultiplier) and invalid bounds are rejected
  await assertSucceeds(
    ceoDb.collection("appSettings").doc("global").set({
      appName: "Lala Live",
      maintenanceMode: false,
      minWithdrawalPoints: 10000,
      pkDefaultDurationSeconds: 300,
      pkGiftScoreMultiplier: 1.5,
      updatedByUid: CEO_UID,
      updatedAt: pastDate(900),
    })
  );
  await assertFails(
    ceoDb.collection("appSettings").doc("global").update({
      pkDefaultDurationSeconds: 10, // below 60s minimum
      updatedByUid: CEO_UID,
      updatedAt: pastDate(800),
    })
  );
});

test("Self-gifting atomic 70/30 settlement, Moments feedVersion 2 & Party liveRoom start/end", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const now = pastDate(3000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const admin = ctx.firestore();
    await admin.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      lalaId: "700001",
      displayName: "Alice Host",
      email: "alice@example.com",
      role: "user",
      accountStatus: "active",
      coinsBalance: 5000,
      withdrawalDiamonds: 100,
      rewardPointsBalance: 100,
      totalEarnedDiamonds: 100,
      totalGiftedCoins: 0,
      receivedGiftsCount: 0,
      userLevel: 1,
      wealthLevel: 1,
      charmLevel: 1,
      createdAt: pastDate(60000),
      updatedAt: pastDate(10000),
    });
  });

  // 1. Atomic coin-backed self-gift (1000 coins -> 700 diamonds, 300 platform share) MUST SUCCEED
  const selfTxId = "gift_self_valid_001";
  const batch = aliceDb.batch();
  batch.update(aliceDb.collection("users").doc(ALICE_UID), {
    coinsBalance: 4000,
    totalGiftedCoins: 1000,
    userLevel: 2,
    wealthLevel: 2,
    withdrawalDiamonds: 800,
    rewardPointsBalance: 800,
    totalEarnedDiamonds: 800,
    receivedGiftsCount: 1,
    charmLevel: 2,
    lastGiftDiamondTxId: selfTxId,
    updatedAt: now,
  });
  batch.set(aliceDb.collection("diamondLedger").doc(selfTxId), {
    id: selfTxId,
    giftTxId: selfTxId,
    hostUid: ALICE_UID,
    hostName: "Alice Host",
    senderUid: ALICE_UID,
    senderName: "Alice Host",
    roomId: "",
    giftId: "gift_rose",
    giftName: "Rose",
    giftEmoji: "🌹",
    quantity: 1,
    coinsSpent: 1000,
    diamondsAwarded: 700,
    platformShareCoins: 300,
    conversionPercent: 70,
    previousDiamonds: 100,
    newDiamonds: 800,
    sourceType: "live_room",
    status: "credited",
    createdAtMillis: Date.now() - 2000,
    createdAt: now,
  });
  batch.set(aliceDb.collection("giftTransactions").doc(selfTxId), {
    senderUid: ALICE_UID,
    senderName: "Alice Host",
    receiverUid: ALICE_UID,
    receiverName: "Alice Host",
    roomId: "",
    sourceType: "live_room",
    giftId: "gift_rose",
    giftName: "Rose",
    giftCategory: "Hot",
    giftEmoji: "🌹",
    quantity: 1,
    coinsSpent: 1000,
    receiverRewardPoints: 700,
    platformShareCoins: 300,
    agencyUid: "",
    agencyName: "",
    agencyCommissionRate: 0,
    agencyCommissionPoints: 0,
    createdAt: now,
  });
  await assertSucceeds(batch.commit());

  // 2. Forged self-gift (forging diamonds without deducting coins) MUST FAIL
  const badTxId = "gift_self_forged_002";
  const badBatch = aliceDb.batch();
  badBatch.update(aliceDb.collection("users").doc(ALICE_UID), {
    coinsBalance: 4000, // did NOT deduct 1000 coins!
    withdrawalDiamonds: 1500,
    rewardPointsBalance: 1500,
    totalEarnedDiamonds: 1500,
    lastGiftDiamondTxId: badTxId,
    updatedAt: pastDate(1000),
  });
  badBatch.set(aliceDb.collection("diamondLedger").doc(badTxId), {
    id: badTxId,
    giftTxId: badTxId,
    hostUid: ALICE_UID,
    hostName: "Alice Host",
    senderUid: ALICE_UID,
    senderName: "Alice Host",
    roomId: "",
    giftId: "gift_rose",
    giftName: "Rose",
    giftEmoji: "🌹",
    quantity: 1,
    coinsSpent: 1000,
    diamondsAwarded: 700,
    platformShareCoins: 300,
    conversionPercent: 70,
    previousDiamonds: 800,
    newDiamonds: 1500,
    sourceType: "live_room",
    status: "credited",
    createdAtMillis: Date.now() - 1000,
    createdAt: pastDate(1000),
  });
  await assertFails(badBatch.commit());

  // 3. Moments post with feedVersion: 2 MUST SUCCEED
  await assertSucceeds(
    aliceDb.collection("squarePosts").doc("moment_v2_001").set({
      authorUid: ALICE_UID,
      authorName: "Alice Host",
      authorLalaId: "700001",
      authorCountry: "Pakistan",
      content: "Fresh camera moment",
      mediaType: "image",
      mediaUris: ["https://example.com/fresh.jpg"],
      topicTag: "Moments",
      visibility: "public",
      feedVersion: 2,
      likesCount: 0,
      likedByUids: [],
      commentsCount: 0,
      sharesCount: 0,
      sharedByUids: [],
      giftsCount: 0,
      giftCoinsTotal: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 4. Party Live Room with liveType: AUDIO, streamId & streamPublished: true MUST SUCCEED and end cleanly
  await assertSucceeds(
    aliceDb.collection("liveRooms").doc("party_room_fresh_01").set({
      hostUid: ALICE_UID,
      hostName: "Alice Host",
      hostLalaId: "700001",
      hostCountry: "Pakistan",
      title: "Evening Voice Party",
      category: "Chat",
      language: "Urdu",
      roomType: "voice_party",
      liveType: "AUDIO",
      streamId: "stream_party_room_fresh_01_alice",
      streamPublished: true,
      seatCount: 9,
      privateRoom: false,
      status: "live",
      pkActive: false,
      viewerCount: 1,
      pointsEarned: 0,
      durationSeconds: 0,
      newFollowers: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("liveRooms").doc("party_room_fresh_01").update({
      status: "ended",
      streamPublished: false,
      endedAtMillis: Date.now() - 500,
      updatedAt: pastDate(500),
    })
  );
});


/**
 * LALA LIVE — Controlled Staging Load & Stress Test (Local Firestore Staging Emulator ONLY).
 *
 * SAFETY GUARANTEE:
 * - Strictly targets the local Firestore Emulator (`FIRESTORE_EMULATOR_HOST`, default 127.0.0.1:8085)
 *   using isolated projectId `demo-lala-staging-loadtest`.
 * - NEVER connects to or pollutes the production Firestore database.
 * - Evaluates REAL `firestore.rules` on every simulated registration, Gmail login, home screen load,
 *   profile load, and 20-shard global banner analytics write.
 */

const fs = require("node:fs");
const path = require("node:path");
const { initializeTestEnvironment } = require("@firebase/rules-unit-testing");
const { evaluateBannerEligibility, selectBannerShardIndex } = require("../firebase-functions/settlement.logic");

const PROJECT_ID = "demo-lala-staging-loadtest";
const CEO_UID = "ceo_staging_001";
const CEO_EMAIL = "abudulrouf31@gmail.com";

const SIMULATED_USERS = Number(process.env.LOAD_USERS || 300);
const CONCURRENCY = Number(process.env.LOAD_CONCURRENCY || 60);

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function percentile(sortedArr, p) {
  if (!sortedArr.length) return 0;
  const idx = Math.min(sortedArr.length - 1, Math.max(0, Math.ceil((p / 100) * sortedArr.length) - 1));
  return sortedArr[idx];
}

async function runPhase(name, items, concurrency, workerFn) {
  const latencies = [];
  let errors = 0;
  let errorSamples = [];
  let cursor = 0;
  const phaseStart = process.hrtime.bigint();

  async function worker() {
    while (true) {
      const idx = cursor;
      cursor += 1;
      if (idx >= items.length) break;
      const opStart = process.hrtime.bigint();
      try {
        await workerFn(items[idx], idx);
      } catch (err) {
        errors += 1;
        if (errorSamples.length < 3) {
          errorSamples.push(String(err && err.message ? err.message : err));
        }
      } finally {
        const elapsedMs = Number(process.hrtime.bigint() - opStart) / 1e6;
        latencies.push(elapsedMs);
      }
    }
  }

  const workers = [];
  for (let w = 0; w < Math.min(concurrency, items.length); w += 1) {
    workers.push(worker());
  }
  await Promise.all(workers);

  const totalMs = Number(process.hrtime.bigint() - phaseStart) / 1e6;
  latencies.sort((a, b) => a - b);
  const avgMs = latencies.reduce((acc, v) => acc + v, 0) / Math.max(1, latencies.length);
  const p50Ms = percentile(latencies, 50);
  const p95Ms = percentile(latencies, 95);
  const p99Ms = percentile(latencies, 99);
  const peakMs = latencies.length ? latencies[latencies.length - 1] : 0;
  const rps = (items.length / Math.max(1, totalMs)) * 1000;

  return {
    name,
    ops: items.length,
    concurrency: Math.min(concurrency, items.length),
    durationMs: Number(totalMs.toFixed(1)),
    rps: Number(rps.toFixed(1)),
    avgMs: Number(avgMs.toFixed(2)),
    p50Ms: Number(p50Ms.toFixed(2)),
    p95Ms: Number(p95Ms.toFixed(2)),
    p99Ms: Number(p99Ms.toFixed(2)),
    peakMs: Number(peakMs.toFixed(2)),
    errors,
    errorRatePct: Number(((errors / Math.max(1, items.length)) * 100).toFixed(3)),
    errorSamples,
  };
}

async function main() {
  if (!process.env.FIRESTORE_EMULATOR_HOST) {
    throw new Error("Refusing to run load test without FIRESTORE_EMULATOR_HOST (staging emulator only).");
  }

  const rulesPath = path.resolve(__dirname, "../../firestore.rules");
  const rules = fs.readFileSync(rulesPath, "utf8");

  const testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });

  const cpuStart = process.cpuUsage();
  const wallStart = process.hrtime.bigint();

  try {
    await testEnv.clearFirestore();

    // Seed staging baseline via CEO context (global banners, appSettings, liveRooms)
    const ceoDb = testEnv.authenticatedContext(CEO_UID, {
      email: CEO_EMAIL,
      email_verified: true,
    }).firestore();
    const seedNow = new Date(Date.now() - 5000);

    await ceoDb.collection("appSettings").doc("global").set({
      appName: "LALA LIVE",
      announcementText: "Staging 10M Load Test",
      maintenanceMode: false,
      registrationOpen: true,
      twoFactorEnforced: false,
      minWithdrawalPoints: 10000,
      defaultAgencyCommission: 12,
      defaultHostCommission: 50,
      coinPackagesSummary: "1000, 5000, 10000",
      vipConfigSummary: "VIP 1-10",
      supportHours: "24/7",
      termsVersion: "2026.11-v1",
      updatedByUid: CEO_UID,
      updatedAt: seedNow,
    });

    const placements = ["all", "all", "explore_top", "party_banner", "square_top", "all"];
    for (let i = 0; i < placements.length; i += 1) {
      await ceoDb.collection("promoBanners").doc(`banner_stage_${i + 1}`).set({
        title: `Global Campaign ${i + 1}`,
        subtitle: "Instant CEO Delivery",
        description: "Staging load-tested banner",
        placement: placements[i],
        placements: [placements[i]],
        actionTarget: i % 2 === 0 ? "virtual_store" : "ranking",
        startDate: "2026-11-01",
        endDate: "2027-12-31",
        active: true,
        published: true,
        priority: 100 - i * 10,
        targetAudience: "all",
        impressions: 0,
        clicks: 0,
        createdByUid: CEO_UID,
        mediaType: i === 1 ? "video" : "image",
        mediaUrl: `https://cdn.lalalive.staging/banners/b_${i + 1}.${i === 1 ? "mp4" : "jpg"}`,
        autoPlay: true,
        promoCategory: "banner",
        createdAt: seedNow,
        updatedAt: seedNow,
      });
    }

    for (let r = 0; r < 12; r += 1) {
      const hostUid = `host_seed_${r + 1}`;
      const hostDb = testEnv.authenticatedContext(hostUid, {
        email: `${hostUid}@gmail.com`,
        email_verified: true,
      }).firestore();
      await hostDb.collection("liveRooms").doc(`room_stage_${r + 1}`).set({
        hostUid,
        hostName: `Host Star ${r + 1}`,
        hostLalaId: String(900000 + r),
        hostCountry: "Pakistan",
        title: `Live Party Lounge #${r + 1}`,
        category: "Singing",
        language: "English",
        roomType: r % 2 === 0 ? "video" : "voice_party",
        seatCount: 9,
        privateRoom: false,
        status: "live",
        pkActive: false,
        viewerCount: 25 + r * 7,
        pointsEarned: 0,
        durationSeconds: 120,
        newFollowers: 0,
        createdAt: seedNow,
        updatedAt: seedNow,
      });
    }

    // Build simulated user contexts (unique Gmail users)
    const users = [];
    for (let i = 0; i < SIMULATED_USERS; i += 1) {
      const uid = `load_user_${String(i + 1).padStart(4, "0")}`;
      const email = `lala.user.${i + 1}@gmail.com`;
      const db = testEnv.authenticatedContext(uid, {
        email,
        email_verified: true,
      }).firestore();
      users.push({ uid, email, lalaId: String(2000000 + i), db });
    }

    const phases = [];

    // Phase 1: Concurrent User Registration & Public Profile Bootstrap
    phases.push(
      await runPhase("1_Registration_ProfileBootstrap", users, CONCURRENCY, async (u) => {
        const now = new Date(Date.now() - 1000);
        const batch = u.db.batch();
        batch.set(u.db.collection("users").doc(u.uid), {
          userId: u.uid,
          lalaId: u.lalaId,
          displayName: `Star ${u.lalaId}`,
          email: u.email,
          countryCode: "PK",
          countryName: "Pakistan",
          bio: "LALA LIVE Member",
          gender: "unspecified",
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
          role: "user",
          agentActive: false,
          agencyName: "",
          agentLevel: "NONE",
          createdAt: now,
          updatedAt: now,
        });
        batch.set(u.db.collection("publicProfiles").doc(u.uid), {
          userId: u.uid,
          lalaId: u.lalaId,
          displayName: `Star ${u.lalaId}`,
          bio: "LALA LIVE Member",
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
        });
        await batch.commit();
      })
    );

    // Phase 2: Concurrent Gmail Login Session Hydration
    phases.push(
      await runPhase("2_GmailLogin_SessionHydration", users, CONCURRENCY, async (u) => {
        const [userDoc, settingsDoc] = await Promise.all([
          u.db.collection("users").doc(u.uid).get(),
          u.db.collection("appSettings").doc("global").get(),
        ]);
        if (!userDoc.exists || !settingsDoc.exists) {
          throw new Error("Missing profile or appSettings on login");
        }
      })
    );

    // Phase 3: Concurrent Home Screen Load + Global Banner Delivery Engine Evaluation
    phases.push(
      await runPhase("3_HomeScreen_RoomsAndGlobalBanners", users, CONCURRENCY, async (u) => {
        const [roomsSnap, bannersSnap] = await Promise.all([
          u.db.collection("liveRooms").where("privateRoom", "==", false).limit(20).get(),
          u.db.collection("promoBanners").where("active", "==", true).limit(30).get(),
        ]);
        const nowMs = Date.now();
        const eligible = bannersSnap.docs
          .map((d) => ({ id: d.id, ...d.data() }))
          .filter((b) => evaluateBannerEligibility(b, "explore_top", "all", nowMs).eligible)
          .sort((a, b) => (Number(b.priority) || 0) - (Number(a.priority) || 0));
        if (roomsSnap.empty || eligible.length < 4) {
          throw new Error(`Unexpected home feed count: rooms=${roomsSnap.size}, banners=${eligible.length}`);
        }
      })
    );

    // Phase 4: Concurrent Profile & Virtual Items Load
    phases.push(
      await runPhase("4_Profile_And_VirtualItemsLoad", users, CONCURRENCY, async (u) => {
        await Promise.all([
          u.db.collection("users").doc(u.uid).get(),
          u.db.collection("publicProfiles").doc(u.uid).get(),
          u.db.collection("user_virtual_items").where("userId", "==", u.uid).limit(30).get(),
        ]);
      })
    );

    // Phase 5: Concurrent 20-Shard Global Banner Click & Impression Burst
    const shardHits = new Map();
    phases.push(
      await runPhase("5_BannerAnalytics_20ShardBurst", users, CONCURRENCY, async (u) => {
        const shardIdx = selectBannerShardIndex("banner_stage_1", u.uid, 20);
        const shardId = `shard_${shardIdx}`;
        shardHits.set(shardId, (shardHits.get(shardId) || 0) + 1);
        await u.db
          .collection("promoBanners")
          .doc("banner_stage_1")
          .collection("analyticsShards")
          .doc(shardId)
          .set(
            {
              clicks: 1,
              impressions: 1,
              updatedAt: new Date(Date.now() - 500),
            },
            { merge: true }
          );
      })
    );

    const wallMs = Number(process.hrtime.bigint() - wallStart) / 1e6;
    const cpuDelta = process.cpuUsage(cpuStart);
    const mem = process.memoryUsage();

    const totalOps = phases.reduce((sum, p) => sum + p.ops, 0);
    const totalErrors = phases.reduce((sum, p) => sum + p.errors, 0);
    const overallRps = Number(((totalOps / Math.max(1, wallMs)) * 1000).toFixed(1));
    const overallAvgMs = Number(
      (phases.reduce((sum, p) => sum + p.avgMs * p.ops, 0) / Math.max(1, totalOps)).toFixed(2)
    );
    const overallPeakMs = Number(Math.max(...phases.map((p) => p.peakMs)).toFixed(2));
    const overallErrorRatePct = Number(((totalErrors / Math.max(1, totalOps)) * 100).toFixed(3));

    const summary = {
      environment: "Local Firestore Staging Emulator (Zero Production Impact)",
      simulatedUsers: SIMULATED_USERS,
      concurrentUsers: CONCURRENCY,
      totalOperations: totalOps,
      totalDurationMs: Number(wallMs.toFixed(1)),
      overallRps,
      avgLatencyMs: overallAvgMs,
      peakLatencyMs: overallPeakMs,
      totalErrors,
      errorRatePct: overallErrorRatePct,
      activeAnalyticsShardsUsed: shardHits.size,
      clientProcessTelemetry: {
        cpuUserMs: Number((cpuDelta.user / 1000).toFixed(1)),
        cpuSystemMs: Number((cpuDelta.system / 1000).toFixed(1)),
        rssMb: Number((mem.rss / (1024 * 1024)).toFixed(1)),
        heapUsedMb: Number((mem.heapUsed / (1024 * 1024)).toFixed(1)),
        heapTotalMb: Number((mem.heapTotal / (1024 * 1024)).toFixed(1)),
      },
      phases,
    };

    console.log("=== LALA LIVE STAGING LOAD & STRESS TEST REPORT ===");
    console.log(JSON.stringify(summary, null, 2));

    if (totalErrors > 0) {
      process.exitCode = 1;
    }
  } finally {
    await testEnv.cleanup();
  }
}

main().catch((err) => {
  console.error("Staging load test failed:", err);
  process.exit(1);
});

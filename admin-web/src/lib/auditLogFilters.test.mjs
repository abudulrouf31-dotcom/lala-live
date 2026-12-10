import test from "node:test";
import assert from "node:assert/strict";
import {
  classifyActivityType,
  matchesActivityType,
  matchesDateRange,
  parseDateRangeBounds,
} from "./auditLogFilters.ts";

function makeRecord(overrides = {}) {
  return {
    id: "log_1",
    source: "admin_audit_logs",
    category: "financial",
    actorUid: "ceo_1",
    actorName: "CEO",
    actorRole: "ceo",
    actionType: "general_update",
    affectedUserId: "u_1",
    agencyId: "",
    targetResourceId: "res_1",
    financialOperation: true,
    previousValue: "",
    newValue: "",
    reason: "",
    summary: "",
    createdAtMillis: new Date(2026, 10, 15, 12, 0, 0).getTime(),
    ...overrides,
  };
}

test("classifies Recharge, Withdrawal, Commission, and Gift events accurately", () => {
  assert.equal(classifyActivityType(makeRecord({ actionType: "coin_seller_transfer", summary: "User recharge 50,000 coins" })), "recharge");
  assert.equal(classifyActivityType(makeRecord({ actionType: "ceo_add_coins", summary: "Manual coin top-up" })), "recharge");
  assert.equal(classifyActivityType(makeRecord({ actionType: "withdrawal_approved", summary: "Host JazzCash payout approved" })), "withdrawal");
  assert.equal(classifyActivityType(makeRecord({ source: "commissionAuditLogs", actionType: "monthly_settlement" })), "commission");
  assert.equal(classifyActivityType(makeRecord({ actionType: "send_moment_gift", summary: "Luxury gift sent in Moments" })), "gift");
  assert.equal(classifyActivityType(makeRecord({ actionType: "update_banner", summary: "Updated homepage hero banner" })), "other");

  const giftRec = makeRecord({ actionType: "live_gift_credit" });
  assert.equal(matchesActivityType(giftRec, "all"), true);
  assert.equal(matchesActivityType(giftRec, "gift"), true);
  assert.equal(matchesActivityType(giftRec, "withdrawal"), false);
});

test("parses inclusive local date bounds and detects inverted ranges", () => {
  const bounds = parseDateRangeBounds("2026-11-10", "2026-11-20");
  assert.equal(bounds.isInverted, false);
  assert.equal(matchesDateRange(new Date(2026, 10, 10, 0, 0, 0, 0).getTime(), bounds), true);
  assert.equal(matchesDateRange(new Date(2026, 10, 20, 23, 59, 59, 999).getTime(), bounds), true);
  assert.equal(matchesDateRange(new Date(2026, 10, 9, 23, 59, 59, 999).getTime(), bounds), false);
  assert.equal(matchesDateRange(new Date(2026, 10, 21, 0, 0, 0, 0).getTime(), bounds), false);

  const inverted = parseDateRangeBounds("2026-11-25", "2026-11-10");
  assert.equal(inverted.isInverted, true);
  assert.equal(matchesDateRange(new Date(2026, 10, 15, 12, 0, 0).getTime(), inverted), false);
});

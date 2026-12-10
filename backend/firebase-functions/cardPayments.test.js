const test = require("node:test");
const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const {
  COIN_CARD_PACKAGES,
  findCoinCardPackage,
  verifyStripeWebhookSignature,
  evaluateCardPaymentCredit,
} = require("./cardPayments.logic");

test("findCoinCardPackage returns authoritative server catalog packages only", () => {
  assert.ok(COIN_CARD_PACKAGES.length >= 6);
  const pkg = findCoinCardPackage("coins_popular_41000");
  assert.ok(pkg);
  assert.equal(pkg.totalCoins, 42500);
  assert.equal(pkg.usdCents, 500);
  assert.equal(findCoinCardPackage("fake_free_100m_coins"), null);
});

test("verifyStripeWebhookSignature validates authentic HMAC-SHA256 signatures and rejects tampering", () => {
  const secret = "whsec_test_secret_1234567890";
  const payload = JSON.stringify({ id: "evt_123", type: "checkout.session.completed" });
  const nowSec = 1735689600;
  const sig = crypto
    .createHmac("sha256", secret)
    .update(`${nowSec}.${payload}`, "utf8")
    .digest("hex");

  const valid = verifyStripeWebhookSignature(payload, `t=${nowSec},v1=${sig}`, secret, 300, nowSec + 10);
  assert.equal(valid.valid, true);

  const tampered = verifyStripeWebhookSignature(
    payload.replace("evt_123", "evt_999"),
    `t=${nowSec},v1=${sig}`,
    secret,
    300,
    nowSec + 10
  );
  assert.equal(tampered.valid, false);
  assert.equal(tampered.reason, "signature_mismatch");

  const expired = verifyStripeWebhookSignature(
    payload,
    `t=${nowSec - 1000},v1=${sig}`,
    secret,
    300,
    nowSec
  );
  assert.equal(expired.valid, false);
  assert.equal(expired.reason, "timestamp_out_of_tolerance");
});

test("evaluateCardPaymentCredit enforces paid status, amount integrity, and strict idempotency", () => {
  const pendingOrder = {
    orderId: "ord_test_1",
    status: "pending",
    usdCents: 1000,
    totalCoins: 86000,
  };

  // Unpaid rejected
  const unpaid = evaluateCardPaymentCredit(pendingOrder, "unpaid", 1000);
  assert.equal(unpaid.shouldCredit, false);

  // Underpaid / tampered amount rejected
  const underpaid = evaluateCardPaymentCredit(pendingOrder, "paid", 500);
  assert.equal(underpaid.shouldCredit, false);
  assert.equal(underpaid.reason, "amount_mismatch");

  // Valid paid order ready to credit
  const ok = evaluateCardPaymentCredit(pendingOrder, "paid", 1000);
  assert.equal(ok.shouldCredit, true);
  assert.equal(ok.duplicate, false);
  assert.equal(ok.totalCoins, 86000);

  // Duplicate webhook / retry on already-credited order is an idempotent no-op
  const alreadyCredited = evaluateCardPaymentCredit(
    { ...pendingOrder, status: "credited" },
    "paid",
    1000
  );
  assert.equal(alreadyCredited.ok, true);
  assert.equal(alreadyCredited.shouldCredit, false);
  assert.equal(alreadyCredited.duplicate, true);
});

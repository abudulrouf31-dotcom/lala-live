const crypto = require("crypto");

/**
 * Authoritative server-side coin package catalog for Card Payments (Stripe Checkout).
 * Client apps only pass `packageId`; prices and coin amounts are NEVER trusted from clients.
 */
const COIN_CARD_PACKAGES = Object.freeze([
  {
    packageId: "coins_starter_8200",
    title: "Starter Pack",
    coins: 8200,
    bonusCoins: 0,
    totalCoins: 8200,
    usdCents: 100,
    displayPrice: "$1.00",
    badge: "",
  },
  {
    packageId: "coins_popular_41000",
    title: "Popular Pack",
    coins: 41000,
    bonusCoins: 1500,
    totalCoins: 42500,
    usdCents: 500,
    displayPrice: "$5.00",
    badge: "POPULAR",
  },
  {
    packageId: "coins_value_82000",
    title: "Value Pack",
    coins: 82000,
    bonusCoins: 4000,
    totalCoins: 86000,
    usdCents: 1000,
    displayPrice: "$10.00",
    badge: "+4K BONUS",
  },
  {
    packageId: "coins_vip_205000",
    title: "VIP Pack",
    coins: 205000,
    bonusCoins: 15000,
    totalCoins: 220000,
    usdCents: 2500,
    displayPrice: "$25.00",
    badge: "BEST VALUE",
  },
  {
    packageId: "coins_royal_410000",
    title: "Royal Pack",
    coins: 410000,
    bonusCoins: 40000,
    totalCoins: 450000,
    usdCents: 5000,
    displayPrice: "$50.00",
    badge: "+40K BONUS",
  },
  {
    packageId: "coins_crown_820000",
    title: "Crown Pack",
    coins: 820000,
    bonusCoins: 100000,
    totalCoins: 920000,
    usdCents: 10000,
    displayPrice: "$100.00",
    badge: "VIP CROWN",
  },
]);

function findCoinCardPackage(packageId) {
  const cleanId = String(packageId || "").trim();
  return COIN_CARD_PACKAGES.find((p) => p.packageId === cleanId) || null;
}

/**
 * Verifies a Stripe webhook `Stripe-Signature` header using HMAC-SHA256 + constant-time comparison
 * and timestamp replay protection (default 300s window).
 */
function verifyStripeWebhookSignature(
  rawBody,
  signatureHeader,
  webhookSecret,
  toleranceSec = 300,
  nowSec = Math.floor(Date.now() / 1000)
) {
  if (!webhookSecret || typeof webhookSecret !== "string") {
    return { valid: false, reason: "missing_webhook_secret" };
  }
  if (!signatureHeader || typeof signatureHeader !== "string") {
    return { valid: false, reason: "missing_signature_header" };
  }
  const payloadStr = Buffer.isBuffer(rawBody) ? rawBody.toString("utf8") : String(rawBody || "");
  const parts = signatureHeader.split(",").map((s) => s.trim());
  let timestamp = null;
  const v1Signatures = [];
  for (const part of parts) {
    const idx = part.indexOf("=");
    if (idx <= 0) continue;
    const key = part.slice(0, idx).trim();
    const val = part.slice(idx + 1).trim();
    if (key === "t") {
      const parsed = Number(val);
      if (Number.isFinite(parsed) && parsed > 0) timestamp = parsed;
    } else if (key === "v1" && val.length === 64) {
      v1Signatures.push(val);
    }
  }
  if (!timestamp || v1Signatures.length === 0) {
    return { valid: false, reason: "malformed_signature_header" };
  }
  if (Math.abs(nowSec - timestamp) > toleranceSec) {
    return { valid: false, reason: "timestamp_out_of_tolerance" };
  }
  const signedPayload = `${timestamp}.${payloadStr}`;
  const expectedHex = crypto
    .createHmac("sha256", webhookSecret)
    .update(signedPayload, "utf8")
    .digest("hex");
  const expectedBuf = Buffer.from(expectedHex, "hex");

  for (const candidateHex of v1Signatures) {
    try {
      const candidateBuf = Buffer.from(candidateHex, "hex");
      if (
        candidateBuf.length === expectedBuf.length &&
        crypto.timingSafeEqual(candidateBuf, expectedBuf)
      ) {
        return { valid: true, timestamp };
      }
    } catch (_) {
      // Ignore malformed hex candidate
    }
  }
  return { valid: false, reason: "signature_mismatch" };
}

/**
 * Pure idempotent decision engine for crediting coins on a card payment order.
 * Prevents duplicate credits, partial/tampered amount attacks, and unpaid status credits.
 */
function evaluateCardPaymentCredit(existingOrder, stripePaymentStatus, amountTotalCents) {
  if (!existingOrder || typeof existingOrder !== "object") {
    return { ok: false, shouldCredit: false, duplicate: false, reason: "order_not_found" };
  }
  if (existingOrder.status === "credited") {
    return {
      ok: true,
      shouldCredit: false,
      duplicate: true,
      totalCoins: Number(existingOrder.totalCoins || 0),
      reason: "already_credited",
    };
  }
  if (String(stripePaymentStatus || "").toLowerCase() !== "paid") {
    return {
      ok: false,
      shouldCredit: false,
      duplicate: false,
      reason: `payment_not_paid:${String(stripePaymentStatus || "unknown")}`,
    };
  }
  const expectedCents = Number(existingOrder.usdCents || 0);
  const paidCents = Number(amountTotalCents || 0);
  if (!Number.isFinite(expectedCents) || expectedCents <= 0 || !Number.isFinite(paidCents) || paidCents < expectedCents) {
    return {
      ok: false,
      shouldCredit: false,
      duplicate: false,
      reason: "amount_mismatch",
    };
  }
  const totalCoins = Math.floor(Number(existingOrder.totalCoins || 0));
  if (!Number.isFinite(totalCoins) || totalCoins <= 0) {
    return {
      ok: false,
      shouldCredit: false,
      duplicate: false,
      reason: "invalid_coin_amount",
    };
  }
  return {
    ok: true,
    shouldCredit: true,
    duplicate: false,
    totalCoins,
    paidCents,
    reason: "ready_to_credit",
  };
}

module.exports = {
  COIN_CARD_PACKAGES,
  findCoinCardPackage,
  verifyStripeWebhookSignature,
  evaluateCardPaymentCredit,
};

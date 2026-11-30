const test = require("node:test");
const assert = require("node:assert/strict");
const {
  buildMessagePushPayload,
  buildCallPushPayload,
  buildGiftPushPayload,
  buildHostLivePushPayload,
  buildSystemPushPayload,
  buildFcmMulticastMessage,
  chunkTokens,
  extractInvalidTokens,
  summarizeMessagePreview,
} = require("./notifications.logic");

test("summarizeMessagePreview handles voice, image, video, sticker, and text", () => {
  assert.equal(summarizeMessagePreview({ msgType: "voice", audioDurationSec: 14 }), "Voice message (14s)");
  assert.equal(summarizeMessagePreview({ msgType: "image", text: "[Photo]" }), "Sent a photo");
  assert.equal(summarizeMessagePreview({ msgType: "video", text: "[Video]" }), "Sent a video");
  assert.equal(summarizeMessagePreview({ msgType: "text", text: "Salam!" }), "Salam!");
});

test("buildMessagePushPayload builds deterministic eventId and lala_messages channel", () => {
  const payload = buildMessagePushPayload({
    convId: "conv_123",
    msgId: "msg_456",
    message: { senderUid: "u1", senderName: "Amina", msgType: "text", text: "Hello there" },
    nowMillis: 1700000000000,
  });
  assert.equal(payload.type, "message");
  assert.equal(payload.channelId, "lala_messages");
  assert.equal(payload.eventId, "msg_conv_123_msg_456");
  assert.equal(payload.convId, "conv_123");

  const msg = buildFcmMulticastMessage(["token_12345678901234567890"], payload);
  assert.equal(msg.notification.title, "Amina");
  assert.equal(msg.android.notification.channelId, "lala_messages");
  assert.equal(msg.android.notification.tag, "chat_conv_123");
});

test("buildCallPushPayload uses high-priority data-only push with 45s TTL", () => {
  const payload = buildCallPushPayload({
    callId: "call_99",
    call: { callerUid: "u1", callerName: "Zain", callType: "video" },
    nowMillis: 1700000000000,
  });
  assert.equal(payload.type, "call");
  assert.equal(payload.dataOnly, true);
  assert.equal(payload.priority, "high");

  const msg = buildFcmMulticastMessage(["token_12345678901234567890"], payload);
  assert.equal(msg.notification, undefined);
  assert.equal(msg.android.priority, "high");
  assert.equal(msg.android.ttl, 45000);
  assert.equal(msg.data.callType, "video");
});

test("buildGiftPushPayload, buildHostLivePushPayload, and buildSystemPushPayload produce valid channels", () => {
  const gift = buildGiftPushPayload({
    txId: "tx_7",
    gift: { senderUid: "u2", senderName: "Ali", giftName: "Sports Car", quantity: 2, coinsSpent: 2000 },
  });
  assert.equal(gift.channelId, "lala_gifts");
  assert.match(gift.body, /2x Sports Car/);

  const live = buildHostLivePushPayload({
    roomId: "room_55",
    room: { hostUid: "h1", hostName: "Sara", title: "Night Music", roomType: "video" },
  });
  assert.equal(live.channelId, "lala_host_live");
  assert.equal(live.roomId, "room_55");

  const sys = buildSystemPushPayload({
    notifId: "n_88",
    notif: { title: "CEO Announcement", body: "Bonus event live!", verifiedOfficial: true },
  });
  assert.equal(sys.channelId, "lala_system");
  assert.equal(sys.eventId, "sys_n_88");
});

test("chunkTokens deduplicates tokens and splits into batches of max 500", () => {
  const raw = [];
  for (let i = 0; i < 505; i++) raw.push(`valid_fcm_token_number_${String(i).padStart(4, "0")}`);
  raw.push("valid_fcm_token_number_0000"); // duplicate
  raw.push("short"); // invalid
  const chunks = chunkTokens(raw, 500);
  assert.equal(chunks.length, 2);
  assert.equal(chunks[0].length, 500);
  assert.equal(chunks[1].length, 5);
});

test("extractInvalidTokens identifies unregistered and invalid FCM tokens for pruning", () => {
  const tokens = ["tok_good_123456789012345", "tok_dead_123456789012345", "tok_bad_123456789012345"];
  const stale = extractInvalidTokens(tokens, {
    responses: [
      { success: true },
      { success: false, error: { code: "messaging/registration-token-not-registered" } },
      { success: false, error: { code: "messaging/invalid-registration-token" } },
    ],
  });
  assert.deepEqual(stale, ["tok_dead_123456789012345", "tok_bad_123456789012345"]);
});

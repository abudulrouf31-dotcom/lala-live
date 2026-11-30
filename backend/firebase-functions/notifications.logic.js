/**
 * Pure, deterministic FCM push notification builders & multicast helpers for LALA LIVE.
 * Covers all 5 notification categories:
 * - message (direct/group chat: text, voice, image, video, sticker)
 * - call (high-priority data-only audio/video incoming call alert)
 * - gift (luxury gift & diamond earnings alert)
 * - host_live (follower live stream alert)
 * - system (official announcements, CEO broadcasts, security, account updates)
 */

const MAX_FCM_MULTICAST_BATCH = 500;

const STALE_TOKEN_ERROR_CODES = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
  "messaging/mismatched-credential",
]);

function safeStr(val, maxLen = 200) {
  return String(val == null ? "" : val).trim().slice(0, maxLen);
}

function summarizeMessagePreview(msg) {
  const msgType = safeStr(msg.msgType || "text", 32).toLowerCase();
  const text = safeStr(msg.text || "", 180);
  switch (msgType) {
    case "voice":
    case "audio": {
      const secs = Math.max(0, Number(msg.audioDurationSec || 0));
      return secs > 0 ? `Voice message (${secs}s)` : "Sent a voice message";
    }
    case "image":
    case "photo":
      return text && text !== "[Photo]" ? `Photo: ${text}` : "Sent a photo";
    case "video":
      return text && text !== "[Video]" ? `Video: ${text}` : "Sent a video";
    case "sticker":
      return text ? `Sticker: ${text}` : "Sent a sticker";
    default:
      return text || "Sent you a message";
  }
}

function buildMessagePushPayload({ convId, msgId, message, nowMillis = Date.now() }) {
  const senderName = safeStr(message.senderName || "Someone", 60);
  const senderUid = safeStr(message.senderUid, 128);
  const body = summarizeMessagePreview(message);
  return {
    type: "message",
    channelId: "lala_messages",
    eventId: `msg_${safeStr(convId, 80)}_${safeStr(msgId, 80)}`,
    title: senderName,
    body,
    convId: safeStr(convId, 128),
    senderUid,
    senderName,
    sentAtMillis: String(nowMillis),
    deepRoute: `chat/${safeStr(convId, 128)}`,
    collapseKey: `chat_${safeStr(convId, 60)}`,
    dataOnly: false,
    priority: "high",
  };
}

function buildCallPushPayload({ callId, call, nowMillis = Date.now() }) {
  const callerName = safeStr(call.callerName || "LALA User", 60);
  const callType = safeStr(call.callType || "audio", 16).toLowerCase() === "video" ? "video" : "audio";
  const label = callType === "video" ? "Incoming Video Call" : "Incoming Audio Call";
  return {
    type: "call",
    channelId: "lala_calls",
    eventId: `call_${safeStr(callId, 100)}`,
    title: label,
    body: `${callerName} is calling you on LALA LIVE`,
    callId: safeStr(callId, 128),
    callType,
    senderUid: safeStr(call.callerUid, 128),
    senderName: callerName,
    sentAtMillis: String(nowMillis),
    deepRoute: `call/${safeStr(callId, 128)}`,
    collapseKey: `call_${safeStr(callId, 60)}`,
    // Data-only high-priority guarantees onMessageReceived fires in foreground, background & terminated states
    dataOnly: true,
    priority: "high",
    ttlSeconds: 45,
  };
}

function buildGiftPushPayload({ txId, gift, nowMillis = Date.now() }) {
  const senderName = safeStr(gift.senderName || "A fan", 60);
  const giftName = safeStr(gift.giftName || "Luxury Gift", 60);
  const qty = Math.max(1, Number(gift.quantity || 1));
  const coins = Math.max(0, Number(gift.coinsSpent || 0));
  return {
    type: "gift",
    channelId: "lala_gifts",
    eventId: `gift_${safeStr(txId, 100)}`,
    title: `Gift from ${senderName}`,
    body: `Sent ${qty}x ${giftName}${coins > 0 ? ` (${coins} coins)` : ""}`,
    roomId: safeStr(gift.roomId || "", 128),
    senderUid: safeStr(gift.senderUid || "", 128),
    senderName,
    giftName,
    coinAmount: String(coins),
    sentAtMillis: String(nowMillis),
    deepRoute: "wallet/diamonds",
    collapseKey: `gift_${safeStr(txId, 40)}`,
    dataOnly: false,
    priority: "normal",
  };
}

function buildHostLivePushPayload({ roomId, room, nowMillis = Date.now() }) {
  const hostName = safeStr(room.hostName || "Host", 60);
  const roomTitle = safeStr(room.title || "Live Stage", 90);
  const isParty = safeStr(room.roomType || "", 32) === "voice_party";
  return {
    type: "host_live",
    channelId: "lala_host_live",
    eventId: `live_${safeStr(roomId, 100)}`,
    title: `${hostName} is LIVE now`,
    body: isParty ? `Party Room: ${roomTitle}` : roomTitle,
    roomId: safeStr(roomId, 128),
    senderUid: safeStr(room.hostUid || "", 128),
    senderName: hostName,
    sentAtMillis: String(nowMillis),
    deepRoute: `live/${safeStr(roomId, 128)}`,
    collapseKey: `live_${safeStr(roomId, 60)}`,
    dataOnly: false,
    priority: "high",
  };
}

function buildSystemPushPayload({ notifId, notif, nowMillis = Date.now() }) {
  const title = safeStr(notif.title || "LALA LIVE Notice", 120);
  const body = safeStr(notif.body || "You have a new update.", 300);
  return {
    type: "system",
    channelId: "lala_system",
    eventId: `sys_${safeStr(notifId, 100)}`,
    title,
    body,
    senderUid: notif.verifiedOfficial ? "system_official" : "",
    sentAtMillis: String(nowMillis),
    deepRoute: "notifications",
    collapseKey: `sys_${safeStr(notifId, 50)}`,
    dataOnly: false,
    priority: "normal",
  };
}

function buildFcmMulticastMessage(tokens, payload) {
  const data = {
    type: payload.type,
    eventId: payload.eventId,
    title: payload.title,
    body: payload.body,
    sentAtMillis: payload.sentAtMillis,
    deepRoute: payload.deepRoute || "",
  };
  if (payload.convId) data.convId = payload.convId;
  if (payload.roomId) data.roomId = payload.roomId;
  if (payload.callId) data.callId = payload.callId;
  if (payload.callType) data.callType = payload.callType;
  if (payload.senderUid) data.senderUid = payload.senderUid;
  if (payload.senderName) data.senderName = payload.senderName;
  if (payload.giftName) data.giftName = payload.giftName;
  if (payload.coinAmount) data.coinAmount = payload.coinAmount;

  const message = {
    tokens,
    data,
    android: {
      priority: payload.priority === "high" ? "high" : "normal",
      collapseKey: payload.collapseKey,
      ...(payload.ttlSeconds ? { ttl: payload.ttlSeconds * 1000 } : {}),
    },
  };

  if (!payload.dataOnly) {
    message.notification = {
      title: payload.title,
      body: payload.body,
    };
    message.android.notification = {
      channelId: payload.channelId,
      tag: payload.collapseKey, // Prevents OS tray stacking duplicates for the same thread/event
      clickAction: "FLUTTER_NOTIFICATION_CLICK", // Ignored safely; Android defaults to launcher Activity with data extras
    };
    delete message.android.notification.clickAction;
  }

  return message;
}

function chunkTokens(tokens, batchSize = MAX_FCM_MULTICAST_BATCH) {
  const unique = Array.from(
    new Set(
      (tokens || [])
        .map((t) => safeStr(t, 512))
        .filter((t) => t.length >= 20)
    )
  );
  const chunks = [];
  for (let i = 0; i < unique.length; i += batchSize) {
    chunks.push(unique.slice(i, i + batchSize));
  }
  return chunks;
}

function extractInvalidTokens(tokens, batchResponse) {
  const stale = [];
  if (!batchResponse || !Array.isArray(batchResponse.responses)) return stale;
  batchResponse.responses.forEach((resp, idx) => {
    if (!resp.success && resp.error && STALE_TOKEN_ERROR_CODES.has(resp.error.code)) {
      if (tokens[idx]) stale.push(tokens[idx]);
    }
  });
  return stale;
}

module.exports = {
  MAX_FCM_MULTICAST_BATCH,
  STALE_TOKEN_ERROR_CODES,
  summarizeMessagePreview,
  buildMessagePushPayload,
  buildCallPushPayload,
  buildGiftPushPayload,
  buildHostLivePushPayload,
  buildSystemPushPayload,
  buildFcmMulticastMessage,
  chunkTokens,
  extractInvalidTokens,
};

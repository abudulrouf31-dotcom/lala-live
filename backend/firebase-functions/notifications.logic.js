/**
 * Pure, deterministic FCM push notification builders & multicast helpers for LALA LIVE.
 * Covers all Phase 9 notification categories:
 * - message (direct/group chat: text, voice, image, video, sticker — never system clutter)
 * - call (high-priority data-only audio/video incoming call alert)
 * - gift (luxury gift & diamond earnings alert)
 * - host_live (follower live stream started alert)
 * - new_follower (new follower alert)
 * - audio_room_invite (audio party seat invitation alert)
 * - vip_notification (VIP activation, renewal, grant, and expiration alert)
 * - system (official admin announcements, CEO broadcasts, security, account updates)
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

function buildFollowerPushPayload({ edgeId, follow, nowMillis = Date.now() }) {
  const followerName = safeStr(follow.followerName || "Someone", 60);
  const followerUid = safeStr(follow.followerUid || "", 128);
  return {
    type: "new_follower",
    channelId: "lala_followers",
    eventId: `follow_${safeStr(edgeId, 100)}`,
    title: "New Follower",
    body: `${followerName} started following you on LALA LIVE`,
    senderUid: followerUid,
    senderName: followerName,
    sentAtMillis: String(nowMillis),
    deepRoute: "social/followers",
    collapseKey: `follow_${safeStr(followerUid || edgeId, 50)}`,
    dataOnly: false,
    priority: "normal",
  };
}

function buildSeatInvitePushPayload({ roomId, inviteId, invite, nowMillis = Date.now() }) {
  const hostName = safeStr(invite.hostName || "Room Host", 60);
  const roomTitle = safeStr(invite.roomTitle || "Audio Party Room", 80);
  const seatNum = Math.max(1, Number(invite.seatNumber || 1));
  return {
    type: "audio_room_invite",
    channelId: "lala_room_invites",
    eventId: `sinv_${safeStr(inviteId, 100)}`,
    title: "Audio Room Invitation",
    body: `${hostName} invited you to Seat #${seatNum} in "${roomTitle}"`,
    roomId: safeStr(roomId || invite.roomId || "", 128),
    senderUid: safeStr(invite.hostUid || "", 128),
    senderName: hostName,
    sentAtMillis: String(nowMillis),
    deepRoute: `live/${safeStr(roomId || invite.roomId || "", 128)}`,
    collapseKey: `sinv_${safeStr(roomId || inviteId, 50)}`,
    dataOnly: false,
    priority: "high",
  };
}

function buildVipPushPayload({ userId, membership, nowMillis = Date.now() }) {
  const tier = Math.max(0, Number(membership.tier || 0));
  const tierName = safeStr(membership.tierName || (tier > 0 ? `VIP ${tier}` : "VIP Membership"), 60);
  const title = tier > 0 ? `${tierName} Activated` : "VIP Membership Updated";
  const body = tier > 0
    ? `Your ${tierName} privileges are active on LALA LIVE.`
    : "Your VIP membership status has been updated.";
  return {
    type: "vip_notification",
    channelId: "lala_vip",
    eventId: `vip_${safeStr(userId, 60)}_${tier}_${Math.floor(nowMillis / 60000)}`,
    title,
    body,
    senderUid: "system_official",
    sentAtMillis: String(nowMillis),
    deepRoute: "vip",
    collapseKey: `vip_${safeStr(userId, 50)}`,
    dataOnly: false,
    priority: "normal",
  };
}

function buildAdminAnnouncementPushPayload({ annId, announcement, nowMillis = Date.now() }) {
  const title = safeStr(announcement.title || "LALA LIVE Official Announcement", 120);
  const body = safeStr(announcement.body || announcement.summary || "Open LALA LIVE to view the latest announcement.", 300);
  return {
    type: "system",
    channelId: "lala_system",
    eventId: `ann_${safeStr(annId, 100)}`,
    title,
    body,
    senderUid: "system_official",
    sentAtMillis: String(nowMillis),
    deepRoute: "announcements",
    collapseKey: `ann_${safeStr(annId, 50)}`,
    dataOnly: false,
    priority: "high",
  };
}

function buildSystemPushPayload({ notifId, notif, nowMillis = Date.now() }) {
  const category = safeStr(notif.category || "system_message", 40).toLowerCase();
  const title = safeStr(notif.title || "LALA LIVE Notice", 120);
  const body = safeStr(notif.body || "You have a new update.", 300);

  let type = "system";
  let channelId = "lala_system";
  let deepRoute = "notifications";
  let priority = "normal";

  if (category === "new_follower" || category === "follow") {
    type = "new_follower";
    channelId = "lala_followers";
    deepRoute = "social/followers";
  } else if (category === "live_started" || category === "host_live") {
    type = "host_live";
    channelId = "lala_host_live";
    deepRoute = "explore";
    priority = "high";
  } else if (category === "gift_received" || category === "gift") {
    type = "gift";
    channelId = "lala_gifts";
    deepRoute = "wallet/diamonds";
  } else if (category === "audio_room_invite") {
    type = "audio_room_invite";
    channelId = "lala_room_invites";
    deepRoute = "party";
    priority = "high";
  } else if (category === "video_call_request") {
    type = "call";
    channelId = "lala_calls";
    deepRoute = "messages";
    priority = "high";
  } else if (category === "vip_notification" || category === "vip") {
    type = "vip_notification";
    channelId = "lala_vip";
    deepRoute = "vip";
  } else if (category === "admin_announcement" || category === "official_announcement") {
    type = "system";
    channelId = "lala_system";
    deepRoute = "announcements";
    priority = "high";
  }

  return {
    type,
    channelId,
    eventId: `sys_${safeStr(notifId, 100)}`,
    title,
    body,
    senderUid: notif.verifiedOfficial ? "system_official" : "",
    sentAtMillis: String(nowMillis),
    deepRoute,
    collapseKey: `sys_${safeStr(notifId, 50)}`,
    dataOnly: false,
    priority,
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
    };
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
  buildFollowerPushPayload,
  buildSeatInvitePushPayload,
  buildVipPushPayload,
  buildAdminAnnouncementPushPayload,
  buildSystemPushPayload,
  buildFcmMulticastMessage,
  chunkTokens,
  extractInvalidTokens,
};

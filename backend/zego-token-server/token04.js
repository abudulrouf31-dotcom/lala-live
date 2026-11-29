"use strict";

const crypto = require("crypto");

const ROOM_ID_PATTERN = /^[a-zA-Z0-9_-]{3,64}$/;
const USER_ID_PATTERN = /^[a-zA-Z0-9_-]{1,64}$/;
const STREAM_ID_PATTERN = /^[a-zA-Z0-9_-]{3,128}$/;

/**
 * Generates a 16-character alphanumeric IV matching ZEGOCLOUD's official Token04 reference.
 */
function makeRandomIv() {
  const chars = "0123456789abcdefghijklmnopqrstuvwxyz";
  const bytes = crypto.randomBytes(16);
  let iv = "";
  for (let i = 0; i < 16; i++) {
    iv += chars[bytes[i] % chars.length];
  }
  return iv;
}

function resolveAesAlgorithm(secretBuffer) {
  switch (secretBuffer.length) {
    case 16:
      return "aes-128-cbc";
    case 24:
      return "aes-192-cbc";
    case 32:
      return "aes-256-cbc";
    default:
      throw new Error(
        `Invalid ZEGO_SERVER_SECRET byte length (${secretBuffer.length}); expected 32 bytes.`
      );
  }
}

/**
 * Builds the ZEGOCLOUD Token04 room privilege payload.
 * Privilege key "1" = room login (1=allow, 0=deny).
 * Privilege key "2" = stream publish (1=allow, 0=deny).
 */
function buildRoomPrivilegePayload({ roomId, canPublish, allowedStreamIds = null }) {
  if (typeof roomId !== "string" || !ROOM_ID_PATTERN.test(roomId)) {
    throw new Error("Invalid roomId format.");
  }
  const streamList = Array.isArray(allowedStreamIds)
    ? allowedStreamIds.filter((s) => typeof s === "string" && STREAM_ID_PATTERN.test(s))
    : null;

  return JSON.stringify({
    room_id: roomId,
    privilege: {
      "1": 1,
      "2": canPublish ? 1 : 0,
    },
    stream_id_list: canPublish && streamList && streamList.length > 0 ? streamList : null,
  });
}

/**
 * Generates an official ZEGOCLOUD Token04 string using server-side AES-256-CBC encryption.
 * Never execute this function or store serverSecret in Android/client code.
 */
function generateToken04(appId, userId, serverSecret, effectiveTimeInSeconds, payload = "") {
  if (!Number.isInteger(appId) || appId <= 0) {
    throw new Error("appId must be a positive integer.");
  }
  if (typeof userId !== "string" || !USER_ID_PATTERN.test(userId)) {
    throw new Error("userId must be a non-empty alphanumeric/underscore/hyphen string (max 64 chars).");
  }
  if (typeof serverSecret !== "string" || Buffer.byteLength(serverSecret, "utf8") !== 32) {
    throw new Error("serverSecret must be a 32-byte string.");
  }
  if (
    !Number.isInteger(effectiveTimeInSeconds) ||
    effectiveTimeInSeconds < 60 ||
    effectiveTimeInSeconds > 86400
  ) {
    throw new Error("effectiveTimeInSeconds must be an integer between 60 and 86400.");
  }
  if (typeof payload !== "string") {
    throw new Error("payload must be a string.");
  }

  const createTime = Math.floor(Date.now() / 1000);
  const expireTime = createTime + effectiveTimeInSeconds;
  const nonce = crypto.randomInt(-2147483648, 2147483647);

  const tokenInfo = {
    app_id: appId,
    user_id: userId,
    nonce,
    ctime: createTime,
    expire: expireTime,
    payload,
  };

  const plainText = JSON.stringify(tokenInfo);
  const secretBuf = Buffer.from(serverSecret, "utf8");
  const ivStr = makeRandomIv();
  const ivBuf = Buffer.from(ivStr, "utf8");
  const algorithm = resolveAesAlgorithm(secretBuf);

  const cipher = crypto.createCipheriv(algorithm, secretBuf, ivBuf);
  const encryptedBuf = Buffer.concat([cipher.update(plainText, "utf8"), cipher.final()]);

  const b1 = Buffer.alloc(8);
  b1.writeBigInt64BE(BigInt(expireTime), 0);

  const b2 = Buffer.alloc(2);
  b2.writeUInt16BE(ivBuf.length, 0);

  const b3 = Buffer.alloc(2);
  b3.writeUInt16BE(encryptedBuf.length, 0);

  const packed = Buffer.concat([b1, b2, ivBuf, b3, encryptedBuf]);
  return {
    token: "04" + packed.toString("base64"),
    expireTimeSeconds: expireTime,
    expireTimeMillis: expireTime * 1000,
  };
}

/**
 * Utility used by server-side tests and verification tools to unpack & decrypt a Token04.
 */
function decryptToken04ForVerification(token, serverSecret) {
  if (typeof token !== "string" || !token.startsWith("04")) {
    throw new Error("Token must start with version prefix '04'.");
  }
  const raw = Buffer.from(token.slice(2), "base64");
  if (raw.length < 28) {
    throw new Error("Token binary payload is too short.");
  }
  const expireTime = Number(raw.readBigInt64BE(0));
  const ivLen = raw.readUInt16BE(8);
  const ivBuf = raw.subarray(10, 10 + ivLen);
  const cipherLenOffset = 10 + ivLen;
  const cipherLen = raw.readUInt16BE(cipherLenOffset);
  const cipherBuf = raw.subarray(cipherLenOffset + 2, cipherLenOffset + 2 + cipherLen);

  const secretBuf = Buffer.from(serverSecret, "utf8");
  const algorithm = resolveAesAlgorithm(secretBuf);
  const decipher = crypto.createDecipheriv(algorithm, secretBuf, ivBuf);
  const plainBuf = Buffer.concat([decipher.update(cipherBuf), decipher.final()]);
  const parsed = JSON.parse(plainBuf.toString("utf8"));

  return {
    headerExpireTime: expireTime,
    ivLength: ivLen,
    tokenInfo: parsed,
    parsedPayload: parsed.payload ? JSON.parse(parsed.payload) : null,
  };
}

module.exports = {
  ROOM_ID_PATTERN,
  USER_ID_PATTERN,
  STREAM_ID_PATTERN,
  buildRoomPrivilegePayload,
  generateToken04,
  decryptToken04ForVerification,
};

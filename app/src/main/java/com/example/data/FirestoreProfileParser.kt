package com.example.data

import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import java.util.Date

/**
 * Crash-proof Firestore profile deserialization helpers.
 *
 * Prevents a single legacy or mismatched field type (e.g., numeric `lalaId`, `Double` coin count,
 * or non-Timestamp `createdAt`) on ANY document from aborting collection scans (`users`,
 * `publicProfiles`) or breaking single-document profile observation.
 */
object FirestoreProfileParser {

    private const val TAG = "FirestoreProfileParser"
    private val ESTIMATE = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    fun safeToUserProfile(doc: DocumentSnapshot?): UserProfile? {
        if (doc == null || !doc.exists()) return null
        val direct = runCatching {
            doc.toObject(UserProfile::class.java, ESTIMATE)
        }.onFailure { err ->
            Log.w(TAG, "Falling back to manual UserProfile parse for users/${doc.id}: ${err.message}")
        }.getOrNull()
        if (direct != null) {
            val resolvedUid = direct.userId.ifBlank { doc.id }
            val resolvedLalaId = direct.lalaId.ifBlank { extractLalaId(doc.data) }
            return if (resolvedUid != direct.userId || resolvedLalaId != direct.lalaId) {
                direct.copy(id = doc.id, userId = resolvedUid, lalaId = resolvedLalaId)
            } else {
                direct
            }
        }

        val data = doc.data ?: return null
        return runCatching {
            val resolvedUid = data.asString("userId").ifBlank { doc.id }
            val resolvedLalaId = extractLalaId(data)
            val resolvedName = data.asString("displayName").ifBlank { "Creator" }
            UserProfile(
                id = doc.id,
                userId = resolvedUid,
                lalaId = resolvedLalaId,
                username = data.asNullableString("username"),
                phoneNumber = data.asNullableString("phoneNumber"),
                displayName = resolvedName,
                email = data.asNullableString("email"),
                countryCode = data.asString("countryCode").ifBlank { "US" },
                countryName = data.asNullableString("countryName") ?: "United States",
                bio = data.asNullableString("bio"),
                gender = data.asNullableString("gender") ?: "unspecified",
                avatarUri = data.asNullableString("avatarUri"),
                coverUri = data.asNullableString("coverUri"),
                profilePrivacy = data.asString("profilePrivacy").ifBlank { "public" },
                vipTier = data.asInt("vipTier", 0),
                vipExpiresAtMillis = data.asLong("vipExpiresAtMillis", 0L),
                userLevel = data.asInt("userLevel", 1),
                totalGiftedCoins = data.asLong("totalGiftedCoins", 0L),
                streamingLevel = data.asInt("streamingLevel", 1),
                streamingXp = data.asLong("streamingXp", 0L),
                validStreamingMinutes = data.asInt("validStreamingMinutes", 0),
                monthlyValidSessions = data.asInt("monthlyValidSessions", 0),
                equippedFrameId = data.asNullableString("equippedFrameId"),
                equippedIdFrameId = data.asNullableString("equippedIdFrameId"),
                equippedLiveFrameId = data.asNullableString("equippedLiveFrameId"),
                equippedEntryEffectId = data.asNullableString("equippedEntryEffectId"),
                equippedFrameUrl = data.asNullableString("equippedFrameUrl"),
                equippedIdFrameUrl = data.asNullableString("equippedIdFrameUrl"),
                equippedLiveFrameUrl = data.asNullableString("equippedLiveFrameUrl"),
                equippedEntryEffectUrl = data.asNullableString("equippedEntryEffectUrl"),
                equippedFrameScale = data.asFloat("equippedFrameScale", 1.24f),
                equippedIdFrameScale = data.asFloat("equippedIdFrameScale", 1.08f),
                equippedNameDecorationId = data.asNullableString("equippedNameDecorationId"),
                equippedNameDecorationUrl = data.asNullableString("equippedNameDecorationUrl"),
                equippedBadgeId = data.asNullableString("equippedBadgeId"),
                equippedBadgeUrl = data.asNullableString("equippedBadgeUrl"),
                equippedChatBubbleId = data.asNullableString("equippedChatBubbleId"),
                equippedChatBubbleUrl = data.asNullableString("equippedChatBubbleUrl"),
                equippedRoomDecorationId = data.asNullableString("equippedRoomDecorationId"),
                equippedRoomDecorationUrl = data.asNullableString("equippedRoomDecorationUrl"),
                equippedSpecialEffectId = data.asNullableString("equippedSpecialEffectId"),
                equippedSpecialEffectUrl = data.asNullableString("equippedSpecialEffectUrl"),
                equippedVipDecorationId = data.asNullableString("equippedVipDecorationId"),
                equippedVipDecorationUrl = data.asNullableString("equippedVipDecorationUrl"),
                wealthLevel = data.asInt("wealthLevel", 1),
                charmLevel = data.asInt("charmLevel", 1),
                coinsBalance = data.asLong("coinsBalance", 0L),
                tradableCoinsBalance = data.asLong("tradableCoinsBalance", 0L),
                frozenCoins = data.asLong("frozenCoins", 0L),
                frozenRechargeCoins = data.asLong("frozenRechargeCoins", 0L),
                pointsBalance = data.asLong("pointsBalance", 0L),
                rewardPointsBalance = data.asLong("rewardPointsBalance", 0L),
                unconfirmedPoints = data.asLong("unconfirmedPoints", 0L),
                withdrawalDiamonds = data.asLong("withdrawalDiamonds", 0L),
                pendingWithdrawalDiamonds = data.asLong("pendingWithdrawalDiamonds", 0L),
                frozenDiamonds = data.asLong("frozenDiamonds", 0L),
                frozenWithdrawalDiamonds = data.asLong("frozenWithdrawalDiamonds", 0L),
                totalEarnedDiamonds = data.asLong("totalEarnedDiamonds", 0L),
                financialFreezeActive = data.asBoolean("financialFreezeActive", false),
                financialFreezeMode = data.asString("financialFreezeMode").ifBlank { "none" },
                coinFreezeActive = data.asBoolean("coinFreezeActive", false),
                diamondFreezeActive = data.asBoolean("diamondFreezeActive", false),
                completeFinancialFreeze = data.asBoolean("completeFinancialFreeze", false),
                financialFreezeReason = data.asNullableString("financialFreezeReason"),
                financialFreezeCaseId = data.asNullableString("financialFreezeCaseId"),
                financialFrozenAtMillis = data.asLong("financialFrozenAtMillis", 0L),
                boundWithdrawalCountry = data.asNullableString("boundWithdrawalCountry"),
                boundWithdrawalMethodId = data.asNullableString("boundWithdrawalMethodId"),
                boundWithdrawalMethodName = data.asNullableString("boundWithdrawalMethodName"),
                boundWithdrawalAccount = data.asNullableString("boundWithdrawalAccount"),
                boundWithdrawalHolder = data.asNullableString("boundWithdrawalHolder"),
                friendsCount = data.asInt("friendsCount", 0),
                followingCount = data.asInt("followingCount", 0),
                followersCount = data.asInt("followersCount", 0),
                visitorsCount = data.asInt("visitorsCount", 0),
                totalLikes = data.asInt("totalLikes", 0),
                receivedGiftsCount = data.asInt("receivedGiftsCount", 0),
                policyVersion = data.asNullableString("policyVersion"),
                policyAcceptedAt = data.asTimestamp("policyAcceptedAt"),
                role = data.asString("role").ifBlank { "user" },
                agentActive = data.asBoolean("agentActive", false),
                agencyName = data.asNullableString("agencyName"),
                agencyCode = data.asNullableString("agencyCode"),
                agencyIdCode = data.asNullableString("agencyIdCode"),
                agentLevel = data.asString("agentLevel").ifBlank { "NONE" },
                accountStatus = data.asString("accountStatus").ifBlank { "active" },
                coinSellerActive = data.asBoolean("coinSellerActive", false),
                coinSellerCode = data.asNullableString("coinSellerCode"),
                coinSellerBadge = data.asBoolean("coinSellerBadge", false),
                coinSellerBadgeOverride = data.asBoolean("coinSellerBadgeOverride", false),
                bdBadge = data.asBoolean("bdBadge", false),
                agencyBadge = data.asBoolean("agencyBadge", false),
                assignedBadges = data.asStringList("assignedBadges"),
                assignedFrames = data.asStringList("assignedFrames"),
                lastGiftDiamondTxId = data.asNullableString("lastGiftDiamondTxId"),
                lastDirectCoinTxId = data.asNullableString("lastDirectCoinTxId"),
                lastCoinTradeTxId = data.asNullableString("lastCoinTradeTxId"),
                hostVerified = data.asBoolean("hostVerified", false),
                hostAgencyUid = data.asNullableString("hostAgencyUid"),
                specialBadge = data.asNullableString("specialBadge"),
                faceVerificationStatus = data.asString("faceVerificationStatus").ifBlank { "pending_verification" },
                blueTickVerified = data.asBoolean("blueTickVerified", false),
                faceVerifiedAtMillis = data.asLong("faceVerifiedAtMillis", 0L),
                faceRegistrationBlocked = data.asBoolean("faceRegistrationBlocked", false),
                faceTemplateId = data.asNullableString("faceTemplateId"),
                activePkId = data.asNullableString("activePkId"),
                currentLiveRoomId = data.asNullableString("currentLiveRoomId"),
                online = data.asBoolean("online", true),
                createdAt = data.asTimestamp("createdAt"),
                updatedAt = data.asTimestamp("updatedAt")
            )
        }.onFailure { err ->
            Log.w(TAG, "Manual UserProfile parse failed for users/${doc.id}: ${err.message}")
        }.getOrNull()
    }

    fun safeToPublicProfile(doc: DocumentSnapshot?): PublicProfile? {
        if (doc == null || !doc.exists()) return null
        val direct = runCatching {
            doc.toObject(PublicProfile::class.java, ESTIMATE)
        }.onFailure { err ->
            Log.w(TAG, "Falling back to manual PublicProfile parse for publicProfiles/${doc.id}: ${err.message}")
        }.getOrNull()
        if (direct != null) {
            val resolvedUid = direct.userId.ifBlank { doc.id }
            val resolvedLalaId = direct.lalaId.ifBlank { extractLalaId(doc.data) }
            return if (resolvedUid != direct.userId || resolvedLalaId != direct.lalaId) {
                direct.copy(id = doc.id, userId = resolvedUid, lalaId = resolvedLalaId)
            } else {
                direct
            }
        }

        val data = doc.data ?: return null
        return runCatching {
            val resolvedUid = data.asString("userId").ifBlank { doc.id }
            val resolvedLalaId = extractLalaId(data)
            val resolvedName = data.asString("displayName").ifBlank { "Creator" }
            PublicProfile(
                id = doc.id,
                userId = resolvedUid,
                lalaId = resolvedLalaId,
                username = data.asNullableString("username"),
                displayName = resolvedName,
                bio = data.asNullableString("bio"),
                countryCode = data.asString("countryCode").ifBlank { "US" },
                countryName = data.asNullableString("countryName") ?: "United States",
                avatarUri = data.asNullableString("avatarUri"),
                coverUri = data.asNullableString("coverUri"),
                profilePrivacy = data.asString("profilePrivacy").ifBlank { "public" },
                vipTier = data.asInt("vipTier", 0),
                vipExpiresAtMillis = data.asLong("vipExpiresAtMillis", 0L),
                userLevel = data.asInt("userLevel", 1),
                totalGiftedCoins = data.asLong("totalGiftedCoins", 0L),
                streamingLevel = data.asInt("streamingLevel", 1),
                streamingXp = data.asLong("streamingXp", 0L),
                equippedFrameId = data.asNullableString("equippedFrameId"),
                equippedIdFrameId = data.asNullableString("equippedIdFrameId"),
                equippedLiveFrameId = data.asNullableString("equippedLiveFrameId"),
                equippedEntryEffectId = data.asNullableString("equippedEntryEffectId"),
                equippedFrameUrl = data.asNullableString("equippedFrameUrl"),
                equippedIdFrameUrl = data.asNullableString("equippedIdFrameUrl"),
                equippedLiveFrameUrl = data.asNullableString("equippedLiveFrameUrl"),
                equippedEntryEffectUrl = data.asNullableString("equippedEntryEffectUrl"),
                equippedFrameScale = data.asFloat("equippedFrameScale", 1.24f),
                equippedIdFrameScale = data.asFloat("equippedIdFrameScale", 1.08f),
                equippedNameDecorationId = data.asNullableString("equippedNameDecorationId"),
                equippedNameDecorationUrl = data.asNullableString("equippedNameDecorationUrl"),
                equippedBadgeId = data.asNullableString("equippedBadgeId"),
                equippedBadgeUrl = data.asNullableString("equippedBadgeUrl"),
                equippedChatBubbleId = data.asNullableString("equippedChatBubbleId"),
                equippedChatBubbleUrl = data.asNullableString("equippedChatBubbleUrl"),
                equippedRoomDecorationId = data.asNullableString("equippedRoomDecorationId"),
                equippedRoomDecorationUrl = data.asNullableString("equippedRoomDecorationUrl"),
                equippedSpecialEffectId = data.asNullableString("equippedSpecialEffectId"),
                equippedSpecialEffectUrl = data.asNullableString("equippedSpecialEffectUrl"),
                equippedVipDecorationId = data.asNullableString("equippedVipDecorationId"),
                equippedVipDecorationUrl = data.asNullableString("equippedVipDecorationUrl"),
                wealthLevel = data.asInt("wealthLevel", 1),
                charmLevel = data.asInt("charmLevel", 1),
                specialBadge = data.asNullableString("specialBadge"),
                coinSellerActive = data.asBoolean("coinSellerActive", false),
                coinSellerCode = data.asNullableString("coinSellerCode"),
                coinSellerBadge = data.asBoolean("coinSellerBadge", false),
                bdBadge = data.asBoolean("bdBadge", false),
                agencyBadge = data.asBoolean("agencyBadge", false),
                assignedBadges = data.asStringList("assignedBadges"),
                assignedFrames = data.asStringList("assignedFrames"),
                hostVerified = data.asBoolean("hostVerified", false),
                faceVerificationStatus = data.asString("faceVerificationStatus").ifBlank { "pending_verification" },
                blueTickVerified = data.asBoolean("blueTickVerified", false),
                online = data.asBoolean("online", true),
                followersCount = data.asInt("followersCount", 0),
                followingCount = data.asInt("followingCount", 0),
                friendsCount = data.asInt("friendsCount", 0),
                totalLikes = data.asInt("totalLikes", 0),
                receivedGiftsCount = data.asInt("receivedGiftsCount", 0),
                rewardPointsTotal = data.asInt("rewardPointsTotal", 0),
                agencyUid = data.asNullableString("agencyUid"),
                agencyName = data.asNullableString("agencyName"),
                agencyCode = data.asNullableString("agencyCode"),
                currentLiveRoomId = data.asNullableString("currentLiveRoomId"),
                currentLiveRoomType = data.asNullableString("currentLiveRoomType"),
                updatedAt = data.asTimestamp("updatedAt")
            )
        }.onFailure { err ->
            Log.w(TAG, "Manual PublicProfile parse failed for publicProfiles/${doc.id}: ${err.message}")
        }.getOrNull()
    }

    private fun extractLalaId(data: Map<String, Any>?): String {
        if (data == null) return ""
        val raw = data["lalaId"] ?: data["lalaIdLower"] ?: data["userIdNumber"] ?: return ""
        return when (raw) {
            is String -> raw.trim()
            is Number -> raw.toLong().toString()
            else -> raw.toString().trim()
        }
    }

    private fun Map<String, Any>.asString(key: String): String = when (val v = this[key]) {
        is String -> v
        is Number -> v.toLong().toString()
        else -> ""
    }

    private fun Map<String, Any>.asNullableString(key: String): String? = when (val v = this[key]) {
        null -> null
        is String -> v
        is Number -> v.toLong().toString()
        else -> v.toString()
    }

    private fun Map<String, Any>.asLong(key: String, default: Long): Long = when (val v = this[key]) {
        is Number -> v.toLong()
        is String -> v.trim().toLongOrNull() ?: default
        else -> default
    }

    private fun Map<String, Any>.asInt(key: String, default: Int): Int = when (val v = this[key]) {
        is Number -> v.toInt()
        is String -> v.trim().toIntOrNull() ?: default
        else -> default
    }

    private fun Map<String, Any>.asFloat(key: String, default: Float): Float = when (val v = this[key]) {
        is Number -> v.toFloat()
        is String -> v.trim().toFloatOrNull() ?: default
        else -> default
    }

    private fun Map<String, Any>.asBoolean(key: String, default: Boolean): Boolean = when (val v = this[key]) {
        is Boolean -> v
        is Number -> v.toInt() != 0
        is String -> v.equals("true", ignoreCase = true) || v == "1"
        else -> default
    }

    private fun Map<String, Any>.asStringList(key: String): List<String> = when (val v = this[key]) {
        is List<*> -> v.mapNotNull { it?.toString()?.takeIf(String::isNotBlank) }
        else -> emptyList()
    }

    private fun Map<String, Any>.asTimestamp(key: String): Timestamp? = when (val v = this[key]) {
        is Timestamp -> v
        is Date -> Timestamp(v)
        is Number -> {
            val ms = v.toLong()
            if (ms > 0L) Timestamp(Date(ms)) else null
        }
        else -> null
    }
}

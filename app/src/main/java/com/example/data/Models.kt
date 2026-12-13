package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val CEO_ADMIN_EMAIL = "abudulrouf31@gmail.com"
const val CURRENT_POLICY_VERSION = "2026.11-v1"

// --- FIRESTORE MODELS (Strictly aligned with firestore.rules, zero 'is'-prefixed Booleans) ---

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val lalaId: String = "",
    val username: String? = null,
    val phoneNumber: String? = null,
    val displayName: String = "",
    val email: String? = null,
    val countryCode: String = "US",
    val countryName: String? = "United States",
    val bio: String? = null,
    val gender: String? = "unspecified",
    val avatarUri: String? = null,
    val coverUri: String? = null,
    val profilePrivacy: String = "public", // public, friends, private
    val vipTier: Int = 0,
    val vipExpiresAtMillis: Long = 0L,
    val userLevel: Int = 1,
    val totalGiftedCoins: Long = 0L,
    val streamingLevel: Int = 1,
    val streamingXp: Long = 0L,
    val validStreamingMinutes: Int = 0,
    val monthlyValidSessions: Int = 0,
    val equippedFrameId: String? = null,
    val equippedIdFrameId: String? = null,
    val equippedLiveFrameId: String? = null,
    val equippedEntryEffectId: String? = null,
    val equippedFrameUrl: String? = null,
    val equippedIdFrameUrl: String? = null,
    val equippedLiveFrameUrl: String? = null,
    val equippedEntryEffectUrl: String? = null,
    val equippedFrameScale: Float = 1.24f,
    val equippedIdFrameScale: Float = 1.08f,
    val equippedNameDecorationId: String? = null,
    val equippedNameDecorationUrl: String? = null,
    val equippedBadgeId: String? = null,
    val equippedBadgeUrl: String? = null,
    val equippedChatBubbleId: String? = null,
    val equippedChatBubbleUrl: String? = null,
    val equippedRoomDecorationId: String? = null,
    val equippedRoomDecorationUrl: String? = null,
    val equippedSpecialEffectId: String? = null,
    val equippedSpecialEffectUrl: String? = null,
    val equippedVipDecorationId: String? = null,
    val equippedVipDecorationUrl: String? = null,
    val wealthLevel: Int = 1,
    val charmLevel: Int = 1,
    val coinsBalance: Long = 0L,
    val tradableCoinsBalance: Long = 0L,
    val frozenCoins: Long = 0L,
    val frozenRechargeCoins: Long = 0L,
    val pointsBalance: Long = 0L,
    val rewardPointsBalance: Long = 0L,
    val unconfirmedPoints: Long = 0L,
    val withdrawalDiamonds: Long = 0L,
    val pendingWithdrawalDiamonds: Long = 0L,
    val frozenDiamonds: Long = 0L,
    val frozenWithdrawalDiamonds: Long = 0L,
    val totalEarnedDiamonds: Long = 0L,
    val financialFreezeActive: Boolean = false,
    val financialFreezeMode: String = "none",
    val coinFreezeActive: Boolean = false,
    val diamondFreezeActive: Boolean = false,
    val completeFinancialFreeze: Boolean = false,
    val financialFreezeReason: String? = null,
    val financialFreezeCaseId: String? = null,
    val financialFrozenAtMillis: Long = 0L,
    val boundWithdrawalCountry: String? = null,
    val boundWithdrawalMethodId: String? = null,
    val boundWithdrawalMethodName: String? = null,
    val boundWithdrawalAccount: String? = null,
    val boundWithdrawalHolder: String? = null,
    val friendsCount: Int = 0,
    val followingCount: Int = 0,
    val followersCount: Int = 0,
    val visitorsCount: Int = 0,
    val totalLikes: Int = 0,
    val receivedGiftsCount: Int = 0,
    val policyVersion: String? = null,
    val policyAcceptedAt: Timestamp? = null,
    val role: String = "user",
    val agentActive: Boolean = false,
    val agencyName: String? = null,
    val agencyCode: String? = null,
    val agencyIdCode: String? = null,
    val agentLevel: String = "NONE",
    val accountStatus: String = "active",
    val coinSellerActive: Boolean = false,
    val coinSellerCode: String? = null,
    val coinSellerBadge: Boolean = false,
    val coinSellerBadgeOverride: Boolean = false,
    val bdBadge: Boolean = false,
    val agencyBadge: Boolean = false,
    val assignedBadges: List<String> = emptyList(),
    val assignedFrames: List<String> = emptyList(),
    val lastGiftDiamondTxId: String? = null,
    val lastDirectCoinTxId: String? = null,
    val lastCoinTradeTxId: String? = null,
    val hostVerified: Boolean = false,
    val hostAgencyUid: String? = null,
    val specialBadge: String? = null,
    val faceVerificationStatus: String = "pending_verification",
    val blueTickVerified: Boolean = false,
    val faceVerifiedAtMillis: Long = 0L,
    val faceRegistrationBlocked: Boolean = false,
    val faceTemplateId: String? = null,
    val activePkId: String? = null,
    val currentLiveRoomId: String? = null,
    val online: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    /** Unified host withdrawable diamonds (uses withdrawalDiamonds when populated, falling back cleanly to rewardPointsBalance). */
    fun effectiveWithdrawalDiamonds(): Long =
        maxOf(withdrawalDiamonds.coerceAtLeast(0L), rewardPointsBalance.coerceAtLeast(0L)) + pointsBalance.coerceAtLeast(0L)

    /** Authoritative check: Blue Tick is active only when both blueTickVerified and faceVerificationStatus == verified. */
    fun hasActiveBlueTick(): Boolean =
        blueTickVerified && faceVerificationStatus.equals("verified", ignoreCase = true)
}

/**
 * Unified immutable transaction ledger document (`coinEconomyLedger/{txId}`).
 * Captures every financial event across the entire LALA LIVE Coin, Gift, Diamond, Seller,
 * Admin Credit/Deduct, Exchange, and Withdrawal economy with strict create-only Firestore rules.
 */
@Keep
@IgnoreExtraProperties
data class CoinEconomyLedgerEntry(
    @DocumentId val id: String = "",
    val txId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val receiverUid: String = "",
    val receiverName: String = "",
    val transactionType: String = "", // admin_credit, admin_deduct, seller_stock_add, seller_stock_deduct, seller_transfer, user_transfer, live_gift, pk_gift, party_gift, moment_gift, profile_gift, points_exchange, withdrawal_submit, withdrawal_approved, withdrawal_paid, withdrawal_rejected_refund, store_purchase, reward_credit
    val coinAmount: Long = 0L,
    val diamondAmount: Long = 0L,
    val platformShareCoins: Long = 0L,
    val agencyCommissionCoins: Long = 0L,
    val giftId: String = "",
    val giftName: String = "",
    val giftQuantity: Int = 0,
    val roomId: String = "",
    val previousBalance: Long = 0L,
    val newBalance: Long = 0L,
    val currency: String = "COINS", // COINS, DIAMONDS, MIXED
    val status: String = "completed", // completed, pending, approved, paid, rejected, refunded
    val note: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WalletTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = "reward_claim",
    val direction: String = "gain",
    val title: String = "",
    val accountType: String = "Coins account",
    val targetId: String? = null,
    val amount: Long = 0L,
    val balanceAfter: Long = 0L,
    val status: String = "completed",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WatchHistoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val roomId: String = "",
    val hostName: String = "",
    val hostLalaId: String? = null,
    val category: String = "Chatting",
    @ServerTimestamp val watchedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InventoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val storeItemId: String = "",
    val name: String = "",
    val category: String = "Frame",
    val itemType: String = "frame", // frame, entry_effect, badge, ride, theme
    val rarity: String = "COMMON",
    val equipped: Boolean = false,
    val permanent: Boolean = false,
    val expiresAtMillis: Long = 0L,
    val expiresLabel: String? = null,
    @ServerTimestamp val acquiredAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val targetUserId: String = "",
    val targetName: String = "",
    val targetLalaId: String? = null,
    @ServerTimestamp val blockedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "system_message",
    val title: String = "",
    val body: String = "",
    val verifiedOfficial: Boolean = true,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportDraft(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "Consult",
    val issueDetail: String? = null,
    val description: String = "",
    val reportedUserId: String? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LiveRoom(
    @DocumentId val id: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val hostLalaId: String = "",
    val hostCountry: String = "Global",
    val title: String = "",
    val description: String? = null,
    val category: String = "Chatting",
    val language: String = "English",
    val roomType: String = "video",
    val liveType: String = "VIDEO",
    val streamId: String = "",
    val streamPublished: Boolean = false,
    val seatCount: Int = 9,
    val privateRoom: Boolean = false,
    val status: String = "live",
    val pkActive: Boolean = false,
    val viewerCount: Int = 0,
    val pointsEarned: Int = 0,
    val durationSeconds: Int = 0,
    val newFollowers: Int = 0,
    val boosted: Boolean = false,
    val featured: Boolean = false,
    val boostMultiplier: Int = 1,
    val bannerText: String? = null,
    val moderationLocked: Boolean = false,
    val roomPassword: String? = null,
    val roomTheme: String = "Obsidian Velvet",
    val popularityScore: Int = 0,
    val videoParty: Boolean = false,
    val moderatorUids: List<String> = emptyList(),
    val micRequests: List<String> = emptyList(),
    val coverUri: String? = null,
    val coverMode: String = "professional",
    val allowAudienceGifts: Boolean = true,
    val invisibleSpectators: Boolean = false,
    val micApprovalRequired: Boolean = true,
    val micRequestScope: String = "all", // all, fans, fan_club
    val roomIntro: String? = null,
    val textBubbleStyle: String = "default",
    val wishTarget: Int = 166,
    val wishProgress: Int = 0,
    val pkBattleId: String? = null,
    val pkOpponentUid: String? = null,
    val pkOpponentName: String? = null,
    val pkOpponentAvatar: String? = null,
    val pkOpponentRoomId: String? = null,
    val pkOpponentStreamId: String? = null,
    val pkMode: String = "random", // random, friends, team
    val pkStartedAtMillis: Long = 0L,
    val pkEndsAtMillis: Long = 0L,
    val pkScoreHost: Int = 0,
    val pkScoreOpponent: Int = 0,
    val pkDurationSeconds: Int = 300,
    val pkWinnerUid: String? = null,
    val pkEndedAtMillis: Long = 0L,
    val guardianCount: Int = 0,
    val ambientSoundEnabled: Boolean = false,
    val noiseReductionEnabled: Boolean = true,
    val effectsEnabled: Boolean = true,
    val sessionId: String = "",
    val lastHeartbeatMillis: Long = 0L,
    val endedAtMillis: Long = 0L,
    val hostStreamingLevel: Int = 1,
    val hostFrameId: String? = null,
    val announcementText: String? = null,
    val mutedUserUids: List<String> = emptyList(),
    val kickedUids: List<String> = emptyList(),
    val chatClearedAtMillis: Long = 0L,
    val streamQuality: String = "HD 720p",
    val audioPreset: String = "Natural",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PkInvitation(
    @DocumentId val id: String = "",
    val mode: String = "random", // random, friends, team
    val status: String = "pending", // searching, pending, accepted, rejected, declined, cancelled, expired, ended
    val fromUid: String = "",
    val fromName: String = "",
    val fromLalaId: String = "",
    val fromAvatar: String? = null,
    val fromRoomId: String = "",
    val targetUid: String = "",
    val targetName: String = "",
    val targetLalaId: String = "",
    val targetAvatar: String? = null,
    val targetRoomId: String = "",
    val durationSeconds: Int = 300,
    val createdAtMillis: Long = 0L,
    val expiresAtMillis: Long = 0L,
    val battleId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LiveRoomMessage(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderLevel: Int? = 1,
    val senderAvatarUri: String? = null,
    val senderVipTier: Int = 0,
    val senderFrameId: String? = null,
    val senderAgencyBadge: String? = null,
    val senderIsModerator: Boolean = false,
    val senderStreamingLevel: Int = 0,
    val entryEffectId: String? = null,
    val type: String = "chat", // chat, join, gift, system, sticker, dice, megaphone, announcement
    val text: String = "",
    val giftName: String? = null,
    val giftValue: Int? = null,
    val giftEmoji: String? = null,
    val giftQuantity: Int? = null,
    val giftCategory: String? = null,
    val receiverName: String? = null,
    val stickerCode: String? = null,
    val bubbleStyle: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LiveRoomSeat(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val hostUid: String = "",
    val seatNumber: Int = 1,
    val occupantUid: String? = null,
    val occupantName: String? = null,
    val occupantLevel: Int = 1,
    val occupantVipTier: Int = 0,
    val occupantSessionId: String? = null,
    val avatarUri: String? = null,
    val giftTotal: Int = 0,
    val videoEnabled: Boolean = false,
    val seatReaction: String? = null,
    val muted: Boolean = false,
    val hostMuted: Boolean = false,
    val locked: Boolean = false,
    val leaseExpiresAtMillis: Long = 0L,
    val lastHeartbeatMillis: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LiveRoomViewer(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val userId: String = "",
    val displayName: String = "",
    val lalaId: String = "",
    val avatarUri: String? = null,
    val countryName: String? = null,
    val userLevel: Int = 1,
    val vipTier: Int = 0,
    val joinedAtMillis: Long = 0L,
    val lastSeenAtMillis: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LiveEvent(
    @DocumentId val id: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val title: String = "",
    val category: String = "Chatting",
    val scheduledLabel: String = "",
    val visibility: String = "public",
    val reminderCount: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SquarePost(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorLalaId: String = "",
    val authorCountry: String = "Global",
    val authorAvatarUri: String? = null,
    val authorGender: String? = null,
    val topicTag: String? = null,
    val content: String = "",
    val mediaType: String = "text",
    val mediaUris: List<String> = emptyList(),
    val sharesCount: Int = 0,
    val likesCount: Int = 0,
    val commentsCount: Int = 0,
    val likedByUids: List<String> = emptyList(),
    val sharedByUids: List<String> = emptyList(),
    val giftsCount: Int = 0,
    val giftCoinsTotal: Int = 0,
    val visibility: String = "public",
    val feedVersion: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SquareComment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val peerName: String = "",
    val peerLalaId: String? = null,
    val isGroup: Boolean = false,
    val lastMessage: String = "",
    val typingUids: List<String> = emptyList(),
    val lastSenderUid: String? = null,
    val lastReadBy: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DirectMessage(
    @DocumentId val id: String = "",
    val convId: String = "",
    val participantUids: List<String> = emptyList(),
    val senderUid: String = "",
    val senderName: String = "",
    val text: String = "",
    val msgType: String = "text", // text, voice, image, video, sticker
    val mediaUri: String? = null,
    val audioDurationSec: Int = 0,
    val deliveryStatus: String = "sent", // sent, delivered, read
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AgentProfile(
    @DocumentId val id: String = "",
    val agentUid: String = "",
    val agencyName: String = "",
    val country: String = "United States",
    val agentLevel: String = "D",
    val commissionRate: Int = 4,
    val inviteCode: String = "",
    val status: String = "pending",
    val hostCount: Int = 0,
    val subAgentCount: Int = 0,
    val earnedToday: Int = 0,
    val accumulatedEarnings: Int = 0,
    val agencyIdCode: String? = null,
    val ownerName: String? = null,
    val ownerLalaId: String? = null,
    val bdManagerUid: String? = null,
    val bdManagerName: String? = null,
    val dailyTargetPoints: Int = 500_000,
    val monthlyTargetPoints: Int = 15_000_000,
    val enabled: Boolean = true,
    // --- Agent & Sub-Agency Hierarchy & CEO-Controlled Privileges ---
    val parentAgentUid: String? = null,
    val parentAgencyName: String? = null,
    val agentPrivilegeActive: Boolean = false,
    val agentPrivilegeStatus: String = "none", // none, active, suspended, removed
    val canCreateSubAgency: Boolean = false,
    val canManageSubAgencies: Boolean = false,
    val canTransferAgencies: Boolean = false,
    val canApproveHostRequests: Boolean = true,
    val subAgencyCount: Int = 0,
    val hierarchyDepth: Int = 0,
    val agentActivatedByUid: String? = null,
    val agentActivatedAtMillis: Long = 0L,
    val reviewMode: String = "requires_review", // requires_review | auto_2h | auto_approve
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HostApplication(
    @DocumentId val id: String = "",
    val agentUid: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val hostLalaId: String = "",
    val requestType: String = "join",
    val status: String = "pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportTicket(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val userLalaId: String? = null,
    val ticketNumber: String = "",
    val category: String = "Consult",
    val issueDetail: String = "",
    val description: String = "",
    val reportedUserId: String? = null,
    val priority: String = "normal",
    val status: String = "pending",
    val assigneeRole: String = "ceo",
    val ratingStars: Int? = null,
    val ratingComment: String? = null,
    val lastMessage: String = "",
    val unreadForUser: Boolean = false,
    val unreadForStaff: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportMessage(
    @DocumentId val id: String = "",
    val ticketId: String = "",
    val ticketOwnerUid: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderType: String = "user",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WithdrawalRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val amountPoints: Long = 0L,
    val payoutMethod: String = "Bank Transfer",
    val methodId: String = "",
    val accountHint: String = "",
    val countryCode: String = "",
    val countryName: String = "",
    val currencyCode: String = "USD",
    val grossUsd: Double = 0.0,
    val feeUsd: Double = 0.0,
    val feePercent: Double = 0.0,
    val taxUsd: Double = 0.0,
    val taxPercent: Double = 0.0,
    val netUsd: Double = 0.0,
    val netLocalAmount: Double = 0.0,
    val status: String = "pending",
    val reviewNote: String? = null,
    val approvedByUid: String? = null,
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SafetyReport(
    @DocumentId val id: String = "",
    val reporterUid: String = "",
    val targetType: String = "user",
    val targetId: String = "",
    val reason: String = "",
    val details: String? = null,
    val status: String = "open",
    @ServerTimestamp val createdAt: Timestamp? = null
)

// --- STATIC CATALOGS & REFERENCE DATA (NOT FAKE USER BALANCES) ---

data class StoreCatalogItem(
    val id: String,
    val name: String,
    val category: String, // Popular, Honor, Rare ID, Ride, Profile
    val rarity: String,   // COMMON, SR, SSR
    val priceCoins: Int,
    val durationLabel: String,
    val badgeTag: String,
    val description: String
)

data class GiftCatalogItem(
    val id: String,
    val name: String,
    val category: String, // New, Gift, Lucky, Fan Club, Privilege, Fun
    val coinCost: Int,
    val emoji: String
)

data class MissionTask(
    val id: String,
    val tab: String, // Regular, Activity
    val group: String, // Live, Party, PK Mission, Fan Club
    val title: String,
    val requirement: String,
    val rewardPoints: Int
)

data class MedalDefinition(
    val id: String,
    val group: String, // Achievement Medals, Event Medals
    val name: String,
    val levelRequired: Int,
    val description: String
)

data class FaqItem(
    val id: String,
    val category: String,
    val question: String,
    val answer: String
)

data class AgentTaskLevelRow(
    val level: String,
    val weeklyTargetPoints: String,
    val commissionRate: String,
    val bonusNote: String
)

data class VipPlan(
    val tier: Int,
    val name: String,
    val monthlyCoins: Int,
    val perks: List<String>
)

data class CoinExchangePackage(
    val pointsCost: Int,
    val coinsReceived: Int,
    val bonusLabel: String
)

object LalaCatalogs {
    val countries = listOf(
        "Popular", "United States", "Philippines", "Nepal", "Pakistan",
        "India", "Indonesia", "Malaysia", "United Kingdom", "UAE", "Brazil", "Bangladesh"
    )

    val countryFlags = mapOf(
        "Popular" to "🌐",
        "US" to "🇺🇸", "United States" to "🇺🇸",
        "PH" to "🇵🇭", "Philippines" to "🇵🇭",
        "NP" to "🇳🇵", "Nepal" to "🇳🇵",
        "PK" to "🇵🇰", "Pakistan" to "🇵🇰",
        "IN" to "🇮🇳", "India" to "🇮🇳",
        "ID" to "🇮🇩", "Indonesia" to "🇮🇩",
        "MY" to "🇲🇾", "Malaysia" to "🇲🇾",
        "GB" to "🇬🇧", "United Kingdom" to "🇬🇧",
        "AE" to "🇦🇪", "UAE" to "🇦🇪",
        "BR" to "🇧🇷", "Brazil" to "🇧🇷",
        "BD" to "🇧🇩", "Bangladesh" to "🇧🇩",
        "Global" to "🌐"
    )

    val languages = listOf(
        "All", "English", "Tagalog", "Nepali", "Urdu", "Hindi", "Bahasa", "Arabic", "Spanish", "Portuguese"
    )

    val roomCategories = listOf(
        "All", "PK", "Beauty", "Chatting", "Music", "Singing", "Dancing", "Gaming"
    )

    val squareTopics = listOf(
        "#MySignatureMove", "#Present Life", "#Affordable GRWM", "#LalaCreator", "#VoiceParty", "#LiveTalent"
    )

    val storeItems = listOf(
        StoreCatalogItem("frame_aurora", "Aurora Crown Frame", "Popular", "SSR", 1800, "30 Days", "NEW", "Animated midnight violet and champagne gold avatar halo."),
        StoreCatalogItem("frame_nebula", "Nebula Pulse Frame", "Popular", "SR", 900, "15 Days", "HOT", "Glowing electric violet border shown in live rooms and rankings."),
        StoreCatalogItem("honor_sovereign", "Sovereign Honor Crest", "Honor", "SSR", 3200, "30 Days", "VIP", "Prestige crest displayed beside your username in chat and seats."),
        StoreCatalogItem("honor_guardian", "Starlight Guardian Ring", "Honor", "SR", 1400, "15 Days", "HONOR", "Highlights your supporter rank across party rooms."),
        StoreCatalogItem("id_88888", "Rare ID • 88888", "Rare ID", "SSR", 5000, "90 Days", "SSR", "Ultra-rare repeating lucky numeric ID badge on your profile."),
        StoreCatalogItem("id_66990", "Rare ID • 66990", "Rare ID", "SR", 2400, "60 Days", "SR", "Distinctive symmetrical numeric Lala Live ID."),
        StoreCatalogItem("ride_comet", "Obsidian Star Coupe", "Ride", "SSR", 4500, "30 Days", "ENTRANCE", "Grand room entrance banner when joining any video or voice party."),
        StoreCatalogItem("ride_wings", "Violet Seraph Wings", "Ride", "SR", 2100, "15 Days", "ENTRANCE", "Luminescent entrance effect announced in room stream."),
        StoreCatalogItem("profile_velvet", "Velvet Stage Card", "Profile", "SR", 1200, "30 Days", "THEME", "Custom luxury gradient header on your public profile card."),
        StoreCatalogItem("profile_bubble", "Champagne Chat Bubble", "Profile", "COMMON", 450, "15 Days", "CHAT", "Gold-trimmed message bubble in Live Room chat.")
    )

    val gifts = listOf(
        GiftCatalogItem("g_star", "Starlight Spark", "New", 10, "✨"),
        GiftCatalogItem("g_rose", "Velvet Rose", "Gift", 50, "🌹"),
        GiftCatalogItem("g_mic", "Golden Mic", "Gift", 199, "🎤"),
        GiftCatalogItem("g_clover", "Lucky Clover", "Lucky", 99, "🍀"),
        GiftCatalogItem("g_dice", "Starlight Dice", "Lucky", 299, "🎲"),
        GiftCatalogItem("g_heart", "Violet Heart", "Gift", 120, "💜"),
        GiftCatalogItem("g_crown", "Royal Crown", "Privilege", 999, "👑"),
        GiftCatalogItem("g_castle", "Violet Castle", "Privilege", 2999, "🏰"),
        GiftCatalogItem("g_firework", "Stage Fireworks", "Fun", 520, "🎆"),
        GiftCatalogItem("g_rocket", "Lala Rocket", "Fun", 1500, "🚀")
    )

    val missions = listOf(
        MissionTask("m_daily_checkin", "Regular", "Live", "Daily Creator Check-In", "Sign in and visit Explore once today", 50),
        MissionTask("m_live_60", "Regular", "Live", "Host 1-Hour Live Session", "Stream continuously for 60 minutes in a public room", 300),
        MissionTask("m_party_seat", "Regular", "Party", "Join a Voice Party Seat", "Take an open mic seat in any voice party room", 120),
        MissionTask("m_pk_duel", "Activity", "PK Mission", "Complete a PK Match", "Activate PK mode during a live session", 400),
        MissionTask("m_fan_support", "Activity", "Live", "Cheer for a Creator", "Send a greeting or gift inside a Live Room", 150)
    )

    val medals = listOf(
        MedalDefinition("med_pioneer", "Achievement Medals", "Stage Pioneer", 1, "Launch your very first public live stream on Lala Live."),
        MedalDefinition("med_voice", "Achievement Medals", "Voice Maestro", 2, "Host a multi-seat voice party with 6 or more seats."),
        MedalDefinition("med_social", "Achievement Medals", "Square Luminary", 1, "Publish your first post in the Square community."),
        MedalDefinition("med_guardian", "Achievement Medals", "Loyalty Guardian", 3, "Support creators consistently across 7 days."),
        MedalDefinition("med_pk_champ", "Event Medals", "PK Rising Star", 2, "Complete an official PK challenge event."),
        MedalDefinition("med_agency_lead", "Event Medals", "Agency Builder", 4, "Register and lead an approved creator agency.")
    )

    val vipPlans = listOf(
        VipPlan(1, "VIP 1 • Bronze Star", 1200, listOf("VIP profile badge", "Custom chat highlight", "Priority Help Center queue")),
        VipPlan(2, "VIP 2 • Silver Crown", 3500, listOf("Animated entrance banner", "Exclusive store discount 10%", "Visitor stealth mode")),
        VipPlan(3, "VIP 3 • Royal Violet", 8800, listOf("Sovereign entrance ride", "Global broadcast megaphone", "Dedicated VIP concierge")),
        VipPlan(4, "VIP 4 • Obsidian Sovereign", 18000, listOf("All Royal Violet perks", "Rare ID reservation", "Custom medal frame"))
    )

    val agentTaskLevels = listOf(
        AgentTaskLevelRow("Level D", "0 – 499,999 pts / wk", "8%", "Starter Agency Tier"),
        AgentTaskLevelRow("Level C", "500,000 – 1.9M pts / wk", "12%", "Active Growth Agency"),
        AgentTaskLevelRow("Level B", "2M – 4.9M pts / wk", "16%", "Priority Support + Super Funds"),
        AgentTaskLevelRow("Level A", "5M – 14.9M pts / wk", "20%", "Diamond Agent Eligibility"),
        AgentTaskLevelRow("Level S", "15M+ pts / wk", "25%", "Top Partner + Executive Bonus")
    )

    val coinExchangePackages = listOf(
        CoinExchangePackage(10_000, 9_500, "Standard"),
        CoinExchangePackage(50_000, 48_000, "+2% Bonus"),
        CoinExchangePackage(100_000, 98_000, "+4% Bonus"),
        CoinExchangePackage(500_000, 495_000, "Agency Rate")
    )

    val helpCategories = listOf(
        "FAQs", "Livestream", "Recharge", "Report", "Account"
    )

    val supportIssueDetailsByCategory = mapOf(
        "Consult" to listOf("Live Streaming Rules", "Points & Withdrawal Policy", "VIP & Store Benefits", "Agency & Host Guidelines", "General Inquiry"),
        "Report Complaints" to listOf("Harassment or Abuse", "Fraud / Coin Scam", "Inappropriate Broadcast", "Fake Account / Impersonation", "Other Violation"),
        "Feedback" to listOf("App Performance / Crash", "Audio / Video Quality", "Feature Suggestion", "UI / Translation Feedback"),
        "Business Cooperation" to listOf("Agency Partnership", "Brand Sponsorship", "Creator Talent Onboarding", "Regional Distribution")
    )

    val faqs = listOf(
        FaqItem("faq_1", "FAQs", "How is Host Income Ranking calculated?", "Only valid live sessions with duration >= 1 hour count toward Mon–Thu, Fri–Sun, and Rocket Host leaderboards."),
        FaqItem("faq_2", "Livestream", "How do I start a Voice Party with multiple seats?", "Tap the center Go Live button, switch to the Party tab, choose Voice or Video mode, select 4, 6, 9, 12, or 16 seats, and tap Hold A Party."),
        FaqItem("faq_3", "Recharge", "How do Points convert to Coins in Coins Trading?", "Verified users and agents can submit Points-to-Coins exchange requests in Agent Center → Coins Trading. All transactions are logged with status in your Wallet Ledger."),
        FaqItem("faq_5", "Report", "How quickly does the CEO Support Desk review safety reports?", "Reports submitted via Help Center → Report Complaints or inside a Live Room are immediately stored in our Moderation Queue and routed to the executive support team within 24h."),
        FaqItem("faq_6", "Account", "How do I change my agency or apply as an Agent?", "Open Me → Agent to submit an agency application. Hosts can review join/quit requests and the 5 Host Binding Rules inside Agent Center → Manage → Host Application.")
    )

    val cannedCeoReplies = listOf(
        "Thank you for contacting Lala Live CEO Support. I have reviewed your ticket and updated your case.",
        "Your account and ledger details have been verified. Please reply here if you need anything else.",
        "We have escalated your safety report to our moderation team and taken immediate action.",
        "Your agency / withdrawal request has been reviewed. Check the latest status in your dashboard."
    )

    val liveRoomStickers = listOf(
        LiveStickerItem("stk_no", "Mascot", "🙅‍♂️", "NO!! NO!"),
        LiveStickerItem("stk_please", "Mascot", "🥺", "Please..."),
        LiveStickerItem("stk_nice", "Mascot", "😎", "Nice!!!"),
        LiveStickerItem("stk_okk", "Mascot", "👌", "Okk!"),
        LiveStickerItem("stk_wow", "Mascot", "🤩", "Wow!"),
        LiveStickerItem("stk_hi", "Mascot", "👋", "Hi"),
        LiveStickerItem("stk_loaf", "Mascot", "🛋️", "Loafing..."),
        LiveStickerItem("stk_slip", "Mascot", "🏃", "Slip away"),
        LiveStickerItem("stk_off", "Mascot", "🎉", "Off-duty ~"),
        LiveStickerItem("stk_bye", "Mascot", "🫶", "bye!!"),
        LiveStickerItem("stk_divine", "Mascot", "👑", "Divine"),
        LiveStickerItem("stk_clap", "Bear", "👏", "Clap!"),
        LiveStickerItem("stk_love", "Bear", "💖", "Love U"),
        LiveStickerItem("stk_fire", "Bear", "🔥", "On Fire"),
        LiveStickerItem("stk_laugh", "Bear", "😂", "Haha!"),
        LiveStickerItem("stk_cheers", "Frog", "🥂", "Cheers"),
        LiveStickerItem("stk_party", "Frog", "🥳", "Party!"),
        LiveStickerItem("stk_music", "Frog", "🎵", "Vibe"),
        LiveStickerItem("stk_star", "Lemon", "🌟", "Star"),
        LiveStickerItem("stk_rocket", "Lemon", "🚀", "Boost!")
    )

    val textBubblePresets = listOf(
        TextBubblePreset("default", "Classic Dark", 0x66000000, 0x33FFFFFF),
        TextBubblePreset("cosmic_glow", "Cosmic Violet", 0x8839237A, 0xAA8B6BFF),
        TextBubblePreset("royal_gold", "Royal Gold", 0x884F3507, 0xFFFFD54F),
        TextBubblePreset("rose_velvet", "Rose Velvet", 0x885C163B, 0xFFFF6CA8),
        TextBubblePreset("ocean_neon", "Ocean Neon", 0x880B3B54, 0xFF38BDF8)
    )
}

data class LiveStickerItem(
    val code: String,
    val pack: String,
    val emoji: String,
    val label: String
)

data class TextBubblePreset(
    val id: String,
    val name: String,
    val bgArgb: Long,
    val borderArgb: Long
)


package com.example.data.schema

import androidx.annotation.Keep
import com.example.data.AgentProfile
import com.example.data.CURRENT_POLICY_VERSION
import com.example.data.LiveRoom
import com.example.data.UserProfile
import com.example.data.WalletTransaction
import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Canonical Firestore collection & subcollection paths for LALA LIVE's core economic system.
 * Paths match `/firebase-blueprint.json` and `/firestore.rules` 1:1.
 */
object FirestoreCollections {
    const val USERS = "users"
    const val WALLETS = "wallets"
    const val WALLET_TRANSACTIONS = "walletTransactions"
    const val LIVE_ROOMS = "liveRooms"
    const val LIVE_ROOM_SEATS = "seats"
    const val LIVE_ROOM_MESSAGES = "messages"
    const val AGENCIES = "agents"
    const val HOST_APPLICATIONS = "hostApplications"
    const val AGENCY_COMMISSIONS = "agencyCommissions"
    const val AGENCY_JOIN_REQUESTS = "agencyJoinRequests"
    const val GIFT_CATALOG = "giftCatalog"
    const val GIFT_TRANSACTIONS = "giftTransactions"
    const val COIN_SELLERS = "coinSellers"
    const val COIN_RECHARGES = "coinRecharges"
    const val PLATFORM_FINANCE = "platformFinance"
    const val APP_SETTINGS = "appSettings"

    const val DOC_GLOBAL_SETTINGS = "global"
    const val DOC_FINANCE_SUMMARY = "summary"

    fun userDoc(db: FirebaseFirestore, userId: String): DocumentReference =
        db.collection(USERS).document(userId)

    fun userWallets(db: FirebaseFirestore, userId: String): CollectionReference =
        userDoc(db, userId).collection(WALLETS)

    fun userWalletDoc(db: FirebaseFirestore, userId: String, walletType: WalletAccountType): DocumentReference =
        userWallets(db, userId).document(walletType.firestoreValue)

    fun userTransactions(db: FirebaseFirestore, userId: String): CollectionReference =
        userDoc(db, userId).collection(WALLET_TRANSACTIONS)

    fun liveRoomDoc(db: FirebaseFirestore, roomId: String): DocumentReference =
        db.collection(LIVE_ROOMS).document(roomId)

    fun liveRoomSeats(db: FirebaseFirestore, roomId: String): CollectionReference =
        liveRoomDoc(db, roomId).collection(LIVE_ROOM_SEATS)

    fun liveRoomMessages(db: FirebaseFirestore, roomId: String): CollectionReference =
        liveRoomDoc(db, roomId).collection(LIVE_ROOM_MESSAGES)

    fun agencyDoc(db: FirebaseFirestore, agentUid: String): DocumentReference =
        db.collection(AGENCIES).document(agentUid)

    fun agencyHostApplications(db: FirebaseFirestore, agentUid: String): CollectionReference =
        agencyDoc(db, agentUid).collection(HOST_APPLICATIONS)

    fun agencyCommissions(db: FirebaseFirestore): CollectionReference =
        db.collection(AGENCY_COMMISSIONS)

    fun giftTransactions(db: FirebaseFirestore): CollectionReference =
        db.collection(GIFT_TRANSACTIONS)

    fun platformFinanceSummaryDoc(db: FirebaseFirestore): DocumentReference =
        db.collection(PLATFORM_FINANCE).document(DOC_FINANCE_SUMMARY)

    fun globalAppSettingsDoc(db: FirebaseFirestore): DocumentReference =
        db.collection(APP_SETTINGS).document(DOC_GLOBAL_SETTINGS)
}

// =================================================================================================
// 1. USERS SCHEMA (/users/{userId})
// =================================================================================================

enum class UserRole(val firestoreValue: String) {
    USER("user"),
    CEO("ceo"),
    MAIN_ADMIN("main_admin"),
    GENERAL_MANAGER("general_manager"),
    BD_MANAGER("bd_manager"),
    AGENCY_MANAGER("agency_manager"),
    FINANCE_ADMIN("finance_admin"),
    CUSTOMER_SUPPORT("customer_support"),
    MODERATOR("moderator"),
    COIN_SELLER("coin_seller"),
    AGENCY_OWNER("agency_owner"),
    HOST("host");

    companion object {
        fun fromValue(raw: String?): UserRole =
            entries.firstOrNull { it.firestoreValue == raw } ?: USER
    }
}

enum class AccountStatus(val firestoreValue: String) {
    ACTIVE("active"),
    MUTED("muted"),
    SUSPENDED("suspended"),
    BANNED("banned");

    companion object {
        fun fromValue(raw: String?): AccountStatus =
            entries.firstOrNull { it.firestoreValue == raw } ?: ACTIVE
    }
}

enum class ProfilePrivacy(val firestoreValue: String) {
    PUBLIC("public"),
    FRIENDS("friends"),
    PRIVATE("private");

    companion object {
        fun fromValue(raw: String?): ProfilePrivacy =
            entries.firstOrNull { it.firestoreValue == raw } ?: PUBLIC
    }
}

/**
 * Core economic User entity stored at `/users/{userId}`.
 * Uses zero `is`-prefixed Booleans and safe nullable `@ServerTimestamp` fields.
 */
@Keep
@IgnoreExtraProperties
data class EconomicUser(
    @DocumentId val id: String = "",
    val userId: String = "",
    val lalaId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val countryCode: String = "US",
    val countryName: String? = "United States",
    val bio: String? = null,
    val gender: String? = "unspecified",
    val avatarUri: String? = null,
    val coverUri: String? = null,
    val profilePrivacy: String = ProfilePrivacy.PUBLIC.firestoreValue,
    val vipTier: Int = 0,
    val wealthLevel: Int = 1,
    val charmLevel: Int = 1,
    val coinsBalance: Long = 0L,
    val pointsBalance: Long = 0L,
    val rewardPointsBalance: Long = 0L,
    val unconfirmedPoints: Long = 0L,
    val friendsCount: Int = 0,
    val followingCount: Int = 0,
    val followersCount: Int = 0,
    val visitorsCount: Int = 0,
    val totalLikes: Int = 0,
    val receivedGiftsCount: Int = 0,
    val policyVersion: String? = CURRENT_POLICY_VERSION,
    val policyAcceptedAt: Timestamp? = null,
    val role: String = UserRole.USER.firestoreValue,
    val agentActive: Boolean = false,
    val agencyName: String? = null,
    val agencyCode: String? = null,
    val agencyIdCode: String? = null,
    val agentLevel: String = "NONE",
    val accountStatus: String = AccountStatus.ACTIVE.firestoreValue,
    val coinSellerBadge: Boolean = false,
    val hostVerified: Boolean = false,
    val hostAgencyUid: String? = null,
    val specialBadge: String? = null,
    val online: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedRole(): UserRole = UserRole.fromValue(role)
    fun resolvedStatus(): AccountStatus = AccountStatus.fromValue(accountStatus)
    fun resolvedPrivacy(): ProfilePrivacy = ProfilePrivacy.fromValue(profilePrivacy)

    /** Produces a `firestore.rules`-compliant creation payload with null keys stripped. */
    fun toCreateMap(): Map<String, Any> = mapOf<String, Any?>(
        "userId" to userId,
        "lalaId" to lalaId,
        "displayName" to displayName.take(60),
        "email" to email?.take(120),
        "countryCode" to countryCode.take(8),
        "countryName" to countryName?.take(60),
        "bio" to bio?.take(240),
        "gender" to gender,
        "avatarUri" to com.example.data.WalletEconomyCalculator.sanitizeMediaUri(avatarUri),
        "coverUri" to com.example.data.WalletEconomyCalculator.sanitizeMediaUri(coverUri),
        "profilePrivacy" to resolvedPrivacy().firestoreValue,
        "vipTier" to vipTier.coerceAtLeast(0),
        "wealthLevel" to wealthLevel.coerceAtLeast(1),
        "charmLevel" to charmLevel.coerceAtLeast(1),
        "coinsBalance" to coinsBalance.coerceAtLeast(0),
        "pointsBalance" to pointsBalance.coerceAtLeast(0),
        "rewardPointsBalance" to rewardPointsBalance.coerceAtLeast(0),
        "unconfirmedPoints" to unconfirmedPoints.coerceAtLeast(0),
        "friendsCount" to friendsCount.coerceAtLeast(0),
        "followingCount" to followingCount.coerceAtLeast(0),
        "followersCount" to followersCount.coerceAtLeast(0),
        "visitorsCount" to visitorsCount.coerceAtLeast(0),
        "totalLikes" to totalLikes.coerceAtLeast(0),
        "receivedGiftsCount" to receivedGiftsCount.coerceAtLeast(0),
        "policyVersion" to policyVersion,
        "policyAcceptedAt" to FieldValue.serverTimestamp(),
        "role" to resolvedRole().firestoreValue,
        "agentActive" to agentActive,
        "agencyName" to agencyName?.take(80),
        "agencyCode" to agencyCode?.take(24),
        "agencyIdCode" to agencyIdCode?.take(24),
        "agentLevel" to agentLevel,
        "accountStatus" to resolvedStatus().firestoreValue,
        "coinSellerBadge" to coinSellerBadge,
        "hostVerified" to hostVerified,
        "hostAgencyUid" to hostAgencyUid?.take(128),
        "specialBadge" to specialBadge?.take(40),
        "online" to online,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }

    companion object {
        fun fromUserProfile(profile: UserProfile): EconomicUser = EconomicUser(
            id = profile.id,
            userId = profile.userId,
            lalaId = profile.lalaId,
            displayName = profile.displayName,
            email = profile.email,
            countryCode = profile.countryCode,
            countryName = profile.countryName,
            bio = profile.bio,
            gender = profile.gender,
            avatarUri = profile.avatarUri,
            coverUri = profile.coverUri,
            profilePrivacy = profile.profilePrivacy,
            vipTier = profile.vipTier,
            wealthLevel = profile.wealthLevel,
            charmLevel = profile.charmLevel,
            coinsBalance = profile.coinsBalance,
            pointsBalance = profile.pointsBalance,
            rewardPointsBalance = profile.rewardPointsBalance,
            unconfirmedPoints = profile.unconfirmedPoints,
            friendsCount = profile.friendsCount,
            followingCount = profile.followingCount,
            followersCount = profile.followersCount,
            visitorsCount = profile.visitorsCount,
            totalLikes = profile.totalLikes,
            receivedGiftsCount = profile.receivedGiftsCount,
            policyVersion = profile.policyVersion,
            policyAcceptedAt = profile.policyAcceptedAt,
            role = profile.role,
            agentActive = profile.agentActive,
            agencyName = profile.agencyName,
            agencyCode = profile.agencyCode,
            agencyIdCode = profile.agencyIdCode,
            agentLevel = profile.agentLevel,
            accountStatus = profile.accountStatus,
            coinSellerBadge = profile.coinSellerBadge,
            hostVerified = profile.hostVerified,
            hostAgencyUid = profile.hostAgencyUid,
            specialBadge = profile.specialBadge,
            online = profile.online,
            createdAt = profile.createdAt,
            updatedAt = profile.updatedAt
        )
    }
}

// =================================================================================================
// 2. WALLETS SCHEMA (/users/{userId}/wallets/{walletId})
// =================================================================================================

enum class WalletAccountType(val firestoreValue: String, val defaultCurrency: WalletCurrency) {
    COINS("coins", WalletCurrency.COINS),
    REWARD_POINTS("reward_points", WalletCurrency.POINTS),
    AGENCY_COMMISSION("agency_commission", WalletCurrency.POINTS),
    SELLER_INVENTORY("seller_inventory", WalletCurrency.COINS);

    companion object {
        fun fromValue(raw: String?): WalletAccountType =
            entries.firstOrNull { it.firestoreValue == raw } ?: COINS
    }
}

enum class WalletCurrency(val firestoreValue: String) {
    COINS("COINS"),
    POINTS("POINTS");

    companion object {
        fun fromValue(raw: String?): WalletCurrency =
            entries.firstOrNull { it.firestoreValue == raw } ?: COINS
    }
}

enum class WalletStatus(val firestoreValue: String) {
    ACTIVE("active"),
    FROZEN("frozen"),
    CLOSED("closed");

    companion object {
        fun fromValue(raw: String?): WalletStatus =
            entries.firstOrNull { it.firestoreValue == raw } ?: ACTIVE
    }
}

/**
 * Dedicated real-time Wallet entity stored at `/users/{userId}/wallets/{walletId}`.
 * Segregates Sender Coins, Receiver Reward Points, Agency Commission, and Seller Inventory balances.
 */
@Keep
@IgnoreExtraProperties
data class Wallet(
    @DocumentId val id: String = "",
    val userId: String = "",
    val walletType: String = WalletAccountType.COINS.firestoreValue,
    val currency: String = WalletCurrency.COINS.firestoreValue,
    val availableBalance: Int = 0,
    val lockedBalance: Int = 0,
    val lifetimeEarned: Int = 0,
    val lifetimeSpent: Int = 0,
    val conversionRate: Int = 100, // 100 points -> 100 coins (CEO-configurable)
    val status: String = WalletStatus.ACTIVE.firestoreValue,
    val agencyUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedType(): WalletAccountType = WalletAccountType.fromValue(walletType)
    fun resolvedCurrency(): WalletCurrency = WalletCurrency.fromValue(currency)
    fun resolvedStatus(): WalletStatus = WalletStatus.fromValue(status)

    fun toCreateMap(): Map<String, Any> = mapOf<String, Any?>(
        "userId" to userId,
        "walletType" to resolvedType().firestoreValue,
        "currency" to resolvedCurrency().firestoreValue,
        "availableBalance" to availableBalance.coerceAtLeast(0),
        "lockedBalance" to lockedBalance.coerceAtLeast(0),
        "lifetimeEarned" to lifetimeEarned.coerceAtLeast(0),
        "lifetimeSpent" to lifetimeSpent.coerceAtLeast(0),
        "conversionRate" to conversionRate.coerceIn(1, 1000),
        "status" to resolvedStatus().firestoreValue,
        "agencyUid" to agencyUid?.take(128),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

// =================================================================================================
// 3. TRANSACTIONS SCHEMA (/users/{userId}/walletTransactions/{txId} & /giftTransactions/{txId})
// =================================================================================================

enum class TransactionType(val firestoreValue: String) {
    COIN_TOPUP("coin_topup"),
    COIN_RECHARGE("coin_recharge"),
    ADMIN_ADJUST("admin_adjust"),
    POINT_EXCHANGE("point_exchange"),
    GIFT_SENT("gift_sent"),
    GIFT_RECEIVED("gift_received"),
    AGENCY_COMMISSION("agency_commission"),
    TRANSFER("transfer"),
    REWARD_CLAIM("reward_claim"),
    SALARY_PAYOUT("salary_payout"),
    WITHDRAWAL("withdrawal"),
    REDEEM_CODE("redeem_code");

    companion object {
        fun fromValue(raw: String?): TransactionType =
            entries.firstOrNull { it.firestoreValue == raw } ?: REWARD_CLAIM
    }
}

enum class TransactionDirection(val firestoreValue: String) {
    GAIN("gain"),
    EXPENSE("expense");

    companion object {
        fun fromValue(raw: String?): TransactionDirection =
            entries.firstOrNull { it.firestoreValue == raw } ?: GAIN
    }
}

enum class TransactionStatus(val firestoreValue: String) {
    COMPLETED("completed"),
    PENDING("pending"),
    REJECTED("rejected");

    companion object {
        fun fromValue(raw: String?): TransactionStatus =
            entries.firstOrNull { it.firestoreValue == raw } ?: COMPLETED
    }
}

/**
 * Pure calculation value object enforcing the 70/30 Gift Distribution & separate Agency Commission
 * rule: for 100,000 coins sent, 70,000 reward points go to the receiver, 30,000 remain as platform
 * share, and agency commission (default 4%) is credited separately without reducing host rewards.
 */
data class GiftEconomySplit(
    val coinsSpent: Int,
    val receiverRewardPoints: Int,
    val platformShareCoins: Int,
    val agencyCommissionRate: Int,
    val agencyCommissionPoints: Int
) {
    companion object {
        fun calculate(
            coinsSpent: Int,
            receiverPercent: Int = 70,
            agencyCommissionRate: Int = 0
        ): GiftEconomySplit {
            val safeCoins = coinsSpent.coerceAtLeast(0)
            val clampedReceiverPct = receiverPercent.coerceIn(1, 99)
            val receiverReward = (safeCoins.toLong() * clampedReceiverPct / 100L).toInt()
            val platformShare = (safeCoins - receiverReward).coerceAtLeast(0)
            val clampedAgencyRate = agencyCommissionRate.coerceIn(0, 20)
            val agencyPoints = if (clampedAgencyRate > 0) {
                (receiverReward.toLong() * clampedAgencyRate / 100L).toInt()
            } else {
                0
            }
            return GiftEconomySplit(
                coinsSpent = safeCoins,
                receiverRewardPoints = receiverReward,
                platformShareCoins = platformShare,
                agencyCommissionRate = clampedAgencyRate,
                agencyCommissionPoints = agencyPoints
            )
        }
    }
}

/**
 * Canonical Economic Transaction entity matching `/users/{userId}/walletTransactions/{txId}`.
 */
@Keep
@IgnoreExtraProperties
data class EconomicTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = TransactionType.REWARD_CLAIM.firestoreValue,
    val direction: String = TransactionDirection.GAIN.firestoreValue,
    val title: String = "",
    val accountType: String = "Coins account", // Coins account, Agent Account, Points, Reward Wallet
    val targetId: String? = null,
    val amount: Long = 0L,
    val balanceAfter: Long = 0L,
    val status: String = TransactionStatus.COMPLETED.firestoreValue,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun resolvedType(): TransactionType = TransactionType.fromValue(type)
    fun resolvedDirection(): TransactionDirection = TransactionDirection.fromValue(direction)
    fun resolvedStatus(): TransactionStatus = TransactionStatus.fromValue(status)

    fun toCreateMap(): Map<String, Any> = mapOf<String, Any?>(
        "userId" to userId,
        "type" to resolvedType().firestoreValue,
        "direction" to resolvedDirection().firestoreValue,
        "title" to title.take(120),
        "accountType" to accountType,
        "targetId" to targetId?.take(64),
        "amount" to amount.coerceAtLeast(1L),
        "balanceAfter" to balanceAfter.coerceAtLeast(0L),
        "status" to resolvedStatus().firestoreValue,
        "createdAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }

    companion object {
        fun fromWalletTransaction(tx: WalletTransaction): EconomicTransaction = EconomicTransaction(
            id = tx.id,
            userId = tx.userId,
            type = tx.type,
            direction = tx.direction,
            title = tx.title,
            accountType = tx.accountType,
            targetId = tx.targetId,
            amount = tx.amount,
            balanceAfter = tx.balanceAfter,
            status = tx.status,
            createdAt = tx.createdAt
        )
    }
}

// =================================================================================================
// 4. LIVE ROOMS SCHEMA (/liveRooms/{roomId}, /seats/{seatIndex}, /messages/{messageId})
// =================================================================================================

enum class RoomType(val firestoreValue: String) {
    VIDEO("video"),
    VOICE_PARTY("voice_party");

    companion object {
        fun fromValue(raw: String?): RoomType =
            entries.firstOrNull { it.firestoreValue == raw } ?: VIDEO
    }
}

enum class RoomStatus(val firestoreValue: String) {
    LIVE("live"),
    ENDED("ended"),
    SUSPENDED("suspended");

    companion object {
        fun fromValue(raw: String?): RoomStatus =
            entries.firstOrNull { it.firestoreValue == raw } ?: LIVE
    }
}

/**
 * Canonical Live Room entity stored at `/liveRooms/{roomId}` powering video broadcasts,
 * multi-seat voice/video party rooms, PK battles, live boosts, and real-time gifting.
 */
@Keep
@IgnoreExtraProperties
data class EconomicLiveRoom(
    @DocumentId val id: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val hostLalaId: String = "",
    val hostCountry: String = "Global",
    val title: String = "",
    val description: String? = null,
    val category: String = "Chatting",
    val language: String = "English",
    val roomType: String = RoomType.VIDEO.firestoreValue,
    val seatCount: Int = 9,
    val privateRoom: Boolean = false,
    val status: String = RoomStatus.LIVE.firestoreValue,
    val pkActive: Boolean = false,
    val viewerCount: Int = 1,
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
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedRoomType(): RoomType = RoomType.fromValue(roomType)
    fun resolvedStatus(): RoomStatus = RoomStatus.fromValue(status)

    fun toCreateMap(): Map<String, Any> = mapOf<String, Any?>(
        "hostUid" to hostUid,
        "hostName" to hostName.take(60),
        "hostLalaId" to hostLalaId.take(24),
        "hostCountry" to hostCountry.take(32),
        "title" to title.take(100),
        "description" to description?.take(240),
        "category" to category.take(40),
        "language" to language.take(40),
        "roomType" to resolvedRoomType().firestoreValue,
        "seatCount" to seatCount.coerceIn(0, 16),
        "privateRoom" to privateRoom,
        "status" to RoomStatus.LIVE.firestoreValue,
        "pkActive" to pkActive,
        "viewerCount" to viewerCount.coerceAtLeast(0),
        "pointsEarned" to pointsEarned.coerceAtLeast(0),
        "durationSeconds" to durationSeconds.coerceAtLeast(0),
        "newFollowers" to newFollowers.coerceAtLeast(0),
        "boosted" to boosted,
        "featured" to featured,
        "boostMultiplier" to boostMultiplier.coerceIn(1, 20),
        "bannerText" to bannerText?.take(120),
        "moderationLocked" to moderationLocked,
        "roomPassword" to roomPassword?.take(24),
        "roomTheme" to roomTheme.take(40),
        "popularityScore" to popularityScore.coerceAtLeast(0),
        "videoParty" to videoParty,
        "moderatorUids" to moderatorUids.take(20),
        "micRequests" to micRequests.take(30),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }

    companion object {
        fun fromLiveRoom(room: LiveRoom): EconomicLiveRoom = EconomicLiveRoom(
            id = room.id,
            hostUid = room.hostUid,
            hostName = room.hostName,
            hostLalaId = room.hostLalaId,
            hostCountry = room.hostCountry,
            title = room.title,
            description = room.description,
            category = room.category,
            language = room.language,
            roomType = room.roomType,
            seatCount = room.seatCount,
            privateRoom = room.privateRoom,
            status = room.status,
            pkActive = room.pkActive,
            viewerCount = room.viewerCount,
            pointsEarned = room.pointsEarned,
            durationSeconds = room.durationSeconds,
            newFollowers = room.newFollowers,
            boosted = room.boosted,
            featured = room.featured,
            boostMultiplier = room.boostMultiplier,
            bannerText = room.bannerText,
            moderationLocked = room.moderationLocked,
            roomPassword = room.roomPassword,
            roomTheme = room.roomTheme,
            popularityScore = room.popularityScore,
            videoParty = room.videoParty,
            moderatorUids = room.moderatorUids,
            micRequests = room.micRequests,
            createdAt = room.createdAt,
            updatedAt = room.updatedAt
        )
    }
}

/**
 * Mic/guest seat state stored at `/liveRooms/{roomId}/seats/{seatIndex}`.
 */
@Keep
@IgnoreExtraProperties
data class RoomParticipantSeat(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val hostUid: String = "",
    val seatNumber: Int = 1,
    val occupantUid: String? = null,
    val occupantName: String? = null,
    val muted: Boolean = false,
    val locked: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf<String, Any?>(
        "roomId" to roomId,
        "hostUid" to hostUid,
        "seatNumber" to seatNumber.coerceIn(1, 16),
        "occupantUid" to occupantUid?.take(128),
        "occupantName" to occupantName?.take(60),
        "muted" to muted,
        "locked" to locked,
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

/**
 * Chat, join, system, or gift event stored at `/liveRooms/{roomId}/messages/{messageId}`.
 */
@Keep
@IgnoreExtraProperties
data class RoomEconomicEvent(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderLevel: Int? = 1,
    val type: String = "chat", // chat, join, gift, system
    val text: String = "",
    val giftName: String? = null,
    val giftValue: Int? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf<String, Any?>(
        "roomId" to roomId,
        "senderUid" to senderUid,
        "senderName" to senderName.take(60),
        "senderLevel" to senderLevel?.coerceIn(1, 200),
        "type" to type,
        "text" to text.take(300),
        "giftName" to giftName?.take(60),
        "giftValue" to giftValue?.coerceAtLeast(0),
        "createdAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

// =================================================================================================
// 5. AGENCY STRUCTURES SCHEMA (/agents/{agentUid}, /hostApplications/{appId}, /agencyCommissions/{giftTxId})
// =================================================================================================

enum class AgencyTier(val firestoreValue: String, val defaultCommissionRate: Int) {
    D("D", 4),
    C("C", 8),
    B("B", 12),
    A("A", 16),
    S("S", 20);

    companion object {
        fun fromValue(raw: String?): AgencyTier =
            entries.firstOrNull { it.firestoreValue == raw } ?: D
    }
}

enum class AgencyStatus(val firestoreValue: String) {
    PENDING("pending"),
    APPROVED("approved"),
    REJECTED("rejected"),
    SUSPENDED("suspended");

    companion object {
        fun fromValue(raw: String?): AgencyStatus =
            entries.firstOrNull { it.firestoreValue == raw } ?: PENDING
    }
}

/**
 * Canonical Agency structure stored at `/agents/{agentUid}`.
 * New agencies start at the 4% default commission rate; commissions accrue separately from host 70% rewards.
 */
@Keep
@IgnoreExtraProperties
data class Agency(
    @DocumentId val id: String = "",
    val agentUid: String = "",
    val agencyName: String = "",
    val country: String = "United States",
    val agentLevel: String = AgencyTier.D.firestoreValue,
    val commissionRate: Int = 4,
    val inviteCode: String = "",
    val status: String = AgencyStatus.PENDING.firestoreValue,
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
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedTier(): AgencyTier = AgencyTier.fromValue(agentLevel)
    fun resolvedStatus(): AgencyStatus = AgencyStatus.fromValue(status)

    fun toCreateMap(): Map<String, Any> = mapOf<String, Any?>(
        "agentUid" to agentUid,
        "agencyName" to agencyName.take(80),
        "country" to country.take(40),
        "agentLevel" to resolvedTier().firestoreValue,
        "commissionRate" to commissionRate.coerceIn(0, 50),
        "inviteCode" to inviteCode.take(24),
        "status" to resolvedStatus().firestoreValue,
        "hostCount" to hostCount.coerceAtLeast(0),
        "subAgentCount" to subAgentCount.coerceAtLeast(0),
        "earnedToday" to earnedToday.coerceAtLeast(0),
        "accumulatedEarnings" to accumulatedEarnings.coerceAtLeast(0),
        "agencyIdCode" to agencyIdCode?.take(24),
        "ownerName" to ownerName?.take(60),
        "ownerLalaId" to ownerLalaId?.take(24),
        "bdManagerUid" to bdManagerUid?.take(128),
        "bdManagerName" to bdManagerName?.take(60),
        "dailyTargetPoints" to dailyTargetPoints.coerceAtLeast(0),
        "monthlyTargetPoints" to monthlyTargetPoints.coerceAtLeast(0),
        "enabled" to enabled,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }

    companion object {
        fun fromAgentProfile(agent: AgentProfile): Agency = Agency(
            id = agent.id,
            agentUid = agent.agentUid,
            agencyName = agent.agencyName,
            country = agent.country,
            agentLevel = agent.agentLevel,
            commissionRate = agent.commissionRate,
            inviteCode = agent.inviteCode,
            status = agent.status,
            hostCount = agent.hostCount,
            subAgentCount = agent.subAgentCount,
            earnedToday = agent.earnedToday,
            accumulatedEarnings = agent.accumulatedEarnings,
            agencyIdCode = agent.agencyIdCode,
            ownerName = agent.ownerName,
            ownerLalaId = agent.ownerLalaId,
            bdManagerUid = agent.bdManagerUid,
            bdManagerName = agent.bdManagerName,
            dailyTargetPoints = agent.dailyTargetPoints,
            monthlyTargetPoints = agent.monthlyTargetPoints,
            enabled = agent.enabled,
            createdAt = agent.createdAt,
            updatedAt = agent.updatedAt
        )
    }
}

/**
 * Agency host application / membership record stored at `/agents/{agentUid}/hostApplications/{appId}`.
 */
@Keep
@IgnoreExtraProperties
data class AgencyHostMembership(
    @DocumentId val id: String = "",
    val agentUid: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val hostLalaId: String = "",
    val requestType: String = "join", // join, leave
    val status: String = "pending",   // pending, approved, rejected, quit
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "agentUid" to agentUid,
        "hostUid" to hostUid,
        "hostName" to hostName.take(60),
        "hostLalaId" to hostLalaId.take(24),
        "requestType" to requestType,
        "status" to status,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

/**
 * Deterministic anti-duplicate agency commission payout ledger stored at `/agencyCommissions/{giftTxId}`.
 */
@Keep
@IgnoreExtraProperties
data class AgencyCommissionEntry(
    @DocumentId val id: String = "",
    val giftTxId: String = "",
    val agencyUid: String = "",
    val agencyName: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val senderUid: String = "",
    val giftCoinsSpent: Int = 0,
    val commissionRate: Int = 4,
    val commissionPoints: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "giftTxId" to giftTxId,
        "agencyUid" to agencyUid,
        "agencyName" to agencyName.take(80),
        "hostUid" to hostUid,
        "hostName" to hostName.take(60),
        "senderUid" to senderUid,
        "giftCoinsSpent" to giftCoinsSpent.coerceAtLeast(1),
        "commissionRate" to commissionRate.coerceIn(0, 50),
        "commissionPoints" to commissionPoints.coerceAtLeast(0),
        "createdAt" to FieldValue.serverTimestamp()
    )
}

package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// --- LALA LIVE: SOCIAL NETWORK, CALLING, 12-CATEGORY GIFT CENTER & AGENCY COMMISSION MODELS ---

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val lalaId: String = "",
    val username: String? = null,
    val displayName: String = "",
    val bio: String? = null,
    val countryCode: String = "US",
    val countryName: String? = "United States",
    val avatarUri: String? = null,
    val coverUri: String? = null,
    val profilePrivacy: String = "public", // public, friends, private
    val vipTier: Int = 0,
    val vipExpiresAtMillis: Long = 0L,
    val userLevel: Int = 1,
    val totalGiftedCoins: Long = 0L,
    val streamingLevel: Int = 1,
    val streamingXp: Long = 0L,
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
    val specialBadge: String? = null,
    val coinSellerActive: Boolean = false,
    val coinSellerCode: String? = null,
    val coinSellerBadge: Boolean = false,
    val bdBadge: Boolean = false,
    val agencyBadge: Boolean = false,
    val assignedBadges: List<String> = emptyList(),
    val assignedFrames: List<String> = emptyList(),
    val hostVerified: Boolean = false,
    val faceVerificationStatus: String = "pending_verification",
    val blueTickVerified: Boolean = false,
    val online: Boolean = true,
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val friendsCount: Int = 0,
    val totalLikes: Int = 0,
    val receivedGiftsCount: Int = 0,
    val rewardPointsTotal: Int = 0,
    val agencyUid: String? = null,
    val agencyName: String? = null,
    val agencyCode: String? = null,
    val currentLiveRoomId: String? = null,
    val currentLiveRoomType: String? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasActiveBlueTick(): Boolean =
        blueTickVerified && faceVerificationStatus.equals("verified", ignoreCase = true)

    fun isEffectivelyOnline(): Boolean = online
}

@Keep
@IgnoreExtraProperties
data class FollowEdge(
    @DocumentId val id: String = "",
    val followerUid: String = "",
    val targetUid: String = "",
    val followerName: String = "",
    val targetName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val fromName: String = "",
    val toName: String = "",
    val status: String = "pending", // pending, accepted, rejected
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Friendship(
    @DocumentId val id: String = "",
    val userUids: List<String> = emptyList(),
    val userNames: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ProfileVisitRecord(
    @DocumentId val id: String = "",
    val visitorUid: String = "",
    val targetUid: String = "",
    val visitorName: String = "",
    val visitorLalaId: String = "",
    val visitorAvatarUri: String? = null,
    val visitorGender: String = "Male",
    val visitorLevel: Int = 1,
    val visitorVipTier: Int = 0,
    val visitCount: Int = 1,
    val lastVisitedAtMillis: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val callerUid: String = "",
    val callerName: String = "",
    val calleeUid: String = "",
    val calleeName: String = "",
    val callType: String = "audio", // audio, video
    val status: String = "ringing", // ringing, active, ended, rejected, missed
    val durationSeconds: Int = 0,
    val coinsPerMinute: Int = 0,
    val billingMode: String = "per_minute", // per_minute, per_call
    val receiverRewardPercent: Int = 50,
    val maxDurationMinutes: Int = 60,
    val billedMinutes: Int = 0,
    val totalCoinsCharged: Long = 0L,
    val receiverDiamondsAwarded: Long = 0L,
    val endedByUid: String? = null,
    val endReason: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CallBillingTickResult(
    val chargedCoins: Long,
    val remainingCoins: Long,
    val billedMinutes: Int,
    val totalCoinsCharged: Long,
    val receiverDiamondsAwarded: Long,
    val insufficientBalance: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class GiftCenterItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val category: String = "Normal",
    val coinCost: Int = 10,
    val emoji: String = "🎁",
    val effectLabel: String? = null,
    val enabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val animationUrl: String? = null,
    val priceCoins: Int? = null,
    val deleted: Boolean = false,
    val receiverRewardPercent: Int? = null,
    val platformSharePercent: Int? = null,
    val displayOrder: Int = 100,
    val isAnimated: Boolean = false,
    val hasSound: Boolean = false,
    val soundUrl: String? = null
) {
    fun effectiveCoinCost(): Int = (priceCoins?.takeIf { it > 0 } ?: coinCost).coerceAtLeast(1)
    fun isAvailableForPurchase(): Boolean = enabled && !deleted
}

@Keep
@IgnoreExtraProperties
data class GiftTransaction(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val receiverUid: String = "",
    val receiverName: String = "",
    val roomId: String? = null,
    val sourceType: String = "live_gift",
    val giftId: String = "",
    val giftName: String = "",
    val giftCategory: String = "Normal",
    val giftEmoji: String = "🎁",
    val quantity: Int = 1,
    val coinsSpent: Int = 0,
    val receiverRewardPoints: Int = 0,
    val platformShareCoins: Int = 0,
    val agencyUid: String? = null,
    val agencyName: String? = null,
    val agencyCommissionRate: Int = 0,
    val agencyCommissionPoints: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AgencyCommissionRecord(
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
)

@Keep
@IgnoreExtraProperties
data class AgencyJoinRequest(
    @DocumentId val id: String = "",
    val userUid: String = "",
    val userName: String = "",
    val userLalaId: String = "",
    val targetAgentUid: String = "",
    val targetAgencyName: String = "",
    val targetAgencyCode: String = "",
    val requestType: String = "join", // join, leave, transfer
    val status: String = "pending", // pending, approved, rejected
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlatformFinanceSummary(
    @DocumentId val id: String = "summary",
    val totalCoinsSpent: Long = 0L,
    val totalReceiverRewards: Long = 0L,
    val totalPlatformRevenue: Long = 0L,
    val totalAgencyCommissions: Long = 0L,
    val totalGiftCount: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class GiftLeaderboardRow(
    val uid: String,
    val displayName: String,
    val totalVolume: Long,
    val giftCount: Int
)

enum class GiftRankingPeriod(val label: String, val windowSeconds: Long) {
    DAILY("Daily", 86_400L),
    WEEKLY("Weekly", 86_400L * 7L),
    MONTHLY("Monthly", 86_400L * 30L)
}

object SocialEconomyCatalogs {
    val giftCategories = listOf(
        "Hot",
        "Lucky",
        "Kings",
        "Level",
        "Normal",
        "Premium",
        "Luxury",
        "VIP",
        "Animated",
        "Voice",
        "Vehicle",
        "Royal",
        "Festival",
        "Special Event",
        "Exclusive",
        "Entry Effects",
        "Profile Decorations"
    )

    val defaultGiftCatalog = listOf(
        // Hot
        GiftCenterItem("gc_hot_heart", "Sweet Heart", "Hot", 10, "💖", "Heart Glow", true),
        GiftCenterItem("gc_hot_rose", "Red Rose", "Hot", 50, "🌹", "Petal Sparkle", true),
        GiftCenterItem("gc_hot_kiss", "Flying Kiss", "Hot", 199, "💋", "Kiss Burst", true),
        GiftCenterItem("gc_hot_lollipop", "Candy Pop", "Hot", 299, "🍭", "Sugar Pop", true),
        GiftCenterItem("gc_hot_mic", "Golden Mic", "Hot", 520, "🎤", "Sound Wave", true, hasSound = true),
        // Animated & Voice Flagship Gifts
        GiftCenterItem("gc_anim_dragon", "Galaxy Dragon", "Animated", 999, "🐉", "Full-Screen Dragon Animation", true, isAnimated = true, hasSound = true, displayOrder = 12),
        GiftCenterItem("gc_anim_fireworks", "Diamond Fireworks", "Animated", 499, "🎆", "Luxury Starburst Animation", true, isAnimated = true, hasSound = true, displayOrder = 14),
        GiftCenterItem("gc_voice_trumpet", "Royal Trumpet", "Voice", 199, "🎺", "Royal Fanfare Voice Gift", true, isAnimated = true, hasSound = true, displayOrder = 16),
        GiftCenterItem("gc_voice_melody", "Love Melody", "Voice", 99, "🎵", "Musical Chime Voice Gift", true, isAnimated = false, hasSound = true, displayOrder = 18),
        GiftCenterItem("gc_hot_bouquet", "Love Bouquet", "Hot", 999, "💐", "Bloom Burst", true),
        GiftCenterItem("gc_hot_firework", "Sky Fireworks", "Hot", 2_500, "🎆", "Full-Screen Fireworks", true),
        GiftCenterItem("gc_hot_ring", "Diamond Ring", "Hot", 5_200, "💍", "Prism Flash", true),
        // Lucky
        GiftCenterItem("gc_lucky_clover", "Lucky Clover", "Lucky", 20, "🍀", "Lucky Spark", true),
        GiftCenterItem("gc_lucky_dice", "Lucky Dice", "Lucky", 99, "🎲", "Roll Jackpot", true),
        GiftCenterItem("gc_lucky_star", "Shooting Star", "Lucky", 288, "🌠", "Star Wish", true),
        GiftCenterItem("gc_lucky_box", "Mystery Box", "Lucky", 500, "🎁", "Lucky Drop", true),
        GiftCenterItem("gc_lucky_gem", "Fortune Gem", "Lucky", 888, "💎", "Crystal Shower", true),
        GiftCenterItem("gc_lucky_bag", "Gold Pouch", "Lucky", 1_888, "💰", "Coin Rain", true),
        GiftCenterItem("gc_lucky_lantern", "Lucky Lantern", "Lucky", 3_888, "🏮", "Floating Lanterns", true),
        GiftCenterItem("gc_lucky_trophy", "Jackpot Cup", "Lucky", 8_888, "🏆", "Confetti Rain", true),
        // Kings
        GiftCenterItem("gc_king_crown", "King Crown", "Kings", 9_999, "👑", "Royal Spotlight", true),
        GiftCenterItem("gc_king_lion", "Golden Lion", "Kings", 19_999, "🦁", "Royal Roar", true),
        GiftCenterItem("gc_king_car", "Royal Supercar", "Kings", 29_999, "🏎️", "Turbo Drift Entry", true),
        GiftCenterItem("gc_king_yacht", "King Yacht", "Kings", 50_000, "🛥️", "Ocean Wave Arrival", true),
        GiftCenterItem("gc_king_castle", "Imperial Castle", "Kings", 80_000, "🏰", "Kingdom Banner", true),
        GiftCenterItem("gc_king_jet", "Private Jet", "Kings", 100_000, "✈️", "Supersonic Flyover", true),
        GiftCenterItem("gc_king_throne", "Emperor Throne", "Kings", 150_000, "🪑", "Imperial Decree", true),
        GiftCenterItem("gc_king_dragon", "Golden Dragon", "Kings", 200_000, "🐉", "Dragon Entrance", true),
        // Level (Exclusive Level-Unlocked Gifts: LV.3, LV.5, LV.6, LV.8, LV.9, LV.10)
        GiftCenterItem("gc_lvl_wings", "Lv.3 Winged Heart", "Level", 299, "🪽", "LV3 Exclusive Wings", true),
        GiftCenterItem("gc_lvl_moon", "Lv.5 Dream Moon", "Level", 599, "🌙", "LV5 Exclusive Crescent", true),
        GiftCenterItem("gc_lvl_bear", "Lv.6 Rose Bear", "Level", 999, "🧸", "LV6 Exclusive Bear", true),
        GiftCenterItem("gc_lvl_mask", "Lv.8 Mystic Mask", "Level", 1_999, "🎭", "LV8 Exclusive Mask", true),
        GiftCenterItem("gc_lvl_crown", "Lv.9 Royal Crown", "Level", 3_999, "👑", "LV9 Exclusive Crown", true),
        GiftCenterItem("gc_lvl_castle", "Lv.10 Golden Castle", "Level", 9_999, "🏰", "LV10 Exclusive Castle", true),
        // Normal & Legacy
        GiftCenterItem("gc_rose", "Velvet Rose", "Normal", 10, "🌹", "Petal Sparkle", true),
        GiftCenterItem("gc_coffee", "Warm Espresso", "Normal", 50, "☕", "Steam Glow", true),
        GiftCenterItem("gc_mic", "Stage Mic", "Normal", 100, "🎤", "Sound Wave", true),
        // Premium
        GiftCenterItem("gc_bouquet", "Crimson Bouquet", "Premium", 500, "💐", "Bloom Burst", true),
        GiftCenterItem("gc_perfume", "Oud Elixir", "Premium", 1_000, "🧴", "Golden Mist", true),
        // Luxury
        GiftCenterItem("gc_diamond", "Obsidian Diamond", "Luxury", 5_000, "💎", "Prism Flash", true),
        GiftCenterItem("gc_watch", "Chronograph Gold", "Luxury", 10_000, "⌚", "Luxury Shimmer", true),
        // VIP
        GiftCenterItem("gc_vip_crown", "Sovereign VIP Crown", "VIP", 15_000, "👑", "Royal Spotlight", true),
        GiftCenterItem("gc_vip_scepter", "Imperial Scepter", "VIP", 25_000, "🔱", "Gilded Halo", true),
        // Animated
        GiftCenterItem("gc_fireworks", "Midnight Fireworks", "Animated", 2_500, "🎆", "Full-Screen Fireworks", true),
        GiftCenterItem("gc_phoenix", "Violet Phoenix", "Animated", 12_000, "🔥", "Wing Sweep Animation", true),
        // Vehicle
        GiftCenterItem("gc_supercar", "Obsidian Supercar", "Vehicle", 30_000, "🏎️", "Turbo Drift Entry", true),
        GiftCenterItem("gc_yacht", "Grand Yacht", "Vehicle", 50_000, "🛥️", "Ocean Wave Arrival", true),
        GiftCenterItem("gc_jet", "Royal Private Jet", "Vehicle", 100_000, "✈️", "Supersonic Flyover", true),
        // Royal
        GiftCenterItem("gc_castle", "Violet Castle", "Royal", 80_000, "🏰", "Kingdom Banner", true),
        GiftCenterItem("gc_throne", "Emperor Throne", "Royal", 150_000, "🪑", "Imperial Decree", true),
        // Festival
        GiftCenterItem("gc_lantern", "Festival Lantern", "Festival", 888, "🏮", "Floating Lanterns", true),
        GiftCenterItem("gc_crescent", "Golden Crescent", "Festival", 3_000, "🌙", "Starlit Celebration", true),
        // Special Event
        GiftCenterItem("gc_trophy", "Champion Cup", "Special Event", 8_888, "🏆", "Confetti Rain", true),
        GiftCenterItem("gc_planet", "Lala Galaxy", "Special Event", 60_000, "🪐", "Cosmic Orbit", true),
        // Exclusive
        GiftCenterItem("gc_ceo_seal", "Lala Executive Seal", "Exclusive", 200_000, "🛡️", "Global Broadcast", true),
        // Entry Effects
        GiftCenterItem("gc_entry_aurora", "Aurora Carpet Entry", "Entry Effects", 4_500, "🌌", "Room Entry Ribbon", true),
        GiftCenterItem("gc_entry_dragon", "Golden Dragon Entry", "Entry Effects", 20_000, "🐉", "Room Entry Roar", true),
        // Profile Decorations
        GiftCenterItem("gc_dec_halo", "Champagne Halo Frame", "Profile Decorations", 3_500, "✨", "Animated Avatar Ring", true),
        GiftCenterItem("gc_dec_crest", "Diamond Agency Crest", "Profile Decorations", 9_999, "💠", "Profile Hero Crest", true)
    )

    val chatStickers = listOf(
        "🎉 Celebrate!", "👑 Respect!", "🔥 On Fire!", "💎 VIP Vibes",
        "🌹 For You", "🎤 Let's Party", "💜 Much Love", "🚀 To The Moon"
    )

    val partyRoomThemes = listOf(
        "Obsidian Velvet",
        "Royal Champagne",
        "Neon Violet Club",
        "Aurora Galaxy",
        "Midnight Emerald"
    )
}

package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// --- LALA LIVE ENTERPRISE FIRESTORE MODELS (Strictly matched to firestore.rules) ---

enum class AdminPermission(
    val firestoreKey: String,
    val label: String,
    val description: String
) {
    USER_MANAGEMENT("permUserManagement", "User Management", "Search, edit profiles, change IDs, assign VIP/badges"),
    COIN_MANAGEMENT("permCoinManagement", "Coin Management", "Add or deduct user coins within configured limit"),
    COIN_SELLER_MANAGEMENT("permCoinSellerManagement", "Coin Seller Management", "Appoint, configure limits, enable/disable Coin Sellers"),
    AGENCY_MANAGEMENT("permAgencyManagement", "Agency Management", "Create, assign, transfer, configure & disable agencies"),
    HOST_MANAGEMENT("permHostManagement", "Host Management", "Register, verify, transfer, salary & suspend hosts"),
    LIVE_ROOM_MANAGEMENT("permLiveRoomManagement", "Live Room Management", "Monitor rooms, suspend broadcasts, kick/mute & lock"),
    MODERATION("permModeration", "Moderation & Safety", "Mute, block, suspend users & resolve safety reports"),
    BANNER_MANAGEMENT("permBannerManagement", "Banner Management", "Create, schedule, activate & track promo banners"),
    LIVE_BOOST("permLiveBoost", "Live Boost & Feature", "Boost live rooms & feature top hosts on Explore"),
    REWARDS_MANAGEMENT("permRewardsManagement", "Rewards & Salaries", "Configure & approve/pay host, agency & BD rewards"),
    WITHDRAWAL_MANAGEMENT("permWithdrawalManagement", "Withdrawal Approvals", "Approve, reject & mark withdrawal payouts as paid"),
    REPORTS("permReports", "Analytics & Audit Logs", "View executive KPI reports, finances & audit trail"),
    ADMIN_CREATION("permAdminCreation", "Admin Account Creation", "Create staff accounts (cannot create CEO)"),
    PERMISSION_MANAGEMENT("permPermissionManagement", "Permission Management", "Toggle permissions on other staff accounts")
}

enum class StaffRoleType(
    val code: String,
    val displayName: String,
    val defaultCoinLimit: Long, // 0 = Unlimited
    val defaultPermissions: Set<AdminPermission>
) {
    CEO(
        code = "ceo",
        displayName = "CEO / Super Admin",
        defaultCoinLimit = 0L,
        defaultPermissions = AdminPermission.entries.toSet()
    ),
    MAIN_ADMIN(
        code = "main_admin",
        displayName = "Main Admin",
        defaultCoinLimit = 0L,
        defaultPermissions = setOf(
            AdminPermission.USER_MANAGEMENT,
            AdminPermission.COIN_MANAGEMENT,
            AdminPermission.COIN_SELLER_MANAGEMENT,
            AdminPermission.AGENCY_MANAGEMENT,
            AdminPermission.HOST_MANAGEMENT,
            AdminPermission.LIVE_ROOM_MANAGEMENT,
            AdminPermission.MODERATION,
            AdminPermission.BANNER_MANAGEMENT,
            AdminPermission.LIVE_BOOST,
            AdminPermission.REWARDS_MANAGEMENT,
            AdminPermission.WITHDRAWAL_MANAGEMENT,
            AdminPermission.REPORTS,
            AdminPermission.ADMIN_CREATION
        )
    ),
    GENERAL_MANAGER(
        code = "general_manager",
        displayName = "General Manager",
        defaultCoinLimit = 0L,
        defaultPermissions = setOf(
            AdminPermission.USER_MANAGEMENT,
            AdminPermission.AGENCY_MANAGEMENT,
            AdminPermission.HOST_MANAGEMENT,
            AdminPermission.LIVE_ROOM_MANAGEMENT,
            AdminPermission.BANNER_MANAGEMENT,
            AdminPermission.LIVE_BOOST,
            AdminPermission.REPORTS
        )
    ),
    BD_MANAGER(
        code = "bd_manager",
        displayName = "BD Manager",
        defaultCoinLimit = 0L,
        defaultPermissions = setOf(
            AdminPermission.AGENCY_MANAGEMENT,
            AdminPermission.HOST_MANAGEMENT,
            AdminPermission.REPORTS
        )
    ),
    AGENCY_MANAGER(
        code = "agency_manager",
        displayName = "Agency Manager",
        defaultCoinLimit = 0L,
        defaultPermissions = setOf(
            AdminPermission.AGENCY_MANAGEMENT,
            AdminPermission.HOST_MANAGEMENT,
            AdminPermission.REWARDS_MANAGEMENT
        )
    ),
    FINANCE_ADMIN(
        code = "finance_admin",
        displayName = "Finance Admin",
        defaultCoinLimit = 0L,
        defaultPermissions = setOf(
            AdminPermission.COIN_MANAGEMENT,
            AdminPermission.COIN_SELLER_MANAGEMENT,
            AdminPermission.REWARDS_MANAGEMENT,
            AdminPermission.WITHDRAWAL_MANAGEMENT,
            AdminPermission.REPORTS
        )
    ),
    CUSTOMER_SUPPORT(
        code = "customer_support",
        displayName = "Customer Support",
        defaultCoinLimit = 0L,
        defaultPermissions = setOf(
            AdminPermission.USER_MANAGEMENT,
            AdminPermission.MODERATION
        )
    ),
    MODERATOR(
        code = "moderator",
        displayName = "Moderator",
        defaultCoinLimit = 0L,
        defaultPermissions = setOf(
            AdminPermission.LIVE_ROOM_MANAGEMENT,
            AdminPermission.MODERATION
        )
    ),
    COIN_SELLER(
        code = "coin_seller",
        displayName = "Official Coin Seller",
        defaultCoinLimit = 0L,
        defaultPermissions = emptySet()
    );

    companion object {
        fun fromCode(code: String): StaffRoleType =
            entries.firstOrNull { it.code == code } ?: MODERATOR
    }
}

@Keep
@IgnoreExtraProperties
data class StaffRole(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val lalaId: String? = null,
    val role: String = "moderator",
    val active: Boolean = true,
    val permUserManagement: Boolean = false,
    val permCoinManagement: Boolean = false,
    val permCoinSellerManagement: Boolean = false,
    val permAgencyManagement: Boolean = false,
    val permHostManagement: Boolean = false,
    val permLiveRoomManagement: Boolean = false,
    val permModeration: Boolean = false,
    val permBannerManagement: Boolean = false,
    val permLiveBoost: Boolean = false,
    val permRewardsManagement: Boolean = false,
    val permWithdrawalManagement: Boolean = false,
    val permReports: Boolean = false,
    val permAdminCreation: Boolean = false,
    val permPermissionManagement: Boolean = false,
    val coinAdjustLimit: Long = 0L, // 0 = Unlimited
    val assignedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasPermission(perm: AdminPermission): Boolean {
        if (!active) return false
        if (role == "ceo") return true
        return when (perm) {
            AdminPermission.USER_MANAGEMENT -> permUserManagement
            AdminPermission.COIN_MANAGEMENT -> permCoinManagement
            AdminPermission.COIN_SELLER_MANAGEMENT -> permCoinSellerManagement
            AdminPermission.AGENCY_MANAGEMENT -> permAgencyManagement
            AdminPermission.HOST_MANAGEMENT -> permHostManagement
            AdminPermission.LIVE_ROOM_MANAGEMENT -> permLiveRoomManagement
            AdminPermission.MODERATION -> permModeration
            AdminPermission.BANNER_MANAGEMENT -> permBannerManagement
            AdminPermission.LIVE_BOOST -> permLiveBoost
            AdminPermission.REWARDS_MANAGEMENT -> permRewardsManagement
            AdminPermission.WITHDRAWAL_MANAGEMENT -> permWithdrawalManagement
            AdminPermission.REPORTS -> permReports
            AdminPermission.ADMIN_CREATION -> permAdminCreation
            AdminPermission.PERMISSION_MANAGEMENT -> permPermissionManagement
        }
    }

    fun enabledCount(): Int = AdminPermission.entries.count { hasPermission(it) }
}

@Keep
@IgnoreExtraProperties
data class CoinSeller(
    @DocumentId val id: String = "",
    val sellerUid: String = "",
    val sellerCode: String = "",
    val displayName: String = "",
    val lalaId: String = "",
    val active: Boolean = true,
    val coinBalance: Long = 0L,
    val dailyLimit: Long = 0L, // 0 = Unlimited
    val maxPerTx: Long = 0L,   // 0 = Unlimited
    val commissionRate: Int = 5,
    val totalCoinsSold: Long = 0L,
    val totalOrders: Int = 0,
    val totalCommission: Long = 0L,
    val paymentMethods: List<String> = emptyList(),
    val countryCode: String = "PK",
    val countryName: String = "Pakistan",
    val countryFlag: String = "🇵🇰",
    val whatsappNumber: String = "",
    val bankAccountDetails: String = "",
    val depositVerified: Boolean = true,
    val todaySales: Int = 0,
    val online: Boolean = true,
    val avatarUri: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CoinRecharge(
    @DocumentId val id: String = "",
    val receiptNumber: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val actorRole: String = "coin_seller", // ceo, admin, coin_seller
    val targetUid: String = "",
    val targetLalaId: String = "",
    val targetName: String = "",
    val amountCoins: Long = 0L,
    val direction: String = "add", // add, deduct
    val packageLabel: String = "",
    val commissionCoins: Long = 0L,
    val note: String? = null,
    val status: String = "completed",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HostRecord(
    @DocumentId val id: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val hostLalaId: String = "",
    val agencyUid: String? = null,
    val agencyName: String? = null,
    val verified: Boolean = false,
    val status: String = "pending", // pending, active, suspended
    val commissionRate: Int = 50,
    val monthlySalaryCoins: Int = 0,
    val workingHours: Int = 0,
    val liveSessions: Int = 0,
    val totalPointsEarned: Int = 0,
    val bonusEarned: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PromoBanner(
    @DocumentId val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val description: String = "",
    val placement: String = "all", // all, explore_top, square_top, party_banner, live_room_banner
    val placements: List<String> = emptyList(), // optional multi-placement override
    val actionTarget: String = "ranking",
    val startDate: String = "",
    val endDate: String = "",
    val startAtMillis: Long = 0L,
    val endAtMillis: Long = 0L,
    val active: Boolean = true,
    val published: Boolean = true,
    val priority: Int = 50, // higher priority displays first (0..1000)
    val targetAudience: String = "all", // all, hosts, agencies, vip, new_users
    val impressions: Int = 0,
    val clicks: Int = 0,
    val createdByUid: String = "",
    val mediaType: String = "image", // image, video
    val mediaUrl: String? = null,
    val thumbnailUrl: String? = null,
    val autoPlay: Boolean = true,
    val promoCategory: String = "banner", // banner, live_room, featured_user, featured_agency
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RewardPayout(
    @DocumentId val id: String = "",
    val recipientUid: String = "",
    val recipientName: String = "",
    val recipientLalaId: String = "",
    val recipientRole: String = "host", // host, agency, bd, manager
    val cycle: String = "monthly", // daily, weekly, monthly
    val title: String = "",
    val amountCoins: Int = 0,
    val status: String = "pending", // pending, approved, paid, rejected
    val receiptRef: String? = null,
    val approvedByUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppSettings(
    @DocumentId val id: String = "global",
    val appName: String = "Lala Live",
    val announcementText: String = "Welcome to Lala Live — Official Global Live Streaming Platform",
    val maintenanceMode: Boolean = false,
    val registrationOpen: Boolean = true,
    val twoFactorEnforced: Boolean = false,
    val minWithdrawalPoints: Int = 10_000,
    val defaultAgencyCommission: Int = 4,
    val defaultHostCommission: Int = 50,
    val receiverRewardPercent: Int = 70,
    val platformSharePercent: Int = 30,
    val pointToCoinRate: Int = 100, // 100 reward points -> 100 coins (configurable by CEO)
    val separateRewardWallet: Boolean = true,
    val allowMultiAgency: Boolean = false,
    val callsEnabled: Boolean = true,
    val audioCallsEnabled: Boolean = true,
    val videoCallsEnabled: Boolean = true,
    val audioCallCoinsPerMin: Int = 50,
    val videoCallCoinsPerMin: Int = 100,
    val callBillingMode: String = "per_minute", // "per_minute" or "per_call"
    val callReceiverRewardPercent: Int = 50, // 0..90% diamonds/points awarded to receiver
    val callMinWealthLevel: Int = 0, // Security: minimum wealth level required to place calls (0 = all)
    val callMutualFriendsOnly: Boolean = false, // Security: restrict calling to mutual friends only
    val callMaxDurationMinutes: Int = 60, // Security: safety cutoff cap in minutes
    val pkDefaultDurationSeconds: Int = 300, // Server-authoritative PK default battle duration (60..1800s)
    val pkGiftScoreMultiplier: Double = 1.0, // Server-authoritative PK gift-to-score multiplier (0.1..10.0x)
    val partyRoomsEnabled: Boolean = true,
    val requireFaceVerificationForLive: Boolean = true,
    val requireProfileAndCoverForLive: Boolean = false,
    // Dynamic Face Verification System Policy (Admin-controlled, zero hardcoding)
    val faceEnabled: Boolean = true,
    val faceRequireForAllAccounts: Boolean = true,
    val faceRequireForHostApply: Boolean = true,
    val faceRequireForAgentApply: Boolean = true,
    val faceAutoApprove: Boolean = true,
    val faceMatchThreshold: Double = 0.90,
    val faceReviewThreshold: Double = 0.80,
    val faceMaxRolesPerFace: Int = 1,
    val faceMaxAccountsPerDevice: Int = 2,
    val faceDuplicateCanApply: Boolean = false,
    val faceReuseVerified: Boolean = true,
    val faceMinQuality: Double = 0.45,
    val faceUplineCanToggle: Boolean = false,
    val faceParentApproveWithoutAdmin: Boolean = false,
    val faceApproveNowAllowed: Boolean = true,
    val faceVisibilityRoles: List<String> = listOf("ceo"),
    val coinPackagesSummary: String = "1,000 | 5,000 | 10,000 | 50,000 | 100,000 Coins",
    val vipConfigSummary: String = "VIP 1 (1.2k) • VIP 2 (3.5k) • VIP 3 (8.8k) • VIP 4 (18k)",
    val supportHours: String = "24/7 Official Support",
    val termsVersion: String = CURRENT_POLICY_VERSION,
    val configVersion: Long = 1L,
    val lastChangedDomain: String = "initial",
    val giftCatalogAuthoritative: Boolean = false,
    val updatedByUid: String = "",
    val updatedByName: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toFaceVerificationPolicy(): com.example.data.faceverification.FaceVerificationPolicy =
        com.example.data.faceverification.FaceVerificationPolicy(
            faceEnabled = faceEnabled,
            requireForAllAccounts = faceRequireForAllAccounts,
            requireForHostApply = faceRequireForHostApply,
            requireForAgentApply = faceRequireForAgentApply,
            requireForLive = requireFaceVerificationForLive,
            autoApprove = faceAutoApprove,
            matchThreshold = faceMatchThreshold.coerceIn(0.45, 0.99),
            reviewThreshold = faceReviewThreshold.coerceIn(0.35, faceMatchThreshold.coerceIn(0.45, 0.99)),
            maxRolesPerFace = faceMaxRolesPerFace.coerceIn(1, 20),
            maxAccountsPerDevice = faceMaxAccountsPerDevice.coerceIn(1, 20),
            duplicateCanApply = faceDuplicateCanApply,
            reuseVerified = faceReuseVerified,
            minQuality = faceMinQuality.coerceIn(0.20, 0.85),
            uplineCanToggle = faceUplineCanToggle,
            parentApproveWithoutAdmin = faceParentApproveWithoutAdmin,
            approveNowAllowed = faceApproveNowAllowed,
            visibilityRoleIds = faceVisibilityRoles.ifEmpty { listOf("ceo") }
        )
}

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val actorRole: String = "ceo",
    val actionType: String = "",
    val targetId: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminAuditLog(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val adminName: String = "",
    val adminRole: String = "ceo",
    val actionType: String = "",
    val affectedUserId: String = "",
    val targetResourceId: String? = null,
    val financialOperation: Boolean = false,
    val previousValue: String = "",
    val newValue: String = "",
    val previousNumericValue: Long? = null,
    val newNumericValue: Long? = null,
    val deltaAmount: Long? = null,
    val currency: String? = null,
    val receiptRef: String? = null,
    val summary: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val timestamp: Timestamp? = null
)

data class OfficialCoinPackage(
    val id: String,
    val label: String,
    val coins: Int,
    val badge: String
)

enum class ReportTimeframe(val label: String, val daysWindow: Long) {
    DAILY("Daily", 1L),
    WEEKLY("Weekly", 7L),
    MONTHLY("Monthly", 30L)
}

data class CeoDashboardKpis(
    val totalUsers: Int = 0,
    val activeUsers: Int = 0,
    val inactiveUsers: Int = 0,
    val onlineUsers: Int = 0,
    val totalLiveRooms: Int = 0,
    val activeLiveRooms: Int = 0,
    val totalAgencies: Int = 0,
    val totalHosts: Int = 0,
    val totalCoinSellers: Int = 0,
    val totalAdmins: Int = 0,
    val totalCoinsDistributed: Long = 0L,
    val totalGiftsVolume: Long = 0L,
    val totalWithdrawalsPoints: Long = 0L,
    val pendingWithdrawalsCount: Int = 0,
    val totalRevenueEstimate: Long = 0L,
    val totalCommissionsPaid: Long = 0L
)

object EnterpriseCatalogs {
    val officialCoinPackages = listOf(
        OfficialCoinPackage("pkg_1k", "1,000 Coins Starter", 1_000, "FAST"),
        OfficialCoinPackage("pkg_5k", "5,000 Coins Popular", 5_000, "HOT"),
        OfficialCoinPackage("pkg_10k", "10,000 Coins Supporter", 10_000, "+2%"),
        OfficialCoinPackage("pkg_25k", "25,000 Coins VIP Pack", 25_000, "VIP"),
        OfficialCoinPackage("pkg_50k", "50,000 Coins Agency Pack", 50_000, "PRO"),
        OfficialCoinPackage("pkg_100k", "100,000 Coins Royal Pack", 100_000, "SSR")
    )

    val bannerPlacements = listOf(
        "all" to "All Screens (Global)",
        "explore_top" to "Home & Explore Live",
        "square_top" to "Moments & Events",
        "party_banner" to "Party Rooms",
        "live_room_banner" to "Live Room Promo Bar"
    )

    val bannerAudiences = listOf(
        "all" to "All Users",
        "hosts" to "Verified Hosts",
        "agencies" to "Agencies",
        "vip" to "VIP Members",
        "new_users" to "New Users"
    )

    val bannerClickTargets = listOf(
        "ranking" to "Ranking & Leaderboard",
        "store" to "Virtual Store",
        "rewards" to "Rewards Center",
        "gifts" to "Gift Center",
        "vip" to "VIP Royal Center",
        "wallet" to "Coin Wallet & Recharge",
        "agency" to "Agency Center",
        "party" to "Party Rooms",
        "moments" to "Moments Feed",
        "invite" to "Invite Friends"
    )

    val builtInBadges: List<BadgeCatalogItem> = listOf(
        BadgeCatalogItem(id = "coin_seller", name = "Coin Seller", category = "coin_seller", emoji = "💰", colorHex = "#F5C451"),
        BadgeCatalogItem(id = "bd", name = "Official BD", category = "bd", emoji = "🌟", colorHex = "#38BDF8"),
        BadgeCatalogItem(id = "agency", name = "Official Agency", category = "agency", emoji = "🏛️", colorHex = "#A855F7"),
        BadgeCatalogItem(id = "sub_agency", name = "Sub-Agency", category = "sub_agency", emoji = "🏢", colorHex = "#6366F1"),
        BadgeCatalogItem(id = "host", name = "Verified Host", category = "host", emoji = "🎙️", colorHex = "#EC4899"),
        BadgeCatalogItem(id = "vip", name = "VIP Royal", category = "vip", emoji = "👑", colorHex = "#FBBF24"),
        BadgeCatalogItem(id = "payroll", name = "Payroll Partner", category = "payroll", emoji = "💎", colorHex = "#10B981"),
        BadgeCatalogItem(id = "custom_admin", name = "Executive Staff", category = "custom_admin", emoji = "🛡️", colorHex = "#F59E0B")
    )

    val builtInFrames: List<FrameCatalogItem> = listOf(
        FrameCatalogItem(id = "frame_royal_gold", name = "Royal Gold Crown", rarity = "LEGENDARY", emoji = "👑", accentHex = "#F5C451"),
        FrameCatalogItem(id = "frame_obsidian_ceo", name = "Obsidian CEO Halo", rarity = "LEGENDARY", emoji = "🖤", accentHex = "#EAB308"),
        FrameCatalogItem(id = "frame_diamond_aura", name = "Diamond Sovereign", rarity = "SSR", emoji = "💎", accentHex = "#38BDF8"),
        FrameCatalogItem(id = "frame_imperial_phoenix", name = "Imperial Phoenix", rarity = "SSR", emoji = "🔥", accentHex = "#F97316"),
        FrameCatalogItem(id = "frame_emerald_bd", name = "Emerald BD Crest", rarity = "SR", emoji = "🌟", accentHex = "#10B981"),
        FrameCatalogItem(id = "frame_purple_star", name = "Royal Star Ring", rarity = "SR", emoji = "✨", accentHex = "#A855F7")
    )
}

@Keep
@IgnoreExtraProperties
data class DiamondLedgerEntry(
    @DocumentId val id: String = "",
    val giftTxId: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val roomId: String = "",
    val sourceType: String = "live_gift",
    val giftId: String = "",
    val giftName: String = "",
    val giftEmoji: String = "🎁",
    val quantity: Int = 1,
    val coinsSpent: Long = 0L,
    val diamondsAwarded: Long = 0L,
    val receiverRewardPercent: Int = 70,
    val conversionPercent: Int = 70,
    val platformShareCoins: Long = 0L,
    val previousDiamonds: Long = 0L,
    val newDiamonds: Long = 0L,
    val diamondsBalanceAfter: Long = 0L,
    val status: String = "credited",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CoinSellerInventoryTx(
    @DocumentId val id: String = "",
    val referenceId: String = "",
    val receiptRef: String = "",
    val sellerUid: String = "",
    val sellerName: String = "",
    val sellerCode: String = "",
    val direction: String = "add", // add, deduct, sale_transfer
    val amount: Long = 0L,
    val amountCoins: Long = 0L,
    val previousStock: Long = 0L,
    val newStock: Long = 0L,
    val reason: String = "",
    val adminUid: String = "",
    val adminName: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val targetUserUid: String = "",
    val targetUserName: String = "",
    val recipientUid: String = "",
    val recipientName: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun effectiveAmount(): Long = if (amountCoins > 0L) amountCoins else amount
    fun effectiveActorName(): String = actorName.ifBlank { adminName.ifBlank { "CEO" } }
    fun effectiveReceipt(): String = receiptRef.ifBlank { referenceId }
}

@Keep
@IgnoreExtraProperties
data class BadgeCatalogItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val category: String = "custom_admin",
    val emoji: String = "🏅",
    val imageUrl: String = "",
    val iconUrl: String = "",
    val colorHex: String = "#F5C451",
    val active: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveUrl(): String = iconUrl.ifBlank { imageUrl }
}

@Keep
@IgnoreExtraProperties
data class FrameCatalogItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val rarity: String = "SSR",
    val emoji: String = "✨",
    val imageUrl: String = "",
    val iconUrl: String = "",
    val previewUrl: String = "",
    val accentHex: String = "#F5C451",
    val active: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveUrl(): String = previewUrl.ifBlank { iconUrl.ifBlank { imageUrl } }
}

data class GlobalUserSearchHit(
    val user: UserProfile,
    val score: Int,
    val matchedBy: String,
    val seller: CoinSeller? = null,
    val agencyName: String = "",
    val agencyCode: String = "",
    val subAgencyName: String = ""
) {
    val matchReason: String get() = matchedBy
}

data class User360Summary(
    val user: UserProfile,
    val seller: CoinSeller? = null,
    val coinSeller: CoinSeller? = seller,
    val agency: AgentProfile? = null,
    val parentAgency: AgentProfile? = null,
    val subAgencies: List<AgentProfile> = emptyList(),
    val hostRecord: HostRecord? = null,
    val sentGifts: List<GiftTransaction> = emptyList(),
    val receivedGifts: List<GiftTransaction> = emptyList(),
    val diamondLedger: List<DiamondLedgerEntry> = emptyList(),
    val recharges: List<CoinRecharge> = emptyList(),
    val withdrawals: List<WithdrawalRequest> = emptyList(),
    val sellerInventoryLogs: List<CoinSellerInventoryTx> = emptyList(),
    val sellerInventoryHistory: List<CoinSellerInventoryTx> = sellerInventoryLogs
)

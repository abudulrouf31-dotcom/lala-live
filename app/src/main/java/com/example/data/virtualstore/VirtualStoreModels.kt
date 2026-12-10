package com.example.data.virtualstore

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale

enum class VirtualItemType(
    val code: String,
    val label: String,
    val idPrefix: String,
    val defaultCategory: VirtualStoreCategory
) {
    GIFT("gift", "Gift", "GIFT", VirtualStoreCategory.GIFTS),
    PROFILE_FRAME("profile_frame", "Profile Frame", "FRAME", VirtualStoreCategory.PROFILE_FRAMES),
    ENTRY_ANIMATION("entry_animation", "Entrance Effect", "ENTRY", VirtualStoreCategory.ENTRY_ANIMATIONS),
    NAME_DECORATION("name_decoration", "Name Decoration", "NAME", VirtualStoreCategory.NAME_DECORATIONS),
    BADGE("badge", "Badge", "BADGE", VirtualStoreCategory.BADGES),
    CHAT_BUBBLE("chat_bubble", "Chat Bubble", "BUBBLE", VirtualStoreCategory.CHAT_BUBBLES),
    ROOM_DECORATION("room_decoration", "Room Decoration", "ROOM", VirtualStoreCategory.ROOM_DECORATIONS),
    EFFECT("effect", "Special Effect", "EFFECT", VirtualStoreCategory.SPECIAL_EFFECTS),
    VIP_DECORATION("vip_decoration", "VIP Decoration", "VIPDEC", VirtualStoreCategory.VIP_DECORATIONS),
    ID_FRAME("id_frame", "ID Frame", "IDFRAME", VirtualStoreCategory.ID_FRAMES),
    LIVE_FRAME("live_frame", "Live Frame", "LIVEFRAME", VirtualStoreCategory.LIVE_FRAMES),
    BAG("bag", "Bag / Prop", "BAG", VirtualStoreCategory.BAGS),
    UNIQUE_ID("unique_id", "Unique ID", "UID", VirtualStoreCategory.UNIQUE_IDS),
    CUSTOM("custom", "Custom Item", "ITEM", VirtualStoreCategory.CUSTOM_CATEGORIES);

    companion object {
        val primaryStoreTypes: List<VirtualItemType> = listOf(
            GIFT,
            PROFILE_FRAME,
            ENTRY_ANIMATION,
            NAME_DECORATION,
            BADGE,
            CHAT_BUBBLE,
            ROOM_DECORATION,
            EFFECT,
            VIP_DECORATION
        )

        fun fromCode(code: String?): VirtualItemType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: PROFILE_FRAME
    }
}

enum class VirtualStoreCategory(val code: String, val label: String) {
    GIFTS("gifts", "Gifts"),
    PROFILE_FRAMES("profile_frames", "Profile Frames"),
    ENTRY_ANIMATIONS("entry_animations", "Entrance Effects"),
    NAME_DECORATIONS("name_decorations", "Name Decorations"),
    BADGES("badges", "Badges"),
    CHAT_BUBBLES("chat_bubbles", "Chat Bubbles"),
    ROOM_DECORATIONS("room_decorations", "Room Decorations"),
    SPECIAL_EFFECTS("special_effects", "Special Effects"),
    VIP_DECORATIONS("vip_decorations", "VIP Decorations"),
    ID_FRAMES("id_frames", "ID Frames"),
    LIVE_FRAMES("live_frames", "Live Frames"),
    VIP_BADGES("vip_badges", "VIP Badges"),
    AGENCY_BADGES("agency_badges", "Agency Badges"),
    BD_BADGES("bd_badges", "BD Badges"),
    COIN_SELLER_BADGES("coin_seller_badges", "Coin Seller Badges"),
    BAGS("bags", "Bags & Props"),
    UNIQUE_IDS("unique_ids", "Unique IDs"),
    LIMITED_EDITION("limited_edition", "Limited Edition"),
    CUSTOM_CATEGORIES("custom_categories", "Custom");

    companion object {
        val primaryStoreCategories: List<VirtualStoreCategory> = listOf(
            PROFILE_FRAMES,
            ENTRY_ANIMATIONS,
            NAME_DECORATIONS,
            BADGES,
            CHAT_BUBBLES,
            ROOM_DECORATIONS,
            SPECIAL_EFFECTS,
            VIP_DECORATIONS,
            GIFTS
        )

        fun fromCode(code: String?): VirtualStoreCategory =
            entries.firstOrNull {
                it.code.equals(code, ignoreCase = true) || it.label.equals(code, ignoreCase = true)
            } ?: PROFILE_FRAMES
    }
}

object VirtualItemStatus {
    const val ACTIVE = "active"
    const val INACTIVE = "inactive"
    const val REMOVED = "removed"

    val validStatuses: Set<String> = setOf(ACTIVE, INACTIVE, REMOVED)
}

enum class VirtualDisplayPosition(val code: String, val label: String) {
    PROFILE_AVATAR("profile_avatar", "Profile Photo"),
    USER_ID("user_id", "User ID"),
    NICKNAME("nickname", "Nickname"),
    LIVE_ROOM_HOST("live_room_host", "Live Room Host"),
    LIVE_ROOM_PARTICIPANTS("live_room_participants", "Live Participants"),
    SEARCH_RESULTS("search_results", "Search Results"),
    CHAT("chat", "Live Chat");

    companion object {
        fun defaultsFor(type: VirtualItemType): List<String> = when (type) {
            VirtualItemType.PROFILE_FRAME -> listOf(
                PROFILE_AVATAR.code, LIVE_ROOM_HOST.code, LIVE_ROOM_PARTICIPANTS.code, SEARCH_RESULTS.code, CHAT.code
            )
            VirtualItemType.ID_FRAME -> listOf(USER_ID.code, PROFILE_AVATAR.code, SEARCH_RESULTS.code)
            VirtualItemType.LIVE_FRAME -> listOf(LIVE_ROOM_HOST.code, LIVE_ROOM_PARTICIPANTS.code)
            VirtualItemType.ENTRY_ANIMATION -> listOf(LIVE_ROOM_HOST.code, LIVE_ROOM_PARTICIPANTS.code)
            VirtualItemType.NAME_DECORATION -> listOf(NICKNAME.code, CHAT.code, LIVE_ROOM_PARTICIPANTS.code, SEARCH_RESULTS.code)
            VirtualItemType.BADGE -> listOf(PROFILE_AVATAR.code, USER_ID.code, CHAT.code, SEARCH_RESULTS.code)
            VirtualItemType.CHAT_BUBBLE -> listOf(CHAT.code, LIVE_ROOM_PARTICIPANTS.code)
            VirtualItemType.ROOM_DECORATION -> listOf(LIVE_ROOM_HOST.code, LIVE_ROOM_PARTICIPANTS.code)
            VirtualItemType.VIP_DECORATION -> listOf(PROFILE_AVATAR.code, NICKNAME.code, LIVE_ROOM_HOST.code, CHAT.code)
            VirtualItemType.GIFT -> listOf(LIVE_ROOM_HOST.code, LIVE_ROOM_PARTICIPANTS.code, CHAT.code)
            VirtualItemType.BAG -> listOf(PROFILE_AVATAR.code, LIVE_ROOM_PARTICIPANTS.code)
            VirtualItemType.UNIQUE_ID -> listOf(USER_ID.code, PROFILE_AVATAR.code, SEARCH_RESULTS.code, CHAT.code)
            VirtualItemType.EFFECT -> listOf(LIVE_ROOM_HOST.code, PROFILE_AVATAR.code)
            VirtualItemType.CUSTOM -> listOf(PROFILE_AVATAR.code)
        }
    }
}

@Keep
@IgnoreExtraProperties
data class VirtualItemDurationOption(
    val optionId: String = "opt_7d",
    val label: String = "7 Days",
    val durationDays: Int = 7, // 0 = Permanent
    val priceCoins: Long = 1000L,
    val active: Boolean = true
) {
    val isPermanent: Boolean get() = durationDays == 0

    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "optionId" to optionId,
        "label" to label,
        "durationDays" to durationDays,
        "priceCoins" to priceCoins,
        "active" to active
    )

    companion object {
        fun fromMap(map: Map<*, *>): VirtualItemDurationOption {
            val days = (map["durationDays"] as? Number)?.toInt() ?: 7
            val label = (map["label"] as? String)?.takeIf { it.isNotBlank() }
                ?: if (days == 0) "Permanent" else "$days Days"
            return VirtualItemDurationOption(
                optionId = (map["optionId"] as? String)?.takeIf { it.isNotBlank() } ?: "opt_${days}d",
                label = label,
                durationDays = days.coerceAtLeast(0),
                priceCoins = ((map["priceCoins"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L),
                active = (map["active"] as? Boolean) ?: true
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class VirtualItem(
    @DocumentId val id: String = "",
    val itemId: String = "",
    val name: String = "",
    val description: String = "",
    val itemType: String = VirtualItemType.PROFILE_FRAME.code,
    val category: String = VirtualStoreCategory.PROFILE_FRAMES.code,
    val assetUrl: String = "",
    val previewUrl: String = "",
    val fileFormat: String = "png", // png, gif, webp, mp4, json, svga
    val storagePath: String = "",
    val displayPositions: List<String> = emptyList(),
    val scale: Float = 1.24f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val animationDurationMs: Int = 4500,
    val visibilityDurationMs: Int = 4500,
    val entryPosition: String = "top", // top, center, bottom
    val textEffect: String = "gold_shimmer", // gold_shimmer, royal_glow, neon_pulse, classic
    val showUserId: Boolean = true,
    val showNickname: Boolean = true,
    val soundEnabled: Boolean = false,
    val applicableRoles: List<String> = listOf("all"),
    val applicableRoomTypes: List<String> = listOf("video", "audio", "party"),
    val durationOptions: List<VirtualItemDurationOption> = emptyList(),
    val featured: Boolean = false,
    val limitedEdition: Boolean = false,
    val newArrival: Boolean = true,
    val popular: Boolean = false,
    val published: Boolean = true,
    val archived: Boolean = false,
    val purchaseCount: Long = 0L,
    val createdByUid: String = "",
    val createdByName: String = "CEO",
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val displayOrder: Int = 100,
    val status: String = VirtualItemStatus.ACTIVE,
    val minVipTier: Int = 0
) {
    fun resolvedType(): VirtualItemType = VirtualItemType.fromCode(itemType)
    fun resolvedCategory(): VirtualStoreCategory = VirtualStoreCategory.fromCode(category)
    fun resolvedStatus(): String = when {
        status.equals(VirtualItemStatus.REMOVED, ignoreCase = true) || archived -> VirtualItemStatus.REMOVED
        status.equals(VirtualItemStatus.INACTIVE, ignoreCase = true) || !published -> VirtualItemStatus.INACTIVE
        else -> VirtualItemStatus.ACTIVE
    }
    fun isPurchasableInStore(): Boolean =
        published && !archived && resolvedStatus() == VirtualItemStatus.ACTIVE && activeOptions().isNotEmpty()
    fun activeOptions(): List<VirtualItemDurationOption> =
        durationOptions.filter { it.active && it.priceCoins > 0L }.sortedBy { if (it.durationDays == 0) Int.MAX_VALUE else it.durationDays }
    fun startingPriceCoins(): Long = activeOptions().minOfOrNull { it.priceCoins } ?: 0L
    fun resolvedPreviewUrl(): String = previewUrl.ifBlank { assetUrl }
}

@Keep
@IgnoreExtraProperties
data class UserVirtualItem(
    @DocumentId val id: String = "",
    val assignmentId: String = "",
    val userId: String = "",
    val userLalaId: String = "",
    val userName: String = "",
    val itemId: String = "",
    val itemName: String = "",
    val itemType: String = VirtualItemType.PROFILE_FRAME.code,
    val category: String = VirtualStoreCategory.PROFILE_FRAMES.code,
    val assetUrl: String = "",
    val previewUrl: String = "",
    val fileFormat: String = "png",
    val scale: Float = 1.24f,
    val entryPosition: String = "top",
    val animationDurationMs: Int = 4500,
    val visibilityDurationMs: Int = 4500,
    val textEffect: String = "gold_shimmer",
    val showUserId: Boolean = true,
    val showNickname: Boolean = true,
    val soundEnabled: Boolean = false,
    val source: String = "store_purchase", // store_purchase, admin_grant, admin_paid
    val durationLabel: String = "7 Days",
    val durationDays: Int = 7,
    val coinsPaid: Long = 0L,
    val permanent: Boolean = false,
    val active: Boolean = true,
    val equipped: Boolean = false,
    val revoked: Boolean = false,
    val replacedByItemId: String? = null,
    val assignedByUid: String? = null,
    val assignedByName: String? = null,
    val assignedAtMillis: Long = 0L,
    val expiresAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val minVipTier: Int = 0
) {
    fun resolvedType(): VirtualItemType = VirtualItemType.fromCode(itemType)
    fun resolvedPreviewUrl(): String = previewUrl.ifBlank { assetUrl }
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        !permanent && expiresAtMillis > 0L && nowMs >= expiresAtMillis
    fun isUsable(nowMs: Long = System.currentTimeMillis()): Boolean =
        VirtualStoreEngine.isItemUsable(this, nowMs)
}

/**
 * Pure JVM-testable business rules for the LALA LIVE Dynamic Virtual Store & Digital Items Management System.
 */
object VirtualStoreEngine {

    const val MILLIS_PER_DAY: Long = 86_400_000L

    /**
     * Generates deterministic zero-padded unique item IDs:
     * FRAME-000001, NAME-000001, BUBBLE-000001, ROOM-000001, VIPDEC-000001,
     * ENTRY-000001, BADGE-000001, EFFECT-000001, GIFT-000001, etc.
     */
    fun generatePrefixedItemId(type: VirtualItemType, sequenceNumber: Long): String {
        val safeSeq = sequenceNumber.coerceAtLeast(1L)
        return String.format(Locale.US, "%s-%06d", type.idPrefix, safeSeq)
    }

    fun generateAssignmentId(isPurchase: Boolean, randomHex: String): String {
        val prefix = if (isPurchase) "PUR" else "ASN"
        val clean = randomHex.uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(10).ifBlank { "000001" }
        return "$prefix-$clean"
    }

    /**
     * Authoritative catalog sorting: displayOrder ascending, then newest first.
     */
    fun sortStoreItems(items: List<VirtualItem>): List<VirtualItem> =
        items.sortedWith(compareBy<VirtualItem> { it.displayOrder }.thenByDescending { it.createdAtMillis })

    /**
     * Filters to items eligible for new purchases in the mobile store and sorts by display order.
     */
    fun filterActiveStoreItems(items: List<VirtualItem>): List<VirtualItem> =
        sortStoreItems(items.filter { it.isPurchasableInStore() })

    /**
     * Full CEO-configurable default pricing & duration preset table
     * (1d, 3d, 7d, 15d, 25d, 30d, 90d, 365d, Permanent).
     */
    fun defaultDurationOptions(base7DayPrice: Long = 1000L): List<VirtualItemDurationOption> {
        val base = base7DayPrice.coerceAtLeast(100L)
        return listOf(
            VirtualItemDurationOption("opt_1d", "1 Day", 1, (base / 5L).coerceAtLeast(50L), active = true),
            VirtualItemDurationOption("opt_3d", "3 Days", 3, (base / 2L).coerceAtLeast(100L), active = true),
            VirtualItemDurationOption("opt_7d", "7 Days", 7, base, active = true),
            VirtualItemDurationOption("opt_15d", "15 Days", 15, (base * 18L) / 10L, active = true),
            VirtualItemDurationOption("opt_25d", "25 Days", 25, (base * 26L) / 10L, active = false),
            VirtualItemDurationOption("opt_30d", "30 Days", 30, base * 3L, active = true),
            VirtualItemDurationOption("opt_90d", "90 Days", 90, base * 8L, active = false),
            VirtualItemDurationOption("opt_365d", "365 Days", 365, base * 25L, active = false),
            VirtualItemDurationOption("opt_perm", "Permanent", 0, base * 50L, active = true)
        )
    }

    fun validateDurationOptions(options: List<VirtualItemDurationOption>): Result<List<VirtualItemDurationOption>> {
        if (options.isEmpty()) {
            return Result.failure(IllegalArgumentException("At least one duration & price option is required."))
        }
        val activeOnes = options.filter { it.active }
        if (activeOnes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enable at least one active duration option."))
        }
        for (opt in options) {
            if (opt.durationDays < 0 || opt.durationDays > 36500) {
                return Result.failure(IllegalArgumentException("Duration days must be between 0 (Permanent) and 36500."))
            }
            if (opt.active && opt.priceCoins <= 0L) {
                return Result.failure(IllegalArgumentException("Active option '${opt.label}' must have a coin price greater than 0."))
            }
        }
        return Result.success(options)
    }

    /**
     * Authoritative price & eligibility resolver: looks up price strictly from the persisted VirtualItem catalog document.
     * Rejects unpublished, inactive, removed/archived, VIP-ineligible, or tampered options.
     */
    fun resolveAuthoritativePrice(
        item: VirtualItem,
        optionId: String,
        buyerVipTier: Int = Int.MAX_VALUE
    ): Result<VirtualItemDurationOption> {
        if (!item.published || item.archived || item.resolvedStatus() != VirtualItemStatus.ACTIVE) {
            return Result.failure(IllegalStateException("This item is currently unavailable in the store."))
        }
        if (item.minVipTier > 0 && buyerVipTier < item.minVipTier) {
            return Result.failure(IllegalStateException("VIP ${item.minVipTier} or higher is required to purchase this item."))
        }
        val match = item.durationOptions.firstOrNull { it.optionId == optionId }
            ?: return Result.failure(IllegalArgumentException("Selected duration option is invalid."))
        if (!match.active) {
            return Result.failure(IllegalStateException("Duration '${match.label}' is currently disabled."))
        }
        if (match.priceCoins <= 0L) {
            return Result.failure(IllegalStateException("Invalid item price configuration."))
        }
        return Result.success(match)
    }

    fun computeExpirationMillis(nowMs: Long, durationDays: Int): Long {
        if (durationDays <= 0) return 0L // Permanent
        return nowMs + (durationDays.toLong() * MILLIS_PER_DAY)
    }

    fun computeExtendedExpirationMillis(currentExpiresAtMillis: Long, nowMs: Long, addDays: Int): Long {
        if (addDays <= 0) return 0L // Upgrade to Permanent
        val base = maxOf(nowMs, currentExpiresAtMillis)
        return base + (addDays.toLong() * MILLIS_PER_DAY)
    }

    fun isItemUsable(item: UserVirtualItem, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (!item.active || item.revoked) return false
        if (item.permanent) return true
        return item.expiresAtMillis > nowMs
    }

    fun canUserEquipItem(
        item: UserVirtualItem,
        userVipTier: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Result<Unit> {
        if (!isItemUsable(item, nowMs)) {
            return Result.failure(IllegalStateException("This item has expired or been revoked and cannot be activated."))
        }
        if (item.minVipTier > 0 && userVipTier < item.minVipTier) {
            return Result.failure(IllegalStateException("VIP ${item.minVipTier} or higher is required to equip this item."))
        }
        return Result.success(Unit)
    }

    fun remainingValidityLabel(item: UserVirtualItem, nowMs: Long = System.currentTimeMillis()): String {
        if (item.revoked) return "Revoked"
        if (!item.active) return "Inactive"
        if (item.permanent) return "Permanent"
        val diff = item.expiresAtMillis - nowMs
        if (diff <= 0L) return "Expired"
        val days = diff / MILLIS_PER_DAY
        val hours = (diff % MILLIS_PER_DAY) / 3_600_000L
        val mins = (diff % 3_600_000L) / 60_000L
        return when {
            days >= 1L -> "${days}d ${hours}h left"
            hours >= 1L -> "${hours}h ${mins}m left"
            else -> "${mins.coerceAtLeast(1L)}m left"
        }
    }

    /**
     * Prevents duplicate entry animation playback for the same event ID or rapid re-entry spam.
     */
    fun shouldPlayEntryAnimation(
        eventId: String,
        userId: String,
        nowMs: Long,
        playedEventIds: MutableSet<String>,
        lastUserPlayMs: MutableMap<String, Long>,
        cooldownMs: Long = 4_000L
    ): Boolean {
        if (eventId.isBlank() || userId.isBlank()) return false
        if (!playedEventIds.add(eventId)) return false
        val last = lastUserPlayMs[userId] ?: 0L
        if (nowMs - last < cooldownMs) return false
        lastUserPlayMs[userId] = nowMs
        if (playedEventIds.size > 200) {
            val trim = playedEventIds.take(100)
            playedEventIds.removeAll(trim.toSet())
        }
        return true
    }

    fun detectFileFormat(mimeType: String?, url: String?): String {
        val m = mimeType.orEmpty().lowercase(Locale.US)
        val u = url.orEmpty().lowercase(Locale.US)
        return when {
            m.contains("gif") || u.contains(".gif") || u.startsWith("data:image/gif") -> "gif"
            m.contains("webp") || u.contains(".webp") || u.startsWith("data:image/webp") -> "webp"
            m.contains("mp4") || u.contains(".mp4") -> "mp4"
            m.contains("json") || u.contains(".json") || u.contains(".lottie") -> "json"
            u.contains(".svga") -> "svga"
            else -> "png"
        }
    }
}

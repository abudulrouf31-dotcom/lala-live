package com.example.data.banner

import com.example.data.PromoBanner
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * User attributes used to evaluate CEO-configured banner audience targeting.
 */
data class BannerAudienceContext(
    val userId: String = "",
    val isHost: Boolean = false,
    val isAgency: Boolean = false,
    val vipTier: Int = 0,
    val userLevel: Int = 1,
    val accountCreatedAtMillis: Long = 0L
)

/**
 * Typed destination resolved from a banner's `actionTarget` so every screen
 * (Explore, Party, Moments, Live Room) handles CEO-configured click links identically.
 */
sealed class BannerClickDestination {
    data object Ranking : BannerClickDestination()
    data object Rewards : BannerClickDestination()
    data object VirtualStore : BannerClickDestination()
    data object GiftCenter : BannerClickDestination()
    data object VipCenter : BannerClickDestination()
    data object AgencyCenter : BannerClickDestination()
    data object Wallet : BannerClickDestination()
    data object Invite : BannerClickDestination()
    data object PartyTab : BannerClickDestination()
    data object MomentsTab : BannerClickDestination()
    data object LiveTab : BannerClickDestination()
    data class ExternalUrl(val url: String) : BannerClickDestination()
}

/**
 * Pure JVM-testable Banner Delivery & Scalability Engine for LALA LIVE.
 * - Enforces active + published flags, start/expiry date windows, multi-placement & "all"
 *   global placement, target audience filtering, and deterministic priority sorting.
 * - Computes distributed analytics shard IDs (`0..shardCount-1`) to eliminate hot-document
 *   write contention at 10 million users.
 */
object BannerDeliveryEngine {

    const val PLACEMENT_ALL = "all"
    const val PLACEMENT_EXPLORE = "explore_top"
    const val PLACEMENT_SQUARE = "square_top"
    const val PLACEMENT_PARTY = "party_banner"
    const val PLACEMENT_LIVE_ROOM = "live_room_banner"

    const val AUDIENCE_ALL = "all"
    const val AUDIENCE_HOSTS = "hosts"
    const val AUDIENCE_AGENCIES = "agencies"
    const val AUDIENCE_VIP = "vip"
    const val AUDIENCE_NEW_USERS = "new_users"

    const val ANALYTICS_SHARD_COUNT = 20
    private const val NEW_USER_WINDOW_MS = 14L * 24L * 60L * 60L * 1000L

    /**
     * Parses `YYYY-MM-DD` (or `YYYY/MM/DD`) date strings safely in UTC.
     * Returns start-of-day (00:00:00.000) or end-of-day (23:59:59.999) epoch millis.
     */
    fun parseScheduleDateMillis(dateStr: String?, endOfDay: Boolean): Long? {
        val clean = dateStr?.trim()?.replace('/', '-')?.takeIf { it.isNotEmpty() } ?: return null
        val pattern = when {
            clean.length >= 16 && clean.contains(' ') -> "yyyy-MM-dd HH:mm"
            clean.length >= 10 -> "yyyy-MM-dd"
            else -> return null
        }
        val normalized = if (pattern == "yyyy-MM-dd") clean.take(10) else clean.take(16)
        return runCatching {
            val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            val parsed = fmt.parse(normalized)?.time ?: return null
            if (endOfDay && pattern == "yyyy-MM-dd") {
                parsed + (24L * 60L * 60L * 1000L) - 1L
            } else {
                parsed
            }
        }.getOrNull()
    }

    /**
     * Checks whether a banner is within its configured schedule window at [nowMillis].
     * Open-ended start or end dates are allowed (blank = no lower/upper bound).
     */
    fun isWithinScheduleWindow(banner: PromoBanner, nowMillis: Long): Boolean {
        val startMs = banner.startAtMillis.takeIf { it > 0L }
            ?: parseScheduleDateMillis(banner.startDate, endOfDay = false)
        val endMs = banner.endAtMillis.takeIf { it > 0L }
            ?: parseScheduleDateMillis(banner.endDate, endOfDay = true)

        if (startMs != null && nowMillis < startMs) return false
        if (endMs != null && nowMillis > endMs) return false
        return true
    }

    /**
     * Returns the lifecycle status label for CEO Admin Panel visibility:
     * "DRAFT", "PAUSED", "SCHEDULED", "EXPIRED", or "LIVE".
     */
    fun computeLifecycleStatus(banner: PromoBanner, nowMillis: Long = System.currentTimeMillis()): String {
        if (!banner.published) return "DRAFT"
        if (!banner.active) return "PAUSED"
        val startMs = banner.startAtMillis.takeIf { it > 0L }
            ?: parseScheduleDateMillis(banner.startDate, endOfDay = false)
        val endMs = banner.endAtMillis.takeIf { it > 0L }
            ?: parseScheduleDateMillis(banner.endDate, endOfDay = true)
        if (startMs != null && nowMillis < startMs) return "SCHEDULED"
        if (endMs != null && nowMillis > endMs) return "EXPIRED"
        return "LIVE"
    }

    /**
     * Checks whether [banner] targets [requestedPlacement].
     * Supports single `placement == "all"`, exact match, and multi-placement `placements` list.
     */
    fun matchesPlacement(banner: PromoBanner, requestedPlacement: String): Boolean {
        val req = requestedPlacement.trim().lowercase(Locale.US)
        if (req.isEmpty()) return true
        val primary = banner.placement.trim().lowercase(Locale.US)
        if (primary == PLACEMENT_ALL || primary == req) return true
        return banner.placements.any { p ->
            val norm = p.trim().lowercase(Locale.US)
            norm == PLACEMENT_ALL || norm == req
        }
    }

    /**
     * Checks whether [banner] targets the current viewer's audience segment.
     */
    fun matchesAudience(
        banner: PromoBanner,
        audience: BannerAudienceContext,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        return when (banner.targetAudience.trim().lowercase(Locale.US)) {
            "", AUDIENCE_ALL -> true
            AUDIENCE_HOSTS -> audience.isHost
            AUDIENCE_AGENCIES -> audience.isAgency
            AUDIENCE_VIP -> audience.vipTier > 0
            AUDIENCE_NEW_USERS -> {
                val created = audience.accountCreatedAtMillis
                (created > 0L && (nowMillis - created) <= NEW_USER_WINDOW_MS) || audience.userLevel <= 5
            }
            else -> true
        }
    }

    /**
     * Filters and deterministically sorts CEO banners for global delivery on any screen.
     * Order: highest `priority` first -> most recently updated/created first -> stable id.
     */
    fun filterAndOrderBanners(
        banners: List<PromoBanner>,
        placement: String,
        audience: BannerAudienceContext = BannerAudienceContext(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<PromoBanner> {
        return banners
            .asSequence()
            .filter { it.active && it.published }
            .filter { matchesPlacement(it, placement) }
            .filter { isWithinScheduleWindow(it, nowMillis) }
            .filter { matchesAudience(it, audience, nowMillis) }
            .sortedWith(
                compareByDescending<PromoBanner> { it.priority }
                    .thenByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                    .thenBy { it.id }
            )
            .toList()
    }

    /**
     * Resolves a CEO-configured `actionTarget` string to a typed navigation destination.
     * Safely validates external URLs (HTTPS only).
     */
    fun resolveClickDestination(actionTarget: String?): BannerClickDestination {
        val raw = actionTarget?.trim().orEmpty()
        val lower = raw.lowercase(Locale.US)
        if (lower.startsWith("https://") && raw.length <= 240) {
            return BannerClickDestination.ExternalUrl(raw)
        }
        return when {
            lower.contains("store") || lower.contains("shop") || lower.contains("frame") || lower.contains("bag") ->
                BannerClickDestination.VirtualStore
            lower.contains("reward") || lower.contains("task") || lower.contains("bonus") ->
                BannerClickDestination.Rewards
            lower.contains("gift") ->
                BannerClickDestination.GiftCenter
            lower.contains("vip") || lower.contains("noble") ->
                BannerClickDestination.VipCenter
            lower.contains("agency") || lower.contains("agent") || lower.contains("host") ->
                BannerClickDestination.AgencyCenter
            lower.contains("wallet") || lower.contains("coin") || lower.contains("recharge") ->
                BannerClickDestination.Wallet
            lower.contains("invite") || lower.contains("referral") ->
                BannerClickDestination.Invite
            lower.contains("party") ->
                BannerClickDestination.PartyTab
            lower.contains("moment") || lower.contains("square") ->
                BannerClickDestination.MomentsTab
            lower.contains("live") || lower.contains("explore") ->
                BannerClickDestination.LiveTab
            else -> BannerClickDestination.Ranking
        }
    }

    /**
     * Computes a distributed analytics shard document ID (`shard_0` .. `shard_19`)
     * so concurrent banner clicks/impressions across 10M users spread across 20 shards
     * instead of hitting Firestore's 1 write/sec single-document contention ceiling.
     */
    fun selectAnalyticsShardId(
        bannerId: String,
        userUid: String,
        shardCount: Int = ANALYTICS_SHARD_COUNT
    ): String {
        val safeCount = shardCount.coerceIn(1, 100)
        val idx = abs((bannerId.hashCode() * 31) xor userUid.hashCode()) % safeCount
        return "shard_$idx"
    }
}

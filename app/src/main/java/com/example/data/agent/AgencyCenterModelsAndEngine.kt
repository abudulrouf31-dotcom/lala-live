package com.example.data.agent

import androidx.annotation.Keep
import com.example.data.AgencyCommissionRecord
import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.policy.AgentLevelConfig
import com.example.data.policy.PlatformPolicyConfig
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Calendar
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max

/**
 * Agency Badge Record stored at `/agency_badges/{agencyUid}`.
 * Submitted by Agency Owner -> Reviewed & Approved/Rejected by CEO/Admin ->
 * Visible publicly on Agency & eligible Host profiles ONLY when `status == "approved"`.
 */
@Keep
@IgnoreExtraProperties
data class AgencyBadgeRecord(
    @DocumentId val agencyUid: String = "",
    val agencyName: String = "",
    val agencyCode: String = "",
    val badgeText: String = "",
    val badgeLevel: Int = 1,
    val badgeIconUrl: String = "",
    val badgeColorHex: String = "#D99B26",
    val status: String = "pending", // pending | approved | rejected
    val modificationsThisMonth: Int = 1,
    val monthKey: String = "",
    val minMonthlyIncomeRequired: Long = 5_000_000L,
    val current30dIncome: Long = 0L,
    val reviewNote: String = "",
    val reviewedByUid: String = "",
    val approvedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Add Host Invitation Record stored at `/host_invites/{inviteId}`.
 * Workflow: Agency enters Host ID -> Backend validates host -> Invite delivered to Host inbox ->
 * Host Accepts or Rejects -> Both Agency & Host records updated atomically.
 */
@Keep
@IgnoreExtraProperties
data class HostInviteRecord(
    @DocumentId val id: String = "",
    val agencyUid: String = "",
    val agencyName: String = "",
    val agencyCode: String = "",
    val invitedByUid: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val hostLalaId: String = "",
    val hostAvatarUri: String = "",
    val status: String = "pending", // pending | accepted | rejected | expired | cancelled
    val note: String = "",
    val respondedAtMillis: Long = 0L,
    val expiresAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Unique Referral Attribution stored at `/referral_attributions/{userUid}` to prevent
 * duplicate referral claiming and preserve parent-child agency/agent hierarchy.
 */
@Keep
@IgnoreExtraProperties
data class AgentReferralAttribution(
    @DocumentId val userUid: String = "",
    val userName: String = "",
    val userLalaId: String = "",
    val referrerAgentUid: String = "",
    val referrerInviteCode: String = "",
    val parentAgencyUid: String = "",
    val roleType: String = "host", // host | agent
    @ServerTimestamp val createdAt: Timestamp? = null
)

/**
 * 6-digit Inbox verification code stored at `/agencyVerificationCodes/{targetUid}`
 * when a user opens a Sub-Agency via an existing Agent's link or ID.
 * The verification code is always delivered to the target user's (new agency creator's) Inbox.
 */
@Keep
@IgnoreExtraProperties
data class SubAgentVerificationCodeRecord(
    @DocumentId val targetUid: String = "",
    val targetLalaId: String = "",
    val targetName: String = "",
    val sponsorAgentUid: String = "",
    val sponsorAgencyName: String = "",
    val sponsorCode: String = "",
    val code: String = "",
    val used: Boolean = false,
    val expiresAtMillis: Long = 0L,
    val requestedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class AgencyReviewMode(val firestoreValue: String, val label: String) {
    REQUIRES_REVIEW("requires_review", "Requires my review"),
    AUTO_2H("auto_2h", "Approved if I did not process within 2 hours"),
    AUTO_APPROVE("auto_approve", "Auto approve, no review required");

    companion object {
        fun fromValue(v: String?): AgencyReviewMode =
            entries.firstOrNull { it.firestoreValue.equals(v, ignoreCase = true) } ?: REQUIRES_REVIEW
    }
}

enum class AgencyDateRangePreset(val label: String) {
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    LAST_7_DAYS("Last 7 Days"),
    LAST_30_DAYS("Last 30 Days"),
    THIS_MONTH("This Month"),
    PREVIOUS_MONTH("Previous Month"),
    CUSTOM("Custom")
}

enum class AgencyRankingCategory(val title: String, val shortLabel: String) {
    HOST_EARNINGS("Agency Host Earnings", "Host Earnings"),
    TOTAL_HOSTS("Agency Host Count", "Total Hosts"),
    LIVE_DURATION("Agency Live Duration", "Live Duration"),
    OVERALL_PERFORMANCE("Overall Agency Performance", "Overall")
}

enum class AgencyRankingPeriod(val label: String) {
    WEEKLY("Weekly Rankings"),
    MONTHLY("Monthly")
}

data class AgencyCommissionCalculation(
    val totalGiftCoins: Long,
    val hostReceivePercent: Int,
    val hostReceivingAmount: Long,
    val agencyCommissionPercent: Int,
    val agencyCommissionAmount: Long
)

data class AgencyLevelProgress(
    val levelNumber: Int,
    val levelCode: String,
    val commissionPercent: Int,
    val currentMonthlyIncome: Long,
    val currentTarget: Long,
    val nextLevelCode: String?,
    val nextLevelPercent: Int?,
    val nextLevelTarget: Long?,
    val remainingToNext: Long,
    val progressFraction: Float,
    val allLevels: List<AgentLevelConfig>
)

data class AgentReferralLinkBundle(
    val agentUid: String,
    val agencyName: String,
    val inviteCode: String,
    val parentAgencyUid: String,
    val shareUrl: String,
    val shareMessage: String
)

data class AgencyRankRow(
    val rank: Int,
    val agencyUid: String,
    val agencyName: String,
    val agencyCode: String,
    val country: String,
    val avatarUri: String,
    val badgeText: String,
    val levelCode: String,
    val hostEarningsGems: Long,
    val totalHostCount: Int,
    val liveDurationHours: Double,
    val overallScore: Long
)

data class CommissionChartBucket(
    val label: String,
    val hostCommission: Long,
    val agentCommission: Long,
    val totalAgencyIncome: Long
)

/**
 * Pure JVM Engine for LALA LIVE Complete Agency, Agent & Host Management System.
 * Strictly enforces:
 * - Agency commission levels: L1=4%, L2=8%, L3=12%, L4=16%, L5=20% (max 20%, configurable from CEO Panel)
 * - Formula: Host Receiving Amount = Total Gift Value * 70%; Agency Commission = Host Receiving Amount * Agency %
 * - Unique trackable referral links per agent
 * - Badge eligibility & monthly edit limit validation
 * - Real data-driven 4-category Agency Rankings & date-filtered Commission Chart buckets
 */
object AgencyCenterEngine {

    const val MAX_AGENCY_COMMISSION_PERCENT = 20
    const val DEFAULT_HOST_RECEIVING_PERCENT = 70
    const val MAX_BADGE_TEXT_LENGTH = 20
    const val MAX_BADGE_MODIFICATIONS_PER_MONTH = 2
    const val DEFAULT_BADGE_MIN_30D_INCOME = 5_000_000L

    /**
     * Exact required formula:
     *   Host Receiving Amount = Total Gift Value × 70%
     *   Agency Commission = Host Receiving Amount × Agency Commission Percentage
     *
     * Examples on 100,000 coins:
     *   Host Receiving = 70,000
     *   4% -> 2,800 | 8% -> 5,600 | 12% -> 8,400 | 16% -> 11,200 | 20% -> 14,000
     */
    fun calculateAgencyCommissionFromGift(
        totalGiftCoins: Long,
        hostReceivePercent: Int = DEFAULT_HOST_RECEIVING_PERCENT,
        agencyRatePercent: Int
    ): AgencyCommissionCalculation {
        val safeGift = totalGiftCoins.coerceAtLeast(0L)
        val safeHostPct = hostReceivePercent.coerceIn(1, 99)
        val safeAgencyPct = agencyRatePercent.coerceIn(0, MAX_AGENCY_COMMISSION_PERCENT)
        val hostReceiving = (safeGift * safeHostPct.toLong()) / 100L
        val agencyCommission = (hostReceiving * safeAgencyPct.toLong()) / 100L
        return AgencyCommissionCalculation(
            totalGiftCoins = safeGift,
            hostReceivePercent = safeHostPct,
            hostReceivingAmount = hostReceiving,
            agencyCommissionPercent = safeAgencyPct,
            agencyCommissionAmount = agencyCommission
        )
    }

    fun resolveAgencyCommissionLevels(policy: PlatformPolicyConfig): List<AgentLevelConfig> {
        val configured = policy.agentLevels.filter { it.active }.sortedBy { it.monthlyIncomeTargetGems }
        return if (configured.size == 5) {
            configured.mapIndexed { index, cfg ->
                cfg.copy(commissionPercent = cfg.commissionPercent.coerceIn(0.0, MAX_AGENCY_COMMISSION_PERCENT.toDouble()))
            }
        } else {
            listOf(
                AgentLevelConfig("A1", "Level 1", 4.0, 0L, 1),
                AgentLevelConfig("A2", "Level 2", 8.0, 2_000_000L, 5),
                AgentLevelConfig("A3", "Level 3", 12.0, 10_000_000L, 12),
                AgentLevelConfig("A4", "Level 4", 16.0, 30_000_000L, 25),
                AgentLevelConfig("A5", "Level 5", 20.0, 100_000_000L, 50)
            )
        }
    }

    fun resolveAgencyLevelProgress(
        monthlyIncomeGems: Long,
        overrideRatePercent: Int? = null,
        policy: PlatformPolicyConfig = PlatformPolicyConfig()
    ): AgencyLevelProgress {
        val levels = resolveAgencyCommissionLevels(policy)
        val safeIncome = monthlyIncomeGems.coerceAtLeast(0L)
        var matchedIdx = 0
        levels.forEachIndexed { idx, lvl ->
            if (safeIncome >= lvl.monthlyIncomeTargetGems) {
                matchedIdx = idx
            }
        }
        if (overrideRatePercent != null && overrideRatePercent > 0) {
            val rateMatch = levels.indexOfLast { it.commissionPercent.toInt() <= overrideRatePercent }
            if (rateMatch > matchedIdx) matchedIdx = rateMatch
        }
        val current = levels[matchedIdx]
        val next = levels.getOrNull(matchedIdx + 1)
        val remaining = if (next != null) (next.monthlyIncomeTargetGems - safeIncome).coerceAtLeast(0L) else 0L
        val progress = if (next == null) {
            1f
        } else {
            val span = (next.monthlyIncomeTargetGems - current.monthlyIncomeTargetGems).coerceAtLeast(1L)
            ((safeIncome - current.monthlyIncomeTargetGems).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        }
        return AgencyLevelProgress(
            levelNumber = matchedIdx + 1,
            levelCode = current.levelCode,
            commissionPercent = current.commissionPercent.toInt().coerceIn(0, MAX_AGENCY_COMMISSION_PERCENT),
            currentMonthlyIncome = safeIncome,
            currentTarget = current.monthlyIncomeTargetGems,
            nextLevelCode = next?.levelCode,
            nextLevelPercent = next?.commissionPercent?.toInt(),
            nextLevelTarget = next?.monthlyIncomeTargetGems,
            remainingToNext = remaining,
            progressFraction = progress,
            allLevels = levels
        )
    }

    /**
     * Resolves a user's canonical numeric User ID as their Agency Code.
     * Example: Lala ID "LL100042" or "100042" -> "100042".
     */
    fun resolveCanonicalAgencyCode(lalaId: String?, fallbackUid: String): String {
        val raw = lalaId.orEmpty().trim()
        val digits = raw.filter { it.isDigit() }
        if (digits.length >= 4) return digits.take(24)
        val alphaNum = raw.uppercase(Locale.US).filter { it.isLetterOrDigit() }
        if (alphaNum.length >= 4) return alphaNum.take(24)
        val uidClean = fallbackUid.uppercase(Locale.US).filter { it.isLetterOrDigit() }
        return if (uidClean.length >= 4) uidClean.take(12) else "AG1000"
    }

    /**
     * Extracts Sponsor Agent ID / Code from a shared Agent Invite Link, full share message, or raw numeric ID.
     * Supports:
     * - "lalalive://agency/open?sponsorId=100042&ref=uid"
     * - "https://lalalive.app/agency/open?sponsorId=100042&ref=uid"
     * - "https://lalalive.app/agency/join?code=100042&ref=uid"
     * - Plain ID like "100042" or "ID:100042"
     */
    fun extractSponsorCodeFromInput(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""
        val paramMatch = Regex("""(?:sponsorId|code)=([A-Za-z0-9_-]{3,32})""", RegexOption.IGNORE_CASE)
            .find(trimmed)
        if (paramMatch != null) {
            return paramMatch.groupValues[1].trim()
        }
        val cleaned = trimmed
            .replace(Regex("""^(?:id|agent\s*id|agency\s*code|sponsor\s*id)\s*[:#-]?\s*""", RegexOption.IGNORE_CASE), "")
            .trim()
        val digits = cleaned.filter { it.isDigit() }
        return if (digits.length >= 4 && cleaned.length <= 24) digits else cleaned.take(32)
    }

    fun buildUniqueAgentReferralLink(
        agent: AgentProfile
    ): AgentReferralLinkBundle {
        val ownerDigits = agent.ownerLalaId.orEmpty().filter { it.isDigit() }
        val idDigits = agent.agencyIdCode.orEmpty().filter { it.isDigit() }
        val cleanCode = when {
            ownerDigits.length >= 4 -> ownerDigits
            idDigits.length >= 4 -> idDigits
            else -> (agent.agencyIdCode?.ifBlank { agent.inviteCode } ?: agent.inviteCode.ifBlank { agent.agentUid.take(8) })
                .trim()
                .uppercase(Locale.US)
        }
        val parentUid = agent.parentAgentUid?.takeIf { it.isNotBlank() } ?: agent.agentUid
        val url = buildString {
            append("lalalive://agency/open?sponsorId=")
            append(cleanCode)
            append("&code=")
            append(cleanCode)
            append("&ref=")
            append(agent.agentUid)
            if (!agent.parentAgentUid.isNullOrBlank()) {
                append("&parent=")
                append(agent.parentAgentUid)
            }
        }
        val msg = "Open your official Agency under ${agent.agencyName} on LALA LIVE! " +
            "Sponsor Agent ID: $cleanCode • Tap or paste this link in My Agency: $url"
        return AgentReferralLinkBundle(
            agentUid = agent.agentUid,
            agencyName = agent.agencyName,
            inviteCode = cleanCode,
            parentAgencyUid = parentUid,
            shareUrl = url,
            shareMessage = msg
        )
    }

    fun currentMonthKey(nowMillis: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        return String.format(Locale.US, "%04d-%02d", y, m)
    }

    fun validateBadgeSubmission(
        badgeText: String,
        existingBadge: AgencyBadgeRecord?,
        current30dIncome: Long,
        minIncomeRequired: Long = DEFAULT_BADGE_MIN_30D_INCOME,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<String> {
        val clean = badgeText.trim()
        if (clean.length < 2) {
            return Result.failure(IllegalArgumentException("Badge text must be at least 2 characters."))
        }
        if (clean.length > MAX_BADGE_TEXT_LENGTH) {
            return Result.failure(IllegalArgumentException("Badge text must be $MAX_BADGE_TEXT_LENGTH characters or fewer."))
        }
        val month = currentMonthKey(nowMillis)
        val usedThisMonth = if (existingBadge?.monthKey == month) existingBadge.modificationsThisMonth else 0
        if (usedThisMonth >= MAX_BADGE_MODIFICATIONS_PER_MONTH) {
            return Result.failure(IllegalStateException("Monthly limit reached: only $MAX_BADGE_MODIFICATIONS_PER_MONTH badge modifications allowed per month."))
        }
        if (minIncomeRequired > 0L && current30dIncome < minIncomeRequired) {
            return Result.failure(
                IllegalStateException(
                    "Last 30-day host commissionable income ($current30dIncome) must be at least $minIncomeRequired to activate an agency badge."
                )
            )
        }
        return Result.success(clean)
    }

    fun resolveDateWindowMillis(
        preset: AgencyDateRangePreset,
        customStartMillis: Long = 0L,
        customEndMillis: Long = 0L,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        fun startOfDay(c: Calendar): Long {
            val copy = c.clone() as Calendar
            copy.set(Calendar.HOUR_OF_DAY, 0)
            copy.set(Calendar.MINUTE, 0)
            copy.set(Calendar.SECOND, 0)
            copy.set(Calendar.MILLISECOND, 0)
            return copy.timeInMillis
        }
        val todayStart = startOfDay(cal)
        return when (preset) {
            AgencyDateRangePreset.TODAY -> todayStart to nowMillis
            AgencyDateRangePreset.YESTERDAY -> (todayStart - 86_400_000L) to (todayStart - 1L)
            AgencyDateRangePreset.LAST_7_DAYS -> (todayStart - 6L * 86_400_000L) to nowMillis
            AgencyDateRangePreset.LAST_30_DAYS -> (todayStart - 29L * 86_400_000L) to nowMillis
            AgencyDateRangePreset.THIS_MONTH -> {
                val m = cal.clone() as Calendar
                m.set(Calendar.DAY_OF_MONTH, 1)
                startOfDay(m) to nowMillis
            }
            AgencyDateRangePreset.PREVIOUS_MONTH -> {
                val mStart = cal.clone() as Calendar
                mStart.set(Calendar.DAY_OF_MONTH, 1)
                val endPrev = startOfDay(mStart) - 1L
                mStart.add(Calendar.MONTH, -1)
                startOfDay(mStart) to endPrev
            }
            AgencyDateRangePreset.CUSTOM -> {
                val s = if (customStartMillis > 0L) customStartMillis else todayStart - 6L * 86_400_000L
                val e = if (customEndMillis >= s) customEndMillis else nowMillis
                s to e
            }
        }
    }

    /**
     * Computes live, data-driven Agency Rankings across all 4 required categories from Firestore records.
     */
    fun computeAgencyRankings(
        category: AgencyRankingCategory,
        period: AgencyRankingPeriod,
        agencies: List<AgentProfile>,
        allHosts: List<HostRecord>,
        commissions: List<AgencyCommissionRecord>,
        badgesByUid: Map<String, AgencyBadgeRecord> = emptyMap(),
        avatarsByUid: Map<String, String> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<AgencyRankRow> {
        val windowMs = if (period == AgencyRankingPeriod.WEEKLY) 7L * 86_400_000L else 30L * 86_400_000L
        val cutoff = nowMillis - windowMs
        val hostsByAgency = allHosts.groupBy { it.agencyUid }
        val commByAgency = commissions
            .filter { (it.createdAt?.toDate()?.time ?: nowMillis) >= cutoff }
            .groupBy { it.agencyUid }

        val rows = agencies
            .filter { it.status.equals("approved", ignoreCase = true) && it.enabled }
            .map { ag ->
                val agHosts = hostsByAgency[ag.agentUid].orEmpty()
                val agComms = commByAgency[ag.agentUid].orEmpty()
                val periodEarningsFromComms = agComms.sumOf { ((it.giftCoinsSpent.toLong() * 70L) / 100L) }
                val hostEarningsFromHosts = agHosts.sumOf { it.totalPointsEarned.toLong() }
                val earnings = maxOf(
                    periodEarningsFromComms,
                    if (period == AgencyRankingPeriod.MONTHLY) maxOf(hostEarningsFromHosts, ag.accumulatedEarnings.toLong())
                    else maxOf(ag.earnedToday.toLong(), periodEarningsFromComms)
                )
                val hostCount = max(ag.hostCount, agHosts.size)
                val durationHours = agHosts.sumOf { it.workingHours.toDouble() }
                // Composite performance score combining earnings, active hosts, and verified hours
                val overallScore = earnings + (hostCount.toLong() * 5_000L) + floor(durationHours * 1_000.0).toLong()
                val badge = badgesByUid[ag.agentUid]?.takeIf { it.status == "approved" }?.badgeText.orEmpty()
                AgencyRankRow(
                    rank = 0,
                    agencyUid = ag.agentUid,
                    agencyName = ag.agencyName.ifBlank { "LALA Agency" },
                    agencyCode = ag.agencyIdCode?.ifBlank { ag.inviteCode } ?: ag.inviteCode,
                    country = ag.country.ifBlank { "Global" },
                    avatarUri = avatarsByUid[ag.agentUid].orEmpty(),
                    badgeText = badge,
                    levelCode = ag.agentLevel.ifBlank { "A1" },
                    hostEarningsGems = earnings,
                    totalHostCount = hostCount,
                    liveDurationHours = durationHours,
                    overallScore = overallScore
                )
            }

        val sorted = when (category) {
            AgencyRankingCategory.HOST_EARNINGS -> rows.sortedByDescending { it.hostEarningsGems }
            AgencyRankingCategory.TOTAL_HOSTS -> rows.sortedByDescending { it.totalHostCount }
            AgencyRankingCategory.LIVE_DURATION -> rows.sortedByDescending { it.liveDurationHours }
            AgencyRankingCategory.OVERALL_PERFORMANCE -> rows.sortedByDescending { it.overallScore }
        }
        return sorted.mapIndexed { idx, row -> row.copy(rank = idx + 1) }
    }

    /**
     * Builds time-series buckets for Daily / Weekly / Monthly commission graphs from real ledger & gift commission records.
     */
    fun buildCommissionChartBuckets(
        preset: AgencyDateRangePreset,
        startMillis: Long,
        endMillis: Long,
        agentLedger: List<AgentCommissionLedgerEntry>,
        hostCommissions: List<AgencyCommissionRecord>,
        bucketCount: Int = 7
    ): List<CommissionChartBucket> {
        val safeBuckets = bucketCount.coerceIn(4, 12)
        val span = (endMillis - startMillis).coerceAtLeast(86_400_000L)
        val step = span / safeBuckets
        val cal = Calendar.getInstance()

        return (0 until safeBuckets).map { idx ->
            val bStart = startMillis + idx * step
            val bEnd = if (idx == safeBuckets - 1) endMillis else (bStart + step - 1L)
            val hostComm = hostCommissions
                .filter { (it.createdAt?.toDate()?.time ?: 0L) in bStart..bEnd }
                .sumOf { it.commissionPoints.toLong() }
            val agentComm = agentLedger
                .filter {
                    val ts = it.createdAt?.toDate()?.time ?: it.createdAtMillis
                    ts in bStart..bEnd
                }
                .sumOf { it.commissionCoins.toLong() }
            cal.timeInMillis = bStart
            val label = when (preset) {
                AgencyDateRangePreset.TODAY, AgencyDateRangePreset.YESTERDAY ->
                    String.format(Locale.US, "%02dh", cal.get(Calendar.HOUR_OF_DAY))
                else ->
                    String.format(Locale.US, "%d/%d", cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
            }
            CommissionChartBucket(
                label = label,
                hostCommission = hostComm,
                agentCommission = agentComm,
                totalAgencyIncome = hostComm + agentComm
            )
        }
    }
}

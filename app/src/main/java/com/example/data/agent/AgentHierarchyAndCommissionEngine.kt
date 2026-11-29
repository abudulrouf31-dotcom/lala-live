package com.example.data.agent

import com.example.data.AgentProfile
import com.example.data.HostRecord
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure JVM Domain Engine for the Agent & Sub-Agency Management System.
 * Zero Android dependencies so every business rule, commission formula, cycle check,
 * idempotency key, and 2-stage workflow transition is 100% unit-testable.
 */
object AgentHierarchyAndCommissionEngine {

    const val MAX_HIERARCHY_DEPTH = 10
    const val MIN_COMMISSION_RATE = 0
    const val MAX_COMMISSION_RATE = 50
    const val MIN_AGENT_WITHDRAWAL_COINS = 1_000L

    /**
     * Mandatory Dynamic Commission Difference Formula:
     *   Agent Commission Rate = max(0, Parent Agency Commission % - Child Agency Commission %)
     *
     * Examples:
     * - Parent 4%, Child 4%   => 0%
     * - Parent 8%, Child 4%   => 4%
     * - Parent 20%, Child 4%  => 16%
     * - Parent 20%, Child 8%  => 12%
     * - Parent 20%, Child 12% => 8%
     * - Parent 20%, Child 16% => 4%
     * - Parent 20%, Child 20% => 0%
     * - Parent 8%, Child 12%  => 0% (never negative)
     */
    fun calculateCommissionDifferenceRate(
        parentRatePercent: Int,
        childRatePercent: Int
    ): Int {
        val safeParent = parentRatePercent.coerceIn(MIN_COMMISSION_RATE, MAX_COMMISSION_RATE)
        val safeChild = childRatePercent.coerceIn(MIN_COMMISSION_RATE, MAX_COMMISSION_RATE)
        return max(0, safeParent - safeChild)
    }

    /**
     * Deterministic anti-duplicate ledger document ID for a given source transaction & beneficiary Agent.
     */
    fun deterministicLedgerId(sourceTxId: String, beneficiaryAgentUid: String): String {
        val cleanTx = sourceTxId.trim().replace(Regex("[^A-Za-z0-9_-]"), "").take(64)
        val cleanUid = beneficiaryAgentUid.trim().replace(Regex("[^A-Za-z0-9_-]"), "").take(48)
        return "${cleanTx}_${cleanUid}"
    }

    /**
     * Computes exact parent Agent override commission from a verified child agency transaction.
     * Prevents negative payouts, suspended-agent payouts, and generates an idempotent ledger ID.
     */
    fun calculateOverrideCommission(
        sourceTxId: String,
        grossCoins: Int,
        parentAgent: AgentProfile?,
        childAgency: AgentProfile?,
        existingProcessedLedgerIds: Set<String> = emptySet()
    ): OverrideCommissionBreakdown {
        if (grossCoins <= 0 || sourceTxId.isBlank()) {
            return OverrideCommissionBreakdown(
                eligible = false,
                parentRatePercent = 0,
                childRatePercent = 0,
                diffRatePercent = 0,
                commissionCoins = 0,
                deterministicLedgerId = "",
                reason = "Invalid transaction amount or ID"
            )
        }
        if (parentAgent == null || childAgency == null) {
            return OverrideCommissionBreakdown(
                eligible = false,
                parentRatePercent = 0,
                childRatePercent = 0,
                diffRatePercent = 0,
                commissionCoins = 0,
                deterministicLedgerId = "",
                reason = "Missing parent or child agency"
            )
        }
        if (parentAgent.agentUid == childAgency.agentUid) {
            return OverrideCommissionBreakdown(
                eligible = false,
                parentRatePercent = parentAgent.commissionRate,
                childRatePercent = childAgency.commissionRate,
                diffRatePercent = 0,
                commissionCoins = 0,
                deterministicLedgerId = "",
                reason = "Self-parent override is prohibited"
            )
        }
        if (childAgency.parentAgentUid != parentAgent.agentUid) {
            return OverrideCommissionBreakdown(
                eligible = false,
                parentRatePercent = parentAgent.commissionRate,
                childRatePercent = childAgency.commissionRate,
                diffRatePercent = 0,
                commissionCoins = 0,
                deterministicLedgerId = "",
                reason = "Child agency is not assigned under this parent Agent"
            )
        }
        if (!isAgentPrivilegeCurrentlyActive(parentAgent)) {
            return OverrideCommissionBreakdown(
                eligible = false,
                parentRatePercent = parentAgent.commissionRate,
                childRatePercent = childAgency.commissionRate,
                diffRatePercent = 0,
                commissionCoins = 0,
                deterministicLedgerId = "",
                reason = "Parent Agent privilege is inactive or suspended"
            )
        }
        if (childAgency.status != "approved" || !childAgency.enabled) {
            return OverrideCommissionBreakdown(
                eligible = false,
                parentRatePercent = parentAgent.commissionRate,
                childRatePercent = childAgency.commissionRate,
                diffRatePercent = 0,
                commissionCoins = 0,
                deterministicLedgerId = "",
                reason = "Child agency is not active"
            )
        }

        val ledgerId = deterministicLedgerId(sourceTxId, parentAgent.agentUid)
        if (ledgerId in existingProcessedLedgerIds) {
            return OverrideCommissionBreakdown(
                eligible = false,
                parentRatePercent = parentAgent.commissionRate,
                childRatePercent = childAgency.commissionRate,
                diffRatePercent = 0,
                commissionCoins = 0,
                deterministicLedgerId = ledgerId,
                reason = "Duplicate commission credit blocked (idempotency)"
            )
        }

        val diffRate = calculateCommissionDifferenceRate(
            parentRatePercent = parentAgent.commissionRate,
            childRatePercent = childAgency.commissionRate
        )
        val commissionCoins = ((grossCoins.toLong() * diffRate.toLong()) / 100L).toInt().coerceAtLeast(0)
        return OverrideCommissionBreakdown(
            eligible = diffRate > 0 && commissionCoins > 0,
            parentRatePercent = parentAgent.commissionRate.coerceIn(MIN_COMMISSION_RATE, MAX_COMMISSION_RATE),
            childRatePercent = childAgency.commissionRate.coerceIn(MIN_COMMISSION_RATE, MAX_COMMISSION_RATE),
            diffRatePercent = diffRate,
            commissionCoins = commissionCoins,
            deterministicLedgerId = ledgerId,
            reason = if (diffRate > 0 && commissionCoins > 0) "Eligible override commission" else "Zero rate difference"
        )
    }

    /**
     * Checks whether an Agent currently holds active, non-suspended CEO-granted Agent privileges.
     */
    fun isAgentPrivilegeCurrentlyActive(agent: AgentProfile?): Boolean {
        if (agent == null) return false
        return agent.agentPrivilegeActive &&
            agent.agentPrivilegeStatus == "active" &&
            agent.status == "approved" &&
            agent.enabled
    }

    /**
     * Strictly enforces CEO-controlled Agency Creation Permission.
     * Sub-agency creation is NEVER automatically granted unless CEO enabled `canCreateSubAgency`.
     */
    fun validateAgentCanCreateSubAgency(agent: AgentProfile?): Result<Unit> {
        if (agent == null) {
            return Result.failure(IllegalAccessException("Agent profile not found"))
        }
        if (!isAgentPrivilegeCurrentlyActive(agent)) {
            return Result.failure(IllegalAccessException("Agent privilege is inactive, suspended, or removed by CEO"))
        }
        if (!agent.canCreateSubAgency) {
            return Result.failure(IllegalAccessException("Agency creation permission has not been enabled by CEO"))
        }
        return Result.success(Unit)
    }

    /**
     * Validates child agency commission rate cannot exceed parent Agent's rate when created by an Agent.
     */
    fun validateSubAgencyCommissionRate(
        parentCommissionRate: Int,
        requestedChildRate: Int
    ): Result<Int> {
        if (requestedChildRate < MIN_COMMISSION_RATE || requestedChildRate > MAX_COMMISSION_RATE) {
            return Result.failure(IllegalArgumentException("Commission rate must be between $MIN_COMMISSION_RATE% and $MAX_COMMISSION_RATE%"))
        }
        if (requestedChildRate > parentCommissionRate) {
            return Result.failure(
                IllegalArgumentException("Sub-agency rate ($requestedChildRate%) cannot exceed parent Agent rate ($parentCommissionRate%)")
            )
        }
        return Result.success(requestedChildRate)
    }

    /**
     * Strictly detects direct (A -> A) and indirect (A -> B -> C -> A) circular parent-child hierarchies.
     */
    fun wouldCreateHierarchyCycle(
        agencyUid: String,
        targetParentAgentUid: String?,
        agenciesByUid: Map<String, AgentProfile>
    ): Boolean {
        val candidateParent = targetParentAgentUid?.trim()?.takeIf { it.isNotEmpty() } ?: return false
        if (agencyUid.isBlank()) return false
        if (candidateParent == agencyUid) return true

        val visited = mutableSetOf(agencyUid)
        var cursor: String? = candidateParent
        var hops = 0
        while (!cursor.isNullOrBlank() && hops < MAX_HIERARCHY_DEPTH + 10) {
            if (cursor in visited) return true
            visited.add(cursor)
            cursor = agenciesByUid[cursor]?.parentAgentUid?.takeIf { it.isNotBlank() }
            hops++
        }
        return false
    }

    /**
     * Computes depth of a node when attached under `targetParentAgentUid` (0 = top-level root).
     */
    fun computeHierarchyDepth(
        targetParentAgentUid: String?,
        agenciesByUid: Map<String, AgentProfile>
    ): Int {
        var cursor = targetParentAgentUid?.takeIf { it.isNotBlank() } ?: return 0
        var depth = 1
        val visited = mutableSetOf<String>()
        while (depth < MAX_HIERARCHY_DEPTH) {
            if (!visited.add(cursor)) break
            val nextParent = agenciesByUid[cursor]?.parentAgentUid?.takeIf { it.isNotBlank() } ?: break
            cursor = nextParent
            depth++
        }
        return depth
    }

    /**
     * Enforces mandatory 2-stage removal workflow for Agency Removal & Host Removal requests:
     * - `pending_agent`: ONLY assigned Agent (or CEO override) may review.
     *   - Agent accepts -> `pending_ceo` (Agent can NEVER jump directly to `approved`!).
     *   - Agent rejects -> `rejected_by_agent`.
     * - `pending_ceo`: ONLY CEO may finalize (`approved` or `rejected_by_ceo`).
     */
    fun validateRemovalTransition(
        currentStatus: String,
        actorRole: String, // "agent" or "ceo"
        approve: Boolean
    ): Result<String> {
        return when (currentStatus) {
            "pending_agent" -> when (actorRole) {
                "agent" -> Result.success(if (approve) "pending_ceo" else "rejected_by_agent")
                "ceo" -> Result.success(if (approve) "approved" else "rejected_by_ceo")
                else -> Result.failure(IllegalAccessException("Only the assigned Agent or CEO can review this request"))
            }
            "pending_ceo" -> when (actorRole) {
                "ceo" -> Result.success(if (approve) "approved" else "rejected_by_ceo")
                "agent" -> Result.failure(IllegalAccessException("Agent cannot finalize permanent removal; CEO approval is required"))
                else -> Result.failure(IllegalAccessException("Only CEO can perform final approval"))
            }
            "approved", "rejected_by_agent", "rejected_by_ceo" ->
                Result.failure(IllegalStateException("Request is already finalized ($currentStatus)"))
            else -> Result.failure(IllegalArgumentException("Unknown request status: $currentStatus"))
        }
    }

    /**
     * Generates a unique alphanumeric Agency Invite Code guaranteed not to collide with existing codes.
     */
    fun generateUniqueAgencyCode(
        agencyName: String,
        existingCodes: Set<String>,
        seed: Int = 1000
    ): String {
        val prefix = agencyName.uppercase()
            .replace(Regex("[^A-Z0-9]"), "")
            .take(3)
            .ifBlank { "AG" }
        var counter = abs(seed) % 89999 + 10000
        repeat(500) {
            val candidate = "LL${prefix}${counter}".take(12)
            if (candidate !in existingCodes) return candidate
            counter += 7
        }
        return "LLAG${System.currentTimeMillis() % 1000000}"
    }

    /**
     * Generates a unique Agency ID Code (e.g., AG-482910) guaranteed not to collide with existing IDs.
     */
    fun generateUniqueAgencyIdCode(
        existingIdCodes: Set<String>,
        seed: Int = 100000
    ): String {
        var counter = abs(seed) % 899999 + 100000
        repeat(500) {
            val candidate = "AG-$counter"
            if (candidate !in existingIdCodes) return candidate
            counter += 13
        }
        return "AG-${System.currentTimeMillis() % 999999}"
    }

    /**
     * Validates an Agent wallet withdrawal request against available balance.
     */
    fun validateAgentWithdrawal(
        availableCoins: Long,
        requestedCoins: Long,
        minWithdrawalCoins: Long = MIN_AGENT_WITHDRAWAL_COINS
    ): Result<Long> {
        if (requestedCoins < minWithdrawalCoins) {
            return Result.failure(IllegalArgumentException("Minimum Agent withdrawal is $minWithdrawalCoins coins"))
        }
        if (requestedCoins > availableCoins) {
            return Result.failure(IllegalStateException("Insufficient available Agent balance ($availableCoins coins)"))
        }
        return Result.success(availableCoins - requestedCoins)
    }

    /**
     * Computes live analytics (Overview metrics, chart series, S–F host grade distribution,
     * and Income composition %) from real Firestore commission ledger entries & managed hosts.
     */
    fun computeAnalytics(
        timeframe: AgentTimeframeFilter,
        nowMillis: Long,
        ledger: List<AgentCommissionLedgerEntry>,
        wallet: AgentWallet?,
        managedHosts: List<HostRecord>
    ): AgentAnalyticsSummary {
        val dayMs = 86_400_000L
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = cal.timeInMillis

        val (windowStart, windowEnd) = when (timeframe) {
            AgentTimeframeFilter.TODAY -> todayStart to (todayStart + dayMs)
            AgentTimeframeFilter.YESTERDAY -> (todayStart - dayMs) to todayStart
            AgentTimeframeFilter.CURRENT_WEEK -> {
                val weekCal = (cal.clone() as Calendar).apply {
                    firstDayOfWeek = Calendar.MONDAY
                    set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                }
                val start = if (weekCal.timeInMillis > todayStart) weekCal.timeInMillis - 7 * dayMs else weekCal.timeInMillis
                start to (todayStart + dayMs)
            }
            AgentTimeframeFilter.LAST_WEEK -> {
                val weekCal = (cal.clone() as Calendar).apply {
                    firstDayOfWeek = Calendar.MONDAY
                    set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                }
                val thisWeekStart = if (weekCal.timeInMillis > todayStart) weekCal.timeInMillis - 7 * dayMs else weekCal.timeInMillis
                (thisWeekStart - 7 * dayMs) to thisWeekStart
            }
            AgentTimeframeFilter.THIS_MONTH -> {
                val mCal = (cal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
                mCal.timeInMillis to (todayStart + dayMs)
            }
            AgentTimeframeFilter.LAST_MONTH -> {
                val mCal = (cal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
                val thisMonthStart = mCal.timeInMillis
                mCal.add(Calendar.MONTH, -1)
                mCal.timeInMillis to thisMonthStart
            }
            AgentTimeframeFilter.LAST_7_DAYS -> (todayStart - 6 * dayMs) to (todayStart + dayMs)
            AgentTimeframeFilter.LAST_30_DAYS -> (todayStart - 29 * dayMs) to (todayStart + dayMs)
        }

        val inWindow = ledger.filter { entry ->
            val ts = entry.createdAt?.toDate()?.time ?: entry.createdAtMillis
            ts in windowStart until windowEnd
        }

        var hostGross = 0L
        var subAgencyGross = 0L
        var hostComm = 0L
        var subAgencyComm = 0L

        inWindow.forEach { entry ->
            when (entry.commissionCategory) {
                "host_direct" -> {
                    hostGross += entry.grossCoins.toLong()
                    hostComm += entry.commissionCoins.toLong()
                }
                "sub_agency_override" -> {
                    subAgencyGross += entry.grossCoins.toLong()
                    subAgencyComm += entry.commissionCoins.toLong()
                }
                else -> {
                    hostComm += entry.commissionCoins.toLong()
                }
            }
        }

        val totalGross = hostGross + subAgencyGross
        val totalComm = hostComm + subAgencyComm
        val historical = max(wallet?.totalEarnedCoins ?: 0L, ledger.sumOf { it.commissionCoins.toLong() })

        val subAgencyPct = if (totalComm > 0L) ((subAgencyComm * 100.0) / totalComm).roundToInt().coerceIn(0, 100) else 0
        val hostPct = if (totalComm > 0L) (100 - subAgencyPct).coerceIn(0, 100) else 0

        // Build 7 evenly distributed chart buckets across the selected window
        val bucketCount = 7
        val totalSpan = max(dayMs, windowEnd - windowStart)
        val step = max(1L, totalSpan / bucketCount)
        val bucketCal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        val chartPoints = (0 until bucketCount).map { idx ->
            val bStart = windowStart + idx * step
            val bEnd = if (idx == bucketCount - 1) windowEnd else bStart + step
            val bucketEntries = inWindow.filter { entry ->
                val ts = entry.createdAt?.toDate()?.time ?: entry.createdAtMillis
                ts in bStart until bEnd
            }
            bucketCal.timeInMillis = bStart
            val label = "%02d-%02d".format(bucketCal.get(Calendar.MONTH) + 1, bucketCal.get(Calendar.DAY_OF_MONTH))
            AgentChartPoint(
                dateLabel = label,
                earningsCoins = bucketEntries.sumOf { it.grossCoins.toLong() },
                commissionCoins = bucketEntries.sumOf { it.commissionCoins.toLong() }
            )
        }

        // Compute S–F host hourly/performance grade distribution from real managed hosts
        val grades = listOf("S", "A", "B", "C", "D", "E", "F")
        val gradeCounts = mutableMapOf<String, Int>().apply { grades.forEach { this[it] = 0 } }
        managedHosts.forEach { host ->
            val grade = classifyHostGrade(host)
            gradeCounts[grade] = (gradeCounts[grade] ?: 0) + 1
        }
        val totalHosts = managedHosts.size
        val gradeSlices = grades.map { g ->
            val count = gradeCounts[g] ?: 0
            val pct = if (totalHosts > 0) ((count * 100.0) / totalHosts).roundToInt() else 0
            HostGradeSlice(grade = g, hostCount = count, percent = pct)
        }

        val activeToday = managedHosts.count { it.status == "active" && (it.workingHours > 0 || it.totalPointsEarned > 0) }
        val activeYesterday = ledger.filter {
            val ts = it.createdAt?.toDate()?.time ?: it.createdAtMillis
            ts in (todayStart - dayMs) until todayStart && it.sourceHostUid.isNotBlank()
        }.map { it.sourceHostUid }.distinct().size
        val activeLastWeekSameDay = ledger.filter {
            val ts = it.createdAt?.toDate()?.time ?: it.createdAtMillis
            ts in (todayStart - 7 * dayMs) until (todayStart - 6 * dayMs) && it.sourceHostUid.isNotBlank()
        }.map { it.sourceHostUid }.distinct().size

        return AgentAnalyticsSummary(
            timeframe = timeframe,
            totalEarningsCoins = totalGross,
            hostEarningsCoins = hostGross,
            subAgencyEarningsCoins = subAgencyGross,
            totalCommissionCoins = totalComm,
            hostCommissionCoins = hostComm,
            subAgencyCommissionCoins = subAgencyComm,
            historicalIncomeCoins = historical,
            subAgencyCommissionPercent = subAgencyPct,
            hostCommissionPercent = hostPct,
            chartPoints = chartPoints,
            hostGradeDistribution = gradeSlices,
            activeHostsToday = activeToday,
            activeHostsYesterday = activeYesterday,
            activeHostsLastWeekSameDay = activeLastWeekSameDay
        )
    }

    fun classifyHostGrade(host: HostRecord): String {
        val pts = host.totalPointsEarned
        val hrs = host.workingHours
        return when {
            pts >= 5_000_000 || hrs >= 120 -> "S"
            pts >= 2_000_000 || hrs >= 80 -> "A"
            pts >= 800_000 || hrs >= 50 -> "B"
            pts >= 300_000 || hrs >= 30 -> "C"
            pts >= 100_000 || hrs >= 15 -> "D"
            pts >= 20_000 || hrs >= 5 -> "E"
            else -> "F"
        }
    }

    fun formatUtcDateKey(epochMillis: Long): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = epochMillis }
        return "%04d-%02d-%02d".format(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }
}

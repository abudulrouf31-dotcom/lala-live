package com.example.data.agent

import com.example.data.AgentProfile
import com.example.data.HostApplication
import com.example.data.HostRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure JVM Intelligence Engine for LALA LIVE Agent Management System V2.
 * Zero Android dependencies so every formula, authorization filter, tree builder,
 * rank evaluation, target calculation, health score, fraud detector, and report builder
 * is 100% unit-testable.
 */
object AgentV2IntelligenceEngine {

    private const val DAY_MS = 86_400_000L

    // =========================================================================
    // 1. MULTI-LEVEL AGENCY NETWORK TREE (CEO FULL vs AGENT AUTHORIZED SUBTREE)
    // =========================================================================

    /**
     * Returns only the UIDs that a viewer is authorized to inspect in the Network Tree:
     * - CEO: every agency in the network.
     * - Agent: strictly self + authorized descendants (NEVER unrelated agencies or ancestors).
     */
    fun collectAuthorizedSubtreeUids(
        viewerUid: String,
        isCeo: Boolean,
        allAgencies: List<AgentProfile>
    ): Set<String> {
        if (isCeo) return allAgencies.map { it.agentUid }.toSet()
        val childrenByParent = allAgencies.groupBy { it.parentAgentUid?.takeIf { p -> p.isNotBlank() } ?: "" }
        val allowed = linkedSetOf<String>()
        val queue = ArrayDeque<String>()
        if (allAgencies.any { it.agentUid == viewerUid }) {
            allowed.add(viewerUid)
            queue.add(viewerUid)
        }
        var guard = 0
        while (queue.isNotEmpty() && guard < 10_000) {
            guard++
            val current = queue.removeFirst()
            childrenByParent[current].orEmpty().forEach { child ->
                if (allowed.add(child.agentUid)) {
                    queue.add(child.agentUid)
                }
            }
        }
        return allowed
    }

    /**
     * Builds a cycle-safe, expandable/collapsible, searchable Agency Network Tree.
     */
    fun buildAuthorizedNetworkTree(
        viewerUid: String,
        isCeo: Boolean,
        allAgencies: List<AgentProfile>,
        walletsByUid: Map<String, AgentWallet>,
        hostsByAgencyUid: Map<String, List<HostRecord>>,
        targetsByAgencyUid: Map<String, AgencyMonthlyTarget>,
        fraudCountByAgencyUid: Map<String, Int>,
        rankConfig: AgentRankConfig,
        expandedUids: Set<String>,
        searchQuery: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): List<AgencyTreeNode> {
        val allowedUids = collectAuthorizedSubtreeUids(viewerUid, isCeo, allAgencies)
        val scoped = allAgencies.filter { it.agentUid in allowedUids }
        if (scoped.isEmpty()) return emptyList()

        val byUid = scoped.associateBy { it.agentUid }
        val childrenMap = scoped.groupBy { ag ->
            val p = ag.parentAgentUid?.takeIf { it.isNotBlank() && it != ag.agentUid && it in byUid }
            p ?: ""
        }

        val query = searchQuery.trim().lowercase(Locale.US)
        val matchedUids: Set<String> = if (query.isBlank()) {
            allowedUids
        } else {
            val directMatches = scoped.filter { ag ->
                ag.agencyName.lowercase(Locale.US).contains(query) ||
                    ag.agentUid.lowercase(Locale.US).contains(query) ||
                    (ag.agencyIdCode ?: "").lowercase(Locale.US).contains(query) ||
                    ag.inviteCode.lowercase(Locale.US).contains(query) ||
                    (ag.ownerName ?: "").lowercase(Locale.US).contains(query)
            }.map { it.agentUid }.toMutableSet()
            // Include ancestors of matched nodes so search preserves tree path context
            val withAncestors = directMatches.toMutableSet()
            directMatches.forEach { uid ->
                var cur = byUid[uid]?.parentAgentUid
                var hops = 0
                while (!cur.isNullOrBlank() && cur in byUid && hops < 12) {
                    withAncestors.add(cur)
                    cur = byUid[cur]?.parentAgentUid
                    hops++
                }
            }
            withAncestors
        }

        fun countSubtree(uid: String, visited: MutableSet<String>): Int {
            var count = 0
            childrenMap[uid].orEmpty().forEach { ch ->
                if (visited.add(ch.agentUid)) {
                    count += 1 + countSubtree(ch.agentUid, visited)
                }
            }
            return count
        }

        val result = mutableListOf<AgencyTreeNode>()
        val traversed = mutableSetOf<String>()

        fun dfs(ag: AgentProfile, depth: Int) {
            if (!traversed.add(ag.agentUid)) return
            if (ag.agentUid !in matchedUids) return

            val directChildren = childrenMap[ag.agentUid].orEmpty()
                .filter { it.agentUid in matchedUids }
                .sortedByDescending { it.accumulatedEarnings }
            val wallet = walletsByUid[ag.agentUid]
            val hosts = hostsByAgencyUid[ag.agentUid].orEmpty()
            val target = targetsByAgencyUid[ag.agentUid]
            val monthlyCoins = max(ag.accumulatedEarnings.toLong(), wallet?.totalEarnedCoins ?: 0L)
            val rankEval = evaluateAgentRank(
                agent = ag,
                subAgencies = childrenMap[ag.agentUid].orEmpty(),
                managedHosts = hosts,
                monthlyGiftingCoins = monthlyCoins,
                config = rankConfig
            )
            val targetProg = computeTargetProgress(
                target = target,
                monthlyGiftingCoins = monthlyCoins,
                todayGiftingCoins = max(ag.earnedToday.toLong(), wallet?.todayEarnedCoins ?: 0L),
                managedHosts = hosts,
                newHostsThisMonth = hosts.size.coerceAtMost(target?.newHostsTarget ?: 5),
                nowMillis = nowMillis
            )
            val health = computeAgencyHealthScore(
                agent = ag,
                managedHosts = hosts,
                targetProgress = targetProg,
                openFraudAlertsCount = fraudCountByAgencyUid[ag.agentUid] ?: 0,
                newHostsCount = hosts.size
            )
            val isExpanded = query.isNotBlank() || ag.agentUid in expandedUids
            result.add(
                AgencyTreeNode(
                    agency = ag,
                    depth = depth,
                    parentUid = ag.parentAgentUid?.takeIf { it.isNotBlank() },
                    directChildrenCount = childrenMap[ag.agentUid].orEmpty().size,
                    totalSubtreeAgencies = countSubtree(ag.agentUid, mutableSetOf(ag.agentUid)),
                    directHostsCount = max(hosts.size, ag.hostCount),
                    totalEarnedCoins = max(wallet?.totalEarnedCoins ?: 0L, ag.accumulatedEarnings.toLong()),
                    availableWalletCoins = wallet?.availableCoins ?: 0L,
                    calculatedRank = rankEval.calculatedRank,
                    healthScore = health.score,
                    healthBand = health.band,
                    isExpanded = isExpanded,
                    hasChildren = directChildren.isNotEmpty()
                )
            )
            if (isExpanded) {
                directChildren.forEach { child -> dfs(child, depth + 1) }
            }
        }

        val roots = if (isCeo) {
            childrenMap[""].orEmpty().sortedByDescending { it.accumulatedEarnings }
        } else {
            listOfNotNull(byUid[viewerUid])
        }
        roots.forEach { root -> dfs(root, 0) }
        return result
    }

    // =========================================================================
    // 2. ADVANCED AGENT RANKING SYSTEM (S / A / B / C / D / F — NEVER MUTATES COMMISSION %)
    // =========================================================================

    fun evaluateAgentRank(
        agent: AgentProfile?,
        subAgencies: List<AgentProfile>,
        managedHosts: List<HostRecord>,
        monthlyGiftingCoins: Long,
        config: AgentRankConfig = AgentRankConfig()
    ): AgentRankEvaluation {
        val activeSubs = subAgencies.count { it.enabled && it.status == "approved" }
        val validHosts = managedHosts.count { it.status == "active" && (it.workingHours >= 1 || it.totalPointsEarned >= 1_000) }
        val ordered = listOf("S", "A", "B", "C", "D", "F")
        val rulesByRank = config.rules.associateBy { it.rank }

        // Composite performance score (0..100)
        val subScore = min(25, activeSubs * 3)
        val hostScore = min(30, validHosts * 2)
        val giftScore = min(45, ((monthlyGiftingCoins / 200_000.0).coerceAtMost(45.0)).roundToInt())
        val perfScore = (subScore + hostScore + giftScore).coerceIn(0, 100)

        var achieved = "F"
        for (rankKey in ordered) {
            val r = rulesByRank[rankKey] ?: continue
            val meetsAgencies = activeSubs >= r.minActiveAgencies
            val meetsHosts = validHosts >= r.minValidHosts
            val meetsGifting = monthlyGiftingCoins >= r.monthlyGiftingTargetCoins
            val meetsPerf = perfScore >= r.performanceScoreMin
            if (meetsAgencies && meetsHosts && meetsGifting && meetsPerf) {
                achieved = rankKey
                break
            }
        }

        val idx = ordered.indexOf(achieved).coerceAtLeast(0)
        val nextRank = if (idx > 0) ordered[idx - 1] else null
        val nextRule = nextRank?.let { rulesByRank[it] }
        val upgradePct = if (nextRule == null) {
            100
        } else {
            val gPct = if (nextRule.monthlyGiftingTargetCoins > 0L) {
                (monthlyGiftingCoins * 100.0 / nextRule.monthlyGiftingTargetCoins).coerceIn(0.0, 100.0)
            } else 100.0
            val hPct = if (nextRule.minValidHosts > 0) {
                (validHosts * 100.0 / nextRule.minValidHosts).coerceIn(0.0, 100.0)
            } else 100.0
            val aPct = if (nextRule.minActiveAgencies > 0) {
                (activeSubs * 100.0 / nextRule.minActiveAgencies).coerceIn(0.0, 100.0)
            } else 100.0
            ((gPct * 0.5) + (hPct * 0.3) + (aPct * 0.2)).roundToInt().coerceIn(0, 100)
        }

        val currentStoredIdx = ordered.indexOf(agent?.agentLevel ?: "D").let { if (it < 0) 4 else it }
        val downgradeRisk = idx > currentStoredIdx
        val downgradeReason = if (downgradeRisk) {
            "Performance currently aligns with $achieved Rank (stored tier: ${agent?.agentLevel ?: "D"}). Note: agency commission rate (${agent?.commissionRate ?: 0}%) is never auto-changed."
        } else null

        val benefits = rulesByRank[achieved]?.benefitsSummary
            ?: "Standard LALA LIVE Agency Benefits"

        return AgentRankEvaluation(
            calculatedRank = achieved,
            nextRank = nextRank,
            activeSubAgencies = activeSubs,
            validHosts = validHosts,
            monthlyGiftingCoins = monthlyGiftingCoins,
            performanceScore = perfScore,
            upgradeProgressPercent = upgradePct,
            downgradeRisk = downgradeRisk,
            downgradeReason = downgradeReason,
            benefitsSummary = benefits
        )
    }

    // =========================================================================
    // 3. MONTHLY AGENCY TARGET PROGRESS
    // =========================================================================

    fun currentMonthKeyUtc(nowMillis: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return sdf.format(Date(nowMillis))
    }

    fun computeTargetProgress(
        target: AgencyMonthlyTarget?,
        monthlyGiftingCoins: Long,
        todayGiftingCoins: Long,
        managedHosts: List<HostRecord>,
        newHostsThisMonth: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): AgencyTargetProgress {
        val targetCoins = (target?.monthlyGiftingTargetCoins ?: 1_000_000L).coerceAtLeast(1L)
        val achieved = monthlyGiftingCoins.coerceAtLeast(0L)
        val remaining = (targetCoins - achieved).coerceAtLeast(0L)
        val pct = ((achieved * 100.0) / targetCoins).roundToInt().coerceIn(0, 100)
        val dailyPace = (targetCoins / 30L).coerceAtLeast(1L)
        val activeHosts = managedHosts.count { it.status == "active" }
        val validHosts = managedHosts.count { it.status == "active" && (it.workingHours >= 1 || it.totalPointsEarned >= 1_000) }
        return AgencyTargetProgress(
            monthKey = target?.monthKey?.ifBlank { currentMonthKeyUtc(nowMillis) } ?: currentMonthKeyUtc(nowMillis),
            monthlyTargetCoins = targetCoins,
            currentAchievementCoins = achieved,
            remainingCoins = remaining,
            completionPercent = pct,
            dailyPerformanceCoins = todayGiftingCoins.coerceAtLeast(0L),
            dailyTargetPaceCoins = dailyPace,
            activeHostsCurrent = activeHosts,
            activeHostsTarget = target?.activeHostsTarget ?: 10,
            validHostsCurrent = validHosts,
            validHostsTarget = target?.validHostsTarget ?: 6,
            newHostsCurrent = newHostsThisMonth.coerceAtLeast(0),
            newHostsTarget = target?.newHostsTarget ?: 5,
            growthTargetPercent = target?.growthTargetPercent ?: 15,
            targetCompleted = achieved >= targetCoins
        )
    }

    // =========================================================================
    // 4. COMMISSION SIMULATOR (STRICTLY READ-ONLY — ZERO STATE MUTATION)
    // =========================================================================

    fun simulateCommission(
        parentCommissionPercent: Int,
        childCommissionPercent: Int,
        eligibleGiftingCoins: Long
    ): CommissionSimulationResult {
        val safeParent = parentCommissionPercent.coerceIn(0, 50)
        val safeChild = childCommissionPercent.coerceIn(0, 50)
        val safeCoins = eligibleGiftingCoins.coerceAtLeast(0L)
        val diff = AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(safeParent, safeChild)
        val agentCoins = (safeCoins * diff) / 100L
        val childCoins = (safeCoins * safeChild) / 100L
        return CommissionSimulationResult(
            parentCommissionPercent = safeParent,
            childCommissionPercent = safeChild,
            diffCommissionPercent = diff,
            eligibleGiftingCoins = safeCoins,
            expectedAgentEarningsCoins = agentCoins,
            expectedChildAgencyCoins = childCoins,
            formulaDisplay = "MAX(0, $safeParent% - $safeChild%) = $diff%"
        )
    }

    // =========================================================================
    // 5. ADVANCED FINANCIAL REPORT & TRANSACTION LEDGER AGGREGATION + CSV BUILDER
    // =========================================================================

    fun buildFinancialReport(
        ledger: List<AgentCommissionLedgerEntry>,
        wallet: AgentWallet?,
        withdrawals: List<AgentWithdrawalRequest>,
        startMillis: Long,
        endMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): FinancialReportSummary {
        val dayStart = nowMillis - DAY_MS
        val weekStart = nowMillis - (7L * DAY_MS)
        val monthStart = nowMillis - (30L * DAY_MS)

        var daily = 0L
        var weekly = 0L
        var monthly = 0L
        var lifetime = 0L
        var parentComm = 0L
        var childComm = 0L
        var diffComm = 0L

        val filteredRows = mutableListOf<FinancialTransactionRow>()

        ledger.forEach { entry ->
            val ts = entry.createdAt?.toDate()?.time ?: entry.createdAtMillis
            val comm = entry.commissionCoins.toLong()
            lifetime += comm
            if (ts >= dayStart) daily += comm
            if (ts >= weekStart) weekly += comm
            if (ts >= monthStart) monthly += comm

            if (ts in startMillis..endMillis) {
                if (entry.commissionCategory == "sub_agency_override") {
                    diffComm += comm
                    parentComm += (entry.grossCoins.toLong() * entry.parentCommissionRate) / 100L
                    childComm += (entry.grossCoins.toLong() * entry.childCommissionRate) / 100L
                } else if (entry.commissionCategory == "host_direct") {
                    parentComm += comm
                }
                val settlementStatus = when (entry.commissionCategory) {
                    "admin_adjustment" -> "adjusted"
                    else -> "settled"
                }
                filteredRows.add(
                    FinancialTransactionRow(
                        transactionId = entry.sourceTxId.ifBlank { entry.id },
                        sourceAgencyName = entry.childAgencyName.ifBlank { "Direct Agency" },
                        sourceAgencyUid = entry.childAgencyUid,
                        giftSenderLabel = entry.note?.takeIf { it.isNotBlank() } ?: "Verified Gift",
                        hostUid = entry.sourceHostUid,
                        hostName = entry.sourceHostName.ifBlank { "Host" },
                        grossEligibleAmount = entry.grossCoins.toLong(),
                        parentCommissionPercent = entry.parentCommissionRate,
                        childCommissionPercent = entry.childCommissionRate,
                        agentCommissionPercent = entry.diffCommissionRate,
                        commissionAmount = comm,
                        category = entry.commissionCategory,
                        transactionDateMillis = ts,
                        settlementStatus = settlementStatus
                    )
                )
            }
        }

        val pendingWd = withdrawals.filter { it.status == "pending" }.sumOf { it.amountCoins }
        val approvedWd = withdrawals.filter { it.status == "approved" }.sumOf { it.amountCoins }
        val paidWd = withdrawals.filter { it.status == "paid" }.sumOf { it.amountCoins }

        return FinancialReportSummary(
            startMillis = startMillis,
            endMillis = endMillis,
            dailyEarningsCoins = max(daily, wallet?.todayEarnedCoins ?: 0L),
            weeklyEarningsCoins = weekly,
            monthlyEarningsCoins = monthly,
            lifetimeEarningsCoins = max(lifetime, wallet?.totalEarnedCoins ?: 0L),
            parentAgencyCommissionCoins = parentComm,
            childAgencyCommissionCoins = childComm,
            commissionDifferenceCoins = diffComm,
            pendingCommissionCoins = max(pendingWd, wallet?.pendingCoins ?: 0L),
            approvedCommissionCoins = approvedWd,
            paidCommissionCoins = max(paidWd, wallet?.withdrawnCoins ?: 0L),
            availableWalletCoins = wallet?.availableCoins ?: 0L,
            withdrawnCoins = max(paidWd, wallet?.withdrawnCoins ?: 0L),
            transactions = filteredRows.sortedByDescending { it.transactionDateMillis }
        )
    }

    /**
     * Generates an Excel-compatible UTF-8 CSV report matching ledger transactions 1-to-1.
     */
    fun generateCsvReport(agencyName: String, report: FinancialReportSummary): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        fun esc(s: String): String = "\"${s.replace("\"", "\"\"")}\""
        val sb = StringBuilder()
        sb.appendLine("LALA LIVE - AGENT FINANCIAL STATEMENT")
        sb.appendLine("Agency,${esc(agencyName)}")
        sb.appendLine("Daily Earnings,${report.dailyEarningsCoins}")
        sb.appendLine("Weekly Earnings,${report.weeklyEarningsCoins}")
        sb.appendLine("Monthly Earnings,${report.monthlyEarningsCoins}")
        sb.appendLine("Lifetime Earnings,${report.lifetimeEarningsCoins}")
        sb.appendLine("Available Wallet Coins,${report.availableWalletCoins}")
        sb.appendLine("Pending Commission,${report.pendingCommissionCoins}")
        sb.appendLine("Withdrawn Coins,${report.withdrawnCoins}")
        sb.appendLine()
        sb.appendLine("Transaction ID,Source Agency,Gift Sender,Host UID,Gross Eligible Coins,Parent %,Child %,Agent Diff %,Commission Coins,Date,Settlement Status")
        report.transactions.forEach { row ->
            sb.appendLine(
                listOf(
                    esc(row.transactionId),
                    esc(row.sourceAgencyName),
                    esc(row.giftSenderLabel),
                    esc(row.hostUid),
                    row.grossEligibleAmount.toString(),
                    "${row.parentCommissionPercent}%",
                    "${row.childCommissionPercent}%",
                    "${row.agentCommissionPercent}%",
                    row.commissionAmount.toString(),
                    esc(sdf.format(Date(row.transactionDateMillis))),
                    esc(row.settlementStatus)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    // =========================================================================
    // 6. HOST RECRUITMENT LINKS & ANTI-DUPLICATE VALIDATION
    // =========================================================================

    fun buildHostRecruitmentOverview(
        agency: AgentProfile,
        managedHosts: List<HostRecord>,
        hostApplications: List<HostApplication>
    ): HostRecruitmentOverview {
        val idCode = agency.agencyIdCode?.ifBlank { "AG-${agency.agentUid.take(6).uppercase(Locale.US)}" }
            ?: "AG-${agency.agentUid.take(6).uppercase(Locale.US)}"
        val refCode = agency.inviteCode.ifBlank { "LL${agency.agentUid.take(6).uppercase(Locale.US)}" }
        val active = managedHosts.count { it.status == "active" }
        val inactive = managedHosts.size - active
        val verified = managedHosts.count { it.status == "active" && it.workingHours > 0 }
        val pending = hostApplications.count { it.status == "pending" }
        val approved = hostApplications.count { it.status == "approved" }
        val totalApps = hostApplications.size
        val conversion = if (totalApps > 0) ((approved * 100.0) / totalApps).roundToInt().coerceIn(0, 100) else if (active > 0) 100 else 0
        return HostRecruitmentOverview(
            agencyUid = agency.agentUid,
            agencyName = agency.agencyName,
            agencyIdCode = idCode,
            uniqueReferralCode = refCode,
            hostRecruitmentLink = "https://lalalive.app/join-host?code=$refCode&agency=$idCode",
            agencyRecruitmentLink = "https://lalalive.app/join-agency?ref=${agency.agentUid}&code=$refCode",
            activeHostsCount = active,
            inactiveHostsCount = inactive,
            verifiedHostsCount = verified,
            pendingApplicationsCount = pending,
            conversionRatePercent = conversion
        )
    }

    fun validateUniqueHostAssignment(
        hostUid: String,
        targetAgencyUid: String,
        existingHosts: List<HostRecord>
    ): Result<Unit> {
        val existing = existingHosts.firstOrNull { it.hostUid == hostUid }
        if (existing != null && !existing.agencyUid.isNullOrBlank()) {
            return if (existing.agencyUid == targetAgencyUid) {
                Result.failure(IllegalStateException("Host is already assigned to this agency (duplicate prevented)"))
            } else {
                Result.failure(IllegalStateException("Host is already bound to ${existing.agencyName ?: existing.agencyUid}. Use CEO Host Transfer workflow instead."))
            }
        }
        return Result.success(Unit)
    }

    // =========================================================================
    // 7. AGENT TEAM GRANULAR PERMISSION ENFORCEMENT (NEVER CEO-LEVEL)
    // =========================================================================

    fun defaultTeamMemberPermissions(role: AgentTeamRole): AgentTeamMember = when (role) {
        AgentTeamRole.AGENT_MANAGER -> AgentTeamMember(
            role = role.code,
            canManageHosts = true,
            canManageRecruitment = true,
            canViewFinance = true,
            canViewSubAgencies = true,
            canOpenDisputes = true
        )
        AgentTeamRole.AGENCY_MODERATOR -> AgentTeamMember(
            role = role.code,
            canManageHosts = true,
            canManageRecruitment = false,
            canViewFinance = false,
            canViewSubAgencies = true,
            canOpenDisputes = true
        )
        AgentTeamRole.HOST_MANAGER -> AgentTeamMember(
            role = role.code,
            canManageHosts = true,
            canManageRecruitment = true,
            canViewFinance = false, // Strictly blocked from viewing/modifying Agent wallets
            canViewSubAgencies = false,
            canOpenDisputes = false
        )
        AgentTeamRole.RECRUITMENT_MANAGER -> AgentTeamMember(
            role = role.code,
            canManageHosts = false,
            canManageRecruitment = true,
            canViewFinance = false,
            canViewSubAgencies = false,
            canOpenDisputes = false
        )
        AgentTeamRole.FINANCE_VIEWER -> AgentTeamMember(
            role = role.code,
            canManageHosts = false,
            canManageRecruitment = false,
            canViewFinance = true, // Read-only financial reports; NEVER approves withdrawals
            canViewSubAgencies = false,
            canOpenDisputes = true
        )
    }

    fun canTeamMemberPerform(member: AgentTeamMember?, action: String): Boolean {
        if (member == null || !member.active) return false
        return when (action) {
            "manage_hosts" -> member.canManageHosts
            "manage_recruitment" -> member.canManageRecruitment
            "view_finance" -> member.canViewFinance
            "view_sub_agencies" -> member.canViewSubAgencies
            "open_disputes" -> member.canOpenDisputes
            // Hard-blocked privileged actions: NO team member ever gets CEO or withdrawal approval powers
            "approve_withdrawal", "modify_wallet", "ceo_admin", "grant_agent_privilege" -> false
            else -> false
        }
    }

    // =========================================================================
    // 8. AGENCY HEALTH SCORE (READ-ONLY INTELLIGENCE — NEVER MUTATES RATES/WALLETS)
    // =========================================================================

    fun computeAgencyHealthScore(
        agent: AgentProfile?,
        managedHosts: List<HostRecord>,
        targetProgress: AgencyTargetProgress,
        openFraudAlertsCount: Int,
        newHostsCount: Int
    ): AgencyHealthScore {
        val activeHosts = managedHosts.count { it.status == "active" }
        val validHosts = managedHosts.count { it.status == "active" && (it.workingHours >= 1 || it.totalPointsEarned >= 1_000) }
        val totalHosts = max(1, managedHosts.size)

        val activeScore = ((activeHosts.toDouble() / max(1, targetProgress.activeHostsTarget)) * 100.0).roundToInt().coerceIn(0, 100)
        val validScore = ((validHosts.toDouble() / totalHosts) * 100.0).roundToInt().coerceIn(0, 100)
        val giftingScore = targetProgress.completionPercent.coerceIn(0, 100)
        val targetScore = targetProgress.completionPercent.coerceIn(0, 100)
        val retentionScore = if (managedHosts.isEmpty()) 50 else ((activeHosts * 100.0) / managedHosts.size).roundToInt().coerceIn(0, 100)
        val recruitmentScore = ((newHostsCount.toDouble() / max(1, targetProgress.newHostsTarget)) * 100.0).roundToInt().coerceIn(0, 100)
        val complianceScore = when {
            agent?.enabled == false || agent?.agentPrivilegeStatus == "suspended" -> 20
            openFraudAlertsCount >= 3 -> 30
            openFraudAlertsCount == 2 -> 55
            openFraudAlertsCount == 1 -> 75
            else -> 100
        }

        val weighted = (
            activeScore * 0.15 +
                validScore * 0.15 +
                giftingScore * 0.20 +
                targetScore * 0.15 +
                retentionScore * 0.10 +
                recruitmentScore * 0.10 +
                complianceScore * 0.15
            ).roundToInt().coerceIn(0, 100)

        val band = when {
            weighted >= 85 -> "Excellent"
            weighted >= 70 -> "Good"
            weighted >= 55 -> "Average"
            weighted >= 35 -> "Needs Improvement"
            else -> "Critical"
        }

        return AgencyHealthScore(
            score = weighted,
            band = band,
            activeHostsScore = activeScore,
            validActivityScore = validScore,
            giftingScore = giftingScore,
            targetCompletionScore = targetScore,
            retentionScore = retentionScore,
            recruitmentScore = recruitmentScore,
            complianceScore = complianceScore
        )
    }

    // =========================================================================
    // 9. FRAUD DETECTION ENGINE (READ-ONLY FLAGGING — NEVER AUTO-CONFISCATES!)
    // =========================================================================

    fun detectFraudCandidates(
        ledger: List<AgentCommissionLedgerEntry>,
        withdrawals: List<AgentWithdrawalRequest>,
        transfers: List<AgencyTransferRequest>,
        walletsByUid: Map<String, AgentWallet>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<FraudAlert> {
        val alerts = mutableListOf<FraudAlert>()

        // 1. Duplicate sourceTxId + agentUid commission credit check
        ledger.groupBy { "${it.sourceTxId}_${it.agentUid}" }
            .filter { (key, list) -> !key.startsWith("_") && list.size > 1 }
            .forEach { (key, list) ->
                val sample = list.first()
                alerts.add(
                    FraudAlert(
                        id = "fa_dup_$key",
                        riskLevel = "critical",
                        riskCategory = "duplicate_commission",
                        transactionRef = sample.sourceTxId,
                        relatedUid = sample.agentUid,
                        relatedName = sample.childAgencyName,
                        agencyId = sample.parentAgencyUid,
                        agencyName = sample.childAgencyName,
                        riskReason = "Detected ${list.size} commission entries referencing the same transaction (${sample.sourceTxId}). Requires CEO audit — no automatic debit performed.",
                        investigationStatus = "open",
                        detectedAtMillis = nowMillis
                    )
                )
            }

        // 2. Unusual high-value or rapid withdrawal requests
        withdrawals.filter { it.status == "pending" }.forEach { wd ->
            val wallet = walletsByUid[wd.agentUid]
            val totalAvailPlusPending = (wallet?.availableCoins ?: 0L) + (wallet?.pendingCoins ?: 0L)
            val isVeryLarge = wd.amountCoins >= 500_000L
            val drainsAlmostAll = totalAvailPlusPending > 0L && wd.amountCoins >= (totalAvailPlusPending * 9L / 10L) && wd.amountCoins >= 100_000L
            if (isVeryLarge || drainsAlmostAll) {
                alerts.add(
                    FraudAlert(
                        id = "fa_wd_${wd.id}",
                        riskLevel = if (isVeryLarge) "high" else "medium",
                        riskCategory = "unusual_withdrawal",
                        transactionRef = wd.id,
                        relatedUid = wd.agentUid,
                        relatedName = wd.agentName,
                        agencyId = wd.agentUid,
                        agencyName = wd.agencyName,
                        riskReason = "Large withdrawal request (${wd.amountCoins} coins via ${wd.payoutMethod}). Flagged for CEO verification before payout.",
                        investigationStatus = "open",
                        detectedAtMillis = nowMillis
                    )
                )
            }
        }

        // 3. Repeated agency transfers (>= 3 requests for the same agency within 7 days)
        val recentTransfers = transfers.filter {
            val ts = it.createdAt?.toDate()?.time ?: nowMillis
            nowMillis - ts <= 7L * DAY_MS
        }
        recentTransfers.groupBy { it.agencyUid }.filter { it.value.size >= 3 }.forEach { (agencyUid, list) ->
            val sample = list.first()
            alerts.add(
                FraudAlert(
                    id = "fa_xfer_$agencyUid",
                    riskLevel = "high",
                    riskCategory = "repeated_transfer",
                    transactionRef = sample.id,
                    relatedUid = sample.requestedByUid,
                    relatedName = sample.requestedByName,
                    agencyId = agencyUid,
                    agencyName = sample.agencyName,
                    riskReason = "Agency ${sample.agencyName} has ${list.size} transfer requests in 7 days. Requires CEO hierarchy review.",
                    investigationStatus = "open",
                    detectedAtMillis = nowMillis
                )
            )
        }

        // 4. Unusual single-tx gifting spike (>= 1,000,000 gross coins or large manual adjustment >= 250,000)
        ledger.forEach { entry ->
            if (entry.commissionCategory == "admin_adjustment" && kotlin.math.abs(entry.commissionCoins) >= 250_000) {
                alerts.add(
                    FraudAlert(
                        id = "fa_adj_${entry.id}",
                        riskLevel = "medium",
                        riskCategory = "unusual_wallet_adjustment",
                        transactionRef = entry.sourceTxId,
                        relatedUid = entry.agentUid,
                        relatedName = entry.childAgencyName,
                        agencyId = entry.agentUid,
                        agencyName = entry.childAgencyName,
                        riskReason = "Large wallet adjustment (${entry.commissionCoins} coins). Logged for CEO compliance verification.",
                        investigationStatus = "open",
                        detectedAtMillis = nowMillis
                    )
                )
            } else if (entry.grossCoins >= 1_000_000) {
                alerts.add(
                    FraudAlert(
                        id = "fa_gift_${entry.id}",
                        riskLevel = "high",
                        riskCategory = "suspicious_gifting",
                        transactionRef = entry.sourceTxId,
                        relatedUid = entry.sourceHostUid.ifBlank { entry.agentUid },
                        relatedName = entry.sourceHostName,
                        agencyId = entry.childAgencyUid,
                        agencyName = entry.childAgencyName,
                        riskReason = "High-volume single gift (${entry.grossCoins} coins) generating ${entry.commissionCoins} commission coins. Review for self-gifting or cycling.",
                        investigationStatus = "open",
                        detectedAtMillis = nowMillis
                    )
                )
            }
        }

        return alerts.distinctBy { it.id }
    }
}

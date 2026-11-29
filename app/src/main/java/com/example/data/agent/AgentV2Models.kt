package com.example.data.agent

import androidx.annotation.Keep
import com.example.data.AgentProfile
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

// =============================================================================
// 1. MULTI-LEVEL AGENCY NETWORK TREE
// =============================================================================

data class AgencyTreeNode(
    val agency: AgentProfile,
    val depth: Int,
    val parentUid: String?,
    val directChildrenCount: Int,
    val totalSubtreeAgencies: Int,
    val directHostsCount: Int,
    val totalEarnedCoins: Long,
    val availableWalletCoins: Long,
    val calculatedRank: String,
    val healthScore: Int,
    val healthBand: String,
    val isExpanded: Boolean,
    val hasChildren: Boolean
)

// =============================================================================
// 2. ADVANCED AGENT RANKING SYSTEM (CEO-CONFIGURABLE, NEVER AUTO-MUTATES RATES)
// =============================================================================

@Keep
@IgnoreExtraProperties
data class AgentRankRule(
    val rank: String = "D", // S, A, B, C, D, F
    val minActiveAgencies: Int = 0,
    val minValidHosts: Int = 0,
    val monthlyGiftingTargetCoins: Long = 0L,
    val performanceScoreMin: Int = 0,
    val downgradeGraceDays: Int = 14,
    val benefitsSummary: String = ""
)

@Keep
@IgnoreExtraProperties
data class AgentRankConfig(
    @DocumentId val id: String = "current",
    val rules: List<AgentRankRule> = defaultRules(),
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        fun defaultRules(): List<AgentRankRule> = listOf(
            AgentRankRule("S", minActiveAgencies = 10, minValidHosts = 50, monthlyGiftingTargetCoins = 10_000_000L, performanceScoreMin = 88, downgradeGraceDays = 30, benefitsSummary = "Priority CEO Support, Featured Leaderboard, VIP Recruitment Badge"),
            AgentRankRule("A", minActiveAgencies = 5, minValidHosts = 25, monthlyGiftingTargetCoins = 4_000_000L, performanceScoreMin = 75, downgradeGraceDays = 21, benefitsSummary = "Top Agency Spotlight, Fast-Track Payout Review"),
            AgentRankRule("B", minActiveAgencies = 2, minValidHosts = 10, monthlyGiftingTargetCoins = 1_500_000L, performanceScoreMin = 60, downgradeGraceDays = 14, benefitsSummary = "Growth Recognition Badge, Monthly Analytics Insights"),
            AgentRankRule("C", minActiveAgencies = 1, minValidHosts = 5, monthlyGiftingTargetCoins = 400_000L, performanceScoreMin = 45, downgradeGraceDays = 14, benefitsSummary = "Standard Agency Portal & Recruitment Link"),
            AgentRankRule("D", minActiveAgencies = 0, minValidHosts = 1, monthlyGiftingTargetCoins = 50_000L, performanceScoreMin = 25, downgradeGraceDays = 14, benefitsSummary = "Starter Agency Access"),
            AgentRankRule("F", minActiveAgencies = 0, minValidHosts = 0, monthlyGiftingTargetCoins = 0L, performanceScoreMin = 0, downgradeGraceDays = 7, benefitsSummary = "Needs Activity to Upgrade to D Rank")
        )
    }
}

data class AgentRankEvaluation(
    val calculatedRank: String,
    val nextRank: String?,
    val activeSubAgencies: Int,
    val validHosts: Int,
    val monthlyGiftingCoins: Long,
    val performanceScore: Int,
    val upgradeProgressPercent: Int,
    val downgradeRisk: Boolean,
    val downgradeReason: String?,
    val benefitsSummary: String
)

// =============================================================================
// 3. MONTHLY AGENCY TARGET SYSTEM
// =============================================================================

@Keep
@IgnoreExtraProperties
data class AgencyMonthlyTarget(
    @DocumentId val id: String = "",
    val agencyUid: String = "",
    val agencyName: String = "",
    val monthKey: String = "", // yyyy-MM
    val monthlyGiftingTargetCoins: Long = 1_000_000L,
    val activeHostsTarget: Int = 10,
    val newHostsTarget: Int = 5,
    val validHostsTarget: Int = 6,
    val growthTargetPercent: Int = 15,
    val assignedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class AgencyTargetProgress(
    val monthKey: String,
    val monthlyTargetCoins: Long,
    val currentAchievementCoins: Long,
    val remainingCoins: Long,
    val completionPercent: Int,
    val dailyPerformanceCoins: Long,
    val dailyTargetPaceCoins: Long,
    val activeHostsCurrent: Int,
    val activeHostsTarget: Int,
    val validHostsCurrent: Int,
    val validHostsTarget: Int,
    val newHostsCurrent: Int,
    val newHostsTarget: Int,
    val growthTargetPercent: Int,
    val targetCompleted: Boolean
)

// =============================================================================
// 4. ADVANCED FINANCIAL REPORTING & COMMISSION SIMULATOR
// =============================================================================

data class FinancialTransactionRow(
    val transactionId: String,
    val sourceAgencyName: String,
    val sourceAgencyUid: String,
    val giftSenderLabel: String,
    val hostUid: String,
    val hostName: String,
    val grossEligibleAmount: Long,
    val parentCommissionPercent: Int,
    val childCommissionPercent: Int,
    val agentCommissionPercent: Int,
    val commissionAmount: Long,
    val category: String,
    val transactionDateMillis: Long,
    val settlementStatus: String // settled, pending, adjusted
)

data class FinancialReportSummary(
    val startMillis: Long,
    val endMillis: Long,
    val dailyEarningsCoins: Long,
    val weeklyEarningsCoins: Long,
    val monthlyEarningsCoins: Long,
    val lifetimeEarningsCoins: Long,
    val parentAgencyCommissionCoins: Long,
    val childAgencyCommissionCoins: Long,
    val commissionDifferenceCoins: Long,
    val pendingCommissionCoins: Long,
    val approvedCommissionCoins: Long,
    val paidCommissionCoins: Long,
    val availableWalletCoins: Long,
    val withdrawnCoins: Long,
    val transactions: List<FinancialTransactionRow>
)

data class CommissionSimulationResult(
    val parentCommissionPercent: Int,
    val childCommissionPercent: Int,
    val diffCommissionPercent: Int,
    val eligibleGiftingCoins: Long,
    val expectedAgentEarningsCoins: Long,
    val expectedChildAgencyCoins: Long,
    val formulaDisplay: String
)

// =============================================================================
// 5. HOST RECRUITMENT MODULE
// =============================================================================

data class HostRecruitmentOverview(
    val agencyUid: String,
    val agencyName: String,
    val agencyIdCode: String,
    val uniqueReferralCode: String,
    val hostRecruitmentLink: String,
    val agencyRecruitmentLink: String,
    val activeHostsCount: Int,
    val inactiveHostsCount: Int,
    val verifiedHostsCount: Int,
    val pendingApplicationsCount: Int,
    val conversionRatePercent: Int
)

// =============================================================================
// 6. AGENT TEAM MANAGEMENT (GRANULAR NON-CEO PERMISSIONS)
// =============================================================================

enum class AgentTeamRole(val code: String, val label: String, val summary: String) {
    AGENT_MANAGER("agent_manager", "Agent Manager", "Coordinates sub-agencies, hosts, recruitment, and reports"),
    AGENCY_MODERATOR("agency_moderator", "Agency Moderator", "Reviews host activity, applications, and disputes"),
    HOST_MANAGER("host_manager", "Host Manager", "Manages authorized hosts only — cannot view or modify wallets"),
    RECRUITMENT_MANAGER("recruitment_manager", "Recruitment Manager", "Manages host recruitment links and joining requests"),
    FINANCE_VIEWER("finance_viewer", "Finance Viewer", "Views financial reports only — cannot approve withdrawals")
}

@Keep
@IgnoreExtraProperties
data class AgentTeamMember(
    @DocumentId val id: String = "",
    val agentUid: String = "",
    val agencyName: String = "",
    val userUid: String = "",
    val userName: String = "",
    val userLalaId: String = "",
    val role: String = AgentTeamRole.HOST_MANAGER.code,
    val canManageHosts: Boolean = false,
    val canManageRecruitment: Boolean = false,
    val canViewFinance: Boolean = false,
    val canViewSubAgencies: Boolean = false,
    val canOpenDisputes: Boolean = false,
    val active: Boolean = true,
    val assignedByCeoUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// =============================================================================
// 7. SMART NOTIFICATION CENTER
// =============================================================================

@Keep
@IgnoreExtraProperties
data class AgentNotification(
    @DocumentId val id: String = "",
    val recipientUid: String = "",
    val recipientRole: String = "agent", // agent or ceo
    val category: String = "system",
    val title: String = "",
    val body: String = "",
    val referenceId: String? = null,
    val severity: String = "info", // info, success, warning, security
    val read: Boolean = false,
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

// =============================================================================
// 8. FRAUD DETECTION & FINANCIAL PROTECTION (NO AUTO-CONFISCATION)
// =============================================================================

@Keep
@IgnoreExtraProperties
data class FraudAlert(
    @DocumentId val id: String = "",
    val riskLevel: String = "medium", // low, medium, high, critical
    val riskCategory: String = "suspicious_activity",
    val transactionRef: String = "",
    val relatedUid: String = "",
    val relatedName: String = "",
    val agencyId: String = "",
    val agencyName: String = "",
    val riskReason: String = "",
    val investigationStatus: String = "open", // open, investigating, cleared, escalated, confirmed
    val ceoNote: String? = null,
    val reviewedByUid: String? = null,
    val detectedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// =============================================================================
// 9. AGENT SUPPORT & DISPUTE CENTER
// =============================================================================

@Keep
@IgnoreExtraProperties
data class AgentSupportTicket(
    @DocumentId val id: String = "",
    val ticketNumber: String = "",
    val agentUid: String = "",
    val agentName: String = "",
    val agencyName: String = "",
    val category: String = "commission_issue", // commission_issue, missing_earnings, agency_ownership, host_transfer, general
    val transactionRef: String = "",
    val subject: String = "",
    val description: String = "",
    val screenshotUrl: String = "",
    val status: String = "open", // open, in_progress, waiting_for_agent, resolved, rejected
    val assignedStaffUid: String? = null,
    val assignedStaffName: String? = null,
    val internalNotes: String? = null, // CEO internal notes
    val lastReplyText: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AgentSupportReply(
    @DocumentId val id: String = "",
    val ticketId: String = "",
    val ticketAgentUid: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderRole: String = "agent", // agent, ceo, staff
    val text: String = "",
    val internalOnly: Boolean = false,
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

// =============================================================================
// 10. AGENCY HEALTH SCORE (READ-ONLY INTELLIGENCE — NEVER AUTO-MUTATES RATES)
// =============================================================================

data class AgencyHealthScore(
    val score: Int, // 0..100
    val band: String, // Excellent, Good, Average, Needs Improvement, Critical
    val activeHostsScore: Int,
    val validActivityScore: Int,
    val giftingScore: Int,
    val targetCompletionScore: Int,
    val retentionScore: Int,
    val recruitmentScore: Int,
    val complianceScore: Int
)

// =============================================================================
// 11. STRUCTURED CEO ADMIN AUDIT LOG
// =============================================================================

@Keep
@IgnoreExtraProperties
data class CeoStructuredAuditLog(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val adminName: String = "",
    val actionType: String = "",
    val targetUid: String = "",
    val agencyId: String = "",
    val previousValue: String = "",
    val newValue: String = "",
    val reason: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

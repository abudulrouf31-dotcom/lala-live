package com.example.data.agent

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Separate Agent Earnings Wallet (`agentWallets/{agentUid}`).
 * Strictly isolated from personal gift coins and host reward points.
 */
@Keep
@IgnoreExtraProperties
data class AgentWallet(
    @DocumentId val id: String = "",
    val agentUid: String = "",
    val agencyName: String = "",
    val totalEarnedCoins: Long = 0L,
    val availableCoins: Long = 0L,
    val pendingCoins: Long = 0L,
    val withdrawnCoins: Long = 0L,
    val todayEarnedCoins: Long = 0L,
    val todayDateKey: String = "",
    val hostCommissionTotal: Long = 0L,
    val subAgencyCommissionTotal: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Immutable Idempotent Agent Commission Ledger (`agentCommissionLedger/{sourceTxId}_{agentUid}`).
 * Snapshots parent/child commission rates at payout time so future rate changes never mutate history.
 */
@Keep
@IgnoreExtraProperties
data class AgentCommissionLedgerEntry(
    @DocumentId val id: String = "",
    val sourceTxId: String = "",
    val agentUid: String = "",
    val parentAgencyUid: String = "",
    val childAgencyUid: String = "",
    val childAgencyName: String = "",
    val sourceHostUid: String = "",
    val sourceHostName: String = "",
    val grossCoins: Int = 0,
    val parentCommissionRate: Int = 0,
    val childCommissionRate: Int = 0,
    val diffCommissionRate: Int = 0,
    val commissionCoins: Int = 0,
    val commissionCategory: String = "sub_agency_override", // host_direct, sub_agency_override, admin_adjustment
    val note: String? = null,
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

/**
 * Agency Transfer Request (`agencyTransferRequests/{requestId}`).
 * Supports transferring an agency between Agents or to direct CEO management without breaking history.
 */
@Keep
@IgnoreExtraProperties
data class AgencyTransferRequest(
    @DocumentId val id: String = "",
    val agencyUid: String = "",
    val agencyName: String = "",
    val fromAgentUid: String? = null,
    val fromAgentName: String? = null,
    val toAgentUid: String? = null, // null = Direct CEO Management
    val toAgentName: String? = null,
    val requestedByUid: String = "",
    val requestedByName: String = "",
    val reason: String = "",
    val status: String = "pending_ceo", // pending_ceo, approved, rejected
    val reviewedByUid: String? = null,
    val reviewNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Mandatory 2-Stage Agency Removal Request (`agencyRemovalRequests/{requestId}`).
 * Stage 1: Agency Owner submits (`pending_agent`) -> Assigned Agent accepts (`pending_ceo`) or rejects (`rejected_by_agent`).
 * Stage 2: CEO performs final approval (`approved`) or rejection (`rejected_by_ceo`).
 * Agents can NEVER permanently delete/unlink an agency without CEO approval.
 */
@Keep
@IgnoreExtraProperties
data class AgencyRemovalRequest(
    @DocumentId val id: String = "",
    val agencyUid: String = "",
    val agencyName: String = "",
    val agencyOwnerUid: String = "",
    val currentAgentUid: String = "",
    val currentAgentName: String = "",
    val requestedByUid: String = "",
    val requestedByRole: String = "agency_owner", // agency_owner, agent
    val reason: String = "",
    val status: String = "pending_agent", // pending_agent, pending_ceo, rejected_by_agent, approved, rejected_by_ceo
    val agentDecisionByUid: String? = null,
    val agentDecisionNote: String? = null,
    val ceoDecisionByUid: String? = null,
    val ceoDecisionNote: String? = null,
    val reassignedToAgentUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Host Transfer Request (`hostTransferRequests/{requestId}`).
 */
@Keep
@IgnoreExtraProperties
data class HostTransferRequest(
    @DocumentId val id: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val fromAgencyUid: String = "",
    val fromAgencyName: String = "",
    val toAgencyUid: String = "",
    val toAgencyName: String = "",
    val requestedByUid: String = "",
    val requestedByName: String = "",
    val reason: String = "",
    val status: String = "pending_ceo", // pending_ceo, approved, rejected
    val reviewedByUid: String? = null,
    val reviewNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * 2-Stage Host Removal Request (`hostRemovalRequests/{requestId}`).
 * Host requests to leave agency (`pending_agent`) -> Agent reviews (`pending_ceo` / `rejected_by_agent`) -> CEO approves (`approved` / `rejected_by_ceo`).
 */
@Keep
@IgnoreExtraProperties
data class HostRemovalRequest(
    @DocumentId val id: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val agencyUid: String = "",
    val agencyName: String = "",
    val agentUid: String = "",
    val requestedByUid: String = "",
    val reason: String = "",
    val status: String = "pending_agent", // pending_agent, pending_ceo, rejected_by_agent, approved, rejected_by_ceo
    val agentDecisionNote: String? = null,
    val ceoDecisionNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Dedicated Agent Earnings Wallet Withdrawal Request (`agentWithdrawals/{withdrawalId}`).
 */
@Keep
@IgnoreExtraProperties
data class AgentWithdrawalRequest(
    @DocumentId val id: String = "",
    val agentUid: String = "",
    val agentName: String = "",
    val agencyName: String = "",
    val amountCoins: Long = 0L,
    val payoutMethod: String = "Bank Transfer",
    val accountHint: String = "",
    val status: String = "pending", // pending, approved, paid, rejected
    val reviewedByUid: String? = null,
    val reviewNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class AgentTimeframeFilter(val label: String, val daysSpan: Int) {
    TODAY("Today", 1),
    YESTERDAY("Yesterday", 1),
    CURRENT_WEEK("Current Week", 7),
    LAST_WEEK("Last Week", 7),
    THIS_MONTH("This Month", 30),
    LAST_MONTH("Last month", 30),
    LAST_7_DAYS("Last 7 Days", 7),
    LAST_30_DAYS("Last 30 days", 30)
}

data class AgentChartPoint(
    val dateLabel: String,
    val earningsCoins: Long,
    val commissionCoins: Long
)

data class HostGradeSlice(
    val grade: String, // S, A, B, C, D, E, F
    val hostCount: Int,
    val percent: Int
)

data class AgentAnalyticsSummary(
    val timeframe: AgentTimeframeFilter,
    val totalEarningsCoins: Long,
    val hostEarningsCoins: Long,
    val subAgencyEarningsCoins: Long,
    val totalCommissionCoins: Long,
    val hostCommissionCoins: Long,
    val subAgencyCommissionCoins: Long,
    val historicalIncomeCoins: Long,
    val subAgencyCommissionPercent: Int,
    val hostCommissionPercent: Int,
    val chartPoints: List<AgentChartPoint>,
    val hostGradeDistribution: List<HostGradeSlice>,
    val activeHostsToday: Int,
    val activeHostsYesterday: Int,
    val activeHostsLastWeekSameDay: Int
)

data class OverrideCommissionBreakdown(
    val eligible: Boolean,
    val parentRatePercent: Int,
    val childRatePercent: Int,
    val diffRatePercent: Int,
    val commissionCoins: Int,
    val deterministicLedgerId: String,
    val reason: String
)

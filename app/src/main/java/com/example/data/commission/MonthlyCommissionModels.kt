package com.example.data.commission

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Configurable monthly tier for Agency Commission calculation.
 * Default progression:
 * - 0 .. 1,999,999 coins -> 4% (Initial Level)
 * - 2,000,000+ coins (20 Lakh) -> 8%
 * - 5,000,000+ coins (50 Lakh) -> 12%
 * - 20,000,000+ coins (2 Crore) -> 16%
 * - 100,000,000+ coins (10 Crore) -> 20%
 */
@Keep
@IgnoreExtraProperties
data class AgencyCommissionTier(
    val tierId: String = "",
    val label: String = "",
    val minCoins: Long = 0L,
    val ratePercent: Int = 4,
    val enabled: Boolean = true
)

/**
 * CEO-controlled configuration for Monthly Agency Commission & Team Commission rates.
 * Stored at `agencyCommissionConfigs/current`.
 * Updating this config increments `version` and affects active/future calculations
 * without silently mutating already-closed historical monthly statements.
 */
@Keep
@IgnoreExtraProperties
data class AgencyCommissionConfig(
    val id: String = "current",
    val defaultRatePercent: Int = 4,
    val tiers: List<AgencyCommissionTier> = defaultAgencyCommissionTiers(),
    val timezoneId: String = "UTC",
    val version: Int = 1,
    val effectiveFromMillis: Long = 0L,
    val directSendReceiverPercent: Int = 70,
    val directSendPlatformPercent: Int = 30,
    /**
     * Separate Team Commission rates configured by CEO/Admin per role key
     * (e.g., "bd_staff", "admin", "super_admin", "sub_agent", "agent").
     * Empty by default unless explicitly configured in Admin Panel — never invents
     * unauthorized hardcoded team percentages.
     */
    val teamRoleRates: Map<String, Int> = emptyMap(),
    val updatedByUid: String = "",
    val updatedByName: String = "",
    @ServerTimestamp
    val updatedAt: Timestamp? = null
) {
    companion object {
        fun defaultAgencyCommissionTiers(): List<AgencyCommissionTier> = listOf(
            AgencyCommissionTier(
                tierId = "tier_4",
                label = "Initial (4%)",
                minCoins = 0L,
                ratePercent = 4,
                enabled = true
            ),
            AgencyCommissionTier(
                tierId = "tier_8",
                label = "20 Lakh (8%)",
                minCoins = 2_000_000L,
                ratePercent = 8,
                enabled = true
            ),
            AgencyCommissionTier(
                tierId = "tier_12",
                label = "50 Lakh (12%)",
                minCoins = 5_000_000L,
                ratePercent = 12,
                enabled = true
            ),
            AgencyCommissionTier(
                tierId = "tier_16",
                label = "2 Crore (16%)",
                minCoins = 20_000_000L,
                ratePercent = 16,
                enabled = true
            ),
            AgencyCommissionTier(
                tierId = "tier_20",
                label = "10 Crore (20%)",
                minCoins = 100_000_000L,
                ratePercent = 20,
                enabled = true
            )
        )
    }
}

/**
 * Real-time monthly performance summary for a single agency.
 * Stored at `agencyMonthlyPerformance/{monthKey}_{agencyUid}`.
 */
@Keep
@IgnoreExtraProperties
data class AgencyMonthlyPerformance(
    val id: String = "",
    val monthKey: String = "", // YYYY-MM
    val year: Int = 2025,
    val month: Int = 1,
    val agencyUid: String = "",
    val agencyIdCode: String = "",
    val agencyName: String = "",
    val eligibleHostCoins: Long = 0L,
    val eligibleGiftCoins: Long = 0L,
    val eligibleDirectSendCoins: Long = 0L,
    val eligibleTxCount: Int = 0,
    val activeHostCount: Int = 0,
    val inactiveHostCount: Int = 0,
    val totalHostCount: Int = 0,
    val achievedTierId: String = "tier_4",
    val achievedTierLabel: String = "Initial (4%)",
    val commissionRatePercent: Int = 4,
    val nextTierLabel: String = "20 Lakh (8%)",
    val nextTierMinCoins: Long = 2_000_000L,
    val remainingToNextTier: Long = 2_000_000L,
    val commissionableBase: Long = 0L,
    val estimatedCommission: Long = 0L,
    val adjustedAmount: Long = 0L,
    val netCommission: Long = 0L,
    val pendingCommission: Long = 0L,
    val paidCommission: Long = 0L,
    val status: String = "open", // open | closed | approved | paid | reversed
    val periodStartMillis: Long = 0L,
    val periodEndMillis: Long = 0L,
    val configVersion: Int = 1,
    @ServerTimestamp
    val updatedAt: Timestamp? = null
)

/**
 * Real-time monthly eligible coin earnings of an individual host under an agency.
 * Stored at `hostMonthlyPerformance/{monthKey}_{agencyUid}_{hostUid}`.
 */
@Keep
@IgnoreExtraProperties
data class HostMonthlyPerformance(
    val id: String = "",
    val monthKey: String = "",
    val year: Int = 2025,
    val month: Int = 1,
    val agencyUid: String = "",
    val agencyIdCode: String = "",
    val agencyName: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val hostLalaId: String = "",
    val active: Boolean = true,
    val verifiedRelationship: Boolean = true,
    val effectiveFromMillis: Long = 0L,
    val effectiveUntilMillis: Long = 0L, // 0 means currently bound
    val eligibleCoins: Long = 0L,
    val giftCoins: Long = 0L,
    val directSendCoins: Long = 0L,
    val txCount: Int = 0,
    @ServerTimestamp
    val updatedAt: Timestamp? = null
)

/**
 * Immutable-snapshot monthly financial statement for an agency.
 * Stored at `agencyCommissionStatements/stmt_{monthKey}_{agencyUid}`.
 */
@Keep
@IgnoreExtraProperties
data class AgencyCommissionStatement(
    val id: String = "",
    val statementRef: String = "",
    val monthKey: String = "",
    val year: Int = 2025,
    val month: Int = 1,
    val agencyUid: String = "",
    val agencyIdCode: String = "",
    val agencyName: String = "",
    val eligibleHostCount: Int = 0,
    val activeHostCount: Int = 0,
    val totalEligibleCoins: Long = 0L,
    val achievedTierLabel: String = "Initial (4%)",
    val commissionRatePercent: Int = 4,
    val commissionableBase: Long = 0L,
    val grossCommission: Long = 0L,
    val adjustmentsTotal: Long = 0L,
    val netCommission: Long = 0L,
    val pendingAmount: Long = 0L,
    val paidAmount: Long = 0L,
    val status: String = "open", // open | pending | approved | paid | reversed
    val paymentRefId: String = "",
    val paidAtMillis: Long = 0L,
    val approvedByUid: String = "",
    val approvedByName: String = "",
    val closedAtMillis: Long = 0L,
    val configVersionSnapshot: Int = 1,
    val tiersSnapshot: List<AgencyCommissionTier> = emptyList(),
    @ServerTimestamp
    val createdAt: Timestamp? = null,
    @ServerTimestamp
    val updatedAt: Timestamp? = null
)

/**
 * Separate Team Commission statement (distinct from Agency Monthly Commission).
 * Supports hierarchy: CEO, Super Admin, Admin, BD Staff, Agency, Agent, Sub Agent, Host.
 * Stored at `teamCommissionStatements/tstmt_{monthKey}_{recipientRole}_{recipientUid}`.
 */
@Keep
@IgnoreExtraProperties
data class TeamCommissionStatement(
    val id: String = "",
    val monthKey: String = "",
    val year: Int = 2025,
    val month: Int = 1,
    val recipientUid: String = "",
    val recipientName: String = "",
    val recipientRole: String = "", // ceo | super_admin | admin | bd_staff | agency | agent | sub_agent | host
    val parentUid: String = "",
    val parentName: String = "",
    val childAgencyUid: String = "",
    val childAgencyName: String = "",
    val sourceHostUid: String = "",
    val sourceHostName: String = "",
    val eligibleVolumeCoins: Long = 0L,
    val commissionRatePercent: Int = 0,
    val earnedCommission: Long = 0L,
    val pendingCommission: Long = 0L,
    val paidCommission: Long = 0L,
    val adjustedCommission: Long = 0L,
    val status: String = "open", // open | approved | paid | reversed
    val referenceId: String = "",
    val accountingLedger: String = "team_commission_separate",
    @ServerTimestamp
    val createdAt: Timestamp? = null,
    @ServerTimestamp
    val updatedAt: Timestamp? = null
)

/**
 * Audited adjustment or reversal applied to a monthly commission statement.
 * Stored at `commissionAdjustments/{id}`. Append-only; never deleted.
 */
@Keep
@IgnoreExtraProperties
data class CommissionAdjustmentRecord(
    val id: String = "",
    val statementId: String = "",
    val agencyUid: String = "",
    val agencyName: String = "",
    val monthKey: String = "",
    val adminUid: String = "",
    val adminName: String = "",
    val originalAmount: Long = 0L,
    val adjustedAmount: Long = 0L,
    val deltaAmount: Long = 0L,
    val adjustmentType: String = "adjustment", // adjustment | reversal
    val reason: String = "",
    val transactionRef: String = "",
    val approvalStatus: String = "approved",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp
    val createdAt: Timestamp? = null
)

/**
 * Idempotent payout record for a monthly agency commission statement.
 * Document ID `cpay_{statementId}_{idempotencyKey}` guarantees duplicate payment prevention.
 * Stored at `commissionPayments/{id}`.
 */
@Keep
@IgnoreExtraProperties
data class CommissionPaymentRecord(
    val id: String = "",
    val statementId: String = "",
    val agencyUid: String = "",
    val agencyName: String = "",
    val monthKey: String = "",
    val amount: Long = 0L,
    val paidByUid: String = "",
    val paidByName: String = "",
    val paymentRef: String = "",
    val status: String = "paid", // paid | reversed
    val idempotencyKey: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp
    val createdAt: Timestamp? = null
)

/**
 * Direct coin transfer record strictly applying the 70/30 receiving formula
 * (separate transaction type from gifting, both tracked for eligible agency volume).
 * Stored at `directCoinTransfers/dct_{txId}`.
 */
@Keep
@IgnoreExtraProperties
data class DirectCoinTransferRecord(
    val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val receiverUid: String = "",
    val receiverName: String = "",
    val coinsSent: Long = 0L,
    val receiverWithdrawalPoints: Long = 0L,
    val platformShareCoins: Long = 0L,
    val receiverPercent: Int = 70,
    val platformPercent: Int = 30,
    val agencyUid: String = "",
    val agencyName: String = "",
    val monthKey: String = "",
    val status: String = "completed", // completed | reversed
    val createdAtMillis: Long = 0L,
    @ServerTimestamp
    val createdAt: Timestamp? = null
)

/**
 * Immutable audit trail for all CEO/Admin commission settings, approvals, payouts,
 * adjustments, and reversals.
 * Stored at `commissionAuditLogs/{id}`.
 */
@Keep
@IgnoreExtraProperties
data class CommissionAuditLog(
    val id: String = "",
    val adminUid: String = "",
    val adminName: String = "",
    val actionType: String = "", // CONFIG_UPDATED | STATEMENT_APPROVED | STATEMENT_PAID | COMMISSION_ADJUSTED | COMMISSION_REVERSED | MONTH_CLOSED
    val targetId: String = "",
    val agencyUid: String = "",
    val previousValue: String = "",
    val newValue: String = "",
    val reason: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp
    val createdAt: Timestamp? = null
)

/**
 * Host-Agency binding window used to enforce effective-date transfer isolation so a host
 * moving from Agency A to Agency B never has earnings double-counted across both agencies.
 */
data class HostAgencyBindingWindow(
    val hostUid: String,
    val hostName: String = "",
    val hostLalaId: String = "",
    val agencyUid: String,
    val agencyIdCode: String = "",
    val agencyName: String = "",
    val active: Boolean = true,
    val verified: Boolean = true,
    val effectiveFromMillis: Long = 0L,
    val effectiveUntilMillis: Long = 0L // 0L = still active/unbounded
)

/**
 * Unified eligible earning transaction input (from either giftTransactions or directCoinTransfers).
 */
data class EligibleEarningTransaction(
    val txId: String,
    val sourceType: String, // "gift" | "direct_send"
    val senderUid: String,
    val hostUid: String,
    val agencyUid: String,
    val coinsAmount: Long,
    val status: String = "completed", // completed | reversed | refunded | invalid
    val timestampMillis: Long
)

data class DirectSendSplit(
    val coinsSent: Long,
    val receiverWithdrawalPoints: Long,
    val platformShareCoins: Long,
    val receiverPercent: Int,
    val platformPercent: Int
)

data class ResolvedAgencyTier(
    val currentTier: AgencyCommissionTier,
    val nextTier: AgencyCommissionTier?,
    val remainingCoinsToNextTier: Long,
    val progressFraction: Float
)

data class AgencyMonthlyCalculationResult(
    val eligibleCoins: Long,
    val resolvedTier: ResolvedAgencyTier,
    val commissionableBase: Long,
    val grossCommission: Long,
    val adjustmentsTotal: Long,
    val netCommission: Long,
    val paidCommission: Long,
    val pendingCommission: Long
)

data class MonthPeriodBounds(
    val year: Int,
    val month: Int,
    val monthKey: String,
    val timezoneId: String,
    val startMillis: Long,
    val endMillisExclusive: Long
)

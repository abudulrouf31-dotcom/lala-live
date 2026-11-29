package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.UserProfile
import com.example.data.agent.AgentReportExporter
import com.example.data.commission.AgencyCommissionConfig
import com.example.data.commission.AgencyCommissionStatement
import com.example.data.commission.AgencyMonthlyPerformance
import com.example.data.commission.CommissionAdjustmentRecord
import com.example.data.commission.CommissionAuditLog
import com.example.data.commission.CommissionPaymentRecord
import com.example.data.commission.CommissionRepository
import com.example.data.commission.DirectCoinTransferRecord
import com.example.data.commission.HostMonthlyPerformance
import com.example.data.commission.MonthlyCommissionEngine
import com.example.data.commission.TeamCommissionStatement
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class MonthlyTrendPoint(
    val monthKey: String,
    val eligibleCoins: Long,
    val agencyCommission: Long
)

data class CommissionDashboardKpis(
    val totalAgencies: Int = 0,
    val activeHosts: Int = 0,
    val totalHosts: Int = 0,
    val totalEligibleCoinsThisMonth: Long = 0L,
    val totalAgencyCommission: Long = 0L,
    val totalTeamCommission: Long = 0L,
    val totalPendingCommission: Long = 0L,
    val totalPaidCommission: Long = 0L,
    val tierDistribution: Map<Int, Int> = mapOf(4 to 0, 8 to 0, 12 to 0, 16 to 0, 20 to 0),
    val topAgencies: List<AgencyMonthlyPerformance> = emptyList(),
    val topHosts: List<HostMonthlyPerformance> = emptyList(),
    val monthlyTrends: List<MonthlyTrendPoint> = emptyList()
)

data class CommissionUiState(
    val selectedYear: Int = MonthlyCommissionEngine.currentUtcYearMonth().first,
    val selectedMonth: Int = MonthlyCommissionEngine.currentUtcYearMonth().second,
    val selectedMonthKey: String = MonthlyCommissionEngine.currentUtcYearMonth().let { (y, m) ->
        MonthlyCommissionEngine.getMonthPeriodBounds(y, m, "UTC").monthKey
    },
    val config: AgencyCommissionConfig = AgencyCommissionConfig(),
    val agencyPerformances: List<AgencyMonthlyPerformance> = emptyList(),
    val hostPerformances: List<HostMonthlyPerformance> = emptyList(),
    val agencyStatements: List<AgencyCommissionStatement> = emptyList(),
    val allHistoricalStatements: List<AgencyCommissionStatement> = emptyList(),
    val teamStatements: List<TeamCommissionStatement> = emptyList(),
    val adjustments: List<CommissionAdjustmentRecord> = emptyList(),
    val payments: List<CommissionPaymentRecord> = emptyList(),
    val auditLogs: List<CommissionAuditLog> = emptyList(),
    val directTransfers: List<DirectCoinTransferRecord> = emptyList(),
    val searchQuery: String = "",
    val statusFilter: String = "all", // all | open | pending | approved | paid | reversed
    val tierFilterPercent: Int? = null, // null = all
    val kpis: CommissionDashboardKpis = CommissionDashboardKpis(),
    val isBusy: Boolean = false,
    val feedbackMessage: String? = null,
    val errorMessage: String? = null
)

class CommissionViewModel(
    private val repository: CommissionRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CommissionUiState())
    val uiState: StateFlow<CommissionUiState> = _uiState.asStateFlow()

    private var globalJobs = mutableListOf<Job>()
    private var monthJobs = mutableListOf<Job>()
    private var activeScopeUid: String? = null
    private var isStaffMode: Boolean = false

    fun startObserving(isAdminOrCeo: Boolean, agencyUid: String? = null) {
        val targetScope = if (isAdminOrCeo) "ADMIN_ALL" else (agencyUid ?: "")
        if (activeScopeUid == targetScope && globalJobs.isNotEmpty()) return
        activeScopeUid = targetScope
        isStaffMode = isAdminOrCeo

        globalJobs.forEach { it.cancel() }
        globalJobs.clear()

        val agencyFilter = if (isAdminOrCeo) null else agencyUid

        globalJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repository.observeCommissionConfig().resilient("comm_config") }
                .collect { cfg ->
                    _uiState.update { it.copy(config = cfg) }
                }
        }
        globalJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run {
                repository.observeAgencyStatements(monthKey = null, agencyUidFilter = agencyFilter)
                    .resilient("comm_statements", emptyList())
            }.collect { allStmts ->
                _uiState.update { state ->
                    val currentMonthStmts = allStmts.filter { it.monthKey == state.selectedMonthKey }
                    val next = state.copy(
                        allHistoricalStatements = allStmts,
                        agencyStatements = currentMonthStmts
                    )
                    next.copy(kpis = computeKpis(next))
                }
            }
        }
        globalJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repository.observeCommissionAdjustments().resilient("comm_adj", emptyList()) }
                .collect { list ->
                    val filtered = if (isAdminOrCeo) list else list.filter { it.agencyUid == agencyUid }
                    _uiState.update { it.copy(adjustments = filtered) }
                }
        }
        globalJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repository.observeCommissionPayments().resilient("comm_pay", emptyList()) }
                .collect { list ->
                    val filtered = if (isAdminOrCeo) list else list.filter { it.agencyUid == agencyUid }
                    _uiState.update { it.copy(payments = filtered) }
                }
        }
        if (isAdminOrCeo) {
            globalJobs += viewModelScope.launch {
                com.example.core.ResilientFlow.run { repository.observeCommissionAuditLogs().resilient("comm_audit", emptyList()) }
                    .collect { logs ->
                        _uiState.update { it.copy(auditLogs = logs) }
                    }
            }
        }
        globalJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run {
                repository.observeDirectCoinTransfers(userUid = if (isAdminOrCeo) null else agencyUid)
                    .resilient("comm_transfers", emptyList())
            }.collect { list ->
                _uiState.update { it.copy(directTransfers = list) }
            }
        }

        val current = _uiState.value
        observeMonth(current.selectedYear, current.selectedMonth)
    }

    fun selectMonth(year: Int, month: Int) {
        val period = MonthlyCommissionEngine.getMonthPeriodBounds(year, month, _uiState.value.config.timezoneId)
        _uiState.update { state ->
            val monthStmts = state.allHistoricalStatements.filter { it.monthKey == period.monthKey }
            val next = state.copy(
                selectedYear = period.year,
                selectedMonth = period.month,
                selectedMonthKey = period.monthKey,
                agencyStatements = monthStmts
            )
            next.copy(kpis = computeKpis(next))
        }
        observeMonth(period.year, period.month)
    }

    fun stepMonth(deltaMonths: Int) {
        val state = _uiState.value
        val (nextYear, nextMonth) = MonthlyCommissionEngine.shiftYearMonth(
            state.selectedYear,
            state.selectedMonth,
            deltaMonths
        )
        selectMonth(nextYear, nextMonth)
    }

    private fun observeMonth(year: Int, month: Int) {
        monthJobs.forEach { it.cancel() }
        monthJobs.clear()

        val monthKey = String.format(Locale.US, "%04d-%02d", year, month)
        val agencyFilter = if (isStaffMode) null else activeScopeUid?.takeIf { it.isNotBlank() && it != "ADMIN_ALL" }

        monthJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run {
                repository.observeAgencyMonthlyPerformance(monthKey, agencyFilter)
                    .resilient("comm_agency_perf", emptyList())
            }.collect { list ->
                _uiState.update { state ->
                    val next = state.copy(agencyPerformances = list)
                    next.copy(kpis = computeKpis(next))
                }
            }
        }
        monthJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run {
                repository.observeHostMonthlyPerformance(monthKey, agencyFilter)
                    .resilient("comm_host_perf", emptyList())
            }.collect { list ->
                _uiState.update { state ->
                    val next = state.copy(hostPerformances = list)
                    next.copy(kpis = computeKpis(next))
                }
            }
        }
        monthJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run {
                repository.observeTeamStatements(monthKey)
                    .resilient("comm_team_stmts", emptyList())
            }.collect { list ->
                val scoped = if (isStaffMode) list else list.filter {
                    it.recipientUid == agencyFilter || it.parentUid == agencyFilter
                }
                _uiState.update { state ->
                    val next = state.copy(teamStatements = scoped)
                    next.copy(kpis = computeKpis(next))
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateStatusFilter(status: String) {
        _uiState.update { it.copy(statusFilter = status) }
    }

    fun updateTierFilter(ratePercent: Int?) {
        _uiState.update { it.copy(tierFilterPercent = ratePercent) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(feedbackMessage = null, errorMessage = null) }
    }

    fun syncSelectedMonth(adminName: String) {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            val result = repository.syncAndReconcileMonth(
                year = state.selectedYear,
                month = state.selectedMonth,
                config = state.config,
                adminName = adminName
            )
            result.fold(
                onSuccess = { (agenciesCount, teamCount) ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            feedbackMessage = "Synced ${state.selectedMonthKey}: $agenciesCount agencies & $teamCount team records updated."
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = e.message ?: "Month reconciliation failed.")
                    }
                }
            )
        }
    }

    fun saveCommissionConfig(adminName: String, newConfig: AgencyCommissionConfig, reason: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            repository.saveCommissionConfig(adminName, newConfig, reason).fold(
                onSuccess = { saved ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            config = saved,
                            feedbackMessage = "Commission settings saved (v${saved.version}). Historical closed statements remain untouched."
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update {
                        it.copy(isBusy = false, errorMessage = e.message ?: "Failed to save commission settings.")
                    }
                }
            )
        }
    }

    fun approveStatement(statementId: String, adminName: String, note: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            repository.approveStatement(statementId, adminName, note).fold(
                onSuccess = {
                    _uiState.update { it.copy(isBusy = false, feedbackMessage = "Statement approved and audit logged.") }
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = e.message ?: "Approval failed.") }
                }
            )
        }
    }

    fun markStatementPaid(statementId: String, adminName: String, paymentRef: String, note: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            repository.markStatementPaid(
                statementId = statementId,
                adminName = adminName,
                paymentRefInput = paymentRef,
                idempotencyKey = "final",
                note = note
            ).fold(
                onSuccess = { rec ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            feedbackMessage = "Paid ${rec.amount} commission units (Ref: ${rec.paymentRef})."
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = e.message ?: "Payout failed.") }
                }
            )
        }
    }

    fun adjustOrReverseStatement(
        statementId: String,
        adminName: String,
        deltaAmount: Long,
        isReversal: Boolean,
        reason: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            repository.adjustOrReverseStatement(statementId, adminName, deltaAmount, isReversal, reason).fold(
                onSuccess = { adj ->
                    val label = if (isReversal) "Commission reversed" else "Commission adjusted (${adj.deltaAmount})"
                    _uiState.update { it.copy(isBusy = false, feedbackMessage = "$label — Ref ${adj.transactionRef}") }
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = e.message ?: "Adjustment failed.") }
                }
            )
        }
    }

    fun sendDirectCoins(
        sender: UserProfile,
        receiverUid: String,
        receiverName: String,
        coinsAmount: Long
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, feedbackMessage = null) }
            repository.sendDirectCoinsWithFormula(
                sender = sender,
                receiverUid = receiverUid,
                receiverName = receiverName,
                coinsAmount = coinsAmount,
                timezoneId = _uiState.value.config.timezoneId
            ).fold(
                onSuccess = { rec ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            feedbackMessage = "Sent ${rec.coinsSent} coins -> Receiver gets ${rec.receiverWithdrawalPoints} withdrawal pts (70%), Platform ${rec.platformShareCoins} (30%)."
                        )
                    }
                },
                onFailure = { e ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = e.message ?: "Direct send failed.") }
                }
            )
        }
    }

    fun exportMonthlyCsv(context: Context, statements: List<AgencyCommissionStatement>) {
        val monthKey = _uiState.value.selectedMonthKey
        AgentReportExporter.exportMonthlyAgencyReportCsv(context, monthKey, statements).fold(
            onSuccess = {
                _uiState.update { it.copy(feedbackMessage = "CSV report ready to share for $monthKey.") }
            },
            onFailure = { e ->
                _uiState.update { it.copy(errorMessage = e.message ?: "CSV export failed.") }
            }
        )
    }

    fun exportMonthlyPdf(context: Context, statements: List<AgencyCommissionStatement>) {
        val monthKey = _uiState.value.selectedMonthKey
        AgentReportExporter.exportMonthlyAgencyReportPdf(context, monthKey, statements).fold(
            onSuccess = {
                _uiState.update { it.copy(feedbackMessage = "PDF report ready to share for $monthKey.") }
            },
            onFailure = { e ->
                _uiState.update { it.copy(errorMessage = e.message ?: "PDF export failed.") }
            }
        )
    }

    private fun computeKpis(state: CommissionUiState): CommissionDashboardKpis {
        val perfs = state.agencyPerformances
        val hosts = state.hostPerformances
        val stmts = state.agencyStatements
        val team = state.teamStatements

        val totalAgencies = maxOf(perfs.size, stmts.size)
        val activeHosts = perfs.sumOf { it.activeHostCount }.takeIf { it > 0 } ?: hosts.count { it.active }
        val totalHosts = perfs.sumOf { it.totalHostCount }.takeIf { it > 0 } ?: hosts.size
        val totalEligibleCoins = perfs.sumOf { it.eligibleHostCoins }
            .takeIf { it > 0L } ?: stmts.sumOf { it.totalEligibleCoins }
        val totalAgencyComm = stmts.sumOf { it.netCommission }
            .takeIf { it > 0L } ?: perfs.sumOf { it.netCommission }
        val totalTeamComm = team.sumOf { it.earnedCommission }
        val totalPending = stmts.sumOf { it.pendingAmount }
            .takeIf { it > 0L } ?: perfs.sumOf { it.pendingCommission }
        val totalPaid = stmts.sumOf { it.paidAmount }
            .takeIf { it > 0L } ?: perfs.sumOf { it.paidCommission }

        val dist = linkedMapOf(4 to 0, 8 to 0, 12 to 0, 16 to 0, 20 to 0)
        val ratesSource = if (perfs.isNotEmpty()) perfs.map { it.commissionRatePercent } else stmts.map { it.commissionRatePercent }
        for (rate in ratesSource) {
            dist[rate] = (dist[rate] ?: 0) + 1
        }

        val trends = state.allHistoricalStatements
            .groupBy { it.monthKey }
            .entries
            .sortedBy { it.key }
            .takeLast(6)
            .map { (mk, list) ->
                MonthlyTrendPoint(
                    monthKey = mk,
                    eligibleCoins = list.sumOf { it.totalEligibleCoins },
                    agencyCommission = list.sumOf { it.netCommission }
                )
            }

        return CommissionDashboardKpis(
            totalAgencies = totalAgencies,
            activeHosts = activeHosts,
            totalHosts = totalHosts,
            totalEligibleCoinsThisMonth = totalEligibleCoins,
            totalAgencyCommission = totalAgencyComm,
            totalTeamCommission = totalTeamComm,
            totalPendingCommission = totalPending,
            totalPaidCommission = totalPaid,
            tierDistribution = dist,
            topAgencies = perfs.sortedByDescending { it.eligibleHostCoins }.take(5),
            topHosts = hosts.sortedByDescending { it.eligibleCoins }.take(5),
            monthlyTrends = trends
        )
    }
}

class CommissionViewModelFactory(
    private val repository: CommissionRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CommissionViewModel::class.java)) {
            return CommissionViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

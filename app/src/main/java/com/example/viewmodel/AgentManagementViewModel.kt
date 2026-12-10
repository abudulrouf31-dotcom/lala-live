package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.UserProfile
import com.example.data.agent.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class AgentManagementViewModel(
    application: Application,
    val uid: String
) : AndroidViewModel(application) {

    private val repo = AgentManagementRepository(application)
    private val v2Repo = AgentV2Repository(application)
    val isCeo: Boolean get() = repo.isCurrentUserCeo()

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _selectedTimeframe = MutableStateFlow(AgentTimeframeFilter.LAST_30_DAYS)
    val selectedTimeframe: StateFlow<AgentTimeframeFilter> = _selectedTimeframe.asStateFlow()

    private val _activeTicketId = MutableStateFlow("")

    // --- V1 STREAMS (PRESERVED 100%, CRASH-PROOFED) ---
    val myAgentWallet: StateFlow<AgentWallet?> = com.example.core.ResilientFlow.run {
        repo.observeMyAgentWallet(uid).resilient("agt_wallet", null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val mySubAgencies: StateFlow<List<AgentProfile>> = com.example.core.ResilientFlow.run {
        repo.observeSubAgencies(uid).resilient("agt_subs", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myDirectHosts: StateFlow<List<HostRecord>> = com.example.core.ResilientFlow.run {
        repo.observeManagedHostsForAgency(uid).resilient("agt_hosts", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myCommissionLedger: StateFlow<List<AgentCommissionLedgerEntry>> = com.example.core.ResilientFlow.run {
        repo.observeCommissionLedger(uid, allForCeo = false).resilient("agt_ledger", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myAgentWithdrawals: StateFlow<List<AgentWithdrawalRequest>> = com.example.core.ResilientFlow.run {
        repo.observeAgentWithdrawals(uid, allForCeo = false).resilient("agt_wd", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myAgencyTransferRequests: StateFlow<List<AgencyTransferRequest>> = com.example.core.ResilientFlow.run {
        repo.observeAgencyTransferRequests(uid, allForCeo = false).resilient("agt_tr", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myAgencyRemovalRequests: StateFlow<List<AgencyRemovalRequest>> = com.example.core.ResilientFlow.run {
        repo.observeAgencyRemovalRequests(uid, allForCeo = false).resilient("agt_rm", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myHostTransferRequests: StateFlow<List<HostTransferRequest>> = com.example.core.ResilientFlow.run {
        repo.observeHostTransferRequests(uid, allForCeo = false).resilient("agt_htr", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myHostRemovalRequests: StateFlow<List<HostRemovalRequest>> = com.example.core.ResilientFlow.run {
        repo.observeHostRemovalRequests(uid, allForCeo = false).resilient("agt_hrm", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // --- V2 AGENT-SCOPED STREAMS ---
    val rankConfig: StateFlow<AgentRankConfig> = com.example.core.ResilientFlow.run {
        v2Repo.observeRankConfig().resilient("agt_rank_cfg", AgentRankConfig())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AgentRankConfig())

    val myMonthlyTarget: StateFlow<AgencyMonthlyTarget?> = com.example.core.ResilientFlow.run {
        v2Repo.observeMonthlyTarget(uid).resilient("agt_target", null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val myTeamMembers: StateFlow<List<AgentTeamMember>> = com.example.core.ResilientFlow.run {
        v2Repo.observeTeamMembers(uid, allForCeo = false).resilient("agt_team", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myTeamAssignment: StateFlow<AgentTeamMember?> = com.example.core.ResilientFlow.run {
        v2Repo.observeMyTeamAssignment(uid).resilient("agt_assign", null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val mySmartNotifications: StateFlow<List<AgentNotification>> = com.example.core.ResilientFlow.run {
        v2Repo.observeAgentNotifications(uid, forCeo = false).resilient("agt_notifs", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val mySupportTickets: StateFlow<List<AgentSupportTicket>> = com.example.core.ResilientFlow.run {
        v2Repo.observeSupportTickets(uid, allForCeo = false).resilient("agt_tickets", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeTicketReplies: StateFlow<List<AgentSupportReply>> = _activeTicketId
        .flatMapLatest { tid ->
            com.example.core.ResilientFlow.run {
                v2Repo.observeTicketReplies(tid, includeInternalForCeo = isCeo).resilient("agt_replies", emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // --- CEO-SCOPED GLOBAL STREAMS (EMPTY FOR NON-CEO) ---
    val allAgentWallets: StateFlow<List<AgentWallet>> = if (isCeo) {
        com.example.core.ResilientFlow.run { repo.observeAllAgentWallets().resilient("ceo_agt_wallets", emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val allCommissionLedger: StateFlow<List<AgentCommissionLedgerEntry>> = if (isCeo) {
        com.example.core.ResilientFlow.run { repo.observeCommissionLedger(null, allForCeo = true).resilient("ceo_agt_ledger", emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val allAgentWithdrawals: StateFlow<List<AgentWithdrawalRequest>> = if (isCeo) {
        com.example.core.ResilientFlow.run { repo.observeAgentWithdrawals(uid, allForCeo = true).resilient("ceo_agt_wd", emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val allAgencyTransferRequests: StateFlow<List<AgencyTransferRequest>> = if (isCeo) {
        com.example.core.ResilientFlow.run { repo.observeAgencyTransferRequests(uid, allForCeo = true).resilient("ceo_agt_tr", emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val allAgencyRemovalRequests: StateFlow<List<AgencyRemovalRequest>> = if (isCeo) {
        com.example.core.ResilientFlow.run { repo.observeAgencyRemovalRequests(uid, allForCeo = true).resilient("ceo_agt_rm", emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val allHostTransferRequests: StateFlow<List<HostTransferRequest>> = if (isCeo) {
        com.example.core.ResilientFlow.run { repo.observeHostTransferRequests(uid, allForCeo = true).resilient("ceo_agt_htr", emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val allHostRemovalRequests: StateFlow<List<HostRemovalRequest>> = if (isCeo) {
        com.example.core.ResilientFlow.run { repo.observeHostRemovalRequests(uid, allForCeo = true).resilient("ceo_agt_hrm", emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val allMonthlyTargets: StateFlow<List<AgencyMonthlyTarget>> = if (isCeo) {
        com.example.core.ResilientFlow.run { v2Repo.observeAllMonthlyTargets().resilient("ceo_agt_targets", emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val allTeamMembers: StateFlow<List<AgentTeamMember>> = if (isCeo) {
        com.example.core.ResilientFlow.run { v2Repo.observeTeamMembers(null, allForCeo = true).resilient("ceo_agt_team", emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val ceoSmartNotifications: StateFlow<List<AgentNotification>> = if (isCeo) {
        com.example.core.ResilientFlow.run { v2Repo.observeAgentNotifications(uid, forCeo = true).resilient("ceo_agt_notifs", emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val fraudAlerts: StateFlow<List<FraudAlert>> = if (isCeo) {
        com.example.core.ResilientFlow.run { v2Repo.observeFraudAlerts().resilient("ceo_fraud", emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val allSupportTickets: StateFlow<List<AgentSupportTicket>> = if (isCeo) {
        com.example.core.ResilientFlow.run { v2Repo.observeSupportTickets(null, allForCeo = true).resilient("ceo_tickets", emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val structuredCeoAuditLogs: StateFlow<List<CeoStructuredAuditLog>> = if (isCeo) {
        com.example.core.ResilientFlow.run { v2Repo.observeStructuredCeoAuditLogs().resilient("ceo_audit", emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val analyticsSummary: StateFlow<AgentAnalyticsSummary> = combine(
        _selectedTimeframe,
        myCommissionLedger,
        myAgentWallet,
        myDirectHosts
    ) { timeframe, ledger, wallet, hosts ->
        AgentHierarchyAndCommissionEngine.computeAnalytics(
            timeframe = timeframe,
            nowMillis = System.currentTimeMillis(),
            ledger = ledger,
            wallet = wallet,
            managedHosts = hosts
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AgentHierarchyAndCommissionEngine.computeAnalytics(
            timeframe = AgentTimeframeFilter.LAST_30_DAYS,
            nowMillis = System.currentTimeMillis(),
            ledger = emptyList(),
            wallet = null,
            managedHosts = emptyList()
        )
    )

    val liveFraudCandidates: StateFlow<List<FraudAlert>> = combine(
        allCommissionLedger,
        allAgentWithdrawals,
        allAgencyTransferRequests,
        allAgentWallets
    ) { ledger, withdrawals, transfers, wallets ->
        if (!isCeo) emptyList() else AgentV2IntelligenceEngine.detectFraudCandidates(
            ledger = ledger,
            withdrawals = withdrawals,
            transfers = transfers,
            walletsByUid = wallets.associateBy { it.agentUid }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectTimeframe(filter: AgentTimeframeFilter) {
        _selectedTimeframe.value = filter
    }

    fun selectSupportTicketForReplies(ticketId: String) {
        _activeTicketId.value = ticketId
    }

    private fun launchGuarded(successMessage: String, block: suspend () -> Result<Any>) {
        viewModelScope.launch {
            _busy.value = true
            try {
                val res = block()
                res.onSuccess {
                    _snackbar.tryEmit(successMessage)
                }.onFailure { err ->
                    _snackbar.tryEmit(err.message ?: "Operation failed")
                }
            } finally {
                _busy.value = false
            }
        }
    }

    // --- V1 CEO ACTIONS (WITH V2 SMART NOTIFICATIONS & STRUCTURED AUDIT) ---

    fun ceoCreateOrPromoteAgent(
        targetUser: UserProfile,
        agencyName: String,
        country: String,
        commissionRate: Int,
        agentLevel: String,
        canCreateSubAgency: Boolean,
        canManageSubAgencies: Boolean,
        canTransferAgencies: Boolean,
        canApproveHostRequests: Boolean,
        existingAgencies: List<AgentProfile>
    ) {
        launchGuarded("Agent $agencyName activated at $commissionRate%") {
            repo.ceoCreateOrPromoteAgent(
                targetUser = targetUser,
                agencyName = agencyName,
                country = country,
                commissionRate = commissionRate,
                agentLevel = agentLevel,
                canCreateSubAgency = canCreateSubAgency,
                canManageSubAgencies = canManageSubAgencies,
                canTransferAgencies = canTransferAgencies,
                canApproveHostRequests = canApproveHostRequests,
                existingAgencies = existingAgencies
            ).also { res ->
                if (res.isSuccess) {
                    v2Repo.sendAgentSmartNotification(
                        recipientUid = targetUser.userId,
                        recipientRole = "agent",
                        category = "new_agency",
                        title = "Agent Privileges Activated",
                        body = "CEO activated $agencyName ($commissionRate%, Sub-Agency Create=${if (canCreateSubAgency) "ON" else "OFF"}).",
                        referenceId = targetUser.userId,
                        severity = "success"
                    )
                    v2Repo.writeStructuredCeoAudit(
                        actionType = "ceo_agent_activated",
                        targetUid = targetUser.userId,
                        agencyId = res.getOrNull()?.agencyIdCode ?: targetUser.userId,
                        previousValue = "standard_user",
                        newValue = "Agent $agencyName @ $commissionRate% (canCreateSub=$canCreateSubAgency)",
                        reason = "CEO promoted/activated Agent"
                    )
                }
            }
        }
    }

    fun ceoUpdateAgentPermissions(
        agentUid: String,
        agencyName: String,
        commissionRate: Int,
        agentLevel: String,
        agentPrivilegeActive: Boolean,
        agentPrivilegeStatus: String,
        canCreateSubAgency: Boolean,
        canManageSubAgencies: Boolean,
        canTransferAgencies: Boolean,
        canApproveHostRequests: Boolean
    ) {
        launchGuarded("Updated Agent permissions for $agencyName") {
            repo.ceoUpdateAgentPermissions(
                agentUid = agentUid,
                agencyName = agencyName,
                commissionRate = commissionRate,
                agentLevel = agentLevel,
                agentPrivilegeActive = agentPrivilegeActive,
                agentPrivilegeStatus = agentPrivilegeStatus,
                canCreateSubAgency = canCreateSubAgency,
                canManageSubAgencies = canManageSubAgencies,
                canTransferAgencies = canTransferAgencies,
                canApproveHostRequests = canApproveHostRequests
            ).also { res ->
                if (res.isSuccess) {
                    v2Repo.sendAgentSmartNotification(
                        recipientUid = agentUid,
                        recipientRole = "agent",
                        category = if (agentPrivilegeStatus == "suspended") "security_alert" else "permissions_update",
                        title = "Agent Status: ${agentPrivilegeStatus.uppercase()}",
                        body = "CEO updated $agencyName to $commissionRate% (Rank $agentLevel, Sub-Agency=${if (canCreateSubAgency) "ON" else "OFF"}).",
                        referenceId = agentUid,
                        severity = if (agentPrivilegeStatus == "suspended") "warning" else "info"
                    )
                    v2Repo.writeStructuredCeoAudit(
                        actionType = "ceo_agent_permissions_updated",
                        targetUid = agentUid,
                        agencyId = agentUid,
                        previousValue = "previous_agent_config",
                        newValue = "status=$agentPrivilegeStatus, rate=$commissionRate%, rank=$agentLevel, subCreate=$canCreateSubAgency",
                        reason = "CEO permission update"
                    )
                }
            }
        }
    }

    fun ceoRemoveAgent(agent: AgentProfile, reassignToAgent: AgentProfile?, reason: String) {
        launchGuarded("Agent removed; child agencies & financial history preserved") {
            repo.ceoRemoveAgentPreserveChildren(agent, reassignToAgent, reason).also { res ->
                if (res.isSuccess) {
                    v2Repo.writeStructuredCeoAudit(
                        actionType = "ceo_agent_removed",
                        targetUid = agent.agentUid,
                        agencyId = agent.agencyIdCode ?: agent.agentUid,
                        previousValue = agent.agentPrivilegeStatus,
                        newValue = "removed (children -> ${reassignToAgent?.agencyName ?: "Direct CEO"})",
                        reason = reason
                    )
                }
            }
        }
    }

    fun ceoTransferAgency(agency: AgentProfile, targetParentAgent: AgentProfile?, allAgencies: List<AgentProfile>, reason: String) {
        launchGuarded("Agency ${agency.agencyName} transferred successfully") {
            repo.ceoTransferAgency(agency, targetParentAgent, allAgencies, reason).also { res ->
                if (res.isSuccess) {
                    v2Repo.sendAgentSmartNotification(
                        recipientUid = agency.agentUid,
                        recipientRole = "agent",
                        category = "agency_transfer",
                        title = "Agency Reassigned by CEO",
                        body = "${agency.agencyName} is now managed under ${targetParentAgent?.agencyName ?: "Direct CEO"}.",
                        referenceId = agency.agentUid,
                        severity = "info"
                    )
                    v2Repo.writeStructuredCeoAudit(
                        actionType = "ceo_agency_transferred",
                        targetUid = agency.agentUid,
                        agencyId = agency.agencyIdCode ?: agency.agentUid,
                        previousValue = agency.parentAgencyName ?: "Direct CEO",
                        newValue = targetParentAgent?.agencyName ?: "Direct CEO",
                        reason = reason
                    )
                }
            }
        }
    }

    fun ceoReviewAgencyTransfer(request: AgencyTransferRequest, approve: Boolean, note: String, allAgencies: List<AgentProfile>) {
        launchGuarded(if (approve) "Agency transfer approved" else "Agency transfer rejected") {
            repo.ceoReviewAgencyTransferRequest(request, approve, note, allAgencies).also { res ->
                if (res.isSuccess) {
                    v2Repo.writeStructuredCeoAudit(
                        actionType = "ceo_agency_transfer_review",
                        targetUid = request.agencyUid,
                        agencyId = request.agencyUid,
                        previousValue = request.status,
                        newValue = if (approve) "approved" else "rejected",
                        reason = note.ifBlank { request.reason }
                    )
                }
            }
        }
    }

    fun ceoReviewAgencyRemoval(request: AgencyRemovalRequest, approve: Boolean, reassignToAgent: AgentProfile?, note: String, allAgencies: List<AgentProfile>) {
        launchGuarded(if (approve) "Agency removal approved by CEO" else "Agency removal rejected by CEO") {
            repo.ceoReviewAgencyRemovalRequest(request, approve, reassignToAgent, note, allAgencies).also { res ->
                if (res.isSuccess) {
                    v2Repo.writeStructuredCeoAudit(
                        actionType = "ceo_agency_removal_final",
                        targetUid = request.agencyUid,
                        agencyId = request.agencyUid,
                        previousValue = request.status,
                        newValue = if (approve) "approved" else "rejected_by_ceo",
                        reason = note.ifBlank { request.reason }
                    )
                }
            }
        }
    }

    fun ceoReviewHostTransfer(request: HostTransferRequest, approve: Boolean, note: String) {
        launchGuarded(if (approve) "Host transfer approved" else "Host transfer rejected") {
            repo.ceoReviewHostTransferRequest(request, approve, note)
        }
    }

    fun ceoReviewHostRemoval(request: HostRemovalRequest, approve: Boolean, note: String) {
        launchGuarded(if (approve) "Host removal approved by CEO" else "Host removal rejected by CEO") {
            repo.ceoReviewHostRemovalRequest(request, approve, note)
        }
    }

    fun ceoReviewAgentWithdrawal(withdrawal: AgentWithdrawalRequest, approveAndPay: Boolean, note: String) {
        launchGuarded(if (approveAndPay) "Agent withdrawal marked Paid" else "Agent withdrawal rejected & refunded") {
            repo.ceoReviewAgentWithdrawal(withdrawal, approveAndPay, note).also { res ->
                if (res.isSuccess) {
                    v2Repo.sendAgentSmartNotification(
                        recipientUid = withdrawal.agentUid,
                        recipientRole = "agent",
                        category = if (approveAndPay) "withdrawal_approved" else "withdrawal_rejected",
                        title = "Withdrawal ${if (approveAndPay) "Paid" else "Rejected"}",
                        body = "${withdrawal.amountCoins} coins (${withdrawal.payoutMethod}): ${if (approveAndPay) "Approved & Paid" else "Rejected and refunded"}.",
                        referenceId = withdrawal.id,
                        severity = if (approveAndPay) "success" else "warning"
                    )
                    v2Repo.writeStructuredCeoAudit(
                        actionType = "ceo_agent_withdrawal_review",
                        targetUid = withdrawal.agentUid,
                        agencyId = withdrawal.agentUid,
                        previousValue = withdrawal.status,
                        newValue = if (approveAndPay) "paid" else "rejected",
                        reason = note.ifBlank { "Withdrawal ${withdrawal.amountCoins} coins" }
                    )
                }
            }
        }
    }

    fun ceoAdjustAgentWallet(agent: AgentProfile, amountCoins: Long, addCoins: Boolean, mandatoryReason: String) {
        launchGuarded("Agent wallet adjusted & audit logged") {
            repo.ceoAdjustAgentWallet(agent, amountCoins, addCoins, mandatoryReason).also { res ->
                if (res.isSuccess) {
                    v2Repo.sendAgentSmartNotification(
                        recipientUid = agent.agentUid,
                        recipientRole = "agent",
                        category = "commission_credit",
                        title = "Agent Wallet Adjusted by CEO",
                        body = "${if (addCoins) "+" else "-"}$amountCoins coins — $mandatoryReason",
                        referenceId = agent.agentUid,
                        severity = if (addCoins) "success" else "warning"
                    )
                    v2Repo.writeStructuredCeoAudit(
                        actionType = "ceo_agent_wallet_adjust",
                        targetUid = agent.agentUid,
                        agencyId = agent.agencyIdCode ?: agent.agentUid,
                        previousValue = "wallet_pre_adjustment",
                        newValue = "${if (addCoins) "+" else "-"}$amountCoins coins",
                        reason = mandatoryReason
                    )
                }
            }
        }
    }

    // --- V2 CEO ACTIONS ---

    fun ceoSaveRankConfig(rules: List<AgentRankRule>, reason: String) {
        launchGuarded("Agent S–F ranking rules saved") {
            v2Repo.ceoSaveRankConfig(rules, reason)
        }
    }

    fun ceoAssignMonthlyTarget(
        agency: AgentProfile,
        monthlyGiftingTargetCoins: Long,
        activeHostsTarget: Int,
        newHostsTarget: Int,
        validHostsTarget: Int,
        growthTargetPercent: Int,
        reason: String
    ) {
        launchGuarded("Monthly target assigned to ${agency.agencyName}") {
            v2Repo.ceoAssignMonthlyTarget(
                agency = agency,
                monthlyGiftingTargetCoins = monthlyGiftingTargetCoins,
                activeHostsTarget = activeHostsTarget,
                newHostsTarget = newHostsTarget,
                validHostsTarget = validHostsTarget,
                growthTargetPercent = growthTargetPercent,
                reason = reason
            )
        }
    }

    fun ceoAssignAgentTeamMember(
        agent: AgentProfile,
        user: UserProfile,
        role: AgentTeamRole,
        canManageHosts: Boolean,
        canManageRecruitment: Boolean,
        canViewFinance: Boolean,
        canViewSubAgencies: Boolean,
        canOpenDisputes: Boolean,
        active: Boolean,
        reason: String
    ) {
        launchGuarded("Assigned ${user.displayName} as ${role.label}") {
            v2Repo.ceoAssignAgentTeamMember(
                agent = agent,
                user = user,
                role = role,
                canManageHosts = canManageHosts,
                canManageRecruitment = canManageRecruitment,
                canViewFinance = canViewFinance,
                canViewSubAgencies = canViewSubAgencies,
                canOpenDisputes = canOpenDisputes,
                active = active,
                reason = reason
            )
        }
    }

    fun ceoPublishFraudAlert(alert: FraudAlert) {
        launchGuarded("Fraud alert logged for CEO investigation") {
            v2Repo.ceoPublishFraudAlert(alert)
        }
    }

    fun ceoUpdateFraudInvestigation(alert: FraudAlert, newStatus: String, ceoNote: String) {
        launchGuarded("Fraud alert status updated to ${newStatus.uppercase()}") {
            v2Repo.ceoUpdateFraudInvestigation(alert, newStatus, ceoNote)
        }
    }

    fun ceoUpdateSupportTicket(
        ticket: AgentSupportTicket,
        newStatus: String,
        assignedStaffUid: String?,
        assignedStaffName: String?,
        internalNotes: String
    ) {
        launchGuarded("Ticket ${ticket.ticketNumber} updated to ${newStatus.replace("_", " ").uppercase()}") {
            v2Repo.ceoUpdateSupportTicket(ticket, newStatus, assignedStaffUid, assignedStaffName, internalNotes)
        }
    }

    fun ceoBulkAssignAgencies(
        selectedAgencies: List<AgentProfile>,
        targetParentAgent: AgentProfile?,
        allAgencies: List<AgentProfile>,
        reason: String
    ) {
        launchGuarded("Bulk assigned ${selectedAgencies.size} agencies") {
            v2Repo.ceoBulkAssignAgencies(selectedAgencies, targetParentAgent, allAgencies, reason)
        }
    }

    fun ceoBulkReassignHosts(
        selectedHosts: List<HostRecord>,
        targetAgency: AgentProfile,
        reason: String
    ) {
        launchGuarded("Bulk reassigned ${selectedHosts.size} hosts to ${targetAgency.agencyName}") {
            v2Repo.ceoBulkReassignHosts(selectedHosts, targetAgency, reason)
        }
    }

    // --- V1 + V2 AGENT ACTIONS ---

    fun agentCreateSubAgency(
        parentAgent: AgentProfile,
        ownerUid: String,
        ownerName: String,
        ownerLalaId: String,
        agencyName: String,
        country: String,
        childCommissionRate: Int,
        existingAgencies: List<AgentProfile>
    ) {
        launchGuarded("Sub-agency $agencyName created under ${parentAgent.agencyName}") {
            repo.agentCreateSubAgency(
                parentAgent = parentAgent,
                ownerUid = ownerUid,
                ownerName = ownerName,
                ownerLalaId = ownerLalaId,
                agencyName = agencyName,
                country = country,
                childCommissionRate = childCommissionRate,
                existingAgencies = existingAgencies
            ).also { res ->
                if (res.isSuccess) {
                    v2Repo.sendAgentSmartNotification(
                        recipientUid = ownerUid,
                        recipientRole = "agent",
                        category = "new_agency",
                        title = "Sub-Agency Registered: $agencyName",
                        body = "Created under ${parentAgent.agencyName} at $childCommissionRate% commission.",
                        referenceId = ownerUid,
                        severity = "success"
                    )
                    v2Repo.sendAgentSmartNotification(
                        recipientUid = "ceo_broadcast",
                        recipientRole = "ceo",
                        category = "new_agency",
                        title = "Sub-Agency Created: $agencyName",
                        body = "${parentAgent.agencyName} registered sub-agency $agencyName ($childCommissionRate%).",
                        referenceId = ownerUid,
                        severity = "info"
                    )
                }
            }
        }
    }

    fun agentToggleSubAgencyEnabled(parentAgent: AgentProfile, childAgency: AgentProfile, enabled: Boolean) {
        launchGuarded("${childAgency.agencyName} ${if (enabled) "activated" else "paused"}") {
            repo.agentToggleSubAgencyEnabled(parentAgent, childAgency, enabled)
        }
    }

    fun agentRequestAgencyTransfer(
        parentAgent: AgentProfile,
        childAgency: AgentProfile,
        toAgentUid: String?,
        toAgentName: String?,
        reason: String,
        allAgencies: List<AgentProfile>
    ) {
        launchGuarded("Agency transfer request submitted for CEO approval") {
            repo.agentSubmitAgencyTransferRequest(parentAgent, childAgency, toAgentUid, toAgentName, reason, allAgencies).also { res ->
                if (res.isSuccess) {
                    v2Repo.sendAgentSmartNotification(
                        recipientUid = "ceo_broadcast",
                        recipientRole = "ceo",
                        category = "agency_transfer",
                        title = "Pending Agency Transfer",
                        body = "${parentAgent.agencyName} requested transfer of ${childAgency.agencyName} -> ${toAgentName ?: "Direct CEO"}.",
                        referenceId = childAgency.agentUid,
                        severity = "warning"
                    )
                }
            }
        }
    }

    fun agentReviewAgencyRemoval(request: AgencyRemovalRequest, accept: Boolean, note: String) {
        launchGuarded(if (accept) "Removal accepted — forwarded to CEO for final approval" else "Agency removal request rejected") {
            repo.agentReviewAgencyRemovalRequest(request, accept, note).also { res ->
                if (res.isSuccess && accept) {
                    v2Repo.sendAgentSmartNotification(
                        recipientUid = "ceo_broadcast",
                        recipientRole = "ceo",
                        category = "agency_removal",
                        title = "Agency Removal Awaiting CEO Approval",
                        body = "${request.agencyName} removal cleared Stage 1 by ${request.currentAgentName}.",
                        referenceId = request.id,
                        severity = "warning"
                    )
                }
            }
        }
    }

    fun agentSubmitAgencyRemovalToCeo(parentAgent: AgentProfile, childAgency: AgentProfile, reason: String) {
        launchGuarded("Removal request sent to CEO for final approval") {
            repo.agentSubmitAgencyRemovalToCeo(parentAgent, childAgency, reason)
        }
    }

    fun agentSubmitHostTransfer(host: HostRecord, toAgency: AgentProfile, requesterName: String, reason: String) {
        launchGuarded("Host transfer submitted for CEO approval") {
            repo.agentSubmitHostTransferRequest(host, toAgency, requesterName, reason)
        }
    }

    fun agentReviewHostRemoval(request: HostRemovalRequest, accept: Boolean, note: String) {
        launchGuarded(
            if (accept) "Host quit approved — ${request.hostName} released from agency"
            else "Host quit request declined"
        ) {
            repo.agentReviewHostRemovalRequest(request, accept, note)
        }
    }

    fun agentSubmitWithdrawal(agent: AgentProfile, amountCoins: Long, payoutMethod: String, accountHint: String) {
        launchGuarded("Agent withdrawal request submitted for $amountCoins coins") {
            repo.agentSubmitWithdrawal(agent, amountCoins, payoutMethod, accountHint).also { res ->
                if (res.isSuccess) {
                    v2Repo.sendAgentSmartNotification(
                        recipientUid = "ceo_broadcast",
                        recipientRole = "ceo",
                        category = "withdrawal_request",
                        title = "Agent Withdrawal Request",
                        body = "${agent.agencyName} requested $amountCoins coins via $payoutMethod.",
                        referenceId = agent.agentUid,
                        severity = if (amountCoins >= 500_000L) "warning" else "info"
                    )
                }
            }
        }
    }

    fun markNotificationRead(notifId: String) {
        viewModelScope.launch { v2Repo.markNotificationRead(notifId) }
    }

    fun markAllNotificationsRead(list: List<AgentNotification>) {
        launchGuarded("All notifications marked read") {
            v2Repo.markAllNotificationsRead(list)
        }
    }

    fun createSupportTicket(
        agent: AgentProfile,
        category: String,
        transactionRef: String,
        subject: String,
        description: String,
        screenshotUrl: String
    ) {
        launchGuarded("Support ticket opened and sent to CEO Support") {
            v2Repo.createSupportTicket(agent, category, transactionRef, subject, description, screenshotUrl)
        }
    }

    fun replyToSupportTicket(ticket: AgentSupportTicket, senderName: String, text: String, internalOnly: Boolean = false) {
        launchGuarded(if (internalOnly) "Internal CEO note saved" else "Reply sent") {
            v2Repo.replyToSupportTicket(ticket, senderName, text, internalOnly)
        }
    }

    // --- AGENCY OWNER & HOST ACTIONS ---

    fun agencyOwnerRequestRemoval(myAgency: AgentProfile, reason: String) {
        launchGuarded("Agency removal request submitted to your assigned Agent") {
            repo.agencyOwnerSubmitRemovalRequest(myAgency, reason)
        }
    }

    fun hostRequestRemoval(hostRecord: HostRecord, reason: String) {
        launchGuarded("Quit agency request sent to your Agency Owner") {
            repo.hostSubmitRemovalRequest(hostRecord, reason)
        }
    }

    fun hostRequestQuitAgency(me: UserProfile, reason: String) {
        launchGuarded("Quit agency request sent to your Agency Owner") {
            repo.hostSubmitQuitAgencyRequest(me, reason)
        }
    }

    companion object {
        fun factory(application: Application, uid: String): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AgentManagementViewModel(application, uid) as T
                }
            }
    }
}

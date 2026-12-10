package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.ResilientFlow.resilient
import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.PublicProfile
import com.example.data.UserProfile
import com.example.data.agent.AgencyBadgeRecord
import com.example.data.agent.AgencyCenterEngine
import com.example.data.agent.AgencyCenterRepository
import com.example.data.agent.AgencyReviewMode
import com.example.data.agent.HostInviteRecord
import com.example.data.agent.SubAgentVerificationCodeRecord
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel powering the upgraded LALA LIVE Agency Center, Host Invitations, Agency Badges,
 * Referral Attributions, Review Modes, CEO Open Agency, and Sub-Agent Inbox OTP Registration.
 */
class AgencyCenterViewModel(
    application: Application,
    private val uid: String,
    private val isCeo: Boolean
) : AndroidViewModel(application) {

    private val repo = AgencyCenterRepository(application)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    // Sub-Agent Link + User ID + Inbox Verification Code (OTP) flow state
    private val _subAgentSponsor = MutableStateFlow<AgentProfile?>(null)
    val subAgentSponsor: StateFlow<AgentProfile?> = _subAgentSponsor.asStateFlow()

    private val _subAgentTargetUser = MutableStateFlow<PublicProfile?>(null)
    val subAgentTargetUser: StateFlow<PublicProfile?> = _subAgentTargetUser.asStateFlow()

    private val _subAgentCodeRecord = MutableStateFlow<SubAgentVerificationCodeRecord?>(null)
    val subAgentCodeRecord: StateFlow<SubAgentVerificationCodeRecord?> = _subAgentCodeRecord.asStateFlow()

    private val _subAgentBusy = MutableStateFlow(false)
    val subAgentBusy: StateFlow<Boolean> = _subAgentBusy.asStateFlow()

    private val _subAgentStatusMessage = MutableStateFlow<String?>(null)
    val subAgentStatusMessage: StateFlow<String?> = _subAgentStatusMessage.asStateFlow()

    private val _subAgentError = MutableStateFlow<String?>(null)
    val subAgentError: StateFlow<String?> = _subAgentError.asStateFlow()

    val myAgencyBadge: StateFlow<AgencyBadgeRecord?> = repo.observeMyAgencyBadge(uid)
        .resilient("my_agency_badge", null)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val approvedAgencyBadges: StateFlow<List<AgencyBadgeRecord>> = repo.observeApprovedAgencyBadges()
        .resilient("approved_agency_badges", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allAgencyBadgesForCeo: StateFlow<List<AgencyBadgeRecord>> = if (isCeo) {
        repo.observeAllAgencyBadgesForCeo()
            .resilient("ceo_agency_badges", emptyList())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val agencyHostInvites: StateFlow<List<HostInviteRecord>> = repo.observeAgencyHostInvites(uid)
        .resilient("agency_host_invites", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val incomingHostInvitesForMe: StateFlow<List<HostInviteRecord>> = repo.observeIncomingHostInvitesForMe(uid)
        .resilient("my_incoming_host_invites", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allRankingHosts: StateFlow<List<HostRecord>> = repo.observeAllActiveHostsForRanking()
        .resilient("all_ranking_hosts", emptyList())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allAgenciesForCeo: StateFlow<List<AgentProfile>> = if (isCeo) {
        repo.observeAllAgenciesForCeo()
            .resilient("ceo_all_agencies", emptyList())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val allHostViolationsForCeo: StateFlow<List<com.example.data.policy.HostViolationRecord>> = if (isCeo) {
        repo.observeAllHostViolationsForCeo()
            .resilient("ceo_all_host_violations", emptyList())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    val allHostInvitesForCeo: StateFlow<List<HostInviteRecord>> = if (isCeo) {
        repo.observeAllHostInvitesForCeo()
            .resilient("ceo_all_host_invites", emptyList())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } else MutableStateFlow(emptyList())

    private fun runAction(successMsg: String, block: suspend () -> Result<Any>) {
        viewModelScope.launch {
            _busy.value = true
            try {
                block().onSuccess {
                    _events.tryEmit(successMsg)
                }.onFailure { err ->
                    _events.tryEmit(err.message ?: "Action failed")
                }
            } finally {
                _busy.value = false
            }
        }
    }

    fun submitBadge(
        agency: AgentProfile,
        badgeText: String,
        current30dIncome: Long,
        minIncomeRequired: Long = AgencyCenterEngine.DEFAULT_BADGE_MIN_30D_INCOME,
        badgeColorHex: String = "#D99B26"
    ) {
        runAction("Agency badge submitted for CEO/Admin review!") {
            repo.submitAgencyBadgeRequest(agency, badgeText, current30dIncome, minIncomeRequired, badgeColorHex)
        }
    }

    fun ceoReviewBadge(agencyUid: String, approve: Boolean, note: String) {
        runAction(if (approve) "Agency badge approved!" else "Agency badge rejected.") {
            repo.ceoReviewAgencyBadge(agencyUid, approve, note)
        }
    }

    fun ceoOpenAgencyForUser(
        targetUser: UserProfile,
        agencyName: String,
        country: String,
        commissionRate: Int,
        actorName: String,
        onSuccess: (AgentProfile) -> Unit = {}
    ) {
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.ceoOpenAgencyForUser(targetUser, agencyName, country, commissionRate, actorName)
                    .onSuccess { created ->
                        _events.tryEmit(
                            "Agency \"${created.agencyName}\" opened! Agency Code: ${created.inviteCode} • Agent option unlocked."
                        )
                        onSuccess(created)
                    }
                    .onFailure { err ->
                        _events.tryEmit(err.message ?: "Failed to open agency.")
                    }
            } finally {
                _busy.value = false
            }
        }
    }

    fun ceoUpdateAgency(agency: AgentProfile, status: String, commissionRate: Int, reviewMode: AgencyReviewMode? = null) {
        runAction("Agency ${agency.agencyName} updated → ${status.uppercase()} (${commissionRate.coerceIn(4, 20)}%).") {
            repo.ceoUpdateAgencyStatusAndRate(agency, status, commissionRate, reviewMode)
        }
    }

    fun ceoSaveCommissionTiers(
        currentPolicy: com.example.data.policy.PlatformPolicyConfig,
        tierPercents: List<Int>,
        actorName: String
    ) {
        runAction("Agency L1–L5 commission tiers published live!") {
            repo.ceoSaveAgencyCommissionTiers(currentPolicy, tierPercents, actorName)
        }
    }

    fun ceoIssueHostViolation(
        host: HostRecord,
        severity: String,
        reason: String,
        evidenceUrl: String,
        banDurationHours: Int,
        permanentBan: Boolean,
        actorName: String
    ) {
        runAction("Host violation recorded & notified (${host.hostName}).") {
            repo.ceoIssueHostViolation(host, severity, reason, evidenceUrl, banDurationHours, permanentBan, actorName)
        }
    }

    fun resetSubAgentFlow() {
        _subAgentSponsor.value = null
        _subAgentTargetUser.value = null
        _subAgentCodeRecord.value = null
        _subAgentStatusMessage.value = null
        _subAgentError.value = null
        _subAgentBusy.value = false
    }

    fun setSponsorAgentDirect(agent: AgentProfile) {
        _subAgentSponsor.value = agent
        _subAgentError.value = null
    }

    fun lookupSponsorAgent(rawInput: String) {
        viewModelScope.launch {
            _subAgentBusy.value = true
            _subAgentError.value = null
            _subAgentStatusMessage.value = null
            try {
                repo.lookupSponsorAgentByLinkOrCode(rawInput)
                    .onSuccess { sponsor ->
                        _subAgentSponsor.value = sponsor
                        val code = sponsor.agencyIdCode?.ifBlank { sponsor.inviteCode } ?: sponsor.inviteCode
                        _subAgentStatusMessage.value = "Sponsor verified: ${sponsor.agencyName} (ID: $code)"
                    }
                    .onFailure { err ->
                        _subAgentSponsor.value = null
                        _subAgentError.value = err.message ?: "Sponsor agency not found."
                    }
            } finally {
                _subAgentBusy.value = false
            }
        }
    }

    fun lookupTargetUserForSubAgent(userIdInput: String) {
        viewModelScope.launch {
            _subAgentBusy.value = true
            _subAgentError.value = null
            _subAgentStatusMessage.value = null
            try {
                repo.lookupUserProfileById(userIdInput)
                    .onSuccess { user ->
                        _subAgentTargetUser.value = user
                        val numericId = AgencyCenterEngine.resolveCanonicalAgencyCode(user.lalaId, user.userId)
                        _subAgentStatusMessage.value = "User found: ${user.displayName} (Agency Code will be $numericId)"
                    }
                    .onFailure { err ->
                        _subAgentTargetUser.value = null
                        _subAgentError.value = err.message ?: "User ID not found."
                    }
            } finally {
                _subAgentBusy.value = false
            }
        }
    }

    fun requestSubAgentCode(sponsor: AgentProfile, targetUserIdInput: String) {
        viewModelScope.launch {
            _subAgentBusy.value = true
            _subAgentError.value = null
            _subAgentStatusMessage.value = null
            try {
                repo.requestSubAgentVerificationCode(sponsor, targetUserIdInput)
                    .onSuccess { rec ->
                        _subAgentCodeRecord.value = rec
                        val msg = "6-digit code sent to ${rec.targetName}'s Inbox (ID: ${rec.targetLalaId})! Check Inbox and enter code below."
                        _subAgentStatusMessage.value = msg
                        _events.tryEmit(msg)
                    }
                    .onFailure { err ->
                        val msg = err.message ?: "Failed to send verification code."
                        _subAgentError.value = msg
                        _events.tryEmit(msg)
                    }
            } finally {
                _subAgentBusy.value = false
            }
        }
    }

    fun verifyAndOpenSubAgency(
        sponsor: AgentProfile,
        targetUserIdInput: String,
        verificationCode: String,
        customAgencyName: String,
        country: String,
        onSuccess: (AgentProfile) -> Unit = {}
    ) {
        viewModelScope.launch {
            _subAgentBusy.value = true
            _subAgentError.value = null
            _subAgentStatusMessage.value = null
            try {
                repo.verifyAndOpenSubAgency(
                    sponsorAgent = sponsor,
                    targetUserIdInput = targetUserIdInput,
                    verificationCode = verificationCode,
                    customAgencyName = customAgencyName,
                    country = country
                ).onSuccess { created ->
                    val msg = "Agency \"${created.agencyName}\" activated under ${sponsor.agencyName}! Agency Code: ${created.inviteCode}"
                    _subAgentStatusMessage.value = msg
                    _events.tryEmit(msg)
                    onSuccess(created)
                }.onFailure { err ->
                    val msg = err.message ?: "Verification failed."
                    _subAgentError.value = msg
                    _events.tryEmit(msg)
                }
            } finally {
                _subAgentBusy.value = false
            }
        }
    }

    fun sendAddHostInvite(agency: AgentProfile, hostIdInput: String, note: String = "") {
        runAction("Host invitation sent! Waiting for host acceptance.") {
            repo.sendAddHostInvite(agency, hostIdInput, note)
        }
    }

    fun respondToHostInvite(invite: HostInviteRecord, accept: Boolean, myProfile: UserProfile) {
        runAction(if (accept) "Welcome to ${invite.agencyName}!" else "Agency invitation declined.") {
            repo.respondToHostInvite(invite, accept, myProfile)
        }
    }

    fun updateReviewMode(agencyUid: String, mode: AgencyReviewMode) {
        runAction("Review setting updated: ${mode.label}") {
            repo.updateAgencyReviewMode(agencyUid, mode)
        }
    }

    fun claimReferralCode(myProfile: UserProfile, code: String, roleType: String = "host") {
        runAction("Referral code attributed successfully!") {
            repo.registerReferralAttribution(myProfile, code, roleType)
        }
    }

    fun removeHostPreservingHistory(agency: AgentProfile, host: HostRecord, reason: String) {
        runAction("${host.hostName} removed from agency (historical earnings preserved).") {
            repo.removeHostPreservingHistory(agency, host, reason)
        }
    }

    class Factory(
        private val application: Application,
        private val uid: String,
        private val isCeo: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AgencyCenterViewModel(application, uid, isCeo) as T
        }
    }
}

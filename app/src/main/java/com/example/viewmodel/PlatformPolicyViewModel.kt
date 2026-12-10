package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.core.ResilientFlow.resilient
import com.example.data.policy.*
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/**
 * Real-time ViewModel powering LALA LIVE's CEO-configurable Platform Policy System:
 * - Live active policy config (A1–A5 agent tiers, exchange tiers, withdrawal rates/fees, 5-category tasks, BD, leaderboards)
 * - Atomic Tiered Gem↔Coin Exchange
 * - Policy-Validated Multi-Currency Withdrawal Requests
 * - Server-Verified Task Claims & Golden Host Applications
 * - Referral Binding & Funnel Tracking
 * - Yesterday Leaderboard Diamond Claims
 */
class PlatformPolicyViewModel(
    app: Application,
    val uid: String
) : AndroidViewModel(app) {

    private val db: FirebaseFirestore =
        FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
    private val repo = PlatformPolicyRepository(db)

    private val _message = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _message.asSharedFlow()

    val activePolicy: StateFlow<PlatformPolicyConfig> =
        repo.observeActivePolicy()
            .resilient("active_policy", PlatformPolicyConfig())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlatformPolicyConfig())

    val myExchanges: StateFlow<List<ExchangeTransactionRecord>> =
        repo.observeMyExchangeTransactions(uid)
            .resilient("my_exchanges", emptyList())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myTaskClaims: StateFlow<List<TaskClaimRecord>> =
        repo.observeMyTaskClaims(uid)
            .resilient("my_task_claims", emptyList())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myGoldenHostApplications: StateFlow<List<GoldenHostApplicationRecord>> =
        repo.observeMyGoldenHostApplications(uid)
            .resilient("my_gh_apps", emptyList())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myReferrals: StateFlow<List<ReferralRecord>> =
        repo.observeMyReferrals(uid)
            .resilient("my_referrals", emptyList())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myHostViolations: StateFlow<List<HostViolationRecord>> =
        repo.observeHostViolations(uid, isAgencyOwner = false)
            .resilient("my_host_violations", emptyList())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val agencyHostViolations: StateFlow<List<HostViolationRecord>> =
        repo.observeHostViolations(uid, isAgencyOwner = true)
            .resilient("agency_host_violations", emptyList())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val myLeaderboardClaims: StateFlow<List<LeaderboardClaimRecord>> =
        repo.observeMyLeaderboardClaims(uid)
            .resilient("my_lb_claims", emptyList())
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun executeTieredExchange(
        userName: String,
        gemsAmount: Long,
        targetWalletType: String
    ) {
        viewModelScope.launch {
            repo.executeTieredGemExchange(
                uid = uid,
                userName = userName,
                gemsAmount = gemsAmount,
                targetWalletType = targetWalletType,
                policy = activePolicy.value
            ).onSuccess { rec ->
                _message.tryEmit("Exchanged ${rec.gemsSpent} Gems → +${rec.coinsCredited} Coins (${rec.tierLabel})")
            }.onFailure { err ->
                _message.tryEmit(err.message ?: "Exchange could not be completed.")
            }
        }
    }

    fun saveBoundWithdrawalAccount(
        countryName: String,
        methodId: String,
        methodName: String,
        accountAddress: String,
        holderName: String
    ) {
        viewModelScope.launch {
            repo.saveBoundWithdrawalAccount(
                uid = uid,
                countryName = countryName,
                methodId = methodId,
                methodName = methodName,
                accountAddress = accountAddress,
                holderName = holderName
            ).onSuccess {
                _message.tryEmit("Withdrawal account bound: $methodName")
            }.onFailure { err ->
                _message.tryEmit(err.message ?: "Failed to bind withdrawal account.")
            }
        }
    }

    fun submitPolicyWithdrawal(
        userName: String,
        gemsAmount: Long,
        paymentMethodId: String,
        currencyCode: String,
        accountDetails: String,
        roleType: String,
        countryCode: String = "",
        countryName: String = ""
    ) {
        viewModelScope.launch {
            repo.submitPolicyWithdrawal(
                uid = uid,
                userName = userName,
                gemsAmount = gemsAmount,
                paymentMethodId = paymentMethodId,
                currencyCode = currencyCode,
                accountDetails = accountDetails,
                roleType = roleType,
                policy = activePolicy.value,
                countryCode = countryCode,
                countryName = countryName
            ).onSuccess { quote ->
                _message.tryEmit(
                    "Withdrawal submitted: ${quote.gemsAmount} Gems → Arrived $${"%.2f".format(quote.netUsdPayout)} USD via ${quote.methodName}"
                )
            }.onFailure { err ->
                _message.tryEmit(err.message ?: "Withdrawal submission failed.")
            }
        }
    }

    fun claimTaskReward(task: PlatformTaskItemConfig) {
        viewModelScope.launch {
            repo.claimTaskReward(
                uid = uid,
                task = task,
                policyVersion = activePolicy.value.version
            ).onSuccess { rec ->
                _message.tryEmit("Claimed +${rec.rewardAmount} ${rec.rewardCurrency} for ${rec.title}!")
            }.onFailure { err ->
                _message.tryEmit(err.message ?: "Task claim unavailable.")
            }
        }
    }

    fun applyForGoldenHost(
        hostName: String,
        hostLalaId: String,
        agencyUid: String,
        agencyName: String,
        avgDailyMinutes: Int,
        targetTier: String,
        note: String
    ) {
        viewModelScope.launch {
            repo.submitGoldenHostApplication(
                hostUid = uid,
                hostName = hostName,
                hostLalaId = hostLalaId,
                agencyUid = agencyUid,
                agencyName = agencyName,
                avgDailyMinutes = avgDailyMinutes,
                targetTier = targetTier,
                note = note
            ).onSuccess {
                _message.tryEmit("Golden Host application submitted for CEO & Agency review!")
            }.onFailure { err ->
                _message.tryEmit(err.message ?: "Application failed.")
            }
        }
    }

    fun bindReferralCode(
        inviterCode: String,
        inviteeName: String,
        inviteeVerified: Boolean
    ) {
        viewModelScope.launch {
            repo.bindReferralCode(
                inviterCode = inviterCode,
                inviteeUid = uid,
                inviteeName = inviteeName,
                inviteeVerified = inviteeVerified,
                policy = activePolicy.value
            ).onSuccess {
                _message.tryEmit("Referral linked! Complete your 7-day onboarding journey to unlock dual rewards.")
            }.onFailure { err ->
                _message.tryEmit(err.message ?: "Could not bind referral code.")
            }
        }
    }

    fun claimYesterdayLeaderboard(
        boardType: String,
        rankPosition: Int,
        rewardGems: Long
    ) {
        viewModelScope.launch {
            repo.claimYesterdayLeaderboardReward(
                uid = uid,
                boardType = boardType,
                rankPosition = rankPosition,
                rewardGems = rewardGems
            ).onSuccess { rec ->
                _message.tryEmit("Claimed +${rec.rewardGems} Gems from Yesterday's #$rankPosition rank!")
            }.onFailure { err ->
                _message.tryEmit(err.message ?: "Leaderboard claim unavailable.")
            }
        }
    }

    class Factory(
        private val app: Application,
        private val uid: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PlatformPolicyViewModel(app, uid) as T
    }
}

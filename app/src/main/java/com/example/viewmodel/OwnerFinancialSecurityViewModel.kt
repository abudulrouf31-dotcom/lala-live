package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CoinEconomyLedgerEntry
import com.example.data.security.FinancialFreezeMode
import com.example.data.security.FinancialFreezeRecord
import com.example.data.security.FinancialInvestigationCase
import com.example.data.security.FinancialRecoveryPoolDoc
import com.example.data.security.FinancialRecoveryRecord
import com.example.data.security.FraudInvestigationCategory
import com.example.data.security.FreezeAmountMode
import com.example.data.security.OwnerFinancialAuditLog
import com.example.data.security.OwnerFinancialSecurityEngine
import com.example.data.security.OwnerFinancialSecurityRepository
import com.example.data.security.RecoveryWalletDestination
import com.example.data.security.SuspiciousTransactionAlert
import com.example.data.security.UnfreezeOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class OwnerFinancialSecurityUiState(
    val isVerifiedOwner: Boolean = false,
    val busy: Boolean = false,
    val searching: Boolean = false,
    val searchQuery: String = "",
    val selectedAccount: OwnerFinancialSecurityEngine.ResolvedFinancialAccount? = null,
    val selectedAccountLedger: List<CoinEconomyLedgerEntry> = emptyList(),
    val verifiedTx: OwnerFinancialSecurityRepository.VerifiedOriginalTransaction? = null,
    val transferRecipient: OwnerFinancialSecurityEngine.ResolvedFinancialAccount? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class OwnerFinancialSecurityViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = OwnerFinancialSecurityRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(
        OwnerFinancialSecurityUiState(isVerifiedOwner = repo.isVerifiedOwner())
    )
    val uiState: StateFlow<OwnerFinancialSecurityUiState> = _uiState.asStateFlow()

    val freezeRecords: StateFlow<List<FinancialFreezeRecord>> = repo.observeFreezeRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val investigationCases: StateFlow<List<FinancialInvestigationCase>> = repo.observeInvestigationCases()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recoveryRecords: StateFlow<List<FinancialRecoveryRecord>> = repo.observeRecoveryRecords()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recoveryPools: StateFlow<Map<String, FinancialRecoveryPoolDoc>> = repo.observeRecoveryPools()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val suspiciousAlerts: StateFlow<List<SuspiciousTransactionAlert>> = repo.observeSuspiciousAlerts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val auditLogs: StateFlow<List<OwnerFinancialAuditLog>> = repo.observeOwnerAuditLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentLedger: StateFlow<List<CoinEconomyLedgerEntry>> = repo.observeRecentEconomyLedger()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun clearFeedback() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun searchAccount(query: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(searching = true, searchQuery = query, errorMessage = null, statusMessage = null) }
            repo.searchAccountByImmutableId(query)
                .onSuccess { bundle ->
                    _uiState.update {
                        it.copy(
                            searching = false,
                            selectedAccount = bundle.account,
                            selectedAccountLedger = bundle.recentLedger,
                            verifiedTx = null,
                            statusMessage = "Verified ${bundle.account.displayName} (${bundle.account.matchedBy})"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            searching = false,
                            selectedAccount = null,
                            selectedAccountLedger = emptyList(),
                            errorMessage = err.message ?: "Account lookup failed."
                        )
                    }
                }
        }
    }

    fun searchTransferRecipient(query: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, errorMessage = null) }
            repo.searchAccountByImmutableId(query)
                .onSuccess { bundle ->
                    _uiState.update {
                        it.copy(
                            busy = false,
                            transferRecipient = bundle.account,
                            statusMessage = "Recipient verified: ${bundle.account.displayName} (ID ${bundle.account.appId})"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            busy = false,
                            transferRecipient = null,
                            errorMessage = err.message ?: "Recipient ID not found."
                        )
                    }
                }
        }
    }

    fun refreshSelectedAccount() {
        val cur = _uiState.value.selectedAccount ?: return
        searchAccount(cur.uid)
    }

    fun freezeSelectedAccount(
        freezeMode: FinancialFreezeMode,
        amountMode: FreezeAmountMode,
        specificAmount: Long,
        reason: String,
        category: FraudInvestigationCategory,
        internalNotes: String,
        relatedTxId: String,
        evidenceUrls: List<String>
    ) {
        val target = _uiState.value.selectedAccount ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, errorMessage = null, statusMessage = null) }
            repo.freezeAccountAssets(
                targetUid = target.uid,
                freezeMode = freezeMode,
                amountMode = amountMode,
                specificAmount = specificAmount,
                reason = reason,
                investigationCategory = category,
                internalNotes = internalNotes,
                relatedTransactionId = relatedTxId,
                privateEvidenceUrls = evidenceUrls
            ).onSuccess { plan ->
                _uiState.update {
                    it.copy(
                        busy = false,
                        statusMessage = "Applied ${plan.freezeMode.label} (${plan.freezeId}). Coins frozen: ${plan.coinsFrozenDelta}, Diamonds frozen: ${plan.diamondsFrozenDelta}."
                    )
                }
                refreshSelectedAccount()
            }.onFailure { err ->
                _uiState.update { it.copy(busy = false, errorMessage = err.message ?: "Freeze failed.") }
            }
        }
    }

    fun unfreezeSelectedAccount(
        option: UnfreezeOption,
        specificAmount: Long,
        reason: String,
        originalFreezeId: String
    ) {
        val target = _uiState.value.selectedAccount ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, errorMessage = null, statusMessage = null) }
            repo.unfreezeAccountAssets(
                targetUid = target.uid,
                option = option,
                specificAmount = specificAmount,
                reason = reason,
                originalFreezeId = originalFreezeId
            ).onSuccess { plan ->
                _uiState.update {
                    it.copy(
                        busy = false,
                        statusMessage = "Unfrozen successfully. Coins released: ${plan.coinsUnfrozenDelta}, Diamonds released: ${plan.diamondsUnfrozenDelta}."
                    )
                }
                refreshSelectedAccount()
            }.onFailure { err ->
                _uiState.update { it.copy(busy = false, errorMessage = err.message ?: "Unfreeze failed.") }
            }
        }
    }

    fun verifyOriginalTransaction(txId: String, assetType: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, errorMessage = null, verifiedTx = null) }
            repo.verifyOriginalTransaction(txId, assetType)
                .onSuccess { verified ->
                    _uiState.update {
                        it.copy(
                            busy = false,
                            verifiedTx = verified,
                            statusMessage = "Verified ${verified.txId}: ${verified.originalAmount} ${verified.assetType} (Already recovered: ${verified.alreadyRecovered})."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(busy = false, errorMessage = err.message ?: "Transaction not found.") }
                }
        }
    }

    fun recoverAssets(
        assetType: String,
        originalTxId: String,
        requestedAmount: Long,
        allowPartial: Boolean,
        reason: String
    ) {
        val target = _uiState.value.selectedAccount ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, errorMessage = null, statusMessage = null) }
            repo.recoverAccountAssets(
                sourceUid = target.uid,
                assetType = assetType,
                originalTransactionId = originalTxId,
                requestedAmount = requestedAmount,
                allowPartialRecovery = allowPartial,
                reason = reason
            ).onSuccess { plan ->
                val partialTag = if (plan.partialRecovery) " (Partial: ${plan.unrecoverableAmount} already spent/unrecoverable)" else ""
                _uiState.update {
                    it.copy(
                        busy = false,
                        verifiedTx = null,
                        statusMessage = "Recovered ${plan.recoveredAmount} ${plan.assetType} into Owner Recovery Pool$partialTag."
                    )
                }
                refreshSelectedAccount()
            }.onFailure { err ->
                _uiState.update { it.copy(busy = false, errorMessage = err.message ?: "Recovery failed.") }
            }
        }
    }

    fun transferRecoveredBalance(
        assetType: String,
        destination: RecoveryWalletDestination,
        amount: Long,
        reason: String,
        relatedRecoveryId: String
    ) {
        val recipient = _uiState.value.transferRecipient ?: _uiState.value.selectedAccount ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, errorMessage = null, statusMessage = null) }
            repo.transferRecoveredAssets(
                assetType = assetType,
                destination = destination,
                recipientUid = recipient.uid,
                amount = amount,
                reason = reason,
                relatedRecoveryId = relatedRecoveryId
            ).onSuccess { plan ->
                _uiState.update {
                    it.copy(
                        busy = false,
                        statusMessage = "Transferred ${plan.amount} ${plan.assetType} to ${recipient.displayName} (${destination.label}). Pool left: ${plan.poolRemainingAfter}."
                    )
                }
                refreshSelectedAccount()
            }.onFailure { err ->
                _uiState.update { it.copy(busy = false, errorMessage = err.message ?: "Recovered transfer failed.") }
            }
        }
    }

    fun generateOwnerAssets(
        assetType: String,
        destination: RecoveryWalletDestination,
        amount: Long,
        reason: String
    ) {
        val target = _uiState.value.selectedAccount ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, errorMessage = null, statusMessage = null) }
            repo.generateOwnerAssets(
                targetUid = target.uid,
                assetType = assetType,
                destination = destination,
                amount = amount,
                reason = reason
            ).onSuccess { plan ->
                _uiState.update {
                    it.copy(
                        busy = false,
                        statusMessage = "Generated ${plan.amount} ${plan.assetType} (Non-Revenue) to ${target.displayName} (${destination.label})."
                    )
                }
                refreshSelectedAccount()
            }.onFailure { err ->
                _uiState.update { it.copy(busy = false, errorMessage = err.message ?: "Owner generation failed.") }
            }
        }
    }

    fun updateInvestigationCase(
        caseId: String,
        newStatus: String,
        notes: String,
        evidenceUrls: List<String>,
        reason: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, errorMessage = null, statusMessage = null) }
            repo.updateInvestigationCase(caseId, newStatus, notes, evidenceUrls, reason)
                .onSuccess {
                    _uiState.update { it.copy(busy = false, statusMessage = "Investigation case $caseId updated to $newStatus.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(busy = false, errorMessage = err.message ?: "Case update failed.") }
                }
        }
    }

    fun scanLedgerForSuspiciousAlerts() {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true, errorMessage = null) }
            val detected = OwnerFinancialSecurityEngine.detectSuspiciousLedgerActivity(recentLedger.value)
            repo.persistSuspiciousAlerts(detected)
                .onSuccess { count ->
                    _uiState.update {
                        it.copy(
                            busy = false,
                            statusMessage = if (count > 0) "Flagged $count new transactions for Owner human review." else "Scan complete — no new unflagged risk alerts."
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(busy = false, errorMessage = err.message ?: "Scan failed.") }
                }
        }
    }

    fun updateAlertReviewStatus(alertId: String, newStatus: String) {
        viewModelScope.launch {
            repo.updateSuspiciousAlertStatus(alertId, newStatus)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Alert $alertId marked $newStatus.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Failed to update alert.") }
                }
        }
    }
}

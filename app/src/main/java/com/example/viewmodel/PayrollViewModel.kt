package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ResilientFlow.resilient
import com.example.data.UserProfile
import com.example.data.payroll.PayrollAgentRecord
import com.example.data.payroll.PayrollConfig
import com.example.data.payroll.PayrollOrder
import com.example.data.payroll.PayrollRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ViewModel powering the live P2P Payroll Payout Agent system across:
 * 1. Me tab eligibility (`myPayrollAgent` — shows `Payroll` entry strictly for CEO-authorized agents & CEO)
 * 2. Payroll Agent Pool (`availableOrders`, `myPayrollOrders`, Online Grabbing toggle, Grab, Mark Paid + Receipt, Report Issue)
 * 3. Withdrawing Host confirmation (`myHostOrders`, Confirm Receipt -> 100% full gems credit, or Report Not Received -> CEO)
 * 4. CEO Admin Panel (`ceoAllAgents`, `ceoAllOrders`, `payrollConfig`, Country Flags, 3% Fee & Per-Country Rates, Issue Disputes)
 */
class PayrollViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = PayrollRepository(application)

    private val _payrollConfig = MutableStateFlow(PayrollConfig())
    val payrollConfig: StateFlow<PayrollConfig> = _payrollConfig.asStateFlow()

    private val _myPayrollAgent = MutableStateFlow<PayrollAgentRecord?>(null)
    val myPayrollAgent: StateFlow<PayrollAgentRecord?> = _myPayrollAgent.asStateFlow()

    private val _availableOrders = MutableStateFlow<List<PayrollOrder>>(emptyList())
    val availableOrders: StateFlow<List<PayrollOrder>> = _availableOrders.asStateFlow()

    private val _myPayrollOrders = MutableStateFlow<List<PayrollOrder>>(emptyList())
    val myPayrollOrders: StateFlow<List<PayrollOrder>> = _myPayrollOrders.asStateFlow()

    private val _myHostOrders = MutableStateFlow<List<PayrollOrder>>(emptyList())
    val myHostOrders: StateFlow<List<PayrollOrder>> = _myHostOrders.asStateFlow()

    private val _ceoAllAgents = MutableStateFlow<List<PayrollAgentRecord>>(emptyList())
    val ceoAllAgents: StateFlow<List<PayrollAgentRecord>> = _ceoAllAgents.asStateFlow()

    private val _ceoAllOrders = MutableStateFlow<List<PayrollOrder>>(emptyList())
    val ceoAllOrders: StateFlow<List<PayrollOrder>> = _ceoAllOrders.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _statusMessage = MutableStateFlow<Pair<Boolean, String>?>(null)
    val statusMessage: StateFlow<Pair<Boolean, String>?> = _statusMessage.asStateFlow()

    private var configJob: Job? = null
    private var myAgentJob: Job? = null
    private var poolJob: Job? = null
    private var myOrdersJob: Job? = null
    private var myHostJob: Job? = null
    private var ceoAgentsJob: Job? = null
    private var ceoOrdersJob: Job? = null
    private var activeUid: String = ""

    fun startUserSession(uid: String) {
        if (uid.isBlank()) return
        if (activeUid == uid && myAgentJob != null && configJob != null) return
        activeUid = uid
        configJob?.cancel()
        myAgentJob?.cancel()
        configJob = viewModelScope.launch {
            repo.observePayrollConfig()
                .resilient("payroll_config", PayrollConfig())
                .collect { _payrollConfig.value = it }
        }
        myAgentJob = viewModelScope.launch {
            repo.observeMyPayrollAgent(uid)
                .resilient("my_payroll_agent", null)
                .collect { _myPayrollAgent.value = it }
        }
    }

    fun startAgentStreams(uid: String) {
        if (uid.isBlank()) return
        startUserSession(uid)
        poolJob?.cancel()
        myOrdersJob?.cancel()
        poolJob = viewModelScope.launch {
            repo.observeAvailableOrders()
                .resilient("payroll_available_orders", emptyList())
                .collect { _availableOrders.value = it }
        }
        myOrdersJob = viewModelScope.launch {
            repo.observeMyPayrollOrders(uid)
                .resilient("payroll_my_orders", emptyList())
                .collect { _myPayrollOrders.value = it }
        }
    }

    fun stopAgentStreams() {
        poolJob?.cancel(); poolJob = null
        myOrdersJob?.cancel(); myOrdersJob = null
    }

    fun startHostStreams(uid: String) {
        if (uid.isBlank()) return
        startUserSession(uid)
        myHostJob?.cancel()
        myHostJob = viewModelScope.launch {
            repo.observeMyHostPayrollOrders(uid)
                .resilient("payroll_host_orders", emptyList())
                .collect { _myHostOrders.value = it }
        }
    }

    fun stopHostStreams() {
        myHostJob?.cancel(); myHostJob = null
    }

    fun startCeoStreams() {
        ceoAgentsJob?.cancel()
        ceoOrdersJob?.cancel()
        ceoAgentsJob = viewModelScope.launch {
            repo.observeAllPayrollAgents()
                .resilient("ceo_payroll_agents", emptyList())
                .collect { _ceoAllAgents.value = it }
        }
        ceoOrdersJob = viewModelScope.launch {
            repo.observeAllPayrollOrders()
                .resilient("ceo_payroll_orders", emptyList())
                .collect { _ceoAllOrders.value = it }
        }
    }

    fun stopCeoStreams() {
        ceoAgentsJob?.cancel(); ceoAgentsJob = null
        ceoOrdersJob?.cancel(); ceoOrdersJob = null
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun toggleOnlineGrabbing(uid: String, online: Boolean) {
        viewModelScope.launch {
            repo.setOnlineGrabbing(uid, online)
                .onSuccess {
                    _statusMessage.value = true to if (online) "Grabbing Orders is now ONLINE" else "Grabbing Orders paused (OFFLINE)"
                }
                .onFailure {
                    _statusMessage.value = false to (it.message ?: "Failed to update online status.")
                }
        }
    }

    fun grabOrder(order: PayrollOrder, fallbackAgentProfile: UserProfile?, isCeo: Boolean) {
        val effectiveAgent = _myPayrollAgent.value ?: if (isCeo && fallbackAgentProfile != null) {
            PayrollAgentRecord(
                id = fallbackAgentProfile.userId,
                agentUid = fallbackAgentProfile.userId,
                displayName = fallbackAgentProfile.displayName.ifBlank { "CEO Payroll" },
                lalaId = fallbackAgentProfile.lalaId,
                active = true,
                onlineGrabbing = true,
                allowedCountries = listOf("ALL"),
                allowedCountryFlags = listOf("🌍")
            )
        } else null

        if (effectiveAgent == null) {
            _statusMessage.value = false to "You are not authorized as an active Payroll Agent."
            return
        }
        viewModelScope.launch {
            _busy.value = true
            repo.grabOrderAtomic(order, effectiveAgent)
                .onSuccess {
                    _statusMessage.value = true to "Order #${order.orderNumber} grabbed! Open 'My order' -> To Pay to complete payout."
                }
                .onFailure {
                    _statusMessage.value = false to (it.message ?: "Could not grab order.")
                }
            _busy.value = false
        }
    }

    fun markOrderPaid(order: PayrollOrder, receiptUri: Uri?, txRef: String) {
        viewModelScope.launch {
            _busy.value = true
            repo.markOrderPaidByPayroll(order, receiptUri, txRef)
                .onSuccess {
                    _statusMessage.value = true to "Marked Paid! Host notified to confirm receipt for Order #${order.orderNumber}."
                }
                .onFailure {
                    _statusMessage.value = false to (it.message ?: "Could not mark order as paid.")
                }
            _busy.value = false
        }
    }

    fun reportIssueByPayroll(order: PayrollOrder, reason: String) {
        viewModelScope.launch {
            _busy.value = true
            repo.reportIssueByPayroll(order, reason)
                .onSuccess {
                    _statusMessage.value = true to "Issue submitted to CEO Admin Panel for Order #${order.orderNumber}."
                }
                .onFailure {
                    _statusMessage.value = false to (it.message ?: "Failed to report issue.")
                }
            _busy.value = false
        }
    }

    fun confirmReceiptByHost(hostUid: String, order: PayrollOrder) {
        viewModelScope.launch {
            _busy.value = true
            repo.confirmReceiptByHostAtomic(hostUid, order)
                .onSuccess {
                    _statusMessage.value = true to "Payment Confirmed! Order #${order.orderNumber} completed & gems released."
                }
                .onFailure {
                    _statusMessage.value = false to (it.message ?: "Confirmation failed.")
                }
            _busy.value = false
        }
    }

    fun reportNotReceivedByHost(hostUid: String, order: PayrollOrder, reason: String) {
        viewModelScope.launch {
            _busy.value = true
            repo.reportNotReceivedByHost(hostUid, order, reason)
                .onSuccess {
                    _statusMessage.value = true to "Dispute raised to CEO Admin Panel for Order #${order.orderNumber}."
                }
                .onFailure {
                    _statusMessage.value = false to (it.message ?: "Failed to report dispute.")
                }
            _busy.value = false
        }
    }

    // --- CEO OPERATIONS ---

    fun ceoSaveConfig(actorUid: String, updated: PayrollConfig) {
        viewModelScope.launch {
            _busy.value = true
            repo.ceoSavePayrollConfig(actorUid, updated)
                .onSuccess {
                    _statusMessage.value = true to "Saved Payroll Rates & ${updated.withdrawalFeePercent}% Fee live!"
                }
                .onFailure {
                    _statusMessage.value = false to (it.message ?: "Failed to save Payroll config.")
                }
            _busy.value = false
        }
    }

    fun ceoAssignAgent(
        actorUid: String,
        targetUser: UserProfile,
        active: Boolean,
        allowedCountries: List<String>,
        allowedCountryFlags: List<String>
    ) {
        viewModelScope.launch {
            _busy.value = true
            repo.ceoAssignOrUpdatePayrollAgent(
                actorUid = actorUid,
                targetUser = targetUser,
                active = active,
                allowedCountries = allowedCountries,
                allowedCountryFlags = allowedCountryFlags
            ).onSuccess {
                val state = if (active) "AUTHORIZED" else "REVOKED"
                _statusMessage.value = true to "Payroll $state for ${targetUser.displayName} (ID: ${targetUser.lalaId})"
            }.onFailure {
                _statusMessage.value = false to (it.message ?: "Failed to update Payroll Agent.")
            }
            _busy.value = false
        }
    }

    fun ceoResolveCreditPayroll(actorUid: String, order: PayrollOrder, note: String) {
        viewModelScope.launch {
            _busy.value = true
            repo.ceoResolveIssueCreditPayrollAtomic(actorUid, order, note)
                .onSuccess {
                    _statusMessage.value = true to "Order #${order.orderNumber} completed — 100% gems credited to Payroll Agent!"
                }
                .onFailure {
                    _statusMessage.value = false to (it.message ?: "Could not complete order.")
                }
            _busy.value = false
        }
    }

    fun ceoResolveRefundHost(actorUid: String, order: PayrollOrder, note: String) {
        viewModelScope.launch {
            _busy.value = true
            repo.ceoResolveIssueRefundHostAtomic(actorUid, order, note)
                .onSuccess {
                    _statusMessage.value = true to "Order #${order.orderNumber} rejected — diamonds refunded to Host!"
                }
                .onFailure {
                    _statusMessage.value = false to (it.message ?: "Could not refund host.")
                }
            _busy.value = false
        }
    }

    fun ceoReturnOrderToPool(order: PayrollOrder, note: String) {
        viewModelScope.launch {
            _busy.value = true
            repo.ceoReturnOrderToPool(order, note)
                .onSuccess {
                    _statusMessage.value = true to "Order #${order.orderNumber} returned to live Payroll Pool!"
                }
                .onFailure {
                    _statusMessage.value = false to (it.message ?: "Could not return order to pool.")
                }
            _busy.value = false
        }
    }

    override fun onCleared() {
        super.onCleared()
        configJob?.cancel()
        myAgentJob?.cancel()
        stopAgentStreams()
        stopHostStreams()
        stopCeoStreams()
    }
}

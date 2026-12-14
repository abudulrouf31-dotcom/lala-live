package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ResilientFlow.resilient
import com.example.data.AdminPermission
import com.example.data.CeoAdminEconomyEngine
import com.example.data.CoinSeller
import com.example.data.EnterpriseRepository
import com.example.data.LalaRepository
import com.example.data.LiveRoom
import com.example.data.SafetyReport
import com.example.data.StaffRole
import com.example.data.StaffRoleType
import com.example.data.SupportTicket
import com.example.data.UserProfile
import com.example.data.WithdrawalRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * On-demand Master Admin Operations ViewModel powering the unified in-app Admin Control Center.
 *
 * Listeners start ONLY while the Admin Control Panel is open and stop automatically when closed,
 * keeping regular user RAM/bandwidth unaffected while giving CEO & authorized Staff full
 * real-time control synced 1:1 with Firestore and the Web Admin Panel (`admin-web/`).
 */
class MasterAdminOperationsViewModel(application: Application) : AndroidViewModel(application) {

    private val enterpriseRepo = EnterpriseRepository(application)
    private val lalaRepo = LalaRepository(application)

    private val _allUsers = MutableStateFlow<List<UserProfile>>(emptyList())
    val allUsers: StateFlow<List<UserProfile>> = _allUsers.asStateFlow()

    private val _allLiveRooms = MutableStateFlow<List<LiveRoom>>(emptyList())
    val allLiveRooms: StateFlow<List<LiveRoom>> = _allLiveRooms.asStateFlow()

    private val _allWithdrawals = MutableStateFlow<List<WithdrawalRequest>>(emptyList())
    val allWithdrawals: StateFlow<List<WithdrawalRequest>> = _allWithdrawals.asStateFlow()

    private val _allStaffRoles = MutableStateFlow<List<StaffRole>>(emptyList())
    val allStaffRoles: StateFlow<List<StaffRole>> = _allStaffRoles.asStateFlow()

    private val _allCoinSellers = MutableStateFlow<List<CoinSeller>>(emptyList())
    val allCoinSellers: StateFlow<List<CoinSeller>> = _allCoinSellers.asStateFlow()

    private val _allSupportTickets = MutableStateFlow<List<SupportTicket>>(emptyList())
    val allSupportTickets: StateFlow<List<SupportTicket>> = _allSupportTickets.asStateFlow()

    private val _allSafetyReports = MutableStateFlow<List<SafetyReport>>(emptyList())
    val allSafetyReports: StateFlow<List<SafetyReport>> = _allSafetyReports.asStateFlow()

    private val _selectedUser = MutableStateFlow<UserProfile?>(null)
    val selectedUser: StateFlow<UserProfile?> = _selectedUser.asStateFlow()

    private val _searchingUser = MutableStateFlow(false)
    val searchingUser: StateFlow<Boolean> = _searchingUser.asStateFlow()

    private val _busyTag = MutableStateFlow<String?>(null)
    val busyTag: StateFlow<String?> = _busyTag.asStateFlow()

    private val _opStatus = MutableStateFlow<Pair<Boolean, String>?>(null)
    val opStatus: StateFlow<Pair<Boolean, String>?> = _opStatus.asStateFlow()

    private val streamJobs = mutableListOf<Job>()
    private var activeStreamsKey: String? = null

    fun clearStatus() {
        _opStatus.value = null
    }

    fun selectUser(user: UserProfile?) {
        _selectedUser.value = user
    }

    fun startMasterStreams(actorUid: String, isCeo: Boolean, staffRole: StaffRole?) {
        val authorized = isCeo || staffRole?.active == true
        if (!authorized) return
        val key = "${actorUid}_${isCeo}_${staffRole?.role}_${staffRole?.enabledCount()}"
        if (activeStreamsKey == key && streamJobs.isNotEmpty()) return
        stopMasterStreams()
        activeStreamsKey = key

        val canUsers = isCeo || staffRole?.hasPermission(AdminPermission.USER_MANAGEMENT) == true ||
            staffRole?.hasPermission(AdminPermission.COIN_MANAGEMENT) == true ||
            staffRole?.hasPermission(AdminPermission.ADMIN_CREATION) == true
        val canRooms = isCeo || staffRole?.hasPermission(AdminPermission.LIVE_ROOM_MANAGEMENT) == true ||
            staffRole?.hasPermission(AdminPermission.LIVE_BOOST) == true
        val canWithdrawals = isCeo || staffRole?.hasPermission(AdminPermission.WITHDRAWAL_MANAGEMENT) == true
        val canSellers = isCeo || staffRole?.hasPermission(AdminPermission.COIN_SELLER_MANAGEMENT) == true
        val canStaff = isCeo || staffRole?.hasPermission(AdminPermission.ADMIN_CREATION) == true ||
            staffRole?.hasPermission(AdminPermission.PERMISSION_MANAGEMENT) == true
        val canModeration = isCeo || staffRole?.hasPermission(AdminPermission.MODERATION) == true

        if (canUsers) {
            streamJobs += viewModelScope.launch {
                enterpriseRepo.observeAllUsers()
                    .resilient("master_admin_users", emptyList())
                    .collect { users ->
                        _allUsers.value = users
                        val currentSel = _selectedUser.value
                        if (currentSel != null) {
                            users.firstOrNull { it.userId == currentSel.userId }?.let { fresh ->
                                _selectedUser.value = fresh
                            }
                        }
                    }
            }
        }
        if (canRooms) {
            streamJobs += viewModelScope.launch {
                enterpriseRepo.observeAllLiveRooms()
                    .resilient("master_admin_rooms", emptyList())
                    .collect { _allLiveRooms.value = it }
            }
        }
        if (canWithdrawals) {
            streamJobs += viewModelScope.launch {
                enterpriseRepo.observeAllWithdrawals()
                    .resilient("master_admin_withdrawals", emptyList())
                    .collect { _allWithdrawals.value = it }
            }
        }
        if (canSellers) {
            streamJobs += viewModelScope.launch {
                enterpriseRepo.observeAllCoinSellers(activeOnly = false)
                    .resilient("master_admin_coin_sellers", emptyList())
                    .collect { _allCoinSellers.value = it }
            }
        }
        if (canStaff) {
            streamJobs += viewModelScope.launch {
                enterpriseRepo.observeAllStaffRoles()
                    .resilient("master_admin_staff", emptyList())
                    .collect { _allStaffRoles.value = it }
            }
        }
        if (canModeration) {
            streamJobs += viewModelScope.launch {
                lalaRepo.observeAllSupportTicketsForCeo(limit = 100L)
                    .resilient("master_admin_tickets", emptyList())
                    .collect { _allSupportTickets.value = it }
            }
            streamJobs += viewModelScope.launch {
                lalaRepo.observeSafetyReports(actorUid, allForCeo = true, limit = 100L)
                    .resilient("master_admin_reports", emptyList())
                    .collect { _allSafetyReports.value = it }
            }
        }
    }

    fun stopMasterStreams() {
        streamJobs.forEach { it.cancel() }
        streamJobs.clear()
        activeStreamsKey = null
    }

    fun searchUser(query: String) {
        val trimmed = CeoAdminEconomyEngine.cleanSearchText(query)
        if (trimmed.isEmpty()) {
            _selectedUser.value = null
            return
        }
        viewModelScope.launch {
            _searchingUser.value = true
            try {
                // Instant local cache hit check (including Urdu/Arabic digits & ID: prefixes)
                val localHit = _allUsers.value
                    .mapNotNull { u -> CeoAdminEconomyEngine.matchUser(trimmed, u)?.let { u to it } }
                    .maxByOrNull { it.second.score }
                    ?.first
                val found = enterpriseRepo.findUserByQuery(trimmed) ?: localHit
                _selectedUser.value = found
                if (found == null) {
                    _opStatus.value = false to "No user found for '$trimmed'. Tap 'Sync IDs' or check the numeric ID."
                }
            } finally {
                _searchingUser.value = false
            }
        }
    }

    fun updateUserAccount(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        target: UserProfile,
        newDisplayName: String,
        newLalaId: String,
        newVipTier: Int,
        newSpecialBadge: String,
        newAccountStatus: String
    ) {
        if (!isCeo && staffRole?.hasPermission(AdminPermission.USER_MANAGEMENT) != true) {
            _opStatus.value = false to "Permission denied: User Management required."
            return
        }
        viewModelScope.launch {
            _busyTag.value = "user_update"
            try {
                val actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "staff")
                enterpriseRepo.updateUserByStaff(
                    actorUid = actorUid,
                    actorName = actorName,
                    actorRole = actorRole,
                    target = target,
                    newDisplayName = newDisplayName,
                    newLalaId = newLalaId,
                    newVipTier = newVipTier,
                    newSpecialBadge = newSpecialBadge,
                    newAccountStatus = newAccountStatus
                ).onSuccess {
                    _opStatus.value = true to "Updated ${newDisplayName.ifBlank { target.displayName }} (ID: $newLalaId • VIP $newVipTier • $newAccountStatus)"
                    enterpriseRepo.findUserByQuery(target.userId)?.let { _selectedUser.value = it }
                }.onFailure { err ->
                    _opStatus.value = false to (err.message ?: "Failed to update user.")
                }
            } finally {
                _busyTag.value = null
            }
        }
    }

    fun adjustUserCoins(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        target: UserProfile,
        amountCoins: Long,
        direction: String,
        note: String
    ) {
        if (!isCeo && staffRole?.hasPermission(AdminPermission.COIN_MANAGEMENT) != true) {
            _opStatus.value = false to "Permission denied: Coin Management required."
            return
        }
        if (amountCoins <= 0L) {
            _opStatus.value = false to "Enter a valid coin amount greater than 0."
            return
        }
        if (!isCeo) {
            val limit = staffRole?.coinAdjustLimit ?: 0L
            if (limit > 0L && amountCoins > limit) {
                _opStatus.value = false to "Amount exceeds your staff limit ($limit coins)."
                return
            }
        }
        viewModelScope.launch {
            _busyTag.value = "coin_adjust"
            try {
                val actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "staff")
                val idempotencyKey = "adm_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().replace("-", "").take(10)}"
                enterpriseRepo.adjustUserCoins(
                    actorUid = actorUid,
                    actorName = actorName,
                    actorRole = actorRole,
                    target = target,
                    amountCoins = amountCoins,
                    direction = direction,
                    packageLabel = if (direction == "add") "Admin Direct Credit" else "Admin Direct Deduction",
                    note = note.ifBlank { "Master Admin Control Panel adjustment" },
                    sellerRecord = null,
                    idempotencyKey = idempotencyKey
                ).onSuccess { receipt ->
                    val sign = if (direction == "add") "+" else "-"
                    _opStatus.value = true to "Saved $sign$amountCoins coins for ${target.displayName} (Receipt: $receipt)"
                    enterpriseRepo.findUserByQuery(target.userId)?.let { _selectedUser.value = it }
                }.onFailure { err ->
                    _opStatus.value = false to (err.message ?: "Coin adjustment failed.")
                }
            } finally {
                _busyTag.value = null
            }
        }
    }

    fun syncAllRegisteredIds(isCeo: Boolean) {
        if (!isCeo) {
            _opStatus.value = false to "CEO authorization required."
            return
        }
        viewModelScope.launch {
            _busyTag.value = "sync_ids"
            try {
                enterpriseRepo.ownerSyncAllRegisteredIdsToDirectory()
                    .onSuccess { count ->
                        _opStatus.value = true to "Synced $count user IDs into global search directory."
                    }
                    .onFailure { err ->
                        _opStatus.value = false to (err.message ?: "ID sync failed.")
                    }
            } finally {
                _busyTag.value = null
            }
        }
    }

    fun hireOrUpdateCoinSeller(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        target: UserProfile,
        coinBalance: Long,
        countryCode: String,
        countryName: String,
        countryFlag: String,
        whatsappNumber: String,
        paymentMethods: List<String>,
        bankAccountDetails: String,
        active: Boolean
    ) {
        if (!isCeo) {
            _opStatus.value = false to "Only CEO/Owner can hire or modify Official Coin Sellers."
            return
        }
        viewModelScope.launch {
            _busyTag.value = "coin_seller"
            try {
                enterpriseRepo.appointOrUpdateCoinSeller(
                    actorUid = actorUid,
                    actorName = actorName,
                    actorRole = "ceo",
                    target = target,
                    coinBalance = coinBalance.coerceAtLeast(0L),
                    dailyLimit = 0L,
                    maxPerTx = 0L,
                    commissionRate = 5,
                    active = active,
                    countryCode = countryCode,
                    countryName = countryName,
                    countryFlag = countryFlag,
                    whatsappNumber = whatsappNumber,
                    paymentMethods = paymentMethods,
                    bankAccountDetails = bankAccountDetails
                ).onSuccess { code ->
                    _opStatus.value = true to "Saved Coin Seller ${target.displayName} ($code) for $countryFlag $countryName."
                }.onFailure { err ->
                    _opStatus.value = false to (err.message ?: "Failed to save Coin Seller.")
                }
            } finally {
                _busyTag.value = null
            }
        }
    }

    fun removeCoinSeller(actorUid: String, actorName: String, isCeo: Boolean, seller: CoinSeller) {
        if (!isCeo) {
            _opStatus.value = false to "Only CEO/Owner can remove Coin Sellers."
            return
        }
        viewModelScope.launch {
            _busyTag.value = "coin_seller_remove"
            try {
                val targetProfile = enterpriseRepo.findUserByQuery(seller.sellerUid) ?: UserProfile(
                    userId = seller.sellerUid,
                    displayName = seller.displayName,
                    lalaId = seller.lalaId,
                    countryCode = seller.countryCode,
                    countryName = seller.countryName
                )
                enterpriseRepo.removeCoinSellerRole(
                    actorUid = actorUid,
                    actorName = actorName,
                    actorRole = "ceo",
                    target = targetProfile,
                    reason = "Removed from Master Admin Control Panel"
                ).onSuccess {
                    _opStatus.value = true to "Removed Official Coin Seller: ${seller.displayName}"
                }.onFailure { err ->
                    _opStatus.value = false to (err.message ?: "Failed to remove Coin Seller.")
                }
            } finally {
                _busyTag.value = null
            }
        }
    }

    fun moderateLiveRoom(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        room: LiveRoom,
        newStatus: String,
        bannerText: String,
        moderationLocked: Boolean
    ) {
        if (!isCeo && staffRole?.hasPermission(AdminPermission.LIVE_ROOM_MANAGEMENT) != true) {
            _opStatus.value = false to "Permission denied: Live Room Management required."
            return
        }
        viewModelScope.launch {
            _busyTag.value = "room_${room.id}"
            try {
                val actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "staff")
                enterpriseRepo.updateLiveRoomModeration(
                    actorUid = actorUid,
                    actorName = actorName,
                    actorRole = actorRole,
                    room = room,
                    newStatus = newStatus,
                    bannerText = bannerText,
                    moderationLocked = moderationLocked
                ).onSuccess {
                    _opStatus.value = true to "Room '${room.title}' updated → status=$newStatus, locked=$moderationLocked"
                }.onFailure { err ->
                    _opStatus.value = false to (err.message ?: "Failed to moderate room.")
                }
            } finally {
                _busyTag.value = null
            }
        }
    }

    fun boostLiveRoom(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        room: LiveRoom,
        boosted: Boolean,
        featured: Boolean,
        multiplier: Int
    ) {
        if (!isCeo && staffRole?.hasPermission(AdminPermission.LIVE_BOOST) != true) {
            _opStatus.value = false to "Permission denied: Live Boost permission required."
            return
        }
        viewModelScope.launch {
            _busyTag.value = "room_${room.id}"
            try {
                val actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "staff")
                enterpriseRepo.updateLiveRoomBoost(
                    actorUid = actorUid,
                    actorName = actorName,
                    actorRole = actorRole,
                    room = room,
                    boosted = boosted,
                    featured = featured,
                    boostMultiplier = multiplier,
                    bannerText = room.bannerText ?: ""
                ).onSuccess {
                    _opStatus.value = true to "Room '${room.title}' boost saved (boosted=$boosted, featured=$featured, x$multiplier)"
                }.onFailure { err ->
                    _opStatus.value = false to (err.message ?: "Failed to boost room.")
                }
            } finally {
                _busyTag.value = null
            }
        }
    }

    fun updateWithdrawalStatus(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        request: WithdrawalRequest,
        newStatus: String
    ) {
        if (!isCeo && staffRole?.hasPermission(AdminPermission.WITHDRAWAL_MANAGEMENT) != true) {
            _opStatus.value = false to "Permission denied: Withdrawal Approval required."
            return
        }
        viewModelScope.launch {
            _busyTag.value = "wd_${request.id}"
            try {
                val actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "staff")
                enterpriseRepo.updateWithdrawalStatus(
                    actorUid = actorUid,
                    actorName = actorName,
                    actorRole = actorRole,
                    request = request,
                    newStatus = newStatus
                ).onSuccess {
                    val note = if (newStatus == "rejected") " (Diamonds refunded to user)" else ""
                    _opStatus.value = true to "Withdrawal #${request.id.take(6)} marked $newStatus$note"
                }.onFailure { err ->
                    _opStatus.value = false to (err.message ?: "Withdrawal update failed.")
                }
            } finally {
                _busyTag.value = null
            }
        }
    }

    fun saveStaffRole(
        actorUid: String,
        actorName: String,
        isCeo: Boolean,
        staffRole: StaffRole?,
        target: UserProfile,
        roleType: StaffRoleType,
        active: Boolean,
        coinAdjustLimit: Long,
        enabledPerms: Set<AdminPermission>
    ) {
        if (!isCeo && staffRole?.hasPermission(AdminPermission.ADMIN_CREATION) != true &&
            staffRole?.hasPermission(AdminPermission.PERMISSION_MANAGEMENT) != true
        ) {
            _opStatus.value = false to "Permission denied: Admin Creation / Permission Management required."
            return
        }
        if (roleType == StaffRoleType.CEO) {
            _opStatus.value = false to "Cannot assign CEO role from staff form."
            return
        }
        viewModelScope.launch {
            _busyTag.value = "staff_save"
            try {
                val actorRole = if (isCeo) "ceo" else (staffRole?.role ?: "staff")
                enterpriseRepo.saveStaffRole(
                    actorUid = actorUid,
                    actorName = actorName,
                    actorRole = actorRole,
                    target = target,
                    roleType = roleType,
                    active = active,
                    coinAdjustLimit = coinAdjustLimit,
                    enabledPerms = enabledPerms
                ).onSuccess {
                    _opStatus.value = true to "Saved ${roleType.displayName} for ${target.displayName} (${enabledPerms.size}/14 permissions)"
                }.onFailure { err ->
                    _opStatus.value = false to (err.message ?: "Failed to save staff role.")
                }
            } finally {
                _busyTag.value = null
            }
        }
    }

    fun replyToSupportTicket(ticket: SupportTicket, actorProfile: UserProfile, replyText: String) {
        if (replyText.isBlank()) return
        viewModelScope.launch {
            _busyTag.value = "tkt_${ticket.id}"
            try {
                lalaRepo.sendSupportMessage(ticket, actorProfile, replyText.trim(), asCeo = true)
                    .onSuccess {
                        _opStatus.value = true to "Reply sent to ${ticket.ticketNumber}"
                    }
                    .onFailure { err ->
                        _opStatus.value = false to (err.message ?: "Failed to send reply.")
                    }
            } finally {
                _busyTag.value = null
            }
        }
    }

    fun resolveSupportTicket(ticketId: String) {
        viewModelScope.launch {
            _busyTag.value = "tkt_$ticketId"
            try {
                lalaRepo.updateTicketStatusOrRating(ticketId, "solved", null, null)
                    .onSuccess {
                        _opStatus.value = true to "Support ticket marked Solved."
                    }
                    .onFailure { err ->
                        _opStatus.value = false to (err.message ?: "Failed to resolve ticket.")
                    }
            } finally {
                _busyTag.value = null
            }
        }
    }

    fun resolveSafetyReport(reportId: String, status: String) {
        viewModelScope.launch {
            _busyTag.value = "rep_$reportId"
            try {
                lalaRepo.resolveReportAsCeo(reportId, status)
                    .onSuccess {
                        _opStatus.value = true to "Safety report marked $status."
                    }
                    .onFailure { err ->
                        _opStatus.value = false to (err.message ?: "Failed to update report.")
                    }
            } finally {
                _busyTag.value = null
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopMasterStreams()
    }
}

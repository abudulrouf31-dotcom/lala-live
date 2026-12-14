package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

/**
 * Lightweight user-scoped Enterprise & Role Portal ViewModel.
 *
 * The CEO Super Admin Panel lives in the separate Web Admin Panel (`admin-web/`), connected to
 * the same Firebase project and Firestore database. This ViewModel strictly observes lightweight
 * user-scoped configuration, active promotional banners, and on-demand mobile Role Portals
 * (Official Coin Seller Portal, Host Portal, and BD Manager Portal) to keep mobile RAM, CPU,
 * and startup latency minimal.
 */
class EnterpriseViewModel(
    application: Application,
    val uid: String
) : AndroidViewModel(application) {

    private val repo = EnterpriseRepository(application)
    private val legalPolicyRepo = LegalPolicyRepository(
        FirebaseFirestore.getInstance(application.getString(R.string.firestore_database_id))
    )

    private val firebaseUser
        get() = Firebase.auth.currentUser
    val isCeo: Boolean
        get() = firebaseUser?.let {
            it.email?.equals(CEO_ADMIN_EMAIL, ignoreCase = true) == true && it.isEmailVerified
        } == true

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    val myStaffRole: StateFlow<StaffRole?> = com.example.core.ResilientFlow.run {
        repo.observeMyStaffRole(uid).resilient("ent_staff_role", null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val myCoinSeller: StateFlow<CoinSeller?> = com.example.core.ResilientFlow.run {
        repo.observeMyCoinSeller(uid).resilient("ent_coin_seller", null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val myHostRecord: StateFlow<HostRecord?> = com.example.core.ResilientFlow.run {
        repo.observeMyHostRecord(uid).resilient("ent_host_record", null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val appSettings: StateFlow<AppSettings> = com.example.core.ResilientFlow.run {
        repo.observeAppSettings().resilient("ent_app_settings", AppSettings())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val legalPolicies: StateFlow<LegalPolicyConfig> = com.example.core.ResilientFlow.run {
        legalPolicyRepo.observeLegalPolicies().resilient("ent_legal", DefaultLegalPolicies.create())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DefaultLegalPolicies.create())

    val activeBanners: StateFlow<List<PromoBanner>> = com.example.core.ResilientFlow.run {
        repo.observeActiveBanners().resilient("ent_active_banners", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val officialCoinSellers: StateFlow<List<CoinSeller>> = com.example.core.ResilientFlow.run {
        repo.observeAllCoinSellers(activeOnly = true).resilient("ent_coin_sellers", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val ceoAllCoinSellers: StateFlow<List<CoinSeller>> = if (isCeo) {
        com.example.core.ResilientFlow.run {
            repo.observeAllCoinSellers(activeOnly = false).resilient("ent_ceo_all_coin_sellers", emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    } else {
        MutableStateFlow(emptyList())
    }

    private val _myRewards = MutableStateFlow<List<RewardPayout>>(emptyList())
    val myRewards: StateFlow<List<RewardPayout>> = _myRewards.asStateFlow()

    private val _coinRecharges = MutableStateFlow<List<CoinRecharge>>(emptyList())
    val coinRecharges: StateFlow<List<CoinRecharge>> = _coinRecharges.asStateFlow()

    private val _bdAgencies = MutableStateFlow<List<AgentProfile>>(emptyList())
    val bdAgencies: StateFlow<List<AgentProfile>> = _bdAgencies.asStateFlow()

    private val _lookupUser = MutableStateFlow<UserProfile?>(null)
    val lookupUser: StateFlow<UserProfile?> = _lookupUser.asStateFlow()

    private val _isLookingUpUser = MutableStateFlow(false)
    val isLookingUpUser: StateFlow<Boolean> = _isLookingUpUser.asStateFlow()

    private val _lookupNotFoundQuery = MutableStateFlow<String?>(null)
    val lookupNotFoundQuery: StateFlow<String?> = _lookupNotFoundQuery.asStateFlow()

    private var lookupJob: Job? = null

    private val _lastTransferReceipt = MutableStateFlow<String?>(null)
    val lastTransferReceipt: StateFlow<String?> = _lastTransferReceipt.asStateFlow()

    private val _coinTxBusy = MutableStateFlow(false)
    val coinTxBusy: StateFlow<Boolean> = _coinTxBusy.asStateFlow()

    private val _recentRegisteredUsers = MutableStateFlow<List<UserProfile>>(emptyList())
    val recentRegisteredUsers: StateFlow<List<UserProfile>> = _recentRegisteredUsers.asStateFlow()

    private val _isLoadingRecentUsers = MutableStateFlow(false)
    val isLoadingRecentUsers: StateFlow<Boolean> = _isLoadingRecentUsers.asStateFlow()

    private val _idChangeBusy = MutableStateFlow(false)
    val idChangeBusy: StateFlow<Boolean> = _idChangeBusy.asStateFlow()

    private val _lastIdChangeSummary = MutableStateFlow<String?>(null)
    val lastIdChangeSummary: StateFlow<String?> = _lastIdChangeSummary.asStateFlow()

    private val _directorySyncBusy = MutableStateFlow(false)
    val directorySyncBusy: StateFlow<Boolean> = _directorySyncBusy.asStateFlow()

    private val _sellerManageBusy = MutableStateFlow(false)
    val sellerManageBusy: StateFlow<Boolean> = _sellerManageBusy.asStateFlow()

    private val _lastSellerActionSummary = MutableStateFlow<String?>(null)
    val lastSellerActionSummary: StateFlow<String?> = _lastSellerActionSummary.asStateFlow()

    private var baseJobs: MutableList<Job> = mutableListOf()
    private var portalJobs: MutableList<Job> = mutableListOf()
    private val _portalStreamsActive = MutableStateFlow(false)

    init {
        // Bind strictly user-scoped Coin Seller / Host / BD Portal listeners ONLY while those portals are open
        baseJobs += viewModelScope.launch {
            combine(_portalStreamsActive, myStaffRole, myCoinSeller) { active, staff, seller ->
                Triple(active, staff, seller)
            }.collectLatest { (active, staff, _) ->
                portalJobs.forEach { it.cancel() }
                portalJobs.clear()
                if (!active) return@collectLatest

                portalJobs += viewModelScope.launch {
                    com.example.core.ResilientFlow.run {
                        repo.observeRewardsPayouts(recipientUidFilter = uid).resilient("ent_my_rewards", emptyList())
                    }.collect { _myRewards.value = it }
                }
                portalJobs += viewModelScope.launch {
                    com.example.core.ResilientFlow.run {
                        repo.observeCoinRecharges(uid).resilient("portal_my_recharges", emptyList())
                    }.collect { _coinRecharges.value = it }
                }
                if (staff?.active == true && staff.role == StaffRoleType.BD_MANAGER.code) {
                    portalJobs += viewModelScope.launch {
                        com.example.core.ResilientFlow.run {
                            repo.observeAllAgencies(bdUidFilter = uid).resilient("portal_bd_agencies", emptyList())
                        }.collect { _bdAgencies.value = it }
                    }
                }
            }
        }
    }

    /** Starts lightweight Coin Seller / Host / BD Manager portal listeners only while the portal is visible. */
    fun ensurePortalStreamsStarted() {
        _portalStreamsActive.value = true
    }

    /** Releases portal listeners immediately when navigating away. */
    fun pausePortalStreams() {
        _portalStreamsActive.value = false
    }

    fun stopAllListeners() {
        _portalStreamsActive.value = false
        baseJobs.forEach { it.cancel() }
        baseJobs.clear()
        portalJobs.forEach { it.cancel() }
        portalJobs.clear()
    }

    fun clearLastTransferReceipt() {
        _lastTransferReceipt.value = null
    }

    fun clearLookupUser() {
        lookupJob?.cancel()
        lookupJob = null
        _isLookingUpUser.value = false
        _lookupUser.value = null
        _lookupNotFoundQuery.value = null
    }

    fun searchTargetUser(
        query: String,
        showNotFoundToast: Boolean = true,
        currentUserProfile: UserProfile? = null
    ) {
        val cleaned = CeoAdminEconomyEngine.cleanSearchText(query)
        lookupJob?.cancel()
        if (cleaned.isEmpty()) {
            _isLookingUpUser.value = false
            _lookupUser.value = null
            _lookupNotFoundQuery.value = null
            return
        }
        lookupJob = viewModelScope.launch {
            _isLookingUpUser.value = true
            _lookupNotFoundQuery.value = null
            try {
                val localCandidates = buildList {
                    if (currentUserProfile != null) add(currentUserProfile)
                    addAll(_recentRegisteredUsers.value)
                }
                val found = repo.findUserByQuery(
                    query = cleaned,
                    currentUid = uid,
                    localCandidates = localCandidates
                )
                _lookupUser.value = found
                if (found != null) {
                    val foundUid = found.userId.ifBlank { found.id }
                    val existing = _recentRegisteredUsers.value
                    _recentRegisteredUsers.value = if (existing.any { it.userId.ifBlank { it.id } == foundUid }) {
                        existing.map { if (it.userId.ifBlank { it.id } == foundUid) found else it }
                    } else {
                        listOf(found) + existing
                    }
                } else {
                    _lookupNotFoundQuery.value = cleaned
                    if (showNotFoundToast) {
                        _snackbar.tryEmit("No user found for '$cleaned'")
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                _lookupNotFoundQuery.value = cleaned
                if (showNotFoundToast) {
                    _snackbar.tryEmit(e.message ?: "Search failed for '$cleaned'")
                }
            } finally {
                _isLookingUpUser.value = false
            }
        }
    }

    fun transferCoinsAsSeller(
        target: UserProfile,
        amountCoins: Long,
        packageLabel: String,
        note: String
    ) {
        if (_coinTxBusy.value) {
            _snackbar.tryEmit("A coin transaction is already in progress. Please wait...")
            return
        }
        val seller = myCoinSeller.value
        if (seller == null || !seller.active) {
            _snackbar.tryEmit("Active Official Coin Seller account required.")
            return
        }
        val txIdempotencyKey = "rcg_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().replace("-", "").take(10)}"
        val actorDisplayName = firebaseUser?.displayName?.ifBlank { null } ?: seller.displayName
        viewModelScope.launch {
            _coinTxBusy.value = true
            try {
                val res = repo.adjustUserCoins(
                    actorUid = uid,
                    actorName = actorDisplayName,
                    actorRole = "coin_seller",
                    target = target,
                    amountCoins = amountCoins,
                    direction = "add",
                    packageLabel = packageLabel,
                    note = note,
                    sellerRecord = seller,
                    idempotencyKey = txIdempotencyKey
                )
                res.onSuccess { receipt ->
                    _lastTransferReceipt.value = "$receipt • +$amountCoins coins → ${target.displayName} (ID ${target.lalaId})"
                    _snackbar.tryEmit("Success! Receipt $receipt (+$amountCoins coins)")
                    _lookupUser.value = repo.findUserByQuery(target.userId)
                }.onFailure { err ->
                    _snackbar.tryEmit(err.message ?: "Coin transaction failed")
                }
            } finally {
                _coinTxBusy.value = false
            }
        }
    }

    fun transferCoinsAsApprovedAgency(
        agencyName: String,
        target: UserProfile,
        amountCoins: Long,
        sourceWallet: String,
        note: String
    ) {
        if (_coinTxBusy.value) {
            _snackbar.tryEmit("A coin transaction is already in progress. Please wait...")
            return
        }
        val txIdempotencyKey = "agt_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().replace("-", "").take(10)}"
        val safeAgencyName = agencyName.ifBlank { firebaseUser?.displayName ?: "Approved Agency" }
        viewModelScope.launch {
            _coinTxBusy.value = true
            try {
                val res = repo.transferCoinsAsApprovedAgency(
                    agencyUid = uid,
                    agencyName = safeAgencyName,
                    target = target,
                    amountCoins = amountCoins,
                    sourceWallet = sourceWallet,
                    note = note,
                    idempotencyKey = txIdempotencyKey
                )
                res.onSuccess { receipt ->
                    _lastTransferReceipt.value = "$receipt • +$amountCoins coins → ${target.displayName} (ID ${target.lalaId})"
                    _snackbar.tryEmit("Transfer complete! Receipt $receipt (+$amountCoins coins)")
                    _lookupUser.value = repo.findUserByQuery(target.userId)
                }.onFailure { err ->
                    _snackbar.tryEmit(err.message ?: "Agency coin transfer failed")
                }
            } finally {
                _coinTxBusy.value = false
            }
        }
    }

    fun ceoDirectAdjustCoins(
        target: UserProfile,
        amountCoins: Long,
        direction: String,
        note: String
    ) {
        if (!isCeo) {
            _snackbar.tryEmit("CEO authorization required.")
            return
        }
        if (_coinTxBusy.value) {
            _snackbar.tryEmit("A coin transaction is already in progress. Please wait...")
            return
        }
        val txIdempotencyKey = "ceo_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().replace("-", "").take(10)}"
        val actorDisplayName = firebaseUser?.displayName?.ifBlank { null } ?: "CEO Admin"
        viewModelScope.launch {
            _coinTxBusy.value = true
            try {
                val res = repo.adjustUserCoins(
                    actorUid = uid,
                    actorName = actorDisplayName,
                    actorRole = "ceo",
                    target = target,
                    amountCoins = amountCoins,
                    direction = direction,
                    packageLabel = if (direction == "add") "CEO Direct Credit" else "CEO Direct Deduction",
                    note = note,
                    sellerRecord = null,
                    idempotencyKey = txIdempotencyKey
                )
                res.onSuccess { receipt ->
                    val sign = if (direction == "add") "+" else "-"
                    val resolvedUid = target.userId.ifBlank { target.id }
                    _lastTransferReceipt.value = "$receipt • $sign$amountCoins coins → ${target.displayName} (ID ${target.lalaId})"
                    _snackbar.tryEmit("CEO Coin Update Saved! Receipt $receipt ($sign$amountCoins coins)")
                    val refreshed = repo.findUserByQuery(resolvedUid, currentUid = uid)
                        ?: target.copy(
                            coinsBalance = if (direction == "add") {
                                target.coinsBalance + amountCoins
                            } else {
                                (target.coinsBalance - amountCoins).coerceAtLeast(0L)
                            }
                        )
                    _lookupUser.value = refreshed
                    val refUid = refreshed.userId.ifBlank { refreshed.id }
                    _recentRegisteredUsers.value = if (_recentRegisteredUsers.value.any { it.userId.ifBlank { it.id } == refUid }) {
                        _recentRegisteredUsers.value.map {
                            if (it.userId.ifBlank { it.id } == refUid) refreshed else it
                        }
                    } else {
                        listOf(refreshed) + _recentRegisteredUsers.value
                    }
                }.onFailure { err ->
                    _snackbar.tryEmit(err.message ?: "CEO coin adjustment failed")
                }
            } finally {
                _coinTxBusy.value = false
            }
        }
    }

    fun selectLookupUser(user: UserProfile) {
        _lookupUser.value = user
        _lookupNotFoundQuery.value = null
    }

    fun loadRecentRegisteredUsers(
        limit: Int = 60,
        currentUserProfile: UserProfile? = null
    ) {
        if (!isCeo) return
        viewModelScope.launch {
            _isLoadingRecentUsers.value = true
            try {
                repo.listRecentRegisteredUsers(limit = limit, currentUid = uid)
                    .onSuccess { list ->
                        val merged = linkedMapOf<String, UserProfile>()
                        list.forEach { u ->
                            val key = u.userId.ifBlank { u.id }
                            if (key.isNotBlank()) merged[key] = u
                        }
                        if (currentUserProfile != null) {
                            val selfKey = currentUserProfile.userId.ifBlank { currentUserProfile.id }
                            if (selfKey.isNotBlank() && !merged.containsKey(selfKey)) {
                                merged[selfKey] = currentUserProfile
                            }
                        }
                        _recentRegisteredUsers.value = merged.values.sortedWith(
                            compareByDescending<UserProfile> {
                                it.userId == uid || it.id == uid
                            }.thenByDescending {
                                it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L
                            }
                        )
                    }
                    .onFailure { err ->
                        if (currentUserProfile != null && _recentRegisteredUsers.value.isEmpty()) {
                            _recentRegisteredUsers.value = listOf(currentUserProfile)
                        }
                        _snackbar.tryEmit("Unable to load all users: ${err.message ?: "Check connection"}")
                    }
            } finally {
                _isLoadingRecentUsers.value = false
            }
        }
    }

    fun ownerChangeUserLalaId(
        target: UserProfile,
        newLalaId: String
    ) {
        if (!isCeo) {
            _snackbar.tryEmit("Owner authorization required.")
            return
        }
        if (_idChangeBusy.value) {
            _snackbar.tryEmit("ID update already in progress...")
            return
        }
        val actorDisplayName = firebaseUser?.displayName?.ifBlank { null } ?: "Owner"
        viewModelScope.launch {
            _idChangeBusy.value = true
            try {
                val res = repo.ownerChangeUserLalaId(
                    actorUid = uid,
                    actorName = actorDisplayName,
                    target = target,
                    newLalaIdRaw = newLalaId
                )
                res.onSuccess { updatedId ->
                    val summary = "${target.displayName}: ID ${target.lalaId} → $updatedId (Synced & Searchable)"
                    _lastIdChangeSummary.value = summary
                    _snackbar.tryEmit("User ID updated to $updatedId and synced globally!")
                    val refreshed = repo.findUserByQuery(target.userId) ?: target.copy(lalaId = updatedId)
                    _lookupUser.value = refreshed
                    _recentRegisteredUsers.value = _recentRegisteredUsers.value.map {
                        if (it.userId == refreshed.userId) refreshed else it
                    }
                }.onFailure { err ->
                    _snackbar.tryEmit(err.message ?: "Failed to change User ID")
                }
            } finally {
                _idChangeBusy.value = false
            }
        }
    }

    fun ownerSyncAllRegisteredIds() {
        if (!isCeo) {
            _snackbar.tryEmit("Owner authorization required.")
            return
        }
        if (_directorySyncBusy.value) return
        viewModelScope.launch {
            _directorySyncBusy.value = true
            try {
                repo.ownerSyncAllRegisteredIdsToDirectory()
                    .onSuccess { count ->
                        _snackbar.tryEmit("Synced $count registered user IDs into global search!")
                        loadRecentRegisteredUsers()
                    }
                    .onFailure { err ->
                        _snackbar.tryEmit(err.message ?: "Directory sync failed")
                    }
            } finally {
                _directorySyncBusy.value = false
            }
        }
    }

    /**
     * Strictly CEO/Owner-only action to hire or update an Official Coin Seller with country, flag,
     * WhatsApp number, and CEO-controlled supported bank/payment accounts.
     */
    fun ceoHireOrUpdateCoinSeller(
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
            _snackbar.tryEmit("Only the CEO/Owner can hire or modify Coin Seller payment settings.")
            return
        }
        if (_sellerManageBusy.value) {
            _snackbar.tryEmit("Saving Coin Seller details... please wait.")
            return
        }
        val actorDisplayName = firebaseUser?.displayName?.ifBlank { null } ?: "CEO Owner"
        viewModelScope.launch {
            _sellerManageBusy.value = true
            try {
                val res = repo.appointOrUpdateCoinSeller(
                    actorUid = uid,
                    actorName = actorDisplayName,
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
                )
                res.onSuccess { sellerCode ->
                    val statusLabel = if (active) "Active" else "Paused"
                    _lastSellerActionSummary.value = "$countryFlag ${target.displayName} (ID ${target.lalaId}) • $sellerCode • $countryName ($statusLabel)"
                    _snackbar.tryEmit("Coin Seller saved for $countryFlag $countryName ($sellerCode)")
                    val refreshed = repo.findUserByQuery(target.userId)
                    if (refreshed != null) {
                        _lookupUser.value = refreshed
                    }
                }.onFailure { err ->
                    _snackbar.tryEmit(err.message ?: "Failed to save Coin Seller")
                }
            } finally {
                _sellerManageBusy.value = false
            }
        }
    }

    /** Strictly CEO/Owner-only action to deactivate/remove a Coin Seller role. */
    fun ceoRemoveCoinSeller(seller: CoinSeller) {
        if (!isCeo) {
            _snackbar.tryEmit("Only the CEO/Owner can remove Coin Sellers.")
            return
        }
        if (_sellerManageBusy.value) return
        val actorDisplayName = firebaseUser?.displayName?.ifBlank { null } ?: "CEO Owner"
        viewModelScope.launch {
            _sellerManageBusy.value = true
            try {
                val targetProfile = repo.findUserByQuery(seller.sellerUid) ?: UserProfile(
                    userId = seller.sellerUid,
                    displayName = seller.displayName,
                    lalaId = seller.lalaId,
                    countryCode = seller.countryCode,
                    countryName = seller.countryName
                )
                repo.removeCoinSellerRole(
                    actorUid = uid,
                    actorName = actorDisplayName,
                    actorRole = "ceo",
                    target = targetProfile,
                    reason = "Removed by CEO Owner"
                ).onSuccess {
                    _lastSellerActionSummary.value = "Removed Coin Seller: ${seller.displayName} (ID ${seller.lalaId})"
                    _snackbar.tryEmit("Removed ${seller.displayName} from Official Coin Sellers")
                }.onFailure { err ->
                    _snackbar.tryEmit(err.message ?: "Failed to remove Coin Seller")
                }
            } finally {
                _sellerManageBusy.value = false
            }
        }
    }

    fun trackBannerClick(banner: PromoBanner) {
        viewModelScope.launch { repo.trackBannerClick(banner, uid) }
    }

    fun trackBannerImpression(banner: PromoBanner) {
        viewModelScope.launch { repo.trackBannerImpression(banner, uid) }
    }

    companion object {
        fun factory(application: Application, uid: String): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    EnterpriseViewModel(application, uid) as T
            }
    }
}

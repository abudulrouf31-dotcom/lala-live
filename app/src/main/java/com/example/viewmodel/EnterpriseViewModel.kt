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

    private val firebaseUser = Firebase.auth.currentUser
    val isCeo: Boolean =
        firebaseUser?.email?.equals(CEO_ADMIN_EMAIL, ignoreCase = true) == true &&
            firebaseUser.isEmailVerified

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

    private val _myRewards = MutableStateFlow<List<RewardPayout>>(emptyList())
    val myRewards: StateFlow<List<RewardPayout>> = _myRewards.asStateFlow()

    private val _coinRecharges = MutableStateFlow<List<CoinRecharge>>(emptyList())
    val coinRecharges: StateFlow<List<CoinRecharge>> = _coinRecharges.asStateFlow()

    private val _bdAgencies = MutableStateFlow<List<AgentProfile>>(emptyList())
    val bdAgencies: StateFlow<List<AgentProfile>> = _bdAgencies.asStateFlow()

    private val _lookupUser = MutableStateFlow<UserProfile?>(null)
    val lookupUser: StateFlow<UserProfile?> = _lookupUser.asStateFlow()

    private val _lastTransferReceipt = MutableStateFlow<String?>(null)
    val lastTransferReceipt: StateFlow<String?> = _lastTransferReceipt.asStateFlow()

    private val _coinTxBusy = MutableStateFlow(false)

    private var baseJobs: MutableList<Job> = mutableListOf()
    private var portalJobs: MutableList<Job> = mutableListOf()
    private val _portalStreamsActive = MutableStateFlow(false)

    init {
        baseJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run {
                repo.observeRewardsPayouts(recipientUidFilter = uid).resilient("ent_my_rewards", emptyList())
            }.collect { _myRewards.value = it }
        }

        // Bind strictly user-scoped Coin Seller / BD Portal listeners ONLY while those portals are open
        baseJobs += viewModelScope.launch {
            combine(_portalStreamsActive, myStaffRole, myCoinSeller) { active, staff, seller ->
                Triple(active, staff, seller)
            }.collectLatest { (active, staff, seller) ->
                portalJobs.forEach { it.cancel() }
                portalJobs.clear()
                if (!active) return@collectLatest

                if (seller?.active == true) {
                    portalJobs += viewModelScope.launch {
                        com.example.core.ResilientFlow.run {
                            repo.observeCoinRecharges(uid).resilient("portal_my_recharges", emptyList())
                        }.collect { _coinRecharges.value = it }
                    }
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

    /** Starts lightweight Coin Seller / BD Manager portal listeners only while the portal is visible. */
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

    fun searchTargetUser(query: String) {
        viewModelScope.launch {
            val found = repo.findUserByQuery(query)
            _lookupUser.value = found
            if (found == null) _snackbar.tryEmit("No user found for '$query'")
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

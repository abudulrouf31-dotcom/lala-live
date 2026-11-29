package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.*
import com.example.data.level.*
import com.example.data.live.ActiveSeatLock
import com.example.data.live.SeatLockRepository
import com.example.data.media.FirebaseMediaRepository
import com.example.data.media.MediaFolder
import com.example.data.media.MediaMigrationManager
import com.example.data.media.MediaUploadState
import com.example.data.media.MigrationProgress
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class EnterpriseViewModel(
    application: Application,
    val uid: String
) : AndroidViewModel(application) {

    private val repo = EnterpriseRepository(application)
    private val seatLockRepo = SeatLockRepository(application)
    private val levelVipRepo = LevelAndVipRepository(application)
    private val officialAnnouncementRepo = OfficialAnnouncementRepository(application)
    private val mediaRepo = FirebaseMediaRepository(application)
    private val mediaMigrationManager = MediaMigrationManager(application, mediaRepo)
    private val legalPolicyRepo = LegalPolicyRepository(
        FirebaseFirestore.getInstance(application.getString(R.string.firestore_database_id))
    )

    private val _bannerUploadState = MutableStateFlow<MediaUploadState>(MediaUploadState.Idle)
    val bannerUploadState: StateFlow<MediaUploadState> = _bannerUploadState.asStateFlow()

    val migrationProgress: StateFlow<MigrationProgress> = mediaMigrationManager.progress

    fun clearBannerUploadState() { _bannerUploadState.value = MediaUploadState.Idle }

    fun startCloudMediaMigration(resumeFromCheckpoint: Boolean = true) {
        if (!isCeo) {
            _snackbar.tryEmit("CEO Super Admin access required to run Cloud Media Migration.")
            return
        }
        viewModelScope.launch {
            val result = mediaMigrationManager.runCeoGlobalMigration(resumeFromCheckpoint)
            _snackbar.tryEmit(result.currentStep)
        }
    }

    fun resetMediaMigrationCheckpoint() {
        if (!isCeo) return
        mediaMigrationManager.resetCheckpoints()
        _snackbar.tryEmit("Media migration checkpoint reset.")
    }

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

    private val _policyPublishing = MutableStateFlow(false)
    val policyPublishing: StateFlow<Boolean> = _policyPublishing.asStateFlow()

    val ceoOfficialAnnouncements: StateFlow<List<OfficialAnnouncement>> = if (isCeo) {
        com.example.core.ResilientFlow.run {
            officialAnnouncementRepo.observeAllForCeo().resilient("ent_ceo_ann", emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    } else MutableStateFlow(emptyList())

    private val _announcementPublishing = MutableStateFlow(false)
    val announcementPublishing: StateFlow<Boolean> = _announcementPublishing.asStateFlow()

    val activeBanners: StateFlow<List<PromoBanner>> = com.example.core.ResilientFlow.run {
        repo.observeActiveBanners().resilient("ent_active_banners", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val officialCoinSellers: StateFlow<List<CoinSeller>> = com.example.core.ResilientFlow.run {
        repo.observeAllCoinSellers(activeOnly = true).resilient("ent_coin_sellers", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Dynamic RBAC-scoped streams
    private val _allUsers = MutableStateFlow<List<UserProfile>>(emptyList())
    val allUsers: StateFlow<List<UserProfile>> = _allUsers.asStateFlow()

    private val _allStaffRoles = MutableStateFlow<List<StaffRole>>(emptyList())
    val allStaffRoles: StateFlow<List<StaffRole>> = _allStaffRoles.asStateFlow()

    private val _allCoinSellers = MutableStateFlow<List<CoinSeller>>(emptyList())
    val allCoinSellers: StateFlow<List<CoinSeller>> = _allCoinSellers.asStateFlow()

    private val _coinRecharges = MutableStateFlow<List<CoinRecharge>>(emptyList())
    val coinRecharges: StateFlow<List<CoinRecharge>> = _coinRecharges.asStateFlow()

    private val _allAgencies = MutableStateFlow<List<AgentProfile>>(emptyList())
    val allAgencies: StateFlow<List<AgentProfile>> = _allAgencies.asStateFlow()

    private val _bdAgencies = MutableStateFlow<List<AgentProfile>>(emptyList())
    val bdAgencies: StateFlow<List<AgentProfile>> = _bdAgencies.asStateFlow()

    private val _allHosts = MutableStateFlow<List<HostRecord>>(emptyList())
    val allHosts: StateFlow<List<HostRecord>> = _allHosts.asStateFlow()

    private val _agencyHosts = MutableStateFlow<List<HostRecord>>(emptyList())
    val agencyHosts: StateFlow<List<HostRecord>> = _agencyHosts.asStateFlow()

    private val _allLiveRooms = MutableStateFlow<List<LiveRoom>>(emptyList())
    val allLiveRooms: StateFlow<List<LiveRoom>> = _allLiveRooms.asStateFlow()

    private val _allBanners = MutableStateFlow<List<PromoBanner>>(emptyList())
    val allBanners: StateFlow<List<PromoBanner>> = _allBanners.asStateFlow()

    private val _rewardsPayouts = MutableStateFlow<List<RewardPayout>>(emptyList())
    val rewardsPayouts: StateFlow<List<RewardPayout>> = _rewardsPayouts.asStateFlow()

    private val _myRewards = MutableStateFlow<List<RewardPayout>>(emptyList())
    val myRewards: StateFlow<List<RewardPayout>> = _myRewards.asStateFlow()

    private val _allWithdrawals = MutableStateFlow<List<WithdrawalRequest>>(emptyList())
    val allWithdrawals: StateFlow<List<WithdrawalRequest>> = _allWithdrawals.asStateFlow()

    private val _auditLogs = MutableStateFlow<List<AuditLog>>(emptyList())
    val auditLogs: StateFlow<List<AuditLog>> = _auditLogs.asStateFlow()

    private val _adminAuditLogs = MutableStateFlow<List<AdminAuditLog>>(emptyList())
    val adminAuditLogs: StateFlow<List<AdminAuditLog>> = _adminAuditLogs.asStateFlow()

    private val _selectedTimeframe = MutableStateFlow(ReportTimeframe.MONTHLY)
    val selectedTimeframe: StateFlow<ReportTimeframe> = _selectedTimeframe.asStateFlow()

    private val _inspectedUserTx = MutableStateFlow<List<WalletTransaction>>(emptyList())
    val inspectedUserTx: StateFlow<List<WalletTransaction>> = _inspectedUserTx.asStateFlow()

    private val _lookupUser = MutableStateFlow<UserProfile?>(null)
    val lookupUser: StateFlow<UserProfile?> = _lookupUser.asStateFlow()

    // Phase 3: CEO Level 1–100 Manager, Separate VIP 1–10 Manager & Global Seat Monitoring
    val levelConfig: StateFlow<LevelConfig> = com.example.core.ResilientFlow.run {
        levelVipRepo.observeLevelConfig().resilient("ent_level_cfg", LevelConfig())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LevelConfig())

    val levelConfigVersions: StateFlow<List<LevelConfigVersion>> = com.example.core.ResilientFlow.run {
        levelVipRepo.observeLevelConfigVersions().resilient("ent_level_versions", emptyList())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vipConfig: StateFlow<VipConfig> = com.example.core.ResilientFlow.run {
        levelVipRepo.observeVipConfig().resilient("ent_vip_cfg", VipConfig())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VipConfig())

    private val _allActiveSeatLocks = MutableStateFlow<List<ActiveSeatLock>>(emptyList())
    val allActiveSeatLocks: StateFlow<List<ActiveSeatLock>> = _allActiveSeatLocks.asStateFlow()

    private val _allVipMemberships = MutableStateFlow<List<VipMembership>>(emptyList())
    val allVipMemberships: StateFlow<List<VipMembership>> = _allVipMemberships.asStateFlow()

    private val _badgeUploadState = MutableStateFlow<MediaUploadState>(MediaUploadState.Idle)
    val badgeUploadState: StateFlow<MediaUploadState> = _badgeUploadState.asStateFlow()

    // CEO Admin Upgrade: Inventory Ledger, Diamond Ledger, Badge/Frame Catalogs, Global User 360° Search
    private val _sellerInventoryLedger = MutableStateFlow<List<CoinSellerInventoryTx>>(emptyList())
    val sellerInventoryLedger: StateFlow<List<CoinSellerInventoryTx>> = _sellerInventoryLedger.asStateFlow()

    private val _allDiamondLedger = MutableStateFlow<List<DiamondLedgerEntry>>(emptyList())
    val allDiamondLedger: StateFlow<List<DiamondLedgerEntry>> = _allDiamondLedger.asStateFlow()

    private val _coinEconomyLedger = MutableStateFlow<List<CoinEconomyLedgerEntry>>(emptyList())
    val coinEconomyLedger: StateFlow<List<CoinEconomyLedgerEntry>> = _coinEconomyLedger.asStateFlow()

    val badgeCatalog: StateFlow<List<BadgeCatalogItem>> = com.example.core.ResilientFlow.run {
        repo.observeBadgeCatalog()
            .map { remote ->
                val byId = LinkedHashMap<String, BadgeCatalogItem>()
                EnterpriseCatalogs.builtInBadges.forEach { byId[it.id] = it }
                remote.forEach { byId[it.id] = it }
                byId.values.toList()
            }
            .resilient("ent_badge_catalog", EnterpriseCatalogs.builtInBadges)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EnterpriseCatalogs.builtInBadges)

    val frameCatalog: StateFlow<List<FrameCatalogItem>> = com.example.core.ResilientFlow.run {
        repo.observeFrameCatalog()
            .map { remote ->
                val byId = LinkedHashMap<String, FrameCatalogItem>()
                EnterpriseCatalogs.builtInFrames.forEach { byId[it.id] = it }
                remote.forEach { byId[it.id] = it }
                byId.values.toList()
            }
            .resilient("ent_frame_catalog", EnterpriseCatalogs.builtInFrames)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EnterpriseCatalogs.builtInFrames)

    private val _globalSearchQuery = MutableStateFlow("")
    val globalSearchQuery: StateFlow<String> = _globalSearchQuery.asStateFlow()

    val globalSearchResults: StateFlow<List<GlobalUserSearchHit>> = combine(
        _globalSearchQuery,
        _allUsers,
        _allCoinSellers,
        _allAgencies
    ) { query, users, sellers, agencies ->
        CeoAdminEconomyEngine.searchGlobalUsers(
            query = query,
            users = users,
            sellers = sellers,
            agencies = agencies,
            limit = 60
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedUser360 = MutableStateFlow<User360Summary?>(null)
    val selectedUser360: StateFlow<User360Summary?> = _selectedUser360.asStateFlow()

    private val _user360Loading = MutableStateFlow(false)
    val user360Loading: StateFlow<Boolean> = _user360Loading.asStateFlow()

    private val _lastTransferReceipt = MutableStateFlow<String?>(null)
    val lastTransferReceipt: StateFlow<String?> = _lastTransferReceipt.asStateFlow()

    fun clearBadgeUploadState() { _badgeUploadState.value = MediaUploadState.Idle }
    fun clearLastTransferReceipt() { _lastTransferReceipt.value = null }
    fun clearUser360() { _selectedUser360.value = null }
    fun updateGlobalSearchQuery(query: String) { _globalSearchQuery.value = query }

    private val _coinTxBusy = MutableStateFlow(false)
    val coinTxBusy: StateFlow<Boolean> = _coinTxBusy.asStateFlow()

    private var baseJobs: MutableList<Job> = mutableListOf()
    private var rbacJobs: MutableList<Job> = mutableListOf()

    init {
        // Always observe user's own reward payouts & agency hosts (if owner) with crash-proof resilience
        baseJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeRewardsPayouts(recipientUidFilter = uid).resilient("ent_my_rewards", emptyList()) }
                .collect { _myRewards.value = it }
        }
        baseJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeAllHosts(agencyUidFilter = uid).resilient("ent_agency_hosts", emptyList()) }
                .collect { _agencyHosts.value = it }
        }
        baseJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeAllAgencies(bdUidFilter = uid).resilient("ent_bd_agencies", emptyList()) }
                .collect { _bdAgencies.value = it }
        }

        // Re-bind privileged listeners whenever staffRole or coinSeller changes
        baseJobs += viewModelScope.launch {
            combine(myStaffRole, myCoinSeller) { staff, seller -> Pair(staff, seller) }
                .collectLatest { (staff, seller) ->
                    rebindPrivilegedListeners(staff, seller)
                }
        }
    }

    fun stopAllListeners() {
        baseJobs.forEach { it.cancel() }
        baseJobs.clear()
        rbacJobs.forEach { it.cancel() }
        rbacJobs.clear()
    }

    private fun <T> launchResilientRbac(tag: String, flow: Flow<T>, onEach: (T) -> Unit) {
        rbacJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { flow.resilient("rbac_$tag") }
                .collect { onEach(it) }
        }
    }

    private fun rebindPrivilegedListeners(staff: StaffRole?, seller: CoinSeller?) {
        rbacJobs.forEach { it.cancel() }
        rbacJobs.clear()

        val canUsers = isCeo || staff?.hasPermission(AdminPermission.USER_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.COIN_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.COIN_SELLER_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.AGENCY_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.HOST_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.REPORTS) == true ||
            seller?.active == true

        if (canUsers) {
            launchResilientRbac("allUsers", repo.observeAllUsers()) { _allUsers.value = it }
        }
        if (isCeo || staff?.hasPermission(AdminPermission.ADMIN_CREATION) == true ||
            staff?.hasPermission(AdminPermission.PERMISSION_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.AGENCY_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.REPORTS) == true
        ) {
            launchResilientRbac("staffRoles", repo.observeAllStaffRoles()) { _allStaffRoles.value = it }
        }
        if (isCeo || staff?.hasPermission(AdminPermission.COIN_SELLER_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.REPORTS) == true
        ) {
            launchResilientRbac("coinSellers", repo.observeAllCoinSellers(false)) { _allCoinSellers.value = it }
        }
        if (isCeo || staff?.hasPermission(AdminPermission.COIN_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.COIN_SELLER_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.REPORTS) == true
        ) {
            launchResilientRbac("coinRecharges", repo.observeCoinRecharges(null)) { _coinRecharges.value = it }
        } else if (seller?.active == true) {
            launchResilientRbac("myCoinRecharges", repo.observeCoinRecharges(uid)) { _coinRecharges.value = it }
        }
        if (isCeo || staff?.hasPermission(AdminPermission.AGENCY_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.REPORTS) == true
        ) {
            launchResilientRbac("agencies", repo.observeAllAgencies(null)) { _allAgencies.value = it }
        }
        if (isCeo || staff?.hasPermission(AdminPermission.HOST_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.AGENCY_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.REPORTS) == true
        ) {
            launchResilientRbac("hosts", repo.observeAllHosts(null)) { _allHosts.value = it }
        }
        if (isCeo || staff?.hasPermission(AdminPermission.LIVE_ROOM_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.LIVE_BOOST) == true ||
            staff?.hasPermission(AdminPermission.REPORTS) == true
        ) {
            launchResilientRbac("liveRooms", repo.observeAllLiveRooms()) { _allLiveRooms.value = it }
            launchResilientRbac("seatLocks", seatLockRepo.observeAllActiveSeatLocks()) { _allActiveSeatLocks.value = it }
        }
        if (isCeo || staff?.hasPermission(AdminPermission.USER_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.REPORTS) == true
        ) {
            launchResilientRbac("vipMemberships", levelVipRepo.observeAllVipMemberships()) { _allVipMemberships.value = it }
        }
        if (isCeo || staff?.hasPermission(AdminPermission.BANNER_MANAGEMENT) == true) {
            launchResilientRbac("allBanners", repo.observeAllBanners()) { _allBanners.value = it }
        }
        if (isCeo || staff?.hasPermission(AdminPermission.REWARDS_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.REPORTS) == true
        ) {
            launchResilientRbac("rewardsPayouts", repo.observeRewardsPayouts(null)) { _rewardsPayouts.value = it }
        }
        if (isCeo || staff?.hasPermission(AdminPermission.WITHDRAWAL_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.REPORTS) == true
        ) {
            launchResilientRbac("withdrawals", repo.observeAllWithdrawals()) { _allWithdrawals.value = it }
        }
        if (isCeo || staff?.hasPermission(AdminPermission.REPORTS) == true) {
            launchResilientRbac("auditLogs", repo.observeAuditLogs()) { _auditLogs.value = it }
            launchResilientRbac("adminAuditLogs", repo.observeAdminAuditLogs()) { _adminAuditLogs.value = it }
            launchResilientRbac("diamondLedger", repo.observeAllDiamondLedger()) { _allDiamondLedger.value = it }
        }
        if (isCeo || staff?.hasPermission(AdminPermission.REPORTS) == true ||
            staff?.hasPermission(AdminPermission.COIN_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.WITHDRAWAL_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.COIN_SELLER_MANAGEMENT) == true
        ) {
            launchResilientRbac("coinEconomyLedger", repo.observeCoinEconomyLedger()) { _coinEconomyLedger.value = it }
        }
        if (isCeo || staff?.hasPermission(AdminPermission.COIN_SELLER_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.COIN_MANAGEMENT) == true ||
            staff?.hasPermission(AdminPermission.REPORTS) == true
        ) {
            launchResilientRbac("sellerLedger", repo.observeSellerInventoryLedger(null)) { _sellerInventoryLedger.value = it }
        } else if (seller?.active == true) {
            launchResilientRbac("mySellerLedger", repo.observeSellerInventoryLedger(uid)) { _sellerInventoryLedger.value = it }
        }
    }

    // --- PERMISSION CHECKERS ---

    fun hasPerm(perm: AdminPermission): Boolean {
        if (isCeo) return true
        return myStaffRole.value?.hasPermission(perm) == true
    }

    fun hasAnyAdminAccess(): Boolean =
        isCeo || (myStaffRole.value?.active == true && myStaffRole.value?.enabledCount()?.let { it > 0 } == true)

    fun isBdManager(): Boolean =
        isCeo || (myStaffRole.value?.active == true && myStaffRole.value?.role == StaffRoleType.BD_MANAGER.code)

    fun isActiveCoinSeller(): Boolean = myCoinSeller.value?.active == true

    private fun actorName(): String = firebaseUser?.displayName?.ifBlank { null } ?: if (isCeo) "CEO Super Admin" else "Staff"

    private fun actorRoleCode(): String = when {
        isCeo -> "ceo"
        myStaffRole.value?.active == true -> myStaffRole.value!!.role
        myCoinSeller.value?.active == true -> "coin_seller"
        else -> "user"
    }

    // --- 13 REAL-TIME EXECUTIVE KPIs (FILTERED BY DAILY / WEEKLY / MONTHLY) ---

    val ceoKpis: StateFlow<CeoDashboardKpis> = combine(
        combine(_allUsers, _allLiveRooms, _allAgencies, _allHosts, _allCoinSellers) { u, r, a, h, cs ->
            KpiCoreTuple(u, r, a, h, cs)
        },
        combine(_allStaffRoles, _coinRecharges, _allWithdrawals, _rewardsPayouts, _selectedTimeframe) { st, chg, wd, rw, tf ->
            KpiFinTuple(st, chg, wd, rw, tf)
        }
    ) { core, fin ->
        val cutoffMillis = System.currentTimeMillis() - fin.timeframe.daysWindow * 86_400_000L
        val rechargesInWindow = fin.recharges.filter { (it.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= cutoffMillis }
        val withdrawalsInWindow = fin.withdrawals.filter { (it.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= cutoffMillis }
        val rewardsInWindow = fin.rewards.filter { (it.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= cutoffMillis }

        val coinsDistributed = rechargesInWindow.filter { it.direction == "add" }.sumOf { it.amountCoins.toLong() }
        val giftsVolume = core.rooms.sumOf { it.pointsEarned.toLong() }
        val commissions = rechargesInWindow.sumOf { it.commissionCoins.toLong() } +
            rewardsInWindow.filter { it.status == "paid" }.sumOf { it.amountCoins.toLong() }

        CeoDashboardKpis(
            totalUsers = core.users.size,
            activeUsers = core.users.count { it.accountStatus == "active" },
            inactiveUsers = core.users.count { it.accountStatus != "active" },
            onlineUsers = core.users.count { it.online && it.accountStatus == "active" },
            totalLiveRooms = core.rooms.size,
            activeLiveRooms = core.rooms.count { it.status == "live" },
            totalAgencies = core.agencies.size,
            totalHosts = core.hosts.size,
            totalCoinSellers = core.coinSellers.count { it.active },
            totalAdmins = fin.staff.count { it.active } + 1, // +1 bootstrapped CEO
            totalCoinsDistributed = coinsDistributed,
            totalGiftsVolume = giftsVolume,
            totalWithdrawalsPoints = withdrawalsInWindow.sumOf { it.amountPoints.toLong() },
            pendingWithdrawalsCount = fin.withdrawals.count { it.status == "pending" },
            totalRevenueEstimate = (coinsDistributed + giftsVolume) / 100L,
            totalCommissionsPaid = commissions
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), CeoDashboardKpis())

    private data class KpiCoreTuple(
        val users: List<UserProfile>,
        val rooms: List<LiveRoom>,
        val agencies: List<AgentProfile>,
        val hosts: List<HostRecord>,
        val coinSellers: List<CoinSeller>
    )

    private data class KpiFinTuple(
        val staff: List<StaffRole>,
        val recharges: List<CoinRecharge>,
        val withdrawals: List<WithdrawalRequest>,
        val rewards: List<RewardPayout>,
        val timeframe: ReportTimeframe
    )

    fun selectTimeframe(tf: ReportTimeframe) {
        _selectedTimeframe.value = tf
    }

    // --- COMMAND ACTIONS ---

    fun searchTargetUser(query: String) {
        viewModelScope.launch {
            val found = repo.findUserByQuery(query)
            _lookupUser.value = found
            if (found == null) _snackbar.tryEmit("No user found for '$query'")
        }
    }

    fun inspectUserWallet(targetUid: String) {
        viewModelScope.launch {
            _inspectedUserTx.value = repo.loadUserWalletHistory(targetUid)
        }
    }

    fun updateUserProfileAdmin(
        target: UserProfile,
        displayName: String,
        lalaId: String,
        vipTier: Int,
        specialBadge: String,
        accountStatus: String
    ) {
        if (!hasPerm(AdminPermission.USER_MANAGEMENT) && !hasPerm(AdminPermission.MODERATION)) {
            _snackbar.tryEmit("Permission denied: User Management is disabled.")
            return
        }
        viewModelScope.launch {
            val res = repo.updateUserByStaff(
                uid, actorName(), actorRoleCode(), target, displayName, lalaId, vipTier, specialBadge, accountStatus
            )
            _snackbar.tryEmit(if (res.isSuccess) "Updated ${target.displayName}" else (res.exceptionOrNull()?.message ?: "Update failed"))
        }
    }

    fun inspectUser360(user: UserProfile) {
        viewModelScope.launch {
            _user360Loading.value = true
            try {
                _selectedUser360.value = repo.loadUser360Summary(
                    user = user,
                    sellers = _allCoinSellers.value,
                    agencies = _allAgencies.value,
                    hosts = _allHosts.value
                )
            } finally {
                _user360Loading.value = false
            }
        }
    }

    fun inspectUser360ByQuery(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _user360Loading.value = true
            try {
                val found = repo.findUserByQuery(query)
                if (found != null) {
                    _selectedUser360.value = repo.loadUser360Summary(
                        user = found,
                        sellers = _allCoinSellers.value,
                        agencies = _allAgencies.value,
                        hosts = _allHosts.value
                    )
                } else {
                    _snackbar.tryEmit("No user found matching '$query'")
                }
            } finally {
                _user360Loading.value = false
            }
        }
    }

    fun adjustUserCoins(
        target: UserProfile,
        amountCoins: Long,
        direction: String,
        packageLabel: String,
        note: String,
        asCoinSeller: Boolean = false
    ) {
        if (_coinTxBusy.value) {
            _snackbar.tryEmit("A coin transaction is already in progress. Please wait...")
            return
        }
        val seller = myCoinSeller.value
        val roleForTx = when {
            asCoinSeller && seller?.active == true -> "coin_seller"
            isCeo -> "ceo"
            hasPerm(AdminPermission.COIN_MANAGEMENT) -> "admin"
            else -> {
                _snackbar.tryEmit("Permission denied: Coin Management is not enabled.")
                return
            }
        }
        val txIdempotencyKey = "rcg_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().replace("-", "").take(10)}"
        viewModelScope.launch {
            _coinTxBusy.value = true
            try {
                val res = repo.adjustUserCoins(
                    actorUid = uid,
                    actorName = actorName(),
                    actorRole = roleForTx,
                    target = target,
                    amountCoins = amountCoins,
                    direction = direction,
                    packageLabel = packageLabel,
                    note = note,
                    sellerRecord = if (roleForTx == "coin_seller") seller else null,
                    idempotencyKey = txIdempotencyKey
                )
                res.onSuccess { receipt ->
                    _lastTransferReceipt.value = "$receipt • ${if (direction == "add") "+" else "-"}$amountCoins coins → ${target.displayName} (ID ${target.lalaId})"
                    _snackbar.tryEmit("Success! Receipt $receipt (${if (direction == "add") "+" else "-"}$amountCoins coins)")
                    _lookupUser.value = repo.findUserByQuery(target.userId)
                    if (_selectedUser360.value?.user?.userId == target.userId) inspectUser360(target)
                }.onFailure { err ->
                    _snackbar.tryEmit(err.message ?: "Coin transaction failed")
                }
            } finally {
                _coinTxBusy.value = false
            }
        }
    }

    /**
     * Unlimited CEO/Admin coin assignment directly to an Agency account (resolves the agency owner
     * profile and records agency identity in the immutable ledger and admin audit log).
     */
    fun adjustAgencyOwnerCoins(
        agency: AgentProfile,
        amountCoins: Long,
        direction: String,
        packageLabel: String,
        note: String
    ) {
        if (!isCeo && !hasPerm(AdminPermission.COIN_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Coin Management is not enabled.")
            return
        }
        if (_coinTxBusy.value) {
            _snackbar.tryEmit("A coin transaction is already in progress. Please wait...")
            return
        }
        viewModelScope.launch {
            val ownerProfile = _allUsers.value.firstOrNull { it.userId == agency.agentUid }
                ?: repo.findUserByQuery(agency.agentUid)
            if (ownerProfile == null) {
                _snackbar.tryEmit("Agency owner account (${agency.agentUid}) not found.")
                return@launch
            }
            val agencyTag = "[Agency: ${agency.agencyName} • Code ${agency.inviteCode}]"
            val mergedNote = if (note.isBlank()) agencyTag else "$agencyTag $note"
            adjustUserCoins(
                target = ownerProfile,
                amountCoins = amountCoins,
                direction = direction,
                packageLabel = packageLabel.ifBlank { "Agency Unlimited Coin Allocation" },
                note = mergedNote,
                asCoinSeller = false
            )
        }
    }

    fun appointCoinSeller(
        target: UserProfile,
        coinBalance: Long,
        dailyLimit: Long = 0L,
        maxPerTx: Long = 0L,
        commissionRate: Int,
        active: Boolean,
        customSellerCode: String? = null,
        badgeOverride: Boolean = false
    ) {
        if (!hasPerm(AdminPermission.COIN_SELLER_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Coin Seller Management is disabled.")
            return
        }
        viewModelScope.launch {
            val res = repo.appointOrUpdateCoinSeller(
                actorUid = uid,
                actorName = actorName(),
                actorRole = actorRoleCode(),
                target = target,
                coinBalance = coinBalance,
                dailyLimit = dailyLimit,
                maxPerTx = maxPerTx,
                commissionRate = commissionRate,
                active = active,
                customSellerCode = customSellerCode,
                badgeOverride = badgeOverride
            )
            res.onSuccess { code ->
                _snackbar.tryEmit("${target.displayName} ($code) Coin Seller ${if (active) "activated with badge" else "disabled"}!")
                if (_selectedUser360.value?.user?.userId == target.userId) inspectUser360(target)
            }.onFailure { err ->
                _snackbar.tryEmit(err.message ?: "Failed to update Coin Seller")
            }
        }
    }

    fun removeCoinSeller(target: UserProfile, reason: String) {
        if (!hasPerm(AdminPermission.COIN_SELLER_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Coin Seller Management is disabled.")
            return
        }
        viewModelScope.launch {
            val res = repo.removeCoinSellerRole(uid, actorName(), actorRoleCode(), target, reason)
            _snackbar.tryEmit(
                if (res.isSuccess) "Removed Coin Seller role & synced badge for ${target.displayName}."
                else (res.exceptionOrNull()?.message ?: "Failed to remove Coin Seller")
            )
            if (res.isSuccess && _selectedUser360.value?.user?.userId == target.userId) {
                inspectUser360(target)
            }
        }
    }

    fun adjustSellerInventory(
        seller: CoinSeller,
        amountCoins: Long,
        direction: String,
        reason: String
    ) {
        if (!isCeo && !hasPerm(AdminPermission.COIN_SELLER_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Coin Seller Inventory control requires CEO or Coin Seller Management.")
            return
        }
        viewModelScope.launch {
            val res = repo.adjustCoinSellerInventory(
                actorUid = uid,
                actorName = actorName(),
                actorRole = actorRoleCode(),
                seller = seller,
                amountCoins = amountCoins,
                direction = direction,
                reason = reason
            )
            res.onSuccess { newStock ->
                _snackbar.tryEmit("${seller.displayName} (${seller.sellerCode}) stock updated -> $newStock coins")
                val inspected = _selectedUser360.value?.user
                if (inspected != null && inspected.userId == seller.sellerUid) {
                    inspectUser360(inspected)
                }
            }.onFailure { err ->
                _snackbar.tryEmit(err.message ?: "Inventory adjustment failed")
            }
        }
    }

    fun mutateUserBadgeOrFrame(
        target: UserProfile,
        isBadge: Boolean,
        action: String,
        itemId: String,
        replaceWithId: String? = null,
        reason: String = ""
    ) {
        if (!isCeo && !hasPerm(AdminPermission.USER_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Badge & Frame Management requires CEO or User Management.")
            return
        }
        viewModelScope.launch {
            val res = repo.mutateUserBadgeOrFrame(
                actorUid = uid,
                actorName = actorName(),
                actorRole = actorRoleCode(),
                target = target,
                isBadge = isBadge,
                action = action,
                itemId = itemId,
                replaceWithId = replaceWithId,
                reason = reason
            )
            res.onSuccess {
                val label = if (isBadge) "Badge" else "Frame"
                _snackbar.tryEmit("$label ${action}ed for ${target.displayName}!")
                if (_selectedUser360.value?.user?.userId == target.userId) inspectUser360(target)
            }.onFailure { err ->
                _snackbar.tryEmit(err.message ?: "Failed to update identity asset")
            }
        }
    }

    fun setCoinSellerBadgeOverride(target: UserProfile, overrideEnabled: Boolean, showBadge: Boolean) {
        if (!isCeo && !hasPerm(AdminPermission.COIN_SELLER_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied.")
            return
        }
        viewModelScope.launch {
            val res = repo.setCoinSellerBadgeOverride(
                uid, actorName(), actorRoleCode(), target, overrideEnabled, showBadge
            )
            _snackbar.tryEmit(
                if (res.isSuccess) "Coin Seller badge override updated for ${target.displayName}."
                else (res.exceptionOrNull()?.message ?: "Override update failed")
            )
            if (res.isSuccess && _selectedUser360.value?.user?.userId == target.userId) inspectUser360(target)
        }
    }

    fun saveCustomBadge(
        name: String,
        category: String,
        emoji: String,
        colorHex: String,
        pickedImageUri: Uri?
    ) {
        if (!isCeo) {
            _snackbar.tryEmit("CEO Super Admin access required to create custom badges.")
            return
        }
        if (name.isBlank()) {
            _snackbar.tryEmit("Badge name is required.")
            return
        }
        viewModelScope.launch {
            var uploadedUrl = ""
            if (pickedImageUri != null) {
                _badgeUploadState.value = MediaUploadState.Preparing("Official Badge")
                val up = mediaRepo.uploadPickedImage(
                    uri = pickedImageUri,
                    folder = MediaFolder.OFFICIAL_BADGE,
                    linkedCollection = "badgeCatalog",
                    linkedField = "iconUrl",
                    onProgress = { p -> _badgeUploadState.value = MediaUploadState.Uploading(p, "Official Badge") }
                )
                up.onSuccess {
                    uploadedUrl = it.record.downloadUrl
                    _badgeUploadState.value = MediaUploadState.Success(uploadedUrl, "Official Badge", it.deduplicated)
                }.onFailure { err ->
                    _badgeUploadState.value = MediaUploadState.Error(err.message ?: "Upload failed", "Official Badge")
                    _snackbar.tryEmit(err.message ?: "Badge artwork upload failed")
                    return@launch
                }
            }
            val res = repo.upsertBadgeCatalogItem(
                actorUid = uid,
                actorName = actorName(),
                item = BadgeCatalogItem(
                    id = "",
                    name = name.trim(),
                    category = category.trim().ifBlank { "custom" },
                    emoji = emoji.trim().ifBlank { "🏅" },
                    iconUrl = uploadedUrl,
                    colorHex = colorHex.trim().ifBlank { "#F5C451" },
                    active = true
                )
            )
            _snackbar.tryEmit(
                if (res.isSuccess) "Official badge '$name' saved to catalog!"
                else (res.exceptionOrNull()?.message ?: "Failed to save badge")
            )
        }
    }

    fun saveCustomFrame(
        name: String,
        rarity: String,
        emoji: String,
        accentHex: String,
        pickedImageUri: Uri?
    ) {
        if (!isCeo) {
            _snackbar.tryEmit("CEO Super Admin access required to create custom frames.")
            return
        }
        if (name.isBlank()) {
            _snackbar.tryEmit("Frame name is required.")
            return
        }
        viewModelScope.launch {
            var uploadedUrl = ""
            if (pickedImageUri != null) {
                _badgeUploadState.value = MediaUploadState.Preparing("Official Frame")
                val up = mediaRepo.uploadPickedImage(
                    uri = pickedImageUri,
                    folder = MediaFolder.OFFICIAL_FRAME,
                    linkedCollection = "frameCatalog",
                    linkedField = "previewUrl",
                    onProgress = { p -> _badgeUploadState.value = MediaUploadState.Uploading(p, "Official Frame") }
                )
                up.onSuccess {
                    uploadedUrl = it.record.downloadUrl
                    _badgeUploadState.value = MediaUploadState.Success(uploadedUrl, "Official Frame", it.deduplicated)
                }.onFailure { err ->
                    _badgeUploadState.value = MediaUploadState.Error(err.message ?: "Upload failed", "Official Frame")
                    _snackbar.tryEmit(err.message ?: "Frame artwork upload failed")
                    return@launch
                }
            }
            val res = repo.upsertFrameCatalogItem(
                actorUid = uid,
                actorName = actorName(),
                item = FrameCatalogItem(
                    id = "",
                    name = name.trim(),
                    rarity = rarity.trim().ifBlank { "Gold" },
                    emoji = emoji.trim().ifBlank { "👑" },
                    previewUrl = uploadedUrl,
                    accentHex = accentHex.trim().ifBlank { "#F5C451" },
                    active = true
                )
            )
            _snackbar.tryEmit(
                if (res.isSuccess) "Official frame '$name' saved to catalog!"
                else (res.exceptionOrNull()?.message ?: "Failed to save frame")
            )
        }
    }

    fun saveAgency(
        owner: UserProfile,
        agencyName: String,
        country: String,
        agentLevel: String,
        commissionRate: Int,
        dailyTarget: Int,
        monthlyTarget: Int,
        bdManagerUid: String?,
        bdManagerName: String?,
        enabled: Boolean
    ) {
        if (!hasPerm(AdminPermission.AGENCY_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Agency Management is disabled.")
            return
        }
        viewModelScope.launch {
            val res = repo.createOrUpdateAgency(
                uid, actorName(), actorRoleCode(), owner, agencyName, country, agentLevel,
                commissionRate, dailyTarget, monthlyTarget, bdManagerUid, bdManagerName, enabled
            )
            _snackbar.tryEmit(
                if (res.isSuccess) "Agency '$agencyName' saved & owner portal ${if (enabled) "enabled" else "disabled"}."
                else (res.exceptionOrNull()?.message ?: "Failed to save agency")
            )
        }
    }

    fun transferAgencyOwner(agency: AgentProfile, newOwner: UserProfile) {
        if (!hasPerm(AdminPermission.AGENCY_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Agency Management is disabled.")
            return
        }
        viewModelScope.launch {
            val res = repo.transferAgencyOwnership(uid, actorName(), actorRoleCode(), agency, newOwner)
            _snackbar.tryEmit(
                if (res.isSuccess) "Transferred '${agency.agencyName}' to ${newOwner.displayName}."
                else (res.exceptionOrNull()?.message ?: "Transfer failed")
            )
        }
    }

    fun saveHostRecord(
        target: UserProfile,
        agency: AgentProfile?,
        verified: Boolean,
        status: String,
        commissionRate: Int,
        monthlySalaryCoins: Int
    ) {
        if (!hasPerm(AdminPermission.HOST_MANAGEMENT) && !hasPerm(AdminPermission.AGENCY_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Host Management is disabled.")
            return
        }
        viewModelScope.launch {
            val res = repo.upsertHost(
                uid, actorName(), actorRoleCode(), target, agency, verified, status, commissionRate, monthlySalaryCoins
            )
            _snackbar.tryEmit(
                if (res.isSuccess) "Host ${target.displayName} updated ($status)."
                else (res.exceptionOrNull()?.message ?: "Failed to update host")
            )
        }
    }

    fun moderateRoom(room: LiveRoom, status: String, bannerText: String, locked: Boolean) {
        if (!hasPerm(AdminPermission.LIVE_ROOM_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Live Room Management is disabled.")
            return
        }
        viewModelScope.launch {
            val res = repo.updateLiveRoomModeration(uid, actorName(), actorRoleCode(), room, status, bannerText, locked)
            _snackbar.tryEmit(if (res.isSuccess) "Room '${room.title}' updated ($status)." else (res.exceptionOrNull()?.message ?: "Failed"))
        }
    }

    fun boostRoom(room: LiveRoom, boosted: Boolean, featured: Boolean, multiplier: Int, bannerText: String) {
        if (!hasPerm(AdminPermission.LIVE_BOOST)) {
            _snackbar.tryEmit("Permission denied: Live Boost is disabled.")
            return
        }
        viewModelScope.launch {
            val res = repo.updateLiveRoomBoost(uid, actorName(), actorRoleCode(), room, boosted, featured, multiplier, bannerText)
            _snackbar.tryEmit(if (res.isSuccess) "Room boost saved (x$multiplier)." else (res.exceptionOrNull()?.message ?: "Failed"))
        }
    }

    private suspend fun uploadBannerMediaUri(uri: Uri, mediaType: String): Result<String> {
        val label = if (mediaType == "video") "Banner Video" else "Banner Poster"
        _bannerUploadState.value = MediaUploadState.Preparing(label)
        val uploadResult = if (mediaType == "video") {
            mediaRepo.uploadPickedVideo(
                uri = uri,
                folder = MediaFolder.OFFICIAL_BANNER,
                linkedCollection = "promoBanners",
                linkedField = "mediaUrl",
                onProgress = { p -> _bannerUploadState.value = MediaUploadState.Uploading(p, label) }
            )
        } else {
            mediaRepo.uploadPickedImage(
                uri = uri,
                folder = MediaFolder.OFFICIAL_BANNER,
                linkedCollection = "promoBanners",
                linkedField = "mediaUrl",
                onProgress = { p -> _bannerUploadState.value = MediaUploadState.Uploading(p, label) }
            )
        }
        return uploadResult.map { it.record.downloadUrl }
    }

    fun createBanner(
        title: String,
        subtitle: String,
        placement: String,
        actionTarget: String,
        startDate: String,
        endDate: String,
        mediaType: String = "image",
        mediaUrl: String? = null,
        autoPlay: Boolean = true,
        promoCategory: String = "banner",
        pickedImageUri: Uri? = null,
        description: String = "",
        placements: List<String> = emptyList(),
        priority: Int = 50,
        published: Boolean = true,
        targetAudience: String = "all",
        thumbnailUrl: String? = null
    ) {
        if (!hasPerm(AdminPermission.BANNER_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Banner Management is disabled.")
            return
        }
        viewModelScope.launch {
            val resolvedMediaUrl = if (pickedImageUri != null) {
                uploadBannerMediaUri(pickedImageUri, mediaType).getOrElse { err ->
                    val msg = err.message ?: "Banner media upload failed"
                    _bannerUploadState.value = MediaUploadState.Error(msg, if (mediaType == "video") "Banner Video" else "Banner Poster")
                    _snackbar.tryEmit("Banner upload error: $msg")
                    return@launch
                }
            } else {
                mediaUrl
            }
            val res = repo.createPromoBanner(
                actorUid = uid,
                actorName = actorName(),
                actorRole = actorRoleCode(),
                title = title,
                subtitle = subtitle,
                placement = placement,
                actionTarget = actionTarget,
                startDate = startDate,
                endDate = endDate,
                mediaType = mediaType,
                mediaUrl = resolvedMediaUrl,
                autoPlay = autoPlay,
                promoCategory = promoCategory,
                description = description,
                placements = placements,
                priority = priority,
                published = published,
                targetAudience = targetAudience,
                thumbnailUrl = thumbnailUrl
            )
            if (res.isSuccess) {
                if (pickedImageUri != null && resolvedMediaUrl != null) {
                    _bannerUploadState.value = MediaUploadState.Success(resolvedMediaUrl, if (mediaType == "video") "Banner Video" else "Banner Poster")
                }
                _snackbar.tryEmit(if (published) "Banner '$title' published live globally!" else "Banner '$title' saved as draft.")
            } else {
                val msg = res.exceptionOrNull()?.message ?: "Failed to save banner"
                _bannerUploadState.value = MediaUploadState.Error(msg, "Banner")
                _snackbar.tryEmit(msg)
            }
        }
    }

    fun updateBanner(
        banner: PromoBanner,
        title: String,
        subtitle: String,
        description: String,
        placement: String,
        placements: List<String>,
        actionTarget: String,
        startDate: String,
        endDate: String,
        mediaType: String,
        mediaUrl: String?,
        thumbnailUrl: String?,
        autoPlay: Boolean,
        priority: Int,
        published: Boolean,
        active: Boolean,
        targetAudience: String,
        pickedMediaUri: Uri? = null
    ) {
        if (!hasPerm(AdminPermission.BANNER_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Banner Management is disabled.")
            return
        }
        viewModelScope.launch {
            val resolvedMediaUrl = if (pickedMediaUri != null) {
                uploadBannerMediaUri(pickedMediaUri, mediaType).getOrElse { err ->
                    val msg = err.message ?: "Banner media upload failed"
                    _bannerUploadState.value = MediaUploadState.Error(msg, "Banner Media")
                    _snackbar.tryEmit("Banner upload error: $msg")
                    return@launch
                }
            } else {
                mediaUrl ?: banner.mediaUrl
            }
            val res = repo.updatePromoBanner(
                actorUid = uid,
                actorName = actorName(),
                actorRole = actorRoleCode(),
                banner = banner,
                title = title,
                subtitle = subtitle,
                description = description,
                placement = placement,
                placements = placements,
                actionTarget = actionTarget,
                startDate = startDate,
                endDate = endDate,
                mediaType = mediaType,
                mediaUrl = resolvedMediaUrl,
                thumbnailUrl = thumbnailUrl,
                autoPlay = autoPlay,
                priority = priority,
                published = published,
                active = active,
                targetAudience = targetAudience
            )
            if (res.isSuccess) {
                if (pickedMediaUri != null && resolvedMediaUrl != null) {
                    _bannerUploadState.value = MediaUploadState.Success(resolvedMediaUrl, "Banner Updated")
                }
                _snackbar.tryEmit("Banner '$title' updated globally!")
            } else {
                val msg = res.exceptionOrNull()?.message ?: "Update failed"
                _bannerUploadState.value = MediaUploadState.Error(msg, "Banner")
                _snackbar.tryEmit(msg)
            }
        }
    }

    fun toggleBanner(banner: PromoBanner, active: Boolean) {
        if (!hasPerm(AdminPermission.BANNER_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied.")
            return
        }
        viewModelScope.launch {
            val res = repo.toggleBannerActive(uid, actorName(), actorRoleCode(), banner, active)
            _snackbar.tryEmit(if (res.isSuccess) "Banner ${if (active) "activated" else "paused"}." else "Failed")
        }
    }

    fun setBannerPublished(banner: PromoBanner, published: Boolean) {
        if (!hasPerm(AdminPermission.BANNER_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied.")
            return
        }
        viewModelScope.launch {
            val res = repo.setBannerPublished(uid, actorName(), actorRoleCode(), banner, published)
            _snackbar.tryEmit(if (res.isSuccess) "Banner ${if (published) "published live" else "unpublished (draft)"}." else "Failed")
        }
    }

    fun reorderBannerPriority(banner: PromoBanner, delta: Int) {
        if (!hasPerm(AdminPermission.BANNER_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied.")
            return
        }
        viewModelScope.launch {
            val next = (banner.priority + delta).coerceIn(0, 1000)
            val res = repo.updateBannerPriority(uid, actorName(), actorRoleCode(), banner, next)
            if (res.isSuccess) {
                _snackbar.tryEmit("Banner priority updated to $next.")
            } else {
                _snackbar.tryEmit(res.exceptionOrNull()?.message ?: "Reorder failed")
            }
        }
    }

    fun deleteBanner(banner: PromoBanner) {
        if (!hasPerm(AdminPermission.BANNER_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied.")
            return
        }
        viewModelScope.launch {
            val res = repo.deletePromoBanner(uid, actorName(), actorRoleCode(), banner)
            if (res.isSuccess) {
                mediaRepo.deleteStorageObjectByUrlIfOwned(banner.mediaUrl)
                _snackbar.tryEmit("Banner deleted.")
            } else {
                _snackbar.tryEmit(res.exceptionOrNull()?.message ?: "Delete failed")
            }
        }
    }

    fun trackBannerClick(banner: PromoBanner) {
        viewModelScope.launch { repo.trackBannerClick(banner, uid) }
    }

    fun trackBannerImpression(banner: PromoBanner) {
        viewModelScope.launch { repo.trackBannerImpression(banner, uid) }
    }

    fun saveStaffPermissions(
        target: UserProfile,
        roleType: StaffRoleType,
        active: Boolean,
        coinAdjustLimit: Long,
        enabledPerms: Set<AdminPermission>
    ) {
        if (!isCeo && !hasPerm(AdminPermission.ADMIN_CREATION) && !hasPerm(AdminPermission.PERMISSION_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Staff management is disabled.")
            return
        }
        if (!isCeo && (target.userId == uid || roleType == StaffRoleType.CEO || AdminPermission.PERMISSION_MANAGEMENT in enabledPerms)) {
            _snackbar.tryEmit("Security block: Cannot self-escalate or grant CEO / Permission Management.")
            return
        }
        viewModelScope.launch {
            val res = repo.saveStaffRole(uid, actorName(), actorRoleCode(), target, roleType, active, coinAdjustLimit, enabledPerms)
            _snackbar.tryEmit(
                if (res.isSuccess) "Saved ${roleType.displayName} (${enabledPerms.size}/14 permissions) for ${target.displayName}"
                else (res.exceptionOrNull()?.message ?: "Failed to save staff permissions")
            )
        }
    }

    fun createReward(
        recipient: UserProfile,
        recipientRole: String,
        cycle: String,
        title: String,
        amountCoins: Int
    ) {
        if (!hasPerm(AdminPermission.REWARDS_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Rewards Management is disabled.")
            return
        }
        viewModelScope.launch {
            val res = repo.createRewardPayout(uid, actorName(), actorRoleCode(), recipient, recipientRole, cycle, title, amountCoins)
            _snackbar.tryEmit(if (res.isSuccess) "Reward scheduled for ${recipient.displayName}." else (res.exceptionOrNull()?.message ?: "Failed"))
        }
    }

    fun setRewardStatus(reward: RewardPayout, newStatus: String) {
        if (!hasPerm(AdminPermission.REWARDS_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied.")
            return
        }
        viewModelScope.launch {
            val res = repo.updateRewardStatus(uid, actorName(), actorRoleCode(), reward, newStatus)
            _snackbar.tryEmit(if (res.isSuccess) "Reward marked $newStatus!" else (res.exceptionOrNull()?.message ?: "Failed"))
        }
    }

    fun setWithdrawalStatus(request: WithdrawalRequest, newStatus: String) {
        if (!hasPerm(AdminPermission.WITHDRAWAL_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Withdrawal Management is disabled.")
            return
        }
        viewModelScope.launch {
            val res = repo.updateWithdrawalStatus(uid, actorName(), actorRoleCode(), request, newStatus)
            _snackbar.tryEmit(if (res.isSuccess) "Withdrawal marked $newStatus!" else (res.exceptionOrNull()?.message ?: "Failed"))
        }
    }

    fun saveGlobalAppSettings(settings: AppSettings) {
        if (!isCeo) {
            _snackbar.tryEmit("CEO Super Admin access required for Application Settings.")
            return
        }
        viewModelScope.launch {
            val res = repo.saveAppSettings(uid, actorName(), settings)
            _snackbar.tryEmit(if (res.isSuccess) "Global Application Settings updated!" else (res.exceptionOrNull()?.message ?: "Save failed"))
        }
    }

    fun saveLegalPolicies(
        config: LegalPolicyConfig,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        if (!isCeo) {
            val err = IllegalAccessException("CEO Super Admin access required to publish Legal Policies.")
            _snackbar.tryEmit(err.message ?: "CEO Super Admin access required.")
            onResult(Result.failure(err))
            return
        }
        viewModelScope.launch {
            _policyPublishing.value = true
            try {
                val res = legalPolicyRepo.saveLegalPolicies(uid, actorName(), config)
                _snackbar.tryEmit(
                    if (res.isSuccess) "Lala Live Terms & Privacy Policies published live!"
                    else (res.exceptionOrNull()?.message ?: "Failed to publish policies")
                )
                onResult(res)
            } finally {
                _policyPublishing.value = false
            }
        }
    }

    fun publishOfficialAnnouncement(
        title: String,
        body: String,
        dateLabel: String,
        imageUrl: String?,
        pickedImageUri: Uri?,
        actionLabel: String,
        actionTarget: String,
        themeKey: String,
        onPublished: () -> Unit = {}
    ) {
        if (!isCeo) {
            _snackbar.tryEmit("CEO Super Admin access required to publish Official Announcements.")
            return
        }
        if (title.isBlank() || body.isBlank()) {
            _snackbar.tryEmit("Please enter announcement title and message.")
            return
        }
        viewModelScope.launch {
            _announcementPublishing.value = true
            try {
                var finalImageUrl = imageUrl?.trim()?.takeIf { it.isNotBlank() }
                if (pickedImageUri != null) {
                    _bannerUploadState.value = MediaUploadState.Preparing("Announcement Image")
                    val uploadRes = mediaRepo.uploadPickedImage(
                        uri = pickedImageUri,
                        folder = MediaFolder.OFFICIAL_ANNOUNCEMENT,
                        linkedCollection = "officialAnnouncements",
                        linkedField = "imageUrl",
                        onProgress = { p ->
                            _bannerUploadState.value = MediaUploadState.Uploading(p, "Announcement Image")
                        }
                    )
                    if (uploadRes.isSuccess) {
                        finalImageUrl = uploadRes.getOrNull()?.record?.downloadUrl
                    } else {
                        val msg = uploadRes.exceptionOrNull()?.message ?: "Announcement image upload failed"
                        _bannerUploadState.value = MediaUploadState.Error(msg, "Announcement Image")
                        _snackbar.tryEmit(msg)
                        return@launch
                    }
                }
                val res = officialAnnouncementRepo.publishAnnouncement(
                    title = title,
                    body = body,
                    dateLabel = dateLabel,
                    imageUrl = finalImageUrl,
                    actionLabel = actionLabel,
                    actionTarget = actionTarget,
                    themeKey = themeKey
                )
                if (res.isSuccess) {
                    if (pickedImageUri != null && finalImageUrl != null) {
                        _bannerUploadState.value = MediaUploadState.Success(finalImageUrl, "Announcement Image")
                    }
                    _snackbar.tryEmit("Official Announcement delivered to all users' inboxes!")
                    onPublished()
                } else {
                    val msg = res.exceptionOrNull()?.message ?: "Failed to publish announcement"
                    _bannerUploadState.value = MediaUploadState.Error(msg, "Announcement Image")
                    _snackbar.tryEmit(msg)
                }
            } finally {
                _announcementPublishing.value = false
            }
        }
    }

    fun deleteOfficialAnnouncement(announcementId: String) {
        if (!isCeo) return
        viewModelScope.launch {
            val existingImage = ceoOfficialAnnouncements.value.firstOrNull { it.id == announcementId }?.imageUrl
            val res = officialAnnouncementRepo.deleteAnnouncement(announcementId)
            if (res.isSuccess) {
                mediaRepo.deleteStorageObjectByUrlIfOwned(existingImage)
                _snackbar.tryEmit("Announcement removed from all inboxes")
            } else {
                _snackbar.tryEmit(res.exceptionOrNull()?.message ?: "Failed to remove announcement")
            }
        }
    }

    // --- PHASE 3: CEO LEVEL 1–100, CUSTOM BADGE ARTWORK, VIP 1–10 & GLOBAL SEAT MONITOR ---

    fun publishLevelConfig(draft: LevelConfig, changeNote: String, onDone: (Result<LevelConfig>) -> Unit = {}) {
        if (!isCeo) {
            val err = IllegalAccessException("CEO Super Admin access required.")
            _snackbar.tryEmit(err.message ?: "Access denied")
            onDone(Result.failure(err))
            return
        }
        viewModelScope.launch {
            val res = levelVipRepo.publishLevelConfigAsCeo(uid, actorName(), draft, changeNote)
            _snackbar.tryEmit(
                if (res.isSuccess) "Level 1–100 config published (v${res.getOrNull()?.version})!"
                else (res.exceptionOrNull()?.message ?: "Level config validation failed")
            )
            onDone(res)
        }
    }

    fun rollbackLevelConfig(targetVersion: LevelConfigVersion) {
        if (!isCeo) return
        viewModelScope.launch {
            val res = levelVipRepo.rollbackLevelConfigAsCeo(uid, actorName(), targetVersion)
            _snackbar.tryEmit(
                if (res.isSuccess) "Rolled back Level config to v${targetVersion.version}"
                else (res.exceptionOrNull()?.message ?: "Rollback failed")
            )
        }
    }

    fun uploadCustomLevelBadgeArtwork(level: Int, uri: Uri, onUploaded: (String) -> Unit) {
        if (!isCeo) {
            _snackbar.tryEmit("CEO access required to upload custom level badge artwork.")
            return
        }
        viewModelScope.launch {
            val label = "Level $level Badge"
            _badgeUploadState.value = MediaUploadState.Preparing(label)
            mediaRepo.uploadPickedImage(
                uri = uri,
                folder = MediaFolder.OFFICIAL_BANNER,
                linkedCollection = "levelConfigs",
                linkedDocId = "current",
                linkedField = "customBadgeUrls.$level",
                onProgress = { p -> _badgeUploadState.value = MediaUploadState.Uploading(p, label) }
            ).onSuccess { uploaded ->
                val url = uploaded.record.downloadUrl
                _badgeUploadState.value = MediaUploadState.Success(url, label, uploaded.deduplicated)
                _snackbar.tryEmit("Uploaded custom artwork for Level $level!")
                onUploaded(url)
            }.onFailure { err ->
                val msg = err.message ?: "Badge upload failed"
                _badgeUploadState.value = MediaUploadState.Error(msg, label)
                _snackbar.tryEmit(msg)
            }
        }
    }

    fun saveVipConfig(config: VipConfig) {
        if (!isCeo) {
            _snackbar.tryEmit("CEO Super Admin access required to edit VIP 1–10 plans.")
            return
        }
        viewModelScope.launch {
            val res = levelVipRepo.saveVipConfigAsCeo(uid, actorName(), config)
            _snackbar.tryEmit(if (res.isSuccess) "VIP 1–10 catalog saved live!" else (res.exceptionOrNull()?.message ?: "VIP save failed"))
        }
    }

    fun ceoGrantOrRevokeVip(target: UserProfile, tier: Int, durationDays: Int, note: String) {
        if (!isCeo) {
            _snackbar.tryEmit("CEO Super Admin access required.")
            return
        }
        viewModelScope.launch {
            val res = levelVipRepo.ceoGrantOrRevokeVip(uid, actorName(), target, tier, durationDays, note)
            _snackbar.tryEmit(
                if (res.isSuccess) {
                    if (tier == 0) "Revoked VIP for ${target.displayName}" else "Granted VIP $tier (${durationDays}d) to ${target.displayName}"
                } else (res.exceptionOrNull()?.message ?: "VIP update failed")
            )
        }
    }

    fun ceoForceReleaseSeat(lock: ActiveSeatLock) {
        if (!hasPerm(AdminPermission.LIVE_ROOM_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Live Room Management required.")
            return
        }
        viewModelScope.launch {
            val res = seatLockRepo.releaseSeatAtomic(lock.roomId, lock.seatId)
            _snackbar.tryEmit(
                if (res.isSuccess) "Force-released ${lock.userName} from Seat #${lock.seatNumber}"
                else (res.exceptionOrNull()?.message ?: "Force release failed")
            )
        }
    }

    fun ceoForceEndRoomWithReason(room: LiveRoom, reason: String) {
        if (!hasPerm(AdminPermission.LIVE_ROOM_MANAGEMENT)) {
            _snackbar.tryEmit("Permission denied: Live Room Management required.")
            return
        }
        viewModelScope.launch {
            val cleared = seatLockRepo.cleanupAllRoomSeatsOnClose(room.id).getOrDefault(0)
            val res = repo.updateLiveRoomModeration(
                actorUid = uid,
                actorName = actorName(),
                actorRole = actorRoleCode(),
                room = room,
                newStatus = "ended",
                bannerText = reason.ifBlank { "Closed by LALA LIVE Super Admin" }.take(120),
                moderationLocked = true
            )
            _snackbar.tryEmit(
                if (res.isSuccess) "Ended \"${room.title}\" & released $cleared active seat(s)"
                else (res.exceptionOrNull()?.message ?: "Failed to close room")
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopAllListeners()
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

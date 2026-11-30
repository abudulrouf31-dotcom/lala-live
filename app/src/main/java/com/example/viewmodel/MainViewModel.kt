package com.example.viewmodel

import android.app.Application
import android.os.Build
import android.util.Log
import android.view.TextureView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.AppPreferences
import com.example.core.PreferencesStore
import com.example.data.*
import com.example.data.level.*
import com.example.data.live.*
import com.example.data.media.FirebaseMediaRepository
import com.example.data.media.MediaFolder
import com.example.data.media.MediaMigrationManager
import com.example.data.media.MediaUploadState
import com.example.data.schema.FirestoreSchemaInitializer
import com.example.data.schema.Wallet
import android.net.Uri
import com.example.data.cosmetics.CosmeticsCatalogAndEngine
import com.example.data.cosmetics.EntryEffectDefinition
import com.example.data.cosmetics.ProfileFrameDefinition
import com.example.live.LiveSessionForegroundService
import com.example.live.music.LiveMusicPlayerController
import com.example.live.music.LiveMusicTrack
import com.example.live.music.LiveMusicUiState
import com.example.live.network.ConnectivityUiState
import com.example.live.network.LiveReconnectCoordinator
import com.example.live.network.SmartConnectivityMonitor
import com.example.live.zego.ZegoBeautySettings
import com.example.live.zego.ZegoConnectionState
import com.example.live.zego.ZegoExpressManager
import com.example.live.zego.ZegoSeatAudioSyncPlanner
import com.example.live.zego.ZegoSeatSyncCommand
import com.example.live.zego.ZegoSessionUiState
import com.example.live.zego.ZegoStreamRole
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainViewModel(
    application: Application,
    val uid: String
) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "MainViewModel"

        fun factory(application: Application, uid: String): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainViewModel(application, uid) as T
                }
            }
    }

    private val repo = LalaRepository(application)
    private val seatLockRepo = SeatLockRepository(application)
    private val levelVipRepo = LevelAndVipRepository(application)
    private val officialAnnouncementRepo = OfficialAnnouncementRepository(application)
    private val mediaRepo = FirebaseMediaRepository(application)
    private val mediaMigrationManager = MediaMigrationManager(application, mediaRepo)
    private val schemaInitializer = FirestoreSchemaInitializer(application)
    private val prefsStore = PreferencesStore(application)
    private val reconnectCoordinator = LiveReconnectCoordinator()
    private val zegoManager = ZegoExpressManager(application, reconnectCoordinator = reconnectCoordinator)
    private val musicController = LiveMusicPlayerController(application, zegoManager)
    private val connectivityMonitor = SmartConnectivityMonitor(
        context = application,
        onConnectionRestored = { onInternetRestored() },
        onConnectionLost = { onInternetLost() }
    )

    val zegoState: StateFlow<ZegoSessionUiState> = zegoManager.state
    val musicState: StateFlow<LiveMusicUiState> = musicController.state
    val connectivityState: StateFlow<ConnectivityUiState> = connectivityMonitor.state
    private var initialPrefsSyncedToZego = false

    private var hostHeartbeatJob: Job? = null
    private var activeHostSessionStartMillis: Long = 0L
    private var activeHostVerifiedHeartbeats: Int = 0
    private var activeHostPeakViewers: Int = 1

    private val _streamingLevelUpEvent = MutableStateFlow<Int?>(null)
    val streamingLevelUpEvent: StateFlow<Int?> = _streamingLevelUpEvent.asStateFlow()
    fun dismissStreamingLevelUpEvent() { _streamingLevelUpEvent.value = null }

    private val _coverUploadState = MutableStateFlow<MediaUploadState>(MediaUploadState.Idle)
    val coverUploadState: StateFlow<MediaUploadState> = _coverUploadState.asStateFlow()

    fun clearCoverUploadState() { _coverUploadState.value = MediaUploadState.Idle }

    val isCeo: Boolean = repo.isCurrentUserCeo()

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    private val _profileLoading = MutableStateFlow(true)
    val profileLoading: StateFlow<Boolean> = _profileLoading.asStateFlow()

    private val _userProfile = MutableStateFlow<UserProfile?>(null)
    val userProfile: StateFlow<UserProfile?> = _userProfile.asStateFlow()

    private val _legalConsentSaving = MutableStateFlow(false)
    val legalConsentSaving: StateFlow<Boolean> = _legalConsentSaving.asStateFlow()

    val preferences: StateFlow<AppPreferences> = prefsStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    private val _publicRooms = MutableStateFlow<List<LiveRoom>>(emptyList())
    val publicRooms: StateFlow<List<LiveRoom>> = _publicRooms.asStateFlow()

    private val _myHostRooms = MutableStateFlow<List<LiveRoom>>(emptyList())
    val myHostRooms: StateFlow<List<LiveRoom>> = _myHostRooms.asStateFlow()

    private val _liveEvents = MutableStateFlow<List<LiveEvent>>(emptyList())
    val liveEvents: StateFlow<List<LiveEvent>> = _liveEvents.asStateFlow()

    private val _squarePosts = MutableStateFlow<List<SquarePost>>(emptyList())
    val squarePosts: StateFlow<List<SquarePost>> = _squarePosts.asStateFlow()

    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    val conversations: StateFlow<List<Conversation>> = _conversations.asStateFlow()

    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    private val _officialAnnouncements = MutableStateFlow<List<OfficialAnnouncement>>(DefaultOfficialAnnouncements.list())
    val officialAnnouncements: StateFlow<List<OfficialAnnouncement>> = _officialAnnouncements.asStateFlow()

    private val _userWallets = MutableStateFlow<List<Wallet>>(emptyList())
    val userWallets: StateFlow<List<Wallet>> = _userWallets.asStateFlow()

    private val _walletTransactions = MutableStateFlow<List<WalletTransaction>>(emptyList())
    val walletTransactions: StateFlow<List<WalletTransaction>> = _walletTransactions.asStateFlow()

    private val _inventory = MutableStateFlow<List<InventoryItem>>(emptyList())
    val inventory: StateFlow<List<InventoryItem>> = _inventory.asStateFlow()

    private val _watchHistory = MutableStateFlow<List<WatchHistoryItem>>(emptyList())
    val watchHistory: StateFlow<List<WatchHistoryItem>> = _watchHistory.asStateFlow()

    private val _blockedUsers = MutableStateFlow<List<BlockedUser>>(emptyList())
    val blockedUsers: StateFlow<List<BlockedUser>> = _blockedUsers.asStateFlow()

    private val _myAgentProfile = MutableStateFlow<AgentProfile?>(null)
    val myAgentProfile: StateFlow<AgentProfile?> = _myAgentProfile.asStateFlow()

    private val _approvedAgents = MutableStateFlow<List<AgentProfile>>(emptyList())
    val approvedAgents: StateFlow<List<AgentProfile>> = _approvedAgents.asStateFlow()

    private val _hostApplications = MutableStateFlow<List<HostApplication>>(emptyList())
    val hostApplications: StateFlow<List<HostApplication>> = _hostApplications.asStateFlow()

    private val _supportDraft = MutableStateFlow<SupportDraft?>(null)
    val supportDraft: StateFlow<SupportDraft?> = _supportDraft.asStateFlow()

    private val _mySupportTickets = MutableStateFlow<List<SupportTicket>>(emptyList())
    val mySupportTickets: StateFlow<List<SupportTicket>> = _mySupportTickets.asStateFlow()

    private val _ceoSupportTickets = MutableStateFlow<List<SupportTicket>>(emptyList())
    val ceoSupportTickets: StateFlow<List<SupportTicket>> = _ceoSupportTickets.asStateFlow()

    private val _myWithdrawals = MutableStateFlow<List<WithdrawalRequest>>(emptyList())
    val myWithdrawals: StateFlow<List<WithdrawalRequest>> = _myWithdrawals.asStateFlow()

    private val _ceoWithdrawals = MutableStateFlow<List<WithdrawalRequest>>(emptyList())
    val ceoWithdrawals: StateFlow<List<WithdrawalRequest>> = _ceoWithdrawals.asStateFlow()

    private val _safetyReports = MutableStateFlow<List<SafetyReport>>(emptyList())
    val safetyReports: StateFlow<List<SafetyReport>> = _safetyReports.asStateFlow()

    // Active detail listeners
    private val _activeRoomMessages = MutableStateFlow<List<LiveRoomMessage>>(emptyList())
    val activeRoomMessages: StateFlow<List<LiveRoomMessage>> = _activeRoomMessages.asStateFlow()

    private val _activeRoomSeats = MutableStateFlow<List<LiveRoomSeat>>(emptyList())
    val activeRoomSeats: StateFlow<List<LiveRoomSeat>> = _activeRoomSeats.asStateFlow()

    private val _activePostComments = MutableStateFlow<List<SquareComment>>(emptyList())
    val activePostComments: StateFlow<List<SquareComment>> = _activePostComments.asStateFlow()

    private val _activeDirectMessages = MutableStateFlow<List<DirectMessage>>(emptyList())
    val activeDirectMessages: StateFlow<List<DirectMessage>> = _activeDirectMessages.asStateFlow()

    private val _activeTicketMessages = MutableStateFlow<List<SupportMessage>>(emptyList())
    val activeTicketMessages: StateFlow<List<SupportMessage>> = _activeTicketMessages.asStateFlow()

    private val _lastEndedRoom = MutableStateFlow<LiveRoom?>(null)
    val lastEndedRoom: StateFlow<LiveRoom?> = _lastEndedRoom.asStateFlow()

    // Phase 3: Minimize without ending, atomic seat lock, invitations, Level 1-100 & separate VIP 1-10
    private val _minimizedLiveSession = MutableStateFlow<MinimizedLiveSession?>(null)
    val minimizedLiveSession: StateFlow<MinimizedLiveSession?> = _minimizedLiveSession.asStateFlow()

    private val _activeSeatLock = MutableStateFlow<ActiveSeatLock?>(null)
    val activeSeatLock: StateFlow<ActiveSeatLock?> = _activeSeatLock.asStateFlow()

    private val _roomSeatInvitations = MutableStateFlow<List<SeatInvitation>>(emptyList())
    val roomSeatInvitations: StateFlow<List<SeatInvitation>> = _roomSeatInvitations.asStateFlow()

    private val _levelConfig = MutableStateFlow(LevelConfig())
    val levelConfig: StateFlow<LevelConfig> = _levelConfig.asStateFlow()

    private val _vipConfig = MutableStateFlow(VipConfig())
    val vipConfig: StateFlow<VipConfig> = _vipConfig.asStateFlow()

    private val _myVipMembership = MutableStateFlow<VipMembership?>(null)
    val myVipMembership: StateFlow<VipMembership?> = _myVipMembership.asStateFlow()

    private val _vipHistory = MutableStateFlow<List<VipHistoryRecord>>(emptyList())
    val vipHistory: StateFlow<List<VipHistoryRecord>> = _vipHistory.asStateFlow()

    private val _levelUpEvent = MutableStateFlow<Int?>(null)
    val levelUpEvent: StateFlow<Int?> = _levelUpEvent.asStateFlow()

    private val _networkQuality = MutableStateFlow(NetworkQualityLevel.EXCELLENT)
    val networkQuality: StateFlow<NetworkQualityLevel> = _networkQuality.asStateFlow()

    private var previousObservedLevel: Int? = null
    private var seatHeartbeatJob: Job? = null

    fun dismissLevelUpEvent() { _levelUpEvent.value = null }

    private var profileJob: Job? = null
    private val sessionJobs = mutableListOf<Job>()
    private var roomDetailJob: Job? = null
    private var postCommentJob: Job? = null
    private var dmJob: Job? = null
    private var ticketMsgJob: Job? = null

    // Single source of truth balances directly from users/{uid} (eliminates ledger double-counting)
    val effectiveCoins: StateFlow<Long> = _userProfile
        .map { WalletEconomyCalculator.authoritativeCoins(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val effectivePoints: StateFlow<Long> = _userProfile
        .map { WalletEconomyCalculator.authoritativePointsLong(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    init {
        bootstrapAndObserve()
    }

    private fun bootstrapAndObserve() {
        viewModelScope.launch {
            _profileLoading.value = true
            repo.ensureUserProfile(CURRENT_POLICY_VERSION)
                .onSuccess { ensuredProfile ->
                    val isRestricted = !isCeo && (
                        ensuredProfile.accountStatus.equals("banned", ignoreCase = true) ||
                            ensuredProfile.accountStatus.equals("suspended", ignoreCase = true)
                        )
                    if (!isRestricted) {
                        schemaInitializer.initializeCoreEconomicSchema(ensuredProfile)
                            .onFailure { Log.w(TAG, "Economic schema init notice: ${it.message}") }
                        recordCurrentDeviceLogin()
                        // Silently migrate legacy Base64 avatar/cover ONLY when profile actually has inline data URI
                        val hasLegacyInline = ensuredProfile.avatarUri?.startsWith("data:image/", true) == true ||
                            ensuredProfile.coverUri?.startsWith("data:image/", true) == true
                        if (hasLegacyInline) {
                            viewModelScope.launch {
                                runCatching { mediaMigrationManager.migrateCurrentUserLegacyMedia(uid) }
                                    .onFailure { Log.w(TAG, "Background media self-migration notice: ${it.message}") }
                            }
                        }
                    }
                }
                .onFailure { notify("Profile sync notice: ${it.localizedMessage ?: "Retry shortly"}") }
            _profileLoading.value = false
        }

        profileJob?.cancel()
        profileJob = collectSafe("profile", repo.observeUserProfile(uid)) { profile ->
            val prev = previousObservedLevel
            if (profile != null) {
                if (prev != null && profile.userLevel > prev) {
                    _levelUpEvent.value = profile.userLevel
                }
                previousObservedLevel = profile.userLevel
            }
            _userProfile.value = profile
        }
        sessionJobs.forEach { it.cancel() }
        sessionJobs.clear()
        sessionJobs += collectSafe("activeSeatLock", seatLockRepo.observeMyActiveSeatLock(uid)) { lock ->
            _activeSeatLock.value = lock
            if (lock != null) {
                startSeatHeartbeatLoop(lock.roomId, lock.seatId)
            } else {
                seatHeartbeatJob?.cancel()
                seatHeartbeatJob = null
            }
            syncZegoWithCurrentSeats()
        }
        connectivityMonitor.start()
        sessionJobs += collectSafe("preferencesZegoSync", prefsStore.preferencesFlow) { prefs ->
            if (!initialPrefsSyncedToZego) {
                initialPrefsSyncedToZego = true
                zegoManager.updateBeautySettings(prefs.beautySettings)
                zegoManager.setVideoQualityPreset(prefs.preferredVideoQuality)
                zegoManager.setAutoQualityEnabled(prefs.autoStreamQuality)
            }
        }
        sessionJobs += collectSafe("zegoState", zegoManager.state) { zState ->
            if (zState.isConfigured && zState.activeRoomId != null) {
                _networkQuality.value = zState.networkQuality
                val activeRoom = activeObservedRoom ?: _minimizedLiveSession.value?.room
                if (activeRoom != null && activeRoom.id == zState.activeRoomId) {
                    val statusHint = when (zState.connectionState) {
                        ZegoConnectionState.RECONNECTING -> "Reconnecting live session..."
                        ZegoConnectionState.ERROR -> "Connection interrupted — retrying..."
                        else -> ""
                    }
                    if (zState.connectionState == ZegoConnectionState.CONNECTED) {
                        connectivityMonitor.setReconnectingLiveSession(false)
                    }
                    if (statusHint.isNotBlank()) {
                        LiveSessionForegroundService.startOrUpdate(
                            context = getApplication(),
                            roomTitle = activeRoom.title,
                            hostName = activeRoom.hostName,
                            isHost = activeRoom.hostUid == uid,
                            isParty = activeRoom.roomType == "voice_party",
                            cameraOn = zState.cameraEnabled && (activeRoom.roomType == "video" || activeRoom.videoParty),
                            micMuted = zState.micMuted,
                            statusText = statusHint
                        )
                    }
                }
            }
        }
        sessionJobs += collectSafe("levelConfig", levelVipRepo.observeLevelConfig()) { _levelConfig.value = it }
        sessionJobs += collectSafe("vipConfig", levelVipRepo.observeVipConfig()) { _vipConfig.value = it }
        sessionJobs += collectSafe("myVipMembership", levelVipRepo.observeMyVipMembership(uid)) { _myVipMembership.value = it }
        sessionJobs += collectSafe("vipHistory", levelVipRepo.observeMyVipHistory(uid)) { _vipHistory.value = it }
        sessionJobs += collectSafe("userWallets", schemaInitializer.observeUserWallets(uid)) { _userWallets.value = it }
        sessionJobs += collectSafe("publicRooms", repo.observePublicLiveRooms()) { _publicRooms.value = it }
        sessionJobs += collectSafe("myHostRooms", repo.observeHostLiveRooms(uid)) { _myHostRooms.value = it }
        sessionJobs += collectSafe("liveEvents", repo.observePublicLiveEvents()) { _liveEvents.value = it }
        sessionJobs += collectSafe("squarePosts", repo.observePublicSquarePosts()) { _squarePosts.value = it }
        sessionJobs += collectSafe("conversations", repo.observeConversations(uid)) { _conversations.value = it }
        sessionJobs += collectSafe("notifications", repo.observeNotifications(uid)) { _notifications.value = it }
        sessionJobs += collectSafe("officialAnnouncements", officialAnnouncementRepo.observeActiveAnnouncements()) { _officialAnnouncements.value = it }
        sessionJobs += collectSafe("walletTx", repo.observeWalletTransactions(uid)) { _walletTransactions.value = it }
        sessionJobs += collectSafe("inventory", repo.observeInventory(uid)) { _inventory.value = it }
        sessionJobs += collectSafe("watchHistory", repo.observeWatchHistory(uid)) { _watchHistory.value = it }
        sessionJobs += collectSafe("blockedUsers", repo.observeBlockedUsers(uid)) { _blockedUsers.value = it }
        sessionJobs += collectSafe("myAgent", repo.observeMyAgentProfile(uid)) { _myAgentProfile.value = it }
        sessionJobs += collectSafe("approvedAgents", repo.observeApprovedAgents()) { _approvedAgents.value = it }
        sessionJobs += collectSafe("hostApps", repo.observeHostApplications(uid)) { _hostApplications.value = it }
        sessionJobs += collectSafe("supportDraft", repo.observeSupportDraft(uid)) { _supportDraft.value = it }
        sessionJobs += collectSafe("myTickets", repo.observeMySupportTickets(uid)) { _mySupportTickets.value = it }
        sessionJobs += collectSafe("myWithdrawals", repo.observeWithdrawalRequests(uid, allForCeo = false)) { _myWithdrawals.value = it }
        if (!isCeo) {
            sessionJobs += collectSafe("reports", repo.observeSafetyReports(uid, allForCeo = false)) { _safetyReports.value = it }
        }
    }

    private val ceoControlJobs = mutableListOf<Job>()
    private var ceoControlStarted = false

    /** Starts CEO Support Desk / Withdrawals / Reports Firestore streams lazily only when CEO opens Control Room. */
    fun ensureCeoControlStreamsStarted() {
        if (!isCeo || ceoControlStarted) return
        ceoControlStarted = true
        ceoControlJobs += collectSafe("ceoTickets", repo.observeAllSupportTicketsForCeo()) { _ceoSupportTickets.value = it }
        ceoControlJobs += collectSafe("ceoWithdrawals", repo.observeWithdrawalRequests(uid, allForCeo = true)) { _ceoWithdrawals.value = it }
        ceoControlJobs += collectSafe("ceoReports", repo.observeSafetyReports(uid, allForCeo = true)) { _safetyReports.value = it }
    }

    fun pauseCeoControlStreams() {
        ceoControlStarted = false
        ceoControlJobs.forEach { it.cancel() }
        ceoControlJobs.clear()
    }

    /**
     * Immediately stops all non-profile real-time Firestore listeners, live heartbeats,
     * foreground live service, music player, and Zego audio/video session when an account is
     * banned, suspended, or signing out. Keeps the user profile observer alive on ban so the
     * app can react immediately if the CEO later unbans the account.
     */
    fun suspendSessionForBanOrSignOut(stopProfileListener: Boolean = false) {
        if (stopProfileListener) {
            profileJob?.cancel()
            profileJob = null
            runCatching { connectivityMonitor.stop() }
        }
        sessionJobs.forEach { it.cancel() }
        sessionJobs.clear()
        pauseCeoControlStreams()
        roomDetailJob?.cancel(); roomDetailJob = null
        postCommentJob?.cancel(); postCommentJob = null
        dmJob?.cancel(); dmJob = null
        ticketMsgJob?.cancel(); ticketMsgJob = null
        seatHeartbeatJob?.cancel(); seatHeartbeatJob = null
        stopHostHeartbeatLoop()
        reconnectCoordinator.markExplicitExit()
        _minimizedLiveSession.value = null
        runCatching { LiveSessionForegroundService.stop(getApplication()) }
        runCatching { musicController.release() }
        runCatching { zegoManager.releaseEngine() }
    }

    private fun startSeatHeartbeatLoop(roomId: String, seatId: String) {
        seatHeartbeatJob?.cancel()
        seatHeartbeatJob = viewModelScope.launch {
            while (isActive) {
                delay(SEAT_HEARTBEAT_INTERVAL_SECONDS * 1000L)
                val backgrounded = _minimizedLiveSession.value != null
                seatLockRepo.sendSeatHeartbeat(roomId, seatId, backgrounded)
                    .onSuccess { ok ->
                        _networkQuality.value = if (ok) NetworkQualityLevel.EXCELLENT else NetworkQualityLevel.GOOD
                    }
                    .onFailure {
                        _networkQuality.value = NetworkQualityLevel.RECONNECTING
                    }
            }
        }
    }

    private fun <T> collectSafe(tag: String, flow: Flow<T>, onEach: (T) -> Unit): Job {
        return viewModelScope.launch {
            com.example.core.ResilientFlow.run {
                flow.resilient(tag = "main_$tag")
            }.collect { onEach(it) }
        }
    }

    fun notify(message: String) {
        _snackbar.tryEmit(message)
    }

    // --- PREFERENCES ---

    fun setDarkMode(enabled: Boolean) = viewModelScope.launch { prefsStore.setDarkMode(enabled) }
    fun setLanguage(lang: String) = viewModelScope.launch {
        prefsStore.setLanguage(lang)
        notify("Language set to $lang")
    }
    fun setWatchHistoryEnabled(enabled: Boolean) = viewModelScope.launch { prefsStore.setWatchHistoryEnabled(enabled) }
    fun setMessageNotifications(enabled: Boolean) = viewModelScope.launch { prefsStore.setMessageNotifications(enabled) }
    fun setAutoPlayVideo(enabled: Boolean) = viewModelScope.launch { prefsStore.setAutoPlayVideo(enabled) }
    fun savePartyFilters(country: String, language: String, category: String) = viewModelScope.launch {
        prefsStore.savePartyFilters(country, language, category)
        notify("Party filter preferences saved")
    }

    fun setProfileDob(dob: String) = viewModelScope.launch {
        prefsStore.setProfileDob(dob)
        notify("Date of Birth saved")
    }

    fun setProfileInterestTags(tags: List<String>) = viewModelScope.launch {
        prefsStore.setProfileInterestTags(tags)
        notify("Interest tags updated")
    }

    fun setProfilePhotoWall(uris: List<String>) = viewModelScope.launch {
        prefsStore.setProfilePhotoWall(uris)
        notify("Photo Wall updated")
    }

    fun uploadPhotoWallImage(uri: android.net.Uri, slotIndex: Int = -1) {
        viewModelScope.launch {
            _coverUploadState.value = MediaUploadState.Preparing("Photo Wall")
            mediaRepo.uploadPickedImage(
                uri = uri,
                folder = MediaFolder.USER_PHOTO_WALL,
                linkedCollection = "users",
                linkedDocId = uid,
                linkedField = "photoWall",
                onProgress = { p -> _coverUploadState.value = MediaUploadState.Uploading(p, "Photo Wall") }
            ).onSuccess { uploaded ->
                val url = uploaded.record.downloadUrl
                val current = preferences.value.profilePhotoWall.toMutableList()
                var replacedUrl: String? = null
                if (slotIndex in 0 until current.size) {
                    replacedUrl = current[slotIndex]
                    current[slotIndex] = url
                } else if (current.size < 5) {
                    current.add(url)
                } else {
                    replacedUrl = current.lastOrNull()
                    current[current.lastIndex] = url
                }
                prefsStore.setProfilePhotoWall(current.distinct().take(5))
                _coverUploadState.value = MediaUploadState.Success(
                    downloadUrl = url,
                    label = "Photo Wall",
                    deduplicated = uploaded.deduplicated
                )
                notify("Photo added to Photo Wall (Cloud Storage)")
                if (!uploaded.deduplicated && replacedUrl != null && replacedUrl != url) {
                    mediaRepo.deleteStorageObjectByUrlIfOwned(replacedUrl)
                }
            }.onFailure { err ->
                val msg = err.message ?: "Photo Wall upload failed"
                _coverUploadState.value = MediaUploadState.Error(msg, "Photo Wall")
                notify(msg)
            }
        }
    }

    // --- PROFILE & WALLET ACTIONS ---

    fun updateProfile(name: String, bio: String, countryCode: String, countryName: String, gender: String) {
        viewModelScope.launch {
            repo.updateProfile(name, bio, countryCode, countryName, gender)
                .onSuccess { notify("Profile updated") }
                .onFailure { notify("Could not update profile: ${it.localizedMessage}") }
        }
    }

    fun recordLegalConsent(
        policyVersion: String = CURRENT_POLICY_VERSION,
        onComplete: (Result<Unit>) -> Unit = {}
    ) {
        if (_legalConsentSaving.value) return
        viewModelScope.launch {
            _legalConsentSaving.value = true
            val result = repo.recordLegalConsent(policyVersion)
            _legalConsentSaving.value = false
            result
                .onSuccess { notify("Legal consent (v$policyVersion) saved to Firebase") }
                .onFailure { notify("Could not save legal consent: ${it.localizedMessage}") }
            onComplete(result)
        }
    }

    fun claimMissionReward(mission: MissionTask) {
        val alreadyClaimed = _walletTransactions.value.any {
            it.type == "reward_claim" && it.targetId == mission.id
        }
        if (alreadyClaimed) {
            notify("Mission reward already claimed")
            return
        }
        viewModelScope.launch {
            val txId = WalletEconomyCalculator.deterministicLedgerId("mission", mission.id)
            repo.recordWalletTransactionWithId(
                txId = txId,
                type = "reward_claim",
                direction = "gain",
                title = "Mission: ${mission.title}",
                accountType = "Points",
                amount = mission.rewardPoints,
                balanceAfter = effectivePoints.value.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                status = "pending",
                targetId = mission.id
            ).onSuccess { notify("Mission claim submitted (+${mission.rewardPoints} pts pending verification)") }
                .onFailure { notify(it.localizedMessage ?: "Mission reward already claimed") }
        }
    }

    fun requestCoinExchange(pointsCost: Long, coinsReceived: Long, verificationCode: String) {
        if (verificationCode.trim().length < 4) {
            notify("Please enter the 4-digit verification code")
            return
        }
        if (pointsCost <= 0L || coinsReceived <= 0L) {
            notify("Enter a valid exchange amount")
            return
        }
        if (effectivePoints.value < pointsCost) {
            notify("Insufficient Points/Diamonds balance (${effectivePoints.value} available)")
            return
        }
        viewModelScope.launch {
            repo.exchangePointsToCoinsAtomic(pointsCost, coinsReceived)
                .onSuccess { notify("Exchanged $pointsCost 💎 → $coinsReceived Coins") }
                .onFailure { notify("Exchange failed: ${it.localizedMessage}") }
        }
    }

    fun acquireStoreItem(item: StoreCatalogItem) {
        if (effectiveCoins.value < item.priceCoins) {
            notify("Need ${item.priceCoins} Coins (you have ${effectiveCoins.value}). Recharge or exchange Points first.")
            return
        }
        viewModelScope.launch {
            repo.acquireStoreItemAtomic(item)
                .onSuccess { notify("${item.name} added to your Bag!") }
                .onFailure { notify("Purchase failed: ${it.localizedMessage}") }
        }
    }

    fun toggleEquipInventory(item: InventoryItem) {
        viewModelScope.launch {
            repo.toggleInventoryEquip(item.id, !item.equipped)
                .onSuccess { notify(if (!item.equipped) "Equipped ${item.name}" else "Unequipped ${item.name}") }
                .onFailure { notify("Update failed: ${it.localizedMessage}") }
        }
    }

    fun markNotificationRead(notifId: String) {
        viewModelScope.launch { repo.markNotificationRead(notifId) }
    }

    fun clearWatchHistoryItem(historyId: String) {
        viewModelScope.launch { repo.clearWatchHistoryItem(historyId) }
    }

    fun blockUser(targetUid: String, targetName: String, targetLalaId: String?) {
        viewModelScope.launch {
            repo.blockUser(targetUid, targetName, targetLalaId)
                .onSuccess { notify("Blocked $targetName") }
                .onFailure { notify("Could not block user: ${it.localizedMessage}") }
        }
    }

    fun unblockUser(docId: String) {
        viewModelScope.launch {
            repo.unblockUser(docId)
                .onSuccess { notify("User removed from Blacklist") }
        }
    }

    // --- LIVE ROOMS & VOICE PARTIES ---

    private val coverPrefs by lazy {
        getApplication<Application>().getSharedPreferences("lala_live_cover_prefs", android.content.Context.MODE_PRIVATE)
    }

    fun getDailyCoverUploadsUsed(): Int {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val savedDay = coverPrefs.getString("cover_day", "")
        return if (savedDay == today) coverPrefs.getInt("cover_count", 0) else 0
    }

    fun uploadLiveCoverPhoto(uri: android.net.Uri, onUploaded: (String) -> Unit) {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val used = getDailyCoverUploadsUsed()
        if (used >= 5) {
            notify("Daily limit reached: Cover upload is limited to 5 times daily.")
            return
        }
        val previousCover = _userProfile.value?.coverUri
        viewModelScope.launch {
            _coverUploadState.value = MediaUploadState.Preparing("Live Cover")
            mediaRepo.uploadPickedImage(
                uri = uri,
                folder = MediaFolder.LIVE_ROOM_COVER,
                linkedCollection = "users",
                linkedDocId = uid,
                linkedField = "coverUri",
                onProgress = { progress ->
                    _coverUploadState.value = MediaUploadState.Uploading(progress, "Live Cover")
                }
            ).onSuccess { uploaded ->
                val downloadUrl = uploaded.record.downloadUrl
                repo.updateUserCover(downloadUrl)
                    .onSuccess {
                        coverPrefs.edit()
                            .putString("cover_day", today)
                            .putInt("cover_count", used + 1)
                            .apply()
                        _coverUploadState.value = MediaUploadState.Success(
                            downloadUrl = downloadUrl,
                            label = "Live Cover",
                            deduplicated = uploaded.deduplicated
                        )
                        notify("Live cover updated in Cloud Storage (${used + 1}/5 today)")
                        onUploaded(downloadUrl)
                        if (!uploaded.deduplicated && previousCover != null && previousCover != downloadUrl) {
                            mediaRepo.deleteStorageObjectByUrlIfOwned(previousCover)
                        }
                    }
                    .onFailure {
                        val msg = "Could not save cover: ${it.localizedMessage}"
                        _coverUploadState.value = MediaUploadState.Error(msg, "Live Cover")
                        notify(msg)
                    }
            }.onFailure { err ->
                val msg = err.message ?: "Live cover upload failed"
                _coverUploadState.value = MediaUploadState.Error(msg, "Live Cover")
                notify(msg)
            }
        }
    }

    fun startLiveRoom(
        title: String,
        description: String?,
        category: String,
        language: String,
        roomType: String,
        seatCount: Int,
        privateRoom: Boolean,
        coverUri: String? = null,
        coverMode: String = "professional",
        allowAudienceGifts: Boolean = true,
        invisibleSpectators: Boolean = false,
        micApprovalRequired: Boolean = true,
        micRequestScope: String = "all",
        roomIntro: String? = null,
        roomPassword: String? = null,
        videoParty: Boolean = false,
        roomTheme: String = "Obsidian Velvet",
        forceNewRoom: Boolean = false,
        onCreated: (LiveRoom) -> Unit
    ) {
        val profile = _userProfile.value ?: return notify("Profile loading, please wait...")
        val readiness = GoLiveReadinessGate.evaluate(profile = profile, selectedCoverUri = coverUri)
        if (!readiness.canGoLive) {
            notify(readiness.blockingMessage ?: "Complete Face Verification, Profile Photo, and Live Cover Photo before going live.")
            return
        }
        if (!connectivityMonitor.state.value.isConnected) {
            notify("No internet connection — reconnect before going live.")
            return
        }
        if (!reconnectCoordinator.tryAcquireRoomLaunchLock()) {
            notify("Starting your live room, please wait...")
            return
        }
        val requestedType = if (roomType == "voice_party") "voice_party" else "video"
        viewModelScope.launch {
            try {
                // Duplicate live room prevention: resume existing fresh room ONLY if it matches the requested roomType (VIDEO vs AUDIO Party)
                if (!forceNewRoom) {
                    val freshHostRooms = _myHostRooms.value.filter {
                        it.roomType == requestedType && LiveRoomLifecycleEngine.isRoomActiveAndFresh(it)
                    }
                    val matchingMini = _minimizedLiveSession.value?.takeIf {
                        it.room.roomType == requestedType && LiveRoomLifecycleEngine.isRoomActiveAndFresh(it.room)
                    }
                    val localResolution = SeatExclusivityCoordinator.resolveHostStartAction(
                        hostUid = uid,
                        minimizedSession = matchingMini,
                        existingHostRooms = freshHostRooms
                    )
                    if (localResolution is HostStartResolution.ResumeExistingLive) {
                        val refreshed = localResolution.room.copy(lastHeartbeatMillis = System.currentTimeMillis())
                        _minimizedLiveSession.value = null
                        activeObservedRoom = refreshed
                        reconnectCoordinator.markSessionActive(refreshed.id)
                        upsertLocalActiveRoom(refreshed)
                        observeRoomDetails(refreshed.id)
                        joinZegoForRoom(refreshed, asHost = true)
                        startHostHeartbeatLoop(refreshed)
                        repo.sendLiveRoomHeartbeat(refreshed.id, refreshed.durationSeconds)
                        notify("Resumed your active live session")
                        onCreated(refreshed)
                        return@launch
                    }
                    val serverActive = repo.findActiveLiveRoomForHost(uid).getOrNull()
                    if (serverActive != null && serverActive.roomType == requestedType) {
                        val refreshed = serverActive.copy(lastHeartbeatMillis = System.currentTimeMillis())
                        _minimizedLiveSession.value = null
                        activeObservedRoom = refreshed
                        reconnectCoordinator.markSessionActive(refreshed.id)
                        upsertLocalActiveRoom(refreshed)
                        observeRoomDetails(refreshed.id)
                        joinZegoForRoom(refreshed, asHost = true)
                        startHostHeartbeatLoop(refreshed)
                        repo.sendLiveRoomHeartbeat(refreshed.id, refreshed.durationSeconds)
                        notify("Resumed your active live session")
                        onCreated(refreshed)
                        return@launch
                    }
                } else {
                    _myHostRooms.value.filter { it.status == "live" }.forEach { oldRoom ->
                        seatLockRepo.cleanupAllRoomSeatsOnClose(oldRoom.id)
                    }
                }

                repo.createLiveRoom(
                    profile = profile,
                    title = title,
                    description = description,
                    category = category,
                    language = language,
                    roomType = requestedType,
                    seatCount = seatCount,
                    privateRoom = privateRoom,
                    coverUri = coverUri,
                    coverMode = coverMode,
                    allowAudienceGifts = allowAudienceGifts,
                    invisibleSpectators = invisibleSpectators,
                    micApprovalRequired = micApprovalRequired,
                    micRequestScope = micRequestScope,
                    roomIntro = roomIntro,
                    roomPassword = roomPassword,
                    videoParty = videoParty,
                    roomTheme = roomTheme
                )
                    .onSuccess { room ->
                        _minimizedLiveSession.value = null
                        activeObservedRoom = room
                        reconnectCoordinator.markSessionActive(room.id)
                        // Immediately reflect room in discovery feeds + pre-seed party seats so UI opens on frame 1
                        upsertLocalActiveRoom(room)
                        if (room.roomType == "voice_party" && room.seatCount > 0) {
                            val nowMs = System.currentTimeMillis()
                            _activeRoomSeats.value = (1..room.seatCount).map { idx ->
                                LiveRoomSeat(
                                    id = "seat_$idx",
                                    roomId = room.id,
                                    hostUid = uid,
                                    seatNumber = idx,
                                    occupantUid = if (idx == 1) uid else null,
                                    occupantName = if (idx == 1) profile.displayName else null,
                                    occupantLevel = if (idx == 1) profile.userLevel.coerceIn(1, 100) else 1,
                                    occupantVipTier = if (idx == 1) profile.vipTier.coerceIn(0, 10) else 0,
                                    avatarUri = if (idx == 1) profile.avatarUri else null,
                                    videoEnabled = idx == 1 && room.videoParty,
                                    lastHeartbeatMillis = if (idx == 1) nowMs else 0L
                                )
                            }
                        }
                        observeRoomDetails(room.id)
                        joinZegoForRoom(room, asHost = true)
                        startHostHeartbeatLoop(room)
                        LiveSessionForegroundService.startOrUpdate(
                            context = getApplication(),
                            roomTitle = room.title,
                            hostName = room.hostName,
                            isHost = true,
                            isParty = room.roomType == "voice_party",
                            cameraOn = room.roomType == "video" || room.videoParty,
                            micMuted = false
                        )
                        onCreated(room)
                    }
                    .onFailure { notify("Could not launch room: ${it.localizedMessage}") }
            } finally {
                reconnectCoordinator.releaseRoomLaunchLock()
            }
        }
    }

    private fun upsertLocalActiveRoom(room: LiveRoom) {
        _myHostRooms.value = listOf(room) + _myHostRooms.value.filterNot { it.id == room.id || (it.hostUid == room.hostUid && it.status == "live") }
        if (!room.privateRoom) {
            _publicRooms.value = listOf(room) + _publicRooms.value.filterNot { it.id == room.id || (it.hostUid == room.hostUid && it.status == "live") }
        }
    }

    private var activeJoinedRoomId: String? = null
    private var activeObservedRoom: LiveRoom? = null

    private fun joinZegoForRoom(room: LiveRoom, asHost: Boolean) {
        val displayName = _userProfile.value?.displayName ?: "Creator"
        val isVideoRoom = room.roomType == "video" || room.videoParty
        val role = if (asHost) ZegoStreamRole.HOST else ZegoStreamRole.AUDIENCE
        zegoManager.joinRoom(
            roomId = room.id,
            uid = uid,
            displayName = displayName,
            role = role,
            isVideoRoom = isVideoRoom,
            cameraEnabled = asHost && isVideoRoom,
            useFrontCamera = true,
            micMuted = false
        )
    }

    private fun syncZegoWithCurrentSeats() {
        val room = activeObservedRoom ?: return
        val commands = ZegoSeatAudioSyncPlanner.plan(
            room = room,
            currentUid = uid,
            seats = _activeRoomSeats.value,
            activeSeatLock = _activeSeatLock.value,
            zegoState = zegoManager.state.value
        )
        commands.forEach { cmd ->
            when (cmd) {
                is ZegoSeatSyncCommand.UpgradeAndPublish -> {
                    zegoManager.upgradeToPublisher(
                        roomId = cmd.roomId,
                        uid = uid,
                        enableVideo = cmd.enableVideo,
                        micMuted = cmd.micMuted
                    )
                }
                is ZegoSeatSyncCommand.DowngradeStopPublish -> {
                    zegoManager.downgradeToAudience(cmd.roomId)
                }
                is ZegoSeatSyncCommand.ApplyMicMute -> {
                    zegoManager.setMicMuted(cmd.muted)
                    if (cmd.forcedByHost && cmd.muted) {
                        notify("Host muted your microphone")
                    }
                }
                is ZegoSeatSyncCommand.ApplyVideoToggle -> {
                    zegoManager.setCameraEnabled(cmd.enabled)
                }
                ZegoSeatSyncCommand.NoOp -> Unit
            }
        }
    }

    fun bindZegoLocalPreview(view: TextureView) = zegoManager.bindLocalPreview(view)
    fun unbindZegoLocalPreview(view: TextureView) = zegoManager.unbindLocalPreview(view)
    fun bindZegoPreLivePreview(view: TextureView, useFront: Boolean) = zegoManager.bindPreLivePreview(view, useFront)
    fun stopZegoPreLivePreview(view: TextureView? = null) = zegoManager.stopPreLivePreview(view)
    fun bindZegoRemoteVideo(streamId: String, view: TextureView) = zegoManager.bindRemoteStreamView(streamId, view)
    fun unbindZegoRemoteVideo(streamId: String, view: TextureView) = zegoManager.unbindRemoteStreamView(streamId, view)
    fun setZegoCameraEnabled(enabled: Boolean) = zegoManager.setCameraEnabled(enabled)
    fun switchZegoCamera(useFront: Boolean) = zegoManager.switchCamera(useFront)
    fun setZegoMicMuted(muted: Boolean) = zegoManager.setMicMuted(muted)
    fun setZegoSpeakerRoute(speaker: Boolean) = zegoManager.setSpeakerRoute(speaker)
    fun setZegoRoomPlayVolume(percent: Int) = zegoManager.setRoomPlayVolume(percent)
    fun setZegoAudioEnhancements(ans: Boolean, aec: Boolean, agc: Boolean) =
        zegoManager.setAudioEnhancements(ans, aec, agc)

    /** Applies real ZEGOCLOUD GPU beauty settings immediately and saves them persistently to DataStore. */
    fun updateBeautySettings(settings: ZegoBeautySettings) {
        val clamped = settings.clamped()
        zegoManager.updateBeautySettings(clamped)
        viewModelScope.launch {
            runCatching { prefsStore.saveBeautySettings(clamped) }
        }
    }

    /** Toggles automatic network-adaptive video quality optimization and persists user preference. */
    fun setAutoStreamQuality(enabled: Boolean) {
        zegoManager.setAutoQualityEnabled(enabled)
        viewModelScope.launch {
            runCatching { prefsStore.setAutoStreamQuality(enabled) }
        }
        notify(if (enabled) "Auto quality optimization enabled" else "Manual video quality lock enabled")
    }

    fun clearConnectivityRestoredNotice() = connectivityMonitor.clearRestoredNotice()

    fun retryConnectionNow() {
        val online = connectivityMonitor.refreshNow()
        if (online) {
            recoverActiveLiveSessionOnReconnect(userInitiated = true)
        } else {
            notify("Still offline — check Wi-Fi or mobile data")
        }
    }

    /**
     * Called from MainActivity.onStart() when returning from app switch, lock screen, or PiP.
     * Restores camera preview & refreshes heartbeats cleanly without restarting the room.
     */
    fun onAppResumedToForeground() {
        val online = connectivityMonitor.refreshNow()
        zegoManager.ensurePreviewActiveOnResume()
        val activeRoom = activeObservedRoom ?: _minimizedLiveSession.value?.room
        if (online && activeRoom != null) {
            viewModelScope.launch {
                if (activeRoom.hostUid == uid) {
                    val elapsed = if (activeHostSessionStartMillis > 0L) {
                        ((System.currentTimeMillis() - activeHostSessionStartMillis) / 1000L).toInt().coerceAtLeast(1)
                    } else {
                        activeRoom.durationSeconds
                    }
                    repo.sendLiveRoomHeartbeat(activeRoom.id, elapsed)
                }
                _activeSeatLock.value?.takeIf { it.roomId == activeRoom.id }?.let { lock ->
                    seatLockRepo.sendSeatHeartbeat(lock.roomId, lock.seatId, backgrounded = _minimizedLiveSession.value != null)
                }
            }
            val zState = zegoManager.state.value
            if (zState.isConfigured && zState.activeRoomId == activeRoom.id &&
                (zState.connectionState == ZegoConnectionState.ERROR || zState.connectionState == ZegoConnectionState.DISCONNECTED)
            ) {
                recoverActiveLiveSessionOnReconnect(userInitiated = false)
            }
        }
    }

    private fun onInternetLost() {
        _networkQuality.value = NetworkQualityLevel.RECONNECTING
        val activeRoom = activeObservedRoom ?: _minimizedLiveSession.value?.room
        if (activeRoom != null) {
            LiveSessionForegroundService.startOrUpdate(
                context = getApplication(),
                roomTitle = activeRoom.title,
                hostName = activeRoom.hostName,
                isHost = activeRoom.hostUid == uid,
                isParty = activeRoom.roomType == "voice_party",
                cameraOn = zegoManager.state.value.cameraEnabled && (activeRoom.roomType == "video" || activeRoom.videoParty),
                micMuted = zegoManager.state.value.micMuted,
                statusText = "No internet — waiting to reconnect"
            )
        }
    }

    private fun onInternetRestored() {
        recoverActiveLiveSessionOnReconnect(userInitiated = false)
    }

    private fun recoverActiveLiveSessionOnReconnect(userInitiated: Boolean) {
        val activeRoom = activeObservedRoom ?: _minimizedLiveSession.value?.room ?: return
        connectivityMonitor.setReconnectingLiveSession(true)
        viewModelScope.launch {
            // Re-sync existing room listeners & heartbeats without EVER creating a duplicate room
            observeRoomDetails(activeRoom.id)
            if (activeRoom.hostUid == uid) {
                val elapsed = if (activeHostSessionStartMillis > 0L) {
                    ((System.currentTimeMillis() - activeHostSessionStartMillis) / 1000L).toInt().coerceAtLeast(1)
                } else {
                    activeRoom.durationSeconds
                }
                repo.sendLiveRoomHeartbeat(activeRoom.id, elapsed)
            }
            _activeSeatLock.value?.takeIf { it.roomId == activeRoom.id }?.let { lock ->
                seatLockRepo.sendSeatHeartbeat(lock.roomId, lock.seatId, backgrounded = _minimizedLiveSession.value != null)
            }
            if (zegoManager.config.isConfigured) {
                zegoManager.reconnectCurrentSession(resetRetryBudget = true)
            } else {
                connectivityMonitor.setReconnectingLiveSession(false)
            }
            LiveSessionForegroundService.startOrUpdate(
                context = getApplication(),
                roomTitle = activeRoom.title,
                hostName = activeRoom.hostName,
                isHost = activeRoom.hostUid == uid,
                isParty = activeRoom.roomType == "voice_party",
                cameraOn = zegoManager.state.value.cameraEnabled && (activeRoom.roomType == "video" || activeRoom.videoParty),
                micMuted = zegoManager.state.value.micMuted,
                statusText = if (userInitiated) "Restoring live session..." else "Reconnecting live session..."
            )
            delay(4_500L)
            connectivityMonitor.setReconnectingLiveSession(false)
        }
    }

    fun setZegoVoiceReverbPreset(room: LiveRoom?, preset: String) {
        zegoManager.setVoiceReverbPreset(preset)
        if (room != null && room.hostUid == uid) {
            updateRoomSettings(room, mapOf("audioPreset" to preset), "Voice effect: $preset")
        } else {
            notify("Voice effect: $preset")
        }
    }
    fun setZegoVideoQualityPreset(room: LiveRoom?, preset: String) {
        zegoManager.setVideoQualityPreset(preset)
        viewModelScope.launch {
            runCatching { prefsStore.setPreferredVideoQuality(preset) }
        }
        if (room != null && room.hostUid == uid) {
            updateRoomSettings(room, mapOf("streamQuality" to preset), "Live quality: $preset")
        } else {
            notify("Live quality: $preset")
        }
    }
    fun setZegoAudioQualityPreset(preset: String) {
        zegoManager.setAudioQualityPreset(preset)
        notify("Audio quality: $preset")
    }

    private fun startHostHeartbeatLoop(room: LiveRoom) {
        hostHeartbeatJob?.cancel()
        activeHostSessionStartMillis = System.currentTimeMillis()
        activeHostVerifiedHeartbeats = 1
        activeHostPeakViewers = room.viewerCount.coerceAtLeast(1)
        hostHeartbeatJob = viewModelScope.launch {
            while (isActive) {
                delay(LiveRoomLifecycleEngine.HEARTBEAT_INTERVAL_SECONDS * 1000L)
                val elapsed = ((System.currentTimeMillis() - activeHostSessionStartMillis) / 1000L).toInt().coerceAtLeast(1)
                val liveSnapshot = _publicRooms.value.firstOrNull { it.id == room.id }
                if (liveSnapshot != null && liveSnapshot.viewerCount > activeHostPeakViewers) {
                    activeHostPeakViewers = liveSnapshot.viewerCount
                }
                repo.sendLiveRoomHeartbeat(room.id, elapsed)
                    .onSuccess { activeHostVerifiedHeartbeats++ }
            }
        }
    }

    private fun stopHostHeartbeatLoop() {
        hostHeartbeatJob?.cancel()
        hostHeartbeatJob = null
    }

    // --- LIVE ROOM MUSIC PLAYER ACTIONS ---
    fun addLocalMusicUris(uris: List<Uri>) = musicController.addLocalAudioUris(uris)
    fun searchOnlineMusic(query: String) = musicController.searchOnlineMusic(query)
    fun playOnlineMusicTrack(track: LiveMusicTrack) = musicController.addAndPlayOnlineTrack(track)
    fun enqueueOnlineMusicTrack(track: LiveMusicTrack) = musicController.enqueueTrack(track)
    fun playMusicQueueIndex(index: Int) = musicController.playAtIndex(index)
    fun removeMusicFromQueue(trackId: String) = musicController.removeFromQueue(trackId)
    fun toggleMusicPlayPause() = musicController.togglePlayPause()
    fun playNextMusicTrack() = musicController.playNext()
    fun playPreviousMusicTrack() = musicController.playPrevious()
    fun setLiveMusicVolume(percent: Int) = musicController.setMusicVolume(percent)
    fun setLiveMicVolume(percent: Int) {
        musicController.setMicVolume(percent)
        zegoManager.setMicCaptureVolume(percent)
    }
    fun closeLiveMusicPlayer() = musicController.stopAndHide(clearQueue = false)

    // --- ROOM MODERATION & COSMETICS ACTIONS ---
    fun kickUserFromRoom(room: LiveRoom, targetUid: String, targetName: String) {
        val canMod = room.hostUid == uid || uid in room.moderatorUids || isCeo
        if (!canMod || targetUid == room.hostUid) {
            notify("Only the host or room admin can kick users from this room.")
            return
        }
        viewModelScope.launch {
            repo.kickUserFromRoom(room.id, targetUid, targetName)
                .onSuccess { notify("Kicked $targetName out of the live room") }
                .onFailure { notify(it.localizedMessage ?: "Could not kick user") }
        }
    }

    fun unkickUserFromRoom(room: LiveRoom, targetUid: String) {
        if (room.hostUid != uid && !isCeo) return
        viewModelScope.launch {
            repo.unkickUserFromRoom(room.id, targetUid)
                .onSuccess { notify("User can now rejoin this room") }
                .onFailure { notify(it.localizedMessage ?: "Could not unkick user") }
        }
    }

    fun muteUserInRoom(roomId: String, targetUid: String, targetName: String, mute: Boolean) {
        viewModelScope.launch {
            repo.muteUserInRoom(roomId, targetUid, mute)
                .onSuccess { notify(if (mute) "Muted $targetName in room chat" else "Unmuted $targetName") }
                .onFailure { notify(it.localizedMessage ?: "Could not update mute state") }
        }
    }

    fun deleteRoomMessage(roomId: String, messageId: String) {
        viewModelScope.launch {
            repo.deleteRoomMessage(roomId, messageId)
                .onSuccess { notify("Message removed") }
                .onFailure { notify(it.localizedMessage ?: "Could not delete message") }
        }
    }

    fun updateRoomAnnouncement(roomId: String, announcement: String) {
        viewModelScope.launch {
            val clean = announcement.trim().take(180).takeIf { it.isNotEmpty() }
            repo.updateLiveRoomSettings(roomId, mapOf("announcementText" to clean))
                .onSuccess { notify(if (clean != null) "Room announcement updated" else "Announcement cleared") }
                .onFailure { notify(it.localizedMessage ?: "Could not update announcement") }
        }
    }

    fun equipProfileFrame(frameId: String?) {
        val profile = _userProfile.value ?: return
        if (frameId != null) {
            val check = CosmeticsCatalogAndEngine.canUserEquipFrame(
                frameId = frameId,
                inventory = _inventory.value,
                userVipTier = profile.vipTier,
                userLevel = profile.userLevel
            )
            if (check.isFailure) {
                notify(check.exceptionOrNull()?.localizedMessage ?: "Unlock this frame first before equipping.")
                return
            }
        }
        viewModelScope.launch {
            repo.equipCosmetic("frame", frameId)
                .onSuccess { notify(if (frameId != null) "Profile Frame equipped!" else "Reverted to default frame") }
                .onFailure { notify(it.localizedMessage ?: "Could not equip frame") }
        }
    }

    fun equipEntryEffect(effectId: String?) {
        val profile = _userProfile.value ?: return
        if (effectId != null) {
            val check = CosmeticsCatalogAndEngine.canUserEquipEntryEffect(
                effectId = effectId,
                inventory = _inventory.value,
                userVipTier = profile.vipTier
            )
            if (check.isFailure) {
                notify(check.exceptionOrNull()?.localizedMessage ?: "Unlock this Entry Effect first before equipping.")
                return
            }
        }
        viewModelScope.launch {
            repo.equipCosmetic("entry_effect", effectId)
                .onSuccess { notify(if (effectId != null) "Entry Effect equipped!" else "Entry Effect removed") }
                .onFailure { notify(it.localizedMessage ?: "Could not equip entry effect") }
        }
    }

    fun purchaseProfileFrame(frame: ProfileFrameDefinition) {
        viewModelScope.launch {
            repo.acquireCosmeticAtomic(
                cosmeticId = frame.id,
                name = frame.name,
                itemType = "frame",
                category = frame.category.label,
                rarity = frame.rarity,
                priceCoins = frame.priceCoins,
                durationDays = frame.durationDays
            ).onSuccess {
                notify("Unlocked & equipped ${frame.name}!")
            }.onFailure {
                notify(it.localizedMessage ?: "Could not unlock frame")
            }
        }
    }

    fun purchaseEntryEffect(effect: EntryEffectDefinition) {
        viewModelScope.launch {
            repo.acquireCosmeticAtomic(
                cosmeticId = effect.id,
                name = effect.name,
                itemType = "entry_effect",
                category = effect.category.label,
                rarity = effect.category.label.uppercase(),
                priceCoins = effect.priceCoins,
                durationDays = effect.durationDays
            ).onSuccess {
                notify("Unlocked & equipped ${effect.name}!")
            }.onFailure {
                notify(it.localizedMessage ?: "Could not unlock entry effect")
            }
        }
    }

    fun enterLiveRoom(room: LiveRoom) {
        activeObservedRoom = room
        // Restoring the exact minimized room preserves viewer count, seat, & Zego RTC without duplicate joins
        val minimized = _minimizedLiveSession.value
        if (minimized != null && minimized.room.id == room.id) {
            _minimizedLiveSession.value = null
            observeRoomDetails(room.id)
            joinZegoForRoom(room, asHost = room.hostUid == uid)
            _activeSeatLock.value?.let { lock ->
                if (lock.roomId == room.id) {
                    viewModelScope.launch {
                        seatLockRepo.sendSeatHeartbeat(lock.roomId, lock.seatId, backgrounded = false)
                    }
                }
            }
            return
        }

        if (activeJoinedRoomId != null && activeJoinedRoomId != room.id) {
            val prev = activeJoinedRoomId
            activeJoinedRoomId = null
            if (prev != null) viewModelScope.launch { repo.adjustRoomViewerCount(prev, -1) }
        }
        observeRoomDetails(room.id)
        reconnectCoordinator.markSessionActive(room.id)
        joinZegoForRoom(room, asHost = room.hostUid == uid)
        LiveSessionForegroundService.startOrUpdate(
            context = getApplication(),
            roomTitle = room.title,
            hostName = room.hostName,
            isHost = room.hostUid == uid,
            isParty = room.roomType == "voice_party",
            cameraOn = room.hostUid == uid && (room.roomType == "video" || room.videoParty),
            micMuted = false
        )
        if (room.hostUid == uid) {
            startHostHeartbeatLoop(room)
        }
        if (preferences.value.watchHistoryEnabled) {
            viewModelScope.launch { repo.recordWatchHistory(room) }
        }
        val profile = _userProfile.value ?: return
        if (room.hostUid != uid) {
            activeJoinedRoomId = room.id
            viewModelScope.launch {
                repo.adjustRoomViewerCount(room.id, +1)
                if (!room.invisibleSpectators) {
                    repo.sendRoomMessage(
                        roomId = room.id,
                        profile = profile,
                        text = "Entered the live stage",
                        type = "join",
                        isModerator = uid in room.moderatorUids,
                        entryEffectId = profile.equippedEntryEffectId
                    )
                }
            }
        }
    }

    /** Minimizes an active Live or Audio Party room into the floating mini player without ending it. */
    fun minimizeLiveRoom(
        room: LiveRoom,
        isHost: Boolean,
        cameraEnabled: Boolean,
        micMuted: Boolean,
        useFrontCamera: Boolean,
        elapsedSeconds: Int
    ) {
        val mySeat = _activeRoomSeats.value.firstOrNull { it.occupantUid == uid }
        _minimizedLiveSession.value = MinimizedLiveSession(
            room = room,
            isHost = isHost,
            cameraEnabled = cameraEnabled,
            micMuted = micMuted,
            useFrontCamera = useFrontCamera,
            startedAtMillis = System.currentTimeMillis(),
            baseElapsedSeconds = elapsedSeconds,
            occupiedSeatId = mySeat?.id,
            occupiedSeatNumber = mySeat?.seatNumber
        )
        LiveSessionForegroundService.startOrUpdate(
            context = getApplication(),
            roomTitle = room.title,
            hostName = room.hostName,
            isHost = isHost,
            isParty = room.roomType == "voice_party",
            cameraOn = cameraEnabled && (room.roomType == "video" || room.videoParty),
            micMuted = micMuted
        )
        if (mySeat != null) {
            viewModelScope.launch {
                seatLockRepo.sendSeatHeartbeat(room.id, mySeat.id, backgrounded = true)
            }
        }
        notify(if (isHost) "Live minimized — stream & mic remain active" else "Room minimized to floating player")
    }

    /** Restores the minimized live room seamlessly without recreating the session. */
    fun restoreMinimizedLiveRoom(): LiveRoom? {
        val session = _minimizedLiveSession.value ?: return null
        _minimizedLiveSession.value = null
        observeRoomDetails(session.room.id)
        session.occupiedSeatId?.let { sid ->
            viewModelScope.launch {
                seatLockRepo.sendSeatHeartbeat(session.room.id, sid, backgrounded = false)
            }
        }
        return session.room
    }

    fun toggleMinimizedMic() {
        val session = _minimizedLiveSession.value ?: return
        val nextMuted = !session.micMuted
        _minimizedLiveSession.value = session.copy(micMuted = nextMuted)
        zegoManager.setMicMuted(nextMuted)
        LiveSessionForegroundService.startOrUpdate(
            context = getApplication(),
            roomTitle = session.room.title,
            hostName = session.room.hostName,
            isHost = session.isHost,
            isParty = session.room.roomType == "voice_party",
            cameraOn = session.cameraEnabled && (session.room.roomType == "video" || session.room.videoParty),
            micMuted = nextMuted
        )
        val seatId = session.occupiedSeatId
        if (!seatId.isNullOrBlank()) {
            viewModelScope.launch {
                seatLockRepo.toggleSeatMute(session.room.id, seatId, muted = nextMuted)
            }
        }
        notify(if (nextMuted) "Mic muted" else "Mic unmuted")
    }

    fun endOrLeaveMinimizedRoom() {
        val session = _minimizedLiveSession.value ?: return
        _minimizedLiveSession.value = null
        if (session.isHost) {
            endLiveRoom(session.room, session.currentElapsedSeconds()) {}
        } else {
            LiveSessionForegroundService.stop(getApplication())
            viewModelScope.launch {
                session.occupiedSeatId?.let { sid ->
                    seatLockRepo.releaseSeatAtomic(session.room.id, sid)
                }
                leaveRoomDetails()
            }
            notify("Left ${session.room.title}")
        }
    }

    fun observeRoomDetails(roomId: String) {
        roomDetailJob?.cancel()
        _activeRoomMessages.value = emptyList()
        _activeRoomSeats.value = emptyList()
        _roomSeatInvitations.value = emptyList()
        roomDetailJob = viewModelScope.launch {
            launch {
                try {
                    repo.observeRoomMessages(roomId).collect { _activeRoomMessages.value = it }
                } catch (e: CancellationException) {
                    val fs = generateSequence<Throwable>(e) { it.cause }.firstOrNull { it is FirebaseFirestoreException }
                    if (fs == null) throw e
                } catch (_: Exception) {}
            }
            launch {
                try {
                    repo.observeRoomSeats(roomId).collect { seats ->
                        _activeRoomSeats.value = seats
                        syncZegoWithCurrentSeats()
                    }
                } catch (e: CancellationException) {
                    val fs = generateSequence<Throwable>(e) { it.cause }.firstOrNull { it is FirebaseFirestoreException }
                    if (fs == null) throw e
                } catch (_: Exception) {}
            }
            launch {
                try {
                    seatLockRepo.observeRoomSeatInvitations(roomId).collect { _roomSeatInvitations.value = it }
                } catch (e: CancellationException) {
                    val fs = generateSequence<Throwable>(e) { it.cause }.firstOrNull { it is FirebaseFirestoreException }
                    if (fs == null) throw e
                } catch (_: Exception) {}
            }
        }
    }

    fun leaveRoomDetails() {
        val leftId = activeJoinedRoomId
        activeJoinedRoomId = null
        val myLock = _activeSeatLock.value
        if (leftId != null) {
            viewModelScope.launch {
                if (myLock != null && myLock.roomId == leftId) {
                    seatLockRepo.releaseSeatAtomic(leftId, myLock.seatId)
                }
                repo.adjustRoomViewerCount(leftId, -1)
            }
        }
        if (_minimizedLiveSession.value == null) {
            activeObservedRoom = null
            zegoManager.leaveRoom()
            LiveSessionForegroundService.stop(getApplication())
        }
        roomDetailJob?.cancel()
        roomDetailJob = null
    }

    fun sendLiveChat(roomId: String, text: String, bubbleStyle: String? = null) {
        val profile = _userProfile.value ?: return
        if (text.isBlank()) return
        val room = _publicRooms.value.firstOrNull { it.id == roomId }
            ?: _myHostRooms.value.firstOrNull { it.id == roomId }
            ?: activeObservedRoom
        if (room != null && uid != room.hostUid && uid in room.mutedUserUids) {
            notify("You are currently muted in this live room.")
            return
        }
        val isMod = room != null && (uid == room.hostUid || uid in room.moderatorUids)
        viewModelScope.launch {
            repo.sendRoomMessage(
                roomId = roomId,
                profile = profile,
                text = text,
                type = "chat",
                bubbleStyle = bubbleStyle,
                isModerator = isMod
            ).onFailure { notify("Message failed: ${it.localizedMessage}") }
        }
    }

    fun sendLiveSticker(room: LiveRoom, sticker: LiveStickerItem) {
        val profile = _userProfile.value ?: return
        viewModelScope.launch {
            repo.sendRoomMessage(
                roomId = room.id,
                profile = profile,
                text = "${sticker.emoji} ${sticker.label}",
                type = "sticker",
                stickerCode = sticker.code,
                bubbleStyle = room.textBubbleStyle
            )
            // Also show reaction on user's occupied seat if seated
            val mySeat = _activeRoomSeats.value.firstOrNull { it.occupantUid == uid }
            if (mySeat != null) {
                repo.setSeatReaction(room.id, mySeat.id, sticker.emoji)
            }
        }
    }

    fun rollRoomDice(room: LiveRoom) {
        val profile = _userProfile.value ?: return
        val roll = (1..6).random()
        val face = listOf("⚀", "⚁", "⚂", "⚃", "⚄", "⚅")[roll - 1]
        viewModelScope.launch {
            repo.sendRoomMessage(
                roomId = room.id,
                profile = profile,
                text = "rolled $face ($roll)!",
                type = "dice",
                stickerCode = "dice_$roll"
            )
            val mySeat = _activeRoomSeats.value.firstOrNull { it.occupantUid == uid }
            if (mySeat != null) {
                repo.setSeatReaction(room.id, mySeat.id, "🎲$roll")
            }
        }
    }

    /** Unified gifting delegate: routes all room gifts through SocialEconomyRepository's atomic 70/30 + agency pipeline. */
    fun sendLiveGift(room: LiveRoom, gift: GiftCatalogItem, quantity: Int, settings: AppSettings = AppSettings()) {
        val profile = _userProfile.value ?: return
        if (!room.allowAudienceGifts && room.hostUid != uid) {
            notify("Host has disabled audience gifting in this room.")
            return
        }
        viewModelScope.launch {
            val unifiedGift = GiftCenterItem(
                id = gift.id,
                name = gift.name,
                category = "Standard",
                coinCost = gift.coinCost,
                emoji = gift.emoji,
                effectLabel = "Live Room Gift",
                enabled = true
            )
            SocialEconomyRepository(getApplication()).sendGiftWithEconomy(
                sender = profile,
                receiverUid = room.hostUid,
                receiverName = room.hostName,
                gift = unifiedGift,
                quantity = quantity,
                roomId = room.id,
                settings = settings,
                levelThresholds = _levelConfig.value.thresholds
            ).onSuccess { tx ->
                notify("Sent ${tx.giftEmoji} ${tx.giftName} x${tx.quantity}!")
            }.onFailure {
                notify(it.localizedMessage ?: "Gift send failed")
            }
        }
    }

    fun updateRoomSettings(room: LiveRoom, fields: Map<String, Any?>, toast: String? = null) {
        if (room.hostUid != uid) return
        viewModelScope.launch {
            repo.updateLiveRoomSettings(room.id, fields)
                .onSuccess { if (toast != null) notify(toast) }
                .onFailure { notify("Settings update failed: ${it.localizedMessage}") }
        }
    }

    fun resizeRoomSeats(room: LiveRoom, newSeatCount: Int) {
        if (room.hostUid != uid) return
        viewModelScope.launch {
            repo.resizeLiveRoomSeats(room.id, room.hostUid, newSeatCount, _activeRoomSeats.value)
                .onSuccess { notify("Switched stage to $newSeatCount seats") }
                .onFailure { notify("Could not resize seats: ${it.localizedMessage}") }
        }
    }

    fun startPkBattle(room: LiveRoom, opponentUid: String, opponentName: String, opponentAvatar: String?, durationSeconds: Int) {
        if (room.hostUid != uid) return
        val profile = _userProfile.value ?: return
        viewModelScope.launch {
            repo.startPkBattle(room.id, opponentUid, opponentName, opponentAvatar, durationSeconds)
                .onSuccess {
                    repo.sendRoomMessage(
                        roomId = room.id,
                        profile = profile,
                        text = "PK Battle started vs $opponentName! Decapitation play: send gifts & flowers to win!",
                        type = "system"
                    )
                    notify("PK Battle started vs $opponentName!")
                }
                .onFailure { notify("Could not start PK: ${it.localizedMessage}") }
        }
    }

    fun boostPkFlower(room: LiveRoom, forHost: Boolean = true, delta: Int = 10) {
        val profile = _userProfile.value ?: return
        viewModelScope.launch {
            repo.boostPkScore(room.id, forHost = forHost, delta = delta)
                .onSuccess {
                    repo.sendRoomMessage(
                        roomId = room.id,
                        profile = profile,
                        text = "sent 🌸 PK Flower Boost (+$delta)!",
                        type = "megaphone"
                    )
                }
        }
    }

    fun toggleRoomPk(room: LiveRoom) {
        if (room.hostUid != uid) return
        viewModelScope.launch {
            repo.updateLiveRoomHostControls(room.id, pkActive = !room.pkActive)
                .onSuccess { notify(if (!room.pkActive) "PK Battle Started!" else "PK Battle Ended") }
        }
    }

    fun activateRoomGuardian(room: LiveRoom, tierName: String) {
        val profile = _userProfile.value ?: return
        viewModelScope.launch {
            repo.incrementGuardianCount(room.id)
                .onSuccess {
                    repo.sendRoomMessage(
                        roomId = room.id,
                        profile = profile,
                        text = "became a $tierName Guardian for ${room.hostName}!",
                        type = "megaphone"
                    )
                    notify("Activated $tierName Guardian badge!")
                }
        }
    }

    fun approveMicRequest(room: LiveRoom, requestEntry: String) {
        if (room.hostUid != uid) return
        val openSeat = _activeRoomSeats.value.firstOrNull { it.occupantUid.isNullOrBlank() && !it.locked }
            ?: return notify("No open unlocked seat available")
        val parts = requestEntry.split(":")
        val applicantUid = parts.firstOrNull()?.takeIf { it.isNotBlank() } ?: return
        val applicantName = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "Guest"
        viewModelScope.launch {
            seatLockRepo.acquireOrSwitchSeatAtomic(
                room = room,
                seatId = openSeat.id,
                seatNumber = openSeat.seatNumber,
                occupantUid = applicantUid,
                occupantName = applicantName,
                occupantAvatarUri = null,
                occupantLevel = 1,
                occupantVipTier = 0,
                videoEnabled = room.videoParty
            ).onSuccess { res ->
                when (res) {
                    is SeatOpResult.Acquired -> {
                        repo.removeMicRequest(room.id, requestEntry)
                        notify("$applicantName joined Seat #${openSeat.seatNumber}")
                    }
                    is SeatOpResult.Rejected -> notify(res.reason)
                    else -> Unit
                }
            }.onFailure { notify(it.localizedMessage ?: "Could not assign seat") }
        }
    }

    fun rejectMicRequest(room: LiveRoom, requestEntry: String) {
        if (room.hostUid != uid) return
        viewModelScope.launch {
            repo.removeMicRequest(room.id, requestEntry)
            notify("Mic request dismissed")
        }
    }

    fun assignUserToOpenSeat(room: LiveRoom, target: PublicProfile) {
        if (room.hostUid != uid) return
        val openSeat = _activeRoomSeats.value.firstOrNull { it.occupantUid.isNullOrBlank() && !it.locked }
            ?: return notify("All seats are occupied or locked")
        viewModelScope.launch {
            seatLockRepo.acquireOrSwitchSeatAtomic(
                room = room,
                seatId = openSeat.id,
                seatNumber = openSeat.seatNumber,
                occupantUid = target.userId,
                occupantName = target.displayName,
                occupantAvatarUri = target.avatarUri,
                occupantLevel = target.userLevel,
                occupantVipTier = target.vipTier,
                videoEnabled = room.videoParty
            ).onSuccess { res ->
                when (res) {
                    is SeatOpResult.Acquired -> notify("Assigned ${target.displayName} to Seat #${openSeat.seatNumber}")
                    is SeatOpResult.Rejected -> notify(res.reason)
                    else -> Unit
                }
            }.onFailure { notify(it.localizedMessage ?: "Seat assignment failed") }
        }
    }

    fun inviteUserToSeat(room: LiveRoom, target: PublicProfile, seat: LiveRoomSeat) {
        if (room.hostUid != uid) return
        val hostName = _userProfile.value?.displayName ?: room.hostName
        viewModelScope.launch {
            seatLockRepo.sendSeatInvitation(room, hostName, target, seat)
                .onSuccess { notify("Invited ${target.displayName} to Seat #${seat.seatNumber}") }
                .onFailure { notify(it.localizedMessage ?: "Could not send seat invite") }
        }
    }

    fun respondToSeatInvitation(invitation: SeatInvitation, accept: Boolean, room: LiveRoom) {
        val profile = _userProfile.value ?: return
        viewModelScope.launch {
            seatLockRepo.respondSeatInvitation(invitation, accept, room, profile)
                .onSuccess { op ->
                    if (!accept) {
                        notify("Declined seat invitation")
                    } else when (op) {
                        is SeatOpResult.Acquired -> notify("Joined Seat #${op.seatNumber}!")
                        is SeatOpResult.Rejected -> notify(op.reason)
                        else -> Unit
                    }
                }
                .onFailure { notify(it.localizedMessage ?: "Could not respond to invite") }
        }
    }

    fun endLiveRoom(room: LiveRoom, durationSeconds: Int, onEnded: () -> Unit) {
        viewModelScope.launch {
            _minimizedLiveSession.value = null
            activeObservedRoom = null
            stopHostHeartbeatLoop()
            musicController.stopAndHide(clearQueue = true)
            zegoManager.leaveRoom()
            LiveSessionForegroundService.stop(getApplication())
            if (room.hostUid == uid) {
                seatLockRepo.cleanupAllRoomSeatsOnClose(room.id)
                val hostProfile = _userProfile.value
                if (hostProfile != null) {
                    repo.endLiveRoomWithBroadcast(room.id, hostProfile, durationSeconds)
                } else {
                    repo.updateLiveRoomHostControls(room.id, status = "ended", durationSeconds = durationSeconds)
                }
                // Evaluate verified Streaming Level (1..25) XP with anti-abuse protection
                val sessionId = room.sessionId.ifBlank { "sess_${room.id}" }
                repo.recordVerifiedStreamingSessionXp(
                    sessionId = sessionId,
                    durationSeconds = durationSeconds,
                    verifiedHeartbeats = activeHostVerifiedHeartbeats.coerceAtLeast(1),
                    peakViewers = activeHostPeakViewers.coerceAtLeast(room.viewerCount),
                    giftPointsEarned = room.pointsEarned,
                    backgroundOnly = false
                ).onSuccess { outcome ->
                    if (outcome.accepted && outcome.leveledUp) {
                        _streamingLevelUpEvent.value = outcome.newLevel
                    }
                }
            } else {
                val mySeat = _activeRoomSeats.value.firstOrNull { it.occupantUid == uid }
                if (mySeat != null) {
                    seatLockRepo.releaseSeatAtomic(room.id, mySeat.id)
                }
            }
            _lastEndedRoom.value = room.copy(status = "ended", durationSeconds = durationSeconds)
            leaveRoomDetails()
            onEnded()
        }
    }

    fun interactWithSeat(room: LiveRoom, seat: LiveRoomSeat, action: String) {
        val profile = _userProfile.value ?: return
        val isHost = room.hostUid == uid
        viewModelScope.launch {
            when (action) {
                "join" -> {
                    if (seat.locked && !isHost) return@launch notify("Seat #${seat.seatNumber} is locked by host")
                    seatLockRepo.acquireOrSwitchMySeat(room, seat, profile, videoEnabled = room.videoParty)
                        .onSuccess { res ->
                            when (res) {
                                is SeatOpResult.Acquired -> {
                                    val switched = if (res.releasedPreviousSeatId != null) " (previous seat released)" else ""
                                    notify("Took Seat #${res.seatNumber}$switched")
                                }
                                is SeatOpResult.Rejected -> notify(res.reason)
                                else -> Unit
                            }
                        }
                        .onFailure { notify(it.localizedMessage ?: "Could not join seat") }
                }
                "leave" -> {
                    seatLockRepo.releaseSeatAtomic(room.id, seat.id)
                        .onSuccess { notify("Left Seat #${seat.seatNumber}") }
                        .onFailure { notify(it.localizedMessage ?: "Could not leave seat") }
                }
                "mute" -> {
                    if (seat.hostMuted && !isHost) {
                        notify("You were muted by the host.")
                    } else {
                        seatLockRepo.toggleSeatMute(room.id, seat.id, muted = !seat.muted, hostMuted = if (isHost) false else null)
                    }
                }
                "host_mute" -> {
                    if (isHost) {
                        val nextMuted = !seat.muted
                        seatLockRepo.toggleSeatMute(room.id, seat.id, muted = nextMuted, hostMuted = nextMuted)
                            .onSuccess { notify(if (nextMuted) "Muted Seat #${seat.seatNumber}" else "Unmuted Seat #${seat.seatNumber}") }
                    }
                }
                "video" -> {
                    repo.updateSeat(room.id, seat.id, seat.occupantUid, seat.occupantName, muted = seat.muted, avatarUri = seat.avatarUri, videoEnabled = !seat.videoEnabled)
                }
                "lock" -> {
                    if (isHost) {
                        seatLockRepo.toggleSeatLock(room.id, seat.id, !seat.locked)
                            .onSuccess { notify(if (!seat.locked) "Locked Seat #${seat.seatNumber}" else "Unlocked Seat #${seat.seatNumber}") }
                    }
                }
                "kick" -> {
                    if (isHost) {
                        seatLockRepo.releaseSeatAtomic(room.id, seat.id)
                            .onSuccess { notify("Removed user from Seat #${seat.seatNumber}") }
                    }
                }
            }
        }
    }

    /** Purchases or renews paid VIP 1–10 membership atomically (NEVER alters free User Level 1–100). */
    fun purchaseOrRenewVip(tierConfig: VipTierConfig) {
        val profile = _userProfile.value ?: return notify("Profile loading, please wait...")
        viewModelScope.launch {
            levelVipRepo.purchaseOrRenewVipAtomic(profile, tierConfig)
                .onSuccess { member ->
                    notify("${member.tierName} active for ${tierConfig.durationDays} days!")
                }
                .onFailure { err ->
                    notify(err.localizedMessage ?: "VIP purchase failed")
                }
        }
    }

    fun scheduleLiveEvent(title: String, category: String, scheduledLabel: String) {
        val profile = _userProfile.value ?: return
        if (title.isBlank() || scheduledLabel.isBlank()) {
            notify("Please enter event title and schedule time")
            return
        }
        viewModelScope.launch {
            repo.createLiveEvent(profile, title, category, scheduledLabel)
                .onSuccess { notify("Live Event scheduled!") }
                .onFailure { notify("Could not schedule event: ${it.localizedMessage}") }
        }
    }

    // --- SQUARE FEED ---

    fun publishSquarePost(content: String, topicTag: String?, mediaType: String, visibility: String) {
        val profile = _userProfile.value ?: return
        if (content.isBlank()) return notify("Write something to share on Square")
        viewModelScope.launch {
            repo.createSquarePost(profile, content, topicTag, mediaType, visibility)
                .onSuccess { notify("Posted to Lala Square!") }
                .onFailure { notify("Post failed: ${it.localizedMessage}") }
        }
    }

    fun likeSquarePost(post: SquarePost) {
        viewModelScope.launch {
            repo.toggleSquarePostLike(post.id)
                .onFailure { notify("Could not update like: ${it.localizedMessage}") }
        }
    }

    fun sharePostToUser(post: SquarePost, target: PublicProfile) {
        val profile = _userProfile.value ?: return
        viewModelScope.launch {
            val snippet = post.content.take(120)
            val shareText = "✨ Shared Moment by ${post.authorName}: \"$snippet\" ${post.topicTag.orEmpty()}".trim()
            val existing = _conversations.value.firstOrNull {
                !it.isGroup && target.userId in it.participantUids && uid in it.participantUids
            }
            if (existing != null) {
                repo.sendDirectMessage(existing, profile, shareText, msgType = "text")
            } else {
                repo.createOrOpenConversation(
                    peerUid = target.userId,
                    peerName = target.displayName,
                    peerLalaId = target.lalaId.replace(Regex("[^0-9]"), ""),
                    initialMessage = shareText
                )
            }
            repo.recordUniquePostShare(post.id)
            notify("Shared Moment with ${target.displayName}")
        }
    }

    fun recordPostGiftOnPost(post: SquarePost, quantity: Int, totalCoins: Int) {
        viewModelScope.launch {
            repo.recordPostGift(post.id, quantity, totalCoins)
        }
    }

    fun deleteSquarePost(postId: String) {
        viewModelScope.launch {
            repo.deleteSquarePost(postId)
                .onSuccess { notify("Post deleted") }
        }
    }

    fun openPostComments(postId: String) {
        postCommentJob?.cancel()
        _activePostComments.value = emptyList()
        postCommentJob = collectSafe("comments_$postId", repo.observeSquareComments(postId)) {
            _activePostComments.value = it
        }
    }

    fun addPostComment(post: SquarePost, text: String) {
        val profile = _userProfile.value ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            repo.addSquareComment(post.id, profile, text, post.commentsCount)
                .onSuccess { notify("Comment added") }
        }
    }

    // --- MESSAGING & SECURITY LOGS ---

    private var loginAuditRecorded = false

    private fun recordCurrentDeviceLogin() {
        if (loginAuditRecorded) return
        loginAuditRecorded = true
        viewModelScope.launch {
            val firebaseUser = FirebaseAuth.getInstance().currentUser
            val manufacturer = Build.MANUFACTURER.orEmpty().trim().replaceFirstChar { it.uppercase() }
            val model = Build.MODEL.orEmpty().trim()
            val deviceName = if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model".trim().ifBlank { "Android Device" }
            val osVersion = Build.VERSION.RELEASE.orEmpty().ifBlank { "14" }
            val providerId = firebaseUser?.providerData?.firstOrNull { it.providerId != "firebase" }?.providerId ?: "google.com"
            val providerLabel = when {
                providerId.contains("google", ignoreCase = true) -> "Google / Gmail"
                providerId.contains("facebook", ignoreCase = true) -> "Facebook"
                providerId.contains("phone", ignoreCase = true) -> "Phone Number"
                else -> providerId.replace(".com", "").replaceFirstChar { it.uppercase() }
            }
            val loginDateTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
            repo.logDeviceLoginSecurityEvent(
                email = firebaseUser?.email,
                providerLabel = providerLabel,
                deviceName = deviceName,
                osVersion = osVersion,
                loginDateTime = loginDateTime
            )
        }
    }

    fun markAnnouncementsRead(ids: Set<String>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            prefsStore.markAnnouncementsRead(ids)
        }
    }

    fun markAllUnreadAsRead() {
        viewModelScope.launch {
            val annIds = _officialAnnouncements.value.map { it.id }.filter { it.isNotBlank() }.toSet()
            prefsStore.markAnnouncementsRead(annIds)
            val unreadNotifIds = _notifications.value.filter { !it.read }.map { it.id }
            repo.markNotificationsRead(unreadNotifIds)
            val unreadConvIds = _conversations.value.filter {
                it.lastSenderUid != null && it.lastSenderUid != uid && !it.lastReadBy.contains(uid)
            }.map { it.id }
            repo.markConversationsRead(unreadConvIds)
            notify("All unread messages and notices marked as read")
        }
    }

    fun startConversation(peerName: String, peerLalaId: String?, firstMessage: String, onCreated: (String) -> Unit) {
        if (peerName.isBlank()) return notify("Enter recipient name")
        viewModelScope.launch {
            val peerUid = "peer_${peerLalaId?.ifBlank { peerName } ?: peerName}"
            repo.createOrOpenConversation(peerUid, peerName, peerLalaId, firstMessage.ifBlank { "Hi!" })
                .onSuccess { convId -> onCreated(convId) }
                .onFailure { notify("Could not start chat: ${it.localizedMessage}") }
        }
    }

    fun startDirectChatWithProfile(target: PublicProfile, onOpened: (Conversation) -> Unit) {
        val existing = _conversations.value.firstOrNull { conv ->
            !conv.isGroup && conv.participantUids.contains(target.userId)
        }
        if (existing != null) {
            openConversation(existing.id)
            onOpened(existing)
            return
        }
        viewModelScope.launch {
            val cleanId = target.lalaId.replace(Regex("[^0-9]"), "").ifBlank { target.lalaId }
            repo.createOrOpenConversation(
                peerUid = target.userId,
                peerName = target.displayName,
                peerLalaId = cleanId,
                initialMessage = "Hi ${target.displayName}!"
            ).onSuccess { convId ->
                openConversation(convId)
                onOpened(
                    Conversation(
                        id = convId,
                        participantUids = listOf(uid, target.userId),
                        peerName = target.displayName,
                        peerLalaId = cleanId,
                        isGroup = false,
                        lastMessage = "Hi ${target.displayName}!"
                    )
                )
            }.onFailure {
                notify("Could not open chat: ${it.localizedMessage}")
            }
        }
    }

    fun createGroupChat(groupName: String, members: List<PublicProfile>, onCreated: (Conversation) -> Unit) {
        val me = _userProfile.value ?: return notify("Profile loading, try again")
        if (members.isEmpty()) return notify("Select at least 1 user to create a group")
        val cleanName = groupName.trim().ifBlank { "Lala Live Group" }
        viewModelScope.launch {
            repo.createGroupConversation(cleanName, members, me)
                .onSuccess { convId ->
                    notify("Group \"$cleanName\" created!")
                    openConversation(convId)
                    val participants = (listOf(uid) + members.map { it.userId }).distinct()
                    onCreated(
                        Conversation(
                            id = convId,
                            participantUids = participants,
                            peerName = cleanName,
                            peerLalaId = "GROUP • ${participants.size}",
                            isGroup = true,
                            lastMessage = "${me.displayName} created group \"$cleanName\""
                        )
                    )
                }
                .onFailure { notify("Could not create group: ${it.localizedMessage}") }
        }
    }

    fun deleteConversations(convIds: List<String>) {
        if (convIds.isEmpty()) return
        viewModelScope.launch {
            repo.deleteConversations(convIds)
                .onSuccess { count -> notify("Deleted $count chat conversation${if (count == 1) "" else "s"}") }
                .onFailure { notify("Delete failed: ${it.localizedMessage}") }
        }
    }

    fun emptyMessageList() {
        val allIds = _conversations.value.map { it.id }
        if (allIds.isEmpty()) {
            notify("Your message list is already empty")
            return
        }
        deleteConversations(allIds)
    }

    fun openConversation(convId: String) {
        dmJob?.cancel()
        _activeDirectMessages.value = emptyList()
        dmJob = collectSafe("dm_$convId", repo.observeDirectMessages(convId, uid)) {
            _activeDirectMessages.value = it
        }
    }

    fun sendDirectMessage(conversation: Conversation, text: String, msgType: String = "text") {
        val profile = _userProfile.value ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            repo.sendDirectMessage(conversation, profile, text, msgType)
                .onFailure { notify("Failed to send message: ${it.localizedMessage}") }
        }
    }

    // --- AGENT & AGENCY ---

    fun applyAsAgent(agencyName: String, country: String) {
        if (agencyName.trim().length < 2) return notify("Agency name must be at least 2 characters")
        viewModelScope.launch {
            repo.applyAsAgent(agencyName, country)
                .onSuccess { notify("Agency application submitted!") }
                .onFailure { notify("Application failed: ${it.localizedMessage}") }
        }
    }

    fun addHostToAgency(hostName: String, hostLalaId: String) {
        if (hostName.isBlank() || hostLalaId.trim().length < 4) {
            return notify("Enter valid Host Name and Lala ID (4+ chars)")
        }
        viewModelScope.launch {
            repo.createHostApplication(uid, hostName, hostLalaId, requestType = "join")
                .onSuccess { notify("Host binding invitation created") }
                .onFailure { notify("Could not add host: ${it.localizedMessage}") }
        }
    }

    fun updateHostApplication(appId: String, status: String) {
        viewModelScope.launch {
            repo.updateHostApplicationStatus(uid, appId, status)
                .onSuccess { notify("Application marked $status") }
        }
    }

    fun submitWithdrawal(amountPoints: Long, payoutMethod: String, accountHint: String, minWithdrawalPoints: Long = 1000L) {
        val profile = _userProfile.value ?: return
        if (amountPoints <= 0L || accountHint.isBlank()) {
            return notify("Enter valid withdrawal diamonds and payout account")
        }
        viewModelScope.launch {
            repo.submitWithdrawalRequestAtomic(profile, amountPoints, payoutMethod, accountHint, minWithdrawalPoints)
                .onSuccess { notify("Withdrawal request submitted for CEO review") }
                .onFailure { notify("Withdrawal failed: ${it.localizedMessage}") }
        }
    }

    // --- HELP CENTER & CEO CONTROL ROOM ---

    fun saveSupportDraft(category: String, issueDetail: String?, description: String, reportedUserId: String?) {
        viewModelScope.launch {
            repo.saveSupportDraft(category, issueDetail, description, reportedUserId)
                .onSuccess { notify("Draft saved to cloud") }
        }
    }

    fun createSupportTicket(
        category: String,
        issueDetail: String,
        description: String,
        reportedUserId: String?,
        onCreated: (SupportTicket) -> Unit
    ) {
        val profile = _userProfile.value ?: return
        if (description.trim().length < 5) return notify("Please describe your issue (5+ characters)")
        viewModelScope.launch {
            repo.createSupportTicket(profile, category, issueDetail.ifBlank { category }, description, reportedUserId)
                .onSuccess { ticket ->
                    notify("Ticket ${ticket.ticketNumber} routed to CEO Support Desk")
                    onCreated(ticket)
                }
                .onFailure { notify("Could not submit ticket: ${it.localizedMessage}") }
        }
    }

    fun openTicketChat(ticket: SupportTicket) {
        ticketMsgJob?.cancel()
        _activeTicketMessages.value = emptyList()
        ticketMsgJob = collectSafe("ticket_${ticket.id}", repo.observeSupportMessages(ticket.id, ticket.userId)) {
            _activeTicketMessages.value = it
        }
    }

    fun sendTicketReply(ticket: SupportTicket, text: String, asCeo: Boolean) {
        val profile = _userProfile.value ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            repo.sendSupportMessage(ticket, profile, text, asCeo)
                .onFailure { notify("Reply failed: ${it.localizedMessage}") }
        }
    }

    fun resolveOrRateTicket(ticketId: String, status: String, stars: Int? = null, comment: String? = null) {
        viewModelScope.launch {
            repo.updateTicketStatusOrRating(ticketId, status, stars, comment)
                .onSuccess { notify(if (stars != null) "Thank you for rating ($stars★)!" else "Ticket marked $status") }
        }
    }

    fun submitSafetyReport(targetType: String, targetId: String, reason: String, details: String?) {
        viewModelScope.launch {
            repo.submitSafetyReport(targetType, targetId, reason, details)
                .onSuccess { notify("Safety report submitted to Moderation Queue") }
                .onFailure { notify("Report failed: ${it.localizedMessage}") }
        }
    }

    // --- CEO ADMIN ACTIONS ---

    fun ceoApproveWithdrawal(requestId: String, status: String) {
        if (!isCeo) return
        viewModelScope.launch {
            repo.reviewWithdrawalAsCeo(requestId, status)
                .onSuccess { notify("Withdrawal marked $status") }
        }
    }

    fun ceoReviewAgent(agentUid: String, status: String, level: String = "B") {
        if (!isCeo) return
        viewModelScope.launch {
            repo.reviewAgentAsCeo(agentUid, status, level)
                .onSuccess { notify("Agency status updated to $status") }
        }
    }

    fun ceoResolveReport(reportId: String, status: String) {
        if (!isCeo) return
        viewModelScope.launch {
            repo.resolveReportAsCeo(reportId, status)
                .onSuccess { notify("Safety report marked $status") }
        }
    }

    override fun onCleared() {
        super.onCleared()
        suspendSessionForBanOrSignOut(stopProfileListener = true)
    }
}

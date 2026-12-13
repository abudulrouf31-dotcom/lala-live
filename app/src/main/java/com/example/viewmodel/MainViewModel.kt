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
import com.example.data.pk.*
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
import com.example.live.zego.ZegoStreamNaming
import com.example.live.zego.ZegoStreamRole
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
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
    private val pkRepo by lazy { PkBattleRepository(application) }
    private val liveSessionRepo by lazy { LiveSessionRepository() }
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

    private val _activeRoomViewers = MutableStateFlow<List<LiveRoomViewer>>(emptyList())
    val activeRoomViewers: StateFlow<List<LiveRoomViewer>> = _activeRoomViewers.asStateFlow()

    private val _activeRoomSnapshot = MutableStateFlow<LiveRoom?>(null)
    val activeRoomSnapshot: StateFlow<LiveRoom?> = _activeRoomSnapshot.asStateFlow()

    private val _rawPublicLiveRooms = MutableStateFlow<List<LiveRoom>>(emptyList())
    private var viewerPresenceJob: Job? = null
    private var publicRoomsSweeperJob: Job? = null

    private val roomModerationRepo = RoomModerationRepository(application)

    private val _activeRoomRoles = MutableStateFlow<List<RoomRoleAssignment>>(emptyList())
    val activeRoomRoles: StateFlow<List<RoomRoleAssignment>> = _activeRoomRoles.asStateFlow()

    private val _activeRoomBans = MutableStateFlow<List<RoomBanRecord>>(emptyList())
    val activeRoomBans: StateFlow<List<RoomBanRecord>> = _activeRoomBans.asStateFlow()

    private val _myActiveRoomBan = MutableStateFlow<RoomBanRecord?>(null)
    val myActiveRoomBan: StateFlow<RoomBanRecord?> = _myActiveRoomBan.asStateFlow()

    private val _activePostComments = MutableStateFlow<List<SquareComment>>(emptyList())
    val activePostComments: StateFlow<List<SquareComment>> = _activePostComments.asStateFlow()

    private val _activeDirectMessages = MutableStateFlow<List<DirectMessage>>(emptyList())
    val activeDirectMessages: StateFlow<List<DirectMessage>> = _activeDirectMessages.asStateFlow()

    private val _activeTicketMessages = MutableStateFlow<List<SupportMessage>>(emptyList())
    val activeTicketMessages: StateFlow<List<SupportMessage>> = _activeTicketMessages.asStateFlow()

    private val _lastEndedRoom = MutableStateFlow<LiveRoom?>(null)
    val lastEndedRoom: StateFlow<LiveRoom?> = _lastEndedRoom.asStateFlow()

    private val _isStartingLive = MutableStateFlow(false)
    val isStartingLive: StateFlow<Boolean> = _isStartingLive.asStateFlow()

    private val _liveStartError = MutableStateFlow<String?>(null)
    val liveStartError: StateFlow<String?> = _liveStartError.asStateFlow()

    private val _needsProfileOnboarding = MutableStateFlow(false)
    val needsProfileOnboarding: StateFlow<Boolean> = _needsProfileOnboarding.asStateFlow()

    private val _onboardingSaving = MutableStateFlow(false)
    val onboardingSaving: StateFlow<Boolean> = _onboardingSaving.asStateFlow()

    private fun onboardingPrefs() =
        getApplication<Application>().getSharedPreferences("lala_onboarding_prefs", android.content.Context.MODE_PRIVATE)

    fun completeProfileOnboarding(
        displayName: String,
        countryCode: String,
        countryName: String,
        pickedAvatarUri: Uri?,
        onFinished: () -> Unit = {}
    ) {
        val current = _userProfile.value ?: return
        val cleanName = displayName.trim().take(60)
        if (cleanName.length < 2) {
            notify("Please enter your name (at least 2 characters).")
            return
        }
        viewModelScope.launch {
            _onboardingSaving.value = true
            try {
                var uploadedAvatarUrl: String? = null
                if (pickedAvatarUri != null) {
                    val mediaRepo = com.example.data.media.FirebaseMediaRepository(getApplication())
                    val uploadRes = runCatching {
                        mediaRepo.uploadPickedImage(
                            uri = pickedAvatarUri,
                            folder = com.example.data.media.MediaFolder.USER_AVATAR,
                            linkedCollection = "users",
                            linkedDocId = uid,
                            linkedField = "avatarUri"
                        )
                    }.getOrNull()
                    val url = uploadRes?.getOrNull()?.record?.downloadUrl
                    if (!url.isNullOrBlank()) {
                        uploadedAvatarUrl = url
                        runCatching {
                            SocialEconomyRepository(getApplication()).updateProfileMediaAndPrivacy(avatarUri = url)
                        }
                    }
                }
                repo.updateProfile(
                    displayName = cleanName,
                    countryCode = countryCode,
                    countryName = countryName,
                    bio = current.bio.orEmpty().ifBlank { "Welcome to my Lala Live stage!" },
                    gender = current.gender.orEmpty().ifBlank { "unspecified" }
                )
                val updated = (_userProfile.value ?: current).copy(
                    displayName = cleanName,
                    countryCode = countryCode,
                    countryName = countryName,
                    avatarUri = uploadedAvatarUrl ?: (_userProfile.value ?: current).avatarUri
                )
                _userProfile.value = updated
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching { SocialEconomyRepository(getApplication()).syncPublicProfile(updated) }
                }
                onboardingPrefs().edit().putBoolean("onboarding_done_$uid", true).apply()
                _needsProfileOnboarding.value = false
                notify("Welcome to LALA LIVE, $cleanName!")
                onFinished()
            } finally {
                _onboardingSaving.value = false
            }
        }
    }

    private val _liveRoomSyncError = MutableStateFlow<String?>(null)
    val liveRoomSyncError: StateFlow<String?> = _liveRoomSyncError.asStateFlow()
    private var pendingLiveSyncRetry: (() -> Unit)? = null
    private var activePublishRoomJob: Job? = null
    private val endedRoomIds: MutableSet<String> =
        java.util.Collections.synchronizedSet(mutableSetOf())

    fun clearLiveRoomSyncError() {
        _liveRoomSyncError.value = null
    }

    fun retryActiveLiveRoomSync() {
        val retry = pendingLiveSyncRetry ?: return
        _liveRoomSyncError.value = null
        retry()
    }

    fun clearLiveStartError(resetPendingLaunch: Boolean = false) {
        _liveStartError.value = null
        if (resetPendingLaunch) {
            _isStartingLive.value = false
            reconnectCoordinator.releaseRoomLaunchLock()
        }
    }

    // Phase 3: Minimize without ending, atomic seat lock, invitations, Level 1-100 & separate VIP 1-10
    private val _minimizedLiveSession = MutableStateFlow<MinimizedLiveSession?>(null)
    val minimizedLiveSession: StateFlow<MinimizedLiveSession?> = _minimizedLiveSession.asStateFlow()

    private val _activeSeatLock = MutableStateFlow<ActiveSeatLock?>(null)
    val activeSeatLock: StateFlow<ActiveSeatLock?> = _activeSeatLock.asStateFlow()

    private val _roomSeatInvitations = MutableStateFlow<List<SeatInvitation>>(emptyList())
    val roomSeatInvitations: StateFlow<List<SeatInvitation>> = _roomSeatInvitations.asStateFlow()

    private val _pkInvitations = MutableStateFlow<List<PkInvitation>>(emptyList())
    val pkInvitations: StateFlow<List<PkInvitation>> = _pkInvitations.asStateFlow()

    private val _activeRandomPkSearchId = MutableStateFlow<String?>(null)
    val activeRandomPkSearchId: StateFlow<String?> = _activeRandomPkSearchId.asStateFlow()

    private val _activePkBattle = MutableStateFlow<PkBattleDoc?>(null)
    val activePkBattle: StateFlow<PkBattleDoc?> = _activePkBattle.asStateFlow()

    private val _pkBattleHistory = MutableStateFlow<List<PkBattleDoc>>(emptyList())
    val pkBattleHistory: StateFlow<List<PkBattleDoc>> = _pkBattleHistory.asStateFlow()

    private val _pkWinnerAnnouncement = MutableStateFlow<PkBattleResultAnnouncement?>(null)
    val pkWinnerAnnouncement: StateFlow<PkBattleResultAnnouncement?> = _pkWinnerAnnouncement.asStateFlow()

    fun dismissPkWinnerAnnouncement() {
        _pkWinnerAnnouncement.value = null
    }

    private var activePkBattleJob: Job? = null
    private var activePkBattleObservedId: String? = null
    private var randomPkPollJob: Job? = null
    private val endedPkBattleIds = mutableSetOf<String>()
    private val notifiedInviteTerminalIds = mutableSetOf<String>()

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
    private var publicRoomsJob: Job? = null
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

    private var pkStreamStarted = false
    private var levelVipStreamsStarted = false
    private var walletStreamsStarted = false
    private var secondaryProfileStreamsStarted = false
    private var eventsAnnouncementsStarted = false
    private var agencyStreamsStarted = false
    private var supportStreamsStarted = false

    private fun resetLazyStreamFlags() {
        pkStreamStarted = false
        levelVipStreamsStarted = false
        walletStreamsStarted = false
        secondaryProfileStreamsStarted = false
        eventsAnnouncementsStarted = false
        agencyStreamsStarted = false
        supportStreamsStarted = false
    }

    private fun bootstrapAndObserve() {
        viewModelScope.launch {
            _profileLoading.value = true
            try {
                // Phase 9: Bounded 10s timeout guarantees Firebase profile bootstrap NEVER spins infinitely on poor networks
                val ensuredResult = withTimeoutOrNull(10_000L) {
                    repo.ensureUserProfile(CURRENT_POLICY_VERSION)
                }
                ensuredResult
                    ?.onSuccess { ensuredProfile ->
                        if (_userProfile.value == null) {
                            _userProfile.value = ensuredProfile
                        }
                        if (repo.newlyCreatedProfileUid == uid &&
                            !onboardingPrefs().getBoolean("onboarding_done_$uid", false)
                        ) {
                            _needsProfileOnboarding.value = true
                        }
                        val isRestricted = !isCeo && (
                            ensuredProfile.accountStatus.equals("banned", ignoreCase = true) ||
                                ensuredProfile.accountStatus.equals("suspended", ignoreCase = true)
                            )
                        if (!isRestricted) {
                            // Immediately mirror profile to publicProfiles so this user's numeric Lala ID is searchable everywhere in real time
                            viewModelScope.launch(Dispatchers.IO) {
                                runCatching {
                                    SocialEconomyRepository(getApplication()).syncPublicProfile(ensuredProfile)
                                }.onFailure { Log.w(TAG, "Public profile ID sync notice: ${it.message}") }
                            }
                            // Safely end any orphaned live rooms left over from a previous app crash/closure
                            // without EVER racing against a brand-new live room launch in this session
                            viewModelScope.launch(Dispatchers.IO) {
                                val currentRoomId = activeObservedRoom?.id ?: _minimizedLiveSession.value?.room?.id
                                if (currentRoomId == null && !_isStartingLive.value && activePublishRoomJob?.isActive != true) {
                                    runCatching { repo.cleanupOtherLiveRoomsForHost(uid, excludeRoomId = null) }
                                }
                            }
                            // Defer non-critical startup housekeeping so Live/Party launch & feed get 100% Firestore bandwidth first
                            viewModelScope.launch(Dispatchers.IO) {
                                delay(2_500L)
                                runCatching {
                                    schemaInitializer.initializeCoreEconomicSchema(ensuredProfile)
                                        .onFailure { Log.w(TAG, "Economic schema init notice: ${it.message}") }
                                }
                                runCatching { recordCurrentDeviceLogin() }
                                val hasLegacyInline = ensuredProfile.avatarUri?.startsWith("data:image/", true) == true ||
                                    ensuredProfile.coverUri?.startsWith("data:image/", true) == true
                                if (hasLegacyInline) {
                                    runCatching { mediaMigrationManager.migrateCurrentUserLegacyMedia(uid) }
                                        .onFailure { Log.w(TAG, "Background media self-migration notice: ${it.message}") }
                                }
                            }
                        }
                    }
                    ?.onFailure { Log.w(TAG, "Profile sync notice: ${it.localizedMessage}") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Profile bootstrap fallback: ${e.localizedMessage}")
            } finally {
                _profileLoading.value = false
            }
        }

        profileJob?.cancel()
        var lastSyncedPublicKey: String? = null
        profileJob = collectSafe("profile", repo.observeUserProfile(uid)) { rawProfile ->
            val prev = previousObservedLevel
            val profile = rawProfile?.let { p ->
                val computedWealth = com.example.data.level.LevelProgressionEngine
                    .calculateWealthProgress(p.totalGiftedCoins)
                    .level
                val computedCharm = com.example.data.level.LevelProgressionEngine
                    .calculateCharmProgress(p.totalEarnedDiamonds)
                    .level
                val computedStreaming = com.example.data.level.StreamingLevelEngine
                    .calculateProgress(p.streamingXp)
                    .level
                val refreshedWealth = maxOf(p.wealthLevel, computedWealth).coerceIn(0, 300)
                val refreshedCharm = maxOf(p.charmLevel, computedCharm).coerceIn(0, 300)
                val refreshedStreaming = maxOf(p.streamingLevel, computedStreaming).coerceIn(0, 300)
                if (refreshedWealth != p.wealthLevel || refreshedCharm != p.charmLevel || refreshedStreaming != p.streamingLevel) {
                    p.copy(
                        wealthLevel = refreshedWealth,
                        charmLevel = refreshedCharm,
                        streamingLevel = refreshedStreaming,
                        userLevel = maxOf(p.userLevel, refreshedWealth).coerceAtLeast(1)
                    )
                } else {
                    p
                }
            }
            if (profile != null) {
                if (prev != null && profile.userLevel > prev) {
                    _levelUpEvent.value = profile.userLevel
                }
                previousObservedLevel = profile.userLevel
                val syncKey = "${profile.userId}|${profile.lalaId}|${profile.displayName}|${profile.avatarUri}|${profile.vipTier}|${profile.hostVerified}|${profile.blueTickVerified}|${profile.equippedFrameId}|${profile.equippedFrameUrl}|${profile.equippedEntryEffectId}|${profile.equippedEntryEffectUrl}|${profile.equippedBadgeId}|${profile.equippedBadgeUrl}|${profile.wealthLevel}|${profile.charmLevel}|${profile.streamingLevel}"
                val isRestricted = !isCeo && (
                    profile.accountStatus.equals("banned", ignoreCase = true) ||
                        profile.accountStatus.equals("suspended", ignoreCase = true)
                    )
                if (!isRestricted && syncKey != lastSyncedPublicKey) {
                    lastSyncedPublicKey = syncKey
                    viewModelScope.launch(Dispatchers.IO) {
                        runCatching {
                            SocialEconomyRepository(getApplication()).syncPublicProfile(profile)
                        }.onFailure { Log.w(TAG, "Public profile auto-sync notice: ${it.message}") }
                    }
                }
            }
            _userProfile.value = profile
        }
        sessionJobs.forEach { it.cancel() }
        sessionJobs.clear()
        resetLazyStreamFlags()

        // ONLY 7 lightweight core Firestore streams start at launch so Live/Party rooms open fast and never congest Firebase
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
                        syncZegoWithCurrentSeats()
                    }
                    if (statusHint.isNotBlank()) {
                        runCatching {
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
        }
        startPublicRoomsObserver()
        // Calibrate authoritative Firestore server clock ONLY after a freshly confirmed serverTimestamp write
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val socialRepo = SocialEconomyRepository(getApplication())
                val writeStartMs = System.currentTimeMillis()
                var wrote = socialRepo.updateProfileMediaAndPrivacy(online = true)
                if (wrote.isFailure) {
                    delay(1_200L)
                    wrote = socialRepo.updateProfileMediaAndPrivacy(online = true)
                }
                val roundTripMs = System.currentTimeMillis() - writeStartMs
                if (wrote.isSuccess && roundTripMs in 0L..10_000L) {
                    val fresh = repo.fetchUserProfileDirect(uid).getOrNull()
                    val serverMs = fresh?.updatedAt?.toDate()?.time ?: 0L
                    val nowAfter = System.currentTimeMillis()
                    if (serverMs > 0L) {
                        LiveRoomLifecycleEngine.calibrateServerClockOffset(serverMs, nowAfter)
                    }
                }
                val fetched = repo.fetchActiveLiveRoomsOnce(limit = 200L).getOrNull()
                if (fetched != null) {
                    _rawPublicLiveRooms.value = fetched
                }
                reprojectPublicRooms()
            }
        }
        sessionJobs += collectSafe("myHostRooms", repo.observeHostLiveRooms(uid)) { _myHostRooms.value = it }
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
        sessionJobs += collectSafe("squarePosts", repo.observePublicSquarePosts()) { _squarePosts.value = it }
        sessionJobs += collectSafe("conversations", repo.observeConversations(uid)) { _conversations.value = it }
        sessionJobs += collectSafe("blockedUsers", repo.observeBlockedUsers(uid)) { _blockedUsers.value = it }
        sessionJobs += collectSafe("notifications", repo.observeNotifications(uid)) { _notifications.value = it }
    }

    /** Lazy on-demand PK invitations, matchmaking queue & battle history listeners. */
    fun ensurePkInvitationsStarted() {
        if (pkStreamStarted) return
        pkStreamStarted = true
        sessionJobs += collectSafe("pkMatchQueue", pkRepo.observeMyQueueEntry(uid)) { entry ->
            if (entry != null && entry.status.equals("searching", ignoreCase = true)) {
                _activeRandomPkSearchId.value = entry.userId
            } else {
                _activeRandomPkSearchId.value = null
                randomPkPollJob?.cancel()
                randomPkPollJob = null
            }
        }
        var inviteBaselineSeeded = false
        sessionJobs += collectSafe("pkInvitations", pkRepo.observeMyPkInvitations(uid)) { invites ->
            _pkInvitations.value = invites
            if (!inviteBaselineSeeded) {
                invites.filter { it.status in setOf("rejected", "declined", "expired", "cancelled", "accepted") }
                    .forEach { notifiedInviteTerminalIds.add(it.id) }
                inviteBaselineSeeded = true
            } else {
                invites.forEach { inv ->
                    if (inv.fromUid == uid && inv.id !in notifiedInviteTerminalIds) {
                        when (inv.status.lowercase()) {
                            "rejected", "declined" -> {
                                notifiedInviteTerminalIds.add(inv.id)
                                notify("${inv.targetName.ifBlank { "Host" }} declined your PK invitation.")
                            }
                            "expired" -> {
                                notifiedInviteTerminalIds.add(inv.id)
                                notify("PK invitation to ${inv.targetName.ifBlank { "Host" }} expired.")
                            }
                            "accepted" -> {
                                notifiedInviteTerminalIds.add(inv.id)
                                notify("${inv.targetName.ifBlank { "Host" }} accepted! PK Battle starting...")
                            }
                        }
                    }
                }
            }
        }
        sessionJobs += collectSafe("pkBattleHistory", pkRepo.observeMyPkHistory(uid)) { history ->
            _pkBattleHistory.value = history
        }
    }

    /** Lazy on-demand Level & VIP streams — started when opening Level, VIP, Me, or Live screens. */
    fun ensureLevelVipStreamsStarted() {
        if (levelVipStreamsStarted) return
        levelVipStreamsStarted = true
        sessionJobs += collectSafe("levelConfig", levelVipRepo.observeLevelConfig()) { _levelConfig.value = it }
        sessionJobs += collectSafe("vipConfig", levelVipRepo.observeVipConfig()) { _vipConfig.value = it }
        sessionJobs += collectSafe("myVipMembership", levelVipRepo.observeMyVipMembership(uid)) { _myVipMembership.value = it }
        sessionJobs += collectSafe("vipHistory", levelVipRepo.observeMyVipHistory(uid)) { _vipHistory.value = it }
    }

    /** Lazy on-demand Wallet, Transaction History & Withdrawals streams. */
    fun ensureWalletStreamsStarted() {
        if (walletStreamsStarted) return
        walletStreamsStarted = true
        sessionJobs += collectSafe("userWallets", schemaInitializer.observeUserWallets(uid)) { _userWallets.value = it }
        sessionJobs += collectSafe("walletTx", repo.observeWalletTransactions(uid)) { _walletTransactions.value = it }
        sessionJobs += collectSafe("myWithdrawals", repo.observeWithdrawalRequests(uid, allForCeo = false)) { _myWithdrawals.value = it }
    }

    /** Lazy on-demand Inventory, Watch History & Blocked Users streams. */
    fun ensureSecondaryProfileStreamsStarted() {
        if (secondaryProfileStreamsStarted) return
        secondaryProfileStreamsStarted = true
        sessionJobs += collectSafe("inventory", repo.observeInventory(uid)) { _inventory.value = it }
        sessionJobs += collectSafe("watchHistory", repo.observeWatchHistory(uid)) { _watchHistory.value = it }
    }

    /** Lazy on-demand Live Events & Official Announcements streams. */
    fun ensureEventsAndAnnouncementsStarted() {
        if (eventsAnnouncementsStarted) return
        eventsAnnouncementsStarted = true
        sessionJobs += collectSafe("liveEvents", repo.observePublicLiveEvents()) { _liveEvents.value = it }
        sessionJobs += collectSafe("officialAnnouncements", officialAnnouncementRepo.observeActiveAnnouncements()) { _officialAnnouncements.value = it }
    }

    /** Lazy on-demand Agency & Host Application streams. */
    fun ensureAgencyStreamsStarted() {
        if (agencyStreamsStarted) return
        agencyStreamsStarted = true
        sessionJobs += collectSafe("myAgent", repo.observeMyAgentProfile(uid)) { _myAgentProfile.value = it }
        sessionJobs += collectSafe("approvedAgents", repo.observeApprovedAgents()) { _approvedAgents.value = it }
        sessionJobs += collectSafe("hostApps", repo.observeHostApplications(uid)) { _hostApplications.value = it }
    }

    /** Lazy on-demand Support Desk & Safety Report streams. */
    fun ensureSupportStreamsStarted() {
        if (supportStreamsStarted) return
        supportStreamsStarted = true
        sessionJobs += collectSafe("supportDraft", repo.observeSupportDraft(uid)) { _supportDraft.value = it }
        sessionJobs += collectSafe("myTickets", repo.observeMySupportTickets(uid)) { _mySupportTickets.value = it }
        if (!isCeo) {
            sessionJobs += collectSafe("reports", repo.observeSafetyReports(uid, allForCeo = false)) { _safetyReports.value = it }
        }
    }

    private val ceoControlJobs = mutableListOf<Job>()
    private var ceoControlStarted = false

    /** CEO Support Desk / Withdrawals / Reports are managed in the Web Admin Panel (admin-web). */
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
        resetLazyStreamFlags()
        publicRoomsJob?.cancel()
        publicRoomsJob = null
        publicRoomsSweeperJob?.cancel()
        publicRoomsSweeperJob = null
        pauseCeoControlStreams()
        roomDetailJob?.cancel(); roomDetailJob = null
        activePkBattleJob?.cancel(); activePkBattleJob = null
        activePkBattleObservedId = null
        randomPkPollJob?.cancel(); randomPkPollJob = null
        _activePkBattle.value = null
        _activeRandomPkSearchId.value = null
        _pkWinnerAnnouncement.value = null
        viewerPresenceJob?.cancel(); viewerPresenceJob = null
        activePublishRoomJob?.cancel(); activePublishRoomJob = null
        postCommentJob?.cancel(); postCommentJob = null
        dmJob?.cancel(); dmJob = null
        ticketMsgJob?.cancel(); ticketMsgJob = null
        seatHeartbeatJob?.cancel(); seatHeartbeatJob = null
        stopHostHeartbeatLoop()
        val hostedRoomOnExit = (activeObservedRoom ?: _minimizedLiveSession.value?.room)
            ?.takeIf { it.hostUid == uid && it.status.equals("live", ignoreCase = true) }
        val viewerRoomOnExit = activeJoinedRoomId
        activeJoinedRoomId = null
        if (hostedRoomOnExit != null) {
            endedRoomIds.add(hostedRoomOnExit.id)
        }
        activeObservedRoom = null
        _activeRoomSnapshot.value = null
        _activeRoomViewers.value = emptyList()
        reconnectCoordinator.markExplicitExit()
        _minimizedLiveSession.value = null
        if (hostedRoomOnExit != null || viewerRoomOnExit != null) {
            // Best-effort non-blocking backend cleanup if host or viewer signs out or closes app
            CoroutineScope(Dispatchers.IO).launch {
                if (viewerRoomOnExit != null) {
                    runCatching { repo.removeRoomViewerPresence(viewerRoomOnExit, uid) }
                    runCatching { repo.adjustRoomViewerCount(viewerRoomOnExit, -1) }
                }
                if (hostedRoomOnExit != null) {
                    runCatching {
                        if (hostedRoomOnExit.pkActive && !hostedRoomOnExit.pkBattleId.isNullOrBlank()) {
                            pkRepo.endPkBattle(hostedRoomOnExit.pkBattleId, reason = "host_disconnected")
                        }
                        pkRepo.cancelPkQueue()
                        seatLockRepo.cleanupAllRoomSeatsOnClose(hostedRoomOnExit.id)
                        repo.updateLiveRoomHostControls(hostedRoomOnExit.id, status = "ended", durationSeconds = hostedRoomOnExit.durationSeconds)
                        repo.cleanupOtherLiveRoomsForHost(uid, excludeRoomId = null)
                    }
                }
            }
        }
        runCatching { LiveSessionForegroundService.stop(getApplication()) }
        runCatching { com.example.ui.components.VoicePlaybackManager.stop() }
        runCatching { com.example.calling.CallRingtoneController.stopRinging() }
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

    /**
     * Self-healing real-time listener for all active Live & Party rooms across every user.
     * Automatically retries even after transient sign-in/auth propagation errors so discovery
     * never goes permanently silent on any device.
     */
    private fun startPublicRoomsObserver() {
        publicRoomsJob?.cancel()
        publicRoomsJob = viewModelScope.launch {
            repo.observePublicLiveRooms(limit = 200L)
                .retryWhen { cause, attempt ->
                    if (cause is CancellationException) throw cause
                    if (attempt < 20L) {
                        val backoffMs = (1_200L * (attempt + 1L)).coerceAtMost(10_000L)
                        Log.w(TAG, "publicRooms listener error (attempt ${attempt + 1}), retrying in ${backoffMs}ms: ${cause.message}")
                        delay(backoffMs)
                        true
                    } else {
                        false
                    }
                }
                .catch { cause ->
                    if (cause is CancellationException) throw cause
                    Log.w(TAG, "publicRooms listener paused cleanly: ${cause.message}")
                }
                .collect { rooms ->
                    _rawPublicLiveRooms.value = rooms
                    reprojectPublicRooms()
                }
        }
        publicRoomsSweeperJob?.cancel()
        publicRoomsSweeperJob = viewModelScope.launch {
            while (isActive) {
                delay(10_000L)
                reprojectPublicRooms()
            }
        }
    }

    private fun reprojectPublicRooms() {
        val nowMs = System.currentTimeMillis()
        val fresh = _rawPublicLiveRooms.value.filter { room ->
            room.id !in endedRoomIds &&
                LiveRoomLifecycleEngine.isRoomActiveAndFresh(room, nowMs)
        }
        _publicRooms.value = mergeWithOwnActiveLiveRoom(fresh)
    }

    private fun mergeWithOwnActiveLiveRoom(remoteRooms: List<LiveRoom>): List<LiveRoom> {
        val cleaned = remoteRooms.filter { it.id !in endedRoomIds }
        val ownActive = (activeObservedRoom ?: _minimizedLiveSession.value?.room)?.takeIf {
            it.hostUid == uid &&
                !it.privateRoom &&
                it.id !in endedRoomIds &&
                it.status.equals("live", ignoreCase = true) &&
                it.endedAtMillis <= 0L
        } ?: return cleaned
        return if (cleaned.any { it.id == ownActive.id }) cleaned else listOf(ownActive) + cleaned
    }

    /** Ensures live discovery listener is active and pulls a fresh server snapshot of active rooms. */
    fun refreshPublicLiveRooms() {
        if (publicRoomsJob == null || publicRoomsJob?.isActive != true) {
            startPublicRoomsObserver()
        }
        viewModelScope.launch {
            repo.fetchActiveLiveRoomsOnce(limit = 200L)
                .onSuccess { fetched ->
                    _rawPublicLiveRooms.value = fetched
                    reprojectPublicRooms()
                }
        }
    }

    /** Pulls a fresh server snapshot of Moments posts (excluding old legacy posts). */
    fun refreshSquarePosts() {
        viewModelScope.launch {
            repo.fetchFreshSquarePosts(limit = 250L)
                .onSuccess { fresh ->
                    _squarePosts.value = fresh
                    notify("Moments refreshed")
                }
        }
    }

    /** Server-first user profile & wallet refresh so coin/diamond balances update immediately across all screens. */
    fun refreshUserProfileAndWallet() {
        viewModelScope.launch {
            val latest = withTimeoutOrNull(8_000L) {
                repo.fetchUserProfileDirect(uid).getOrNull()
            }
            if (latest != null) {
                _userProfile.value = latest
            }
        }
    }

    fun notify(message: String) {
        _snackbar.tryEmit(message)
    }

    // --- PREFERENCES ---

    fun setDarkMode(enabled: Boolean) = viewModelScope.launch { prefsStore.setDarkMode(enabled) }
    fun setThemePreset(presetKey: String) = viewModelScope.launch {
        prefsStore.setThemePreset(presetKey)
        val label = com.example.ui.theme.LalaThemePreset.fromKey(presetKey).label
        notify("Theme updated to $label")
    }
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
        if (used >= 3) {
            notify("Daily limit exceeded: Room cover can be changed up to 3 times per day.")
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
                        notify("Room cover updated (${used + 1}/3 today)")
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

    fun uploadPartyBackgroundPhoto(uri: android.net.Uri, onUploaded: (String) -> Unit) {
        viewModelScope.launch {
            _coverUploadState.value = MediaUploadState.Preparing("Party Background")
            mediaRepo.uploadPickedImage(
                uri = uri,
                folder = MediaFolder.LIVE_ROOM_COVER,
                linkedCollection = "users",
                linkedDocId = uid,
                linkedField = "partyBgUri",
                onProgress = { progress ->
                    _coverUploadState.value = MediaUploadState.Uploading(progress, "Party Background")
                }
            ).onSuccess { uploaded ->
                val downloadUrl = uploaded.record.downloadUrl
                _coverUploadState.value = MediaUploadState.Success(
                    downloadUrl = downloadUrl,
                    label = "Party Background",
                    deduplicated = uploaded.deduplicated
                )
                notify("Party background applied!")
                onUploaded(downloadUrl)
            }.onFailure { err ->
                val msg = err.message ?: "Background upload failed"
                _coverUploadState.value = MediaUploadState.Error(msg, "Party Background")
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
        requireFaceVerification: Boolean = false,
        requireProfileAndCover: Boolean = false,
        onCreated: (LiveRoom) -> Unit
    ) {
        val profile = _userProfile.value ?: run {
            val authUser = FirebaseAuth.getInstance().currentUser
            val fallbackNumericId = (kotlin.math.abs(uid.hashCode()) % 8_999_999 + 1_000_000).toString()
            UserProfile(
                userId = uid,
                lalaId = fallbackNumericId,
                displayName = authUser?.displayName?.trim()?.takeIf { it.isNotBlank() }
                    ?: authUser?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                    ?: "Host",
                email = authUser?.email.orEmpty(),
                avatarUri = authUser?.photoUrl?.toString(),
                countryCode = "PK",
                countryName = "Pakistan"
            )
        }
        val readiness = GoLiveReadinessGate.evaluate(
            profile = profile,
            selectedCoverUri = coverUri,
            requireFaceVerification = requireFaceVerification,
            requireProfileAndCover = requireProfileAndCover,
            requireCoverPhoto = false
        )
        if (!readiness.canGoLive) {
            val msg = readiness.blockingMessage ?: "Complete required setup before going live."
            _liveStartError.value = msg
            notify(msg)
            return
        }
        if (_isStartingLive.value || !reconnectCoordinator.tryAcquireRoomLaunchLock()) {
            notify("Starting your live room...")
            return
        }
        _liveStartError.value = null
        ensurePkInvitationsStarted()
        ensureLevelVipStreamsStarted()
        val requestedType = if (roomType == "voice_party") "voice_party" else "video"
        // Resume existing active live room cleanly without creating duplicates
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
                val resumeSeats = if (refreshed.roomType == "voice_party" && refreshed.seatCount > 0) {
                    buildInitialPartySeats(refreshed, profile, System.currentTimeMillis())
                } else emptyList()
                observeRoomDetails(refreshed.id, initialSeats = resumeSeats)
                runCatching { joinZegoForRoom(refreshed, asHost = true) }
                runCatching { startHostHeartbeatLoop(refreshed) }
                viewModelScope.launch {
                    runCatching { repo.sendLiveRoomHeartbeat(refreshed.id, refreshed.durationSeconds) }
                    reconnectCoordinator.releaseRoomLaunchLock()
                }
                onCreated(refreshed)
                return
            }
        }

        // Cleanly close/leave any previous active or minimized room of a different type or hosted by someone else
        val previousActiveOrMini = _minimizedLiveSession.value?.room ?: activeObservedRoom
        if (previousActiveOrMini != null &&
            (forceNewRoom || previousActiveOrMini.hostUid != uid || previousActiveOrMini.roomType != requestedType)
        ) {
            cleanupPreviousRoomBeforeSwitch(previousActiveOrMini)
        }

        val nowMs = System.currentTimeMillis()
        val effectiveSeats = if (requestedType == "voice_party") seatCount.coerceIn(3, 25) else 0
        val resolvedCoverUri = (coverUri ?: profile.coverUri)?.take(248_000)?.takeIf { it.isNotBlank() }
        val resolvedTitle = title.trim().take(100).ifEmpty { "${profile.displayName.trim().ifBlank { "Lala Host" }}'s Stage" }
        val cleanLalaId = profile.lalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" }.take(24)
        val isVideoBroadcast = requestedType == "video" || (requestedType == "voice_party" && videoParty)
        val canonicalLiveType = if (isVideoBroadcast) "VIDEO" else "AUDIO"
        val hostDisplayName = profile.displayName.trim().ifBlank { "Lala Host" }.take(60)

        _isStartingLive.value = true
        _liveRoomSyncError.value = null
        pendingLiveSyncRetry = null
        activePublishRoomJob?.cancel()

        // PUBLISH-BEFORE-LIVE GATE:
        // 1. Initialize live room on backend in status="initializing" (NOT visible in discovery yet) + mint server Token04
        // 2. Connect ZEGOCLOUD and AWAIT ZegoPublisherState.PUBLISHING (camera+mic for VIDEO, mic-only for AUDIO)
        // 3. ONLY after real streaming starts: confirmLiveSessionPublished -> status="live", ONLINE, publish to discovery, notify followers!
        activePublishRoomJob = viewModelScope.launch {
            try {
                // Clean up seats of any prior live rooms before creating a new session
                _myHostRooms.value.filter { it.status.equals("live", ignoreCase = true) }.forEach { oldRoom ->
                    launch { runCatching { seatLockRepo.cleanupAllRoomSeatsOnClose(oldRoom.id) } }
                }

                val resolvedCountry = (profile.countryName ?: profile.countryCode).trim().ifBlank { "Global" }.take(32)
                val resolvedCategory = category.trim().ifBlank { "Chatting" }.take(40)
                val resolvedLanguage = language.trim().ifBlank { "English" }.take(40)
                val isVideoPartyFlag = requestedType == "voice_party" && videoParty

                val initResult = liveSessionRepo.startLiveSession(
                    title = resolvedTitle,
                    country = resolvedCountry,
                    category = resolvedCategory,
                    roomType = requestedType,
                    liveType = canonicalLiveType,
                    videoParty = isVideoPartyFlag,
                    seatCount = effectiveSeats,
                    coverUri = resolvedCoverUri.orEmpty(),
                    privateRoom = privateRoom,
                    roomPasswordHash = roomPassword?.trim()?.take(24).orEmpty()
                )

                val confirmedLiveRoom: LiveRoom = if (initResult.isSuccess) {
                    val init = initResult.getOrThrow()
                    if (init.roomId in endedRoomIds) {
                        runCatching { liveSessionRepo.endLiveSession(init.roomId, 0, "cancelled_during_init") }
                        _isStartingLive.value = false
                        reconnectCoordinator.releaseRoomLaunchLock()
                        return@launch
                    }

                    // Step 2: Connect ZEGOCLOUD with server-issued Token04 when configured
                    val confirmedStreamId = if (init.zegoToken != null || zegoManager.state.value.isConfigured) {
                        val publishResult = zegoManager.joinRoomAndAwaitPublish(
                            roomId = init.roomId,
                            uid = uid,
                            displayName = hostDisplayName,
                            isVideoRoom = isVideoBroadcast,
                            cameraEnabled = isVideoBroadcast,
                            useFrontCamera = true,
                            micMuted = false,
                            prefetchedToken = init.zegoToken
                        )
                        if (publishResult.isFailure) {
                            val pubErr = publishResult.exceptionOrNull()?.localizedMessage?.takeIf { it.isNotBlank() }
                                ?: "Streaming engine failed to start publishing."
                            Log.w(TAG, "ZEGOCLOUD publish check failed: $pubErr")
                            runCatching { zegoManager.leaveRoom() }
                            runCatching { liveSessionRepo.endLiveSession(init.roomId, 0, "publish_failed") }
                            _liveStartError.value = pubErr
                            _isStartingLive.value = false
                            reconnectCoordinator.releaseRoomLaunchLock()
                            notify(pubErr)
                            return@launch
                        }
                        publishResult.getOrNull()?.takeIf { it.isNotBlank() } ?: init.streamId
                    } else {
                        init.streamId
                    }

                    // Step 3: Promote session from "initializing" -> "live" atomically on server
                    val confirmResult = liveSessionRepo.confirmLiveSessionPublished(
                        roomId = init.roomId,
                        streamId = confirmedStreamId
                    )
                    if (confirmResult.isFailure) {
                        val confirmErr = confirmResult.exceptionOrNull()?.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "Could not publish live session to server."
                        runCatching { zegoManager.leaveRoom() }
                        runCatching { liveSessionRepo.endLiveSession(init.roomId, 0, "confirm_failed") }
                        _liveStartError.value = confirmErr
                        _isStartingLive.value = false
                        reconnectCoordinator.releaseRoomLaunchLock()
                        notify(confirmErr)
                        return@launch
                    }

                    val liveNowMs = System.currentTimeMillis()
                    LiveRoom(
                        id = init.roomId,
                        hostUid = uid,
                        hostName = hostDisplayName,
                        hostLalaId = cleanLalaId,
                        hostCountry = resolvedCountry,
                        title = resolvedTitle,
                        description = description,
                        category = resolvedCategory,
                        language = resolvedLanguage,
                        roomType = init.roomType,
                        liveType = init.liveType,
                        streamId = confirmedStreamId,
                        streamPublished = true,
                        seatCount = effectiveSeats,
                        privateRoom = privateRoom,
                        status = "live",
                        sessionId = LiveRoomLifecycleEngine.generateSessionId(uid),
                        lastHeartbeatMillis = liveNowMs,
                        endedAtMillis = 0L,
                        hostStreamingLevel = profile.streamingLevel.coerceIn(1, 25),
                        hostFrameId = profile.equippedFrameId?.take(64),
                        viewerCount = 0,
                        roomTheme = roomTheme,
                        roomPassword = roomPassword?.trim()?.take(24)?.takeIf { it.isNotEmpty() },
                        videoParty = init.videoParty,
                        coverUri = resolvedCoverUri,
                        coverMode = if (coverMode == "chill") "chill" else "professional",
                        allowAudienceGifts = allowAudienceGifts,
                        invisibleSpectators = invisibleSpectators,
                        micApprovalRequired = micApprovalRequired,
                        micRequestScope = micRequestScope,
                        roomIntro = roomIntro?.trim()?.take(300)?.takeIf { it.isNotEmpty() },
                        createdAt = com.google.firebase.Timestamp.now(),
                        updatedAt = com.google.firebase.Timestamp.now()
                    )
                } else {
                    // Fallback when Cloud Function `startLiveSession` is not deployed (e.g. NOT_FOUND / UNIMPLEMENTED / UNAVAILABLE):
                    // Register the real live room directly in Firestore so Video Live & Party Live always start cleanly
                    // and appear immediately to every active user, and disappear immediately when the host ends live.
                    val initErr = initResult.exceptionOrNull()
                    Log.w(TAG, "Cloud Function startLiveSession unavailable (${initErr?.message}); using direct Firestore live room creation")
                    val created = repo.createLiveRoom(
                        profile = profile,
                        title = resolvedTitle,
                        description = description,
                        category = resolvedCategory,
                        language = resolvedLanguage,
                        roomType = requestedType,
                        seatCount = effectiveSeats,
                        privateRoom = privateRoom,
                        coverUri = resolvedCoverUri,
                        coverMode = coverMode,
                        allowAudienceGifts = allowAudienceGifts,
                        invisibleSpectators = invisibleSpectators,
                        micApprovalRequired = micApprovalRequired,
                        micRequestScope = micRequestScope,
                        roomIntro = roomIntro,
                        roomPassword = roomPassword,
                        videoParty = isVideoPartyFlag,
                        roomTheme = roomTheme
                    ).getOrElse { fsErr ->
                        val errMsg = fsErr.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "Unable to start live session. Please check your connection."
                        _liveStartError.value = errMsg
                        _isStartingLive.value = false
                        reconnectCoordinator.releaseRoomLaunchLock()
                        notify(errMsg)
                        return@launch
                    }
                    // Connect ZEGOCLOUD audio/video streaming in background when configured
                    runCatching { joinZegoForRoom(created, asHost = true) }
                    created
                }

                val liveNowMs = System.currentTimeMillis()
                _minimizedLiveSession.value = null
                activeObservedRoom = confirmedLiveRoom
                _activeRoomSnapshot.value = confirmedLiveRoom
                reconnectCoordinator.markSessionActive(confirmedLiveRoom.id)
                upsertLocalActiveRoom(confirmedLiveRoom)

                val initialSeats = if (effectiveSeats > 0) {
                    buildInitialPartySeats(confirmedLiveRoom, profile, liveNowMs)
                } else {
                    emptyList()
                }
                observeRoomDetails(confirmedLiveRoom.id, initialSeats = initialSeats)

                // Initialize party seats / welcome message subcollections & clean prior host rooms in background
                launch(Dispatchers.IO) {
                    runCatching { repo.initializeLiveRoomSubcollections(confirmedLiveRoom, profile) }
                    runCatching { SocialEconomyRepository(getApplication()).updateProfileMediaAndPrivacy(online = true) }
                }

                runCatching {
                    LiveSessionForegroundService.startOrUpdate(
                        context = getApplication(),
                        roomTitle = confirmedLiveRoom.title,
                        hostName = confirmedLiveRoom.hostName,
                        isHost = true,
                        isParty = confirmedLiveRoom.roomType == "voice_party",
                        cameraOn = isVideoBroadcast,
                        micMuted = false
                    )
                }
                startHostHeartbeatLoop(confirmedLiveRoom)

                _isStartingLive.value = false
                reconnectCoordinator.releaseRoomLaunchLock()
                onCreated(confirmedLiveRoom)
            } catch (ce: CancellationException) {
                _isStartingLive.value = false
                reconnectCoordinator.releaseRoomLaunchLock()
                throw ce
            } catch (e: Exception) {
                val msg = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Failed to start live broadcast."
                _liveStartError.value = msg
                _isStartingLive.value = false
                reconnectCoordinator.releaseRoomLaunchLock()
                notify(msg)
            }
        }
    }

    private fun buildInitialPartySeats(
        room: LiveRoom,
        profile: UserProfile,
        nowMs: Long
    ): List<LiveRoomSeat> {
        val count = room.seatCount.coerceIn(3, 25)
        return (1..count).map { idx ->
            LiveRoomSeat(
                id = "seat_$idx",
                roomId = room.id,
                hostUid = room.hostUid,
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

    private fun upsertLocalActiveRoom(room: LiveRoom) {
        _myHostRooms.value = listOf(room) + _myHostRooms.value.filterNot { it.id == room.id || (it.hostUid == room.hostUid && it.status == "live") }
        if (!room.privateRoom) {
            _rawPublicLiveRooms.value = listOf(room) + _rawPublicLiveRooms.value.filterNot { it.id == room.id || (it.hostUid == room.hostUid && it.status == "live") }
            _publicRooms.value = listOf(room) + _publicRooms.value.filterNot { it.id == room.id || (it.hostUid == room.hostUid && it.status == "live") }
        }
    }

    @Volatile
    private var activeJoinedRoomId: String? = null
    @Volatile
    private var activeObservedRoom: LiveRoom? = null

    /**
     * Each host and their viewers remain continuously connected in their own ZegoCloud room (`room.id`)
     * with ZERO room disconnect/flicker when a PK battle begins or ends. During PK, the opponent host's
     * Zego stream is pulled cross-room via [ZegoExpressManager.startPkOpponentStream].
     */
    private fun resolveZegoRoomId(room: LiveRoom): String = room.id

    private fun syncPkRoomStateAndZego(prevRoom: LiveRoom?, roomDoc: LiveRoom) {
        val battleId = roomDoc.pkBattleId?.takeIf { it.isNotBlank() }
        if (roomDoc.status.equals("live", ignoreCase = true) &&
            roomDoc.pkActive &&
            !roomDoc.pkOpponentUid.isNullOrBlank()
        ) {
            val oppUid = roomDoc.pkOpponentUid
            val oppName = roomDoc.pkOpponentName?.ifBlank { "PK Opponent" } ?: "PK Opponent"
            val oppStreamId = roomDoc.pkOpponentStreamId?.takeIf { it.isNotBlank() }
                ?: roomDoc.pkOpponentRoomId?.takeIf { it.isNotBlank() }?.let { oppRoom ->
                    ZegoStreamNaming.streamIdFor(oppRoom, oppUid, isHost = true)
                }
            if (!oppStreamId.isNullOrBlank()) {
                zegoManager.startPkOpponentStream(
                    opponentStreamId = oppStreamId,
                    opponentUid = oppUid,
                    opponentName = oppName
                )
            }
            if (roomDoc.hostUid == uid && _activeRandomPkSearchId.value != null) {
                _activeRandomPkSearchId.value = null
                randomPkPollJob?.cancel()
                randomPkPollJob = null
            }
            if (battleId != null && battleId != activePkBattleObservedId) {
                observeActivePkBattleDoc(battleId, roomDoc.hostUid)
            }
        } else {
            zegoManager.stopPkOpponentStream()
            // Detect authoritative PK completion (timer ended, manual end, or opponent disconnected)
            if (prevRoom?.pkActive == true && !roomDoc.pkActive) {
                val finishedBattleId = prevRoom.pkBattleId?.takeIf { it.isNotBlank() }
                    ?: _activePkBattle.value?.battleId
                    ?: "pk_${roomDoc.id}_${roomDoc.pkEndedAtMillis}"
                val battleDoc = _activePkBattle.value?.takeIf { it.battleId == finishedBattleId }
                val winnerUid = roomDoc.pkWinnerUid?.takeIf { it.isNotBlank() }
                    ?: battleDoc?.winnerId?.takeIf { it.isNotBlank() }
                    ?: when {
                        roomDoc.pkScoreHost > roomDoc.pkScoreOpponent -> roomDoc.hostUid
                        roomDoc.pkScoreOpponent > roomDoc.pkScoreHost -> prevRoom.pkOpponentUid.orEmpty()
                        else -> "draw"
                    }
                val oppName = prevRoom.pkOpponentName?.ifBlank { "Opponent" } ?: "Opponent"
                val outcome = when {
                    winnerUid.equals("draw", ignoreCase = true) -> PkResultType.DRAW
                    winnerUid == roomDoc.hostUid -> PkResultType.WIN
                    else -> PkResultType.LOSE
                }
                val winnerName = when (outcome) {
                    PkResultType.DRAW -> "Draw"
                    PkResultType.WIN -> roomDoc.hostName.ifBlank { "Host" }
                    PkResultType.LOSE -> oppName
                }
                _pkWinnerAnnouncement.value = PkBattleResultAnnouncement(
                    battleId = finishedBattleId,
                    myScore = battleDoc?.scoreForHost(roomDoc.hostUid) ?: roomDoc.pkScoreHost,
                    opponentScore = battleDoc?.opponentScoreForHost(roomDoc.hostUid) ?: roomDoc.pkScoreOpponent,
                    opponentName = oppName,
                    winnerId = winnerUid,
                    winnerName = winnerName,
                    outcome = outcome,
                    endReason = battleDoc?.endReason ?: "completed"
                )
            }
            if (!roomDoc.pkActive && battleId == null && activePkBattleObservedId != null) {
                activePkBattleJob?.cancel()
                activePkBattleJob = null
                activePkBattleObservedId = null
                _activePkBattle.value = null
            }
        }
    }

    private fun observeActivePkBattleDoc(battleId: String, roomHostUid: String) {
        activePkBattleJob?.cancel()
        activePkBattleObservedId = battleId
        activePkBattleJob = viewModelScope.launch {
            try {
                pkRepo.observePkBattle(battleId).collect { doc ->
                    _activePkBattle.value = doc
                    if (doc != null && doc.active) {
                        val oppUid = doc.opponentUidForHost(roomHostUid)
                        val oppStreamId = doc.opponentStreamIdForHost(roomHostUid)
                        val oppName = doc.opponentNameForHost(roomHostUid).ifBlank { "PK Opponent" }
                        if (oppUid.isNotBlank() && oppStreamId.isNotBlank()) {
                            zegoManager.startPkOpponentStream(
                                opponentStreamId = oppStreamId,
                                opponentUid = oppUid,
                                opponentName = oppName
                            )
                        }
                    } else if (doc != null && doc.status.equals("ended", ignoreCase = true)) {
                        zegoManager.stopPkOpponentStream()
                        val myScore = doc.scoreForHost(roomHostUid)
                        val oppScore = doc.opponentScoreForHost(roomHostUid)
                        val oppName = doc.opponentNameForHost(roomHostUid).ifBlank { "Opponent" }
                        val winnerUid = doc.winnerId?.takeIf { it.isNotBlank() } ?: "draw"
                        val outcome = when {
                            winnerUid.equals("draw", ignoreCase = true) -> PkResultType.DRAW
                            winnerUid == roomHostUid -> PkResultType.WIN
                            else -> PkResultType.LOSE
                        }
                        if (_pkWinnerAnnouncement.value?.battleId != doc.battleId) {
                            _pkWinnerAnnouncement.value = PkBattleResultAnnouncement(
                                battleId = doc.battleId,
                                myScore = myScore,
                                opponentScore = oppScore,
                                opponentName = oppName,
                                winnerId = winnerUid,
                                winnerName = doc.winnerName?.ifBlank { null } ?: if (outcome == PkResultType.DRAW) "Draw" else oppName,
                                outcome = outcome,
                                endReason = doc.endReason ?: "completed"
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}
        }
    }

    private fun joinZegoForRoom(room: LiveRoom, asHost: Boolean) {
        val displayName = _userProfile.value?.displayName ?: "Creator"
        val isVideoRoom = LiveRoomLifecycleEngine.isVideoRoom(room)
        val role = if (asHost) ZegoStreamRole.HOST else ZegoStreamRole.AUDIENCE
        val targetZegoRoomId = resolveZegoRoomId(room)
        val expectedHostStreamId = room.streamId.takeIf { it.isNotBlank() }
            ?: ZegoStreamNaming.streamIdFor(targetZegoRoomId, room.hostUid, isHost = true)

        if (!asHost) {
            // Audience join: fetch server-validated viewer presence + read-only Token04 (canPublish=false)
            viewModelScope.launch {
                val joinRes = liveSessionRepo.joinLiveSession(room.id).getOrNull()
                if (activeObservedRoom?.id != room.id && _activeRoomSnapshot.value?.id != room.id) {
                    return@launch
                }
                val resolvedHostSid = joinRes?.streamId?.takeIf { it.isNotBlank() } ?: expectedHostStreamId
                zegoManager.joinRoom(
                    roomId = targetZegoRoomId,
                    uid = uid,
                    displayName = displayName,
                    role = ZegoStreamRole.AUDIENCE,
                    isVideoRoom = isVideoRoom,
                    cameraEnabled = false,
                    useFrontCamera = true,
                    micMuted = true,
                    prefetchedToken = joinRes?.zegoToken,
                    expectedHostStreamId = resolvedHostSid
                )
            }
            return
        }

        zegoManager.joinRoom(
            roomId = targetZegoRoomId,
            uid = uid,
            displayName = displayName,
            role = role,
            isVideoRoom = isVideoRoom,
            cameraEnabled = isVideoRoom,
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

    private fun normalizeZegoCallRoomId(callId: String): String {
        val sanitized = ZegoStreamNaming.sanitizeToken(callId, 32)
        return if (sanitized.startsWith("call_")) sanitized else "call_$sanitized"
    }

    /** Joins a dedicated ZEGOCLOUD RTC room for a 1-on-1 voice or video call. */
    fun joinZegoForCall(
        callId: String,
        isVideoCall: Boolean,
        cameraEnabled: Boolean,
        micMuted: Boolean
    ) {
        val displayName = _userProfile.value?.displayName ?: "Caller"
        val callRoomId = normalizeZegoCallRoomId(callId)
        zegoManager.joinRoom(
            roomId = callRoomId,
            uid = uid,
            displayName = displayName,
            role = ZegoStreamRole.HOST,
            isVideoRoom = isVideoCall,
            cameraEnabled = isVideoCall && cameraEnabled,
            useFrontCamera = true,
            micMuted = micMuted
        )
    }

    /** Leaves the dedicated 1-on-1 ZEGOCLOUD call room without disturbing unrelated live rooms. */
    fun leaveZegoCall(callId: String) {
        val callRoomId = normalizeZegoCallRoomId(callId)
        if (zegoManager.state.value.activeRoomId == callRoomId) {
            zegoManager.leaveRoom()
        }
    }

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
        zegoManager.restartMediaCaptureAfterPermission()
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
        if (online) {
            refreshPublicLiveRooms()
            refreshUserProfileAndWallet()
        }
        val activeRoom = activeObservedRoom ?: _minimizedLiveSession.value?.room
        if (online && activeRoom != null) {
            viewModelScope.launch {
                if (activeRoom.hostUid == uid && activeRoom.id !in endedRoomIds) {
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
                (zState.connectionState == ZegoConnectionState.ERROR ||
                    zState.connectionState == ZegoConnectionState.DISCONNECTED ||
                    zState.connectionState == ZegoConnectionState.RECONNECTING)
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
        viewModelScope.launch {
            repo.refreshFirestoreNetworkConnection()
            if (_userProfile.value == null) {
                withTimeoutOrNull(8_000L) { repo.ensureUserProfile(CURRENT_POLICY_VERSION) }
                    ?.onSuccess { if (_userProfile.value == null) _userProfile.value = it }
            }
        }
        refreshPublicLiveRooms()
        refreshUserProfileAndWallet()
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
            var tickCount = 0
            while (isActive) {
                delay(LiveRoomLifecycleEngine.ACTIVE_HEARTBEAT_LOOP_SECONDS * 1000L)
                if (room.id in endedRoomIds) break
                val liveSnap = _activeRoomSnapshot.value?.takeIf { it.id == room.id }
                if (liveSnap != null && (!liveSnap.status.equals("live", ignoreCase = true) || liveSnap.endedAtMillis > 0L)) {
                    break
                }
                tickCount++
                val elapsed = ((System.currentTimeMillis() - activeHostSessionStartMillis) / 1000L).toInt().coerceAtLeast(1)
                val activeSeatedGuests = _activeRoomSeats.value.count { !it.occupantUid.isNullOrBlank() && it.occupantUid != room.hostUid }
                val exactActiveViewers = maxOf(_activeRoomViewers.value.size, activeSeatedGuests)
                if (exactActiveViewers > activeHostPeakViewers) {
                    activeHostPeakViewers = exactActiveViewers
                }
                val isPublishingNow = zegoManager.state.value.isPublishing
                val serverHb = liveSessionRepo.sendHeartbeat(
                    roomId = room.id,
                    durationSeconds = elapsed,
                    streamPublished = isPublishingNow
                )
                if (serverHb.isSuccess) {
                    activeHostVerifiedHeartbeats++
                } else {
                    val hbResult = repo.sendLiveRoomHeartbeat(
                        roomId = room.id,
                        durationSeconds = elapsed,
                        viewerCount = exactActiveViewers
                    )
                    if (hbResult.isSuccess) {
                        activeHostVerifiedHeartbeats++
                    } else if (room.id !in endedRoomIds) {
                        delay(3_000L)
                        repo.sendLiveRoomHeartbeat(room.id, elapsed + 3, viewerCount = exactActiveViewers)
                            .onSuccess { activeHostVerifiedHeartbeats++ }
                    }
                }
                if (tickCount % 3 == 0) {
                    launch(Dispatchers.IO) {
                        runCatching { SocialEconomyRepository(getApplication()).updateProfileMediaAndPrivacy(online = true) }
                    }
                }
            }
        }
    }

    private fun stopHostHeartbeatLoop() {
        hostHeartbeatJob?.cancel()
        hostHeartbeatJob = null
    }

    /**
     * Cleanly tears down a previous active or minimized room before switching to a different room
     * so previous room audio, music, host heartbeat, camera/mic, and seat locks NEVER bleed over.
     */
    private fun cleanupPreviousRoomBeforeSwitch(prevRoom: LiveRoom) {
        val prevId = prevRoom.id
        _minimizedLiveSession.value = null
        stopHostHeartbeatLoop()
        musicController.stopAndHide(clearQueue = true)
        zegoManager.leaveRoom()

        if (prevRoom.hostUid == uid) {
            endedRoomIds.add(prevId)
            activePublishRoomJob?.cancel()
            activePublishRoomJob = null
            _rawPublicLiveRooms.value = _rawPublicLiveRooms.value.filterNot { it.id == prevId || it.hostUid == uid }
            _publicRooms.value = _publicRooms.value.filterNot { it.id == prevId || it.hostUid == uid }
            val endMs = System.currentTimeMillis()
            _myHostRooms.value = _myHostRooms.value.map {
                if (it.id == prevId || (it.hostUid == uid && it.status.equals("live", ignoreCase = true))) {
                    it.copy(status = "ended", endedAtMillis = endMs)
                } else it
            }
            val hostProfile = _userProfile.value
            viewModelScope.launch(kotlinx.coroutines.NonCancellable) {
                runCatching { seatLockRepo.cleanupAllRoomSeatsOnClose(prevId) }
                if (hostProfile != null) {
                    runCatching { repo.endLiveRoomWithBroadcast(prevId, hostProfile, prevRoom.durationSeconds) }
                } else {
                    runCatching { repo.updateLiveRoomHostControls(prevId, status = "ended", durationSeconds = prevRoom.durationSeconds) }
                }
                runCatching { repo.cleanupOtherLiveRoomsForHost(uid, excludeRoomId = null) }
            }
        } else {
            viewerPresenceJob?.cancel()
            viewerPresenceJob = null
            val myLock = _activeSeatLock.value
            if (myLock != null && myLock.roomId == prevId) {
                viewModelScope.launch(kotlinx.coroutines.NonCancellable) {
                    runCatching { seatLockRepo.releaseSeatAtomic(prevId, myLock.seatId) }
                }
            }
            if (activeJoinedRoomId == prevId) {
                activeJoinedRoomId = null
                viewModelScope.launch(kotlinx.coroutines.NonCancellable) {
                    runCatching { repo.removeRoomViewerPresence(prevId, uid) }
                    runCatching { repo.adjustRoomViewerCount(prevId, -1) }
                }
            }
        }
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

    // --- PHASE 6: ROOM OWNER, ADMIN, MODERATOR PERMISSIONS & TIMED/LIFETIME BANS ---

    fun resolveRoomRole(room: LiveRoom, targetUid: String = uid): RoomRole =
        RoomPermissionEngine.resolveRole(room, targetUid, _activeRoomRoles.value)

    fun resolveRoomPermissions(room: LiveRoom, targetUid: String = uid): RoomAdminPermissions =
        RoomPermissionEngine.resolvePermissions(room, targetUid, _activeRoomRoles.value)

    fun assignOrUpdateRoomRole(
        room: LiveRoom,
        targetUid: String,
        targetName: String,
        targetAvatarUri: String?,
        role: RoomRole,
        permissions: RoomAdminPermissions
    ) {
        val actorRole = resolveRoomRole(room)
        val actorPerms = resolveRoomPermissions(room)
        val required = if (role == RoomRole.ADMIN) RoomPermissionAction.ASSIGN_ADMINS else RoomPermissionAction.ASSIGN_MODERATORS
        if (!RoomPermissionEngine.canPerform(required, actorRole, actorPerms, null, isCeo)) {
            notify("Only the Room Owner can assign room staff roles.")
            return
        }
        viewModelScope.launch {
            roomModerationRepo.assignOrUpdateRole(room, targetUid, targetName, targetAvatarUri, role, permissions)
                .onSuccess { notify("${role.label} permissions saved for $targetName") }
                .onFailure { notify(it.localizedMessage ?: "Could not update room role") }
        }
    }

    fun removeRoomRole(room: LiveRoom, targetUid: String, targetName: String) {
        val actorRole = resolveRoomRole(room)
        val actorPerms = resolveRoomPermissions(room)
        if (!RoomPermissionEngine.canPerform(RoomPermissionAction.REMOVE_ADMINS, actorRole, actorPerms, null, isCeo)) {
            notify("Only the Room Owner can remove room staff.")
            return
        }
        viewModelScope.launch {
            roomModerationRepo.removeRole(room, targetUid)
                .onSuccess { notify("Removed room staff role from $targetName") }
                .onFailure { notify(it.localizedMessage ?: "Could not remove room role") }
        }
    }

    fun banUserInRoom(
        room: LiveRoom,
        targetUid: String,
        targetName: String,
        duration: RoomBanDuration,
        reason: String = ""
    ) {
        val actorRole = resolveRoomRole(room)
        val actorPerms = resolveRoomPermissions(room)
        val targetRole = resolveRoomRole(room, targetUid)
        val actorName = _userProfile.value?.displayName?.ifBlank { actorRole.label } ?: actorRole.label
        viewModelScope.launch {
            roomModerationRepo.banUserInRoom(
                room = room,
                actorName = actorName,
                actorRole = actorRole,
                actorPermissions = actorPerms,
                targetUid = targetUid,
                targetName = targetName,
                targetRole = targetRole,
                duration = duration,
                reason = reason,
                isPlatformCeo = isCeo
            ).onSuccess {
                val durLabel = if (duration.lifetime) "permanently (Lifetime)" else "for ${duration.label}"
                notify("Banned $targetName $durLabel")
            }.onFailure {
                notify(it.localizedMessage ?: "Could not ban user")
            }
        }
    }

    fun unbanUserInRoom(room: LiveRoom, ban: RoomBanRecord) {
        val actorRole = resolveRoomRole(room)
        val actorPerms = resolveRoomPermissions(room)
        viewModelScope.launch {
            roomModerationRepo.unbanUserInRoom(room, actorRole, actorPerms, ban, isPlatformCeo = isCeo)
                .onSuccess { notify("Removed room ban for ${ban.targetName.ifBlank { "user" }}") }
                .onFailure { notify(it.localizedMessage ?: "Could not remove ban") }
        }
    }

    fun clearRoomChat(room: LiveRoom) {
        val actorRole = resolveRoomRole(room)
        val actorPerms = resolveRoomPermissions(room)
        val actorName = _userProfile.value?.displayName?.ifBlank { actorRole.label } ?: actorRole.label
        viewModelScope.launch {
            roomModerationRepo.clearRoomChat(room, actorName, actorRole, actorPerms, isPlatformCeo = isCeo)
                .onSuccess { notify("Room chat cleared") }
                .onFailure { notify(it.localizedMessage ?: "Could not clear room chat") }
        }
    }

    private val vipPrefs by lazy {
        getApplication<Application>().getSharedPreferences("lala_vip_prefs", android.content.Context.MODE_PRIVATE)
    }

    private val _vipStealthEntry = MutableStateFlow(false)
    val vipStealthEntry: StateFlow<Boolean> = _vipStealthEntry.asStateFlow()

    fun refreshVipStealthPref() {
        _vipStealthEntry.value = vipPrefs.getBoolean("vip_stealth_entry_$uid", false)
    }

    fun setVipStealthEntry(enabled: Boolean) {
        val currentVip = _userProfile.value?.vipTier ?: 0
        if (enabled && !VipEngine.supportsStealthEntry(currentVip) && !isCeo) {
            notify("Stealth / Hidden Room Entry requires VIP 9 or VIP 10.")
            return
        }
        vipPrefs.edit().putBoolean("vip_stealth_entry_$uid", enabled).apply()
        _vipStealthEntry.value = enabled
        notify(if (enabled) "VIP Stealth Mode enabled — you will enter live rooms invisibly" else "VIP Stealth Mode disabled")
    }

    fun kickUserFromRoom(room: LiveRoom, targetUid: String, targetName: String) {
        val actorRole = resolveRoomRole(room)
        val actorPerms = resolveRoomPermissions(room)
        val targetRole = resolveRoomRole(room, targetUid)
        if (!RoomPermissionEngine.canPerform(RoomPermissionAction.KICK_USER, actorRole, actorPerms, targetRole, isCeo)) {
            notify("You do not have permission to kick this user.")
            return
        }
        viewModelScope.launch {
            if (!isCeo) {
                val targetVipTier = runCatching {
                    SocialEconomyRepository(getApplication()).fetchPublicProfileByUid(targetUid).getOrNull()?.vipTier ?: 0
                }.getOrDefault(0)
                if (VipEngine.hasAntiKickImmunity(targetVipTier)) {
                    notify("VIP 10 Anti-Kick Immunity: Sovereign VIP 10 members cannot be kicked.")
                    return@launch
                }
            }
            repo.kickUserFromRoom(room.id, targetUid, targetName)
                .onSuccess { notify("Kicked $targetName out of the live room") }
                .onFailure { notify(it.localizedMessage ?: "Could not kick user") }
        }
    }

    fun unkickUserFromRoom(room: LiveRoom, targetUid: String) {
        val actorRole = resolveRoomRole(room)
        val actorPerms = resolveRoomPermissions(room)
        if (!RoomPermissionEngine.canPerform(RoomPermissionAction.UNBAN_TEMP_USER, actorRole, actorPerms, null, isCeo)) return
        viewModelScope.launch {
            repo.unkickUserFromRoom(room.id, targetUid)
                .onSuccess { notify("User can now rejoin this room") }
                .onFailure { notify(it.localizedMessage ?: "Could not unkick user") }
        }
    }

    fun muteUserInRoom(roomId: String, targetUid: String, targetName: String, mute: Boolean) {
        val room = _activeRoomSnapshot.value?.takeIf { it.id == roomId }
            ?: _publicRooms.value.firstOrNull { it.id == roomId }
            ?: activeObservedRoom
        if (room != null) {
            val actorRole = resolveRoomRole(room)
            val actorPerms = resolveRoomPermissions(room)
            val targetRole = resolveRoomRole(room, targetUid)
            if (!RoomPermissionEngine.canPerform(RoomPermissionAction.MUTE_OR_UNMUTE_USERS, actorRole, actorPerms, targetRole, isCeo)) {
                notify("You do not have permission to mute or unmute this user.")
                return
            }
        }
        viewModelScope.launch {
            repo.muteUserInRoom(roomId, targetUid, mute)
                .onSuccess { notify(if (mute) "Muted $targetName in room chat" else "Unmuted $targetName") }
                .onFailure { notify(it.localizedMessage ?: "Could not update mute state") }
        }
    }

    fun deleteRoomMessage(roomId: String, messageId: String) {
        val room = _activeRoomSnapshot.value?.takeIf { it.id == roomId }
            ?: _publicRooms.value.firstOrNull { it.id == roomId }
            ?: activeObservedRoom
        if (room != null) {
            val actorRole = resolveRoomRole(room)
            val actorPerms = resolveRoomPermissions(room)
            if (!RoomPermissionEngine.canPerform(RoomPermissionAction.DELETE_CHAT_MESSAGE, actorRole, actorPerms, null, isCeo)) {
                notify("You do not have permission to moderate room chat.")
                return
            }
        }
        viewModelScope.launch {
            repo.deleteRoomMessage(roomId, messageId)
                .onSuccess { notify("Message removed") }
                .onFailure { notify(it.localizedMessage ?: "Could not delete message") }
        }
    }

    fun updateRoomAnnouncement(roomId: String, announcement: String) {
        val room = _activeRoomSnapshot.value?.takeIf { it.id == roomId }
            ?: _publicRooms.value.firstOrNull { it.id == roomId }
            ?: activeObservedRoom
        if (room != null) {
            val actorRole = resolveRoomRole(room)
            val actorPerms = resolveRoomPermissions(room)
            if (!RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_ANNOUNCEMENTS, actorRole, actorPerms, null, isCeo)) {
                notify("You do not have permission to manage room announcements.")
                return
            }
        }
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

    private fun resolveEffectiveProfile(): UserProfile? {
        _userProfile.value?.let { return it }
        val authUser = FirebaseAuth.getInstance().currentUser ?: return null
        val fallbackName = authUser.displayName?.takeIf { it.isNotBlank() }
            ?: authUser.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "Creator"
        return UserProfile(
            userId = authUser.uid,
            displayName = fallbackName,
            avatarUri = authUser.photoUrl?.toString(),
            userLevel = 1,
            vipTier = 0
        )
    }

    /**
     * Checks backend room ban status (auto-cleaning expired temporary bans) before allowing room entry.
     * Banned users are blocked with remaining time or lifetime notice; Owner & CEO always enter.
     */
    fun enterLiveRoomChecked(room: LiveRoom, onAllowed: () -> Unit) {
        if (room.hostUid == uid || isCeo) {
            enterLiveRoom(room)
            onAllowed()
            return
        }
        if (uid in room.kickedUids) {
            notify("You were removed from this live room.")
            return
        }
        viewModelScope.launch {
            val activeBan = roomModerationRepo.checkAndCleanActiveBan(room.id, uid).getOrNull()
            if (activeBan != null && activeBan.isActiveAt(System.currentTimeMillis())) {
                notify(RoomPermissionEngine.formatBanNotice(activeBan))
                return@launch
            }
            enterLiveRoom(room)
            onAllowed()
        }
    }

    fun enterLiveRoom(room: LiveRoom) {
        // Restoring the exact minimized room preserves viewer count, seat, & Zego RTC without duplicate joins
        val minimized = _minimizedLiveSession.value
        if (minimized != null && minimized.room.id == room.id) {
            activeObservedRoom = room
            _activeRoomSnapshot.value = room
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

        // Switching from a DIFFERENT active or minimized room -> guarantee 100% previous audio & seat teardown first
        val previousRoom = minimized?.room ?: activeObservedRoom
        if (previousRoom != null && previousRoom.id != room.id) {
            cleanupPreviousRoomBeforeSwitch(previousRoom)
        } else if (activeJoinedRoomId != null && activeJoinedRoomId != room.id) {
            val prev = activeJoinedRoomId
            activeJoinedRoomId = null
            zegoManager.leaveRoom()
            if (prev != null) viewModelScope.launch { repo.adjustRoomViewerCount(prev, -1) }
        }

        activeObservedRoom = room
        _activeRoomSnapshot.value = room
        observeRoomDetails(room.id)
        reconnectCoordinator.markSessionActive(room.id)
        runCatching { joinZegoForRoom(room, asHost = room.hostUid == uid) }
        runCatching {
            LiveSessionForegroundService.startOrUpdate(
                context = getApplication(),
                roomTitle = room.title,
                hostName = room.hostName,
                isHost = room.hostUid == uid,
                isParty = room.roomType == "voice_party",
                cameraOn = room.hostUid == uid && (room.roomType == "video" || room.videoParty),
                micMuted = false
            )
        }
        if (room.hostUid == uid) {
            startHostHeartbeatLoop(room)
        }
        if (preferences.value.watchHistoryEnabled) {
            viewModelScope.launch { repo.recordWatchHistory(room) }
        }
        if (room.hostUid != uid) {
            activeJoinedRoomId = room.id
            val effectiveProfile = resolveEffectiveProfile()
            val isStealthVip = (effectiveProfile != null &&
                VipEngine.supportsStealthEntry(effectiveProfile.vipTier) &&
                vipPrefs.getBoolean("vip_stealth_entry_$uid", false))
            if (!isStealthVip) {
                startViewerPresenceLoop(room.id)
            }
            viewModelScope.launch {
                if (!isStealthVip) {
                    repo.adjustRoomViewerCount(room.id, +1)
                }
                val profile = effectiveProfile ?: resolveEffectiveProfile()
                if (profile != null && !room.invisibleSpectators && !isStealthVip) {
                    val entryId = profile.equippedEntryEffectId?.takeIf { it.isNotBlank() }
                        ?: if (profile.vipTier > 0) VipEngine.entryEffectIdForTier(profile.vipTier) else null
                    repo.sendRoomMessage(
                        roomId = room.id,
                        profile = profile,
                        text = "Entered the live stage",
                        type = "join",
                        isModerator = uid in room.moderatorUids,
                        entryEffectId = entryId
                    )
                }
            }
        }
    }

    private fun startViewerPresenceLoop(roomId: String) {
        viewerPresenceJob?.cancel()
        val joinedAt = System.currentTimeMillis()
        viewerPresenceJob = viewModelScope.launch {
            val profile = resolveEffectiveProfile()
            if (profile != null) {
                runCatching { repo.upsertRoomViewerPresence(roomId, profile, joinedAtMillis = joinedAt) }
            }
            while (isActive && activeJoinedRoomId == roomId) {
                delay(20_000L)
                if (activeJoinedRoomId != roomId) break
                val latestProfile = resolveEffectiveProfile()
                if (latestProfile != null) {
                    runCatching { repo.upsertRoomViewerPresence(roomId, latestProfile, joinedAtMillis = joinedAt) }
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

    fun observeRoomDetails(roomId: String, initialSeats: List<LiveRoomSeat> = emptyList()) {
        ensurePkInvitationsStarted()
        ensureLevelVipStreamsStarted()
        roomDetailJob?.cancel()
        _activeRoomMessages.value = emptyList()
        _activeRoomSeats.value = initialSeats
        _activeRoomViewers.value = emptyList()
        _roomSeatInvitations.value = emptyList()
        if (_activeRoomSnapshot.value?.id != roomId) {
            _activeRoomSnapshot.value = activeObservedRoom?.takeIf { it.id == roomId }
        }
        roomDetailJob = viewModelScope.launch {
            launch {
                var previousMicRequestSet: Set<String>? = null
                try {
                    repo.observeSingleLiveRoom(roomId).collect { roomDoc ->
                        if (roomDoc != null) {
                            val prevSnap = _activeRoomSnapshot.value
                            _activeRoomSnapshot.value = roomDoc
                            if (activeObservedRoom?.id == roomDoc.id) {
                                activeObservedRoom = roomDoc
                            }
                            // Sync cross-room ZegoCloud opponent PK video/audio stream + authoritative battle doc
                            syncPkRoomStateAndZego(prevSnap, roomDoc)
                            // Notify room owner in real time when a viewer submits a new mic/call join request
                            val currentRequests = roomDoc.micRequests.toSet()
                            val prev = previousMicRequestSet
                            if (prev != null && roomDoc.hostUid == uid) {
                                val newlyAdded = currentRequests - prev
                                newlyAdded.lastOrNull()?.let { req ->
                                    val applicantName = req.substringAfter(":", req).ifBlank { "A viewer" }
                                    val callKind = if (roomDoc.roomType.equals("video", ignoreCase = true)) "video call" else "mic seat"
                                    notify("$applicantName requested to join your $callKind")
                                }
                            }
                            previousMicRequestSet = currentRequests

                            if (!roomDoc.status.equals("live", ignoreCase = true) || roomDoc.endedAtMillis > 0L) {
                                // Room was permanently closed (by host or admin moderation) — remove from local feed immediately
                                _publicRooms.value = _publicRooms.value.filterNot { it.id == roomDoc.id }
                                if (roomDoc.hostUid == uid) {
                                    stopHostHeartbeatLoop()
                                    musicController.stopAndHide(clearQueue = true)
                                    zegoManager.leaveRoom()
                                    LiveSessionForegroundService.stop(getApplication())
                                }
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    val fs = generateSequence<Throwable>(e) { it.cause }.firstOrNull { it is FirebaseFirestoreException }
                    if (fs == null) throw e
                } catch (_: Exception) {}
            }
            launch {
                val seenJoinMessageIds = mutableSetOf<String>()
                var joinFeedInitialized = false
                try {
                    repo.observeRoomMessages(roomId).collect { messages ->
                        _activeRoomMessages.value = messages
                        val joinMessages = messages.filter { it.type == "join" }
                        if (!joinFeedInitialized) {
                            joinMessages.forEach { seenJoinMessageIds.add(it.id) }
                            joinFeedInitialized = true
                        } else {
                            val currentRoom = _activeRoomSnapshot.value ?: activeObservedRoom
                            val isOwner = currentRoom?.hostUid == uid
                            joinMessages.forEach { msg ->
                                if (seenJoinMessageIds.add(msg.id) && isOwner && msg.senderUid != uid) {
                                    val viewerName = msg.senderName.ifBlank { "A viewer" }
                                    notify("$viewerName entered your room")
                                }
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    val fs = generateSequence<Throwable>(e) { it.cause }.firstOrNull { it is FirebaseFirestoreException }
                    if (fs == null) throw e
                } catch (_: Exception) {}
            }
            launch {
                try {
                    repo.observeRoomSeats(roomId).collect { seats ->
                        // Never blank out pre-populated host Party seats while background seat batch is still committing
                        if (seats.isNotEmpty() || initialSeats.isEmpty()) {
                            _activeRoomSeats.value = seats
                        }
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
            launch {
                var lastSyncedViewerCount = -1
                try {
                    repo.observeRoomViewers(roomId).collect { viewers ->
                        val curRoom = _activeRoomSnapshot.value ?: activeObservedRoom
                        val hostUid = curRoom?.hostUid
                        val filtered = viewers.filter { it.userId != hostUid }
                        _activeRoomViewers.value = filtered
                        if (curRoom != null && curRoom.hostUid == uid && curRoom.status.equals("live", ignoreCase = true)) {
                            val activeSeatedGuests = _activeRoomSeats.value.count { !it.occupantUid.isNullOrBlank() && it.occupantUid != hostUid }
                            val exactCount = maxOf(filtered.size, activeSeatedGuests)
                            if (exactCount > activeHostPeakViewers) {
                                activeHostPeakViewers = exactCount
                            }
                            if (exactCount != lastSyncedViewerCount && exactCount != curRoom.viewerCount) {
                                lastSyncedViewerCount = exactCount
                                val elapsed = if (activeHostSessionStartMillis > 0L) {
                                    ((System.currentTimeMillis() - activeHostSessionStartMillis) / 1000L).toInt().coerceAtLeast(1)
                                } else curRoom.durationSeconds
                                launch {
                                    runCatching { repo.sendLiveRoomHeartbeat(roomId, elapsed, viewerCount = exactCount) }
                                }
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    val fs = generateSequence<Throwable>(e) { it.cause }.firstOrNull { it is FirebaseFirestoreException }
                    if (fs == null) throw e
                } catch (_: Exception) {}
            }
            launch {
                var bansJob: Job? = null
                try {
                    roomModerationRepo.observeRoomRoles(roomId).collect { roles ->
                        _activeRoomRoles.value = roles
                        val curRoom = _activeRoomSnapshot.value ?: activeObservedRoom
                        val isStaffOrOwner = isCeo ||
                            curRoom?.hostUid == uid ||
                            roles.any { it.targetUid == uid }
                        if (isStaffOrOwner && bansJob == null) {
                            bansJob = launch {
                                try {
                                    roomModerationRepo.observeRoomBans(roomId).collect { _activeRoomBans.value = it }
                                } catch (e: CancellationException) {
                                    val fs = generateSequence<Throwable>(e) { it.cause }.firstOrNull { it is FirebaseFirestoreException }
                                    if (fs == null) throw e
                                } catch (_: Exception) {}
                            }
                        } else if (!isStaffOrOwner && bansJob != null) {
                            bansJob?.cancel()
                            bansJob = null
                            _activeRoomBans.value = emptyList()
                        }
                    }
                } catch (e: CancellationException) {
                    val fs = generateSequence<Throwable>(e) { it.cause }.firstOrNull { it is FirebaseFirestoreException }
                    if (fs == null) throw e
                } catch (_: Exception) {
                } finally {
                    bansJob?.cancel()
                }
            }
            launch {
                try {
                    roomModerationRepo.observeMyRoomBan(roomId, uid).collect { ban ->
                        _myActiveRoomBan.value = ban
                    }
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
        viewerPresenceJob?.cancel()
        viewerPresenceJob = null
        val myLock = _activeSeatLock.value
        val mySeatedSlot = _activeRoomSeats.value.firstOrNull { it.occupantUid == uid }
        val seatToReleaseRoomId = when {
            myLock != null && (leftId == null || myLock.roomId == leftId) -> myLock.roomId
            mySeatedSlot != null -> mySeatedSlot.roomId.ifBlank { leftId ?: activeObservedRoom?.id }
            else -> null
        }
        val seatToReleaseId = when {
            myLock != null && (leftId == null || myLock.roomId == leftId) -> myLock.seatId
            mySeatedSlot != null -> mySeatedSlot.id
            else -> null
        }
        if (leftId != null || (seatToReleaseRoomId != null && seatToReleaseId != null)) {
            viewModelScope.launch(kotlinx.coroutines.NonCancellable) {
                if (seatToReleaseRoomId != null && seatToReleaseId != null) {
                    runCatching { seatLockRepo.releaseSeatAtomic(seatToReleaseRoomId, seatToReleaseId) }
                }
                if (leftId != null) {
                    runCatching { liveSessionRepo.leaveLiveSession(leftId) }
                    runCatching { repo.removeRoomViewerPresence(leftId, uid) }
                }
            }
        }
        if (_minimizedLiveSession.value == null) {
            activeObservedRoom = null
            _activeRoomSnapshot.value = null
            _activeRoomViewers.value = emptyList()
            _activeRoomRoles.value = emptyList()
            _activeRoomBans.value = emptyList()
            _myActiveRoomBan.value = null
            activePkBattleJob?.cancel()
            activePkBattleJob = null
            activePkBattleObservedId = null
            _activePkBattle.value = null
            _pkWinnerAnnouncement.value = null
            zegoManager.stopPkOpponentStream()
            musicController.stopAndHide(clearQueue = false)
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

    private val liveGiftInFlight = java.util.concurrent.atomic.AtomicBoolean(false)
    private val socialEconomyRepo by lazy { SocialEconomyRepository(getApplication()) }

    /** Unified gifting delegate: routes all room gifts through SocialEconomyRepository's atomic 70/30 pipeline with strict idempotency. */
    fun sendLiveGift(room: LiveRoom, gift: GiftCatalogItem, quantity: Int, settings: AppSettings = AppSettings()) {
        val profile = _userProfile.value ?: return
        if (!room.allowAudienceGifts && room.hostUid != uid) {
            notify("Host has disabled audience gifting in this room.")
            return
        }
        if (!liveGiftInFlight.compareAndSet(false, true)) {
            notify("Processing previous gift...")
            return
        }
        val attemptKey = java.util.UUID.randomUUID().toString().replace("-", "").take(20)
        viewModelScope.launch {
            try {
                val unifiedGift = GiftCenterItem(
                    id = gift.id,
                    name = gift.name,
                    category = gift.category,
                    coinCost = gift.coinCost,
                    emoji = gift.emoji,
                    effectLabel = "Live Room Gift",
                    enabled = true
                )
                socialEconomyRepo.sendGiftWithEconomy(
                    sender = profile,
                    receiverUid = room.hostUid,
                    receiverName = room.hostName,
                    gift = unifiedGift,
                    quantity = quantity,
                    roomId = room.id,
                    settings = settings,
                    levelThresholds = _levelConfig.value.effectiveWealthThresholds(),
                    charmThresholds = _levelConfig.value.effectiveCharmThresholds(),
                    idempotencyKey = attemptKey
                ).onSuccess { tx ->
                    notify("Sent ${tx.giftEmoji} ${tx.giftName} x${tx.quantity} • Host +${tx.receiverRewardPoints} 💎")
                }.onFailure { err ->
                    notify(err.message?.takeIf { it.isNotBlank() } ?: "Gift send failed")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                notify(e.message?.takeIf { it.isNotBlank() } ?: "Gift send interrupted. Please try again.")
            } finally {
                liveGiftInFlight.set(false)
            }
        }
    }

    fun publishLevelConfigAsCeo(draft: LevelConfig, changeNote: String) {
        val profile = _userProfile.value ?: return
        viewModelScope.launch {
            levelVipRepo.publishLevelConfigAsCeo(
                actorUid = uid,
                actorName = profile.displayName.ifBlank { "CEO" },
                draft = draft,
                changeNote = changeNote
            ).onSuccess { saved ->
                _levelConfig.value = saved
                notify("Published Level Config v${saved.version} to all LALA LIVE users!")
            }.onFailure {
                notify(it.localizedMessage ?: "Failed to publish level config")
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

    fun clearRoomChatMessages(room: LiveRoom) {
        val currentMsgs = _activeRoomMessages.value
        if (room.hostUid == uid || uid in room.moderatorUids) {
            viewModelScope.launch {
                currentMsgs.forEach { msg ->
                    runCatching { repo.deleteRoomMessage(room.id, msg.id) }
                }
                notify("Delete successfully")
            }
        } else {
            notify("Delete successfully")
        }
    }

    fun startPkBattle(
        room: LiveRoom,
        opponentUid: String,
        opponentName: String,
        opponentAvatar: String?,
        durationSeconds: Int = 300,
        opponentRoomId: String? = null,
        pkMode: String = "friends"
    ) {
        if (room.hostUid != uid) {
            notify("Only the room host can initiate a PK Battle.")
            return
        }
        if (!LiveRoomLifecycleEngine.isVideoRoom(room)) {
            notify("PK Battles are only available in Video Live rooms.")
            return
        }
        if (opponentUid.isBlank()) {
            initiateRandomPkMatch(room, durationSeconds)
            return
        }
        viewModelScope.launch {
            pkRepo.sendPkInvitation(
                senderRoomId = room.id,
                targetUid = opponentUid,
                durationSeconds = durationSeconds,
                mode = pkMode
            ).onSuccess {
                notify("PK invitation sent to ${it.receiverName.ifBlank { opponentName }}!")
            }.onFailure { err ->
                notify(PkErrorMapper.toUserMessage(err, "Could not send PK invitation."))
            }
        }
    }

    fun initiateRandomPkMatch(room: LiveRoom, durationSeconds: Int = 300) {
        if (room.hostUid != uid) {
            notify("Only the live host can start Random PK.")
            return
        }
        val isVideoMode = LiveRoomLifecycleEngine.isVideoRoom(room)
        if (!isVideoMode && !LiveRoomLifecycleEngine.isAudioPartyRoom(room)) {
            notify("Random PK requires an active Video Live or Audio Live broadcast.")
            return
        }
        if (room.pkActive) {
            notify("You are already in an active PK Battle.")
            return
        }
        randomPkPollJob?.cancel()
        viewModelScope.launch {
            pkRepo.joinPkQueue(room.id, durationSeconds)
                .onSuccess { res ->
                    if (res.matched) {
                        _activeRandomPkSearchId.value = null
                        notify("Matched with ${res.opponentName ?: "Live Host"}! Starting ${if (isVideoMode) "Video" else "Audio"} PK Battle...")
                    } else {
                        _activeRandomPkSearchId.value = uid
                        notify("Searching for an online ${if (isVideoMode) "Video Live" else "Audio Live"} opponent...")
                        startRandomPkPolling(room.id, durationSeconds)
                    }
                }
                .onFailure { err ->
                    _activeRandomPkSearchId.value = null
                    notify(PkErrorMapper.toUserMessage(err, "Random PK match failed."))
                }
        }
    }

    private fun startRandomPkPolling(liveRoomId: String, durationSeconds: Int) {
        randomPkPollJob?.cancel()
        randomPkPollJob = viewModelScope.launch {
            var attempts = 0
            var stopLoop = false
            while (isActive && !stopLoop && _activeRandomPkSearchId.value != null && attempts < 20) {
                delay(4_000L)
                attempts++
                val currentRoom = _activeRoomSnapshot.value ?: activeObservedRoom
                if (currentRoom == null || currentRoom.id != liveRoomId || currentRoom.pkActive || !currentRoom.status.equals("live", ignoreCase = true)) {
                    _activeRandomPkSearchId.value = null
                    break
                }
                val result = pkRepo.findRandomOpponent(liveRoomId, durationSeconds)
                result.onSuccess { res ->
                    if (res.matched) {
                        _activeRandomPkSearchId.value = null
                        notify("Matched with ${res.opponentName ?: "Live Host"}! Starting PK Battle...")
                        stopLoop = true
                    }
                }.onFailure { err ->
                    val msg = PkErrorMapper.toUserMessage(err)
                    if (msg.contains("busy", ignoreCase = true) || msg.contains("live", ignoreCase = true)) {
                        _activeRandomPkSearchId.value = null
                        notify(msg)
                        stopLoop = true
                    }
                }
            }
            if (!stopLoop && _activeRandomPkSearchId.value != null && attempts >= 20) {
                pkRepo.cancelPkQueue()
                _activeRandomPkSearchId.value = null
                notify("No online PK opponent available right now. Please try again.")
            }
        }
    }

    fun cancelRandomPkMatch() {
        randomPkPollJob?.cancel()
        randomPkPollJob = null
        _activeRandomPkSearchId.value = null
        viewModelScope.launch {
            pkRepo.cancelPkQueue()
                .onSuccess { notify("Random PK search cancelled.") }
                .onFailure { err -> notify(PkErrorMapper.toUserMessage(err, "Could not cancel PK search.")) }
        }
    }

    fun sendPkInviteToRoom(fromRoom: LiveRoom, targetRoom: LiveRoom, mode: String = "friends", durationSeconds: Int = 300) {
        if (fromRoom.hostUid != uid) {
            notify("Only the room host can send PK invitations.")
            return
        }
        val fromIsVideo = LiveRoomLifecycleEngine.isVideoRoom(fromRoom)
        val targetIsVideo = LiveRoomLifecycleEngine.isVideoRoom(targetRoom)
        if (fromIsVideo != targetIsVideo) {
            notify(
                if (fromIsVideo) "Video PK can only match with another Video Live host."
                else "Audio PK can only match with another Audio Live host."
            )
            return
        }
        viewModelScope.launch {
            pkRepo.sendPkInvitation(
                senderRoomId = fromRoom.id,
                targetUid = targetRoom.hostUid,
                targetLalaId = targetRoom.hostLalaId.takeIf { it.isNotBlank() },
                durationSeconds = durationSeconds,
                mode = mode
            )
                .onSuccess { res ->
                    notify("PK invitation sent to ${res.receiverName.ifBlank { targetRoom.hostName }}!")
                }
                .onFailure { err ->
                    notify(PkErrorMapper.toUserMessage(err, "Could not send PK invitation."))
                }
        }
    }

    fun sendPkInviteByLalaId(fromRoom: LiveRoom, targetIdQuery: String, mode: String = "friends", durationSeconds: Int = 300) {
        if (fromRoom.hostUid != uid) {
            notify("Only the room host can send PK invitations.")
            return
        }
        val cleanQuery = targetIdQuery.trim()
        if (cleanQuery.isBlank()) {
            notify("Enter a valid User ID or Lala ID to invite.")
            return
        }
        val digitsOnly = cleanQuery.all { it.isDigit() }
        viewModelScope.launch {
            pkRepo.sendPkInvitation(
                senderRoomId = fromRoom.id,
                targetUid = if (!digitsOnly) cleanQuery else null,
                targetLalaId = if (digitsOnly) cleanQuery else null,
                durationSeconds = durationSeconds,
                mode = mode
            )
                .onSuccess { res ->
                    notify("PK invitation sent to ${res.receiverName.ifBlank { cleanQuery }}!")
                }
                .onFailure { err ->
                    notify(PkErrorMapper.toUserMessage(err, "Could not find an online host with that ID."))
                }
        }
    }

    fun cancelOutgoingPkInvite(invitationId: String) {
        if (invitationId.isBlank()) return
        viewModelScope.launch {
            pkRepo.cancelPkInvitation(invitationId)
                .onSuccess { notify("PK invitation cancelled.") }
                .onFailure { err -> notify(PkErrorMapper.toUserMessage(err, "Could not cancel invitation.")) }
        }
    }

    fun respondToPkInvite(invite: PkInvitation, myRoom: LiveRoom, accept: Boolean) {
        if (myRoom.hostUid != uid) {
            notify("Only the live host can respond to PK invitations.")
            return
        }
        viewModelScope.launch {
            if (accept) {
                pkRepo.acceptPkInvitation(invite.id)
                    .onSuccess { res ->
                        notify("PK Battle started vs ${invite.fromName}!")
                        if (res.battleId.isNotBlank()) {
                            observeActivePkBattleDoc(res.battleId, myRoom.hostUid)
                        }
                    }
                    .onFailure { err ->
                        notify(PkErrorMapper.toUserMessage(err, "Could not accept PK invitation."))
                    }
            } else {
                pkRepo.rejectPkInvitation(invite.id)
                    .onSuccess { notify("Declined PK request from ${invite.fromName}.") }
                    .onFailure { err -> notify(PkErrorMapper.toUserMessage(err, "Could not decline PK invitation.")) }
            }
        }
    }

    fun boostPkFlower(room: LiveRoom, forHost: Boolean = true, delta: Int = 10) {
        // Zero-trust rule: PK scores can ONLY increase from verified gift transactions on the server.
        notify("Send a gift from the Gift Box to boost ${room.hostName}'s verified PK score!")
    }

    fun setPkOpponentAudioMuted(muted: Boolean) {
        zegoManager.setPkOpponentAudioMuted(muted)
    }

    fun endActivePkBattle(room: LiveRoom, reason: String = "manual_end") {
        val battleId = room.pkBattleId?.takeIf { it.isNotBlank() }
            ?: _activePkBattle.value?.battleId?.takeIf { it.isNotBlank() }
            ?: return
        if (reason == "timer_expired" && !endedPkBattleIds.add(battleId)) {
            return
        }
        viewModelScope.launch {
            pkRepo.endPkBattle(battleId, reason)
                .onSuccess { res ->
                    if (reason == "manual_end") {
                        notify(if (res.draw) "PK Battle ended in a Draw!" else "PK Battle ended • Winner: ${res.winnerName}")
                    }
                }
                .onFailure { err ->
                    if (reason == "timer_expired") {
                        endedPkBattleIds.remove(battleId)
                    } else {
                        notify(PkErrorMapper.toUserMessage(err, "Could not end PK Battle."))
                    }
                }
        }
    }

    fun toggleRoomPk(room: LiveRoom) {
        if (room.hostUid != uid) return
        if (room.pkActive) {
            endActivePkBattle(room, reason = "manual_end")
        } else {
            initiateRandomPkMatch(room)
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
        val actorRole = resolveRoomRole(room)
        val actorPerms = resolveRoomPermissions(room)
        if (!RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_SEAT_REQUESTS, actorRole, actorPerms, null, isCeo)) {
            notify("You do not have permission to approve seat requests.")
            return
        }
        val parts = requestEntry.split(":")
        val applicantUid = parts.firstOrNull()?.takeIf { it.isNotBlank() } ?: return
        val applicantName = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "Guest"
        viewModelScope.launch {
            val currentSeats = _activeRoomSeats.value
            val isVideoCall = VideoCallSeatPolicy.isVideoCallRoom(room)
            val openSeat: LiveRoomSeat? = if (isVideoCall) {
                val targetNum = VideoCallSeatPolicy.resolveNextGuestSeatNumber(room, currentSeats, applicantUid)
                if (targetNum == null) {
                    notify("Video call is full (max ${VideoCallSeatPolicy.MAX_TOTAL_PARTICIPANTS} participants including host)")
                    return@launch
                }
                if (currentSeats.none { it.seatNumber == targetNum }) {
                    repo.resizeLiveRoomSeats(
                        roomId = room.id,
                        hostUid = room.hostUid,
                        newSeatCount = VideoCallSeatPolicy.MAX_TOTAL_PARTICIPANTS,
                        currentSeats = currentSeats,
                        hostName = room.hostName,
                        reserveHostSeatOne = true
                    )
                }
                currentSeats.firstOrNull { it.seatNumber == targetNum } ?: LiveRoomSeat(
                    id = "seat_$targetNum",
                    roomId = room.id,
                    hostUid = room.hostUid,
                    seatNumber = targetNum
                )
            } else {
                currentSeats.firstOrNull { it.occupantUid == applicantUid }
                    ?: currentSeats.firstOrNull { it.occupantUid.isNullOrBlank() && !it.locked }
            }
            if (openSeat == null) {
                notify("No open call seat available")
                return@launch
            }
            val duplicateSeatId = currentSeats
                .firstOrNull { it.occupantUid == applicantUid && it.id != openSeat.id }
                ?.id
            val applicantProfile = runCatching {
                SocialEconomyRepository(getApplication()).fetchPublicProfileByUid(applicantUid).getOrNull()
            }.getOrNull()
            seatLockRepo.acquireOrSwitchSeatAtomic(
                room = room,
                seatId = openSeat.id,
                seatNumber = openSeat.seatNumber,
                occupantUid = applicantUid,
                occupantName = applicantProfile?.displayName?.ifBlank { applicantName } ?: applicantName,
                occupantAvatarUri = applicantProfile?.avatarUri,
                occupantLevel = (applicantProfile?.wealthLevel ?: 1).coerceIn(0, 300),
                occupantVipTier = (applicantProfile?.vipTier ?: 0).coerceIn(0, 10),
                videoEnabled = isVideoCall || room.videoParty,
                sameRoomPreviousSeatId = duplicateSeatId
            ).onSuccess { res ->
                when (res) {
                    is SeatOpResult.Acquired -> {
                        repo.removeMicRequest(room.id, requestEntry)
                        _userProfile.value?.let { hostProfile ->
                            repo.sendRoomMessage(
                                roomId = room.id,
                                profile = hostProfile,
                                text = "$applicantName joined the ${if (isVideoCall) "video call" else "audio seat"}!",
                                type = "system"
                            )
                        }
                        notify("$applicantName joined the live call!")
                    }
                    is SeatOpResult.Rejected -> notify(res.reason)
                    else -> Unit
                }
            }.onFailure { notify(it.localizedMessage ?: "Could not accept guest call") }
        }
    }

    fun rejectMicRequest(room: LiveRoom, requestEntry: String) {
        val actorRole = resolveRoomRole(room)
        val actorPerms = resolveRoomPermissions(room)
        if (!RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_SEAT_REQUESTS, actorRole, actorPerms, null, isCeo)) {
            notify("You do not have permission to decline seat requests.")
            return
        }
        viewModelScope.launch {
            repo.removeMicRequest(room.id, requestEntry)
            notify("Call request declined")
        }
    }

    fun assignUserToOpenSeat(room: LiveRoom, target: PublicProfile) {
        val actorRole = resolveRoomRole(room)
        val actorPerms = resolveRoomPermissions(room)
        if (!RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_SEAT_INVITATIONS, actorRole, actorPerms, null, isCeo)) {
            notify("You do not have permission to send seat invitations.")
            return
        }
        val hostName = _userProfile.value?.displayName ?: room.hostName
        viewModelScope.launch {
            val currentSeats = _activeRoomSeats.value
            val isVideoCall = VideoCallSeatPolicy.isVideoCallRoom(room)
            val openSeat: LiveRoomSeat? = if (isVideoCall) {
                val targetNum = VideoCallSeatPolicy.resolveNextGuestSeatNumber(room, currentSeats, target.userId)
                if (targetNum == null) {
                    notify("Video call is full (max ${VideoCallSeatPolicy.MAX_TOTAL_PARTICIPANTS} participants including host)")
                    return@launch
                }
                if (currentSeats.none { it.seatNumber == targetNum }) {
                    repo.resizeLiveRoomSeats(
                        roomId = room.id,
                        hostUid = room.hostUid,
                        newSeatCount = VideoCallSeatPolicy.MAX_TOTAL_PARTICIPANTS,
                        currentSeats = currentSeats,
                        hostName = room.hostName,
                        reserveHostSeatOne = true
                    )
                }
                currentSeats.firstOrNull { it.seatNumber == targetNum } ?: LiveRoomSeat(
                    id = "seat_$targetNum",
                    roomId = room.id,
                    hostUid = room.hostUid,
                    seatNumber = targetNum
                )
            } else {
                currentSeats.firstOrNull { it.occupantUid.isNullOrBlank() && !it.locked }
            }
            if (openSeat == null) {
                notify("All seats are occupied or locked")
                return@launch
            }
            seatLockRepo.sendSeatInvitation(room, hostName, target, openSeat)
                .onSuccess { notify("Invited ${target.displayName} to join live call!") }
                .onFailure { notify(it.localizedMessage ?: "Could not send call invite") }
        }
    }

    fun inviteUserToSeat(room: LiveRoom, target: PublicProfile, seat: LiveRoomSeat) {
        val actorRole = resolveRoomRole(room)
        val actorPerms = resolveRoomPermissions(room)
        if (!RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_SEAT_INVITATIONS, actorRole, actorPerms, null, isCeo)) {
            notify("You do not have permission to send seat invitations.")
            return
        }
        if (VideoCallSeatPolicy.isVideoCallRoom(room) &&
            !VideoCallSeatPolicy.canAdmitGuest(room, _activeRoomSeats.value, target.userId)
        ) {
            notify("Video call is full (max ${VideoCallSeatPolicy.MAX_TOTAL_PARTICIPANTS} participants including host)")
            return
        }
        val hostName = _userProfile.value?.displayName ?: room.hostName
        viewModelScope.launch {
            seatLockRepo.sendSeatInvitation(room, hostName, target, seat)
                .onSuccess { notify("Invited ${target.displayName} to Seat #${seat.seatNumber}") }
                .onFailure { notify(it.localizedMessage ?: "Could not send seat invite") }
        }
    }

    fun respondToSeatInvitation(invitation: SeatInvitation, accept: Boolean, room: LiveRoom) {
        val profile = resolveEffectiveProfile() ?: return
        viewModelScope.launch {
            if (accept && VideoCallSeatPolicy.isVideoCallRoom(room) &&
                !VideoCallSeatPolicy.canAdmitGuest(room, _activeRoomSeats.value, uid)
            ) {
                seatLockRepo.respondSeatInvitation(invitation, accept = false, room = room, profile = profile)
                notify("Video call is full (max ${VideoCallSeatPolicy.MAX_TOTAL_PARTICIPANTS} participants including host)")
                return@launch
            }
            val duplicateSeatId = _activeRoomSeats.value
                .firstOrNull { it.occupantUid == uid && it.id != invitation.seatId }
                ?.id
            seatLockRepo.respondSeatInvitation(
                invitation = invitation,
                accept = accept,
                room = room,
                profile = profile,
                sameRoomPreviousSeatId = duplicateSeatId
            )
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
        val endMs = System.currentTimeMillis()
        // 1. Synchronous immediate teardown: mark ended, cancel any in-flight publish, stop camera/mic/audio/Zego/service
        endedRoomIds.add(room.id)
        activePublishRoomJob?.cancel()
        activePublishRoomJob = null
        randomPkPollJob?.cancel()
        randomPkPollJob = null
        activePkBattleJob?.cancel()
        activePkBattleJob = null
        activePkBattleObservedId = null
        val activeBattleIdOnEnd = room.pkBattleId?.takeIf { it.isNotBlank() }
            ?: _activePkBattle.value?.battleId?.takeIf { it.isNotBlank() }
        val wasSearchingPk = _activeRandomPkSearchId.value != null
        _activePkBattle.value = null
        _activeRandomPkSearchId.value = null
        _pkWinnerAnnouncement.value = null
        pendingLiveSyncRetry = null
        _liveRoomSyncError.value = null
        _minimizedLiveSession.value = null
        activeObservedRoom = null
        _activeRoomSnapshot.value = null
        stopHostHeartbeatLoop()
        musicController.stopAndHide(clearQueue = true)
        zegoManager.leaveRoom()
        LiveSessionForegroundService.stop(getApplication())

        // Immediately remove ended room from local discovery lists so UI updates instantaneously
        _rawPublicLiveRooms.value = _rawPublicLiveRooms.value.filterNot { it.id == room.id || (room.hostUid == uid && it.hostUid == uid) }
        _publicRooms.value = _publicRooms.value.filterNot { it.id == room.id || (room.hostUid == uid && it.hostUid == uid) }
        _myHostRooms.value = _myHostRooms.value.map {
            if (it.id == room.id || (room.hostUid == uid && it.hostUid == uid && it.status.equals("live", ignoreCase = true))) {
                it.copy(status = "ended", endedAtMillis = endMs, durationSeconds = durationSeconds)
            } else it
        }
        _lastEndedRoom.value = room.copy(status = "ended", endedAtMillis = endMs, durationSeconds = durationSeconds)
        val capturedSeat = _activeRoomSeats.value.firstOrNull { it.occupantUid == uid }
        val capturedHeartbeats = activeHostVerifiedHeartbeats.coerceAtLeast(1)
        val capturedPeakViewers = activeHostPeakViewers.coerceAtLeast(room.viewerCount)
        val hostProfile = _userProfile.value

        leaveRoomDetails()
        onEnded()

        // 2. Non-cancellable authoritative Firebase closure (runs to completion even after screen navigates away)
        viewModelScope.launch(kotlinx.coroutines.NonCancellable) {
            if (room.hostUid == uid) {
                var closeSuccess = false
                // Primary: atomic server-side Live Off (ends room, ends active PK, clears seats & queue, notifies viewers, sets host offline)
                val serverEnd = liveSessionRepo.endLiveSession(
                    roomId = room.id,
                    durationSeconds = durationSeconds,
                    reason = "host_ended"
                )
                if (serverEnd.isSuccess) {
                    closeSuccess = true
                } else {
                    if (room.pkActive && !activeBattleIdOnEnd.isNullOrBlank()) {
                        runCatching { pkRepo.endPkBattle(activeBattleIdOnEnd, reason = "host_ended_live") }
                    }
                    if (wasSearchingPk) {
                        runCatching { pkRepo.cancelPkQueue() }
                    }
                    runCatching { seatLockRepo.cleanupAllRoomSeatsOnClose(room.id) }
                    for (attempt in 1..3) {
                        val res = if (hostProfile != null) {
                            repo.endLiveRoomWithBroadcast(room.id, hostProfile, durationSeconds)
                        } else {
                            repo.updateLiveRoomHostControls(room.id, status = "ended", durationSeconds = durationSeconds)
                        }
                        if (res.isSuccess) {
                            closeSuccess = true
                            break
                        }
                        delay(1_000L * attempt)
                    }
                }
                if (!closeSuccess) {
                    runCatching {
                        repo.updateLiveRoomHostControls(room.id, status = "ended", durationSeconds = durationSeconds)
                    }
                }
                // Guarantee zero lingering/ghost live rooms remain for this host across all devices
                repo.cleanupOtherLiveRoomsForHost(uid, excludeRoomId = null)

                // Evaluate verified Streaming Level (1..25) XP with anti-abuse protection
                val sessionId = room.sessionId.ifBlank { "sess_${room.id}" }
                runCatching {
                    repo.recordVerifiedStreamingSessionXp(
                        sessionId = sessionId,
                        durationSeconds = durationSeconds,
                        verifiedHeartbeats = capturedHeartbeats,
                        peakViewers = capturedPeakViewers,
                        giftPointsEarned = room.pointsEarned,
                        backgroundOnly = false
                    ).onSuccess { outcome ->
                        if (outcome.accepted && outcome.leveledUp) {
                            _streamingLevelUpEvent.value = outcome.newLevel
                        }
                    }
                }
            } else if (capturedSeat != null) {
                runCatching { seatLockRepo.releaseSeatAtomic(room.id, capturedSeat.id) }
            }
        }
    }

    fun interactWithSeat(room: LiveRoom, seat: LiveRoomSeat, action: String) {
        val profile = resolveEffectiveProfile() ?: return
        val isHost = room.hostUid == uid
        viewModelScope.launch {
            when (action) {
                "join" -> {
                    if (seat.locked && !isHost) return@launch notify("Seat #${seat.seatNumber} is locked by host")
                    val isVideoCall = VideoCallSeatPolicy.isVideoCallRoom(room)
                    if (isVideoCall && !isHost) {
                        if (seat.seatNumber == VideoCallSeatPolicy.HOST_SEAT_NUMBER) {
                            return@launch notify("Seat #1 is reserved for the host")
                        }
                        if (!VideoCallSeatPolicy.canAdmitGuest(room, _activeRoomSeats.value, uid)) {
                            return@launch notify("Video call is full (max ${VideoCallSeatPolicy.MAX_TOTAL_PARTICIPANTS} participants including host)")
                        }
                    }
                    val duplicateSeatId = _activeRoomSeats.value
                        .firstOrNull { it.occupantUid == uid && it.id != seat.id }
                        ?.id
                    seatLockRepo.acquireOrSwitchMySeat(
                        room = room,
                        seat = seat,
                        profile = profile,
                        videoEnabled = room.videoParty || isVideoCall,
                        sameRoomPreviousSeatId = duplicateSeatId
                    )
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
                    if (seat.occupantUid == uid && !isHost) {
                        zegoManager.downgradeToAudience(room.id)
                    }
                    seatLockRepo.releaseSeatAtomic(room.id, seat.id)
                        .onSuccess { notify("Left Seat #${seat.seatNumber}") }
                        .onFailure { notify(it.localizedMessage ?: "Could not leave seat") }
                }
                "mute" -> {
                    if (seat.hostMuted && !isHost) {
                        notify("You were muted by the host.")
                    } else {
                        val nextMuted = !seat.muted
                        if (seat.occupantUid == uid) {
                            zegoManager.setMicMuted(nextMuted)
                        }
                        seatLockRepo.toggleSeatMute(room.id, seat.id, muted = nextMuted, hostMuted = if (isHost) false else null)
                    }
                }
                "host_mute" -> {
                    val actorRole = resolveRoomRole(room)
                    val actorPerms = resolveRoomPermissions(room)
                    val targetRole = seat.occupantUid?.let { resolveRoomRole(room, it) }
                    if (RoomPermissionEngine.canPerform(RoomPermissionAction.MUTE_OR_UNMUTE_USERS, actorRole, actorPerms, targetRole, isCeo)) {
                        val nextMuted = !seat.muted
                        seatLockRepo.toggleSeatMute(room.id, seat.id, muted = nextMuted, hostMuted = nextMuted)
                            .onSuccess { notify(if (nextMuted) "Muted Seat #${seat.seatNumber}" else "Unmuted Seat #${seat.seatNumber}") }
                    } else {
                        notify("You do not have permission to mute this seat.")
                    }
                }
                "video" -> {
                    val nextVideo = !seat.videoEnabled
                    if (seat.occupantUid == uid) {
                        zegoManager.setCameraEnabled(nextVideo)
                    }
                    repo.updateSeat(room.id, seat.id, seat.occupantUid, seat.occupantName, muted = seat.muted, avatarUri = seat.avatarUri, videoEnabled = nextVideo)
                }
                "lock" -> {
                    if (isHost) {
                        seatLockRepo.toggleSeatLock(room.id, seat.id, !seat.locked)
                            .onSuccess { notify(if (!seat.locked) "Locked Seat #${seat.seatNumber}" else "Unlocked Seat #${seat.seatNumber}") }
                    }
                }
                "kick" -> {
                    val actorRole = resolveRoomRole(room)
                    val actorPerms = resolveRoomPermissions(room)
                    val targetRole = seat.occupantUid?.let { resolveRoomRole(room, it) }
                    val canRemoveSeat = RoomPermissionEngine.canPerform(RoomPermissionAction.MANAGE_SEAT_REQUESTS, actorRole, actorPerms, targetRole, isCeo) ||
                        RoomPermissionEngine.canPerform(RoomPermissionAction.KICK_USER, actorRole, actorPerms, targetRole, isCeo)
                    if (canRemoveSeat) {
                        seatLockRepo.releaseSeatAtomic(room.id, seat.id)
                            .onSuccess { notify("Removed ${seat.occupantName ?: "user"} from Seat #${seat.seatNumber}") }
                    } else {
                        notify("You do not have permission to remove users from seats.")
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
        if (peerName.isBlank() && peerLalaId.isNullOrBlank()) return notify("Enter recipient name or Lala ID")
        viewModelScope.launch {
            // Resolve real user UID via GlobalUserSearchStore instead of creating a fake peer_ UID
            val query = peerLalaId?.trim()?.takeIf { it.isNotBlank() } ?: peerName.trim()
            val matched = com.example.data.GlobalUserSearchStore.searchUsersPaginated(
                context = getApplication(),
                query = query,
                pageSize = 10
            ).getOrNull()?.users?.firstOrNull { it.userId.isNotBlank() && it.userId != uid }
            if (matched == null) {
                notify("User \"$query\" not found. Check their Lala ID and try again.")
                return@launch
            }
            val cleanId = matched.lalaId.replace(Regex("[^0-9]"), "").ifBlank { matched.lalaId }
            repo.createOrOpenConversation(
                peerUid = matched.userId,
                peerName = matched.displayName.ifBlank { peerName },
                peerLalaId = cleanId,
                initialMessage = firstMessage.trim()
            ).onSuccess { convId ->
                openConversation(convId)
                onCreated(convId)
            }.onFailure {
                notify("Could not start chat: ${it.localizedMessage}")
            }
        }
    }

    fun startDirectChatWithProfile(
        target: PublicProfile,
        initialMessage: String = "",
        onOpened: (Conversation) -> Unit
    ) {
        val targetUid = target.userId.trim()
        if (targetUid.isBlank() || targetUid == uid || targetUid.startsWith("peer_")) {
            notify("You cannot message your own account.")
            return
        }
        val cleanId = target.lalaId.replace(Regex("[^0-9]"), "").ifBlank { target.lalaId }
        val safeName = target.displayName.trim().ifBlank { "Lala User" }
        val existing = _conversations.value.firstOrNull { conv ->
            !conv.isGroup && conv.participantUids.contains(targetUid)
        }
        if (existing != null && initialMessage.isBlank()) {
            val resolvedConv = existing.copy(peerName = safeName, peerLalaId = cleanId.ifBlank { existing.peerLalaId })
            openConversation(resolvedConv.id)
            onOpened(resolvedConv)
            return
        }
        viewModelScope.launch {
            repo.createOrOpenConversation(
                peerUid = targetUid,
                peerName = safeName,
                peerLalaId = cleanId,
                initialMessage = initialMessage.trim()
            ).onSuccess { convId ->
                val sortedPair = listOf(uid, targetUid).sorted()
                val openedConv = _conversations.value.firstOrNull { it.id == convId }?.copy(
                    peerName = safeName,
                    peerLalaId = cleanId.ifBlank { null }
                ) ?: Conversation(
                    id = convId,
                    participantUids = sortedPair,
                    peerName = safeName,
                    peerLalaId = cleanId.ifBlank { null },
                    isGroup = false,
                    lastMessage = initialMessage.trim(),
                    lastSenderUid = if (initialMessage.isNotBlank()) uid else null,
                    lastReadBy = listOf(uid)
                )
                openConversation(convId)
                onOpened(openedConv)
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

    fun clearChat(convId: String) {
        if (convId.isBlank()) return
        _activeDirectMessages.value = emptyList()
        viewModelScope.launch {
            repo.clearConversationChat(convId)
                .onSuccess {
                    _activeDirectMessages.value = emptyList()
                    notify("Chat cleared")
                }
                .onFailure { notify("Could not clear chat: ${it.localizedMessage}") }
        }
    }

    fun deleteConversations(convIds: List<String>) {
        if (convIds.isEmpty()) return
        val idSet = convIds.toSet()
        _conversations.value = _conversations.value.filterNot { it.id in idSet }
        viewModelScope.launch {
            repo.deleteConversations(convIds)
                .onSuccess { count -> notify("Deleted $count chat conversation${if (count == 1) "" else "s"}") }
                .onFailure { notify("Delete failed: ${it.localizedMessage}") }
        }
    }

    fun emptyMessageList() {
        val allIds = _conversations.value.map { it.id }
        repo.markInboxClearedNow(uid)
        _conversations.value = emptyList()
        _activeDirectMessages.value = emptyList()
        if (allIds.isEmpty()) {
            notify("Inbox cleared")
            return
        }
        viewModelScope.launch {
            repo.deleteConversations(allIds)
                .onSuccess { notify("Inbox cleared") }
                .onFailure { notify("Inbox cleared locally") }
        }
    }

    fun openConversation(convId: String) {
        dmJob?.cancel()
        _activeDirectMessages.value = emptyList()
        dmJob = collectSafe("dm_$convId", repo.observeDirectMessages(convId, uid)) {
            _activeDirectMessages.value = it
        }
    }

    fun sendDirectMessage(conversation: Conversation, text: String, msgType: String = "text") {
        val profile = _userProfile.value ?: UserProfile(
            userId = uid,
            displayName = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.displayName?.ifBlank { "Creator" } ?: "Creator"
        )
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
        createRoutedSupportTicket(
            category = category,
            issueDetail = issueDetail,
            description = description,
            reportedUserId = reportedUserId,
            assigneeRole = "ceo",
            onCreated = onCreated
        )
    }

    fun createCustomerServiceTicket(
        topic: String,
        description: String,
        onCreated: (SupportTicket) -> Unit
    ) {
        createRoutedSupportTicket(
            category = "Consult",
            issueDetail = "24h Customer Service • ${topic.take(52)}",
            description = description,
            reportedUserId = null,
            assigneeRole = "customer_support",
            onCreated = onCreated
        )
    }

    private fun createRoutedSupportTicket(
        category: String,
        issueDetail: String,
        description: String,
        reportedUserId: String?,
        assigneeRole: String,
        onCreated: (SupportTicket) -> Unit
    ) {
        val profile = _userProfile.value ?: return
        if (description.trim().length < 5) return notify("Please describe your issue (5+ characters)")
        viewModelScope.launch {
            repo.createSupportTicket(
                profile = profile,
                category = category,
                issueDetail = issueDetail.ifBlank { category },
                description = description,
                reportedUserId = reportedUserId,
                assigneeRole = assigneeRole
            )
                .onSuccess { ticket ->
                    val destLabel = if (assigneeRole == "customer_support") {
                        "24h Customer Service Team"
                    } else {
                        "CEO / Admin Panel"
                    }
                    notify("Ticket ${ticket.ticketNumber} sent directly to $destLabel")
                    onCreated(ticket)
                }
                .onFailure { notify("Could not submit ticket: ${it.localizedMessage}") }
        }
    }

    fun purchaseGuardianTier(
        tierId: String,
        tierTitle: String,
        costCoins: Long,
        targetHost: PublicProfile?
    ) {
        viewModelScope.launch {
            repo.purchaseGuardianTierAtomic(
                tierId = tierId,
                tierTitle = tierTitle,
                costCoins = costCoins,
                targetHostUid = targetHost?.userId,
                targetHostName = targetHost?.displayName
            )
                .onSuccess {
                    val hostText = targetHost?.displayName?.let { " for $it" }.orEmpty()
                    notify("$tierTitle activated$hostText! Badge added to Backpack.")
                }
                .onFailure {
                    notify(it.localizedMessage ?: "Could not activate Guardian tier")
                }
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

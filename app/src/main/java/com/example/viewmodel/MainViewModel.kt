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

    private val handledAcceptedPkIds = mutableSetOf<String>()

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
        sessionJobs += collectSafe("notifications", repo.observeNotifications(uid)) { _notifications.value = it }
    }

    /** Lazy on-demand PK invitations listener — started only when entering or hosting a Live/Party room. */
    fun ensurePkInvitationsStarted() {
        if (pkStreamStarted) return
        pkStreamStarted = true
        sessionJobs += collectSafe("pkInvitations", repo.observePkInvitations()) { invites ->
            _pkInvitations.value = invites
            val myHostedRoom = activeObservedRoom?.takeIf { it.hostUid == uid && it.status == "live" }
                ?: _myHostRooms.value.firstOrNull { it.hostUid == uid && it.status == "live" }
            if (myHostedRoom != null && !myHostedRoom.pkActive) {
                val newlyAccepted = invites.firstOrNull { inv ->
                    inv.fromUid == uid &&
                        inv.status == "accepted" &&
                        inv.targetUid.isNotBlank() &&
                        inv.id !in handledAcceptedPkIds &&
                        (inv.fromRoomId == myHostedRoom.id || inv.fromRoomId.isBlank())
                }
                if (newlyAccepted != null) {
                    handledAcceptedPkIds.add(newlyAccepted.id)
                    if (_activeRandomPkSearchId.value == newlyAccepted.id) {
                        _activeRandomPkSearchId.value = null
                    }
                    startPkBattle(
                        room = myHostedRoom,
                        opponentUid = newlyAccepted.targetUid,
                        opponentName = newlyAccepted.targetName.ifBlank { "PK Challenger" },
                        opponentAvatar = newlyAccepted.targetAvatar?.takeIf { it.isNotBlank() },
                        durationSeconds = newlyAccepted.durationSeconds,
                        opponentRoomId = newlyAccepted.targetRoomId.takeIf { it.isNotBlank() },
                        pkMode = newlyAccepted.mode
                    )
                }
            }
            val currentSearchId = _activeRandomPkSearchId.value
            if (currentSearchId != null) {
                val searchObj = invites.firstOrNull { it.id == currentSearchId }
                if (searchObj != null && searchObj.status != "searching") {
                    _activeRandomPkSearchId.value = null
                }
            }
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
        sessionJobs += collectSafe("blockedUsers", repo.observeBlockedUsers(uid)) { _blockedUsers.value = it }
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

        val preGenRoomId = "room_${java.util.UUID.randomUUID().toString().replace("-", "").take(16)}"
        val nowMs = System.currentTimeMillis()
        val effectiveSeats = if (requestedType == "voice_party") seatCount.coerceIn(3, 25) else 0
        val resolvedCoverUri = (coverUri ?: profile.coverUri)?.take(248_000)?.takeIf { it.isNotBlank() }
        val resolvedTitle = title.trim().take(100).ifEmpty { "${profile.displayName.trim().ifBlank { "Lala Host" }}'s Stage" }
        val cleanLalaId = profile.lalaId.replace(Regex("[^0-9]"), "").ifBlank { "5000000" }.take(24)

        val instantRoom = LiveRoom(
            id = preGenRoomId,
            hostUid = uid,
            hostName = profile.displayName.trim().ifBlank { "Lala Host" }.take(60),
            hostLalaId = cleanLalaId,
            hostCountry = (profile.countryName ?: profile.countryCode).trim().ifBlank { "Global" }.take(32),
            title = resolvedTitle,
            description = description,
            category = category.trim().ifBlank { "Chatting" }.take(40),
            language = language.trim().ifBlank { "English" }.take(40),
            roomType = requestedType,
            seatCount = effectiveSeats,
            privateRoom = privateRoom,
            status = "live",
            sessionId = LiveRoomLifecycleEngine.generateSessionId(uid),
            lastHeartbeatMillis = nowMs,
            endedAtMillis = 0L,
            hostStreamingLevel = profile.streamingLevel.coerceIn(1, 25),
            hostFrameId = profile.equippedFrameId?.take(64),
            viewerCount = 0,
            roomTheme = roomTheme,
            roomPassword = roomPassword?.trim()?.take(24)?.takeIf { it.isNotEmpty() },
            videoParty = requestedType == "voice_party" && videoParty,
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

        // Open Live Room / Party Seats IMMEDIATELY (0ms) — never trap the user on an endless loading spinner!
        _minimizedLiveSession.value = null
        activeObservedRoom = instantRoom
        _activeRoomSnapshot.value = instantRoom
        reconnectCoordinator.markSessionActive(instantRoom.id)
        upsertLocalActiveRoom(instantRoom)
        val initialSeats = if (effectiveSeats > 0) {
            buildInitialPartySeats(instantRoom, profile, nowMs)
        } else {
            emptyList()
        }
        observeRoomDetails(instantRoom.id, initialSeats = initialSeats)
        _isStartingLive.value = false
        reconnectCoordinator.releaseRoomLaunchLock()
        onCreated(instantRoom)

        runCatching { joinZegoForRoom(instantRoom, asHost = true) }
        runCatching {
            LiveSessionForegroundService.startOrUpdate(
                context = getApplication(),
                roomTitle = instantRoom.title,
                hostName = instantRoom.hostName,
                isHost = true,
                isParty = instantRoom.roomType == "voice_party",
                cameraOn = instantRoom.roomType == "video" || instantRoom.videoParty,
                micMuted = false
            )
        }
        startHostHeartbeatLoop(instantRoom)

        // Publish live room + seats to Firestore immediately in background with zombie-room race protection
        _liveRoomSyncError.value = null
        pendingLiveSyncRetry = null
        activePublishRoomJob?.cancel()

        suspend fun publishRoomToFirestore(cleanOldSeats: Boolean) {
            if (preGenRoomId in endedRoomIds) return
            if (cleanOldSeats) {
                _myHostRooms.value.filter { it.id != preGenRoomId && it.status.equals("live", ignoreCase = true) }.forEach { oldRoom ->
                    viewModelScope.launch { runCatching { seatLockRepo.cleanupAllRoomSeatsOnClose(oldRoom.id) } }
                }
            }
            val retryDelaysMs = listOf(800L, 1_500L, 2_500L, 4_000L)
            var createResult = repo.createLiveRoom(
                profile = profile,
                title = title,
                description = description,
                category = category,
                language = language,
                roomType = requestedType,
                seatCount = seatCount,
                privateRoom = privateRoom,
                coverUri = resolvedCoverUri,
                coverMode = coverMode,
                allowAudienceGifts = allowAudienceGifts,
                invisibleSpectators = invisibleSpectators,
                micApprovalRequired = micApprovalRequired,
                micRequestScope = micRequestScope,
                roomIntro = roomIntro,
                roomPassword = roomPassword,
                videoParty = videoParty,
                roomTheme = roomTheme,
                preGeneratedRoomId = preGenRoomId,
                initializeSubcollectionsInline = false
            )
            for (backoffMs in retryDelaysMs) {
                if (createResult.isSuccess || preGenRoomId in endedRoomIds) break
                delay(backoffMs)
                if (preGenRoomId in endedRoomIds) return
                createResult = repo.createLiveRoom(
                    profile = profile,
                    title = title,
                    description = description,
                    category = category,
                    language = language,
                    roomType = requestedType,
                    seatCount = seatCount,
                    privateRoom = privateRoom,
                    coverUri = resolvedCoverUri,
                    coverMode = coverMode,
                    allowAudienceGifts = allowAudienceGifts,
                    invisibleSpectators = invisibleSpectators,
                    micApprovalRequired = micApprovalRequired,
                    micRequestScope = micRequestScope,
                    roomIntro = roomIntro,
                    roomPassword = roomPassword,
                    videoParty = videoParty,
                    roomTheme = roomTheme,
                    preGeneratedRoomId = preGenRoomId,
                    initializeSubcollectionsInline = false
                )
            }
            createResult
                .onSuccess { confirmedRoom ->
                    if (preGenRoomId in endedRoomIds) {
                        // Host tapped End Live while Firestore create was still in flight — immediately close it permanently!
                        runCatching {
                            repo.updateLiveRoomHostControls(confirmedRoom.id, status = "ended", durationSeconds = 0)
                            repo.cleanupOtherLiveRoomsForHost(uid, excludeRoomId = null)
                        }
                        return@onSuccess
                    }
                    _liveRoomSyncError.value = null
                    pendingLiveSyncRetry = null
                    if (activeObservedRoom?.id == confirmedRoom.id) {
                        activeObservedRoom = confirmedRoom
                        _activeRoomSnapshot.value = confirmedRoom
                    }
                    upsertLocalActiveRoom(confirmedRoom)
                    repo.initializeLiveRoomSubcollections(confirmedRoom, profile)
                    viewModelScope.launch(Dispatchers.IO) {
                        runCatching { SocialEconomyRepository(getApplication()).updateProfileMediaAndPrivacy(online = true) }
                    }
                    if (!confirmedRoom.privateRoom) {
                        viewModelScope.launch(Dispatchers.IO) {
                            runCatching { repo.notifyFollowersLiveStarted(confirmedRoom) }
                        }
                    }
                }
                .onFailure { err ->
                    if (preGenRoomId in endedRoomIds) return@onFailure
                    val errMsg = err.localizedMessage?.takeIf { it.isNotBlank() } ?: "connection interrupted"
                    Log.w(TAG, "Background live room publish notice: $errMsg")
                    _liveRoomSyncError.value = "Room sync failed ($errMsg). Viewers may not see your room yet."
                    pendingLiveSyncRetry = {
                        activePublishRoomJob = viewModelScope.launch { publishRoomToFirestore(cleanOldSeats = false) }
                    }
                    notify("Live sync failed: $errMsg")
                }
        }

        activePublishRoomJob = viewModelScope.launch {
            publishRoomToFirestore(cleanOldSeats = true)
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

    private fun resolveZegoRoomId(room: LiveRoom): String {
        val oppUid = room.pkOpponentUid?.takeIf { it.isNotBlank() }
        return if (room.pkActive && oppUid != null && room.hostUid.isNotBlank()) {
            LiveRoomLifecycleEngine.buildSharedPkZegoRoomId(room.hostUid, oppUid)
        } else {
            room.id
        }
    }

    private fun joinZegoForRoom(room: LiveRoom, asHost: Boolean) {
        val displayName = _userProfile.value?.displayName ?: "Creator"
        val isVideoRoom = room.roomType == "video" || room.videoParty
        val role = if (asHost) ZegoStreamRole.HOST else ZegoStreamRole.AUDIENCE
        val targetZegoRoomId = resolveZegoRoomId(room)
        zegoManager.joinRoom(
            roomId = targetZegoRoomId,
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
                val hbResult = repo.sendLiveRoomHeartbeat(
                    roomId = room.id,
                    durationSeconds = elapsed,
                    viewerCount = exactActiveViewers
                )
                if (hbResult.isSuccess) {
                    activeHostVerifiedHeartbeats++
                } else {
                    val err = hbResult.exceptionOrNull()
                    val isNotFound = err is FirebaseFirestoreException && err.code == FirebaseFirestoreException.Code.NOT_FOUND
                    if (isNotFound) {
                        pendingLiveSyncRetry?.invoke()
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

    fun kickUserFromRoom(room: LiveRoom, targetUid: String, targetName: String) {
        val actorRole = resolveRoomRole(room)
        val actorPerms = resolveRoomPermissions(room)
        val targetRole = resolveRoomRole(room, targetUid)
        if (!RoomPermissionEngine.canPerform(RoomPermissionAction.KICK_USER, actorRole, actorPerms, targetRole, isCeo)) {
            notify("You do not have permission to kick this user.")
            return
        }
        viewModelScope.launch {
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
            startViewerPresenceLoop(room.id)
            viewModelScope.launch {
                repo.adjustRoomViewerCount(room.id, +1)
                val profile = resolveEffectiveProfile()
                if (profile != null && !room.invisibleSpectators) {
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
                            val prevZegoRoom = prevSnap?.let { resolveZegoRoomId(it) }
                            val nextZegoRoom = resolveZegoRoomId(roomDoc)
                            _activeRoomSnapshot.value = roomDoc
                            if (activeObservedRoom?.id == roomDoc.id) {
                                activeObservedRoom = roomDoc
                            }
                            // Seamlessly bridge BOTH hosts and ALL viewers into the shared ZEGOCLOUD PK channel
                            if (roomDoc.status.equals("live", ignoreCase = true) &&
                                prevSnap != null &&
                                prevZegoRoom != nextZegoRoom &&
                                zegoManager.state.value.activeRoomId != nextZegoRoom
                            ) {
                                runCatching {
                                    joinZegoForRoom(roomDoc, asHost = roomDoc.hostUid == uid)
                                }
                            }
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
                    runCatching { repo.removeRoomViewerPresence(leftId, uid) }
                    runCatching { repo.adjustRoomViewerCount(leftId, -1) }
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
        if (room.hostUid == uid) {
            notify("Cannot send gifts to yourself.")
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
        durationSeconds: Int = 180,
        opponentRoomId: String? = null,
        pkMode: String = "random"
    ) {
        if (room.hostUid != uid) return
        val profile = _userProfile.value ?: return
        viewModelScope.launch {
            repo.startPkBattle(
                roomId = room.id,
                opponentUid = opponentUid,
                opponentName = opponentName,
                opponentAvatar = opponentAvatar,
                durationSeconds = durationSeconds,
                opponentRoomId = opponentRoomId,
                pkMode = pkMode
            )
                .onSuccess {
                    repo.sendRoomMessage(
                        roomId = room.id,
                        profile = profile,
                        text = "⚡ PK Battle started vs $opponentName! Send gifts to help your host win!",
                        type = "system"
                    )
                    notify("PK Battle started vs $opponentName!")
                }
                .onFailure { notify("Could not start PK: ${it.localizedMessage}") }
        }
    }

    fun initiateRandomPkMatch(room: LiveRoom, durationSeconds: Int = 180) {
        if (room.hostUid != uid) return
        viewModelScope.launch {
            repo.startRandomPkSearch(room, durationSeconds)
                .onSuccess { inv ->
                    if (inv.status == "accepted") {
                        _activeRandomPkSearchId.value = null
                        handledAcceptedPkIds.add(inv.id)
                        startPkBattle(
                            room = room,
                            opponentUid = inv.fromUid,
                            opponentName = inv.fromName.ifBlank { "Live Host" },
                            opponentAvatar = inv.fromAvatar?.takeIf { it.isNotBlank() },
                            durationSeconds = inv.durationSeconds,
                            opponentRoomId = inv.fromRoomId.takeIf { it.isNotBlank() },
                            pkMode = "random"
                        )
                    } else {
                        _activeRandomPkSearchId.value = inv.id
                        notify("Matching with a live host...")
                    }
                }
                .onFailure { notify("PK match failed: ${it.localizedMessage}") }
        }
    }

    fun cancelRandomPkMatch() {
        val searchId = _activeRandomPkSearchId.value ?: return
        _activeRandomPkSearchId.value = null
        viewModelScope.launch {
            repo.updatePkInvitationStatus(searchId, "cancelled")
            notify("PK match cancelled")
        }
    }

    fun sendPkInviteToRoom(fromRoom: LiveRoom, targetRoom: LiveRoom, mode: String = "friends", durationSeconds: Int = 180) {
        if (fromRoom.hostUid != uid) return
        viewModelScope.launch {
            repo.sendPkInvitation(fromRoom, targetRoom, mode = mode, durationSeconds = durationSeconds)
                .onSuccess { notify("PK invitation sent to ${targetRoom.hostName}!") }
                .onFailure { notify("Could not send PK invite: ${it.localizedMessage}") }
        }
    }

    fun respondToPkInvite(invite: PkInvitation, myRoom: LiveRoom, accept: Boolean) {
        viewModelScope.launch {
            val nextStatus = if (accept) "accepted" else "declined"
            repo.updatePkInvitationStatus(invite.id, nextStatus)
                .onSuccess {
                    if (accept) {
                        handledAcceptedPkIds.add(invite.id)
                        startPkBattle(
                            room = myRoom,
                            opponentUid = invite.fromUid,
                            opponentName = invite.fromName.ifBlank { "PK Host" },
                            opponentAvatar = invite.fromAvatar?.takeIf { it.isNotBlank() },
                            durationSeconds = invite.durationSeconds,
                            opponentRoomId = invite.fromRoomId.takeIf { it.isNotBlank() },
                            pkMode = invite.mode
                        )
                    } else {
                        notify("Declined PK request from ${invite.fromName}")
                    }
                }
                .onFailure { notify("Could not respond to PK request") }
        }
    }

    fun boostPkFlower(room: LiveRoom, forHost: Boolean = true, delta: Int = 10) {
        val profile = _userProfile.value ?: return
        viewModelScope.launch {
            repo.boostPkScore(room.id, forHost = forHost, delta = delta)
                .onSuccess {
                    val oppRoomId = room.pkOpponentRoomId
                    if (!oppRoomId.isNullOrBlank() && oppRoomId != room.id) {
                        repo.boostPkScore(oppRoomId, forHost = !forHost, delta = delta)
                    }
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
            if (room.pkActive) {
                repo.endPkBattle(room.id).onSuccess { notify("PK Battle Ended") }
            } else {
                repo.updateLiveRoomHostControls(room.id, pkActive = true)
                    .onSuccess { notify("PK Battle Started!") }
            }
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
                runCatching { seatLockRepo.cleanupAllRoomSeatsOnClose(room.id) }
                var closeSuccess = false
                for (attempt in 1..3) {
                    val res = if (hostProfile != null) {
                        repo.endLiveRoomWithBroadcast(room.id, hostProfile, durationSeconds)
                    } else {
                        repo.updateLiveRoomHostControls(room.id, status = "ended", pkActive = false, durationSeconds = durationSeconds)
                    }
                    if (res.isSuccess) {
                        closeSuccess = true
                        break
                    }
                    delay(1_000L * attempt)
                }
                if (!closeSuccess) {
                    runCatching {
                        repo.updateLiveRoomHostControls(room.id, status = "ended", pkActive = false, durationSeconds = durationSeconds)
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

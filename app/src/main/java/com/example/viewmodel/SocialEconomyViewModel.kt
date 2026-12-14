package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.example.data.media.FirebaseMediaRepository
import com.example.data.media.MediaFolder
import com.example.data.media.MediaUploadState
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class GiftAnimationEvent(
    val id: String,
    val senderName: String,
    val receiverName: String,
    val giftName: String,
    val giftEmoji: String,
    val giftCategory: String,
    val quantity: Int,
    val totalCoins: Int,
    val animationUrl: String? = null,
    val isAnimated: Boolean = false,
    val hasSound: Boolean = false,
    val soundUrl: String? = null
)

class SocialEconomyViewModel(
    application: Application,
    val currentUid: String
) : AndroidViewModel(application) {

    private val repo = SocialEconomyRepository(application)
    private val mediaRepo = FirebaseMediaRepository(application)

    private val _mediaUploadState = MutableStateFlow<MediaUploadState>(MediaUploadState.Idle)
    val mediaUploadState: StateFlow<MediaUploadState> = _mediaUploadState.asStateFlow()

    fun clearMediaUploadState() { _mediaUploadState.value = MediaUploadState.Idle }

    private val _publicProfiles = MutableStateFlow<List<PublicProfile>>(emptyList())
    val publicProfiles: StateFlow<List<PublicProfile>> = _publicProfiles.asStateFlow()

    private val _follows = MutableStateFlow<List<FollowEdge>>(emptyList())
    val follows: StateFlow<List<FollowEdge>> = _follows.asStateFlow()

    private val _friendRequests = MutableStateFlow<List<FriendRequest>>(emptyList())
    val friendRequests: StateFlow<List<FriendRequest>> = _friendRequests.asStateFlow()

    private val _friendships = MutableStateFlow<List<Friendship>>(emptyList())
    val friendships: StateFlow<List<Friendship>> = _friendships.asStateFlow()

    private val _myVisitors = MutableStateFlow<List<ProfileVisitRecord>>(emptyList())
    val myVisitors: StateFlow<List<ProfileVisitRecord>> = _myVisitors.asStateFlow()

    private val _callSessions = MutableStateFlow<List<CallSession>>(emptyList())
    val callSessions: StateFlow<List<CallSession>> = _callSessions.asStateFlow()

    private val _activeCall = MutableStateFlow<CallSession?>(null)
    val activeCall: StateFlow<CallSession?> = _activeCall.asStateFlow()

    private val _giftCatalog = MutableStateFlow<List<GiftCenterItem>>(SocialEconomyCatalogs.defaultGiftCatalog)
    val giftCatalog: StateFlow<List<GiftCenterItem>> = _giftCatalog.asStateFlow()

    private val _giftTransactions = MutableStateFlow<List<GiftTransaction>>(emptyList())
    val giftTransactions: StateFlow<List<GiftTransaction>> = _giftTransactions.asStateFlow()

    private val _myDiamondLedger = MutableStateFlow<List<DiamondLedgerEntry>>(emptyList())
    val myDiamondLedger: StateFlow<List<DiamondLedgerEntry>> = _myDiamondLedger.asStateFlow()

    private val _agencyCommissions = MutableStateFlow<List<AgencyCommissionRecord>>(emptyList())
    val agencyCommissions: StateFlow<List<AgencyCommissionRecord>> = _agencyCommissions.asStateFlow()

    private val _agencyJoinRequests = MutableStateFlow<List<AgencyJoinRequest>>(emptyList())
    val agencyJoinRequests: StateFlow<List<AgencyJoinRequest>> = _agencyJoinRequests.asStateFlow()

    private val _platformFinance = MutableStateFlow(PlatformFinanceSummary())
    val platformFinance: StateFlow<PlatformFinanceSummary> = _platformFinance.asStateFlow()

    private val _verifiedAgencyPreview = MutableStateFlow<AgentProfile?>(null)
    val verifiedAgencyPreview: StateFlow<AgentProfile?> = _verifiedAgencyPreview.asStateFlow()

    private val _latestGiftEffect = MutableStateFlow<GiftAnimationEvent?>(null)
    val latestGiftEffect: StateFlow<GiftAnimationEvent?> = _latestGiftEffect.asStateFlow()

    private val _snackbar = MutableStateFlow<String?>(null)
    val snackbar: StateFlow<String?> = _snackbar.asStateFlow()

    /** Incoming call waiting for current user to Accept or Reject (ignores stale >60s crashed rings). */
    val incomingRingingCall: StateFlow<CallSession?> = _callSessions.map { list ->
        val nowMs = com.example.data.live.LiveRoomLifecycleEngine.calibratedNowMillis()
        list.firstOrNull { call ->
            if (call.calleeUid != currentUid || call.status != "ringing") return@firstOrNull false
            val tsSec = call.updatedAt?.seconds ?: call.createdAt?.seconds ?: 0L
            if (tsSec <= 0L) true
            else (nowMs - (tsSec * 1000L)) in -30_000L..65_000L
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _isLoadingMoreProfiles = MutableStateFlow(false)
    val isLoadingMoreProfiles: StateFlow<Boolean> = _isLoadingMoreProfiles.asStateFlow()

    private val _isSendingGift = MutableStateFlow(false)
    val isSendingGift: StateFlow<Boolean> = _isSendingGift.asStateFlow()

    private val giftSendInFlight = java.util.concurrent.atomic.AtomicBoolean(false)
    private val pendingGiftAnimations = ArrayDeque<GiftAnimationEvent>()
    private val shownGiftAnimationIds = LinkedHashSet<String>()

    private val sessionJobs = mutableListOf<kotlinx.coroutines.Job>()
    private var socialGraphStarted = false
    private var economyHistoryStarted = false
    private var agencySocialStarted = false

    init {
        // Keep ONLY 4 essential social streams at launch to prevent Firestore congestion
        sessionJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observePublicProfiles().resilient("publicProfiles", emptyList()) }
                .collect { _publicProfiles.value = it }
        }
        sessionJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeAllFollows(currentUid).resilient("follows", emptyList()) }
                .collect { _follows.value = it }
        }
        sessionJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeCallSessions(currentUid).resilient("callSessions", emptyList()) }
                .collect { sessions ->
                    _callSessions.value = sessions
                    val current = _activeCall.value
                    if (current != null) {
                        val refreshed = sessions.firstOrNull { it.id == current.id }
                        if (refreshed != null && refreshed.status in listOf("ended", "rejected", "missed")) {
                            _activeCall.value = null
                        } else if (refreshed != null) {
                            _activeCall.value = refreshed
                        }
                    }
                }
        }
        sessionJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeGiftCatalog().resilient("giftCatalog", emptyList()) }
                .collect { _giftCatalog.value = it }
        }
    }

    /** Lazy on-demand friends/requests/visitors listeners — started when opening Me, Messages, or Social Directory. */
    fun ensureSocialGraphStarted() {
        if (socialGraphStarted) return
        socialGraphStarted = true
        sessionJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeFriendRequests(currentUid).resilient("friendRequests", emptyList()) }
                .collect { _friendRequests.value = it }
        }
        sessionJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeFriendships(currentUid).resilient("friendships", emptyList()) }
                .collect { _friendships.value = it }
        }
        sessionJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeMyVisitors(currentUid).resilient("visitors", emptyList()) }
                .collect { _myVisitors.value = it }
        }
    }

    /** Lazy on-demand gift history & diamond ledger listeners — started when opening Wallet, Live Summary, or Streamer Center. */
    fun ensureEconomyHistoryStarted() {
        if (economyHistoryStarted) return
        economyHistoryStarted = true
        sessionJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeGiftTransactions().resilient("giftTransactions", emptyList()) }
                .collect { _giftTransactions.value = it }
        }
        sessionJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeMyDiamondLedger(currentUid).resilient("diamondLedger", emptyList()) }
                .collect { _myDiamondLedger.value = it }
        }
    }

    /** Lazy on-demand agency commission & join request listeners — started when opening Agency screens. */
    fun ensureAgencySocialStarted() {
        if (agencySocialStarted) return
        agencySocialStarted = true
        val isCeo = repo.isCurrentUserCeo()
        sessionJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeAgencyCommissions(currentUid, isCeo).resilient("agencyCommissions", emptyList()) }
                .collect { _agencyCommissions.value = it }
        }
        sessionJobs += viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observeAgencyJoinRequests(currentUid, isCeo).resilient("agencyJoinRequests", emptyList()) }
                .collect { _agencyJoinRequests.value = it }
        }
    }

    private var ceoFinanceJob: kotlinx.coroutines.Job? = null

    fun ensureCeoFinanceStarted() {
        if (!repo.isCurrentUserCeo() || ceoFinanceJob != null) return
        ceoFinanceJob = viewModelScope.launch {
            com.example.core.ResilientFlow.run { repo.observePlatformFinance().resilient("platformFinance") }
                .collect { _platformFinance.value = it }
        }
    }

    fun stopAllListeners() {
        sessionJobs.forEach { it.cancel() }
        sessionJobs.clear()
        socialGraphStarted = false
        economyHistoryStarted = false
        agencySocialStarted = false
        ceoFinanceJob?.cancel()
        ceoFinanceJob = null
        _activeCall.value = null
    }

    fun loadMorePublicProfiles() {
        if (_isLoadingMoreProfiles.value) return
        val lastUid = _publicProfiles.value.lastOrNull()?.userId ?: return
        viewModelScope.launch {
            _isLoadingMoreProfiles.value = true
            repo.loadPublicProfilesPage(pageSize = 40L, lastUserId = lastUid)
                .onSuccess { page ->
                    if (page.isNotEmpty()) {
                        val merged = LinkedHashMap<String, PublicProfile>()
                        _publicProfiles.value.forEach { merged[it.userId] = it }
                        page.forEach { merged[it.userId] = it }
                        _publicProfiles.value = merged.values.toList()
                    }
                }
            _isLoadingMoreProfiles.value = false
        }
    }

    fun searchDirectory(query: String, onResults: (List<PublicProfile>) -> Unit = {}) {
        viewModelScope.launch {
            repo.searchPublicProfilesByQuery(query)
                .onSuccess { matches ->
                    if (matches.isNotEmpty()) {
                        val merged = LinkedHashMap<String, PublicProfile>()
                        _publicProfiles.value.forEach { merged[it.userId] = it }
                        matches.forEach { merged[it.userId] = it }
                        _publicProfiles.value = merged.values.toList()
                    }
                    onResults(matches)
                }
                .onFailure { onResults(emptyList()) }
        }
    }

    fun clearSnackbar() { _snackbar.value = null }

    fun clearGiftEffect() {
        val next = synchronized(pendingGiftAnimations) {
            if (pendingGiftAnimations.isNotEmpty()) pendingGiftAnimations.removeFirst() else null
        }
        _latestGiftEffect.value = next
    }

    /** Enqueues a real-time gift animation (deduplicated by transaction ID) for sender, host, and all viewers. */
    fun enqueueRoomGiftAnimation(event: GiftAnimationEvent) {
        val normalizedId = event.id.removePrefix("gm_").trim()
        if (normalizedId.isBlank()) return
        synchronized(pendingGiftAnimations) {
            if (!shownGiftAnimationIds.add(normalizedId)) return
            if (shownGiftAnimationIds.size > 160) {
                val oldest = shownGiftAnimationIds.firstOrNull()
                if (oldest != null) shownGiftAnimationIds.remove(oldest)
            }
            if (_latestGiftEffect.value == null) {
                _latestGiftEffect.value = event.copy(id = normalizedId)
            } else {
                pendingGiftAnimations.addLast(event.copy(id = normalizedId))
            }
        }
    }

    fun clearVerifiedAgency() { _verifiedAgencyPreview.value = null }

    fun syncMyPublicProfile(profile: UserProfile) {
        viewModelScope.launch { repo.syncPublicProfile(profile) }
    }

    fun uploadProfileAvatar(
        uri: Uri,
        previousAvatarUrl: String? = null,
        onUploaded: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            _mediaUploadState.value = MediaUploadState.Preparing("Profile Photo")
            val uploadRes = mediaRepo.uploadPickedImage(
                uri = uri,
                folder = MediaFolder.USER_AVATAR,
                linkedCollection = "users",
                linkedDocId = currentUid,
                linkedField = "avatarUri",
                onProgress = { progress ->
                    _mediaUploadState.value = MediaUploadState.Uploading(progress, "Profile Photo")
                }
            )
            uploadRes.onSuccess { uploaded ->
                val url = uploaded.record.downloadUrl
                repo.updateProfileMediaAndPrivacy(avatarUri = url)
                    .onSuccess {
                        _mediaUploadState.value = MediaUploadState.Success(
                            downloadUrl = url,
                            label = "Profile Photo",
                            deduplicated = uploaded.deduplicated
                        )
                        _snackbar.value = "Profile photo updated in Cloud Storage"
                        onUploaded?.invoke()
                        if (!uploaded.deduplicated && previousAvatarUrl != null && previousAvatarUrl != url) {
                            mediaRepo.deleteStorageObjectByUrlIfOwned(previousAvatarUrl)
                        }
                    }
                    .onFailure { err ->
                        val msg = err.message ?: "Failed to save avatar URL"
                        _mediaUploadState.value = MediaUploadState.Error(msg, "Profile Photo")
                        _snackbar.value = msg
                    }
            }.onFailure { err ->
                val msg = err.message ?: "Failed to upload profile photo"
                _mediaUploadState.value = MediaUploadState.Error(msg, "Profile Photo")
                _snackbar.value = msg
            }
        }
    }

    fun uploadProfileCover(uri: Uri, previousCoverUrl: String? = null) {
        viewModelScope.launch {
            _mediaUploadState.value = MediaUploadState.Preparing("Cover Photo")
            val uploadRes = mediaRepo.uploadPickedImage(
                uri = uri,
                folder = MediaFolder.USER_COVER,
                linkedCollection = "users",
                linkedDocId = currentUid,
                linkedField = "coverUri",
                onProgress = { progress ->
                    _mediaUploadState.value = MediaUploadState.Uploading(progress, "Cover Photo")
                }
            )
            uploadRes.onSuccess { uploaded ->
                val url = uploaded.record.downloadUrl
                repo.updateProfileMediaAndPrivacy(coverUri = url)
                    .onSuccess {
                        _mediaUploadState.value = MediaUploadState.Success(
                            downloadUrl = url,
                            label = "Cover Photo",
                            deduplicated = uploaded.deduplicated
                        )
                        _snackbar.value = "Cover photo updated in Cloud Storage"
                        if (!uploaded.deduplicated && previousCoverUrl != null && previousCoverUrl != url) {
                            mediaRepo.deleteStorageObjectByUrlIfOwned(previousCoverUrl)
                        }
                    }
                    .onFailure { err ->
                        val msg = err.message ?: "Failed to save cover URL"
                        _mediaUploadState.value = MediaUploadState.Error(msg, "Cover Photo")
                        _snackbar.value = msg
                    }
            }.onFailure { err ->
                val msg = err.message ?: "Failed to upload cover photo"
                _mediaUploadState.value = MediaUploadState.Error(msg, "Cover Photo")
                _snackbar.value = msg
            }
        }
    }

    fun updateProfilePrivacyAndPresence(privacy: String? = null, online: Boolean? = null) {
        viewModelScope.launch {
            repo.updateProfileMediaAndPrivacy(profilePrivacy = privacy, online = online)
                .onSuccess { _snackbar.value = "Profile preferences saved" }
                .onFailure { _snackbar.value = it.message ?: "Update failed" }
        }
    }

    fun setOnlinePresence(online: Boolean) {
        if (currentUid.isBlank()) return
        viewModelScope.launch {
            runCatching { repo.updateProfileMediaAndPrivacy(online = online) }
        }
    }

    // --- FOLLOW & FRIENDS ---

    fun followingUids(): Set<String> =
        _follows.value.filter { it.followerUid == currentUid }.map { it.targetUid }.toSet()

    fun followerUids(): Set<String> =
        _follows.value.filter { it.targetUid == currentUid }.map { it.followerUid }.toSet()

    fun friendUids(): Set<String> {
        val explicit = _friendships.value
            .filter { currentUid in it.userUids }
            .mapNotNull { f -> f.userUids.firstOrNull { it != currentUid } }
            .toSet()
        val mutualFollows = followingUids().intersect(followerUids())
        return explicit + mutualFollows
    }

    fun recordProfileVisit(me: UserProfile, targetUid: String) {
        if (targetUid.isBlank() || targetUid == currentUid) return
        viewModelScope.launch {
            repo.recordProfileVisit(me, targetUid)
        }
    }

    fun mutualFriendsWith(otherUid: String): List<PublicProfile> {
        val myFriends = friendUids()
        val theirFriends = _friendships.value
            .filter { otherUid in it.userUids }
            .mapNotNull { f -> f.userUids.firstOrNull { it != otherUid } }
            .toSet()
        val mutualIds = myFriends.intersect(theirFriends)
        return _publicProfiles.value.filter { it.userId in mutualIds }
    }

    fun toggleFollow(me: UserProfile, target: PublicProfile) {
        val isFollowing = target.userId in followingUids()
        val theyFollowMe = target.userId in followerUids()
        viewModelScope.launch {
            repo.toggleFollow(me, target, isFollowing)
                .onSuccess { nowFollowing ->
                    _snackbar.value = when {
                        nowFollowing && theyFollowMe -> "You and ${target.displayName} are now Friends!"
                        nowFollowing -> "Following ${target.displayName}"
                        else -> "Unfollowed ${target.displayName}"
                    }
                }
                .onFailure { _snackbar.value = it.message ?: "Follow action failed" }
        }
    }

    fun sendFriendRequest(me: UserProfile, target: PublicProfile) {
        viewModelScope.launch {
            repo.sendFriendRequest(me, target)
                .onSuccess { _snackbar.value = "Friend request sent to ${target.displayName}" }
                .onFailure { _snackbar.value = it.message ?: "Could not send friend request" }
        }
    }

    fun respondFriendRequest(request: FriendRequest, accept: Boolean, myFriendsCount: Int) {
        viewModelScope.launch {
            repo.respondFriendRequest(request, accept, myFriendsCount)
                .onSuccess { _snackbar.value = if (accept) "You are now friends with ${request.fromName}" else "Friend request declined" }
                .onFailure { _snackbar.value = it.message ?: "Action failed" }
        }
    }

    fun removeFriend(friendship: Friendship, myFriendsCount: Int) {
        viewModelScope.launch {
            repo.removeFriend(friendship, myFriendsCount)
                .onSuccess { _snackbar.value = "Friend removed" }
                .onFailure { _snackbar.value = it.message ?: "Failed to remove friend" }
        }
    }

    // --- MEDIA POSTS & RICH CHAT ---

    fun publishMediaPost(
        me: UserProfile,
        topicTag: String,
        content: String,
        mediaType: String,
        pickedUris: List<Uri>,
        visibility: String
    ) {
        viewModelScope.launch {
            val savedUris = mutableListOf<String>()
            val maxItems = if (mediaType == "image") 3 else 1
            val itemsToUpload = pickedUris.take(maxItems)
            if (itemsToUpload.isNotEmpty()) {
                _mediaUploadState.value = MediaUploadState.Preparing("Moment Media")
            }
            for ((index, u) in itemsToUpload.withIndex()) {
                val label = if (itemsToUpload.size > 1) "Photo ${index + 1}/${itemsToUpload.size}" else "Moment Media"
                val uploadRes = if (mediaType == "image") {
                    mediaRepo.uploadPickedImage(
                        uri = u,
                        folder = MediaFolder.MOMENT_POST,
                        linkedCollection = "squarePosts",
                        linkedField = "mediaUris",
                        onProgress = { p ->
                            val overall = (index + p) / itemsToUpload.size.toFloat()
                            _mediaUploadState.value = MediaUploadState.Uploading(overall, label)
                        }
                    )
                } else {
                    mediaRepo.uploadPickedVideo(
                        uri = u,
                        folder = MediaFolder.MOMENT_POST,
                        linkedCollection = "squarePosts",
                        linkedField = "mediaUris",
                        onProgress = { p ->
                            _mediaUploadState.value = MediaUploadState.Uploading(p, "Moment Video")
                        }
                    )
                }
                val uploaded = uploadRes.getOrElse { err ->
                    val msg = err.message ?: "Moment media upload failed"
                    _mediaUploadState.value = MediaUploadState.Error(msg, label)
                    _snackbar.value = msg
                    return@launch
                }
                savedUris.add(uploaded.record.downloadUrl)
            }
            val effectiveMediaType = if (
                mediaType == "video" &&
                savedUris.isNotEmpty() &&
                savedUris.all { it.startsWith("data:image/", ignoreCase = true) }
            ) {
                "image"
            } else {
                mediaType
            }
            repo.createMediaPost(me, topicTag, content, effectiveMediaType, savedUris, visibility)
                .onSuccess {
                    if (savedUris.isNotEmpty()) {
                        _mediaUploadState.value = MediaUploadState.Success(savedUris.first(), "Moment")
                    }
                    _snackbar.value = "Moment published!"
                }
                .onFailure {
                    _mediaUploadState.value = MediaUploadState.Error(it.message ?: "Failed to publish moment", "Moment")
                    _snackbar.value = it.message ?: "Failed to publish moment"
                }
        }
    }

    fun recordPostShare(post: SquarePost) {
        viewModelScope.launch { repo.incrementPostShare(post) }
    }

    fun sendRichMessage(
        convId: String,
        participantUids: List<String>,
        senderName: String,
        text: String,
        msgType: String,
        pickedMediaUri: Uri? = null,
        audioDurationSec: Int = 0
    ) {
        viewModelScope.launch {
            val uploadedUrl = if (pickedMediaUri != null) {
                val label = when (msgType) {
                    "video" -> "Chat Video"
                    "voice" -> "Voice Message"
                    else -> "Chat Photo"
                }
                _mediaUploadState.value = MediaUploadState.Preparing(label)
                val res = when (msgType) {
                    "video" -> mediaRepo.uploadPickedVideo(
                        uri = pickedMediaUri,
                        folder = MediaFolder.CHAT_MEDIA,
                        secondaryScopeId = convId,
                        linkedCollection = "conversations/$convId/messages",
                        linkedField = "mediaUri",
                        onProgress = { p -> _mediaUploadState.value = MediaUploadState.Uploading(p, label) }
                    )
                    "voice" -> mediaRepo.uploadVoiceNote(
                        uri = pickedMediaUri,
                        convId = convId,
                        onProgress = { p -> _mediaUploadState.value = MediaUploadState.Uploading(p, label) }
                    )
                    else -> mediaRepo.uploadPickedImage(
                        uri = pickedMediaUri,
                        folder = MediaFolder.CHAT_MEDIA,
                        secondaryScopeId = convId,
                        linkedCollection = "conversations/$convId/messages",
                        linkedField = "mediaUri",
                        onProgress = { p -> _mediaUploadState.value = MediaUploadState.Uploading(p, label) }
                    )
                }
                res.getOrElse { err ->
                    val msg = err.message ?: "Failed to upload $label"
                    _mediaUploadState.value = MediaUploadState.Error(msg, label)
                    _snackbar.value = msg
                    return@launch
                }.record.downloadUrl
            } else {
                null
            }
            repo.sendRichDirectMessage(
                convId = convId,
                participantUids = participantUids,
                senderName = senderName,
                text = text,
                msgType = msgType,
                mediaUri = uploadedUrl,
                audioDurationSec = audioDurationSec
            )
                .onSuccess {
                    if (uploadedUrl != null) {
                        _mediaUploadState.value = MediaUploadState.Success(uploadedUrl, "Chat Media")
                    }
                }
                .onFailure { _snackbar.value = it.message ?: "Message failed" }
        }
    }

    fun setTyping(convId: String, isTyping: Boolean) {
        viewModelScope.launch { repo.updateTypingStatus(convId, isTyping) }
    }

    fun markDelivered(convId: String, messageIds: List<String>) {
        if (messageIds.isEmpty()) return
        viewModelScope.launch { repo.markMessagesDelivered(convId, messageIds) }
    }

    fun markRead(convId: String, participantUids: List<String>, unreadMessageIds: List<String> = emptyList()) {
        viewModelScope.launch { repo.markConversationRead(convId, participantUids, unreadMessageIds) }
    }

    fun deleteMessage(convId: String, msgId: String) {
        viewModelScope.launch {
            repo.deleteDirectMessage(convId, msgId)
                .onSuccess { _snackbar.value = "Message deleted" }
                .onFailure { _snackbar.value = it.message ?: "Delete failed" }
        }
    }

    // --- AUDIO & VIDEO CALLS (WITH ADMIN SECURITY & REAL-TIME COIN BILLING) ---

    fun initiateCall(
        me: UserProfile,
        calleeUid: String,
        calleeName: String,
        callType: String,
        appSettings: AppSettings = AppSettings()
    ) {
        viewModelScope.launch {
            val isMutual = calleeUid in friendUids()
            repo.startCall(
                me = me,
                calleeUid = calleeUid,
                calleeName = calleeName,
                callType = callType,
                appSettings = appSettings,
                isMutualFriend = isMutual
            )
                .onSuccess { session -> _activeCall.value = session }
                .onFailure { _snackbar.value = it.message ?: "Unable to place call" }
        }
    }

    fun acceptIncomingCall(call: CallSession) {
        viewModelScope.launch {
            repo.updateCallStatus(call, "active", 0)
                .onSuccess { _activeCall.value = call.copy(status = "active") }
                .onFailure { _snackbar.value = it.message ?: "Failed to answer call" }
        }
    }

    fun rejectIncomingCall(call: CallSession) {
        viewModelScope.launch {
            repo.updateCallStatus(call, "rejected", 0, endedByUid = currentUid, endReason = "rejected")
            if (_activeCall.value?.id == call.id) _activeCall.value = null
        }
    }

    fun chargeActiveCallInterval(
        call: CallSession,
        minuteIndex: Int,
        onBalanceExhausted: () -> Unit = {},
        onCoinsCharged: () -> Unit = {}
    ) {
        if (call.callerUid != currentUid || call.status != "active") return
        viewModelScope.launch {
            repo.chargeCallInterval(call, minuteIndex)
                .onSuccess { tick ->
                    if (tick.insufficientBalance) {
                        _snackbar.value = "Call ended: insufficient coins for next minute."
                        endActiveCall(
                            durationSeconds = ((minuteIndex - 1).coerceAtLeast(0)) * 60,
                            reason = "insufficient_coins"
                        )
                        onBalanceExhausted()
                    } else {
                        _activeCall.value = _activeCall.value?.let { cur ->
                            if (cur.id == call.id) {
                                cur.copy(
                                    billedMinutes = tick.billedMinutes,
                                    totalCoinsCharged = tick.totalCoinsCharged,
                                    receiverDiamondsAwarded = tick.receiverDiamondsAwarded
                                )
                            } else cur
                        }
                        if (tick.chargedCoins > 0L) {
                            onCoinsCharged()
                        }
                    }
                }
                .onFailure { err ->
                    _snackbar.value = err.message ?: "Call billing error"
                }
        }
    }

    fun endActiveCall(durationSeconds: Int, reason: String? = null) {
        val call = _activeCall.value ?: return
        val endStatus = if (call.status == "ringing" && call.callerUid == currentUid) "missed" else "ended"
        _activeCall.value = null
        viewModelScope.launch {
            repo.updateCallStatus(
                call = call,
                newStatus = endStatus,
                durationSeconds = durationSeconds,
                endedByUid = currentUid,
                endReason = reason ?: endStatus
            )
        }
    }

    // --- PARTY ROOM ENHANCEMENTS ---

    fun requestMic(room: LiveRoom, userLabel: String) {
        viewModelScope.launch {
            repo.requestPartyMic(room, userLabel)
                .onSuccess { _snackbar.value = "Microphone request sent to host" }
                .onFailure { _snackbar.value = it.message ?: "Mic request failed" }
        }
    }

    fun toggleModerator(room: LiveRoom, targetUid: String) {
        viewModelScope.launch {
            repo.toggleRoomModerator(room, targetUid)
                .onSuccess { _snackbar.value = "Room moderator list updated" }
                .onFailure { _snackbar.value = it.message ?: "Failed to update moderator" }
        }
    }

    fun savePartyRoomSettings(room: LiveRoom, theme: String, password: String, videoParty: Boolean) {
        viewModelScope.launch {
            repo.updatePartyRoomSettings(room, theme, password, videoParty)
                .onSuccess { _snackbar.value = "Party room settings saved" }
                .onFailure { _snackbar.value = it.message ?: "Save failed" }
        }
    }

    // --- GIFT CENTER, LEADERBOARDS & CONVERSION ---

    fun sendGift(
        sender: UserProfile,
        receiverUid: String,
        receiverName: String,
        gift: GiftCenterItem,
        quantity: Int,
        roomId: String?,
        settings: AppSettings,
        levelThresholds: List<Long> = com.example.data.level.LevelProgressionEngine.defaultWealthThresholds(),
        charmThresholds: List<Long> = com.example.data.level.LevelProgressionEngine.defaultCharmThresholds(),
        sourceType: String = "live_gift",
        onSuccess: ((GiftTransaction) -> Unit)? = null
    ) {
        if (receiverUid.isBlank()) {
            _snackbar.value = "Select a recipient first."
            return
        }
        if (quantity !in 1..WalletEconomyCalculator.MAX_GIFT_QUANTITY) {
            _snackbar.value = "Invalid gift quantity."
            return
        }
        // Atomic compareAndSet prevents rapid double-tap race conditions from issuing duplicate transactions
        if (!giftSendInFlight.compareAndSet(false, true)) {
            _snackbar.value = "Processing previous gift..."
            return
        }
        val attemptKey = java.util.UUID.randomUUID().toString().replace("-", "").take(20)
        viewModelScope.launch {
            _isSendingGift.value = true
            try {
                repo.sendGiftWithEconomy(
                    sender = sender,
                    receiverUid = receiverUid,
                    receiverName = receiverName,
                    gift = gift,
                    quantity = quantity,
                    roomId = roomId,
                    settings = settings,
                    levelThresholds = levelThresholds,
                    charmThresholds = charmThresholds,
                    idempotencyKey = attemptKey,
                    sourceType = sourceType
                )
                    .onSuccess { tx ->
                        onSuccess?.invoke(tx)
                        enqueueRoomGiftAnimation(
                            GiftAnimationEvent(
                                id = tx.id,
                                senderName = tx.senderName,
                                receiverName = tx.receiverName,
                                giftName = tx.giftName,
                                giftEmoji = tx.giftEmoji,
                                giftCategory = tx.giftCategory,
                                quantity = tx.quantity,
                                totalCoins = tx.coinsSpent,
                                animationUrl = gift.animationUrl,
                                isAnimated = gift.isAnimated ||
                                    tx.giftCategory.equals("Animated", ignoreCase = true) ||
                                    tx.giftCategory.equals("Luxury", ignoreCase = true) ||
                                    tx.giftCategory.equals("Royal", ignoreCase = true) ||
                                    tx.giftCategory.equals("Vehicle", ignoreCase = true),
                                hasSound = gift.hasSound ||
                                    tx.giftCategory.equals("Voice", ignoreCase = true) ||
                                    !gift.soundUrl.isNullOrBlank(),
                                soundUrl = gift.soundUrl
                            )
                        )
                        val agencyNote = if (tx.agencyCommissionPoints > 0) " • Agency +${tx.agencyCommissionPoints} (${tx.agencyCommissionRate}%)" else ""
                        _snackbar.value = "Sent ${tx.giftEmoji} ${tx.giftName} x${tx.quantity} • Host +${tx.receiverRewardPoints} 💎$agencyNote"
                    }
                    .onFailure { err ->
                        _snackbar.value = when (err) {
                            is WalletEconomyCalculator.DuplicateGiftTransactionException ->
                                "This gift was already processed."
                            else -> err.message?.takeIf { it.isNotBlank() } ?: "Gift send failed. Please try again."
                        }
                    }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _snackbar.value = e.message?.takeIf { it.isNotBlank() } ?: "Gift send interrupted. Please try again."
            } finally {
                _isSendingGift.value = false
                giftSendInFlight.set(false)
            }
        }
    }

    fun ceoSaveGift(
        giftId: String?,
        name: String,
        category: String,
        coinCost: Int,
        emoji: String,
        effectLabel: String,
        enabled: Boolean
    ) {
        viewModelScope.launch {
            repo.ceoUpsertGift(giftId, name, category, coinCost, emoji, effectLabel, enabled)
                .onSuccess { _snackbar.value = "Gift \"$name\" saved to Gift Center" }
                .onFailure { _snackbar.value = it.message ?: "Failed to save gift" }
        }
    }

    fun convertRewardPoints(me: UserProfile, points: Int, settings: AppSettings) {
        viewModelScope.launch {
            repo.convertRewardPointsToCoins(me, points, settings)
                .onSuccess { coins -> _snackbar.value = "Converted $points reward pts into $coins coins!" }
                .onFailure { _snackbar.value = it.message ?: "Conversion failed" }
        }
    }

    fun computeLeaderboard(period: GiftRankingPeriod, senders: Boolean): List<GiftLeaderboardRow> {
        val nowSec = System.currentTimeMillis() / 1000L
        val cutoff = nowSec - period.windowSeconds
        val filtered = _giftTransactions.value.filter { (it.createdAt?.seconds ?: nowSec) >= cutoff }
        return if (senders) {
            filtered.groupBy { it.senderUid }.map { (uid, txs) ->
                GiftLeaderboardRow(
                    uid = uid,
                    displayName = txs.firstOrNull()?.senderName ?: "Supporter",
                    totalVolume = txs.sumOf { it.coinsSpent.toLong() },
                    giftCount = txs.sumOf { it.quantity }
                )
            }.sortedByDescending { it.totalVolume }
        } else {
            filtered.groupBy { it.receiverUid }.map { (uid, txs) ->
                GiftLeaderboardRow(
                    uid = uid,
                    displayName = txs.firstOrNull()?.receiverName ?: "Creator",
                    totalVolume = txs.sumOf { it.receiverRewardPoints.toLong() },
                    giftCount = txs.sumOf { it.quantity }
                )
            }.sortedByDescending { it.totalVolume }
        }
    }

    // --- MY AGENCY & JOIN AGENCY BY CODE ---

    fun verifyAgencyCode(code: String) {
        viewModelScope.launch {
            repo.verifyAgencyCode(code)
                .onSuccess { agency ->
                    _verifiedAgencyPreview.value = agency
                    _snackbar.value = "Verified Agency: ${agency.agencyName} (${agency.inviteCode})"
                }
                .onFailure {
                    _verifiedAgencyPreview.value = null
                    _snackbar.value = it.message ?: "Invalid Agency Code"
                }
        }
    }

    fun clearVerifiedAgencyPreview() {
        _verifiedAgencyPreview.value = null
    }

    fun joinAgencyConfirmed(
        me: UserProfile,
        agency: AgentProfile,
        myOwnAgency: AgentProfile?,
        settings: AppSettings,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repo.joinAgencyConfirmed(me, agency, myOwnAgency, settings)
                .onSuccess {
                    _verifiedAgencyPreview.value = null
                    _snackbar.value = "Congratulations! Welcome to ${agency.agencyName}"
                    onSuccess()
                }
                .onFailure { _snackbar.value = it.message ?: "Unable to join agency" }
        }
    }

    fun submitAgencyRequest(
        me: UserProfile,
        agency: AgentProfile,
        requestType: String,
        note: String,
        settings: AppSettings
    ) {
        viewModelScope.launch {
            repo.submitAgencyRequest(me, agency, requestType, note, settings)
                .onSuccess {
                    _verifiedAgencyPreview.value = null
                    _snackbar.value = "Submitted $requestType request to ${agency.agencyName}"
                }
                .onFailure { _snackbar.value = it.message ?: "Agency request failed" }
        }
    }

    fun reviewAgencyRequest(request: AgencyJoinRequest, approve: Boolean) {
        viewModelScope.launch {
            repo.reviewAgencyRequest(request, approve)
                .onSuccess { _snackbar.value = if (approve) "Approved ${request.userName}" else "Rejected ${request.userName}" }
                .onFailure { _snackbar.value = it.message ?: "Review failed" }
        }
    }

    fun leaveAgencyNow(me: UserProfile) {
        viewModelScope.launch {
            repo.leaveMyAgencyDirectly(me)
                .onSuccess { _snackbar.value = "You have left your agency" }
                .onFailure { _snackbar.value = it.message ?: "Failed to leave agency" }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopAllListeners()
    }

    companion object {
        fun factory(application: Application, uid: String): androidx.lifecycle.ViewModelProvider.Factory =
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                    SocialEconomyViewModel(application, uid) as T
            }
    }
}

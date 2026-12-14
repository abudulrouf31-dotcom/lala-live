package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.*
import com.example.data.chat.ChatDeliveryStateMachine
import com.example.data.chat.ChatDeliveryStatus
import com.example.notifications.AppForegroundTracker
import com.example.notifications.LalaNotificationDispatcher
import com.example.ui.components.*
import com.example.ui.theme.LocalLalaBrand
import com.example.ui.theme.lalaScreenCanvasBrush
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.tasks.await

private val MsgBadgeRed = Color(0xFFFF2B56)

private enum class MessageSubView {
    NONE,
    OFFICIAL_ANNOUNCEMENT,
    ACCOUNT_SECURITY,
    USER_SEARCH,
    CREATE_GROUP
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageScreen(
    currentUid: String,
    notifications: List<AppNotification>,
    officialAnnouncements: List<OfficialAnnouncement>,
    readAnnouncementIds: Set<String>,
    allPublicProfiles: List<PublicProfile>,
    conversations: List<Conversation>,
    activeMessages: List<DirectMessage>,
    messageNotificationsEnabled: Boolean,
    onMarkNotificationRead: (String) -> Unit,
    onMarkAnnouncementsRead: (Set<String>) -> Unit,
    onMarkAllUnreadRead: () -> Unit,
    onEmptyMessageList: () -> Unit,
    onDeleteConversations: (List<String>) -> Unit,
    onToggleMessageNotifications: (Boolean) -> Unit,
    onStartChatWithProfile: (PublicProfile, (Conversation) -> Unit) -> Unit,
    onCreateGroupChat: (String, List<PublicProfile>, (Conversation) -> Unit) -> Unit,
    onOpenConversation: (String) -> Unit,
    onSendDirectMessage: (Conversation, String) -> Unit,
    onSendRichMessage: (Conversation, String, String, Uri?, Int) -> Unit = { conv, text, _, _, _ -> onSendDirectMessage(conv, text) },
    onDeleteMessage: (String, String) -> Unit = { _, _ -> },
    onTypingChanged: (String, Boolean) -> Unit = { _, _ -> },
    onMarkDelivered: (String, List<String>) -> Unit = { _, _ -> },
    onMarkRead: (Conversation, List<String>) -> Unit = { _, _ -> },
    onStartAudioCall: (String, String) -> Unit = { _, _ -> },
    onStartVideoCall: (String, String) -> Unit = { _, _ -> },
    onBlockUser: (String, String, String?) -> Unit,
    onClearChat: (String) -> Unit = {},
    onReportUser: (String, String) -> Unit,
    onNavigateAnnouncementTarget: (String) -> Unit,
    onOpenHelpCenter: () -> Unit,
    initialOpenConvId: String? = null,
    initialOpenConversation: Conversation? = null,
    onConsumedInitialOpenConv: () -> Unit = {},
    mutualFriendUids: Set<String> = emptySet(),
    followingUids: Set<String> = emptySet(),
    onToggleFollow: (PublicProfile) -> Unit = {},
    rooms: List<LiveRoom> = emptyList(),
    onOpenRoom: (LiveRoom) -> Unit = {},
    newFollowersCount: Int = 0,
    activePartyCount: Int = 0,
    onOpenFriendsList: () -> Unit = {},
    onOpenEventCenter: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenPartyTab: () -> Unit = {},
    onOpenVideoMatchHub: () -> Unit = {}
) {
    var activeConversation by remember { mutableStateOf<Conversation?>(null) }
    var activeConversationId by rememberSaveable { mutableStateOf<String?>(null) }
    var subView by remember { mutableStateOf(MessageSubView.NONE) }
    var inspectedPeerProfile by remember { mutableStateOf<PublicProfile?>(null) }
    var fetchedChatPeerProfile by remember { mutableStateOf<PublicProfile?>(null) }

    val profilesByUid = remember(allPublicProfiles) {
        allPublicProfiles.associateBy { it.userId }
    }

    // Lazily resolve freshest PublicProfile (live DP, Frame, Levels) when inspecting a user from Inbox/Chat
    val msgContext = LocalContext.current
    LaunchedEffect(inspectedPeerProfile?.userId) {
        val targetUid = inspectedPeerProfile?.userId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val fresh = runCatching {
            val dbId = msgContext.getString(com.example.R.string.firestore_database_id)
            val fs = com.google.firebase.firestore.FirebaseFirestore.getInstance(dbId)
            val snap = fs.collection("publicProfiles").document(targetUid).get().await()
            snap.toObject(PublicProfile::class.java)
        }.getOrNull()
        if (fresh != null && inspectedPeerProfile?.userId == targetUid) {
            inspectedPeerProfile = fresh.copy(userId = targetUid)
        }
    }

    // Open direct chat immediately when navigated from any Profile -> Message button or Notification tap
    LaunchedEffect(initialOpenConvId, initialOpenConversation, conversations) {
        val directObj = initialOpenConversation
        if (directObj != null && directObj.id.isNotBlank()) {
            val matched = conversations.firstOrNull { it.id == directObj.id } ?: directObj
            activeConversation = matched
            activeConversationId = matched.id
            subView = MessageSubView.NONE
            onOpenConversation(matched.id)
            onConsumedInitialOpenConv()
            return@LaunchedEffect
        }
        val targetId = initialOpenConvId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val match = conversations.firstOrNull { it.id == targetId }
        if (match != null) {
            activeConversation = match
            activeConversationId = match.id
            subView = MessageSubView.NONE
            onOpenConversation(match.id)
            onConsumedInitialOpenConv()
        }
    }

    // Restore open chat automatically if configuration changes recreated Compose state
    LaunchedEffect(activeConversationId, conversations) {
        val savedId = activeConversationId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        if (activeConversation == null) {
            conversations.firstOrNull { it.id == savedId }?.let { restored ->
                activeConversation = restored
                onOpenConversation(restored.id)
            }
        }
    }

    val activeConvLive = activeConversation?.let { selected ->
        conversations.firstOrNull { it.id == selected.id } ?: selected
    } ?: activeConversationId?.let { savedId ->
        conversations.firstOrNull { it.id == savedId }
    }

    if (activeConvLive != null) {
        BackHandler {
            onTypingChanged(activeConvLive.id, false)
            activeConversation = null
            activeConversationId = null
        }
    }

    if (activeConvLive != null) {
        val currentConv = activeConvLive
        val peerUid = currentConv.participantUids.firstOrNull { it != currentUid } ?: ""
        LaunchedEffect(peerUid, currentConv.isGroup) {
            if (currentConv.isGroup || peerUid.isBlank()) {
                fetchedChatPeerProfile = null
                return@LaunchedEffect
            }
            val fresh = runCatching {
                val dbId = msgContext.getString(com.example.R.string.firestore_database_id)
                val fs = com.google.firebase.firestore.FirebaseFirestore.getInstance(dbId)
                val snap = fs.collection("publicProfiles").document(peerUid).get().await()
                snap.toObject(PublicProfile::class.java)?.copy(userId = peerUid)
            }.getOrNull()
            if (fresh != null) fetchedChatPeerProfile = fresh
        }
        val peerProfile = profilesByUid[peerUid] ?: fetchedChatPeerProfile?.takeIf { it.userId == peerUid }
        val resolvedPeerName = if (currentConv.isGroup) {
            currentConv.peerName.ifBlank { "Group Chat" }
        } else {
            peerProfile?.displayName?.takeIf { it.isNotBlank() }
                ?: currentConv.peerName.ifBlank { "Lala User" }
        }
        val resolvedPeerLalaId = peerProfile?.lalaId?.takeIf { it.isNotBlank() } ?: currentConv.peerLalaId
        DirectChatView(
            currentUid = currentUid,
            conversation = currentConv.copy(peerName = resolvedPeerName, peerLalaId = resolvedPeerLalaId),
            peerProfile = peerProfile,
            messages = activeMessages,
            onBack = {
                onTypingChanged(currentConv.id, false)
                activeConversation = null
                activeConversationId = null
            },
            onSend = { text -> onSendDirectMessage(currentConv, text) },
            onSendRich = { text, type, uri, durationSec ->
                onSendRichMessage(currentConv, text, type, uri, durationSec)
            },
            onDeleteMessage = { msgId -> onDeleteMessage(currentConv.id, msgId) },
            onTypingChanged = { typing -> onTypingChanged(currentConv.id, typing) },
            onMarkDelivered = { ids -> onMarkDelivered(currentConv.id, ids) },
            onMarkRead = { unreadIds -> onMarkRead(currentConv, unreadIds) },
            onStartAudioCall = { onStartAudioCall(peerUid, resolvedPeerName) },
            onStartVideoCall = { onStartVideoCall(peerUid, resolvedPeerName) },
            onInspectPeerProfile = {
                if (!currentConv.isGroup && peerUid.isNotBlank()) {
                    inspectedPeerProfile = peerProfile ?: PublicProfile(
                        userId = peerUid,
                        displayName = resolvedPeerName,
                        lalaId = resolvedPeerLalaId.orEmpty()
                    )
                }
            },
            onClearChat = { onClearChat(currentConv.id) },
            onBlock = {
                onBlockUser(peerUid, resolvedPeerName, resolvedPeerLalaId)
                onTypingChanged(currentConv.id, false)
                activeConversation = null
                activeConversationId = null
            },
            onReport = { onReportUser(peerUid, "Reported from Direct Message") }
        )
        inspectedPeerProfile?.let { target ->
            val liveTarget = profilesByUid[target.userId]?.takeIf { !it.avatarUri.isNullOrBlank() || target.avatarUri.isNullOrBlank() } ?: target
            LiveUserProfileCardSheet(
                displayName = liveTarget.displayName.ifBlank { "Lala User" },
                numericId = liveTarget.lalaId,
                avatarUri = liveTarget.avatarUri,
                frameId = liveTarget.equippedFrameId,
                countryCode = liveTarget.countryCode,
                countryLabel = liveTarget.countryName ?: "Global",
                wealthLevel = liveTarget.wealthLevel.coerceAtLeast(liveTarget.userLevel),
                charmLevel = liveTarget.charmLevel,
                vipTier = liveTarget.vipTier,
                role = when {
                    liveTarget.bdBadge -> "admin"
                    liveTarget.agencyBadge -> "agent"
                    else -> "user"
                },
                agencyName = liveTarget.agencyName,
                followersCount = liveTarget.followersCount,
                receivedGiftsCount = liveTarget.receivedGiftsCount,
                verified = liveTarget.hasActiveBlueTick(),
                isSelf = liveTarget.userId == currentUid,
                isFollowing = liveTarget.userId in followingUids || liveTarget.userId in mutualFriendUids,
                isHostViewer = false,
                activeLiveRoom = resolveUserActiveLiveRoom(liveTarget.userId, rooms, liveTarget),
                onJoinActiveLiveRoom = { room ->
                    inspectedPeerProfile = null
                    onOpenRoom(room)
                },
                onToggleFollow = { onToggleFollow(liveTarget) },
                onReportUser = { onReportUser(liveTarget.userId, "Reported from profile") },
                onSendGift = {},
                onOpenChat = { inspectedPeerProfile = null },
                onDismiss = { inspectedPeerProfile = null }
            )
        }
        return
    }

    when (subView) {
        MessageSubView.OFFICIAL_ANNOUNCEMENT -> {
            OfficialAnnouncementFeedScreen(
                announcements = officialAnnouncements,
                readAnnouncementIds = readAnnouncementIds,
                onMarkRead = onMarkAnnouncementsRead,
                onActionTarget = { target ->
                    subView = MessageSubView.NONE
                    onNavigateAnnouncementTarget(target)
                },
                onBack = { subView = MessageSubView.NONE }
            )
            return
        }
        MessageSubView.ACCOUNT_SECURITY -> {
            val secNotifs = notifications.filter { it.category == "account_security" }
            AccountSecurityCenterScreen(
                securityNotifications = secNotifs,
                onMarkNotificationRead = onMarkNotificationRead,
                onContactSupport = {
                    subView = MessageSubView.NONE
                    onOpenHelpCenter()
                },
                onBack = { subView = MessageSubView.NONE }
            )
            return
        }
        MessageSubView.USER_SEARCH -> {
            MessageUserSearchScreen(
                currentUid = currentUid,
                allPublicProfiles = allPublicProfiles,
                conversations = conversations,
                followingUids = followingUids,
                onToggleFollow = onToggleFollow,
                onStartChatWithUser = { profile ->
                    onStartChatWithProfile(profile) { openedConv ->
                        subView = MessageSubView.NONE
                        activeConversation = openedConv
                        activeConversationId = openedConv.id
                    }
                },
                onOpenConversation = { conv ->
                    subView = MessageSubView.NONE
                    activeConversation = conv
                    activeConversationId = conv.id
                    onOpenConversation(conv.id)
                },
                onBack = { subView = MessageSubView.NONE }
            )
            return
        }
        MessageSubView.CREATE_GROUP -> {
            CreateGroupChatScreen(
                currentUid = currentUid,
                allPublicProfiles = allPublicProfiles,
                onCreateGroup = { name, members ->
                    onCreateGroupChat(name, members) { openedConv ->
                        subView = MessageSubView.NONE
                        activeConversation = openedConv
                        activeConversationId = openedConv.id
                    }
                },
                onBack = { subView = MessageSubView.NONE }
            )
            return
        }
        MessageSubView.NONE -> Unit
    }

    MessageInboxBody(
        currentUid = currentUid,
        notifications = notifications,
        officialAnnouncements = officialAnnouncements,
        readAnnouncementIds = readAnnouncementIds,
        allPublicProfiles = allPublicProfiles,
        profilesByUid = profilesByUid,
        conversations = conversations,
        mutualFriendUids = mutualFriendUids,
        newFollowersCount = newFollowersCount,
        activePartyCount = activePartyCount,
        messageNotificationsEnabled = messageNotificationsEnabled,
        onMarkNotificationRead = onMarkNotificationRead,
        onMarkAnnouncementsRead = onMarkAnnouncementsRead,
        onMarkAllUnreadRead = onMarkAllUnreadRead,
        onEmptyMessageList = onEmptyMessageList,
        onDeleteConversations = onDeleteConversations,
        onToggleMessageNotifications = onToggleMessageNotifications,
        onStartChatWithProfile = onStartChatWithProfile,
        onOpenConversationObj = { conv ->
            activeConversation = conv
            activeConversationId = conv.id
            onOpenConversation(conv.id)
        },
        onOpenOfficialAnnouncements = { subView = MessageSubView.OFFICIAL_ANNOUNCEMENT },
        onOpenAccountSecurity = { subView = MessageSubView.ACCOUNT_SECURITY },
        onOpenCreateGroup = { subView = MessageSubView.CREATE_GROUP },
        onOpenFriendsList = onOpenFriendsList,
        onOpenEventCenter = onOpenEventCenter,
        onOpenSettings = onOpenSettings,
        onOpenPartyTab = onOpenPartyTab,
        onOpenVideoMatchHub = onOpenVideoMatchHub,
        onInspectUserProfile = { target -> inspectedPeerProfile = target }
    )
    inspectedPeerProfile?.let { target ->
        val liveTarget = profilesByUid[target.userId]?.takeIf { !it.avatarUri.isNullOrBlank() || target.avatarUri.isNullOrBlank() } ?: target
        LiveUserProfileCardSheet(
            displayName = liveTarget.displayName.ifBlank { "Lala User" },
            numericId = liveTarget.lalaId,
            avatarUri = liveTarget.avatarUri,
            frameId = liveTarget.equippedFrameId,
            countryCode = liveTarget.countryCode,
            countryLabel = liveTarget.countryName ?: "Global",
            wealthLevel = liveTarget.wealthLevel.coerceAtLeast(liveTarget.userLevel),
            charmLevel = liveTarget.charmLevel,
            vipTier = liveTarget.vipTier,
            role = when {
                liveTarget.bdBadge -> "admin"
                liveTarget.agencyBadge -> "agent"
                else -> "user"
            },
            agencyName = liveTarget.agencyName,
            followersCount = liveTarget.followersCount,
            receivedGiftsCount = liveTarget.receivedGiftsCount,
            verified = liveTarget.hasActiveBlueTick(),
            isSelf = liveTarget.userId == currentUid,
            isFollowing = liveTarget.userId in followingUids || liveTarget.userId in mutualFriendUids,
            isHostViewer = false,
            activeLiveRoom = resolveUserActiveLiveRoom(liveTarget.userId, rooms, liveTarget),
            onJoinActiveLiveRoom = { room ->
                inspectedPeerProfile = null
                onOpenRoom(room)
            },
            onToggleFollow = { onToggleFollow(liveTarget) },
            onReportUser = { onReportUser(liveTarget.userId, "Reported from inbox profile") },
            onSendGift = {},
            onOpenChat = {
                inspectedPeerProfile = null
                onStartChatWithProfile(liveTarget) { openedConv ->
                    activeConversation = openedConv
                    activeConversationId = openedConv.id
                    onOpenConversation(openedConv.id)
                }
            },
            onDismiss = { inspectedPeerProfile = null }
        )
    }
}

@Composable
private fun OfficialInboxRow(
    iconGradient: List<Color>,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    unreadCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = LalaLuxuryColors.PearlSurface,
        border = BorderStroke(0.8.dp, LalaLuxuryColors.LavenderBorder),
        shadowElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(iconGradient))
                        .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 3.dp, y = (-3).dp)
                            .defaultMinSize(minWidth = 19.dp, minHeight = 19.dp)
                            .clip(CircleShape)
                            .background(MsgBadgeRed)
                            .border(1.2.dp, Color.White, CircleShape)
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (unreadCount > 99) "99+" else "$unreadCount",
                            color = Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = LocalLalaBrand.current.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = LocalLalaBrand.current.accentPillBg
                    ) {
                        Text(
                            text = "Official",
                            color = LocalLalaBrand.current.accentPillText,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.5.dp)
                        )
                    }
                }

                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = LocalLalaBrand.current.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = LocalLalaBrand.current.accentPrimary.copy(alpha = 0.72f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun MoreSheetActionItem(
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = LocalLalaBrand.current.inkPrimary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun DirectChatView(
    currentUid: String,
    conversation: Conversation,
    peerProfile: PublicProfile?,
    messages: List<DirectMessage>,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    onSendRich: (String, String, Uri?, Int) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onTypingChanged: (Boolean) -> Unit,
    onMarkDelivered: (List<String>) -> Unit,
    onMarkRead: (List<String>) -> Unit,
    onStartAudioCall: () -> Unit,
    onStartVideoCall: () -> Unit,
    onInspectPeerProfile: () -> Unit = {},
    onClearChat: () -> Unit = {},
    onBlock: () -> Unit,
    onReport: () -> Unit
) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var showClearChatConfirm by remember { mutableStateOf(false) }
    var showStickers by remember { mutableStateOf(false) }
    var playingChatVideoUrl by remember { mutableStateOf<String?>(null) }
    var previewPhotoUrl by remember { mutableStateOf<String?>(null) }

    // Real Voice Note Recorder state
    val voiceRecorder = remember(context) { VoiceNoteRecorder(context) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var recordingAmplitude by remember { mutableFloatStateOf(0.2f) }
    var voiceErrorHint by remember { mutableStateOf<String?>(null) }

    val startVoiceRecording: () -> Unit = {
        voiceErrorHint = null
        VoicePlaybackManager.stop()
        if (voiceRecorder.start()) {
            isRecordingVoice = true
            recordingSeconds = 0
        } else {
            voiceErrorHint = "Microphone busy or unavailable. Try again."
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceRecording()
        } else {
            voiceErrorHint = "Microphone permission is required to record voice messages."
        }
    }

    // Track active conversation for Phase 1 FCM suppression & clean up recorder/player/typing on leave
    DisposableEffect(conversation.id) {
        AppForegroundTracker.setActiveConversation(conversation.id)
        LalaNotificationDispatcher.cancelForConversation(context, conversation.id)
        onDispose {
            AppForegroundTracker.setActiveConversation(null)
            voiceRecorder.cancel()
            VoicePlaybackManager.stop()
            onTypingChanged(false)
        }
    }

    // Recording timer & live amplitude sampling (auto-stops at 120s)
    LaunchedEffect(isRecordingVoice) {
        while (isRecordingVoice && isActive) {
            recordingSeconds = voiceRecorder.elapsedSeconds()
            recordingAmplitude = voiceRecorder.currentAmplitudeNormalized()
            if (recordingSeconds >= 120) {
                isRecordingVoice = false
                voiceRecorder.stopAndFinalize()?.let { (uri, dur) ->
                    onSendRich("Voice message (${dur}s)", "voice", uri, dur)
                }
                break
            }
            delay(200L)
        }
    }

    // Debounced typing indicator with zero unnecessary writes on mount/keystrokes
    var isLocallyTyping by remember(conversation.id) { mutableStateOf(false) }
    LaunchedEffect(conversation.id, input) {
        if (input.isNotBlank()) {
            if (!isLocallyTyping) {
                isLocallyTyping = true
                onTypingChanged(true)
            }
            delay(3500L)
            if (isLocallyTyping) {
                isLocallyTyping = false
                onTypingChanged(false)
            }
        } else if (isLocallyTyping) {
            isLocallyTyping = false
            onTypingChanged(false)
        }
    }

    // Phase 9: Keep normal chat conversation interface free of unnecessary system messages & duplicates
    val visibleMessages = remember(messages) {
        ChatDeliveryStateMachine.filterUserVisibleChatMessages(messages)
    }

    // Monotonic Delivered -> Seen acknowledgement for incoming peer messages
    LaunchedEffect(conversation.id, visibleMessages) {
        val toDeliver = ChatDeliveryStateMachine.messagesNeedingDeliveredAck(visibleMessages, currentUid)
        if (toDeliver.isNotEmpty()) {
            onMarkDelivered(toDeliver)
        }
        val toRead = ChatDeliveryStateMachine.messagesNeedingReadAck(visibleMessages, currentUid)
        if (toRead.isNotEmpty() || ChatDeliveryStateMachine.isConversationUnread(conversation, currentUid)) {
            onMarkRead(toRead)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSendRich("Sent a photo", "image", uri, 0)
    }
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSendRich("Sent a video", "video", uri, 0)
    }

    val peerIsTyping = conversation.typingUids.any { it != currentUid }
    val peerHasRead = conversation.lastReadBy.any { it != currentUid }
    val isPeerOnline = remember(peerProfile, conversation.isGroup) {
        !conversation.isGroup && ChatDeliveryStateMachine.isEffectivelyOnline(peerProfile)
    }
    val presenceLabel = remember(peerProfile, peerIsTyping, conversation.isGroup) {
        if (conversation.isGroup) {
            if (peerIsTyping) "Someone is typing..." else "${conversation.participantUids.size} members"
        } else {
            ChatDeliveryStateMachine.formatPresenceLabel(peerProfile, peerIsTyping)
        }
    }

    val brand = LocalLalaBrand.current
    val canvasBrush = lalaScreenCanvasBrush()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBrush)
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Surface(color = brand.cardSurface, shadowElevation = 1.dp) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .height(56.dp)
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Back",
                                    tint = brand.inkPrimary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            if (conversation.isGroup) {
                                Box(
                                    modifier = Modifier
                                        .padding(end = 10.dp)
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(brand.accentPrimary, brand.accentSecondary))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Group, contentDescription = "Group chat", tint = Color.White, modifier = Modifier.size(19.dp))
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .padding(end = 10.dp)
                                        .clickable(onClick = onInspectPeerProfile)
                                        .testTag("chat_peer_avatar_tap")
                                ) {
                                    com.example.ui.components.FramedUserAvatar(
                                        avatarUri = peerProfile?.avatarUri,
                                        displayName = conversation.peerName,
                                        frameId = peerProfile?.equippedFrameId,
                                        size = 36.dp,
                                        userLevel = peerProfile?.wealthLevel ?: peerProfile?.userLevel ?: 1,
                                        vipTier = peerProfile?.vipTier ?: 0
                                    )
                                    if (isPeerOnline) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF22C55E))
                                                .border(1.5.dp, brand.cardSurface, CircleShape)
                                        )
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = !conversation.isGroup, onClick = onInspectPeerProfile)
                            ) {
                                Text(
                                    text = conversation.peerName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = brand.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (isPeerOnline || peerIsTyping) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (peerIsTyping) brand.accentPrimary else Color(0xFF22C55E))
                                        )
                                    }
                                    val idTag = conversation.peerLalaId?.takeIf { it.isNotBlank() && !conversation.isGroup }
                                    Text(
                                        text = if (idTag != null) "ID: $idTag • $presenceLabel" else presenceLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isPeerOnline || peerIsTyping) FontWeight.SemiBold else FontWeight.Normal,
                                        color = when {
                                            peerIsTyping -> brand.accentPrimary
                                            isPeerOnline -> Color(0xFF22C55E)
                                            else -> brand.inkMuted
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("chat_peer_presence_label")
                                    )
                                }
                            }
                            if (!conversation.isGroup) {
                                IconButton(
                                    onClick = onStartAudioCall,
                                    modifier = Modifier.size(46.dp).testTag("chat_audio_call_btn")
                                ) {
                                    Icon(Icons.Rounded.Call, contentDescription = "Start Audio Call", tint = Color(0xFF22C55E), modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = onStartVideoCall,
                                    modifier = Modifier.size(46.dp).testTag("chat_video_call_btn")
                                ) {
                                    Icon(Icons.Rounded.Videocam, contentDescription = "Start Video Call", tint = brand.accentPrimary, modifier = Modifier.size(21.dp))
                                }
                            }
                            Box {
                                IconButton(onClick = { showMenu = true }, modifier = Modifier.size(46.dp)) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Chat options", tint = brand.inkPrimary, modifier = Modifier.size(20.dp))
                                }
                                DropdownMenu(
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false },
                                    containerColor = brand.cardSurface,
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Clear Chat", style = MaterialTheme.typography.bodyMedium, color = brand.inkPrimary) },
                                        leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = brand.accentPrimary, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showMenu = false
                                            showClearChatConfirm = true
                                        },
                                        modifier = Modifier.testTag("chat_menu_clear_chat")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Report User", style = MaterialTheme.typography.bodyMedium, color = brand.inkPrimary) },
                                        leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = brand.inkMuted, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showMenu = false
                                            onReport()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Block User", style = MaterialTheme.typography.bodyMedium, color = MsgBadgeRed) },
                                        leadingIcon = { Icon(Icons.Default.Block, contentDescription = null, tint = MsgBadgeRed, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showMenu = false
                                            onBlock()
                                        }
                                    )
                                }
                            }
                        }
                        if (showClearChatConfirm) {
                            AlertDialog(
                                onDismissRequest = { showClearChatConfirm = false },
                                title = { Text("Clear Chat History?", fontWeight = FontWeight.Bold) },
                                text = { Text("All messages in this chat will be cleared from your screen. Any new messages will still appear and be saved.") },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            showClearChatConfirm = false
                                            onClearChat()
                                        },
                                        modifier = Modifier.testTag("chat_clear_confirm_btn")
                                    ) { Text("Clear Chat") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showClearChatConfirm = false }) { Text("Cancel") }
                                }
                            )
                        }
                        HorizontalDivider(color = brand.cardBorder, thickness = 0.8.dp)
                    }
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                if (peerIsTyping) {
                    Surface(
                        color = brand.accentPillBg,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_typing_banner")
                    ) {
                        Text(
                            "${conversation.peerName} is typing...",
                            style = MaterialTheme.typography.labelMedium,
                            color = brand.accentPillText,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                        )
                    }
                }

                val chatScrollState = androidx.compose.foundation.lazy.rememberLazyListState()
                LaunchedEffect(conversation.id, visibleMessages.size) {
                    if (visibleMessages.isNotEmpty()) {
                        chatScrollState.scrollToItem(visibleMessages.lastIndex)
                    }
                }
                LazyColumn(
                    state = chatScrollState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    items(visibleMessages, key = { it.id }) { msg ->
                        val mine = msg.senderUid == currentUid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            if (mine) {
                                IconButton(
                                    onClick = { onDeleteMessage(msg.id) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Delete message",
                                        tint = brand.inkMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            val bubbleShape = if (mine) {
                                RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 5.dp)
                            } else {
                                RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 5.dp, bottomEnd = 18.dp)
                            }
                            Surface(
                                shape = bubbleShape,
                                color = if (mine) Color.Transparent else brand.cardSurface,
                                border = if (mine) null else BorderStroke(0.9.dp, brand.cardBorder),
                                shadowElevation = if (mine) 2.dp else 0.5.dp,
                                modifier = Modifier
                                    .widthIn(max = 268.dp)
                                    .then(
                                        if (mine) {
                                            Modifier.background(
                                                Brush.linearGradient(
                                                    listOf(brand.accentPrimary, brand.accentSecondary)
                                                ),
                                                bubbleShape
                                            )
                                        } else Modifier
                                    )
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                    if (conversation.isGroup && !mine) {
                                        Text(
                                            text = msg.senderName,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = brand.accentPrimary
                                        )
                                        Spacer(Modifier.height(2.dp))
                                    }
                                    when (msg.msgType) {
                                        "image" -> {
                                            if (!msg.mediaUri.isNullOrBlank()) {
                                                LalaAsyncImage(
                                                    model = msg.mediaUri,
                                                    contentDescription = "Chat photo",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(156.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { previewPhotoUrl = msg.mediaUri }
                                                        .testTag("chat_photo_${msg.id}")
                                                )
                                                Spacer(Modifier.height(5.dp))
                                            }
                                            Text(msg.text, color = if (mine) Color.White else brand.inkPrimary, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        "video" -> {
                                            if (!msg.mediaUri.isNullOrBlank()) {
                                                LalaVideoThumbnailCard(
                                                    videoSource = msg.mediaUri,
                                                    badgeLabel = "VIDEO",
                                                    playIconSize = 42.dp,
                                                    onPlayClick = { playingChatVideoUrl = msg.mediaUri },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(156.dp)
                                                        .testTag("chat_video_card_${msg.id}")
                                                )
                                                Spacer(Modifier.height(5.dp))
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.clickable(enabled = !msg.mediaUri.isNullOrBlank()) {
                                                    playingChatVideoUrl = msg.mediaUri
                                                }
                                            ) {
                                                Icon(Icons.Default.PlayCircleFilled, contentDescription = null, tint = if (mine) brand.gold else brand.accentPrimary, modifier = Modifier.size(20.dp))
                                                Text(msg.text, color = if (mine) Color.White else brand.inkPrimary, style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                        "voice" -> {
                                            ChatVoiceMessageBubble(
                                                messageId = msg.id,
                                                audioUrl = msg.mediaUri,
                                                durationSec = msg.audioDurationSec,
                                                fallbackText = msg.text,
                                                isMine = mine
                                            )
                                        }
                                        "sticker" -> {
                                            Text(msg.text, fontSize = 26.sp)
                                        }
                                        else -> {
                                            Text(
                                                text = msg.text,
                                                color = if (mine) Color.White else brand.inkPrimary,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = formatTimestamp(msg.createdAt),
                                            color = if (mine) Color.White.copy(alpha = 0.78f) else brand.inkMuted,
                                            fontSize = 10.sp
                                        )
                                        if (mine) {
                                            val status = ChatDeliveryStateMachine.effectiveReceiptStatus(msg, peerHasRead)
                                            val (label, tint) = when (status) {
                                                ChatDeliveryStatus.READ -> "✓✓ Seen" to Color(0xFF7DD3FC)
                                                ChatDeliveryStatus.DELIVERED -> "✓✓ Delivered" to Color.White.copy(alpha = 0.85f)
                                                ChatDeliveryStatus.SENT -> "✓ Sent" to Color.White.copy(alpha = 0.68f)
                                            }
                                            Text(
                                                text = "• $label",
                                                color = tint,
                                                fontSize = 10.sp,
                                                fontWeight = if (status == ChatDeliveryStatus.READ) FontWeight.Bold else FontWeight.Normal,
                                                modifier = Modifier.testTag("chat_receipt_${msg.id}")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showStickers) {
                    Surface(color = brand.cardSurface) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(SocialEconomyCatalogs.chatStickers) { sticker ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = brand.subtleSurface,
                                    border = BorderStroke(0.7.dp, brand.cardBorder),
                                    modifier = Modifier.clickable {
                                        onSendRich(sticker, "sticker", null, 0)
                                        showStickers = false
                                    }
                                ) {
                                    Text(sticker, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                        }
                    }
                }

                if (!voiceErrorHint.isNullOrBlank()) {
                    Surface(color = MsgBadgeRed.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = voiceErrorHint.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MsgBadgeRed,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                        )
                    }
                }

                // Pro Composer & Media Bar (with Real Voice Recorder)
                Surface(
                    color = brand.cardSurface,
                    border = BorderStroke(0.8.dp, brand.cardBorder),
                    shadowElevation = 4.dp
                ) {
                    Column {
                        if (isRecordingVoice) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("chat_voice_recording_bar"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        voiceRecorder.cancel()
                                        isRecordingVoice = false
                                        recordingSeconds = 0
                                    },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MsgBadgeRed.copy(alpha = 0.16f))
                                        .testTag("chat_voice_cancel_btn")
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Cancel voice recording", tint = MsgBadgeRed)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(MsgBadgeRed)
                                )
                                Text(
                                    text = "Recording ${ChatDeliveryStateMachine.formatVoiceDuration(recordingSeconds)}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = brand.inkPrimary
                                )
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(22.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    for (i in 0 until 8) {
                                        val scale = ((recordingAmplitude * (0.6f + ((i % 3) * 0.25f)))).coerceIn(0.2f, 1f)
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(scale)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(MsgBadgeRed.copy(alpha = 0.85f))
                                        )
                                    }
                                }
                                FilledIconButton(
                                    onClick = {
                                        isRecordingVoice = false
                                        val recorded = voiceRecorder.stopAndFinalize()
                                        recordingSeconds = 0
                                        if (recorded != null) {
                                            val (voiceUri, durSec) = recorded
                                            onSendRich("Voice message (${durSec}s)", "voice", voiceUri, durSec)
                                        } else {
                                            voiceErrorHint = "Voice recording was too short."
                                        }
                                    },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = Color(0xFF159A57),
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .size(46.dp)
                                        .testTag("chat_voice_send_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send voice message", modifier = Modifier.size(18.dp))
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    modifier = Modifier.size(44.dp).testTag("chat_pick_photo_btn")
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = "Send photo", tint = brand.accentPrimary, modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                                    modifier = Modifier.size(44.dp).testTag("chat_pick_video_btn")
                                ) {
                                    Icon(Icons.Rounded.VideoLibrary, contentDescription = "Send video", tint = Color(0xFFF04E78), modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            startVoiceRecording()
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    },
                                    modifier = Modifier.size(44.dp).testTag("chat_record_voice_btn")
                                ) {
                                    Icon(Icons.Rounded.Mic, contentDescription = "Record voice message", tint = Color(0xFF22C55E), modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = { showStickers = !showStickers },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(Icons.Rounded.EmojiEmotions, contentDescription = "Emojis and stickers", tint = brand.gold, modifier = Modifier.size(20.dp))
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = input,
                                    onValueChange = {
                                        if (it.length <= 1000) {
                                            input = it
                                            voiceErrorHint = null
                                        }
                                    },
                                    placeholder = { Text("Write a message...", style = MaterialTheme.typography.bodyMedium, color = brand.inkMuted) },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = brand.inkPrimary),
                                    shape = RoundedCornerShape(22.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = brand.subtleSurface,
                                        unfocusedContainerColor = brand.subtleSurface,
                                        focusedBorderColor = brand.accentPrimary,
                                        unfocusedBorderColor = brand.cardBorder,
                                        focusedTextColor = brand.inkPrimary,
                                        unfocusedTextColor = brand.inkPrimary,
                                        cursorColor = brand.accentPrimary
                                    ),
                                    modifier = Modifier.weight(1f).testTag("chat_message_input")
                                )
                                Spacer(Modifier.width(8.dp))
                                FilledIconButton(
                                    onClick = {
                                        if (input.isNotBlank()) {
                                            onSendRich(input, "text", null, 0)
                                            input = ""
                                            onTypingChanged(false)
                                        }
                                    },
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = brand.accentPrimary,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.size(46.dp).testTag("chat_send_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send direct message", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        playingChatVideoUrl?.let { url ->
            LalaFullScreenVideoDialog(
                videoUrl = url,
                title = "Chat Video",
                onDismiss = { playingChatVideoUrl = null }
            )
        }
        previewPhotoUrl?.let { url ->
            LalaFullScreenImageDialog(
                imageUrl = url,
                onDismiss = { previewPhotoUrl = null }
            )
        }
    }
}

@Composable
private fun MessageInboxContentPlaceholder() {
    // Lightweight empty slot used while AnimatedContent transitions out of DirectChatView
    Spacer(modifier = Modifier.size(0.dp))
}

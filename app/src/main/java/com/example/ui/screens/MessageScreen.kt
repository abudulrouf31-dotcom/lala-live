package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import com.example.ui.theme.LalaLiveTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private val MsgInkPrimary = LalaLuxuryColors.InkPrimary
private val MsgInkSecondary = LalaLuxuryColors.InkSecondary
private val MsgOfficialPillBg = Color(0xFFEDE2FF)
private val MsgOfficialPillText = LalaLuxuryColors.RoyalPurple
private val MsgBadgeRed = Color(0xFFFF2B56)
private val MsgOrangeCircle = Color(0xFFFFA524)
private val MsgCoralCircle = Color(0xFFFF4D67)
private val MsgBrandAccent = LalaLuxuryColors.RoyalPurple
private val MsgChatCanvas = LalaLuxuryColors.LavenderCanvas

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
    onReportUser: (String, String) -> Unit,
    onNavigateAnnouncementTarget: (String) -> Unit,
    onOpenHelpCenter: () -> Unit,
    initialOpenConvId: String? = null,
    onConsumedInitialOpenConv: () -> Unit = {}
) {
    var activeConversation by remember { mutableStateOf<Conversation?>(null) }
    var subView by remember { mutableStateOf(MessageSubView.NONE) }
    var showPlusMenu by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showEmptyConfirm by remember { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var batchDeleteMode by remember { mutableStateOf(false) }
    var selectedConvIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val profilesByUid = remember(allPublicProfiles) {
        allPublicProfiles.associateBy { it.userId }
    }

    LaunchedEffect(initialOpenConvId, conversations) {
        val targetId = initialOpenConvId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val match = conversations.firstOrNull { it.id == targetId }
        if (match != null) {
            activeConversation = match
            onOpenConversation(match.id)
            onConsumedInitialOpenConv()
        }
    }

    val activeConvLive = activeConversation?.let { selected ->
        conversations.firstOrNull { it.id == selected.id } ?: selected
    }

    if (activeConvLive != null) {
        BackHandler {
            onTypingChanged(activeConvLive.id, false)
            activeConversation = null
        }
        val peerUid = activeConvLive.participantUids.firstOrNull { it != currentUid } ?: "peer"
        val peerProfile = profilesByUid[peerUid]
        DirectChatView(
            currentUid = currentUid,
            conversation = activeConvLive,
            peerProfile = peerProfile,
            messages = activeMessages,
            onBack = {
                onTypingChanged(activeConvLive.id, false)
                activeConversation = null
            },
            onSend = { text -> onSendDirectMessage(activeConvLive, text) },
            onSendRich = { text, type, uri, durationSec ->
                onSendRichMessage(activeConvLive, text, type, uri, durationSec)
            },
            onDeleteMessage = { msgId -> onDeleteMessage(activeConvLive.id, msgId) },
            onTypingChanged = { typing -> onTypingChanged(activeConvLive.id, typing) },
            onMarkDelivered = { ids -> onMarkDelivered(activeConvLive.id, ids) },
            onMarkRead = { unreadIds -> onMarkRead(activeConvLive, unreadIds) },
            onStartAudioCall = { onStartAudioCall(peerUid, activeConvLive.peerName) },
            onStartVideoCall = { onStartVideoCall(peerUid, activeConvLive.peerName) },
            onBlock = { onBlockUser(peerUid, activeConvLive.peerName, activeConvLive.peerLalaId) },
            onReport = { onReportUser(peerUid, "Reported from Direct Message") }
        )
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
                onStartChatWithUser = { profile ->
                    onStartChatWithProfile(profile) { openedConv ->
                        subView = MessageSubView.NONE
                        activeConversation = openedConv
                    }
                },
                onOpenConversation = { conv ->
                    subView = MessageSubView.NONE
                    activeConversation = conv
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
                    }
                },
                onBack = { subView = MessageSubView.NONE }
            )
            return
        }
        MessageSubView.NONE -> Unit
    }

    val unreadAnnCount = remember(officialAnnouncements, readAnnouncementIds) {
        officialAnnouncements.count { it.id !in readAnnouncementIds }
    }
    val latestAnn = officialAnnouncements.firstOrNull()
    val latestAnnTime = latestAnn?.let { ann ->
        val raw = ann.dateLabel.trim()
        val timePart = raw.substringAfter(" ", "").take(5)
        timePart.ifBlank { formatClockTime(ann.createdAt) }
    }.orEmpty()
    val latestAnnPreview = buildString {
        append(latestAnn?.title ?: "Welcome to Lala Live!")
        if (latestAnnTime.isNotBlank()) append(" · $latestAnnTime")
    }

    val securityNotifs = remember(notifications) {
        notifications.filter { it.category == "account_security" }
    }
    val unreadSecCount = remember(securityNotifs) { securityNotifs.count { !it.read } }
    val latestSec = securityNotifs.firstOrNull()
    val latestSecTime = formatClockTime(latestSec?.createdAt)
    val latestSecHeadline = latestSec?.body?.lineSequence()?.firstOrNull()?.take(34)
        ?: "Your account has been logged in. P..."
    val latestSecPreview = buildString {
        append(latestSecHeadline)
        if (latestSecTime.isNotBlank()) append(" · $latestSecTime")
    }

    val totalUnreadCount = unreadAnnCount + unreadSecCount + conversations.count {
        it.lastSenderUid != null && it.lastSenderUid != currentUid && !it.lastReadBy.contains(currentUid)
    }

    LalaLiveTheme(darkTheme = false) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LalaLuxuryColors.LavenderPageBrush)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Royal Purple → Electric Magenta Wave Header
                LalaRoyalWaveHeader(bottomCornerRadius = 26.dp) {
                    if (batchDeleteMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(
                                onClick = {
                                    batchDeleteMode = false
                                    selectedConvIds = emptySet()
                                }
                            ) {
                                Text("Cancel", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                text = "Select Chats (${selectedConvIds.size})",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            TextButton(
                                onClick = {
                                    selectedConvIds = if (selectedConvIds.size == conversations.size) {
                                        emptySet()
                                    } else {
                                        conversations.map { it.id }.toSet()
                                    }
                                }
                            ) {
                                Text(
                                    text = if (selectedConvIds.size == conversations.size && conversations.isNotEmpty()) "Clear" else "Select All",
                                    color = LalaLuxuryColors.GoldBright,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 10.dp, top = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            LalaCrownedLogoMark(compact = true)

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                LalaGlassCircleIconButton(
                                    icon = Icons.Rounded.Search,
                                    contentDescription = "Search users by ID",
                                    onClick = { subView = MessageSubView.USER_SEARCH },
                                    modifier = Modifier.testTag("message_search_btn")
                                )

                                Box {
                                    LalaGlassCircleIconButton(
                                        icon = Icons.Rounded.Add,
                                        contentDescription = "Create Group or More",
                                        onClick = { showPlusMenu = true },
                                        modifier = Modifier.testTag("message_plus_btn")
                                    )

                                    // Sleek Floating Popover Menu
                                    DropdownMenu(
                                        expanded = showPlusMenu,
                                        onDismissRequest = { showPlusMenu = false },
                                        offset = DpOffset(x = (-6).dp, y = 2.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        containerColor = Color.White,
                                        shadowElevation = 10.dp,
                                        modifier = Modifier
                                            .width(164.dp)
                                            .testTag("message_plus_dropdown")
                                    ) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "Create Group",
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MsgInkPrimary
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Outlined.Group,
                                                    contentDescription = null,
                                                    tint = LalaLuxuryColors.RoyalPurple,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                showPlusMenu = false
                                                subView = MessageSubView.CREATE_GROUP
                                            },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                            modifier = Modifier.height(44.dp).testTag("menu_create_group")
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "More",
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MsgInkPrimary
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Rounded.MoreHoriz,
                                                    contentDescription = null,
                                                    tint = LalaLuxuryColors.RoyalPurple,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            onClick = {
                                                showPlusMenu = false
                                                showMoreSheet = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                            modifier = Modifier.height(44.dp).testTag("menu_more_actions")
                                        )
                                    }
                                }
                            }
                        }

                        // Message Title + Decorative Floating Heart-Envelope Emblem
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Message",
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    modifier = Modifier.testTag("message_screen_title")
                                )
                                Box(
                                    modifier = Modifier
                                        .width(86.dp)
                                        .height(3.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color.White, LalaLuxuryColors.GoldBright, Color.Transparent)
                                            )
                                        )
                                )
                            }

                            // Luminous Envelope-Heart Badge Accent
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, LalaLuxuryColors.GoldBright.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .graphicsLayer { rotationZ = -9f }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFFFFF4FA), Color(0xFFFAD7FF))
                                            )
                                        )
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.MarkEmailRead,
                                            contentDescription = null,
                                            tint = LalaLuxuryColors.RoyalPurple,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Icon(
                                            Icons.Rounded.Favorite,
                                            contentDescription = null,
                                            tint = LalaLuxuryColors.HotPink,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Luminous Pearl-White Lavender-Bordered Message List
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item(key = "pinned_official_announcement") {
                        OfficialInboxRow(
                            iconGradient = listOf(Color(0xFFFFC131), Color(0xFFFF8F1F)),
                            icon = Icons.Rounded.Notifications,
                            title = "Official Announcement",
                            subtitle = latestAnnPreview,
                            unreadCount = unreadAnnCount,
                            onClick = { subView = MessageSubView.OFFICIAL_ANNOUNCEMENT },
                            modifier = Modifier.testTag("message_row_official_announcement")
                        )
                    }

                    item(key = "pinned_account_security") {
                        OfficialInboxRow(
                            iconGradient = listOf(Color(0xFFFF5F7E), Color(0xFFE62E5C)),
                            icon = Icons.Rounded.HealthAndSafety,
                            title = "Account Security Center",
                            subtitle = latestSecPreview,
                            unreadCount = unreadSecCount,
                            onClick = { subView = MessageSubView.ACCOUNT_SECURITY },
                            modifier = Modifier.testTag("message_row_account_security")
                        )
                    }

                    items(conversations, key = { it.id }) { conv ->
                        val isUnread = conv.lastSenderUid != null &&
                            conv.lastSenderUid != currentUid &&
                            !conv.lastReadBy.contains(currentUid)
                        val checked = conv.id in selectedConvIds
                        val timeLabel = formatClockTime(conv.updatedAt)
                        val initials = conv.peerName
                            .trim()
                            .split(" ")
                            .filter { it.isNotBlank() }
                            .take(2)
                            .joinToString("") { it.first().uppercase() }
                            .ifBlank { "L" }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = LalaLuxuryColors.PearlSurface,
                            border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorder),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (batchDeleteMode) {
                                        selectedConvIds = if (checked) selectedConvIds - conv.id else selectedConvIds + conv.id
                                    } else {
                                        activeConversation = conv
                                        onOpenConversation(conv.id)
                                    }
                                }
                                .testTag("conversation_row_${conv.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (batchDeleteMode) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = {
                                            selectedConvIds = if (it) selectedConvIds + conv.id else selectedConvIds - conv.id
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = MsgBrandAccent,
                                            uncheckedColor = Color(0xFFB4A8D6),
                                            checkmarkColor = Color.White
                                        )
                                    )
                                }

                                // Vivid Royal-Purple → Magenta Circular Avatar with optional Unread Dot
                                Box(contentAlignment = Alignment.Center) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(
                                                    if (conv.isGroup) {
                                                        listOf(Color(0xFF5D13E8), Color(0xFFB31DFF))
                                                    } else {
                                                        listOf(Color(0xFF6B18F0), Color(0xFFD91BFF))
                                                    }
                                                )
                                            )
                                            .border(1.2.dp, LalaLuxuryColors.LavenderBorderStrong, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (conv.isGroup) {
                                            Text(
                                                text = initials,
                                                color = Color.White,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        } else {
                                            Text(
                                                text = initials.take(1),
                                                color = Color.White,
                                                fontSize = 17.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                    val convPeerUid = conv.participantUids.firstOrNull { it != currentUid }
                                    val convPeerOnline = !conv.isGroup && convPeerUid != null && profilesByUid[convPeerUid]?.online == true
                                    if (convPeerOnline && !batchDeleteMode) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(13.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF22C55E))
                                                .border(2.dp, Color.White, CircleShape)
                                        )
                                    }
                                    if (isUnread && !batchDeleteMode) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .offset(x = 2.dp, y = (-2).dp)
                                                .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                                                .clip(CircleShape)
                                                .background(MsgBadgeRed)
                                                .border(1.2.dp, Color.White, CircleShape)
                                                .padding(horizontal = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("1", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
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
                                            text = conv.peerName,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MsgInkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (conv.isGroup) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = MsgOfficialPillBg
                                            ) {
                                                Text(
                                                    text = "Group",
                                                    color = MsgOfficialPillText,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.5.dp)
                                                )
                                            }
                                        }
                                    }
                                    val convPeerTypingPreview = conv.typingUids.any { it != currentUid }
                                    Text(
                                        text = if (convPeerTypingPreview) "Typing..." else conv.lastMessage.ifBlank { "Tap to chat" },
                                        fontSize = 12.2.sp,
                                        fontWeight = if (convPeerTypingPreview) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (convPeerTypingPreview) MsgBrandAccent else MsgInkSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    if (timeLabel.isNotBlank()) {
                                        Text(
                                            text = timeLabel,
                                            fontSize = 11.5.sp,
                                            color = LalaLuxuryColors.InkMuted,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = LalaLuxuryColors.RoyalPurple.copy(alpha = 0.65f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Bottom "Chat Freely • Connect • Share • Enjoy" Royal Promo Card
                    item(key = "chat_freely_banner") {
                        Spacer(Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.2.dp, Color(0xAAFFE6A3)),
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF4C11C8), Color(0xFF8B1EF5), Color(0xFFD91BFF))
                                    )
                                )
                                .clickable { subView = MessageSubView.USER_SEARCH }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.18f))
                                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.Send,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Chat Freely",
                                        color = Color.White,
                                        fontSize = 16.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Connect • Share • Enjoy",
                                        color = Color.White.copy(alpha = 0.90f),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Brush.linearGradient(listOf(Color(0xFFFF66B2), Color(0xFFFF2E93))))
                                            .border(1.2.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Forum, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Brush.linearGradient(listOf(Color(0xFF9B4DFF), Color(0xFF5D13E8))))
                                            .border(1.2.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.ChatBubble, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                if (batchDeleteMode) {
                    Surface(
                        color = Color.White,
                        shadowElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Button(
                                enabled = selectedConvIds.isNotEmpty(),
                                onClick = {
                                    onDeleteConversations(selectedConvIds.toList())
                                    selectedConvIds = emptySet()
                                    batchDeleteMode = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MsgBadgeRed),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("batch_delete_confirm_btn")
                            ) {
                                Text(
                                    text = "Delete Selected (${selectedConvIds.size})",
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Sleek Compact White "More" Bottom Sheet
        if (showMoreSheet) {
            ModalBottomSheet(
                onDismissRequest = { showMoreSheet = false },
                containerColor = Color.White,
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                dragHandle = null
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    MoreSheetActionItem(
                        label = "Empty the message list",
                        testTag = "more_empty_list",
                        onClick = {
                            showMoreSheet = false
                            showEmptyConfirm = true
                        }
                    )
                    HorizontalDivider(color = Color(0xFFF2F3F7), thickness = 0.8.dp)
                    MoreSheetActionItem(
                        label = "Set unread messages as read",
                        testTag = "more_mark_all_read",
                        onClick = {
                            showMoreSheet = false
                            onMarkAllUnreadRead()
                        }
                    )
                    HorizontalDivider(color = Color(0xFFF2F3F7), thickness = 0.8.dp)
                    MoreSheetActionItem(
                        label = "Delete chat history in batches",
                        testTag = "more_batch_delete",
                        onClick = {
                            showMoreSheet = false
                            selectedConvIds = emptySet()
                            batchDeleteMode = true
                        }
                    )
                    HorizontalDivider(color = Color(0xFFF2F3F7), thickness = 0.8.dp)
                    MoreSheetActionItem(
                        label = "New Message Notifications",
                        testTag = "more_new_msg_notifs",
                        onClick = {
                            showMoreSheet = false
                            showNotificationsSheet = true
                        }
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(Color(0xFFF5F6FA))
                    )
                    MoreSheetActionItem(
                        label = "Cancel",
                        testTag = "more_cancel",
                        onClick = { showMoreSheet = false }
                    )
                }
            }
        }

        if (showEmptyConfirm) {
            AlertDialog(
                onDismissRequest = { showEmptyConfirm = false },
                containerColor = Color.White,
                title = { Text("Empty the message list?", fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = MsgInkPrimary) },
                text = {
                    Text(
                        "All direct and group conversations will be cleared from your message list.",
                        fontSize = 13.sp,
                        color = MsgInkSecondary
                    )
                },
                dismissButton = {
                    TextButton(onClick = { showEmptyConfirm = false }) {
                        Text("Cancel", color = MsgInkPrimary, fontSize = 13.sp)
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showEmptyConfirm = false
                            onEmptyMessageList()
                        }
                    ) {
                        Text("Empty", color = MsgBadgeRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        if (showNotificationsSheet) {
            NewMessageNotificationsSheet(
                notificationsEnabled = messageNotificationsEnabled,
                unreadCount = totalUnreadCount,
                onToggleNotifications = onToggleMessageNotifications,
                onMarkAllRead = onMarkAllUnreadRead,
                onDismiss = { showNotificationsSheet = false }
            )
        }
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
        shape = RoundedCornerShape(16.dp),
        color = LalaLuxuryColors.PearlSurface,
        border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorder),
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(iconGradient))
                        .border(1.2.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = Color.White,
                        modifier = Modifier.size(23.dp)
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
                        color = MsgInkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MsgOfficialPillBg
                    ) {
                        Text(
                            text = "Official",
                            color = MsgOfficialPillText,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.5.dp)
                        )
                    }
                }

                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MsgInkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = LalaLuxuryColors.RoyalPurple.copy(alpha = 0.65f),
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
            color = MsgInkPrimary,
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
    onBlock: () -> Unit,
    onReport: () -> Unit
) {
    val context = LocalContext.current
    var input by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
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

    // Debounced typing indicator with 3.5s inactivity auto-clear
    LaunchedEffect(input) {
        if (input.isNotBlank()) {
            onTypingChanged(true)
            delay(3500L)
            onTypingChanged(false)
        } else {
            onTypingChanged(false)
        }
    }

    // Monotonic Delivered -> Seen acknowledgement for incoming peer messages
    LaunchedEffect(conversation.id, messages) {
        val toDeliver = ChatDeliveryStateMachine.messagesNeedingDeliveredAck(messages, currentUid)
        if (toDeliver.isNotEmpty()) {
            onMarkDelivered(toDeliver)
        }
        val toRead = ChatDeliveryStateMachine.messagesNeedingReadAck(messages, currentUid)
        if (toRead.isNotEmpty() || currentUid !in conversation.lastReadBy) {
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
    val presenceLabel = remember(peerProfile, peerIsTyping, conversation.isGroup) {
        if (conversation.isGroup) {
            if (peerIsTyping) "Someone is typing..." else "${conversation.participantUids.size} members"
        } else {
            ChatDeliveryStateMachine.formatPresenceLabel(peerProfile, peerIsTyping)
        }
    }
    val isPeerOnline = !conversation.isGroup && peerProfile?.online == true

    LalaLiveTheme(darkTheme = false) {
        Scaffold(
            containerColor = MsgChatCanvas,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Surface(color = Color.White, shadowElevation = 0.5.dp) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .height(54.dp)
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
                                    tint = MsgInkPrimary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = conversation.peerName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MsgInkPrimary,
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
                                                .background(if (peerIsTyping) MsgBrandAccent else Color(0xFF22C55E))
                                        )
                                    }
                                    Text(
                                        text = presenceLabel,
                                        fontSize = 11.sp,
                                        fontWeight = if (isPeerOnline || peerIsTyping) FontWeight.SemiBold else FontWeight.Normal,
                                        color = when {
                                            peerIsTyping -> MsgBrandAccent
                                            isPeerOnline -> Color(0xFF159A57)
                                            else -> MsgInkSecondary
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
                                    modifier = Modifier.size(44.dp).testTag("chat_audio_call_btn")
                                ) {
                                    Icon(Icons.Rounded.Call, contentDescription = "Start Audio Call", tint = Color(0xFF159A57), modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = onStartVideoCall,
                                    modifier = Modifier.size(44.dp).testTag("chat_video_call_btn")
                                ) {
                                    Icon(Icons.Rounded.Videocam, contentDescription = "Start Video Call", tint = MsgBrandAccent, modifier = Modifier.size(21.dp))
                                }
                            }
                            Box {
                                IconButton(onClick = { showMenu = true }, modifier = Modifier.size(44.dp)) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Chat options", tint = MsgInkPrimary, modifier = Modifier.size(20.dp))
                                }
                                DropdownMenu(
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false },
                                    containerColor = Color.White,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Report User", fontSize = 13.5.sp, color = MsgInkPrimary) },
                                        leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = MsgInkSecondary, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showMenu = false
                                            onReport()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Block User", fontSize = 13.5.sp, color = MsgBadgeRed) },
                                        leadingIcon = { Icon(Icons.Default.Block, contentDescription = null, tint = MsgBadgeRed, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showMenu = false
                                            onBlock()
                                        }
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = Color(0xFFEDF0F6), thickness = 0.8.dp)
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
                        color = Color(0xFFEDEFFF),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_typing_banner")
                    ) {
                        Text(
                            "${conversation.peerName} is typing...",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = MsgBrandAccent,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 10.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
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
                                        tint = MsgInkSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (mine) MsgBrandAccent else Color.White,
                                border = if (mine) null else BorderStroke(0.8.dp, Color(0xFFE9EDF5)),
                                modifier = Modifier.widthIn(max = 268.dp)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)) {
                                    if (conversation.isGroup && !mine) {
                                        Text(
                                            text = msg.senderName,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MsgBrandAccent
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
                                            Text(msg.text, color = if (mine) Color.White else MsgInkPrimary, fontSize = 12.5.sp)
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
                                                Icon(Icons.Default.PlayCircleFilled, contentDescription = null, tint = if (mine) Color(0xFFFFDF8E) else MsgBrandAccent, modifier = Modifier.size(20.dp))
                                                Text(msg.text, color = if (mine) Color.White else MsgInkPrimary, fontSize = 12.5.sp)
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
                                                color = if (mine) Color.White else MsgInkPrimary,
                                                fontSize = 13.5.sp,
                                                lineHeight = 18.sp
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
                                            color = if (mine) Color.White.copy(alpha = 0.78f) else MsgInkSecondary,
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
                    Surface(color = Color.White) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(SocialEconomyCatalogs.chatStickers) { sticker ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFF3F5FA),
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
                    Surface(color = Color(0xFFFFF1F2), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = voiceErrorHint.orEmpty(),
                            fontSize = 11.5.sp,
                            color = MsgBadgeRed,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                        )
                    }
                }

                // Crisp Light Composer & Media Bar (with Real Voice Recorder)
                Surface(color = Color.White, shadowElevation = 4.dp) {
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
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFFE4E6))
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
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MsgInkPrimary
                                )
                                // Live amplitude bars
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
                                        .size(44.dp)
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
                                    modifier = Modifier.size(42.dp).testTag("chat_pick_photo_btn")
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = "Send photo", tint = MsgBrandAccent, modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                                    modifier = Modifier.size(42.dp).testTag("chat_pick_video_btn")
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
                                    modifier = Modifier.size(42.dp).testTag("chat_record_voice_btn")
                                ) {
                                    Icon(Icons.Rounded.Mic, contentDescription = "Record voice message", tint = Color(0xFF159A57), modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = { showStickers = !showStickers },
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Icon(Icons.Rounded.EmojiEmotions, contentDescription = "Emojis and stickers", tint = Color(0xFFF59E0B), modifier = Modifier.size(20.dp))
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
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
                                    placeholder = { Text("Write a message...", fontSize = 13.sp, color = MsgInkSecondary) },
                                    singleLine = true,
                                    textStyle = LocalTextStyle.current.copy(fontSize = 13.5.sp, color = MsgInkPrimary),
                                    shape = RoundedCornerShape(22.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color(0xFFF3F5FA),
                                        unfocusedContainerColor = Color(0xFFF3F5FA),
                                        focusedBorderColor = MsgBrandAccent,
                                        unfocusedBorderColor = Color.Transparent,
                                        focusedTextColor = MsgInkPrimary,
                                        unfocusedTextColor = MsgInkPrimary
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
                                        containerColor = MsgBrandAccent,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier.size(44.dp).testTag("chat_send_btn")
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

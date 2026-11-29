package com.example.ui.screens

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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.LalaLiveTheme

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
    onSendRichMessage: (Conversation, String, String, Uri?) -> Unit = { conv, text, _, _ -> onSendDirectMessage(conv, text) },
    onDeleteMessage: (String, String) -> Unit = { _, _ -> },
    onTypingChanged: (String, Boolean) -> Unit = { _, _ -> },
    onMarkRead: (Conversation) -> Unit = {},
    onStartAudioCall: (String, String) -> Unit = { _, _ -> },
    onStartVideoCall: (String, String) -> Unit = { _, _ -> },
    onBlockUser: (String, String, String?) -> Unit,
    onReportUser: (String, String) -> Unit,
    onNavigateAnnouncementTarget: (String) -> Unit,
    onOpenHelpCenter: () -> Unit
) {
    var activeConversation by remember { mutableStateOf<Conversation?>(null) }
    var subView by remember { mutableStateOf(MessageSubView.NONE) }
    var showPlusMenu by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showEmptyConfirm by remember { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var batchDeleteMode by remember { mutableStateOf(false) }
    var selectedConvIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val activeConvLive = activeConversation?.let { selected ->
        conversations.firstOrNull { it.id == selected.id } ?: selected
    }

    if (activeConvLive != null) {
        BackHandler {
            onTypingChanged(activeConvLive.id, false)
            activeConversation = null
        }
        val peerUid = activeConvLive.participantUids.firstOrNull { it != currentUid } ?: "peer"
        DirectChatView(
            currentUid = currentUid,
            conversation = activeConvLive,
            messages = activeMessages,
            onBack = {
                onTypingChanged(activeConvLive.id, false)
                activeConversation = null
            },
            onSend = { text -> onSendDirectMessage(activeConvLive, text) },
            onSendRich = { text, type, uri -> onSendRichMessage(activeConvLive, text, type, uri) },
            onDeleteMessage = { msgId -> onDeleteMessage(activeConvLive.id, msgId) },
            onTypingChanged = { typing -> onTypingChanged(activeConvLive.id, typing) },
            onMarkRead = { onMarkRead(activeConvLive) },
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
                                    Text(
                                        text = conv.lastMessage.ifBlank { "Tap to chat" },
                                        fontSize = 12.2.sp,
                                        color = MsgInkSecondary,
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
    messages: List<DirectMessage>,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    onSendRich: (String, String, Uri?) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onTypingChanged: (Boolean) -> Unit,
    onMarkRead: () -> Unit,
    onStartAudioCall: () -> Unit,
    onStartVideoCall: () -> Unit,
    onBlock: () -> Unit,
    onReport: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var showStickers by remember { mutableStateOf(false) }

    LaunchedEffect(conversation.id, messages.size) {
        onMarkRead()
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSendRich("Sent a photo", "image", uri)
    }
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onSendRich("Sent a video", "video", uri)
    }

    val peerIsTyping = conversation.typingUids.any { it != currentUid }
    val peerHasRead = conversation.lastReadBy.any { it != currentUid }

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
                                .height(50.dp)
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
                                if (conversation.isGroup) {
                                    Text(
                                        text = "${conversation.participantUids.size} members",
                                        fontSize = 11.sp,
                                        color = MsgInkSecondary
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
                    Surface(color = Color(0xFFEDEFFF), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "${conversation.peerName} is typing...",
                            fontSize = 11.5.sp,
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
                                modifier = Modifier.widthIn(max = 264.dp)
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
                                                        .height(140.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                )
                                                Spacer(Modifier.height(5.dp))
                                            }
                                            Text(msg.text, color = if (mine) Color.White else MsgInkPrimary, fontSize = 12.5.sp)
                                        }
                                        "video" -> {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Default.PlayCircleFilled, contentDescription = null, tint = if (mine) Color(0xFFFFDF8E) else MsgBrandAccent, modifier = Modifier.size(22.dp))
                                                Text(msg.text, color = if (mine) Color.White else MsgInkPrimary, fontSize = 13.sp)
                                            }
                                        }
                                        "voice" -> {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = if (mine) Color(0xFFFFDF8E) else Color(0xFF159A57), modifier = Modifier.size(19.dp))
                                                Text(msg.text, color = if (mine) Color.White else MsgInkPrimary, fontSize = 13.sp)
                                            }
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
                                    val receipt = if (mine) {
                                        if (peerHasRead || msg.deliveryStatus == "read") " • ✓✓ Read" else " • ✓ Sent"
                                    } else ""
                                    Text(
                                        text = "${formatTimestamp(msg.createdAt)}$receipt",
                                        color = if (mine) Color.White.copy(alpha = 0.78f) else MsgInkSecondary,
                                        fontSize = 10.sp
                                    )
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
                                        onSendRich(sticker, "sticker", null)
                                        showStickers = false
                                    }
                                ) {
                                    Text(sticker, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                }
                            }
                        }
                    }
                }

                // Crisp Light Composer & Media Bar
                Surface(color = Color.White, shadowElevation = 4.dp) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = "Send photo", tint = MsgBrandAccent, modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.VideoLibrary, contentDescription = "Send video", tint = Color(0xFFF04E78), modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = { onSendRich("🎙️ Voice message (0:05)", "voice", null) },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(Icons.Rounded.Mic, contentDescription = "Send voice message", tint = Color(0xFF159A57), modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = { showStickers = !showStickers },
                                modifier = Modifier.size(40.dp)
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
                                        onTypingChanged(it.isNotBlank())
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
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            FilledIconButton(
                                onClick = {
                                    if (input.isNotBlank()) {
                                        onSendRich(input, "text", null)
                                        input = ""
                                        onTypingChanged(false)
                                    }
                                },
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = MsgBrandAccent,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.size(42.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send direct message", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

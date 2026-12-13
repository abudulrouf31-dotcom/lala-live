package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OutlinedFlag
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.VideoCall
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppNotification
import com.example.data.Conversation
import com.example.data.GlobalUserSearchStore
import com.example.data.OfficialAnnouncement
import com.example.data.PublicProfile
import com.example.ui.components.FramedUserAvatar
import com.example.ui.theme.LocalLalaBrand
import com.example.ui.theme.lalaScreenCanvasBrush
import com.google.firebase.Timestamp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale

private val InboxRed = Color(0xFFFF2B56)

/**
 * Reference-matched light-mode Message Inbox (Ref Screenshot 1):
 * - Top bar: Message | Friends (mutual-friend messages) + Settings icon
 * - Search bar ("Please enter user's name", searches conversations & users by Name or Lala ID) + Filter/Clean icon
 * - 4 circular shortcuts: Lala Team (V), New Follow (count), Interactive, Event Center (red dot)
 * - Pinned rows: My Party Membership (Active: N) & System message (unread count + time)
 * - Real-time Direct Chat list with online green dot, red unread badge (1, 2, 3...), timestamp, and pink intimacy hearts
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MessageInboxBody(
    currentUid: String,
    notifications: List<AppNotification>,
    officialAnnouncements: List<OfficialAnnouncement>,
    readAnnouncementIds: Set<String>,
    allPublicProfiles: List<PublicProfile>,
    profilesByUid: Map<String, PublicProfile>,
    conversations: List<Conversation>,
    mutualFriendUids: Set<String>,
    newFollowersCount: Int,
    activePartyCount: Int,
    messageNotificationsEnabled: Boolean,
    onMarkNotificationRead: (String) -> Unit,
    onMarkAnnouncementsRead: (Set<String>) -> Unit = {},
    onMarkAllUnreadRead: () -> Unit,
    onEmptyMessageList: () -> Unit,
    onDeleteConversations: (List<String>) -> Unit,
    onToggleMessageNotifications: (Boolean) -> Unit,
    onStartChatWithProfile: (PublicProfile, (Conversation) -> Unit) -> Unit,
    onOpenConversationObj: (Conversation) -> Unit,
    onOpenOfficialAnnouncements: () -> Unit,
    onOpenAccountSecurity: () -> Unit,
    onOpenCreateGroup: () -> Unit,
    onOpenFriendsList: () -> Unit,
    onOpenEventCenter: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPartyTab: () -> Unit,
    onOpenVideoMatchHub: () -> Unit = {},
    onInspectUserProfile: (PublicProfile) -> Unit = {}
) {
    var inboxTab by remember { mutableIntStateOf(0) } // 0 = Message, 1 = Friends
    var searchQuery by remember { mutableStateOf("") }
    var unreadOnlyFilter by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showEmptyConfirm by remember { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showSystemMessagesSheet by remember { mutableStateOf(false) }
    var batchDeleteMode by remember { mutableStateOf(false) }
    var selectedConvIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    @Suppress("UNUSED_EXPRESSION")
    onOpenAccountSecurity

    val unreadAnnCount = remember(officialAnnouncements, readAnnouncementIds) {
        officialAnnouncements.count { it.id !in readAnnouncementIds }
    }
    val latestAnn = officialAnnouncements.firstOrNull()
    // Phase 9: Complete deduplicated Notification History across all LALA LIVE categories (including Admin Announcements)
    val allNotifications = remember(notifications) {
        notifications.distinctBy { it.id }
    }
    val unifiedHistoryNotifications = remember(allNotifications, officialAnnouncements, readAnnouncementIds, currentUid) {
        val annAsNotifs = officialAnnouncements.map { ann ->
            AppNotification(
                id = "ann_${ann.id}",
                userId = currentUid,
                category = "admin_announcement",
                title = ann.title.ifBlank { "Official Announcement" },
                body = ann.body.ifBlank { ann.title },
                verifiedOfficial = true,
                read = ann.id in readAnnouncementIds,
                createdAt = ann.createdAt
            )
        }
        (allNotifications + annAsNotifs)
            .distinctBy { it.id }
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
    }
    val unreadNotifCount = remember(allNotifications) { allNotifications.count { !it.read } }
    val unifiedUnreadHistoryCount = remember(unifiedHistoryNotifications) { unifiedHistoryNotifications.count { !it.read } }
    val latestNotif = allNotifications.firstOrNull() ?: unifiedHistoryNotifications.firstOrNull()
    val unreadFollowerNotifCount = remember(allNotifications) {
        allNotifications.count { !it.read && it.category.lowercase() in setOf("new_follower", "follow", "new_follow", "follower") }
    }

    val unreadConvCount = remember(conversations, currentUid) {
        conversations.count {
            com.example.data.chat.ChatDeliveryStateMachine.isConversationUnread(it, currentUid)
        }
    }
    val totalUnreadCount = unreadAnnCount + unreadNotifCount + unreadConvCount

    val unreadFriendConvCount = remember(conversations, mutualFriendUids, currentUid) {
        conversations.count { conv ->
            val peerUid = conv.participantUids.firstOrNull { it != currentUid }
            peerUid != null && peerUid in mutualFriendUids &&
                com.example.data.chat.ChatDeliveryStateMachine.isConversationUnread(conv, currentUid)
        }
    }

    val context = LocalContext.current
    var fetchedPeerProfiles by remember { mutableStateOf<Map<String, PublicProfile>>(emptyMap()) }
    var missingPeerUids by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(conversations, profilesByUid) {
        val missingUids = conversations
            .asSequence()
            .filter { !it.isGroup }
            .mapNotNull { conv -> conv.participantUids.firstOrNull { it != currentUid } }
            .filter { uid -> uid.isNotBlank() && uid !in profilesByUid && uid !in fetchedPeerProfiles && uid !in missingPeerUids }
            .distinct()
            .take(40)
            .toList()
        if (missingUids.isEmpty()) return@LaunchedEffect
        val socialRepo = com.example.data.SocialEconomyRepository(context)
        val newlyFetched = mutableMapOf<String, PublicProfile>()
        val newlyMissing = mutableSetOf<String>()
        missingUids.forEach { peerUid ->
            val res = socialRepo.fetchPublicProfileByUid(peerUid).getOrNull()
            if (res != null && res.userId.isNotBlank()) {
                newlyFetched[peerUid] = res
            } else {
                newlyMissing.add(peerUid)
            }
        }
        if (newlyFetched.isNotEmpty()) {
            fetchedPeerProfiles = fetchedPeerProfiles + newlyFetched
        }
        if (newlyMissing.isNotEmpty()) {
            missingPeerUids = missingPeerUids + newlyMissing
        }
    }

    val resolvedProfilesByUid = remember(profilesByUid, fetchedPeerProfiles) {
        if (fetchedPeerProfiles.isEmpty()) profilesByUid else profilesByUid + fetchedPeerProfiles
    }

    val filteredConversations = remember(
        conversations,
        inboxTab,
        searchQuery,
        unreadOnlyFilter,
        mutualFriendUids,
        currentUid,
        resolvedProfilesByUid
    ) {
        val q = searchQuery.trim().lowercase()
        conversations.filter { conv ->
            val peerUid = conv.participantUids.firstOrNull { it != currentUid }
            // Hide only invalid self-chats or legacy fake peer_ placeholder threads
            if (!conv.isGroup && (peerUid.isNullOrBlank() || peerUid.startsWith("peer_"))) {
                return@filter false
            }
            val livePeer = peerUid?.let { resolvedProfilesByUid[it] }
            val liveName = livePeer?.displayName?.takeIf { it.isNotBlank() } ?: conv.peerName
            val liveId = livePeer?.lalaId?.takeIf { it.isNotBlank() } ?: conv.peerLalaId.orEmpty()
            val matchesTab = inboxTab == 0 || (peerUid != null && peerUid in mutualFriendUids)
            val isUnread = com.example.data.chat.ChatDeliveryStateMachine.isConversationUnread(conv, currentUid)
            val matchesUnread = !unreadOnlyFilter || isUnread
            val matchesSearch = q.isBlank() ||
                liveName.lowercase().contains(q) ||
                liveId.lowercase().contains(q) ||
                conv.lastMessage.lowercase().contains(q)
            matchesTab && matchesUnread && matchesSearch
        }
    }

    val onlineNowProfiles = remember(allPublicProfiles, currentUid) {
        allPublicProfiles
            .filter { it.userId.isNotBlank() && it.userId != currentUid }
            .filter { com.example.data.chat.ChatDeliveryStateMachine.isEffectivelyOnline(it) }
            .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            .take(30)
    }

    val inboxQuickPeople = remember(onlineNowProfiles, allPublicProfiles, currentUid) {
        if (onlineNowProfiles.isNotEmpty()) {
            onlineNowProfiles
        } else {
            allPublicProfiles
                .filter { it.userId.isNotBlank() && it.userId != currentUid }
                .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                .take(20)
        }
    }

    var remoteSearchProfiles by remember { mutableStateOf<List<PublicProfile>>(emptyList()) }
    var isSearchingRemoteUsers by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery) {
        val q = searchQuery.trim()
        if (q.length < 2) {
            remoteSearchProfiles = emptyList()
            isSearchingRemoteUsers = false
            return@LaunchedEffect
        }
        isSearchingRemoteUsers = true
        delay(180L)
        GlobalUserSearchStore.searchUsersPaginated(
            context = context,
            query = q,
            pageSize = 15
        ).onSuccess { page ->
            remoteSearchProfiles = page.users
        }.onFailure {
            remoteSearchProfiles = emptyList()
        }
        isSearchingRemoteUsers = false
    }

    val liveSearchProfiles = remember(searchQuery, allPublicProfiles, remoteSearchProfiles, currentUid) {
        val q = searchQuery.trim()
        if (q.isBlank()) emptyList()
        else {
            val combined = (remoteSearchProfiles + allPublicProfiles)
                .filter { it.userId != currentUid }
            GlobalUserSearchStore.rankPublicProfilesByQuery(combined, q).take(12)
        }
    }

    val activeBrand = LocalLalaBrand.current
    val inboxInkDark = activeBrand.inkPrimary
    val inboxInkSub = activeBrand.inkMuted
    val inboxAccent = activeBrand.accentPrimary
    val canvasBrush = lalaScreenCanvasBrush()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBrush)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to activeBrand.accentPrimary.copy(alpha = 0.14f),
                        0.50f to activeBrand.gold.copy(alpha = 0.06f),
                        1.0f to Color.Transparent
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // 1. Header Bar
            if (batchDeleteMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = {
                        batchDeleteMode = false
                        selectedConvIds = emptySet()
                    }) {
                        Text("Cancel", color = inboxInkDark, style = MaterialTheme.typography.labelLarge)
                    }
                    Text(
                        text = "Select Chats (${selectedConvIds.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = inboxInkDark
                    )
                    TextButton(onClick = {
                        selectedConvIds = if (selectedConvIds.size == conversations.size) emptySet()
                        else conversations.map { it.id }.toSet()
                    }) {
                        Text(
                            text = if (selectedConvIds.size == conversations.size && conversations.isNotEmpty()) "Clear" else "Select All",
                            color = inboxAccent,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { inboxTab = 0 }
                            .padding(end = 20.dp, top = 2.dp, bottom = 2.dp)
                            .testTag("msg_tab_all"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Message",
                                color = if (inboxTab == 0) inboxInkDark else inboxInkSub,
                                style = if (inboxTab == 0) {
                                    MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black)
                                } else {
                                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                                }
                            )
                            if (unreadConvCount > 0 && inboxTab == 0) {
                                Surface(shape = CircleShape, color = InboxRed) {
                                    Text(
                                        text = if (unreadConvCount > 99) "99+" else "$unreadConvCount",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(if (inboxTab == 0) 24.dp else 0.dp)
                                .height(3.2.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(activeBrand.accentPrimary, activeBrand.gold)
                                    )
                                )
                        )
                    }

                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { inboxTab = 1 }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("msg_tab_friends"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Friends",
                                color = if (inboxTab == 1) inboxInkDark else inboxInkSub,
                                style = if (inboxTab == 1) {
                                    MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black)
                                } else {
                                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                                }
                            )
                            if (unreadFriendConvCount > 0) {
                                Surface(shape = CircleShape, color = InboxRed) {
                                    Text(
                                        text = if (unreadFriendConvCount > 99) "99+" else "$unreadFriendConvCount",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(if (inboxTab == 1) 24.dp else 0.dp)
                                .height(3.2.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(activeBrand.accentPrimary, activeBrand.gold)
                                    )
                                )
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Transparent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(activeBrand.accentPrimary, activeBrand.accentSecondary)
                                )
                            )
                            .clickable(onClick = onOpenVideoMatchHub)
                            .testTag("msg_open_live_match_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VideoCall,
                                contentDescription = "1-on-1 Live Match",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Match",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("msg_settings_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = inboxInkDark,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }

            // 2. Pro Pill Search Bar + Filter/Clean Icon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = activeBrand.cardSurface,
                    border = androidx.compose.foundation.BorderStroke(0.9.dp, activeBrand.cardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = inboxInkSub,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Search by Lala ID or user's name",
                                    color = inboxInkSub,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = inboxInkDark),
                                cursorBrush = SolidColor(inboxAccent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("msg_search_input")
                            )
                        }
                        if (isSearchingRemoteUsers) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = inboxAccent
                            )
                        } else if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = inboxInkSub, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (unreadOnlyFilter) activeBrand.accentPillBg else activeBrand.cardSurface)
                        .border(0.9.dp, if (unreadOnlyFilter) inboxAccent else activeBrand.cardBorder, CircleShape)
                        .clickable { showMoreSheet = true }
                        .testTag("msg_filter_clean_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FilterList,
                        contentDescription = "Filter & Clean Message Chat",
                        tint = if (unreadOnlyFilter) inboxAccent else inboxInkDark,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

                // 3. Scrollable Content
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("message_inbox_list"),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    if (searchQuery.isNotBlank() && liveSearchProfiles.isNotEmpty()) {
                        item(key = "msg_search_users_hdr") {
                            Text(
                                text = "Users matching \"$searchQuery\"",
                                color = inboxInkSub,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                        items(liveSearchProfiles, key = { "srch_${it.userId}" }) { user ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onStartChatWithProfile(user) { opened ->
                                            searchQuery = ""
                                            onOpenConversationObj(opened)
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FramedUserAvatar(
                                    avatarUri = user.avatarUri,
                                    displayName = user.displayName,
                                    frameId = user.equippedFrameId,
                                    size = 44.dp,
                                    userLevel = user.userLevel,
                                    vipTier = 0
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    val userOnline = com.example.data.chat.ChatDeliveryStateMachine.isEffectivelyOnline(user)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = user.displayName.ifBlank { "Lala User" },
                                            color = inboxInkDark,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (userOnline) Color(0xFF22C55E) else Color(0xFF94A3B8))
                                        )
                                        Text(
                                            text = if (userOnline) "Online" else "Offline",
                                            color = if (userOnline) Color(0xFF16A34A) else inboxInkSub,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = "ID: ${user.lalaId.ifBlank { user.userId.take(8) }}",
                                        color = inboxInkSub,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Surface(shape = RoundedCornerShape(999.dp), color = activeBrand.accentPillBg) {
                                    Text(
                                        text = "Chat",
                                        color = activeBrand.accentPillText,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                        item(key = "msg_search_div") {
                            HorizontalDivider(color = activeBrand.cardBorder, thickness = 1.dp)
                        }
                    }

                    if (inboxTab == 0 && searchQuery.isBlank()) {
                        // 3 Circular Shortcuts Row: Lala Team | New Follow | Event Center (compact & smooth)
                        item(key = "msg_3_shortcuts") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                InboxCircleShortcut(
                                    label = "Lala Team",
                                    gradient = listOf(Color(0xFFA855F7), Color(0xFFEC4899)),
                                    icon = Icons.Rounded.SupportAgent,
                                    badgeCount = unreadAnnCount,
                                    showVerifiedV = true,
                                    onClick = onOpenOfficialAnnouncements,
                                    modifier = Modifier.weight(1f).testTag("shortcut_lala_team")
                                )
                                InboxCircleShortcut(
                                    label = "New Follow",
                                    gradient = listOf(Color(0xFFFFCA28), Color(0xFFFF9800)),
                                    icon = Icons.Rounded.Favorite,
                                    badgeCount = newFollowersCount,
                                    onClick = onOpenFriendsList,
                                    modifier = Modifier.weight(1f).testTag("shortcut_new_follow")
                                )
                                InboxCircleShortcut(
                                    label = "Event Center",
                                    gradient = listOf(Color(0xFFF472B6), Color(0xFFEC4899)),
                                    icon = Icons.Rounded.OutlinedFlag,
                                    showRedDot = true,
                                    onClick = onOpenEventCenter,
                                    modifier = Modifier.weight(1f).testTag("shortcut_event_center")
                                )
                            }
                        }

                        // Pinned: My Party Membership (compact)
                        item(key = "msg_party_membership") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenPartyTab)
                                    .padding(horizontal = 14.dp, vertical = 7.dp)
                                    .testTag("msg_row_party_membership"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(Color(0xFFFFCA28), Color(0xFFFFA000)))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Home,
                                        contentDescription = "My Party Membership",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "My Party Membership",
                                        color = inboxInkDark,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = "Active: $activePartyCount",
                                        color = inboxInkSub,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }

                        // Pinned: Notification History (compact)
                        item(key = "msg_system_message") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showSystemMessagesSheet = true }
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .testTag("msg_row_system_message"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(Brush.linearGradient(listOf(Color(0xFF60A5FA), Color(0xFF3B82F6)))),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Notifications,
                                            contentDescription = "Notifications",
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    if (unreadNotifCount > 0) {
                                        InboxUnreadBadge(
                                            count = unreadNotifCount,
                                            modifier = Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Notifications",
                                            color = inboxInkDark,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = formatInboxRelativeTime(latestNotif?.createdAt),
                                            color = inboxInkSub,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    Text(
                                        text = latestNotif?.let { "${it.title}: ${it.body}" }
                                            ?: latestAnn?.title
                                            ?: "Follows, Live, Gifts, Invites, VIP & Official alerts",
                                        color = inboxInkSub,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            HorizontalDivider(
                                color = activeBrand.cardBorder,
                                thickness = 0.8.dp,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                        }

                        // Real-time Online IDs Strip (shows real online users with IDs, or recent real users with live status)
                        if (inboxQuickPeople.isNotEmpty()) {
                            item(key = "msg_online_ids_strip") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp, bottom = 8.dp)
                                        .testTag("inbox_online_ids_strip")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (onlineNowProfiles.isNotEmpty()) Color(0xFF22C55E) else Color(0xFF94A3B8)
                                                    )
                                            )
                                            Text(
                                                text = if (onlineNowProfiles.isNotEmpty()) {
                                                    "Online Now (${onlineNowProfiles.size})"
                                                } else {
                                                    "Active Users"
                                                },
                                                color = inboxInkDark,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                                            )
                                        }
                                        Text(
                                            text = "Tap to message",
                                            color = inboxInkSub,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(inboxQuickPeople, key = { "online_${it.userId}" }) { person ->
                                            val isOnlineNow = com.example.data.chat.ChatDeliveryStateMachine.isEffectivelyOnline(person)
                                            val cleanNumericId = person.lalaId.replace(Regex("[^0-9]"), "").ifBlank { person.lalaId.ifBlank { person.userId.take(6) } }
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = activeBrand.cardSurface,
                                                border = androidx.compose.foundation.BorderStroke(
                                                    0.9.dp,
                                                    if (isOnlineNow) Color(0xFF22C55E).copy(alpha = 0.45f) else activeBrand.cardBorder
                                                ),
                                                modifier = Modifier
                                                    .width(86.dp)
                                                    .clickable {
                                                        onStartChatWithProfile(person) { opened ->
                                                            onOpenConversationObj(opened)
                                                        }
                                                    }
                                                    .testTag("inbox_online_user_${person.userId}")
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Box {
                                                        FramedUserAvatar(
                                                            avatarUri = person.avatarUri,
                                                            displayName = person.displayName,
                                                            frameId = person.equippedFrameId,
                                                            frameAssetUrl = person.equippedFrameUrl,
                                                            frameScale = person.equippedFrameScale,
                                                            size = 44.dp,
                                                            userLevel = person.wealthLevel.coerceAtLeast(person.userLevel),
                                                            vipTier = person.vipTier
                                                        )
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.BottomEnd)
                                                                .size(11.dp)
                                                                .clip(CircleShape)
                                                                .background(if (isOnlineNow) Color(0xFF22C55E) else Color(0xFF94A3B8))
                                                                .border(1.8.dp, activeBrand.cardSurface, CircleShape)
                                                        )
                                                    }
                                                    Text(
                                                        text = person.displayName.ifBlank { "Creator" },
                                                        color = inboxInkDark,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "ID $cleanNumericId",
                                                        color = if (isOnlineNow) Color(0xFF16A34A) else inboxInkSub,
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Conversations
                    if (filteredConversations.isEmpty()) {
                        item(key = "msg_empty_state") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 38.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (inboxTab == 1) "No Friend Messages Yet" else "No conversations yet",
                                        color = inboxInkDark,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = if (inboxTab == 1) {
                                            "Messages from mutual friends in your Friends list will appear here."
                                        } else {
                                            "Search any user by name or Lala ID above to start a real-time chat."
                                        },
                                        color = inboxInkSub,
                                        style = MaterialTheme.typography.bodyMedium,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredConversations, key = { it.id }) { conv ->
                            val peerUid = conv.participantUids.firstOrNull { it != currentUid }
                            val peerProfile = peerUid?.let { resolvedProfilesByUid[it] }
                            val livePeerName = if (conv.isGroup) {
                                conv.peerName.ifBlank { "Group Chat" }
                            } else {
                                peerProfile?.displayName?.takeIf { it.isNotBlank() }
                                    ?: conv.peerName.ifBlank { "Lala User" }
                            }
                            val livePeerLalaId = peerProfile?.lalaId?.takeIf { it.isNotBlank() } ?: conv.peerLalaId
                            val isUnread = com.example.data.chat.ChatDeliveryStateMachine.isConversationUnread(conv, currentUid)
                            val isPeerOnlineNow = com.example.data.chat.ChatDeliveryStateMachine.isEffectivelyOnline(peerProfile)
                            val isSelected = conv.id in selectedConvIds

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (isSelected) activeBrand.accentPillBg else activeBrand.cardSurface,
                                shadowElevation = 0.dp,
                                border = androidx.compose.foundation.BorderStroke(
                                    0.9.dp,
                                    if (isUnread) inboxAccent.copy(alpha = 0.50f) else activeBrand.cardBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 4.dp)
                                    .clickable {
                                        if (batchDeleteMode) {
                                            selectedConvIds = if (isSelected) selectedConvIds - conv.id else selectedConvIds + conv.id
                                        } else {
                                            onOpenConversationObj(
                                                conv.copy(
                                                    peerName = livePeerName,
                                                    peerLalaId = livePeerLalaId
                                                )
                                            )
                                        }
                                    }
                                    .testTag("msg_conv_row_${conv.id}")
                            ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (batchDeleteMode) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedConvIds = if (checked) selectedConvIds + conv.id else selectedConvIds - conv.id
                                        },
                                        colors = CheckboxDefaults.colors(checkedColor = inboxAccent)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }

                                Box(
                                    modifier = Modifier.clickable(enabled = !conv.isGroup && !peerUid.isNullOrBlank()) {
                                        if (!peerUid.isNullOrBlank()) {
                                            val resolved = peerProfile ?: PublicProfile(
                                                userId = peerUid,
                                                displayName = livePeerName,
                                                lalaId = livePeerLalaId.orEmpty()
                                            )
                                            onInspectUserProfile(resolved)
                                        }
                                    }
                                ) {
                                    if (conv.isGroup) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(Color(0xFF9B4DFF), Color(0xFFEC4899))
                                                    )
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Group,
                                                contentDescription = "Group chat",
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    } else {
                                        FramedUserAvatar(
                                            avatarUri = peerProfile?.avatarUri,
                                            displayName = livePeerName,
                                            frameId = peerProfile?.equippedFrameId,
                                            frameAssetUrl = peerProfile?.equippedFrameUrl,
                                            frameScale = peerProfile?.equippedFrameScale ?: 1f,
                                            size = 46.dp,
                                            userLevel = peerProfile?.wealthLevel ?: peerProfile?.userLevel ?: 1,
                                            vipTier = peerProfile?.vipTier ?: 0
                                        )
                                        if (isPeerOnlineNow) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .size(11.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF22C55E))
                                                    .border(1.8.dp, Color.White, CircleShape)
                                            )
                                        }
                                    }
                                    if (isUnread) {
                                        InboxUnreadBadge(
                                            count = 1,
                                            modifier = Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(10.dp))

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (conv.isGroup) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = activeBrand.accentPillBg,
                                                modifier = Modifier.padding(end = 6.dp)
                                            ) {
                                                Text(
                                                    text = "Group (${conv.participantUids.size})",
                                                    color = activeBrand.accentPillText,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = livePeerName,
                                            color = inboxInkDark,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (!conv.isGroup && !livePeerLalaId.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "ID:$livePeerLalaId",
                                                color = inboxInkSub,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                        if (!conv.isGroup) {
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = if (isPeerOnlineNow) "Online" else "Offline",
                                                color = if (isPeerOnlineNow) Color(0xFF16A34A) else inboxInkSub,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = formatInboxRelativeTime(conv.updatedAt ?: conv.createdAt),
                                            color = inboxInkSub,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = conv.lastMessage.ifBlank { "Tap to start chatting" },
                                            color = if (isUnread) inboxInkDark else inboxInkSub,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (isUnread) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (peerUid != null && peerUid in mutualFriendUids) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Favorite,
                                                    contentDescription = "Intimacy",
                                                    tint = Color(0xFFFF4D7D),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = "${((peerProfile?.userLevel ?: 1).coerceIn(1, 9))}",
                                                    color = Color(0xFFFF4D7D),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                }

                if (batchDeleteMode) {
                    Surface(color = activeBrand.cardSurface, shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                if (selectedConvIds.isNotEmpty()) onDeleteConversations(selectedConvIds.toList())
                                selectedConvIds = emptySet()
                                batchDeleteMode = false
                            },
                            enabled = selectedConvIds.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = InboxRed),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .height(46.dp)
                        ) {
                            Text("Delete Selected (${selectedConvIds.size})", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Filter & Clean Message Chat Bottom Sheet
        if (showMoreSheet) {
            ModalBottomSheet(
                onDismissRequest = { showMoreSheet = false },
                containerColor = activeBrand.cardSurface,
                contentColor = inboxInkDark,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 14.dp)
                ) {
                    InboxSheetRow(
                        label = if (unreadOnlyFilter) "Show All Messages" else "Filter: Unread Messages Only",
                        testTag = "more_filter_unread",
                        textColor = inboxInkDark,
                        onClick = {
                            unreadOnlyFilter = !unreadOnlyFilter
                            showMoreSheet = false
                        }
                    )
                    HorizontalDivider(color = activeBrand.cardBorder, thickness = 0.8.dp)
                    InboxSheetRow(
                        label = "Mark All Unread as Read",
                        testTag = "more_mark_all_read",
                        textColor = inboxInkDark,
                        onClick = {
                            showMoreSheet = false
                            onMarkAllUnreadRead()
                        }
                    )
                    HorizontalDivider(color = activeBrand.cardBorder, thickness = 0.8.dp)
                    InboxSheetRow(
                        label = "Create Group Chat",
                        testTag = "more_create_group",
                        textColor = inboxInkDark,
                        onClick = {
                            showMoreSheet = false
                            onOpenCreateGroup()
                        }
                    )
                    HorizontalDivider(color = activeBrand.cardBorder, thickness = 0.8.dp)
                    InboxSheetRow(
                        label = "Clean Message Chat",
                        testTag = "more_empty_list",
                        textColor = InboxRed,
                        onClick = {
                            showMoreSheet = false
                            showEmptyConfirm = true
                        }
                    )
                    HorizontalDivider(color = activeBrand.cardBorder, thickness = 0.8.dp)
                    InboxSheetRow(
                        label = "Batch Delete Chats",
                        testTag = "more_batch_delete",
                        textColor = inboxInkDark,
                        onClick = {
                            showMoreSheet = false
                            batchDeleteMode = true
                        }
                    )
                    HorizontalDivider(color = activeBrand.cardBorder, thickness = 0.8.dp)
                    InboxSheetRow(
                        label = "New Message Notifications",
                        testTag = "more_new_msg_notifs",
                        textColor = inboxInkDark,
                        onClick = {
                            showMoreSheet = false
                            showNotificationsSheet = true
                        }
                    )
                    Box(modifier = Modifier.fillMaxWidth().height(6.dp).background(activeBrand.subtleSurface))
                    InboxSheetRow(
                        label = "Cancel",
                        testTag = "more_cancel",
                        textColor = inboxInkSub,
                        onClick = { showMoreSheet = false }
                    )
                }
            }
        }

        if (showSystemMessagesSheet) {
            var selectedNotifFilter by remember { mutableStateOf("all") }
            val notifFilters = remember {
                listOf(
                    "all" to "All",
                    "new_follower" to "Follows",
                    "live_started" to "Live",
                    "gift_received" to "Gifts",
                    "invites_calls" to "Invites & Calls",
                    "vip_notification" to "VIP",
                    "official" to "Official"
                )
            }
            val visibleNotifs = remember(unifiedHistoryNotifications, selectedNotifFilter) {
                when (selectedNotifFilter) {
                    "all" -> unifiedHistoryNotifications
                    "new_follower" -> unifiedHistoryNotifications.filter {
                        it.category.lowercase() in setOf("new_follower", "follow", "new_follow", "follower")
                    }
                    "live_started" -> unifiedHistoryNotifications.filter {
                        it.category.lowercase() in setOf("live_started", "host_live")
                    }
                    "gift_received" -> unifiedHistoryNotifications.filter {
                        it.category.lowercase() in setOf("gift_received", "gift", "earnings_notification")
                    }
                    "invites_calls" -> unifiedHistoryNotifications.filter {
                        it.category.lowercase() in setOf("audio_room_invite", "video_call_request", "seat_invite", "call_request")
                    }
                    "vip_notification" -> unifiedHistoryNotifications.filter {
                        it.category.lowercase() in setOf("vip_notification", "vip")
                    }
                    "official" -> unifiedHistoryNotifications.filter {
                        it.category.lowercase() in setOf(
                            "official_announcement", "admin_announcement", "account_security",
                            "system_message", "withdrawal_notification"
                        )
                    }
                    else -> unifiedHistoryNotifications
                }
            }
            ModalBottomSheet(
                onDismissRequest = { showSystemMessagesSheet = false },
                containerColor = activeBrand.cardSurface,
                contentColor = inboxInkDark,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 22.dp)
                        .testTag("notification_history_sheet")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Notification History", color = inboxInkDark, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            Text(
                                text = if (unifiedUnreadHistoryCount > 0) "$unifiedUnreadHistoryCount unread alerts" else "All caught up",
                                color = inboxInkSub,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TextButton(
                            onClick = {
                                allNotifications.filter { !it.read }.forEach { onMarkNotificationRead(it.id) }
                                val unreadAnns = officialAnnouncements.map { it.id }.filter { it !in readAnnouncementIds }.toSet()
                                if (unreadAnns.isNotEmpty()) onMarkAnnouncementsRead(unreadAnns)
                            },
                            modifier = Modifier.testTag("notif_history_mark_all_read")
                        ) {
                            Text("Mark all read", color = inboxAccent, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    ) {
                        items(notifFilters, key = { it.first }) { (key, label) ->
                            val selected = selectedNotifFilter == key
                            FilterChip(
                                selected = selected,
                                onClick = { selectedNotifFilter = key },
                                label = { Text(label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = activeBrand.accentPillBg,
                                    selectedLabelColor = activeBrand.accentPillText
                                ),
                                modifier = Modifier.testTag("notif_filter_$key")
                            )
                        }
                    }

                    if (visibleNotifs.isEmpty()) {
                        Text(
                            text = "No notifications in this category yet.",
                            color = inboxInkSub,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(visibleNotifs, key = { it.id }) { n ->
                                val badgeLabel = when (n.category.lowercase()) {
                                    "new_follower", "follow" -> "Follower"
                                    "live_started", "host_live" -> "Live"
                                    "gift_received", "gift" -> "Gift"
                                    "audio_room_invite" -> "Room Invite"
                                    "video_call_request" -> "Call Request"
                                    "vip_notification", "vip" -> "VIP"
                                    "admin_announcement", "official_announcement" -> "Official"
                                    "account_security" -> "Security"
                                    "withdrawal_notification", "earnings_notification" -> "Wallet"
                                    else -> "System"
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (!n.read) activeBrand.accentPillBg else activeBrand.subtleSurface,
                                    border = androidx.compose.foundation.BorderStroke(0.7.dp, activeBrand.cardBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (n.id.startsWith("ann_")) {
                                                onMarkAnnouncementsRead(setOf(n.id.removePrefix("ann_")))
                                            } else {
                                                onMarkNotificationRead(n.id)
                                            }
                                        }
                                        .testTag("notif_item_${n.id}")
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = activeBrand.accentPrimary.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = badgeLabel,
                                                    color = activeBrand.accentPillText,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                            Text(
                                                text = n.title.ifBlank { "Notification" },
                                                color = inboxInkDark,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(formatInboxRelativeTime(n.createdAt), color = inboxInkSub, fontSize = 11.sp)
                                        }
                                        Text(n.body, color = activeBrand.inkSecondary, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showEmptyConfirm) {
            AlertDialog(
                onDismissRequest = { showEmptyConfirm = false },
                containerColor = activeBrand.cardSurface,
                title = { Text("Clean message chat?", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = inboxInkDark) },
                text = {
                    Text(
                        "All direct and group conversations will be cleared from your message list.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = inboxInkSub
                    )
                },
                dismissButton = {
                    TextButton(onClick = { showEmptyConfirm = false }) {
                        Text("Cancel", color = inboxInkDark)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showEmptyConfirm = false
                        onEmptyMessageList()
                    }) {
                        Text("Clean", color = InboxRed, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        if (showNotificationsSheet) {
            AlertDialog(
                onDismissRequest = { showNotificationsSheet = false },
                containerColor = activeBrand.cardSurface,
                title = { Text("Message Notifications", color = inboxInkDark, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = if (messageNotificationsEnabled) {
                            "New message alerts are enabled ($totalUnreadCount unread)."
                        } else {
                            "New message alerts are currently muted."
                        },
                        color = inboxInkSub
                    )
                },
                dismissButton = {
                    TextButton(onClick = {
                        onToggleMessageNotifications(!messageNotificationsEnabled)
                        showNotificationsSheet = false
                    }) {
                        Text(
                            if (messageNotificationsEnabled) "Mute Alerts" else "Enable Alerts",
                            color = inboxAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showNotificationsSheet = false }) {
                        Text("Done", color = inboxInkDark)
                    }
                }
            )
        }
}

@Composable
private fun InboxSheetRow(
    label: String,
    testTag: String,
    textColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 15.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
        )
    }
}

@Composable
private fun InboxUnreadBadge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
            .clip(CircleShape)
            .background(InboxRed)
            .border(1.5.dp, Color.White, CircleShape)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (count > 99) "99+" else "$count",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun InboxCircleShortcut(
    label: String,
    gradient: List<Color>,
    icon: ImageVector,
    badgeCount: Int = 0,
    showRedDot: Boolean = false,
    showVerifiedV: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(gradient)),
                contentAlignment = Alignment.Center
            ) {
                // Soft top specular highlight for crisp HD glossy finish
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(22.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.28f), Color.Transparent)
                            )
                        )
                )
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
            if (badgeCount > 0) {
                InboxUnreadBadge(
                    count = badgeCount,
                    modifier = Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp)
                )
            } else if (showRedDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = (-1).dp, y = 1.dp)
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(InboxRed)
                        .border(1.5.dp, Color.White, CircleShape)
                )
            }
            if (showVerifiedV) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFFB300))
                        .border(1.5.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "V",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
        Text(
            text = label,
            color = LocalLalaBrand.current.inkPrimary,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatInboxRelativeTime(ts: Timestamp?): String {
    if (ts == null) return ""
    val diffMins = ((System.currentTimeMillis() - ts.toDate().time) / 60_000L).coerceAtLeast(0L)
    return when {
        diffMins < 1L -> "Just now"
        diffMins < 60L -> "$diffMins mins ago"
        diffMins < 24L * 60L -> SimpleDateFormat("HH:mm", Locale.US).format(ts.toDate())
        else -> SimpleDateFormat("MM/dd HH:mm", Locale.US).format(ts.toDate())
    }
}

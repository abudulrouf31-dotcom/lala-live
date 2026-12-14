package com.example.ui.social

import android.content.Intent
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.SocialEconomyViewModel
import kotlinx.coroutines.delay

@Composable
fun ProfilePhotoCropPreviewDialog(
    imageUri: Uri,
    isCover: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Uri) -> Unit
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepVioletSurface,
        titleContentColor = OnDarkPrimary,
        textContentColor = OnDarkSecondary,
        title = {
            Text(
                if (isCover) "Preview & Crop Cover Photo" else "Preview & Crop Profile Photo",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = if (isCover) {
                        Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(2.dp, ChampagneGold, RoundedCornerShape(16.dp))
                    } else {
                        Modifier
                            .size(180.dp)
                            .clip(CircleShape)
                            .border(3.dp, ChampagneGold, CircleShape)
                    }
                        .background(MidnightObsidian),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = imageUri,
                        contentDescription = "Selected photo preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(scaleX = zoom, scaleY = zoom)
                    )
                }
                Text("Zoom / Frame (${String.format("%.1f", zoom)}x)", fontSize = 12.sp, color = OnDarkSecondary)
                Slider(
                    value = zoom,
                    onValueChange = { zoom = it },
                    valueRange = 1f..2.2f,
                    colors = SliderDefaults.colors(thumbColor = ChampagneGold, activeTrackColor = RoyalViolet)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(imageUri) },
                colors = ButtonDefaults.buttonColors(containerColor = RoyalViolet),
                modifier = Modifier.testTag("confirm_photo_crop_btn")
            ) {
                Text("Save Photo")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = OnDarkSecondary) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialNetworkHubScreen(
    myProfile: UserProfile,
    socialVm: SocialEconomyViewModel,
    initialTab: Int = 0,
    onBack: () -> Unit,
    onOpenChatWithUser: (PublicProfile) -> Unit,
    onStartAudioCall: (PublicProfile) -> Unit,
    onStartVideoCall: (PublicProfile) -> Unit,
    onSendGiftToUser: (PublicProfile) -> Unit,
    onBlockUser: (PublicProfile) -> Unit,
    onReportUser: (PublicProfile) -> Unit,
    rooms: List<com.example.data.LiveRoom> = emptyList(),
    onOpenRoom: (com.example.data.LiveRoom) -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val publicProfiles by socialVm.publicProfiles.collectAsState()
    val follows by socialVm.follows.collectAsState()
    val friendships by socialVm.friendships.collectAsState()

    // Map cleanly to 0 = Friends, 1 = Follow (Following), 2 = Followers
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var searchQuery by remember { mutableStateOf("") }
    var inspectProfile by remember { mutableStateOf<PublicProfile?>(null) }

    val followingSet = remember(follows, myProfile.userId) {
        follows.filter { it.followerUid == myProfile.userId }.map { it.targetUid }.toSet()
    }
    val followerSet = remember(follows, myProfile.userId) {
        follows.filter { it.targetUid == myProfile.userId }.map { it.followerUid }.toSet()
    }
    // Mutual Follow Rule: anyone where BOTH follow each other OR explicit friendship exists is automatically in Friends!
    val mutualFriendSet = remember(friendships, followingSet, followerSet, myProfile.userId) {
        val explicit = friendships.filter { myProfile.userId in it.userUids }
            .mapNotNull { f -> f.userUids.firstOrNull { it != myProfile.userId } }
            .toSet()
        explicit + followingSet.intersect(followerSet)
    }

    val profilesByUid = remember(publicProfiles) { publicProfiles.associateBy { it.userId } }

    // Ensure every uid in follows/friends renders even if their publicProfile isn't in the first page yet
    fun buildListForUids(uids: Set<String>): List<PublicProfile> {
        return uids.mapNotNull { uid ->
            if (uid == myProfile.userId) return@mapNotNull null
            profilesByUid[uid] ?: run {
                val edge = follows.firstOrNull { it.followerUid == uid || it.targetUid == uid }
                val fallbackName = when {
                    edge?.followerUid == uid -> edge.followerName
                    edge?.targetUid == uid -> edge.targetName
                    else -> "Lala User"
                }
                PublicProfile(userId = uid, displayName = fallbackName.ifBlank { "Lala User" })
            }
        }
    }

    var remoteSearchedUsers by remember { mutableStateOf<List<PublicProfile>>(emptyList()) }
    var isSearchingGlobal by remember { mutableStateOf(false) }

    LaunchedEffect(searchQuery) {
        val q = searchQuery.trim()
        if (q.length < 2) {
            remoteSearchedUsers = emptyList()
            isSearchingGlobal = false
            return@LaunchedEffect
        }
        isSearchingGlobal = true
        delay(180L)
        GlobalUserSearchStore.searchUsersPaginated(
            context = context,
            query = q,
            pageSize = 15
        ).onSuccess { page ->
            remoteSearchedUsers = page.users.filter { it.userId != myProfile.userId }
        }.onFailure {
            remoteSearchedUsers = emptyList()
        }
        isSearchingGlobal = false
    }

    val filteredUsers = remember(
        publicProfiles,
        remoteSearchedUsers,
        selectedTab,
        searchQuery,
        mutualFriendSet,
        followerSet,
        followingSet
    ) {
        val base = when (selectedTab) {
            0 -> buildListForUids(mutualFriendSet)
            1 -> buildListForUids(followingSet)
            else -> buildListForUids(followerSet)
        }
        val q = searchQuery.trim()
        if (q.isBlank()) base
        else {
            val combined = (remoteSearchedUsers + base).distinctBy { it.userId }
            GlobalUserSearchStore.rankPublicProfilesByQuery(combined, q)
        }
    }

    val tabTitles = listOf("Friends", "Follow", "Followers")
    val inkPrimary = Color(0xFF161822)
    val inkMuted = Color(0xFF8C909E)
    val accentPurple = Color(0xFF8B3CF8)

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("social_hub_screen"),
        color = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top Bar matching Refs 2–4: < Back + Friends | Follow | Followers with purple indicator
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("social_hub_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = inkPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 28.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabTitles.forEachIndexed { idx, title ->
                        val active = selectedTab == idx
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedTab = idx }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("social_tab_${title.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = title,
                                color = if (active) inkPrimary else inkMuted,
                                fontSize = if (active) 19.sp else 16.sp,
                                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(18.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (active) accentPurple else Color.Transparent)
                            )
                        }
                    }
                }
            }

            // Compact Pill Search Bar (by username or Lala ID)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFFF3F4F7),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .height(38.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = Color(0xFF9EA2B0),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search by name or Lala ID",
                                color = Color(0xFFA7ABB8),
                                fontSize = 13.5.sp
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = inkPrimary, fontSize = 13.5.sp),
                            cursorBrush = SolidColor(accentPurple),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("social_search_input")
                        )
                    }
                    if (isSearchingGlobal) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = accentPurple
                        )
                    } else if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = inkMuted, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }

            if (filteredUsers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when (selectedTab) {
                                0 -> "No Mutual Friends Yet"
                                1 -> "Not Following Anyone Yet"
                                else -> "No Followers Yet"
                            },
                            color = inkPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = when (selectedTab) {
                                0 -> "When you and another user follow each other, they automatically appear in Friends with ⇄."
                                1 -> "Follow creators from Live, Party, or Moments to see them here."
                                else -> "Users who follow you will appear here. Tap + to follow them back and become Friends!"
                            },
                            color = inkMuted,
                            fontSize = 13.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    items(filteredUsers, key = { it.userId }) { user ->
                        val isFollowing = user.userId in followingSet
                        val isMutual = user.userId in mutualFriendSet
                        val userLiveRoom = com.example.ui.components.resolveUserActiveLiveRoom(
                            targetUid = user.userId,
                            rooms = rooms,
                            profile = user
                        )
                        SocialCleanUserRow(
                            user = user,
                            activeLiveRoom = userLiveRoom,
                            isFollowing = isFollowing,
                            isMutualFriend = isMutual,
                            onRowClick = {
                                socialVm.recordProfileVisit(myProfile, user.userId)
                                inspectProfile = user
                            },
                            onJoinLiveRoom = onOpenRoom,
                            onActionClick = {
                                socialVm.toggleFollow(myProfile, user)
                            }
                        )
                    }
                }
            }
        }
    }

    inspectProfile?.let { target ->
        val targetLiveRoom = com.example.ui.components.resolveUserActiveLiveRoom(
            targetUid = target.userId,
            rooms = rooms,
            profile = target
        )
        PublicProfileDetailDialog(
            user = target,
            activeLiveRoom = targetLiveRoom,
            mutualFriends = socialVm.mutualFriendsWith(target.userId),
            isFollowing = target.userId in followingSet,
            isFriend = target.userId in mutualFriendSet,
            onDismiss = { inspectProfile = null },
            onJoinLiveRoom = { roomToJoin ->
                inspectProfile = null
                onOpenRoom(roomToJoin)
            },
            onToggleFollow = { socialVm.toggleFollow(myProfile, target) },
            onChat = {
                inspectProfile = null
                onOpenChatWithUser(target)
            },
            onAudioCall = {
                inspectProfile = null
                onStartAudioCall(target)
            },
            onVideoCall = {
                inspectProfile = null
                onStartVideoCall(target)
            },
            onSendGift = {
                inspectProfile = null
                onSendGiftToUser(target)
            },
            onShare = {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(
                        Intent.EXTRA_TEXT,
                        "Connect with ${target.displayName} (ID: ${target.lalaId}) on Lala Live!"
                    )
                }
                context.startActivity(Intent.createChooser(share, "Share Profile"))
            },
            onBlock = {
                inspectProfile = null
                onBlockUser(target)
            },
            onReport = {
                inspectProfile = null
                onReportUser(target)
            }
        )
    }
}

@Composable
private fun SocialCleanUserRow(
    user: PublicProfile,
    activeLiveRoom: com.example.data.LiveRoom?,
    isFollowing: Boolean,
    isMutualFriend: Boolean,
    onRowClick: () -> Unit,
    onJoinLiveRoom: (com.example.data.LiveRoom) -> Unit,
    onActionClick: () -> Unit
) {
    val inkPrimary = Color(0xFF161822)
    val inkMuted = Color(0xFF8C909E)
    val level = user.userLevel.coerceIn(1, 100)
    val levelColor = when {
        level >= 45 -> Color(0xFF9333EA)
        level >= 25 -> Color(0xFFFF9F1C)
        level >= 10 -> Color(0xFF4CC9D6)
        else -> Color(0xFF7AD46A)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onRowClick)
            .padding(horizontal = 16.dp, vertical = 11.dp)
            .testTag("social_user_row_${user.userId}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (activeLiveRoom != null) {
            com.example.ui.components.TikTokLiveAvatarBadge(
                avatarUri = user.avatarUri,
                displayName = user.displayName.ifBlank { "Lala User" },
                activeLiveRoom = activeLiveRoom,
                targetUid = user.userId,
                size = 54.dp,
                frameId = user.equippedFrameId,
                customFrameUrl = user.equippedFrameUrl,
                onAvatarClick = onRowClick,
                onJoinLiveRoom = onJoinLiveRoom
            )
        } else {
            Box {
                FramedUserAvatar(
                    avatarUri = user.avatarUri,
                    displayName = user.displayName.ifBlank { "Lala User" },
                    frameId = user.equippedFrameId,
                    frameAssetUrl = user.equippedFrameUrl,
                    frameScale = user.equippedFrameScale,
                    size = 54.dp,
                    userLevel = level,
                    vipTier = user.vipTier
                )
                if (user.online) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF22C55E))
                            .border(2.dp, Color.White, CircleShape)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = user.displayName.ifBlank { "Lala Creator" },
                    color = inkPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )

                // Level Pill matching Refs 2–4
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = levelColor
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(10.dp)
                        )
                        Text(
                            text = "$level",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Text(
                text = user.bio?.takeIf { it.isNotBlank() } ?: "This user hasn't written anything. Encourage them!",
                color = inkMuted,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        // Right Circle Button matching Refs 2–4:
        // Mutual Follow -> light gray circle with ⇄ (SwapHoriz)
        // One-way Following -> light gray circle with ✓ (Check)
        // Follower not followed back -> lavender circle with + (Add)
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (!isFollowing) Color(0xFFF3E8FF) else Color(0xFFF1F2F6)
                )
                .clickable(onClick = onActionClick)
                .testTag("social_follow_action_${user.userId}"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when {
                    isMutualFriend -> Icons.Rounded.SwapHoriz
                    isFollowing -> Icons.Default.Check
                    else -> Icons.Default.Add
                },
                contentDescription = when {
                    isMutualFriend -> "Mutual Friends"
                    isFollowing -> "Following"
                    else -> "Follow Back"
                },
                tint = if (!isFollowing) Color(0xFF8B3CF8) else Color(0xFF9EA2B0),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PublicUserSocialCard(
    user: PublicProfile,
    isFollowing: Boolean,
    isFriend: Boolean,
    isPendingRequest: Boolean,
    mutualCount: Int,
    onInspect: () -> Unit,
    onToggleFollow: () -> Unit,
    onAddFriend: () -> Unit,
    onRemoveFriend: () -> Unit,
    onChat: () -> Unit,
    onAudioCall: () -> Unit,
    onVideoCall: () -> Unit,
    onGift: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = VelvetCardDark,
        border = BorderStroke(1.dp, VelvetOutlineDark),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(52.dp)) {
                    if (!user.avatarUri.isNullOrBlank()) {
                        LalaAsyncImage(
                            model = user.avatarUri,
                            contentDescription = "${user.displayName} avatar",
                            contentScale = ContentScale.Crop,
                            allowRetryOnError = false,
                            fallbackContent = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Brush.linearGradient(listOf(RoyalViolet, NeonOrchid))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(user.displayName.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .border(2.dp, if (user.vipTier > 0) ChampagneGold else ElectricViolet, CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(RoyalViolet, NeonOrchid))),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(user.displayName.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(13.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(if (user.online) EmeraldLive else OnDarkMuted)
                            .border(2.dp, VelvetCardDark, CircleShape)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(user.displayName, color = OnDarkPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        com.example.ui.components.BlueTickBadge(
                            blueTickVerified = user.blueTickVerified,
                            faceVerificationStatus = user.faceVerificationStatus,
                            size = 16.dp
                        )
                        if (user.vipTier > 0) {
                            Text(
                                "VIP${user.vipTier}",
                                color = MidnightObsidian,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(ChampagneGold)
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        if (user.hostVerified) {
                            Icon(Icons.Default.Verified, contentDescription = "Verified Host", tint = SkyCyan, modifier = Modifier.size(16.dp))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "ID ${user.lalaId} • ${user.followersCount} followers" +
                                (if (mutualCount > 0) " • $mutualCount mutual" else ""),
                            color = OnDarkMuted,
                            fontSize = 12.sp
                        )
                        if (user.hasActiveBlueTick()) {
                            com.example.ui.components.FaceVerificationStatusChip(
                                statusCode = user.faceVerificationStatus,
                                blueTickVerified = true,
                                darkSurface = true
                            )
                        }
                    }
                    if (!user.agencyName.isNullOrBlank()) {
                        Text(
                            "Agency: ${user.agencyName} (${user.agencyCode ?: "Official"})",
                            color = ChampagneGold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onToggleFollow,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isFollowing) VelvetCardElevated else RoyalViolet,
                        contentColor = OnDarkPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (isFollowing) "Following" else "+ Follow", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                if (isFriend) {
                    OutlinedButton(
                        onClick = onRemoveFriend,
                        border = BorderStroke(1.dp, EmeraldLive),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Friends ✓", color = EmeraldLive, fontSize = 12.sp)
                    }
                } else {
                    OutlinedButton(
                        onClick = onAddFriend,
                        enabled = !isPendingRequest,
                        border = BorderStroke(1.dp, ElectricViolet),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (isPendingRequest) "Requested" else "Add Friend", color = ElectricViolet, fontSize = 12.sp)
                    }
                }

                IconButton(onClick = onChat, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "Message", tint = SkyCyan)
                }
                IconButton(onClick = onAudioCall, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Call, contentDescription = "Audio Call", tint = EmeraldLive)
                }
                IconButton(onClick = onVideoCall, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = NeonOrchid)
                }
                IconButton(onClick = onGift, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Default.CardGiftcard, contentDescription = "Send Gift", tint = ChampagneGold)
                }
            }
        }
    }
}

@Composable
private fun PublicProfileDetailDialog(
    user: PublicProfile,
    activeLiveRoom: com.example.data.LiveRoom? = null,
    mutualFriends: List<PublicProfile>,
    isFollowing: Boolean,
    isFriend: Boolean,
    onDismiss: () -> Unit,
    onJoinLiveRoom: (com.example.data.LiveRoom) -> Unit = {},
    onToggleFollow: () -> Unit,
    onChat: () -> Unit,
    onAudioCall: () -> Unit,
    onVideoCall: () -> Unit,
    onSendGift: () -> Unit,
    onShare: () -> Unit,
    onBlock: () -> Unit,
    onReport: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepVioletSurface,
        titleContentColor = OnDarkPrimary,
        textContentColor = OnDarkSecondary,
        title = {
            Column {
                if (!user.coverUri.isNullOrBlank()) {
                    LalaAsyncImage(
                        model = user.coverUri,
                        contentDescription = "Cover photo",
                        contentScale = ContentScale.Crop,
                        allowRetryOnError = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(86.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.example.ui.components.TikTokLiveAvatarBadge(
                        avatarUri = user.avatarUri,
                        displayName = user.displayName,
                        activeLiveRoom = activeLiveRoom,
                        targetUid = user.userId,
                        size = 44.dp,
                        frameId = user.equippedFrameId,
                        customFrameUrl = user.equippedFrameUrl,
                        onAvatarClick = {},
                        onJoinLiveRoom = onJoinLiveRoom
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(user.displayName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            CompactLevelBadge(level = user.userLevel.coerceIn(1, 100))
                            CompactStreamingLevelBadge(streamingLevel = user.streamingLevel.coerceIn(1, 25))
                        }
                    }
                    Text(
                        if (user.online) "● Online" else "○ Offline",
                        color = if (user.online) EmeraldLive else OnDarkMuted,
                        fontSize = 12.sp
                    )
                }
                if (activeLiveRoom != null) {
                    Spacer(Modifier.height(8.dp))
                    com.example.ui.components.LivePresenceActionPill(
                        activeLiveRoom = activeLiveRoom,
                        targetUid = user.userId,
                        onJoinLiveRoom = onJoinLiveRoom,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text("ID: ${user.lalaId} • Privacy: ${user.profilePrivacy}", fontSize = 12.sp, color = OnDarkMuted)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!user.bio.isNullOrBlank()) Text(user.bio, color = OnDarkPrimary, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Followers: ${user.followersCount}", fontSize = 12.sp, color = OnDarkSecondary)
                    Text("Likes: ${user.totalLikes}", fontSize = 12.sp, color = RoseSpark)
                    Text("Gifts: ${user.receivedGiftsCount}", fontSize = 12.sp, color = ChampagneGold)
                }
                if (!user.agencyName.isNullOrBlank()) {
                    Text("My Agency: ${user.agencyName} • Code: ${user.agencyCode ?: "—"}", color = ChampagneGold, fontSize = 12.sp)
                }
                if (mutualFriends.isNotEmpty()) {
                    Text("Mutual Friends: ${mutualFriends.take(3).joinToString { it.displayName }}", color = SkyCyan, fontSize = 12.sp)
                }
                HorizontalDivider(color = VelvetOutlineDark)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onAudioCall, modifier = Modifier.weight(1f)) { Text("Audio", fontSize = 12.sp) }
                    OutlinedButton(onClick = onVideoCall, modifier = Modifier.weight(1f)) { Text("Video", fontSize = 12.sp) }
                    Button(
                        onClick = onSendGift,
                        colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = MidnightObsidian),
                        modifier = Modifier.weight(1f)
                    ) { Text("Gift", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onShare) { Text("Share", color = SkyCyan) }
                    TextButton(onClick = onBlock) { Text("Block", color = AmberNotice) }
                    TextButton(onClick = onReport) { Text("Report", color = RoseSpark) }
                }
            }
        },
        confirmButton = {
            Button(onClick = onChat, colors = ButtonDefaults.buttonColors(containerColor = RoyalViolet)) {
                Text("Message")
            }
        },
        dismissButton = {
            TextButton(onClick = onToggleFollow) {
                Text(if (isFollowing) "Unfollow" else "Follow", color = ChampagneGold)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyAgencyHubScreen(
    myProfile: UserProfile,
    myOwnAgency: AgentProfile?,
    appSettings: AppSettings,
    socialVm: SocialEconomyViewModel,
    agencyRemovalRequests: List<com.example.data.agent.AgencyRemovalRequest> = emptyList(),
    onRequestAgencyRemoval: (AgentProfile, String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onOpenFullAgentCenter: () -> Unit
) {
    BackHandler(onBack = onBack)
    val verifiedAgency by socialVm.verifiedAgencyPreview.collectAsState()
    val joinRequests by socialVm.agencyJoinRequests.collectAsState()
    val commissions by socialVm.agencyCommissions.collectAsState()
    val publicProfiles by socialVm.publicProfiles.collectAsState()

    var agencyCodeInput by remember { mutableStateOf("") }
    var requestNote by remember { mutableStateOf("") }
    var requestMode by remember { mutableStateOf("join") } // join or transfer
    var showAgencyRemovalDialog by remember { mutableStateOf(false) }
    var removalReason by remember { mutableStateOf("") }

    val mySubmittedRequests = remember(joinRequests) {
        joinRequests.filter { it.userUid == myProfile.userId }
    }
    val incomingForMyAgency = remember(joinRequests) {
        joinRequests.filter { it.targetAgentUid == myProfile.userId && it.status == "pending" }
    }
    val myAgencyCommissions = remember(commissions) {
        commissions.filter { it.agencyUid == myProfile.userId }
    }
    val myAgencyHosts = remember(publicProfiles, myProfile) {
        val targetAgencyUid = myOwnAgency?.agentUid ?: myProfile.hostAgencyUid
        if (targetAgencyUid.isNullOrBlank()) emptyList()
        else publicProfiles.filter { it.agencyUid == targetAgencyUid }
    }

    Scaffold(
        containerColor = MidnightObsidian,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("My Agency & Join by Code", color = OnDarkPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "Default Agency Commission: ${appSettings.defaultAgencyCommission}% (Separate from Host 70%)",
                            color = ChampagneGold,
                            fontSize = 11.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("my_agency_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = OnDarkPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DeepVioletSurface)
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Current Agency Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = VelvetCardDark,
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Business, contentDescription = null, tint = ChampagneGold)
                            Spacer(Modifier.width(8.dp))
                            Text("My Agency Status", color = OnDarkPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        if (myOwnAgency != null) {
                            Text(
                                "Agency Owner: ${myOwnAgency.agencyName}",
                                color = ChampagneGold,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                "Agency ID: ${myOwnAgency.agencyIdCode ?: "AG-LIVE"} • Invite Code: ${myOwnAgency.inviteCode}",
                                color = SkyCyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Commission Rate: ${myOwnAgency.commissionRate}% • Total Commission Earned: ${myOwnAgency.accumulatedEarnings} pts • Hosts: ${myOwnAgency.hostCount}",
                                color = OnDarkSecondary,
                                fontSize = 12.sp
                            )
                            if (!myOwnAgency.parentAgentUid.isNullOrBlank()) {
                                val latestRemoval = agencyRemovalRequests.firstOrNull { it.agencyUid == myOwnAgency.agentUid }
                                Text(
                                    "Assigned Parent Agent: ${myOwnAgency.parentAgencyName ?: "Parent Agent"}",
                                    color = EmeraldLive,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (latestRemoval != null) {
                                    Text(
                                        "Removal Request Status: ${latestRemoval.status.replace("_", " ").uppercase()}",
                                        color = AmberNotice,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showAgencyRemovalDialog = true },
                                    border = BorderStroke(1.dp, RoseSpark),
                                    modifier = Modifier.fillMaxWidth().testTag("agency_owner_request_removal_btn")
                                ) {
                                    Text("Request Removal from Parent Agent (2-Stage CEO Approval)", color = RoseSpark, fontSize = 12.sp)
                                }
                            }
                            Button(
                                onClick = onOpenFullAgentCenter,
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalViolet),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Open Agency Management Portal")
                            }
                        } else if (!myProfile.hostAgencyUid.isNullOrBlank()) {
                            Text(
                                "Joined Agency: ${myProfile.agencyName ?: "Official Agency"}",
                                color = EmeraldLive,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                "Agency Code: ${myProfile.agencyCode ?: "VERIFIED"} • Single-Agency Lock: ${if (appSettings.allowMultiAgency) "Multi-Agency Allowed" else "Active"}",
                                color = OnDarkSecondary,
                                fontSize = 12.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { socialVm.leaveAgencyNow(myProfile) },
                                    border = BorderStroke(1.dp, RoseSpark),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Leave Agency", color = RoseSpark)
                                }
                                Button(
                                    onClick = { requestMode = "transfer" },
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalViolet),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Transfer Agency")
                                }
                            }
                        } else {
                            Text(
                                "You have not joined an agency yet.",
                                color = OnDarkSecondary,
                                fontSize = 13.sp
                            )
                            Text(
                                "Enter an official Agency Code below to verify the agency and submit a join request. Your 70% gift reward share is never reduced by agency commission.",
                                color = OnDarkMuted,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // 2. Join / Transfer Agency by Code
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = VelvetCardDark,
                    border = BorderStroke(1.dp, VelvetOutlineDark)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            if (requestMode == "transfer") "Request Agency Transfer by Code" else "Join an Agency via Agency Code",
                            color = OnDarkPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = agencyCodeInput,
                                onValueChange = { agencyCodeInput = it.uppercase() },
                                label = { Text("Agency Code or ID", color = OnDarkMuted) },
                                placeholder = { Text("e.g. LL123456", color = OnDarkMuted) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ChampagneGold,
                                    unfocusedBorderColor = VelvetOutlineDark,
                                    focusedTextColor = OnDarkPrimary,
                                    unfocusedTextColor = OnDarkPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("agency_code_input")
                            )
                            Button(
                                onClick = { socialVm.verifyAgencyCode(agencyCodeInput) },
                                colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = MidnightObsidian),
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("verify_agency_code_btn")
                            ) {
                                Text("Verify", fontWeight = FontWeight.Bold)
                            }
                        }

                        verifiedAgency?.let { ag ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = DeepVioletSurface,
                                border = BorderStroke(1.dp, EmeraldLive)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("✓ Verified Agency Found", color = EmeraldLive, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text(ag.agencyName, color = OnDarkPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Text(
                                        "Code: ${ag.inviteCode} • Level ${ag.agentLevel} • Agency Commission: ${ag.commissionRate}% • Country: ${ag.country}",
                                        color = OnDarkSecondary,
                                        fontSize = 12.sp
                                    )
                                    OutlinedTextField(
                                        value = requestNote,
                                        onValueChange = { requestNote = it },
                                        label = { Text("Optional Note to Agency Owner", color = OnDarkMuted) },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = RoyalViolet,
                                            unfocusedBorderColor = VelvetOutlineDark,
                                            focusedTextColor = OnDarkPrimary,
                                            unfocusedTextColor = OnDarkPrimary
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            socialVm.submitAgencyRequest(myProfile, ag, requestMode, requestNote, appSettings)
                                            agencyCodeInput = ""
                                            requestNote = ""
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = MidnightObsidian),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("submit_agency_join_btn")
                                    ) {
                                        Text(
                                            if (requestMode == "transfer") "Submit Transfer Request" else "Submit Join Request",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Incoming Requests for Agency Owner
            if (incomingForMyAgency.isNotEmpty()) {
                item {
                    Text(
                        "Pending Host Join Requests (${incomingForMyAgency.size})",
                        color = ChampagneGold,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
                items(incomingForMyAgency, key = { it.id }) { req ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = VelvetCardDark,
                        border = BorderStroke(1.dp, ElectricViolet)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${req.userName} (ID: ${req.userLalaId})", color = OnDarkPrimary, fontWeight = FontWeight.Bold)
                            Text("Type: ${req.requestType.uppercase()} • ${req.note ?: "Applied via agency code"}", color = OnDarkSecondary, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { socialVm.reviewAgencyRequest(req, true) },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = MidnightObsidian),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Approve", fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { socialVm.reviewAgencyRequest(req, false) },
                                    border = BorderStroke(1.dp, RoseSpark),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Reject", color = RoseSpark) }
                            }
                        }
                    }
                }
            }

            // 4. Agency Commission Ledger (4% Separate Commission Report)
            if (myOwnAgency != null) {
                item {
                    Text(
                        "Agency Commission Report (${myAgencyCommissions.size} gift commissions)",
                        color = OnDarkPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
                if (myAgencyCommissions.isEmpty()) {
                    item {
                        EmptySocialCard(
                            "No Commission Earnings Yet",
                            "Whenever your agency hosts receive gifts, ${myOwnAgency.commissionRate}% is automatically credited to your agency account here without reducing the host's 70% share."
                        )
                    }
                } else {
                    items(myAgencyCommissions.take(20), key = { it.id }) { rec ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = VelvetCardDark,
                            border = BorderStroke(1.dp, VelvetOutlineDark)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("Host: ${rec.hostName}", color = OnDarkPrimary, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Gift Volume: ${rec.giftCoinsSpent} coins • Rate: ${rec.commissionRate}%",
                                        color = OnDarkMuted,
                                        fontSize = 12.sp
                                    )
                                }
                                Text(
                                    "+${rec.commissionPoints} pts",
                                    color = EmeraldLive,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // 5. Agency Hosts Roster
            if (myAgencyHosts.isNotEmpty()) {
                item {
                    Text("Agency Members (${myAgencyHosts.size})", color = OnDarkPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                items(myAgencyHosts, key = { it.userId }) { host ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = VelvetCardDark,
                        border = BorderStroke(1.dp, VelvetOutlineDark)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(host.displayName, color = OnDarkPrimary, fontWeight = FontWeight.SemiBold)
                                Text("ID: ${host.lalaId} • Gifts Received: ${host.receivedGiftsCount}", color = OnDarkMuted, fontSize = 12.sp)
                            }
                            Text("${host.rewardPointsTotal} pts", color = ChampagneGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }

            // 6. My Agency Joining History
            item {
                Text("Agency Request History (${mySubmittedRequests.size})", color = OnDarkPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            if (mySubmittedRequests.isEmpty()) {
                item {
                    EmptySocialCard("No Agency Requests Yet", "Your join, transfer, and leave history will be recorded here.")
                }
            } else {
                items(mySubmittedRequests, key = { it.id }) { req ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = VelvetCardDark,
                        border = BorderStroke(1.dp, VelvetOutlineDark)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("${req.targetAgencyName} (${req.targetAgencyCode})", color = OnDarkPrimary, fontWeight = FontWeight.SemiBold)
                                Text("Action: ${req.requestType.uppercase()}", color = OnDarkMuted, fontSize = 12.sp)
                            }
                            val statusColor = when (req.status) {
                                "approved" -> EmeraldLive
                                "rejected" -> RoseSpark
                                else -> ChampagneGold
                            }
                            Text(req.status.uppercase(), color = statusColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    if (showAgencyRemovalDialog && myOwnAgency != null) {
        AlertDialog(
            onDismissRequest = { showAgencyRemovalDialog = false },
            containerColor = VelvetCardDark,
            title = { Text("Request Agency Removal", color = OnDarkPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Stage 1: Your assigned Agent reviews and accepts/rejects.\nStage 2: CEO gives final approval. All historical earnings remain safe.",
                        color = OnDarkSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = removalReason,
                        onValueChange = { removalReason = it },
                        label = { Text("Reason for leaving Agent *", color = OnDarkMuted) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showAgencyRemovalDialog = false }) { Text("Cancel", color = OnDarkMuted) }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRequestAgencyRemoval(myOwnAgency, removalReason.trim())
                        removalReason = ""
                        showAgencyRemovalDialog = false
                    },
                    enabled = removalReason.trim().length >= 4,
                    colors = ButtonDefaults.buttonColors(containerColor = RoseSpark)
                ) { Text("Submit Request") }
            }
        )
    }
}

@Composable
internal fun EmptySocialCard(title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = VelvetCardDark,
        border = BorderStroke(1.dp, VelvetOutlineDark),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, color = OnDarkPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(body, color = OnDarkMuted, fontSize = 12.sp)
        }
    }
}

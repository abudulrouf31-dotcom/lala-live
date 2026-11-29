package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.LalaLiveTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class MomentTopicCard(
    val tag: String,
    val title: String,
    val baseHeat: Int,
    val isHot: Boolean,
    val emoji: String,
    val gradient: List<Color>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SquareScreen(
    currentUid: String,
    posts: List<SquarePost>,
    activeComments: List<SquareComment>,
    followingUids: Set<String> = emptySet(),
    publicProfiles: List<PublicProfile> = emptyList(),
    promoBanners: List<PromoBanner> = emptyList(),
    rooms: List<LiveRoom> = emptyList(),
    giftCatalog: List<GiftCenterItem> = emptyList(),
    effectiveCoins: Long = 0L,
    onBannerClick: (PromoBanner) -> Unit = {},
    onBannerImpression: (PromoBanner) -> Unit = {},
    bannerAudienceContext: com.example.data.banner.BannerAudienceContext = com.example.data.banner.BannerAudienceContext(),
    onPublishPost: (content: String, topicTag: String?, mediaType: String, visibility: String) -> Unit,
    onPublishMediaPost: ((topic: String, content: String, mediaType: String, pickedUris: List<Uri>, visibility: String) -> Unit)? = null,
    onLikePost: (SquarePost) -> Unit,
    onSharePost: (SquarePost) -> Unit = {},
    onSharePostToUser: (SquarePost, PublicProfile) -> Unit = { post, _ -> onSharePost(post) },
    onSendPostGift: (SquarePost, GiftCenterItem, Int) -> Unit = { _, _, _ -> },
    onDeletePost: (String) -> Unit,
    onOpenComments: (String) -> Unit,
    onAddComment: (SquarePost, String) -> Unit,
    onReportPost: (SquarePost) -> Unit,
    onToggleFollow: (PublicProfile) -> Unit = {},
    onStartChatWithProfile: (PublicProfile) -> Unit = {},
    onOpenRoom: (LiveRoom) -> Unit = {},
    onOpenRanking: () -> Unit
) {
    var selectedFeedTab by remember { mutableIntStateOf(1) } // 0 Following, 1 Moments
    var selectedTopic by remember { mutableStateOf<String?>(null) }
    var showSearchOverlay by remember { mutableStateOf(false) }
    var showComposer by remember { mutableStateOf(false) }
    var commentsPost by remember { mutableStateOf<SquarePost?>(null) }
    var giftTargetPost by remember { mutableStateOf<SquarePost?>(null) }
    var shareTargetPost by remember { mutableStateOf<SquarePost?>(null) }
    var previewPhotoUri by remember { mutableStateOf<String?>(null) }

    val profileByUid = remember(publicProfiles) { publicProfiles.associateBy { it.userId } }

    val topicCards = remember {
        listOf(
            MomentTopicCard("#MySignatureMove", "#MySignatureMove", 65894, false, "💃", listOf(Color(0xFF8E54E9), Color(0xFFFF6B9D))),
            MomentTopicCard("#Present Life", "#Present Life", 6146, true, "✨", listOf(Color(0xFF42C2FF), Color(0xFF6BCB77))),
            MomentTopicCard("#Affordable GRWM", "#Affordable GRWM", 4280, true, "💄", listOf(Color(0xFFFF9A8B), Color(0xFFFF6A88))),
            MomentTopicCard("#LalaCreator", "#LalaCreator", 3190, false, "🎬", listOf(Color(0xFF5B6CF6), Color(0xFF8C52FF)))
        )
    }

    val defaultMomentsBanners = remember {
        listOf(
            PoppoDefaultBannerSlide(
                id = "m_1",
                title = "MySignatureMove",
                dateRange = "16/11/2026 - 30/11/2026 (UTC+8)",
                rewardLine = "Win up to 🪙 73,000 rewards",
                badgeEmoji = "🎤",
                gradientColors = listOf(Color(0xFF4C11C8), Color(0xFF9C1BF7), Color(0xFFFF2E93)),
                actionTarget = "ranking"
            ),
            PoppoDefaultBannerSlide(
                id = "m_2",
                title = "Lala Moments Creator Star",
                dateRange = "Weekly Reels & Photo Challenge",
                rewardLine = "Top Creators win VIP + 🪙 50,000",
                badgeEmoji = "👑",
                gradientColors = listOf(Color(0xFF390B9E), Color(0xFF7B19F0), Color(0xFFD91BFF)),
                actionTarget = "ranking"
            ),
            PoppoDefaultBannerSlide(
                id = "m_3",
                title = "Gift Shower on Moments",
                dateRange = "Send Gifts on Any Post",
                rewardLine = "70% Creator Reward Points Live!",
                badgeEmoji = "🎁",
                gradientColors = listOf(Color(0xFF8C14E8), Color(0xFFFF2E93), Color(0xFFFF9636)),
                actionTarget = "ranking"
            ),
            PoppoDefaultBannerSlide(
                id = "m_4",
                title = "Global Voice & Video Party",
                dateRange = "Join Friends Live Anytime",
                rewardLine = "Explore Top Trending Rooms",
                badgeEmoji = "✨",
                gradientColors = listOf(Color(0xFF2B0770), Color(0xFF6B14EC), Color(0xFFE0870B)),
                actionTarget = "ranking"
            )
        )
    }

    val filteredPosts = remember(posts, selectedFeedTab, selectedTopic, followingUids, currentUid) {
        posts.filter { post ->
            val tabOk = when (selectedFeedTab) {
                0 -> post.authorUid == currentUid || post.authorUid in followingUids
                else -> true
            }
            val topicOk = selectedTopic == null || post.topicTag.equals(selectedTopic, ignoreCase = true)
            tabOk && topicOk
        }
    }

    LalaLiveTheme(darkTheme = false) {
        if (showSearchOverlay) {
            UniversalDiscoverySearchScreen(
                currentUid = currentUid,
                publicProfiles = publicProfiles,
                posts = posts,
                rooms = rooms,
                followingUids = followingUids,
                onToggleFollow = onToggleFollow,
                onStartChat = { target ->
                    showSearchOverlay = false
                    onStartChatWithProfile(target)
                },
                onOpenRoom = { room ->
                    showSearchOverlay = false
                    onOpenRoom(room)
                },
                onBack = { showSearchOverlay = false }
            )
            return@LalaLiveTheme
        }

        if (showComposer) {
            PostMomentsScreen(
                publicProfiles = publicProfiles,
                onPublish = { topic, content, mediaType, uris, vis ->
                    if (onPublishMediaPost != null && (uris.isNotEmpty() || mediaType == "reel")) {
                        onPublishMediaPost(topic, content, mediaType, uris, vis)
                    } else {
                        onPublishPost(content, topic.ifBlank { null }, mediaType, vis)
                    }
                },
                onBack = { showComposer = false }
            )
            return@LalaLiveTheme
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(LalaLuxuryColors.LavenderPageBrush)
        ) {
            // Royal Purple → Electric Magenta Wave Header with Crowned LaLa Logo
            LalaRoyalWaveHeader(bottomCornerRadius = 24.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LalaCrownedLogoMark(compact = true)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        LalaGlassCircleIconButton(
                            icon = Icons.Default.Search,
                            contentDescription = "Search users and moments",
                            onClick = { showSearchOverlay = true },
                            modifier = Modifier.testTag("moments_search_btn")
                        )
                        LalaGlassCircleIconButton(
                            icon = Icons.Default.PhotoCamera,
                            contentDescription = "Post Moment or Reel",
                            onClick = { showComposer = true },
                            modifier = Modifier.testTag("moments_compose_btn")
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {
                // Following | Moments Luxury Tab Row
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { selectedFeedTab = 0 }
                                .testTag("moments_tab_following")
                        ) {
                            Text(
                                text = "Following",
                                color = if (selectedFeedTab == 0) LalaLuxuryColors.RoyalPurple else LalaLuxuryColors.InkMuted,
                                fontSize = if (selectedFeedTab == 0) 20.sp else 16.sp,
                                fontWeight = if (selectedFeedTab == 0) FontWeight.ExtraBold else FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (selectedFeedTab == 0) 36.dp else 0.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selectedFeedTab == 0) Brush.horizontalGradient(LalaLuxuryColors.MagentaVioletGradient)
                                        else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                    )
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { selectedFeedTab = 1 }
                                .testTag("moments_tab_moments")
                        ) {
                            Text(
                                text = "Moments",
                                color = if (selectedFeedTab == 1) LalaLuxuryColors.RoyalPurple else LalaLuxuryColors.InkMuted,
                                fontSize = if (selectedFeedTab == 1) 20.sp else 16.sp,
                                fontWeight = if (selectedFeedTab == 1) FontWeight.ExtraBold else FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (selectedFeedTab == 1) 42.dp else 0.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selectedFeedTab == 1) Brush.horizontalGradient(LalaLuxuryColors.MagentaVioletGradient)
                                        else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                    )
                            )
                        }
                    }
                }

                // CEO-Controlled Event Poster Carousel (square_top) with 4 smooth dots
                item {
                    PoppoPromoBannerCarousel(
                        banners = promoBanners,
                        placement = "square_top",
                        defaultSlides = defaultMomentsBanners,
                        audienceContext = bannerAudienceContext,
                        onBannerImpression = onBannerImpression,
                        onRemoteBannerClick = { banner -> onBannerClick(banner) },
                        onDefaultSlideClick = { onOpenRanking() },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                    )
                }

                // Topics Section Header + Elevated Pearl-Lavender Horizontal Topic Cards
                item {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                Icons.Default.LocalFireDepartment,
                                contentDescription = null,
                                tint = Color(0xFFFF6B2B),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Topics",
                                color = LalaLuxuryColors.InkPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { selectedTopic = null }
                        ) {
                            Text(
                                text = if (selectedTopic != null) "All Topics" else "More",
                                color = LalaLuxuryColors.RoyalPurple,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = LalaLuxuryColors.RoyalPurple,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(9.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(topicCards) { tc ->
                            val isSelected = selectedTopic == tc.tag
                            val liveHeat = tc.baseHeat + posts.count { it.topicTag.equals(tc.tag, ignoreCase = true) } * 12
                            Box(modifier = Modifier.padding(top = 5.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (isSelected) Color(0xFFF0E4FF) else LalaLuxuryColors.PearlSurface,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.4.dp else 1.dp,
                                        color = if (isSelected) LalaLuxuryColors.RoyalPurple else LalaLuxuryColors.LavenderBorder
                                    ),
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .width(172.dp)
                                        .height(68.dp)
                                        .clickable {
                                            selectedTopic = if (isSelected) null else tc.tag
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Brush.linearGradient(tc.gradient)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(tc.emoji, fontSize = 23.sp)
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = tc.title,
                                                color = LalaLuxuryColors.InkPrimary,
                                                fontSize = 12.2.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 2,
                                                lineHeight = 14.5.sp,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.LocalFireDepartment,
                                                    contentDescription = null,
                                                    tint = Color(0xFFFF6B2B),
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = liveHeat.toString(),
                                                    color = Color(0xFFE0521B),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                                if (tc.isHot) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Transparent,
                                        shadowElevation = 3.dp,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 2.dp, y = (-5).dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Brush.horizontalGradient(listOf(Color(0xFFFF2E93), Color(0xFFFF5E6C))))
                                    ) {
                                        Text(
                                            text = "Hot",
                                            color = Color.White,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }

                // Feed Posts
                if (filteredPosts.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = LalaLuxuryColors.PearlSurface,
                            border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorder),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = LalaLuxuryColors.RoyalPurple, modifier = Modifier.size(30.dp))
                                Text(
                                    text = if (selectedFeedTab == 0) "No Moments from followed creators yet" else "Be the first to share a Moment!",
                                    color = LalaLuxuryColors.InkPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                LalaRoyalGradientPillButton(
                                    text = "Post a Moment / Reel",
                                    onClick = { showComposer = true },
                                    height = 38.dp,
                                    fontSize = 12.5.sp
                                )
                            }
                        }
                    }
                } else {
                    items(filteredPosts, key = { it.id }) { post ->
                        val authorProfile = profileByUid[post.authorUid]
                        MomentFeedPostCard(
                            post = post,
                            authorProfile = authorProfile,
                            currentUid = currentUid,
                            onLike = { onLikePost(post) },
                            onOpenComments = {
                                onOpenComments(post.id)
                                commentsPost = post
                            },
                            onOpenGift = { giftTargetPost = post },
                            onOpenShare = { shareTargetPost = post },
                            onMessageAuthor = {
                                val target = authorProfile ?: PublicProfile(
                                    userId = post.authorUid,
                                    lalaId = cleanNumericLalaId(post.authorLalaId),
                                    displayName = post.authorName,
                                    countryName = post.authorCountry,
                                    avatarUri = post.authorAvatarUri
                                )
                                onStartChatWithProfile(target)
                            },
                            onDelete = { onDeletePost(post.id) },
                            onReport = { onReportPost(post) },
                            onPreviewPhoto = { previewPhotoUri = it }
                        )
                    }
                }
            }
        }

        // Comments Bottom Sheet
        commentsPost?.let { post ->
            var commentInput by remember { mutableStateOf("") }
            ModalBottomSheet(
                onDismissRequest = { commentsPost = null },
                containerColor = Color.White,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Comments (${activeComments.size})",
                        color = PoppoPalette.InkDark,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (activeComments.isEmpty()) {
                        Text("No comments yet. Say something nice!", color = PoppoPalette.InkMuted, fontSize = 12.5.sp)
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(activeComments, key = { it.id }) { c ->
                                Surface(shape = RoundedCornerShape(10.dp), color = PoppoPalette.PageBg, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(c.authorName, color = PoppoPalette.InkDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(c.text, color = PoppoPalette.InkSecondary, fontSize = 12.5.sp)
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = commentInput,
                            onValueChange = { commentInput = it },
                            placeholder = { Text("Add a comment...", fontSize = 13.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = {
                                if (commentInput.isNotBlank()) {
                                    onAddComment(post, commentInput.trim())
                                    commentInput = ""
                                }
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(PoppoPalette.IndigoPill)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send comment", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Gift on Post Sheet
        giftTargetPost?.let { post ->
            PostGiftBottomSheet(
                post = post,
                gifts = giftCatalog.ifEmpty { SocialEconomyCatalogs.defaultGiftCatalog },
                myCoins = effectiveCoins,
                onSendGift = { gift, qty -> onSendPostGift(post, gift, qty) },
                onDismiss = { giftTargetPost = null }
            )
        }

        // In-App Share Post Sheet
        shareTargetPost?.let { post ->
            InAppSharePostBottomSheet(
                currentUid = currentUid,
                publicProfiles = publicProfiles,
                onShareToUser = { target -> onSharePostToUser(post, target) },
                onDismiss = { shareTargetPost = null }
            )
        }

        // Full-screen Moments Photo Lightbox
        previewPhotoUri?.let { uri ->
            Dialog(
                onDismissRequest = { previewPhotoUri = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.94f))
                        .clickable { previewPhotoUri = null },
                    contentAlignment = Alignment.Center
                ) {
                    LalaAsyncImage(
                        model = uri,
                        contentDescription = "Full photo preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    )
                    IconButton(
                        onClick = { previewPhotoUri = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(12.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close preview", tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun MomentFeedPostCard(
    post: SquarePost,
    authorProfile: PublicProfile?,
    currentUid: String,
    onLike: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenGift: () -> Unit,
    onOpenShare: () -> Unit,
    onMessageAuthor: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    onPreviewPhoto: (String) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val hasLiked = currentUid in post.likedByUids
    val hasShared = currentUid in post.sharedByUids
    val avatarModel = authorProfile?.avatarUri?.takeIf { it.isNotBlank() }
        ?: post.authorAvatarUri?.takeIf { it.isNotBlank() }
    val flag = LalaCatalogs.countryFlags[post.authorCountry] ?: LalaCatalogs.countryFlags[authorProfile?.countryCode ?: ""] ?: "🌐"
    val dateLabel = remember(post.createdAt) {
        val ms = (post.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L)) * 1000L
        SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(ms))
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = LalaLuxuryColors.PearlSurface,
        border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorder),
        shadowElevation = 2.5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Header Row: Avatar, Name + Flag, Level pills, 3-dot Menu
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FramedUserAvatar(
                avatarUri = avatarModel,
                displayName = post.authorName,
                frameId = authorProfile?.equippedFrameId,
                size = 44.dp
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = post.authorName,
                        color = PoppoPalette.InkDark,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(text = flag, fontSize = 12.sp)
                    if ((authorProfile?.userLevel ?: 0) > 1) {
                        CompactLevelBadge(level = authorProfile!!.userLevel)
                    }
                    if ((authorProfile?.streamingLevel ?: 0) > 1) {
                        CompactStreamingLevelBadge(streamingLevel = authorProfile!!.streamingLevel)
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isFemale = post.authorGender.equals("female", ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isFemale) Color(0xFFFF6E9F) else Color(0xFF39C5FF)
                    ) {
                        Text(
                            text = if (isFemale) "♀ 22" else "♂ 25",
                            color = Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = "ID ${cleanNumericLalaId(post.authorLalaId)}",
                        color = PoppoPalette.InkMuted,
                        fontSize = 10.5.sp
                    )
                }
            }
            Box {
                IconButton(onClick = { showMenu = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Options", tint = PoppoPalette.InkMuted, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    if (post.authorUid != currentUid) {
                        DropdownMenuItem(
                            text = { Text("Message ${post.authorName}") },
                            onClick = { showMenu = false; onMessageAuthor() }
                        )
                        DropdownMenuItem(
                            text = { Text("Report Moment") },
                            onClick = { showMenu = false; onReport() }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("Delete Moment", color = MaterialTheme.colorScheme.error) },
                            onClick = { showMenu = false; onDelete() }
                        )
                    }
                }
            }
        }

        // Indented Content Body matching Poppo clean timeline style
        Column(
            modifier = Modifier.padding(start = 50.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!post.topicTag.isNullOrBlank()) {
                Text(
                    text = post.topicTag,
                    color = PoppoPalette.IndigoPill,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = post.content,
                color = PoppoPalette.InkDark,
                fontSize = 13.5.sp,
                lineHeight = 19.sp
            )

            // Photo / Multi-Photo / Video / Reel preview (supports Cloud Storage URLs & Base64 data URIs)
            val validMedia = remember(post.mediaUris) { post.mediaUris.filter { it.isNotBlank() } }
            if (validMedia.isNotEmpty() || post.mediaType == "reel" || post.mediaType == "video") {
                val isVideoOrReel = post.mediaType == "video" || post.mediaType == "reel"
                if (!isVideoOrReel && validMedia.size > 1) {
                    val displayPhotos = validMedia.take(3)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        displayPhotos.forEach { photoUri ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(if (displayPhotos.size == 2) 152.dp else 112.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFF0F1F8))
                                    .clickable { onPreviewPhoto(photoUri) }
                            ) {
                                LalaAsyncImage(
                                    model = photoUri,
                                    contentDescription = "Moment photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                } else {
                    val firstMedia = validMedia.firstOrNull()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .height(204.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(listOf(Color(0xFF282442), Color(0xFF4F3B78)))
                            )
                            .clickable(enabled = !firstMedia.isNullOrBlank() && !isVideoOrReel) {
                                firstMedia?.let(onPreviewPhoto)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (!firstMedia.isNullOrBlank()) {
                            LalaAsyncImage(
                                model = firstMedia,
                                contentDescription = "Moment media",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (isVideoOrReel) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play video", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Black.copy(alpha = 0.55f),
                                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                            ) {
                                Text(
                                    text = if (post.mediaType == "reel") "REEL" else "VIDEO",
                                    color = Color.White,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Date stamp
            Text(text = dateLabel, color = PoppoPalette.InkMuted, fontSize = 11.sp)

            // Sleek Bottom Action Row: Share (1/UID) | Gift | Comment | Like (1/UID)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenShare)
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .testTag("moment_share_${post.id}")
                ) {
                    Icon(
                        Icons.Default.Share,
                        contentDescription = "Share to user",
                        tint = if (hasShared) PoppoPalette.IndigoPill else PoppoPalette.InkSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                    if (post.sharesCount > 0) {
                        Text(
                            formatCompactCount(post.sharesCount),
                            color = if (hasShared) PoppoPalette.IndigoPill else PoppoPalette.InkSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Gift on Post
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenGift)
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("moment_gift_${post.id}")
                    ) {
                        Icon(
                            Icons.Default.CardGiftcard,
                            contentDescription = "Send gift on post",
                            tint = Color(0xFFFF7B3D),
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = if (post.giftsCount > 0) formatCompactCount(post.giftsCount) else "Gift",
                            color = Color(0xFFFF7B3D),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Comment
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenComments)
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Chat,
                            contentDescription = "Comments",
                            tint = PoppoPalette.InkSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = formatCompactCount(post.commentsCount),
                            color = PoppoPalette.InkSecondary,
                            fontSize = 11.5.sp
                        )
                    }

                    // Like (Strictly 1 like per UID/Gmail)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onLike)
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("moment_like_${post.id}")
                    ) {
                        Icon(
                            imageVector = if (hasLiked) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Like moment",
                            tint = if (hasLiked) PoppoPalette.HeartRed else PoppoPalette.InkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = formatCompactCount(post.likesCount),
                            color = if (hasLiked) PoppoPalette.HeartRed else PoppoPalette.InkSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = if (hasLiked) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
    }
}

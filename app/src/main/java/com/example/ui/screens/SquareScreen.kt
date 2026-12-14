package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LocalFlorist
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.GiftCenterItem
import com.example.data.LiveRoom
import com.example.data.PromoBanner
import com.example.data.PublicProfile
import com.example.data.SocialEconomyCatalogs
import com.example.data.SquareComment
import com.example.data.SquarePost
import com.example.ui.components.FramedUserAvatar
import com.example.ui.components.LalaAsyncImage
import com.example.ui.components.LalaFullScreenVideoDialog
import com.example.ui.components.LalaVideoThumbnailCard
import com.example.ui.components.PoppoPalette
import com.example.ui.components.TikTokLiveAvatarBadge
import com.example.ui.components.UniversalDiscoverySearchScreen
import com.example.ui.components.cleanNumericLalaId
import com.example.ui.components.formatCompactCount
import com.example.ui.components.resolveUserActiveLiveRoom
import com.example.ui.theme.LocalLalaBrand
import com.example.ui.theme.lalaScreenCanvasBrush
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Crisp HD Moments Screen matching Reference Screenshot 3:
 * - Soft pastel-lavender top fade onto pure crisp white canvas
 * - Header: Follow | Popular (bold + short purple underline) + subtle Search
 * - Airy crisp white feed cards: framed avatar + author name + subtle Follow + 👋 Hi pill + ...
 *   edge-to-edge sharp photo/video with mute toggle, date stamp, and clean ♡ / 💬 / ↪ / 🌷 action row
 * - Expandable bottom-right circular white FAB (+/×) that fans out 3 colorful quick-create buttons
 *   (Pink Video, Orange Gallery, Indigo Camera)
 */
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
    isSendingGift: Boolean = false,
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
    onRefresh: () -> Unit = {},
    onOpenRanking: () -> Unit
) {
    @Suppress("UNUSED_EXPRESSION")
    promoBanners; onBannerClick; onBannerImpression; bannerAudienceContext; onOpenRanking

    val context = LocalContext.current
    var selectedFeedTab by remember { mutableIntStateOf(1) } // 0 Follow, 1 Popular
    var showSearchOverlay by remember { mutableStateOf(false) }
    var showComposer by remember { mutableStateOf(false) }
    var composerInitialMediaType by remember { mutableStateOf("text") }
    var composerInitialUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var fabExpanded by remember { mutableStateOf(false) }
    var commentsPost by remember { mutableStateOf<SquarePost?>(null) }
    var giftTargetPost by remember { mutableStateOf<SquarePost?>(null) }
    var shareTargetPost by remember { mutableStateOf<SquarePost?>(null) }
    var previewPhotoUri by remember { mutableStateOf<String?>(null) }
    var previewVideoData by remember { mutableStateOf<Pair<String, String>?>(null) }

    val directCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUri
        pendingCameraUri = null
        if (success && captured != null) {
            composerInitialMediaType = "image"
            composerInitialUris = listOf(captured)
            showComposer = true
        }
    }

    val launchDirectCamera: () -> Unit = {
        runCatching {
            val captureUri = createMomentCameraCaptureUri(context)
            pendingCameraUri = captureUri
            directCameraLauncher.launch(captureUri)
        }.onFailure {
            Toast.makeText(context, "Unable to open camera on this device", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchDirectCamera()
        } else {
            Toast.makeText(context, "Camera permission is required to take a photo", Toast.LENGTH_SHORT).show()
        }
    }

    val directPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        if (uris.isNotEmpty()) {
            composerInitialMediaType = "image"
            composerInitialUris = uris.take(3)
            showComposer = true
        }
    }

    val directVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            composerInitialMediaType = "video"
            composerInitialUris = listOf(uri)
            showComposer = true
        }
    }

    val profileByUid = remember(publicProfiles) { publicProfiles.associateBy { it.userId } }

    val filteredPosts = remember(posts, selectedFeedTab, followingUids, currentUid) {
        posts.filter { post ->
            when (selectedFeedTab) {
                0 -> post.authorUid == currentUid || post.authorUid in followingUids
                else -> true
            }
        }
    }

    val brand = LocalLalaBrand.current
    val accent = MaterialTheme.colorScheme.primary
    val activeHighlight = if (brand.isDark) brand.gold else accent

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
        return
    }

    if (showComposer) {
        PostMomentsScreen(
            publicProfiles = publicProfiles,
            initialMediaType = composerInitialMediaType,
            initialPickedUris = composerInitialUris,
            onPublish = { topic, content, mediaType, uris, vis ->
                if (onPublishMediaPost != null && (uris.isNotEmpty() || mediaType == "reel")) {
                    onPublishMediaPost(topic, content, mediaType, uris, vis)
                } else {
                    onPublishPost(content, topic.ifBlank { null }, mediaType, vis)
                }
            },
            onBack = {
                showComposer = false
                composerInitialMediaType = "text"
                composerInitialUris = emptyList()
            }
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
    ) {
        // Refined Pro ambient top sheen
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to brand.headerMid.copy(alpha = if (brand.isDark) 0.34f else 0.10f),
                        0.60f to brand.headerEnd.copy(alpha = if (brand.isDark) 0.10f else 0.03f),
                        1.0f to Color.Transparent
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // 1. Clean Pro Header: Follow | Popular
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    listOf("Follow", "Popular").forEachIndexed { idx, label ->
                        val selected = selectedFeedTab == idx
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedFeedTab = idx }
                                .padding(vertical = 2.dp)
                                .testTag("moments_tab_${label.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                style = if (selected) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                                color = if (selected) brand.inkPrimary else brand.inkMuted,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (selected) 22.dp else 0.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(Brush.horizontalGradient(listOf(accent, brand.gold)))
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("moments_refresh_btn")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(brand.cardSurface)
                            .border(1.dp, brand.cardBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh Moments",
                            tint = brand.inkPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                IconButton(
                    onClick = { showSearchOverlay = true },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("moments_search_btn")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(brand.cardSurface)
                            .border(1.dp, brand.cardBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search Moments",
                            tint = brand.inkPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // 2. Elevated Pro Moments Feed
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("moments_feed_list"),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (filteredPosts.isEmpty()) {
                    item(key = "moments_empty") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = brand.cardSurface,
                            border = BorderStroke(1.dp, brand.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = activeHighlight,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = if (selectedFeedTab == 0) "No Moments from followed creators yet"
                                    else "Be the first to share a Moment",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = brand.inkPrimary
                                )
                                Button(
                                    onClick = { showComposer = true },
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                                ) {
                                    Text("Post Moment", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    items(filteredPosts, key = { it.id }) { post ->
                        val authorProfile = profileByUid[post.authorUid]
                        val isFollowingAuthor = post.authorUid in followingUids
                        val authorLiveRoom = resolveUserActiveLiveRoom(
                            targetUid = post.authorUid,
                            rooms = rooms,
                            profile = authorProfile
                        )
                        CrispMomentPostCard(
                            post = post,
                            authorProfile = authorProfile,
                            authorLiveRoom = authorLiveRoom,
                            currentUid = currentUid,
                            isFollowingAuthor = isFollowingAuthor,
                            onJoinLiveRoom = onOpenRoom,
                            onToggleFollow = {
                                val target = authorProfile ?: PublicProfile(
                                    userId = post.authorUid,
                                    lalaId = cleanNumericLalaId(post.authorLalaId),
                                    displayName = post.authorName,
                                    countryName = post.authorCountry,
                                    avatarUri = post.authorAvatarUri
                                )
                                onToggleFollow(target)
                            },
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
                            onPreviewPhoto = { previewPhotoUri = it },
                            onPlayVideo = { url ->
                                previewVideoData = url to (post.content.take(48).ifBlank { "${post.authorName}'s Video" })
                            }
                        )
                    }
                }
            }
        }

            // 3. Expandable Bottom-Right Arc Composer FAB (Exact Screenshot 3)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 18.dp),
                contentAlignment = Alignment.BottomEnd
            ) {
                // Top-left Pink Video FAB — opens video upload picker directly
                AnimatedVisibility(
                    visible = fabExpanded,
                    enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                    modifier = Modifier.offset(x = (-14).dp, y = (-88).dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFFF4D9E),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(52.dp)
                            .clickable {
                                fabExpanded = false
                                directVideoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            }
                            .testTag("moments_fab_video")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Movie,
                                contentDescription = "Upload Video",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                // Mid-left Orange Gallery FAB — opens picture upload picker directly
                AnimatedVisibility(
                    visible = fabExpanded,
                    enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                    modifier = Modifier.offset(x = (-74).dp, y = (-42).dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFFF9547),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(52.dp)
                            .clickable {
                                fabExpanded = false
                                directPhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("moments_fab_gallery")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoLibrary,
                                contentDescription = "Upload Photo",
                                tint = Color.White,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    }
                }

                // Bottom-left Indigo Camera FAB — opens device camera directly
                AnimatedVisibility(
                    visible = fabExpanded,
                    enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                    modifier = Modifier.offset(x = (-66).dp, y = 26.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF6B78FF),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(52.dp)
                            .clickable {
                                fabExpanded = false
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    launchDirectCamera()
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            }
                            .testTag("moments_fab_camera")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = "Open Camera",
                                tint = Color.White,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                    }
                }

                // Main Pro Circular + / × FAB
                Surface(
                    shape = CircleShape,
                    color = accent,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.2.dp, brand.gold.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .size(56.dp)
                        .clickable { fabExpanded = !fabExpanded }
                        .testTag("moments_compose_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (fabExpanded) Icons.Default.Close else Icons.Default.Add,
                            contentDescription = if (fabExpanded) "Close menu" else "Create Moment",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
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
                containerColor = brand.cardSurface,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Comments (${activeComments.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = brand.inkPrimary
                    )
                    if (activeComments.isEmpty()) {
                        Text("No comments yet. Say something nice!", style = MaterialTheme.typography.bodyMedium, color = brand.inkMuted)
                    } else {
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(activeComments, key = { it.id }) { c ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = brand.subtleSurface,
                                    border = BorderStroke(1.dp, brand.cardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(c.authorName, style = MaterialTheme.typography.labelMedium, color = brand.inkPrimary, fontWeight = FontWeight.Bold)
                                        Text(c.text, style = MaterialTheme.typography.bodyMedium, color = brand.inkSecondary)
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
                            placeholder = { Text("Add a comment...", style = MaterialTheme.typography.bodyMedium) },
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
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(accent)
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
                isSendingGift = isSendingGift,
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

        // Full-screen Photo Lightbox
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

        // Full-screen Video / Reel Player
        previewVideoData?.let { (videoUrl, videoTitle) ->
            LalaFullScreenVideoDialog(
                videoUrl = videoUrl,
                title = videoTitle,
                onDismiss = { previewVideoData = null }
            )
        }
}

@Composable
private fun CrispMomentPostCard(
    post: SquarePost,
    authorProfile: PublicProfile?,
    authorLiveRoom: LiveRoom?,
    currentUid: String,
    isFollowingAuthor: Boolean,
    onJoinLiveRoom: (LiveRoom) -> Unit,
    onToggleFollow: () -> Unit,
    onLike: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenGift: () -> Unit,
    onOpenShare: () -> Unit,
    onMessageAuthor: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    onPreviewPhoto: (String) -> Unit,
    onPlayVideo: (String) -> Unit
) {
    val brand = LocalLalaBrand.current
    val accent = MaterialTheme.colorScheme.primary
    var showMenu by remember { mutableStateOf(false) }
    var videoMuted by remember { mutableStateOf(true) }
    val hasLiked = currentUid in post.likedByUids
    val avatarModel = authorProfile?.avatarUri?.takeIf { it.isNotBlank() }
        ?: post.authorAvatarUri?.takeIf { it.isNotBlank() }
    val dateLabel = remember(post.createdAt) {
        val ms = (post.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L)) * 1000L
        SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(ms))
    }
    val likeScale by animateFloatAsState(
        targetValue = if (hasLiked) 1.18f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "moment_like_scale"
    )

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = brand.cardSurface,
        border = BorderStroke(1.dp, brand.cardBorder),
        shadowElevation = if (brand.isDark) 0.dp else 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("moment_card_${post.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            // Author Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TikTokLiveAvatarBadge(
                    avatarUri = avatarModel,
                    displayName = post.authorName,
                    activeLiveRoom = authorLiveRoom,
                    targetUid = post.authorUid,
                    size = 44.dp,
                    frameId = authorProfile?.equippedFrameId,
                    customFrameUrl = authorProfile?.equippedFrameUrl,
                    onAvatarClick = {
                        if (post.authorUid != currentUid) onMessageAuthor()
                    },
                    onJoinLiveRoom = onJoinLiveRoom
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = post.authorName.ifBlank { "Lala Creator" },
                            style = MaterialTheme.typography.titleMedium,
                            color = brand.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (post.authorUid != currentUid) {
                            Text(
                                text = if (isFollowingAuthor) "• Following" else "• Follow",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isFollowingAuthor) brand.inkMuted else (if (brand.isDark) brand.gold else accent),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onToggleFollow)
                                    .padding(horizontal = 2.dp)
                            )
                        }
                    }
                    val isFemale = post.authorGender.equals("female", ignoreCase = true)
                    val level = (authorProfile?.userLevel ?: 1).coerceAtLeast(1)
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isFemale) brand.roseContainer else brand.accentPillBg
                    ) {
                        Text(
                            text = if (isFemale) "♀ $level" else "♂ $level",
                            color = if (isFemale) brand.rose else brand.cyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                if (post.authorUid != currentUid) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = brand.accentPillBg,
                        border = BorderStroke(1.dp, brand.cardBorder),
                        modifier = Modifier.clickable(onClick = onMessageAuthor)
                    ) {
                        Text(
                            text = "👋 Hi",
                            style = MaterialTheme.typography.labelMedium,
                            color = brand.accentPillText,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                Box {
                    IconButton(onClick = { showMenu = true }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.MoreHoriz,
                            contentDescription = "Options",
                            tint = brand.inkMuted,
                            modifier = Modifier.size(20.dp)
                        )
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

            // Caption
            if (post.content.isNotBlank()) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = post.content,
                        style = MaterialTheme.typography.bodyLarge,
                        color = brand.inkPrimary
                    )
                    if (!post.topicTag.isNullOrBlank()) {
                        Text(
                            text = post.topicTag,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (brand.isDark) brand.gold else accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Smooth Rounded Framed Media Showcase
            val validMedia = remember(post.mediaUris) { post.mediaUris.filter { it.isNotBlank() } }
            if (validMedia.isNotEmpty() || post.mediaType == "reel" || post.mediaType == "video") {
                val isVideoOrReel = post.mediaType == "video" || post.mediaType == "reel"
                if (!isVideoOrReel && validMedia.size > 1) {
                    val displayPhotos = validMedia.take(3)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        displayPhotos.forEach { photoUri ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(if (displayPhotos.size == 2) 190.dp else 135.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(brand.subtleSurface)
                                    .border(1.dp, brand.cardBorder, RoundedCornerShape(14.dp))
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
                } else if (isVideoOrReel) {
                    val firstMedia = validMedia.firstOrNull()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .height(312.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF101422))
                            .border(1.dp, brand.cardBorder, RoundedCornerShape(16.dp))
                    ) {
                        LalaVideoThumbnailCard(
                            videoSource = firstMedia,
                            badgeLabel = if (post.mediaType == "reel") "REEL" else "VIDEO",
                            onPlayClick = if (!firstMedia.isNullOrBlank()) {
                                { onPlayVideo(firstMedia) }
                            } else null,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("moment_video_card_${post.id}")
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(12.dp)
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.5f))
                                .clickable { videoMuted = !videoMuted },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (videoMuted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,
                                contentDescription = if (videoMuted) "Muted" else "Unmuted",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else {
                    val firstMedia = validMedia.firstOrNull()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .height(292.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(brand.subtleSurface)
                            .border(1.dp, brand.cardBorder, RoundedCornerShape(16.dp))
                            .clickable(enabled = !firstMedia.isNullOrBlank()) {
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
                    }
                }
            }

            // Subtle Date Stamp
            Text(
                text = dateLabel,
                style = MaterialTheme.typography.bodySmall,
                color = brand.inkMuted,
                modifier = Modifier.padding(horizontal = 14.dp)
            )

            // Clean Action Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(26.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onLike)
                            .padding(vertical = 4.dp)
                            .testTag("moment_like_${post.id}")
                    ) {
                        Icon(
                            imageVector = if (hasLiked) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Like",
                            tint = if (hasLiked) brand.rose else brand.inkMuted,
                            modifier = Modifier
                                .size(22.dp)
                                .scale(likeScale)
                        )
                        Text(
                            text = formatCompactCount(post.likesCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (hasLiked) brand.rose else brand.inkMuted
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenComments)
                            .padding(vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = "Comments",
                            tint = brand.inkMuted,
                            modifier = Modifier.size(21.dp)
                        )
                        Text(
                            text = formatCompactCount(post.commentsCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = brand.inkMuted
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenShare)
                            .padding(vertical = 4.dp)
                            .testTag("moment_share_${post.id}")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Reply,
                            contentDescription = "Share",
                            tint = brand.inkMuted,
                            modifier = Modifier.size(21.dp)
                        )
                        Text(
                            text = formatCompactCount(post.sharesCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = brand.inkMuted
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenGift)
                        .padding(vertical = 4.dp)
                        .testTag("moment_gift_${post.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LocalFlorist,
                        contentDescription = "Send Gift",
                        tint = brand.gold,
                        modifier = Modifier.size(21.dp)
                    )
                    Text(
                        text = formatCompactCount(post.giftsCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = brand.inkSecondary
                    )
                }
            }
        }
    }
}

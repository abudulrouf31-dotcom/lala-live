package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.GlobalUserSearchStore
import com.example.data.LalaCatalogs
import com.example.data.LiveRoom
import com.example.data.PromoBanner
import com.example.data.PublicProfile
import com.example.data.SquarePost
import com.example.data.live.LiveRoomLifecycleEngine
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

import com.example.ui.theme.LocalLalaBrand

object PoppoPalette {
    val HeaderTopBlue = Color(0xFFEAEEF8)
    val HeaderTopPink = Color(0xFFF3EDF9)
    val PageBg = Color(0xFFF3F5FA)
    val CardWhite = Color(0xFFFFFFFF)
    val InkDark = Color(0xFF111626)
    val InkSecondary = Color(0xFF4F5A75)
    val InkMuted = Color(0xFF7D87A1)
    val Hairline = Color(0xFFE1E6F2)
    val IndigoPill = Color(0xFF5348D6)
    val SoftIndigoBg = Color(0xFFECEEFF)
    val ChipNeutralBg = Color(0xFFEEF1F8)
    val GoldTrophy = Color(0xFFE8BE63)
    val LiveCoralStart = Color(0xFFF04E7E)
    val LiveCoralEnd = Color(0xFF6E5CF6)
    val PartyAmberStart = Color(0xFF5348D6)
    val PartyAmberEnd = Color(0xFF38BDF8)
    val TagBlueBg = Color(0xFFECEEFF)
    val TagBlueText = Color(0xFF4C3FD6)
    val TagAmberBg = Color(0xFFFDF4DE)
    val TagAmberText = Color(0xFFB88424)
    val HeartRed = Color(0xFFF04E7E)
    val FlameOrange = Color(0xFFF58238)
}

fun poppoPastelHeaderBrush(): Brush = Brush.horizontalGradient(
    colors = listOf(
        Color(0xFF141A30),
        Color(0xFF282D5E),
        Color(0xFF5348D6)
    )
)

fun cleanNumericLalaId(raw: String?): String {
    val digits = raw.orEmpty().replace(Regex("[^0-9]"), "")
    return digits.ifBlank { "5000000" }
}

fun formatCompactCount(count: Int): String = when {
    count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000f)
    count >= 1_000 -> String.format("%.1fk", count / 1_000f)
    else -> count.toString()
}

@Composable
fun LiveEqualizerBars(
    tint: Color = Color.White,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "eq")
    val h1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "b1"
    )
    val h2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(360), RepeatMode.Reverse),
        label = "b2"
    )
    val h3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse),
        label = "b3"
    )
    Row(
        modifier = modifier.height(11.dp),
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Box(
            Modifier
                .width(2.dp)
                .fillMaxHeight(h1)
                .clip(RoundedCornerShape(1.dp))
                .background(tint)
        )
        Box(
            Modifier
                .width(2.dp)
                .fillMaxHeight(h2)
                .clip(RoundedCornerShape(1.dp))
                .background(tint)
        )
        Box(
            Modifier
                .width(2.dp)
                .fillMaxHeight(h3)
                .clip(RoundedCornerShape(1.dp))
                .background(tint)
        )
    }
}

data class PoppoDefaultBannerSlide(
    val id: String,
    val title: String,
    val dateRange: String,
    val rewardLine: String,
    val badgeEmoji: String,
    val gradientColors: List<Color>,
    val actionTarget: String = "ranking"
)

private sealed interface ResolvedBannerItem {
    data class Remote(val banner: PromoBanner) : ResolvedBannerItem
    data class Fallback(val slide: PoppoDefaultBannerSlide) : ResolvedBannerItem
}

/**
 * Global CEO-Controlled Promotional Banner Carousel:
 * - Evaluates live CEO banners via [com.example.data.banner.BannerDeliveryEngine] (active + published,
 *   start/expiry date enforcement, `"all"` global & multi-placement matching, audience targeting,
 *   and deterministic priority ordering).
 * - Displays uploaded image posters cleanly full-bleed (no unwanted overlay text).
 * - Supports video banners with crisp Play indicator and tap playback/routing.
 * - Crash-proof pager bounds when banners update in real time from Firestore.
 */
@Composable
fun PoppoPromoBannerCarousel(
    banners: List<PromoBanner>,
    placement: String,
    defaultSlides: List<PoppoDefaultBannerSlide>,
    onRemoteBannerClick: (PromoBanner) -> Unit,
    onDefaultSlideClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    audienceContext: com.example.data.banner.BannerAudienceContext = com.example.data.banner.BannerAudienceContext(),
    onBannerImpression: (PromoBanner) -> Unit = {}
) {
    val resolvedItems = remember(banners, placement, defaultSlides, audienceContext) {
        val matching = com.example.data.banner.BannerDeliveryEngine.filterAndOrderBanners(
            banners = banners,
            placement = placement,
            audience = audienceContext
        )
        if (matching.isNotEmpty()) {
            // CEO-published live banners take full authority so uploaded banners are never buried
            matching.map { ResolvedBannerItem.Remote(it) }
        } else {
            defaultSlides.take(4).map { ResolvedBannerItem.Fallback(it) }
        }
    }

    if (resolvedItems.isEmpty()) return

    val pagerState = rememberPagerState(pageCount = { resolvedItems.size })

    // Track impression once per visible remote banner (throttled in repository)
    val currentVisibleItem = resolvedItems.getOrNull(pagerState.currentPage)
    LaunchedEffect(currentVisibleItem) {
        if (currentVisibleItem is ResolvedBannerItem.Remote) {
            onBannerImpression(currentVisibleItem.banner)
        }
    }

    LaunchedEffect(resolvedItems.size) {
        if (resolvedItems.size > 1) {
            while (true) {
                delay(4500)
                val count = resolvedItems.size
                if (count > 1) {
                    val next = (pagerState.currentPage + 1) % count
                    runCatching { pagerState.animateScrollToPage(next) }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(112.dp)
            .clip(RoundedCornerShape(16.dp))
            .testTag("banner_carousel_$placement")
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val item = resolvedItems.getOrNull(page) ?: return@HorizontalPager
            when (item) {
                is ResolvedBannerItem.Remote -> {
                    val b = item.banner
                    val isVideo = b.mediaType.equals("video", ignoreCase = true)
                    val posterUrl = if (isVideo) b.thumbnailUrl?.takeIf { it.isNotBlank() } else b.mediaUrl?.takeIf { it.isNotBlank() }
                    val hasPosterImage = !posterUrl.isNullOrBlank()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF231347), Color(0xFF6B3DF5), Color(0xFFB54CFF))
                                )
                            )
                            .clickable { onRemoteBannerClick(b) }
                    ) {
                        if (hasPosterImage) {
                            LalaAsyncImage(
                                model = posterUrl,
                                contentDescription = b.title.ifBlank { "Promotional banner" },
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (isVideo) {
                            if (!hasPosterImage) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                        .fillMaxWidth(0.75f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = b.title.ifBlank { "Official Event Video" },
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val descText = b.description.ifBlank { b.subtitle }
                                    if (descText.isNotBlank()) {
                                        Text(
                                            text = descText,
                                            color = Color.White.copy(alpha = 0.9f),
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.56f),
                                border = BorderStroke(1.dp, Color(0xFFF5C451)),
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 16.dp)
                                    .size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Play video banner",
                                        tint = Color(0xFFF5C451),
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Black.copy(alpha = 0.62f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = "VIDEO",
                                    color = Color(0xFFF5C451),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        } else if (!hasPosterImage) {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = b.title,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (b.startDate.isNotBlank() && b.endDate.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Black.copy(alpha = 0.28f)
                                    ) {
                                        Text(
                                            text = "${b.startDate} ~ ${b.endDate}",
                                            color = Color.White.copy(alpha = 0.95f),
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                val sub = b.subtitle.ifBlank { b.description }
                                if (sub.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.White.copy(alpha = 0.92f)
                                    ) {
                                        Text(
                                            text = sub,
                                            color = Color(0xFF9C27B0),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                is ResolvedBannerItem.Fallback -> {
                    val s = item.slide
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.horizontalGradient(s.gradientColors))
                            .clickable { onDefaultSlideClick(s.actionTarget) }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxWidth(0.76f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = s.title,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = s.dateRange,
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.94f)
                            ) {
                                Text(
                                    text = s.rewardLine,
                                    color = s.gradientColors.first(),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = s.badgeEmoji, fontSize = 30.sp)
                        }
                    }
                }
            }
        }

        // Smooth indicator dots pinned at the bottom center when multiple slides exist
        if (resolvedItems.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.28f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(resolvedItems.size) { index ->
                    val active = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .height(4.5.dp)
                            .width(if (active) 14.dp else 4.5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (active) Color.White else Color.White.copy(alpha = 0.5f))
                    )
                }
            }
        }
    }
}

/**
 * Full-screen Poppo-style Universal Discovery & Search overlay.
 * Searches ALL registered users (numeric ID / displayName), their Moments posts, and live rooms.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniversalDiscoverySearchScreen(
    currentUid: String,
    publicProfiles: List<PublicProfile>,
    posts: List<SquarePost>,
    rooms: List<LiveRoom>,
    followingUids: Set<String>,
    onToggleFollow: (PublicProfile) -> Unit,
    onStartChat: (PublicProfile) -> Unit,
    onOpenRoom: (LiveRoom) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var searchHistory by remember {
        mutableStateOf(
            GlobalUserSearchStore.loadRecentSearches(context).ifEmpty {
                listOf("5751172", "Pakistan", "Voice Party", "#MySignatureMove")
            }
        )
    }
    var discoverPage by remember { mutableIntStateOf(0) }
    var activeRankTab by remember { mutableIntStateOf(0) } // 0 For You, 1 Live Ranking, 2 Topic Ranking
    var selectedFilter by remember { mutableStateOf("All") }
    val searchFilterOptions = remember {
        listOf("All", "Video Live", "Audio Party", "Popular Hosts", "New Users", "VIP Users", "Agencies")
    }
    var inspectedUser by remember { mutableStateOf<PublicProfile?>(null) }

    // Paginated Global Firestore User Search State (queries ALL registered users without full-DB scan)
    var remoteMatchedUsers by remember { mutableStateOf<List<PublicProfile>>(emptyList()) }
    var remoteCursorUserId by remember { mutableStateOf<String?>(null) }
    var remoteHasMore by remember { mutableStateOf(false) }
    var isSearchingRemote by remember { mutableStateOf(false) }
    var isLoadingMoreRemote by remember { mutableStateOf(false) }
    var remoteSearchError by remember { mutableStateOf<String?>(null) }

    val discoverSets = remember {
        listOf(
            listOf("#MySignatureMove", "#Present Life", "PK Arena", "Pakistan Live", "Voice Party", "Top Hosts"),
            listOf("#Affordable GRWM", "#LalaCreator", "Singing Night", "Philippines", "Nepal Stars", "Gift Kings")
        )
    }
    val discoverTags = discoverSets[discoverPage % discoverSets.size]

    val q = query.trim()

    // Debounced global Firestore query whenever query changes
    LaunchedEffect(q) {
        remoteSearchError = null
        if (q.isBlank()) {
            remoteMatchedUsers = emptyList()
            remoteCursorUserId = null
            remoteHasMore = false
            isSearchingRemote = false
            return@LaunchedEffect
        }
        isSearchingRemote = true
        delay(150L)
        GlobalUserSearchStore.searchUsersPaginated(
            context = context,
            query = q,
            pageSize = 20,
            lastCursorUserId = null
        ).onSuccess { page ->
            remoteMatchedUsers = page.users
            remoteCursorUserId = page.lastCursorUserId
            remoteHasMore = page.hasMore
            isSearchingRemote = false
        }.onFailure { err ->
            remoteSearchError = err.localizedMessage
            isSearchingRemote = false
        }
    }

    val liveSuggestions = remember(q, searchHistory, publicProfiles) {
        GlobalUserSearchStore.buildSuggestions(q, searchHistory, publicProfiles)
    }

    val applyCategoryFilter: (List<PublicProfile>) -> List<PublicProfile> = remember(selectedFilter) {
        { list ->
            when (selectedFilter) {
                "Popular Hosts" -> list.filter { it.hostVerified || it.streamingLevel > 1 }.sortedByDescending { it.followersCount }
                "New Users" -> list.sortedByDescending { it.updatedAt?.seconds ?: 0L }
                "VIP Users" -> list.filter { it.vipTier > 0 }.sortedByDescending { it.vipTier }
                "Agencies" -> list.filter { !it.agencyName.isNullOrBlank() || !it.agencyCode.isNullOrBlank() }
                else -> list
            }
        }
    }

    val filteredProfilesBase = remember(publicProfiles, applyCategoryFilter) {
        applyCategoryFilter(publicProfiles)
    }
    val matchedUsers = remember(q, filteredProfilesBase, remoteMatchedUsers, applyCategoryFilter) {
        if (q.isBlank()) emptyList()
        else {
            val parsed = com.example.data.CeoAdminEconomyEngine.normalizeQuery(q)
            val cleanQ = parsed.digitsOnly
            val strippedQ = parsed.strippedId
            val normQ = parsed.raw
            val localMatches = filteredProfilesBase.filter { p ->
                val pCleanId = com.example.data.CeoAdminEconomyEngine.normalizeLalaIdValue(p.lalaId)
                p.displayName.contains(normQ, ignoreCase = true) ||
                    p.lalaId.contains(strippedQ, ignoreCase = true) ||
                    pCleanId.contains(strippedQ, ignoreCase = true) ||
                    (cleanQ.isNotEmpty() && pCleanId.contains(cleanQ)) ||
                    p.userId.equals(normQ, ignoreCase = true) ||
                    (p.countryName?.contains(normQ, ignoreCase = true) == true) ||
                    (p.agencyName?.contains(normQ, ignoreCase = true) == true)
            }
            val merged = linkedMapOf<String, PublicProfile>()
            applyCategoryFilter(remoteMatchedUsers).forEach { if (it.userId.isNotBlank()) merged[it.userId] = it }
            localMatches.forEach { if (it.userId.isNotBlank()) merged.putIfAbsent(it.userId, it) }
            GlobalUserSearchStore.rankPublicProfilesByQuery(merged.values.toList(), normQ)
                .ifEmpty { merged.values.toList() }
        }
    }
    val matchedPosts = remember(q, posts) {
        if (q.isBlank()) emptyList()
        else posts.filter { post ->
            post.content.contains(q, ignoreCase = true) ||
                post.authorName.contains(q, ignoreCase = true) ||
                cleanNumericLalaId(post.authorLalaId).contains(q, ignoreCase = true) ||
                (post.topicTag?.contains(q, ignoreCase = true) == true)
        }
    }
    val activeFreshRooms = remember(rooms, selectedFilter) {
        when (selectedFilter) {
            "Video Live" -> LiveRoomLifecycleEngine.filterActiveVideoRooms(rooms)
            "Audio Party" -> LiveRoomLifecycleEngine.filterActiveAudioPartyRooms(rooms)
            else -> rooms.filter { LiveRoomLifecycleEngine.isRoomActiveAndFresh(it) }.distinctBy { it.hostUid }
        }
    }
    val matchedRooms = remember(q, activeFreshRooms) {
        if (q.isBlank()) emptyList()
        else activeFreshRooms.filter { r ->
            r.title.contains(q, ignoreCase = true) ||
                r.hostName.contains(q, ignoreCase = true) ||
                cleanNumericLalaId(r.hostLalaId).contains(q, ignoreCase = true) ||
                r.hostCountry.contains(q, ignoreCase = true) ||
                r.category.contains(q, ignoreCase = true)
        }
    }

    val brand = LocalLalaBrand.current
    val accentColor = MaterialTheme.colorScheme.primary

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Search Bar Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(38.dp).testTag("universal_search_back")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = brand.inkPrimary)
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(brand.cardSurface)
                        .border(1.dp, brand.cardBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = brand.inkMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                "Search user ID, name, moments...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = brand.inkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = brand.inkPrimary),
                            cursorBrush = SolidColor(accentColor),
                            modifier = Modifier.fillMaxWidth().testTag("universal_search_input")
                        )
                    }
                    if (query.isNotEmpty()) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Clear",
                            tint = brand.inkMuted,
                            modifier = Modifier
                                .size(17.dp)
                                .clickable { query = "" }
                        )
                    }
                }
                Text(
                    text = "Search",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (brand.isDark) brand.gold else accentColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable {
                            if (q.isNotBlank()) {
                                searchHistory = GlobalUserSearchStore.saveRecentSearch(context, q)
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .testTag("universal_search_submit_btn")
                )
            }

            // Discovery Filter Chips Row
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(searchFilterOptions) { filterLabel ->
                    FilterChip(
                        selected = selectedFilter == filterLabel,
                        onClick = { selectedFilter = filterLabel },
                        label = { Text(filterLabel, fontSize = 11.5.sp) },
                        modifier = Modifier.testTag("search_filter_${filterLabel.lowercase().replace(" ", "_")}")
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (q.isBlank()) {
                    // Search History
                    if (searchHistory.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Search History",
                                    color = PoppoPalette.InkDark,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = "Clear history",
                                    tint = PoppoPalette.InkMuted,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable {
                                            searchHistory = GlobalUserSearchStore.clearRecentSearches(context)
                                        }
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(searchHistory.take(8)) { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = PoppoPalette.ChipNeutralBg,
                                        border = BorderStroke(0.8.dp, LalaLuxuryColors.LavenderBorder),
                                        modifier = Modifier.clickable {
                                            query = tag
                                            searchHistory = GlobalUserSearchStore.saveRecentSearch(context, tag)
                                        }
                                    ) {
                                        Text(
                                            text = tag,
                                            color = PoppoPalette.InkSecondary,
                                            fontSize = 11.5.sp,
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Discover 2-column tags
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Discover",
                                color = PoppoPalette.InkDark,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = "Refresh",
                                tint = PoppoPalette.InkMuted,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { discoverPage++ }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            discoverTags.chunked(2).forEach { rowTags ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowTags.forEach { tag ->
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { query = tag }
                                                .padding(vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Whatshot,
                                                contentDescription = null,
                                                tint = PoppoPalette.FlameOrange,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = tag,
                                                color = PoppoPalette.InkDark,
                                                fontSize = 12.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Tabs: For You | Live Ranking | Topic Ranking
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("For You", "Live Ranking", "Topic Ranking").forEachIndexed { idx, label ->
                                val selected = activeRankTab == idx
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.clickable { activeRankTab = idx }
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) PoppoPalette.InkDark else PoppoPalette.InkMuted,
                                        fontSize = if (selected) 14.sp else 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(18.dp)
                                            .height(2.5.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (selected) PoppoPalette.IndigoPill else Color.Transparent)
                                    )
                                }
                            }
                        }
                    }

                    when (activeRankTab) {
                        0 -> {
                            // Registered Users directory (For You, filtered by selected chip)
                            items(filteredProfilesBase.take(20), key = { it.userId }) { user ->
                                val liveRoom = resolveUserActiveLiveRoom(user.userId, activeFreshRooms, user)
                                SearchUserRow(
                                    user = user,
                                    isMe = user.userId == currentUid,
                                    isFollowing = user.userId in followingUids,
                                    momentsCount = posts.count { it.authorUid == user.userId },
                                    activeLiveRoom = liveRoom,
                                    onInspect = { inspectedUser = user },
                                    onToggleFollow = { onToggleFollow(user) },
                                    onJoinLiveRoom = onOpenRoom
                                )
                            }
                        }
                        1 -> {
                            val liveSorted = activeFreshRooms
                                .sortedByDescending { it.viewerCount }
                            if (liveSorted.isEmpty()) {
                                item {
                                    Text(
                                        "No active live broadcasts right now.",
                                        color = PoppoPalette.InkMuted,
                                        fontSize = 12.5.sp,
                                        modifier = Modifier.padding(vertical = 12.dp)
                                    )
                                }
                            } else {
                                items(liveSorted.take(15), key = { it.id }) { room ->
                                    SearchRoomRow(room = room, onClick = { onOpenRoom(room) })
                                }
                            }
                        }
                        else -> {
                            items(LalaCatalogs.squareTopics) { topic ->
                                val count = posts.count { it.topicTag.equals(topic, ignoreCase = true) }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = PoppoPalette.PageBg,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { query = topic }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = PoppoPalette.FlameOrange, modifier = Modifier.size(18.dp))
                                            Text(topic, color = PoppoPalette.InkDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        Text("$count moments", color = PoppoPalette.InkMuted, fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Active Search Suggestions Strip
                    if (liveSuggestions.isNotEmpty()) {
                        item(key = "live_search_suggestions") {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                items(liveSuggestions) { suggestion ->
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color(0xFFF3EBFF),
                                        border = BorderStroke(0.8.dp, LalaLuxuryColors.LavenderBorder),
                                        modifier = Modifier.clickable {
                                            query = suggestion
                                            searchHistory = GlobalUserSearchStore.saveRecentSearch(context, suggestion)
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Search,
                                                contentDescription = null,
                                                tint = PoppoPalette.IndigoPill,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = suggestion,
                                                color = PoppoPalette.InkDark,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Active Search Results: Global Registered Users + Moments + Live Rooms
                    item(key = "registered_users_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Registered Users (${matchedUsers.size}${if (remoteHasMore) "+" else ""})",
                                color = PoppoPalette.InkDark,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (isSearchingRemote) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(13.dp),
                                        strokeWidth = 1.8.dp,
                                        color = PoppoPalette.IndigoPill
                                    )
                                    Text(
                                        "Searching directory...",
                                        color = PoppoPalette.InkMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                    if (!remoteSearchError.isNullOrBlank() && matchedUsers.isEmpty()) {
                        item(key = "remote_search_error") {
                            Text(
                                "Directory lookup issue: $remoteSearchError",
                                color = Color(0xFFB42318),
                                fontSize = 11.5.sp
                            )
                        }
                    }
                    if (matchedUsers.isEmpty() && !isSearchingRemote) {
                        item(key = "no_users_matched") {
                            Text(
                                "No registered users matched \"$q\". Try a username, numeric Profile ID, or country.",
                                color = PoppoPalette.InkMuted,
                                fontSize = 12.sp
                            )
                        }
                    } else {
                        items(matchedUsers, key = { "global_user_${it.userId}" }) { user ->
                            val userLiveRoom = resolveUserActiveLiveRoom(user.userId, rooms, user)
                            SearchUserRow(
                                user = user,
                                activeLiveRoom = userLiveRoom,
                                isMe = user.userId == currentUid,
                                isFollowing = user.userId in followingUids,
                                momentsCount = posts.count { it.authorUid == user.userId },
                                onInspect = {
                                    searchHistory = GlobalUserSearchStore.saveRecentSearch(context, q)
                                    inspectedUser = user
                                },
                                onJoinLiveRoom = onOpenRoom,
                                onToggleFollow = { onToggleFollow(user) }
                            )
                        }
                        if (remoteHasMore && !remoteCursorUserId.isNullOrBlank()) {
                            item(key = "load_more_users_btn") {
                                OutlinedButton(
                                    onClick = {
                                        if (!isLoadingMoreRemote) {
                                            isLoadingMoreRemote = true
                                            scope.launch {
                                                GlobalUserSearchStore.searchUsersPaginated(
                                                    context = context,
                                                    query = q,
                                                    pageSize = 20,
                                                    lastCursorUserId = remoteCursorUserId
                                                ).onSuccess { nextPage ->
                                                    val combined = linkedMapOf<String, PublicProfile>()
                                                    remoteMatchedUsers.forEach { combined[it.userId] = it }
                                                    nextPage.users.forEach { combined[it.userId] = it }
                                                    remoteMatchedUsers = combined.values.toList()
                                                    remoteCursorUserId = nextPage.lastCursorUserId
                                                    remoteHasMore = nextPage.hasMore
                                                    isLoadingMoreRemote = false
                                                }.onFailure {
                                                    isLoadingMoreRemote = false
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isLoadingMoreRemote,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, PoppoPalette.IndigoPill),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("search_load_more_users_btn")
                                ) {
                                    if (isLoadingMoreRemote) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Loading more users...", fontSize = 12.sp)
                                    } else {
                                        Text("Load More Registered Users", color = PoppoPalette.IndigoPill, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }

                    if (matchedRooms.isNotEmpty()) {
                        item {
                            Text(
                                "Live Broadcasts (${matchedRooms.size})",
                                color = PoppoPalette.InkDark,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(matchedRooms, key = { it.id }) { room ->
                            SearchRoomRow(room = room, onClick = { onOpenRoom(room) })
                        }
                    }

                    if (matchedPosts.isNotEmpty()) {
                        item {
                            Text(
                                "Moments (${matchedPosts.size})",
                                color = PoppoPalette.InkDark,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(matchedPosts.take(20), key = { it.id }) { post ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = PoppoPalette.PageBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            "${post.authorName} • ID ${cleanNumericLalaId(post.authorLalaId)}",
                                            color = PoppoPalette.InkDark,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        post.topicTag?.let {
                                            Text(it, color = PoppoPalette.IndigoPill, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    Text(
                                        post.content,
                                        color = PoppoPalette.InkSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 2,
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

    // Inspected User Profile & Moments Preview Sheet
    inspectedUser?.let { user ->
        val userPosts = remember(user.userId, posts) {
            posts.filter { it.authorUid == user.userId }
        }
        val userLiveRoom = remember(user.userId, user.currentLiveRoomId, rooms) {
            resolveUserActiveLiveRoom(user.userId, rooms, user)
        }
        val isFollowing = user.userId in followingUids
        ModalBottomSheet(
            onDismissRequest = { inspectedUser = null },
            containerColor = brand.cardSurface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TikTokLiveAvatarBadge(
                        avatarUri = user.avatarUri,
                        displayName = user.displayName,
                        activeLiveRoom = userLiveRoom,
                        targetUid = user.userId,
                        size = 54.dp,
                        frameId = user.equippedFrameId,
                        customFrameUrl = user.equippedFrameUrl,
                        onAvatarClick = {},
                        onJoinLiveRoom = { roomToJoin ->
                            inspectedUser = null
                            onOpenRoom(roomToJoin)
                        }
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(user.displayName, style = MaterialTheme.typography.titleMedium, color = brand.inkPrimary, fontWeight = FontWeight.Bold)
                            Text(LalaCatalogs.countryFlags[user.countryName] ?: LalaCatalogs.countryFlags[user.countryCode] ?: "🌐", fontSize = 13.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            CompactLevelBadge(level = user.userLevel)
                            if (user.streamingLevel > 1) CompactStreamingLevelBadge(streamingLevel = user.streamingLevel)
                            if (user.vipTier > 0) CompactVipTierBadge(vipTier = user.vipTier)
                        }
                        Text(
                            "ID ${cleanNumericLalaId(user.lalaId)} • Followers ${user.followersCount} • Moments ${userPosts.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = brand.inkSecondary
                        )
                    }
                }
                if (userLiveRoom != null) {
                    LivePresenceActionPill(
                        activeLiveRoom = userLiveRoom,
                        targetUid = user.userId,
                        onJoinLiveRoom = { roomToJoin ->
                            inspectedUser = null
                            onOpenRoom(roomToJoin)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (user.userId != currentUid) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onToggleFollow(user) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isFollowing) brand.subtleSurface else accentColor,
                                contentColor = if (isFollowing) brand.inkPrimary else Color.White
                            ),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f).height(42.dp)
                        ) {
                            Text(if (isFollowing) "Following" else "Follow", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = {
                                inspectedUser = null
                                onStartChat(user)
                            },
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, accentColor),
                            modifier = Modifier.weight(1f).height(42.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Message", color = accentColor, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                HorizontalDivider(color = brand.cardBorder)
                Text("Moments (${userPosts.size})", style = MaterialTheme.typography.titleSmall, color = brand.inkPrimary)
                if (userPosts.isEmpty()) {
                    Text("No Moments posted yet.", style = MaterialTheme.typography.bodySmall, color = brand.inkMuted)
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(userPosts, key = { it.id }) { p ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = brand.subtleSurface,
                                border = BorderStroke(1.dp, brand.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(p.content, style = MaterialTheme.typography.bodyMedium, color = brand.inkPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "❤️ ${p.likesCount} • 💬 ${p.commentsCount} • 🎁 ${p.giftsCount} • ↗ ${p.sharesCount}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = brand.inkMuted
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

@Composable
private fun SearchUserRow(
    user: PublicProfile,
    activeLiveRoom: LiveRoom?,
    isMe: Boolean,
    isFollowing: Boolean,
    momentsCount: Int,
    onInspect: () -> Unit,
    onJoinLiveRoom: (LiveRoom) -> Unit,
    onToggleFollow: () -> Unit
) {
    val brand = LocalLalaBrand.current
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = brand.cardSurface,
        border = BorderStroke(1.dp, brand.cardBorder),
        shadowElevation = if (brand.isDark) 0.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
            .testTag("search_user_row_${user.userId}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (activeLiveRoom != null) {
                TikTokLiveAvatarBadge(
                    avatarUri = user.avatarUri,
                    displayName = user.displayName,
                    activeLiveRoom = activeLiveRoom,
                    targetUid = user.userId,
                    size = 44.dp,
                    frameId = user.equippedFrameId,
                    customFrameUrl = user.equippedFrameUrl,
                    onAvatarClick = onInspect,
                    onJoinLiveRoom = onJoinLiveRoom
                )
            } else {
                Box {
                    if (!user.avatarUri.isNullOrBlank()) {
                        LalaAsyncImage(
                            model = user.avatarUri,
                            contentDescription = user.displayName,
                            contentScale = ContentScale.Crop,
                            allowRetryOnError = false,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .border(1.2.dp, brand.cardBorder, CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(brand.headerMid, accent))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                user.displayName.take(1).uppercase(),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                    }
                    if (user.online) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF22C55E))
                                .border(1.5.dp, brand.cardSurface, CircleShape)
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        user.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = brand.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (user.blueTickVerified || user.hostVerified) {
                        Icon(
                            Icons.Default.Verified,
                            contentDescription = "Verified",
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(LalaCatalogs.countryFlags[user.countryName] ?: LalaCatalogs.countryFlags[user.countryCode] ?: "🌐", fontSize = 11.5.sp)
                    if (user.vipTier > 0) {
                        CompactVipTierBadge(vipTier = user.vipTier)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = brand.accentPillBg
                    ) {
                        Text(
                            text = "ID ${cleanNumericLalaId(user.lalaId)}",
                            color = brand.accentPillText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        "${formatCompactCount(user.followersCount)} fans • $momentsCount moments",
                        style = MaterialTheme.typography.bodySmall,
                        color = brand.inkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!isMe) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isFollowing) brand.subtleSurface else accent,
                    modifier = Modifier.clickable(onClick = onToggleFollow)
                ) {
                    Text(
                        text = if (isFollowing) "Following" else "Follow",
                        color = if (isFollowing) brand.inkSecondary else Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchRoomRow(
    room: LiveRoom,
    onClick: () -> Unit
) {
    val brand = LocalLalaBrand.current
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = brand.cardSurface,
        border = BorderStroke(1.dp, brand.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(brand.headerMid, accent))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.LiveTv, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(room.title, style = MaterialTheme.typography.titleSmall, color = brand.inkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${room.hostName} • ID ${cleanNumericLalaId(room.hostLalaId)} • ${room.category}",
                    style = MaterialTheme.typography.bodySmall,
                    color = brand.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                LiveEqualizerBars(tint = accent)
                Text(formatCompactCount(room.viewerCount), style = MaterialTheme.typography.labelMedium, color = brand.inkSecondary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

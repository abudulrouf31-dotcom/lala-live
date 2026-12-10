package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppSettings
import com.example.data.CountryCatalog
import com.example.data.LiveRoom
import com.example.data.PromoBanner
import com.example.data.PublicProfile
import com.example.data.SquarePost
import com.example.data.live.LiveRoomLifecycleEngine
import com.example.ui.components.LalaAsyncImage
import com.example.ui.components.UniversalDiscoverySearchScreen
import com.example.ui.theme.LocalLalaBrand
import com.example.ui.theme.lalaScreenCanvasBrush
import java.util.Locale

/**
 * LALA LIVE Explore / Live Discovery Screen:
 * - Bold larger selected tab (Follow | Explore | Nearby | Beauty) with crisp purple underline + Search & Gold Trophy
 * - Filter strip: Popular | Selected Country Pill FIRST right after Popular | All 8 Regional Flag Cluster pills | Filter funnel
 * - Strict regional/country host filtering so selecting any flag cluster or country shows ONLY hosts from those regions
 * - 2-column crisp live grid + Multi-poster CEO banner carousel mid-grid + Floating purple LIVE pill FAB
 */
@Composable
fun ExploreScreen(
    currentUid: String = "",
    rooms: List<LiveRoom>,
    appSettings: AppSettings = AppSettings(),
    promoBanners: List<PromoBanner> = emptyList(),
    publicProfiles: List<PublicProfile> = emptyList(),
    posts: List<SquarePost> = emptyList(),
    followingUids: Set<String> = emptySet(),
    onBannerClick: (PromoBanner) -> Unit = {},
    onBannerImpression: (PromoBanner) -> Unit = {},
    bannerAudienceContext: com.example.data.banner.BannerAudienceContext = com.example.data.banner.BannerAudienceContext(),
    onToggleFollow: (PublicProfile) -> Unit = {},
    onStartChatWithProfile: (PublicProfile) -> Unit = {},
    onOpenRoom: (LiveRoom) -> Unit,
    onOpenRanking: () -> Unit,
    onOpenRewards: () -> Unit,
    onOpenGiftCenter: () -> Unit = {},
    onGoLive: () -> Unit
) {
    @Suppress("UNUSED_EXPRESSION")
    appSettings; onBannerImpression; bannerAudienceContext; onOpenRewards; onOpenGiftCenter

    var selectedTopTab by remember { mutableIntStateOf(1) } // 0 Follow, 1 Explore, 2 Nearby, 3 Beauty
    var regionFilter by remember { mutableStateOf<DiscoveryRegionFilter>(DiscoveryRegionFilter.All) }
    var showCountryPicker by remember { mutableStateOf(false) }
    var showSearchOverlay by remember { mutableStateOf(false) }

    var nowTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(10_000L)
            nowTick = System.currentTimeMillis()
        }
    }

    val profileByUid = remember(publicProfiles) { publicProfiles.associateBy { it.userId } }

    val allLiveVideoRooms = remember(rooms, nowTick) {
        LiveRoomLifecycleEngine.filterActiveVideoRooms(rooms, nowTick)
    }

    val liveRoomByHostUid = remember(rooms, nowTick) {
        rooms
            .filter { LiveRoomLifecycleEngine.isRoomActiveAndFresh(it, nowTick) }
            .associateBy { it.hostUid }
    }

    val activeOnlineUsers = remember(publicProfiles, liveRoomByHostUid, nowTick) {
        val byUid = linkedMapOf<String, PublicProfile>()
        // 1. Live hosts are strictly active right now
        liveRoomByHostUid.values.forEach { r ->
            val known = profileByUid[r.hostUid]
            byUid[r.hostUid] = known?.copy(online = true) ?: PublicProfile(
                userId = r.hostUid,
                lalaId = r.hostLalaId,
                displayName = r.hostName.ifBlank { "Host" },
                avatarUri = r.coverUri,
                countryName = r.hostCountry,
                online = true
            )
        }
        // 2. Freshly online users across the app
        publicProfiles.forEach { p ->
            if (!byUid.containsKey(p.userId) &&
                com.example.data.chat.ChatDeliveryStateMachine.isEffectivelyOnline(p, nowTick)
            ) {
                byUid[p.userId] = p
            }
        }
        byUid.values.sortedWith(
            compareByDescending<PublicProfile> { liveRoomByHostUid.containsKey(it.userId) }
                .thenByDescending { it.vipTier }
                .thenByDescending { it.wealthLevel }
        ).take(24)
    }

    val followedLiveCount = remember(allLiveVideoRooms, followingUids) {
        allLiveVideoRooms.count { it.hostUid in followingUids }
    }

    val activeRooms = remember(allLiveVideoRooms, selectedTopTab, regionFilter, followingUids, currentUid) {
        allLiveVideoRooms
            .filter { room ->
                val isMine = room.hostUid == currentUid
                val regionOk = regionFilter is DiscoveryRegionFilter.All || regionFilter.matchesRoom(room)
                val tabOk = when (selectedTopTab) {
                    0 -> isMine || room.hostUid in followingUids
                    else -> true
                }
                regionOk && tabOk
            }
            .sortedWith(
                compareByDescending<LiveRoom> { it.hostUid == currentUid }
                    .thenByDescending { it.featured }
                    .thenByDescending { it.boosted }
                    .thenByDescending { it.pointsEarned }
                    .thenByDescending { it.viewerCount }
            )
    }

    val explorePromoBanners = remember(promoBanners) {
        promoBanners.filter { b ->
            b.active && b.published && (
                b.placement in setOf("all", "explore_top", "live_banner", "event", "event_center") ||
                    b.placements.any { it in setOf("all", "explore_top", "live_banner", "event", "event_center") }
                )
        }
    }

    val topPairs = remember(activeRooms) { activeRooms.take(4).chunked(2) }
    val bottomPairs = remember(activeRooms) { activeRooms.drop(4).chunked(2) }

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
    ) {
        // Refined Pro ambient top sheen
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(172.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to brand.headerMid.copy(alpha = if (brand.isDark) 0.34f else 0.11f),
                        0.58f to brand.headerEnd.copy(alpha = if (brand.isDark) 0.12f else 0.04f),
                        1.0f to Color.Transparent
                    )
                )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .testTag("explore_live_list"),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
                // 1. Header: Follow | Explore | Nearby | Beauty + Search & Gold Trophy
                item(key = "explore_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            val tabs = listOf("Follow", "Explore", "Nearby", "Beauty")
                            tabs.forEachIndexed { idx, label ->
                                val selected = selectedTopTab == idx
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { selectedTopTab = idx }
                                        .padding(vertical = 2.dp)
                                        .testTag("explore_tab_${label.lowercase()}")
                                ) {
                                    Box {
                                        Text(
                                            text = label,
                                            style = if (selected) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                                            color = if (selected) brand.inkPrimary else brand.inkMuted,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                        if (idx == 0 && followedLiveCount > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 12.dp, y = (-6).dp)
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFFFF5A26)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = if (followedLiveCount > 9) "9+" else "$followedLiveCount",
                                                    color = Color.White,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(if (selected) 24.dp else 0.dp)
                                            .height(3.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.horizontalGradient(
                                                    listOf(accent, brand.gold)
                                                )
                                            )
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = { showSearchOverlay = true },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("explore_search_btn")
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
                                    contentDescription = "Search",
                                    tint = brand.inkPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(listOf(Color(0xFFF9E2A2), brand.gold))
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                                .clickable(onClick = onOpenRanking)
                                .testTag("explore_rank_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = "Ranking",
                                tint = Color(0xFF4A2E00),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                // 2. Country / Flag Filter Strip: Popular | Selected Country FIRST | All 8 Flag Clusters | Filter Funnel
                item(key = "explore_flag_bar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Popular Pill
                            val isPopular = regionFilter is DiscoveryRegionFilter.All
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isPopular) brand.accentPillBg else brand.cardSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isPopular) activeHighlight.copy(alpha = 0.65f) else brand.cardBorder
                                ),
                                modifier = Modifier
                                    .clickable { regionFilter = DiscoveryRegionFilter.All }
                                    .testTag("explore_filter_popular")
                            ) {
                                Text(
                                    text = "Popular",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isPopular) activeHighlight else brand.inkSecondary,
                                    fontWeight = if (isPopular) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 7.dp)
                                )
                            }

                            // Selected Single Country Pill placed FIRST right after Popular
                            val singleCountry = (regionFilter as? DiscoveryRegionFilter.SingleCountry)?.country
                            if (singleCountry != null) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = brand.accentPillBg,
                                    border = BorderStroke(1.dp, activeHighlight.copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .clickable { showCountryPicker = true }
                                        .testTag("explore_selected_country_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(text = singleCountry.flag, fontSize = 15.sp)
                                        Text(
                                            text = singleCountry.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = activeHighlight,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "Change country",
                                            tint = activeHighlight,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            // All 8 Regional Flag Cluster Pills
                            DiscoveryRegionCatalog.clusters.forEach { cluster ->
                                val isSelected = regionFilter is DiscoveryRegionFilter.Cluster &&
                                    (regionFilter as DiscoveryRegionFilter.Cluster).cluster.id == cluster.id
                                RegionFlagClusterChip(
                                    cluster = cluster,
                                    selected = isSelected,
                                    onClick = {
                                        regionFilter = if (isSelected) DiscoveryRegionFilter.All
                                        else DiscoveryRegionFilter.Cluster(cluster)
                                    }
                                )
                            }
                        }

                        IconButton(
                            onClick = { showCountryPicker = true },
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("explore_country_filter_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FilterAlt,
                                contentDescription = "Filter by country",
                                tint = if (regionFilter !is DiscoveryRegionFilter.All) activeHighlight else brand.inkSecondary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // 2.5. Real-Time Active Now Users & Live Hosts Strip
                if (activeOnlineUsers.isNotEmpty()) {
                    item(key = "explore_active_users_strip") {
                        DiscoveryActiveUsersStrip(
                            users = activeOnlineUsers,
                            liveRoomByHostUid = liveRoomByHostUid,
                            liveCount = allLiveVideoRooms.size,
                            onOpenRoom = onOpenRoom,
                            onSelectUser = onStartChatWithProfile
                        )
                    }
                }

                // 3. Top 4 Live Cards + Mid-Grid Multi-Poster CEO Banner Carousel
                if (activeRooms.isEmpty()) {
                    item(key = "explore_mid_banner_empty") {
                        CeoMultiPosterBannerCarousel(
                            banners = explorePromoBanners,
                            fallbackDrawableRes = R.drawable.img_banner_pk_championship,
                            fallbackTitle = "PK Championship",
                            fallbackBadge = "Live Event",
                            fallbackBgColor = brand.headerStart,
                            onBannerClick = onBannerClick,
                            onFallbackClick = onOpenRanking,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                    item(key = "explore_empty_state") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = brand.cardSurface,
                            border = BorderStroke(1.dp, brand.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 14.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Videocam,
                                    contentDescription = null,
                                    tint = activeHighlight,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = when {
                                        selectedTopTab == 0 -> "No followed hosts are live right now"
                                        regionFilter !is DiscoveryRegionFilter.All && allLiveVideoRooms.isNotEmpty() ->
                                            "${allLiveVideoRooms.size} live broadcast(s) active in other regions"
                                        regionFilter !is DiscoveryRegionFilter.All -> "No live broadcasts in this region right now"
                                        else -> "No live broadcasts active yet"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = brand.inkPrimary
                                )
                                Text(
                                    text = "Start your own HD live stream or switch back to Popular.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = brand.inkMuted
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (regionFilter !is DiscoveryRegionFilter.All || selectedTopTab == 0) {
                                        Button(
                                            onClick = {
                                                selectedTopTab = 1
                                                regionFilter = DiscoveryRegionFilter.All
                                            },
                                            shape = RoundedCornerShape(999.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = brand.accentPillBg)
                                        ) {
                                            Text("Show All Live", color = brand.accentPillText, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Button(
                                        onClick = onGoLive,
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                                    ) {
                                        Text("Go Live Now", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = topPairs,
                        key = { _, pair -> "live_top_${pair.joinToString("_") { it.id }}" }
                    ) { rowIdx, pair ->
                        LiveRoomGridRow(
                            pair = pair,
                            rowIndex = rowIdx,
                            profileByUid = profileByUid,
                            onOpenRoom = onOpenRoom
                        )
                    }

                    // 4. Mid-Grid Multi-Poster CEO Banner Carousel
                    item(key = "explore_mid_banner") {
                        CeoMultiPosterBannerCarousel(
                            banners = explorePromoBanners,
                            fallbackDrawableRes = R.drawable.img_banner_pk_championship,
                            fallbackTitle = "PK Championship",
                            fallbackBadge = "Live Event",
                            fallbackBgColor = Color(0xFF10193A),
                            onBannerClick = onBannerClick,
                            onFallbackClick = onOpenRanking,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    // 5. Remaining Live Cards
                    itemsIndexed(
                        items = bottomPairs,
                        key = { _, pair -> "live_bottom_${pair.joinToString("_") { it.id }}" }
                    ) { rowIdx, pair ->
                        LiveRoomGridRow(
                            pair = pair,
                            rowIndex = rowIdx + 2,
                            profileByUid = profileByUid,
                            onOpenRoom = onOpenRoom
                        )
                    }
                }
            }

            // 6. Floating Bottom-Right Pro "LIVE" Pill FAB
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, brand.gold.copy(alpha = 0.55f)),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 18.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(listOf(brand.headerMid, accent))
                    )
                    .clickable(onClick = onGoLive)
                    .testTag("explore_go_live_fab")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = "Go Live",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "LIVE",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }
            }

            if (showCountryPicker) {
                DiscoveryCountryPickerSheet(
                    currentFilter = regionFilter,
                    onSelectFilter = { chosen -> regionFilter = chosen },
                    onDismiss = { showCountryPicker = false }
                )
            }
        }
}

@Composable
private fun LiveRoomGridRow(
    pair: List<LiveRoom>,
    rowIndex: Int,
    profileByUid: Map<String, PublicProfile>,
    onOpenRoom: (LiveRoom) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        pair.forEachIndexed { colIdx, room ->
            LiveBroadcastCard(
                room = room,
                hostProfile = profileByUid[room.hostUid],
                cardIndex = rowIndex * 2 + colIdx,
                onClick = { onOpenRoom(room) },
                modifier = Modifier.weight(1f)
            )
        }
        if (pair.size == 1) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun LiveBroadcastCard(
    room: LiveRoom,
    hostProfile: PublicProfile?,
    cardIndex: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coverUri = room.coverUri?.takeIf { it.isNotBlank() }
        ?: hostProfile?.coverUri?.takeIf { it.isNotBlank() }
        ?: hostProfile?.avatarUri?.takeIf { it.isNotBlank() }
    val flag = CountryCatalog.flagFor(
        room.hostCountry.ifBlank { hostProfile?.countryCode.orEmpty() }
    )
    val heatCount = formatLiveHeatCount(room.pointsEarned.toLong().coerceAtLeast(room.viewerCount.toLong()))

    val borderBrush = when {
        room.featured || cardIndex == 3 -> Brush.linearGradient(listOf(Color(0xFFFFD86F), Color(0xFF2EB872), Color(0xFFFFB703)))
        room.boosted || cardIndex % 3 == 2 -> Brush.linearGradient(listOf(Color(0xFF4F8BFF), Color(0xFF2563EB)))
        cardIndex == 0 -> Brush.linearGradient(listOf(Color(0xFFB3C7F7), Color(0xFF9EA8C8)))
        else -> null
    }

    Box(
        modifier = modifier
            .aspectRatio(0.96f)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1F2233))
            .then(
                if (borderBrush != null) Modifier.border(1.8.dp, borderBrush, RoundedCornerShape(12.dp))
                else Modifier
            )
            .clickable(onClick = onClick)
            .testTag("live_room_card_${room.id}")
    ) {
        if (!coverUri.isNullOrBlank()) {
            LalaAsyncImage(
                model = coverUri,
                contentDescription = room.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF5D13E8), Color(0xFFB721FF), Color(0xFFFF4D94))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = room.hostName.take(2).uppercase(),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }

        // Top-Left: Golden Host Purple Pill
        if (room.featured || room.boosted || room.viewerCount >= 1) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xFF8B3CF8), Color(0xFFC026D3)))
                    )
                    .padding(horizontal = 7.dp, vertical = 2.5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFFFFEB85),
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = "Golden Host",
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Top-Right: PK badge OR HD Live Gold Pill
        if (room.pkActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xFFEC4899), Color(0xFF3B82F6)))
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "PK",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xCCDC2626))
                    .padding(horizontal = 7.dp, vertical = 2.5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFEF08A))
                    )
                    Text(
                        text = "LIVE",
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.4.sp
                    )
                }
            }
        }

        // Bottom Scrim + Title + Flag + Active Viewers / Heat Count
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.45f to Color(0x66000000),
                        1.0f to Color(0xCC000000)
                    )
                )
                .padding(horizontal = 8.dp, vertical = 7.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = room.title.ifBlank { room.hostName },
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = flag, fontSize = 13.5.sp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = "Active viewers",
                            tint = Color(0xFFFFE5B4),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (room.viewerCount > 0) "${room.viewerCount}" else heatCount,
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DiscoveryActiveUsersStrip(
    users: List<PublicProfile>,
    liveRoomByHostUid: Map<String, LiveRoom>,
    liveCount: Int,
    onOpenRoom: (LiveRoom) -> Unit,
    onSelectUser: (PublicProfile) -> Unit
) {
    val brand = LocalLalaBrand.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .testTag("discovery_active_users_strip"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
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
                        .background(Color(0xFF10B981))
                )
                Text(
                    text = "Active Now",
                    style = MaterialTheme.typography.labelLarge,
                    color = brand.inkPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (liveCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0x26EF4444),
                        border = BorderStroke(0.7.dp, Color(0x66EF4444))
                    ) {
                        Text(
                            text = "$liveCount Live",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFEF4444),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0x2210B981),
                    border = BorderStroke(0.7.dp, Color(0x5510B981))
                ) {
                    Text(
                        text = "${users.size} Active",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF10B981),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            users.forEach { user ->
                val liveRoom = liveRoomByHostUid[user.userId]
                val isLiveNow = liveRoom != null
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .width(58.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            if (liveRoom != null) onOpenRoom(liveRoom) else onSelectUser(user)
                        }
                        .testTag("active_user_item_${user.userId}")
                ) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .border(
                                    width = if (isLiveNow) 2.dp else 1.5.dp,
                                    brush = if (isLiveNow) {
                                        Brush.linearGradient(listOf(Color(0xFFEC4899), Color(0xFF8B5CF6)))
                                    } else {
                                        Brush.linearGradient(listOf(Color(0xFF10B981), Color(0xFF34D399)))
                                    },
                                    shape = CircleShape
                                )
                                .padding(2.5.dp)
                                .clip(CircleShape)
                                .background(brand.subtleSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!user.avatarUri.isNullOrBlank()) {
                                LalaAsyncImage(
                                    model = user.avatarUri,
                                    contentDescription = user.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = user.displayName.take(1).uppercase().ifBlank { "U" },
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = brand.inkPrimary
                                )
                            }
                        }

                        if (isLiveNow) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color(0xFFEF4444))
                                    .border(1.dp, Color.White, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 5.dp, vertical = 0.5.dp)
                            ) {
                                Text(
                                    text = "LIVE",
                                    fontSize = 7.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color.White
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF10B981))
                                    .border(1.5.dp, brand.cardSurface, CircleShape)
                            )
                        }
                    }

                    Text(
                        text = user.displayName.ifBlank { "User" },
                        fontSize = 10.5.sp,
                        fontWeight = if (isLiveNow) FontWeight.Bold else FontWeight.Medium,
                        color = brand.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun formatLiveHeatCount(value: Long): String {
    val safe = value.coerceAtLeast(1L)
    return when {
        safe >= 1_000_000L -> String.format(Locale.US, "%.1fM", safe / 1_000_000.0)
        safe >= 1_000L -> String.format(Locale.US, "%.1fk", safe / 1_000.0)
        else -> "$safe"
    }
}

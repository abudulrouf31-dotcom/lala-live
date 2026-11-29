package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.*
import com.example.data.live.LiveRoomLifecycleEngine
import com.example.ui.components.*
import com.example.ui.theme.LalaLiveTheme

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
    var selectedTopTab by remember { mutableIntStateOf(1) } // 0 Following, 1 Explore, 2 For You
    var selectedCountry by remember { mutableStateOf("Popular") }
    var showCountryExpanded by remember { mutableStateOf(false) }
    var showSearchOverlay by remember { mutableStateOf(false) }

    var nowTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(15_000L)
            nowTick = System.currentTimeMillis()
        }
    }

    val profileByUid = remember(publicProfiles) { publicProfiles.associateBy { it.userId } }

    // Strict VIDEO-only discovery: excludes Audio Party rooms, ended rooms, and stale ghost rooms (>45s without heartbeat)
    val activeRooms = remember(rooms, selectedTopTab, selectedCountry, followingUids, currentUid, nowTick) {
        LiveRoomLifecycleEngine.filterActiveVideoRooms(rooms, nowTick)
            .filter { room ->
                val isMine = room.hostUid == currentUid
                val countryOk = isMine || selectedCountry == "Popular" ||
                    room.hostCountry.equals(selectedCountry, ignoreCase = true)
                val tabOk = when (selectedTopTab) {
                    0 -> isMine || room.hostUid in followingUids
                    else -> true
                }
                countryOk && tabOk
            }
            .sortedWith(
                compareByDescending<LiveRoom> { it.hostUid == currentUid }
                    .thenByDescending { it.featured }
                    .thenByDescending { it.boosted }
                    .thenByDescending { it.viewerCount }
            )
    }

    val defaultExploreBanners = remember {
        listOf(
            PoppoDefaultBannerSlide(
                id = "ex_1",
                title = "Welcome to LaLa Live",
                dateRange = "Join • Chat • Make Friends Worldwide",
                rewardLine = "Double Rewards & Royal Host Bonuses!",
                badgeEmoji = "👑",
                gradientColors = listOf(Color(0xFF470DB3), Color(0xFF9E1DF7), Color(0xFFE024CC)),
                actionTarget = "rewards"
            ),
            PoppoDefaultBannerSlide(
                id = "ex_2",
                title = "Hourly TOP 10 Hosts",
                dateRange = "Live Leaderboard Updated Every Min",
                rewardLine = "Climb Ranks & Win Royal Badges",
                badgeEmoji = "🏆",
                gradientColors = listOf(Color(0xFF5D13E8), Color(0xFFC21DFF), Color(0xFFF59E0B)),
                actionTarget = "ranking"
            ),
            PoppoDefaultBannerSlide(
                id = "ex_3",
                title = "PK Arena Showdown",
                dateRange = "Daily Host Duels Live Now",
                rewardLine = "Send Gifts to Power Up Your Host!",
                badgeEmoji = "⚔️",
                gradientColors = listOf(Color(0xFFD91BFF), Color(0xFFFF2E93)),
                actionTarget = "gifts"
            ),
            PoppoDefaultBannerSlide(
                id = "ex_4",
                title = "New Star Creator Bonus",
                dateRange = "Go Live & Earn 70% Gift Points",
                rewardLine = "Join an Official Agency Today",
                badgeEmoji = "🌟",
                gradientColors = listOf(Color(0xFF3E0B9E), Color(0xFF7B22F5)),
                actionTarget = "rewards"
            )
        )
    }

    val topFourWithRank = remember(activeRooms) {
        activeRooms.take(4).mapIndexed { index, room -> (index + 1) to room }.chunked(2)
    }
    val remainingPairs = remember(activeRooms) { activeRooms.drop(4).chunked(2) }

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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LalaLuxuryColors.LavenderPageBrush)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                // 1. Royal Purple → Electric Magenta Wave Header + Glossy Sub-Tabs
                item {
                    LalaRoyalWaveHeader(bottomCornerRadius = 26.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            LalaCrownedLogoMark(compact = false)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                LalaGlassCircleIconButton(
                                    icon = Icons.Default.Search,
                                    contentDescription = "Search",
                                    onClick = { showSearchOverlay = true },
                                    modifier = Modifier.testTag("explore_search_btn")
                                )
                                LalaGoldTrophyButton(
                                    onClick = onOpenRanking,
                                    modifier = Modifier.testTag("explore_rank_btn")
                                )
                            }
                        }

                        // Glossy Sub-Tab Pill Bar: Live (Quick Go Live) | Following | Explore | For You
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Radiant Live action pill on left
                            Box(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color(0xFFFF369B), Color(0xFFD91BFF))
                                        )
                                    )
                                    .border(1.dp, Color(0xCCFFE9A8), RoundedCornerShape(999.dp))
                                    .clickable(onClick = onGoLive)
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Videocam,
                                        contentDescription = "Go Live",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Live",
                                        color = Color.White,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }

                            val tabs = listOf(
                                Triple(0, "Following", Icons.Default.Celebration),
                                Triple(1, "Explore", Icons.Default.Explore),
                                Triple(2, "For You", Icons.Default.LocalFireDepartment)
                            )
                            tabs.forEach { (idx, label, icon) ->
                                val selected = selectedTopTab == idx
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (selected) {
                                                Brush.horizontalGradient(
                                                    listOf(Color(0xFF7B19F0), Color(0xFFB81BF7))
                                                )
                                            } else {
                                                Brush.horizontalGradient(
                                                    listOf(Color(0x4A18053B), Color(0x4A18053B))
                                                )
                                            }
                                        )
                                        .border(
                                            width = if (selected) 1.1.dp else 0.7.dp,
                                            color = if (selected) LalaLuxuryColors.GoldBright else Color.White.copy(alpha = 0.22f),
                                            shape = RoundedCornerShape(999.dp)
                                        )
                                        .clickable { selectedTopTab = idx }
                                        .testTag("explore_tab_${label.lowercase().replace(" ", "_")}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier.padding(horizontal = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = null,
                                                tint = if (selected) LalaLuxuryColors.GoldBright else Color.White.copy(alpha = 0.85f),
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = label,
                                                color = Color.White,
                                                fontSize = 11.5.sp,
                                                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (selected) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 1.dp)
                                                    .width(24.dp)
                                                    .height(2.dp)
                                                    .clip(CircleShape)
                                                    .background(LalaLuxuryColors.GoldChampion)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Country / Region Filter Chips Row + Chevron Circle
                item {
                    val countryList = if (showCountryExpanded) {
                        LalaCatalogs.countries
                    } else {
                        listOf("Popular", "Pakistan", "India", "Nepal", "Philippines", "United States")
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(countryList) { country ->
                                val selected = selectedCountry == country
                                val flag = LalaCatalogs.countryFlags[country]
                                val chipLabel = if (country == "Popular") "All" else country
                                Box(
                                    modifier = Modifier
                                        .height(34.dp)
                                        .shadow(
                                            elevation = if (selected) 5.dp else 1.5.dp,
                                            shape = RoundedCornerShape(999.dp),
                                            ambientColor = LalaLuxuryColors.RoyalPurple
                                        )
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (selected) {
                                                Brush.horizontalGradient(LalaLuxuryColors.MagentaVioletGradient)
                                            } else {
                                                Brush.horizontalGradient(listOf(Color.White, Color(0xFFFAF5FF)))
                                            }
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (selected) Color(0xCCFFE78F) else LalaLuxuryColors.LavenderBorder,
                                            shape = RoundedCornerShape(999.dp)
                                        )
                                        .clickable { selectedCountry = country }
                                        .padding(horizontal = 13.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (country == "Popular") {
                                            Icon(
                                                Icons.Default.Public,
                                                contentDescription = null,
                                                tint = if (selected) Color.White else LalaLuxuryColors.RoyalPurple,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        } else if (flag != null) {
                                            Text(flag, fontSize = 13.sp)
                                        }
                                        Text(
                                            text = chipLabel,
                                            color = if (selected) Color.White else LalaLuxuryColors.InkPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.White,
                            border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorder),
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .size(34.dp)
                                .clickable { showCountryExpanded = !showCountryExpanded }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    if (showCountryExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = "More countries",
                                    tint = LalaLuxuryColors.RoyalPurple,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // 3. Compact Royal Honor & Activity Center Cards (Preserves all existing features & testTags)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(54.dp)
                                .shadow(4.dp, RoundedCornerShape(16.dp), ambientColor = LalaLuxuryColors.GoldRich)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF4C0FB8), Color(0xFF8C1FF2), Color(0xFFFFB82E))
                                    )
                                )
                                .border(1.dp, Color(0x88FFE699), RoundedCornerShape(16.dp))
                                .clickable(onClick = onOpenRanking)
                                .padding(horizontal = 14.dp)
                                .testTag("explore_honor_card")
                        ) {
                            Column(modifier = Modifier.align(Alignment.CenterStart)) {
                                Text(
                                    text = "Honor Rank",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "Top Creators",
                                    color = LalaLuxuryColors.GoldBright,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            LalaCrownArtwork(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .size(30.dp)
                            )
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .shadow(4.dp, RoundedCornerShape(16.dp), ambientColor = LalaLuxuryColors.NeonMagenta)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color(0xFF7B19F0), Color(0xFFD91BFF), Color(0xFFFF2E93))
                                        )
                                    )
                                    .border(1.dp, Color(0x88F5B3FF), RoundedCornerShape(16.dp))
                                    .clickable(onClick = onOpenRewards)
                                    .padding(horizontal = 14.dp)
                                    .testTag("explore_activity_card")
                            ) {
                                Column(modifier = Modifier.align(Alignment.CenterStart)) {
                                    Text(
                                        text = "Activity Center",
                                        color = Color.White,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Rewards & Events",
                                        color = Color(0xFFFFE4F4),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Icon(
                                    Icons.Default.CardGiftcard,
                                    contentDescription = null,
                                    tint = LalaLuxuryColors.GoldBright,
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .size(26.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 3.dp, y = (-4).dp)
                                    .size(19.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF2B56))
                                    .border(1.2.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("4", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }

                // 4. "Top 4 Live Hosts" Royal Section Header
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(listOf(Color(0xFF5312D8), Color(0xFF9E1DF7)))
                                )
                                .border(1.dp, Color(0xAAFFE694), RoundedCornerShape(999.dp))
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            LalaCrownArtwork(modifier = Modifier.size(18.dp))
                            Text(
                                text = "Top 4 Live Hosts",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(listOf(Color(0xFFD91BFF), Color(0xFFFF2E93)))
                                )
                                .clickable(onClick = onOpenRanking)
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "More",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                // 5. Live Host Grid + Promo Banner + Hot Live Section
                if (activeRooms.isEmpty()) {
                    item {
                        PoppoPromoBannerCarousel(
                            banners = promoBanners,
                            placement = "explore_top",
                            defaultSlides = defaultExploreBanners,
                            audienceContext = bannerAudienceContext,
                            onBannerImpression = onBannerImpression,
                            onRemoteBannerClick = { b -> onBannerClick(b) },
                            onDefaultSlideClick = { target ->
                                when (target) {
                                    "rewards" -> onOpenRewards()
                                    "gifts" -> onOpenGiftCenter()
                                    else -> onOpenRanking()
                                }
                            },
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorder),
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(26.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(LalaLuxuryColors.MagentaVioletGradient)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Videocam,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Text(
                                    text = "No live hosts in ${if (selectedCountry == "Popular") "All Regions" else selectedCountry} right now",
                                    color = LalaLuxuryColors.InkPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Tap LIVE below to start your broadcast and shine on the top stage!",
                                    color = LalaLuxuryColors.InkSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                } else {
                    items(topFourWithRank) { rankedPair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rankedPair.forEach { (rankNum, room) ->
                                val hostProfile = profileByUid[room.hostUid]
                                ExploreLiveRoomCard(
                                    room = room,
                                    rankNumber = rankNum,
                                    isMyLiveRoom = room.hostUid == currentUid,
                                    isFollowing = room.hostUid in followingUids,
                                    hostProfile = hostProfile,
                                    onFollowClick = hostProfile?.let { hp -> { onToggleFollow(hp) } },
                                    onClick = { onOpenRoom(room) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rankedPair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    // Royal Promo Banner Carousel
                    item {
                        PoppoPromoBannerCarousel(
                            banners = promoBanners,
                            placement = "explore_top",
                            defaultSlides = defaultExploreBanners,
                            audienceContext = bannerAudienceContext,
                            onBannerImpression = onBannerImpression,
                            onRemoteBannerClick = { b -> onBannerClick(b) },
                            onDefaultSlideClick = { target ->
                                when (target) {
                                    "rewards" -> onOpenRewards()
                                    "gifts" -> onOpenGiftCenter()
                                    else -> onOpenRanking()
                                }
                            },
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                        )
                    }

                    // Hot Live Section Header + Remaining Rooms
                    if (remainingPairs.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Sensors,
                                        contentDescription = null,
                                        tint = LalaLuxuryColors.NeonMagenta,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Hot Live",
                                        color = LalaLuxuryColors.InkPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable(onClick = onOpenRanking)
                                ) {
                                    Text(
                                        text = "More",
                                        color = LalaLuxuryColors.RoyalPurple,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = LalaLuxuryColors.RoyalPurple,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        items(remainingPairs) { pair ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { room ->
                                    val hostProfile = profileByUid[room.hostUid]
                                    ExploreLiveRoomCard(
                                        room = room,
                                        rankNumber = null,
                                        isMyLiveRoom = room.hostUid == currentUid,
                                        isFollowing = room.hostUid in followingUids,
                                        hostProfile = hostProfile,
                                        onFollowClick = hostProfile?.let { hp -> { onToggleFollow(hp) } },
                                        onClick = { onOpenRoom(room) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Floating Glowing Neon-Magenta LIVE Pill FAB
            LalaRoyalGradientPillButton(
                text = "LIVE",
                leadingIcon = Icons.Default.Videocam,
                gradient = listOf(Color(0xFFFF2E93), Color(0xFFD91BFF)),
                borderColor = Color(0xCCFFE9A3),
                height = 44.dp,
                onClick = onGoLive,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 14.dp, bottom = 14.dp)
                    .testTag("explore_go_live_fab")
            )
        }
    }
}

@Composable
private fun ExploreLiveRoomCard(
    room: LiveRoom,
    rankNumber: Int? = null,
    isMyLiveRoom: Boolean = false,
    isFollowing: Boolean = false,
    hostProfile: PublicProfile?,
    onFollowClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coverUri = room.coverUri?.takeIf { it.isNotBlank() }
        ?: hostProfile?.coverUri?.takeIf { it.isNotBlank() }
        ?: hostProfile?.avatarUri?.takeIf { it.isNotBlank() }
    val resolvedCover = remember(coverUri) { resolveLalaImageModel(coverUri) }
    val flag = LalaCatalogs.countryFlags[room.hostCountry] ?: LalaCatalogs.countryFlags[hostProfile?.countryCode ?: ""] ?: "🌐"
    val fallbackPalette = remember(room.hostUid) {
        val palettes = listOf(
            listOf(Color(0xFF4C0FB8), Color(0xFFD91BFF)),
            listOf(Color(0xFFB81BF7), Color(0xFFFF2E93)),
            listOf(Color(0xFF3E0B9E), Color(0xFF8B2CF5)),
            listOf(Color(0xFF6B14EC), Color(0xFFF59E0B))
        )
        palettes[(room.hostUid.hashCode() and 0x7fffffff) % palettes.size]
    }

    val rankAccent = when (rankNumber) {
        1 -> listOf(Color(0xFFFFE58A), Color(0xFFF59E0B))
        2 -> listOf(Color(0xFFE2E8F0), Color(0xFF94A3B8))
        3 -> listOf(Color(0xFFFDBA74), Color(0xFFC2642A))
        4 -> listOf(Color(0xFFC084FC), Color(0xFF7C3AED))
        else -> null
    }

    Box(
        modifier = modifier
            .aspectRatio(0.92f)
            .shadow(6.dp, RoundedCornerShape(18.dp), ambientColor = Color(0xFF8B2CF5))
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(fallbackPalette))
            .border(
                width = 1.4.dp,
                brush = Brush.linearGradient(
                    if (isMyLiveRoom || rankNumber == 1) {
                        listOf(Color(0xFFFFE58A), Color(0xFFD91BFF), Color(0xFFFFE58A))
                    } else {
                        listOf(Color(0x99C084FC), Color(0x66FFFFFF), Color(0x99E024FF))
                    }
                ),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .testTag("explore_room_card_${room.id}")
    ) {
        if (resolvedCover != null) {
            AsyncImage(
                model = resolvedCover,
                contentDescription = room.hostName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f))
                    .border(1.5.dp, Color.White.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    room.hostName.take(1).uppercase(),
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // Bottom atmospheric royal-dark scrim for razor-sharp label legibility
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.48f)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC160535)))
                )
        )

        // Top-left glowing LIVE pill
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(
                    Brush.horizontalGradient(
                        if (isMyLiveRoom) listOf(Color(0xFFFF2E63), Color(0xFFFF6B3D))
                        else listOf(Color(0xFF931CF7), Color(0xFFFF2E93))
                    )
                )
                .border(0.7.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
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
                        .background(Color(0xFF4ADE80))
                )
                Text(
                    text = if (isMyLiveRoom) "YOUR LIVE" else "LIVE",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp
                )
            }
        }

        // Top-right dark glass eye-count viewer pill
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0x9912042B))
                .border(0.7.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(999.dp))
                .padding(horizontal = 7.dp, vertical = 2.5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    Icons.Default.Visibility,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(11.dp)
                )
                Text(
                    text = formatCompactCount(room.viewerCount.coerceAtLeast(1)),
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Bottom info: PK pill + Rank Badge + Host Name + Flag + Follow Pill
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (room.pkActive) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Brush.horizontalGradient(LalaLuxuryColors.GoldGradient))
                        .padding(horizontal = 7.dp, vertical = 1.5.dp)
                ) {
                    Text(
                        text = "⚔️ PK LiveHouse",
                        color = Color(0xFF341059),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (rankNumber != null && rankAccent != null) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Brush.verticalGradient(rankAccent))
                                .border(0.8.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$rankNumber",
                                color = if (rankNumber <= 2) Color(0xFF331400) else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                    Text(
                        text = room.hostName,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(text = flag, fontSize = 11.sp)
                }

                Spacer(Modifier.width(4.dp))

                if (!isMyLiveRoom && onFollowClick != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (isFollowing) {
                                    Brush.horizontalGradient(listOf(Color(0x9934146B), Color(0x9934146B)))
                                } else {
                                    Brush.horizontalGradient(listOf(Color(0xFF7B19F0), Color(0xFFD91BFF)))
                                }
                            )
                            .border(0.8.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                            .clickable(onClick = onFollowClick)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (isFollowing) "✓" else "Follow",
                            color = Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else {
                    LiveEqualizerBars(tint = LalaLuxuryColors.GoldBright)
                }
            }
        }
    }
}

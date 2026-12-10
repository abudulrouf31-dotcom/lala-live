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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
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
import com.example.core.AppPreferences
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

/**
 * LALA LIVE Party Discovery Hub:
 * - Bold larger selected top tab (Me | Party) with crisp purple underline + Search & Gold Trophy
 * - Filter strip: Popular | PK Battle (strict PK rooms) | Event (all CEO/Admin event posters + event rooms)
 *   | Selected Country Pill FIRST right after Event | All 8 Regional Flag Cluster pills | Filter funnel picker
 * - Multi-poster CEO banner carousel displaying EVERY active poster uploaded from CEO Panel
 * - Clean, smooth horizontal Party room cards + floating warm-orange PARTY pill FAB
 */
@Composable
fun PartyScreen(
    currentUid: String = "",
    rooms: List<LiveRoom>,
    preferences: AppPreferences,
    promoBanners: List<PromoBanner> = emptyList(),
    publicProfiles: List<PublicProfile> = emptyList(),
    posts: List<SquarePost> = emptyList(),
    followingUids: Set<String> = emptySet(),
    onBannerClick: (PromoBanner) -> Unit = {},
    onBannerImpression: (PromoBanner) -> Unit = {},
    bannerAudienceContext: com.example.data.banner.BannerAudienceContext = com.example.data.banner.BannerAudienceContext(),
    onToggleFollow: (PublicProfile) -> Unit = {},
    onStartChatWithProfile: (PublicProfile) -> Unit = {},
    onSaveFilters: (country: String, language: String, category: String) -> Unit,
    onOpenRoom: (LiveRoom) -> Unit,
    onOpenRanking: () -> Unit,
    onOpenInvite: () -> Unit,
    onHoldParty: () -> Unit
) {
    @Suppress("UNUSED_EXPRESSION")
    onBannerImpression; bannerAudienceContext

    var selectedTopTab by remember { mutableIntStateOf(1) } // 0 Me/Following, 1 Party
    var selectedChip by remember { mutableIntStateOf(0) } // 0 Popular, 1 PK Battle, 2 Event
    var regionFilter by remember(preferences.savedPartyCountry) {
        mutableStateOf(DiscoveryRegionCatalog.fromStoredKey(preferences.savedPartyCountry))
    }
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

    val allActivePartyRooms = remember(rooms, nowTick) {
        LiveRoomLifecycleEngine.filterActiveAudioPartyRooms(rooms, nowTick)
    }

    val livePartyRoomByHostUid = remember(allActivePartyRooms) {
        allActivePartyRooms.associateBy { it.hostUid }
    }

    val activePartyUsers = remember(publicProfiles, livePartyRoomByHostUid, nowTick) {
        val byUid = linkedMapOf<String, PublicProfile>()
        livePartyRoomByHostUid.values.forEach { r ->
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
        publicProfiles.forEach { p ->
            if (!byUid.containsKey(p.userId) &&
                com.example.data.chat.ChatDeliveryStateMachine.isEffectivelyOnline(p, nowTick)
            ) {
                byUid[p.userId] = p
            }
        }
        byUid.values.sortedWith(
            compareByDescending<PublicProfile> { livePartyRoomByHostUid.containsKey(it.userId) }
                .thenByDescending { it.vipTier }
                .thenByDescending { it.wealthLevel }
        ).take(24)
    }

    val partyRooms = remember(allActivePartyRooms, selectedTopTab, selectedChip, regionFilter, followingUids, currentUid) {
        allActivePartyRooms
            .filter { r ->
                val isMine = r.hostUid == currentUid
                val tabOk = selectedTopTab == 1 || isMine || r.hostUid in followingUids
                val regionOk = regionFilter is DiscoveryRegionFilter.All || regionFilter.matchesRoom(r)
                val chipOk = when (selectedChip) {
                    1 -> r.pkActive
                    2 -> r.featured || r.boosted ||
                        r.category.contains("event", ignoreCase = true) ||
                        r.title.contains("event", ignoreCase = true)
                    else -> true
                }
                tabOk && regionOk && chipOk
            }
            .sortedWith(
                compareByDescending<LiveRoom> { it.hostUid == currentUid }
                    .thenByDescending { it.boosted }
                    .thenByDescending { it.pointsEarned }
                    .thenByDescending { it.viewerCount }
            )
    }

    val partyPromoBanners = remember(promoBanners) {
        promoBanners.filter { b ->
            b.active && b.published && (
                b.placement in setOf("all", "party_banner", "party_top", "event", "event_center") ||
                    b.placements.any { it in setOf("all", "party_banner", "party_top", "event", "event_center") }
                )
        }
    }

    val allActiveEventPosters = remember(promoBanners) {
        promoBanners.filter { it.active && it.published }
    }

    val topFour = remember(partyRooms) { partyRooms.take(4) }
    val remaining = remember(partyRooms) { partyRooms.drop(4) }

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
        // Refined Pro ambient top wash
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
                .testTag("party_room_list"),
            contentPadding = PaddingValues(bottom = 98.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
                // 1. Header: Me | Party (bold larger selected + purple underline) + Search & Gold Trophy
                item(key = "party_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            listOf("Me", "Party").forEachIndexed { idx, label ->
                                val selected = selectedTopTab == idx
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { selectedTopTab = idx }
                                        .padding(vertical = 2.dp)
                                        .testTag("party_tab_${label.lowercase()}")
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
                                .testTag("party_search_btn")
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
                                    contentDescription = "Search Party Rooms",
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
                                .testTag("party_rank_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = "Party Ranking",
                                tint = Color(0xFF4A2E00),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                // 2. Filter Strip: Popular | PK Battle | Event | Selected Country FIRST | 8 Regional Flag Clusters | Filter Funnel
                item(key = "party_filter_pills") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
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
                            val popActive = selectedChip == 0 && regionFilter is DiscoveryRegionFilter.All
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (popActive) brand.accentPillBg else brand.cardSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (popActive) activeHighlight.copy(alpha = 0.65f) else brand.cardBorder
                                ),
                                modifier = Modifier
                                    .clickable {
                                        selectedChip = 0
                                        regionFilter = DiscoveryRegionFilter.All
                                        onSaveFilters("ALL", preferences.savedPartyLanguage, preferences.savedPartyCategory)
                                    }
                                    .testTag("party_chip_popular")
                            ) {
                                Text(
                                    text = "Popular",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (popActive) activeHighlight else brand.inkSecondary,
                                    fontWeight = if (popActive) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 7.dp)
                                )
                            }

                            // PK Battle Pill
                            val pkActive = selectedChip == 1
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (pkActive) brand.accentPillBg else brand.cardSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (pkActive) activeHighlight.copy(alpha = 0.65f) else brand.cardBorder
                                ),
                                modifier = Modifier
                                    .clickable { selectedChip = if (pkActive) 0 else 1 }
                                    .testTag("party_chip_pk")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "PK",
                                        color = brand.rose,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Black,
                                        fontStyle = FontStyle.Italic
                                    )
                                    Text(
                                        text = "Battle",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (pkActive) activeHighlight else brand.inkSecondary,
                                        fontWeight = if (pkActive) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }

                            // Event Pill
                            val eventActive = selectedChip == 2
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (eventActive) brand.accentPillBg else brand.cardSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (eventActive) activeHighlight.copy(alpha = 0.65f) else brand.cardBorder
                                ),
                                modifier = Modifier
                                    .clickable { selectedChip = if (eventActive) 0 else 2 }
                                    .testTag("party_chip_event")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Flag,
                                        contentDescription = null,
                                        tint = brand.gold,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Event",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (eventActive) activeHighlight else brand.inkSecondary,
                                        fontWeight = if (eventActive) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            }

                            // Selected Single Country Pill placed FIRST right next to Event
                            val singleCountry = (regionFilter as? DiscoveryRegionFilter.SingleCountry)?.country
                            if (singleCountry != null) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = brand.accentPillBg,
                                    border = BorderStroke(1.dp, activeHighlight.copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .clickable { showCountryPicker = true }
                                        .testTag("party_selected_country_pill")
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
                                        val next = if (isSelected) DiscoveryRegionFilter.All
                                        else DiscoveryRegionFilter.Cluster(cluster)
                                        regionFilter = next
                                        onSaveFilters(next.storageKey(), preferences.savedPartyLanguage, preferences.savedPartyCategory)
                                    }
                                )
                            }
                        }

                        // Right-edge Filter Funnel button
                        IconButton(
                            onClick = { showCountryPicker = true },
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("party_country_filter_btn")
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

                // 2.5. Real-Time Active Now Users & Live Party Hosts Strip
                if (activePartyUsers.isNotEmpty() && selectedChip != 2) {
                    item(key = "party_active_users_strip") {
                        DiscoveryActiveUsersStrip(
                            users = activePartyUsers,
                            liveRoomByHostUid = livePartyRoomByHostUid,
                            liveCount = allActivePartyRooms.size,
                            onOpenRoom = onOpenRoom,
                            onSelectUser = onStartChatWithProfile
                        )
                    }
                }

                // 3. Dedicated Event Posters Section when Event tab is active
                if (selectedChip == 2) {
                    if (allActiveEventPosters.isNotEmpty()) {
                        item(key = "party_event_posters_hdr") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Official Event Posters",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = brand.inkPrimary
                                )
                                Text(
                                    text = "${allActiveEventPosters.size} Active",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = activeHighlight,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        items(allActiveEventPosters, key = { "event_poster_${it.id}" }) { banner ->
                            PartyCeoEventPosterCard(
                                banner = banner,
                                onClick = { onBannerClick(banner) }
                            )
                        }
                    } else {
                        item(key = "party_event_posters_empty") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = brand.cardSurface,
                                border = BorderStroke(1.dp, brand.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 4.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Flag,
                                        contentDescription = null,
                                        tint = brand.gold,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Text(
                                        text = "No official event posters right now",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = brand.inkPrimary
                                    )
                                    Text(
                                        text = "Event posters published from the CEO Panel appear here automatically.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = brand.inkMuted
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Party Room List + Multi-Poster CEO Banner Carousel
                if (partyRooms.isEmpty()) {
                    if (selectedChip != 2) {
                        item(key = "party_mid_banner_empty") {
                            CeoMultiPosterBannerCarousel(
                                banners = partyPromoBanners,
                                fallbackDrawableRes = R.drawable.img_banner_lucky_blessing,
                                fallbackTitle = "Lucky Blessing",
                                fallbackBadge = "x1000 Bonus",
                                fallbackBgColor = brand.headerStart,
                                onBannerClick = onBannerClick,
                                onFallbackClick = onOpenInvite,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                            )
                        }
                    }
                    item(key = "party_empty_card") {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = brand.cardSurface,
                            border = BorderStroke(1.dp, brand.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = brand.gold,
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = when {
                                        selectedTopTab == 0 -> "No followed voice party rooms live"
                                        selectedChip == 1 -> "No PK Battle party rooms live right now"
                                        selectedChip == 2 -> "No event party rooms live right now"
                                        regionFilter !is DiscoveryRegionFilter.All && allActivePartyRooms.isNotEmpty() ->
                                            "${allActivePartyRooms.size} party room(s) live in other regions"
                                        regionFilter !is DiscoveryRegionFilter.All -> "No party rooms live in this region"
                                        else -> "No party rooms active right now"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = brand.inkPrimary
                                )
                                Text(
                                    text = "Start a Party room and invite friends to chat on stage.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = brand.inkMuted
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (regionFilter !is DiscoveryRegionFilter.All || selectedChip != 0) {
                                        Button(
                                            onClick = {
                                                selectedChip = 0
                                                regionFilter = DiscoveryRegionFilter.All
                                                onSaveFilters("ALL", preferences.savedPartyLanguage, preferences.savedPartyCategory)
                                            },
                                            shape = RoundedCornerShape(999.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = brand.accentPillBg)
                                        ) {
                                            Text("Show All", color = brand.accentPillText, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Button(
                                        onClick = onHoldParty,
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = accent)
                                    ) {
                                        Text("Start a Party", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(topFour, key = { _, room -> room.id }) { idx, room ->
                        PartyHorizontalRoomCard(
                            room = room,
                            hostProfile = profileByUid[room.hostUid],
                            index = idx,
                            onClick = { onOpenRoom(room) }
                        )
                    }

                    // Mid-List Multi-Poster CEO Banner Carousel
                    if (selectedChip != 2) {
                        item(key = "party_mid_banner") {
                            CeoMultiPosterBannerCarousel(
                                banners = partyPromoBanners,
                                fallbackDrawableRes = R.drawable.img_banner_lucky_blessing,
                                fallbackTitle = "Lucky Blessing",
                                fallbackBadge = "x1000 Bonus",
                                fallbackBgColor = Color(0xFF3B0E78),
                                onBannerClick = onBannerClick,
                                onFallbackClick = onOpenInvite,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                            )
                        }
                    }

                    itemsIndexed(remaining, key = { _, room -> room.id }) { idx, room ->
                        PartyHorizontalRoomCard(
                            room = room,
                            hostProfile = profileByUid[room.hostUid],
                            index = idx + 4,
                            onClick = { onOpenRoom(room) }
                        )
                    }
                }
            }

            // 5. Floating Champagne-Gold "PARTY" Pill FAB
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 18.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xFFE8BE63), Color(0xFFC89632)))
                    )
                    .clickable(onClick = onHoldParty)
                    .testTag("party_hold_fab")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Start Party",
                        tint = Color(0xFF1F1400),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "PARTY",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF1F1400),
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.7.sp
                    )
                }
            }

            if (showCountryPicker) {
                DiscoveryCountryPickerSheet(
                    currentFilter = regionFilter,
                    onSelectFilter = { chosen ->
                        regionFilter = chosen
                        onSaveFilters(chosen.storageKey(), preferences.savedPartyLanguage, preferences.savedPartyCategory)
                    },
                    onDismiss = { showCountryPicker = false }
                )
            }
        }
}

@Composable
private fun PartyCeoEventPosterCard(
    banner: PromoBanner,
    onClick: () -> Unit
) {
    val brand = LocalLalaBrand.current
    val imgUrl = banner.mediaUrl?.takeIf { it.isNotBlank() } ?: banner.thumbnailUrl
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = brand.cardSurface,
        border = BorderStroke(1.dp, brand.cardBorder),
        shadowElevation = if (brand.isDark) 0.dp else 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .clickable(onClick = onClick)
            .testTag("party_event_poster_${banner.id}")
    ) {
        Column {
            if (!imgUrl.isNullOrBlank()) {
                LalaAsyncImage(
                    model = imgUrl,
                    contentDescription = banner.title.ifBlank { "Official Event Poster" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(142.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                        .background(
                            Brush.horizontalGradient(listOf(brand.headerStart, brand.headerMid, brand.headerEnd))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = banner.title.ifBlank { "LALA LIVE Official Event" },
                        style = MaterialTheme.typography.titleLarge,
                        color = brand.gold,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = banner.title.ifBlank { "LALA LIVE Official Event" },
                        style = MaterialTheme.typography.titleSmall,
                        color = brand.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (banner.subtitle.isNotBlank()) {
                        Text(
                            text = banner.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = brand.inkMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = brand.accentPillBg
                ) {
                    Text(
                        text = "Join",
                        style = MaterialTheme.typography.labelMedium,
                        color = brand.accentPillText,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PartyHorizontalRoomCard(
    room: LiveRoom,
    hostProfile: PublicProfile?,
    index: Int,
    onClick: () -> Unit
) {
    val brand = LocalLalaBrand.current
    val coverUri = room.coverUri?.takeIf { it.isNotBlank() }
        ?: hostProfile?.avatarUri?.takeIf { it.isNotBlank() }
    val flag = CountryCatalog.flagFor(
        room.hostCountry.ifBlank { hostProfile?.countryCode.orEmpty() }
    )
    val hostLevel = (hostProfile?.userLevel ?: 2).coerceAtLeast(1)

    val subtleAccentTint = when (index % 4) {
        0 -> brand.gold.copy(alpha = if (brand.isDark) 0.11f else 0.10f)
        1 -> brand.emerald.copy(alpha = if (brand.isDark) 0.11f else 0.09f)
        2 -> MaterialTheme.colorScheme.primary.copy(alpha = if (brand.isDark) 0.14f else 0.09f)
        else -> brand.rose.copy(alpha = if (brand.isDark) 0.11f else 0.08f)
    }

    val (lvBg, catBg, catText) = when (index % 4) {
        0 -> Triple(Color(0xFFD97706), brand.goldContainer, brand.gold)
        1 -> Triple(Color(0xFF0E9F6E), brand.subtleSurface, brand.emerald)
        2 -> Triple(MaterialTheme.colorScheme.primary, brand.accentPillBg, brand.accentPillText)
        else -> Triple(Color(0xFFBE295A), brand.roseContainer, brand.rose)
    }

    val avatarBorder = when (index % 4) {
        0 -> Brush.linearGradient(listOf(brand.gold, Color(0xFFC89632)))
        1 -> Brush.linearGradient(listOf(brand.emerald, brand.cyan))
        2 -> Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, brand.gold))
        else -> Brush.linearGradient(listOf(brand.rose, MaterialTheme.colorScheme.primary))
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = brand.cardSurface,
        border = BorderStroke(1.dp, brand.cardBorder),
        shadowElevation = if (brand.isDark) 0.dp else 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .clickable(onClick = onClick)
            .testTag("party_room_card_${room.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color.Transparent,
                        0.55f to Color.Transparent,
                        1.0f to subtleAccentTint
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(brand.subtleSurface)
                        .border(1.8.dp, avatarBorder, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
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
                                    Brush.linearGradient(listOf(brand.headerMid, brand.headerEnd))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = room.hostName.take(2).uppercase(),
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(74.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(end = if (room.pkActive) 44.dp else 0.dp)
                        ) {
                            Text(text = flag, fontSize = 14.sp)
                            Text(
                                text = room.title.ifBlank { "${room.hostName}'s room" },
                                style = MaterialTheme.typography.titleMedium,
                                color = brand.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = room.description.orEmpty().ifBlank { "Welcome to ${room.hostName}'s voice party" },
                            style = MaterialTheme.typography.bodySmall,
                            color = brand.inkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = lvBg
                            ) {
                                Text(
                                    text = "Lv.$hostLevel",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = catBg
                            ) {
                                Text(
                                    text = room.category.ifBlank { "Music Party" },
                                    color = catText,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Equalizer,
                                contentDescription = "Active participants",
                                tint = brand.gold,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "${(room.viewerCount.coerceAtLeast(0) + 1)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = brand.inkPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (room.pkActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(bottomStart = 10.dp, topEnd = 18.dp))
                        .background(
                            Brush.horizontalGradient(listOf(MaterialTheme.colorScheme.primary, brand.rose))
                        )
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "PK",
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                        fontStyle = FontStyle.Italic
                    )
                }
            }
        }
    }
}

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
import com.example.core.AppPreferences
import com.example.data.*
import com.example.data.live.LiveRoomLifecycleEngine
import com.example.ui.components.*
import com.example.ui.theme.LalaLiveTheme

@OptIn(ExperimentalMaterial3Api::class)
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
    var selectedTopTab by remember { mutableIntStateOf(1) } // 0 Following, 1 Party
    var selectedCountry by remember(preferences.savedPartyCountry) { mutableStateOf(preferences.savedPartyCountry.ifBlank { "Popular" }) }
    var selectedLanguage by remember(preferences.savedPartyLanguage) { mutableStateOf(preferences.savedPartyLanguage) }
    var selectedCategory by remember(preferences.savedPartyCategory) { mutableStateOf(preferences.savedPartyCategory) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showSearchOverlay by remember { mutableStateOf(false) }

    var nowTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(15_000L)
            nowTick = System.currentTimeMillis()
        }
    }

    val profileByUid = remember(publicProfiles) { publicProfiles.associateBy { it.userId } }

    // Strict AUDIO PARTY-only discovery: NEVER leaks Video Live rooms, ended rooms, or stale ghost rooms
    val partyRooms = remember(rooms, selectedTopTab, selectedCountry, selectedLanguage, selectedCategory, followingUids, currentUid, nowTick) {
        LiveRoomLifecycleEngine.filterActiveAudioPartyRooms(rooms, nowTick)
            .filter { r ->
                val isMine = r.hostUid == currentUid
                val tabOk = selectedTopTab == 1 || isMine || r.hostUid in followingUids
                val countryOk = isMine || selectedCountry == "Popular" || r.hostCountry.equals(selectedCountry, ignoreCase = true)
                val langOk = isMine || selectedLanguage == "All" || r.language.equals(selectedLanguage, ignoreCase = true)
                val catOk = isMine || selectedCategory == "All" || r.category.equals(selectedCategory, ignoreCase = true)
                tabOk && countryOk && langOk && catOk
            }
            .sortedWith(
                compareByDescending<LiveRoom> { it.hostUid == currentUid }
                    .thenByDescending { it.boosted }
                    .thenByDescending { it.viewerCount }
            )
    }

    val defaultPartyBanners = remember {
        listOf(
            PoppoDefaultBannerSlide(
                id = "pt_1",
                title = "Blessed Friday Fest",
                dateRange = "25/11/2026 - 01/12/2026 (UTC+8)",
                rewardLine = "Double Rewards, Exclusive Deals!",
                badgeEmoji = "👑",
                gradientColors = listOf(Color(0xFF4A0E9E), Color(0xFFB5179E), Color(0xFFF59E0B)),
                actionTarget = "ranking"
            ),
            PoppoDefaultBannerSlide(
                id = "pt_2",
                title = "Voice Party Super Seats",
                dateRange = "4 / 6 / 9 / 12 / 16 Seat Rooms Open",
                rewardLine = "Hold A Party & Invite Friends",
                badgeEmoji = "🎙️",
                gradientColors = listOf(Color(0xFF5D13E8), Color(0xFFD91BFF)),
                actionTarget = "invite"
            ),
            PoppoDefaultBannerSlide(
                id = "pt_3",
                title = "Invite Friends Bonus",
                dateRange = "Earn Instant Rewards Per Invite",
                rewardLine = "Share Room Code • Earn Coins",
                badgeEmoji = "🎉",
                gradientColors = listOf(Color(0xFF7B22F5), Color(0xFFFF2E93)),
                actionTarget = "invite"
            ),
            PoppoDefaultBannerSlide(
                id = "pt_4",
                title = "Weekend Karaoke Party",
                dateRange = "Every Fri - Sun Night",
                rewardLine = "Top Voice Hosts Win Medal Wall",
                badgeEmoji = "🎵",
                gradientColors = listOf(Color(0xFF3A0CA3), Color(0xFF9E1DF7)),
                actionTarget = "ranking"
            )
        )
    }

    val topFour = remember(partyRooms) { partyRooms.take(4) }
    val remaining = remember(partyRooms) { partyRooms.drop(4) }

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
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Royal Purple → Electric Magenta Wave Header
                item {
                    LalaRoyalWaveHeader(bottomCornerRadius = 24.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 10.dp, top = 6.dp, bottom = 10.dp),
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
                                    modifier = Modifier.testTag("party_search_btn")
                                )
                                LalaGoldTrophyButton(
                                    onClick = onOpenRanking,
                                    modifier = Modifier.testTag("party_rank_btn")
                                )
                            }
                        }
                    }
                }

                // 2. Following | Party 🎉 Sub-Tabs
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(22.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { selectedTopTab = 0 }
                                .testTag("party_tab_following")
                        ) {
                            Text(
                                text = "Following",
                                color = if (selectedTopTab == 0) LalaLuxuryColors.RoyalPurple else LalaLuxuryColors.InkMuted,
                                fontSize = if (selectedTopTab == 0) 20.sp else 16.5.sp,
                                fontWeight = if (selectedTopTab == 0) FontWeight.ExtraBold else FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (selectedTopTab == 0) 32.dp else 0.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(LalaLuxuryColors.RoyalPurple)
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { selectedTopTab = 1 }
                                .testTag("party_tab_party")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Party",
                                    color = if (selectedTopTab == 1) LalaLuxuryColors.RoyalPurple else LalaLuxuryColors.InkMuted,
                                    fontSize = if (selectedTopTab == 1) 21.sp else 16.5.sp,
                                    fontWeight = if (selectedTopTab == 1) FontWeight.ExtraBold else FontWeight.SemiBold
                                )
                                Text("🎉", fontSize = 18.sp)
                            }
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (selectedTopTab == 1) 36.dp else 0.dp)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(LalaLuxuryColors.RoyalPurple)
                            )
                        }
                    }
                }

                // 3. Country Chips Row + Filter Chevron Circle
                item {
                    val quickCountries = listOf("Popular", "Pakistan", "Philippines", "Nepal", "India", "United States")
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
                            items(quickCountries) { country ->
                                val selected = selectedCountry == country
                                val flag = LalaCatalogs.countryFlags[country]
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
                                        .clickable {
                                            selectedCountry = country
                                            onSaveFilters(country, selectedLanguage, selectedCategory)
                                        }
                                        .padding(horizontal = 13.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (country == "Popular") {
                                            Text("🔥", fontSize = 12.sp)
                                        } else if (flag != null) {
                                            Text(flag, fontSize = 13.sp)
                                        }
                                        Text(
                                            text = country,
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
                                .clickable { showFilterSheet = true }
                                .testTag("party_filter_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Filter party rooms",
                                    tint = LalaLuxuryColors.RoyalPurple,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // 4. Party Rooms List + Inline Promo Banner
                if (partyRooms.isEmpty()) {
                    item {
                        PoppoPromoBannerCarousel(
                            banners = promoBanners,
                            placement = "party_banner",
                            defaultSlides = defaultPartyBanners,
                            audienceContext = bannerAudienceContext,
                            onBannerImpression = onBannerImpression,
                            onRemoteBannerClick = { b -> onBannerClick(b) },
                            onDefaultSlideClick = { target ->
                                if (target == "invite") onOpenInvite() else onOpenRanking()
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
                                        .background(Brush.linearGradient(LalaLuxuryColors.MagentaVioletGradient)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Celebration, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                                }
                                Text(
                                    text = "No voice parties live in $selectedCountry yet",
                                    color = LalaLuxuryColors.InkPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Tap PARTY below to launch a 4, 6, 9, 12, or 16-seat party stage!",
                                    color = LalaLuxuryColors.InkSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                } else {
                    items(topFour, key = { it.id }) { room ->
                        PartyHorizontalRoomCard(
                            room = room,
                            isMyPartyRoom = room.hostUid == currentUid,
                            hostProfile = profileByUid[room.hostUid],
                            onClick = { onOpenRoom(room) },
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                    }

                    item {
                        PoppoPromoBannerCarousel(
                            banners = promoBanners,
                            placement = "party_banner",
                            defaultSlides = defaultPartyBanners,
                            audienceContext = bannerAudienceContext,
                            onBannerImpression = onBannerImpression,
                            onRemoteBannerClick = { b -> onBannerClick(b) },
                            onDefaultSlideClick = { target ->
                                if (target == "invite") onOpenInvite() else onOpenRanking()
                            },
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                        )
                    }

                    items(remaining, key = { it.id }) { room ->
                        PartyHorizontalRoomCard(
                            room = room,
                            isMyPartyRoom = room.hostUid == currentUid,
                            hostProfile = profileByUid[room.hostUid],
                            onClick = { onOpenRoom(room) },
                            modifier = Modifier.padding(horizontal = 14.dp)
                        )
                    }
                }
            }

            // Floating Glowing Neon-Magenta PARTY Pill FAB
            LalaRoyalGradientPillButton(
                text = "PARTY",
                leadingIcon = Icons.Default.Videocam,
                gradient = listOf(Color(0xFFE024FF), Color(0xFFFF2E93)),
                borderColor = Color(0xCCFFE9A3),
                height = 44.dp,
                onClick = onHoldParty,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 14.dp, bottom = 14.dp)
                    .testTag("party_hold_party_fab")
            )
        }

        // Refined Luxury Filter Sheet
        if (showFilterSheet) {
            ModalBottomSheet(
                onDismissRequest = { showFilterSheet = false },
                containerColor = Color.White,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Filter Party Rooms",
                        color = LalaLuxuryColors.InkPrimary,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    Text("Country", color = LalaLuxuryColors.InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(LalaCatalogs.countries) { c ->
                            FilterChip(
                                selected = selectedCountry == c,
                                onClick = { selectedCountry = c },
                                label = { Text(c, fontSize = 12.sp) }
                            )
                        }
                    }

                    Text("Category", color = LalaLuxuryColors.InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(LalaCatalogs.roomCategories) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat, fontSize = 12.sp) }
                            )
                        }
                    }

                    Text("Language", color = LalaLuxuryColors.InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(LalaCatalogs.languages) { lang ->
                            FilterChip(
                                selected = selectedLanguage == lang,
                                onClick = { selectedLanguage = lang },
                                label = { Text(lang, fontSize = 12.sp) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                selectedCountry = "Popular"
                                selectedLanguage = "All"
                                selectedCategory = "All"
                                onSaveFilters("Popular", "All", "All")
                                showFilterSheet = false
                            },
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, LalaLuxuryColors.LavenderBorderStrong),
                            modifier = Modifier.weight(1f)
                        ) { Text("Reset", color = LalaLuxuryColors.RoyalPurple) }
                        LalaRoyalGradientPillButton(
                            text = "Apply",
                            height = 42.dp,
                            onClick = {
                                onSaveFilters(selectedCountry, selectedLanguage, selectedCategory)
                                showFilterSheet = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PartyHorizontalRoomCard(
    room: LiveRoom,
    isMyPartyRoom: Boolean = false,
    hostProfile: PublicProfile?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coverUri = room.coverUri?.takeIf { it.isNotBlank() }
        ?: hostProfile?.avatarUri?.takeIf { it.isNotBlank() }
        ?: hostProfile?.coverUri?.takeIf { it.isNotBlank() }
    val resolvedCover = remember(coverUri) { resolveLalaImageModel(coverUri) }
    val flag = LalaCatalogs.countryFlags[room.hostCountry] ?: LalaCatalogs.countryFlags[hostProfile?.countryCode ?: ""] ?: "🌐"
    val isSpecialTag = room.category.equals("Chatting", ignoreCase = true) || room.category.equals("Beauty", ignoreCase = true)
    val badgeBg = if (isSpecialTag) Color(0xFFEDE2FF) else Color(0xFFFFF0C7)
    val badgeFg = if (isSpecialTag) Color(0xFF6B1BE8) else Color(0xFFB46900)
    val badgeText = when {
        room.category.equals("Beauty", ignoreCase = true) -> "💜 Special party is here"
        room.category.equals("Music", ignoreCase = true) || room.category.equals("Singing", ignoreCase = true) -> "🎵 Music & Singing"
        room.category.equals("PK", ignoreCase = true) -> "🔥 Party PK Battle"
        else -> "🎮 ${room.category.ifBlank { "Chat Party" }}"
    }

    val avatarPalette = remember(room.hostUid) {
        val list = listOf(
            listOf(Color(0xFF6314EB), Color(0xFFE024FF)),
            listOf(Color(0xFF8B2CF5), Color(0xFFFF2E93)),
            listOf(Color(0xFF4C0FB8), Color(0xFFF59E0B)),
            listOf(Color(0xFF7B22F5), Color(0xFF3CCBFF))
        )
        list[(room.hostUid.hashCode() and 0x7fffffff) % list.size]
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        shadowElevation = if (isMyPartyRoom) 6.dp else 3.dp,
        border = BorderStroke(
            width = if (isMyPartyRoom) 1.5.dp else 1.dp,
            color = if (isMyPartyRoom) LalaLuxuryColors.NeonMagenta else LalaLuxuryColors.LavenderBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("party_room_card_${room.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(listOf(Color.White, Color(0xFFFCF9FF)))
                )
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left: Square Rounded Host Cover (78.dp) with Top-Left Royal Party Tag
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(avatarPalette))
                    .border(1.dp, LalaLuxuryColors.LavenderBorderStrong, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (resolvedCover != null) {
                    AsyncImage(
                        model = resolvedCover,
                        contentDescription = room.hostName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        room.hostName.take(1).uppercase(),
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .clip(RoundedCornerShape(bottomEnd = 10.dp))
                        .background(
                            Brush.horizontalGradient(
                                if (isMyPartyRoom) listOf(Color(0xFFFF2E63), Color(0xFFFF6B3D))
                                else listOf(Color(0xFF6B14EC), Color(0xFFB81BF7))
                            )
                        )
                        .padding(horizontal = 7.dp, vertical = 2.5.dp)
                ) {
                    Text(
                        text = if (isMyPartyRoom) "● LIVE" else "🎉 Party",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // Middle: Title + Flag, Pastel Category Pill, Participant Avatar Cluster + Purple Seat Count
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = room.title.ifBlank { room.hostName },
                        color = LalaLuxuryColors.InkPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(text = flag, fontSize = 13.sp)
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = badgeText,
                        color = badgeFg,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }

                // Overlapping participant avatars + vivid purple seat count circle
                Row(
                    horizontalArrangement = Arrangement.spacedBy((-6).dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val seatColors = listOf(Color(0xFF7B22F5), Color(0xFFD91BFF), Color(0xFFFF2E93))
                    seatColors.forEachIndexed { idx, col ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(col)
                                .border(1.5.dp, Color.White, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (idx == 0) room.hostName.take(1).uppercase() else "${idx + 1}",
                                color = Color.White,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFF6B14EC), Color(0xFFA855F7))))
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${room.seatCount.coerceAtLeast(4)}",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // Right Column: Top Animated Equalizer + Viewer Count, Bottom Vivid Magenta-Violet "Join" Pill
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.height(74.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    LiveEqualizerBars(tint = LalaLuxuryColors.RoyalPurple)
                    Text(
                        text = formatCompactCount(room.viewerCount.coerceAtLeast(1)),
                        color = LalaLuxuryColors.RoyalPurple,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }

                Box(
                    modifier = Modifier
                        .shadow(4.dp, RoundedCornerShape(999.dp), ambientColor = LalaLuxuryColors.NeonMagenta)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFFE024FF), Color(0xFFFF2E93))
                            )
                        )
                        .border(0.8.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                        .clickable(onClick = onClick)
                        .padding(horizontal = 13.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.Groups,
                            contentDescription = "Join party",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Join",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

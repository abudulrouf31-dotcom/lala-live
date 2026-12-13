package com.example.ui.social

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideoChat
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.AppSettings
import com.example.data.PublicProfile
import com.example.ui.theme.LocalLalaBrand
import com.example.ui.theme.lalaScreenCanvasBrush
import java.text.NumberFormat
import java.util.Locale

/**
 * Chamet-style 1-on-1 Live Video & Audio Match Calling Hub.
 * Features:
 * - Instant Random Video / Voice Match with real online creators
 * - Live Admin-configured Coin Rate pills & Security indicators
 * - Real-time Online / Verified Host / Global filters
 * - 2-column portrait creator cards with instant Video Call, Audio Call, and Direct Chat buttons
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChametCallHubScreen(
    currentUid: String,
    myCoins: Long,
    appSettings: AppSettings,
    publicProfiles: List<PublicProfile>,
    onStartVideoCall: (PublicProfile) -> Unit,
    onStartAudioCall: (PublicProfile) -> Unit,
    onOpenDirectChat: (PublicProfile) -> Unit,
    onOpenCallHistory: () -> Unit,
    onOpenCoinRecharge: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var selectedFilter by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }

    val formattedCoins = remember(myCoins) {
        NumberFormat.getIntegerInstance(Locale.US).format(myCoins)
    }

    val eligiblePeers = remember(publicProfiles, currentUid) {
        publicProfiles
            .filter { it.userId.isNotBlank() && it.userId != currentUid }
            .sortedWith(
                compareByDescending<PublicProfile> { it.isEffectivelyOnline() }
                    .thenByDescending { it.hostVerified }
                    .thenByDescending { it.blueTickVerified }
                    .thenByDescending { it.followersCount }
            )
    }

    val onlinePeers = remember(eligiblePeers) {
        eligiblePeers.filter { it.isEffectivelyOnline() }
    }

    val displayedPeers = remember(eligiblePeers, selectedFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        eligiblePeers.filter { p ->
            val filterOk = when (selectedFilter) {
                "Online" -> p.isEffectivelyOnline()
                "Hosts" -> p.hostVerified || p.blueTickVerified
                "VIP" -> p.vipTier > 0 || p.userLevel >= 10
                else -> true
            }
            val queryOk = q.isEmpty() ||
                p.displayName.lowercase().contains(q) ||
                p.lalaId.lowercase().contains(q) ||
                (p.countryName?.lowercase()?.contains(q) == true)
            filterOk && queryOk
        }
    }

    val pulse = rememberInfiniteTransition(label = "match_pulse")
    val matchScale by pulse.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.045f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "match_btn_scale"
    )

    val unitSuffix = if (appSettings.callBillingMode == "per_call") "call" else "min"
    val videoRateLabel = if (appSettings.videoCallCoinsPerMin > 0) {
        "${appSettings.videoCallCoinsPerMin}/$unitSuffix"
    } else "Free"
    val audioRateLabel = if (appSettings.audioCallCoinsPerMin > 0) {
        "${appSettings.audioCallCoinsPerMin}/$unitSuffix"
    } else "Free"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
            .testTag("chamet_call_hub_screen")
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("call_hub_back_btn")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = brand.inkPrimary
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = "1-on-1 Live Match",
                                color = brand.inkPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "${onlinePeers.size} creators online now",
                                color = brand.emerald,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    },
                    actions = {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = brand.goldContainer,
                            border = BorderStroke(1.dp, brand.gold.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(onClick = onOpenCoinRecharge)
                                .testTag("call_hub_coins_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.MonetizationOn,
                                    contentDescription = "Coins",
                                    tint = brand.gold,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = formattedCoins,
                                    color = brand.inkPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    Icons.Default.AddCircle,
                                    contentDescription = "Recharge",
                                    tint = brand.accentPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(4.dp))
                        IconButton(
                            onClick = onOpenCallHistory,
                            modifier = Modifier.testTag("call_hub_history_btn")
                        ) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = "Call History",
                                tint = brand.inkPrimary
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 158.dp),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = innerPadding.calculateTopPadding() + 6.dp,
                    bottom = innerPadding.calculateBottomPadding() + 28.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Hero Random Match Banner (Chamet-style instant video & voice match)
                item(span = { GridItemSpan(maxLineSpan) }, key = "call_match_hero") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, brand.accentPrimary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            brand.headerStart,
                                            brand.headerMid,
                                            brand.rose.copy(alpha = 0.85f)
                                        )
                                    )
                                )
                                .padding(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "Instant 1-on-1 Video & Voice",
                                            color = Color.White,
                                            fontSize = 16.5.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = if (appSettings.callsEnabled) {
                                                "HD ZegoCloud RTC • Video $videoRateLabel • Voice $audioRateLabel"
                                            } else {
                                                "Calling is currently paused by Admin Security"
                                            },
                                            color = Color.White.copy(alpha = 0.86f),
                                            fontSize = 11.5.sp
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White.copy(alpha = 0.16f)
                                    ) {
                                        Icon(
                                            Icons.Default.VideoChat,
                                            contentDescription = null,
                                            tint = brand.gold,
                                            modifier = Modifier
                                                .padding(10.dp)
                                                .size(24.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    val matchTarget = onlinePeers.randomOrNull() ?: eligiblePeers.firstOrNull()
                                    Button(
                                        onClick = { matchTarget?.let(onStartVideoCall) },
                                        enabled = matchTarget != null && appSettings.callsEnabled && appSettings.videoCallsEnabled,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFFF3D7F),
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .scale(if (matchTarget != null) matchScale else 1f)
                                            .testTag("call_hub_random_video_match_btn")
                                    ) {
                                        Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Column {
                                            Text("Video Match", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                                            Text(videoRateLabel, fontSize = 10.sp, color = Color.White.copy(alpha = 0.9f))
                                        }
                                    }

                                    Button(
                                        onClick = { matchTarget?.let(onStartAudioCall) },
                                        enabled = matchTarget != null && appSettings.callsEnabled && appSettings.audioCallsEnabled,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.White.copy(alpha = 0.2f),
                                            contentColor = Color.White
                                        ),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("call_hub_random_audio_match_btn")
                                    ) {
                                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Column {
                                            Text("Voice Match", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                                            Text(audioRateLabel, fontSize = 10.sp, color = Color.White.copy(alpha = 0.9f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Search & Filter Bar
                item(span = { GridItemSpan(maxLineSpan) }, key = "call_hub_filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = "Search creators", tint = brand.inkMuted)
                            },
                            placeholder = {
                                Text("Search by Name, ID or Country...", fontSize = 13.sp, color = brand.inkMuted)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("call_hub_search_input")
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val filters = listOf("All", "Online", "Hosts", "VIP")
                            items(filters, key = { it }) { filter ->
                                val selected = selectedFilter == filter
                                FilterChip(
                                    selected = selected,
                                    onClick = { selectedFilter = filter },
                                    label = {
                                        val label = if (filter == "Online") "Online (${onlinePeers.size})" else filter
                                        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    },
                                    modifier = Modifier.testTag("call_hub_filter_${filter.lowercase()}")
                                )
                            }
                        }
                    }
                }

                if (displayedPeers.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "call_hub_empty") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = brand.cardSurface,
                            border = BorderStroke(1.dp, brand.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.VideoCall,
                                    contentDescription = null,
                                    tint = brand.accentPrimary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    "No creators match this filter yet",
                                    color = brand.inkPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Switch to All or check back shortly as online creators join.",
                                    color = brand.inkSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                } else {
                    items(displayedPeers, key = { it.userId }) { peer ->
                        ChametCreatorCallCard(
                            peer = peer,
                            videoRateLabel = videoRateLabel,
                            callsEnabled = appSettings.callsEnabled,
                            videoEnabled = appSettings.videoCallsEnabled,
                            audioEnabled = appSettings.audioCallsEnabled,
                            onVideoCall = { onStartVideoCall(peer) },
                            onAudioCall = { onStartAudioCall(peer) },
                            onChat = { onOpenDirectChat(peer) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChametCreatorCallCard(
    peer: PublicProfile,
    videoRateLabel: String,
    callsEnabled: Boolean,
    videoEnabled: Boolean,
    audioEnabled: Boolean,
    onVideoCall: () -> Unit,
    onAudioCall: () -> Unit,
    onChat: () -> Unit
) {
    val brand = LocalLalaBrand.current
    val isOnline = peer.isEffectivelyOnline()

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = brand.cardSurface,
        border = BorderStroke(
            width = if (isOnline) 1.2.dp else 0.9.dp,
            color = if (isOnline) brand.emerald.copy(alpha = 0.5f) else brand.cardBorder
        ),
        shadowElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(236.dp)
            .testTag("call_hub_card_${peer.userId}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Portrait backdrop
            if (!peer.avatarUri.isNullOrBlank()) {
                AsyncImage(
                    model = peer.avatarUri,
                    contentDescription = peer.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    brand.headerStart,
                                    brand.accentPrimary.copy(alpha = 0.85f),
                                    brand.rose.copy(alpha = 0.72f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = peer.displayName.take(1).uppercase().ifBlank { "L" },
                        color = Color.White,
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            // Bottom gradient scrim for razor-sharp readability
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Black.copy(alpha = 0.25f),
                            0.48f to Color.Transparent,
                            1.0f to Color(0xE80A0D18)
                        )
                    )
            )

            // Top Online Status + Rate Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isOnline) Color(0xCC10B981) else Color(0xB3334155)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isOnline) Color(0xFFA7F3D0) else Color(0xFF94A3B8))
                        )
                        Text(
                            text = if (isOnline) "Online" else "Offline",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xB814101D)
                ) {
                    Text(
                        text = "🪙 $videoRateLabel",
                        color = Color(0xFFFCD34D),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            // Bottom Identity + Quick Video / Audio / Chat Actions
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = peer.displayName.ifBlank { "Creator" },
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (peer.blueTickVerified || peer.hostVerified) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Default.Verified,
                            contentDescription = "Verified",
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = "ID: ${peer.lalaId.filter { it.isDigit() }.ifBlank { peer.lalaId }} • Lv.${peer.userLevel}",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (callsEnabled && videoEnabled) Color(0xFFFF3D7F) else Color(0xFF475569),
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = callsEnabled && videoEnabled, onClick = onVideoCall)
                            .testTag("call_hub_video_btn_${peer.userId}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.Videocam, contentDescription = "Video Call", tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Call", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (callsEnabled && audioEnabled) Color(0xFF10B981) else Color(0xFF475569),
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(enabled = callsEnabled && audioEnabled, onClick = onAudioCall)
                            .testTag("call_hub_audio_btn_${peer.userId}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Call, contentDescription = "Audio Call", tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.22f),
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onChat)
                            .testTag("call_hub_chat_btn_${peer.userId}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "Message", tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }
    }
}

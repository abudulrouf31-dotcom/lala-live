package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.UserProfile
import com.example.data.level.*
import com.example.ui.components.CompactLevelBadge
import com.example.ui.components.CompactStreamingLevelBadge
import com.example.ui.components.CompactVipTierBadge
import java.text.NumberFormat
import java.util.Locale

private fun formatCoins(v: Long): String = NumberFormat.getNumberInstance(Locale.US).format(v)

/**
 * Full 100-Level Progression & Compact Badge Gallery Screen.
 * Shows sender's verified gifting progress, compact level badge, remaining coins to next level,
 * separate Host Level (1–50) & Agency Rank (D..Royal) badges if applicable, and all 100 unique level badges.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LevelGalleryScreen(
    profile: UserProfile?,
    levelConfig: LevelConfig,
    myHostRecord: HostRecord?,
    myAgentProfile: AgentProfile?,
    onBack: () -> Unit
) {
    val totalGifted = profile?.totalGiftedCoins ?: 0L
    val snapshot = remember(totalGifted, levelConfig.thresholds) {
        LevelProgressionEngine.calculateProgress(totalGifted, levelConfig.thresholds)
    }
    val streamingSnapshot = remember(profile?.streamingXp) {
        StreamingLevelEngine.calculateProgress(profile?.streamingXp ?: 0L)
    }
    var activeLevelTab by remember { mutableIntStateOf(0) } // 0 = User Level 1–100, 1 = Streaming Level 1–25
    var selectedTier by remember { mutableStateOf<LevelBadgeTier?>(null) }
    val allLevels = remember(selectedTier) {
        val base = (1..100).toList()
        val filter = selectedTier
        if (filter == null) base else base.filter { it in filter.minLevel..filter.maxLevel }
    }

    val hostRank = remember(myHostRecord) {
        myHostRecord?.let {
            HostAndAgencyRankingEngine.computeHostLevel(
                totalPointsEarned = it.totalPointsEarned.toLong(),
                liveSessions = it.liveSessions,
                workingHours = it.workingHours
            )
        }
    }
    val agencyRank = remember(myAgentProfile) {
        myAgentProfile?.takeIf { it.status == "approved" }?.let {
            HostAndAgencyRankingEngine.computeAgencyRank(
                activeHostsCount = it.hostCount,
                accumulatedEarnings = it.accumulatedEarnings.toLong()
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("User Level 1–100", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(
                            "Free gifting progression • Config v${levelConfig.version}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("level_gallery_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = activeLevelTab) {
                Tab(
                    selected = activeLevelTab == 0,
                    onClick = { activeLevelTab = 0 },
                    text = { Text("User Level (1–100)", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                    modifier = Modifier.testTag("level_tab_user")
                )
                Tab(
                    selected = activeLevelTab == 1,
                    onClick = { activeLevelTab = 1 },
                    text = { Text("Streaming Level (1–25)", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                    modifier = Modifier.testTag("level_tab_streaming")
                )
            }

            if (activeLevelTab == 1) {
                // Separate Streaming Level 1–25 Hero Card & 25-Badge Grid
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF101929),
                    border = BorderStroke(1.dp, Color(streamingSnapshot.tier.borderHex).copy(alpha = 0.8f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(streamingSnapshot.tier.primaryHex).copy(alpha = 0.3f),
                                        Color(0xFF101929),
                                        Color(streamingSnapshot.tier.secondaryHex).copy(alpha = 0.25f)
                                    )
                                )
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "${streamingSnapshot.tier.displayName} • Level ${streamingSnapshot.level}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                                Text(
                                    text = "Verified Streaming XP: ${formatCoins(streamingSnapshot.streamingXp)} XP",
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 12.sp
                                )
                            }
                            CompactStreamingLevelBadge(streamingLevel = streamingSnapshot.level)
                        }

                        LinearProgressIndicator(
                            progress = { streamingSnapshot.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = Color(streamingSnapshot.tier.secondaryHex),
                            trackColor = Color.White.copy(alpha = 0.14f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Valid Live Time: ${profile?.validStreamingMinutes ?: 0}m • ${profile?.monthlyValidSessions ?: 0} sessions",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                            Text(
                                text = if (streamingSnapshot.isMaxLevel) {
                                    "MAX SLv.25"
                                } else {
                                    "${formatCoins(streamingSnapshot.remainingXpToNext)} XP to SLv.${streamingSnapshot.level + 1}"
                                },
                                color = Color(0xFF7DD3FC),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 106.dp),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items((1..MAX_STREAMING_LEVEL).toList(), key = { "slv_$it" }) { sLvl ->
                        val unlocked = sLvl <= streamingSnapshot.level
                        val reqXp = StreamingLevelEngine.thresholdForLevel(sLvl)
                        val sTier = StreamingLevelEngine.tierForLevel(sLvl)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (unlocked) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (sLvl == streamingSnapshot.level) 2.dp else 1.dp,
                                color = if (unlocked) Color(sTier.secondaryHex).copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CompactStreamingLevelBadge(streamingLevel = sLvl)
                                Text(
                                    text = sTier.displayName,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatCoins(reqXp)} XP",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                return@Column
            }

            // Current Level Hero Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF141628),
                border = BorderStroke(1.dp, Color(snapshot.tier.borderHex).copy(alpha = 0.7f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color(snapshot.tier.primaryHex).copy(alpha = 0.28f),
                                    Color(0xFF141628),
                                    Color(snapshot.tier.secondaryHex).copy(alpha = 0.22f)
                                )
                            )
                        )
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = LevelProgressionEngine.badgeTitleForLevel(snapshot.level),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = "Total Verified Gifting: ${formatCoins(snapshot.totalGiftedCoins)} coins",
                                color = Color(0xFFCBD5E1),
                                fontSize = 12.sp
                            )
                        }
                        CompactLevelBadge(
                            level = snapshot.level,
                            customArtworkUrl = levelConfig.customBadgeUrls[snapshot.level.toString()]
                        )
                    }

                    LinearProgressIndicator(
                        progress = { snapshot.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Color(snapshot.tier.secondaryHex),
                        trackColor = Color.White.copy(alpha = 0.14f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Lv.${snapshot.level} (${formatCoins(snapshot.currentLevelThreshold)})",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                        Text(
                            text = if (snapshot.isMaxLevel) {
                                "MAX LEVEL 100 ACHIEVED"
                            } else {
                                "${formatCoins(snapshot.remainingCoinsToNext)} coins to Lv.${snapshot.level + 1}"
                            },
                            color = Color(0xFFFDE68A),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        )
                    }

                    // Separate Host Level & Agency Ranking Strip (strictly independent from User Level)
                    if (hostRank != null || agencyRank != null) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            hostRank?.let { hr ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF1E293B),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("Host Level (Separate)", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                        Text(
                                            "Host Lv.${hr.hostLevel} • ${hr.title}",
                                            color = Color(0xFF38BDF8),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            agencyRank?.let { ar ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF1E293B),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Text("Agency Rank (Separate)", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                        Text(
                                            "Rank ${ar.tier} • ${ar.displayName}",
                                            color = Color(0xFFFBBF24),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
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

            // Tier Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedTier == null,
                        onClick = { selectedTier = null },
                        label = { Text("All 1–100", fontSize = 12.sp) }
                    )
                }
                items(LevelBadgeTier.entries) { tier ->
                    FilterChip(
                        selected = selectedTier == tier,
                        onClick = { selectedTier = if (selectedTier == tier) null else tier },
                        label = {
                            Text(
                                "${tier.minLevel}–${tier.maxLevel} ${tier.displayName}",
                                fontSize = 11.sp
                            )
                        }
                    )
                }
            }

            // 100-Level Compact Badge Grid
            val thresholds = LevelProgressionEngine.safeThresholds(levelConfig.thresholds)
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 106.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(allLevels, key = { it }) { lvl ->
                    val unlocked = lvl <= snapshot.level
                    val isCurrent = lvl == snapshot.level
                    val reqCoins = thresholds.getOrElse(lvl - 1) { 0L }
                    val tier = LevelProgressionEngine.badgeTierForLevel(lvl)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isCurrent) {
                            Color(tier.primaryHex).copy(alpha = 0.22f)
                        } else if (unlocked) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            width = if (isCurrent) 1.5.dp else 1.dp,
                            color = if (isCurrent) Color(tier.borderHex)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (unlocked) 0.7f else 0.35f)
                        ),
                        modifier = Modifier.testTag("level_grid_card_$lvl")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CompactLevelBadge(
                                level = lvl,
                                customArtworkUrl = levelConfig.customBadgeUrls[lvl.toString()]
                            )
                            Text(
                                text = LevelProgressionEngine.badgeTitleForLevel(lvl),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatCoins(reqCoins)} coins",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = if (unlocked) Icons.Default.CheckCircle else Icons.Default.Lock,
                                    contentDescription = if (unlocked) "Unlocked" else "Locked",
                                    tint = if (isCurrent) Color(0xFFF59E0B) else if (unlocked) Color(0xFF10B981) else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = if (isCurrent) "Current" else if (unlocked) "Unlocked" else "Locked",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isCurrent) Color(0xFFF59E0B) else if (unlocked) Color(0xFF10B981) else MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Separate Paid VIP 1–10 Membership Center.
 * Completely independent from free User Level 1–100 progression.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VipMembershipCenterScreen(
    profile: UserProfile?,
    vipConfig: VipConfig,
    membership: VipMembership?,
    vipHistory: List<VipHistoryRecord>,
    onPurchaseOrRenew: (VipTierConfig) -> Unit,
    onBack: () -> Unit
) {
    val now = remember { System.currentTimeMillis() }
    val activeTier = VipEngine.effectiveVipTier(membership, now)
    val daysLeft = VipEngine.remainingDays(membership, now)
    val coinsBalance = profile?.coinsBalance ?: 0
    var pendingPurchase by remember { mutableStateOf<VipTierConfig?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("VIP Membership 1–10", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(
                            "Paid privilege membership • Separate from free Level 1–100",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("vip_center_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Active VIP Summary Card
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF1C140A),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xFF2D1B06), Color(0xFF14111D), Color(0xFF3A2408))
                                )
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = "VIP",
                                    tint = Color(0xFFFBBF24)
                                )
                                Text(
                                    text = if (activeTier > 0) "Active: VIP $activeTier" else "No Active VIP Plan",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                            }
                            if (activeTier > 0) {
                                CompactVipTierBadge(vipTier = activeTier, active = true)
                            }
                        }
                        Text(
                            text = if (activeTier > 0) {
                                "$daysLeft day(s) remaining • Wallet: ${formatCoins(coinsBalance.toLong())} coins"
                            } else {
                                "Choose any VIP 1–10 plan below • Wallet: ${formatCoins(coinsBalance.toLong())} coins"
                            },
                            color = Color(0xFFFDE68A),
                            fontSize = 12.sp
                        )
                        Text(
                            text = "Note: Paid VIP unlocks exclusive room/profile perks and never alters your free gifting Level (Lv.${profile?.userLevel ?: 1}).",
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // All 10 Paid VIP Plans
            items(vipConfig.tiers.sortedBy { it.tier }, key = { it.tier }) { tier ->
                val isCurrent = activeTier == tier.tier
                val accent = Color(tier.accentHex)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                        if (isCurrent) 1.5.dp else 1.dp,
                        if (isCurrent) Color(0xFFF59E0B) else accent.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vip_tier_card_${tier.tier}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CompactVipTierBadge(vipTier = tier.tier, active = tier.enabled)
                                Column {
                                    Text(tier.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(
                                        "${tier.durationDays} days validity",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = "${formatCoins(tier.priceCoins.toLong())} Coins",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = Color(0xFFF59E0B)
                            )
                        }

                        tier.benefits.forEach { perk ->
                            Text(
                                text = "• $perk",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = { pendingPurchase = tier },
                            enabled = tier.enabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .testTag("vip_buy_button_${tier.tier}"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = when {
                                    !tier.enabled -> "Currently Unavailable"
                                    isCurrent -> "Renew ${tier.badgeTitle} (+${tier.durationDays}d)"
                                    else -> "Activate ${tier.badgeTitle}"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // VIP History Section
            if (vipHistory.isNotEmpty()) {
                item {
                    Text(
                        "VIP Activity History",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(vipHistory, key = { it.id.ifBlank { "${it.tier}_${it.expiresAtMillis}" } }) { rec ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.note.ifBlank { "VIP ${rec.tier} (${rec.action})" }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("Action: ${rec.action.uppercase()} • ${rec.durationDays}d", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (rec.coinsPaid > 0) {
                                Text("-${formatCoins(rec.coinsPaid.toLong())} Coins", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
                            }
                        }
                    }
                }
            }
        }
    }

    pendingPurchase?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingPurchase = null },
            title = { Text("Confirm ${target.name}") },
            text = {
                Text(
                    "Deduct ${formatCoins(target.priceCoins.toLong())} Coins from your wallet for ${target.durationDays} days of ${target.badgeTitle}?\n\n" +
                        "Current Coins: ${formatCoins(coinsBalance.toLong())}"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val chosen = target
                        pendingPurchase = null
                        onPurchaseOrRenew(chosen)
                    },
                    modifier = Modifier.testTag("confirm_vip_purchase_button")
                ) {
                    Text("Confirm Purchase")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPurchase = null }) { Text("Cancel") }
            }
        )
    }
}

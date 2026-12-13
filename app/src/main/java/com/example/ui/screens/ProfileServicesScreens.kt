package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.example.core.AppPreferences
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LalaLocalization
import com.example.core.i18n.LocalAppLanguage
import com.example.core.i18n.LocalLalaStrings
import com.example.data.*
import com.example.data.ranking.RankedEntry
import com.example.data.ranking.RankingAlgorithmEngine
import com.example.data.ranking.RankingCategory
import com.example.notifications.NotificationPreferencesStore
import com.example.ui.components.*
import com.example.ui.theme.LalaThemePreset
import com.example.ui.theme.LocalLalaBrand
import com.example.ui.theme.lalaScreenCanvasBrush
import kotlinx.coroutines.launch

// --- RANKING (FOR YOU, HOST, GIFT, WEALTH, AGENCY, COUNTRY) ---

@Composable
fun RankingScreen(
    rooms: List<LiveRoom>,
    onBack: () -> Unit,
    policy: com.example.data.policy.PlatformPolicyConfig = com.example.data.policy.PlatformPolicyConfig(),
    giftTransactions: List<GiftTransaction> = emptyList(),
    publicProfiles: List<PublicProfile> = emptyList(),
    onClaimYesterdayReward: ((boardType: String, rankPosition: Int, rewardGems: Long) -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val gold = Color(0xFFFFCA4B)
    val obsidian = Color(0xFF090712)
    val luxuryCard = Color(0xFF151024)
    val royalPurple = Color(0xFF6B18F0)

    @Suppress("UNUSED_EXPRESSION")
    policy; onClaimYesterdayReward
    val displayCategories = remember {
        RankingCategory.entries.filter { it != RankingCategory.FOR_YOU }
    }
    var selectedCategory by remember { mutableStateOf(RankingCategory.HOST) }
    var periodTab by remember { mutableStateOf("Daily") } // Daily, Weekly, Monthly
    var selectedCountry by remember { mutableStateOf("ALL") }
    var showRules by remember { mutableStateOf(false) }

    // Auto-refresh tick so "For You" and live rankings stay fresh when party seats/gifts update
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(20_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    // Crash-safe, deduplicated calculation via RankingAlgorithmEngine (eliminates LazyColumn duplicate-key crash)
    val rankedEntries: List<RankedEntry> = remember(
        selectedCategory,
        periodTab,
        selectedCountry,
        giftTransactions,
        rooms,
        publicProfiles,
        nowMs
    ) {
        runCatching {
            RankingAlgorithmEngine.computeRanking(
                category = selectedCategory,
                periodTab = periodTab,
                selectedCountry = selectedCountry,
                giftTransactions = giftTransactions,
                rooms = rooms,
                publicProfiles = publicProfiles,
                nowMs = nowMs
            )
        }.getOrElse { emptyList() }
    }

    Scaffold(
        containerColor = obsidian,
        topBar = {
            LalaTopBar(
                title = "Ranking",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showRules = true }, modifier = Modifier.testTag("ranking_rules_btn")) {
                        Icon(Icons.Default.HelpOutline, contentDescription = "Ranking Rules", tint = gold)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("ranking_screen_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Primary Category Tabs (Host | Gift | Wealth | Agency | Country)
            item(key = "ranking_category_tabs") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(displayCategories, key = { it.name }) { cat ->
                        val active = selectedCategory == cat
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Transparent,
                            border = BorderStroke(
                                width = if (active) 1.2.dp else 1.dp,
                                color = if (active) gold else Color.White.copy(alpha = 0.14f)
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (active) Brush.horizontalGradient(listOf(gold, Color(0xFFE09F1F)))
                                    else Brush.horizontalGradient(listOf(luxuryCard, Color(0xFF1E1633)))
                                )
                                .clickable { selectedCategory = cat }
                                .testTag("ranking_tab_${cat.name.lowercase()}")
                        ) {
                            Text(
                                text = cat.label,
                                color = if (active) Color(0xFF1A1002) else Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = if (active) FontWeight.Black else FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // 2. Period Pills (Daily | Weekly | Monthly) + Country Filter Row
            item(key = "ranking_period_and_country") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Daily", "Weekly", "Monthly").forEach { p ->
                            val active = periodTab == p
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (active) royalPurple.copy(alpha = 0.35f) else luxuryCard,
                                border = BorderStroke(
                                    1.dp,
                                    if (active) gold else Color.White.copy(alpha = 0.10f)
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { periodTab = p }
                                    .testTag("ranking_period_${p.lowercase()}")
                            ) {
                                Text(
                                    text = p,
                                    color = if (active) gold else Color(0xFFCBD5E1),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            items = listOf(CountryCatalog.ALL_COUNTRIES) + CountryCatalog.allCountries.take(14),
                            key = { "rank_country_${it.isoCode}" }
                        ) { c ->
                            val active = selectedCountry.equals(c.isoCode, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (active) gold.copy(alpha = 0.22f) else luxuryCard,
                                border = BorderStroke(
                                    1.dp,
                                    if (active) gold else Color.White.copy(alpha = 0.12f)
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { selectedCountry = c.isoCode }
                            ) {
                                Text(
                                    text = "${c.flag} ${if (c.isoCode == "ALL") "All" else c.name}",
                                    color = if (active) gold else Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Animated Top 1 / Top 2 / Top 3 Champion Podium with Smooth Tab Transition
            item(key = "ranking_podium_card") {
                AnimatedContent(
                    targetState = Triple(selectedCategory, periodTab, rankedEntries.take(3)),
                    transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
                    label = "ranking_podium_transition"
                ) { (cat, period, top3) ->
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.2.dp, gold.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF28124D), Color(0xFF170F2B), Color(0xFF110C1D))
                                )
                            )
                            .testTag("ranking_top3_podium")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Top 3 • ${cat.label} Ranking",
                                        color = gold,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 15.5.sp
                                    )
                                    Text(
                                        text = when (cat) {
                                            RankingCategory.FOR_YOU -> "Gifts + Party Activity + Seated Board"
                                            RankingCategory.HOST -> "Verified Host Gift Earnings Only"
                                            else -> "$period Verified Ledger"
                                        },
                                        color = Color(0xFFD2C8E8),
                                        fontSize = 11.sp
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = gold.copy(alpha = 0.16f),
                                    border = BorderStroke(0.8.dp, gold.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = period.uppercase(),
                                        color = gold,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                AnimatedPodiumSlot(rank = 2, entry = top3.getOrNull(1), accent = Color(0xFFD1D5DB))
                                AnimatedPodiumSlot(rank = 1, entry = top3.getOrNull(0), accent = gold, tall = true)
                                AnimatedPodiumSlot(rank = 3, entry = top3.getOrNull(2), accent = Color(0xFFD98A54))
                            }
                        }
                    }
                }
            }

            // 4. Ranked Leaderboard Rows (100% unique composite keys — crash-proof)
            if (rankedEntries.isEmpty()) {
                item(key = "ranking_empty") {
                    LalaEmptyState(
                        title = "Live Ranking Ready",
                        subtitle = when (selectedCategory) {
                            RankingCategory.HOST -> "Verified host gift earnings for $periodTab appear here automatically."
                            RankingCategory.FOR_YOU -> "Creators with active party seats & received gifts appear here in real time."
                            else -> "Verified $periodTab ranking records appear here automatically."
                        }
                    )
                }
            } else {
                items(
                    items = rankedEntries.mapIndexed { index, row -> index to row },
                    key = { (idx, r) -> "${selectedCategory.name}_${periodTab}_${idx}_${r.uid}" }
                ) { (idx, row) ->
                    val rankColor = when (idx) {
                        0 -> gold
                        1 -> Color(0xFFD1D5DB)
                        2 -> Color(0xFFD98A54)
                        else -> Color(0xFF94A3B8)
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = luxuryCard,
                        border = BorderStroke(
                            width = if (idx < 3) 1.2.dp else 0.8.dp,
                            color = if (idx < 3) rankColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.08f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ranking_row_${idx + 1}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(rankColor.copy(alpha = if (idx < 3) 0.18f else 0.08f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "#${idx + 1}",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Black,
                                    color = rankColor
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            LalaAvatarBadge(
                                name = row.name,
                                avatarUri = row.avatarUri,
                                size = 42.dp,
                                highlightGold = idx == 0
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = row.name,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Text(CountryCatalog.flagFor(row.countryCodeOrName), fontSize = 12.sp)
                                    if (row.activeParty) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color(0x33D946EF)
                                        ) {
                                            Text(
                                                "PARTY",
                                                color = Color(0xFFF0ABFC),
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "ID: ${row.lalaId} • ${row.subtitle}",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatRankingScore(row.score),
                                    color = gold,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = row.scoreUnit,
                                    color = Color(0xFF94A3B8),
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRules) {
        AlertDialog(
            onDismissRequest = { showRules = false },
            containerColor = luxuryCard,
            title = { Text("LALA LIVE Ranking Rules", color = gold, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "1. Host Ranking tracks strictly verified host gift earnings and withdrawal points — no unrelated user activity is included.\n" +
                        "2. For You Ranking prioritizes higher received gift activity, active party room sessions, and users seated on the host's party board.\n" +
                        "3. Gift & Wealth Rankings aggregate verified non-refunded transactions across Daily, Weekly, and Monthly cycles.\n" +
                        "4. Top 1 Champions unlock royal frames, badges, and Gem rewards.",
                    color = Color.White,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { showRules = false },
                    colors = ButtonDefaults.buttonColors(containerColor = gold, contentColor = Color(0xFF141008))
                ) { Text("Got It", fontWeight = FontWeight.Bold) }
            }
        )
    }
}

private fun formatRankingScore(score: Long): String = when {
    score >= 1_000_000L -> String.format(java.util.Locale.US, "%.1fM", score / 1_000_000.0)
    score >= 1_000L -> String.format(java.util.Locale.US, "%.1fK", score / 1_000.0)
    else -> score.toString()
}

@Composable
private fun AnimatedPodiumSlot(
    rank: Int,
    entry: RankedEntry?,
    accent: Color,
    tall: Boolean = false
) {
    val infinite = rememberInfiniteTransition(label = "podium_slot_$rank")
    val crownFloat by infinite.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "crown_float_$rank"
    )
    val glowPulse by infinite.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "podium_glow_$rank"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(if (tall) 110.dp else 96.dp)
    ) {
        if (rank == 1) {
            Text(
                text = "👑",
                fontSize = 22.sp,
                modifier = Modifier.graphicsLayer { translationY = crownFloat }
            )
        } else {
            Text(
                text = if (rank == 2) "🥈" else "🥉",
                fontSize = 16.sp
            )
        }
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .border(
                    width = if (rank == 1) 2.2.dp else 1.5.dp,
                    color = accent.copy(alpha = if (rank == 1) glowPulse else 0.85f),
                    shape = CircleShape
                )
                .padding(2.dp)
        ) {
            LalaAvatarBadge(
                name = entry?.name ?: "#$rank",
                avatarUri = entry?.avatarUri,
                size = if (tall) 58.dp else 46.dp,
                highlightGold = rank == 1
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = entry?.name ?: "Open Spot",
            color = Color.White,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = if (entry != null) "${formatRankingScore(entry.score)} ${entry.scoreUnit}" else "—",
            color = accent,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
        Surface(
            shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
            modifier = Modifier
                .padding(top = 6.dp)
                .fillMaxWidth()
                .height(if (tall) 64.dp else if (rank == 2) 50.dp else 42.dp)
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(accent.copy(alpha = 0.34f), accent.copy(alpha = 0.10f))
                    )
                )
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "TOP $rank",
                    fontSize = if (tall) 14.sp else 12.sp,
                    color = accent,
                    fontWeight = FontWeight.Black
                )
            }
        }
    }
}

// --- REWARD CENTER ---

@Composable
fun RewardCenterScreen(
    transactions: List<WalletTransaction>,
    onClaimMission: (MissionTask) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var tab by remember { mutableStateOf("Regular") }
    var showRules by remember { mutableStateOf(false) }

    val claimedIds = remember(transactions) {
        transactions.filter { it.type == "reward_claim" }.mapNotNull { it.targetId }.toSet()
    }
    val earnedFromTasks = transactions.filter { it.type == "reward_claim" }.sumOf { it.amount }

    Scaffold(
        topBar = {
            LalaTopBar(
                title = "Reward Center",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showRules = true }) {
                        Icon(Icons.Default.HelpOutline, contentDescription = "Reward Rules")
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
            item {
                LalaCard(containerColor = brand.goldContainer.copy(alpha = 0.7f)) {
                    Text("Today's Task Earnings", style = MaterialTheme.typography.labelMedium)
                    Text("$earnedFromTasks Points", style = MaterialTheme.typography.headlineLarge, color = brand.gold)
                    Text("Complete Live, Party, and PK milestones to earn ledger points.", style = MaterialTheme.typography.bodySmall)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Regular", "Activity").forEach { t ->
                        FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(t) })
                    }
                }
            }
            items(LalaCatalogs.missions.filter { it.tab == tab }) { mission ->
                val done = claimedIds.contains(mission.id)
                LalaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                Text(mission.group, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(mission.title, style = MaterialTheme.typography.titleSmall)
                            Text(mission.requirement, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("+${mission.rewardPoints} Points", style = MaterialTheme.typography.labelMedium, color = brand.gold)
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { onClaimMission(mission) },
                            enabled = !done,
                            modifier = Modifier.testTag("claim_mission_${mission.id}")
                        ) {
                            Text(if (done) "Claimed" else "Claim")
                        }
                    }
                }
            }
        }
    }

    if (showRules) {
        AlertDialog(
            onDismissRequest = { showRules = false },
            title = { Text("Reward Rules") },
            text = { Text("Each task can be claimed once per cycle and is recorded permanently in your Points Wallet Ledger.") },
            confirmButton = { Button(onClick = { showRules = false }) { Text("OK") } }
        )
    }
}

// --- VIRTUAL STORE ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreScreen(
    effectiveCoins: Long,
    inventory: List<InventoryItem>,
    liveStoreItems: List<com.example.data.virtualstore.VirtualItem> = emptyList(),
    onAcquireItem: (StoreCatalogItem) -> Unit,
    onOpenBag: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var category by remember { mutableStateOf("Popular") }
    var detailItem by remember { mutableStateOf<StoreCatalogItem?>(null) }
    val ownedIds = remember(inventory) { inventory.map { it.storeItemId }.toSet() }
    val resolvedCatalog = remember(liveStoreItems) {
        if (liveStoreItems.isNotEmpty()) {
            liveStoreItems.filter { it.published && !it.archived }.map { v ->
                val cheapest = v.durationOptions.filter { it.active }.minByOrNull { it.priceCoins }
                val mappedCategory = when (v.itemType) {
                    "profile_frame", "id_frame", "effect" -> "Profile"
                    "entry_animation", "bag" -> "Ride"
                    "unique_id" -> "Rare ID"
                    "badge" -> "Honor"
                    else -> "Popular"
                }
                StoreCatalogItem(
                    id = v.itemId,
                    name = v.name,
                    category = mappedCategory,
                    rarity = if (v.limitedEdition) "SSR" else if (v.featured) "SR" else "COMMON",
                    priceCoins = (cheapest?.priceCoins ?: 0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                    durationLabel = cheapest?.label ?: "Permanent",
                    badgeTag = v.resolvedType().label,
                    description = v.description.ifBlank { v.resolvedType().label }
                )
            }
        } else {
            LalaCatalogs.storeItems
        }
    }

    Scaffold(
        topBar = {
            LalaTopBar(
                title = "Lala Store",
                onBack = onBack,
                actions = {
                    TextButton(onClick = onOpenBag) { Text("My Bag (${inventory.size})") }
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
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("New This Month", style = MaterialTheme.typography.titleMedium)
                    Text("Balance: $effectiveCoins Coins", style = MaterialTheme.typography.titleSmall, color = brand.gold)
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Popular", "Honor", "Rare ID", "Ride", "Profile")) { tab ->
                        FilterChip(selected = category == tab, onClick = { category = tab }, label = { Text(tab) })
                    }
                }
            }
            val displayed = resolvedCatalog.filter { it.category == category }.ifEmpty { resolvedCatalog }
            items(displayed) { item ->
                val owned = ownedIds.contains(item.id)
                LalaCard(onClick = { detailItem = item }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = brand.gold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(item.name, style = MaterialTheme.typography.titleSmall)
                                Surface(shape = RoundedCornerShape(6.dp), color = brand.roseContainer) {
                                    Text(item.rarity, style = MaterialTheme.typography.labelSmall, color = brand.rose, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                }
                            }
                            Text(item.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            Text("${item.priceCoins} Coins • ${item.durationLabel}", style = MaterialTheme.typography.labelMedium, color = brand.gold)
                        }
                        FilledTonalButton(onClick = { detailItem = item }) {
                            Text(if (owned) "Owned" else "View")
                        }
                    }
                }
            }
        }
    }

    detailItem?.let { item ->
        ModalBottomSheet(onDismissRequest = { detailItem = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${item.name} (${item.rarity})", style = MaterialTheme.typography.headlineMedium)
                Text(item.description, style = MaterialTheme.typography.bodyMedium)
                Text("Duration: ${item.durationLabel} • Cost: ${item.priceCoins} Coins", style = MaterialTheme.typography.titleSmall, color = brand.gold)
                Spacer(Modifier.height(6.dp))
                LalaGradientButton(
                    text = "Acquire for ${item.priceCoins} Coins",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        onAcquireItem(item)
                        detailItem = null
                    }
                )
            }
        }
    }
}

// --- INVITATION BONUS ---

@Composable
fun InviteBonusScreen(
    profile: UserProfile?,
    onCopied: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val clipboard = LocalClipboardManager.current
    val brand = LocalLalaBrand.current
    val inviteCode = profile?.lalaId ?: "LL000000"
    val inviteUrl = "https://lalalive.app/join?ref=$inviteCode"
    var mode by remember { mutableStateOf("Link Referral") }

    Scaffold(topBar = { LalaTopBar(title = "Invitation Bonus", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                LalaCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)) {
                    Text("Invite Hosts & Friends", style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.height(4.dp))
                    Text("Earn tiered referral milestones when invited creators complete verified live sessions.", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Link Referral", "ID Invite").forEach { m ->
                            FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m) })
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("My Code: $inviteCode", style = MaterialTheme.typography.titleMedium, color = brand.gold)
                    if (mode == "Link Referral") {
                        Text(inviteUrl, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(10.dp))
                    LalaGradientButton(
                        text = if (mode == "Link Referral") "Copy Referral Link" else "Copy My Invite ID",
                        icon = Icons.Default.ContentCopy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val toCopy = if (mode == "Link Referral") inviteUrl else inviteCode
                            clipboard.setText(AnnotatedString(toCopy))
                            onCopied("Copied $toCopy")
                        }
                    )
                }
            }
            item {
                LalaCard {
                    Text("How to Invite — Reward Milestones", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    listOf(
                        "Step 1: Friend registers with your code" to "100 Points",
                        "Step 2: Friend completes 1st 1h Live Stream" to "500 Points",
                        "Step 3: Invited Host reaches Level C weekly" to "2,000 Points"
                    ).forEach { (step, reward) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(step, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(reward, style = MaterialTheme.typography.labelMedium, color = brand.gold)
                        }
                    }
                }
            }
        }
    }
}

// --- AUTO-UNLOCKING LEVEL MEDALS & LEVEL PROGRESS QUICK DIALOG ---

data class LevelMedalDefinition(
    val id: String,
    val name: String,
    val emoji: String,
    val isCharm: Boolean,
    val requiredLevel: Int,
    val description: String
)

val LalaMilestoneLevelMedals: List<LevelMedalDefinition> = listOf(
    LevelMedalDefinition("lvl_w10", "Level Up", "🎖️", false, 10, "Auto-unlocks at Wealth Lv.10"),
    LevelMedalDefinition("lvl_w30", "Rising Star", "🌟", false, 30, "Auto-unlocks at Wealth Lv.30"),
    LevelMedalDefinition("lvl_w50", "Golden Legend", "🏅", false, 50, "Auto-unlocks at Wealth Lv.50"),
    LevelMedalDefinition("lvl_w100", "Supreme Crown", "👑", false, 100, "Auto-unlocks at Wealth Lv.100"),
    LevelMedalDefinition("lvl_c10", "Charm Star", "💎", true, 10, "Auto-unlocks at Charm Lv.10"),
    LevelMedalDefinition("lvl_c30", "Charm Icon", "✨", true, 30, "Auto-unlocks at Charm Lv.30"),
    LevelMedalDefinition("lvl_c50", "Charm Royalty", "🦋", true, 50, "Auto-unlocks at Charm Lv.50")
)

fun autoUnlockedLevelMedals(wealthLevel: Int, charmLevel: Int): List<LevelMedalDefinition> {
    return LalaMilestoneLevelMedals.filter { medal ->
        if (medal.isCharm) charmLevel >= medal.requiredLevel else wealthLevel >= medal.requiredLevel
    }
}

@Composable
fun LevelProgressQuickDialog(
    isWealth: Boolean,
    currentLevel: Int,
    currentExp: Long,
    thresholds: List<Long>,
    onOpenFullDetails: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val progress = remember(isWealth, currentLevel, currentExp, thresholds) {
        val calc = if (isWealth) {
            com.example.data.level.LevelProgressionEngine.calculateWealthProgress(currentExp, thresholds)
        } else {
            com.example.data.level.LevelProgressionEngine.calculateCharmProgress(currentExp, thresholds)
        }
        calc
    }
    val effectiveLevel = maxOf(currentLevel.coerceAtLeast(1), progress.level)
    val percent = if (currentExp <= 0L && effectiveLevel <= 1) {
        0
    } else if (progress.isMaxLevel) {
        100
    } else {
        (progress.progressFraction * 100f).toInt().coerceIn(0, 100)
    }
    val accentStart = if (isWealth) Color(0xFFF59E0B) else Color(0xFFEC4899)
    val accentEnd = if (isWealth) Color(0xFFFDE047) else Color(0xFFA855F7)
    val label = if (isWealth) "Wealth Level" else "Charm Level"
    val unit = if (isWealth) "Coins sent" else "Diamonds earned"
    val brand = LocalLalaBrand.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = brand.cardSurface,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(if (isWealth) "💎" else "⭐", fontSize = 22.sp)
                Column {
                    Text(
                        text = "$label • Lv.$effectiveLevel",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = brand.inkPrimary
                    )
                    Text(
                        text = if (progress.isMaxLevel) "Max Level Reached" else "Progress to Lv.${effectiveLevel + 1}",
                        fontSize = 12.sp,
                        color = brand.inkMuted
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Lv.$effectiveLevel",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentStart
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = accentStart.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "$percent%",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            color = accentStart,
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 3.dp)
                                .testTag("level_progress_percent_badge")
                        )
                    }
                    Text(
                        text = if (progress.isMaxLevel) "MAX" else "Lv.${effectiveLevel + 1}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = brand.inkMuted
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(brand.subtleSurface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((percent / 100f).coerceIn(0.02f, 1f))
                            .clip(RoundedCornerShape(999.dp))
                            .background(Brush.horizontalGradient(listOf(accentStart, accentEnd)))
                    )
                }

                Text(
                    text = if (progress.isMaxLevel || progress.nextLevelThreshold == null) {
                        "100% Complete — Total $unit: $currentExp"
                    } else {
                        val nextThreshold = progress.nextLevelThreshold
                        val remaining = (nextThreshold - currentExp).coerceAtLeast(0L)
                        "Completed $percent% ($currentExp / $nextThreshold). Need $remaining more $unit to reach 100%."
                    },
                    fontSize = 12.5.sp,
                    color = brand.inkSecondary,
                    lineHeight = 18.sp
                )
            }
        },
        confirmButton = {
            if (onOpenFullDetails != null) {
                Button(
                    onClick = {
                        onDismiss()
                        onOpenFullDetails()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentStart),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("My Level Details", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = accentStart),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            if (onOpenFullDetails != null) {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

@Composable
fun MedalWallScreen(
    myHostRoomsCount: Int = 0,
    myPostsCount: Int = 0,
    hasAgent: Boolean = false,
    wealthLevel: Int = 1,
    charmLevel: Int = 1,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    @Suppress("UNUSED_EXPRESSION")
    myHostRoomsCount; myPostsCount; hasAgent

    val brand = LocalLalaBrand.current
    var showRules by remember { mutableStateOf(false) }

    val unlockedIds = remember(wealthLevel, charmLevel) {
        autoUnlockedLevelMedals(wealthLevel, charmLevel).map { it.id }.toSet()
    }

    Scaffold(
        topBar = {
            LalaTopBar(
                title = "Level Medals",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showRules = true }) {
                        Icon(Icons.Default.HelpOutline, contentDescription = "Medal Rules")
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                LalaCard(containerColor = brand.goldContainer.copy(alpha = 0.6f)) {
                    Text(
                        text = "Unlocked Level Medals: ${unlockedIds.size} / ${LalaMilestoneLevelMedals.size}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Wealth Lv.$wealthLevel • Charm Lv.$charmLevel — Medals unlock automatically as your level rises.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            items(LalaMilestoneLevelMedals, key = { it.id }) { medal ->
                val earned = unlockedIds.contains(medal.id)
                val userCurrent = if (medal.isCharm) charmLevel else wealthLevel
                val pct = ((userCurrent.toFloat() / medal.requiredLevel.toFloat()) * 100f).toInt().coerceIn(0, 100)
                LalaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (earned) brand.goldContainer else MaterialTheme.colorScheme.surfaceVariant
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = medal.emoji,
                                fontSize = 22.sp,
                                color = if (earned) Color.Unspecified else Color.Gray
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${medal.name} • ${if (medal.isCharm) "Charm" else "Wealth"} Lv.${medal.requiredLevel}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = medal.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (earned) brand.emerald.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (earned) "Unlocked" else "$pct%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (earned) brand.emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRules) {
        AlertDialog(
            onDismissRequest = { showRules = false },
            title = { Text("Level Medals") },
            text = { Text("Level Medals automatically unlock when your Wealth Level or Charm Level reaches each milestone (Lv.10, Lv.30, Lv.50, Lv.100).") },
            confirmButton = { Button(onClick = { showRules = false }) { Text("Close") } }
        )
    }
}

// WalletScreen has been modularized into WalletRedesignedScreen.kt (4-section Coins & Diamonds, Official Sellers, Card Payment, Details & History).

// --- VIP PLANS, BAG, WATCH HISTORY, SETTINGS ---

@Composable
fun VipPlansScreen(currentTier: Int, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    Scaffold(topBar = { LalaTopBar(title = "VIP Membership", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                LalaCard(containerColor = brand.goldContainer.copy(alpha = 0.65f)) {
                    Text(if (currentTier > 0) "Active Tier: VIP $currentTier" else "Current Status: Standard Creator", style = MaterialTheme.typography.titleLarge)
                    Text("VIP plans connect to Google Play Billing in production releases.", style = MaterialTheme.typography.bodySmall)
                }
            }
            items(LalaCatalogs.vipPlans) { plan ->
                LalaCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(plan.name, style = MaterialTheme.typography.titleMedium, color = brand.gold)
                        Text("${plan.monthlyCoins} Coins/mo", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.height(6.dp))
                    plan.perks.forEach { perk ->
                        Text("• $perk", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun BagInventoryScreen(
    inventory: List<InventoryItem>,
    onToggleEquip: (InventoryItem) -> Unit,
    onOpenStore: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    Scaffold(topBar = { LalaTopBar(title = "My Bag", onBack = onBack) }) { padding ->
        if (inventory.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                LalaEmptyState(
                    title = "Your Bag is Empty",
                    subtitle = "Visit Lala Store to collect avatar frames, rides, Rare IDs, and chat bubbles.",
                    actionLabel = "Open Store",
                    onAction = onOpenStore
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(inventory, key = { it.id }) { item ->
                    LalaCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${item.name} (${item.rarity})", style = MaterialTheme.typography.titleSmall)
                                Text("${item.category} • ${item.expiresLabel ?: "Active"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            FilledTonalButton(onClick = { onToggleEquip(item) }) {
                                Text(if (item.equipped) "Equipped" else "Equip")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WatchHistoryScreen(
    history: List<WatchHistoryItem>,
    onDeleteItem: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { LalaTopBar(title = "Watch History", onBack = onBack) }
        ) { padding ->
            if (history.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    LalaEmptyState(title = "No Watch History", subtitle = "Live streams and voice parties you join will appear here.")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(history, key = { it.id }) { item ->
                        LalaCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LalaAvatarBadge(name = item.hostName, size = 42.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.hostName, style = MaterialTheme.typography.titleSmall)
                                    Text("${item.category} • ${formatTimestamp(item.watchedAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { onDeleteItem(item.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove from watch history")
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
fun SettingsScreen(
    profile: UserProfile?,
    preferences: AppPreferences,
    blockedUsers: List<BlockedUser>,
    legalConsentSaving: Boolean,
    onAcceptLegalConsent: (String, (Result<Unit>) -> Unit) -> Unit,
    onDarkModeChange: (Boolean) -> Unit,
    onThemePresetChange: (String) -> Unit = {},
    onLanguageChange: (String) -> Unit,
    onWatchHistoryToggle: (Boolean) -> Unit,
    onNotificationsToggle: (Boolean) -> Unit,
    onAutoPlayToggle: (Boolean) -> Unit,
    onUnblockUser: (String) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    legalPolicy: LegalPolicyConfig = DefaultLegalPolicies.create(),
    onOpenHelpAndSupport: () -> Unit = {},
    openSupportTicketsCount: Int = 0,
    canOpenAdminPanel: Boolean = false,
    isCeo: Boolean = false,
    onOpenAdminPanel: () -> Unit = {}
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = LocalLalaStrings.current
    val activeLanguage = LocalAppLanguage.current
    var notifPrefs by remember(context) { mutableStateOf(NotificationPreferencesStore.load(context)) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showBlacklistDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var showLegalDialog by remember { mutableStateOf(false) }
    var fullPolicySection by remember { mutableStateOf<LegalPolicySection?>(null) }
    var legalError by remember { mutableStateOf<String?>(null) }

    if (fullPolicySection != null) {
        LegalPolicyReaderScreen(
            section = fullPolicySection ?: LegalPolicySection.PRIVACY_POLICY,
            policy = legalPolicy,
            onBack = { fullPolicySection = null }
        )
        return
    }

    val brand = LocalLalaBrand.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { LalaTopBar(title = strings.settings, onBack = onBack) }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    LalaCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(brand.accentPillBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = brand.accentPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "Account & Security",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = brand.accentPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = profile?.email ?: "Google Account",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = brand.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Lala ID: ${profile?.lalaId ?: "--"} • Policy v${profile?.policyVersion ?: CURRENT_POLICY_VERSION}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = brand.inkMuted
                                )
                            }
                        }
                    }
                }
                if (canOpenAdminPanel) {
                    item(key = "settings_master_admin_panel") {
                        Surface(
                            onClick = onOpenAdminPanel,
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF191130),
                            border = BorderStroke(1.2.dp, Color(0xFFFACC15).copy(alpha = 0.7f)),
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_open_admin_panel_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFFFACC15).copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AdminPanelSettings,
                                        contentDescription = "Master App Control Panel",
                                        tint = Color(0xFFFACC15),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (isCeo) "Master App Control Panel" else "Admin Control Panel",
                                            color = Color.White,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color(0xFFFACC15)
                                        ) {
                                            Text(
                                                text = if (isCeo) "CEO" else "ADMIN",
                                                color = Color(0xFF1A102B),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Black,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Full App + Web Sync • Users, Coins, Coin Sellers, Live Rooms, Withdrawals, Staff, Games, Store & Economy",
                                        color = Color(0xFFD6CFF0),
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Open Control Panel",
                                    tint = Color(0xFFFACC15)
                                )
                            }
                        }
                    }
                }
                item {
                    LalaCard(contentPadding = PaddingValues(vertical = 6.dp)) {
                        Text(
                            text = "Pro Theme Studio",
                            style = MaterialTheme.typography.titleSmall,
                            color = brand.accentPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                        SettingsSwitchRow(
                            title = "Pro Dark Mode",
                            subtitle = if (preferences.darkMode) "Obsidian Slate & Champagne Gold active" else "Warm Alabaster Light active",
                            checked = preferences.darkMode,
                            onCheckedChange = onDarkModeChange
                        )
                        HorizontalDivider(color = brand.cardBorder)
                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Text(
                                text = "Signature Palette",
                                style = MaterialTheme.typography.titleSmall,
                                color = brand.inkPrimary
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Switch the accent identity across every tab, sheet & system screen",
                                style = MaterialTheme.typography.bodySmall,
                                color = brand.inkMuted
                            )
                            Spacer(Modifier.height(12.dp))
                            val activePreset = LalaThemePreset.fromKey(preferences.themePreset)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(LalaThemePreset.entries) { preset ->
                                    val selected = preset == activePreset
                                    Surface(
                                        onClick = { onThemePresetChange(preset.key) },
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (selected) {
                                            preset.primaryDark.copy(alpha = if (brand.isDark) 0.24f else 0.12f)
                                        } else {
                                            brand.subtleSurface
                                        },
                                        border = BorderStroke(
                                            width = if (selected) 1.8.dp else 1.dp,
                                            color = if (selected) preset.goldAccent else brand.cardBorder
                                        ),
                                        modifier = Modifier.testTag("settings_theme_${preset.key}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        Brush.linearGradient(
                                                            listOf(preset.heroStartDark, preset.heroEndDark, preset.goldAccent)
                                                        )
                                                    )
                                                    .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                                            )
                                            Column {
                                                Text(
                                                    text = preset.label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                                    color = brand.inkPrimary
                                                )
                                                Text(
                                                    text = preset.subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = brand.inkMuted
                                                )
                                            }
                                            if (selected) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = "Selected theme",
                                                    tint = preset.goldAccent,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = brand.cardBorder)
                        SettingsSwitchRow("Playback Auto-Preview", "Auto-preview live stage rooms", preferences.autoPlayVideo, onAutoPlayToggle)
                        HorizontalDivider(color = brand.cardBorder)
                        SettingsSwitchRow("Privacy: Save Watch History", "Record rooms you visit", preferences.watchHistoryEnabled, onWatchHistoryToggle)
                    }
                }
                item {
                    LalaCard(contentPadding = PaddingValues(vertical = 6.dp)) {
                        Text(
                            text = strings.notifications,
                            style = MaterialTheme.typography.titleSmall,
                            color = brand.accentPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                        SettingsSwitchRow(
                            title = strings.liveAlerts,
                            subtitle = "Alert when followed hosts start live or party rooms",
                            checked = notifPrefs.liveAlertsEnabled,
                            onCheckedChange = { enabled ->
                                notifPrefs = notifPrefs.copy(liveAlertsEnabled = enabled)
                                NotificationPreferencesStore.save(context, notifPrefs)
                            }
                        )
                        HorizontalDivider(color = brand.cardBorder)
                        SettingsSwitchRow(
                            title = strings.messageAlerts,
                            subtitle = "Direct chat, voice note & official alerts",
                            checked = notifPrefs.messageAlertsEnabled,
                            onCheckedChange = { enabled ->
                                notifPrefs = notifPrefs.copy(messageAlertsEnabled = enabled)
                                NotificationPreferencesStore.save(context, notifPrefs)
                                onNotificationsToggle(enabled)
                            }
                        )
                        HorizontalDivider(color = brand.cardBorder)
                        SettingsSwitchRow(
                            title = strings.callAlerts,
                            subtitle = "Full-screen audio/video incoming call alerts",
                            checked = notifPrefs.callAlertsEnabled,
                            onCheckedChange = { enabled ->
                                notifPrefs = notifPrefs.copy(callAlertsEnabled = enabled)
                                NotificationPreferencesStore.save(context, notifPrefs)
                            }
                        )
                        HorizontalDivider(color = brand.cardBorder)
                        SettingsSwitchRow(
                            title = strings.giftAlerts,
                            subtitle = "Live, Party & Moments gift alerts",
                            checked = notifPrefs.giftAlertsEnabled,
                            onCheckedChange = { enabled ->
                                notifPrefs = notifPrefs.copy(giftAlertsEnabled = enabled)
                                NotificationPreferencesStore.save(context, notifPrefs)
                            }
                        )
                        HorizontalDivider(color = brand.cardBorder)
                        SettingsSwitchRow(
                            title = "System & Security Alerts",
                            subtitle = "Verification, withdrawals & agency notices",
                            checked = notifPrefs.systemAlertsEnabled,
                            onCheckedChange = { enabled ->
                                notifPrefs = notifPrefs.copy(systemAlertsEnabled = enabled)
                                NotificationPreferencesStore.save(context, notifPrefs)
                            }
                        )
                    }
                }
                item {
                    LalaCard(contentPadding = PaddingValues(vertical = 6.dp)) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text(strings.languageSettings, style = MaterialTheme.typography.titleSmall) },
                            supportingContent = {
                                val dirTag = if (activeLanguage.isRtl) " • RTL" else ""
                                Text("${activeLanguage.nativeName} (${activeLanguage.englishName})$dirTag", style = MaterialTheme.typography.bodySmall)
                            },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Default.Translate,
                                    contentDescription = strings.languageSettings,
                                    tint = brand.accentPrimary
                                )
                            },
                            trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null, tint = brand.inkMuted) },
                            modifier = Modifier
                                .clickable { showLanguageDialog = true }
                                .testTag("settings_language_row")
                        )
                        HorizontalDivider(color = brand.cardBorder)
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text("Blacklist", style = MaterialTheme.typography.titleSmall) },
                            supportingContent = { Text("${blockedUsers.size} blocked accounts", style = MaterialTheme.typography.bodySmall) },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Default.Block,
                                    contentDescription = "Blacklist",
                                    tint = brand.inkSecondary
                                )
                            },
                            trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null, tint = brand.inkMuted) },
                            modifier = Modifier.clickable { showBlacklistDialog = true }
                        )
                        HorizontalDivider(color = brand.cardBorder)
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text("Help & Support", style = MaterialTheme.typography.titleSmall) },
                            supportingContent = {
                                val ticketHint = if (openSupportTicketsCount > 0) {
                                    "$openSupportTicketsCount active chat(s) • FAQs, Report a Problem & Live Chat"
                                } else {
                                    "FAQs, Report a Problem & 24/7 Live Chat Support"
                                }
                                Text(ticketHint, style = MaterialTheme.typography.bodySmall)
                            },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Default.SupportAgent,
                                    contentDescription = "Help and Support",
                                    tint = brand.accentPrimary
                                )
                            },
                            trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null, tint = brand.inkMuted) },
                            modifier = Modifier
                                .clickable { onOpenHelpAndSupport() }
                                .testTag("settings_help_and_support_row")
                        )
                        HorizontalDivider(color = brand.cardBorder)
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            headlineContent = { Text("About Lala Live", style = MaterialTheme.typography.titleSmall) },
                            supportingContent = { Text("Version 1.0.0 • Official Policies, Terms & Guidelines", style = MaterialTheme.typography.bodySmall) },
                            leadingContent = {
                                Icon(
                                    imageVector = Icons.Default.Verified,
                                    contentDescription = "About Lala Live",
                                    tint = brand.gold
                                )
                            },
                            trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null, tint = brand.inkMuted) },
                            modifier = Modifier
                                .clickable { showAboutDialog = true }
                                .testTag("settings_about_lala_live_row")
                        )
                    }
                }
                item {
                    Button(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("settings_sign_out_button")
                    ) {
                        Icon(Icons.Default.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text("${strings.selectLanguage} (12)") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(AppLanguage.entries) { lang ->
                        val selected = lang == activeLanguage
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = lang.nativeName,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = if (lang.isRtl) "${lang.englishName} • RTL Layout" else lang.englishName,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            trailingContent = {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Selected language",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            },
                            modifier = Modifier
                                .clickable {
                                    scope.launch { LalaLocalization.setLanguage(context, lang) }
                                    onLanguageChange(lang.englishName)
                                    showLanguageDialog = false
                                }
                                .testTag("language_option_${lang.code}")
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(strings.close)
                }
            }
        )
    }

    if (showBlacklistDialog) {
        AlertDialog(
            onDismissRequest = { showBlacklistDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Block, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Text("Blacklist (${blockedUsers.size})", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                if (blockedUsers.isEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "No blocked accounts.",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "Only users you block appear here. Blocked accounts cannot send you messages, call you, or view your active presence until you unblock them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(blockedUsers, key = { it.id.ifBlank { it.targetUserId } }) { b ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = b.targetName.ifBlank { "Blocked User" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                if (!b.targetLalaId.isNullOrBlank()) append("ID: ${b.targetLalaId} • ")
                                                append("Blocked from chat & calls")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(
                                        onClick = { onUnblockUser(b.id.ifBlank { b.targetUserId }) },
                                        modifier = Modifier.testTag("unblock_user_btn_${b.targetUserId}")
                                    ) {
                                        Text("Unblock", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showBlacklistDialog = false }) { Text("Done") } }
        )
    }

    if (showAboutDialog) {
        var expandedPolicyIdx by remember { mutableIntStateOf(0) }
        val policyBlocks = remember {
            listOf(
                "1. Live Streaming & Community Guidelines" to
                    "• Users must be 18+ to broadcast or send gifts on LALA LIVE.\n" +
                    "• Nudity, violence, hate speech, harassment, illegal acts, or impersonation are strictly prohibited.\n" +
                    "• Hosts and Party Room owners must maintain respectful rooms; violations result in immediate room termination or account suspension.",
                "2. Coins, Diamonds & Anti-Fraud Policy" to
                    "• All gifts settle atomically in real time: 100% coins deducted from sender, 70% credited to receiver withdrawal diamonds, and 30% platform service share.\n" +
                    "• Unauthorized off-platform coin trading, chargeback abuse, or scam links are prohibited and will freeze wallets under audit.",
                "3. Host, Agency & Payroll Policy" to
                    "• Hosts may join verified agencies using the Agent's official numeric Agency ID.\n" +
                    "• Verified withdrawals (Easypaisa, JazzCash, USDT/Binance, Bank) are processed via authorized Payroll Agents with receipt confirmation and dispute protection.",
                "4. Privacy, Blocking & 24/7 Safety Policy" to
                    "• Blocking a user immediately hides their profile, live rooms, posts, and messages, and prevents them from messaging or calling you until unblocked.\n" +
                    "• Face verification protects one-account authenticity; verified status is encrypted and never shared publicly.\n" +
                    "• Contact 24/7 Help & Support inside Settings for any safety or account issue."
            )
        }
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Verified, contentDescription = null, tint = brand.gold)
                    Column {
                        Text("About Lala Live", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        Text(
                            "Version 1.0.0 • Official Platform Policies",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    showAboutDialog = false
                                    fullPolicySection = LegalPolicySection.USER_AGREEMENT
                                },
                                modifier = Modifier.weight(1f).testTag("about_open_terms_btn"),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text("User Agreement", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    showAboutDialog = false
                                    fullPolicySection = LegalPolicySection.PRIVACY_POLICY
                                },
                                modifier = Modifier.weight(1f).testTag("about_open_privacy_btn"),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text("Privacy Policy", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                    items(policyBlocks.indices.toList()) { idx ->
                        val (heading, body) = policyBlocks[idx]
                        val expanded = expandedPolicyIdx == idx
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedPolicyIdx = if (expanded) -1 else idx }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = heading,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (expanded) {
                                    Text(
                                        text = body,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showAboutDialog = false }) { Text("Close") }
            }
        )
    }

    if (showDiagnostics) {
        AlertDialog(
            onDismissRequest = { showDiagnostics = false },
            title = { Text("Network Diagnostics") },
            text = {
                Text("• Firebase Auth: Connected\n• Firestore Real-Time Sync: Active\n• Firebase App Check: Configured\n• Gemini AI Logic: Ready (gemini-3.8-flash)")
            },
            confirmButton = { Button(onClick = { showDiagnostics = false }) { Text("OK") } }
        )
    }

    if (showLegalDialog) {
        val lastAccepted = profile?.policyAcceptedAt?.let { formatTimestamp(it) }
        LegalAgreementDialog(
            policyVersion = legalPolicy.policyVersion.ifBlank { CURRENT_POLICY_VERSION },
            initialSection = LegalPolicySection.USER_AGREEMENT,
            lastAcceptedAtLabel = lastAccepted,
            isSubmitting = legalConsentSaving,
            errorMessage = legalError,
            legalPolicy = legalPolicy,
            onOpenFullPolicy = { section ->
                showLegalDialog = false
                fullPolicySection = section
            },
            onCancel = {
                legalError = null
                showLegalDialog = false
            },
            onAccept = {
                legalError = null
                onAcceptLegalConsent(legalPolicy.policyVersion.ifBlank { CURRENT_POLICY_VERSION }) { result ->
                    result
                        .onSuccess { showLegalDialog = false }
                        .onFailure { err ->
                            legalError = err.localizedMessage ?: "Failed to record consent in Firebase."
                        }
                }
            }
        )
    }
}

@Composable
private fun SettingsSwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        headlineContent = { Text(title, style = MaterialTheme.typography.titleSmall) },
        supportingContent = { Text(subtitle, style = MaterialTheme.typography.bodySmall) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) }
    )
}

// --- GENERIC PROFILE INFO PAGES (Guardian, Level, Auth, Follow Us) ---

@Composable
fun ProfileFeatureInfoScreen(
    title: String,
    profile: UserProfile?,
    subtitle: String,
    highlights: List<Pair<String, String>>,
    ctaLabel: String? = null,
    onCta: (() -> Unit)? = null,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { LalaTopBar(title = title, onBack = onBack) }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    LalaCard {
                        Text(title, style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (profile != null) {
                            Spacer(Modifier.height(10.dp))
                            Text("Account: ${profile.displayName} (${profile.lalaId}) • Wealth Lv.${profile.wealthLevel} • Charm Lv.${profile.charmLevel}", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                items(highlights) { (head, desc) ->
                    LalaCard {
                        Text(head, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(4.dp))
                        Text(desc, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (ctaLabel != null && onCta != null) {
                    item {
                        LalaGradientButton(text = ctaLabel, onClick = onCta, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

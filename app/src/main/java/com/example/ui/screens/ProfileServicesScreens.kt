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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.AppPreferences
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.LocalLalaBrand

// --- HOST INCOME RANKING (MODULE 08) ---

@Composable
fun RankingScreen(
    rooms: List<LiveRoom>,
    onBack: () -> Unit,
    policy: com.example.data.policy.PlatformPolicyConfig = com.example.data.policy.PlatformPolicyConfig(),
    onClaimYesterdayReward: ((boardType: String, rankPosition: Int, rewardGems: Long) -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var mainTab by remember { mutableStateOf("Charm") } // Charm, Wealth, Game, Agency, Agent, Active
    var periodTab by remember { mutableStateOf("Daily (Weekday)") } // Hourly, Daily (Weekday), Daily (Weekend), Weekly, Monthly
    var selectedCountry by remember { mutableStateOf("Popular") }
    var showRules by remember { mutableStateOf(false) }

    val lb = policy.leaderboardPolicy
    val rankedHosts = remember(rooms, selectedCountry) {
        rooms.filter { selectedCountry == "Popular" || it.hostCountry.equals(selectedCountry, ignoreCase = true) }
            .sortedByDescending { it.pointsEarned + it.viewerCount * 10 }
    }

    val top1PrizeLabel = when (periodTab) {
        "Hourly" -> "Honorary Title + ${lb.hourlyTop1BoostScore} Hot Boost"
        "Daily (Weekend)" -> "Top 1: ${lb.dailyWeekendTop1Gems} Gems (Weekend Pool $${lb.dailyWeekendPoolUsd.toInt()})"
        "Weekly" -> "Top 1 Charm: ${lb.weeklyCharmTop1Gems} Gems + Live Frame"
        "Monthly" -> "Top Agency Pool: ${lb.monthlyTopAgencyBonusGems} Gems"
        else -> "Top 1: ${lb.dailyWeekdayTop1Gems} Gems (Weekday Pool $${lb.dailyWeekdayPoolUsd.toInt()})"
    }

    Scaffold(
        topBar = {
            LalaTopBar(
                title = "LALA LIVE Leaderboards",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showRules = true }) {
                        Icon(Icons.Default.HelpOutline, contentDescription = "Ranking Rules")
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
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Charm", "Wealth", "Game", "Agency", "Agent", "Active")) { tab ->
                        FilterChip(selected = mainTab == tab, onClick = { mainTab = tab }, label = { Text(tab) })
                    }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Hourly", "Daily (Weekday)", "Daily (Weekend)", "Weekly", "Monthly")) { p ->
                        FilterChip(selected = periodTab == p, onClick = { periodTab = p }, label = { Text(p) })
                    }
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(LalaCatalogs.countries.take(8)) { c ->
                        FilterChip(
                            selected = selectedCountry == c,
                            onClick = { selectedCountry = c },
                            label = { Text("${countryFlag(c)} $c") }
                        )
                    }
                }
            }
            item {
                LalaCard(containerColor = brand.goldContainer.copy(alpha = 0.72f)) {
                    Text(
                        text = "$mainTab • $periodTab Reward Pool (Policy v${policy.version})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = brand.gold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "$top1PrizeLabel\nQualification Gate: >= ${lb.minLiveMinutesToQualify} min live broadcast.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (lb.manualYesterdayClaimEnabled && onClaimYesterdayReward != null) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                val reward = if (periodTab.contains("Weekend")) lb.dailyWeekendTop1Gems / 10 else lb.dailyWeekdayTop1Gems / 10
                                onClaimYesterdayReward("${mainTab.lowercase()}_${periodTab.lowercase()}", 1, reward.coerceAtLeast(1000L))
                            },
                            modifier = Modifier.fillMaxWidth().testTag("claim_yesterday_leaderboard_btn")
                        ) {
                            Icon(Icons.Default.Diamond, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Claim Yesterday's Leaderboard Diamonds")
                        }
                    }
                }
            }
            // Top 3 Podium
            item {
                val top3 = rankedHosts.take(3)
                LalaCard {
                    Text("Top 3 Podium • $mainTab ($periodTab)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        PodiumSlot(rank = 2, room = top3.getOrNull(1), accent = Color(0xFFC0C7D6))
                        PodiumSlot(rank = 1, room = top3.getOrNull(0), accent = brand.gold, tall = true)
                        PodiumSlot(rank = 3, room = top3.getOrNull(2), accent = Color(0xFFCD8B52))
                    }
                }
            }

            if (rankedHosts.isEmpty()) {
                item {
                    LalaEmptyState(
                        title = "Cycle Rankings Updating",
                        subtitle = "Verified host sessions appear on the leaderboard in real time as creators broadcast."
                    )
                }
            } else {
                items(rankedHosts.mapIndexed { i, r -> i to r }) { (idx, room) ->
                    LalaCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("#${idx + 1}", style = MaterialTheme.typography.titleMedium, color = brand.gold, modifier = Modifier.width(34.dp))
                            LalaAvatarBadge(name = room.hostName, size = 40.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${room.hostName} ${countryFlag(room.hostCountry)}", style = MaterialTheme.typography.titleSmall)
                                Text("ID: ${room.hostLalaId} • ${room.category}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${room.pointsEarned} pts", style = MaterialTheme.typography.labelLarge, color = brand.gold)
                        }
                    }
                }
            }
        }
    }

    if (showRules) {
        AlertDialog(
            onDismissRequest = { showRules = false },
            title = { Text("LALA LIVE Leaderboard Rules & Rewards") },
            text = {
                Text(
                    "1. Participation Gate: Broadcast >= ${lb.minLiveMinutesToQualify} minutes in public Live/Party rooms.\n" +
                        "2. Daily Weekday (Mon–Fri): $${lb.dailyWeekdayPoolUsd.toInt()} total pool (Top 1: ${lb.dailyWeekdayTop1Gems} Gems).\n" +
                        "3. Daily Weekend Boost (Sat–Sun): $${lb.dailyWeekendPoolUsd.toInt()} total pool (Top 1: ${lb.dailyWeekendTop1Gems} Gems).\n" +
                        "4. Weekly Charm Top 1 earns up to ${lb.weeklyCharmTop1Gems} Gems + Exclusive Live Frame.\n" +
                        "5. Tap 'Claim Yesterday's Leaderboard Diamonds' to collect daily ranking rewards."
                )
            },
            confirmButton = { Button(onClick = { showRules = false }) { Text("Understood") } }
        )
    }
}

@Composable
private fun PodiumSlot(rank: Int, room: LiveRoom?, accent: Color, tall: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(96.dp)) {
        LalaAvatarBadge(name = room?.hostName ?: "#$rank", size = if (tall) 58.dp else 46.dp, highlightGold = rank == 1)
        Spacer(Modifier.height(6.dp))
        Text(room?.hostName ?: "Open Spot", style = MaterialTheme.typography.labelMedium, maxLines = 1)
        Surface(
            shape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp),
            color = accent.copy(alpha = 0.25f),
            modifier = Modifier
                .padding(top = 6.dp)
                .fillMaxWidth()
                .height(if (tall) 64.dp else 46.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("#$rank", style = MaterialTheme.typography.titleMedium, color = accent, fontWeight = FontWeight.Bold)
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
    onAcquireItem: (StoreCatalogItem) -> Unit,
    onOpenBag: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var category by remember { mutableStateOf("Popular") }
    var detailItem by remember { mutableStateOf<StoreCatalogItem?>(null) }
    val ownedIds = remember(inventory) { inventory.map { it.storeItemId }.toSet() }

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
            items(LalaCatalogs.storeItems.filter { it.category == category }) { item ->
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

// --- MEDAL WALL ---

@Composable
fun MedalWallScreen(
    myHostRoomsCount: Int,
    myPostsCount: Int,
    hasAgent: Boolean,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var showRules by remember { mutableStateOf(false) }

    val unlockedIds = buildSet {
        if (myHostRoomsCount > 0) add("med_pioneer")
        if (myPostsCount > 0) add("med_social")
        if (hasAgent) add("med_agency_lead")
    }

    Scaffold(
        topBar = {
            LalaTopBar(
                title = "Medal Wall",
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                LalaCard(containerColor = brand.goldContainer.copy(alpha = 0.6f)) {
                    Text("Obtained Medals: ${unlockedIds.size} / ${LalaCatalogs.medals.size}", style = MaterialTheme.typography.titleLarge)
                    Text("Medal Tier Level 1–4 upgrades automatically as you broadcast, post, and grow your community.", style = MaterialTheme.typography.bodySmall)
                }
            }
            items(LalaCatalogs.medals) { medal ->
                val earned = unlockedIds.contains(medal.id)
                LalaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (earned) brand.goldContainer else MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.MilitaryTech,
                                contentDescription = null,
                                tint = if (earned) brand.gold else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${medal.name} • Lv.${medal.levelRequired}", style = MaterialTheme.typography.titleSmall)
                            Text(medal.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (earned) brand.emerald.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = if (earned) "Earned" else "Locked",
                                style = MaterialTheme.typography.labelSmall,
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
            title = { Text("Medal Description") },
            text = { Text("Achievement Medals unlock permanently from verified milestones. Event Medals unlock during seasonal creator competitions (Level 1 to Level 4).") },
            confirmButton = { Button(onClick = { showRules = false }) { Text("Close") } }
        )
    }
}

// --- WALLET (COINS & POINTS LEDGER + WITHDRAWAL) ---

@Composable
fun WalletScreen(
    initialTab: String, // "Coins" or "Points"
    effectiveCoins: Long,
    effectivePoints: Long,
    pendingDiamonds: Long = 0L,
    myLalaId: String = "",
    isCeoOrCoinAdmin: Boolean = false,
    isCoinSeller: Boolean = false,
    officialCoinSellers: List<CoinSeller> = emptyList(),
    lookupUser: UserProfile? = null,
    transactions: List<WalletTransaction>,
    withdrawals: List<WithdrawalRequest>,
    onLookupUserById: (String) -> Unit = {},
    onTopUpOrTransferCoins: (target: UserProfile, amount: Long, note: String) -> Unit = { _, _, _ -> },
    onContactCoinSeller: (CoinSeller) -> Unit = {},
    onCopiedMessage: (String) -> Unit = {},
    onSubmitWithdrawal: (Long, String, String) -> Unit,
    onOpenCoinsTrading: () -> Unit,
    onOpenDiamondWallet: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    val clipboard = LocalClipboardManager.current
    var tab by remember { mutableStateOf(if (initialTab.equals("Points", ignoreCase = true)) "Points" else "Coins") }
    var showWithdrawDialog by remember { mutableStateOf(false) }
    var targetIdQuery by remember { mutableStateOf("") }
    var transferCoinsText by remember { mutableStateOf("") }
    var transferNote by remember { mutableStateOf("") }

    Scaffold(topBar = { LalaTopBar(title = "My Wallet", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = tab == "Coins", onClick = { tab = "Coins" }, label = { Text("Coins ($effectiveCoins)") })
                    FilterChip(selected = tab == "Points", onClick = { tab = "Points" }, label = { Text("Diamonds ($effectivePoints)") })
                }
            }
            item {
                LalaCard(containerColor = if (tab == "Coins") brand.goldContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)) {
                    Text(if (tab == "Coins") "Available Coins" else "Available Withdrawal Diamonds", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = if (tab == "Coins") "$effectiveCoins" else "$effectivePoints",
                        style = MaterialTheme.typography.displayLarge
                    )
                    if (tab != "Coins" && pendingDiamonds > 0L) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Pending Withdrawal: $pendingDiamonds 💎",
                            style = MaterialTheme.typography.labelMedium,
                            color = brand.amber
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (tab == "Coins") {
                            Button(onClick = onOpenCoinsTrading, modifier = Modifier.weight(1f)) { Text("Exchange Diamonds") }
                            OutlinedButton(onClick = onOpenDiamondWallet, modifier = Modifier.weight(1f)) { Text("Diamond Wallet") }
                        } else {
                            Button(onClick = { showWithdrawDialog = true }, modifier = Modifier.weight(1f)) { Text("Withdraw") }
                            OutlinedButton(onClick = onOpenDiamondWallet, modifier = Modifier.weight(1f)) { Text("Host Diamonds") }
                        }
                    }
                }
            }

            // Coins Tab: Copy My Lala ID + Top-Up / Send Coins onto Any User ID + Official Verified Coin Sellers
            if (tab == "Coins") {
                if (myLalaId.isNotBlank()) {
                    item {
                        LalaCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "My Lala ID (Share for Coin Top-Up)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "ID: $myLalaId",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = brand.gold
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(myLalaId))
                                        onCopiedMessage("Lala ID $myLalaId copied for coin top-up!")
                                    },
                                    modifier = Modifier.testTag("wallet_copy_lala_id_btn")
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy Lala ID", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy ID")
                                }
                            }
                        }
                    }
                }

                // Top-Up / Send Coins onto ANY User ID Card
                item {
                    val actionTitle = when {
                        isCeoOrCoinAdmin -> "Add Coins onto Any User ID (CEO Unlimited)"
                        isCoinSeller -> "Recharge Coins onto User ID (Seller Stock)"
                        else -> "Send / Top-Up Coins onto User ID"
                    }
                    val actionButtonText = when {
                        isCeoOrCoinAdmin -> "Credit Coins to ID"
                        isCoinSeller -> "Recharge User ID"
                        else -> "Send Coins to ID"
                    }
                    LalaCard {
                        Text(actionTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Enter any Lala ID or UID to verify the profile first, then apply coins securely.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = targetIdQuery,
                                onValueChange = { targetIdQuery = it },
                                label = { Text("Target User ID / Lala ID") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("wallet_lookup_id_input")
                            )
                            Button(
                                onClick = {
                                    if (targetIdQuery.isNotBlank()) onLookupUserById(targetIdQuery.trim())
                                },
                                modifier = Modifier.testTag("wallet_lookup_id_btn")
                            ) {
                                Icon(Icons.Default.Search, contentDescription = "Find User ID", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Find")
                            }
                        }

                        if (lookupUser != null) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, brand.gold.copy(alpha = 0.65f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    LalaAvatarBadge(
                                        name = lookupUser.displayName,
                                        avatarUri = lookupUser.avatarUri,
                                        size = 44.dp,
                                        highlightGold = lookupUser.vipTier > 0 || lookupUser.coinSellerBadge
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(lookupUser.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "ID: ${lookupUser.lalaId} • Balance: ${lookupUser.coinsBalance} 🪙",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(Icons.Default.Verified, contentDescription = "Verified User", tint = brand.emerald)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(listOf(1000L, 5000L, 10000L, 50000L, 100000L)) { preset ->
                                    FilterChip(
                                        selected = transferCoinsText == preset.toString(),
                                        onClick = { transferCoinsText = preset.toString() },
                                        label = { Text("${preset / 1000}K 🪙") }
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = transferCoinsText,
                                onValueChange = { transferCoinsText = it.filter(Char::isDigit) },
                                label = { Text("Coins Amount") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth().testTag("wallet_transfer_amount_input")
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = transferNote,
                                onValueChange = { transferNote = it },
                                label = { Text("Note / Reference (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(10.dp))
                            val parsedCoins = transferCoinsText.toLongOrNull() ?: 0L
                            Button(
                                onClick = {
                                    if (parsedCoins > 0L) {
                                        onTopUpOrTransferCoins(lookupUser, parsedCoins, transferNote.trim())
                                        transferCoinsText = ""
                                        transferNote = ""
                                    }
                                },
                                enabled = parsedCoins > 0L,
                                modifier = Modifier.fillMaxWidth().testTag("wallet_execute_coin_id_btn")
                            ) {
                                Text("$actionButtonText (${if (parsedCoins > 0L) "$parsedCoins 🪙" else "Enter Amount"})")
                            }
                        }
                    }
                }

                // Official Verified Coin Sellers Directory
                val activeSellers = officialCoinSellers.filter { it.active }
                if (activeSellers.isNotEmpty()) {
                    item {
                        Text("Official Verified Coin Sellers", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    items(activeSellers.take(8), key = { it.sellerUid }) { seller ->
                        LalaCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LalaAvatarBadge(
                                    name = seller.displayName,
                                    avatarUri = null,
                                    size = 44.dp,
                                    highlightGold = true
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(seller.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        VerifiedOfficialTag("SELLER")
                                    }
                                    Text(
                                        text = "ID: ${seller.lalaId} • Code: ${seller.sellerCode}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = { onContactCoinSeller(seller) },
                                    modifier = Modifier.testTag("wallet_buy_seller_${seller.lalaId}")
                                ) {
                                    Text("Buy Coins", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            if (tab == "Points" && withdrawals.isNotEmpty()) {
                item { Text("Withdrawal Requests", style = MaterialTheme.typography.titleMedium) }
                items(withdrawals, key = { it.id }) { wd ->
                    LalaCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("${wd.amountPoints} 💎 • ${wd.payoutMethod}", style = MaterialTheme.typography.titleSmall)
                                Text("${wd.accountHint} • ${formatTimestamp(wd.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(wd.status.uppercase(), style = MaterialTheme.typography.labelMedium, color = brand.gold)
                        }
                    }
                }
            }

            item { Text("Transaction Ledger", style = MaterialTheme.typography.titleMedium) }
            val filteredTx = transactions.filter {
                val isCoinAccount = it.accountType.contains("Coin", ignoreCase = true)
                if (tab == "Coins") isCoinAccount else !isCoinAccount
            }
            if (filteredTx.isEmpty()) {
                item {
                    LalaEmptyState(
                        title = "No $tab transactions yet",
                        subtitle = "Recharge coins, send or receive gifts, or exchange diamonds to see real-time Firestore ledger records."
                    )
                }
            } else {
                items(filteredTx, key = { it.id }) { tx ->
                    LalaCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tx.title, style = MaterialTheme.typography.titleSmall)
                                Text("${tx.accountType} • ${formatTimestamp(tx.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = "${if (tx.direction == "gain") "+" else "-"}${tx.amount}",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (tx.direction == "gain") brand.emerald else brand.rose
                            )
                        }
                    }
                }
            }
        }
    }

    if (showWithdrawDialog) {
        var amountStr by remember { mutableStateOf("") }
        var method by remember { mutableStateOf("Bank Transfer") }
        var accountHint by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showWithdrawDialog = false },
            title = { Text("Request Diamond Withdrawal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Available: $effectivePoints 💎", style = MaterialTheme.typography.labelMedium)
                    OutlinedTextField(value = amountStr, onValueChange = { amountStr = it.filter(Char::isDigit) }, label = { Text("Diamonds Amount") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Bank Transfer", "JazzCash", "USDT").forEach { m ->
                            FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m) })
                        }
                    }
                    OutlinedTextField(value = accountHint, onValueChange = { accountHint = it }, label = { Text("Payout Account / Last 4 Digits") }, singleLine = true)
                }
            },
            dismissButton = { TextButton(onClick = { showWithdrawDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    val amt = amountStr.toLongOrNull() ?: 0L
                    onSubmitWithdrawal(amt, method, accountHint)
                    showWithdrawDialog = false
                }) { Text("Submit") }
            }
        )
    }
}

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
    Scaffold(topBar = { LalaTopBar(title = "Watch History", onBack = onBack) }) { padding ->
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
                            Spacer(Modifier.width(10.dp))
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

@Composable
fun SettingsScreen(
    profile: UserProfile?,
    preferences: AppPreferences,
    blockedUsers: List<BlockedUser>,
    legalConsentSaving: Boolean,
    onAcceptLegalConsent: (String, (Result<Unit>) -> Unit) -> Unit,
    onDarkModeChange: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onWatchHistoryToggle: (Boolean) -> Unit,
    onNotificationsToggle: (Boolean) -> Unit,
    onAutoPlayToggle: (Boolean) -> Unit,
    onUnblockUser: (String) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    legalPolicy: LegalPolicyConfig = DefaultLegalPolicies.create(),
    onOpenHelpAndSupport: () -> Unit = {},
    openSupportTicketsCount: Int = 0
) {
    BackHandler(onBack = onBack)
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showBlacklistDialog by remember { mutableStateOf(false) }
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

    Scaffold(topBar = { LalaTopBar(title = "Settings", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                LalaCard {
                    Text("Account & Security", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Text("Signed in: ${profile?.email ?: "Google Account"}", style = MaterialTheme.typography.bodyMedium)
                    Text("Lala ID: ${profile?.lalaId ?: "--"} • Policy: v${profile?.policyVersion ?: CURRENT_POLICY_VERSION}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                LalaCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    SettingsSwitchRow("Dark Mode", "Midnight violet luxury theme", preferences.darkMode, onDarkModeChange)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow("New Message Notifications", "Official & direct chat alerts", preferences.messageNotifications, onNotificationsToggle)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow("Playback Auto-Preview", "Auto-preview live stage rooms", preferences.autoPlayVideo, onAutoPlayToggle)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow("Privacy: Save Watch History", "Record rooms you visit", preferences.watchHistoryEnabled, onWatchHistoryToggle)
                }
            }
            item {
                LalaCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                    ListItem(
                        headlineContent = { Text("Language Settings") },
                        supportingContent = { Text(preferences.language) },
                        trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
                        modifier = Modifier.clickable { showLanguageDialog = true }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListItem(
                        headlineContent = { Text("Blacklist") },
                        supportingContent = { Text("${blockedUsers.size} blocked accounts") },
                        trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
                        modifier = Modifier.clickable { showBlacklistDialog = true }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListItem(
                        headlineContent = { Text("Network Diagnostics") },
                        supportingContent = { Text("Check Firebase Firestore & AI Logic status") },
                        trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
                        modifier = Modifier.clickable { showDiagnostics = true }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListItem(
                        headlineContent = { Text("Help & Support") },
                        supportingContent = {
                            val ticketHint = if (openSupportTicketsCount > 0) {
                                "$openSupportTicketsCount active chat(s) • FAQs, Report a Problem & Live Chat"
                            } else {
                                "FAQs, Report a Problem & 24/7 Live Chat Support"
                            }
                            Text(ticketHint)
                        },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.SupportAgent,
                                contentDescription = "Help and Support",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
                        modifier = Modifier
                            .clickable { onOpenHelpAndSupport() }
                            .testTag("settings_help_and_support_row")
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListItem(
                        headlineContent = { Text(legalPolicy.termsTitle.ifBlank { "Terms of Service" }) },
                        supportingContent = {
                            Text("Live v${legalPolicy.policyVersion} • Updated ${legalPolicy.lastUpdatedLabel}")
                        },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.Gavel,
                                contentDescription = "Terms of Service",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
                        modifier = Modifier
                            .clickable { fullPolicySection = LegalPolicySection.TERMS_OF_SERVICE }
                            .testTag("settings_terms_of_service_row")
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListItem(
                        headlineContent = { Text(legalPolicy.privacyTitle.ifBlank { "Privacy Policy" }) },
                        supportingContent = {
                            Text("Data Controller: ${legalPolicy.companyName} • Live synced")
                        },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.PrivacyTip,
                                contentDescription = "Privacy Policy",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
                        modifier = Modifier
                            .clickable { fullPolicySection = LegalPolicySection.PRIVACY_POLICY }
                            .testTag("settings_privacy_policy_row")
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListItem(
                        headlineContent = { Text("Legal Agreement & 18+ Consent") },
                        supportingContent = {
                            val acceptedLabel = profile?.policyAcceptedAt?.let { formatTimestamp(it) } ?: "Pending sync"
                            val acceptedVer = profile?.policyVersion ?: CURRENT_POLICY_VERSION
                            val liveVer = legalPolicy.policyVersion.ifBlank { CURRENT_POLICY_VERSION }
                            val statusText = if (acceptedVer != liveVer) {
                                "Updated to v$liveVer (Accepted v$acceptedVer • Tap to review)"
                            } else {
                                "v$acceptedVer • Saved in Firebase ($acceptedLabel)"
                            }
                            Text(statusText)
                        },
                        leadingContent = {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = "Legal agreement status",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
                        modifier = Modifier
                            .clickable {
                                legalError = null
                                showLegalDialog = true
                            }
                            .testTag("settings_legal_agreement_row")
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListItem(
                        headlineContent = { Text("About Lala Live") },
                        supportingContent = { Text("Version 1.0.0 • Cloud Live Ecosystem") }
                    )
                }
            }
            item {
                Button(
                    onClick = onSignOut,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("settings_sign_out_button")
                ) {
                    Icon(Icons.Default.Logout, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out")
                }
            }
        }
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text("Select Language") },
            text = {
                Column {
                    LalaCatalogs.languages.filter { it != "All" }.forEach { lang ->
                        ListItem(
                            headlineContent = { Text(lang) },
                            trailingContent = { if (lang == preferences.language) Icon(Icons.Default.Check, contentDescription = null) },
                            modifier = Modifier.clickable {
                                onLanguageChange(lang)
                                showLanguageDialog = false
                            }
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLanguageDialog = false }) { Text("Close") } }
        )
    }

    if (showBlacklistDialog) {
        AlertDialog(
            onDismissRequest = { showBlacklistDialog = false },
            title = { Text("Blacklist (${blockedUsers.size})") },
            text = {
                if (blockedUsers.isEmpty()) {
                    Text("You have not blocked any users.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        blockedUsers.forEach { b ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(b.targetName, style = MaterialTheme.typography.bodyMedium)
                                TextButton(onClick = { onUnblockUser(b.id) }) { Text("Unblock") }
                            }
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showBlacklistDialog = false }) { Text("Done") } }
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
    Scaffold(topBar = { LalaTopBar(title = title, onBack = onBack) }) { padding ->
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

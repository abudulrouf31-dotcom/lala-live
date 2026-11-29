package com.example.ui.social

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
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
import com.example.data.*
import com.example.ui.theme.*
import com.example.viewmodel.GiftAnimationEvent
import com.example.viewmodel.SocialEconomyViewModel
import kotlinx.coroutines.delay

@Composable
fun AnimatedGiftEffectOverlay(
    event: GiftAnimationEvent?,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(event?.id) {
        if (event != null) {
            delay(3600L)
            onFinished()
        }
    }
    AnimatedVisibility(
        visible = event != null,
        enter = fadeIn() + scaleIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + slideInVertically { -it },
        exit = fadeOut(),
        modifier = modifier
    ) {
        if (event != null) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Transparent,
                border = BorderStroke(1.5.dp, ChampagneGold),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .background(
                        Brush.horizontalGradient(listOf(RoyalViolet.copy(alpha = 0.95f), NeonOrchid.copy(alpha = 0.92f), WarmGoldDark.copy(alpha = 0.92f))),
                        RoundedCornerShape(24.dp)
                    )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(event.giftEmoji, fontSize = 34.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${event.senderName} → ${event.receiverName}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${event.giftName} (${event.giftCategory}) • ${event.totalCoins} coins",
                            color = ChampagneGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MidnightObsidian.copy(alpha = 0.65f)
                    ) {
                        Text(
                            "x${event.quantity}",
                            color = ChampagneGold,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GiftCenterFullScreen(
    myProfile: UserProfile,
    appSettings: AppSettings,
    socialVm: SocialEconomyViewModel,
    initialRecipient: PublicProfile? = null,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val catalog by socialVm.giftCatalog.collectAsState()
    val transactions by socialVm.giftTransactions.collectAsState()
    val publicProfiles by socialVm.publicProfiles.collectAsState()
    val latestEffect by socialVm.latestGiftEffect.collectAsState()

    var activeSection by remember { mutableIntStateOf(0) } // 0=Send Gifts, 1=Leaderboards, 2=History & Wallet
    var selectedCategory by remember { mutableStateOf(SocialEconomyCatalogs.giftCategories.first()) }
    var selectedGift by remember { mutableStateOf<GiftCenterItem?>(null) }
    var quantity by remember { mutableIntStateOf(1) }
    var selectedRecipient by remember {
        mutableStateOf(
            initialRecipient ?: publicProfiles.firstOrNull { it.userId != myProfile.userId }
        )
    }
    var rankingPeriod by remember { mutableStateOf(GiftRankingPeriod.DAILY) }
    var showSendersBoard by remember { mutableStateOf(true) }
    var convertPointsInput by remember { mutableStateOf("1000") }

    val enabledCatalog = remember(catalog) { catalog.filter { it.enabled } }
    val categoryGifts = remember(enabledCatalog, selectedCategory) {
        enabledCatalog.filter { it.category == selectedCategory }
    }
    val leaderboard = remember(transactions, rankingPeriod, showSendersBoard) {
        socialVm.computeLeaderboard(rankingPeriod, showSendersBoard)
    }

    Scaffold(
        containerColor = MidnightObsidian,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("LALA LIVE Gift Center", color = OnDarkPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "Coins: ${myProfile.coinsBalance} • Reward Wallet: ${myProfile.rewardPointsBalance} pts",
                            color = ChampagneGold,
                            fontSize = 12.sp
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("gift_center_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = OnDarkPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DeepVioletSurface)
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TabRow(
                    selectedTabIndex = activeSection,
                    containerColor = DeepVioletSurface,
                    contentColor = ChampagneGold
                ) {
                    listOf("12 Categories", "Rankings", "History & Convert").forEachIndexed { idx, title ->
                        Tab(
                            selected = activeSection == idx,
                            onClick = { activeSection = idx },
                            text = {
                                Text(
                                    title,
                                    color = if (activeSection == idx) ChampagneGold else OnDarkSecondary,
                                    fontWeight = if (activeSection == idx) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp
                                )
                            }
                        )
                    }
                }

                when (activeSection) {
                    0 -> {
                        // Recipient Selector
                        val candidates = remember(publicProfiles, myProfile.userId) {
                            publicProfiles.filter { it.userId != myProfile.userId }
                        }
                        if (selectedRecipient == null && candidates.isNotEmpty()) {
                            selectedRecipient = candidates.first()
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                Text(
                                    "Send To:",
                                    color = OnDarkMuted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            items(candidates, key = { it.userId }) { person ->
                                val picked = selectedRecipient?.userId == person.userId
                                FilterChip(
                                    selected = picked,
                                    onClick = { selectedRecipient = person },
                                    label = {
                                        Text(
                                            person.displayName + (if (!person.agencyName.isNullOrBlank()) " • ${person.agencyName}" else ""),
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = RoyalViolet,
                                        selectedLabelColor = Color.White,
                                        containerColor = VelvetCardDark,
                                        labelColor = OnDarkSecondary
                                    )
                                )
                            }
                        }

                        // 12 Gift Categories strip
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(SocialEconomyCatalogs.giftCategories) { cat ->
                                val active = cat == selectedCategory
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (active) ChampagneGold else VelvetCardDark,
                                    border = BorderStroke(1.dp, if (active) ChampagneGold else VelvetOutlineDark),
                                    modifier = Modifier.clickable { selectedCategory = cat }
                                ) {
                                    Text(
                                        cat,
                                        color = if (active) MidnightObsidian else OnDarkSecondary,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        // Distribution Ratio Transparency Banner
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = VelvetCardDark,
                            border = BorderStroke(1.dp, VelvetOutlineDark),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                "Gift Split: ${appSettings.receiverRewardPercent}% Receiver Reward • ${appSettings.platformSharePercent}% Platform Share • +${appSettings.defaultAgencyCommission}% Separate Agency Commission",
                                color = SkyCyan,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }

                        // Gifts Grid
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(categoryGifts, key = { it.id }) { gift ->
                                val isSelected = selectedGift?.id == gift.id
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (isSelected) VelvetCardElevated else VelvetCardDark,
                                    border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) ChampagneGold else VelvetOutlineDark),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedGift = gift }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(gift.emoji, fontSize = 36.sp)
                                        Text(
                                            gift.name,
                                            color = OnDarkPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!gift.effectLabel.isNullOrBlank()) {
                                            Text(gift.effectLabel, color = ElectricViolet, fontSize = 11.sp, maxLines = 1)
                                        }
                                        Text(
                                            "${gift.coinCost} Coins",
                                            color = ChampagneGold,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }

                        // Bottom Send Dock
                        Surface(
                            color = DeepVioletSurface,
                            border = BorderStroke(1.dp, VelvetOutlineDark),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(1, 10, 66, 99).forEach { q ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (quantity == q) RoyalViolet else VelvetCardDark,
                                        modifier = Modifier.clickable { quantity = q }
                                    ) {
                                        Text(
                                            "x$q",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                val gift = selectedGift ?: categoryGifts.firstOrNull()
                                val recipient = selectedRecipient
                                Button(
                                    onClick = {
                                        if (gift != null && recipient != null) {
                                            socialVm.sendGift(
                                                sender = myProfile,
                                                receiverUid = recipient.userId,
                                                receiverName = recipient.displayName,
                                                gift = gift,
                                                quantity = quantity,
                                                roomId = null,
                                                settings = appSettings
                                            )
                                        }
                                    },
                                    enabled = gift != null && recipient != null,
                                    colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = MidnightObsidian),
                                    modifier = Modifier.testTag("gift_center_send_btn")
                                ) {
                                    Text(
                                        if (gift != null) "Send (${gift.coinCost * quantity})" else "Select Gift",
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        // Leaderboards (Daily / Weekly / Monthly + Senders / Receivers)
                        Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                GiftRankingPeriod.entries.forEach { period ->
                                    FilterChip(
                                        selected = rankingPeriod == period,
                                        onClick = { rankingPeriod = period },
                                        label = { Text(period.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ChampagneGold,
                                            selectedLabelColor = MidnightObsidian,
                                            containerColor = VelvetCardDark,
                                            labelColor = OnDarkSecondary
                                        )
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { showSendersBoard = true },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (showSendersBoard) RoyalViolet else VelvetCardDark
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Top Gift Senders") }
                                Button(
                                    onClick = { showSendersBoard = false },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (!showSendersBoard) NeonOrchid else VelvetCardDark
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Top Gift Receivers") }
                            }

                            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                                if (leaderboard.isEmpty()) {
                                    item {
                                        EmptySocialCard(
                                            "No ${rankingPeriod.label} Gift Rankings Yet",
                                            "Send gifts in Live Rooms, Party Rooms, or Gift Center to climb the leaderboard."
                                        )
                                    }
                                } else {
                                    itemsIndexed(leaderboard, key = { _, row -> row.uid }) { idx, row ->
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = VelvetCardDark,
                                            border = BorderStroke(1.dp, if (idx == 0) ChampagneGold else VelvetOutlineDark)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(14.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(if (idx == 0) ChampagneGold else VelvetCardElevated),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        "#${idx + 1}",
                                                        color = if (idx == 0) MidnightObsidian else OnDarkPrimary,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 12.sp
                                                    )
                                                }
                                                Spacer(Modifier.width(12.dp))
                                                Column(Modifier.weight(1f)) {
                                                    Text(row.displayName, color = OnDarkPrimary, fontWeight = FontWeight.Bold)
                                                    Text("${row.giftCount} gifts", color = OnDarkMuted, fontSize = 12.sp)
                                                }
                                                Text(
                                                    "${row.totalVolume} ${if (showSendersBoard) "coins" else "pts"}",
                                                    color = ChampagneGold,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        // History & Coin/Point Conversion Wallet
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = VelvetCardDark,
                                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.5f))
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Coin & Reward Point Conversion", color = ChampagneGold, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                        Text(
                                            "Coin Wallet: ${myProfile.coinsBalance} coins • Reward Wallet: ${myProfile.rewardPointsBalance} pts • Conversion Rate: ${appSettings.pointToCoinRate}%",
                                            color = OnDarkSecondary,
                                            fontSize = 12.sp
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            OutlinedTextField(
                                                value = convertPointsInput,
                                                onValueChange = { convertPointsInput = it.filter { ch -> ch.isDigit() } },
                                                label = { Text("Reward Points", color = OnDarkMuted) },
                                                singleLine = true,
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = ChampagneGold,
                                                    unfocusedBorderColor = VelvetOutlineDark,
                                                    focusedTextColor = OnDarkPrimary,
                                                    unfocusedTextColor = OnDarkPrimary
                                                ),
                                                modifier = Modifier.weight(1f)
                                            )
                                            Button(
                                                onClick = {
                                                    val pts = convertPointsInput.toIntOrNull() ?: 0
                                                    socialVm.convertRewardPoints(myProfile, pts, appSettings)
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = RoyalViolet),
                                                modifier = Modifier.height(52.dp)
                                            ) { Text("Convert") }
                                        }
                                    }
                                }
                            }

                            item {
                                Text("Recent Gift History (${transactions.size})", color = OnDarkPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                            val myHistory = transactions.filter { it.senderUid == myProfile.userId || it.receiverUid == myProfile.userId }
                            if (myHistory.isEmpty()) {
                                item {
                                    EmptySocialCard("No Gift History Yet", "Gifts you send and receive appear here with full 70/30 & agency commission breakdown.")
                                }
                            } else {
                                items(myHistory.take(40), key = { it.id }) { tx ->
                                    val isSent = tx.senderUid == myProfile.userId
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = VelvetCardDark,
                                        border = BorderStroke(1.dp, VelvetOutlineDark)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(tx.giftEmoji, fontSize = 26.sp)
                                            Spacer(Modifier.width(10.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    if (isSent) "Sent ${tx.giftName} x${tx.quantity} to ${tx.receiverName}"
                                                    else "Received ${tx.giftName} x${tx.quantity} from ${tx.senderName}",
                                                    color = OnDarkPrimary,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp
                                                )
                                                Text(
                                                    "Receiver +${tx.receiverRewardPoints} pts • Platform ${tx.platformShareCoins} • Agency +${tx.agencyCommissionPoints} (${tx.agencyCommissionRate}%)",
                                                    color = OnDarkMuted,
                                                    fontSize = 11.sp
                                                )
                                            }
                                            Text(
                                                if (isSent) "-${tx.coinsSpent}" else "+${tx.receiverRewardPoints}",
                                                color = if (isSent) RoseSpark else EmeraldLive,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AnimatedGiftEffectOverlay(
                event = latestEffect,
                onFinished = { socialVm.clearGiftEffect() },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }
}

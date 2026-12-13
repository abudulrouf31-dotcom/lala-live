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
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.example.data.*
import com.example.ui.components.resolveLalaImageModel
import com.example.ui.theme.*
import com.example.viewmodel.GiftAnimationEvent
import com.example.viewmodel.SocialEconomyViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun AnimatedGiftEffectOverlay(
    event: GiftAnimationEvent?,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Play voice/sound gift audio via MediaPlayer (custom URL) or pleasant luxury chime via ToneGenerator
    DisposableEffect(event?.id) {
        var mediaPlayer: MediaPlayer? = null
        var toneGenerator: ToneGenerator? = null
        if (event != null && (event.hasSound || !event.soundUrl.isNullOrBlank() || event.giftCategory.equals("Voice", ignoreCase = true))) {
            val url = event.soundUrl?.takeIf { it.isNotBlank() }
            if (url != null) {
                runCatching {
                    mediaPlayer = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
                        setDataSource(url)
                        setOnPreparedListener { runCatching { start() } }
                        setOnCompletionListener { runCatching { release() } }
                        setOnErrorListener { mp, _, _ ->
                            runCatching { mp.release() }
                            true
                        }
                        prepareAsync()
                    }
                }
            } else {
                runCatching {
                    toneGenerator = ToneGenerator(AudioManager.STREAM_MUSIC, 72)
                    toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP2, 320)
                }
            }
        }
        onDispose {
            runCatching { mediaPlayer?.stop() }
            runCatching { mediaPlayer?.release() }
            runCatching { toneGenerator?.release() }
        }
    }

    LaunchedEffect(event?.id) {
        if (event != null) {
            val durationMs = if (event.isAnimated || !event.animationUrl.isNullOrBlank()) 4600L else 3600L
            delay(durationMs)
            onFinished()
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "gift_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 620, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "gift_pulse_scale"
    )

    AnimatedVisibility(
        visible = event != null,
        enter = fadeIn() + scaleIn(animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + slideInVertically { -it },
        exit = fadeOut(),
        modifier = modifier
    ) {
        if (event != null) {
            val showLuxuryShowcase = event.isAnimated || !event.animationUrl.isNullOrBlank() || event.totalCoins >= 199
            val isVoiceGift = event.hasSound || !event.soundUrl.isNullOrBlank() || event.giftCategory.equals("Voice", ignoreCase = true)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.6.dp, ChampagneGold),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    RoyalViolet.copy(alpha = 0.96f),
                                    NeonOrchid.copy(alpha = 0.94f),
                                    WarmGoldDark.copy(alpha = 0.94f)
                                )
                            ),
                            RoundedCornerShape(24.dp)
                        )
                        .testTag("live_gift_animation_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .scale(if (showLuxuryShowcase) pulseScale else 1f)
                                .clip(CircleShape)
                                .background(Color(0x44FFFFFF))
                                .border(1.2.dp, ChampagneGold, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!event.animationUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = resolveLalaImageModel(event.animationUrl),
                                    contentDescription = event.giftName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                )
                            } else {
                                Text(event.giftEmoji, fontSize = 30.sp)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "${event.senderName} → ${event.receiverName}",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${event.giftName} • ${event.totalCoins} coins",
                                color = ChampagneGold,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (showLuxuryShowcase || isVoiceGift) {
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    if (showLuxuryShowcase) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color(0x55000000)
                                        ) {
                                            Text(
                                                "✨ ANIMATED",
                                                color = Color(0xFFFDE68A),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                            )
                                        }
                                    }
                                    if (isVoiceGift) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color(0x55000000)
                                        ) {
                                            Text(
                                                "🔊 VOICE GIFT",
                                                color = Color(0xFF7DD3FC),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MidnightObsidian.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.65f))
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

                // Full animated spotlight centerpiece for Animated / Luxury / Custom Image gifts
                if (showLuxuryShowcase) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xB814082E),
                        border = BorderStroke(1.4.dp, Brush.horizontalGradient(listOf(ChampagneGold, NeonOrchid, ChampagneGold))),
                        modifier = Modifier
                            .scale(pulseScale)
                            .testTag("live_gift_animated_showcase")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (!event.animationUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = resolveLalaImageModel(event.animationUrl),
                                    contentDescription = event.giftName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(104.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                )
                            } else {
                                Text(event.giftEmoji, fontSize = 56.sp)
                            }
                            Text(
                                text = "✨ ${event.giftName} x${event.quantity} ✨",
                                color = ChampagneGold,
                                fontWeight = FontWeight.Black,
                                fontSize = 13.sp
                            )
                        }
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
    LaunchedEffect(Unit) { socialVm.ensureEconomyHistoryStarted() }
    val catalog by socialVm.giftCatalog.collectAsState()
    val transactions by socialVm.giftTransactions.collectAsState()
    val publicProfiles by socialVm.publicProfiles.collectAsState()
    val latestEffect by socialVm.latestGiftEffect.collectAsState()

    var activeSection by remember { mutableIntStateOf(0) } // 0=Send Gifts, 1=Leaderboards, 2=History & Wallet
    var selectedCategory by remember { mutableStateOf(SocialEconomyCatalogs.giftCategories.first()) }
    var selectedGift by remember { mutableStateOf<GiftCenterItem?>(null) }
    var quantity by remember { mutableIntStateOf(1) }
    val isSendingGift by socialVm.isSendingGift.collectAsState()
    val selfRecipient = remember(myProfile) {
        PublicProfile(
            userId = myProfile.userId,
            lalaId = myProfile.lalaId,
            displayName = "${myProfile.displayName.ifBlank { "Me" }} (Self)",
            avatarUri = myProfile.avatarUri,
            countryCode = myProfile.countryCode,
            countryName = myProfile.countryName,
            userLevel = myProfile.userLevel,
            wealthLevel = myProfile.wealthLevel,
            charmLevel = myProfile.charmLevel,
            vipTier = myProfile.vipTier
        )
    }
    var selectedRecipient by remember {
        mutableStateOf(
            initialRecipient ?: publicProfiles.firstOrNull { it.userId != myProfile.userId } ?: selfRecipient
        )
    }
    val context = LocalContext.current
    var recipientSearchQuery by remember { mutableStateOf("") }
    var searchedRecipients by remember { mutableStateOf<List<PublicProfile>>(emptyList()) }
    var searchingRecipient by remember { mutableStateOf(false) }

    LaunchedEffect(recipientSearchQuery) {
        val q = recipientSearchQuery.trim()
        if (q.length < 2) {
            searchedRecipients = emptyList()
            searchingRecipient = false
            return@LaunchedEffect
        }
        searchingRecipient = true
        delay(200L)
        GlobalUserSearchStore.searchUsersPaginated(context, q, pageSize = 12)
            .onSuccess { page ->
                val matches = page.users
                searchedRecipients = matches
                val exactId = CeoAdminEconomyEngine.normalizeQuery(q).digitsOnly
                val exactHit = if (exactId.isNotEmpty()) {
                    matches.firstOrNull { it.lalaId.filter(Char::isDigit) == exactId }
                } else null
                if (exactHit != null) {
                    selectedRecipient = exactHit
                }
            }
            .onFailure { searchedRecipients = emptyList() }
        searchingRecipient = false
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

    val brand = LocalLalaBrand.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(lalaScreenCanvasBrush())
    ) {
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(brand.accentPrimary, brand.gold)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CardGiftcard,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text("LALA LIVE Gift Center", color = brand.inkPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                            Text(
                                "Coins: ${myProfile.coinsBalance} • Diamonds: ${myProfile.effectiveWithdrawalDiamonds()} 💎",
                                color = brand.gold,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("gift_center_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = brand.inkPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = brand.cardSurface.copy(alpha = 0.92f))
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
                    containerColor = brand.cardSurface,
                    contentColor = brand.accentPrimary
                ) {
                    listOf("12 Categories", "Rankings", "History & Convert").forEachIndexed { idx, title ->
                        Tab(
                            selected = activeSection == idx,
                            onClick = { activeSection = idx },
                            text = {
                                Text(
                                    title,
                                    color = if (activeSection == idx) brand.accentPrimary else brand.inkSecondary,
                                    fontWeight = if (activeSection == idx) FontWeight.ExtraBold else FontWeight.Medium,
                                    fontSize = 13.sp
                                )
                            }
                        )
                    }
                }

                when (activeSection) {
                    0 -> {
                        // Recipient Selector with Real-Time Lala ID Lookup
                        OutlinedTextField(
                            value = recipientSearchQuery,
                            onValueChange = { recipientSearchQuery = it },
                            placeholder = {
                                Text(
                                    "Find recipient by Lala ID (e.g. 20052849) or Name",
                                    color = OnDarkMuted,
                                    fontSize = 12.5.sp
                                )
                            },
                            singleLine = true,
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = {
                                when {
                                    searchingRecipient -> CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = ChampagneGold
                                    )
                                    recipientSearchQuery.isNotEmpty() -> IconButton(
                                        onClick = { recipientSearchQuery = "" }
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear", tint = OnDarkMuted, modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = brand.accentPrimary,
                                unfocusedBorderColor = brand.cardBorder,
                                focusedTextColor = brand.inkPrimary,
                                unfocusedTextColor = brand.inkPrimary,
                                focusedContainerColor = brand.cardSurface,
                                unfocusedContainerColor = brand.cardSurface
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .testTag("gift_center_recipient_id_search")
                        )

                        val candidates = remember(publicProfiles, searchedRecipients, recipientSearchQuery, selfRecipient) {
                            val local = (listOf(selfRecipient) + publicProfiles.filter { it.userId != selfRecipient.userId })
                            val q = recipientSearchQuery.trim()
                            if (q.isBlank()) local
                            else GlobalUserSearchStore.rankPublicProfilesByQuery(
                                (searchedRecipients + local).distinctBy { it.userId },
                                q
                            )
                        }
                        if (selectedRecipient == null && candidates.isNotEmpty()) {
                            selectedRecipient = candidates.first()
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                Text(
                                    "Send To:",
                                    color = brand.inkMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                            items(candidates, key = { it.userId }) { person ->
                                val picked = selectedRecipient?.userId == person.userId
                                FilterChip(
                                    selected = picked,
                                    onClick = { selectedRecipient = person },
                                    label = {
                                        val idSuffix = if (person.lalaId.isNotBlank()) " (${person.lalaId})" else ""
                                        Text(
                                            person.displayName + idSuffix,
                                            maxLines = 1
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = brand.accentPrimary,
                                        selectedLabelColor = Color.White,
                                        containerColor = brand.cardSurface,
                                        labelColor = brand.inkSecondary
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
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (active) brand.accentPrimary else brand.cardSurface,
                                    border = BorderStroke(1.dp, if (active) brand.gold else brand.cardBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable { selectedCategory = cat }
                                ) {
                                    Text(
                                        cat,
                                        color = if (active) Color.White else brand.inkSecondary,
                                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        // Distribution Ratio Transparency Banner
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = brand.subtleSurface,
                            border = BorderStroke(1.dp, brand.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                "Gift Split: ${appSettings.receiverRewardPercent}% Receiver Reward • ${appSettings.platformSharePercent}% Platform Share • +${appSettings.defaultAgencyCommission}% Separate Agency Commission",
                                color = brand.accentPrimary,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }

                        // Luminous Gifts Grid
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(categoryGifts, key = { it.id }) { gift ->
                                val isSelected = selectedGift?.id == gift.id
                                val cardScale by animateFloatAsState(
                                    targetValue = if (isSelected) 1.025f else 1f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "gift_card_scale"
                                )
                                val tierTint = when {
                                    gift.coinCost >= 50000 -> Color(0xFFF59E0B)
                                    gift.coinCost >= 10000 -> brand.accentSecondary
                                    gift.coinCost >= 1000 -> brand.accentPrimary
                                    else -> Color(0xFF0EA5E9)
                                }
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (isSelected) brand.subtleSurface else brand.cardSurface,
                                    border = BorderStroke(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) brand.gold else brand.cardBorder
                                    ),
                                    shadowElevation = if (isSelected) 6.dp else 1.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .scale(cardScale)
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { selectedGift = gift }
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        if (isSelected) {
                                            Surface(
                                                shape = CircleShape,
                                                color = brand.gold,
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(8.dp)
                                                    .size(20.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Selected",
                                                    tint = Color(0xFF1A102B),
                                                    modifier = Modifier.padding(3.dp)
                                                )
                                            }
                                        }
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 14.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(64.dp)
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .background(
                                                        Brush.radialGradient(
                                                            listOf(
                                                                tierTint.copy(alpha = 0.28f),
                                                                tierTint.copy(alpha = 0.06f)
                                                            )
                                                        )
                                                    )
                                                    .border(
                                                        1.dp,
                                                        tierTint.copy(alpha = 0.35f),
                                                        RoundedCornerShape(18.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(gift.emoji, fontSize = 34.sp)
                                            }
                                            Text(
                                                gift.name,
                                                color = brand.inkPrimary,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 13.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!gift.effectLabel.isNullOrBlank()) {
                                                Text(
                                                    gift.effectLabel,
                                                    color = tierTint,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = brand.gold.copy(alpha = 0.16f),
                                                border = BorderStroke(0.8.dp, brand.gold.copy(alpha = 0.45f))
                                            ) {
                                                Text(
                                                    "🪙 ${gift.coinCost}",
                                                    color = if (brand.isDark) brand.gold else Color(0xFFB45309),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Bottom Send Dock
                        Surface(
                            color = brand.cardSurface,
                            border = BorderStroke(1.dp, brand.cardBorder),
                            shadowElevation = 6.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(1, 10, 66, 99).forEach { q ->
                                    val pickedQty = quantity == q
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (pickedQty) brand.accentPrimary else brand.subtleSurface,
                                        border = BorderStroke(1.dp, if (pickedQty) brand.gold else brand.cardBorder),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { quantity = q }
                                    ) {
                                        Text(
                                            "x$q",
                                            color = if (pickedQty) Color.White else brand.inkPrimary,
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
                                        if (gift != null && recipient != null && !isSendingGift) {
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
                                    enabled = gift != null && recipient != null && !isSendingGift,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = brand.accentPrimary, contentColor = Color.White),
                                    modifier = Modifier.testTag("gift_center_send_btn")
                                ) {
                                    if (isSendingGift) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = Color.White
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("Sending...", fontWeight = FontWeight.ExtraBold)
                                    } else {
                                        Text(
                                            if (gift != null) "Send (${gift.coinCost * quantity})" else "Select Gift",
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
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
                                Text("Recent Gift History (${transactions.size})", color = brand.inkPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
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
                                        color = brand.cardSurface,
                                        border = BorderStroke(1.dp, brand.cardBorder)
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
                                                    color = brand.inkPrimary,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp
                                                )
                                                Text(
                                                    "Receiver +${tx.receiverRewardPoints} pts • Platform ${tx.platformShareCoins} • Agency +${tx.agencyCommissionPoints} (${tx.agencyCommissionRate}%)",
                                                    color = brand.inkMuted,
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
}


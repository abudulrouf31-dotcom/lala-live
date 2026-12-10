package com.example.ui.game

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.UserProfile
import com.example.data.game.FruitRollerEngine
import com.example.data.game.FruitRoundPhase
import com.example.data.game.SpecialLuckMode
import com.example.viewmodel.FruitRollerViewModel
import kotlinx.coroutines.delay

/**
 * Complete native in-app FRUIT ROLLER real-time multiplayer coin game screen.
 * Features instant optimistic bet numbering, large animated WIN/LOSS overlays,
 * Hot/Cold fruit trends, live Table Pot, Win Streak & Session P/L HUD,
 * Double (2x), Repeat Bet, Auto-Bet, tactile haptics, and direct Coin Wallet sync.
 */
@Composable
fun FruitRollerScreen(
    viewModel: FruitRollerViewModel,
    userProfile: UserProfile,
    onBack: () -> Unit,
    onOpenBuyCoins: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current

    var showRankDialog by remember { mutableStateOf(false) }
    var showRecordsDialog by remember { mutableStateOf(false) }
    var showRulesDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    LaunchedEffect(userProfile.userId, userProfile.displayName, userProfile.avatarUri) {
        if (userProfile.userId.isNotBlank()) {
            viewModel.attachSession(userProfile)
        }
    }
    LaunchedEffect(userProfile) {
        if (userProfile.userId.isNotBlank()) {
            viewModel.syncProfile(userProfile)
        }
    }
    DisposableEffect(Unit) {
        onDispose { viewModel.detachSession() }
    }

    // Haptic buzz when WIN overlay lands
    LaunchedEffect(uiState.showWinOverlay, uiState.lastSettlement?.roundId) {
        if (uiState.showWinOverlay && (uiState.lastSettlement?.totalPayoutCoins ?: 0L) > 0L) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    // Auto-clear transient status/error toast after 2.6 seconds
    LaunchedEffect(uiState.statusBanner, uiState.errorBanner) {
        if (uiState.statusBanner != null || uiState.errorBanner != null) {
            delay(2600L)
            viewModel.clearBanners()
        }
    }

    val rawBalance = if (uiState.config.stagingTestMode) {
        uiState.stagingTestBalance
    } else {
        uiState.liveWalletCoins ?: userProfile.coinsBalance
    }
    val effectiveBalance = (rawBalance - uiState.pendingBetCoinsDelta).coerceAtLeast(0L)
    val displayRound = uiState.activeRoundResult ?: uiState.resolvedRoundForDisplay
    val myTotalBetThisRound = uiState.userBetsByFruit.values.sum()
    val fruitMap = uiState.config.fruits.associateBy { it.id }
    val chipScrollState = rememberScrollState()
    val bettingOpenNow = uiState.roundWindow.phase == FruitRoundPhase.BETTING &&
        uiState.config.enabled &&
        uiState.config.bettingEnabled &&
        !uiState.config.maintenanceMode

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF280D04), FrBgWarm, Color(0xFF220B03), FrBgDark)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Top Navigation Bar + Fruit Roller Branding + Coin Wallet Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF4B1E08))
                            .border(1.dp, FrGoldPrimary.copy(alpha = 0.6f), CircleShape)
                            .testTag("fruit_roller_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = FrGoldLight
                        )
                    }
                    Image(
                        painter = painterResource(id = R.drawable.img_fruit_roller_logo_1796835582156),
                        contentDescription = "Fruit Roller Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.2.dp, FrGoldLight, RoundedCornerShape(10.dp))
                    )
                    Column {
                        Text(
                            text = "FRUIT ROLLER",
                            color = FrGoldLight,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.8.sp
                        )
                        Text(
                            text = if (uiState.config.stagingTestMode) "STAGING TEST COINS" else "LIVE MULTIPLAYER",
                            color = if (uiState.config.stagingTestMode) Color(0xFF38BDF8) else Color(0xFF4ADE80),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Live Balance + Buy Coins (or Refill in Staging Mode) Pill
                Surface(
                    modifier = Modifier
                        .clickable {
                            if (uiState.config.stagingTestMode) {
                                viewModel.refillStagingTestCoins(userProfile)
                            } else {
                                onOpenBuyCoins()
                            }
                        }
                        .testTag("fruit_roller_top_balance_btn"),
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF4C1F0A),
                    border = BorderStroke(1.5.dp, FrGoldPrimary)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MonetizationOn,
                            contentDescription = "Coins",
                            tint = FrGoldPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = FruitRollerEngine.formatCompactCoins(effectiveBalance),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(if (uiState.config.stagingTestMode) Color(0xFF0284C7) else Color(0xFF16A34A)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = if (uiState.config.stagingTestMode) "Refill Test Coins" else "Buy Coins",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            // 2. Main Playfield
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Spacer(Modifier.height(1.dp))

                // TOP5 Players + Active Count + Records / Rules / Sound Header Bar
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF4A1D08).copy(alpha = 0.92f),
                    border = BorderStroke(1.2.dp, FrGoldPrimary.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF2B0E03),
                            border = BorderStroke(1.dp, FrGoldLight)
                        ) {
                            Text(
                                text = "TOP5",
                                color = FrGoldLight,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val topList = uiState.topFivePlayers.take(5)
                            if (topList.isEmpty()) {
                                PlayerAvatarSmall(userProfile.avatarUri.orEmpty(), userProfile.displayName, size = 30.dp)
                            } else {
                                topList.forEach { p ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.width(34.dp)
                                    ) {
                                        PlayerAvatarSmall(p.avatarUri, p.displayName, size = 26.dp)
                                        Text(
                                            text = FruitRollerEngine.formatCompactCoins(
                                                if (p.sessionWonCoins > 0L) p.sessionWonCoins else p.sessionBetCoins
                                            ),
                                            color = FrGoldLight,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = Color(0xFF6B2F0C),
                            border = BorderStroke(1.dp, FrGoldPrimary)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Groups,
                                    contentDescription = "Active Players",
                                    tint = FrGoldLight,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${uiState.activePlayersCount}",
                                    color = Color.White,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        TopGoldSquareBtn(
                            icon = Icons.Rounded.Assignment,
                            contentDescription = "My Records",
                            testTag = "fruit_records_btn",
                            onClick = { showRecordsDialog = true }
                        )
                        TopGoldSquareBtn(
                            icon = Icons.Rounded.HelpOutline,
                            contentDescription = "Game Rules",
                            testTag = "fruit_rules_btn",
                            onClick = { showRulesDialog = true }
                        )
                        TopGoldSquareBtn(
                            icon = if (uiState.soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = if (uiState.soundEnabled) "Mute Sound" else "Enable Sound",
                            testTag = "fruit_sound_btn",
                            onClick = { viewModel.toggleSound() }
                        )
                    }
                }

                // Trophy Rank Button + "New:" Recent Results Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .size(44.dp)
                            .clickable { showRankDialog = true }
                            .testTag("fruit_rank_trophy_btn"),
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF7C1C3E),
                        border = BorderStroke(1.5.dp, FrGoldLight)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = "Winners Leaderboard",
                                tint = FrGoldLight,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { showHistoryDialog = true }
                            .testTag("fruit_recent_results_strip"),
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xFF102A26),
                        border = BorderStroke(1.5.dp, FrGoldPrimary)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "New:",
                                color = FrGoldLight,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black
                            )
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (uiState.recentRounds.isEmpty()) {
                                    Text(
                                        text = "Live results appear here...",
                                        color = Color.White.copy(alpha = 0.65f),
                                        fontSize = 11.sp
                                    )
                                } else {
                                    uiState.recentRounds.take(10).forEach { round ->
                                        val isSpecial = round.parsedSpecialMode != SpecialLuckMode.NONE
                                        Row(
                                            modifier = if (isSpecial) {
                                                Modifier
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(
                                                        if (round.parsedSpecialMode == SpecialLuckMode.SUPER_LUCK) {
                                                            FrPurpleLuck.copy(alpha = 0.35f)
                                                        } else {
                                                            FrCyanLuck.copy(alpha = 0.35f)
                                                        }
                                                    )
                                                    .border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                                                    .padding(horizontal = 3.dp, vertical = 2.dp)
                                            } else Modifier,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            round.winningFruitIds.forEach { fid ->
                                                FruitVisualBadge(slot = fruitMap[fid], size = 22.dp)
                                            }
                                        }
                                    }
                                }
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "More History",
                                tint = FrGoldLight,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Live Arena HUD: Table Pot | Hot & Cold Trends | Win Streak & Session P/L
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Live Round Table Pot
                    HudChipPill(
                        text = "Pot: ${FruitRollerEngine.formatCompactCoins(uiState.totalTablePotCoins)}",
                        textColor = FrGoldLight,
                        bgColor = Color(0xFF3E1807),
                        borderColor = FrGoldPrimary
                    )
                    // Hot fruits from recent real rounds
                    if (uiState.hotFruitIds.isNotEmpty()) {
                        val hotIcons = uiState.hotFruitIds.mapNotNull { fruitMap[it]?.emoji }.joinToString("")
                        HudChipPill(
                            text = "Hot $hotIcons",
                            textColor = Color(0xFFFCA5A5),
                            bgColor = Color(0xFF450A0A),
                            borderColor = Color(0xFFEF4444)
                        )
                    }
                    // Cold fruits from recent real rounds
                    if (uiState.coldFruitIds.isNotEmpty()) {
                        val coldIcons = uiState.coldFruitIds.mapNotNull { fruitMap[it]?.emoji }.joinToString("")
                        HudChipPill(
                            text = "Cold $coldIcons",
                            textColor = Color(0xFFBAE6FD),
                            bgColor = Color(0xFF0C2D48),
                            borderColor = Color(0xFF38BDF8)
                        )
                    }
                    // Win Streak pill
                    if (uiState.winStreak > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF9A3412),
                            border = BorderStroke(1.dp, FrGoldLight)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalFireDepartment,
                                    contentDescription = null,
                                    tint = FrGoldLight,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "${uiState.winStreak} Streak",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                    // Session Net Profit/Loss pill
                    if (uiState.sessionNetProfitCoins != 0L) {
                        val positive = uiState.sessionNetProfitCoins > 0L
                        HudChipPill(
                            text = "Session: ${if (positive) "+" else ""}${FruitRollerEngine.formatCompactCoins(uiState.sessionNetProfitCoins)}",
                            textColor = if (positive) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
                            bgColor = if (positive) Color(0xFF0B3A21) else Color(0xFF3E0A16),
                            borderColor = if (positive) Color(0xFF22C55E) else Color(0xFFFB7185)
                        )
                    }
                }

                // Maintenance / Disabled Notice (if Admin toggled)
                if (!uiState.config.enabled || uiState.config.maintenanceMode) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF7F1D1D),
                        border = BorderStroke(1.5.dp, FrGoldPrimary)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Build, contentDescription = null, tint = FrGoldLight)
                            Text(
                                text = if (!uiState.config.enabled) "Fruit Roller is temporarily disabled by Admin."
                                else uiState.config.maintenanceMessage,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Centerpiece Oval Fruit Roller Turntable
                FruitRollerTurntable(
                    config = uiState.config,
                    window = uiState.roundWindow,
                    activePointerIndices = uiState.activePointerIndices,
                    winningFruitIds = displayRound?.winningFruitIds.orEmpty(),
                    showWinOverlay = uiState.showWinOverlay,
                    specialModeBanner = uiState.specialModeBanner,
                    focusedFruitId = uiState.focusedFruitId,
                    userBetsByFruit = uiState.userBetsByFruit,
                    tableBetsByFruit = uiState.tableBetsByFruit,
                    lastBetPopEvent = uiState.lastBetPopEvent,
                    onFruitTap = { fruitId ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.placeBetOnFruit(fruitId, userProfile)
                    }
                )

                // FULL-WIDTH LIVE FRUIT PATTERN / HISTORY LINE DIRECTLY BELOW THE GAME
                FruitRollerBottomPatternStrip(
                    recentRounds = uiState.recentRounds,
                    config = uiState.config,
                    onOpenFullHistory = { showHistoryDialog = true }
                )

                // Transparent Pre-Bet Payout Breakdown & Live Round Bet Summary Bar
                uiState.focusedBreakdown?.let { b ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF2E1206).copy(alpha = 0.94f),
                        border = BorderStroke(1.dp, FrGoldPrimary.copy(alpha = 0.48f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${b.fruitName} • Chip ${FruitRollerEngine.formatCompactCoins(b.betAmount)}",
                                    color = FrGoldLight,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "My Round Bet: ${FruitRollerEngine.formatCompactCoins(myTotalBetThisRound)}",
                                    color = if (myTotalBetThisRound > 0L) Color(0xFF4ADE80) else Color(0xFFA7F3D0),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Win Prob: ${FruitRollerEngine.formatDecimal(b.winProbabilityPercent)}%",
                                    color = Color(0xFF93C5FD),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Payout: x${FruitRollerEngine.formatDecimal(b.effectiveMultiplier)}",
                                    color = FrGoldLight,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Profit: +${FruitRollerEngine.formatCompactCoins(b.netProfitCoins)}",
                                    color = Color(0xFF4ADE80),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Return: ${FruitRollerEngine.formatCompactCoins(b.totalReturnCoins)}",
                                    color = Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            }

            // 3. Bottom Gold Betting Dock: Balance | < Chips > | 2x / Repeat / Auto
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF542009),
                border = BorderStroke(1.5.dp, FrGoldPrimary)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Top quick-action strip: 2x Double | Repeat | Auto-Bet
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val canDouble = bettingOpenNow && myTotalBetThisRound > 0L && !uiState.isPlacingBet
                        val canRepeat = bettingOpenNow && uiState.previousRoundUserBets.isNotEmpty() && !uiState.isPlacingBet

                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.doubleCurrentRoundBets(userProfile)
                            },
                            enabled = canDouble,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFD97706),
                                disabledContainerColor = Color(0xFF3B1E10)
                            ),
                            shape = RoundedCornerShape(11.dp),
                            border = BorderStroke(1.dp, if (canDouble) FrGoldLight else Color.White.copy(alpha = 0.2f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(0.85f)
                                .height(34.dp)
                                .testTag("fruit_double_bet_btn")
                        ) {
                            Text("2x Double", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }

                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.repeatPreviousRoundBet(userProfile)
                            },
                            enabled = canRepeat,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF16A34A),
                                disabledContainerColor = Color(0xFF3B1E10)
                            ),
                            shape = RoundedCornerShape(11.dp),
                            border = BorderStroke(1.dp, if (canRepeat) FrGoldLight else Color.White.copy(alpha = 0.2f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .testTag("fruit_repeat_bet_btn")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Repeat", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                        }

                        Button(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.toggleAutoBet()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.autoBetEnabled) Color(0xFF7C3AED) else Color(0xFF2B1004)
                            ),
                            shape = RoundedCornerShape(11.dp),
                            border = BorderStroke(1.2.dp, if (uiState.autoBetEnabled) FrGoldLight else FrGoldPrimary.copy(alpha = 0.55f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .weight(0.9f)
                                .height(34.dp)
                                .testTag("fruit_auto_bet_btn")
                        ) {
                            Icon(Icons.Rounded.Autorenew, contentDescription = null, tint = FrGoldLight, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = if (uiState.autoBetEnabled) "Auto ON" else "Auto",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }

                    // Bottom chips carousel + C+ Balance button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .clickable {
                                    if (uiState.config.stagingTestMode) {
                                        viewModel.refillStagingTestCoins(userProfile)
                                    } else {
                                        onOpenBuyCoins()
                                    }
                                }
                                .testTag("fruit_dock_balance_btn"),
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF2B1004),
                            border = BorderStroke(1.2.dp, FrGoldLight)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (uiState.config.stagingTestMode) "TEST+" else "COINS+",
                                    color = FrGoldLight,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = FruitRollerEngine.formatCompactCoins(effectiveBalance),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = null,
                            tint = FrGoldLight.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(chipScrollState),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            uiState.config.availableChips.forEach { chip ->
                                PokerChipButton(
                                    amount = chip,
                                    selected = uiState.selectedChip == chip,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.selectChip(chip)
                                    }
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = FrGoldLight.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // ALWAYS-VISIBLE FLOATING TOP TOAST (Bet Placed / Error — never hidden below scroll fold!)
        val toastText = uiState.errorBanner ?: uiState.statusBanner
        AnimatedVisibility(
            visible = toastText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp, start = 18.dp, end = 18.dp)
        ) {
            if (toastText != null) {
                val isError = uiState.errorBanner != null
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isError) Color(0xEB991B1B) else Color(0xEB15803D),
                    border = BorderStroke(1.4.dp, if (isError) Color(0xFFFCA5A5) else FrGoldLight),
                    shadowElevation = 10.dp
                ) {
                    Text(
                        text = toastText,
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // LARGE DRAMATIC "WIN!" / "LOSS" OVERLAY DURING AWARDING PHASE
        val showResultPopup = uiState.showWinOverlay &&
            uiState.resultPopupDismissedForRoundId != uiState.roundWindow.roundId
        FruitRollerResultBannerOverlay(
            visible = showResultPopup,
            round = displayRound,
            settlement = uiState.lastSettlement,
            config = uiState.config,
            winStreak = uiState.winStreak,
            onDismiss = { viewModel.dismissResultPopup() }
        )
    }

    // Modals
    if (showRankDialog) {
        FruitRollerRankDialog(
            leaderboard = uiState.leaderboard,
            myProfile = userProfile,
            onDismiss = { showRankDialog = false }
        )
    }
    if (showRecordsDialog) {
        FruitRollerRecordsDialog(
            userBets = uiState.userBetHistory,
            userPayouts = uiState.userPayoutHistory,
            config = uiState.config,
            onDismiss = { showRecordsDialog = false }
        )
    }
    if (showRulesDialog) {
        FruitRollerRulesDialog(
            config = uiState.config,
            onDismiss = { showRulesDialog = false }
        )
    }
    if (showHistoryDialog) {
        FruitRollerRoundHistoryDialog(
            recentRounds = uiState.recentRounds,
            config = uiState.config,
            onDismiss = { showHistoryDialog = false }
        )
    }
    if (uiState.showInsufficientCoinsDialog) {
        FruitRollerInsufficientCoinsDialog(
            currentBalance = effectiveBalance,
            onBuyCoins = {
                viewModel.dismissInsufficientCoinsDialog()
                onOpenBuyCoins()
            },
            onDismiss = { viewModel.dismissInsufficientCoinsDialog() }
        )
    }
}

@Composable
private fun HudChipPill(
    text: String,
    textColor: Color,
    bgColor: Color,
    borderColor: Color
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f))
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun TopGoldSquareBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(36.dp)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(9.dp),
        color = Color(0xFFB45309),
        border = BorderStroke(1.2.dp, FrGoldLight)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color(0xFFFFFBEB),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

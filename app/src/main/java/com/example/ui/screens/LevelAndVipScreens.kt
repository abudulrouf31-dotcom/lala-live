package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.UserProfile
import com.example.data.level.*
import com.example.ui.components.CompactCharmLevelBadge
import com.example.ui.components.CompactLevelBadge
import com.example.ui.components.CompactVipTierBadge
import com.example.ui.components.LevelEntryRibbonStrip
import com.example.ui.components.LevelTierEmblemCircle
import java.text.NumberFormat
import java.util.Locale

private fun formatCoins(v: Long): String = NumberFormat.getNumberInstance(Locale.US).format(v)

private enum class MyLevelSubRoute { MAIN, DESCRIPTION, WEALTH_TABLE, CHARM_TABLE }

/**
 * Redesigned LALA LIVE "My level" Screen (Wealth level + Charm level).
 * Features glowing spotlight stage pedestal, unified Wealth/Charm badges, live progress bar,
 * all 10 interactive Wealth privileges & modals, Level description, full Lv.0–Lv.150+ Upgrade Table,
 * and direct CEO configuration editor when signed in as CEO.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LevelGalleryScreen(
    profile: UserProfile?,
    levelConfig: LevelConfig,
    myHostRecord: HostRecord?,
    myAgentProfile: AgentProfile?,
    onBack: () -> Unit,
    isCeo: Boolean = false,
    onPublishLevelConfig: ((LevelConfig, String) -> Unit)? = null,
    onOpenCustomerService: (() -> Unit)? = null
) {
    val wealthThresholds = remember(levelConfig.thresholds, levelConfig.wealthThresholds) {
        levelConfig.effectiveWealthThresholds()
    }
    val charmThresholds = remember(levelConfig.charmThresholds) {
        levelConfig.effectiveCharmThresholds()
    }

    val wealthExp = (profile?.totalGiftedCoins ?: 0L).coerceAtLeast(0L)
    val wealthProg = remember(wealthExp, wealthThresholds) {
        LevelProgressionEngine.calculateWealthProgress(wealthExp, wealthThresholds)
    }
    val displayWealthLevel = maxOf(wealthProg.level, (profile?.userLevel ?: 0).coerceAtLeast(0))

    val charmExp = maxOf(
        profile?.totalEarnedDiamonds ?: 0L,
        profile?.rewardPointsBalance ?: 0L
    ).coerceAtLeast(0L)
    val charmProg = remember(charmExp, charmThresholds) {
        LevelProgressionEngine.calculateCharmProgress(charmExp, charmThresholds)
    }
    val displayCharmLevel = maxOf(charmProg.level, (profile?.charmLevel ?: 0).coerceAtLeast(0))

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Wealth level, 1 = Charm level
    var subRoute by remember { mutableStateOf(MyLevelSubRoute.MAIN) }
    var activeModal by remember { mutableStateOf<MyLevelPrivilegeType?>(null) }
    var showCeoManager by remember { mutableStateOf(false) }

    when (subRoute) {
        MyLevelSubRoute.DESCRIPTION -> {
            LevelDescriptionSubScreen(
                onOpenWealthUpgradeTable = { subRoute = MyLevelSubRoute.WEALTH_TABLE },
                onOpenCharmUpgradeTable = { subRoute = MyLevelSubRoute.CHARM_TABLE },
                onBack = { subRoute = MyLevelSubRoute.MAIN }
            )
            return
        }
        MyLevelSubRoute.WEALTH_TABLE -> {
            LevelUpgradeTableSubScreen(
                isCharmTable = false,
                thresholds = wealthThresholds,
                currentUserLevel = displayWealthLevel,
                onBack = { subRoute = MyLevelSubRoute.DESCRIPTION }
            )
            return
        }
        MyLevelSubRoute.CHARM_TABLE -> {
            LevelUpgradeTableSubScreen(
                isCharmTable = true,
                thresholds = charmThresholds,
                currentUserLevel = displayCharmLevel,
                onBack = { subRoute = MyLevelSubRoute.DESCRIPTION }
            )
            return
        }
        MyLevelSubRoute.MAIN -> Unit
    }

    val isCharm = selectedTab == 1
    val activeLevel = if (isCharm) displayCharmLevel else displayWealthLevel
    val activeProg = if (isCharm) charmProg else wealthProg
    val activeThresholds = if (isCharm) charmThresholds else wealthThresholds
    val nextLevelNum = (activeLevel + 1).coerceAtMost(activeThresholds.lastIndex)
    val remainingToNext = if (activeLevel >= activeThresholds.lastIndex) {
        0L
    } else if (activeLevel == activeProg.level) {
        activeProg.remainingToNext
    } else {
        (activeThresholds[nextLevelNum] - (if (isCharm) charmExp else wealthExp)).coerceAtLeast(0L)
    }
    val progressFrac = if (activeLevel >= activeThresholds.lastIndex) {
        1f
    } else if (activeLevel == activeProg.level) {
        activeProg.progressFraction
    } else {
        0.5f
    }

    val displayName = profile?.displayName?.ifBlank { "LALA Member" } ?: "LALA Member"
    val nextWealthTier = LevelProgressionEngine.nextWealthTierLevel(displayWealthLevel) ?: 150
    val nextCharmTier = LevelProgressionEngine.nextCharmTierLevel(displayCharmLevel) ?: 150

    // Count unlocked wealth privileges out of 10
    val unlockedWealthPrivs = remember(displayWealthLevel, levelConfig.vehicleLv31MinLevel) {
        var count = 0
        if (displayWealthLevel >= 1) count += 4 // Badge, Upgrade notice, Top rank, Entry animation
        if (displayWealthLevel >= 1) count += 3 // Livestream Mic, Start party, Start livestream
        if (displayWealthLevel >= 3) count += 1 // Exclusive gifts
        if (displayWealthLevel >= 10) count += 1 // Exclusive customer service
        if (displayWealthLevel >= levelConfig.vehicleLv31MinLevel) count += 1 // Exclusive vehicle
        count.coerceIn(0, 10)
    }

    val pageBg = if (isCharm) Color(0xFF140B1B) else Color(0xFF140E0B)
    val stageTopBg = if (isCharm) Color(0xFF281239) else Color(0xFF2A1D12)
    val stageGlow = if (isCharm) Color(0xFFD946EF) else Color(0xFFF5B724)
    val cardBgStart = if (isCharm) Color(0xFF2B1938) else Color(0xFF3E2D22)
    val cardBgEnd = if (isCharm) Color(0xFF22132D) else Color(0xFF2E2119)
    val cardBorder = if (isCharm) Color(0xFF9333EA).copy(alpha = 0.45f) else Color(0xFF9A7B5D).copy(alpha = 0.48f)
    val goldText = if (isCharm) Color(0xFFF5D0FE) else Color(0xFFFCE2B8)
    val mutedWarm = if (isCharm) Color(0xFFC4A7D6) else Color(0xFFC6AE97)

    Scaffold(
        containerColor = pageBg,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("my_level_screen_list"),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Stage: App Bar + Segmented Toggle + Spotlight Pedestal + Progress Bar
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(stageTopBg, if (isCharm) Color(0xFF1D0E29) else Color(0xFF24180F), pageBg)
                            )
                        )
                ) {
                    // Radial spotlight rays canvas behind pedestal
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val cx = size.width / 2f
                        val beamTopY = size.height * 0.14f
                        val podiumY = size.height * 0.72f
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    stageGlow.copy(alpha = 0.30f),
                                    stageGlow.copy(alpha = 0.08f),
                                    Color.Transparent
                                ),
                                center = Offset(cx, podiumY * 0.85f),
                                radius = size.width * 0.65f
                            )
                        )
                        // Subtle light cone
                        val cone = Path().apply {
                            moveTo(cx - size.width * 0.14f, beamTopY)
                            lineTo(cx + size.width * 0.14f, beamTopY)
                            lineTo(cx + size.width * 0.34f, podiumY)
                            lineTo(cx - size.width * 0.34f, podiumY)
                            close()
                        }
                        drawPath(
                            path = cone,
                            brush = Brush.verticalGradient(
                                listOf(stageGlow.copy(alpha = 0.18f), Color.Transparent),
                                startY = beamTopY,
                                endY = podiumY
                            )
                        )
                        // Curved bottom gold/plum horizon line
                        val arcPath = Path().apply {
                            moveTo(0f, size.height - 16f)
                            quadraticTo(cx, size.height + 12f, size.width, size.height - 16f)
                        }
                        drawPath(
                            path = arcPath,
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, stageGlow.copy(alpha = 0.65f), Color.Transparent)
                            ),
                            style = Stroke(width = 2.5f)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Top Navigation Bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.size(48.dp).testTag("level_gallery_back")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Back",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Text(
                                text = "My level",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isCeo && onPublishLevelConfig != null) {
                                    IconButton(
                                        onClick = { showCeoManager = true },
                                        modifier = Modifier.size(44.dp).testTag("my_level_ceo_config_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Settings,
                                            contentDescription = "CEO Level Settings",
                                            tint = Color(0xFFFDE047),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { subRoute = MyLevelSubRoute.DESCRIPTION },
                                    modifier = Modifier.size(48.dp).testTag("my_level_help_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.HelpOutline,
                                        contentDescription = "Level description",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        // Segmented Pill Toggle: Wealth level | Charm level
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.11f),
                            border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.15f))
                        ) {
                            Row(modifier = Modifier.padding(3.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (!isCharm) Brush.horizontalGradient(listOf(Color(0xFFFCE2B0), Color(0xFFF5D194)))
                                            else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                        )
                                        .clickable { selectedTab = 0 }
                                        .padding(horizontal = 20.dp, vertical = 8.dp)
                                        .testTag("level_tab_user"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Wealth level",
                                        color = if (!isCharm) Color(0xFF3E240D) else Color.White.copy(alpha = 0.72f),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (isCharm) Brush.horizontalGradient(listOf(Color(0xFFF5D0FE), Color(0xFFE879F9)))
                                            else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                        )
                                        .clickable { selectedTab = 1 }
                                        .padding(horizontal = 20.dp, vertical = 8.dp)
                                        .testTag("level_tab_charm"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Charm level",
                                        color = if (isCharm) Color(0xFF3B0764) else Color.White.copy(alpha = 0.72f),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(22.dp))

                        // Spotlight Podium + Circular Avatar + Overlapping Unified Badge
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            // Illuminated Pedestal Disc under avatar
                            Canvas(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .width(170.dp)
                                    .height(48.dp)
                            ) {
                                // Pedestal body
                                drawOval(
                                    brush = Brush.verticalGradient(
                                        listOf(stageGlow.copy(alpha = 0.48f), Color.Transparent)
                                    ),
                                    topLeft = Offset(size.width * 0.12f, size.height * 0.35f),
                                    size = Size(size.width * 0.76f, size.height * 0.65f)
                                )
                                // Glowing top disc
                                drawOval(
                                    brush = Brush.radialGradient(
                                        listOf(Color.White.copy(alpha = 0.85f), stageGlow.copy(alpha = 0.72f), Color.Transparent)
                                    ),
                                    topLeft = Offset(size.width * 0.14f, size.height * 0.12f),
                                    size = Size(size.width * 0.72f, size.height * 0.42f)
                                )
                            }

                            // User Avatar + overlapping badge
                            Box(contentAlignment = Alignment.BottomCenter) {
                                Box(
                                    modifier = Modifier
                                        .padding(bottom = 10.dp)
                                        .size(86.dp)
                                        .clip(CircleShape)
                                        .border(2.5.dp, Color.White.copy(alpha = 0.9f), CircleShape)
                                        .background(Color(0xFF2B2138)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!profile?.avatarUri.isNullOrBlank()) {
                                        AsyncImage(
                                            model = profile?.avatarUri,
                                            contentDescription = displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Text(
                                            text = displayName.take(1).uppercase(),
                                            color = Color.White,
                                            fontSize = 30.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                                // Unified Badge centered overlapping bottom of avatar
                                if (isCharm) {
                                    CompactCharmLevelBadge(level = displayCharmLevel)
                                } else {
                                    CompactLevelBadge(
                                        level = displayWealthLevel,
                                        customArtworkUrl = levelConfig.customBadgeUrls[displayWealthLevel.toString()]
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))

                        // Sleek Progress Bar with Endpoint Dots
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.18f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(progressFrac.coerceIn(0.04f, 1f))
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (isCharm) Brush.horizontalGradient(listOf(Color(0xFFEC4899), Color(0xFFF5D0FE)))
                                            else Brush.horizontalGradient(listOf(Color(0xFFFF7A18), Color(0xFFFDE047)))
                                        )
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.72f))
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        // Progress Labels: Lv: X | To level up still need N | Lv: X+1
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Lv: $activeLevel",
                                color = goldText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            val pctValue = if (activeLevel >= activeThresholds.lastIndex) 100 else (progressFrac * 100f).toInt().coerceIn(0, 100)
                            Text(
                                text = if (activeLevel >= activeThresholds.lastIndex) {
                                    "100% • Max Level Lv.$activeLevel"
                                } else {
                                    "$pctValue% • Need ${formatCoins(remainingToNext)} to Lv.${activeLevel + 1}"
                                },
                                color = mutedWarm,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Lv: $nextLevelNum",
                                color = goldText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(Modifier.height(16.dp))
                    }
                }
            }

            // Privileges Section Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Upgrade to unlock the following privileges",
                        color = goldText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (isCharm) "(1/1)" else "($unlockedWealthPrivs/10)",
                        color = mutedWarm,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (isCharm) {
                // Charm Tab Privilege Card (1/1): Charm Level Badge
                item {
                    LuxuryPrivilegeRowCard(
                        title = "Level badge",
                        bgStart = cardBgStart,
                        bgEnd = cardBgEnd,
                        borderColor = cardBorder,
                        titleColor = goldText,
                        testTag = "priv_card_charm_badge",
                        onClick = { activeModal = MyLevelPrivilegeType.LEVEL_BADGE }
                    ) {
                        CompactCharmLevelBadge(level = displayCharmLevel.coerceAtLeast(1))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("»»»»", color = mutedWarm.copy(alpha = 0.65f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Reaching Lv.$nextCharmTier\nwill level up",
                                color = mutedWarm,
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                        CompactCharmLevelBadge(level = nextCharmTier)
                    }
                }
                // Quick Upgrade Table button for Charm
                item {
                    LuxuryPrivilegeRowCard(
                        title = "Charm Upgrade Table",
                        bgStart = cardBgStart,
                        bgEnd = cardBgEnd,
                        borderColor = cardBorder,
                        titleColor = goldText,
                        testTag = "priv_card_charm_table",
                        onClick = { subRoute = MyLevelSubRoute.CHARM_TABLE }
                    ) {
                        Text(
                            text = "Lv.0 – Lv.${charmThresholds.lastIndex}  ›",
                            color = Color(0xFFF5D0FE),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                // 1. Level badge
                item {
                    LuxuryPrivilegeRowCard(
                        title = "Level badge",
                        bgStart = cardBgStart,
                        bgEnd = cardBgEnd,
                        borderColor = cardBorder,
                        titleColor = goldText,
                        testTag = "priv_card_level_badge",
                        onClick = { activeModal = MyLevelPrivilegeType.LEVEL_BADGE }
                    ) {
                        CompactLevelBadge(level = displayWealthLevel.coerceAtLeast(1))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("»»»»", color = mutedWarm.copy(alpha = 0.65f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Reaching Lv.$nextWealthTier\nwill level up",
                                color = mutedWarm,
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                        CompactLevelBadge(level = nextWealthTier)
                    }
                }

                // 2. Upgrade notification
                item {
                    LuxuryPrivilegeRowCard(
                        title = "Upgrade\nnotification",
                        bgStart = cardBgStart,
                        bgEnd = cardBgEnd,
                        borderColor = cardBorder,
                        titleColor = goldText,
                        testTag = "priv_card_upgrade_notification",
                        onClick = { activeModal = MyLevelPrivilegeType.UPGRADE_NOTIFICATION }
                    ) {
                        LevelTierEmblemCircle(level = displayWealthLevel.coerceAtLeast(1), size = 36.dp)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("»»»»", color = mutedWarm.copy(alpha = 0.65f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Reaching Lv.$nextWealthTier\nwill level up",
                                color = mutedWarm,
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                        LevelTierEmblemCircle(level = nextWealthTier, size = 36.dp)
                    }
                }

                // 3. Top rank
                item {
                    LuxuryPrivilegeIconCard(
                        title = "Top rank",
                        icon = Icons.Rounded.EmojiEvents,
                        bgStart = cardBgStart,
                        bgEnd = cardBgEnd,
                        borderColor = cardBorder,
                        titleColor = goldText,
                        testTag = "priv_card_top_rank",
                        onClick = { activeModal = MyLevelPrivilegeType.TOP_RANK }
                    )
                }

                // 4. Livestream Mic
                item {
                    LuxuryPrivilegeIconCard(
                        title = "Livestream Mic",
                        icon = Icons.Rounded.Mic,
                        bgStart = cardBgStart,
                        bgEnd = cardBgEnd,
                        borderColor = cardBorder,
                        titleColor = goldText,
                        testTag = "priv_card_livestream_mic",
                        onClick = { activeModal = MyLevelPrivilegeType.LIVESTREAM_MIC }
                    )
                }

                // 5. Exclusive gifts
                item {
                    val nextGiftUnlock = listOf(3, 5, 6, 8, 9, 10).firstOrNull { displayWealthLevel < it } ?: 10
                    LuxuryPrivilegeRowCard(
                        title = "Exclusive gifts",
                        bgStart = cardBgStart,
                        bgEnd = cardBgEnd,
                        borderColor = cardBorder,
                        titleColor = goldText,
                        testTag = "priv_card_exclusive_gifts",
                        onClick = { activeModal = MyLevelPrivilegeType.EXCLUSIVE_GIFTS }
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_level_gift_wings_1796229663081),
                            contentDescription = "Lv.3 Winged Heart",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("»»»»", color = mutedWarm.copy(alpha = 0.65f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Reaching Lv.$nextGiftUnlock\nwill level up",
                                color = mutedWarm,
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF4D3729)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🌙", fontSize = 22.sp)
                        }
                    }
                }

                // 6. Start party
                item {
                    LuxuryPrivilegeIconCard(
                        title = "Start party",
                        icon = Icons.Rounded.Groups,
                        bgStart = cardBgStart,
                        bgEnd = cardBgEnd,
                        borderColor = cardBorder,
                        titleColor = goldText,
                        testTag = "priv_card_start_party",
                        onClick = { activeModal = MyLevelPrivilegeType.START_PARTY }
                    )
                }

                // 7. Start livestream
                item {
                    LuxuryPrivilegeIconCard(
                        title = "Start livestream",
                        icon = Icons.Rounded.LiveTv,
                        bgStart = cardBgStart,
                        bgEnd = cardBgEnd,
                        borderColor = cardBorder,
                        titleColor = goldText,
                        testTag = "priv_card_start_livestream",
                        onClick = { activeModal = MyLevelPrivilegeType.START_LIVESTREAM }
                    )
                }

                // 8. Entry animation
                item {
                    LuxuryPrivilegeRowCard(
                        title = "Entry animation",
                        bgStart = cardBgStart,
                        bgEnd = cardBgEnd,
                        borderColor = cardBorder,
                        titleColor = goldText,
                        testTag = "priv_card_entry_animation",
                        onClick = { activeModal = MyLevelPrivilegeType.ENTRY_ANIMATION }
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            LevelEntryRibbonStrip(
                                level = displayWealthLevel.coerceAtLeast(1),
                                displayName = displayName.take(12),
                                compact = true
                            )
                            Text(
                                text = "Reaching Lv.$nextWealthTier will level up",
                                color = mutedWarm,
                                fontSize = 10.sp
                            )
                            LevelEntryRibbonStrip(
                                level = nextWealthTier,
                                displayName = displayName.take(12),
                                compact = true
                            )
                        }
                    }
                }

                // 9. Exclusive customer service
                item {
                    LuxuryPrivilegeIconCard(
                        title = "Exclusive\ncustomer service",
                        icon = Icons.Rounded.SupportAgent,
                        bgStart = cardBgStart,
                        bgEnd = cardBgEnd,
                        borderColor = cardBorder,
                        titleColor = goldText,
                        testTag = "priv_card_customer_service",
                        onClick = { activeModal = MyLevelPrivilegeType.EXCLUSIVE_CUSTOMER_SERVICE }
                    )
                }

                // 10. Exclusive vehicle (3D Golden Motorcycle Lv.31 & 3D Blue Supercar Lv.54)
                item {
                    val thumbRes = if (displayWealthLevel >= levelConfig.vehicleLv54MinLevel) {
                        R.drawable.img_vehicle_blue_supercar_1796229664167
                    } else {
                        R.drawable.img_vehicle_gold_moto_1796229663483
                    }
                    LuxuryPrivilegeRowCard(
                        title = "Exclusive vehicle",
                        bgStart = cardBgStart,
                        bgEnd = cardBgEnd,
                        borderColor = cardBorder,
                        titleColor = goldText,
                        testTag = "priv_card_exclusive_vehicle",
                        onClick = { activeModal = MyLevelPrivilegeType.EXCLUSIVE_VEHICLE }
                    ) {
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Image(
                                painter = painterResource(id = thumbRes),
                                contentDescription = "3D Exclusive Vehicle",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(58.dp, 38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, Color(0xFFFDE68A), RoundedCornerShape(10.dp))
                            )
                            Text(
                                text = "Lv.${levelConfig.vehicleLv31MinLevel} Moto • Lv.${levelConfig.vehicleLv54MinLevel} Car",
                                color = mutedWarm,
                                fontSize = 9.5.sp
                            )
                        }
                    }
                }
            }
        }
    }

    // Active Privilege Preview Modal
    activeModal?.let { modal ->
        MyLevelPrivilegeModal(
            privilege = modal,
            isCharmTab = isCharm,
            currentLevel = activeLevel,
            displayName = displayName,
            levelConfig = levelConfig,
            onOpenCustomerService = onOpenCustomerService,
            onDismiss = { activeModal = null }
        )
    }

    // CEO Mobile Level Config Manager Sheet
    if (showCeoManager && onPublishLevelConfig != null) {
        CeoMobileLevelManagerSheet(
            levelConfig = levelConfig,
            onPublish = onPublishLevelConfig,
            onDismiss = { showCeoManager = false }
        )
    }
}

@Composable
private fun LuxuryPrivilegeRowCard(
    title: String,
    bgStart: Color,
    bgEnd: Color,
    borderColor: Color,
    titleColor: Color,
    testTag: String,
    onClick: () -> Unit,
    trailingContent: @Composable RowScope.() -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = BorderStroke(0.9.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(bgStart, bgEnd)))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                color = titleColor,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 18.sp,
                modifier = Modifier.weight(0.40f)
            )
            Row(
                modifier = Modifier.weight(0.60f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                content = trailingContent
            )
        }
    }
}

@Composable
private fun LuxuryPrivilegeIconCard(
    title: String,
    icon: ImageVector,
    bgStart: Color,
    bgEnd: Color,
    borderColor: Color,
    titleColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    LuxuryPrivilegeRowCard(
        title = title,
        bgStart = bgStart,
        bgEnd = bgEnd,
        borderColor = borderColor,
        titleColor = titleColor,
        testTag = testTag,
        onClick = onClick
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color(0xFF281D15))
                .border(1.dp, Color(0xFFD4AF37).copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = Color(0xFFF6D277),
                modifier = Modifier.size(22.dp)
            )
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

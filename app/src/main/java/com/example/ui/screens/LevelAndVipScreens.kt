package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.VisibilityOff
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
    stealthEntryEnabled: Boolean = false,
    onToggleStealthEntry: (Boolean) -> Unit = {},
    onPurchaseOrRenew: (VipTierConfig) -> Unit,
    onBack: () -> Unit
) {
    val now = remember { System.currentTimeMillis() }
    val activeTier = maxOf(
        VipEngine.effectiveVipTier(membership, now),
        (profile?.vipTier ?: 0).coerceIn(0, 10)
    )
    val daysLeft = VipEngine.remainingDays(membership, now)
    val coinsBalance = profile?.coinsBalance ?: 0
    val tiers = remember(vipConfig.tiers) {
        val base = vipConfig.tiers.sortedBy { it.tier }
        if (base.size >= 10) base else VipEngine.defaultTiers()
    }
    var selectedTierNum by remember(activeTier) {
        mutableIntStateOf(if (activeTier in 1..10) activeTier else 1)
    }
    val selectedTier = remember(tiers, selectedTierNum) {
        tiers.firstOrNull { it.tier == selectedTierNum } ?: tiers.first()
    }
    var pendingPurchase by remember { mutableStateOf<VipTierConfig?>(null) }

    val selectedAccent = Color(selectedTier.accentHex)
    val heroGradient = when (selectedTier.tier) {
        1, 2 -> listOf(Color(0xFF23180E), Color(0xFF4A3118), Color(0xFF1A1412))
        3, 4 -> listOf(Color(0xFF0E233A), Color(0xFF1D4D7A), Color(0xFF0E1525))
        5, 6 -> listOf(Color(0xFF0D2E27), Color(0xFF145368), Color(0xFF131325))
        7, 8 -> listOf(Color(0xFF3A0E22), Color(0xFF7A1D3D), Color(0xFF1B1024))
        else -> listOf(Color(0xFF221405), Color(0xFF6B470D), Color(0xFF170E1F))
    }

    Scaffold(
        containerColor = Color(0xFF0B0914),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF0B0914),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                ),
                title = {
                    Column {
                        Text("Royal VIP Center", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFFFFF2C6))
                        Text(
                            "VIP 1 – VIP 10 • Exclusive Frames, Entry Rides & Perks",
                            fontSize = 11.sp,
                            color = Color(0xFFCBD5E1)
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
                .padding(padding)
                .testTag("vip_center_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Active Status & Wallet Ribbon
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF171324),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (activeTier > 0) "Active: VIP $activeTier" else "No Active VIP Yet",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.5.sp
                            )
                            Text(
                                text = if (activeTier > 0 && daysLeft > 0) {
                                    "$daysLeft day(s) left • Balance: ${formatCoins(coinsBalance.toLong())} Coins"
                                } else {
                                    "Balance: ${formatCoins(coinsBalance.toLong())} Coins"
                                },
                                color = Color(0xFFFDE68A),
                                fontSize = 11.5.sp
                            )
                        }
                        if (activeTier > 0) {
                            CompactVipTierBadge(vipTier = activeTier, active = true)
                        } else {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFFF59E0B).copy(alpha = 0.16f),
                                border = BorderStroke(0.8.dp, Color(0xFFF59E0B))
                            ) {
                                Text(
                                    text = "VIP 1 – 10",
                                    color = Color(0xFFFDE68A),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 2. Horizontal VIP 1 .. VIP 10 Luxury Tier Selector Strip (Strictly VIP 1..10, ZERO T1/T2)
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vip_tier_selector_row")
                ) {
                    items(tiers, key = { "vip_tab_${it.tier}" }) { tier ->
                        val isSelected = tier.tier == selectedTier.tier
                        val isOwned = tier.tier == activeTier
                        val tabColor = Color(tier.accentHex)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) tabColor.copy(alpha = 0.24f) else Color(0xFF171324),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) tabColor else Color.White.copy(alpha = 0.12f)
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedTierNum = tier.tier }
                                .testTag("vip_tier_tab_${tier.tier}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkspacePremium,
                                    contentDescription = "VIP ${tier.tier}",
                                    tint = if (isSelected) Color(0xFFFFF08A) else tabColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "VIP ${tier.tier}",
                                    color = if (isSelected) Color.White else Color(0xFFCBD5E1),
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Black else FontWeight.Bold
                                )
                                if (isOwned) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF22C55E))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Selected VIP Tier Luxury Hero Slab (Live Avatar Frame Preview + Entry Effect + Price + CTA)
            item {
                val previewFrameId = VipEngine.frameIdForTier(selectedTier.tier)
                val previewEntry = remember(selectedTier.tier) {
                    com.example.data.cosmetics.CosmeticsCatalogAndEngine.entryEffectById(
                        VipEngine.entryEffectIdForTier(selectedTier.tier)
                    )
                }
                val isCurrentTier = activeTier == selectedTier.tier

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.4.dp, selectedAccent.copy(alpha = 0.78f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(heroGradient))
                        .testTag("vip_tier_card_${selectedTier.tier}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                CompactVipTierBadge(vipTier = selectedTier.tier, active = true)
                                Text(
                                    text = "VIP ${selectedTier.tier} Royal Slab",
                                    color = Color.White,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = "${selectedTier.durationDays} Days • Auto-Equips Frame & Entry",
                                    color = Color(0xFFFDE68A),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            // Live preview of user's avatar wearing this VIP tier's exclusive Frame
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                com.example.ui.components.FramedUserAvatar(
                                    avatarUri = profile?.avatarUri,
                                    displayName = profile?.displayName ?: "VIP",
                                    frameId = previewFrameId,
                                    size = 64.dp,
                                    userLevel = profile?.userLevel ?: 1,
                                    vipTier = selectedTier.tier
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "VIP ${selectedTier.tier} Frame",
                                    color = Color(0xFFFFF08A),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Entry Effect Preview Bar
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.Black.copy(alpha = 0.34f),
                            border = BorderStroke(0.9.dp, selectedAccent.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color(0xFFFFE57F),
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = previewEntry?.name ?: "VIP ${selectedTier.tier} Room Entrance",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = previewEntry?.description ?: "Exclusive room arrival animation",
                                        color = Color(0xFFCBD5E1),
                                        fontSize = 11.sp,
                                        maxLines = 2
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = selectedAccent.copy(alpha = 0.25f)
                                ) {
                                    Text(
                                        text = if (selectedTier.tier >= 8) "ROYAL" else if (selectedTier.tier >= 4) "ANIMATED" else "ENTRY",
                                        color = Color(0xFFFFF08A),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        // Special Highlight Functions for VIP 9–10 (Stealth Entry & Anti-Kick Immunity)
                        if (selectedTier.tier >= 9) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF1F1633),
                                border = BorderStroke(1.dp, Color(0xFFA855F7).copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VisibilityOff,
                                        contentDescription = "Stealth Entry",
                                        tint = Color(0xFFC084FC),
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Stealth / Hidden Room Entry",
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "Enter live & party rooms invisibly without public join alerts",
                                            color = Color(0xFFCBD5E1),
                                            fontSize = 11.sp
                                        )
                                    }
                                    if (activeTier >= 9) {
                                        Switch(
                                            checked = stealthEntryEnabled,
                                            onCheckedChange = onToggleStealthEntry,
                                            modifier = Modifier.testTag("vip_stealth_mode_switch")
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = "Unlock at VIP 9",
                                            tint = Color(0xFF94A3B8),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (selectedTier.tier >= 10) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF2B1C07),
                                border = BorderStroke(1.dp, Color(0xFFFFD700).copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = "Anti-Kick Protection",
                                        tint = Color(0xFFFFD700),
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "VIP 10 Anti-Kick Immunity",
                                            color = Color(0xFFFFF08A),
                                            fontWeight = FontWeight.Black,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = "Hosts & room moderators cannot kick you out of any live or party room",
                                            color = Color(0xFFFDE68A),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }

                        // Privilege List
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "VIP ${selectedTier.tier} Exclusive Privileges",
                                color = Color(0xFFFDE68A),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            selectedTier.benefits.forEach { perk ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = selectedAccent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = perk,
                                        fontSize = 12.5.sp,
                                        color = Color(0xFFF1F5F9),
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        // Price + Activate / Renew Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "${formatCoins(selectedTier.priceCoins.toLong())} Coins",
                                    color = Color(0xFFFFD700),
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Black
                                )
                                Text(
                                    text = "${selectedTier.durationDays} days validity",
                                    color = Color(0xFFCBD5E1),
                                    fontSize = 11.sp
                                )
                            }
                            Button(
                                onClick = { pendingPurchase = selectedTier },
                                enabled = selectedTier.enabled,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = selectedAccent,
                                    contentColor = Color(0xFF140D05)
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(46.dp)
                                    .testTag("vip_buy_button_${selectedTier.tier}")
                            ) {
                                Text(
                                    text = when {
                                        !selectedTier.enabled -> "Unavailable"
                                        isCurrentTier -> "Renew VIP ${selectedTier.tier}"
                                        else -> "Activate VIP ${selectedTier.tier}"
                                    },
                                    fontWeight = FontWeight.Black,
                                    fontSize = 13.5.sp
                                )
                            }
                        }
                    }
                }
            }

            // 4. All VIP 1–10 Quick Comparison List
            item {
                Text(
                    text = "All VIP Tiers (VIP 1 – VIP 10)",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(tiers, key = { "vip_row_${it.tier}" }) { tier ->
                val isSelected = tier.tier == selectedTier.tier
                val accent = Color(tier.accentHex)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) Color(0xFF1F1830) else Color(0xFF141020),
                    border = BorderStroke(
                        if (isSelected) 1.3.dp else 0.8.dp,
                        if (isSelected) accent else Color.White.copy(alpha = 0.08f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedTierNum = tier.tier }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CompactVipTierBadge(vipTier = tier.tier, active = tier.enabled)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tier.benefits.firstOrNull() ?: "VIP ${tier.tier} Exclusive Perks",
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${tier.durationDays}d • ${formatCoins(tier.priceCoins.toLong())} Coins",
                                color = Color(0xFFFDE68A),
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            text = if (activeTier == tier.tier) "ACTIVE" else "View",
                            color = if (activeTier == tier.tier) Color(0xFF4ADE80) else accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // 5. VIP History Section
            if (vipHistory.isNotEmpty()) {
                item {
                    Text(
                        "VIP Activity History",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(vipHistory, key = { it.id.ifBlank { "${it.tier}_${it.expiresAtMillis}" } }) { rec ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF171324),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rec.note.ifBlank { "VIP ${rec.tier} (${rec.action})" }, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("Action: ${rec.action.uppercase()} • ${rec.durationDays}d", fontSize = 11.sp, color = Color(0xFF94A3B8))
                            }
                            if (rec.coinsPaid > 0) {
                                Text("-${formatCoins(rec.coinsPaid.toLong())} Coins", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF87171))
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
            title = { Text("Activate VIP ${target.tier}?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Deduct ${formatCoins(target.priceCoins.toLong())} Coins from your wallet for ${target.durationDays} days of VIP ${target.tier}?\n\n" +
                        "This will automatically equip your VIP ${target.tier} Avatar Frame & Room Entry Effect.\n" +
                        "Current Balance: ${formatCoins(coinsBalance.toLong())} Coins"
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
                    Text("Confirm VIP ${target.tier}")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPurchase = null }) { Text("Cancel") }
            }
        )
    }
}

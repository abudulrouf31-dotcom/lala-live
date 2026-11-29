package com.example.ui.enterprise

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.*
import com.example.ui.theme.LalaLiveTheme
import com.example.ui.theme.LocalLalaBrand

enum class EnterpriseDestination {
    USERS,
    COIN_SELLERS_ADMIN,
    COIN_SELLER_PORTAL,
    AGENCIES_ADMIN,
    HOSTS_ADMIN,
    LIVE_ROOMS_ADMIN,
    BANNERS_AND_BOOST,
    ADMINS_AND_PERMISSIONS,
    BD_PORTAL,
    REWARDS_AND_FINANCE,
    APP_SETTINGS,
    AUDIT_LOGS,
    HOST_PORTAL,
    SUPPORT_DESK,
    GIFT_AND_ECONOMY,
    POLICY_MANAGEMENT,
    OFFICIAL_ANNOUNCEMENTS,
    SEAT_MONITORING,
    LEVEL_MANAGEMENT,
    VIP_MANAGEMENT,
    AGENT_MANAGEMENT,
    COMMISSION_CONTROL,
    GLOBAL_USER_SEARCH,
    COIN_SELLER_INVENTORY,
    BADGE_FRAME_MANAGEMENT,
    TRANSACTION_HISTORY,
    FRAME_CREATOR,
    ENTRY_ANIMATION_MANAGER,
    VIRTUAL_ITEMS_LIBRARY,
    VIRTUAL_STORE_ADMIN,
    PRICE_DURATION_SETTINGS,
    ASSIGN_ITEMS_BY_ID,
    FACE_VERIFICATION_ADMIN
}

private enum class DataSummaryView(val label: String) {
    ALL("All"),
    TELEMETRY("Financial Flow"),
    OPERATIONS("Operations")
}

/**
 * Dark-themed Material 3 CEO Super Admin Dashboard (`CEOSuperAdminDashboard.kt`).
 * Features an executive revenue pulse banner, a responsive top-level metrics cards grid
 * (Total Users, Live Rooms, Revenue, Agencies), an interactive Material 3 data summary
 * section (Financial Flow Canvas telemetry + Platform Operations summary), and
 * RBAC-scoped executive command modules.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CEOSuperAdminDashboard(
    isCeo: Boolean,
    myStaffRole: StaffRole?,
    kpis: CeoDashboardKpis,
    selectedTimeframe: ReportTimeframe,
    onSelectTimeframe: (ReportTimeframe) -> Unit,
    onOpenDestination: (EnterpriseDestination) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    CeoLuxuryTheme {
        val brand = LocalLalaBrand.current
        val colors = MaterialTheme.colorScheme
        var summaryView by remember { mutableStateOf(DataSummaryView.ALL) }

        fun can(perm: AdminPermission): Boolean = isCeo || myStaffRole?.hasPermission(perm) == true

        val roleSubtitle = if (isCeo) {
            stringResource(R.string.ceo_role_subtitle)
        } else {
            val type = StaffRoleType.fromCode(myStaffRole?.role ?: "moderator")
            "${type.displayName.uppercase()} • ${myStaffRole?.enabledCount() ?: 0}/14 PERMS"
        }

        val pulseTransition = rememberInfiniteTransition(label = "ceo_live_pulse")
        val livePulse by pulseTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ceo_live_pulse_alpha"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(CeoLuxuryColors.ObsidianBg, CeoLuxuryColors.ObsidianSurface, CeoLuxuryColors.ObsidianBg)
                    )
                )
                .drawBehind {
                    if (size.width <= 1f || size.height <= 1f) return@drawBehind
                    val r1 = (size.width * 0.72f).coerceAtLeast(1f)
                    val r2 = (size.width * 0.56f).coerceAtLeast(1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(CeoLuxuryColors.LuxuryGold.copy(alpha = 0.14f), Color.Transparent),
                            center = Offset(size.width * 0.16f, size.height * 0.06f),
                            radius = r1
                        ),
                        radius = r1,
                        center = Offset(size.width * 0.16f, size.height * 0.06f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(CeoLuxuryColors.AntiqueGold.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(size.width * 0.88f, size.height * 0.14f),
                            radius = r2
                        ),
                        radius = r2,
                        center = Offset(size.width * 0.88f, size.height * 0.14f)
                    )
                }
        ) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            titleContentColor = colors.onBackground,
                            navigationIconContentColor = colors.onBackground
                        ),
                        modifier = Modifier.statusBarsPadding(),
                        navigationIcon = {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("ceo_dash_back")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(R.string.ceo_nav_back)
                                )
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = stringResource(
                                        if (isCeo) R.string.ceo_dashboard_title else R.string.staff_dashboard_title
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = roleSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = brand.gold,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        actions = {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = brand.emerald.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, brand.emerald.copy(alpha = 0.45f)),
                                modifier = Modifier.padding(end = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(brand.emerald.copy(alpha = livePulse))
                                    )
                                    Text(
                                        text = stringResource(R.string.ceo_live_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = brand.emerald,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    )
                }
            ) { innerPadding ->
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val isWideLayout = maxWidth >= 640.dp
                    val metricsColumns = if (isWideLayout) 4 else 2
                    val canFinance = can(AdminPermission.REWARDS_MANAGEMENT) ||
                        can(AdminPermission.WITHDRAWAL_MANAGEMENT) ||
                        can(AdminPermission.COIN_MANAGEMENT) ||
                        can(AdminPermission.REPORTS)

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 980.dp)
                            .navigationBarsPadding(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // 0. Quick Global User ID Search Launcher (Black + Gold Luxury)
                        item {
                            CeoGoldCard(
                                highlightBorder = true,
                                onClick = { onOpenDestination(EnterpriseDestination.GLOBAL_USER_SEARCH) },
                                modifier = Modifier.fillMaxWidth().testTag("ceo_quick_global_search_card")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(CeoLuxuryColors.LuxuryGold.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.PersonSearch, contentDescription = "Global ID Search", tint = CeoLuxuryColors.LuxuryGold)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Global User ID Search (360° Lookup)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = CeoLuxuryColors.LuxuryGold
                                        )
                                        Text(
                                            text = "Search UID, Lala ID, @username, Agency ID, Seller Code, or Phone",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CeoLuxuryColors.InkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = CeoLuxuryColors.LuxuryGold)
                                }
                            }
                        }

                        // 1. Segmented Report Timeframe Selector (Daily / Weekly / Monthly)
                        item {
                            SingleChoiceSegmentedButtonRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ceo_timeframe_segmented_row")
                            ) {
                                ReportTimeframe.entries.forEachIndexed { idx, tf ->
                                    SegmentedButton(
                                        selected = selectedTimeframe == tf,
                                        onClick = { onSelectTimeframe(tf) },
                                        shape = SegmentedButtonDefaults.itemShape(
                                            index = idx,
                                            count = ReportTimeframe.entries.size
                                        ),
                                        colors = SegmentedButtonDefaults.colors(
                                            activeContainerColor = brand.goldContainer,
                                            activeContentColor = brand.gold,
                                            inactiveContainerColor = colors.surfaceVariant.copy(alpha = 0.65f),
                                            inactiveContentColor = colors.onSurfaceVariant,
                                            activeBorderColor = brand.gold.copy(alpha = 0.6f),
                                            inactiveBorderColor = colors.outlineVariant
                                        ),
                                        modifier = Modifier.testTag("kpi_timeframe_${tf.name.lowercase()}")
                                    ) {
                                        Text("${tf.label} Report", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }

                        // 2. Executive Pulse + Top-Level Metrics Grid + Data Summary Section
                        if (isCeo || can(AdminPermission.REPORTS)) {
                            item {
                                CeoExecutiveHeroBanner(
                                    isCeo = isCeo,
                                    kpis = kpis,
                                    timeframe = selectedTimeframe,
                                    onOpenWithdrawals = if (canFinance) {
                                        { onOpenDestination(EnterpriseDestination.REWARDS_AND_FINANCE) }
                                    } else {
                                        null
                                    }
                                )
                            }

                            item {
                                SectionHeaderRow(
                                    title = stringResource(R.string.ceo_section_top_metrics),
                                    trailingLabel = "${selectedTimeframe.label} Telemetry"
                                )
                            }

                            item {
                                val topMetrics = listOf(
                                    TopMetricCardData(
                                        title = stringResource(R.string.ceo_metric_total_users),
                                        value = formatCompact(kpis.totalUsers.toLong()),
                                        badge = "${kpis.onlineUsers} ONLINE",
                                        detail = "${kpis.activeUsers} active • ${kpis.inactiveUsers} inactive",
                                        progress = if (kpis.totalUsers > 0) kpis.activeUsers.toFloat() / kpis.totalUsers else 0f,
                                        icon = Icons.Default.People,
                                        accent = brand.cyan,
                                        testTag = "metric_card_total_users",
                                        onClick = {
                                            if (can(AdminPermission.USER_MANAGEMENT) || can(AdminPermission.MODERATION)) {
                                                onOpenDestination(EnterpriseDestination.USERS)
                                            }
                                        }
                                    ),
                                    TopMetricCardData(
                                        title = stringResource(R.string.ceo_metric_live_rooms),
                                        value = "${kpis.activeLiveRooms}",
                                        badge = "ON AIR",
                                        detail = "${kpis.totalLiveRooms} total • ${formatCompact(kpis.totalGiftsVolume)} pts",
                                        progress = if (kpis.totalLiveRooms > 0) kpis.activeLiveRooms.toFloat() / kpis.totalLiveRooms else 0f,
                                        icon = Icons.Default.LiveTv,
                                        accent = brand.rose,
                                        testTag = "metric_card_live_rooms",
                                        onClick = {
                                            if (can(AdminPermission.LIVE_ROOM_MANAGEMENT) || can(AdminPermission.LIVE_BOOST)) {
                                                onOpenDestination(EnterpriseDestination.LIVE_ROOMS_ADMIN)
                                            }
                                        }
                                    ),
                                    TopMetricCardData(
                                        title = stringResource(R.string.ceo_metric_revenue),
                                        value = "$${formatCompact(kpis.totalRevenueEstimate)}",
                                        badge = selectedTimeframe.label.uppercase(),
                                        detail = "${formatCompact(kpis.totalCoinsDistributed)} coins distributed",
                                        progress = if (kpis.totalCoinsDistributed > 0L) 0.78f else 0.12f,
                                        icon = Icons.Default.TrendingUp,
                                        accent = brand.gold,
                                        testTag = "metric_card_revenue",
                                        onClick = {
                                            if (canFinance) {
                                                onOpenDestination(EnterpriseDestination.REWARDS_AND_FINANCE)
                                            }
                                        }
                                    ),
                                    TopMetricCardData(
                                        title = stringResource(R.string.ceo_metric_agencies),
                                        value = "${kpis.totalAgencies}",
                                        badge = "${kpis.totalHosts} HOSTS",
                                        detail = "${kpis.totalCoinSellers} official coin sellers",
                                        progress = if (kpis.totalAgencies > 0) 0.66f else 0.1f,
                                        icon = Icons.Default.Apartment,
                                        accent = brand.emerald,
                                        testTag = "metric_card_agencies",
                                        onClick = {
                                            if (can(AdminPermission.AGENCY_MANAGEMENT)) {
                                                onOpenDestination(EnterpriseDestination.AGENCIES_ADMIN)
                                            }
                                        }
                                    )
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    topMetrics.chunked(metricsColumns).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            rowItems.forEach { metric ->
                                                TopLevelMetricCard(
                                                    data = metric,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            repeat(metricsColumns - rowItems.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }

                            // 3. Interactive Material 3 Data Summary Section
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    SectionHeaderRow(
                                        title = stringResource(R.string.ceo_section_data_summary),
                                        trailingLabel = if (isWideLayout) "Split Executive View" else "Live Sync"
                                    )
                                    if (!isWideLayout) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            DataSummaryView.entries.forEach { view ->
                                                FilterChip(
                                                    selected = summaryView == view,
                                                    onClick = { summaryView = view },
                                                    label = { Text(view.label, style = MaterialTheme.typography.labelMedium) },
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = brand.goldContainer,
                                                        selectedLabelColor = brand.gold,
                                                        containerColor = colors.surfaceVariant.copy(alpha = 0.65f),
                                                        labelColor = colors.onSurfaceVariant
                                                    ),
                                                    modifier = Modifier.testTag("summary_filter_${view.name.lowercase()}")
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                if (isWideLayout) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        RevenueDataSummaryCard(
                                            kpis = kpis,
                                            timeframe = selectedTimeframe,
                                            onOpenLedger = { onOpenDestination(EnterpriseDestination.REWARDS_AND_FINANCE) },
                                            modifier = Modifier.weight(1.15f)
                                        )
                                        OperationsBreakdownCard(
                                            kpis = kpis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                } else {
                                    AnimatedContent(targetState = summaryView, label = "ceo_summary_view") { view ->
                                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                            if (view == DataSummaryView.ALL || view == DataSummaryView.TELEMETRY) {
                                                RevenueDataSummaryCard(
                                                    kpis = kpis,
                                                    timeframe = selectedTimeframe,
                                                    onOpenLedger = { onOpenDestination(EnterpriseDestination.REWARDS_AND_FINANCE) },
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                            if (view == DataSummaryView.ALL || view == DataSummaryView.OPERATIONS) {
                                                OperationsBreakdownCard(
                                                    kpis = kpis,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Permission-Gated Command Modules Grid (All 27 Executive Sections)
                        item {
                            SectionHeaderRow(
                                title = stringResource(R.string.ceo_section_command_modules),
                                trailingLabel = if (isCeo) "All 27 Executive Modules" else "RBAC Scoped"
                            )
                        }

                        item {
                            val modules = buildList {
                                if (isCeo || can(AdminPermission.USER_MANAGEMENT) || can(AdminPermission.REPORTS)) {
                                    add(ModuleCardData("Global User Search", "360° lookup by UID, ID, Seller, Agency", Icons.Default.PersonSearch, CeoLuxuryColors.LuxuryGold, EnterpriseDestination.GLOBAL_USER_SEARCH))
                                }
                                if (can(AdminPermission.USER_MANAGEMENT) || can(AdminPermission.COIN_MANAGEMENT) || can(AdminPermission.MODERATION)) {
                                    add(ModuleCardData("Coin & User Control", "ID edit, credit/deduct coins, VIP & bans", Icons.Default.ManageAccounts, CeoLuxuryColors.ChampagneGold, EnterpriseDestination.USERS))
                                }
                                if (can(AdminPermission.COIN_SELLER_MANAGEMENT)) {
                                    add(ModuleCardData("Coin Seller Mgmt", "Appoint, remove, roles, limits & badges", Icons.Default.PointOfSale, CeoLuxuryColors.LuxuryGold, EnterpriseDestination.COIN_SELLERS_ADMIN))
                                    add(ModuleCardData("Seller Inventory", "Add/deduct seller stock & stock ledger", Icons.Default.Inventory2, CeoLuxuryColors.Amber, EnterpriseDestination.COIN_SELLER_INVENTORY))
                                }
                                if (isCeo) {
                                    add(ModuleCardData("Face Verification", "AI liveness, duplicates, Blue Tick & appeals", Icons.Default.FaceRetouchingNatural, Color(0xFF1D9BF0), EnterpriseDestination.FACE_VERIFICATION_ADMIN))
                                    add(ModuleCardData("Custom PNG Frames", "Upload transparent PNG/GIF/WebP frames", Icons.Default.FilterFrames, CeoLuxuryColors.LuxuryGold, EnterpriseDestination.FRAME_CREATOR))
                                    add(ModuleCardData("Entry Animations", "Custom PNG/GIF/WebP live room entries", Icons.Default.AutoAwesome, CeoLuxuryColors.ChampagneGold, EnterpriseDestination.ENTRY_ANIMATION_MANAGER))
                                    add(ModuleCardData("Virtual Items Library", "Permanent FRAME/ENTRY/BADGE catalog", Icons.Default.Collections, CeoLuxuryColors.LuxuryGold, EnterpriseDestination.VIRTUAL_ITEMS_LIBRARY))
                                    add(ModuleCardData("Virtual Store Admin", "Publish, feature & manage 11 categories", Icons.Default.Storefront, CeoLuxuryColors.Amber, EnterpriseDestination.VIRTUAL_STORE_ADMIN))
                                    add(ModuleCardData("Price & Durations", "1d–365d, 25d custom & Permanent pricing", Icons.Default.Schedule, CeoLuxuryColors.ChampagneGold, EnterpriseDestination.PRICE_DURATION_SETTINGS))
                                    add(ModuleCardData("Assign Items by ID", "Grant/paid assign, extend & revoke by ID", Icons.Default.PersonAdd, CeoLuxuryColors.LuxuryGold, EnterpriseDestination.ASSIGN_ITEMS_BY_ID))
                                }
                                if (isCeo || can(AdminPermission.USER_MANAGEMENT)) {
                                    add(ModuleCardData("Badges & Frames", "Assign/remove badges, frames & uploads", Icons.Default.Verified, CeoLuxuryColors.LuxuryGold, EnterpriseDestination.BADGE_FRAME_MANAGEMENT))
                                }
                                if (isCeo || can(AdminPermission.REWARDS_MANAGEMENT) || can(AdminPermission.AGENCY_MANAGEMENT)) {
                                    add(ModuleCardData("Gifts & 70/30 Economy", "Gift catalog, host diamonds & 70/30 split", Icons.Default.CardGiftcard, brand.rose, EnterpriseDestination.GIFT_AND_ECONOMY))
                                }
                                if (can(AdminPermission.HOST_MANAGEMENT) || can(AdminPermission.AGENCY_MANAGEMENT)) {
                                    add(ModuleCardData("Host Management", "Verify hosts, salaries & hours", Icons.Default.RecordVoiceOver, brand.rose, EnterpriseDestination.HOSTS_ADMIN))
                                }
                                if (can(AdminPermission.AGENCY_MANAGEMENT)) {
                                    add(ModuleCardData("Agency Management", "Assign owners, transfer & targets", Icons.Default.Apartment, brand.cyan, EnterpriseDestination.AGENCIES_ADMIN))
                                }
                                if (isCeo) {
                                    add(ModuleCardData("Sub-Agency & Agents", "Multi-level hierarchy, overrides & wallets", Icons.Default.AccountTree, CeoLuxuryColors.LuxuryGold, EnterpriseDestination.AGENT_MANAGEMENT))
                                }
                                if (can(AdminPermission.AGENCY_MANAGEMENT) || can(AdminPermission.REPORTS)) {
                                    add(ModuleCardData("BD Management", "Assign agencies & track BD targets", Icons.Default.Handshake, brand.cyan, EnterpriseDestination.BD_PORTAL))
                                }
                                if (canFinance) {
                                    add(ModuleCardData("Wallet & Withdrawals", "Diamond payouts, approvals & refunds", Icons.Default.Payments, CeoLuxuryColors.LuxuryGold, EnterpriseDestination.REWARDS_AND_FINANCE))
                                }
                                if (can(AdminPermission.LIVE_ROOM_MANAGEMENT) || can(AdminPermission.LIVE_BOOST)) {
                                    add(ModuleCardData("Live Room Control", "Monitor, lock, suspend & boost", Icons.Default.VideoSettings, brand.emerald, EnterpriseDestination.LIVE_ROOMS_ADMIN))
                                    add(ModuleCardData("Seat & Live Monitor", "1-seat locks, force release & close", Icons.Default.EventSeat, brand.cyan, EnterpriseDestination.SEAT_MONITORING))
                                }
                                if (isCeo || can(AdminPermission.REPORTS) || can(AdminPermission.AGENCY_MANAGEMENT)) {
                                    add(ModuleCardData("Financial Reports", "Monthly 4%–20% agency & team analytics", Icons.Default.MonetizationOn, brand.emerald, EnterpriseDestination.COMMISSION_CONTROL))
                                    add(ModuleCardData("Transaction History", "Recharges, diamond ledger & stock trail", Icons.Default.ReceiptLong, CeoLuxuryColors.ChampagneGold, EnterpriseDestination.TRANSACTION_HISTORY))
                                }
                                if (can(AdminPermission.ADMIN_CREATION) || can(AdminPermission.PERMISSION_MANAGEMENT)) {
                                    add(ModuleCardData("Admin Roles & Perms", "9 roles & granular ON/OFF toggles", Icons.Default.Security, CeoLuxuryColors.LuxuryGold, EnterpriseDestination.ADMINS_AND_PERMISSIONS))
                                }
                                if (isCeo || can(AdminPermission.REPORTS)) {
                                    add(ModuleCardData("Audit Logs", "Immutable record of admin actions", Icons.Default.HistoryEdu, CeoLuxuryColors.InkSecondary, EnterpriseDestination.AUDIT_LOGS))
                                }
                                if (can(AdminPermission.BANNER_MANAGEMENT) || can(AdminPermission.LIVE_BOOST)) {
                                    add(ModuleCardData("Banners & Boost", "Image/video promos & track clicks", Icons.Default.Campaign, brand.amber, EnterpriseDestination.BANNERS_AND_BOOST))
                                }
                                if (isCeo || can(AdminPermission.USER_MANAGEMENT) || can(AdminPermission.MODERATION)) {
                                    add(ModuleCardData("Support & Safety", "24h tickets & moderation queue", Icons.Default.SupportAgent, brand.emerald, EnterpriseDestination.SUPPORT_DESK))
                                }
                                if (isCeo) {
                                    add(ModuleCardData("Level 1–100 & Badges", "Thresholds, 100 badges, rollback & JSON", Icons.Default.MilitaryTech, CeoLuxuryColors.LuxuryGold, EnterpriseDestination.LEVEL_MANAGEMENT))
                                    add(ModuleCardData("VIP 1–10 Manager", "Paid VIP pricing, grant & revoke", Icons.Default.WorkspacePremium, brand.amber, EnterpriseDestination.VIP_MANAGEMENT))
                                    add(ModuleCardData("Official Announcements", "Broadcast text, date & photos to inboxes", Icons.Default.NotificationsActive, brand.amber, EnterpriseDestination.OFFICIAL_ANNOUNCEMENTS))
                                    add(ModuleCardData("Policy Management", "Live Terms of Service & Privacy Policy", Icons.Default.Policy, brand.emerald, EnterpriseDestination.POLICY_MANAGEMENT))
                                    add(ModuleCardData("System Settings", "70/30 split, agency tiers, calls & VIP", Icons.Default.Tune, CeoLuxuryColors.LuxuryGold, EnterpriseDestination.APP_SETTINGS))
                                }
                            }

                            if (modules.isEmpty()) {
                                ElevatedCard(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.elevatedCardColors(containerColor = colors.surfaceVariant.copy(alpha = 0.72f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = stringResource(R.string.ceo_empty_modules_notice),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.onSurfaceVariant,
                                        modifier = Modifier.padding(18.dp)
                                    )
                                }
                            } else {
                                val modCols = if (isWideLayout) 3 else 2
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    modules.chunked(modCols).forEach { rowMods ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            rowMods.forEach { mod ->
                                                DarkModuleLauncherCard(
                                                    data = mod,
                                                    onClick = { onOpenDestination(mod.destination) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            repeat(modCols - rowMods.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

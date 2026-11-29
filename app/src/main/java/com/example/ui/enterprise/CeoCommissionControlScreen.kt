package com.example.ui.enterprise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.commission.AgencyMonthlyPerformance
import com.example.data.commission.HostMonthlyPerformance
import com.example.data.commission.TeamCommissionStatement
import com.example.viewmodel.CommissionUiState
import com.example.viewmodel.CommissionViewModel
import com.example.viewmodel.MonthlyTrendPoint
import java.text.NumberFormat
import java.util.Locale

internal val CommBgDark = Color(0xFF0A0F1E)
internal val CommCardDark = Color(0xFF121A2F)
internal val CommCardBorder = Color(0xFF233054)
internal val CommGold = Color(0xFFF5C451)
internal val CommViolet = Color(0xFF8B6CFF)
internal val CommEmerald = Color(0xFF22C55E)
internal val CommAmber = Color(0xFFF59E0B)
internal val CommRose = Color(0xFFFB7185)
internal val CommCyan = Color(0xFF38BDF8)
internal val CommTextMuted = Color(0xFF94A3B8)

internal fun fmtCoins(value: Long): String = NumberFormat.getNumberInstance(Locale.US).format(value)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoCommissionControlScreen(
    viewModel: CommissionViewModel,
    isCeo: Boolean,
    adminName: String,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(isCeo) {
        viewModel.startObserving(isAdminOrCeo = true)
    }

    LaunchedEffect(state.feedbackMessage, state.errorMessage) {
        val msg = state.errorMessage ?: state.feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    val tabs = listOf("Overview", "Agencies & Hosts", "Team Comm", "Reports & Payouts", "Tier Settings")

    Scaffold(
        containerColor = CommBgDark,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Commission Control Center",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Monthly Agency Tiers (4%–20%) • Team Accounting",
                            color = CommTextMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("commission_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to CEO Dashboard",
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    if (isCeo) {
                        IconButton(
                            onClick = { viewModel.syncSelectedMonth(adminName) },
                            enabled = !state.isBusy,
                            modifier = Modifier.testTag("commission_sync_month_button")
                        ) {
                            if (state.isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = CommGold,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Sync and recalculate selected month",
                                    tint = CommGold
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CommCardDark)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(CommBgDark),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 880.dp)
            ) {
                // Month Selector Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CommCardDark)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.stepMonth(-1) },
                            modifier = Modifier.testTag("commission_prev_month_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous month",
                                tint = Color.White
                            )
                        }
                        Surface(
                            color = CommBgDark,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.border(1.dp, CommGold.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        ) {
                            Text(
                                text = "Period: ${state.selectedMonthKey} (${state.config.timezoneId})",
                                color = CommGold,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.stepMonth(1) },
                            modifier = Modifier.testTag("commission_next_month_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next month",
                                tint = Color.White
                            )
                        }
                    }

                    if (isCeo) {
                        Button(
                            onClick = { viewModel.syncSelectedMonth(adminName) },
                            enabled = !state.isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = CommViolet),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("commission_reconcile_cta")
                        ) {
                            Text("Sync Month", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                ScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = CommCardDark,
                    contentColor = CommGold,
                    edgePadding = 12.dp
                ) {
                    tabs.forEachIndexed { idx, label ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            modifier = Modifier.testTag("commission_tab_$idx"),
                            text = {
                                Text(
                                    text = label,
                                    color = if (selectedTab == idx) CommGold else CommTextMuted,
                                    fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp
                                )
                            }
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 880.dp)
            ) {
                when (selectedTab) {
                    0 -> CommissionOverviewTab(state = state)
                    1 -> CommissionAgenciesAndHostsTab(
                        state = state,
                        onSearchChanged = viewModel::updateSearchQuery
                    )
                    2 -> CommissionTeamManagementTab(state = state)
                    3 -> CommissionReportsAndPayoutsTab(
                        state = state,
                        isCeo = isCeo,
                        adminName = adminName,
                        onStatusFilter = viewModel::updateStatusFilter,
                        onTierFilter = viewModel::updateTierFilter,
                        onSearchChanged = viewModel::updateSearchQuery,
                        onApprove = { stmtId, note -> viewModel.approveStatement(stmtId, adminName, note) },
                        onMarkPaid = { stmtId, ref, note -> viewModel.markStatementPaid(stmtId, adminName, ref, note) },
                        onAdjustOrReverse = { stmtId, delta, rev, reason ->
                            viewModel.adjustOrReverseStatement(stmtId, adminName, delta, rev, reason)
                        },
                        onExportCsv = { list -> viewModel.exportMonthlyCsv(context, list) },
                        onExportPdf = { list -> viewModel.exportMonthlyPdf(context, list) }
                    )
                    4 -> CommissionSettingsAndAuditTab(
                        state = state,
                        isCeo = isCeo,
                        onSaveConfig = { cfg, reason -> viewModel.saveCommissionConfig(adminName, cfg, reason) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CommissionOverviewTab(state: CommissionUiState) {
    val kpis = state.kpis
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(listOf(Color(0xFF1D2448), Color(0xFF11182E)))
                    )
                    .border(1.dp, CommGold.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "TOTAL ELIGIBLE HOST COINS (${state.selectedMonthKey})",
                            color = CommTextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(color = CommEmerald.copy(alpha = 0.18f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "70/30 LIVE",
                                color = CommEmerald,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = "${fmtCoins(kpis.totalEligibleCoinsThisMonth)} Coins",
                        color = CommGold,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MiniStatChip("Agencies", "${kpis.totalAgencies}", CommCyan, Modifier.weight(1f))
                        MiniStatChip("Active Hosts", "${kpis.activeHosts}/${kpis.totalHosts}", CommEmerald, Modifier.weight(1f))
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiTile(
                    title = "Agency Commission",
                    value = fmtCoins(kpis.totalAgencyCommission),
                    accent = CommViolet,
                    icon = Icons.Default.AccountBalance,
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    title = "Team Commission",
                    value = fmtCoins(kpis.totalTeamCommission),
                    accent = CommCyan,
                    icon = Icons.Default.Groups,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiTile(
                    title = "Pending Payouts",
                    value = fmtCoins(kpis.totalPendingCommission),
                    accent = CommAmber,
                    icon = Icons.Default.MonetizationOn,
                    modifier = Modifier.weight(1f)
                )
                KpiTile(
                    title = "Paid Commission",
                    value = fmtCoins(kpis.totalPaidCommission),
                    accent = CommEmerald,
                    icon = Icons.Default.TrendingUp,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Tier Distribution Card (4%, 8%, 12%, 16%, 20%)
        item {
            DarkSectionCard(title = "Agency Tier Distribution (4% / 8% / 12% / 16% / 20%)") {
                val maxCount = (kpis.tierDistribution.values.maxOrNull() ?: 1).coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    kpis.tierDistribution.forEach { (rate, count) ->
                        val frac = count.toFloat() / maxCount.toFloat()
                        val barColor = when {
                            rate >= 20 -> CommGold
                            rate >= 16 -> CommViolet
                            rate >= 12 -> CommCyan
                            rate >= 8 -> CommEmerald
                            else -> CommAmber
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "$rate%",
                                color = barColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                modifier = Modifier.width(38.dp)
                            )
                            LinearProgressIndicator(
                                progress = { frac.coerceIn(0.03f, 1f) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(6.dp)),
                                color = barColor,
                                trackColor = CommBgDark
                            )
                            Text(
                                text = "$count",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                modifier = Modifier.width(32.dp)
                            )
                        }
                    }
                }
            }
        }

        // Monthly Trend Chart
        item {
            DarkSectionCard(title = "Monthly Commission Trend") {
                if (kpis.monthlyTrends.isEmpty()) {
                    Text(
                        text = "No historical statements synced yet. Tap 'Sync Month' to calculate from real Firebase records.",
                        color = CommTextMuted,
                        fontSize = 12.sp
                    )
                } else {
                    MonthlyTrendLineChart(trends = kpis.monthlyTrends)
                }
            }
        }

        // Top Performing Agencies
        item {
            DarkSectionCard(title = "Top Performing Agencies") {
                if (kpis.topAgencies.isEmpty()) {
                    Text("No agency data recorded for ${state.selectedMonthKey} yet.", color = CommTextMuted, fontSize = 12.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        kpis.topAgencies.forEachIndexed { i, ag ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(if (i == 0) CommGold else CommViolet.copy(alpha = 0.35f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${i + 1}",
                                            color = if (i == 0) Color.Black else Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            ag.agencyName.ifBlank { ag.agencyUid },
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${ag.activeHostCount} active hosts • ${ag.achievedTierLabel}",
                                            color = CommTextMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(fmtCoins(ag.eligibleHostCoins), color = CommGold, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("Comm: ${fmtCoins(ag.netCommission)}", color = CommEmerald, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top Performing Hosts
        item {
            DarkSectionCard(title = "Top Performing Hosts") {
                if (kpis.topHosts.isEmpty()) {
                    Text("No host earnings recorded for ${state.selectedMonthKey} yet.", color = CommTextMuted, fontSize = 12.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        kpis.topHosts.forEach { host ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Star, contentDescription = null, tint = CommGold, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            host.hostName.ifBlank { host.hostUid },
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            "Agency: ${host.agencyName.ifBlank { host.agencyUid }} • ${host.txCount} tx",
                                            color = CommTextMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Text(
                                    "${fmtCoins(host.eligibleCoins)} coins",
                                    color = CommCyan,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommissionAgenciesAndHostsTab(
    state: CommissionUiState,
    onSearchChanged: (String) -> Unit
) {
    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }
    val q = state.searchQuery.trim().lowercase(Locale.US)

    val filteredAgencies = remember(state.agencyPerformances, state.hostPerformances, q) {
        if (q.isBlank()) {
            state.agencyPerformances
        } else {
            val matchingHostAgencies = state.hostPerformances.filter {
                it.hostUid.lowercase(Locale.US).contains(q) ||
                    it.hostLalaId.lowercase(Locale.US).contains(q) ||
                    it.hostName.lowercase(Locale.US).contains(q)
            }.map { it.agencyUid }.toSet()

            state.agencyPerformances.filter { ag ->
                ag.agencyName.lowercase(Locale.US).contains(q) ||
                    ag.agencyUid.lowercase(Locale.US).contains(q) ||
                    ag.agencyIdCode.lowercase(Locale.US).contains(q) ||
                    ag.agencyUid in matchingHostAgencies
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChanged,
                placeholder = { Text("Search by Agency ID, Agency Name, Host ID or UID...", color = CommTextMuted, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search agencies and hosts", tint = CommGold) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CommGold,
                    unfocusedBorderColor = CommCardBorder,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = CommCardDark,
                    unfocusedContainerColor = CommCardDark
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("commission_search_input")
            )
        }

        if (filteredAgencies.isEmpty()) {
            item {
                DarkSectionCard(title = "Agency Host Performance") {
                    Text(
                        text = "No matching agencies found for ${state.selectedMonthKey}. Tap 'Sync Month' to aggregate real Firebase hosts & earnings.",
                        color = CommTextMuted,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            items(filteredAgencies, key = { it.id }) { agency ->
                val hosts = state.hostPerformances.filter { it.agencyUid == agency.agencyUid }
                val expanded = expandedMap[agency.agencyUid] == true
                AgencyPerformanceExpandableCard(
                    agency = agency,
                    hosts = hosts,
                    expanded = expanded,
                    onToggleExpand = { expandedMap[agency.agencyUid] = !expanded }
                )
            }
        }
    }
}

@Composable
private fun AgencyPerformanceExpandableCard(
    agency: AgencyMonthlyPerformance,
    hosts: List<HostMonthlyPerformance>,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val progress = if (agency.nextTierMinCoins <= 0L || agency.remainingToNextTier == 0L) {
        1f
    } else {
        (agency.eligibleHostCoins.toFloat() / agency.nextTierMinCoins.toFloat()).coerceIn(0f, 1f)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = CommCardDark),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CommCardBorder, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = agency.agencyName.ifBlank { "Agency" },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "ID: ${agency.agencyIdCode.ifBlank { agency.agencyUid.take(10) }} • Hosts: ${agency.activeHostCount} active / ${agency.inactiveHostCount} inactive",
                        color = CommTextMuted,
                        fontSize = 11.sp
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(color = CommGold.copy(alpha = 0.2f), shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = "${agency.commissionRatePercent}%",
                            color = CommGold,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Collapse hosts" else "Expand hosts",
                        tint = CommTextMuted
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Tier: ${agency.achievedTierLabel}", color = CommCyan, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (agency.remainingToNextTier > 0L) {
                            "${fmtCoins(agency.remainingToNextTier)} to ${agency.nextTierLabel}"
                        } else {
                            "Max Tier Reached"
                        },
                        color = CommTextMuted,
                        fontSize = 11.sp
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    color = CommGold,
                    trackColor = CommBgDark
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniStatChip("Eligible Coins", fmtCoins(agency.eligibleHostCoins), Color.White, Modifier.weight(1f))
                MiniStatChip("Est. Comm", fmtCoins(agency.estimatedCommission), CommViolet, Modifier.weight(1f))
                MiniStatChip("Pending / Paid", "${fmtCoins(agency.pendingCommission)} / ${fmtCoins(agency.paidCommission)}", CommEmerald, Modifier.weight(1f))
            }

            if (expanded) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Registered Hosts (${hosts.size})",
                    color = CommGold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                if (hosts.isEmpty()) {
                    Text("No verified hosts linked for this period.", color = CommTextMuted, fontSize = 12.sp)
                } else {
                    hosts.forEach { h ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CommBgDark)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${h.hostName.ifBlank { h.hostUid }} (${h.hostLalaId.ifBlank { h.hostUid.take(8) }})",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "Gifts: ${fmtCoins(h.giftCoins)} • Direct: ${fmtCoins(h.directSendCoins)} • ${if (h.active) "Active" else "Inactive"}",
                                    color = if (h.active) CommEmerald else CommTextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Text(
                                text = fmtCoins(h.eligibleCoins),
                                color = CommGold,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommissionTeamManagementTab(state: CommissionUiState) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            DarkSectionCard(title = "Separate Team Commission Accounting") {
                Text(
                    text = "Tracked independently from Agency Monthly Tiers (`team_commission_separate`). " +
                        "Includes Agent V1/V2 parent-child overrides and CEO-configured Staff Role rates (BD Staff, Admin, Super Admin). " +
                        "Configure Staff Role rates in the Tier Settings tab.",
                    color = CommTextMuted,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MiniStatChip("Team Records", "${state.teamStatements.size}", CommCyan, Modifier.weight(1f))
                    MiniStatChip("Earned", fmtCoins(state.teamStatements.sumOf { it.earnedCommission }), CommEmerald, Modifier.weight(1f))
                    MiniStatChip("Pending", fmtCoins(state.teamStatements.sumOf { it.pendingCommission }), CommAmber, Modifier.weight(1f))
                }
            }
        }

        if (state.teamStatements.isEmpty()) {
            item {
                DarkSectionCard(title = "Team Hierarchy Ledger") {
                    Text(
                        text = "No team commission statements for ${state.selectedMonthKey} yet. " +
                            "Configure Team Role rates (if applicable) and tap 'Sync Month'.",
                        color = CommTextMuted,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            items(state.teamStatements, key = { it.id }) { team ->
                TeamCommissionRowCard(team = team)
            }
        }
    }
}

@Composable
private fun TeamCommissionRowCard(team: TeamCommissionStatement) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CommCardDark),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CommCardBorder, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = team.recipientName.ifBlank { team.recipientUid },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "Role: ${team.recipientRole.uppercase(Locale.US)} • Child: ${team.childAgencyName.ifBlank { "Network" }}",
                        color = CommCyan,
                        fontSize = 11.sp
                    )
                }
                Surface(color = CommViolet.copy(alpha = 0.25f), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = "${team.commissionRatePercent}%",
                        color = CommGold,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniStatChip("Eligible Vol", fmtCoins(team.eligibleVolumeCoins), Color.White, Modifier.weight(1f))
                MiniStatChip("Earned", fmtCoins(team.earnedCommission), CommEmerald, Modifier.weight(1f))
                MiniStatChip("Pending / Paid", "${fmtCoins(team.pendingCommission)} / ${fmtCoins(team.paidCommission)}", CommAmber, Modifier.weight(1f))
            }
            Text(
                text = "Ref: ${team.referenceId} • Parent: ${team.parentName.ifBlank { "CEO Direct" }} • Source: ${team.sourceHostName.ifBlank { "Verified Hosts" }}",
                color = CommTextMuted,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun MonthlyTrendLineChart(trends: List<MonthlyTrendPoint>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val maxComm = (trends.maxOfOrNull { it.agencyCommission } ?: 1L).coerceAtLeast(1L)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            val count = trends.size
            if (count == 1) {
                val cx = size.width / 2f
                val cy = size.height * 0.4f
                drawCircle(color = CommGold, radius = 6.dp.toPx(), center = Offset(cx, cy))
                return@Canvas
            }
            val stepX = size.width / (count - 1).coerceAtLeast(1)
            val path = Path()
            trends.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val yNorm = pt.agencyCommission.toFloat() / maxComm.toFloat()
                val y = size.height - (yNorm * (size.height - 18.dp.toPx())) - 8.dp.toPx()
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = CommGold,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
            trends.forEachIndexed { idx, pt ->
                val x = idx * stepX
                val yNorm = pt.agencyCommission.toFloat() / maxComm.toFloat()
                val y = size.height - (yNorm * (size.height - 18.dp.toPx())) - 8.dp.toPx()
                drawCircle(color = CommViolet, radius = 5.dp.toPx(), center = Offset(x, y))
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            trends.forEach { pt ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(pt.monthKey.takeLast(5), color = CommTextMuted, fontSize = 10.sp)
                    Text(fmtCoins(pt.agencyCommission), color = CommGold, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun DarkSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CommCardDark),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CommCardBorder, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
            content()
        }
    }
}

@Composable
internal fun KpiTile(
    title: String,
    value: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CommCardDark),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Text(title, color = CommTextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun MiniStatChip(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(CommBgDark)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, color = CommTextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = valueColor, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

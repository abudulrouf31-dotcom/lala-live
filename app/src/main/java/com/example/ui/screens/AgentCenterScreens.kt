package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.*
import com.example.ui.theme.LocalLalaBrand

// --- AGENT CENTER (Application + Make Money / Manage / Data + Host Application + Rules) ---

@Composable
fun AgentCenterScreen(
    initialSection: String = "Make Money", // Make Money, Manage, Data, AddHost, Invite
    agentProfile: AgentProfile?,
    hostApplications: List<HostApplication>,
    effectivePoints: Long,
    onApplyAsAgent: (String, String) -> Unit,
    onAddHost: (String, String) -> Unit,
    onUpdateHostApp: (String, String) -> Unit,
    onSubmitWithdrawal: (Long, String, String) -> Unit,
    onOpenCoinsTrading: () -> Unit,
    onOpenAgentRanking: () -> Unit,
    onCopied: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    val clipboard = LocalClipboardManager.current

    var activeTab by remember { mutableStateOf(if (initialSection in listOf("Make Money", "Manage", "Data")) initialSection else "Manage") }
    var showFormulaDialog by remember { mutableStateOf(false) }
    var showHostRulesDialog by remember { mutableStateOf(false) }
    var showAddHostDialog by remember { mutableStateOf(initialSection == "AddHost") }
    var showInviteDialog by remember { mutableStateOf(initialSection == "Invite") }
    var showWithdrawDialog by remember { mutableStateOf(false) }
    var hostAppFilter by remember { mutableStateOf("pending") }
    var dataSubTab by remember { mutableStateOf("Overview") }
    var hostSortNewest by remember { mutableStateOf(true) }

    Scaffold(
        topBar = {
            LalaTopBar(
                title = "Agent Center",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onOpenAgentRanking) {
                        Icon(Icons.Default.Leaderboard, contentDescription = "Agent Ranking", tint = brand.gold)
                    }
                    IconButton(onClick = { showHostRulesDialog = true }) {
                        Icon(Icons.Default.HelpOutline, contentDescription = "Agent Rules")
                    }
                }
            )
        }
    ) { padding ->
        if (agentProfile == null) {
            // Agent Application Form
            var agencyName by remember { mutableStateOf("") }
            var country by remember { mutableStateOf("United States") }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    LalaCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)) {
                        Text("Become a Lala Live Agent", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(6.dp))
                        Text("Recruit hosts, build sub-agencies, track live performance analytics, and earn 8%–25% tiered commissions.", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            value = agencyName,
                            onValueChange = { if (it.length <= 80) agencyName = it },
                            label = { Text("Agency Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("agent_apply_name_input")
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = country,
                            onValueChange = { if (it.length <= 40) country = it },
                            label = { Text("Operating Country / Region") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(14.dp))
                        LalaGradientButton(
                            text = "Submit Agency Application",
                            modifier = Modifier.fillMaxWidth(),
                            testTagName = "agent_apply_submit_button",
                            onClick = { onApplyAsAgent(agencyName, country) }
                        )
                    }
                }
                item {
                    LalaCard {
                        Text("Agency Level Commission Table", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        LalaCatalogs.agentTaskLevels.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(row.level, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(row.weeklyTargetPoints, style = MaterialTheme.typography.bodySmall)
                                Text(row.commissionRate, style = MaterialTheme.typography.labelMedium, color = brand.gold)
                            }
                        }
                    }
                }
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Agency Header with Level Badge & Progress Ring
            item {
                LalaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                            val ringColor = brand.gold
                            val trackColor = MaterialTheme.colorScheme.outlineVariant
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawArc(trackColor, 0f, 360f, false, style = Stroke(7.dp.toPx()))
                                val progress = when (agentProfile.agentLevel) {
                                    "S" -> 360f; "A" -> 290f; "B" -> 220f; "C" -> 150f; else -> 80f
                                }
                                drawArc(ringColor, -90f, progress, false, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
                            }
                            Text(agentProfile.agentLevel, style = MaterialTheme.typography.titleLarge, color = brand.gold, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(agentProfile.agencyName, style = MaterialTheme.typography.titleLarge)
                            Text("Status: ${agentProfile.status.uppercase()} • Commission: ${agentProfile.commissionRate}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(4.dp))
                            LalaIdPill(lalaId = agentProfile.inviteCode, onCopied = onCopied)
                        }
                    }
                }
            }

            // 3 Core Tabs: Make Money | Manage | Data
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Make Money", "Manage", "Data").forEach { tab ->
                        FilterChip(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            label = { Text(tab) },
                            modifier = Modifier.testTag("agent_tab_${tab.lowercase().replace(" ", "_")}")
                        )
                    }
                }
            }

            when (activeTab) {
                "Make Money" -> {
                    item {
                        LalaCard(containerColor = brand.goldContainer.copy(alpha = 0.65f)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Earned Today", style = MaterialTheme.typography.labelLarge)
                                    IconButton(onClick = { showFormulaDialog = true }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.HelpOutline, contentDescription = "Earnings Formula", modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text("Accumulated: ${agentProfile.accumulatedEarnings} pts", style = MaterialTheme.typography.labelSmall)
                            }
                            Text("${agentProfile.earnedToday} pts", style = MaterialTheme.typography.displayLarge, color = brand.gold)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { showWithdrawDialog = true }, modifier = Modifier.weight(1f)) { Text("Withdraw") }
                                OutlinedButton(onClick = onOpenCoinsTrading, modifier = Modifier.weight(1f)) { Text("Coins Trading") }
                            }
                        }
                    }
                    item {
                        LalaCard {
                            Text("Earning Tools", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(onClick = { showAddHostDialog = true }, modifier = Modifier.weight(1f)) { Text("Add Host") }
                                FilledTonalButton(onClick = { showInviteDialog = true }, modifier = Modifier.weight(1f)) { Text("Invite Agent") }
                            }
                        }
                    }
                    item {
                        LalaCard {
                            Text("Learn Promotion", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            listOf(
                                "How to coach new hosts for 1h+ daily broadcasts",
                                "Maximizing PK match participation & audience retention",
                                "Recruiting regional sub-agents responsibly"
                            ).forEach { article ->
                                Row(modifier = Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Article, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(article, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                "Manage" -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Super Funds", "Salary", "Rank", "Party").forEach { pill ->
                                AssistChip(onClick = onOpenAgentRanking, label = { Text(pill) })
                            }
                        }
                    }
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Host Applications & Roster (${hostApplications.size})", style = MaterialTheme.typography.titleMedium)
                            Row {
                                TextButton(onClick = { hostSortNewest = !hostSortNewest }) {
                                    Text(if (hostSortNewest) "Newest" else "Oldest")
                                }
                                FilledTonalButton(onClick = { showAddHostDialog = true }) { Text("+ Host") }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("pending", "approved", "quit", "rejected").forEach { st ->
                                FilterChip(selected = hostAppFilter == st, onClick = { hostAppFilter = st }, label = { Text(st.replaceFirstChar { it.uppercase() }) })
                            }
                        }
                    }

                    val filteredApps = hostApplications.filter { it.status == hostAppFilter }
                        .let { if (hostSortNewest) it else it.reversed() }

                    if (filteredApps.isEmpty()) {
                        item {
                            LalaCard {
                                Text("No $hostAppFilter host applications.", style = MaterialTheme.typography.bodyMedium)
                                Text("Tap + Host or Invite Agent to recruit verified broadcasters.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else {
                        items(filteredApps, key = { it.id }) { app ->
                            LalaCard {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${app.hostName} (${app.hostLalaId})", style = MaterialTheme.typography.titleSmall)
                                        Text("Type: ${app.requestType.uppercase()} • ${formatTimestamp(app.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (app.status == "pending") {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            FilledTonalButton(onClick = { onUpdateHostApp(app.id, "approved") }) { Text("Approve") }
                                            TextButton(onClick = { onUpdateHostApp(app.id, "rejected") }) { Text("Reject") }
                                        }
                                    } else {
                                        Text(app.status.uppercase(), style = MaterialTheme.typography.labelMedium, color = brand.gold)
                                    }
                                }
                            }
                        }
                    }
                }

                "Data" -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Overview", "Host Analysis", "Income Analysis").forEach { sub ->
                                FilterChip(selected = dataSubTab == sub, onClick = { dataSubTab = sub }, label = { Text(sub) })
                            }
                        }
                    }
                    when (dataSubTab) {
                        "Overview" -> item {
                            LalaCard {
                                Text("Agency Telemetry Overview", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(10.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("${agentProfile.hostCount}", style = MaterialTheme.typography.headlineMedium)
                                        Text("Active Hosts", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("${agentProfile.subAgentCount}", style = MaterialTheme.typography.headlineMedium)
                                        Text("Sub-Agents", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text("${agentProfile.commissionRate}%", style = MaterialTheme.typography.headlineMedium, color = brand.gold)
                                        Text("Tier Rate", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                        "Host Analysis" -> item {
                            LalaCard {
                                Text("Host Tier Distribution (S–F)", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(12.dp))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    val approvedCount = hostApplications.count { it.status == "approved" }.toFloat()
                                    val pendingCount = hostApplications.count { it.status == "pending" }.toFloat()
                                    DonutAnalyticsChart(
                                        segments = listOf(
                                            brand.gold to approvedCount.coerceAtLeast(1f),
                                            MaterialTheme.colorScheme.primary to pendingCount.coerceAtLeast(0.5f),
                                            brand.cyan to 0.5f
                                        ),
                                        centerLabel = "${hostApplications.size}\nHosts"
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Approved Hosts: ${approvedCount.toInt()}", style = MaterialTheme.typography.bodySmall)
                                        Text("Pending Review: ${pendingCount.toInt()}", style = MaterialTheme.typography.bodySmall)
                                        Text("Level Target: ${agentProfile.agentLevel}", style = MaterialTheme.typography.labelMedium, color = brand.gold)
                                    }
                                }
                            }
                        }
                        else -> item {
                            LalaCard {
                                Text("Income Analysis Trend (7 Days)", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(10.dp))
                                LineAnalyticsChart(
                                    values = listOf(0f, 0f, 0f, 0f, 0f, 0f, agentProfile.earnedToday.toFloat()),
                                    lineColor = brand.gold
                                )
                                Text("Real-time daily points chart updates automatically from verified agency settlements.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFormulaDialog) {
        AlertDialog(
            onDismissRequest = { showFormulaDialog = false },
            title = { Text("Agent Earnings Formula") },
            text = { Text("Agent Commission = (Verified Host Valid Points × Your Agency Tier Rate) + Sub-Agent Override Bonus.\nCurrent Tier: Level ${agentProfile?.agentLevel ?: "D"} (${agentProfile?.commissionRate ?: 8}%).") },
            confirmButton = { Button(onClick = { showFormulaDialog = false }) { Text("Got It") } }
        )
    }

    if (showHostRulesDialog) {
        AlertDialog(
            onDismissRequest = { showHostRulesDialog = false },
            title = { Text("5 Host Application Rules") },
            text = {
                Text(
                    "1. Hosts may bind to only one active agency at a time.\n" +
                        "2. Host quit requests require agency review or 7-day cooling period.\n" +
                        "3. Fake accounts or self-gifting forfeit agency commission.\n" +
                        "4. Valid live days require >= 1 hour continuous public stream.\n" +
                        "5. Disputes can be escalated directly to the CEO Support Desk."
                )
            },
            confirmButton = { Button(onClick = { showHostRulesDialog = false }) { Text("Understood") } }
        )
    }

    if (showAddHostDialog) {
        var hostName by remember { mutableStateOf("") }
        var hostLalaId by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddHostDialog = false },
            title = { Text("Add Host to Agency") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = hostName, onValueChange = { hostName = it }, label = { Text("Host Name") }, singleLine = true)
                    OutlinedTextField(value = hostLalaId, onValueChange = { hostLalaId = it }, label = { Text("Host Lala ID") }, singleLine = true)
                }
            },
            dismissButton = { TextButton(onClick = { showAddHostDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    onAddHost(hostName, hostLalaId)
                    showAddHostDialog = false
                }) { Text("Send Invite") }
            }
        )
    }

    if (showInviteDialog && agentProfile != null) {
        val link = "https://lalalive.app/agency?code=${agentProfile.inviteCode}"
        AlertDialog(
            onDismissRequest = { showInviteDialog = false },
            title = { Text("Invite Sub-Agent") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Share your official agency recruitment link:")
                    Text(link, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            },
            confirmButton = {
                Button(onClick = {
                    clipboard.setText(AnnotatedString(link))
                    onCopied("Copied agency invite link")
                    showInviteDialog = false
                }) { Text("Copy Link") }
            }
        )
    }

    if (showWithdrawDialog) {
        var amt by remember { mutableStateOf("") }
        var account by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showWithdrawDialog = false },
            title = { Text("Agency Points Withdrawal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Available Points: $effectivePoints", style = MaterialTheme.typography.labelMedium)
                    OutlinedTextField(value = amt, onValueChange = { amt = it.filter(Char::isDigit) }, label = { Text("Points to Withdraw") }, singleLine = true)
                    OutlinedTextField(value = account, onValueChange = { account = it }, label = { Text("Bank / Payout Reference") }, singleLine = true)
                }
            },
            dismissButton = { TextButton(onClick = { showWithdrawDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    onSubmitWithdrawal(amt.toLongOrNull() ?: 0L, "Agency Payout", account)
                    showWithdrawDialog = false
                }) { Text("Submit") }
            }
        )
    }
}

// --- AGENT RANKING ---

@Composable
fun AgentRankingScreen(
    agents: List<AgentProfile>,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var tab by remember { mutableStateOf("Income") } // Count, Income, Elite Agent
    val sorted = remember(agents, tab) {
        when (tab) {
            "Count" -> agents.sortedByDescending { it.hostCount }
            "Elite Agent" -> agents.filter { it.agentLevel in listOf("S", "A", "B") }.sortedByDescending { it.accumulatedEarnings }
            else -> agents.sortedByDescending { it.accumulatedEarnings }
        }
    }

    Scaffold(topBar = { LalaTopBar(title = "Agent Ranking", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Count", "Income", "Elite Agent").forEach { t ->
                        FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(t) })
                    }
                }
            }
            if (sorted.isEmpty()) {
                item {
                    LalaEmptyState(
                        title = "No Approved Agencies Ranked Yet",
                        subtitle = "Approved agencies appear here automatically sorted by Host Count, Income, and Elite Tier."
                    )
                }
            } else {
                items(sorted.mapIndexed { i, a -> i to a }) { (idx, ag) ->
                    LalaCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("#${idx + 1}", style = MaterialTheme.typography.titleMedium, color = brand.gold, modifier = Modifier.width(34.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${ag.agencyName} • Lv.${ag.agentLevel}", style = MaterialTheme.typography.titleSmall)
                                Text("${ag.country} • ${ag.hostCount} hosts", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${ag.accumulatedEarnings} pts", style = MaterialTheme.typography.labelLarge, color = brand.gold)
                        }
                    }
                }
            }
        }
    }
}

// --- COINS TRADING (Exchange Coins Packages + Customize + Verification Code + Details Ledger) ---

@Composable
fun CoinsTradingScreen(
    effectiveCoins: Long,
    effectivePoints: Long,
    transactions: List<WalletTransaction>,
    onExchange: (Long, Long, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var selectedPkg by remember { mutableStateOf(LalaCatalogs.coinExchangePackages.first()) }
    var customPoints by remember { mutableStateOf("") }
    var useCustom by remember { mutableStateOf(false) }
    var verifyCode by remember { mutableStateOf("") }
    val captchaCode = remember { (1000..9999).random().toString() }
    var ledgerFilter by remember { mutableStateOf("All") } // All, Gains, Expenses
    var showRules by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            LalaTopBar(
                title = "Coins Trading",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showRules = true }) {
                        Icon(Icons.Default.HelpOutline, contentDescription = "Trading Rules")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                LalaCard(containerColor = brand.goldContainer.copy(alpha = 0.65f)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Points Account", style = MaterialTheme.typography.labelSmall)
                            Text("$effectivePoints pts", style = MaterialTheme.typography.titleLarge)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Coins Account", style = MaterialTheme.typography.labelSmall)
                            Text("$effectiveCoins coins", style = MaterialTheme.typography.titleLarge, color = brand.gold)
                        }
                    }
                }
            }
            item {
                Text("Exchange Coins Packages", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LalaCatalogs.coinExchangePackages.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { pkg ->
                                val sel = !useCustom && selectedPkg == pkg
                                LalaCard(
                                    modifier = Modifier.weight(1f),
                                    onClick = { useCustom = false; selectedPkg = pkg },
                                    borderColor = if (sel) brand.gold else MaterialTheme.colorScheme.outlineVariant
                                ) {
                                    Text("${pkg.coinsReceived} Coins", style = MaterialTheme.typography.titleSmall, color = brand.gold)
                                    Text("${pkg.pointsCost} pts • ${pkg.bonusLabel}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            item {
                LalaCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Customize Points Exchange", style = MaterialTheme.typography.titleSmall)
                        Switch(checked = useCustom, onCheckedChange = { useCustom = it })
                    }
                    if (useCustom) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = customPoints,
                            onValueChange = { customPoints = it.filter(Char::isDigit) },
                            label = { Text("Custom Points Amount") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = verifyCode,
                            onValueChange = { if (it.length <= 6) verifyCode = it },
                            label = { Text("Verification Code") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                            Text(captchaCode, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    LalaGradientButton(
                        text = "Confirm Exchange",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (verifyCode.trim() != captchaCode) {
                                onExchange(0L, 0L, "")
                            } else {
                                val pts = if (useCustom) customPoints.toLongOrNull() ?: 0L else selectedPkg.pointsCost.toLong()
                                val coins = if (useCustom) (pts * 95L) / 100L else selectedPkg.coinsReceived.toLong()
                                onExchange(pts, coins, verifyCode)
                                verifyCode = ""
                            }
                        }
                    )
                }
            }
            item {
                Text("Trading Details Ledger", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    listOf("All", "Gains", "Expenses").forEach { f ->
                        FilterChip(selected = ledgerFilter == f, onClick = { ledgerFilter = f }, label = { Text(f) })
                    }
                }
            }
            val filtered = transactions.filter {
                when (ledgerFilter) {
                    "Gains" -> it.direction == "gain"
                    "Expenses" -> it.direction == "expense"
                    else -> true
                }
            }
            items(filtered, key = { it.id }) { tx ->
                LalaCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tx.title, style = MaterialTheme.typography.titleSmall)
                            Text("${tx.accountType} • ${formatTimestamp(tx.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text = "${if (tx.direction == "gain") "+" else "-"}${tx.amount}",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (tx.direction == "gain") brand.emerald else brand.rose
                        )
                    }
                }
            }
        }
    }

    if (showRules) {
        AlertDialog(
            onDismissRequest = { showRules = false },
            title = { Text("Coins Trading Rules") },
            text = { Text("Enter the displayed 4-digit verification code to confirm Points-to-Coins exchange. All exchanges are recorded in your immutable Firestore transaction ledger.") },
            confirmButton = { Button(onClick = { showRules = false }) { Text("OK") } }
        )
    }
}

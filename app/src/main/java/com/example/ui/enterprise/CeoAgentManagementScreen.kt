package com.example.ui.enterprise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.data.agent.*
import com.example.ui.agent.AdvancedFinancialReportDialog
import com.example.ui.agent.AgencyNetworkTreeDialog
import com.example.ui.agent.CommissionSimulatorDialog
import com.example.ui.agent.SmartNotificationCenterDialog
import com.example.ui.theme.LalaLiveTheme
import com.example.ui.theme.LocalLalaBrand
import com.example.viewmodel.AgentManagementViewModel
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

private fun fmt(v: Long): String = NumberFormat.getNumberInstance(Locale.US).format(v)

/**
 * CEO Super Admin — AGENT MANAGEMENT Control Center.
 * Strictly gated to CEO (`abudulrouf31@gmail.com`).
 * Controls:
 * 1. Agents (Create/Promote, Activate/Suspend/Remove preserving children, `canCreateSubAgency` toggle, commission %)
 * 2. Agencies (Parent-Child hierarchy view, Direct Agency Transfer with cycle protection)
 * 3. Hosts (Full visibility across all agencies)
 * 4. Requests (2-stage Agency Removal Final Approval, Agency Transfer, Host Removal & Host Transfer)
 * 5. Finance (Agent Wallets, Commission Ledger, Withdrawal Approvals, Mandatory-Reason Coin Adjustment)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CeoAgentManagementScreen(
    isCeo: Boolean,
    allUsers: List<UserProfile>,
    allAgencies: List<AgentProfile>,
    allHosts: List<HostRecord>,
    agentVm: AgentManagementViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val allWallets by agentVm.allAgentWallets.collectAsState()
    val allLedger by agentVm.allCommissionLedger.collectAsState()
    val allWithdrawals by agentVm.allAgentWithdrawals.collectAsState()
    val allAgencyTransfers by agentVm.allAgencyTransferRequests.collectAsState()
    val allAgencyRemovals by agentVm.allAgencyRemovalRequests.collectAsState()
    val allHostTransfers by agentVm.allHostTransferRequests.collectAsState()
    val allHostRemovals by agentVm.allHostRemovalRequests.collectAsState()

    // V2 CEO Intelligence & Ops StateFlows
    val rankConfig by agentVm.rankConfig.collectAsState()
    val allMonthlyTargets by agentVm.allMonthlyTargets.collectAsState()
    val allTeamMembers by agentVm.allTeamMembers.collectAsState()
    val ceoNotifications by agentVm.ceoSmartNotifications.collectAsState()
    val fraudAlerts by agentVm.fraudAlerts.collectAsState()
    val liveFraudCandidates by agentVm.liveFraudCandidates.collectAsState()
    val allSupportTickets by agentVm.allSupportTickets.collectAsState()
    val activeTicketReplies by agentVm.activeTicketReplies.collectAsState()
    val structuredAuditLogs by agentVm.structuredCeoAuditLogs.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showCreateAgentDialog by remember { mutableStateOf(false) }
    var editingAgent by remember { mutableStateOf<AgentProfile?>(null) }
    var removingAgent by remember { mutableStateOf<AgentProfile?>(null) }
    var transferringAgency by remember { mutableStateOf<AgentProfile?>(null) }
    var adjustingWalletAgent by remember { mutableStateOf<AgentProfile?>(null) }
    var showNetworkTree by remember { mutableStateOf(false) }
    var showSimulator by remember { mutableStateOf(false) }
    var showGlobalReport by remember { mutableStateOf(false) }
    var showCeoNotifications by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    val activeAgents = remember(allAgencies) {
        allAgencies.filter { it.agentPrivilegeActive || it.agentPrivilegeStatus != "none" }
    }
    val pendingRequestsCount = remember(allAgencyRemovals, allAgencyTransfers, allHostRemovals, allHostTransfers) {
        allAgencyRemovals.count { it.status == "pending_ceo" || it.status == "pending_agent" } +
            allAgencyTransfers.count { it.status == "pending_ceo" } +
            allHostRemovals.count { it.status == "pending_ceo" || it.status == "pending_agent" } +
            allHostTransfers.count { it.status == "pending_ceo" }
    }
    val openFraudCount = remember(fraudAlerts, liveFraudCandidates) {
        val persistedIds = fraudAlerts.map { it.id }.toSet()
        fraudAlerts.count { it.investigationStatus in listOf("open", "investigating", "escalated") } +
            liveFraudCandidates.count { it.id !in persistedIds }
    }
    val openTicketsCount = remember(allSupportTickets) {
        allSupportTickets.count { it.status in listOf("open", "in_progress", "waiting_for_agent") }
    }
    val unreadNotifCount = remember(ceoNotifications) { ceoNotifications.count { !it.read } }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        agentVm.snackbar.collect { msg -> snackbarHostState.showSnackbar(msg) }
    }

    LalaLiveTheme(darkTheme = true) {
        val brand = LocalLalaBrand.current
        val colors = MaterialTheme.colorScheme

        Scaffold(
            containerColor = colors.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surface),
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("ceo_agent_mgmt_back")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = {
                        Column {
                            Text("CEO Agent Control Center V2", fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${activeAgents.size} Agents • ${allAgencies.size} Agencies • $pendingRequestsCount Pending",
                                style = MaterialTheme.typography.labelSmall,
                                color = brand.gold
                            )
                        }
                    },
                    actions = {
                        if (isCeo) {
                            IconButton(
                                onClick = { showNetworkTree = true },
                                modifier = Modifier.testTag("ceo_open_network_tree_btn")
                            ) {
                                Icon(Icons.Default.AccountTree, contentDescription = "Agency Network Tree", tint = brand.cyan)
                            }
                            IconButton(
                                onClick = { showCeoNotifications = true },
                                modifier = Modifier.testTag("ceo_open_notifications_btn")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (unreadNotifCount > 0) {
                                            Badge { Text(unreadNotifCount.coerceAtMost(99).toString()) }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Default.Notifications, contentDescription = "CEO Notifications", tint = brand.gold)
                                }
                            }
                            IconButton(
                                onClick = { showCreateAgentDialog = true },
                                modifier = Modifier.testTag("ceo_create_agent_btn")
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = "Create New Agent", tint = brand.emerald)
                            }
                        }
                    }
                )
            }
        ) { padding ->
            if (!isCeo) {
                Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Text("Restricted: CEO Super Admin access required.", color = colors.error, fontWeight = FontWeight.Bold)
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .navigationBarsPadding()
                ) {
                    ScrollableTabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = colors.surface,
                        edgePadding = 12.dp
                    ) {
                        listOf(
                            "Agents (${activeAgents.size})",
                            "Agencies (${allAgencies.size})",
                            "Hosts (${allHosts.size})",
                            "Requests ($pendingRequestsCount)",
                            "Finance (${allWithdrawals.count { it.status == "pending" }})",
                            "Targets & Rank",
                            "Team (${allTeamMembers.size})",
                            "Fraud ($openFraudCount)",
                            "Support ($openTicketsCount)",
                            "Bulk & Audit"
                        ).forEachIndexed { idx, title ->
                            Tab(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                text = { Text(title, fontSize = 12.sp, maxLines = 1) },
                                modifier = Modifier.testTag("ceo_agent_tab_$idx")
                            )
                        }
                    }

                    if (selectedTab in listOf(0, 1, 2, 5, 6)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search agent, agency, UID, ID, or host...", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }

                    when (selectedTab) {
                        5 -> CeoTargetsAndRankContent(
                            allAgencies = allAgencies,
                            allHosts = allHosts,
                            allWallets = allWallets,
                            allLedger = allLedger,
                            allTargets = allMonthlyTargets,
                            fraudAlerts = fraudAlerts,
                            rankConfig = rankConfig,
                            searchQuery = searchQuery,
                            agentVm = agentVm
                        )
                        6 -> CeoTeamRolesContent(
                            allAgents = activeAgents.ifEmpty { allAgencies },
                            allUsers = allUsers,
                            allTeamMembers = allTeamMembers,
                            searchQuery = searchQuery,
                            agentVm = agentVm
                        )
                        7 -> CeoFraudMonitoringContent(
                            liveCandidates = liveFraudCandidates,
                            persistedAlerts = fraudAlerts,
                            agentVm = agentVm
                        )
                        8 -> CeoSupportDisputesContent(
                            tickets = allSupportTickets,
                            activeReplies = activeTicketReplies,
                            agentVm = agentVm
                        )
                        9 -> CeoBulkAndAuditContent(
                            allAgencies = allAgencies,
                            allHosts = allHosts,
                            auditLogs = structuredAuditLogs,
                            agentVm = agentVm
                        )
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            when (selectedTab) {
                            // TAB 0: AGENTS
                            0 -> {
                                val list = activeAgents.filter { ag ->
                                    searchQuery.isBlank() ||
                                        ag.agencyName.contains(searchQuery, ignoreCase = true) ||
                                        (ag.ownerName ?: "").contains(searchQuery, ignoreCase = true) ||
                                        (ag.agencyIdCode ?: "").contains(searchQuery, ignoreCase = true)
                                }
                                if (list.isEmpty()) {
                                    item {
                                        Surface(shape = RoundedCornerShape(16.dp), color = colors.surfaceVariant) {
                                            Text(
                                                "No CEO-activated Agents yet. Tap 'New Agent' to promote an existing Agency Owner or create a new Agent.",
                                                modifier = Modifier.padding(16.dp),
                                                color = colors.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                items(list, key = { it.agentUid }) { agent ->
                                    val children = allAgencies.filter { it.parentAgentUid == agent.agentUid }
                                    val wallet = allWallets.firstOrNull { it.agentUid == agent.agentUid }
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = colors.surfaceVariant.copy(alpha = 0.72f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (agent.agentPrivilegeActive) brand.gold.copy(alpha = 0.45f) else colors.outlineVariant
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        "${agent.agencyName} (${agent.agentLevel} • ${agent.commissionRate}%)",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 15.sp,
                                                        color = colors.onSurface
                                                    )
                                                    Text(
                                                        "Owner: ${agent.ownerName ?: "Creator"} • ID: ${agent.agencyIdCode ?: agent.inviteCode}",
                                                        fontSize = 11.5.sp,
                                                        color = colors.onSurfaceVariant
                                                    )
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = if (agent.agentPrivilegeActive) brand.emerald.copy(alpha = 0.16f) else colors.errorContainer
                                                ) {
                                                    Text(
                                                        agent.agentPrivilegeStatus.uppercase(),
                                                        color = if (agent.agentPrivilegeActive) brand.emerald else colors.error,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                "Sub-Agencies: ${children.size} • Create Sub-Agency: ${if (agent.canCreateSubAgency) "ENABLED" else "LOCKED"} • Wallet Avail: ${fmt(wallet?.availableCoins ?: 0L)}",
                                                fontSize = 11.5.sp,
                                                color = brand.cyan
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = { editingAgent = agent },
                                                    modifier = Modifier.weight(1f).testTag("ceo_edit_agent_${agent.agentUid}")
                                                ) { Text("Permissions", fontSize = 11.5.sp) }
                                                OutlinedButton(
                                                    onClick = { adjustingWalletAgent = agent },
                                                    modifier = Modifier.weight(1f)
                                                ) { Text("Wallet", fontSize = 11.5.sp) }
                                                OutlinedButton(
                                                    onClick = { removingAgent = agent },
                                                    border = BorderStroke(1.dp, colors.error),
                                                    modifier = Modifier.weight(1f)
                                                ) { Text("Remove", color = colors.error, fontSize = 11.5.sp) }
                                            }
                                        }
                                    }
                                }
                            }

                            // TAB 1: ALL AGENCIES & PARENT-CHILD HIERARCHY
                            1 -> {
                                item {
                                    Button(
                                        onClick = { showNetworkTree = true },
                                        modifier = Modifier.fillMaxWidth().testTag("ceo_agencies_tree_btn")
                                    ) {
                                        Icon(Icons.Default.AccountTree, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Open Complete Visual Agency Network Tree")
                                    }
                                }
                                val list = allAgencies.filter { ag ->
                                    searchQuery.isBlank() ||
                                        ag.agencyName.contains(searchQuery, ignoreCase = true) ||
                                        (ag.parentAgencyName ?: "").contains(searchQuery, ignoreCase = true) ||
                                        ag.inviteCode.contains(searchQuery, ignoreCase = true) ||
                                        ag.agentUid.contains(searchQuery, ignoreCase = true)
                                }
                                items(list, key = { it.agentUid }) { agency ->
                                    val parentAgent = allAgencies.firstOrNull { it.agentUid == agency.parentAgentUid }
                                    val diffRate = if (parentAgent != null) {
                                        AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(parentAgent.commissionRate, agency.commissionRate)
                                    } else 0
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = colors.surfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(agency.agencyName, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                                                Text("${agency.commissionRate}%", color = brand.gold, fontWeight = FontWeight.ExtraBold)
                                            }
                                            Text(
                                                "Code: ${agency.inviteCode} • ID: ${agency.agencyIdCode ?: "AG"} • Hosts: ${agency.hostCount}",
                                                fontSize = 11.5.sp,
                                                color = colors.onSurfaceVariant
                                            )
                                            Text(
                                                if (parentAgent != null) {
                                                    "Parent Agent: ${parentAgent.agencyName} (${parentAgent.commissionRate}%) → Override Diff: $diffRate%"
                                                } else {
                                                    "Parent: Direct CEO Management (Top-Level)"
                                                },
                                                fontSize = 11.5.sp,
                                                color = brand.emerald
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedButton(
                                                    onClick = { transferringAgency = agency },
                                                    modifier = Modifier.weight(1f)
                                                ) { Text("Assign / Transfer Parent", fontSize = 11.5.sp) }
                                                if (!agency.agentPrivilegeActive) {
                                                    FilledTonalButton(
                                                        onClick = { editingAgent = agency },
                                                        modifier = Modifier.weight(1f)
                                                    ) { Text("Promote to Agent", fontSize = 11.5.sp) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // TAB 2: HOSTS
                            2 -> {
                                val list = allHosts.filter { h ->
                                    searchQuery.isBlank() ||
                                        h.hostName.contains(searchQuery, ignoreCase = true) ||
                                        h.hostLalaId.contains(searchQuery, ignoreCase = true) ||
                                        (h.agencyName ?: "").contains(searchQuery, ignoreCase = true)
                                }
                                items(list, key = { it.hostUid }) { host ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = colors.surfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text("${host.hostName} (ID ${host.hostLalaId})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                                Text("Agency: ${host.agencyName ?: "Independent"} • Comm: ${host.commissionRate}% • Grade ${AgentHierarchyAndCommissionEngine.classifyHostGrade(host)}", fontSize = 11.5.sp, color = colors.onSurfaceVariant)
                                            }
                                            Text("${fmt(host.totalPointsEarned.toLong())} pts", color = brand.gold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }

                            // TAB 3: REQUESTS (2-STAGE AGENCY REMOVALS, TRANSFERS, HOST REMOVALS/TRANSFERS)
                            3 -> {
                                item {
                                    Text("Agency Removal Requests (${allAgencyRemovals.size})", fontWeight = FontWeight.Bold, color = brand.gold, fontSize = 14.sp)
                                }
                                if (allAgencyRemovals.isEmpty()) {
                                    item { Text("No agency removal requests.", color = colors.onSurfaceVariant, fontSize = 12.sp) }
                                } else {
                                    items(allAgencyRemovals, key = { it.id }) { req ->
                                        Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text(req.agencyName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                                    Text(req.status.uppercase(), color = brand.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                }
                                                Text("Current Agent: ${req.currentAgentName} • Reason: ${req.reason}", fontSize = 11.5.sp, color = colors.onSurfaceVariant)
                                                if (req.status in listOf("pending_ceo", "pending_agent")) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Button(
                                                            onClick = { agentVm.ceoReviewAgencyRemoval(req, true, null, "Final CEO approval (Direct Management)", allAgencies) },
                                                            colors = ButtonDefaults.buttonColors(containerColor = brand.emerald, contentColor = Color.Black),
                                                            modifier = Modifier.weight(1f).testTag("ceo_approve_agency_removal_${req.id}")
                                                        ) { Text("CEO Approve Unlink", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                                                        OutlinedButton(
                                                            onClick = { agentVm.ceoReviewAgencyRemoval(req, false, null, "Rejected by CEO", allAgencies) },
                                                            border = BorderStroke(1.dp, colors.error),
                                                            modifier = Modifier.weight(1f)
                                                        ) { Text("Reject", color = colors.error, fontSize = 11.5.sp) }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                item {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Agency Transfer Requests (${allAgencyTransfers.size})", fontWeight = FontWeight.Bold, color = brand.gold, fontSize = 14.sp)
                                }
                                items(allAgencyTransfers, key = { it.id }) { tr ->
                                    Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("${tr.agencyName} → ${tr.toAgentName ?: "Direct CEO"}", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                                Text(tr.status.uppercase(), color = brand.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Text("Reason: ${tr.reason}", fontSize = 11.5.sp, color = colors.onSurfaceVariant)
                                            if (tr.status == "pending_ceo") {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = { agentVm.ceoReviewAgencyTransfer(tr, true, "Approved by CEO", allAgencies) },
                                                        modifier = Modifier.weight(1f)
                                                    ) { Text("Approve Transfer", fontSize = 11.5.sp) }
                                                    OutlinedButton(
                                                        onClick = { agentVm.ceoReviewAgencyTransfer(tr, false, "Rejected by CEO", allAgencies) },
                                                        modifier = Modifier.weight(1f)
                                                    ) { Text("Reject", fontSize = 11.5.sp) }
                                                }
                                            }
                                        }
                                    }
                                }

                                item {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Host Removal & Transfer Requests (${allHostRemovals.size + allHostTransfers.size})", fontWeight = FontWeight.Bold, color = brand.gold, fontSize = 14.sp)
                                }
                                items(allHostRemovals, key = { it.id }) { hr ->
                                    Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("Host Leave: ${hr.hostName}", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                                Text(hr.status.uppercase(), color = brand.cyan, fontSize = 11.sp)
                                            }
                                            Text("Agency: ${hr.agencyName} • ${hr.reason}", fontSize = 11.5.sp, color = colors.onSurfaceVariant)
                                            if (hr.status in listOf("pending_ceo", "pending_agent")) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = { agentVm.ceoReviewHostRemoval(hr, true, "Approved by CEO") },
                                                        modifier = Modifier.weight(1f)
                                                    ) { Text("Approve", fontSize = 11.5.sp) }
                                                    OutlinedButton(
                                                        onClick = { agentVm.ceoReviewHostRemoval(hr, false, "Rejected by CEO") },
                                                        modifier = Modifier.weight(1f)
                                                    ) { Text("Reject", fontSize = 11.5.sp) }
                                                }
                                            }
                                        }
                                    }
                                }
                                items(allHostTransfers, key = { it.id }) { ht ->
                                    Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("Host Transfer: ${ht.hostName}", fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                                Text(ht.status.uppercase(), color = brand.cyan, fontSize = 11.sp)
                                            }
                                            Text("${ht.fromAgencyName} → ${ht.toAgencyName}", fontSize = 11.5.sp, color = colors.onSurfaceVariant)
                                            if (ht.status == "pending_ceo") {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = { agentVm.ceoReviewHostTransfer(ht, true, "Approved by CEO") },
                                                        modifier = Modifier.weight(1f)
                                                    ) { Text("Approve", fontSize = 11.5.sp) }
                                                    OutlinedButton(
                                                        onClick = { agentVm.ceoReviewHostTransfer(ht, false, "Rejected by CEO") },
                                                        modifier = Modifier.weight(1f)
                                                    ) { Text("Reject", fontSize = 11.5.sp) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // TAB 4: FINANCE (AGENT WITHDRAWALS, WALLETS, SIMULATOR & PDF/CSV EXPORT)
                            else -> {
                                item {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { showGlobalReport = true },
                                            modifier = Modifier.weight(1f).testTag("ceo_open_global_report_btn")
                                        ) {
                                            Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("PDF / CSV Report", fontSize = 11.5.sp)
                                        }
                                        FilledTonalButton(
                                            onClick = { showSimulator = true },
                                            modifier = Modifier.weight(1f).testTag("ceo_open_simulator_btn")
                                        ) {
                                            Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Commission Sim", fontSize = 11.5.sp)
                                        }
                                    }
                                }
                                item {
                                    Text("Agent Withdrawal Requests (${allWithdrawals.size})", fontWeight = FontWeight.Bold, color = brand.gold, fontSize = 14.sp)
                                }
                                if (allWithdrawals.isEmpty()) {
                                    item { Text("No Agent withdrawals yet.", color = colors.onSurfaceVariant, fontSize = 12.sp) }
                                } else {
                                    items(allWithdrawals, key = { it.id }) { wd ->
                                        Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                    Text("${wd.agencyName} • ${fmt(wd.amountCoins)} coins", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                                    Text(wd.status.uppercase(), color = brand.gold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                }
                                                Text("${wd.payoutMethod} • ${wd.accountHint}", fontSize = 11.5.sp, color = colors.onSurfaceVariant)
                                                if (wd.status in listOf("pending", "approved")) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Button(
                                                            onClick = { agentVm.ceoReviewAgentWithdrawal(wd, true, "Paid by CEO") },
                                                            colors = ButtonDefaults.buttonColors(containerColor = brand.emerald, contentColor = Color.Black),
                                                            modifier = Modifier.weight(1f)
                                                        ) { Text("Approve & Pay", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                                                        OutlinedButton(
                                                            onClick = { agentVm.ceoReviewAgentWithdrawal(wd, false, "Rejected by CEO") },
                                                            border = BorderStroke(1.dp, colors.error),
                                                            modifier = Modifier.weight(1f)
                                                        ) { Text("Reject & Refund", color = colors.error, fontSize = 11.5.sp) }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                item {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Recent Agent Commission Ledger (${allLedger.size})", fontWeight = FontWeight.Bold, color = brand.gold, fontSize = 14.sp)
                                }
                                items(allLedger.take(30), key = { it.id }) { row ->
                                    Surface(shape = RoundedCornerShape(12.dp), color = colors.surfaceVariant.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                                        Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text("${row.childAgencyName} (${row.parentCommissionRate}% - ${row.childCommissionRate}% = ${row.diffCommissionRate}%)", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("Tx ${row.sourceTxId.take(14)} • Gross ${row.grossCoins} • ${row.commissionCategory}", fontSize = 11.sp, color = colors.onSurfaceVariant)
                                            }
                                            Text(
                                                "${if (row.commissionCoins >= 0) "+" else ""}${row.commissionCoins}",
                                                color = if (row.commissionCoins >= 0) brand.emerald else colors.error,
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
        }
    }

        // --- V2 MODALS: GLOBAL NETWORK TREE, SIMULATOR, FINANCIAL EXPORT, SMART NOTIFICATIONS ---
        if (showNetworkTree) {
            AgencyNetworkTreeDialog(
                viewerUid = agentVm.uid,
                isCeo = true,
                allAgencies = allAgencies,
                walletsByUid = allWallets.associateBy { it.agentUid },
                hostsByAgencyUid = allHosts.groupBy { it.agencyUid ?: "" },
                targetsByAgencyUid = allMonthlyTargets.associateBy { it.agencyUid },
                fraudCountByAgencyUid = fraudAlerts.filter { it.investigationStatus != "cleared" }.groupingBy { it.agencyId }.eachCount(),
                rankConfig = rankConfig,
                onRequestTransfer = { ag ->
                    showNetworkTree = false
                    transferringAgency = ag
                },
                onDismiss = { showNetworkTree = false }
            )
        }

        if (showSimulator) {
            CommissionSimulatorDialog(
                initialParentRate = 20,
                onDismiss = { showSimulator = false }
            )
        }

        if (showGlobalReport) {
            val aggregatedWallet = remember(allWallets) {
                AgentWallet(
                    agentUid = "ceo_global",
                    agencyName = "LALA LIVE Global Agency Network",
                    availableCoins = allWallets.sumOf { it.availableCoins },
                    pendingCoins = allWallets.sumOf { it.pendingCoins },
                    withdrawnCoins = allWallets.sumOf { it.withdrawnCoins },
                    totalEarnedCoins = allWallets.sumOf { it.totalEarnedCoins }
                )
            }
            AdvancedFinancialReportDialog(
                agencyName = "LALA LIVE Global Network",
                ledger = allLedger,
                wallet = aggregatedWallet,
                withdrawals = allWithdrawals,
                onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                onDismiss = { showGlobalReport = false }
            )
        }

        if (showCeoNotifications) {
            SmartNotificationCenterDialog(
                notifications = ceoNotifications,
                onMarkRead = { agentVm.markNotificationRead(it) },
                onMarkAllRead = { agentVm.markAllNotificationsRead(ceoNotifications) },
                onDismiss = { showCeoNotifications = false }
            )
        }

        // --- DIALOG 1: CREATE OR PROMOTE AGENT ---
        if (showCreateAgentDialog) {
            var selectedUserUid by remember { mutableStateOf(allUsers.firstOrNull()?.userId ?: "") }
            var agencyName by remember { mutableStateOf("") }
            var country by remember { mutableStateOf("Pakistan") }
            var rateText by remember { mutableStateOf("20") }
            var level by remember { mutableStateOf("S") }
            var canCreateSub by remember { mutableStateOf(true) }
            var canManageSub by remember { mutableStateOf(true) }
            var canTransfer by remember { mutableStateOf(true) }
            var canApproveHost by remember { mutableStateOf(true) }

            AlertDialog(
                onDismissRequest = { showCreateAgentDialog = false },
                title = { Text("Create / Promote Agent (CEO)") },
                text = {
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { Text("Select User / Agency Owner:", style = MaterialTheme.typography.labelMedium) }
                        items(allUsers.take(15), key = { it.userId }) { u ->
                            FilterChip(
                                selected = selectedUserUid == u.userId,
                                onClick = {
                                    selectedUserUid = u.userId
                                    if (agencyName.isBlank()) agencyName = u.agencyName ?: "${u.displayName} Agency"
                                },
                                label = { Text("${u.displayName} (ID ${u.lalaId})") }
                            )
                        }
                        item {
                            OutlinedTextField(value = agencyName, onValueChange = { agencyName = it }, label = { Text("Agency Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text("Country") }, singleLine = true, modifier = Modifier.weight(1.3f))
                                OutlinedTextField(value = rateText, onValueChange = { rateText = it.filter(Char::isDigit).take(2) }, label = { Text("Rate %") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("S", "A", "B", "C", "D").forEach { lv ->
                                    FilterChip(selected = level == lv, onClick = { level = lv }, label = { Text(lv) })
                                }
                            }
                        }
                        item { PermissionToggleRow("Can Create Sub-Agencies", canCreateSub) { canCreateSub = it } }
                        item { PermissionToggleRow("Can Manage Sub-Agencies", canManageSub) { canManageSub = it } }
                        item { PermissionToggleRow("Can Request Transfers", canTransfer) { canTransfer = it } }
                        item { PermissionToggleRow("Can Review Host Requests", canApproveHost) { canApproveHost = it } }
                    }
                },
                dismissButton = { TextButton(onClick = { showCreateAgentDialog = false }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = {
                            val u = allUsers.firstOrNull { it.userId == selectedUserUid }
                            if (u != null && agencyName.trim().length >= 2) {
                                agentVm.ceoCreateOrPromoteAgent(
                                    targetUser = u,
                                    agencyName = agencyName.trim(),
                                    country = country.trim(),
                                    commissionRate = rateText.toIntOrNull() ?: 20,
                                    agentLevel = level,
                                    canCreateSubAgency = canCreateSub,
                                    canManageSubAgencies = canManageSub,
                                    canTransferAgencies = canTransfer,
                                    canApproveHostRequests = canApproveHost,
                                    existingAgencies = allAgencies
                                )
                                showCreateAgentDialog = false
                            }
                        }
                    ) { Text("Activate Agent") }
                }
            )
        }

        // --- DIALOG 2: EDIT AGENT PERMISSIONS ---
        editingAgent?.let { ag ->
            var rateText by remember(ag) { mutableStateOf(ag.commissionRate.toString()) }
            var level by remember(ag) { mutableStateOf(ag.agentLevel) }
            var active by remember(ag) { mutableStateOf(ag.agentPrivilegeActive) }
            var status by remember(ag) { mutableStateOf(if (ag.agentPrivilegeStatus == "none") "active" else ag.agentPrivilegeStatus) }
            var canCreateSub by remember(ag) { mutableStateOf(ag.canCreateSubAgency) }
            var canManageSub by remember(ag) { mutableStateOf(ag.canManageSubAgencies) }
            var canTransfer by remember(ag) { mutableStateOf(ag.canTransferAgencies) }
            var canApproveHost by remember(ag) { mutableStateOf(ag.canApproveHostRequests) }

            AlertDialog(
                onDismissRequest = { editingAgent = null },
                title = { Text("Agent Permissions: ${ag.agencyName}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = rateText, onValueChange = { rateText = it.filter(Char::isDigit).take(2) }, label = { Text("Commission Rate % (0-50)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("active", "suspended").forEach { st ->
                                FilterChip(
                                    selected = status == st,
                                    onClick = {
                                        status = st
                                        active = st == "active"
                                    },
                                    label = { Text(st.uppercase()) }
                                )
                            }
                        }
                        PermissionToggleRow("Agent Privilege Active", active) {
                            active = it
                            status = if (it) "active" else "suspended"
                        }
                        PermissionToggleRow("Allow Sub-Agency Creation", canCreateSub) { canCreateSub = it }
                        PermissionToggleRow("Allow Sub-Agency Management", canManageSub) { canManageSub = it }
                        PermissionToggleRow("Allow Agency Transfers", canTransfer) { canTransfer = it }
                        PermissionToggleRow("Allow Host Approvals", canApproveHost) { canApproveHost = it }
                    }
                },
                dismissButton = { TextButton(onClick = { editingAgent = null }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = {
                            agentVm.ceoUpdateAgentPermissions(
                                agentUid = ag.agentUid,
                                agencyName = ag.agencyName,
                                commissionRate = rateText.toIntOrNull() ?: ag.commissionRate,
                                agentLevel = level,
                                agentPrivilegeActive = active,
                                agentPrivilegeStatus = status,
                                canCreateSubAgency = canCreateSub,
                                canManageSubAgencies = canManageSub,
                                canTransferAgencies = canTransfer,
                                canApproveHostRequests = canApproveHost
                            )
                            editingAgent = null
                        }
                    ) { Text("Save Changes") }
                }
            )
        }

        // --- DIALOG 3: REMOVE AGENT (PRESERVING CHILD AGENCIES) ---
        removingAgent?.let { ag ->
            var reassignTo by remember(ag) { mutableStateOf<AgentProfile?>(null) }
            var reason by remember { mutableStateOf("") }
            val otherAgents = remember(activeAgents, ag.agentUid) {
                activeAgents.filter { it.agentUid != ag.agentUid && it.agentPrivilegeActive }
            }
            AlertDialog(
                onDismissRequest = { removingAgent = null },
                title = { Text("Remove Agent: ${ag.agencyName}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Removing an Agent NEVER deletes child agencies or financial records. Choose where child agencies should be moved:", fontSize = 12.sp)
                        FilterChip(
                            selected = reassignTo == null,
                            onClick = { reassignTo = null },
                            label = { Text("Direct CEO Management (Unassigned)") }
                        )
                        otherAgents.take(6).forEach { target ->
                            FilterChip(
                                selected = reassignTo?.agentUid == target.agentUid,
                                onClick = { reassignTo = target },
                                label = { Text("Reassign to ${target.agencyName}") }
                            )
                        }
                        OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") }, modifier = Modifier.fillMaxWidth())
                    }
                },
                dismissButton = { TextButton(onClick = { removingAgent = null }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = {
                            agentVm.ceoRemoveAgent(ag, reassignTo, reason.ifBlank { "Removed by CEO" })
                            removingAgent = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) { Text("Confirm Remove") }
                }
            )
        }

        // --- DIALOG 4: CEO DIRECT AGENCY TRANSFER ---
        transferringAgency?.let { agency ->
            var targetParent by remember(agency) { mutableStateOf<AgentProfile?>(null) }
            var reason by remember { mutableStateOf("") }
            val eligibleParents = remember(activeAgents, agency.agentUid) {
                activeAgents.filter { it.agentUid != agency.agentUid && it.agentPrivilegeActive }
            }
            AlertDialog(
                onDismissRequest = { transferringAgency = null },
                title = { Text("Assign / Transfer: ${agency.agencyName}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Circular hierarchies are automatically blocked. Historical balances remain preserved.", fontSize = 12.sp)
                        FilterChip(selected = targetParent == null, onClick = { targetParent = null }, label = { Text("Direct CEO Management") })
                        eligibleParents.take(8).forEach { p ->
                            FilterChip(
                                selected = targetParent?.agentUid == p.agentUid,
                                onClick = { targetParent = p },
                                label = { Text("${p.agencyName} (${p.commissionRate}%)") }
                            )
                        }
                        OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Transfer Reason") }, modifier = Modifier.fillMaxWidth())
                    }
                },
                dismissButton = { TextButton(onClick = { transferringAgency = null }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = {
                            agentVm.ceoTransferAgency(agency, targetParent, allAgencies, reason.ifBlank { "CEO hierarchy reassignment" })
                            transferringAgency = null
                        }
                    ) { Text("Transfer Now") }
                }
            )
        }

        // --- DIALOG 5: CEO AGENT WALLET COIN ADJUSTMENT (MANDATORY REASON) ---
        adjustingWalletAgent?.let { ag ->
            var amountText by remember { mutableStateOf("") }
            var addCoins by remember { mutableStateOf(true) }
            var reason by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { adjustingWalletAgent = null },
                title = { Text("Adjust Agent Wallet: ${ag.agencyName}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = addCoins, onClick = { addCoins = true }, label = { Text("Credit (+)") })
                            FilterChip(selected = !addCoins, onClick = { addCoins = false }, label = { Text("Deduct (-)") })
                        }
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it.filter(Char::isDigit) },
                            label = { Text("Coins Amount") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text("Mandatory Reason (Audit Logged) *") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                dismissButton = { TextButton(onClick = { adjustingWalletAgent = null }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = {
                            val amt = amountText.toLongOrNull() ?: 0L
                            if (amt > 0L && reason.trim().length >= 4) {
                                agentVm.ceoAdjustAgentWallet(ag, amt, addCoins, reason.trim())
                                adjustingWalletAgent = null
                            }
                        },
                        enabled = (amountText.toLongOrNull() ?: 0L) > 0L && reason.trim().length >= 4
                    ) { Text("Apply Adjustment") }
                }
            )
        }
    }
}

@Composable
private fun PermissionToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

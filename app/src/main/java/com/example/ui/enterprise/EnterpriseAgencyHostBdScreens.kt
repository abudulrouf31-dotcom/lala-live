package com.example.ui.enterprise

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.components.LalaCard
import com.example.ui.components.VerifiedOfficialTag
import com.example.ui.theme.LocalLalaBrand

// --- 1. AGENCY MANAGEMENT SYSTEM ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseAgencyManagementScreen(
    agencies: List<AgentProfile>,
    users: List<UserProfile>,
    staffRoles: List<StaffRole>,
    onSaveAgency: (UserProfile, String, String, String, Int, Int, Int, String?, String?, Boolean) -> Unit,
    onTransferOwnership: (AgentProfile, UserProfile) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingAgency by remember { mutableStateOf<AgentProfile?>(null) }
    var transferAgency by remember { mutableStateOf<AgentProfile?>(null) }

    val bdManagers = remember(staffRoles) {
        staffRoles.filter { it.active && (it.role == StaffRoleType.BD_MANAGER.code || it.role == StaffRoleType.AGENCY_MANAGER.code || it.role == StaffRoleType.GENERAL_MANAGER.code) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Agency Management (${agencies.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("agency_mgmt_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier.padding(end = 8.dp).testTag("create_agency_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Agency")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (agencies.isEmpty()) {
                item {
                    LalaCard(modifier = Modifier.fillMaxWidth()) {
                        Text("No agencies registered yet. Tap New Agency to assign an existing user as Agency Owner, generate an Agency ID/Code, and activate their Agency Portal.")
                    }
                }
            }
            items(agencies, key = { it.agentUid }) { ag ->
                LalaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(ag.agencyName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                VerifiedOfficialTag(ag.agencyIdCode ?: "LVL ${ag.agentLevel}")
                            }
                            Text(
                                "Owner: ${ag.ownerName ?: ag.agentUid.take(8)} • Code: ${ag.inviteCode} • ${ag.country}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Comm: ${ag.commissionRate}% • Hosts: ${ag.hostCount} • BD: ${ag.bdManagerName ?: "Unassigned"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = brand.gold
                            )
                            Text(
                                "Targets: Daily ${ag.dailyTargetPoints} pts • Monthly ${ag.monthlyTargetPoints} pts",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (ag.enabled && ag.status == "approved") brand.emerald.copy(alpha = 0.16f) else MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                if (ag.enabled) ag.status.uppercase() else "DISABLED",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ag.enabled && ag.status == "approved") brand.emerald else MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { editingAgency = ag }, modifier = Modifier.weight(1f)) { Text("Configure") }
                        OutlinedButton(onClick = { transferAgency = ag }, modifier = Modifier.weight(1f)) { Text("Transfer Owner") }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingAgency != null) {
        val editing = editingAgency
        var selectedOwnerUid by remember(editing) { mutableStateOf(editing?.agentUid ?: users.firstOrNull()?.userId ?: "") }
        var agencyName by remember(editing) { mutableStateOf(editing?.agencyName ?: "") }
        var country by remember(editing) { mutableStateOf(editing?.country ?: "Pakistan") }
        var level by remember(editing) { mutableStateOf(editing?.agentLevel ?: "B") }
        var commRate by remember(editing) { mutableStateOf((editing?.commissionRate ?: 12).toString()) }
        var dailyTarget by remember(editing) { mutableStateOf((editing?.dailyTargetPoints ?: 500_000).toString()) }
        var monthlyTarget by remember(editing) { mutableStateOf((editing?.monthlyTargetPoints ?: 15_000_000).toString()) }
        var selectedBdUid by remember(editing) { mutableStateOf(editing?.bdManagerUid ?: "") }
        var enabled by remember(editing) { mutableStateOf(editing?.enabled ?: true) }

        AlertDialog(
            onDismissRequest = {
                showCreateDialog = false
                editingAgency = null
            },
            title = { Text(if (editing == null) "Create & Assign Agency" else "Configure ${editing.agencyName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editing == null) {
                        Text("Agency Owner:", style = MaterialTheme.typography.labelMedium)
                        LazyColumn(modifier = Modifier.heightIn(max = 110.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(users.take(20), key = { it.userId }) { u ->
                                FilterChip(
                                    selected = selectedOwnerUid == u.userId,
                                    onClick = { selectedOwnerUid = u.userId },
                                    label = { Text("${u.displayName} (ID ${u.lalaId})") }
                                )
                            }
                        }
                    }
                    OutlinedTextField(value = agencyName, onValueChange = { agencyName = it }, label = { Text("Agency Name") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text("Country") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = commRate, onValueChange = { commRate = it.filter(Char::isDigit) }, label = { Text("Comm %") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("D", "C", "B", "A", "S").forEach { lv ->
                            FilterChip(selected = level == lv, onClick = { level = lv }, label = { Text(lv) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = dailyTarget, onValueChange = { dailyTarget = it.filter(Char::isDigit) }, label = { Text("Daily Target") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = monthlyTarget, onValueChange = { monthlyTarget = it.filter(Char::isDigit) }, label = { Text("Monthly Target") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    if (bdManagers.isNotEmpty()) {
                        Text("Assign BD Manager:", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(selected = selectedBdUid.isEmpty(), onClick = { selectedBdUid = "" }, label = { Text("None") })
                            bdManagers.take(3).forEach { bd ->
                                FilterChip(selected = selectedBdUid == bd.userId, onClick = { selectedBdUid = bd.userId }, label = { Text(bd.displayName.take(10)) })
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Agency Active & Portal Enabled")
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateDialog = false
                    editingAgency = null
                }) { Text("Cancel") }
            },
            confirmButton = {
                Button(onClick = {
                    val owner = users.firstOrNull { it.userId == selectedOwnerUid }
                    val bdObj = bdManagers.firstOrNull { it.userId == selectedBdUid }
                    if (owner != null && agencyName.trim().length >= 2) {
                        onSaveAgency(
                            owner, agencyName, country, level,
                            commRate.toIntOrNull() ?: 12,
                            dailyTarget.toIntOrNull() ?: 500_000,
                            monthlyTarget.toIntOrNull() ?: 15_000_000,
                            bdObj?.userId, bdObj?.displayName, enabled
                        )
                        showCreateDialog = false
                        editingAgency = null
                    }
                }) { Text("Save Agency") }
            }
        )
    }

    transferAgency?.let { ag ->
        var newOwnerUid by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { transferAgency = null },
            title = { Text("Transfer '${ag.agencyName}' Ownership") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Select the new Agency Owner. All hosts under this agency will automatically move with it.", style = MaterialTheme.typography.bodySmall)
                    LazyColumn(modifier = Modifier.heightIn(max = 180.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(users.filter { it.userId != ag.agentUid }.take(20), key = { it.userId }) { u ->
                            FilterChip(
                                selected = newOwnerUid == u.userId,
                                onClick = { newOwnerUid = u.userId },
                                label = { Text("${u.displayName} (ID ${u.lalaId})") }
                            )
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { transferAgency = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    enabled = newOwnerUid.isNotBlank(),
                    onClick = {
                        val target = users.firstOrNull { it.userId == newOwnerUid }
                        if (target != null) {
                            onTransferOwnership(ag, target)
                            transferAgency = null
                        }
                    }
                ) { Text("Confirm Transfer") }
            }
        )
    }
}

// --- 2. HOST MANAGEMENT SYSTEM ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnterpriseHostManagementScreen(
    hosts: List<HostRecord>,
    users: List<UserProfile>,
    agencies: List<AgentProfile>,
    onSaveHost: (UserProfile, AgentProfile?, Boolean, String, Int, Int) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current

    var showHostDialog by remember { mutableStateOf(false) }
    var editingHost by remember { mutableStateOf<HostRecord?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Host Management (${hosts.size})") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("host_mgmt_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { showHostDialog = true },
                        modifier = Modifier.padding(end = 8.dp).testTag("register_host_btn")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Host")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hosts.isEmpty()) {
                item {
                    LalaCard(modifier = Modifier.fillMaxWidth()) {
                        Text("No hosts registered yet. Tap Add Host to approve, verify, assign to an agency, and configure host salary & commission.")
                    }
                }
            }
            items(hosts, key = { it.hostUid }) { host ->
                LalaCard(modifier = Modifier.fillMaxWidth(), onClick = { editingHost = host }) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(host.hostName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (host.verified) VerifiedOfficialTag("VERIFIED")
                            }
                            Text("ID: ${host.hostLalaId} • Agency: ${host.agencyName ?: "Independent"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Comm: ${host.commissionRate}% • Salary: ${host.monthlySalaryCoins} coins • Hours: ${host.workingHours}h", style = MaterialTheme.typography.labelSmall, color = brand.gold)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (host.status == "active") brand.emerald.copy(alpha = 0.16f) else MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                host.status.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (host.status == "active") brand.emerald else MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showHostDialog || editingHost != null) {
        val editing = editingHost
        var selectedUserUid by remember(editing) { mutableStateOf(editing?.hostUid ?: users.firstOrNull()?.userId ?: "") }
        var selectedAgencyUid by remember(editing) { mutableStateOf(editing?.agencyUid ?: "") }
        var verified by remember(editing) { mutableStateOf(editing?.verified ?: true) }
        var status by remember(editing) { mutableStateOf(editing?.status ?: "active") }
        var commRate by remember(editing) { mutableStateOf((editing?.commissionRate ?: 50).toString()) }
        var salaryText by remember(editing) { mutableStateOf((editing?.monthlySalaryCoins ?: 10_000).toString()) }

        AlertDialog(
            onDismissRequest = {
                showHostDialog = false
                editingHost = null
            },
            title = { Text(if (editing == null) "Register & Approve Host" else "Manage Host: ${editing.hostName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editing == null) {
                        Text("Select User:", style = MaterialTheme.typography.labelMedium)
                        LazyColumn(modifier = Modifier.heightIn(max = 110.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(users.take(20), key = { it.userId }) { u ->
                                FilterChip(
                                    selected = selectedUserUid == u.userId,
                                    onClick = { selectedUserUid = u.userId },
                                    label = { Text("${u.displayName} (ID ${u.lalaId})") }
                                )
                            }
                        }
                    }
                    Text("Assign / Transfer Agency:", style = MaterialTheme.typography.labelMedium)
                    LazyColumn(modifier = Modifier.heightIn(max = 90.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        item {
                            FilterChip(selected = selectedAgencyUid.isEmpty(), onClick = { selectedAgencyUid = "" }, label = { Text("Independent (No Agency)") })
                        }
                        items(agencies.take(15), key = { it.agentUid }) { ag ->
                            FilterChip(selected = selectedAgencyUid == ag.agentUid, onClick = { selectedAgencyUid = ag.agentUid }, label = { Text(ag.agencyName) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = commRate, onValueChange = { commRate = it.filter(Char::isDigit) }, label = { Text("Comm %") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = salaryText, onValueChange = { salaryText = it.filter(Char::isDigit) }, label = { Text("Monthly Salary") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("pending", "active", "suspended").forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.uppercase()) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Host Verified Badge")
                        Switch(checked = verified, onCheckedChange = { verified = it })
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showHostDialog = false
                    editingHost = null
                }) { Text("Cancel") }
            },
            confirmButton = {
                Button(onClick = {
                    val user = users.firstOrNull { it.userId == selectedUserUid }
                    val agency = agencies.firstOrNull { it.agentUid == selectedAgencyUid }
                    if (user != null) {
                        onSaveHost(user, agency, verified, status, commRate.toIntOrNull() ?: 50, salaryText.toIntOrNull() ?: 0)
                        showHostDialog = false
                        editingHost = null
                    }
                }) { Text("Save Host") }
            }
        )
    }
}

// --- 3. AUTOMATIC HOST PORTAL ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostPortalScreen(
    hostRecord: HostRecord?,
    myRewards: List<RewardPayout>,
    hostRemovalRequests: List<com.example.data.agent.HostRemovalRequest> = emptyList(),
    onRequestHostRemoval: (HostRecord, String) -> Unit = { _, _ -> },
    onGoLive: () -> Unit,
    onOpenDiamondWallet: () -> Unit = {},
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    var showHostLeaveDialog by remember { mutableStateOf(false) }
    var hostLeaveReason by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Official Host Portal") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("host_portal_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF47122D), Color(0xFF35206E))))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(hostRecord?.hostName ?: "Host Studio", style = MaterialTheme.typography.titleLarge, color = Color.White)
                            VerifiedOfficialTag(if (hostRecord?.verified == true) "VERIFIED HOST" else "HOST")
                        }
                        Text("Agency: ${hostRecord?.agencyName ?: "Independent Creator"}", style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFD8E6))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Comm: ${hostRecord?.commissionRate ?: 50}%", color = brand.gold, fontWeight = FontWeight.Bold)
                            Text("Salary: ${hostRecord?.monthlySalaryCoins ?: 0} Coins", color = Color.White)
                            Text("Hours: ${hostRecord?.workingHours ?: 0}h", color = brand.emerald)
                        }
                        Spacer(Modifier.height(4.dp))
                        Button(onClick = onGoLive, modifier = Modifier.fillMaxWidth().testTag("host_portal_go_live")) {
                            Icon(Icons.Default.Videocam, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Start Verified Broadcast")
                        }
                        OutlinedButton(
                            onClick = onOpenDiamondWallet,
                            border = BorderStroke(1.dp, brand.gold),
                            modifier = Modifier.fillMaxWidth().testTag("host_portal_open_diamond_wallet")
                        ) {
                            Icon(Icons.Default.Diamond, contentDescription = null, tint = brand.gold)
                            Spacer(Modifier.width(6.dp))
                            Text("Withdrawal Diamond Wallet", color = brand.gold, fontWeight = FontWeight.Bold)
                        }
                        if (hostRecord != null && !hostRecord.agencyUid.isNullOrBlank()) {
                            val latest = hostRemovalRequests.firstOrNull { it.hostUid == hostRecord.hostUid }
                            if (latest != null) {
                                Text(
                                    "Removal Request: ${latest.status.replace("_", " ").uppercase()}",
                                    color = brand.gold,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                onClick = { showHostLeaveDialog = true },
                                border = BorderStroke(1.dp, Color(0xFFFF88A8)),
                                modifier = Modifier.fillMaxWidth().testTag("host_request_leave_agency_btn")
                            ) {
                                Text("Request Host Removal from Agency", color = Color(0xFFFFD8E6))
                            }
                        }
                    }
                }
            }
            item { Text("Host Salary & Bonus History (${myRewards.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            if (myRewards.isEmpty()) {
                item {
                    LalaCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Your daily, weekly, and monthly host rewards and salary receipts will appear here.")
                    }
                }
            }
            items(myRewards, key = { it.id }) { rw ->
                LalaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(rw.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("${rw.cycle.uppercase()} • ${rw.receiptRef ?: "Pending Receipt"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("+${rw.amountCoins} Coins", style = MaterialTheme.typography.titleSmall, color = brand.gold, fontWeight = FontWeight.Bold)
                            Text(rw.status.uppercase(), style = MaterialTheme.typography.labelSmall, color = brand.emerald)
                        }
                    }
                }
            }
        }
    }

    if (showHostLeaveDialog && hostRecord != null) {
        AlertDialog(
            onDismissRequest = { showHostLeaveDialog = false },
            title = { Text("Request Host Removal from Agency") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Your request will first be reviewed by your assigned agency/agent and then finalized by CEO. All past host earnings remain preserved.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = hostLeaveReason,
                        onValueChange = { hostLeaveReason = it },
                        label = { Text("Reason for leaving agency *") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showHostLeaveDialog = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRequestHostRemoval(hostRecord, hostLeaveReason.trim())
                        hostLeaveReason = ""
                        showHostLeaveDialog = false
                    },
                    enabled = hostLeaveReason.trim().length >= 4
                ) { Text("Submit Request") }
            }
        )
    }
}

// --- 4. BD MANAGEMENT & BD PORTAL ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BdPortalScreen(
    isCeo: Boolean,
    bdAgencies: List<AgentProfile>,
    allAgencies: List<AgentProfile>,
    myRewards: List<RewardPayout>,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    val shownAgencies = if (isCeo && allAgencies.isNotEmpty()) allAgencies else bdAgencies
    val totalHosts = shownAgencies.sumOf { it.hostCount }
    val totalEarnings = shownAgencies.sumOf { it.accumulatedEarnings.toLong() }
    val totalMonthlyTargets = shownAgencies.sumOf { it.monthlyTargetPoints.toLong() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isCeo) "BD Management & Growth" else "BD Manager Portal") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("bd_portal_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF0D2F4F), Color(0xFF2B1854))))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Business Development Portfolio", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("${shownAgencies.size}", style = MaterialTheme.typography.headlineMedium, color = brand.cyan, fontWeight = FontWeight.Bold)
                                Text("Managed Agencies", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                            Column {
                                Text("$totalHosts", style = MaterialTheme.typography.headlineMedium, color = brand.gold, fontWeight = FontWeight.Bold)
                                Text("Total Hosts", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                            Column {
                                Text(formatCompact(totalEarnings), style = MaterialTheme.typography.headlineMedium, color = brand.emerald, fontWeight = FontWeight.Bold)
                                Text("Total Pts", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                        Text("Combined Monthly Target: ${formatCompact(totalMonthlyTargets)} pts", style = MaterialTheme.typography.labelSmall, color = Color(0xFFE6DCFF))
                    }
                }
            }
            item { Text("Assigned Agencies (${shownAgencies.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            if (shownAgencies.isEmpty()) {
                item {
                    LalaCard(modifier = Modifier.fillMaxWidth()) {
                        Text("No agencies assigned to this BD account yet. Assign a BD Manager inside Agency Control to track growth & targets here.")
                    }
                }
            }
            items(shownAgencies, key = { it.agentUid }) { ag ->
                LalaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ag.agencyName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("BD: ${ag.bdManagerName ?: "Direct"} • Hosts: ${ag.hostCount} • Comm: ${ag.commissionRate}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${ag.earnedToday} today", style = MaterialTheme.typography.labelMedium, color = brand.emerald, fontWeight = FontWeight.Bold)
                            Text("Goal: ${formatCompact(ag.monthlyTargetPoints.toLong())}", style = MaterialTheme.typography.labelSmall, color = brand.gold)
                        }
                    }
                }
            }
            if (myRewards.isNotEmpty()) {
                item { Text("BD Commission & Reward Payouts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                items(myRewards, key = { it.id }) { rw ->
                    LalaCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${rw.title} (${rw.cycle})", style = MaterialTheme.typography.bodyMedium)
                            Text("+${rw.amountCoins} • ${rw.status.uppercase()}", style = MaterialTheme.typography.labelMedium, color = brand.gold)
                        }
                    }
                }
            }
        }
    }
}

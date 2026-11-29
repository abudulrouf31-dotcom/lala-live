package com.example.ui.enterprise

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.UserProfile
import com.example.data.agent.*
import com.example.ui.theme.LocalLalaBrand
import com.example.viewmodel.AgentManagementViewModel
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmtCeo(v: Long): String = NumberFormat.getNumberInstance(Locale.US).format(v)

private fun ceoHealthColor(band: String): Color = when (band) {
    "Excellent" -> Color(0xFF22C55E)
    "Good" -> Color(0xFF38BDF8)
    "Average" -> Color(0xFFF59E0B)
    "Needs Improvement" -> Color(0xFFF97316)
    else -> Color(0xFFEF4444)
}

private fun riskColor(level: String): Color = when (level.lowercase(Locale.US)) {
    "critical" -> Color(0xFFEF4444)
    "high" -> Color(0xFFF97316)
    "medium" -> Color(0xFFF59E0B)
    else -> Color(0xFF38BDF8)
}

// =============================================================================
// 1. CEO TARGETS, HEALTH SCORES & S-F RANKING RULES MODULE
// =============================================================================

@Composable
fun CeoTargetsAndRankContent(
    allAgencies: List<AgentProfile>,
    allHosts: List<HostRecord>,
    allWallets: List<AgentWallet>,
    allLedger: List<AgentCommissionLedgerEntry>,
    allTargets: List<AgencyMonthlyTarget>,
    fraudAlerts: List<FraudAlert>,
    rankConfig: AgentRankConfig,
    searchQuery: String,
    agentVm: AgentManagementViewModel
) {
    val brand = LocalLalaBrand.current
    val colors = MaterialTheme.colorScheme
    var showEditRankDialog by remember { mutableStateOf(false) }
    var targetAgency by remember { mutableStateOf<AgentProfile?>(null) }

    val targetsByUid = remember(allTargets) { allTargets.associateBy { it.agencyUid } }
    val hostsByAgency = remember(allHosts) { allHosts.groupBy { it.agencyUid ?: "" } }
    val ledgerByAgent = remember(allLedger) { allLedger.groupBy { it.agentUid } }
    val walletsByUid = remember(allWallets) { allWallets.associateBy { it.agentUid } }
    val fraudCountByAgency = remember(fraudAlerts) {
        fraudAlerts.filter { it.investigationStatus != "cleared" }.groupingBy { it.agencyId }.eachCount()
    }

    val filteredAgencies = remember(allAgencies, searchQuery) {
        allAgencies.filter { ag ->
            searchQuery.isBlank() ||
                ag.agencyName.contains(searchQuery, ignoreCase = true) ||
                (ag.agencyIdCode ?: "").contains(searchQuery, ignoreCase = true) ||
                ag.agentUid.contains(searchQuery, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceVariant.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, brand.gold.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Agent Ranking Rules (S → F)", fontWeight = FontWeight.Bold, color = brand.gold, fontSize = 15.sp)
                            Text("CEO-configurable thresholds. Ranks never auto-modify agency commission %.", fontSize = 11.5.sp, color = colors.onSurfaceVariant)
                        }
                        FilledTonalButton(
                            onClick = { showEditRankDialog = true },
                            modifier = Modifier.testTag("ceo_edit_rank_rules_btn")
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Configure", fontSize = 11.5.sp)
                        }
                    }
                    rankConfig.rules.forEach { r ->
                        Text(
                            "Rank ${r.rank}: ≥${r.minActiveAgencies} agencies • ≥${r.minValidHosts} valid hosts • ≥${fmtCeo(r.monthlyGiftingTargetCoins)} coins • Score ≥${r.performanceScoreMin} (Grace ${r.downgradeGraceDays}d)",
                            fontSize = 11.sp,
                            color = colors.onSurface
                        )
                    }
                }
            }
        }

        item {
            Text(
                "Agency Monthly Targets & Health Intelligence (${filteredAgencies.size})",
                fontWeight = FontWeight.Bold,
                color = brand.gold,
                fontSize = 14.sp
            )
        }

        items(filteredAgencies, key = { it.agentUid }) { agency ->
            val target = targetsByUid[agency.agentUid]
            val hosts = hostsByAgency[agency.agentUid].orEmpty()
            val subAgencies = allAgencies.filter { it.parentAgentUid == agency.agentUid }
            val agLedger = ledgerByAgent[agency.agentUid].orEmpty()
            val wallet = walletsByUid[agency.agentUid]
            val progress = remember(target, agLedger, hosts, agency, wallet) {
                val now = System.currentTimeMillis()
                val monthlyFromLedger = agLedger
                    .filter { (now - (it.createdAt?.toDate()?.time ?: it.createdAtMillis)) <= 30L * 86_400_000L }
                    .sumOf { it.grossCoins.toLong() }
                val todayFromLedger = agLedger
                    .filter { (now - (it.createdAt?.toDate()?.time ?: it.createdAtMillis)) <= 86_400_000L }
                    .sumOf { it.grossCoins.toLong() }
                AgentV2IntelligenceEngine.computeTargetProgress(
                    target = target,
                    monthlyGiftingCoins = maxOf(monthlyFromLedger, agency.accumulatedEarnings.toLong(), wallet?.totalEarnedCoins ?: 0L),
                    todayGiftingCoins = maxOf(todayFromLedger, agency.earnedToday.toLong(), wallet?.todayEarnedCoins ?: 0L),
                    managedHosts = hosts,
                    newHostsThisMonth = hosts.count { it.status == "active" },
                    nowMillis = now
                )
            }
            val health = remember(agency, hosts, progress, fraudCountByAgency) {
                AgentV2IntelligenceEngine.computeAgencyHealthScore(
                    agent = agency,
                    managedHosts = hosts,
                    targetProgress = progress,
                    openFraudAlertsCount = fraudCountByAgency[agency.agentUid] ?: 0,
                    newHostsCount = hosts.count { it.status == "active" }
                )
            }
            val rankEval = remember(agency, subAgencies, hosts, progress, rankConfig) {
                AgentV2IntelligenceEngine.evaluateAgentRank(
                    agent = agency,
                    subAgencies = subAgencies,
                    managedHosts = hosts,
                    monthlyGiftingCoins = progress.currentAchievementCoins,
                    config = rankConfig
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${agency.agencyName} (${agency.commissionRate}%)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Calculated Rank: ${rankEval.calculatedRank} • Wallet: ${fmtCeo(wallet?.availableCoins ?: 0L)}", fontSize = 11.5.sp, color = colors.onSurfaceVariant)
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = ceoHealthColor(health.band).copy(alpha = 0.16f)
                        ) {
                            Text(
                                "${health.band} ${health.score}",
                                color = ceoHealthColor(health.band),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { (progress.completionPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(7.dp),
                        color = brand.gold,
                        trackColor = colors.surface
                    )

                    Text(
                        "Target (${progress.monthKey}): ${fmtCeo(progress.currentAchievementCoins)} / ${fmtCeo(progress.monthlyTargetCoins)} (${progress.completionPercent}%) • Valid Hosts: ${progress.validHostsCurrent}/${progress.validHostsTarget}",
                        fontSize = 11.5.sp,
                        color = brand.cyan
                    )

                    OutlinedButton(
                        onClick = { targetAgency = agency },
                        modifier = Modifier.fillMaxWidth().testTag("ceo_assign_target_${agency.agentUid}")
                    ) {
                        Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (target == null) "Assign Monthly Target" else "Update Monthly Target", fontSize = 12.sp)
                    }
                }
            }
        }
    }

    if (showEditRankDialog) {
        CeoEditRankRulesDialog(
            currentRules = rankConfig.rules,
            onSave = { updated, reason ->
                agentVm.ceoSaveRankConfig(updated, reason)
                showEditRankDialog = false
            },
            onDismiss = { showEditRankDialog = false }
        )
    }

    targetAgency?.let { ag ->
        val existing = targetsByUid[ag.agentUid]
        CeoAssignMonthlyTargetDialog(
            agency = ag,
            existing = existing,
            onSave = { gifting, activeH, newH, validH, growth, reason ->
                agentVm.ceoAssignMonthlyTarget(ag, gifting, activeH, newH, validH, growth, reason)
                targetAgency = null
            },
            onDismiss = { targetAgency = null }
        )
    }
}

@Composable
private fun CeoEditRankRulesDialog(
    currentRules: List<AgentRankRule>,
    onSave: (List<AgentRankRule>, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedRank by remember { mutableStateOf("S") }
    var editableMap by remember(currentRules) {
        mutableStateOf(currentRules.associateBy { it.rank })
    }
    var reason by remember { mutableStateOf("Quarterly ranking criteria calibration") }

    val activeRule = editableMap[selectedRank] ?: AgentRankRule(rank = selectedRank)
    var minAgenciesText by remember(selectedRank, editableMap) { mutableStateOf(activeRule.minActiveAgencies.toString()) }
    var minHostsText by remember(selectedRank, editableMap) { mutableStateOf(activeRule.minValidHosts.toString()) }
    var minGiftingText by remember(selectedRank, editableMap) { mutableStateOf(activeRule.monthlyGiftingTargetCoins.toString()) }
    var minScoreText by remember(selectedRank, editableMap) { mutableStateOf(activeRule.performanceScoreMin.toString()) }
    var graceDaysText by remember(selectedRank, editableMap) { mutableStateOf(activeRule.downgradeGraceDays.toString()) }
    var benefitsText by remember(selectedRank, editableMap) { mutableStateOf(activeRule.benefitsSummary) }

    fun commitCurrentRule(): Map<String, AgentRankRule> {
        val updated = activeRule.copy(
            minActiveAgencies = minAgenciesText.toIntOrNull() ?: activeRule.minActiveAgencies,
            minValidHosts = minHostsText.toIntOrNull() ?: activeRule.minValidHosts,
            monthlyGiftingTargetCoins = minGiftingText.toLongOrNull() ?: activeRule.monthlyGiftingTargetCoins,
            performanceScoreMin = (minScoreText.toIntOrNull() ?: activeRule.performanceScoreMin).coerceIn(0, 100),
            downgradeGraceDays = (graceDaysText.toIntOrNull() ?: activeRule.downgradeGraceDays).coerceIn(1, 90),
            benefitsSummary = benefitsText.trim()
        )
        return editableMap + (selectedRank to updated)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure Agent Rank Rules (S–F)") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("S", "A", "B", "C", "D", "F").forEach { rk ->
                            FilterChip(
                                selected = selectedRank == rk,
                                onClick = {
                                    editableMap = commitCurrentRule()
                                    selectedRank = rk
                                },
                                label = { Text(rk) }
                            )
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = minAgenciesText, onValueChange = { minAgenciesText = it.filter(Char::isDigit) }, label = { Text("Min Agencies") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = minHostsText, onValueChange = { minHostsText = it.filter(Char::isDigit) }, label = { Text("Min Valid Hosts") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                item {
                    OutlinedTextField(value = minGiftingText, onValueChange = { minGiftingText = it.filter(Char::isDigit) }, label = { Text("Monthly Gifting Target Coins") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = minScoreText, onValueChange = { minScoreText = it.filter(Char::isDigit).take(3) }, label = { Text("Min Score") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = graceDaysText, onValueChange = { graceDaysText = it.filter(Char::isDigit).take(2) }, label = { Text("Grace Days") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                item {
                    OutlinedTextField(value = benefitsText, onValueChange = { benefitsText = it }, label = { Text("Rank Benefits Summary") }, modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Audit Reason") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(onClick = {
                val finalMap = commitCurrentRule()
                val ordered = listOf("S", "A", "B", "C", "D", "F").mapNotNull { finalMap[it] }
                onSave(ordered, reason.ifBlank { "CEO updated rank rules" })
            }) { Text("Save Rules") }
        }
    )
}

@Composable
private fun CeoAssignMonthlyTargetDialog(
    agency: AgentProfile,
    existing: AgencyMonthlyTarget?,
    onSave: (Long, Int, Int, Int, Int, String) -> Unit,
    onDismiss: () -> Unit
) {
    var gifting by remember { mutableStateOf((existing?.monthlyGiftingTargetCoins ?: 1_000_000L).toString()) }
    var activeH by remember { mutableStateOf((existing?.activeHostsTarget ?: 10).toString()) }
    var newH by remember { mutableStateOf((existing?.newHostsTarget ?: 5).toString()) }
    var validH by remember { mutableStateOf((existing?.validHostsTarget ?: 6).toString()) }
    var growth by remember { mutableStateOf((existing?.growthTargetPercent ?: 15).toString()) }
    var reason by remember { mutableStateOf("Monthly agency KPI target") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Monthly Target: ${agency.agencyName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = gifting, onValueChange = { gifting = it.filter(Char::isDigit) }, label = { Text("Monthly Gifting Target (Coins)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = activeH, onValueChange = { activeH = it.filter(Char::isDigit) }, label = { Text("Active Hosts") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = validH, onValueChange = { validH = it.filter(Char::isDigit) }, label = { Text("Valid Hosts") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newH, onValueChange = { newH = it.filter(Char::isDigit) }, label = { Text("New Hosts") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = growth, onValueChange = { growth = it.filter(Char::isDigit).take(3) }, label = { Text("Growth %") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Audit Reason") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = {
            Button(onClick = {
                onSave(
                    (gifting.toLongOrNull() ?: 1_000_000L).coerceAtLeast(1_000L),
                    (activeH.toIntOrNull() ?: 10).coerceAtLeast(1),
                    (newH.toIntOrNull() ?: 5).coerceAtLeast(0),
                    (validH.toIntOrNull() ?: 6).coerceAtLeast(0),
                    (growth.toIntOrNull() ?: 15).coerceIn(0, 500),
                    reason.ifBlank { "CEO target assignment" }
                )
            }) { Text("Save Target") }
        }
    )
}

// =============================================================================
// 2. CEO AGENT TEAM MANAGEMENT MODULE (GRANULAR NON-CEO ROLES)
// =============================================================================

@Composable
fun CeoTeamRolesContent(
    allAgents: List<AgentProfile>,
    allUsers: List<UserProfile>,
    allTeamMembers: List<AgentTeamMember>,
    searchQuery: String,
    agentVm: AgentManagementViewModel
) {
    val brand = LocalLalaBrand.current
    val colors = MaterialTheme.colorScheme
    var showAssignDialog by remember { mutableStateOf(false) }

    val filtered = remember(allTeamMembers, searchQuery) {
        allTeamMembers.filter { m ->
            searchQuery.isBlank() ||
                m.userName.contains(searchQuery, ignoreCase = true) ||
                m.agencyName.contains(searchQuery, ignoreCase = true) ||
                m.role.contains(searchQuery, ignoreCase = true)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceVariant.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, brand.cyan.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Agent Staff Team Roles", fontWeight = FontWeight.Bold, color = brand.gold, fontSize = 15.sp)
                        Text("Granular non-CEO roles only. Host Managers cannot view wallets; Finance Viewers cannot approve withdrawals.", fontSize = 11.sp, color = colors.onSurfaceVariant)
                    }
                    Button(onClick = { showAssignDialog = true }, modifier = Modifier.testTag("ceo_assign_team_btn")) {
                        Text("Assign Staff", fontSize = 11.5.sp)
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Text("No Agent team staff assigned yet.", color = colors.onSurfaceVariant, fontSize = 12.5.sp, modifier = Modifier.padding(8.dp))
            }
        } else {
            items(filtered, key = { it.id }) { m ->
                val roleObj = AgentTeamRole.entries.firstOrNull { it.code == m.role } ?: AgentTeamRole.HOST_MANAGER
                Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant.copy(alpha = 0.72f), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${m.userName} (${m.userLalaId})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Agent: ${m.agencyName} • Role: ${roleObj.label}", fontSize = 11.5.sp, color = brand.cyan)
                            }
                            Switch(
                                checked = m.active,
                                onCheckedChange = { newActive ->
                                    val ag = allAgents.firstOrNull { it.agentUid == m.agentUid }
                                    val usr = allUsers.firstOrNull { it.userId == m.userUid } ?: UserProfile(userId = m.userUid, displayName = m.userName, lalaId = m.userLalaId)
                                    if (ag != null) {
                                        agentVm.ceoAssignAgentTeamMember(
                                            agent = ag,
                                            user = usr,
                                            role = roleObj,
                                            canManageHosts = m.canManageHosts,
                                            canManageRecruitment = m.canManageRecruitment,
                                            canViewFinance = m.canViewFinance,
                                            canViewSubAgencies = m.canViewSubAgencies,
                                            canOpenDisputes = m.canOpenDisputes,
                                            active = newActive,
                                            reason = if (newActive) "CEO re-enabled team member" else "CEO disabled team member"
                                        )
                                    }
                                }
                            )
                        }
                        val perms = buildList {
                            if (m.canManageHosts) add("Hosts")
                            if (m.canManageRecruitment) add("Recruitment")
                            if (m.canViewFinance) add("Finance View")
                            if (m.canViewSubAgencies) add("Sub-Agencies")
                            if (m.canOpenDisputes) add("Disputes")
                        }.joinToString(" • ").ifBlank { "View Only" }
                        Text("Permissions: $perms (Zero CEO / Payout Approval Rights)", fontSize = 11.sp, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showAssignDialog) {
        var selectedAgent by remember { mutableStateOf(allAgents.firstOrNull()) }
        var selectedUser by remember { mutableStateOf(allUsers.firstOrNull()) }
        var role by remember { mutableStateOf(AgentTeamRole.HOST_MANAGER) }
        var canHosts by remember(role) { mutableStateOf(AgentV2IntelligenceEngine.defaultTeamMemberPermissions(role).canManageHosts) }
        var canRecruit by remember(role) { mutableStateOf(AgentV2IntelligenceEngine.defaultTeamMemberPermissions(role).canManageRecruitment) }
        var canFinance by remember(role) { mutableStateOf(AgentV2IntelligenceEngine.defaultTeamMemberPermissions(role).canViewFinance) }
        var canSubAg by remember(role) { mutableStateOf(AgentV2IntelligenceEngine.defaultTeamMemberPermissions(role).canViewSubAgencies) }
        var canDisputes by remember(role) { mutableStateOf(AgentV2IntelligenceEngine.defaultTeamMemberPermissions(role).canOpenDisputes) }
        var reason by remember { mutableStateOf("Authorized agent operations staff") }

        AlertDialog(
            onDismissRequest = { showAssignDialog = false },
            title = { Text("Assign Agent Staff Role") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Text("1. Select Parent Agent:", style = MaterialTheme.typography.labelMedium) }
                    items(allAgents.take(8), key = { it.agentUid }) { ag ->
                        FilterChip(selected = selectedAgent?.agentUid == ag.agentUid, onClick = { selectedAgent = ag }, label = { Text(ag.agencyName) })
                    }
                    item { Text("2. Select User:", style = MaterialTheme.typography.labelMedium) }
                    items(allUsers.take(10), key = { it.userId }) { u ->
                        FilterChip(selected = selectedUser?.userId == u.userId, onClick = { selectedUser = u }, label = { Text("${u.displayName} (${u.lalaId})") })
                    }
                    item { Text("3. Select Granular Role:", style = MaterialTheme.typography.labelMedium) }
                    items(AgentTeamRole.entries) { r ->
                        FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r.label) })
                    }
                    item { Text(role.summary, fontSize = 11.sp, color = colors.onSurfaceVariant) }
                    item { CeoToggleRow("Manage Authorized Hosts", canHosts && role != AgentTeamRole.FINANCE_VIEWER) { if (role != AgentTeamRole.FINANCE_VIEWER) canHosts = it } }
                    item { CeoToggleRow("Manage Recruitment", canRecruit && role != AgentTeamRole.FINANCE_VIEWER) { if (role != AgentTeamRole.FINANCE_VIEWER) canRecruit = it } }
                    item { CeoToggleRow("View Financial Reports (Read-Only)", canFinance && role != AgentTeamRole.HOST_MANAGER) { if (role != AgentTeamRole.HOST_MANAGER) canFinance = it } }
                    item { CeoToggleRow("View Sub-Agencies", canSubAg) { canSubAg = it } }
                    item { CeoToggleRow("Open Support Disputes", canDisputes) { canDisputes = it } }
                    item { OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Audit Reason") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
                }
            },
            dismissButton = { TextButton(onClick = { showAssignDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        val ag = selectedAgent
                        val usr = selectedUser
                        if (ag != null && usr != null) {
                            agentVm.ceoAssignAgentTeamMember(
                                agent = ag,
                                user = usr,
                                role = role,
                                canManageHosts = canHosts && role != AgentTeamRole.FINANCE_VIEWER,
                                canManageRecruitment = canRecruit && role != AgentTeamRole.FINANCE_VIEWER,
                                canViewFinance = canFinance && role != AgentTeamRole.HOST_MANAGER,
                                canViewSubAgencies = canSubAg,
                                canOpenDisputes = canDisputes,
                                active = true,
                                reason = reason.ifBlank { "CEO assigned staff role" }
                            )
                            showAssignDialog = false
                        }
                    }
                ) { Text("Assign Role") }
            }
        )
    }
}

// =============================================================================
// 3. CEO FRAUD DETECTION & FINANCIAL PROTECTION MODULE (ZERO AUTO-CONFISCATION)
// =============================================================================

@Composable
fun CeoFraudMonitoringContent(
    liveCandidates: List<FraudAlert>,
    persistedAlerts: List<FraudAlert>,
    agentVm: AgentManagementViewModel
) {
    val brand = LocalLalaBrand.current
    val colors = MaterialTheme.colorScheme
    var reviewingAlert by remember { mutableStateOf<FraudAlert?>(null) }
    val sdf = remember { SimpleDateFormat("MM-dd HH:mm", Locale.US) }

    val existingIds = remember(persistedAlerts) { persistedAlerts.map { it.id }.toSet() }
    val unloggedCandidates = remember(liveCandidates, existingIds) {
        liveCandidates.filter { it.id !in existingIds }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.errorContainer.copy(alpha = 0.25f),
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Financial Protection & Fraud Monitor", fontWeight = FontWeight.Bold, color = brand.gold, fontSize = 15.sp)
                    Text(
                        "Detects duplicate commissions, unusual withdrawals, repeated transfers, and suspicious spikes. Automated detection NEVER confiscates coins or suspends accounts without CEO review.",
                        fontSize = 11.5.sp,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }

        if (unloggedCandidates.isNotEmpty()) {
            item {
                Text("Live Detected Signals (${unloggedCandidates.size})", fontWeight = FontWeight.Bold, color = Color(0xFFF97316), fontSize = 14.sp)
            }
            items(unloggedCandidates, key = { it.id }) { cand ->
                Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant.copy(alpha = 0.75f), border = BorderStroke(1.dp, riskColor(cand.riskLevel).copy(alpha = 0.45f)), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(cand.riskCategory.replace("_", " ").uppercase(), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(cand.riskLevel.uppercase(), color = riskColor(cand.riskLevel), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                        }
                        Text("Agency: ${cand.agencyName} • Ref: ${cand.transactionRef.take(18)}", fontSize = 11.5.sp, color = brand.cyan)
                        Text(cand.riskReason, fontSize = 12.sp, color = colors.onSurfaceVariant)
                        Button(
                            onClick = { agentVm.ceoPublishFraudAlert(cand) },
                            modifier = Modifier.fillMaxWidth().testTag("ceo_log_fraud_${cand.id}")
                        ) {
                            Text("Open CEO Investigation Case", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        item {
            Text("Persisted CEO Fraud Cases (${persistedAlerts.size})", fontWeight = FontWeight.Bold, color = brand.gold, fontSize = 14.sp)
        }

        if (persistedAlerts.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                    Text("No active fraud investigation cases. All financial trails are clean.", color = colors.onSurfaceVariant, fontSize = 12.5.sp, modifier = Modifier.padding(14.dp))
                }
            }
        } else {
            items(persistedAlerts, key = { it.id }) { alert ->
                Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceVariant.copy(alpha = 0.72f), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${alert.riskLevel.uppercase()} • ${alert.riskCategory.replace("_", " ")}", fontWeight = FontWeight.Bold, color = riskColor(alert.riskLevel), fontSize = 13.sp)
                            Text(alert.investigationStatus.uppercase(), color = brand.gold, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        Text("Agency: ${alert.agencyName} • Tx: ${alert.transactionRef.take(18)}", fontSize = 11.5.sp, color = brand.cyan)
                        Text(alert.riskReason, fontSize = 12.sp, color = colors.onSurface)
                        if (!alert.ceoNote.isNullOrBlank()) {
                            Text("CEO Note: ${alert.ceoNote}", fontSize = 11.5.sp, color = brand.emerald)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(sdf.format(Date(alert.detectedAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis())), fontSize = 10.5.sp, color = colors.onSurfaceVariant)
                            FilledTonalButton(onClick = { reviewingAlert = alert }) {
                                Text("Update Investigation", fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    reviewingAlert?.let { al ->
        var status by remember(al) { mutableStateOf(al.investigationStatus) }
        var note by remember(al) { mutableStateOf(al.ceoNote ?: "") }
        AlertDialog(
            onDismissRequest = { reviewingAlert = null },
            title = { Text("CEO Fraud Review") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(al.riskReason, fontSize = 12.sp)
                    Text("Select Investigation Status:", style = MaterialTheme.typography.labelMedium)
                    listOf("open", "investigating", "cleared", "escalated", "confirmed").chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { st ->
                                FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.uppercase(), fontSize = 10.5.sp) })
                            }
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("CEO Investigation Note") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
            },
            dismissButton = { TextButton(onClick = { reviewingAlert = null }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    agentVm.ceoUpdateFraudInvestigation(al, status, note.ifBlank { "Reviewed by CEO" })
                    reviewingAlert = null
                }) { Text("Save Review") }
            }
        )
    }
}

// =============================================================================
// 4. CEO SUPPORT & DISPUTE CENTER MODULE
// =============================================================================

@Composable
fun CeoSupportDisputesContent(
    tickets: List<AgentSupportTicket>,
    activeReplies: List<AgentSupportReply>,
    agentVm: AgentManagementViewModel
) {
    val brand = LocalLalaBrand.current
    val colors = MaterialTheme.colorScheme
    var statusFilter by remember { mutableStateOf("all") }
    var activeTicket by remember { mutableStateOf<AgentSupportTicket?>(null) }

    val filtered = remember(tickets, statusFilter) {
        if (statusFilter == "all") tickets else tickets.filter { it.status == statusFilter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("all", "open", "in_progress", "resolved").forEach { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = st },
                        label = { Text(st.replace("_", " ").uppercase(), fontSize = 10.5.sp) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Text("No support tickets matching filter.", color = colors.onSurfaceVariant, fontSize = 12.5.sp, modifier = Modifier.padding(8.dp))
            }
        } else {
            items(filtered, key = { it.id }) { t ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceVariant.copy(alpha = 0.72f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            activeTicket = t
                            agentVm.selectSupportTicketForReplies(t.id)
                        }
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${t.ticketNumber} • ${t.agencyName}", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                            Text(t.status.replace("_", " ").uppercase(), color = brand.gold, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        Text(t.subject, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = colors.onSurface)
                        if (t.transactionRef.isNotBlank()) {
                            Text("Tx Ref: ${t.transactionRef}", fontSize = 11.5.sp, color = brand.cyan)
                        }
                        Text(t.lastReplyText.ifBlank { t.description }, fontSize = 11.5.sp, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }

    activeTicket?.let { t ->
        var newStatus by remember(t) { mutableStateOf(t.status) }
        var staffName by remember(t) { mutableStateOf(t.assignedStaffName ?: "CEO Desk") }
        var internalNote by remember(t) { mutableStateOf(t.internalNotes ?: "") }
        var replyText by remember { mutableStateOf("") }
        var internalOnlyReply by remember { mutableStateOf(false) }

        Dialog(onDismissRequest = { activeTicket = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = colors.surface,
                modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(0.88f)
            ) {
                Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${t.ticketNumber} • ${t.agencyName}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("${t.category.replace("_", " ").uppercase()} • Tx: ${t.transactionRef.ifBlank { "N/A" }}", fontSize = 11.5.sp, color = brand.cyan)
                        }
                        IconButton(onClick = { activeTicket = null }) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }

                    Text(t.description, fontSize = 12.sp, color = colors.onSurfaceVariant)

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("open", "in_progress", "waiting_for_agent", "resolved", "rejected").take(3).forEach { st ->
                            FilterChip(selected = newStatus == st, onClick = { newStatus = st }, label = { Text(st.replace("_", " "), fontSize = 10.sp) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("resolved", "rejected").forEach { st ->
                            FilterChip(selected = newStatus == st, onClick = { newStatus = st }, label = { Text(st.uppercase(), fontSize = 10.sp) })
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = staffName, onValueChange = { staffName = it }, label = { Text("Assigned Staff") }, singleLine = true, modifier = Modifier.weight(1f))
                        Button(onClick = {
                            agentVm.ceoUpdateSupportTicket(t, newStatus, null, staffName.trim(), internalNote.trim())
                        }) { Text("Update", fontSize = 11.5.sp) }
                    }
                    OutlinedTextField(value = internalNote, onValueChange = { internalNote = it }, label = { Text("CEO-Only Internal Case Notes") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(activeReplies, key = { it.id }) { rep ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (rep.internalOnly) colors.errorContainer.copy(alpha = 0.35f) else colors.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(
                                        "${rep.senderName} (${rep.senderRole.uppercase()})${if (rep.internalOnly) " • CEO INTERNAL" else ""}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = if (rep.internalOnly) colors.error else brand.gold
                                    )
                                    Text(rep.text, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Checkbox(checked = internalOnlyReply, onCheckedChange = { internalOnlyReply = it })
                        Text("CEO-only internal note (hidden from Agent)", fontSize = 11.5.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = replyText, onValueChange = { replyText = it }, placeholder = { Text("Write reply...", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.weight(1f))
                        Button(onClick = {
                            if (replyText.isNotBlank()) {
                                agentVm.replyToSupportTicket(t, "CEO Support", replyText.trim(), internalOnly = internalOnlyReply)
                                replyText = ""
                            }
                        }) { Text("Send") }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 5. CEO BULK OPERATIONS & STRUCTURED AUDIT LOGS MODULE
// =============================================================================

@Composable
fun CeoBulkAndAuditContent(
    allAgencies: List<AgentProfile>,
    allHosts: List<HostRecord>,
    auditLogs: List<CeoStructuredAuditLog>,
    agentVm: AgentManagementViewModel
) {
    val brand = LocalLalaBrand.current
    val colors = MaterialTheme.colorScheme
    var showBulkAgencies by remember { mutableStateOf(false) }
    var showBulkHosts by remember { mutableStateOf(false) }
    val sdf = remember { SimpleDateFormat("MM-dd HH:mm", Locale.US) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceVariant.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, brand.gold.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("CEO Bulk Operations (Cycle-Protected & Audited)", fontWeight = FontWeight.Bold, color = brand.gold, fontSize = 15.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { showBulkAgencies = true },
                            modifier = Modifier.weight(1f).testTag("ceo_bulk_assign_agencies_btn")
                        ) { Text("Bulk Assign Agencies", fontSize = 11.5.sp) }
                        FilledTonalButton(
                            onClick = { showBulkHosts = true },
                            modifier = Modifier.weight(1f).testTag("ceo_bulk_reassign_hosts_btn")
                        ) { Text("Bulk Reassign Hosts", fontSize = 11.5.sp) }
                    }
                }
            }
        }

        item {
            Text("Immutable CEO Structured Audit Trail (${auditLogs.size})", fontWeight = FontWeight.Bold, color = brand.gold, fontSize = 14.sp)
        }

        if (auditLogs.isEmpty()) {
            item {
                Text("No structured CEO audit events recorded yet.", color = colors.onSurfaceVariant, fontSize = 12.5.sp, modifier = Modifier.padding(8.dp))
            }
        } else {
            items(auditLogs, key = { it.id }) { log ->
                Surface(shape = RoundedCornerShape(12.dp), color = colors.surfaceVariant.copy(alpha = 0.68f), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(log.actionType.replace("_", " ").uppercase(), fontWeight = FontWeight.Bold, color = brand.cyan, fontSize = 12.sp)
                            Text(sdf.format(Date(log.createdAt?.toDate()?.time ?: log.createdAtMillis)), fontSize = 10.5.sp, color = colors.onSurfaceVariant)
                        }
                        Text("Admin: ${log.adminName} • Target: ${log.targetUid.take(12)} • Agency: ${log.agencyId.take(12)}", fontSize = 11.sp, color = colors.onSurfaceVariant)
                        Text("${log.previousValue} → ${log.newValue}", fontSize = 12.sp, color = colors.onSurface, fontWeight = FontWeight.Medium)
                        if (log.reason.isNotBlank()) {
                            Text("Reason: ${log.reason}", fontSize = 11.sp, color = brand.gold)
                        }
                    }
                }
            }
        }
    }

    if (showBulkAgencies) {
        var selectedUids by remember { mutableStateOf(emptySet<String>()) }
        var targetParent by remember { mutableStateOf<AgentProfile?>(null) }
        var reason by remember { mutableStateOf("CEO bulk hierarchy alignment") }
        val activeAgents = remember(allAgencies) { allAgencies.filter { it.agentPrivilegeActive } }

        AlertDialog(
            onDismissRequest = { showBulkAgencies = false },
            title = { Text("Bulk Assign Agencies") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { Text("1. Select Agencies to Move (${selectedUids.size} selected):", style = MaterialTheme.typography.labelMedium) }
                    items(allAgencies.take(20), key = { it.agentUid }) { ag ->
                        val checked = ag.agentUid in selectedUids
                        Row(Modifier.fillMaxWidth().clickable {
                            selectedUids = if (checked) selectedUids - ag.agentUid else selectedUids + ag.agentUid
                        }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = checked, onCheckedChange = {
                                selectedUids = if (it) selectedUids + ag.agentUid else selectedUids - ag.agentUid
                            })
                            Text("${ag.agencyName} (${ag.commissionRate}%)", fontSize = 12.5.sp)
                        }
                    }
                    item { Text("2. Target Parent Agent:", style = MaterialTheme.typography.labelMedium) }
                    item {
                        FilterChip(selected = targetParent == null, onClick = { targetParent = null }, label = { Text("Direct CEO Management") })
                    }
                    items(activeAgents.take(8), key = { "p_${it.agentUid}" }) { p ->
                        FilterChip(selected = targetParent?.agentUid == p.agentUid, onClick = { targetParent = p }, label = { Text("${p.agencyName} (${p.commissionRate}%)") })
                    }
                    item {
                        OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Mandatory Audit Reason") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showBulkAgencies = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    enabled = selectedUids.isNotEmpty() && reason.trim().length >= 3,
                    onClick = {
                        val list = allAgencies.filter { it.agentUid in selectedUids }
                        agentVm.ceoBulkAssignAgencies(list, targetParent, allAgencies, reason.trim())
                        showBulkAgencies = false
                    }
                ) { Text("Apply Bulk Move") }
            }
        )
    }

    if (showBulkHosts) {
        var selectedHostUids by remember { mutableStateOf(emptySet<String>()) }
        var targetAgency by remember { mutableStateOf(allAgencies.firstOrNull()) }
        var reason by remember { mutableStateOf("CEO bulk host reassignment") }

        AlertDialog(
            onDismissRequest = { showBulkHosts = false },
            title = { Text("Bulk Reassign Hosts") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { Text("1. Select Hosts (${selectedHostUids.size} selected):", style = MaterialTheme.typography.labelMedium) }
                    items(allHosts.take(20), key = { it.hostUid }) { h ->
                        val checked = h.hostUid in selectedHostUids
                        Row(Modifier.fillMaxWidth().clickable {
                            selectedHostUids = if (checked) selectedHostUids - h.hostUid else selectedHostUids + h.hostUid
                        }, verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = checked, onCheckedChange = {
                                selectedHostUids = if (it) selectedHostUids + h.hostUid else selectedHostUids - h.hostUid
                            })
                            Text("${h.hostName} (${h.agencyName ?: "Independent"})", fontSize = 12.5.sp)
                        }
                    }
                    item { Text("2. Target Agency:", style = MaterialTheme.typography.labelMedium) }
                    items(allAgencies.take(10), key = { "ag_${it.agentUid}" }) { ag ->
                        FilterChip(selected = targetAgency?.agentUid == ag.agentUid, onClick = { targetAgency = ag }, label = { Text("${ag.agencyName} (${ag.commissionRate}%)") })
                    }
                    item {
                        OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Mandatory Audit Reason") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showBulkHosts = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    enabled = selectedHostUids.isNotEmpty() && targetAgency != null && reason.trim().length >= 3,
                    onClick = {
                        val list = allHosts.filter { it.hostUid in selectedHostUids }
                        targetAgency?.let { ag ->
                            agentVm.ceoBulkReassignHosts(list, ag, reason.trim())
                        }
                        showBulkHosts = false
                    }
                ) { Text("Reassign Hosts") }
            }
        )
    }
}

@Composable
private fun CeoToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

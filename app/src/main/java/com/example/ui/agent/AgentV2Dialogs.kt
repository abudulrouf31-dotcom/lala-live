package com.example.ui.agent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.agent.*
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmtV2(v: Long): String = NumberFormat.getNumberInstance(Locale.US).format(v)

private fun healthColor(band: String): Color = when (band) {
    "Excellent" -> Color(0xFF16A34A)
    "Good" -> Color(0xFF2563EB)
    "Average" -> Color(0xFFD97706)
    "Needs Improvement" -> Color(0xFFEA580C)
    else -> Color(0xFFDC2626)
}

// =============================================================================
// 1. COMPACT MONTHLY TARGET + RANK + HEALTH SCORE CARD (FOR AGENT DASHBOARD)
// =============================================================================

@Composable
fun AgentTargetHealthRankCard(
    agentProfile: AgentProfile,
    targetProgress: AgencyTargetProgress,
    rankEval: AgentRankEvaluation,
    healthScore: AgencyHealthScore,
    onOpenNetworkTree: () -> Unit,
    onOpenSimulator: () -> Unit,
    onOpenFinancialReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = AgentCardWhite,
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("agent_v2_intelligence_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Monthly Target (${targetProgress.monthKey})",
                            color = AgentInkDark,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = healthColor(healthScore.band).copy(alpha = 0.14f)
                        ) {
                            Text(
                                "${healthScore.band} ${healthScore.score}",
                                color = healthColor(healthScore.band),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        "Rank ${rankEval.calculatedRank} • ${targetProgress.completionPercent}% target done • Remaining ${fmtV2(targetProgress.remainingCoins)}",
                        color = AgentInkMuted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = "Expand performance details",
                    tint = AgentInkMuted
                )
            }

            // Target completion progress bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { (targetProgress.completionPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = AgentIndigo,
                    trackColor = Color(0xFFEAEFFC)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "Achieved: ${fmtV2(targetProgress.currentAchievementCoins)}",
                        color = AgentInkDark,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Goal: ${fmtV2(targetProgress.monthlyTargetCoins)}",
                        color = AgentInkMuted,
                        fontSize = 11.sp
                    )
                }
            }

            if (expanded) {
                HorizontalDivider(color = AgentDivider)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactV2MetricPill(
                        label = "Daily Pace",
                        value = "${fmtV2(targetProgress.dailyPerformanceCoins)} / ${fmtV2(targetProgress.dailyTargetPaceCoins)}",
                        modifier = Modifier.weight(1f)
                    )
                    CompactV2MetricPill(
                        label = "Valid Hosts",
                        value = "${targetProgress.validHostsCurrent} / ${targetProgress.validHostsTarget}",
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactV2MetricPill(
                        label = "Active Hosts",
                        value = "${targetProgress.activeHostsCurrent} / ${targetProgress.activeHostsTarget}",
                        modifier = Modifier.weight(1f)
                    )
                    CompactV2MetricPill(
                        label = "Rank Progress",
                        value = if (rankEval.nextRank != null) "${rankEval.upgradeProgressPercent}% → ${rankEval.nextRank}" else "MAX S RANK",
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    "Rank ${rankEval.calculatedRank} Benefits: ${rankEval.benefitsSummary}",
                    color = AgentInkMuted,
                    fontSize = 11.sp
                )
                if (rankEval.downgradeReason != null) {
                    Text(
                        rankEval.downgradeReason,
                        color = Color(0xFFD97706),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    "Health Score Breakdown: Active ${healthScore.activeHostsScore} • Valid ${healthScore.validActivityScore} • Gifting ${healthScore.giftingScore} • Compliance ${healthScore.complianceScore} (read-only — never changes ${agentProfile.commissionRate}% rate).",
                    color = AgentInkMuted,
                    fontSize = 10.5.sp
                )
            }

            // Clean V2 Quick Intelligence Row
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onOpenNetworkTree,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).testTag("agent_v2_open_tree")
                ) {
                    Icon(Icons.Default.AccountTree, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tree", fontSize = 11.5.sp, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onOpenSimulator,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).testTag("agent_v2_open_sim")
                ) {
                    Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Simulator", fontSize = 11.5.sp, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onOpenFinancialReport,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).testTag("agent_v2_open_finance")
                ) {
                    Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reports", fontSize = 11.5.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun CompactV2MetricPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFF6F7FC),
        modifier = modifier
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = AgentInkMuted, fontSize = 10.5.sp)
            Text(value, color = AgentInkDark, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// =============================================================================
// 2. COMPLETE MULTI-LEVEL AGENCY NETWORK TREE DIALOG
// =============================================================================

@Composable
fun AgencyNetworkTreeDialog(
    viewerUid: String,
    isCeo: Boolean,
    allAgencies: List<AgentProfile>,
    walletsByUid: Map<String, AgentWallet>,
    hostsByAgencyUid: Map<String, List<HostRecord>>,
    targetsByAgencyUid: Map<String, AgencyMonthlyTarget>,
    fraudCountByAgencyUid: Map<String, Int>,
    rankConfig: AgentRankConfig,
    onRequestTransfer: (AgentProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var expandedUids by remember(allAgencies) {
        mutableStateOf(allAgencies.map { it.agentUid }.toSet())
    }
    var inspectedNode by remember { mutableStateOf<AgencyTreeNode?>(null) }

    val treeNodes = remember(
        viewerUid, isCeo, allAgencies, walletsByUid, hostsByAgencyUid,
        targetsByAgencyUid, fraudCountByAgencyUid, rankConfig, expandedUids, search
    ) {
        AgentV2IntelligenceEngine.buildAuthorizedNetworkTree(
            viewerUid = viewerUid,
            isCeo = isCeo,
            allAgencies = allAgencies,
            walletsByUid = walletsByUid,
            hostsByAgencyUid = hostsByAgencyUid,
            targetsByAgencyUid = targetsByAgencyUid,
            fraudCountByAgencyUid = fraudCountByAgencyUid,
            rankConfig = rankConfig,
            expandedUids = expandedUids,
            searchQuery = search
        )
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AgentBgLight,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
                .testTag("agency_network_tree_dialog")
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (isCeo) "Global Agency Network Tree" else "My Authorized Agency Tree",
                            color = AgentInkDark,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        Text(
                            "${treeNodes.size} visible agencies • Tap chevron to expand/collapse",
                            color = AgentInkMuted,
                            fontSize = 11.5.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = AgentInkDark)
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search name, UID, or Agency ID...", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("network_tree_search")
                    )
                    TextButton(onClick = {
                        expandedUids = if (expandedUids.isEmpty()) allAgencies.map { it.agentUid }.toSet() else emptySet()
                    }) {
                        Text(if (expandedUids.isEmpty()) "Expand" else "Collapse", fontSize = 11.5.sp, color = AgentIndigo)
                    }
                }

                if (isCeo) {
                    Surface(shape = RoundedCornerShape(12.dp), color = AgentIndigo.copy(alpha = 0.1f)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = AgentIndigo, modifier = Modifier.size(16.dp))
                            Text("CEO ROOT • Full Multi-Level Hierarchy", color = AgentIndigo, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }

                if (treeNodes.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("No matching agencies in your authorized hierarchy.", color = AgentInkMuted, fontSize = 13.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(treeNodes, key = { it.agency.agentUid }) { node ->
                            val indentDp = (node.depth * 18).coerceAtMost(72).dp
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = AgentCardWhite,
                                border = BorderStroke(
                                    1.dp,
                                    if (node.agency.agentPrivilegeActive) AgentIndigo.copy(alpha = 0.35f) else AgentDivider
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = indentDp)
                                    .clickable { inspectedNode = node }
                                    .testTag("tree_node_${node.agency.agentUid}")
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (node.hasChildren) {
                                                IconButton(
                                                    onClick = {
                                                        expandedUids = if (node.agency.agentUid in expandedUids) {
                                                            expandedUids - node.agency.agentUid
                                                        } else {
                                                            expandedUids + node.agency.agentUid
                                                        }
                                                    },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(
                                                        if (node.isExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                                                        contentDescription = "Toggle branch",
                                                        tint = AgentIndigo
                                                    )
                                                }
                                            } else {
                                                Box(
                                                    Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(AgentIndigo.copy(alpha = 0.45f))
                                                )
                                            }
                                            Column {
                                                Text(
                                                    node.agency.agencyName,
                                                    color = AgentInkDark,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    "ID: ${node.agency.agencyIdCode ?: node.agency.inviteCode} • L${node.depth} • ${if (node.agency.agentPrivilegeActive) "AGENT" else "SUB-AGENCY"}",
                                                    color = AgentInkMuted,
                                                    fontSize = 10.5.sp
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = Color(0xFFEEF1FF)
                                        ) {
                                            Text(
                                                "${node.agency.commissionRate}% • ${node.calculatedRank}",
                                                color = AgentIndigo,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Hosts: ${node.directHostsCount} • Subs: ${node.totalSubtreeAgencies} • Earned: ${fmtV2(node.totalEarnedCoins)}",
                                            color = AgentInkMuted,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            "${node.healthBand} (${node.healthScore})",
                                            color = healthColor(node.healthBand),
                                            fontSize = 10.5.sp,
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

    inspectedNode?.let { node ->
        AlertDialog(
            onDismissRequest = { inspectedNode = null },
            containerColor = AgentCardWhite,
            title = { Text(node.agency.agencyName, color = AgentInkDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Agency ID: ${node.agency.agencyIdCode ?: node.agency.inviteCode}", fontSize = 12.5.sp, color = AgentInkDark)
                    Text("Owner: ${node.agency.ownerName ?: "Creator"} (${node.agency.ownerLalaId ?: node.agency.agentUid.take(8)})", fontSize = 12.sp, color = AgentInkMuted)
                    Text("Parent: ${node.agency.parentAgencyName?.ifBlank { "Direct CEO" } ?: "Direct CEO"}", fontSize = 12.sp, color = AgentInkMuted)
                    Text("Commission: ${node.agency.commissionRate}% • Rank: ${node.calculatedRank} • Status: ${if (node.agency.enabled) "Active" else "Paused"}", fontSize = 12.sp, color = AgentIndigo, fontWeight = FontWeight.SemiBold)
                    Text("Direct Hosts: ${node.directHostsCount} • Subtree Agencies: ${node.totalSubtreeAgencies}", fontSize = 12.sp, color = AgentInkDark)
                    Text("Earned Total: ${fmtV2(node.totalEarnedCoins)} • Wallet Available: ${fmtV2(node.availableWalletCoins)}", fontSize = 12.sp, color = AgentInkDark)
                    Text("Agency Health: ${node.healthBand} (${node.healthScore}/100)", fontSize = 12.sp, color = healthColor(node.healthBand), fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = {
                if (isCeo || node.parentUid == viewerUid) {
                    Button(onClick = {
                        val ag = node.agency
                        inspectedNode = null
                        onRequestTransfer(ag)
                    }) {
                        Text(if (isCeo) "Transfer Agency" else "Request Transfer")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectedNode = null }) { Text("Close") }
            }
        )
    }
}

// =============================================================================
// 3. COMMISSION SIMULATOR (STRICTLY READ-ONLY — NEVER MUTATES WALLETS)
// =============================================================================

@Composable
fun CommissionSimulatorDialog(
    initialParentRate: Int,
    onDismiss: () -> Unit
) {
    var parentRate by remember { mutableFloatStateOf(initialParentRate.coerceIn(0, 50).toFloat()) }
    var childRate by remember { mutableFloatStateOf((initialParentRate - 8).coerceIn(0, 50).toFloat()) }
    var coinsText by remember { mutableStateOf("100000") }

    val sim = remember(parentRate, childRate, coinsText) {
        AgentV2IntelligenceEngine.simulateCommission(
            parentCommissionPercent = parentRate.toInt(),
            childCommissionPercent = childRate.toInt(),
            eligibleGiftingCoins = coinsText.toLongOrNull() ?: 0L
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AgentCardWhite,
            modifier = Modifier.fillMaxWidth().testTag("commission_simulator_dialog")
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Calculate, contentDescription = null, tint = AgentIndigo)
                        Text("Commission Simulator", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = AgentInkDark)
                    }
                }

                Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFFEEF2FF)) {
                    Text(
                        "Read-only calculator — never modifies real wallet balances or commission records.",
                        color = AgentIndigo,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Parent Agency Commission", color = AgentInkDark, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        Text("${parentRate.toInt()}%", color = AgentIndigo, fontWeight = FontWeight.Bold)
                    }
                    Slider(value = parentRate, onValueChange = { parentRate = it }, valueRange = 0f..50f, steps = 49)
                }

                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Child Agency Commission", color = AgentInkDark, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        Text("${childRate.toInt()}%", color = AgentPurple, fontWeight = FontWeight.Bold)
                    }
                    Slider(value = childRate, onValueChange = { childRate = it }, valueRange = 0f..50f, steps = 49)
                }

                OutlinedTextField(
                    value = coinsText,
                    onValueChange = { coinsText = it.filter { ch -> ch.isDigit() }.take(12) },
                    label = { Text("Estimated Eligible Gifting Coins") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sim_coins_input")
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFF4F6FF),
                    border = BorderStroke(1.dp, AgentIndigo.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Formula: ${sim.formulaDisplay}", color = AgentInkMuted, fontSize = 11.5.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Agent Override Rate", color = AgentInkDark, fontSize = 13.sp)
                            Text("${sim.diffCommissionPercent}%", color = AgentIndigo, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Expected Agent Earnings", color = AgentInkDark, fontSize = 13.sp)
                            Text("${fmtV2(sim.expectedAgentEarningsCoins)} coins", color = Color(0xFF16A34A), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Child Agency Direct Share", color = AgentInkMuted, fontSize = 12.sp)
                            Text("${fmtV2(sim.expectedChildAgencyCoins)} coins", color = AgentInkDark, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text("Done")
                }
            }
        }
    }
}

// =============================================================================
// 4. ADVANCED FINANCIAL INTELLIGENCE REPORT + PDF / EXCEL(CSV) EXPORT
// =============================================================================

@Composable
fun AdvancedFinancialReportDialog(
    agencyName: String,
    ledger: List<AgentCommissionLedgerEntry>,
    wallet: AgentWallet?,
    withdrawals: List<AgentWithdrawalRequest>,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var rangeMode by remember { mutableStateOf("Last 30 Days") }
    var customDaysBack by remember { mutableStateOf("14") }
    val dayMs = 86_400_000L
    val nowMs = remember { System.currentTimeMillis() }

    val (startMs, endMs) = remember(rangeMode, customDaysBack, nowMs) {
        when (rangeMode) {
            "Today" -> (nowMs - dayMs) to nowMs
            "Yesterday" -> (nowMs - 2 * dayMs) to (nowMs - dayMs)
            "Last 7 Days" -> (nowMs - 7 * dayMs) to nowMs
            "This Month" -> (nowMs - 30 * dayMs) to nowMs
            "Last Month" -> (nowMs - 60 * dayMs) to (nowMs - 30 * dayMs)
            "Custom" -> {
                val d = (customDaysBack.toLongOrNull() ?: 14L).coerceIn(1L, 365L)
                (nowMs - d * dayMs) to nowMs
            }
            else -> (nowMs - 30 * dayMs) to nowMs
        }
    }

    val report = remember(ledger, wallet, withdrawals, startMs, endMs) {
        AgentV2IntelligenceEngine.buildFinancialReport(
            ledger = ledger,
            wallet = wallet,
            withdrawals = withdrawals,
            startMillis = startMs,
            endMillis = endMs,
            nowMillis = nowMs
        )
    }

    val sdf = remember { SimpleDateFormat("MM-dd HH:mm", Locale.US) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AgentBgLight,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.9f)
                .testTag("advanced_financial_report_dialog")
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Financial Intelligence Report", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(agencyName, color = AgentInkMuted, fontSize = 12.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = AgentInkDark)
                    }
                }

                // Date range chips
                val ranges = listOf("Today", "Yesterday", "Last 7 Days", "Last 30 Days", "This Month", "Last Month", "Custom")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ranges.take(4).forEach { r ->
                        FilterChip(
                            selected = rangeMode == r,
                            onClick = { rangeMode = r },
                            label = { Text(r, fontSize = 10.5.sp) }
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    ranges.drop(4).forEach { r ->
                        FilterChip(
                            selected = rangeMode == r,
                            onClick = { rangeMode = r },
                            label = { Text(r, fontSize = 10.5.sp) }
                        )
                    }
                    if (rangeMode == "Custom") {
                        OutlinedTextField(
                            value = customDaysBack,
                            onValueChange = { customDaysBack = it.filter { c -> c.isDigit() }.take(3) },
                            label = { Text("Days", fontSize = 10.sp) },
                            singleLine = true,
                            modifier = Modifier.width(84.dp)
                        )
                    }
                }

                // Export PDF & Excel/CSV Buttons
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            AgentReportExporter.exportPdfAndShare(context, agencyName, report)
                                .onSuccess { onNotify("PDF statement exported: ${it.name}") }
                                .onFailure { onNotify("PDF export failed: ${it.message}") }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("export_pdf_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export PDF", fontSize = 12.sp)
                    }
                    FilledTonalButton(
                        onClick = {
                            AgentReportExporter.exportCsvAndShare(context, agencyName, report)
                                .onSuccess { onNotify("Excel/CSV report exported: ${it.name}") }
                                .onFailure { onNotify("CSV export failed: ${it.message}") }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("export_csv_btn")
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export Excel/CSV", fontSize = 12.sp)
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Surface(shape = RoundedCornerShape(16.dp), color = AgentCardWhite, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Earnings & Settlement Breakdown", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CompactV2MetricPill("Daily", fmtV2(report.dailyEarningsCoins), Modifier.weight(1f))
                                    CompactV2MetricPill("Weekly", fmtV2(report.weeklyEarningsCoins), Modifier.weight(1f))
                                    CompactV2MetricPill("Monthly", fmtV2(report.monthlyEarningsCoins), Modifier.weight(1f))
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CompactV2MetricPill("Lifetime", fmtV2(report.lifetimeEarningsCoins), Modifier.weight(1f))
                                    CompactV2MetricPill("Parent Comm", fmtV2(report.parentAgencyCommissionCoins), Modifier.weight(1f))
                                    CompactV2MetricPill("Child Comm", fmtV2(report.childAgencyCommissionCoins), Modifier.weight(1f))
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CompactV2MetricPill("Comm Diff", fmtV2(report.commissionDifferenceCoins), Modifier.weight(1f))
                                    CompactV2MetricPill("Pending", fmtV2(report.pendingCommissionCoins), Modifier.weight(1f))
                                    CompactV2MetricPill("Approved", fmtV2(report.approvedCommissionCoins), Modifier.weight(1f))
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CompactV2MetricPill("Available Wallet", fmtV2(report.availableWalletCoins), Modifier.weight(1f))
                                    CompactV2MetricPill("Paid / Withdrawn", fmtV2(report.withdrawnCoins), Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            "Transaction-Level Ledger (${report.transactions.size})",
                            color = AgentInkDark,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    if (report.transactions.isEmpty()) {
                        item {
                            Surface(shape = RoundedCornerShape(14.dp), color = AgentCardWhite, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    "No verified commission transactions in the selected date range.",
                                    color = AgentInkMuted,
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(report.transactions, key = { "${it.transactionId}_${it.transactionDateMillis}" }) { tx ->
                            Surface(shape = RoundedCornerShape(14.dp), color = AgentCardWhite, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            "Tx ${tx.transactionId.take(16)}",
                                            color = AgentInkDark,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.5.sp
                                        )
                                        Text(
                                            "+${fmtV2(tx.commissionAmount)} coins",
                                            color = Color(0xFF16A34A),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.sp
                                        )
                                    }
                                    Text(
                                        "Agency: ${tx.sourceAgencyName} • Host: ${tx.hostName} (${tx.hostUid.take(8)})",
                                        color = AgentInkMuted,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        "Gross: ${fmtV2(tx.grossEligibleAmount)} • Parent ${tx.parentCommissionPercent}% - Child ${tx.childCommissionPercent}% = Agent ${tx.agentCommissionPercent}%",
                                        color = AgentIndigo,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(sdf.format(Date(tx.transactionDateMillis)), color = AgentInkMuted, fontSize = 10.5.sp)
                                        Text(
                                            tx.settlementStatus.uppercase(Locale.US),
                                            color = Color(0xFF16A34A),
                                            fontSize = 10.5.sp,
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

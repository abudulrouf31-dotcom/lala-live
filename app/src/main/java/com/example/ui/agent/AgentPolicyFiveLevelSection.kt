package com.example.ui.agent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.agent.AgentCommissionLedgerEntry
import com.example.data.agent.AgentWallet
import com.example.data.policy.HostViolationRecord
import com.example.data.policy.PlatformPolicyConfig
import com.example.data.policy.PlatformPolicyEngine
import java.text.NumberFormat
import java.util.Locale

private val LuxBg = Color(0xFF0E0B16)
private val LuxCard = Color(0xFF171324)
private val LuxGold = Color(0xFFF5C451)
private val LuxGoldSoft = Color(0xFFFFE6A3)
private val LuxPurple = Color(0xFF8B5CF6)
private val LuxEmerald = Color(0xFF22C55E)
private val LuxAmber = Color(0xFFF59E0B)
private val LuxCrimson = Color(0xFFEF4444)
private val LuxMuted = Color(0xFFA7A1B8)

private fun fmtNum(n: Long): String = NumberFormat.getNumberInstance(Locale.US).format(n)

/**
 * Custom 5-Level Agent Commission Dashboard (A1–A5) + Visual Agency Network Tree +
 * Host Income vs Agent Income Split + Host Violation Records + 7-Day Host Add Policy Banner.
 * Reads 100% live CEO policy from `PlatformPolicyConfig` (zero hardcoded rates or targets).
 */
@Composable
fun AgentFiveLevelPolicyDashboardCard(
    policy: PlatformPolicyConfig,
    agentProfile: AgentProfile,
    agentWallet: AgentWallet?,
    subAgencies: List<AgentProfile>,
    managedHosts: List<HostRecord>,
    commissionLedger: List<AgentCommissionLedgerEntry>,
    hostViolations: List<HostViolationRecord>,
    monthlyEligibleGems: Long,
    modifier: Modifier = Modifier
) {
    val activeHostsCount = managedHosts.count { it.status == "active" }.coerceAtLeast(agentProfile.hostCount)
    val resolved = remember(monthlyEligibleGems, activeHostsCount, policy) {
        PlatformPolicyEngine.resolveAgentLevelA1ToA5(
            monthlyEligibleGems = monthlyEligibleGems,
            activeHostCount = activeHostsCount,
            config = policy
        )
    }

    var subTab by remember { mutableIntStateOf(0) } // 0 = A1-A5 Tiers, 1 = Network Tree, 2 = Host vs Agent Income, 3 = Violations

    val earnedCommission = agentWallet?.totalEarnedCoins ?: agentProfile.accumulatedEarnings.toLong()
    val pendingCommission = agentWallet?.pendingCoins ?: 0L
    val paidCommission = agentWallet?.withdrawnCoins ?: 0L
    val directHostIncome = commissionLedger.filter { it.commissionCategory != "sub_agency_override" }.sumOf { it.commissionCoins }
    val subAgentOverrideIncome = commissionLedger.filter { it.commissionCategory == "sub_agency_override" }.sumOf { it.commissionCoins }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("agent_five_level_a1_a5_dashboard"),
        shape = RoundedCornerShape(22.dp),
        color = LuxBg,
        border = BorderStroke(1.2.dp, LuxGold.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header: Custom 5-Level Agent Tier Hero
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF28144D), Color(0xFF1B1233), Color(0xFF33230A))
                        )
                    )
                    .padding(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "LALA LIVE AGENT TIER (A1–A5)",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = LuxGold,
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "${resolved.currentLevel.levelCode} • ${resolved.currentLevel.displayName}",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LuxGold.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, LuxGold)
                        ) {
                            Text(
                                text = "${resolved.currentLevel.commissionPercent}%",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = LuxGold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Progress to next level
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Monthly Eligible: ${fmtNum(resolved.monthlyEligibleGems)} Gems",
                                fontSize = 11.sp,
                                color = LuxGoldSoft,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = resolved.nextLevel?.let { "Next ${it.levelCode} (${it.commissionPercent}%)" } ?: "MAX LEVEL",
                                fontSize = 11.sp,
                                color = LuxEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { resolved.progressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = LuxGold,
                            trackColor = Color.White.copy(alpha = 0.14f)
                        )
                        Text(
                            text = if (resolved.nextLevel != null) {
                                "Remaining to ${resolved.nextLevel.levelCode}: ${fmtNum(resolved.remainingGemsToNext)} Gems • Min Active Hosts: ${resolved.currentLevel.minActiveHosts} (You: $activeHostsCount)"
                            } else {
                                "Top Royal Agent Tier unlocked! Policy v${policy.version} • Effective ${policy.effectiveDateIso}"
                            },
                            fontSize = 10.5.sp,
                            color = LuxMuted
                        )
                    }

                    // 3 KPI Pills: Earned / Pending / Paid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AgentPolicyKpiPill("Earned", fmtNum(earnedCommission), LuxGold, Modifier.weight(1f))
                        AgentPolicyKpiPill("Pending", fmtNum(pendingCommission), LuxAmber, Modifier.weight(1f))
                        AgentPolicyKpiPill("Paid", fmtNum(paidCommission), LuxEmerald, Modifier.weight(1f))
                    }
                }
            }

            // Agency Governance Notice (7-day host add, 30-day 7 active hosts, 14-day cooldown)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = LuxPurple.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, LuxPurple.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = LuxGold, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Policy v${policy.version}: Direct Add Host within ${policy.agencyPolicy.newHostDirectAddDays}d of signup • Retain ${policy.agencyPolicy.minActiveHostsPer30Days}+ active hosts/30d • Change Agency cooldown ${policy.agencyPolicy.hostLeaveCooldownDays}d",
                        fontSize = 10.5.sp,
                        color = Color.White.copy(alpha = 0.88f),
                        lineHeight = 14.sp
                    )
                }
            }

            // 4 Sub-Tabs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("A1–A5", "Tree", "Income", "Violations").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = subTab == idx,
                        onClick = { subTab = idx },
                        label = { Text(label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.weight(1f).testTag("agent_policy_subtab_$idx")
                    )
                }
            }

            when (subTab) {
                0 -> {
                    // 5-Level Custom Agent Commission Matrix (A1–A5)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        policy.agentLevels.forEach { lvl ->
                            val isCurrent = lvl.levelCode.equals(resolved.currentLevel.levelCode, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isCurrent) LuxGold.copy(alpha = 0.16f) else LuxCard,
                                border = BorderStroke(
                                    width = if (isCurrent) 1.2.dp else 1.dp,
                                    color = if (isCurrent) LuxGold else Color.White.copy(alpha = 0.08f)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = lvl.levelCode,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (isCurrent) LuxGold else Color.White
                                            )
                                            Text(
                                                text = lvl.displayName,
                                                fontSize = 12.sp,
                                                color = Color.White.copy(alpha = 0.9f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isCurrent) {
                                                Surface(shape = RoundedCornerShape(6.dp), color = LuxGold) {
                                                    Text("CURRENT", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = Color.Black, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                                }
                                            }
                                        }
                                        Text(
                                            text = "Target: ${fmtNum(lvl.monthlyIncomeTargetGems)} Gems • Min Hosts: ${lvl.minActiveHosts} • Golden Share: ${lvl.goldenBonusSharePercent}%",
                                            fontSize = 10.sp,
                                            color = LuxMuted
                                        )
                                        Text(
                                            text = "Upgrade: ${lvl.upgradeConditions}",
                                            fontSize = 10.sp,
                                            color = LuxGoldSoft.copy(alpha = 0.8f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "${lvl.commissionPercent}%",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = LuxGold
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Visual Agency Network Tree + Differential Override Calculation
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Hierarchy: CEO → Main Agency → Sub-Agency → Agent → Host",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = LuxGoldSoft
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LuxCard,
                            border = BorderStroke(1.dp, LuxGold.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Your Agency Node: ${agentProfile.agencyName} (${resolved.currentLevel.levelCode} • ${resolved.currentLevel.commissionPercent}%)",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LuxGold
                                )
                                Text(
                                    text = "Differential Override Formula: (Your Rate − Sub-Agent Rate) × Sub-Agent Eligible Income",
                                    fontSize = 10.5.sp,
                                    color = LuxMuted
                                )
                                if (subAgencies.isEmpty()) {
                                    Text(
                                        text = "No sub-agents invited yet. Share your invite code (${agentProfile.inviteCode}) to earn override commission on sub-agency income.",
                                        fontSize = 11.sp,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                } else {
                                    subAgencies.take(8).forEach { child ->
                                        val childResolved = PlatformPolicyEngine.resolveAgentLevelA1ToA5(
                                            monthlyEligibleGems = child.accumulatedEarnings.toLong(),
                                            activeHostCount = child.hostCount,
                                            config = policy
                                        )
                                        val overrideCalc = PlatformPolicyEngine.computeParentChildAgentOverride(
                                            parentLevel = resolved.currentLevel,
                                            childLevel = childResolved.currentLevel,
                                            childEligibleGems = child.accumulatedEarnings.toLong(),
                                            config = policy
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("↳ ${child.agencyName} (${childResolved.currentLevel.levelCode} • ${childResolved.currentLevel.commissionPercent}%)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                                                Text("Hosts: ${child.hostCount} • Volume: ${fmtNum(child.accumulatedEarnings.toLong())} Gems", fontSize = 10.sp, color = LuxMuted)
                                            }
                                            Text(
                                                text = if (overrideCalc.eligible) "+${overrideCalc.differentialRatePercent}% (${fmtNum(overrideCalc.parentOverrideGems)})" else "0% diff",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (overrideCalc.eligible) LuxEmerald else LuxMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Host Income vs Agent Override Income Split
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AgentPolicyKpiPill("Direct Host Comm", "${fmtNum(directHostIncome.toLong())} Gems", LuxGold, Modifier.weight(1f))
                            AgentPolicyKpiPill("Sub-Agent Override", "${fmtNum(subAgentOverrideIncome.toLong())} Gems", LuxPurple, Modifier.weight(1f))
                        }
                        Surface(shape = RoundedCornerShape(12.dp), color = LuxCard) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Recent Commission Records (${commissionLedger.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                if (commissionLedger.isEmpty()) {
                                    Text("No settled commission entries yet. Past settled records are locked to their historical policy version.", fontSize = 11.sp, color = LuxMuted)
                                } else {
                                    commissionLedger.take(6).forEach { entry ->
                                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(entry.sourceHostName.ifBlank { entry.childAgencyName.ifBlank { "Team Settlement" } }, fontSize = 11.5.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                                                Text("${entry.commissionCategory.replace("_", " ")} • Rate ${entry.diffCommissionRate}%", fontSize = 10.sp, color = LuxMuted)
                                            }
                                            Text("+${fmtNum(entry.commissionCoins.toLong())}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LuxEmerald)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    // Host Violation Records
                    Surface(shape = RoundedCornerShape(12.dp), color = LuxCard) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Host Violation & Compliance Records (${hostViolations.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            if (hostViolations.isEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = LuxEmerald, modifier = Modifier.size(18.dp))
                                    Text("Clean record! Zero active host violations across your agency.", fontSize = 11.5.sp, color = LuxEmerald)
                                }
                            } else {
                                hostViolations.take(8).forEach { v ->
                                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${v.hostName} • ${v.violationType}", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                            Text(v.penaltySummary, fontSize = 10.5.sp, color = LuxMuted)
                                        }
                                        Surface(shape = RoundedCornerShape(6.dp), color = LuxCrimson.copy(alpha = 0.2f)) {
                                            Text(v.severity.uppercase(), fontSize = 9.5.sp, color = LuxCrimson, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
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

@Composable
private fun AgentPolicyKpiPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color.Black.copy(alpha = 0.34f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, fontSize = 10.sp, color = LuxMuted, maxLines = 1)
            Text(value, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

package com.example.ui.agent

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AgencyCommissionRecord
import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.PublicProfile
import com.example.data.agent.AgencyBadgeRecord
import com.example.data.agent.AgencyCenterEngine
import com.example.data.agent.AgencyRankRow
import com.example.data.agent.AgencyRankingCategory
import com.example.data.agent.AgencyRankingPeriod
import com.example.data.policy.HostViolationRecord
import java.util.Calendar
import java.util.Locale

/**
 * Royal Dark Purple Agency Ranking Screen matching Reference Screenshots 11, 12, 13:
 * - 4 real data-driven categories: Host Earnings, Total Hosts, Live Duration, Overall Performance
 * - Weekly Rankings | Monthly toggle + live cycle countdown
 * - Top-3 Royal Crown Podium (#2 left, #1 center gold crown, #3 right)
 * - Ranked Glass Cards #4+
 * - Sticky bottom My Agency rank bar + "Collect reward" CTA
 */
@Composable
fun AgencyRankScreen(
    myAgencyUid: String,
    agencies: List<AgentProfile>,
    allHosts: List<HostRecord>,
    commissions: List<AgencyCommissionRecord>,
    approvedBadges: List<AgencyBadgeRecord>,
    publicProfiles: List<PublicProfile>,
    onCollectReward: (rank: Int, period: AgencyRankingPeriod) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var selectedCategory by remember { mutableStateOf(AgencyRankingCategory.HOST_EARNINGS) }
    var selectedPeriod by remember { mutableStateOf(AgencyRankingPeriod.WEEKLY) }

    val badgesByUid = remember(approvedBadges) { approvedBadges.associateBy { it.agencyUid } }
    val avatarsByUid = remember(publicProfiles) { publicProfiles.associate { it.userId to (it.avatarUri ?: "") } }

    val rankedRows = remember(selectedCategory, selectedPeriod, agencies, allHosts, commissions, badgesByUid, avatarsByUid) {
        AgencyCenterEngine.computeAgencyRankings(
            category = selectedCategory,
            period = selectedPeriod,
            agencies = agencies,
            allHosts = allHosts,
            commissions = commissions,
            badgesByUid = badgesByUid,
            avatarsByUid = avatarsByUid
        )
    }

    val top3 = rankedRows.take(3)
    val restRows = rankedRows.drop(3)
    val myRankRow = remember(rankedRows, myAgencyUid) { rankedRows.firstOrNull { it.agencyUid == myAgencyUid } }

    val countdownText = remember(selectedPeriod) {
        val cal = Calendar.getInstance()
        val daysLeft = if (selectedPeriod == AgencyRankingPeriod.WEEKLY) {
            (8 - cal.get(Calendar.DAY_OF_WEEK)).coerceIn(1, 7)
        } else {
            (cal.getActualMaximum(Calendar.DAY_OF_MONTH) - cal.get(Calendar.DAY_OF_MONTH)).coerceAtLeast(1)
        }
        "${daysLeft}d ${23 - cal.get(Calendar.HOUR_OF_DAY)}h left"
    }

    fun formatMetric(row: AgencyRankRow): String = when (selectedCategory) {
        AgencyRankingCategory.HOST_EARNINGS -> "${acFmt(row.hostEarningsGems)} gems"
        AgencyRankingCategory.TOTAL_HOSTS -> "${row.totalHostCount} hosts"
        AgencyRankingCategory.LIVE_DURATION -> String.format(Locale.US, "%.1f hrs", row.liveDurationHours)
        AgencyRankingCategory.OVERALL_PERFORMANCE -> "${acFmt(row.overallScore)} pts"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF140726), AcRoyalDarkBg, Color(0xFF2B1152)))
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(54.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("agent_rank_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text(
                    text = "Agent Rank",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.width(44.dp))
            }

            // 4 Ranking Category Tabs
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(AgencyRankingCategory.entries) { cat ->
                    val active = cat == selectedCategory
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) AcRoyalGold else Color.White.copy(alpha = 0.10f),
                        modifier = Modifier
                            .clickable { selectedCategory = cat }
                            .testTag("rank_cat_${cat.name.lowercase()}")
                    ) {
                        Text(
                            text = cat.shortLabel,
                            color = if (active) Color(0xFF281247) else Color(0xFFD9C9F5),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Weekly | Monthly + Countdown Pill
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.12f))
                        .padding(3.dp)
                ) {
                    AgencyRankingPeriod.entries.forEach { period ->
                        val active = period == selectedPeriod
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (active) AcPurplePrimary else Color.Transparent)
                                .clickable { selectedPeriod = period }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .testTag("rank_period_${period.name.lowercase()}")
                        ) {
                            Text(period.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
                Surface(shape = RoundedCornerShape(999.dp), color = Color.White.copy(alpha = 0.12f)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Timer, contentDescription = null, tint = AcRoyalGold, modifier = Modifier.size(14.dp))
                        Text(countdownText, color = AcRoyalGold, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Podium + List
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Top 3 Crown Podium
                item {
                    if (top3.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                            Text("No ranked agencies in this period yet", color = Color(0xFFCBB8EB), fontSize = 14.sp)
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            val second = top3.getOrNull(1)
                            val first = top3.getOrNull(0)
                            val third = top3.getOrNull(2)
                            PodiumColumn(row = second, rank = 2, metricText = second?.let(::formatMetric) ?: "--", height = 148.dp, crownColor = Color(0xFFDDE3EE), modifier = Modifier.weight(1f))
                            PodiumColumn(row = first, rank = 1, metricText = first?.let(::formatMetric) ?: "--", height = 178.dp, crownColor = AcRoyalGold, modifier = Modifier.weight(1.12f))
                            PodiumColumn(row = third, rank = 3, metricText = third?.let(::formatMetric) ?: "--", height = 136.dp, crownColor = Color(0xFFDF9B6D), modifier = Modifier.weight(1f))
                        }
                    }
                }

                // Rank #4+ Glass Cards
                items(restRows, key = { it.agencyUid }) { row ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = AcRoyalCard.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("${row.rank}", color = AcRoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.width(26.dp), textAlign = TextAlign.Center)
                            AcAvatar(uri = row.avatarUri, name = row.agencyName, size = 42.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(row.agencyName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (row.badgeText.isNotBlank()) AgencyBadgeChip(row.badgeText)
                                }
                                Text("ID:${row.agencyCode} • ${row.country}", color = Color(0xFFBBA8DC), fontSize = 11.sp)
                            }
                            Text(formatMetric(row), color = AcRoyalGold, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // Sticky Bottom My Agency Rank Bar + Collect Reward
        Surface(
            color = Color(0xFF210E3C),
            border = BorderStroke(1.dp, AcRoyalGold.copy(alpha = 0.35f)),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    Text(
                        text = myRankRow?.let { "#${it.rank}" } ?: "--",
                        color = AcRoyalGold,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )
                    Column {
                        Text(myRankRow?.agencyName ?: "My Agency", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        Text(
                            text = myRankRow?.let(::formatMetric) ?: "Grow your team to enter rankings",
                            color = Color(0xFFD2C0F0),
                            fontSize = 11.5.sp
                        )
                    }
                }
                Button(
                    onClick = { onCollectReward(myRankRow?.rank ?: 0, selectedPeriod) },
                    enabled = myRankRow != null && myRankRow.rank in 1..10,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AcRoyalGold, contentColor = Color(0xFF281247)),
                    modifier = Modifier.testTag("agent_rank_collect_reward")
                ) {
                    Text("Collect reward", fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
                }
            }
        }
    }
}

@Composable
private fun PodiumColumn(
    row: AgencyRankRow?,
    rank: Int,
    metricText: String,
    height: androidx.compose.ui.unit.Dp,
    crownColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 12.dp, bottomEnd = 12.dp),
        color = AcRoyalCard.copy(alpha = 0.92f),
        border = BorderStroke(1.2.dp, crownColor.copy(alpha = 0.55f)),
        modifier = modifier.height(height)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Rounded.WorkspacePremium, contentDescription = "Rank $rank", tint = crownColor, modifier = Modifier.size(if (rank == 1) 24.dp else 18.dp))
            Spacer(Modifier.height(4.dp))
            if (row != null) {
                AcAvatar(uri = row.avatarUri, name = row.agencyName, size = if (rank == 1) 46.dp else 38.dp)
                Spacer(Modifier.height(6.dp))
                Text(row.agencyName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(metricText, color = crownColor, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, maxLines = 1)
            } else {
                Text("#$rank", color = crownColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("Open", color = Color(0xFFA997C9), fontSize = 11.sp)
            }
        }
    }
}

/**
 * Top Hosts Screen matching Reference Screenshots 14 & 15:
 * - "Golden Host" | "Silver Hosts" segmented toggle
 * - Time filters (Daily / Weekly / Monthly) & Status filters (All | Working | Planning | Ended)
 * - Clickable into Host Detail Profile modal
 */
@Composable
fun AgencyTopHostsScreen(
    agency: AgentProfile,
    managedHosts: List<HostRecord>,
    publicProfiles: List<PublicProfile>,
    hostViolations: List<HostViolationRecord>,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var tierTab by remember { mutableIntStateOf(0) } // 0 = Golden Host, 1 = Silver Hosts
    var periodIdx by remember { mutableIntStateOf(1) } // 0=Daily, 1=Weekly, 2=Monthly
    var statusFilter by remember { mutableStateOf("All") }
    var selectedHost by remember { mutableStateOf<HostRecord?>(null) }

    val avatarsByUid = remember(publicProfiles) { publicProfiles.associate { it.userId to (it.avatarUri ?: "") } }

    val filtered = remember(managedHosts, tierTab, statusFilter) {
        managedHosts
            .filter { host ->
                val isGolden = host.totalPointsEarned >= 500_000 || host.verified
                val tierOk = if (tierTab == 0) isGolden else !isGolden
                val statusOk = when (statusFilter) {
                    "Working" -> host.status.equals("active", ignoreCase = true)
                    "Planning" -> host.status.equals("pending", ignoreCase = true)
                    "Ended" -> host.status.equals("suspended", ignoreCase = true)
                    else -> true
                }
                tierOk && statusOk
            }
            .sortedByDescending { it.totalPointsEarned }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AcCanvasBg)
            .navigationBarsPadding()
    ) {
        Surface(color = Color.White, shadowElevation = 1.dp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(54.dp)
                    .padding(horizontal = 6.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart).testTag("top_hosts_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AcInkDark)
                }
                Text("Top Hosts", color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.align(Alignment.Center))
            }
        }

        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Golden Host | Silver Hosts Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White)
                    .padding(4.dp)
            ) {
                listOf("Golden Host", "Silver Hosts").forEachIndexed { idx, label ->
                    val active = tierTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (active) AcPurplePrimary else Color.Transparent)
                            .clickable { tierTab = idx }
                            .padding(vertical = 10.dp)
                            .testTag("top_hosts_tier_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (active) Color.White else AcInkMuted, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    }
                }
            }

            // Period & Status Filters
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Daily", "Weekly", "Monthly").forEachIndexed { idx, label ->
                    val active = periodIdx == idx
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) AcPurpleSoft else Color.White,
                        border = BorderStroke(1.dp, if (active) AcPurplePrimary else Color(0xFFE7E4F0)),
                        modifier = Modifier.weight(1f).clickable { periodIdx = idx }
                    ) {
                        Text(label, color = if (active) AcPurpleDeep else AcInkMuted, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 7.dp))
                    }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("All", "Working", "Planning", "Ended")) { st ->
                    val active = statusFilter == st
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) AcInkDark else Color.White,
                        modifier = Modifier.clickable { statusFilter = st }
                    ) {
                        Text(st, color = if (active) Color.White else AcInkMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = AcPurplePrimary, modifier = Modifier.size(44.dp))
                    Text("No hosts in this category yet", color = AcInkMuted, fontSize = 14.sp)
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered.withIndex().toList(), key = { it.value.hostUid }) { (index, host) ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedHost = host }
                            .testTag("top_host_item_${host.hostUid}")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("#${index + 1}", color = if (index < 3) AcCoinGold else AcInkMuted, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, modifier = Modifier.width(28.dp))
                            AcAvatar(uri = avatarsByUid[host.hostUid], name = host.hostName, size = 44.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(host.hostName, fontWeight = FontWeight.Bold, color = AcInkDark, fontSize = 14.sp)
                                Text("ID:${host.hostLalaId.ifBlank { host.hostUid.take(8) }} • ${host.workingHours}h live", color = AcInkMuted, fontSize = 11.5.sp)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("${acFmt(host.totalPointsEarned)} gems", color = AcPurpleDeep, fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
                                Text(host.status.uppercase(), color = AcEmerald, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    selectedHost?.let { host ->
        HostDetailProfileModal(
            host = host,
            avatarUri = avatarsByUid[host.hostUid],
            agencyCommissionRate = agency.commissionRate,
            violations = hostViolations.filter { it.hostUid == host.hostUid },
            onDismiss = { selectedHost = null }
        )
    }
}

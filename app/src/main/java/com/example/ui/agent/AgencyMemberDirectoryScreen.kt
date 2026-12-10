package com.example.ui.agent

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.AgencyCommissionRecord
import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.PublicProfile
import com.example.data.agent.AgencyCenterEngine
import com.example.data.agent.AgencyDateRangePreset
import com.example.data.agent.AgentCommissionLedgerEntry
import com.example.data.policy.HostViolationRecord

/**
 * Host & Agent Member Directory matching Reference Screenshots 20, 21, 22, 23, 24:
 * - Host | Agent tabs
 * - "Please enter ID" search + Date Preset / Custom Calendar picker
 * - Pink "<- Swipe left to check more ->" hint bar
 * - Horizontally scrollable table with exact screenshot columns
 * - Clickable Host Detail Profile & Agent Detail Profile modals
 * - Remove Host (preserves all historical earnings & commission records)
 */
@Composable
fun AgencyMemberDirectoryScreen(
    initialTab: Int = 0, // 0 = Host, 1 = Agent
    agency: AgentProfile,
    managedHosts: List<HostRecord>,
    subAgencies: List<AgentProfile>,
    allApprovedAgents: List<AgentProfile>,
    allHostsForHierarchy: List<HostRecord>,
    publicProfiles: List<PublicProfile>,
    hostCommissions: List<AgencyCommissionRecord>,
    agentLedger: List<AgentCommissionLedgerEntry>,
    hostViolations: List<HostViolationRecord>,
    onRemoveHost: (HostRecord, String) -> Unit,
    onOpenInviteSubAgent: () -> Unit = {},
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf(AgencyDateRangePreset.LAST_30_DAYS) }
    var customStart by remember { mutableStateOf(0L) }
    var customEnd by remember { mutableStateOf(0L) }
    var showDateDialog by remember { mutableStateOf(false) }
    var showSwipeHint by remember { mutableStateOf(true) }

    var detailHost by remember { mutableStateOf<HostRecord?>(null) }
    var detailAgent by remember { mutableStateOf<AgentProfile?>(null) }
    var removeTargetHost by remember { mutableStateOf<HostRecord?>(null) }

    val (windowStart, windowEnd) = remember(selectedPreset, customStart, customEnd) {
        AgencyCenterEngine.resolveDateWindowMillis(selectedPreset, customStart, customEnd)
    }
    val avatarByUid = remember(publicProfiles) { publicProfiles.associate { it.userId to (it.avatarUri ?: "") } }

    val filteredHosts = remember(managedHosts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        managedHosts.filter {
            q.isEmpty() || it.hostName.lowercase().contains(q) || it.hostLalaId.lowercase().contains(q) || it.hostUid.lowercase().contains(q)
        }
    }
    val filteredAgents = remember(subAgencies, searchQuery) {
        val q = searchQuery.trim().lowercase()
        subAgencies.filter {
            q.isEmpty() || it.agencyName.lowercase().contains(q) || (it.agencyIdCode ?: "").lowercase().contains(q) || it.inviteCode.lowercase().contains(q)
        }
    }

    val scrollH = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .navigationBarsPadding()
    ) {
        // Clean White Top Bar with Host | Agent tabs
        Surface(color = Color.White, shadowElevation = 1.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(54.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("member_dir_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = AcInkDark)
                }
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.Center
                ) {
                    listOf("Host (${managedHosts.size})", "Agent (${subAgencies.size})").forEachIndexed { idx, label ->
                        val active = selectedTab == idx
                        Column(
                            modifier = Modifier
                                .clickable { selectedTab = idx }
                                .padding(horizontal = 18.dp, vertical = 6.dp)
                                .testTag("member_dir_tab_$idx"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = label,
                                color = if (active) AcInkDark else AcInkMuted,
                                fontSize = 15.5.sp,
                                fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium
                            )
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(if (active) AcPurplePrimary else Color.Transparent)
                            )
                        }
                    }
                }
                Spacer(Modifier.width(42.dp))
            }
        }

        // Search & Date Filter Row (Screenshots 20-24)
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Please enter ID or nickname", color = AcInkMuted, fontSize = 13.5.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AcInkMuted) },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFFF5F5FA),
                    unfocusedContainerColor = Color(0xFFF5F5FA),
                    focusedBorderColor = AcPurplePrimary,
                    unfocusedBorderColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth().testTag("member_dir_search")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFFE7E4F0)),
                    color = Color.White,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showDateDialog = true }
                        .testTag("member_dir_date_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = AcInkDark, modifier = Modifier.size(16.dp))
                            Text(selectedPreset.label, color = AcInkDark, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text("${acFmtDate(windowStart)} - ${acFmtDate(windowEnd)}", color = AcInkMuted, fontSize = 11.5.sp)
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = AcInkDark)
                    }
                }
            }
        }

        // Swipe Hint Bar
        if (showSwipeHint) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AcPinkNoticeBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.width(18.dp))
                Text("←  Swipe left to check more  →", color = AcPinkNoticeText, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Dismiss",
                    tint = AcPinkNoticeText,
                    modifier = Modifier.size(16.dp).clickable { showSwipeHint = false }
                )
            }
        }

        // Horizontally Scrollable Table
        if (selectedTab == 0) {
            // HOST DIRECTORY TABLE (Screenshots 20, 21, 22)
            Column(modifier = Modifier.fillMaxSize().horizontalScroll(scrollH)) {
                // Header Row
                Row(
                    modifier = Modifier
                        .background(Color(0xFFF8F8FC))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TableHeaderCell("#", 34.dp)
                    TableHeaderCell("Nickname / ID", 156.dp)
                    TableHeaderCell("Income (Gems)", 100.dp)
                    TableHeaderCell("My Commission", 104.dp)
                    TableHeaderCell("Work Hours", 88.dp)
                    TableHeaderCell("Host Type", 94.dp)
                    TableHeaderCell("Level", 72.dp)
                    TableHeaderCell("Join Date", 98.dp)
                    TableHeaderCell("Remove", 72.dp)
                }
                HorizontalDivider(color = Color(0xFFEEEBF6))

                if (filteredHosts.isEmpty()) {
                    Box(modifier = Modifier.width(814.dp).padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        Text("No hosts joined yet. Share your Agency Code (${agency.ownerLalaId ?: agency.agencyIdCode ?: agency.inviteCode}) so hosts can join in My Agency.", color = AcInkMuted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp))
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(filteredHosts, key = { _, h -> h.hostUid }) { index, host ->
                            val hostPeriodComms = hostCommissions.filter {
                                it.hostUid == host.hostUid &&
                                    (it.createdAt?.toDate()?.time ?: Long.MAX_VALUE) in windowStart..windowEnd
                            }
                            val periodIncome = hostPeriodComms.sumOf { (it.giftCoinsSpent.toLong() * 70L) / 100L }
                                .takeIf { it > 0L } ?: host.totalPointsEarned.toLong()
                            val myCommission = hostPeriodComms.sumOf { it.commissionPoints.toLong() }
                                .takeIf { it > 0L } ?: AgencyCenterEngine.calculateAgencyCommissionFromGift(
                                totalGiftCoins = (host.totalPointsEarned.toLong() * 100L) / 70L,
                                agencyRatePercent = agency.commissionRate
                            ).agencyCommissionAmount
                            val hostType = if (host.totalPointsEarned >= 500_000) "Golden Host" else if (host.verified) "Verified Host" else "Regular Host"
                            val hostLevel = "Lv.${(host.totalPointsEarned / 100_000).coerceIn(1, 20)}"

                            Row(
                                modifier = Modifier
                                    .clickable { detailHost = host }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("host_row_${host.hostUid}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.width(34.dp), contentAlignment = Alignment.Center) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (index < 3) AcPurplePrimary else Color(0xFFEDE8FA),
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${index + 1}",
                                                color = if (index < 3) Color.White else AcPurpleDeep,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                                Row(modifier = Modifier.width(156.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AcAvatar(uri = avatarByUid[host.hostUid], name = host.hostName, size = 38.dp)
                                    Column {
                                        Text(host.hostName.ifBlank { "Host" }, fontWeight = FontWeight.Bold, color = AcInkDark, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "ID:${host.hostLalaId.ifBlank { host.hostUid.take(8) }}",
                                            color = AcInkMuted,
                                            fontSize = 11.sp,
                                            modifier = Modifier.clickable {
                                                clipboard.setText(AnnotatedString(host.hostLalaId.ifBlank { host.hostUid }))
                                                onNotify("Host ID copied")
                                            }
                                        )
                                    }
                                }
                                Text(
                                    text = acFmt(periodIncome),
                                    color = AcPurpleDeep,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(100.dp)
                                )
                                Text(
                                    text = acFmt(myCommission),
                                    color = AcGemPink,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.width(104.dp)
                                )
                                Text("${host.workingHours}h", color = AcInkDark, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.width(88.dp))
                                Text(hostType, color = AcInkDark, fontSize = 11.5.sp, textAlign = TextAlign.Center, modifier = Modifier.width(94.dp))
                                Text(hostLevel, color = AcCoinGold, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.width(72.dp))
                                Text(acFmtDate(host.createdAt?.toDate()?.time ?: 0L), color = AcInkMuted, fontSize = 11.5.sp, textAlign = TextAlign.Center, modifier = Modifier.width(98.dp))
                                Box(modifier = Modifier.width(72.dp), contentAlignment = Alignment.Center) {
                                    IconButton(
                                        onClick = { removeTargetHost = host },
                                        modifier = Modifier.size(34.dp).testTag("remove_host_${host.hostUid}")
                                    ) {
                                        Icon(Icons.Rounded.PersonRemove, contentDescription = "Remove Host", tint = AcPinkNoticeText, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            HorizontalDivider(color = Color(0xFFF3F1F8))
                        }
                    }
                }
            }
        } else {
            // AGENT DIRECTORY TABLE (Screenshots 23 & 24) + Quick Give Sub-Agency / Share Link CTA
            Surface(
                color = Color(0xFFF4EEFF),
                border = BorderStroke(1.dp, AcPurplePrimary.copy(alpha = 0.25f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Give Sub-Agency via Link / Code", color = AcInkDark, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        Text("Share your unique Agent link or register a Sub-Agent with Inbox verification code.", color = AcInkMuted, fontSize = 11.sp, lineHeight = 14.5.sp)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onOpenInviteSubAgent,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AcPurplePrimary),
                        modifier = Modifier.testTag("agent_dir_share_link_btn")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share / Add", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                    }
                }
            }

            Column(modifier = Modifier.fillMaxSize().horizontalScroll(scrollH)) {
                Row(
                    modifier = Modifier
                        .background(Color(0xFFF8F8FC))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TableHeaderCell("#", 34.dp)
                    TableHeaderCell("Agent / ID", 156.dp)
                    TableHeaderCell("Income", 104.dp)
                    TableHeaderCell("My Commission", 106.dp)
                    TableHeaderCell("Rate", 66.dp)
                    TableHeaderCell("Host Count", 88.dp)
                    TableHeaderCell("Agent Count", 90.dp)
                    TableHeaderCell("Join Date", 98.dp)
                }
                HorizontalDivider(color = Color(0xFFEEEBF6))

                if (filteredAgents.isEmpty()) {
                    Box(modifier = Modifier.width(734.dp).padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        Text("No sub-agents yet. Tap Share / Add above to send your Agent link and add Sub-Agents.", color = AcInkMuted, fontSize = 13.5.sp)
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(filteredAgents, key = { _, sub -> sub.agentUid }) { index, sub ->
                            val overrideFromSub = agentLedger
                                .filter { it.childAgencyUid == sub.agentUid }
                                .sumOf { it.commissionCoins.toLong() }
                            Row(
                                modifier = Modifier
                                    .clickable { detailAgent = sub }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("agent_row_${sub.agentUid}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.width(34.dp), contentAlignment = Alignment.Center) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (index < 3) Color(0xFFFF8F52) else Color(0xFFFFEFE6),
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${index + 1}",
                                                color = if (index < 3) Color.White else Color(0xFFB45309),
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                                Row(modifier = Modifier.width(156.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AcAvatar(uri = avatarByUid[sub.agentUid], name = sub.agencyName, size = 38.dp)
                                    Column {
                                        Text(sub.agencyName, fontWeight = FontWeight.Bold, color = AcInkDark, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("ID:${sub.ownerLalaId ?: sub.agencyIdCode ?: sub.inviteCode}", color = AcInkMuted, fontSize = 11.sp)
                                    }
                                }
                                Text(acFmt(sub.accumulatedEarnings), color = AcPurpleDeep, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.width(104.dp))
                                Text(acFmt(overrideFromSub), color = AcGemPink, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.width(106.dp))
                                Text("${sub.commissionRate}%", color = AcCoinGold, fontWeight = FontWeight.Bold, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.width(66.dp))
                                Text("${sub.hostCount}", color = AcInkDark, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.width(88.dp))
                                Text("${sub.subAgencyCount}", color = AcInkDark, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.width(90.dp))
                                Text(acFmtDate(sub.createdAt?.toDate()?.time ?: 0L), color = AcInkMuted, fontSize = 11.5.sp, textAlign = TextAlign.Center, modifier = Modifier.width(98.dp))
                            }
                            HorizontalDivider(color = Color(0xFFF3F1F8))
                        }
                    }
                }
            }
        }
    }

    if (showDateDialog) {
        AgencyDateRangePickerDialog(
            currentPreset = selectedPreset,
            customStartMillis = customStart,
            customEndMillis = customEnd,
            onSelect = { preset, s, e ->
                selectedPreset = preset
                customStart = s
                customEnd = e
                showDateDialog = false
            },
            onDismiss = { showDateDialog = false }
        )
    }

    // Host Detail Profile Modal
    detailHost?.let { host ->
        val violations = hostViolations.filter { it.hostUid == host.hostUid }
        HostDetailProfileModal(
            host = host,
            avatarUri = avatarByUid[host.hostUid],
            agencyCommissionRate = agency.commissionRate,
            violations = violations,
            onRemove = {
                detailHost = null
                removeTargetHost = host
            },
            onDismiss = { detailHost = null }
        )
    }

    // Agent Detail Profile Modal (shows recruited sub-agents & hosts)
    detailAgent?.let { sub ->
        val recruitedHosts = allHostsForHierarchy.filter { it.agencyUid == sub.agentUid }
        val recruitedSubAgents = allApprovedAgents.filter { it.parentAgentUid == sub.agentUid }
        AgentDetailProfileModal(
            agent = sub,
            avatarUri = avatarByUid[sub.agentUid],
            recruitedHosts = recruitedHosts,
            recruitedSubAgents = recruitedSubAgents,
            onDismiss = { detailAgent = null }
        )
    }

    // Soft Remove Host Confirmation (Preserves all historical earnings & commission records)
    removeTargetHost?.let { host ->
        AlertDialog(
            onDismissRequest = { removeTargetHost = null },
            title = { Text("Remove ${host.hostName}?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Removing this host unlinks them from ${agency.agencyName}. All historical gift earnings, commission records, and payout logs remain permanently preserved."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveHost(host, "Removed by agency owner")
                        removeTargetHost = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AcPinkNoticeText)
                ) { Text("Remove Host") }
            },
            dismissButton = {
                TextButton(onClick = { removeTargetHost = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TableHeaderCell(text: String, width: androidx.compose.ui.unit.Dp) {
    Text(
        text = text,
        color = AcInkMuted,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = Modifier.width(width)
    )
}

@Composable
fun HostDetailProfileModal(
    host: HostRecord,
    avatarUri: String?,
    agencyCommissionRate: Int,
    violations: List<HostViolationRecord>,
    onRemove: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val estimatedAgencyEarned = remember(host.totalPointsEarned, agencyCommissionRate) {
        (host.totalPointsEarned.toLong() * agencyCommissionRate.coerceIn(0, 20).toLong()) / 100L
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(22.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AcAvatar(uri = avatarUri, name = host.hostName, size = 48.dp)
                        Column {
                            Text(host.hostName.ifBlank { "Host" }, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = AcInkDark)
                            Text("ID: ${host.hostLalaId.ifBlank { host.hostUid.take(8) }} • ${host.status.uppercase()}", color = AcInkMuted, fontSize = 12.sp)
                        }
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailMetricCard("Total Income", "${acFmt(host.totalPointsEarned)} gems", Modifier.weight(1f))
                    DetailMetricCard("Agency Comm", "${acFmt(estimatedAgencyEarned)} gems", Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailMetricCard("Work Hours", "${host.workingHours} hrs", Modifier.weight(1f))
                    DetailMetricCard("Live Sessions", "${host.liveSessions}", Modifier.weight(1f))
                }
                DetailMetricCard("Joined Date", acFmtLongDate(host.createdAt?.toDate()?.time ?: 0L), Modifier.fillMaxWidth())

                if (violations.isNotEmpty()) {
                    Surface(shape = RoundedCornerShape(12.dp), color = AcPinkNoticeBg, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Violation History (${violations.size})", color = AcPinkNoticeText, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                            violations.take(2).forEach { v ->
                                Text("• [${v.severity.uppercase()}] ${v.reason.ifBlank { v.penaltySummary }}", color = AcPinkNoticeText, fontSize = 11.5.sp)
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (onRemove != null) {
                        TextButton(onClick = onRemove) { Text("Remove Host", color = AcPinkNoticeText, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(8.dp))
                    }
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AcPurplePrimary)
                    ) { Text("Close") }
                }
            }
        }
    }
}

@Composable
fun AgentDetailProfileModal(
    agent: AgentProfile,
    avatarUri: String?,
    recruitedHosts: List<HostRecord>,
    recruitedSubAgents: List<AgentProfile>,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(22.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AcAvatar(uri = avatarUri, name = agent.agencyName, size = 48.dp)
                        Column {
                            Text(agent.agencyName, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = AcInkDark)
                            Text("ID: ${agent.agencyIdCode ?: agent.inviteCode} • ${agent.commissionRate}%", color = AcInkMuted, fontSize = 12.sp)
                        }
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailMetricCard("Total Income", acFmt(agent.accumulatedEarnings), Modifier.weight(1f))
                    DetailMetricCard("Recruited Hosts", "${maxOf(agent.hostCount, recruitedHosts.size)}", Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailMetricCard("Sub-Agents", "${maxOf(agent.subAgencyCount, recruitedSubAgents.size)}", Modifier.weight(1f))
                    DetailMetricCard("Join Date", acFmtDate(agent.createdAt?.toDate()?.time ?: 0L), Modifier.weight(1f))
                }

                if (recruitedHosts.isNotEmpty()) {
                    Text("Recruited Hosts", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AcInkDark)
                    recruitedHosts.take(4).forEach { h ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("• ${h.hostName}", color = AcInkDark, fontSize = 12.sp)
                            Text("${acFmt(h.totalPointsEarned)} gems", color = AcPurpleDeep, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (recruitedSubAgents.isNotEmpty()) {
                    Text("Recruited Sub-Agents", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AcInkDark)
                    recruitedSubAgents.take(4).forEach { sa ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("• ${sa.agencyName}", color = AcInkDark, fontSize = 12.sp)
                            Text("${sa.commissionRate}%", color = AcCoinGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AcPurplePrimary)
                ) { Text("Close") }
            }
        }
    }
}

@Composable
private fun DetailMetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFF7F6FC), modifier = modifier) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, color = AcInkMuted, fontSize = 11.sp)
            Text(value, color = AcInkDark, fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
        }
    }
}

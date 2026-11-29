package com.example.ui.agent

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.data.agent.*
import kotlin.math.max

/**
 * Full Poppo-Style Agent & Sub-Agency Dashboard matching all 6 user reference screenshots:
 * - Pastel lavender/sky gradient header with dynamic Agency Name + Tier badge + 20% Max circular arc gauge
 * - 3 pill tabs: Make Money | Manage | Data (Overview / Host analysis / Income analysis)
 * - Wired 100% to live Firestore data (AgentWallet, Sub-Agencies, Managed Hosts, Commission Ledger, 2-Stage Removal & Transfer Workflows)
 */
@Composable
fun AgentDashboardScreen(
    initialSection: String,
    currentUid: String,
    isCeo: Boolean,
    agentProfile: AgentProfile?,
    agentWallet: AgentWallet?,
    subAgencies: List<AgentProfile>,
    allApprovedAgents: List<AgentProfile>,
    publicProfiles: List<PublicProfile>,
    managedHosts: List<HostRecord>,
    hostApplications: List<HostApplication>,
    commissionLedger: List<AgentCommissionLedgerEntry>,
    agentWithdrawals: List<AgentWithdrawalRequest>,
    agencyRemovals: List<AgencyRemovalRequest>,
    hostRemovals: List<HostRemovalRequest>,
    agencyTransfers: List<AgencyTransferRequest>,
    analytics: AgentAnalyticsSummary,
    selectedTimeframe: AgentTimeframeFilter,
    onSelectTimeframe: (AgentTimeframeFilter) -> Unit,
    onApplyAsAgent: (String, String) -> Unit,
    onCreateSubAgency: (String, String, String, String, String, Int) -> Unit,
    onToggleSubAgency: (AgentProfile, Boolean) -> Unit,
    onRequestAgencyTransfer: (AgentProfile, String?, String?, String) -> Unit,
    onRequestAgencyRemovalToCeo: (AgentProfile, String) -> Unit,
    onAgentReviewAgencyRemoval: (AgencyRemovalRequest, Boolean, String) -> Unit,
    onAgentReviewHostRemoval: (HostRemovalRequest, Boolean, String) -> Unit,
    onSubmitHostTransfer: (HostRecord, AgentProfile, String) -> Unit,
    onAddHost: (String, String) -> Unit,
    onUpdateHostApp: (HostApplication, String) -> Unit,
    onSubmitAgentWithdrawal: (Long, String, String) -> Unit,
    onOpenCoinsTrading: () -> Unit,
    onOpenAgentRanking: () -> Unit,
    onOpenHelpCenter: () -> Unit,
    onOpenRewards: () -> Unit,
    onOpenCeoAgentPanel: () -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit,
    // V2 Intelligence, Notifications, Team & Dispute Support
    rankConfig: AgentRankConfig = AgentRankConfig(),
    monthlyTarget: AgencyMonthlyTarget? = null,
    teamMembers: List<AgentTeamMember> = emptyList(),
    smartNotifications: List<AgentNotification> = emptyList(),
    supportTickets: List<AgentSupportTicket> = emptyList(),
    activeTicketReplies: List<AgentSupportReply> = emptyList(),
    onMarkNotificationRead: (String) -> Unit = {},
    onMarkAllNotificationsRead: () -> Unit = {},
    onSelectSupportTicket: (String) -> Unit = {},
    onCreateSupportTicket: (String, String, String, String, String) -> Unit = { _, _, _, _, _ -> },
    onReplySupportTicket: (AgentSupportTicket, String) -> Unit = { _, _ -> },
    commissionUiState: com.example.viewmodel.CommissionUiState? = null,
    onDirectSendCoins: ((receiverUid: String, receiverName: String, coins: Long) -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val clipboard = LocalClipboardManager.current

    var activeTab by remember(initialSection) {
        mutableStateOf(
            when (initialSection) {
                "Manage", "AddHost", "Invite" -> "Manage"
                "Data" -> "Data"
                else -> "Make Money"
            }
        )
    }
    var dataSubTab by remember { mutableIntStateOf(0) } // 0 = Overview, 1 = Host analysis, 2 = Income analysis
    var selectedHostGrade by remember { mutableStateOf("S") }

    var showCreateSubAgency by remember { mutableStateOf(initialSection == "Invite") }
    var showManageSubAgencies by remember { mutableStateOf(false) }
    var showManageHosts by remember { mutableStateOf(initialSection == "AddHost") }
    var showRequestsQueue by remember { mutableStateOf(false) }
    var showWalletDialog by remember { mutableStateOf(false) }
    // V2 Modal States
    var showNetworkTree by remember { mutableStateOf(false) }
    var showSimulator by remember { mutableStateOf(false) }
    var showFinancialReport by remember { mutableStateOf(false) }
    var showHostRecruitment by remember { mutableStateOf(false) }
    var showTeamOverview by remember { mutableStateOf(false) }
    var showSmartNotifications by remember { mutableStateOf(false) }
    var showSupportDisputes by remember { mutableStateOf(false) }

    var incentiveInfoModal by remember { mutableStateOf<Pair<String, String>?>(null) }
    var promoGuideModal by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showApplyAgencyName by remember { mutableStateOf("") }
    var showApplyCountry by remember { mutableStateOf("Pakistan") }

    val pendingActionCount = remember(agencyRemovals, hostRemovals, currentUid) {
        agencyRemovals.count { it.status == "pending_agent" && it.currentAgentUid == currentUid } +
            hostRemovals.count { it.status == "pending_agent" && it.agentUid == currentUid }
    }
    val unreadSmartNotifCount = remember(smartNotifications) { smartNotifications.count { !it.read } }

    val targetProgress = remember(monthlyTarget, commissionLedger, managedHosts, agentProfile, agentWallet) {
        val now = System.currentTimeMillis()
        val monthlyFromLedger = commissionLedger
            .filter { (now - (it.createdAt?.toDate()?.time ?: it.createdAtMillis)) <= 30L * 86_400_000L }
            .sumOf { it.grossCoins.toLong() }
        val todayFromLedger = commissionLedger
            .filter { (now - (it.createdAt?.toDate()?.time ?: it.createdAtMillis)) <= 86_400_000L }
            .sumOf { it.grossCoins.toLong() }
        val monthlyGifting = maxOf(monthlyFromLedger, agentProfile?.accumulatedEarnings?.toLong() ?: 0L, agentWallet?.totalEarnedCoins ?: 0L)
        val todayGifting = maxOf(todayFromLedger, agentProfile?.earnedToday?.toLong() ?: 0L, agentWallet?.todayEarnedCoins ?: 0L)
        AgentV2IntelligenceEngine.computeTargetProgress(
            target = monthlyTarget,
            monthlyGiftingCoins = monthlyGifting,
            todayGiftingCoins = todayGifting,
            managedHosts = managedHosts,
            newHostsThisMonth = managedHosts.count { it.status == "active" },
            nowMillis = now
        )
    }
    val healthScore = remember(agentProfile, managedHosts, targetProgress) {
        agentProfile?.let { ag ->
            AgentV2IntelligenceEngine.computeAgencyHealthScore(
                agent = ag,
                managedHosts = managedHosts,
                targetProgress = targetProgress,
                openFraudAlertsCount = 0,
                newHostsCount = managedHosts.count { it.status == "active" }
            )
        }
    }
    val rankEvaluation = remember(agentProfile, subAgencies, managedHosts, targetProgress, rankConfig) {
        agentProfile?.let { ag ->
            AgentV2IntelligenceEngine.evaluateAgentRank(
                agent = ag,
                subAgencies = subAgencies,
                managedHosts = managedHosts,
                monthlyGiftingCoins = targetProgress.currentAchievementCoins,
                config = rankConfig
            )
        }
    }

    val isActiveAgent = AgentHierarchyAndCommissionEngine.isAgentPrivilegeCurrentlyActive(agentProfile)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AgentBgLight)
    ) {
        // Soft pastel top backdrop matching reference screenshots
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFFF3E4FC),
                            Color(0xFFE7EEFF),
                            AgentBgLight
                        )
                    )
                )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. TOP NAVIGATION BAR (Back + Agent Ranking Trophy + Notifications Bell)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("agent_dash_back")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = AgentInkDark
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (isCeo) {
                            Surface(
                                onClick = onOpenCeoAgentPanel,
                                shape = RoundedCornerShape(999.dp),
                                color = AgentIndigo,
                                modifier = Modifier.testTag("agent_open_ceo_control_btn")
                            ) {
                                Text(
                                    "CEO Control",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenAgentRanking,
                            modifier = Modifier.testTag("agent_header_ranking_btn")
                        ) {
                            Icon(Icons.Default.EmojiEvents, contentDescription = "Agent Ranking", tint = AgentAmber)
                        }
                        BadgedBox(
                            badge = {
                                val totalBadge = unreadSmartNotifCount + pendingActionCount
                                if (totalBadge > 0) {
                                    Badge(containerColor = AgentRose, contentColor = Color.White) {
                                        Text("${totalBadge.coerceAtMost(99)}", fontSize = 9.sp)
                                    }
                                }
                            }
                        ) {
                            IconButton(
                                onClick = { showSmartNotifications = true },
                                modifier = Modifier.testTag("agent_header_notifications_btn")
                            ) {
                                Icon(Icons.Default.NotificationsNone, contentDescription = "Smart Notifications", tint = AgentInkDark)
                            }
                        }
                    }
                }
            }

            // 2. IF USER HAS NO AGENT PROFILE YET -> CLEAN ONBOARDING / CEO ACTIVATION CARD
            if (agentProfile == null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = AgentCardWhite,
                        border = BorderStroke(1.dp, AgentDivider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(listOf(AgentIndigo, AgentPurple))),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = Color.White)
                                }
                                Column {
                                    Text("LALA LIVE Agent Center", color = AgentInkDark, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                                    Text("CEO-Approved Agent & Sub-Agency Network", color = AgentInkMuted, fontSize = 12.sp)
                                }
                            }
                            Text(
                                "Agent accounts and Sub-Agency creation privileges are activated exclusively by the CEO Panel. Apply below to register your agency for CEO approval.",
                                color = AgentInkMuted,
                                fontSize = 13.sp
                            )
                            OutlinedTextField(
                                value = showApplyAgencyName,
                                onValueChange = { showApplyAgencyName = it },
                                label = { Text("Agency Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("apply_agent_agency_name")
                            )
                            OutlinedTextField(
                                value = showApplyCountry,
                                onValueChange = { showApplyCountry = it },
                                label = { Text("Country / Region") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    if (showApplyAgencyName.trim().length >= 2) {
                                        onApplyAsAgent(showApplyAgencyName.trim(), showApplyCountry.trim().ifBlank { "Global" })
                                    }
                                },
                                enabled = showApplyAgencyName.trim().length >= 2,
                                colors = ButtonDefaults.buttonColors(containerColor = AgentIndigo),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("apply_agent_submit_btn")
                            ) {
                                Text("Submit Agency Application to CEO", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            if (isCeo) {
                                OutlinedButton(
                                    onClick = onOpenCeoAgentPanel,
                                    border = BorderStroke(1.dp, AgentIndigo),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Open CEO Agent Management Panel", color = AgentIndigo, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            } else {
                // 3. AGENCY HEADER + S/A/B/C/D TIER BADGE + 20% MAX CIRCULAR GAUGE CARD
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = agentProfile.agencyName,
                                color = AgentInkDark,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 19.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("agent_agency_title")
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                // Tier Badge Pill (S / A / B / C / D)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Brush.horizontalGradient(listOf(AgentPurple, AgentIndigo)))
                                        .padding(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = agentProfile.agentLevel,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp
                                    )
                                }
                                StatusPill(
                                    if (isActiveAgent) "active" else agentProfile.agentPrivilegeStatus
                                )
                                Text(
                                    text = agentProfile.agencyIdCode ?: agentProfile.inviteCode,
                                    color = AgentInkMuted,
                                    fontSize = 11.sp,
                                    modifier = Modifier.clickable {
                                        clipboard.setText(AnnotatedString(agentProfile.inviteCode))
                                        onNotify("Copied agency code: ${agentProfile.inviteCode}")
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        // Circular Commission Gauge Card (matches screenshot's "20% Max" card)
                        CommissionGaugeCard(
                            commissionRate = agentProfile.commissionRate,
                            canCreateSub = agentProfile.canCreateSubAgency && isActiveAgent
                        )
                    }
                }

                // 3b. MONTHLY AGENCY COMMISSION TIER PROGRESS (4% -> 20%) & HOST PERFORMANCE CARD
                if (commissionUiState != null) {
                    item {
                        val myMonthlyPerf = commissionUiState.agencyPerformances.firstOrNull {
                            it.agencyUid == agentProfile.agentUid
                        }
                        val myMonthlyHosts = commissionUiState.hostPerformances.filter {
                            it.agencyUid == agentProfile.agentUid
                        }
                        com.example.ui.enterprise.AgencyMonthlyTierPerformanceCard(
                            agencyName = agentProfile.agencyName,
                            agencyIdCode = agentProfile.agencyIdCode ?: agentProfile.inviteCode,
                            monthKey = commissionUiState.selectedMonthKey,
                            config = commissionUiState.config,
                            performance = myMonthlyPerf,
                            hosts = myMonthlyHosts,
                            onDirectSendCoins = onDirectSendCoins,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                // Suspension / Pending Notice Banner if Agent privilege isn't active
                if (!isActiveAgent) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = AgentAmber.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, AgentAmber.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = "Agent Privilege Status: ${agentProfile.agentPrivilegeStatus.uppercase()}. Sub-agency creation and override commissions activate once CEO enables your Agent account.",
                                color = AgentInkDark,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // 4. SEGMENTED PILL TABS: Make Money | Manage | Data
                item {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFFECEEF6),
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .wrapContentWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf("Make Money", "Manage", "Data").forEach { tab ->
                                val selected = activeTab == tab
                                Surface(
                                    onClick = { activeTab = tab },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) AgentCardWhite else Color.Transparent,
                                    shadowElevation = if (selected) 2.dp else 0.dp,
                                    modifier = Modifier.testTag("agent_tab_${tab.lowercase().replace(" ", "_")}")
                                ) {
                                    Text(
                                        text = tab,
                                        color = if (selected) AgentInkDark else AgentInkMuted,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 13.5.sp,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. TAB CONTENT
                when (activeTab) {
                    "Make Money" -> {
                        // Earned Today + Agent Wallet Points + Withdraw + Accumulated Earnings
                        item {
                            val todayCoins = agentWallet?.todayEarnedCoins ?: agentProfile.earnedToday.toLong()
                            val availableCoins = agentWallet?.availableCoins ?: 0L
                            val accumulated = max(agentWallet?.totalEarnedCoins ?: 0L, agentProfile.accumulatedEarnings.toLong())

                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = AgentCardWhite,
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("Earned Today", color = AgentInkMuted, fontSize = 12.5.sp)
                                                Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = AgentPink, modifier = Modifier.size(15.dp))
                                            }
                                            Text(
                                                text = formatNum(todayCoins),
                                                color = AgentInkDark,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 23.sp,
                                                modifier = Modifier.testTag("agent_earned_today_value")
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(40.dp)
                                                .background(AgentDivider)
                                        )
                                        Column(
                                            modifier = Modifier
                                                .weight(1.1f)
                                                .padding(start = 14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text("Points", color = AgentInkMuted, fontSize = 12.5.sp)
                                                Surface(
                                                    onClick = { showWalletDialog = true },
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = AgentIndigo,
                                                    modifier = Modifier.testTag("agent_withdraw_pill_btn")
                                                ) {
                                                    Text(
                                                        "Withdraw",
                                                        color = Color.White,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 10.5.sp,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = formatNum(availableCoins),
                                                color = AgentInkDark,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 23.sp,
                                                modifier = Modifier.testTag("agent_available_coins_value")
                                            )
                                        }
                                    }
                                    Surface(
                                        onClick = { showWalletDialog = true },
                                        color = AgentSoftLavender,
                                        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                "Accumulated Earnings: ${formatNum(accumulated)}",
                                                color = AgentInkDark,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 12.5.sp
                                            )
                                            Text(
                                                "Ledger ›",
                                                color = AgentIndigo,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Monthly Agent Invitation Ranking Banner (matches screenshot banner)
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color(0xFF4764E6), Color(0xFF7B6EF6), Color(0xFF9F7BF9))
                                        )
                                    )
                                    .clickable { onOpenAgentRanking() }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            "Monthly Agent Invitation Ranking",
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 15.sp
                                        )
                                        Text(
                                            "Global Agencies • Earn up to ${agentProfile.commissionRate}% Commission Override",
                                            color = Color.White.copy(alpha = 0.88f),
                                            fontSize = 11.5.sp
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.2f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = Color(0xFFFFD66B), modifier = Modifier.size(26.dp))
                                    }
                                }
                            }
                        }

                        // Earning Tools Card (matches screenshot 2-row icon grid + Sub-Agency tools)
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = AgentCardWhite,
                                shadowElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Text("Earning Tools", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        ToolIconTile(
                                            icon = Icons.Default.PersonAdd,
                                            label = "Add Host",
                                            tint = AgentPink,
                                            bg = Color(0xFFFFEFF5),
                                            testTag = "tool_add_host",
                                            onClick = { showManageHosts = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.GroupAdd,
                                            label = "Invite Agent",
                                            tint = Color(0xFF2E90FA),
                                            bg = Color(0xFFEFF8FF),
                                            testTag = "tool_invite_agent",
                                            onClick = { showCreateSubAgency = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.Stars,
                                            label = "Coins Trading",
                                            tint = Color(0xFFFF692E),
                                            bg = Color(0xFFFFF4ED),
                                            testTag = "tool_coins_trading",
                                            onClick = onOpenCoinsTrading,
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.SupportAgent,
                                            label = "Disputes",
                                            tint = AgentAmber,
                                            bg = Color(0xFFFFFAEB),
                                            testTag = "tool_support",
                                            onClick = { showSupportDisputes = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        ToolIconTile(
                                            icon = Icons.Default.EmojiEvents,
                                            label = "Ranking",
                                            tint = AgentPurple,
                                            bg = Color(0xFFF4F3FF),
                                            testTag = "tool_ranking",
                                            onClick = onOpenAgentRanking,
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.CardGiftcard,
                                            label = "Reward",
                                            tint = AgentPink,
                                            bg = Color(0xFFFDF2FA),
                                            testTag = "tool_reward",
                                            onClick = onOpenRewards,
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.AccountTree,
                                            label = "Sub-Agencies",
                                            tint = AgentIndigo,
                                            bg = AgentSoftLavender,
                                            testTag = "tool_sub_agencies",
                                            onClick = { showManageSubAgencies = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.SwapHoriz,
                                            label = "Requests",
                                            tint = AgentEmerald,
                                            bg = Color(0xFFECFDF3),
                                            testTag = "tool_requests",
                                            onClick = { showRequestsQueue = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        // V2 Compact Monthly Target + Rank + Agency Health Intelligence Card
                        if (healthScore != null && rankEvaluation != null) {
                            item {
                                AgentTargetHealthRankCard(
                                    agentProfile = agentProfile,
                                    targetProgress = targetProgress,
                                    rankEval = rankEvaluation,
                                    healthScore = healthScore,
                                    onOpenNetworkTree = { showNetworkTree = true },
                                    onOpenSimulator = { showSimulator = true },
                                    onOpenFinancialReport = { showFinancialReport = true }
                                )
                            }
                        }

                        // Earn Money - Learn Promotion Section (matches screenshot bottom cards)
                        item {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "Earn Money - Learn Promotion",
                                    color = AgentInkDark,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp
                                )
                                PromoGuideCard(
                                    title = "Sub-Agency Commission Difference Guide",
                                    subtitle = "Earn Parent % − Child % automatically on every verified sub-agency gift.",
                                    badge = "Original",
                                    metricLeft = "Up to ${agentProfile.commissionRate}%",
                                    metricRight = "${subAgencies.size} Sub-Agencies",
                                    accent = AgentPurple,
                                    onClick = {
                                        promoGuideModal = "Commission Difference Formula" to
                                            "Your Agent override rate is calculated dynamically as max(0, Your Rate - Sub-Agency Rate).\n\n" +
                                            "Example at ${agentProfile.commissionRate}%:\n" +
                                            "• Sub-agency at 4% → You earn ${AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(agentProfile.commissionRate, 4)}%\n" +
                                            "• Sub-agency at 8% → You earn ${AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(agentProfile.commissionRate, 8)}%\n" +
                                            "• Sub-agency at 12% → You earn ${AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(agentProfile.commissionRate, 12)}%\n\n" +
                                            "Credits land automatically in your separate Agent Earnings Wallet with anti-duplicate ledger tracking."
                                    }
                                )
                                PromoGuideCard(
                                    title = "Invite Active Hosts & Share Agency Code",
                                    subtitle = "Share your code (${agentProfile.inviteCode}) to recruit verified hosts and grow daily earnings.",
                                    badge = "Official",
                                    metricLeft = "${managedHosts.size} Hosts",
                                    metricRight = "Copy Code",
                                    accent = AgentIndigo,
                                    onClick = {
                                        clipboard.setText(AnnotatedString(agentProfile.inviteCode))
                                        onNotify("Copied Agency Invite Code: ${agentProfile.inviteCode}")
                                    }
                                )
                            }
                        }
                    }

                    "Manage" -> {
                        // 1. Host Incentive Tools Card (matches screenshot 3)
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = AgentCardWhite,
                                border = BorderStroke(1.dp, Color(0xFFFEE4C3)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text("Host Incentive Tools", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    incentiveInfoModal = "Super Funds Management" to
                                                        "Available Agent Wallet Pool: ${formatNum(agentWallet?.availableCoins ?: 0L)} coins.\nUse Super Funds to sponsor active hosts and track payouts in your Agent Wallet Ledger."
                                                }
                                        ) {
                                            Text(
                                                formatNum(agentWallet?.availableCoins ?: 0L),
                                                color = AgentAmber,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 15.sp,
                                                maxLines = 1
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text("Super Funds\nManagement", color = AgentInkDark, fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 14.sp)
                                        }
                                        HotToolTile(
                                            icon = Icons.Default.Paid,
                                            label = "Super Salary",
                                            tint = AgentAmber,
                                            bg = Color(0xFFFFFAEB),
                                            onClick = {
                                                val salaried = managedHosts.count { it.monthlySalaryCoins > 0 }
                                                incentiveInfoModal = "Super Salary Hosts" to
                                                    "Salaried Hosts in your agency: $salaried / ${managedHosts.size}.\nBase salary configurations are approved by CEO & tracked inside Host Management."
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                        HotToolTile(
                                            icon = Icons.Default.EmojiEvents,
                                            label = "Super Rank",
                                            tint = Color(0xFFEAAA08),
                                            bg = Color(0xFFFEFBE8),
                                            onClick = onOpenAgentRanking,
                                            modifier = Modifier.weight(1f)
                                        )
                                        HotToolTile(
                                            icon = Icons.Default.Celebration,
                                            label = "Super Party",
                                            tint = AgentPurple,
                                            bg = Color(0xFFF4F3FF),
                                            onClick = {
                                                incentiveInfoModal = "Super Party Incentives" to
                                                    "Encourage your ${managedHosts.size} managed hosts to host 6–16 seat voice & video parties to maximize gift volume and agency commission."
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        // 2. Host Management Card (matches screenshot 3: My Host count, Base Salary Host, Host Application, Add Host, Host Group)
                        item {
                            val baseSalaryCount = managedHosts.count { it.monthlySalaryCoins > 0 }
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = AgentCardWhite,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Text("Host Management", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                        NumberStatTile(
                                            number = "${max(managedHosts.size, agentProfile.hostCount)}",
                                            label = "My Host",
                                            color = AgentPink,
                                            testTag = "manage_my_host_tile",
                                            onClick = { showManageHosts = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        NumberStatTile(
                                            number = "$baseSalaryCount",
                                            label = "Base Salary\nHost",
                                            color = AgentPink,
                                            testTag = "manage_base_salary_tile",
                                            onClick = { showManageHosts = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.AssignmentInd,
                                            label = "Host\nApplication",
                                            tint = AgentPink,
                                            bg = Color(0xFFFFEFF5),
                                            testTag = "manage_host_app_tile",
                                            onClick = { showManageHosts = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.PersonAdd,
                                            label = "Add Host",
                                            tint = AgentPink,
                                            bg = Color(0xFFFFEFF5),
                                            testTag = "manage_add_host_tile",
                                            onClick = { showManageHosts = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                        ToolIconTile(
                                            icon = Icons.Default.Groups,
                                            label = "Host Group",
                                            tint = AgentPink,
                                            bg = Color(0xFFFFEFF5),
                                            testTag = "manage_host_group_tile",
                                            onClick = { showManageHosts = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.ExitToApp,
                                            label = "Host\nRemovals",
                                            tint = AgentRose,
                                            bg = Color(0xFFFEF3F2),
                                            testTag = "manage_host_removals_tile",
                                            onClick = { showRequestsQueue = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.weight(2f))
                                    }
                                }
                            }
                        }

                        // 3. Invite Agent / Sub-Agencies Card (matches screenshot 3: My Agency count + Invite Agent + Removal/Transfer)
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = AgentCardWhite,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Invite Agent", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (agentProfile.canCreateSubAgency && isActiveAgent) AgentEmerald.copy(alpha = 0.14f) else AgentBgLight
                                        ) {
                                            Text(
                                                if (agentProfile.canCreateSubAgency && isActiveAgent) "Sub-Agency Creation ON" else "CEO Permission Locked",
                                                color = if (agentProfile.canCreateSubAgency && isActiveAgent) AgentEmerald else AgentInkMuted,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                        NumberStatTile(
                                            number = "${subAgencies.size}",
                                            label = "My Agency",
                                            color = Color(0xFF2E90FA),
                                            testTag = "manage_my_agency_tile",
                                            onClick = { showManageSubAgencies = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.PersonAddAlt1,
                                            label = "Invite Agent",
                                            tint = Color(0xFF2E90FA),
                                            bg = Color(0xFFEFF8FF),
                                            testTag = "manage_invite_agent_tile",
                                            onClick = { showCreateSubAgency = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.SwapHoriz,
                                            label = "Transfers",
                                            tint = AgentIndigo,
                                            bg = AgentSoftLavender,
                                            testTag = "manage_transfers_tile",
                                            onClick = { showManageSubAgencies = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.Rule,
                                            label = "Removal\nQueue ($pendingActionCount)",
                                            tint = AgentRose,
                                            bg = Color(0xFFFEF3F2),
                                            testTag = "manage_removal_queue_tile",
                                            onClick = { showRequestsQueue = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        // 4. Platform Rewards Card (matches screenshot 3)
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = AgentCardWhite,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Text("Platform Rewards", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                        ToolIconTile(
                                            icon = Icons.Default.EmojiEvents,
                                            label = "Ranking",
                                            tint = AgentPurple,
                                            bg = Color(0xFFF4F3FF),
                                            testTag = "manage_platform_ranking",
                                            onClick = onOpenAgentRanking,
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.CardGiftcard,
                                            label = "Reward",
                                            tint = AgentPurple,
                                            bg = Color(0xFFF4F3FF),
                                            testTag = "manage_platform_reward",
                                            onClick = onOpenRewards,
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.Campaign,
                                            label = "Activity\nCenter",
                                            tint = AgentPurple,
                                            bg = Color(0xFFF4F3FF),
                                            testTag = "manage_activity_center",
                                            onClick = { showWalletDialog = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        // 5. V2 Agency Network, Recruitment, Team & Disputes Suite
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = AgentCardWhite,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Text("Network & Growth Tools", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                                        ToolIconTile(
                                            icon = Icons.Default.AccountTree,
                                            label = "Network\nTree",
                                            tint = AgentIndigo,
                                            bg = AgentSoftLavender,
                                            testTag = "manage_network_tree_tile",
                                            onClick = { showNetworkTree = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.Link,
                                            label = "Host\nRecruit",
                                            tint = AgentPink,
                                            bg = Color(0xFFFFEFF5),
                                            testTag = "manage_host_recruit_tile",
                                            onClick = { showHostRecruitment = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.Badge,
                                            label = "Staff\nTeam (${teamMembers.size})",
                                            tint = Color(0xFF2E90FA),
                                            bg = Color(0xFFEFF8FF),
                                            testTag = "manage_team_staff_tile",
                                            onClick = { showTeamOverview = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                        ToolIconTile(
                                            icon = Icons.Default.SupportAgent,
                                            label = "Disputes\n(${supportTickets.size})",
                                            tint = AgentAmber,
                                            bg = Color(0xFFFFFAEB),
                                            testTag = "manage_disputes_tile",
                                            onClick = { showSupportDisputes = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        // DATA TAB: Sub-tabs Overview | Host analysis | Income analysis (matches screenshots 4, 5, 6)
                        item {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    listOf("Overview", "Host analysis", "Income analysis").forEachIndexed { idx, title ->
                                        val sel = dataSubTab == idx
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { dataSubTab = idx }
                                                .testTag("agent_data_subtab_$idx")
                                        ) {
                                            Text(
                                                text = title,
                                                color = if (sel) AgentInkDark else AgentInkMuted,
                                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                                fontSize = 13.5.sp,
                                                modifier = Modifier.padding(vertical = 8.dp)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.75f)
                                                    .height(2.dp)
                                                    .background(if (sel) AgentInkDark else Color.Transparent)
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(color = AgentDivider)
                            }
                        }

                        // V2 Financial Export (PDF / Excel CSV) & Commission Simulator Strip
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { showFinancialReport = true },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AgentIndigo),
                                    modifier = Modifier.weight(1f).testTag("agent_data_export_report_btn")
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("PDF / CSV Report", fontSize = 12.sp)
                                }
                                FilledTonalButton(
                                    onClick = { showSimulator = true },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).testTag("agent_data_simulator_btn")
                                ) {
                                    Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Simulator", fontSize = 12.sp)
                                }
                            }
                        }

                        when (dataSubTab) {
                            0 -> {
                                // Overview: Earnings & Commission + 8-option dropdown + 6 metrics + line chart + Host data
                                item {
                                    OverviewAnalyticsCard(
                                        analytics = analytics,
                                        selectedTimeframe = selectedTimeframe,
                                        onSelectTimeframe = onSelectTimeframe
                                    )
                                }
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = AgentCardWhite,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text("Host data", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                                Text("Active hosts: ${analytics.activeHostsToday} / ${managedHosts.size}", color = AgentInkMuted, fontSize = 12.sp)
                                            }
                                            OutlinedButton(
                                                onClick = { dataSubTab = 1 },
                                                shape = RoundedCornerShape(999.dp),
                                                border = BorderStroke(1.dp, AgentDivider)
                                            ) {
                                                Text("View Breakdown", color = AgentInkDark, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                            1 -> {
                                // Host analysis: Total hosts card + Hourly grade distribution S–F + Segmented Donut + Today/Yesterday/Last week
                                item {
                                    HostAnalysisSection(
                                        totalHosts = max(managedHosts.size, agentProfile.hostCount),
                                        analytics = analytics,
                                        selectedGrade = selectedHostGrade,
                                        onSelectGrade = { selectedHostGrade = it },
                                        onOpenManageHosts = { showManageHosts = true }
                                    )
                                }
                            }
                            else -> {
                                // Income analysis: Income overview + Trend chart + Income composition progress bars
                                item {
                                    IncomeAnalysisSection(
                                        analytics = analytics,
                                        selectedTimeframe = selectedTimeframe,
                                        onSelectTimeframe = onSelectTimeframe
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // --- INTERACTIVE DIALOGS ---
    if (showCreateSubAgency && agentProfile != null) {
        CreateSubAgencyDialog(
            parentAgent = agentProfile,
            publicProfiles = publicProfiles,
            existingAgencies = allApprovedAgents,
            onDismiss = { showCreateSubAgency = false },
            onCreateSubAgency = onCreateSubAgency
        )
    }

    if (showManageSubAgencies && agentProfile != null) {
        ManageSubAgenciesDialog(
            parentAgent = agentProfile,
            subAgencies = subAgencies,
            allApprovedAgents = allApprovedAgents,
            onToggleSubAgency = onToggleSubAgency,
            onRequestTransfer = onRequestAgencyTransfer,
            onRequestRemovalToCeo = onRequestAgencyRemovalToCeo,
            onOpenCreateSubAgency = { showCreateSubAgency = true },
            onDismiss = { showManageSubAgencies = false }
        )
    }

    if (showManageHosts && agentProfile != null) {
        ManageHostsDialog(
            agentProfile = agentProfile,
            hosts = managedHosts,
            hostApplications = hostApplications,
            subAgencies = subAgencies,
            onAddHost = onAddHost,
            onUpdateHostApp = onUpdateHostApp,
            onSubmitHostTransfer = onSubmitHostTransfer,
            onDismiss = { showManageHosts = false }
        )
    }

    if (showRequestsQueue) {
        AgentRequestsQueueDialog(
            currentUid = currentUid,
            agencyRemovals = agencyRemovals,
            hostRemovals = hostRemovals,
            agencyTransfers = agencyTransfers,
            onAgentReviewAgencyRemoval = onAgentReviewAgencyRemoval,
            onAgentReviewHostRemoval = onAgentReviewHostRemoval,
            onDismiss = { showRequestsQueue = false }
        )
    }

    if (showWalletDialog && agentProfile != null) {
        AgentWalletAndWithdrawDialog(
            agentProfile = agentProfile,
            wallet = agentWallet,
            ledger = commissionLedger,
            withdrawals = agentWithdrawals,
            onSubmitWithdrawal = onSubmitAgentWithdrawal,
            onDismiss = { showWalletDialog = false }
        )
    }

    incentiveInfoModal?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { incentiveInfoModal = null },
            containerColor = AgentCardWhite,
            title = { Text(title, color = AgentInkDark, fontWeight = FontWeight.Bold) },
            text = { Text(body, color = AgentInkMuted, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = { incentiveInfoModal = null }) { Text("Got it", color = AgentIndigo, fontWeight = FontWeight.Bold) }
            }
        )
    }

    if (showNetworkTree && agentProfile != null) {
        val scopedAgencies = remember(allApprovedAgents, subAgencies, agentProfile) {
            (listOf(agentProfile) + subAgencies + allApprovedAgents).distinctBy { it.agentUid }
        }
        val walletsMap = remember(agentWallet, currentUid) {
            if (agentWallet != null) mapOf(currentUid to agentWallet) else emptyMap()
        }
        val hostsMap = remember(managedHosts, currentUid) {
            mapOf(currentUid to managedHosts)
        }
        val targetsMap = remember(monthlyTarget, currentUid) {
            if (monthlyTarget != null) mapOf(currentUid to monthlyTarget) else emptyMap()
        }
        AgencyNetworkTreeDialog(
            viewerUid = currentUid,
            isCeo = isCeo,
            allAgencies = scopedAgencies,
            walletsByUid = walletsMap,
            hostsByAgencyUid = hostsMap,
            targetsByAgencyUid = targetsMap,
            fraudCountByAgencyUid = emptyMap(),
            rankConfig = rankConfig,
            onRequestTransfer = {
                showNetworkTree = false
                showManageSubAgencies = true
            },
            onDismiss = { showNetworkTree = false }
        )
    }

    if (showSimulator && agentProfile != null) {
        CommissionSimulatorDialog(
            initialParentRate = agentProfile.commissionRate,
            onDismiss = { showSimulator = false }
        )
    }

    if (showFinancialReport && agentProfile != null) {
        AdvancedFinancialReportDialog(
            agencyName = agentProfile.agencyName,
            ledger = commissionLedger,
            wallet = agentWallet,
            withdrawals = agentWithdrawals,
            onNotify = onNotify,
            onDismiss = { showFinancialReport = false }
        )
    }

    if (showHostRecruitment && agentProfile != null) {
        HostRecruitmentHubDialog(
            agentProfile = agentProfile,
            managedHosts = managedHosts,
            hostApplications = hostApplications,
            onApproveApp = onUpdateHostApp,
            onAddHostById = onAddHost,
            onNotify = onNotify,
            onDismiss = { showHostRecruitment = false }
        )
    }

    if (showTeamOverview && agentProfile != null) {
        AgentTeamOverviewDialog(
            agencyName = agentProfile.agencyName,
            teamMembers = teamMembers,
            onDismiss = { showTeamOverview = false }
        )
    }

    if (showSmartNotifications) {
        SmartNotificationCenterDialog(
            notifications = smartNotifications,
            onMarkRead = onMarkNotificationRead,
            onMarkAllRead = onMarkAllNotificationsRead,
            onDismiss = { showSmartNotifications = false }
        )
    }

    if (showSupportDisputes && agentProfile != null) {
        AgentSupportDisputeDialog(
            agentProfile = agentProfile,
            tickets = supportTickets,
            activeReplies = activeTicketReplies,
            onSelectTicket = onSelectSupportTicket,
            onCreateTicket = onCreateSupportTicket,
            onReplyTicket = onReplySupportTicket,
            onDismiss = { showSupportDisputes = false }
        )
    }

    promoGuideModal?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { promoGuideModal = null },
            containerColor = AgentCardWhite,
            title = { Text(title, color = AgentInkDark, fontWeight = FontWeight.Bold) },
            text = { Text(body, color = AgentInkDark, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = { promoGuideModal = null }) { Text("Close", color = AgentIndigo, fontWeight = FontWeight.Bold) }
            }
        )
    }
}

@Composable
private fun CommissionGaugeCard(commissionRate: Int, canCreateSub: Boolean) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, Color.White),
        shadowElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(
                        color = Color(0xFFE5E8FF),
                        startAngle = 135f,
                        sweepAngle = 270f,
                        useCenter = false,
                        style = stroke
                    )
                    val sweep = (commissionRate.coerceIn(0, 50) / 25f).coerceIn(0.15f, 1f) * 270f
                    drawArc(
                        brush = Brush.sweepGradient(listOf(AgentIndigo, AgentPurple, AgentIndigo)),
                        startAngle = 135f,
                        sweepAngle = sweep,
                        useCenter = false,
                        style = stroke
                    )
                }
                Text(
                    "$commissionRate%",
                    color = AgentIndigo,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Brush.horizontalGradient(listOf(AgentPurple, AgentIndigo)))
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (canCreateSub) "Max" else "Rate",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.5.sp
                )
            }
        }
    }
}

@Composable
private fun ToolIconTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    bg: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(bg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = AgentInkDark,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            lineHeight = 13.sp,
            maxLines = 2
        )
    }
}

@Composable
private fun HotToolTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    bg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = AgentRose,
                modifier = Modifier.offset(x = 6.dp, y = (-4).dp)
            ) {
                Text("Hot", color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = AgentInkDark, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun NumberStatTile(
    number: String,
    label: String,
    color: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(testTag)
    ) {
        Box(modifier = Modifier.height(44.dp), contentAlignment = Alignment.Center) {
            Text(number, color = color, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = AgentInkDark, fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 13.sp, maxLines = 2)
    }
}

@Composable
private fun PromoGuideCard(
    title: String,
    subtitle: String,
    badge: String,
    metricLeft: String,
    metricRight: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = AgentCardWhite,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(accent, AgentIndigo))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.AutoGraph, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Surface(shape = RoundedCornerShape(6.dp), color = AgentSoftLavender) {
                        Text(badge, color = AgentIndigo, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                }
                Text(subtitle, color = AgentInkMuted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("🔥 $metricLeft", color = AgentInkMuted, fontSize = 11.sp)
                    Text("📋 $metricRight", color = AgentIndigo, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun TimeframeDropdownChip(
    selected: AgentTimeframeFilter,
    onSelect: (AgentTimeframeFilter) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(999.dp),
            color = AgentBgLight,
            modifier = Modifier.testTag("agent_timeframe_dropdown_btn")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(selected.label, color = AgentInkDark, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = AgentInkDark, modifier = Modifier.size(16.dp))
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = AgentCardWhite
        ) {
            AgentTimeframeFilter.entries.forEach { tf ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = tf.label,
                            color = if (tf == selected) AgentIndigo else AgentInkDark,
                            fontWeight = if (tf == selected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 13.5.sp
                        )
                    },
                    onClick = {
                        onSelect(tf)
                        expanded = false
                    },
                    modifier = Modifier.testTag("agent_tf_${tf.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
private fun OverviewAnalyticsCard(
    analytics: AgentAnalyticsSummary,
    selectedTimeframe: AgentTimeframeFilter,
    onSelectTimeframe: (AgentTimeframeFilter) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = AgentCardWhite,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Earnings & Commission", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Live synced from verified ledger", color = AgentInkMuted, fontSize = 11.5.sp)
                }
                TimeframeDropdownChip(selected = selectedTimeframe, onSelect = onSelectTimeframe)
            }

            // 6 Metrics (2 rows x 3 cols matching screenshot 4)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCell("Total earnings", formatNum(analytics.totalEarningsCoins), highlighted = true, modifier = Modifier.weight(1f))
                MetricCell("Host Earnings", formatNum(analytics.hostEarningsCoins), highlighted = false, modifier = Modifier.weight(1f))
                MetricCell("Invite agent earnings", formatNum(analytics.subAgencyEarningsCoins), highlighted = false, modifier = Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricCell("Total commission", formatNum(analytics.totalCommissionCoins), highlighted = false, modifier = Modifier.weight(1f))
                MetricCell("Host commission", formatNum(analytics.hostCommissionCoins), highlighted = false, modifier = Modifier.weight(1f))
                MetricCell("Invite Agent Commission", formatNum(analytics.subAgencyCommissionCoins), highlighted = false, modifier = Modifier.weight(1f))
            }

            // Interactive Line Chart (matching screenshot 4 & 6)
            AgentTrendLineChart(
                points = analytics.chartPoints,
                useCommissionValues = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(165.dp)
            )
        }
    }
}

@Composable
private fun MetricCell(label: String, value: String, highlighted: Boolean, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) AgentBgLight else Color.Transparent,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, color = AgentInkMuted, fontSize = 11.sp, maxLines = 2, lineHeight = 13.sp)
            Text(value, color = AgentInkDark, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AgentTrendLineChart(
    points: List<AgentChartPoint>,
    useCommissionValues: Boolean,
    modifier: Modifier = Modifier
) {
    val values = remember(points, useCommissionValues) {
        points.map { if (useCommissionValues) it.commissionCoins else it.earningsCoins }
    }
    val maxVal = (values.maxOrNull() ?: 0L).coerceAtLeast(10L)

    Column(modifier = modifier, verticalArrangement = Arrangement.SpaceBetween) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            val w = size.width
            val h = size.height
            // Horizontal dashed-like guidelines
            for (i in 0..3) {
                val y = h * (i / 3f)
                drawLine(
                    color = AgentDivider,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
            if (values.size >= 2) {
                val stepX = w / (values.size - 1)
                val coords = values.mapIndexed { idx, v ->
                    val x = idx * stepX
                    val y = h - (v.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f) * (h * 0.85f) - h * 0.05f
                    Offset(x, y)
                }
                val fillPath = Path().apply {
                    moveTo(coords.first().x, h)
                    coords.forEach { lineTo(it.x, it.y) }
                    lineTo(coords.last().x, h)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(listOf(AgentIndigo.copy(alpha = 0.22f), Color.Transparent))
                )
                val linePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    coords.drop(1).forEach { lineTo(it.x, it.y) }
                }
                drawPath(path = linePath, color = AgentIndigo, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                coords.forEach { pt ->
                    drawCircle(color = AgentCardWhite, radius = 4.dp.toPx(), center = pt)
                    drawCircle(color = AgentIndigo, radius = 4.dp.toPx(), center = pt, style = Stroke(width = 2.dp.toPx()))
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            points.forEach { pt ->
                Text(pt.dateLabel, color = AgentInkMuted, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun HostAnalysisSection(
    totalHosts: Int,
    analytics: AgentAnalyticsSummary,
    selectedGrade: String,
    onSelectGrade: (String) -> Unit,
    onOpenManageHosts: () -> Unit
) {
    val activeSlice = analytics.hostGradeDistribution.firstOrNull { it.grade == selectedGrade }
        ?: HostGradeSlice(selectedGrade, 0, 0)

    Column(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Total number of hosts header card (matches screenshot 5)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFFFFF5FA),
            border = BorderStroke(1.dp, Color(0xFFFCE4F0)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape).background(AgentPink),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                    Column {
                        Text("Total number of hosts", color = AgentInkMuted, fontSize = 12.5.sp)
                        Text("$totalHosts", color = AgentInkDark, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    }
                }
                OutlinedButton(
                    onClick = onOpenManageHosts,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, AgentPink),
                    modifier = Modifier.testTag("host_analysis_manage_btn")
                ) {
                    Text("Manage", color = AgentPink, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                }
            }
        }

        // Hourly grade distribution card with S–F selector & segmented radial donut chart
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = AgentCardWhite,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Hourly grade distribution", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("Statistics based on host performance & working hours", color = AgentInkMuted, fontSize = 11.5.sp)
                Text("Hourly grade", color = AgentInkDark, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("S", "A", "B", "C", "D", "E", "F").forEach { g ->
                        val sel = selectedGrade == g
                        Surface(
                            onClick = { onSelectGrade(g) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (sel) AgentSoftLavender else AgentBgLight,
                            border = if (sel) BorderStroke(1.dp, AgentIndigo) else null,
                            modifier = Modifier.weight(1f).testTag("host_grade_pill_$g")
                        ) {
                            Text(
                                text = g,
                                color = if (sel) AgentIndigo else AgentInkMuted,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.5.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                    }
                }

                // Segmented Blue Ring Donut Chart (matching screenshot 5)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${activeSlice.grade}: ${activeSlice.percent}%",
                        color = AgentInkDark,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        modifier = Modifier.align(Alignment.TopEnd).padding(end = 28.dp, top = 4.dp)
                    )
                    Canvas(modifier = Modifier.size(160.dp)) {
                        val segmentCount = 12
                        val sweepPer = 360f / segmentCount
                        val strokeWidth = 26.dp.toPx()
                        val inset = strokeWidth / 2f
                        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                        for (i in 0 until segmentCount) {
                            val alpha = 1f - (i * 0.075f)
                            drawArc(
                                color = Color(0xFF1D39F7).copy(alpha = alpha.coerceAtLeast(0.12f)),
                                startAngle = -90f + i * sweepPer,
                                sweepAngle = sweepPer - 2f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeWidth)
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${activeSlice.hostCount}", color = AgentInkDark, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                        Text("Number", color = AgentInkMuted, fontSize = 12.sp)
                    }
                }

                // Today / Yesterday / Same day last week comparison tiles
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ComparisonMiniCard("Today", "${analytics.activeHostsToday}", Modifier.weight(1f))
                    ComparisonMiniCard("Yesterday", "${analytics.activeHostsYesterday}", Modifier.weight(1f))
                    ComparisonMiniCard("Same day last week", "${analytics.activeHostsLastWeekSameDay}", Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ComparisonMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(12.dp), color = AgentBgLight, modifier = modifier) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, color = AgentInkMuted, fontSize = 11.sp, maxLines = 2, lineHeight = 13.sp)
            Text(value, color = AgentInkDark, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        }
    }
}

@Composable
private fun IncomeAnalysisSection(
    analytics: AgentAnalyticsSummary,
    selectedTimeframe: AgentTimeframeFilter,
    onSelectTimeframe: (AgentTimeframeFilter) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = AgentCardWhite,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Income overview", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Live synced from Agent Commission Ledger", color = AgentInkMuted, fontSize = 11.5.sp)
                }
                TimeframeDropdownChip(selected = selectedTimeframe, onSelect = onSelectTimeframe)
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCell("Income", formatNum(analytics.totalCommissionCoins), highlighted = true, modifier = Modifier.weight(1f))
                MetricCell("Historical income", formatNum(analytics.historicalIncomeCoins), highlighted = true, modifier = Modifier.weight(1f))
            }

            AgentTrendLineChart(
                points = analytics.chartPoints,
                useCommissionValues = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
            )

            Text("Income composition", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 15.5.sp)

            IncomeCompositionBar(
                medalEmoji = "🥇",
                label = "Invite Agent Commission:",
                amount = formatNum(analytics.subAgencyCommissionCoins),
                percent = analytics.subAgencyCommissionPercent,
                barColor = Color(0xFF3FA2FF)
            )
            IncomeCompositionBar(
                medalEmoji = "🥈",
                label = "Host commission:",
                amount = formatNum(analytics.hostCommissionCoins),
                percent = analytics.hostCommissionPercent,
                barColor = AgentPink
            )
        }
    }
}

@Composable
private fun IncomeCompositionBar(
    medalEmoji: String,
    label: String,
    amount: String,
    percent: Int,
    barColor: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(medalEmoji, fontSize = 16.sp)
            Text(label, color = AgentInkMuted, fontSize = 12.5.sp)
            Text(amount, color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LinearProgressIndicator(
                progress = { (percent / 100f).coerceIn(0f, 1f) },
                color = barColor,
                trackColor = AgentBgLight,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
            Text("$percent%", color = AgentInkDark, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        }
    }
}

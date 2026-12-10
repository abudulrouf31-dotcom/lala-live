package com.example.ui.agent

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AgencyCommissionRecord
import com.example.data.AgentProfile
import com.example.data.HostApplication
import com.example.data.HostRecord
import com.example.data.PublicProfile
import com.example.data.WalletTransaction
import com.example.data.agent.AgencyBadgeRecord
import com.example.data.agent.AgencyCenterEngine
import com.example.data.agent.AgencyDateRangePreset
import com.example.data.agent.AgencyRankingPeriod
import com.example.data.agent.AgencyReviewMode
import com.example.data.agent.AgentCommissionLedgerEntry
import com.example.data.agent.AgentWallet
import com.example.data.agent.HostInviteRecord
import com.example.data.agent.HostRemovalRequest
import com.example.data.agent.SubAgentVerificationCodeRecord
import com.example.data.policy.ExchangeTransactionRecord
import com.example.data.policy.HostViolationRecord
import com.example.data.policy.PlatformPolicyConfig

private enum class AgencySubView {
    DASHBOARD,
    DIRECTORY_HOSTS,
    DIRECTORY_AGENTS,
    WALLET_EXCHANGE,
    AGENT_RANK,
    TOP_HOSTS
}

/**
 * Refined, compact, sleek "Agent Center" Main Dashboard (Screenshots 1, 2, 16–19).
 * Single unified LALA LIVE agency interface powered by live Firestore streams.
 */
@Composable
fun AgencyCenterMainScreen(
    currentUid: String,
    agentProfile: AgentProfile,
    agentWallet: AgentWallet?,
    availableUserGems: Long,
    availableUserCoins: Long,
    managedHosts: List<HostRecord>,
    subAgencies: List<AgentProfile>,
    allApprovedAgents: List<AgentProfile>,
    allRankingHosts: List<HostRecord>,
    publicProfiles: List<PublicProfile>,
    hostInvites: List<HostInviteRecord>,
    hostApplications: List<HostApplication>,
    hostRemovalRequests: List<HostRemovalRequest>,
    hostCommissions: List<AgencyCommissionRecord>,
    agentLedger: List<AgentCommissionLedgerEntry>,
    hostViolations: List<HostViolationRecord>,
    myAgencyBadge: AgencyBadgeRecord?,
    approvedAgencyBadges: List<AgencyBadgeRecord>,
    policy: PlatformPolicyConfig,
    exchangeHistory: List<ExchangeTransactionRecord>,
    walletTransactions: List<WalletTransaction>,
    busy: Boolean,
    onSendHostInvite: (String) -> Unit,
    onUpdateReviewMode: (AgencyReviewMode) -> Unit,
    onReviewJoinApplication: (HostApplication, String) -> Unit,
    onReviewQuitRequest: (HostRemovalRequest, Boolean, String) -> Unit,
    onRemoveHost: (HostRecord, String) -> Unit,
    onSubmitBadge: (badgeText: String, current30dIncome: Long) -> Unit,
    onExecuteExchange: (gemsAmount: Long, targetWalletType: String) -> Unit,
    onCollectRankReward: (rank: Int, period: AgencyRankingPeriod) -> Unit,
    onOpenSupportFund: () -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit,
    initialSection: String = "Make Money",
    subAgentTargetUser: PublicProfile? = null,
    subAgentCodeRecord: SubAgentVerificationCodeRecord? = null,
    subAgentBusy: Boolean = false,
    subAgentStatusMessage: String? = null,
    subAgentError: String? = null,
    onLookupTargetUserForSubAgent: (String) -> Unit = {},
    onRequestSubAgentCode: (AgentProfile, String) -> Unit = { _, _ -> },
    onVerifyAndOpenSubAgency: (AgentProfile, String, String, String, String, () -> Unit) -> Unit = { _, _, _, _, _, _ -> },
    onResetSubAgentFlow: () -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    var subView by remember { mutableStateOf(AgencySubView.DASHBOARD) }
    var showLevelModal by remember { mutableStateOf(false) }
    var showHostAppSheet by remember { mutableStateOf<Int?>(null) }
    var showInvitePosterModal by remember { mutableStateOf(false) }
    var showSubAgentOtpModal by remember { mutableStateOf(false) }
    var showBadgeSettingsModal by remember { mutableStateOf(false) }
    var showViolationModal by remember { mutableStateOf(false) }
    var showOperationModal by remember { mutableStateOf(false) }
    var showDatePickerModal by remember { mutableStateOf(false) }
    var detailHost by remember { mutableStateOf<HostRecord?>(null) }
    var detailAgent by remember { mutableStateOf<AgentProfile?>(null) }

    LaunchedEffect(initialSection) {
        when (initialSection) {
            "AddHost" -> showHostAppSheet = 0
            "Invite" -> showInvitePosterModal = true
            "Hosts" -> subView = AgencySubView.DIRECTORY_HOSTS
            "Agents" -> subView = AgencySubView.DIRECTORY_AGENTS
        }
    }

    // Analytics tab & date range state
    var analyticsTab by remember { mutableIntStateOf(0) } // 0=Commission Details, 1=Host Income, 2=Agent Income
    var commissionSplit by remember { mutableIntStateOf(0) } // 0=Host commission, 1=Agent commission
    var chartMode by remember { mutableStateOf("host_vs_agent") }
    var datePreset by remember { mutableStateOf(AgencyDateRangePreset.TODAY) }
    var customStartMillis by remember { mutableStateOf(0L) }
    var customEndMillis by remember { mutableStateOf(0L) }
    var showSwipeHint by remember { mutableStateOf(true) }

    val (windowStart, windowEnd) = remember(datePreset, customStartMillis, customEndMillis) {
        AgencyCenterEngine.resolveDateWindowMillis(datePreset, customStartMillis, customEndMillis)
    }

    val avatarByUid = remember(publicProfiles) { publicProfiles.associate { it.userId to (it.avatarUri ?: "") } }
    val myAvatar = avatarByUid[agentProfile.agentUid]
    val agencyDisplayId = AgencyCenterEngine.resolveCanonicalAgencyCode(
        agentProfile.ownerLalaId ?: agentProfile.agencyIdCode ?: agentProfile.inviteCode,
        agentProfile.agentUid
    )

    val current30dIncome = remember(managedHosts, agentProfile.accumulatedEarnings) {
        maxOf(managedHosts.sumOf { it.totalPointsEarned.toLong() }, agentProfile.accumulatedEarnings.toLong())
    }
    val levelProgress = remember(current30dIncome, agentProfile.commissionRate, policy) {
        AgencyCenterEngine.resolveAgencyLevelProgress(
            monthlyIncomeGems = current30dIncome,
            overrideRatePercent = agentProfile.commissionRate,
            policy = policy
        )
    }

    val periodHostCommissions = remember(hostCommissions, windowStart, windowEnd) {
        hostCommissions.filter {
            val t = it.createdAt?.toDate()?.time ?: 0L
            t == 0L || t in windowStart..windowEnd
        }
    }
    val periodAgentLedger = remember(agentLedger, windowStart, windowEnd) {
        agentLedger.filter {
            val t = it.createdAt?.toDate()?.time ?: it.createdAtMillis
            t == 0L || t in windowStart..windowEnd
        }
    }
    val hostCommissionTotal = remember(periodHostCommissions, agentWallet) {
        val fromRecs = periodHostCommissions.sumOf { it.commissionPoints.toLong() }
        if (fromRecs > 0L) fromRecs else (agentWallet?.hostCommissionTotal ?: 0L)
    }
    val agentCommissionTotal = remember(periodAgentLedger, agentWallet) {
        val fromLedger = periodAgentLedger.filter { it.commissionCategory == "sub_agency_override" }.sumOf { it.commissionCoins.toLong() }
        if (fromLedger > 0L) fromLedger else (agentWallet?.subAgencyCommissionTotal ?: 0L)
    }
    val totalCommission = hostCommissionTotal + agentCommissionTotal
    val pendingCommissions = agentWallet?.pendingCoins ?: 0L
    val paidCommissions = (totalCommission - pendingCommissions).coerceAtLeast(0L)
    val agentWalletBalance = agentWallet?.availableCoins ?: 0L

    val chartBuckets = remember(datePreset, windowStart, windowEnd, periodAgentLedger, periodHostCommissions) {
        AgencyCenterEngine.buildCommissionChartBuckets(
            preset = datePreset,
            startMillis = windowStart,
            endMillis = windowEnd,
            agentLedger = periodAgentLedger,
            hostCommissions = periodHostCommissions,
            bucketCount = 7
        )
    }

    // Route sub-views cleanly
    when (subView) {
        AgencySubView.DIRECTORY_HOSTS, AgencySubView.DIRECTORY_AGENTS -> {
            AgencyMemberDirectoryScreen(
                initialTab = if (subView == AgencySubView.DIRECTORY_HOSTS) 0 else 1,
                agency = agentProfile,
                managedHosts = managedHosts,
                subAgencies = subAgencies,
                allApprovedAgents = allApprovedAgents,
                allHostsForHierarchy = allRankingHosts,
                publicProfiles = publicProfiles,
                hostCommissions = hostCommissions,
                agentLedger = agentLedger,
                hostViolations = hostViolations,
                onRemoveHost = onRemoveHost,
                onOpenInviteSubAgent = {
                    subView = AgencySubView.DASHBOARD
                    showInvitePosterModal = true
                },
                onNotify = onNotify,
                onBack = { subView = AgencySubView.DASHBOARD }
            )
            return
        }
        AgencySubView.WALLET_EXCHANGE -> {
            AgencyWalletExchangeScreen(
                availableGems = availableUserGems,
                userWalletCoins = availableUserCoins,
                agentWalletCoins = agentWalletBalance,
                policy = policy,
                exchangeHistory = exchangeHistory,
                walletTransactions = walletTransactions,
                onExecuteExchange = onExecuteExchange,
                onBack = { subView = AgencySubView.DASHBOARD }
            )
            return
        }
        AgencySubView.AGENT_RANK -> {
            AgencyRankScreen(
                myAgencyUid = agentProfile.agentUid,
                agencies = allApprovedAgents,
                allHosts = allRankingHosts,
                commissions = hostCommissions,
                approvedBadges = approvedAgencyBadges,
                publicProfiles = publicProfiles,
                onCollectReward = onCollectRankReward,
                onBack = { subView = AgencySubView.DASHBOARD }
            )
            return
        }
        AgencySubView.TOP_HOSTS -> {
            AgencyTopHostsScreen(
                agency = agentProfile,
                managedHosts = managedHosts,
                publicProfiles = publicProfiles,
                hostViolations = hostViolations,
                onBack = { subView = AgencySubView.DASHBOARD }
            )
            return
        }
        AgencySubView.DASHBOARD -> Unit
    }

    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AcCanvasBg)
            .navigationBarsPadding()
    ) {
        // Sleek Pure-White Top Bar (centered title, no legacy clutter)
        Surface(color = Color.White, shadowElevation = 0.dp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(48.dp)
                    .padding(horizontal = 4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.CenterStart).testTag("agent_center_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = AcInkDark,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = "Agent Center",
                    color = AcInkDark,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.1.sp,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        }
        HorizontalDivider(color = Color(0xFFF0ECF7), thickness = 0.6.dp)

        // Slim 10-minute accuracy notice strip (Screenshot 1)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFFFEFEF))
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AcPinkNoticeText, modifier = Modifier.size(15.dp))
            Text(
                text = "Agency data may be a 10-minute delay to ensure accuracy. Thank you for your understanding!",
                color = AcPinkNoticeText,
                fontSize = 11.sp,
                lineHeight = 14.5.sp
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Sleek Swipeable Hero Banner Pager (Screenshots 1 & 4)
            item {
                val pagerState = rememberPagerState(pageCount = { 2 })
                Box(modifier = Modifier.fillMaxWidth()) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxWidth().height(74.dp)
                    ) { page ->
                        if (page == 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color(0xFF1976D2), Color(0xFF2F9BFF), Color(0xFF66B9FF))
                                        )
                                    )
                                    .clickable { showLevelModal = true }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White.copy(alpha = 0.22f))
                                            .border(0.7.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Assignment, contentDescription = null, tint = Color.White, modifier = Modifier.size(21.dp))
                                    }
                                    Column {
                                        Text(
                                            "AGENCY RULE REMINDERS",
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.sp,
                                            letterSpacing = 0.4.sp
                                        )
                                        Text(
                                            "L1–L5 Commission Tiers • 70% Host Base Formula",
                                            color = Color.White.copy(alpha = 0.9f),
                                            fontSize = 10.5.sp
                                        )
                                    }
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(Color(0xFF280B57), Color(0xFF561FA8), Color(0xFF7B3DF5))
                                        )
                                    )
                                    .clickable { showInvitePosterModal = true }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(AcRoyalGold.copy(alpha = 0.18f))
                                            .border(0.7.dp, AcRoyalGold.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = AcRoyalGold, modifier = Modifier.size(22.dp))
                                    }
                                    Column {
                                        Text(
                                            "PARTNER GROWTH ACCELERATOR",
                                            color = AcRoyalGold,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.5.sp,
                                            letterSpacing = 0.3.sp
                                        )
                                        Text(
                                            "Recruit hosts & sub-agents • Earn up to 20%",
                                            color = Color.White.copy(alpha = 0.9f),
                                            fontSize = 10.5.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // Integrated floating pagination pills
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        repeat(2) { idx ->
                            val selected = pagerState.currentPage == idx
                            Box(
                                modifier = Modifier
                                    .width(if (selected) 12.dp else 4.5.dp)
                                    .height(4.5.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) Color.White else Color.White.copy(alpha = 0.45f))
                            )
                        }
                    }
                }
            }

            // 2. Premium Silk-Lavender Agency Identity & 4-Column Stats Card (Screenshot 1)
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    shadowElevation = 1.5.dp,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.9f)),
                    color = Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFFE7DAFF), Color(0xFFF3ECFF), Color(0xFFEEE5FF))
                                )
                            )
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // Identity Header Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(45.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                            .padding(1.5.dp)
                                    ) {
                                        AcAvatar(uri = myAvatar, name = agentProfile.agencyName, size = 42.dp)
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Text(
                                                text = agentProfile.agencyName.ifBlank { "My Agency" },
                                                color = AcInkDark,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            // Compact Luxury Metallic Level Pill
                                            Surface(
                                                shape = RoundedCornerShape(5.dp),
                                                color = Color(0xFF1D1815),
                                                border = BorderStroke(0.9.dp, Color(0xFFFFCE5C)),
                                                modifier = Modifier
                                                    .clickable { showLevelModal = true }
                                                    .testTag("agency_level_badge")
                                            ) {
                                                Text(
                                                    text = "L${levelProgress.levelNumber}·${levelProgress.commissionPercent}%",
                                                    color = Color(0xFFFFD873),
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                                )
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.clickable {
                                                clipboard.setText(AnnotatedString(agencyDisplayId))
                                                onNotify("Agency ID copied: $agencyDisplayId")
                                            }
                                        ) {
                                            Text("ID:$agencyDisplayId", color = AcInkMuted, fontSize = 11.sp)
                                            Spacer(Modifier.width(3.dp))
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy ID", tint = AcInkMuted, modifier = Modifier.size(11.5.dp))
                                        }
                                    }
                                }
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            Brush.horizontalGradient(listOf(Color(0xFFA86AFF), Color(0xFF8345F6)))
                                        )
                                        .clickable { showLevelModal = true }
                                        .padding(horizontal = 11.dp, vertical = 5.5.dp)
                                        .testTag("agency_see_details_btn")
                                ) {
                                    Text(
                                        text = "See details",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            // Compact 4-Column Stats Strip (Host, Agent, Wallet, Agent Badge)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                AgencyStatActionTile(
                                    title = "Host",
                                    icon = Icons.Rounded.Groups,
                                    iconTint = Color(0xFF9B6BFF),
                                    value = "${maxOf(agentProfile.hostCount, managedHosts.size)}",
                                    actionText = "+",
                                    onStatClick = { subView = AgencySubView.DIRECTORY_HOSTS },
                                    onActionClick = { showHostAppSheet = 0 },
                                    modifier = Modifier.weight(1f).testTag("stat_tile_host")
                                )
                                AgencyStatActionTile(
                                    title = "Agent",
                                    icon = Icons.Rounded.Groups,
                                    iconTint = Color(0xFFFF8F52),
                                    value = "${maxOf(agentProfile.subAgencyCount, subAgencies.size)}",
                                    actionText = "+",
                                    onStatClick = { subView = AgencySubView.DIRECTORY_AGENTS },
                                    onActionClick = { showInvitePosterModal = true },
                                    modifier = Modifier.weight(1f).testTag("stat_tile_agent")
                                )
                                AgencyStatActionTile(
                                    title = "Wallet",
                                    icon = Icons.Rounded.AccountBalanceWallet,
                                    iconTint = Color(0xFF5694FF),
                                    value = acFmt(agentWalletBalance),
                                    valueColor = Color(0xFF1F1D2B),
                                    showCoinDot = true,
                                    actionText = "Exchange",
                                    onStatClick = { subView = AgencySubView.WALLET_EXCHANGE },
                                    onActionClick = { subView = AgencySubView.WALLET_EXCHANGE },
                                    modifier = Modifier.weight(1f).testTag("stat_tile_wallet")
                                )
                                AgencyStatActionTile(
                                    title = "Badge",
                                    icon = Icons.Rounded.Shield,
                                    iconTint = Color(0xFFF06A78),
                                    value = myAgencyBadge?.takeIf { it.status == "approved" }?.badgeText
                                        ?: if (myAgencyBadge?.status == "pending") "Pending" else "Set",
                                    valueColor = AcPurpleDeep,
                                    isBadgeValue = myAgencyBadge?.status == "approved",
                                    actionText = "Settings",
                                    onStatClick = { showBadgeSettingsModal = true },
                                    onActionClick = { showBadgeSettingsModal = true },
                                    modifier = Modifier.weight(1f).testTag("stat_tile_badge")
                                )
                            }
                        }
                    }
                }
            }

            // 3. Sleek White 6-Icon Quick Action Grid (Screenshot 1)
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(0.6.dp, Color(0xFFF0ECF7)),
                    shadowElevation = 0.8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            QuickActionGridItem(
                                label = "Host Application",
                                icon = Icons.Rounded.PersonAdd,
                                gradientColors = listOf(Color(0xFFC99BFF), Color(0xFF9C5BFF)),
                                onClick = { showHostAppSheet = 0 },
                                modifier = Modifier.weight(1f).testTag("quick_host_application")
                            )
                            QuickActionGridItem(
                                label = "Top Hosts",
                                icon = Icons.Rounded.Star,
                                gradientColors = listOf(Color(0xFFFF8AA6), Color(0xFFF44E78)),
                                onClick = { subView = AgencySubView.TOP_HOSTS },
                                modifier = Modifier.weight(1f).testTag("quick_top_hosts")
                            )
                            QuickActionGridItem(
                                label = "Support fund",
                                icon = Icons.Rounded.VolunteerActivism,
                                gradientColors = listOf(Color(0xFFB46A28), Color(0xFF6B370D)),
                                pillBadge = "new",
                                pillColor = Color(0xFFEF4444),
                                onClick = onOpenSupportFund,
                                modifier = Modifier.weight(1f).testTag("quick_support_fund")
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            QuickActionGridItem(
                                label = "Host Violation\nRecord",
                                icon = Icons.Rounded.GppBad,
                                gradientColors = listOf(Color(0xFFFFB463), Color(0xFFF97316)),
                                onClick = { showViolationModal = true },
                                modifier = Modifier.weight(1f).testTag("quick_host_violations")
                            )
                            QuickActionGridItem(
                                label = "Operation Record",
                                icon = Icons.Rounded.Assignment,
                                gradientColors = listOf(Color(0xFF79B4FF), Color(0xFF3B82F6)),
                                onClick = { showOperationModal = true },
                                modifier = Modifier.weight(1f).testTag("quick_operation_record")
                            )
                            QuickActionGridItem(
                                label = "Agent Rank",
                                icon = Icons.Rounded.EmojiEvents,
                                gradientColors = listOf(Color(0xFF5EEAD4), Color(0xFF06B6D4)),
                                pillBadge = "new",
                                pillColor = Color(0xFFF59E0B),
                                onClick = { subView = AgencySubView.AGENT_RANK },
                                modifier = Modifier.weight(1f).testTag("quick_agent_rank")
                            )
                        }
                    }
                }
            }

            // 4. Sleek Analytics Card: Commission Details | Host Income | Agent Income (Screenshots 1, 2, 16–19)
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(0.6.dp, Color(0xFFF0ECF7)),
                    shadowElevation = 0.8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // 3 Compact Tabs
                        Row(modifier = Modifier.fillMaxWidth()) {
                            listOf("Commission Details", "Host Income", "Agent Income").forEachIndexed { idx, label ->
                                val active = analyticsTab == idx
                                val textColor by animateColorAsState(
                                    if (active) AcInkDark else AcInkMuted,
                                    label = "tabColor_$idx"
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { analyticsTab = idx }
                                        .padding(vertical = 3.dp)
                                        .testTag("analytics_tab_$idx"),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = label,
                                        color = textColor,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(24.dp)
                                            .height(2.5.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                            .background(if (active) AcPurplePrimary else Color.Transparent)
                                    )
                                }
                            }
                        }

                        // Compact Date Selector Bar
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(0.8.dp, Color(0xFFEAE7F3)),
                            color = Color(0xFFFCFBFE),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDatePickerModal = true }
                                .testTag("analytics_date_selector")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = AcInkDark, modifier = Modifier.size(16.dp))
                                    Text("Date", color = AcInkDark, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${acFmtDate(windowStart)} - ${acFmtDate(windowEnd)}",
                                        color = AcInkDark,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = AcInkDark, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        // Warm Cream-Gold Summary Card (Screenshots 1 & 2)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Brush.verticalGradient(listOf(Color(0xFFFFFAF1), Color(0xFFFFF4E3))))
                                .border(0.9.dp, AcGoldCreamBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 11.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Total commission", color = AcInkDark, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        MiniHelpBadge { showLevelModal = true }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(AcGemPink))
                                        Text(acFmt(totalCommission), color = AcInkDark, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                                    }
                                }
                                Box(modifier = Modifier.width(0.8.dp).height(54.dp).background(AcGoldCreamBorder))
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Paid Commissions", color = AcInkMuted, fontSize = 10.5.sp)
                                            MiniHelpBadge { showLevelModal = true }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Box(modifier = Modifier.size(7.5.dp).clip(CircleShape).background(AcGemPink))
                                            Text(acFmt(paidCommissions), color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                        }
                                    }
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("Pending Commissions", color = AcInkMuted, fontSize = 10.5.sp)
                                            MiniHelpBadge { showLevelModal = true }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Box(modifier = Modifier.size(7.5.dp).clip(CircleShape).background(AcGemPink))
                                            Text(acFmt(pendingCommissions), color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                        }
                                    }
                                }
                            }
                        }

                        // Host Commission / Agent Commission Split Bar (Screenshot 2)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.8.dp, Color(0xFFEEEAF7)),
                            color = Color.White,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                SplitMetricTab(
                                    label = "Host commission",
                                    amount = acFmt(hostCommissionTotal),
                                    selected = commissionSplit == 0,
                                    onClick = { commissionSplit = 0 },
                                    modifier = Modifier.weight(1f).testTag("split_host_commission")
                                )
                                SplitMetricTab(
                                    label = "Agent commission",
                                    amount = acFmt(agentCommissionTotal),
                                    selected = commissionSplit == 1,
                                    onClick = { commissionSplit = 1 },
                                    modifier = Modifier.weight(1f).testTag("split_agent_commission")
                                )
                            }
                        }

                        // Compact Paid/Pending Sub-Lines (Screenshot 2)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            val activeLabel = if (commissionSplit == 0) "Host Income" else "Agent Income"
                            val activeTotal = if (commissionSplit == 0) hostCommissionTotal else agentCommissionTotal
                            val activePaid = (activeTotal - if (commissionSplit == 0) pendingCommissions else 0L).coerceAtLeast(0L)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Paid Commissions of $activeLabel:", color = AcInkDark, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(AcGemPink))
                                Text(acFmt(activePaid), color = AcInkDark, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Pending Commissions of $activeLabel:", color = AcInkDark, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(AcGemPink))
                                Text(acFmt(if (commissionSplit == 0) pendingCommissions else 0L), color = AcInkDark, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Sleek Canvas Commission Chart
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFAF9FE),
                            border = BorderStroke(0.7.dp, Color(0xFFEEEAF7)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    ChartModeChip("Host vs Agent", chartMode == "host_vs_agent") { chartMode = "host_vs_agent" }
                                    ChartModeChip("Total Income", chartMode == "total") { chartMode = "total" }
                                }
                                AgencyCommissionCanvasChart(buckets = chartBuckets, mode = chartMode)
                            }
                        }

                        // Real-time amber strip & dismissible swipe hint (Screenshot 2)
                        Text(
                            text = "Host income and commission updated in real time (70% Base × ${levelProgress.commissionPercent}%)",
                            color = Color(0xFFB47820),
                            fontSize = 10.5.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFFFFF5E5))
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        )

                        AnimatedVisibility(visible = showSwipeHint) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color(0xFFFFEFEF))
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Spacer(Modifier.width(12.dp))
                                Text("←  Swipe left to check more  →", color = AcPinkNoticeText, fontSize = 10.5.sp)
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Close",
                                    tint = AcPinkNoticeText,
                                    modifier = Modifier.size(13.dp).clickable { showSwipeHint = false }
                                )
                            }
                        }

                        // Compact Horizontally Scrollable Detail Table
                        val showAgentsTable = analyticsTab == 2 || (analyticsTab == 0 && commissionSplit == 1)
                        val tableScroll = rememberScrollState()
                        Column(modifier = Modifier.fillMaxWidth().horizontalScroll(tableScroll)) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Color(0xFFF7F7FC))
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("#", color = AcInkMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(28.dp))
                                Text("Nickname", color = AcInkMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(136.dp))
                                Text("Commissionable\nincome", color = AcInkMuted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.width(100.dp))
                                Text("My Commission", color = AcInkMuted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.width(96.dp))
                                Text(if (showAgentsTable) "Hosts" else "Hours", color = AcInkMuted, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.width(64.dp))
                            }
                            HorizontalDivider(color = Color(0xFFF1EFF7), thickness = 0.7.dp)

                            if (!showAgentsTable) {
                                if (managedHosts.isEmpty()) {
                                    Text("No hosts yet — share your Agency Code ($agencyDisplayId)", color = AcInkMuted, fontSize = 11.5.sp, textAlign = TextAlign.Center, modifier = Modifier.width(424.dp).padding(vertical = 16.dp))
                                } else {
                                    managedHosts.take(15).forEachIndexed { idx, host ->
                                        val hComm = periodHostCommissions.filter { it.hostUid == host.hostUid }.sumOf { it.commissionPoints.toLong() }
                                            .takeIf { it > 0L }
                                            ?: ((host.totalPointsEarned.toLong() * levelProgress.commissionPercent.toLong()) / 100L)
                                        Row(
                                            modifier = Modifier
                                                .clickable { detailHost = host }
                                                .padding(horizontal = 8.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(modifier = Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    color = AcPurpleDeep,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 11.5.sp
                                                )
                                            }
                                            Row(modifier = Modifier.width(136.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                AcAvatar(uri = avatarByUid[host.hostUid], name = host.hostName, size = 30.dp)
                                                Column {
                                                    Text(host.hostName, fontWeight = FontWeight.SemiBold, color = AcInkDark, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text("ID:${host.hostLalaId.ifBlank { host.hostUid.take(7) }}", color = AcInkMuted, fontSize = 9.5.sp)
                                                }
                                            }
                                            Row(modifier = Modifier.width(100.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                                Box(modifier = Modifier.size(6.5.dp).clip(CircleShape).background(AcGemPink))
                                                Spacer(Modifier.width(3.dp))
                                                Text(acFmt(host.totalPointsEarned), color = AcInkDark, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                                            }
                                            Row(modifier = Modifier.width(96.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                                Box(modifier = Modifier.size(6.5.dp).clip(CircleShape).background(AcGemPink))
                                                Spacer(Modifier.width(3.dp))
                                                Text(acFmt(hComm), color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                                            }
                                            Text("${host.workingHours}h", color = AcInkMuted, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.width(64.dp))
                                        }
                                        HorizontalDivider(color = Color(0xFFF5F3FA), thickness = 0.6.dp)
                                    }
                                }
                            } else {
                                if (subAgencies.isEmpty()) {
                                    Text("No sub-agents yet — tap Agent + to share your link", color = AcInkMuted, fontSize = 11.5.sp, textAlign = TextAlign.Center, modifier = Modifier.width(424.dp).padding(vertical = 16.dp))
                                } else {
                                    subAgencies.take(15).forEachIndexed { idx, sub ->
                                        val aComm = periodAgentLedger.filter { it.childAgencyUid == sub.agentUid }.sumOf { it.commissionCoins.toLong() }
                                        Row(
                                            modifier = Modifier
                                                .clickable { detailAgent = sub }
                                                .padding(horizontal = 8.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(modifier = Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "${idx + 1}",
                                                    color = Color(0xFFB45309),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 11.5.sp
                                                )
                                            }
                                            Row(modifier = Modifier.width(136.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                AcAvatar(uri = avatarByUid[sub.agentUid], name = sub.agencyName, size = 30.dp)
                                                Column {
                                                    Text(sub.agencyName, fontWeight = FontWeight.SemiBold, color = AcInkDark, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text("ID:${sub.ownerLalaId ?: sub.agencyIdCode ?: sub.inviteCode}", color = AcInkMuted, fontSize = 9.5.sp)
                                                }
                                            }
                                            Row(modifier = Modifier.width(100.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                                Box(modifier = Modifier.size(6.5.dp).clip(CircleShape).background(AcGemPink))
                                                Spacer(Modifier.width(3.dp))
                                                Text(acFmt(sub.accumulatedEarnings), color = AcInkDark, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                                            }
                                            Row(modifier = Modifier.width(96.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                                Box(modifier = Modifier.size(6.5.dp).clip(CircleShape).background(AcGemPink))
                                                Spacer(Modifier.width(3.dp))
                                                Text(acFmt(aComm), color = AcInkDark, fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                                            }
                                            Text("${sub.hostCount}", color = AcInkMuted, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.width(64.dp))
                                        }
                                        HorizontalDivider(color = Color(0xFFF5F3FA), thickness = 0.6.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Active Modals
    if (showLevelModal) {
        AgencyLevelDetailsDialog(
            agencyName = agentProfile.agencyName,
            progress = levelProgress,
            onDismiss = { showLevelModal = false }
        )
    }

    showHostAppSheet?.let { initTab ->
        AgencyHostApplicationSheet(
            initialTab = initTab,
            agency = agentProfile,
            hostInvites = hostInvites,
            hostApplications = hostApplications,
            hostRemovalRequests = hostRemovalRequests,
            publicProfiles = publicProfiles,
            busy = busy,
            onSendHostInvite = onSendHostInvite,
            onUpdateReviewMode = onUpdateReviewMode,
            onReviewJoinApplication = onReviewJoinApplication,
            onReviewQuitRequest = onReviewQuitRequest,
            onNotify = onNotify,
            onDismiss = { showHostAppSheet = null }
        )
    }

    if (showInvitePosterModal) {
        AgencyInviteReferralDialog(
            agency = agentProfile,
            onNotify = onNotify,
            onOpenSubAgentRegistration = {
                onResetSubAgentFlow()
                showSubAgentOtpModal = true
            },
            onDismiss = { showInvitePosterModal = false }
        )
    }

    if (showSubAgentOtpModal) {
        SubAgentOtpRegistrationDialog(
            fixedSponsor = agentProfile,
            defaultCountry = agentProfile.country.ifBlank { "Pakistan" },
            resolvedSponsor = agentProfile,
            resolvedTargetUser = subAgentTargetUser,
            codeRecord = subAgentCodeRecord,
            busy = subAgentBusy,
            statusMessage = subAgentStatusMessage,
            errorMessage = subAgentError,
            onLookupSponsor = {},
            onLookupTargetUser = onLookupTargetUserForSubAgent,
            onRequestCode = onRequestSubAgentCode,
            onVerifyAndOpen = { sponsor, targetUidInput, code, agName, ctry ->
                onVerifyAndOpenSubAgency(sponsor, targetUidInput, code, agName, ctry) {
                    showSubAgentOtpModal = false
                    subView = AgencySubView.DIRECTORY_AGENTS
                }
            },
            onDismiss = {
                onResetSubAgentFlow()
                showSubAgentOtpModal = false
            }
        )
    }

    if (showBadgeSettingsModal) {
        AgencyBadgeSettingsDialog(
            agency = agentProfile,
            existingBadge = myAgencyBadge,
            current30dIncome = current30dIncome,
            busy = busy,
            onSubmitBadge = { text ->
                onSubmitBadge(text, current30dIncome)
                showBadgeSettingsModal = false
            },
            onDismiss = { showBadgeSettingsModal = false }
        )
    }

    if (showViolationModal) {
        HostViolationRecordDialog(violations = hostViolations, onDismiss = { showViolationModal = false })
    }

    if (showOperationModal) {
        OperationRecordDialog(agentLedger = agentLedger, onDismiss = { showOperationModal = false })
    }

    if (showDatePickerModal) {
        AgencyDateRangePickerDialog(
            currentPreset = datePreset,
            customStartMillis = customStartMillis,
            customEndMillis = customEndMillis,
            onSelect = { preset, s, e ->
                datePreset = preset
                customStartMillis = s
                customEndMillis = e
                showDatePickerModal = false
            },
            onDismiss = { showDatePickerModal = false }
        )
    }

    detailHost?.let { host ->
        HostDetailProfileModal(
            host = host,
            avatarUri = avatarByUid[host.hostUid],
            agencyCommissionRate = levelProgress.commissionPercent,
            violations = hostViolations.filter { it.hostUid == host.hostUid },
            onRemove = {
                onRemoveHost(host, "Removed from Agent Center")
                detailHost = null
            },
            onDismiss = { detailHost = null }
        )
    }

    detailAgent?.let { sub ->
        AgentDetailProfileModal(
            agent = sub,
            avatarUri = avatarByUid[sub.agentUid],
            recruitedHosts = allRankingHosts.filter { it.agencyUid == sub.agentUid },
            recruitedSubAgents = allApprovedAgents.filter { it.parentAgentUid == sub.agentUid },
            onDismiss = { detailAgent = null }
        )
    }
}

@Composable
private fun MiniHelpBadge(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(14.dp)
            .clip(CircleShape)
            .border(0.8.dp, AcInkMuted.copy(alpha = 0.55f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text("?", color = AcInkMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AgencyStatActionTile(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    value: String,
    actionText: String,
    valueColor: Color = AcInkDark,
    showCoinDot: Boolean = false,
    isBadgeValue: Boolean = false,
    onStatClick: () -> Unit,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.clickable(onClick = onStatClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(12.dp))
            Text(title, color = AcInkMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
        Box(modifier = Modifier.height(20.dp), contentAlignment = Alignment.Center) {
            if (isBadgeValue) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFF2B1C06),
                    border = BorderStroke(0.8.dp, AcRoyalGold)
                ) {
                    Text(
                        text = value,
                        color = Color(0xFFFFE599),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (showCoinDot) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(AcCoinGold))
                    }
                    Text(
                        value,
                        color = valueColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.White,
            shadowElevation = 0.8.dp,
            border = BorderStroke(0.5.dp, Color(0xFFEDE6FA)),
            modifier = Modifier.fillMaxWidth().clickable(onClick = onActionClick)
        ) {
            Text(
                text = actionText,
                color = AcPurpleDeep,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.padding(vertical = 4.5.dp, horizontal = 3.dp)
            )
        }
    }
}

@Composable
private fun QuickActionGridItem(
    label: String,
    icon: ImageVector,
    gradientColors: List<Color>,
    pillBadge: String? = null,
    pillColor: Color = Color.Red,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.clickable(onClick = onClick).padding(horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .padding(top = 3.dp, end = 6.dp)
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.verticalGradient(gradientColors))
                    .border(0.6.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(20.dp))
            }
            if (!pillBadge.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = pillColor,
                    border = BorderStroke(0.8.dp, Color.White)
                ) {
                    Text(
                        text = pillBadge,
                        color = Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 0.5.dp)
                    )
                }
            }
        }
        Text(
            text = label,
            color = AcInkDark,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            lineHeight = 13.sp
        )
    }
}

@Composable
private fun SplitMetricTab(
    label: String,
    amount: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(if (selected) Color(0xFFF3EAFF) else Color.White, label = "splitBg")
    Row(
        modifier = modifier
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(25.dp)
                .clip(CircleShape)
                .background(if (selected) Color(0xFFFF7EB6) else Color(0xFFE4E1EE)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Groups, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
        }
        Column {
            Text(label, color = AcInkDark, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(modifier = Modifier.size(6.5.dp).clip(CircleShape).background(AcGemPink))
                Text(amount, color = AcInkDark, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ChartModeChip(label: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (active) AcPurplePrimary else Color.White,
        border = if (active) null else BorderStroke(0.8.dp, Color(0xFFE4DFF2)),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (active) Color.White else AcInkMuted,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.5.dp)
        )
    }
}

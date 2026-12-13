package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WorkspacePremium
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import com.example.ui.components.LalaAvatarBadge
import com.example.ui.components.LalaCard
import com.example.ui.components.VerifiedOfficialTag
import com.example.ui.theme.LocalLalaBrand
import kotlinx.coroutines.delay

private val PortalObsidianBg = Color(0xFF0A0A0D)
private val PortalObsidianSurface = Color(0xFF13131A)
private val PortalObsidianCard = Color(0xFF1A1A23)
private val PortalLuxuryGold = Color(0xFFFFC94D)
private val PortalChampagneGold = Color(0xFFF3D58D)
private val PortalGoldContainer = Color(0xFF2B2210)
private val PortalGoldBorder = Color(0x66FFC94D)
private val PortalGoldHairline = Color(0x33FFC94D)
private val PortalInkPrimary = Color(0xFFF9F7F2)
private val PortalInkSecondary = Color(0xFFA8A4B3)
private val PortalInkOnGold = Color(0xFF181103)
private val PortalEmerald = Color(0xFF22C55E)
private val PortalCrimson = Color(0xFFEF4444)
private val PortalCyan = Color(0xFF38BDF8)

private fun formatPortalCompact(n: Long): String = when {
    n >= 1_000_000_000L -> String.format("%.1fB", n / 1_000_000_000.0)
    n >= 1_000_000L -> String.format("%.1fM", n / 1_000_000.0)
    n >= 1_000L -> String.format("%.1fK", n / 1_000.0)
    else -> n.toString()
}

@Composable
private fun PortalGoldCard(
    modifier: Modifier = Modifier,
    highlightBorder: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = PortalObsidianCard,
        border = BorderStroke(
            width = if (highlightBorder) 1.2.dp else 1.dp,
            color = if (highlightBorder) PortalLuxuryGold else PortalGoldHairline
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), content = content)
    }
}

@Composable
private fun PortalPill(text: String, accent: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Text(
            text = text,
            color = accent,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun PortalMiniStat(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = PortalObsidianSurface,
        border = BorderStroke(1.dp, PortalGoldHairline)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = PortalInkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.titleMedium, color = accent, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    }
}

// --- 1. OFFICIAL HOST PORTAL ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostPortalScreen(
    hostRecord: HostRecord?,
    myRewards: List<RewardPayout>,
    hostRemovalRequests: List<com.example.data.agent.HostRemovalRequest> = emptyList(),
    onRequestHostRemoval: (HostRecord, String) -> Unit = { _, _ -> },
    onGoLive: () -> Unit,
    onOpenDiamondWallet: () -> Unit = {},
    onBack: () -> Unit,
    policy: com.example.data.policy.PlatformPolicyConfig = com.example.data.policy.PlatformPolicyConfig(),
    hostViolations: List<com.example.data.policy.HostViolationRecord> = emptyList(),
    onOpenTaskCenter: () -> Unit = {}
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
            item {
                val hp = policy.hostPolicy
                PortalGoldCard(highlightBorder = true) {
                    Text("LALA LIVE Host Commission & Policy (v${policy.version})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = PortalLuxuryGold)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "• Regular / Party / Chat Gifts: ${hp.regularGiftHostPercent.toInt()}% Host Gem Share\n" +
                            "• Lucky Gift Bonus: +${hp.luckyGiftHostBonusPercent}% (Multipliers: ${hp.luckyGiftMultipliers.joinToString { "x$it" }})\n" +
                            "• 1v1 Private Call Rate: ${hp.privateCallGemsPerMinute} Gems / min\n" +
                            "• Male Host Gates: Lv.${hp.maleHostLiveMinLevel} Live • Lv.${hp.maleHostPartyMinLevel} Party\n" +
                            "• Valid Day: ${hp.validLiveDayMinMinutes}m Live • Agency Change Cooldown: ${policy.agencyPolicy.hostLeaveCooldownDays} days",
                        style = MaterialTheme.typography.bodySmall,
                        color = PortalInkPrimary,
                        lineHeight = 18.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onOpenTaskCenter,
                        colors = ButtonDefaults.buttonColors(containerColor = PortalLuxuryGold, contentColor = PortalInkOnGold),
                        modifier = Modifier.fillMaxWidth().testTag("host_portal_open_golden_tasks")
                    ) {
                        Icon(Icons.Default.WorkspacePremium, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Golden Host & 7-Day Task Center", fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (hostViolations.isNotEmpty()) {
                item {
                    PortalGoldCard {
                        Text("Host Violation & Compliance Records (${hostViolations.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = PortalCrimson)
                        Spacer(Modifier.height(6.dp))
                        hostViolations.take(5).forEach { v ->
                            Text("• [${v.severity.uppercase()}] ${v.violationType}: ${v.penaltySummary}", style = MaterialTheme.typography.bodySmall, color = PortalInkSecondary)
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
                        "Your request will first be reviewed by your assigned agency/agent and then finalized by Admin. All past host earnings remain preserved.",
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

// --- 2. OFFICIAL COIN SELLER PORTAL ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoinSellerPortalScreen(
    seller: CoinSeller?,
    officialSellers: List<CoinSeller>,
    coinPackages: List<com.example.data.config.CoinPackageConfig> = com.example.data.config.CentralConfigDefaults.defaultCoinPackages,
    lookupUser: UserProfile?,
    isLookingUpUser: Boolean = false,
    lookupNotFoundQuery: String? = null,
    recharges: List<CoinRecharge>,
    lastTransferReceipt: String? = null,
    onDismissReceipt: () -> Unit = {},
    onLookupUser: (String) -> Unit,
    onAutoLookupUser: (String) -> Unit = onLookupUser,
    onClearLookupUser: () -> Unit = {},
    onRechargeUser: (UserProfile, Long, String, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val livePackages = remember(coinPackages) {
        coinPackages.filter { it.active }.sortedBy { it.sortOrder }.map { it.toOfficialPackage() }
            .ifEmpty { EnterpriseCatalogs.officialCoinPackages }
    }
    var uidQuery by remember { mutableStateOf("") }
    var customAmount by remember { mutableStateOf("") }
    var selectedPkg by remember(livePackages) { mutableStateOf<OfficialCoinPackage?>(livePackages.firstOrNull()) }
    var note by remember { mutableStateOf("") }
    var confirmRechargeAmount by remember { mutableStateOf<Pair<Long, String>?>(null) }

    LaunchedEffect(uidQuery) {
        val trimmed = uidQuery.trim()
        if (trimmed.isEmpty()) {
            onClearLookupUser()
            return@LaunchedEffect
        }
        val digits = CeoAdminEconomyEngine.normalizeQuery(trimmed).digitsOnly
        if (digits.length >= 3 || trimmed.length >= 3) {
            delay(220L)
            onAutoLookupUser(trimmed)
        }
    }

    Scaffold(
        containerColor = PortalObsidianBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PortalObsidianSurface,
                    titleContentColor = PortalInkPrimary,
                    navigationIconContentColor = PortalLuxuryGold
                ),
                title = { Text("Official Coin Seller Portal", fontWeight = FontWeight.ExtraBold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("coin_seller_portal_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 820.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (seller != null) {
                item {
                    val formattedBal = remember(seller.coinBalance) {
                        java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(seller.coinBalance)
                    }
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.4.dp, PortalLuxuryGold),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF171124), Color(0xFF2B1E0B), Color(0xFF422C09))
                                )
                            )
                    ) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                Brush.linearGradient(listOf(Color(0xFFFFE57F), Color(0xFFD97706)))
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Verified,
                                            contentDescription = "Official Coin Seller",
                                            tint = Color(0xFF1A1002),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            "OFFICIAL COIN SELLER",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PortalLuxuryGold,
                                            fontWeight = FontWeight.Black,
                                            letterSpacing = 1.sp
                                        )
                                        Text(
                                            seller.displayName,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = PortalInkPrimary,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                                PortalPill(seller.sellerCode, PortalLuxuryGold)
                            }

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0x660A0810),
                                border = BorderStroke(1.dp, PortalGoldBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                    Text(
                                        "AVAILABLE SELLER INVENTORY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PortalChampagneGold,
                                        letterSpacing = 0.8.sp
                                    )
                                    Text(
                                        "$formattedBal Coins",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = PortalLuxuryGold,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PortalMiniStat("Total Sold", formatPortalCompact(seller.totalCoinsSold), PortalEmerald, Modifier.weight(1f))
                                PortalMiniStat("Orders", "${seller.totalOrders}", PortalChampagneGold, Modifier.weight(0.8f))
                                PortalMiniStat("Comm (${seller.commissionRate}%)", formatPortalCompact(seller.totalCommission), PortalCyan, Modifier.weight(1f))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Selling Limits: UNLIMITED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PortalInkSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                PortalPill(
                                    text = if (seller.active) "● ACTIVE" else "● DISABLED",
                                    accent = if (seller.active) PortalEmerald else PortalCrimson
                                )
                            }
                        }
                    }
                }

                item {
                    PortalGoldCard {
                        Text("1. Find Customer or Host by User ID", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PortalLuxuryGold)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = uidQuery,
                                onValueChange = { uidQuery = it },
                                placeholder = { Text("Enter Lala ID (e.g. 20052849) or Name", color = PortalInkSecondary) },
                                singleLine = true,
                                trailingIcon = {
                                    when {
                                        isLookingUpUser -> CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = PortalLuxuryGold
                                        )
                                        uidQuery.isNotEmpty() -> IconButton(
                                            onClick = {
                                                uidQuery = ""
                                                onClearLookupUser()
                                            }
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Clear ID",
                                                tint = PortalInkSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = PortalLuxuryGold,
                                    unfocusedBorderColor = PortalGoldBorder,
                                    focusedTextColor = PortalInkPrimary,
                                    unfocusedTextColor = PortalInkPrimary,
                                    focusedContainerColor = PortalObsidianSurface,
                                    unfocusedContainerColor = PortalObsidianSurface
                                ),
                                modifier = Modifier.weight(1f).testTag("seller_uid_search")
                            )
                            Button(
                                onClick = { if (uidQuery.isNotBlank()) onLookupUser(uidQuery.trim()) },
                                colors = ButtonDefaults.buttonColors(containerColor = PortalLuxuryGold, contentColor = PortalInkOnGold),
                                modifier = Modifier.height(54.dp).testTag("seller_find_user_btn")
                            ) { Text("Find", fontWeight = FontWeight.Bold) }
                        }
                        if (isLookingUpUser) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Searching user name for ID...",
                                style = MaterialTheme.typography.labelSmall,
                                color = PortalChampagneGold
                            )
                        } else if (lookupUser == null && !lookupNotFoundQuery.isNullOrBlank() && uidQuery.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "No user found for \"$lookupNotFoundQuery\".",
                                style = MaterialTheme.typography.labelSmall,
                                color = PortalCrimson
                            )
                        }
                        if (lookupUser != null) {
                            val isSelf = lookupUser.userId == seller.sellerUid
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelf) PortalCrimson.copy(alpha = 0.14f) else PortalEmerald.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, if (isSelf) PortalCrimson else PortalEmerald)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    LalaAvatarBadge(name = lookupUser.displayName, avatarUri = lookupUser.avatarUri, size = 44.dp, highlightGold = true)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(lookupUser.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = PortalInkPrimary)
                                        Text("ID: ${lookupUser.lalaId} • Role: ${lookupUser.role.uppercase()}", style = MaterialTheme.typography.labelSmall, color = PortalInkSecondary)
                                        Text(
                                            if (isSelf) "Self-transfer is blocked by security policy."
                                            else "Current Balance: ${lookupUser.coinsBalance} Coins",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelf) PortalCrimson else PortalLuxuryGold,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isSelf) Icons.Default.Block else Icons.Default.CheckCircle,
                                        contentDescription = "Recipient status",
                                        tint = if (isSelf) PortalCrimson else PortalEmerald
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    val isSelfTarget = lookupUser?.userId == seller.sellerUid
                    PortalGoldCard {
                        Text("2. Select Official Package or Custom Coins", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PortalLuxuryGold)
                        Spacer(Modifier.height(8.dp))
                        livePackages.chunked(2).forEach { pair ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { pkg ->
                                    val chosen = selectedPkg?.id == pkg.id && customAmount.isBlank()
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(vertical = 4.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                selectedPkg = pkg
                                                customAmount = ""
                                            },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (chosen) PortalGoldContainer else PortalObsidianSurface,
                                        border = BorderStroke(1.dp, if (chosen) PortalLuxuryGold else PortalGoldHairline)
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text("${pkg.coins} Coins", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = PortalLuxuryGold)
                                            Text(pkg.label, style = MaterialTheme.typography.labelSmall, color = PortalInkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = customAmount,
                            onValueChange = { customAmount = it.filter(Char::isDigit) },
                            label = { Text("Enter Any Coin Amount (Unlimited)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PortalLuxuryGold,
                                unfocusedBorderColor = PortalGoldBorder,
                                focusedTextColor = PortalInkPrimary,
                                unfocusedTextColor = PortalInkPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text("Receipt Reference / Customer Note (Optional)") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PortalLuxuryGold,
                                unfocusedBorderColor = PortalGoldBorder,
                                focusedTextColor = PortalInkPrimary,
                                unfocusedTextColor = PortalInkPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val amt = customAmount.toLongOrNull() ?: selectedPkg?.coins?.toLong() ?: 0L
                                val label = if (customAmount.isNotBlank()) "Custom Recharge" else (selectedPkg?.label ?: "Official Pack")
                                if (lookupUser != null && amt > 0L && !isSelfTarget) {
                                    confirmRechargeAmount = amt to label
                                }
                            },
                            enabled = lookupUser != null && seller.active && !isSelfTarget,
                            colors = ButtonDefaults.buttonColors(containerColor = PortalLuxuryGold, contentColor = PortalInkOnGold),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("seller_send_coins_btn")
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Transfer Coins Now", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            } else {
                item {
                    PortalGoldCard {
                        Text("Official Coin Seller Directory", style = MaterialTheme.typography.titleMedium, color = PortalLuxuryGold, fontWeight = FontWeight.Bold)
                        Text(
                            "Below are verified Official Coin Sellers appointed by Lala Live. Contact an official seller to top up coins safely.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PortalInkSecondary
                        )
                    }
                }
                items(officialSellers, key = { it.sellerUid }) { s ->
                    PortalGoldCard {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text(s.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PortalInkPrimary)
                                Text("ID: ${s.lalaId} • Code: ${s.sellerCode} • ${s.totalOrders} completed orders", style = MaterialTheme.typography.labelSmall, color = PortalInkSecondary)
                            }
                            PortalPill("OFFICIAL", PortalLuxuryGold)
                        }
                    }
                }
            }

            if (recharges.isNotEmpty()) {
                item { Text("Recent Transfer Receipts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PortalLuxuryGold) }
                items(recharges.take(25), key = { it.id }) { rec ->
                    PortalGoldCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${rec.targetName} (ID ${rec.targetLalaId})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = PortalInkPrimary)
                                Text("${rec.receiptNumber} • ${rec.packageLabel}", style = MaterialTheme.typography.labelSmall, color = PortalInkSecondary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "${if (rec.direction == "add") "+" else "-"}${rec.amountCoins} Coins",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (rec.direction == "add") PortalEmerald else PortalCrimson,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                if (rec.commissionCoins > 0) {
                                    Text("Comm: +${rec.commissionCoins}", style = MaterialTheme.typography.labelSmall, color = PortalLuxuryGold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmRechargeAmount?.let { (amt, label) ->
        val target = lookupUser
        if (target != null) {
            AlertDialog(
                onDismissRequest = { confirmRechargeAmount = null },
                containerColor = PortalObsidianCard,
                title = { Text("Confirm Coin Transfer", color = PortalLuxuryGold, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "Transfer $amt Coins ($label) to ${target.displayName} (ID ${target.lalaId})?\n\nYour Coin Seller inventory will be deducted atomically and an official receipt will be issued immediately.",
                        color = PortalInkPrimary
                    )
                },
                dismissButton = { TextButton(onClick = { confirmRechargeAmount = null }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = {
                            confirmRechargeAmount = null
                            onRechargeUser(target, amt, label, note)
                            customAmount = ""
                            note = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PortalLuxuryGold, contentColor = PortalInkOnGold)
                    ) { Text("Confirm Transfer", fontWeight = FontWeight.Bold) }
                }
            )
        }
    }

    lastTransferReceipt?.let { receiptSummary ->
        AlertDialog(
            onDismissRequest = onDismissReceipt,
            containerColor = PortalObsidianCard,
            icon = { Icon(Icons.Default.Verified, contentDescription = null, tint = PortalEmerald) },
            title = { Text("Official Transfer Receipt", color = PortalLuxuryGold, fontWeight = FontWeight.Bold) },
            text = { Text(receiptSummary, color = PortalInkPrimary) },
            confirmButton = {
                Button(
                    onClick = onDismissReceipt,
                    colors = ButtonDefaults.buttonColors(containerColor = PortalLuxuryGold, contentColor = PortalInkOnGold)
                ) { Text("Done", fontWeight = FontWeight.Bold) }
            }
        )
    }
}

// --- 3. BD MANAGER PORTAL ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BdPortalScreen(
    bdAgencies: List<AgentProfile>,
    myRewards: List<RewardPayout>,
    onBack: () -> Unit,
    policy: com.example.data.policy.PlatformPolicyConfig = com.example.data.policy.PlatformPolicyConfig()
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current
    val totalHosts = bdAgencies.sumOf { it.hostCount }
    val totalEarnings = bdAgencies.sumOf { it.accumulatedEarnings.toLong() }
    val totalMonthlyTargets = bdAgencies.sumOf { it.monthlyTargetPoints.toLong() }
    val bdEval = remember(totalEarnings, policy) {
        com.example.data.policy.PlatformPolicyEngine.evaluateBdTierAndPayout(totalEarnings, policy)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Global BD Partner Portal") },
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
                        Text("Global BD Tier: ${bdEval.currentTier.title}", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.ExtraBold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("${bdAgencies.size}", style = MaterialTheme.typography.headlineMedium, color = brand.cyan, fontWeight = FontWeight.Bold)
                                Text("Managed Agencies", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                            Column {
                                Text("$totalHosts", style = MaterialTheme.typography.headlineMedium, color = brand.gold, fontWeight = FontWeight.Bold)
                                Text("Total Hosts", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                            Column {
                                Text(formatPortalCompact(totalEarnings), style = MaterialTheme.typography.headlineMedium, color = brand.emerald, fontWeight = FontWeight.Bold)
                                Text("Monthly Gems", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                        Text(
                            text = "50/50 Gem Payout Schedule: ${formatPortalCompact(bdEval.firstInstallmentGems)} on Day ${bdEval.firstPayDay} + ${formatPortalCompact(bdEval.secondInstallmentGems)} on Day ${bdEval.secondPayDay}" +
                                if (bdEval.monthlySalaryUsd > 0) " • Contract Salary: $${"%.0f".format(bdEval.monthlySalaryUsd)}/mo" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFE6A3)
                        )
                        Text("Combined Monthly Target: ${formatPortalCompact(totalMonthlyTargets)} pts", style = MaterialTheme.typography.labelSmall, color = Color(0xFFE6DCFF))
                    }
                }
            }
            item {
                PortalGoldCard(highlightBorder = true) {
                    Text("LALA LIVE Global BD 8-Level Ladder (Policy v${policy.version})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = PortalLuxuryGold)
                    Spacer(Modifier.height(6.dp))
                    policy.bdPolicy.tiers.forEach { t ->
                        val active = t.tierId == bdEval.currentTier.tierId
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${t.title}${if (active) " (CURRENT)" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (active) PortalLuxuryGold else PortalInkPrimary,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                            )
                            Text(
                                text = "${formatPortalCompact(t.minMonthlyGems)} → +${formatPortalCompact(t.achievementBonusGems)} 💎" +
                                    if (t.customContract) " • Custom" else if (t.monthlySalaryUsd > 0) " • $${t.monthlySalaryUsd.toInt()}/mo" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) PortalEmerald else PortalInkSecondary
                            )
                        }
                    }
                }
            }
            item { Text("Assigned Agencies (${bdAgencies.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            if (bdAgencies.isEmpty()) {
                item {
                    LalaCard(modifier = Modifier.fillMaxWidth()) {
                        Text("No agencies assigned to your BD account yet. Agencies assigned via the Web Admin Panel appear here automatically.")
                    }
                }
            }
            items(bdAgencies, key = { it.agentUid }) { ag ->
                LalaCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ag.agencyName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("BD: ${ag.bdManagerName ?: "Direct"} • Hosts: ${ag.hostCount} • Comm: ${ag.commissionRate}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${ag.earnedToday} today", style = MaterialTheme.typography.labelMedium, color = brand.emerald, fontWeight = FontWeight.Bold)
                            Text("Goal: ${formatPortalCompact(ag.monthlyTargetPoints.toLong())}", style = MaterialTheme.typography.labelSmall, color = brand.gold)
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

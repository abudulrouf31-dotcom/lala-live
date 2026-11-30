package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.*
import com.example.ui.components.LalaCard
import com.example.ui.theme.LocalLalaBrand
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dedicated Host Withdrawal Diamond Wallet Screen.
 * Shows Available Withdrawal Diamonds, Pending Diamonds, Total Received Gifts,
 * Total Earned Diamonds, Approved/Pending/Rejected withdrawals, Withdrawal Request form,
 * and complete immutable Gift-to-Diamond transaction history (`diamondLedger`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostDiamondWalletScreen(
    profile: UserProfile?,
    diamondLedger: List<DiamondLedgerEntry>,
    withdrawals: List<WithdrawalRequest>,
    minWithdrawalDiamonds: Long,
    onRequestWithdrawal: (Long, String, String) -> Unit,
    onBack: () -> Unit,
    policy: com.example.data.policy.PlatformPolicyConfig = com.example.data.policy.PlatformPolicyConfig(),
    walletTransactions: List<WalletTransaction> = emptyList(),
    onSubmitPolicyWithdrawal: ((Long, String, String, String, String) -> Unit)? = null,
    onOpenExchangeCenter: (() -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val brand = LocalLalaBrand.current

    val availableDiamonds = profile?.effectiveWithdrawalDiamonds() ?: 0L
    val pendingDiamonds = profile?.pendingWithdrawalDiamonds ?: 0L
    val totalEarnedDiamonds = maxOf(
        profile?.totalEarnedDiamonds ?: 0L,
        availableDiamonds + pendingDiamonds,
        diamondLedger.sumOf { it.diamondsAwarded }
    )
    val totalReceivedGifts = maxOf(
        profile?.receivedGiftsCount ?: 0,
        diamondLedger.sumOf { it.quantity }
    )
    val approvedWithdrawals = withdrawals.filter { it.status in listOf("approved", "paid", "processing") }
    val pendingWithdrawals = withdrawals.filter { it.status in listOf("pending", "under_review") }
    val rejectedWithdrawals = withdrawals.filter { it.status == "rejected" }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showIncomeDetails by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Host Gems & Withdrawal Wallet", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("host_diamond_wallet_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = { showIncomeDetails = true }) {
                        Text("Income Details", color = brand.gold, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Hero Diamond Wallet Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF28104E), Color(0xFF4C1D95), Color(0xFF7E22CE))
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "AVAILABLE WITHDRAWAL GEMS",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFFE6A3),
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "${policy.hostPolicy.regularGiftHostPercent.toInt()}% Gift Rate • v${policy.version}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Diamond, contentDescription = null, tint = Color(0xFFF5C451), modifier = Modifier.size(32.dp))
                            Text(
                                text = "$availableDiamonds",
                                style = MaterialTheme.typography.displaySmall,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.testTag("host_available_diamonds_value")
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DiamondHeroPill("Pending", "$pendingDiamonds 💎", Color(0xFFFBBF24), Modifier.weight(1f))
                            DiamondHeroPill("Total Earned", "$totalEarnedDiamonds 💎", Color(0xFF34D399), Modifier.weight(1f))
                            DiamondHeroPill("Gifts Recv.", "$totalReceivedGifts 🎁", Color(0xFFF472B6), Modifier.weight(1f))
                        }
                        if (onOpenExchangeCenter != null) {
                            OutlinedButton(
                                onClick = onOpenExchangeCenter,
                                border = BorderStroke(1.dp, Color(0xFFF5C451)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = Color(0xFFF5C451))
                                Spacer(Modifier.width(6.dp))
                                Text("Convert Gems → Coins (Tiered Rates)", color = Color(0xFFFFE6A3), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // 2. Withdrawal Status Summary Counters
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusCounterCard("Approved / Paid", "${approvedWithdrawals.size}", brand.emerald, Modifier.weight(1f))
                    StatusCounterCard("Pending / Review", "${pendingWithdrawals.size}", brand.amber, Modifier.weight(1f))
                    StatusCounterCard("Rejected", "${rejectedWithdrawals.size}", MaterialTheme.colorScheme.error, Modifier.weight(1f))
                }
            }

            // 3. Policy-Driven Transparent Withdrawal Calculator (Multi-Region + Currency + Fees + Net Payout)
            item {
                PolicyWithdrawalCalculatorCard(
                    availableGems = availableDiamonds,
                    policy = policy,
                    roleType = profile?.role ?: "host",
                    onSubmitPolicyWithdrawal = { gemsAmt, methodId, currency, account, role ->
                        if (onSubmitPolicyWithdrawal != null) {
                            onSubmitPolicyWithdrawal(gemsAmt, methodId, currency, account, role)
                        } else {
                            onRequestWithdrawal(gemsAmt, "$methodId ($currency)", account)
                        }
                    }
                )
            }

            // 4. Tabs: Gift-to-Diamond Ledger vs Withdrawal Requests
            item {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Gift Diamond History (${diamondLedger.size})", maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Withdrawals (${withdrawals.size})", maxLines = 1) }
                    )
                }
            }

            if (selectedTab == 0) {
                if (diamondLedger.isEmpty()) {
                    item {
                        LalaCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "No gift-to-diamond credits yet. Whenever a viewer sends you a gift in a Live Room, Party Room, or Profile, 70% of its coin value is credited here immediately as Withdrawal Diamonds.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(diamondLedger, key = { it.id }) { entry ->
                        val dateStr = if (entry.createdAtMillis > 0L) {
                            SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date(entry.createdAtMillis))
                        } else "Just now"
                        LalaCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${entry.giftEmoji} ${entry.giftName} x${entry.quantity}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "From ${entry.senderName} • ${entry.coinsSpent} coins (${entry.conversionPercent}%)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Balance: ${entry.previousDiamonds} → ${entry.newDiamonds} • $dateStr",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    "+${entry.diamondsAwarded} 💎",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = brand.emerald,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            } else {
                if (withdrawals.isEmpty()) {
                    item {
                        LalaCard(modifier = Modifier.fillMaxWidth()) {
                            Text("No withdrawal requests submitted yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    items(withdrawals, key = { it.id }) { w ->
                        LalaCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${w.payoutMethod} • ${w.accountHint}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("Request ID: ${w.id.take(12)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${w.amountPoints} 💎", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                    WithdrawalStatusPill(w.status)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showIncomeDetails) {
        IncomeDetailsFilterSheet(
            transactions = walletTransactions,
            onDismiss = { showIncomeDetails = false }
        )
    }
}

@Composable
private fun DiamondHeroPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.28f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f), maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleSmall, color = accent, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    }
}

@Composable
private fun StatusCounterCard(
    label: String,
    count: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(count, style = MaterialTheme.typography.titleLarge, color = accent, fontWeight = FontWeight.ExtraBold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

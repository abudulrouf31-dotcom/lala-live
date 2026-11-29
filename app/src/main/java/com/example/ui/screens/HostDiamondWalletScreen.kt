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
    onBack: () -> Unit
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
    val approvedWithdrawals = withdrawals.filter { it.status == "approved" || it.status == "paid" }
    val pendingWithdrawals = withdrawals.filter { it.status == "pending" }
    val rejectedWithdrawals = withdrawals.filter { it.status == "rejected" }

    var selectedTab by remember { mutableIntStateOf(0) }
    var amountText by remember { mutableStateOf("") }
    var payoutMethod by remember { mutableStateOf("Bank Transfer") }
    var accountHint by remember { mutableStateOf("") }
    val payoutMethods = listOf("Bank Transfer", "JazzCash", "EasyPaisa", "USDT (TRC20)", "PayPal")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Host Withdrawal Diamond Wallet", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("host_diamond_wallet_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
                                text = "AVAILABLE WITHDRAWAL DIAMONDS",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFFE6A3),
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.White.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "70% Gift Rate",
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
                    }
                }
            }

            // 2. Withdrawal Status Summary Counters
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusCounterCard("Approved / Paid", "${approvedWithdrawals.size}", brand.emerald, Modifier.weight(1f))
                    StatusCounterCard("Pending", "${pendingWithdrawals.size}", brand.amber, Modifier.weight(1f))
                    StatusCounterCard("Rejected", "${rejectedWithdrawals.size}", MaterialTheme.colorScheme.error, Modifier.weight(1f))
                }
            }

            // 3. Request Diamond Withdrawal Card
            item {
                LalaCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Request Diamond Withdrawal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "Minimum withdrawal: $minWithdrawalDiamonds Diamonds. Rejected requests are refunded automatically to your diamond balance.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(payoutMethods) { m ->
                            FilterChip(
                                selected = payoutMethod == m,
                                onClick = { payoutMethod = m },
                                label = { Text(m) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter(Char::isDigit) },
                        label = { Text("Diamonds to Withdraw (Avail: $availableDiamonds)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("diamond_withdraw_amount")
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = accountHint,
                        onValueChange = { accountHint = it },
                        label = { Text("Payout Account / Wallet Address / Number") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("diamond_withdraw_account")
                    )
                    Spacer(Modifier.height(10.dp))
                    val parsedAmt = amountText.toLongOrNull() ?: 0L
                    Button(
                        onClick = {
                            if (parsedAmt >= minWithdrawalDiamonds && accountHint.trim().length >= 3) {
                                onRequestWithdrawal(parsedAmt, payoutMethod, accountHint.trim())
                                amountText = ""
                                accountHint = ""
                            }
                        },
                        enabled = parsedAmt >= minWithdrawalDiamonds && parsedAmt <= availableDiamonds && accountHint.trim().length >= 3,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("diamond_withdraw_submit")
                    ) {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Submit Withdrawal Request", fontWeight = FontWeight.Bold)
                    }
                }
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
                        val statusColor = when (w.status) {
                            "paid", "approved" -> brand.emerald
                            "rejected" -> MaterialTheme.colorScheme.error
                            else -> brand.amber
                        }
                        LalaCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${w.payoutMethod} • ${w.accountHint}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("Request ID: ${w.id.take(12)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${w.amountPoints} 💎", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = statusColor.copy(alpha = 0.16f),
                                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            w.status.uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = statusColor,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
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

package com.example.ui.agent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.commission.AgencyCommissionConfig
import com.example.data.commission.AgencyMonthlyPerformance
import com.example.data.commission.HostMonthlyPerformance
import com.example.data.commission.MonthlyCommissionEngine
import java.text.NumberFormat
import java.util.Locale

private val TierBgDark = Color(0xFF0A0F1E)
private val TierCardDark = Color(0xFF121A2F)
private val TierGold = Color(0xFFF5C451)
private val TierEmerald = Color(0xFF22C55E)
private val TierAmber = Color(0xFFF59E0B)
private val TierCyan = Color(0xFF38BDF8)
private val TierTextMuted = Color(0xFF94A3B8)

private fun fmtTierCoins(value: Long): String = NumberFormat.getNumberInstance(Locale.US).format(value)

/**
 * Reusable Agency Monthly Tier & Host Performance card displayed inside the Agency/Agent Dashboard.
 * Shows live tier progress (4% -> 8% -> 12% -> 16% -> 20%), remaining coins to next target,
 * registered host breakdown, and a Direct 70/30 Coin Send action.
 */
@Composable
fun AgencyMonthlyTierPerformanceCard(
    agencyName: String,
    agencyIdCode: String,
    monthKey: String,
    config: AgencyCommissionConfig,
    performance: AgencyMonthlyPerformance?,
    hosts: List<HostMonthlyPerformance>,
    onDirectSendCoins: ((receiverUid: String, receiverName: String, coins: Long) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val eligibleCoins = performance?.eligibleHostCoins ?: hosts.sumOf { it.eligibleCoins }
    val calc = remember(eligibleCoins, config, performance?.adjustedAmount, performance?.paidCommission) {
        MonthlyCommissionEngine.calculateAgencyMonthlyCommission(
            eligibleCoins = eligibleCoins,
            config = config,
            adjustmentsTotal = performance?.adjustedAmount ?: 0L,
            paidCommission = performance?.paidCommission ?: 0L
        )
    }
    var showDirectSendDialog by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = TierCardDark),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, TierGold.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier
                .background(Brush.verticalGradient(listOf(Color(0xFF1A2242), TierCardDark)))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.TrendingUp, contentDescription = null, tint = TierGold, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Monthly Agency Commission ($monthKey)",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                    Text(
                        text = "$agencyName • ID: ${agencyIdCode.ifBlank { "Active" }}",
                        color = TierTextMuted,
                        fontSize = 11.sp
                    )
                }
                Surface(color = TierGold.copy(alpha = 0.2f), shape = RoundedCornerShape(10.dp)) {
                    Text(
                        text = "${calc.resolvedTier.currentTier.ratePercent}% TIER",
                        color = TierGold,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "Eligible Host Coins: ${fmtTierCoins(eligibleCoins)}",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                    Text(
                        text = if (calc.resolvedTier.nextTier != null) {
                            "${fmtTierCoins(calc.resolvedTier.remainingCoinsToNextTier)} to ${calc.resolvedTier.nextTier.ratePercent}%"
                        } else {
                            "Max 20% Tier Reached"
                        },
                        color = TierCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                LinearProgressIndicator(
                    progress = { calc.resolvedTier.progressFraction.coerceIn(0.02f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp)
                        .clip(RoundedCornerShape(6.dp)),
                    color = TierGold,
                    trackColor = TierBgDark
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TierMiniStatChip("Est. Comm", fmtTierCoins(calc.grossCommission), TierGold, Modifier.weight(1f))
                TierMiniStatChip("Pending", fmtTierCoins(calc.pendingCommission), TierAmber, Modifier.weight(1f))
                TierMiniStatChip("Paid", fmtTierCoins(calc.paidCommission), TierEmerald, Modifier.weight(1f))
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val activeHosts = performance?.activeHostCount ?: hosts.count { it.active }
                val totalHosts = performance?.totalHostCount ?: hosts.size
                TierMiniStatChip("Active Hosts", "$activeHosts / $totalHosts", TierCyan, Modifier.weight(1f))
                TierMiniStatChip("Direct Formula", "10 Coins -> 7 Pts (70%)", TierEmerald, Modifier.weight(1.3f))
            }

            if (hosts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Top Hosts This Month", color = TierGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    hosts.take(4).forEach { h ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(TierBgDark)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${h.hostName.ifBlank { h.hostUid.take(8) }} (${if (h.active) "Active" else "Inactive"})",
                                color = Color.White,
                                fontSize = 12.sp
                            )
                            Text("${fmtTierCoins(h.eligibleCoins)} coins", color = TierGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            if (onDirectSendCoins != null) {
                OutlinedButton(
                    onClick = { showDirectSendDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("agency_direct_send_70_30_button")
                ) {
                    Icon(Icons.Default.Send, contentDescription = "Direct Coin Send", tint = TierGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Direct Coin Send (70/30 Formula)", color = TierGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }

    if (showDirectSendDialog && onDirectSendCoins != null) {
        var recipientUid by remember { mutableStateOf("") }
        var recipientName by remember { mutableStateOf("") }
        var coinsStr by remember { mutableStateOf("1000") }
        val previewAmt = coinsStr.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
        val previewSplit = MonthlyCommissionEngine.computeDirectSendSplit(previewAmt, 70, 30)

        AlertDialog(
            onDismissRequest = { showDirectSendDialog = false },
            containerColor = TierCardDark,
            title = { Text("Direct Coin Send (70% Receiving)", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Receiver receives 70% withdrawal points (${fmtTierCoins(previewSplit.receiverWithdrawalPoints)} pts); 30% platform share (${fmtTierCoins(previewSplit.platformShareCoins)} coins).",
                        color = TierEmerald,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = recipientUid,
                        onValueChange = { recipientUid = it.trim() },
                        label = { Text("Recipient Firebase UID") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = recipientName,
                        onValueChange = { recipientName = it },
                        label = { Text("Recipient Display Name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = coinsStr,
                        onValueChange = { coinsStr = it.filter(Char::isDigit) },
                        label = { Text("Coins to Send") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = coinsStr.toLongOrNull() ?: 0L
                        if (recipientUid.isNotBlank() && amt > 0L) {
                            onDirectSendCoins(recipientUid, recipientName.ifBlank { "Host" }, amt)
                            showDirectSendDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TierGold)
                ) { Text("Send Coins", color = Color.Black, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDirectSendDialog = false }) { Text("Cancel", color = TierTextMuted) }
            }
        )
    }
}

@Composable
private fun TierMiniStatChip(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(TierBgDark)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, color = TierTextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = valueColor, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

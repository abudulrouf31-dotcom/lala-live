package com.example.ui.enterprise

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.commission.AgencyCommissionConfig
import com.example.data.commission.AgencyCommissionStatement
import com.example.data.commission.AgencyCommissionTier
import com.example.data.commission.MonthlyCommissionEngine
import com.example.viewmodel.CommissionUiState
import java.util.Locale

@Composable
internal fun CommissionReportsAndPayoutsTab(
    state: CommissionUiState,
    isCeo: Boolean,
    adminName: String,
    onStatusFilter: (String) -> Unit,
    onTierFilter: (Int?) -> Unit,
    onSearchChanged: (String) -> Unit,
    onApprove: (String, String) -> Unit,
    onMarkPaid: (String, String, String) -> Unit,
    onAdjustOrReverse: (String, Long, Boolean, String) -> Unit,
    onExportCsv: (List<AgencyCommissionStatement>) -> Unit,
    onExportPdf: (List<AgencyCommissionStatement>) -> Unit
) {
    var payDialogTarget by remember { mutableStateOf<AgencyCommissionStatement?>(null) }
    var adjustDialogTarget by remember { mutableStateOf<AgencyCommissionStatement?>(null) }
    var reverseDialogTarget by remember { mutableStateOf<AgencyCommissionStatement?>(null) }

    val q = state.searchQuery.trim().lowercase(Locale.US)
    val filtered = remember(state.agencyStatements, state.statusFilter, state.tierFilterPercent, q) {
        state.agencyStatements.filter { s ->
            val matchStatus = state.statusFilter == "all" || s.status.equals(state.statusFilter, ignoreCase = true)
            val matchTier = state.tierFilterPercent == null || s.commissionRatePercent == state.tierFilterPercent
            val matchSearch = q.isBlank() ||
                s.agencyName.lowercase(Locale.US).contains(q) ||
                s.agencyIdCode.lowercase(Locale.US).contains(q) ||
                s.agencyUid.lowercase(Locale.US).contains(q) ||
                s.statementRef.lowercase(Locale.US).contains(q)
            matchStatus && matchTier && matchSearch
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { onExportCsv(filtered) },
                    enabled = filtered.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = CommEmerald),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("commission_export_csv_button")
                ) {
                    Icon(Icons.Default.Download, contentDescription = "Export CSV", tint = Color.Black, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export CSV", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Button(
                    onClick = { onExportPdf(filtered) },
                    enabled = filtered.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = CommGold),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("commission_export_pdf_button")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = "Export PDF", tint = Color.Black, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export PDF", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }

        // Status Filter Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("all", "open", "pending", "approved", "paid", "reversed").forEach { st ->
                    FilterChip(
                        selected = state.statusFilter == st,
                        onClick = { onStatusFilter(st) },
                        label = { Text(st.uppercase(Locale.US), fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CommViolet,
                            selectedLabelColor = Color.White,
                            containerColor = CommCardDark,
                            labelColor = CommTextMuted
                        )
                    )
                }
            }
        }

        // Tier Filter Row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tierOptions: List<Int?> = listOf(null, 4, 8, 12, 16, 20)
                tierOptions.forEach { pct ->
                    FilterChip(
                        selected = state.tierFilterPercent == pct,
                        onClick = { onTierFilter(pct) },
                        label = { Text(if (pct == null) "ALL TIERS" else "$pct% TIER", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CommGold,
                            selectedLabelColor = Color.Black,
                            containerColor = CommCardDark,
                            labelColor = CommTextMuted
                        )
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                DarkSectionCard(title = "Agency Monthly Statements (${state.selectedMonthKey})") {
                    Text(
                        text = "No monthly statements match the selected filters. Tap 'Sync Month' to generate statements from real Firebase data.",
                        color = CommTextMuted,
                        fontSize = 12.sp
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { stmt ->
                AgencyStatementCard(
                    stmt = stmt,
                    isCeo = isCeo,
                    onApprove = { onApprove(stmt.id, "Approved by $adminName") },
                    onPayClick = { payDialogTarget = stmt },
                    onAdjustClick = { adjustDialogTarget = stmt },
                    onReverseClick = { reverseDialogTarget = stmt }
                )
            }
        }

        // Recent Payment & Adjustment Audit History
        if (state.payments.isNotEmpty()) {
            item {
                DarkSectionCard(title = "Idempotent Commission Payments (${state.payments.size})") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.payments.take(15).forEach { pay ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CommBgDark)
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${pay.agencyName} (${pay.monthKey})", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                    Text("Ref: ${pay.paymentRef} • Paid by ${pay.paidByName}", color = CommTextMuted, fontSize = 10.sp)
                                }
                                Text("+${fmtCoins(pay.amount)}", color = CommEmerald, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }

        if (state.adjustments.isNotEmpty()) {
            item {
                DarkSectionCard(title = "Audited Adjustments & Reversals (${state.adjustments.size})") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.adjustments.take(15).forEach { adj ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CommBgDark)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "${adj.adjustmentType.uppercase(Locale.US)} • ${adj.agencyName}",
                                        color = if (adj.adjustmentType == "reversal") CommRose else CommAmber,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        "Delta: ${if (adj.deltaAmount >= 0) "+" else ""}${fmtCoins(adj.deltaAmount)}",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                                Text(
                                    "Orig: ${fmtCoins(adj.originalAmount)} -> Adj: ${fmtCoins(adj.adjustedAmount)} • Ref: ${adj.transactionRef}",
                                    color = CommTextMuted,
                                    fontSize = 11.sp
                                )
                                Text("Reason: ${adj.reason} (by ${adj.adminName})", color = CommTextMuted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    // Mark Paid Dialog
    payDialogTarget?.let { stmt ->
        var paymentRef by remember(stmt.id) { mutableStateOf("PAY-${stmt.monthKey}-${stmt.agencyIdCode.ifBlank { stmt.agencyUid.take(6) }}") }
        var note by remember(stmt.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { payDialogTarget = null },
            containerColor = CommCardDark,
            title = { Text("Confirm Commission Payout", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Pay ${fmtCoins(stmt.pendingAmount)} pending commission to ${stmt.agencyName} (${stmt.monthKey})? Duplicate payouts are strictly blocked.",
                        color = CommTextMuted,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = paymentRef,
                        onValueChange = { paymentRef = it },
                        label = { Text("Payment Reference ID") },
                        singleLine = true,
                        colors = darkFieldColors()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Audit Note (optional)") },
                        singleLine = true,
                        colors = darkFieldColors()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onMarkPaid(stmt.id, paymentRef, note)
                        payDialogTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CommEmerald)
                ) { Text("Mark Paid", color = Color.Black, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { payDialogTarget = null }) { Text("Cancel", color = CommTextMuted) }
            }
        )
    }

    // Adjust Commission Dialog
    adjustDialogTarget?.let { stmt ->
        var deltaText by remember(stmt.id) { mutableStateOf("") }
        var reason by remember(stmt.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adjustDialogTarget = null },
            containerColor = CommCardDark,
            title = { Text("Audited Commission Adjustment", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Agency: ${stmt.agencyName} • Current Net: ${fmtCoins(stmt.netCommission)}", color = CommTextMuted, fontSize = 12.sp)
                    OutlinedTextField(
                        value = deltaText,
                        onValueChange = { deltaText = it },
                        label = { Text("Delta Amount (e.g. +5000 or -5000)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = darkFieldColors()
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Mandatory Audit Reason (>= 4 chars)") },
                        colors = darkFieldColors()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val delta = deltaText.trim().toLongOrNull() ?: 0L
                        if (delta != 0L && reason.trim().length >= 4) {
                            onAdjustOrReverse(stmt.id, delta, false, reason)
                            adjustDialogTarget = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CommAmber)
                ) { Text("Apply Adjustment", color = Color.Black, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { adjustDialogTarget = null }) { Text("Cancel", color = CommTextMuted) }
            }
        )
    }

    // Reversal Dialog
    reverseDialogTarget?.let { stmt ->
        var reason by remember(stmt.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reverseDialogTarget = null },
            containerColor = CommCardDark,
            title = { Text("Create Audited Reversal", color = CommRose, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "This creates a separate audited reversal entry for ${stmt.agencyName} (${fmtCoins(stmt.netCommission)}) while preserving full financial history.",
                        color = CommTextMuted,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Mandatory Reversal Reason (>= 4 chars)") },
                        colors = darkFieldColors()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (reason.trim().length >= 4) {
                            onAdjustOrReverse(stmt.id, -stmt.netCommission, true, reason)
                            reverseDialogTarget = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CommRose)
                ) { Text("Reverse Statement", color = Color.White, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { reverseDialogTarget = null }) { Text("Cancel", color = CommTextMuted) }
            }
        )
    }
}

@Composable
private fun AgencyStatementCard(
    stmt: AgencyCommissionStatement,
    isCeo: Boolean,
    onApprove: () -> Unit,
    onPayClick: () -> Unit,
    onAdjustClick: () -> Unit,
    onReverseClick: () -> Unit
) {
    val statusColor = when (stmt.status.lowercase(Locale.US)) {
        "paid" -> CommEmerald
        "approved" -> CommCyan
        "reversed" -> CommRose
        else -> CommAmber
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = CommCardDark),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CommCardBorder, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stmt.agencyName.ifBlank { stmt.agencyUid }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("${stmt.statementRef} • ${stmt.monthKey} • ${stmt.achievedTierLabel}", color = CommTextMuted, fontSize = 11.sp)
                }
                Surface(color = statusColor.copy(alpha = 0.2f), shape = RoundedCornerShape(8.dp)) {
                    Text(
                        stmt.status.uppercase(Locale.US),
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniStatChip("Eligible Coins", fmtCoins(stmt.totalEligibleCoins), Color.White, Modifier.weight(1f))
                MiniStatChip("Gross (${stmt.commissionRatePercent}%)", fmtCoins(stmt.grossCommission), CommGold, Modifier.weight(1f))
                MiniStatChip("Adj", fmtCoins(stmt.adjustmentsTotal), CommAmber, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniStatChip("Net Comm", fmtCoins(stmt.netCommission), CommViolet, Modifier.weight(1f))
                MiniStatChip("Pending", fmtCoins(stmt.pendingAmount), CommAmber, Modifier.weight(1f))
                MiniStatChip("Paid", fmtCoins(stmt.paidAmount), CommEmerald, Modifier.weight(1f))
            }

            if (stmt.paymentRefId.isNotBlank()) {
                Text("Payment Ref: ${stmt.paymentRefId}", color = CommEmerald, fontSize = 11.sp)
            }

            if (isCeo) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (stmt.status != "approved" && stmt.status != "paid" && stmt.status != "reversed") {
                        OutlinedButton(
                            onClick = onApprove,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Approve", tint = CommCyan, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Approve", color = CommCyan, fontSize = 11.sp)
                        }
                    }
                    if (stmt.status != "paid" && stmt.status != "reversed" && stmt.pendingAmount > 0L) {
                        Button(
                            onClick = onPayClick,
                            colors = ButtonDefaults.buttonColors(containerColor = CommEmerald),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Mark Paid", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                    OutlinedButton(
                        onClick = onAdjustClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Adjust commission", tint = CommAmber, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Adjust", color = CommAmber, fontSize = 11.sp)
                    }
                    if (stmt.status != "reversed") {
                        OutlinedButton(
                            onClick = onReverseClick,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = "Reverse commission", tint = CommRose, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CommissionSettingsAndAuditTab(
    state: CommissionUiState,
    isCeo: Boolean,
    onSaveConfig: (AgencyCommissionConfig, String) -> Unit
) {
    val cfg = state.config
    var defaultRateStr by remember(cfg.version) { mutableStateOf(cfg.defaultRatePercent.toString()) }
    var timezoneStr by remember(cfg.version) { mutableStateOf(cfg.timezoneId) }
    var auditReason by remember { mutableStateOf("") }
    var previewCoinsStr by remember { mutableStateOf("2000000") }
    var directSendPreviewStr by remember { mutableStateOf("1000") }

    // Team Role Rates editable strings
    var bdRateStr by remember(cfg.version) { mutableStateOf(cfg.teamRoleRates["bd_staff"]?.toString() ?: "") }
    var adminRateStr by remember(cfg.version) { mutableStateOf(cfg.teamRoleRates["admin"]?.toString() ?: "") }
    var superAdminRateStr by remember(cfg.version) { mutableStateOf(cfg.teamRoleRates["super_admin"]?.toString() ?: "") }

    val editableTiers = remember(cfg.version) {
        mutableStateListOf<AgencyCommissionTier>().apply {
            addAll(cfg.tiers.ifEmpty { AgencyCommissionConfig.defaultAgencyCommissionTiers() })
        }
    }

    val draftConfig = AgencyCommissionConfig(
        id = "current",
        defaultRatePercent = defaultRateStr.toIntOrNull()?.coerceIn(0, 100) ?: 4,
        tiers = editableTiers.toList(),
        timezoneId = timezoneStr.trim().ifBlank { "UTC" },
        version = cfg.version,
        effectiveFromMillis = System.currentTimeMillis(),
        teamRoleRates = buildMap {
            bdRateStr.toIntOrNull()?.takeIf { it in 0..100 }?.let { put("bd_staff", it) }
            adminRateStr.toIntOrNull()?.takeIf { it in 0..100 }?.let { put("admin", it) }
            superAdminRateStr.toIntOrNull()?.takeIf { it in 0..100 }?.let { put("super_admin", it) }
        }
    )

    val previewCoins = previewCoinsStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
    val previewCalc = MonthlyCommissionEngine.calculateAgencyMonthlyCommission(previewCoins, draftConfig)
    val directCoins = directSendPreviewStr.toLongOrNull()?.coerceAtLeast(1L) ?: 1000L
    val directSplit = MonthlyCommissionEngine.computeDirectSendSplit(directCoins, 70, 30)

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Live Interactive Preview Calculator
        item {
            DarkSectionCard(title = "Interactive Commission & 70/30 Preview Calculator") {
                OutlinedTextField(
                    value = previewCoinsStr,
                    onValueChange = { previewCoinsStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Simulate Agency Monthly Eligible Host Coins") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = darkFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("commission_preview_coins_input")
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniStatChip("Achieved Tier", "${previewCalc.resolvedTier.currentTier.ratePercent}% (${previewCalc.resolvedTier.currentTier.label})", CommGold, Modifier.weight(1f))
                    MiniStatChip("Agency Commission", fmtCoins(previewCalc.grossCommission), CommEmerald, Modifier.weight(1f))
                }
                Text(
                    text = if (previewCalc.resolvedTier.nextTier != null) {
                        "Remaining to ${previewCalc.resolvedTier.nextTier.label}: ${fmtCoins(previewCalc.resolvedTier.remainingCoinsToNextTier)} coins"
                    } else {
                        "Maximum configured tier achieved."
                    },
                    color = CommCyan,
                    fontSize = 11.sp
                )

                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = directSendPreviewStr,
                    onValueChange = { directSendPreviewStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Simulate Direct Coin Send (70/30 Formula)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = darkFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniStatChip("Receiver (70%)", "${fmtCoins(directSplit.receiverWithdrawalPoints)} Withdrawal Pts", CommEmerald, Modifier.weight(1f))
                    MiniStatChip("Platform (30%)", "${fmtCoins(directSplit.platformShareCoins)} Coins", CommViolet, Modifier.weight(1f))
                }
            }
        }

        // Agency Tier Editor (CEO-Only)
        item {
            DarkSectionCard(title = "Agency Commission Tiers (Config v${cfg.version})") {
                Text(
                    text = "Only CEO can modify tiers. Saving applies to active/future periods and never silently alters historical closed statements.",
                    color = CommTextMuted,
                    fontSize = 11.sp
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = defaultRateStr,
                        onValueChange = { if (isCeo) defaultRateStr = it.filter(Char::isDigit).take(3) },
                        label = { Text("Default %") },
                        enabled = isCeo,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = timezoneStr,
                        onValueChange = { if (isCeo) timezoneStr = it },
                        label = { Text("Timezone (e.g. UTC)") },
                        enabled = isCeo,
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.weight(1.4f)
                    )
                }

                editableTiers.forEachIndexed { idx, tier ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CommBgDark)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Tier ${idx + 1}: ${tier.label}", color = CommGold, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Switch(
                                checked = tier.enabled,
                                onCheckedChange = { checked ->
                                    if (isCeo) editableTiers[idx] = tier.copy(enabled = checked)
                                },
                                enabled = isCeo
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = tier.minCoins.toString(),
                                onValueChange = { raw ->
                                    if (isCeo) {
                                        val v = raw.filter(Char::isDigit).toLongOrNull() ?: 0L
                                        editableTiers[idx] = tier.copy(minCoins = v)
                                    }
                                },
                                label = { Text("Min Coins") },
                                enabled = isCeo,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                colors = darkFieldColors(),
                                modifier = Modifier.weight(1.4f)
                            )
                            OutlinedTextField(
                                value = tier.ratePercent.toString(),
                                onValueChange = { raw ->
                                    if (isCeo) {
                                        val v = raw.filter(Char::isDigit).toIntOrNull()?.coerceIn(0, 100) ?: 0
                                        editableTiers[idx] = tier.copy(ratePercent = v)
                                    }
                                },
                                label = { Text("Rate %") },
                                enabled = isCeo,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                colors = darkFieldColors(),
                                modifier = Modifier.weight(0.8f)
                            )
                        }
                    }
                }

                if (isCeo) {
                    OutlinedButton(
                        onClick = {
                            editableTiers.add(
                                AgencyCommissionTier(
                                    tierId = "tier_custom_${editableTiers.size + 1}",
                                    label = "Custom Tier",
                                    minCoins = (editableTiers.maxOfOrNull { it.minCoins } ?: 0L) + 10_000_000L,
                                    ratePercent = 22,
                                    enabled = true
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add tier", tint = CommCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add New Tier", color = CommCyan, fontSize = 12.sp)
                    }
                }
            }
        }

        // Separate Team Commission Role Rates
        item {
            DarkSectionCard(title = "Separate Team Commission Role Rates (%)") {
                Text(
                    text = "Leave blank if a role does not receive separate team commission. Only explicitly configured percentages are applied.",
                    color = CommTextMuted,
                    fontSize = 11.sp
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bdRateStr,
                        onValueChange = { if (isCeo) bdRateStr = it.filter(Char::isDigit).take(2) },
                        label = { Text("BD Staff %") },
                        enabled = isCeo,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = adminRateStr,
                        onValueChange = { if (isCeo) adminRateStr = it.filter(Char::isDigit).take(2) },
                        label = { Text("Admin %") },
                        enabled = isCeo,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = superAdminRateStr,
                        onValueChange = { if (isCeo) superAdminRateStr = it.filter(Char::isDigit).take(2) },
                        label = { Text("Super Adm %") },
                        enabled = isCeo,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (isCeo) {
                    OutlinedTextField(
                        value = auditReason,
                        onValueChange = { auditReason = it },
                        label = { Text("Audit Log Note for Saving Settings") },
                        singleLine = true,
                        colors = darkFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onSaveConfig(draftConfig, auditReason) },
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = CommGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("commission_save_settings_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Save settings", tint = Color.Black, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save Commission Settings", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Commission Audit Trail
        item {
            DarkSectionCard(title = "Commission Audit Trail (${state.auditLogs.size})") {
                if (state.auditLogs.isEmpty()) {
                    Text("No commission audit events recorded yet.", color = CommTextMuted, fontSize = 12.sp)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.auditLogs.take(20).forEach { log ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CommBgDark)
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    "${log.actionType} • ${log.adminName}",
                                    color = CommGold,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                                Text("${log.previousValue} -> ${log.newValue}", color = Color.White, fontSize = 11.sp)
                                Text("Reason: ${log.reason}", color = CommTextMuted, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun darkFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CommGold,
    unfocusedBorderColor = CommCardBorder,
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedLabelColor = CommGold,
    unfocusedLabelColor = CommTextMuted,
    focusedContainerColor = CommBgDark,
    unfocusedContainerColor = CommBgDark
)

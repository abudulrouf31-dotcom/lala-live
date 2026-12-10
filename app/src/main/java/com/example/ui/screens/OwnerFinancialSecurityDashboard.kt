package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.security.FinancialFreezeRecord
import com.example.data.security.FinancialInvestigationCase
import com.example.data.security.FraudInvestigationCategory
import com.example.data.security.OwnerFinancialAuditLog
import com.example.data.security.SuspiciousTransactionAlert
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Owner-only Fraud Investigation Dashboard:
 * - Automated Suspicious Transaction Alerts (Human Review Required, never auto-guilty)
 * - Frozen Accounts list
 * - Pending / Under Review / Completed Investigations with private evidence & filters
 */
@Composable
internal fun OwnerFraudDashboardSubTab(
    freezeRecords: List<FinancialFreezeRecord>,
    investigations: List<FinancialInvestigationCase>,
    suspiciousAlerts: List<SuspiciousTransactionAlert>,
    busy: Boolean,
    numFmt: NumberFormat,
    onInspectAccount: (String) -> Unit,
    onScanSuspicious: () -> Unit,
    onUpdateAlertStatus: (alertId: String, newStatus: String) -> Unit,
    onUpdateCase: (caseId: String, newStatus: String, notes: String, evidenceUrls: List<String>, reason: String) -> Unit
) {
    var filterQuery by remember { mutableStateOf("") }
    var filterAccountType by remember { mutableStateOf("ALL") }
    var filterStatus by remember { mutableStateOf("ALL") }
    var filterCategory by remember { mutableStateOf("ALL") }
    var filterDateDays by remember { mutableStateOf(0) } // 0=All, 1=24h, 7=7d, 30=30d
    var editingCase by remember { mutableStateOf<FinancialInvestigationCase?>(null) }

    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    val nowMs = System.currentTimeMillis()
    val minTimeMs = if (filterDateDays > 0) nowMs - filterDateDays * 86_400_000L else 0L

    val activeFreezes = remember(freezeRecords) {
        freezeRecords.filter { it.status in setOf("active", "partially_unfrozen") }
    }
    val pendingAlerts = remember(suspiciousAlerts) {
        suspiciousAlerts.filter { it.reviewStatus in setOf("pending_review", "under_review") }
    }
    val filteredCases = remember(investigations, filterQuery, filterAccountType, filterStatus, filterCategory, minTimeMs) {
        val q = filterQuery.trim().lowercase(Locale.US)
        investigations.filter { c ->
            (q.isEmpty() || c.targetAppId.lowercase(Locale.US).contains(q) ||
                c.targetName.lowercase(Locale.US).contains(q) ||
                c.caseId.lowercase(Locale.US).contains(q) ||
                c.relatedTransactionId.lowercase(Locale.US).contains(q)) &&
                (filterAccountType == "ALL" || c.targetAccountType.equals(filterAccountType, ignoreCase = true)) &&
                (filterStatus == "ALL" || c.status.equals(filterStatus, ignoreCase = true)) &&
                (filterCategory == "ALL" || c.category.equals(filterCategory, ignoreCase = true)) &&
                (minTimeMs == 0L || c.createdAtMillis >= minTimeMs)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("owner_fraud_dashboard_list"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // KPI Summary
        item(key = "fraud_kpis") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricPill("Frozen Holds", activeFreezes.size.toString(), AdminCrimson, Modifier.weight(1f))
                MetricPill("Open Cases", investigations.count { it.status in setOf("pending", "under_review") }.toString(), AdminGold, Modifier.weight(1f))
                MetricPill("Risk Alerts", pendingAlerts.size.toString(), AdminPurple, Modifier.weight(1f))
            }
        }

        // Automated Suspicious Activity Scanner (Human Review Required)
        item(key = "suspicious_scanner") {
            SecurityCard(title = "Suspicious Activity Review Queue (Human Review Required)") {
                Text(
                    "Automated risk flags highlight unusual patterns for manual Owner review. Flags are advisory only and never automatically mark any account guilty.",
                    color = AdminMuted,
                    fontSize = 11.sp
                )
                Button(
                    onClick = onScanSuspicious,
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColors(containerColor = AdminGold, contentColor = AdminBg),
                    modifier = Modifier.fillMaxWidth().testTag("owner_scan_suspicious_btn")
                ) {
                    Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Scan Recent Ledger for Risk Alerts", fontWeight = FontWeight.ExtraBold)
                }
                if (suspiciousAlerts.isEmpty()) {
                    Text("No suspicious transaction alerts flagged yet.", color = AdminMuted, fontSize = 11.sp)
                } else {
                    suspiciousAlerts.take(8).forEach { alert ->
                        Surface(
                            color = AdminBg,
                            border = BorderStroke(1.dp, if (alert.severity == "high") AdminCrimson else AdminBorder),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        "${alert.severity.uppercase(Locale.US)} • ${alert.assetType} ${numFmt.format(alert.amount)}",
                                        color = if (alert.severity == "high") AdminCrimson else AdminGold,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp
                                    )
                                    Text(alert.reviewStatus.uppercase(Locale.US), color = AdminMuted, fontSize = 10.sp)
                                }
                                Text(alert.summary, color = Color.White, fontSize = 11.sp)
                                Text("Tx: ${alert.txId} • Target: ${alert.targetName} (${alert.targetUid.take(12)})", color = AdminMuted, fontSize = 10.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { onInspectAccount(alert.targetUid) }, border = BorderStroke(1.dp, AdminGold)) {
                                        Text("Inspect", color = AdminGold, fontSize = 10.sp)
                                    }
                                    OutlinedButton(onClick = { onUpdateAlertStatus(alert.alertId, "cleared") }, border = BorderStroke(1.dp, AdminEmerald)) {
                                        Text("Clear", color = AdminEmerald, fontSize = 10.sp)
                                    }
                                    OutlinedButton(onClick = { onUpdateAlertStatus(alert.alertId, "escalated") }, border = BorderStroke(1.dp, AdminCrimson)) {
                                        Text("Escalate", color = AdminCrimson, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Frozen Accounts List
        if (activeFreezes.isNotEmpty()) {
            item(key = "active_freezes_card") {
                SecurityCard(title = "Active Frozen Accounts (${activeFreezes.size})") {
                    activeFreezes.take(10).forEach { frz ->
                        Surface(
                            color = AdminBg,
                            border = BorderStroke(1.dp, AdminCrimson.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${frz.targetName} (ID ${frz.targetAppId})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text("${frz.freezeMode} • Coins: ${numFmt.format(frz.frozenCoinsAmount)} • Diamonds: ${numFmt.format(frz.frozenDiamondsAmount)}", color = AdminGold, fontSize = 10.sp)
                                    Text("Reason: ${frz.reason}", color = AdminMuted, fontSize = 10.sp)
                                }
                                OutlinedButton(onClick = { onInspectAccount(frz.targetUid) }, border = BorderStroke(1.dp, AdminGold)) {
                                    Text("Manage", color = AdminGold, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Investigation Filters
        item(key = "investigation_filters") {
            SecurityCard(title = "Fraud Investigation Cases (${filteredCases.size})") {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    label = { Text("Filter by ID, Case ID, Name, or Tx ID") },
                    singleLine = true,
                    colors = ownerFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("ALL", "pending", "under_review", "completed", "dismissed")) { st ->
                        FilterChip(
                            selected = filterStatus == st,
                            onClick = { filterStatus = st },
                            label = { Text(st.uppercase(Locale.US), fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AdminPurple,
                                selectedLabelColor = Color.White,
                                containerColor = AdminBg,
                                labelColor = AdminMuted
                            )
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("ALL", "user", "host", "agent", "agency_owner", "coin_seller")) { t ->
                        FilterChip(
                            selected = filterAccountType == t,
                            onClick = { filterAccountType = t },
                            label = { Text(t.uppercase(Locale.US), fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AdminGold,
                                selectedLabelColor = AdminBg,
                                containerColor = AdminBg,
                                labelColor = AdminMuted
                            )
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(0 to "All Time", 1 to "24h", 7 to "7 Days", 30 to "30 Days")) { (days, lbl) ->
                        FilterChip(
                            selected = filterDateDays == days,
                            onClick = { filterDateDays = days },
                            label = { Text(lbl, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AdminEmerald,
                                selectedLabelColor = AdminBg,
                                containerColor = AdminBg,
                                labelColor = AdminMuted
                            )
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = filterCategory == "ALL",
                            onClick = { filterCategory = "ALL" },
                            label = { Text("ALL CATEGORIES", fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AdminCrimson,
                                selectedLabelColor = Color.White,
                                containerColor = AdminBg,
                                labelColor = AdminMuted
                            )
                        )
                    }
                    items(FraudInvestigationCategory.entries) { c ->
                        FilterChip(
                            selected = filterCategory == c.wireValue,
                            onClick = { filterCategory = c.wireValue },
                            label = { Text(c.label, fontSize = 10.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AdminCrimson,
                                selectedLabelColor = Color.White,
                                containerColor = AdminBg,
                                labelColor = AdminMuted
                            )
                        )
                    }
                }
            }
        }

        items(filteredCases, key = { it.caseId.ifBlank { it.id } }) { c ->
            Surface(
                color = AdminCardBg,
                border = BorderStroke(1.dp, AdminBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("${c.caseId} • ${c.status.uppercase(Locale.US)}", color = AdminGold, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                        Text(dateFmt.format(Date(c.createdAtMillis)), color = AdminMuted, fontSize = 10.sp)
                    }
                    Text("${c.targetName} (ID ${c.targetAppId} • ${c.targetAccountType})", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("Category: ${FraudInvestigationCategory.fromWire(c.category).label}", color = AdminCrimson, fontSize = 11.sp)
                    Text("Reason: ${c.reason}", color = AdminMuted, fontSize = 11.sp)
                    if (c.internalNotes.isNotBlank()) {
                        Text("Private Owner Notes: ${c.internalNotes}", color = Color(0xFFD8D4F2), fontSize = 11.sp)
                    }
                    if (c.privateEvidenceUrls.isNotEmpty()) {
                        Text("Private Evidence Attachments (${c.privateEvidenceUrls.size}): ${c.privateEvidenceUrls.joinToString(", ")}", color = AdminEmerald, fontSize = 10.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { editingCase = c }, border = BorderStroke(1.dp, AdminGold)) {
                            Icon(Icons.Default.Gavel, contentDescription = null, tint = AdminGold, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Update Case", color = AdminGold, fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = { onInspectAccount(c.targetUid) }, border = BorderStroke(1.dp, AdminPurple)) {
                            Text("Inspect Account", color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }

    editingCase?.let { c ->
        var nextStatus by remember(c.caseId) { mutableStateOf(c.status) }
        var notes by remember(c.caseId) { mutableStateOf(c.internalNotes) }
        var evInput by remember(c.caseId) { mutableStateOf(c.privateEvidenceUrls.joinToString("\n")) }
        var changeReason by remember(c.caseId) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editingCase = null },
            containerColor = AdminCardBg,
            title = { Text("Update Investigation ${c.caseId}", color = Color.White, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("pending", "under_review", "completed", "dismissed")) { st ->
                            FilterChip(
                                selected = nextStatus == st,
                                onClick = { nextStatus = st },
                                label = { Text(st.uppercase(Locale.US), fontSize = 10.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AdminGold,
                                    selectedLabelColor = AdminBg,
                                    containerColor = AdminBg,
                                    labelColor = AdminMuted
                                )
                            )
                        }
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Private Notes (Owner Only)") },
                        colors = ownerFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = evInput,
                        onValueChange = { evInput = it },
                        label = { Text("Private Evidence URLs (1 per line)") },
                        colors = ownerFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = changeReason,
                        onValueChange = { changeReason = it },
                        label = { Text("Mandatory Audit Reason") },
                        colors = ownerFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val urls = evInput.lines().map { it.trim() }.filter { it.isNotBlank() }
                        onUpdateCase(c.caseId, nextStatus, notes, urls, changeReason)
                        editingCase = null
                    },
                    enabled = changeReason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = AdminGold, contentColor = AdminBg)
                ) { Text("Save Case", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { editingCase = null }) { Text("Cancel", color = AdminMuted) } }
        )
    }
}

/**
 * Immutable Append-Only Owner Financial Security Audit History viewer.
 */
@Composable
internal fun OwnerFinancialAuditSubTab(
    auditLogs: List<OwnerFinancialAuditLog>,
    numFmt: NumberFormat
) {
    var search by remember { mutableStateOf("") }
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }

    val filtered = remember(auditLogs, search) {
        val q = search.trim().lowercase(Locale.US)
        if (q.isEmpty()) auditLogs
        else auditLogs.filter {
            it.actionType.lowercase(Locale.US).contains(q) ||
                it.targetAppId.lowercase(Locale.US).contains(q) ||
                it.targetUid.lowercase(Locale.US).contains(q) ||
                it.reason.lowercase(Locale.US).contains(q) ||
                it.relatedTransactionId.lowercase(Locale.US).contains(q) ||
                it.actionId.lowercase(Locale.US).contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("owner_audit_history_list"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "audit_hdr") {
            SecurityCard(title = "Immutable Owner Financial Security Audit Ledger (${filtered.size})") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = AdminEmerald, modifier = Modifier.size(16.dp))
                    Text(
                        "Append-only audit trail. Updates and deletions are permanently blocked at the database rules layer.",
                        color = AdminEmerald,
                        fontSize = 11.sp
                    )
                }
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search action, target ID, tx ID, or reason") },
                    singleLine = true,
                    colors = ownerFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        items(filtered, key = { it.actionId.ifBlank { it.id } }) { log ->
            Surface(
                color = AdminCardBg,
                border = BorderStroke(1.dp, AdminBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.History, contentDescription = null, tint = AdminGold, modifier = Modifier.size(15.dp))
                            Text(log.actionType.uppercase(Locale.US), color = AdminGold, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                        }
                        Text(dateFmt.format(Date(log.createdAtMillis)), color = AdminMuted, fontSize = 10.sp)
                    }
                    Text(
                        "Target ID: ${log.targetAppId.ifBlank { log.targetUid }} • Asset: ${log.assetType} • Amount: ${numFmt.format(log.amount)}",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    )
                    Text("Status: ${log.previousStatus} → ${log.newStatus}", color = AdminEmerald, fontSize = 10.sp)
                    Text("Reason: ${log.reason}", color = AdminMuted, fontSize = 11.sp)
                    if (log.relatedTransactionId.isNotBlank()) {
                        Text("Related Tx: ${log.relatedTransactionId}", color = AdminMuted, fontSize = 10.sp)
                    }
                    Text("Action ID: ${log.actionId} • Idempotency: ${log.idempotencyKey}", color = AdminMuted.copy(alpha = 0.75f), fontSize = 9.sp)
                }
            }
        }
    }
}

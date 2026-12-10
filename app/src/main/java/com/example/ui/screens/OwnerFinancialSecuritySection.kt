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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.security.FinancialFreezeMode
import com.example.data.security.FraudInvestigationCategory
import com.example.data.security.FreezeAmountMode
import com.example.data.security.OwnerFinancialSecurityEngine
import com.example.data.security.RecoveryWalletDestination
import com.example.data.security.UnfreezeOption
import com.example.viewmodel.OwnerFinancialSecurityViewModel
import java.text.NumberFormat
import java.util.Locale

private enum class OwnerSecuritySubTab(val label: String) {
    FREEZE_CONTROL("Freeze & Unfreeze"),
    RECOVERY_TRANSFER("Recovery & Generator"),
    FRAUD_DASHBOARD("Fraud Dashboard"),
    AUDIT_HISTORY("Audit History")
}

/**
 * Strictly Owner-only Financial Security Center inside Central Admin Config.
 * Never accessible by normal admins, agency owners, agents, coin sellers, or users.
 */
@Composable
fun OwnerFinancialSecuritySection(
    actorUid: String,
    isCeo: Boolean
) {
    if (!isCeo) {
        Surface(
            color = AdminCrimson.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, AdminCrimson),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .testTag("owner_security_access_denied")
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.Security, contentDescription = "Access Denied", tint = AdminCrimson)
                Column {
                    Text("Owner-Exclusive Access Required", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                    Text(
                        "Financial freeze, recovery, investigation evidence, and owner asset issuance are strictly restricted to the verified Application Owner.",
                        color = AdminMuted,
                        fontSize = 12.sp
                    )
                }
            }
        }
        return
    }

    val vm: OwnerFinancialSecurityViewModel = viewModel(key = "owner_fin_sec_$actorUid")
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val freezeRecords by vm.freezeRecords.collectAsStateWithLifecycle()
    val investigations by vm.investigationCases.collectAsStateWithLifecycle()
    val recoveries by vm.recoveryRecords.collectAsStateWithLifecycle()
    val pools by vm.recoveryPools.collectAsStateWithLifecycle()
    val suspiciousAlerts by vm.suspiciousAlerts.collectAsStateWithLifecycle()
    val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()

    var subTab by remember { mutableStateOf(OwnerSecuritySubTab.FREEZE_CONTROL) }
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    if (!uiState.isVerifiedOwner) {
        Surface(
            color = AdminCrimson.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, AdminCrimson),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Text(
                "Owner email verification required before executing privileged financial security operations.",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(16.dp)
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 820.dp)
            .testTag("owner_financial_security_root")
    ) {
        // Owner Security Header & Sub-Tabs
        Surface(
            color = AdminCardBg,
            border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.35f)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = AdminGold, modifier = Modifier.size(20.dp))
                    Text(
                        text = "OWNER FINANCIAL SECURITY CENTER",
                        color = AdminGold,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = AdminEmerald.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, AdminEmerald.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "VERIFIED OWNER",
                            color = AdminEmerald,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(OwnerSecuritySubTab.entries) { tab ->
                        FilterChip(
                            selected = subTab == tab,
                            onClick = { subTab = tab },
                            label = { Text(tab.label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AdminGold,
                                selectedLabelColor = AdminBg,
                                containerColor = AdminBg,
                                labelColor = AdminMuted
                            ),
                            modifier = Modifier.testTag("owner_sec_subtab_${tab.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Feedback / Error Banner
        val bannerMsg = uiState.errorMessage ?: uiState.statusMessage
        if (!bannerMsg.isNullOrBlank()) {
            val isErr = uiState.errorMessage != null
            Surface(
                color = (if (isErr) AdminCrimson else AdminEmerald).copy(alpha = 0.18f),
                border = BorderStroke(1.dp, if (isErr) AdminCrimson else AdminEmerald),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("owner_sec_feedback_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isErr) Icons.Default.Error else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (isErr) AdminCrimson else AdminEmerald,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(bannerMsg, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = vm::clearFeedback, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = AdminMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        when (subTab) {
            OwnerSecuritySubTab.FREEZE_CONTROL -> FreezeAndUnfreezeSubTab(
                vm = vm,
                selected = uiState.selectedAccount,
                recentLedger = uiState.selectedAccountLedger,
                freezeRecords = freezeRecords,
                searching = uiState.searching,
                busy = uiState.busy,
                numFmt = numFmt
            )
            OwnerSecuritySubTab.RECOVERY_TRANSFER -> RecoveryAndGeneratorSubTab(
                vm = vm,
                selected = uiState.selectedAccount,
                transferRecipient = uiState.transferRecipient,
                verifiedTx = uiState.verifiedTx,
                pools = pools,
                recoveries = recoveries,
                busy = uiState.busy,
                numFmt = numFmt
            )
            OwnerSecuritySubTab.FRAUD_DASHBOARD -> OwnerFraudDashboardSubTab(
                freezeRecords = freezeRecords,
                investigations = investigations,
                suspiciousAlerts = suspiciousAlerts,
                busy = uiState.busy,
                numFmt = numFmt,
                onInspectAccount = { uid ->
                    vm.searchAccount(uid)
                    subTab = OwnerSecuritySubTab.FREEZE_CONTROL
                },
                onScanSuspicious = vm::scanLedgerForSuspiciousAlerts,
                onUpdateAlertStatus = vm::updateAlertReviewStatus,
                onUpdateCase = vm::updateInvestigationCase
            )
            OwnerSecuritySubTab.AUDIT_HISTORY -> OwnerFinancialAuditSubTab(
                auditLogs = auditLogs,
                numFmt = numFmt
            )
        }
    }
}

@Composable
private fun FreezeAndUnfreezeSubTab(
    vm: OwnerFinancialSecurityViewModel,
    selected: OwnerFinancialSecurityEngine.ResolvedFinancialAccount?,
    recentLedger: List<com.example.data.CoinEconomyLedgerEntry>,
    freezeRecords: List<com.example.data.security.FinancialFreezeRecord>,
    searching: Boolean,
    busy: Boolean,
    numFmt: NumberFormat
) {
    var idQuery by remember { mutableStateOf("") }
    var freezeMode by remember { mutableStateOf(FinancialFreezeMode.FREEZE_ALL_COINS) }
    var amountMode by remember { mutableStateOf(FreezeAmountMode.ENTIRE_AVAILABLE) }
    var specificFreezeAmt by remember { mutableStateOf("") }
    var freezeReason by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(FraudInvestigationCategory.UNAUTHORIZED_COIN_TRANSFER) }
    var internalNotes by remember { mutableStateOf("") }
    var relatedTxId by remember { mutableStateOf("") }
    var evidenceUrl by remember { mutableStateOf("") }
    var confirmFreezeDialog by remember { mutableStateOf(false) }

    var unfreezeOption by remember { mutableStateOf(UnfreezeOption.UNFREEZE_ENTIRE_ACCOUNT) }
    var specificUnfreezeAmt by remember { mutableStateOf("") }
    var unfreezeReason by remember { mutableStateOf("") }
    var confirmUnfreezeDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Immutable ID Search Card
        item(key = "id_search_card") {
            SecurityCard(title = "1. Search Account by Immutable ID") {
                Text(
                    "Search by User ID (Lala ID), Agent ID, Agency ID, Coin Seller ID, or Firebase UID. Display names are never used for financial targeting.",
                    color = AdminMuted,
                    fontSize = 11.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = idQuery,
                        onValueChange = { idQuery = it },
                        label = { Text("Enter User / Agent / Agency / Seller ID") },
                        singleLine = true,
                        colors = ownerFieldColors(),
                        modifier = Modifier.weight(1f).testTag("owner_sec_search_input")
                    )
                    Button(
                        onClick = { vm.searchAccount(idQuery) },
                        enabled = !searching && idQuery.trim().isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = AdminGold, contentColor = AdminBg),
                        modifier = Modifier.height(52.dp).testTag("owner_sec_search_btn")
                    ) {
                        if (searching) CircularProgressIndicator(color = AdminBg, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        else Icon(Icons.Default.Search, contentDescription = "Search")
                    }
                }
            }
        }

        // 2. Verified Account Overview Card
        if (selected != null) {
            item(key = "verified_account_card") {
                VerifiedAccountSummaryCard(selected = selected, recentLedger = recentLedger, numFmt = numFmt)
            }

            // 3. Freeze Account / Assets Panel (Options A–E)
            item(key = "freeze_panel") {
                SecurityCard(title = "2. Freeze Coins / Diamonds / Account (Non-Destructive)") {
                    Text("Select Freeze Mode (A–E):", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    val freezeModes = listOf(
                        FinancialFreezeMode.FREEZE_RECHARGE_COINS,
                        FinancialFreezeMode.FREEZE_WITHDRAW_DIAMONDS,
                        FinancialFreezeMode.FREEZE_ALL_COINS,
                        FinancialFreezeMode.FREEZE_ALL_DIAMONDS,
                        FinancialFreezeMode.COMPLETE_FINANCIAL_FREEZE
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(freezeModes) { m ->
                            FilterChip(
                                selected = freezeMode == m,
                                onClick = { freezeMode = m },
                                label = { Text(m.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AdminCrimson,
                                    selectedLabelColor = Color.White,
                                    containerColor = AdminBg,
                                    labelColor = AdminMuted
                                ),
                                modifier = Modifier.testTag("freeze_mode_${m.wireValue}")
                            )
                        }
                    }

                    if (freezeMode != FinancialFreezeMode.COMPLETE_FINANCIAL_FREEZE) {
                        Text("Amount Mode:", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(FreezeAmountMode.entries) { am ->
                                FilterChip(
                                    selected = amountMode == am,
                                    onClick = { amountMode = am },
                                    label = { Text(am.label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AdminPurple,
                                        selectedLabelColor = Color.White,
                                        containerColor = AdminBg,
                                        labelColor = AdminMuted
                                    )
                                )
                            }
                        }
                        if (amountMode == FreezeAmountMode.SPECIFIC_AMOUNT) {
                            OutlinedTextField(
                                value = specificFreezeAmt,
                                onValueChange = { specificFreezeAmt = it.filter(Char::isDigit) },
                                label = { Text("Specific Amount to Freeze") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                colors = ownerFieldColors(),
                                modifier = Modifier.fillMaxWidth().testTag("freeze_specific_amount_input")
                            )
                        }
                    }

                    Text("Investigation Category (Mandatory):", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(FraudInvestigationCategory.entries) { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.label, fontSize = 11.sp) },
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
                        value = freezeReason,
                        onValueChange = { freezeReason = it },
                        label = { Text("Mandatory Freeze Reason (3–300 chars)") },
                        colors = ownerFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("freeze_reason_input")
                    )
                    OutlinedTextField(
                        value = relatedTxId,
                        onValueChange = { relatedTxId = it },
                        label = { Text("Related Transaction ID (Optional)") },
                        singleLine = true,
                        colors = ownerFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = internalNotes,
                        onValueChange = { internalNotes = it },
                        label = { Text("Private Owner Investigation Notes (Optional)") },
                        colors = ownerFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = evidenceUrl,
                        onValueChange = { evidenceUrl = it },
                        label = { Text("Private Evidence URL / Attachment Ref (Owner-Only)") },
                        singleLine = true,
                        colors = ownerFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { confirmFreezeDialog = true },
                        enabled = !busy && freezeReason.trim().length >= 3,
                        colors = ButtonDefaults.buttonColors(containerColor = AdminCrimson, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_freeze_execute_btn")
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Review & Apply ${freezeMode.label}", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }

            // 4. Unfreeze Account / Balances Panel (5 Options)
            if (selected.financialFreezeActive || selected.frozenCoins > 0L || selected.frozenDiamonds > 0L) {
                item(key = "unfreeze_panel") {
                    SecurityCard(title = "3. Owner-Only Unfreeze Controls") {
                        Text(
                            "Frozen Coins: ${numFmt.format(selected.frozenCoins)} • Frozen Diamonds: ${numFmt.format(selected.frozenDiamonds)}",
                            color = AdminGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(UnfreezeOption.entries) { opt ->
                                FilterChip(
                                    selected = unfreezeOption == opt,
                                    onClick = { unfreezeOption = opt },
                                    label = { Text(opt.label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AdminEmerald,
                                        selectedLabelColor = AdminBg,
                                        containerColor = AdminBg,
                                        labelColor = AdminMuted
                                    )
                                )
                            }
                        }
                        if (unfreezeOption != UnfreezeOption.UNFREEZE_ENTIRE_ACCOUNT) {
                            OutlinedTextField(
                                value = specificUnfreezeAmt,
                                onValueChange = { specificUnfreezeAmt = it.filter(Char::isDigit) },
                                label = { Text("Amount to Unfreeze (Blank = All Frozen in Category)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                colors = ownerFieldColors(),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        OutlinedTextField(
                            value = unfreezeReason,
                            onValueChange = { unfreezeReason = it },
                            label = { Text("Mandatory Unfreeze Reason (3–300 chars)") },
                            colors = ownerFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("unfreeze_reason_input")
                        )
                        Button(
                            onClick = { confirmUnfreezeDialog = true },
                            enabled = !busy && unfreezeReason.trim().length >= 3,
                            colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = AdminBg),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_unfreeze_execute_btn")
                        ) {
                            Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Review & Execute Unfreeze", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }

    if (confirmFreezeDialog && selected != null) {
        AlertDialog(
            onDismissRequest = { confirmFreezeDialog = false },
            containerColor = AdminCardBg,
            title = { Text("Confirm Financial Freeze", color = Color.White, fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "Target: ${selected.displayName} (ID ${selected.appId})\n" +
                        "Mode: ${freezeMode.label}\n" +
                        "Amount Mode: ${amountMode.label}${if (amountMode == FreezeAmountMode.SPECIFIC_AMOUNT) " ($specificFreezeAmt)" else ""}\n" +
                        "Category: ${category.label}\n" +
                        "Reason: ${freezeReason.trim()}\n\n" +
                        "Assets will be locked non-destructively (not deleted) and blocked from spending, gifting, trading, and withdrawals.",
                    color = AdminMuted,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmFreezeDialog = false
                        vm.freezeSelectedAccount(
                            freezeMode = freezeMode,
                            amountMode = amountMode,
                            specificAmount = specificFreezeAmt.toLongOrNull() ?: 0L,
                            reason = freezeReason,
                            category = category,
                            internalNotes = internalNotes,
                            relatedTxId = relatedTxId,
                            evidenceUrls = listOfNotNull(evidenceUrl.trim().takeIf { it.isNotBlank() })
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminCrimson)
                ) { Text("Confirm Freeze", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmFreezeDialog = false }) { Text("Cancel", color = AdminMuted) }
            }
        )
    }

    if (confirmUnfreezeDialog && selected != null) {
        val latestActiveFreezeId = freezeRecords
            .firstOrNull { it.targetUid == selected.uid && it.status in setOf("active", "partially_unfrozen") }
            ?.freezeId.orEmpty()
        AlertDialog(
            onDismissRequest = { confirmUnfreezeDialog = false },
            containerColor = AdminCardBg,
            title = { Text("Confirm Financial Unfreeze", color = Color.White, fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "Target: ${selected.displayName} (ID ${selected.appId})\n" +
                        "Action: ${unfreezeOption.label}\n" +
                        "Linked Freeze ID: ${latestActiveFreezeId.ifBlank { "Account Restriction" }}\n" +
                        "Reason: ${unfreezeReason.trim()}",
                    color = AdminMuted,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmUnfreezeDialog = false
                        vm.unfreezeSelectedAccount(
                            option = unfreezeOption,
                            specificAmount = specificUnfreezeAmt.toLongOrNull() ?: 0L,
                            reason = unfreezeReason,
                            originalFreezeId = latestActiveFreezeId
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = AdminBg)
                ) { Text("Confirm Unfreeze", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmUnfreezeDialog = false }) { Text("Cancel", color = AdminMuted) }
            }
        )
    }
}

@Composable
private fun RecoveryAndGeneratorSubTab(
    vm: OwnerFinancialSecurityViewModel,
    selected: OwnerFinancialSecurityEngine.ResolvedFinancialAccount?,
    transferRecipient: OwnerFinancialSecurityEngine.ResolvedFinancialAccount?,
    verifiedTx: com.example.data.security.OwnerFinancialSecurityRepository.VerifiedOriginalTransaction?,
    pools: Map<String, com.example.data.security.FinancialRecoveryPoolDoc>,
    recoveries: List<com.example.data.security.FinancialRecoveryRecord>,
    busy: Boolean,
    numFmt: NumberFormat
) {
    var recAsset by remember { mutableStateOf("COINS") }
    var origTxId by remember { mutableStateOf("") }
    var recAmtInput by remember { mutableStateOf("") }
    var allowPartial by remember { mutableStateOf(true) }
    var recReason by remember { mutableStateOf("") }
    var confirmRecoveryDialog by remember { mutableStateOf(false) }

    var transferAsset by remember { mutableStateOf("COINS") }
    var transferRecipientQuery by remember { mutableStateOf("") }
    var transferDest by remember { mutableStateOf(RecoveryWalletDestination.USER_WALLET) }
    var transferAmt by remember { mutableStateOf("") }
    var transferReason by remember { mutableStateOf("") }
    var confirmTransferDialog by remember { mutableStateOf(false) }

    var genAsset by remember { mutableStateOf("COINS") }
    var genDest by remember { mutableStateOf(RecoveryWalletDestination.USER_WALLET) }
    var genAmount by remember { mutableStateOf("") }
    var genReason by remember { mutableStateOf("") }
    var confirmGenDialog by remember { mutableStateOf(false) }

    val coinPool = pools["COINS"]?.availableBalance ?: 0L
    val diamondPool = pools["DIAMONDS"]?.availableBalance ?: 0L

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Owner Recovery Pool Summary
        item(key = "recovery_pools") {
            SecurityCard(title = "Owner Recovered Asset Pools") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricPill("Recovered Coins Pool", numFmt.format(coinPool), AdminGold, Modifier.weight(1f))
                    MetricPill("Recovered Diamonds Pool", numFmt.format(diamondPool), AdminPurple, Modifier.weight(1f))
                }
                Text(
                    "Recovered Coins and Recovered Diamonds are segregated and can only be transferred into compatible wallets.",
                    color = AdminMuted,
                    fontSize = 11.sp
                )
            }
        }

        // 1. Recover Coins / Diamonds from Verified Transaction
        item(key = "recover_assets_card") {
            SecurityCard(title = "1. Recover Assets (Verified Original Tx Only)") {
                if (selected == null) {
                    Text("Search and verify the source account in Freeze & Unfreeze first.", color = AdminGold, fontSize = 12.sp)
                } else {
                    Text(
                        "Source: ${selected.displayName} (ID ${selected.appId}) • Avail Coins: ${numFmt.format(selected.availableCoins)} | Frozen: ${numFmt.format(selected.frozenCoins)} • Avail Diamonds: ${numFmt.format(selected.availableDiamonds)} | Frozen: ${numFmt.format(selected.frozenDiamonds)}",
                        color = Color.White,
                        fontSize = 11.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("COINS", "DIAMONDS").forEach { a ->
                            FilterChip(
                                selected = recAsset == a,
                                onClick = { recAsset = a },
                                label = { Text(a, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AdminGold,
                                    selectedLabelColor = AdminBg,
                                    containerColor = AdminBg,
                                    labelColor = AdminMuted
                                )
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = origTxId,
                            onValueChange = { origTxId = it },
                            label = { Text("Original Transaction ID") },
                            singleLine = true,
                            colors = ownerFieldColors(),
                            modifier = Modifier.weight(1f).testTag("recovery_orig_tx_input")
                        )
                        OutlinedButton(
                            onClick = { vm.verifyOriginalTransaction(origTxId, recAsset) },
                            enabled = !busy && origTxId.trim().length >= 3,
                            border = BorderStroke(1.dp, AdminGold)
                        ) { Text("Verify", color = AdminGold, fontWeight = FontWeight.Bold) }
                    }
                    verifiedTx?.let { vtx ->
                        Text(
                            "Verified (${vtx.sourceCollection}): Original ${numFmt.format(vtx.originalAmount)} ${vtx.assetType} • Already Recovered: ${numFmt.format(vtx.alreadyRecovered)}",
                            color = AdminEmerald,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    OutlinedTextField(
                        value = recAmtInput,
                        onValueChange = { recAmtInput = it.filter(Char::isDigit) },
                        label = { Text("Requested Recovery Amount (Blank = Max Remaining)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = ownerFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Allow Partial Recovery if part was spent", color = Color.White, fontSize = 12.sp)
                        Switch(checked = allowPartial, onCheckedChange = { allowPartial = it })
                    }
                    OutlinedTextField(
                        value = recReason,
                        onValueChange = { recReason = it },
                        label = { Text("Mandatory Recovery Reason") },
                        colors = ownerFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { confirmRecoveryDialog = true },
                        enabled = !busy && origTxId.trim().length >= 3 && recReason.trim().length >= 3,
                        colors = ButtonDefaults.buttonColors(containerColor = AdminCrimson),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_recover_execute_btn")
                    ) {
                        Text("Review & Recover $recAsset", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        // 2. Transfer Recovered Balances to Compatible Wallet
        item(key = "transfer_recovered_card") {
            SecurityCard(title = "2. Transfer Recovered Balances (Compatible Wallets Only)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("COINS", "DIAMONDS").forEach { a ->
                        FilterChip(
                            selected = transferAsset == a,
                            onClick = {
                                transferAsset = a
                                transferDest = RecoveryWalletDestination.forAsset(a).first()
                            },
                            label = { Text("Transfer $a", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AdminPurple,
                                selectedLabelColor = Color.White,
                                containerColor = AdminBg,
                                labelColor = AdminMuted
                            )
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = transferRecipientQuery,
                        onValueChange = { transferRecipientQuery = it },
                        label = { Text("Recipient User / Agent / Seller ID") },
                        singleLine = true,
                        colors = ownerFieldColors(),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { vm.searchTransferRecipient(transferRecipientQuery) },
                        enabled = !busy && transferRecipientQuery.trim().isNotEmpty(),
                        border = BorderStroke(1.dp, AdminGold)
                    ) { Text("Verify ID", color = AdminGold, fontWeight = FontWeight.Bold) }
                }
                val effRecipient = transferRecipient ?: selected
                if (effRecipient != null) {
                    Text(
                        "Destination Account: ${effRecipient.displayName} (ID ${effRecipient.appId} • ${effRecipient.accountType})",
                        color = AdminEmerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(RecoveryWalletDestination.forAsset(transferAsset)) { d ->
                        FilterChip(
                            selected = transferDest == d,
                            onClick = { transferDest = d },
                            label = { Text(d.label, fontSize = 11.sp) },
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
                    value = transferAmt,
                    onValueChange = { transferAmt = it.filter(Char::isDigit) },
                    label = { Text("Amount to Transfer from Recovered Pool") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    colors = ownerFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = transferReason,
                    onValueChange = { transferReason = it },
                    label = { Text("Mandatory Transfer Reason") },
                    colors = ownerFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { confirmTransferDialog = true },
                    enabled = !busy && effRecipient != null && (transferAmt.toLongOrNull() ?: 0L) > 0L && transferReason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = AdminBg),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_transfer_recovered_btn")
                ) {
                    Text("Review & Transfer Recovered $transferAsset", fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        // 3. Owner Coin & Diamond Generator (Strictly Non-Revenue, Isolated from Coin Seller)
        item(key = "owner_generator_card") {
            SecurityCard(title = "3. Owner Coin & Diamond Generator (Non-Revenue)") {
                Text(
                    "Owner-generated assets are strictly tagged isCustomerRevenue = false and never merged with Coin Seller sales.",
                    color = AdminGold,
                    fontSize = 11.sp
                )
                if (selected == null) {
                    Text("Select a verified target account via ID search first.", color = AdminMuted, fontSize = 12.sp)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("COINS", "DIAMONDS").forEach { a ->
                            FilterChip(
                                selected = genAsset == a,
                                onClick = {
                                    genAsset = a
                                    genDest = RecoveryWalletDestination.forAsset(a).first()
                                },
                                label = { Text("Generate $a", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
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
                        items(RecoveryWalletDestination.forAsset(genAsset)) { d ->
                            FilterChip(
                                selected = genDest == d,
                                onClick = { genDest = d },
                                label = { Text(d.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AdminPurple,
                                    selectedLabelColor = Color.White,
                                    containerColor = AdminBg,
                                    labelColor = AdminMuted
                                )
                            )
                        }
                    }
                    OutlinedTextField(
                        value = genAmount,
                        onValueChange = { genAmount = it.filter(Char::isDigit) },
                        label = { Text("Amount to Generate") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        colors = ownerFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = genReason,
                        onValueChange = { genReason = it },
                        label = { Text("Mandatory Audit Reason (Non-Revenue Issuance)") },
                        colors = ownerFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { confirmGenDialog = true },
                        enabled = !busy && (genAmount.toLongOrNull() ?: 0L) > 0L && genReason.trim().length >= 3,
                        colors = ButtonDefaults.buttonColors(containerColor = AdminPurple, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("owner_generate_assets_btn")
                    ) {
                        Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Generate Non-Revenue $genAsset", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        // Recent Recovery History
        if (recoveries.isNotEmpty()) {
            item(key = "recovery_history_hdr") {
                Text("Recent Recovery Records (${recoveries.size})", color = AdminGold, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            }
            items(recoveries.take(15), key = { it.recoveryId.ifBlank { it.id } }) { rec ->
                Surface(
                    color = AdminCardBg,
                    border = BorderStroke(1.dp, AdminBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            "${rec.assetType} Recovered: ${numFmt.format(rec.recoveredAmount)} / ${numFmt.format(rec.originalAmount)}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        Text(
                            "From: ${rec.sourceName} (ID ${rec.sourceAppId}) • Orig Tx: ${rec.originalTransactionId}",
                            color = AdminMuted,
                            fontSize = 11.sp
                        )
                        if (rec.partialRecovery) {
                            Text(
                                "Partial Recovery — Unrecoverable (Already Spent/Transferred): ${numFmt.format(rec.unrecoverableAmount)}",
                                color = AdminGold,
                                fontSize = 11.sp
                            )
                        }
                        Text("Reason: ${rec.reason}", color = AdminMuted, fontSize = 11.sp)
                    }
                }
            }
        }
    }

    if (confirmRecoveryDialog && selected != null) {
        AlertDialog(
            onDismissRequest = { confirmRecoveryDialog = false },
            containerColor = AdminCardBg,
            title = { Text("Confirm Asset Recovery", color = Color.White, fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "Recover $recAsset from ${selected.displayName} (ID ${selected.appId})\n" +
                        "Original Tx ID: ${origTxId.trim()}\n" +
                        "Partial Recovery Enabled: $allowPartial\n" +
                        "Reason: ${recReason.trim()}\n\n" +
                        "Historical transactions will remain untouched; a new immutable recovery record will be created.",
                    color = AdminMuted,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmRecoveryDialog = false
                        vm.recoverAssets(recAsset, origTxId, recAmtInput.toLongOrNull() ?: 0L, allowPartial, recReason)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminCrimson)
                ) { Text("Confirm Recovery", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmRecoveryDialog = false }) { Text("Cancel", color = AdminMuted) } }
        )
    }

    if (confirmTransferDialog) {
        val effRecipient = transferRecipient ?: selected
        if (effRecipient != null) {
            AlertDialog(
                onDismissRequest = { confirmTransferDialog = false },
                containerColor = AdminCardBg,
                title = { Text("Confirm Recovered Balance Transfer", color = Color.White, fontWeight = FontWeight.ExtraBold) },
                text = {
                    Text(
                        "Transfer ${transferAmt.toLongOrNull() ?: 0L} recovered $transferAsset\n" +
                            "To: ${effRecipient.displayName} (ID ${effRecipient.appId})\n" +
                            "Wallet: ${transferDest.label}\n" +
                            "Reason: ${transferReason.trim()}",
                        color = AdminMuted,
                        fontSize = 12.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            confirmTransferDialog = false
                            vm.transferRecoveredBalance(transferAsset, transferDest, transferAmt.toLongOrNull() ?: 0L, transferReason, "")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald, contentColor = AdminBg)
                    ) { Text("Confirm Transfer", fontWeight = FontWeight.Bold) }
                },
                dismissButton = { TextButton(onClick = { confirmTransferDialog = false }) { Text("Cancel", color = AdminMuted) } }
            )
        }
    }

    if (confirmGenDialog && selected != null) {
        AlertDialog(
            onDismissRequest = { confirmGenDialog = false },
            containerColor = AdminCardBg,
            title = { Text("Confirm Owner Non-Revenue Issuance", color = Color.White, fontWeight = FontWeight.ExtraBold) },
            text = {
                Text(
                    "Generate ${genAmount.toLongOrNull() ?: 0L} $genAsset (Tagged Non-Revenue)\n" +
                        "Target: ${selected.displayName} (ID ${selected.appId})\n" +
                        "Destination: ${genDest.label}\n" +
                        "Reason: ${genReason.trim()}",
                    color = AdminMuted,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmGenDialog = false
                        vm.generateOwnerAssets(genAsset, genDest, genAmount.toLongOrNull() ?: 0L, genReason)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AdminPurple)
                ) { Text("Confirm Generate", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmGenDialog = false }) { Text("Cancel", color = AdminMuted) } }
        )
    }
}

@Composable
private fun VerifiedAccountSummaryCard(
    selected: OwnerFinancialSecurityEngine.ResolvedFinancialAccount,
    recentLedger: List<com.example.data.CoinEconomyLedgerEntry>,
    numFmt: NumberFormat
) {
    SecurityCard(title = "Verified Account: ${selected.displayName}") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.GppGood, contentDescription = null, tint = AdminEmerald, modifier = Modifier.size(18.dp))
            Text(
                "ID: ${selected.appId} • Role: ${selected.accountType.uppercase(Locale.US)} • Status: ${selected.accountStatus.uppercase(Locale.US)} • Matched: ${selected.matchedBy}",
                color = AdminGold,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        if (selected.financialFreezeActive) {
            Surface(
                color = AdminCrimson.copy(alpha = 0.2f),
                border = BorderStroke(1.dp, AdminCrimson),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "ACTIVE RESTRICTION: ${selected.financialFreezeMode.label} — ${selected.financialFreezeReason}",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricPill("Available Coins", numFmt.format(selected.availableCoins), AdminEmerald, Modifier.weight(1f))
            MetricPill("Frozen Coins", numFmt.format(selected.frozenCoins), AdminCrimson, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricPill("Available Diamonds", numFmt.format(selected.availableDiamonds), AdminGold, Modifier.weight(1f))
            MetricPill("Frozen Diamonds", numFmt.format(selected.frozenDiamonds), AdminCrimson, Modifier.weight(1f))
        }
        if (selected.tradableCoins > 0L || selected.sellerInventoryCoins > 0L) {
            Text(
                "Trading Wallet: ${numFmt.format(selected.tradableCoins)} Coins • Coin Seller Inventory: ${numFmt.format(selected.sellerInventoryCoins)} Coins",
                color = AdminMuted,
                fontSize = 11.sp
            )
        }
        if (recentLedger.isNotEmpty()) {
            HorizontalDivider(color = AdminBorder, modifier = Modifier.padding(vertical = 4.dp))
            Text("Recent Transactions (${recentLedger.size}):", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            recentLedger.take(5).forEach { entry ->
                val txId = entry.txId.ifBlank { entry.id }
                Text(
                    "• $txId | ${entry.transactionType} | Coins: ${numFmt.format(entry.coinAmount)} | Diamonds: ${numFmt.format(entry.diamondAmount)}",
                    color = AdminMuted,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
internal fun SecurityCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        color = AdminCardBg,
        border = BorderStroke(1.dp, AdminBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
            content()
        }
    }
}

@Composable
internal fun MetricPill(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        color = AdminBg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, color = AdminMuted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(value, color = accent, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
internal fun ownerFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = AdminGold,
    unfocusedBorderColor = AdminBorder,
    focusedLabelColor = AdminGold,
    unfocusedLabelColor = AdminMuted,
    cursorColor = AdminGold
)

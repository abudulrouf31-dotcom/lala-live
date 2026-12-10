package com.example.ui.payroll

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.UserProfile
import com.example.data.payroll.PayrollAgentRecord
import com.example.data.payroll.PayrollCalculator
import com.example.data.payroll.PayrollConfig
import com.example.data.payroll.PayrollOrder
import java.util.Locale

private val CeoCardBg = Color(0xFF1A1430)
private val CeoBg = Color(0xFF0E0B1A)
private val CeoBorder = Color(0xFF332859)
private val CeoGold = Color(0xFFFACC15)
private val CeoPurple = Color(0xFF9333EA)
private val CeoEmerald = Color(0xFF22C55E)
private val CeoCrimson = Color(0xFFEF4444)
private val CeoMuted = Color(0xFFA7A2C2)

/**
 * Host-side Payout Confirmation Section embedded inside HostDiamondWalletScreen ("My income").
 * Whenever a Payroll Agent marks a withdrawal Paid (`host_confirming`), the Host sees the receipt proof
 * and taps:
 *  - "Yes, Received — Confirm" -> Atomic 100% gems release to Payroll Agent!
 *  - "Not Received — Report Issue" -> Escalates straight to CEO Admin Panel!
 */
@Composable
fun HostPayrollConfirmSection(
    myHostOrders: List<PayrollOrder>,
    busy: Boolean,
    onConfirmReceived: (PayrollOrder) -> Unit,
    onReportNotReceived: (PayrollOrder, String) -> Unit,
    onCopyMessage: (String) -> Unit = {}
) {
    val actionable = remember(myHostOrders) {
        myHostOrders.filter { it.status in setOf("host_confirming", "to_pay", "available", "issue") }
    }
    if (actionable.isEmpty()) return

    val clipboard = LocalClipboardManager.current
    var disputeOrder by remember { mutableStateOf<PayrollOrder?>(null) }
    var zoomReceipt by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Active Payroll Payouts (${actionable.size})",
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF1C1829)
        )

        actionable.forEach { order ->
            val amtLabel = PayrollCalculator.formatPayoutAmount(order.currencyCode, order.netLocalAmount)
            val isConfirming = order.status == "host_confirming"
            val isIssue = order.status == "issue"
            val borderCol = when {
                isConfirming -> Color(0xFF16A34A)
                isIssue -> Color(0xFFEF4444)
                else -> Color(0xFFD8D0EE)
            }
            val bgCol = when {
                isConfirming -> Color(0xFFF0FDF4)
                isIssue -> Color(0xFFFFF1F2)
                else -> Color(0xFFFAF8FF)
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = bgCol,
                border = BorderStroke(1.2.dp, borderCol),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("host_payroll_order_card_${order.id}")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when (order.status) {
                                "host_confirming" -> "Payment Sent — Confirm Receipt"
                                "to_pay" -> "Payroll Agent Processing..."
                                "issue" -> "Issue Under CEO Review"
                                else -> "Waiting in Payroll Queue"
                            },
                            color = when {
                                isConfirming -> Color(0xFF15803D)
                                isIssue -> Color(0xFFDC2626)
                                else -> Color(0xFF6D28D9)
                            },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${order.countryFlag} ${order.payoutMethod}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF332D47)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = amtLabel,
                                color = Color(0xFFDC2626),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Account: ${order.accountNumber}",
                                color = Color(0xFF3A344D),
                                fontSize = 12.sp
                            )
                            if (order.payrollName.isNotBlank()) {
                                Text(
                                    text = "Payroll Agent: ${order.payrollName} (ID: ${order.payrollLalaId.ifBlank { order.payrollUid.take(8) }})",
                                    color = Color(0xFF5D5670),
                                    fontSize = 11.5.sp
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.clickable {
                                    clipboard.setText(AnnotatedString(order.orderNumber))
                                    onCopyMessage("Copied Order #${order.orderNumber}")
                                }
                            ) {
                                Text("Order #${order.orderNumber}", fontSize = 11.sp, color = Color(0xFF6B647F))
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy", tint = Color(0xFF6B647F), modifier = Modifier.size(12.dp))
                            }
                        }

                        if (!order.paymentReceiptDataUrl.isNullOrBlank()) {
                            ReceiptThumbnailView(
                                dataUrl = order.paymentReceiptDataUrl,
                                modifier = Modifier
                                    .size(width = 62.dp, height = 76.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { zoomReceipt = order.paymentReceiptDataUrl }
                            )
                        }
                    }

                    if (isConfirming) {
                        Text(
                            text = "Check your ${order.payoutMethod} account first. Tap Confirm ONLY after you receive $amtLabel.",
                            fontSize = 11.5.sp,
                            color = Color(0xFF166534)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { disputeOrder = order },
                                enabled = !busy,
                                border = BorderStroke(1.dp, Color(0xFFDC2626)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                                modifier = Modifier
                                    .weight(0.45f)
                                    .testTag("host_not_received_btn_${order.id}")
                            ) {
                                Text("Not Received", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { onConfirmReceived(order) },
                                enabled = !busy,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                modifier = Modifier
                                    .weight(0.55f)
                                    .testTag("host_confirm_received_btn_${order.id}")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Confirm Received", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                            }
                        }
                    } else if (isIssue && order.issueReason.isNotBlank()) {
                        Text(
                            text = "Dispute reason: ${order.issueReason}",
                            color = Color(0xFFDC2626),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    disputeOrder?.let { target ->
        var reason by remember(target.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { disputeOrder = null },
            containerColor = Color.White,
            title = { Text("Payment Not Received?", fontWeight = FontWeight.ExtraBold, color = Color(0xFF1C1829)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Order #${target.orderNumber} will be escalated to the CEO Admin Panel immediately.",
                        fontSize = 12.5.sp,
                        color = Color(0xFF5D5670)
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Details (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ord = target
                        val msg = reason.trim().ifBlank { "Payment not received in my account" }
                        disputeOrder = null
                        onReportNotReceived(ord, msg)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Report to CEO", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { disputeOrder = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    zoomReceipt?.let { dataUrl ->
        ReceiptZoomDialog(dataUrl = dataUrl, onDismiss = { zoomReceipt = null })
    }
}

/**
 * CEO Master Control Panel -> Payroll Management Tab:
 * 1. Agents & Countries: Search user by Lala ID / name / email, authorize/revoke Payroll access,
 *    assign country flags (Pakistan 🇵🇰, India 🇮🇳, Brazil 🇧🇷, UAE 🇦🇪, or Global 🌍).
 * 2. Order Search & Issues: Lookup any 20-digit Order Number to inspect Host ID, Payroll Agent ID,
 *    Account Number, Receipt Proof, and resolve Issues (Credit Payroll 100%, Refund Host, Return to Pool).
 * 3. Rates & 3% Fee: Live edit Withdrawal Fee % (default 3%) and per-country USD exchange rates.
 */
@Composable
fun PayrollAdminSection(
    actorUid: String,
    isCeo: Boolean,
    allUsers: List<UserProfile>,
    selectedUser: UserProfile?,
    payrollConfig: PayrollConfig,
    allAgents: List<PayrollAgentRecord>,
    allOrders: List<PayrollOrder>,
    busy: Boolean,
    onSearchUser: (String) -> Unit,
    onSelectUser: (UserProfile) -> Unit,
    onAssignAgent: (UserProfile, Boolean, List<String>, List<String>) -> Unit,
    onSaveConfig: (PayrollConfig) -> Unit,
    onResolveCreditPayroll: (PayrollOrder, String) -> Unit,
    onResolveRefundHost: (PayrollOrder, String) -> Unit,
    onReturnToPool: (PayrollOrder, String) -> Unit,
    onCopyMessage: (String) -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) } // 0=Agents, 1=Orders & Issues, 2=Rates & 3% Fee
    val issueCount = remember(allOrders) { allOrders.count { it.status == "issue" } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 820.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Sub-tab selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                0 to "Agents (${allAgents.count { it.active }})",
                1 to "Orders & Issues ($issueCount)",
                2 to "Rates & ${payrollConfig.withdrawalFeePercent}% Fee"
            ).forEach { (idx, label) ->
                FilterChip(
                    selected = subTab == idx,
                    onClick = { subTab = idx },
                    label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CeoGold,
                        selectedLabelColor = CeoBg,
                        containerColor = CeoCardBg,
                        labelColor = Color.White
                    ),
                    modifier = Modifier.testTag("ceo_payroll_subtab_$idx")
                )
            }
        }

        when (subTab) {
            0 -> PayrollAdminAgentsTab(
                isCeo = isCeo,
                allUsers = allUsers,
                selectedUser = selectedUser,
                allAgents = allAgents,
                payrollConfig = payrollConfig,
                busy = busy,
                onSearchUser = onSearchUser,
                onSelectUser = onSelectUser,
                onAssignAgent = onAssignAgent
            )
            1 -> PayrollAdminOrdersTab(
                allOrders = allOrders,
                busy = busy,
                onResolveCreditPayroll = onResolveCreditPayroll,
                onResolveRefundHost = onResolveRefundHost,
                onReturnToPool = onReturnToPool,
                onCopyMessage = onCopyMessage
            )
            else -> PayrollAdminRatesTab(
                actorUid = actorUid,
                isCeo = isCeo,
                payrollConfig = payrollConfig,
                busy = busy,
                onSaveConfig = onSaveConfig
            )
        }
    }
}

@Composable
private fun PayrollAdminAgentsTab(
    isCeo: Boolean,
    allUsers: List<UserProfile>,
    selectedUser: UserProfile?,
    allAgents: List<PayrollAgentRecord>,
    payrollConfig: PayrollConfig,
    busy: Boolean,
    onSearchUser: (String) -> Unit,
    onSelectUser: (UserProfile) -> Unit,
    onAssignAgent: (UserProfile, Boolean, List<String>, List<String>) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var chosenCountries by remember(selectedUser?.userId) {
        val existing = allAgents.firstOrNull { it.agentUid == selectedUser?.userId }
        mutableStateOf(existing?.allowedCountries?.toSet() ?: setOf("PK"))
    }
    val countryKeys = remember(payrollConfig) {
        listOf("ALL") + PayrollConfig.DEFAULT_COUNTRY_NAMES.keys.toList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item(key = "assign_agent_card") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CeoCardBg,
                border = BorderStroke(1.dp, CeoBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Authorize User as Payroll Agent",
                        color = CeoGold,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Search by Lala ID, Name, or Email. Only authorized users see the 'Payroll' tab inside Me, restricted strictly to their assigned countries.",
                        color = CeoMuted,
                        fontSize = 12.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Enter Lala ID / Name / Email", color = CeoMuted, fontSize = 13.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = CeoGold,
                                unfocusedBorderColor = CeoBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ceo_payroll_search_user_input")
                        )
                        Button(
                            onClick = { onSearchUser(searchQuery.trim()) },
                            colors = ButtonDefaults.buttonColors(containerColor = CeoPurple),
                            modifier = Modifier.testTag("ceo_payroll_search_user_btn")
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search", tint = Color.White)
                        }
                    }

                    // Quick matches from already loaded users
                    val localMatches = remember(searchQuery, allUsers) {
                        val q = searchQuery.trim().lowercase(Locale.US)
                        if (q.length < 2) emptyList()
                        else allUsers.filter {
                            it.lalaId.lowercase(Locale.US).contains(q) ||
                                it.displayName.lowercase(Locale.US).contains(q) ||
                                it.email.orEmpty().lowercase(Locale.US).contains(q)
                        }.take(5)
                    }
                    if (localMatches.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(localMatches, key = { it.userId }) { u ->
                                FilterChip(
                                    selected = selectedUser?.userId == u.userId,
                                    onClick = { onSelectUser(u) },
                                    label = { Text("${u.displayName} (${u.lalaId})", fontSize = 11.5.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CeoGold,
                                        selectedLabelColor = CeoBg,
                                        containerColor = CeoBg,
                                        labelColor = Color.White
                                    )
                                )
                            }
                        }
                    }

                    if (selectedUser != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CeoBg,
                            border = BorderStroke(1.dp, CeoGold.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Selected: ${selectedUser.displayName} • ID: ${selectedUser.lalaId}",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.5.sp
                                )
                                Text(
                                    text = "Assign Allowed Country Flags:",
                                    color = CeoGold,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(countryKeys) { iso ->
                                        val selected = iso in chosenCountries
                                        val label = if (iso == "ALL") "🌍 Global (All)" else "${payrollConfig.flagForCountry(iso)} $iso"
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                chosenCountries = if (iso == "ALL") {
                                                    setOf("ALL")
                                                } else {
                                                    val next = chosenCountries - "ALL"
                                                    if (iso in next) (next - iso).ifEmpty { setOf("PK") }
                                                    else next + iso
                                                }
                                            },
                                            label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = CeoEmerald,
                                                selectedLabelColor = CeoBg,
                                                containerColor = CeoCardBg,
                                                labelColor = Color.White
                                            )
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            val list = chosenCountries.toList()
                                            val flags = list.map { if (it == "ALL") "🌍" else payrollConfig.flagForCountry(it) }
                                            onAssignAgent(selectedUser, true, list, flags)
                                        },
                                        enabled = isCeo && !busy,
                                        colors = ButtonDefaults.buttonColors(containerColor = CeoEmerald),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("ceo_payroll_authorize_btn")
                                    ) {
                                        Text("Authorize Payroll", color = CeoBg, fontWeight = FontWeight.ExtraBold, fontSize = 12.5.sp)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val list = chosenCountries.toList()
                                            val flags = list.map { if (it == "ALL") "🌍" else payrollConfig.flagForCountry(it) }
                                            onAssignAgent(selectedUser, false, list, flags)
                                        },
                                        enabled = isCeo && !busy,
                                        border = BorderStroke(1.dp, CeoCrimson),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CeoCrimson),
                                        modifier = Modifier.weight(0.6f)
                                    ) {
                                        Text("Revoke", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "agents_list_header") {
            Text(
                text = "Registered Payroll Agents (${allAgents.size})",
                color = Color.White,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }

        items(allAgents, key = { it.agentUid.ifBlank { it.id } }) { agent ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CeoCardBg,
                border = BorderStroke(1.dp, if (agent.active) CeoEmerald.copy(alpha = 0.5f) else CeoBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${agent.displayName} • ID: ${agent.lalaId}",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                            Text(
                                text = "Countries: ${agent.allowedCountryFlags.joinToString(" ")} (${agent.allowedCountries.joinToString(", ")})",
                                color = CeoGold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (agent.active) CeoEmerald.copy(alpha = 0.2f) else CeoCrimson.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = if (agent.active) (if (agent.onlineGrabbing) "ACTIVE • ONLINE" else "ACTIVE • PAUSED") else "REVOKED",
                                color = if (agent.active) CeoEmerald else CeoCrimson,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Completed: ${agent.completedOrdersCount} • Gems: ${formatPayrollInt(agent.totalGemIncome)}",
                            color = CeoMuted,
                            fontSize = 11.5.sp
                        )
                        TextButton(
                            onClick = {
                                val synthetic = allUsers.firstOrNull { it.userId == agent.agentUid }
                                    ?: UserProfile(
                                        userId = agent.agentUid,
                                        displayName = agent.displayName,
                                        lalaId = agent.lalaId,
                                        email = agent.email
                                    )
                                onAssignAgent(synthetic, !agent.active, agent.allowedCountries, agent.allowedCountryFlags)
                            },
                            enabled = isCeo && !busy
                        ) {
                            Text(
                                text = if (agent.active) "Disable" else "Re-Enable",
                                color = if (agent.active) CeoCrimson else CeoEmerald,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PayrollAdminOrdersTab(
    allOrders: List<PayrollOrder>,
    busy: Boolean,
    onResolveCreditPayroll: (PayrollOrder, String) -> Unit,
    onResolveRefundHost: (PayrollOrder, String) -> Unit,
    onReturnToPool: (PayrollOrder, String) -> Unit,
    onCopyMessage: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var orderSearch by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("all") }
    var zoomReceipt by remember { mutableStateOf<String?>(null) }

    val filtered = remember(allOrders, orderSearch, statusFilter) {
        val q = orderSearch.trim().lowercase(Locale.US)
        allOrders.filter { o ->
            statusFilter == "all" || o.status.equals(statusFilter, ignoreCase = true)
        }.filter { o ->
            if (q.isBlank()) true
            else o.orderNumber.lowercase(Locale.US).contains(q) ||
                o.hostLalaId.lowercase(Locale.US).contains(q) ||
                o.hostName.lowercase(Locale.US).contains(q) ||
                o.payrollLalaId.lowercase(Locale.US).contains(q) ||
                o.payrollName.lowercase(Locale.US).contains(q) ||
                o.accountNumber.lowercase(Locale.US).contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item(key = "order_lookup_bar") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = orderSearch,
                    onValueChange = { orderSearch = it },
                    placeholder = { Text("Search 20-digit Order Number / Host ID / Agent ID", color = CeoMuted, fontSize = 12.5.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = CeoGold) },
                    trailingIcon = {
                        if (orderSearch.isNotEmpty()) {
                            IconButton(onClick = { orderSearch = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = CeoMuted)
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = CeoGold,
                        unfocusedBorderColor = CeoBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ceo_payroll_order_search_input")
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(
                        listOf(
                            "all" to "All (${allOrders.size})",
                            "issue" to "Issues (${allOrders.count { it.status == "issue" }})",
                            "available" to "Pool (${allOrders.count { it.status == "available" }})",
                            "to_pay" to "To Pay (${allOrders.count { it.status == "to_pay" }})",
                            "host_confirming" to "Confirming (${allOrders.count { it.status == "host_confirming" }})",
                            "completed" to "Completed (${allOrders.count { it.status == "completed" }})"
                        )
                    ) { (key, label) ->
                        FilterChip(
                            selected = statusFilter == key,
                            onClick = { statusFilter = key },
                            label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (key == "issue") CeoCrimson else CeoPurple,
                                selectedLabelColor = Color.White,
                                containerColor = CeoCardBg,
                                labelColor = CeoMuted
                            )
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "no_orders_match") {
                Text(
                    text = "No payroll orders match your filter.",
                    color = CeoMuted,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(20.dp)
                )
            }
        } else {
            items(filtered, key = { it.id }) { order ->
                val payStr = PayrollCalculator.formatPayoutAmount(order.currencyCode, order.netLocalAmount)
                val statusColor = when (order.status) {
                    "completed" -> CeoEmerald
                    "issue", "rejected" -> CeoCrimson
                    "host_confirming" -> CeoGold
                    else -> Color(0xFF38BDF8)
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CeoCardBg,
                    border = BorderStroke(1.dp, if (order.status == "issue") CeoCrimson else CeoBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.clickable {
                                    clipboard.setText(AnnotatedString(order.orderNumber))
                                    onCopyMessage("Copied Order #${order.orderNumber}")
                                }
                            ) {
                                Text(
                                    text = "#${order.orderNumber}",
                                    color = CeoGold,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy", tint = CeoGold, modifier = Modifier.size(13.dp))
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = statusColor.copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = order.status.uppercase(Locale.US),
                                    color = statusColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "${order.countryFlag} ${order.countryName} • ${order.payoutMethod}",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Net Payout: $payStr • Gems: ${formatPayrollInt(order.grossGems)}",
                                    color = CeoEmerald,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Host: ${order.hostName} (ID: ${order.hostLalaId.ifBlank { order.hostUid.take(8) }})",
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "Account: ${order.accountHolderName} • ${order.accountNumber}",
                                    color = CeoMuted,
                                    fontSize = 11.5.sp
                                )
                                if (order.payrollName.isNotBlank()) {
                                    Text(
                                        text = "Payroll Agent: ${order.payrollName} (ID: ${order.payrollLalaId.ifBlank { order.payrollUid.take(8) }})",
                                        color = CeoGold,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                if (order.issueReason.isNotBlank()) {
                                    Text(
                                        text = "Issue (${order.issueReportedBy}): ${order.issueReason}",
                                        color = CeoCrimson,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            if (!order.paymentReceiptDataUrl.isNullOrBlank()) {
                                ReceiptThumbnailView(
                                    dataUrl = order.paymentReceiptDataUrl,
                                    modifier = Modifier
                                        .size(width = 60.dp, height = 76.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { zoomReceipt = order.paymentReceiptDataUrl }
                                )
                            }
                        }

                        // CEO Dispute Resolution Controls
                        if (order.status in setOf("issue", "host_confirming", "to_pay")) {
                            HorizontalDivider(color = CeoBorder)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (order.payrollUid.isNotBlank()) {
                                    Button(
                                        onClick = { onResolveCreditPayroll(order, "CEO verified receipt & credited 100% gems to Payroll Agent") },
                                        enabled = !busy,
                                        colors = ButtonDefaults.buttonColors(containerColor = CeoEmerald),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Credit Payroll", color = CeoBg, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                    }
                                }
                                Button(
                                    onClick = { onResolveRefundHost(order, "CEO rejected order & refunded diamonds to Host") },
                                    enabled = !busy,
                                    colors = ButtonDefaults.buttonColors(containerColor = CeoCrimson),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Refund Host", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { onReturnToPool(order, "Returned to live Payroll Pool by CEO") },
                                    enabled = !busy,
                                    border = BorderStroke(1.dp, CeoGold),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(0.9f)
                                ) {
                                    Text("Re-Pool", color = CeoGold, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    zoomReceipt?.let { dataUrl ->
        ReceiptZoomDialog(dataUrl = dataUrl, onDismiss = { zoomReceipt = null })
    }
}

@Composable
private fun PayrollAdminRatesTab(
    actorUid: String,
    isCeo: Boolean,
    payrollConfig: PayrollConfig,
    busy: Boolean,
    onSaveConfig: (PayrollConfig) -> Unit
) {
    var feeText by remember(payrollConfig.withdrawalFeePercent) {
        mutableStateOf(String.format(Locale.US, "%.2f", payrollConfig.withdrawalFeePercent))
    }
    var gemsPerUsdText by remember(payrollConfig.gemsPerUsd) {
        mutableStateOf(payrollConfig.gemsPerUsd.toString())
    }
    var rateDrafts by remember(payrollConfig.countryRates) {
        mutableStateOf(
            PayrollConfig.DEFAULT_COUNTRY_RATES.keys.associateWith { iso ->
                String.format(Locale.US, "%.2f", payrollConfig.rateForCountry(iso))
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item(key = "fee_and_base_rate") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = CeoCardBg,
                border = BorderStroke(1.dp, CeoGold.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Withdrawal Fee & Payroll Reward Settings",
                        color = CeoGold,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Default 3% fee is deducted from Host cash payout. When Host confirms receipt, the Payroll Agent receives 100% of full withdrawal gems (Order Income + Platform Reward).",
                        color = CeoMuted,
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = feeText,
                            onValueChange = { feeText = it },
                            label = { Text("Withdrawal Fee %", fontSize = 12.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = CeoGold,
                                unfocusedBorderColor = CeoBorder
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = gemsPerUsdText,
                            onValueChange = { gemsPerUsdText = it.filter { c -> c.isDigit() } },
                            label = { Text("Gems per $1 USD", fontSize = 12.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = CeoGold,
                                unfocusedBorderColor = CeoBorder
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = {
                            val parsedFee = (feeText.toDoubleOrNull() ?: 3.0).coerceIn(0.0, 25.0)
                            val parsedGems = (gemsPerUsdText.toLongOrNull() ?: 10_000L).coerceAtLeast(100L)
                            val mergedRates = rateDrafts.mapValues { (iso, txt) ->
                                (txt.toDoubleOrNull() ?: payrollConfig.rateForCountry(iso)).coerceAtLeast(0.01)
                            }
                            onSaveConfig(
                                payrollConfig.copy(
                                    withdrawalFeePercent = parsedFee,
                                    gemsPerUsd = parsedGems,
                                    countryRates = mergedRates,
                                    updatedByUid = actorUid
                                )
                            )
                        },
                        enabled = isCeo && !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = CeoGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ceo_save_payroll_rates_btn")
                    ) {
                        Text("Save Payroll Rates & Fee Live", color = CeoBg, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        item(key = "country_rates_title") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Public, contentDescription = null, tint = CeoGold, modifier = Modifier.size(18.dp))
                Text(
                    text = "Custom Per-Country USD Exchange Rates",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        items(PayrollConfig.DEFAULT_COUNTRY_RATES.keys.toList()) { iso ->
            val flag = payrollConfig.flagForCountry(iso)
            val name = payrollConfig.nameForCountry(iso)
            val curr = payrollConfig.currencyForCountry(iso)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CeoCardBg,
                border = BorderStroke(1.dp, CeoBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(flag, fontSize = 22.sp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        Text("1 USD = ? $curr", color = CeoMuted, fontSize = 11.5.sp)
                    }
                    OutlinedTextField(
                        value = rateDrafts[iso].orEmpty(),
                        onValueChange = { v -> rateDrafts = rateDrafts + (iso to v) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        suffix = { Text(curr, color = CeoGold, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = CeoGold,
                            unfocusedBorderColor = CeoBorder
                        ),
                        modifier = Modifier.width(136.dp)
                    )
                }
            }
        }
    }
}

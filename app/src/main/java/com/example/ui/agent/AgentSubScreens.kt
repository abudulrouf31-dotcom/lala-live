package com.example.ui.agent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AgentProfile
import com.example.data.HostApplication
import com.example.data.HostRecord
import com.example.data.PublicProfile
import com.example.data.agent.*
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val AgentBgLight = Color(0xFFF6F7FB)
internal val AgentCardWhite = Color(0xFFFFFFFF)
internal val AgentInkDark = Color(0xFF181A24)
internal val AgentInkMuted = Color(0xFF83889C)
internal val AgentIndigo = Color(0xFF4F66F5)
internal val AgentPurple = Color(0xFF7B42F6)
internal val AgentPink = Color(0xFFF35B96)
internal val AgentEmerald = Color(0xFF12B76A)
internal val AgentAmber = Color(0xFFF79009)
internal val AgentRose = Color(0xFFF04438)
internal val AgentSoftLavender = Color(0xFFF2F1FD)
internal val AgentDivider = Color(0xFFECEEF5)

internal fun formatNum(value: Long): String = NumberFormat.getNumberInstance(Locale.US).format(value)

internal fun formatDateShort(millis: Long): String {
    if (millis <= 0L) return "Recent"
    return SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(Date(millis))
}

/**
 * 1. Create Sub-Agency Dialog (Strictly gated by CEO-granted `canCreateSubAgency`).
 */
@Composable
fun CreateSubAgencyDialog(
    parentAgent: AgentProfile,
    publicProfiles: List<PublicProfile>,
    existingAgencies: List<AgentProfile>,
    onDismiss: () -> Unit,
    onCreateSubAgency: (ownerUid: String, ownerName: String, ownerLalaId: String, agencyName: String, country: String, childRate: Int) -> Unit
) {
    val canCreate = AgentHierarchyAndCommissionEngine.validateAgentCanCreateSubAgency(parentAgent)
    var searchQuery by remember { mutableStateOf("") }
    var selectedProfile by remember { mutableStateOf<PublicProfile?>(null) }
    var manualOwnerUid by remember { mutableStateOf("") }
    var manualOwnerName by remember { mutableStateOf("") }
    var manualOwnerLalaId by remember { mutableStateOf("") }
    var agencyName by remember { mutableStateOf("") }
    var country by remember { mutableStateOf(parentAgent.country.ifBlank { "Global" }) }
    var childRateText by remember { mutableStateOf(4.coerceAtMost(parentAgent.commissionRate).toString()) }

    val existingOwnerUids = remember(existingAgencies) { existingAgencies.map { it.agentUid }.toSet() }
    val candidates = remember(publicProfiles, existingOwnerUids, searchQuery, parentAgent.agentUid) {
        publicProfiles.filter { p ->
            p.userId != parentAgent.agentUid &&
                p.userId !in existingOwnerUids &&
                (searchQuery.isBlank() ||
                    p.displayName.contains(searchQuery, ignoreCase = true) ||
                    p.lalaId.contains(searchQuery, ignoreCase = true) ||
                    p.userId.contains(searchQuery, ignoreCase = true))
        }.take(12)
    }

    val childRate = childRateText.toIntOrNull() ?: 0
    val previewDiff = AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(parentAgent.commissionRate, childRate)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AgentCardWhite,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.GroupAdd, contentDescription = null, tint = AgentIndigo)
                Text("Create Sub-Agency", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            if (canCreate.isFailure) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AgentRose.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, AgentRose.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Permission Required from CEO", color = AgentRose, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                canCreate.exceptionOrNull()?.message
                                    ?: "Sub-agency creation is controlled exclusively by the CEO Panel.",
                                color = AgentInkDark,
                                fontSize = 12.sp
                            )
                        }
                    }
                    Text(
                        "Contact LALA LIVE CEO Super Admin to enable Agency Creation Permission (`canCreateSubAgency`) on your Agent account.",
                        color = AgentInkMuted,
                        fontSize = 12.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AgentSoftLavender
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    "Your Rate: ${parentAgent.commissionRate}% • Child Rate: $childRate% → Your Override: $previewDiff%",
                                    color = AgentIndigo,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                Text(
                                    "Unique Agency ID & Invite Code will be auto-generated and bound to ${parentAgent.agencyName}.",
                                    color = AgentInkMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            label = { Text("Search Owner by Name or Lala ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("sub_agency_owner_search")
                        )
                    }
                    if (candidates.isNotEmpty()) {
                        items(candidates.take(5), key = { it.userId }) { user ->
                            val isSelected = selectedProfile?.userId == user.userId
                            Surface(
                                onClick = {
                                    selectedProfile = user
                                    manualOwnerUid = user.userId
                                    manualOwnerName = user.displayName
                                    manualOwnerLalaId = user.lalaId
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) AgentIndigo.copy(alpha = 0.12f) else AgentBgLight,
                                border = BorderStroke(1.dp, if (isSelected) AgentIndigo else AgentDivider)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(user.displayName, color = AgentInkDark, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text("ID: ${user.lalaId} • ${user.countryName ?: "Global"}", color = AgentInkMuted, fontSize = 11.sp)
                                    }
                                    if (isSelected) Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AgentIndigo, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = manualOwnerUid,
                            onValueChange = { manualOwnerUid = it },
                            label = { Text("Owner User UID *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("sub_agency_uid_input")
                        )
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = manualOwnerName,
                                onValueChange = { manualOwnerName = it },
                                label = { Text("Owner Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = manualOwnerLalaId,
                                onValueChange = { manualOwnerLalaId = it },
                                label = { Text("Lala ID") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = agencyName,
                            onValueChange = { agencyName = it },
                            label = { Text("Sub-Agency Name *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("sub_agency_name_input")
                        )
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = country,
                                onValueChange = { country = it },
                                label = { Text("Country") },
                                singleLine = true,
                                modifier = Modifier.weight(1.3f)
                            )
                            OutlinedTextField(
                                value = childRateText,
                                onValueChange = { childRateText = it.filter(Char::isDigit).take(2) },
                                label = { Text("Rate % (≤${parentAgent.commissionRate})") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("sub_agency_rate_input")
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = AgentInkMuted) }
        },
        confirmButton = {
            if (canCreate.isSuccess) {
                Button(
                    onClick = {
                        onCreateSubAgency(
                            manualOwnerUid.trim(),
                            manualOwnerName.trim().ifBlank { "Sub-Agency Owner" },
                            manualOwnerLalaId.trim(),
                            agencyName.trim(),
                            country.trim(),
                            childRate
                        )
                        onDismiss()
                    },
                    enabled = manualOwnerUid.isNotBlank() && agencyName.trim().length >= 2 && childRate in 0..parentAgent.commissionRate,
                    colors = ButtonDefaults.buttonColors(containerColor = AgentIndigo),
                    modifier = Modifier.testTag("confirm_create_sub_agency_btn")
                ) {
                    Text("Create Sub-Agency", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    )
}

/**
 * 2. Sub-Agencies Management Dialog (Scoped to this Agent's child agencies).
 */
@Composable
fun ManageSubAgenciesDialog(
    parentAgent: AgentProfile,
    subAgencies: List<AgentProfile>,
    allApprovedAgents: List<AgentProfile>,
    onToggleSubAgency: (AgentProfile, Boolean) -> Unit,
    onRequestTransfer: (AgentProfile, String?, String?, String) -> Unit,
    onRequestRemovalToCeo: (AgentProfile, String) -> Unit,
    onOpenCreateSubAgency: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var transferTarget by remember { mutableStateOf<AgentProfile?>(null) }
    var removalTarget by remember { mutableStateOf<AgentProfile?>(null) }

    val filtered = remember(subAgencies, query) {
        subAgencies.filter { ag ->
            query.isBlank() ||
                ag.agencyName.contains(query, ignoreCase = true) ||
                (ag.agencyIdCode ?: "").contains(query, ignoreCase = true) ||
                ag.inviteCode.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AgentCardWhite,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("My Sub-Agencies (${subAgencies.size})", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("Your Rate: ${parentAgent.commissionRate}% • Auto Override Active", color = AgentInkMuted, fontSize = 11.sp)
                }
                if (parentAgent.canCreateSubAgency && AgentHierarchyAndCommissionEngine.isAgentPrivilegeCurrentlyActive(parentAgent)) {
                    FilledTonalButton(
                        onClick = {
                            onDismiss()
                            onOpenCreateSubAgency()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("New", fontSize = 12.sp)
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search name, ID or code...", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (filtered.isEmpty()) {
                    Surface(shape = RoundedCornerShape(14.dp), color = AgentBgLight, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No sub-agencies assigned under your Agent account yet.",
                            color = AgentInkMuted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filtered, key = { it.agentUid }) { child ->
                            val diff = AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(
                                parentAgent.commissionRate,
                                child.commissionRate
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = AgentBgLight,
                                border = BorderStroke(1.dp, AgentDivider)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(child.agencyName, color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text(
                                                "${child.agencyIdCode ?: "AG"} • Code: ${child.inviteCode} • ${child.country}",
                                                color = AgentInkMuted,
                                                fontSize = 11.sp
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = AgentIndigo.copy(alpha = 0.12f)
                                        ) {
                                            Text(
                                                "Diff +$diff%",
                                                color = AgentIndigo,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        "Child Rate: ${child.commissionRate}% • Hosts: ${child.hostCount} • Earned: ${formatNum(child.accumulatedEarnings.toLong())}",
                                        color = AgentInkDark,
                                        fontSize = 11.5.sp
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AssistChip(
                                            onClick = { onToggleSubAgency(child, !child.enabled) },
                                            label = { Text(if (child.enabled) "Active" else "Paused", fontSize = 11.sp) }
                                        )
                                        if (parentAgent.canTransferAgencies) {
                                            AssistChip(
                                                onClick = { transferTarget = child },
                                                label = { Text("Transfer", fontSize = 11.sp) }
                                            )
                                        }
                                        AssistChip(
                                            onClick = { removalTarget = child },
                                            label = { Text("Request Unlink", fontSize = 11.sp, color = AgentRose) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", fontWeight = FontWeight.Bold, color = AgentIndigo) }
        }
    )

    transferTarget?.let { child ->
        var selectedToUid by remember { mutableStateOf<String?>(null) }
        var reason by remember { mutableStateOf("") }
        val eligibleTargets = remember(allApprovedAgents, parentAgent.agentUid, child.agentUid) {
            allApprovedAgents.filter {
                it.agentUid != parentAgent.agentUid &&
                    it.agentUid != child.agentUid &&
                    AgentHierarchyAndCommissionEngine.isAgentPrivilegeCurrentlyActive(it)
            }
        }
        AlertDialog(
            onDismissRequest = { transferTarget = null },
            containerColor = AgentCardWhite,
            title = { Text("Transfer ${child.agencyName}", color = AgentInkDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Transfer requires CEO approval and preserves all historical balances.", color = AgentInkMuted, fontSize = 12.sp)
                    FilterChip(
                        selected = selectedToUid == null,
                        onClick = { selectedToUid = null },
                        label = { Text("Direct CEO Management") }
                    )
                    eligibleTargets.take(6).forEach { target ->
                        FilterChip(
                            selected = selectedToUid == target.agentUid,
                            onClick = { selectedToUid = target.agentUid },
                            label = { Text("${target.agencyName} (${target.commissionRate}%)") }
                        )
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason for transfer") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = { TextButton(onClick = { transferTarget = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        val toName = eligibleTargets.firstOrNull { it.agentUid == selectedToUid }?.agencyName ?: "Direct CEO Management"
                        onRequestTransfer(child, selectedToUid, toName, reason.ifBlank { "Agent transfer request" })
                        transferTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AgentIndigo)
                ) { Text("Submit to CEO") }
            }
        )
    }

    removalTarget?.let { child ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { removalTarget = null },
            containerColor = AgentCardWhite,
            title = { Text("Request Unlink: ${child.agencyName}", color = AgentInkDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Agents cannot permanently delete agencies. Submitting this sends an official Removal Request to CEO for final approval while preserving all earnings.",
                        color = AgentInkMuted,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason for CEO Review") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = { TextButton(onClick = { removalTarget = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        onRequestRemovalToCeo(child, reason.ifBlank { "Requested unlink via Agent panel" })
                        removalTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AgentRose)
                ) { Text("Send to CEO") }
            }
        )
    }
}

/**
 * 3. Managed Hosts Dialog (Strictly scoped to this Agent's hosts + Host Transfer + Host Applications).
 */
@Composable
fun ManageHostsDialog(
    agentProfile: AgentProfile,
    hosts: List<HostRecord>,
    hostApplications: List<HostApplication>,
    subAgencies: List<AgentProfile>,
    onAddHost: (String, String) -> Unit,
    onUpdateHostApp: (HostApplication, String) -> Unit,
    onSubmitHostTransfer: (HostRecord, AgentProfile, String) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) } // 0 = My Hosts, 1 = Applications, 2 = Add Host
    var query by remember { mutableStateOf("") }
    var newHostName by remember { mutableStateOf("") }
    var newHostId by remember { mutableStateOf("") }
    var transferringHost by remember { mutableStateOf<HostRecord?>(null) }

    val filteredHosts = remember(hosts, query) {
        hosts.filter { h ->
            query.isBlank() ||
                h.hostName.contains(query, ignoreCase = true) ||
                h.hostLalaId.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AgentCardWhite,
        title = { Text("Host Management (${hosts.size})", color = AgentInkDark, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Hosts (${hosts.size})", "Requests (${hostApplications.count { it.status == "pending" }})", "Add").forEachIndexed { idx, lbl ->
                        FilterChip(
                            selected = tab == idx,
                            onClick = { tab = idx },
                            label = { Text(lbl, fontSize = 11.5.sp) }
                        )
                    }
                }
                when (tab) {
                    0 -> {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Search host name or ID...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (filteredHosts.isEmpty()) {
                            Text("No hosts bound to your agency yet.", color = AgentInkMuted, fontSize = 13.sp)
                        } else {
                            LazyColumn(modifier = Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(filteredHosts, key = { it.hostUid }) { host ->
                                    val grade = AgentHierarchyAndCommissionEngine.classifyHostGrade(host)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = AgentBgLight,
                                        border = BorderStroke(1.dp, AgentDivider)
                                    ) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("${host.hostName} (ID ${host.hostLalaId})", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                Text("Grade $grade", color = AgentIndigo, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            }
                                            Text(
                                                "Points: ${formatNum(host.totalPointsEarned.toLong())} • Hours: ${host.workingHours}h • Salary: ${host.monthlySalaryCoins}",
                                                color = AgentInkMuted,
                                                fontSize = 11.sp
                                            )
                                            if (subAgencies.isNotEmpty()) {
                                                TextButton(
                                                    onClick = { transferringHost = host },
                                                    contentPadding = PaddingValues(0.dp)
                                                ) {
                                                    Text("Transfer to Sub-Agency", fontSize = 11.5.sp, color = AgentIndigo)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    1 -> {
                        if (hostApplications.isEmpty()) {
                            Text("No pending host join/quit applications.", color = AgentInkMuted, fontSize = 13.sp)
                        } else {
                            LazyColumn(modifier = Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(hostApplications, key = { it.id }) { app ->
                                    Surface(shape = RoundedCornerShape(12.dp), color = AgentBgLight) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(app.hostName, color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                Text("ID: ${app.hostLalaId} • ${app.requestType.uppercase()} • ${app.status}", color = AgentInkMuted, fontSize = 11.sp)
                                            }
                                            if (app.status == "pending") {
                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    TextButton(onClick = { onUpdateHostApp(app, "approved") }) {
                                                        Text("Accept", color = AgentEmerald, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                    TextButton(onClick = { onUpdateHostApp(app, "rejected") }) {
                                                        Text("Reject", color = AgentRose, fontSize = 12.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        OutlinedTextField(
                            value = newHostName,
                            onValueChange = { newHostName = it },
                            label = { Text("Host Display Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newHostId,
                            onValueChange = { newHostId = it },
                            label = { Text("Host Lala ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                if (newHostName.isNotBlank() && newHostId.length >= 4) {
                                    onAddHost(newHostName.trim(), newHostId.trim())
                                    newHostName = ""
                                    newHostId = ""
                                }
                            },
                            enabled = newHostName.isNotBlank() && newHostId.length >= 4,
                            colors = ButtonDefaults.buttonColors(containerColor = AgentIndigo),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Invite / Bind Host to ${agentProfile.agencyName}", color = Color.White)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = AgentIndigo, fontWeight = FontWeight.Bold) }
        }
    )

    transferringHost?.let { host ->
        var targetSub by remember { mutableStateOf(subAgencies.firstOrNull()) }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { transferringHost = null },
            containerColor = AgentCardWhite,
            title = { Text("Transfer Host: ${host.hostName}", color = AgentInkDark, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Select destination sub-agency (requires CEO approval):", color = AgentInkMuted, fontSize = 12.sp)
                    subAgencies.take(6).forEach { sub ->
                        FilterChip(
                            selected = targetSub?.agentUid == sub.agentUid,
                            onClick = { targetSub = sub },
                            label = { Text(sub.agencyName) }
                        )
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = { TextButton(onClick = { transferringHost = null }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        targetSub?.let { onSubmitHostTransfer(host, it, reason.ifBlank { "Host reassignment" }) }
                        transferringHost = null
                    },
                    enabled = targetSub != null,
                    colors = ButtonDefaults.buttonColors(containerColor = AgentIndigo)
                ) { Text("Submit Transfer") }
            }
        )
    }
}

/**
 * 4. 2-Stage Removal & Transfer Requests Queue for Agent.
 * Strictly enforces Stage 1 (Agent Accept -> Pending CEO; Agent Reject -> Rejected).
 */
@Composable
fun AgentRequestsQueueDialog(
    currentUid: String,
    agencyRemovals: List<AgencyRemovalRequest>,
    hostRemovals: List<HostRemovalRequest>,
    agencyTransfers: List<AgencyTransferRequest>,
    onAgentReviewAgencyRemoval: (AgencyRemovalRequest, Boolean, String) -> Unit,
    onAgentReviewHostRemoval: (HostRemovalRequest, Boolean, String) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var decisionNote by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AgentCardWhite,
        title = { Text("Removal & Transfer Requests", color = AgentInkDark, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Agency (${agencyRemovals.size})", fontSize = 11.sp) })
                    FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Host (${hostRemovals.size})", fontSize = 11.sp) })
                    FilterChip(selected = tab == 2, onClick = { tab = 2 }, label = { Text("Transfers (${agencyTransfers.size})", fontSize = 11.sp) })
                }
                OutlinedTextField(
                    value = decisionNote,
                    onValueChange = { decisionNote = it },
                    label = { Text("Optional review note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (tab) {
                        0 -> {
                            if (agencyRemovals.isEmpty()) {
                                item { Text("No agency removal requests.", color = AgentInkMuted, fontSize = 13.sp) }
                            } else {
                                items(agencyRemovals, key = { it.id }) { req ->
                                    Surface(shape = RoundedCornerShape(12.dp), color = AgentBgLight, border = BorderStroke(1.dp, AgentDivider)) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(req.agencyName, color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                StatusPill(req.status)
                                            }
                                            Text("Reason: ${req.reason}", color = AgentInkMuted, fontSize = 11.5.sp)
                                            if (req.status == "pending_agent" && req.currentAgentUid == currentUid) {
                                                Text(
                                                    "Accepting forwards this request to CEO for final approval.",
                                                    color = AgentIndigo,
                                                    fontSize = 11.sp
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = { onAgentReviewAgencyRemoval(req, true, decisionNote.ifBlank { "Accepted by Agent" }) },
                                                        colors = ButtonDefaults.buttonColors(containerColor = AgentEmerald),
                                                        modifier = Modifier.weight(1f).testTag("agent_accept_removal_${req.id}")
                                                    ) { Text("Accept → CEO", fontSize = 11.5.sp) }
                                                    OutlinedButton(
                                                        onClick = { onAgentReviewAgencyRemoval(req, false, decisionNote.ifBlank { "Rejected by Agent" }) },
                                                        border = BorderStroke(1.dp, AgentRose),
                                                        modifier = Modifier.weight(1f)
                                                    ) { Text("Reject", color = AgentRose, fontSize = 11.5.sp) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            if (hostRemovals.isEmpty()) {
                                item { Text("No host removal requests.", color = AgentInkMuted, fontSize = 13.sp) }
                            } else {
                                items(hostRemovals, key = { it.id }) { req ->
                                    Surface(shape = RoundedCornerShape(12.dp), color = AgentBgLight, border = BorderStroke(1.dp, AgentDivider)) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(req.hostName, color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                StatusPill(req.status)
                                            }
                                            Text("Agency: ${req.agencyName} • ${req.reason}", color = AgentInkMuted, fontSize = 11.5.sp)
                                            if (req.status == "pending_agent" && req.agentUid == currentUid) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = { onAgentReviewHostRemoval(req, true, decisionNote.ifBlank { "Accepted by Agent" }) },
                                                        colors = ButtonDefaults.buttonColors(containerColor = AgentEmerald),
                                                        modifier = Modifier.weight(1f)
                                                    ) { Text("Accept → CEO", fontSize = 11.5.sp) }
                                                    OutlinedButton(
                                                        onClick = { onAgentReviewHostRemoval(req, false, decisionNote.ifBlank { "Rejected by Agent" }) },
                                                        border = BorderStroke(1.dp, AgentRose),
                                                        modifier = Modifier.weight(1f)
                                                    ) { Text("Reject", color = AgentRose, fontSize = 11.5.sp) }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            if (agencyTransfers.isEmpty()) {
                                item { Text("No agency transfer requests.", color = AgentInkMuted, fontSize = 13.sp) }
                            } else {
                                items(agencyTransfers, key = { it.id }) { tr ->
                                    Surface(shape = RoundedCornerShape(12.dp), color = AgentBgLight, border = BorderStroke(1.dp, AgentDivider)) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(tr.agencyName, color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                StatusPill(tr.status)
                                            }
                                            Text("To: ${tr.toAgentName ?: "Direct CEO Management"} • ${tr.reason}", color = AgentInkMuted, fontSize = 11.5.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = AgentIndigo, fontWeight = FontWeight.Bold) }
        }
    )
}

/**
 * 5. Separate Agent Earnings Wallet, Commission Ledger & Withdrawal Dialog.
 */
@Composable
fun AgentWalletAndWithdrawDialog(
    agentProfile: AgentProfile,
    wallet: AgentWallet?,
    ledger: List<AgentCommissionLedgerEntry>,
    withdrawals: List<AgentWithdrawalRequest>,
    onSubmitWithdrawal: (Long, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) } // 0 = Withdraw, 1 = Commission Ledger, 2 = Withdrawal History
    var amountText by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("Bank Transfer") }
    var accountHint by remember { mutableStateOf("") }

    val available = wallet?.availableCoins ?: 0L
    val pending = wallet?.pendingCoins ?: 0L
    val withdrawn = wallet?.withdrawnCoins ?: 0L
    val totalEarned = wallet?.totalEarnedCoins ?: agentProfile.accumulatedEarnings.toLong()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AgentCardWhite,
        title = {
            Column {
                Text("Agent Earnings Wallet", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Separate from personal gift coins & host rewards", color = AgentInkMuted, fontSize = 11.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = RoundedCornerShape(14.dp), color = AgentSoftLavender, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        WalletMiniStat("Available", formatNum(available), AgentEmerald)
                        WalletMiniStat("Pending", formatNum(pending), AgentAmber)
                        WalletMiniStat("Withdrawn", formatNum(withdrawn), AgentIndigo)
                        WalletMiniStat("Total", formatNum(totalEarned), AgentPurple)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("Withdraw", fontSize = 11.5.sp) })
                    FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("Ledger (${ledger.size})", fontSize = 11.5.sp) })
                    FilterChip(selected = tab == 2, onClick = { tab = 2 }, label = { Text("Payouts (${withdrawals.size})", fontSize = 11.5.sp) })
                }
                when (tab) {
                    0 -> {
                        OutlinedTextField(
                            value = amountText,
                            onValueChange = { amountText = it.filter(Char::isDigit) },
                            label = { Text("Amount Coins (Min ${AgentHierarchyAndCommissionEngine.MIN_AGENT_WITHDRAWAL_COINS})") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("agent_withdraw_amount_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Bank Transfer", "USDT TRC20", "EasyPaisa / Payoneer").forEach { m ->
                                FilterChip(
                                    selected = method == m,
                                    onClick = { method = m },
                                    label = { Text(m.substringBefore(" "), fontSize = 11.sp) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = accountHint,
                            onValueChange = { accountHint = it },
                            label = { Text("Payout Account / Wallet Address") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("agent_withdraw_account_input")
                        )
                        val reqAmt = amountText.toLongOrNull() ?: 0L
                        Button(
                            onClick = {
                                onSubmitWithdrawal(reqAmt, method, accountHint.trim())
                                amountText = ""
                                accountHint = ""
                            },
                            enabled = reqAmt >= AgentHierarchyAndCommissionEngine.MIN_AGENT_WITHDRAWAL_COINS && reqAmt <= available && accountHint.trim().length >= 3,
                            colors = ButtonDefaults.buttonColors(containerColor = AgentIndigo),
                            modifier = Modifier.fillMaxWidth().testTag("agent_withdraw_submit_btn")
                        ) {
                            Text("Request Agent Withdrawal", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                    1 -> {
                        if (ledger.isEmpty()) {
                            Text("No commission ledger records yet. Sub-agency override & host commissions appear here automatically.", color = AgentInkMuted, fontSize = 12.sp)
                        } else {
                            LazyColumn(modifier = Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(ledger.take(40), key = { it.id }) { row ->
                                    Surface(shape = RoundedCornerShape(10.dp), color = AgentBgLight) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    "${row.childAgencyName.ifBlank { "Direct" }} • ${row.diffCommissionRate}% diff (${row.parentCommissionRate}%-${row.childCommissionRate}%)",
                                                    color = AgentInkDark,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    "Tx: ${row.sourceTxId.take(14)} • Gross ${row.grossCoins} • ${formatDateShort(row.createdAt?.toDate()?.time ?: row.createdAtMillis)}",
                                                    color = AgentInkMuted,
                                                    fontSize = 10.5.sp
                                                )
                                            }
                                            Text(
                                                "${if (row.commissionCoins >= 0) "+" else ""}${row.commissionCoins}",
                                                color = if (row.commissionCoins >= 0) AgentEmerald else AgentRose,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        if (withdrawals.isEmpty()) {
                            Text("No withdrawal requests submitted yet.", color = AgentInkMuted, fontSize = 12.sp)
                        } else {
                            LazyColumn(modifier = Modifier.heightIn(max = 280.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(withdrawals, key = { it.id }) { wd ->
                                    Surface(shape = RoundedCornerShape(10.dp), color = AgentBgLight) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text("${formatNum(wd.amountCoins)} coins • ${wd.payoutMethod}", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                                Text(wd.accountHint, color = AgentInkMuted, fontSize = 11.sp)
                                            }
                                            StatusPill(wd.status)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = AgentIndigo, fontWeight = FontWeight.Bold) }
        }
    )
}

@Composable
private fun WalletMiniStat(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = color, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        Text(label, color = AgentInkMuted, fontSize = 10.sp)
    }
}

@Composable
fun StatusPill(status: String) {
    val (bg, fg, label) = when (status) {
        "approved", "paid", "active" -> Triple(AgentEmerald.copy(alpha = 0.14f), AgentEmerald, status.uppercase())
        "pending_ceo" -> Triple(AgentIndigo.copy(alpha = 0.14f), AgentIndigo, "PENDING CEO")
        "pending_agent", "pending" -> Triple(AgentAmber.copy(alpha = 0.15f), AgentAmber, status.replace("_", " ").uppercase())
        else -> Triple(AgentRose.copy(alpha = 0.14f), AgentRose, status.replace("_", " ").uppercase())
    }
    Surface(shape = RoundedCornerShape(999.dp), color = bg) {
        Text(label, color = fg, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

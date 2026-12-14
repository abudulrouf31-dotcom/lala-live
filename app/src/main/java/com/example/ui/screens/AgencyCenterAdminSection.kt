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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.UserProfile
import com.example.data.agent.AgencyBadgeRecord
import com.example.data.agent.AgencyCenterEngine
import com.example.data.agent.HostInviteRecord
import com.example.data.policy.HostViolationRecord
import com.example.data.policy.PlatformPolicyConfig

/**
 * Unified CEO / Admin Panel control center for the LALA LIVE Agency Management System.
 * Includes direct "Open Agency" by User ID (auto-assigning User ID as Agency Code & unlocking Agent option),
 * L1-L5 commission tiers, live agency management, badge approvals, and host violations.
 */
@Composable
internal fun AgencyCenterAdminSection(
    policy: PlatformPolicyConfig,
    agencies: List<AgentProfile>,
    hosts: List<HostRecord>,
    badges: List<AgencyBadgeRecord>,
    invites: List<HostInviteRecord>,
    violations: List<HostViolationRecord>,
    busy: Boolean,
    allUsers: List<UserProfile> = emptyList(),
    selectedUser: UserProfile? = null,
    searchingUser: Boolean = false,
    onSearchUser: (String) -> Unit = {},
    onSelectUser: (UserProfile) -> Unit = {},
    onOpenAgencyForUser: (targetUser: UserProfile, agencyName: String, country: String, commissionRate: Int) -> Unit = { _, _, _, _ -> },
    onSaveCommissionTiers: (List<Int>) -> Unit,
    onUpdateAgency: (AgentProfile, String, Int) -> Unit,
    onReviewBadge: (agencyUid: String, approve: Boolean, note: String) -> Unit,
    onIssueHostViolation: (
        host: HostRecord,
        severity: String,
        reason: String,
        evidenceUrl: String,
        banDurationHours: Int,
        permanentBan: Boolean
    ) -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) } // 0=Open Agency, 1=Agencies, 2=L1-L5 Tiers, 3=Badges, 4=Violations
    val subTabs = listOf(
        "Open Agency",
        "Agencies (${agencies.size})",
        "L1–L5 Tiers",
        "Badges (${badges.count { it.status == "pending" }})",
        "Violations (${violations.size})"
    )

    // Open Agency composer state
    var userSearchInput by remember { mutableStateOf("") }
    var openAgencyName by remember { mutableStateOf("") }
    var openAgencyCountry by remember { mutableStateOf("Pakistan") }
    var openAgencyRate by remember { mutableStateOf("8") }

    LaunchedEffect(selectedUser?.userId) {
        selectedUser?.let { u ->
            openAgencyName = u.agencyName?.takeIf { it.isNotBlank() } ?: "${u.displayName.ifBlank { "Official" }} Agency"
            openAgencyCountry = u.countryName?.takeIf { it.isNotBlank() } ?: "Pakistan"
        }
    }

    val resolvedTiers = remember(policy) { AgencyCenterEngine.resolveAgencyCommissionLevels(policy) }
    var l1 by remember(policy.version) { mutableStateOf(resolvedTiers[0].commissionPercent.toInt().toString()) }
    var l2 by remember(policy.version) { mutableStateOf(resolvedTiers[1].commissionPercent.toInt().toString()) }
    var l3 by remember(policy.version) { mutableStateOf(resolvedTiers[2].commissionPercent.toInt().toString()) }
    var l4 by remember(policy.version) { mutableStateOf(resolvedTiers[3].commissionPercent.toInt().toString()) }
    var l5 by remember(policy.version) { mutableStateOf(resolvedTiers[4].commissionPercent.toInt().toString()) }

    // Violation composer state
    var selectedHostUid by remember { mutableStateOf("") }
    var vioSeverity by remember { mutableStateOf("warning") }
    var vioReason by remember { mutableStateOf("") }
    var vioEvidence by remember { mutableStateOf("") }
    var vioHours by remember { mutableStateOf("24") }
    var vioPermanent by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(subTabs.indices.toList()) { idx ->
                    FilterChip(
                        selected = subTab == idx,
                        onClick = { subTab = idx },
                        label = { Text(subTabs[idx], fontSize = 11.5.sp, fontWeight = FontWeight.Bold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AdminGold,
                            selectedLabelColor = Color(0xFF1A1200),
                            containerColor = AdminCardBg,
                            labelColor = AdminMuted
                        ),
                        modifier = Modifier.testTag("admin_agency_subtab_$idx")
                    )
                }
            }
        }

        when (subTab) {
            0 -> {
                item {
                    AdminSectionCard(title = "CEO Panel — Open Agency for User") {
                        Text(
                            text = "Search any user by User ID and open their Agency directly. Their numeric User ID automatically becomes their Agency Code, and the Agent option unlocks immediately on their Me page.",
                            color = AdminGold,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                AdminTextField(
                                    label = "Search User ID / LALA ID / Name",
                                    value = userSearchInput,
                                    onValueChange = { userSearchInput = it },
                                    tag = "admin_open_agency_search_input"
                                )
                            }
                            Button(
                                onClick = { if (userSearchInput.trim().isNotEmpty()) onSearchUser(userSearchInput.trim()) },
                                enabled = !searchingUser && userSearchInput.trim().isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(54.dp).testTag("admin_open_agency_search_btn")
                            ) {
                                if (searchingUser) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(Icons.Rounded.Search, contentDescription = "Search User", modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Find", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (allUsers.isNotEmpty()) {
                            val quickMatches = remember(allUsers, userSearchInput) {
                                val trimmed = userSearchInput.trim()
                                if (trimmed.isBlank()) {
                                    allUsers.take(25)
                                } else {
                                    allUsers.filter { com.example.data.CeoAdminEconomyEngine.matchUser(it, trimmed).matched }.take(25)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (userSearchInput.isBlank()) {
                                    "Quick Select Registered User:"
                                } else {
                                    "Matching Users (${quickMatches.size}):"
                                },
                                color = AdminMuted,
                                fontSize = 11.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(quickMatches, key = { it.userId }) { u ->
                                    val numericId = AgencyCenterEngine.resolveCanonicalAgencyCode(u.lalaId, u.userId)
                                    FilterChip(
                                        selected = selectedUser?.userId == u.userId,
                                        onClick = { onSelectUser(u) },
                                        label = {
                                            Text(
                                                "${u.displayName.ifBlank { "User" }} ($numericId)",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = AdminPurple,
                                            selectedLabelColor = Color.White,
                                            containerColor = AdminBg,
                                            labelColor = AdminMuted
                                        )
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        if (selectedUser == null) {
                            Surface(
                                color = AdminBg,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, AdminBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Enter a User ID above and tap Find (or tap a registered user chip) to open an agency for them.",
                                    color = AdminMuted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            val assignedAgencyCode = AgencyCenterEngine.resolveCanonicalAgencyCode(
                                selectedUser.lalaId,
                                selectedUser.userId
                            )
                            val existingAgency = agencies.firstOrNull { it.agentUid == selectedUser.userId }
                            Surface(
                                color = AdminBg,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.2.dp, AdminGold.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth().testTag("admin_open_agency_selected_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Rounded.Verified, contentDescription = null, tint = AdminEmerald, modifier = Modifier.size(18.dp))
                                        Text(
                                            text = selectedUser.displayName.ifBlank { "Selected User" },
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 14.5.sp
                                        )
                                    }
                                    Text(
                                        text = "User ID → Agency Code: $assignedAgencyCode",
                                        color = AdminGold,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = if (existingAgency != null) {
                                            "Current Status: ${existingAgency.status.uppercase()} (${existingAgency.agencyName} • ${existingAgency.commissionRate}%)"
                                        } else {
                                            "Not an agency yet • Opening will immediately unlock Me → Agent & assign Agency Code $assignedAgencyCode"
                                        },
                                        color = AdminMuted,
                                        fontSize = 11.5.sp
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            AdminTextField(
                                label = "Agency Name",
                                value = openAgencyName,
                                onValueChange = { openAgencyName = it },
                                tag = "admin_open_agency_name_input"
                            )
                            Spacer(Modifier.height(8.dp))
                            AdminTextField(
                                label = "Country",
                                value = openAgencyCountry,
                                onValueChange = { openAgencyCountry = it },
                                tag = "admin_open_agency_country_input"
                            )
                            Spacer(Modifier.height(8.dp))
                            Text("Commission Level Preset:", color = AdminMuted, fontSize = 11.sp)
                            Spacer(Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(listOf("L1 • 4%" to 4, "L2 • 8%" to 8, "L3 • 12%" to 12, "L4 • 16%" to 16, "L5 • 20%" to 20)) { (label, rate) ->
                                    FilterChip(
                                        selected = (openAgencyRate.toIntOrNull() ?: 8) == rate,
                                        onClick = { openAgencyRate = rate.toString() },
                                        label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = AdminGold,
                                            selectedLabelColor = Color(0xFF1A1200),
                                            containerColor = AdminBg,
                                            labelColor = AdminMuted
                                        )
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            AdminNumberField(
                                label = "Commission Rate % (4–20)",
                                value = openAgencyRate,
                                onValueChange = { openAgencyRate = it },
                                tag = "admin_open_agency_rate_input"
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    onOpenAgencyForUser(
                                        selectedUser,
                                        openAgencyName.trim().ifBlank { "${selectedUser.displayName.ifBlank { "Official" }} Agency" },
                                        openAgencyCountry.trim().ifBlank { "Pakistan" },
                                        (openAgencyRate.toIntOrNull() ?: 8).coerceIn(4, 20)
                                    )
                                },
                                enabled = !busy,
                                colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("admin_open_agency_submit_btn")
                            ) {
                                Icon(Icons.Rounded.Storefront, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (busy) "Opening Agency..." else "Open Agency & Unlock Agent Option",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.5.sp
                                )
                            }
                        }
                    }
                }
            }

            1 -> {
                if (agencies.isEmpty()) {
                    item {
                        AdminSectionCard(title = "Agencies") {
                            Text("No registered agencies yet. Use the 'Open Agency' tab to open one immediately.", color = AdminMuted, fontSize = 12.sp)
                        }
                    }
                } else {
                    items(agencies, key = { it.agentUid }) { ag ->
                        var rateInput by remember(ag.agentUid, ag.commissionRate) {
                            mutableStateOf(ag.commissionRate.coerceIn(4, 20).toString())
                        }
                        val displayCode = ag.ownerLalaId?.takeIf { it.isNotBlank() }
                            ?: ag.agencyIdCode?.takeIf { it.isNotBlank() }
                            ?: ag.inviteCode
                        AdminSectionCard(title = "${ag.agencyName} • ${ag.status.uppercase()}") {
                            Text(
                                text = "Agency Code (User ID): $displayCode • Level: ${ag.agentLevel} (${ag.commissionRate}%) • Hosts: ${ag.hostCount} • Sub-Agents: ${ag.subAgencyCount}",
                                color = AdminGold,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (!ag.parentAgencyName.isNullOrBlank()) {
                                Text(
                                    text = "Sub-Agency Under: ${ag.parentAgencyName}",
                                    color = AdminMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            AdminNumberField(
                                label = "Agency Commission Rate % (4–20)",
                                value = rateInput,
                                onValueChange = { rateInput = it },
                                tag = "admin_ag_rate_${ag.agentUid}"
                            )
                            Spacer(Modifier.height(8.dp))
                            val targetRate = (rateInput.toIntOrNull() ?: ag.commissionRate).coerceIn(4, 20)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onUpdateAgency(ag, "approved", targetRate) },
                                    enabled = !busy,
                                    colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Approve / Save", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { onUpdateAgency(ag, "suspended", targetRate) },
                                    enabled = !busy,
                                    border = BorderStroke(1.dp, AdminCrimson),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Suspend", color = AdminCrimson, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }

            2 -> {
                item {
                    val parsed = listOf(
                        l1.toIntOrNull() ?: 4,
                        l2.toIntOrNull() ?: 8,
                        l3.toIntOrNull() ?: 12,
                        l4.toIntOrNull() ?: 16,
                        l5.toIntOrNull() ?: 20
                    ).map { it.coerceIn(1, 20) }

                    AdminSectionCard(title = "Unified Agency Commission Tiers (L1–L5 • Max 20%)") {
                        Text(
                            text = "Authoritative Formula: Host receives 70% of gift coins → Agency earns Tier % of Host's 70%. Live-synced to every Agent Center.",
                            color = AdminGold,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(10.dp))
                        val fields = listOf(
                            Triple("Level 1 (A1) %", l1) { v: String -> l1 = v },
                            Triple("Level 2 (A2) %", l2) { v: String -> l2 = v },
                            Triple("Level 3 (A3) %", l3) { v: String -> l3 = v },
                            Triple("Level 4 (A4) %", l4) { v: String -> l4 = v },
                            Triple("Level 5 (A5) % (Max 20%)", l5) { v: String -> l5 = v }
                        )
                        fields.forEachIndexed { idx, (label, value, setter) ->
                            val preview = AgencyCenterEngine.calculateAgencyCommissionFromGift(
                                totalGiftCoins = 100_000L,
                                hostReceivePercent = 70,
                                agencyRatePercent = parsed[idx]
                            )
                            AdminNumberField(
                                label = "$label  •  100k gift → ${preview.agencyCommissionAmount} gems",
                                value = value,
                                onValueChange = setter,
                                tag = "admin_agency_tier_l${idx + 1}"
                            )
                            Spacer(Modifier.height(6.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { onSaveCommissionTiers(parsed) },
                            enabled = !busy,
                            colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_agency_tiers_btn")
                        ) {
                            Text("Publish L1–L5 Agency Commission Tiers Live", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            3 -> {
                if (badges.isEmpty()) {
                    item {
                        AdminSectionCard(title = "Agency Badge Approvals") {
                            Text("No agency badge requests submitted yet.", color = AdminMuted, fontSize = 12.sp)
                        }
                    }
                } else {
                    items(badges, key = { it.agencyUid }) { badge ->
                        AdminSectionCard(title = "${badge.agencyName} • Badge: \"${badge.badgeText}\"") {
                            Text(
                                text = "Status: ${badge.status.uppercase()} • 30d Income: ${badge.current30dIncome} / ${badge.minMonthlyIncomeRequired} • Edits: ${badge.modificationsThisMonth}/2",
                                color = AdminMuted,
                                fontSize = 11.5.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { onReviewBadge(badge.agencyUid, true, "Approved by CEO") },
                                    enabled = !busy,
                                    colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).testTag("admin_approve_badge_${badge.agencyUid}")
                                ) { Text("Approve Badge", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                                OutlinedButton(
                                    onClick = { onReviewBadge(badge.agencyUid, false, "Rejected by CEO") },
                                    enabled = !busy,
                                    border = BorderStroke(1.dp, AdminCrimson),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).testTag("admin_reject_badge_${badge.agencyUid}")
                                ) { Text("Reject", color = AdminCrimson, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
            }

            else -> {
                item {
                    AdminSectionCard(title = "Issue Host Violation / Ban (Notifies Host & Agency)") {
                        Text("Select Host (${hosts.size} active):", color = AdminMuted, fontSize = 11.5.sp)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(hosts.take(30), key = { it.hostUid }) { h ->
                                FilterChip(
                                    selected = selectedHostUid == h.hostUid,
                                    onClick = { selectedHostUid = h.hostUid },
                                    label = { Text(h.hostName, fontSize = 11.sp) }
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf("warning", "fine", "suspend", "ban")) { sev ->
                                FilterChip(
                                    selected = vioSeverity == sev,
                                    onClick = { vioSeverity = sev },
                                    label = { Text(sev.uppercase(), fontSize = 11.sp) }
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        AdminTextField("Violation Reason", vioReason, { vioReason = it }, "admin_vio_reason")
                        Spacer(Modifier.height(6.dp))
                        AdminTextField("Evidence URL (optional)", vioEvidence, { vioEvidence = it }, "admin_vio_evidence")
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Permanent Ban", color = Color.White, fontSize = 12.sp)
                            Switch(checked = vioPermanent, onCheckedChange = { vioPermanent = it })
                        }
                        if (!vioPermanent) {
                            AdminNumberField("Ban Duration (Hours, 0 for warning)", vioHours, { vioHours = it }, "admin_vio_hours")
                        }
                        Spacer(Modifier.height(8.dp))
                        val chosenHost = hosts.firstOrNull { it.hostUid == selectedHostUid }
                        Button(
                            onClick = {
                                if (chosenHost != null && vioReason.trim().length >= 4) {
                                    onIssueHostViolation(
                                        chosenHost,
                                        vioSeverity,
                                        vioReason.trim(),
                                        vioEvidence.trim(),
                                        vioHours.toIntOrNull() ?: 0,
                                        vioPermanent
                                    )
                                    vioReason = ""
                                    vioEvidence = ""
                                }
                            },
                            enabled = !busy && chosenHost != null && vioReason.trim().length >= 4,
                            colors = ButtonDefaults.buttonColors(containerColor = AdminCrimson),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().testTag("admin_issue_violation_btn")
                        ) {
                            Text("Record Violation & Notify", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                item {
                    AdminSectionCard(title = "Recent Host Violations (${violations.size}) & Invites (${invites.size})") {
                        if (violations.isEmpty()) {
                            Text("No host violations recorded yet.", color = AdminMuted, fontSize = 12.sp)
                        } else {
                            violations.take(15).forEach { v ->
                                Surface(
                                    color = AdminBg,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.6.dp, AdminBorder),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            "${v.hostName} • ${if (v.permanentBan) "PERMANENT BAN" else v.severity.uppercase()}",
                                            color = AdminGold,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                        Text(v.reason.ifBlank { v.penaltySummary }, color = Color.White, fontSize = 11.5.sp)
                                        Text("By: ${v.issuedByName.ifBlank { "CEO" }}", color = AdminMuted, fontSize = 10.5.sp)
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

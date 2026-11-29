package com.example.ui.agent

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AgentProfile
import com.example.data.HostApplication
import com.example.data.HostRecord
import com.example.data.agent.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// =============================================================================
// 1. ADVANCED HOST RECRUITMENT HUB DIALOG
// =============================================================================

@Composable
fun HostRecruitmentHubDialog(
    agentProfile: AgentProfile,
    managedHosts: List<HostRecord>,
    hostApplications: List<HostApplication>,
    onApproveApp: (HostApplication, String) -> Unit,
    onAddHostById: (String, String) -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val overview = remember(agentProfile, managedHosts, hostApplications) {
        AgentV2IntelligenceEngine.buildHostRecruitmentOverview(agentProfile, managedHosts, hostApplications)
    }
    var tab by remember { mutableIntStateOf(0) } // 0=Links & Stats, 1=Pending, 2=Active/Inactive
    var recruitLalaId by remember { mutableStateOf("") }
    var recruitName by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AgentBgLight,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.86f)
                .testTag("host_recruitment_hub_dialog")
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Host Recruitment Center", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("${overview.agencyName} • Code: ${overview.uniqueReferralCode}", color = AgentInkMuted, fontSize = 12.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = AgentInkDark)
                    }
                }

                TabRow(selectedTabIndex = tab, containerColor = AgentCardWhite) {
                    listOf("Links & Stats", "Pending (${overview.pendingApplicationsCount})", "Hosts (${managedHosts.size})").forEachIndexed { idx, label ->
                        Tab(selected = tab == idx, onClick = { tab = idx }, text = { Text(label, fontSize = 12.sp) })
                    }
                }

                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (tab) {
                        0 -> {
                            item {
                                Surface(shape = RoundedCornerShape(16.dp), color = AgentCardWhite, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Recruitment Performance", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Active: ${overview.activeHostsCount}", color = Color(0xFF16A34A), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                            Text("Verified: ${overview.verifiedHostsCount}", color = AgentIndigo, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                            Text("Inactive: ${overview.inactiveHostsCount}", color = AgentInkMuted, fontSize = 12.5.sp)
                                            Text("Conv: ${overview.conversionRatePercent}%", color = AgentPurple, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                        }
                                    }
                                }
                            }
                            item {
                                Surface(shape = RoundedCornerShape(16.dp), color = AgentCardWhite, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Host Recruitment Link", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text(overview.hostRecruitmentLink, color = AgentIndigo, fontSize = 12.sp)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(overview.hostRecruitmentLink))
                                                    onNotify("Host recruitment link copied")
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Copy Link", fontSize = 12.sp)
                                            }
                                            FilledTonalButton(
                                                onClick = {
                                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_TEXT, "Join ${overview.agencyName} on LALA LIVE as a verified Host! Use Agency Code ${overview.uniqueReferralCode}: ${overview.hostRecruitmentLink}")
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                    context.startActivity(Intent.createChooser(intent, "Share Recruitment Link").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Share", fontSize = 12.sp)
                                            }
                                        }
                                        HorizontalDivider(color = AgentDivider)
                                        Text("Agency-Specific Referral Link", color = AgentInkDark, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text(overview.agencyRecruitmentLink, color = AgentInkMuted, fontSize = 11.5.sp)
                                        OutlinedButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(overview.agencyRecruitmentLink))
                                                onNotify("Agency recruitment link copied")
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Copy Agency Referral Link")
                                        }
                                    }
                                }
                            }
                            item {
                                Surface(shape = RoundedCornerShape(16.dp), color = AgentCardWhite, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Direct Recruit Host (Duplicate-Protected)", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        OutlinedTextField(
                                            value = recruitName,
                                            onValueChange = { recruitName = it },
                                            label = { Text("Host Display Name") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = recruitLalaId,
                                            onValueChange = { recruitLalaId = it },
                                            label = { Text("Host LALA ID") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Button(
                                            onClick = {
                                                if (recruitName.isNotBlank() && recruitLalaId.isNotBlank()) {
                                                    val dup = managedHosts.any { it.hostLalaId == recruitLalaId.trim() }
                                                    if (dup) {
                                                        onNotify("Duplicate prevented: Host ID ${recruitLalaId.trim()} is already bound to your agency.")
                                                    } else {
                                                        onAddHostById(recruitName.trim(), recruitLalaId.trim())
                                                        recruitName = ""
                                                        recruitLalaId = ""
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Bind Host to ${agentProfile.agencyName}")
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            val pending = hostApplications.filter { it.status == "pending" }
                            if (pending.isEmpty()) {
                                item {
                                    Surface(shape = RoundedCornerShape(14.dp), color = AgentCardWhite, modifier = Modifier.fillMaxWidth()) {
                                        Text("No pending host joining requests.", color = AgentInkMuted, modifier = Modifier.padding(16.dp))
                                    }
                                }
                            } else {
                                items(pending, key = { it.id }) { app ->
                                    Surface(shape = RoundedCornerShape(14.dp), color = AgentCardWhite, modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(app.hostName, fontWeight = FontWeight.Bold, color = AgentInkDark)
                                                Text("ID: ${app.hostLalaId} • ${app.requestType.uppercase()}", color = AgentInkMuted, fontSize = 11.5.sp)
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                FilledTonalButton(onClick = { onApproveApp(app, "approved") }) { Text("Approve", fontSize = 11.sp) }
                                                TextButton(onClick = { onApproveApp(app, "rejected") }) { Text("Reject", color = Color(0xFFDC2626), fontSize = 11.sp) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            if (managedHosts.isEmpty()) {
                                item {
                                    Surface(shape = RoundedCornerShape(14.dp), color = AgentCardWhite, modifier = Modifier.fillMaxWidth()) {
                                        Text("No hosts recruited yet. Share your recruitment link to onboard verified hosts.", color = AgentInkMuted, modifier = Modifier.padding(16.dp))
                                    }
                                }
                            } else {
                                items(managedHosts, key = { it.hostUid }) { host ->
                                    val active = host.status == "active"
                                    Surface(shape = RoundedCornerShape(14.dp), color = AgentCardWhite, modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(host.hostName, fontWeight = FontWeight.Bold, color = AgentInkDark)
                                                Text("ID: ${host.hostLalaId} • ${host.workingHours}h • Points: ${host.totalPointsEarned}", color = AgentInkMuted, fontSize = 11.5.sp)
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (active) Color(0xFFDCFCE7) else Color(0xFFFEE2E2)
                                            ) {
                                                Text(
                                                    if (active) "ACTIVE" else host.status.uppercase(),
                                                    color = if (active) Color(0xFF15803D) else Color(0xFFB91C1C),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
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
    }
}

// =============================================================================
// 2. AGENT TEAM MEMBERS OVERVIEW DIALOG (CEO-ASSIGNED GRANULAR ROLES)
// =============================================================================

@Composable
fun AgentTeamOverviewDialog(
    agencyName: String,
    teamMembers: List<AgentTeamMember>,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AgentCardWhite,
            modifier = Modifier.fillMaxWidth().testTag("agent_team_overview_dialog")
        ) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Agent Staff Team", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("CEO-controlled granular roles for $agencyName", color = AgentInkMuted, fontSize = 11.5.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = AgentInkDark)
                    }
                }

                if (teamMembers.isEmpty()) {
                    Text(
                        "No staff roles assigned under your Agent account yet. CEO can assign Agent Managers, Agency Moderators, Host Managers, Recruitment Managers, or Finance Viewers from the CEO Panel.",
                        color = AgentInkMuted,
                        fontSize = 12.5.sp
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(teamMembers, key = { it.id }) { m ->
                            val roleLabel = AgentTeamRole.entries.firstOrNull { it.code == m.role }?.label ?: m.role
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFF6F7FC),
                                border = BorderStroke(1.dp, AgentDivider),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${m.userName} (${m.userLalaId})", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(
                                            if (m.active) roleLabel else "DISABLED",
                                            color = if (m.active) AgentIndigo else Color(0xFFDC2626),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    }
                                    val perms = buildList {
                                        if (m.canManageHosts) add("Hosts")
                                        if (m.canManageRecruitment) add("Recruitment")
                                        if (m.canViewFinance) add("Finance View")
                                        if (m.canViewSubAgencies) add("Sub-Agencies")
                                        if (m.canOpenDisputes) add("Disputes")
                                    }.joinToString(" • ").ifBlank { "View Only" }
                                    Text("Permissions: $perms", color = AgentInkMuted, fontSize = 11.sp)
                                    Text("No withdrawal approval or CEO-level access", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Close") }
            }
        }
    }
}

// =============================================================================
// 3. SMART NOTIFICATION CENTER DIALOG
// =============================================================================

@Composable
fun SmartNotificationCenterDialog(
    notifications: List<AgentNotification>,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onDismiss: () -> Unit
) {
    val sdf = remember { SimpleDateFormat("MM-dd HH:mm", Locale.US) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AgentBgLight,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.82f)
                .testTag("smart_notification_center_dialog")
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Smart Notification Center", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("${notifications.count { !it.read }} unread alerts", color = AgentInkMuted, fontSize = 11.5.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (notifications.any { !it.read }) {
                            TextButton(onClick = onMarkAllRead) { Text("Mark All Read", fontSize = 12.sp, color = AgentIndigo) }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = AgentInkDark)
                        }
                    }
                }

                if (notifications.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("You're all caught up — no notifications yet.", color = AgentInkMuted)
                    }
                } else {
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(notifications, key = { it.id }) { n ->
                            val sevColor = when (n.severity) {
                                "success" -> Color(0xFF16A34A)
                                "warning" -> Color(0xFFD97706)
                                "security" -> Color(0xFFDC2626)
                                else -> AgentIndigo
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (n.read) AgentCardWhite else Color(0xFFF0F4FF),
                                border = BorderStroke(1.dp, if (n.read) AgentDivider else sevColor.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { if (!n.read) onMarkRead(n.id) }
                            ) {
                                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        Modifier
                                            .padding(top = 4.dp)
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(if (n.read) Color.Transparent else sevColor)
                                    )
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(n.title, color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                            Text(
                                                sdf.format(Date(n.createdAt?.toDate()?.time ?: n.createdAtMillis)),
                                                color = AgentInkMuted,
                                                fontSize = 10.5.sp
                                            )
                                        }
                                        Text(n.body, color = AgentInkMuted, fontSize = 12.sp)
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

// =============================================================================
// 4. AGENT SUPPORT & DISPUTE CENTER DIALOG
// =============================================================================

@Composable
fun AgentSupportDisputeDialog(
    agentProfile: AgentProfile,
    tickets: List<AgentSupportTicket>,
    activeReplies: List<AgentSupportReply>,
    onSelectTicket: (String) -> Unit,
    onCreateTicket: (String, String, String, String, String) -> Unit,
    onReplyTicket: (AgentSupportTicket, String) -> Unit,
    onDismiss: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) } // 0=My Tickets, 1=New Dispute
    var selectedTicket by remember { mutableStateOf<AgentSupportTicket?>(null) }
    var category by remember { mutableStateOf("commission_issue") }
    var txRef by remember { mutableStateOf("") }
    var subject by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var screenshotUrl by remember { mutableStateOf("") }
    var replyText by remember { mutableStateOf("") }

    val categories = listOf(
        "commission_issue" to "Commission Issue",
        "missing_earnings" to "Missing Earnings",
        "agency_ownership" to "Agency Ownership",
        "host_transfer" to "Host Transfer",
        "general" to "General Support"
    )

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AgentBgLight,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
                .testTag("agent_support_dispute_dialog")
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Agent Support & Disputes", color = AgentInkDark, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("Direct CEO resolution with transaction reference tracking", color = AgentInkMuted, fontSize = 11.5.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = AgentInkDark)
                    }
                }

                if (selectedTicket != null) {
                    val t = selectedTicket!!
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { selectedTicket = null }) { Text("← Back to Tickets") }
                        Text("${t.ticketNumber} • ${t.status.replace("_", " ").uppercase()}", fontWeight = FontWeight.Bold, color = AgentIndigo, fontSize = 12.sp)
                    }
                    Surface(shape = RoundedCornerShape(14.dp), color = AgentCardWhite, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(t.subject, fontWeight = FontWeight.Bold, color = AgentInkDark)
                            if (t.transactionRef.isNotBlank()) {
                                Text("Transaction Ref: ${t.transactionRef}", color = AgentIndigo, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text(t.description, color = AgentInkMuted, fontSize = 12.sp)
                        }
                    }
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(activeReplies.filter { !it.internalOnly }, key = { it.id }) { rep ->
                            val isCeoReply = rep.senderRole == "ceo" || rep.senderRole == "staff"
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isCeoReply) Color(0xFFEEF2FF) else AgentCardWhite,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(10.dp)) {
                                    Text(
                                        "${rep.senderName} (${rep.senderRole.uppercase()})",
                                        color = if (isCeoReply) AgentIndigo else AgentInkDark,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                    Text(rep.text, color = AgentInkDark, fontSize = 12.5.sp)
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { replyText = it },
                            placeholder = { Text("Write reply...", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            if (replyText.isNotBlank()) {
                                onReplyTicket(t, replyText.trim())
                                replyText = ""
                            }
                        }) { Text("Send") }
                    }
                } else {
                    TabRow(selectedTabIndex = tab, containerColor = AgentCardWhite) {
                        Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("My Tickets (${tickets.size})", fontSize = 12.sp) })
                        Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Open Dispute", fontSize = 12.sp) })
                    }

                    if (tab == 0) {
                        if (tickets.isEmpty()) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text("No open tickets. Tap 'Open Dispute' if you need CEO assistance.", color = AgentInkMuted, fontSize = 13.sp)
                            }
                        } else {
                            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(tickets, key = { it.id }) { t ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = AgentCardWhite,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedTicket = t
                                                onSelectTicket(t.id)
                                            }
                                    ) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("${t.ticketNumber} • ${t.subject}", fontWeight = FontWeight.Bold, color = AgentInkDark, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                                Text(t.status.replace("_", " ").uppercase(), color = AgentIndigo, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                            if (t.transactionRef.isNotBlank()) {
                                                Text("Tx Ref: ${t.transactionRef}", color = AgentPurple, fontSize = 11.sp)
                                            }
                                            Text(t.lastReplyText.ifBlank { t.description }, color = AgentInkMuted, fontSize = 11.5.sp, maxLines = 2)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            item {
                                Text("Dispute Category", color = AgentInkDark, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                                Spacer(Modifier.height(4.dp))
                                categories.chunked(2).forEach { pair ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        pair.forEach { (code, label) ->
                                            FilterChip(
                                                selected = category == code,
                                                onClick = { category = code },
                                                label = { Text(label, fontSize = 11.sp) },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                            item {
                                OutlinedTextField(
                                    value = txRef,
                                    onValueChange = { txRef = it },
                                    label = { Text("Original Transaction ID / Ref (Recommended)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            item {
                                OutlinedTextField(
                                    value = subject,
                                    onValueChange = { subject = it },
                                    label = { Text("Subject") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            item {
                                OutlinedTextField(
                                    value = description,
                                    onValueChange = { description = it },
                                    label = { Text("Detailed Explanation") },
                                    minLines = 3,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            item {
                                OutlinedTextField(
                                    value = screenshotUrl,
                                    onValueChange = { screenshotUrl = it },
                                    label = { Text("Screenshot / Evidence URL (Optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            item {
                                Button(
                                    onClick = {
                                        onCreateTicket(category, txRef, subject, description, screenshotUrl)
                                        subject = ""
                                        description = ""
                                        txRef = ""
                                        screenshotUrl = ""
                                        tab = 0
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("submit_agent_dispute_btn")
                                ) {
                                    Text("Submit Dispute to CEO Support")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

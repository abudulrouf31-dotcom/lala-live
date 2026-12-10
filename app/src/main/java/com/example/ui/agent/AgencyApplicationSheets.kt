package com.example.ui.agent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AgentProfile
import com.example.data.HostApplication
import com.example.data.PublicProfile
import com.example.data.agent.AgencyReviewMode
import com.example.data.agent.HostInviteRecord
import com.example.data.agent.HostRemovalRequest

/**
 * 4-Tab Host Application Sheet matching Reference Screenshots 3, 4, 5, 6, 7:
 * 1. Add host (Host ID input + Confirm + "+ Add host" button + real Add Host Record history)
 * 2. Apply to join (Review Settings 3-option picker + incoming join applications with Approve/Reject)
 * 3. Apply to quit (Incoming host quit requests with Approve & Release / Reject)
 * 4. Records (Full searchable & filterable historical record of invites, joins, and quits)
 */
@Composable
fun AgencyHostApplicationSheet(
    initialTab: Int = 0,
    agency: AgentProfile,
    hostInvites: List<HostInviteRecord>,
    hostApplications: List<HostApplication>,
    hostRemovalRequests: List<HostRemovalRequest>,
    publicProfiles: List<PublicProfile>,
    busy: Boolean,
    onSendHostInvite: (hostIdInput: String) -> Unit,
    onUpdateReviewMode: (AgencyReviewMode) -> Unit,
    onReviewJoinApplication: (HostApplication, String) -> Unit,
    onReviewQuitRequest: (HostRemovalRequest, Boolean, String) -> Unit,
    onNotify: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val tabs = listOf("Add host", "Apply to join", "Apply to quit", "Records")
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var hostIdInput by remember { mutableStateOf("") }
    var recordSearch by remember { mutableStateOf("") }
    var showReviewPicker by remember { mutableStateOf(false) }

    val currentReviewMode = remember(agency.reviewMode) { AgencyReviewMode.fromValue(agency.reviewMode) }
    val avatarByUid = remember(publicProfiles) { publicProfiles.associate { it.userId to (it.avatarUri ?: "") } }

    val pendingJoinApps = remember(hostApplications) {
        hostApplications.filter { it.status.equals("pending", ignoreCase = true) }
    }
    val pendingQuitRequests = remember(hostRemovalRequests, agency.agentUid) {
        hostRemovalRequests.filter {
            (it.agencyUid == agency.agentUid || it.agentUid == agency.agentUid) &&
                it.status == "pending_agent"
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = Color.White,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.84f)
            ) {
                Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                    // Header Tabs matching Screenshot 3-7
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, start = 8.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tabs.forEachIndexed { idx, title ->
                            val active = selectedTab == idx
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedTab = idx }
                                    .padding(vertical = 8.dp)
                                    .testTag("host_app_tab_$idx"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = title,
                                    color = if (active) AcInkDark else AcInkMuted,
                                    fontSize = 13.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(5.dp))
                                Box(
                                    modifier = Modifier
                                        .width(28.dp)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(if (active) AcPurplePrimary else Color.Transparent)
                                )
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp).testTag("host_app_sheet_close")) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = AcInkMuted)
                        }
                    }

                    // 24-hour quit rule pink notice banner (Screenshots 3 & 4)
                    if (selectedTab == 0 || selectedTab == 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AcPinkNoticeBg)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = AcPinkNoticeText,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "The host can quit directly within 24 hours of joining, without your review. Each host has only one quit opportunity per month.",
                                color = AcPinkNoticeText,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }

                    when (selectedTab) {
                        // TAB 0: ADD HOST (Screenshot 3)
                        0 -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = hostIdInput,
                                        onValueChange = { hostIdInput = it },
                                        placeholder = { Text("Please enter host ID", color = AcInkMuted, fontSize = 13.5.sp) },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = Color(0xFFF5F5FA),
                                            unfocusedContainerColor = Color(0xFFF5F5FA),
                                            focusedBorderColor = AcPurplePrimary,
                                            unfocusedBorderColor = Color.Transparent
                                        ),
                                        modifier = Modifier.weight(1f).testTag("add_host_id_input")
                                    )
                                    Button(
                                        onClick = {
                                            if (hostIdInput.trim().isNotEmpty()) {
                                                onSendHostInvite(hostIdInput.trim())
                                                hostIdInput = ""
                                            } else {
                                                onNotify("Please enter a valid Host ID or Lala ID")
                                            }
                                        },
                                        enabled = !busy && hostIdInput.trim().isNotEmpty(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AcPurplePrimary,
                                            disabledContainerColor = AcPurpleSoft
                                        ),
                                        modifier = Modifier.height(52.dp).testTag("add_host_confirm_btn")
                                    ) {
                                        Text("Confirm", fontWeight = FontWeight.Bold)
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                if (hostIdInput.isNotBlank()) listOf(AcPurplePrimary, Color(0xFFC27DFF))
                                                else listOf(Color(0xFFEBD9FF), Color(0xFFF3E7FF))
                                            )
                                        )
                                        .clickable(enabled = !busy) {
                                            if (hostIdInput.trim().isNotEmpty()) {
                                                onSendHostInvite(hostIdInput.trim())
                                                hostIdInput = ""
                                            } else {
                                                onNotify("Enter a Host ID above to send an invitation")
                                            }
                                        }
                                        .testTag("add_host_primary_btn"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Text("Add host", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    }
                                }

                                // Table Header
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Add host record", color = AcInkDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1.3f))
                                    Text("Time", color = AcInkDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.9f), textAlign = TextAlign.Center)
                                    Text("Status", color = AcInkDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.8f), textAlign = TextAlign.End)
                                }
                                HorizontalDivider(color = Color(0xFFF0EDF7))

                                if (hostInvites.isEmpty()) {
                                    EmptyApplicationPlaceholder("No host invite records yet")
                                } else {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        items(hostInvites, key = { it.id }) { inv ->
                                            val statusColor = when (inv.status.lowercase()) {
                                                "accepted" -> AcEmerald
                                                "pending" -> AcPurplePrimary
                                                "rejected" -> AcPinkNoticeText
                                                else -> AcInkMuted
                                            }
                                            val statusLabel = when (inv.status.lowercase()) {
                                                "accepted" -> "Successfully\nadded"
                                                "pending" -> "Waiting\nacceptance"
                                                "rejected" -> "Declined"
                                                else -> "Expired"
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    modifier = Modifier.weight(1.3f),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    AcAvatar(uri = inv.hostAvatarUri.ifBlank { avatarByUid[inv.hostUid] }, name = inv.hostName, size = 40.dp)
                                                    Column {
                                                        Text(inv.hostName.ifBlank { "Host" }, fontWeight = FontWeight.Bold, color = AcInkDark, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            modifier = Modifier.clickable {
                                                                clipboard.setText(AnnotatedString(inv.hostLalaId.ifBlank { inv.hostUid }))
                                                                onNotify("Host ID copied")
                                                            }
                                                        ) {
                                                            Text("ID:${inv.hostLalaId.ifBlank { inv.hostUid.take(8) }}", color = AcInkMuted, fontSize = 11.sp)
                                                            Spacer(Modifier.width(3.dp))
                                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = AcInkMuted, modifier = Modifier.size(11.dp))
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = acFmtLongDate(inv.createdAt?.toDate()?.time ?: 0L),
                                                    color = AcInkDark,
                                                    fontSize = 11.5.sp,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.weight(0.9f)
                                                )
                                                Text(
                                                    text = statusLabel,
                                                    color = statusColor,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    textAlign = TextAlign.End,
                                                    modifier = Modifier.weight(0.8f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // TAB 1: APPLY TO JOIN (Screenshots 4 & 5)
                        1 -> {
                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Icon(Icons.Rounded.Settings, contentDescription = null, tint = AcInkDark, modifier = Modifier.size(18.dp))
                                        Text("Review Settings:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AcInkDark)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, Color(0xFFE0DCEB)),
                                        color = Color.White,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { showReviewPicker = true }
                                            .testTag("review_settings_dropdown")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = currentReviewMode.label,
                                                color = AcInkDark,
                                                fontSize = 12.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Select", tint = AcInkDark)
                                        }
                                    }
                                }

                                Surface(color = Color(0xFFF6F6FA), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Nickname", color = AcInkDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Operation", color = AcInkDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                if (pendingJoinApps.isEmpty()) {
                                    EmptyApplicationPlaceholder("No record yet")
                                } else {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        items(pendingJoinApps, key = { it.id }) { app ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                                    AcAvatar(uri = avatarByUid[app.hostUid], name = app.hostName, size = 40.dp)
                                                    Column {
                                                        Text(app.hostName, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = AcInkDark)
                                                        Text("ID:${app.hostLalaId.ifBlank { app.hostUid.take(8) }}", color = AcInkMuted, fontSize = 11.5.sp)
                                                    }
                                                }
                                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    OutlinedButton(
                                                        onClick = { onReviewJoinApplication(app, "rejected") },
                                                        shape = RoundedCornerShape(999.dp),
                                                        border = BorderStroke(1.dp, AcPinkNoticeText)
                                                    ) {
                                                        Text("Reject", color = AcPinkNoticeText, fontSize = 12.sp)
                                                    }
                                                    Button(
                                                        onClick = { onReviewJoinApplication(app, "approved") },
                                                        shape = RoundedCornerShape(999.dp),
                                                        colors = ButtonDefaults.buttonColors(containerColor = AcPurplePrimary)
                                                    ) {
                                                        Text("Approve", fontSize = 12.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // TAB 2: APPLY TO QUIT (Screenshot 6)
                        2 -> {
                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Surface(color = Color(0xFFF6F6FA), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Nickname", color = AcInkDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Text("Operation", color = AcInkDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                if (pendingQuitRequests.isEmpty()) {
                                    EmptyApplicationPlaceholder("No record yet")
                                } else {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        items(pendingQuitRequests, key = { it.id }) { req ->
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = Color(0xFFFAF9FD),
                                                border = BorderStroke(1.dp, Color(0xFFEDEAF7)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        AcAvatar(uri = avatarByUid[req.hostUid], name = req.hostName, size = 38.dp)
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(req.hostName, fontWeight = FontWeight.Bold, color = AcInkDark, fontSize = 13.5.sp)
                                                            Text("Reason: ${req.reason.ifBlank { "Requested to leave agency" }}", color = AcInkMuted, fontSize = 12.sp)
                                                        }
                                                    }
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                                        TextButton(onClick = { onReviewQuitRequest(req, false, "Declined by agency owner") }) {
                                                            Text("Reject", color = AcPinkNoticeText, fontWeight = FontWeight.Bold)
                                                        }
                                                        Spacer(Modifier.width(8.dp))
                                                        Button(
                                                            onClick = { onReviewQuitRequest(req, true, "Approved by agency owner") },
                                                            shape = RoundedCornerShape(999.dp),
                                                            colors = ButtonDefaults.buttonColors(containerColor = AcPurplePrimary)
                                                        ) {
                                                            Text("Approve & Release", fontSize = 12.sp)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // TAB 3: RECORDS (Screenshot 7)
                        3 -> {
                            data class UnifiedRecord(
                                val id: String,
                                val uid: String,
                                val name: String,
                                val lalaId: String,
                                val actionLabel: String,
                                val statusLabel: String,
                                val statusColor: Color,
                                val timeMillis: Long
                            )
                            val allRecords = remember(hostInvites, hostApplications, hostRemovalRequests, recordSearch) {
                                val list = mutableListOf<UnifiedRecord>()
                                hostInvites.forEach { inv ->
                                    list.add(
                                        UnifiedRecord(
                                            id = "inv_${inv.id}",
                                            uid = inv.hostUid,
                                            name = inv.hostName,
                                            lalaId = inv.hostLalaId.ifBlank { inv.hostUid.take(8) },
                                            actionLabel = "Add host invite",
                                            statusLabel = when (inv.status) {
                                                "accepted" -> "Passed"
                                                "rejected" -> "Rejected"
                                                "pending" -> "Pending"
                                                else -> "Expired"
                                            },
                                            statusColor = when (inv.status) {
                                                "accepted" -> AcEmerald
                                                "rejected" -> AcPinkNoticeText
                                                "pending" -> AcPurplePrimary
                                                else -> AcInkMuted
                                            },
                                            timeMillis = inv.createdAt?.toDate()?.time ?: 0L
                                        )
                                    )
                                }
                                hostApplications.forEach { app ->
                                    list.add(
                                        UnifiedRecord(
                                            id = "app_${app.id}",
                                            uid = app.hostUid,
                                            name = app.hostName,
                                            lalaId = app.hostLalaId.ifBlank { app.hostUid.take(8) },
                                            actionLabel = "Apply to join agency",
                                            statusLabel = if (app.status == "approved") "Passed" else app.status.replaceFirstChar { it.uppercase() },
                                            statusColor = if (app.status == "approved") AcEmerald else if (app.status == "rejected") AcPinkNoticeText else AcPurplePrimary,
                                            timeMillis = app.createdAt?.toDate()?.time ?: 0L
                                        )
                                    )
                                }
                                hostRemovalRequests.filter { it.agencyUid == agency.agentUid || it.agentUid == agency.agentUid }.forEach { req ->
                                    val passed = req.status == "approved"
                                    val rejected = req.status.contains("rejected")
                                    list.add(
                                        UnifiedRecord(
                                            id = "quit_${req.id}",
                                            uid = req.hostUid,
                                            name = req.hostName,
                                            lalaId = req.hostUid.take(8),
                                            actionLabel = "Apply to quit the agency",
                                            statusLabel = if (passed) "Passed" else if (rejected) "Rejected" else "Pending",
                                            statusColor = if (passed) AcEmerald else if (rejected) AcPinkNoticeText else AcPurplePrimary,
                                            timeMillis = req.createdAt?.toDate()?.time ?: 0L
                                        )
                                    )
                                }
                                val q = recordSearch.trim().lowercase()
                                list.sortedByDescending { it.timeMillis }.filter {
                                    q.isEmpty() || it.name.lowercase().contains(q) || it.lalaId.lowercase().contains(q) || it.actionLabel.lowercase().contains(q)
                                }
                            }

                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = recordSearch,
                                    onValueChange = { recordSearch = it },
                                    placeholder = { Text("Search host name or ID", fontSize = 13.sp, color = AcInkMuted) },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = AcInkMuted) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Nickname", color = AcInkDark, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1.2f))
                                    Text("Application record", color = AcInkDark, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1.1f), textAlign = TextAlign.Center)
                                    Text("Time", color = AcInkDark, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.9f), textAlign = TextAlign.End)
                                }
                                HorizontalDivider(color = Color(0xFFF0EDF7))
                                if (allRecords.isEmpty()) {
                                    EmptyApplicationPlaceholder("No application records found")
                                } else {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        items(allRecords, key = { it.id }) { rec ->
                                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                Row(modifier = Modifier.weight(1.2f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    AcAvatar(uri = avatarByUid[rec.uid], name = rec.name, size = 38.dp)
                                                    Column {
                                                        Text(rec.name, fontWeight = FontWeight.Bold, color = AcInkDark, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        Text("ID:${rec.lalaId}", color = AcInkMuted, fontSize = 11.sp)
                                                    }
                                                }
                                                Column(modifier = Modifier.weight(1.1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text(rec.actionLabel, color = AcInkDark, fontSize = 11.5.sp, textAlign = TextAlign.Center)
                                                    Text(rec.statusLabel, color = rec.statusColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                }
                                                Text(
                                                    text = acFmtLongDate(rec.timeMillis),
                                                    color = AcInkDark,
                                                    fontSize = 11.sp,
                                                    textAlign = TextAlign.End,
                                                    modifier = Modifier.weight(0.9f)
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

    // Review Settings 3-option picker matching Screenshot 5
    if (showReviewPicker) {
        Dialog(onDismissRequest = { showReviewPicker = false }) {
            Surface(shape = RoundedCornerShape(22.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(vertical = 8.dp)) {
                    AgencyReviewMode.entries.forEachIndexed { idx, mode ->
                        val selected = mode == currentReviewMode
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateReviewMode(mode)
                                    showReviewPicker = false
                                }
                                .padding(horizontal = 20.dp, vertical = 16.dp)
                                .testTag("review_mode_${mode.firestoreValue}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mode.label,
                                color = if (selected) AcPurplePrimary else AcInkDark,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 15.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                        if (idx < AgencyReviewMode.entries.lastIndex) {
                            HorizontalDivider(color = Color(0xFFF3F1F8))
                        }
                    }
                    HorizontalDivider(thickness = 6.dp, color = Color(0xFFF6F6FA))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showReviewPicker = false }
                            .padding(vertical = 15.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Cancel", color = AcInkMuted, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyApplicationPlaceholder(label: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier.size(64.dp).clip(CircleShape).background(AcPurpleSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Inbox, contentDescription = null, tint = AcPurplePrimary, modifier = Modifier.size(32.dp))
        }
        Text(label, color = AcInkMuted, fontSize = 13.5.sp)
    }
}

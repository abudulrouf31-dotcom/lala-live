package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AdminPermission
import com.example.data.LiveRoom
import com.example.data.SafetyReport
import com.example.data.StaffRole
import com.example.data.StaffRoleType
import com.example.data.SupportTicket
import com.example.data.UserProfile
import com.example.data.WithdrawalRequest
import java.text.NumberFormat
import java.util.Locale

@Composable
internal fun MasterAdminLiveRoomsSection(
    liveRooms: List<LiveRoom>,
    busyTag: String?,
    onModerateRoom: (LiveRoom, String, String, Boolean) -> Unit,
    onBoostRoom: (LiveRoom, Boolean, Boolean, Int) -> Unit
) {
    var activeOnly by remember { mutableStateOf(true) }
    val filtered = remember(liveRooms, activeOnly) {
        if (activeOnly) liveRooms.filter { it.status == "live" } else liveRooms
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 820.dp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "rooms_filter") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = activeOnly,
                    onClick = { activeOnly = true },
                    label = { Text("Live Now (${liveRooms.count { it.status == "live" }})", fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AdminPurple, selectedLabelColor = Color.White, containerColor = AdminCardBg, labelColor = AdminMuted)
                )
                FilterChip(
                    selected = !activeOnly,
                    onClick = { activeOnly = false },
                    label = { Text("All Rooms (${liveRooms.size})", fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AdminPurple, selectedLabelColor = Color.White, containerColor = AdminCardBg, labelColor = AdminMuted)
                )
            }
        }

        if (filtered.isEmpty()) {
            item(key = "rooms_empty") {
                AdminSectionCard(title = "Live Broadcast Monitor") {
                    Text(
                        text = if (activeOnly) "No live audio or video broadcasts are currently active." else "No recorded broadcast rooms found.",
                        color = AdminMuted,
                        fontSize = 12.5.sp
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { room ->
                val isLive = room.status == "live"
                var noticeText by remember(room.id, room.bannerText) { mutableStateOf(room.bannerText ?: "") }
                val busy = busyTag == "room_${room.id}"
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AdminCardBg,
                    border = BorderStroke(1.dp, if (isLive) Color(0xFFF43F5E).copy(alpha = 0.55f) else AdminBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${if (room.roomType == "voice_party") "🎙️ Party" else "📹 Video"} • ${room.title.ifBlank { "Live Room" }}",
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Host: ${room.hostName} (ID ${room.hostLalaId}) • Viewers: ${room.viewerCount} • Status: ${room.status.uppercase()}",
                                    color = AdminGold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (room.boosted || room.featured) {
                                Surface(shape = RoundedCornerShape(999.dp), color = AdminGold.copy(alpha = 0.22f)) {
                                    Text(
                                        text = "BOOST x${room.boostMultiplier}",
                                        color = AdminGold,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        AdminTextField("Room Warning / Promo Banner", noticeText, { noticeText = it }, "room_notice_${room.id}")

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onBoostRoom(room, !room.boosted, !room.featured, if (room.boosted) 1 else 5) },
                                enabled = !busy,
                                border = BorderStroke(1.dp, AdminGold.copy(alpha = 0.65f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = AdminGold, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (room.boosted) "Unboost" else "Boost x5", color = AdminGold, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { onModerateRoom(room, room.status, noticeText, !room.moderationLocked) },
                                enabled = !busy,
                                border = BorderStroke(1.dp, Color(0xFF60A5FA)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color(0xFF60A5FA), modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (room.moderationLocked) "Unlock" else "Lock", color = Color(0xFF60A5FA), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (isLive) {
                            Button(
                                onClick = { onModerateRoom(room, "ended", noticeText.ifBlank { "Closed by Admin" }, true) },
                                enabled = !busy,
                                colors = ButtonDefaults.buttonColors(containerColor = AdminCrimson),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().testTag("admin_force_end_room_${room.id}")
                            ) {
                                Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Force End Broadcast Immediately", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MasterAdminWithdrawalsSection(
    withdrawals: List<WithdrawalRequest>,
    busyTag: String?,
    onUpdateStatus: (WithdrawalRequest, String) -> Unit
) {
    val nf = remember { NumberFormat.getIntegerInstance(Locale.US) }
    var filterStatus by remember { mutableStateOf("pending") }
    val filtered = remember(withdrawals, filterStatus) {
        if (filterStatus == "all") withdrawals
        else withdrawals.filter { it.status.equals(filterStatus, ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 820.dp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "wd_filters") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("pending" to "Pending", "approved" to "Approved", "paid" to "Paid", "rejected" to "Rejected", "all" to "All").forEach { (key, label) ->
                    FilterChip(
                        selected = filterStatus == key,
                        onClick = { filterStatus = key },
                        label = {
                            val count = if (key == "all") withdrawals.size else withdrawals.count { it.status.equals(key, ignoreCase = true) }
                            Text("$label ($count)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AdminPurple, selectedLabelColor = Color.White, containerColor = AdminCardBg, labelColor = AdminMuted)
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "wd_empty") {
                AdminSectionCard(title = "Withdrawals Queue") {
                    Text("No withdrawal requests in '$filterStatus' status.", color = AdminMuted, fontSize = 12.5.sp)
                }
            }
        } else {
            items(filtered, key = { it.id }) { req ->
                val busy = busyTag == "wd_${req.id}"
                val finalized = req.status == "paid" || req.status == "rejected"
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AdminCardBg,
                    border = BorderStroke(1.dp, if (req.status == "pending") AdminGold.copy(alpha = 0.5f) else AdminBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = "${req.userName.ifBlank { req.userId.take(8) }} • ${nf.format(req.amountPoints)} Gems",
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = req.status.uppercase(),
                                color = when (req.status) {
                                    "paid" -> AdminEmerald
                                    "approved" -> AdminGold
                                    "rejected" -> AdminCrimson
                                    else -> Color(0xFF38BDF8)
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Text(
                            text = "Method: ${req.payoutMethod} • Account: ${req.accountHint.ifBlank { "—" }} • Net: $${"%.2f".format(req.netUsd)} ${req.currencyCode}",
                            color = AdminMuted,
                            fontSize = 11.5.sp
                        )
                        if (!finalized) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (req.status == "pending") {
                                    OutlinedButton(
                                        onClick = { onUpdateStatus(req, "approved") },
                                        enabled = !busy,
                                        border = BorderStroke(1.dp, AdminGold),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Approve", color = AdminGold, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Button(
                                    onClick = { onUpdateStatus(req, "paid") },
                                    enabled = !busy,
                                    colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Mark Paid", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                Button(
                                    onClick = { onUpdateStatus(req, "rejected") },
                                    enabled = !busy,
                                    colors = ButtonDefaults.buttonColors(containerColor = AdminCrimson),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Reject", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MasterAdminStaffRolesSection(
    allUsers: List<UserProfile>,
    selectedUser: UserProfile?,
    staffRoles: List<StaffRole>,
    busyTag: String?,
    onSearchUser: (String) -> Unit,
    onSelectUser: (UserProfile) -> Unit,
    onSaveStaffRole: (UserProfile, StaffRoleType, Boolean, Long, Set<AdminPermission>) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val assignableRoles = remember { StaffRoleType.entries.filter { it != StaffRoleType.CEO && it != StaffRoleType.COIN_SELLER } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 820.dp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "staff_search") {
            AdminSectionCard(title = "Appoint & Manage Admin Staff (14-Permission RBAC)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Find User by Lala ID / Name / Email", color = AdminMuted, fontSize = 12.sp) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = AdminGold,
                            unfocusedBorderColor = AdminBorder
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onSearchUser(query) },
                        enabled = query.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search Staff")
                    }
                }
            }
        }

        if (selectedUser != null) {
            item(key = "staff_editor_${selectedUser.userId}") {
                val existing = staffRoles.firstOrNull { it.userId == selectedUser.userId }
                var chosenRole by remember(selectedUser.userId, existing?.role) {
                    mutableStateOf(
                        existing?.let { StaffRoleType.fromCode(it.role) }?.takeIf { it != StaffRoleType.CEO }
                            ?: StaffRoleType.MAIN_ADMIN
                    )
                }
                var activeFlag by remember(selectedUser.userId, existing?.active) { mutableStateOf(existing?.active ?: true) }
                var coinLimitStr by remember(selectedUser.userId, existing?.coinAdjustLimit) {
                    mutableStateOf((existing?.coinAdjustLimit ?: 0L).toString())
                }
                var perms by remember(selectedUser.userId, existing?.id) {
                    mutableStateOf(
                        if (existing != null) AdminPermission.entries.filter { existing.hasPermission(it) }.toSet()
                        else chosenRole.defaultPermissions
                    )
                }

                AdminSectionCard(title = "Configure Staff: ${selectedUser.displayName} (ID ${selectedUser.lalaId})") {
                    Text("Select Role Preset", color = AdminGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        assignableRoles.forEach { role ->
                            FilterChip(
                                selected = chosenRole == role,
                                onClick = {
                                    chosenRole = role
                                    perms = role.defaultPermissions
                                },
                                label = { Text(role.displayName, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AdminGold,
                                    selectedLabelColor = AdminBg,
                                    containerColor = AdminBg,
                                    labelColor = Color.White
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    AdminToggleRow("Staff Account Active (Can Access Admin Panel)", activeFlag) { activeFlag = it }
                    Spacer(Modifier.height(6.dp))
                    AdminNumberField("Coin Adjust Limit (0 = Unlimited)", coinLimitStr, { coinLimitStr = it }, "staff_coin_limit")
                    Spacer(Modifier.height(10.dp))
                    Text("Granular Permissions (${perms.size}/14)", color = AdminGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    AdminPermission.entries.forEach { p ->
                        AdminToggleRow(p.label, p in perms) { enabled ->
                            perms = if (enabled) perms + p else perms - p
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            onSaveStaffRole(
                                selectedUser,
                                chosenRole,
                                activeFlag,
                                coinLimitStr.toLongOrNull() ?: 0L,
                                perms
                            )
                        },
                        enabled = busyTag == null,
                        colors = ButtonDefaults.buttonColors(containerColor = AdminPurple),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_staff_btn")
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Staff Role & Sync Permissions", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        item(key = "staff_list_hdr") {
            Text("Assigned Staff Team (${staffRoles.size})", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold)
        }

        items(staffRoles, key = { it.userId.ifBlank { it.id } }) { role ->
            Surface(
                shape = RoundedCornerShape(13.dp),
                color = AdminCardBg,
                border = BorderStroke(1.dp, if (role.active) AdminEmerald.copy(alpha = 0.45f) else AdminBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val u = allUsers.firstOrNull { it.userId == role.userId } ?: UserProfile(
                            userId = role.userId,
                            displayName = role.displayName,
                            lalaId = role.lalaId ?: "",
                            email = role.email
                        )
                        onSelectUser(u)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${role.displayName} • ${StaffRoleType.fromCode(role.role).displayName}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${if (role.active) "ACTIVE" else "DISABLED"} • ${role.enabledCount()}/14 permissions • ID ${role.lalaId ?: "--"}",
                            color = if (role.active) AdminEmerald else AdminMuted,
                            fontSize = 11.sp
                        )
                    }
                    Text("Edit", color = AdminGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun MasterAdminSupportAndReportsSection(
    tickets: List<SupportTicket>,
    reports: List<SafetyReport>,
    busyTag: String?,
    onReplyTicket: (SupportTicket, String) -> Unit,
    onResolveTicket: (String) -> Unit,
    onResolveReport: (String, String) -> Unit
) {
    var subTab by remember { mutableStateOf("tickets") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 820.dp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "mod_subtabs") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = subTab == "tickets",
                    onClick = { subTab = "tickets" },
                    label = { Text("Support Tickets (${tickets.count { it.status != "solved" }} open)", fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AdminPurple, selectedLabelColor = Color.White, containerColor = AdminCardBg, labelColor = AdminMuted)
                )
                FilterChip(
                    selected = subTab == "reports",
                    onClick = { subTab = "reports" },
                    label = { Text("Safety Reports (${reports.count { it.status == "open" }} open)", fontWeight = FontWeight.Bold) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AdminPurple, selectedLabelColor = Color.White, containerColor = AdminCardBg, labelColor = AdminMuted)
                )
            }
        }

        if (subTab == "tickets") {
            if (tickets.isEmpty()) {
                item(key = "no_tickets") {
                    AdminSectionCard(title = "CEO Support Desk") {
                        Text("No support tickets yet.", color = AdminMuted, fontSize = 12.5.sp)
                    }
                }
            } else {
                items(tickets, key = { it.id }) { tkt ->
                    var replyText by remember(tkt.id) { mutableStateOf("") }
                    val busy = busyTag == "tkt_${tkt.id}"
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AdminCardBg,
                        border = BorderStroke(1.dp, if (tkt.status != "solved") AdminGold.copy(alpha = 0.45f) else AdminBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${tkt.ticketNumber} • ${tkt.userName}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                Text(tkt.status.uppercase(), color = if (tkt.status == "solved") AdminEmerald else AdminGold, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("${tkt.category} — ${tkt.issueDetail}", color = Color(0xFFC084FC), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            Text(tkt.lastMessage.ifBlank { tkt.description }, color = AdminMuted, fontSize = 12.sp)
                            if (tkt.status != "solved") {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = replyText,
                                        onValueChange = { replyText = it },
                                        placeholder = { Text("Quick CEO reply...", color = AdminMuted, fontSize = 12.sp) },
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = AdminGold,
                                            unfocusedBorderColor = AdminBorder
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Button(
                                        onClick = {
                                            if (replyText.isNotBlank()) {
                                                onReplyTicket(tkt, replyText)
                                                replyText = ""
                                            }
                                        },
                                        enabled = !busy && replyText.isNotBlank(),
                                        colors = ButtonDefaults.buttonColors(containerColor = AdminPurple)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send Reply", modifier = Modifier.size(16.dp))
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onResolveTicket(tkt.id) },
                                    enabled = !busy,
                                    border = BorderStroke(1.dp, AdminEmerald),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AdminEmerald, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Mark Ticket Solved", color = AdminEmerald, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (reports.isEmpty()) {
                item(key = "no_reports") {
                    AdminSectionCard(title = "Safety Moderation Queue") {
                        Text("No safety reports in queue.", color = AdminMuted, fontSize = 12.5.sp)
                    }
                }
            } else {
                items(reports, key = { it.id }) { rep ->
                    val busy = busyTag == "rep_${rep.id}"
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AdminCardBg,
                        border = BorderStroke(1.dp, if (rep.status == "open") AdminCrimson.copy(alpha = 0.5f) else AdminBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${rep.targetType.uppercase()} • ${rep.reason}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                Text(rep.status.uppercase(), color = if (rep.status == "open") AdminCrimson else AdminEmerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Text("Target: ${rep.targetId} • ${rep.details ?: "No additional details"}", color = AdminMuted, fontSize = 11.5.sp)
                            if (rep.status == "open") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onResolveReport(rep.id, "resolved") },
                                        enabled = !busy,
                                        colors = ButtonDefaults.buttonColors(containerColor = AdminEmerald),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Resolve", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { onResolveReport(rep.id, "dismissed") },
                                        enabled = !busy,
                                        border = BorderStroke(1.dp, AdminMuted),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Close, contentDescription = null, tint = AdminMuted, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Dismiss", color = AdminMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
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
